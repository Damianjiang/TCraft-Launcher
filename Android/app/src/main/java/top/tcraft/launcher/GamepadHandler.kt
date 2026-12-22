package top.tcraft.launcher

import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.tungsten.fclauncher.bridge.FCLBridge
import com.tungsten.fclauncher.keycodes.FCLKeycodes
import org.lwjgl.glfw.CallbackBridge
import kotlin.math.abs

class GamepadHandler {
    companion object {
        const val MOUSE_LEFT_BINDING = -1
        const val MOUSE_RIGHT_BINDING = -2
    }

    var enabled: Boolean = true
        set(value) {
            field = value
            if (!value) releaseAll()
        }

    private val keys = HashSet<Int>()
    private val mouse = HashSet<Int>()
    private var sensitivity = 1f
    private var deadzone = 0.18f
    private var cachedGamepad: Boolean? = null
    private var inputMode = 0
    private var bindings: Map<Int, Int> = emptyMap()

    init {
        refreshSettings()
    }

    fun refreshSettings(context: Context? = null) {
        sensitivity = (LauncherPrefs.settingInt("LaunchGamepadSensitivity", 100).coerceIn(25, 300)) / 100f
        deadzone = (LauncherPrefs.settingInt("LaunchGamepadDeadzone", 18).coerceIn(0, 100)) / 100f
        if (context != null) {
            inputMode = GameMenuOptions.int(context, GameMenuOptions.GAMEPAD_INPUT_MODE)
            bindings = GamepadMapper.bindings(context)
        }
    }

    fun hasGamepad(context: Context): Boolean {
        cachedGamepad?.let { return it }
        val manager = context.getSystemService(Context.INPUT_SERVICE) as? android.hardware.input.InputManager
            ?: return false
        val result = manager.inputDeviceIds.any { id ->
            val device = manager.getInputDevice(id) ?: return@any false
            val sources = device.sources
            sources and (InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK) != 0
        }
        cachedGamepad = result
        return result
    }

    fun invalidateGamepadCache() {
        cachedGamepad = null
    }

