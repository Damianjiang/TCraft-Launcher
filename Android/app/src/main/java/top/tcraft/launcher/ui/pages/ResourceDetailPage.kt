package top.tcraft.launcher.ui.pages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.CurseForgeService
import top.tcraft.launcher.FavoriteStore
import top.tcraft.launcher.InstanceName
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.ResourceDetailService
import top.tcraft.launcher.ResourceFileSaver
import top.tcraft.launcher.ResourceInfo
import top.tcraft.launcher.ResourceVersion
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.ImportUI
import top.tcraft.launcher.ui.components.PcFlowRow
import top.tcraft.launcher.ui.components.PcRawText
import top.tcraft.launcher.ui.components.RemoteIcon
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclHint
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclListItem
import top.tcraft.launcher.ui.components.TclLoading
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.TclColors
import java.util.Locale

private enum class DepDialogMode { Deps, Unresolved, Failed }

@Composable
fun ResourceDetailPage(
    info: ResourceInfo,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit,
    onOpenDependency: (ResourceInfo) -> Unit,
    onOpenTasks: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var allVersions by remember { mutableStateOf<List<ResourceVersion>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf("") }
    var reloadNonce by remember { mutableIntStateOf(0) }

    var versionFilter by remember { mutableStateOf<String?>(null) }
    var groupedDrop by remember { mutableStateOf(false) }
    var groupedFold by remember { mutableStateOf(false) }
    var filterLabels by remember { mutableStateOf<List<String>>(emptyList()) }
    var depBundle by remember { mutableStateOf(ResourceDetailService.DepBundle()) }

    val collapsedMap = remember { mutableStateMapOf<String, Boolean>() }
    var pendingSave by remember { mutableStateOf<ResourceVersion?>(null) }
    var saveSeq by remember { mutableIntStateOf(0) }
    var resolvingKey by remember { mutableStateOf<String?>(null) }
    val savePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val version = pendingSave
        pendingSave = null
        if (uri == null || version == null) return@rememberLauncherForActivityResult
        if (ImportUI.busy) {
            onToast(Lang.translate("请稍候"), Lang.translate("导入任务进行中"))
            return@rememberLauncherForActivityResult
        }
        val name = ResourceFileSaver.safeFileName(version.fileName.ifBlank { version.display })
        ImportUI.begin(Lang.translate("正在保存资源"), name, 100)
        scope.launch {
            val cached = withContext(Dispatchers.IO) {
                runCatching {
                    val cacheFile = ResourceFileSaver.cacheFile(context, "save-${version.id}-$name")
                    if (version.downloadUrls.isNotEmpty()) {
                        if (info.isCurseForge()) {
                            CurseForgeService.downloadRaw(version.downloadUrl, cacheFile) { read, total ->
                                val pct = if (total > 0L) (read * 100 / total).toInt().coerceIn(0, 100) else 0
                                ImportUI.progress("$name · $pct%", pct, 100)
                            }
                        } else {
                            top.tcraft.launcher.ModrinthService.downloadRaw(version.downloadUrl, cacheFile) { read, total ->
                                val pct = if (total > 0L) (read * 100 / total).toInt().coerceIn(0, 100) else 0
                                ImportUI.progress("$name · $pct%", pct, 100)
                            }
                        }
                    } else {
                        throw IllegalStateException(Lang.translate("下载地址为空"))
                    }
                    cacheFile
                }
            }
            cached.fold(
                onSuccess = { file ->
                    val write = ResourceFileSaver.writeToUri(context, uri, file)
                    runCatching { file.delete() }
                    write.fold(
                        onSuccess = {
                            ImportUI.finish(Lang.translate("保存完成"), name)
                            onToast(Lang.translate("保存完成"), name)
                        },
                        onFailure = { e ->
                            if (e is kotlinx.coroutines.CancellationException) throw e
                            ImportUI.fail(e.message ?: Lang.translate("保存失败"))
                            onToast(Lang.translate("保存失败"), e.message.orEmpty())
                        }
                    )
                },
                onFailure = { e ->
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    ImportUI.fail(e.message ?: Lang.translate("保存失败"))
                    onToast(Lang.translate("保存失败"), e.message.orEmpty())
                }
            )
        }
    }

    LaunchedEffect(reloadNonce) {
        loading = true
        loadError = ""
        allVersions = null
        val loaded: List<ResourceVersion>? = withContext(Dispatchers.IO) {
            runCatching { ResourceDetailService.loadVersions(info) }
                .getOrElse {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    loadError = it.message ?: Lang.translate("网络错误")
                    null
                }
        }
        if (loaded == null) {
            loading = false
            return@LaunchedEffect
        }
        allVersions = loaded
        val bundle = ResourceDetailService.resolveDependencies(info, loaded)
        depBundle = bundle

        val results = ResourceDetailService.resultsForFilter(info, loaded)
        val dropFlags = listOf(false, false, true, true)
        val foldFlags = listOf(false, true, false, true)
        var chosen = dropFlags.size - 1
        for (i in dropFlags.indices) {
            if (buildFilters(results, dropFlags[i], foldFlags[i]).size < 9) {
                chosen = i
                break
            }
        }
        groupedDrop = dropFlags[chosen]
        groupedFold = foldFlags[chosen]
        val filters = buildFilters(results, groupedDrop, groupedFold)
        if (filters.size < 2) {
            filterLabels = emptyList()
            versionFilter = null
        } else {
            filterLabels = filters
            var autoGroup: String? = null
            if (info.targetVersion.isNotEmpty()) {
                val has = results.any { it.gameVersions.contains(info.targetVersion) }
                if (has) autoGroup = ResourceVersion.groupedName(info.targetVersion, groupedDrop, groupedFold)
            }
            val toCheck = autoGroup ?: "全部"
            versionFilter = if (toCheck == "全部") null else toCheck
        }
        loading = false
    }

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
            )
        }.onFailure { onToast(Lang.translate("无法打开网页"), url) }
    }

    fun depUrl(depId: String, slug: String, type: String): String =
        ResourceDetailService.depWebsite(info, depId, slug, type)

    fun openDependency(depId: String, slug: String, name: String, type: String) {
        if (info.isCurseForge()) {
            val numeric = runCatching { depId.trim().toLong() }.getOrNull()
            if (numeric == null) {
                openUrl(depUrl(depId, slug, type))
                return
            }
            onOpenDependency(ResourceDetailService.buildDepInfo(info, numeric.toString(), slug, name, type))
        } else {
            onOpenDependency(ResourceDetailService.buildDepInfo(info, depId, slug, name, type))
        }
    }

    fun startDirectDownload(
        file: ResourceVersion,
        plan: ResourceDetailService.SavePlan,
        deps: List<ResourceDetailService.DepDownload>
    ) {
        val depPairs = deps.map { d -> d.version.downloadUrl to d.version.fileName }
        val categoryLabel = ResourceInfo.typeLabel(file.resourceType)
        val ok = InstallManager.startResource(
            context = context,
            project = info.toProject(),
            version = file.toFileVersion(),
            category = categoryLabel,
            target = plan.folderLabel,
            resourceTargetDir = plan.folder.absolutePath,
            resourceDeps = depPairs
        )
        if (ok) {
            onToast(Lang.translate("开始下载"), file.fileName)
            onOpenTasks()
        } else {
            onToast(Lang.translate("已在任务队列"), Lang.translate("右下角任务球可查看进度"))
        }
    }

    fun showDepDialog(
        file: ResourceVersion,
        plan: ResourceDetailService.SavePlan,
        mode: DepDialogMode
    ) {
        showDialog(
            TclDialog.CustomCard(maxWidth = 460) { close ->
                DepPromptContent(
                    mode = mode,
                    info = info,
                    plan = plan,
                    depBundle = depBundle,
                    onOpenUnresolved = { u ->
                        close()
                        val name = ResourceDetailService.depDisplayName(u.id, depBundle)
                        val slug = ResourceDetailService.depSlug(u.id, depBundle)
                        openDependency(u.id, slug, name, info.projectType)
                    },
                    onOpenWeb = { u ->
                        val slug = ResourceDetailService.depSlug(u.id, depBundle)
                        openUrl(depUrl(u.id, slug, info.projectType))
                    },
                    onCancel = { close() },
                    onMainOnly = {
                        close()
                        startDirectDownload(file, plan, emptyList())
                    },
                    onWithDeps = {
                        close()
                        startDirectDownload(file, plan, plan.deps)
                    }
                )
            }
        )
    }

    fun startSaveFlow(file: ResourceVersion) {
        val task = InstallManager.resourceTask(info.projectId.ifBlank { info.slug }, file.fileName)
        if (task != null) {
            onToast(Lang.translate("已在任务队列"), Lang.translate("右下角任务球可查看进度"))
            return
        }
        if (resolvingKey == file.fileName) return
        val seq = saveSeq + 1
        saveSeq = seq
        resolvingKey = file.fileName
        scope.launch {
            try {
                onToast(Lang.translate("正在准备下载"), file.fileName)
                val plan = ResourceDetailService.resolveSavePlan(context, info, file, depBundle)
                if (seq != saveSeq) return@launch
                if (plan.mismatch) {
                    onToast(Lang.translate("当前实例不匹配"), Lang.translate("与实例版本或加载器不匹配。"))
                }
                if (plan.fallbackRoot) {
                    onToast(
                        Lang.translate("没有合适的版本"),
                        Lang.translate("当前 MC 文件夹中没有找到适配的游戏版本，已定位到根目录。")
                    )
                }
                when {
                    plan.resolveFailed -> showDepDialog(file, plan, DepDialogMode.Failed)
                    plan.deps.isNotEmpty() -> showDepDialog(file, plan, DepDialogMode.Deps)
                    plan.unresolved.isNotEmpty() -> showDepDialog(file, plan, DepDialogMode.Unresolved)
                    else -> startDirectDownload(file, plan, emptyList())
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (seq == saveSeq) {
                    onToast(Lang.translate("下载准备失败"), e.message ?: Lang.translate("网络错误"))
                }
            } finally {
                if (seq == saveSeq) resolvingKey = null
            }
        }
    }

    fun installModpack(file: ResourceVersion) {
        val packName = packNameOf(info.name)
        showDialog(
            TclDialog.Input(
                Lang.translate("输入版本名称"),
                "",
                packName
            ) { name ->
                val clean = name.trim()
                if (clean.isEmpty()) return@Input
                val err = InstanceName.error(clean, InstanceStore.instances.map { it.name })
                if (err.isNotEmpty()) {
                    onToast(Lang.translate("实例名称不可用"), err)
                    return@Input
                }
                val ok = InstallManager.startResource(
                    context = context,
                    project = info.toProject(),
                    version = file.toFileVersion(),
                    category = "整合包",
                    instanceName = clean
                )
                if (ok) {
                    onToast(Lang.translate("开始下载"), clean)
                    onOpenTasks()
                } else {
                    onToast(Lang.translate("已在任务队列"), Lang.translate("右下角任务球可查看进度"))
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 25.dp, end = 25.dp, top = 22.dp, bottom = 30.dp)
    ) {
        GlassCard(
            title = null,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 14.dp),
            spacing = 0.dp,
            modifier = Modifier.padding(bottom = 15.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DetailIcon(url = info.icon, size = 42.dp, corner = 8.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        PcRawText(
                            text = info.name.ifEmpty { Lang.translate("未命名资源") },
                            size = 16f,
                            color = TclColors.Text,
                            weight = FontWeight.Bold,
                            maxLines = 1
                        )
                        if (info.slug.isNotEmpty() && info.slug != info.name) {
                            PcRawText(info.slug, 11.5f, TclColors.Gray2, maxLines = 1)
                        }
                    }
                    if (info.desc.isNotEmpty()) {
                        PcRawText(
                            text = info.desc,
                            size = 11.5f,
                            color = TclColors.Gray2,
                            maxLines = 1,
                            modifier = Modifier.widthIn(max = 420.dp)
                        )
                    }
                    PcRawText(metaLineText(info), 11.5f, TclColors.Gray2, maxLines = 1)
                }
                PcRawText(
                    text = if (info.isCurseForge()) "CurseForge" else "Modrinth",
                    size = 11.5f,
                    color = TclColors.Gray2,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.Top)
                        .padding(start = 10.dp, top = 2.dp)
                )
            }
            PcFlowRow(horizontalGap = 12.dp, verticalGap = 8.dp, endAligned = false) {
                TclButton(
                    text = Lang.translate("转到") + " " + (if (info.isCurseForge()) "CurseForge" else "Modrinth"),
                    type = TclButtonType.Theme
                ) { openUrl(info.websiteOf()) }
                TclButton(text = "复制名称", type = TclButtonType.Normal) {
                    val text = info.name + (if (info.slug.isEmpty() || info.slug == info.name) "" else " " + info.slug)
                    clipboard.setText(AnnotatedString(text))
                    onToast(Lang.translate("已复制名称"), text)
                }
                val fav = FavoriteStore.isFavorite(info.projectId.ifBlank { info.slug })
                TclButton(text = if (fav) "取消收藏" else "收藏", type = TclButtonType.Normal) {
                    val added = FavoriteStore.toggle(info.toProject(), ResourceInfo.typeLabel(info.projectType))
                    onToast(Lang.translate(if (added) "已加入收藏夹" else "已取消收藏"), info.name)
                }
            }
        }

        if (allVersions != null && ResourceDetailService.hasAlternativeType(info, allVersions)) {
            TclHint(
                text = if (ResourceDetailService.expectedType(info) == "mod") {
                    "这是 Mod 版本 / 点这里看数据包版～"
                } else {
                    "这是数据包版本 / 点这里看 Mod 版～"
                },
                type = 0,
                icon = TclIcons.info,
                fgOverride = if (TclColors.dark) TclColors.AccentLight else Color(0xFF1C5AA8),
                onClick = {
                    val next = if (ResourceDetailService.expectedType(info) == "mod") "datapack" else "mod"
                    onOpenDependency(info.copy(resourceType = next))
                },
                modifier = Modifier.padding(bottom = 15.dp)
            )
        }

        if (filterLabels.isNotEmpty()) {
            GlassCard(
                title = null,
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                spacing = 0.dp,
                modifier = Modifier.padding(bottom = 15.dp)
            ) {
                PcFlowRow(horizontalGap = 4.dp, verticalGap = 4.dp, endAligned = false) {
                    val allItems = listOf("全部") + filterLabels
                    val currentLabel = versionFilter ?: "全部"
                    allItems.forEach { f ->
                        val checked = f == currentLabel
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (checked) TclColors.Accent else TclColors.cardBg)
                                .clickNoRipple {
                                    versionFilter = if (f == "全部") null else f
                                }
                                .padding(start = 12.dp, end = 12.dp, top = 5.dp, bottom = 5.dp)
                        ) {
                            PcRawText(
                                text = Lang.translate(f),
                                size = 12f,
                                color = if (checked) Color.White else TclColors.Text,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        val buckets = if (allVersions != null) {
            computeBuckets(info, allVersions.orEmpty(), versionFilter, groupedDrop, groupedFold)
        } else emptyList()

        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(15.dp)
        ) {
            buckets.forEachIndexed { index, bucket ->
                val isTarget = bucket.key == targetCardNameOf(info)
                val defaultOpen = isTarget || buckets.size == 1
                val isOpen = collapsedMap[bucket.key] ?: defaultOpen
                GlassCard(
                    title = bucketDisplayTitle(bucket.key),
                    onHeaderClick = { collapsedMap[bucket.key] = !isOpen },
                    collapsed = !isOpen,
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 10.dp),
                    spacing = 2.dp
                ) {
                    BucketContent(
                        bucketKey = bucket.key,
                        versions = bucket.versions,
                        info = info,
                        depBundle = depBundle,
                        onOpenDep = { depId, slug, name, type -> openDependency(depId, slug, name, type) },
                        onOpenDepWeb = { depId, slug, type -> openUrl(depUrl(depId, slug, type)) },
                        onSaveToUri = { v ->
                            pendingSave = v
                            savePicker.launch(
                                ResourceFileSaver.safeFileName(v.fileName.ifBlank { v.display })
                            )
                        },
                        onInstallModpack = { v -> installModpack(v) },
                        onSaveFile = { v -> startSaveFlow(v) }
                    )
                }
            }
            if (allVersions != null && buckets.isEmpty()) {
                TclHint(text = "没有适用于当前筛选的版本。", type = 0)
            }
        }

        if (loading) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(TclColors.cardBrush, RoundedCornerShape(14.dp))
                        .border(1.dp, TclColors.CardBorder, RoundedCornerShape(14.dp))
                        .padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 16.dp)
                ) {
                    TclLoading(width = 220.dp, height = 90.dp, text = "正在获取版本列表")
                }
            }
        } else if (loadError.isNotEmpty() && allVersions == null) {
            if (buckets.isNotEmpty()) Spacer(Modifier.height(15.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 470.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(TclColors.cardBg)
                        .padding(start = 20.dp, end = 20.dp, top = 30.dp, bottom = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TclIcon(
                        TclIcons.triangle_alert,
                        34.dp,
                        if (TclColors.dark) Color(0xFFE8871E) else Color(0xFF9A6512)
                    )
                    PcRawText(
                        text = Lang.translate("获取版本列表失败：") + loadError,
                        size = 13f,
                        color = TclColors.Text,
                        textAlign = TextAlign.Center
                    )
                    PcRawText(
                        text = Lang.translate(
                            if (info.isCurseForge()) {
                                "CurseForge 资源：检查网络后重试或用镜像。"
                            } else {
                                "检查网络再试 / 或点上方「转到 Modrinth」自己看"
                            }
                        ),
                        size = 12f,
                        color = TclColors.Gray2,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TclButton(text = "重试", type = TclButtonType.Theme) { reloadNonce++ }
                        TclButton(text = "重置", type = TclButtonType.Normal) {
                            ResourceDetailService.clearVersionCache(info)
                            reloadNonce++
                        }
                    }
                }
            }
        }
    }
}

