package top.tcraft.launcher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

object ForgeInstaller {
    private const val FORGE_MAVEN = "https://maven.minecraftforge.net"
    private const val NEOFORGE_MAVEN = "https://maven.neoforged.net/releases"

    suspend fun install(
        context: Context,
        version: RemoteVersion,
        type: String,
        requestedLoader: String? = null,
        displayName: String = "",
        onProgress: (Float, String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val label = if (type.equals("NeoForge", true)) "NeoForge" else "Forge"
        val root = GamePaths.root(context).apply { mkdirs() }
        val vanillaDir = File(root, "versions/${version.id}")
        if (!File(vanillaDir, "${version.id}.json").isFile) {
            VersionRepository.install(context, version, onProgress = onProgress)
        }
        onProgress(0.04f, "获取 $label 版本")
        val loaderVersion = requestedLoader?.takeIf { it.isNotBlank() } ?: latestLoader(version.id, label)
        val installerUrl = if (label == "NeoForge") {
            "$NEOFORGE_MAVEN/net/neoforged/neoforge/$loaderVersion/neoforge-$loaderVersion-installer.jar"
        } else {
            "$FORGE_MAVEN/net/minecraftforge/forge/${version.id}-$loaderVersion/forge-${version.id}-$loaderVersion-installer.jar"
        }
        val work = File(context.filesDir, "forge").apply { mkdirs() }
        val installer = File(work, "${label.lowercase()}-$loaderVersion-installer.jar")
        if (!installer.isFile || installer.length() == 0L) {
            onProgress(0.08f, "下载 $label 安装器")
            download(installerUrl, installer)
        }
        val bridge = File(work, "ForgeInstallerBridge.jar")
        if (!bridge.isFile || bridge.length() == 0L) {
            context.assets.open("runtime/forge/ForgeInstallerBridge.jar").use { input ->
                FileOutputStream(bridge).use { output -> input.copyTo(output) }
            }
        }
        val profileId = readProfileId(installer) ?: if (label == "NeoForge") {
            "neoforge-$loaderVersion"
        } else {
            "${version.id}-forge-$loaderVersion"
        }
        val requiredMajor = when {
            compareVersions(version.id, "1.16.5") <= 0 -> 8
            compareVersions(version.id, "1.20.4") <= 0 -> 17
            else -> 21
        }
        var java = JreManager.javaPath(context, requiredMajor).absolutePath
        if (!File(java).isFile) {
            JreManager.ensure(context, requiredMajor) { onProgress(0.1f, it) }
            java = JreManager.javaPath(context, requiredMajor).absolutePath
        }
        if (java.isBlank() || !File(java).isFile) {
            throw IllegalStateException("未找到内置 Java，请先在设置中重新安装 Java 运行时")
        }
        val jreHome = File(java).parentFile?.parentFile
            ?: throw IllegalStateException("Java 路径无效")
        val mirror = LauncherPrefs.settingString("SystemBmclRoot").trim().trimEnd('/')
            .ifBlank { "https://bmclapi2.bangbang93.com" } + "/maven"
        onProgress(0.14f, "启动 $label 安装器")
        val command = listOf(
            java,
            "-Djava.awt.headless=true",
            "-Djava.home=${jreHome.absolutePath}",
            "-Djava.io.tmpdir=${context.cacheDir.absolutePath}",
            "-Duser.home=${root.absolutePath}",
            "-Dfile.encoding=UTF-8",
            "-cp",
            "${installer.absolutePath}${File.pathSeparator}${bridge.absolutePath}",
            "tcraft.ForgeInstallerBridge",
            root.absolutePath,
            installer.absolutePath,
            mirror,
            "1"
        )
        val process = ProcessBuilder(command)
            .directory(root)
            .redirectErrorStream(true)
            .apply {
                environment()["JAVA_HOME"] = jreHome.absolutePath
                environment()["LD_LIBRARY_PATH"] = JavaRuntime.libraryPath(
                    context,
                    java,
                    File(context.filesDir, "runtime/lwjgl/natives")
                )
            }
            .start()
        val output = StringBuilder()
        val progress = 0.15f
        process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                output.appendLine(line)
                if (output.length > 24000) output.delete(0, output.length - 20000)
                val lower = line.lowercase()
                if (lower.contains("download") || lower.contains("extract") || lower.contains("patch")) {
                    onProgress(progress.coerceAtMost(0.94f), line.take(90))
                }
            }
        }
        val finished = process.waitFor(15, TimeUnit.MINUTES)
        if (!finished) {
            process.destroyForcibly()
            throw IllegalStateException("$label 安装器超时")
        }
        if (process.exitValue() != 0) {
            throw IllegalStateException("$label 安装失败：${output.takeLast(1200)}")
        }
        val profileDir = File(root, "versions/$profileId")
        if (!File(profileDir, "$profileId.json").isFile) {
            val found = root.resolve("versions").listFiles()
                ?.filter { it.isDirectory && File(it, "${it.name}.json").isFile }
                ?.filter { it.name != version.id }
                ?.maxByOrNull { File(it, "${it.name}.json").lastModified() }
            if (found != null) {
                val foundId = found.name
                InstanceStore.addInstalled(
                    displayName.ifBlank { "${version.id}-$label" },
                    foundId,
                    label,
                    "$label $loaderVersion · ${VersionRepository.formatTime(version.releaseTime)}",
                    root.absolutePath
                )
                onProgress(1f, "$label 安装完成")
                return@withContext foundId
            }
            throw IllegalStateException("$label 安装器未生成版本配置")
        }
        onProgress(0.98f, "写入 $label 实例")
        InstanceStore.addInstalled(
            displayName.ifBlank { "${version.id}-$label" },
            profileId,
            label,
            "$label $loaderVersion · ${VersionRepository.formatTime(version.releaseTime)}",
            root.absolutePath
        )
        onProgress(1f, "$label 安装完成")
        profileId
    }

    suspend fun loaderVersions(gameVersion: String, type: String): List<String> = withContext(Dispatchers.IO) {
        val list = if (type.equals("NeoForge", true)) neoforgeVersions(gameVersion) else forgeVersions(gameVersion)
        list.distinct().sortedWith { a, b -> compareVersions(b, a) }
    }

    private fun latestLoader(gameVersion: String, label: String): String {
        val versions = if (label == "NeoForge") neoforgeVersions(gameVersion) else forgeVersions(gameVersion)
        if (versions.isEmpty()) throw IllegalStateException("$label 没有适用于 $gameVersion 的版本")
        return versions.maxWithOrNull(Comparator { a, b -> compareVersions(a, b) })
            ?: throw IllegalStateException("$label 版本无效")
    }

    private fun forgeVersions(gameVersion: String): List<String> {
        val result = LinkedHashSet<String>()
        runCatching {
            val root = JSONArray(VersionRepository.fetchText("https://bmclapi2.bangbang93.com/forge/minecraft/$gameVersion"))
            for (i in 0 until root.length()) {
                val item = root.optJSONObject(i) ?: continue
                if (item.optString("mcversion") != gameVersion) continue
                val value = item.optString("version")
                if (value.isNotBlank()) result.add(value)
            }
        }
        if (result.isEmpty()) {
            val sources = listOf(
                "https://bmclapi2.bangbang93.com/maven/net/minecraftforge/forge/maven-metadata.xml",
                "https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml"
            )
            for (source in sources) {
                runCatching {
                    val xml = VersionRepository.fetchText(source)
                    Regex("<version>${Regex.escape(gameVersion)}-([^<]+)</version>").findAll(xml).forEach {
                        result.add(it.groupValues[1])
                    }
                }
                if (result.isNotEmpty()) break
            }
        }
        return result.toList()
    }

    private fun neoforgeVersions(gameVersion: String): List<String> {
        val parts = gameVersion.split(".")
        val prefix = if (parts.size >= 3) "${parts[1]}.${parts[2]}." else return emptyList()
        val result = LinkedHashSet<String>()
        val metadataSources = listOf(
            "https://bmclapi2.bangbang93.com/maven/net/neoforged/neoforge/maven-metadata.xml",
            "https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml"
        )
        for (source in metadataSources) {
            runCatching {
                val xml = VersionRepository.fetchText(source)
                Regex("<version>([^<]+)</version>").findAll(xml).forEach {
                    val value = it.groupValues[1]
                    if (value.startsWith(prefix)) result.add(value)
                }
            }
            if (result.isNotEmpty()) break
        }
        if (result.isEmpty()) {
            runCatching {
                val root = JSONObject(
                    VersionRepository.fetchText(
                        "https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge"
                    )
                )
                val versions = root.optJSONArray("versions") ?: JSONArray()
                for (i in 0 until versions.length()) {
                    val value = versions.optString(i)
                    if (value.startsWith(prefix)) result.add(value)
                }
            }
        }
        return result.toList()
    }

    private fun readProfileId(installer: File): String? {
        return runCatching {
            ZipFile(installer).use { zip ->
                val entry = zip.getEntry("install_profile.json") ?: return@use null
                val text = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
                val root = JSONObject(text)
                root.optString("version").ifBlank {
                    root.optJSONObject("install")?.optString("version").orEmpty()
                }.ifBlank {
                    root.optJSONObject("versionInfo")?.optString("id").orEmpty()
                }.ifBlank { null }
            }
        }.getOrNull()
    }

    private fun compareVersions(a: String, b: String): Int {
        val left = a.split(Regex("[^0-9]+")).filter { it.isNotBlank() }.mapNotNull { it.toIntOrNull() }
        val right = b.split(Regex("[^0-9]+")).filter { it.isNotBlank() }.mapNotNull { it.toIntOrNull() }
        for (i in 0 until maxOf(left.size, right.size)) {
            val x = left.getOrElse(i) { 0 }
            val y = right.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return a.compareTo(b)
    }

    private fun download(url: String, target: File) {
        val mirror = when {
            url.startsWith(FORGE_MAVEN) -> "https://bmclapi2.bangbang93.com/maven" + url.substring(FORGE_MAVEN.length)
            url.startsWith(NEOFORGE_MAVEN) -> "https://bmclapi2.bangbang93.com/maven" + url.substring(NEOFORGE_MAVEN.length)
            else -> ""
        }
        val candidates = listOf(mirror, url).filter { it.isNotBlank() }.distinct()
        var last: Throwable? = null
        for (candidate in candidates) {
            try {
                val connection = NetworkSettings.connection(URL(candidate)).apply {
                    connectTimeout = NetworkSettings.timeoutMs()
                    readTimeout = NetworkSettings.timeoutMs()
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
                }
                try {
                    val code = connection.responseCode
                    if (code !in 200..299) throw IllegalStateException("HTTP $code")
                    val total = connection.contentLengthLong
                    val monitorId = DownloadMonitor.begin()
                    DownloadMonitor.setTotal(monitorId, total)
                    try {
                        target.parentFile?.mkdirs()
                        connection.inputStream.use { input ->
                            FileOutputStream(target).use { output ->
                                NetThrottle.copy(input, output) { read ->
                                    DownloadMonitor.update(monitorId, read, total)
                                }
                            }
                        }
                    } finally {
                        DownloadMonitor.finish(monitorId)
                    }
                    return
                } finally {
                    connection.disconnect()
                }
            } catch (t: Throwable) {
                last = t
                target.delete()
            }
        }
        throw IllegalStateException(last?.message ?: "下载安装器失败")
    }
}
