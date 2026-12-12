package top.tcraft.launcher

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

object NetworkSettings {
    fun timeoutMs(): Int {
        val seconds = LauncherPrefs.settingString("SystemNetworkTimeout", "15")
            .toIntOrNull()?.coerceIn(3, 120) ?: 15
        return seconds * 1000
    }

    private fun proxy(): Proxy? {
        val type = LauncherPrefs.settingInt("SystemHttpProxyType", 1)
        if (type < 2) return null
        val host = LauncherPrefs.settingString("SystemHttpProxyHost").trim()
        if (host.isBlank()) return null
        val port = LauncherPrefs.settingString("SystemHttpProxyPort", "7890")
            .toIntOrNull()?.coerceIn(1, 65535) ?: return null
        return Proxy(
            if (type == 3) Proxy.Type.SOCKS else Proxy.Type.HTTP,
            InetSocketAddress(host, port)
        )
    }

    fun connection(url: URL): HttpURLConnection {
        val connection = (proxy()?.let { url.openConnection(it) } ?: url.openConnection()) as HttpURLConnection
        connection.connectTimeout = timeoutMs()
        connection.readTimeout = timeoutMs()
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        connection.setRequestProperty("Accept-Encoding", "identity")
        val type = LauncherPrefs.settingInt("SystemHttpProxyType", 1)
        val user = LauncherPrefs.settingString("SystemHttpProxyUser")
        val pass = LauncherPrefs.settingString("SystemHttpProxyPass")
        if (type == 2 && user.isNotBlank()) {
            val token = Base64.encodeToString("$user:$pass".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            connection.setRequestProperty("Proxy-Authorization", "Basic $token")
        }
        return connection
    }

    suspend fun testProxy(): Long = withContext(Dispatchers.IO) {
        if (LauncherPrefs.settingInt("SystemHttpProxyType", 1) < 2) {
            throw IllegalStateException("当前没有启用代理")
        }
        if (LauncherPrefs.settingString("SystemHttpProxyHost").isBlank()) {
            throw IllegalStateException("请先填写代理地址")
        }
        val started = System.currentTimeMillis()
        val connection = connection(URL("https://www.gstatic.com/generate_204"))
        try {
            val code = connection.responseCode
            if (code !in 200..399) throw IllegalStateException("HTTP $code")
            System.currentTimeMillis() - started
        } finally {
            connection.disconnect()
        }
    }

    fun gameJvmArgs(): List<String> {
        if (!LauncherPrefs.settingBool("SystemHttpProxyForGame", false)) return emptyList()
        val type = LauncherPrefs.settingInt("SystemHttpProxyType", 1)
        val host = LauncherPrefs.settingString("SystemHttpProxyHost").trim()
        if (type < 2 || host.isBlank()) return emptyList()
        val port = LauncherPrefs.settingString("SystemHttpProxyPort", "7890")
            .toIntOrNull()?.coerceIn(1, 65535) ?: return emptyList()
        val user = LauncherPrefs.settingString("SystemHttpProxyUser")
        val pass = LauncherPrefs.settingString("SystemHttpProxyPass")
        return if (type == 3) {
            buildList {
                add("-DsocksProxyHost=$host")
                add("-DsocksProxyPort=$port")
                if (user.isNotBlank()) {
                    add("-Djava.net.socks.username=$user")
                    add("-Djava.net.socks.password=$pass")
                }
            }
        } else {
            buildList {
                add("-Dhttp.proxyHost=$host")
                add("-Dhttp.proxyPort=$port")
                add("-Dhttps.proxyHost=$host")
                add("-Dhttps.proxyPort=$port")
                if (user.isNotBlank()) {
                    add("-Dhttp.proxyUser=$user")
                    add("-Dhttp.proxyPassword=$pass")
                    add("-Dhttps.proxyUser=$user")
                    add("-Dhttps.proxyPassword=$pass")
                }
            }
        }
    }
}