private class BucketItem(val key: String, val versions: List<ResourceVersion>)

private fun targetCardNameOf(info: ResourceInfo): String {
    if (info.targetVersion.isEmpty() && info.targetLoader.isEmpty()) return ""
    val prefix = if (info.targetLoader.isEmpty()) "" else capFirst(info.targetLoader) + " "
    return prefix + info.targetVersion + "（所选版本）"
}

private fun bucketDisplayTitle(key: String): String {
    if (key.endsWith("（所选版本）")) {
        val stem = key.removeSuffix("（所选版本）")
        val suffix = Lang.translate("（所选版本）")
        val sep = if (Lang.activeMode() == 1) " " else ""
        return stem + sep + suffix
    }
    return Lang.translate(key)
}

private fun computeBuckets(
    info: ResourceInfo,
    all: List<ResourceVersion>,
    versionFilter: String?,
    groupedDrop: Boolean,
    groupedFold: Boolean
): List<BucketItem> {
    val results = ResourceDetailService.resultsForFilter(info, all)
    val targetCardName = targetCardNameOf(info)
    val dict = LinkedHashMap<String, MutableList<ResourceVersion>>()
    dict["其他"] = ArrayList()
    for (v in results) {
        for (gv in v.gameVersions) {
            if (versionFilter != null &&
                ResourceVersion.groupedName(gv, groupedDrop, groupedFold) != versionFilter
            ) {
                continue
            }
            val verName = ResourceVersion.groupedName(gv, false, false)
            val loaders = ArrayList<String>()
            if (info.loaders.size > 1 && v.resourceType == "mod" && ResourceVersion.isStandard(verName)) {
                for (l in v.loaders) {
                    if (info.loaders.contains(l.lowercase(Locale.ROOT))) loaders.add(capFirst(l) + " ")
                }
            }
            if (loaders.isEmpty()) loaders.add("")
            for (loader in loaders) {
                val key = loader + verName
                val bucket = dict.getOrPut(key) { ArrayList() }
                if (!bucket.contains(v)) bucket.add(v)
            }
        }
    }
    if (targetCardName.isNotEmpty() &&
        (versionFilter == null ||
            ResourceVersion.groupedName(info.targetVersion, groupedDrop, groupedFold).startsWith(versionFilter))
    ) {
        val targetList = dict.getOrPut(targetCardName) { ArrayList() }
        for (v in results) {
            if (!v.gameVersions.contains(info.targetVersion)) continue
            if (info.targetLoader.isNotEmpty() &&
                !v.loaders.contains(info.targetLoader) &&
                v.loaders.isNotEmpty()
            ) continue
            if (!targetList.contains(v)) targetList.add(v)
        }
    }
    val strippedTarget = targetCardName.replace("（所选版本）", "")
    return dict.entries
        .filter { it.value.isNotEmpty() }
        .filter { it.key != strippedTarget }
        .map { BucketItem(it.key, it.value) }
        .sortedWith { a, b -> cardSortCompare(a.key, b.key, targetCardName) }
}

