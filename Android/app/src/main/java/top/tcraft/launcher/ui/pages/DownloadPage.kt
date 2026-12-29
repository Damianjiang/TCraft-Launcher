package top.tcraft.launcher.ui.pages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.CurseForgeService
import top.tcraft.launcher.EngineManager
import top.tcraft.launcher.ExtraLoaderService
import top.tcraft.launcher.InstanceName
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.LoaderInstallService
import top.tcraft.launcher.LoaderSelection
import top.tcraft.launcher.ModrinthProject
import top.tcraft.launcher.ModrinthService
import top.tcraft.launcher.R
import top.tcraft.launcher.RemoteVersion
import top.tcraft.launcher.ResourceDetailService
import top.tcraft.launcher.ResourceInfo
import top.tcraft.launcher.FavoriteStore
import top.tcraft.launcher.VersionRepository
import top.tcraft.launcher.model.ResourceCatalog
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.LocalCascadeCounter
import top.tcraft.launcher.ui.components.LocalInsidePageBlock
import top.tcraft.launcher.ui.components.PageEnterBlock
import top.tcraft.launcher.ui.components.PcFlowRow
import top.tcraft.launcher.ui.components.PcRawText
import top.tcraft.launcher.ui.components.RemoteIcon
import top.tcraft.launcher.ui.components.SideNavItem
import top.tcraft.launcher.ui.components.SidebarLabel
import top.tcraft.launcher.ui.components.SidebarScaffold
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclDropdown
import top.tcraft.launcher.ui.components.TclExpand
import top.tcraft.launcher.ui.components.TclHint
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclInputField
import top.tcraft.launcher.ui.components.TclListItem
import top.tcraft.launcher.ui.components.TclLoadCard
import top.tcraft.launcher.ui.components.TclPic
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.UiPager
import top.tcraft.launcher.ui.components.loaderIconRes
import top.tcraft.launcher.ui.components.tclPress
import top.tcraft.launcher.ui.theme.BackOut2
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.FluentOut5
import top.tcraft.launcher.ui.theme.FxEaseBoth
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.TclFonts
import top.tcraft.launcher.ui.theme.animDuration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val vanillaCategories = listOf("原版游戏")
private val groupOrder = listOf("正式版", "预览版", "远古版", "愚人节版")

private data class LoaderCardSpec(
    val key: String,
    val type: String,
    val title: String,
    val blockImg: String,
    val installerOnly: Boolean = false
)

private val loaderCardSpecs = listOf(
    LoaderCardSpec("Forge", "Forge", "Forge", "Anvil.png"),
    LoaderCardSpec("NeoForge", "NeoForge", "NeoForge", "NeoForge.png"),
    LoaderCardSpec("Fabric", "Fabric", "Fabric", "Fabric.png"),
    LoaderCardSpec("LegacyFabric", "LegacyFabric", "LegacyFabric", "Fabric.png"),
    LoaderCardSpec("Cleanroom", "Cleanroom", "Cleanroom（仅支持 1.12.2，点击下载安装器）", "Anvil.png", true),
    LoaderCardSpec("Fabric API", "Fabric API", "Fabric API", "Fabric.png"),
    LoaderCardSpec("OptiFine", "OptiFine", "OptiFine", "GrassPath.png"),
    LoaderCardSpec("OptiFabric", "OptiFabric", "OptiFabric", "OptiFabric.png"),
    LoaderCardSpec("LiteLoader", "LiteLoader", "LiteLoader", "Egg.png")
)

private fun isPrimaryLoaderKey(key: String): Boolean =
    key == "Forge" || key == "NeoForge" || key == "Fabric" || key == "LegacyFabric" || key == "LiteLoader"

