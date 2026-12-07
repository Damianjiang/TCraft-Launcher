package top.tcraft.launcher

object DownloadNaming {
    fun preferred(title: String, version: String, original: String): String {
        val style = LauncherPrefs.settingInt("SystemToolDownloadTranslateV2", 0).coerceIn(0, 4)
        if (style == 0) return original
        val extension = original.substringAfterLast('.', "")
        val cleanTitle = title.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").trim()
        val cleanVersion = version.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").trim()
        val originalBase = original.substringBeforeLast('.').ifBlank { original }
        if (cleanTitle.isBlank()) return original
        val base = when (style) {
            1 -> if (cleanVersion.isBlank()) cleanTitle else "$cleanTitle-$cleanVersion"
            2 -> cleanTitle
            3 -> if (cleanVersion.isBlank()) originalBase else "$originalBase-$cleanVersion"
            else -> "$cleanTitle-$originalBase"
        }.trim().ifBlank { originalBase }
        return if (extension.isBlank()) base else "$base.$extension"
    }
}
