package top.tcraft.launcher

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object SafImporter {
    fun displayName(context: Context, uri: Uri): String {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()
        return name?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
    }

    suspend fun importTree(
        context: Context,
        treeUri: Uri,
        dest: File,
        onProgress: (String, Int, Int) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val rootId = DocumentsContract.getTreeDocumentId(treeUri)
        var count = 0
        onProgress("扫描游戏目录", 0, 0)
        val stack = ArrayDeque<Pair<String, File>>()
        stack.addFirst(rootId to dest)
        while (stack.isNotEmpty()) {
            val (documentId, target) = stack.removeFirst()
            target.mkdirs()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
            resolver.query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0) ?: continue
                    val name = safeName(cursor.getString(1) ?: continue) ?: continue
                    val mime = cursor.getString(2).orEmpty()
                    val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                    val out = File(target, name)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        out.mkdirs()
                        stack.addFirst(id to out)
                    } else {
                        out.parentFile?.mkdirs()
                        runCatching {
                            resolver.openInputStream(childUri)?.use { input ->
                                FileOutputStream(out).use { output -> input.copyTo(output) }
                            } ?: return@runCatching
                            count++
                            if (count % 20 == 0) onProgress("已复制 $count 个文件", count, 0)
                        }
                    }
                }
            }
        }
        onProgress("已复制 $count 个文件", count, 0)
        count
    }

    private fun safeName(raw: String): String? {
        val clean = raw.replace('\\', '/').substringAfterLast('/').trim()
        if (clean.isBlank() || clean == "." || clean == "..") return null
        return clean
    }
}
