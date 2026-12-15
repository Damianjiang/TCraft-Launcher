package top.tcraft.launcher.ui.pages

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.CurseForgeService
import top.tcraft.launcher.DownloadMonitor
import top.tcraft.launcher.EngineManager
import top.tcraft.launcher.ExtraLoaderService
import top.tcraft.launcher.FavoriteStore
import top.tcraft.launcher.ForgeInstaller
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.R
import top.tcraft.launcher.ModrinthProject
import top.tcraft.launcher.ModrinthService
import top.tcraft.launcher.RemoteVersion
import top.tcraft.launcher.VersionRepository
import top.tcraft.launcher.model.ResourceCatalog
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.PageEnterBlock
import top.tcraft.launcher.ui.components.RemoteIcon
import top.tcraft.launcher.ui.components.SearchField
import top.tcraft.launcher.ui.components.SideNavItem
import top.tcraft.launcher.ui.components.SidebarLabel
import top.tcraft.launcher.ui.components.SidebarScaffold
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclDropdown
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclInputField
import top.tcraft.launcher.ui.components.TclLoadCard
import top.tcraft.launcher.ui.components.TclPic
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.formatDownloads
import top.tcraft.launcher.ui.components.tclPress
import top.tcraft.launcher.ui.theme.BackOut2
import top.tcraft.launcher.ui.theme.FluentIn2
import top.tcraft.launcher.ui.theme.FluentOut2
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration

@Composable
fun DownloadPage(
    category: String,
    onCategory: (String) -> Unit,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    var detailProject by remember { mutableStateOf<ModrinthProject?>(null) }
    var detailCategory by remember { mutableStateOf(category) }
    var installVersion by remember { mutableStateOf<RemoteVersion?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val pageScroll = rememberScrollState()
    val context = LocalContext.current
    val engineScope = rememberCoroutineScope()
    var enginePrompt by remember { mutableStateOf<EnginePrompt?>(null) }
    var engineCancelled by remember { mutableStateOf(false) }

    fun loadEngineOffer() {
        engineCancelled = false
        enginePrompt = EnginePrompt.Loading
        engineScope.launch {
            val result = runCatching { EngineManager.latestManifest() }
            if (engineCancelled) return@launch
            enginePrompt = result.fold(
                { EnginePrompt.Offer(it, false) },
                { EnginePrompt.Failed(null, false, it.message ?: "网络错误") }
            )
        }
    }

    fun startEngineDownload(manifest: EngineManager.Manifest, update: Boolean) {
        engineCancelled = false
        enginePrompt = EnginePrompt.Downloading(manifest, update, 0f, "正在测速引擎源…")
        engineScope.launch {
            val result = runCatching {
                EngineManager.update(
                    context,
                    onProgress = { progress ->
                        val current = enginePrompt
                        if (current is EnginePrompt.Downloading) {
                            val totalKb = (current.manifest.size + 1023) / 1024
                            val readKb = (current.manifest.size * progress).toLong() / 1024
                            enginePrompt = current.copy(
                                progress = progress,
                                status = if (progress > 0f) "$readKb / $totalKb KB" else current.status
                            )
                        }
                    }
                ) { status ->
                    val current = enginePrompt
                    if (current is EnginePrompt.Downloading) {
                        val text = when {
                            status.contains("读取引擎信息") -> "正在测速引擎源…"
                            status.contains("正在下载引擎") -> "正在下载引擎…"
                            else -> status
                        }
                        enginePrompt = current.copy(status = text)
                    }
                }
            }
            result.onSuccess { version ->
                enginePrompt = null
                onToast("中文引擎已就绪", "正在后台建立词库索引…")
                EngineManager.warmUp(context)
                onToast(
                    "中文引擎已加载",
                    "v$version · ${EngineManager.termCount(context)} 个词条 · ${EngineManager.projectCount(context)} 个项目"
                )
            }.onFailure {
                if (engineCancelled) return@onFailure
                val current = enginePrompt
                if (current is EnginePrompt.Downloading) {
                    enginePrompt = EnginePrompt.Failed(manifest, update, it.message ?: "下载失败")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (Lang.activeMode() == 1) return@LaunchedEffect
        if (!EngineManager.installed(context)) {
            // Match desktop promptIfMissing: prompt Chinese-locale users when the engine is absent.
            if (!EngineManager.promptShown) {
                EngineManager.promptShown = true
                loadEngineOffer()
            }
        } else {
            // Match desktop checkSilently: only prompt when a newer engine is published.
            val update = runCatching { EngineManager.autoCheck(context) }.getOrNull()
            if (update != null) enginePrompt = EnginePrompt.Offer(update, true)
        }
    }
    LaunchedEffect(category) {
        detailProject = null
        installVersion = null
        detailCategory = category
    }
    BackHandler(enabled = installVersion != null) { installVersion = null }
    LaunchedEffect(detailProject) { pageScroll.scrollTo(0) }
    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val sideWidth = if (maxWidth < 640.dp) 240.dp else 160.dp
            val edge = if (maxWidth < 640.dp) 14.dp else 25.dp
            SidebarScaffold(
                sideWidth,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
                compactLabel = "下载分类",
                sidebar = {
                    SideNavItem(
                        Lang.translate("原版游戏"),
                        TclIcons.box,
                        selected = category == "原版游戏",
                        height = 34.dp,
                        trailing = {
                            SidebarRefresh {
                                if (category != "原版游戏") onCategory("原版游戏")
                                refreshKey++
                            }
                        }
                    ) {
                        onCategory("原版游戏")
                    }
                    SidebarLabel(
                        Lang.translate("社区资源"),
                        modifier = Modifier.padding(start = 13.dp, top = 16.dp, bottom = 4.dp)
                    )
                    ResourceCatalog.categories.forEach { cat ->
                        val icon = when (cat) {
                            "Mod" -> TclIcons.puzzle
                            "整合包" -> TclIcons.packageIcon
                            "数据包" -> TclIcons.file_box
                            "资源包" -> TclIcons.image
                            "光影包" -> TclIcons.sun
                            "世界" -> TclIcons.earth
                            else -> TclIcons.heart
                        }
                        SideNavItem(
                            Lang.translate(cat),
                            icon,
                            selected = category == cat,
                            height = 34.dp,
                            trailing = {
                                SidebarRefresh {
                                    if (category != cat) onCategory(cat)
                                    refreshKey++
                                }
                            }
                        ) {
                            onCategory(cat)
                        }
                    }
                }
            ) {
                PageEnterBlock(0, Modifier.weight(1f).fillMaxHeight()) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(pageScroll)
                            .padding(start = edge, end = edge, top = 22.dp, bottom = 24.dp)
                    ) {
                        val project = detailProject
                        if (project != null) {
                            ResourceDetailPage(
                                project = project,
                                category = detailCategory,
                                onBack = { detailProject = null },
                                showDialog = showDialog,
                                onToast = onToast
                            )
                        } else if (category == "原版游戏") {
                            val selectedVersion = installVersion
                            if (selectedVersion != null) {
                                VersionInstallPage(
                                    version = selectedVersion,
                                    onBack = { installVersion = null },
                                    showDialog = showDialog,
                                    onToast = onToast
                                )
                            } else {
                                VanillaContent(refreshKey) { installVersion = it }
                            }
                        } else {
                            ResourceContent(category, refreshKey, showDialog, onToast) { item, type ->
                                detailProject = item
                                detailCategory = type
                            }
                        }
                    }
                }
            }
        }
    }
    enginePrompt?.let { prompt ->
        EnginePromptDialog(
            state = prompt,
            installedVersion = EngineManager.installedVersion(context),
            onDownload = { manifest, update -> startEngineDownload(manifest, update) },
            onRetry = { manifest, update ->
                if (manifest != null) startEngineDownload(manifest, update) else loadEngineOffer()
            },
            onDismiss = {
                val downloading = prompt is EnginePrompt.Downloading
                if (downloading) EngineManager.cancelDownload()
                if (prompt == EnginePrompt.Loading) engineCancelled = true
                enginePrompt = null
            }
        )
    }
}

