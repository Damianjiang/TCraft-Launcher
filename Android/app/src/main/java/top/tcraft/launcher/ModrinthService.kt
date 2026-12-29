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

data class ModrinthProject(
    val id: String,
    val slug: String,
    val title: String,
    val description: String,
    val author: String,
    val downloads: Long,
    val iconUrl: String,
    val categories: List<String>,
    val source: String = "modrinth",
    val classId: Int = 0,
    val url: String = ""
)

data class InstalledResource(
    val title: String,
    val fileName: String
)

// A dependency project resolved from the official "Get multiple projects" API.
data class DepProject(
    val id: String,
    val title: String,
    val slug: String,
    val description: String,
    val iconUrl: String,
    val projectType: String
)

data class ResourceFileVersion(
    val id: String,
    val name: String,
    val versionNumber: String,
    val gameVersions: List<String>,
    val loaders: List<String>,
    val fileName: String,
    val downloadUrl: String,
    val downloads: Long,
    val date: String,
    val requiredDependencies: List<String> = emptyList(),
    val optionalDependencies: List<String> = emptyList()
)

data class ModUpdate(
    val file: File,
    val projectId: String,
    val currentName: String,
    val latestName: String,
    val downloadUrl: String,
    val fileName: String
)

object ModrinthService {
    private const val KEEP_BACKUPS = 3
    private const val BACKUP_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
    private const val MIRROR_API = "https://mod.mcimirror.top/modrinth/v2"
    private const val OFFICIAL_API = "https://api.modrinth.com/v2"
    private val API: String
        get() = if (VersionRepository.downloadSource() == 1) OFFICIAL_API else MIRROR_API

    private fun projectType(category: String): String = when (category) {
        "Mod" -> "mod"
        "整合包" -> "modpack"
        "资源包" -> "resourcepack"
        "光影包" -> "shader"
        "数据包" -> "datapack"
        "世界" -> "world"
        else -> "mod"
    }

