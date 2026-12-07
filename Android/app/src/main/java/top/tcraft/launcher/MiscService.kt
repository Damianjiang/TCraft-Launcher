package top.tcraft.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object MiscService {
    const val REPO = "Damianjiang/TCraft-Launcher"

    data class ApkRelease(val version: String, val url: String, val name: String, val notes: String = "")

    fun cacheSize(context: Context): Long {
        val dir = context.cacheDir
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun clearCache(context: Context): Long {
        val before = cacheSize(context)
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        val external = context.externalCacheDir
        external?.listFiles()?.forEach { it.deleteRecursively() }
        return before - cacheSize(context)
    }

    suspend fun latestApk(): ApkRelease? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val root = JSONObject(get("https://api.github.com/repos/$REPO/releases/latest"))
            val tag = root.optString("tag_name").removePrefix("v")
            val notes = root.optString("body")
            val assets = root.optJSONArray("assets") ?: return@runCatching null
            var fallback: ApkRelease? = null
            for (i in 0 until assets.length()) {
                val item = assets.optJSONObject(i) ?: continue
                val name = item.optString("name")
                val url = item.optString("browser_download_url")
                if (!name.endsWith(".apk", true) || url.isBlank()) continue
                val release = ApkRelease(tag, url, name, notes)
                if (name.contains("android", true)) return@runCatching release
                if (fallback == null) fallback = release
            }
            fallback
        }.getOrNull()
    }

    suspend fun downloadApk(context: Context, release: ApkRelease, onProgress: (Int) -> Unit): File =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val target = File(context.cacheDir, "update-${release.version}.apk")
            val connection = (URL(release.url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000
                readTimeout = 60000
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

    suspend fun latestRelease(): Pair<String, String>? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val root = JSONObject(get("https://api.github.com/repos/$REPO/releases/latest"))
            val tag = root.optString("tag_name").removePrefix("v")
            val url = root.optString("html_url")
            if (tag.isBlank()) null else tag to url
        }.getOrNull()
    }

    suspend fun news(): List<NewsItem> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val root = JSONObject(get("https://launchercontent.mojang.com/v2/news.json"))
            val entries = root.optJSONArray("entries") ?: return@runCatching emptyList()
            val list = ArrayList<NewsItem>()
            for (i in 0 until entries.length()) {
                val item = entries.optJSONObject(i) ?: continue
                list.add(
                    NewsItem(
                        title = item.optString("title"),
                        category = item.optString("category"),
                        date = item.optString("date").take(10),
                        summary = item.optString("tagline").ifBlank { item.optString("text") },
                        link = item.optString("readMoreLink")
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

    fun installedPlugins(context: Context): List<File> {
        val dir = File(context.filesDir, "plugins").apply { mkdirs() }
        return dir.listFiles()?.filter { it.isFile && it.name.endsWith(".jar") }
            ?.sortedBy { it.name.lowercase() }.orEmpty()
    }

    private fun get(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/1.5.5")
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
}

data class NewsItem(
    val title: String,
    val category: String,
    val date: String,
    val summary: String,
    val link: String
)
