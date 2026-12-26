package top.tcraft.launcher

import android.view.KeyEvent

data class ControlOption(
    val keyCode: Int = KeyEvent.KEYCODE_UNKNOWN,
    val mouseButton: Int = -1,
    val chat: Boolean = false,
    val command: Boolean = false,
    val joystick: Boolean = false,
    val keyboard: Boolean = false,
    val directionStyle: Int = 0,
    val label: String
)

object GameControlCatalog {
    data class Group(val title: String, val options: List<ControlOption>)

    private fun keyOption(code: Int, label: String): ControlOption =
        ControlOption(keyCode = code, label = label)

    private fun letterOptions(): List<ControlOption> {
        val result = ArrayList<ControlOption>(26)
        for (code in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) {
            val char = ('A' + (code - KeyEvent.KEYCODE_A))
            result.add(keyOption(code, char.toString()))
        }
        return result
    }

    private fun digitOptions(): List<ControlOption> {
        val result = ArrayList<ControlOption>(10)
        for (code in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
            result.add(keyOption(code, (code - KeyEvent.KEYCODE_0).toString()))
        }
        return result
    }

    private fun functionOptions(): List<ControlOption> {
        val result = ArrayList<ControlOption>(12)
        for (index in 1..12) {
            val code = KeyEvent.KEYCODE_F1 + (index - 1)
            result.add(keyOption(code, "F$index"))
        }
        return result
    }

    private fun directionOptions(): List<ControlOption> = listOf(
        keyOption(KeyEvent.KEYCODE_DPAD_UP, "↑"),
        keyOption(KeyEvent.KEYCODE_DPAD_DOWN, "↓"),
        keyOption(KeyEvent.KEYCODE_DPAD_LEFT, "←"),
        keyOption(KeyEvent.KEYCODE_DPAD_RIGHT, "→")
    )

    private fun commonKeyOptions(): List<ControlOption> = listOf(
        keyOption(KeyEvent.KEYCODE_SPACE, "空格"),
        keyOption(KeyEvent.KEYCODE_ENTER, "回车"),
        keyOption(KeyEvent.KEYCODE_DEL, "退格"),
        keyOption(KeyEvent.KEYCODE_TAB, "Tab"),
        keyOption(KeyEvent.KEYCODE_ESCAPE, "Esc"),
        keyOption(KeyEvent.KEYCODE_SHIFT_LEFT, "Shift"),
        keyOption(KeyEvent.KEYCODE_CTRL_LEFT, "Ctrl"),
        keyOption(KeyEvent.KEYCODE_ALT_LEFT, "Alt"),
        keyOption(KeyEvent.KEYCODE_COMMA, ","),
        keyOption(KeyEvent.KEYCODE_PERIOD, "."),
        keyOption(KeyEvent.KEYCODE_SLASH, "/"),
        keyOption(KeyEvent.KEYCODE_MINUS, "-"),
        keyOption(KeyEvent.KEYCODE_EQUALS, "="),
        keyOption(KeyEvent.KEYCODE_LEFT_BRACKET, "["),
        keyOption(KeyEvent.KEYCODE_RIGHT_BRACKET, "]"),
        keyOption(KeyEvent.KEYCODE_SEMICOLON, ";"),
        keyOption(KeyEvent.KEYCODE_APOSTROPHE, "'"),
        keyOption(KeyEvent.KEYCODE_BACKSLASH, "\\"),
        keyOption(KeyEvent.KEYCODE_GRAVE, "`"),
        keyOption(KeyEvent.KEYCODE_CAPS_LOCK, "Caps"),
        keyOption(KeyEvent.KEYCODE_INSERT, "Ins"),
        keyOption(KeyEvent.KEYCODE_MOVE_HOME, "Home"),
        keyOption(KeyEvent.KEYCODE_MOVE_END, "End"),
        keyOption(KeyEvent.KEYCODE_PAGE_UP, "PgUp"),
        keyOption(KeyEvent.KEYCODE_PAGE_DOWN, "PgDn")
    )

    private fun mouseOptions(): List<ControlOption> = listOf(
        ControlOption(mouseButton = 0, label = "左键"),
        ControlOption(mouseButton = 1, label = "右键"),
        ControlOption(mouseButton = 2, label = "中键")
    )

    private fun inputOptions(): List<ControlOption> = listOf(
        ControlOption(chat = true, label = "聊天"),
        ControlOption(command = true, label = "命令"),
        ControlOption(joystick = true, label = "摇杆"),
        ControlOption(joystick = true, directionStyle = 1, label = "方向键"),
        ControlOption(keyboard = true, label = "虚拟键盘")
    )

    fun groups(): List<Group> = listOf(
        Group(Lang.translate("字母"), letterOptions()),
        Group(Lang.translate("数字"), digitOptions()),
        Group(Lang.translate("功能键"), functionOptions()),
        Group(Lang.translate("方向键"), directionOptions()),
        Group(Lang.translate("常用键"), commonKeyOptions()),
        Group(Lang.translate("鼠标键"), mouseOptions()),
        Group(Lang.translate("输入"), inputOptions())
    )

    fun optionForLabel(label: String): ControlOption? =
        groups().flatMap { it.options }.firstOrNull { it.label == label }

    fun displayLabel(keyCode: Int): String = when (keyCode) {
        KeyEvent.KEYCODE_SPACE -> "空格"
        KeyEvent.KEYCODE_ENTER -> "回车"
        KeyEvent.KEYCODE_DEL -> "退格"
        KeyEvent.KEYCODE_TAB -> "Tab"
        KeyEvent.KEYCODE_ESCAPE -> "Esc"
        KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> "Shift"
        KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> "Ctrl"
        KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_ALT_RIGHT -> "Alt"
        KeyEvent.KEYCODE_DPAD_UP -> "↑"
        KeyEvent.KEYCODE_DPAD_DOWN -> "↓"
        KeyEvent.KEYCODE_DPAD_LEFT -> "←"
        KeyEvent.KEYCODE_DPAD_RIGHT -> "→"
        in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> ('A' + (keyCode - KeyEvent.KEYCODE_A)).toString()
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> (keyCode - KeyEvent.KEYCODE_0).toString()
        in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12 -> "F${keyCode - KeyEvent.KEYCODE_F1 + 1}"
        else -> optionFor(keyCode)?.label ?: "?"
    }

    private fun optionFor(keyCode: Int): ControlOption? =
        commonKeyOptions().firstOrNull { it.keyCode == keyCode }

    fun describe(item: GameControlItem): String = when {
        item.joystick -> Lang.translate(if (item.directionStyle == 1) "方向键" else "摇杆")
        item.chat -> Lang.translate("聊天")
        item.command -> Lang.translate("命令")
        item.keyboard -> Lang.translate("虚拟键盘")
        item.isMouse -> when (item.mouseButton) {
            0 -> Lang.translate("左键")
            1 -> Lang.translate("右键")
            2 -> Lang.translate("中键")
            else -> Lang.translate("鼠标键")
        }
        else -> displayLabel(item.keyCode)
    }
}
