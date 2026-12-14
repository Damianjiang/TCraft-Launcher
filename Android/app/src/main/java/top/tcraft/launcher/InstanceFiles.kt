package top.tcraft.launcher

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

object InstanceFiles {
    fun toggleMod(file: File): Boolean {
        if (file.name.endsWith(".disabled")) {
            val target = File(file.parentFile, file.name.removeSuffix(".disabled"))
            return file.renameTo(target)
        }
        val target = File(file.parentFile, file.name + ".disabled")
        return file.renameTo(target)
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
