@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package top.tcraft.launcher.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import top.tcraft.launcher.BuildConfig
import top.tcraft.launcher.DownloadMonitor
import top.tcraft.launcher.EngineManager
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.InstanceFiles
import top.tcraft.launcher.InstancePaths
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.MiscService
import top.tcraft.launcher.NewsItem
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.AutoCascadeContent
import top.tcraft.launcher.ui.components.EmptyHint
import top.tcraft.launcher.ui.components.Tag
import kotlinx.coroutines.launch
import java.io.File
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.KVRow
import top.tcraft.launcher.ui.components.PageHeader
import top.tcraft.launcher.ui.components.SettingRow
import top.tcraft.launcher.ui.components.SideNavItem
import top.tcraft.launcher.ui.components.SidebarScaffold
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclCheckbox
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.TclColors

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
    if (standalone) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val narrow = maxWidth < 760.dp
            val edge = if (narrow) 16.dp else 28.dp
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = edge, end = edge, top = if (narrow) 16.dp else 25.dp, bottom = 28.dp)
            ) {
                AutoCascadeContent("tasks") { TasksContent(onToast) }
            }
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 760.dp
        val sideWidth = if (maxWidth < 560.dp) 138.dp else 160.dp
        val edge = if (narrow) 16.dp else 28.dp
        SidebarScaffold(sideWidth, sidebar = {
                Spacer(Modifier.height(12.dp))
                SideNavItem("关于", TclIcons.info, selected = section == "about", height = 36.dp) {
                    onSection("about")
                }
                SideNavItem("实用工具", TclIcons.wrench, selected = section == "tools", height = 36.dp) {
                    onSection("tools")
                }
                SideNavItem("中文引擎", TclIcons.languages, selected = section == "engine", height = 36.dp) {
                    onSection("engine")
                }
                SideNavItem("Minecraft 新闻", TclIcons.newspaper, selected = section == "news", height = 36.dp) {
                    onSection("news")
                }
                Spacer(Modifier.height(8.dp))
                SideNavItem("设置", TclIcons.settings, height = 36.dp, onClick = onOpenSettings)
            }) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(start = edge, end = edge, top = if (narrow) 16.dp else 25.dp, bottom = 28.dp)
            ) {
                when (section) {
                    "tasks" -> AutoCascadeContent(section) { TasksContent(onToast) }
                    "tools" -> AutoCascadeContent(section) { ToolsContent(showDialog, onToast, onSection, onOpenAccount) }
                    "engine" -> AutoCascadeContent(section) { EngineContent(onToast) }
                    "news" -> AutoCascadeContent(section) { NewsContent(onToast) }
                    else -> AutoCascadeContent(section) { AboutContent(showDialog, onToast) }
                }
            }
        }
    }
}

