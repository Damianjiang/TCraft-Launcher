package top.tcraft.launcher.ui.pages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.GameLauncher
import top.tcraft.launcher.HistoryStore
import top.tcraft.launcher.InstanceBackup
import top.tcraft.launcher.InstanceConfig
import top.tcraft.launcher.InstanceFiles
import top.tcraft.launcher.InstancePaths
import top.tcraft.launcher.InstanceShortcut
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.ModrinthService
import top.tcraft.launcher.R
import top.tcraft.launcher.RendererPolicy
import top.tcraft.launcher.ServerList
import top.tcraft.launcher.SafImporter
import top.tcraft.launcher.model.Instance
import top.tcraft.launcher.model.ModItem
import top.tcraft.launcher.model.SampleData
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.AutoCascadeContent
import top.tcraft.launcher.ui.components.DialogTitle
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.EmptyHint
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.KVRow
import top.tcraft.launcher.ui.components.PageHeader
import top.tcraft.launcher.ui.components.PageEnterBlock
import top.tcraft.launcher.ui.components.SearchField
import top.tcraft.launcher.ui.components.SettingRow
import top.tcraft.launcher.ui.components.SideNavItem
import top.tcraft.launcher.ui.components.SidebarScaffold
import top.tcraft.launcher.ui.components.SidebarLabel
import top.tcraft.launcher.ui.components.SliderRow
import top.tcraft.launcher.ui.components.Tag
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclCheckbox
import top.tcraft.launcher.ui.components.TclDropdown
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclLoadCard
import top.tcraft.launcher.ui.components.TclPic
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclSwitch
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.components.tclPress
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration
import top.tcraft.launcher.ui.theme.tclText

