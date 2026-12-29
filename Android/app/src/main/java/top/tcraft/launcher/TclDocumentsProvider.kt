package top.tcraft.launcher

import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.system.Os
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileNotFoundException
import java.util.Locale

// Same idea as ZL2's FolderProvider: expose a dedicated folder through SAF so
// it appears as a root in the system Files app. Here the root holds the MC
// folder (versions, mods, saves, options.txt), the config folder and the
// launcher's Android/data folder, all reachable from one place.
class TclDocumentsProvider : android.provider.DocumentsProvider() {

    private data class Group(val id: String, val label: String, val base: File?)

    private fun context(): Context {
        val c = getContext() ?: throw FileNotFoundException("No context")
        TclMcDirs.attach(c)
        return c
    }

    private fun groups(): List<Group> {
        val c = context()
        TclMcDirs.ensure(c)
        return listOf(
            Group(TclMcDirs.GROUP_MC, TclMcDirs.LABEL_MC, TclMcDirs.mc(c).takeIf { exists(it) }),
            Group(TclMcDirs.GROUP_CONFIG, TclMcDirs.LABEL_CONFIG, TclMcDirs.config(c).takeIf { exists(it) }),
            Group(TclMcDirs.GROUP_DATA, TclMcDirs.LABEL_DATA, TclMcDirs.data(c)?.takeIf { exists(it) })
        )
    }

    // ZL2 uses Os.lstat instead of File.exists: for a symlink whose target is
    // inaccessible, exists() returns false and the entry would vanish. lstat
    // also avoids relying on the trimmed java.nio.file implementation shipped
    // on some Android builds.
    private fun stat(file: File) = runCatching { Os.lstat(file.path) }.getOrNull()

    private fun exists(file: File): Boolean = stat(file) != null

    private fun canonical(file: File): File = runCatching {
        file.canonicalFile
    }.getOrElse { throw FileNotFoundException("${file.path} not resolvable") }

    private fun isLink(file: File): Boolean {
        val mode = stat(file)?.st_mode ?: return false
        // S_IFMT / S_IFLNK, written in hex because Kotlin has no octal literal.
        return (mode and 0xF000) == 0xA000
    }

    private fun appLabel(): String = runCatching {
        val info = context().applicationInfo
        info.loadLabel(context().packageManager).toString()
    }.getOrDefault("TCraft")

    // docId = ROOT_ID / group / relative path. Returns null only for the
    // virtual root, which lists the groups instead of real files.
    private fun fileFor(rawDocId: String, checkExists: Boolean = true): File? {
        // ZL2 strips a trailing slash in queryChildDocuments; do it for every
        // entry point so DocumentsUI variants never trip on a trailing slash.
        val docId = rawDocId.trimEnd('/')
        if (docId == TclMcDirs.ROOT_ID) return null
        val parts = docId.split('/')
        if (parts.size < 2 || parts[0] != TclMcDirs.ROOT_ID) {
            throw FileNotFoundException("$docId not found")
        }
        val base = groups().firstOrNull { it.id == parts[1] }?.base
            ?: throw FileNotFoundException("$docId not found")
        val canonicalBase = canonical(base)
        var target = canonicalBase
        for (segment in parts.drop(2)) {
            // A backslash is a legal filename character on Linux and never a
            // path separator, so it cannot escape; keep it to avoid hiding
            // real files. canonical() below is the actual containment check.
            if (segment.isBlank() || segment == "." || segment == ".." ||
                segment.contains('\u0000')
            ) {
                throw FileNotFoundException("$docId not found")
            }
            target = File(target, segment)
        }
        val canonical = canonical(target)
        // Canonical check also stops symlinks from escaping the exposed folder.
        if (canonical != canonicalBase &&
            !canonical.path.startsWith(canonicalBase.path + File.separator)
        ) {
            throw FileNotFoundException("$docId not found")
        }
        if (checkExists && !exists(canonical)) {
            throw FileNotFoundException("$docId not found")
        }
        return canonical
    }

    private fun groupDocId(rawDocId: String): Boolean {
        val docId = rawDocId.trimEnd('/')
        return docId != TclMcDirs.ROOT_ID && docId.split('/').size == 2
    }

    private fun safeName(name: String): String? {
        val clean = name.replace('\\', '/').substringAfterLast('/').trim()
        if (clean.isBlank() || clean == "." || clean == ".." ||
            clean.contains('\u0000')
        ) return null
        return clean
    }

    private fun mime(file: File): String {
        if (file.isDirectory && !isLink(file)) return Document.MIME_TYPE_DIR
        val ext = file.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }

