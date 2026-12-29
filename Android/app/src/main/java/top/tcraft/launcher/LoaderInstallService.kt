package top.tcraft.launcher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Locale
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class LoaderSelection(
    val instanceName: String,
    val vanillaId: String,
    val forge: String = "",
    val neoforge: String = "",
    val fabric: String = "",
    val legacyFabric: String = "",
    val liteLoader: String = "",
    val optiFine: String = "",
    val fabricApi: String = "",
    val optiFabric: String = ""
) {
    fun primaryLoader(): String = when {
        fabric.isNotEmpty() -> "Fabric"
        forge.isNotEmpty() -> "Forge"
        neoforge.isNotEmpty() -> "NeoForge"
        legacyFabric.isNotEmpty() -> "LegacyFabric"
        liteLoader.isNotEmpty() -> "LiteLoader"
        optiFine.isNotEmpty() -> "OptiFine"
        else -> "原版"
    }

    fun hasLoader(): Boolean = primaryLoader() != "原版"
}

object LoaderInstallService {
    private const val BMCL_MAVEN = "https://bmclapi2.bangbang93.com/maven"
    private const val OFFICIAL_MAVEN = "https://libraries.minecraft.net"
    private const val LITE_ROOT = "https://bmclapi2.bangbang93.com/maven/com/mumfrey/liteloader"
    private const val LITE_VERSIONS_URL = "$LITE_ROOT/versions.json"

    private val cacheLock = Any()
    private val listCache = LinkedHashMap<String, List<String>>()
    private val fabricApiRaw = HashMap<String, JSONArray>()
    private val optiFabricRaw = HashMap<String, JSONArray>()
    private val liteVersionsRaw = HashMap<String, JSONObject>()

    data class OptiFabricFile(val label: String, val fileName: String, val url: String)

    fun clearCache(type: String, mc: String) {
        synchronized(cacheLock) {
            listCache.remove("$type@$mc")
            if (type == "Fabric API") fabricApiRaw.remove(mc)
            if (type == "OptiFabric") optiFabricRaw.remove(mc)
            if (type == "LiteLoader") liteVersionsRaw.remove(mc)
        }
        if (type == "OptiFine") ExtraLoaderService.clearOptiFineCache()
    }

    suspend fun versions(type: String, mc: String): List<String> = withContext(Dispatchers.IO) {
        val key = "$type@$mc"
        synchronized(cacheLock) {
            listCache[key]?.let { return@withContext it }
        }
        val result: List<String> = when (type) {
            "Forge", "NeoForge" -> ForgeInstaller.loaderVersions(mc, type)
            "Fabric", "LegacyFabric" -> VersionRepository.loaderVersions(
                RemoteVersion(mc, "release", "", 0L), type
            )
            "OptiFine" -> ExtraLoaderService.optifineEntries(mc).map { it.label }
            "Fabric API" -> fabricApiVersions(mc)
            "OptiFabric" -> optiFabricFiles(mc).map { it.label }
            "Cleanroom" -> ExtraLoaderService.versions("Cleanroom", mc)
            "LiteLoader" -> {
                val entries = liteEntries(mc)
                if (entries.isEmpty()) {
                    throw IllegalStateException(Lang.translate("LiteLoader 没有适用于 Minecraft") + " " + mc + " " + Lang.translate("的版本"))
                }
                listOf(mc)
            }
            else -> emptyList()
        }
        synchronized(cacheLock) {
            if (listCache.size >= 32) listCache.remove(listCache.keys.first())
            listCache[key] = result
        }
        result
    }

    private suspend fun fabricApiArray(mc: String): JSONArray = withContext(Dispatchers.IO) {
        val existing = synchronized(cacheLock) { fabricApiRaw[mc] }
        if (existing != null) return@withContext existing
        val arr = ModrinthService.projectVersionsJson("fabric-api", listOf(mc))
        synchronized(cacheLock) {
            fabricApiRaw[mc] = arr
        }
        arr
    }

