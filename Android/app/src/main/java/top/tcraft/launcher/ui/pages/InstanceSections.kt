package top.tcraft.launcher.ui.pages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.AppLog
import top.tcraft.launcher.ExportOption
import top.tcraft.launcher.ExportOptions
import top.tcraft.launcher.CrashResult
import top.tcraft.launcher.HistoryItem
import top.tcraft.launcher.HistoryStore
import top.tcraft.launcher.InstanceFiles
import top.tcraft.launcher.InstancePaths
import top.tcraft.launcher.InstanceTools
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LogUploader
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.ModrinthService
import top.tcraft.launcher.NestedJar
import top.tcraft.launcher.PackInfo
import top.tcraft.launcher.PackManifest
import top.tcraft.launcher.R
import top.tcraft.launcher.SaveEntry
import top.tcraft.launcher.ServerEntry
import top.tcraft.launcher.ServerListStore
import top.tcraft.launcher.ServerStatus
import top.tcraft.launcher.WorldExport
import top.tcraft.launcher.model.Instance
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.DialogButtons
import top.tcraft.launcher.ui.components.DialogTitle
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.EmptyHint
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.ImportUI
import top.tcraft.launcher.ui.components.KVRow
import top.tcraft.launcher.ui.components.LocalTclDialogAnim
import top.tcraft.launcher.ui.components.LocalTclDialogDismiss
import top.tcraft.launcher.ui.components.PageHeader
import top.tcraft.launcher.ui.components.SearchField
import top.tcraft.launcher.ui.components.SettingRow
import top.tcraft.launcher.ui.components.SliderRow
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclCheckbox
import top.tcraft.launcher.ui.components.TclDropdown
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclDialogWindow
import top.tcraft.launcher.ui.components.TclInputField
import top.tcraft.launcher.ui.components.tclDialogTransform
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclLoadCard
import top.tcraft.launcher.ui.components.TclPic
import top.tcraft.launcher.ui.components.TclPopupMenu
import top.tcraft.launcher.ui.components.TclPopupMenuRow
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclSwitch
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.Tag
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.alpha
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.components.PcFlowRow
import top.tcraft.launcher.ui.components.PcRawText
import top.tcraft.launcher.ui.components.TclListItem
import top.tcraft.launcher.ui.components.UiPager
import top.tcraft.launcher.ModDetailMeta
import top.tcraft.launcher.ui.theme.TclColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import top.tcraft.launcher.InstanceConfig

@Composable
fun InstanceSectionContent(
    section: String,
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenSection: (String) -> Unit = {},
    onOpenDownload: (String) -> Unit = {}
) {
    when (section) {
        "mods" -> ModsSection(instance, showDialog, onToast, onOpenDownload)
        "resourcepacks" -> PacksSection(instance, false, showDialog, onToast, onOpenDownload)
        "shaders" -> PacksSection(instance, true, showDialog, onToast, onOpenDownload)
        "saves" -> SavesSection(instance, showDialog, onToast, onOpenSection, onOpenDownload)
        "savesdatapack" -> SaveDatapacksSection(instance, showDialog, onToast, onOpenDownload)
        "schematics" -> SchematicsSection(instance, showDialog, onToast)
        "screenshots" -> ScreenshotsSection(instance, showDialog, onToast)
        "server" -> ServersSection(instance, showDialog, onToast)
        "jarinjar" -> JarInJarSection(instance, showDialog, onToast)
        "complist" -> PackListSection(instance, showDialog, onToast)
        "updates" -> UpdatesSection(instance, onToast)
        "export" -> ExportSection(instance, showDialog, onToast)
        "options" -> OptionsSection(instance, showDialog, onToast)
        "diagnostics" -> DiagnosticsSection(instance, showDialog, onToast)
        "history" -> HistorySection(instance, onToast)
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String, actions: @Composable () -> Unit = {}) {
    PageHeader(title, subtitle, actions)
}

@Composable
private fun TinyButton(text: String, type: TclButtonType = TclButtonType.Normal, onClick: () -> Unit) {
    TclButton(text, type, Modifier.height(29.dp)) { onClick() }
}

private data class LocalImportResult(
    val total: Int,
    val imported: Int,
    val failed: Int,
    val skipped: Int,
    val failures: List<String> = emptyList(),
    val rejected: List<String> = emptyList()
) {
    fun summary(target: String): String = buildString {
        append(Lang.translate("目标：")).append(target).append('\n')
        append(String.format(Lang.translate("读取到 %d 个文件\n"), total))
        append(String.format(Lang.translate("已导入 %d 个"), imported))
        if (skipped > 0) {
            append('\n').append(String.format(Lang.translate("已跳过 %d 个（后缀不支持）"), skipped))
        }
        if (failed > 0) {
            append('\n').append(String.format(Lang.translate("导入失败 %d 个"), failed))
        }
        if (rejected.isNotEmpty()) {
            append(Lang.translate("\n\n跳过："))
            rejected.take(5).forEach { append("\n· ").append(it) }
            if (rejected.size > 5) {
                append('\n').append(String.format(Lang.translate("… 还有 %d 个"), rejected.size - 5))
            }
        }
        if (failures.isNotEmpty()) {
            append(Lang.translate("\n\n失败："))
            failures.take(5).forEach { append("\n· ").append(it) }
            if (failures.size > 5) {
                append('\n').append(String.format(Lang.translate("… 还有 %d 个"), failures.size - 5))
            }
        }
    }
}

// Keep the original file type and the .disabled marker when renaming, so a
// disabled jar/zip does not silently become enabled or lose its real suffix.
private fun renameKeepType(original: String, input: String): String {
    val disabled = original.endsWith(".disabled", true)
    val stem = if (disabled) original.removeSuffix(".disabled") else original
    val ext = stem.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
    var value = input.trim()
    if (disabled) value = value.removeSuffix(".disabled")
    if (ext.isNotEmpty() && !value.endsWith(ext, true)) value += ext
    return if (disabled) "$value.disabled" else value
}

private suspend fun importLocalFiles(
    context: android.content.Context,
    uris: List<android.net.Uri>,
    dir: File,
    allow: (String) -> Boolean,
    onProgress: (String, Int, Int) -> Unit
): LocalImportResult = withContext(Dispatchers.IO) {
    val total = uris.size
    val failures = ArrayList<String>()
    val rejected = ArrayList<String>()
    var imported = 0
    var failed = 0
    var skipped = 0
    var lastUpdate = 0L
    dir.mkdirs()
    onProgress("待导入 $total 个文件", 0, total)
    uris.forEachIndexed { index, uri ->
        val name = runCatching { top.tcraft.launcher.SafImporter.displayName(context, uri) }
            .getOrDefault("文件 ${index + 1}")
        if (!allow(name)) {
            skipped++
            rejected.add(name)
        } else {
            InstanceTools.copyInto(context, uri, dir)
                .onSuccess { imported++ }
                .onFailure {
                    failed++
                    failures.add(name)
                }
        }
        val done = index + 1
        val now = System.currentTimeMillis()
        if (done == total || now - lastUpdate > 60) {
            lastUpdate = now
            onProgress("正在复制 $name", done, total)
        }
    }
    LocalImportResult(total, imported, failed, skipped, failures, rejected)
}

@Composable
private fun IconMenu(
    items: List<Pair<String, () -> Unit>>,
    danger: Set<String> = emptySet()
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TclIconButton(TclIcons.more_vertical, 26.dp, 14.dp) { open = true }
        TclPopupMenu(expanded = open, onDismissRequest = { open = false }, width = 168.dp) {
            items.forEach { (label, action) ->
                TclPopupMenuRow(label, danger = label in danger) {
                    open = false
                    action()
                }
            }
        }
    }
}

private val EXPORT_NAME_ESCAPE = Regex("[\\[\\]\\*\\?]")

@Composable
private fun ModJarIcon(mod: File, disabled: Boolean) {
    val bitmap by produceState<ImageBitmap?>(null, mod.absolutePath, mod.lastModified(), mod.length()) {
        value = withContext(Dispatchers.IO) {
            InstanceTools.modIconBitmap(mod)?.asImageBitmap()
        }
    }
    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .alpha(if (disabled) 0.5f else 1f),
                contentScale = ContentScale.Crop
            )
        } else {
            TclIcon(
                if (disabled) TclIcons.link_2_off else TclIcons.puzzle,
                16.dp,
                if (disabled) TclColors.Gray4 else TclColors.Accent
            )
        }
    }
}

