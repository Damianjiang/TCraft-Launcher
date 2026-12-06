package top.tcraft.launcher

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

object MobileGluesConfig {
    private val defaults = linkedMapOf(
        "enableANGLE" to 0,
        "enableNoError" to 0,
        "angleDepthClearFixMode" to 0,
        "customGLVersion" to 0,
        "maxGlslCacheSize" to 32,
        "enableExtTimerQuery" to 1,
        "enableExtComputeShader" to 0,
        "enableExtDirectStateAccess" to 0,
        "fsr1Setting" to 0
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

    private fun writeAtomically(file: File, content: String) {
        runCatching {
            val parent = file.parentFile ?: return
            if (!parent.isDirectory) parent.mkdirs()
            val tmp = File(parent, "${file.name}.tmp")
            FileOutputStream(tmp).use { output ->
                output.write(content.toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }
}
