package top.tcraft.launcher.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import top.tcraft.launcher.DownloadMonitor
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.ui.components.EmptyHint
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.PageHeader
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.TclColors

// Desktop PageTasks equivalent: stat cells, task-card list, empty hint.
// Auto-return on completion is handled globally in LauncherApp, matching desktop PageTasks.
@Composable
fun TaskCenter() {
    var stats by remember { mutableStateOf(DownloadMonitor.Stats()) }
    LaunchedEffect(InstallManager.running) {
        if (InstallManager.running) {
            while (InstallManager.running) {
                stats = DownloadMonitor.snapshot()
                delay(320L)
            }
        }
        stats = DownloadMonitor.Stats()
    }

    val tasks = InstallManager.tasks
    val overall = overallProgress(tasks)
    val downloading = tasks.any { !it.finished }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 760.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                TaskStats(overall, stats, downloading, Modifier.weight(0.42f).padding(start = 18.dp, end = 6.dp, top = 12.dp, bottom = 12.dp))
                TaskList(overall, tasks, stats, Modifier.weight(1f).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 12.dp))
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 16.dp)
            ) {
                TaskStats(overall, stats, downloading, Modifier.fillMaxWidth().padding(bottom = 12.dp))
                TaskList(overall, tasks, stats, Modifier.fillMaxWidth())
            }
        }
    }
}

private fun overallProgress(tasks: List<InstallManager.Task>): Float {
    val active = tasks.filter { it.state == InstallManager.STATE_RUNNING }
    if (active.isNotEmpty()) return active.map { it.progress.coerceIn(0f, 1f) }.average().toFloat()
    if (tasks.any { it.state == InstallManager.STATE_DONE } && !tasks.any { it.state == InstallManager.STATE_FAILED }) return 1f
    return if (tasks.isEmpty()) 1f else 0f
}

@Composable
private fun TaskStats(
    overall: Float,
    stats: DownloadMonitor.Stats,
    downloading: Boolean,
    modifier: Modifier
) {
    val speed = if (downloading && stats.speed > 0L) DownloadMonitor.formatSpeed(stats.speed) else "0 B/s"
    val remainingFiles = if (stats.filesTotal > 0) (stats.filesTotal - stats.filesDone).coerceAtLeast(0) else 0
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatCell(Modifier.weight(1f), "总进度", "${(overall * 100).toInt()} %")
        StatCell(Modifier.weight(1f), "下载速度", speed)
        StatCell(Modifier.weight(1f), "剩余文件", remainingFiles.toString())
        StatCell(Modifier.weight(1f), "剩余线程", (if (downloading) stats.connections else 0).toString())
    }
}

@Composable
private fun StatCell(modifier: Modifier, title: String, value: String) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TclText(title, 13f, TclColors.Accent, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        TclText(value, 18f, TclColors.Text, FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun TaskList(
    overall: Float,
    tasks: List<InstallManager.Task>,
    stats: DownloadMonitor.Stats,
    modifier: Modifier
) {
    Column(modifier) {
        PageHeader(
            title = "任务管理",
            subtitle = "下载、安装与解压任务会在这里排队。",
            action = {
                if (tasks.any { it.finished }) {
                    TclButton("清除已完成", TclButtonType.Normal, Modifier.height(28.dp)) {
                        InstallManager.clearFinished()
                    }
                }
            }
        )
        Spacer(Modifier.height(12.dp))
        when {
            tasks.isEmpty() -> GlassCard {
                Box(Modifier.fillMaxWidth().padding(vertical = 30.dp), contentAlignment = Alignment.Center) {
                    EmptyHint("暂无任务")
                }
                Spacer(Modifier.height(6.dp))
                TclText("下载或安装游戏时，任务会显示在这里。", 12f, TclColors.TextTertiary, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            else -> {
                tasks.forEachIndexed { index, task ->
                    TaskCard(task, stats)
                    if (index != tasks.lastIndex) Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun TaskCard(task: InstallManager.Task, stats: DownloadMonitor.Stats) {
    val title = taskTitle(task)
    val stateColor = when (task.state) {
        InstallManager.STATE_DONE -> TclColors.Green
        InstallManager.STATE_FAILED -> TclColors.RedDark
        else -> TclColors.Accent
    }
    val stateText = when (task.state) {
        InstallManager.STATE_DONE -> "已完成"
        InstallManager.STATE_FAILED -> "失败"
        InstallManager.STATE_CANCELLED -> "已取消"
        InstallManager.STATE_QUEUED -> "排队中"
        else -> "进行中"
    }
    val net = if (task.state == InstallManager.STATE_RUNNING && stats.speed > 0L) {
        DownloadMonitor.formatSpeed(stats.speed) + (if (stats.connections > 0) " · ${stats.connections} 线程" else "")
    } else ""

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclText(title, 14f, TclColors.Text, FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
            if (!task.finished) {
                TclText(stateText, 11.5f, stateColor, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                TclButton("取消任务", TclButtonType.Normal, Modifier.height(28.dp)) {
                    InstallManager.cancel(task.id)
                }
            }
        }
        if (!task.finished) {
            Spacer(Modifier.height(7.dp))
            TclProgress(task.progress.coerceIn(0f, 1f), Modifier.fillMaxWidth())
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TclText(task.status.ifBlank { "准备中" }, 11.5f, TclColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 1)
                if (net.isNotEmpty()) TclText(net, 11f, TclColors.TextTertiary, maxLines = 1)
            }
        }
        if (task.state == InstallManager.STATE_FAILED) {
            Spacer(Modifier.height(4.dp))
            TclText(task.result?.message ?: "安装失败", 11f, TclColors.RedDark, maxLines = 2)
        }
    }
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
