package top.tcraft.launcher

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HistoryItem(
    val time: String,
    val action: String,
    val detail: String,
    val instanceId: String = ""
)

object HistoryStore {
    private const val KEY = "InstanceHistory"
    private lateinit var sp: SharedPreferences

    private val stamp = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.CHINA)
    }

    fun init(context: Context) {
        if (::sp.isInitialized) return
        sp = context.getSharedPreferences("tcl_history", Context.MODE_PRIVATE)
    }

    fun stableId(instance: top.tcraft.launcher.model.Instance): String {
        val raw = "${instance.gameDir}|${instance.version}"
        val digest = MessageDigest.getInstance("SHA-1")
        return digest.digest(raw.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    fun add(instance: top.tcraft.launcher.model.Instance, action: String, detail: String) {
        if (!::sp.isInitialized) return
        val id = stableId(instance)
        val list = read().toMutableList()
        list.add(
            0,
            HistoryItem(
                time = stamp.get()!!.format(Date()),
                action = action,
                detail = "${instance.name} · $detail",
                instanceId = id
            )
        )
        val array = JSONArray()
        list.take(80).forEach {
            array.put(
                JSONObject()
                    .put("time", it.time)
                    .put("action", it.action)
                    .put("detail", it.detail)
                    .put("instanceId", it.instanceId)
            )
        }
        sp.edit().putString(KEY, array.toString()).apply()
    }

    fun clearFor(instance: top.tcraft.launcher.model.Instance) {
        if (!::sp.isInitialized) return
        val id = stableId(instance)
        val prefix = "${instance.name} · "
        val array = JSONArray()
        read().filterNot {
            it.instanceId == id || (it.instanceId.isBlank() && it.detail.startsWith(prefix))
        }.forEach {
            array.put(
                JSONObject()
                    .put("time", it.time)
                    .put("action", it.action)
                    .put("detail", it.detail)
                    .put("instanceId", it.instanceId)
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
                            detail = item.optString("detail"),
                            instanceId = item.optString("instanceId")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
