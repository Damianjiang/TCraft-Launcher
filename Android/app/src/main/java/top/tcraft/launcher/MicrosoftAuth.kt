package top.tcraft.launcher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import top.tcraft.launcher.model.AccountItem
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

data class DeviceCodeInfo(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val interval: Int,
    val expiresIn: Int
)

object MicrosoftAuth {
    const val DEFAULT_CLIENT_ID = "00000000402b5328"
    private const val SCOPE = "XboxLive.signin offline_access"
    private const val LEGACY_SCOPE = "service::user.auth.xboxlive.com::MBI_SSL"
    private const val V2_DEVICE_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"
    private const val V2_TOKEN_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token"
    private const val LEGACY_DEVICE_URL = "https://login.live.com/oauth20_connect.srf"
    private const val LEGACY_TOKEN_URL = "https://login.live.com/oauth20_token.srf"

    private fun clientId(value: String): String = value.ifBlank { DEFAULT_CLIENT_ID }
    private fun legacy(value: String): Boolean = !clientId(value).contains("-")

    suspend fun start(clientId: String): DeviceCodeInfo = withContext(Dispatchers.IO) {
        val id = clientId(clientId)
        val isLegacy = legacy(id)
        val body = if (isLegacy) {
            "client_id=${enc(id)}&scope=${enc(LEGACY_SCOPE)}&response_type=device_code"
        } else {
            "client_id=${enc(id)}&scope=${enc(SCOPE)}"
        }
        val json = JSONObject(post(if (isLegacy) LEGACY_DEVICE_URL else V2_DEVICE_URL, body))
        val deviceCode = json.optString("device_code")
        if (deviceCode.isBlank()) throw IllegalStateException(json.optString("error_description", "设备码获取失败"))
        DeviceCodeInfo(
            deviceCode = deviceCode,
            userCode = json.optString("user_code"),
            verificationUri = json.optString("verification_uri", "https://www.microsoft.com/link"),
            interval = json.optInt("interval", 5).coerceIn(2, 30),
            expiresIn = json.optInt("expires_in", 900)
        )
    }

    suspend fun poll(clientId: String, info: DeviceCodeInfo, onStatus: (String) -> Unit): AccountItem =
        withContext(Dispatchers.IO) {
            val id = clientId(clientId)
            val isLegacy = legacy(id)
            val deadline = System.currentTimeMillis() + info.expiresIn * 1000L
            var token = ""
            var refresh = ""
            while (System.currentTimeMillis() < deadline) {
                delay(info.interval * 1000L)
                onStatus("等待微软授权…")
                val body = if (isLegacy) {
                    "client_id=${enc(id)}&device_code=${enc(info.deviceCode)}&grant_type=device_code"
                } else {
                    "grant_type=urn:ietf:params:oauth:grant-type:device_code" +
                        "&client_id=${enc(id)}&device_code=${enc(info.deviceCode)}"
                }
                val json = runCatching { JSONObject(post(if (isLegacy) LEGACY_TOKEN_URL else V2_TOKEN_URL, body)) }
                    .getOrNull() ?: continue
                val error = json.optString("error")
                if (error == "authorization_pending") continue
                if (error == "slow_down") {
                    delay(5000)
                    continue
                }
                if (error.isNotBlank()) throw IllegalStateException(json.optString("error_description", error))
                token = json.optString("access_token")
                refresh = json.optString("refresh_token")
                if (token.isNotBlank()) break
            }
            if (token.isBlank()) throw IllegalStateException("授权超时，请重新获取设备码")
            onStatus("正在验证 Xbox 账户…")
            loginWithXbox(token, refresh, isLegacy)
        }

    fun refresh(clientId: String, refreshToken: String): AccountItem {
        val id = clientId(clientId)
        val isLegacy = legacy(id)
        val scope = if (isLegacy) LEGACY_SCOPE else SCOPE
        val body = "grant_type=refresh_token&client_id=${enc(id)}&refresh_token=${enc(refreshToken)}&scope=${enc(scope)}"
        val json = JSONObject(post(if (isLegacy) LEGACY_TOKEN_URL else V2_TOKEN_URL, body))
        val token = json.optString("access_token")
        if (token.isBlank()) throw IllegalStateException(json.optString("error_description", "刷新失败"))
        return loginWithXbox(token, json.optString("refresh_token", refreshToken), isLegacy)
    }

