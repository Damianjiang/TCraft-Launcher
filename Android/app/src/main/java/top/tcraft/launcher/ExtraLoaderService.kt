package top.tcraft.launcher

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.URL

data class ExtraInstaller(val label: String, val fileName: String, val url: String)

object ExtraLoaderService {
    private const val OPTIFINE_TTL = 5L * 60L * 1000L
    private var optiFineCacheMc = ""
    private var optiFineCacheAt = 0L
    private var optiFineCacheEntries: List<ExtraInstaller> = emptyList()

    suspend fun versions(type: String, mc: String): List<String> = withContext(Dispatchers.IO) {
        when (type) {
            "OptiFine" -> optifineVersions(mc).map { it.label }
            "Cleanroom" -> if (mc == "1.12.2") cleanroomVersions() else emptyList()
            "LabyMod" -> listOf("production", "snapshot")
            else -> emptyList()
        }
    }

    suspend fun downloadInstaller(
        context: Context,
        type: String,
        mc: String,
        label: String
    ): File = withContext(Dispatchers.IO) {
        val installer = when (type) {
            "OptiFine" -> optifineVersions(mc).firstOrNull { it.label == label }
                ?: throw IllegalStateException("找不到 OptiFine $label 的安装文件")
            "Cleanroom" -> ExtraInstaller(
                label,
                "cleanroom-$label-installer.jar",
                "https://github.com/CleanroomMC/Cleanroom/releases/download/$label/cleanroom-$label-installer.jar"
            )
            "LabyMod" -> ExtraInstaller(
                label,
                "LabyMod4${if (label == "snapshot") "Snapshot" else "Production"}Installer.jar",
                "https://releases.labymod.net/api/v1/installer/$label/java"
            )
            else -> throw IllegalStateException("未知安装器：$type")
        }
        val target = File(
            context.getExternalFilesDir("Download") ?: context.filesDir,
            "Installer/${installer.fileName}"
        )
        target.parentFile?.mkdirs()
        ModrinthService.downloadFile(installer.url, target)
        if (!target.isFile || target.length() == 0L) throw IllegalStateException("安装器下载失败")
        target
    }

    private fun optifineVersions(mc: String): List<ExtraInstaller> {
        val now = System.currentTimeMillis()
        if (mc == optiFineCacheMc && now - optiFineCacheAt < OPTIFINE_TTL) {
            return optiFineCacheEntries
        }
        val text = get("https://bmclapi2.bangbang93.com/optifine/versionList")
        val array = JSONArray(text)
        val out = ArrayList<ExtraInstaller>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (item.optString("mcversion") != mc) continue
            val rawType = item.optString("type").trim().ifBlank { "HD_U" }
            val type = rawType.replace("HD_U", "").replace("_", " ").trim()
            val patch = item.optString("patch").trim()
            val label = listOf(type, patch).filter { it.isNotBlank() }.joinToString(" ").ifBlank { item.optString("filename") }
            val fileName = item.optString("filename").ifBlank { "OptiFine-$mc-${label.replace(' ', '_')}.jar" }
            val url = "https://bmclapi2.bangbang93.com/optifine/$mc/$rawType/$patch"
            out.add(ExtraInstaller(label, fileName, url))
        }
        if (out.isEmpty()) throw IllegalStateException("OptiFine 没有适用于 Minecraft $mc 的版本")
        optiFineCacheMc = mc
        optiFineCacheAt = now
        optiFineCacheEntries = out
        return out
    }

    private fun cleanroomVersions(): List<String> {
        val array = JSONArray(get("https://api.github.com/repos/CleanroomMC/Cleanroom/releases"))
        val out = ArrayList<String>()
        for (i in 0 until array.length()) {
            val tag = array.optJSONObject(i)?.optString("tag_name").orEmpty()
            if (tag.isNotBlank()) out.add(tag)
        }
        if (out.isEmpty()) throw IllegalStateException("Cleanroom 版本列表为空")
        return out
    }

    private fun get(url: String): String {
        val connection = NetworkSettings.connection(URL(url))
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return text
        } finally {
            connection.disconnect()
        }
    }
}
