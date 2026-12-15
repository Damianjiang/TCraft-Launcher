package top.tcraft.launcher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture

// Java runtimes are downloaded on demand, the package ships no JRE
// Sources are the Android OpenJDK volumes: universal holds shared files, bin-<abi> the arch bits
object JreManager {
    @Volatile
    var activeConnections: Int = 0
        private set

    private val KNOWN_HASHES = mapOf(
        "jre25/universal.tar.xz" to "8e6471a849f73b4ece16191fab24b00a83d5ad34bcd65a34139811a8f0d541cb",
        "jre25/bin-arm64.tar.xz" to "c64de04c6fc45ec381962c92ac4f72579e0818d2812cabe6f9920c5cb51dcfaf"
    )

    // Rounded sizes in MB, shown to the user before downloading. jre25 has no x86 volume
    private val universalMb = mapOf("jre8" to 9, "jre17" to 16, "jre21" to 18, "jre25" to 31)
    private val platformMb = mapOf(
        "jre8" to mapOf("arm64" to 4, "arm" to 3, "x86_64" to 5, "x86" to 4),
        "jre17" to mapOf("arm64" to 4, "arm" to 4, "x86_64" to 6, "x86" to 5),
        "jre21" to mapOf("arm64" to 5, "arm" to 5, "x86_64" to 6, "x86" to 5),
        "jre25" to mapOf("arm64" to 5)
    )

    fun versionFor(major: Int): String = when {
        major <= 8 -> "jre8"
        major <= 17 -> "jre17"
        major <= 21 -> "jre21"
        else -> "jre25"
    }

    fun javaPath(context: Context, major: Int = 21): File =
        File(context.filesDir, "java/${versionFor(major)}/bin/java")

    fun installed(context: Context, major: Int = 21): Boolean = isComplete(javaPath(context, major))

