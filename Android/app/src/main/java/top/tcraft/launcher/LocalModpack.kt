package top.tcraft.launcher

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

data class LocalPackInfo(
    val name: String,
    val mcVersion: String,
    val loader: String,
    val loaderVersion: String,
    val type: String,
    val valid: Boolean,
    val error: String = "",
    // Whether the pack's content ships inside the zip (extract locally) instead of downloading remote files
    val embedded: Boolean = false,
    val contentDir: String = ""
)

// Local modpack pre-reader. Mirrors the desktop Modpacks.readInfo recognition breadth
// (MCBBS, generic, Modrinth, CurseForge) plus a top-level folder prefix, so the
// mobile parser does not drop formats the PC version already understands.
object LocalModpack {

    private class Acc {
        var type = ""
        var name = ""
        var mcVersion = ""
        var loader = ""
        var loaderVersion = ""
        var embedded = false
        var contentDir = ""
    }

    fun displayName(context: Context, uri: Uri): String =
        runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull().orEmpty()

    suspend fun readInfo(context: Context, uri: Uri): LocalPackInfo = withContext(Dispatchers.IO) {
        val display = displayName(context, uri)
        val temp = copyToTemp(context, uri, display)
        try {
            readInfo(temp, display)
        } finally {
            temp.delete()
        }
    }

    private fun readInfo(file: File, display: String): LocalPackInfo {
        val fallbackName = display.substringBeforeLast('.').ifBlank { "本地整合包" }
        val zip = runCatching { ZipFile(file) }.getOrElse {
            return LocalPackInfo(fallbackName, "", "", "", "未知", false, "无法读取压缩包：${it.message ?: "文件损坏"}")
        }
        zip.use { archive ->
            val index = buildIndex(archive)
            val base = baseFolder(archive, index)
            val a = Acc()
            val mcbbs = findEntry(index, base + "mcbbs.packmeta")
            val mmc = findEntry(index, base + "mmc-pack.json")
            val modrinth = findEntry(index, base + "modrinth.index.json")
            val manifest = findEntry(index, base + "manifest.json")
            val generic = findEntry(index, base + "modpack.json")
            when {
                mcbbs != null -> {
                    a.type = "MCBBS"; a.embedded = true; a.contentDir = base + "overrides"
                    parseMcbbs(readJson(archive, mcbbs), a)
                }
                mmc != null -> {
                    a.type = "通用整合包"; a.embedded = true; a.contentDir = base + ".minecraft"
                    parseMmc(readJson(archive, mmc), a)
                    readCfgName(archive, base, a)
                }
                generic != null -> {
                    a.type = "通用整合包"; a.embedded = true
                    a.contentDir = if (base.endsWith("minecraft/")) base else base + "minecraft"
                    parseGenericPack(readJson(archive, generic), a)
                    parseGenericManifest(archive, base, index, a)
                }
                modrinth != null -> {
                    a.type = "Modrinth"
                    parseModrinth(readJson(archive, modrinth), a)
                }
                manifest != null -> {
                    val json = readJson(archive, manifest)
                    val addons = json?.optJSONArray("addons")
                    if (json != null && addons != null && addons.length() > 0) {
                        a.type = "MCBBS"; a.embedded = true; a.contentDir = base + "overrides"
                        parseMcbbs(json, a)
                    } else {
                        a.type = "CurseForge"
                        parseCurseForge(json, a)
                    }
                }
                else -> {
                    val suffix = display.substringAfterLast('.', "").lowercase()
                    return LocalPackInfo(
                        fallbackName, "", "", "",
                        if (suffix == "zip") "通用 ZIP" else "未知",
                        false, "无法识别整合包清单。支持 CurseForge、Modrinth、MCBBS 与通用整合包。"
                    )
                }
            }
            if (a.name.isBlank()) a.name = fallbackName
            normalizeLoaderVersion(a)
            if (!safePackVersion(a.mcVersion) || !safePackVersion(a.loaderVersion)) {
                return LocalPackInfo(
                    a.name, a.mcVersion, a.loader, a.loaderVersion, a.type, false,
                    "整合包版本号包含非法字符", a.embedded, a.contentDir
                )
            }
            val valid = a.mcVersion.isNotBlank()
            return LocalPackInfo(
                a.name, a.mcVersion, a.loader, a.loaderVersion, a.type, valid,
                if (valid) "" else "整合包没有指定 Minecraft 版本",
                a.embedded, a.contentDir
            )
        }
    }

