package top.tcraft.launcher

import android.content.Context
import top.tcraft.launcher.model.Instance
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object InstanceBackup {
    fun backup(context: Context, instance: Instance, output: OutputStream): Int {
        val root = InstancePaths.dataDir(instance)
        if (!root.isDirectory) throw IllegalStateException("实例目录不存在")
        var count = 0
        ZipOutputStream(output.buffered()).use { zip ->
            root.walkTopDown().forEach { file ->
                val relative = file.relativeTo(root).invariantSeparatorsPath
                if (relative.isBlank()) return@forEach
                if (file.isDirectory) {
                    zip.putNextEntry(ZipEntry("$relative/"))
                    zip.closeEntry()
                } else if (file.isFile) {
                    zip.putNextEntry(ZipEntry(relative))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                    count++
                }
            }
        }
        return count
    }

    fun restore(context: Context, instance: Instance, input: InputStream): Int {
        val root = InstancePaths.dataDir(instance)
        root.mkdirs()
        var count = 0
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/').removePrefix("/")
                if (name.isBlank() || name.contains("..")) continue
                val target = File(root, name)
                if (!target.canonicalPath.startsWith(root.canonicalPath + File.separator)) continue
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { zip.copyTo(it) }
                    count++
                }
                zip.closeEntry()
            }
        }
        return count
    }
}
