package top.tcraft.launcher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.ConcurrentHashMap

object Lang {
    const val FOLLOW_SYSTEM = 3

    var mode by mutableIntStateOf(LauncherPrefs.settingInt("SystemLanguage", FOLLOW_SYSTEM))
        private set

    var version by mutableIntStateOf(0)
        private set

    private class Rule(val regex: Regex, val row: Pair<String, String>, val count: Int)

    private var tableCache: Map<String, Pair<String, String>>? = null
    private var ruleBuckets: Map<Char, List<Rule>>? = null
    private var ruleWildcard: List<Rule>? = null
    private val cache = ConcurrentHashMap<String, String>()
    private val hashPattern = Regex("#")
    private val numberPattern = Regex("\\d+")

    private val table: Map<String, Pair<String, String>>
        get() {
            tableCache?.let { return it }
            val loaded = loadTable()
            // Do not cache an empty table: it usually means prefs were not ready yet.
            if (loaded.isNotEmpty()) tableCache = loaded
            return loaded
        }

    // Templates are bucketed by their first literal character so lookups skip most regexes.
    private fun buildRules(): Map<Char, List<Rule>> {
        val entries = table.entries.filter { it.key.contains('#') }
            .sortedByDescending { it.key.length }
        val buckets = HashMap<Char, MutableList<Rule>>()
        val wild = ArrayList<Rule>()
        for (entry in entries) {
            val parts = entry.key.split('#')
            val regex = parts.joinToString("([\\s\\S]+?)") { Regex.escape(it) }.let(::Regex)
            val rule = Rule(regex, entry.value, parts.size - 1)
            val head = parts.firstOrNull().orEmpty()
            if (head.isEmpty()) wild.add(rule) else buckets.getOrPut(head[0]) { ArrayList() }.add(rule)
        }
        ruleBuckets = buckets
        ruleWildcard = wild
        return buckets
    }

    fun reloadFromPrefs() {
        mode = LauncherPrefs.settingInt("SystemLanguage", FOLLOW_SYSTEM).coerceIn(0, FOLLOW_SYSTEM)
        cache.clear()
        version++
    }

    fun switchTo(value: Int) {
        mode = value.coerceIn(0, FOLLOW_SYSTEM)
        LauncherPrefs.setSetting("SystemLanguage", mode)
        cache.clear()
        version++
    }

    fun languageLabels(): List<String> = listOf("简体中文", "English", "繁體中文", "跟随系统")

    private fun effectiveMode(): Int {
        if (mode != FOLLOW_SYSTEM) return mode
        val locale = runCatching {
            LauncherPrefs.appContext?.resources?.configuration?.locales?.get(0)
                ?: android.content.res.Resources.getSystem().configuration.locales.get(0)
        }.getOrNull() ?: return 0
        return when {
            locale.language == "zh" && (locale.country in setOf("TW", "HK", "MO") || locale.script == "Hant") -> 2
            locale.language == "zh" -> 0
            locale.language == "en" -> 1
            else -> 1
        }
    }

    fun activeMode(): Int = effectiveMode()

    fun translate(text: String): String {
        // Observe the revision so every caller re-resolves after a language switch.
        @Suppress("UNUSED_VARIABLE")
        val revision = version
        if (text.isBlank()) return text
        val active = effectiveMode()
        if (active == 0) return text
        val cacheKey = active.toString() + '|' + text
        cache[cacheKey]?.let { return it }
        val result = try {
            val key = text.trim()
            val row = table[key]
            val direct = row?.let { if (active == 1) it.first else it.second }
            if (!direct.isNullOrBlank()) {
                direct
            } else {
                translateTemplate(text, active) ?: translateNumbered(text, active) ?: text
            }
        } catch (_: Throwable) {
            text
        }
        if (cache.size > 8192) cache.clear()
        cache[cacheKey] = result
        return result
    }

    private fun translateTemplate(text: String, active: Int): String? {
        val buckets = ruleBuckets ?: buildRules()
        buckets[text[0]]?.let { list -> matchRule(list, text, active)?.let { return it } }
        val wild = ruleWildcard
        if (!wild.isNullOrEmpty()) matchRule(wild, text, active)?.let { return it }
        return null
    }

    private fun matchRule(list: List<Rule>, text: String, active: Int): String? {
        for (rule in list) {
            val match = rule.regex.matchEntire(text) ?: continue
            val value = if (active == 1) rule.row.first else rule.row.second
            if (value.isBlank()) continue
            var group = 1
            return hashPattern.replace(value) {
                if (group <= rule.count) match.groupValues[group++] else ""
            }
        }
        return null
    }

    // Match numeric variants through # templates, then restore the captured digits.
    private fun translateNumbered(text: String, active: Int): String? {
        val numbers = numberPattern.findAll(text).map { it.value }.toList()
        if (numbers.isEmpty()) return null
        val row = table[numberPattern.replace(text.trim(), "#")] ?: return null
        val value = if (active == 1) row.first else row.second
        if (value.isBlank()) return null
        var index = 0
        return hashPattern.replace(value) { numbers.getOrElse(index++) { "" } }
    }

    private fun loadTable(): Map<String, Pair<String, String>> {
        val context = LauncherPrefs.appContext ?: return emptyMap()
        return runCatching {
            val map = HashMap<String, Pair<String, String>>(4096)
            context.assets.open("langtables.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                var lineNo = 0
                lines.forEach { rawLine ->
                    lineNo++
                    val line = rawLine.replace("\uFEFF", "").trim()
                    if (line.isBlank()) return@forEach
                    val columns = line.split('\t').map { it.trim() }
                    if (columns.size < 2) {
                        android.util.Log.w("Lang", "skip line $lineNo: columns < 2")
                        return@forEach
                    }
                    val key = unescape(columns[0]).trim()
                    if (key.isBlank()) return@forEach
                    if (map.containsKey(key)) {
                        android.util.Log.w("Lang", "duplicate key at line $lineNo: $key")
                        return@forEach
                    }
                    val en = unescape(columns[1]).trim()
                    val tw = if (columns.size > 2 && columns[2].isNotBlank()) {
                        unescape(columns[2]).trim()
                    } else {
                        key
                    }
                    map[key] = en to tw
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun unescape(value: String): String = value
        .replace("\\n", "\n")
        .replace("\\t", "\t")
        .replace("\\r", "\r")
}