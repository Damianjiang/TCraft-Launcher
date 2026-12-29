package top.tcraft.launcher

import android.content.Context

object LinkFeature {
    const val KEY = "MobileLinkFeatureEnabled"

    // MODE_MULTI_PROCESS triggers startReloadIfChangedUnexpectedly() so :game
    // sees the consent written by the main process even if the game process
    // was not fully restarted. The gate itself still lives in the launcher page.
    @Suppress("DEPRECATION")
    fun enabled(context: Context): Boolean = runCatching {
        context.applicationContext.getSharedPreferences("tcl_launcher", Context.MODE_MULTI_PROCESS)
            .getBoolean(KEY, false)
    }.getOrDefault(false)

    fun setEnabled(context: Context, value: Boolean) {
        // commit() is required; :game reads this file directly.
        runCatching {
            context.getSharedPreferences("tcl_launcher", Context.MODE_PRIVATE)
                .edit().putBoolean(KEY, value).commit()
        }
        runCatching { LauncherPrefs.setSetting(KEY, value) }
    }
}
