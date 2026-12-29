package top.tcraft.launcher.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.MobileGluesConfig
import top.tcraft.launcher.ui.UiController
import top.tcraft.launcher.ui.components.DialogButtons
import top.tcraft.launcher.ui.components.DialogTitle
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.SettingRow
import top.tcraft.launcher.ui.components.SliderRow
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclCheckbox
import top.tcraft.launcher.ui.components.TclDropdown
import top.tcraft.launcher.ui.components.TclInputField
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.TclColors

// MobileGlues settings used to live in the runtime settings page.
// They now open from the button next to the renderer dropdown, in a TCL
// dialog, and are committed together on confirm.
@Composable
fun GlueSettingsDialog(ui: UiController) {
    val context = LocalContext.current
    // No file IO during composition: the config JSON is read off the main
    // thread, then the form is built once from the loaded snapshot.
    val loaded by produceState<Map<String, String>?>(null, context) {
        value = withContext(Dispatchers.IO) { MobileGluesConfig.snapshot(context) }
    }
    val snapshot = loaded
    if (snapshot == null) {
        DialogTitle(Lang.translate("MobileGlues 设置"))
        TclText(Lang.translate("请稍候"), 12f, TclColors.TextSecondary)
        return
    }
    GlueSettingsContent(snapshot, ui)
}

