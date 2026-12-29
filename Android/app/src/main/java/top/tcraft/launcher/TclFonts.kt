package top.tcraft.launcher

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import java.io.File
import java.io.FileOutputStream

object TclFonts {
    var family by mutableStateOf<FontFamily?>(null)
        private set
    var currentName by mutableStateOf("")
        private set
    var fontScale by mutableFloatStateOf(1f)
        private set

    fun reloadFontScale() {
        val pct = LauncherPrefs.fontScale
        fontScale = (pct.coerceIn(75, 150) / 100f).let { if (it.isFinite()) it else 1f }
    }

    fun dir(context: Context): File = File(context.filesDir, "TCL/Fonts").apply { mkdirs() }

    fun list(context: Context): List<File> = dir(context).listFiles()
        ?.filter { it.isFile && it.extension.lowercase() in setOf("ttf", "otf") }
        ?.sortedBy { it.name.lowercase() }
        .orEmpty()

    fun refresh(context: Context) {
        reloadFontScale()
        val name = LauncherPrefs.settingString("UiFontFile")
        if (name.isBlank()) {
            family = null
            currentName = ""
            return
        }
        val file = File(dir(context), name)
        if (!file.isFile) {
            family = null
            currentName = ""
            return
        }
        val typeface = runCatching { Typeface.createFromFile(file) }.getOrNull()
        family = typeface?.let { runCatching { FontFamily(it) }.getOrNull() }
        currentName = if (family != null) file.name else ""
    }

    fun import(context: Context, uri: Uri): Result<File> = runCatching {
        val raw = SafImporter.displayName(context, uri)
        val ext = raw.substringAfterLast('.', "").lowercase()
        if (ext !in setOf("ttf", "otf")) throw IllegalArgumentException("请选择 TTF 或 OTF 字体文件")
        val target = File(dir(context), "font-${System.currentTimeMillis()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("无法读取字体")
        val typeface = Typeface.createFromFile(target)
        if (typeface == null) throw IllegalStateException("字体无法解析")
        LauncherPrefs.setSetting("UiFontFile", target.name)
        refresh(context)
        target
    }

    fun select(context: Context, file: File) {
        LauncherPrefs.setSetting("UiFontFile", file.name)
        refresh(context)
    }

    fun clear() {
        LauncherPrefs.setSetting("UiFontFile", "")
        family = null
        currentName = ""
    }
}
