package top.tcraft.launcher.ui.components

import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.StorageAccess
import top.tcraft.launcher.Lang
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.theme.TclColors
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DirectoryPickerDialog(
    startPath: String,
    title: String = "选择游戏目录",
    onDismiss: () -> Unit,
    onPick: (File) -> Unit
) {
    val context = LocalContext.current
    val rootPath = remember(startPath) {
        when {
            startPath.startsWith("/storage/emulated/0") -> "/storage/emulated/0"
            startPath.startsWith("/storage/") -> "/storage"
            else -> StorageAccess.externalRoot()
        }
    }
    val safeStart = remember(startPath) {
        val file = File(startPath)
        if (startPath.isNotBlank() && file.isDirectory) file else File(rootPath)
    }
    var current by remember { mutableStateOf(safeStart) }
    var creating by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var granted by remember { mutableStateOf(StorageAccess.hasStorage(context)) }
    var pendingPick by remember { mutableStateOf<File?>(null) }

    val canWrite by produceState(initialValue = false, current, granted) {
        value = granted && withContext(Dispatchers.IO) {
            runCatching {
                current.mkdirs()
                val probe = File(current, ".tcraft_dir_probe")
                probe.writeText("ok")
                probe.delete()
                true
            }.getOrDefault(false)
        }
    }
    val folders by produceState(initialValue = emptyList<File>(), current) {
        value = withContext(Dispatchers.IO) {
            current.listFiles()
                ?.filter { it.isDirectory && !it.isHidden }
                ?.sortedBy { it.name.lowercase() }
                .orEmpty()
        }
    }
    val up by produceState(initialValue = false, current, rootPath) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                current.canonicalPath != File(rootPath).canonicalPath && current.parentFile != null
            }.getOrDefault(false)
        }
    }

    TclDialogWindow(onDismiss = {
        pendingPick?.let(onPick)
        onDismiss()
    }) {
        val dismissDialog = LocalTclDialogDismiss.current
        Box(Modifier.fillMaxSize().padding(14.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .tclDialogTransform(LocalTclDialogAnim.current)
                    .shadow(20.dp, RoundedCornerShape(4.dp), ambientColor = TclColors.Text.copy(alpha = 0.32f), spotColor = TclColors.Text.copy(alpha = 0.32f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .background(TclColors.DialogBg, RoundedCornerShape(4.dp))
                    .border(1.dp, TclColors.Line, RoundedCornerShape(4.dp))
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TclText(Lang.translate(title), 14f, TclColors.Text, FontWeight.Bold, modifier = Modifier.weight(1f))
                    TclIconButton(TclIcons.x, 26.dp, 13.dp, TclColors.TextSecondary, onClick = dismissDialog)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(TclColors.fieldBg, RoundedCornerShape(3.dp))
                        .border(1.dp, TclColors.AccentPale, RoundedCornerShape(3.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TclIcon(TclIcons.folder_open, 14.dp, TclColors.AccentDark)
                    Spacer(Modifier.width(7.dp))
                    TclText(
                        StorageAccess.visibleLabel(current.absolutePath),
                        11f,
                        TclColors.TextSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 2
                    )
                }
                if (!granted) {
                    Spacer(Modifier.height(10.dp))
                    TclText("需要“所有文件访问”权限才能浏览和写入自定义目录。",
                        11f,
                        TclColors.RedDark,
                        lineHeight = 16f
                    )
                    Spacer(Modifier.height(8.dp))
                    TclButton("去授权", TclButtonType.Theme, Modifier.height(30.dp)) {
                        StorageAccess.openAllFilesSettings(context)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Column {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp)) {
                        if (up) {
                            item {
                                FolderRow("..", true) {
                                    current.parentFile?.let { current = it }
                                }
                                DividerLine()
                            }
                        }
                        items(folders, key = { it.absolutePath }) { folder ->
                            FolderRow(folder.name, false) {
                                current = folder
                                error = null
                            }
                            DividerLine()
                        }
                        if (folders.isEmpty()) {
                            item {
                                Box(Modifier.fillMaxWidth().height(86.dp), contentAlignment = Alignment.Center) {
                                    TclText("此目录下没有子文件夹", 11f, TclColors.TextTertiary)
                                }
                            }
                        }
                    }
                }
                if (creating) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TclInputField(newName, Lang.translate("新文件夹名称"), Modifier.weight(1f), height = 32.dp) {
                            newName = it
                        }
                        Spacer(Modifier.width(6.dp))
                        TclButton("创建", TclButtonType.Theme, Modifier.height(30.dp), enabled = canWrite && newName.isNotBlank()) {
                            val name = newName.trim()
                            if (name.isEmpty() || name.contains('/')) {
                                error = Lang.translate("文件夹名称无效")
                            } else {
                                val target = File(current, name)
                                if (target.mkdirs() || target.isDirectory) {
                                    current = target
                                    newName = ""
                                    creating = false
                                    error = null
                                } else {
                                    error = Lang.translate("无法创建文件夹，请检查存储权限")
                                }
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        TclButton("取消", TclButtonType.Normal, Modifier.height(30.dp)) {
                            creating = false
                            newName = ""
                        }
                    }
                }
                error?.let {
                    Spacer(Modifier.height(5.dp))
                    TclText(it, 10.5f, TclColors.RedDark, lineHeight = 15f)
                }
                if (!canWrite && granted) {
                    Spacer(Modifier.height(5.dp))
                    TclText("当前目录不可写，请换一个目录。", 10.5f, TclColors.RedDark)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TclButton("新建文件夹", TclButtonType.Normal, Modifier.height(30.dp), enabled = granted) {
                        creating = true
                        error = null
                    }
                    Spacer(Modifier.weight(1f))
                    TclButton("选择此目录", TclButtonType.Highlight, Modifier.height(30.dp), enabled = canWrite) {
                        pendingPick = current
                        dismissDialog()
                    }
                    Spacer(Modifier.width(8.dp))
                    TclButton("取消", TclButtonType.Normal, Modifier.height(30.dp)) { dismissDialog() }
                }
                if (Environment.getExternalStorageState() != Environment.MEDIA_MOUNTED) {
                    Spacer(Modifier.height(5.dp))
                    TclText("外部存储当前不可用或为只读。", 10f, TclColors.TextTertiary)
                }
            }
        }
    }
}

@Composable
private fun FolderRow(name: String, up: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clickNoRipple(onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclIcon(if (up) TclIcons.arrow_up else TclIcons.folder, 16.dp, if (up) TclColors.TextSecondary else Color(0xFFD5A338))
        Spacer(Modifier.width(9.dp))
        TclText(name, 12f, TclColors.Text, modifier = Modifier.weight(1f), maxLines = 1)
    }
}
