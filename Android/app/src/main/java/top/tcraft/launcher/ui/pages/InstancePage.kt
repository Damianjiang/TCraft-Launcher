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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.GameFolders
import top.tcraft.launcher.GameLauncher
import top.tcraft.launcher.Lang
import top.tcraft.launcher.InstanceBackup
import top.tcraft.launcher.InstanceConfig
import top.tcraft.launcher.InstancePaths
import top.tcraft.launcher.InstanceShortcut
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.R
import top.tcraft.launcher.RendererPolicy
import top.tcraft.launcher.model.Instance
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.AutoCascadeContent
import top.tcraft.launcher.ui.components.DirectoryPickerDialog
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
import top.tcraft.launcher.ui.components.TclDropdown
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclPic
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclSwitch
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.components.tclPress
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration
import java.io.File

@Composable
fun InstancePage(
    selected: Instance?,
    onSelect: (Instance) -> Unit,
    selectMode: Boolean = false,
    onVersionChosen: () -> Unit = {},
    onOpenDetail: (Instance) -> Unit,
    onOpenSettings: (Instance) -> Unit = onOpenDetail,
    onOpenExport: (Instance) -> Unit = onOpenDetail,
    onOpenDownload: () -> Unit,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("最近游玩") }
    val sortOptions = listOf("最近游玩", "名称 A→Z", "版本 新→旧", "安装时间")
    var gridView by remember { mutableStateOf(false) }
    var collectionFilter by remember { mutableStateOf("") }
    var pageNo by remember { mutableIntStateOf(0) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val storageRoot = top.tcraft.launcher.GamePaths.root(context).absolutePath
    val gameRoot = GameFolders.current.ifBlank { storageRoot }
    var showFolderPicker by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(query, sort, collectionFilter, gridView) { pageNo = 0 }
    androidx.compose.runtime.LaunchedEffect(gameRoot) {
        pageNo = 0
        withContext(Dispatchers.IO) { InstanceStore.syncInstalled(gameRoot) }
    }
    val localPackImporter = rememberLocalPackImporter(showDialog, onToast)
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        localPackImporter(uri)
    }
    if (showFolderPicker) {
        DirectoryPickerDialog(
            startPath = gameRoot,
            title = "选择 .minecraft 文件夹",
            onDismiss = { showFolderPicker = false },
            onPick = { dir ->
                val alreadyKnown = GameFolders.contains(dir.absolutePath)
                val target = GameFolders.add(context, dir)
                showFolderPicker = false
                if (target == null) {
                    onToast("无法识别游戏目录", "请选择包含 versions、mods 或 saves 的文件夹。")
                } else {
                    scope.launch {
                        withContext(Dispatchers.IO) { InstanceStore.syncInstalled(target.absolutePath) }
                        val currentStillValid = GameFolders.belongsTo(
                            selected?.gameDir.orEmpty(),
                            target.absolutePath
                        )
                        if (!currentStillValid) {
                            InstanceStore.instances.firstOrNull {
                                GameFolders.belongsTo(it.gameDir, target.absolutePath)
                            }?.let(onSelect)
                        }
                        onToast(
                            if (alreadyKnown) "已切换游戏目录" else "已添加游戏目录",
                            target.name
                        )
                    }
                }
            }
        )
    }

    var pendingBackup by remember { mutableStateOf<Instance?>(null) }
    var jobLabel by remember { mutableStateOf<String?>(null) }
    var jobDone by remember { mutableIntStateOf(0) }
    var jobTotal by remember { mutableIntStateOf(0) }
    var jobCancel by remember { mutableStateOf(false) }
    val jobHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    fun publishProgress(done: Int, total: Int) {
        jobHandler.post {
            jobDone = done
            jobTotal = total
        }
    }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val target = pendingBackup
        pendingBackup = null
        if (uri == null || target == null) return@rememberLauncherForActivityResult
        jobCancel = false
        publishProgress(0, 0)
        jobLabel = "正在备份 ${target.name}"
        onToast("开始备份", target.name)
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        InstanceBackup.backup(
                            context,
                            target,
                            output,
                            onProgress = { done, total -> publishProgress(done, total) },
                            isCancelled = { jobCancel }
                        )
                    } ?: throw IllegalStateException("无法写入备份文件")
                }
            }
            jobLabel = null
            result.onSuccess { info ->
                if (info.cancelled) onToast("已取消备份", target.name)
                else onToast("备份完成", "${info.files} 个文件")
            }.onFailure { onToast("备份失败", it.message ?: "无法创建备份") }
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
                onOpenSettings(instance)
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
                backupPicker.launch(backupFileName(instance))
            }
            "exportpack" -> {
                onSelect(instance)
                onOpenExport(instance)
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
                if (!opened) {
                    if (dir != null) {
                        showDialog(TclDialog.FileBrowser("实例目录", dir.absolutePath))
                    } else {
                        onToast("实例目录", "目录不存在")
                    }
                }
            }
            "shortcut" -> {
                if (InstanceShortcut.request(context, instance)) {
                    onToast("已创建桌面快捷方式", instance.name)
                } else {
                    onToast("无法创建快捷方式", "桌面可能不支持固定快捷方式")
                }
            }
            "delete" -> confirmDeleteInstance(instance, showDialog, onToast, scope) {}
        }
    }

    // In version-select mode the page renders its own layout: title/count, category
    // chips, selectable cards and a bottom action bar. The top bar is handled elsewhere.
    if (selectMode) {
        SelectModePage(
            selected = selected,
            gameRoot = gameRoot,
            onSelect = onSelect,
            onVersionChosen = onVersionChosen,
            onOpenDetail = onOpenDetail,
            onOpenDownload = onOpenDownload,
            onMenuAction = { ins, action -> runInstanceMenu(ins, action) }
        )
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 760.dp
        val sideWidth = if (maxWidth < 640.dp) 260.dp
        else minOf(300.dp, maxOf(138.dp, maxWidth - 320.dp))
        SidebarScaffold(
            sideWidth,
            PaddingValues(start = 12.dp, top = 16.dp, end = 12.dp, bottom = 14.dp),
            compactLabel = "游戏文件夹",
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
                GameFolders.folders.forEach { folder ->
                    val active = folder.path == gameRoot
                    SideNavItem(
                        title = folder.name,
                        icon = if (active) TclIcons.folder_open else TclIcons.folder,
                        selected = active,
                        subtitle = folder.name,
                        height = 40.dp
                    ) {
                        if (!active) {
                            GameFolders.select(context, folder.path)
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    InstanceStore.syncInstalled(folder.path)
                                }
                                val selectedInFolder = selected?.gameDir?.let {
                                    GameFolders.belongsTo(it, folder.path)
                                } ?: false
                                if (!selectedInFolder) {
                                    InstanceStore.instances.firstOrNull {
                                        GameFolders.belongsTo(it.gameDir, folder.path)
                                    }?.let(onSelect)
                                }
                                onToast("已切换文件夹", folder.name)
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                }
                SidebarLabel(
                    "添加或导入",
                    Modifier.padding(top = 18.dp),
                    alpha = 0.85f,
                    contentPadding = PaddingValues(start = 4.dp, bottom = 6.dp)
                )
                SideNavItem("添加游戏目录", TclIcons.folder_plus, subtitle = "导入现有的 .minecraft", height = 38.dp) {
                    showFolderPicker = true
                }
                SideNavItem("导入整合包", TclIcons.package_plus, subtitle = "支持 .zip / .mrpack", height = 38.dp) {
                    importPicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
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
                        File(gameRoot).name,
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
                val pad = if (maxWidth < 640.dp) 14.dp else 25.dp
                val contentWidth = maxWidth
                val sortWidth = if (maxWidth < 400.dp) 96.dp else 116.dp
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(start = pad, end = pad, top = 14.dp, bottom = 14.dp)
                ) {
                    jobLabel?.let { label ->
                        BackupProgressBanner(label, jobDone, jobTotal) { jobCancel = true }
                        Spacer(Modifier.height(10.dp))
                    }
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
                                    TclIconButton(TclIcons.grid_2x2, 30.dp, 14.dp) {
                                        gridView = !gridView
                                    }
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
                                        Modifier.width(sortWidth).height(32.dp)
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
                                        Modifier.width(sortWidth).height(32.dp)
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
                            val collectionNames = InstanceStore.instances.map { it.collection }
                                .filter { it.isNotBlank() }
                                .distinct()
                            if (collectionNames.isNotEmpty()) {
                                CollectionChip(
                                    text = "全部",
                                    selected = collectionFilter.isEmpty(),
                                    onSelect = { collectionFilter = "" }
                                )
                                collectionNames.forEach { name ->
                                    CollectionChip(
                                        text = name,
                                        selected = collectionFilter == name,
                                        onSelect = { collectionFilter = name },
                                        onRename = {
                                            showDialog(
                                                TclDialog.Input("重命名合集", "合集名称", name) { value ->
                                                    val clean = value.trim()
                                                    if (clean.isNotEmpty() && clean != name) {
                                                        InstanceStore.renameCollection(name, clean)
                                                        if (collectionFilter == name) collectionFilter = clean
                                                        onToast("已重命名合集", clean)
                                                    }
                                                }
                                            )
                                        },
                                        onDelete = {
                                            showDialog(
                                                TclDialog.Confirm(
                                                    "删除合集",
                                                    "只会移除合集标签，不会删除实例与存档。",
                                                    "删除",
                                                    true
                                                ) {
                                                    InstanceStore.deleteCollection(name)
                                                    if (collectionFilter == name) collectionFilter = ""
                                                    onToast("已删除合集", name)
                                                }
                                            )
                                        }
                                    )
                                }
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
                        val searched = InstanceStore.instances
                            .filter { GameFolders.belongsTo(it.gameDir, gameRoot) }
                            .filter {
                                query.isEmpty() || it.name.contains(query, ignoreCase = true)
                            }
                        val visible = searched.filter {
                            collectionFilter.isBlank() || it.collection == collectionFilter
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
                        val pageSize = if (gridView) 12 else 20
                        val pages = ((visible.size + pageSize - 1) / pageSize).coerceAtLeast(1)
                        val safePage = pageNo.coerceIn(0, pages - 1)
                        val pageItems = visible.drop(safePage * pageSize).take(pageSize)
                        if (gridView) {
                            val gap = 10.dp
                            val available = (contentWidth - pad * 2 - 16.dp).coerceAtLeast(120.dp)
                            val minCard = if (available < 430.dp) 132.dp else 190.dp
                            val columns = (((available + gap) / (minCard + gap)).toInt()).coerceIn(1, 6)
                            val cardWidth = ((available - gap * (columns - 1)) / columns)
                                .coerceAtLeast(1.dp)
                            pageItems.chunked(columns).forEach { rowItems ->
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.spacedBy(gap)
                                ) {
                                    rowItems.forEach { ins ->
                                        InstanceGridCard(
                                            instance = ins,
                                            modifier = Modifier.width(cardWidth),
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
                                }
                            }
                        }
                        if (!gridView) {
                        val favorites = pageItems.filter { it.favorite }
                        val unfiltered = pageItems.filterNot { it.favorite }
                        val modded = unfiltered.filter { it.loader != "原版" }
                        val normal = unfiltered.filter { it.loader == "原版" }
                        if (favorites.isNotEmpty()) {
                            GroupHeader("收藏夹 · ${favorites.size}")
                            favorites.forEach { ins ->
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
                            val folderEmpty = InstanceStore.instances.none {
                                GameFolders.belongsTo(it.gameDir, gameRoot)
                            }
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 60.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                TclText(
                                    if (folderEmpty) "无可用版本" else "没有匹配的实例",
                                    19f,
                                    TclColors.Accent,
                                    FontWeight.Bold
                                )
                                Spacer(Modifier.height(10.dp))
                                TclText(
                                    if (folderEmpty) {
                                        "未找到任何版本的游戏，请先下载任意版本的游戏。\n若有已存在的游戏，请在左边的列表中选择「添加游戏目录」。"
                                    } else {
                                        "换个关键词试试吧。"
                                    },
                                    12.5f,
                                    TclColors.TextSecondary,
                                    lineHeight = 18f
                                )
                                if (folderEmpty) {
                                    Spacer(Modifier.height(14.dp))
                                    TclButton("下载游戏", TclButtonType.Theme, Modifier.height(32.dp)) {
                                        onOpenDownload()
                                    }
                                }
                            }
                        }
                        if (pages > 1) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TclText(
                                    "第 ${safePage + 1} / $pages 页 · 共 ${visible.size} 项",
                                    11.5f,
                                    TclColors.TextSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                TclButton(
                                    "上一页",
                                    TclButtonType.Normal,
                                    Modifier.height(28.dp),
                                    enabled = safePage > 0
                                ) {
                                    if (safePage > 0) pageNo = safePage - 1
                                }
                                Spacer(Modifier.width(8.dp))
                                TclButton(
                                    "下一页",
                                    TclButtonType.Normal,
                                    Modifier.height(28.dp),
                                    enabled = safePage < pages - 1
                                ) {
                                    if (safePage < pages - 1) pageNo = safePage + 1
                                }
                            }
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .height(108.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(TclColors.cardBg)
            .border(1.dp, TclColors.AccentPale, RoundedCornerShape(9.dp))
            .clickNoRipple(onClick = onClick)
    ) {
        if (instance.colorTag > 0) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(instanceTagColor(instance.colorTag))
            )
        }
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Box(
                Modifier.size(38.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                TclPic(instance.icon, 38.dp)
            }
            Spacer(Modifier.height(5.dp))
            TclText(instance.name, 13f, TclColors.Text, FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.height(3.dp))
            TclText(
                instance.subtitle,
                11f,
                TclColors.TextSecondary,
                maxLines = 2,
                lineHeight = 14f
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
            if (instance.colorTag > 0) {
                Box(
                    Modifier
                        .width(4.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(instanceTagColor(instance.colorTag))
                )
                Spacer(Modifier.width(2.dp))
            }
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
    onOpenDownloadCategory: (String) -> Unit = {},
    showDialog: (TclDialog) -> Unit = {},
    onToast: (String, String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var jobLabel by remember { mutableStateOf<String?>(null) }
    var jobDone by remember { mutableIntStateOf(0) }
    var jobTotal by remember { mutableIntStateOf(0) }
    var jobCancel by remember { mutableStateOf(false) }
    val jobHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    fun publishProgress(done: Int, total: Int) {
        jobHandler.post {
            jobDone = done
            jobTotal = total
        }
    }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        jobCancel = false
        publishProgress(0, 0)
        jobLabel = "正在备份 ${instance.name}"
        onToast("开始备份", instance.name)
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { output ->
                        InstanceBackup.backup(
                            context,
                            instance,
                            output,
                            onProgress = { done, total -> publishProgress(done, total) },
                            isCancelled = { jobCancel }
                        )
                    } ?: throw IllegalStateException("无法写入备份文件")
                }
            }
            jobLabel = null
            result.onSuccess { info ->
                if (info.cancelled) onToast("已取消备份", instance.name)
                else onToast("备份完成", "${info.files} 个文件")
            }.onFailure { onToast("备份失败", it.message ?: "无法创建备份") }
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
                jobCancel = false
                publishProgress(0, 0)
                jobLabel = "正在恢复 ${instance.name}"
                onToast("开始恢复", instance.name)
                scope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                InstanceBackup.restore(
                                    context,
                                    instance,
                                    input,
                                    onProgress = { done, total -> publishProgress(done, total) },
                                    isCancelled = { jobCancel }
                                )
                            } ?: throw IllegalStateException("无法读取备份文件")
                        }
                    }
                    jobLabel = null
                    result.onSuccess { info ->
                        if (info.cancelled) onToast("已取消恢复", instance.name)
                        else onToast("恢复完成", "${info.files} 个文件")
                    }.onFailure { onToast("恢复失败", it.message ?: "备份文件不可用") }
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
        confirmDeleteInstance(instance, showDialog, onToast, scope) { onBack() }
    }
    fun showSaves() {
        onSection("saves")
    }
    fun showLog() {
        onSection("diagnostics")
    }
    fun showFolder() {
        showDialog(TclDialog.FileBrowser("实例目录", InstancePaths.dataDir(instance).absolutePath))
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 760.dp
        val sideWidth = if (narrow) 240.dp else 210.dp
        val edge = if (narrow) 14.dp else 28.dp
        SidebarScaffold(sideWidth, compactLabel = "版本设置菜单", sidebar = {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) {
                    TclText(instance.name, 14f, TclColors.Text, FontWeight.Bold, maxLines = 1)
                }
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    val modUpdateHidden = LauncherPrefs.settingBool("UiHiddenFunctionModUpdate", false)
                    detailNavs.filter { !modUpdateHidden || it.key != "updates" }.forEach { nav ->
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
                    SideNavItem("备份与恢复", TclIcons.archive, height = 34.dp) {
                        if (GameLauncher.runningInstance != null) {
                            onToast("无法备份", "请先退出正在运行的游戏")
                        } else {
                            showDialog(
                                TclDialog.Choice("备份与恢复", listOf("备份实例", "恢复备份"), 0) { index ->
                                    if (index == 0) {
                                        backupPicker.launch(backupFileName(instance))
                                    } else {
                                        restorePicker.launch(arrayOf("application/zip", "application/octet-stream"))
                                    }
                                }
                            )
                        }
                    }
                }
            }) {

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(start = edge, end = edge, top = 22.dp, bottom = 28.dp)
            ) {
                jobLabel?.let { label ->
                    BackupProgressBanner(label, jobDone, jobTotal) { jobCancel = true }
                    Spacer(Modifier.height(12.dp))
                }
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
                    DetailSectionContent(section, instance, showDialog, onToast, onSection, onOpenDownloadCategory)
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
        KVRow(
            "数据目录",
            top.tcraft.launcher.InstancePaths.dataDir(instance).absolutePath +
                if (InstanceConfig.isolation(instance.name)) "（版本隔离）" else "",
            keyWidth = 110.dp
        )
        KVRow(
            "Java 路径",
            InstanceConfig.javaPath(instance.name).ifBlank {
                LauncherPrefs.settingString("LaunchJavaPath")
            }.ifBlank { "自动选择内置运行时" },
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
    onToast: (String, String) -> Unit,
    onOpenSection: (String) -> Unit,
    onOpenDownload: (String) -> Unit
) {
    if (section != "settings") {
        AutoCascadeContent(section) {
            InstanceSectionContent(section, instance, showDialog, onToast, onOpenSection, onOpenDownload)
        }
        return
    }
    AutoCascadeContent(section) {
        when (section) {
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
                var windowTitle by remember(instance.name) { mutableStateOf(InstanceConfig.windowTitle(instance.name)) }
                var customInfo by remember(instance.name) { mutableStateOf(InstanceConfig.customInfo(instance.name)) }
                var serverEnter by remember(instance.name) { mutableStateOf(InstanceConfig.serverEnter(instance.name)) }
                var loginRequire by remember(instance.name) { mutableIntStateOf(InstanceConfig.loginRequire(instance.name).coerceIn(0, 3)) }
                var optimizeRam by remember(instance.name) { mutableStateOf(InstanceConfig.optimizeRam(instance.name)) }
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TclButton("重置本页设置", TclButtonType.Normal, Modifier.height(28.dp)) {
                        showDialog(
                            TclDialog.Confirm(
                                "重置本页设置",
                                "会把当前实例的内存、Java、窗口、参数与渲染器设置恢复默认；不会删除存档和 Mod。",
                                "重置",
                                true
                            ) {
                                InstanceConfig.remove(instance.name)
                                onToast("已重置", "版本设置已恢复默认")
                                onOpenSection("overview")
                            }
                        )
                    }
                    TclButton("打开版本文件", TclButtonType.Normal, Modifier.height(28.dp)) {
                        showDialog(
                            TclDialog.FileBrowser(
                                "versions 目录",
                                java.io.File(instance.gameDir, "versions").absolutePath
                            )
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                GlassCard(title = "基础设置") {
                    SettingRow(
                        "版本隔离",
                        if (isolation) "独立 mods、saves 与配置" else "与其他实例共用游戏目录"
                    ) {
                        TclSwitch(isolation) {
                            isolation = it
                            InstancePaths.setIsolation(instance, it)
                        }
                    }
                    SettingRow("游戏窗口标题", windowTitle.ifBlank { "跟随全局设置" }) {
                        TclButton("编辑", TclButtonType.Normal, Modifier.height(26.dp)) {
                            showDialog(
                                TclDialog.Input("游戏窗口标题", "留空跟随全局设置，显示在游戏任务与窗口标题上", windowTitle) { value ->
                                    windowTitle = value.trim()
                                    InstanceConfig.setWindowTitle(instance.name, windowTitle)
                                    onToast("已保存", "下次启动生效")
                                }
                            )
                        }
                    }
                    SettingRow("自定义信息", customInfo.ifBlank { "跟随全局设置" }) {
                        TclButton("编辑", TclButtonType.Normal, Modifier.height(26.dp)) {
                            showDialog(
                                TclDialog.Input("自定义信息", "留空跟随全局设置，用于启动器品牌与任务信息", customInfo) { value ->
                                    customInfo = value.trim()
                                    InstanceConfig.setCustomInfo(instance.name, customInfo)
                                    onToast("已保存", "下次启动生效")
                                }
                            )
                        }
                    }
                    SettingRow("自动进入服务器", serverEnter.ifBlank { "留空则不自动进入服务器" }) {
                        TclButton("编辑", TclButtonType.Normal, Modifier.height(26.dp)) {
                            showDialog(
                                TclDialog.Input("自动进入服务器", "格式：地址 或 地址:端口，留空关闭", serverEnter) { value ->
                                    serverEnter = value.trim()
                                    InstanceConfig.setServerEnter(instance.name, serverEnter)
                                    onToast("已保存", "启动后直接连接该服务器")
                                }
                            )
                        }
                    }
                    SettingRow("登录要求", listOf("不要求", "必须正版登录", "必须第三方登录", "不允许离线登录")[loginRequire.coerceIn(0, 3)]) {
                        TclDropdown(
                            listOf("不要求", "必须正版登录", "必须第三方登录", "不允许离线登录"),
                            loginRequire,
                            Modifier.width(150.dp)
                        ) { index ->
                            loginRequire = index
                            InstanceConfig.setLoginRequire(instance.name, index)
                        }
                    }
                    SettingRow("启动前进行内存优化", if (optimizeRam) "启动前回收一次内存" else "不执行") {
                        TclSwitch(optimizeRam) {
                            optimizeRam = it
                            InstanceConfig.setOptimizeRam(instance.name, it)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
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
                            appendLine("Java：${effectiveJava.ifBlank { Lang.translate("自动选择内置运行时") }}")
                            appendLine("-Xmx${memory.toInt()}M")
                            appendLine("-Xms${minMb}M")
                            appendLine("--width ${InstanceConfig.width(instance.name)}")
                            appendLine("--height ${InstanceConfig.height(instance.name)}")
                            appendLine("全屏：${if (fullscreen) "是" else "否"}")
                            appendLine("版本隔离：${if (isolation) "开启" else "关闭"}")
                            appendLine("渲染器：${Lang.translate(RendererPolicy.label(resolvedRenderer))}")
                            appendLine("GC：${Lang.translate(gcModeLabel(effectiveGC))}")
                            appendLine("IP：${Lang.translate(ipStackLabel(effectiveIp))}")
                            appendLine("JVM 参数：${jvmArgs.ifBlank { Lang.translate("无") }}")
                            appendLine("游戏参数：${gameArgs.ifBlank { Lang.translate("无") }}")
                            appendLine("启动前命令：${preCommand.ifBlank { Lang.translate("跟随全局") }}")
                            append("Classpath 前置：${classpathHead.ifBlank { Lang.translate("跟随全局") }}")
                        }
                        showDialog(TclDialog.Info("启动参数预览", preview.lineSequence().joinToString("\n") { Lang.translate(it) }))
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TclButton("打开版本文件", TclButtonType.Normal, Modifier.height(30.dp)) {
                            showDialog(
                                TclDialog.FileBrowser(
                                    "versions 目录",
                                    java.io.File(instance.gameDir, "versions").absolutePath
                                )
                            )
                        }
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
            }
        }
    }
}

@Composable
private fun BackupProgressBanner(label: String, done: Int, total: Int, onCancel: () -> Unit) {
    val ratio = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    val detail = if (total > 0) "$done / $total 个文件" else "已处理 $done 个文件"
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TclColors.cardBg)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            TclText(label, 12.5f, TclColors.Text, FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            TclText(detail, 11f, TclColors.TextSecondary)
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(TclColors.TextTertiary.copy(alpha = 0.18f))
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(ratio)
                        .clip(RoundedCornerShape(2.dp))
                        .background(TclColors.Accent)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        TclButton("取消", TclButtonType.Normal, Modifier.height(28.dp), onClick = onCancel)
    }
}

private fun backupFileName(instance: Instance): String {
    val safe = instance.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
    val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.CHINA).format(java.util.Date())
    return "TCraft-$safe-$stamp.zip"
}

// Mirrors the desktop delete dialog: isolated instances lose their data directory.
private fun confirmDeleteInstance(
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope,
    onDeleted: () -> Unit
) {
    val isolated = InstanceConfig.isolation(instance.name)
    val dir = if (isolated) runCatching { InstancePaths.dataDir(instance) }.getOrNull() else null
    val extra = if (dir != null) {
        "\n同时删除磁盘目录（不可恢复）：\n${dir.absolutePath}"
    } else {
        "\n当前未开启版本隔离，共享游戏目录不会被删除。"
    }
    showDialog(
        TclDialog.Confirm(
            "删除实例",
            "确定要删除实例「${instance.name}」吗？$extra",
            "删除",
            true
        ) {
            scope.launch {
                val removedData = withContext(Dispatchers.IO) {
                    if (isolated) InstanceStore.deleteData(instance) else false
                }
                InstanceStore.remove(instance)
                if (isolated && !removedData) {
                    onToast("目录未删除", "实例数据清理失败，可稍后手动删除")
                } else {
                    onToast("实例已删除", instance.name)
                }
                onDeleted()
            }
        }
    )
}

private fun versionWeight(version: String): Int {
    val match = Regex("(\\d+)\\.(\\d+)(?:\\.(\\d+))?").find(version) ?: return 0
    val major = match.groupValues[1].toIntOrNull() ?: 0
    val minor = match.groupValues[2].toIntOrNull() ?: 0
    val patch = match.groupValues.getOrNull(3)?.toIntOrNull() ?: 0
    return major * 10000 + minor * 100 + patch
}

private fun gcModeLabel(mode: Int): String = when (mode) {
    0 -> "尽量使用 ZGC"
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

// Groups used by the select-mode filter; unknown versions fall back to the last group.
private val selectModeGroups = listOf("全部", "正式版", "预览版", "远古版", "愚人节版", "其它")

@Composable
private fun SelectModePage(
    selected: Instance?,
    gameRoot: String,
    onSelect: (Instance) -> Unit,
    onVersionChosen: () -> Unit,
    onOpenDetail: (Instance) -> Unit,
    onOpenDownload: () -> Unit,
    onMenuAction: (Instance, String) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var versionFilter by remember { mutableStateOf("全部") }

    LaunchedEffect(gameRoot) {
        withContext(Dispatchers.IO) { InstanceStore.syncInstalled(gameRoot) }
    }

    val all = InstanceStore.instances
        .filter { GameFolders.belongsTo(it.gameDir, gameRoot) }
        .filter { query.isEmpty() || it.name.contains(query, ignoreCase = true) }
    val filtered = all.filter { versionFilter == "全部" || instanceVersionGroup(it.version) == versionFilter }

    Column(
        Modifier
            .fillMaxSize()
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TclText(Lang.translate("版本选择"), 19f, TclColors.Text, FontWeight.Bold)
                TclText(
                    Lang.translate("共 # 项").replace("#", filtered.size.toString()),
                    12f,
                    TclColors.TextSecondary
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        SearchField(query, "搜索实例", Modifier.fillMaxWidth(), height = 36.dp) { query = it }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            selectModeGroups.forEach { group ->
                val active = versionFilter == group
                val count = if (group == "全部") all.size else all.count { instanceVersionGroup(it.version) == group }
                CollectionChip(
                    text = if (count == 0) group else "$group · $count",
                    selected = active,
                    onSelect = { versionFilter = group }
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        Column(
            Modifier
                .weight(1f)
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp))
                .background(TclColors.cardBg)
                .verticalScroll(rememberScrollState())
                .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
        ) {
            if (filtered.isEmpty()) {
                val folderEmpty = InstanceStore.instances.none {
                    GameFolders.belongsTo(it.gameDir, gameRoot)
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 50.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TclText(
                        if (folderEmpty) "无可用版本" else "没有匹配的实例",
                        19f,
                        TclColors.Accent,
                        FontWeight.Bold
                    )
                    Spacer(Modifier.height(10.dp))
                    TclText(
                        if (folderEmpty) {
                            "未找到任何版本的游戏，请先下载任意版本的游戏。"
                        } else {
                            "换个关键词试试吧。"
                        },
                        12.5f,
                        TclColors.TextSecondary,
                        lineHeight = 18f
                    )
                    if (folderEmpty) {
                        Spacer(Modifier.height(14.dp))
                        TclButton("下载游戏", TclButtonType.Theme, Modifier.height(32.dp)) {
                            onOpenDownload()
                        }
                    }
                }
            } else {
                filtered.forEach { ins ->
                    SelectModeInstanceCard(
                        instance = ins,
                        selected = selected?.name == ins.name,
                        onSelectClick = {
                            onSelect(ins)
                            onVersionChosen()
                        },
                        onMenuAction = { action -> onMenuAction(ins, action) }
                    )
                    Spacer(Modifier.height(1.dp))
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val current = selected ?: filtered.firstOrNull()
                TclText(
                    current?.name ?: Lang.translate("未选择版本"),
                    12.5f,
                    TclColors.TextSecondary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                TclButton(
                    Lang.translate("实例详情"),
                    TclButtonType.Normal,
                    Modifier.height(32.dp),
                    enabled = current != null
                ) {
                    current?.let {
                        onSelect(it)
                        onOpenDetail(it)
                    }
                }
                Spacer(Modifier.width(10.dp))
                TclButton(
                    Lang.translate("启动游戏"),
                    TclButtonType.Theme,
                    Modifier.height(32.dp),
                    enabled = current != null
                ) {
                    current?.let {
                        onSelect(it)
                        onVersionChosen()
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectModeInstanceCard(
    instance: Instance,
    selected: Boolean,
    onSelectClick: () -> Unit,
    onMenuAction: (String) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    var pressPoint by remember { mutableStateOf(Offset.Zero) }
    var rowWidth by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { rowWidth = it.size.width }
                .clip(RoundedCornerShape(10.dp))
                .background(TclColors.cardBg)
                .border(
                    1.dp,
                    if (selected) TclColors.Accent else TclColors.AccentPale,
                    RoundedCornerShape(10.dp)
                )
                .clickNoRipple(onClick = onSelectClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TclPic(instance.icon, 34.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                TclText(instance.name, 14f, TclColors.Text, FontWeight.SemiBold, maxLines = 1)
                if (instance.subtitle.isNotBlank()) {
                    TclText(
                        instance.subtitle,
                        11.5f,
                        TclColors.TextSecondary,
                        lineHeight = 14f,
                        maxLines = 1
                    )
                }
                val played = instance.lastPlayed.trim()
                if (played.isNotBlank() && played != "尚未启动") {
                    TclText(
                        Lang.translate("上次游玩") + " · " + played,
                        11f,
                        TclColors.TextTertiary,
                        maxLines = 1
                    )
                }
            }
            if (selected) {
                TclIcon(TclIcons.check, 18.dp, TclColors.Green)
                Spacer(Modifier.width(4.dp))
            }
            TclIconButton(TclIcons.more_vertical, 26.dp, 13.dp) {
                pressPoint = with(density) {
                    Offset(
                        (rowWidth - 14.dp.toPx()).coerceAtLeast(0f),
                        34.dp.toPx()
                    )
                }
                menuOpen = true
            }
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
                InstanceContextMenu(instance = instance, onAction = { action ->
                    menuOpen = false
                    onMenuAction(action)
                })
            }
        }
    }
}

// Classify an installed instance by its game version; mirrors the vanilla groups on desktop.
private fun instanceVersionGroup(version: String): String {
    val v = version.substringBefore('-').lowercase(java.util.Locale.ROOT).trim()
    if (v.isEmpty()) return "其它"
    val aprilFools = setOf(
        "20w14infinite", "20w14∞", "2.0", "15w14a", "23w13a_or_b",
        "22w13oneblockatatime", "24w14potato", "25w14craftmine", "1.rv-pre1",
        "3d shareware v1.34", "26w14a"
    )
    return when {
        v in aprilFools -> "愚人节版"
        v.startsWith("a") || v.startsWith("b") -> "远古版"
        v.contains("w") || v.contains("pre") || v.contains("rc") || v.contains("experimental") -> "预览版"
        Regex("\\d+\\.\\d+(\\.\\d+)?").matches(v) -> "正式版"
        else -> "其它"
    }
}
