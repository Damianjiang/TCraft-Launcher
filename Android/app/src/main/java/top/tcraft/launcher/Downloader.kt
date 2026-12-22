package top.tcraft.launcher

import android.os.SystemClock
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min

object Downloader {
    private const val MIN_SEGMENT_BYTES = 2L * 1024 * 1024
    private const val RETRY_PER_SOURCE = 3
    private const val REPORT_INTERVAL_MS = 250L
    private const val SPEED_WINDOW_MS = 500L
    private const val BUFFER_SIZE = 64 * 1024

    data class Progress(
        val bytes: Long,
        val total: Long,
        val speed: Long,
        val connections: Int
    )

    data class Item(
        val url: String,
        val target: File,
        val sha256: String? = null,
        val mirrors: List<String> = emptyList()
    )

    private val rangeUnsupported = ConcurrentHashMap<String, Boolean>()

    private val segmentPermits = Semaphore(64)

    private class Probe(val url: String, val total: Long, val supportsRange: Boolean)

    suspend fun fetch(
        url: String,
        target: File,
        expectedSha256: String? = null,
        mirrors: List<String> = emptyList(),
        isCancelled: () -> Boolean = { false },
        timeoutMs: Int = 0,
        onProgress: (Progress) -> Unit = {}
    ) {
        val candidates = (listOf(url) + mirrors).filter { it.isNotBlank() }.distinct()
        var lastError: Exception? = null
        val job = currentCoroutineContext()[Job]
        val part = File(target.absolutePath + ".part")
        for (candidate in candidates) {
            checkCancelled(isCancelled)
            if (job != null && !job.isActive) throw kotlinx.coroutines.CancellationException("已取消")
            val tracker = SpeedTracker()
            try {
                if (part.isFile && part.length() > 0L) {
                    val probe = runCatching { probe(candidate, timeoutMs) }.getOrNull() ?: continue
                    downloadFromSource(probe, part, target, tracker, isCancelled, onProgress)
                } else {
                    downloadFresh(candidate, part, target, tracker, isCancelled, onProgress, timeoutMs)
                }
                verifySha256(target, expectedSha256)
                return
            } catch (e: Exception) {
                lastError = e
                if (e is kotlinx.coroutines.CancellationException) throw e
                // Keep the partial file: downloadFromSource() resumes from it when the next mirror is tried.
            }
        }
        runCatching { part.delete() }
        throw lastError ?: IllegalStateException("下载失败")
    }

    suspend fun fetchAll(
        tasks: List<Item>,
        connections: Int = 0,
        isCancelled: () -> Boolean = { false },
        onProgress: (done: Int, total: Int, progress: Progress) -> Unit = { _, _, _ -> }
    ) {
        val total = tasks.size
        if (total == 0) return
        val limit = if (connections > 0) connections.coerceAtLeast(1) else configuredThreads().coerceIn(1, total)
        val semaphore = Semaphore(limit)
        val done = AtomicInteger(0)
        coroutineScope {
            tasks.map { item ->
                async {
                    semaphore.withPermit {
                        checkCancelled(isCancelled)
                        fetch(item.url, item.target, item.sha256, item.mirrors, isCancelled) { p ->
                            onProgress(done.get(), total, p)
                        }
                        done.incrementAndGet()
                        onProgress(done.get(), total, Progress(0L, 0L, 0L, 0))
                    }
                }
            }.awaitAll()
        }
    }

    private suspend fun downloadFresh(
        url: String,
        part: File,
        target: File,
        tracker: SpeedTracker,
        isCancelled: () -> Boolean,
        onProgress: (Progress) -> Unit,
        timeoutMs: Int
    ) {
        target.parentFile?.mkdirs()
        runCatching { part.delete() }
        var connection: HttpURLConnection? = null
        var total = -1L
        try {
            connection = NetworkSettings.connection(URL(url)).apply {
                if (timeoutMs > 0) {
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                }
                setRequestProperty("Accept-Encoding", "identity")
            }
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            total = connection.contentLengthLong
            val links = if (total >= MIN_SEGMENT_BYTES) segmentCount(total) else 1
            if (links > 1) {
                connection.disconnect()
                connection = null
                try {
                    downloadSegmented(Probe(url, total, true), part, 0L, links, tracker, isCancelled, onProgress)
                } catch (e: RangeUnsupported) {
                    rangeUnsupported[URL(url).host] = true
                    downloadSingle(Probe(url, total, false), part, 0L, tracker, isCancelled, onProgress)
                }
            } else {
                downloadSingle(
                    Probe(url, total, false),
                    part,
                    0L,
                    tracker,
                    isCancelled,
                    onProgress,
                    initial = connection
                )
                connection = null
            }
        } finally {
            connection?.disconnect()
        }
        finishPart(part, target, total)
    }

