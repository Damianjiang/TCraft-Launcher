package top.tcraft.launcher

import android.content.Context
import org.json.JSONArray
import java.io.File

object QuickInputStore {
    private fun file(context: Context): File = File(context.filesDir, "quick_input.json")

    fun list(context: Context): MutableList<String> = runCatching {
        val array = JSONArray(file(context).readText())
        MutableList(array.length()) { array.optString(it) }.filter { it.isNotBlank() }.toMutableList()
    }.getOrDefault(mutableListOf("和平模式", "时间设置为白天", "给予 @s diamond 64"))

    fun save(context: Context, items: List<String>) {
        runCatching {
            val array = JSONArray()
            items.filter { it.isNotBlank() }.distinct().forEach { array.put(it) }
            file(context).writeText(array.toString())
        }
    }
}