@Composable
private fun VanillaContent(
    refreshKey: Int = 0,
    onSelectInstall: (RemoteVersion) -> Unit
) {
    var versions by remember { mutableStateOf(VersionRepository.cachedVersions().orEmpty()) }
    var loading by remember { mutableStateOf(versions.isEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(reload, refreshKey) {
        if (reload == 0 && refreshKey == 0 && versions.isNotEmpty()) return@LaunchedEffect
        loading = versions.isEmpty()
        error = null
        runCatching { VersionRepository.loadVersions(force = reload > 0 || refreshKey > 0) }
            .onSuccess { versions = it }
            .onFailure { if (it !is kotlinx.coroutines.CancellationException) error = it.message ?: Lang.translate("网络请求失败") }
        loading = false
    }

    if (loading) {
        TclLoadCard(Lang.translate("正在获取 Minecraft 版本列表"), Lang.translate("连接 Mojang…"))
        return
    }
    if (error != null) {
        GlassCard(title = Lang.translate("版本列表")) {
            TclText(Lang.translate("获取失败") + "：" + error, 12f, TclColors.RedDark, lineHeight = 18f)
            Spacer(Modifier.height(8.dp))
            TclButton(Lang.translate("重试"), TclButtonType.Normal, Modifier.height(28.dp)) { reload++ }
        }
        return
    }

    val installed = InstanceStore.instances.map { it.version }.toSet()
    val latestRelease = versions.firstOrNull { it.group == "正式版" }
    val latestSnapshot = versions.firstOrNull { it.group == "预览版" }
    GlassCard(
        title = Lang.translate("最新版本"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp)
    ) {
        latestRelease?.let { version ->
            val lore = Lang.translate("最新正式版，发布于 ") + VersionRepository.formatTime(version.releaseTime)
            VersionRow(version, lore = lore, highlighted = true, installed = version.id in installed) { onSelectInstall(version) }
        }
        latestSnapshot?.let { version ->
            val lore = Lang.translate("最新预览版，发布于 ") + VersionRepository.formatTime(version.releaseTime)
            VersionRow(version, lore = lore, highlighted = true, installed = version.id in installed) { onSelectInstall(version) }
        }
    }
    Spacer(Modifier.height(15.dp))
    VersionGroup(
        Lang.translate("正式版"),
        versions.filter { it.group == "正式版" },
        initiallyOpen = false,
        installed = installed,
        onDownload = onSelectInstall
    )
    Spacer(Modifier.height(15.dp))
    VersionGroup(
        Lang.translate("预览版"),
        versions.filter { it.group == "预览版" },
        initiallyOpen = false,
        installed = installed,
        onDownload = onSelectInstall
    )
    Spacer(Modifier.height(15.dp))
    VersionGroup(
        Lang.translate("远古版"),
        versions.filter { it.group == "远古版" },
        initiallyOpen = false,
        installed = installed,
        onDownload = onSelectInstall
    )
    val aprilFools = versions.filter { it.group == "愚人节版" }
    if (aprilFools.isNotEmpty()) {
        Spacer(Modifier.height(15.dp))
        VersionGroup(
            Lang.translate("愚人节版"),
            aprilFools,
            initiallyOpen = false,
            installed = installed,
            onDownload = onSelectInstall
        )
    }
    Spacer(Modifier.height(8.dp))
}

private data class LoaderSpec(
    val type: String,
    val title: String,
    val manual: Boolean = false
)

// Order mirrors the desktop loader cards; only loaders the Android backend can install are listed.
private val loaderSpecs = listOf(
    LoaderSpec("原版", "原版"),
    LoaderSpec("Forge", "Forge"),
    LoaderSpec("NeoForge", "NeoForge"),
    LoaderSpec("Fabric", "Fabric"),
    LoaderSpec("LegacyFabric", "LegacyFabric"),
    LoaderSpec("Cleanroom", "Cleanroom（仅支持 1.12.2，点击下载安装器）", manual = true),
    LoaderSpec("LabyMod", "LabyMod（点击下载安装器）", manual = true),
    LoaderSpec("OptiFine", "OptiFine")
)

@Composable
private fun LoaderVersionRow(
    loaderVersion: String,
    chosen: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val background by animateColorAsState(
        targetValue = when {
            pressed -> TclColors.AccentPale2
            chosen -> TclColors.AccentPale2.copy(alpha = 0.30f)
            else -> Color.Transparent
        },
        animationSpec = tween(if (pressed) 120 else 180, easing = LinearEasing),
        label = "loaderRowPress"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .tclPress(pressed, 0.98f)
            .clip(RoundedCornerShape(5.dp))
            .background(background)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 4.dp)
            .height(40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclIcon(
            if (chosen) TclIcons.check else TclIcons.file_box,
            20.dp,
            if (chosen) TclColors.Green else TclColors.TextTertiary
        )
        Spacer(Modifier.width(9.dp))
        TclText(loaderVersion, 12.5f, TclColors.Text, maxLines = 1)
    }
}

@Composable
private fun VersionInstallPage(
    version: RemoteVersion,
    onBack: () -> Unit,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    var seenCompletedAt by remember { mutableStateOf(InstallManager.completedAt) }
    var instanceName by remember(version.id) { mutableStateOf(version.id) }
    var nameEdited by remember(version.id) { mutableStateOf(false) }
    LaunchedEffect(InstallManager.completedAt) {
        val at = InstallManager.completedAt
        if (at <= seenCompletedAt) return@LaunchedEffect
        seenCompletedAt = at
        InstallManager.lastResult?.let {
            if (!it.success) showDialog(TclDialog.Info(it.title, it.message))
            else onToast(it.title, it.message)
        }
    }
    GlassCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclIconButton(TclIcons.arrow_left, 30.dp, 16.dp, TclColors.TextSecondary) { onBack() }
            Spacer(Modifier.width(10.dp))
            TclPic(R.drawable.grass, 30.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                TclInputField(instanceName, Lang.translate("实例名称（必填）"), Modifier.fillMaxWidth()) {
                    nameEdited = true
                    instanceName = it
                }
                if (nameEdited && instanceName != version.id) {
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TclText(Lang.translate("原名称：") + version.id, 11f, TclColors.TextTertiary, maxLines = 1)
                        Spacer(Modifier.width(3.dp))
                        TclIconButton(TclIcons.rotate_ccw, 20.dp, 11.dp) {
                            nameEdited = false
                            instanceName = version.id
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    ActiveTaskCard(onToast = onToast)
    loaderSpecs.forEach { spec ->
        InstallLoaderCard(
            spec = spec,
            version = version,
            instanceName = instanceName,
            showDialog = showDialog,
            onToast = onToast
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ActiveTaskCard(onToast: (String, String) -> Unit) {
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
    val task = InstallManager.tasks.firstOrNull { !it.finished } ?: return
    val title = when {
        task.javaMajor > 0 -> "Java ${task.javaMajor} ${Lang.translate("运行时")}"
        task.isResource -> task.resourceProject?.title.orEmpty()
        else -> "${task.version.id} · ${task.type}" +
            (task.loaderVersion?.takeIf { it.isNotBlank() }?.let { " $it" } ?: "")
    }
    val stateText = when (task.state) {
        InstallManager.STATE_RUNNING -> "${task.status}（${(task.progress * 100).toInt()}%）"
        InstallManager.STATE_QUEUED -> Lang.translate("排队中")
        InstallManager.STATE_DONE -> task.result?.message ?: Lang.translate("安装完成")
        InstallManager.STATE_FAILED -> task.result?.message ?: Lang.translate("安装失败")
        else -> Lang.translate("已取消")
    }
    val stateColor = when (task.state) {
        InstallManager.STATE_DONE -> TclColors.Green
        InstallManager.STATE_FAILED -> TclColors.RedDark
        else -> TclColors.TextSecondary
    }
    val netLabel = when {
        stats.speed > 0L -> DownloadMonitor.formatSpeed(stats.speed) +
            (if (stats.connections > 0) " · ${stats.connections} " + Lang.translate("线程") else "")
        stats.bytes > 0L -> DownloadMonitor.formatBytes(stats.bytes)
        else -> Lang.translate("正在连接…")
    }
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclText(title, 14f, TclColors.Text, FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
            TclText(stateText, 11.5f, stateColor, maxLines = 1)
            Spacer(Modifier.width(8.dp))
            TclButton(Lang.translate("取消任务"), TclButtonType.Normal, Modifier.height(28.dp)) {
                InstallManager.cancel(task.id)
            }
        }
        Spacer(Modifier.height(6.dp))
        TclProgress(task.progress, Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclText(netLabel, 11f, TclColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 1)
        }
    }
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun InstallLoaderCard(
    spec: LoaderSpec,
    version: RemoteVersion,
    instanceName: String,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var expanded by remember(spec.type, version.id) { mutableStateOf(false) }
    var versions by remember(spec.type, version.id) { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember(spec.type, version.id) { mutableStateOf(false) }
    var downloading by remember(spec.type, version.id) { mutableStateOf(false) }
    var error by remember(spec.type, version.id) { mutableStateOf<String?>(null) }
    var page by remember(spec.type, version.id) { mutableIntStateOf(0) }
    var selected by remember(spec.type, version.id) { mutableStateOf<String?>(null) }
    var reload by remember(spec.type, version.id) { mutableIntStateOf(0) }

    LaunchedEffect(expanded, reload, spec.type, version.id) {
        if (!expanded || spec.type == "原版") return@LaunchedEffect
        loading = true
        error = null
        page = 0
        selected = null
        runCatching {
            if (spec.manual) {
                ExtraLoaderService.versions(spec.type, version.id)
            } else if (spec.type == "Forge" || spec.type == "NeoForge") {
                ForgeInstaller.loaderVersions(version.id, spec.type)
            } else {
                VersionRepository.loaderVersions(version, spec.type)
            }
        }.onSuccess {
            versions = it
            selected = it.firstOrNull()
        }.onFailure {
            if (it !is kotlinx.coroutines.CancellationException) {
                versions = emptyList()
                error = it.message ?: Lang.translate("无法获取版本列表")
            }
        }
        loading = false
    }

    fun install(loaderVersion: String?) {
        if (instanceName.isBlank()) {
            onToast(Lang.translate("请输入实例名称"), Lang.translate("实例名称不能为空"))
            return
        }
        if (InstanceStore.instances.any { it.name == instanceName.trim() }) {
            onToast(Lang.translate("实例名称已存在"), Lang.translate("换一个名称，或先删除同名实例"))
            return
        }
        val queued = InstallManager.running
        if (InstallManager.start(context, version, spec.type, loaderVersion, instanceName.trim())) {
            onToast(
                if (queued) Lang.translate("已加入任务队列") else Lang.translate("已开始安装"),
                "${spec.title} ${loaderVersion ?: ""}".trim()
            )
        } else {
            onToast(Lang.translate("已在任务队列"), Lang.translate("相同任务不会重复添加"))
        }
    }

    fun downloadManual(loaderVersion: String?) {
        val label = loaderVersion ?: return
        if (downloading) return
        downloading = true
        scope.launch {
            val result = runCatching {
                ExtraLoaderService.downloadInstaller(context, spec.type, version.id, label)
            }
            downloading = false
            result.onSuccess { file ->
                showDialog(
                    TclDialog.Info(
                        "${spec.title} ${Lang.translate("安装器已下载")}",
                        Lang.translate("文件：") + file.name + "\n\n" +
                            Lang.translate("安装器已保存到本机。按电脑版流程，使用对应安装器把 # 注入实例后即可启动。")
                            .replace("#", spec.title)
                    )
                )
            }.onFailure {
                onToast(Lang.translate("安装器下载失败"), it.message ?: Lang.translate("请检查网络后重试"))
            }
        }
    }

    val chevronRotation by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (expanded) 0f else -90f,
        animationSpec = tween(200),
        label = "loaderChevron"
    )
    GlassCard(
        title = spec.title,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TclText(
                    selected ?: Lang.translate("可以添加"),
                    11.5f,
                    if (selected != null) TclColors.Text else TclColors.TextTertiary,
                    maxLines = 1
                )
                if (selected != null) {
                    Spacer(Modifier.width(3.dp))
                    TclIconButton(TclIcons.x, 22.dp, 11.dp, TclColors.TextSecondary) {
                        selected = null
                    }
                }
                TclIcon(
                    TclIcons.chevron_down,
                    14.dp,
                    TclColors.TextSecondary,
                    modifier = Modifier.rotate(chevronRotation)
                )
            }
        },
        onHeaderClick = { expanded = !expanded }
    ) {
        androidx.compose.animation.AnimatedVisibility(
            visible = expanded,
            enter = androidx.compose.animation.expandVertically(tween(170)) +
                androidx.compose.animation.fadeIn(tween(140)),
            exit = androidx.compose.animation.shrinkVertically(tween(150)) +
                androidx.compose.animation.fadeOut(tween(100))
        ) {
            Column {
                Spacer(Modifier.height(8.dp))
                when {
                    spec.type == "原版" -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TclText(
                                Lang.translate("安装原版 #").replace("#", version.id),
                                10.5f,
                                TclColors.TextTertiary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1
                            )
                            TclButton(
                                if (InstallManager.running) Lang.translate("加入队列") else Lang.translate("安装"),
                                TclButtonType.Highlight,
                                Modifier.height(28.dp),
                                enabled = instanceName.isNotBlank()
                            ) {
                                install(null)
                            }
                        }
                    }
                    loading -> {
                        TclLoadCard(spec.title, Lang.translate("拉取版本清单…"))
                    }
                    error != null -> {
                        TclText(Lang.translate("获取失败") + "：" + error, 11f, TclColors.RedDark, lineHeight = 15f)
                        Spacer(Modifier.height(5.dp))
                        TclButton(Lang.translate("重试"), TclButtonType.Normal, Modifier.height(26.dp)) { reload++ }
                    }
                    versions.isEmpty() -> TclText(
                        Lang.translate("该 Minecraft 版本没有可用的 ") + spec.title + "。",
                        11f,
                        TclColors.TextTertiary
                    )
                    else -> {
                        val pageSize = 10
                        val pages = (versions.size + pageSize - 1) / pageSize
                        val safePage = page.coerceIn(0, (pages - 1).coerceAtLeast(0))
                        val visible = versions.drop(safePage * pageSize).take(pageSize)
                        visible.forEachIndexed { index, loaderVersion ->
                            LoaderVersionRow(loaderVersion, loaderVersion == selected) {
                                selected = loaderVersion
                            }
                            if (index != visible.lastIndex) DividerLine()
                        }
                        if (pages > 1) {
                            Spacer(Modifier.height(5.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TclIconButton(TclIcons.chevron_left, 26.dp, 13.dp, TclColors.TextSecondary) {
                                    if (safePage > 0) page = safePage - 1
                                }
                                Spacer(Modifier.width(8.dp))
                                TclText("${safePage + 1} / $pages", 11f, TclColors.AccentDark)
                                Spacer(Modifier.width(8.dp))
                                TclIconButton(TclIcons.chevron_right, 26.dp, 13.dp, TclColors.TextSecondary) {
                                    if (safePage < pages - 1) page = safePage + 1
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TclText(
                                selected?.let {
                                    Lang.translate("已选择 # #").replace("#", spec.title).replace("#", it)
                                } ?: Lang.translate("请选择一个 # 版本").replace("#", spec.title),
                                10.5f,
                                TclColors.TextTertiary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1
                            )
                            TclButton(
                                when {
                                    downloading -> Lang.translate("下载中…")
                                    spec.manual -> Lang.translate("下载安装器")
                                    InstallManager.running -> Lang.translate("加入队列")
                                    else -> Lang.translate("安装")
                                },
                                TclButtonType.Highlight,
                                Modifier.height(28.dp),
                                enabled = if (spec.manual) !downloading && selected != null
                                else instanceName.isNotBlank() && selected != null
                            ) {
                                if (spec.manual) downloadManual(selected) else install(selected)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionGroup(
    title: String,
    versions: List<RemoteVersion>,
    initiallyOpen: Boolean,
    installed: Set<String>,
    onDownload: (RemoteVersion) -> Unit
) {
    if (versions.isEmpty()) return
    var open by remember { mutableStateOf(initiallyOpen) }
    var page by remember(title) { mutableIntStateOf(0) }
    val pageSize = 12
    val pages = (versions.size + pageSize - 1) / pageSize
    val safePage = page.coerceIn(0, (pages - 1).coerceAtLeast(0))
    val visible = versions.drop(safePage * pageSize).take(pageSize)
    val rotation by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (open) 0f else -90f,
        animationSpec = tween(200),
        label = "groupChevron"
    )
    val headerInteraction = remember { MutableInteractionSource() }
    val headerPressed by headerInteraction.collectIsPressedAsState()
    val headerBg by animateColorAsState(
        targetValue = if (headerPressed) TclColors.AccentPale2 else Color.Transparent,
        animationSpec = tween(if (headerPressed) 120 else 180, easing = LinearEasing),
        label = "groupPress"
    )
    GlassCard {
        Row(
            Modifier
                .fillMaxWidth()
                .height(36.dp)
                .tclPress(headerPressed, 0.98f)
                .clip(RoundedCornerShape(4.dp))
                .background(headerBg)
                .clickable(interactionSource = headerInteraction, indication = null) { open = !open },
            verticalAlignment = Alignment.CenterVertically
        ) {
            TclText(title, 13f, TclColors.Text, FontWeight.Bold, modifier = Modifier.weight(1f))
            TclText("${versions.size} " + Lang.translate("个"), 10.5f, TclColors.TextTertiary)
            Spacer(Modifier.width(6.dp))
            TclIcon(
                TclIcons.chevron_down,
                14.dp,
                TclColors.TextSecondary,
                modifier = Modifier.rotate(rotation)
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = open,
            enter = androidx.compose.animation.expandVertically(tween(220)) +
                androidx.compose.animation.fadeIn(tween(160)),
            exit = androidx.compose.animation.shrinkVertically(tween(180)) +
                androidx.compose.animation.fadeOut(tween(120))
        ) {
            Column {
                Spacer(Modifier.height(2.dp))
                visible.forEach { version ->
                    VersionRow(version, highlighted = false, installed = version.id in installed) {
                        onDownload(version)
                    }
                }
                if (pages > 1) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TclIconButton(
                            TclIcons.chevron_left,
                            28.dp,
                            14.dp,
                            TclColors.TextSecondary
                        ) { if (page > 0) page-- }
                        Spacer(Modifier.width(10.dp))
                        TclText("${safePage + 1} / $pages", 12f, TclColors.AccentDark)
                        Spacer(Modifier.width(10.dp))
                        TclIconButton(
                            TclIcons.chevron_right,
                            28.dp,
                            14.dp,
                            TclColors.TextSecondary
                        ) { if (page < pages - 1) page++ }
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarRefresh(onClick: () -> Unit) {
    var turns by remember { mutableIntStateOf(0) }
    val rotation by androidx.compose.animation.core.animateFloatAsState(
        targetValue = turns * 360f,
        animationSpec = tween(520),
        label = "sidebarRefresh"
    )
    Box(Modifier.rotate(rotation)) {
        TclIconButton(TclIcons.refresh_cw, 22.dp, 13.dp, TclColors.TextTertiary) {
            turns++
            onClick()
        }
    }
}

@Composable
private fun VersionRow(
    version: RemoteVersion,
    highlighted: Boolean,
    installed: Boolean,
    lore: String? = null,
    onDownload: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rowBg by animateColorAsState(
        targetValue = if (pressed) TclColors.AccentPale2 else Color.Transparent,
        animationSpec = tween(
            if (pressed) 120 else 180,
            easing = LinearEasing
        ),
        label = "versionRowPress"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(if (highlighted) 44.dp else 42.dp)
            .tclPress(pressed, 0.98f)
            .clip(RoundedCornerShape(4.dp))
            .background(rowBg)
            .clickable(interactionSource = interaction, indication = null, onClick = onDownload),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclPic(
            if (version.snapshot) R.drawable.commandblock else R.drawable.grass,
            30.dp
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TclText(version.id, 14f, TclColors.Text, FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(TclColors.AccentPale2)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    TclText(
                        Lang.translate(version.group),
                        10.5f,
                        TclColors.AccentDark,
                        maxLines = 1
                    )
                }
            }
            TclText(
                lore ?: VersionRepository.formatTime(version.releaseTime),
                11.5f,
                TclColors.TextSecondary,
                lineHeight = 14f,
                maxLines = 1
            )
        }
        if (installed) {
            TclIcon(TclIcons.check, 15.dp, TclColors.Green, modifier = Modifier.padding(horizontal = 6.dp))
        }
        TclIconButton(TclIcons.download, 28.dp, 15.dp, TclColors.TextSecondary, onClick = onDownload)
    }
}

@Composable
private fun ResourceContent(
    category: String,
    refreshKey: Int = 0,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenDetail: (ModrinthProject, String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<ModrinthProject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var warning by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var page by remember(category) { mutableIntStateOf(0) }
    var hasMore by remember(category) { mutableStateOf(false) }
    var versionFilter by remember(category) { mutableStateOf("全部") }
    var loaderFilter by remember(category) { mutableStateOf("任意 Mod 加载器") }
    var tagFilter by remember(category) { mutableStateOf("全部") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val engineInstalled = EngineManager.installed(context)
    var engineReady by remember(engineInstalled) { mutableStateOf(false) }
    LaunchedEffect(engineInstalled) {
        if (engineInstalled) {
            EngineManager.warmUp(context)
            engineReady = true
        }
    }
    val isFavorites = category == "收藏夹"
    val favoriteCategory = remember(FavoriteStore.items) {
        FavoriteStore.items.associate { it.id to it.category }
    }
    var source by remember(category) {
        mutableStateOf(defaultResourceSource(category))
    }
    val currentVersion = InstanceStore.selected?.version?.substringBefore("-").orEmpty()
    val versionOptions = remember(currentVersion) {
        (
            listOf(Lang.translate("全部 (也可自行输入)")) +
                listOfNotNull(currentVersion.takeIf { it.isNotBlank() }) +
                listOf("26.2", "26.1", "1.21.11", "1.21.8", "1.21.4", "1.21.1", "1.20.1", "1.19.2", "1.18.2", "1.16.5", "1.12.2", "1.7.10")
        ).distinct()
    }
    val loaderOptions = listOf("任意 Mod 加载器", "Forge", "NeoForge", "Fabric", "LiteLoader")
    val tagOptions = if (category == "Mod") modTagOptions else listOf(ResourceTag("全部", 0, ""))
    val pageSize = 20
    val localPackImporter = rememberLocalPackImporter(showDialog, onToast)
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        localPackImporter(uri)
    }

    fun reloadFromFirstPage() {
        page = 0
        reload++
    }

    LaunchedEffect(category, query, page, reload, refreshKey, FavoriteStore.items) {
        if (!isFavorites) return@LaunchedEffect
        loading = true
        error = null
        val sourceItems = FavoriteStore.items.map { it.toProject() }
        val filtered = if (query.isBlank()) sourceItems else sourceItems.filter {
            it.title.contains(query, true) || it.description.contains(query, true)
        }
        items = filtered.drop(page * pageSize).take(pageSize)
        hasMore = filtered.size > (page + 1) * pageSize
        loading = false
    }

    LaunchedEffect(category, query, page, reload, refreshKey, source, versionFilter, loaderFilter, tagFilter) {
        if (isFavorites) return@LaunchedEffect
        loading = true
        error = null
        warning = null
        val offset = page * pageSize
        val selectedTag = tagOptions.firstOrNull { it.label == tagFilter } ?: tagOptions.first()
        val loader = if (category == "Mod" && loaderFilter != "任意 Mod 加载器") loaderFilter.lowercase() else ""
        val gameVersion = versionFilter.takeIf { it != Lang.translate("全部 (也可自行输入)") && it != "全部" }.orEmpty()
        val collected = ArrayList<ModrinthProject>()
        val failures = ArrayList<String>()
        var attempted = 0
        withContext(Dispatchers.IO) {
            if (source != "curseforge") {
                attempted++
                runCatching {
                    ModrinthService.search(
                        category, query, gameVersion, loader, selectedTag.modrinthSlug, offset, pageSize
                    )
                }.onSuccess { collected.addAll(it) }.onFailure {
                    if (it !is kotlinx.coroutines.CancellationException) failures.add("Modrinth")
                }
            }
            if (source != "modrinth") {
                attempted++
                runCatching {
                    CurseForgeService.search(
                        category, query, gameVersion, loader, selectedTag.curseForgeId, offset, pageSize
                    )
                }.onSuccess { collected.addAll(it) }.onFailure {
                    if (it !is kotlinx.coroutines.CancellationException) failures.add("CurseForge")
                }
            }
        }
        if (collected.isEmpty() && attempted > 0 && failures.size >= attempted) {
            error = Lang.translate("无法连接资源站，请检查网络后重试")
        } else {
            items = collected.sortedByDescending { it.downloads }
            hasMore = collected.size >= pageSize
            if (failures.isNotEmpty()) {
                warning = Lang.translate("# 暂时不可用，已显示其余来源的结果")
                    .replace("#", failures.joinToString("、"))
            }
        }
        loading = false
    }

    GlassCard(title = if (isFavorites) Lang.translate("资源收藏夹") else Lang.translate("搜索 #").replace("#", category)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TclText(Lang.translate("名称"), 11.5f, TclColors.TextSecondary)
            Spacer(Modifier.width(8.dp))
            SearchField(query, Lang.translate("搜索 #").replace("#", category), Modifier.weight(1f), height = 40.dp) {
                query = it
                reloadFromFirstPage()
            }
        }
        if (!isFavorites) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TclText(Lang.translate("来源"), 11.5f, TclColors.TextSecondary)
                val sources = if (category == "世界") {
                    listOf("curseforge" to "CurseForge")
                } else {
                    listOf("all" to "全部", "curseforge" to "CurseForge", "modrinth" to "Modrinth")
                }
                TclDropdown(
                    sources.map { it.second },
                    sources.indexOfFirst { it.first == source }.coerceAtLeast(0),
                    width = 104.dp
                ) { index ->
                    source = sources.getOrNull(index)?.first ?: source
                    reloadFromFirstPage()
                }
                Spacer(Modifier.weight(1f))
                TclText(Lang.translate("版本"), 11.5f, TclColors.TextSecondary)
                TclDropdown(
                    versionOptions + Lang.translate("自定义版本…"),
                    versionOptions.indexOf(versionFilter).let { if (it < 0) versionOptions.size else it },
                    width = 104.dp
                ) { index ->
                    if (index == versionOptions.size) {
                        showDialog(
                            TclDialog.Input(
                                Lang.translate("自定义游戏版本"),
                                Lang.translate("例如 1.21.8 或 24w14a"),
                                versionFilter
                            ) { value ->
                                val custom = value.trim()
                                if (custom.isNotEmpty()) {
                                    versionFilter = custom
                                    reloadFromFirstPage()
                                }
                            }
                        )
                    } else {
                        versionFilter = versionOptions.getOrElse(index) { "全部" }
                        reloadFromFirstPage()
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (category == "Mod") {
                    TclText(Lang.translate("加载器"), 11.5f, TclColors.TextSecondary)
                    TclDropdown(
                        loaderOptions,
                        loaderOptions.indexOf(loaderFilter).coerceAtLeast(0),
                        width = 104.dp
                    ) {
                        loaderFilter = loaderOptions.getOrElse(it) { "任意 Mod 加载器" }
                        reloadFromFirstPage()
                    }
                    Spacer(Modifier.weight(1f))
                }
                TclText(Lang.translate("类型"), 11.5f, TclColors.TextSecondary)
                TclDropdown(
                    tagOptions.map { it.label },
                    tagOptions.indexOfFirst { it.label == tagFilter }.coerceAtLeast(0),
                    width = 104.dp
                ) {
                    tagFilter = tagOptions.getOrElse(it) { tagOptions.first() }.label
                    reloadFromFirstPage()
                }
                if (category != "Mod") Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.widthIn(max = if (category == "整合包") 452.dp else 300.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TclButton(Lang.translate("搜索"), TclButtonType.Highlight, Modifier.weight(1f).height(32.dp)) { reloadFromFirstPage() }
                TclButton(Lang.translate("重置条件"), TclButtonType.Normal, Modifier.weight(1f).height(32.dp)) {
                    query = ""
                    versionFilter = Lang.translate("全部 (也可自行输入)")
                    loaderFilter = "任意 Mod 加载器"
                    tagFilter = "全部"
                    source = defaultResourceSource(category)
                    reloadFromFirstPage()
                }
                if (category == "整合包") {
                    TclButton(Lang.translate("安装已有整合包"), TclButtonType.Normal, Modifier.weight(1.15f).height(32.dp)) {
                        importPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                    }
                }
            }
            if (source == "curseforge" && LauncherPrefs.settingString("SystemCurseKey").isBlank()) {
                Spacer(Modifier.height(6.dp))
                TclText(Lang.translate("CurseForge 公共镜像"), 10.5f, TclColors.TextTertiary)
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    warning?.let {
        TclText(it, 10.5f, TclColors.TextTertiary, lineHeight = 15f)
        Spacer(Modifier.height(6.dp))
    }
    when {
        loading -> {
            TclLoadCard(
                Lang.translate("# 资源").replace("#", category),
                if (source == "curseforge") Lang.translate("正在读取 CurseForge…") else Lang.translate("正在读取 Modrinth…")
            )
        }
        error != null -> {
            GlassCard {
                TclText(Lang.translate("加载失败") + "：" + error, 12f, TclColors.RedDark, lineHeight = 18f)
                Spacer(Modifier.height(8.dp))
                TclButton(Lang.translate("重试"), TclButtonType.Theme, Modifier.height(28.dp)) { reload++ }
            }
        }
        else -> {
            val summary = if (query.isBlank()) {
                Lang.translate("# · 按下载量 · 第 # 页（本页 # 个）")
                    .replace("#", category).replace("#", "${page + 1}").replace("#", "${items.size}")
            } else {
                Lang.translate("「#」 · 第 # 页（本页 # 个）")
                    .replace("#", query).replace("#", "${page + 1}").replace("#", "${items.size}")
            }
            TclText(summary, 11f, TclColors.TextTertiary, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            GlassCard(title = Lang.translate("# 资源").replace("#", category)) {
                if (items.isEmpty()) {
                    if (!(isFavorites && query.isBlank())) {
                        TclText(Lang.translate("没有匹配的资源"), 11.5f, TclColors.TextTertiary)
                    }
                } else {
                    items.forEachIndexed { index, item ->
                        val type = if (isFavorites) {
                            favoriteCategory[item.id] ?: "Mod"
                        } else category
                        ResourceRow(
                            item = item,
                            icon = iconFor(type),
                            showZh = engineReady && engineInstalled
                        ) { onOpenDetail(item, type) }
                        if (index != items.lastIndex) DividerLine()
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TclIconButton(
                    TclIcons.chevron_left,
                    28.dp,
                    14.dp,
                    if (page > 0) TclColors.TextSecondary else TclColors.TextFaint
                ) {
                    if (page > 0) page--
                }
                Spacer(Modifier.width(10.dp))
                TclText("${page + 1}", 12f, TclColors.AccentDark)
                Spacer(Modifier.width(10.dp))
                TclIconButton(
                    TclIcons.chevron_right,
                    28.dp,
                    14.dp,
                    if (hasMore) TclColors.TextSecondary else TclColors.TextFaint
                ) {
                    if (hasMore) page++
                }
            }
            if (items.isEmpty() && isFavorites && query.isBlank() && page == 0) {
                Spacer(Modifier.height(10.dp))
                GlassCard {
                    TclIcon(TclIcons.heart, 38.dp, TclColors.TextTertiary, modifier = Modifier.align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(8.dp))
                    TclText(
                        Lang.translate("收藏夹是空的"),
                        18f,
                        TclColors.Text,
                        FontWeight.Bold,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    Spacer(Modifier.height(4.dp))
                    TclText(
                        Lang.translate("在资源详情页点击收藏，之后就能在这里快速找到。"),
                        12.5f,
                        TclColors.TextSecondary,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
}

private data class ResourceTag(val label: String, val curseForgeId: Int, val modrinthSlug: String)

private sealed interface EnginePrompt {
    data object Loading : EnginePrompt
    data class Offer(val manifest: EngineManager.Manifest, val update: Boolean) : EnginePrompt
    data class Downloading(
        val manifest: EngineManager.Manifest,
        val update: Boolean,
        val progress: Float,
        val status: String
    ) : EnginePrompt

    data class Failed(
        val manifest: EngineManager.Manifest?,
        val update: Boolean,
        val message: String
    ) : EnginePrompt
}

@Composable
private fun EnginePromptDialog(
    state: EnginePrompt,
    installedVersion: Int,
    onDownload: (EngineManager.Manifest, Boolean) -> Unit,
    onRetry: (EngineManager.Manifest?, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val manifest = when (state) {
        is EnginePrompt.Offer -> state.manifest
        is EnginePrompt.Downloading -> state.manifest
        is EnginePrompt.Failed -> state.manifest
        EnginePrompt.Loading -> null
    }
    val update = when (state) {
        is EnginePrompt.Offer -> state.update
        is EnginePrompt.Downloading -> state.update
        is EnginePrompt.Failed -> state.update
        EnginePrompt.Loading -> false
    }
    val title = when {
        state is EnginePrompt.Failed -> "中文搜索引擎"
        update -> "更新中文引擎"
        else -> "您使用的是中文"
    }
    val body = when (state) {
        EnginePrompt.Loading -> "正在读取引擎信息…"
        is EnginePrompt.Failed -> "无法获取引擎信息，请检查网络后重试。\n${state.message}"
        else -> {
            val size = manifest?.size ?: 0L
            val kb = (size + 1023) / 1024
            val prefix = if (update) "发现新版本 v${manifest?.version}，当前版本 v$installedVersion。\n" else ""
            prefix + "是否下载可用的中文引擎包？\n" +
                "下载页支持中文搜索 Mod、整合包与资源包。\n" +
                "引擎只保存在本地，不会写入游戏目录。（$kb KB）"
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

    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    fun dismissAnimated() {
        if (closing) return
        closing = true
        scope.launch {
            delay(animDuration(20, LauncherPrefs.animSpeed).toLong())
            launch {
                cardAlpha.animateTo(
                    0f,
                    tween(animDuration(80, LauncherPrefs.animSpeed), easing = LinearEasing)
                )
            }
            launch {
                cardY.animateTo(
                    20f,
                    tween(animDuration(150, LauncherPrefs.animSpeed), easing = FluentOut3)
                )
            }
            launch {
                cardRotate.animateTo(
                    6f,
                    tween(animDuration(150, LauncherPrefs.animSpeed), easing = FluentIn2)
                )
            }
            launch {
                mask.animateTo(
                    0f,
                    tween(
                        animDuration(200, LauncherPrefs.animSpeed),
                        delayMillis = animDuration(30, LauncherPrefs.animSpeed),
                        easing = LinearEasing
                    )
                )
            }
            delay(animDuration(230, LauncherPrefs.animSpeed).toLong())
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = { dismissAnimated() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = mask.value))
                .padding(22.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 430.dp)
                    .graphicsLayer {
                        alpha = cardAlpha.value
                        translationY = cardY.value * density
                        rotationZ = cardRotate.value
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    }
                    .shadow(
                        20.dp,
                        RoundedCornerShape(7.dp),
                        ambientColor = TclColors.Text.copy(alpha = 0.32f),
                        spotColor = TclColors.Text.copy(alpha = 0.32f)
                    )
                    .clip(RoundedCornerShape(7.dp))
                    .background(TclColors.DialogBg)
                    .padding(20.dp)
            ) {
                val titleColor = if (state is EnginePrompt.Failed) TclColors.RedDark else TclColors.AccentDark
                Column {
                    TclText(title, 20f, titleColor, FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(titleColor.copy(alpha = 0.85f))
                    )
                    Spacer(Modifier.height(12.dp))
                    TclText(body, 13f, TclColors.Text, lineHeight = 21f)
                    when (state) {
                        EnginePrompt.Loading -> {
                            Spacer(Modifier.height(12.dp))
                            EngineIndeterminateBar()
                            Spacer(Modifier.height(14.dp))
                        }
                        is EnginePrompt.Downloading -> {
                            Spacer(Modifier.height(12.dp))
                            TclProgress(state.progress)
                            Spacer(Modifier.height(6.dp))
                            TclText(state.status, 11f, TclColors.TextTertiary)
                            Spacer(Modifier.height(14.dp))
                        }
                        else -> Spacer(Modifier.height(16.dp))
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (state) {
                            EnginePrompt.Loading -> {
                                TclButton("以后再说", TclButtonType.Normal) { dismissAnimated() }
                            }
                            is EnginePrompt.Offer -> {
                                TclButton(if (update) "更新" else "下载引擎", TclButtonType.Highlight) {
                                    onDownload(state.manifest, state.update)
                                }
                                TclButton("以后再说", TclButtonType.Normal) { dismissAnimated() }
                            }
                            is EnginePrompt.Downloading -> {
                                TclButton(
                                    if (update) "更新" else "下载引擎",
                                    TclButtonType.Highlight,
                                    enabled = false
                                ) {}
                                TclButton("取消", TclButtonType.Normal) { dismissAnimated() }
                            }
                            is EnginePrompt.Failed -> {
                                TclButton("重试", TclButtonType.Highlight) {
                                    onRetry(state.manifest, state.update)
                                }
                                TclButton("关闭", TclButtonType.Normal) { dismissAnimated() }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineIndeterminateBar() {
    val transition = rememberInfiniteTransition()
    val fraction by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(TclColors.AccentPale2)
    ) {
        Box(
            Modifier
                .offset(x = maxWidth * fraction)
                .width(maxWidth * 0.35f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(TclColors.Accent)
        )
    }
}

private val modTagOptions = listOf(
    ResourceTag("全部", 0, ""),
    ResourceTag("世界元素", 406, "worldgen"),
    ResourceTag("生物群系", 407, ""),
    ResourceTag("维度", 410, ""),
    ResourceTag("矿物与资源", 408, ""),
    ResourceTag("天然结构", 409, ""),
    ResourceTag("科技", 412, "technology"),
    ResourceTag("管道与物流", 415, ""),
    ResourceTag("自动化", 4843, ""),
    ResourceTag("能源", 417, ""),
    ResourceTag("红石", 4558, ""),
    ResourceTag("食物与烹饪", 436, "food"),
    ResourceTag("农业", 416, ""),
    ResourceTag("游戏机制", 0, "game-mechanics"),
    ResourceTag("运输", 414, "transportation"),
    ResourceTag("仓储", 420, ""),
    ResourceTag("魔法", 419, "magic"),
    ResourceTag("冒险", 422, "adventure"),
    ResourceTag("装饰", 424, "decoration"),
    ResourceTag("生物", 411, "mobs"),
    ResourceTag("实用", 5191, "utility"),
    ResourceTag("装备与工具", 434, "equipment"),
    ResourceTag("创造模式", 9026, ""),
    ResourceTag("性能优化", 6814, "optimization"),
    ResourceTag("信息显示", 423, ""),
    ResourceTag("服务器", 435, "social"),
    ResourceTag("支持库", 421, "library")
)

private fun defaultResourceSource(category: String): String {
    if (category == "世界") return "curseforge"
    return when (LauncherPrefs.settingInt("SystemToolDownloadMod", 0)) {
        1 -> "curseforge"
        2 -> "modrinth"
        else -> "all"
    }
}

private fun iconFor(category: String): Int = when (category) {
    "Mod" -> R.drawable.commandblock
    "资源包" -> R.drawable.anvil
    "光影包" -> R.drawable.goldblock
    "世界" -> R.drawable.grass
    else -> R.drawable.grass
}

@Composable
private fun ResourceRow(
    item: ModrinthProject,
    icon: Int,
    showZh: Boolean = false,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val zhName = remember(item.slug, item.title, showZh) {
        if (showZh) EngineManager.zhName(context, item.slug, item.title) else ""
    }
    val title = zhName.ifBlank { item.title }
    val desc = if (zhName.isBlank()) {
        item.description.ifBlank { Lang.translate("下载量 #").replace("#", formatDownloads(item.downloads)) }
    } else {
        item.title + " · " + item.description
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rowBg by animateColorAsState(
        targetValue = if (pressed) TclColors.AccentPale2 else Color.Transparent,
        animationSpec = tween(if (pressed) 120 else 180, easing = LinearEasing),
        label = "resourceRowPress"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .tclPress(pressed, 0.98f)
            .clip(RoundedCornerShape(4.dp))
            .background(rowBg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(30.dp),
            contentAlignment = Alignment.Center
        ) {
            RemoteIcon(item.iconUrl, 30.dp, icon)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            TclText(title, 14f, TclColors.Text, FontWeight.SemiBold, maxLines = 1)
            TclText(
                desc,
                11.5f,
                TclColors.TextSecondary,
                maxLines = 1
            )
        }
        TclIcon(TclIcons.chevron_right, 14.dp, TclColors.TextTertiary)
    }
}