    fun onMotion(event: MotionEvent): Boolean {
        if (!enabled) return false
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) &&
            !event.isFromSource(InputDevice.SOURCE_GAMEPAD)
        ) return false
        cachedGamepad = true

        val dead = deadzone
        val lx = axis(event, MotionEvent.AXIS_X)
        val ly = axis(event, MotionEvent.AXIS_Y)
        val hatX = axis(event, MotionEvent.AXIS_HAT_X)
        val hatY = axis(event, MotionEvent.AXIS_HAT_Y)
        setKey(FCLKeycodes.KEY_A, lx < -dead || hatX < -0.5f)
        setKey(FCLKeycodes.KEY_D, lx > dead || hatX > 0.5f)
        setKey(FCLKeycodes.KEY_W, ly < -dead || hatY < -0.5f)
        setKey(FCLKeycodes.KEY_S, ly > dead || hatY > 0.5f)

        val rx = axis(event, MotionEvent.AXIS_RX).takeIf { abs(it) > 0.01f }
            ?: axis(event, MotionEvent.AXIS_Z)
        val ry = axis(event, MotionEvent.AXIS_RY).takeIf { abs(it) > 0.01f }
            ?: axis(event, MotionEvent.AXIS_RZ)
        val dx = rx * 7f * sensitivity
        val dy = ry * 7f * sensitivity
        if (abs(dx) > 0.05f || abs(dy) > 0.05f) {
            if (inputMode == GameMenuOptions.PAD_MODE_KEYBOARD) {
                setKey(FCLKeycodes.KEY_LEFT, dx < -0.5f || dy < -0.5f)
                setKey(FCLKeycodes.KEY_RIGHT, dx > 0.5f || dy > 0.5f)
            } else if (CallbackBridge.isGrabbing() || inputMode == GameMenuOptions.PAD_MODE_MOUSE) {
                FCLBridge.pushEventLookDelta(dx, dy)
            } else {
                CallbackBridge.sendCursorDelta(dx, dy)
            }
        }

        val leftTrigger = maxOf(axis(event, MotionEvent.AXIS_LTRIGGER), axis(event, MotionEvent.AXIS_BRAKE))
        val rightTrigger = maxOf(axis(event, MotionEvent.AXIS_RTRIGGER), axis(event, MotionEvent.AXIS_GAS))
        setMouse(0, leftTrigger > 0.35f)
        setMouse(1, rightTrigger > 0.35f)
        return true
    }

    fun onKey(event: KeyEvent): Boolean {
        if (!enabled) return false
        if (!event.isFromSource(InputDevice.SOURCE_GAMEPAD) &&
            !event.isFromSource(InputDevice.SOURCE_JOYSTICK)
        ) return false
        cachedGamepad = true
        val custom = bindings[event.keyCode]
        if (custom != null) {
            val mouseButton = when (custom) {
                MOUSE_LEFT_BINDING -> 0
                MOUSE_RIGHT_BINDING -> 1
                FCLKeycodes.KEY_UNKNOWN -> if (event.keyCode == KeyEvent.KEYCODE_BUTTON_X) 0 else 1
                else -> -1
            }
            if (mouseButton >= 0) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) setMouse(mouseButton, true)
                if (event.action == KeyEvent.ACTION_UP) setMouse(mouseButton, false)
            } else {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) setKey(custom, true)
                if (event.action == KeyEvent.ACTION_UP) setKey(custom, false)
            }
            return true
        }
        val key = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> FCLKeycodes.KEY_SPACE
            KeyEvent.KEYCODE_BUTTON_B -> FCLKeycodes.KEY_LEFTSHIFT
            KeyEvent.KEYCODE_BUTTON_X -> FCLKeycodes.KEY_E
            KeyEvent.KEYCODE_BUTTON_Y -> FCLKeycodes.KEY_Q
            KeyEvent.KEYCODE_BUTTON_START -> FCLKeycodes.KEY_ESC
            KeyEvent.KEYCODE_BUTTON_SELECT -> FCLKeycodes.KEY_F5
            KeyEvent.KEYCODE_BUTTON_THUMBL -> FCLKeycodes.KEY_LEFTCTRL
            KeyEvent.KEYCODE_BUTTON_THUMBR -> FCLKeycodes.KEY_F5
            KeyEvent.KEYCODE_DPAD_UP -> FCLKeycodes.KEY_W
            KeyEvent.KEYCODE_DPAD_DOWN -> FCLKeycodes.KEY_S
            KeyEvent.KEYCODE_DPAD_LEFT -> FCLKeycodes.KEY_A
            KeyEvent.KEYCODE_DPAD_RIGHT -> FCLKeycodes.KEY_D
            else -> -1
        }
        when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_L1 -> {
                if (event.action == KeyEvent.ACTION_DOWN) setMouse(0, true)
                if (event.action == KeyEvent.ACTION_UP) setMouse(0, false)
                return true
            }
            KeyEvent.KEYCODE_BUTTON_R1 -> {
                if (event.action == KeyEvent.ACTION_DOWN) setMouse(1, true)
                if (event.action == KeyEvent.ACTION_UP) setMouse(1, false)
                return true
            }
            KeyEvent.KEYCODE_BUTTON_L2 -> {
                if (event.action == KeyEvent.ACTION_DOWN) setMouse(0, true)
                if (event.action == KeyEvent.ACTION_UP) setMouse(0, false)
                return true
            }
            KeyEvent.KEYCODE_BUTTON_R2 -> {
                if (event.action == KeyEvent.ACTION_DOWN) setMouse(1, true)
                if (event.action == KeyEvent.ACTION_UP) setMouse(1, false)
                return true
            }
        }
        if (key < 0) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) setKey(key, true)
        if (event.action == KeyEvent.ACTION_UP) setKey(key, false)
        return true
    }

    fun releaseAll() {
        keys.toList().forEach { setKey(it, false) }
        mouse.toList().forEach { setMouse(it, false) }
    }

    private fun axis(event: MotionEvent, axis: Int): Float {
        val value = event.getAxisValue(axis)
        return if (value.isNaN()) 0f else value.coerceIn(-1f, 1f)
    }

    private fun setKey(key: Int, down: Boolean) {
        val changed = if (down) keys.add(key) else keys.remove(key)
        if (changed) CallbackBridge.sendKeycode(key, '\u0000', 0, 0, down)
    }

    private fun setMouse(button: Int, down: Boolean) {
        val changed = if (down) mouse.add(button) else mouse.remove(button)
        if (changed) CallbackBridge.sendMouseButton(button, down)
    }
}
