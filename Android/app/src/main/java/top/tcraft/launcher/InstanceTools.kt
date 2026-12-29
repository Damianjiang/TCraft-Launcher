package top.tcraft.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import top.tcraft.launcher.model.Instance
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class PackInfo(
    val name: String,
    val description: String,
    val format: Int
)

data class SaveEntry(
    val dir: File,
    val levelName: String,
    val version: String,
    val gameType: String,
    val difficulty: String,
    val hardcore: Boolean,
    val cheats: Boolean,
    val lastPlayed: Long,
    val size: Long,
    val icon: File?
)

data class ServerEntry(
    val name: String,
    val address: String,
    val icon: ByteArray? = null
)

data class ServerStatus(
    val online: Boolean,
    val latency: Int = -1,
    val version: String = "",
    val players: Int = 0,
    val maxPlayers: Int = 0,
    val motd: String = "",
    val error: String = ""
)

data class NestedJar(
    val outer: File,
    val path: String,
    val size: Long
)

data class PackEntry(
    val name: String,
    val path: String,
    val url: String,
    val required: Boolean,
    val size: Long,
    val present: Boolean,
    val detail: String
)

data class PackManifest(
    val file: File,
    val kind: String,
    val name: String,
    val version: String,
    val minecraft: String,
    val loader: String,
    val entries: List<PackEntry>
)

data class CrashHit(val cause: String, val advice: String, val evidence: String)

data class CrashResult(val hits: List<CrashHit>, val fallback: List<String>) {
    val found: Boolean get() = hits.isNotEmpty()
}

data class ModMeta(
    val name: String,
    val version: String,
    val authors: String,
    val loader: String
)

data class ModDetailMeta(
    val name: String,
    val version: String,
    val description: String
)

data class ExportOptions(
    val mods: Boolean = true,
    val config: Boolean = true,
    val resourcepacks: Boolean = true,
    val shaderpacks: Boolean = true,
    val saves: Boolean = false,
    val datapacks: Boolean = true,
    val screenshots: Boolean = false,
    val options: Boolean = true,
    val servers: Boolean = true,
    val name: String = "",
    val version: String = "1.0.0",
    val modrinth: Boolean = false,
    val includeLauncher: Boolean = false,
    val includeLauncherCustom: Boolean = false,
    val dontCheckHosted: Boolean = false,
    val rulesOverride: List<String>? = null,
    val checked: Map<String, Boolean> = emptyMap(),
    val subOptions: List<ExportOption> = emptyList()
)

data class ExportOption(
    val key: String,
    val title: String,
    val rules: String?,
    val showRules: String?,
    val defaultChecked: Boolean,
    val requireModLoader: Boolean,
    val requireOptiFine: Boolean,
    val hidden: Boolean = false
)

private data class HostedFile(
    val sha1: String,
    val sha512: String,
    val url: String,
    val size: Long,
    val disabled: Boolean
)

object InstanceTools {
    val LOG_LEVELS = listOf("全部", "INFO", "WARN", "ERROR", "DEBUG")

    val EXPORT_OPTIONS = listOf(
        ExportOption("basic", "游戏本体", null, null, true, false, false, true),
        ExportOption("options", "游戏本体设置", "options.txt|configureddefaults/", null, true, false, false),
        ExportOption("personal", "游戏本体个人信息", "hotbar.nbt|command_history.txt", null, false, false, false),
        ExportOption("optifine", "OptiFine 设置", "optionsof.txt|optionsshaders.txt", null, true, false, true),
        ExportOption("mod", "Mod", "mods/|!mods/*.disabled|!mods/*.old|!mods/.connector/|coremods/|lib/", null, true, true, false),
        ExportOption("moddisabled", "已禁用的 Mod", "mods/*.disabled|mods/*.old", null, false, true, false),
        ExportOption("packdata", "整合包重要数据", "hotai/|bansoukou/|addons/|multiblocked/|modpack-update-checker/|global_packs/|global_resource_packs/|global_data_packs/|optional_data_packs/|moonlight-global-datapacks/|maps/|icon.png|mods-resourcepacks/|matmos/|resource_assorts/|resource_assorts.json|patchouli_books/|datapacks/|kubejs*/|!kubejs*/probe/|!kubejs*/exported/|!kubejs*/jsconfig.json|!kubejs*/README.txt|openloader/|worldshape/|resources/|scripts/|structures/|fontfiles/|oresources/|packmenu/|craftpresence/|pointblanks/|template*/|!template*/playerdata/|!template*/stats/", null, true, true, false),
        ExportOption("modconfig", "Mod 设置", "config/|!config/jei/world/|!config/worldedit/|config/worldedit/worldedit.properties|!config/spark/|config/spark/config.json|defaultconfigs/|journeymap/config/|journeymap/server/|TrashSlotSaveState.json|customfov.txt|gg.essential.mod/|essential/|!essential/*/|!essential/*.jar*|!essential/screenshot-checksum-caches.json|!essential/microsoft_accounts.json|paragliderSettings.nbt|local/client_config.json|local/ftbl.json|local/client/sidebar_buttons.json|local/client/ftblib.cfg|local/client/xencraft.cfg|liteloader.properties|default_reference.xml|CustomSkinLoader/CustomSkinLoader.json|!config/tacz/custom", null, true, true, false),
        ExportOption("tacz", "TaCZ 枪包", "tacz/|config/tacz/custom/", null, true, true, false),
        ExportOption("immersive", "已上传的沉浸画", "immersive_paintings/", null, true, true, false),
        ExportOption("journeys", "已绘制的地图", "journeymap/data/|xaero/|XaeroWaypoints/|XaeroWorldMap/", null, false, true, false),
        ExportOption("jei", "JEI 个人信息", "config/jei/world/", null, false, true, false),
        ExportOption("emi", "EMI 个人信息", "emi.json", null, false, true, false),
        ExportOption("patchouli", "帕秋莉手册个人信息", "patchouli_data.json", null, false, true, false),
        ExportOption("resourcepacks", "资源包", null, "resourcepacks/|texturepacks/", true, false, false),
        ExportOption("shaderpacks", "光影包", null, "shaderpacks/", true, false, false)
    )
    val EXPORT_EXCLUDES = listOf("!*.log", "!*.dat_old", "!*.BakaCoreInfo", "!log4j2.xml")

    private val PACK_BLACK_LIST = setOf(
        "usernamecache.json", "usercache.json", "launcher_profiles.json", "launcher.pack.lzma",
        "launcher_accounts.json", "launcher_cef_log.txt", "launcher_log.txt",
        "launcher_msa_credentials.bin", "launcher_settings.json", "launcher_ui_state.json",
        "realms_persistence.json", "webcache2", "treatment_tags.json", "clientid.txt",
        "backup", "pack.json", "launcher.jar", "cache", "modpack.cfg",
        "manifest.json", "minecraftinstance.json", ".curseclient", ".fabric", ".mixin.out",
        "jars", "logs", "versions", "assets", "libraries", "crash-reports", "nvidia", "amd",
        "screenshots", "natives", "native", "server-resource-packs", "downloads", "asm",
        "backups", "tcnodetracker", "customdisks", "data", "customskinloader/caches"
    )

    fun exportOptionList(root: File, instance: Instance): List<ExportOption> {
        val loader = instance.loader
        val raw = instance.version.lowercase(Locale.ROOT)
        val hasLoader = loader in listOf("Forge", "NeoForge", "Fabric", "Quilt", "LegacyFabric") ||
            listOf("-forge", "-fabric", "fabric-loader-", "-neoforge", "-quilt", "quilt-loader-")
                .any { raw.contains(it) }
        val mods = File(root, "mods").listFiles().orEmpty()
        val hasOptiFine = mods.any { it.name.contains("optifine", true) }
        return EXPORT_OPTIONS.filter { opt ->
            if (opt.hidden) return@filter false
            if (opt.requireModLoader && !hasLoader) return@filter false
            if (opt.requireOptiFine && !hasOptiFine) return@filter false
            if (opt.rules != null) return@filter true
            val dirs = opt.showRules.orEmpty().split("|")
            dirs.any { d ->
                val first = d.replace(Regex("[*?].*$"), "").split("/")[0]
                File(root, first).isDirectory
            }
        }
    }

    fun buildExportRules(options: ExportOptions, visible: List<ExportOption>): List<String> {
        val rules = ArrayList<String>()
        rules.add("")
        rules.add("# 修改下方的规则以控制需要导出的内容。")
        rules.add("# 以 ! 开头以反选。可以使用 *、?、[] 通配符。靠后的行覆盖靠前的。")
        rules.add("")
        for (opt in visible) {
            val checked = options.checked[opt.key] ?: opt.defaultChecked
            if (!checked || opt.rules == null) continue
            rules.add("# " + opt.title)
            rules.addAll(opt.rules.split("|"))
            rules.add("")
        }
        for (sub in options.subOptions) {
            val checked = options.checked[sub.key] ?: sub.defaultChecked
            if (!checked || sub.rules == null) continue
            rules.add("# " + sub.title)
            rules.addAll(sub.rules.split("|"))
            rules.add("")
        }
        rules.addAll(EXPORT_EXCLUDES)
        return options.rulesOverride?.toList() ?: rules
    }

    private val globCache = HashMap<String, Regex>()

    private fun globToRegex(glob: String): Regex = globCache.getOrPut(glob) {
        val out = StringBuilder()
        var i = 0
        while (i < glob.length) {
            when (val c = glob[i]) {
                '*' -> out.append(".*")
                '?' -> out.append(".")
                '[' -> {
                    val end = glob.indexOf(']', i + 1)
                    if (end > i) {
                        out.append(glob.substring(i, end + 1))
                        i = end
                    } else out.append("\\[")
                }
                else -> out.append(Regex.escape(c.toString()))
            }
            i++
        }
        Regex(out.toString())
    }

    private fun matchesRules(rules: List<String>, relativePath: String): Boolean {
        var keep = false
        val lower = relativePath.lowercase(Locale.ROOT)
        for (rule in rules) {
            val r = rule.trim().lowercase(Locale.ROOT)
            if (r.isEmpty() || r.startsWith("#")) continue
            val revert = r.startsWith("!")
            val body = if (revert) r.substring(1) else r
            val regex = globToRegex(body)
            val pattern = if (body.endsWith("/")) Regex(regex.pattern + ".*") else regex
            if (pattern.matches(lower)) keep = !revert
        }
        return keep
    }