@Composable
fun DownloadPage(
    category: String,
    onCategory: (String) -> Unit,
    onDrill: (String, (() -> Unit)?) -> Unit,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenResource: (ResourceInfo) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshKey by remember { mutableIntStateOf(0) }
    var inSelectPage by remember { mutableStateOf(false) }
    var selectVersion by remember { mutableStateOf<RemoteVersion?>(null) }
    var vanillaRendered by remember { mutableStateOf(true) }
    var selectRendered by remember { mutableStateOf(false) }
    var overlapForward by remember { mutableStateOf(true) }
    var overlapRunning by remember { mutableStateOf(false) }
    val overlapClock = remember { Animatable(0f) }
    var overlapJob by remember { mutableStateOf<Job?>(null) }
    var overlapSeq by remember { mutableIntStateOf(0) }
    val contentScroll = rememberScrollState()

    var startBtnVisible by remember { mutableStateOf(false) }
    var startRunning by remember { mutableStateOf(false) }
    val startClock = remember { Animatable(0f) }
    var startJob by remember { mutableStateOf<Job?>(null) }
    var startSeq by remember { mutableIntStateOf(0) }
    var startEnabled by remember { mutableStateOf(true) }
    var startAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun runSelectTransition(targetInSelect: Boolean, versionToSelect: RemoteVersion? = null) {
        overlapJob?.cancel()
        val seq = overlapSeq + 1
        overlapSeq = seq
        overlapForward = targetInSelect
        if (targetInSelect) {
            selectVersion = versionToSelect
            vanillaRendered = true
            selectRendered = true
            inSelectPage = true
        } else {
            vanillaRendered = true
            selectRendered = true
            inSelectPage = false
        }
        overlapRunning = true
        overlapJob = scope.launch {
            try {
                contentScroll.scrollTo(0)
                overlapClock.snapTo(0f)
                overlapClock.animateTo(1f, tween(260, easing = LinearEasing))
            } finally {
                if (seq == overlapSeq) {
                    overlapRunning = false
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        overlapClock.snapTo(0f)
                    }
                    if (targetInSelect) {
                        vanillaRendered = false
                    } else {
                        selectRendered = false
                        selectVersion = null
                    }
                }
            }
        }

        startJob?.cancel()
        val sSeq = startSeq + 1
        startSeq = sSeq
        if (targetInSelect) {
            startBtnVisible = true
            startRunning = true
            startJob = scope.launch {
                try {
                    startClock.snapTo(0f)
                    startClock.animateTo(1f, tween(330, easing = LinearEasing))
                } finally {
                    if (sSeq == startSeq) {
                        startRunning = false
                        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                            startClock.snapTo(0f)
                        }
                    }
                }
            }
        } else {
            startBtnVisible = false
            startRunning = false
            startJob = scope.launch {
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    startClock.snapTo(0f)
                }
            }
        }
    }

    fun enterSelect(v: RemoteVersion) {
        if (inSelectPage) return
        runSelectTransition(true, v)
    }

    fun exitSelect() {
        if (!inSelectPage) return
        runSelectTransition(false)
        onDrill("", null)
    }

    LaunchedEffect(category) {
        if (category != "原版游戏" && inSelectPage) {
            exitSelect()
        }
    }
    val selectActive = category == "原版游戏" && inSelectPage && selectVersion != null
    LaunchedEffect(selectActive, selectVersion?.id) {
        if (selectActive) {
            val v = selectVersion
            if (v != null) onDrill(v.id) { exitSelect() } else onDrill("", null)
        } else {
            onDrill("", null)
        }
    }

    var enginePrompt by remember { mutableStateOf<EnginePrompt?>(null) }
    var engineCancelled by remember { mutableStateOf(false) }

    fun loadEngineOffer() {
        engineCancelled = false
        enginePrompt = EnginePrompt.Loading
        scope.launch {
            val result = try {
                Result.success(EngineManager.latestManifest())
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(e)
            }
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
        scope.launch {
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
                if (it is kotlinx.coroutines.CancellationException) throw it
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
            if (!EngineManager.promptDismissed() && !EngineManager.promptShown) {
                EngineManager.promptShown = true
                loadEngineOffer()
            }
        } else if (LauncherPrefs.settingBool("AutoCheckZhEngine", true)) {
            val update = runCatching { EngineManager.autoCheck(context) }.getOrNull()
            if (update != null) enginePrompt = EnginePrompt.Offer(update, true)
        }
    }

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val sideWidth = if (Lang.activeMode() == 1) 190.dp else 160.dp
            SidebarScaffold(
                width = sideWidth,
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
                compactLabel = "下载分类",
                showSidebar = !(category == "原版游戏" && inSelectPage),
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
                                onToast(Lang.translate("正在刷新"), Lang.translate("原版游戏"))
                            }
                        }
                    ) {
                        if (category != "原版游戏") onCategory("原版游戏")
                    }
                    Spacer(Modifier.height(1.dp))
                    SidebarLabel(
                        Lang.translate("社区资源"),
                        modifier = Modifier.padding(top = 16.dp, start = 2.dp, end = 5.dp),
                        alpha = 0.6f,
                        contentPadding = PaddingValues(bottom = 4.dp)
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
                                    clearResourceCache(cat)
                                    refreshKey++
                                    onToast(Lang.translate("正在刷新"), Lang.translate(cat))
                                }
                            }
                        ) {
                            if (category != cat) onCategory(cat)
                        }
                        Spacer(Modifier.height(1.dp))
                    }
                }
            ) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(contentScroll)
                            .padding(start = 25.dp, end = 25.dp, top = 22.dp, bottom = 24.dp)
                    ) {
                        if (category == "原版游戏") {
                            Box(Modifier.fillMaxWidth()) {
                                if (vanillaRendered) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .graphicsLayer {
                                                if (overlapRunning) {
                                                    val t = overlapClock.value * 260f
                                                    if (overlapForward) {
                                                        val a = when {
                                                            t <= 10f -> 1f
                                                            t >= 80f -> 0f
                                                            else -> 1f - (t - 10f) / 70f
                                                        }
                                                        val u = ((t - 10f) / 90f).coerceIn(0f, 1f)
                                                        alpha = a
                                                        translationX = -50.dp.toPx() * FluentOut5.transform(u)
                                                    } else {
                                                        val a = when {
                                                            t <= 100f -> 0f
                                                            t >= 170f -> 1f
                                                            else -> (t - 100f) / 70f
                                                        }
                                                        val u = ((t - 100f) / 160f).coerceIn(0f, 1f)
                                                        alpha = a
                                                        translationX = -50.dp.toPx() * (1f - FluentOut5.transform(u))
                                                    }
                                                } else {
                                                    alpha = 1f
                                                    translationX = 0f
                                                }
                                            }
                                    ) {
                                        VanillaContent(refreshKey) { v -> enterSelect(v) }
                                    }
                                }
                                if (selectRendered && selectVersion != null) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .graphicsLayer {
                                                if (overlapRunning) {
                                                    val t = overlapClock.value * 260f
                                                    if (overlapForward) {
                                                        val a = when {
                                                            t <= 100f -> 0f
                                                            t >= 170f -> 1f
                                                            else -> (t - 100f) / 70f
                                                        }
                                                        val u = ((t - 100f) / 160f).coerceIn(0f, 1f)
                                                        alpha = a
                                                        translationX = 40.dp.toPx() * (1f - FluentOut5.transform(u))
                                                    } else {
                                                        val a = when {
                                                            t <= 10f -> 1f
                                                            t >= 80f -> 0f
                                                            else -> 1f - (t - 10f) / 70f
                                                        }
                                                        val u = ((t - 10f) / 90f).coerceIn(0f, 1f)
                                                        alpha = a
                                                        translationX = 50.dp.toPx() * FluentOut5.transform(u)
                                                    }
                                                } else {
                                                    alpha = 1f
                                                    translationX = 0f
                                                }
                                            }
                                    ) {
                                        selectVersion?.let { v ->
                                            VanillaSelectContent(
                                                version = v,
                                                onStartVisibleChange = { startEnabled = it },
                                                onRegisterStart = { action -> startAction = action },
                                                showDialog = showDialog,
                                                onToast = onToast,
                                                onExitSelect = { exitSelect() }
                                            )
                                        }
                                    }
                                }
                            }
                        } else if (category == "收藏夹") {
                            FavoritesContent(
                                showDialog = showDialog,
                                onToast = onToast,
                                onOpenResource = onOpenResource
                            )
                        } else {
                            ResourceContent(
                                category = category,
                                refreshKey = refreshKey,
                                showDialog = showDialog,
                                onToast = onToast,
                                onOpenResource = onOpenResource
                            )
                        }
                    }
                    if (category == "原版游戏" && inSelectPage && startBtnVisible) {
                        val tMs = startClock.value * 330f
                        StartDownloadButton(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 20.dp),
                            enabled = startEnabled,
                            appearAlpha = if (!startRunning) 1f else when {
                                tMs <= 50f -> 0f
                                tMs >= 130f -> 1f
                                else -> (tMs - 50f) / 80f
                            },
                            appearYDp = if (!startRunning) 0f else 26f * (1f - FluentOut5.transform((tMs / 210f).coerceIn(0f, 1f))),
                            appearScale = if (!startRunning) 1f else 0.55f + 0.45f * BackOut2.transform((tMs / 330f).coerceIn(0f, 1f))
                        ) {
                            startAction?.invoke()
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
                if (!downloading && !prompt.isUpdate()) EngineManager.dismissPromptForever()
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
    var fallback by remember { mutableStateOf(VersionRepository.lastLoadUsedCache) }
    var lastPrompted by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reload, refreshKey) {
        if (reload == 0 && refreshKey == 0 && versions.isNotEmpty()) return@LaunchedEffect
        loading = versions.isEmpty()
        error = null
        runCatching { VersionRepository.loadVersions(force = reload > 0 || refreshKey > 0) }
            .onSuccess {
                versions = it.sortedByDescending { v -> v.releaseTime }
                fallback = VersionRepository.lastLoadUsedCache
            }
            .onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                error = it.message ?: Lang.translate("网络请求失败")
            }
        loading = false
    }

    if (versions.isEmpty()) {
        Column(Modifier.fillMaxWidth().padding(top = 30.dp)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                TclLoadCard(
                    title = Lang.translate("正在获取 Minecraft 版本列表"),
                    stage = if (loading) Lang.translate("连接 Mojang…") else Lang.translate("获取失败")
                )
            }
            if (!loading && error != null) {
                Spacer(Modifier.height(12.dp))
                ResourceErrorRow(detail = error.orEmpty(), retryLabel = "重置") {
                    reload++
                }
            }
        }
        return
    }

    val release = versions.firstOrNull { it.group == "正式版" }
    val snapshot = versions.firstOrNull { it.group == "预览版" }
    Column(Modifier.fillMaxWidth()) {
        if (fallback) {
            TclHint(
                text = Lang.translate("官方清单拉取失败，显示离线数据。") + Lang.translate("联网后点「刷新」即可获取真实清单。"),
                type = 2,
                modifier = Modifier.padding(bottom = 15.dp),
                translate = false
            )
        }
        GlassCard(
            title = Lang.translate("最新版本"),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
            spacing = 0.dp,
            modifier = Modifier.padding(bottom = 15.dp)
        ) {
            release?.let { v ->
                val lore = if (fallback) {
                    Lang.translate("离线兜底数据 ·") + " " + formatMcTime(v.releaseTime)
                } else {
                    Lang.translate("最新正式版，发布于") + " " + formatMcTime(v.releaseTime)
                }
                VanillaVersionRow(v, lore, pinned = true, onSelect = onSelectInstall)
            }
            snapshot?.let { v ->
                val lore = if (fallback) {
                    Lang.translate("离线兜底数据 ·") + " " + formatMcTime(v.releaseTime)
                } else {
                    Lang.translate("最新预览版，发布于") + " " + formatMcTime(v.releaseTime)
                }
                VanillaVersionRow(v, lore, pinned = true, onSelect = onSelectInstall)
            }
        }

        for (group in groupOrder) {
            val list = versions.filter { it.group == group }
            if (list.isNotEmpty()) {
                VanillaGroupCard(
                    group = group,
                    items = list,
                    onSelect = onSelectInstall,
                    modifier = Modifier.padding(bottom = 15.dp)
                )
            }
        }
    }
}

