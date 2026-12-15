package top.tcraft.launcher

import android.content.Context
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class GameControlItem(
    var id: String = UUID.randomUUID().toString(),
    var label: String,
    var keyCode: Int = KeyEvent.KEYCODE_UNKNOWN,
    var mouseButton: Int = -1,
    var chat: Boolean = false,
    var command: Boolean = false,
    var joystick: Boolean = false,
    var repeat: Boolean = false,
    var opacity: Float = 1f,
    var x: Float = 0.5f,
    var y: Float = 0.5f,
    var size: Float = 1f,
    var visible: Boolean = true
) {
    val isMouse: Boolean get() = mouseButton >= 0
    val isVirtual: Boolean get() = chat || command || joystick
}

object ControlLayoutStore {
    private fun safeName(name: String): String {
        val base = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(32).ifBlank { "default" }
        return "${base}_${Integer.toHexString(name.hashCode())}"
    }

    fun file(context: Context, instanceName: String): File =
        File(context.filesDir, "controls/${safeName(instanceName)}.json")

    fun load(context: Context, instanceName: String): MutableList<GameControlItem> {
        val file = file(context, instanceName)
        if (!file.isFile) return defaults()
        return runCatching {
            val array = JSONArray(file.readText())
            val list = ArrayList<GameControlItem>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                list.add(
                    GameControlItem(
                        id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                        label = item.optString("label", "?"),
                        keyCode = item.optInt("key", KeyEvent.KEYCODE_UNKNOWN),
                        mouseButton = item.optInt("mouse", -1),
                        chat = item.optBoolean("chat", false),
                        command = item.optBoolean("command", false),
                        joystick = item.optBoolean("joystick", false),
                        repeat = item.optBoolean("repeat", false),
                        opacity = item.optDouble("opacity", 1.0).toFloat().coerceIn(0.3f, 1f),
                        x = item.optDouble("x", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                        y = item.optDouble("y", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                        size = item.optDouble("size", 1.0).toFloat().coerceIn(0.6f, 1.8f),
                        visible = item.optBoolean("visible", true)
                    )
                )
            }
            if (list.isEmpty()) defaults() else list
        }.getOrDefault(defaults())
    }

    fun save(context: Context, instanceName: String, items: List<GameControlItem>) {
        runCatching {
            val file = file(context, instanceName)
            file.parentFile?.mkdirs()
            val array = JSONArray()
            items.forEach { item ->
                array.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("label", item.label)
                        .put("key", item.keyCode)
                        .put("mouse", item.mouseButton)
                        .put("chat", item.chat)
                        .put("command", item.command)
                        .put("joystick", item.joystick)
                        .put("repeat", item.repeat)
                        .put("opacity", item.opacity)
                        .put("x", item.x)
                        .put("y", item.y)
                        .put("size", item.size)
                        .put("visible", item.visible)
                )
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            FileOutputStream(tmp).use { output ->
                output.write(array.toString().toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    fun defaults(): MutableList<GameControlItem> {
        val list = mutableListOf<GameControlItem>()
        // Movement joystick, lower-left
        list.add(GameControlItem(label = "移动", joystick = true, x = 0.15f, y = 0.80f, size = 1.45f))
        // Upper-left function column
        list.add(GameControlItem(label = "背包", keyCode = KeyEvent.KEYCODE_E, x = 0.07f, y = 0.15f))
        list.add(GameControlItem(label = "丢弃", keyCode = KeyEvent.KEYCODE_Q, x = 0.07f, y = 0.28f))
        list.add(GameControlItem(label = "副手", keyCode = KeyEvent.KEYCODE_F, x = 0.07f, y = 0.41f))
        list.add(GameControlItem(label = "聊天", chat = true, x = 0.07f, y = 0.54f))
        list.add(GameControlItem(label = "命令", command = true, x = 0.07f, y = 0.67f))
        // Top strip, right side, away from the draggable menu ball
        list.add(GameControlItem(label = "Esc", keyCode = KeyEvent.KEYCODE_ESCAPE, x = 0.93f, y = 0.10f, size = 0.82f))
        list.add(GameControlItem(label = "视角", keyCode = KeyEvent.KEYCODE_F5, x = 0.84f, y = 0.10f, size = 0.82f))
        list.add(GameControlItem(label = "调试", keyCode = KeyEvent.KEYCODE_F3, x = 0.75f, y = 0.10f, size = 0.82f))
        list.add(GameControlItem(label = "隐藏", keyCode = KeyEvent.KEYCODE_F1, x = 0.66f, y = 0.10f, size = 0.82f))
        list.add(GameControlItem(label = "截图", keyCode = KeyEvent.KEYCODE_F2, x = 0.57f, y = 0.10f, size = 0.82f))
        list.add(GameControlItem(label = "全屏", keyCode = KeyEvent.KEYCODE_F11, x = 0.48f, y = 0.10f, size = 0.82f))
        // Right action cluster
        list.add(GameControlItem(label = "攻击", mouseButton = 0, repeat = true, x = 0.86f, y = 0.60f, size = 1.15f))
        list.add(GameControlItem(label = "使用", mouseButton = 1, x = 0.72f, y = 0.55f, size = 1.05f))
        list.add(GameControlItem(label = "跳跃", keyCode = KeyEvent.KEYCODE_SPACE, x = 0.88f, y = 0.78f, size = 1.12f))
        list.add(GameControlItem(label = "潜行", keyCode = KeyEvent.KEYCODE_SHIFT_LEFT, x = 0.72f, y = 0.84f))
        list.add(GameControlItem(label = "疾跑", keyCode = KeyEvent.KEYCODE_CTRL_LEFT, x = 0.60f, y = 0.84f))
        // Hotbar slots 1-9 along the bottom center
        for (slot in 1..9) {
            list.add(
                GameControlItem(
                    label = slot.toString(),
                    keyCode = KeyEvent.KEYCODE_0 + slot,
                    x = 0.28f + (slot - 1) * 0.035f,
                    y = 0.94f,
                    size = 0.72f
                )
            )
        }
        return list
    }
}
