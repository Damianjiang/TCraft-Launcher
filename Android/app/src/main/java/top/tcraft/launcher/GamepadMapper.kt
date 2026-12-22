package top.tcraft.launcher

import android.content.Context
import org.json.JSONObject
import java.io.File

object GamepadMapper {
    private fun file(context: Context): File = File(context.filesDir, "gamepad_map.json")

    fun bindings(context: Context): MutableMap<Int, Int> = runCatching {
        val json = JSONObject(file(context).readText())
        val map = mutableMapOf<Int, Int>()
        json.keys().forEach { key -> key.toIntOrNull()?.let { map[it] = json.optInt(key) } }
        map
    }.getOrDefault(mutableMapOf())

    fun save(context: Context, map: Map<Int, Int>) {
        runCatching {
            val json = JSONObject()
            map.forEach { (key, value) -> json.put(key.toString(), value) }
            file(context).writeText(json.toString())
        }
    }

    fun reset(context: Context) {
        runCatching { file(context).delete() }
    }
}
