package top.tcraft.launcher

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.File

object VideoWallpaperStore {
    var version by mutableIntStateOf(0)
        private set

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
        if (!isPlayableVideo(target)) {
            target.delete()
            throw IllegalStateException("这个文件不是可播放的视频")
        }
        LauncherPrefs.setSetting("UiVideoWallpaper", target.name)
        version++
        target
    }

    private fun isPlayableVideo(file: File): Boolean {
        val retriever = MediaMetadataRetriever()
        return runCatching {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH) != null &&
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT) != null
        }.getOrDefault(false).also { runCatching { retriever.release() } }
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
