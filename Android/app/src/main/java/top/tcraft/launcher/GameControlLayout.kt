package top.tcraft.launcher

import android.content.Context
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class GameControlItem(
    var id: String = UUID.randomUUID().toString(),
    var label: String,
    var keyCode: Int = KeyEvent.KEYCODE_UNKNOWN,
    var mouseButton: Int = -1,
    var chat: Boolean = false,
    var command: Boolean = false,
    var joystick: Boolean = false,
    var keyboard: Boolean = false,
    var directionStyle: Int = 0,
    var repeat: Boolean = false,
    var opacity: Float = 1f,
    var x: Float = 0.5f,
    var y: Float = 0.5f,
    var size: Float = 1f,
    var visible: Boolean = true,
    var group: String = "默认",
    var style: Int = 0
) {
    val isMouse: Boolean get() = mouseButton >= 0
    val isVirtual: Boolean get() = chat || command || joystick
}


data class ControlScheme(
    var id: String = UUID.randomUUID().toString(),
    var name: String = "",
    var version: String = "1.0",
    var description: String = "",
    var items: MutableList<GameControlItem> = mutableListOf()
)

object ControlSchemeStore {
    private const val SCHEME_VERSION = 1
    private const val DEFAULT_ID = "default"
    const val FOLLOW_GLOBAL = "follow_global"
    private const val GLOBAL_FILE = "global_binding.txt"

    private fun dir(context: Context): File =
        File(context.filesDir, "controls/schemes").apply { mkdirs() }

    private fun file(context: Context, id: String): File =
        File(dir(context), "${safe(id)}.json")

    private fun safe(id: String): String =
        id.replace(Regex("[^A-Za-z0-9._-]"), "_").take(64).ifBlank { DEFAULT_ID }

