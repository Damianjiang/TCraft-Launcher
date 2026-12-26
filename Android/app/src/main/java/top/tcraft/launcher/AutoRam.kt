package top.tcraft.launcher

import android.app.ActivityManager
import android.content.Context
import android.os.Build

object AutoRam {
    // Lower bound for every memory value exposed by the launcher.
    const val MIN_MB = 256
    private const val MAX_MB = 3072

    private const val BYTES_PER_MB = 1024L * 1024L

    private fun memoryInfo(context: Context): ActivityManager.MemoryInfo? = runCatching {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
        ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
    }.getOrNull()

    // Decide 64-bit from SUPPORTED_64_BIT_ABIS; SUPPORTED_ABIS[0] misreports
    // an empty ABI list as 64-bit.
    private val is32BitsDevice: Boolean
        get() = Build.SUPPORTED_64_BIT_ABIS.isEmpty()

    private fun totalMemoryMb(context: Context): Double =
        (memoryInfo(context)?.totalMem ?: 4096L * BYTES_PER_MB).toDouble() / BYTES_PER_MB

    fun deviceTotalMb(context: Context): Int =
        totalMemoryMb(context).toInt().coerceAtLeast(MIN_MB)

    // Hard ceiling for the slider and -Xmx: reserve 800/1024MB for the system,
    // or cap at min(1024MB, total) on 32-bit and <2GB devices.
    fun maxSettingMb(context: Context): Int {
        val deviceRam = totalMemoryMb(context)
        val raw = if (is32BitsDevice || deviceRam < 2048) {
            minOf(1024.0, deviceRam).toInt()
        } else {
            (deviceRam - (if (deviceRam < 3064) 800.0 else 1024.0)).toInt()
        }
        return raw.coerceAtLeast(MIN_MB)
    }

    // Final clamp for any stored value (global, instance override, default).
    fun clampMb(context: Context, value: Int): Int =
        value.coerceIn(MIN_MB, maxSettingMb(context))

    fun recommendedMb(context: Context): Int {
        val info = memoryInfo(context)
        val total = ((info?.totalMem ?: 4096L * BYTES_PER_MB) / BYTES_PER_MB).toInt().coerceAtLeast(MIN_MB)
        val half = (total / 2 / 128) * 128
        val forty = ((total * 0.35f).toInt() / 128) * 128
        val avail = ((info?.availMem ?: 0L) / BYTES_PER_MB).toInt()
        // Keep headroom for native memory, dlopen'ed libraries and surfaces on
        // low-RAM devices; a 60% share left none and killed the JVM at startup.
        val availCeiling = if (avail > 0) ((avail * 0.45f).toInt() / 128) * 128 else MAX_MB
        val upper = maxOf(MIN_MB, minOf(half, availCeiling, MAX_MB, maxSettingMb(context)))
        return forty.coerceIn(MIN_MB, upper)
    }

    // Clamp stale stored values (4096MB default, oversized overrides) into this
    // device's range; auto mode replaces them with the recommendation.
    fun apply(context: Context) {
        val auto = LauncherPrefs.settingInt("LaunchRamType", 0) == 0
        val max = if (auto) recommendedMb(context) else
            clampMb(context, LauncherPrefs.settingInt("LaunchRamMax", MIN_MB))
        LauncherPrefs.setSetting("LaunchRamMax", max)
        val min = LauncherPrefs.settingInt("LaunchRamMin", 0)
            .coerceIn(0, max)
        LauncherPrefs.setSetting("LaunchRamMin", min)
    }
}