    suspend fun install(
        context: Context,
        uri: Uri,
        info: LocalPackInfo,
        requestedName: String,
        onProgress: (String, Int, Int) -> Unit
    ): String = withContext(Dispatchers.IO) {
        if (!info.valid) throw IllegalStateException(info.error.ifBlank { "整合包信息无效" })
        val display = displayName(context, uri)
        val temp = copyToTemp(context, uri, display) { read, total ->
            val progress = if (total > 0L) (read * 100 / total).toInt().coerceIn(0, 100) else 0
            val size = String.format(Locale.US, "%.1f", read / 1024.0 / 1024.0)
            onProgress("读取压缩包 $size MB${if (progress > 0) " · $progress%" else ""}", 0, 0)
        }
        try {
            val name = uniqueName(requestedName.ifBlank { info.name }.trim().ifBlank { "本地整合包" })
            val remote = VersionRepository.loadVersions().firstOrNull { it.id == info.mcVersion }
                ?: throw IllegalStateException("找不到 Minecraft ${info.mcVersion}")
            onProgress("安装整合包运行环境 ${info.mcVersion}${if (info.loader.isBlank()) "" else " · ${info.loader}"}", 0, 0)
            val profileId = when (info.loader) {
                "Fabric", "Quilt", "LegacyFabric" -> VersionRepository.installLoader(
                    context, remote, info.loader, info.loaderVersion, name
                ) { p, s -> onProgress("$s ${(p * 100).toInt()}%", (p * 100).toInt(), 100) }
                "Forge", "NeoForge" -> ForgeInstaller.install(
                    context, remote, info.loader, info.loaderVersion, name
                ) { p, s -> onProgress("$s ${(p * 100).toInt()}%", (p * 100).toInt(), 100) }
                else -> {
                    VersionRepository.install(context, remote, name) { p, s ->
                        onProgress("$s ${(p * 100).toInt()}%", (p * 100).toInt(), 100)
                    }
                    remote.id
                }
            }
            val created = InstanceStore.selected?.takeIf { it.version == profileId }
                ?: throw IllegalStateException("整合包运行环境没有生成实例")
            val instance = created.copy(name = name)
            if (created.name != name && !InstanceStore.rename(created, name)) {
                throw IllegalStateException("无法写入实例目录")
            }
            val base = InstancePaths.dataDir(instance).apply { mkdirs() }
            when {
                info.embedded -> extractEmbedded(temp, base, info.contentDir, onProgress)
                info.type == "Modrinth" -> ModrinthService.unpackMrpack(temp, base, onProgress)
                info.type == "CurseForge" -> {
                    val manifestText = ZipFile(temp).use { archive -> readEntry(archive, "manifest.json") }
                        ?: throw IllegalStateException("整合包缺少 manifest.json")
                    val manifest = JSONObject(manifestText)
                    CurseForgeService.installLocalArchive(temp, base, manifest, onProgress)
                }
                else -> ModrinthService.unzipArchive(temp, base, onProgress)
            }
            val originalName = if (info.type == "Modrinth") "原始整合包.mrpack" else "原始整合包.zip"
            temp.copyTo(File(base, originalName), overwrite = true)
            onProgress("整合包安装完成", 100, 100)
            InstanceStore.instances.firstOrNull { it.name == name }?.name ?: name
        } finally {
            temp.delete()
        }
    }