    fun list(context: Context): MutableList<ControlScheme> {
        val out = ArrayList<ControlScheme>()
        dir(context).listFiles()?.filter { it.isFile && it.name.endsWith(".json") }?.forEach { file ->
            runCatching {
                val root = JSONObject(file.readText())
                val id = root.optString("id").ifBlank { file.nameWithoutExtension }
                val items = ArrayList<GameControlItem>()
                val array = root.optJSONArray("items") ?: JSONArray()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    items.add(
                        GameControlItem(
                            id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                            label = item.optString("label", "?"),
                            keyCode = item.optInt("key", KeyEvent.KEYCODE_UNKNOWN),
                            mouseButton = item.optInt("mouse", -1),
                            chat = item.optBoolean("chat", false),
                            command = item.optBoolean("command", false),
                            joystick = item.optBoolean("joystick", false),
                            keyboard = item.optBoolean("keyboard", false),
                            directionStyle = item.optInt("directionStyle", 0).coerceIn(0, 1),
                            repeat = item.optBoolean("repeat", false),
                            opacity = item.optDouble("opacity", 1.0).toFloat().coerceIn(0.3f, 1f),
                            x = item.optDouble("x", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                            y = item.optDouble("y", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                            size = item.optDouble("size", 1.0).toFloat().coerceIn(0.6f, 1.8f),
                            visible = item.optBoolean("visible", true),
                            group = item.optString("group").ifBlank { "默认" },
                            style = item.optInt("style").coerceIn(0, 2)
                        )
                    )
                }
                val scheme = ControlScheme(
                    id = id,
                    name = root.optString("name").ifBlank { id },
                    version = root.optString("version", "1.0"),
                    description = root.optString("description", ""),
                    items = items
                )
                upgradeSchemeJump(context, scheme)
                out.add(scheme)
            }
        }
        if (out.isEmpty()) {
            val scheme = ControlScheme(id = DEFAULT_ID, name = "默认布局", items = ControlLayoutStore.defaults())
            save(context, scheme)
            out.add(scheme)
        }
        return out.sortByName()
    }

    // Legacy defaults get a jump key once per scheme, independent of global bindings.
    private fun upgradeSchemeJump(context: Context, scheme: ControlScheme) {
        val prefs = context.getSharedPreferences("controls_migration", Context.MODE_PRIVATE)
        val key = "jump_v2_" + safe(scheme.id)
        if (prefs.getBoolean(key, false)) return
        prefs.edit().putBoolean(key, true).apply()
        val items = scheme.items
        val alreadyHasJump = items.any {
            it.keyCode == KeyEvent.KEYCODE_SPACE || it.label.contains("跳跃")
        }
        if (alreadyHasJump || items.size > 8) return
        val hasMove = items.any { it.joystick }
        val hasLeft = items.any { it.mouseButton == 0 }
        val hasRight = items.any { it.mouseButton == 1 }
        val hasEsc = items.any { it.keyCode == KeyEvent.KEYCODE_ESCAPE }
        if (!(hasMove && hasLeft && hasRight && hasEsc)) return
        items.add(
            GameControlItem(
                label = "跳跃",
                keyCode = KeyEvent.KEYCODE_SPACE,
                x = 0.88f,
                y = 0.78f,
                size = 1.12f
            )
        )
        save(context, scheme)
    }

    private fun MutableList<ControlScheme>.sortByName(): MutableList<ControlScheme> {
        sortWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        return this
    }

    fun load(context: Context, id: String): ControlScheme? {
        val file = file(context, id)
        if (!file.isFile) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val items = ArrayList<GameControlItem>()
            val array = root.optJSONArray("items") ?: JSONArray()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                items.add(
                    GameControlItem(
                        id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                        label = item.optString("label", "?"),
                        keyCode = item.optInt("key", KeyEvent.KEYCODE_UNKNOWN),
                        mouseButton = item.optInt("mouse", -1),
                        chat = item.optBoolean("chat", false),
                        command = item.optBoolean("command", false),
                        joystick = item.optBoolean("joystick", false),
                        keyboard = item.optBoolean("keyboard", false),
                        directionStyle = item.optInt("directionStyle", 0).coerceIn(0, 1),
                        repeat = item.optBoolean("repeat", false),
                        opacity = item.optDouble("opacity", 1.0).toFloat().coerceIn(0.3f, 1f),
                        x = item.optDouble("x", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                        y = item.optDouble("y", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                        size = item.optDouble("size", 1.0).toFloat().coerceIn(0.6f, 1.8f),
                        visible = item.optBoolean("visible", true),
                        group = item.optString("group").ifBlank { "默认" },
                        style = item.optInt("style").coerceIn(0, 2)
                    )
                )
            }
            val scheme = ControlScheme(
                id = root.optString("id").ifBlank { id },
                name = root.optString("name").ifBlank { id },
                version = root.optString("version", "1.0"),
                description = root.optString("description", ""),
                items = items
            )
            upgradeSchemeJump(context, scheme)
            scheme
        }.getOrNull()
    }

    fun save(context: Context, scheme: ControlScheme) {
        runCatching {
            val file = file(context, scheme.id)
            file.parentFile?.mkdirs()
            val root = JSONObject()
                .put("id", scheme.id)
                .put("name", scheme.name)
                .put("version", scheme.version)
                .put("description", scheme.description)
                .put("controllerVersion", SCHEME_VERSION)
            val array = JSONArray()
            scheme.items.forEach { item ->
                array.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("label", item.label)
                        .put("key", item.keyCode)
                        .put("mouse", item.mouseButton)
                        .put("chat", item.chat)
                        .put("command", item.command)
                        .put("joystick", item.joystick)
                        .put("keyboard", item.keyboard)
                        .put("directionStyle", item.directionStyle)
                        .put("repeat", item.repeat)
                        .put("opacity", item.opacity)
                        .put("x", item.x)
                        .put("y", item.y)
                        .put("size", item.size)
                        .put("visible", item.visible)
                        .put("group", item.group)
                        .put("style", item.style)
                )
            }
            root.put("items", array)
            val tmp = File(file.parentFile, "${file.name}.tmp")
            FileOutputStream(tmp).use { output ->
                output.write(root.toString().toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            tmp.commitTo(file)
        }
    }

    fun fileId(id: String): String = safe(id)

    fun duplicate(context: Context, id: String): ControlScheme? {
        val source = load(context, id) ?: return null
        val copy = ControlScheme(
            id = UUID.randomUUID().toString(),
            name = source.name + " 副本",
            version = source.version,
            description = source.description,
            items = source.items.map { it.copy(id = UUID.randomUUID().toString()) }.toMutableList()
        )
        save(context, copy)
        return copy
    }

    fun delete(context: Context, id: String) {
        runCatching { file(context, id).delete() }
    }

    fun exportJson(context: Context, id: String): String? {
        val scheme = load(context, id) ?: return null
        val root = JSONObject()
            .put("id", scheme.id)
            .put("name", scheme.name)
            .put("version", scheme.version)
            .put("description", scheme.description)
            .put("controllerVersion", SCHEME_VERSION)
        val array = JSONArray()
        scheme.items.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("label", item.label)
                    .put("key", item.keyCode)
                    .put("mouse", item.mouseButton)
                    .put("chat", item.chat)
                    .put("command", item.command)
                    .put("joystick", item.joystick)
                    .put("keyboard", item.keyboard)
                    .put("directionStyle", item.directionStyle)
                    .put("repeat", item.repeat)
                    .put("opacity", item.opacity)
                    .put("x", item.x)
                    .put("y", item.y)
                    .put("size", item.size)
                    .put("visible", item.visible)
            )
        }
        root.put("items", array)
        return root.toString(2)
    }

