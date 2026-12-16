package top.tcraft.launcher

import android.os.SystemClock
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

// Java runtime volumes come from GitHub proxies that drop long transfers.
// Every received byte is kept in per-range part files, so a node that dies at
// 90% costs nothing: the next node continues from the stored offsets.
object JreFetch {
    private const val MIN_SEGMENT = 8L * 1024 * 1024
    private const val MAX_SEGMENTS = 6
    private const val ATTEMPTS_PER_NODE = 4
    private const val CONNECT_TIMEOUT_MS = 12000
    private const val READ_TIMEOUT_MS = 25000
    private const val STALE_MS = 7L * 24 * 60 * 60 * 1000
    private const val BUFFER = 256 * 1024
    private const val REPORT_MS = 200L

    private val live = AtomicInteger(0)
    val activeConnections: Int get() = live.get()

    class Probe(val url: String, val total: Long, val supportsRange: Boolean)

    class IntegrityException(message: String) : Exception(message)

    fun probe(url: String): Probe? {
        var connection: HttpURLConnection? = null
        return try {
            connection = NetworkSettings.connection(URL(url)).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Range", "bytes=0-0")
                setRequestProperty("Accept-Encoding", "identity")
            }
            live.incrementAndGet()
            val code = connection.responseCode
            when {
                code == 206 -> {
                    val total = connection.getHeaderField("Content-Range")
                        ?.substringAfterLast('/')?.trim()?.toLongOrNull() ?: -1L
                    if (total > 0L) Probe(url, total, true) else null
                }
                code in 200..299 -> {
                    val total = connection.contentLengthLong
                    if (total > 0L) Probe(url, total, false) else null
                }
                else -> {
                    AppLog.log("JreFetch", "节点返回 HTTP $code：${URL(url).host}")
                    null
                }
            }
        } catch (e: Exception) {
            AppLog.log("JreFetch", "节点探测失败：${URL(url).host} ${e.javaClass.simpleName}")
            null
        } finally {
            connection?.disconnect()
            if (connection != null) live.decrementAndGet()
        }
    }

    fun downloadedBytes(target: File): Long {
        val dir = partsDir(target)
        if (!dir.isDirectory) return 0L
        return dir.listFiles()?.filter { it.name.startsWith("part") }?.sumOf { it.length() } ?: 0L
    }

    // A merged archive has no part directory; it can be reused without network.
    fun isReady(target: File): Boolean =
        target.isFile && target.length() > 0L && !partsDir(target).exists()

    fun download(
        probe: Probe,
        target: File,
        expectedGitSha1: String?,
        isCancelled: () -> Boolean,
        onProgress: (Long, Long) -> Unit
    ) {
        val total = probe.total
        val expected = expectedGitSha1?.trim().orEmpty()
        if (target.isFile && target.length() == total) {
            val trust = expected.isEmpty() ||
                runCatching { gitBlobSha1(target).equals(expected, ignoreCase = true) }.getOrDefault(false)
            if (trust) {
                partsDir(target).deleteRecursively()
                onProgress(total, total)
                return
            }
            target.delete()
        }

        val dir = partsDir(target)
        val marker = File(dir, "total")
        if (dir.isDirectory) {
            val recorded = runCatching { marker.readText().trim().toLong() }.getOrNull()
            val stale = System.currentTimeMillis() - dir.lastModified() > STALE_MS
            if (recorded != total || stale) dir.deleteRecursively()
        }
        dir.mkdirs()
        runCatching { marker.writeText(total.toString()) }

        // Reuse the segment layout of an interrupted download so an update does
        // not throw away bytes already on disk.
        val existingParts = dir.listFiles()
            ?.mapNotNull { it.name.removePrefix("part").toIntOrNull() }
            ?.maxOrNull()?.plus(1) ?: 0
        val count = when {
            probe.supportsRange && existingParts in 2..MAX_SEGMENTS -> existingParts
            probe.supportsRange && total >= MIN_SEGMENT ->
                min(MAX_SEGMENTS.toLong(), (total + MIN_SEGMENT - 1) / MIN_SEGMENT).toInt()
            else -> 1
        }
        val span = (total + count - 1) / count
        val ranges = (0 until count).map { index ->
            val start = index.toLong() * span
            start..min(total - 1, start + span - 1)
        }
        val files = ranges.indices.map { File(dir, "part$it") }
        // Without range support a part file cannot be resumed, so drop stale bytes
        // before the baseline is taken and the progress stays truthful.
        if (!probe.supportsRange) files.forEach { it.delete() }
        val done = AtomicLong(0L)
        for (index in ranges.indices) {
            val length = ranges[index].last - ranges[index].first + 1
            val file = files[index]
            if (!file.isFile) continue
            if (file.length() > length) {
                file.delete()
            } else {
                done.addAndGet(file.length())
            }
        }
        onProgress(done.get(), total)

        val lastReport = AtomicLong(0L)
        val report: (Long) -> Unit = { bytes ->
            val now = SystemClock.elapsedRealtime()
            if (bytes >= total || now - lastReport.get() >= REPORT_MS) {
                lastReport.set(now)
                onProgress(bytes, total)
            }
        }

        val pool = Executors.newFixedThreadPool(files.size) { runnable ->
            Thread(runnable, "tcl-jre-fetch").apply { isDaemon = true }
        }
        val tasks = ranges.indices.map { index ->
            pool.submit(Callable {
                fetchSegment(probe.url, files[index], ranges[index], probe.supportsRange, isCancelled) { delta ->
                    report(done.addAndGet(delta))
                }
            })
        }
        pool.shutdown()
        // Wait for every segment before returning: a half-run writer must not
        // touch the part files while the next node resumes from them.
        var failure: Exception? = null
        for (task in tasks) {
            try {
                task.get()
            } catch (e: ExecutionException) {
                val cause = e.cause
                if (failure == null && cause is Exception) failure = cause
            }
        }
        if (failure != null) throw failure

        val merged = File(dir, "merged")
        if (merged.exists()) merged.delete()
        BufferedOutputStream(FileOutputStream(merged), BUFFER).use { output ->
            files.forEach { part ->
                part.inputStream().use { input -> input.copyTo(output, BUFFER) }
            }
        }
        if (merged.length() != total) {
            merged.delete()
            throw IllegalStateException("合并后长度不符")
        }
        if (expected.isNotEmpty()) {
            val actual = gitBlobSha1(merged)
            if (!actual.equals(expected, ignoreCase = true)) {
                merged.delete()
                dir.deleteRecursively()
                throw IntegrityException("SHA-1 校验失败")
            }
        }
        if (target.exists()) target.delete()
        if (!merged.renameTo(target)) {
            merged.copyTo(target, overwrite = true)
            merged.delete()
        }
        dir.deleteRecursively()
        onProgress(total, total)
    }

    private fun fetchSegment(
        url: String,
        file: File,
        range: LongRange,
        supportsRange: Boolean,
        isCancelled: () -> Boolean,
        onBytes: (Long) -> Unit
    ) {
        val length = range.last - range.first + 1
        val limit = if (supportsRange) ATTEMPTS_PER_NODE else 1
        var attempts = 0
        while (true) {
            if (isCancelled()) throw CancellationException("已取消")
            var have = if (supportsRange && file.isFile) file.length() else 0L
            if (file.isFile && (have > length || (!supportsRange && file.length() > 0L))) {
                file.delete()
                have = 0L
            }
            if (have == length) return
            val from = range.first + have
            var connection: HttpURLConnection? = null
            live.incrementAndGet()
            try {
                connection = NetworkSettings.connection(URL(url)).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    if (supportsRange) setRequestProperty("Range", "bytes=$from-${range.last}")
                    setRequestProperty("Accept-Encoding", "identity")
                }
                val code = connection.responseCode
                if (supportsRange) {
                    if (code == 200) throw IllegalStateException("节点不支持断点续传")
                    if (code != 206) throw IllegalStateException("HTTP $code")
                    val startAt = connection.getHeaderField("Content-Range")
                        ?.trim()?.removePrefix("bytes")?.trim()
                        ?.substringBefore('-')?.trim()?.toLongOrNull()
                    if (startAt != null && startAt != from) throw IllegalStateException("续传位置不符")
                } else if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code")
                }
                var remain = length - have
                BufferedOutputStream(FileOutputStream(file, true), BUFFER).use { output ->
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(BUFFER)
                        while (remain > 0L) {
                            if (isCancelled()) throw CancellationException("已取消")
                            val read = input.read(buffer, 0, min(buffer.size.toLong(), remain).toInt())
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            remain -= read
                            onBytes(read.toLong())
                        }
                    }
                }
                if (remain != 0L) throw IllegalStateException("分片不完整")
                return
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                attempts++
                if (attempts >= limit) throw e
                runCatching { Thread.sleep(400L * attempts) }
            } finally {
                connection?.disconnect()
                live.decrementAndGet()
            }
        }
    }

    // Git object id: sha1("blob <size>\0" + content)
    private fun gitBlobSha1(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update("blob ${file.length()}\u0000".toByteArray(Charsets.UTF_8))
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        val bytes = digest.digest()
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val value = b.toInt() and 0xff
            out.append(HEX[value ushr 4]).append(HEX[value and 0x0f])
        }
        return out.toString()
    }

    private val HEX = "0123456789abcdef".toCharArray()

    private fun partsDir(target: File): File = File(target.parentFile, "${target.name}.parts")
}