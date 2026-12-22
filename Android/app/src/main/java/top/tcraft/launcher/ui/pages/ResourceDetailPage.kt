package top.tcraft.launcher.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.CurseForgeService
import top.tcraft.launcher.FavoriteStore
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.ModrinthProject
import top.tcraft.launcher.ModrinthService
import top.tcraft.launcher.R
import top.tcraft.launcher.ResourceFileVersion
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.PageHeader
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.RemoteIcon
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.formatDownloads
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.TclColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ResourceDetailPage(
    project: ModrinthProject,
    category: String,
    onBack: () -> Unit,
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    var versions by remember(project.id) { mutableStateOf<List<ResourceFileVersion>>(emptyList()) }
    var versionPage by remember(project.id) { mutableIntStateOf(0) }
    var loading by remember(project.id) { mutableStateOf(true) }
    var error by remember(project.id) { mutableStateOf<String?>(null) }
    var reload by remember(project.id) { mutableStateOf(0) }
    var detailText by remember(project.id) { mutableStateOf("") }
    var descExpanded by remember(project.id) { mutableStateOf(false) }
    val favorite = FavoriteStore.isFavorite(project.id)
    val pendingByProject = remember(InstallManager.tasks) {
        InstallManager.tasks.filter { !it.finished }.associateBy { it.resourceProject?.id }
    }
    val doneByKey = remember(InstallManager.tasks) {
        InstallManager.tasks.filter { it.state == InstallManager.STATE_DONE }
            .associateBy { "${it.resourceProject?.id}|${it.resourceVersion?.fileName}" }
    }

    LaunchedEffect(project.id) {
        detailText = withContext(Dispatchers.IO) {
            runCatching {
                if (project.source == "curseforge") CurseForgeService.detail(project)
                else ModrinthService.detail(project)
            }.getOrDefault("").let(::plainDescription).take(12000)
        }
    }

    LaunchedEffect(project.id, reload) {
        loading = true
        error = null
        val result = withContext(Dispatchers.IO) {
            runCatching {
                if (project.source == "curseforge") CurseForgeService.versions(project)
                else ModrinthService.versions(project)
            }
        }
        result.onSuccess { versions = it; versionPage = 0 }
            .onFailure {
                if (it !is kotlinx.coroutines.CancellationException) error = it.message ?: "无法读取文件列表"
            }
        loading = false
    }

    fun installVersion(version: ResourceFileVersion) {
        val queued = InstallManager.resourceTask(project.id, version.fileName)
        if (queued != null) {
            onToast("已在任务队列", "右下角任务球可查看进度")
            return
        }
        if (category == "整合包") {
            val lang = top.tcraft.launcher.Lang
            val summary = buildString {
                append(lang.translate("类型："))
                    .append(if (project.source == "curseforge") "CurseForge" else "Modrinth").append('\n')
                append(lang.translate("名称：")).append(project.title).append('\n')
                append(lang.translate("游戏版本："))
                    .append(version.gameVersions.joinToString("、").ifBlank { "—" }).append('\n')
                append(lang.translate("加载器："))
                    .append(version.loaders.joinToString("、").ifBlank { lang.translate("无") })
            }
            showDialog(
                TclDialog.Confirm(
                    lang.translate("安装整合包"),
                    summary + "\n\n" + lang.translate("是否开始安装？"),
                    lang.translate("确定"),
                    false
                ) {
                    showDialog(
                        TclDialog.Confirm(
                            lang.translate("注意"),
                            lang.translate(MODPACK_PC_WARNING),
                            lang.translate("确定"),
                            false
                        ) {
                            InstallManager.startResource(context, project, version, category)
                            onToast(lang.translate("已加入任务队列"), project.title)
                        }
                    )
                }
            )
            return
        }
        val targets = InstanceStore.instances.filter { it.gameDir.isNotBlank() }
        if (targets.isEmpty()) {
            onToast("请先安装游戏", "下载页安装一个版本后再安装资源")
            return
        }
        val selectedIndex = targets.indexOfFirst { it.name == InstanceStore.selected?.name }.coerceAtLeast(0)
        showDialog(
            TclDialog.Choice("安装到实例", targets.map { "${it.name} · ${it.version}" }, selectedIndex) { index ->
                val target = targets.getOrNull(index) ?: return@Choice
                if (InstallManager.startResource(context, project, version, category, target.name)) {
                    onToast("已加入任务队列", "${project.title} → ${target.name}")
                } else {
                    onToast("已在任务队列", "右下角任务球可查看进度")
                }
            }
        )
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 18.dp)
    ) {
        PageHeader(project.title, "文件与版本")
        Spacer(Modifier.height(10.dp))
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RemoteIcon(project.iconUrl, 42.dp, resourceIcon(category))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    TclText(project.title, 16f, TclColors.Text, FontWeight.Bold, maxLines = 1)
                    TclText(
                        "${if (project.source == "curseforge") "CurseForge" else "Modrinth"} · ${project.author.ifBlank { "社区作者" }} · ${formatDownloads(project.downloads)} 次下载",
                        11.5f,
                        TclColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }
            if (project.description.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                TclText(project.description, 11.5f, TclColors.TextSecondary, lineHeight = 16f, maxLines = 3)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TclButton(
                    if (favorite) "取消收藏" else "收藏",
                    TclButtonType.Normal,
                    Modifier.height(28.dp)
                ) {
                    val added = FavoriteStore.toggle(project, category)
                    onToast(if (added) "已收藏" else "已取消收藏", project.title)
                }
                if (project.url.isNotBlank()) {
                    TclButton("打开网页", TclButtonType.Normal, Modifier.height(28.dp)) {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(project.url)
                                )
                            )
                        }.onFailure { onToast("无法打开网页", project.url) }
                    }
                }
                val headTask = pendingByProject[project.id]
                if (headTask != null) {
                    TclText(
                        headTask.status.ifBlank { "正在安装" },
                        11f,
                        TclColors.TextSecondary,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }
        }
        if (detailText.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            GlassCard(title = "简介") {
                TclText(
                    detailText,
                    11.5f,
                    TclColors.TextSecondary,
                    lineHeight = 17f,
                    maxLines = if (descExpanded) Int.MAX_VALUE else 9
                )
                if (detailText.length > 260) {
                    Spacer(Modifier.height(6.dp))
                    TclButton(
                        if (descExpanded) "收起" else "展开全部",
                        TclButtonType.Normal,
                        Modifier.height(26.dp)
                    ) { descExpanded = !descExpanded }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        GlassCard(title = "文件列表") {
            when {
                loading -> {
                    TclProgress(0.4f, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    TclText("正在读取版本文件…", 11.5f, TclColors.TextSecondary)
                }
                error != null -> {
                    TclText("加载失败：$error", 11.5f, TclColors.RedDark, lineHeight = 16f)
                    Spacer(Modifier.height(6.dp))
                    TclButton("重试", TclButtonType.Theme, Modifier.height(28.dp)) { reload++ }
                }
                versions.isEmpty() -> TclText("没有可下载文件", 11.5f, TclColors.TextTertiary)
                else -> {
                    val pageSize = 10
                    val pages = (versions.size + pageSize - 1) / pageSize
                    val safePage = versionPage.coerceIn(0, (pages - 1).coerceAtLeast(0))
                    val visible = versions.drop(safePage * pageSize).take(pageSize)
                    TclText(
                        "共 ${versions.size} 个文件 · 第 ${safePage + 1} / $pages 页",
                        10.5f,
                        TclColors.TextTertiary
                    )
                    Spacer(Modifier.height(4.dp))
                    visible.forEachIndexed { index, version ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickNoRipple { installVersion(version) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TclIcon(TclIcons.file_box, 16.dp, TclColors.TextSecondary)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                TclText(version.name.ifBlank { version.fileName }, 12f, TclColors.Text, FontWeight.SemiBold, maxLines = 1)
                                TclText(
                                    buildString {
                                        if (version.versionNumber.isNotBlank()) append(version.versionNumber)
                                        if (version.gameVersions.isNotEmpty()) {
                                            if (isNotEmpty()) append(" · ")
                                            append(version.gameVersions.take(4).joinToString(" / "))
                                        }
                                        if (version.loaders.isNotEmpty()) {
                                            if (isNotEmpty()) append(" · ")
                                            append(version.loaders.joinToString(" / "))
                                        }
                                        if (isEmpty()) append(version.fileName)
                                    },
                                    10.5f,
                                    TclColors.TextTertiary,
                                    maxLines = 1
                                )
                                TclText(
                                    "${formatDownloads(version.downloads)} 次下载 · ${version.date.take(10)}",
                                    10f,
                                    TclColors.TextTertiary,
                                    maxLines = 1
                                )
                            }
                            val rowTask = InstallManager.resourceTask(project.id, version.fileName)
                            val rowDone = rowTask == null &&
                                doneByKey.containsKey("${project.id}|${version.fileName}")
                            when {
                                rowTask != null -> TclText("安装中", 10.5f, TclColors.AccentDark)
                                rowDone -> TclText("已安装", 10.5f, TclColors.TextTertiary)
                                else -> TclText("安装", 11f, TclColors.AccentDark)
                            }
                        }
                        if (index != visible.lastIndex) DividerLine()
                    }
                    if (pages > 1) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TclButton("上一页", TclButtonType.Normal, Modifier.height(28.dp), enabled = safePage > 0) {
                                if (safePage > 0) versionPage = safePage - 1
                            }
                            Spacer(Modifier.width(10.dp))
                            TclText("${safePage + 1} / $pages", 11.5f, TclColors.AccentDark)
                            Spacer(Modifier.width(10.dp))
                            TclButton("下一页", TclButtonType.Normal, Modifier.height(28.dp), enabled = safePage < pages - 1) {
                                if (safePage < pages - 1) versionPage = safePage + 1
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun plainDescription(raw: String): String = raw
    .replace(Regex("!\\[[^]]*]\\([^)]*\\)"), "")
    .replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1")
    .replace(Regex("<[^>]+>"), " ")
    .replace(Regex("[#*_>`~]"), "")
    .replace(Regex("\\n{3,}"), "\n\n")
    .replace(Regex("[ \\t]{2,}"), " ")
    .trim()

private fun resourceIcon(category: String): Int = when (category) {
    "资源包" -> R.drawable.anvil
    "光影包" -> R.drawable.goldblock
    "世界" -> R.drawable.grass
    else -> R.drawable.commandblock
}

