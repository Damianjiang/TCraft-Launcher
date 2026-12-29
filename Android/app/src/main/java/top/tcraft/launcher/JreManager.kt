package top.tcraft.launcher

import android.content.Context
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture

object JreManager {
    val activeConnections: Int get() = JreFetch.activeConnections

    @Volatile
    var lastError: String? = null
        private set

    private val universalMb = mapOf("jre8" to 9, "jre17" to 16, "jre21" to 18, "jre25" to 31)
    private val platformMb = mapOf(
        "jre8" to mapOf("arm64" to 4, "arm" to 3, "x86_64" to 5, "x86" to 4),
        "jre17" to mapOf("arm64" to 4, "arm" to 4, "x86_64" to 6, "x86" to 5),
        "jre21" to mapOf("arm64" to 5, "arm" to 5, "x86_64" to 6, "x86" to 5),
        "jre25" to mapOf("arm" to 5, "arm64" to 5, "x86_64" to 6)
    )

    fun versionFor(major: Int): String = when {
        major <= 8 -> "jre8"
        major <= 17 -> "jre17"
        major <= 21 -> "jre21"
        else -> "jre25"
    }

    fun javaPath(context: Context, major: Int = 21): File =
        File(context.filesDir, "java/${versionFor(major)}/bin/java")

    fun installed(context: Context, major: Int = 21): Boolean {
        val java = javaPath(context, major)
        if (!isComplete(java)) return false
        val root = java.parentFile?.parentFile ?: return false
        return installMarkerValid(root, versionFor(major), abiTag())
    }

    fun runtimePresent(context: Context, major: Int = 21): Boolean =
        isComplete(javaPath(context, major))

    private val postLock = Any()

    fun ensurePostProcessing(context: Context, major: Int = 21) {
        val version = versionFor(major)
        val root = File(context.filesDir, "java/$version")
        if (!isComplete(File(root, "bin/java"))) return
        synchronized(postLock) {
            if (installMarkerValid(root, version, abiTag())) return
            runCatching { patch(context, root) }
                .onFailure { AppLog.log("JreManager", "补齐 $version 安装后处理失败：${it.message}") }
            val old = runCatching { File(installMarker(root)).readText().trim() }.getOrDefault("")
            val entries = old.split("/").getOrNull(2).orEmpty().ifBlank { "0" }
            runCatching { File(installMarker(root)).writeText("$version/${abiTag()}/$entries/unpack2") }
                .onFailure { AppLog.log("JreManager", "写入 $version 安装标记失败：${it.message}") }
            AppLog.log("JreManager", "补齐 $version 安装后处理")
        }
    }

    private fun installMarker(root: File): String = "$root/.installed"

    private fun installMarkerValid(root: File, version: String, arch: String): Boolean {
        val text = runCatching { File(installMarker(root)).readText().trim() }.getOrDefault("")
        return text.startsWith("$version/$arch/") && text.endsWith("/unpack2")
    }

