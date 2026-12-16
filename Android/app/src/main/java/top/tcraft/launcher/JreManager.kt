package top.tcraft.launcher

import android.content.Context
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
    val activeConnections: Int get() = JreFetch.activeConnections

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
        val known = JreManifest.cached(version)
        val exactUniversal = known?.get("universal.tar.xz")?.size
        val exactPlatform = known?.get("bin-${abiTag()}.tar.xz")?.size
        if (exactUniversal != null && exactPlatform != null && exactUniversal > 0L && exactPlatform > 0L) {
            return ((exactUniversal + exactPlatform + 1024L * 1024 - 1) / (1024L * 1024)).toInt()
        }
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
            var universalFile: File? = null
            var extracted = false
            var extractFailure: Exception? = null
            var skip = 0
            // A proxy can deliver a full-length but broken archive; retry once from the
            // next ranked node before failing the whole install.
            while (skip < 2 && !extracted) {
                val universal = downloadRemote(
                    context, version, "universal.tar.xz", 0.01f, 0.45f, onProgress, isCancelled, skip
                ) ?: break
                universalFile = universal
                try {
                    onProgress("解压 Java $major", 0.45f)
                    extractFile(universal, root) { name, done, total ->
                        val fraction = if (total > 0L) 0.45f + 0.33f * (done.toFloat() / total.toFloat()) else 0.45f
                        onProgress("解压 $name", fraction.coerceAtMost(0.78f))
                        onDetail(name, done, total)
                    }
                    extracted = true
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    extractFailure = e
                    AppLog.log("JreManager", "解压 $version/universal 失败：${e.message}")
                    universal.delete()
                    universalFile = null
                    root.deleteRecursively()
                    root.mkdirs()
                    skip++
                }
            }
            if (!extracted) {
                throw extractFailure ?: IllegalStateException("Java $major 下载失败，请检查网络")
            }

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
            patch(root)
            if (!java.isFile) throw IllegalStateException("Java $major 解压后缺少 bin/java")
            // Archives stay in cache until the runtime is usable, so a failed install
            // resumes without downloading the same volumes again.
            runCatching { universalFile?.delete() }
            runCatching { platform.delete() }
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
        isCancelled: () -> Boolean,
        startIndex: Int = 0
    ): File? {
        val target = File(context.cacheDir, "jre-download/${version}_$name")
        target.parentFile?.mkdirs()
        // Older builds left single-file partials under this name; they cannot be resumed.
        runCatching { File(target.absolutePath + ".part").delete() }
        val label = if (name.startsWith("universal")) "下载 Java 核心" else "下载 ${abiTag()} 平台库"
        // A custom mirror may repack the archives, so only official nodes are
        // checked against the upstream blob id.
        val useManifest = JreMirrors.mode() != JreMirrors.MODE_CUSTOM
        var known = if (useManifest) JreManifest.entries(version)[name] else null
        if (useManifest && known == null) AppLog.log("JreManager", "$version/$name 未取到上游摘要，改用解压校验")
        // A merged archive survives a failed install, so a retry does not pull
        // the same 30 MB again.
        if (JreFetch.isReady(target)) {
            if (known != null && known.size != target.length()) {
                AppLog.log("JreManager", "$version/$name 上游已更新，丢弃旧缓存")
                target.delete()
            } else {
                AppLog.log("JreManager", "复用已下载的 $version/$name")
                onProgress(label, to)
                return target
            }
        }
        val all = JreMirrors.ordered(version, name, abiTag()) { stage -> onProgress(stage, from) }
        val candidates = all.drop(startIndex.coerceIn(0, all.size))
        if (candidates.isEmpty()) return null
        val monitorId = DownloadMonitor.begin()
        var best = JreFetch.downloadedBytes(target)
        var stalled = 0
        var integrityFailures = 0
        var refreshed = false
        try {
            for ((index, url) in candidates.withIndex()) {
                if (isCancelled()) throw CancellationException("已取消")
                val host = runCatching { java.net.URL(url).host }.getOrDefault("节点")
                onProgress("连接节点 ${index + 1}/${candidates.size} · $host", from)
                try {
                    val probe = JreFetch.probe(url) ?: throw IllegalStateException("节点无响应")
                    // A stale preview can disagree with the node; refresh once so a
                    // mirror that lags behind main is not rejected forever.
                    if (known != null && known.size != probe.total && !refreshed) {
                        refreshed = true
                        known = JreManifest.entries(version, force = true)[name]
                    }
                    val expected = known?.takeIf { it.size == probe.total }?.gitSha1
                    DownloadMonitor.setTotal(monitorId, probe.total)
                    JreFetch.download(probe, target, expected, isCancelled) { bytes, total ->
                        DownloadMonitor.update(monitorId, bytes, total, JreFetch.activeConnections)
                        val fraction = if (total > 0L) {
                            (from + (to - from) * (bytes.toFloat() / total.toFloat())).coerceIn(from, to)
                        } else {
                            from
                        }
                        onProgress(label, fraction)
                    }
                    if (target.length() != probe.total) throw IllegalStateException("文件长度不符")
                    return target
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    AppLog.log("JreManager", "下载 $version/$name 失败：${e.message}")
                    if (e is JreFetch.IntegrityException) {
                        val latest = if (useManifest && !refreshed) {
                            JreManifest.entries(version, force = true)[name]
                        } else {
                            null
                        }
                        if (latest != null && latest.gitSha1 != known?.gitSha1) {
                            // Upstream moved while the old digest was cached.
                            known = latest
                            refreshed = true
                            integrityFailures = 0
                        } else {
                            // Every node serving a hash mismatch means the archive
                            // is corrupt or the mirror is stale; stop wasting traffic.
                            integrityFailures++
                            if (integrityFailures >= 2) {
                                AppLog.log("JreManager", "$version/$name 完整性校验连续失败，停止重试")
                                break
                            }
                        }
                    }
                    val now = JreFetch.downloadedBytes(target)
                    if (now <= best) stalled++ else stalled = 0
                    best = now
                    if (stalled >= 5) {
                        AppLog.log("JreManager", "$version/$name 连续 $stalled 个节点没有进展，停止重试")
                        break
                    }
                }
            }
            return null
        } finally {
            DownloadMonitor.finish(monitorId)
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