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
    var joystick: Boolean = false,
    var x: Float = 0.5f,
    var y: Float = 0.5f,
    var size: Float = 1f,
    var visible: Boolean = true
) {
    val isMouse: Boolean get() = mouseButton >= 0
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
                        joystick = item.optBoolean("joystick", false),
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
                        .put("joystick", item.joystick)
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

    fun defaults(): MutableList<GameControlItem> = mutableListOf(
        GameControlItem(label = "移动", joystick = true, x = 0.15f, y = 0.72f, size = 1.45f),
        GameControlItem(label = "跳", keyCode = KeyEvent.KEYCODE_SPACE, x = 0.88f, y = 0.72f, size = 1.12f),
        GameControlItem(label = "蹲", keyCode = KeyEvent.KEYCODE_SHIFT_LEFT, x = 0.78f, y = 0.88f),
        GameControlItem(label = "跑", keyCode = KeyEvent.KEYCODE_CTRL_LEFT, x = 0.88f, y = 0.88f, size = 0.86f),
        GameControlItem(label = "E", keyCode = KeyEvent.KEYCODE_E, x = 0.08f, y = 0.18f),
        GameControlItem(label = "Q", keyCode = KeyEvent.KEYCODE_Q, x = 0.08f, y = 0.30f),
        GameControlItem(label = "Esc", keyCode = KeyEvent.KEYCODE_ESCAPE, x = 0.94f, y = 0.10f, size = 0.82f),
        GameControlItem(label = "聊天", chat = true, x = 0.06f, y = 0.42f, size = 0.92f),
        GameControlItem(label = "左键", mouseButton = 0, x = 0.84f, y = 0.50f, size = 1.08f),
        GameControlItem(label = "右键", mouseButton = 1, x = 0.74f, y = 0.62f)
    )
}
