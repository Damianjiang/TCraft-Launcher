package top.tcraft.launcher.ui.pages

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tcraft.launcher.DownloadMonitor
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.CurseForgeService
import top.tcraft.launcher.FavoriteStore
import top.tcraft.launcher.ForgeInstaller
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.ModrinthProject
import top.tcraft.launcher.ModrinthService
import top.tcraft.launcher.R
import top.tcraft.launcher.RemoteVersion
import top.tcraft.launcher.VersionRepository
import top.tcraft.launcher.model.McVersion
import top.tcraft.launcher.model.ResourceItem
import top.tcraft.launcher.model.SampleData
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.KVRow
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.PageHeader
import top.tcraft.launcher.ui.components.SearchField
import top.tcraft.launcher.ui.components.PageEnterBlock
import top.tcraft.launcher.ui.components.SideNavItem
import top.tcraft.launcher.ui.components.SidebarScaffold
import top.tcraft.launcher.ui.components.SidebarLabel
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclDropdown
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclLoadCard
import top.tcraft.launcher.ui.components.TclPic
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclInputField
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.TclColors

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
    val pageScroll = rememberScrollState()
    LaunchedEffect(category) {
        detailProject = null
        installVersion = null
        detailCategory = category
    }
    BackHandler(enabled = installVersion != null) { installVersion = null }
    LaunchedEffect(detailProject) { pageScroll.scrollTo(0) }
    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val sideWidth = if (maxWidth < 560.dp) 136.dp else 160.dp
            val edge = 25.dp
            SidebarScaffold(sideWidth, sidebar = {
                    Spacer(Modifier.height(12.dp))
                    SideNavItem("原版游戏", TclIcons.box, selected = category == "原版游戏", height = 36.dp) {
                        onCategory("原版游戏")
                    }
                    SidebarLabel("社区资源", Modifier.padding(top = 20.dp, bottom = 2.dp))
                    SampleData.resourceCategories.forEach { cat ->
                        val icon = when (cat) {
                            "Mod" -> TclIcons.puzzle
                            "整合包" -> TclIcons.packageIcon
                            "数据包" -> TclIcons.file_box
                            "资源包" -> TclIcons.image
                            "光影包" -> TclIcons.sun
                            "世界" -> TclIcons.earth
                            else -> TclIcons.heart
                        }
                        SideNavItem(cat, icon, selected = category == cat, height = 36.dp) {
                            onCategory(cat)
                        }
                    }
                }) {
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
                                VanillaContent(showDialog, onToast) { installVersion = it }
                            }
                        } else {
                            ResourceContent(category, showDialog, onToast) { item, type ->
                                detailProject = item
                                detailCategory = type
                            }
                        }
                    }
                }
            }
        }
        if (InstallManager.running) {
            DownloadTaskBar(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            )
        }
    }
}

