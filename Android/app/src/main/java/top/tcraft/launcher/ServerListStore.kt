package top.tcraft.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class QuickServerEntry(val name: String, val address: String)

object ServerListStore {
    private fun file(context: Context): File = File(context.filesDir, "server_list.json")

    fun list(context: Context): MutableList<QuickServerEntry> = runCatching {
        val array = JSONArray(file(context).readText())
        MutableList(array.length()) {
            val item = array.optJSONObject(it) ?: JSONObject()
            QuickServerEntry(item.optString("name"), item.optString("address"))
        }.filter { it.address.isNotBlank() }.toMutableList()
    }.getOrDefault(mutableListOf())

    fun save(context: Context, items: List<QuickServerEntry>) {
        runCatching {
            val array = JSONArray()
            items.filter { it.address.isNotBlank() }.forEach {
                array.put(JSONObject().put("name", it.name).put("address", it.address))
            }
            file(context).writeText(array.toString())
        }
    }
}