    suspend fun search(
        category: String,
        query: String,
        gameVersion: String = "",
        loader: String = "",
        tag: String = "",
        offset: Int = 0,
        limit: Int = 20
    ): List<ModrinthProject> = withContext(Dispatchers.IO) {
        val context = LauncherPrefs.appContext
        val plan = context?.let { EngineManager.plan(it, query, EngineManager.typeOf(category)) }
        val needsEngine = plan == null && context != null && query.isNotBlank() &&
            EngineManager.hasHan(query) && !EngineManager.installed(context)
        val effectiveQuery = plan?.englishQuery ?: if (needsEngine) "" else query
        val facets = JSONArray().put(JSONArray().put("project_type:${projectType(category)}"))
        if (gameVersion.isNotBlank()) facets.put(JSONArray().put("versions:$gameVersion"))
        if (loader.isNotBlank()) facets.put(JSONArray().put("loaders:$loader"))
        if (tag.isNotBlank()) facets.put(JSONArray().put("categories:$tag"))
        val url = buildString {
            append("$API/search?limit=${limit.coerceIn(1, 100)}&offset=${offset.coerceAtLeast(0)}&index=${if (effectiveQuery.isBlank()) "downloads" else "relevance"}")
            if (effectiveQuery.isNotBlank()) append("&query=${URLEncoder.encode(effectiveQuery, "UTF-8")}")
            append("&facets=${URLEncoder.encode(facets.toString(), "UTF-8")}")
        }
        val root = JSONObject(get(url))
        val hits = root.optJSONArray("hits") ?: JSONArray()
        val result = ArrayList<ModrinthProject>(hits.length())
        for (i in 0 until hits.length()) {
            val hit = hits.optJSONObject(i) ?: continue
            val categories = ArrayList<String>()
            hit.optJSONArray("categories")?.let { array ->
                for (j in 0 until array.length()) categories.add(array.optString(j))
            }
            result.add(
                ModrinthProject(
                    id = hit.optString("project_id"),
                    slug = hit.optString("slug"),
                    title = hit.optString("title"),
                    description = hit.optString("description"),
                    author = hit.optString("author"),
                    downloads = hit.optLong("downloads"),
                    iconUrl = hit.optString("icon_url"),
                    categories = categories,
                    url = "https://modrinth.com/project/${hit.optString("slug")}"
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
        val array = JSONArray(get("$API/project/${project.id}/version"))
        val result = ArrayList<ResourceFileVersion>(array.length())
        for (i in 0 until array.length()) {
            val version = array.optJSONObject(i) ?: continue
            val files = version.optJSONArray("files") ?: continue
            var fileJson: JSONObject? = null
            for (j in 0 until files.length()) {
                val candidate = files.optJSONObject(j) ?: continue
                if (candidate.optBoolean("primary", false)) {
                    fileJson = candidate
                    break
                }
                if (fileJson == null) fileJson = candidate
            }
            val file = fileJson ?: continue
            val url = file.optString("url")
            if (url.isBlank()) continue
            result.add(
                ResourceFileVersion(
                    id = version.optString("id"),
                    name = version.optString("name"),
                    versionNumber = version.optString("version_number"),
                    gameVersions = version.optJSONArray("game_versions")?.toStringList().orEmpty(),
                    loaders = version.optJSONArray("loaders")?.toStringList().orEmpty(),
                    fileName = file.optString("filename").ifBlank { "${project.slug}.jar" },
                    downloadUrl = url,
                    downloads = version.optLong("downloads"),
                    date = version.optString("date_published"),
                    requiredDependencies = version.dependencyIds("required"),
                    optionalDependencies = version.dependencyIds("optional")
                )
            )
        }
        result.sortedByDescending { it.date }
    }

    suspend fun detail(project: ModrinthProject): String = withContext(Dispatchers.IO) {
        val root = JSONObject(get("$API/project/${project.id}"))
        root.optString("body")
    }

    private fun JSONObject.dependencyIds(kind: String): List<String> {
        val deps = optJSONArray("dependencies") ?: return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until deps.length()) {
            val dep = deps.optJSONObject(i) ?: continue
            if (dep.optString("dependency_type", "required") != kind) continue
            val id = dep.optString("project_id")
            if (id.isNotBlank() && !out.contains(id)) out.add(id)
        }
        return out
    }

    // The official "Get multiple projects" response uses id, not project_id.
    suspend fun projectsInfo(ids: List<String>): JSONArray = withContext(Dispatchers.IO) {
        val body = JSONArray().apply { ids.forEach { put(it.replace("\"", "")) } }
        JSONArray(get("$API/projects?ids=${URLEncoder.encode(body.toString(), "UTF-8")}"))
    }

    suspend fun projectInfo(id: String): JSONObject = withContext(Dispatchers.IO) {
        JSONObject(get("$API/project/${URLEncoder.encode(id.trim(), "UTF-8")}"))
    }

    fun parseDepProject(m: JSONObject, fallbackType: String): DepProject? {
        val id = m.optString("id").ifBlank { m.optString("project_id") }
        if (id.isBlank()) return null
        var icon = ""
        for (key in arrayOf("icon_url", "iconUrl", "icon")) {
            val v = m.optString(key, "").trim()
            if (v.isNotEmpty() && v != "null") { icon = v; break }
        }
        val rawType = m.opt("project_type")
        var type = if (rawType is String) rawType else ""
        if (type.isEmpty() && rawType is JSONArray) {
            for (i in 0 until rawType.length()) {
                val candidate = rawType.optString(i)
                if (candidate.isNotEmpty()) { type = candidate; break }
            }
        }
        return DepProject(
            id = id,
            title = m.optString("title").ifBlank { m.optString("slug").ifBlank { id } },
            slug = m.optString("slug"),
            description = m.optString("description"),
            iconUrl = icon,
            projectType = type.ifEmpty { fallbackType }
        )
    }

    // A single stale id makes the batch API return nothing; single lookups fill
    // in the gaps so the dependency section never disappears as a whole.
    suspend fun resolveDepProjects(ids: List<String>, fallbackType: String): Map<String, DepProject> =
        withContext(Dispatchers.IO) {
            val out = LinkedHashMap<String, DepProject>()
            try {
                val array = projectsInfo(ids)
                for (i in 0 until array.length()) {
                    val hit = parseDepProject(array.optJSONObject(i) ?: continue, fallbackType)
                    if (hit != null) out[hit.id] = hit
                }
            } catch (e: Exception) {
                AppLog.log("Modrinth", "batch project info failed: ${e.javaClass.simpleName}")
            }
            val missing = ids.filter { !out.containsKey(it) }.take(12)
            if (missing.isNotEmpty()) {
                val gate = kotlinx.coroutines.sync.Semaphore(4)
                val found = coroutineScope {
                    missing.map { id ->
                        async(Dispatchers.IO) {
                            gate.withPermit {
                                try {
                                    parseDepProject(projectInfo(id), fallbackType)
                                } catch (e: Exception) {
                                    AppLog.log("Modrinth", "project info $id failed: ${e.javaClass.simpleName}")
                                    null
                                }
                            }
                        }
                    }.awaitAll()
                }
                found.filterNotNull().forEach { out[it.id] = it }
            }
            out
        }

    suspend fun installVersion(        project: ModrinthProject,
        category: String,
        version: ResourceFileVersion,
        instance: top.tcraft.launcher.model.Instance,
        onProgress: (String) -> Unit,
        onBytes: ((Long, Long) -> Unit)? = null
    ): InstalledResource = withContext(Dispatchers.IO) {
        val type = projectType(category)
        val base = InstancePaths.dataDir(instance)
        val targetDir = when (type) {
            "mod" -> File(base, "mods")
            "resourcepack" -> File(base, "resourcepacks")
            "shader" -> File(base, "shaderpacks")
            "datapack" -> {
                val world = InstanceTools.saves(instance).maxByOrNull { it.lastPlayed }?.dir
                if (world != null) File(world, "datapacks") else File(base, "datapacks")
            }
            "world" -> File(base, "saves")
            else -> File(base, "modpacks")
        }.apply { mkdirs() }
        val targetFile = DownloadNaming.preferred(version.name.ifBlank { project.title }, version.versionNumber, version.fileName)
        val target = File(targetDir, targetFile)
        onProgress("下载 $targetFile")
        download(version.downloadUrl, target, onBytes)
        var installedName = targetFile
        if (type == "world" && target.isFile && targetFile.endsWith(".zip", true)) {
            onProgress("安装世界存档")
            val world = InstanceTools.installWorldArchive(target, File(base, "saves"), project.title)
            target.delete()
            installedName = world.name
        }
        if (type == "mod" && autoResolveDeps() && version.requiredDependencies.isNotEmpty()) {
            val dependencyJson = JSONObject().put(
                "dependencies",
                JSONArray().apply {
                    version.requiredDependencies.forEach { id ->
                        put(
                            JSONObject()
                                .put("project_id", id)
                                .put("dependency_type", "required")
                        )
                    }
                }
            )
            installDependencies(
                dependencyJson,
                instance,
                base,
                onProgress,
                linkedSetOf(project.id),
                0
            )
        }
        InstalledResource(project.title, installedName)
    }

    private fun JSONArray.toStringList(): List<String> {
        val out = ArrayList<String>(length())
        for (i in 0 until length()) out.add(optString(i))
        return out
    }

    suspend fun install(
        project: ModrinthProject,
        category: String,
        instance: top.tcraft.launcher.model.Instance,
        onProgress: (String) -> Unit
    ): InstalledResource = withContext(Dispatchers.IO) {
        val type = projectType(category)
        val base = InstancePaths.dataDir(instance)
        val targetDir = when (type) {
            "mod" -> File(base, "mods")
            "resourcepack" -> File(base, "resourcepacks")
            "shader" -> File(base, "shaderpacks")
            "datapack" -> File(base, "datapacks")
            "world" -> File(base, "saves")
            else -> File(base, "modpacks")
        }.apply { mkdirs() }

        val gameVersion = instance.version
        val loader = when {
            instance.loader.contains("Fabric", true) -> "fabric"
            instance.loader.contains("Forge", true) -> "forge"
            instance.loader.contains("NeoForge", true) -> "neoforge"
            instance.loader.contains("Quilt", true) -> "quilt"
            else -> ""
        }
        val versionsUrl = buildString {
            append("$API/project/${project.id}/version")
            append("?game_versions=${URLEncoder.encode("[\"$gameVersion\"]", "UTF-8")}")
            if (loader.isNotBlank() && type == "mod") {
                append("&loaders=${URLEncoder.encode("[\"$loader\"]", "UTF-8")}")
            }
        }
        val versions = JSONArray(runCatching { get(versionsUrl) }.getOrElse {
            get("$API/project/${project.id}/version")
        })
        if (versions.length() == 0) throw IllegalStateException("没有适配 $gameVersion 的版本")
        val version = versions.optJSONObject(0) ?: throw IllegalStateException("版本数据无效")
        val files = version.optJSONArray("files") ?: throw IllegalStateException("没有可下载文件")
        var fileJson: JSONObject? = null
        for (i in 0 until files.length()) {
            val candidate = files.optJSONObject(i) ?: continue
            if (candidate.optBoolean("primary", false)) {
                fileJson = candidate
                break
            }
            if (fileJson == null) fileJson = candidate
        }
        val file = fileJson ?: throw IllegalStateException("没有可下载文件")
        val fileName = DownloadNaming.preferred(
            project.title,
            version.optString("version_number"),
            file.optString("filename").ifBlank { "${project.slug}.jar" }
        )
        val url = file.optString("url")
        if (url.isBlank()) throw IllegalStateException("下载地址为空")
        val target = File(targetDir, fileName)
        onProgress("下载 $fileName")
        download(url, target)
        if (type == "mod" && autoResolveDeps()) {
            installDependencies(version, instance, base, onProgress, linkedSetOf(project.id), 0)
        }
        if (type == "modpack" && fileName.endsWith(".mrpack", true)) {
            unpackMrpack(target, base, { msg, _, _ -> onProgress(msg) }, LocalModpack.packBase(target))
        }
        InstalledResource(project.title, fileName)
    }

    private fun autoResolveDeps(): Boolean =
        LauncherPrefs.settingBool("AutoResolveModDependencies", true)

    private suspend fun installDependencies(
        version: JSONObject,
        instance: top.tcraft.launcher.model.Instance,
        base: File,
        onProgress: (String) -> Unit,
        seen: MutableSet<String>,
        depth: Int,
        installedNames: Set<String> = emptySet()
    ) {
        if (!autoResolveDeps() || depth > 32) return
        val dependencies = version.optJSONArray("dependencies") ?: return
        // List the target folder once; every dependency shares this snapshot.
        val names = if (installedNames.isEmpty()) {
            File(base, "mods").listFiles()?.mapTo(HashSet()) { it.name.lowercase() }.orEmpty()
        } else installedNames
        val gameVersion = instance.version
        val loader = when {
            instance.loader.contains("Fabric", true) -> "fabric"
            instance.loader.contains("Forge", true) -> "forge"
            instance.loader.contains("NeoForge", true) -> "neoforge"
            instance.loader.contains("Quilt", true) -> "quilt"
            else -> ""
        }
        for (i in 0 until dependencies.length()) {
            val dependency = dependencies.optJSONObject(i) ?: continue
            if (dependency.optString("dependency_type", "required") != "required") continue
            val projectId = dependency.optString("project_id")
            if (projectId.isBlank() || !seen.add(projectId)) continue
            onProgress("解析前置模组 $projectId")
            val versionsUrl = buildString {
                append("$API/project/$projectId/version")
                append("?game_versions=${URLEncoder.encode("[\"$gameVersion\"]", "UTF-8")}")
                if (loader.isNotBlank()) append("&loaders=${URLEncoder.encode("[\"$loader\"]", "UTF-8")}")
            }
            val versions = JSONArray(runCatching { get(versionsUrl) }.getOrElse {
                get("$API/project/$projectId/version")
            })
            val dependencyVersion = versions.optJSONObject(0) ?: continue
            val files = dependencyVersion.optJSONArray("files") ?: continue
            var fileJson: JSONObject? = null
            for (j in 0 until files.length()) {
                val candidate = files.optJSONObject(j) ?: continue
                if (candidate.optBoolean("primary", false)) {
                    fileJson = candidate
                    break
                }
                if (fileJson == null) fileJson = candidate
            }
            val file = fileJson ?: continue
            val fileName = file.optString("filename").ifBlank { "$projectId.jar" }
            val url = file.optString("url")
            if (url.isBlank()) continue
            val target = File(base, "mods").apply { mkdirs() }.resolve(fileName)
            if (!names.contains(fileName.lowercase())) {
                onProgress("下载前置 $fileName")
                download(url, target)
            }
            installDependencies(dependencyVersion, instance, base, onProgress, seen, depth + 1, names)
        }
    }

    suspend fun checkUpdates(instance: top.tcraft.launcher.model.Instance): List<ModUpdate> = withContext(Dispatchers.IO) {
        val jars = File(InstancePaths.dataDir(instance), "mods").listFiles()
            ?.filter { it.isFile && it.name.endsWith(".jar") }.orEmpty()
        if (jars.isEmpty()) return@withContext emptyList()
        val hashToFile = LinkedHashMap<String, File>()
        jars.forEach { jar -> runCatching { hashToFile[Digests.sha1(jar)] = jar } }
        if (hashToFile.isEmpty()) return@withContext emptyList()
        val hashes = JSONArray().apply { hashToFile.keys.forEach { put(it) } }
        val body = JSONObject()
            .put("hashes", hashes)
            .put("algorithm", "sha1")
        val current = JSONObject(post("$API/version_files", body))
        val updateBody = JSONObject()
            .put("hashes", hashes)
            .put("algorithm", "sha1")
            .put("game_versions", JSONArray().put(instance.version))
        loaderOf(instance)?.let { updateBody.put("loaders", JSONArray().put(it)) }
        val latest = JSONObject(post("$API/version_files/update", updateBody))
        val result = ArrayList<ModUpdate>()
        hashToFile.forEach { (hash, file) ->
            val old = current.optJSONObject(hash) ?: return@forEach
            val fresh = latest.optJSONObject(hash) ?: return@forEach
            if (old.optString("id") == fresh.optString("id")) return@forEach
            val files = fresh.optJSONArray("files") ?: return@forEach
            val primary = (0 until files.length())
                .mapNotNull { files.optJSONObject(it) }
                .firstOrNull { it.optBoolean("primary", false) }
                ?: files.optJSONObject(0) ?: return@forEach
            val url = primary.optString("url")
            if (url.isBlank()) return@forEach
            result.add(
                ModUpdate(
                    file = file,
                    projectId = fresh.optString("project_id"),
                    currentName = old.optString("version_number").ifBlank { file.name },
                    latestName = fresh.optString("version_number").ifBlank { fresh.optString("name") },
                    downloadUrl = url,
                    fileName = primary.optString("filename").ifBlank { file.name }
                )
            )
        }
        result
    }

    suspend fun applyUpdate(update: ModUpdate): File = withContext(Dispatchers.IO) {
        val parent = update.file.parentFile
        val target = File(parent, update.fileName)
        val temp = File(parent, ".${update.fileName}.tcl-tmp")
        download(update.downloadUrl, temp)
        if (!temp.isFile || temp.length() == 0L) throw IllegalStateException("下载的文件为空")
        val backupDir = File(parent, ".tcl-backup/${System.currentTimeMillis()}")
        runCatching {
            backupDir.mkdirs()
            update.file.copyTo(File(backupDir, update.file.name), overwrite = true)
        }
        if (target.absolutePath != update.file.absolutePath && target.isFile) {
            runCatching { target.copyTo(File(backupDir, target.name), overwrite = true) }
        }
        pruneBackups(parent)
        temp.commitTo(target)
        if (target.absolutePath != update.file.absolutePath && update.file.isFile) {
            update.file.delete()
        }
        target
    }

    private fun pruneBackups(parent: File?) {
        val backupRoot = File(parent ?: return, ".tcl-backup")
        val dirs = backupRoot.listFiles()?.filter { it.isDirectory }?.sortedByDescending { it.lastModified() }
            ?: return
        val cutoff = System.currentTimeMillis() - BACKUP_MAX_AGE_MS
        dirs.forEachIndexed { index, dir ->
            if (index >= KEEP_BACKUPS || dir.lastModified() < cutoff) {
                runCatching { dir.deleteRecursively() }
            }
        }
    }

    internal suspend fun projectVersionsJson(idOrSlug: String, gameVersions: List<String> = emptyList()): JSONArray =
        withContext(Dispatchers.IO) {
            val clean = idOrSlug.trim()
            if (clean.isEmpty()) throw IllegalStateException(Lang.translate("项目 ID 为空"))
            val baseUrl = "$API/project/${URLEncoder.encode(clean, "UTF-8")}/version"
            val url = if (gameVersions.isEmpty()) {
                baseUrl
            } else {
                val arr = JSONArray().apply { gameVersions.forEach { put(it) } }
                "$baseUrl?game_versions=${URLEncoder.encode(arr.toString(), "UTF-8")}"
            }
            JSONArray(get(url))
        }

    internal suspend fun downloadRaw(
        url: String,
        target: File,
        onBytes: ((Long, Long) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        if (url.isBlank()) throw IllegalStateException(Lang.translate("下载地址为空"))
        download(url, target, onBytes)
    }

    suspend fun downloadFile(url: String, target: File) = withContext(Dispatchers.IO) {
        download(url, target)
        target
    }

    suspend fun checkResourceUpdates(
        instance: top.tcraft.launcher.model.Instance,
        folder: String
    ): List<ModUpdate> = withContext(Dispatchers.IO) {
        val files = File(InstancePaths.dataDir(instance), folder).listFiles()
            ?.filter { it.isFile && it.name.endsWith(".zip", true) }.orEmpty()
        if (files.isEmpty()) return@withContext emptyList()
        val hashToFile = LinkedHashMap<String, File>()
        files.forEach { file -> runCatching { hashToFile[Digests.sha1(file)] = file } }
        if (hashToFile.isEmpty()) return@withContext emptyList()
        val hashes = JSONArray().apply { hashToFile.keys.forEach { put(it) } }
        val current = JSONObject(post("$API/version_files", JSONObject().put("hashes", hashes).put("algorithm", "sha1")))
        val updateBody = JSONObject()
            .put("hashes", hashes)
            .put("algorithm", "sha1")
            .put("game_versions", JSONArray().put(instance.version))
        val latest = JSONObject(post("$API/version_files/update", updateBody))
        val result = ArrayList<ModUpdate>()
        hashToFile.forEach { (hash, file) ->
            val old = current.optJSONObject(hash) ?: return@forEach
            val fresh = latest.optJSONObject(hash) ?: return@forEach
            if (old.optString("id") == fresh.optString("id")) return@forEach
            val filesJson = fresh.optJSONArray("files") ?: return@forEach
            val primary = (0 until filesJson.length())
                .mapNotNull { filesJson.optJSONObject(it) }
                .firstOrNull { it.optBoolean("primary", false) }
                ?: filesJson.optJSONObject(0) ?: return@forEach
            val url = primary.optString("url")
            if (url.isBlank()) return@forEach
            result.add(
                ModUpdate(
                    file = file,
                    projectId = fresh.optString("project_id"),
                    currentName = old.optString("version_number").ifBlank { file.name },
                    latestName = fresh.optString("version_number").ifBlank { fresh.optString("name") },
                    downloadUrl = url,
                    fileName = primary.optString("filename").ifBlank { file.name }
                )
            )
        }
        result
    }

    private fun loaderOf(instance: top.tcraft.launcher.model.Instance): String? = when {
        instance.loader.contains("Fabric", true) -> "fabric"
        instance.loader.contains("NeoForge", true) -> "neoforge"
        instance.loader.contains("Forge", true) -> "forge"
        instance.loader.contains("Quilt", true) -> "quilt"
        else -> null
    }

    private fun post(url: String, body: JSONObject): String {
        val connection = NetworkSettings.connection(URL(url)).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    internal fun unzipArchive(zipFile: File, base: File, onProgress: (String, Int, Int) -> Unit) {
        base.mkdirs()
        LocalModpack.openZip(zipFile).use { zip ->
            val entries = java.util.Collections.list(zip.entries()).filter { entry ->
                if (entry.isDirectory) return@filter false
                val name = entry.name.replace('\\', '/')
                name.isNotBlank() && !name.contains("..") && !name.startsWith("/")
            }
            val total = entries.size
            var done = 0
            var lastUpdate = 0L
            onProgress("准备解压", 0, total)
            for (entry in entries) {
                val name = entry.name.replace('\\', '/')
                val target = File(base, name)
                target.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
                done++
                val now = System.currentTimeMillis()
                if (now - lastUpdate > 80 || done == total) {
                    lastUpdate = now
                    onProgress("解压 $name", done, total)
                }
            }
            onProgress("完成", total, total)
        }
    }

    internal suspend fun unpackMrpack(
        pack: File,
        base: File,
        onProgress: (String, Int, Int) -> Unit,
        prefix: String = ""
    ) {
        val overridesDir = File(base, ".tcl_modpack_tmp")
        overridesDir.deleteRecursively()
        overridesDir.mkdirs()
        var total = 0
        try {
            LocalModpack.openZip(pack).use { zip ->
                val entries = java.util.Collections.list(zip.entries())
                val indexJson = entries.firstOrNull {
                    it.name.replace('\\', '/').equals(prefix + "modrinth.index.json", true)
                }?.let { entry ->
                    zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
                }
                val downloads = ArrayList<Pair<String, String>>()
                indexJson?.let { raw ->
                    val files = runCatching { JSONObject(raw).optJSONArray("files") }.getOrNull()
                    if (files != null) {
                        for (i in 0 until files.length()) {
                            val entry = files.optJSONObject(i) ?: continue
                            val env = entry.optJSONObject("env")
                            if (env?.optString("client") == "unsupported") continue
                            val path = entry.optString("path").replace('\\', '/')
                            if (path.isBlank() || path.contains("..") || path.startsWith("/")) continue
                            val urls = entry.optJSONArray("downloads") ?: continue
                            val url = if (urls.length() > 0) urls.optString(0) else ""
                            if (url.isNotBlank()) downloads.add(path to url)
                        }
                    }
                }
                val overrides = entries.filter { entry ->
                    if (entry.isDirectory) return@filter false
                    val name = entry.name.replace('\\', '/')
                    val overridesPrefix = prefix + "overrides/"
                    if (!name.startsWith(overridesPrefix, true)) return@filter false
                    val relative = name.substring(overridesPrefix.length)
                    relative.isNotBlank() && !relative.contains("..") && !relative.startsWith("/")
                }
                total = overrides.size + downloads.size
                var done = 0
                var lastUpdate = 0L
                onProgress("准备整合包", 0, total)
                for (entry in overrides) {
                    val name = entry.name.replace('\\', '/')
                    val relative = name.substring((prefix + "overrides/").length)
                    val target = File(overridesDir, relative)
                    target.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input ->
                        FileOutputStream(target).use { output -> input.copyTo(output) }
                    }
                    done++
                    val now = System.currentTimeMillis()
                    if (now - lastUpdate > 80 || done == total) {
                        lastUpdate = now
                        onProgress("解压 $relative", done, total)
                    }
                }
                val finished = java.util.concurrent.atomic.AtomicInteger(done)
                val skipped = java.util.concurrent.atomic.AtomicInteger(0)
                val semaphore = kotlinx.coroutines.sync.Semaphore(6)
                coroutineScope {
                    downloads.map { (path, url) ->
                        async {
                            semaphore.withPermit {
                                val target = File(base, path)
                                target.parentFile?.mkdirs()
                                onProgress("下载 $path", finished.get(), total)
                                // Tolerate missing files deleted by the pack author.
                                try {
                                    download(url, target)
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    skipped.incrementAndGet()
                                    runCatching { target.delete() }
                                    AppLog.log("Modpack", "skip $path: ${e.message}")
                                }
                                val count = finished.incrementAndGet()
                                onProgress("下载 $path", count, total)
                            }
                        }
                    }.awaitAll()
                }
                if (skipped.get() > 0) {
                    onProgress("跳过 ${skipped.get()} 个无法下载的文件", total, total)
                }
            }
            onProgress("应用覆盖文件", total, total)
            overridesDir.copyRecursively(base, overwrite = true)
        } finally {
            overridesDir.deleteRecursively()
        }
    }

    private suspend fun download(url: String, target: File, onBytes: ((Long, Long) -> Unit)? = null) {
        val mirror = if (url.startsWith("https://cdn.modrinth.com")) {
            "https://mod.mcimirror.top" + url.removePrefix("https://cdn.modrinth.com")
        } else {
            ""
        }
        val candidates = if (VersionRepository.downloadSource() == 1) {
            listOf(url)
        } else {
            listOf(mirror, url).filter { it.isNotBlank() }.distinct()
        }
        var lastError: Exception? = null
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
            } catch (e: Exception) {
                lastError = e
                target.delete()
            }
        }
        throw lastError ?: IllegalStateException("下载失败")
    }

    private fun get(url: String): String {
        val candidates = when {
            VersionRepository.downloadSource() == 1 -> listOf(url)
            url.startsWith(MIRROR_API) -> listOf(url, OFFICIAL_API + url.removePrefix(MIRROR_API))
            url.startsWith(OFFICIAL_API) -> listOf(url, MIRROR_API + url.removePrefix(OFFICIAL_API))
            else -> listOf(url)
        }
        var lastError: Exception? = null
        for (candidate in candidates.distinct()) {
            val connection = NetworkSettings.connection(URL(candidate)).apply {
                connectTimeout = NetworkSettings.timeoutMs()
                readTimeout = NetworkSettings.timeoutMs()
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (e: Exception) {
                lastError = e
            } finally {
                connection.disconnect()
            }
        }
        throw lastError ?: IllegalStateException("网络请求失败")
    }
}