@Composable
private fun GlueSettingsContent(saved: Map<String, String>, ui: UiController) {
    val context = LocalContext.current
    val angleOptions = listOf("按设备自动", "尽量启用", "强制关闭", "强制启用")
    var angle by remember { mutableIntStateOf(saved.intOf("enableANGLE", 0, 0, 3)) }
    val glValues = listOf(0, 46, 45, 44, 43, 42, 41, 40, 33, 32)
    val glLabels = listOf("自动（默认）", "4.6", "4.5", "4.4", "4.3", "4.2", "4.1", "4.0", "3.3", "3.2")
    var glIndex by remember {
        mutableIntStateOf(glValues.indexOf(saved.intOf("customGLVersion", 0, 0, 46)).coerceAtLeast(0))
    }
    val fsrOptions = listOf("关闭", "超高质量", "质量", "平衡", "性能")
    var fsr by remember { mutableIntStateOf(saved.intOf("fsr1Setting", 0, 0, 4)) }
    val noErrorOptions = listOf("自动", "关闭", "等级 1（部分忽略）", "等级 2（完全忽略）")
    var noError by remember { mutableIntStateOf(saved.intOf("enableNoError", 0, 0, 3)) }
    val hideOptions = listOf("关闭", "隐藏并伪装版本")
    var hide by remember { mutableIntStateOf(saved.intOf("hideMGEnvLevel", 0, 0, 1)) }
    var depthFix by remember { mutableStateOf(saved.intOf("angleDepthClearFixMode", 0, 0, 1) != 0) }
    var timerQuery by remember { mutableStateOf(saved.intOf("enableExtTimerQuery", 1, 0, 1) != 0) }
    var computeShader by remember { mutableStateOf(saved.intOf("enableExtComputeShader", 0, 0, 1) != 0) }
    var directStateAccess by remember { mutableStateOf(saved.intOf("enableExtDirectStateAccess", 0, 0, 1) != 0) }
    var cacheSize by remember { mutableStateOf(saved.intOf("maxGlslCacheSize", 32, 0, 512).toFloat()) }
    var multiDraw by remember { mutableStateOf(saved["multidrawOrder"].orEmpty()) }
    var countLaunch by remember { mutableStateOf(LauncherPrefs.settingBool("MgCountLaunch", true)) }

    DialogTitle(Lang.translate("MobileGlues 设置"))
    TclText(
        Lang.translate("默认值适合大多数设备，点确定保存，重启游戏生效。"),
        11.5f,
        TclColors.TextTertiary,
        lineHeight = 17f
    )
    Spacer(Modifier.height(8.dp))

    SettingRow("ANGLE 兼容层", "部分 Adreno 设备要靠它才正常显示") {
        TclDropdown(angleOptions, angle, width = 160.dp) { angle = it }
    }
    DividerLine()
    SettingRow("报告 GL 版本", "给游戏看的 OpenGL 版本号") {
        TclDropdown(glLabels, glIndex, width = 120.dp) { glIndex = it }
    }
    DividerLine()
    SettingRow("FSR 超分", "降低显卡压力，画面会略软") {
        TclDropdown(fsrOptions, fsr, width = 110.dp) { fsr = it }
    }
    DividerLine()
    SettingRow("GL 错误处理", "忽略驱动报错，兼容性优先") {
        TclDropdown(noErrorOptions, noError, width = 170.dp) { noError = it }
    }
    DividerLine()
    SettingRow("隐藏渲染器标识", "避免个别整合包或反作弊识别") {
        TclDropdown(hideOptions, hide, width = 150.dp) { hide = it }
    }
    DividerLine()

    Column(Modifier.fillMaxWidth()) {
        TclCheckbox(depthFix, "角深度清除修复") { depthFix = it }
        TclCheckbox(timerQuery, "扩展计时查询") { timerQuery = it }
        TclCheckbox(computeShader, "计算着色器扩展") { computeShader = it }
        TclCheckbox(directStateAccess, "直接状态访问扩展") { directStateAccess = it }
        TclCheckbox(countLaunch, "记录启动次数") { countLaunch = it }
    }
    SliderRow("GLSL 缓存上限", cacheSize, 0f, 512f, " MB") { cacheSize = it }
    TclText("0 表示不限制，默认 32 MB。", 10.5f, TclColors.TextTertiary, lineHeight = 15f)
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        TclText("MultiDraw 顺序", 12.5f, TclColors.Text, modifier = Modifier.weight(1f))
    }
    TclInputField(
        multiDraw,
        "逗号分隔，越靠前越优先；留空用默认顺序",
        Modifier.fillMaxWidth()
    ) { multiDraw = it }
    Spacer(Modifier.height(4.dp))
    TclText(
        Lang.translate("改动写入") + " " +
            java.io.File(context.filesDir, "mobileglues/config.json").absolutePath,
        10f,
        TclColors.TextTertiary,
        lineHeight = 14f
    )
    Spacer(Modifier.height(10.dp))
    DialogButtons {
        TclButton("取消", TclButtonType.Normal) { ui.close() }
        TclButton("确定", TclButtonType.Highlight) {
            val values = linkedMapOf<String, Any>(
                "enableANGLE" to angle,
                "customGLVersion" to glValues.getOrElse(glIndex) { 0 },
                "fsr1Setting" to fsr,
                "enableNoError" to noError,
                "hideMGEnvLevel" to hide,
                "angleDepthClearFixMode" to if (depthFix) 1 else 0,
                "enableExtTimerQuery" to if (timerQuery) 1 else 0,
                "enableExtComputeShader" to if (computeShader) 1 else 0,
                "enableExtDirectStateAccess" to if (directStateAccess) 1 else 0,
                "maxGlslCacheSize" to cacheSize.roundToInt().coerceIn(0, 512),
                "multidrawOrder" to multiDraw.trim()
                    .ifBlank { MobileGluesConfig.DEFAULT_MULTIDRAW_ORDER }
            )
            // Detached scope: closing the dialog cancels any composition scope,
            // which would otherwise swallow the write.
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                MobileGluesConfig.applyAll(context, values)
                withContext(kotlinx.coroutines.Dispatchers.Main) {
                    LauncherPrefs.setSetting("MgCountLaunch", countLaunch)
                    ui.close()
                    ui.toast("已保存", "MobileGlues 设置")
                }
            }
        }
    }
}

private fun Map<String, String>.intOf(key: String, fallback: Int, min: Int, max: Int): Int =
    (get(key)?.trim()?.toIntOrNull() ?: fallback).coerceIn(min, max)
