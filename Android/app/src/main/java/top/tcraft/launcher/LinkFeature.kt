package top.tcraft.launcher

import android.content.Context

object LinkFeature {
    const val KEY = "MobileLinkFeatureEnabled"

    fun enabled(context: Context): Boolean = runCatching {
        context.getSharedPreferences("tcl_launcher", Context.MODE_PRIVATE)
            .getBoolean(KEY, false)
    }.getOrDefault(false)

    fun setEnabled(context: Context, value: Boolean) {
        // Commit synchronously: the game process reads this file directly.
        runCatching {
            context.getSharedPreferences("tcl_launcher", Context.MODE_PRIVATE)
                .edit().putBoolean(KEY, value).commit()
        }
        runCatching { LauncherPrefs.setSetting(KEY, value) }
    }
}
