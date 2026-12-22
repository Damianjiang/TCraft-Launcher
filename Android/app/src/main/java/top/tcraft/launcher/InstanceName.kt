package top.tcraft.launcher

object InstanceName {
    fun error(name: String, existingNames: List<String> = emptyList()): String {
        val value = name.trim()
        if (value.isEmpty()) return Lang.translate("名称不能为空。")
        if (value.length > 64) return Lang.translate("名称不能超过 64 个字符。")
        if (value == "." || value == "..") return Lang.translate("名称不合法。")
        for (c in "\\/:*?\"<>|") {
            if (value.contains(c)) {
                // Uses the # template row in langtables.txt, so EN/TW are translated too.
                return Lang.translate("名称不能包含字符：$c")
            }
        }
        if (value.any { it.code < 32 || it.code == 127 }) {
            return Lang.translate("名称不能包含控制字符。")
        }
        if (value.endsWith(".") || value.endsWith(" ")) {
            return Lang.translate("名称不能以点或空格结尾。")
        }
        val upper = value.uppercase(java.util.Locale.ROOT)
        if (upper.matches(Regex("CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]"))) {
            return Lang.translate("这是系统保留名称。")
        }
        if (existingNames.any { it.equals(value, ignoreCase = true) }) {
            return Lang.translate("已存在同名实例。")
        }
        return ""
    }

    fun isValid(name: String): Boolean = error(name).isEmpty()
}
