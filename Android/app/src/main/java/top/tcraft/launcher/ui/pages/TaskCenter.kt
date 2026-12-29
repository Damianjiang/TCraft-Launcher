package top.tcraft.launcher.ui.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.DownloadMonitor
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.InstanceTools
import top.tcraft.launcher.ui.LocalUi
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.PageHeader
import top.tcraft.launcher.ui.components.SidebarScaffold
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.CardShape
import top.tcraft.launcher.ui.theme.TclColors

@Composable
fun TaskCenter() {
    var stats by remember { mutableStateOf(DownloadMonitor.Stats()) }
    LaunchedEffect(InstallManager.running) {
        if (InstallManager.running) {
            while (InstallManager.running) {
                // Swapping a fresh Stats object 3 times a second recomposes
                // the whole task page; only write when values really change.
                val next = DownloadMonitor.snapshot()
                if (next != stats) stats = next
                delay(300L)
            }
        }
        if (stats != DownloadMonitor.Stats()) stats = DownloadMonitor.Stats()
    }

    val tasks = InstallManager.tasks
    val overall = overallProgress(tasks)
    val downloading = tasks.any { !it.finished }

    SidebarScaffold(
        width = 200.dp,
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 30.dp, bottom = 20.dp),
        compactLabel = "任务统计",
        sidebar = { TaskStats(overall, stats, downloading) },
        content = {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 25.dp, end = 25.dp, top = 22.dp, bottom = 12.dp)
            ) {
                TaskList(tasks, stats)
            }
        }
    )
}

private fun overallProgress(tasks: List<InstallManager.Task>): Float {
    val active = tasks.filter { it.state == InstallManager.STATE_RUNNING }
    if (active.isNotEmpty()) return active.map { it.progress.coerceIn(0f, 1f) }.average().toFloat()
    if (tasks.any { it.state == InstallManager.STATE_DONE } && !tasks.any { it.state == InstallManager.STATE_FAILED }) return 1f
    return if (tasks.isEmpty()) 1f else 0f
}

private fun gray4(): Color = if (TclColors.dark) Color(0xFF6E757F) else Color(0xFFA6A6A6)

@Composable
private fun TaskStats(overall: Float, stats: DownloadMonitor.Stats, downloading: Boolean) {
    val speed = if (downloading && stats.speed > 0L) DownloadMonitor.formatSpeed(stats.speed) else "0 B/s"
    val remainingFiles = if (stats.filesTotal > 0) (stats.filesTotal - stats.filesDone).coerceAtLeast(0) else 0
    val threads = if (downloading) stats.active else 0
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            StatCell("总进度", String.format(java.util.Locale.ROOT, "%.2f %%", overall * 100))
            StatCell("下载速度", speed)
            StatCell("剩余文件", remainingFiles.toString())
            StatCell("剩余线程", threads.toString())
        }
    }
}

@Composable
private fun StatCell(title: String, value: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        TclText(title, 14f, TclColors.Accent, maxLines = 1)
        Spacer(Modifier.height(7.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(TclColors.Accent)
        )
        Spacer(Modifier.height(7.dp))
        TclText(value, 20f, TclColors.Text, FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(26.dp))
    }
}

private fun sortedTasks(tasks: List<InstallManager.Task>): List<InstallManager.Task> =
    tasks.sortedWith(
        compareBy<InstallManager.Task> {
            when {
                it.state == InstallManager.STATE_RUNNING -> 0
                it.state == InstallManager.STATE_QUEUED -> 1
                else -> 2
            }
        }.thenByDescending { it.createdAt }
    )

