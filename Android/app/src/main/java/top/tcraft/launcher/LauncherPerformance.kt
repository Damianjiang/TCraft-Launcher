package top.tcraft.launcher

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import java.util.Locale

object LauncherPerformance {
    @Volatile
    private var cachedTotalMemoryMb: Long? = null

    @Volatile
    private var jankEnabled = true

    @Volatile
    private var degradedUntil = 0L

    @Volatile
    private var warmUntil = 0L

    @Volatile
    private var watchUntil = 0L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var sampling = false
    private var prevFrameNs = 0L
    private var frames = 0L
    private var slowFrames = 0L
    private var badWindows = 0
    private var report = ""

    private const val WARMUP_MS = 2600L
    private const val SLOW_FRAME_MS = 34L
    private const val WINDOW_FRAMES = 24L
    private const val SLOW_RATIO = 0.34
    private const val BAD_WINDOWS = 3
    private const val WATCH_MS = 6000L
    private const val DEGRADE_COOLDOWN_MS = 20_000L

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!sampling || !jankEnabled) {
                sampling = false
                return
            }
            val wall = System.currentTimeMillis()
            if (wall > watchUntil) {
                stopSampling()
                return
            }
            if (wall < warmUntil) {
                prevFrameNs = frameTimeNanos
                Choreographer.getInstance().postFrameCallback(this)
                return
            }
            if (prevFrameNs != 0L) {
                val dt = (frameTimeNanos - prevFrameNs) / 1_000_000L
                if (dt > 0L) {
                    frames++
                    if (dt >= SLOW_FRAME_MS) slowFrames++
                    if (frames >= WINDOW_FRAMES) settleWindow()
                }
            }
            prevFrameNs = frameTimeNanos
            if (sampling) Choreographer.getInstance().postFrameCallback(this)
        }
    }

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

    fun isMainProcess(context: Context): Boolean = runCatching {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val pid = android.os.Process.myPid()
        manager.runningAppProcesses
            ?.firstOrNull { it.pid == pid }
            ?.processName == context.packageName
    }.getOrDefault(false)

    fun animationsEnabled(context: Context): Boolean = LauncherPrefs.animSpeed > 0

    fun struggling(): Boolean = jankDegraded() || lowMemory()

    fun jankDegraded(): Boolean = jankEnabled && System.currentTimeMillis() < degradedUntil

    fun installJankGuard(context: Context) {
        if (!isMainProcess(context)) return
        jankEnabled = LauncherPrefs.settingBool("SystemJankGuard", true)
        if (!jankEnabled) return
        if (Looper.myLooper() == Looper.getMainLooper()) startWarmup() else mainHandler.post { startWarmup() }
    }

    private fun startWarmup() {
        warmUntil = System.currentTimeMillis() + WARMUP_MS
        watchJank(WATCH_MS)
    }

    fun setJankEnabled(on: Boolean) {
        jankEnabled = on
        degradedUntil = 0L
        if (!on) {
            mainHandler.post { stopSampling() }
        } else {
            if (Looper.myLooper() == Looper.getMainLooper()) startWarmup() else mainHandler.post { startWarmup() }
        }
    }

    fun watchJank(millis: Long = 2500L) {
        if (!jankEnabled) return
        val now = System.currentTimeMillis()
        if (now < degradedUntil) return
        val run = {
            if (jankEnabled && System.currentTimeMillis() >= degradedUntil) {
                watchUntil = maxOf(watchUntil, System.currentTimeMillis() + maxOf(800L, millis))
                if (!sampling) {
                    prevFrameNs = 0L
                    frames = 0L
                    slowFrames = 0L
                    badWindows = 0
                    sampling = true
                    Choreographer.getInstance().postFrameCallback(frameCallback)
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run() else mainHandler.post(run)
    }

    private fun settleWindow() {
        val ratio = if (frames <= 0L) 0.0 else slowFrames.toDouble() / frames.toDouble()
        if (ratio >= SLOW_RATIO) badWindows++ else if (badWindows > 0) badWindows--
        report = String.format(Locale.ROOT, "%.0f%% 帧超时（%d/%d）", ratio * 100, slowFrames, frames)
        frames = 0L
        slowFrames = 0L
        if (badWindows >= BAD_WINDOWS) {
            degradedUntil = System.currentTimeMillis() + DEGRADE_COOLDOWN_MS
            stopSampling()
            AppLog.log("Jank", "卡顿优化：连续掉帧（$report），已临时降低页面过渡动画")
        }
    }

    private fun stopSampling() {
        sampling = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        prevFrameNs = 0L
        frames = 0L
        slowFrames = 0L
        badWindows = 0
    }

    fun applyMaxFps(activity: Activity) {
        val fps = LauncherPrefs.maxFps
        if (fps <= 0) return
        val lp = activity.window.attributes
        val target = if (fps > 0) fps.toFloat() else 0f
        if (lp.preferredRefreshRate != target) {
            lp.preferredRefreshRate = target
            activity.window.attributes = lp
        }
    }

    fun heavyVisualsAllowed(context: Context): Boolean = !lowMemory(context)

    fun heavyBackgroundAllowed(context: Context): Boolean = heavyVisualsAllowed(context)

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
