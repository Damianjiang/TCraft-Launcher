package top.tcraft.launcher

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileOutputStream

object WallpaperStore {
    var version by mutableIntStateOf(0)
        private set

    // Remote wallpaper entries are fetched through the shared Downloader;
    // files under 6 MB stay on a single connection.
    suspend fun downloadRemote(url: String, target: File, isCancelled: () -> Boolean = { false }) {
        target.parentFile?.mkdirs()
        Downloader.fetch(
            url = url,
            target = target,
            mirrors = emptyList(),
            isCancelled = isCancelled
        )
    }

    fun dir(context: Context): File = File(context.filesDir, "TCL/Pictures").apply { mkdirs() }

    fun list(context: Context): List<File> = dir(context).listFiles()
        ?.filter {
            it.isFile && it.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp", "bmp")
        }
        ?.sortedByDescending { it.lastModified() }
        .orEmpty()

    fun current(context: Context): File? {
        val name = LauncherPrefs.settingString("UiWallpaperFile")
        if (name.isBlank()) return null
        return File(dir(context), name).takeIf { it.isFile }
    }

    fun save(context: Context, uri: Uri): Result<File> = runCatching {
        val name = SafImporter.displayName(context, uri)
        val ext = name.substringAfterLast('.', "png").lowercase()
        if (ext !in setOf("png", "jpg", "jpeg", "webp", "bmp")) {
            throw IllegalArgumentException("请选择 PNG、JPG 或 WebP 图片")
        }
        val target = File(dir(context), "wallpaper-${System.currentTimeMillis()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("无法读取图片")
        LauncherPrefs.setSetting("UiWallpaperFile", target.name)
        version++
        target
    }

    fun select(context: Context, file: File) {
        LauncherPrefs.setSetting("UiWallpaperFile", file.name)
        version++
    }

    fun clearCurrent() {
        LauncherPrefs.setSetting("UiWallpaperFile", "")
        version++
    }

    fun removeAll(context: Context) {
        dir(context).listFiles()?.forEach { it.delete() }
        clearCurrent()
    }

    fun rotateMinutes(): Int = LauncherPrefs.settingInt("UiBackgroundRotate", 0).coerceIn(0, 60)

    fun setRotateMinutes(minutes: Int) {
        LauncherPrefs.setSetting("UiBackgroundRotate", minutes.coerceIn(0, 60))
        version++
    }

    fun suit(): Int = LauncherPrefs.settingInt("UiBackgroundSuit", 0).coerceIn(0, 12)

    fun setSuit(value: Int) {
        LauncherPrefs.setSetting("UiBackgroundSuit", value.coerceIn(0, 12))
        version++
    }

    fun next(context: Context): File? {
        val files = list(context)
        if (files.size < 2) return current(context)
        val index = files.indexOfFirst { it.name == current(context)?.name }
        val next = files[(index + 1) % files.size]
        select(context, next)
        return next
    }

    fun opacity(): Int = LauncherPrefs.settingInt("UiWallpaperOpacity", 100).coerceIn(10, 100)

    fun setOpacity(value: Int) {
        LauncherPrefs.setSetting("UiWallpaperOpacity", value.coerceIn(10, 100))
        version++
    }

    fun blur(): Int = LauncherPrefs.settingInt("UiWallpaperBlur", 0).coerceIn(0, 25)

    fun setBlur(value: Int) {
        LauncherPrefs.setSetting("UiWallpaperBlur", value.coerceIn(0, 25))
        version++
    }

    fun dim(): Int = LauncherPrefs.settingInt("UiWallpaperDim", 12).coerceIn(0, 80)

    fun setDim(value: Int) {
        LauncherPrefs.setSetting("UiWallpaperDim", value.coerceIn(0, 80))
        version++
    }

    fun logo(context: Context): File? = File(context.filesDir, "TCL/Logo.png").takeIf { it.isFile }

    fun saveLogo(context: Context, uri: Uri): Result<File> = runCatching {
        val parent = File(context.filesDir, "TCL").apply { mkdirs() }
        val target = File(parent, "Logo.png")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("无法读取图片")
        version++
        target
    }

    fun clearLogo(context: Context) {
        logo(context)?.delete()
        version++
    }
}
