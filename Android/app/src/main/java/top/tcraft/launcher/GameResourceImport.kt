package top.tcraft.launcher

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.LinearLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.model.Instance
import java.io.File

// In-game equivalent of ZL2's OpenFolderLayer / ImportFileOperation: ZL2 shows
// a folder browser inside the game and calls its import component there. Our
// game menu is dialog based, so every step is a TclGameDialog and every widget
// comes from the TCL UI family (card / section / row / actionButton, TclColors).
// The actual file copy is the shared ResourceFileSaver.importToDir method, the
// same one used by resource downloads from the launcher UI.
object GameResourceImport {
    const val REQUEST_PICK = 0x7C11

    private data class Target(val label: String, val dir: File)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pending: Target? = null
    private var busy = false

    private fun targets(instance: Instance): List<Target> = listOf(
        Target("资源包 / 材质包", InstanceTools.dirOf(instance, "resourcepacks")),
        Target("光影包", InstanceTools.dirOf(instance, "shaderpacks")),
        Target("模组", InstanceTools.dirOf(instance, "mods")),
        Target("存档", InstanceTools.dirOf(instance, "saves")),
        Target("数据包", InstanceTools.dirOf(instance, "datapacks")),
        Target("配置文件", InstanceTools.dirOf(instance, "config")),
        Target("截图", InstanceTools.dirOf(instance, "screenshots")),
        Target("实例目录", InstancePaths.dataDir(instance))
    )

    fun showTargetDialog(
        activity: Activity,
        instance: Instance,
        track: (TclGameDialog) -> Unit,
        toast: (String) -> Unit
    ) {
        if (busy) {
            toast(Lang.translate("导入任务进行中"))
            return
        }
        val targets = targets(instance)
        TclGameDialog.show(
            activity,
            title = "导入资源",
            message = "请选择要导入的文件",
            items = targets.map { it.label },
            onItem = { index -> launchPicker(activity, instance, targets[index], track, toast) },
            neutral = "查看目录" to {
                showFolderPicker(activity, targets, track)
            },
            negative = "取消" to {}
        )?.let(track)
    }

    @Suppress("DEPRECATION")
    private fun launchPicker(
        activity: Activity,
        instance: Instance,
        target: Target,
        track: (TclGameDialog) -> Unit,
        toast: (String) -> Unit
    ) {
        pending = target
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        val launched = runCatching { activity.startActivityForResult(intent, REQUEST_PICK) }
        if (launched.isFailure) {
            pending = null
            toast(Lang.translate("无法打开文件选择器"))
            showTargetDialog(activity, instance, track, toast)
        }
    }

    private fun showFolderPicker(
        activity: Activity,
        targets: List<Target>,
        track: (TclGameDialog) -> Unit
    ) {
        TclGameDialog.show(
            activity,
            title = "选择要查看的目录",
            items = targets.map { it.label },
            onItem = { index -> showBrowseDialog(activity, targets[index], track) },
            negative = "取消" to {}
        )?.let(track)
    }

    private fun showBrowseDialog(
        activity: Activity,
        target: Target,
        track: (TclGameDialog) -> Unit
    ) {
        val body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        body.addView(TclGameDialog.section(activity, "当前目录"))
        body.addView(TclGameDialog.row(activity, target.dir.absolutePath, raw = true))
        val files = runCatching { target.dir.listFiles()?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
        body.addView(TclGameDialog.section(activity, "文件"))
        if (files.isEmpty()) {
            body.addView(TclGameDialog.row(activity, Lang.translate("空目录"), raw = true))
        } else {
            files.take(200).forEach { file ->
                val label = (if (file.isDirectory) "[" + Lang.translate("目录") + "] " else "") + file.name
                body.addView(TclGameDialog.row(activity, label, raw = true))
            }
            if (files.size > 200) {
                body.addView(TclGameDialog.row(activity, "...", raw = true))
            }
        }
        TclGameDialog.show(
            activity,
            title = "查看目录",
            content = body,
            positive = "确定" to {}
        )?.let(track)
    }

    @Suppress("DEPRECATION")
    fun onResult(
        activity: Activity,
        resultCode: Int,
        data: Intent?,
        track: (TclGameDialog) -> Unit,
        toast: (String) -> Unit
    ): Boolean {
        val target = pending ?: return false
        pending = null
        if (resultCode != Activity.RESULT_OK || data == null) return true
        val uris = ArrayList<Uri>()
        data.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                runCatching { clip.getItemAt(i).uri }.getOrNull()?.let(uris::add)
            }
        }
        if (uris.isEmpty()) data.data?.let(uris::add)
        if (uris.isEmpty()) return true
        if (busy) {
            toast(Lang.translate("导入任务进行中"))
            return true
        }
        busy = true
        val progress = TclGameDialog.show(
            activity,
            title = "导入中",
            content = progressBody(activity, target, uris.size),
            dismissOnOutside = false
        )
        progress?.let(track)
        scope.launch {
            val appContext = activity.applicationContext
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val ok = ArrayList<String>()
                    val failed = ArrayList<String>()
                    uris.forEach { uri ->
                        val result = ResourceFileSaver.importToDir(appContext, uri, target.dir)
                        result.onSuccess { ok.add(it.name) }
                            .onFailure {
                                failed.add(
                                    SafImporter.displayName(appContext, uri) + "：" +
                                        (it.message ?: Lang.translate("失败"))
                                )
                            }
                    }
                    ok.toList() to failed.toList()
                }
            }
            val (imported, failures) = outcome.getOrElse {
                emptyList<String>() to listOf(
                    Lang.translate("导入失败") + "：" + (it.message ?: Lang.translate("失败"))
                )
            }
            busy = false
            progress?.dismiss()
            if (!activity.isFinishing && !activity.isDestroyed) {
                showResultDialog(activity, target, imported, failures, track)
            }
        }
        return true
    }

    private fun progressBody(activity: Activity, target: Target, count: Int): LinearLayout =
        LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(TclGameDialog.section(activity, "导入到"))
            addView(TclGameDialog.row(activity, target.dir.absolutePath, raw = true))
            addView(TclGameDialog.section(activity, "文件"))
            addView(
                TclGameDialog.row(
                    activity,
                    Lang.translate("已导入") + " 0 / " + count + " " + Lang.translate("个文件"),
                    raw = true
                )
            )
        }

    private fun showResultDialog(
        activity: Activity,
        target: Target,
        imported: List<String>,
        failures: List<String>,
        track: (TclGameDialog) -> Unit
    ) {
        val body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        body.addView(TclGameDialog.section(activity, "目标"))
        body.addView(TclGameDialog.row(activity, target.dir.absolutePath, raw = true))
        body.addView(TclGameDialog.section(activity, "导入完成"))
        body.addView(
            TclGameDialog.row(
                activity,
                Lang.translate("已导入") + " " + imported.size + " " + Lang.translate("个文件"),
                raw = true
            )
        )
        imported.take(100).forEach { name ->
            body.addView(TclGameDialog.row(activity, name, raw = true))
        }
        if (failures.isNotEmpty()) {
            body.addView(TclGameDialog.section(activity, "导入失败"))
            failures.take(50).forEach { message ->
                body.addView(TclGameDialog.row(activity, message, raw = true))
            }
        }
        TclGameDialog.show(
            activity,
            title = "导入结果",
            content = body,
            positive = "确定" to {},
            neutral = "查看目录" to {
                showBrowseDialog(activity, target, track)
            }
        )?.let(track)
    }
}
