@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package top.tcraft.launcher.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.GameMenuOptions
import top.tcraft.launcher.Lang
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclCheckbox
import top.tcraft.launcher.ui.components.TclDropdown
import top.tcraft.launcher.ui.components.TclSlider
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.TclColors

@Composable
internal fun AdvancedMenuOptions(onToast: (String, String) -> Unit) {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }

    fun update(key: String, value: Any) {
        GameMenuOptions.set(context, key, value)
        revision++
    }

    @Composable
    fun BoolRow(label: String, key: String, fallback: Boolean = false) {
        val checked = if (revision >= 0) GameMenuOptions.bool(context, key, fallback) else false
        TclCheckbox(checked, Lang.translate(label)) { update(key, it) }
        Spacer(Modifier.height(2.dp))
    }

    @Composable
    fun SliderRow(label: String, key: String, fallback: Int, min: Int, max: Int) {
        val value = if (revision >= 0) GameMenuOptions.int(context, key, fallback) else fallback
        TclText(Lang.translate(label) + "  " + value, 12f, TclColors.TextSecondary)
        TclSlider(
            value = value.toFloat(),
            onValueChange = { update(key, it.toInt().coerceIn(min, max)) },
            min = min.toFloat(),
            max = max.toFloat()
        )
        Spacer(Modifier.height(6.dp))
    }

    @Composable
    fun ChoiceRow(label: String, key: String, names: List<String>, values: List<Int>? = null) {
        val stored = if (revision >= 0) GameMenuOptions.int(context, key, 0) else 0
        val index = (values?.indexOf(stored) ?: stored).coerceIn(0, names.lastIndex)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            TclText(Lang.translate(label), 12.5f, TclColors.Text, modifier = Modifier.weight(1f))
            TclDropdown(names, index, width = 170.dp) { which ->
                update(key, values?.getOrElse(which) { which } ?: which)
            }
        }
        Spacer(Modifier.height(6.dp))
    }

    GlassCard(title = Lang.translate("游戏内高级选项")) {
        Column(Modifier.padding(horizontal = 4.dp)) {
            TclText("这些选项在游戏内悬浮球菜单中也可即时调整。", 11.5f, TclColors.TextTertiary)
            Spacer(Modifier.height(10.dp))
            BoolRow("强制分辨率", GameMenuOptions.FORCE_RESOLUTION)
            BoolRow("物理鼠标模式", GameMenuOptions.PHYSICAL_MOUSE)
            BoolRow("禁用手势", GameMenuOptions.DISABLE_GESTURE)
            BoolRow("禁用左手触摸", GameMenuOptions.DISABLE_LEFT_TOUCH)
            BoolRow("滑动加速", GameMenuOptions.SLIDE_ACCELERATION)
            BoolRow("距离加速", GameMenuOptions.DISTANCE_ACCELERATION)
            BoolRow("同时视图控制", GameMenuOptions.SIMULTANEOUS_CONTROL)
            BoolRow("隐藏全部控件", GameMenuOptions.HIDE_ALL_VIEWS)
            BoolRow("隐藏悬浮球", GameMenuOptions.HIDE_MENU_VIEW)
            BoolRow("检测到外接键鼠时自动隐藏控件", GameMenuOptions.AUTO_HIDE_EXTERNAL, true)
            BoolRow("自动贴合", GameMenuOptions.AUTO_FIT, true)
            BoolRow("仅吸附相邻控件", GameMenuOptions.SNAP_ADJACENT_ONLY)
            BoolRow("显示控件边界", GameMenuOptions.SHOW_BOUNDARY)
            BoolRow("跨组编辑", GameMenuOptions.CROSS_GROUP_EDIT)
            BoolRow("显示游戏日志", GameMenuOptions.SHOW_LOG)
            BoolRow("自动显示游戏日志", GameMenuOptions.AUTO_SHOW_LOG)
            BoolRow("显示启动进度", GameMenuOptions.SHOW_LAUNCH_PROGRESS, true)
            BoolRow("性能模式", GameMenuOptions.PERFORMANCE_MODE)
            Spacer(Modifier.height(8.dp))
            ChoiceRow("手势模式", GameMenuOptions.GESTURE_MODE, listOf("建造", "战斗"))
            ChoiceRow("鼠标移动模式", GameMenuOptions.MOUSE_MOVE_MODE, listOf("点击", "滑动"))
            ChoiceRow("手柄输入模式", GameMenuOptions.GAMEPAD_INPUT_MODE, listOf("自动", "鼠标", "键盘"))
            SliderRow("窗口缩放", GameMenuOptions.WINDOW_SCALE, 100, 25, 200)
            SliderRow("鼠标大小", GameMenuOptions.MOUSE_SIZE, 15, 5, 60)
            SliderRow("物品栏宽度", GameMenuOptions.ITEM_BAR_WIDTH, 100, 50, 200)
            SliderRow("物品栏高度", GameMenuOptions.ITEM_BAR_HEIGHT, 100, 50, 200)
            SliderRow("贴合距离", GameMenuOptions.AUTO_FIT_DIST, 0, 0, 40)
            TclButton("恢复高级选项默认", TclButtonType.Normal, Modifier.height(32.dp)) {
                GameMenuOptions.KEYS.forEach { key -> update(key, GameMenuOptions.defaults(key)) }
                onToast(Lang.translate("已恢复默认"), Lang.translate("游戏内高级选项"))
            }
        }
    }
}

@Composable
internal fun ProfileCard(showDialog: (top.tcraft.launcher.ui.TclDialog) -> Unit, onToast: (String, String) -> Unit) {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    val profiles = if (revision >= 0) top.tcraft.launcher.ProfileStore.list(context) else emptyList()
    val index = profiles.indexOfFirst { it.selected }.coerceAtLeast(0)
    GlassCard(title = Lang.translate("配置档")) {
        Column(Modifier.padding(horizontal = 4.dp)) {
            TclText("为不同游戏目录保存独立的配置档。", 11.5f, TclColors.TextTertiary)
            Spacer(Modifier.height(8.dp))
            if (profiles.isNotEmpty()) {
                TclDropdown(profiles.map { it.name }, index, width = 200.dp) { which ->
                    top.tcraft.launcher.ProfileStore.select(context, profiles[which].id)
                    revision++
                    onToast(Lang.translate("已切换配置档"), profiles[which].name)
                }
                Spacer(Modifier.height(8.dp))
            }
            TclButton("新建配置档", TclButtonType.Normal, Modifier.height(32.dp)) {
                showDialog(top.tcraft.launcher.ui.TclDialog.Input(
                    Lang.translate("新建配置档"), Lang.translate("输入配置档名称"), ""
                ) { name ->
                    if (name.isNotBlank()) {
                        val items = top.tcraft.launcher.ProfileStore.list(context) +
                            top.tcraft.launcher.LaunchProfile(java.util.UUID.randomUUID().toString(), name.trim(), "", false)
                        top.tcraft.launcher.ProfileStore.save(context, items)
                        revision++
                        onToast(Lang.translate("已创建配置档"), name.trim())
                    }
                })
            }
        }
    }
}
