package top.tcraft.launcher

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

object InstanceConfig {
    private lateinit var sp: SharedPreferences

    // The launcher writes instance settings in the main process, while
    // GameActivity reads them in :game. MODE_MULTI_PROCESS makes the cached
    // instance reload from disk when the other process committed a change.
    @Suppress("DEPRECATION")
    fun init(context: Context) {
        sp = context.applicationContext
            .getSharedPreferences("tcl_instance_config", Context.MODE_MULTI_PROCESS)
    }

    private fun read(name: String): JSONObject {
        if (!::sp.isInitialized) return JSONObject()
        return runCatching {
            JSONObject(sp.getString(name, "{}") ?: "{}")
        }.getOrDefault(JSONObject())
    }

    private fun write(name: String, json: JSONObject) {
        // commit(): GameActivity may start right after a setting is changed.
        if (::sp.isInitialized) sp.edit().putString(name, json.toString()).commit()
    }

    // 256MB floor; the device-aware ceiling is applied at launch by
    // AutoRam.clampMb(context, ...), including stale stored overrides.
    fun ram(name: String): Int = read(name)
        .optInt("ram", LauncherPrefs.settingInt("LaunchRamMax", AutoRam.MIN_MB))
        .coerceAtLeast(AutoRam.MIN_MB)

    fun setRam(name: String, value: Int) {
        write(name, read(name).put("ram", value.coerceAtLeast(AutoRam.MIN_MB)))
    }

    fun minRam(name: String): Int = read(name)
        .optInt("minRam", LauncherPrefs.settingInt("LaunchRamMin", 0))
        .coerceAtLeast(0)

    fun setMinRam(name: String, value: Int) {
        write(name, read(name).put("minRam", value.coerceAtLeast(0)))
    }

    fun fullscreen(name: String): Boolean =
        read(name).optBoolean(
            "fullscreen",
            LauncherPrefs.settingInt("LaunchWindowType", 1).let { it == 0 || it == 4 }
        )

    fun setFullscreen(name: String, value: Boolean) {
        write(name, read(name).put("fullscreen", value))
    }

    fun jvmArgs(name: String): String = read(name).optString("jvmArgs", "")

    fun setJvmArgs(name: String, value: String) {
        write(name, read(name).put("jvmArgs", value.trim()))
    }

    fun gameLanguage(name: String): String = read(name).optString("gameLanguage", GameLanguage.FOLLOW)

    fun setGameLanguage(name: String, value: String) {
        write(name, read(name).put("gameLanguage", value))
    }

    fun disableModUpdate(name: String): Boolean = read(name).optBoolean("disableModUpdate", false)

    fun setDisableModUpdate(name: String, value: Boolean) {
        write(name, read(name).put("disableModUpdate", value))
    }

    fun gameArgs(name: String): String = read(name).optString("gameArgs", "")

    fun setGameArgs(name: String, value: String) {
        write(name, read(name).put("gameArgs", value.trim()))
    }

    fun javaPath(name: String): String = read(name).optString("javaPath", "")

    fun setJavaPath(name: String, value: String) {
        write(name, read(name).put("javaPath", value.trim()))
    }

    fun preCommand(name: String): String = read(name).optString("preCommand", "")

    fun setPreCommand(name: String, value: String) {
        write(name, read(name).put("preCommand", value.trim()))
    }

    fun preCommandWait(name: String): Boolean = read(name).optBoolean(
        "preCommandWait",
        LauncherPrefs.settingBool("LaunchPreCommandWait", true)
    )

    fun setPreCommandWait(name: String, value: Boolean) {
        write(name, read(name).put("preCommandWait", value))
    }

    fun gcMode(name: String): Int = read(name).optInt("gc", -1).coerceIn(-1, 4)

    fun setGcMode(name: String, value: Int) {
        write(name, read(name).put("gc", value.coerceIn(-1, 4)))
    }

    fun ipStack(name: String): Int = read(name).optInt("ipStack", -1).coerceIn(-1, 2)

    fun setIpStack(name: String, value: Int) {
        write(name, read(name).put("ipStack", value.coerceIn(-1, 2)))
    }

    fun lockMemoryMode(name: String): Int = read(name).optInt("lockMemory", -1).coerceIn(-1, 1)