    private fun includeFile(
        cursor: MatrixCursor,
        docId: String,
        file: File?,
        displayName: String? = null
    ) {
        val id = docId.trimEnd('/')
        val row = cursor.newRow()
        if (id == TclMcDirs.ROOT_ID) {
            row.add(Document.COLUMN_DOCUMENT_ID, TclMcDirs.ROOT_ID)
            row.add(Document.COLUMN_DISPLAY_NAME, appLabel())
            row.add(Document.COLUMN_SIZE, 0L)
            row.add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
            row.add(Document.COLUMN_LAST_MODIFIED, 0L)
            row.add(Document.COLUMN_FLAGS, 0)
            return
        }
        // fileFor only returns null for the virtual root, already handled
        // above; still fail loudly instead of leaving an all-null cursor row.
        val target = file ?: fileFor(id)
            ?: throw FileNotFoundException("$id not found")
        var flags = 0
        if (target.isDirectory && !isLink(target)) {
            if (target.canWrite()) flags = flags or Document.FLAG_DIR_SUPPORTS_CREATE
        } else if (target.canWrite()) {
            flags = flags or Document.FLAG_SUPPORTS_WRITE
        }
        // Group rows are virtual entries: never offer delete/rename/move on
        // them, regardless of which query path built the row.
        if (!groupDocId(id) && target.parentFile?.canWrite() == true) {
            flags = flags or Document.FLAG_SUPPORTS_DELETE
            flags = flags or Document.FLAG_SUPPORTS_RENAME
            flags = flags or Document.FLAG_SUPPORTS_MOVE
        }
        row.add(Document.COLUMN_DOCUMENT_ID, id)
        row.add(Document.COLUMN_DISPLAY_NAME, displayName ?: target.name)
        row.add(Document.COLUMN_SIZE, target.length())
        row.add(Document.COLUMN_MIME_TYPE, mime(target))
        row.add(Document.COLUMN_LAST_MODIFIED, target.lastModified())
        row.add(Document.COLUMN_FLAGS, flags)
    }