private fun cardSortCompare(x: String, y: String, topmost: String): Int {
    if (x == y) return 0
    if (x == topmost) return -1
    if (y == topmost) return 1
    val sx = !x.contains(".")
    val sy = !y.contains(".")
    if (sx && sy) return x.compareTo(y)
    if (sx) return 1
    if (sy) return -1
    val c = ResourceVersion.compareVersion(stripFirstWord(y), stripFirstWord(x))
    if (c != 0) return c
    return y.compareTo(x)
}

private fun stripFirstWord(s: String): String {
    val i = s.indexOf(' ')
    return if (i >= 0) s.substring(i + 1) else s
}

private fun capFirst(s: String?): String {
    if (s.isNullOrEmpty()) return s.orEmpty()
    return s[0].uppercaseChar() + s.substring(1)
}

private fun buildFilters(results: List<ResourceVersion>, byDrop: Boolean, foldOld: Boolean): List<String> {
    val out = ArrayList<String>()
    for (v in results) {
        for (gv in v.gameVersions) {
            val g = ResourceVersion.groupedName(gv, byDrop, foldOld)
            if (!out.contains(g)) out.add(g)
        }
    }
    out.sortWith { a, b -> ResourceVersion.compareVersion(b, a) }
    return out
}

@Composable
private fun BucketContent(
    bucketKey: String,
    versions: List<ResourceVersion>,
    info: ResourceInfo,
    depBundle: ResourceDetailService.DepBundle,
    onOpenDep: (String, String, String, String) -> Unit,
    onOpenDepWeb: (String, String, String) -> Unit,
    onSaveToUri: (ResourceVersion) -> Unit,
    onInstallModpack: (ResourceVersion) -> Unit,
    onSaveFile: (ResourceVersion) -> Unit
) {
    val sorted = remember(versions) {
        versions.sortedWith { a, b -> b.releaseDate.compareTo(a.releaseDate, ignoreCase = true) }
    }
    val hasDuplicates = remember(sorted) {
        sorted.map { it.display }.distinct().size != sorted.size
    }
    val deps = ArrayList<String>()
    val optional = ArrayList<String>()
    if (ResourceDetailService.expectedType(info) != "modpack") {
        for (v in sorted) {
            for (d in v.rawDependencies) if (!deps.contains(d)) deps.add(d)
            for (d in v.optionalDependencies) {
                if (!deps.contains(d) && !optional.contains(d)) optional.add(d)
            }
        }
    }
    val autoResolve = LauncherPrefs.settingBool("AutoResolveModDependencies", true)

    if (bucketKey == "其他") {
        TclHint(text = "新 MC 版本可能暂无法识别。", type = 1)
    }
    if (deps.isNotEmpty()) {
        SectionLabel("前置资源", PaddingValues(start = 6.dp, end = 2.dp, top = 6.dp, bottom = 5.dp))
        val total = deps.size
        val installedCount = deps.count { ResourceDetailService.isDepInstalled(it, depBundle) }
        val en = Lang.activeMode() == 1
        val overviewText = if (!autoResolve) {
            Lang.translate("前置检测已关 · 点条目可自己去看")
        } else {
            val instPart = if (depBundle.instanceSummary.isEmpty()) {
                Lang.translate("未选择实例")
            } else {
                Lang.translate("目标实例：") + (if (en) " " else "") + depBundle.instanceSummary
            }
            instPart + " " + Lang.translate("· 依赖检测：") + (if (en) " " else "") +
                "$installedCount / $total " + Lang.translate("项前置已安装")
        }
        val hintType = if (!autoResolve) 0 else if (total > 0 && installedCount == total) 0 else 1
        TclHint(
            text = overviewText,
            type = hintType,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 8.dp),
            translate = false
        )
        deps.forEach { d ->
            DepRowItem(
                depId = d,
                optional = false,
                info = info,
                depBundle = depBundle,
                onOpen = onOpenDep,
                onOpenWeb = onOpenDepWeb
            )
        }
    }
    if (optional.isNotEmpty()) {
        SectionLabel("可选前置 · 不会自动下载", PaddingValues(start = 6.dp, end = 2.dp, top = 12.dp, bottom = 5.dp))
        optional.forEach { d ->
            DepRowItem(
                depId = d,
                optional = true,
                info = info,
                depBundle = depBundle,
                onOpen = onOpenDep,
                onOpenWeb = onOpenDepWeb
            )
        }
    }
    if (deps.isNotEmpty() || optional.isNotEmpty()) {
        SectionLabel("版本列表", PaddingValues(start = 6.dp, end = 2.dp, top = 12.dp, bottom = 5.dp))
    }

    val isModpack = ResourceDetailService.expectedType(info) == "modpack"
    for (v in sorted) {
        val releaseIcon: @Composable () -> Unit = {
            when (v.releaseType) {
                0 -> TclIcon(TclIcons.circle_check, 17.dp, Color(0xFF1F7A45))
                1 -> TclIcon(
                    TclIcons.flask_conical,
                    17.dp,
                    if (TclColors.dark) Color(0xFFE8871E) else Color(0xFF9A6512)
                )
                else -> TclIcon(TclIcons.flask_conical, 17.dp, Color(0xFFA52A2A))
            }
        }
        val infoText = v.infoLine() + ResourceDetailService.dependencySummary(v, depBundle)
        if (isModpack) {
            TclListItem(
                icon = releaseIcon,
                title = v.title(hasDuplicates),
                info = infoText,
                height = 42.dp,
                onClick = { onInstallModpack(v) },
                actions = {
                    TclIconButton(TclIcons.save, 28.dp, 15.dp) { onSaveToUri(v) }
                }
            )
        } else {
            TclListItem(
                icon = releaseIcon,
                title = v.title(hasDuplicates),
                info = infoText,
                height = 42.dp,
                onClick = { onSaveFile(v) }
            )
        }
    }
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun SectionLabel(text: String, padding: PaddingValues) {
    PcRawText(
        text = Lang.translate(text),
        size = 14f,
        color = TclColors.Text,
        modifier = Modifier.padding(padding),
        maxLines = 1
    )
}

