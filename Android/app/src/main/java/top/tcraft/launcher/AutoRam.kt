package top.tcraft.launcher

import android.app.ActivityManager
import android.content.Context

object AutoRam {
    private const val MIN_MB = 1024
    private const val MAX_MB = 6144

    fun deviceTotalMb(context: Context): Int = runCatching {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        manager?.getMemoryInfo(info)
        (info.totalMem / 1024L / 1024L).toInt().coerceAtLeast(MIN_MB)
    }.getOrDefault(4096)

    fun recommendedMb(context: Context): Int {
        val total = deviceTotalMb(context)
        val half = (total / 2 / 512) * 512
        val forty = ((total * 0.40f).toInt() / 512) * 512
        return forty.coerceIn(MIN_MB, maxOf(MIN_MB, minOf(half, MAX_MB)))
    }

    fun apply(context: Context) {
        if (LauncherPrefs.settingInt("LaunchRamType", 0) != 0) return
        val value = recommendedMb(context)
        LauncherPrefs.setSetting("LaunchRamMax", value)
        if (LauncherPrefs.settingInt("LaunchRamMin", 0) > value) {
            LauncherPrefs.setSetting("LaunchRamMin", 0)
        }
    }
}
