package top.tcraft.launcher

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import top.tcraft.launcher.model.Instance
import java.io.File

object LaunchPayload {
    private const val DIR = "launch"
    private const val FILE = "last-launch.json"

    data class Payload(
        val instance: Instance,
        val spec: NativeGameLauncher.Spec,
        val fullscreen: Boolean,
        val visibility: Int
    )

    private fun target(context: Context): File =
        File(File(context.filesDir, DIR), FILE)

    fun write(
        context: Context,
        instance: Instance,
        spec: NativeGameLauncher.Spec,
        fullscreen: Boolean,
        visibility: Int
    ): File? {
        return runCatching {
            val dir = File(context.filesDir, DIR).apply { mkdirs() }
            val target = File(dir, FILE)
            val temp = File(dir, "$FILE.tmp")
            val json = JSONObject()
                .put("name", instance.name)
                .put("version", instance.version)
                .put("loader", instance.loader)
                .put("icon", instance.icon)
                .put("lastPlayed", instance.lastPlayed)
                .put("favorite", instance.favorite)
                .put("subtitle", instance.subtitle)
                .put("gameDir", instance.gameDir)
                .put("javaPath", spec.javaPath)
                .put("gameRoot", spec.gameRoot)
                .put("dataRoot", spec.dataRoot)
                .put("gameVersion", spec.version)
                .put("jvmArgs", strings(spec.jvmArgs))
                .put("gameArgs", strings(spec.gameArgs))
                .put("logPath", spec.logPath)
                .put("width", spec.width)
                .put("height", spec.height)
                .put("renderer", spec.renderer)
                .put("javaMajor", spec.javaMajor)
                .put("fullscreen", fullscreen)
                .put("visibility", visibility)
            temp.writeText(json.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            target.takeIf { it.isFile }
        }.getOrNull()
    }

    fun read(context: Context, path: String): Payload? {
        return runCatching {
            val json = JSONObject(File(path).readText(Charsets.UTF_8))
            val instance = Instance(
                name = json.optString("name"),
                version = json.optString("version"),
                loader = json.optString("loader"),
                icon = json.optInt("icon"),
                lastPlayed = json.optString("lastPlayed"),
                favorite = json.optBoolean("favorite"),
                subtitle = json.optString("subtitle"),
                gameDir = json.optString("gameDir")
            )
            val spec = NativeGameLauncher.Spec(
                javaPath = json.optString("javaPath"),
                gameRoot = json.optString("gameRoot"),
                dataRoot = json.optString("dataRoot"),
                version = json.optString("gameVersion"),
                jvmArgs = readStrings(json.optJSONArray("jvmArgs")),
                gameArgs = readStrings(json.optJSONArray("gameArgs")),
                logPath = json.optString("logPath"),
                width = json.optInt("width", 1280),
                height = json.optInt("height", 720),
                renderer = json.optInt("renderer"),
                javaMajor = json.optInt("javaMajor", 21)
            )
            Payload(
                instance = instance,
                spec = spec,
                fullscreen = json.optBoolean("fullscreen", true),
                visibility = json.optInt("visibility", 5)
            )
        }.getOrNull()
    }

    private fun strings(values: List<String>): JSONArray {
        val array = JSONArray()
        values.forEach { array.put(it) }
        return array
    }

    private fun readStrings(array: JSONArray?): ArrayList<String> {
        val result = ArrayList<String>()
        if (array != null) {
            for (i in 0 until array.length()) result.add(array.optString(i))
        }
        return result
    }
}