@Composable
private fun VanillaContent(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onSelectInstall: (RemoteVersion) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var versions by remember { mutableStateOf<List<RemoteVersion>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var downloading by remember { mutableStateOf(if (InstallManager.running) InstallManager.versionId else null) }

    LaunchedEffect(InstallManager.running) {
        if (InstallManager.running) downloading = InstallManager.versionId
    }

    LaunchedEffect(InstallManager.completedAt) {
        val result = InstallManager.lastResult ?: return@LaunchedEffect
        if (downloading != null) {
            if (!result.success) {
                showDialog(TclDialog.Info(result.title, result.message))
            } else {
                onToast(result.title, result.message)
            }
            downloading = null
        }
    }

    LaunchedEffect(reload) {
        loading = true
        error = null
        runCatching { VersionRepository.loadVersions() }
            .onSuccess { versions = it }
            .onFailure { error = it.message ?: "网络请求失败" }
        loading = false
    }

    fun startInstall(version: RemoteVersion, type: String, loaderVersion: String? = null) {
        if (InstallManager.running) {
            onToast("正在安装", "请等待当前版本安装完成")
            return
        }
        downloading = version.id
        if (!InstallManager.start(context, version, type, loaderVersion)) {
            downloading = null
        }
    }

    fun install(version: RemoteVersion) {
        onSelectInstall(version)
    }

    if (loading) {
        TclLoadCard("版本列表", "正在从镜像站获取版本列表…")
        return
    }
    if (error != null) {
        GlassCard(title = "版本列表") {
            TclText("获取失败：$error", 12f, TclColors.RedDark, lineHeight = 18f)
            Spacer(Modifier.height(8.dp))
            TclButton("重试", TclButtonType.Theme, Modifier.height(28.dp)) { reload++ }
        }
        return
    }

    val installed = InstanceStore.instances.map { it.version }.toSet()
    val latest = listOfNotNull(
        versions.firstOrNull { it.group == "正式版" },
        versions.firstOrNull { it.group == "预览版" }
    )
    GlassCard(title = "最新版本", contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp)) {
        latest.forEach { version ->
            VersionRow(version, highlighted = true, installed = version.id in installed) { install(version) }
            Spacer(Modifier.height(3.dp))
        }
    }
    Spacer(Modifier.height(15.dp))
    VersionGroup("正式版", versions.filter { it.group == "正式版" }, initiallyOpen = false, installed = installed, onDownload = ::install)
    Spacer(Modifier.height(15.dp))
    VersionGroup("预览版", versions.filter { it.group == "预览版" }, initiallyOpen = false, installed = installed, onDownload = ::install)
    Spacer(Modifier.height(15.dp))
    VersionGroup("远古版", versions.filter { it.group == "远古版" }, initiallyOpen = false, installed = installed, onDownload = ::install)
    val aprilFools = versions.filter { it.group == "愚人节版" }
    if (aprilFools.isNotEmpty()) {
        Spacer(Modifier.height(15.dp))
        VersionGroup("愚人节版", aprilFools, initiallyOpen = false, installed = installed, onDownload = ::install)
    }
    Spacer(Modifier.height(8.dp))
}

private data class LoaderSpec(
    val type: String,
    val title: String,
    val description: String,
    val supported: Boolean = true
)

private val loaderSpecs = listOf(
    LoaderSpec("原版", "原版", "只安装 Minecraft 本体，不附加任何加载器。"),
    LoaderSpec("Forge", "Forge", "适合大多数 Forge 模组整合包。"),
    LoaderSpec("NeoForge", "NeoForge", "适用于较新版本的 NeoForge 模组。"),
    LoaderSpec("Fabric", "Fabric", "轻量加载器，适合 Fabric 模组。"),
    LoaderSpec("Quilt", "Quilt", "Fabric 生态的衍生加载器。"),
    LoaderSpec("LegacyFabric", "Legacy Fabric", "Android 端暂未接入 Legacy Fabric 安装器。", false),
    LoaderSpec("FabricAPI", "Fabric API", "请到 Mod 资源页搜索 Fabric API，并安装到对应实例。", false),
    LoaderSpec("OptiFine", "OptiFine", "OptiFine 安装器依赖桌面 Java 流程，Android 端暂不支持。", false),
    LoaderSpec("OptiFabric", "OptiFabric", "需要先安装 OptiFine，Android 端暂不支持。", false),
    LoaderSpec("LiteLoader", "LiteLoader", "LiteLoader 安装器未适配 Android，暂不支持。", false),
    LoaderSpec("Cleanroom", "Cleanroom", "Cleanroom 安装器仅支持桌面环境，暂不支持。", false),
    LoaderSpec("LabyMod", "LabyMod", "LabyMod 安装器仅提供桌面版本，暂不支持。", false)
)

