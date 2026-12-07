package top.tcraft.launcher

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class HistoryItem(
    val time: String,
    val action: String,
    val detail: String
)

object HistoryStore {
    private const val KEY = "InstanceHistory"
    private lateinit var sp: SharedPreferences

    fun init(context: Context) {
        if (::sp.isInitialized) return
        sp = context.getSharedPreferences("tcl_history", Context.MODE_PRIVATE)
    }

    fun add(instance: top.tcraft.launcher.model.Instance, action: String, detail: String) {
        if (!::sp.isInitialized) return
        val list = read().toMutableList()
        list.add(
            0,
            HistoryItem(
                time = java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.CHINA)
                    .format(java.util.Date()),
                action = action,
                detail = detail
            )
        )
        val array = JSONArray()
        list.take(80).forEach {
            array.put(
                JSONObject()
                    .put("time", it.time)
                    .put("action", it.action)
                    .put("detail", "${instance.name} · ${it.detail}")
            )
        }
        sp.edit().putString(KEY, array.toString()).apply()
    }

    fun clearFor(instance: top.tcraft.launcher.model.Instance) {
        if (!::sp.isInitialized) return
        val prefix = "${instance.name} · "
        val array = JSONArray()
        read().filterNot { it.detail.startsWith(prefix) }.forEach {
            array.put(
                JSONObject()
                    .put("time", it.time)
                    .put("action", it.action)
                    .put("detail", it.detail)
            )
        }
        sp.edit().putString(KEY, array.toString()).apply()
    }

    fun read(): List<HistoryItem> {
        if (!::sp.isInitialized) return emptyList()
        return runCatching {
            val array = JSONArray(sp.getString(KEY, "[]") ?: "[]")
            ArrayList<HistoryItem>(array.length()).apply {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    add(
                        HistoryItem(
                            time = item.optString("time"),
                            action = item.optString("action"),
                            detail = item.optString("detail")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