@Composable
private fun VanillaGroupCard(
    group: String,
    items: List<RemoteVersion>,
    onSelect: (RemoteVersion) -> Unit,
    modifier: Modifier = Modifier
) {
    var open by remember(group) { mutableStateOf(false) }
    var page by remember(group) { mutableIntStateOf(0) }
    val pageSize = 12
    val pages = (items.size + pageSize - 1) / pageSize
    val safePage = page.coerceIn(0, (pages - 1).coerceAtLeast(0))
    val visible = items.drop(safePage * pageSize).take(pageSize)
    GlassCard(
        title = Lang.translate(group),
        onHeaderClick = { open = !open },
        collapsed = !open,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 10.dp),
        spacing = 0.dp,
        modifier = modifier
    ) {
        Column(Modifier.fillMaxWidth()) {
            visible.forEach { v ->
                VanillaVersionRow(v, null, pinned = false, onSelect = onSelect)
            }
            if (pages > 1) {
                UiPager(
                    page = safePage,
                    totalPages = pages,
                    totalItems = items.size,
                    onPage = { page = it }
                )
            }
        }
    }
}

private fun formatMcTime(time: Long): String {
    if (time <= 0L) return ""
    return SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(time))
}

private fun versionIconRes(v: RemoteVersion): Int = when (v.group) {
    "正式版" -> R.drawable.grass
    "预览版" -> R.drawable.commandblock
    "愚人节版" -> R.drawable.goldblock
    else -> R.drawable.cobblestone
}

@Composable
private fun VanillaVersionRow(
    v: RemoteVersion,
    lore: String?,
    pinned: Boolean,
    onSelect: (RemoteVersion) -> Unit
) {
    val info = lore ?: if (v.group == "愚人节版" && v.note.isNotBlank()) {
        v.note
    } else {
        formatMcTime(v.releaseTime)
    }
    TclListItem(
        icon = { TclPic(versionIconRes(v), 30.dp) },
        title = v.id,
        info = info,
        height = if (pinned) 44.dp else 42.dp,
        actions = {
            TclIconButton(TclIcons.download, 28.dp, 15.dp) { onSelect(v) }
        },
        onClick = { onSelect(v) }
    )
}

private class LoaderListUiState {
    var versions by mutableStateOf<List<String>?>(null)
    var error by mutableStateOf<String?>(null)
    var failed by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var page by mutableIntStateOf(0)
}