    private fun loginWithXbox(token: String, refreshToken: String = "", legacy: Boolean = false): AccountItem {
        val xblBody = JSONObject().apply {
            put("Properties", JSONObject().apply {
                put("AuthMethod", "RPS")
                put("SiteName", "user.auth.xboxlive.com")
                put("RpsTicket", if (legacy) token else "d=$token")
            })
            put("RelyingParty", "http://auth.xboxlive.com")
            put("TokenType", "JWT")
        }
        val xbl = JSONObject(postJson("https://user.auth.xboxlive.com/user/authenticate", xblBody.toString()))
        val xblToken = xbl.optString("Token")
        val userHash = xbl.optJSONObject("DisplayClaims")
            ?.optJSONArray("xui")?.optJSONObject(0)?.optString("uhs").orEmpty()
        if (xblToken.isBlank() || userHash.isBlank()) throw IllegalStateException("Xbox Live 验证失败")

        val xstsBody = JSONObject().apply {
            put("Properties", JSONObject().apply {
                put("SandboxId", "RETAIL")
                put("UserTokens", org.json.JSONArray().put(xblToken))
            })
            put("RelyingParty", "rp://api.minecraftservices.com/")
            put("TokenType", "JWT")
        }
        val xsts = JSONObject(postJson("https://xsts.auth.xboxlive.com/xsts/authorize", xstsBody.toString()))
        val xstsToken = xsts.optString("Token")
        val xuid = xsts.optJSONObject("DisplayClaims")
            ?.optJSONArray("xui")?.optJSONObject(0)?.optString("xid").orEmpty()
        if (xstsToken.isBlank()) {
            val xerr = xsts.optString("XErr")
            throw IllegalStateException(
                when (xerr) {
                    "2148916233" -> "该微软账户没有 Xbox 档案，请先在 Xbox 官网创建"
                    "2148916235" -> "该账户所在地区不支持 Xbox Live"
                    "2148916236", "2148916237" -> "该账户需要完成年龄验证"
                    "2148916238" -> "该账户是未成年人账户，需要加入家庭组"
                    else -> "XSTS 验证失败（$xerr）"
                }
            )
        }

        val mcBody = JSONObject().put("identityToken", "XBL3.0 x=$userHash;$xstsToken")
        val mc = JSONObject(postJson("https://api.minecraftservices.com/authentication/login_with_xbox", mcBody.toString()))
        val mcToken = mc.optString("access_token")
        if (mcToken.isBlank()) throw IllegalStateException("Minecraft 验证失败")
        val profile = JSONObject(get("https://api.minecraftservices.com/minecraft/profile", mcToken))
        val name = profile.optString("name")
        val uuid = profile.optString("id")
        if (name.isBlank() || uuid.isBlank()) throw IllegalStateException("该账户没有 Minecraft Java 版")
        return AccountItem(
            name = name,
            loginType = "微软正版",
            online = true,
            userType = "microsoft",
            uuid = uuid,
            accessToken = mcToken,
            clientToken = UUID.randomUUID().toString(),
            refreshToken = refreshToken,
            xuid = xuid
        )
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    suspend fun uploadSkin(token: String, png: ByteArray, slim: Boolean): String = withContext(Dispatchers.IO) {
        val boundary = "----TCraftSkin${System.currentTimeMillis()}"
        val variant = if (slim) "slim" else "classic"
        val connection = NetworkSettings.connection(URL("https://api.minecraftservices.com/minecraft/profile/skins")).apply {
            requestMethod = "POST"
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            doOutput = true
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            connection.outputStream.use { output ->
                fun text(value: String) = output.write(value.toByteArray(Charsets.UTF_8))
                text("--$boundary\r\n")
                text("Content-Disposition: form-data; name=\"variant\"\r\n\r\n$variant\r\n")
                text("--$boundary\r\n")
                text("Content-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\n")
                text("Content-Type: image/png\r\n\r\n")
                output.write(png)
                text("\r\n--$boundary--\r\n")
            }
            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code ${body.take(120)}")
            body
        } finally {
            connection.disconnect()
        }
    }

    private fun post(url: String, body: String): String = request(url, body, "application/x-www-form-urlencoded")
    private fun postJson(url: String, body: String): String = request(url, body, "application/json")

    private fun request(url: String, body: String, contentType: String): String {
        val connection = NetworkSettings.connection(URL(url)).apply {
            requestMethod = "POST"
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            doOutput = true
            setRequestProperty("Content-Type", contentType)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (connection.responseCode !in 200..299 && text.isBlank()) {
                throw IllegalStateException("HTTP ${connection.responseCode}")
            }
            return text
        } finally {
            connection.disconnect()
        }
    }

    private fun get(url: String, token: String): String {
        val connection = NetworkSettings.connection(URL(url)).apply {
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code ${text.take(160)}")
            return text
        } finally {
            connection.disconnect()
        }
    }
}