@Composable
private fun DepRowItem(
    depId: String,
    optional: Boolean,
    info: ResourceInfo,
    depBundle: ResourceDetailService.DepBundle,
    onOpen: (String, String, String, String) -> Unit,
    onOpenWeb: (String, String, String) -> Unit
) {
    val p = depBundle.projects[depId]
    if (p != null) {
        val type = p.projectType.ifEmpty { info.projectType }
        val installed = ResourceDetailService.isDepInstalled(depId, depBundle)
        val stateText = if (optional) {
            if (installed) Lang.translate("已安装") else Lang.translate("可选 · 不自动下载")
        } else {
            if (installed) Lang.translate("已安装") else Lang.translate("缺失 · 可自动下载")
        }
        val stateColor = when {
            installed -> Color(0xFF1F7A45)
            optional -> TclColors.Gray2
            else -> Color(0xFFFF4C4C)
        }
        val iconUrl = depIconUrl(info, p.iconUrl, depId)
        val infoText = stateText + (if (p.description.isEmpty()) "" else " · " + p.description)
        TclListItem(
            icon = { DetailIcon(url = iconUrl, size = 30.dp, corner = 8.dp) },
            title = p.title,
            info = infoText,
            height = 44.dp,
            infoColor = stateColor,
            onClick = { onOpen(depId, p.slug, p.title, type) },
            actions = {
                TclIconButton(TclIcons.external_link, 28.dp, 15.dp) {
                    onOpenWeb(depId, p.slug, type)
                }
            }
        )
    } else {
        TclListItem(
            icon = { TclIcon(TclIcons.packageIcon, 30.dp, TclColors.Text) },
            title = depId,
            info = Lang.translate("需手动下载 · 点此打开"),
            height = 44.dp,
            infoColor = Color(0xFFE8871E),
            onClick = { onOpen(depId, "", depId, info.projectType) },
            actions = {
                TclIconButton(TclIcons.external_link, 28.dp, 15.dp) {
                    onOpenWeb(depId, "", info.projectType)
                }
            }
        )
    }
}

