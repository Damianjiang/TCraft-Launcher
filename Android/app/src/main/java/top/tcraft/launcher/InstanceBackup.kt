package top.tcraft.launcher

import android.content.Context
import top.tcraft.launcher.model.Instance
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object InstanceBackup {
    data class Result(val files: Int, val cancelled: Boolean)

    // Same scope as the desktop backup: mods/config/saves plus packs and options.
    private val BACKUP_ENTRIES = listOf(
        "mods", "config", "saves", "resourcepacks", "shaderpacks", "options.txt"
    )

    private const val COPY_BUFFER = 64 * 1024
    private const val STREAM_BUFFER = 256 * 1024
    private const val MAX_ENTRIES = 20000
    private const val MAX_TOTAL_BYTES = 512L * 1024 * 1024

    fun backup(
        context: Context,
        instance: Instance,
        output: OutputStream,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): Result {
        val root = InstancePaths.dataDir(instance)
        if (!root.isDirectory) throw IllegalStateException("实例目录不存在")
        val files = collect(root)
        if (files.isEmpty()) throw IllegalStateException("没有可备份的实例数据")
        val staging = File(context.cacheDir, "instance-backup").apply { mkdirs() }
        val part = File(staging, "backup-${System.nanoTime()}.part")
        var done = 0
        var cancelled = false
        try {
            // Stage into cache first so a mid-way failure never leaves a truncated target file.
            ZipOutputStream(part.outputStream().buffered()).use { zip ->
                zip.setLevel(Deflater.BEST_SPEED)
                onProgress(0, files.size)
                for (file in files) {
                    if (isCancelled()) {
                        cancelled = true
                        break
                    }
                    val relative = file.relativeTo(root).invariantSeparatorsPath
                    zip.putNextEntry(ZipEntry(relative))
                    file.inputStream().use { it.copyTo(zip, COPY_BUFFER) }
                    zip.closeEntry()
                    done++
                    onProgress(done, files.size)
                }
            }
            if (!cancelled) part.inputStream().use { it.copyTo(output, STREAM_BUFFER) }
            output.flush()
            return Result(done, cancelled)
        } finally {
            part.delete()
        }
    }

    fun restore(
        context: Context,
        instance: Instance,
        input: InputStream,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): Result {
        val root = InstancePaths.dataDir(instance)
        root.mkdirs()
        val base = root.canonicalFile
        var done = 0
        var cancelled = false
        var totalBytes = 0L
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (isCancelled()) {
                    cancelled = true
                    break
                }
                if (done >= MAX_ENTRIES) throw IllegalStateException("备份条目过多")
                val name = entry.name.replace('\\', '/').removePrefix("/")
                if (name.isBlank()) {
                    zip.closeEntry()
                    continue
                }
                val target = File(root, name)
                if (!inside(base, target)) {
                    zip.closeEntry()
                    continue
                }
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { output ->
                        totalBytes += zip.copyTo(output, COPY_BUFFER)
                    }
                    if (totalBytes > MAX_TOTAL_BYTES) throw IllegalStateException("备份解压体积过大")
                    done++
                    // Zip streams carry no upfront entry count, total stays 0 (unknown).
                    onProgress(done, 0)
                }
                zip.closeEntry()
            }
        }
        return Result(done, cancelled)
    }

    private fun collect(root: File): List<File> {
        val files = ArrayList<File>()
        BACKUP_ENTRIES.forEach { name ->
            val entry = File(root, name)
            when {
                entry.isDirectory -> entry.walkTopDown().forEach { if (it.isFile) files.add(it) }
                entry.isFile -> files.add(entry)
            }
        }
        return files
    }

    private fun inside(base: File, target: File): Boolean {
        val path = runCatching { target.canonicalFile.toPath() }.getOrNull() ?: return false
        return path.startsWith(base.toPath())
    }
}
