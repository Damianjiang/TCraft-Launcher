package top.tcraft.launcher

import android.content.Context
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.math.max

object JreManager {
    private const val REMOTE_ROOT =
        "https://raw.githubusercontent.com/FCL-Team/FoldCraftLauncher/main/FCL/src/main/jreAssets/app_runtime/java"

    private val KNOWN_HASHES = mapOf(
        "jre25/universal.tar.xz" to "8e6471a849f73b4ece16191fab24b00a83d5ad34bcd65a34139811a8f0d541cb",
        "jre25/bin-arm64.tar.xz" to "c64de04c6fc45ec381962c92ac4f72579e0818d2812cabe6f9920c5cb51dcfaf"
    )

    fun versionFor(major: Int): String = when {
        major <= 8 -> "jre8"
        major <= 17 -> "jre17"
        major <= 21 -> "jre21"
        else -> "jre25"
    }

    fun javaPath(context: Context, major: Int = 21): File =
        File(context.filesDir, "java/${versionFor(major)}/bin/java")

    fun installed(context: Context, major: Int = 21): Boolean = javaPath(context, major).isFile

    fun bundled(context: Context, major: Int = 21): Boolean {
        val version = versionFor(major)
        val arch = abiTag()
        return hasAsset(context, "jre/$version/universal.tar.xz") &&
            hasAsset(context, "jre/$version/bin-$arch.tar.xz")
    }

    fun remoteSupported(major: Int = 25): Boolean = versionFor(major) == "jre25"

    private fun abiTag(): String {
        val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        return when {
            abi.contains("arm64") -> "arm64"
            abi.startsWith("armeabi") -> "arm"
            abi.contains("x86_64") -> "x86_64"
            abi.contains("x86") -> "x86"
            else -> "arm64"
        }
    }

    fun ensure(context: Context, major: Int = 21, onProgress: (String) -> Unit): Boolean {
        val preferred = versionFor(major)
        val candidates = when {
            major <= 8 -> listOf(preferred)
            major <= 17 -> listOf(preferred, "jre21")
            else -> listOf(preferred)
        }.distinct()
        val arch = abiTag()
        for (version in candidates) {
            val root = File(context.filesDir, "java/$version")
            val java = File(root, "bin/java")
            if (java.isFile) {
                LauncherPrefs.setSetting("JavaDefaultPath", java.absolutePath)
                return true
            }
            val universalAsset = "jre/$version/universal.tar.xz"
            val platformAsset = "jre/$version/bin-$arch.tar.xz"
            if (!hasAsset(context, universalAsset) && !remoteSupported(major)) continue
            root.deleteRecursively()
            root.mkdirs()
            val ok = runCatching {
                val universal = if (hasAsset(context, universalAsset)) {
                    null
                } else {
                    onProgress("下载 Java 运行时 $version")
                    downloadRemote(context, version, "universal.tar.xz") { percent ->
                        onProgress("下载 Java $version 核心 $percent%")
                    } ?: throw IllegalStateException("Java 运行时下载失败")
                }
                onProgress("解压 Java 运行时 $version")
                if (universal != null) extractFile(universal, root) else extractAsset(context, universalAsset, root)
                if (universal != null) universal.delete()

                val platform = if (hasAsset(context, platformAsset)) {
                    null
                } else {
                    onProgress("下载 Java $version 平台库")
                    downloadRemote(context, version, "bin-$arch.tar.xz") { percent ->
                        onProgress("下载 Java $version 平台库 $percent%")
                    }
                }
                if (platform != null) {
                    onProgress("解压 $arch 平台文件")
                    extractFile(platform, root)
                    platform.delete()
                } else if (hasAsset(context, platformAsset)) {
                    onProgress("解压 $arch 平台文件")
                    extractAsset(context, platformAsset, root)
                }
                patch(root)
                java.isFile
            }.getOrDefault(false)
            if (ok) {
                LauncherPrefs.setSetting("JavaDefaultPath", java.absolutePath)
                return true
            }
            root.deleteRecursively()
        }
        return false
    }

    private fun hasAsset(context: Context, path: String): Boolean = runCatching {
        context.assets.open(path).use { true }
    }.getOrDefault(false)

    private fun downloadRemote(
        context: Context,
        version: String,
        name: String,
        onProgress: (Int) -> Unit
    ): File? {
        val target = File(context.cacheDir, "jre-download/${version}_$name")
        target.parentFile?.mkdirs()
        val proxies = listOf(
            "https://gh-proxy.com/",
            "https://ghfast.top/"
        )
        val candidates = proxies.map { "$it$REMOTE_ROOT/$version/$name" } + "$REMOTE_ROOT/$version/$name"
        var lastError: Exception? = null
        for (url in candidates) {
            val monitorId = DownloadMonitor.begin()
            var connection: HttpURLConnection? = null
            try {
                connection = NetworkSettings.connection(URL(url)).apply {
                    connectTimeout = NetworkSettings.timeoutMs()
                    readTimeout = NetworkSettings.timeoutMs()
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
                }
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                val total = max(connection.contentLengthLong, -1L)
                DownloadMonitor.setTotal(monitorId, total)
                var readTotal = 0L
                var lastPercent = -1
                connection.inputStream.use { input ->
                    FileOutputStream(target).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            readTotal += count
                            DownloadMonitor.update(monitorId, readTotal, total)
                            NetThrottle.throttle(count)
                            if (total > 0L) {
                                val percent = (readTotal * 100L / total).toInt().coerceIn(0, 100)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                    }
                }
                if (readTotal <= 0L) throw IllegalStateException("下载内容为空")
                val expected = KNOWN_HASHES["$version/$name"]
                if (expected != null && !expected.equals(sha256(target), ignoreCase = true)) {
                    throw IllegalStateException("运行时校验失败")
                }
                DownloadMonitor.finish(monitorId)
                return target
            } catch (e: Exception) {
                lastError = e
                target.delete()
            } finally {
                DownloadMonitor.finish(monitorId)
                connection?.disconnect()
            }
        }
        if (lastError != null) target.delete()
        return null
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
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

    private fun extractAsset(context: Context, asset: String, dest: File) {
        context.assets.open(asset).use { input -> extract(input, dest) }
    }

    private fun extractFile(file: File, dest: File) {
        file.inputStream().use { input -> extract(input, dest) }
    }

    private fun extract(input: InputStream, dest: File) {
        XZCompressorInputStream(input).use { xz ->
            TarArchiveInputStream(xz).use { tar ->
                while (true) {
                    val entry = tar.nextEntry ?: break
                    val name = entry.name.removePrefix("./")
                    if (name.isBlank() || name.contains("..")) continue
                    val target = File(dest, name)
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else if (entry.isSymbolicLink) {
                        target.parentFile?.mkdirs()
                        runCatching {
                            android.system.Os.symlink(entry.linkName, target.absolutePath)
                        }
                    } else {
                        target.parentFile?.mkdirs()
                        FileOutputStream(target).use { output -> tar.copyTo(output) }
                        if (name.startsWith("bin/") || (entry.mode and 0b001001001) != 0) {
                            target.setExecutable(true, false)
                        }
                    }
                }
            }
        }
    }
}