    fun setLockMemoryMode(name: String, value: Int) {
        write(name, read(name).put("lockMemory", value.coerceIn(-1, 1)))
    }

    fun classpathHead(name: String): String = read(name).optString("classpathHead", "")

    fun setClasspathHead(name: String, value: String) {
        write(name, read(name).put("classpathHead", value.trim()))
    }

    fun width(name: String): Int = read(name).optInt("width", 854).coerceIn(320, 7680)

    fun height(name: String): Int = read(name).optInt("height", 480).coerceIn(240, 4320)

    fun setResolution(name: String, width: Int, height: Int) {
        write(name, read(name).put("width", width).put("height", height))
    }

    fun isolation(name: String): Boolean = read(name).optBoolean("isolation", false)

    fun setIsolation(name: String, value: Boolean) {
        write(name, read(name).put("isolation", value))
    }

    fun windowTitle(name: String): String = read(name).optString("windowTitle", "")

    fun setWindowTitle(name: String, value: String) {
        write(name, read(name).put("windowTitle", value.trim()))
    }

    fun customInfo(name: String): String = read(name).optString("customInfo", "")

    fun setCustomInfo(name: String, value: String) {
        write(name, read(name).put("customInfo", value.trim()))
    }

    fun serverEnter(name: String): String = read(name).optString("serverEnter", "")

    fun setServerEnter(name: String, value: String) {
        write(name, read(name).put("serverEnter", value.trim()))
    }

    fun loginRequire(name: String): Int = read(name).optInt("loginRequire", 0).coerceIn(0, 3)

    fun setLoginRequire(name: String, value: Int) {
        write(name, read(name).put("loginRequire", value.coerceIn(0, 3)))
    }

    fun optimizeRam(name: String): Boolean = read(name)
        .optBoolean("optimizeRam", LauncherPrefs.settingBool("LaunchOptimizeRam", true))

    fun setOptimizeRam(name: String, value: Boolean) {
        write(name, read(name).put("optimizeRam", value))
    }

    fun rendererFollowGlobal(name: String): Boolean = read(name).optBoolean("rendererFollowGlobal", true)

    fun setRendererFollowGlobal(name: String, value: Boolean) {
        write(name, read(name).put("rendererFollowGlobal", value))
    }

    fun renderer(name: String): Int = read(name).optInt("renderer", RendererPolicy.AUTO)
        .let { if (it in RendererPolicy.GL4ES..RendererPolicy.MOBILE_GLUES || it == RendererPolicy.AUTO) it else RendererPolicy.AUTO }

    fun setRenderer(name: String, value: Int) {
        write(name, read(name).put("renderer", value))
    }

    fun controlScheme(name: String): String = read(name).optString("controlScheme", "")

    fun setControlScheme(name: String, schemeId: String) {
        write(name, read(name).put("controlScheme", schemeId.trim()))
    }

    fun duplicate(oldName: String, newName: String) {
        if (oldName == newName) return
        write(newName, JSONObject(read(oldName).toString()))
    }

    fun rename(oldName: String, newName: String) {
        if (oldName == newName) return
        write(newName, JSONObject(read(oldName).toString()))
        if (::sp.isInitialized) sp.edit().remove(oldName).commit()
    }

    fun remove(name: String) {
        if (::sp.isInitialized) sp.edit().remove(name).commit()
    }

    // Instances with an explicit ram/minRam override ignore the global memory setting.
    fun ramOverrides(): Int = runCatching {
        if (!::sp.isInitialized) return 0
        sp.all.keys.count { name ->
            val json = JSONObject(sp.getString(name, "{}") ?: "{}")
            json.has("ram") || json.has("minRam")
        }
    }.getOrDefault(0)

    fun clearRamOverrides(): Int {
        if (!::sp.isInitialized) return 0
        val names = sp.all.keys.toList()
        val editor = sp.edit()
        var cleared = 0
        names.forEach { name ->
            val json = runCatching { JSONObject(sp.getString(name, "{}") ?: "{}") }.getOrDefault(JSONObject())
            if (json.has("ram") || json.has("minRam")) {
                json.remove("ram")
                json.remove("minRam")
                if (json.length() == 0) editor.remove(name) else editor.putString(name, json.toString())
                cleared++
            }
        }
        editor.commit()
        return cleared
    }
}
