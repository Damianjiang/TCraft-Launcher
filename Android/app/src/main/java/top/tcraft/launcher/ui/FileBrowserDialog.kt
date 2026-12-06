package top.tcraft.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.InstanceFiles
import top.tcraft.launcher.ui.components.DialogButtons
import top.tcraft.launcher.ui.components.DialogTitle
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.TclColors
import java.io.File

@Composable
fun FileBrowserDialog(ui: UiController, dialog: TclDialog.FileBrowser) {
    val context = LocalContext.current
    val root = remember(dialog.root) { File(dialog.root) }
    var path by remember(dialog.root) { mutableStateOf(dialog.root) }
    val current = File(path).takeIf { it.isDirectory } ?: root
    val entries = remember(path) {
        current.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })).orEmpty()
    }
    DialogTitle(dialog.title)
    Spacer(Modifier.height(6.dp))
    TclText(
        current.absolutePath,
        10.5f,
        TclColors.TextTertiary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        lineHeight = 14f
    )
    Spacer(Modifier.height(8.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 320.dp)
            .verticalScroll(rememberScrollState())
    ) {
        if (current.absolutePath != root.absolutePath) {
            Row(
                Modifier.fillMaxWidth().height(38.dp).clickNoRipple {
                    path = current.parentFile?.absolutePath ?: root.absolutePath
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                TclIcon(TclIcons.arrow_left, 16.dp, TclColors.Accent)
                Spacer(Modifier.width(8.dp))
                TclText("返回上一级", 12f, TclColors.Accent)
            }
            DividerLine()
        }
        if (entries.isEmpty()) {
            TclText("此目录为空", 12f, TclColors.TextTertiary)
        }
        entries.forEachIndexed { index, file ->
            Row(
                Modifier.fillMaxWidth().height(40.dp).clickNoRipple {
                    if (file.isDirectory) {
                        path = file.absolutePath
                    } else if (!InstanceFiles.share(context, file)) {
                        ui.toast("无法打开", file.name)
                    } else {
                        ui.toast("已打开分享", file.name)
                    }
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                TclIcon(
                    if (file.isDirectory) TclIcons.folder_open else TclIcons.file_box,
                    17.dp,
                    if (file.isDirectory) TclColors.Accent else TclColors.TextSecondary
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    TclText(file.name, 12f, TclColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!file.isDirectory) {
                        TclText(sizeText(file.length()), 9.5f, TclColors.TextTertiary)
                    }
                }
            }
            if (index != entries.lastIndex) DividerLine()
        }
    }
    Spacer(Modifier.height(10.dp))
    DialogButtons {
        TclButton("关闭", TclButtonType.Theme, Modifier.height(34.dp)) { ui.close() }
    }
}

private fun sizeText(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / 1024f / 1024f)
    bytes >= 1024L -> String.format("%.1f KB", bytes / 1024f)
    else -> "$bytes B"
}