    // Extract the pack's bundled content dir into the instance, guarding path traversal.
    private fun extractEmbedded(zipFile: File, base: File, contentDir: String, onProgress: (String, Int, Int) -> Unit) {
        ZipFile(zipFile).use { zip ->
            val dir = contentDir.trimEnd('/')
            val prefix = if (dir.isEmpty()) "" else dir + "/"
            val entries = zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.replace('\\', '/')
                    .let { p -> prefix.isEmpty() || p.startsWith(prefix) } }
                .map { it.name.replace('\\', '/') to it }
                .toList()
            val total = entries.size
            var done = 0
            var last = 0L
            onProgress("解压整合包文件", 0, total)
            for ((name, entry) in entries) {
                if (name.contains("..") || name.startsWith("/")) continue
                val target = File(base, name)
                if (!target.absolutePath.startsWith(base.absolutePath)) continue
                target.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
                done++
                val now = System.currentTimeMillis()
                if (now - last > 80 || done == total) {
                    last = now
                    onProgress("解压 $name", done, total)
                }
            }
            onProgress("完成", total, total)
        }
    }

    // Detect a single top-level folder prefix that wraps every pack marker.
    private fun baseFolder(zip: ZipFile, index: Map<String, ZipEntry>): String {
        val markers = listOf("modrinth.index.json", "manifest.json", "mcbbs.packmeta",
            "mmc-pack.json", "modpack.json", "instance.cfg")
        for (m in markers) if (index.containsKey(m)) return ""
        for (name in index.keys) {
            val parts = name.split('/')
            if (parts.size != 2) continue
            val folder = parts[0]
            if (folder.isEmpty() || folder.contains("..") || folder.contains(":")) continue
            if (markers.any { parts[1] == it }) return "$folder/"
        }
        return ""
    }

    private fun buildIndex(zip: ZipFile): Map<String, ZipEntry> {
        val map = HashMap<String, ZipEntry>()
        for (e in zip.entries()) map[e.name.replace('\\', '/').lowercase(Locale.ROOT)] = e
        return map
    }

    private fun findEntry(index: Map<String, ZipEntry>, name: String): ZipEntry? =
        index[name.replace('\\', '/').lowercase(Locale.ROOT)]

    private fun readJson(zip: ZipFile, entry: ZipEntry): JSONObject? =
        runCatching { JSONObject(zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }) }.getOrNull()

    private fun parseMcbbs(json: JSONObject?, a: Acc) {
        if (json == null) return
        a.name = json.optString("name", a.name).ifBlank { a.name }
        val addons = json.optJSONArray("addons") ?: return
        for (i in 0 until addons.length()) {
            val addon = addons.optJSONObject(i) ?: continue
            val id = addon.optString("id").lowercase(Locale.ROOT)
            val version = addon.optString("version").trim()
            when (id) {
                "game" -> a.mcVersion = version
                "forge" -> { a.loader = "Forge"; a.loaderVersion = loaderVersion(version, a) }
                "neoforge" -> { a.loader = "NeoForge"; a.loaderVersion = loaderVersion(version, a) }
                "fabric" -> { a.loader = "Fabric"; a.loaderVersion = loaderVersion(version, a) }
                "quilt" -> { a.loader = "Quilt"; a.loaderVersion = version }
            }
        }
    }

    private fun parseMmc(json: JSONObject?, a: Acc) {
        if (json == null) return
        val comps = json.optJSONArray("components") ?: return
        for (i in 0 until comps.length()) {
            val c = comps.optJSONObject(i) ?: continue
            val uid = c.optString("uid")
            val version = c.optString("version").trim()
            when {
                uid == "net.minecraft" -> a.mcVersion = version
                uid == "net.minecraftforge" -> { a.loader = "Forge"; a.loaderVersion = loaderVersion(version, a) }
                uid == "net.neoforged" -> { a.loader = "NeoForge"; a.loaderVersion = loaderVersion(version, a) }
                uid == "net.fabricmc.fabric-loader" -> { a.loader = "Fabric"; a.loaderVersion = version }
                uid == "org.quiltmc.quilt-loader" -> { a.loader = "Quilt"; a.loaderVersion = version }
            }
        }
    }

    private fun parseGenericPack(json: JSONObject?, a: Acc) {
        if (json == null) return
        a.name = json.optString("name", a.name).ifBlank { a.name }
        a.mcVersion = json.optString("gameVersion").trim().ifBlank {
            json.optString("minecraft").trim()
        }
    }

    private fun parseGenericManifest(zip: ZipFile, base: String, index: Map<String, ZipEntry>, a: Acc) {
        val packEntry = findEntry(index, base + "minecraft/pack.json") ?: return
        val json = readJson(zip, packEntry) ?: return
        if (a.mcVersion.isEmpty()) {
            val jar = json.optString("jar").trim()
            a.mcVersion = if (jar.isNotEmpty()) jar else json.optString("id").trim()
        }
        if (a.loader.isNotEmpty()) return
        val libs = json.optJSONArray("libraries") ?: return
        for (i in 0 until libs.length()) {
            val artifact = libs.optJSONObject(i)?.optString("name").orEmpty()
            val clean = artifact.substringBefore('@')
            val parts = clean.split(':')
            if (parts.size < 3) continue
            val group = parts[0].lowercase(Locale.ROOT)
            val art = parts[1].lowercase(Locale.ROOT)
            val version = parts[2]
            when {
                group == "net.fabricmc" && art == "fabric-loader" -> { a.loader = "Fabric"; a.loaderVersion = version; return }
                group == "net.minecraftforge" && art == "forge" -> {
                    a.loader = "Forge"
                    val dash = version.indexOf('-')
                    a.loaderVersion = if (dash >= 0) version.substring(dash + 1) else version
                    return
                }
                group == "net.neoforged" && (art == "neoforge" || art == "forge") -> { a.loader = "NeoForge"; a.loaderVersion = version; return }
                group == "org.quiltmc" && art == "quilt-loader" -> { a.loader = "Quilt"; a.loaderVersion = version; return }
            }
        }
        val inherits = json.optString("inheritsFrom").trim().lowercase(Locale.ROOT)
        when {
            inherits.contains("-neoforge-") -> { a.loader = "NeoForge"; a.loaderVersion = inherits.substringAfter("-neoforge-") }
            inherits.contains("-forge-") -> { a.loader = "Forge"; a.loaderVersion = inherits.substringAfter("-forge-") }
        }
    }

    private fun readCfgName(zip: ZipFile, base: String, a: Acc) {
        val cfg = findEntry(buildIndex(zip), base + "instance.cfg") ?: return
        val text = runCatching { zip.getInputStream(cfg).use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull() ?: return
        for (line in text.split('\n')) {
            if (line.startsWith("name=")) { a.name = line.substring(5).trim(); break }
        }
    }

    private fun parseModrinth(json: JSONObject?, a: Acc) {
        if (json == null) return
        a.name = json.optString("name", a.name).ifBlank { a.name }
        val deps = json.optJSONObject("dependencies") ?: return
        a.mcVersion = deps.optString("minecraft").trim()
        val rawLoader = when {
            deps.has("fabric-loader") -> "fabric-loader" to "Fabric"
            deps.has("quilt-loader") -> "quilt-loader" to "Quilt"
            deps.has("neoforge") -> "neoforge" to "NeoForge"
            deps.has("forge") -> "forge" to "Forge"
            else -> null
        }
        if (rawLoader != null) {
            a.loader = rawLoader.second
            a.loaderVersion = deps.optString(rawLoader.first).trim()
        }
    }

    private fun parseCurseForge(json: JSONObject?, a: Acc) {
        if (json == null) return
        a.name = json.optString("name", a.name).ifBlank { a.name }
        val mc = json.optJSONObject("minecraft") ?: return
        a.mcVersion = mc.optString("version").trim()
        val loaders = mc.optJSONArray("modLoaders") ?: return
        var primaryId = ""
        for (i in 0 until loaders.length()) {
            val l = loaders.optJSONObject(i) ?: continue
            if (l.optBoolean("primary", false)) { primaryId = l.optString("id", ""); break }
        }
        if (primaryId.isEmpty() && loaders.length() > 0) primaryId = loaders.optJSONObject(0)?.optString("id").orEmpty()
        parseLoaderId(primaryId, a)
    }

    private fun parseLoaderId(id: String, a: Acc) {
        if (id.isBlank()) return
        val text = id.trim()
        val lower = text.lowercase(Locale.ROOT)
        when {
            lower.startsWith("forge-") -> { a.loader = "Forge"; a.loaderVersion = loaderVersion(text.substring(6), a) }
            lower.startsWith("neoforge-") -> { a.loader = "NeoForge"; a.loaderVersion = loaderVersion(text.substring(9), a) }
            lower.startsWith("fabric-") -> { a.loader = "Fabric"; a.loaderVersion = loaderVersion(text.substring(7), a) }
            lower.startsWith("quilt-") -> { a.loader = "Quilt"; a.loaderVersion = text.substring(6) }
        }
    }

    private fun loaderVersion(version: String, a: Acc): String {
        val v = version.trim()
        if (v.isNotEmpty() && a.mcVersion.isNotEmpty() && v.startsWith(a.mcVersion + "-")) {
            return v.substring(a.mcVersion.length + 1)
        }
        return v
    }

    private fun normalizeLoaderVersion(a: Acc) {
        if (a.loader == "Forge" || a.loader == "NeoForge") {
            a.loaderVersion = loaderVersion(a.loaderVersion, a)
        }
    }

    // Version numbers feed directory and download paths; reject traversal and control chars.
    private fun safePackVersion(value: String): Boolean {
        if (value.isEmpty()) return true
        if (value.length > 64 || value.contains("..") || value.indexOf('/') >= 0 ||
            value.indexOf('\\') >= 0 || value.indexOf(':') >= 0) return false
        if (value.endsWith(".") || value.endsWith(" ")) return false
        return value.matches(Regex("[A-Za-z0-9._+~-]+"))
    }

    private fun uniqueName(base: String): String {
        if (InstanceStore.instances.none { it.name == base }) return base
        var index = 2
        while (true) {
            val candidate = "$base ($index)"
            if (InstanceStore.instances.none { it.name == candidate }) return candidate
            index++
        }
    }

    private fun copyToTemp(
        context: Context,
        uri: Uri,
        display: String,
        onBytes: (Long, Long) -> Unit = { _, _ -> }
    ): File {
        val suffix = display.substringAfterLast('.', "").lowercase().ifBlank { "zip" }
        val temp = File(context.cacheDir, "local-pack-${System.currentTimeMillis()}.$suffix")
        val total = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull() ?: -1L
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(temp).use { output ->
                val buffer = ByteArray(128 * 1024)
                var read = 0L
                var lastReport = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    read += count
                    val now = System.currentTimeMillis()
                    if (now - lastReport >= 120L) {
                        lastReport = now
                        onBytes(read, total)
                    }
                }
                onBytes(read, total)
            }
        } ?: throw IllegalStateException("无法读取所选文件")
        return temp
    }

    private fun readEntry(zip: ZipFile, name: String): String? {
        val entry = zip.getEntry(name) ?: return null
        return zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
    }
}
