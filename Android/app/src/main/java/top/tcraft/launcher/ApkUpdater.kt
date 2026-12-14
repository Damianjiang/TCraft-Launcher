package top.tcraft.launcher

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.URL

object ApkUpdater {

    private const val REPO = "Damianjiang/TCraft-Launcher"
    private const val API_RELEASES = "https://api.github.com/repos/$REPO/releases?per_page=30"
    private const val MIME_APK = "application/vnd.android.package-archive"
    private const val PROVIDER_SUFFIX = ".fileprovider"

    data class Info(
        val versionName: String,
        val tag: String,
        val notes: String,
        val pageUrl: String,
        val apkUrl: String?,
        val newer: Boolean
    )

    suspend fun check(context: Context): Result<Info> = withContext(Dispatchers.IO) {
        runCatching {
            val connection = NetworkSettings.connection(URL(API_RELEASES)).apply {
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("检查更新失败 HTTP $code")
                val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val releases = JSONArray(body)
                var found: Info? = null
                for (index in 0 until releases.length()) {
                    val root = releases.optJSONObject(index) ?: continue
                    if (root.optBoolean("draft")) continue
                    val tag = root.optString("tag_name").trim()
                    if (!tag.endsWith("-android", ignoreCase = true)) continue
                    val notes = root.optString("body").orEmpty()
                    val pageUrl = root.optString("html_url")
                        .ifBlank { "https://github.com/$REPO/releases" }
                    val assets = root.optJSONArray("assets")
                    var apkUrl: String? = null
                    if (assets != null) {
                        for (assetIndex in 0 until assets.length()) {
                            val item = assets.optJSONObject(assetIndex) ?: continue
                            val name = item.optString("name")
                            val url = item.optString("browser_download_url")
                            if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                                apkUrl = url
                                break
                            }
                        }
                    }
                    val versionName = tag.removePrefix("v").removeSuffix("-android")
                    found = Info(
                        versionName = versionName,
                        tag = tag,
                        notes = notes,
                        pageUrl = pageUrl,
                        apkUrl = apkUrl,
                        newer = isNewer(versionName, BuildConfig.VERSION_NAME)
                    )
                    break
                }
                val result = found ?: throw IllegalStateException("没有找到 Android 版本")
                result
            } finally {
                connection.disconnect()
            }
        }.onFailure {
            AppLog.log("ApkUpdater", "check failed: ${it.message}")
        }
    }

    suspend fun download(
        context: Context,
        info: Info,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean = { false }
    ): Result<java.io.File> = withContext(Dispatchers.IO) {
        runCatching {
            val apkUrl = info.apkUrl ?: throw IllegalStateException("该版本未提供安装包")
            val dir = File(context.cacheDir, "update").apply { mkdirs() }
            dir.listFiles()?.forEach { runCatching { it.delete() } }
            val fileName = "TCraftLauncher-${info.versionName}.apk"
            val target = File(dir, fileName)
            val part = File(dir, "$fileName.part")

            val connection = NetworkSettings.connection(URL(apkUrl)).apply {
                setRequestProperty("Accept", "application/octet-stream")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("下载失败 HTTP $code")
                val total = connection.contentLengthLong
                var read = 0L
                FileOutputStream(part).use { output ->
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (isCancelled()) throw IllegalStateException("已取消")
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            read += count
                            NetThrottle.throttle(count)
                            if (total > 0) onProgress((read.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                if (part.length() < 256 * 1024) throw IllegalStateException("安装包下载不完整")
                verifySha256(part, apkUrl, isCancelled)
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) throw IllegalStateException("安装包就位失败")
                onProgress(1f)
                target
            } finally {
                connection.disconnect()
            }
        }.onFailure {
            AppLog.log("ApkUpdater", "download failed: ${it.message}")
            runCatching { File(context.cacheDir, "update").listFiles()?.forEach { it.delete() } }
        }
    }

    fun install(context: Context, apk: java.io.File): Boolean {
        if (!apk.isFile) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, context.packageName + PROVIDER_SUFFIX, apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, MIME_APK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrElse {
            AppLog.log("ApkUpdater", "install failed: ${it.message}")
            false
        }
    }

    private fun isNewer(remote: String, current: String): Boolean = compare(remote, current) > 0

    private fun compare(remote: String, current: String): Int {
        val left = remote.removePrefix("v").removeSuffix("-android")
            .split('.', '-', '+').mapNotNull { it.toIntOrNull() }
        val right = current.removePrefix("v").removeSuffix("-android")
            .split('.', '-', '+').mapNotNull { it.toIntOrNull() }
        val size = maxOf(left.size, right.size)
        for (index in 0 until size) {
            val a = left.getOrElse(index) { 0 }
            val b = right.getOrElse(index) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }

    private fun verifySha256(file: File, apkUrl: String, isCancelled: () -> Boolean) {
        val shaUrl = sha256Url(apkUrl) ?: return
        val expected = try {
            fetchSha256(shaUrl)
        } catch (e: Exception) {
            val code = Regex("HTTP (\\d+)").find(e.message.orEmpty())?.groupValues?.getOrNull(1)
            if (code == "404" || code == "410") {
                AppLog.log("ApkUpdater", "未提供 SHA-256 摘要，安装包未校验")
                return
            }
            throw IllegalStateException("校验摘要获取失败，已中止安装：${e.message}")
        }
        if (isCancelled()) throw IllegalStateException("已取消")
        val actual = MiscService.sha256(file)
        if (!actual.equals(expected, ignoreCase = true)) {
            runCatching { file.delete() }
            throw IllegalStateException("SHA-256 校验失败")
        }
    }

    private fun sha256Url(apkUrl: String): String? {
        if (!apkUrl.endsWith(".apk", ignoreCase = true)) return null
        return "$apkUrl.sha256"
    }

    private fun fetchSha256(url: String): String {
        val connection = NetworkSettings.connection(URL(url)).apply {
            setRequestProperty("Accept", "text/plain")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("校验文件 HTTP $code")
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val digest = text.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
            if (!digest.matches("[0-9a-fA-F]{64}".toRegex())) throw IllegalStateException("校验值格式无效")
            return digest.lowercase()
        } finally {
            connection.disconnect()
        }
    }
}
