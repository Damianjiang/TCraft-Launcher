package top.tcraft.launcher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.UUID

data class AuthCharacter(
    val name: String,
    val uuid: String
)

data class AuthSession(
    val server: String,
    val accessToken: String,
    val clientToken: String,
    val selected: AuthCharacter?,
    val available: List<AuthCharacter> = emptyList()
)

object AuthService {
    suspend fun yggdrasil(server: String, username: String, password: String): AuthSession {
        val root = locate(server)
        return authenticate(root, username, password)
    }

    suspend fun nide(serverCode: String, username: String, password: String): AuthSession {
        return authenticate(nideRoot(serverCode), username, password)
    }

    suspend fun select(session: AuthSession, character: AuthCharacter): AuthSession {
        val body = JSONObject()
            .put("accessToken", session.accessToken)
            .put("clientToken", session.clientToken)
            .put("requestUser", true)
            .put(
                "selectedProfile",
                JSONObject().put("id", compact(character.uuid)).put("name", character.name)
            )
        val response = postJson("${session.server}authserver/refresh", body.toString())
        return parseSession(session.server, response, session.clientToken, character)
    }

    suspend fun locate(raw: String): String = withContext(Dispatchers.IO) {
        var url = apiRoot(raw)
        var current = url
        repeat(6) {
            val response = get(current)
            if (response.code in 300..399) {
                val location = response.headers.firstOrNull { it.first.equals("location", true) }?.second.orEmpty()
                if (location.isNotBlank()) {
                    current = URI(current).resolve(location).toString()
                    return@repeat
                }
            }
            val moved = response.headers.firstOrNull {
                it.first.equals("x-authlib-injector-api-location", true)
            }?.second.orEmpty()
            if (moved.isNotBlank()) {
                current = URI(current).resolve(moved).toString()
                return@repeat
            }
            val json = runCatching { JSONObject(response.body) }.getOrNull()
            val valid = json != null && (
                json.has("meta") || json.has("skinDomains") || json.has("signaturePublickey")
                )
            if (!valid && response.code !in 200..299 &&
                current.trimEnd('/').endsWith("/api/yggdrasil", true)
            ) {
                return@withContext canonical(current)
            }
            if (!valid) throw IllegalStateException("这不是有效的 Yggdrasil API 地址：$current")
            return@withContext canonical(current)
        }
        throw IllegalStateException("认证服务器重定向次数过多")
    }

    private fun apiRoot(raw: String): String {
        var value = raw.trim()
        if (value.isBlank()) throw IllegalArgumentException("认证服务器不能为空")
        if (!value.startsWith("http://") && !value.startsWith("https://")) value = "https://$value"
        value = value.trimEnd('/')
        for (suffix in listOf("/authserver/authenticate", "/authserver/refresh", "/authserver", "/authenticate")) {
            if (value.endsWith(suffix, true)) {
                value = value.dropLast(suffix.length).trimEnd('/')
                break
            }
        }
        val uri = runCatching { URI(value) }.getOrNull()
        val host = uri?.host?.lowercase(Locale.ROOT)
        if (host != null && (host == "littleskin.cn" || host.endsWith(".littleskin.cn"))) {
            val path = uri.path.orEmpty().trimEnd('/')
            if (!path.endsWith("/api/yggdrasil", true)) {
                val port = if (uri.port > 0) ":${uri.port}" else ""
                val scheme = uri.scheme ?: "https"
                value = "$scheme://${uri.host}$port/api/yggdrasil"
            }
        }
        return if (value.endsWith("/")) value else "$value/"
    }

    private fun canonical(raw: String): String {
        val value = raw.trim().trimEnd('/')
        return if (value.endsWith("/")) value else "$value/"
    }

    private fun nideRoot(raw: String): String = "https://auth.mc-user.com:233/${nideCode(raw)}/"

    fun nideCode(raw: String): String {
        var value = raw.trim()
        if (value.isBlank()) throw IllegalArgumentException("服务器码不能为空")
        if (value.contains("://")) {
            val path = runCatching { URI(value).path.orEmpty() }.getOrDefault("")
            value = path.split('/').firstOrNull { it.isNotBlank() && !it.equals("authserver", true) }.orEmpty()
        }
        value = value.trim('/').substringBefore('/').substringBefore('?')
        value = value.replace(Regex("[^A-Za-z0-9._-]"), "")
        if (value.isBlank()) throw IllegalArgumentException("服务器码格式不正确")
        return value
    }

    fun apiRoot(account: top.tcraft.launcher.model.AccountItem): String {
        if (account.userType == "nide") return nideRoot(account.server)
        val value = account.server.trim()
        if (value.isBlank()) throw IllegalStateException("缺少认证服务器地址，请重新登录")
        return apiRoot(value)
    }

