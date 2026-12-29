package top.tcraft.launcher

object DownloadNaming {
    fun preferred(title: String, version: String, original: String): String {
        val style = LauncherPrefs.pairedSettingInt("ToolDownloadTranslateV2", "SystemToolDownloadTranslateV2", 0).coerceIn(0, 4)
        if (style <= 0) return original
        val dot = original.lastIndexOf('.')
        val ext = if (dot >= 0) original.substring(dot) else ""
        val originalBase = if (ext.isNotEmpty() && original.endsWith(ext)) original.dropLast(ext.length) else original
        val pattern = Regex("[\\\\/:*?\"<>|~]")
        val cleanTitle = title.ifBlank { originalBase }.replace(pattern, "-").trim()
        val cleanVersion = version.replace(pattern, "-").trim()
        return when (style) {
            1 -> cleanTitle + (if (cleanVersion.isEmpty()) "" else "-$cleanVersion") + ext
            2 -> cleanTitle + ext
            3 -> originalBase + (if (cleanVersion.isEmpty()) "" else "-$cleanVersion") + ext
            else -> "$cleanTitle-$originalBase$ext"
        }
    }
}