    private suspend fun fabricApiVersions(mc: String): List<String> = withContext(Dispatchers.IO) {
        if (mc.isBlank()) return@withContext emptyList()
        val arr = fabricApiArray(mc)
        val out = LinkedHashSet<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val gv = obj.optJSONArray("game_versions") ?: continue
            var match = false
            for (j in 0 until gv.length()) {
                if (gv.optString(j) == mc) { match = true; break }
            }
            val vn = obj.optString("version_number", "")
            if (match && vn.isNotEmpty()) out.add(vn)
        }
        if (out.isEmpty()) {
            throw IllegalStateException(Lang.translate("Fabric API 没有适用于 Minecraft") + " " + mc + " " + Lang.translate("的版本"))
        }
        out.toList()
    }

    private suspend fun fabricApiModFile(mc: String, version: String): Pair<String, String>? =
        withContext(Dispatchers.IO) {
            val arr = fabricApiArray(mc)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optString("version_number", "") != version) continue
                val gv = obj.optJSONArray("game_versions") ?: continue
                var gameOk = false
                for (j in 0 until gv.length()) {
                    if (gv.optString(j) == mc) { gameOk = true; break }
                }
                if (!gameOk) continue
                val files = obj.optJSONArray("files") ?: continue
                var fallbackUrl = ""
                var fallbackName = ""
                for (j in 0 until files.length()) {
                    val f = files.optJSONObject(j) ?: continue
                    val u = f.optString("url", "")
                    val fn = f.optString("filename", "")
                    if (u.isBlank() || !fn.endsWith(".jar")) continue
                    if (fallbackUrl.isEmpty()) { fallbackUrl = u; fallbackName = fn }
                    if (f.optBoolean("primary", false)) return@withContext Pair(u, fn)
                }
                if (fallbackUrl.isNotEmpty()) return@withContext Pair(fallbackUrl, fallbackName)
            }
            null
        }

    private suspend fun optiFabricRawArray(mc: String): JSONArray = withContext(Dispatchers.IO) {
        val existing = synchronized(cacheLock) { optiFabricRaw[mc] }
        if (existing != null) return@withContext existing
        val all = CurseForgeService.projectFilesJson(322385L)
        val filtered = JSONArray()
        for (i in 0 until all.length()) {
            val item = all.optJSONObject(i) ?: continue
            val fn = item.optString("fileName", "")
            if (fn.isBlank()) continue
            if (!fn.lowercase(Locale.ROOT).contains("optifabric") || !fn.endsWith(".jar")) continue
            val gv = item.optJSONArray("gameVersions")
            var hasMc = false
            if (gv != null) {
                for (j in 0 until gv.length()) {
                    if (gv.optString(j) == mc) { hasMc = true; break }
                }
            }
            if (!hasMc) continue
            filtered.put(item)
        }
        synchronized(cacheLock) {
            optiFabricRaw[mc] = filtered
        }
        filtered
    }

    private suspend fun optiFabricFiles(mc: String): List<OptiFabricFile> = withContext(Dispatchers.IO) {
        val arr = optiFabricRawArray(mc)
        val out = LinkedHashMap<String, OptiFabricFile>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val fileName = item.optString("fileName", "")
            val label = fileName.lowercase(Locale.ROOT)
                .replace("optifabric-", "")
                .replace(".jar", "")
                .trim()
            if (label.isEmpty() || out.containsKey(label)) continue
            val id = item.optLong("id", 0L)
            val url = item.optString("downloadUrl", "").ifBlank {
                if (id > 0) {
                    val enc = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
                    "https://edge.forgecdn.net/files/${id / 1000}/${id % 1000}/$enc"
                } else ""
            }
            if (url.isBlank()) continue
            out[label] = OptiFabricFile(label, fileName, url)
        }
        if (out.isEmpty()) {
            throw IllegalStateException(Lang.translate("OptiFabric 暂时没有可下载的版本，请检查网络后重试"))
        }
        out.values.toList()
    }

    private suspend fun liteVersionsJson(mc: String): JSONObject = withContext(Dispatchers.IO) {
        val cached = synchronized(cacheLock) { liteVersionsRaw[mc] }
        if (cached != null) return@withContext cached
        val root = JSONObject(fetchLiteText(LITE_VERSIONS_URL))
        val versionsObj = root.optJSONObject("versions") ?: JSONObject()
        val result = versionsObj.optJSONObject(mc) ?: JSONObject()
        synchronized(cacheLock) {
            if (liteVersionsRaw.size > 16) liteVersionsRaw.clear()
            liteVersionsRaw[mc] = result
        }
        result
    }

    private fun fetchLiteText(url: String): String {
        val connection = NetworkSettings.connection(java.net.URL(url)).apply {
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 20_000
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun entryListOf(map: JSONObject?): List<JSONObject> {
        if (map == null) return emptyList()
        val out = ArrayList<JSONObject>()
        val seen = HashSet<String>()
        val keys = map.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k == "latest") continue
            val obj = map.optJSONObject(k) ?: continue
            val v = obj.optString("version", "")
            if (v.isNotEmpty() && seen.add(v)) out.add(obj)
        }
        return out
    }

    private suspend fun liteEntries(mc: String): List<JSONObject> = withContext(Dispatchers.IO) {
        val mcNode = liteVersionsJson(mc)
        val art = entryListOf(mcNode.optJSONObject("artefacts")?.optJSONObject("com.mumfrey:liteloader"))
        val snaps = entryListOf(mcNode.optJSONObject("snapshots")?.optJSONObject("com.mumfrey:liteloader"))
        val chosen = if (art.isNotEmpty()) art else snaps
        chosen.sortedByDescending { it.optString("timestamp", "0").toLongOrNull() ?: 0L }
    }

    private suspend fun installLiteLoaderVersion(
        context: Context,
        root: File,
        mc: String,
        onProgress: (Float, String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val entries = liteEntries(mc)
        if (entries.isEmpty()) {
            throw IllegalStateException(Lang.translate("LiteLoader 没有适用于 Minecraft") + " " + mc + " " + Lang.translate("的版本"))
        }
        val releaseEntries = entries.filter { it.optString("stream", "") == "RELEASE" }
        val chosen = releaseEntries.firstOrNull() ?: entries.first()
        val rawVersion = chosen.optString("version", mc)
        val isSnapshot = rawVersion.endsWith("SNAPSHOT", true) || chosen.optString("stream") == "SNAPSHOT"
        val mavenVersion = if (isSnapshot && !rawVersion.endsWith("-SNAPSHOT")) {
            "$mc-SNAPSHOT"
        } else if (isSnapshot) {
            rawVersion
        } else {
            mc
        }
        val fileName = chosen.optString("file", "liteloader-$mavenVersion.jar")
        val libsRoot = File(root, "libraries").apply { mkdirs() }
        val relLite = "com/mumfrey/liteloader/$mavenVersion/$fileName"
        val liteJar = File(libsRoot, relLite)
        onProgress(0.02f, Lang.translate("下载") + " LiteLoader " + mc)
        if (!liteJar.isFile || liteJar.length() == 0L) {
            val candidates = listOf(
                "https://bmclapi2.bangbang93.com/maven/$relLite",
                "https://dl.liteloader.com/versions/$relLite",
                "$LITE_ROOT/$mc/$fileName",
                "$LITE_ROOT/$mavenVersion/$fileName"
            ).distinct()
            VersionRepository.downloadFile(candidates.first(), liteJar, "", candidates.drop(1))
        }
        val versionName = "$mc-LiteLoader"
        val jsonLibs = JSONArray()
        jsonLibs.put(JSONObject().put("name", "com.mumfrey:liteloader:$mavenVersion"))
        val extraLibs = chosen.optJSONArray("libraries")
        if (extraLibs != null) {
            for (i in 0 until extraLibs.length()) {
                val lib = extraLibs.optJSONObject(i) ?: continue
                val name = lib.optString("name", "")
                if (name.isBlank()) continue
                jsonLibs.put(JSONObject().put("name", name))
                val rel = GamePaths.mavenPath(name)
                if (rel.isBlank()) continue
                val target = File(libsRoot, rel)
                if (!target.isFile || target.length() == 0L) {
                    try {
                        VersionRepository.downloadFile(
                            "https://bmclapi2.bangbang93.com/maven/$rel",
                            target,
                            "",
                            listOf("$OFFICIAL_MAVEN/$rel")
                        )
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                    }
                }
            }
        }
        val vanillaJsonFile = File(root, "versions/$mc/$mc.json")
        val vanillaJson = JSONObject(vanillaJsonFile.readText(Charsets.UTF_8))
        val tweak = "--tweakClass ${chosen.optString("tweakClass").ifBlank { "com.mumfrey.liteloader.launch.LiteLoaderTweaker" }}"
        val json = JSONObject()
            .put("id", versionName)
            .put("mainClass", "net.minecraft.launchwrapper.Launch")
            .put("minimumLauncherVersion", 18)
            .put("inheritsFrom", mc)
            .put("jar", mc)
            .put("libraries", jsonLibs)
        val legacy = vanillaJson.optString("minecraftArguments", "")
        if (legacy.isNotBlank()) {
            json.put("minecraftArguments", mergeTweaks(legacy, tweak))
        }
        val gameArgs = JSONArray().put("--tweakClass").put(
            chosen.optString("tweakClass").ifBlank { "com.mumfrey.liteloader.launch.LiteLoaderTweaker" }
        )
        json.put("arguments", JSONObject().put("game", gameArgs))
        val dir = File(root, "versions/$versionName").apply { mkdirs() }
        File(dir, "$versionName.json").writeText(json.toString(2), Charsets.UTF_8)
        val vanillaJar = File(root, "versions/$mc/$mc.jar")
        val destJar = File(dir, "$versionName.jar")
        if (vanillaJar.isFile && !destJar.isFile) vanillaJar.copyTo(destJar, overwrite = true)
        onProgress(1f, Lang.translate("LiteLoader 安装完成"))
        versionName
    }

    private fun mergeTweaks(baseArgs: String, tweakArg: String): String {
        val tweakClass = tweakArg.trim().substringAfterLast(' ').trim()
        val tokens = baseArgs.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val rebuilt = ArrayList<String>()
        var i = 0
        while (i < tokens.size) {
            if (tokens[i] == "--tweakClass" && i + 1 < tokens.size) {
                val cls = tokens[i + 1]
                if (cls != tweakClass) {
                    rebuilt.add(tokens[i])
                    rebuilt.add(cls)
                }
                i += 2
            } else {
                rebuilt.add(tokens[i])
                i++
            }
        }
        rebuilt.add("--tweakClass")
        rebuilt.add(tweakClass)
        return rebuilt.joinToString(" ")
    }

    private fun stripZipEntry(source: File, target: File, skipName: String) {
        target.parentFile?.mkdirs()
        ZipFile(source).use { zip ->
            ZipOutputStream(BufferedOutputStream(FileOutputStream(target))).use { out ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.name == skipName) continue
                    out.putNextEntry(java.util.zip.ZipEntry(entry.name))
                    if (!entry.isDirectory) zip.getInputStream(entry).use { it.copyTo(out) }
                    out.closeEntry()
                }
            }
        }
    }

    private fun extractEntryIfPresent(source: File, entryName: String, target: File): Boolean {
        ZipFile(source).use { zip ->
            val entry = zip.getEntry(entryName) ?: return false
            target.parentFile?.mkdirs()
            zip.getInputStream(entry).use { input -> FileOutputStream(target).use { input.copyTo(it) } }
            return true
        }
    }

    private suspend fun runPatcher(
        context: Context,
        installer: File,
        vanillaJar: File,
        outJar: File,
        onJreProgress: (Float, String) -> Unit
    ) = withContext(Dispatchers.IO) {
        outJar.parentFile?.mkdirs()
        if (outJar.exists()) outJar.delete()
        val java = JreManager.javaPath(context, 8)
        if (!JreManager.runtimePresent(context, 8)) {
            JreManager.ensure(context, 8, onProgress = { text: String, value: Float ->
                onJreProgress(value, text)
            })
        }
        if (!JreManager.runtimePresent(context, 8)) {
            throw IllegalStateException(Lang.translate("Java 8 运行环境安装失败"))
        }
        val stamp = System.currentTimeMillis()
        val log = File(context.cacheDir, "optifine-patcher-$stamp.log")
        val result = File(context.cacheDir, "optifine-patcher-result-$stamp.txt")
        runCatching { log.delete() }
        runCatching { result.delete() }
        withContext(Dispatchers.Main) {
            context.startActivity(
                InstallerActivity.mainIntent(
                    context = context,
                    java = java.absolutePath,
                    root = context.cacheDir.absolutePath,
                    classPath = installer.absolutePath,
                    mainClass = "optifine.Patcher",
                    args = listOf(vanillaJar.absolutePath, installer.absolutePath, outJar.absolutePath),
                    log = log.absolutePath,
                    result = result.absolutePath
                )
            )
        }
        try {
            val deadline = System.currentTimeMillis() + 10L * 60L * 1000L
            while (!result.isFile && System.currentTimeMillis() < deadline) {
                if (InstallManager.cancelRequested) throw IllegalStateException(Lang.translate("已取消"))
                delay(500L)
            }
            if (!result.isFile) throw IllegalStateException(Lang.translate("OptiFine Patcher 超时"))
            val text = result.readText().trim()
            if (text.startsWith("ERR:")) {
                throw IllegalStateException(Lang.translate("OptiFine 补丁失败：") + " " + text.removePrefix("ERR:").take(240))
            }
            val code = text.removePrefix("OK:").toIntOrNull() ?: -1
            if (code != 0 || !outJar.isFile || outJar.length() == 0L) {
                val tail = runCatching { log.readText().takeLast(500) }.getOrDefault("")
                throw IllegalStateException(String.format(Locale.ROOT, Lang.translate("OptiFine 补丁失败（%d）：%s"), code, tail))
            }
        } finally {
            runCatching { log.delete() }
            runCatching { result.delete() }
        }
    }

    private data class OptiFinePrepared(
        val mavenVersion: String,
        val installerJar: File,
        val patchedJar: File,
        val launchWrapperLibs: List<String>
    )

    private suspend fun prepareOptiFine(
        context: Context,
        root: File,
        mc: String,
        chosenLabel: String,
        needPatchedLib: Boolean,
        onProgress: (Float, String) -> Unit
    ): OptiFinePrepared = withContext(Dispatchers.IO) {
        val entry = ExtraLoaderService.optifineEntries(mc).firstOrNull { it.label == chosenLabel }
            ?: throw IllegalStateException(Lang.translate("找不到 OptiFine") + " " + chosenLabel + " " + Lang.translate("的文件名"))
        val mavenVersion = entry.fileName
            .removePrefix("preview_")
            .removePrefix("OptiFine_")
            .removeSuffix(".jar")
        val cacheJar = File(root, "TCL/cache/optifine/${entry.fileName}")
        onProgress(0.82f, Lang.translate("下载") + " OptiFine " + chosenLabel)
        if (!cacheJar.isFile || cacheJar.length() == 0L) {
            VersionRepository.downloadFile(entry.url, cacheJar)
        }
        val libsRoot = File(root, "libraries")
        val ofDir = File(libsRoot, "optifine/OptiFine/$mavenVersion").apply { mkdirs() }
        val installerLib = File(ofDir, "OptiFine-$mavenVersion-installer.jar")
        stripZipEntry(cacheJar, installerLib, "META-INF/mods.toml")

        val patchedLib = File(ofDir, "OptiFine-$mavenVersion.jar")
        val launchLibs = ArrayList<String>()
        var hasPatcher = false
        ZipFile(cacheJar).use { zip ->
            hasPatcher = zip.getEntry("optifine/Patcher.class") != null
            if (zip.getEntry("launchwrapper-2.0.jar") != null) {
                val target = File(libsRoot, "optifine/launchwrapper/2.0/launchwrapper-2.0.jar")
                extractEntryIfPresent(cacheJar, "launchwrapper-2.0.jar", target)
                launchLibs.add("optifine:launchwrapper:2.0")
            }
            val lwOfVersion = zip.getEntry("launchwrapper-of.txt")?.let { entryNode ->
                zip.getInputStream(entryNode).bufferedReader(Charsets.UTF_8).use { it.readText().trim() }
            }.orEmpty()
            if (lwOfVersion.isNotEmpty() && zip.getEntry("launchwrapper-of-$lwOfVersion.jar") != null) {
                val target = File(
                    libsRoot,
                    "optifine/launchwrapper-of/$lwOfVersion/launchwrapper-of-$lwOfVersion.jar"
                )
                extractEntryIfPresent(cacheJar, "launchwrapper-of-$lwOfVersion.jar", target)
                launchLibs.add("optifine:launchwrapper-of:$lwOfVersion")
            }
        }
        if (needPatchedLib) {
            if (hasPatcher) {
                val vanillaJar = File(root, "versions/$mc/$mc.jar")
                if (!vanillaJar.isFile) throw IllegalStateException("缺少原版客户端 JAR")
                onProgress(0.88f, Lang.translate("生成 OptiFine 补丁"))
                runPatcher(context, cacheJar, vanillaJar, patchedLib) { v, text ->
                    onProgress(0.88f + v.coerceIn(0f, 1f) * 0.02f, text)
                }
                stripZipEntry(patchedLib, File(patchedLib.absolutePath + ".tmp"), "META-INF/mods.toml")
                val tmp = File(patchedLib.absolutePath + ".tmp")
                patchedLib.delete()
                tmp.renameTo(patchedLib)
            } else {
                stripZipEntry(cacheJar, patchedLib, "META-INF/mods.toml")
            }
        }
        if (launchLibs.isEmpty()) {
            val lwRel = "net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar"
            val lwTarget = File(libsRoot, lwRel)
            if (!lwTarget.isFile || lwTarget.length() == 0L) {
                runCatching {
                    VersionRepository.downloadFile(
                        "https://bmclapi2.bangbang93.com/maven/$lwRel",
                        lwTarget,
                        "",
                        listOf("$OFFICIAL_MAVEN/$lwRel")
                    )
                }
            }
            launchLibs.add("net.minecraft:launchwrapper:1.12")
        }
        OptiFinePrepared(mavenVersion, installerLib, patchedLib, launchLibs)
    }

    private fun copyClientJar(root: File, mc: String, targetDir: File, versionId: String) {
        val vanillaJar = File(root, "versions/$mc/$mc.jar")
        val dest = File(targetDir, "$versionId.jar")
        if (!dest.isFile && vanillaJar.isFile) vanillaJar.copyTo(dest, overwrite = true)
    }

    private suspend fun installOptiFineStandalone(
        context: Context,
        root: File,
        mc: String,
        chosen: String,
        onProgress: (Float, String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val prep = prepareOptiFine(context, root, mc, chosen, true, onProgress)
        val labelPart = chosen.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "HD" }
        val versionId = "$mc-OptiFine_$labelPart"
        val libs = JSONArray().put(JSONObject().put("name", "optifine:OptiFine:${prep.mavenVersion}"))
        prep.launchWrapperLibs.forEach { libs.put(JSONObject().put("name", it)) }
        val vanillaJson = JSONObject(File(root, "versions/$mc/$mc.json").readText(Charsets.UTF_8))
        val json = JSONObject()
            .put("id", versionId)
            .put("inheritsFrom", mc)
            .put("type", "release")
            .put("mainClass", "net.minecraft.launchwrapper.Launch")
            .put("libraries", libs)
        val legacy = vanillaJson.optString("minecraftArguments", "")
        val tweak = "optifine.OptiFineTweaker"
        if (legacy.isNotBlank()) {
            json.put("minecraftArguments", mergeTweaks(legacy, "--tweakClass $tweak"))
        }
        json.put("arguments", JSONObject().put("game", JSONArray().put("--tweakClass").put(tweak)))
        val dir = File(root, "versions/$versionId").apply { mkdirs() }
        File(dir, "$versionId.json").writeText(json.toString(2), Charsets.UTF_8)
        copyClientJar(root, mc, dir, versionId)
        versionId
    }

    private suspend fun wrapOptiFineWithLoader(
        context: Context,
        root: File,
        mc: String,
        baseVersionId: String,
        chosen: String,
        useInstallerOnClasspath: Boolean,
        onProgress: (Float, String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val prep = prepareOptiFine(context, root, mc, chosen, !useInstallerOnClasspath, onProgress)
        val libs = JSONArray()
        if (useInstallerOnClasspath) {
            libs.put(JSONObject().put("name", "optifine:OptiFine:${prep.mavenVersion}:installer"))
        } else {
            libs.put(JSONObject().put("name", "optifine:OptiFine:${prep.mavenVersion}"))
        }
        val baseDir = File(root, "versions/$baseVersionId")
        val baseJson = JSONObject(File(baseDir, "$baseVersionId.json").readText(Charsets.UTF_8))
        val vanillaJson = JSONObject(File(root, "versions/$mc/$mc.json").readText(Charsets.UTF_8))
        val versionId = "${baseVersionId.take(110)}-of"
        val json = JSONObject()
            .put("id", versionId)
            .put("inheritsFrom", baseVersionId)
            .put("type", "release")
            .put("libraries", libs)
        val merged = GameLauncher.loadVersionWithInheritance(root, baseVersionId) ?: baseJson
        val tweak = if (merged.optString("mainClass") == "net.minecraft.launchwrapper.Launch" && useInstallerOnClasspath) {
            "optifine.OptiFineForgeTweaker"
        } else {
            "optifine.OptiFineTweaker"
        }
        val mergedLegacy = merged.optString("minecraftArguments", "")
        val vanillaLegacy = vanillaJson.optString("minecraftArguments", "")
        when {
            mergedLegacy.isNotBlank() -> {
                json.put("minecraftArguments", mergeTweaks(mergedLegacy, "--tweakClass $tweak"))
            }
            vanillaLegacy.isNotBlank() -> {
                json.put("minecraftArguments", mergeTweaks(vanillaLegacy, "--tweakClass $tweak"))
            }
        }
        json.put("arguments", JSONObject().put("game", JSONArray().put("--tweakClass").put(tweak)))
        val dir = File(root, "versions/$versionId").apply { mkdirs() }
        File(dir, "$versionId.json").writeText(json.toString(2), Charsets.UTF_8)
        copyClientJar(root, mc, dir, versionId)
        versionId
    }

    suspend fun install(
        context: Context,
        version: RemoteVersion,
        sel: LoaderSelection,
        onProgress: (Float, String) -> Unit,
        onExtraWarning: (String) -> Unit = {}
    ): String = withContext(Dispatchers.IO) {
        var lastReported = 0f
        val report: (Float, String) -> Unit = { p, s ->
            val next = p.coerceIn(0f, 1f).coerceAtLeast(lastReported)
            lastReported = next
            onProgress(next, s)
        }
        val root = GamePaths.root(context).apply { mkdirs() }
        val mc = version.id
        report(0.02f, Lang.translate("获取版本信息"))
        VersionRepository.install(context, version, registerInstance = false) { p, s ->
            report(0.02f + p * 0.36f, s)
        }

        val primary = sel.primaryLoader()
        var versionId = mc
        var loaderLabel = "原版"
        var loaderVersionStr = ""
        var optiFineToMods = false

        when (primary) {
            "Forge", "NeoForge" -> {
                loaderVersionStr = if (primary == "Forge") sel.forge else sel.neoforge
                versionId = ForgeInstaller.install(
                    context, version, primary, loaderVersionStr, "", false
                ) { p, s -> report(0.38f + p * 0.42f, s) }
                loaderLabel = primary
            }
            "Fabric", "LegacyFabric" -> {
                loaderVersionStr = if (primary == "Fabric") sel.fabric else sel.legacyFabric
                versionId = VersionRepository.installLoader(
                    context, version, primary, loaderVersionStr, "", false
                ) { p, s -> report(0.38f + p * 0.42f, s) }
                loaderLabel = primary
            }
            "LiteLoader" -> {
                versionId = installLiteLoaderVersion(context, root, mc) { p, s ->
                    report(0.38f + p * 0.42f, s)
                }
                loaderVersionStr = mc
                loaderLabel = "LiteLoader"
            }
        }

        if (sel.optiFine.isNotEmpty()) {
            when (primary) {
                "OptiFine" -> {
                    versionId = installOptiFineStandalone(context, root, mc, sel.optiFine, report)
                    loaderLabel = "OptiFine"
                    loaderVersionStr = sel.optiFine
                }
                "Forge", "NeoForge" -> {
                    val merged = GameLauncher.loadVersionWithInheritance(root, versionId)
                    val mainClass = merged?.optString("mainClass").orEmpty()
                    if (mainClass == "net.minecraft.launchwrapper.Launch") {
                        versionId = wrapOptiFineWithLoader(
                            context, root, mc, versionId, sel.optiFine, true, report
                        )
                    } else {
                        optiFineToMods = true
                    }
                }
                "LiteLoader" -> {
                    versionId = wrapOptiFineWithLoader(
                        context, root, mc, versionId, sel.optiFine, false, report
                    )
                }
                else -> {
                    optiFineToMods = true
                }
            }
        }

        report(0.9f, Lang.translate("写入实例"))
        val iconRes = when (loaderLabel) {
            "Fabric", "LegacyFabric" -> R.drawable.fabric
            "Forge" -> R.drawable.anvil
            "NeoForge" -> R.drawable.neoforge
            "OptiFine" -> R.drawable.grass_path
            "LiteLoader" -> R.drawable.egg
            else -> R.drawable.grass
        }
        val subtitle = if (loaderLabel == "原版") {
            "已安装 · ${VersionRepository.formatTime(version.releaseTime)}"
        } else {
            "$loaderLabel $loaderVersionStr · ${VersionRepository.formatTime(version.releaseTime)}"
        }
        InstanceStore.addInstalled(
            sel.instanceName,
            versionId,
            loaderLabel,
            subtitle,
            root.absolutePath,
            iconRes
        )
        val instance = InstanceStore.instances.firstOrNull { it.name == sel.instanceName.trim() }
            ?: InstanceStore.instances.firstOrNull { it.version == versionId }
            ?: throw IllegalStateException(Lang.translate("写入实例失败"))
        val modsDir = File(InstancePaths.dataDir(instance), "mods").apply { mkdirs() }

        if (sel.fabricApi.isNotEmpty()) {
            report(0.92f, "安装 Fabric API")
            try {
                val pair = fabricApiModFile(mc, sel.fabricApi)
                    ?: throw IllegalStateException(Lang.translate("找不到 Fabric API 的下载地址"))
                ModrinthService.downloadRaw(pair.first, File(modsDir, pair.second))
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                onExtraWarning("Fabric API " + sel.fabricApi + Lang.translate(" 未安装：") + (e.message ?: ""))
            }
        }
        if (sel.optiFabric.isNotEmpty()) {
            report(0.94f, "安装 OptiFabric")
            try {
                val of = optiFabricFiles(mc).firstOrNull { it.label == sel.optiFabric }
                    ?: throw IllegalStateException(Lang.translate("找不到 OptiFabric 的下载地址"))
                CurseForgeService.downloadRaw(of.url, File(modsDir, of.fileName))
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                onExtraWarning("OptiFabric " + sel.optiFabric + Lang.translate(" 未安装：") + (e.message ?: ""))
            }
        }
        if (optiFineToMods) {
            report(0.96f, "安装 OptiFine")
            try {
                val entry = ExtraLoaderService.optifineEntries(mc).firstOrNull { it.label == sel.optiFine }
                    ?: throw IllegalStateException(Lang.translate("找不到 OptiFine 的下载地址"))
                val target = File(modsDir, entry.fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_"))
                VersionRepository.downloadFile(entry.url, target)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                onExtraWarning("OptiFine " + sel.optiFine + Lang.translate(" 未安装：") + (e.message ?: ""))
            }
        }
        report(0.99f, Lang.translate("安装完成"))
        versionId
    }
}
