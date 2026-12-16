package top.tcraft.launcher

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

// Expected digests come from GitHub's tree API, so they follow upstream
// changes instead of being maintained as a local table.
object JreManifest {
    private const val API =
        "https://api.github.com/repos/FCL-Team/FoldCraftLauncher/contents/FCL/src/main/jreAssets/app_runtime/java"
    private const val TTL_MS = 6 * 60 * 60 * 1000L
    private const val FAIL_TTL_MS = 10 * 60 * 1000L

    data class Entry(val size: Long, val gitSha1: String)

    private val cache = ConcurrentHashMap<String, Pair<Long, Map<String, Entry>>>()

    fun entries(version: String, force: Boolean = false): Map<String, Entry> {
        val now = System.currentTimeMillis()
        val hit = cache[version]
        val ttl = if (hit != null && hit.second.isEmpty()) FAIL_TTL_MS else TTL_MS
        if (!force && hit != null && now - hit.first < ttl) return hit.second
        val fresh = runCatching { fetch(version) }.getOrNull()
        if (fresh != null) {
            cache[version] = now to fresh
            return fresh
        }
        // Cache the failure too, otherwise every retry waits for the same timeout.
        if (hit == null) cache[version] = now to emptyMap()
        return hit?.second ?: emptyMap()
    }

    fun cached(version: String): Map<String, Entry>? = cache[version]?.second

    private fun fetch(version: String): Map<String, Entry>? {
        val body = get("$API/$version?ref=main") ?: return null
        val array = JSONArray(body)
        val out = HashMap<String, Entry>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (item.optString("type") != "file") continue
            val name = item.optString("name")
            val size = item.optLong("size")
            val sha = item.optString("sha")
            if (name.isBlank() || size <= 0L || sha.length != 40) continue
            out[name] = Entry(size, sha)
        }
        return out
    }

    private fun get(url: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = NetworkSettings.connection(URL(url)).apply {
                connectTimeout = 5000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "TCraft-Launcher")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                AppLog.log("JreManifest", "上游摘要 HTTP $code")
                return null
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            AppLog.log("JreManifest", "上游摘要获取失败：${e.javaClass.simpleName}")
            null
        } finally {
            connection?.disconnect()
        }
    }
}