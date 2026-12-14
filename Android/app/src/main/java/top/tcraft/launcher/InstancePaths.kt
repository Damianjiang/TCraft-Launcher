package top.tcraft.launcher

import top.tcraft.launcher.model.Instance
import java.io.File

object InstancePaths {
    private fun safeName(value: String): String =
        value.replace(Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fa5]"), "_").ifBlank { "instance" }

    fun root(instance: Instance): File = File(instance.gameDir.ifBlank { throw IllegalStateException("实例目录不存在") })

    fun dataDir(instance: Instance): File {
        val root = root(instance)
        if (!InstanceConfig.isolation(instance.name)) return root
        return File(root, "instances/${safeName(instance.name)}").apply { mkdirs() }
    }

    fun versionDir(gameRoot: File, version: String): File = File(gameRoot, "versions/$version")

    fun setIsolation(instance: Instance, enabled: Boolean) {
        val root = root(instance)
        val target = File(root, "instances/${safeName(instance.name)}")
        if (enabled && !InstanceConfig.isolation(instance.name)) {
            target.mkdirs()
            val shared = listOf(
                "mods", "config", "defaultconfigs", "resourcepacks", "shaderpacks",
                "saves", "screenshots", "datapacks", "logs"
            )
            shared.forEach { name ->
                val source = File(root, name)
                val dest = File(target, name)
                if (source.isDirectory && !dest.exists()) {
                    runCatching { source.copyRecursively(dest, overwrite = false) }
                }
            }
            listOf("options.txt", "servers.dat", "servers.dat_old", "usercache.json").forEach { name ->
                val source = File(root, name)
                val dest = File(target, name)
                if (source.isFile && !dest.exists()) {
                    runCatching { source.copyTo(dest) }
                }
            }
        }
        InstanceConfig.setIsolation(instance.name, enabled)
    }

    fun duplicateData(instance: Instance, newName: String) {
        if (!InstanceConfig.isolation(instance.name)) return
        val root = root(instance)
        val source = File(root, "instances/${safeName(instance.name)}")
        val target = File(root, "instances/${safeName(newName)}")
        if (source.isDirectory && !target.exists()) {
            runCatching { source.copyRecursively(target, overwrite = false) }
        }
    }

    fun renameData(instance: Instance, newName: String): Boolean {
        if (!InstanceConfig.isolation(instance.name)) return true
        val root = root(instance)
        val source = File(root, "instances/${safeName(instance.name)}")
        val target = File(root, "instances/${safeName(newName)}")
        if (!source.exists()) return true
        if (target.exists()) return false
        if (source.renameTo(target)) return true
        val copied = runCatching { source.copyRecursively(target, overwrite = false) }.getOrDefault(false)
        if (!copied || !sameTree(source, target)) {
            runCatching { target.deleteRecursively() }
            return false
        }
        val trash = File(root, "instances/.trash-${System.currentTimeMillis()}-${safeName(instance.name)}")
        return runCatching {
            source.renameTo(trash)
            trash.deleteRecursively()
            true
        }.getOrDefault(false)
    }

    // Verify copied tree: every source file exists in target with the same size
    private fun sameTree(source: File, target: File): Boolean {
        val sourceFiles = source.walkTopDown().filter { it.isFile }.toList()
        if (sourceFiles.isEmpty()) return target.listFiles().isNullOrEmpty()
        return sourceFiles.all { src ->
            val dst = File(target, src.relativeTo(source).invariantSeparatorsPath)
            dst.isFile && dst.length() == src.length()
        }
    }
}
