package top.tcraft.launcher

import android.app.ActivityManager
import android.content.Context

object LauncherPerformance {
    @Volatile
    private var cachedTotalMemoryMb: Long? = null

    fun lowMemory(context: Context): Boolean {
        return when (LauncherPrefs.settingString("SystemLowMemoryMode", "auto").lowercase()) {
            "on", "true", "1" -> true
            "off", "false", "0" -> false
            else -> totalMemoryMb(context) in 1..8192
        }
    }

    fun lowMemory(): Boolean {
        val app = LauncherPrefs.appContext ?: return false
        return lowMemory(app)
    }

    // Basic UI animations follow the user speed setting only; low memory must not
    // disable page transitions, dropdowns, press feedback or section swaps.
    fun animationsEnabled(context: Context): Boolean = LauncherPrefs.animSpeed > 0

    // Heavy visuals (video wallpaper, wallpaper blur, bitmap caches) may be dropped
    // on low memory; this flag is separate from the animation toggle above.
    fun heavyVisualsAllowed(context: Context): Boolean = !lowMemory(context)

    // Legacy alias kept for existing callers.
    fun heavyBackgroundAllowed(context: Context): Boolean = heavyVisualsAllowed(context)

    // Per-process memory class in MB, used to size image caches
    fun memoryClassMb(context: Context): Int = runCatching {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        manager.memoryClass.coerceAtLeast(16)
    }.getOrDefault(48)

    private fun totalMemoryMb(context: Context): Long {
        cachedTotalMemoryMb?.let { return it }
        val resolved = runCatching {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val info = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(info)
            info.totalMem / 1024 / 1024
        }.getOrDefault(0L)
        cachedTotalMemoryMb = resolved
        return resolved
    }
}