    private suspend fun downloadFromSource(
        probe: Probe,
        part: File,
        target: File,
        tracker: SpeedTracker,
        isCancelled: () -> Boolean,
        onProgress: (Progress) -> Unit
    ) {
        target.parentFile?.mkdirs()
        val resume = if (part.isFile) part.length() else 0L
        val useRange = probe.supportsRange && probe.total >= MIN_SEGMENT_BYTES
        if (useRange) {
            // A cancelled segment run can leave holes, so its length cannot be trusted.
            runCatching { part.delete() }
            val links = segmentCount(probe.total)
            runCatching {
                downloadSegmented(probe, part, 0L, links, tracker, isCancelled, onProgress)
            }.getOrElse { error ->
                if (error is RangeUnsupported) {
                    rangeUnsupported[URL(probe.url).host] = true
                    downloadSingle(probe, part, 0L, tracker, isCancelled, onProgress)
                } else {
                    throw error
                }
            }
        } else {
            downloadSingle(probe, part, resume, tracker, isCancelled, onProgress)
        }
        finishPart(part, target, probe.total)
    }

    private fun finishPart(part: File, target: File, total: Long) {
        if (part.length() <= 0L) throw IllegalStateException("下载内容为空")
        if (total > 0L && part.length() != total) throw IllegalStateException("文件长度不一致")
        if (target.exists()) target.delete()
        if (!part.renameTo(target)) {
            part.copyTo(target, overwrite = true)
            part.delete()
        }
    }

    private suspend fun downloadSegmented(
        probe: Probe,
        part: File,
        resume: Long,
        links: Int,
        tracker: SpeedTracker,
        isCancelled: () -> Boolean,
        onProgress: (Progress) -> Unit
    ) {
        val partSize = (probe.total + links - 1) / links
        val ranges = (0 until links).map { index ->
            val start = index.toLong() * partSize
            val end = min(probe.total - 1, start + partSize - 1)
            start to end
        }
        val written = AtomicLong(0L)
        val lastReport = AtomicLong(0L)
        coroutineScope {
            ranges.mapIndexed { index, (start, end) ->
                async {
                    val localStart = max(start, resume)
                    if (localStart > end) return@async
                    segmentPermits.withPermit {
                        downloadRange(probe.url, part, start, end, localStart, isCancelled) { delta ->
                            written.addAndGet(delta)
                            tracker.add(delta)
                            report(resume + written.get(), probe.total, tracker, links, lastReport, onProgress)
                        }
                    }
                }
            }.awaitAll()
        }
        if (part.length() != probe.total) throw IllegalStateException("合并后长度不符")
        onProgress(Progress(probe.total, probe.total, tracker.speed(), links))
    }