@Composable
private fun VersionInstallPage(
    version: RemoteVersion,
    onBack: () -> Unit,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    var seenCompletedAt by remember { mutableStateOf(InstallManager.completedAt) }
    var instanceName by remember(version.id) { mutableStateOf(version.id) }
    LaunchedEffect(InstallManager.completedAt) {
        val at = InstallManager.completedAt
        if (at <= seenCompletedAt) return@LaunchedEffect
        seenCompletedAt = at
        InstallManager.lastResult?.let {
            if (!it.success) showDialog(TclDialog.Info(it.title, it.message))
            else onToast(it.title, it.message)
        }
    }
    GlassCard(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclIconButton(TclIcons.arrow_left, 30.dp, 16.dp, TclColors.TextSecondary) { onBack() }
            Spacer(Modifier.width(6.dp))
            TclPic(R.drawable.grass, 30.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                TclInputField(instanceName, "实例名称（必填）", Modifier.fillMaxWidth()) { instanceName = it }
                Spacer(Modifier.height(3.dp))
                TclText(
                    if (instanceName.isBlank()) "名称不能为空" else "Minecraft ${version.id} · ${version.group}",
                    10.5f,
                    if (instanceName.isBlank()) TclColors.RedDark else TclColors.TextTertiary,
                    maxLines = 1
                )
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    PageHeader("安装 ${version.id}", "选择加载器与版本，安装到当前游戏目录。")
    Spacer(Modifier.height(8.dp))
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
    TclText(
        "Android 端只提供能够真实完成安装的加载器；桌面专用安装器不会显示成可点击的假入口。",
        10.5f,
        TclColors.TextTertiary,
        lineHeight = 15f
    )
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
    if (!spec.supported) {
        GlassCard(title = spec.title) {
            TclText(spec.description, 11.5f, TclColors.TextTertiary, lineHeight = 16f)
        }
        return
    }
    var expanded by remember(spec.type, version.id) { mutableStateOf(false) }
    var versions by remember(spec.type, version.id) { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember(spec.type, version.id) { mutableStateOf(false) }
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
            if (spec.type == "Forge" || spec.type == "NeoForge") {
                ForgeInstaller.loaderVersions(version.id, spec.type)
            } else {
                VersionRepository.loaderVersions(version, spec.type)
            }
        }.onSuccess {
            versions = it
            selected = it.firstOrNull()
        }.onFailure {
            versions = emptyList()
            error = it.message ?: "无法获取版本列表"
        }
        loading = false
    }

    fun install(loaderVersion: String?) {
        if (InstallManager.running) {
            onToast("正在安装", "请等待当前安装任务完成")
            return
        }
        if (instanceName.isBlank()) {
            onToast("请输入实例名称", "实例名称不能为空")
            return
        }
        if (InstanceStore.instances.any { it.name == instanceName.trim() }) {
            onToast("实例名称已存在", "换一个名称，或先删除同名实例")
            return
        }
        if (InstallManager.start(context, version, spec.type, loaderVersion, instanceName)) {
            onToast("已开始安装", "${spec.title} ${loaderVersion ?: ""}".trim())
        }
    }

    GlassCard(
        title = spec.title,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (versions.isNotEmpty() && expanded) {
                    TclText("${versions.size} 个", 10.5f, TclColors.TextTertiary)
                    Spacer(Modifier.width(6.dp))
                }
                TclIcon(
                    if (expanded) TclIcons.chevron_down else TclIcons.chevron_right,
                    14.dp,
                    TclColors.TextSecondary
                )
            }
        },
        onHeaderClick = {
            if (spec.type == "原版") {
                install(null)
            } else {
                expanded = !expanded
            }
        }
    ) {
        TclText(spec.description, 11.5f, TclColors.TextTertiary, lineHeight = 16f)
        if (spec.type == "原版") {
            Spacer(Modifier.height(8.dp))
            TclButton("安装原版 ${version.id}", TclButtonType.Theme, Modifier.height(30.dp), enabled = !InstallManager.running) {
                install(null)
            }
            return@GlassCard
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            when {
                loading -> {
                    TclLoadCard(spec.title, "拉取版本清单…")
                }
                error != null -> {
                    TclText("获取失败：$error", 11f, TclColors.RedDark, lineHeight = 15f)
                    Spacer(Modifier.height(5.dp))
                    TclButton("重试", TclButtonType.Normal, Modifier.height(26.dp)) { reload++ }
                }
                versions.isEmpty() -> TclText("该 Minecraft 版本没有可用的 ${spec.title}。", 11f, TclColors.TextTertiary)
                else -> {
                    val pageSize = 10
                    val pages = (versions.size + pageSize - 1) / pageSize
                    val safePage = page.coerceIn(0, (pages - 1).coerceAtLeast(0))
                    val visible = versions.drop(safePage * pageSize).take(pageSize)
                    visible.forEachIndexed { index, loaderVersion ->
                        val chosen = selected == loaderVersion
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (chosen) TclColors.AccentPale2.copy(alpha = 0.30f) else Color.Transparent)
                                .clickNoRipple { selected = loaderVersion }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TclIcon(
                                if (chosen) TclIcons.check else TclIcons.file_box,
                                14.dp,
                                if (chosen) TclColors.Green else TclColors.TextTertiary
                            )
                            Spacer(Modifier.width(7.dp))
                            TclText(loaderVersion, 11.5f, TclColors.Text, maxLines = 1)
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
                            selected?.let { "已选择 ${spec.title} $it" } ?: "请选择一个 ${spec.title} 版本",
                            10.5f,
                            TclColors.TextTertiary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        TclButton(
                            if (InstallManager.running) "正在安装…" else "安装",
                            TclButtonType.Highlight,
                            Modifier.height(28.dp),
                            enabled = !InstallManager.running && selected != null
                        ) {
                            install(selected)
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
        animationSpec = androidx.compose.animation.core.tween(200),
        label = "groupChevron"
    )
    GlassCard {
        Row(
            Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clickNoRipple { open = !open },
            verticalAlignment = Alignment.CenterVertically
        ) {
            TclText(title, 13f, TclColors.Text, FontWeight.Bold, modifier = Modifier.weight(1f))
            TclText("${versions.size} 个", 10.5f, TclColors.TextTertiary)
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
            enter = androidx.compose.animation.expandVertically(
                androidx.compose.animation.core.tween(220)
            ) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)),
            exit = androidx.compose.animation.shrinkVertically(
                androidx.compose.animation.core.tween(180)
            ) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))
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
private fun VersionRow(
    version: RemoteVersion,
    highlighted: Boolean,
    installed: Boolean,
    onDownload: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(if (highlighted) 44.dp else 42.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (highlighted) TclColors.AccentPale2.copy(alpha = 0.28f) else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclPic(
            if (version.snapshot) R.drawable.commandblock else R.drawable.grass,
            30.dp
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            TclText(version.id, 14f, TclColors.Text, FontWeight.SemiBold, maxLines = 1)
            TclText(
                version.note.ifBlank { "${version.group} · ${VersionRepository.formatTime(version.releaseTime)}" },
                11.5f,
                TclColors.TextSecondary,
                lineHeight = 14f,
                maxLines = 1
            )
        }
        if (installed) {
            TclIcon(TclIcons.check, 15.dp, TclColors.Green, modifier = Modifier.padding(horizontal = 6.dp))
        }
        TclIconButton(TclIcons.download, 30.dp, 15.dp, TclColors.TextSecondary, onClick = onDownload)
    }
}

@Composable
private fun ResourceContent(
    category: String,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenDetail: (ModrinthProject, String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<ModrinthProject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var page by remember(category) { mutableIntStateOf(0) }
    var hasMore by remember(category) { mutableStateOf(false) }
    var versionFilter by remember(category) { mutableStateOf("全部") }
    var loaderFilter by remember(category) { mutableStateOf("任意 Mod 加载器") }
    var tagFilter by remember(category) { mutableStateOf("全部") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val isFavorites = category == "收藏夹"
    var source by remember(category) {
        mutableStateOf(defaultResourceSource(category))
    }
    val currentVersion = InstanceStore.selected?.version?.substringBefore("-").orEmpty()
    val versionOptions = remember(currentVersion) {
        (
            listOf("全部") +
                listOfNotNull(currentVersion.takeIf { it.isNotBlank() }) +
                listOf("1.21.8", "1.21.5", "1.21.1", "1.20.6", "1.20.4", "1.20.1", "1.19.2", "1.18.2", "1.16.5", "1.12.2")
            ).distinct()
    }
    val loaderOptions = listOf("任意 Mod 加载器", "Forge", "NeoForge", "Fabric", "Quilt")
    val tagOptions = if (category == "Mod") modTagOptions else listOf(ResourceTag("全部", 0, ""))
    val pageSize = 20
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val target = InstanceStore.selected ?: InstanceStore.instances.firstOrNull()
        if (target == null) {
            onToast("请先安装游戏", "下载页安装一个版本后再导入整合包")
            return@rememberLauncherForActivityResult
        }
        onToast("正在导入整合包", target.name)
        scope.launch {
            runCatching {
                ModrinthService.importArchive(context, uri, target) { status ->
                    onToast("正在导入", status.take(40))
                }
            }.onSuccess {
                onToast("导入完成", "已写入 ${target.name}")
            }.onFailure {
                onToast("导入失败", it.message ?: "文件格式不受支持")
            }
        }
    }

    fun reloadFromFirstPage() {
        page = 0
        reload++
    }

    LaunchedEffect(category, query, page, reload, FavoriteStore.items) {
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

    LaunchedEffect(category, query, page, reload, source, versionFilter, loaderFilter, tagFilter) {
        if (isFavorites) return@LaunchedEffect
        loading = true
        error = null
        val offset = page * pageSize
        val selectedTag = tagOptions.firstOrNull { it.label == tagFilter } ?: tagOptions.first()
        val loader = if (category == "Mod" && loaderFilter != "任意 Mod 加载器") loaderFilter.lowercase() else ""
        val gameVersion = versionFilter.takeIf { it != "全部" }.orEmpty()
        runCatching {
            when (source) {
                "curseforge" -> CurseForgeService.search(
                    category, query, gameVersion, loader, selectedTag.curseForgeId, offset, pageSize
                )
                "modrinth" -> ModrinthService.search(
                    category, query, gameVersion, loader, selectedTag.modrinthSlug, offset, pageSize
                )
                else -> (
                    ModrinthService.search(
                        category, query, gameVersion, loader, selectedTag.modrinthSlug, offset, pageSize
                    ) + CurseForgeService.search(
                        category, query, gameVersion, loader, selectedTag.curseForgeId, offset, pageSize
                    )
                    ).sortedByDescending { it.downloads }
            }
        }
            .onSuccess {
                items = it
                hasMore = it.size >= pageSize
            }
            .onFailure { error = it.message ?: "无法连接资源站" }
        loading = false
    }

    GlassCard(title = if (isFavorites) "收藏夹" else "搜索 $category") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TclText("名称", 11.5f, TclColors.TextSecondary)
            Spacer(Modifier.width(8.dp))
            SearchField(query, "在 $category 中搜索", Modifier.weight(1f), height = 40.dp) {
                query = it
                reloadFromFirstPage()
            }
        }
        if (!isFavorites) {
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TclText("来源", 11.5f, TclColors.TextSecondary)
                    val sources = if (category == "世界") {
                        listOf("curseforge" to "CurseForge")
                    } else {
                        listOf("all" to "全部", "curseforge" to "CurseForge", "modrinth" to "Modrinth")
                    }
                    TclDropdown(
                        sources.map { it.second },
                        sources.indexOfFirst { it.first == source }.coerceAtLeast(0),
                        width = 110.dp
                    ) { index ->
                        source = sources.getOrNull(index)?.first ?: source
                        reloadFromFirstPage()
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TclText("版本", 11.5f, TclColors.TextSecondary)
                    TclDropdown(
                        versionOptions + "自定义版本…",
                        versionOptions.indexOf(versionFilter).let { if (it < 0) versionOptions.size else it },
                        width = 110.dp
                    ) { index ->
                        if (index == versionOptions.size) {
                            showDialog(
                                TclDialog.Input("自定义游戏版本", "例如 1.21.8 或 24w14a", versionFilter) { value ->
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
                if (category == "Mod") {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TclText("加载器", 11.5f, TclColors.TextSecondary)
                        TclDropdown(
                            loaderOptions,
                            loaderOptions.indexOf(loaderFilter).coerceAtLeast(0),
                            width = 130.dp
                        ) {
                            loaderFilter = loaderOptions.getOrElse(it) { "任意 Mod 加载器" }
                            reloadFromFirstPage()
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TclText("类型", 11.5f, TclColors.TextSecondary)
                    TclDropdown(
                        tagOptions.map { it.label },
                        tagOptions.indexOfFirst { it.label == tagFilter }.coerceAtLeast(0),
                        width = 130.dp
                    ) {
                        tagFilter = tagOptions.getOrElse(it) { tagOptions.first() }.label
                        reloadFromFirstPage()
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TclButton("搜索", TclButtonType.Theme, Modifier.weight(1f).height(30.dp)) { reloadFromFirstPage() }
                TclButton("重置条件", TclButtonType.Normal, Modifier.weight(1f).height(30.dp)) {
                    query = ""
                    versionFilter = "全部"
                    loaderFilter = "任意 Mod 加载器"
                    tagFilter = "全部"
                    source = defaultResourceSource(category)
                    reloadFromFirstPage()
                }
                if (source == "curseforge" && LauncherPrefs.settingString("SystemCurseKey").isBlank()) {
                    TclText("公共镜像", 10.5f, TclColors.TextTertiary)
                }
            }
            if (category == "整合包") {
                Spacer(Modifier.height(8.dp))
                TclButton("安装已有整合包", TclButtonType.Normal, Modifier.height(28.dp)) {
                    importPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    when {
        loading -> {
            TclLoadCard(
                "${category} 资源",
                if (source == "curseforge") "正在读取 CurseForge…" else "正在读取 Modrinth…"
            )
        }
        error != null -> {
            GlassCard {
                TclText("加载失败：$error", 12f, TclColors.RedDark, lineHeight = 18f)
                Spacer(Modifier.height(8.dp))
                TclButton("重试", TclButtonType.Theme, Modifier.height(28.dp)) { reload++ }
            }
        }
        else -> {
            TclText(
                if (query.isBlank()) {
                    "$category · 按下载量 · 第 ${page + 1} 页（本页 ${items.size} 个）"
                } else {
                    "「$query」 · 第 ${page + 1} 页（本页 ${items.size} 个）"
                },
                11f,
                TclColors.TextTertiary,
                maxLines = 1
            )
            Spacer(Modifier.height(6.dp))
            GlassCard(title = "${category} 资源") {
                if (items.isEmpty()) {
                    if (!(isFavorites && query.isBlank())) {
                        TclText("没有匹配的资源", 11.5f, TclColors.TextTertiary)
                    }
                } else {
                    items.forEachIndexed { index, item ->
                        val type = if (isFavorites) {
                            FavoriteStore.items.firstOrNull { it.id == item.id }?.category ?: "Mod"
                        } else category
                        ResourceRow(
                            item = item,
                            icon = iconFor(type)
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
                    TclIcon(TclIcons.heart, 32.dp, TclColors.TextTertiary, modifier = Modifier.align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(8.dp))
                    TclText("收藏夹是空的", 14f, TclColors.Text, FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(4.dp))
                    TclText(
                        "在 Mod、整合包、资源包或光影包里点右侧的心形图标即可收藏。",
                        11.5f,
                        TclColors.TextSecondary,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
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
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clickNoRipple(onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(TclColors.Accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            TclPic(icon, 24.dp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            TclText(item.title, 12.5f, TclColors.Text, FontWeight.SemiBold, maxLines = 1)
            TclText(
                item.description.ifBlank { "下载量 ${formatDownloads(item.downloads)}" },
                10.5f,
                TclColors.TextSecondary,
                maxLines = 1
            )
        }
        TclIcon(TclIcons.chevron_right, 14.dp, TclColors.TextTertiary)
    }
}

@Composable
private fun ResourceCard(
    item: ModrinthProject,
    icon: Int,
    modifier: Modifier,
    favorite: Boolean,
    onFavorite: () -> Unit,
    onClick: () -> Unit
) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TclColors.cardBg)
            .border(1.dp, TclColors.CardBorder, RoundedCornerShape(12.dp))
            .clickNoRipple(onClick)
            .padding(11.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(TclColors.Accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                TclPic(icon, 26.dp)
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                TclText(item.title, 13f, TclColors.Text, FontWeight.SemiBold, maxLines = 1)
                TclText(item.author.ifBlank { if (item.source == "curseforge") "CurseForge" else "Modrinth" }, 10.5f, TclColors.TextTertiary, maxLines = 1)
            }
            Box(
                Modifier
                    .size(26.dp)
                    .clickNoRipple(onFavorite),
                contentAlignment = Alignment.Center
            ) {
                TclIcon(
                    TclIcons.heart,
                    14.dp,
                    if (favorite) TclColors.Red else TclColors.TextTertiary
                )
            }
            TclIcon(TclIcons.download, 13.dp, TclColors.TextSecondary)
        }
        Spacer(Modifier.height(7.dp))
        TclText(item.description, 11f, TclColors.TextSecondary, lineHeight = 15f, maxLines = 2)
        Spacer(Modifier.height(5.dp))
        TclText("${formatDownloads(item.downloads)} 次下载", 9.5f, TclColors.TextTertiary, maxLines = 1)
    }
}

@Composable
private fun DownloadTaskBar(modifier: Modifier = Modifier) {
    val progress = InstallManager.progress
    val status = InstallManager.status
    var stats by remember { mutableStateOf(DownloadMonitor.Stats()) }
    LaunchedEffect(InstallManager.running) {
        while (InstallManager.running) {
            stats = DownloadMonitor.snapshot()
            delay(250L)
        }
    }
    GlassCard(
        modifier = modifier.widthIn(max = 620.dp),
        title = "正在安装 ${InstallManager.versionId.orEmpty()}"
    ) {
        TclProgress(progress, Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclText(status, 11.5f, TclColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 1)
            TclText("${(progress * 100).toInt()}%", 11.5f, TclColors.TextSecondary)
            Spacer(Modifier.width(8.dp))
            TclButton("取消", TclButtonType.Normal, Modifier.height(24.dp)) {
                InstallManager.cancel()
            }
        }
        if (stats.bytes > 0L || stats.active > 0) {
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TclText(
                    "已下载 ${DownloadMonitor.formatBytes(stats.bytes)} / " +
                        if (stats.total > 0L) DownloadMonitor.formatBytes(stats.total) else "未知",
                    10.5f,
                    TclColors.TextSecondary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
                TclText("${DownloadMonitor.formatBytes(stats.speed)}/秒", 10.5f, TclColors.TextSecondary)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TclText(
                    if (stats.filesTotal > 0) "文件 ${stats.filesDone}/${stats.filesTotal} · 并发 ${stats.active}" else "正在获取文件列表",
                    10.5f,
                    TclColors.TextTertiary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
                TclText("剩余 ${DownloadMonitor.formatEta(stats.remainingSeconds)}", 10.5f, TclColors.TextTertiary)
            }
        }
    }
}

private fun formatDownloads(value: Long): String = when {
    value >= 1_000_000 -> String.format("%.1fM", value / 1_000_000f)
    value >= 1_000 -> String.format("%.1fK", value / 1_000f)
    else -> value.toString()
}
