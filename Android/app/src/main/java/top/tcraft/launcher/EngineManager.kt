package top.tcraft.launcher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Properties

object EngineManager {
    private const val CDN = "https://cdn.jsdelivr.net/gh/Damianjiang/TCraft-Launcher@main/engine/"
    private const val RAW = "https://raw.githubusercontent.com/Damianjiang/TCraft-Launcher/main/engine/"
    private const val GHFAST = "https://ghfast.top/https://raw.githubusercontent.com/Damianjiang/TCraft-Launcher/main/engine/"
    private const val GHPROXY = "https://gh-proxy.com/https://raw.githubusercontent.com/Damianjiang/TCraft-Launcher/main/engine/"
    private const val DATA_FILE = "zh-engine.tsv.gz"
    private const val META_FILE = "version.txt"
    private const val MAX_SIZE = 4L * 1024 * 1024

    data class Manifest(
        val version: Int,
        val file: String,
        val size: Long,
        val sha256: String,
        val notes: String,
        val base: String,
        val raw: String
    )

    fun dir(context: Context): File = File(context.filesDir, "engine")

    fun dataFile(context: Context): File = File(dir(context), DATA_FILE)

    fun installedVersion(context: Context): Int {
        val data = dataFile(context)
        if (!data.isFile || data.length() == 0L) return 0
        val meta = File(dir(context), META_FILE)
        if (!meta.isFile) return 0
        return runCatching {
            val properties = Properties()
            meta.inputStream().use { properties.load(it) }
            properties.getProperty("version", "0").trim().toIntOrNull() ?: 0
        }.getOrDefault(0)
    }

    fun installed(context: Context): Boolean = installedVersion(context) > 0 && dataFile(context).isFile

    private var cachedVersion = -1
    private var cachedTerms: Map<String, String> = emptyMap()
    private var autoChecked = false

    suspend fun autoCheck(context: Context) {
        if (autoChecked) return
        autoChecked = true
        if (!LauncherPrefs.settingBool("ChineseEngineAutoCheck", true)) return
        if (!installed(context)) return
        update(context) {}
    }

    fun translate(context: Context, query: String): String {
        if (query.isBlank()) return query
        val version = installedVersion(context)
        if (version <= 0) return query
        if (version != cachedVersion) {
            cachedVersion = version
            cachedTerms = loadTerms(context)
        }
        if (cachedTerms.isEmpty()) return query
        var result = query
        cachedTerms.keys.sortedByDescending { it.length }.forEach { key ->
            result = result.replace(key, cachedTerms[key].orEmpty(), ignoreCase = true)
        }
        return result
    }

    private fun loadTerms(context: Context): Map<String, String> {
        val terms = LinkedHashMap<String, String>()
        runCatching {
            java.util.zip.GZIPInputStream(dataFile(context).inputStream()).bufferedReader(Charsets.UTF_8).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank() || line.startsWith("#")) continue
                    val cells = line.split('\t')
                    if (cells.size >= 3 && cells[0] == "T") {
                        val key = cells[1].trim()
                        val english = cells[2].trim()
                        if (key.isNotBlank() && english.isNotBlank()) terms.putIfAbsent(key, english)
                    }
                }
            }
        }
        return terms
    }

    suspend fun update(context: Context, onStatus: (String) -> Unit): Int = withContext(Dispatchers.IO) {
        val manifest = fetchManifest(onStatus)
        val current = installedVersion(context)
        if (manifest.version <= current && dataFile(context).isFile) {
            onStatus("已是最新版本 v$current")
            return@withContext current
        }
        onStatus("正在下载引擎 v${manifest.version}")
        val folder = dir(context).apply { mkdirs() }
        val temp = File(folder, "$DATA_FILE.part")
        temp.delete()
        download(manifest.base + manifest.file, temp, manifest.size)
        val digest = sha256(temp)
        if (!digest.equals(manifest.sha256, ignoreCase = true)) {
            temp.delete()
            throw IllegalStateException("引擎校验失败，请重试")
        }
        val target = dataFile(context)
        if (temp.renameTo(target)) {
            temp.delete()
        } else {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        File(folder, META_FILE).writeText(manifest.raw, Charsets.UTF_8)
        manifest.version
    }

    private fun fetchManifest(onStatus: (String) -> Unit): Manifest {
        val preferred = LauncherPrefs.settingString("SystemEngineSource", "auto")
        val bases = when (preferred) {
            "cdn" -> listOf(CDN)
            "raw" -> listOf(RAW)
            "ghfast" -> listOf(GHFAST)
            "ghproxy" -> listOf(GHPROXY)
            else -> listOf(CDN, RAW, GHFAST, GHPROXY)
        }
        var last: Throwable? = null
        for (base in bases) {
            try {
                onStatus("正在读取引擎信息")
                val text = getText(base + "version.txt?t=${System.currentTimeMillis()}")
                val manifest = parse(text, base) ?: throw IllegalStateException("引擎信息格式错误")
                return manifest
            } catch (t: Throwable) {
                last = t
            }
        }
        throw IllegalStateException("无法获取引擎信息：${last?.message.orEmpty()}")
    }

    private fun parse(text: String, base: String): Manifest? {
        if (text.isBlank() || text.length > 64 * 1024) return null
        val properties = Properties()
        properties.load(text.reader())
        val version = properties.getProperty("version", "0").trim().toIntOrNull() ?: return null
        val size = properties.getProperty("size", "0").trim().toLongOrNull() ?: return null
        val file = properties.getProperty("file", "").trim()
        val sha = properties.getProperty("sha256", "").trim().lowercase()
        if (version < 1 || size < 1 || size > MAX_SIZE) return null
        if (!file.matches(Regex("[A-Za-z0-9._-]{1,64}\\.gz"))) return null
        if (!sha.matches(Regex("[0-9a-f]{64}"))) return null
        return Manifest(version, file, size, sha, properties.getProperty("notes", "").trim(), base, text)
    }

    private fun getText(url: String): String {
        val connection = NetworkSettings.connection(URL(url)).apply {
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun download(url: String, target: File, expectedSize: Long) {
        val connection = NetworkSettings.connection(URL(url)).apply {
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            target.parentFile?.mkdirs()
            FileOutputStream(target).use { output ->
                connection.inputStream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        total += count
                        NetThrottle.throttle(count)
                        if (total > MAX_SIZE) throw IllegalStateException("引擎文件过大")
                    }
                    if (total != expectedSize) throw IllegalStateException("引擎文件大小不一致")
                }
            }
        } finally {
            connection.disconnect()
        }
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
}