    fun importJson(context: Context, text: String): ControlScheme? = runCatching {
        val root = JSONObject(text)
        val items = ArrayList<GameControlItem>()
        val array = root.optJSONArray("items") ?: JSONArray()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            items.add(
                GameControlItem(
                    id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                    label = item.optString("label", "?"),
                    keyCode = item.optInt("key", KeyEvent.KEYCODE_UNKNOWN),
                    mouseButton = item.optInt("mouse", -1),
                    chat = item.optBoolean("chat", false),
                    command = item.optBoolean("command", false),
                    joystick = item.optBoolean("joystick", false),
                    keyboard = item.optBoolean("keyboard", false),
                    directionStyle = item.optInt("directionStyle", 0).coerceIn(0, 1),
                    repeat = item.optBoolean("repeat", false),
                    opacity = item.optDouble("opacity", 1.0).toFloat().coerceIn(0.3f, 1f),
                    x = item.optDouble("x", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                    y = item.optDouble("y", 0.5).toFloat().coerceIn(0.05f, 0.95f),
                    size = item.optDouble("size", 1.0).toFloat().coerceIn(0.6f, 1.8f),
                    visible = item.optBoolean("visible", true)
                )
            )
        }
        val scheme = ControlScheme(
            id = UUID.randomUUID().toString(),
            name = root.optString("name").ifBlank { "导入布局" },
            version = root.optString("version", "1.0"),
            description = root.optString("description", ""),
            items = items
        )
        save(context, scheme)
        scheme
    }.getOrNull()

    fun globalId(context: Context): String {
        val file = File(dir(context), GLOBAL_FILE)
        val id = runCatching { if (file.isFile) file.readText().trim() else "" }.getOrDefault("")
        if (id.isNotBlank() && File(dir(context), "${safe(id)}.json").isFile) return id
        val first = list(context).firstOrNull() ?: return DEFAULT_ID
        setGlobalId(context, first.id)
        return first.id
    }

    fun setGlobalId(context: Context, id: String) {
        runCatching { File(dir(context), GLOBAL_FILE).writeText(id.trim()) }
    }

    fun resolveId(context: Context, instanceName: String): String {
        val bound = InstanceConfig.controlScheme(instanceName)
        if (bound == FOLLOW_GLOBAL) return globalId(context)
        if (bound.isNotBlank() && File(dir(context), "${safe(bound)}.json").isFile) return bound
        return globalId(context)
    }

