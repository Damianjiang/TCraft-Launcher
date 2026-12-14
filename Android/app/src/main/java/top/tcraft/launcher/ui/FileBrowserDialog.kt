package top.tcraft.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.InstanceFiles
import top.tcraft.launcher.InstanceTools
import top.tcraft.launcher.Lang
import top.tcraft.launcher.ui.components.DialogButtons
import top.tcraft.launcher.ui.components.DialogTitle
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclCheckbox
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclInputField
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.TclColors
import java.io.File

@Composable
fun FileBrowserDialog(ui: UiController, dialog: TclDialog.FileBrowser) {
    val context = LocalContext.current
    val rootCanonical = remember(dialog.root) {
        runCatching { File(dialog.root).canonicalPath }.getOrDefault(dialog.root)
    }
    val root = remember(rootCanonical) { File(rootCanonical) }
    var path by remember(dialog.root) { mutableStateOf(dialog.root) }
    var version by remember(dialog.root) { mutableIntStateOf(0) }
    val current = remember(path, version) {
        val candidate = File(path)
        val inside = candidate.isDirectory && runCatching {
            val c = candidate.canonicalPath
            c == rootCanonical || c.startsWith(rootCanonical + File.separator)
        }.getOrDefault(false)
        if (inside) candidate else root
    }
    val entries = remember(current.absolutePath, version) {
        current.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })).orEmpty()
    }
    var selecting by remember(dialog.root) { mutableStateOf(false) }
    var selected by remember(dialog.root) { mutableStateOf<Set<String>>(emptySet()) }
    var clipboard by remember(dialog.root) { mutableStateOf<List<File>>(emptyList()) }
    var cutting by remember(dialog.root) { mutableStateOf(false) }
    var creating by remember(dialog.root) { mutableStateOf(false) }
    var newName by remember(dialog.root) { mutableStateOf("") }
    var renaming by remember(dialog.root) { mutableStateOf<File?>(null) }
    var renameText by remember(dialog.root) { mutableStateOf("") }
    var pendingDelete by remember(dialog.root) { mutableStateOf<List<File>>(emptyList()) }
    var error by remember(dialog.root) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun refresh() {
        version++
        selected = selected.filter { File(current.absolutePath, it).exists() }.toSet()
    }

    fun leaveSelection() {
        selecting = false
        selected = emptySet()
    }

    fun copyInto(targetDir: File) {
        val sources = clipboard.filter { it.exists() }
        if (sources.isEmpty()) {
            error = Lang.translate("剪贴板里的文件已不存在")
            return
        }
        if (sources.any { targetDir.absolutePath == it.absolutePath || targetDir.absolutePath.startsWith(it.absolutePath + File.separator) }) {
            error = Lang.translate("不能把文件夹复制到它自己里面")
            return
        }
        scope.launch {
            var done = 0
            withContext(Dispatchers.IO) {
                sources.forEach { source ->
                    val target = InstanceTools.uniqueFile(targetDir, source.name)
                    val ok = runCatching {
                        if (source.isDirectory) source.copyRecursively(target, overwrite = false)
                        else source.copyTo(target, overwrite = false)
                        true
                    }.getOrDefault(false)
                    if (ok) {
                        done++
                        if (cutting) source.deleteRecursively()
                    }
                }
            }
            clipboard = emptyList()
            cutting = false
            refresh()
            error = null
            ui.toast(Lang.translate("粘贴完成"), Lang.translate("已处理 $done 项"), if (done > 0) 0 else 2)
        }
    }

    fun deleteFiles(files: List<File>) {
        scope.launch {
            var done = 0
            withContext(Dispatchers.IO) {
                files.forEach { file ->
                    if (runCatching { file.deleteRecursively() }.getOrDefault(false)) done++
                }
            }
            pendingDelete = emptyList()
            refresh()
            leaveSelection()
            ui.toast(Lang.translate("已删除"), "$done 项")
        }
    }

    DialogTitle(dialog.title)
    Spacer(Modifier.height(4.dp))
    TclText(
        current.absolutePath,
        10.5f,
        TclColors.TextTertiary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        lineHeight = 14f
    )
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        TclButton(Lang.translate("新建文件夹"), TclButtonType.Normal, Modifier.height(26.dp)) {
            creating = true
            newName = ""
            error = null
        }
        TclButton(if (selecting) Lang.translate("完成") else Lang.translate("选择"), TclButtonType.Normal, Modifier.height(26.dp)) {
            selecting = !selecting
            if (!selecting) selected = emptySet()
        }
        if (clipboard.isNotEmpty()) {
            TclButton(if (cutting) Lang.translate("粘贴（移动）") else Lang.translate("粘贴（复制）"), TclButtonType.Theme, Modifier.height(26.dp)) {
                copyInto(current)
            }
        }
        TclButton(Lang.translate("刷新"), TclButtonType.Normal, Modifier.height(26.dp)) { refresh() }
    }
    if (creating) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclInputField(newName, Lang.translate("新文件夹名称"), Modifier.weight(1f), height = 30.dp) { newName = it }
            Spacer(Modifier.width(5.dp))
            TclButton(Lang.translate("创建"), TclButtonType.Theme, Modifier.height(28.dp)) {
                val name = newName.trim()
                if (name.isBlank() || name.contains('/') || name.contains('\\')) {
                    error = Lang.translate("文件夹名称不能为空或包含斜杠")
                } else {
                    val target = File(current, name)
                    if (target.exists()) {
                        error = Lang.translate("同名文件夹已存在")
                    } else if (target.mkdirs()) {
                        creating = false
                        refresh()
                    } else {
                        error = Lang.translate("创建失败，请检查存储权限")
                    }
                }
            }
            Spacer(Modifier.width(4.dp))
            TclButton(Lang.translate("取消"), TclButtonType.Normal, Modifier.height(28.dp)) { creating = false }
        }
    }
    if (selected.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            TclText(Lang.translate("已选 ${selected.size} 项"), 10.5f, TclColors.TextSecondary)
            TclButton(Lang.translate("复制"), TclButtonType.Normal, Modifier.height(26.dp)) {
                clipboard = selected.map { File(current, it) }.filter { it.exists() }
                cutting = false
                leaveSelection()
                ui.toast(Lang.translate("已复制"), "${clipboard.size} 项")
            }
            TclButton(Lang.translate("剪切"), TclButtonType.Normal, Modifier.height(26.dp)) {
                clipboard = selected.map { File(current, it) }.filter { it.exists() }
                cutting = true
                leaveSelection()
                ui.toast(Lang.translate("已剪切"), "${clipboard.size} 项")
            }
            TclButton(Lang.translate("分享"), TclButtonType.Normal, Modifier.height(26.dp)) {
                val first = selected.map { File(current, it) }.firstOrNull { it.isFile }
                if (first == null || !InstanceFiles.share(context, first)) {
                    ui.toast(Lang.translate("无法分享"), Lang.translate("请选择单个文件"))
                }
            }
            TclButton(Lang.translate("重命名"), TclButtonType.Normal, Modifier.height(26.dp)) {
                val first = selected.map { File(current, it) }.firstOrNull()
                if (first == null) {
                    ui.toast(Lang.translate("请选择一项"), "")
                } else {
                    renaming = first
                    renameText = first.name
                    error = null
                }
            }
            TclButton(Lang.translate("删除"), TclButtonType.Red, Modifier.height(26.dp)) {
                pendingDelete = selected.map { File(current, it) }.filter { it.exists() }
            }
        }
    }
    if (pendingDelete.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclText(Lang.translate("删除 ${pendingDelete.size} 项？此操作不可恢复。"), 10.5f, TclColors.RedDark, modifier = Modifier.weight(1f))
            TclButton(Lang.translate("删除"), TclButtonType.Red, Modifier.height(26.dp)) { deleteFiles(pendingDelete) }
            Spacer(Modifier.width(4.dp))
            TclButton(Lang.translate("取消"), TclButtonType.Normal, Modifier.height(26.dp)) { pendingDelete = emptyList() }
        }
    }
    if (error != null) {
        Spacer(Modifier.height(4.dp))
        TclText(error!!, 10f, TclColors.RedDark, maxLines = 2)
    }
    Spacer(Modifier.height(6.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 330.dp)
            .verticalScroll(rememberScrollState())
    ) {
        if (current.absolutePath != root.absolutePath) {
            Row(
                Modifier.fillMaxWidth().height(36.dp).clickNoRipple {
                    val parent = current.parentFile
                    path = if (parent != null &&
                        (parent.absolutePath == root.absolutePath ||
                            parent.absolutePath.startsWith(root.absolutePath + File.separator))
                    ) {
                        parent.absolutePath
                    } else {
                        root.absolutePath
                    }
                    leaveSelection()
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                TclIcon(TclIcons.arrow_left, 16.dp, TclColors.Accent)
                Spacer(Modifier.width(8.dp))
                TclText(Lang.translate("返回上一级"), 12f, TclColors.Accent)
            }
            DividerLine()
        }
        if (entries.isEmpty()) {
            TclText(Lang.translate("此目录为空"), 12f, TclColors.TextTertiary)
        }
        entries.forEachIndexed { index, file ->
            val checked = selected.contains(file.name)
            if (renaming?.absolutePath == file.absolutePath) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TclInputField(renameText, Lang.translate("新名称"), Modifier.weight(1f), height = 30.dp) { renameText = it }
                    Spacer(Modifier.width(4.dp))
                    TclButton(Lang.translate("保存"), TclButtonType.Theme, Modifier.height(28.dp)) {
                        val name = renameText.trim()
                        if (name.isBlank() || name.contains('/') || name.contains('\\')) {
                            error = Lang.translate("名称不能为空或包含斜杠")
                        } else {
                            scope.launch {
                                val target = File(current, name)
                                val exists = withContext(Dispatchers.IO) { target.exists() }
                                if (exists) {
                                    error = Lang.translate("同名文件已存在")
                                } else {
                                    val renamed = withContext(Dispatchers.IO) {
                                        runCatching { file.renameTo(target) }.getOrDefault(false)
                                    }
                                    if (renamed) {
                                        renaming = null
                                        refresh()
                                    } else {
                                        error = Lang.translate("重命名失败")
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    TclButton(Lang.translate("取消"), TclButtonType.Normal, Modifier.height(28.dp)) { renaming = null }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().height(40.dp).clickNoRipple {
                        when {
                            selecting -> selected = if (checked) selected - file.name else selected + file.name
                            file.isDirectory -> {
                                path = file.absolutePath
                                leaveSelection()
                            }
                            !InstanceFiles.share(context, file) -> ui.toast(Lang.translate("无法打开"), file.name)
                            else -> ui.toast(Lang.translate("已打开分享"), file.name)
                        }
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selecting) {
                        TclCheckbox(checked, "") {
                            selected = if (it) selected + file.name else selected - file.name
                        }
                    } else {
                        TclIcon(
                            if (file.isDirectory) TclIcons.folder_open else TclIcons.file_box,
                            17.dp,
                            if (file.isDirectory) TclColors.Accent else TclColors.TextSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        TclText(file.name, 12f, TclColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!file.isDirectory) {
                            TclText(sizeText(file.length()), 9.5f, TclColors.TextTertiary)
                        }
                    }
                }
            }
            if (index != entries.lastIndex) DividerLine()
        }
    }
    Spacer(Modifier.height(8.dp))
    DialogButtons {
        if (clipboard.isNotEmpty()) {
            TclButton(Lang.translate("取消剪贴"), TclButtonType.Normal, Modifier.height(34.dp)) {
                clipboard = emptyList()
                cutting = false
            }
        }
        TclButton(Lang.translate("关闭"), TclButtonType.Theme, Modifier.height(34.dp)) { ui.close() }
    }
}

private fun sizeText(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / 1024f / 1024f)
    bytes >= 1024L -> String.format("%.1f KB", bytes / 1024f)
    else -> "$bytes B"
}