@Composable
fun InstancePage(
    selected: Instance?,
    onSelect: (Instance) -> Unit,
    selectMode: Boolean = false,
    onVersionChosen: () -> Unit = {},
    onOpenDetail: (Instance) -> Unit,
    onOpenDownload: () -> Unit,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("最近游玩") }
    val sortOptions = listOf("最近游玩", "名称 A→Z", "版本 新→旧", "安装时间")
    var gridView by remember { mutableStateOf(false) }
    var collectionFilter by remember { mutableStateOf("") }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val storageRoot = top.tcraft.launcher.GamePaths.root(context).absolutePath
    val gameRoot = selected?.gameDir?.takeIf { it.isNotBlank() } ?: storageRoot
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val target = InstanceStore.selected ?: InstanceStore.instances.firstOrNull()
        if (target == null) {
            onToast("请先安装游戏", "下载页安装一个版本后再导入")
            return@rememberLauncherForActivityResult
        }
        onToast("正在导入", "文件较大时需要几分钟")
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
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val root = java.io.File(gameRoot)
        onToast("正在导入游戏目录", "复制 versions、libraries、assets 与存档")
        scope.launch {
            runCatching {
                SafImporter.importTree(context, uri, root) { status ->
                    onToast("正在导入", status)
                }
            }.onSuccess { count ->
                withContext(Dispatchers.IO) { InstanceStore.syncInstalled(root.absolutePath) }
                onToast("游戏目录导入完成", "$count 个文件，已同步版本列表")
            }.onFailure {
                onToast("导入失败", it.message ?: "无法读取所选目录")
            }
        }
    }

    var pendingBackup by remember { mutableStateOf<Instance?>(null) }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val target = pendingBackup
        pendingBackup = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        onToast("正在备份", target.name)
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        InstanceBackup.backup(context, target, output)
                    } ?: throw IllegalStateException("无法写入备份文件")
                }
            }.onSuccess { count -> onToast("备份完成", "$count 个文件") }
                .onFailure { onToast("备份失败", it.message ?: "无法创建备份") }
        }
    }

    fun startGame(instance: Instance) {
        onSelect(instance)
        GameLauncher.launch(context, instance) { error, logPath ->
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (error != null) {
                    showDialog(TclDialog.Info("无法启动游戏", "$error\n\n日志：${logPath.ifBlank { "未生成" }}"))
                } else {
                    onToast("游戏已启动", "日志：${logPath.substringAfterLast('/')}")
                }
            }
        }
    }

    fun runInstanceMenu(instance: Instance, action: String) {
        when (action) {
            "play" -> {
                if (selectMode) {
                    onSelect(instance)
                    onVersionChosen()
                } else {
                    startGame(instance)
                }
            }
            "settings" -> {
                onSelect(instance)
                onOpenDetail(instance)
            }
            "favorite" -> {
                InstanceStore.toggleFavorite(instance)
                onToast(
                    if (instance.favorite) "已取消收藏" else "已加入收藏",
                    instance.name
                )
            }
            "rename" -> showDialog(
                TclDialog.Input("重命名实例", "新的实例名称", instance.name) { value ->
                    val clean = value.trim()
                    if (clean.isNotEmpty()) {
                        if (InstanceStore.rename(instance, clean)) {
                            onToast("已重命名", clean)
                        } else {
                            onToast("无法重命名", "名称为空、已存在或隔离目录无法迁移")
                        }
                    }
                }
            )
            "duplicate" -> showDialog(
                TclDialog.Input("复制实例", "新实例会复制版本配置，共用目录不会复制存档。", "${instance.name} 副本") { value ->
                    if (InstanceStore.duplicate(instance, value)) {
                        onToast("已复制实例", value.trim())
                    } else {
                        onToast("无法复制实例", "名称为空或已存在")
                    }
                }
            )
            "backup" -> {
                pendingBackup = instance
                backupPicker.launch("TCraft-${instance.name}-${System.currentTimeMillis()}.zip")
            }
            "exportpack" -> scope.launch {
                onToast("正在导出整合包", instance.name)
                val result = withContext(Dispatchers.IO) {
                    runCatching { InstanceFiles.exportZip(context, instance, true) }
                }
                result.onSuccess { file ->
                    if (InstanceFiles.share(context, file, "application/zip")) {
                        onToast("已导出整合包", file.name)
                    } else {
                        onToast("导出完成", file.absolutePath)
                    }
                }.onFailure {
                    onToast("导出失败", it.message ?: "未知错误")
                }
            }
            "icon" -> {
                val icons = listOf(R.drawable.grass, R.drawable.anvil, R.drawable.goldblock, R.drawable.commandblock, R.drawable.cobblestone, R.drawable.egg)
                val labels = listOf("草方块", "铁砧", "金块", "命令方块", "圆石", "鸡蛋")
                showDialog(
                    TclDialog.Choice("更换图标", labels, icons.indexOf(instance.icon).coerceAtLeast(0)) { index ->
                        val icon = icons.getOrNull(index) ?: return@Choice
                        InstanceStore.updateIcon(instance, icon)
                        onToast("图标已更换", labels.getOrElse(index) { "" })
                    }
                )
            }
            "color" -> {
                val labels = listOf("无标签", "红色", "橙色", "黄色", "绿色", "蓝色", "紫色")
                showDialog(
                    TclDialog.Choice("颜色标签", labels, instance.colorTag.coerceIn(0, labels.lastIndex)) { index ->
                        InstanceStore.updateColor(instance, index)
                        onToast("颜色标签已更新", labels.getOrElse(index) { "无标签" })
                    }
                )
            }
            "collection" -> showDialog(
                TclDialog.Input(
                    "加入合集",
                    "输入合集名称；留空表示移出合集。",
                    instance.collection
                ) { value ->
                    InstanceStore.updateCollection(instance, value)
                    onToast(
                        if (value.isBlank()) "已移出合集" else "已加入合集",
                        value.ifBlank { instance.name }
                    )
                }
            )
            "folder" -> {
                val dir = runCatching { InstancePaths.dataDir(instance) }.getOrNull()
                val opened = dir != null && runCatching {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", dir)
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "resource/folder")
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                    true
                }.getOrDefault(false)
                if (!opened) onToast("实例目录", dir?.absolutePath ?: "目录不存在")
            }
            "shortcut" -> {
                if (InstanceShortcut.request(context, instance)) {
                    onToast("已创建桌面快捷方式", instance.name)
                } else {
                    onToast("无法创建快捷方式", "桌面可能不支持固定快捷方式")
                }
            }
            "delete" -> showDialog(
                TclDialog.Confirm(
                    "删除实例",
                    "确定要删除实例「${instance.name}」吗？\n只删除实例配置，不会删除账户与存档。",
                    "删除",
                    true
                ) {
                    InstanceStore.remove(instance)
                    onToast("实例已删除", instance.name)
                }
            )
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 760.dp
        val sideWidth = minOf(300.dp, maxOf(138.dp, maxWidth - 320.dp))
        SidebarScaffold(
            sideWidth,
            PaddingValues(start = 12.dp, top = 16.dp, end = 12.dp, bottom = 14.dp),
            sidebar = {
                Column(
                    Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .verticalScroll(rememberScrollState())
                ) {
                SidebarLabel(
                    "文件夹列表",
                    alpha = 0.85f,
                    contentPadding = PaddingValues(start = 4.dp, bottom = 8.dp)
                )
                SideNavItem(
                    title = "我的世界",
                    icon = TclIcons.folder_open,
                    selected = true,
                    subtitle = gameRoot,
                    height = 40.dp
                ) { }
                Spacer(Modifier.height(2.dp))
                SidebarLabel(
                    "添加或导入",
                    Modifier.padding(top = 18.dp),
                    alpha = 0.85f,
                    contentPadding = PaddingValues(start = 4.dp, bottom = 6.dp)
                )
                SideNavItem("查看游戏目录", TclIcons.folder_plus, subtitle = "浏览并分享实例文件", height = 38.dp) {
                    showDialog(TclDialog.FileBrowser("游戏目录", gameRoot))
                }
                SideNavItem("导入整合包", TclIcons.package_plus, subtitle = "支持 .mrpack 与 .zip", height = 38.dp) {
                    importPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                }
                SideNavItem("导入游戏目录", TclIcons.folder_plus, subtitle = "选择 .minecraft 或游戏根目录", height = 38.dp) {
                    folderPicker.launch(null)
                }
                Column(
                    Modifier.padding(
                        start = 4.dp,
                        end = 4.dp,
                        top = 14.dp,
                        bottom = 8.dp
                    )
                ) {
                    TclText("游戏目录", 10.5f, TclColors.TextTertiary, maxLines = 1)
                    TclText(
                        gameRoot,
                        8.5f,
                        TclColors.TextTertiary,
                        lineHeight = 11f
                    )
                }
                }
            }) {

            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val pad = 25.dp
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(start = pad, end = pad, top = 14.dp, bottom = 14.dp)
                ) {
                    PageEnterBlock(0) {
                        Column(Modifier.padding(bottom = 4.dp)) {
                            val toolsRow: @Composable () -> Unit = {
                                Row(
                                    Modifier
                                        .height(32.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(TclColors.cardBg)
                                        .padding(horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TclIconButton(TclIcons.refresh_cw, 30.dp, 14.dp) {
                                        InstanceStore.reload()
                                        onToast("已刷新", "实例列表")
                                    }
                                    TclIconButton(TclIcons.download, 30.dp, 14.dp, onClick = onOpenDownload)
                                    TclIconButton(TclIcons.packageIcon, 30.dp, 14.dp) {
                                        importPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                                    }
                                    TclIconButton(TclIcons.folder_open, 30.dp, 14.dp) {
                                        showDialog(TclDialog.FileBrowser("游戏目录", gameRoot))
                                    }
                                    TclIconButton(if (gridView) TclIcons.list else TclIcons.grid_2x2, 30.dp, 14.dp) {
                                        gridView = !gridView
                                    }
                                }
                            }
                            if (narrow) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SearchField(query, "搜索实例", Modifier.weight(1f), height = 36.dp) { query = it }
                                    TclDropdown(
                                        sortOptions,
                                        sortOptions.indexOf(sort).coerceAtLeast(0),
                                        Modifier.width(116.dp).height(32.dp)
                                    ) { index -> sort = sortOptions.getOrElse(index) { sortOptions.first() } }
                                }
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    toolsRow()
                                }
                            } else {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SearchField(query, "搜索实例", Modifier.width(260.dp), height = 40.dp) { query = it }
                                    TclDropdown(
                                        sortOptions,
                                        sortOptions.indexOf(sort).coerceAtLeast(0),
                                        Modifier.width(116.dp).height(32.dp)
                                    ) { index -> sort = sortOptions.getOrElse(index) { sortOptions.first() } }
                                    toolsRow()
                                }
                            }
                        }
                    }
                    PageEnterBlock(1) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CollectionChip(
                                text = "全部",
                                selected = collectionFilter.isEmpty(),
                                onSelect = { collectionFilter = "" }
                            )
                            listOf("收藏", "模组").forEach { name ->
                                CollectionChip(
                                    text = name,
                                    selected = collectionFilter == name,
                                    onSelect = { collectionFilter = name }
                                )
                            }
                            InstanceStore.instances.map { it.collection }.filter { it.isNotBlank() }
                                .distinct()
                                .forEach { name ->
                                    CollectionChip(
                                        text = name,
                                        selected = collectionFilter == name,
                                        onSelect = { collectionFilter = name }
                                    )
                                }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    PageEnterBlock(2, Modifier.fillMaxWidth().weight(1f)) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(TclColors.cardBg)
                                .verticalScroll(rememberScrollState())
                                .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 8.dp)
                        ) {
                        val searched = InstanceStore.instances.filter {
                            query.isEmpty() || it.name.contains(query, ignoreCase = true)
                        }
                        val visible = when (collectionFilter) {
                            "收藏" -> searched.filter { it.favorite }
                            "模组" -> searched.filter { it.loader != "原版" }
                            else -> searched.filter { collectionFilter.isBlank() || it.collection == collectionFilter }
                        }.let { list ->
                            when (sort) {
                                "名称 A→Z" -> list.sortedBy { it.name.lowercase() }
                                "版本 新→旧" -> list.sortedWith(
                                    compareByDescending<Instance> { versionWeight(it.version) }
                                        .thenByDescending { it.version }
                                )
                                "安装时间" -> list.sortedByDescending { it.installedAt }
                                else -> list.sortedByDescending { if (it.lastPlayed.startsWith("20")) it.lastPlayed else "" }
                            }
                        }
                        if (gridView) {
                            visible.chunked(2).forEach { rowItems ->
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { ins ->
                                        InstanceGridCard(
                                            instance = ins,
                                            selected = selected?.name == ins.name,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                onSelect(ins)
                                                if (selectMode) {
                                                    onToast("版本选择", "已选择 ${ins.name}")
                                                    onVersionChosen()
                                                } else {
                                                    onOpenDetail(ins)
                                                }
                                            }
                                        )
                                    }
                                    if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                        if (!gridView) {
                        val modded = visible.filter { it.loader != "原版" }
                        val normal = visible.filter { it.loader == "原版" }
                        if (modded.isNotEmpty()) {
                            GroupHeader("可安装 Mod · ${modded.size}")
                            modded.forEach { ins ->
                                InstanceRow(
                                    instance = ins,
                                    selected = selected?.name == ins.name,
                                    onClick = {
                                        onSelect(ins)
                                        if (selectMode) {
                                            onToast("版本选择", "已选择 ${ins.name}")
                                            onVersionChosen()
                                        } else {
                                            onOpenDetail(ins)
                                        }
                                    },
                                    onMenuAction = { action -> runInstanceMenu(ins, action) }
                                )
                            }
                        }
                        if (normal.isNotEmpty()) {
                            GroupHeader("未分类 · ${normal.size}")
                            normal.forEach { ins ->
                                InstanceRow(
                                    instance = ins,
                                    selected = selected?.name == ins.name,
                                    onClick = {
                                        onSelect(ins)
                                        if (selectMode) {
                                            onToast("版本选择", "已选择 ${ins.name}")
                                            onVersionChosen()
                                        } else {
                                            onOpenDetail(ins)
                                        }
                                    },
                                    onMenuAction = { action -> runInstanceMenu(ins, action) }
                                )
                                Spacer(Modifier.height(1.dp))
                            }
                        }
                        }
                        if (visible.isEmpty()) {
                            EmptyHint("没有匹配的实例")
                        }
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun InstanceGridCard(
    instance: Instance,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .height(96.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) TclColors.Accent.copy(alpha = 0.16f) else TclColors.cardBg)
            .clickNoRipple(onClick = onClick)
            .padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(7.dp)).background(TclColors.fieldBg),
                contentAlignment = Alignment.Center
            ) {
                TclPic(instance.icon, 30.dp)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                TclText(instance.name, 11.5f, TclColors.Text, FontWeight.Bold, maxLines = 1)
                TclText(instance.version, 8.8f, TclColors.TextTertiary, maxLines = 1)
            }
            if (instance.favorite) TclIcon(TclIcons.heart_filled, 13.dp, TclColors.Accent)
        }
        Spacer(Modifier.height(7.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tag(instance.loader, if (instance.loader == "原版") TclColors.TextTertiary else TclColors.Accent)
            Spacer(Modifier.weight(1f))
            TclText(
                instance.lastPlayed.take(16),
                8.2f,
                TclColors.TextTertiary,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun instanceTagColor(tag: Int): Color = when (tag) {
    1 -> Color(0xFFE53935)
    2 -> Color(0xFFFB8C00)
    3 -> Color(0xFFFDD835)
    4 -> Color(0xFF43A047)
    5 -> Color(0xFF1E88E5)
    6 -> Color(0xFF8E24AA)
    else -> Color.Transparent
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CollectionChip(
    text: String,
    selected: Boolean,
    onSelect: () -> Unit,
    onRename: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    var menu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box {
        Box(
            Modifier
                .height(25.dp)
                .tclPress(pressed, 0.94f)
                .shadow(if (selected) 2.dp else 0.dp, RoundedCornerShape(13.dp))
                .clip(RoundedCornerShape(13.dp))
                .background(if (selected) TclColors.Accent else TclColors.cardBg)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onSelect,
                    onLongClick = {
                        if (onRename != null || onDelete != null) {
                            if (LauncherPrefs.haptics) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            menu = true
                        }
                    }
                )
                .padding(start = 13.dp, end = 13.dp, top = 4.dp, bottom = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            TclText(
                text,
                12.5f,
                if (selected) Color.White else TclColors.Text,
                maxLines = 1,
                modifier = Modifier.widthIn(max = 160.dp)
            )
        }
        if (menu && (onRename != null || onDelete != null)) {
            val density = LocalDensity.current
            Popup(
                popupPositionProvider = InstanceMenuPosition(
                    Offset(0f, with(density) { 30.dp.toPx() }),
                    with(density) { 4.dp.roundToPx() }
                ),
                onDismissRequest = { menu = false },
                properties = PopupProperties(focusable = true)
            ) {
                Column(
                    Modifier
                        .width(172.dp)
                        .shadow(
                            16.dp,
                            RoundedCornerShape(10.dp),
                            ambientColor = TclColors.Text.copy(alpha = 0.24f),
                            spotColor = TclColors.Text.copy(alpha = 0.30f)
                        )
                        .clip(RoundedCornerShape(10.dp))
                        .background(TclColors.DialogBg)
                        .border(1.dp, TclColors.Text.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                        .padding(7.dp)
                ) {
                    if (onRename != null) {
                        InstanceMenuRow("重命名合集…", TclIcons.pencil) {
                            menu = false
                            onRename()
                        }
                    }
                    if (onDelete != null) {
                        InstanceMenuRow("删除合集", TclIcons.trash_2, danger = true) {
                            menu = false
                            onDelete()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 7.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclText(text, 12f, TclColors.TextSecondary, FontWeight.Bold, maxLines = 1)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun InstanceRow(
    instance: Instance,
    selected: Boolean,
    onClick: () -> Unit,
    onMenuAction: (String) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    var pressPoint by remember { mutableStateOf(Offset.Zero) }
    var rowWidth by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(46.dp)
                .onGloballyPositioned { rowWidth = it.size.width }
                .pointerInput(instance.name) {
                    detectTapGestures(
                        onTap = {
                            if (LauncherPrefs.haptics) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onClick()
                        },
                        onLongPress = { point ->
                            if (LauncherPrefs.haptics) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            pressPoint = point
                            menuOpen = true
                        }
                    )
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(if (selected) TclColors.Accent else Color.Transparent)
            )
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(4.dp))
            ) {
                TclPic(instance.icon, 30.dp)
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                TclText(
                    instance.name,
                    14f,
                    if (selected) TclColors.Accent else TclColors.Text,
                    maxLines = 1
                )
                TclText(
                    instance.subtitle,
                    11.5f,
                    if (selected) TclColors.AccentLight else TclColors.TextSecondary,
                    lineHeight = 14f,
                    maxLines = 1
                )
            }
            if (instance.colorTag > 0) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(instanceTagColor(instance.colorTag))
                )
                Spacer(Modifier.width(6.dp))
            }
            if (instance.favorite) {
                TclIcon(TclIcons.heart_filled, 13.dp, TclColors.Orange)
                Spacer(Modifier.width(5.dp))
            }
            if (selected) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(TclColors.AccentPale2.copy(alpha = 0.6f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    TclText(instance.version, 11f, TclColors.AccentDark, FontWeight.Medium, maxLines = 1)
                }
            } else {
                TclText(instance.version, 10.5f, TclColors.TextTertiary, maxLines = 1)
            }
            Spacer(Modifier.width(4.dp))
            TclIconButton(TclIcons.more_vertical, 26.dp, 13.dp) {
                pressPoint = with(density) {
                    Offset(
                        (rowWidth - 14.dp.toPx()).coerceAtLeast(0f),
                        34.dp.toPx()
                    )
                }
                menuOpen = true
            }
            Spacer(Modifier.width(4.dp))
        }
        if (menuOpen) {
            Popup(
                popupPositionProvider = InstanceMenuPosition(
                    pressPoint,
                    with(density) { 6.dp.roundToPx() }
                ),
                onDismissRequest = { menuOpen = false },
                properties = PopupProperties(focusable = true)
            ) {
                InstanceContextMenu(
                    instance = instance,
                    onAction = { action ->
                        menuOpen = false
                        onMenuAction(action)
                    }
                )
            }
        }
    }
}

private class InstanceMenuPosition(
    private val point: Offset,
    private val gap: Int
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val margin = 8
        val fingerX = anchorBounds.left + point.x.toInt()
        val fingerY = anchorBounds.top + point.y.toInt()
        var x = fingerX
        var y = fingerY + gap
        if (x + popupContentSize.width > windowSize.width - margin) {
            x = windowSize.width - popupContentSize.width - margin
        }
        if (x < margin) x = margin
        if (y + popupContentSize.height > windowSize.height - margin) {
            y = fingerY - popupContentSize.height - gap
        }
        if (y < margin) y = margin
        return IntOffset(x, y)
    }
}

@Composable
private fun InstanceContextMenu(instance: Instance, onAction: (String) -> Unit) {
    var entered by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (entered) 1f else 0.94f,
        tween(animDuration(180, LauncherPrefs.animSpeed)),
        label = "instanceMenuScale"
    )
    val alpha by animateFloatAsState(
        if (entered) 1f else 0f,
        tween(animDuration(120, LauncherPrefs.animSpeed)),
        label = "instanceMenuAlpha"
    )
    LaunchedEffect(Unit) { entered = true }
    Column(
        Modifier
            .width(210.dp)
            .heightIn(max = 440.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
            }
            .shadow(
                18.dp,
                RoundedCornerShape(10.dp),
                ambientColor = TclColors.Text.copy(alpha = 0.26f),
                spotColor = TclColors.Text.copy(alpha = 0.32f)
            )
            .clip(RoundedCornerShape(10.dp))
            .background(TclColors.DialogBg)
            .border(1.dp, TclColors.Text.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
            .padding(8.dp)
            .verticalScroll(rememberScrollState())
    ) {
        InstanceMenuRow("启动游戏", TclIcons.play) { onAction("play") }
        InstanceMenuSeparator()
        InstanceMenuRow("实例设置", TclIcons.settings) { onAction("settings") }
        InstanceMenuRow("重命名", TclIcons.pencil) { onAction("rename") }
        InstanceMenuRow("复制实例", TclIcons.copy) { onAction("duplicate") }
        InstanceMenuRow("备份为压缩包", TclIcons.archive) { onAction("backup") }
        InstanceMenuRow("导出整合包", TclIcons.packageIcon) { onAction("exportpack") }
        InstanceMenuRow("更换图标", TclIcons.image) { onAction("icon") }
        InstanceMenuRow("颜色标签", TclIcons.palette) { onAction("color") }
        InstanceMenuRow("加入合集", TclIcons.layers) { onAction("collection") }
        InstanceMenuRow("打开实例文件夹", TclIcons.folder_open) { onAction("folder") }
        InstanceMenuRow("创建桌面快捷方式", TclIcons.external_link) { onAction("shortcut") }
        InstanceMenuRow(
            if (instance.favorite) "取消收藏" else "加入收藏夹",
            TclIcons.heart
        ) { onAction("favorite") }
        InstanceMenuSeparator()
        InstanceMenuRow("删除", TclIcons.trash_2, danger = true) { onAction("delete") }
    }
}

@Composable
private fun InstanceMenuSeparator() {
    Spacer(Modifier.height(5.dp))
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(1.dp)
            .background(TclColors.Text.copy(alpha = 0.10f))
    )
    Spacer(Modifier.height(5.dp))
}

@Composable
private fun InstanceMenuRow(
    text: String,
    icon: Int,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickNoRipple(onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclIcon(icon, 16.dp, if (danger) TclColors.Red else TclColors.Text)
        Spacer(Modifier.width(8.dp))
        TclText(text, 12.5f, if (danger) TclColors.Red else TclColors.Text)
    }
}

private data class DetailNav(val label: String, val icon: Int, val key: String)

private val detailNavs = listOf(
    DetailNav("概览", TclIcons.box, "overview"),
    DetailNav("诊断", TclIcons.activity, "diagnostics"),
    DetailNav("游戏选项", TclIcons.sliders_horizontal, "options"),
    DetailNav("历史", TclIcons.history, "history"),
    DetailNav("设置", TclIcons.settings, "settings"),
    DetailNav("Mod 管理", TclIcons.puzzle, "mods"),
    DetailNav("资源包", TclIcons.palette, "resourcepacks"),
    DetailNav("光影", TclIcons.sun, "shaders"),
    DetailNav("更新", TclIcons.refresh_cw, "updates"),
    DetailNav("存档", TclIcons.map, "saves"),
    DetailNav("存档数据包", TclIcons.file_box, "savesdatapack"),
    DetailNav("截图", TclIcons.image, "screenshots"),
    DetailNav("原理图", TclIcons.layers, "schematics"),
    DetailNav("服务器", TclIcons.server, "server"),
    DetailNav("嵌套依赖", TclIcons.boxes, "jarinjar"),
    DetailNav("整合包清单", TclIcons.packageIcon, "complist"),
    DetailNav("导出", TclIcons.upload, "export")
)

@Composable
fun InstanceDetailPage(
    instance: Instance,
    section: String,
    onSection: (String) -> Unit,
    onBack: () -> Unit,
    onOpenDownload: () -> Unit = {},
    showDialog: (TclDialog) -> Unit = {},
    onToast: (String, String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        InstanceBackup.backup(context, instance, output)
                    } ?: throw IllegalStateException("无法写入备份文件")
                }
            }
            result.onSuccess { count -> onToast("备份完成", "$count 个文件") }
                .onFailure { onToast("备份失败", it.message ?: "无法创建备份") }
        }
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (GameLauncher.runningInstance != null) {
            onToast("无法恢复", "请先退出正在运行的游戏")
            return@rememberLauncherForActivityResult
        }
        showDialog(
            TclDialog.Confirm(
                "恢复备份",
                "恢复会覆盖实例目录中的同名文件，建议先备份当前实例。确定继续吗？",
                "恢复",
                true
            ) {
                scope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                InstanceBackup.restore(context, instance, input)
                            } ?: throw IllegalStateException("无法读取备份文件")
                        }
                    }
                    result.onSuccess { count -> onToast("恢复完成", "$count 个文件") }
                        .onFailure { onToast("恢复失败", it.message ?: "备份文件不可用") }
                }
            }
        )
    }
    fun launchGame() {
        GameLauncher.launch(context, instance) { error, logPath ->
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (error != null) showDialog(TclDialog.Info("无法启动游戏", error))
                else onToast("游戏已启动", "日志已写入 latest.log")
            }
        }
    }
    fun copyInstance() {
        showDialog(
            TclDialog.Input("复制实例", "新实例会复制版本配置，共用目录不会复制存档。", "${instance.name} 副本") { value ->
                if (InstanceStore.duplicate(instance, value)) onToast("已复制实例", value.trim())
                else onToast("无法复制实例", "名称为空或已存在")
            }
        )
    }
    fun deleteInstance() {
        showDialog(
            TclDialog.Confirm(
                "删除实例",
                "确定要删除实例「${instance.name}」吗？\n只删除实例配置，不会删除账户与存档。",
                "删除",
                true
            ) {
                InstanceStore.remove(instance)
                onToast("实例已删除", instance.name)
                onBack()
            }
        )
    }
    fun showSaves() {
        val saves = InstanceFiles.saves(instance)
        val message = if (saves.isEmpty()) "还没有存档。" else saves.joinToString("\n") { "· ${it.name}" }
        showDialog(TclDialog.Info("存档列表（${saves.size}）", message))
    }
    fun showLog() {
        val text = InstanceFiles.logText(instance).takeLast(8000)
        showDialog(TclDialog.Info("游戏日志", text))
    }
    fun showFolder() {
        showDialog(
            TclDialog.Info(
                "游戏目录",
                InstancePaths.dataDir(instance).absolutePath.ifBlank { "实例没有本地目录" } +
                    "\n\n可通过系统文件管理器访问 Android/data/${context.packageName}/files/game"
            )
        )
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 760.dp
        val sideWidth = if (narrow) 148.dp else 210.dp
        val edge = if (narrow) 14.dp else 28.dp
        SidebarScaffold(sideWidth, sidebar = {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) {
                    TclText(instance.name, 14f, TclColors.Text, FontWeight.Bold, maxLines = 1)
                }
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    detailNavs.forEach { nav ->
                        SideNavItem(
                            title = nav.label,
                            icon = nav.icon,
                            selected = section == nav.key,
                            height = 34.dp
                        ) { onSection(nav.key) }
                    }
                    Spacer(Modifier.height(4.dp))
                    SideNavItem("安装新版本", TclIcons.download, height = 34.dp) {
                        onOpenDownload()
                    }
                    SideNavItem("复制实例", TclIcons.copy, height = 34.dp) {
                        copyInstance()
                    }
                    SideNavItem("备份实例", TclIcons.archive, height = 34.dp) {
                        if (GameLauncher.runningInstance != null) {
                            onToast("无法备份", "请先退出正在运行的游戏")
                        } else {
                            val safeName = instance.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                            backupPicker.launch("TCraft-$safeName-${System.currentTimeMillis()}.zip")
                        }
                    }
                    SideNavItem("恢复备份", TclIcons.archive, height = 34.dp) {
                        restorePicker.launch(arrayOf("application/zip", "application/octet-stream"))
                    }
                }
                SideNavItem("返回", TclIcons.arrow_left, height = 34.dp, onClick = onBack)
            }) {

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(start = edge, end = edge, top = 22.dp, bottom = 28.dp)
            ) {
                if (section == "overview") {
                    OverviewContent(
                        instance = instance,
                        onToast = onToast,
                        onLaunch = { launchGame() },
                        onOpenFolder = { showFolder() },
                        onCopy = { copyInstance() },
                        onDelete = { deleteInstance() },
                        onInstall = { onOpenDownload() },
                        onSaves = { showSaves() },
                        onMods = { onSection("mods") },
                        onLog = { showLog() }
                    )
                } else {
                    DetailSectionContent(section, instance, showDialog, onToast)
                }
            }
        }
    }
}

