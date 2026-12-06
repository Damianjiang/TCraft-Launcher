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

    fun switchTo(value: Int) {
        mode = value.coerceIn(0, 3)
        LauncherPrefs.setSetting("SystemLanguage", mode)
        version++
    }

    private fun effectiveMode(): Int {
        if (mode != 3) return mode
        val locale = android.content.res.Resources.getSystem().configuration.locales.get(0)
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
        val row = table[text] ?: return text
        val value = if (active == 1) row.first else row.second
        return value.ifBlank { text }
    }

    private fun loadTable(): Map<String, Pair<String, String>> {
        val context = LauncherPrefs.appContext ?: return emptyMap()
        return runCatching {
            val map = HashMap<String, Pair<String, String>>(4096)
            context.assets.open("langtables.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    if (line.isBlank() || line.startsWith("\uFEFF")) return@forEach
                    val columns = line.split('\t')
                    if (columns.size < 2) return@forEach
                    val key = unescape(columns[0])
                    if (key.isBlank() || map.containsKey(key)) return@forEach
                    val en = unescape(columns[1])
                    val tw = if (columns.size > 2 && columns[2].isNotBlank()) unescape(columns[2]) else key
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
