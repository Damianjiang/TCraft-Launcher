package top.tcraft.launcher

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

object ApkUpdater {

    private const val REPO = "Damianjiang/TCraft-Launcher"
    private const val API_RELEASES = "https://api.github.com/repos/$REPO/releases?per_page=30"
    // Same source set as the desktop updater: official plus the mirror pool.
    private val RACE_BASES = listOf(
        "",
        "https://gh-proxy.com/",
        "https://gh-proxy.org/",
        "https://ghfast.top/",
        "https://ghproxy.net/",
        "https://ghproxy.imciel.com/"
    )
    // The whole race is capped; stragglers are cancelled once a source wins.
    private const val RACE_TIMEOUT_MS = 10_000L
    private const val MIME_APK = "application/vnd.android.package-archive"
    private const val PROVIDER_SUFFIX = ".fileprovider"
    private const val CACHE_META = "cache.json"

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
            val releases = fetchReleases()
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
            found ?: throw IllegalStateException("没有找到 Android 版本")
        }.onFailure {
            AppLog.log("ApkUpdater", "check failed: ${it.message}")
        }
    }

    // GitHub API is slow from mainland networks, so like the desktop fetchFastest,
    // every source is queried in parallel and the first valid JSON list wins;
    // a dead mirror can no longer stall the check behind a sequential timeout.
    private fun fetchReleases(): JSONArray {
        val winner = AtomicReference<JSONArray>()
        val failure = AtomicReference<Throwable>()
        val pool = Executors.newFixedThreadPool(RACE_BASES.size) { r ->
            Thread(r, "TCL-Apk-Update-Race").apply { isDaemon = true }
        }
        try {
            for (base in RACE_BASES) {
                pool.execute {
                    try {
                        val json = fetchReleasesFrom(base)
                        if (winner.compareAndSet(null, json)) {
                            AppLog.log("ApkUpdater", "更新源自动选择：" + (base.ifBlank { "官方" }))
                        }
                    } catch (t: Throwable) {
                        failure.compareAndSet(null, t)
                    }
                }
            }
            val end = System.currentTimeMillis() + RACE_TIMEOUT_MS
            while (winner.get() == null && System.currentTimeMillis() <= end) {
                Thread.sleep(100L)
            }
            val result = winner.get()
            if (result == null) {
                throw IllegalStateException(
                    failure.get()?.message?.let { "所有更新源都没有响应（$it）" }
                        ?: "所有更新源都没有响应"
                )
            }
            return result
        } catch (e: InterruptedException) {
            throw IllegalStateException("检查更新被中断")
        } finally {
            pool.shutdownNow()
        }
    }

    // Reject non-JSON responses so a proxy error page is not treated as a release list.
    private fun fetchReleasesFrom(base: String): JSONArray {
        val connection = NetworkSettings.connection(URL(base + API_RELEASES)).apply {
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return JSONArray(body)
        } finally {
            connection.disconnect()
        }
    }

    fun cacheDir(context: Context): File = File(context.cacheDir, "update")

    /** Cached APK for this exact release, or null when absent/stale. */
    fun cachedApk(context: Context, info: Info): File? {
        val apkUrl = info.apkUrl ?: return null
        val dir = cacheDir(context)
        val file = File(dir, "TCraftLauncher-${info.versionName}.apk")
        if (!file.isFile || file.length() < 256 * 1024) return null
        val meta = runCatching {
            JSONObject(File(dir, CACHE_META).readText(Charsets.UTF_8))
        }.getOrNull() ?: return null
        if (meta.optString("version") != info.versionName) return null
        if (meta.optString("url") != apkUrl) return null
        if (meta.optLong("length", 0L) != file.length()) return null
        return file
    }

    fun deleteCached(context: Context) {
        runCatching { cacheDir(context).deleteRecursively() }
    }

    suspend fun download(
        context: Context,
        info: Info,
        onProgress: (Float, Long, Int) -> Unit = { _, _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): Result<java.io.File> = withContext(Dispatchers.IO) {
        runCatching {
            val apkUrl = info.apkUrl ?: throw IllegalStateException("该版本未提供安装包")
            val dir = cacheDir(context).apply { mkdirs() }
            dir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
            val fileName = "TCraftLauncher-${info.versionName}.apk"
            val target = File(dir, fileName)
            val expectedSha = fetchExpectedSha256(apkUrl, isCancelled)
            Downloader.fetch(
                url = apkUrl,
                target = target,
                expectedSha256 = expectedSha,
                mirrors = githubMirrors(apkUrl),
                isCancelled = isCancelled
            ) { progress ->
                val fraction = if (progress.total > 0L) {
                    (progress.bytes.toFloat() / progress.total.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                onProgress(fraction, progress.speed, progress.connections)
            }
            if (target.length() < 256 * 1024) throw IllegalStateException("安装包下载不完整")
            runCatching {
                File(dir, CACHE_META).writeText(
                    JSONObject()
                        .put("version", info.versionName)
                        .put("url", apkUrl)
                        .put("length", target.length())
                        .toString(),
                    Charsets.UTF_8
                )
            }
            onProgress(1f, 0L, 0)
            target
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

    private fun fetchExpectedSha256(apkUrl: String, isCancelled: () -> Boolean): String? {
        val shaUrl = sha256Url(apkUrl) ?: return null
        val expected = try {
            fetchSha256(shaUrl)
        } catch (e: Exception) {
            val code = Regex("HTTP (\\d+)").find(e.message.orEmpty())?.groupValues?.getOrNull(1)
            if (code == "404" || code == "410") {
                AppLog.log("ApkUpdater", "未提供 SHA-256 摘要，安装包未校验")
                return null
            }
            throw IllegalStateException("校验摘要获取失败，已中止安装：${e.message}")
        }
        if (isCancelled()) throw IllegalStateException("已取消")
        return expected
    }

    private fun sha256Url(apkUrl: String): String? {
        if (!apkUrl.endsWith(".apk", ignoreCase = true)) return null
        return "$apkUrl.sha256"
    }

    private fun fetchSha256(url: String): String {
        var last: Throwable? = null
        for (candidate in listOf(url) + githubMirrors(url)) {
            try {
                val connection = NetworkSettings.connection(URL(candidate)).apply {
                    connectTimeout = 6000
                    readTimeout = 6000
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
            } catch (t: Throwable) {
                last = t
            }
        }
        throw IllegalStateException(last?.message ?: "校验摘要获取失败")
    }

    private fun githubMirrors(url: String): List<String> {
        if (!url.contains("github.com", ignoreCase = true)) return emptyList()
        return RACE_BASES.filter { it.isNotBlank() }.map { it + url }
    }
}