    private fun collectExportFiles(root: File, rules: List<String>): List<String> {
        val skip = listOf("assets/", "versions/", "libraries/", "structureCacheV1/",
            ".fabric/", ".git/", "avatar-cache/", "cosmetic-cache/")
        val base = root.canonicalPath
        val out = ArrayList<String>()
        root.walkTopDown().maxDepth(20).forEach { file ->
            if (!file.isFile) return@forEach
            if (!file.canonicalPath.startsWith(base + File.separator)) return@forEach
            val rel = file.canonicalPath.removePrefix(base).trimStart(File.separatorChar)
                .replace(File.separatorChar, '/')
            if (skip.any { rel.startsWith(it) }) return@forEach
            val lower = rel.lowercase(Locale.ROOT)
            if (lower.endsWith(".log")) return@forEach
            if (lower.split('/').any { it in PACK_BLACK_LIST }) return@forEach
            if ("customskinloader/caches" in lower) return@forEach
            if (matchesRules(rules, rel)) out.add(rel)
        }
        return out.sorted()
    }

    fun humanSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L * 1024L -> String.format(Locale.ROOT, "%.2f GB", bytes / 1073741824f)
        bytes >= 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", bytes / 1048576f)
        bytes >= 1024L -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024f)
        else -> "$bytes B"
    }

    fun dirOf(instance: Instance, name: String): File =
        File(InstancePaths.dataDir(instance), name)

    fun listFiles(dir: File): List<File> =
        dir.listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase(Locale.ROOT) }.orEmpty()

    fun listDirs(dir: File): List<File> =
        dir.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name.lowercase(Locale.ROOT) }.orEmpty()

    private val sizeCache = object : LinkedHashMap<String, Long>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > 64
    }

    fun folderSize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        val key = "${dir.absolutePath}|${dir.lastModified()}"
        synchronized(sizeCache) { sizeCache[key]?.let { return it } }
        var total = 0L
        dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
        synchronized(sizeCache) { sizeCache[key] = total }
        return total
    }

    fun deleteInside(base: File, file: File): Boolean {
        val basePath = runCatching { base.canonicalPath }.getOrNull() ?: return false
        val path = runCatching { file.canonicalPath }.getOrNull() ?: return false
        if (path == basePath || !path.startsWith(basePath + File.separator)) return false
        return file.deleteRecursively()
    }

    fun rename(file: File, newName: String): Result<File> {
        val clean = newName.trim().replace(Regex("[\\/:*?\"<>|]"), "_")
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("名称不能为空"))
        val target = File(file.parentFile, clean)
        if (target.exists()) return Result.failure(IllegalArgumentException("同名文件已存在"))
        return if (file.renameTo(target)) Result.success(target)
        else Result.failure(IllegalStateException("重命名失败，文件可能被占用"))
    }

    fun copyInto(context: Context, uri: android.net.Uri, dir: File, rename: String? = null): Result<File> {
        return runCatching {
            dir.mkdirs()
            val original = SafImporter.displayName(context, uri).ifBlank { "import-${System.currentTimeMillis()}" }
            var target = File(dir, rename ?: original)
            var index = 2
            while (target.exists()) {
                val dot = original.lastIndexOf('.')
                val base = if (dot > 0) original.substring(0, dot) else original
                val ext = if (dot > 0) original.substring(dot) else ""
                target = File(dir, "$base ($index)$ext")
                index++
            }
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("无法读取所选文件")
            target
        }
    }

    fun unzipInto(zipFile: File, dir: File): Result<Int> = runCatching {
        dir.mkdirs()
        val basePath = dir.canonicalPath
        var count = 0
        ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/')
                if (name.isBlank() || name.contains("..") || name.startsWith("/")) {
                    zip.closeEntry()
                    continue
                }
                val target = File(dir, name)
                if (!target.canonicalPath.startsWith(basePath + File.separator) &&
                    target.canonicalPath != basePath
                ) {
                    zip.closeEntry()
                    continue
                }
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    FileOutputStream(target).use { output -> zip.copyTo(output) }
                    count++
                }
                zip.closeEntry()
            }
        }
        count
    }

    fun installWorldArchive(zipFile: File, savesDir: File, preferredName: String): File {
        savesDir.mkdirs()
        val temp = File(savesDir, ".tcl-world-${System.currentTimeMillis()}-${System.nanoTime() and 0xFFFF}")
        var target: File? = null
        try {
            val count = unzipInto(zipFile, temp).getOrThrow()
            if (count <= 0) throw IllegalStateException("压缩包内没有文件")
            val candidates = temp.walkTopDown()
                .maxDepth(12)
                .filter { it.isDirectory && hasWorldLevel(it) }
                .toList()
            if (candidates.isEmpty()) throw IllegalStateException("压缩包内没有找到有效的世界存档")
            val minDepth = candidates.minOf { it.absolutePath.count { c -> c == File.separatorChar } }
            val roots = candidates.filter { it.absolutePath.count { c -> c == File.separatorChar } == minDepth }
            if (roots.size > 1) throw IllegalStateException("压缩包内找到多个世界存档，无法确定安装哪一个")
            val root = roots.first()
            val folderName = sanitizeWorldName(preferredName.ifBlank { zipFile.nameWithoutExtension })
            target = uniqueWorldDir(savesDir, folderName)
            if (!root.renameTo(target)) {
                root.copyRecursively(target, overwrite = false)
            }
            if (!hasWorldLevel(target)) throw IllegalStateException("世界存档缺少 level.dat")
            return target
        } catch (e: Throwable) {
            target?.deleteRecursively()
            throw e
        } finally {
            temp.deleteRecursively()
        }
    }

    private fun hasWorldLevel(dir: File): Boolean =
        File(dir, "level.dat").isFile || File(dir, "special_level.dat").isFile

    private fun sanitizeWorldName(raw: String): String {
        var name = raw.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").trim()
        name = name.replace(Regex("[. ]+$"), "")
        if (name.isBlank()) name = "World"
        if (name.length > 80) name = name.substring(0, 80).trim()
        return name
    }

    private fun uniqueWorldDir(base: File, name: String): File {
        var target = File(base, name)
        var index = 2
        while (target.exists()) {
            target = File(base, "$name ($index)")
            index++
        }
        return target
    }

    fun zipFolder(dir: File, target: File): Boolean {
        return runCatching {
            target.parentFile?.mkdirs()
            val basePath = dir.canonicalPath
            ZipOutputStream(FileOutputStream(target).buffered()).use { zip ->
                dir.walkTopDown().forEach { file ->
                    val relative = file.canonicalPath.removePrefix(basePath).trimStart(File.separatorChar)
                    if (relative.isBlank()) return@forEach
                    if (file.isDirectory) {
                        zip.putNextEntry(java.util.zip.ZipEntry("$relative/"))
                        zip.closeEntry()
                    } else {
                        zip.putNextEntry(java.util.zip.ZipEntry(relative))
                        FileInputStream(file).use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
            target.isFile && target.length() > 0
        }.getOrDefault(false)
    }

    fun uniqueFile(dir: File, name: String): File {
        var target = File(dir, name)
        if (!target.exists()) return target
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var index = 2
        while (target.exists()) {
            target = File(dir, "$base ($index)$ext")
            index++
        }
        return target
    }

    fun shareFile(context: Context, file: File, mime: String = "*/*"): Boolean =
        InstanceFiles.share(context, file, mime)

    fun readOptions(instance: Instance): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()
        val file = File(InstancePaths.dataDir(instance), "options.txt")
        if (!file.isFile) return map
        runCatching {
            file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    if (line.isBlank() || line.startsWith("#")) return@forEach
                    val index = line.indexOf(':')
                    if (index <= 0) return@forEach
                    map[line.substring(0, index)] = line.substring(index + 1)
                }
            }
        }
        return map
    }

    fun writeOptions(instance: Instance, map: Map<String, String>): Boolean = runCatching {
        val file = File(InstancePaths.dataDir(instance), "options.txt")
        file.parentFile?.mkdirs()
        file.writeText(map.entries.joinToString("\n") { "${it.key}:${it.value}" } + "\n", Charsets.UTF_8)
        true
    }.getOrDefault(false)

    fun setOption(instance: Instance, key: String, value: String): Boolean {
        val map = readOptions(instance)
        map[key] = value
        return writeOptions(instance, map)
    }

    fun optionBool(map: Map<String, String>, key: String, fallback: Boolean): Boolean =
        when (map[key]?.lowercase(Locale.ROOT)) {
            "true" -> true
            "false" -> false
            else -> fallback
        }

    fun optionInt(map: Map<String, String>, key: String, fallback: Int): Int =
        map[key]?.toIntOrNull() ?: fallback

    fun resourcePackNames(instance: Instance): List<Pair<String, Boolean>> {
        val dir = dirOf(instance, "resourcepacks")
        val files = dir.listFiles()?.filter {
            it.isFile && (it.extension.equals("zip", true) || it.extension.equals("jar", true))
        }?.sortedBy { it.name.lowercase(Locale.ROOT) }.orEmpty()
        val dirs = listDirs(dir).filter { File(it, "pack.mcmeta").isFile || it.name != ".tcl_disabled" }
        val enabled = readPackList(readOptions(instance)["resourcePacks"].orEmpty())
        return (files.map { it.name } + dirs.map { it.name }).distinct().map { name ->
            name to enabled.any { it.equals("file/$name", true) || it.equals(name, true) }
        }
    }

    private fun readPackList(value: String): List<String> {
        if (value.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(value)
            (0 until array.length()).map { array.optString(it) }
        }.getOrElse {
            value.trim().removePrefix("[").removeSuffix("]")
                .split(',')
                .map { it.trim().trim('"') }
                .filter { it.isNotBlank() }
        }
    }

    fun setResourcePack(instance: Instance, name: String, enabled: Boolean): Boolean {
        val map = readOptions(instance)
        val list = readPackList(map["resourcePacks"].orEmpty()).toMutableList()
        val key = "file/$name"
        if (enabled) {
            if (list.none { it.equals(key, true) || it.equals(name, true) }) list.add(key)
        } else {
            list.removeAll { it.equals(key, true) || it.equals(name, true) }
        }
        map["resourcePacks"] = JSONArray(list).toString()
        if (!map.containsKey("incompatibleResourcePacks")) map["incompatibleResourcePacks"] = "[]"
        return writeOptions(instance, map)
    }

    fun resourcePackInfo(file: File): PackInfo {
        val name = file.name
        val fallback = PackInfo(name, "", 0)
        val text = runCatching {
            if (file.isDirectory) {
                File(file, "pack.mcmeta").takeIf { it.isFile }?.readText(Charsets.UTF_8)
            } else {
                ZipFile(file).use { zip ->
                    val entry = zip.getEntry("pack.mcmeta") ?: return@use null
                    zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
            }
        }.onFailure { AppLog.log("PackMeta", "读取 ${file.name} 失败: ${it.message}") }.getOrNull()
            ?: return fallback
        return runCatching {
            val json = JSONObject(text)
            val pack = json.optJSONObject("pack") ?: return@runCatching fallback
            PackInfo(
                name,
                textOf(pack.opt("description")),
                pack.optInt("pack_format", pack.optInt("format", 0))
            )
        }.getOrElse { fallback }
    }

    fun currentShader(instance: Instance): String {
        val value = readOptions(instance)["shaderPack"].orEmpty()
        return if (value.isBlank() || value.equals("OFF", true) || value.equals("(internal)", true)) "" else value
    }

    fun setShader(instance: Instance, name: String?): Boolean =
        setOption(instance, "shaderPack", name ?: "OFF")

    fun saveDirs(instance: Instance): List<File> =
        listDirs(dirOf(instance, "saves")).sortedByDescending { it.lastModified() }

    fun loadSaveEntry(save: File, computeSize: Boolean): SaveEntry {
        val data = runCatching { NbtIo.read(File(save, "level.dat")) }
            .onFailure { AppLog.log("Save", "读取 level.dat 失败 ${save.name}: ${it.message}") }
            .getOrNull()
            ?.let { (it["Data"] as? Nbt.Compound) ?: it }
        return SaveEntry(
            dir = save,
            levelName = data?.string("LevelName").orEmpty().ifBlank { save.name },
            version = (data?.compound("Version")?.string("Name").orEmpty()).ifBlank { "未知版本" },
            gameType = gameTypeName(data?.int("GameType") ?: -1),
            difficulty = difficultyName(data?.byte("Difficulty") ?: -1),
            hardcore = (data?.byte("Hardcore") ?: 0) == 1.toByte(),
            cheats = (data?.byte("allowCommands") ?: 0) == 1.toByte(),
            lastPlayed = data?.long("LastPlayed") ?: save.lastModified(),
            size = if (computeSize) folderSize(save) else 0L,
            icon = File(save, "icon.png").takeIf { it.isFile }
        )
    }

    fun saves(instance: Instance, computeSize: Boolean = true): List<SaveEntry> =
        saveDirs(instance).map { loadSaveEntry(it, computeSize) }

    private fun gameTypeName(value: Int): String = when (value) {
        0 -> "生存模式"
        1 -> "创造模式"
        2 -> "冒险模式"
        3 -> "旁观模式"
        else -> "未知"
    }

    private fun difficultyName(value: Byte): String = when (value.toInt()) {
        0 -> "和平"
        1 -> "简单"
        2 -> "普通"
        3 -> "困难"
        else -> "未知"
    }

    fun saveIcon(entry: SaveEntry): Bitmap? =
        entry.icon?.let { decodeSampledBitmap(it, 96) }

    fun decodeSampledBitmap(file: File, targetPx: Int): Bitmap? {
        if (!file.isFile) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) > targetPx || bounds.outHeight / (sample * 2) > targetPx) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, options)
        }.onFailure { AppLog.log("Image", "解码 ${file.name} 失败: ${it.message}") }.getOrNull()
    }

    fun datapacks(save: File): Pair<List<File>, List<File>> {
        val dir = File(save, "datapacks")
        val disabledDir = File(dir, ".tcl_disabled")
        val active = listFiles(dir).filter {
            it.extension.equals("zip", true) || it.isDirectory
        }
        val disabled = listFiles(disabledDir)
        return active to disabled
    }

    fun toggleDatapack(save: File, file: File, enabled: Boolean): Boolean = runCatching {
        val dir = File(save, "datapacks")
        val disabledDir = File(dir, ".tcl_disabled").apply { mkdirs() }
        val target = if (enabled) File(dir, file.name) else File(disabledDir, file.name)
        if (target.exists()) return false
        file.renameTo(target)
    }.getOrDefault(false)

    fun screenshots(instance: Instance): List<File> {
        val dir = dirOf(instance, "screenshots")
        return dir.listFiles()?.filter {
            it.isFile && it.extension.lowercase(Locale.ROOT) in setOf("png", "jpg", "jpeg", "webp")
        }?.sortedByDescending { it.lastModified() }.orEmpty()
    }

    fun schematics(instance: Instance): List<File> {
        val roots = listOf(
            dirOf(instance, "schematics"),
            dirOf(instance, "config/worldedit/schematics"),
            dirOf(instance, "config/litematica"),
            dirOf(instance, "schematic")
        )
        return roots.flatMap { root ->
            root.listFiles()?.filter {
                it.isFile && it.extension.lowercase(Locale.ROOT) in setOf("schematic", "schem", "nbt", "litematic")
            }?.toList().orEmpty()
        }.distinctBy { it.absolutePath }.sortedByDescending { it.lastModified() }
    }

    fun nestedJars(instance: Instance): List<NestedJar> {
        val result = ArrayList<NestedJar>()
        listFiles(dirOf(instance, "mods")).forEach { jar ->
            if (!jar.extension.equals("jar", true)) return@forEach
            runCatching {
                ZipFile(jar).use { zip ->
                    zip.entries().asSequence().forEach { entry ->
                        if (!entry.isDirectory && entry.name.endsWith(".jar", true)) {
                            result.add(NestedJar(jar, entry.name, entry.size))
                        }
                    }
                }
            }.onFailure { AppLog.log("NestedJar", "扫描 ${jar.name} 失败: ${it.message}") }
        }
        return result.sortedWith(compareBy({ it.outer.name.lowercase(Locale.ROOT) }, { it.path }))
    }

    fun extractNestedJar(item: NestedJar, dir: File): Result<File> = runCatching {
        dir.mkdirs()
        val target = uniqueFile(dir, File(item.path).name)
        ZipFile(item.outer).use { zip ->
            val entry = zip.getEntry(item.path) ?: throw IllegalStateException("条目不存在")
            zip.getInputStream(entry).use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            }
        }
        target
    }

    fun writeNestedZip(items: List<NestedJar>, output: java.io.OutputStream): Result<Int> = runCatching {
        val maxEntry = 256L * 1024 * 1024
        val maxTotal = 2L * 1024 * 1024 * 1024
        var total = 0L
        var count = 0
        val used = HashSet<String>()
        ZipOutputStream(java.io.BufferedOutputStream(output)).use { zip ->
            for (item in items) {
                val outerBase = item.outer.name.substringBeforeLast('.')
                    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                val innerName = java.io.File(item.path).name
                    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                if (innerName.isBlank()) continue
                var entryName = "$outerBase/$innerName"
                var seq = 1
                while (!used.add(entryName)) {
                    val dot = innerName.lastIndexOf('.')
                    val stem = if (dot > 0) innerName.substring(0, dot) else innerName
                    val suffix = if (dot > 0) innerName.substring(dot) else ""
                    entryName = "$outerBase/${stem}_${seq++}$suffix"
                }
                ZipFile(item.outer).use { src ->
                    val entry = src.getEntry(item.path) ?: return@use
                    if (entry.isDirectory || entry.size > maxEntry) return@use
                    zip.putNextEntry(java.util.zip.ZipEntry(entryName))
                    val input = src.getInputStream(entry)
                    try {
                        val buf = ByteArray(16384)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            total += n
                            if (total > maxTotal) throw java.io.IOException("内嵌依赖总大小超限")
                            zip.write(buf, 0, n)
                        }
                        count++
                    } finally {
                        input.close()
                        zip.closeEntry()
                    }
                }
            }
        }
        count
    }

    fun servers(instance: Instance): List<ServerEntry> {
        val file = File(InstancePaths.dataDir(instance), "servers.dat")
        val root = runCatching { NbtIo.read(file) }
            .onFailure { AppLog.log("Servers", "读取 servers.dat 失败: ${it.message}") }
            .getOrNull() ?: return emptyList()
        val list = root.list("servers") ?: return emptyList()
        return list.mapNotNull { tag ->
            val compound = tag as? Nbt.Compound ?: return@mapNotNull null
            val name = compound.string("name").ifBlank { compound.string("ip") }
            val ip = compound.string("ip")
            if (ip.isBlank()) null else ServerEntry(name, ip, compound.byteArray("icon"))
        }
    }

    fun writeServers(instance: Instance, servers: List<ServerEntry>): Boolean = runCatching {
        val root = Nbt.Compound(linkedMapOf())
        val list = servers.map { server ->
            val map = linkedMapOf<String, Nbt>(
                "name" to Nbt.StringTag(server.name),
                "ip" to Nbt.StringTag(server.address)
            )
            if (server.icon != null && server.icon.isNotEmpty()) {
                map["icon"] = Nbt.ByteArrayTag(server.icon)
            }
            Nbt.Compound(map)
        }
        root.map["servers"] = Nbt.ListTag(10, list)
        NbtIo.write(root, File(InstancePaths.dataDir(instance), "servers.dat"))
        true
    }.getOrDefault(false)

    fun splitAddress(address: String): Pair<String, Int> {
        val clean = address.trim()
        if (clean.startsWith("[")) {
            val end = clean.indexOf(']')
            if (end > 0) {
                val host = clean.substring(1, end)
                val port = clean.substring(end + 1).removePrefix(":").toIntOrNull() ?: 25565
                return host to port
            }
        }
        val parts = clean.split(':')
        if (parts.size >= 2) {
            val port = parts.last().toIntOrNull()
            if (port != null) return parts.dropLast(1).joinToString(":") to port
        }
        return clean to 25565
    }

    fun ping(address: String): ServerStatus {
        val (host, port) = splitAddress(address)
        if (host.isBlank()) return ServerStatus(false, error = "地址为空")
        return runCatching {
            val started = System.currentTimeMillis()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), 4000)
                socket.soTimeout = 5000
                val output = DataOutputStream(socket.getOutputStream())
                val input = DataInputStream(socket.getInputStream())
                val hostBytes = host.toByteArray(Charsets.UTF_8)
                val handshake = java.io.ByteArrayOutputStream()
                val handshakeData = DataOutputStream(handshake)
                handshakeData.writeByte(0x00)
                writeVarInt(handshakeData, 47)
                writeVarInt(handshakeData, hostBytes.size)
                handshakeData.write(hostBytes)
                handshakeData.writeShort(port)
                writeVarInt(handshakeData, 1)
                writeVarInt(output, handshake.size())
                output.write(handshake.toByteArray())
                output.writeByte(0x01)
                output.writeByte(0x00)
                output.flush()
                val length = readVarInt(input)
                if (length <= 0 || length > 2 * 1024 * 1024) throw IllegalStateException("响应无效")
                val packetId = readVarInt(input)
                if (packetId != 0) throw IllegalStateException("响应类型无效")
                val jsonLength = readVarInt(input)
                if (jsonLength <= 0 || jsonLength > 2 * 1024 * 1024) throw IllegalStateException("响应过长")
                val bytes = ByteArray(jsonLength)
                input.readFully(bytes)
                val json = JSONObject(String(bytes, Charsets.UTF_8))
                val version = json.optJSONObject("version")?.optString("name").orEmpty()
                val players = json.optJSONObject("players")
                ServerStatus(
                    online = true,
                    latency = (System.currentTimeMillis() - started).toInt(),
                    version = version,
                    players = players?.optInt("online") ?: 0,
                    maxPlayers = players?.optInt("max") ?: 0,
                    motd = textOf(json.opt("description")).ifBlank { "Minecraft 服务器" }
                )
            }
        }.getOrElse {
            ServerStatus(false, error = it.message ?: "无法连接")
        }
    }

    private fun writeVarInt(output: DataOutputStream, value: Int) {
        var v = value
        while (true) {
            if (v and 0x7F.inv() == 0) {
                output.writeByte(v)
                return
            }
            output.writeByte(v and 0x7F or 0x80)
            v = v ushr 7
        }
    }

    private fun readVarInt(input: DataInputStream): Int {
        var result = 0
        var shift = 0
        while (true) {
            val b = input.readUnsignedByte()
            result = result or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            if (shift > 35) throw IllegalStateException("VarInt 过长")
        }
    }


    fun packManifest(instance: Instance): PackManifest? {
        val base = InstancePaths.dataDir(instance)
        val candidate = base.listFiles()?.filter {
            it.isFile && (it.extension.equals("mrpack", true) || it.extension.equals("zip", true))
        }?.sortedByDescending { it.lastModified() }?.firstOrNull() ?: return null
        return runCatching {
            ZipFile(candidate).use { zip ->
                val modrinth = zip.getEntry("modrinth.index.json")
                if (modrinth != null) {
                    val json = JSONObject(zip.getInputStream(modrinth).bufferedReader(Charsets.UTF_8).readText())
                    val deps = json.optJSONObject("dependencies") ?: JSONObject()
                    val loader = when {
                        deps.has("fabric-loader") -> "Fabric ${deps.optString("fabric-loader")}"
                        deps.has("quilt-loader") -> "Quilt ${deps.optString("quilt-loader")}"
                        deps.has("neoforge") -> "NeoForge ${deps.optString("neoforge")}"
                        deps.has("forge") -> "Forge ${deps.optString("forge")}"
                        else -> "原版"
                    }
                    val files = json.optJSONArray("files") ?: JSONArray()
                    val entries = ArrayList<PackEntry>()
                    for (i in 0 until files.length()) {
                        val file = files.optJSONObject(i) ?: continue
                        val path = file.optString("path")
                        if (path.isBlank()) continue
                        val env = file.optJSONObject("env")
                        if (env?.optString("client") == "unsupported") continue
                        val downloads = file.optJSONArray("downloads") ?: JSONArray()
                        val url = downloads.optString(0)
                        val target = File(base, path)
                        entries.add(
                            PackEntry(
                                name = File(path).name,
                                path = path,
                                url = url,
                                required = true,
                                size = file.optLong("fileSize"),
                                present = target.isFile && target.length() > 0,
                                detail = if (url.isBlank()) "无下载地址" else "Modrinth CDN"
                            )
                        )
                    }
                    PackManifest(
                        candidate,
                        "Modrinth",
                        json.optString("name").ifBlank { instance.name },
                        json.optString("versionId"),
                        deps.optString("minecraft"),
                        loader,
                        entries
                    )
                } else {
                    val manifest = zip.getEntry("manifest.json")
                    if (manifest != null) {
                        val json = JSONObject(zip.getInputStream(manifest).bufferedReader(Charsets.UTF_8).readText())
                        val minecraft = json.optJSONObject("minecraft") ?: JSONObject()
                        val modLoaders = minecraft.optJSONArray("modLoaders") ?: JSONArray()
                        val loaderText = (0 until modLoaders.length()).mapNotNull {
                            modLoaders.optJSONObject(it)?.optString("id")
                        }.firstOrNull().orEmpty()
                        val files = json.optJSONArray("files") ?: JSONArray()
                        val entries = ArrayList<PackEntry>()
                        for (i in 0 until files.length()) {
                            val file = files.optJSONObject(i) ?: continue
                            val project = file.optInt("projectID")
                            val fileId = file.optInt("fileID")
                            entries.add(
                                PackEntry(
                                    name = "CurseForge 项目 #$project",
                                    path = "fileID:$fileId",
                                    url = "",
                                    required = file.optBoolean("required", true),
                                    size = 0L,
                                    present = false,
                                    detail = "文件 #$fileId · 需在 CurseForge 下载"
                                )
                            )
                        }
                        PackManifest(
                            candidate,
                            "CurseForge",
                            json.optString("name").ifBlank { instance.name },
                            json.optString("version"),
                            minecraft.optString("version"),
                            loaderText,
                            entries
                        )
                    } else {
                        parseOtherPack(candidate, zip, base, instance)
                    }
                }
            }
        }.onFailure { AppLog.log("PackManifest", "解析 ${candidate.name} 失败: ${it.message}") }.getOrNull()
    }

    private fun entryText(zip: ZipFile, name: String): String? {
        val entry = zip.getEntry(name) ?: return null
        return runCatching {
            zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull()
    }

    private fun archiveEntries(zip: ZipFile, base: File): List<PackEntry> {
        val prefixes = listOf("overrides/", ".minecraft/", "minecraft/", "client-overrides/", "server-overrides/")
        val roots = listOf("mods/", "config/", "defaultconfigs/", "resourcepacks/", "shaderpacks/", "saves/", "datapacks/", "scripts/", "libraries/")
        val result = ArrayList<PackEntry>()
        for (entry in zip.entries()) {
            if (entry.isDirectory) continue
            var path = entry.name.replace('\\', '/')
            val prefix = prefixes.firstOrNull { path.startsWith(it, true) }
            if (prefix != null) path = path.substring(prefix.length)
            if (path.isBlank() || path.contains("../")) continue
            val interesting = roots.any { path.startsWith(it, true) } || path.endsWith(".jar", true)
            if (!interesting) continue
            val target = File(base, path)
            result.add(
                PackEntry(
                    name = File(path).name,
                    path = path,
                    url = "",
                    required = true,
                    size = entry.size.coerceAtLeast(0L),
                    present = target.isFile && target.length() > 0,
                    detail = "整合包内置文件"
                )
            )
            if (result.size >= 800) break
        }
        return result
    }

    private fun parseOtherPack(
        candidate: File,
        zip: ZipFile,
        base: File,
        instance: Instance
    ): PackManifest? {
        val instanceJson = entryText(zip, "mmc-pack.json")
        if (instanceJson != null) {
            val json = runCatching { JSONObject(instanceJson) }.getOrNull()
            val components = json?.optJSONArray("components") ?: JSONArray()
            var minecraft = ""
            var loader = ""
            for (i in 0 until components.length()) {
                val item = components.optJSONObject(i) ?: continue
                val uid = item.optString("uid")
                val version = item.optString("version")
                when {
                    uid == "net.minecraft" -> minecraft = version
                    uid.contains("fabric-loader") -> loader = "Fabric $version"
                    uid.contains("quilt-loader") -> loader = "Quilt $version"
                    uid.contains("neoforge") -> loader = "NeoForge $version"
                    uid.contains("forge") -> loader = "Forge $version"
                }
            }
            val name = entryText(zip, "instance.cfg")
                ?.lineSequence()
                ?.firstOrNull { it.startsWith("name=") }
                ?.substringAfter("name=")
                ?.trim()
                .orEmpty()
            return PackManifest(
                candidate, "实例包", name.ifBlank { instance.name }, "", minecraft, loader.ifBlank { "原版" },
                archiveEntries(zip, base)
            )
        }
        val standard = entryText(zip, "modpack.json")
        if (standard != null) {
            val json = runCatching { JSONObject(standard) }.getOrNull()
            return PackManifest(
                candidate,
                "标准整合包",
                json?.optString("name").orEmpty().ifBlank { instance.name },
                json?.optString("version").orEmpty(),
                json?.optString("gameVersion").orEmpty().ifBlank { json?.optString("minecraft").orEmpty() },
                json?.optString("loader").orEmpty().ifBlank { "原版" },
                archiveEntries(zip, base)
            )
        }
        val mcbbs = entryText(zip, "mcbbs.packmeta")
        if (mcbbs != null) {
            val json = runCatching { JSONObject(mcbbs) }.getOrNull()
            val addons = json?.optJSONArray("addons") ?: JSONArray()
            val entries = ArrayList<PackEntry>()
            for (i in 0 until addons.length()) {
                val addon = addons.optJSONObject(i) ?: continue
                entries.add(
                    PackEntry(
                        name = addon.optString("id").ifBlank { "MCBBS 条目 #$i" },
                        path = "mcbbs:${addon.optString("id")}",
                        url = "",
                        required = true,
                        size = 0L,
                        present = false,
                        detail = "MCBBS 联机/资源条目 ${addon.optString("version")}".trim()
                    )
                )
            }
            return PackManifest(
                candidate,
                "MCBBS",
                json?.optString("name").orEmpty().ifBlank { instance.name },
                json?.optString("version").orEmpty(),
                json?.optString("gameVersion").orEmpty(),
                json?.optString("loader").orEmpty().ifBlank { "原版" },
                if (entries.isNotEmpty()) entries else archiveEntries(zip, base)
            )
        }
        if (zip.getEntry("server.properties") != null || zip.getEntry("eula.txt") != null) {
            val properties = entryText(zip, "server.properties").orEmpty()
            val levelName = properties.lineSequence()
                .firstOrNull { it.startsWith("level-name=") }
                ?.substringAfter("level-name=")
                ?.trim()
                .orEmpty()
            val loader = when {
                zip.getEntry("fabric-server-launch.jar") != null -> "Fabric 服务端"
                zip.entries().asSequence().any { it.name.startsWith("libraries/net/neoforged/") } -> "NeoForge 服务端"
                zip.entries().asSequence().any { it.name.startsWith("libraries/net/minecraftforge/") } -> "Forge 服务端"
                else -> "原版服务端"
            }
            return PackManifest(
                candidate,
                "Server",
                if (levelName.isBlank()) instance.name else levelName,
                "",
                "",
                loader,
                archiveEntries(zip, base)
            )
        }
        return null
    }

    suspend fun downloadMissing(
        manifest: PackManifest,
        instance: Instance,
        onProgress: (String) -> Unit
    ): Pair<Int, Int> {
        var done = 0
        var failed = 0
        val base = InstancePaths.dataDir(instance)
        for (entry in manifest.entries) {
            if (entry.present || entry.url.isBlank()) continue
            onProgress("下载 ${entry.name}")
            runCatching {
                val target = File(base, entry.path)
                ModrinthService.downloadFile(entry.url, target)
                done++
            }.onFailure { failed++ }
        }
        return done to failed
    }


    fun logFiles(instance: Instance): List<File> {
        val dir = dirOf(instance, "logs")
        val crashDir = dirOf(instance, "crash-reports")
        val logs = dir.listFiles()?.filter { it.isFile && it.extension.equals("log", true) }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
        val crashes = crashDir.listFiles()?.filter { it.isFile && it.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
        return crashes + logs
    }

    fun readLog(file: File, maxBytes: Int = 512 * 1024): List<String> {
        if (!file.isFile) return emptyList()
        return runCatching {
            val size = file.length()
            val from = (size - maxBytes).coerceAtLeast(0)
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(from)
                val data = ByteArray((size - from).toInt())
                raf.readFully(data)
                String(data, Charsets.UTF_8).split(Regex("\\r?\\n"))
            }
        }.onFailure { AppLog.log("Log", "读取 ${file.name} 失败: ${it.message}") }.getOrDefault(emptyList())
    }

    fun filterLog(lines: List<String>, level: String, query: String): List<String> {
        val q = query.trim()
        return if (level == "全部" && q.isEmpty()) lines else lines.filter { line ->
            (level == "全部" || line.contains(level, true)) &&
                (q.isEmpty() || line.contains(q, true))
        }
    }

    fun analyzeCrash(instance: Instance): CrashResult {
        val lines = ArrayList<String>()
        val crashDir = dirOf(instance, "crash-reports")
        crashDir.listFiles()?.filter { it.isFile }?.maxByOrNull { it.lastModified() }?.let {
            lines.addAll(readLog(it, 512 * 1024))
        }
        readLog(File(dirOf(instance, "logs"), "latest.log"), 512 * 1024).let { lines.addAll(it) }
        return analyzeLines(lines)
    }

    private val CRASH_RULES = listOf(
        Triple("OutOfMemoryError", "内存不足", "在实例设置里调高最大内存，并检查是否安装了过多大型 Mod。"),
        Triple("Java heap space", "内存不足", "调高最大内存，或减少同时加载的 Mod / 光影。"),
        Triple("UnsupportedClassVersionError", "Java 版本不匹配", "这个版本需要更高版本的 Java；到 设置 → 运行环境 重新选择运行时。"),
        Triple("requires Java", "Java 版本不匹配", "按崩溃提示的版本要求更换 Java。"),
        Triple("Missing or unsupported mandatory dependencies", "缺少前置 Mod", "按日志列出的 modid 补齐前置 Mod，或换用兼容版本。"),
        Triple("Mod resolution failed", "Mod 依赖解析失败", "检查缺失依赖、重复 Mod 与版本冲突。"),
        Triple("Duplicate mods", "Mod 重复", "同一个 Mod 放了多个版本，删掉多余的 jar。"),
        Triple("Mixin apply failed", "Mixin 注入失败", "常见于 Mod 与游戏版本不匹配，逐一停用最近添加的 Mod。"),
        Triple("MixinApplyError", "Mixin 注入失败", "常见于 Mod 与游戏版本不匹配，逐一停用最近添加的 Mod。"),
        Triple("java.lang.ClassNotFoundException", "缺少类 / 依赖", "确认 Forge / Fabric 等加载器安装完整，必要时修复游戏文件。"),
        Triple("NoSuchMethodError", "Mod 与游戏版本不匹配", "把 Mod 换成对应游戏版本的版本。"),
        Triple("GLFW error", "图形环境异常", "更新显卡驱动；尝试切换渲染器。"),
        Triple("Pixel format not accelerated", "显卡驱动不支持 OpenGL", "切换 MobileGlues / GL4ES 渲染器。"),
        Triple("Failed to create window", "无法创建游戏窗口", "检查渲染器与系统图形环境。"),
        Triple("AccessDeniedException", "文件被占用或无权限", "关闭占用文件的程序后重试。"),
        Triple("The game crashed whilst", "游戏崩溃", "结合下方错误行定位；也可以在「诊断」里查看完整堆栈。"),
        Triple("Exception in thread \"main\"", "主线程异常", "查看紧随其后的 Caused by 行。"),
        Triple("Could not find or load main class", "主类缺失", "版本文件不完整，重新下载该版本。"),
        Triple("java.lang.NoClassDefFoundError", "缺少类 / 依赖", "确认加载器安装完整，必要时重新下载版本。"),
        Triple("Failed to download", "下载失败", "检查网络或切换下载源后重试。"),
        Triple("java.net.UnknownHostException", "网络不可用", "检查网络连接、代理与 DNS 设置。"),
        Triple("java.net.ConnectException", "连接被拒绝", "检查代理设置与防火墙。"),
        Triple("Incompatible mod set", "Mod 组合不兼容", "按日志列出的冲突 Mod 逐个停用排查。")
    )

    fun analyzeLines(lines: List<String>): CrashResult {
        val hits = ArrayList<CrashHit>()
        CRASH_RULES.forEach { (needle, cause, advice) ->
            val hit = lines.firstOrNull { it.contains(needle, true) }
            if (hit != null) hits.add(CrashHit(cause, advice, hit.trim()))
        }
        val fallback = ArrayList<String>()
        lines.forEach { line ->
            val low = line.lowercase(Locale.ROOT)
            if (fallback.size < 6 && (low.contains("error") || low.contains("exception") ||
                    low.contains("fatal") || low.contains("crash") || low.contains("/error"))
            ) {
                fallback.add(line.trim())
            }
        }
        return CrashResult(hits, fallback)
    }

    // Matches desktop CrashAnalyzer.describe: causes with advice first, then
    // the raw evidence lines, with a fallback section when nothing matched.
    fun describeCrash(result: CrashResult): String = buildString {
        if (result.hits.isEmpty()) {
            appendLine(Lang.translate("没有匹配到已知的崩溃特征。"))
            appendLine()
            if (result.fallback.isEmpty()) {
                appendLine(Lang.translate("这份日志里也没有错误级别的行。"))
            } else {
                appendLine(Lang.translate("最近的错误行："))
                result.fallback.forEach { appendLine("    $it") }
            }
        } else {
            appendLine(Lang.translate("可能的原因与建议："))
            result.hits.forEach { hit ->
                appendLine("· ${Lang.translate(hit.cause)}：${Lang.translate(hit.advice)}")
            }
            appendLine()
            appendLine(Lang.translate("证据（日志原文）："))
            result.hits.forEach { appendLine("    ${it.evidence}") }
        }
    }.trim()


    private const val MOD_META_MAX_BYTES = 2L * 1024 * 1024
    private const val MOD_ICON_MAX_BYTES = 8L * 1024 * 1024
    private const val MOD_SCAN_MAX_ENTRIES = 20000

    private fun readZipTextCapped(zip: ZipFile, entry: java.util.zip.ZipEntry?): String {
        if (entry == null || entry.isDirectory) return ""
        if (entry.size > MOD_META_MAX_BYTES) return ""
        return try {
            zip.getInputStream(entry).use { input ->
                val buf = java.io.ByteArrayOutputStream()
                val tmp = ByteArray(8192)
                var total = 0L
                while (true) {
                    val n = input.read(tmp)
                    if (n <= 0) break
                    total += n
                    if (total > MOD_META_MAX_BYTES) return ""
                    buf.write(tmp, 0, n)
                }
                buf.toString(Charsets.UTF_8.name())
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun readZipBytesCapped(zip: ZipFile, entry: java.util.zip.ZipEntry): ByteArray? {
        if (entry.isDirectory || entry.size > MOD_ICON_MAX_BYTES) return null
        return try {
            zip.getInputStream(entry).use { input ->
                val buf = java.io.ByteArrayOutputStream()
                val tmp = ByteArray(8192)
                var total = 0L
                while (true) {
                    val n = input.read(tmp)
                    if (n <= 0) break
                    total += n
                    if (total > MOD_ICON_MAX_BYTES) return null
                    buf.write(tmp, 0, n)
                }
                buf.toByteArray()
            }
        } catch (_: Exception) {
            null
        }
    }

    private val modMetaCache = object : LinkedHashMap<String, ModMeta?>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ModMeta?>?): Boolean = size > 128
    }

    fun modMeta(file: File): ModMeta? {
        if (!file.isFile) return null
        val key = "${file.absolutePath}|${file.lastModified()}|${file.length()}"
        synchronized(modMetaCache) { modMetaCache[key]?.let { return it } }
        val result = runCatching {
            ZipFile(file).use { zip ->
                val fabricText = readZipTextCapped(zip, zip.getEntry("fabric.mod.json"))
                if (fabricText.isNotEmpty()) {
                    val json = JSONObject(fabricText)
                    val authors = json.opt("authors")?.let { textOfAuthors(it) }.orEmpty()
                    return@use ModMeta(
                        json.optString("name").ifBlank { json.optString("id") },
                        json.optString("version"),
                        authors,
                        "Fabric"
                    )
                }
                val quiltText = readZipTextCapped(zip, zip.getEntry("quilt.mod.json"))
                if (quiltText.isNotEmpty()) {
                    val json = JSONObject(quiltText)
                    val meta = json.optJSONObject("quilt_loader")?.optJSONObject("metadata") ?: JSONObject()
                    val authors = meta.opt("contributors")?.let { textOfAuthors(it) }.orEmpty()
                    return@use ModMeta(
                        meta.optString("name").ifBlank { json.optJSONObject("quilt_loader")?.optString("id").orEmpty() },
                        json.optJSONObject("quilt_loader")?.optString("version").orEmpty(),
                        authors,
                        "Quilt"
                    )
                }
                listOf("META-INF/neoforge.mods.toml", "META-INF/mods.toml").forEach { name ->
                    val text = readZipTextCapped(zip, zip.getEntry(name))
                    if (text.isNotEmpty()) {
                        val loader = if (name.contains("neoforge")) "NeoForge" else "Forge"
                        return@use ModMeta(
                            readToml(text, "displayName").ifBlank { readToml(text, "modId") },
                            readToml(text, "version"),
                            readToml(text, "authors").ifBlank { readToml(text, "authorList") },
                            loader
                        )
                    }
                }
                val manifest = readZipTextCapped(zip, zip.getEntry("META-INF/MANIFEST.MF"))
                if (manifest.isNotEmpty()) {
                    val title = manifest.lineSequence().firstOrNull { it.startsWith("Implementation-Title:", true) }
                        ?.substringAfter(':')?.trim().orEmpty()
                    val version = manifest.lineSequence().firstOrNull { it.startsWith("Implementation-Version:", true) }
                        ?.substringAfter(':')?.trim().orEmpty()
                    if (title.isNotBlank()) return@use ModMeta(title, version, "", "Jar")
                }
                val mcmod = readZipTextCapped(zip, zip.getEntry("mcmod.info"))
                if (mcmod.isNotEmpty()) {
                    val first = runCatching { JSONObject(mcmod).optJSONArray("modList")?.optJSONObject(0) }.getOrNull()
                    if (first != null) {
                        return@use ModMeta(
                            first.optString("name"), first.optString("version"), "", "Forge"
                        )
                    }
                }
                null
            }
        }.onFailure { AppLog.log("ModMeta", "解析 ${file.name} 失败: ${it.message}") }.getOrNull()
        synchronized(modMetaCache) { modMetaCache[key] = result }
        return result
    }

    private val localModNameCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun localModName(file: File): String {
        if (!file.isFile) return ""
        val key = "${file.absolutePath}|${file.lastModified()}|${file.length()}"
        localModNameCache[key]?.let { return it }
        val found = runCatching {
            ZipFile(file).use { zip ->
                var name = ""
                val fabricText = readZipTextCapped(zip, zip.getEntry("fabric.mod.json"))
                if (fabricText.isNotEmpty()) {
                    Regex("\"name\"\\s*:\\s*\"([^\"]+)\"").find(fabricText)?.let { name = it.groupValues[1] }
                }
                if (name.isEmpty()) {
                    val tomlEntry = zip.getEntry("META-INF/mods.toml") ?: zip.getEntry("META-INF/neoforge.mods.toml")
                    val tomlText = readZipTextCapped(zip, tomlEntry)
                    if (tomlText.isNotEmpty()) {
                        Regex("(?m)^\\s*displayName\\s*=\\s*\"([^\"]+)\"").find(tomlText)
                            ?.let { name = it.groupValues[1] }
                    }
                }
                if (name.isEmpty()) {
                    val oldText = readZipTextCapped(zip, zip.getEntry("mcmod.info"))
                    if (oldText.isNotEmpty()) {
                        Regex("\"name\"\\s*:\\s*\"([^\"]+)\"").find(oldText)?.let { name = it.groupValues[1] }
                    }
                }
                name
            }
        }.onFailure { AppLog.log("ModLocalName", "读取 ${file.name} 名称失败: ${it.message}") }.getOrDefault("")
        if (localModNameCache.size >= 2000) localModNameCache.clear()
        localModNameCache[key] = found
        return found
    }

    fun modDetailMeta(file: File): ModDetailMeta? {
        if (!file.isFile) return null
        return runCatching {
            ZipFile(file).use { zip ->
                val mcmodText = readZipTextCapped(zip, zip.getEntry("mcmod.info"))
                if (mcmodText.isNotEmpty()) {
                    val root = runCatching { JSONObject(mcmodText) }.getOrNull()
                    val first = root?.optJSONArray("modList")?.optJSONObject(0)
                    if (first != null) {
                        return@use ModDetailMeta(
                            first.optString("name"),
                            first.optString("version"),
                            first.optString("description")
                        )
                    } else if (root != null && root.optString("name").isNotBlank()) {
                        return@use ModDetailMeta(
                            root.optString("name"), root.optString("version"), root.optString("description")
                        )
                    }
                }
                val fabricText = readZipTextCapped(zip, zip.getEntry("fabric.mod.json"))
                if (fabricText.isNotEmpty()) {
                    val obj = JSONObject(fabricText)
                    return@use ModDetailMeta(
                        obj.optString("name").ifBlank { obj.optString("id") },
                        obj.optString("version"),
                        obj.optString("description")
                    )
                }
                null
            }
        }.onFailure { AppLog.log("ModDetail", "读取 ${file.name} 元信息失败: ${it.message}") }.getOrNull()
    }

    private val modIconCache = object : LinkedHashMap<String, Bitmap?>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap?>?): Boolean = size > 32
    }

    fun modIconBitmap(file: File): Bitmap? {
        if (!file.isFile) return null
        val key = "${file.absolutePath}|${file.lastModified()}|${file.length()}"
        synchronized(modIconCache) { if (modIconCache.containsKey(key)) return modIconCache[key] }
        val image = runCatching {
            ZipFile(file).use { zip ->
                var path = ""
                val fabricText = readZipTextCapped(zip, zip.getEntry("fabric.mod.json"))
                if (path.isEmpty() && fabricText.isNotEmpty()) {
                    Regex("\"icon\"\\s*:\\s*\"([^\"]+)\"").find(fabricText)?.let { path = it.groupValues[1] }
                    if (path.isEmpty()) {
                        Regex("\"icon\"\\s*:\\s*\\{([^}]*)\\}").find(fabricText)?.let { obj ->
                            Regex("\"[^\"]+\"\\s*:\\s*\"([^\"]+)\"").find(obj.groupValues[1])
                                ?.let { path = it.groupValues[1] }
                        }
                    }
                }
                val quiltText = readZipTextCapped(zip, zip.getEntry("quilt.mod.json"))
                if (path.isEmpty() && quiltText.isNotEmpty()) {
                    Regex("\"icon\"\\s*:\\s*\"([^\"]+)\"").find(quiltText)?.let { path = it.groupValues[1] }
                }
                for (name in listOf("META-INF/neoforge.mods.toml", "META-INF/mods.toml")) {
                    if (path.isNotEmpty()) break
                    val text = readZipTextCapped(zip, zip.getEntry(name))
                    if (text.isNotEmpty()) {
                        Regex("(?m)^\\s*logoFile\\s*=\\s*[\"']([^\"']+)[\"']").find(text)
                            ?.let { path = it.groupValues[1] }
                    }
                }
                if (path.isEmpty()) {
                    val mcmod = readZipTextCapped(zip, zip.getEntry("mcmod.info"))
                    if (mcmod.isNotEmpty()) {
                        Regex("\"logoFile\"\\s*:\\s*\"([^\"]+)\"").find(mcmod)?.let { path = it.groupValues[1] }
                    }
                }
                val litemod = readZipTextCapped(zip, zip.getEntry("litemod.json"))
                if (path.isEmpty() && litemod.isNotEmpty()) {
                    Regex("\"icon\"\\s*:\\s*\"([^\"]+)\"").find(litemod)?.let { path = it.groupValues[1] }
                }

                fun findByPath(raw: String): java.util.zip.ZipEntry? {
                    var clean = raw.trim().replace('\\', '/')
                    if (clean.startsWith("http://") || clean.startsWith("https://") || clean.startsWith("data:")) return null
                    while (clean.startsWith("./")) clean = clean.substring(2)
                    while (clean.startsWith("/")) clean = clean.substring(1)
                    if (clean.isEmpty() || clean.contains("..")) return null
                    zip.getEntry(clean)?.let { return it }
                    val lower = clean.lowercase(Locale.ROOT)
                    var count = 0
                    val it = zip.entries()
                    while (it.hasMoreElements() && count++ < MOD_SCAN_MAX_ENTRIES) {
                        val entry = it.nextElement()
                        if (entry.name.replace('\\', '/').lowercase(Locale.ROOT) == lower) return entry
                    }
                    return null
                }

                var found: java.util.zip.ZipEntry? = if (path.isNotEmpty()) findByPath(path) else null
                if (found == null) {
                    for (rootName in listOf("logo.png", "icon.png", "logo.jpg", "icon.jpg", "logo.jpeg", "icon.jpeg")) {
                        found = zip.getEntry(rootName)
                        if (found != null) break
                    }
                }
                if (found == null) {
                    var bestDepth = Int.MAX_VALUE
                    var count = 0
                    val it = zip.entries()
                    while (it.hasMoreElements() && count++ < MOD_SCAN_MAX_ENTRIES) {
                        val entry = it.nextElement()
                        if (entry.isDirectory) continue
                        var name = entry.name.replace('\\', '/').lowercase(Locale.ROOT)
                        while (name.startsWith("./")) name = name.substring(2)
                        if (!name.endsWith("/logo.png") && !name.endsWith("/icon.png") &&
                            !name.endsWith("/logo.jpg") && !name.endsWith("/icon.jpg")
                        ) continue
                        val depth = name.count { ch -> ch == '/' }
                        if (depth <= 2 && depth < bestDepth) {
                            bestDepth = depth
                            found = entry
                        }
                    }
                }
                val targetEntry = found ?: return@use null
                val bytes = readZipBytesCapped(zip, targetEntry) ?: return@use null
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 128 && sample < 16) sample *= 2
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }
        }.onFailure { AppLog.log("ModIcon", "读取 ${file.name} 图标失败: ${it.message}") }.getOrNull()
        synchronized(modIconCache) { modIconCache[key] = image }
        return image
    }

    private fun textOfAuthors(value: Any?): String = when (value) {
        is JSONArray -> (0 until value.length()).mapNotNull { index ->
            when (val item = value.opt(index)) {
                is String -> item
                is JSONObject -> item.optString("name")
                else -> null
            }?.takeIf { it.isNotBlank() }
        }.joinToString("、")
        is String -> value
        else -> ""
    }

    private fun readToml(text: String, key: String): String {
        val match = Regex("(?m)^\\s*${Regex.escape(key)}\\s*=\\s*\"([^\"]*)\"").find(text)
            ?: Regex("(?m)^\\s*${Regex.escape(key)}\\s*=\\s*'([^']*)'").find(text)
        return match?.groupValues?.getOrNull(1).orEmpty().trim()
    }

    fun backupDirFor(file: File): File = File(file.parentFile, ".tcl-backup")

    fun latestBackup(file: File): File? {
        val dir = backupDirFor(file)
        return dir.listFiles()?.filter { it.isDirectory }
            ?.sortedByDescending { it.name.toLongOrNull() ?: 0L }
            ?.mapNotNull { folder -> File(folder, file.name).takeIf { it.isFile } }
            ?.firstOrNull()
    }

    fun restoreBackup(file: File): Result<File> = runCatching {
        val backup = latestBackup(file) ?: throw IllegalStateException("没有可回滚的备份")
        val old = File(file.parentFile, "${file.name}.rollback-${System.currentTimeMillis()}")
        if (file.isFile) file.copyTo(old, overwrite = true)
        backup.copyTo(file, overwrite = true)
        old.delete()
        file
    }

    fun presetDir(context: Context, instance: Instance): File =
        File(context.filesDir, "TCL/OptionPresets/${safeName(instance.name)}").apply { mkdirs() }

    fun presets(context: Context, instance: Instance): List<File> =
        presetDir(context, instance).listFiles()?.filter { it.isFile && it.extension == "txt" }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }.orEmpty()

    fun savePreset(context: Context, instance: Instance, name: String): Result<File> = runCatching {
        val clean = name.trim().replace(Regex("[\\/:*?\"<>|]"), "_")
        if (clean.isBlank()) throw IllegalArgumentException("预设名称不能为空")
        val options = File(InstancePaths.dataDir(instance), "options.txt")
        if (!options.isFile) throw IllegalStateException("当前实例还没有 options.txt")
        val target = File(presetDir(context, instance), "$clean.txt")
        options.copyTo(target, overwrite = true)
        target
    }

    fun applyPreset(instance: Instance, preset: File): Boolean = runCatching {
        preset.copyTo(File(InstancePaths.dataDir(instance), "options.txt"), overwrite = true)
        true
    }.getOrDefault(false)

    fun deletePreset(preset: File): Boolean = preset.delete()

    private fun matchHostedDownloads(
        context: Context,
        root: File,
        files: List<String>,
        skipLookup: Boolean
    ): Map<String, HostedFile> {
        if (skipLookup || files.isEmpty()) return emptyMap()
        val candidates = files.filter { rel ->
            val lower = rel.lowercase(Locale.ROOT)
            val hostedFolder = listOf("mods", "packs", "openloader", "resource", "shaderpacks", "resourcepacks")
                .any { lower.contains(it) }
            hostedFolder && (lower.endsWith(".zip") || lower.endsWith(".rar") ||
                lower.endsWith(".jar") || lower.endsWith(".disabled") || lower.endsWith(".old"))
        }
        if (candidates.isEmpty()) return emptyMap()
        val sha1ByPath = LinkedHashMap<String, String>()
        for (rel in candidates) {
            sha1ByPath[rel] = runCatching { Digests.of(File(root, rel), "SHA-1") }.getOrNull() ?: continue
        }
        if (sha1ByPath.isEmpty()) return emptyMap()
        val urls = runCatching {
            val hashes = JSONArray()
            sha1ByPath.values.distinct().forEach { hashes.put(it) }
            val body = JSONObject().put("hashes", hashes).put("algorithm", "sha1").toString()
            val connection = NetworkSettings.connection(java.net.URL("https://api.modrinth.com/v2/version_files"))
            try {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                val json = JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                val result = HashMap<String, String>()
                for ((rel, sha1) in sha1ByPath) {
                    val hit = json.optJSONObject(sha1) ?: continue
                    if (!hit.optJSONObject("hashes")?.optString("sha1").orEmpty().equals(sha1, true)) continue
                    val url = hit.optJSONArray("files")?.optJSONObject(0)?.optString("url").orEmpty()
                    if (url.isNotBlank()) result[rel] = url
                }
                result
            } finally {
                connection.disconnect()
            }
        }.getOrElse {
            AppLog.log("Export", "Modrinth SHA-1 lookup failed: ${it.message}")
            emptyMap()
        }
        val out = LinkedHashMap<String, HostedFile>()
        for ((rel, url) in urls) {
            val file = File(root, rel)
            val disabled = rel.endsWith(".disabled", true) || rel.endsWith(".old", true)
            out[rel] = HostedFile(
                sha1ByPath[rel].orEmpty(),
                runCatching { Digests.of(file, "SHA-512") }.getOrDefault(""),
                url,
                file.length(),
                disabled
            )
        }
        return out
    }

    private fun dependenciesOf(instance: Instance): JSONObject {
        val versionJson = File(File(instance.gameDir), "versions/${instance.version}/${instance.version}.json")
        val json = runCatching { JSONObject(versionJson.readText()) }.getOrNull()
        val baseVersion = json?.optString("inheritsFrom").orEmpty().ifBlank { instance.version }
        val versionId = json?.optString("id").orEmpty().ifBlank { instance.version }
        val dependencies = JSONObject().put("minecraft", baseVersion)
        val loaderPattern = Regex("(fabric|quilt|neoforge|forge)[-_]?loader?[-_]?([0-9][0-9A-Za-z.+-]*)")
        val loaderMatch = loaderPattern.find(versionId.lowercase(Locale.ROOT))
        if (loaderMatch != null) {
            val loaderVersion = loaderMatch.groupValues[2]
            when (loaderMatch.groupValues[1]) {
                "fabric" -> dependencies.put("fabric-loader", loaderVersion)
                "quilt" -> dependencies.put("quilt-loader", loaderVersion)
                "neoforge" -> dependencies.put("neoforge", loaderVersion)
                "forge" -> dependencies.put("forge", loaderVersion)
            }
        }
        return dependencies
    }

    private fun writeModrinthIndex(zip: ZipOutputStream, options: ExportOptions,
                                   instance: Instance, hosted: Map<String, HostedFile>) {
        val files = JSONArray()
        for ((rel, hit) in hosted) {
            val path = if (hit.disabled) rel.removeSuffix(".disabled").removeSuffix(".old") else rel
            val env = if (hit.disabled) JSONObject().put("client", "optional")
            else JSONObject().put("client", "required").put("server", "required")
            files.put(
                JSONObject()
                    .put("path", path)
                    .put("hashes", JSONObject().put("sha1", hit.sha1).put("sha512", hit.sha512))
                    .put("env", env)
                    .put("downloads", JSONArray().put(hit.url))
                    .put("fileSize", hit.size)
            )
        }
        val index = JSONObject()
            .put("formatVersion", 1)
            .put("game", "minecraft")
            .put("versionId", options.version)
            .put("name", options.name.ifBlank { instance.name })
            .put("summary", "由 TCL 启动器导出")
            .put("files", files)
            .put("dependencies", dependenciesOf(instance))
        zip.putNextEntry(java.util.zip.ZipEntry("modrinth.index.json"))
        zip.write(index.toString(2).toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun writeTextEntry(zip: ZipOutputStream, name: String, text: String) {
        zip.putNextEntry(java.util.zip.ZipEntry(name))
        zip.write(text.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun writeFileEntry(zip: ZipOutputStream, name: String, file: File) {
        zip.putNextEntry(java.util.zip.ZipEntry(name))
        FileInputStream(file).use { it.copyTo(zip) }
        zip.closeEntry()
    }

    private fun writeLauncherExtras(context: Context, zip: ZipOutputStream) {
        val apk = runCatching { File(context.applicationInfo.sourceDir) }.getOrNull()
            ?.takeIf { it.isFile && it.length() > 0L }
        if (apk != null) writeFileEntry(zip, "TCraftLauncher.apk", apk)
        val readme = "TCraft Launcher 安卓版整合包附带的启动器文件说明" + System.lineSeparator() +
            System.lineSeparator() +
            "本压缩包已包含启动器安装包 TCraftLauncher.apk，安装后可直接导入整合包。" + System.lineSeparator() +
            "整合包游戏文件位于 overrides 目录（Modrinth 格式请先导入 .mrpack）。" + System.lineSeparator() +
            "二次分发时请遵守各 Mod 与资源的使用协议。" + System.lineSeparator()
        writeTextEntry(zip, "启动器文件说明.txt", readme)
    }

    private fun writeLauncherCustom(context: Context, zip: ZipOutputStream) {
        val tcl = File(context.filesDir, "TCL")
        if (!tcl.isDirectory) return
        for (sub in listOf("Pictures", "Videos", "Musics", "Music", "Help")) {
            addToZip(zip, tcl, sub, "TCL/")
        }
        for (name in listOf("Logo.png", "hints.txt")) {
            val file = File(tcl, name)
            if (file.isFile) writeFileEntry(zip, "TCL/$name", file)
        }
    }

    fun exportInstance(context: Context, instance: Instance, options: ExportOptions): File {
        val root = InstancePaths.dataDir(instance)
        require(root.isDirectory) { "实例目录不存在" }
        val visible = exportOptionList(root, instance)
        val rules = buildExportRules(options, visible)
        val paths = collectExportFiles(root, rules)
        val hosted = if (options.modrinth) {
            matchHostedDownloads(context, root, paths, options.dontCheckHosted)
        } else emptyMap()
        val safe = safeName(options.name.ifBlank { instance.name })
        val safeVersion = safeName(options.version).take(64).ifBlank { "1.0.0" }
        val ext = if (options.modrinth) "mrpack" else "zip"
        val output = File(context.cacheDir, "$safe-$safeVersion-${System.currentTimeMillis()}.$ext")
        val part = File(output.absolutePath + ".part")
        try {
            ZipOutputStream(part.outputStream().buffered()).use { zip ->
                if (options.modrinth) {
                    writeModrinthIndex(zip, options, instance, hosted)
                } else {
                    writeTextEntry(zip, "TCraft-Export-Config.txt", rules.joinToString("\n") + "\n")
                }
                for (rel in paths) {
                    if (hosted.containsKey(rel)) continue
                    writeFileEntry(zip, "overrides/$rel", File(root, rel))
                }
                if (options.includeLauncher) writeLauncherExtras(context, zip)
                if (options.includeLauncherCustom) writeLauncherCustom(context, zip)
            }
            part.commitTo(output)
        } catch (e: Exception) {
            part.delete()
            throw e
        }
        return output
    }

    fun exportMrpack(context: Context, instance: Instance, options: ExportOptions): File =
        exportInstance(context, instance, options.copy(modrinth = true))

    fun exportMcbbs(context: Context, instance: Instance, options: ExportOptions): File {
        val root = InstancePaths.dataDir(instance)
        require(root.isDirectory) { "实例目录不存在" }
        val output = File(context.cacheDir, "${safeName(instance.name)}-${System.currentTimeMillis()}-mcbbs.zip")
        val meta = JSONObject()
            .put("name", instance.name)
            .put("version", "1.0.0")
            .put("author", "TCL")
            .put("description", "由 TCL 启动器导出")
            .put("addons", JSONArray())
        ZipOutputStream(output.outputStream().buffered()).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry("mcbbs.packmeta"))
            zip.write(meta.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            exportPaths(options).forEach { addToZip(zip, root, it, ".minecraft/") }
        }
        return output
    }

    fun exportCurseForge(context: Context, instance: Instance, options: ExportOptions): File {
        val root = InstancePaths.dataDir(instance)
        require(root.isDirectory) { "实例目录不存在" }
        val versionJson = File(File(instance.gameDir), "versions/${instance.version}/${instance.version}.json")
        val json = runCatching { JSONObject(versionJson.readText()) }.getOrNull()
        val minecraftVersion = json?.optString("inheritsFrom").orEmpty().ifBlank { instance.version }
        val loaderId = instance.version.lowercase(Locale.ROOT).let {
            when {
                it.contains("neoforge") -> "neoforge-${instance.version.substringAfter("neoforge", "1.0").trim('-', '_')}"
                it.contains("forge") -> "forge-${instance.version.substringAfter("forge", "1.0").trim('-', '_')}"
                it.contains("fabric") -> "fabric-${instance.version.substringAfter("fabric", "1.0").trim('-', '_')}"
                it.contains("quilt") -> "quilt-${instance.version.substringAfter("quilt", "1.0").trim('-', '_')}"
                else -> ""
            }
        }
        val loaders = JSONArray()
        if (loaderId.isNotBlank()) {
            loaders.put(JSONObject().put("id", loaderId).put("primary", true))
        }
        val manifest = JSONObject()
            .put("manifestType", "minecraftModpack")
            .put("manifestVersion", 1)
            .put("name", instance.name)
            .put("version", "1.0.0")
            .put("author", "TCL")
            .put("files", JSONArray())
            .put("overrides", "overrides")
            .put(
                "minecraft",
                JSONObject().put("version", minecraftVersion).put("modLoaders", loaders)
            )
        val output = File(context.cacheDir, "${safeName(instance.name)}-${System.currentTimeMillis()}-cf.zip")
        ZipOutputStream(output.outputStream().buffered()).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry("manifest.json"))
            zip.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            exportPaths(options).forEach { addToZip(zip, root, it, "overrides/") }
        }
        return output
    }

    fun exportServer(context: Context, instance: Instance, options: ExportOptions): File {
        val root = InstancePaths.dataDir(instance)
        require(root.isDirectory) { "实例目录不存在" }
        val output = File(context.cacheDir, "${safeName(instance.name)}-${System.currentTimeMillis()}-server.zip")
        ZipOutputStream(output.outputStream().buffered()).use { zip ->
            val paths = ArrayList<String>()
            paths.add("mods")
            paths.add("config")
            paths.add("defaultconfigs")
            paths.add("datapacks")
            paths.add("scripts")
            paths.add("libraries")
            paths.add("server.properties")
            paths.add("eula.txt")
            paths.forEach { addToZip(zip, root, it, "") }
            val properties = File(root, "server.properties")
            if (!properties.isFile) {
                zip.putNextEntry(java.util.zip.ZipEntry("server.properties"))
                zip.write("level-name=world\nonline-mode=true\nserver-port=25565\n".toByteArray())
                zip.closeEntry()
            }
            val eula = File(root, "eula.txt")
            if (!eula.isFile) {
                zip.putNextEntry(java.util.zip.ZipEntry("eula.txt"))
                zip.write("eula=true\n".toByteArray())
                zip.closeEntry()
            }
        }
        return output
    }

    private fun exportPaths(options: ExportOptions): List<String> {
        val checked = options.checked
        fun pick(key: String, fallback: Boolean): Boolean = checked[key] ?: fallback
        val mods = if (checked.isEmpty()) options.mods else pick("mod", options.mods)
        val config = if (checked.isEmpty()) options.config else pick("modconfig", options.config)
        val resourcepacks = if (checked.isEmpty()) options.resourcepacks else pick("resourcepacks", options.resourcepacks)
        val shaderpacks = if (checked.isEmpty()) options.shaderpacks else pick("shaderpacks", options.shaderpacks)
        val saves = if (checked.isEmpty()) options.saves else options.subOptions.any {
            it.key.startsWith("saves/") && (checked[it.key] ?: it.defaultChecked)
        }
        val datapacks = if (checked.isEmpty()) options.datapacks else pick("packdata", false)
        val screenshots = if (checked.isEmpty()) options.screenshots else false
        val opt = if (checked.isEmpty()) options.options else pick("options", options.options)
        val servers = if (checked.isEmpty()) options.servers else false
        val entries = ArrayList<String>()
        if (mods) entries.add("mods")
        if (config) {
            entries.add("config")
            entries.add("defaultconfigs")
        }
        if (resourcepacks) entries.add("resourcepacks")
        if (shaderpacks) entries.add("shaderpacks")
        if (saves) entries.add("saves")
        if (datapacks) entries.add("datapacks")
        if (screenshots) entries.add("screenshots")
        if (opt) entries.add("options.txt")
        if (servers) entries.add("servers.dat")
        return entries
    }

    private fun addToZip(zip: ZipOutputStream, root: File, entry: String, prefix: String) {
        val file = File(root, entry)
        if (!file.exists()) return
        if (file.isFile) {
            zip.putNextEntry(java.util.zip.ZipEntry(prefix + entry))
            FileInputStream(file).use { it.copyTo(zip) }
            zip.closeEntry()
            return
        }
        val basePath = file.canonicalPath
        file.walkTopDown().forEach { child ->
            if (!child.isFile) return@forEach
            val relative = "$entry/" + child.canonicalPath.removePrefix(basePath).trimStart(File.separatorChar)
            zip.putNextEntry(java.util.zip.ZipEntry(prefix + relative))
            FileInputStream(child).use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }

    private fun safeName(value: String): String =
        value.replace(Regex("[\\/:*?\"<>|]"), "_").ifBlank { "instance" }


    fun textOf(value: Any?): String = when (value) {
        null -> ""
        is String -> value
        is JSONObject -> {
            val builder = StringBuilder()
            builder.append(value.optString("text"))
            if (value.has("translate")) builder.append(value.optString("translate"))
            val extra = value.optJSONArray("extra")
            if (extra != null) {
                for (i in 0 until extra.length()) builder.append(textOf(extra.opt(i)))
            }
            builder.toString()
        }
        is JSONArray -> (0 until value.length()).joinToString("") { textOf(value.opt(it)) }
        else -> value.toString()
    }
}


sealed class Nbt {
    class Compound(val map: LinkedHashMap<String, Nbt>) : Nbt() {
        fun string(key: String): String = (map[key] as? StringTag)?.value.orEmpty()
        fun int(key: String): Int = (map[key] as? IntTag)?.value ?: 0
        fun long(key: String): Long = (map[key] as? LongTag)?.value ?: 0L
        fun byte(key: String): Byte = (map[key] as? ByteTag)?.value ?: 0
        fun compound(key: String): Compound? = map[key] as? Compound
        fun list(key: String): List<Nbt>? = (map[key] as? ListTag)?.list
        fun byteArray(key: String): ByteArray? = (map[key] as? ByteArrayTag)?.value
        operator fun get(key: String): Nbt? = map[key]
    }

    class StringTag(val value: String) : Nbt()
    class IntTag(val value: Int) : Nbt()
    class LongTag(val value: Long) : Nbt()
    class ByteTag(val value: Byte) : Nbt()
    class ShortTag(val value: Short) : Nbt()
    class FloatTag(val value: Float) : Nbt()
    class DoubleTag(val value: Double) : Nbt()
    class ByteArrayTag(val value: ByteArray) : Nbt()
    class IntArrayTag(val value: IntArray) : Nbt()
    class LongArrayTag(val value: LongArray) : Nbt()
    class ListTag(val type: Int, val list: List<Nbt>) : Nbt()
}

object NbtIo {
    private const val MAX_BYTE_ARRAY = 50 * 1024 * 1024
    private const val MAX_LIST_ENTRIES = 100_000
    private const val MAX_INT_ARRAY = 100_000

    fun read(file: File): Nbt.Compound {
        if (!file.isFile) throw IllegalStateException("文件不存在")
        DataInputStream(GZIPInputStream(file.inputStream().buffered())).use { input ->
            val type = input.readUnsignedByte()
            if (type != 10) throw IllegalStateException("不是 NBT 复合标签")
            input.readUTF()
            return readPayload(input, 10) as Nbt.Compound
        }
    }

    fun write(root: Nbt.Compound, file: File) {
        file.parentFile?.mkdirs()
        DataOutputStream(GZIPOutputStream(FileOutputStream(file).buffered())).use { output ->
            output.writeByte(10)
            output.writeUTF("")
            writePayload(output, root)
        }
    }

    private fun readPayload(input: DataInputStream, type: Int): Nbt = when (type) {
        1 -> Nbt.ByteTag(input.readByte())
        2 -> Nbt.ShortTag(input.readShort())
        3 -> Nbt.IntTag(input.readInt())
        4 -> Nbt.LongTag(input.readLong())
        5 -> Nbt.FloatTag(input.readFloat())
        6 -> Nbt.DoubleTag(input.readDouble())
        7 -> {
            val length = input.readInt()
            if (length < 0 || length > MAX_BYTE_ARRAY) throw IllegalStateException("NBT 字节数组长度超限")
            val array = ByteArray(length)
            input.readFully(array)
            Nbt.ByteArrayTag(array)
        }
        8 -> Nbt.StringTag(input.readUTF())
        9 -> {
            val childType = input.readUnsignedByte()
            val size = input.readInt()
            if (size < 0 || size > MAX_LIST_ENTRIES) throw IllegalStateException("NBT 列表长度超限")
            Nbt.ListTag(childType, (0 until size).map { readPayload(input, childType) })
        }
        10 -> {
            val map = LinkedHashMap<String, Nbt>()
            while (true) {
                val childType = input.readUnsignedByte()
                if (childType == 0) break
                val name = input.readUTF()
                map[name] = readPayload(input, childType)
            }
            Nbt.Compound(map)
        }
        11 -> {
            val length = input.readInt()
            if (length < 0 || length > MAX_INT_ARRAY) throw IllegalStateException("NBT 整数数组长度超限")
            val array = IntArray(length)
            for (i in array.indices) array[i] = input.readInt()
            Nbt.IntArrayTag(array)
        }
        12 -> {
            val length = input.readInt()
            if (length < 0 || length > MAX_INT_ARRAY) throw IllegalStateException("NBT 长整数数组长度超限")
            val array = LongArray(length)
            for (i in array.indices) array[i] = input.readLong()
            Nbt.LongArrayTag(array)
        }
        else -> throw IllegalStateException("未知 NBT 类型 $type")
    }

    private fun writePayload(output: DataOutputStream, tag: Nbt) {
        when (tag) {
            is Nbt.ByteTag -> output.writeByte(tag.value.toInt())
            is Nbt.ShortTag -> output.writeShort(tag.value.toInt())
            is Nbt.IntTag -> output.writeInt(tag.value)
            is Nbt.LongTag -> output.writeLong(tag.value)
            is Nbt.FloatTag -> output.writeFloat(tag.value)
            is Nbt.DoubleTag -> output.writeDouble(tag.value)
            is Nbt.ByteArrayTag -> {
                output.writeInt(tag.value.size)
                output.write(tag.value)
            }
            is Nbt.StringTag -> output.writeUTF(tag.value)
            is Nbt.ListTag -> {
                output.writeByte(tag.type)
                output.writeInt(tag.list.size)
                tag.list.forEach { writePayload(output, it) }
            }
            is Nbt.Compound -> {
                tag.map.forEach { (name, value) ->
                    output.writeByte(typeId(value))
                    output.writeUTF(name)
                    writePayload(output, value)
                }
                output.writeByte(0)
            }
            is Nbt.IntArrayTag -> {
                output.writeInt(tag.value.size)
                tag.value.forEach { output.writeInt(it) }
            }
            is Nbt.LongArrayTag -> {
                output.writeInt(tag.value.size)
                tag.value.forEach { output.writeLong(it) }
            }
        }
    }

    private fun typeId(tag: Nbt): Int = when (tag) {
        is Nbt.ByteTag -> 1
        is Nbt.ShortTag -> 2
        is Nbt.IntTag -> 3
        is Nbt.LongTag -> 4
        is Nbt.FloatTag -> 5
        is Nbt.DoubleTag -> 6
        is Nbt.ByteArrayTag -> 7
        is Nbt.StringTag -> 8
        is Nbt.ListTag -> 9
        is Nbt.Compound -> 10
        is Nbt.IntArrayTag -> 11
        is Nbt.LongArrayTag -> 12
    }
}
