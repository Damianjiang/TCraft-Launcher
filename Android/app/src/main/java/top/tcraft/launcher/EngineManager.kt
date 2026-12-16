package top.tcraft.launcher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import java.util.Properties
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

// Chinese search engine; same dictionary format and query planning as the desktop build.
// T\tChinese\tEnglish
// P\ttype\tslug\tChinese name\tEnglish name\taliases(|)\tdirect(0/1)
// S\ttraditional\tsimplified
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
        val updated: String,
        val notes: String,
        val base: String,
        val raw: String,
        val latencyMs: Long
    )

    class Project internal constructor(
        val type: String,
        val slug: String,
        val zh: String,
        val en: String,
        val direct: Boolean
    ) {
        internal val key: String = normKey(zh)
        internal val slugKey: String = normKey(slug)
        internal val enKey: String = normKey(en)
    }

    class Plan internal constructor(
        val englishQuery: String,
        val chineseQuery: String,
        internal val direct: List<Project>,
        private val boost: Map<String, Int>,
        private val owner: Data
    ) {
        fun score(slug: String, title: String): Int {
            var best = boost[normKey(slug)] ?: 0
            val byTitle = boost[normKey(title)] ?: boost[normTitle(title)] ?: 0
            if (byTitle > best) best = byTitle
            return best
        }

        fun displayName(slug: String, title: String): String = zhNameOf(owner, slug, title)
    }

    internal class Data(
        val terms: HashMap<String, String>,
        val names: HashMap<String, Project>,
        val slugs: HashMap<String, Project>,
        val en: HashMap<String, Project>,
        val projects: List<Project>,
        val byChar: HashMap<Char, MutableList<Project>>,
        val t2s: HashMap<Char, Char>,
        val maxKey: Int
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

    fun installedUpdated(context: Context): String {
        val meta = File(dir(context), META_FILE)
        if (!meta.isFile) return ""
        return runCatching {
            val properties = Properties()
            meta.inputStream().use { properties.load(it) }
            properties.getProperty("updated", "").trim()
        }.getOrDefault("")
    }

    fun installedBytes(context: Context): Long =
        dataFile(context).length() + File(dir(context), META_FILE).length()

    // Delete the local dictionary; mirrors the desktop uninstall flow.
    fun uninstall(context: Context): Boolean {
        var ok = true
        val folder = dir(context)
        try {
            dataFile(context).delete()
            File(folder, META_FILE).delete()
            File(folder, "meta.txt").delete()
            folder.listFiles()?.forEach { child ->
                if (child.isFile && child.name.endsWith(".part")) child.delete()
            }
            if (folder.isDirectory && folder.listFiles().isNullOrEmpty()) folder.delete()
        } catch (t: Throwable) {
            ok = false
        }
        if (ok) ok = !dataFile(context).exists()
        reload()
        return ok
    }

    fun resetPrompt() {
        promptShown = false
        lastAutoCheck = 0L
    }

    // Whether the install prompt was shown during this launch.
    @Volatile
    var promptShown: Boolean = false

    fun termCount(context: Context): Int = load(context)?.terms?.size ?: 0

    fun projectCount(context: Context): Int = load(context)?.projects?.size ?: 0

    fun reload() {
        synchronized(lock) {
            data = null
            loadedVersion = -1
        }
    }

    suspend fun warmUp(context: Context) {
        withContext(Dispatchers.IO) { load(context) }
    }

    private var loadedVersion = -1

    @Volatile
    private var data: Data? = null

    private val lock = Any()

    private fun load(context: Context): Data? {
        val version = installedVersion(context)
        val current = data
        if (current != null && loadedVersion == version) return current
        if (version <= 0) return null
        synchronized(lock) {
            val again = data
            if (again != null && loadedVersion == version) return again
            val parsed = runCatching { parse(dataFile(context)) }.getOrNull() ?: return null
            loadedVersion = version
            data = parsed
            return parsed
        }
    }

    private fun parse(file: File): Data {
        val terms = HashMap<String, String>(16384)
        val names = HashMap<String, Project>(16384)
        val slugs = HashMap<String, Project>(16384)
        val en = HashMap<String, Project>(16384)
        val projects = ArrayList<Project>(12000)
        val byChar = HashMap<Char, MutableList<Project>>(1024)
        val t2s = HashMap<Char, Char>(512)
        var maxKey = 1
        GZIPInputStream(file.inputStream()).bufferedReader(Charsets.UTF_8).use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty() || line[0] == '#') continue
                val c = line.split('\t')
                if (c.size < 2) continue
                when (c[0]) {
                    "T" -> {
                        if (c.size < 3) continue
                        val key = normKey(c[1])
                        val value = c[2].trim()
                        if (key.isEmpty() || value.isEmpty()) continue
                        terms.putIfAbsent(key, value)
                        if (key.length > maxKey) maxKey = key.length
                    }
                    "P" -> {
                        if (c.size < 5) continue
                        val type = c[1].trim().lowercase()
                        val slug = c[2].trim()
                        val zh = c[3].trim()
                        val english = c[4].trim()
                        val aliases = if (c.size > 5) c[5].trim() else ""
                        val direct = c.size < 7 || c[6].trim() != "0"
                        if (type.isEmpty() || slug.isEmpty() || zh.isEmpty() || english.isEmpty()) continue
                        val project = Project(type, slug, zh, english, direct)
                        if (project.key.isEmpty()) continue
                        names.putIfAbsent(project.key, project)
                        if (aliases.isNotEmpty()) {
                            var start = 0
                            while (start <= aliases.length) {
                                var end = aliases.indexOf('|', start)
                                if (end < 0) end = aliases.length
                                val aliasKey = normKey(aliases.substring(start, end))
                                if (aliasKey.isNotEmpty()) names.putIfAbsent(aliasKey, project)
                                if (end == aliases.length) break
                                start = end + 1
                            }
                        }
                        slugs.putIfAbsent(normKey(slug), project)
                        en.putIfAbsent(normKey(english), project)
                        projects.add(project)
                        if (project.key.length >= 2) {
                            project.key.forEachIndexed { index, ch ->
                                if (project.key.indexOf(ch) == index) {
                                    byChar.getOrPut(ch) { ArrayList() }.add(project)
                                }
                            }
                        }
                        if (project.key.length > maxKey) maxKey = project.key.length
                    }
                    "S" -> {
                        if (c.size < 3 || c[1].isEmpty() || c[2].isEmpty()) continue
                        t2s[c[1][0]] = c[2][0]
                    }
                }
            }
        }
        return Data(terms, names, slugs, en, projects, byChar, t2s, maxKey)
    }

    fun hasHan(text: String?): Boolean {
        if (text.isNullOrEmpty()) return false
        for (c in text) {
            if (isHan(c)) return true
        }
        return false
    }

    fun toSimplified(text: String, context: Context): String {
        val d = load(context) ?: return text
        if (d.t2s.isEmpty()) return text
        val builder = StringBuilder(text)
        var changed = false
        for (i in text.indices) {
            val mapped = d.t2s[text[i]] ?: continue
            builder.setCharAt(i, mapped)
            changed = true
        }
        return if (changed) builder.toString() else text
    }

    // Map a UI category to the project type used by the dictionary.
    fun typeOf(category: String): String = when (category) {
        "Mod" -> "mod"
        "整合包" -> "modpack"
        "资源包" -> "resourcepack"
        "光影包" -> "shader"
        "数据包" -> "datapack"
        else -> ""
    }

    // Plan an English query from Chinese input; null when the engine is absent or the query has no Han.
    fun plan(context: Context, raw: String?, type: String = ""): Plan? {
        if (raw.isNullOrBlank()) return null
        val query = raw.trim()
        if (!hasHan(query)) return null
        val d = load(context) ?: return null
        val simplified = toSimplified(query, context)
        val key = normKey(simplified)
        if (key.isEmpty()) return null

        val boost = HashMap<String, Int>()
        val direct = ArrayList<Project>(2)
        val parts = ArrayList<String>(6)
        val exact = d.names[key]?.takeIf { typeOk(it, type) }
        if (exact != null) {
            if (exact.direct) direct.add(exact)
            boost[exact.slugKey] = 1000
            boost[exact.enKey] = 1000
        }
        var best: Project? = exact
        var bestScore = if (best == null) 0 else 2000
        val candidates = ArrayList<Project>(16)
        if (key.length >= 2) {
            val limit = minOf(d.maxKey, key.length)
            for (from in 0 until key.length - 1) {
                val maxLen = minOf(limit, key.length - from)
                for (len in 2..maxLen) {
                    val sub = key.substring(from, from + len)
                    val project = d.names[sub]
                    if (project != null && project !== exact && project.key == sub && typeOk(project, type)) {
                        addCandidate(candidates, project)
                    }
                }
            }
            d.byChar[key[0]]?.forEach { project ->
                if (project !== exact && typeOk(project, type) && project.key.contains(key)) {
                    addCandidate(candidates, project)
                }
            }
        }
        for (project in candidates) {
            var score = 500 + minOf(project.key.length, key.length) * 10
            if (project.key.length > key.length) {
                score -= minOf(8, project.key.length - key.length)
            }
            val old = boost[project.slugKey]
            if (old == null || old < score) boost[project.slugKey] = score
            val oldEn = boost[project.enKey]
            if (oldEn == null || oldEn < score) boost[project.enKey] = score
            if (score > bestScore) {
                best = project
                bestScore = score
            }
        }
        val chosen = best
        if (chosen != null && chosen !== exact) {
            boost[chosen.slugKey] = maxOf(bestScore, 900)
            boost[chosen.enKey] = maxOf(bestScore, 900)
        }

        val wholeProject = chosen != null && chosen.key == key
        if (wholeProject) {
            addPart(parts, chosen!!.en)
        } else {
            val leftover = StringBuilder()
            var i = 0
            while (i < key.length) {
                val match = longest(d, key, i, type)
                if (match == null) {
                    leftover.append(key[i])
                    i++
                    continue
                }
                if (match.first != null) {
                    val project = match.first!!
                    addPart(parts, project.en)
                    if (project.key == key && project.direct && !direct.contains(project)) direct.add(project)
                } else {
                    addPart(parts, match.second.orEmpty())
                }
                i += match.third
            }
            if (leftover.isNotEmpty()) addPart(parts, leftover.toString())
        }
        if (parts.isEmpty()) addPart(parts, query)
        var english = parts.joinToString(" ")
        if (english.length > 120) english = english.substring(0, 120)
        return Plan(english, query, direct, boost, d)
    }

    private fun typeOk(project: Project, type: String): Boolean =
        type.isEmpty() || project.type == type

    private fun addCandidate(out: MutableList<Project>, project: Project) {
        if (!out.contains(project)) out.add(project)
    }

    private fun addPart(parts: MutableList<String>, value: String?) {
        if (parts.size >= 6) return
        val text = value?.trim().orEmpty()
        if (text.isEmpty()) return
        if (parts.any { it.equals(text, ignoreCase = true) }) return
        parts.add(if (text.length > 40) text.substring(0, 40) else text)
    }

    // Return (project, term, matched length).
    private fun longest(d: Data, text: String, from: Int, type: String): Triple<Project?, String?, Int>? {
        val max = minOf(d.maxKey, text.length - from)
        for (len in max downTo 1) {
            val sub = text.substring(from, from + len)
            val project = d.names[sub]
            if (project != null && typeOk(project, type)) return Triple(project, null, len)
            val term = d.terms[sub]
            if (term != null) return Triple(null, term, len)
        }
        return null
    }

    fun zhName(context: Context, slug: String, title: String): String {
        val d = load(context) ?: return ""
        return zhNameOf(d, slug, title)
    }

    private fun zhNameOf(d: Data, slug: String, title: String): String {
        val project = d.slugs[normKey(slug)]
            ?: d.en[normKey(title)]
            ?: d.en[normTitle(title)]
        return project?.zh.orEmpty()
    }

    private fun normKey(raw: String?): String {
        if (raw == null) return ""
        val builder = StringBuilder(raw.length)
        for (original in raw) {
            var c = original
            if (c in '\uFF01'..'\uFF5E') c = (c.code - 0xFEE0).toChar()
            if (c in 'A'..'Z') c = (c.code + 32).toChar()
            if (c in 'a'..'z' || c in '0'..'9' || isHan(c)) builder.append(c)
        }
        return builder.toString()
    }

    private fun normTitle(raw: String?): String {
        val key = normKey(raw)
        return if (key.startsWith("the") && key.length > 3) key.substring(3) else key
    }

    private fun isHan(c: Char): Boolean {
        if (c in '\u4E00'..'\u9FFF') return true
        return Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN
    }

    private var lastAutoCheck = 0L

    @Volatile
    private var cancelRequested = false

    fun cancelDownload() {
        cancelRequested = true
    }

    // Callers show the loading state before invoking this.
    suspend fun latestManifest(): Manifest = withContext(Dispatchers.IO) {
        loadManifest(null)
    }

    // Match desktop checkSilently: only when installed, enabled, and at most once every 10 minutes.
    // Returns a manifest newer than the local copy, or null.
    suspend fun autoCheck(context: Context): Manifest? = withContext(Dispatchers.IO) {
        if (!LauncherPrefs.settingBool("ChineseEngineAutoCheck", true)) return@withContext null
        if (!installed(context)) return@withContext null
        val now = System.currentTimeMillis()
        if (now - lastAutoCheck < 10 * 60 * 1000L) return@withContext null
        lastAutoCheck = now
        val manifest = runCatching { loadManifest(null) }.getOrNull() ?: return@withContext null
        if (manifest.version > installedVersion(context)) manifest else null
    }

    suspend fun update(
        context: Context,
        onProgress: (Float) -> Unit = {},
        onStatus: (String) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        cancelRequested = false
        val manifest = loadManifest(onStatus)
        val current = installedVersion(context)
        if (manifest.version <= current && dataFile(context).isFile) {
            onStatus("已是最新版本 v$current")
            return@withContext current
        }
        val folder = dir(context).apply { mkdirs() }
        val urls = buildList {
            add(manifest.base + manifest.file)
            bases().forEach { base ->
                val url = base + manifest.file
                if (url !in this) add(url)
            }
        }
        var last: Throwable? = null
        urls.forEachIndexed { index, url ->
            if (cancelRequested) throw IllegalStateException("已取消")
            val temp = File(folder, "$DATA_FILE.part")
            temp.delete()
            try {
                onStatus("正在下载引擎 v${manifest.version}（${index + 1}/${urls.size}）")
                download(url, temp, manifest.size, onProgress)
                val digest = MiscService.sha256(temp)
                if (!digest.equals(manifest.sha256, ignoreCase = true)) {
                    throw IllegalStateException("引擎校验失败，请重试")
                }
                val target = dataFile(context)
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                writeMeta(folder, manifest)
                reload()
                return@withContext manifest.version
            } catch (t: Throwable) {
                last = t
                temp.delete()
            }
        }
        throw IllegalStateException(last?.message ?: "引擎下载失败，请检查网络")
    }

    private fun writeMeta(folder: File, manifest: Manifest) {
        val text = buildString {
            append("version=").append(manifest.version).append('\n')
            append("file=").append(manifest.file).append('\n')
            append("size=").append(manifest.size).append('\n')
            append("sha256=").append(manifest.sha256).append('\n')
            append("updated=").append(manifest.updated).append('\n')
            append("notes=").append(manifest.notes.replace('\n', ' ')).append('\n')
        }
        val temp = File(folder, "$META_FILE.part")
        temp.writeText(text, Charsets.UTF_8)
        val target = File(folder, META_FILE)
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
    }

    private fun bases(): List<String> {
        return when (LauncherPrefs.settingString("SystemEngineSource", "auto")) {
            "cdn" -> listOf(CDN)
            "raw" -> listOf(RAW)
            "ghfast" -> listOf(GHFAST)
            "ghproxy" -> listOf(GHPROXY)
            else -> listOf(CDN, RAW, GHFAST, GHPROXY)
        }
    }

    private fun loadManifest(onStatus: ((String) -> Unit)?): Manifest {
        onStatus?.invoke("正在读取引擎信息")
        val list = bases()
        if (list.size == 1) {
            return fetchOne(list[0]) ?: throw IllegalStateException("引擎信息格式错误")
        }
        val pool = Executors.newFixedThreadPool(list.size)
        try {
            val tasks = list.map { base ->
                Callable { runCatching { fetchOne(base) }.getOrNull() }
            }
            val futures = pool.invokeAll(tasks, 10, TimeUnit.SECONDS)
            val found = futures.mapNotNull { future ->
                if (future.isCancelled) null else runCatching { future.get() }.getOrNull()
            }.filterNotNull().minByOrNull { it.latencyMs }
            return found ?: throw IllegalStateException("无法获取引擎信息，请检查网络")
        } finally {
            pool.shutdownNow()
        }
    }

    private fun fetchOne(base: String): Manifest? {
        val started = System.currentTimeMillis()
        val text = getText(base + "version.txt?t=${System.currentTimeMillis()}")
        val latency = System.currentTimeMillis() - started
        return parse(text, base, latency)
    }

    private fun parse(text: String, base: String, latencyMs: Long): Manifest? {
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
        return Manifest(
            version = version,
            file = file,
            size = size,
            sha256 = sha,
            updated = properties.getProperty("updated", "").trim(),
            notes = properties.getProperty("notes", "").trim(),
            base = base,
            raw = text,
            latencyMs = latencyMs
        )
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

    private suspend fun download(
        url: String,
        target: File,
        expectedSize: Long,
        onProgress: (Float) -> Unit
    ) {
        val monitorId = DownloadMonitor.begin()
        try {
            Downloader.fetch(
                url = url,
                target = target,
                mirrors = emptyList(),
                isCancelled = { cancelRequested },
                timeoutMs = 15000
            ) { progress ->
                DownloadMonitor.update(monitorId, progress.bytes, progress.total, progress.connections)
                if (progress.total > 0L) {
                    onProgress((progress.bytes.toFloat() / progress.total).coerceIn(0f, 1f))
                }
            }
        } finally {
            DownloadMonitor.finish(monitorId)
        }
        if (target.length() > MAX_SIZE) throw IllegalStateException("引擎文件过大")
        if (target.length() != expectedSize) throw IllegalStateException("引擎文件大小不一致")
    }
}