@Composable
private fun VanillaSelectContent(
    version: RemoteVersion,
    onStartVisibleChange: (Boolean) -> Unit,
    onRegisterStart: (((() -> Unit)?) -> Unit),
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onExitSelect: () -> Unit
) {
    val context = LocalContext.current
    var instanceName by remember(version.id) { mutableStateOf(version.id) }
    var nameEdited by remember(version.id) { mutableStateOf(false) }
    val selected = remember(version.id) { mutableStateMapOf<String, String>() }
    val collapsed = remember(version.id) {
        mutableStateMapOf<String, Boolean>().apply {
            loaderCardSpecs.forEach { put(it.key, true) }
        }
    }
    val cardStates = remember(version.id) {
        loaderCardSpecs.associate { it.key to LoaderListUiState() }
    }
    var starting by remember(version.id) { mutableStateOf(false) }
    val resetTicks = remember(version.id) { mutableStateMapOf<String, Int>() }

    fun getSelectName(): String {
        var name = version.id
        val fabric = selected["Fabric"].orEmpty()
        val forge = selected["Forge"].orEmpty()
        val neoforge = selected["NeoForge"].orEmpty()
        val lite = selected["LiteLoader"].orEmpty()
        val optiFine = selected["OptiFine"].orEmpty()
        if (fabric.isNotEmpty()) name += "-Fabric " + fabric.split("+")[0]
        if (forge.isNotEmpty()) name += "-Forge_" + forge
        if (neoforge.isNotEmpty()) name += "-NeoForge_" + neoforge.split("+")[0]
        if (lite.isNotEmpty()) name += "-LiteLoader"
        if (optiFine.isNotEmpty()) name += "-OptiFine_" + optiFine.replace(" ", "_")
        return name
    }

    fun autoSelectFor(key: String, list: List<String>) {
        if (key != "Fabric API" && key != "OptiFabric") return
        if (list.isEmpty() || selected.containsKey(key)) return
        val pick = if (key == "Fabric API") {
            selected["Fabric"].orEmpty().isNotEmpty()
        } else {
            selected["Fabric"].orEmpty().isNotEmpty() && selected["OptiFine"].orEmpty().isNotEmpty()
        }
        if (!pick) return
        if (key == "OptiFabric") {
            val drop = versionDropOf(version.id)
            if (drop in 140..150) return
        }
        selected[key] = list[0]
    }

    LaunchedEffect(selected.toMap()) {
        cardStates["Fabric API"]?.versions?.let { autoSelectFor("Fabric API", it) }
        cardStates["OptiFabric"]?.versions?.let { autoSelectFor("OptiFabric", it) }
        if (!nameEdited) instanceName = getSelectName()
        onStartVisibleChange(instanceName.trim().isNotEmpty() && !starting)
    }
    LaunchedEffect(instanceName, starting) {
        onStartVisibleChange(instanceName.trim().isNotEmpty() && !starting)
    }

    fun selectVersionFor(key: String, value: String) {
        if (isPrimaryLoaderKey(key)) {
            val others = loaderCardSpecs.map { it.key }.filter { it != key && isPrimaryLoaderKey(it) }
            others.forEach { selected.remove(it) }
            if (key != "Fabric") {
                selected.remove("Fabric API")
                selected.remove("OptiFabric")
            }
        }
        if (key == "OptiFabric" &&
            (selected["Fabric"].orEmpty().isEmpty() || selected["OptiFine"].orEmpty().isEmpty())
        ) {
            return
        }
        selected[key] = value
        collapsed[key] = true
    }

    fun clearCard(key: String) {
        selected.remove(key)
        if (key == "Fabric") {
            selected.remove("Fabric API")
            selected.remove("OptiFabric")
        } else if (key == "OptiFine") {
            selected.remove("OptiFabric")
        }
        collapsed[key] = true
    }

    fun startInstallFromSelect() {
        if (starting) return
        val name = instanceName.trim()
        if (name.isEmpty()) {
            onToast(Lang.translate("实例名称不能为空"), "")
            return
        }
        val nameError = InstanceName.error(name, InstanceStore.instances.map { it.name })
        if (nameError.isNotEmpty()) {
            onToast(Lang.translate("实例名称不可用"), nameError)
            return
        }
        val selection = LoaderSelection(
            instanceName = name,
            vanillaId = version.id,
            forge = selected["Forge"].orEmpty(),
            neoforge = selected["NeoForge"].orEmpty(),
            fabric = selected["Fabric"].orEmpty(),
            legacyFabric = selected["LegacyFabric"].orEmpty(),
            liteLoader = selected["LiteLoader"].orEmpty(),
            optiFine = selected["OptiFine"].orEmpty(),
            fabricApi = selected["Fabric API"].orEmpty(),
            optiFabric = selected["OptiFabric"].orEmpty()
        )
        val begin = {
            if (!starting) {
                starting = true
                val ok = InstallManager.startCombo(context, version, selection)
                starting = false
                if (ok) {
                    val label = selection.primaryLoader()
                    onToast(
                        Lang.translate("开始下载"),
                        version.id + (if (label != "原版") " · $label" else "")
                    )
                    onExitSelect()
                } else {
                    onToast(Lang.translate("已在任务队列"), Lang.translate("相同任务不会重复添加"))
                }
            }
        }
        if (selection.hasLoader() && LauncherPrefs.settingInt("LaunchIsolation", 4) == 0) {
            showDialog(
                TclDialog.Confirm(
                    title = Lang.translate("版本隔离提示"),
                    message = Lang.translate("没开隔离 多版本共用 mods 会崩～\n去 设置 → 启动 开一下"),
                    confirmText = "确定",
                    danger = false,
                    onConfirm = begin
                )
            )
        } else {
            begin()
        }
    }

    androidx.compose.runtime.SideEffect {
        onRegisterStart { startInstallFromSelect() }
    }
    androidx.compose.runtime.DisposableEffect(version.id) {
        onDispose { onRegisterStart(null) }
    }

    val mc = version.id
    val drop = versionDropOf(mc)
    val selFabric = selected["Fabric"].orEmpty()
    val selOpti = selected["OptiFine"].orEmpty()
    val selOptiFabric = selected["OptiFabric"].orEmpty()
    val selForge = selected["Forge"].orEmpty()

    val hints = buildList<Pair<String, Int>> {
        if (selFabric.isNotEmpty() && selOpti.isNotEmpty() && selOptiFabric.isEmpty()) {
            if (drop in 140..150) add("装完需另装 OptiFabric Origins。" to 1)
            else add("必须安装 OptiFabric 才能正常使用 OptiFine！" to 2)
        }
        if (drop >= 160 && selOpti.isNotEmpty() && (selForge.isNotEmpty() || selFabric.isNotEmpty())) {
            add("OptiFine 与一部分 Mod 的兼容性不佳，请谨慎安装。" to 1)
        }
    }

    val iconRes = when {
        selFabric.isNotEmpty() -> R.drawable.fabric
        selForge.isNotEmpty() -> R.drawable.anvil
        selected["NeoForge"].orEmpty().isNotEmpty() -> R.drawable.neoforge
        selected["LiteLoader"].orEmpty().isNotEmpty() -> R.drawable.egg
        selOpti.isNotEmpty() -> R.drawable.grass_path
        else -> versionIconRes(version)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 2.dp, end = 2.dp, bottom = 0.dp, top = 2.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(TclColors.cardBg)
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                    TclPic(iconRes, 30.dp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(Modifier.fillMaxWidth()) {
                        if (instanceName.isEmpty()) {
                            PcRawText(
                                text = Lang.translate("实例名称（必填）"),
                                size = 15f,
                                color = TclColors.TextFaint,
                                weight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = instanceName,
                            onValueChange = {
                                nameEdited = true
                                instanceName = it
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = (15f * TclFonts.fontScale).sp,
                                fontWeight = FontWeight.Bold,
                                color = TclColors.Text,
                                fontFamily = TclFonts.family
                            ),
                            cursorBrush = SolidColor(TclColors.Accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    if (instanceName.trim().isNotEmpty() && !starting) startInstallFromSelect()
                                },
                                onDone = {
                                    if (instanceName.trim().isNotEmpty() && !starting) startInstallFromSelect()
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    if (nameEdited && instanceName.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PcRawText(
                                text = Lang.translate("原名称：") + getSelectName(),
                                size = 11f,
                                color = TclColors.Gray2,
                                maxLines = 1,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            TclIconButton(TclIcons.rotate_ccw, 20.dp, 11.dp) {
                                instanceName = getSelectName()
                                nameEdited = false
                            }
                        }
                    }
                }
            }
        }

        if (hints.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                hints.forEach { (text, type) -> TclHint(text = text, type = type) }
            }
        }

        loaderCardSpecs.forEach { spec ->
            val st = cardStates.getValue(spec.key)
            val vis = visibilityOfCard(spec.key, mc, drop, selected, st)
            if (vis) {
                androidx.compose.runtime.key(spec.key) {
                    LoaderSelectCard(
                        spec = spec,
                        version = version,
                        state = st,
                        collapsed = collapsed[spec.key] ?: true,
                        chosen = selected[spec.key].orEmpty(),
                        resetTick = resetTicks[spec.key] ?: 0,
                        onCollapsedChange = { collapsed[spec.key] = it },
                        onSelect = { value -> selectVersionFor(spec.key, value) },
                        onClear = { clearCard(spec.key) },
                        onAutoSelect = { list -> autoSelectFor(spec.key, list) },
                        onResetList = {
                            LoaderInstallService.clearCache(spec.type, version.id)
                            st.versions = null
                            st.error = null
                            st.failed = false
                            st.page = 0
                            resetTicks[spec.key] = (resetTicks[spec.key] ?: 0) + 1
                        },
                        onToast = onToast
                    )
                }
            }
        }
    }
}

private fun visibilityOfCard(
    key: String,
    mc: String,
    drop: Int,
    selected: Map<String, String>,
    st: LoaderListUiState
): Boolean = when (key) {
    "Forge" -> isStandardLoaderMc(mc)
    "NeoForge" -> drop >= versionDropOf("1.20.1")
    "Fabric" -> drop > 130
    "LiteLoader" -> mc.isNotEmpty() && drop < 130
    "LegacyFabric" -> !(st.versions != null && st.versions!!.isEmpty() && st.error == null)
    "Fabric API" -> selected["Fabric"].orEmpty().isNotEmpty()
    "OptiFabric" -> selected["Fabric"].orEmpty().isNotEmpty() && selected["OptiFine"].orEmpty().isNotEmpty()
    else -> true
}

private fun versionDropOf(id: String): Int {
    if (id.isEmpty()) return 0
    val s = id.lowercase(Locale.ROOT)
    return runCatching {
        if (s.startsWith("1.")) {
            val rest = s.substring(2)
            val dot = rest.indexOf('.')
            val minor = if (dot >= 0) rest.substring(0, dot) else rest
            leadInt(minor) * 10
        } else {
            val segs = s.split(Regex("[^0-9.]"))
            val first = segs.firstOrNull { it.isNotEmpty() } ?: ""
            val major = leadInt(first)
            if (major >= 26) major * 10 else 0
        }
    }.getOrDefault(0)
}

private fun leadInt(value: String): Int =
    value.takeWhile { it in '0'..'9' }.toIntOrNull() ?: 0

private fun isStandardLoaderMc(id: String): Boolean {
    if (id.matches(Regex("1\\.\\d.*"))) return true
    if (id.matches(Regex("[2-9]\\d\\..*"))) return versionDropOf(id) >= 260
    return false
}

@Composable
private fun LoaderSelectCard(
    spec: LoaderCardSpec,
    version: RemoteVersion,
    state: LoaderListUiState,
    collapsed: Boolean,
    chosen: String,
    resetTick: Int,
    onCollapsedChange: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
    onClear: () -> Unit,
    onAutoSelect: (List<String>) -> Unit,
    onResetList: () -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fetchJob by remember(state) { mutableStateOf<Job?>(null) }
    var handledReset by remember(state) { mutableIntStateOf(resetTick) }
    val manualLabels = remember { mutableStateMapOf<String, Boolean>() }

    suspend fun doFetch() {
        state.loading = true
        state.error = null
        try {
            val list = LoaderInstallService.versions(spec.type, version.id)
            state.versions = list
            state.failed = false
            state.error = null
            state.page = 0
            onAutoSelect(list)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (e: Exception) {
            state.versions = null
            state.failed = true
            state.error = e.message ?: Lang.translate("获取失败")
        } finally {
            state.loading = false
        }
    }

    val autoPrefetch = spec.key == "Fabric API" || spec.key == "OptiFabric"
    LaunchedEffect(spec.key, collapsed, resetTick, version.id) {
        if (handledReset != resetTick) {
            handledReset = resetTick
            fetchJob?.cancel()
            state.loading = false
        }
        if (!collapsed || autoPrefetch) {
            if (state.versions == null && !state.loading) {
                fetchJob = scope.launch { doFetch() }
            }
        }
    }

    fun downloadManual(label: String) {
        val taskKey = "${spec.key}|$label"
        if (manualLabels[taskKey] == true) {
            onToast(Lang.translate("正在下载安装器"), Lang.translate(spec.title) + " · $label")
            return
        }
        manualLabels[taskKey] = true
        onToast(Lang.translate("正在下载安装器"), Lang.translate(spec.title) + " · $label")
        scope.launch {
            try {
                val file = ExtraLoaderService.downloadInstaller(context, spec.type, version.id, label)
                onToast(Lang.translate("安装器已下载"), Lang.translate("已保存到") + " " + file.name)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                onToast(Lang.translate("下载失败"), e.message ?: Lang.translate("网络错误"))
            } finally {
                manualLabels.remove(taskKey)
            }
        }
    }

    val inBlock = LocalInsidePageBlock.current
    val counter = LocalCascadeCounter.current
    val slot = remember(counter) { if (inBlock || counter == null) -1 else counter.next() }
    val speed = LauncherPrefs.animSpeed
    val cardInteraction = remember { MutableInteractionSource() }
    val hovered by cardInteraction.collectIsHoveredAsState()
    val headerInteraction = remember { MutableInteractionSource() }
    val titleColor by animateColorAsState(
        targetValue = if (hovered) TclColors.AccentText else TclColors.Text,
        animationSpec = tween(animDuration(100, speed).coerceAtLeast(1), easing = LinearEasing),
        label = "loaderCardTitle"
    )
    val shineBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.26f),
            0.55f to Color.White.copy(alpha = 0.04f),
            1f to Color.Transparent
        )
    }
    val chevronAngle by animateFloatAsState(
        targetValue = if (collapsed) 0f else 180f,
        animationSpec = tween(animDuration(180, speed).coerceAtLeast(1), easing = FluentOut3),
        label = "loaderCardChevron"
    )

    val bodyContent: @Composable () -> Unit = {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .hoverable(cardInteraction)
                    .then(
                        if (hovered) Modifier.shadow(
                            11.dp,
                            RoundedCornerShape(14.dp),
                            ambientColor = TclColors.Accent.copy(alpha = 0.16f),
                            spotColor = TclColors.Accent.copy(alpha = 0.16f)
                        ) else Modifier
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .background(brush = TclColors.cardBrush, shape = RoundedCornerShape(14.dp))
                    .border(1.dp, TclColors.CardBorder, RoundedCornerShape(14.dp))
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clickable(interactionSource = headerInteraction, indication = null) {
                            onCollapsedChange(!collapsed)
                        }
                        .padding(start = 20.dp, end = 15.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PcRawText(
                        text = Lang.translate(spec.title),
                        size = 13f,
                        color = titleColor,
                        weight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.widthIn(min = 112.dp)
                    )
                    if (!spec.installerOnly) {
                        if (chosen.isNotEmpty()) {
                            TclPic(loaderIconRes(spec.blockImg), 18.dp)
                            PcRawText(
                                text = chosen,
                                size = 11.5f,
                                color = TclColors.Gray1,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 110.dp)
                            )
                        } else {
                            val err = state.error
                            PcRawText(
                                text = err ?: Lang.translate("可以添加"),
                                size = 11.5f,
                                color = if (state.failed) Color(0xFFFF4C4C) else TclColors.Gray4,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 96.dp)
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (!spec.installerOnly && chosen.isNotEmpty()) {
                        TclIconButton(TclIcons.x, 22.dp, 11.dp) { onClear() }
                    }
                    if (!spec.installerOnly && state.failed) {
                        TclIconButton(TclIcons.rotate_ccw, 22.dp, 12.dp) { onResetList() }
                    }
                    TclIcon(TclIcons.chevron_down, 14.dp, TclColors.Text, Modifier.rotate(chevronAngle))
                }
                TclExpand(visible = !collapsed) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        LocalCascadeCounter provides null,
                        LocalInsidePageBlock provides true
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                        val list = state.versions
                        when {
                            list == null -> {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (state.error != null && state.failed) {
                                        LoaderErrorHint(spec, state.error.orEmpty(), onResetList)
                                    } else {
                                        TclLoadCard(
                                            title = String.format(
                                                Locale.ROOT,
                                                Lang.translate("正在获取 %s 版本列表"),
                                                Lang.translate(spec.title)
                                            ),
                                            stage = Lang.translate("拉取版本清单…")
                                        )
                                    }
                                }
                            }
                            list.isEmpty() -> {
                                if (state.error != null) {
                                    LoaderErrorHint(spec, state.error.orEmpty(), onResetList)
                                } else {
                                    TclHint(
                                        text = Lang.translate("该 Minecraft 版本没有可用的") + " " + Lang.translate(spec.title),
                                        type = 1,
                                        translate = false
                                    )
                                }
                            }
                            else -> {
                                val pageSize = 10
                                val pages = (list.size + pageSize - 1) / pageSize
                                val safePage = state.page.coerceIn(0, (pages - 1).coerceAtLeast(0))
                                val visible = list.drop(safePage * pageSize).take(pageSize)
                                visible.forEach { loaderVersion ->
                                    val info = if (spec.installerOnly) {
                                        Lang.translate("GitHub Releases（安装器）")
                                    } else null
                                    TclListItem(
                                        icon = { TclPic(loaderIconRes(spec.blockImg), 22.dp) },
                                        title = loaderVersion,
                                        info = info,
                                        height = 40.dp,
                                        selected = loaderVersion == chosen,
                                        onClick = {
                                            if (spec.installerOnly) downloadManual(loaderVersion)
                                            else {
                                                if (chosen == loaderVersion) onClear()
                                                else onSelect(loaderVersion)
                                            }
                                        }
                                    )
                                }
                                if (pages > 1) {
                                    UiPager(
                                        page = safePage,
                                        totalPages = pages,
                                        totalItems = list.size,
                                        onPage = { state.page = it }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Canvas(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(topStart = 13.dp, topEnd = 13.dp))
            ) {
                drawRect(brush = shineBrush, size = size)
            }
        }
    }

    if (slot >= 0) {
        PageEnterBlock(slot) { bodyContent() }
    } else {
        bodyContent()
    }
}

@Composable
private fun LoaderErrorHint(spec: LoaderCardSpec, error: String, onReset: () -> Unit) {
    val en = Lang.activeMode() == 1
    TclHint(
        text = Lang.translate(spec.title) + (if (en) " " else "") + Lang.translate("版本列表获取失败：") +
            (if (en) " " else "") + error,
        translate = false,
        type = 2,
        trailing = {
            TclButton(
                text = "重置",
                type = TclButtonType.Normal,
                modifier = Modifier.height(24.dp),
                minHeight = 24.dp
            ) { onReset() }
        }
    )
}

@Composable
private fun StartDownloadButton(
    modifier: Modifier = Modifier,
    enabled: Boolean,
    appearAlpha: Float = 1f,
    appearYDp: Float = 0f,
    appearScale: Float = 1f,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        modifier
            .height(52.dp)
            .graphicsLayer {
                alpha = appearAlpha * (if (enabled) 1f else 0.55f)
                scaleX = appearScale
                scaleY = appearScale
                translationY = appearYDp * density
            }
            .shadow(
                10.dp,
                RoundedCornerShape(21.dp),
                ambientColor = Color.Black.copy(alpha = 0.2f),
                spotColor = Color.Black.copy(alpha = 0.2f)
            )
            .tclPress(pressed, 0.94f, enabled = enabled)
            .clip(RoundedCornerShape(21.dp))
            .background(if ((hovered || pressed) && enabled) TclColors.AccentLight else TclColors.Accent)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TclIcon(TclIcons.download, 16.dp, Color.White)
        PcRawText(Lang.translate("开始下载"), 16f, Color.White, FontWeight.Normal, maxLines = 1)
    }
}

@Composable
private fun SidebarRefresh(onClick: () -> Unit) {
    var turns by remember { mutableIntStateOf(0) }
    val rotation by animateFloatAsState(
        targetValue = turns * 360f,
        animationSpec = tween(520, easing = FxEaseBoth),
        label = "sidebarRefresh"
    )
    Box(Modifier.rotate(rotation)) {
        TclIconButton(TclIcons.refresh_cw, 22.dp, 13.dp, TclColors.TextTertiary) {
            turns++
            onClick()
        }
    }
}


private data class ResourceTag(val label: String, val curseForgeId: Int, val modrinthSlug: String)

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

private val recommendedVersions = listOf(
    "26.2", "26.1", "1.21.11", "1.21.8", "1.21.4", "1.21.1",
    "1.20.1", "1.19.2", "1.18.2", "1.16.5", "1.12.2", "1.7.10"
)

private const val RESOURCE_PAGE_SIZE = 40

private class ResourcePageResult(val items: List<ModrinthProject>, val hasMore: Boolean)

private val resourceCache = object : LinkedHashMap<String, ResourcePageResult>(24, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResourcePageResult>?): Boolean =
        size > 24
}

