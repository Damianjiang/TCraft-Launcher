package top.tcraft.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class LaunchProfile(val id: String, val name: String, val gameDir: String, val selected: Boolean)

object ProfileStore {
    private fun file(context: Context): File = File(context.filesDir, "profiles.json")

    fun list(context: Context): MutableList<LaunchProfile> = runCatching {
        val array = JSONArray(file(context).readText())
        MutableList(array.length()) {
            val item = array.optJSONObject(it) ?: JSONObject()
            LaunchProfile(
                item.optString("id"), item.optString("name"),
                item.optString("gameDir"), item.optBoolean("selected")
            )
        }.filter { it.id.isNotBlank() }.toMutableList()
    }.getOrDefault(mutableListOf(LaunchProfile("default", "默认配置", "", true)))

    fun save(context: Context, items: List<LaunchProfile>) {
        runCatching {
            val array = JSONArray()
            items.forEach {
                array.put(JSONObject().put("id", it.id).put("name", it.name)
                    .put("gameDir", it.gameDir).put("selected", it.selected))
            }
            file(context).writeText(array.toString())
        }
    }

    fun select(context: Context, id: String) {
        val items = list(context).map { it.copy(selected = it.id == id) }
        save(context, items)
    }
}