@Composable
private fun TaskList(tasks: List<InstallManager.Task>, stats: DownloadMonitor.Stats) {
    val ui = LocalUi.current
    val scope = rememberCoroutineScope()
    PageHeader(
        title = "任务管理",
        subtitle = "下载、安装与解压任务会在这里排队。",
        action = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TclButton("清除已完成", TclButtonType.Normal, Modifier.height(34.dp)) {
                    InstallManager.clearFinished()
                }
                TclButton("崩溃分析", TclButtonType.Normal, Modifier.height(34.dp)) {
                    // Desktop PageInstanceSetup.diagAnalyze: analyze the loaded
                    // log lines, then show the described result in a modal.
                    // Here the log source is the current instance's logs.
                    val instance = InstanceStore.selected
                    if (instance == null) {
                        ui.toast("请先加载一份日志。", "请先选择实例并启动一次游戏")
                    } else {
                        scope.launch {
                            val text = withContext(Dispatchers.IO) {
                                val logs = InstanceTools.dirOf(instance, "logs")
                                val hasLog = java.io.File(logs, "latest.log").isFile ||
                                    InstanceTools.dirOf(instance, "crash-reports")
                                        .listFiles()?.any { it.isFile } == true
                                if (!hasLog) null
                                else InstanceTools.describeCrash(InstanceTools.analyzeCrash(instance))
                            }
                            if (text == null) {
                                ui.toast("请先加载一份日志。", "启动一次游戏后即可分析")
                            } else {
                                ui.show(TclDialog.Info("崩溃分析", text))
                            }
                        }
                    }
                }
            }
        }
    )
    if (tasks.isEmpty()) {
        GlassCard(contentPadding = PaddingValues(0.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 60.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TclIcon(TclIcons.circle_check, 40.dp, gray4())
                TclText("暂无任务", 18f, TclColors.Text, FontWeight.Bold, maxLines = 1)
                TclText("下载或安装游戏时，任务会显示在这里。", 12.5f, TclColors.TextSecondary)
            }
        }
        return
    }
    val sorted = sortedTasks(tasks)
    sorted.forEachIndexed { index, task ->
        if (index > 0) Spacer(Modifier.height(12.dp))
        TaskCard(task, stats)
    }
}

private fun netText(task: InstallManager.Task, stats: DownloadMonitor.Stats): String {
    if (task.state != InstallManager.STATE_RUNNING) return ""
    val sb = StringBuilder()
    if (stats.speed > 0L) sb.append(DownloadMonitor.formatSpeed(stats.speed))
    if (stats.active > 0) {
        if (sb.isNotEmpty()) sb.append(" · ")
        sb.append("${stats.active} 线程")
    }
    return sb.toString()
}

@Composable
private fun TaskCard(task: InstallManager.Task, stats: DownloadMonitor.Stats) {
    val stateColor = when (task.state) {
        InstallManager.STATE_RUNNING -> TclColors.Accent
        InstallManager.STATE_DONE -> TclColors.Green
        InstallManager.STATE_FAILED -> TclColors.Red
        else -> TclColors.TextTertiary
    }
    val stateText = when (task.state) {
        InstallManager.STATE_DONE -> "已完成"
        InstallManager.STATE_FAILED -> "失败"
        InstallManager.STATE_CANCELLED -> "已取消"
        InstallManager.STATE_QUEUED -> "排队中"
        else -> "进行中"
    }
    val net = netText(task, stats)
    var cancelPressed by remember(task.id) { mutableStateOf(false) }
    val progress = if (task.state == InstallManager.STATE_DONE) 1f else task.progress.coerceIn(0f, 1f)
    val trackColor = if (TclColors.dark) Color.White.copy(alpha = 0.10f) else Color(0xFF343D4A).copy(alpha = 0.10f)

    Box(
        Modifier
            .fillMaxWidth()
            .shadow(
                3.dp,
                CardShape,
                clip = false,
                ambientColor = TclColors.Text.copy(alpha = 0.14f),
                spotColor = TclColors.Text.copy(alpha = 0.14f)
            )
            .clip(CardShape)
            .background(TclColors.cardBg, CardShape)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TclText(taskTitle(task), 14f, TclColors.Text, FontWeight.Bold, Modifier.weight(1f), maxLines = 1)
                TclText(stateText, 11.5f, stateColor, maxLines = 1)
                if (task.state == InstallManager.STATE_RUNNING) {
                    TclButton("取消任务", TclButtonType.Normal, enabled = !cancelPressed) {
                        cancelPressed = true
                        InstallManager.cancel(task.id)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(6.dp).background(trackColor)) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress)
                        .background(TclColors.Accent)
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TclText(
                    task.status.ifBlank { "准备中" },
                    11.5f,
                    TclColors.TextSecondary,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1
                )
                if (net.isNotEmpty()) TclText(net, 11f, TclColors.TextSecondary, maxLines = 1)
            }
            val error = task.result?.message.orEmpty()
            if (task.state == InstallManager.STATE_FAILED && error.isNotBlank()) {
                val context = LocalContext.current
                TclText(
                    error,
                    11f,
                    TclColors.RedDark,
                    modifier = Modifier.clickable { copyError(context, error) }
                )
            }
            if (task.subs.isNotEmpty()) {
                val activeIndex = task.subs.indexOfFirst { it.state == InstallManager.STATE_RUNNING }
                Column(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    task.subs.forEachIndexed { index, sub ->
                        SubTaskRow(sub, index == activeIndex)
                    }
                }
            }
        }
    }
}

