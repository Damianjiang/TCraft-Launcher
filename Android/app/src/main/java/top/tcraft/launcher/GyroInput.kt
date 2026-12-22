package top.tcraft.launcher

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Surface

class GyroInput(
    context: Context,
    private val isGrabbing: () -> Boolean,
    private val onDelta: (Float, Float) -> Unit
) : SensorEventListener {

    private companion object {
        const val TIME_SCALE = 1.0f / 40_000_000.0f
        const val SMOOTHING_WINDOW = 4
        const val DEAD_ZONE = 0.02f
        const val MAX_DELTA = 0.25f
    }

    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    private val sensor = manager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) refreshRotation()
        }
        override fun onDisplayRemoved(displayId: Int) = Unit
    }

    private var registered = false
    private var enabled = false
    private var invertX = false
    private var invertY = false
    private var sensitivityX = 1f
    private var sensitivityY = 1f
    private var rotation = Surface.ROTATION_0

    private val buffer = Array(SMOOTHING_WINDOW) { FloatArray(2) }
    private var xTotal = 0f
    private var yTotal = 0f
    private var historyIndex = 0
    private var timestamp = 0L

    val available: Boolean get() = sensor != null

    fun apply() {
        enabled = LauncherPrefs.settingBool("LaunchGyroEnabled", false) && sensor != null
        invertX = LauncherPrefs.settingBool("LaunchGyroInvertX", false)
        invertY = LauncherPrefs.settingBool("LaunchGyroInvertY", false)
        sensitivityX = LauncherPrefs.settingInt("LaunchGyroSensitivityX", 100).coerceIn(0, 300) / 100f
        sensitivityY = LauncherPrefs.settingInt("LaunchGyroSensitivityY", 100).coerceIn(0, 300) / 100f
        if (enabled) enable() else disable()
    }

    fun onResume() {
        if (enabled) enable()
    }

    fun onPause() {
        disable()
    }

    fun release() {
        disable()
    }

    private fun enable() {
        if (manager == null || sensor == null || !enabled) return
        refreshRotation()
        displayManager?.registerDisplayListener(displayListener, mainHandler)
        reset()
        if (!registered) {
            registered = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    private fun disable() {
        if (registered) {
            runCatching { manager?.unregisterListener(this) }
            registered = false
        }
        runCatching { displayManager?.unregisterDisplayListener(displayListener) }
        reset()
    }

    private fun refreshRotation() {
        rotation = runCatching {
            displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation
        }.getOrNull() ?: Surface.ROTATION_0
    }

    private fun reset() {
        timestamp = 0L
        historyIndex = 0
        xTotal = 0f
        yTotal = 0f
        buffer.forEach { it.fill(0f) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!enabled || event.sensor.type != Sensor.TYPE_GYROSCOPE) return
        // Do not accumulate timestamps while uncaptured; restart from the current frame.
        if (!isGrabbing()) {
            timestamp = 0L
            return
        }
        if (timestamp == 0L) {
            timestamp = event.timestamp
            return
        }
        val dT = (event.timestamp - timestamp) * TIME_SCALE
        timestamp = event.timestamp
        if (dT <= 0f || dT > MAX_DELTA) return

        var swapXY = false
        var xFactor = 1f
        var yFactor = 1f
        when (rotation) {
            Surface.ROTATION_0 -> { swapXY = true; xFactor = -1f; yFactor = 1f }
            Surface.ROTATION_180 -> { swapXY = true; xFactor = 1f; yFactor = -1f }
            Surface.ROTATION_270 -> { swapXY = false; xFactor = 1f; yFactor = -1f }
            else -> { swapXY = false; xFactor = -1f; yFactor = 1f } // ROTATION_90 landscape
        }
        if (invertX) xFactor *= -1f
        if (invertY) yFactor *= -1f

        val x = event.values[0]
        val y = event.values[1]
        var vx = (if (swapXY) y else x) * xFactor
        var vy = (if (swapXY) x else y) * yFactor

        historyIndex = (historyIndex + 1) % SMOOTHING_WINDOW
        xTotal -= buffer[historyIndex][0]
        yTotal -= buffer[historyIndex][1]
        buffer[historyIndex][0] = vx
        buffer[historyIndex][1] = vy
        xTotal += vx
        yTotal += vy
        vx = xTotal / SMOOTHING_WINDOW
        vy = yTotal / SMOOTHING_WINDOW

        if (kotlin.math.abs(vx) < DEAD_ZONE) vx = 0f
        if (kotlin.math.abs(vy) < DEAD_ZONE) vy = 0f
        if (vx == 0f && vy == 0f) return
        onDelta(vx * dT * sensitivityX, vy * dT * sensitivityY)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
