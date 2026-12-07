package top.tcraft.launcher

import android.app.ActivityManager
import android.content.Context

object LauncherPerformance {
    fun lowMemory(context: Context): Boolean {
        return when (LauncherPrefs.settingString("SystemLowMemoryMode", "auto").lowercase()) {
            "on", "true", "1" -> true
            "off", "false", "0" -> false
            else -> totalMemoryMb(context) in 1..8192
        }
    }

    private fun totalMemoryMb(context: Context): Long = runCatching {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        info.totalMem / 1024 / 1024
    }.getOrDefault(0L)
}
