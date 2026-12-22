@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package top.tcraft.launcher.ui.pages

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.os.Build
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tcraft.launcher.BuildConfig
import top.tcraft.launcher.Lang
import top.tcraft.launcher.UpdateCenter
import top.tcraft.launcher.DownloadMonitor
import top.tcraft.launcher.EngineManager
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.InstancePaths
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.InstanceTools
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.MiscService
import top.tcraft.launcher.NetworkSettings
import top.tcraft.launcher.NewsItem
import top.tcraft.launcher.PortablePlugins
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.AutoCascadeContent
import top.tcraft.launcher.ui.components.AnimatedSectionHost
import top.tcraft.launcher.ui.components.DirectoryPickerDialog
import top.tcraft.launcher.ui.components.EmptyHint
import top.tcraft.launcher.ui.components.Tag
import top.tcraft.launcher.ui.components.TclInputField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.util.LinkedHashMap
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.KVRow
import top.tcraft.launcher.ui.components.PageHeader
import top.tcraft.launcher.ui.components.SideNavItem
import top.tcraft.launcher.ui.components.SidebarScaffold
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclCheckbox
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclLoadCard
import top.tcraft.launcher.ui.components.TclLoading
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.BackOut2
import top.tcraft.launcher.ui.theme.FluentOut2
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration

@Composable
fun OtherPage(
    section: String,
    onSection: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAccount: () -> Unit,
    standalone: Boolean = false,
    showDialog: (TclDialog) -> Unit = {},
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    if (standalone) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val narrow = maxWidth < 760.dp
            val edge = if (narrow) 14.dp else 28.dp
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = edge, end = edge, top = if (narrow) 16.dp else 25.dp, bottom = 28.dp)
            ) {
                AutoCascadeContent("tasks") { TasksContent(showDialog, onToast) }
            }
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 760.dp
        val sideWidth = if (maxWidth < 640.dp) 240.dp else 160.dp
        val edge = if (narrow) 14.dp else 28.dp
        LaunchedEffect(Unit) {
            withContext(Dispatchers.IO) { PortablePlugins.reload(context) }
        }
        val chineseUi = Lang.version.let { Lang.activeMode() != 1 }
        SidebarScaffold(sideWidth, compactLabel = "功能菜单", sidebar = {
                Spacer(Modifier.height(12.dp))
                val hideAbout = top.tcraft.launcher.LauncherPrefs.settingBool("UiHiddenOtherAbout", false)
                androidx.compose.runtime.LaunchedEffect(hideAbout, section) {
                    if (hideAbout && section == "about") onSection("tools")
                }
                if (!hideAbout) {
                    SideNavItem("关于", TclIcons.info, selected = section == "about", height = 36.dp) {
                        onSection("about")
                    }
                }
                SideNavItem("实用工具", TclIcons.wrench, selected = section == "tools", height = 36.dp) {
                    onSection("tools")
                }
                SideNavItem("插件", TclIcons.puzzle, selected = section == "plugins" || section.startsWith("plugin:"), height = 36.dp) {
                    onSection("plugins")
                }
                if (chineseUi) {
                    SideNavItem("中文引擎", TclIcons.languages, selected = section == "engine", height = 36.dp) {
                        onSection("engine")
                    }
                }
                PortablePlugins.plugins.filter { !it.desktopOnly && PortablePlugins.isEnabled(it.id) }.forEach { plugin ->
                    plugin.pages.forEach { page ->
                        val key = "plugin:${plugin.id}:${page.id}"
                        SideNavItem(page.title, TclIcons.puzzle, selected = section == key, height = 32.dp) {
                            onSection(key)
                        }
                    }
                }
                SideNavItem("Minecraft 新闻", TclIcons.newspaper, selected = section == "news", height = 36.dp) {
                    onSection("news")
                }
                SideNavItem("任务管理", TclIcons.layout_list, selected = section == "tasks", height = 36.dp) {
                    onSection("tasks")
                }
                if (!top.tcraft.launcher.LauncherPrefs.settingBool("UiHiddenPageSetup", false)) {
                    Spacer(Modifier.height(8.dp))
                    SideNavItem("设置", TclIcons.settings, height = 36.dp, onClick = onOpenSettings)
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
                            top = if (narrow) 16.dp else 25.dp,
                            bottom = 28.dp
                        )
                ) {
                    when (current) {
                        "tasks" -> AutoCascadeContent(current) { TasksContent(showDialog, onToast) }
                        "tools" -> AutoCascadeContent(current) {
                            ToolsContent(showDialog, onToast, onSection, onOpenAccount)
                        }
                        "engine" -> AutoCascadeContent(current) {
                            if (chineseUi) EngineContent(showDialog, onToast)
                            else ToolsContent(showDialog, onToast, onSection, onOpenAccount)
                        }
                        "news" -> AutoCascadeContent(current) { NewsContent(onToast) }
                        "plugins" -> AutoCascadeContent(current) {
                            PluginManagerPage(onSection, showDialog, onToast)
                        }
                        else -> if (current.startsWith("plugin:")) {
                            val parts = current.split(':')
                            if (parts.size == 3) {
                                PluginRenderPage(parts[1], parts[2], onSection, showDialog, onToast)
                            } else {
                                AboutContent(onToast)
                            }
                        } else {
                            AboutContent(onToast)
                        }
                    }
                }
            }
        }
    }
}

private fun openBrowser(
    context: Context,
    url: String,
    onToast: (String, String) -> Unit
) {
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        )
    }.onFailure {
        onToast("无法打开浏览器", "请检查系统是否安装浏览器")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ButtonFlow(content: @Composable androidx.compose.foundation.layout.FlowRowScope.() -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        content = content
    )
}

