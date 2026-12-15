package top.tcraft.launcher

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.File

object VideoWallpaperStore {
    var version by mutableIntStateOf(0)
        private set

    // Remote video entries are fetched through the shared Downloader;
    // only files at or above 6 MB split into ranges.
    suspend fun downloadRemote(url: String, target: File, isCancelled: () -> Boolean = { false }) {
        target.parentFile?.mkdirs()
        Downloader.fetch(
            url = url,
            target = target,
            mirrors = emptyList(),
            isCancelled = isCancelled
        )
    }

    fun dir(context: Context): File = File(context.filesDir, "TCL/Videos").apply { mkdirs() }

    fun list(context: Context): List<File> = dir(context).listFiles()
        ?.filter { it.isFile && it.extension.lowercase() in setOf("mp4", "m4v", "mov", "webm") }
        ?.sortedBy { it.name.lowercase() }
        .orEmpty()

    fun current(context: Context): File? {
        val name = LauncherPrefs.settingString("UiVideoWallpaper")
        if (name.isBlank()) return null
        return File(dir(context), name).takeIf { it.isFile }
    }

    fun save(context: Context, uri: Uri): Result<File> = runCatching {
        val name = SafImporter.displayName(context, uri)
        val ext = name.substringAfterLast('.', "mp4").lowercase()
        if (ext !in setOf("mp4", "m4v", "mov", "webm")) {
            throw IllegalArgumentException("请选择 MP4、M4V、MOV 或 WebM 视频")
        }
        val target = File(dir(context), "video-${System.currentTimeMillis()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("无法读取视频")
        LauncherPrefs.setSetting("UiVideoWallpaper", target.name)
        version++
        target
    }

    fun select(file: File) {
        LauncherPrefs.setSetting("UiVideoWallpaper", file.name)
        version++
    }

    fun clear() {
        LauncherPrefs.setSetting("UiVideoWallpaper", "")
        version++
    }

    fun removeAll(context: Context) {
        dir(context).listFiles()?.forEach { it.delete() }
        clear()
    }
}
