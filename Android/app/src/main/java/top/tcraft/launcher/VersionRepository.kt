package top.tcraft.launcher

import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger

data class RemoteVersion(
    val id: String,
    val type: String,
    val url: String,
    val releaseTime: Long
) {
    val snapshot: Boolean get() = group != "正式版"
    val group: String
        get() {
            val lower = id.lowercase(Locale.ROOT)
            return when (type) {
                "release" -> "正式版"
                "old_beta", "old_alpha" -> "远古版"
                "special" -> "愚人节版"
                "snapshot" -> when {
                    lower.startsWith("1.") && !lower.contains("combat") && !lower.contains("rc") &&
                        !lower.contains("experimental") && !lower.contains("pre") -> "正式版"
                    lower in SPECIAL_IDS || isAprilFirst(releaseTime) -> "愚人节版"
                    else -> "预览版"
                }
                else -> "其他"
            }
        }
    val note: String get() = foolName(id)

    private fun isAprilFirst(time: Long): Boolean {
        if (time <= 0L) return false
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("GMT+2")).apply { timeInMillis = time }
        return calendar.get(Calendar.MONTH) == Calendar.APRIL && calendar.get(Calendar.DAY_OF_MONTH) == 1
    }

    companion object {
        private val SPECIAL_IDS = setOf(
            "20w14infinite", "20w14∞", "2.0", "15w14a", "23w13a_or_b", "22w13oneblockatatime",
            "24w14potato", "25w14craftmine", "1.rv-pre1", "3d shareware v1.34", "26w14a"
        )

        private fun foolName(id: String): String {
            val name = id.lowercase(Locale.ROOT)
            return when {
                name.startsWith("2.0") -> "2013 | 这个秘密计划了两年的更新将游戏推向了一个新高度！"
                name == "15w14a" -> "2015 | 作为一款全年龄向的游戏，我们需要和平，需要爱与拥抱。"
                name == "1.rv-pre1" -> "2016 | 是时候将现代科技带入 Minecraft 了！"
                name == "3d shareware v1.34" -> "2019 | 我们从地下室的废墟里找到了这个开发于 1994 年的杰作！"
                name.startsWith("20w14inf") || name == "20w14∞" ->
                    "2020 | 我们加入了 20 亿个新的维度，让无限的想象变成了现实！"
                name == "22w13oneblockatatime" -> "2022 | 一次一个方块更新！迎接全新的挖掘、合成与骑乘玩法吧！"
                name == "23w13a_or_b" -> "2023 | 研究表明：玩家喜欢作出选择——越多越好！"
                name == "24w14potato" -> "2024 | 毒马铃薯一直都被大家忽视和低估，于是我们超级加强了它！"
                name == "25w14craftmine" -> "2025 | 你可以合成任何东西——包括合成你的世界！"
                name == "26w14a" -> "2026 | 为什么需要物品栏？让方块们跟着你走吧！"
                else -> ""
            }
        }
    }
}

object VersionRepository {
    private data class DownloadJob(val url: String, val target: File, val sha1: String = "")

    private const val OFFICIAL_MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
    private const val BMCL = "https://bmclapi2.bangbang93.com"
    private const val VERSION_CACHE_TTL = 10L * 60L * 1000L

    private var versionMemory: List<RemoteVersion>? = null
    private var versionMemoryAt = 0L

