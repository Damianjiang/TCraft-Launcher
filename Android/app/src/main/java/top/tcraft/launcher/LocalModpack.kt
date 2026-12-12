package top.tcraft.launcher

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipFile

data class LocalPackInfo(
    val name: String,
    val mcVersion: String,
    val loader: String,
    val loaderVersion: String,
    val type: String,
    val valid: Boolean,
    val error: String = ""
)

object LocalModpack {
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
            val indexText = readEntry(archive, "modrinth.index.json")
            if (indexText != null) {
                val index = runCatching { JSONObject(indexText) }.getOrElse {
                    return LocalPackInfo(fallbackName, "", "", "", "Modrinth", false, "整合包清单格式错误：${it.message}")
                }
                val deps = index.optJSONObject("dependencies")
                val mc = deps?.optString("minecraft").orEmpty()
                if (mc.isBlank()) {
                    return LocalPackInfo(index.optString("name", fallbackName), "", "", "", "Modrinth", false, "整合包没有指定 Minecraft 版本")
                }
                val loader = when {
                    deps?.has("fabric-loader") == true -> "Fabric"
                    deps?.has("quilt-loader") == true -> "Quilt"
                    deps?.has("neoforge") == true -> "NeoForge"
                    deps?.has("forge") == true -> "Forge"
                    else -> ""
                }
                val rawLoader = when (loader) {
                    "Fabric" -> deps?.optString("fabric-loader").orEmpty()
                    "Quilt" -> deps?.optString("quilt-loader").orEmpty()
                    "NeoForge" -> deps?.optString("neoforge").orEmpty()
                    "Forge" -> deps?.optString("forge").orEmpty()
                    else -> ""
                }
                val normalized = normalizeLoader(loader, rawLoader, mc)
                return LocalPackInfo(
                    index.optString("name").ifBlank { fallbackName },
                    mc,
                    loader,
                    normalized,
                    "Modrinth",
                    true
                )
            }

            val manifestText = readEntry(archive, "manifest.json")
            if (manifestText != null) {
                val manifest = runCatching { JSONObject(manifestText) }.getOrElse {
                    return LocalPackInfo(fallbackName, "", "", "", "CurseForge", false, "manifest.json 格式错误：${it.message}")
                }
                val mc = manifest.optJSONObject("minecraft")?.optString("version").orEmpty()
                if (mc.isBlank()) {
                    return LocalPackInfo(manifest.optString("name", fallbackName), "", "", "", "CurseForge", false, "整合包没有指定 Minecraft 版本")
                }
                val loaderId = manifest.optJSONObject("minecraft")
                    ?.optJSONArray("modLoaders")
                    ?.let { list ->
                        val primary = (0 until list.length()).mapNotNull { list.optJSONObject(it) }
                            .firstOrNull { it.optBoolean("primary", false) }
                        primary ?: (0 until list.length()).mapNotNull { list.optJSONObject(it) }.firstOrNull()
                    }
                    ?.optString("id").orEmpty()
                val loader = when {
                    loaderId.startsWith("legacyfabric", true) -> "LegacyFabric"
                    loaderId.startsWith("fabric", true) -> "Fabric"
                    loaderId.startsWith("quilt", true) -> "Quilt"
                    loaderId.startsWith("neoforge", true) -> "NeoForge"
                    loaderId.startsWith("forge", true) -> "Forge"
                    else -> ""
                }
                val rawLoader = loaderId.substringAfter('-', "")
                val normalized = normalizeLoader(loader, rawLoader, mc)
                return LocalPackInfo(
                    manifest.optString("name").ifBlank { fallbackName },
                    mc,
                    loader,
                    normalized,
                    "CurseForge",
                    true
                )
            }

            val classSuffix = display.substringAfterLast('.', "").lowercase()
            return LocalPackInfo(
                fallbackName, "", "", "", if (classSuffix == "zip") "通用 ZIP" else "未知", false,
                "无法识别整合包清单。支持 Modrinth .mrpack 与带 manifest.json 的 CurseForge .zip。"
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
                ?: InstanceStore.instances.firstOrNull { it.version == profileId }
                ?: throw IllegalStateException("整合包运行环境没有生成实例")
            val instance = created.copy(name = name)
            if (created.name != name && !InstanceStore.rename(created, name)) {
                throw IllegalStateException("无法写入实例目录")
            }
            val base = InstancePaths.dataDir(instance).apply { mkdirs() }
            when (info.type) {
                "Modrinth" -> ModrinthService.unpackMrpack(temp, base, onProgress)
                "CurseForge" -> {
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

    private fun normalizeLoader(loader: String, raw: String, mc: String): String {
        val value = raw.trim()
        if (value.isBlank()) return ""
        return when (loader) {
            "Forge" -> value.removePrefix("$mc-")
            "NeoForge" -> value.removePrefix("$mc-")
            else -> value
        }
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
