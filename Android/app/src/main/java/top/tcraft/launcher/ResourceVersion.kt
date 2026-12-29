package top.tcraft.launcher

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.util.Locale

data class ResourceInfo(
    val platform: String = "modrinth",
    val projectId: String = "",
    val slug: String = "",
    val name: String = "",
    val desc: String = "",
    val icon: String = "",
    val website: String = "",
    val downloads: Long = 0L,
    val projectType: String = "mod",
    val resourceType: String = "mod",
    val targetVersion: String = "",
    val targetLoader: String = "",
    val loaders: List<String> = emptyList()
) {
    fun isCurseForge(): Boolean = platform == "curseforge"

    fun websiteOf(): String {
        if (website.isNotBlank()) return website
        val key = slug.ifBlank { projectId }
        if (isCurseForge()) {
            val kind = when (projectType) {
                "world" -> "worlds"
                "resourcepack" -> "texture-packs"
                "shader" -> "shaders"
                "modpack" -> "modpacks"
                else -> "mc-mods"
            }
            return "https://www.curseforge.com/minecraft/$kind/$key"
        }
        return "https://modrinth.com/${projectType.ifEmpty { "mod" }}/$key"
    }

    fun toProject(): ModrinthProject = ModrinthProject(
        id = projectId.ifBlank { slug },
        slug = slug.ifBlank { projectId },
        title = name,
        description = desc,
        author = "",
        downloads = downloads,
        iconUrl = icon,
        categories = loaders,
        source = platform,
        url = websiteOf()
    )

    companion object {
        fun typeLabel(type: String): String = when (type) {
            "modpack" -> "整合包"
            "datapack" -> "数据包"
            "resourcepack" -> "资源包"
            "shader" -> "光影包"
            "world" -> "世界"
            else -> "Mod"
        }

        fun categoryToType(category: String): String = when (category) {
            "整合包" -> "modpack"
            "数据包" -> "datapack"
            "资源包" -> "resourcepack"
            "光影包" -> "shader"
            "世界" -> "world"
            else -> "mod"
        }

        fun fromProject(
            project: ModrinthProject,
            category: String,
            targetVersion: String,
            targetLoader: String,
            targetLoaders: List<String> = emptyList()
        ): ResourceInfo {
            val type = categoryToType(category).ifBlank { projectTypeOr(project, category) }
            return ResourceInfo(
                platform = project.source.ifBlank { "modrinth" },
                projectId = project.id.ifBlank { project.slug },
                slug = project.slug,
                name = project.title,
                desc = project.description,
                icon = project.iconUrl,
                website = project.url,
                downloads = project.downloads,
                projectType = type,
                resourceType = type,
                targetVersion = targetVersion,
                targetLoader = targetLoader,
                loaders = targetLoaders
            )
        }

        private fun projectTypeOr(project: ModrinthProject, category: String): String {
            if (category.isNotBlank() && category != "收藏夹") return categoryToType(category)
            return when (project.classId) {
                4471 -> "modpack"
                6945 -> "datapack"
                12 -> "resourcepack"
                6552 -> "shader"
                17 -> "world"
                else -> "mod"
            }
        }
    }
}

class ResourceVersion {
    var id: String = ""
    var display: String = ""
    var version: String = ""
    var fileName: String = ""
    var downloadUrls: MutableList<String> = ArrayList()
    var hash: String = ""
    var size: Long = -1L
    var releaseDate: String = ""
    var releaseType: Int = 0
    var downloadCount: Long = 0L
    var gameVersions: MutableList<String> = ArrayList()
    var loaders: MutableList<String> = ArrayList()
    var rawDependencies: MutableList<String> = ArrayList()
    var optionalDependencies: MutableList<String> = ArrayList()
    var resourceType: String = "mod"

    val downloadUrl: String get() = downloadUrls.firstOrNull().orEmpty()

    fun title(useFileNameTitle: Boolean): String = stripExtension(if (useFileNameTitle) fileName else display)

