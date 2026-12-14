package top.tcraft.launcher

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

object Lang {
    var mode by mutableIntStateOf(LauncherPrefs.settingInt("SystemLanguage", 0))
        private set

    var version by mutableIntStateOf(0)
        private set

    private val table: Map<String, Pair<String, String>> by lazy { loadTable() }

    private val templates: List<Triple<Regex, Pair<String, String>, Int>> by lazy {
        table.entries.filter { it.key.contains('#') }
            .sortedByDescending { it.key.length }
            .map { entry ->
            val parts = entry.key.split('#')
            val regex = parts.joinToString("([\\s\\S]+?)") { Regex.escape(it) }.let(::Regex)
            Triple(regex, entry.value, parts.size - 1)
        }
    }

    fun switchTo(value: Int) {
        mode = value.coerceIn(0, 3)
        LauncherPrefs.setSetting("SystemLanguage", mode)
        version++
    }

    private fun effectiveMode(): Int {
        if (mode != 3) return mode
        val locale = runCatching {
            android.content.res.Resources.getSystem().configuration.locales.get(0)
        }.getOrNull() ?: return 0
        return when {
            locale.language == "zh" && (locale.country == "TW" || locale.country == "HK") -> 2
            locale.language == "zh" -> 0
            locale.language == "en" -> 1
            else -> 0
        }
    }

    fun activeMode(): Int = effectiveMode()

    fun translate(text: String): String {
        val active = effectiveMode()
        if (active == 0 || text.isBlank()) return text
        val key = text.trim()
        table[key]?.let { row ->
            val value = if (active == 1) row.first else row.second
            if (value.isNotBlank()) return value
        }
        translateTemplate(text, active)?.let { return it }
        return translateNumbered(text, active) ?: text
    }

    private fun translateTemplate(text: String, active: Int): String? {
        for ((regex, row, count) in templates) {
            val match = regex.matchEntire(text) ?: continue
            val value = if (active == 1) row.first else row.second
            if (value.isBlank()) continue
            var group = 1
            return Regex("#").replace(value) {
                if (group <= count) match.groupValues[group++] else ""
            }
        }
        return null
    }

    private val numberPattern = Regex("\\d+")

    // Match numeric variants through # templates, then restore the captured digits.
    private fun translateNumbered(text: String, active: Int): String? {
        val numbers = numberPattern.findAll(text).map { it.value }.toList()
        if (numbers.isEmpty()) return null
        val row = table[numberPattern.replace(text.trim(), "#")] ?: return null
        val value = if (active == 1) row.first else row.second
        if (value.isBlank()) return null
        var index = 0
        return Regex("#").replace(value) { numbers.getOrElse(index++) { "" } }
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