    private suspend fun downloadRange(
        url: String,
        part: File,
        start: Long,
        end: Long,
        localStart: Long,
        isCancelled: () -> Boolean,
        onBytes: (Long) -> Unit
    ) {
        var connection: HttpURLConnection? = null
        var attempts = 0
        var written = 0L
        while (true) {
            checkCancelled(isCancelled)
            try {
                val from = localStart + written
                connection = NetworkSettings.connection(URL(url)).apply {
                    setRequestProperty("Range", "bytes=$from-$end")
                    setRequestProperty("Accept-Encoding", "identity")
                }
                val code = connection.responseCode
                if (code == 200) throw RangeUnsupported()
                if (code != 206) throw IllegalStateException("HTTP $code")
                var remain = end - from + 1
                RandomAccessFile(part, "rw").use { raf ->
                    raf.seek(from)
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        while (remain > 0L) {
                            checkCancelled(isCancelled)
                            val count = input.read(buffer, 0, min(buffer.size.toLong(), remain).toInt())
                            if (count < 0) break
                            raf.write(buffer, 0, count)
                            remain -= count
                            written += count
                            NetThrottle.throttle(count)
                            onBytes(count.toLong())
                        }
                    }
                }
                if (remain != 0L) throw IllegalStateException("分段不完整")
                return
            } catch (e: RangeUnsupported) {
                connection?.disconnect()
                throw e
            } catch (e: Exception) {
                connection?.disconnect()
                connection = null
                attempts++
                if (attempts >= RETRY_PER_SOURCE) throw e
                runCatching { Thread.sleep(300L + attempts * 500L) }
            }
        }
    }

    private suspend fun downloadSingle(
        probe: Probe,
        part: File,
        resumeIn: Long,
        tracker: SpeedTracker,
        isCancelled: () -> Boolean,
        onProgress: (Progress) -> Unit,
        initial: HttpURLConnection? = null
    ) {
        var resume = resumeIn
        var connection: HttpURLConnection? = initial
        var attempts = 0
        val lastReport = AtomicLong(0L)
        while (true) {
            checkCancelled(isCancelled)
            try {
                if (connection == null) {
                    connection = NetworkSettings.connection(URL(probe.url)).apply {
                        if (resume > 0L) setRequestProperty("Range", "bytes=$resume-")
                        setRequestProperty("Accept-Encoding", "identity")
                    }
                }
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                if (code == 200 && resume > 0L) {
                    resume = 0L
                    part.delete()
                }
                RandomAccessFile(part, "rw").use { raf ->
                    if (resume == 0L) raf.setLength(0L) else raf.seek(resume)
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(BUFFER_SIZE)
                        var reported = 0L
                        while (true) {
                            checkCancelled(isCancelled)
                            val count = input.read(buffer)
                            if (count < 0) break
                            raf.write(buffer, 0, count)
                            NetThrottle.throttle(count)
                            tracker.add(count.toLong())
                            reported += count
                            if (reported >= BUFFER_SIZE) {
                                report(part.length(), probe.total, tracker, 1, lastReport, onProgress)
                                reported = 0L
                            }
                        }
                    }
                }
                if (probe.total > 0L && part.length() != probe.total) {
                    throw IllegalStateException("文件长度不一致")
                }
                onProgress(Progress(part.length(), probe.total, tracker.speed(), 1))
                return
            } catch (e: Exception) {
                connection?.disconnect()
                connection = null
                attempts++
                if (attempts >= RETRY_PER_SOURCE) throw e
                // Keep the bytes already on disk so the retry resumes instead of restarting.
                resume = if (part.isFile) part.length() else 0L
                runCatching { Thread.sleep(300L + attempts * 500L) }
            }
        }
    }

    private fun probe(url: String, timeoutMs: Int = 0): Probe? {
        val host = URL(url).host
        val knownUnsupported = rangeUnsupported[host] == true
        var connection: HttpURLConnection? = null
        return try {
            connection = NetworkSettings.connection(URL(url)).apply {
                if (timeoutMs > 0) {
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                }
                if (!knownUnsupported) setRequestProperty("Range", "bytes=0-0")
                setRequestProperty("Accept-Encoding", "identity")
            }
            val code = connection.responseCode
            if (code == 206) {
                val range = connection.getHeaderField("Content-Range") ?: return null
                val total = range.substringAfterLast('/').trim().toLongOrNull() ?: -1L
                if (total <= 0L) null else Probe(connection.url.toString(), total, true)
            } else if (code in 200..299) {
                val total = connection.contentLengthLong
                if (total < 0L) null else Probe(connection.url.toString(), total, false)
            } else {
                null
            }
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun segmentCount(total: Long): Int {
        val configured = configuredThreads()
        if (configured <= 1 || total < MIN_SEGMENT_BYTES) return 1
        val base = when {
            total < 8L * 1024 * 1024 -> 4
            total < 32L * 1024 * 1024 -> 8
            total < 128L * 1024 * 1024 -> 12
            else -> 16
        }
        return base.coerceAtMost(configured)
    }

    fun configuredThreads(): Int {
        if (LauncherPrefs.settingInt("SystemDownloadMode", 0) == 1) return 1
        val configured = LauncherPrefs.settingString("SystemMaxThreads", "48").toIntOrNull() ?: 48
        val lowMemory = LauncherPrefs.appContext?.let { LauncherPerformance.lowMemory(it) } ?: false
        return if (lowMemory) configured.coerceIn(1, 8) else configured.coerceIn(1, 64)
    }

    fun autoThreads(files: Int): Int {
        if (files <= 1) return 1
        val cpu = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        val ceiling = (cpu * 4).coerceIn(8, 48)
        return configuredThreads().coerceAtMost(ceiling).coerceAtMost(files).coerceAtLeast(1)
    }

    private fun report(
        bytes: Long,
        total: Long,
        tracker: SpeedTracker,
        links: Int,
        lastReport: AtomicLong,
        onProgress: (Progress) -> Unit
    ) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastReport.get() < REPORT_INTERVAL_MS) return
        lastReport.set(now)
        onProgress(Progress(bytes, total, tracker.speed(), links))
    }

    private fun verifySha256(file: File, expected: String?) {
        if (expected.isNullOrBlank()) return
        val actual = MiscService.sha256(file)
        if (!actual.equals(expected.trim(), ignoreCase = true)) {
            runCatching { file.delete() }
            throw IllegalStateException("SHA-256 校验失败")
        }
    }

    private fun checkCancelled(isCancelled: () -> Boolean) {
        if (isCancelled()) throw kotlinx.coroutines.CancellationException("已取消")
    }

    private class RangeUnsupported : Exception("server returned 200 for a Range request")

    private class SpeedTracker {
        private val bytes = AtomicLong(0L)
        private val lastTime = AtomicLong(SystemClock.elapsedRealtime())
        private val lastBytes = AtomicLong(0L)
        private val speed = AtomicLong(0L)

        fun add(count: Long) {
            bytes.addAndGet(count)
            val now = SystemClock.elapsedRealtime()
            if (now - lastTime.get() >= SPEED_WINDOW_MS) {
                val delta = (bytes.get() - lastBytes.get()).coerceAtLeast(0L)
                val elapsed = (now - lastTime.get()).coerceAtLeast(1L)
                speed.set(delta * 1000L / elapsed)
                lastTime.set(now)
                lastBytes.set(bytes.get())
            }
        }

        fun speed(): Long = speed.get()
    }
}
