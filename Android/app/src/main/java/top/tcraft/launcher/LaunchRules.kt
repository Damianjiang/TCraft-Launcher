package top.tcraft.launcher

import org.json.JSONArray

// Mojang version JSON "rules". Download/repair (VersionRepository) and launch
// argument construction (GameLauncher) used to carry two copies that disagreed
// on feature keys; one implementation keeps both paths consistent.
internal object LaunchRules {
    fun allow(rules: JSONArray?): Boolean {
        if (rules == null) return true
        var allowed = false
        for (i in 0 until rules.length()) {
            val rule = rules.optJSONObject(i) ?: continue
            val action = rule.optString("action")
            val os = rule.optJSONObject("os")
            var matches = true
            if (os != null) {
                val name = os.optString("name")
                if (name.isNotBlank() && name != "linux" && name != "android") matches = false
                val arch = os.optString("arch")
                if (arch.isNotBlank() && !android.os.Build.SUPPORTED_ABIS.any { it.contains(arch) }) matches = false
            }
            val features = rule.optJSONObject("features")
            if (features != null) {
                val keys = features.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val expected = features.optBoolean(key, false)
                    val actual = when (key) {
                        "has_custom_resolution" -> true
                        "is_demo_user" -> false
                        "has_quick_plays_support" -> false
                        "is_quick_play_singleplayer" -> false
                        "is_quick_play_multiplayer" -> false
                        "is_quick_play_realms" -> false
                        else -> false
                    }
                    if (actual != expected) matches = false
                }
            }
            if (matches) allowed = action == "allow"
        }
        return allowed
    }
}
