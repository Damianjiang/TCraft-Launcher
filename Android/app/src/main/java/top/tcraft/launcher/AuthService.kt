package top.tcraft.launcher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class AuthProfile(
    val name: String,
    val uuid: String,
    val accessToken: String,
    val clientToken: String
)

object AuthService {
    suspend fun yggdrasil(server: String, username: String, password: String): AuthProfile =
        authenticate(normalizeServer(server), username, password)

    suspend fun nide(serverCode: String, username: String, password: String): AuthProfile {
        val code = serverCode.trim()
        if (code.isBlank()) throw IllegalArgumentException("服务器码不能为空")
        return authenticate("https://auth.mc-user.com:233/$code", username, password)
    }

    private fun normalizeServer(raw: String): String {
        var server = raw.trim().trimEnd('/')
        if (server.isBlank()) throw IllegalArgumentException("认证服务器不能为空")
        if (!server.startsWith("http://") && !server.startsWith("https://")) {
            server = "https://$server"
        }
        if (!server.endsWith("/authserver")) server += "/authserver"
        return server
    }

    private suspend fun authenticate(server: String, username: String, password: String): AuthProfile =
        withContext(Dispatchers.IO) {
            val clientToken = UUID.randomUUID().toString().replace("-", "")
            val body = JSONObject()
                .put("agent", JSONObject().put("name", "Minecraft").put("version", 1))
                .put("username", username.trim())
                .put("password", password)
                .put("clientToken", clientToken)
                .put("requestUser", true)
            val response = postJson("$server/authenticate", body.toString())
            val selected = response.optJSONObject("selectedProfile")
                ?: throw IllegalStateException("该账户没有可用的 Minecraft 角色")
            val name = selected.optString("name")
            val id = selected.optString("id")
            val accessToken = response.optString("accessToken")
            if (name.isBlank() || id.isBlank() || accessToken.isBlank()) {
                throw IllegalStateException("认证服务器返回数据不完整")
            }
            AuthProfile(
                name = name,
                uuid = id,
                accessToken = accessToken,
                clientToken = response.optString("clientToken", clientToken)
            )
        }

    suspend fun refresh(account: top.tcraft.launcher.model.AccountItem): AuthProfile? = withContext(Dispatchers.IO) {
        if (account.accessToken.isBlank() || account.clientToken.isBlank()) return@withContext null
        val server = if (account.userType == "nide") {
            "https://auth.mc-user.com:233/${account.server.trim().trimEnd('/')}"
        } else {
            normalizeServer(account.server)
        }
        runCatching {
            val body = JSONObject()
                .put("accessToken", account.accessToken)
                .put("clientToken", account.clientToken)
                .put("requestUser", true)
            val response = postJson("$server/refresh", body.toString())
            val selected = response.optJSONObject("selectedProfile") ?: return@runCatching null
            AuthProfile(
                name = selected.optString("name", account.name),
                uuid = selected.optString("id", account.uuid),
                accessToken = response.optString("accessToken", account.accessToken),
                clientToken = response.optString("clientToken", account.clientToken)
            )
        }.getOrNull()
    }

    suspend fun refreshAccount(account: top.tcraft.launcher.model.AccountItem): top.tcraft.launcher.model.AccountItem =
        withContext(Dispatchers.IO) {
            if (account.userType == "microsoft") {
                val clientId = MicrosoftAuth.DEFAULT_CLIENT_ID
                if (account.refreshToken.isBlank()) throw IllegalStateException("登录已过期，请重新添加微软账户")
                return@withContext MicrosoftAuth.refresh(clientId, account.refreshToken)
            }
            val refreshed = refresh(account) ?: throw IllegalStateException("刷新失败，请重新登录")
            account.copy(
                name = refreshed.name,
                uuid = refreshed.uuid,
                accessToken = refreshed.accessToken,
                clientToken = refreshed.clientToken,
                online = true
            )
        }

    private fun postJson(url: String, body: String): JSONObject {
        val connection = NetworkSettings.connection(URL(url)).apply {
            requestMethod = "POST"
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream: InputStream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = runCatching {
                    val json = JSONObject(text)
                    json.optString("errorMessage").ifBlank { json.optString("error") }
                }.getOrNull()
                throw IllegalStateException(message?.takeIf { it.isNotBlank() } ?: "登录失败（HTTP $code）")
            }
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }
}
