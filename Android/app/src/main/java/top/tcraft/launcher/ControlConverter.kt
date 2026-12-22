package top.tcraft.launcher

import org.json.JSONArray
import org.json.JSONObject

object ControlConverter {
    fun fromExternal(text: String, name: String): ControlScheme? = runCatching {
        val root = JSONObject(text)
        val buttons = root.optJSONArray("buttons")
            ?: root.optJSONObject("control")?.optJSONArray("buttons")
            ?: root.optJSONArray("viewList")
            ?: JSONArray()
        val directions = root.optJSONArray("directions")
            ?: root.optJSONArray("directionList")
            ?: JSONArray()
        val items = mutableListOf<GameControlItem>()
        for (i in 0 until buttons.length()) {
            val b = buttons.optJSONObject(i) ?: continue
            val code = b.optInt("keycode", b.optInt("keyCode", 0))
            val mouse = b.optInt("mouseButton", -1)
            items += GameControlItem(
                label = b.optString("label").ifBlank { GameControlCatalog.displayLabel(code) },
                keyCode = code,
                mouseButton = mouse,
                x = b.optDouble("x", b.optDouble("xRatio", 0.5)).toFloat(),
                y = b.optDouble("y", b.optDouble("yRatio", 0.5)).toFloat(),
                size = b.optDouble("size", b.optDouble("scale", 1.0)).toFloat().coerceIn(0.4f, 3f),
                keyboard = b.optBoolean("keyboard", false),
                directionStyle = b.optInt("directionStyle", 0).coerceIn(0, 1)
            )
        }
        for (i in 0 until directions.length()) {
            val d = directions.optJSONObject(i) ?: continue
            items += GameControlItem(
                label = d.optString("label").ifBlank { "摇杆" },
                joystick = true,
                directionStyle = d.optInt("directionStyle", 0).coerceIn(0, 1),
                x = d.optDouble("x", d.optDouble("xRatio", 0.2)).toFloat(),
                y = d.optDouble("y", d.optDouble("yRatio", 0.75)).toFloat(),
                size = d.optDouble("size", 1.0).toFloat().coerceIn(0.4f, 3f)
            )
        }
        if (items.isEmpty()) return null
        ControlScheme(name = name.ifBlank { root.optString("name").ifBlank { "导入布局" } }, items = items)
    }.getOrNull()

    fun toExternal(scheme: ControlScheme): String {
        val buttons = JSONArray()
        val directions = JSONArray()
        scheme.items.forEach { item ->
            val target = if (item.joystick) directions else buttons
            target.put(JSONObject()
                .put("label", item.label)
                .put("keycode", item.keyCode)
                .put("mouseButton", item.mouseButton)
                .put("x", item.x.toDouble())
                .put("y", item.y.toDouble())
                .put("size", item.size.toDouble())
                .put("keyboard", item.keyboard)
                .put("directionStyle", item.directionStyle))
        }
        return JSONObject()
            .put("name", scheme.name)
            .put("version", scheme.version)
            .put("buttons", buttons)
            .put("directions", directions)
            .toString(2)
    }
}