private fun clearResourceCache(category: String) {
    synchronized(resourceCache) {
        resourceCache.keys.removeIf { it.startsWith("$category|") }
    }
}

private data class ResourceQuery(
    val query: String,
    val version: String,
    val sourceIdx: Int,
    val tagIdx: Int,
    val loaderIdx: Int,
    val page: Int,
    val serial: Int
)

private fun defaultResourceSourceIndex(category: String): Int {
    if (category == "世界") return 0
    return LauncherPrefs.pairedSettingInt("ToolDownloadMod", "SystemToolDownloadMod", 0).coerceIn(0, 2)
}

private fun resourceVersionValid(version: String): Boolean =
    version.isNotEmpty() && !version.startsWith("全部") && (version.contains(".") || version.contains("w"))

@Composable
private fun ResourceContent(
    category: String,
    refreshKey: Int = 0,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenResource: (ResourceInfo) -> Unit
) {
    val context = LocalContext.current
    val isMod = category == "Mod"
    val isWorld = category == "世界"
    val sourceLabels = if (isWorld) listOf("CurseForge") else listOf("全部", "CurseForge", "Modrinth")
    val tagOptions = if (isMod) modTagOptions else listOf(ResourceTag("全部", 0, ""))
    val loaderOptions = listOf("任意 Mod 加载器", "Forge", "NeoForge", "Fabric", "LiteLoader")

    var queryInput by remember(category) { mutableStateOf("") }
    var versionInput by remember(category) { mutableStateOf("全部 (也可自行输入)") }
    var sourceIndex by remember(category) { mutableIntStateOf(defaultResourceSourceIndex(category)) }
    var tagIndex by remember(category) { mutableIntStateOf(0) }
    var loaderIndex by remember(category) { mutableIntStateOf(0) }
    var applied by remember(category) {
        val si = defaultResourceSourceIndex(category)
        mutableStateOf(ResourceQuery("", "全部 (也可自行输入)", si, 0, 0, 0, 0))
    }

    var items by remember(category) { mutableStateOf<List<ModrinthProject>>(emptyList()) }
    var loading by remember(category) { mutableStateOf(true) }
    var hasMore by remember(category) { mutableStateOf(false) }
    var loadFailed by remember(category) { mutableStateOf(false) }
    var loadErrDetail by remember(category) { mutableStateOf("") }
    var emptyLabel by remember(category) { mutableStateOf("换个关键词或放宽筛选试试。") }

    val localPackImporter = rememberLocalPackImporter(showDialog, onToast)
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        localPackImporter(uri)
    }

    val currentInstance = InstanceStore.selected
    val currentVanilla by produceState("", currentInstance) {
        value = withContext(Dispatchers.IO) {
            ResourceDetailService.instanceVanillaVersion(currentInstance)
        }
    }
    val versionItems = remember(currentVanilla) {
        buildList {
            add("全部 (也可自行输入)")
            if (currentVanilla.isNotBlank()) add(currentVanilla)
            addAll(recommendedVersions)
        }.distinct()
    }

    LaunchedEffect(applied, refreshKey) {
        val q = applied
        val sourceName = sourceLabels.getOrElse(q.sourceIdx.coerceIn(0, sourceLabels.lastIndex)) { sourceLabels.first() }
        val cacheKey = "$category|${q.query}|$sourceName|${q.page}|${q.version}|${q.loaderIdx}|${q.tagIdx}"
        val cached = synchronized(resourceCache) { resourceCache[cacheKey] }
        if (cached != null) {
            // Cache hits mirror the cached render path and do not block on network.
            items = cached.items
            hasMore = cached.hasMore
            loading = false
            loadFailed = false
            loadErrDetail = ""
            emptyLabel = if (q.page > 0) "没有更多结果" else "换个关键词或放宽筛选试试。"
            return@LaunchedEffect
        }
        val serialAtStart = q.serial
        loading = true
        loadFailed = false
        loadErrDetail = ""
        val versionValid = resourceVersionValid(q.version)
        val gameVersion = if (versionValid) q.version else ""
        val loaderVisible = isMod && (q.version.contains(".") || q.version.contains("w"))
        val loader = if (loaderVisible && q.loaderIdx > 0) {
            loaderOptions[q.loaderIdx].lowercase(Locale.ROOT)
        } else ""
        val tag = tagOptions.getOrElse(q.tagIdx) { tagOptions.first() }
        val wantMr = sourceName != "CurseForge"
        val wantCf = sourceName != "Modrinth"
        val offset = q.page * RESOURCE_PAGE_SIZE

        val collected = ArrayList<ModrinthProject>()
        val failures = ArrayList<String>()
        withContext(Dispatchers.IO) {
            kotlinx.coroutines.coroutineScope {
                val mrJob = if (wantMr) {
                    async {
                        runCatching {
                            ModrinthService.search(
                                category, q.query, gameVersion, loader,
                                tag.modrinthSlug, offset, RESOURCE_PAGE_SIZE
                            )
                        }.getOrElse {
                            if (it is kotlinx.coroutines.CancellationException) throw it
                            null
                        }
                    }
                } else null
                val cfJob = if (wantCf) {
                    async {
                        runCatching {
                            CurseForgeService.search(
                                category, q.query, gameVersion, loader,
                                tag.curseForgeId, offset, RESOURCE_PAGE_SIZE
                            )
                        }.getOrElse {
                            if (it is kotlinx.coroutines.CancellationException) throw it
                            null
                        }
                    }
                } else null
                if (mrJob != null) {
                    val r = mrJob.await()
                    if (r != null) collected.addAll(r) else failures.add("Modrinth")
                }
                if (cfJob != null) {
                    val r = cfJob.await()
                    if (r != null) collected.addAll(r) else failures.add("CurseForge")
                }
            }
        }
        if (applied.serial != serialAtStart || q != applied) return@LaunchedEffect
        val rawSize = collected.size
        val sorted = collected.sortedByDescending { it.downloads }
        val unique = ArrayList<ModrinthProject>()
        val seenId = HashSet<String>()
        val seenTitle = HashSet<String>()
        for (it in sorted) {
            val key = it.source + ":" + it.id.ifBlank { it.slug }
            val tk = normTitleKey(it.title)
            if (!seenId.add(key)) continue
            if (tk.isNotEmpty() && !seenTitle.add(tk)) continue
            unique.add(it)
        }
        val more = rawSize >= RESOURCE_PAGE_SIZE
        val hasError = unique.isEmpty() && failures.isNotEmpty()
        if (unique.isNotEmpty()) {
            synchronized(resourceCache) {
                resourceCache[cacheKey] = ResourcePageResult(unique.toList(), more)
            }
        }
        items = unique
        hasMore = more && !hasError
        loadFailed = hasError
        loadErrDetail = if (hasError) failures.joinToString("、") else ""
        emptyLabel = when {
            hasError -> Lang.translate("暂时没有拿到资源列表")
            q.page > 0 -> Lang.translate("没有更多结果")
            q.query.isBlank() -> Lang.translate("该分类暂无资源")
            else -> Lang.translate("换个关键词或放宽筛选试试。")
        }
        loading = false
    }

    fun snapshot(page: Int): ResourceQuery = ResourceQuery(
        query = queryInput.trim(),
        version = versionInput.trim(),
        sourceIdx = sourceIndex,
        tagIdx = tagIndex,
        loaderIdx = loaderIndex,
        page = page,
        serial = applied.serial + 1
    )

    val titleText = String.format(Locale.ROOT, Lang.translate("%s 资源"), Lang.translate(category))

    Column(Modifier.fillMaxWidth()) {
        GlassCard(
            title = String.format(Locale.ROOT, Lang.translate("搜索 %s"), Lang.translate(category)),
            contentPadding = PaddingValues(start = 15.dp, end = 15.dp, top = 2.dp, bottom = 12.dp),
            spacing = 10.dp,
            modifier = Modifier.padding(bottom = 12.dp)
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val totalW = maxWidth.value
                val labelW = 52f
                val combo4W = minOf(130f, maxOf(84f, (totalW - labelW * 2f) * 0.3f))
                val fixedSum = labelW * 2f + combo4W + 28f
                val rest = (totalW - fixedSum).coerceAtLeast(40f)
                val showLoader = isMod && (versionInput.contains(".") || versionInput.contains("w"))
                val verW = if (showLoader) rest * 0.5f else rest
                val loaderW = rest - verW

                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PcRawText(Lang.translate("名称"), 13f, TclColors.Text, maxLines = 1, modifier = Modifier.width(labelW.dp))
                        TclInputField(
                            value = queryInput,
                            placeholder = String.format(Locale.ROOT, Lang.translate("搜索 %s"), Lang.translate(category)),
                            modifier = Modifier.weight(1f),
                            height = 30.dp,
                            onImeAction = { applied = snapshot(0) }
                        ) { queryInput = it }
                        Spacer(Modifier.width(10.dp))
                        PcRawText(Lang.translate("来源"), 13f, TclColors.Text, maxLines = 1, modifier = Modifier.width(labelW.dp))
                        TclDropdown(
                            options = sourceLabels,
                            selected = sourceIndex.coerceIn(0, sourceLabels.size - 1),
                            width = combo4W.dp,
                            onSelect = { index ->
                                sourceIndex = index
                                if (!isWorld) LauncherPrefs.setPairedSettingInt("ToolDownloadMod", "SystemToolDownloadMod", index.coerceIn(0, 2))
                                applied = snapshot(0).copy(sourceIdx = index)
                            }
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PcRawText(Lang.translate("版本"), 13f, TclColors.Text, maxLines = 1, modifier = Modifier.width(labelW.dp))
                        top.tcraft.launcher.ui.components.EditableCombo(
                            value = versionInput,
                            options = versionItems,
                            width = verW.dp,
                            onValueChange = { versionInput = it },
                            onSelect = { versionInput = it },
                            onImeAction = { applied = snapshot(0) }
                        )
                        if (showLoader) {
                            Spacer(Modifier.width(4.dp))
                            TclDropdown(
                                options = loaderOptions,
                                selected = loaderIndex.coerceIn(0, loaderOptions.size - 1),
                                width = loaderW.dp.coerceAtLeast(72.dp),
                                onSelect = { index ->
                                    loaderIndex = index
                                    applied = snapshot(0).copy(loaderIdx = index)
                                }
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        PcRawText(Lang.translate("类型"), 13f, TclColors.Text, maxLines = 1, modifier = Modifier.width(labelW.dp))
                        TclDropdown(
                            options = tagOptions.map { it.label },
                            selected = tagIndex.coerceIn(0, tagOptions.size - 1),
                            width = combo4W.dp,
                            onSelect = { index ->
                                tagIndex = index
                                applied = snapshot(0).copy(tagIdx = index)
                            }
                        )
                    }
                }
            }

            PcFlowRow(horizontalGap = 10.dp, verticalGap = 10.dp, endAligned = true) {
                TclButton(
                    text = "搜索",
                    type = TclButtonType.Highlight,
                    modifier = Modifier.widthIn(min = 140.dp)
                ) { applied = snapshot(0) }
                TclButton(
                    text = "重置条件",
                    type = TclButtonType.Normal,
                    modifier = Modifier.widthIn(min = 140.dp)
                ) {
                    queryInput = ""
                    versionInput = "全部 (也可自行输入)"
                    tagIndex = 0
                    loaderIndex = 0
                    sourceIndex = 0
                    if (!isWorld) LauncherPrefs.setPairedSettingInt("ToolDownloadMod", "SystemToolDownloadMod", 0)
                    applied = ResourceQuery("", "全部 (也可自行输入)", 0, 0, 0, 0, applied.serial + 1)
                }
                if (category == "整合包") {
                    TclButton("安装已有整合包", TclButtonType.Normal) {
                        importPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                    }
                }
            }
        }

        GlassCard(
            title = titleText,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
            spacing = 0.dp
        ) {
            when {
                loading -> {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 6.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val sourceName = sourceLabels.getOrElse(applied.sourceIdx.coerceIn(0, sourceLabels.lastIndex)) { "" }
                        val loadTitle = when {
                            applied.page > 0 -> String.format(Locale.ROOT, Lang.translate("正在加载第 %d 页"), applied.page + 1)
                            else -> Lang.translate("正在搜索")
                        }
                        TclLoadCard(
                            title = loadTitle,
                            stage = if (sourceName == "全部") {
                                Lang.translate("并发请求 Modrinth 与 CurseForge…")
                            } else {
                                Lang.translate("请求") + " " + sourceName + "…"
                            }
                        )
                    }
                }
                loadFailed -> {
                    ResourceErrorRow(detail = emptyLabel, retryLabel = "重置") {
                        clearResourceCache(category)
                        applied = snapshot(0).copy(serial = applied.serial + 1)
                    }
                }
                items.isEmpty() -> {
                    PcRawText(Lang.translate(emptyLabel), 12.5f, TclColors.Gray2)
                }
                else -> {
                    Column(Modifier.fillMaxWidth()) {
                        items.forEach { item ->
                            ResourceListRow(
                                item = item,
                                category = category,
                                onOpen = { info -> onOpenResource(info) }
                            )
                        }
                    }
                }
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 15.dp, bottom = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(TclColors.cardBrush, RoundedCornerShape(14.dp))
                    .border(1.dp, TclColors.CardBorder, RoundedCornerShape(14.dp))
                    .padding(start = 12.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TclIconButton(
                    icon = TclIcons.chevron_left,
                    size = 28.dp,
                    iconSize = 16.dp,
                    enabled = applied.page > 0 && !loading
                ) {
                    if (applied.page > 0 && !loading) applied = snapshot(applied.page - 1)
                }
                PcRawText(
                    text = (applied.page + 1).toString(),
                    size = 15f,
                    color = TclColors.Accent,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(min = 16.dp),
                    maxLines = 1
                )
                TclIconButton(
                    icon = TclIcons.chevron_right,
                    size = 28.dp,
                    iconSize = 16.dp,
                    enabled = hasMore && !loading
                ) {
                    if (hasMore && !loading) applied = snapshot(applied.page + 1)
                }
            }
        }
    }
}

