package top.tcraft.launcher

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

object MobileGluesConfig {
    const val DEFAULT_MULTIDRAW_ORDER =
        "native,multiindirect,multibasevertex,multiarrays,indirect,basevertex,unroll,compute"

    private val defaults = linkedMapOf(
        "enableANGLE" to 0,
        "enableNoError" to 0,
        "angleDepthClearFixMode" to 0,
        "customGLVersion" to 0,
        "maxGlslCacheSize" to 32,
        "enableExtTimerQuery" to 1,
        "enableExtComputeShader" to 0,
        "enableExtDirectStateAccess" to 0,
        "fsr1Setting" to 0,
        "multidrawOrder" to DEFAULT_MULTIDRAW_ORDER
    )

    fun prepare(context: Context): File {
        val dir = File(context.filesDir, "mobileglues")
        runCatching {
            if (!dir.isDirectory) dir.mkdirs()
            val file = File(dir, "config.json")
            val json = if (file.isFile) {
                runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() }
            } else {
                JSONObject()
            }
            var changed = !file.isFile
            defaults.forEach { (key, value) ->
                if (!json.has(key)) {
                    json.put(key, value)
                    changed = true
                }
            }
            if (changed) writeAtomically(file, json.toString())
        }
        return dir
    }

    fun snapshot(context: Context): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        defaults.forEach { (key, value) -> result[key] = value.toString() }
        runCatching {
            val file = File(prepare(context), "config.json")
            if (!file.isFile) return@runCatching
            val json = JSONObject(file.readText())
            json.keys().forEach { key ->
                val value = json.opt(key)
                if (value != null && value != JSONObject.NULL) result[key] = value.toString()
            }
        }
        return result
    }

    fun putInt(context: Context, key: String, value: Int) {
        update(context, key, value)
    }

    fun putString(context: Context, key: String, value: String) {
        update(context, key, value)
    }

    // Dialog version: commit the whole snapshot in one atomic write instead of
    // one file rewrite per control (the old settings page did that on each tap).
    fun applyAll(context: Context, values: Map<String, Any>) {
        runCatching {
            val file = File(prepare(context), "config.json")
            val json = if (file.isFile) {
                runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() }
            } else {
                JSONObject()
            }
            values.forEach { (key, value) -> json.put(key, value) }
            writeAtomically(file, json.toString())
        }
    }

    private fun update(context: Context, key: String, value: Any) {
        runCatching {
            val file = File(prepare(context), "config.json")
            val json = if (file.isFile) {
                runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() }
            } else {
                JSONObject()
            }
            json.put(key, value)
            writeAtomically(file, json.toString())
        }
    }

    private fun writeAtomically(file: File, content: String) {
        runCatching {
            val parent = file.parentFile ?: return
            if (!parent.isDirectory) parent.mkdirs()
            val tmp = File(parent, "${file.name}.tmp")
            FileOutputStream(tmp).use { output ->
                output.write(content.toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            tmp.commitTo(file)
        }
    }
}
