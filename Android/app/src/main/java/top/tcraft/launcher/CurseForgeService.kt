package top.tcraft.launcher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.net.URLEncoder

object CurseForgeService {
    private const val OFFICIAL = "https://api.curseforge.com/v1"
    private const val MIRROR = "https://mod.mcimirror.top/curseforge/v1"

    private fun key(): String = LauncherPrefs.settingString("SystemCurseKey").trim()

    private fun base(): String = if (key().isBlank()) MIRROR else OFFICIAL

    fun classId(category: String): Int = when (category) {
        "整合包" -> 4471
        "资源包" -> 12
        "光影包" -> 6552
        "数据包" -> 6945
        "世界" -> 17
        else -> 6
    }

    private fun folder(category: String): String = when (category) {
        "资源包" -> "resourcepacks"
        "光影包" -> "shaderpacks"
        "数据包" -> "datapacks"
        "世界" -> "saves"
        "整合包" -> "modpacks"
        else -> "mods"
    }

    suspend fun search(
        category: String,
        query: String,
        gameVersion: String = "",
        loader: String = "",
        categoryId: Int = 0,
        offset: Int = 0,
        limit: Int = 20
    ): List<ModrinthProject> = withContext(Dispatchers.IO) {
        val classId = classId(category)
        val context = LauncherPrefs.appContext
        val plan = context?.let { EngineManager.plan(it, query, EngineManager.typeOf(category)) }
        val needsEngine = plan == null && context != null && query.isNotBlank() &&
            EngineManager.hasHan(query) && !EngineManager.installed(context)
        val effectiveQuery = plan?.englishQuery ?: if (needsEngine) "" else query
        val url = buildString {
            append("${base()}/mods/search?gameId=432&classId=$classId&sortField=2&sortOrder=desc")
            append("&pageSize=${limit.coerceIn(1, 50)}&offset=${offset.coerceAtLeast(0)}")
            if (effectiveQuery.isNotBlank()) append("&searchFilter=${URLEncoder.encode(effectiveQuery, "UTF-8")}")
            if (gameVersion.isNotBlank()) append("&gameVersion=${URLEncoder.encode(gameVersion, "UTF-8")}")
            if (categoryId > 0) append("&categoryId=$categoryId")
            when (loader.lowercase()) {
                "forge" -> append("&modLoaderType=1")
                "fabric" -> append("&modLoaderType=4")
                "quilt" -> append("&modLoaderType=5")
                "neoforge" -> append("&modLoaderType=6")
            }
        }
        val root = JSONObject(get(url))
        val array = root.optJSONArray("data") ?: JSONArray()
        val result = ArrayList<ModrinthProject>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val logo = item.optJSONObject("logo")
            val authors = item.optJSONArray("authors")
            val firstAuthor = authors?.optJSONObject(0)?.optString("name").orEmpty()
            val categories = ArrayList<String>()
            item.optJSONArray("categories")?.let { list ->
                for (j in 0 until list.length()) {
                    val c = list.optJSONObject(j)?.optString("name").orEmpty()
                    if (c.isNotBlank()) categories.add(c)
                }
            }
            result.add(
                ModrinthProject(
                    id = item.optLong("id").toString(),
                    slug = item.optString("slug"),
                    title = item.optString("name"),
                    description = item.optString("summary"),
                    author = firstAuthor,
                    downloads = item.optLong("downloadCount"),
                    iconUrl = logo?.optString("thumbnailUrl").orEmpty().ifBlank {
                        logo?.optString("url").orEmpty()
                    },
                    categories = categories,
                    source = "curseforge",
                    classId = classId,
                    url = "https://www.curseforge.com/projects/${item.optLong("id")}"
                )
            )
        }
        if (plan != null) {
            result.sortWith(
                compareByDescending<ModrinthProject> { plan.score(it.slug, it.title) }
                    .thenByDescending { it.downloads }
            )
        }
        result
    }

    suspend fun versions(project: ModrinthProject): List<ResourceFileVersion> = withContext(Dispatchers.IO) {
        val result = ArrayList<ResourceFileVersion>()
        val seen = HashSet<Long>()
        var page = 0
        while (page < 20) {
            val root = JSONObject(get("${base()}/mods/${project.id}/files?pageSize=50&index=$page"))
            val files = root.optJSONArray("data") ?: JSONArray()
            var added = 0
            for (i in 0 until files.length()) {
                val item = files.optJSONObject(i) ?: continue
                val fileName = item.optString("fileName")
                val fileId = item.optLong("id")
                if (fileName.isBlank() || fileId <= 0 || !seen.add(fileId)) continue
                val url = item.optString("downloadUrl").ifBlank {
                    "https://edge.forgecdn.net/files/${fileId / 1000}/${fileId % 1000}/$fileName"
                }
                if (url.isBlank()) continue
                val games = ArrayList<String>()
                item.optJSONArray("gameVersions")?.let { array ->
                    for (j in 0 until array.length()) {
                        val value = array.optString(j)
                        if (value.isNotBlank()) games.add(value)
                    }
                }
                result.add(
                    ResourceFileVersion(
                        id = fileId.toString(),
                        name = item.optString("displayName").ifBlank { fileName },
                        versionNumber = item.optString("displayName"),
                        gameVersions = games,
                        loaders = emptyList(),
                        fileName = fileName,
                        downloadUrl = url,
                        downloads = item.optLong("downloadCount"),
                        date = item.optString("fileDate")
                    )
                )
                added++
            }
            if (files.length() < 50 || added == 0) break
            page++
        }
        result.sortedByDescending { it.date }
    }

    suspend fun detail(project: ModrinthProject): String = withContext(Dispatchers.IO) {
        val root = JSONObject(get("${base()}/mods/${project.id}"))
        root.optJSONObject("data")?.optString("description").orEmpty()
    }

    suspend fun installVersion(
        project: ModrinthProject,
        category: String,
        version: ResourceFileVersion,
        instance: top.tcraft.launcher.model.Instance,
        onProgress: (String) -> Unit,
        onBytes: ((Long, Long) -> Unit)? = null
    ): InstalledResource = install(
        project = project,
        category = category,
        instance = instance,
        onProgress = onProgress,
        onBytes = onBytes,
        chosen = version
    )

    suspend fun installModpack(
        context: android.content.Context,
        project: ModrinthProject,
        selectedVersion: ResourceFileVersion? = null,
        onProgress: (String) -> Unit,
        onBytes: ((Long, Long) -> Unit)? = null
    ): InstalledResource = withContext(Dispatchers.IO) {
        onProgress("读取 CurseForge 整合包")
        val fileName: String
        val url: String
        if (selectedVersion != null) {
            fileName = selectedVersion.fileName
            url = selectedVersion.downloadUrl
        } else {
            val filesRoot = JSONObject(get("${base()}/mods/${project.id}/files?pageSize=10000"))
            val files = filesRoot.optJSONArray("data") ?: JSONArray()
            var packFile: JSONObject? = null
            for (i in 0 until files.length()) {
                val item = files.optJSONObject(i) ?: continue
                if (item.optString("fileName").endsWith(".zip", true)) {
                    packFile = item
                    break
                }
            }
            val file = packFile ?: throw IllegalStateException("整合包没有可下载的 zip")
            fileName = file.optString("fileName")
            val fileId = file.optLong("id")
            url = file.optString("downloadUrl").ifBlank {
                if (fileId > 0) "https://edge.forgecdn.net/files/${fileId / 1000}/${fileId % 1000}/$fileName" else ""
            }
        }
        if (url.isBlank()) throw IllegalStateException("整合包下载地址为空")
        val temp = File(context.cacheDir, "cf-modpack-${project.id}-${System.currentTimeMillis()}.zip")
        onProgress("下载整合包 $fileName")
        download(url, temp, onBytes)
        try {
            var manifestText: String? = null
            java.util.zip.ZipInputStream(temp.inputStream().buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.name == "manifest.json") {
                        manifestText = zip.readBytes().toString(Charsets.UTF_8)
                        break
                    }
                    zip.closeEntry()
                }
            }
            val manifest = JSONObject(manifestText ?: throw IllegalStateException("整合包缺少 manifest.json"))
            val minecraft = manifest.optJSONObject("minecraft")
                ?: throw IllegalStateException("整合包缺少 minecraft 信息")
            val gameVersion = minecraft.optString("version")
            if (gameVersion.isBlank()) throw IllegalStateException("整合包没有指定游戏版本")
            val remote = VersionRepository.loadVersions().firstOrNull { it.id == gameVersion }
                ?: throw IllegalStateException("找不到 Minecraft $gameVersion")
            val loaderId = minecraft.optJSONArray("modLoaders")?.optJSONObject(0)?.optString("id").orEmpty()
            val loader = when {
                loaderId.startsWith("legacyfabric", true) -> "LegacyFabric"
                loaderId.startsWith("fabric", true) -> "Fabric"
                loaderId.startsWith("quilt", true) -> "Quilt"
                loaderId.startsWith("neoforge", true) -> "NeoForge"
                loaderId.startsWith("forge", true) -> "Forge"
                else -> ""
            }
            onProgress("安装整合包运行环境 $gameVersion${if (loader.isBlank()) "" else " · $loader"}")
            val profileId = when (loader) {
                "Fabric", "Quilt", "LegacyFabric" -> VersionRepository.installLoader(context, remote, loader) { p, s ->
                    onProgress("$s ${(p * 100).toInt()}%")
                }
                "Forge", "NeoForge" -> ForgeInstaller.install(context, remote, loader) { p, s ->
                    onProgress("$s ${(p * 100).toInt()}%")
                }
                else -> {
                    VersionRepository.install(context, remote) { p, s ->
                        onProgress("$s ${(p * 100).toInt()}%")
                    }
                    remote.id
                }
            }
            val created = InstanceStore.selected?.takeIf { it.version == profileId }
                ?: throw IllegalStateException("整合包运行环境没有生成实例")
            var packName = project.title.ifBlank { project.slug }.trim().ifBlank { "CurseForge 整合包" }
            if (InstanceStore.instances.any { it.name == packName && it.version != profileId }) {
                packName = "$packName · 整合包"
            }
            InstanceStore.rename(created, packName)
            val instance = InstanceStore.selected?.takeIf { it.version == profileId } ?: created
            val base = InstancePaths.dataDir(instance).apply { mkdirs() }
            onProgress("释放 overrides")
            java.util.zip.ZipInputStream(temp.inputStream().buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name.replace('\\', '/')
                    if (name.startsWith("overrides/")) {
                        val relative = name.removePrefix("overrides/")
                        if (relative.isNotBlank() && !relative.contains("..") && !relative.startsWith("/")) {
                            val target = File(base, relative)
                            if (entry.isDirectory) target.mkdirs() else {
                                target.parentFile?.mkdirs()
                                FileOutputStream(target).use { output -> zip.copyTo(output) }
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
            val manual = manifest.optJSONArray("files") ?: JSONArray()
            val entries = ArrayList<Pair<Long, Long>>()
            for (i in 0 until manual.length()) {
                val item = manual.optJSONObject(i) ?: continue
                val projectId = item.optLong("projectID")
                val itemFileId = item.optLong("fileID")
                if (projectId > 0 && itemFileId > 0) entries.add(projectId to itemFileId)
            }
            val done = java.util.concurrent.atomic.AtomicInteger(0)
            val semaphore = kotlinx.coroutines.sync.Semaphore(6)
            coroutineScope {
                entries.map { (projectId, itemFileId) ->
                    async {
                        semaphore.withPermit {
                            onProgress("下载整合包文件 ${done.get() + 1}/${entries.size}")
                            val detail = runCatching {
                                JSONObject(get("${base()}/mods/$projectId/files/$itemFileId")).optJSONObject("data")
                            }.getOrNull() ?: return@withPermit
                            val name = detail.optString("fileName")
                            if (name.isBlank()) return@withPermit
                            val itemUrl = detail.optString("downloadUrl").ifBlank {
                                "https://edge.forgecdn.net/files/${itemFileId / 1000}/${itemFileId % 1000}/$name"
                            }
                            val target = File(base, "mods/$name")
                            if (!target.isFile || target.length() == 0L) download(itemUrl, target)
                            done.incrementAndGet()
                        }
                    }
                }.awaitAll()
            }
            onProgress("整合包安装完成")
            InstalledResource(packName, fileName)
        } finally {
            temp.delete()
        }
    }

    internal suspend fun installLocalArchive(
        zipFile: File,
        base: File,
        manifest: JSONObject,
        onProgress: (String, Int, Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        onProgress("释放 overrides", 0, 0)
        java.util.zip.ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/')
                if (name.startsWith("overrides/")) {
                    val relative = name.removePrefix("overrides/")
                    if (relative.isNotBlank() && !relative.contains("..") && !relative.startsWith("/")) {
                        val target = File(base, relative)
                        if (entry.isDirectory) target.mkdirs() else {
                            target.parentFile?.mkdirs()
                            FileOutputStream(target).use { output -> zip.copyTo(output) }
                        }
                    }
                }
                zip.closeEntry()
            }
        }
        val manual = manifest.optJSONArray("files") ?: JSONArray()
        val entries = ArrayList<Pair<Long, Long>>()
        for (i in 0 until manual.length()) {
            val item = manual.optJSONObject(i) ?: continue
            val projectId = item.optLong("projectID")
            val itemFileId = item.optLong("fileID")
            if (projectId > 0 && itemFileId > 0) entries.add(projectId to itemFileId)
        }
        val done = java.util.concurrent.atomic.AtomicInteger(0)
        val total = entries.size
        val semaphore = kotlinx.coroutines.sync.Semaphore(6)
        coroutineScope {
            entries.map { (projectId, itemFileId) ->
                async {
                    semaphore.withPermit {
                        val index = done.get()
                        onProgress("下载整合包文件 ${index + 1}/$total", index, total)
                        val detail = runCatching {
                            JSONObject(get("${base()}/mods/$projectId/files/$itemFileId")).optJSONObject("data")
                        }.getOrNull() ?: return@withPermit
                        val name = detail.optString("fileName")
                        if (name.isBlank()) return@withPermit
                        val itemUrl = detail.optString("downloadUrl").ifBlank {
                            "https://edge.forgecdn.net/files/${itemFileId / 1000}/${itemFileId % 1000}/$name"
                        }
                        val target = File(base, "mods/$name")
                        if (!target.isFile || target.length() == 0L) download(itemUrl, target)
                        done.incrementAndGet()
                    }
                }
            }.awaitAll()
        }
        onProgress("整合包安装完成", 100, 100)
    }

    suspend fun install(
        project: ModrinthProject,
        category: String,
        instance: top.tcraft.launcher.model.Instance,
        onProgress: (String) -> Unit,
        onBytes: ((Long, Long) -> Unit)? = null,
        chosen: ResourceFileVersion? = null
    ): InstalledResource = withContext(Dispatchers.IO) {
        val gameRoot = InstancePaths.dataDir(instance)
        val targetDir = File(gameRoot, folder(category)).apply { mkdirs() }
        onProgress("读取 CurseForge 文件列表")
        val wantedLoader = loaderName(instance)
        val root = JSONObject(get("${base()}/mods/${project.id}/files?pageSize=10000"))
        val files = root.optJSONArray("data") ?: JSONArray()
        var selected: JSONObject? = null
        var fallback: JSONObject? = null
        for (i in 0 until files.length()) {
            val item = files.optJSONObject(i) ?: continue
            if (item.optString("fileName").isBlank()) continue
            if (chosen != null && item.optString("fileName") == chosen.fileName) {
                selected = item
                break
            }
            if (chosen != null) continue
            val versions = item.optJSONArray("gameVersions") ?: continue
            var matchesGame = false
            var matchesLoader = wantedLoader.isBlank()
            for (j in 0 until versions.length()) {
                val value = versions.optString(j)
                if (value == instance.version) matchesGame = true
                if (wantedLoader.isNotBlank() && loaderMatches(value, wantedLoader)) matchesLoader = true
            }
            if (!matchesGame) continue
            if (category == "Mod" && wantedLoader.isNotBlank() && !matchesLoader) continue
            if (fallback == null) fallback = item
            if (selected == null || item.optInt("releaseType", 1) == 1) {
                selected = item
                if (item.optInt("releaseType", 1) == 1) break
            }
        }
        val file = selected ?: if (chosen != null) {
            JSONObject()
                .put("fileName", chosen.fileName)
                .put("downloadUrl", chosen.downloadUrl)
        } else {
            fallback ?: throw IllegalStateException("没有适配当前版本/加载器的文件")
        }
        val originalName = file.optString("fileName")
        val fileName = DownloadNaming.preferred(
            project.title,
            if (chosen != null) chosen.versionNumber else file.optString("displayName"),
            originalName
        )
        val fileId = file.optLong("id")
        val fallbackUrl = if (fileId > 0) {
            "https://edge.forgecdn.net/files/${fileId / 1000}/${fileId % 1000}/$originalName"
        } else ""
        val url = file.optString("downloadUrl").ifBlank { fallbackUrl }
        if (url.isBlank()) throw IllegalStateException("没有下载地址")
        val target = File(targetDir, fileName)
        onProgress("下载 $fileName")
        download(url, target, onBytes)
        var installedName = fileName
        if (category == "世界" && target.isFile && fileName.endsWith(".zip", true)) {
            onProgress("安装世界存档")
            val world = InstanceTools.installWorldArchive(target, File(gameRoot, "saves"), project.title)
            target.delete()
            installedName = world.name
        }
        if (category == "Mod") {
            installDependencies(file, instance, targetDir, onProgress, linkedSetOf(project.id), 0)
        }
        InstalledResource(project.title, installedName)
    }

    private suspend fun installDependencies(
        file: JSONObject,
        instance: top.tcraft.launcher.model.Instance,
        targetDir: File,
        onProgress: (String) -> Unit,
        seen: MutableSet<String>,
        depth: Int
    ) {
        if (depth > 8) return
        val dependencies = file.optJSONArray("dependencies") ?: return
        val wantedLoader = loaderName(instance)
        for (i in 0 until dependencies.length()) {
            val dependency = dependencies.optJSONObject(i) ?: continue
            if (dependency.optInt("relationType", 0) != 3) continue
            val projectId = dependency.optLong("modId")
            if (projectId <= 0 || !seen.add(projectId.toString())) continue
            onProgress("解析 CurseForge 前置 $projectId")
            val depRoot = runCatching {
                JSONObject(get("${base()}/mods/$projectId/files?pageSize=10000"))
            }.getOrNull() ?: continue
            val depFiles = depRoot.optJSONArray("data") ?: continue
            var selected: JSONObject? = null
            for (j in 0 until depFiles.length()) {
                val item = depFiles.optJSONObject(j) ?: continue
                val versions = item.optJSONArray("gameVersions") ?: continue
                var matchesGame = false
                var matchesLoader = wantedLoader.isBlank()
                for (k in 0 until versions.length()) {
                    val value = versions.optString(k)
                    if (value == instance.version) matchesGame = true
                    if (wantedLoader.isNotBlank() && loaderMatches(value, wantedLoader)) matchesLoader = true
                }
                if (matchesGame && matchesLoader) {
                    selected = item
                    break
                }
            }
            val depFile = selected ?: continue
            val name = depFile.optString("fileName")
            if (name.isBlank()) continue
            val id = depFile.optLong("id")
            val depUrl = depFile.optString("downloadUrl").ifBlank {
                if (id > 0) "https://edge.forgecdn.net/files/${id / 1000}/${id % 1000}/$name" else ""
            }
            if (depUrl.isBlank()) continue
            val target = File(targetDir, name)
            if (!target.isFile || target.length() == 0L) {
                onProgress("下载前置 $name")
                download(depUrl, target)
            }
            installDependencies(depFile, instance, targetDir, onProgress, seen, depth + 1)
        }
    }

    private fun loaderName(instance: top.tcraft.launcher.model.Instance): String = when {
        instance.loader.contains("LegacyFabric", true) -> "LegacyFabric"
        instance.loader.contains("Fabric", true) -> "Fabric"
        instance.loader.contains("Quilt", true) -> "Quilt"
        instance.loader.contains("NeoForge", true) -> "NeoForge"
        instance.loader.contains("Forge", true) -> "Forge"
        else -> ""
    }

    private fun loaderMatches(value: String, wanted: String): Boolean {
        if (wanted == "Forge") {
            return value.equals("Forge", true) && !value.contains("NeoForge", true)
        }
        if (wanted == "NeoForge") return value.contains("NeoForge", true)
        return value.contains(wanted, true)
    }

    private fun get(url: String): String {
        val connection = NetworkSettings.connection(URL(url)).apply {
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
            setRequestProperty("Accept", "application/json")
            if (key().isNotBlank()) setRequestProperty("x-api-key", key())
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun download(url: String, target: File, onBytes: ((Long, Long) -> Unit)? = null) {
        val candidates = listOf(url, mirrorFile(url)).filter { it.isNotBlank() }.distinct()
        var last: Throwable? = null
        for (candidate in candidates) {
            try {
                Downloader.fetch(
                    url = candidate,
                    target = target,
                    expectedSha256 = null,
                    mirrors = emptyList(),
                    isCancelled = { InstallManager.cancelRequested }
                ) { p -> onBytes?.invoke(p.bytes, p.total) }
                return
            } catch (t: Throwable) {
                last = t
                runCatching { target.delete() }
            }
        }
        throw IllegalStateException(last?.message ?: "下载失败")
    }

    private fun mirrorFile(url: String): String {
        val prefixes = listOf(
            "https://edge.forgecdn.net",
            "https://media.forgecdn.net",
            "https://mediafilez.forgecdn.net"
        )
        for (prefix in prefixes) {
            if (url.startsWith(prefix)) return "https://mod.mcimirror.top" + url.substring(prefix.length)
        }
        return ""
    }
}
