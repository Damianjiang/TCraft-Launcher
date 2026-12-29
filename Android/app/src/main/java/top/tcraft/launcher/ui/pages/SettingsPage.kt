package top.tcraft.launcher.ui.pages

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import top.tcraft.launcher.AppLog
import top.tcraft.launcher.AutoRam
import top.tcraft.launcher.DownloadMonitor
import top.tcraft.launcher.BuildConfig
import top.tcraft.launcher.EngineManager
import top.tcraft.launcher.GameLauncher
import top.tcraft.launcher.GamePaths
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.JarExecutor
import top.tcraft.launcher.JreManager
import top.tcraft.launcher.JreMirrors
import top.tcraft.launcher.Lang
import top.tcraft.launcher.ui.setupSectionHidden
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.UpdateCenter
import top.tcraft.launcher.MiscService
import top.tcraft.launcher.NativeGameLauncher
import top.tcraft.launcher.RendererPolicy
import top.tcraft.launcher.TclMcDirs
import top.tcraft.launcher.findActivityOrNull
import top.tcraft.launcher.ui.LocalUi
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.AutoCascadeContent
import top.tcraft.launcher.ui.components.AnimatedSectionHost
import top.tcraft.launcher.ui.components.DirectoryPickerDialog
import top.tcraft.launcher.ui.components.TclDropdown
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.KVRow
import top.tcraft.launcher.ui.components.PageHeader
import top.tcraft.launcher.ui.components.SearchField
import top.tcraft.launcher.ui.components.SettingRow
import top.tcraft.launcher.ui.components.SideNavItem
import top.tcraft.launcher.ui.components.SidebarScaffold
import top.tcraft.launcher.ui.components.SliderRow
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclCheckbox
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclRadio
import top.tcraft.launcher.ui.components.TclSwitch
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.TclColors
import java.io.File
import java.net.URL
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.PaddingValues
import top.tcraft.launcher.ui.components.SidebarItemMotion

private data class SettingsNav(val key: String, val label: String, val icon: Int)

private val resettableSections = setOf("launch", "link", "ui", "system", "java", "log", "network", "mobile")

private fun visibleSettingsNavs(): List<SettingsNav> =
    settingsNavs.filter { !setupSectionHidden(it.key) }.ifEmpty { listOf(settingsNavs.first()) }

private val settingsNavs = listOf(
    SettingsNav("launch", "启动", TclIcons.play),
    SettingsNav("link", "联机", TclIcons.globe),
    SettingsNav("ui", "个性化", TclIcons.palette),
    SettingsNav("system", "系统", TclIcons.cpu),
    SettingsNav("mobile", "手机", TclIcons.smartphone),
    SettingsNav("runtime", "运行环境", TclIcons.cpu),
    SettingsNav("control", "控制", TclIcons.sliders_horizontal),
    SettingsNav("java", "Java", TclIcons.coffee),
    SettingsNav("log", "日志", TclIcons.scroll_text),
    SettingsNav("cache", "存储与清理", TclIcons.trash_2),
    SettingsNav("network", "网络", TclIcons.network),
    SettingsNav("more", "更多", TclIcons.tool_case)
)

@Composable
fun SettingsPage(
    section: String,
    onSection: (String) -> Unit,
    onBack: () -> Unit,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenInstanceSettings: () -> Unit = {},
    onOpenEngine: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) { context.findActivityOrNull() }
    var search by remember { mutableStateOf("") }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 760.dp
        val sideWidth = if (maxWidth < 640.dp) 240.dp else if (narrow) 138.dp else 160.dp
        val edge = 28.dp
        SidebarScaffold(sideWidth, contentPadding = PaddingValues(0.dp), compactLabel = "设置分类", sidebar = {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 10.dp)) {
                    SidebarItemMotion(Modifier.padding(start = 2.dp, bottom = 0.dp)) {
                        TclText("设置", 21f, TclColors.Text, FontWeight.Bold, lineHeight = 26f)
                    }
                    Spacer(Modifier.height(10.dp))
                    SearchField(search, "搜索设置", Modifier.fillMaxWidth(), height = 30.dp) { search = it }
                    Spacer(Modifier.height(8.dp))
                }
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Desktop PageSetup search: a nav item matches on its own
                    // label or on any indexed term inside its section, with a
                    // contains hint for the latter.
                    val q = search.trim()
                    visibleSettingsNavs().mapNotNull { nav ->
                        val direct = q.isEmpty() || nav.label.contains(q, ignoreCase = true) ||
                            top.tcraft.launcher.SetupSearchIndex.matches(nav.label, q)
                        val term = if (direct) "" else
                            (top.tcraft.launcher.SetupSearchIndex.firstMatch(nav.key, q) ?: "")
                        if (!direct && term.isEmpty()) null
                        else nav to term
                    }.forEach { (nav, term) ->
                        SideNavItem(
                            title = nav.label,
                            icon = nav.icon,
                            selected = section == nav.key,
                            height = 34.dp,
                            subtitle = if (term.isEmpty()) null else
                                top.tcraft.launcher.Lang.translate("包含：%s")
                                    .replace("%s", top.tcraft.launcher.Lang.translate(term)),
                            trailing = if (nav.key in resettableSections) {
                                {
                                    TclIconButton(TclIcons.rotate_ccw, 22.dp, 12.dp) {
                                        LauncherPrefs.resetSection(nav.key)
                                        if (nav.key == "mobile") {
                                            activity?.let { top.tcraft.launcher.WindowMode.apply(it) }
                                        }
                                        onToast("已恢复默认", nav.label)
                                    }
                                }
                            } else null
                        ) { onSection(nav.key) }
                    }
                }
            }) {
            AnimatedSectionHost(section, Modifier.weight(1f).fillMaxHeight()) { current ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(remember(current) { ScrollState(0) })
                        .padding(
                            start = edge,
                            end = edge,
                            top = 22.dp,
                            bottom = 30.dp
                        )
                ) {
                    val safe = if (visibleSettingsNavs().any { it.key == current }) current else visibleSettingsNavs().first().key
                    when (safe) {
                        "launch" -> AutoCascadeContent(safe) {
                            LaunchSettings(showDialog, onToast, onOpenInstanceSettings)
                            ProfileCard(showDialog, onToast)
                        }
                        "link" -> AutoCascadeContent(safe) { LinkSettings(showDialog, onToast) }
                        "system" -> AutoCascadeContent(safe) { SystemSettings(showDialog, onToast) }
                        "mobile" -> AutoCascadeContent(safe) { MobileSettings(showDialog, onToast, activity, onSection) }
                        "runtime" -> AutoCascadeContent(safe) { RuntimeSettings(showDialog, onToast) }
                        "control" -> AutoCascadeContent(safe) {
                            ControlsSettings(showDialog, onToast)
                            AdvancedMenuOptions(onToast)
                        }
                        "java" -> AutoCascadeContent(safe) { JavaSettings(showDialog, onToast) }
                        "log" -> AutoCascadeContent(safe) { LogSettings(showDialog, onToast) }
                        "cache" -> AutoCascadeContent(safe) { CacheSettings(onToast) }
                        "network" -> AutoCascadeContent(safe) { NetworkSettings(showDialog, onToast, onOpenEngine) }
                        "more" -> AutoCascadeContent(safe) { MoreSettings(showDialog, onToast, activity) }
                        else -> AutoCascadeContent(safe) { UiSettings(showDialog, onToast) }
                    }
                }
            }
        }
    }
}

@Composable
private fun UiSettings(showDialog: (TclDialog) -> Unit, onToast: (String, String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val theme = top.tcraft.launcher.LauncherPrefs.themeIndex
    val darkMode = top.tcraft.launcher.LauncherPrefs.darkMode
    val componentOpacity = top.tcraft.launcher.LauncherPrefs.componentOpacity
    val windowOpacity = top.tcraft.launcher.LauncherPrefs.windowOpacity
    val menuAnim = top.tcraft.launcher.LauncherPrefs.menuAnimation
    val listButtons = top.tcraft.launcher.LauncherPrefs.listButtonsAlways
    val badge = top.tcraft.launcher.LauncherPrefs.accountBadge
    val titleHeight = top.tcraft.launcher.LauncherPrefs.titleBarHeight
    val logoType = top.tcraft.launcher.LauncherPrefs.logoType
    val left = top.tcraft.launcher.LauncherPrefs.titleLeft
    val menuOpacity = top.tcraft.launcher.LauncherPrefs.menuOpacity
    val animSpeed = top.tcraft.launcher.LauncherPrefs.animSpeed
    val colorful = top.tcraft.launcher.LauncherPrefs.colorfulBackground
    var refresh by remember { mutableIntStateOf(0) }
    val wallpaper = remember(refresh) { top.tcraft.launcher.WallpaperStore.current(context) }
    val wallpaperOpacity = remember(refresh) { top.tcraft.launcher.WallpaperStore.opacity() }
    val wallpaperBlur = remember(refresh) { top.tcraft.launcher.WallpaperStore.blur() }
    val wallpaperDim = remember(refresh) { top.tcraft.launcher.WallpaperStore.dim() }
    val customLogo = remember(refresh) { top.tcraft.launcher.WallpaperStore.logo(context) }
    val videoVersion = top.tcraft.launcher.VideoWallpaperStore.version
    val video = remember(refresh, videoVersion) { top.tcraft.launcher.VideoWallpaperStore.current(context) }
    val videos = remember(refresh, videoVersion) { top.tcraft.launcher.VideoWallpaperStore.list(context) }
    val fontName = top.tcraft.launcher.TclFonts.currentName
    val musicVolume = remember(refresh) { top.tcraft.launcher.MusicPlayer.volume() }
    var musicAvailable by remember { mutableIntStateOf(top.tcraft.launcher.MusicPlayer.available) }
    val wallpaperPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) { top.tcraft.launcher.WallpaperStore.save(context, uri) }
            result.onSuccess {
                refresh++
                onToast("背景已更新", it.name)
            }.onFailure { onToast("设置失败", it.message ?: "请选择图片") }
        }
    }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) { top.tcraft.launcher.WallpaperStore.saveLogo(context, uri) }
            result.onSuccess {
                top.tcraft.launcher.LauncherPrefs.updateLogoType(3)
                refresh++
                onToast("Logo 已更新", "标题栏将显示自定义图片")
            }.onFailure { onToast("设置失败", it.message ?: "请选择图片") }
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) { top.tcraft.launcher.VideoWallpaperStore.save(context, uri) }
            result.onSuccess {
                refresh++
                onToast("背景视频已更新", it.name)
            }.onFailure { onToast("设置失败", it.message ?: "请选择视频") }
        }
    }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) { top.tcraft.launcher.TclFonts.import(context, uri) }
            result.onSuccess {
                refresh++
                onToast("字体已应用", it.name)
            }.onFailure { onToast("导入失败", it.message ?: "请选择 TTF/OTF 字体") }
        }
    }
    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val count = withContext(Dispatchers.IO) { top.tcraft.launcher.MusicPlayer.import(context, uris) }
            musicAvailable = top.tcraft.launcher.MusicPlayer.available
            refresh++
            onToast(if (count > 0) "音乐已导入" else "没有可导入的音频", "共 $count 首")
        }
    }

    PageHeader("个性化", "主题、背景、声音与外观，改动即时生效。")
    Spacer(Modifier.height(16.dp))
