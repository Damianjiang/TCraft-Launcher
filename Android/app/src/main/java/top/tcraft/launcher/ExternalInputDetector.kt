package top.tcraft.launcher

import android.content.Context
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice

object ExternalInputDetector {
    data class State(
        val keyboard: Boolean = false,
        val mouse: Boolean = false,
        val bluetooth: Boolean = false,
        val names: List<String> = emptyList()
    ) {
        val present: Boolean get() = keyboard || mouse
    }

    fun sniff(context: Context): State {
        val devices = ArrayList<InputDevice>()
        for (id in InputDevice.getDeviceIds()) {
            val device = runCatching { InputDevice.getDevice(id) }.getOrNull() ?: continue
            devices.add(device)
        }
        var keyboard = false
        var mouse = false
        val names = ArrayList<String>()
        for (device in devices) {
            if (device.isVirtual) continue
            val sources = device.sources
            val isKeyboard = (sources and InputDevice.SOURCE_KEYBOARD) != 0 &&
                device.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
            val isMouse = (sources and InputDevice.SOURCE_MOUSE) != 0 ||
                (sources and InputDevice.SOURCE_TOUCHPAD) != 0 && isKeyboard
            if (!isKeyboard && !isMouse) continue
            keyboard = keyboard || isKeyboard
            mouse = mouse || isMouse
            names.add(device.name.orEmpty())
        }
        val bluetooth = names.any {
            it.contains("bluetooth", true) || it.contains("蓝牙") || it.contains(" bt ", true)
        }
        return State(keyboard, mouse, bluetooth, names.distinct())
    }

    fun register(context: Context, onChange: (State) -> Unit): () -> Unit {
        val manager = context.getSystemService(Context.INPUT_SERVICE) as? InputManager
            ?: return { }
        val handler = Handler(Looper.getMainLooper())
        val notify = { onChange(sniff(context)) }
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) = notify()
            override fun onInputDeviceRemoved(deviceId: Int) = notify()
            override fun onInputDeviceChanged(deviceId: Int) = notify()
        }
        manager.registerInputDeviceListener(listener, handler)
        notify()
        return { runCatching { manager.unregisterInputDeviceListener(listener) } }
    }
}