    fun migrateLegacy(context: Context, instanceName: String): ControlScheme? {
        val legacy = ControlLayoutStore.file(context, instanceName)
        if (!legacy.isFile) return null
        val scheme = ControlScheme(
            id = UUID.randomUUID().toString(),
            name = instanceName + " 默认布局",
            items = ControlLayoutStore.load(context, instanceName)
        )
        upgradeSchemeJump(context, scheme)
        save(context, scheme)
        InstanceConfig.setControlScheme(instanceName, scheme.id)
        runCatching { legacy.renameTo(File(legacy.parentFile, "${legacy.name}.bak")) }
        return scheme
    }
}

object ControlLayoutStore {
    private fun safeName(name: String): String {
        val base = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(32).ifBlank { "default" }
        return "${base}_${Integer.toHexString(name.hashCode())}"
    }

    fun file(context: Context, instanceName: String): File =
        File(context.filesDir, "controls/${safeName(instanceName)}.json")

    fun load(context: Context, instanceName: String): MutableList<GameControlItem> {
        val file = file(context, instanceName)
        if (!file.isFile) return defaults()
        return runCatching {
            val array = JSONArray(file.readText())
            val list = ArrayList<GameControlItem>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                list.add(
                    GameControlItem(
                        id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                        label = item.optString("label", "?"),
                        keyCode = item.optInt("key", KeyEvent.KEYCODE_UNKNOWN),
                        mouseButton = item.optInt("mouse", -1),
                        chat = item.optBoolean("chat", false),
                        command = item.optBoolean("command", false),
                        joystick = item.optBoolean("joystick", false),
                        keyboard = item.optBoolean("keyboard", false),
                        directionStyle = item.optInt("directionStyle", 0).coerceIn(0, 1),
                        repeat = item.optBoolean("repeat", false),
                        opacity = item.optDouble("opacity", 1.0).toFloat().coerceIn(0.3f, 1f),
                        x = item.optDouble("x", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                        y = item.optDouble("y", 0.5).toFloat().coerceIn(0.03f, 0.97f),
                        size = item.optDouble("size", 1.0).toFloat().coerceIn(0.6f, 1.8f),
                        visible = item.optBoolean("visible", true)
                    )
                )
            }
            if (list.isEmpty()) defaults() else list
        }.getOrDefault(defaults())
    }