@Composable
private fun AboutContent(
    onToast: (String, String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    PageHeader("关于", "TCraft Launcher · TCraftLauncher 开发组")
    var legalOpen by remember { mutableStateOf(false) }
    val legalAnimMs = top.tcraft.launcher.ui.theme.animDuration(240, top.tcraft.launcher.LauncherPrefs.animSpeed)
    GlassCard(
        title = "法律声明",
        contentPadding = if (legalOpen) null else PaddingValues(0.dp),
        trailing = {
            val chevronRotation by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (legalOpen) 180f else 0f,
                animationSpec = androidx.compose.animation.core.tween(legalAnimMs),
                label = "legalChevron"
            )
            TclIcon(
                TclIcons.chevron_down,
                14.dp,
                TclColors.TextTertiary,
                modifier = Modifier.rotate(chevronRotation)
            )
        },
        onHeaderClick = { legalOpen = !legalOpen }
    ) {
        AnimatedVisibility(
            visible = legalOpen,
            enter = fadeIn(animationSpec = tween(legalAnimMs)),
            exit = fadeOut(animationSpec = tween(legalAnimMs))
        ) {
            Column(Modifier.animateContentSize()) {
                TclText(
                "NOT AN OFFICIAL MINECRAFT PRODUCT.\nNOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.\n" +
                    "非 MINECRAFT 官方产品。未经 MOJANG 或 MICROSOFT 批准，也不与 MOJANG 或 MICROSOFT 关联。",
                12f,
                TclColors.Text,
                FontWeight.Bold,
                lineHeight = 17f
            )
            Spacer(Modifier.height(10.dp))
            TclText(
                "Minecraft、Minecraft 徽标及相关名称、品牌、图像与音效的著作权和商标权，均归 Mojang Synergies AB 与 Microsoft 所有，" +
                    "本启动器不主张任何权利，也不将 Minecraft 名称用作自身的主标题或标识。\n\n" +
                    "TCraft Launcher（简称 TCL）由 TCraftLauncher 开发组开发与维护，与 Mojang Studios、Microsoft、" +
                    "网易（Minecraft 中国代理）均无隶属、赞助、授权、合作或背书关系，也未获其审查或认可。\n\n" +
                    "本启动器不包含、不分发 Minecraft 游戏本体或任何游戏文件，不提供破解、盗版、绕过正版验证或规避付费的功能；" +
                    "游戏本体与更新始终来自官方渠道。TCL 不运营也不代理任何 Minecraft 服务器，联机功能只负责把你已连接的设备互相连通。\n\n" +
                    "使用本启动器前，请确认：你已通过官方渠道购买 Minecraft: Java Edition 并持有有效账户，" +
                    "已阅读并同意《Minecraft 最终用户许可协议》（EULA）与《Minecraft 使用准则》；未成年人须取得监护人同意。" +
                    "首次启动时还需阅读并同意本启动器的《用户协议》与《隐私政策》。使用本软件的风险由你自行承担。\n\n" +
                    "本启动器完全免费，不出售、不租赁、不设付费解锁，也不将 Minecraft 品牌用于商业推广。" +
                    "任何以 TCL 名义收费的行为均与 TCraftLauncher 开发组无关，也不能作为获得 Minecraft 的途径。",
                11.5f,
                TclColors.TextSecondary,
                lineHeight = 18f
            )
            Spacer(Modifier.height(10.dp))
            TclText(
                "开发者、发布者与责任方均为 TCraftLauncher 开发组。本软件按「现状」提供，不对使用或无法使用本软件造成的直接、" +
                    "间接损失承担责任；对存档、配置等文件的操作请自行备份。\n\n" +
                    "侵权投诉、合规问题与功能反馈：orange38665@qq.com；GitHub Issues" +
                    "（https://github.com/Damianjiang/TCraft-Launcher/issues）。涉及 Minecraft 品牌的投诉，" +
                    "也可通过 https://help.minecraft.net/ 联系 Mojang。\n\n" +
                    "Minecraft EULA：https://www.minecraft.net/eula\n" +
                    "Minecraft 使用准则：https://www.minecraft.net/usage-guidelines\n" +
                    "本启动器使用了 Lucide 图标库（ISC 协议）等开源组件，相关权利归各自作者所有。",
                11.5f,
                TclColors.TextSecondary,
                lineHeight = 18f
            )
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(title = "法律与隐私") {
        TclText(
            "使用本启动器前，请阅读并同意以下文档：",
            12f,
            TclColors.TextSecondary,
            lineHeight = 17f
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            TclText(
                "用户协议",
                13f,
                TclColors.Accent,
                modifier = Modifier.clickNoRipple {
                    openBrowser(context, top.tcraft.launcher.LauncherPrefs.TERMS_URL, onToast)
                }
            )
            TclText(
                "隐私政策",
                13f,
                TclColors.Accent,
                modifier = Modifier.clickNoRipple {
                    openBrowser(context, top.tcraft.launcher.LauncherPrefs.PRIVACY_URL, onToast)
                }
            )
        }
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(title = "关于") {
        TclText(
            "TCraft Launcher 是开源的 Minecraft 启动器，支持微软正版登录、EasyTier 联机，以及游戏、Mod、整合包与资源包的下载管理。",
            12f,
            TclColors.TextSecondary,
            lineHeight = 18f
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclButton(
                "加入 QQ 群",
                TclButtonType.Highlight,
                Modifier.widthIn(min = 126.dp)
            ) {
                openBrowser(context, "https://qm.qq.com/q/UONlv4VgwE", onToast)
            }
            Spacer(Modifier.width(12.dp))
            TclText(
                "群号 1131373915 · 获取更新、反馈问题",
                11f,
                TclColors.TextTertiary,
                modifier = Modifier.weight(1f),
                lineHeight = 16f
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclText(
                "当前构建：完整版（已内置微软正版登录）",
                12f,
                TclColors.TextSecondary,
                FontWeight.Bold
            )
            Spacer(Modifier.width(8.dp))
            TclText("v${BuildConfig.VERSION_NAME}", 11.5f, TclColors.TextTertiary)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclButton(
                "检查更新",
                TclButtonType.Highlight,
                Modifier.widthIn(min = 126.dp)
            ) {
                UpdateCenter.check(context, manual = true)
            }
            Spacer(Modifier.width(12.dp))
            TclText(
                "从 GitHub Releases 读取最新版本与更新日志",
                11f,
                TclColors.TextTertiary,
                modifier = Modifier.weight(1f),
                lineHeight = 16f
            )
        }
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(title = "运行环境") {
        val abis = Build.SUPPORTED_ABIS.take(2).joinToString(" / ")
        val maxMemoryMb = Runtime.getRuntime().maxMemory() / 1024 / 1024
        val javaVersion = System.getProperty("java.version").orEmpty()
        val javaVendor = System.getProperty("java.vendor").orEmpty()
        KVRow("系统", "Android ${Build.VERSION.RELEASE} · $abis", 72.dp)
        KVRow("内存上限", "$maxMemoryMb MB", 72.dp)
        KVRow("Java", listOf(javaVersion, javaVendor).filter { it.isNotBlank() }.joinToString(" · "), 72.dp)
        KVRow("启动器", "v${BuildConfig.VERSION_NAME}", 72.dp)
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(title = "参考与致谢") {
        TclText(
            "TCL 的功能规划与交互设计参考了社区启动器的通用做法，界面与代码均为独立编写，与其他启动器无隶属、赞助或背书关系。\n" +
                "图标来自 Lucide（ISC），WebP 解码使用 jwebp（Apache-2.0），联机能力来自 EasyTier，在此一并致谢。",
            11.5f,
            TclColors.TextSecondary,
            lineHeight = 18f
        )
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(title = "开源地址") {
        TclText(
            "欢迎提交 Issue 与 Pull Request，也欢迎 Star 支持。",
            12f,
            TclColors.TextSecondary,
            lineHeight = 17f
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclButton(
                "打开 GitHub 仓库",
                TclButtonType.Normal,
                Modifier.widthIn(min = 126.dp)
            ) {
                openBrowser(context, "https://github.com/Damianjiang/TCraft-Launcher", onToast)
            }
            Spacer(Modifier.width(12.dp))
            TclText(
                "github.com/Damianjiang/TCraft-Launcher",
                11f,
                TclColors.TextTertiary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ToolsContent(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onSection: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val instance = InstanceStore.selected
    val roots = instance?.let {
        runCatching {
            listOf(File(it.gameDir), InstancePaths.dataDir(it))
                .filter { dir -> dir.isDirectory }
                .distinctBy { dir -> dir.absolutePath }
        }.getOrDefault(emptyList())
    }.orEmpty()
    var customDownload by remember { mutableStateOf(false) }

    PageHeader("实用工具", "常用工具。")
    GlassCard(title = "实用工具") {
        ButtonFlow {
            TclButton("清理垃圾", TclButtonType.Normal) {
                if (roots.isEmpty()) {
                    onToast("没有可清理的内容", "当前实例还没有游戏目录")
                } else {
                    showDialog(
                        TclDialog.Confirm(
                            "清理垃圾",
                            "将删除游戏目录与实例目录下的崩溃报告和日志文件。\n此操作不可撤销，是否继续？",
                            "清理",
                            true
                        ) {
                            val removed = roots.sumOf { clearGameJunk(it) }
                            onToast("已清理垃圾", "删除了 $removed 个缓存文件。")
                        }
                    )
                }
            }
            TclButton("自定义下载", TclButtonType.Normal) { customDownload = true }
            TclButton("今日人品", TclButtonType.Normal) { showLuck(showDialog) }
        }
    }
    if (customDownload) {
        CustomDownloadDialog(
            onDismiss = { customDownload = false },
            onToast = onToast
        )
    }
}

@Composable
private fun CustomDownloadDialog(
    onDismiss: () -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaultDir = remember { context.getExternalFilesDir("custom") }
    var url by remember { mutableStateOf("") }
    var dirPath by remember { mutableStateOf(defaultDir?.absolutePath.orEmpty()) }
    var picking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    fun submit() {
        val link = url.trim()
        if (!link.startsWith("http://", true) && !link.startsWith("https://", true)) {
            error = "只支持 http 或 https 开头的直链"
            return
        }
        val dir = File(dirPath.trim().ifBlank { defaultDir?.absolutePath.orEmpty() })
        if (!dir.exists() && !dir.mkdirs()) {
            error = "保存目录无效，请换一个位置"
            return
        }
        onDismiss()
        scope.launch {
            val monitorId = DownloadMonitor.begin()
            val result = runCatching {
                runCustomDownload(
                    link,
                    dir,
                    onProgress = { _, read, total ->
                        DownloadMonitor.update(monitorId, read, if (total > 0L) total else 100L, 1)
                    },
                    isCancelled = { false }
                )
            }
            DownloadMonitor.finish(monitorId)
            result.onFailure { onToast("下载失败", it.message ?: "无法下载该文件") }
                .onSuccess { onToast("下载完成", it.name) }
        }
    }

    val view = LocalView.current
    val dialogWindow = (view.parent as? DialogWindowProvider)?.window
    SideEffect { dialogWindow?.setDimAmount(0f) }

    val mask = remember { Animatable(0f) }
    val cardAlpha = remember { Animatable(0f) }
    val cardY = remember { Animatable(40f) }
    val cardRotate = remember { Animatable(-4f) }
    LaunchedEffect(Unit) {
        launch {
            mask.animateTo(
                0.353f,
                tween(animDuration(200, LauncherPrefs.animSpeed), easing = LinearEasing)
            )
        }
        delay(animDuration(60, LauncherPrefs.animSpeed).toLong())
        launch {
            cardAlpha.animateTo(
                1f,
                tween(animDuration(120, LauncherPrefs.animSpeed), easing = LinearEasing)
            )
        }
        launch {
            cardY.animateTo(
                0f,
                tween(animDuration(300, LauncherPrefs.animSpeed), easing = BackOut2)
            )
        }
        launch {
            cardRotate.animateTo(
                0f,
                tween(animDuration(300, LauncherPrefs.animSpeed), easing = FluentOut2)
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = mask.value)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 520.dp)
                    .graphicsLayer {
                        alpha = cardAlpha.value
                        translationY = cardY.value * density
                        rotationZ = cardRotate.value
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .background(TclColors.DialogBg)
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                TclText("自定义下载", 18f, TclColors.Text, FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                TclText("文件地址", 11.5f, TclColors.TextSecondary)
                Spacer(Modifier.height(5.dp))
                TclInputField(url, "以 http:// 或 https:// 开头的直链", Modifier.fillMaxWidth()) {
                    url = it
                    if (error.isNotBlank()) error = ""
                }
                Spacer(Modifier.height(10.dp))
                TclText("保存目录", 11.5f, TclColors.TextSecondary)
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TclInputField(dirPath, "保存到哪个文件夹", Modifier.weight(1f)) {
                        dirPath = it
                        if (error.isNotBlank()) error = ""
                    }
                    Spacer(Modifier.width(8.dp))
                    TclButton("浏览", TclButtonType.Normal, Modifier.height(32.dp)) { picking = true }
                }
                val name = if (url.isBlank()) "" else fileNameFromUrl(url.trim(), null)
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    TclText(error, 11f, TclColors.RedDark, lineHeight = 16f)
                } else if (name.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    TclText("保存为 $name", 11f, TclColors.TextTertiary)
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TclButton("确定", TclButtonType.Highlight, Modifier.height(34.dp)) { submit() }
                    Spacer(Modifier.width(10.dp))
                    TclButton("取消", TclButtonType.Normal, Modifier.height(34.dp)) { onDismiss() }
                }
            }
        }
    }
    if (picking) {
        DirectoryPickerDialog(
            startPath = dirPath.ifBlank { defaultDir?.absolutePath.orEmpty() },
            title = "选择保存目录",
            onDismiss = { picking = false },
            onPick = { dir ->
                dirPath = dir.absolutePath
                picking = false
            }
        )
    }
}

private suspend fun runCustomDownload(
    link: String,
    dir: File,
    onProgress: (Float, Long, Long) -> Unit,
    isCancelled: () -> Boolean
): File = withContext(Dispatchers.IO) {
    val connection = NetworkSettings.connection(URL(link)).apply {
        connectTimeout = NetworkSettings.timeoutMs()
        readTimeout = NetworkSettings.timeoutMs()
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
    }
    var target: File? = null
    try {
        val code = connection.responseCode
        if (code !in 200..299) throw IllegalStateException("下载失败 HTTP $code")
        val total = connection.contentLengthLong
        val name = fileNameFromUrl(link, connection.getHeaderField("Content-Disposition"))
        val targetFile = InstanceTools.uniqueFile(dir, name)
        target = targetFile
        var read = 0L
        connection.inputStream.use { input ->
            FileOutputStream(targetFile).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    if (isCancelled()) throw IllegalStateException("已取消")
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    read += count
                    if (total > 0L) onProgress((read.toFloat() / total).coerceIn(0f, 1f), read, total)
                    else onProgress(0f, read, 0L)
                }
            }
        }
        targetFile
    } catch (t: Throwable) {
        target?.takeIf { it.exists() }?.delete()
        throw t
    } finally {
        connection.disconnect()
    }
}

private fun fileNameFromUrl(link: String, disposition: String?): String {
    val fromHeader = disposition?.let { parseDispositionName(it) }
    val path = runCatching { URL(link).path }.getOrNull().orEmpty()
    val segment = path.substringAfterLast('/')
    val decoded = runCatching { java.net.URLDecoder.decode(segment, "UTF-8") }.getOrDefault(segment)
    val raw = fromHeader ?: decoded
    val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").trim()
    return cleaned.ifBlank { "download" }
}

private fun parseDispositionName(header: String): String? {
    val star = Regex("""filename\*=[^;]*''([^;]+)""").find(header)?.groupValues?.get(1)
    if (!star.isNullOrBlank()) {
        return runCatching { java.net.URLDecoder.decode(star.trim().trim('"'), "UTF-8") }
            .getOrNull()?.takeIf { it.isNotBlank() }
    }
    val plain = Regex("""filename="?([^";]+)"?""").find(header)?.groupValues?.get(1)
    return plain?.trim()?.takeIf { it.isNotBlank() }
}

private fun gameJunkDirs(root: File): List<File> =
    listOf(File(root, "crash-reports"), File(root, "logs"))

private fun isJunkFile(file: File): Boolean {
    if (!file.isFile) return false
    val name = file.name.lowercase()
    return name.endsWith(".log") || name.endsWith(".log.gz") || name.endsWith(".txt")
}

private fun clearGameJunk(root: File): Int {
    var removed = 0
    for (dir in gameJunkDirs(root)) {
        if (!dir.isDirectory) continue
        dir.listFiles()?.forEach { child ->
            if (isJunkFile(child) && child.delete()) removed++
        }
    }
    return removed
}

private fun showLuck(showDialog: (TclDialog) -> Unit) {
    val day = java.time.LocalDate.now()
    val seedText = day.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd")) +
        (Build.MODEL ?: "") + "android"
    var hash = 5381L
    for (c in seedText) hash = (hash * 33 + c.code) and 0xFFFFFFFFL
    val value = java.util.Random(hash).nextInt(101)
    val date = day.format(java.time.format.DateTimeFormatter.ofPattern("yyyy/M/d"))
    val message = if (value >= 60) {
        "今日人品：$value 分！\n评价：${Lang.translate(luckRating(value))}"
    } else {
        "今日人品：$value 分。\n评价：${Lang.translate(luckRating(value))}"
    }
    showDialog(TclDialog.Info("今日人品 · $date", message))
}

private fun luckRating(value: Int): String = when {
    value == 100 -> "满分！天选之子非你莫属，欧气拉满，掉啥爆啥！"
    value >= 95 -> "鸿运当头，连挖都是稀有货，今天掉块钻石都不奇怪！"
    value >= 90 -> "运气爆棚，下界见龙蛋、刷怪塔爆满，冲就完事了！"
    value >= 60 -> "运势不错，今天是个好日子，正常肝基本不会亏。"
    value >= 40 -> "平平淡淡，掉率回到平均线，稳住就好，别指望逆天。"
    value >= 30 -> "运气偏背，抽卡、开盲盒先缓缓，动手前深呼吸。"
    value >= 10 -> "今天掉的全是沙子和煤炭，背到连刷怪塔都在坑你。"
    else -> "大凶之日，宜躺平、宜频繁存档，出门前多存几份档。"
}

@Composable
private fun EngineContent(showDialog: (TclDialog) -> Unit, onToast: (String, String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val languageRevision = Lang.version
    var version by remember { mutableIntStateOf(EngineManager.installedVersion(context)) }
    var sizeBytes by remember { mutableStateOf(EngineManager.installedBytes(context)) }
    var updated by remember { mutableStateOf(EngineManager.installedUpdated(context)) }
    var counts by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var prompt by remember { mutableStateOf<EnginePrompt?>(null) }
    var cancelled by remember { mutableStateOf(false) }
    val installed = version > 0

    fun refreshState() {
        version = EngineManager.installedVersion(context)
        sizeBytes = EngineManager.installedBytes(context)
        updated = EngineManager.installedUpdated(context)
    }

    LaunchedEffect(version) {
        counts = if (version <= 0) {
            null
        } else {
            withContext(Dispatchers.IO) {
                EngineManager.termCount(context) to EngineManager.projectCount(context)
            }
        }
    }

    fun loadOffer() {
        cancelled = false
        prompt = EnginePrompt.Loading
        scope.launch {
            val result = runCatching { EngineManager.latestManifest() }
            if (cancelled) return@launch
            result.onSuccess { manifest ->
                val current = EngineManager.installedVersion(context)
                if (current > 0 && manifest.version <= current) {
                    prompt = null
                    val kb = (manifest.size + 1023) / 1024
                    onToast("中文引擎已是最新版本", "v$current · $kb KB")
                } else {
                    prompt = EnginePrompt.Offer(manifest, current > 0)
                }
            }.onFailure {
                prompt = null
                onToast("无法获取引擎信息", it.message ?: "网络错误")
            }
        }
    }

    fun startDownload(manifest: EngineManager.Manifest, update: Boolean) {
        cancelled = false
        prompt = EnginePrompt.Downloading(manifest, update, 0f, "正在测速引擎源…")
        scope.launch {
            val result = runCatching {
                EngineManager.update(
                    context,
                    onProgress = { progress ->
                        val current = prompt
                        if (current is EnginePrompt.Downloading) {
                            val totalKb = (current.manifest.size + 1023) / 1024
                            val readKb = (current.manifest.size * progress).toLong() / 1024
                            prompt = current.copy(
                                progress = progress,
                                status = if (progress > 0f) "$readKb / $totalKb KB" else current.status
                            )
                        }
                    }
                ) { status ->
                    val current = prompt
                    if (current is EnginePrompt.Downloading) {
                        val text = when {
                            status.contains("读取引擎信息") -> "正在测速引擎源…"
                            status.contains("正在下载引擎") -> "正在下载引擎…"
                            else -> status
                        }
                        prompt = current.copy(status = text)
                    }
                }
            }
            result.onSuccess { installedVersion ->
                prompt = null
                refreshState()
                onToast("中文引擎已就绪", "正在后台建立词库索引…")
                EngineManager.warmUp(context)
                val terms = EngineManager.termCount(context)
                val projects = EngineManager.projectCount(context)
                onToast("中文引擎已加载", "v$installedVersion · $terms 个词条 · $projects 个项目")
                refreshState()
            }.onFailure {
                if (cancelled) return@onFailure
                val current = prompt
                if (current is EnginePrompt.Downloading) {
                    prompt = EnginePrompt.Failed(manifest, update, it.message ?: "下载失败")
                }
            }
        }
    }

    val countText = counts?.let { pair ->
        String.format(java.util.Locale.ROOT, Lang.translate("%d 个词条 · %d 个项目"), pair.first, pair.second)
    } ?: "正在统计…"

    PageHeader("中文引擎", "本地中文词库，让下载页支持中文搜索。")
    GlassCard(title = "运行状态") {
        KVRow("状态", if (installed) "已安装" else "未安装", 72.dp)
        if (installed) {
            KVRow("版本", "v$version", 72.dp)
            KVRow("大小", "${(sizeBytes + 1023) / 1024} KB", 72.dp)
            if (updated.isNotBlank()) {
                KVRow("更新时间", updated, 72.dp)
            }
            KVRow("词库", countText, 72.dp)
        }
        Spacer(Modifier.height(10.dp))
        ButtonFlow {
            TclButton(if (installed) "检查更新" else "下载引擎", TclButtonType.Highlight) {
                if (prompt == null) loadOffer() else onToast("正在下载引擎", "")
            }
            if (installed) {
                TclButton("删除本地引擎", TclButtonType.Red) {
                    showDialog(
                        TclDialog.Confirm(
                            "删除本地引擎",
                            "删除后中文搜索将不可用，可随时重新下载。",
                            "删除",
                            true
                        ) {
                            val ok = EngineManager.uninstall(context)
                            EngineManager.resetPrompt()
                            refreshState()
                            if (ok) onToast("已删除本地引擎", "")
                            else onToast("删除失败", "请关闭占用引擎文件的程序后重试")
                        }
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "工作方式") {
        TclText(
            "中文查询先在本地分词，再转换成英文检索词，随后请求 Modrinth 与 CurseForge。已收录的项目会直接定位并优先展示，结果中的中文名也来自本地词库。",
            12f,
            TclColors.TextSecondary,
            lineHeight = 19f
        )
        Spacer(Modifier.height(8.dp))
        TclText(
            "引擎只在简体和繁体中文界面启用；英文或其他语言界面不会加载，也不会弹窗。词库只保存在启动器目录，不写入游戏目录。",
            12f,
            TclColors.TextSecondary,
            lineHeight = 19f
        )
    }
    Spacer(Modifier.height(12.dp))
    GlassCard(title = "独立更新") {
        TclText(
            "词库与启动器分开更新，不占安装包体积。新增词条后只需更新 engine 目录并提升版本号，启动器会在「检查更新」时拉取新版本。",
            12f,
            TclColors.TextSecondary,
            lineHeight = 19f
        )
        Spacer(Modifier.height(8.dp))
        TclText(
            "开启「进入下载页时静默检查中文引擎更新」后，进入下载页会在后台检查；检查过程不显示提示，发现新版本才会弹出更新窗口。该开关位于 设置 → 网络 → TCL 检查更新。",
            12f,
            TclColors.TextSecondary,
            lineHeight = 19f
        )
    }
    prompt?.let { state ->
        EnginePromptDialog(
            state = state,
            installedVersion = EngineManager.installedVersion(context),
            onDownload = { manifest, update -> startDownload(manifest, update) },
            onRetry = { manifest, update ->
                if (manifest != null) startDownload(manifest, update) else loadOffer()
            },
            onDismiss = {
                val downloading = state is EnginePrompt.Downloading
                if (downloading) EngineManager.cancelDownload()
                if (state == EnginePrompt.Loading) cancelled = true
                prompt = null
            }
        )
    }
}

@Composable
private fun TasksContent(showDialog: (TclDialog) -> Unit, onToast: (String, String) -> Unit) {
    val context = LocalContext.current
    var stats by remember { mutableStateOf(DownloadMonitor.Stats()) }
    LaunchedEffect(InstallManager.running) {
        if (InstallManager.running) {
            while (InstallManager.running) {
                stats = DownloadMonitor.snapshot()
                kotlinx.coroutines.delay(320L)
            }
        }
        stats = DownloadMonitor.Stats()
    }
    val tasks = InstallManager.tasks
    val active = tasks.filter { !it.finished }
    val history = tasks.filter { it.finished }.sortedByDescending { it.finishedAt }
    val overallProgress = when {
        stats.total > 0L -> stats.percent
        active.isNotEmpty() -> active.map { it.progress.coerceIn(0f, 1f) }.average().toFloat()
        tasks.any { it.state == InstallManager.STATE_DONE } -> 1f
        tasks.isEmpty() -> 1f
        else -> 0f
    }
    val runningGame = top.tcraft.launcher.GameLauncher.runningInstance
    var multiMode by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var page by remember { mutableIntStateOf(0) }
    val pageSize = 10
    val pageCount = ((history.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val currentPage = page.coerceIn(0, pageCount - 1)
    val shown = history.drop(currentPage * pageSize).take(pageSize)
    val stamp = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA)

    PageHeader("任务管理", "查看历史任务，可多选删除或全部清除。")
    GlassCard(title = "任务统计") {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            BigStat(Modifier.weight(1f), "总进度", "${(overallProgress * 100).toInt()}%")
            BigStat(
                Modifier.weight(1f),
                "总速度",
                if (stats.speed > 0L) "${DownloadMonitor.formatBytes(stats.speed)}/秒" else "0 B/秒"
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    GlassCard(title = "任务队列") {
        if (active.isEmpty()) {
            TclText("暂无安装任务。", 12f, TclColors.TextSecondary)
        } else {
            active.forEachIndexed { index, task ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        TclText(taskHistoryTitle(task), 12.5f, TclColors.Text, FontWeight.SemiBold, maxLines = 1)
                        TclText(
                            when (task.state) {
                                InstallManager.STATE_RUNNING -> "${task.status}（${(task.progress * 100).toInt()}%）"
                                InstallManager.STATE_QUEUED -> "排队中 · 前面还有 ${active.take(index).count { !it.finished }} 个任务"
                                else -> task.status
                            },
                            11f,
                            TclColors.TextSecondary,
                            lineHeight = 15f,
                            maxLines = 2
                        )
                    }
                    TclButton("取消", TclButtonType.Normal, Modifier.height(28.dp)) {
                        InstallManager.cancel(task.id)
                    }
                }
                if (task.state == InstallManager.STATE_RUNNING) {
                    Spacer(Modifier.height(5.dp))
                    TclProgress(task.progress, Modifier.fillMaxWidth())
                    val detail = buildList {
                        if (stats.bytes > 0L) add("已下载 ${DownloadMonitor.formatBytes(stats.bytes)}")
                        if (stats.filesTotal > 0) add("文件 ${stats.filesDone}/${stats.filesTotal}")
                    }.joinToString(" · ")
                    Row {
                        TclText(detail.ifBlank { "准备下载" }, 10.5f, TclColors.TextTertiary, modifier = Modifier.weight(1f), maxLines = 1)
                        if (stats.speed > 0L) {
                            TclText("${DownloadMonitor.formatBytes(stats.speed)}/秒", 10.5f, TclColors.TextTertiary)
                        }
                    }
                }
                if (index != active.lastIndex) {
                    Spacer(Modifier.height(8.dp))
                    DividerLine()
                    Spacer(Modifier.height(8.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            ButtonFlow {
                TclButton(if (InstallManager.running) "取消全部任务" else "清空排队", TclButtonType.Normal) {
                    InstallManager.cancelAll()
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    GlassCard(title = "历史任务") {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TclButton(if (multiMode) "完成" else "多选", TclButtonType.Normal, Modifier.height(28.dp)) {
                multiMode = !multiMode
                if (!multiMode) picked = emptySet()
            }
            if (multiMode) {
                TclButton("删除所选", TclButtonType.Red, Modifier.height(28.dp)) {
                    if (picked.isEmpty()) {
                        onToast("未选择任务", "请先勾选要删除的任务")
                    } else {
                        showDialog(
                            TclDialog.Confirm(
                                "删除历史任务",
                                "确定删除所选的 ${picked.size} 个历史任务吗？此操作不可撤销。",
                                "删除",
                                true
                            ) {
                                InstallManager.removeTasks(picked)
                                onToast("已删除所选任务", "共 ${picked.size} 个")
                                picked = emptySet()
                                multiMode = false
                            }
                        )
                    }
                }
            }
            TclButton("全部删除", TclButtonType.Normal, Modifier.height(28.dp)) {
                if (history.isEmpty()) {
                    onToast("暂无历史任务", "没有需要清除的记录")
                } else {
                    showDialog(
                        TclDialog.Confirm(
                            "清除历史任务",
                            "确定清除全部历史任务吗？此操作不可撤销。",
                            "清除",
                            true
                        ) {
                            InstallManager.removeTasks(history.map { it.id }.toSet())
                            picked = emptySet()
                            multiMode = false
                            page = 0
                            onToast("历史任务已清空", "共清除 ${history.size} 个")
                        }
                    )
                }
            }
        }
        if (history.isEmpty()) {
            TclText("暂无历史任务。", 12f, TclColors.TextSecondary)
        } else {
            shown.forEachIndexed { index, task ->
                Row(Modifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (multiMode) {
                        TclCheckbox(picked.contains(task.id), "") { checked ->
                            picked = if (checked) picked + task.id else picked - task.id
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Column(Modifier.weight(1f).clickNoRipple {
                        if (multiMode) picked = if (picked.contains(task.id)) picked - task.id else picked + task.id
                    }) {
                        TclText(taskHistoryTitle(task), 11.5f, TclColors.Text, FontWeight.SemiBold, maxLines = 1)
                        TclText(
                            "${stamp.format(java.util.Date(task.finishedAt))} · ${task.result?.message ?: task.status}",
                            10f,
                            TclColors.TextTertiary,
                            maxLines = 1
                        )
                    }
                    Tag(taskStateLabel(task.state), if (task.state == InstallManager.STATE_DONE) TclColors.Green else TclColors.TextTertiary)
                }
                if (index != shown.lastIndex) DividerLine()
            }
            DividerLine()
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TclText("已选 ${picked.size} 个", 10f, TclColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 1)
                TclButton("上一页", TclButtonType.Normal, Modifier.height(28.dp), enabled = currentPage > 0) {
                    page = currentPage - 1
                }
                TclText(
                    "第 ${currentPage + 1} / $pageCount 页 · 共 ${history.size} 项",
                    10f,
                    TclColors.TextSecondary,
                    maxLines = 1
                )
                TclButton("下一页", TclButtonType.Normal, Modifier.height(28.dp), enabled = currentPage < pageCount - 1) {
                    page = currentPage + 1
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    GlassCard(title = "游戏进程") {
        if (runningGame.isNullOrBlank()) {
            TclText("当前没有正在运行的游戏。", 12f, TclColors.TextSecondary)
        } else {
            RRow("实例", runningGame)
            RRow("状态", top.tcraft.launcher.GameLauncher.lastStatus.ifBlank { "运行中" })
            Spacer(Modifier.height(6.dp))
            TclButton("回到游戏", TclButtonType.Highlight, Modifier.height(30.dp)) {
                if (!top.tcraft.launcher.GameLauncher.resume(context)) {
                    onToast("游戏没有运行", "实例 $runningGame 可能已经退出")
                }
            }
        }
        val last = InstallManager.lastResult
        if (last != null) {
            Spacer(Modifier.height(8.dp))
            DividerLine()
            Spacer(Modifier.height(8.dp))
            TclText(last.title, 12f, if (last.success) TclColors.Green else TclColors.RedDark, FontWeight.SemiBold)
            TclText(last.message, 11.5f, TclColors.TextSecondary, lineHeight = 16f)
        }
    }
}

private fun taskHistoryTitle(task: InstallManager.Task): String = when {
    task.javaMajor > 0 -> "Java ${task.javaMajor} 运行时"
    task.isResource -> task.resourceProject?.title.orEmpty() +
        " · ${taskResourceLabel(task.resourceCategory)}" +
        (task.resourceTarget.takeIf { it.isNotBlank() }?.let { " → $it" } ?: "")
    else -> "${task.version.id} · ${taskTypeLabel(task.type)}" +
        (task.loaderVersion?.takeIf { it.isNotBlank() }?.let { " $it" } ?: "")
}

@Composable
private fun BigStat(modifier: Modifier, title: String, value: String) {
    Column(modifier) {
        TclText(title, 11.5f, TclColors.Accent)
        Spacer(Modifier.height(3.dp))
        TclText(value, 18f, TclColors.Text, FontWeight.Bold)
    }
}

@Composable
private fun RRow(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        TclText(key, 11.5f, TclColors.TextSecondary, modifier = Modifier.width(64.dp))
        TclText(value, 11.5f, TclColors.Text, modifier = Modifier.weight(1f), maxLines = 2)
    }
}

@Composable
private fun NewsContent(onToast: (String, String) -> Unit) {
    val context = LocalContext.current
    var news by remember { mutableStateOf<List<NewsItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        loading = true
        error = null
        runCatching { MiscService.news() }
            .onSuccess { news = it }
            .onFailure { error = it.message }
        loading = false
    }
    PageHeader("Minecraft 新闻", "来自 Mojang 官方启动器内容接口。")
    val shown = news.take(12)
    when {
        loading -> Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            TclLoadCard(Lang.translate("正在获取新闻"), Lang.translate("连接 Mojang 内容接口…"))
        }
        error != null -> GlassCard {
            TclText("加载失败：$error", 12f, TclColors.RedDark)
            Spacer(Modifier.height(6.dp))
            TclButton("重试", TclButtonType.Theme, Modifier.height(28.dp)) { reload++ }
        }
        shown.isEmpty() -> GlassCard { EmptyHint("暂时没有新闻") }
        else -> shown.forEachIndexed { index, item ->
            NewsCard(item) {
                if (!MiscService.openUrl(context, item.link)) onToast("无法打开", item.link)
            }
            if (index != shown.lastIndex) Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun NewsCard(item: NewsItem, onOpen: () -> Unit) {
    GlassCard(title = item.title.ifBlank { "Minecraft 新闻" }) {
        if (item.image.isNotBlank()) {
            NewsImage(item.image)
            Spacer(Modifier.height(10.dp))
        }
        if (item.date.isNotBlank()) {
            TclText(item.date, 11.5f, TclColors.TextTertiary)
            Spacer(Modifier.height(4.dp))
        }
        if (item.summary.isNotBlank()) {
            TclText(item.summary, 12.5f, TclColors.Text, lineHeight = 18f)
        }
        if (item.link.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            TclText(
                "查看原文",
                12f,
                TclColors.Accent,
                modifier = Modifier.clickNoRipple(onOpen)
            )
        }
    }
}

private const val NEWS_IMAGE_MAX_COUNT = 20
private const val NEWS_IMAGE_MAX_BYTES = 12L * 1024 * 1024
private const val NEWS_IMAGE_TARGET_PX = 640
private val newsImageCache = object : LinkedHashMap<String, ImageBitmap>(16, 0.75f, true) {}
private var newsCacheBytes = 0L

private fun newsCacheGet(url: String): ImageBitmap? = synchronized(newsImageCache) {
    newsImageCache[url]?.let {
        newsImageCache[url] = it
        it
    }
}

private fun newsCachePut(url: String, bitmap: ImageBitmap) {
    val bytes = bitmap.width.toLong() * bitmap.height * 4L
    synchronized(newsImageCache) {
        newsImageCache.remove(url)?.let { old ->
            newsCacheBytes -= old.width.toLong() * old.height * 4L
        }
        newsImageCache[url] = bitmap
        newsCacheBytes += bytes
        while (newsImageCache.size > NEWS_IMAGE_MAX_COUNT || newsCacheBytes > NEWS_IMAGE_MAX_BYTES) {
            val eldest = newsImageCache.keys.firstOrNull() ?: break
            val old = newsImageCache.remove(eldest) ?: continue
            newsCacheBytes -= old.width.toLong() * old.height * 4L
        }
    }
}

@Composable
private fun NewsImage(url: String) {
    val bitmap by produceState<ImageBitmap?>(initialValue = newsCacheGet(url), key1 = url) {
        value = newsCacheGet(url)
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val connection = NetworkSettings.connection(URL(url)).apply {
                    connectTimeout = NetworkSettings.timeoutMs()
                    readTimeout = NetworkSettings.timeoutMs()
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
                }
                try {
                    if (connection.responseCode !in 200..299) return@runCatching null
                    val bytes = connection.inputStream.use { it.readBytes() }
                    decodeNewsBitmap(bytes)?.asImageBitmap()?.also { newsCachePut(url, it) }
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(160.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(TclColors.Line.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            TclLoading(size = 44.dp)
        }
    }
}

private fun decodeNewsBitmap(bytes: ByteArray): Bitmap? {
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    var longSide = maxOf(bounds.outWidth, bounds.outHeight)
    while (longSide / sample > NEWS_IMAGE_TARGET_PX) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

private fun taskTypeLabel(raw: String): String = when (raw) {
    "Mod", "mod" -> "模组"
    "modpack" -> "整合包"
    "resourcepack" -> "资源包"
    "shader" -> "光影包"
    "datapack" -> "数据包"
    else -> raw
}

private fun taskResourceLabel(raw: String): String = when (raw) {
    "Mod", "mod" -> "模组"
    "modpack" -> "整合包"
    "resourcepack" -> "资源包"
    "shader" -> "光影包"
    "datapack" -> "数据包"
    else -> raw
}

private fun taskStateLabel(raw: String): String = when (raw) {
    InstallManager.STATE_RUNNING, "running" -> "进行中"
    InstallManager.STATE_QUEUED, "queued" -> "排队中"
    InstallManager.STATE_DONE, "done" -> "已完成"
    InstallManager.STATE_FAILED, "failed" -> "失败"
    InstallManager.STATE_CANCELLED, "cancelled" -> "已取消"
    else -> raw
}