@Composable
private fun ModsSection(
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenDownload: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember(instance.name) { mutableIntStateOf(0) }
    var checkingMod by remember(instance.name) { mutableStateOf<String?>(null) }
    val allowModUpdate = !InstanceConfig.disableModUpdate(instance.name) &&
        !LauncherPrefs.settingBool("UiHiddenFunctionModUpdate", false)
    var mods by remember(instance.name, refresh) { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(instance.name, refresh) {
        mods = withContext(Dispatchers.IO) {
            InstanceTools.listFiles(InstanceTools.dirOf(instance, "mods")).filter { file ->
                val n = file.name.lowercase(Locale.ROOT)
                n.endsWith(".jar") || n.endsWith(".jar.disabled") ||
                    n.endsWith(".zip") || n.endsWith(".zip.disabled") ||
                    n.endsWith(".litemod") || n.endsWith(".litemod.disabled")
            }
        }
    }
    var query by remember(instance.name) { mutableStateOf("") }
    var filter by remember(instance.name) { mutableIntStateOf(0) }
    var detail by remember(instance.name) { mutableStateOf<File?>(null) }
    val pageSizeOptions = listOf(10, 15, 20, 30, 50, 100)
    var pageSize by remember(instance.name) {
        val saved = LauncherPrefs.settingInt("UiPageSizeMods", 20)
        mutableIntStateOf(if (saved in pageSizeOptions) saved else 20)
    }
    var pageNo by remember(instance.name) { mutableIntStateOf(0) }
    val wantLocalName = LauncherPrefs.pairedSettingInt("ToolModLocalNameStyle", "SystemToolModLocalNameStyle", 0) == 1
    var localNames by remember(instance.name, refresh) { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(mods, wantLocalName) {
        if (!wantLocalName) {
            localNames = emptyMap()
            return@LaunchedEffect
        }
        localNames = withContext(Dispatchers.IO) {
            mods.associate { it.absolutePath to InstanceTools.localModName(it) }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val dir = InstanceTools.dirOf(instance, "mods")
        ImportUI.begin("正在导入 Mod", "mods", uris.size)
        scope.launch {
            val result = importLocalFiles(context, uris, dir, { name ->
                val n = name.lowercase(Locale.ROOT)
                n.endsWith(".jar") || n.endsWith(".litemod") || n.endsWith(".zip")
            }) { step, done, total -> ImportUI.progress(step, done, total) }
            refresh++
            ImportUI.finish(
                if (result.imported > 0) "导入完成" else "没有导入文件",
                "成功 ${result.imported} 个"
            ) {
                showDialog(TclDialog.Info("导入结果", result.summary("mods")))
            }
        }
    }

    val enabledCount = mods.count { !it.name.lowercase(Locale.ROOT).endsWith(".disabled") }
    val disabledCount = mods.size - enabledCount
    val filtered = remember(mods, filter, query, localNames) {
        mods.filter { file ->
            val enabled = !file.name.lowercase(Locale.ROOT).endsWith(".disabled")
            val ok = when (filter) {
                1 -> enabled
                2 -> !enabled
                else -> true
            }
            val fileDisplay = if (file.name.lowercase(Locale.ROOT).endsWith(".disabled")) {
                file.name.dropLast(".disabled".length)
            } else file.name
            val localName = localNames[file.absolutePath]?.takeIf { it.isNotBlank() } ?: fileDisplay
            ok && (query.isBlank() || file.name.contains(query, true) || localName.contains(query, true))
        }
    }
    val totalPages = ((filtered.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val safePage = pageNo.coerceIn(0, totalPages - 1)
    val visible = filtered.drop(safePage * pageSize).take(pageSize)

    fun toggleModWithGuard(mod: File, disabled: Boolean) {
        val name = mod.name
        val lower = name.lowercase(Locale.ROOT)
        val target: File = when {
            disabled && !lower.endsWith(".disabled") -> {
                onToast(Lang.translate("操作失败"), Lang.translate("文件状态与操作不符"))
                return
            }
            !disabled && lower.endsWith(".disabled") -> {
                onToast(Lang.translate("操作失败"), Lang.translate("文件状态与操作不符"))
                return
            }
            disabled -> File(mod.parentFile, name.dropLast(".disabled".length))
            else -> File(mod.parentFile, "$name.disabled")
        }
        if (target.exists()) {
            val msg = String.format(
                Locale.ROOT,
                Lang.translate("存在启用与禁用两份：\n - %s\n - %s\n\n内容不同，请删除或重命名其一。"),
                target.name,
                name
            )
            showDialog(TclDialog.Info(Lang.translate("存在文件冲突"), msg))
            return
        }
        if (mod.renameTo(target)) {
            refresh++
            onToast(Lang.translate(if (disabled) "已启用：" else "已禁用："), target.name)
        } else {
            onToast(Lang.translate("操作失败"), name)
        }
    }

    fun runModUpdateCheck(targetMod: File, displayName: String) {
        if (checkingMod != null) return
        checkingMod = targetMod.name
        onToast(Lang.translate("正在检查更新"), displayName)
        scope.launch {
            try {
                val update = ModrinthService.checkUpdates(instance)
                    .firstOrNull { it.file.absolutePath == targetMod.absolutePath }
                if (update == null) {
                    onToast(
                        Lang.translate("未发现更新"),
                        String.format(Locale.ROOT, Lang.translate("%s 未被 Modrinth 收录。"), targetMod.name)
                    )
                } else {
                    val tpl = Lang.translate(
                        """%s 有新版本：%s
新文件：%s

新版本可能不兼容旧存档或 Mod。"""
                    )
                    showDialog(
                        TclDialog.Confirm(
                            title = "发现更新",
                            message = fillPercentTemplate(tpl, targetMod.name, update.latestName, update.fileName),
                            confirmText = "更新",
                            danger = false,
                            onConfirm = {
                                scope.launch {
                                    try {
                                        val updated = withContext(Dispatchers.IO) { ModrinthService.applyUpdate(update) }
                                        refresh++
                                        onToast(Lang.translate("更新完成"), updated.name)
                                    } catch (ce: kotlinx.coroutines.CancellationException) {
                                        throw ce
                                    } catch (err: Exception) {
                                        onToast(Lang.translate("更新失败"), err.message.orEmpty())
                                    }
                                }
                            }
                        )
                    )
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                onToast(Lang.translate("检查更新失败"), e.message.orEmpty())
            } finally {
                checkingMod = null
            }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        TclText("Mod 管理", 30f, TclColors.Text, FontWeight.Bold, lineHeight = 36f, maxLines = 1)
        PcRawText(
            text = String.format(Locale.ROOT, Lang.translate("共 %d 个，已启用 %d 个。"), mods.size, enabledCount),
            size = 13f,
            color = TclColors.Text.copy(alpha = 0.55f),
            lineHeight = 18f
        )
    }
    PcFlowRow(horizontalGap = 10.dp, verticalGap = 8.dp) {
        TclButton("打开 Mod 文件夹", TclButtonType.Normal, minHeight = 30.dp) {
            showDialog(TclDialog.FileBrowser("mods 目录", InstanceTools.dirOf(instance, "mods").absolutePath))
        }
        TclButton("安装 Mod", TclButtonType.Normal, minHeight = 30.dp) {
            importer.launch(arrayOf("*/*"))
        }
        TclButton("下载 Mod", TclButtonType.Normal, minHeight = 30.dp) { onOpenDownload("Mod") }
        TclButton("刷新", TclButtonType.Normal, minHeight = 30.dp) { refresh++ }
    }
    Spacer(Modifier.height(12.dp))

    GlassCard(
        title = "已安装 Mod",
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
        spacing = 0.dp
    ) {
        if (mods.isEmpty()) {
            PcRawText(Lang.translate("mods 空的～\n点「安装 Mod」或拖 .jar 进来"), 12.5f, TclColors.Gray2)
        } else {
            Column(Modifier.fillMaxWidth()) {
                PcFlowRow(horizontalGap = 6.dp, verticalGap = 4.dp) {
                    TclButton(
                        String.format(Locale.ROOT, Lang.translate("全部 (%d)"), mods.size),
                        if (filter == 0) TclButtonType.Theme else TclButtonType.Normal,
                        Modifier.height(28.dp),
                        minHeight = 28.dp,
                        raw = true
                    ) { filter = 0; pageNo = 0 }
                    TclButton(
                        String.format(Locale.ROOT, Lang.translate("启用 (%d)"), enabledCount),
                        if (filter == 1) TclButtonType.Theme else TclButtonType.Normal,
                        Modifier.height(28.dp),
                        minHeight = 28.dp,
                        raw = true
                    ) { filter = 1; pageNo = 0 }
                    TclButton(
                        String.format(Locale.ROOT, Lang.translate("禁用 (%d)"), disabledCount),
                        if (filter == 2) TclButtonType.Theme else TclButtonType.Normal,
                        Modifier.height(28.dp),
                        minHeight = 28.dp,
                        raw = true
                    ) { filter = 2; pageNo = 0 }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TclText("每页", 11.5f, TclColors.Gray2)
                    Spacer(Modifier.width(6.dp))
                    TclDropdown(
                        options = pageSizeOptions.map { it.toString() },
                        selected = pageSizeOptions.indexOf(pageSize).coerceAtLeast(0),
                        width = 78.dp
                    ) { index ->
                        pageSize = pageSizeOptions[index]
                        LauncherPrefs.setSetting("UiPageSizeMods", pageSize)
                        pageNo = 0
                    }
                }
                SearchField(query, "搜索 Mod", Modifier.fillMaxWidth().padding(bottom = 4.dp), height = 30.dp) { query = it }
                if (filtered.isEmpty()) {
                    EmptyHint("没有符合条件的 Mod")
                } else {
                    visible.forEach { mod ->
                        val name = mod.name
                        val disabled = name.lowercase(Locale.ROOT).endsWith(".disabled")
                        val fileDisplay = if (disabled) name.dropLast(".disabled".length) else name
                        val display = localNames[mod.absolutePath]?.takeIf { it.isNotBlank() } ?: fileDisplay
                        val infoText = (if (disabled) Lang.translate("已禁用 · ") else "") +
                            (if (display != fileDisplay) "$fileDisplay · " else "") +
                            InstanceTools.humanSize(mod.length())
                        TclListItem(
                            icon = { ModJarIcon(mod, disabled) },
                            title = display,
                            info = infoText,
                            height = 40.dp,
                            onClick = { detail = mod },
                            actions = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    TclIconButton(TclIcons.info, 26.dp, 15.dp) { detail = mod }
                                    TclIconButton(TclIcons.folder_open, 26.dp, 15.dp) {
                                        showDialog(TclDialog.FileBrowser("mods 目录", mod.parentFile?.absolutePath.orEmpty()))
                                    }
                                    TclIconButton(TclIcons.power, 26.dp, 15.dp) {
                                        toggleModWithGuard(mod, disabled)
                                    }
                                    if (allowModUpdate) {
                                        TclIconButton(
                                            TclIcons.git_pull_request_arrow, 26.dp, 15.dp,
                                            enabled = checkingMod == null
                                        ) { runModUpdateCheck(mod, display) }
                                    }
                                    TclIconButton(TclIcons.trash_2, 26.dp, 15.dp) {
                                        confirmDeleteInside(
                                            showDialog, onToast,
                                            "删除 Mod", "确定删除「${mod.name}」吗？此操作不可撤销。",
                                            InstanceTools.dirOf(instance, "mods"), mod,
                                            onDeleted = { refresh++ }
                                        )
                                    }
                                }
                            }
                        )
                    }
                    if (totalPages > 1) {
                        UiPager(
                            page = safePage,
                            totalPages = totalPages,
                            totalItems = filtered.size,
                            onPage = { pageNo = it }
                        )
                    }
                }
            }
        }
    }
    val selected = detail
    if (selected != null && selected.isFile) {
        val meta by produceState<ModDetailMeta?>(null, selected.absolutePath, selected.lastModified()) {
            value = withContext(Dispatchers.IO) { InstanceTools.modDetailMeta(selected) }
        }
        val disabled = selected.name.lowercase(Locale.ROOT).endsWith(".disabled")
        val fallbackName = localNames[selected.absolutePath]?.takeIf { it.isNotBlank() }
            ?: selected.name.let { n -> if (n.lowercase(Locale.ROOT).endsWith(".disabled")) n.dropLast(".disabled".length) else n }
        val titleText = meta?.name?.takeIf { it.isNotBlank() } ?: fallbackName
        val timeText = remember(selected.absolutePath, selected.lastModified()) {
            SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault()).format(Date(selected.lastModified()))
        }
        TclDialogWindow(onDismiss = { detail = null }) {
            val dismissDialog = LocalTclDialogDismiss.current
            Box(
                Modifier
                    .widthIn(max = 430.dp)
                    .fillMaxWidth(0.92f)
                    .tclDialogTransform(LocalTclDialogAnim.current)
                    .shadow(22.dp, RoundedCornerShape(12.dp), ambientColor = TclColors.Text.copy(alpha = 0.32f), spotColor = TclColors.Text.copy(alpha = 0.32f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .clip(RoundedCornerShape(12.dp))
                    .background(TclColors.DialogBg)
                    .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PcRawText(titleText, 16f, TclColors.Text, FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        val m = meta
                        if (m != null) {
                            if (m.version.isNotBlank()) {
                                PcRawText(Lang.translate("版本：") + m.version, 12.5f, TclColors.Gray1)
                            }
                            if (m.description.isNotBlank()) {
                                PcRawText(m.description, 12f, TclColors.Gray2)
                            }
                        }
                        PcRawText(Lang.translate("文件：") + selected.name, 12f, TclColors.Gray2)
                        PcRawText(
                            String.format(
                                Locale.ROOT,
                                Lang.translate("大小：%s · 修改于 %s"),
                                InstanceTools.humanSize(selected.length()),
                                timeText
                            ),
                            12f,
                            TclColors.Gray2
                        )
                        PcRawText(
                            Lang.translate("状态：") + Lang.translate(if (disabled) "已禁用" else "已启用"),
                            12f,
                            TclColors.Gray2
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TclButton("分享", TclButtonType.Normal) {
                            if (!InstanceTools.shareFile(context, selected)) onToast("无法分享", selected.name)
                        }
                        TclButton("关闭", TclButtonType.Normal) { dismissDialog() }
                    }
                }
            }
        }
    }
}

@Composable
private fun PacksSection(
    instance: Instance,
    shader: Boolean,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenDownload: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folder = if (shader) "shaderpacks" else "resourcepacks"
    val dir = InstanceTools.dirOf(instance, folder)
    var refresh by remember(instance.name, folder) { mutableIntStateOf(0) }
    var files by remember(instance.name, folder, refresh) { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(instance.name, folder, refresh) {
        files = withContext(Dispatchers.IO) {
            dir.listFiles()?.filter { it.isFile && (it.extension.equals("zip", true) || it.name.endsWith(".zip.disabled", true)) }
                ?.sortedBy { it.name.lowercase(Locale.ROOT) }.orEmpty()
        }
    }
    var currentShader by remember(instance.name, refresh) { mutableStateOf("") }
    var enabledNames by remember(instance.name, refresh) { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(instance.name, refresh) {
        withContext(Dispatchers.IO) {
            currentShader = InstanceTools.currentShader(instance)
            enabledNames = if (shader) emptyList()
                else InstanceTools.resourcePackNames(instance).filter { it.second }.map { it.first }
        }
    }
    var info by remember(instance.name) { mutableStateOf<File?>(null) }
    var multiMode by remember(instance.name, folder) { mutableStateOf(false) }
    var picked by remember(instance.name, folder) { mutableStateOf<Set<String>>(emptySet()) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val label = if (shader) "光影" else "资源包"
        ImportUI.begin("正在导入$label", folder, uris.size)
        scope.launch {
            val result = importLocalFiles(context, uris, dir, { name ->
                name.endsWith(".zip", true) || name.endsWith(".zip.disabled", true)
            }) { step, done, total -> ImportUI.progress(step, done, total) }
            refresh++
            ImportUI.finish(
                if (result.imported > 0) "导入完成" else "没有导入文件",
                "成功 ${result.imported} 个"
            ) {
                showDialog(TclDialog.Info("导入结果", result.summary(label)))
            }
        }
    }
    val title = if (shader) "光影" else "资源包"
    SectionHeader(
        title,
        if (files.isEmpty()) "这个实例还没有安装$title，可在下载页获取。" else "共 ${files.size} 个文件，开启后写入 options.txt。"
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TinyButton("下载$title", TclButtonType.Highlight) {
                onOpenDownload(if (shader) "光影包" else "资源包")
            }
            TinyButton("导入") { importer.launch(arrayOf("*/*")) }
            TinyButton(if (multiMode) "完成" else "多选") {
                multiMode = !multiMode
                if (!multiMode) picked = emptySet()
            }
            TclIconButton(TclIcons.folder_open, 28.dp, 15.dp) {
                showDialog(TclDialog.FileBrowser("$folder 目录", dir.absolutePath))
            }
        }
    }
    GlassCard {
        if (files.isEmpty()) {
            EmptyHint("没有$title")
        } else {
            files.forEachIndexed { index, pack ->
                val name = pack.name.removeSuffix(".disabled")
                val enabled = if (shader) currentShader == name else enabledNames.any { it.equals(name, true) }
                val meta by produceState<PackInfo>(PackInfo(pack.name, "", 0), pack.absolutePath, pack.lastModified()) {
                    value = withContext(Dispatchers.IO) { InstanceTools.resourcePackInfo(pack) }
                }
                Row(Modifier.fillMaxWidth().height(42.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (multiMode) {
                        TclCheckbox(picked.contains(pack.name), "", {
                            picked = if (it) picked + pack.name else picked - pack.name
                        })
                        Spacer(Modifier.width(6.dp))
                    }
                    TclIcon(if (shader) TclIcons.sun else TclIcons.image, 18.dp, TclColors.Accent)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f).clickNoRipple {
                        if (multiMode) {
                            picked = if (picked.contains(pack.name)) picked - pack.name else picked + pack.name
                        } else {
                            info = pack
                        }
                    }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TclText(name, 10.8f, TclColors.Text, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                            if (shader && enabled) {
                                Spacer(Modifier.width(6.dp))
                                Tag("当前", TclColors.Green)
                            }
                        }
                        TclText(
                            listOfNotNull(
                                InstanceTools.humanSize(pack.length()),
                                meta.description.takeIf { it.isNotBlank() }?.take(36),
                                if (meta.format > 0) "格式 ${meta.format}" else null
                            ).joinToString(" · "),
                            8.5f,
                            TclColors.TextTertiary,
                            maxLines = 1
                        )
                    }
                    if (!multiMode) {
                        TclSwitch(enabled) { checked ->
                            val ok = if (shader) {
                                InstanceTools.setShader(instance, if (checked) name else null)
                            } else {
                                InstanceTools.setResourcePack(instance, name, checked)
                            }
                            if (ok) {
                                refresh++
                                onToast(if (checked) "已启用" else "已禁用", name)
                            } else onToast("写入失败", "无法修改 options.txt")
                        }
                        IconMenu(
                            listOf(
                                "查看信息" to { info = pack },
                                "重命名" to {
                                    showDialog(TclDialog.Input("重命名${title}", "保留 .zip 扩展名", pack.name) { value ->
                                        InstanceTools.rename(pack, renameKeepType(pack.name, value))
                                            .onSuccess { refresh++; onToast("已重命名", it.name) }
                                            .onFailure { onToast("重命名失败", it.message ?: "请重试") }
                                    })
                                },
                                "打开所在文件夹" to {
                                    showDialog(TclDialog.FileBrowser("$folder 目录", dir.absolutePath))
                                },
                                "分享文件" to {
                                    if (!InstanceTools.shareFile(context, pack)) onToast("无法分享", pack.name)
                                },
                                "删除" to {
                                    confirmDeleteInside(
                                        showDialog, onToast,
                                        "删除$title", "确定删除「${pack.name}」吗？",
                                        dir, pack,
                                        onDeleted = { refresh++ }
                                    )
                                }
                            ),
                            danger = setOf("删除")
                        )
                    }
                }
                if (index != files.lastIndex) DividerLine()
            }
            if (multiMode) {
                DividerLine()
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TclText("已选 ${picked.size} 个", 10f, TclColors.TextSecondary, modifier = Modifier.weight(1f))
                    TinyButton("删除所选", TclButtonType.Red) {
                        if (picked.isEmpty()) {
                            onToast("未选择文件", "请先勾选要删除的$title")
                        } else {
                            showDialog(
                                TclDialog.Confirm(
                                    "批量删除$title",
                                    "确定删除所选的 ${picked.size} 个文件吗？此操作不可撤销。"
                                , confirmText = "删除", danger = true) {
                                    var failed = 0
                                    picked.forEach { name ->
                                        val target = File(dir, name)
                                        if (!InstanceTools.deleteInside(dir, target)) failed++
                                    }
                                    picked = emptySet()
                                    refresh++
                                    onToast("批量删除完成", if (failed == 0) "已删除所选文件" else "有 $failed 个文件删除失败")
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    val selected = info
    if (selected != null) {
        val meta by produceState<PackInfo>(PackInfo(selected.name, "", 0), selected.absolutePath, selected.lastModified()) {
            value = withContext(Dispatchers.IO) { InstanceTools.resourcePackInfo(selected) }
        }
        val packName = selected.name.removeSuffix(".disabled")
        val enabled = if (shader) currentShader == packName else enabledNames.any {
            it.equals(packName, true)
        }
        TclDialogWindow(onDismiss = { info = null }) {
            val dismissDialog = LocalTclDialogDismiss.current
            Box(
                Modifier.widthIn(max = 430.dp).fillMaxWidth(0.92f)
                .tclDialogTransform(LocalTclDialogAnim.current)
                .shadow(20.dp, RoundedCornerShape(10.dp), ambientColor = TclColors.Text.copy(alpha = 0.32f), spotColor = TclColors.Text.copy(alpha = 0.32f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .clip(RoundedCornerShape(10.dp))
                    .background(TclColors.DialogBg).padding(20.dp)
            ) {
                Column {
                    DialogTitle("$title 信息")
                    TclText(selected.name.removeSuffix(".disabled"), 15f, TclColors.Text, FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    KVRow("大小", InstanceTools.humanSize(selected.length()), 72.dp)
                    KVRow("格式版本", if (meta.format > 0) meta.format.toString() else "未知", 72.dp)
                    KVRow("状态", if (enabled) "已启用" else "未启用", 72.dp)
                    if (meta.description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        TclText(meta.description, 11f, TclColors.TextSecondary, lineHeight = 16f)
                    }
                    Spacer(Modifier.height(8.dp))
                    TclText(selected.absolutePath, 9.5f, TclColors.TextTertiary, lineHeight = 13f)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TinyButton(if (enabled) "取消启用" else "启用", TclButtonType.Theme) {
                            val ok = if (shader) InstanceTools.setShader(instance, if (enabled) null else packName)
                            else InstanceTools.setResourcePack(instance, packName, !enabled)
                            if (ok) {
                                refresh++
                                onToast(if (enabled) "已取消启用" else "已启用", selected.name)
                                dismissDialog()
                            } else onToast("写入失败", "无法修改 options.txt")
                        }
                        TinyButton("关闭") { dismissDialog() }
                    }
                }
            }
        }
    }
}

@Composable
private fun SavesSection(
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenSection: (String) -> Unit,
    onOpenDownload: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember(instance.name) { mutableIntStateOf(0) }
    var saves by remember(instance.name, refresh) { mutableStateOf<List<SaveEntry>>(emptyList()) }
    LaunchedEffect(instance.name, refresh) {
        saves = withContext(Dispatchers.IO) { InstanceTools.saves(instance) }
    }
    var saveQuery by remember(instance.name) { mutableStateOf("") }
    var saveSort by remember(instance.name) { mutableIntStateOf(0) }
    val visibleSaves = remember(saves, saveQuery, saveSort) {
        val filtered = saves.filter {
            saveQuery.isBlank() || it.levelName.contains(saveQuery.trim(), true) || it.dir.name.contains(saveQuery.trim(), true)
        }
        if (saveSort == 1) filtered.sortedByDescending { it.lastPlayed } else filtered.sortedBy { it.levelName.lowercase() }
    }
    var pendingBackup by remember(instance.name) { mutableStateOf<SaveEntry?>(null) }
    var detail by remember(instance.name) { mutableStateOf<top.tcraft.launcher.SaveEntry?>(null) }
    var pendingImportSave by remember(instance.name) { mutableStateOf(false) }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val target = pendingBackup
        pendingBackup = null
        if (uri != null && target != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val temp = File(context.cacheDir, "${target.dir.name}.zip")
                        InstanceTools.zipFolder(target.dir, temp)
                        try {
                            context.contentResolver.openOutputStream(uri)?.use { output ->
                                temp.inputStream().use { it.copyTo(output) }
                                true
                            } ?: false
                        } finally {
                            temp.delete()
                        }
                    }.getOrDefault(false)
                }
                onToast(if (ok) "存档已备份" else "备份失败", target.levelName)
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        ImportUI.begin("正在导入存档", top.tcraft.launcher.SafImporter.displayName(context, uri))
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ImportUI.progress("读取存档", 0, 0)
                    val savesDir = InstanceTools.dirOf(instance, "saves").apply { mkdirs() }
                    val temp = File(context.cacheDir, "save-import-${System.currentTimeMillis()}.zip")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        temp.outputStream().use { output -> input.copyTo(output) }
                    } ?: throw IllegalStateException("无法读取文件")
                    val name = top.tcraft.launcher.SafImporter.displayName(context, uri)
                        .substringBeforeLast('.').ifBlank { "导入存档" }
                    val target = InstanceTools.uniqueFile(savesDir, name)
                    target.mkdirs()
                    ImportUI.progress("解压 $name", 0, 0)
                    val nestedRoot = runCatching {
                        java.util.zip.ZipFile(temp).use { zip ->
                            val roots = zip.entries().asSequence()
                                .map { it.name.substringBefore('/') }
                                .filter { it.isNotBlank() }.distinct().toList()
                            roots.singleOrNull()?.takeIf { root ->
                                zip.getEntry("$root/level.dat") != null
                            }
                        }
                    }.getOrNull()
                    if (nestedRoot != null) {
                        InstanceTools.unzipInto(temp, target).getOrThrow()
                        val nested = File(target, nestedRoot)
                        if (nested.isDirectory) {
                            val final = InstanceTools.uniqueFile(savesDir, nestedRoot)
                            nested.renameTo(final)
                            target.deleteRecursively()
                        }
                    } else {
                        InstanceTools.unzipInto(temp, target).getOrThrow()
                        if (!File(target, "level.dat").isFile) {
                            target.deleteRecursively()
                            throw IllegalStateException("压缩包内没有 level.dat，不是有效存档")
                        }
                    }
                    temp.delete()
                    true
                }
            }
            result.onSuccess {
                refresh++
                ImportUI.finish("导入完成", "可以在游戏中选择该世界")
            }.onFailure {
                ImportUI.fail(it.message ?: "请检查压缩包")
            }
        }
    }
    SectionHeader("存档", if (saves.isEmpty()) "还没有世界存档。" else "${saves.size} 个世界，可备份、重命名或导出。")
    {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TinyButton("下载世界", TclButtonType.Highlight) { onOpenDownload("世界") }
            TinyButton("导入存档") { importLauncher.launch(arrayOf("application/zip", "*/*")) }
            TclIconButton(TclIcons.folder_open, 28.dp, 15.dp) {
                showDialog(TclDialog.FileBrowser("saves 目录", InstanceTools.dirOf(instance, "saves").absolutePath))
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            top.tcraft.launcher.ui.components.TclInputField(
                saveQuery,
                "搜索世界名称",
                Modifier.weight(1f).height(31.dp)
            ) { saveQuery = it }
            TclDropdown(listOf("按名称", "按时间"), saveSort, Modifier.width(92.dp)) { saveSort = it }
        }
    }
    GlassCard {
        if (saves.isEmpty()) {
            EmptyHint("还没有存档")
        } else if (visibleSaves.isEmpty()) {
            EmptyHint("没有匹配的世界")
        } else {
            visibleSaves.forEachIndexed { index, save ->
                val iconState by produceState<ImageBitmap?>(null, save.icon?.absolutePath) {
                    value = withContext(Dispatchers.IO) { InstanceTools.saveIcon(save)?.asImageBitmap() }
                }
                val icon = iconState
                Row(
                    Modifier.fillMaxWidth().height(52.dp).clickNoRipple { detail = save },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (icon != null) {
                        Image(
                            bitmap = icon,
                            contentDescription = save.levelName,
                            modifier = Modifier.size(34.dp).clip(RoundedCornerShape(4.dp)),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        TclPic(R.drawable.grass, 34.dp)
                    }
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TclText(save.levelName, 11.2f, TclColors.Text, FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                            if (save.hardcore) {
                                Spacer(Modifier.width(5.dp))
                                Tag("极限", TclColors.RedDark)
                            }
                        }
                        TclText(
                            "${save.gameType} · ${save.version} · ${InstanceTools.humanSize(save.size)}",
                            8.5f,
                            TclColors.TextTertiary,
                            maxLines = 1
                        )
                    }
                    IconMenu(
                        listOf(
                            "查看详情" to { detail = save },
                            "分享存档" to {
                                scope.launch {
                                    val out = withContext(Dispatchers.IO) { WorldExport.export(context, save.dir) }
                                    if (out != null) {
                                        WorldExport.share(context, out)
                                        onToast("已生成存档压缩包", out.name)
                                    } else onToast("导出失败", save.levelName)
                                }
                            },
                            "备份到文件" to {
                                pendingBackup = save
                                backupLauncher.launch("${save.levelName}.zip")
                            },
                            "重命名" to {
                                showDialog(TclDialog.Input("重命名存档", "修改世界文件夹名称，不会修改游戏内世界名称", save.dir.name) { value ->
                                    InstanceTools.rename(save.dir, value)
                                        .onSuccess { refresh++; onToast("已重命名", it.name) }
                                        .onFailure { onToast("重命名失败", it.message ?: "请重试") }
                                })
                            },
                            "打开所在文件夹" to {
                                showDialog(TclDialog.FileBrowser("saves 目录", InstanceTools.dirOf(instance, "saves").absolutePath))
                            },
                            "删除" to {
                                confirmDeleteInside(
                                    showDialog, onToast,
                                    "删除存档", "确定删除「${save.levelName}」吗？整个存档文件夹会被永久删除。",
                                    InstanceTools.dirOf(instance, "saves"), save.dir,
                                    name = save.levelName, successTitle = "已删除存档",
                                    onDeleted = { refresh++ }
                                )
                            }
                        ),
                        danger = setOf("删除")
                    )
                }
                if (index != visibleSaves.lastIndex) DividerLine()
            }
        }
    }
    val selected = detail
    if (selected != null) {
        TclDialogWindow(onDismiss = { detail = null }) {
            val dismissDialog = LocalTclDialogDismiss.current
            Box(
                Modifier.widthIn(max = 430.dp).fillMaxWidth(0.92f)
                    .tclDialogTransform(LocalTclDialogAnim.current)
                    .shadow(20.dp, RoundedCornerShape(10.dp), ambientColor = TclColors.Text.copy(alpha = 0.32f), spotColor = TclColors.Text.copy(alpha = 0.32f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .clip(RoundedCornerShape(10.dp))
                    .background(TclColors.DialogBg).padding(20.dp)
            ) {
                Column {
                    DialogTitle("存档详情")
                    TclText(selected.levelName, 16f, TclColors.Text, FontWeight.Bold)
                    TclText("文件夹：${selected.dir.name}", 11f, TclColors.TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    KVRow("游戏版本", selected.version, 72.dp)
                    KVRow("游戏模式", selected.gameType, 72.dp)
                    KVRow("难度", selected.difficulty, 72.dp)
                    KVRow("允许作弊", if (selected.cheats) "是" else "否", 72.dp)
                    KVRow("极限模式", if (selected.hardcore) "是" else "否", 72.dp)
                    KVRow("最后游玩", formatTime(selected.lastPlayed), 72.dp)
                    KVRow("占用空间", InstanceTools.humanSize(selected.size), 72.dp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TinyButton("备份", TclButtonType.Theme) {
                            pendingBackup = selected
                            dismissDialog()
                            backupLauncher.launch("${selected.levelName}.zip")
                        }
                        TinyButton("数据包") {
                            dismissDialog()
                            onOpenSection("savesdatapack")
                        }
                        TinyButton("关闭") { dismissDialog() }
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveDatapacksSection(
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenDownload: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember(instance.name) { mutableIntStateOf(0) }
    var saves by remember(instance.name, refresh) { mutableStateOf<List<SaveEntry>>(emptyList()) }
    LaunchedEffect(instance.name, refresh) {
        saves = withContext(Dispatchers.IO) { InstanceTools.saves(instance, computeSize = false) }
    }
    var pendingSave by remember(instance.name) { mutableStateOf<File?>(null) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val save = pendingSave
        pendingSave = null
        if (uri == null || save == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                InstanceTools.copyInto(context, uri, File(save, "datapacks"))
            }
            result.onSuccess {
                refresh++
                onToast("数据包已安装", it.name)
            }.onFailure { onToast("安装失败", it.message ?: "请重试") }
        }
    }
    SectionHeader("存档数据包", if (saves.isEmpty()) "还没有存档。" else "按世界管理 datapacks，禁用会移动到 .tcl_disabled。") {
        TinyButton("下载数据包", TclButtonType.Highlight) { onOpenDownload("数据包") }
    }
    GlassCard {
        if (saves.isEmpty()) {
            EmptyHint("没有存档")
        } else {
            saves.forEachIndexed { index, save ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        TclText(save.levelName, 12f, TclColors.Text, FontWeight.SemiBold, maxLines = 1)
                        TclText(save.dir.name, 8.5f, TclColors.TextTertiary, maxLines = 1)
                    }
                    TinyButton("安装", TclButtonType.Normal) {
                        pendingSave = save.dir
                        importer.launch(arrayOf("application/zip", "*/*"))
                    }
                }
                Spacer(Modifier.height(5.dp))
                val packs by produceState<Pair<List<File>, List<File>>>(
                    emptyList<File>() to emptyList(),
                    save.dir.absolutePath,
                    refresh
                ) {
                    value = withContext(Dispatchers.IO) { InstanceTools.datapacks(save.dir) }
                }
                val (active, disabled) = packs
                if (active.isEmpty() && disabled.isEmpty()) {
                    TclText("  没有数据包", 10f, TclColors.TextTertiary)
                } else {
                    active.forEach { pack ->
                        DatapackRow(pack, true, instance, save.dir, onToast) { refresh++ }
                    }
                    disabled.forEach { pack ->
                        DatapackRow(pack, false, instance, save.dir, onToast) { refresh++ }
                    }
                }
                if (index != saves.lastIndex) {
                    Spacer(Modifier.height(8.dp))
                    DividerLine()
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun DatapackRow(
    pack: File,
    enabled: Boolean,
    instance: Instance,
    saveDir: File,
    onToast: (String, String) -> Unit,
    onChange: () -> Unit
) {
    Row(Modifier.fillMaxWidth().height(32.dp).padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        TclIcon(TclIcons.packageIcon, 14.dp, if (enabled) TclColors.Accent else TclColors.TextTertiary)
        Spacer(Modifier.width(7.dp))
        TclText(pack.name, 10f, if (enabled) TclColors.Text else TclColors.TextTertiary, modifier = Modifier.weight(1f), maxLines = 1)
        TclText(InstanceTools.humanSize(pack.length()), 8.5f, TclColors.TextTertiary)
        Spacer(Modifier.width(7.dp))
        TclSwitch(enabled) { checked ->
            if (InstanceTools.toggleDatapack(saveDir, pack, checked)) {
                onChange()
                onToast(if (checked) "已启用数据包" else "已禁用数据包", pack.name)
            } else onToast("操作失败", "无法移动 ${pack.name}")
        }
    }
}

// Single delete-confirm flow: danger dialog -> deleteInside -> refresh + toast.
private fun confirmDeleteInside(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    title: String,
    message: String,
    dir: java.io.File,
    file: java.io.File,
    name: String = file.name,
    successTitle: String = "已删除",
    onDeleted: () -> Unit
) {
    showDialog(TclDialog.Confirm(title, message, confirmText = "删除", danger = true) {
        if (InstanceTools.deleteInside(dir, file)) {
            onDeleted()
            onToast(successTitle, name)
        } else onToast("删除失败", "文件可能被占用")
    })
}

private fun formatTime(time: Long): String =
    SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.CHINA).format(Date(time))

@Composable
private fun SchematicsSection(
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember(instance.name) { mutableIntStateOf(0) }
    var files by remember(instance.name, refresh) { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(instance.name, refresh) {
        files = withContext(Dispatchers.IO) { InstanceTools.schematics(instance) }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val dir = InstanceTools.dirOf(instance, "schematics").apply { mkdirs() }
        ImportUI.begin("正在导入原理图", "schematics", uris.size)
        scope.launch {
            val result = importLocalFiles(context, uris, dir, { name ->
                val lower = name.lowercase(Locale.ROOT)
                lower.endsWith(".schematic") || lower.endsWith(".schem") ||
                    lower.endsWith(".nbt") || lower.endsWith(".litematic")
            }) { step, done, total -> ImportUI.progress(step, done, total) }
            refresh++
            ImportUI.finish(
                if (result.imported > 0) "导入完成" else "没有导入文件",
                "成功 ${result.imported} 个"
            ) {
                showDialog(TclDialog.Info("导入结果", result.summary("schematics")))
            }
        }
    }
    SectionHeader(
        "原理图",
        if (files.isEmpty()) "还没有原理图。支持 .schematic、.schem、.nbt 与 .litematic。" else "共 ${files.size} 个原理图。"
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TinyButton("导入", TclButtonType.Highlight) { importer.launch(arrayOf("*/*")) }
            TclIconButton(TclIcons.folder_open, 28.dp, 15.dp) {
                showDialog(TclDialog.FileBrowser("schematics 目录", InstanceTools.dirOf(instance, "schematics").absolutePath))
            }
        }
    }
    GlassCard {
        if (files.isEmpty()) {
            EmptyHint("没有原理图")
        } else {
            files.forEachIndexed { index, file ->
                Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
                    TclIcon(TclIcons.layers, 16.dp, TclColors.Accent)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        TclText(file.name, 10.8f, TclColors.Text, maxLines = 1)
                        TclText(
                            "${InstanceTools.humanSize(file.length())} · ${file.parentFile?.name ?: ""}",
                            8.5f,
                            TclColors.TextTertiary,
                            maxLines = 1
                        )
                    }
                    IconMenu(
                        listOf(
                            "分享文件" to {
                                if (!InstanceTools.shareFile(context, file)) onToast("无法分享", file.name)
                            },
                            "打开所在文件夹" to {
                                showDialog(TclDialog.FileBrowser("原理图目录", file.parentFile?.absolutePath.orEmpty()))
                            },
                            "重命名" to {
                                showDialog(TclDialog.Input("重命名原理图", "保留原扩展名", file.name) { value ->
                                    val ext = file.extension
                                    val target = if (value.endsWith(".$ext", true)) value else "$value.$ext"
                                    InstanceTools.rename(file, target)
                                        .onSuccess { refresh++; onToast("已重命名", it.name) }
                                        .onFailure { onToast("重命名失败", it.message ?: "请重试") }
                                })
                            },
                            "删除" to {
                                confirmDeleteInside(
                                    showDialog, onToast,
                                    "删除原理图", "确定删除「${file.name}」吗？",
                                    file.parentFile ?: file, file,
                                    onDeleted = { refresh++ }
                                )
                            }
                        ),
                        danger = setOf("删除")
                    )
                }
                if (index != files.lastIndex) DividerLine()
            }
        }
    }
}

@Composable
private fun ScreenshotsSection(
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val copyShot: (java.io.File) -> Unit = { shot ->
        runCatching {
            val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", shot)
            val clip = android.content.ClipData.newUri(context.contentResolver, shot.name, uri)
            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            clipboard.setPrimaryClip(clip)
        }.onSuccess {
            onToast("已复制图片", shot.name)
        }.onFailure {
            onToast("复制失败", it.message ?: "无法写入剪贴板")
        }
    }
    var refresh by remember(instance.name) { mutableIntStateOf(0) }
    var shots by remember(instance.name, refresh) { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(instance.name, refresh) {
        shots = withContext(Dispatchers.IO) { InstanceTools.screenshots(instance) }
    }
    var preview by remember(instance.name) { mutableStateOf<File?>(null) }
    SectionHeader(
        "截图",
        if (shots.isEmpty()) "还没有截图，游戏内按 F2 后会保存在 screenshots 目录。" else "共 ${shots.size} 张，点击可全屏预览。"
    ) {
        TclIconButton(TclIcons.folder_open, 28.dp, 15.dp) {
            showDialog(TclDialog.FileBrowser("screenshots 目录", InstanceTools.dirOf(instance, "screenshots").absolutePath))
        }
    }
    GlassCard {
        if (shots.isEmpty()) {
            EmptyHint("没有截图")
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = when {
                    maxWidth < 360.dp -> 2
                    maxWidth < 620.dp -> 3
                    else -> 4
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    shots.chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { shot ->
                                val bitmapState by produceState<ImageBitmap?>(null, shot.absolutePath, shot.lastModified()) {
                                    value = withContext(Dispatchers.IO) {
                                        InstanceTools.decodeSampledBitmap(shot, 360)?.asImageBitmap()
                                    }
                                }
                                val bitmap = bitmapState
                                Column(Modifier.weight(1f)) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(TclColors.fieldBg)
                                            .clickNoRipple { preview = shot }
                                    ) {
                                        if (bitmap != null) {
                                            Image(
                                                bitmap = bitmap,
                                                contentDescription = shot.name,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            TclText("无法预览", 9f, TclColors.TextTertiary, modifier = Modifier.align(Alignment.Center))
                                        }
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    TclText(shot.name, 8.5f, TclColors.TextSecondary, maxLines = 1)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TclText("分享", 8.5f, TclColors.Accent, modifier = Modifier.clickNoRipple {
                                            if (!InstanceTools.shareFile(context, shot, "image/*")) onToast("无法分享", shot.name)
                                        })
                                        TclText("复制", 8.5f, TclColors.TextSecondary, modifier = Modifier.clickNoRipple { copyShot(shot) })
                                        TclText("设为背景", 8.5f, TclColors.TextSecondary, modifier = Modifier.clickNoRipple {
                                            // A full-size screenshot copy belongs on IO, not the
                                            // input/render thread of the tap handler.
                                            scope.launch {
                                                val copy = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        val target = java.io.File(
                                                            top.tcraft.launcher.WallpaperStore.dir(context),
                                                            "screenshot-${System.currentTimeMillis()}.png"
                                                        )
                                                        shot.copyTo(target, overwrite = true)
                                                        target
                                                    }
                                                }
                                                copy.onSuccess { target ->
                                                    runCatching {
                                                        top.tcraft.launcher.WallpaperStore.select(context, target)
                                                        top.tcraft.launcher.VideoWallpaperStore.clear()
                                                    }.onSuccess {
                                                        onToast("已设为背景", shot.name)
                                                    }.onFailure {
                                                        onToast("设置失败", it.message ?: "无法复制图片")
                                                    }
                                                }.onFailure {
                                                    onToast("设置失败", it.message ?: "无法复制图片")
                                                }
                                            }
                                        })
                                        TclText("删除", 8.5f, TclColors.Red, modifier = Modifier.clickNoRipple {
                                            confirmDeleteInside(
                                                showDialog, onToast,
                                                "删除截图", "确定删除「${shot.name}」吗？",
                                                InstanceTools.dirOf(instance, "screenshots"), shot,
                                                onDeleted = { refresh++ }
                                            )
                                        })
                                    }
                                }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
    val selected = preview
    if (selected != null) {
        val bitmapState by produceState<ImageBitmap?>(null, selected.absolutePath, selected.lastModified()) {
            value = withContext(Dispatchers.IO) {
                InstanceTools.decodeSampledBitmap(selected, 1080)?.asImageBitmap()
            }
        }
        val bitmap = bitmapState
        TclDialogWindow(onDismiss = { preview = null }) {
            val dismissDialog = LocalTclDialogDismiss.current
            Column(
                Modifier.fillMaxWidth(0.96f)
                .tclDialogTransform(LocalTclDialogAnim.current)
                .shadow(20.dp, RoundedCornerShape(8.dp), ambientColor = TclColors.Text.copy(alpha = 0.32f), spotColor = TclColors.Text.copy(alpha = 0.32f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.94f)).padding(10.dp)
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = selected.name,
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.Fit
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TclText(selected.name, 10f, Color.White, modifier = Modifier.weight(1f), maxLines = 1)
                    TinyButton("复制", TclButtonType.Dark) { copyShot(selected) }
                    TinyButton("关闭", TclButtonType.Dark) { dismissDialog() }
                }
            }
        }
    }
}

@Composable
private fun ServersSection(
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember(instance.name) { mutableIntStateOf(0) }
    var servers by remember(instance.name, refresh) { mutableStateOf<List<ServerEntry>>(emptyList()) }
    LaunchedEffect(instance.name, refresh) {
        servers = withContext(Dispatchers.IO) { InstanceTools.servers(instance) }
    }
    var statuses by remember(instance.name) { mutableStateOf<Map<String, ServerStatus>>(emptyMap()) }
    var editing by remember(instance.name) { mutableStateOf<ServerEntry?>(null) }
    var adding by remember(instance.name) { mutableStateOf(false) }
    var busy by remember(instance.name) { mutableStateOf<String?>(null) }

    SectionHeader(
        "服务器",
        if (servers.isEmpty()) "还没有收藏的服务器。添加后会写入 servers.dat。" else "共 ${servers.size} 个服务器，可测速、编辑或直接加入。"
    ) {
        TinyButton("同步到游戏内", TclButtonType.Normal) {
            ServerListStore.save(context, servers.map { top.tcraft.launcher.QuickServerEntry(it.name, it.address) })
            onToast("已同步到游戏内列表", "${servers.size} 个服务器")
        }
        TinyButton("添加", TclButtonType.Highlight) { adding = true }
    }
    GlassCard {
        if (servers.isEmpty()) {
            EmptyHint("没有服务器")
        } else {
            servers.forEachIndexed { index, server ->
                val status = statuses[server.address]
                Row(Modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(38.dp).clip(RoundedCornerShape(5.dp)).background(TclColors.fieldBg),
                        contentAlignment = Alignment.Center
                    ) {
                        TclIcon(TclIcons.server, 20.dp, TclColors.Accent)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TclText(server.name, 11.5f, TclColors.Text, FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                            Spacer(Modifier.width(6.dp))
                            when {
                                status == null -> Unit
                                status.online -> Tag("${status.players}/${status.maxPlayers}", TclColors.Green)
                                else -> Tag("离线", TclColors.TextTertiary)
                            }
                        }
                        TclText(server.address, 8.8f, TclColors.TextTertiary, maxLines = 1)
                        if (status?.online == true) {
                            TclText(
                                "${status.latency} ms · ${status.version} · ${status.motd}",
                                8.3f,
                                TclColors.TextSecondary,
                                maxLines = 1
                            )
                        } else if (status != null) {
                            TclText(status.error, 8.3f, TclColors.RedDark, maxLines = 1)
                        }
                    }
                    if (busy == server.address) {
                        TclText("测试中", 9f, TclColors.TextTertiary)
                    } else {
                        TclIconButton(TclIcons.refresh_cw, 26.dp, 13.dp) {
                            busy = server.address
                            scope.launch {
                                val result = withContext(Dispatchers.IO) { InstanceTools.ping(server.address) }
                                statuses = statuses + (server.address to result)
                                busy = null
                            }
                        }
                    }
                    IconMenu(
                        listOf(
                            "加入服务器" to {
                                val (host, port) = InstanceTools.splitAddress(server.address)
                                top.tcraft.launcher.GameLauncher.launch(
                                    context,
                                    instance,
                                    listOf("--server", host, "--port", port.toString())
                                ) { error, log ->
                                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                                        if (error != null) onToast("无法启动", error)
                                        else onToast("正在加入服务器", server.name)
                                    }
                                }
                            },
                            "编辑" to { editing = server },
                            "复制地址" to {
                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("服务器地址", server.address))
                                onToast("已复制地址", server.address)
                            },
                            "删除" to {
                                showDialog(
                                    TclDialog.Confirm("删除服务器", "确定从 servers.dat 删除「${server.name}」吗？", confirmText = "删除", danger = true) {
                                        val next = servers.filterNot { it.address == server.address && it.name == server.name }
                                        if (InstanceTools.writeServers(instance, next)) {
                                            refresh++
                                            onToast("已删除", server.name)
                                        } else onToast("删除失败", "无法写入 servers.dat")
                                    }
                                )
                            }
                        ),
                        danger = setOf("删除")
                    )
                }
                if (index != servers.lastIndex) DividerLine()
            }
        }
    }
    if (adding || editing != null) {
        val initial = editing
        ServerEditDialog(
            initial = initial,
            onClose = { adding = false; editing = null },
            onSave = { name, address ->
                val cleanAddress = address.trim()
                if (cleanAddress.isBlank()) {
                    onToast("地址不能为空", "例如 mc.example.com:25565")
                } else {
                    val next = servers.toMutableList()
                    val entry = ServerEntry(name.trim().ifBlank { cleanAddress }, cleanAddress, initial?.icon)
                    if (initial == null) {
                        if (next.any { it.address.equals(cleanAddress, true) }) {
                            onToast("服务器已存在", cleanAddress)
                        } else {
                            next.add(entry)
                        }
                    } else {
                        val index = next.indexOfFirst { it.name == initial.name && it.address == initial.address }
                        if (index >= 0) next[index] = entry else next.add(entry)
                    }
                    if (InstanceTools.writeServers(instance, next)) {
                        refresh++
                        onToast(if (initial == null) "服务器已添加" else "服务器已保存", entry.name)
                    } else onToast("保存失败", "无法写入 servers.dat")
                }
                adding = false
                editing = null
            }
        )
    }
}

@Composable
private fun ServerEditDialog(
    initial: ServerEntry?,
    onClose: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var address by remember(initial) { mutableStateOf(initial?.address.orEmpty()) }
    TclDialogWindow(onDismiss = onClose) {
        val dismissDialog = LocalTclDialogDismiss.current
        Box(
            Modifier.widthIn(max = 410.dp).fillMaxWidth(0.92f)
            .tclDialogTransform(LocalTclDialogAnim.current)
            .shadow(20.dp, RoundedCornerShape(10.dp), ambientColor = TclColors.Text.copy(alpha = 0.32f), spotColor = TclColors.Text.copy(alpha = 0.32f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .clip(RoundedCornerShape(10.dp))
                .background(TclColors.DialogBg).padding(20.dp)
        ) {
            Column {
                DialogTitle(if (initial == null) "添加服务器" else "编辑服务器")
                TclText("名称", 11f, TclColors.TextSecondary)
                top.tcraft.launcher.ui.components.TclInputField(name, "服务器名称", Modifier.fillMaxWidth().height(32.dp)) { name = it }
                Spacer(Modifier.height(8.dp))
                TclText("地址", 11f, TclColors.TextSecondary)
                top.tcraft.launcher.ui.components.TclInputField(address, "play.example.com:25565", Modifier.fillMaxWidth().height(32.dp)) { address = it }
                TclText("支持 域名:端口，默认端口 25565。", 9.5f, TclColors.TextTertiary)
                Spacer(Modifier.height(10.dp))
                DialogButtons {
                    TinyButton("取消") { dismissDialog() }
                    TinyButton(if (initial == null) "添加" else "保存", TclButtonType.Theme) { onSave(name, address) }
                }
            }
        }
    }
}

@Composable
private fun JarInJarSection(
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember(instance.name) { mutableIntStateOf(0) }
    var nested by remember(instance.name, refresh) { mutableStateOf<List<NestedJar>>(emptyList()) }
    LaunchedEffect(instance.name, refresh) {
        nested = withContext(Dispatchers.IO) { InstanceTools.nestedJars(instance) }
    }
    var exporting by remember(instance.name) { mutableStateOf(false) }
    var pendingExport by remember(instance.name) { mutableStateOf<List<NestedJar>>(emptyList()) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val items = pendingExport
        pendingExport = emptyList()
        if (uri == null || items.isEmpty()) return@rememberLauncherForActivityResult
        exporting = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: throw java.io.IOException(Lang.translate("无法写入所选位置"))
                    stream.use { InstanceTools.writeNestedZip(items, it).getOrThrow() }
                }
            }
            exporting = false
            result.fold(
                onSuccess = { count ->
                    onToast(String.format(Locale.ROOT, Lang.translate("已导出 %d 个内嵌依赖！"), count), "")
                },
                onFailure = { err ->
                    if (err is kotlinx.coroutines.CancellationException) throw err
                    onToast(Lang.translate("导出全部内嵌依赖失败"), err.message ?: "")
                }
            )
        }
    }
    fun exportGroup(items: List<NestedJar>, fallbackName: String) {
        if (exporting || items.isEmpty()) return
        pendingExport = items
        val safe = fallbackName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "nested" }
        exportLauncher.launch("$safe-nested.zip")
    }
    var query by remember(instance.name) { mutableStateOf("") }
    val grouped = nested.filter { query.isBlank() || it.outer.name.contains(query, true) || it.path.contains(query, true) }
        .groupBy { it.outer }
    SectionHeader(
        "嵌套依赖",
        if (nested.isEmpty()) "没有发现 Jar-in-Jar 嵌套依赖。" else "共 ${nested.size} 个嵌套 Jar，分布在 ${nested.map { it.outer }.distinct().size} 个 Mod 中。"
    ) {
        TclIconButton(TclIcons.folder_open, 28.dp, 15.dp) {
            showDialog(TclDialog.FileBrowser("mods 目录", InstanceTools.dirOf(instance, "mods").absolutePath))
        }
    }
    PcFlowRow(horizontalGap = 10.dp, verticalGap = 8.dp) {
        TclButton("导出全部内嵌依赖", TclButtonType.Highlight, enabled = nested.isNotEmpty() && !exporting, minHeight = 30.dp) {
            exportGroup(nested, instance.name)
        }
        TclButton("刷新", TclButtonType.Normal, minHeight = 30.dp) { refresh++ }
    }
    Spacer(Modifier.height(10.dp))
    GlassCard {
        SearchField(query, "搜索 Mod 或嵌套路径", Modifier.fillMaxWidth(), height = 30.dp) { query = it }
        Spacer(Modifier.height(6.dp))
        if (grouped.isEmpty()) {
            EmptyHint("没有嵌套 Jar")
        } else {
            grouped.entries.forEachIndexed { index, entry ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TclIcon(TclIcons.boxes, 15.dp, TclColors.Accent)
                    Spacer(Modifier.width(7.dp))
                    TclText(entry.key.name, 11f, TclColors.Text, FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                    TclText("${entry.value.size} 个", 8.5f, TclColors.TextTertiary)
                    Spacer(Modifier.width(6.dp))
                    TinyButton("导出全部", TclButtonType.Normal) { exportGroup(entry.value, entry.key.nameWithoutExtension) }
                }
                entry.value.take(40).forEach { jar ->
                    Row(Modifier.fillMaxWidth().height(30.dp).padding(start = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                        TclText(jar.path, 9f, TclColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 1)
                        TclText(InstanceTools.humanSize(jar.size), 8f, TclColors.TextTertiary)
                        Spacer(Modifier.width(6.dp))
                        TinyButton("导出", TclButtonType.Normal) {
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    val dir = File(context.filesDir, "TCL/Export/Nested")
                                    InstanceTools.extractNestedJar(jar, dir)
                                }
                                res.onSuccess {
                                    if (InstanceTools.shareFile(context, it)) onToast("已导出", it.name)
                                    else onToast("分享失败", it.name)
                                }.onFailure { e -> onToast("导出失败", e.message ?: "请重试") }
                            }
                        }
                    }
                }
                if (entry.value.size > 40) {
                    TclText("  仅显示前 40 个，使用搜索定位其余条目。", 8.5f, TclColors.TextTertiary)
                }
                if (index != grouped.size - 1) {
                    Spacer(Modifier.height(6.dp))
                    DividerLine()
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun PackListSection(
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var refresh by remember(instance.name) { mutableIntStateOf(0) }
    var downloading by remember(instance.name) { mutableStateOf(false) }
    var progressText by remember(instance.name) { mutableStateOf("") }
    var manifest by remember(instance.name, refresh) { mutableStateOf<PackManifest?>(null) }
    LaunchedEffect(instance.name, refresh) {
        manifest = withContext(Dispatchers.IO) { InstanceTools.packManifest(instance) }
    }
    val m = manifest
    SectionHeader(
        "整合包清单",
        if (m == null) "实例目录中没有 .mrpack / .zip 整合包文件。" else "从 ${m.file.name} 读取组件清单。"
    ) {
        if (m != null) {
            TinyButton(if (downloading) "下载中" else "下载缺失", TclButtonType.Highlight) {
                if (downloading) return@TinyButton
                val missing = m.entries.count { !it.present && it.url.isNotBlank() }
                if (missing == 0) {
                    onToast("没有缺失文件", "所有可下载条目都已存在")
                } else {
                    downloading = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            InstanceTools.downloadMissing(m, instance) { progress ->
                                scope.launch(Dispatchers.Main) { progressText = progress }
                            }
                        }
                        downloading = false
                        progressText = ""
                        refresh++
                        onToast("下载完成", "成功 ${result.first} 个，失败 ${result.second} 个")
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
        }
        TinyButton("刷新") { refresh++ }
    }
    if (m == null) {
        GlassCard {
            EmptyHint("请把原始 .mrpack 或含 modrinth.index.json 的 .zip 放入实例目录")
            Spacer(Modifier.height(6.dp))
            TclText(
                "Modrinth 整合包会读取 files 列表并核对本地是否已有对应文件；CurseForge 整合包会列出工程与文件编号。",
                10.5f,
                TclColors.TextTertiary,
                lineHeight = 15f
            )
        }
        return
    }
    GlassCard(title = m.kind + " 整合包") {
        TclText(m.name, 14f, TclColors.Text, FontWeight.Bold)
        TclText(
            "版本 ${m.version.ifBlank { "未知" }} · Minecraft ${m.minecraft.ifBlank { "未知" }} · ${m.loader}",
            10.5f,
            TclColors.TextSecondary
        )
        Spacer(Modifier.height(6.dp))
        val done = m.entries.count { it.present }
        TclText("已存在 $done / ${m.entries.size} 个文件", 10.5f, TclColors.TextTertiary)
        if (downloading) {
            Spacer(Modifier.height(4.dp))
            TclProgress(0.45f, Modifier.fillMaxWidth())
            TclText(progressText, 9.5f, TclColors.TextTertiary, maxLines = 1)
        }
    }
    Spacer(Modifier.height(8.dp))
    GlassCard(title = "组件清单") {
        m.entries.forEachIndexed { index, entry ->
            Row(Modifier.fillMaxWidth().height(38.dp), verticalAlignment = Alignment.CenterVertically) {
                TclIcon(
                    if (entry.present) TclIcons.check else TclIcons.download,
                    14.dp,
                    if (entry.present) TclColors.Green else TclColors.Orange
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    TclText(entry.name, 10.2f, TclColors.Text, maxLines = 1)
                    TclText(entry.path, 8f, TclColors.TextTertiary, maxLines = 1)
                }
                TclText(
                    if (entry.present) "已存在" else InstanceTools.humanSize(entry.size),
                    8.2f,
                    if (entry.present) TclColors.Green else TclColors.TextTertiary
                )
            }
            if (index != m.entries.lastIndex) DividerLine()
        }
    }
}

private data class UpdateGroup(val label: String, val updates: List<top.tcraft.launcher.ModUpdate>)

@Composable
private fun UpdatesSection(
    instance: Instance,
    onToast: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var modUpdates by remember(instance.name) { mutableStateOf<List<top.tcraft.launcher.ModUpdate>>(emptyList()) }
    var packUpdates by remember(instance.name) { mutableStateOf<List<top.tcraft.launcher.ModUpdate>>(emptyList()) }
    var shaderUpdates by remember(instance.name) { mutableStateOf<List<top.tcraft.launcher.ModUpdate>>(emptyList()) }
    var loading by remember(instance.name) { mutableStateOf(true) }
    var error by remember(instance.name) { mutableStateOf<String?>(null) }
    var reload by remember(instance.name) { mutableIntStateOf(0) }
    var filter by remember(instance.name) { mutableIntStateOf(0) }
    var applyingAll by remember(instance.name) { mutableStateOf(false) }
    var applying by remember(instance.name) { mutableStateOf<String?>(null) }

    LaunchedEffect(instance.name, reload) {
        loading = true
        error = null
        val firstError = ArrayList<String>()
        val mods = runCatching { ModrinthService.checkUpdates(instance) }
            .onFailure { firstError.add("Mod：${it.message ?: "失败"}") }
            .getOrDefault(emptyList())
        val packs = runCatching { ModrinthService.checkResourceUpdates(instance, "resourcepacks") }
            .onFailure { firstError.add("资源包：${it.message ?: "失败"}") }
            .getOrDefault(emptyList())
        val shaders = runCatching { ModrinthService.checkResourceUpdates(instance, "shaderpacks") }
            .onFailure { firstError.add("光影：${it.message ?: "失败"}") }
            .getOrDefault(emptyList())
        modUpdates = mods
        packUpdates = packs
        shaderUpdates = shaders
        error = firstError.joinToString("；").ifBlank { null }
        loading = false
    }

    val groups = listOf(
        UpdateGroup("Mod", modUpdates),
        UpdateGroup("资源包", packUpdates),
        UpdateGroup("光影", shaderUpdates)
    )
    val visible = if (filter == 0) groups else groups.filter { it.label == groups.getOrNull(filter - 1)?.label }
    val total = groups.sumOf { it.updates.size }
    SectionHeader(
        "更新",
        when {
            loading -> "正在通过 SHA1 校验已安装文件…"
            error != null -> "部分检查失败：$error"
            total == 0 -> "Mod、资源包与光影都是最新版本。"
            else -> "发现 $total 个可更新文件。"
        }
    ) {
        if (total > 0) {
            TinyButton(if (applyingAll) "更新中" else "全部更新", TclButtonType.Highlight) {
                if (applyingAll) return@TinyButton
                applyingAll = true
                scope.launch {
                    var ok = 0
                    var failed = 0
                    groups.forEach { group ->
                        group.updates.forEach { update ->
                            runCatching { ModrinthService.applyUpdate(update) }
                                .onSuccess { ok++ }
                                .onFailure { failed++ }
                        }
                    }
                    applyingAll = false
                    onToast("批量更新完成", "成功 $ok 个，失败 $failed 个")
                    reload++
                }
            }
            Spacer(Modifier.width(6.dp))
        }
        TinyButton("重试", TclButtonType.Normal) { reload++ }
    }
    if (loading) {
        TclLoadCard("检查更新", "正在读取 Modrinth 版本信息…")
        return
    }
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclText("显示范围", 11.5f, TclColors.TextSecondary, modifier = Modifier.weight(1f))
            TclDropdown(listOf("全部", "Mod", "资源包", "光影"), filter, Modifier.width(110.dp)) { filter = it }
        }
        Spacer(Modifier.height(4.dp))
        if (error != null) {
            TclText(error ?: "", 10.5f, TclColors.RedDark, lineHeight = 15f)
            Spacer(Modifier.height(5.dp))
        }
        val rows = visible.flatMap { group -> group.updates.map { group.label to it } }
        if (rows.isEmpty()) {
            EmptyHint("没有可更新的文件")
        } else {
            rows.forEachIndexed { index, pair ->
                val (label, update) = pair
                Row(Modifier.fillMaxWidth().height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                    Tag(label, TclColors.Accent)
                    Spacer(Modifier.width(7.dp))
                    Column(Modifier.weight(1f)) {
                        TclText(update.file.name, 10.2f, TclColors.Text, maxLines = 1)
                        TclText("${update.currentName} → ${update.latestName}", 8.5f, TclColors.TextTertiary, maxLines = 1)
                    }
                    TclButton(
                        if (applying == update.file.name) "更新中" else "更新",
                        TclButtonType.Highlight,
                        Modifier.height(25.dp)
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
                    IconMenu(
                        listOf(
                            "回滚上次更新" to {
                                val backup = InstanceTools.latestBackup(update.file)
                                if (backup == null) {
                                    onToast("没有备份", "这个文件还没有由启动器更新过")
                                } else {
                                    InstanceTools.restoreBackup(update.file)
                                        .onSuccess { onToast("已回滚", it.name); reload++ }
                                        .onFailure { onToast("回滚失败", it.message ?: "请重试") }
                                }
                            },
                            "分享当前文件" to {
                                if (!InstanceTools.shareFile(context, update.file)) {
                                    onToast("无法分享", update.file.name)
                                }
                            }
                        )
                    )
                }
                if (index != rows.lastIndex) DividerLine()
            }
        }
    }
}

@Composable
private fun ExportSection(
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val root = remember(instance.name) { InstancePaths.dataDir(instance) }
    val visible by produceState(emptyList<ExportOption>(), instance.name) {
        value = withContext(Dispatchers.IO) { InstanceTools.exportOptionList(root, instance) }
    }
    val subOptions by produceState(emptyList<ExportOption>(), instance.name) {
        value = withContext(Dispatchers.IO) {
            val blacklist = listOf("Quark Programmer Art.zip", "+ EuphoriaPatches_", "TCL Skin.zip")
            val out = ArrayList<ExportOption>()
            listOf("saves" to "存档", "resourcepacks" to "资源包", "shaderpacks" to "光影包").forEach { (folder, label) ->
                val dir = File(root, folder)
                dir.listFiles()?.take(10000)?.forEach { file ->
                    val n = file.name
                    if (blacklist.any { n.contains(it) }) return@forEach
                    val isPack = file.isFile && (n.endsWith(".zip", true) || n.endsWith(".rar", true))
                    if (!isPack && !(folder == "saves" && file.isDirectory)) return@forEach
                    val escaped = n.replace(EXPORT_NAME_ESCAPE) { "[${it.value}]" }
                    val rule = "$folder/$escaped" + if (file.isDirectory) "/" else ""
                    out.add(ExportOption("$folder/$n", Lang.translate(label) + " · " + n, rule, null, true, false, false))
                }
            }
            out
        }
    }
    var checked by remember(instance.name) {
        mutableStateOf(
            visible.associate { it.key to it.defaultChecked } +
                subOptions.associate { it.key to it.defaultChecked }
        )
    }
    LaunchedEffect(visible, subOptions) {
        val missing = (visible + subOptions).filterNot { it.key in checked }
        if (missing.isNotEmpty()) {
            checked = LinkedHashMap(checked).apply { missing.forEach { put(it.key, it.defaultChecked) } }
        }
    }
    var name by remember(instance.name) { mutableStateOf("") }
    var version by remember(instance.name) { mutableStateOf("") }
    var modrinth by remember { mutableStateOf(false) }
    var includeLauncher by remember { mutableStateOf(false) }
    var includeCustom by remember { mutableStateOf(false) }
    var dontCheckHosted by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var pendingFile by remember { mutableStateOf<File?>(null) }
    var pendingExt by remember { mutableStateOf("zip") }
    var rulesOverride by remember { mutableStateOf<List<String>?>(null) }

    fun exportOptions() = ExportOptions(
        name = name.trim(),
        version = version.trim().ifBlank { "1.0.0" },
        modrinth = modrinth,
        includeLauncher = includeLauncher,
        includeLauncherCustom = includeCustom,
        dontCheckHosted = dontCheckHosted,
        checked = checked,
        subOptions = subOptions,
        rulesOverride = rulesOverride
    )
    fun targetName(ext: String): String =
        (name.trim().ifBlank { instance.name } + " " + version.trim().ifBlank { "1.0.0" } +
            "." + ext).replace(Regex("[\\/:*?\"<>|]"), "_")

    // Both export formats stage a temp file and write it through SAF; keep
    // one handler so copy / cleanup / toast cannot drift apart.
    fun handleExportResult(uri: android.net.Uri?, successSub: String) {
        val file = pendingFile
        pendingFile = null
        if (uri != null && file != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { output ->
                            file.inputStream().use { it.copyTo(output) }
                        } != null
                    }.getOrDefault(false)
                }
                withContext(Dispatchers.IO) { runCatching { file.delete() } }
                exporting = false
                onToast(if (ok) Lang.translate("导出完成") else Lang.translate("导出失败"),
                    if (ok) Lang.translate(successSub) else Lang.translate("无法写入所选位置"))
            }
        } else {
            if (file != null) scope.launch { withContext(Dispatchers.IO) { runCatching { file.delete() } } }
            exporting = false
        }
    }
    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        handleExportResult(uri, "压缩包已保存")
    }
    val mrpackLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        handleExportResult(uri, "整合包已保存")
    }
    val configExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            val text = InstanceTools.buildExportRules(exportOptions(), visible).joinToString("\n")
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
                    }.getOrDefault(false)
                }
                onToast(if (ok) Lang.translate("导出配置") else Lang.translate("导出失败"),
                    if (ok) Lang.translate("配置文件已保存") else Lang.translate("无法写入所选位置"))
            }
        }
    }
    val configImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val lines = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readLines() }
                    }.getOrNull()
                }
                if (lines.isNullOrEmpty()) onToast(Lang.translate("导入配置"), Lang.translate("配置文件为空"))
                else {
                    rulesOverride = lines
                    onToast(Lang.translate("导入配置"), Lang.translate("导出内容列表：从配置文件中读取"))
                }
            }
        }
    }
    fun startExport(format: String) {
        if (exporting) return
        exporting = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val opts = exportOptions()
                    when (format) {
                        "mcbbs" -> InstanceTools.exportMcbbs(context, instance, opts)
                        "curseforge" -> InstanceTools.exportCurseForge(context, instance, opts)
                        "server" -> InstanceTools.exportServer(context, instance, opts)
                        else -> InstanceTools.exportInstance(context, instance, opts)
                    }
                }
            }
            result.onSuccess { file ->
                pendingFile = file
                pendingExt = file.name.substringAfterLast('.', "zip").lowercase()
                if (pendingExt == "mrpack") mrpackLauncher.launch(targetName("mrpack"))
                else zipLauncher.launch(targetName("zip"))
            }.onFailure {
                exporting = false
                onToast(Lang.translate("导出失败"), it.message ?: Lang.translate("未知错误"))
            }
        }
    }

    SectionHeader(Lang.translate("导出"), Lang.translate("把当前实例打成整合包（Modrinth .mrpack 或普通 zip）。"))
    GlassCard(title = Lang.translate("整合包信息")) {
        SettingRow(Lang.translate("名称")) {
            TclInputField(name, instance.name, Modifier.fillMaxWidth()) { name = it }
        }
        Spacer(Modifier.height(6.dp))
        SettingRow(Lang.translate("版本号")) {
            TclInputField(version, "1.0.0", Modifier.fillMaxWidth()) { version = it }
        }
    }
    Spacer(Modifier.height(8.dp))
    GlassCard(title = Lang.translate("导出内容列表")) {
        val all = visible + subOptions
        all.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { opt ->
                    Box(Modifier.weight(1f).padding(vertical = 2.dp)) {
                        TclCheckbox(checked[opt.key] ?: opt.defaultChecked, Lang.translate(opt.title)) { value ->
                            checked = LinkedHashMap(checked).apply { put(opt.key, value) }
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(4.dp))
        TclCheckbox(modrinth, Lang.translate("导出为 Modrinth 格式（.mrpack，大文件联网引用）")) { modrinth = it }
        if (rulesOverride != null) {
            Spacer(Modifier.height(4.dp))
            TclText("导出内容列表：从配置文件中读取", 11f, TclColors.TextTertiary)
        }
    }
    Spacer(Modifier.height(8.dp))
    GlassCard(title = Lang.translate("高级选项")) {
        TclCheckbox(includeLauncher, Lang.translate("携带启动器（打包启动脚本与资源文件）")) { includeLauncher = it }
        TclText("安卓端会把当前启动器安装包 TCraftLauncher.apk 一起打包。",
            10.5f, TclColors.TextTertiary, lineHeight = 15f)
        TclCheckbox(includeCustom, Lang.translate("携带启动器个性化（背景图片/视频/音乐等）")) { includeCustom = it }
        TclCheckbox(dontCheckHosted, Lang.translate("直接打包资源文件（不联网查询托管；二次分发可能违反使用协议）")) { dontCheckHosted = it }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TclButton("导出配置", TclButtonType.Normal, Modifier.height(29.dp)) {
                configExportLauncher.launch("TCraft-Export-Config.txt")
            }
            TclButton("导入配置", TclButtonType.Normal, Modifier.height(29.dp)) {
                configImportLauncher.launch(arrayOf("text/plain"))
            }
            TclButton("取消配置覆盖", TclButtonType.Normal, Modifier.height(29.dp)) {
                rulesOverride = null
            }
        }
        Spacer(Modifier.height(6.dp))
        TclText("其他格式（移动端保留）", 11f, TclColors.TextSecondary)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TclButton("导出 MCBBS", TclButtonType.Normal, Modifier.height(29.dp)) { startExport("mcbbs") }
            TclButton("导出 CurseForge", TclButtonType.Normal, Modifier.height(29.dp)) { startExport("curseforge") }
            TclButton("导出服务端", TclButtonType.Normal, Modifier.height(29.dp)) { startExport("server") }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TclButton(if (exporting) Lang.translate("正在打包…") else Lang.translate("开始导出"),
            TclButtonType.Highlight, Modifier.height(31.dp)) { startExport("zip") }
        TclButton("打开实例目录", TclButtonType.Normal, Modifier.height(31.dp)) {
            showDialog(TclDialog.FileBrowser(Lang.translate("实例目录"), root.absolutePath))
        }
    }
}

