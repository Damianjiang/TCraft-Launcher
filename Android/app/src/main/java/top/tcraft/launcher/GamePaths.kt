package top.tcraft.launcher

import android.content.Context
import java.io.File

object GamePaths {
    fun internalRoot(context: Context): File = File(context.filesDir, "game")

    fun externalRoot(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: return internalRoot(context)
        return File(base, "game")
    }

    fun root(context: Context): File {
        val configured = LauncherPrefs.settingString("GameRoot").trim()
        if (configured.isNotBlank()) {
            val file = runCatching { File(configured) }.getOrNull()
            if (file != null && file.isAbsolute && (file.isDirectory || file.mkdirs()) && file.canWrite()) return file
        }
        return internalRoot(context).apply { mkdirs() }
    }

    fun isExternal(context: Context): Boolean {
        val root = root(context).absolutePath
        val internal = internalRoot(context).absolutePath
        return root != internal
    }

    fun externalAvailable(context: Context): Boolean =
        context.getExternalFilesDir(null) != null

    fun currentLabel(context: Context): String =
        if (isExternal(context)) "应用外部存储" else "应用内部存储"
}