    fun installedBytes(context: Context, major: Int = 21): Long {
        val dir = File(context.filesDir, "java/${versionFor(major)}")
        if (!dir.isDirectory) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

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

    fun archSupported(major: Int): Boolean {
        val version = versionFor(major)
        val known = JreManifest.cached(version)
        if (known != null && known.isNotEmpty()) {
            return known.containsKey("bin-${abiTag()}.tar.xz")
        }
        return platformMb[version]?.containsKey(abiTag()) == true
    }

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
        lastError = null
        if (!archSupported(major)) {
            val reason = "Java $major 没有 ${abiTag()} 分卷"
            lastError = reason
            onProgress(reason, 0f)
            return false
        }
        val root = File(context.filesDir, "java/$version")
        val java = File(root, "bin/java")
        // A complete runtime is the source of truth; never delete it because a
        // marker is stale, otherwise every launch falls back to re-downloading.
        if (isComplete(java)) {
            ensurePostProcessing(context, major)
            adoptDefault(java)
            return true
        }
        root.deleteRecursively()
        root.mkdirs()
        val arch = abiTag()
        val platformFuture = CompletableFuture<File?>()
        val platformThread = Thread {
            try {
                platformFuture.complete(
                    downloadRemote(
                        context, version, "bin-$arch.tar.xz", 0.30f, 0.30f,
                        { _, _ -> }, isCancelled
                    )
                )
            } catch (e: CancellationException) {
                // Cancellation must stay distinct from failure.
                platformFuture.completeExceptionally(e)
            } catch (e: Exception) {
                AppLog.log("JreManager", "平台库下载失败：${e.message}")
                platformFuture.complete(null)
            }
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
            var universalReport: ExtractReport? = null
            var extractFailure: Exception? = null
            var skip = 0
            while (skip < 2 && !extracted) {
                val universal = downloadRemote(
                    context, version, "universal.tar.xz", 0.01f, 0.45f, onProgress, isCancelled, skip
                ) ?: break
                universalFile = universal
                try {
                    onProgress("解压 Java $major", 0.45f)
                    universalReport = extractFile(universal, root) { name, done, total ->
                        val fraction = if (total > 0L) 0.45f + 0.33f * (done.toFloat() / total.toFloat()) else 0.45f
                        onProgress("解压 Java $major", fraction.coerceAtMost(0.78f))
                        onDetail(name, done, total)
                    }
                    val issues = universalReport?.issues().orEmpty()
                    if (issues.isNotEmpty()) throw IllegalStateException("Java 运行时分卷不完整：${issues.joinToString()}")
                    extracted = true
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    extractFailure = e
                    AppLog.log("JreManager", "解压 $version/universal 失败：${e.message}")
                    root.deleteRecursively()
                    root.mkdirs()
                    skip++
                    // Keep the verified archive so the retry extracts again
                    // instead of measuring nodes and downloading once more.
                    if (skip >= 2) {
                        universal.delete()
                        universalFile = null
                    }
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
                if (e.cause is CancellationException) throw e.cause as CancellationException
                throw IllegalStateException(lastError ?: "Java $major 平台库下载失败，请检查网络")
            }
            platformThread.join()
            if (platform == null) {
                throw IllegalStateException(lastError ?: "Java $major 平台库下载失败，请检查网络")
            }

            onProgress("解压 $arch 平台文件", 0.88f)
            val platformReport = extractFile(platform, root) { name, done, total ->
                val fraction = if (total > 0L) 0.88f + 0.10f * (done.toFloat() / total.toFloat()) else 0.88f
                onProgress("解压 $arch 平台文件", fraction.coerceAtMost(0.99f))
                onDetail(name, done, total)
            }
            val issues = platformReport.issues()
            if (issues.isNotEmpty()) {
                runCatching { platform.delete() }
                throw IllegalStateException("平台分卷不完整：$arch ${issues.joinToString()}")
            }
            patch(context, root)
            if (!java.isFile) throw IllegalStateException("Java $major 解压后缺少 bin/java")
            val entries = (universalReport?.entries ?: 0) + platformReport.entries
            File(installMarker(root)).writeText("$version/$arch/$entries/unpack2")
            if (!installMarkerValid(root, version, arch)) {
                throw IllegalStateException("Java $major 安装标记写入失败")
            }
            runCatching { universalFile?.delete() }
            runCatching { platform.delete() }
            onProgress("Java $major 已就绪", 1f)
            true
        }.getOrElse { error ->
            runCatching { platformThread.join() }
            if (error is CancellationException) throw error
            val reason = lastError ?: error.message ?: error.javaClass.simpleName
            lastError = reason
            AppLog.log("JreManager", "Java $major 安装失败：$reason")
            root.deleteRecursively()
            false
        }
        if (ok) {
            lastError = null
            adoptDefault(java)
        }
        return ok
    }

    // Never override a user-chosen Java.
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
        runCatching { File(target.absolutePath + ".part").delete() }
        val label = if (name.startsWith("universal")) "下载 Java 核心" else "下载 ${abiTag()} 平台库"
        val useManifest = JreMirrors.mode() != JreMirrors.MODE_CUSTOM
        var known = if (useManifest) JreManifest.entries(version)[name] else null
        if (useManifest && known == null) AppLog.log("JreManager", "$version/$name 未取到上游摘要，改用解压校验")
        // Merged archives survive failed installs so retries do not re-download.
        if (JreFetch.isReady(target)) {
            val cachedEntry = known
            val cachedOk = cachedEntry != null && cachedEntry.size == target.length() &&
                runCatching { Digests.gitBlobSha1(target).equals(cachedEntry.gitSha1, ignoreCase = true) }.getOrDefault(false)
            if (known != null && !cachedOk) {
                AppLog.log("JreManager", "丢弃不匹配的 $version/$name 缓存")
                target.delete()
            } else {
                AppLog.log("JreManager", "复用已下载的 $version/$name")
                onProgress(label, to)
                return target
            }
        }
        val all = JreMirrors.ordered(version, name, abiTag()) { stage -> onProgress(stage, from) }
        val candidates = all.drop(startIndex.coerceIn(0, all.size))
        if (candidates.isEmpty()) {
            lastError = "$version/$name 没有可用下载节点"
            return null
        }
        val monitorId = DownloadMonitor.begin()
        var best = JreFetch.downloadedBytes(target)
        var stalled = 0
        var integrityFailures = 0
        var refreshed = false
        var nodeFailure: String? = null
        fun attempt(probe: JreFetch.Probe): Boolean {
            // A captured var cannot be smart-cast; read it into a local val.
            val current = known
            val entry = if (current != null && current.size != probe.total && !refreshed) {
                refreshed = true
                val fresh = JreManifest.entries(version, force = true)[name]
                known = fresh
                fresh
            } else current
            val expected = entry?.takeIf { it.size == probe.total }?.gitSha1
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
            return true
        }
        // Nodes without Range support force a single 78 KB/s stream; keep one
        // as a fallback but prefer any node that can be downloaded in segments.
        var fallback: Pair<String, JreFetch.Probe>? = null
        try {
            for ((index, url) in candidates.withIndex()) {
                if (isCancelled()) throw CancellationException("已取消")
                val host = runCatching { java.net.URL(url).host }.getOrDefault("节点")
                onProgress("连接节点 ${index + 1}/${candidates.size} · $host", from)
                try {
                    val probe = JreFetch.probe(url, known?.size ?: -1L)
                        ?: throw IllegalStateException("节点无响应")
                    if (!probe.supportsRange) {
                        if (fallback == null) fallback = host to probe
                        AppLog.log("JreManager", "$host 不支持分片下载，暂存为兜底")
                        continue
                    }
                    if (attempt(probe)) return target
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    nodeFailure = "$host：${e.message ?: e.javaClass.simpleName}"
                    AppLog.log("JreManager", "下载 $version/$name 失败：$nodeFailure")
                    if (e is JreFetch.IntegrityException) {
                        val latest = if (useManifest && !refreshed) {
                            JreManifest.entries(version, force = true)[name]
                        } else {
                            null
                        }
                        if (latest != null && latest.gitSha1 != known?.gitSha1) {
                            known = latest
                            refreshed = true
                            integrityFailures = 0
                        } else {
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
            fallback?.let { (host, probe) ->
                try {
                    onProgress("连接兜底节点 · $host", from)
                    if (attempt(probe)) return target
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    nodeFailure = "$host：${e.message ?: e.javaClass.simpleName}"
                    AppLog.log("JreManager", "下载 $version/$name 兜底失败：$nodeFailure")
                }
            }
            lastError = nodeFailure ?: "$version/$name 所有节点均不可用，请检查网络或切换下载节点"
            return null
        } finally {
            DownloadMonitor.finish(monitorId)
        }
    }

    private fun patch(context: Context, root: File) {
        File(root, "bin").listFiles()?.forEach { it.setExecutable(true, false) }
        val lib = JavaRuntime.layout(File(root, "bin/java").absolutePath)?.libDir ?: File(root, "lib")
        lib.listFiles()?.forEach {
            if (it.isFile && (it.name.endsWith(".so") || !it.name.contains('.'))) it.setExecutable(true, false)
            if (it.isDirectory) it.listFiles()?.forEach { child -> child.setExecutable(true, false) }
        }
        val freetype = File(lib, "libfreetype.so.6")
        if (freetype.isFile) {
            val target = File(lib, "libfreetype.so")
            if (!target.exists()) runCatching { freetype.copyTo(target, overwrite = true) }
        }
        unpackPacks(context, root)
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        listOf("libawt_xawt.so", "libjsound.so").forEach { name ->
            val source = File(nativeDir, name)
            if (!source.isFile) return@forEach
            val target = File(lib, name)
            if (target.exists()) target.delete()
            runCatching { source.copyTo(target, overwrite = true) }
                .onFailure { AppLog.log("JreManager", "补装 $name 失败：${it.message}") }
            target.setExecutable(true, false)
            AppLog.log("JreManager", "补装 $name 完成")
        }
        runCatching {
            File(root, "resolv.conf").writeText("nameserver 223.5.5.5\nnameserver 119.29.29.29\n")
        }
    }

    private fun unpackPacks(context: Context, root: File) {
        val packs = runCatching {
            root.walkTopDown().filter { it.isFile && it.name.endsWith(".pack") }.toList()
        }.getOrDefault(emptyList())
        if (packs.isEmpty()) return
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        if (!File(nativeDir, "libunpack200.so").isFile) {
            AppLog.log("JreManager", "跳过 ${packs.size} 个 .pack，缺少 libunpack200.so")
            return
        }
        packs.forEach { pack ->
            val jar = File(pack.absolutePath.removeSuffix(".pack"))
            val code = runCatching {
                val process = ProcessBuilder("./libunpack200.so", "-r", pack.absolutePath, jar.absolutePath)
                    .directory(nativeDir)
                    .start()
                // unpack200 can hang on some devices; bound the wait and kill it to keep launching unblocked.
                if (process.waitFor(20, java.util.concurrent.TimeUnit.SECONDS)) {
                    process.exitValue()
                } else {
                    process.destroyForcibly()
                    -2
                }
            }.getOrDefault(-1)
            if (code != 0) AppLog.log("JreManager", "unpack200 失败 ${pack.name} code=$code")
            else AppLog.log("JreManager", "unpack200 ${pack.name} -> ${jar.name}")
        }
    }

    private data class ExtractReport(
        val entries: Int,
        val skipped: List<String>,
        val linkFailures: List<String>
    ) {
        fun issues(): List<String> = skipped.map { "跳过 $it" } + linkFailures.map { "链接失败 $it" }
    }

    private fun extractFile(file: File, dest: File, onDetail: (String, Long, Long) -> Unit): ExtractReport {
        val compressedTotal = file.length()
        val buffer = ByteArray(256 * 1024)
        // targetOk already proves the base resolved; keep it non-null to avoid a
        // redundant null check and fall back only when canonicalization fails.
        val basePath = runCatching { dest.canonicalPath }.getOrDefault(dest.absolutePath)
        val skipped = ArrayList<String>()
        val linkFailures = ArrayList<String>()
        var entries = 0
        file.inputStream().use { input ->
            XZCompressorInputStream(input).use { xz ->
                TarArchiveInputStream(xz).use { tar ->
                    var lastReport = 0L
                    while (true) {
                        val entry = tar.nextEntry ?: break
                        val name = entry.name.removePrefix("./")
                        // "." and "./" denote dest itself, not skipped files;
                        // counting them makes the whole platform volume fail as skipped.
                        if (name.isBlank() || name == ".") {
                            if (entry.isDirectory) dest.mkdirs()
                            continue
                        }
                        val target = File(dest, name)
                        // Compare canonical paths on both sides: /data/user/0 symlinks to
                        // /data/data, so mixing absolutePath and canonicalPath rejects all entries.
                        val normalized = runCatching { target.canonicalPath }.getOrNull()
                        val targetOk = normalized != null &&
                            normalized.startsWith(basePath + File.separator)
                        if (!targetOk) { skipped.add(name); continue }
                        entries++
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 80L || entry.isDirectory) {
                            lastReport = now
                            onDetail(name, xz.compressedCount, compressedTotal)
                        }
                        when {
                            entry.isDirectory -> target.mkdirs()
                            entry.isSymbolicLink -> {
                                target.parentFile?.mkdirs()
                                runCatching { android.system.Os.remove(target.absolutePath) }
                                // Keep the relative link name verbatim and only check that
                                // the resolved target stays inside dest; rewriting ".." breaks links.
                                val linkName = entry.linkName.orEmpty()
                                val linkFile = File(linkName)
                                val resolved = runCatching {
                                    (if (linkFile.isAbsolute) linkFile else File(target.parentFile ?: dest, linkName)).canonicalPath
                                }.getOrNull()
                                val inside = resolved != null &&
                                    (resolved == basePath || resolved.startsWith(basePath + File.separator))
                                val done = if (!inside) false else runCatching {
                                    android.system.Os.symlink(linkName, target.absolutePath)
                                    true
                                }.getOrDefault(false)
                                if (!done) linkFailures.add(name)
                            }
                            else -> {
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
                    }
                    if (skipped.isNotEmpty() || linkFailures.isNotEmpty()) {
                        AppLog.log(
                            "JreManager",
                            "解压 $dest 跳过 ${skipped.size} 项 ${skipped.joinToString()} 链接失败 ${linkFailures.size} 项 ${linkFailures.joinToString()} 基准=$basePath"
                        )
                    }
                    onDetail("解压完成", compressedTotal, compressedTotal)
                }
            }
        }
        return ExtractReport(entries, skipped, linkFailures)
    }
}
