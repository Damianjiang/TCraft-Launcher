package top.tcraft.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import org.json.JSONObject
import top.tcraft.launcher.ui.components.RemoteIcons
import top.tcraft.launcher.ui.components.clearSkin3DCache
import top.tcraft.launcher.ui.components.invalidateAvatars
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.net.URL

object MiscService {
    const val REPO = "Damianjiang/TCraft-Launcher"
    private const val CONTENT_HOST = "https://launchercontent.mojang.com"

    data class ApkRelease(
        val version: String,
        val url: String,
        val name: String,
        val notes: String = "",
        val pageUrl: String = ""
    )

    private var startupChecked = false

    fun isNewer(remote: String, current: String): Boolean = compareVersion(remote, current) > 0

    private fun compareVersion(remote: String, current: String): Int {
        val remoteParts = remote.removePrefix("v").removeSuffix("-android")
            .split('.', '-', '+').mapNotNull { it.toIntOrNull() }
        val currentParts = current.removePrefix("v").removeSuffix("-android")
            .split('.', '-', '+').mapNotNull { it.toIntOrNull() }
        val size = maxOf(remoteParts.size, currentParts.size)
        for (index in 0 until size) {
            val left = remoteParts.getOrElse(index) { 0 }
            val right = currentParts.getOrElse(index) { 0 }
            if (left != right) return left.compareTo(right)
        }
        return 0
    }

    suspend fun startupUpdate(): ApkRelease? {
        if (startupChecked) return null
        startupChecked = true
        if (!LauncherPrefs.settingBool("CheckUpdateOnStartup", true)) return null
        val release = latestApk() ?: return null
        return release.takeIf { isNewer(it.version, BuildConfig.VERSION_NAME) }
    }

    private fun directorySize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    private fun cacheDirs(context: Context): List<File> = listOfNotNull(
        context.cacheDir,
        context.externalCacheDir
    )

    fun cacheSize(context: Context): Long = cacheDirs(context).sumOf { directorySize(it) }

    fun codeCacheSize(context: Context): Long = directorySize(context.codeCacheDir)

    fun clearCache(context: Context): Long {
        val before = cacheSize(context)
        cacheDirs(context).forEach { dir ->
            dir.listFiles()?.forEach { child ->
                runCatching { child.deleteRecursively() }
            }
        }
        runCatching { File(context.filesDir, "downloadCache").deleteRecursively() }
        VersionRepository.clearMemoryCache()
        RemoteIcons.clearMemory()
        invalidateAvatars()
        clearSkin3DCache()
        return (before - cacheSize(context)).coerceAtLeast(0L)
    }

    fun clearCodeCache(context: Context): Long {
        val before = codeCacheSize(context)
        context.codeCacheDir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
        return (before - codeCacheSize(context)).coerceAtLeast(0L)
    }

    suspend fun latestApk(): ApkRelease? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val releases = org.json.JSONArray(
                get("https://api.github.com/repos/$REPO/releases?per_page=30")
            )
            for (index in 0 until releases.length()) {
                val root = releases.optJSONObject(index) ?: continue
                if (root.optBoolean("draft")) continue
                val tag = root.optString("tag_name").removePrefix("v")
                if (!tag.contains("android", true)) continue
                val notes = root.optString("body")
                val pageUrl = root.optString("html_url")
                val assets = root.optJSONArray("assets") ?: continue
                var fallback: ApkRelease? = null
                for (i in 0 until assets.length()) {
                    val item = assets.optJSONObject(i) ?: continue
                    val name = item.optString("name")
                    val url = item.optString("browser_download_url")
                    if (!name.endsWith(".apk", true) || url.isBlank()) continue
                    val release = ApkRelease(tag, url, name, notes, pageUrl)
                    if (name.contains("android", true)) return@runCatching release
                    if (fallback == null) fallback = release
                }
                fallback?.let { return@runCatching it }
            }
            null
        }.getOrNull()
    }

    suspend fun downloadApk(context: Context, release: ApkRelease, onProgress: (Int) -> Unit): File =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val target = File(context.cacheDir, "update-${release.version}.apk")
            val connection = NetworkSettings.connection(URL(release.url)).apply {
                connectTimeout = NetworkSettings.timeoutMs()
                readTimeout = NetworkSettings.timeoutMs()
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/octet-stream")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("下载失败 HTTP $code")
                val total = connection.contentLengthLong
                var read = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(target).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            read += count
                            NetThrottle.throttle(count)
                            if (total > 0) onProgress(((read * 100) / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
                if (target.length() < 1024 * 1024) throw IllegalStateException("安装包下载不完整")
                target
            } finally {
                connection.disconnect()
            }
        }

    fun installApk(context: Context, file: File): Boolean = runCatching {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        true
    }.getOrDefault(false)

    suspend fun latestRelease(): Pair<String, String>? {
        val release = latestApk() ?: return null
        val pageUrl = release.pageUrl.ifBlank { "https://github.com/$REPO/releases" }
        return release.version to pageUrl
    }

    suspend fun news(): List<NewsItem> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val root = JSONObject(get("https://launchercontent.mojang.com/v2/news.json"))
            val entries = root.optJSONArray("entries") ?: return@runCatching emptyList()
            val list = ArrayList<NewsItem>()
            for (i in 0 until entries.length()) {
                val item = entries.optJSONObject(i) ?: continue
                // news image is relative to the content host
                val image = item.optJSONObject("newsPageImage")?.optString("url").orEmpty()
                    .ifBlank { item.optJSONObject("playPageImage")?.optString("url").orEmpty() }
                list.add(
                    NewsItem(
                        title = item.optString("title"),
                        category = item.optString("category"),
                        date = item.optString("date").take(10),
                        summary = item.optString("tagline").ifBlank { item.optString("text") },
                        link = item.optString("readMoreLink"),
                        image = when {
                            image.isBlank() -> ""
                            image.startsWith("http") -> image
                            else -> CONTENT_HOST + image
                        }
                    )
                )
            }
            list
        }.getOrElse { emptyList() }
    }

    fun openUrl(context: Context, url: String): Boolean {
        if (url.isBlank()) return false
        return runCatching {
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
            )
            true
        }.getOrDefault(false)
    }

    private fun get(url: String): String {
        val connection = NetworkSettings.connection(URL(url)).apply {
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
    fun sha256(file: File): String {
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
}

data class NewsItem(
    val title: String,
    val category: String,
    val date: String,
    val summary: String,
    val link: String,
    val image: String = ""
)
