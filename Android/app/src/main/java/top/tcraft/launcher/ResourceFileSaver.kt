package top.tcraft.launcher

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

// ZL2-style single-file resource handling: download into cache/addon, then
// copy into an instance folder or write out through a SAF URI when the user
// picks a save location. Android has no desktop-style file chooser, so the
// save step goes through ACTION_CREATE_DOCUMENT and the stream is written here.
object ResourceFileSaver {

    fun safeFileName(raw: String): String {
        val cleaned = raw.replace('\\', '/').substringAfterLast('/')
            .replace(Regex("[|:<>*?\"\u0000-\u001f\u007f]"), "_")
            .replace("..", "_")
            .trim()
            .trimEnd('.', ' ')
        if (cleaned.isBlank()) return "resource.bin"
        // Truncating a long name must not drop the extension, or the saved
        // file loses its type and mime. Keep the suffix and trim the stem.
        val dot = cleaned.lastIndexOf('.')
        if (cleaned.length <= 120 || dot <= 0) return cleaned.take(120)
        val ext = cleaned.substring(dot).take(24)
        return cleaned.substring(0, dot).take(120 - ext.length) + ext
    }

    // ZL2 DIR_CACHE/addon/fileKey: one staging copy keyed by source URL.
    fun cacheFile(context: Context, key: String): File =
        File(File(context.cacheDir, "addon"), safeFileName(key))

    // ZL2 MimeTypes.extensionToMimeType: query the platform, fall back to any type.
    fun mimeOf(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: if (ext == "mrpack" || ext == "jar") "application/octet-stream" else "*/*"
    }

    // ZL2 downloadSingleForVersions takes a relative folder per resource class.
    fun folderFor(category: String): String = when (category.lowercase(Locale.ROOT)) {
        "资源包", "resourcepack", "resourcepacks" -> "resourcepacks"
        "光影包", "shader", "shaderpacks" -> "shaderpacks"
        "数据包", "datapack", "datapacks" -> "datapacks"
        "世界", "world", "saves" -> "saves"
        "整合包", "modpack", "modpacks" -> "modpacks"
        else -> "mods"
    }

    // ZL2 keys the cache by file hash; include the source URL so two projects
    // shipping the same file name never reuse each other's cached copy.
    private fun cacheKey(url: String, fileName: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(url.toByteArray(Charsets.UTF_8))
            .take(8).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return "$digest-${safeFileName(fileName)}"
    }

    suspend fun downloadToCache(
        context: Context,
        url: String,
        fileName: String,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val target = cacheFile(context, cacheKey(url, fileName))
            if (!target.isFile || target.length() == 0L) {
                target.parentFile?.mkdirs()
                Downloader.fetch(url = url, target = target) { p -> onProgress(p.bytes, p.total) }
            }
            if (!target.isFile || target.length() == 0L) {
                throw IllegalStateException(Lang.translate("下载的文件为空"))
            }
            target
        }
    }

    // Equivalent to ZL2 Context.writeLocalFile. Never delete the picked document
    // on failure: CreateDocument may point at a file the user already owned.
    suspend fun writeToUri(context: Context, uri: Uri, file: File): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                // Some DocumentsProviders only accept the default "w" mode;
                // ZL2 uses "wt" to truncate, so try that first and fall back.
                val stream = runCatching { context.contentResolver.openOutputStream(uri, "wt") }
                    .getOrNull()
                    ?: context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException(Lang.translate("无法打开保存位置"))
                stream.use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                    out.flush()
                }
                Unit
            }
        }

    // Symmetric to saveToUri: import a SAF document into an instance folder.
    // ZL2's copyLocalFile takes a persistable permission, resolves the display
    // name through OpenableColumns and overwrites the target file. The game
    // menu's import component and any future in-game picker share this method.
    suspend fun importToDir(
        context: Context,
        uri: Uri,
        targetDir: File,
        overwrite: Boolean = true
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            // GetContent/OpenDocument results are usually not persistable;
            // ZL2 swallows the SecurityException, do the same.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val raw = SafImporter.displayName(context, uri)
            val name = safeFileName(raw)
            if (!targetDir.isDirectory && !targetDir.mkdirs()) {
                throw IllegalStateException(Lang.translate("无法创建目录"))
            }
            var output = File(targetDir, name)
            if (!overwrite && output.exists()) {
                val dot = name.lastIndexOf('.')
                val stem = if (dot > 0) name.substring(0, dot) else name
                val ext = if (dot > 0) name.substring(dot) else ""
                var index = 2
                while (output.exists()) {
                    val suffix = " ($index)$ext"
                    output = File(targetDir, stem.take(120 - suffix.length) + suffix)
                    index++
                }
            }
            // A file must never replace an existing directory: renaming that
            // directory aside would silently move the whole folder.
            if (output.isDirectory) {
                throw IllegalStateException(Lang.translate("目标位置已是目录"))
            }
            // ZL2 writes straight into the target; a failed copy can leave a
            // half-written file and destroy the original. Write to a staging
            // file first, then swap it in with a unique backup for rollback.
            val stamp = System.nanoTime().toString()
            val temp = File(targetDir, ".tcl-import-$stamp.part")
            val backup = File(targetDir, ".tcl-import-backup-$stamp")
            try {
                val stream = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException(Lang.translate("无法打开所选文件"))
                val copied = stream.use { input ->
                    temp.outputStream().use { out -> input.copyTo(out) }
                }
                if (copied <= 0L) {
                    throw IllegalStateException(Lang.translate("导入的文件为空"))
                }
                if (output.exists()) {
                    runCatching { backup.delete() }
                    if (!output.renameTo(backup)) {
                        throw IllegalStateException(Lang.translate("无法备份同名文件"))
                    }
                    if (!temp.renameTo(output)) {
                        runCatching { backup.renameTo(output) }
                        throw IllegalStateException(Lang.translate("无法写入文件"))
                    }
                    runCatching { backup.delete() }
                } else if (!temp.renameTo(output)) {
                    throw IllegalStateException(Lang.translate("无法写入文件"))
                }
                output
            } finally {
                runCatching { temp.delete() }
                runCatching { backup.delete() }
            }
        }
    }

    suspend fun saveToUri(
        context: Context,
        uri: Uri,
        url: String,
        fileName: String,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cached = downloadToCache(context, url, fileName, onProgress)
        val file = cached.getOrElse { return@withContext Result.failure(it) }
        val write = writeToUri(context, uri, file)
        if (write.isFailure) {
            // Keep the cache on failure so a retry does not download again.
            return@withContext Result.failure(write.exceptionOrNull() ?: IllegalStateException("write failed"))
        }
        // ZL2 clears DIR_CACHE/addon in onFinally; do the same after a
        // successful write so repeated saves never fill up cacheDir.
        runCatching {
            file.delete()
            File(file.absolutePath + ".part").delete()
        }
        Result.success(Unit)
    }
}
