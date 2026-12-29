package top.tcraft.launcher

import java.io.File
import java.util.Locale

object GameLanguage {
    const val FOLLOW = "follow"
    const val OFF = "off"

    private val CODE = Regex("[a-z]{2,3}_[a-z]{2}|lzh")
    private val MC_VERSION = Regex("(?:^|[^0-9A-Za-z])1\\.(\\d+)(?:\\.(\\d+))?")
    private val MODERN_VERSION = Regex("^\\d{2,}\\.\\d+(?:\\.\\d+)?.*")
    private val BAD_SNAPSHOT = Regex("13w(1[6-9]|2[0-3])[ab]?")

    private val markerRelPath = "TCL/.game-language-done"

    val CHOICES: List<Pair<String, String>> = listOf(
        "zh_cn" to "简体中文",
        "zh_tw" to "繁體中文",
        "en_us" to "English",
        "ja_jp" to "日本語",
        "ko_kr" to "한국어",
        "ru_ru" to "Русский",
        "de_de" to "Deutsch",
        "fr_fr" to "Français",
        "es_es" to "Español"
    )

    fun launcherCode(): String = when (Lang.activeMode()) {
        1 -> "en_us"
        2 -> "zh_tw"
        else -> "zh_cn"
    }

    fun known(code: String?): Boolean = code != null && CODE.matches(code)

    private fun effectiveCode(instance: InstanceRef?): String {
        val raw = instance?.let { InstanceConfig.gameLanguage(it.name) } ?: FOLLOW
        val value = raw.ifBlank { FOLLOW }
        if (value == OFF) return ""
        if (value != FOLLOW) return if (known(value)) value else ""
        if (LauncherPrefs.settingBool("DisableAutoGameOptions", false) ||
            !LauncherPrefs.settingBool("ToolHelpChinese", true)
        ) return ""
        return launcherCode()
    }

    class InstanceRef(val name: String, val version: String)

    fun codeForVersion(code: String, version: String): String {
        if (!known(code)) return ""
        val v = version.trim().lowercase(Locale.ROOT)
        if (v.isEmpty() || BAD_SNAPSHOT.containsMatchIn(v)) return ""
        val m = MC_VERSION.find(v)
        if (m != null) {
            val minor = m.groupValues[1].toIntOrNull() ?: 0
            val patch = m.groupValues[2].toIntOrNull() ?: 0
            if (minor < 4 || (minor == 4 && patch < 2)) return ""
            return if (minor < 11) upperRegion(code) else code
        }
        return if (MODERN_VERSION.matches(v)) code else ""
    }

    private fun upperRegion(code: String): String {
        val i = code.indexOf('_')
        if (i < 0 || i + 1 >= code.length) return code
        return code.substring(0, i + 1) + code.substring(i + 1).uppercase(Locale.ROOT)
    }

    private fun initialized(run: File): Boolean {
        return File(run, "options.txt").isFile || File(run, markerRelPath).isFile
    }

    // A config/options.txt within two levels also means the game config is already set up.
    private fun configHasOptions(run: File): Boolean {
        val config = File(run, "config")
        if (!config.isDirectory) return false
        val level1 = config.listFiles()?.filter { it.isDirectory }.orEmpty()
        if (config.listFiles()?.any { it.isFile && it.name.equals("options.txt", ignoreCase = true) } == true) return true
        for (dir in level1) {
            if (dir.listFiles()?.any { it.isFile && it.name.equals("options.txt", ignoreCase = true) } == true) return true
        }
        return false
    }

    private fun mark(run: File) {
        runCatching {
            val marker = File(run, markerRelPath)
            marker.parentFile?.mkdirs()
            marker.writeText("1", Charsets.UTF_8)
        }
    }

    fun applyOnFirstLaunch(run: File, instance: top.tcraft.launcher.model.Instance, launchVersion: String): String {
        if (initialized(run)) return ""
        val ref = InstanceRef(instance.name, instance.version)
        val code = effectiveCode(ref)
        if (code.isEmpty() || configHasOptions(run)) {
            mark(run)
            return ""
        }
        val lang = codeForVersion(code, launchVersion)
        if (lang.isEmpty()) {
            mark(run)
            return ""
        }
        val options = File(run, "options.txt")
        return try {
            run.mkdirs()
            // Write a single ASCII line only on first creation; later launches never touch it.
            if (!options.exists()) {
                options.writeText("lang:$lang\n", Charsets.UTF_8)
                AppLog.log(
                    "GameLanguage",
                    Lang.translate("游戏语言已设为 %s（仅首次启动）").replace("%s", lang)
                )
            }
            mark(run)
            lang
        } catch (_: Exception) {
            mark(run)
            ""
        }
    }
}
