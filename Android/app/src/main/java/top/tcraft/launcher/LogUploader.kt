package top.tcraft.launcher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.net.URLEncoder

object LogUploader {
    private const val ENDPOINT = "https://api.mclo.gs/1/log"

    suspend fun upload(file: File): String = withContext(Dispatchers.IO) {
        val text = buildString {
            file.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.take(20000).forEach { appendLine(it) }
            }
        }
        val payload = "content=" + URLEncoder.encode(sanitize(text), "UTF-8")
        val connection = NetworkSettings.connection(URL(ENDPOINT)).apply {
            requestMethod = "POST"
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("User-Agent", "TCL-Launcher-Android")
        }
        try {
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val body = (if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                .orEmpty()
            val json = runCatching { JSONObject(body) }.getOrNull()
            if (json?.optBoolean("success") == true) {
                json.optString("url").ifBlank { throw IllegalStateException("上传成功但没有返回地址") }
            } else {
                throw IllegalStateException(json?.optString("error").orEmpty().ifBlank { "上传失败（HTTP ${connection.responseCode}）" })
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun sanitize(text: String): String {
        var result = text
        result = result.replace(Regex("(?i)(accessToken\\s*[:=]\\s*)\\S+"), "$1<hidden>")
        result = result.replace(Regex("(?i)(refreshToken\\s*[:=]\\s*)\\S+"), "$1<hidden>")
        result = result.replace(Regex("(?i)(clientToken\\s*[:=]\\s*)\\S+"), "$1<hidden>")
        result = result.replace(Regex("(?i)(--accessToken\\s+)\\S+"), "$1<hidden>")
        result = result.replace(Regex("(?i)(sessionId\\s*[:=]\\s*)\\S+"), "$1<hidden>")
        result = result.replace(Regex("(?i)(Authorization\\s*[:=]\\s*Bearer\\s+)\\S+"), "$1<hidden>")
        result = result.replace(Regex("XBL3\\.0\\s*x=[^\\s;]*;\\S+"), "XBL3.0 x=<hidden>")
        result = result.replace(Regex("eyJ[A-Za-z0-9_.-]{10,}"), "<jwt>")
        result = result.replace(Regex("/data/user/\\d+/[^\\s:]+"), "<app-data>")
        result = result.replace(Regex("/storage/emulated/\\d+/[^\\s:]+"), "<storage>")
        result = result.replace(Regex("(?i)[A-Z]:\\\\Users\\\\[^\\\\\\s]+"), "<user>")
        result = result.replace(Regex("/Users/[^/\\s]+"), "<user>")
        return result
    }
}
