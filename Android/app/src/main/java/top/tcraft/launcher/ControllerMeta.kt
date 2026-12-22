package top.tcraft.launcher

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LayoutMeta(val id: String, val name: String, val version: String, val buttons: Int, val updated: String)

object LayoutMetaScanner {
    fun scan(context: Context): List<LayoutMeta> {
        val dir = File(context.filesDir, "controls/schemes")
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return ControlSchemeStore.list(context).map { scheme ->
            val file = File(dir, ControlSchemeStore.fileId(scheme.id) + ".json")
            LayoutMeta(
                scheme.id, scheme.name, scheme.version,
                scheme.items.count { it.visible && !it.joystick },
                if (file.isFile) stamp.format(Date(file.lastModified())) else ""
            )
        }
    }
}