    fun save(context: Context, instanceName: String, items: List<GameControlItem>) {
        runCatching {
            val file = file(context, instanceName)
            file.parentFile?.mkdirs()
            val array = JSONArray()
            items.forEach { item ->
                array.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("label", item.label)
                        .put("key", item.keyCode)
                        .put("mouse", item.mouseButton)
                        .put("chat", item.chat)
                        .put("command", item.command)
                        .put("joystick", item.joystick)
                        .put("keyboard", item.keyboard)
                        .put("directionStyle", item.directionStyle)
                        .put("repeat", item.repeat)
                        .put("opacity", item.opacity)
                        .put("x", item.x)
                        .put("y", item.y)
                        .put("size", item.size)
                        .put("visible", item.visible)
                )
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            FileOutputStream(tmp).use { output ->
                output.write(array.toString().toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            tmp.commitTo(file)
        }
    }

    private fun legacyDefaults(): MutableList<GameControlItem> {
        val list = mutableListOf<GameControlItem>()
        list.add(GameControlItem(label = "移动", joystick = true, x = 0.15f, y = 0.80f, size = 1.45f))
        list.add(GameControlItem(label = "背包", keyCode = KeyEvent.KEYCODE_E, x = 0.07f, y = 0.15f))
        list.add(GameControlItem(label = "丢弃", keyCode = KeyEvent.KEYCODE_Q, x = 0.07f, y = 0.28f))
        list.add(GameControlItem(label = "副手", keyCode = KeyEvent.KEYCODE_F, x = 0.07f, y = 0.41f))
        list.add(GameControlItem(label = "聊天", chat = true, x = 0.07f, y = 0.54f))
        list.add(GameControlItem(label = "命令", command = true, x = 0.07f, y = 0.67f))
        list.add(GameControlItem(label = "Esc", keyCode = KeyEvent.KEYCODE_ESCAPE, x = 0.93f, y = 0.10f, size = 0.82f))
        list.add(GameControlItem(label = "视角", keyCode = KeyEvent.KEYCODE_F5, x = 0.84f, y = 0.10f, size = 0.82f))
        list.add(GameControlItem(label = "调试", keyCode = KeyEvent.KEYCODE_F3, x = 0.75f, y = 0.10f, size = 0.82f))
        list.add(GameControlItem(label = "隐藏", keyCode = KeyEvent.KEYCODE_F1, x = 0.66f, y = 0.10f, size = 0.82f))
        list.add(GameControlItem(label = "截图", keyCode = KeyEvent.KEYCODE_F2, x = 0.57f, y = 0.10f, size = 0.82f))
        list.add(GameControlItem(label = "全屏", keyCode = KeyEvent.KEYCODE_F11, x = 0.48f, y = 0.10f, size = 0.82f))
        list.add(GameControlItem(label = "攻击", mouseButton = 0, repeat = true, x = 0.86f, y = 0.60f, size = 1.15f))
        list.add(GameControlItem(label = "使用", mouseButton = 1, x = 0.72f, y = 0.55f, size = 1.05f))
        list.add(GameControlItem(label = "跳跃", keyCode = KeyEvent.KEYCODE_SPACE, x = 0.88f, y = 0.78f, size = 1.12f))
        list.add(GameControlItem(label = "潜行", keyCode = KeyEvent.KEYCODE_SHIFT_LEFT, x = 0.72f, y = 0.84f))
        list.add(GameControlItem(label = "疾跑", keyCode = KeyEvent.KEYCODE_CTRL_LEFT, x = 0.60f, y = 0.84f))
        for (slot in 1..9) {
            list.add(GameControlItem(label = slot.toString(), keyCode = KeyEvent.KEYCODE_0 + slot,
                x = 0.28f + (slot - 1) * 0.035f, y = 0.94f, size = 0.72f))
        }
        return list
    }

    fun simplifyLegacy(items: List<GameControlItem>): MutableList<GameControlItem> {
        val legacy = legacyDefaults()
        val untouched = items.size == legacy.size && items.indices.all { i ->
            val a = items[i]; val b = legacy[i]
            a.label == b.label && a.x == b.x && a.y == b.y && a.size == b.size
        }
        if (untouched) return defaults()
        // Legacy default layouts carry a 1-9 hotkey row; drop the whole row when detected.
        val hotbarKeys = items.filter {
            it.keyCode in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 &&
                kotlin.math.abs(it.y - 0.94f) < 0.03f
        }
        if (hotbarKeys.size >= 5) {
            return items.filterNot {
                it.keyCode in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 &&
                    kotlin.math.abs(it.y - 0.94f) < 0.03f
            }.toMutableList()
        }
        return items.toMutableList()
    }

    fun defaults(): MutableList<GameControlItem> {
        val list = mutableListOf<GameControlItem>()
        list.add(GameControlItem(label = "移动", joystick = true, x = 0.15f, y = 0.80f, size = 1.45f))
        list.add(GameControlItem(label = "攻击", mouseButton = 0, x = 0.86f, y = 0.60f, size = 1.15f))
        list.add(GameControlItem(label = "使用", mouseButton = 1, x = 0.72f, y = 0.55f, size = 1.05f))
        list.add(GameControlItem(label = "跳跃", keyCode = KeyEvent.KEYCODE_SPACE, x = 0.88f, y = 0.78f, size = 1.12f))
        list.add(GameControlItem(label = "Esc", keyCode = KeyEvent.KEYCODE_ESCAPE, x = 0.93f, y = 0.10f, size = 0.82f))
        return list
    }
}