private fun openBrowser(
    context: android.content.Context,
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
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var updating by remember { mutableStateOf(false) }
    var updateText by remember { mutableStateOf("") }
    PageHeader("关于", "TCraft Launcher · 个人开发者 Damian2012")
    var legalOpen by remember { mutableStateOf(false) }
    GlassCard(title = "法律声明") {
        Row(
            Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clickNoRipple { legalOpen = !legalOpen },
            verticalAlignment = Alignment.CenterVertically
        ) {
            TclText(
                "NOT AN OFFICIAL MINECRAFT PRODUCT.",
                12.5f,
                TclColors.Text,
                FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
            TclText(if (legalOpen) "收起" else "展开", 11f, TclColors.Accent)
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = legalOpen,
            enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()
        ) {
            TclText(
                "非 MINECRAFT 官方产品。未经 MOJANG 或 MICROSOFT 批准，也不与 MOJANG 或 MICROSOFT 关联。\n\n" +
                    "TCraft Launcher（简称 TCL）由个人开发者 Damian2012 独立开发与维护，与 Mojang Studios、" +
                    "Microsoft、网易均无隶属、赞助、授权、合作或背书关系。\n\n" +
                    "本启动器不包含、不分发 Minecraft 游戏本体或任何游戏文件，不提供破解、盗版或绕过正版验证的功能。",
                11.5f,
                TclColors.TextSecondary,
                lineHeight = 17f
            )
        }
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(title = "法律与隐私") {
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
            "TCraft Launcher 是开源的 Minecraft 启动器，Android 版与桌面版共用同一套视觉与功能规划；" +
                "支持微软 / 离线 / Yggdrasil / 统一通行证登录、原版与镜像站下载、Terracotta 联机。",
            12f,
            TclColors.TextSecondary,
            lineHeight = 18f
        )
        Spacer(Modifier.height(10.dp))
        ButtonFlow {
            TclButton("加入 QQ 群", TclButtonType.Theme) {
                openBrowser(context, "https://qm.qq.com/q/UONlv4VgwE", onToast)
            }
            TclButton("开源地址", TclButtonType.Normal) {
                openBrowser(context, "https://github.com/Damianjiang/TCraft-Launcher", onToast)
            }
            TclButton(if (updating) "下载 ${updateText}" else "检查并安装更新", TclButtonType.Highlight) {
                if (updating) return@TclButton
                scope.launch {
                    updating = true
                    updateText = "检查中"
                    runCatching {
                        val release = MiscService.latestApk()
                            ?: throw IllegalStateException("最新 Release 没有 Android 安装包")
                        if (!MiscService.isNewer(release.version, BuildConfig.VERSION_NAME)) {
                            onToast("已是最新版本", "v${BuildConfig.VERSION_NAME}")
                            return@runCatching
                        }
                        updateText = "0%"
                        val file = MiscService.downloadApk(context, release) { progress ->
                            updateText = "$progress%"
                        }
                        if (!MiscService.installApk(context, file)) {
                            throw IllegalStateException("无法打开系统安装程序")
                        }
                        onToast("安装包已就绪", release.name)
                    }.onFailure {
                        onToast("更新失败", it.message ?: "无法获取 Android 安装包")
                    }
                    updating = false
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        TclText("当前构建：v${BuildConfig.VERSION_NAME}", 11.5f, TclColors.TextSecondary)
        Spacer(Modifier.height(6.dp))
        TclButton("查看更新日志", TclButtonType.Normal, Modifier.height(30.dp)) {
            scope.launch {
                val release = MiscService.latestApk()
                if (release == null) {
                    onToast("无法获取更新日志", "请检查网络或 GitHub 访问")
                } else {
                    showDialog(
                        TclDialog.Info(
                            "更新日志 · v${release.version}",
                            release.notes.ifBlank { "这个版本没有填写更新说明。" }
                        )
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(title = "运行环境") {
        val abis = Build.SUPPORTED_ABIS.take(2).joinToString(" / ")
        val maxMemoryMb = Runtime.getRuntime().maxMemory() / 1024 / 1024
        KVRow("系统", "Android ${Build.VERSION.RELEASE} · $abis", 72.dp)
        KVRow("内存上限", "$maxMemoryMb MB", 72.dp)
        KVRow("运行时", "Android Runtime", 72.dp)
        KVRow("启动器", "v${BuildConfig.VERSION_NAME}", 72.dp)
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(title = "参考与致谢") {
        TclText(
            "TCL 的功能规划与交互设计参考了社区启动器的通用做法，界面与代码均为独立编写。" +
                "图标来自 Lucide（ISC），联机能力来自 EasyTier，图形兼容层使用 MobileGlues（LGPL-2.1），在此一并致谢。",
            11.5f,
            TclColors.TextSecondary,
            lineHeight = 17f
        )
    }
}

@Composable
private fun ToolsContent(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onSection: (String) -> Unit,
    onOpenAccount: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val instance = InstanceStore.selected
    var cacheTick by remember { mutableIntStateOf(0) }
    val cacheMb = remember(cacheTick) { MiscService.cacheSize(context) / 1024 / 1024 }
    val gameDir = instance?.let { runCatching { InstancePaths.dataDir(it).absolutePath }.getOrNull() }?.ifBlank { null }

    PageHeader("实用工具", "文件、日志与维护操作直接作用于当前实例。")
    GlassCard(title = "文件与日志") {
        ButtonFlow {
            TclButton("打开游戏目录", TclButtonType.Normal) {
                if (gameDir != null) showDialog(TclDialog.FileBrowser("游戏目录", gameDir))
                else showDialog(TclDialog.Info("游戏目录", "当前实例还没有本地游戏目录。\n请先在下载页安装一个版本。"))
            }
            TclButton("打开日志目录", TclButtonType.Normal) {
                val dir = gameDir?.let { File(it, "logs") }
                if (dir != null && dir.isDirectory) showDialog(TclDialog.FileBrowser("日志目录", dir.absolutePath))
                else showDialog(TclDialog.Info("日志目录", "还没有日志。启动一次游戏后会生成 latest.log。"))
            }
            TclButton("导出日志", TclButtonType.Normal) {
                val file = gameDir?.let { File(it, "logs/latest.log") }
                if (file != null && InstanceFiles.share(context, file, "text/plain")) {
                    onToast("已打开分享", "latest.log")
                } else {
                    onToast("无法导出日志", "请先启动一次游戏")
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    GlassCard(title = "维护") {
        SettingRow("清理临时文件", "当前缓存 ${cacheMb} MB，删除下载缓存与临时解压目录") {
            TclButton("清理", TclButtonType.Normal) {
                val freed = MiscService.clearCache(context) / 1024 / 1024
                cacheTick++
                onToast("清理完成", "释放 $freed MB")
            }
        }
        SettingRow("清理游戏垃圾", "删除当前实例的崩溃报告与日志，不影响存档") {
            TclButton("清理", TclButtonType.Normal) {
                if (gameDir == null) {
                    onToast("没有可清理的内容", "当前实例还没有游戏目录")
                } else {
                    val root = File(gameDir)
                    val count = gameJunkCount(root)
                    showDialog(
                        TclDialog.Confirm(
                            "清理游戏垃圾",
                            "将删除崩溃报告与日志文件，共 $count 个。存档、配置与 Mod 不会被删除。",
                            "清理",
                            true
                        ) {
                            val removed = clearGameJunk(root)
                            onToast("已清理垃圾", "删除了 $removed 个文件")
                        }
                    )
                }
            }
        }
        SettingRow("检查启动器更新", "从 GitHub Releases 读取最新版本") {
            TclButton("检查", TclButtonType.Highlight) {
                scope.launch {
                    val release = MiscService.latestRelease()
                    if (release == null) {
                        onToast("检查失败", "无法连接 GitHub")
                    } else if (!MiscService.isNewer(release.first, BuildConfig.VERSION_NAME)) {
                        onToast("已是最新版本", "v${release.first}")
                    } else {
                        onToast("发现新版本", "v${release.first}")
                        MiscService.openUrl(context, release.second)
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    GlassCard(title = "快捷入口") {
        ButtonFlow {
            TclButton("皮肤管理", TclButtonType.Normal) {
                onOpenAccount()
            }
            TclButton("任务中心", TclButtonType.Normal) {
                onSection("tasks")
            }
            TclButton("今日人品", TclButtonType.Normal) {
                showLuck(showDialog)
            }
        }
    }
}

private fun gameJunkDirs(root: File): List<File> =
    listOf(File(root, "crash-reports"), File(root, "logs"))

private fun gameJunkCount(root: File): Int = gameJunkDirs(root).sumOf { dir ->
    if (dir.isDirectory) dir.walkTopDown().count { it.isFile } else 0
}

private fun clearGameJunk(root: File): Int {
    var removed = 0
    for (dir in gameJunkDirs(root)) {
        if (!dir.isDirectory) continue
        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                removed += child.walkTopDown().count { it.isFile }
                child.deleteRecursively()
            } else if (child.delete()) {
                removed++
            }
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
        "今日人品：$value 分！\n评价：${luckRating(value)}"
    } else {
        "今日人品：$value 分。\n评价：${luckRating(value)}"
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
private fun EngineContent(onToast: (String, String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dir = EngineManager.dir(context)
    var version by remember { mutableIntStateOf(EngineManager.installedVersion(context)) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val installed = version > 0
    PageHeader("中文引擎", "为游戏内物品、方块与提示提供中文名称。")
    GlassCard(title = "状态") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(6.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (installed) TclColors.Green else TclColors.TextTertiary)
            )
            Spacer(Modifier.width(6.dp))
            TclText(
                when {
                    busy -> status.ifBlank { "正在更新…" }
                    installed -> "已安装 v$version"
                    else -> "未安装"
                },
                12.5f,
                if (installed) TclColors.Green else TclColors.TextTertiary,
                FontWeight.SemiBold
            )
            Spacer(Modifier.weight(1f))
            TclText(if (installed) "${dir.listFiles()?.count { it.isFile } ?: 0} 个文件" else "", 11.5f, TclColors.TextTertiary)
        }
        Spacer(Modifier.height(4.dp))
        KVRow("词库目录", dir.absolutePath, 64.dp)
        KVRow("跟随启动器检查", if (LauncherPrefs.settingBool("ChineseEngineAutoCheck", true)) "开启" else "关闭", 84.dp)
        Spacer(Modifier.height(6.dp))
        ButtonFlow {
            TclButton(if (busy) "处理中…" else if (installed) "检查更新" else "下载引擎", TclButtonType.Highlight) {
                if (busy) return@TclButton
                busy = true
                status = "正在读取引擎信息"
                scope.launch {
                    val result = runCatching { EngineManager.update(context) { status = it } }
                    busy = false
                    version = EngineManager.installedVersion(context)
                    result.onSuccess { onToast("中文引擎已更新", "v$it") }
                        .onFailure { onToast("引擎更新失败", it.message ?: "请检查网络") }
                }
            }
            TclButton("重新安装", TclButtonType.Normal) {
                if (busy) return@TclButton
                busy = true
                status = "正在重新安装"
                scope.launch {
                    EngineManager.dataFile(context).delete()
                    File(dir, "version.txt").delete()
                    val result = runCatching { EngineManager.update(context) { status = it } }
                    busy = false
                    version = EngineManager.installedVersion(context)
                    result.onSuccess { onToast("中文引擎已重装", "v$it") }
                        .onFailure { onToast("引擎安装失败", it.message ?: "请检查网络") }
                }
            }
            TclCheckbox(LauncherPrefs.settingBool("ChineseEngineAutoCheck", true), "跟随启动器自动检查") { checked ->
                LauncherPrefs.setSetting("ChineseEngineAutoCheck", checked)
            }
        }
    }
}

@Composable
private fun TasksContent(onToast: (String, String) -> Unit) {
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
    val runningGame = top.tcraft.launcher.GameLauncher.runningInstance
    PageHeader("任务", "安装任务按顺序执行，可以同时排队多个版本；游戏运行状态也集中在这里。")
    GlassCard(title = if (InstallManager.running) "安装队列 · 进行中" else "安装队列") {
        if (tasks.isEmpty()) {
            TclText("暂无安装任务。", 12f, TclColors.TextSecondary)
        } else {
            tasks.forEachIndexed { index, task ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        TclText(
                            "${task.version.id} · ${task.type}" +
                                (task.loaderVersion?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""),
                            12.5f,
                            TclColors.Text,
                            FontWeight.SemiBold,
                            maxLines = 1
                        )
                        TclText(
                            when (task.state) {
                                InstallManager.STATE_RUNNING ->
                                    "${task.status}（${(task.progress * 100).toInt()}%）"
                                InstallManager.STATE_QUEUED -> "排队中 · 前面还有 ${tasks.take(index).count { !it.finished }} 个任务"
                                InstallManager.STATE_DONE -> task.result?.message ?: "安装完成"
                                InstallManager.STATE_FAILED -> task.result?.message ?: "安装失败"
                                else -> "已取消"
                            },
                            11f,
                            when (task.state) {
                                InstallManager.STATE_DONE -> TclColors.Green
                                InstallManager.STATE_FAILED -> TclColors.RedDark
                                else -> TclColors.TextSecondary
                            },
                            lineHeight = 15f,
                            maxLines = 2
                        )
                    }
                    if (!task.finished) {
                        TclButton("取消", TclButtonType.Normal, Modifier.height(28.dp)) {
                            InstallManager.cancel(task.id)
                        }
                    } else {
                        Tag(task.state, if (task.state == InstallManager.STATE_DONE) TclColors.Green else TclColors.TextTertiary)
                    }
                }
                if (task.state == InstallManager.STATE_RUNNING) {
                    Spacer(Modifier.height(5.dp))
                    TclProgress(task.progress, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    Row {
                        TclText(
                            "已下载 ${DownloadMonitor.formatBytes(stats.bytes)} · 文件 ${stats.filesDone}/${stats.filesTotal}",
                            10.5f,
                            TclColors.TextTertiary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        TclText("${DownloadMonitor.formatBytes(stats.speed)}/秒", 10.5f, TclColors.TextTertiary)
                    }
                }
                if (index != tasks.lastIndex) {
                    Spacer(Modifier.height(8.dp))
                    DividerLine()
                    Spacer(Modifier.height(8.dp))
                }
            }
            if (tasks.any { !it.finished } || tasks.any { it.finished }) {
                Spacer(Modifier.height(10.dp))
                ButtonFlow {
                    if (tasks.any { !it.finished }) {
                        TclButton(if (InstallManager.running) "取消全部任务" else "清空排队", TclButtonType.Normal) {
                            InstallManager.cancelAll()
                        }
                    }
                    if (tasks.any { it.finished }) {
                        TclButton("清除已结束", TclButtonType.Normal) {
                            InstallManager.clearFinished()
                        }
                    }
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
    GlassCard(title = "最新") {
        when {
            loading -> TclText("正在加载新闻…", 12f, TclColors.TextSecondary)
            error != null -> {
                TclText("加载失败：$error", 12f, TclColors.RedDark)
                Spacer(Modifier.height(6.dp))
                TclButton("重试", TclButtonType.Theme, Modifier.height(28.dp)) { reload++ }
            }
            news.isEmpty() -> EmptyHint("暂时没有新闻")
            else -> news.take(12).forEachIndexed { index, item ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickNoRipple {
                            if (!MiscService.openUrl(context, item.link)) onToast("无法打开", item.link)
                        }
                        .padding(vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TclText(item.title, 12.5f, TclColors.Text, FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 2)
                        Spacer(Modifier.width(6.dp))
                        TclText(item.date, 10.5f, TclColors.TextTertiary)
                    }
                    if (item.summary.isNotBlank()) {
                        TclText(item.summary, 11f, TclColors.TextSecondary, lineHeight = 15f, maxLines = 2)
                    }
                }
                if (index != news.take(12).lastIndex) DividerLine()
            }
        }
    }
}