    override fun onCreate(): Boolean {
        runCatching { TclMcDirs.ensure(context()) }
        return true
    }

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val cursor = MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION)
        val row = cursor.newRow()
        val info = context().applicationInfo
        row.add(Root.COLUMN_ROOT_ID, TclMcDirs.ROOT_ID)
        row.add(Root.COLUMN_DOCUMENT_ID, TclMcDirs.ROOT_ID)
        row.add(Root.COLUMN_SUMMARY, TclMcDirs.mc(context()).absolutePath)
        row.add(
            Root.COLUMN_FLAGS,
            Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_IS_CHILD or Root.FLAG_LOCAL_ONLY
        )
        row.add(Root.COLUMN_TITLE, appLabel())
        row.add(Root.COLUMN_MIME_TYPES, "*/*")
        row.add(Root.COLUMN_ICON, info.icon)
        return cursor
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val cursor = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val label = if (groupDocId(documentId)) {
            groups().firstOrNull { documentId.trimEnd('/').endsWith("/${it.id}") }?.label
        } else null
        includeFile(cursor, documentId, null, label)
        return cursor
    }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val docId = parentDocumentId.trimEnd('/')
        val cursor = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        if (docId == TclMcDirs.ROOT_ID) {
            groups().forEach { group ->
                val base = group.base ?: return@forEach
                includeFile(cursor, "${TclMcDirs.ROOT_ID}/${group.id}", base, group.label)
            }
            return cursor
        }
        val parent = fileFor(docId) ?: throw FileNotFoundException("$docId not found")
        if (!parent.isDirectory || isLink(parent)) {
            throw FileNotFoundException("$docId is not a directory")
        }
        parent.listFiles()?.forEach { child ->
            includeFile(cursor, "$docId/${child.name}", child)
        }
        return cursor
    }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?
    ): ParcelFileDescriptor {
        val file = fileFor(documentId, false)
            ?: throw FileNotFoundException("$documentId not found")
        if (file.isDirectory || groupDocId(documentId)) {
            throw FileNotFoundException("$documentId is not a file")
        }
        return ParcelFileDescriptor.open(file, parseMode(mode))
    }

    private fun parseMode(mode: String): Int = when (mode) {
        "r" -> ParcelFileDescriptor.MODE_READ_ONLY
        "w", "wt" -> ParcelFileDescriptor.MODE_WRITE_ONLY or
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
        "wa" -> ParcelFileDescriptor.MODE_WRITE_ONLY or
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_APPEND
        "rw" -> ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE
        "rwt" -> ParcelFileDescriptor.MODE_READ_WRITE or
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
        else -> throw IllegalArgumentException("Invalid mode: $mode")
    }

    override fun createDocument(
        parentDocumentId: String,
        mimeType: String,
        displayName: String
    ): String {
        // Root.FLAG_SUPPORTS_CREATE makes ACTION_CREATE_DOCUMENT list our root.
        // The virtual root cannot hold files, so redirect to the MC group (the
        // dedicated folder) instead of failing like ZL2's provider does.
        val targetParent = parentDocumentId.trimEnd('/').let {
            if (it == TclMcDirs.ROOT_ID) "${TclMcDirs.ROOT_ID}/${TclMcDirs.GROUP_MC}" else it
        }
        val parent = fileFor(targetParent)
            ?: throw FileNotFoundException("$targetParent not found")
        if (!parent.isDirectory || isLink(parent)) {
            throw FileNotFoundException("$targetParent is not a directory")
        }
        val name = safeName(displayName)
            ?: throw FileNotFoundException("Invalid name: $displayName")
        var candidate = File(parent, name)
        var index = 2
        while (exists(candidate)) {
            candidate = File(parent, "$name ($index)")
            index++
        }
        val ok = if (mimeType == Document.MIME_TYPE_DIR) candidate.mkdir()
        else runCatching { candidate.createNewFile() }.getOrDefault(false)
        if (!ok) throw FileNotFoundException("Failed to create $name")
        val docId = "$targetParent/${candidate.name}"
        fileFor(docId) // Verify the new entry stays inside the exposed folder.
        return docId
    }

    override fun deleteDocument(documentId: String) {
        if (documentId.trimEnd('/') == TclMcDirs.ROOT_ID || groupDocId(documentId)) {
            throw FileNotFoundException("Cannot delete a group")
        }
        val file = fileFor(documentId) ?: throw FileNotFoundException("$documentId not found")
        if (!deleteRecursively(file)) {
            throw FileNotFoundException("Failed to delete $documentId")
        }
    }

    private fun deleteRecursively(file: File): Boolean {
        if (file.isDirectory && !isLink(file)) {
            file.listFiles()?.forEach { child ->
                if (!deleteRecursively(child)) return false
            }
        }
        return file.delete()
    }

    override fun removeDocument(documentId: String, parentDocumentId: String) {
        deleteDocument(documentId)
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        if (groupDocId(documentId)) throw FileNotFoundException("Cannot rename a group")
        val file = fileFor(documentId) ?: throw FileNotFoundException("$documentId not found")
        val name = safeName(displayName)
            ?: throw FileNotFoundException("Invalid name: $displayName")
        val target = File(file.parentFile, name)
        if (exists(target) || !file.renameTo(target)) {
            throw FileNotFoundException("Failed to rename $documentId")
        }
        return documentId.trimEnd('/').substringBeforeLast('/') + "/" + name
    }

    override fun moveDocument(
        sourceDocumentId: String,
        sourceParentDocumentId: String,
        targetParentDocumentId: String
    ): String {
        if (groupDocId(sourceDocumentId)) throw FileNotFoundException("Cannot move a group")
        val source = fileFor(sourceDocumentId)
            ?: throw FileNotFoundException("$sourceDocumentId not found")
        val targetDir = fileFor(targetParentDocumentId)
            ?: throw FileNotFoundException("$targetParentDocumentId not found")
        if (!targetDir.isDirectory || isLink(targetDir)) {
            throw FileNotFoundException("$targetParentDocumentId is not a directory")
        }
        val target = File(targetDir, source.name)
        if (exists(target) || !source.renameTo(target)) {
            throw FileNotFoundException("Failed to move $sourceDocumentId")
        }
        return "${targetParentDocumentId.trimEnd('/')}/${target.name}"
    }

    override fun getDocumentType(documentId: String): String {
        if (documentId.trimEnd('/') == TclMcDirs.ROOT_ID) return Document.MIME_TYPE_DIR
        return mime(fileFor(documentId) ?: return Document.MIME_TYPE_DIR)
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean {
        val parent = parentDocumentId.trimEnd('/')
        if (parent == TclMcDirs.ROOT_ID) {
            return documentId == TclMcDirs.ROOT_ID || documentId.startsWith("${TclMcDirs.ROOT_ID}/")
        }
        // ZL2 uses a plain startsWith here, which also matches sibling names
        // like "mc_extra" under "mc"; require a path separator instead.
        return documentId.startsWith("$parent/")
    }

    private companion object {
        val DEFAULT_ROOT_PROJECTION = arrayOf(
            Root.COLUMN_ROOT_ID, Root.COLUMN_MIME_TYPES, Root.COLUMN_FLAGS,
            Root.COLUMN_ICON, Root.COLUMN_TITLE, Root.COLUMN_SUMMARY, Root.COLUMN_DOCUMENT_ID
        )
        val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_DISPLAY_NAME, Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS, Document.COLUMN_SIZE
        )
    }
}
