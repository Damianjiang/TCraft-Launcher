package top.tcraft.launcher

import android.content.Context
import android.content.Intent
import android.provider.DocumentsContract
import java.io.File

// One place that defines the launcher's dedicated MC folder, matching the
// ZL2 FolderProvider idea: the folder shows up in the system Files app and
// holds Minecraft data together with the config files.
object TclMcDirs {
    const val AUTHORITY_SUFFIX = ".documents"
    const val ROOT_ID = "tcraft"
    const val GROUP_MC = "mc"
    const val GROUP_CONFIG = "config"
    const val GROUP_DATA = "data"

    const val LABEL_MC = "MC 目录"
    const val LABEL_CONFIG = "配置文件"
    const val LABEL_DATA = "启动器数据"

    fun authority(context: Context): String = context.packageName + AUTHORITY_SUFFIX

    // A DocumentsProvider is created before Application/Activity, so settings
    // may not be loaded yet. GamePaths.root reads the configured GameRoot from
    // LauncherPrefs; init once here so the custom folder is honored in Files.
    fun attach(context: Context) {
        if (LauncherPrefs.appContext == null) LauncherPrefs.init(context)
    }

    fun mc(context: Context): File = GamePaths.root(context)

    fun config(context: Context): File = File(mc(context), "config")

    fun data(context: Context): File? = context.getExternalFilesDir(null)?.parentFile

    fun rootUri(context: Context) = DocumentsContract.buildRootUri(authority(context), ROOT_ID)

    fun treeUri(context: Context) =
        DocumentsContract.buildTreeDocumentUri(authority(context), ROOT_ID)

    // Create the config folder so the exposed folder really holds MC data and
    // config files from the first launch, like ZL2's Android/data folder does.
    fun ensure(context: Context) {
        runCatching {
            val mc = mc(context)
            if (mc.isDirectory || mc.mkdirs()) config(context).mkdirs()
        }
    }

    // DocumentsUI on most devices handles ACTION_VIEW on a root uri with the
    // root mime type. Some OEM builds do not, so fall back to the tree picker
    // with EXTRA_INITIAL_URI (API 26+) pointing at our root; the user still
    // lands where the TCraft drive is listed. ZL2 relies on the provider being
    // discovered by the system, so this button is a convenience on top of it.
    fun openInFiles(context: Context): Boolean {
        ensure(context)
        val root = rootUri(context)
        val primary = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(root, DocumentsContract.Root.MIME_TYPE_ITEM)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(primary); true }.getOrDefault(false)) return true
        val fallback = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            putExtra(DocumentsContract.EXTRA_INITIAL_URI, treeUri(context))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(fallback); true }.getOrDefault(false)
    }
}
