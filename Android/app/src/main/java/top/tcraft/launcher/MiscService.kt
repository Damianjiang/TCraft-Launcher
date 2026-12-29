package top.tcraft.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONObject
import top.tcraft.launcher.ui.components.RemoteIcons
import top.tcraft.launcher.ui.components.clearSkin3DCache
import top.tcraft.launcher.ui.components.invalidateAvatars
import java.io.File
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

    private fun directorySize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    private val cleanupLock = Any()

    private fun cacheDirs(context: Context): List<File> {
        val dirs = LinkedHashSet<File>()
        dirs.add(context.cacheDir)
        for (dir in context.externalCacheDirs) if (dir != null) dirs.add(dir)
        return dirs.toList()
    }

    private fun downloadCacheDirs(context: Context): List<File> =
        listOfNotNull(
            File(context.filesDir, "downloadCache"),
            context.getExternalFilesDir("Download")
        ).distinctBy { it.absolutePath }

    private fun allCacheDirs(context: Context): List<File> =
        (cacheDirs(context) + downloadCacheDirs(context)).distinctBy { it.absolutePath }

    fun cacheSize(context: Context): Long = allCacheDirs(context).sumOf { directorySize(it) }

    fun codeCacheSize(context: Context): Long = directorySize(context.codeCacheDir)

    private fun deleteContents(dir: File): Long = runCatching {
        var freed = 0L
        dir.listFiles()?.forEach { child -> freed += deleteTree(child) }
        freed
    }.getOrDefault(0L)

    private fun deleteTree(file: File): Long {
        if (file.name == ApkUpdater.CHECK_CACHE) return 0L
        if (file.isDirectory) {
            var freed = 0L
            file.listFiles()?.forEach { freed += deleteTree(it) }
            runCatching { file.delete() }
            return freed
        }
        val size = file.length()
        return if (runCatching { file.delete() }.getOrDefault(false)) size else 0L
    }

    fun clearCache(context: Context): Long = synchronized(cleanupLock) {
        val freed = allCacheDirs(context).sumOf { deleteContents(it) }
        VersionRepository.clearMemoryCache()
        RemoteIcons.clearMemory()
        invalidateAvatars()
        clearSkin3DCache()
        freed
    }

    // Report stale cache files without deleting anything.
    fun scanJunk(context: Context): Pair<Long, Long> {
        val cutoff = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        var count = 0L
        var size = 0L
        for (root in allCacheDirs(context)) {
            if (!root.isDirectory) continue
            runCatching {
                root.walkTopDown().maxDepth(4).forEach { file ->
                    if (!file.isFile) return@forEach
                    val lower = file.name.lowercase(java.util.Locale.ROOT)
                    val junk = lower.endsWith(".tmp") || lower.endsWith(".part") ||
                        file.length() == 0L || file.lastModified() < cutoff
                    if (junk) {
                        count++
                        size += file.length()
                    }
                }
            }
        }
        return count to size
    }

    // Android has no system-wide memory purge; release in-process caches only.
    fun freeMemory() {
        VersionRepository.clearMemoryCache()
        RemoteIcons.clearMemory()
        invalidateAvatars()
        clearSkin3DCache()
        Runtime.getRuntime().gc()
    }

    fun clearCodeCache(context: Context): Long = synchronized(cleanupLock) {
        deleteContents(context.codeCacheDir)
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

    suspend fun news(): List<NewsItem> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val root = JSONObject(get("https://launchercontent.mojang.com/v2/news.json"))
            val entries = root.optJSONArray("entries") ?: return@runCatching emptyList()
            val list = ArrayList<NewsItem>()
            for (i in 0 until entries.length()) {
                val item = entries.optJSONObject(i) ?: continue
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
    fun sha256(file: File): String = Digests.sha256(file)
}

data class NewsItem(
    val title: String,
    val category: String,
    val date: String,
    val summary: String,
    val link: String,
    val image: String = ""
)