    private suspend fun authenticate(server: String, username: String, password: String): AuthSession =
        withContext(Dispatchers.IO) {
            val clientToken = UUID.randomUUID().toString().replace("-", "")
            val body = JSONObject()
                .put("agent", JSONObject().put("name", "Minecraft").put("version", 1))
                .put("username", username.trim())
                .put("password", password)
                .put("clientToken", clientToken)
                .put("requestUser", true)
            val response = postJson("${server}authserver/authenticate", body.toString())
            var session = parseSession(server, response, clientToken, null)
            if (session.selected == null && session.available.size == 1) {
                session = select(session, session.available.first())
            }
            if (session.selected == null && session.available.isEmpty()) {
                throw IllegalStateException("该账户没有可用的 Minecraft 角色")
            }
            session
        }

    private fun parseSession(
        server: String,
        response: JSONObject,
        fallbackClientToken: String,
        requested: AuthCharacter?
    ): AuthSession {
        val accessToken = response.optString("accessToken")
        if (accessToken.isBlank()) throw IllegalStateException("认证服务器没有返回 accessToken")
        val clientToken = response.optString("clientToken", fallbackClientToken)
        val selectedNode = response.optJSONObject("selectedProfile")
        var selected = selectedNode?.let { character(it) }
        val available = ArrayList<AuthCharacter>()
        val array: JSONArray? = response.optJSONArray("availableProfiles")
        if (array != null) {
            for (i in 0 until array.length()) {
                val node = array.optJSONObject(i) ?: continue
                val item = character(node) ?: continue
                available.add(item)
            }
        }
        if (selected == null && requested != null) selected = requested
        if (selected == null && available.size == 1) selected = available.first()
        return AuthSession(
            server = canonical(server),
            accessToken = accessToken,
            clientToken = clientToken,
            selected = selected,
            available = available
        )
    }

    private fun character(json: JSONObject): AuthCharacter? {
        val name = json.optString("name")
        val uuid = json.optString("id")
        if (name.isBlank() || uuid.isBlank()) return null
        return AuthCharacter(name, uuid)
    }

    suspend fun refresh(account: top.tcraft.launcher.model.AccountItem): AuthSession? =
        withContext(Dispatchers.IO) {
            if (account.accessToken.isBlank()) return@withContext null
            val server = apiRoot(account)
            val clientToken = account.clientToken.ifBlank {
                UUID.randomUUID().toString().replace("-", "")
            }
            val body = JSONObject()
                .put("accessToken", account.accessToken)
                .put("clientToken", clientToken)
                .put("requestUser", true)
            if (account.uuid.isNotBlank() && account.name.isNotBlank()) {
                body.put(
                    "selectedProfile",
                    JSONObject().put("id", compact(account.uuid)).put("name", account.name)
                )
            }
            val result = runCatching {
                val response = postJson("${server}authserver/refresh", body.toString())
                parseSession(
                    server,
                    response,
                    clientToken,
                    account.name.takeIf { it.isNotBlank() }?.let {
                        AuthCharacter(it, account.uuid)
                    }
                )
            }
            result.onFailure { AppLog.log("AuthService", "refresh failed: ${it.message}") }
            result.getOrNull()
        }

    suspend fun refreshAccount(account: top.tcraft.launcher.model.AccountItem): top.tcraft.launcher.model.AccountItem =
        withContext(Dispatchers.IO) {
            if (account.userType == "microsoft") {
                val clientId = MicrosoftAuth.DEFAULT_CLIENT_ID
                if (account.refreshToken.isBlank()) throw IllegalStateException("登录已过期，请重新添加微软账户")
                return@withContext MicrosoftAuth.refresh(clientId, account.refreshToken)
                    .copy(skin = account.skin)
            }
            val refreshed = refresh(account) ?: throw IllegalStateException("刷新失败，请重新登录")
            val selected = refreshed.selected
            account.copy(
                name = selected?.name?.takeIf { it.isNotBlank() } ?: account.name,
                uuid = selected?.uuid?.takeIf { it.isNotBlank() } ?: account.uuid,
                accessToken = refreshed.accessToken,
                clientToken = refreshed.clientToken,
                online = true,
                skin = account.skin
            )
        }

    fun compact(uuid: String): String = uuid.replace("-", "").lowercase(Locale.ROOT)

    private data class Reply(
        val code: Int,
        val body: String,
        val headers: List<Pair<String, String>>
    )

    private fun get(url: String): Reply {
        val connection = NetworkSettings.connection(URL(url)).apply {
            requestMethod = "GET"
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = connection.responseCode
            val stream: InputStream? = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val headers = connection.headerFields.entries
                .flatMap { entry ->
                    val key = entry.key ?: return@flatMap emptyList<Pair<String, String>>()
                    entry.value.orEmpty().map { key to it }
                }
            return Reply(code, body, headers)
        } finally {
            connection.disconnect()
        }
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
            val stream: InputStream? = if (code in 200..299) connection.inputStream else connection.errorStream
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