    private val sha1Cache = object : LinkedHashMap<String, String>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 64
    }

    fun cachedVersions(): List<RemoteVersion>? = versionMemory

    fun clearMemoryCache() {
        versionMemory = null
        versionMemoryAt = 0L
    }

    private fun rememberVersions(list: List<RemoteVersion>): List<RemoteVersion> {
        versionMemory = list
        versionMemoryAt = System.currentTimeMillis()
        return list
    }

    private val timeFormat = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    fun downloadSource(): Int = LauncherPrefs.settingInt("SystemDownloadSource", 2)

    private fun mirrorRoot(): String {
        val custom = LauncherPrefs.settingString("SystemBmclRoot").trim().trimEnd('/')
        return custom.ifBlank { BMCL }
    }

    private fun manifestCandidates(): List<String> {
        val mirror = mirrorRoot()
        val source = LauncherPrefs.settingInt("SystemVersionSource", 0)
        val sources = when (source) {
            2 -> listOf(OFFICIAL_MANIFEST)
            1 -> listOf(OFFICIAL_MANIFEST, mirror)
            else -> listOf(mirror, OFFICIAL_MANIFEST)
        }
        return sources.filter { it.isNotBlank() }.distinct()
    }

    fun rewrite(url: String): String {
        if (downloadSource() == 1 || url.isBlank()) return url
        val mirror = mirrorRoot()
        return url
            .replace("https://piston-meta.mojang.com", mirror)
            .replace("https://launchermeta.mojang.com", mirror)
            .replace("https://piston-data.mojang.com", mirror)
            .replace("https://resources.download.minecraft.net", "$mirror/assets")
            .replace("https://libraries.minecraft.net", "$mirror/maven")
            .replace("https://maven.fabricmc.net", "$mirror/maven")
            .replace("https://maven.quiltmc.org/repository/release", "$mirror/maven")
            .replace("https://maven.quiltmc.org/repository/snapshot", "$mirror/maven")
            .replace("https://maven.neoforged.net/releases", "$mirror/maven")
            .replace("https://maven.minecraftforge.net", "$mirror/maven")
            .replace("https://meta.fabricmc.net", "$mirror/fabric-meta")
            .replace("https://meta.quiltmc.org", "$mirror/quilt-meta")
    }

    fun fetchText(url: String): String = fetchText(url, 2)

    private fun fetchText(url: String, attempts: Int): String {
        var last: Exception? = null
        for (attempt in 0 until attempts.coerceAtLeast(1)) {
            try {
                return fetchTextOnce(url)
            } catch (e: Exception) {
                last = e
                if (attempt + 1 < attempts) runCatching { Thread.sleep(150L) }
            }
        }
        throw last ?: IllegalStateException("网络请求失败")
    }

    private fun fetchTextOnce(url: String): String {
        val connection = NetworkSettings.connection(URL(url)).apply {
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
            setRequestProperty("Accept-Encoding", "gzip")
            connectTimeout = 25_000
            readTimeout = 25_000
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            val stream = if (connection.contentEncoding?.equals("gzip", ignoreCase = true) == true) {
                java.util.zip.GZIPInputStream(connection.inputStream)
            } else connection.inputStream
            return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                .trimStart('\uFEFF')
        } finally {
            connection.disconnect()
        }
    }

    private fun fetchJsonArrayAny(urls: List<String>): JSONArray {
        var lastError: Exception? = null
        for (url in urls.distinct()) {
            try {
                return JSONArray(fetchText(url))
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("接口返回为空")
    }

    private fun fetchJsonObjectAny(urls: List<String>): JSONObject {
        var lastError: Exception? = null
        for (url in urls.distinct()) {
            try {
                return JSONObject(fetchText(url))
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("接口返回为空")
    }

    suspend fun loadVersions(force: Boolean = false): List<RemoteVersion> = withContext(Dispatchers.IO) {
        val remembered = versionMemory
        if (!force && remembered != null && System.currentTimeMillis() - versionMemoryAt < VERSION_CACHE_TTL) {
            return@withContext remembered
        }
        var lastError: Exception? = null
        val cache = LauncherPrefs.appContext?.let { File(it.cacheDir, "version_manifest_v2.json") }
        fun parse(text: String): List<RemoteVersion> {
            val root = JSONObject(text)
            val array = root.optJSONArray("versions") ?: JSONArray()
            val list = ArrayList<RemoteVersion>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val id = item.optString("id")
                val type = item.optString("type", "release")
                val url = item.optString("url")
                if (id.isBlank() || url.isBlank()) continue
                list.add(
                    RemoteVersion(
                        id = id,
                        type = type,
                        url = url,
                        releaseTime = parseTime(item.optString("releaseTime"))
                    )
                )
            }
            return list
        }
        for (candidate in manifestCandidates()) {
            try {
                val text = fetchText(candidate)
                val list = parse(text)
                if (list.isNotEmpty()) {
                    runCatching { cache?.writeText(text, Charsets.UTF_8) }
                    return@withContext rememberVersions(list)
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        if (cache != null && cache.isFile && cache.length() > 0L) {
            runCatching { parse(cache.readText(Charsets.UTF_8)) }
                .getOrNull()
                ?.takeIf { it.isNotEmpty() }
                ?.let { return@withContext rememberVersions(it) }
        }
        throw IllegalStateException(
            "版本清单读取失败，请检查网络或换个下载源" +
                (lastError?.message?.let { "（$it）" } ?: "")
        )
    }

    private fun parseTime(raw: String): Long {
        if (raw.isBlank()) return 0L
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).parse(raw)?.time ?: 0L
        }.getOrDefault(0L)
    }

    fun formatTime(time: Long): String {
        if (time <= 0L) return "未知时间"
        return timeFormat.get()!!.format(Date(time))
    }

    suspend fun install(
        context: Context,
        version: RemoteVersion,
        displayName: String = "",
        onProgress: (Float, String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val root = GamePaths.root(context).apply { mkdirs() }
        val versionDir = File(root, "versions/${version.id}").apply { mkdirs() }
        val jsonFile = File(versionDir, "${version.id}.json")
        val jarFile = File(versionDir, "${version.id}.jar")

        onProgress(0.04f, "获取版本信息")
        var jsonText: String? = null
        var lastError: Exception? = null
        for (candidate in listOf(rewrite(version.url), version.url).distinct()) {
            try {
                jsonText = fetchText(candidate)
                break
            } catch (e: Exception) {
                lastError = e
            }
        }
        val text = jsonText ?: throw lastError ?: IllegalStateException("版本信息下载失败")
        val json = JSONObject(text)
        jsonFile.writeText(text, Charsets.UTF_8)

        val client = json.optJSONObject("downloads")?.optJSONObject("client")
        val clientUrl = client?.optString("url").orEmpty()
        val clientSha1 = client?.optString("sha1").orEmpty()
        if (clientUrl.isBlank()) throw IllegalStateException("该版本没有客户端文件")

        onProgress(0.10f, "下载客户端")
        downloadFile(clientUrl, jarFile, clientSha1) { read, total ->
            val fraction = if (total > 0) read.toFloat() / total else 0f
            onProgress(0.10f + fraction * 0.16f, "下载客户端 ${(fraction * 100).toInt()}%")
        }

        val librariesRoot = File(root, "libraries").apply { mkdirs() }
        val libraries = json.optJSONArray("libraries") ?: org.json.JSONArray()
        val libraryJobs = ArrayList<DownloadJob>()
        for (i in 0 until libraries.length()) {
            val library = libraries.optJSONObject(i) ?: continue
            if (!rulesAllow(library.optJSONArray("rules"))) continue
            val downloads = library.optJSONObject("downloads")
            val artifact = downloads?.optJSONObject("artifact")
            if (artifact != null) {
                val path = artifact.optString("path")
                val url = artifact.optString("url")
                if (path.isNotBlank() && url.isNotBlank()) {
                    libraryJobs.add(DownloadJob(url, File(librariesRoot, path), artifact.optString("sha1")))
                }
            } else if (downloads?.optJSONObject("classifiers") == null) {
                // 1.7 and earlier have no downloads node.
                val path = GamePaths.mavenPath(library.optString("name"))
                val base = library.optString("url").trimEnd('/').ifBlank { "https://libraries.minecraft.net" }
                if (path.isNotBlank() && base.isNotBlank()) {
                    libraryJobs.add(DownloadJob("$base/$path", File(librariesRoot, path), ""))
                }
            }
            val classifiers = downloads?.optJSONObject("classifiers") ?: continue
            val declared = library.optJSONObject("natives")
            val classifier = if (declared != null) {
                declared.optString(nativeKey())
                    .ifBlank { declared.optString("linux") }
                    .ifBlank { declared.optString("natives-linux") }
            } else {
                listOf(nativeKey(), "natives-linux", "natives-linux-arm64", "natives-linux-arm32")
                    .firstOrNull { classifiers.has(it) }
                    .orEmpty()
            }
            if (classifier.isBlank()) continue
            val native = classifiers.optJSONObject(classifier)
                ?: classifiers.optJSONObject("natives-linux")
                ?: continue
            val path = native.optString("path")
            val url = native.optString("url")
            if (path.isNotBlank() && url.isNotBlank()) {
                libraryJobs.add(DownloadJob(url, File(librariesRoot, path), native.optString("sha1")))
            }
        }
        downloadBatch(libraryJobs) { done, total ->
            onProgress(0.26f + done.toFloat() / total.coerceAtLeast(1) * 0.24f, "下载依赖库 $done/$total")
        }

        val assetIndex = json.optJSONObject("assetIndex")
        if (assetIndex != null) {
            val indexId = assetIndex.optString("id", version.id)
            val indexUrl = assetIndex.optString("url")
            val indexFile = File(root, "assets/indexes/$indexId.json").apply { parentFile?.mkdirs() }
            if (!indexFile.exists() || indexFile.length() == 0L) {
                if (indexUrl.isNotBlank()) {
                    var body: String? = null
                    var indexError: Exception? = null
                    for (candidate in listOf(rewrite(indexUrl), indexUrl).distinct()) {
                        try {
                            body = fetchText(candidate)
                            break
                        } catch (e: Exception) {
                            indexError = e
                        }
                    }
                    val text = body ?: throw (indexError ?: IllegalStateException("资源索引下载失败"))
                    indexFile.writeText(text, Charsets.UTF_8)
                }
            }
            val indexJson = runCatching { JSONObject(indexFile.readText()) }.getOrNull()
            val objects = indexJson?.optJSONObject("objects")
            if (objects != null) {
                val jobs = ArrayList<DownloadJob>()
                val names = objects.keys().asSequence().toList()
                names.forEach { name ->
                    val objectJson = objects.optJSONObject(name) ?: return@forEach
                    val hash = objectJson.optString("hash")
                    if (hash.length < 2) return@forEach
                    val target = File(root, "assets/objects/${hash.substring(0, 2)}/$hash")
                    if (!target.exists() || target.length() == 0L) {
                        jobs.add(
                            DownloadJob(
                                "https://resources.download.minecraft.net/${hash.substring(0, 2)}/$hash",
                                target,
                                hash
                            )
                        )
                    }
                }
                downloadBatch(jobs) { done, total ->
                    onProgress(0.50f + done.toFloat() / total.coerceAtLeast(1) * 0.42f, "下载资源文件 $done/$total")
                }
            }
            if (indexJson != null) buildVirtualAssets(root, indexJson)
        }

        val logging = json.optJSONObject("logging")?.optJSONObject("client")?.optJSONObject("file")
        if (logging != null) {
            val id = logging.optString("id", "client")
            val url = logging.optString("url")
            if (url.isNotBlank()) {
                val target = File(root, "assets/log_configs/$id")
                if (!target.exists() || target.length() == 0L) {
                    runCatching { downloadFile(url, target, logging.optString("sha1")) { _, _ -> } }
                }
            }
        }

        onProgress(0.98f, "写入实例")
        val loader = "原版"
        val subtitle = "已安装 · ${formatTime(version.releaseTime)}"
        InstanceStore.addInstalled(displayName.ifBlank { version.id }, version.id, loader, subtitle, root.absolutePath)
        onProgress(1f, "安装完成")
    }

    suspend fun loaderVersions(version: RemoteVersion, type: String): List<String> = withContext(Dispatchers.IO) {
        val label = when {
            type.equals("LegacyFabric", true) -> "LegacyFabric"
            type.equals("Quilt", true) -> "Quilt"
            else -> "Fabric"
        }
        val meta = when (label) {
            "LegacyFabric" -> "https://meta.legacyfabric.net/v2/versions/loader/${version.id}"
            "Quilt" -> "https://meta.quiltmc.org/v3/versions/loader/${version.id}"
            else -> "https://meta.fabricmc.net/v2/versions/loader/${version.id}"
        }
        val loaders = fetchJsonArrayAny(listOf(rewrite(meta), meta))
        val stable = ArrayList<String>()
        val unstable = ArrayList<String>()
        for (i in 0 until loaders.length()) {
            val item = loaders.optJSONObject(i) ?: continue
            val loader = item.optJSONObject("loader") ?: item
            val candidate = loader.optString("version")
            if (candidate.isBlank() || candidate in stable || candidate in unstable) continue
            if (loader.optBoolean("stable", true)) stable.add(candidate) else unstable.add(candidate)
        }
        stable + unstable
    }

    suspend fun installLoader(
        context: Context,
        version: RemoteVersion,
        type: String,
        loaderVersion: String? = null,
        displayName: String = "",
        onProgress: (Float, String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val root = GamePaths.root(context).apply { mkdirs() }
        val vanillaDir = File(root, "versions/${version.id}")
        val vanillaJsonFile = File(vanillaDir, "${version.id}.json")
        if (!vanillaJsonFile.isFile) {
            install(context, version, onProgress = onProgress)
        }
        val vanilla = JSONObject(vanillaJsonFile.readText())
        val label = when {
            type.equals("LegacyFabric", true) -> "LegacyFabric"
            type.equals("Quilt", true) -> "Quilt"
            else -> "Fabric"
        }
        onProgress(0.02f, "获取 $label 加载器")
        val meta = when (label) {
            "LegacyFabric" -> "https://meta.legacyfabric.net/v2/versions/loader/${version.id}"
            "Quilt" -> "https://meta.quiltmc.org/v3/versions/loader/${version.id}"
            else -> "https://meta.fabricmc.net/v2/versions/loader/${version.id}"
        }
        val loaders = fetchJsonArrayAny(listOf(rewrite(meta), meta))
        if (loaders.length() == 0) throw IllegalStateException("没有适配 ${version.id} 的 $label 加载器")
        var selectedVersion = loaderVersion?.trim().orEmpty()
        if (selectedVersion.isBlank()) {
            for (i in 0 until loaders.length()) {
                val item = loaders.optJSONObject(i) ?: continue
                val loader = item.optJSONObject("loader") ?: item
                val candidate = loader.optString("version")
                if (candidate.isBlank()) continue
                if (selectedVersion.isBlank()) selectedVersion = candidate
                if (loader.optBoolean("stable", true)) {
                    selectedVersion = candidate
                    break
                }
            }
        }
        if (selectedVersion.isBlank()) throw IllegalStateException("$label 加载器版本无效")
        val chosenLoaderVersion = selectedVersion
        val profileBase = when (label) {
            "LegacyFabric" ->
                "https://meta.legacyfabric.net/v2/versions/loader/${version.id}/$chosenLoaderVersion/profile/json"
            "Quilt" ->
                "https://meta.quiltmc.org/v3/versions/loader/${version.id}/$chosenLoaderVersion/profile/json"
            else ->
                "https://meta.fabricmc.net/v2/versions/loader/${version.id}/$chosenLoaderVersion/profile/json"
        }
        onProgress(0.06f, "读取 $label 配置")
        val profile = fetchJsonObjectAny(listOf(rewrite(profileBase), profileBase))
        val profileId = profile.optString("id").ifBlank {
            "${label.lowercase()}-loader-$chosenLoaderVersion-${version.id}"
        }

        val librariesRoot = File(root, "libraries").apply { mkdirs() }
        val libraries = profile.optJSONArray("libraries") ?: JSONArray()
        val jobs = ArrayList<DownloadJob>()
        for (i in 0 until libraries.length()) {
            val library = libraries.optJSONObject(i) ?: continue
            if (!rulesAllow(library.optJSONArray("rules"))) continue
            val artifact = library.optJSONObject("downloads")?.optJSONObject("artifact")
            val path = artifact?.optString("path").orEmpty().ifBlank { GamePaths.mavenPath(library.optString("name")) }
            val url = artifact?.optString("url").orEmpty().ifBlank {
                val base = library.optString("url").trimEnd('/').ifBlank {
                    when (label) {
                        "LegacyFabric" -> "https://maven.legacyfabric.net"
                        "Quilt" -> "https://maven.quiltmc.org/repository/release"
                        else -> "https://maven.fabricmc.net"
                    }
                }
                if (base.isBlank() || path.isBlank()) "" else "$base/$path"
            }
            if (path.isNotBlank() && url.isNotBlank()) {
                jobs.add(DownloadJob(url, File(librariesRoot, path), artifact?.optString("sha1").orEmpty()))
            }
        }
        downloadBatch(jobs) { done, total ->
            onProgress(0.10f + done.toFloat() / total.coerceAtLeast(1) * 0.55f, "下载 $label 依赖库 $done/$total")
        }

        onProgress(0.72f, "合并 $label 启动配置")
        val merged = JSONObject(profile.toString())
        merged.put("id", profileId)
        merged.put("inheritsFrom", version.id)
        if (merged.optString("mainClass").isBlank()) {
            merged.put("mainClass", vanilla.optString("mainClass"))
        }
        val loaderDir = File(root, "versions/$profileId").apply { mkdirs() }
        val loaderJson = File(loaderDir, "$profileId.json")
        loaderJson.writeText(merged.toString(2), Charsets.UTF_8)
        val vanillaJar = File(vanillaDir, "${version.id}.jar")
        if (!vanillaJar.isFile) throw IllegalStateException("缺少原版客户端 JAR")
        vanillaJar.copyTo(File(loaderDir, "$profileId.jar"), overwrite = true)

        onProgress(0.98f, "写入 $label 实例")
        val subtitle = "$label $chosenLoaderVersion · ${formatTime(version.releaseTime)}"
        InstanceStore.addInstalled(displayName.ifBlank { "${version.id}-$label" }, profileId, label, subtitle, root.absolutePath)
        onProgress(1f, "$label 安装完成")
        profileId
    }

    private fun collectMissingLibraries(gameRoot: File, merged: JSONObject): List<DownloadJob> {
        val librariesRoot = File(gameRoot, "libraries")
        val jobs = ArrayList<DownloadJob>()
        val libraries = merged.optJSONArray("libraries") ?: JSONArray()
        for (i in 0 until libraries.length()) {
            val library = libraries.optJSONObject(i) ?: continue
            if (!rulesAllow(library.optJSONArray("rules"))) continue
            if (library.has("clientreq") && !library.optBoolean("clientreq", true)) continue
            val name = library.optString("name")
            if (name.startsWith("org.lwjgl") || name.startsWith("net.java.jinput")) continue
            val downloads = library.optJSONObject("downloads")
            val artifact = downloads?.optJSONObject("artifact")
            if (artifact == null) {
                val classifiers = downloads?.optJSONObject("classifiers")
                val native = classifiers?.let { nativeArtifact(library, it) }
                if (native != null) {
                    val path = native.optString("path")
                    val url = native.optString("url")
                    val target = File(librariesRoot, path)
                    if (path.isNotBlank() && url.isNotBlank() &&
                        (!target.isFile || target.length() == 0L)
                    ) {
                        jobs.add(DownloadJob(url, target, native.optString("sha1").orEmpty()))
                    }
                }
                continue
            }
            val path = artifact.optString("path").orEmpty().ifBlank { GamePaths.mavenPath(library.optString("name")) }
            if (path.isBlank()) continue
            val base = library.optString("url").trimEnd('/')
            val url = artifact.optString("url").orEmpty().ifBlank {
                when {
                    base.isNotBlank() -> "$base/$path"
                    library.optString("name").isNotBlank() -> "https://libraries.minecraft.net/$path"
                    else -> ""
                }
            }
            if (url.isBlank()) continue
            val target = File(librariesRoot, path)
            if (!target.isFile || target.length() == 0L) {
                jobs.add(DownloadJob(url, target, artifact.optString("sha1").orEmpty()))
            }
        }
        return jobs
    }

    suspend fun repairLibraries(
        gameRoot: File,
        merged: JSONObject,
        onProgress: (String) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        val jobs = collectMissingLibraries(gameRoot, merged)
        if (jobs.isEmpty()) return@withContext 0
        onProgress("补全 ${jobs.size} 个运行库")
        downloadBatch(jobs) { done, total ->
            onProgress("补全运行库 $done/$total")
        }
        jobs.size
    }

    private const val REPAIR_INTERVAL_MS = 24L * 60L * 60L * 1000L

    private fun repairStamp(gameRoot: File): File = File(gameRoot, ".tcl-repair")

    private fun repairFingerprint(gameRoot: File, versionId: String, merged: JSONObject): String =
        buildString {
            // schema 版本：逻辑变更（如把资源对象纳入补全范围）后递增，让旧 .tcl-repair 戳失效并重新检查一次
            append("s2/")
            append(versionId)
            var cursor = versionId
            val chain = HashSet<String>()
            while (cursor.isNotBlank() && chain.add(cursor)) {
                val file = File(gameRoot, "versions/$cursor/$cursor.json")
                append('/').append(file.length()).append(':').append(file.lastModified())
                cursor = runCatching { JSONObject(file.readText()).optString("inheritsFrom") }
                    .getOrNull().orEmpty()
            }
            val jarId = merged.optString("jar").ifBlank { versionId }
            append('/').append(File(gameRoot, "versions/$jarId/$jarId.jar").length())
            val indexId = merged.optJSONObject("assetIndex")?.optString("id", versionId).orEmpty()
            if (indexId.isNotBlank()) {
                val index = File(gameRoot, "assets/indexes/$indexId.json")
                append('/').append(index.length()).append(':').append(index.lastModified())
            }
        }

    private fun markRepaired(gameRoot: File, versionId: String, merged: JSONObject) {
        runCatching {
            repairStamp(gameRoot).writeText(
                repairFingerprint(gameRoot, versionId, merged) + "|" + System.currentTimeMillis()
            )
        }
    }

    fun repairRequired(gameRoot: File, versionId: String, merged: JSONObject): Boolean {
        val parts = runCatching { repairStamp(gameRoot).readText().trim() }.getOrDefault("").split("|")
        if (parts.firstOrNull() != repairFingerprint(gameRoot, versionId, merged)) return true
        val last = parts.getOrNull(1)?.toLongOrNull() ?: 0L
        if (System.currentTimeMillis() - last > REPAIR_INTERVAL_MS) return true
        return collectMissingLibraries(gameRoot, merged).isNotEmpty()
    }

    suspend fun repairGameFiles(
        gameRoot: File,
        versionId: String,
        merged: JSONObject,
        onProgress: (String) -> Unit = {},
        includeAssets: Boolean = true
    ): Int = withContext(Dispatchers.IO) {
        val jobs = ArrayList<DownloadJob>(collectMissingLibraries(gameRoot, merged))

        val chain = ArrayList<String>()
        var cursor = versionId
        while (cursor.isNotBlank() && cursor !in chain) {
            chain.add(cursor)
            val file = File(gameRoot, "versions/$cursor/$cursor.json")
            if (!file.isFile) {
                val entry = runCatching {
                    (cachedVersions() ?: loadVersions()).firstOrNull { it.id == cursor }
                }.getOrNull()
                val url = entry?.url.orEmpty()
                if (url.isNotBlank()) jobs.add(DownloadJob(url, file, ""))
            }
            cursor = runCatching { JSONObject(file.readText()).optString("inheritsFrom") }.getOrNull().orEmpty()
        }

        val jarId = merged.optString("jar").ifBlank { versionId }
        val client = merged.optJSONObject("downloads")?.optJSONObject("client")
        val clientUrl = client?.optString("url").orEmpty()
        val clientJar = File(gameRoot, "versions/$jarId/$jarId.jar")
        if (clientUrl.isNotBlank() && !clientJar.isFile) {
            jobs.add(DownloadJob(clientUrl, clientJar, client?.optString("sha1").orEmpty()))
        }

        val assetIndex = merged.optJSONObject("assetIndex")
        if (assetIndex != null) {
            val indexId = assetIndex.optString("id", versionId)
            val indexFile = File(gameRoot, "assets/indexes/$indexId.json")
            val indexUrl = assetIndex.optString("url")
            if (indexUrl.isNotBlank() && (!indexFile.isFile || indexFile.length() == 0L)) {
                jobs.add(DownloadJob(indexUrl, indexFile, assetIndex.optString("sha1")))
            }
            val objects = runCatching { JSONObject(indexFile.readText()).optJSONObject("objects") }.getOrNull()
            // 1.21+ 的资源（贴图、全景图、语言、音效等）在启动/资源加载阶段就会读取，
            // 缺任何一个对象都会导致 NoSuchFileException 崩溃，因此必须补齐全部资源对象。
            if (includeAssets && objects != null) {
                val present = HashSet<String>(objects.length() * 2)
                File(gameRoot, "assets/objects").listFiles()?.forEach { sub ->
                    if (sub.isDirectory) sub.list()?.forEach { present.add(it) }
                }
                val names = objects.keys()
                while (names.hasNext()) {
                    val item = objects.optJSONObject(names.next()) ?: continue
                    val hash = item.optString("hash")
                    if (hash.length < 2 || hash in present) continue
                    val target = File(gameRoot, "assets/objects/${hash.substring(0, 2)}/$hash")
                    jobs.add(
                        DownloadJob(
                            "https://resources.download.minecraft.net/${hash.substring(0, 2)}/$hash",
                            target,
                            hash
                        )
                    )
                }
            }
        }

        val logging = merged.optJSONObject("logging")?.optJSONObject("client")?.optJSONObject("file")
        if (logging != null) {
            val url = logging.optString("url")
            val id = logging.optString("id", "client")
            val target = File(gameRoot, "assets/log_configs/$id")
            if (url.isNotBlank() && (!target.isFile || target.length() == 0L)) {
                jobs.add(DownloadJob(url, target, logging.optString("sha1")))
            }
        }

        val pending = jobs.filter { !it.target.isFile || it.target.length() == 0L }
        if (pending.isEmpty()) {
            markRepaired(gameRoot, versionId, merged)
            return@withContext 0
        }
        onProgress("正在补全 ${pending.size} 个游戏文件…")
        downloadBatch(pending) { done, total ->
            onProgress("正在补全游戏文件 $done/$total")
        }
        if (includeAssets && assetIndex != null) {
            val indexId = assetIndex.optString("id", versionId)
            val indexFile = File(gameRoot, "assets/indexes/$indexId.json")
            val indexJson = runCatching { JSONObject(indexFile.readText()) }.getOrNull()
            if (indexJson != null) buildVirtualAssets(gameRoot, indexJson)
        }
        markRepaired(gameRoot, versionId, merged)
        pending.size
    }

    private fun buildVirtualAssets(root: File, index: JSONObject) {
        if (!index.optBoolean("virtual") && !index.optBoolean("map_to_resources")) return
        val objects = index.optJSONObject("objects") ?: return
        val outDir = File(root, "assets/virtual/legacy")
        val keys = objects.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            val hash = objects.optJSONObject(name)?.optString("hash").orEmpty()
            if (hash.length < 2) continue
            val source = File(root, "assets/objects/${hash.substring(0, 2)}/$hash")
            if (!source.isFile) continue
            val dest = File(outDir, name)
            if (dest.exists()) continue
            dest.parentFile?.mkdirs()
            val linked = runCatching {
                android.system.Os.symlink(source.absolutePath, dest.absolutePath)
            }.isSuccess
            if (!linked) runCatching { source.copyTo(dest, overwrite = false) }
        }
    }

    private fun nativeKey(): String {
        val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        return when {
            abi.contains("arm64") -> "natives-linux-arm64"
            abi.contains("armeabi") -> "natives-linux-arm32"
            else -> "natives-linux"
        }
    }

    internal fun nativeArtifact(library: JSONObject, classifiers: JSONObject): JSONObject? {
        val declared = library.optJSONObject("natives")
        val key = if (declared != null) {
            declared.optString(nativeKey())
                .ifBlank { declared.optString("linux") }
                .ifBlank { declared.optString("natives-linux") }
        } else {
            listOf(nativeKey(), "natives-linux").firstOrNull { classifiers.has(it) }.orEmpty()
        }
        if (key.isBlank()) return null
        return classifiers.optJSONObject(key) ?: classifiers.optJSONObject("natives-linux")
    }

    private fun rulesAllow(rules: org.json.JSONArray?): Boolean {
        if (rules == null) return true
        var allowed = false
        for (i in 0 until rules.length()) {
            val rule = rules.optJSONObject(i) ?: continue
            val action = rule.optString("action")
            val os = rule.optJSONObject("os")
            var matches = true
            if (os != null) {
                val name = os.optString("name")
                if (name.isNotBlank() && name != "linux" && name != "android") matches = false
                val arch = os.optString("arch")
                if (arch.isNotBlank() && !android.os.Build.SUPPORTED_ABIS.any { it.contains(arch) }) matches = false
            }
            val features = rule.optJSONObject("features")
            if (features != null && features.has("is_demo_user") && features.optBoolean("is_demo_user")) matches = false
            if (matches) allowed = action == "allow"
        }
        return allowed
    }

    private suspend fun downloadBatch(
        jobs: List<DownloadJob>,
        onTick: (Int, Int) -> Unit
    ) {
        val pending = jobs.filter { job ->
            if (!job.target.exists() || job.target.length() == 0L) true
            else if (job.sha1.isBlank()) false
            else !job.sha1.equals(cachedSha1(job.target), ignoreCase = true)
        }
        if (pending.isEmpty()) return
        val limit = Downloader.autoThreads(pending.size).coerceIn(1, pending.size)
        val semaphore = Semaphore(limit)
        val done = AtomicInteger(0)
        val errors = ConcurrentLinkedQueue<Throwable>()
        coroutineScope {
            pending.map { job ->
                async {
                    semaphore.withPermit {
                        try {
                            if (InstallManager.cancelRequested) throw IllegalStateException("已取消")
                            downloadFile(job.url, job.target, job.sha1) { _, _ -> }
                        } catch (t: Throwable) {
                            errors.add(IllegalStateException("${job.target.name}: ${t.message}", t))
                        } finally {
                            val finished = done.incrementAndGet()
                            DownloadMonitor.setFiles(finished, pending.size)
                            onTick(finished, pending.size)
                        }
                    }
                }
            }.awaitAll()
        }
        if (errors.isNotEmpty()) {
            val sample = errors.take(3).joinToString("；") { it.message.orEmpty() }
            throw IllegalStateException("有 ${errors.size} 个文件下载失败：$sample")
        }
    }

    private suspend fun downloadFile(
        url: String,
        target: File,
        sha1: String = "",
        progress: (Long, Long) -> Unit
    ) {
        var lastError: Exception? = null
        val sources = listOf(rewrite(url), url).distinct()
        val monitorId = DownloadMonitor.begin()
        try {
            for (round in 0 until 2) {
                if (InstallManager.cancelRequested) throw IllegalStateException("已取消")
                try {
                    Downloader.fetch(
                        url = sources.first(),
                        target = target,
                        expectedSha256 = null,
                        mirrors = sources.drop(1),
                        isCancelled = { InstallManager.cancelRequested }
                    ) { p ->
                        DownloadMonitor.update(monitorId, p.bytes, p.total, p.connections)
                        progress(p.bytes, p.total)
                    }
                    if (sha1.isNotBlank() && !sha1.equals(Digests.sha1(target), ignoreCase = true)) {
                        throw IllegalStateException("SHA-1 校验失败")
                    }
                    return
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    lastError = e
                    runCatching { target.delete() }
                    val throttled = e.message?.contains("429") == true || e.message?.contains("503") == true
                    if (round == 0) {
                        runCatching { Thread.sleep(if (throttled) 1200L else 300L) }
                    }
                }
            }
            throw lastError ?: IllegalStateException("下载失败")
        } finally {
            DownloadMonitor.finish(monitorId)
        }
    }

    private fun cachedSha1(file: File): String {
        val key = "${file.absolutePath}|${file.length()}|${file.lastModified()}"
        synchronized(sha1Cache) { sha1Cache[key]?.let { return it } }
        val hash = Digests.sha1(file)
        synchronized(sha1Cache) { sha1Cache[key] = hash }
        return hash
    }

}