    fun installedBytes(context: Context, major: Int = 21): Long {
        val dir = File(context.filesDir, "java/${versionFor(major)}")
        if (!dir.isDirectory) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    // bin/java alone marks a half-extracted runtime as usable; libjava/libjvm then fail at launch.
    fun isComplete(java: File): Boolean {
        if (!java.isFile || java.length() == 0L) return false
        val layout = JavaRuntime.layout(java.absolutePath) ?: return false
        val libJava = File(layout.libDir, "libjava.so")
        val libJvm = File(layout.jvmDir, "libjvm.so")
        return libJava.isFile && libJvm.isFile
    }

    fun abiTag(): String {
        val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        return when {
            abi.contains("arm64") -> "arm64"
            abi.startsWith("armeabi") -> "arm"
            abi.contains("x86_64") -> "x86_64"
            abi.contains("x86") -> "x86"
            else -> "arm64"
        }
    }

    // Whether this device has an arch volume for the requested version
    fun archSupported(major: Int): Boolean =
        platformMb[versionFor(major)]?.containsKey(abiTag()) == true

    // Estimated download size in MB, universal plus arch volume
    fun downloadMb(major: Int): Int {
        val version = versionFor(major)
        val universal = universalMb[version] ?: 0
        val platform = platformMb[version]?.get(abiTag()) ?: 0
        return universal + platform
    }

    fun ensure(context: Context, major: Int = 21, onProgress: (String) -> Unit): Boolean =
        ensure(context, major, onProgress = { text, value ->
            val percent = (value * 100).toInt()
            onProgress(if (value > 0.001f && value < 0.999f) "$text $percent%" else text)
        })

    fun ensure(context: Context, major: Int = 21, onProgress: (String, Float) -> Unit, isCancelled: () -> Boolean = { false }): Boolean =
        ensureDetailed(context, major, onProgress, isCancelled = isCancelled)

    fun ensureDetailed(
        context: Context,
        major: Int = 21,
        onProgress: (String, Float) -> Unit,
        onDetail: (String, Long, Long) -> Unit = { _, _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): Boolean {
        val version = versionFor(major)
        if (!archSupported(major)) {
            onProgress("Java $major 没有 ${abiTag()} 分卷", 0f)
            return false
        }
        val root = File(context.filesDir, "java/$version")
        val java = File(root, "bin/java")
        if (installed(context, major)) {
            adoptDefault(java)
            return true
        }
        root.deleteRecursively()
        root.mkdirs()
        val arch = abiTag()
        // The platform volume is small and independent from the universal tree. Fetch it
        // while the big modules image is being unpacked instead of waiting for it afterwards.
        val platformFuture = CompletableFuture<File?>()
        val platformThread = Thread {
            platformFuture.complete(
                runCatching {
                    downloadRemote(
                        context, version, "bin-$arch.tar.xz", 0.30f, 0.30f,
                        { _, _ -> }, isCancelled
                    )
                }.onFailure { AppLog.log("JreManager", "平台库下载失败：${it.message}") }
                    .getOrNull()
            )
        }.apply {
            name = "tcraft-jre-platform"
            setUncaughtExceptionHandler { _, e ->
                AppLog.log("JreManager", "平台库线程异常：${e.message}")
            }
            start()
        }
        val ok = runCatching {
            onProgress("下载 Java $major（1/2）", 0.01f)
            val universal = downloadRemote(context, version, "universal.tar.xz", 0.01f, 0.30f, onProgress, isCancelled)
                ?: throw IllegalStateException("Java $major 下载失败，请检查网络")

            onProgress("解压 Java $major", 0.30f)
            extractFile(universal, root) { name, done, total ->
                val fraction = if (total > 0L) 0.30f + 0.48f * (done.toFloat() / total.toFloat()) else 0.30f
                onProgress("解压 $name", fraction.coerceAtMost(0.78f))
                onDetail(name, done, total)
            }
            universal.delete()

            onProgress("下载 Java $major 平台库（2/2）", 0.78f)
            val platform = try {
                platformFuture.get()
            } catch (e: Exception) {
                platformThread.join()
                throw IllegalStateException("Java $major 平台库下载失败")
            }
            platformThread.join()
            if (platform == null) throw IllegalStateException("Java $major 平台库下载失败")

            onProgress("解压 $arch 平台文件", 0.88f)
            extractFile(platform, root) { name, done, total ->
                val fraction = if (total > 0L) 0.88f + 0.10f * (done.toFloat() / total.toFloat()) else 0.88f
                onProgress("解压 $name", fraction.coerceAtMost(0.99f))
                onDetail(name, done, total)
            }
            platform.delete()
            patch(root)
            if (!java.isFile) throw IllegalStateException("Java $major 解压后缺少 bin/java")
            onProgress("Java $major 已就绪", 1f)
            true
        }.getOrElse { error ->
            runCatching { platformThread.join() }
            if (error is CancellationException) throw error
            root.deleteRecursively()
            false
        }
        if (ok) adoptDefault(java)
        return ok
    }

    // Only takes over when the default Java is blank or broken, never overrides a user choice
    private fun adoptDefault(java: File) {
        val current = LauncherPrefs.settingString("JavaDefaultPath")
        if (current.isBlank() || !isComplete(File(current))) {
            LauncherPrefs.setSetting("JavaDefaultPath", java.absolutePath)
        }
    }

    private fun downloadRemote(
        context: Context,
        version: String,
        name: String,
        from: Float,
        to: Float,
        onProgress: (String, Float) -> Unit,
        isCancelled: () -> Boolean
    ): File? {
        val target = File(context.cacheDir, "jre-download/${version}_$name")
        target.parentFile?.mkdirs()
        val candidates = JreMirrors.ordered(version, name, abiTag()) { stage -> onProgress(stage, from) }
        val expected = KNOWN_HASHES["$version/$name"]
        if (expected == null) AppLog.log("JreManager", "$version/$name 未配置完整性摘要，跳过校验")
        val label = if (name.startsWith("universal")) "下载 Java 核心" else "下载 ${abiTag()} 平台库"
        val monitorId = DownloadMonitor.begin()
        var lastError: Exception? = null
        try {
            for ((index, url) in candidates.withIndex()) {
                if (isCancelled()) throw CancellationException("已取消")
                val host = runCatching { java.net.URL(url).host }.getOrDefault("节点")
                onProgress("连接节点 ${index + 1}/${candidates.size} · $host", from)
                try {
                    runBlocking(Dispatchers.IO) {
                        Downloader.fetch(
                            url = url,
                            target = target,
                            expectedSha256 = expected,
                            mirrors = emptyList(),
                            isCancelled = isCancelled,
                            timeoutMs = 7000
                        ) { progress ->
                            activeConnections = progress.connections
                            DownloadMonitor.update(monitorId, progress.bytes, progress.total, progress.connections)
                            val fraction = if (progress.total > 0L) {
                                (from + (to - from) * (progress.bytes.toFloat() / progress.total.toFloat())).coerceIn(from, to)
                            } else {
                                from
                            }
                            onProgress(label, fraction)
                        }
                    }
                    if (target.length() <= 0L) throw IllegalStateException("下载内容为空")
                    return target
                } catch (e: Exception) {
                    lastError = e
                    if (e is CancellationException) throw e
                    AppLog.log("JreManager", "下载 $version/$name 失败：${e.message}")
                    runCatching { target.delete() }
                }
            }
            target.delete()
            return null
        } finally {
            DownloadMonitor.finish(monitorId)
            activeConnections = 0
        }
    }

    private fun patch(root: File) {
        File(root, "bin").listFiles()?.forEach { it.setExecutable(true, false) }
        val lib = File(root, "lib")
        lib.listFiles()?.forEach {
            if (it.isFile && (it.name.endsWith(".so") || !it.name.contains('.'))) it.setExecutable(true, false)
            if (it.isDirectory) it.listFiles()?.forEach { child -> child.setExecutable(true, false) }
        }
        val freetype = File(lib, "libfreetype.so.6")
        if (freetype.isFile) {
            val target = File(lib, "libfreetype.so")
            if (!target.exists()) runCatching { freetype.copyTo(target, overwrite = true) }
        }
        runCatching {
            File(root, "resolv.conf").writeText("nameserver 223.5.5.5\nnameserver 119.29.29.29\n")
        }
    }

    private fun extractFile(file: File, dest: File, onDetail: (String, Long, Long) -> Unit) {
        val compressedTotal = file.length()
        val buffer = ByteArray(256 * 1024)
        val basePath = runCatching { dest.canonicalPath }.getOrNull()
        var skipped = 0
        file.inputStream().use { input ->
            XZCompressorInputStream(input).use { xz ->
                TarArchiveInputStream(xz).use { tar ->
                    var lastReport = 0L
                    while (true) {
                        val entry = tar.nextEntry ?: break
                        val name = entry.name.removePrefix("./")
                        if (name.isBlank()) { skipped++; continue }
                        val target = File(dest, name)
                        val targetOk = basePath != null && runCatching {
                            val canonical = target.canonicalPath
                            canonical == basePath || canonical.startsWith(basePath + File.separator)
                        }.getOrDefault(false)
                        if (!targetOk) { skipped++; continue }
                        val linkOk = !entry.isSymbolicLink || runCatching {
                            val linkTarget = File(target.parentFile ?: dest, entry.linkName)
                            val canonical = linkTarget.canonicalPath
                            canonical == basePath || canonical.startsWith(basePath + File.separator)
                        }.getOrDefault(false)
                        if (!linkOk) { skipped++; continue }
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 80L || entry.isDirectory) {
                            lastReport = now
                            onDetail(name, xz.compressedCount, compressedTotal)
                        }
                        if (entry.isDirectory) {
                            target.mkdirs()
                        } else if (entry.isSymbolicLink) {
                            target.parentFile?.mkdirs()
                            runCatching {
                                android.system.Os.symlink(entry.linkName, target.absolutePath)
                            }
                        } else {
                            target.parentFile?.mkdirs()
                            BufferedOutputStream(FileOutputStream(target), 64 * 1024).use { output ->
                                while (true) {
                                    val count = tar.read(buffer)
                                    if (count < 0) break
                                    output.write(buffer, 0, count)
                                }
                            }
                            if (name.startsWith("bin/") || (entry.mode and 0b001001001) != 0) {
                                target.setExecutable(true, false)
                            }
                        }
                    }
                    if (skipped > 0) AppLog.log("JreManager", "跳过 $skipped 个越界 tar 条目")
                    onDetail("解压完成", compressedTotal, compressedTotal)
                }
            }
        }
    }
}
