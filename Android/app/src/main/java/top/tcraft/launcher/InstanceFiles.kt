package top.tcraft.launcher

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

object InstanceFiles {
    fun logText(instance: top.tcraft.launcher.model.Instance): String {
        val data = InstancePaths.dataDir(instance)
        val root = InstancePaths.root(instance)
        val candidates = listOf(
            File(data, "logs/latest.log"),
            File(root, "logs/latest.log"),
            File(root, "versions/${instance.version}/logs/latest.log")
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: return "暂无日志。启动一次游戏后这里会显示输出。"
        return runCatching {
            val text = file.readText()
            if (text.length > 24000) text.takeLast(24000) else text
        }.getOrElse { "日志读取失败：${it.message}" }
    }

    fun mods(instance: top.tcraft.launcher.model.Instance): List<File> {
        val dir = File(InstancePaths.dataDir(instance), "mods")
        return dir.listFiles()?.filter { it.isFile && (it.name.endsWith(".jar") || it.name.endsWith(".jar.disabled")) }
            ?.sortedBy { it.name.lowercase() }.orEmpty()
    }

    fun toggleMod(file: File): Boolean {
        if (file.name.endsWith(".disabled")) {
            val target = File(file.parentFile, file.name.removeSuffix(".disabled"))
            return file.renameTo(target)
        }
        val target = File(file.parentFile, file.name + ".disabled")
        return file.renameTo(target)
    }

    fun saves(instance: top.tcraft.launcher.model.Instance): List<File> {
        val dir = File(InstancePaths.dataDir(instance), "saves")
        return dir.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name.lowercase() }.orEmpty()
    }

    fun resourcePacks(instance: top.tcraft.launcher.model.Instance): List<File> = packs(instance, "resourcepacks")

    fun shaderPacks(instance: top.tcraft.launcher.model.Instance): List<File> = packs(instance, "shaderpacks")

    private fun packs(instance: top.tcraft.launcher.model.Instance, folder: String): List<File> {
        val dir = File(InstancePaths.dataDir(instance), folder)
        return dir.listFiles()
            ?.filter { it.isFile && (it.name.endsWith(".zip") || it.name.endsWith(".zip.disabled")) }
            ?.sortedBy { it.name.lowercase() }.orEmpty()
    }

    fun screenshots(instance: top.tcraft.launcher.model.Instance): List<File> {
        val dir = File(InstancePaths.dataDir(instance), "screenshots")
        return dir.listFiles()
            ?.filter { it.isFile && it.name.lowercase().let { name -> name.endsWith(".png") || name.endsWith(".jpg") } }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
    }

    fun readOption(instance: top.tcraft.launcher.model.Instance, key: String, fallback: String = ""): String {
        val file = File(InstancePaths.dataDir(instance), "options.txt")
        if (!file.isFile) return fallback
        return runCatching {
            file.readLines().firstOrNull { it.startsWith("$key:") }?.substringAfter(":") ?: fallback
        }.getOrDefault(fallback)
    }

    fun writeOption(instance: top.tcraft.launcher.model.Instance, key: String, value: String): Boolean {
        val file = File(InstancePaths.dataDir(instance), "options.txt")
        return runCatching {
            val lines = if (file.isFile) file.readLines().toMutableList() else mutableListOf()
            val index = lines.indexOfFirst { it.startsWith("$key:") }
            if (index >= 0) lines[index] = "$key:$value" else lines.add("$key:$value")
            file.writeText(lines.joinToString("\n"))
            true
        }.getOrDefault(false)
    }

    fun applyPreferredLanguage(instance: top.tcraft.launcher.model.Instance) {
        if (!LauncherPrefs.settingBool("ToolHelpChinese", true)) return
        val language = readOption(instance, "lang")
        if (language.startsWith("en_", true)) {
            writeOption(instance, "lang", "zh_cn")
        }
    }

    fun exportZip(context: Context, instance: top.tcraft.launcher.model.Instance, includeSaves: Boolean): File {
        val root = InstancePaths.dataDir(instance)
        require(root.isDirectory) { "实例目录不存在" }
        val safeName = instance.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val output = File(context.cacheDir, "$safeName-${System.currentTimeMillis()}.zip")
        val entries = ArrayList<String>().apply {
            add("mods")
            add("config")
            add("resourcepacks")
            add("shaderpacks")
            add("defaultconfigs")
            if (includeSaves) add("saves")
            add("options.txt")
            add("servers.dat")
            add("instance.cfg")
        }
        java.util.zip.ZipOutputStream(output.outputStream().buffered()).use { zip ->
            entries.forEach { entry ->
                val file = File(root, entry)
                if (!file.exists()) return@forEach
                if (file.isFile) {
                    addZipEntry(zip, file, entry)
                } else {
                    file.walkTopDown().filter { it.isFile }.forEach { child ->
                        val relative = child.relativeTo(root).invariantSeparatorsPath
                        addZipEntry(zip, child, relative)
                    }
                }
            }
        }
        return output
    }

    private fun addZipEntry(zip: java.util.zip.ZipOutputStream, file: File, path: String) {
        zip.putNextEntry(java.util.zip.ZipEntry(path))
        file.inputStream().buffered().use { it.copyTo(zip) }
        zip.closeEntry()
    }

    fun share(context: Context, file: File, mime: String = "application/octet-stream"): Boolean {
        if (!file.isFile) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "导出文件"))
            true
        }.getOrDefault(false)
    }
}