private fun normTitleKey(raw: String): String =
    raw.trim().lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

@Composable
private fun ResourceErrorRow(detail: String, retryLabel: String, onRetry: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PcRawText(
            text = detail,
            size = 12.5f,
            color = TclColors.Gray2,
            modifier = Modifier.weight(1f),
            maxLines = Int.MAX_VALUE
        )
        Spacer(Modifier.width(10.dp))
        TclButton(text = retryLabel, type = TclButtonType.Normal) { onRetry() }
    }
}

@Composable
private fun ResourceListRow(
    item: ModrinthProject,
    category: String,
    onOpen: (ResourceInfo) -> Unit
) {
    val context = LocalContext.current
    val showZh = Lang.activeMode() != 1 && remember(item.slug) { EngineManager.installed(context) }
    val zhName by produceState(initialValue = "", key1 = item.slug, key2 = item.title, key3 = showZh) {
        if (showZh) {
            value = withContext(Dispatchers.Default) {
                runCatching { EngineManager.zhName(context, item.slug, item.title) }.getOrDefault("")
            }
        } else {
            value = ""
        }
    }
    val title = zhName.ifBlank { item.title }
    val baseSub = if (item.description.isNotEmpty()) {
        item.description
    } else {
        String.format(Locale.ROOT, Lang.translate("下载量 %s"), item.downloads.toString())
    }
    val sub = if (title != item.title) item.title + " · " + baseSub else baseSub
    val type = item.projectTypeOr(category)
    val iconUrl = item.iconUrl

    TclListItem(
        icon = { ResourceIcon(iconUrl, 30.dp, 6.dp) },
        title = title,
        info = sub,
        height = 46.dp,
        onClick = {
            val ins = InstanceStore.selected
            val targetVersion = if (ins != null) ResourceDetailService.instanceVanillaVersion(ins) else ""
            val rawLoader = ins?.loader.orEmpty().lowercase(Locale.ROOT)
            val targetLoader = if (rawLoader in listOf("forge", "fabric", "quilt", "neoforge")) rawLoader else ""
            val loaders = item.categories.map { it.lowercase(Locale.ROOT) }
                .filter { it in listOf("fabric", "forge", "quilt", "neoforge") }
                .distinct()
            onOpen(
                ResourceInfo(
                    platform = item.source.ifBlank { "modrinth" },
                    projectId = item.id.ifBlank { item.slug },
                    slug = item.slug,
                    name = title,
                    desc = item.description,
                    icon = iconUrl,
                    website = item.url,
                    downloads = item.downloads,
                    projectType = type,
                    resourceType = type,
                    targetVersion = targetVersion,
                    targetLoader = targetLoader,
                    loaders = loaders
                )
            )
        }
    )
}