@Composable
private fun DepPromptContent(
    mode: DepDialogMode,
    info: ResourceInfo,
    plan: ResourceDetailService.SavePlan,
    depBundle: ResourceDetailService.DepBundle,
    onOpenUnresolved: (ResourceDetailService.UnresolvedDep) -> Unit,
    onOpenWeb: (ResourceDetailService.UnresolvedDep) -> Unit,
    onCancel: () -> Unit,
    onMainOnly: () -> Unit,
    onWithDeps: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val title = when (mode) {
            DepDialogMode.Deps -> "发现缺失的前置"
            DepDialogMode.Unresolved -> "前置无法自动解析"
            DepDialogMode.Failed -> "前置解析失败"
        }
        PcRawText(Lang.translate(title), 17f, TclColors.Text, FontWeight.Bold)

        val body = when (mode) {
            DepDialogMode.Deps -> {
                val inst = depBundle.instanceSummary.ifEmpty { plan.folderLabel.ifEmpty { Lang.translate("未选择实例") } }
                Lang.translate("目标实例：") + (if (Lang.activeMode() == 1) " " else "") + inst + "\n" +
                    Lang.translate("缺少以下前置：")
            }
            DepDialogMode.Unresolved -> Lang.translate("下面这些前置没能自动下载，点开就能看它的版本列表或项目页。")
            DepDialogMode.Failed -> Lang.translate("读不到前置信息，继续就只装本体")
        }
        PcRawText(body, 12.5f, TclColors.Gray1, maxLines = Int.MAX_VALUE)

        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (mode == DepDialogMode.Deps) {
                val platformLabel = if (info.isCurseForge()) "CurseForge" else "Modrinth"
                plan.deps.forEach { d ->
                    val label = "· ${d.name} · $platformLabel · ${d.version.display.ifEmpty { d.version.fileName }}"
                    PcRawText(label, 12.5f, Color(0xFFFF4C4C), maxLines = Int.MAX_VALUE)
                }
            }
            plan.unresolved.forEach { u ->
                val name = ResourceDetailService.depDisplayName(u.id, depBundle)
                TclListItem(
                    icon = { TclIcon(TclIcons.packageIcon, 26.dp, TclColors.Text) },
                    title = name,
                    info = Lang.translate(u.reason) + " · " + Lang.translate("需手动下载 · 点此打开"),
                    height = 36.dp,
                    infoColor = Color(0xFFE8871E),
                    onClick = { onOpenUnresolved(u) },
                    actions = {
                        TclIconButton(TclIcons.external_link, 26.dp, 14.dp) { onOpenWeb(u) }
                    }
                )
            }
        }

        if (mode == DepDialogMode.Deps) {
            PcRawText(Lang.translate("是否一并下载这些前置？"), 12.5f, TclColors.Gray1)
        }

        PcFlowRow(horizontalGap = 10.dp, verticalGap = 8.dp, endAligned = true) {
            TclButton("取消安装", TclButtonType.Normal) { onCancel() }
            when (mode) {
                DepDialogMode.Deps -> {
                    TclButton("仅下载原资源", TclButtonType.Normal) { onMainOnly() }
                    TclButton("一并下载", TclButtonType.Theme) { onWithDeps() }
                }
                DepDialogMode.Unresolved -> {
                    TclButton("仅下载原资源", TclButtonType.Normal) { onMainOnly() }
                }
                DepDialogMode.Failed -> {
                    TclButton("继续下载", TclButtonType.Theme) { onMainOnly() }
                }
            }
        }
    }
}