    fun infoLine(): String {
        val parts = ArrayList<String>()
        if (loaders.isNotEmpty()) parts.add(displayLoaders(loaders))
        if (fileName.isNotEmpty() && fileName != display) parts.add(stripExtension(fileName))
        var allNonStandard = gameVersions.isNotEmpty()
        for (v in gameVersions) {
            val lower = v.lowercase(Locale.ROOT)
            if (v.contains(".") && !v.contains("w") && !lower.contains("snapshot") &&
                !v.contains("rc") && !lower.contains("pre") && !lower.contains("experimental") &&
                !v.contains("-") && v != LEGACY_TAG
            ) {
                allNonStandard = false
                break
            }
        }
        val sep = if (Lang.activeMode() == 1) ", " else "、"
        if (allNonStandard) parts.add(Lang.translate("游戏版本") + " " + gameVersions.joinToString(sep) { Lang.translate(it) })
        if (downloadCount > 0L) {
            val num = if (downloadCount > 100000L) {
                if (Lang.activeMode() == 1) {
                    Math.round(downloadCount / 1000.0).toString() + "k"
                } else {
                    Math.round(downloadCount / 10000.0).toString() + " " + Lang.translate("万")
                }
            } else {
                downloadCount.toString()
            }
            parts.add(Lang.translate("下载") + " " + num + " " + Lang.translate("次"))
        }
        val ago = timeAgo(releaseDate)
        if (ago.isNotEmpty()) parts.add(Lang.translate("更新于") + " " + ago)
        if (releaseType != 0) parts.add(Lang.translate(releaseTypeDisplay(releaseType)))
        return parts.joinToString(if (Lang.activeMode() == 1) ", " else "，")
    }

    fun toFileVersion(): ResourceFileVersion = ResourceFileVersion(
        id = id,
        name = display,
        versionNumber = version.ifBlank { display },
        gameVersions = gameVersions.toList(),
        loaders = loaders.toList(),
        fileName = fileName,
        downloadUrl = downloadUrl,
        downloads = downloadCount,
        date = releaseDate,
        requiredDependencies = rawDependencies.toList(),
        optionalDependencies = optionalDependencies.toList()
    )