private fun ModrinthProject.projectTypeOr(category: String): String =
    ResourceInfo.categoryToType(category).let { if (category == "收藏夹") {
        when (classId) {
            4471 -> "modpack"
            6945 -> "datapack"
            12 -> "resourcepack"
            6552 -> "shader"
            17 -> "world"
            else -> "mod"
        }
    } else it }

@Composable
private fun ResourceIcon(url: String, size: androidx.compose.ui.unit.Dp, corner: androidx.compose.ui.unit.Dp) {
    if (url.startsWith("http")) {
        RemoteIcon(url, size, R.drawable.no_icon, corner)
    } else {
        TclPic(
            if (url.isBlank()) R.drawable.no_icon else R.drawable.no_icon,
            size,
            Modifier.clip(RoundedCornerShape(corner))
        )
    }
}

@Composable
private fun FavoritesContent(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenResource: (ResourceInfo) -> Unit
) {
    val context = LocalContext.current
    val favs = FavoriteStore.items
    if (favs.isEmpty()) {
        GlassCard(title = Lang.translate("资源收藏夹")) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 46.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TclIcon(TclIcons.heart, 38.dp, TclColors.Gray4)
                TclText("收藏夹是空的", 18f, TclColors.Text, FontWeight.Bold)
                TclText(
                    "在资源详情页点击收藏，之后就能在这里快速找到。",
                    12.5f,
                    TclColors.Gray2
                )
            }
        }
        return
    }

    GlassCard(
        title = Lang.translate("资源收藏夹 · ") + favs.size.toString(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
        spacing = 0.dp
    ) {
        favs.forEach { f ->
            val type = ResourceInfo.categoryToType(f.category)
            val sub = Lang.translate(ResourceInfo.typeLabel(type)) +
                (if (f.description.isEmpty()) "" else " · " + f.description)
            val info = ResourceInfo(
                platform = f.source.ifBlank { "modrinth" },
                projectId = f.id.ifBlank { f.slug },
                slug = f.slug,
                name = f.title.ifBlank { f.slug },
                desc = f.description,
                icon = f.iconUrl,
                projectType = type,
                resourceType = type,
                downloads = f.downloads
            )
            TclListItem(
                icon = { ResourceIcon(f.iconUrl, 34.dp, 6.dp) },
                title = f.title.ifBlank { f.slug },
                info = sub,
                height = 48.dp,
                onClick = { onOpenResource(info) },
                actions = {
                    TclIconButton(TclIcons.info, 28.dp, 14.dp) { onOpenResource(info) }
                    TclIconButton(TclIcons.external_link, 28.dp, 14.dp) {
                        val url = info.websiteOf()
                        runCatching {
                            context.startActivity(
                                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                            )
                        }.onFailure { onToast(Lang.translate("无法打开网页"), url) }
                    }
                    TclIconButton(TclIcons.trash_2, 28.dp, 14.dp) {
                        FavoriteStore.removeAll(listOf(f.id))
                        onToast(Lang.translate("已取消收藏"), f.title)
                    }
                }
            )
        }
    }
}