@Composable
private fun DetailIcon(url: String, size: androidx.compose.ui.unit.Dp, corner: androidx.compose.ui.unit.Dp) {
    if (url.startsWith("http")) {
        RemoteIcon(url, size, top.tcraft.launcher.R.drawable.no_icon, corner)
    } else {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(
                if (url.isBlank()) top.tcraft.launcher.R.drawable.no_icon else top.tcraft.launcher.R.drawable.no_icon
            ),
            contentDescription = null,
            modifier = Modifier.size(size).clip(RoundedCornerShape(corner)),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit
        )
    }
}

private fun depIconUrl(info: ResourceInfo, icon: String, depId: String): String {
    var u = icon.trim()
    if (u.isEmpty() || u == "null") {
        u = ""
        if (!info.isCurseForge() && depId.isNotEmpty()) {
            u = "https://cdn.modrinth.com/data/$depId/icon.png"
        }
    }
    return u
}

private fun metaLineText(info: ResourceInfo): String {
    val names = ArrayList<String>()
    for (l in info.loaders) {
        val c = capFirst(l)
        if (c.isNotEmpty()) names.add(c)
    }
    val sb = StringBuilder()
    if (names.isNotEmpty()) sb.append(names.joinToString(" / ")).append("  ·  ")
    sb.append(String.format(Locale.ROOT, Lang.translate("%s 次下载"), downloadTextOf(info.downloads)))
    return sb.toString()
}

private fun downloadTextOf(n: Long): String {
    val mode = Lang.activeMode()
    if (mode == 1) {
        return when {
            n >= 1_000_000_000L -> String.format(Locale.ROOT, "%.2fB", n / 1_000_000_000.0)
            n >= 1_000_000L -> String.format(Locale.ROOT, "%.2fM", n / 1_000_000.0)
            n >= 1_000L -> String.format(Locale.ROOT, "%.1fK", n / 1_000.0)
            else -> n.toString()
        }
    }
    val tw = mode == 2
    return when {
        n >= 100_000_000L -> String.format(Locale.ROOT, "%.2f %s", n / 100_000_000.0, if (tw) "億" else "亿")
        n >= 10_000L -> Math.round(n / 10_000.0).toString() + (if (tw) " 萬" else " 万")
        else -> n.toString()
    }
}

private fun packNameOf(title: String): String = title
    .replace(Regex("\\.(zip|rar|mrpack)$", RegexOption.IGNORE_CASE), "")
    .replace("\\", "＼").replace("/", "／").replace("|", "｜")
    .replace(":", "：").replace("<", "＜").replace(">", "＞")
    .replace("*", "＊").replace("?", "？").replace("\"", "")
    .replace("： ", "：")
