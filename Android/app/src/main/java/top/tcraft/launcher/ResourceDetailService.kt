package top.tcraft.launcher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import top.tcraft.launcher.model.Instance
import java.io.File
import java.util.Locale

object ResourceDetailService {

    data class DepBundle(
        val projects: Map<String, DepProject> = emptyMap(),
        val instanceSummary: String = "",
        val installedIds: Set<String> = emptySet()
    )

    data class UnresolvedDep(val id: String, val reason: String)

    data class DepDownload(val name: String, val version: ResourceVersion)

    private val versionCacheLock = Any()
    private val versionCache = LinkedHashMap<String, List<ResourceVersion>>()
    private val depVersionsLock = Any()
    private val depVersionsCache = HashMap<String, List<ResourceVersion>>()

    fun projectKey(info: ResourceInfo): String = info.projectId.ifBlank { info.slug }

    fun clearVersionCache(info: ResourceInfo) {
        val key = info.platform + ":" + projectKey(info)
        synchronized(versionCacheLock) {
            versionCache.keys.removeIf { it.startsWith("$key|") }
        }
        synchronized(depVersionsLock) {
            depVersionsCache.clear()
        }
    }

    suspend fun loadVersions(info: ResourceInfo): List<ResourceVersion> = withContext(Dispatchers.IO) {
        val expected = expectedType(info)
        val cacheId = info.platform + ":" + projectKey(info) + "|" + expected
        synchronized(versionCacheLock) {
            versionCache[cacheId]?.let { return@withContext it }
        }
        val pid = projectKey(info)
        if (pid.isBlank()) throw IllegalStateException(Lang.translate("项目 ID 为空"))
        val list = ArrayList<ResourceVersion>()
        if (info.isCurseForge()) {
            if (!pid.matches(Regex("\\d{1,18}"))) {
                throw IllegalStateException(Lang.translate("该收藏缺少 CurseForge 的数字 id，请取消收藏后重新收藏"))
            }
            val arr = CurseForgeService.projectFilesJson(pid.toLong())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val v = ResourceVersion.fromCurseForgeJson(obj, expected)
                if (v.downloadUrls.isNotEmpty()) list.add(v)
            }
        } else {
            val arr = ModrinthService.projectVersionsJson(pid)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val v = ResourceVersion.fromModrinthJson(obj, expected)
                if (v.downloadUrls.isNotEmpty()) list.add(v)
            }
        }
        synchronized(versionCacheLock) {
            if (versionCache.size >= 16) versionCache.remove(versionCache.keys.first())
            versionCache[cacheId] = list
        }
        list
    }

    fun expectedType(info: ResourceInfo): String =
        info.resourceType.ifBlank { info.projectType.ifBlank { "mod" } }

    fun resultsForFilter(info: ResourceInfo, all: List<ResourceVersion>): List<ResourceVersion> {
        val target = expectedType(info)
        if (target == "shader" || target == "resourcepack") return all
        return all.filter { it.resourceType == target }
    }

    fun hasAlternativeType(info: ResourceInfo, all: List<ResourceVersion>?): Boolean {
        val target = expectedType(info)
        val other = when (target) {
            "mod" -> "datapack"
            "datapack" -> "mod"
            else -> ""
        }
        if (other.isEmpty() || all == null) return false
        return all.any { it.resourceType == other }
    }

    suspend fun resolveDependencies(
        info: ResourceInfo,
        list: List<ResourceVersion>
    ): DepBundle = withContext(Dispatchers.IO) {
        val instance = InstanceStore.selected
        val summary = instanceSummary(instance)
        val auto = LauncherPrefs.settingBool("AutoResolveModDependencies", true)
        val ids = LinkedHashSet<String>()
        if (auto) {
            for (v in list) {
                ids.addAll(v.rawDependencies)
                ids.addAll(v.optionalDependencies)
            }
        }
        if (ids.isEmpty()) {
            return@withContext DepBundle(emptyMap(), summary, emptySet())
        }
        val idList = ids.toList()
        val projects = HashMap<String, DepProject>()
        if (info.isCurseForge()) {
            val gate = Semaphore(8)
            withTimeoutOrNull(25_000L) {
                coroutineScope {
                    idList.map { id ->
                        async {
                            gate.withPermit {
                                runCatching { CurseForgeService.projectInfoDep(id, info.projectType) }
                                    .getOrElse {
                                        if (it is kotlinx.coroutines.CancellationException) throw it
                                        null
                                    }
                            }
                        }
                    }.awaitAll().filterNotNull().forEach { projects[it.id] = it }
                }
            }
        } else {
            val resolved = runCatching {
                ModrinthService.resolveDepProjects(idList, info.projectType)
            }.getOrElse {
                if (it is kotlinx.coroutines.CancellationException) throw it
                emptyMap()
            }
            projects.putAll(resolved)
        }
        val modsDir = instance?.let { instanceModsDir(it) }
        val names = normalizedModNames(modsDir)
        val installed = HashSet<String>()
        for ((id, p) in projects) {
            if (matchesInstalled(dependencyKeys(p.slug, p.title), names)) installed.add(id)
        }
        DepBundle(projects, summary, installed)
    }

    fun instanceVanillaVersion(ins: Instance?): String {
        if (ins == null) return ""
        var current = ins.version.trim()
        val root = File(ins.gameDir)
        val versionsDir = File(root, "versions")
        repeat(12) {
            if (current.isEmpty() || current.contains('/') || current.contains('\\') || current.contains("..")) {
                return current
            }
            val jsonFile = File(versionsDir, "$current/$current.json")
            if (!jsonFile.isFile) return current
            val obj = runCatching { JSONObject(jsonFile.readText(Charsets.UTF_8)) }.getOrNull() ?: return current
            val parent = obj.optString("inheritsFrom", "").trim()
            if (parent.isEmpty() || parent == current) return current
            current = parent
        }
        return current
    }

    fun instanceLoaderKey(ins: Instance?): String {
        val l = ins?.loader?.trim().orEmpty()
        if (l.isEmpty() || l == "原版" || l.equals("vanilla", true)) return ""
        if (l.equals("LegacyFabric", true)) return "fabric"
        return l.lowercase(Locale.ROOT)
    }

    fun instanceModsDir(ins: Instance): File = File(InstancePaths.dataDir(ins), "mods")

    fun instanceSummary(ins: Instance?): String {
        if (ins == null) return ""
        val ver = instanceVanillaVersion(ins).ifEmpty { "?" }
        val loader = instanceLoaderKey(ins)
        return ins.name + " · MC " + ver + (if (loader.isEmpty()) "" else " · $loader")
    }

    private fun dependencyKeys(slug: String?, depName: String?): List<String> {
        val keys = ArrayList<String>()
        for (raw in listOf(slug, depName)) {
            if (raw.isNullOrEmpty()) continue
            val k = raw.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
            if (k.length >= 4) keys.add(k)
        }
        return keys
    }

    private fun normalizedModNames(dir: File?): Set<String> {
        if (dir == null || !dir.isDirectory) return emptySet()
        return dir.listFiles()?.mapTo(HashSet()) {
            it.name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
        } ?: emptySet()
    }

    private fun matchesInstalled(keys: List<String>, names: Set<String>): Boolean {
        if (keys.isEmpty()) return false
        for (name in names) {
            for (k in keys) {
                if (name.contains(k)) return true
            }
        }
        return false
    }

    fun isDepInstalled(depId: String, bundle: DepBundle): Boolean = bundle.installedIds.contains(depId)

    fun dependencySummary(v: ResourceVersion, bundle: DepBundle): String {
        val total = v.rawDependencies.size
        if (total == 0) return ""
        val installed = v.rawDependencies.count { isDepInstalled(it, bundle) }
        return " · " + String.format(
            Locale.ROOT,
            Lang.translate("%d 项前置 · 其中 %d 项已安装"),
            total,
            installed
        )
    }

    fun versionCompatible(gameVersions: List<String>, vanilla: String): Boolean {
        if (gameVersions.isEmpty() || gameVersions.contains(ResourceVersion.UNKNOWN_VERSION)) return true
        if (vanilla.isEmpty()) return true
        if (gameVersions.contains(vanilla)) return true
        val drop = ResourceVersion.versionDrop(vanilla)
        if (drop == 209) return false
        return gameVersions.any { ResourceVersion.versionDrop(it) == drop }
    }

    private fun lastModified(dir: File): Long {
        val files = dir.listFiles()
        var t = dir.lastModified()
        if (files != null) for (c in files) if (c.lastModified() > t) t = c.lastModified()
        return t
    }

    fun instanceSuitable(ins: Instance, file: ResourceVersion, allowed: List<String>): Boolean {
        val vanilla = instanceVanillaVersion(ins)
        if ((file.resourceType == "mod" || file.resourceType == "datapack") &&
            !versionCompatible(file.gameVersions, vanilla)
        ) {
            return false
        }
        if (allowed.isEmpty()) return true
        val il = instanceLoaderKey(ins)
        if (il.isEmpty()) return false
        return allowed.any { it.equals(il, ignoreCase = true) }
    }

    fun subFolder(type: String): String = when (type) {
        "modpack" -> "modpacks"
        "datapack" -> "datapacks"
        "resourcepack" -> "resourcepacks"
        "shader" -> "shaderpacks"
        "world" -> "saves"
        else -> "mods"
    }

    fun targetFolderFor(context: android.content.Context, file: ResourceVersion): Pair<File, String> {
        val type = file.resourceType
        val sub = subFolder(type)
        val allowed = file.loaders.ifEmpty { listOf() }
        val ins = InstanceStore.selected
        if (type == "mod" && ins != null) {
            return Pair(instanceModsDir(ins), ins.name)
        }
        if (ins != null && (allowed.isEmpty() || instanceSuitable(ins, file, allowed))) {
            if (type == "datapack") {
                val world = InstanceTools.saves(ins).maxByOrNull { it.lastPlayed }?.dir
                val dir = if (world != null) File(world, "datapacks") else File(InstancePaths.dataDir(ins), "datapacks")
                return Pair(dir, ins.name)
            }
            return Pair(File(InstancePaths.dataDir(ins), sub), ins.name)
        }
        val suitable = InstanceStore.instances.filter { instanceSuitable(it, file, allowed) }
            .sortedByDescending { inst ->
                val base = InstancePaths.dataDir(inst)
                lastModified(if (type == "datapack") File(base, "datapacks") else File(base, sub))
            }
        val chosen = suitable.firstOrNull()
        if (chosen != null) {
            if (type == "datapack") {
                val world = InstanceTools.saves(chosen).maxByOrNull { it.lastPlayed }?.dir
                val dir = if (world != null) File(world, "datapacks") else File(InstancePaths.dataDir(chosen), "datapacks")
                return Pair(dir, chosen.name)
            }
            return Pair(File(InstancePaths.dataDir(chosen), sub), chosen.name)
        }
        val root = GamePaths.root(context)
        if (type == "world") return Pair(File(root, "saves"), Lang.translate("未选择实例"))
        return Pair(root, Lang.translate("未选择实例"))
    }

    fun targetInstanceForFolder(folder: File): Instance? {
        val norm = folder.canonicalFile
        return InstanceStore.instances.firstOrNull { ins ->
            val mods = instanceModsDir(ins).canonicalFile
            norm == mods
        } ?: InstanceStore.instances.firstOrNull { ins ->
            val base = InstancePaths.dataDir(ins).canonicalFile
            norm.toPath().startsWith(base.toPath())
        }
    }

    fun depDisplayName(id: String, bundle: DepBundle): String = bundle.projects[id]?.title ?: id
    fun depSlug(id: String, bundle: DepBundle): String = bundle.projects[id]?.slug.orEmpty()

    fun depWebsite(info: ResourceInfo, depId: String, slug: String, type: String): String {
        val key = slug.ifBlank { depId }
        if (info.isCurseForge()) {
            val kind = when (type) {
                "world" -> "worlds"
                "resourcepack" -> "texture-packs"
                "shader" -> "shaders"
                "modpack" -> "modpacks"
                else -> "mc-mods"
            }
            return "https://www.curseforge.com/minecraft/$kind/$key"
        }
        return "https://modrinth.com/${type.ifEmpty { "mod" }}/$key"
    }

    fun buildDepInfo(
        info: ResourceInfo,
        depId: String,
        slug: String,
        name: String,
        type: String
    ): ResourceInfo {
        val depType = type.ifBlank { "mod" }
        return ResourceInfo(
            platform = info.platform,
            projectId = depId,
            slug = slug,
            name = name.ifBlank { depId },
            projectType = depType,
            resourceType = depType,
            targetVersion = info.targetVersion,
            targetLoader = info.targetLoader
        )
    }

    private fun isApiGameVersion(v: String?): Boolean =
        v != null && (v.matches(Regex("\\d+\\.\\d+(\\.\\d+)?")) || v.matches(Regex("\\d{2}w\\d{2}[a-z]")))

    data class SavePlan(
        val folder: File,
        val folderLabel: String,
        val deps: List<DepDownload>,
        val unresolved: List<UnresolvedDep>,
        val resolveFailed: Boolean,
        val mismatch: Boolean,
        val fallbackRoot: Boolean
    )

    private suspend fun fetchDepVersions(
        info: ResourceInfo,
        depId: String,
        mainFile: ResourceVersion,
        targetIns: Instance?
    ): List<ResourceVersion> = withContext(Dispatchers.IO) {
        val instanceVanilla = instanceVanillaVersion(targetIns)
        val filter = when {
            isApiGameVersion(instanceVanilla) -> listOf(instanceVanilla)
            else -> mainFile.gameVersions.filter { isApiGameVersion(it) }.distinct()
        }
        val cacheKey = info.platform + ":" + depId + "|" + filter.joinToString(",")
        synchronized(depVersionsLock) {
            depVersionsCache[cacheKey]?.let { return@withContext it }
        }
        val expected = expectedType(info)
        val list = ArrayList<ResourceVersion>()
        if (info.isCurseForge()) {
            if (!depId.matches(Regex("\\d{1,18}"))) return@withContext emptyList()
            val arr = CurseForgeService.projectFilesJson(depId.toLong())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val v = ResourceVersion.fromCurseForgeJson(obj, expected)
                if (v.downloadUrls.isNotEmpty()) list.add(v)
            }
        } else {
            val arr = runCatching {
                ModrinthService.projectVersionsJson(depId, filter)
            }.getOrElse {
                ModrinthService.projectVersionsJson(depId, emptyList())
            }
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                list.add(ResourceVersion.fromModrinthJson(obj, expected))
            }
        }
        synchronized(depVersionsLock) {
            if (depVersionsCache.size >= 48) depVersionsCache.clear()
            depVersionsCache[cacheKey] = list
        }
        list
    }

    private suspend fun selectDependencyVersion(
        info: ResourceInfo,
        depId: String,
        mainFile: ResourceVersion,
        targetIns: Instance?
    ): ResourceVersion? {
        val instanceVanilla = instanceVanillaVersion(targetIns)
        val instanceLoader = instanceLoaderKey(targetIns)
        val versions = fetchDepVersions(info, depId, mainFile, targetIns)
        val effectiveLoader = instanceLoader.ifEmpty { mainFile.loaders.firstOrNull().orEmpty() }
        var best: ResourceVersion? = null
        for (v in versions) {
            if (v.downloadUrls.isEmpty()) continue
            if (v.loaders.isNotEmpty() && effectiveLoader.isNotEmpty() && !v.loaders.contains(effectiveLoader)) continue
            var ok = false
            if (instanceVanilla.isNotEmpty()) {
                for (gv in v.gameVersions) {
                    if (gv == instanceVanilla || gv == ResourceVersion.UNKNOWN_VERSION) { ok = true; break }
                }
            } else {
                for (gv in v.gameVersions) {
                    if (gv == ResourceVersion.UNKNOWN_VERSION || mainFile.gameVersions.contains(gv)) { ok = true; break }
                }
            }
            if (!ok) continue
            val currentBest = best
            if (currentBest == null) {
                best = v
            } else {
                val rankC = ResourceVersion.releaseTypeRank(v.releaseType)
                    .compareTo(ResourceVersion.releaseTypeRank(currentBest.releaseType))
                if (rankC < 0 || (rankC == 0 && v.releaseDate.compareTo(currentBest.releaseDate, ignoreCase = true) > 0)) {
                    best = v
                }
            }
        }
        return best
    }

    private fun addUnresolved(out: MutableList<UnresolvedDep>, id: String, reason: String) {
        if (id.isEmpty()) return
        if (out.none { it.id == id }) out.add(UnresolvedDep(id, reason))
    }

    private suspend fun collectMissingDependencies(
        info: ResourceInfo,
        version: ResourceVersion,
        installedNames: Set<String>,
        targetIns: Instance?,
        bundle: DepBundle,
        visited: MutableSet<String>,
        depFiles: MutableList<DepDownload>,
        unresolved: MutableList<UnresolvedDep>,
        depth: Int
    ) {
        for (depId in version.rawDependencies) {
            if (depId.isBlank()) continue
            if (depth > 32) {
                addUnresolved(unresolved, depId, Lang.translate("前置层级太深"))
                continue
            }
            val key = info.platform + ":" + depId
            if (!visited.add(key)) continue
            try {
                val p = bundle.projects[depId]
                if (p == null) {
                    addUnresolved(unresolved, depId, Lang.translate("前置项目信息没找到"))
                    continue
                }
                if (matchesInstalled(dependencyKeys(p.slug, p.title), installedNames)) continue
                val depVersion = selectDependencyVersion(info, depId, version, targetIns)
                if (depVersion == null) {
                    addUnresolved(unresolved, depId, Lang.translate("没有适配当前版本的前置文件"))
                    continue
                }
                if (depFiles.none { it.version.id == depVersion.id }) {
                    depFiles.add(DepDownload(p.title, depVersion))
                }
                collectMissingDependencies(
                    info, depVersion, installedNames, targetIns, bundle, visited,
                    depFiles, unresolved, depth + 1
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Exception) {
                addUnresolved(unresolved, depId, Lang.translate("前置解析失败"))
            }
        }
    }

    suspend fun resolveSavePlan(
        context: android.content.Context,
        info: ResourceInfo,
        file: ResourceVersion,
        bundle: DepBundle
    ): SavePlan = withContext(Dispatchers.IO) {
        val type = file.resourceType
        val root = GamePaths.root(context)
        val allowed = file.loaders.ifEmpty { info.loaders }
        val selected = InstanceStore.selected
        var folder: File
        var folderLabel: String
        var mismatch = false
        var fallbackRoot = false

        if (type == "mod" && selected != null) {
            folder = instanceModsDir(selected)
            folderLabel = selected.name
            if (!instanceSuitable(selected, file, allowed)) mismatch = true
        } else {
            val found = targetFolderFor(context, file)
            folder = found.first
            folderLabel = found.second
            fallbackRoot = folder.canonicalFile == root.canonicalFile && type != "world"
            if (fallbackRoot) folderLabel = Lang.translate("未选择实例")
        }
        folder.mkdirs()

        val deps = ArrayList<DepDownload>()
        val unresolved = ArrayList<UnresolvedDep>()
        var resolveFailed = false
        val auto = LauncherPrefs.settingBool("AutoResolveModDependencies", true)
        val targetIns = targetInstanceForFolder(folder)
        if (type == "mod" && auto && file.rawDependencies.isNotEmpty()) {
            try {
                collectMissingDependencies(
                    info, file, normalizedModNames(folder), targetIns, bundle,
                    HashSet(), deps, unresolved, 0
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Exception) {
                resolveFailed = true
                for (id in file.rawDependencies) {
                    addUnresolved(unresolved, id, Lang.translate("前置解析失败"))
                }
            }
        }
        SavePlan(folder, folderLabel, deps, unresolved, resolveFailed, mismatch, fallbackRoot)
    }
}
