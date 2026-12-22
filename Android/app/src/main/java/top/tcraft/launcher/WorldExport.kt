package top.tcraft.launcher

import android.content.Context
import java.io.File

object WorldExport {
    fun export(context: Context, saveDir: File): File? {
        if (!saveDir.isDirectory) return null
        val out = File(File(context.filesDir, "exports"), "${saveDir.name}.zip")
        out.parentFile?.mkdirs()
        if (out.exists()) out.delete()
        return if (InstanceTools.zipFolder(saveDir, out)) out else null
    }

    fun share(context: Context, file: File): Boolean = InstanceTools.shareFile(context, file, "application/zip")
}