    companion object {
        const val LEGACY_TAG = "远古版本"
        const val UNKNOWN_VERSION = "未知版本"

        fun fromModrinthJson(data: JSONObject, expectedType: String): ResourceVersion {
            val r = ResourceVersion()
            r.id = data.optString("id", "")
            r.display = data.optString("name", "").replace("\t", "").trim()
            r.version = data.optString("version_number", "")
            r.releaseDate = data.optString("date_published", "")
            r.releaseType = when (data.optString("version_type", "release")) {
                "release" -> 0
                "beta" -> 1
                else -> 2
            }
            r.downloadCount = data.optLong("downloads", 0L)
            val files = data.optJSONArray("files") ?: JSONArray()
            var primary: JSONObject? = null
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                if (f.optBoolean("primary", false)) { primary = f; break }
            }
            if (primary == null && files.length() > 0) primary = files.optJSONObject(0)
            if (primary != null) {
                r.fileName = primary.optString("filename", "")
                val u = primary.optString("url", "")
                if (u.isNotEmpty()) r.downloadUrls.add(u)
                r.size = if (primary.has("size")) primary.optLong("size") else -1L
                val sha1 = primary.optJSONObject("hashes")?.optString("sha1", "").orEmpty()
                if (sha1.isNotEmpty()) r.hash = sha1.lowercase(Locale.ROOT)
            }
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                val fn = f.optString("filename", "").lowercase(Locale.ROOT)
                if (fn.contains("source") || fn.contains("javadoc") || fn.endsWith("-dev.jar")) continue
                val u = f.optString("url", "")
                if (u.isNotEmpty() && !r.downloadUrls.contains(u)) r.downloadUrls.add(u)
            }
            val rawLoaders = strList(data.optJSONArray("loaders"))
            for (l in rawLoaders) if (!r.loaders.contains(l)) r.loaders.add(l)
            if (expectedType == "mod" || expectedType == "datapack") {
                for (l in rawLoaders) {
                    if (l.lowercase(Locale.ROOT) in listOf("bukkit", "folia", "paper", "purpur", "spigot")) {
                        r.resourceType = "plugin"
                        break
                    }
                }
                if (rawLoaders.contains("datapack")) r.resourceType = "datapack"
                if (r.loaders.isNotEmpty() && r.resourceType != "plugin" && r.resourceType != "datapack") {
                    r.resourceType = "mod"
                }
            } else {
                r.resourceType = expectedType
            }
            val deps = data.optJSONArray("dependencies") ?: JSONArray()
            for (i in 0 until deps.length()) {
                val dep = deps.optJSONObject(i) ?: continue
                val kind = dep.optString("dependency_type", "")
                val pid = dep.optString("project_id", "")
                if (pid.isEmpty()) continue
                if (kind == "required" && !r.rawDependencies.contains(pid)) r.rawDependencies.add(pid)
                else if (kind == "optional" && !r.optionalDependencies.contains(pid)) r.optionalDependencies.add(pid)
            }
            val rawVersions = strList(data.optJSONArray("game_versions"))
            val standards = ArrayList<String>()
            for (v in rawVersions) {
                val t = v.trim().lowercase(Locale.ROOT)
                if (!t.contains(".")) continue
                val mapped = when {
                    t.contains("-") -> t.substring(0, t.indexOf('-')) + " 预览版"
                    t.startsWith("b1.") -> LEGACY_TAG
                    else -> t
                }
                if (!standards.contains(mapped)) standards.add(mapped)
            }
            if (standards.size == 1) {
                r.gameVersions = standards
            } else if (standards.size > 1) {
                standards.sortWith { a, b -> compareVersion(b, a) }
                r.gameVersions = if (r.resourceType == "modpack") {
                    arrayListOf(standards[0])
                } else {
                    standards
                }
            } else {
                val snaps = rawVersions.map { it.trim() }.filter { it.matches(Regex("[0-9]{2}w[0-9]{2}[a-z]")) }
                r.gameVersions = if (snaps.isEmpty()) arrayListOf(UNKNOWN_VERSION) else ArrayList(snaps)
            }
            return r
        }

        fun fromCurseForgeJson(data: JSONObject, expectedType: String): ResourceVersion {
            val r = ResourceVersion()
            r.resourceType = expectedType
            r.id = data.optLong("id", 0L).toString()
            r.display = data.optString("displayName", "").replace("\t", "").trim()
            r.releaseDate = data.optString("fileDate", "")
            val rt = data.optInt("releaseType", 1)
            r.releaseType = when (rt) {
                1 -> 0
                2 -> 1
                else -> 2
            }
            r.downloadCount = data.optLong("downloadCount", 0L)
            r.fileName = data.optString("fileName", "")
            val len = data.optLong("fileLength", -1L)
            r.size = if (len == 0L) -1L else len
            val hashes = data.optJSONArray("hashes")
            if (hashes != null) {
                for (i in 0 until hashes.length()) {
                    val hm = hashes.optJSONObject(i) ?: continue
                    if (hm.optInt("algo", 0) == 1) {
                        r.hash = hm.optString("value", "").lowercase(Locale.ROOT)
                        break
                    }
                }
            }
            var url = data.optString("downloadUrl", "")
            if (url.isEmpty() && r.id.length > 4) {
                val encoded = URLEncoder.encode(r.fileName, "UTF-8").replace("+", "%20")
                url = "https://edge.forgecdn.net/files/${r.id.substring(0, 4)}/${r.id.substring(4)}/$encoded"
            }
            if (url.isNotEmpty()) {
                addUrl(r.downloadUrls, url.replace("-service.overwolf.wtf", ".forgecdn.net")
                    .replace("://edge.", "://mediafilez.").replace("://media.", "://mediafilez."))
                addUrl(r.downloadUrls, url.replace("://edge.", "://mediafilez.")
                    .replace("://media.", "://mediafilez."))
                addUrl(r.downloadUrls, url.replace("-service.overwolf.wtf", ".forgecdn.net"))
                addUrl(r.downloadUrls, url.replace("://media.", "://edge."))
            }
            val deps = data.optJSONArray("dependencies") ?: JSONArray()
            for (i in 0 until deps.length()) {
                val dep = deps.optJSONObject(i) ?: continue
                val rel = dep.optInt("relationType", 0)
                if (rel != 2 && rel != 3) continue
                val mid = dep.optLong("modId", 0L)
                if (mid <= 0L) continue
                val idStr = mid.toString()
                if (rel == 3 && !r.rawDependencies.contains(idStr)) r.rawDependencies.add(idStr)
                else if (rel == 2 && !r.optionalDependencies.contains(idStr)) r.optionalDependencies.add(idStr)
            }
            val rawVersions = strList(data.optJSONArray("gameVersions"))
            val standards = ArrayList<String>()
            for (v in rawVersions) {
                val t = v.trim().lowercase(Locale.ROOT)
                if (!isStandard(t)) continue
                val mapped = if (t.contains("-snapshot")) t.replace("-snapshot", " 预览版") else t
                if (!standards.contains(mapped)) standards.add(mapped)
            }
            if (standards.size > 1) standards.sortWith { a, b -> compareVersion(b, a) }
            if (standards.size > 1 && r.resourceType == "modpack") {
                r.gameVersions = arrayListOf(standards[0])
            } else if (standards.isNotEmpty()) {
                r.gameVersions = standards
            } else {
                r.gameVersions = arrayListOf(UNKNOWN_VERSION)
            }
            for (l in listOf("fabric", "forge", "quilt", "neoforge")) {
                if (rawVersions.contains(l)) r.loaders.add(l)
            }
            return r
        }

        private fun addUrl(out: MutableList<String>, url: String) {
            if (url.isNotEmpty() && !out.contains(url)) out.add(url)
        }

        private fun strList(arr: JSONArray?): List<String> {
            if (arr == null) return emptyList()
            val out = ArrayList<String>(arr.length())
            for (i in 0 until arr.length()) out.add(arr.optString(i))
            return out
        }

        fun stripExtension(name: String?): String {
            if (name == null) return ""
            val lower = name.lowercase(Locale.ROOT)
            for (ext in listOf(".zip", ".jar", ".mrpack", ".litemod")) {
                val idx = lower.lastIndexOf(ext)
                if (idx > 0) return name.substring(0, idx)
            }
            return name
        }

        fun displayLoaders(loaders: List<String>): String {
            val names = ArrayList<String>()
            for (l in loaders) {
                if (l.isNullOrEmpty()) continue
                names.add(l[0].uppercaseChar() + l.substring(1).lowercase(Locale.ROOT))
            }
            return names.joinToString(if (Lang.activeMode() == 1) ", " else "、")
        }

        fun isStandard(name: String?): Boolean {
            if (name == null || !name.startsWith("1.")) return false
            val body = name.substring(2)
            for (seg in body.split(Regex("[.-]"))) {
                if (seg.isEmpty() || !seg.all { it.isDigit() }) return false
            }
            return true
        }

        fun versionDrop(name: String?): Int {
            if (!isStandard(name)) return 209
            val body = name!!.substring(2)
            val head = if (body.contains('.')) body.substring(0, body.indexOf('.')) else body
            return runCatching { 100 + head.toInt() }.getOrDefault(209)
        }

        fun dropToVersion(drop: Int): String = "1." + (drop - 100)

        fun groupedName(name: String?, byDrop: Boolean, foldOld: Boolean): String {
            if (name.isNullOrEmpty()) return "其他"
            val drop = versionDrop(name)
            if (name.contains("w") || drop == 209) return "快照版"
            if (!isStandard(name) || (foldOld && drop < 120)) return "远古版"
            if (byDrop) return dropToVersion(drop)
            return name
        }

        fun compareVersion(a: String?, b: String?): Int {
            val sa = (a ?: "").lowercase(Locale.ROOT).split(Regex("[.\\s_+-]+"))
            val sb = (b ?: "").lowercase(Locale.ROOT).split(Regex("[.\\s_+-]+"))
            val n = maxOf(sa.size, sb.size)
            for (i in 0 until n) {
                val xa = if (i < sa.size) sa[i] else ""
                val xb = if (i < sb.size) sb[i] else ""
                if (xa == xb) continue
                val na = xa.isNotEmpty() && xa.all { it.isDigit() }
                val nb = xb.isNotEmpty() && xb.all { it.isDigit() }
                if (na && nb) {
                    val va = xa.toLongOrNull() ?: continue
                    val vb = xb.toLongOrNull() ?: continue
                    if (va != vb) return if (va > vb) 1 else -1
                } else {
                    val c = xa.compareTo(xb)
                    if (c != 0) return c
                }
            }
            return 0
        }

        fun releaseTypeDisplay(type: Int): String = when (type) {
            0 -> "正式版"
            1 -> "测试版"
            2 -> "抢先体验版"
            else -> "未知类型"
        }

        fun releaseTypeRank(type: Int): Int = if (type <= 2) type else 3

        fun timeAgo(iso: String?): String {
            if (iso.isNullOrEmpty()) return ""
            return try {
                val t = Instant.parse(iso).toEpochMilli()
                var seconds = (System.currentTimeMillis() - t) / 1000L
                if (seconds < 0) seconds = 0L
                when {
                    seconds < 60L -> Lang.translate("1 分钟内")
                    seconds < 3600L -> String.format(
                        Locale.ROOT, Lang.translate("%d 分钟前"), seconds / 60L
                    )
                    seconds < 86400L -> String.format(
                        Locale.ROOT, Lang.translate("%d 小时前"), seconds / 3600L
                    )
                    seconds < 86400L * 30L -> String.format(
                        Locale.ROOT, Lang.translate("%d 天前"), seconds / 86400L
                    )
                    seconds < 86400L * 365L -> String.format(
                        Locale.ROOT, Lang.translate("%d 个月前"), seconds / 86400L / 30L
                    )
                    else -> String.format(
                        Locale.ROOT, Lang.translate("%d 年前"), seconds / 86400L / 365L
                    )
                }
            } catch (_: Exception) {
                ""
            }
        }
    }
}