@Composable
private fun OverviewContent(
    instance: Instance,
    onToast: (String, String) -> Unit,
    onLaunch: () -> Unit,
    onOpenFolder: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onInstall: () -> Unit,
    onSaves: () -> Unit,
    onMods: () -> Unit,
    onLog: () -> Unit
) {
    PageEnterBlock(0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclPic(instance.icon, 62.dp)
            Spacer(Modifier.width(16.dp))
            Column {
                TclText(instance.name, 25f, TclColors.Text, FontWeight.Bold, lineHeight = 30f)
                TclText("已安装版本", 12.5f, TclColors.TextSecondary, lineHeight = 16f)
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tag(instance.version, TclColors.Accent)
                    if (instance.loader != "原版") Tag(instance.loader, TclColors.Green)
                    if (instance.favorite) Tag("收藏", TclColors.Orange)
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    PageEnterBlock(1) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 520.dp
            if (narrow) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TclButton("启动游戏", TclButtonType.Theme, Modifier.weight(1f).height(34.dp)) {
                            onLaunch()
                        }
                        TclButton("打开文件夹", TclButtonType.Normal, Modifier.weight(1f).height(34.dp)) {
                            onOpenFolder()
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TclButton("复制实例", TclButtonType.Normal, Modifier.weight(1f).height(34.dp)) {
                            onCopy()
                        }
                        TclButton("删除实例", TclButtonType.Red, Modifier.weight(1f).height(34.dp)) {
                            onDelete()
                        }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TclButton("启动游戏", TclButtonType.Theme, Modifier.height(34.dp)) {
                        onLaunch()
                    }
                    TclButton("打开文件夹", TclButtonType.Normal, Modifier.height(34.dp)) {
                        onOpenFolder()
                    }
                    TclButton("复制实例", TclButtonType.Normal, Modifier.height(34.dp)) {
                        onCopy()
                    }
                    TclButton("删除实例", TclButtonType.Red, Modifier.height(34.dp)) {
                        onDelete()
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    AutoCascadeContent("overview", start = 2) {
        GlassCard(title = "实例信息") {
        KVRow("游戏版本", instance.version, keyWidth = 110.dp)
        KVRow("加载器", instance.loader, keyWidth = 110.dp)
        KVRow("上次游玩", instance.lastPlayed, keyWidth = 110.dp)
        KVRow("游戏目录", instance.gameDir, keyWidth = 110.dp)
        KVRow("数据目录", top.tcraft.launcher.InstancePaths.dataDir(instance).absolutePath, keyWidth = 110.dp)
        KVRow(
            "Java 路径",
            top.tcraft.launcher.LauncherPrefs.settingString("LaunchJavaPath").ifBlank { "自动选择内置运行时" },
            keyWidth = 110.dp
        )
    }
    Spacer(Modifier.height(16.dp))
    GlassCard(title = "快捷操作") {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val narrow = maxWidth < 520.dp
            if (narrow) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TclButton("安装新版本", TclButtonType.Normal, Modifier.weight(1f)) { onInstall() }
                        TclButton("查看存档", TclButtonType.Normal, Modifier.weight(1f)) { onSaves() }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TclButton("管理 Mod", TclButtonType.Normal, Modifier.weight(1f)) { onMods() }
                        TclButton("打开日志", TclButtonType.Normal, Modifier.weight(1f)) { onLog() }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    TclButton("安装新版本", TclButtonType.Normal) { onInstall() }
                    TclButton("查看存档", TclButtonType.Normal) { onSaves() }
                    TclButton("管理 Mod", TclButtonType.Normal) { onMods() }
                    TclButton("打开日志", TclButtonType.Normal) { onLog() }
                }
            }
        }
    }
    }
}

@Composable
private fun DetailSectionContent(
    section: String,
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    if (section != "settings" && section != "overview") {
        AutoCascadeContent(section) {
            InstanceSectionContent(section, instance, showDialog, onToast)
        }
        return
    }
    AutoCascadeContent(section) {
    when (section) {
        "mods" -> {
            var mods by remember(instance.name) { mutableStateOf(InstanceFiles.mods(instance)) }
            val enabled = mods.count { !it.name.endsWith(".disabled") }
            PageHeader("Mod 管理", if (mods.isEmpty()) "这个实例的 mods 文件夹还是空的，可在下载页安装 Mod。" else "共 ${mods.size} 个 Mod，启用 $enabled 个。")
            GlassCard {
                if (mods.isEmpty()) {
                    EmptyHint("没有安装 Mod")
                } else {
                    mods.forEachIndexed { index, mod ->
                        Row(
                            Modifier.fillMaxWidth().height(36.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TclPic(R.drawable.commandblock, 20.dp)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                TclText(mod.name.removeSuffix(".disabled"), 11f, TclColors.Text, maxLines = 1)
                                TclText("${mod.length() / 1024} KB", 8.5f, TclColors.TextTertiary, lineHeight = 10f, maxLines = 1)
                            }
                            TclSwitch(!mod.name.endsWith(".disabled")) { checked ->
                                val wanted = if (checked) mod.name.removeSuffix(".disabled") else mod.name + ".disabled"
                                if (InstanceFiles.toggleMod(mod)) {
                                    mods = InstanceFiles.mods(instance)
                                    onToast(if (checked) "已启用" else "已禁用", wanted)
                                } else {
                                    onToast("操作失败", "无法重命名 ${mod.name}")
                                }
                            }
                        }
                        if (index != mods.lastIndex) DividerLine()
                    }
                }
            }
        }
        "saves" -> {
            val saves = InstanceFiles.saves(instance)
            PageHeader("存档", if (saves.isEmpty()) "还没有世界存档。" else "${saves.size} 个世界")
            GlassCard {
                if (saves.isEmpty()) {
                    EmptyHint("还没有存档")
                } else {
                    saves.forEachIndexed { index, save ->
                        val iconFile = java.io.File(save, "icon.png")
                        Row(
                            Modifier.fillMaxWidth().height(40.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TclPic(R.drawable.grass, 24.dp)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                TclText(save.name, 11f, TclColors.Text, maxLines = 1)
                                TclText(
                                    "最后修改 ${java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(save.lastModified()))}",
                                    8.5f,
                                    TclColors.TextTertiary,
                                    maxLines = 1
                                )
                            }
                            TclText("${save.walkTopDown().filter { it.isFile }.sumOf { it.length() } / 1024 / 1024} MB", 8.5f, TclColors.TextTertiary)
                        }
                        if (index != saves.lastIndex) DividerLine()
                    }
                }
            }
        }
        "settings" -> {
            val context = androidx.compose.ui.platform.LocalContext.current
            var memory by remember(instance.name) { mutableFloatStateOf(InstanceConfig.ram(instance.name).toFloat()) }
            var minMemory by remember(instance.name) { mutableFloatStateOf(InstanceConfig.minRam(instance.name).toFloat()) }
            var lockMemoryMode by remember(instance.name) { mutableIntStateOf(InstanceConfig.lockMemoryMode(instance.name)) }
            var fullscreen by remember(instance.name) { mutableStateOf(InstanceConfig.fullscreen(instance.name)) }
            var isolation by remember(instance.name) { mutableStateOf(InstanceConfig.isolation(instance.name)) }
            var jvmArgs by remember(instance.name) { mutableStateOf(InstanceConfig.jvmArgs(instance.name)) }
            var gameArgs by remember(instance.name) { mutableStateOf(InstanceConfig.gameArgs(instance.name)) }
            var preCommand by remember(instance.name) { mutableStateOf(InstanceConfig.preCommand(instance.name)) }
            var preCommandWait by remember(instance.name) { mutableStateOf(InstanceConfig.preCommandWait(instance.name)) }
            var classpathHead by remember(instance.name) { mutableStateOf(InstanceConfig.classpathHead(instance.name)) }
            var javaOverride by remember(instance.name) { mutableStateOf(InstanceConfig.javaPath(instance.name)) }
            var gcMode by remember(instance.name) { mutableIntStateOf(InstanceConfig.gcMode(instance.name)) }
            var ipStack by remember(instance.name) { mutableIntStateOf(InstanceConfig.ipStack(instance.name)) }
            var followGlobalRenderer by remember(instance.name) {
                mutableStateOf(InstanceConfig.rendererFollowGlobal(instance.name))
            }
            var instanceRenderer by remember(instance.name) { mutableIntStateOf(InstanceConfig.renderer(instance.name)) }
            val globalRenderer = LauncherPrefs.settingInt("LaunchAdvanceRenderer", RendererPolicy.MOBILE_GLUES)
            val resolvedRenderer = RendererPolicy.resolve(
                global = globalRenderer,
                followGlobal = followGlobalRenderer,
                instance = instanceRenderer,
                version = instance.version
            )
            var resolution by remember(instance.name) {
                mutableStateOf("${InstanceConfig.width(instance.name)} × ${InstanceConfig.height(instance.name)}")
            }
            val globalJava = LauncherPrefs.settingString("LaunchJavaPath")
            val effectiveJava = javaOverride.ifBlank { globalJava }
            val javaLabel = when {
                javaOverride.isNotBlank() -> "实例指定 · ${java.io.File(javaOverride).name}"
                globalJava.isNotBlank() -> "跟随全局 · ${java.io.File(globalJava).name}"
                else -> "自动选择内置运行时"
            }
            val totalMem = remember {
                val info = android.app.ActivityManager.MemoryInfo()
                (context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager)
                    .getMemoryInfo(info)
                info.totalMem / 1024 / 1024
            }

            PageHeader("设置", "仅对当前实例生效，修改后写入该实例的启动参数，下次启动时应用。")
            GlassCard(title = "内存") {
                SliderRow("最大内存", memory, 512f, 16384f, " MB") {
                    memory = it
                    if (minMemory > it) {
                        minMemory = it
                        InstanceConfig.setMinRam(instance.name, it.toInt())
                    }
                    InstanceConfig.setRam(instance.name, it.toInt())
                }
                SliderRow("最小内存", minMemory, 0f, memory, " MB") {
                    minMemory = it
                    InstanceConfig.setMinRam(instance.name, it.toInt())
                }
                SettingRow(
                    "锁定内存",
                    when (lockMemoryMode) {
                        1 -> "最小内存强制等于最大内存"
                        0 -> "不锁定，使用上面的最小内存"
                        else -> "跟随全局设置"
                    }
                ) {
                    val lockLabels = listOf("跟随全局", "不锁定", "锁定")
                    TclDropdown(
                        lockLabels,
                        when (lockMemoryMode) {
                            1 -> 2
                            0 -> 1
                            else -> 0
                        },
                        Modifier.width(100.dp)
                    ) { index ->
                        lockMemoryMode = when (index) {
                            2 -> 1
                            1 -> 0
                            else -> -1
                        }
                        InstanceConfig.setLockMemoryMode(instance.name, lockMemoryMode)
                    }
                }
                KVRow("系统物理内存", "$totalMem MB")
            }
            Spacer(Modifier.height(8.dp))
            GlassCard(title = "Java 与窗口") {
                SettingRow("Java 运行时", javaLabel) {
                    TclButton("设置", TclButtonType.Normal, Modifier.height(26.dp)) {
                        showDialog(
                            TclDialog.Input(
                                "实例 Java 路径",
                                "留空跟随全局；填写设备上可执行的 java 文件绝对路径",
                                javaOverride
                            ) { value ->
                                val path = value.trim()
                                if (path.isNotBlank() && !java.io.File(path).isFile) {
                                    onToast("路径无效", "这个 Java 文件不存在，未保存")
                                } else {
                                    javaOverride = path
                                    InstanceConfig.setJavaPath(instance.name, path)
                                    onToast("已保存", if (path.isBlank()) "已改为跟随全局 Java" else "仅当前实例使用该 Java")
                                }
                            }
                        )
                    }
                }
                SettingRow("窗口分辨率", resolution) {
                    val options = listOf(854 to 480, 1280 to 720, 1600 to 900, 1920 to 1080)
                    val labels = options.map { "${it.first} × ${it.second}" }
                    TclDropdown(
                        labels,
                        labels.indexOf(resolution).coerceAtLeast(0),
                        Modifier.width(110.dp)
                    ) { index ->
                        val option = options.getOrNull(index) ?: return@TclDropdown
                        resolution = "${option.first} × ${option.second}"
                        InstanceConfig.setResolution(instance.name, option.first, option.second)
                    }
                }
                SettingRow("全屏启动") {
                    TclSwitch(fullscreen) {
                        fullscreen = it
                        InstanceConfig.setFullscreen(instance.name, it)
                    }
                }
                SettingRow("版本隔离") {
                    TclSwitch(isolation) {
                        isolation = it
                        InstancePaths.setIsolation(instance, it)
                    }
                }
                SettingRow("游戏参数", gameArgs.ifBlank { "未设置实例游戏参数" }) {
                    TclButton("编辑", TclButtonType.Normal, Modifier.height(26.dp)) {
                        showDialog(
                            TclDialog.Input("实例游戏参数", "追加到全局游戏参数之后，例如 --server 127.0.0.1", gameArgs) { value ->
                                gameArgs = value.trim()
                                InstanceConfig.setGameArgs(instance.name, gameArgs)
                                onToast("已保存", "下次启动生效")
                            }
                        )
                    }
                }
                SettingRow("启动前命令", preCommand.ifBlank { "未设置实例启动前命令" }) {
                    TclButton("编辑", TclButtonType.Normal, Modifier.height(26.dp)) {
                        showDialog(
                            TclDialog.Input("实例启动前命令", "在实例数据目录执行，留空则使用全局命令", preCommand) { value ->
                                preCommand = value.trim()
                                InstanceConfig.setPreCommand(instance.name, preCommand)
                                onToast("已保存", "下次启动前执行")
                            }
                        )
                    }
                }
                SettingRow("等待启动前命令结束", if (preCommandWait) "执行完再启动游戏" else "后台执行，不等待") {
                    TclSwitch(preCommandWait) {
                        preCommandWait = it
                        InstanceConfig.setPreCommandWait(instance.name, it)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            GlassCard(title = "启动高级") {
                SettingRow("垃圾回收器", gcModeLabel(gcMode)) {
                    val labels = listOf("跟随全局", "尽量使用 ZGC", "尽量使用分代 ZGC", "标准 G1GC", "不指定", "调优 G1GC")
                    TclDropdown(labels, gcMode + 1, Modifier.width(130.dp)) { index ->
                        gcMode = index - 1
                        InstanceConfig.setGcMode(instance.name, gcMode)
                    }
                }
                SettingRow("IP 协议栈", ipStackLabel(ipStack)) {
                    val labels = listOf("跟随全局", "IPv4 优先", "系统默认", "IPv6 优先")
                    TclDropdown(labels, ipStack + 1, Modifier.width(110.dp)) { index ->
                        ipStack = index - 1
                        InstanceConfig.setIpStack(instance.name, ipStack)
                    }
                }
                SettingRow("Classpath 前置", classpathHead.ifBlank { "跟随全局，不追加" }) {
                    TclButton("编辑", TclButtonType.Normal, Modifier.height(26.dp)) {
                        showDialog(
                            TclDialog.Input(
                                "Classpath 前置",
                                "多个路径用 : 或 ; 分隔，追加到游戏 Classpath 最前面",
                                classpathHead
                            ) { value ->
                                classpathHead = value.trim()
                                InstanceConfig.setClasspathHead(instance.name, classpathHead)
                                onToast("已保存", "下次启动生效")
                            }
                        )
                    }
                }
                SettingRow("JVM 参数", jvmArgs.ifBlank { "未设置实例 JVM 参数" }) {
                    TclButton("编辑", TclButtonType.Normal, Modifier.height(26.dp)) {
                        showDialog(
                            TclDialog.Input("实例 JVM 参数", "多个参数用空格分隔，例如 -XX:+UseG1GC", jvmArgs) { value ->
                                jvmArgs = value.trim()
                                InstanceConfig.setJvmArgs(instance.name, jvmArgs)
                                onToast("已保存", "下次启动生效")
                            }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                TclButton("查看本实例启动参数", TclButtonType.Highlight, Modifier.height(30.dp)) {
                    val effectiveGC = if (gcMode >= 0) gcMode else LauncherPrefs.settingInt("LaunchAdvanceGC", 4)
                    val effectiveIp = if (ipStack >= 0) ipStack else LauncherPrefs.settingInt("LaunchIpStack", 1)
                    val effectiveLock = when (lockMemoryMode) {
                        1 -> true
                        0 -> false
                        else -> LauncherPrefs.settingBool("LaunchAdvanceLockMemory", false)
                    }
                    val minMb = if (effectiveLock) memory.toInt() else minMemory.toInt()
                    val preview = buildString {
                        appendLine("实例：${instance.name} · ${instance.version}")
                        appendLine("Java：${effectiveJava.ifBlank { "自动选择内置运行时" }}")
                        appendLine("-Xmx${memory.toInt()}M")
                        appendLine("-Xms${minMb}M")
                        appendLine("--width ${InstanceConfig.width(instance.name)}")
                        appendLine("--height ${InstanceConfig.height(instance.name)}")
                        appendLine("全屏：${if (fullscreen) "是" else "否"}")
                        appendLine("版本隔离：${if (isolation) "开启" else "关闭"}")
                        appendLine("渲染器：${RendererPolicy.label(resolvedRenderer)}")
                        appendLine("GC：${gcModeLabel(effectiveGC)}")
                        appendLine("IP：${ipStackLabel(effectiveIp)}")
                        appendLine("JVM 参数：${jvmArgs.ifBlank { "无" }}")
                        appendLine("游戏参数：${gameArgs.ifBlank { "无" }}")
                        appendLine("启动前命令：${preCommand.ifBlank { "跟随全局" }}")
                        append("Classpath 前置：${classpathHead.ifBlank { "跟随全局" }}")
                    }
                    showDialog(TclDialog.Info("启动参数预览", preview))
                }
            }
            Spacer(Modifier.height(8.dp))
            GlassCard(title = "渲染器") {
                SettingRow(
                    "同步全局渲染器",
                    if (followGlobalRenderer) "跟随设置页中的渲染器" else "当前实例使用独立设置"
                ) {
                    TclSwitch(followGlobalRenderer) {
                        followGlobalRenderer = it
                        InstanceConfig.setRendererFollowGlobal(instance.name, it)
                    }
                }
                if (!followGlobalRenderer) {
                    SettingRow("实例渲染器", RendererPolicy.instanceLabel(instanceRenderer)) {
                        val options = RendererPolicy.INDEPENDENT_OPTIONS
                        val labels = options.map { RendererPolicy.instanceLabel(it) }
                        val selected = options.indexOf(instanceRenderer).let { if (it < 0) 0 else it }
                        TclDropdown(labels, selected, Modifier.width(150.dp)) { index ->
                            val value = options.getOrElse(index) { RendererPolicy.AUTO }
                            instanceRenderer = value
                            InstanceConfig.setRenderer(instance.name, value)
                        }
                    }
                }
                KVRow("实际使用", RendererPolicy.label(resolvedRenderer))
                if (!RendererPolicy.supportsMobileGlues(instance.version)) {
                    TclText(
                        "Minecraft ${instance.version} 低于 1.17，MobileGlues 不可用；选择 MobileGlues 或自动选择时会改用 GL4ES。",
                        11f,
                        TclColors.TextTertiary,
                        lineHeight = 15f
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            GlassCard(title = "实例数据") {
                TclText(
                    "数据目录：${top.tcraft.launcher.InstancePaths.dataDir(instance).absolutePath}",
                    11f,
                    TclColors.TextTertiary,
                    lineHeight = 15f
                )
                Spacer(Modifier.height(6.dp))
                TclButton("清理实例数据", TclButtonType.Red, Modifier.height(30.dp)) {
                    showDialog(
                        TclDialog.Confirm(
                            "清理实例数据",
                            "会删除当前实例的存档、Mod、配置与日志；版本文件、账户和实例配置本身会保留。",
                            "清理",
                            true
                        ) {
                            if (InstanceStore.deleteData(instance)) {
                                onToast("已清理", "实例数据已删除")
                            } else {
                                onToast("无法清理", "请先开启版本隔离，或当前目录不是隔离目录")
                            }
                        }
                    )
                }
            }
        }
        "diagnostics" -> {
            val log = InstanceFiles.logText(instance)
            PageHeader("诊断", if (log.startsWith("暂无日志")) "启动一次游戏后这里会显示真实日志。" else "读取 latest.log 的最后 200 行。")
            GlassCard(title = "latest.log") {
                log.lines().takeLast(200).forEach {
                    Text(
                        text = it,
                        style = androidx.compose.ui.text.TextStyle(
                            fontSize = 9.sp,
                            color = TclColors.TextSecondary,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                        ),
                        modifier = Modifier.padding(vertical = 1.dp)
                    )
                }
            }
        }
        "history" -> {
            val history = HistoryStore.read().filter { it.detail.startsWith("${instance.name} ·") }
            PageHeader("历史", if (history.isEmpty()) "启动或退出游戏后会在这里留下记录。" else "最近 ${history.size} 条启动记录。")
            GlassCard {
                if (history.isEmpty()) {
                    EmptyHint("还没有历史记录")
                } else {
                    history.forEachIndexed { i, row ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            TclText(row.time, 9f, TclColors.TextTertiary, modifier = Modifier.width(96.dp))
                            TclText(row.action, 10f, TclColors.Text, modifier = Modifier.width(70.dp))
                            TclText(
                                row.detail.substringAfter("·").trim(),
                                9f,
                                TclColors.TextSecondary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (i < history.lastIndex) DividerLine()
                    }
                }
            }
        }
        "resourcepacks", "shaders" -> {
            val isShader = section == "shaders"
            val title = if (isShader) "光影" else "资源包"
            var packs by remember(instance.name, isShader) {
                mutableStateOf(if (isShader) InstanceFiles.shaderPacks(instance) else InstanceFiles.resourcePacks(instance))
            }
            PageHeader(title, if (packs.isEmpty()) "这个实例还没有安装${if (isShader) "光影" else "资源包"}，可在下载页获取。" else "共 ${packs.size} 个文件，关闭后会在文件名后追加 .disabled。")
            GlassCard {
                if (packs.isEmpty()) {
                    EmptyHint("没有${title}")
                } else {
                    packs.forEachIndexed { index, pack ->
                        Row(
                            Modifier.fillMaxWidth().height(38.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TclIcon(if (isShader) TclIcons.sun else TclIcons.palette, 18.dp, TclColors.Accent)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                TclText(pack.name.removeSuffix(".disabled"), 10.5f, TclColors.Text, maxLines = 1)
                                TclText("${pack.length() / 1024} KB", 8.5f, TclColors.TextTertiary, maxLines = 1)
                            }
                            TclSwitch(!pack.name.endsWith(".disabled")) { checked ->
                                val wanted = if (checked) pack.name.removeSuffix(".disabled") else pack.name + ".disabled"
                                if (InstanceFiles.toggleMod(pack)) {
                                    packs = if (isShader) InstanceFiles.shaderPacks(instance) else InstanceFiles.resourcePacks(instance)
                                    onToast(if (checked) "已启用" else "已禁用", wanted)
                                } else {
                                    onToast("操作失败", "无法重命名 ${pack.name}")
                                }
                            }
                        }
                        if (index != packs.lastIndex) DividerLine()
                    }
                }
            }
        }
        "savesdatapack" -> {
            val saves = InstanceFiles.saves(instance)
            PageHeader("存档数据包", if (saves.isEmpty()) "还没有存档。" else "读取每个世界 datapacks 目录中的文件。")
            GlassCard {
                if (saves.isEmpty()) {
                    EmptyHint("没有存档")
                } else {
                    saves.forEachIndexed { index, save ->
                        val packs = java.io.File(save, "datapacks").listFiles()?.filter { it.isFile }.orEmpty()
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            TclIcon(TclIcons.file_box, 16.dp, TclColors.Accent)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                TclText(save.name, 11f, TclColors.Text, maxLines = 1)
                                TclText(
                                    if (packs.isEmpty()) "没有数据包" else packs.joinToString("、") { it.name },
                                    8.5f,
                                    TclColors.TextTertiary,
                                    maxLines = 2
                                )
                            }
                            TclText("${packs.size} 个", 8.5f, TclColors.TextTertiary)
                        }
                        if (index != saves.lastIndex) DividerLine()
                    }
                }
            }
        }
        "schematics" -> {
            val dir = java.io.File(InstancePaths.dataDir(instance), "schematics")
            val files = dir.listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() }.orEmpty()
            PageHeader("原理图", if (files.isEmpty()) "还没有原理图，Create 等 Mod 会把 .nbt 文件保存在 schematics 目录。" else "共 ${files.size} 个原理图。")
            GlassCard {
                if (files.isEmpty()) {
                    EmptyHint("没有原理图")
                } else {
                    files.forEachIndexed { index, file ->
                        Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
                            TclIcon(TclIcons.layers, 16.dp, TclColors.Accent)
                            Spacer(Modifier.width(8.dp))
                            TclText(file.name, 10.5f, TclColors.Text, modifier = Modifier.weight(1f), maxLines = 1)
                            TclText("${file.length() / 1024} KB", 8.5f, TclColors.TextTertiary)
                        }
                        if (index != files.lastIndex) DividerLine()
                    }
                }
            }
        }
        "jarinjar" -> {
            val mods = InstanceFiles.mods(instance)
            PageHeader("嵌套依赖", if (mods.isEmpty()) "没有 Mod。" else "统计每个 Mod 内 META-INF/jars 中的嵌套 Jar。")
            GlassCard {
                if (mods.isEmpty()) {
                    EmptyHint("没有 Mod")
                } else {
                    mods.forEachIndexed { index, mod ->
                        val nested = runCatching {
                            java.util.zip.ZipFile(mod).use { zip ->
                                zip.entries().asSequence().count { it.name.startsWith("META-INF/jars/") && it.name.endsWith(".jar") }
                            }
                        }.getOrDefault(0)
                        Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
                            TclIcon(TclIcons.boxes, 16.dp, TclColors.Accent)
                            Spacer(Modifier.width(8.dp))
                            TclText(mod.name.removeSuffix(".disabled"), 10.5f, TclColors.Text, modifier = Modifier.weight(1f), maxLines = 1)
                            TclText("$nested 个嵌套 Jar", 8.5f, TclColors.TextTertiary)
                        }
                        if (index != mods.lastIndex) DividerLine()
                    }
                }
            }
        }
        "complist" -> {
            val packs = java.io.File(InstancePaths.dataDir(instance), "modpacks").listFiles()?.filter { it.isFile }.orEmpty()
            val mods = InstanceFiles.mods(instance)
            PageHeader("整合包清单", "本实例当前有 ${mods.size} 个 Mod、${packs.size} 个整合包文件。")
            GlassCard {
                if (packs.isEmpty() && mods.isEmpty()) {
                    EmptyHint("没有整合包或 Mod")
                } else {
                    packs.forEach { pack ->
                        Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically) {
                            TclIcon(TclIcons.packageIcon, 16.dp, TclColors.Accent)
                            Spacer(Modifier.width(8.dp))
                            TclText(pack.name, 10.5f, TclColors.Text, modifier = Modifier.weight(1f), maxLines = 1)
                            TclText("${pack.length() / 1024 / 1024} MB", 8.5f, TclColors.TextTertiary)
                        }
                        DividerLine()
                    }
                    mods.take(30).forEachIndexed { index, mod ->
                        Row(Modifier.fillMaxWidth().height(32.dp), verticalAlignment = Alignment.CenterVertically) {
                            TclIcon(TclIcons.puzzle, 14.dp, TclColors.TextSecondary)
                            Spacer(Modifier.width(8.dp))
                            TclText(mod.name.removeSuffix(".disabled"), 10f, TclColors.Text, modifier = Modifier.weight(1f), maxLines = 1)
                            TclText("${mod.length() / 1024} KB", 8.5f, TclColors.TextTertiary)
                        }
                        if (index != mods.take(30).lastIndex) DividerLine()
                    }
                }
            }
        }
        "updates" -> {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var updates by remember(instance.name) { mutableStateOf<List<top.tcraft.launcher.ModUpdate>>(emptyList()) }
            var loading by remember(instance.name) { mutableStateOf(true) }
            var error by remember(instance.name) { mutableStateOf<String?>(null) }
            var reload by remember(instance.name) { mutableIntStateOf(0) }
            var applying by remember(instance.name) { mutableStateOf<String?>(null) }
            LaunchedEffect(instance.name, reload) {
                loading = true
                error = null
                runCatching { ModrinthService.checkUpdates(instance) }
                    .onSuccess { updates = it }
                    .onFailure { error = it.message ?: "无法连接 Modrinth" }
                loading = false
            }
            PageHeader(
                "更新",
                when {
                    loading -> "正在通过 SHA1 校验 Mod 版本…"
                    error != null -> "检查失败：$error"
                    updates.isEmpty() -> "所有 Mod 都是最新版本。"
                    else -> "发现 ${updates.size} 个可更新的 Mod。"
                }
            )
            if (loading) {
                TclLoadCard("检查更新", "正在通过 SHA1 校验 Mod 版本…")
            } else GlassCard(title = "可更新 · ${updates.size}") {
                when {
                    loading -> TclProgress(0.35f, Modifier.fillMaxWidth())
                    error != null -> {
                        TclText(error ?: "", 11f, TclColors.RedDark, lineHeight = 16f)
                        Spacer(Modifier.height(8.dp))
                        TclButton("重试", TclButtonType.Theme, Modifier.height(28.dp)) { reload++ }
                    }
                    updates.isEmpty() -> EmptyHint("没有可更新的 Mod")
                    else -> updates.forEachIndexed { i, update ->
                        Row(Modifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically) {
                            TclIcon(TclIcons.refresh_cw, 14.dp, TclColors.Accent)
                            Spacer(Modifier.width(7.dp))
                            Column(Modifier.weight(1f)) {
                                TclText(update.file.name, 10f, TclColors.Text, maxLines = 1)
                                TclText("${update.currentName} → ${update.latestName}", 8.5f, TclColors.TextTertiary, maxLines = 1)
                            }
                            TclButton(
                                if (applying == update.file.name) "更新中" else "更新",
                                TclButtonType.Highlight,
                                Modifier.height(24.dp)
                            ) {
                                if (applying == null) {
                                    applying = update.file.name
                                    scope.launch {
                                        runCatching { ModrinthService.applyUpdate(update) }
                                            .onSuccess {
                                                onToast("已更新", it.name)
                                                reload++
                                            }
                                            .onFailure { onToast("更新失败", it.message ?: "未知错误") }
                                        applying = null
                                    }
                                }
                            }
                        }
                        if (i != updates.lastIndex) DividerLine()
                    }
                }
            }
        }
        "screenshots" -> {
            val context = androidx.compose.ui.platform.LocalContext.current
            val shots = remember(instance.name) { InstanceFiles.screenshots(instance) }
            PageHeader("截图", if (shots.isEmpty()) "还没有截图，游戏内按 F2 后会保存在 screenshots 目录。" else "共 ${shots.size} 张，点击可分享。")
            GlassCard {
                if (shots.isEmpty()) {
                    EmptyHint("没有截图")
                } else {
                    shots.take(40).forEachIndexed { index, shot ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clickNoRipple { InstanceFiles.share(context, shot, "image/png") },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TclIcon(TclIcons.image, 18.dp, TclColors.Accent)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                TclText(shot.name, 10.5f, TclColors.Text, maxLines = 1)
                                TclText(
                                    java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.CHINA)
                                        .format(java.util.Date(shot.lastModified())),
                                    8.5f,
                                    TclColors.TextTertiary,
                                    maxLines = 1
                                )
                            }
                            TclText("${shot.length() / 1024} KB", 8.5f, TclColors.TextTertiary)
                            Spacer(Modifier.width(8.dp))
                            TclIcon(TclIcons.upload, 14.dp, TclColors.TextSecondary)
                        }
                        if (index != shots.take(40).lastIndex) DividerLine()
                    }
                }
            }
        }
        "export" -> {
            val context = androidx.compose.ui.platform.LocalContext.current
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            var includeSaves by remember { mutableStateOf(true) }
            var exporting by remember { mutableStateOf(false) }
            PageHeader("导出", "把 Mod、配置、资源包与光影打包为 zip，可直接分享或备份。")
            GlassCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TclButton(if (exporting) "正在打包…" else "导出为 .zip", TclButtonType.Theme) {
                        if (!exporting) {
                            exporting = true
                            scope.launch {
                                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching { InstanceFiles.exportZip(context, instance, includeSaves) }
                                }
                                exporting = false
                                result.onSuccess { file ->
                                    if (InstanceFiles.share(context, file, "application/zip")) {
                                        onToast("已生成压缩包", file.name)
                                    } else {
                                        onToast("打包完成", file.absolutePath)
                                    }
                                }.onFailure {
                                    onToast("导出失败", it.message ?: "未知错误")
                                }
                            }
                        }
                    }
                    TclButton("仅导出配置", TclButtonType.Normal) {
                        if (!exporting) {
                            includeSaves = false
                            exporting = true
                            scope.launch {
                                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    runCatching { InstanceFiles.exportZip(context, instance, false) }
                                }
                                exporting = false
                                result.onSuccess { file ->
                                    if (InstanceFiles.share(context, file, "application/zip")) {
                                        onToast("已生成配置包", file.name)
                                    } else {
                                        onToast("打包完成", file.absolutePath)
                                    }
                                }.onFailure {
                                    onToast("导出失败", it.message ?: "未知错误")
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TclCheckbox(includeSaves, "包含存档目录 saves") { includeSaves = it }
            }
        }
        "server" -> {
            val servers = remember(instance.name) { ServerList.read(instance) }
            PageHeader("服务器", if (servers.isEmpty()) "servers.dat 里还没有服务器，进入游戏添加后会显示在这里。" else "从 servers.dat 读取到 ${servers.size} 个服务器。")
            GlassCard {
                if (servers.isEmpty()) {
                    EmptyHint("没有服务器")
                } else {
                    servers.forEachIndexed { index, server ->
                        Row(Modifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically) {
                            TclIcon(TclIcons.server, 18.dp, TclColors.Accent)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                TclText(server.name, 11f, TclColors.Text, maxLines = 1)
                                TclText(server.ip, 8.5f, TclColors.TextTertiary, maxLines = 1)
                            }
                            TclText("已保存", 8.5f, TclColors.TextTertiary)
                        }
                        if (index != servers.lastIndex) DividerLine()
                    }
                }
            }
        }
        "options" -> {
            var renderDistance by remember(instance.name) {
                mutableFloatStateOf(InstanceFiles.readOption(instance, "renderDistance", "12").toFloatOrNull() ?: 12f)
            }
            var guiScale by remember(instance.name) {
                mutableStateOf(InstanceFiles.readOption(instance, "guiScale", "0"))
            }
            var autoJump by remember(instance.name) {
                mutableStateOf(InstanceFiles.readOption(instance, "autoJump", "false") == "true")
            }
            var bobView by remember(instance.name) {
                mutableStateOf(InstanceFiles.readOption(instance, "bobView", "true") == "true")
            }
            PageHeader("游戏选项", "直接读写实例目录下的 options.txt，下次进入游戏生效。")
            GlassCard(title = "画面") {
                SliderRow("视距", renderDistance, 4f, 32f, " 区块") {
                    renderDistance = it
                    InstanceFiles.writeOption(instance, "renderDistance", it.toInt().toString())
                }
                SettingRow("界面缩放", if (guiScale == "0") "自动" else guiScale) {
                    val options = listOf("0", "1", "2", "3", "4")
                    TclDropdown(
                        options.map { if (it == "0") "自动" else it },
                        options.indexOf(guiScale).coerceAtLeast(0),
                        Modifier.width(80.dp)
                    ) { index ->
                        guiScale = options.getOrNull(index) ?: return@TclDropdown
                        InstanceFiles.writeOption(instance, "guiScale", guiScale)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            GlassCard(title = "操作") {
                SettingRow("自动跳跃", "移动时自动跳上方块") {
                    TclSwitch(autoJump) {
                        autoJump = it
                        InstanceFiles.writeOption(instance, "autoJump", it.toString())
                    }
                }
                SettingRow("视角摇晃", "行走时画面轻微摆动") {
                    TclSwitch(bobView) {
                        bobView = it
                        InstanceFiles.writeOption(instance, "bobView", it.toString())
                    }
                }
            }
        }
        else -> {
            PageHeader(
                detailNavs.firstOrNull { it.key == section }?.label ?: "未知页面",
                "这个分区没有可展示的内容。"
            )
            GlassCard {
                EmptyHint("请从左侧选择其它分区")
            }
        }
    }
    }
}

private fun versionWeight(version: String): Int {
    val match = Regex("(\\d+)\\.(\\d+)(?:\\.(\\d+))?").find(version) ?: return 0
    val major = match.groupValues[1].toIntOrNull() ?: 0
    val minor = match.groupValues[2].toIntOrNull() ?: 0
    val patch = match.groupValues.getOrNull(3)?.toIntOrNull() ?: 0
    return major * 10000 + minor * 100 + patch
}

private fun gcModeLabel(mode: Int): String = when (mode) {    0 -> "尽量使用 ZGC"
    1 -> "尽量使用分代 ZGC"
    2 -> "标准 G1GC"
    3 -> "不指定"
    4 -> "调优 G1GC"
    else -> "跟随全局"
}

private fun ipStackLabel(mode: Int): String = when (mode) {
    0 -> "IPv4 优先"
    1 -> "系统默认"
    2 -> "IPv6 优先"
    else -> "跟随全局"
}