@Composable
private fun OptionsSection(
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var options by remember(instance.name) { mutableStateOf<LinkedHashMap<String, String>>(linkedMapOf()) }
    LaunchedEffect(instance.name) {
        options = withContext(Dispatchers.IO) { LinkedHashMap(InstanceTools.readOptions(instance)) }
    }
    var presetRefresh by remember(instance.name) { mutableIntStateOf(0) }
    var presets by remember(instance.name, presetRefresh) { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(instance.name, presetRefresh) {
        presets = withContext(Dispatchers.IO) { InstanceTools.presets(context, instance) }
    }
    var rawQuery by remember(instance.name) { mutableStateOf("") }
    var pendingPersist by remember(instance.name) { mutableStateOf<Job?>(null) }
    fun value(key: String, fallback: String = "") = options[key] ?: fallback
    fun set(key: String, value: String) {
        options = LinkedHashMap(options).apply { put(key, value) }
        // Debounce slider writes; persist after a quiet window.
        pendingPersist?.cancel()
        pendingPersist = scope.launch {
            delay(400L)
            val ok = withContext(Dispatchers.IO) { InstanceTools.writeOptions(instance, options) }
            if (!ok) onToast("写入失败", "无法修改 options.txt")
        }
    }
    fun bool(key: String, fallback: Boolean) = InstanceTools.optionBool(options, key, fallback)
    fun int(key: String, fallback: Int) = InstanceTools.optionInt(options, key, fallback)

    SectionHeader("游戏选项", "直接读写实例目录下的 options.txt，下次进入游戏生效。")
    GlassCard(title = "画面") {
        SliderRow("视距", int("renderDistance", 12).toFloat(), 4f, 32f, " 区块") {
            set("renderDistance", it.toInt().toString())
        }
        SliderRow("模拟距离", int("simulationDistance", 12).toFloat(), 4f, 32f, " 区块") {
            set("simulationDistance", it.toInt().toString())
        }
        SliderRow("最大帧率", int("maxFps", 120).toFloat(), 30f, 260f, " FPS") {
            set("maxFps", it.toInt().toString())
        }
        SettingRow("图像品质") {
            val values = listOf("fancy", "fast")
            TclDropdown(listOf("高品质", "流畅"), values.indexOf(value("graphics", "fancy")).coerceAtLeast(0), Modifier.width(100.dp)) {
                set("graphics", values.getOrElse(it) { "fancy" })
            }
        }
        SettingRow("界面缩放") {
            val values = listOf("0", "1", "2", "3", "4")
            TclDropdown(
                values.map { if (it == "0") "自动" else it },
                values.indexOf(value("guiScale", "0")).coerceAtLeast(0),
                Modifier.width(80.dp)
            ) { set("guiScale", values.getOrElse(it) { "0" }) }
        }
        SettingRow("亮度") {
            SliderRow("", int("gamma", 0).toFloat(), 0f, 100f, "%") {
                set("gamma", it.toInt().toString())
            }
        }
        SettingRow("粒子效果") {
            val values = listOf("all", "decreased", "minimal")
            val labels = listOf("全部", "减少", "最少")
            TclDropdown(labels, values.indexOf(value("particles", "all")).coerceAtLeast(0), Modifier.width(100.dp)) {
                set("particles", values.getOrElse(it) { "all" })
            }
        }
        OptionSwitch("平滑光照", bool("smoothLighting", true)) { set("smoothLighting", it.toString()) }
        OptionSwitch("实体阴影", bool("entityShadows", true)) { set("entityShadows", it.toString()) }
        OptionSwitch("云层", bool("renderClouds", true)) { set("renderClouds", it.toString()) }
        OptionSwitch("视角摇晃", bool("bobView", true)) { set("bobView", it.toString()) }
    }
    Spacer(Modifier.height(8.dp))
    GlassCard(title = "声音") {
        SliderRow("主音量", int("soundCategory_master", 100).toFloat(), 0f, 100f, "%") {
            set("soundCategory_master", it.toInt().toString())
        }
        SliderRow("音乐", int("soundCategory_music", 100).toFloat(), 0f, 100f, "%") {
            set("soundCategory_music", it.toInt().toString())
        }
        SliderRow("方块", int("soundCategory_block", 100).toFloat(), 0f, 100f, "%") {
            set("soundCategory_block", it.toInt().toString())
        }
        SliderRow("生物", int("soundCategory_hostile", 100).toFloat(), 0f, 100f, "%") {
            set("soundCategory_hostile", it.toInt().toString())
        }
        SliderRow("玩家", int("soundCategory_player", 100).toFloat(), 0f, 100f, "%") {
            set("soundCategory_player", it.toInt().toString())
        }
        SliderRow("环境", int("soundCategory_ambient", 100).toFloat(), 0f, 100f, "%") {
            set("soundCategory_ambient", it.toInt().toString())
        }
        OptionSwitch("字幕", bool("showSubtitles", false)) { set("showSubtitles", it.toString()) }
    }
    Spacer(Modifier.height(8.dp))
    GlassCard(title = "操作") {
        SliderRow("鼠标灵敏度", int("mouseSensitivity", 50).toFloat(), 0f, 200f, "%") {
            set("mouseSensitivity", it.toInt().toString())
        }
        SliderRow("视野", int("fov", 70).toFloat(), 30f, 110f, "°") {
            set("fov", it.toInt().toString())
        }
        OptionSwitch("自动跳跃", bool("autoJump", true)) { set("autoJump", it.toString()) }
        OptionSwitch("切换潜行", bool("toggleCrouch", false)) { set("toggleCrouch", it.toString()) }
        OptionSwitch("切换疾跑", bool("toggleSprint", false)) { set("toggleSprint", it.toString()) }
        OptionSwitch("反转鼠标 Y 轴", bool("invertYMouse", false)) { set("invertYMouse", it.toString()) }
    }
    Spacer(Modifier.height(8.dp))
    GlassCard(title = "聊天与语言") {
        SettingRow("聊天显示") {
            val values = listOf("full", "system", "hidden")
            val labels = listOf("全部", "仅系统", "隐藏")
            TclDropdown(labels, values.indexOf(value("chatVisibility", "full")).coerceAtLeast(0), Modifier.width(100.dp)) {
                set("chatVisibility", values.getOrElse(it) { "full" })
            }
        }
        SliderRow("聊天不透明度", int("chatOpacity", 100).toFloat(), 10f, 100f, "%") {
            set("chatOpacity", it.toInt().toString())
        }
        SliderRow("聊天大小", int("chatScale", 100).toFloat(), 50f, 100f, "%") {
            set("chatScale", it.toInt().toString())
        }
        SettingRow("游戏语言") {
            val values = listOf("zh_cn", "zh_tw", "en_us", "ja_jp", "ko_kr", "fr_fr", "de_de", "ru_ru")
            val labels = listOf("简体中文", "繁體中文", "English", "日本語", "한국어", "Français", "Deutsch", "Русский")
            TclDropdown(labels, values.indexOf(value("lang", "zh_cn")).coerceAtLeast(0), Modifier.width(120.dp)) {
                set("lang", values.getOrElse(it) { "zh_cn" })
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    GlassCard(title = "预设") {
        if (presets.isEmpty()) {
            TclText("还没有保存的预设。保存后可在不同实例之间复用画面与操作设置。", 10.5f, TclColors.TextTertiary, lineHeight = 15f)
        } else {
            presets.forEachIndexed { index, preset ->
                Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
                    TclIcon(TclIcons.file_box, 14.dp, TclColors.Accent)
                    Spacer(Modifier.width(7.dp))
                    TclText(preset.nameWithoutExtension, 10.8f, TclColors.Text, modifier = Modifier.weight(1f), maxLines = 1)
                    TinyButton("应用", TclButtonType.Normal) {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { InstanceTools.applyPreset(instance, preset) }
                            if (ok) {
                                options = withContext(Dispatchers.IO) { LinkedHashMap(InstanceTools.readOptions(instance)) }
                                onToast("预设已应用", preset.nameWithoutExtension)
                            } else onToast("应用失败", "无法写入 options.txt")
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    TinyButton("删除", TclButtonType.Red) {
                        showDialog(
                            TclDialog.Confirm("删除预设", "确定删除「${preset.nameWithoutExtension}」吗？", confirmText = "删除", danger = true) {
                                InstanceTools.deletePreset(preset)
                                presetRefresh++
                            }
                        )
                    }
                }
                if (index != presets.lastIndex) DividerLine()
            }
        }
        Spacer(Modifier.height(6.dp))
        TclButton("保存当前为预设", TclButtonType.Theme, Modifier.height(30.dp)) {
            showDialog(
                TclDialog.Input("保存预设", "输入预设名称，例如 低配流畅", "") { name ->
                    InstanceTools.savePreset(context, instance, name)
                        .onSuccess { presetRefresh++; onToast("预设已保存", it.nameWithoutExtension) }
                        .onFailure { onToast("保存失败", it.message ?: "请重试") }
                }
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    GlassCard(title = "全部选项") {
        SearchField(rawQuery, "搜索原始键名或值", Modifier.fillMaxWidth(), height = 30.dp) { rawQuery = it }
        Spacer(Modifier.height(5.dp))
        val rawLines = options.entries
            .filter { rawQuery.isBlank() || it.key.contains(rawQuery, true) || it.value.contains(rawQuery, true) }
            .map { "${it.key}:${it.value}" }
        TclText(
            if (rawLines.isEmpty()) "没有匹配的选项" else rawLines.take(200).joinToString("\n"),
            9f,
            TclColors.TextSecondary,
            modifier = Modifier.fillMaxWidth(),
            lineHeight = 13f,
            maxLines = 200
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            TinyButton("复制全部") {
                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("options.txt", options.entries.joinToString("\n") { "${it.key}:${it.value}" }))
                onToast("已复制", "options.txt 内容")
            }
            TinyButton("新增或修改") {
                showDialog(
                    TclDialog.Input("修改选项", "格式：键=值，例如 fov=90", "") { raw ->
                        val index = raw.indexOf('=')
                        if (index <= 0) {
                            onToast("格式错误", "请使用 键=值")
                        } else {
                            set(raw.substring(0, index).trim(), raw.substring(index + 1).trim())
                            onToast("已写入", raw.substring(0, index).trim())
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun OptionSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(label) {
        TclSwitch(checked, onChange)
    }
}

@Composable
private fun DiagnosticsSection(
    instance: Instance,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember(instance.name) { mutableIntStateOf(0) }
    var uploading by remember(instance.name) { mutableStateOf(false) }
    var logs by remember(instance.name, refresh) { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(instance.name, refresh) {
        logs = withContext(Dispatchers.IO) { InstanceTools.logFiles(instance) }
    }
    var selectedPath by remember(instance.name, refresh) { mutableStateOf("") }
    var level by remember(instance.name) { mutableIntStateOf(0) }
    var query by remember(instance.name) { mutableStateOf("") }
    val selected = logs.firstOrNull { it.absolutePath == selectedPath } ?: logs.firstOrNull()
    val rawLines by produceState<List<String>>(emptyList(), selected?.absolutePath, refresh) {
        value = withContext(Dispatchers.IO) { selected?.let { InstanceTools.readLog(it) }.orEmpty() }
    }
    val filtered by produceState<List<String>>(emptyList(), rawLines, level, query) {
        value = withContext(Dispatchers.IO) {
            InstanceTools.filterLog(rawLines, InstanceTools.LOG_LEVELS[level], query)
        }
    }
    val crash by produceState<CrashResult>(CrashResult(emptyList(), emptyList()), instance.name, refresh) {
        value = withContext(Dispatchers.IO) { InstanceTools.analyzeCrash(instance) }
    }
    SectionHeader(
        "诊断",
        if (logs.isEmpty()) "还没有日志。启动一次游戏后这里会显示 latest.log 与崩溃报告。" else "读取日志最后 2 MB，共 ${rawLines.size} 行。"
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TinyButton("刷新") { refresh++ }
            TclIconButton(TclIcons.folder_open, 28.dp, 15.dp) {
                showDialog(TclDialog.FileBrowser("logs 目录", InstanceTools.dirOf(instance, "logs").absolutePath))
            }
        }
    }
    GlassCard(title = "日志文件") {
        if (logs.isEmpty()) {
            EmptyHint("没有日志文件")
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TclText("文件", 11.5f, TclColors.TextSecondary, modifier = Modifier.width(40.dp))
                val labels = logs.map { it.name }
                val currentIndex = logs.indexOfFirst { it.absolutePath == selected?.absolutePath }.coerceAtLeast(0)
                TclDropdown(labels, currentIndex, Modifier.weight(1f)) { index ->
                    selectedPath = logs.getOrNull(index)?.absolutePath.orEmpty()
                }
            }
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SearchField(query, "搜索日志", Modifier.weight(1f), height = 30.dp) { query = it }
                Spacer(Modifier.width(7.dp))
                TclDropdown(InstanceTools.LOG_LEVELS, level, Modifier.width(88.dp)) { level = it }
            }
            Spacer(Modifier.height(6.dp))
            TclText(
                "显示 ${minOf(filtered.size, 600)} / ${filtered.size} 行" +
                    if (selected != null) " · ${InstanceTools.humanSize(selected.length())}" else "",
                9.5f,
                TclColors.TextTertiary
            )
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier.fillMaxWidth().height(340.dp).clip(RoundedCornerShape(4.dp))
                    .background(TclColors.fieldBg).padding(7.dp)
            ) {
                val shown = if (filtered.size > 600) filtered.takeLast(600) else filtered
                val logStyle = remember(TclColors.TextSecondary) {
                    androidx.compose.ui.text.TextStyle(
                        fontSize = 8.5.sp,
                        color = TclColors.TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 12.sp
                    )
                }
                if (shown.isEmpty()) {
                    TclText("没有匹配的日志行", 10f, TclColors.TextTertiary)
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(shown) { line ->
                            Text(
                                text = Lang.translate(line),
                                style = logStyle,
                                modifier = Modifier.padding(vertical = 0.5.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                TinyButton("复制日志") {
                    if (selected != null) {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("latest.log", rawLines.joinToString("\n")))
                        onToast("已复制", "共 ${rawLines.size} 行")
                    } else onToast("没有日志", "请先启动一次游戏")
                }
                if (selected != null) {
                    TinyButton("分享原文件") {
                        if (!InstanceTools.shareFile(context, selected, "text/plain")) onToast("无法分享", selected.name)
                    }
                    TinyButton(if (uploading) "上传中…" else "上传日志") {
                        if (uploading) return@TinyButton
                        uploading = true
                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                runCatching { LogUploader.upload(selected) }
                            }
                            uploading = false
                            result.onSuccess { url ->
                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("日志地址", url))
                                onToast("日志已上传", "地址已复制：$url")
                            }.onFailure { onToast("上传失败", it.message ?: "请检查网络") }
                        }
                    }
                }
                TinyButton("清空日志") {
                    showDialog(
                        TclDialog.Confirm("清空日志", "会删除 logs 与 crash-reports 中的日志文件，不影响游戏存档。", "清空") {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    InstanceTools.dirOf(instance, "logs").listFiles()?.forEach {
                                        runCatching { it.deleteRecursively() }
                                    }
                                    InstanceTools.dirOf(instance, "crash-reports").listFiles()?.forEach {
                                        runCatching { it.deleteRecursively() }
                                    }
                                }
                                refresh++
                                onToast("日志已清空", "下次启动会重新生成")
                            }
                        }
                    )
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    GlassCard(title = "崩溃分析") {
        if (crash.found) {
            crash.hits.forEachIndexed { index, hit ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Tag(hit.cause, TclColors.RedDark)
                        Spacer(Modifier.width(6.dp))
                        TclText(hit.advice, 10.5f, TclColors.Text, modifier = Modifier.weight(1f), lineHeight = 15f)
                    }
                    TclText(hit.evidence, 8.5f, TclColors.TextTertiary, maxLines = 2)
                }
                if (index != crash.hits.lastIndex) DividerLine()
            }
        } else {
            TclText("没有匹配到已知的崩溃特征。", 11f, TclColors.TextSecondary)
            if (crash.fallback.isNotEmpty()) {
                Spacer(Modifier.height(5.dp))
                TclText("最近的错误行：", 10f, TclColors.TextTertiary)
                crash.fallback.forEach { line ->
                    TclText(line, 8.5f, TclColors.RedDark, maxLines = 2)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        TinyButton("重新分析") { refresh++ }
    }
}

@Composable
private fun HistorySection(
    instance: Instance,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    var refresh by remember(instance.name) { mutableIntStateOf(0) }
    var history by remember(instance.name, refresh) { mutableStateOf<List<HistoryItem>>(emptyList()) }
    LaunchedEffect(instance.name, refresh) {
        history = withContext(Dispatchers.IO) {
            val id = HistoryStore.stableId(instance)
            HistoryStore.read().filter {
                it.instanceId == id || it.detail.startsWith("${instance.name} ·")
            }
        }
    }
    SectionHeader(
        "历史",
        if (history.isEmpty()) "启动或退出游戏后会在这里留下记录。" else "最近 ${history.size} 条启动记录。"
    ) {
        if (history.isNotEmpty()) {
            TinyButton("清空记录", TclButtonType.Red) {
                HistoryStore.clearFor(instance)
                refresh++
                onToast("历史已清空", instance.name)
            }
        }
    }
    GlassCard {
        if (history.isEmpty()) {
            EmptyHint("还没有历史记录")
        } else {
            history.forEachIndexed { index, row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    TclText(row.time, 8.8f, TclColors.TextTertiary, modifier = Modifier.width(92.dp))
                    Tag(row.action, if (row.action.contains("退出") || row.action.contains("崩溃")) TclColors.Orange else TclColors.Green)
                    Spacer(Modifier.width(7.dp))
                    TclText(
                        row.detail.substringAfter("·").trim(),
                        9.2f,
                        TclColors.TextSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 2
                    )
                }
                if (index != history.lastIndex) DividerLine()
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                TinyButton("复制全部") {
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(
                        android.content.ClipData.newPlainText(
                            "启动历史",
                            history.joinToString("\n") { "${it.time} ${it.action} ${it.detail}" }
                        )
                    )
                    onToast("已复制", "共 ${history.size} 条历史")
                }
            }
        }
    }
}


private fun fillPercentTemplate(template: String, vararg args: String): String {
    var i = 0
    return Regex("%s").replace(template) { if (i < args.size) args[i++] else it.value }
}