GlassCard(title = "主题与配色") {
        TclText(
            "主题的强调色会应用到按钮、滑块与选中态，切换后立即生效。",
            12f,
            TclColors.TextSecondary,
            lineHeight = 17f
        )
        SettingRow("界面配色", "深色模式会同步切换面板、卡片、输入框与弹窗的配色。") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                listOf("跟随系统" to 0, "浅色" to 1, "深色" to 2).forEach { (label, value) ->
                    TclRadio(darkMode == value, label) {
                        top.tcraft.launcher.LauncherPrefs.updateDarkMode(value)
                        refresh++
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        val nextName = top.tcraft.launcher.LauncherPrefs.nextHiddenThemeName()
        val remain = top.tcraft.launcher.LauncherPrefs.launchesToNextUnlock()
        if (nextName.isNotEmpty()) {
            TclText(
                "隐藏主题 ${top.tcraft.launcher.LauncherPrefs.unlockedHiddenCount()}/${top.tcraft.launcher.LauncherPrefs.hiddenThemeCount()}" +
                    " · 每累计启动 99 次解锁一个，再启动 $remain 次可解锁「$nextName」",
                12f,
                TclColors.TextTertiary,
                lineHeight = 16f
            )
        }
        Spacer(Modifier.height(6.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = when {
                maxWidth < 300.dp -> 3
                maxWidth < 420.dp -> 4
                maxWidth < 540.dp -> 5
                else -> 7
            }
            Column {
                top.tcraft.launcher.ui.theme.ThemePresets.chunked(columns).forEachIndexed { rowIndex, row ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        row.forEachIndexed { colIndex, preset ->
                            val index = rowIndex * columns + colIndex
                            Box(Modifier.weight(1f).height(22.dp)) {
                                TclRadio(
                                    selected = theme == index,
                                    text = top.tcraft.launcher.Lang.translate(preset.name),
                                    enabled = top.tcraft.launcher.LauncherPrefs.isThemeUnlocked(index)
                                ) {
                                    top.tcraft.launcher.LauncherPrefs.updateTheme(index)
                                    onToast("主题已切换", top.tcraft.launcher.Lang.translate(preset.name))
                                }
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        SliderRow("组件半透明", componentOpacity, 0f, 100f) {
            top.tcraft.launcher.LauncherPrefs.updateComponentOpacity(it)
        }
        SliderRow("不透明度", windowOpacity, 40f, 100f) {
            top.tcraft.launcher.LauncherPrefs.updateWindowOpacity(it)
        }
    }
    Spacer(Modifier.height(16.dp))
GlassCard(title = "弹出菜单") {
        TclCheckbox(menuAnim, "启用弹出菜单动画效果") {
            top.tcraft.launcher.LauncherPrefs.updateMenuAnimation(it)
        }
        TclText(
            "弹出菜单卡片独立于「组件半透明」——组件半透明作用于全局卡片。",
            12f,
            TclColors.Gray3,
            lineHeight = 17f
        )
    }
    Spacer(Modifier.height(16.dp))
GlassCard(title = "列表按钮") {
        TclCheckbox(listButtons, "所有列表的操作按钮常驻显示") {
            top.tcraft.launcher.LauncherPrefs.updateListButtonsAlways(it)
        }
        TclText(
            "开启后按钮会一直占住右侧空间，列表标题可显示的宽度会略微变窄。",
            12f,
            TclColors.Gray3,
            lineHeight = 16f
        )
    }
    Spacer(Modifier.height(16.dp))
GlassCard(title = "界面细节") {
        SliderRow("动画速度", animSpeed.toFloat(), 0f, 200f, "%") {
            top.tcraft.launcher.LauncherPrefs.updateAnimSpeed(it.toInt())
        }
        TclCheckbox(badge, "在标题栏显示账户头像与名字") {
            top.tcraft.launcher.LauncherPrefs.updateAccountBadge(it)
        }
        val heights = listOf(40, 44, 48, 54, 60)
        SettingRow("标题栏高度") {
            TclDropdown(
                heights.map { "$it" + if (it == 48) top.tcraft.launcher.Lang.translate("（默认）") else "" },
                heights.indexOf(titleHeight).coerceAtLeast(0),
                width = 140.dp
            ) { i ->
                top.tcraft.launcher.LauncherPrefs.updateTitleBarHeight(heights[i])
            }
        }
        val logoLabels = listOf("不显示", "默认文字 TCL", "自定义文字", "自定义图片")
        SettingRow("标题栏 Logo") {
            TclDropdown(
                logoLabels,
                logoType.coerceIn(0, 3),
                width = 140.dp
            ) { i ->
                top.tcraft.launcher.LauncherPrefs.updateLogoType(i)
            }
        }
        SettingRow("标题栏文字", "自定义 Logo 文案") {
            PlainField(
                top.tcraft.launcher.LauncherPrefs.logoText,
                Modifier.width(100.dp)
            ) { top.tcraft.launcher.LauncherPrefs.updateLogoText(it) }
        }
        SettingRow(
            "自定义 Logo 图片",
            if (customLogo == null) "选择一张 PNG，会显示在标题栏左侧。"
            else "TCL/Logo.png · ${DownloadMonitor.formatBytes(customLogo.length())}"
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                top.tcraft.launcher.ui.components.TclButton("选择", TclButtonType.Theme, Modifier.height(27.dp)) {
                    logoPicker.launch(arrayOf("image/*"))
                }
                if (customLogo != null) {
                    top.tcraft.launcher.ui.components.TclButton("移除", TclButtonType.Normal, Modifier.height(27.dp)) {
                        top.tcraft.launcher.WallpaperStore.clearLogo(context)
                        if (top.tcraft.launcher.LauncherPrefs.logoType == 3) {
                            top.tcraft.launcher.LauncherPrefs.updateLogoType(1)
                        }
                        refresh++
                        onToast("Logo 已移除", "标题栏恢复默认文字")
                    }
                }
            }
        }
        TclCheckbox(left, "标题栏内容居左") {
            top.tcraft.launcher.LauncherPrefs.updateTitleLeft(it)
        }
        SliderRow("弹出菜单不透明度", menuOpacity.toFloat(), 0f, 100f, "%") {
            top.tcraft.launcher.LauncherPrefs.updateMenuOpacity(it.toInt())
        }
        SettingRow("最大帧率") {
            val fpsValues = listOf(0, 30, 60, 90, 120, 144, 240)
            val fpsLabels = listOf("不限制", "30 FPS", "60 FPS", "90 FPS", "120 FPS", "144 FPS", "240 FPS")
            TclDropdown(
                fpsLabels,
                fpsValues.indexOf(top.tcraft.launcher.LauncherPrefs.maxFps).coerceAtLeast(0),
                width = 120.dp
            ) { i ->
                top.tcraft.launcher.LauncherPrefs.updateMaxFps(fpsValues[i])
                context.findActivityOrNull()?.let { act ->
                    top.tcraft.launcher.WindowMode.apply(act)
                    top.tcraft.launcher.LauncherPerformance.applyMaxFps(act)
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
GlassCard(title = "辅助设置") {
        TclCheckbox(top.tcraft.launcher.LauncherPrefs.jankGuard, "卡顿守护（连续掉帧时自动降低动画）") {
            top.tcraft.launcher.LauncherPrefs.updateJankGuard(it)
        }
        TclText("掉帧时自动关闭动画与阴影。", 12f, TclColors.Gray3, lineHeight = 17f)
    }
    Spacer(Modifier.height(16.dp))
GlassCard(title = "字体") {
        TclText(
            if (fontName.isBlank()) "当前使用系统默认字体。导入 TTF / OTF 后会应用到整个启动器。"
            else "当前字体：$fontName",
            12f,
            TclColors.TextSecondary,
            lineHeight = 17f
        )
        Spacer(Modifier.height(6.dp))
        TclText("字体预览 The quick brown fox 中文 123", 16f, TclColors.Text)
        Spacer(Modifier.height(4.dp))
        SliderRow("界面字体大小", top.tcraft.launcher.LauncherPrefs.fontScale.toFloat(), 75f, 150f, "%") {
            top.tcraft.launcher.LauncherPrefs.updateFontScale(it.roundToInt())
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            top.tcraft.launcher.ui.components.TclButton("导入字体", TclButtonType.Theme, Modifier.height(28.dp)) {
                fontPicker.launch(arrayOf("font/*", "application/octet-stream"))
            }
            if (fontName.isNotBlank()) {
                top.tcraft.launcher.ui.components.TclButton("恢复默认", TclButtonType.Normal, Modifier.height(28.dp)) {
                    top.tcraft.launcher.TclFonts.clear()
                    refresh++
                    onToast("已恢复默认字体", "界面字体会立即刷新")
                }
            }
            top.tcraft.launcher.ui.components.TclButton("字体目录", TclButtonType.Normal, Modifier.height(28.dp)) {
                showDialog(TclDialog.FileBrowser("字体目录", top.tcraft.launcher.TclFonts.dir(context).absolutePath))
            }
        }
        Spacer(Modifier.height(8.dp))
        top.tcraft.launcher.ui.components.TclButton("恢复默认字号", TclButtonType.Normal) {
            top.tcraft.launcher.LauncherPrefs.updateFontScale(100)
            onToast("已恢复默认字号", "100%")
        }
        val fonts = remember(refresh) { top.tcraft.launcher.TclFonts.list(context) }
        if (fonts.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            var fontIndex by remember(fonts.size, refresh) {
                mutableIntStateOf(fonts.indexOfFirst { it.name == fontName }.coerceAtLeast(0))
            }
            SettingRow("已导入字体", "共 ${fonts.size} 个") {
                TclDropdown(fonts.map { it.name }, fontIndex.coerceIn(fonts.indices), width = 150.dp) { index ->
                    fontIndex = index
                    top.tcraft.launcher.TclFonts.select(context, fonts[index])
                    refresh++
                    onToast("字体已切换", fonts[index].name)
                }
            }
        }
    }
    if (!LauncherPrefs.settingBool("UiHiddenFunctionHidden", false)) {
        Spacer(Modifier.height(16.dp))
        GlassCard(title = "功能隐藏") {
            HiddenFeatureCard(showDialog = showDialog, onToast = onToast)
        }
    }
    Spacer(Modifier.height(16.dp))
    if (theme == 14) {
        GlassCard(title = "自定义主题色") {
            SliderRow("色调", top.tcraft.launcher.LauncherPrefs.customHue.toFloat(), 0f, 360f, suffix = "°") {
                top.tcraft.launcher.LauncherPrefs.updateCustomTheme(
                    it.toInt(),
                    top.tcraft.launcher.LauncherPrefs.customSat,
                    top.tcraft.launcher.LauncherPrefs.customLight,
                    top.tcraft.launcher.LauncherPrefs.customDelta
                )
            }
            SliderRow("饱和度", top.tcraft.launcher.LauncherPrefs.customSat.toFloat(), 0f, 100f) {
                top.tcraft.launcher.LauncherPrefs.updateCustomTheme(
                    top.tcraft.launcher.LauncherPrefs.customHue,
                    it.toInt(),
                    top.tcraft.launcher.LauncherPrefs.customLight,
                    top.tcraft.launcher.LauncherPrefs.customDelta
                )
            }
            SliderRow("亮度", top.tcraft.launcher.LauncherPrefs.customLight.toFloat(), 0f, 100f) {
                top.tcraft.launcher.LauncherPrefs.updateCustomTheme(
                    top.tcraft.launcher.LauncherPrefs.customHue,
                    top.tcraft.launcher.LauncherPrefs.customSat,
                    it.toInt(),
                    top.tcraft.launcher.LauncherPrefs.customDelta
                )
            }
            SliderRow("标题栏色相偏移", top.tcraft.launcher.LauncherPrefs.customDelta.toFloat(), 0f, 180f, "°") {
                top.tcraft.launcher.LauncherPrefs.updateCustomTheme(
                    top.tcraft.launcher.LauncherPrefs.customHue,
                    top.tcraft.launcher.LauncherPrefs.customSat,
                    top.tcraft.launcher.LauncherPrefs.customLight,
                    it.toInt()
                )
            }
        }
    }

    Spacer(Modifier.height(16.dp))
    GlassCard(title = "背景") {
        TclCheckbox(colorful, "叠加彩色背景") {
            top.tcraft.launcher.LauncherPrefs.updateColorfulBackground(it)
        }
        TclText(
            "关闭后，设置、实例与下载等页面使用纯色背景；首页壁纸不受影响。",
            11.5f,
            TclColors.TextTertiary,
            lineHeight = 16f
        )
        Spacer(Modifier.height(8.dp))
        SettingRow(
            "自定义背景图片",
            if (wallpaper == null) "未设置。支持 PNG / JPG / WebP，存放在 TCL/Pictures。"
            else wallpaper.name
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                top.tcraft.launcher.ui.components.TclButton("选择", TclButtonType.Theme, Modifier.height(27.dp)) {
                    wallpaperPicker.launch(arrayOf("image/*"))
                }
                if (wallpaper != null) {
                    top.tcraft.launcher.ui.components.TclButton("清除", TclButtonType.Normal, Modifier.height(27.dp)) {
                        top.tcraft.launcher.WallpaperStore.clearCurrent()
                        refresh++
                        onToast("背景已清除", "恢复默认渐变背景")
                    }
                }
            }
        }
        if (wallpaper != null) {
            SliderRow("背景不透明度", wallpaperOpacity.toFloat(), 10f, 100f, " %") {
                top.tcraft.launcher.WallpaperStore.setOpacity(it.toInt())
                refresh++
            }
            SliderRow("背景模糊", wallpaperBlur.toFloat(), 0f, 25f, " px") {
                top.tcraft.launcher.WallpaperStore.setBlur(it.toInt())
                refresh++
            }
            SliderRow("背景暗化", wallpaperDim.toFloat(), 0f, 80f, " %") {
                top.tcraft.launcher.WallpaperStore.setDim(it.toInt())
                refresh++
            }
            val rotateValues = listOf(0, 1, 5, 15, 30, 60)
            val rotateLabels = listOf("关闭", "每 1 分钟", "每 5 分钟", "每 15 分钟", "每 30 分钟", "每 60 分钟")
            val suitValues = listOf(0, 4, 1, 3, 5, 9, 7, 11, 2, 12, 6, 10, 8)
            val suitLabels = listOf(
                "自动", "平铺", "居中", "拉伸",
                "左上（保持比例）", "左中（保持比例）", "左下（保持比例）",
                "中上（保持比例）", "居中（保持比例）", "中下（保持比例）",
                "右上（保持比例）", "右中（保持比例）", "右下（保持比例）"
            )
            SettingRow("自适应方式", "背景图片在窗口中的填充与对齐方式") {
                TclDropdown(
                    suitLabels,
                    suitValues.indexOf(top.tcraft.launcher.WallpaperStore.suit()).coerceAtLeast(0),
                    width = 145.dp
                ) { index ->
                    top.tcraft.launcher.WallpaperStore.setSuit(suitValues[index])
                    refresh++
                }
            }
            SettingRow("自动轮播", "在 TCL/Pictures 中的图片之间循环") {
                TclDropdown(
                    rotateLabels,
                    rotateValues.indexOf(top.tcraft.launcher.WallpaperStore.rotateMinutes()).coerceAtLeast(0),
                    width = 120.dp
                ) { index ->
                    top.tcraft.launcher.WallpaperStore.setRotateMinutes(rotateValues[index])
                    refresh++
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        SettingRow(
            "自定义背景视频",
            if (video == null) "支持 MP4 / M4V / MOV / WebM，循环静音播放，优先于背景图片。"
            else "正在使用 ${video.name}"
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                top.tcraft.launcher.ui.components.TclButton("选择", TclButtonType.Theme, Modifier.height(27.dp)) {
                    videoPicker.launch(arrayOf("video/*"))
                }
                if (video != null) {
                    top.tcraft.launcher.ui.components.TclButton("清除", TclButtonType.Normal, Modifier.height(27.dp)) {
                        top.tcraft.launcher.VideoWallpaperStore.clear()
                        refresh++
                        onToast("背景视频已清除", "恢复背景图片或默认渐变")
                    }
                }
            }
        }
        if (videos.isNotEmpty()) {
            var videoIndex by remember(videos.size, video?.absolutePath) {
                mutableIntStateOf(videos.indexOfFirst { it.absolutePath == video?.absolutePath }.coerceAtLeast(0))
            }
            SettingRow("已导入视频", "共 ${videos.size} 个") {
                TclDropdown(videos.map { it.name }, videoIndex.coerceIn(videos.indices), width = 150.dp) { index ->
                    videoIndex = index
                    top.tcraft.launcher.VideoWallpaperStore.select(videos[index])
                    refresh++
                    onToast("背景视频已切换", videos[index].name)
                }
            }
            if (videos.size >= 2) {
                Spacer(Modifier.height(4.dp))
                top.tcraft.launcher.ui.components.TclButton("打开视频目录", TclButtonType.Normal, Modifier.height(27.dp)) {
                    showDialog(TclDialog.FileBrowser("背景视频目录", top.tcraft.launcher.VideoWallpaperStore.dir(context).absolutePath))
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
GlassCard(title = "背景音乐") {
        SliderRow("音量", top.tcraft.launcher.MusicPlayer.volume().toFloat(), 0f, 100f, "%") {
            top.tcraft.launcher.MusicPlayer.setVolume(it.roundToInt())
            refresh++
        }
        TclCheckbox(
            top.tcraft.launcher.LauncherPrefs.settingBool("UiMusicRandom", top.tcraft.launcher.LauncherPrefs.settingBool("MusicRandom", false)),
            "随机播放"
        ) {
            top.tcraft.launcher.LauncherPrefs.setSetting("UiMusicRandom", it)
            top.tcraft.launcher.LauncherPrefs.setSetting("MusicRandom", it)
        }
        TclCheckbox(
            top.tcraft.launcher.LauncherPrefs.settingBool("UiMusicAuto", top.tcraft.launcher.LauncherPrefs.settingBool("MusicAutoPlay", false)),
            "启动时自动播放"
        ) {
            top.tcraft.launcher.LauncherPrefs.setSetting("UiMusicAuto", it)
            top.tcraft.launcher.LauncherPrefs.setSetting("MusicAutoPlay", it)
        }
        val musicStartOn = top.tcraft.launcher.LauncherPrefs.settingBool("UiMusicStart", false)
        val musicStopOn = top.tcraft.launcher.LauncherPrefs.settingBool(
            "UiMusicStop",
            top.tcraft.launcher.LauncherPrefs.settingBool("MusicPauseGame", true)
        )
        TclCheckbox(musicStartOn, "游戏启动后自动开始播放，游戏退出后自动暂停播放") { on ->
            top.tcraft.launcher.LauncherPrefs.setSetting("UiMusicStart", on)
            if (on) top.tcraft.launcher.LauncherPrefs.setSetting("UiMusicStop", false)
        }
        TclCheckbox(musicStopOn, "游戏启动后自动暂停播放，游戏退出后自动开始播放") { on ->
            top.tcraft.launcher.LauncherPrefs.setSetting("UiMusicStop", on)
            top.tcraft.launcher.LauncherPrefs.setSetting("MusicPauseGame", on)
            if (on) top.tcraft.launcher.LauncherPrefs.setSetting("UiMusicStart", false)
        }
        Spacer(Modifier.height(6.dp))
        TclText(
            if (musicAvailable == 0) "把音乐放进 TCL/Music，或点击下方导入。支持 MP3 / WAV / OGG / M4A / FLAC / AAC。"
            else "已找到 $musicAvailable 首音乐，播放状态会显示在标题栏按钮上。",
            12f,
            TclColors.TextSecondary,
            lineHeight = 17f
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            top.tcraft.launcher.ui.components.TclButton("导入音乐", TclButtonType.Normal) {
                musicPicker.launch(arrayOf("audio/*"))
            }
            top.tcraft.launcher.ui.components.TclButton(
                if (top.tcraft.launcher.MusicPlayer.playing) "暂停" else "播放",
                TclButtonType.Normal
            ) {
                val ok = top.tcraft.launcher.MusicPlayer.playPause(context)
                refresh++
                val failure = top.tcraft.launcher.MusicPlayer.error
                if (!ok) onToast("没有音乐", failure.ifBlank { "请先导入音频文件" })
                else if (failure.isNotBlank()) onToast("播放失败", failure)
            }
            top.tcraft.launcher.ui.components.TclButton("打开文件夹", TclButtonType.Normal) {
                showDialog(TclDialog.FileBrowser("音乐目录", top.tcraft.launcher.MusicPlayer.dir(context).absolutePath))
            }
        }
        if (top.tcraft.launcher.MusicPlayer.trackName.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            TclText(
                "正在播放：${top.tcraft.launcher.MusicPlayer.trackName}",
                12f,
                TclColors.Gray3
            )
        }
    }
}

@Composable
private fun MobileSettings(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    activity: android.app.Activity?,
    onSection: (String) -> Unit = {}
) {
    val fullscreen = top.tcraft.launcher.LauncherPrefs.fullscreen
    val orientation = top.tcraft.launcher.LauncherPrefs.orientation
    val keepOn = top.tcraft.launcher.LauncherPrefs.keepScreenOn
    val notchSafe = top.tcraft.launcher.LauncherPrefs.notchSafe
    val toggleNotchSafe: () -> Unit = {
        top.tcraft.launcher.LauncherPrefs.updateNotchSafe(!notchSafe)
        activity?.let { act -> top.tcraft.launcher.WindowMode.apply(act) }
        Unit
    }
    val haptics = top.tcraft.launcher.LauncherPrefs.haptics
    val appScale = top.tcraft.launcher.LauncherPrefs.appScale
    val rendererItemsMobile = RendererPolicy.GLOBAL_OPTIONS.map { RendererPolicy.globalLabel(it) }
    val rendererValueMobile = LauncherPrefs.settingInt("LaunchAdvanceRenderer", RendererPolicy.MOBILE_GLUES)
        .takeIf { it in RendererPolicy.GLOBAL_OPTIONS } ?: RendererPolicy.MOBILE_GLUES
    val rendererIndexMobile = RendererPolicy.GLOBAL_OPTIONS.indexOf(rendererValueMobile)
    var versionAdapt by remember { mutableStateOf(RendererPolicy.versionAdaptEnabled()) }
    val mgMinMinor = RendererPolicy.mobileGluesMinMinor()
    val mgMinLabels = RendererPolicy.MG_MIN_OPTIONS.map { "1.$it" }
    val mgMinIndex = RendererPolicy.MG_MIN_OPTIONS.indexOf(mgMinMinor).coerceAtLeast(0)

    PageHeader("手机", "全屏、刘海、屏幕方向、渲染器、界面缩放与系统交互，改动立即生效。")
    GlassCard(title = "触控布局") {
        SettingRow("游戏内按键布局", "调整虚拟按键的位置、大小、透明度与按键，支持拖动预览并自动保存") {
            TclButton("打开布局设置", TclButtonType.Theme, Modifier.height(30.dp)) { onSection("control") }
        }
        TclText(
            "每个实例有独立布局，游戏中也可从菜单进入编辑；编辑后的配置下次启动游戏自动加载。",
            11.5f, TclColors.TextTertiary, lineHeight = 16f
        )
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(title = "渲染器") {
        SettingRow("游戏渲染器", "下次启动游戏生效；旧版本会自动回退到 GL4ES") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TclDropdown(
                    rendererItemsMobile,
                    rendererIndexMobile.coerceAtLeast(0),
                    width = 190.dp
                ) { i ->
                    LauncherPrefs.setSetting(
                        "LaunchAdvanceRenderer",
                        RendererPolicy.GLOBAL_OPTIONS.getOrElse(i) { RendererPolicy.MOBILE_GLUES }
                    )
                    onToast("渲染器已切换", rendererItemsMobile.getOrElse(i) { "" })
                }
                TclButton("设置", TclButtonType.Normal, Modifier.height(30.dp)) {
                    showDialog(TclDialog.GlueSettings)
                }
            }
        }
        TclCheckbox(versionAdapt, "按游戏版本自动适配渲染器") {
            versionAdapt = it
            LauncherPrefs.setSetting(RendererPolicy.KEY_VERSION_ADAPT, it)
        }
        TclText(
            "开启后，所选渲染器与当前游戏版本不兼容时自动切换到适配的渲染器；关闭则始终使用所选渲染器。",
            11.5f, TclColors.TextTertiary, lineHeight = 16f
        )
        Spacer(Modifier.height(6.dp))
        SettingRow("MobileGlues 最低版本", "低于该版本不使用 MobileGlues，旧版本优先使用 VGPU") {
            TclDropdown(mgMinLabels, mgMinIndex, width = 120.dp) { i ->
                LauncherPrefs.setSetting(
                    RendererPolicy.KEY_MG_MIN_MINOR,
                    RendererPolicy.MG_MIN_OPTIONS.getOrElse(i) { 17 }
                )
                onToast("版本规则已更新", mgMinLabels.getOrElse(i) { "" })
            }
        }
        TclText(
            "VGPU 仅支持 1.16 及更早版本；其余版本自动使用 GL4ES。实例可在自己的设置里独立选择或跟随全局。",
            11.5f, TclColors.TextTertiary, lineHeight = 16f
        )
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(title = "应用界面") {
        val scales = (75..125 step 5).toList()
        SettingRow(
            "总体界面缩放",
            "等比缩放整个启动器界面，选择后立即生效，不会重建页面"
        ) {
            TclDropdown(
                scales.map { "$it%" },
                scales.indexOf(appScale).coerceAtLeast(0),
                width = 92.dp
            ) { i ->
                LauncherPrefs.updateAppScale(scales[i])
                onToast("界面缩放已应用", "${scales[i]}%")
            }
        }
        TclText(
            "75% 显示更多内容，125% 更易点击；缩放只改变界面尺寸，不改变系统字体与显示分辨率。",
            11.5f,
            TclColors.TextTertiary,
            lineHeight = 16f
        )
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(title = "显示") {
        val toggleFullscreen: () -> Unit = {
            val next = !fullscreen
            top.tcraft.launcher.LauncherPrefs.updateFullscreen(next)
            activity?.let { act -> top.tcraft.launcher.WindowMode.apply(act) }
            Unit
        }
        SettingRow("全屏显示", "隐藏状态栏与导航栏，内容延伸到屏幕边缘", onClick = toggleFullscreen) {
            TclSwitch(fullscreen) {
                top.tcraft.launcher.LauncherPrefs.updateFullscreen(it)
                activity?.let { act -> top.tcraft.launcher.WindowMode.apply(act) }
            }
        }
        SettingRow(
            "刘海保护",
            "默认关闭，标题栏与页面不再被刘海安全区挤压；需要避让时再打开",
            onClick = toggleNotchSafe
        ) {
            TclSwitch(notchSafe) {
                top.tcraft.launcher.LauncherPrefs.updateNotchSafe(it)
                activity?.let { act -> top.tcraft.launcher.WindowMode.apply(act) }
            }
        }
        val sidebarSide = top.tcraft.launcher.LauncherPrefs.sidebarSide
        val sidebarLabels = listOf("自动（刘海对侧）", "左侧", "右侧")
        SettingRow("侧边栏位置", "自动时放在没有刘海的一侧，也可以手动固定") {
            TclDropdown(sidebarLabels, sidebarSide.coerceIn(0, 2), width = 156.dp) { i ->
                top.tcraft.launcher.LauncherPrefs.updateSidebarSide(i)
            }
        }
        val orientationLabels = listOf("跟随系统", "竖屏", "横屏")
        SettingRow("屏幕方向", "竖屏下为窄屏布局，横屏与电脑版比例一致") {
            TclDropdown(orientationLabels, orientation.coerceIn(0, 2), width = 120.dp) { i ->
                top.tcraft.launcher.LauncherPrefs.updateOrientation(i)
                activity?.let { act -> top.tcraft.launcher.WindowMode.apply(act) }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(title = "交互") {
        val context = androidx.compose.ui.platform.LocalContext.current
        val kept = activity?.window?.attributes?.flags?.let { flags ->
            flags and android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        } == true
        val toggleKeepOn: () -> Unit = {
            val next = !keepOn
            top.tcraft.launcher.LauncherPrefs.updateKeepScreenOn(next)
            activity?.let { act -> top.tcraft.launcher.WindowMode.apply(act) }
            Unit
        }
        SettingRow(
            "屏幕常亮",
            when {
                !keepOn -> "启动器打开时保持屏幕不熄灭"
                kept -> "已生效：当前窗口保持常亮"
                else -> "已开启，切回启动器或重新进入后生效"
            },
            onClick = toggleKeepOn
        ) {
            TclSwitch(keepOn) {
                top.tcraft.launcher.LauncherPrefs.updateKeepScreenOn(it)
                activity?.let { act -> top.tcraft.launcher.WindowMode.apply(act) }
            }
        }
        val hapticReady = top.tcraft.launcher.Haptics.available(context)
        val toggleHaptics = {
            if (hapticReady) {
                val next = !haptics
                top.tcraft.launcher.LauncherPrefs.updateHaptics(next)
                if (next) top.tcraft.launcher.Haptics.tap(context)
            }
        }
        SettingRow(
            "点击震动",
            if (hapticReady) "按钮与列表点击时给出轻微触感反馈" else "当前设备没有震动马达，这项设置不会产生效果",
            onClick = toggleHaptics
        ) {
            if (hapticReady) {
                TclSwitch(haptics) { on ->
                    top.tcraft.launcher.LauncherPrefs.updateHaptics(on)
                    if (on) top.tcraft.launcher.Haptics.tap(context)
                }
            } else {
                TclText("不支持", 11f, TclColors.TextTertiary)
            }
        }
    }
}


@Composable
private fun LaunchSettings(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenInstanceSettings: () -> Unit
) {
    val context = LocalContext.current
    val isolationItems = listOf(
        "关闭",
        "隔离可安装 Mod 的版本",
        "隔离非正式版",
        "隔离可安装 Mod 的版本与非正式版",
        "隔离所有版本"
    )
    val visibilityItems = listOf(
        "游戏启动后立即关闭",
        "游戏启动后隐藏，退出后关闭",
        "游戏启动后隐藏，退出后重新打开",
        "游戏启动后最小化",
        "游戏启动后保持不变"
    )
    val visibilityValues = listOf(0, 2, 3, 4, 5)
    val priorityItems = listOf(
        "高（游戏优先）",
        "中（平衡）",
        "低（其他程序优先）",
        "极高（可能卡顿）",
        "实时（不推荐）"
    )
    val gcItems = listOf("尽量使用 ZGC", "尽量使用分代 ZGC", "标准 G1GC", "不指定（可自定义）", "调优 G1GC")
    val ipItems = listOf("IPv4 优先", "Java 默认", "IPv6 优先")
    val rendererItems = RendererPolicy.GLOBAL_OPTIONS.map { RendererPolicy.globalLabel(it) }

    val physicalMb = remember(context) { AutoRam.deviceTotalMb(context) }
    // Reserve 800/1024MB for the system on big devices and cap at
    // min(1024MB, total) on small or 32-bit ones; the 4096MB ceiling let a
    // 2GB device pick -Xmx4096M. Cache it: getMemoryInfo() is a system call.
    val maxMemory = remember(context) { AutoRam.maxSettingMb(context) }
    val isolation = LauncherPrefs.settingInt("LaunchIsolation", 4).coerceIn(0, 4)
    val visibilityValue = LauncherPrefs.settingInt("LaunchVisibility", 5)
    val visibilityIndex = visibilityValues.indexOf(visibilityValue).let { if (it < 0) 0 else it }
    val priority = LauncherPrefs.settingInt("LaunchPriority", 1).coerceIn(0, 4)
    val windowType = LauncherPrefs.settingInt("LaunchWindowType", 1).coerceIn(0, 4)
    val ramType = LauncherPrefs.settingInt("LaunchRamType", 0)
    val autoMb = remember(context) { top.tcraft.launcher.AutoRam.recommendedMb(context) }
    // Sync the stored value in both modes so the preview matches launch args;
    // AutoRam.apply() writes the recommendation in auto mode and only clamps
    // legacy values in custom mode.
    LaunchedEffect(ramType, autoMb) {
        AutoRam.apply(context)
    }
    val ramMax = LauncherPrefs.settingInt("LaunchRamMax", AutoRam.MIN_MB)
        .coerceIn(AutoRam.MIN_MB, maxMemory)
    val ramMin = LauncherPrefs.settingInt("LaunchRamMin", 0).coerceIn(0, ramMax)
    val customRam = ramType == 1
    val shownMax = if (customRam) ramMax else autoMb.coerceIn(AutoRam.MIN_MB, maxMemory)
    val shownMin = if (customRam) ramMin else 0
    var ramOverrides by remember { mutableIntStateOf(top.tcraft.launcher.InstanceConfig.ramOverrides()) }
    val optimizeRam = LauncherPrefs.settingBool("LaunchOptimizeRam", true)
    val jvmArgs = LauncherPrefs.settingString("LaunchJvmArgs")
    val gameArgs = LauncherPrefs.settingString("LaunchGameArgs")
    val preCommand = LauncherPrefs.settingString("LaunchPreCommand")
    val preWait = LauncherPrefs.settingBool("LaunchPreCommandWait", true)
    val javaPaths = javaRuntimePaths(context)
    val selectedJava = LauncherPrefs.settingString("LaunchJavaPath")
    val gc = LauncherPrefs.settingInt("LaunchAdvanceGC", 3).coerceIn(0, 4)
    val ipStack = LauncherPrefs.settingInt("LaunchIpStack", 1).coerceIn(0, 2)
    val classpathHead = LauncherPrefs.settingString("LaunchAdvanceClasspathHead")
    val lockMemory = LauncherPrefs.settingBool("LaunchAdvanceLockMemory", false)
    val crashAnalysis = LauncherPrefs.settingBool("LaunchCrashAnalysis", true)
    val rendererValue = LauncherPrefs.settingInt("LaunchAdvanceRenderer", RendererPolicy.MOBILE_GLUES)
        .takeIf { it in RendererPolicy.GLOBAL_OPTIONS } ?: RendererPolicy.MOBILE_GLUES
    val renderer = RendererPolicy.GLOBAL_OPTIONS.indexOf(rendererValue)

    PageHeader("启动", "版本、窗口、内存与高级启动选项。改动自动保存。")
    GlassCard(title = "启动选项") {
        ChoiceSetting(
            "默认版本隔离",
            "每个版本使用独立游戏目录，libraries 与 assets 仍然共用。",
            isolationItems,
            isolation,
            showDialog = showDialog,
            width = 220.dp
        ) { i -> LauncherPrefs.setSetting("LaunchIsolation", i) }
        TextSetting(
            "游戏窗口标题",
            "留空使用游戏默认标题",
            LauncherPrefs.settingString("LaunchWindowTitle"),
            190.dp
        ) { LauncherPrefs.setSetting("LaunchWindowTitle", it) }
        TextSetting(
            "自定义信息",
            "显示在标题栏与诊断信息中",
            LauncherPrefs.settingString("LaunchCustomInfo", "TCL"),
            120.dp
        ) { LauncherPrefs.setSetting("LaunchCustomInfo", it.take(24)) }
        ChoiceSetting(
            "启动器可见性",
            "游戏起来后启动器还在～ 想省内存就关掉或藏起来",
            visibilityItems,
            visibilityIndex,
            showDialog = showDialog,
            width = 210.dp
        ) { i -> LauncherPrefs.setSetting("LaunchVisibility", visibilityValues[i]) }
        // Same slot as desktop buildLaunchArgCard: right after the launcher
        // visibility row and before process priority, with the same hint.
        val performanceMode = LauncherPrefs.settingBool("SystemPerformanceMode", false)
        TclCheckbox(performanceMode, "性能模式") {
            LauncherPrefs.setSetting("SystemPerformanceMode", it)
        }
        TclText(
            "勾上 启动游戏就自动退出 / 不勾 一直留着",
            11f, TclColors.TextTertiary, lineHeight = 16f
        )
        ChoiceSetting(
            "进程优先级",
            null,
            priorityItems,
            priority,
            showDialog = showDialog,
            width = 168.dp
        ) { i -> LauncherPrefs.setSetting("LaunchPriority", i) }
        TclCheckbox(windowType == 0 || windowType == 4, "以全屏模式启动游戏") {
            LauncherPrefs.setSetting("LaunchWindowType", if (it) 0 else 1)
        }
        TclText(
            "Android 游戏画面始终铺满屏幕；此开关控制 Minecraft 是否以全屏参数启动。",
            11.5f,
            TclColors.TextTertiary,
            lineHeight = 16f
        )
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "内存分配") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclRadio(ramType == 0, "自动配置") {
                LauncherPrefs.setSetting("LaunchRamType", 0)
                LauncherPrefs.setSetting("LaunchRamMax", autoMb)
                LauncherPrefs.setSetting("LaunchRamMin", 0)
            }
            Spacer(Modifier.width(22.dp))
            TclRadio(ramType == 1, "自定义") {
                LauncherPrefs.setSetting("LaunchRamType", 1)
            }
        }
        Spacer(Modifier.height(4.dp))
        SliderRow("最大内存", shownMax.toFloat(), AutoRam.MIN_MB.toFloat(), maxMemory.toFloat(), " MB", enabled = customRam) { raw ->
            val value = ((raw / 128f).roundToInt() * 128).coerceIn(AutoRam.MIN_MB, maxMemory)
            LauncherPrefs.setSetting("LaunchRamMax", value)
            if (ramMin > value) LauncherPrefs.setSetting("LaunchRamMin", value)
        }
        SliderRow("初始内存", shownMin.toFloat(), 0f, shownMax.toFloat(), " MB", enabled = customRam) { raw ->
            val value = ((raw / 128f).roundToInt() * 128).coerceIn(0, shownMax)
            LauncherPrefs.setSetting("LaunchRamMin", value)
        }
        TclText(
            "设备物理内存 ${physicalMb / 1024f} GB，可设置上限 ${maxMemory} MB（为系统预留内存）。自动配置按设备内存约 35% 与可用内存 45% 取较小值（当前 ${autoMb} MB）；自定义范围 ${AutoRam.MIN_MB}–${maxMemory} MB，初始内存可留为 0。",
            11.5f,
            TclColors.TextTertiary,
            lineHeight = 16f
        )
        if (ramOverrides > 0) {
            TclButton("清除实例内存覆盖", TclButtonType.Normal, Modifier.height(26.dp)) {
                showDialog(
                    TclDialog.Confirm(
                        "清除实例内存覆盖",
                        "将清除所有实例单独设置的最大/最小内存，之后一律使用这里的全局分配；其它实例设置不受影响。",
                        "清除",
                        true
                    ) {
                        val n = top.tcraft.launcher.InstanceConfig.clearRamOverrides()
                        ramOverrides = top.tcraft.launcher.InstanceConfig.ramOverrides()
                        onToast("已清除", "${n} 个实例改用全局内存设置")
                    }
                )
            }
        }
        TclCheckbox(optimizeRam, "启动游戏前进行内存优化") {
            LauncherPrefs.setSetting("LaunchOptimizeRam", it)
        }
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "高级选项") {
        SettingArea("Java 虚拟机参数", "留空使用默认值，可填写多行", jvmArgs) {
            LauncherPrefs.setSetting("LaunchJvmArgs", it)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton("还原为默认", TclButtonType.Normal, Modifier.height(26.dp)) {
                LauncherPrefs.setSetting("LaunchJvmArgs", "")
                onToast("已还原", "JVM 参数已恢复为空")
            }
        }
        Spacer(Modifier.height(4.dp))
        TextSetting("游戏参数", "留空使用默认值", gameArgs, 210.dp) {
            LauncherPrefs.setSetting("LaunchGameArgs", it)
        }
        TextSetting("启动前执行命令", "留空则不执行", preCommand, 210.dp) {
            LauncherPrefs.setSetting("LaunchPreCommand", it)
        }
        if (preCommand.isNotBlank()) {
            TclCheckbox(preWait, "等待命令执行完成后再继续启动") {
                LauncherPrefs.setSetting("LaunchPreCommandWait", it)
            }
        }
        SettingRow("Java 列表", "选择启动游戏使用的运行时") {
            val selectedIndex = if (selectedJava.isBlank()) 0 else (javaPaths.indexOf(selectedJava) + 1).coerceAtLeast(0)
            TclDropdown(
                listOf("自动选择") + javaPaths.map { File(it).name },
                selectedIndex,
                width = 180.dp
            ) { index ->
                LauncherPrefs.setSetting("LaunchJavaPath", if (index == 0) "" else javaPaths.getOrElse(index - 1) { "" })
            }
        }
        ChoiceSetting(
            "垃圾回收器",
            "Java 8 运行时一律跟随 JVM 默认回收器，避免强制 G1GC 在初始化阶段失败",
            gcItems,
            gc,
            showDialog = showDialog,
            width = 180.dp
        ) {
            LauncherPrefs.setSetting("LaunchAdvanceGC", it)
        }
        ChoiceSetting("IP 栈偏好", null, ipItems, ipStack, showDialog = showDialog, width = 130.dp) {
            LauncherPrefs.setSetting("LaunchIpStack", it)
        }
        TextSetting("类路径头部", "留空不添加", classpathHead, 190.dp) {
            LauncherPrefs.setSetting("LaunchAdvanceClasspathHead", it)
        }
        TclCheckbox(lockMemory, "锁定内存分配（-Xms = -Xmx）") {
            LauncherPrefs.setSetting("LaunchAdvanceLockMemory", it)
        }
        TclCheckbox(crashAnalysis, "游戏异常退出时自动分析崩溃原因") {
            LauncherPrefs.setSetting("LaunchCrashAnalysis", it)
        }
        val gamepadSensitivity = LauncherPrefs.settingInt("LaunchGamepadSensitivity", 100).coerceIn(25, 300)
        SliderRow("手柄灵敏度", gamepadSensitivity.toFloat(), 25f, 300f, "%") { value ->
            LauncherPrefs.setSetting("LaunchGamepadSensitivity", value.roundToInt().coerceIn(25, 300))
        }
        val lookSensitivity = LauncherPrefs.settingInt("LaunchLookSensitivity", 100).coerceIn(25, 300)
        SliderRow("视角灵敏度", lookSensitivity.toFloat(), 25f, 300f, "%") { value ->
            LauncherPrefs.setSetting("LaunchLookSensitivity", value.roundToInt().coerceIn(25, 300))
        }
        val touchOpacity = LauncherPrefs.settingInt("LaunchTouchOpacity", 100).coerceIn(30, 100)
        SliderRow("触控控件透明度", touchOpacity.toFloat(), 30f, 100f, "%") { value ->
            LauncherPrefs.setSetting("LaunchTouchOpacity", value.roundToInt().coerceIn(30, 100))
        }
        TclText("版本独立设置中还有更多高级选项可供调整。",
            11f,
            TclColors.TextTertiary,
            lineHeight = 16f
        )
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(
        title = "渲染器",
        leading = { TclIcon(TclIcons.gpu, 15.dp, TclColors.Accent) }
    ) {
        SettingRow("全局渲染器") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TclDropdown(rendererItems, renderer, width = 190.dp) { index ->
                    LauncherPrefs.setSetting(
                        "LaunchAdvanceRenderer",
                        RendererPolicy.GLOBAL_OPTIONS.getOrElse(index) { RendererPolicy.MOBILE_GLUES }
                    )
                    onToast("渲染器已设置", rendererItems.getOrElse(index) { "" })
                }
                TclButton("设置", TclButtonType.Normal, Modifier.height(30.dp)) {
                    showDialog(TclDialog.GlueSettings)
                }
            }
        }
        TclText(
            RendererPolicy.description(rendererValue),
            12f,
            TclColors.TextTertiary,
            lineHeight = 17f
        )
        TclText(
            RendererPolicy.componentStatus(context, rendererValue),
            12f,
            TclColors.TextTertiary,
            lineHeight = 17f
        )
        TclText("全局对所有实例生效，实例可单独覆盖。", 11f, TclColors.TextTertiary, lineHeight = 16f)
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "启动统计") {
        KVRow("累计启动", "${LauncherPrefs.launchCount} 次", 70.dp)
        KVRow("距离隐藏主题", "${LauncherPrefs.launchesToNextUnlock()} 次", 90.dp)
    }
    Spacer(Modifier.height(12.dp))
    TclButton("版本独立设置", TclButtonType.Normal, Modifier.height(32.dp)) {
        onOpenInstanceSettings()
    }
}

@Composable
private fun LinkSettings(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val peer = LauncherPrefs.settingInt("LinkPeer", 0).coerceIn(0, 4)
    val customPeer = LauncherPrefs.settingString("LinkCustomPeer")
    val peerItems = listOf(
        "自动选择",
        "etnode（公共节点）",
        "225284.xyz（上海）",
        "et1.fuis.top（武汉）",
        "自定义（见上方输入框）"
    )

    PageHeader("联机", "P2P 联机连接与节点选项。")
    GlassCard(title = "连接选项") {
        TextSetting(
            "自定义节点",
            "tcp://mc.yqst.top:11010,tcp://225284.xyz:11010",
            customPeer,
            220.dp,
            enabled = peer == 4
        ) { LauncherPrefs.setSetting("LinkCustomPeer", it) }
        ChoiceSetting("节点", null, peerItems, peer, showDialog = showDialog, width = 190.dp) {
            LauncherPrefs.setSetting("LinkPeer", it)
        }
        if (peer != 4) {
            TclText(
                "选择「自定义」后，上方输入框中的节点才会参与联机。",
                11.5f,
                TclColors.TextTertiary
            )
        } else {
            TclText(
                "多个节点用逗号、分号或空格分隔；房主与访客需使用相同的节点。",
                11.5f,
                TclColors.TextTertiary
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton("恢复默认", TclButtonType.Normal, Modifier.height(28.dp)) {
                LauncherPrefs.resetSection("link")
                onToast("已恢复默认", "联机设置")
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "说明") {
        TclText(
            "房间内只有 Minecraft 流量会被转发，不影响其他应用。房主需要在单人游戏中对局域网开放。房主与访客需使用相同的节点。",
            11.5f,
            TclColors.TextSecondary,
            lineHeight = 17f
        )
    }
}

@Composable
private fun SystemSettings(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val downloadSource = LauncherPrefs.settingInt("SystemDownloadSource", 2).coerceIn(0, 2)
    val versionSource = LauncherPrefs.settingInt("SystemVersionSource", 0).coerceIn(0, 2)
    val downloadMode = LauncherPrefs.settingInt("SystemDownloadMode", 0).coerceIn(0, 1)
    val communitySource = LauncherPrefs.pairedSettingInt("ToolDownloadMod", "SystemToolDownloadMod", 0).coerceIn(0, 2)
    val modNameStyle = LauncherPrefs.pairedSettingInt("ToolModLocalNameStyle", "SystemToolModLocalNameStyle", 0).coerceIn(0, 1)
    val fileNameStyle = LauncherPrefs.pairedSettingInt("ToolDownloadTranslateV2", "SystemToolDownloadTranslateV2", 0).coerceIn(0, 4)
    @Suppress("UNUSED_VARIABLE")
    val languageRevision = Lang.version
    val lowMemory = LauncherPrefs.settingString("SystemLowMemoryMode", "auto")
    val lowMemoryIndex = when (lowMemory) {
        "on" -> 1
        "off" -> 2
        else -> 0
    }

    PageHeader("系统", "下载源、社区资源、语言与启动器行为。")
    GlassCard(title = "下载") {
        ChoiceSetting(
            "文件下载源",
            "自动模式优先内置镜像，失败时回退官方源。",
            listOf("自动（镜像优先，失败回退）", "仅使用官方源", "镜像源优先"),
            downloadSource,
            showDialog = showDialog,
            width = 220.dp
        ) { i -> LauncherPrefs.setSetting("SystemDownloadSource", i) }
        ChoiceSetting(
            "版本列表源",
            "镜像源可能缺少刚更新的版本。",
            listOf("镜像优先，失败回退官方", "官方优先，失败回退镜像", "仅使用官方源"),
            versionSource,
            showDialog = showDialog,
            width = 220.dp
        ) { i -> LauncherPrefs.setSetting("SystemVersionSource", i) }
        TextSetting(
            "自定义镜像根",
            "留空使用内置源，例如 http://192.168.1.10:8080",
            LauncherPrefs.settingString("SystemBmclRoot"),
            210.dp
        ) { LauncherPrefs.setSetting("SystemBmclRoot", it.trim()) }
        ChoiceSetting(
            "下载方式",
            null,
            listOf("自动（并发下载）", "串行（稳定优先）"),
            downloadMode,
            showDialog = showDialog,
            width = 150.dp
        ) { i -> LauncherPrefs.setSetting("SystemDownloadMode", i) }
        TextSetting(
            "最大线程数",
            "1–64，默认 48",
            LauncherPrefs.settingString("SystemMaxThreads", "32"),
            80.dp
        ) { value -> LauncherPrefs.setSetting("SystemMaxThreads", value.filter { it.isDigit() }.take(2)) }
        TextSetting(
            "速度限制",
            "留空表示不限速",
            LauncherPrefs.settingString("SystemSpeedLimit"),
            120.dp
        ) { LauncherPrefs.setSetting("SystemSpeedLimit", it) }
        val taskNotification = LauncherPrefs.settingBool("SystemTaskNotification", true)
        SettingRow(
            "下载任务常驻通知",
            "有下载或安装任务时在通知栏保持一条通知，降低后台被系统回收的概率",
            onClick = {
                LauncherPrefs.setSetting("SystemTaskNotification", !taskNotification)
                if (taskNotification) top.tcraft.launcher.TaskNotification.stop(context)
                else top.tcraft.launcher.TaskNotification.start(context)
            }
        ) {
            TclSwitch(taskNotification) {
                LauncherPrefs.setSetting("SystemTaskNotification", it)
                if (it) top.tcraft.launcher.TaskNotification.start(context)
                else top.tcraft.launcher.TaskNotification.stop(context)
            }
        }
        StorageLocationRow(context, showDialog, onToast)
        KVRow("临时下载", context.cacheDir.absolutePath, 72.dp)
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "社区资源") {
        ChoiceSetting(
            "默认资源来源",
            null,
            listOf("全部来源", "优先 CurseForge", "优先 Modrinth"),
            communitySource,
            showDialog = showDialog,
            width = 150.dp
        ) { i -> LauncherPrefs.setPairedSettingInt("ToolDownloadMod", "SystemToolDownloadMod", i.coerceIn(0, 2)) }
        ChoiceSetting(
            "Mod 管理样式",
            null,
            listOf("显示文件名", "优先显示 Mod 自带名称"),
            modNameStyle,
            showDialog = showDialog,
            width = 170.dp
        ) { i -> LauncherPrefs.setPairedSettingInt("ToolModLocalNameStyle", "SystemToolModLocalNameStyle", i.coerceIn(0, 1)) }
        ChoiceSetting(
            "下载文件名格式",
            null,
            listOf("保留原始文件名", "标题-版本", "仅标题", "原文-版本", "标题-原文"),
            fileNameStyle,
            showDialog = showDialog,
            width = 150.dp
        ) { i -> LauncherPrefs.setPairedSettingInt("ToolDownloadTranslateV2", "SystemToolDownloadTranslateV2", i.coerceIn(0, 4)) }
        TextSetting(
            "CurseForge Key",
            "默认",
            LauncherPrefs.settingString("SystemCurseKey"),
            190.dp
        ) { LauncherPrefs.setSetting("SystemCurseKey", it.trim()) }
        Spacer(Modifier.height(4.dp))
        TclText("留空走公共镜像 / 填 Key 走官方～", 12f, TclColors.Gray3)
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "辅助功能") {
        val langOptions = top.tcraft.launcher.Lang.languageLabels()
        SettingRow(
            "界面语言",
            "切换后立即生效；默认跟随系统语言，也可手动锁定简体中文、繁體中文或 English"
        ) {
            TclDropdown(langOptions, top.tcraft.launcher.Lang.mode, width = 180.dp) { i ->
                top.tcraft.launcher.Lang.switchTo(i)
                onToast("界面语言已切换", langOptions.getOrElse(i) { "简体中文" })
            }
        }
        TclCheckbox(
            LauncherPrefs.settingBool("CheckUpdateOnStartup", true),
            "进入下载页时自动检查启动器更新"
        ) { LauncherPrefs.setSetting("CheckUpdateOnStartup", it) }
        TclCheckbox(
            LauncherPrefs.settingBool("ToolHelpChinese", true),
            "游戏语言自动设为中文（仅当游戏内为英文时）"
        ) { LauncherPrefs.setSetting("ToolHelpChinese", it) }
        TclCheckbox(
            LauncherPrefs.settingBool("DisableAutoGameOptions", false),
            "不自动切换游戏语言"
        ) { LauncherPrefs.setSetting("DisableAutoGameOptions", it) }
        ChoiceSetting(
            "低内存模式",
            "开启后减少背景模糊与并发下载线程，降低内存占用。",
            listOf("自动（8GB 及以下开启）", "开启", "关闭"),
            lowMemoryIndex,
            showDialog = showDialog,
            width = 180.dp
        ) { i -> LauncherPrefs.setSetting("SystemLowMemoryMode", listOf("auto", "on", "off")[i]) }
        TclCheckbox(
            LauncherPrefs.animSpeed > 0,
            "启用界面动画"
        ) { enabled ->
            LauncherPrefs.updateAnimSpeed(if (enabled) 100 else 0)
        }
    }
    Spacer(Modifier.height(12.dp))
    val updatePhase = UpdateCenter.phase
    val updateAvailable = updatePhase == UpdateCenter.Phase.READY || updatePhase == UpdateCenter.Phase.AVAILABLE
    val updateBusy = updatePhase == UpdateCenter.Phase.CHECKING || updatePhase == UpdateCenter.Phase.DOWNLOADING
    val updateButtonLabel = when {
        updatePhase == UpdateCenter.Phase.CHECKING -> Lang.translate("检查中…")
        updatePhase == UpdateCenter.Phase.DOWNLOADING ->
            Lang.translate("下载中") + " " + (UpdateCenter.progress * 100).toInt() + "%"
        updateAvailable -> Lang.translate("立即更新")
        else -> Lang.translate("检查更新")
    }

    GlassCard(title = "启动器") {
        SettingRow("当前版本", "Android ${Build.VERSION.RELEASE} · ${BuildConfig.VERSION_NAME}") {
            TclButton(
                updateButtonLabel,
                TclButtonType.Highlight,
                Modifier.height(28.dp),
                enabled = !updateBusy
            ) {
                if (updateAvailable) UpdateCenter.download()
                else UpdateCenter.check(context, manual = true)
            }
        }
        updateInfoLine()
        TclCheckbox(
            LauncherPrefs.settingBool("SystemDebugMode", false),
            "调试模式（写入详细运行日志）"
        ) { LauncherPrefs.setSetting("SystemDebugMode", it) }
    }
}

@Composable
private fun updateInfoLine() {
    val info = UpdateCenter.info ?: return
    if (!info.newer) return
    Spacer(Modifier.height(6.dp))
    TclText(
        Lang.translate("最新版本") + "：v" + info.versionName,
        13f,
        TclColors.Accent,
        FontWeight.SemiBold
    )
    if (info.notes.isNotBlank()) {
        Spacer(Modifier.height(3.dp))
        TclText(info.notes.trim(), 11.5f, TclColors.TextSecondary, lineHeight = 16f)
    }
    if (info.apkUrl == null) {
        Spacer(Modifier.height(3.dp))
        TclText("该版本未提供安装包，请前往 Releases 页面下载。",
            11f,
            TclColors.TextTertiary
        )
    }
}

@Composable
private fun RuntimeSettings(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fixing by remember { mutableStateOf(false) }
    var fixMessage by remember { mutableStateOf("") }
    val configuredRoot = LauncherPrefs.settingString("GameRoot")
    val root = remember(context, configuredRoot) { GamePaths.root(context) }
    val selected = InstanceStore.selected
    val requiredMajor = selected?.let { GameLauncher.requiredJavaMajor(context, it) } ?: 21
    val nativeReady = NativeGameLauncher.isSupported(context)
    val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
    val javaReady = JreManager.installed(context, requiredMajor)
    val javaTask = InstallManager.javaTask(requiredMajor)
    val jarPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                val target = java.io.File(context.cacheDir, "installer.jar")
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.copyTo(target.outputStream()) }
                    target
                }.getOrNull()
            }
            if (file == null) { onToast("读取失败", "无法打开所选文件"); return@launch }
            JarExecutor.run(context, file, requiredMajor) { ok, path ->
                onToast(if (ok) "安装器执行完成" else "安装器执行失败", path.substringAfterLast('/'))
            }
        }
    }
    PageHeader("运行环境", "只看三件事：Java、原生库、渲染库。") {
        TclButton("运行本地安装器", TclButtonType.Theme, Modifier.height(30.dp)) {
            jarPicker.launch(arrayOf("application/java-archive", "application/octet-stream"))
        }
    }

    GlassCard(title = "启动条件") {
        val cannotRun = !nativeReady
        val needJava = !javaReady && javaTask == null
        TclText(
            when {
                cannotRun -> "这台设备不能启动游戏"
                javaTask != null -> "正在下载 Java $requiredMajor"
                needJava -> "还差 Java $requiredMajor"
                else -> "可以启动游戏"
            },
            13.5f,
            if (cannotRun || needJava) TclColors.RedDark else TclColors.Green,
            FontWeight.SemiBold
        )
        RuntimeStatusRow(
            "Java $requiredMajor",
            when {
                javaTask != null -> {
                    val speed = DownloadMonitor.snapshot().speed
                    val rate = if (speed > 0L) " · ${DownloadMonitor.formatBytes(speed)}/s" else ""
                    "${(javaTask.progress * 100).toInt()}%$rate · ${javaTask.status}"
                }
                javaReady -> "已安装"
                else -> "未安装 · 约 ${JreManager.downloadMb(requiredMajor)} MB"
            },
            javaReady || javaTask != null,
            action = if (needJava && !cannotRun) {
                {
                    TclButton("下载", TclButtonType.Normal, Modifier.height(26.dp)) {
                        InstallManager.startJava(context, requiredMajor)
                    }
                }
            } else null
        )
        DividerLine()
        RuntimeStatusRow(
            "原生库",
            if (nativeReady) "$abi · 正常" else "$abi · 安装包不支持这台设备",
            nativeReady
        )
        DividerLine()
        RuntimeStatusRow(
            "渲染库",
            if (File(context.applicationInfo.nativeLibraryDir, "libmobileglues.so").isFile) "MobileGlues 已加载"
            else "GL4ES 基础渲染",
            true
        )
        if (selected == null) {
            Spacer(Modifier.height(5.dp))
            TclText("还没有实例，先去「下载」装一个版本。", 11f, TclColors.TextSecondary, lineHeight = 16f)
        }
    }
    Spacer(Modifier.height(10.dp))

    GlassCard(title = "游戏目录") {
        TclText(root.absolutePath, 11.5f, TclColors.TextSecondary, lineHeight = 16f)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TclButton("打开", TclButtonType.Normal, Modifier.height(28.dp)) {
                if (root.isDirectory) showDialog(TclDialog.FileBrowser("游戏目录", root.absolutePath))
                else showDialog(TclDialog.Info("游戏目录", root.absolutePath))
            }
            if (nativeReady && javaReady) {
                TclButton(
                    if (fixing) "修复中…" else "修复运行库",
                    TclButtonType.Normal,
                    Modifier.height(28.dp),
                    enabled = !fixing
                ) {
                    fixing = true
                    fixMessage = ""
                    scope.launch {
                        val problem = withContext(Dispatchers.IO) {
                            NativeGameLauncher.prepare(context, requiredMajor) { }
                        }
                        fixing = false
                        fixMessage = problem ?: "运行库已修复"
                        onToast(if (problem == null) "运行库已修复" else "修复失败", problem ?: "可以启动游戏了")
                    }
                }
            }
        }
        if (fixMessage.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            TclText(
                fixMessage,
                11f,
                if (fixMessage == "运行库已修复") TclColors.Green else TclColors.RedDark,
                lineHeight = 16f
            )
        }
    }
    Spacer(Modifier.height(10.dp))

    GlassCard(title = Lang.translate("MC 目录")) {
        val configDir = remember(context, configuredRoot) { TclMcDirs.config(context) }
        val appLabel = remember(context) {
            runCatching {
                context.applicationInfo.loadLabel(context.packageManager).toString()
            }.getOrDefault("TCraft")
        }
        TclText(root.absolutePath, 11.5f, TclColors.TextSecondary, lineHeight = 16f)
        Spacer(Modifier.height(4.dp))
        TclText(
            Lang.translate("配置文件") + "：" + configDir.absolutePath,
            10.5f, TclColors.TextTertiary, lineHeight = 15f
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TclButton(Lang.translate("系统文件管理"), TclButtonType.Normal, Modifier.height(28.dp)) {
                if (!TclMcDirs.openInFiles(context)) {
                    onToast(
                        Lang.translate("无法打开系统文件管理"),
                        Lang.translate("请在系统文件管理中查找")
                    )
                }
            }
            TclButton(Lang.translate("配置文件"), TclButtonType.Normal, Modifier.height(28.dp)) {
                TclMcDirs.ensure(context)
                showDialog(TclDialog.FileBrowser(Lang.translate("配置文件"), configDir.absolutePath))
            }
        }
        Spacer(Modifier.height(4.dp))
        TclText(
            Lang.translate("系统文件管理") + "「" + appLabel + "」· " +
                Lang.translate("MC 数据与配置文件都放在这里"),
            10.5f, TclColors.TextTertiary, lineHeight = 15f
        )
    }
    Spacer(Modifier.height(10.dp))

}

@Composable
private fun RuntimeStatusRow(
    title: String,
    value: String,
    ok: Boolean,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(3.5.dp))
                .background(if (ok) TclColors.Green else TclColors.RedDark)
        )
        Spacer(Modifier.width(8.dp))
        TclText(title, 12.5f, TclColors.Text, modifier = Modifier.width(96.dp), maxLines = 1)
        TclText(value, 11.5f, TclColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 2)
        action?.invoke()
    }
}

@Composable
private fun JavaSettings(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val custom = remember(tick) {
        val official = listOf(8, 17, 21, 25)
            .map { JreManager.javaPath(context, it).absolutePath }
            .toSet()
        javaRuntimePaths(context).filterNot { it in official }
    }

    PageHeader(Lang.translate("Java"), Lang.translate("用哪个下哪个，下过的不会再重复。"))

    GlassCard(title = Lang.translate("Java 版本")) {
        listOf(8, 17, 21, 25).forEachIndexed { index, major ->
            JavaVersionRow(major, showDialog) { tick++ }
            if (index != 3) DividerLine()
        }
    }
    Spacer(Modifier.height(10.dp))

    JavaNodeCard(tick, onToast) { tick++ }
    Spacer(Modifier.height(10.dp))

    GlassCard(title = Lang.translate("自己添加的 Java（#）").replace("#", custom.size.toString())) {
        TclText("只有当你在别处放了自己的 Java 时才需要。", 11f, TclColors.TextTertiary, lineHeight = 16f)
        if (custom.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            val defaultPath = LauncherPrefs.settingString("JavaDefaultPath")
            custom.forEachIndexed { index, path ->
                Row(
                    Modifier.fillMaxWidth().height(42.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TclIcon(TclIcons.coffee, 16.dp, TclColors.TextSecondary)
                    Spacer(Modifier.width(8.dp))
                    TclText(
                        path,
                        11.5f,
                        TclColors.Text,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (path == defaultPath) {
                        TclText("当前使用", 10.5f, TclColors.Green)
                    } else {
                        TclButton("设为默认", TclButtonType.Normal, Modifier.height(24.dp)) {
                            LauncherPrefs.setSetting("JavaDefaultPath", path)
                            LauncherPrefs.setSetting("LaunchJavaPath", path)
                            tick++
                            onToast("已切换", path)
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    TclIconButton(TclIcons.trash_2, 22.dp, 12.dp) {
                        saveJavaPaths(custom.filterNot { it == path })
                        if (defaultPath == path) {
                            LauncherPrefs.setSetting("JavaDefaultPath", "")
                            LauncherPrefs.setSetting("LaunchJavaPath", "")
                        }
                        tick++
                        onToast("已移除", path)
                    }
                }
                if (index != custom.lastIndex) DividerLine()
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton("添加", TclButtonType.Normal, Modifier.height(26.dp)) {
                showDialog(
                    TclDialog.Input("添加 Java", "填 java 可执行文件的完整路径", "") { input ->
                        val path = input.trim()
                        when {
                            path.isBlank() -> onToast("路径为空", "没有添加")
                            javaRuntimePaths(context).contains(path) -> onToast("已经有了", path)
                            else -> {
                                saveJavaPaths(custom + path)
                                if (LauncherPrefs.settingString("JavaDefaultPath").isBlank()) {
                                    LauncherPrefs.setSetting("JavaDefaultPath", path)
                                }
                                tick++
                                onToast("已添加", path)
                            }
                        }
                    }
                )
            }
            TclButton("自动检测", TclButtonType.Normal, Modifier.height(26.dp)) {
                val found = listOf(
                    File(context.filesDir, "runtime/bin/java"),
                    File("/system/bin/java"),
                    File("/system/xbin/java")
                ).filter { it.isFile }.map { it.absolutePath }
                if (found.isEmpty()) {
                    onToast("没有找到", "这台设备上没有额外的 Java")
                } else {
                    saveJavaPaths((custom + found).distinct())
                    tick++
                    onToast("找到 ${found.size} 个", "")
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))

    GlassCard(title = "默认 Java") {
        val defaultPath = LauncherPrefs.settingString("JavaDefaultPath")
        TclText(
            if (defaultPath.isBlank()) "没有单独指定，按版本需要自动选择。"
            else defaultPath,
            11.5f,
            TclColors.TextSecondary,
            lineHeight = 16f
        )
        if (defaultPath.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            TclButton("恢复自动选择", TclButtonType.Normal, Modifier.height(26.dp)) {
                LauncherPrefs.setSetting("JavaDefaultPath", "")
                LauncherPrefs.setSetting("LaunchJavaPath", "")
                tick++
                onToast("已恢复自动", "")
            }
        }
    }
}

@Composable
private fun JavaNodeCard(tick: Int, onToast: (String, String) -> Unit, onChanged: () -> Unit) {
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf(JreMirrors.lastResults) }
    var tested by remember { mutableIntStateOf(0) }
    var totalCount by remember { mutableIntStateOf(JreMirrors.nodeLabels().size) }
    var currentLabel by remember { mutableStateOf("") }
    val labels = JreMirrors.nodeLabels()
    val mode = remember(tick) { JreMirrors.mode() }
    val custom = remember(tick) { JreMirrors.customBase() }
    val selectedNode = if (mode.startsWith("node:")) mode.removePrefix("node:") else ""
    val best = JreMirrors.fastest(results)

    fun choose(mirror: String, label: String) {
        LauncherPrefs.setSetting("SystemJreMirror", mirror)
        JreMirrors.invalidate()
        onChanged()
        onToast(Lang.translate("已切换节点"), label)
    }

    GlassCard(title = Lang.translate("下载节点")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclText(
                Lang.translate("共 # 个节点").replace("#", labels.size.toString()),
                12f,
                TclColors.Text,
                FontWeight.Medium,
                maxLines = 1
            )
            Spacer(Modifier.weight(1f))
            TclText(
                when {
                    testing -> "${Lang.translate("已测")} $tested / $totalCount"
                    results.isEmpty() -> Lang.translate("尚未测速")
                    else -> Lang.translate("测速完成")
                },
                10.5f,
                if (testing) TclColors.Accent else TclColors.TextTertiary,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(3.dp))
        if (testing) {
            TclText(
                if (currentLabel.isBlank()) Lang.translate("测速中") else "${Lang.translate("测速中")} · $currentLabel",
                10.5f,
                TclColors.Accent,
                maxLines = 1
            )
            Spacer(Modifier.height(5.dp))
            TclProgress(
                if (totalCount > 0) tested.toFloat() / totalCount else 0f,
                Modifier.fillMaxWidth()
            )
        } else {
            TclText("点节点名即可切换，测速只发送一次轻量请求。",
                10.5f,
                TclColors.TextTertiary,
                lineHeight = 15f
            )
        }
        Spacer(Modifier.height(6.dp))
        DividerLine()
        NodeChoiceRow(
            label = Lang.translate("自动测速"),
            hint = Lang.translate("下载前按延迟自动排序"),
            selected = mode == JreMirrors.MODE_AUTO,
            fastest = false,
            status = null,
            enabled = !testing
        ) { choose(JreMirrors.MODE_AUTO, Lang.translate("自动测速")) }
        labels.forEach { label ->
            DividerLine()
            val result = results[label]
            val status = when {
                result == null -> if (testing) Lang.translate("排队中") else null
                result.reachable -> buildString {
                    append(result.latencyMs).append(" ms")
                    result.speedBps?.takeIf { it > 0L }?.let {
                        append(" · ").append(DownloadMonitor.formatBytes(it)).append("/s")
                    }
                }
                result.error == "timeout" -> Lang.translate("超时")
                else -> Lang.translate("不可用")
            }
            NodeChoiceRow(
                label = label,
                hint = null,
                selected = selectedNode == label,
                fastest = !testing && best == label,
                status = status,
                statusColor = when {
                    result?.reachable == true -> TclColors.TextSecondary
                    result != null -> TclColors.RedDark
                    else -> TclColors.TextFaint
                },
                enabled = !testing
            ) { choose("node:$label", label) }
        }
        DividerLine()
        NodeChoiceRow(
            label = Lang.translate("自定义"),
            hint = null,
            selected = mode == JreMirrors.MODE_CUSTOM,
            fastest = !testing && best == JreMirrors.LABEL_CUSTOM,
            status = if (custom.isBlank()) Lang.translate("未填写") else null,
            statusColor = TclColors.TextFaint,
            enabled = !testing
        ) { choose(JreMirrors.MODE_CUSTOM, Lang.translate("自定义")) }
        if (mode == JreMirrors.MODE_CUSTOM) {
            Spacer(Modifier.height(2.dp))
            TextSetting(
                Lang.translate("自定义节点地址"),
                Lang.translate("支持镜像前缀、{url} 模板或 jsDelivr 路径"),
                custom,
                240.dp
            ) {
                LauncherPrefs.setSetting("SystemJreMirrorUrl", it.trim())
                JreMirrors.invalidate()
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton(
                when {
                    testing -> Lang.translate("测速中…")
                    results.isEmpty() -> Lang.translate("开始测速")
                    else -> Lang.translate("重新测速")
                },
                TclButtonType.Highlight,
                Modifier.height(28.dp),
                enabled = !testing
            ) {
                testing = true
                tested = 0
                currentLabel = ""
                results = emptyMap()
                scope.launch {
                    try {
                        val measured = withContext(Dispatchers.IO) {
                            JreMirrors.speedTest("jre21", "universal.tar.xz", JreManager.abiTag()) { done, total, label, result ->
                                scope.launch(Dispatchers.Main) {
                                    tested = done
                                    totalCount = total
                                    currentLabel = label
                                    results = results + (label to result)
                                }
                            }
                        }
                        tested = measured.size
                        totalCount = measured.size
                        results = measured
                        val fastest = JreMirrors.fastest(measured)
                        onToast(
                            if (fastest == null) Lang.translate("测速失败") else Lang.translate("测速完成"),
                            if (fastest == null) Lang.translate("所有节点均不可用") else "$fastest · ${measured[fastest]?.latencyMs} ms"
                        )
                    } catch (e: Exception) {
                        onToast(Lang.translate("测速失败"), e.message ?: "网络异常")
                    } finally {
                        testing = false
                        onChanged()
                    }
                }
            }
            TclButton("使用最快节点",
                TclButtonType.Normal,
                Modifier.height(28.dp),
                enabled = !testing && best != null
            ) {
                val fastest = best
                when {
                    fastest == null -> onToast("尚未测速", "请先测速")
                    fastest == JreMirrors.LABEL_CUSTOM -> choose(JreMirrors.MODE_CUSTOM, JreMirrors.LABEL_CUSTOM)
                    else -> choose("node:$fastest", fastest)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        TclText("下载前会按测速结果排序，失败自动换下一个节点。",
            10.5f,
            TclColors.TextTertiary,
            lineHeight = 15f
        )
    }
}

@Composable
private fun NodeChoiceRow(
    label: String,
    hint: String?,
    selected: Boolean,
    fastest: Boolean,
    status: String?,
    statusColor: Color = TclColors.TextTertiary,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 34.dp)
            .then(if (enabled) Modifier.clickNoRipple(onClick) else Modifier)
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(
                    when {
                        selected -> TclColors.Accent
                        fastest -> TclColors.Green
                        else -> TclColors.TextFaint.copy(alpha = 0.35f)
                    }
                )
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            TclText(
                label,
                12f,
                if (selected) TclColors.Text else TclColors.TextSecondary,
                if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1
            )
            if (hint != null) {
                TclText(hint, 9.5f, TclColors.TextTertiary, maxLines = 1)
            }
        }
        if (fastest) {
            TclText("最快", 9.5f, TclColors.Green, FontWeight.Medium, maxLines = 1)
            Spacer(Modifier.width(6.dp))
        }
        if (selected) {
            TclText("使用中", 9.5f, TclColors.Accent, maxLines = 1)
            Spacer(Modifier.width(6.dp))
        }
        if (status != null) {
            TclText(status, 10.5f, statusColor, maxLines = 1)
        }
    }
}

@Composable
private fun JavaVersionRow(major: Int, showDialog: (TclDialog) -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val java = JreManager.javaPath(context, major)
    // bin/java alone means a half-extracted runtime.
    val installed = JreManager.isComplete(java)
    val broken = java.isFile && !installed
    val task = InstallManager.javaTask(major)
    val isDefault = installed && LauncherPrefs.settingString("JavaDefaultPath") == java.absolutePath
    val installedSize by produceState(0L, installed) {
        value = if (installed) withContext(Dispatchers.IO) { JreManager.installedBytes(context, major) } else 0L
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(3.5.dp))
                .background(if (installed) TclColors.Green else TclColors.TextTertiary.copy(alpha = 0.45f))
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            TclText("Java $major", 12.5f, TclColors.Text, FontWeight.SemiBold, maxLines = 1)
            TclText(
                when {
                    task != null -> Lang.translate(task.status)
                    broken -> Lang.translate("安装不完整 · 可重新下载")
                    installed && isDefault -> Lang.translate("已安装 · 在用")
                    installed -> "${Lang.translate("已安装")} · ${DownloadMonitor.formatBytes(installedSize)}"
                    !JreManager.archSupported(major) -> Lang.translate("这台设备没有对应文件")
                    else -> Lang.translate("未安装 · 约 # MB").replace("#", JreManager.downloadMb(major).toString())
                },
                10.5f,
                when {
                    task != null -> TclColors.Accent
                    broken -> TclColors.RedDark
                    installed -> TclColors.Green
                    else -> TclColors.TextSecondary
                },
                maxLines = 1,
                lineHeight = 14f
            )
        }
        when {
            task != null -> TclText("${(task.progress * 100).toInt()}%", 11.5f, TclColors.Accent, FontWeight.SemiBold)
            installed -> {
                if (!isDefault) {
                    TclButton("设为默认", TclButtonType.Normal, Modifier.height(24.dp)) {
                        LauncherPrefs.setSetting("JavaDefaultPath", java.absolutePath)
                        LauncherPrefs.setSetting("LaunchJavaPath", "")
                        onChanged()
                    }
                }
                Spacer(Modifier.width(4.dp))
                TclIconButton(TclIcons.trash_2, 22.dp, 12.dp) {
                    val dir = java.parentFile?.parentFile
                    showDialog(
                        TclDialog.Confirm(
                            Lang.translate("删除 Java"),
                            Lang.translate("将删除 #，不可恢复。").replace("#", dir?.name ?: "该运行时目录"),
                            Lang.translate("删除"),
                            true
                        ) {
                            // A runtime is hundreds of MB / thousands of files;
                            // never walk it on the main thread.
                            scope.launch {
                                withContext(Dispatchers.IO) { runCatching { dir?.deleteRecursively() } }
                                if (LauncherPrefs.settingString("JavaDefaultPath") == java.absolutePath) {
                                    LauncherPrefs.setSetting("JavaDefaultPath", "")
                                }
                                onChanged()
                            }
                        }
                    )
                }
            }
            JreManager.archSupported(major) -> TclButton("下载", TclButtonType.Normal, Modifier.height(26.dp)) {
                InstallManager.startJava(context, major)
            }
        }
    }
}

@Composable
private fun LogSettings(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var raw by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var autoScroll by remember { mutableStateOf(true) }
    var rawSizeLabel by remember { mutableStateOf("") }
    var filteredText by remember { mutableStateOf("") }
    var lineCount by remember { mutableIntStateOf(0) }
    var visibleLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var level by remember { mutableIntStateOf(LauncherPrefs.settingInt("UiLogLevel", 0).coerceIn(0, 2)) }
    val wrap = LauncherPrefs.settingBool("UiLogWrap", true)
    val levelNames = listOf("全部级别", "警告及错误", "仅错误")
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var visible by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            visible = event == androidx.lifecycle.Lifecycle.Event.ON_START
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val listState = rememberLazyListState()
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = filteredText
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(text.toByteArray(Charsets.UTF_8))
                    }
                }
            }
            result.onSuccess {
                onToast("导出完成", "launcher-current.log")
            }.onFailure {
                onToast("导出失败", it.message ?: "无法写入文件")
            }
        }
    }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        while (isActive) {
            val snapshot = withContext(Dispatchers.IO) {
                AppLog.readTail() to DownloadMonitor.formatBytes(AppLog.sizeBytes())
            }
            if (snapshot.first != raw) raw = snapshot.first
            if (snapshot.second != rawSizeLabel) rawSizeLabel = snapshot.second
            delay(1000)
        }
    }

    LaunchedEffect(raw, level, query) {
        val result = withContext(Dispatchers.IO) {
            val text = AppLog.filter(raw, level, query)
            val lines = text.lineSequence().toList()
            Triple(text, lines.size, lines.takeLast(600))
        }
        if (result.first != filteredText) filteredText = result.first
        if (result.second != lineCount) lineCount = result.second
        if (result.third != visibleLines) visibleLines = result.third
    }

    LaunchedEffect(visibleLines, autoScroll) {
        if (autoScroll && visibleLines.isNotEmpty()) {
            listState.animateScrollToItem(visibleLines.lastIndex)
        }
    }

    PageHeader("日志", "查看、导出与清理启动器运行日志。")
    Row(verticalAlignment = Alignment.CenterVertically) {
        TclDropdown(levelNames, level, width = 106.dp) { i ->
            LauncherPrefs.setSetting("UiLogLevel", i)
            level = i
        }
        Spacer(Modifier.width(7.dp))
        SearchField(query, "搜索日志内容", Modifier.weight(1f)) { query = it }
    }
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        TclButton("导出当前日志", TclButtonType.Highlight, Modifier.height(27.dp)) {
            exportLauncher.launch("launcher-current.log")
        }
        TclButton("清理日志", TclButtonType.Red, Modifier.height(27.dp)) {
            showDialog(
                TclDialog.Confirm(
                    "清理日志",
                    "将清空当前日志文件，此操作不可恢复。",
                    "清理",
                    true
                ) {
                    scope.launch {
                        withContext(Dispatchers.IO) { AppLog.clear() }
                        raw = withContext(Dispatchers.IO) { AppLog.readTail() }
                        onToast("日志已清理", "")
                    }
                }
            )
        }
        TclCheckbox(wrap, "自动换行") {
            LauncherPrefs.setSetting("UiLogWrap", it)
        }
    }
    Spacer(Modifier.height(6.dp))
    GlassCard {
        TclCheckbox(autoScroll, "自动滚动到最新日志") { autoScroll = it }
        if (filteredText.isEmpty()) {
            Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                TclText("暂无匹配的日志", 12f, TclColors.TextTertiary)
            }
        } else {
            SelectionContainer {
                val logNormal = remember(TclColors.TextSecondary) {
                    TextStyle(fontSize = 8.5.sp, color = TclColors.TextSecondary, fontFamily = FontFamily.Monospace)
                }
                val logError = remember(TclColors.Red) {
                    TextStyle(fontSize = 8.5.sp, color = TclColors.Red, fontFamily = FontFamily.Monospace)
                }
                val logWarn = remember(TclColors.Orange) {
                    TextStyle(fontSize = 8.5.sp, color = TclColors.Orange, fontFamily = FontFamily.Monospace)
                }
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 360.dp),
                    state = listState
                ) {
                    items(visibleLines) { line ->
                        Text(
                            text = Lang.translate(line),
                            style = when {
                                line.contains("ERROR", true) || line.contains("失败") -> logError
                                line.contains("WARN", true) -> logWarn
                                else -> logNormal
                            },
                            softWrap = wrap,
                            maxLines = if (wrap) Int.MAX_VALUE else 1,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.padding(vertical = 0.5.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        TclText(
            "实时监听 ${AppLog.file().name} · ${lineCount} 行 · $rawSizeLabel",
            11f,
            TclColors.TextTertiary
        )
        TclCheckbox(
            LauncherPrefs.settingBool("SystemDebugMode", false),
            "调试模式（重启后写入更详细的运行日志）"
        ) { LauncherPrefs.setSetting("SystemDebugMode", it) }
    }
}

@Composable
private fun CacheSettings(onToast: (String, String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var cacheSize by remember(refresh) { mutableStateOf<Long?>(null) }
    var codeSize by remember(refresh) { mutableStateOf<Long?>(null) }
    var logSize by remember(refresh) { mutableStateOf<Long?>(null) }

    LaunchedEffect(refresh) {
        val stats = withContext(Dispatchers.IO) {
            Triple(MiscService.cacheSize(context), MiscService.codeCacheSize(context), AppLog.sizeBytes())
        }
        cacheSize = stats.first
        codeSize = stats.second
        logSize = stats.third
    }

    val cache = cacheSize ?: 0L
    val code = codeSize ?: 0L
    val log = logSize ?: 0L
    val total = cache + code + log
    val maxSize = maxOf(cache, code, log, 1L)
    val computing = cacheSize == null || codeSize == null || logSize == null

    fun sizeLabel(value: Long?): String =
        if (value == null) "计算中" else DownloadMonitor.formatBytes(value)

    PageHeader("存储与清理", "查看实际缓存占用，清理不会删除账户、实例与存档。")
    GlassCard(title = "存储总览") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclText(
                if (computing) "计算中" else DownloadMonitor.formatBytes(total),
                21f,
                TclColors.Accent,
                FontWeight.Bold
            )
            Spacer(Modifier.width(8.dp))
            TclText("可清理缓存", 11.5f, TclColors.TextSecondary)
            Spacer(Modifier.weight(1f))
            TclButton("刷新", TclButtonType.Normal, Modifier.height(26.dp)) { refresh += 1 }
        }
        Spacer(Modifier.height(4.dp))
        SizeBar("应用缓存", sizeLabel(cacheSize), cache.toFloat() / maxSize)
        SizeBar("代码缓存", sizeLabel(codeSize), code.toFloat() / maxSize)
        SizeBar("日志文件", sizeLabel(logSize), log.toFloat() / maxSize)
        Spacer(Modifier.height(4.dp))
        TclText(
            "应用缓存包含远程图标、版本清单、下载的临时文件与安装器；不会删除账户、皮肤、背景与游戏数据。",
            11f,
            TclColors.TextTertiary,
            lineHeight = 15f
        )
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "清理") {
        val ui = LocalUi.current
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TclButton("检查无用文件", TclButtonType.Normal, Modifier.height(27.dp)) {
                scope.launch {
                    val (count, bytes) = withContext(Dispatchers.IO) { MiscService.scanJunk(context) }
                    val detail = if (count == 0L) {
                        Lang.translate("没有发现无用文件")
                    } else {
                        String.format(
                            Lang.translate("发现 %d 个无用文件，共 %s"),
                            count,
                            DownloadMonitor.formatBytes(bytes)
                        )
                    }
                    onToast("检查完成", detail)
                }
            }
            TclButton("打开缓存目录", TclButtonType.Normal, Modifier.height(27.dp)) {
                ui.show(TclDialog.FileBrowser("应用缓存", context.cacheDir.absolutePath))
            }
        }
        Spacer(Modifier.height(8.dp))
        SettingRow("应用缓存", "远程图标、版本清单、临时文件与已下载安装器") {
            TclButton("清理", TclButtonType.Normal, Modifier.height(25.dp)) {
                scope.launch {
                    val freed = withContext(Dispatchers.IO) { MiscService.clearCache(context) }
                    refresh += 1
                    onToast("已清理应用缓存", DownloadMonitor.formatBytes(freed))
                }
            }
        }
        SettingRow("代码缓存", "系统生成的编译缓存，会自动恢复") {
            TclButton("清理", TclButtonType.Normal, Modifier.height(25.dp)) {
                scope.launch {
                    val freed = withContext(Dispatchers.IO) { MiscService.clearCodeCache(context) }
                    refresh += 1
                    onToast("已清理代码缓存", DownloadMonitor.formatBytes(freed))
                }
            }
        }
        SettingRow("日志文件", "清空当前启动器日志") {
            TclButton("清理", TclButtonType.Normal, Modifier.height(25.dp)) {
                scope.launch {
                    val freed = withContext(Dispatchers.IO) {
                        AppLog.sizeBytes().also { AppLog.clear() }
                    }
                    refresh += 1
                    onToast("已清理日志", DownloadMonitor.formatBytes(freed))
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        TclButton("清理全部缓存", TclButtonType.Red) {
            scope.launch {
                val freed = withContext(Dispatchers.IO) {
                    MiscService.clearCache(context) + MiscService.clearCodeCache(context) +
                        AppLog.sizeBytes().also { AppLog.clear() }
                }
                refresh += 1
                onToast("已清理全部缓存", DownloadMonitor.formatBytes(freed))
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "缓存路径") {
        KVRow("应用缓存", context.cacheDir.absolutePath, 72.dp)
        KVRow("外部缓存", context.externalCacheDir?.absolutePath ?: "未挂载", 72.dp)
        KVRow("下载缓存", context.getExternalFilesDir("Download")?.absolutePath
            ?: File(context.filesDir, "downloadCache").absolutePath, 72.dp)
        TclText("账户、偏好与实例数据不在清理范围内。", 11.5f, TclColors.TextTertiary)
    }
}

@Composable
private fun NetworkSettings(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenEngine: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var testingProxy by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<Map<String, Long?>>(emptyMap()) }
    val downloadSource = LauncherPrefs.settingInt("SystemDownloadSource", 2).coerceIn(0, 2)
    val proxyType = LauncherPrefs.settingInt("SystemHttpProxyType", 1).coerceIn(0, 3)
    val timeout = LauncherPrefs.settingString("SystemNetworkTimeout", "15")
    val proxyLabels = listOf("不使用代理", "跟随系统", "HTTP 代理", "SOCKS 代理")

    PageHeader("网络", "下载源、代理、超时与真实连通性测速。")
    GlassCard(title = "代理") {
        ChoiceSetting(
            "代理模式",
            null,
            proxyLabels,
            proxyType,
            showDialog = showDialog,
            width = 130.dp
        ) { i -> LauncherPrefs.setSetting("SystemHttpProxyType", i) }
        if (proxyType >= 2) {
            TextSetting("代理地址", null, LauncherPrefs.settingString("SystemHttpProxyHost"), 190.dp) {
                LauncherPrefs.setSetting("SystemHttpProxyHost", it.trim())
            }
            TextSetting("代理端口", null, LauncherPrefs.settingString("SystemHttpProxyPort", "7890"), 80.dp) {
                value -> LauncherPrefs.setSetting("SystemHttpProxyPort", value.filter { it.isDigit() }.take(5))
            }
            TextSetting("代理用户名", "可留空", LauncherPrefs.settingString("SystemHttpProxyUser"), 150.dp) {
                LauncherPrefs.setSetting("SystemHttpProxyUser", it.trim())
            }
            TextSetting("代理密码", "仅保存在本机", LauncherPrefs.settingString("SystemHttpProxyPass"), 150.dp) {
                LauncherPrefs.setSetting("SystemHttpProxyPass", it)
            }
        }
        TextSetting("超时时间（秒）", null, timeout, 70.dp) { value ->
            LauncherPrefs.setSetting("SystemNetworkTimeout", value.filter { it.isDigit() }.take(3))
        }
        TclCheckbox(
            LauncherPrefs.settingBool("SystemHttpProxyForGame", false),
            "游戏进程也使用代理"
        ) { LauncherPrefs.setSetting("SystemHttpProxyForGame", it) }
        Spacer(Modifier.height(6.dp))
        TclButton(
            if (testingProxy) "正在测试代理…" else "测试当前代理",
            TclButtonType.Normal,
            Modifier.height(28.dp)
        ) {
            if (testingProxy) return@TclButton
            testingProxy = true
            scope.launch {
                try {
                    val ms = top.tcraft.launcher.NetworkSettings.testProxy()
                    onToast("代理可用", "往返 ${ms} ms")
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    onToast("代理不可用", e.message ?: "连接失败")
                } finally {
                    testingProxy = false
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "TCL 检查更新") {
        TclCheckbox(
            LauncherPrefs.settingBool("CheckUpdateOnStartup", true),
            "进入下载页时自动检查启动器更新"
        ) { LauncherPrefs.setSetting("CheckUpdateOnStartup", it) }
        Spacer(Modifier.height(5.dp))
        TclCheckbox(
            LauncherPrefs.settingBool("AutoCheckZhEngine", LauncherPrefs.settingBool("ChineseEngineAutoCheck", true)),
            "进入下载页时静默检查中文引擎更新"
        ) {
            LauncherPrefs.setSetting("AutoCheckZhEngine", it)
            LauncherPrefs.setSetting("ChineseEngineAutoCheck", it)
        }
        Spacer(Modifier.height(6.dp))
        top.tcraft.launcher.ui.components.TclHint(text = "中文引擎后台检查，发现新版本才弹窗。", type = 0)
        Spacer(Modifier.height(6.dp))
        TclCheckbox(
            !EngineManager.promptDismissed(),
            "进入下载页时提示下载中文引擎"
        ) { enabled ->
            LauncherPrefs.setSetting("ZhEnginePromptDismissed", !enabled)
            if (enabled) EngineManager.resetPrompt()
        }
        Spacer(Modifier.height(5.dp))
        TclText(
            "点击「以后再说」后不再提示；可随时重新开启，或到「更多 → 中文引擎」手动下载。",
            11.5f,
            TclColors.Gray3,
            lineHeight = 16f
        )
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "中文引擎") {
        val engineVersion = remember { EngineManager.installedVersion(context) }
        KVRow("状态", if (engineVersion > 0) "已安装 · v$engineVersion" else "未安装", 72.dp)
        ChoiceSetting(
            "下载源",
            null,
            engineSourceLabels,
            engineSourceKeys.indexOf(LauncherPrefs.settingString("SystemEngineSource", "auto")).coerceAtLeast(0),
            showDialog,
            width = 170.dp
        ) { index -> LauncherPrefs.setSetting("SystemEngineSource", engineSourceKeys[index]) }
        Spacer(Modifier.height(4.dp))
        TclText(
            "自动测速会并发检查全部引擎源，选响应最快的下载；也可以指定单一源，指定源失败时请切换其他源。",
            12f,
            TclColors.Gray3,
            lineHeight = 17f
        )
        Spacer(Modifier.height(10.dp))
        TclButton("管理中文引擎", TclButtonType.Highlight, Modifier.height(28.dp)) {
            onOpenEngine()
        }
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = Lang.translate("前置检测")) {
        TclCheckbox(
            LauncherPrefs.settingBool("AutoResolveModDependencies", true),
            Lang.translate("自动检查前置")
        ) {
            LauncherPrefs.setSetting("AutoResolveModDependencies", it)
        }
        Spacer(Modifier.height(6.dp))
        TclText("装得多就关掉，省得卡～", 12f, TclColors.Gray3, lineHeight = 17f)
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "下载源") {
        ChoiceSetting(
            "版本与资源",
            "自动模式会在下载前选择更快的源。",
            listOf("自动选择", "仅使用官方源", "镜像源优先"),
            downloadSource,
            showDialog = showDialog,
            width = 130.dp
        ) { i -> LauncherPrefs.setSetting("SystemDownloadSource", i) }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton(
                if (testing) "正在测速…" else "开始测速",
                TclButtonType.Highlight,
                Modifier.height(28.dp)
            ) {
                if (testing) return@TclButton
                testing = true
                scope.launch {
                    try {
                        results = pingAll(networkTargets)
                        val best = results.entries.filter { it.value != null }.minByOrNull { it.value ?: Long.MAX_VALUE }
                        onToast(
                            if (best == null) "测速失败" else "测速完成",
                            if (best == null) "所有目标均不可达" else "${best.key} · ${best.value} ms"
                        )
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } finally {
                        testing = false
                    }
                }
            }
            TclButton("应用最快源", TclButtonType.Normal, Modifier.height(28.dp)) {
                val best = results.entries.filter { it.value != null }.minByOrNull { it.value ?: Long.MAX_VALUE }
                if (best == null) {
                    onToast("尚未测速", "请先开始测速")
                } else {
                    val source = when (best.key) {
                        "Mojang 官方源" -> 1
                        "BMCLAPI 镜像", "GitHub 加速" -> 2
                        else -> 0
                    }
                    LauncherPrefs.setSetting("SystemDownloadSource", source)
                    onToast("下载源已更新", best.key)
                }
            }
            TclButton("恢复默认", TclButtonType.Normal, Modifier.height(28.dp)) {
                LauncherPrefs.resetSection("network")
                onToast("已恢复默认", "网络设置")
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "连通性") {
        if (results.isEmpty()) {
            TclText("尚未测速。测速会向目标发送一次轻量请求并记录往返耗时。", 12f, TclColors.TextSecondary)
        } else {
            results.forEach { (name, latency) ->
                KVRow(name, if (latency == null) "不可用" else "$latency ms", 110.dp)
            }
        }
        Spacer(Modifier.height(5.dp))
        TclText(
            "代理与超时设置已保存；下载器执行网络请求时会使用这些配置。",
            11.5f,
            TclColors.Gray3
        )
    }
}

private val engineSourceKeys = listOf("auto", "cdn", "raw", "ghfast", "ghproxy")
private val engineSourceLabels = listOf("自动（最快）", "jsDelivr CDN", "GitHub Raw", "ghfast.top", "gh-proxy.com")

@Composable
private fun MoreSettings(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    activity: Activity?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { top.tcraft.launcher.DataBackup.export(context, uri) } }
            result.onSuccess {
                onToast("整机备份已导出", "${it.files} 个文件 · ${DownloadMonitor.formatBytes(it.bytes)}")
            }.onFailure { onToast("备份失败", it.message ?: "无法写入文件") }
        }
    }
    val backupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        showDialog(
            TclDialog.Confirm(
                "导入整机备份",
                "会用备份中的设置、实例配置、控制布局、皮肤、背景、字体与音乐覆盖当前数据。游戏文件、Java 与存档不在备份内，导入完成后启动器会自动重启。",
                "导入并重启",
                true
            ) {
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching { top.tcraft.launcher.DataBackup.import(context, uri) }
                    }
                    result.onSuccess {
                        onToast("备份已导入", "正在重启启动器")
                        top.tcraft.launcher.DataBackup.restart(context)
                    }.onFailure { onToast("导入失败", it.message ?: "请选择 TCL 备份 zip") }
                }
            }
        )
    }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = JSONObject()
                    val sensitive = setOf("SystemHttpProxyPass", "SystemCurseKey")
                    LauncherPrefs.snapshot().forEach { (key, value) ->
                        if (key !in sensitive && (value is String || value is Int || value is Boolean)) {
                            json.put(key, value)
                        }
                    }
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        output.write(json.toString(2).toByteArray(Charsets.UTF_8))
                    }
                }
            }
            result.onSuccess {
                onToast("配置已导出", "tcraft-config.json")
            }.onFailure {
                onToast("导出失败", it.message ?: "无法写入文件")
            }
        }
    }

    PageHeader("更多", "版本信息、配置导出与维护操作。")
    GlassCard(title = "启动器") {
        KVRow("版本", "v${BuildConfig.VERSION_NAME}", 72.dp)
        KVRow("构建类型", BuildConfig.BUILD_TYPE, 72.dp)
        KVRow("Android", "${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）", 72.dp)
        KVRow("数据目录", context.filesDir.absolutePath, 72.dp)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton("复制数据目录", TclButtonType.Normal, Modifier.height(28.dp)) {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("TCraft 数据目录", context.filesDir.absolutePath))
                onToast("已复制数据目录", context.filesDir.absolutePath)
            }
            TclButton("导出配置", TclButtonType.Normal, Modifier.height(28.dp)) {
                exportLauncher.launch("tcraft-config.json")
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "整机备份") {
        TclText(
            "导出一个 zip，包含启动器设置、实例配置、控制布局、皮肤、背景、字体与音乐；不包含游戏文件、Java 运行时和存档。换机或重装前建议备份。",
            11.5f,
            TclColors.TextSecondary,
            lineHeight = 16f
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton("导出备份", TclButtonType.Theme, Modifier.height(28.dp)) {
                backupExportLauncher.launch("TCraft-Launcher-Backup.zip")
            }
            TclButton("导入备份", TclButtonType.Normal, Modifier.height(28.dp)) {
                backupImportLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "链接") {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TclButton("打开 GitHub 仓库", TclButtonType.Normal, Modifier.height(28.dp)) {
                openUrl(context, "https://github.com/Damianjiang/TCraft-Launcher", onToast)
            }
            TclButton("加入 QQ 群", TclButtonType.Normal, Modifier.height(28.dp)) {
                openUrl(context, "https://qm.qq.com/q/UONlv4VgwE", onToast)
            }
        }
        TclText(
            "导出配置不包含代理密码、CurseForge Key 与账户令牌。",
            11.5f,
            TclColors.TextTertiary
        )
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "重置") {
        TclText(
            "恢复所有设置为默认值，不会删除账户、实例与存档。界面缩放也会恢复为 100%。",
            11.5f,
            TclColors.TextSecondary
        )
        Spacer(Modifier.height(5.dp))
        TclButton("恢复默认设置", TclButtonType.Red) {
            showDialog(
                TclDialog.Confirm(
                    "恢复默认设置",
                    "将恢复外观、手机、启动、联机、系统、Java、日志与网络设置为默认值。账号、实例与存档不会删除。",
                    "恢复默认",
                    true
                ) {
                    LauncherPrefs.resetAllSettings()
                    activity?.let { top.tcraft.launcher.WindowMode.apply(it) }
                    onToast("已恢复默认设置", "所有设置已重置")
                }
            )
        }
    }
}

@Composable

fun HiddenFeatureCard(showDialog: (TclDialog) -> Unit, onToast: (String, String) -> Unit) {
    val pageDefs = listOf(
        "启动页" to "UiHiddenLaunch",
        "实例页" to "UiHiddenInstance",
        "下载页" to "UiHiddenDownload",
        "联机页" to "UiHiddenLink",
        "更多页" to "UiHiddenOther"
    )
    val functionDefs = listOf(
        "版本选择" to "UiHiddenFunctionSelect",
        "Mod 更新" to "UiHiddenFunctionModUpdate",
        "版本修改" to "UiHiddenFunctionInstanceModify",
        "设置入口" to "UiHiddenPageSetup"
    )
    val setupDefs = listOf(
        "启动" to "UiHiddenSetupLaunch",
        "联机" to "UiHiddenSetupLink",
        "个性化" to "UiHiddenSetupUi",
        "系统" to "UiHiddenSetupSystem"
    )

    fun togglePage(label: String, key: String, willHide: Boolean) {
        // At least one main tab must stay reachable.
        if (willHide) {
            val visible = pageDefs.count { def ->
                val hiddenNow = def.second == key && willHide ||
                    def.second != key && top.tcraft.launcher.LauncherPrefs.settingBool(def.second, false)
                !hiddenNow
            }
            if (visible == 0) {
                onToast("至少保留一个页面", "不能隐藏全部导航页")
                return
            }
        }
        top.tcraft.launcher.LauncherPrefs.setSetting(key, willHide)
        onToast("已更新", "「$label」${if (willHide) "已隐藏" else "已显示"}")
    }

    fun toggleSetup(label: String, key: String, willHide: Boolean) {
        if (willHide) {
            val visible = setupDefs.count { def ->
                val hiddenNow = def.second == key && willHide ||
                    def.second != key && top.tcraft.launcher.LauncherPrefs.settingBool(def.second, false)
                !hiddenNow
            }
            if (visible == 0) {
                onToast("至少保留一个设置分类", "不能隐藏全部设置分类")
                return
            }
        }
        top.tcraft.launcher.LauncherPrefs.setSetting(key, willHide)
        onToast("已更新", "「$label」${if (willHide) "已隐藏" else "已显示"}")
    }

    TclText("隐藏后对应入口不再显示；至少保留一个页面与一个设置分类。", 11.5f, TclColors.TextTertiary, lineHeight = 16f)
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            TclText("页面", 12f, TclColors.TextSecondary, FontWeight.SemiBold)
            pageDefs.forEach { (label, key) ->
                TclCheckbox(top.tcraft.launcher.LauncherPrefs.settingBool(key, false), label) {
                    togglePage(label, key, it)
                }
            }
        }
        Column(Modifier.weight(1f)) {
            TclText("设置分类", 12f, TclColors.TextSecondary, FontWeight.SemiBold)
            setupDefs.forEach { (label, key) ->
                TclCheckbox(top.tcraft.launcher.LauncherPrefs.settingBool(key, false), "设置-$label") {
                    toggleSetup(label, key, it)
                }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            TclText("功能", 12f, TclColors.TextSecondary, FontWeight.SemiBold)
            functionDefs.forEach { (label, key) ->
                TclCheckbox(top.tcraft.launcher.LauncherPrefs.settingBool(key, false), label) {
                    top.tcraft.launcher.LauncherPrefs.setSetting(key, it)
                    onToast("已更新", "「$label」${if (it) "已隐藏" else "已显示"}")
                }
            }
        }
    }
}

@Composable
private fun ChoiceSetting(
    title: String,
    description: String?,
    options: List<String>,
    selected: Int,
    showDialog: (TclDialog) -> Unit,
    width: Dp = 150.dp,
    onPick: (Int) -> Unit
) {
    val safe = selected.coerceIn(0, options.lastIndex.coerceAtLeast(0))
    SettingRow(title, description) {
        TclDropdown(options, safe, width = width, onSelect = onPick)
    }
}

@Composable
private fun TextSetting(
    title: String,
    description: String?,
    value: String,
    width: Dp,
    enabled: Boolean = true,
    onChange: (String) -> Unit
) {
    SettingRow(title, description) {
        PlainField(value, Modifier.width(width), enabled, onChange)
    }
}

@Composable
private fun SettingArea(
    title: String,
    description: String?,
    value: String,
    onChange: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        TclText(title, 12.5f, TclColors.Text)
        if (description != null) {
            TclText(description, 11.5f, TclColors.TextTertiary, lineHeight = 15f)
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(76.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(TclColors.fieldBg)
                .border(1.dp, TclColors.AccentPale, RoundedCornerShape(3.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                textStyle = TextStyle(fontSize = 11.5.sp, color = TclColors.Text, lineHeight = 16.sp),
                cursorBrush = SolidColor(TclColors.Accent),
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun PlainField(
    value: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onChange: (String) -> Unit = {}
) {
    var text by remember(value) { mutableStateOf(value) }
    Box(
        modifier
            .height(30.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(TclColors.fieldBg)
            .border(1.dp, TclColors.AccentPale, RoundedCornerShape(3.dp))
            .padding(horizontal = 8.dp)
            .alpha(if (enabled) 1f else 0.45f),
        contentAlignment = Alignment.CenterStart
    ) {
        BasicTextField(
            value = text,
            onValueChange = {
                text = it
                onChange(it)
            },
            singleLine = true,
            enabled = enabled,
            textStyle = TextStyle(fontSize = 12.5.sp, color = TclColors.Text),
            cursorBrush = SolidColor(TclColors.Accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SizeBar(label: String, value: String, ratio: Float) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        TclText(label, 12f, TclColors.TextSecondary, modifier = Modifier.width(68.dp))
        Box(
            Modifier
                .weight(1f)
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(TclColors.fieldBg)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(ratio.coerceIn(0.02f, 1f))
                    .fillMaxHeight()
                    .background(TclColors.Accent)
            )
        }
        Spacer(Modifier.width(7.dp))
        TclText(value, 10.5f, TclColors.TextTertiary, modifier = Modifier.width(66.dp))
    }
}

private val networkTargets = mapOf(
    "BMCLAPI 镜像" to "https://bmclapi2.bangbang93.com/",
    "Mojang 官方源" to "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json",
    "GitHub 加速" to "https://gh-proxy.com/",
    "GitHub 官方" to "https://github.com/"
)

private fun javaRuntimePaths(context: android.content.Context): List<String> {
    val configured = LauncherPrefs.settingString("JavaRuntimes")
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() }
    val bundled = listOf(8, 17, 21, 25)
        .map { JreManager.javaPath(context, it) }
        .filter { it.isFile }
        .map { it.absolutePath }
    return (configured + bundled.asSequence()).distinct().toList()
}

private fun saveJavaPaths(paths: List<String>) {
    LauncherPrefs.setSetting("JavaRuntimes", paths.distinct().joinToString("\n"))
}

private suspend fun pingAll(targets: Map<String, String>): Map<String, Long?> = coroutineScope {
    targets.entries.map { entry ->
        async(Dispatchers.IO) { entry.key to ping(entry.value) }
    }.awaitAll().toMap()
}

private fun ping(url: String): Long? {
    return runCatching {
        val connection = top.tcraft.launcher.NetworkSettings.connection(URL(url))
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = top.tcraft.launcher.NetworkSettings.timeoutMs().coerceAtMost(5000)
            connection.readTimeout = top.tcraft.launcher.NetworkSettings.timeoutMs().coerceAtMost(5000)
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "TCraft-Launcher-Android")
            val started = System.nanoTime()
            val code = connection.responseCode
            val elapsed = (System.nanoTime() - started) / 1_000_000L
            if (code in 100..599) elapsed else null
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}

@Composable
private fun StorageLocationRow(
    context: Context,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    var tick by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    val root = remember(tick) { GamePaths.root(context) }
    SettingRow(
        "游戏存储位置",
        "${GamePaths.kindLabel(context)} · ${root.absolutePath}"
    ) {
        TclButton("更改", TclButtonType.Normal, Modifier.height(28.dp)) {
            val current = when {
                GamePaths.isDefault(context) -> 0
                GamePaths.isAppExternal(context) -> 1
                GamePaths.isCustom(context) -> 3
                else -> 2
            }
            showDialog(
                TclDialog.Choice(
                    "游戏存储位置",
                    listOf(
                        "默认目录（FCL/.minecraft）",
                        "应用外部存储",
                        "应用内部存储",
                        "自定义目录"
                    ),
                    current
                ) { index ->
                    when (index) {
                        0 -> {
                            LauncherPrefs.setSetting("GameRoot", "")
                            top.tcraft.launcher.GameFolders.refresh(context)
                            tick++
                            onToast("存储位置已切换", GamePaths.root(context).absolutePath)
                        }
                        1 -> {
                            if (!GamePaths.externalAvailable(context)) {
                                onToast("无法使用外部存储", "当前设备没有可用的应用外部目录")
                            } else {
                                val target = GamePaths.externalRoot(context)
                                if (target.mkdirs() || target.isDirectory) {
                                    LauncherPrefs.setSetting("GameRoot", target.absolutePath)
                                    top.tcraft.launcher.GameFolders.refresh(context)
                                    tick++
                                    onToast("存储位置已切换", target.absolutePath)
                                } else {
                                    onToast("无法创建目录", target.absolutePath)
                                }
                            }
                        }
                        2 -> {
                            val target = GamePaths.internalRoot(context)
                            if (target.mkdirs() || target.isDirectory) {
                                LauncherPrefs.setSetting("GameRoot", target.absolutePath)
                                top.tcraft.launcher.GameFolders.refresh(context)
                                tick++
                                onToast("存储位置已切换", target.absolutePath)
                            } else {
                                onToast("无法创建目录", target.absolutePath)
                            }
                        }
                        else -> picking = true
                    }
                }
            )
        }
    }
    if (picking) {
        DirectoryPickerDialog(
            startPath = GamePaths.root(context).absolutePath,
            onDismiss = { picking = false },
            onPick = { dir ->
                if (dir.mkdirs() || dir.isDirectory) {
                    LauncherPrefs.setSetting("GameRoot", dir.absolutePath)
                    top.tcraft.launcher.GameFolders.refresh(context)
                    tick++
                    onToast("存储位置已切换", dir.absolutePath)
                } else {
                    onToast("无法写入目录", dir.absolutePath)
                }
                picking = false
            }
        )
    }
}

private fun openUrl(context: Context, url: String, onToast: (String, String) -> Unit) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.onFailure {
        onToast("无法打开链接", url)
    }
}