@Composable
private fun SubTaskRow(sub: InstallManager.SubTask, active: Boolean) {
    val color = when {
        active || sub.state == InstallManager.STATE_DONE -> TclColors.Text
        else -> TclColors.TextSecondary
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        SubTaskIcon(sub, active)
        TclText(sub.name, 11.5f, color, maxLines = 1)
    }
}

@Composable
private fun SubTaskIcon(sub: InstallManager.SubTask, active: Boolean) {
    when (sub.state) {
        InstallManager.STATE_DONE -> TclIcon(TclIcons.circle_check, 14.dp, TclColors.Green)
        InstallManager.STATE_FAILED -> TclIcon(TclIcons.circle_minus, 14.dp, TclColors.Red)
        InstallManager.STATE_CANCELLED -> TclIcon(TclIcons.x, 14.dp, TclColors.TextTertiary)
        else -> when {
            sub.progress > 0f -> Box(Modifier.width(30.dp), contentAlignment = Alignment.CenterEnd) {
                TclText("${Math.round(sub.progress * 100)}%", 11.5f, TclColors.TextTertiary, maxLines = 1)
            }
            active -> LoadingIcon()
            else -> Box(Modifier.size(7.dp).clip(CircleShape).background(gray4()))
        }
    }
}

@Composable
private fun LoadingIcon() {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            angle.snapTo(0f)
            angle.animateTo(360f, tween(1600, easing = LinearEasing))
        }
    }
    TclIcon(
        TclIcons.refresh_cw,
        14.dp,
        TclColors.Accent,
        Modifier.graphicsLayer { rotationZ = angle.value }
    )
}

private fun copyError(context: Context, text: String) {
    if (text.isBlank()) return
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText("安装错误详情", text))
}

private fun taskTitle(task: InstallManager.Task): String = when {
    task.javaMajor > 0 -> "Java ${task.javaMajor} 运行时"
    task.isResource -> task.resourceProject?.title.orEmpty() +
        " · " + resourceCategoryLabel(task.resourceCategory) +
        (task.resourceTarget.takeIf { it.isNotBlank() }?.let { " → $it" } ?: "")
    else -> "${task.version.id} · ${task.type}" +
        (task.loaderVersion?.takeIf { it.isNotBlank() }?.let { " $it" } ?: "")
}

private fun resourceCategoryLabel(raw: String): String = when (raw) {
    "Mod", "mod" -> "模组"
    "modpack" -> "整合包"
    "resourcepack" -> "资源包"
    "shader" -> "光影包"
    "datapack" -> "数据包"
    else -> raw
}
