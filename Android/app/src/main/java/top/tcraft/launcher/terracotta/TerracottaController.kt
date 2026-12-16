package top.tcraft.launcher.terracotta

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.LinkStore

data class TerracottaSnapshot(
    val index: Int = -1,
    val state: String = "waiting",
    val room: String = "",
    val url: String = "",
    val profiles: Int = 0,
    val errorType: Int = -1
) {
    val isWaiting: Boolean get() = state == "waiting"
    val isHostReady: Boolean get() = state == "host-ok" && room.isNotBlank()
    val isGuestReady: Boolean get() = state == "guest-ok"
    val isError: Boolean get() = state == "exception"

    val label: String
        get() = when (state) {
            "waiting" -> "等待创建或加入房间"
            "host-scanning" -> "正在扫描局域网游戏"
            "host-starting" -> "正在创建联机房间"
            "host-ok" -> "房间已创建，等待好友加入"
            "guest-connecting" -> "正在连接房主"
            "guest-starting" -> "正在建立虚拟局域网"
            "guest-ok" -> "已连接房主"
            "exception" -> errorLabel(errorType)
            else -> "未知状态"
        }

    fun errorLabel(type: Int): String = when (type) {
        0 -> "无法加入房间：房间已关闭或网络不稳定"
        1 -> "房间连接已断开：房间已关闭或网络不稳定"
        2 -> "加入房间失败：联机核心异常退出，请反馈给开发者"
        3 -> "创建房间失败：联机核心异常退出，请反馈给开发者"
        4 -> "房间已关闭：你退出了游戏世界，房间自动关闭"
        5 -> "协议不受支持：房主返回了无效响应，请反馈给开发者"
        else -> "联机发生未知错误"
    }
}

object TerracottaController {
    const val REQUEST_VPN = 0x7C10

    var snapshot by mutableStateOf(TerracottaSnapshot())
        private set
    var initialized by mutableStateOf(false)
        private set
    var vpnPending by mutableStateOf(false)
        private set
    var lastError by mutableStateOf<String?>(null)
        private set
    var metadata by mutableStateOf("")
        private set

    private var appContext: Context? = null
    private var pendingAction: (() -> Unit)? = null
    private var guestCode: String = ""
    private var pollJob: Job? = null
    private var nodesJob: Job? = null
    @Volatile
    private var publicNodes: List<String> = emptyList()
    private val defaultPeers = listOf(
        "https://etnode.zkitefly.eu.org/node1",
        "tcp://225284.xyz:11010",
        "tcp://et1.fuis.top:11010"
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile
    private var session: Int = 0

    fun ensure(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val app = context.applicationContext
            appContext = app
            runCatching {
                val info = TerracottaAndroidAPI.initialize(app) { onNativeVpnRequest() }
                metadata = "Terracotta ${info.terracottaVersion} · EasyTier ${info.easyTierVersion}"
                initialized = true
                lastError = null
                startPolling()
                nodesJob = scope.launch { publicNodes = fetchPublicNodes() }
            }.onFailure {
                lastError = it.message ?: "Terracotta 初始化失败"
                initialized = false
            }
        }
    }

    fun beginHost(activity: Activity, player: String) {
        ensure(activity)
        if (!initialized) return
        lastError = null
        LinkStore.prepare(true)
        requestOrRun(activity) {
            scope.launch {
                runCatching {
                    TerracottaAndroidAPI.setWaiting()
                    TerracottaAndroidAPI.setScanning(null, player, extraNodes())
                }.onFailure {
                    mainHandler.post {
                        lastError = it.message ?: "创建房间失败"
                        LinkStore.leave()
                    }
                }
            }
        }
    }

    fun beginGuest(activity: Activity, code: String, player: String): Boolean {
        ensure(activity)
        if (!initialized) return false
        val clean = code.trim().uppercase()
        val valid = runCatching { TerracottaAndroidAPI.parseRoomCode(clean) != null }.getOrDefault(false)
        if (!valid) {
            lastError = "联机码无效或格式不受支持"
            return false
        }
        guestCode = clean
        lastError = null
        LinkStore.prepare(false)
        requestOrRun(activity) {
            scope.launch {
                runCatching {
                    TerracottaAndroidAPI.setWaiting()
                    val accepted = TerracottaAndroidAPI.setGuesting(clean, player, extraNodes())
                    if (!accepted) {
                        mainHandler.post {
                            lastError = "联机码校验失败"
                            LinkStore.leave()
                        }
                    }
                }.onFailure {
                    mainHandler.post { lastError = it.message ?: "加入房间失败" }
                }
            }
        }
        return true
    }

    private fun extraNodes(): List<String> {
        return when (LauncherPrefs.settingInt("LinkPeer", 0)) {
            in 1..3 -> listOf(defaultPeers[LauncherPrefs.settingInt("LinkPeer", 0) - 1])
            4 -> LauncherPrefs.settingString("LinkCustomPeer")
                .split(',', '，')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            else -> publicNodes.ifEmpty { defaultPeers }
        }
    }

    private fun fetchPublicNodes(): List<String> {
        // Align with the desktop EasyTier.node source: the same official uptime node list,
        // keeping only active + approved nodes tagged both “国内” and “MC中继”,
        // ordered by load (non-relay first, then relays).
        return runCatching {
            val connection = (java.net.URL("https://uptime.easytier.cn/api/nodes?page=1&per_page=1000").openConnection()
                    as java.net.HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "TCraft-Launcher-Android/${top.tcraft.launcher.BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (connection.responseCode !in 200..299) return@runCatching emptyList()
                val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val items = JSONObject(text).optJSONObject("data")?.optJSONArray("items")
                    ?: return@runCatching emptyList()
                val random = java.util.concurrent.ThreadLocalRandom.current()
                val found = mutableListOf<Triple<String, Boolean, Double>>() // address, allowRelay, load
                for (i in 0 until items.length()) {
                    val m = items.optJSONObject(i) ?: continue
                    if (!m.optBoolean("is_active", false) || !m.optBoolean("is_approved", false)) continue
                    val address = m.optString("address", "").trim()
                    if (address.isEmpty()) continue
                    val usage = m.optDouble("usage_percentage", 0.0)
                    if (usage <= 0.0 && random.nextInt(100) != 0) continue
                    val tags = m.optJSONArray("tags")
                    val tagText = if (tags != null) {
                        val parts = mutableListOf<String>()
                        for (j in 0 until tags.length()) {
                            val one = tags.opt(j)?.toString()
                            if (!one.isNullOrEmpty()) parts.add(one)
                        }
                        parts.joinToString(" ")
                    } else ""
                    if (!tagText.contains("国内") || !tagText.contains("MC中继")) continue
                    val load = usage * (110.0 - m.optDouble("health_percentage_24h", 0.0))
                    found.add(Triple(address, m.optBoolean("allow_relay", false), load))
                }
                found.sortBy { it.third }
                val out = mutableListOf<String>()
                for (c in found) if (!c.second && c.first !in out) out.add(c.first)
                for (c in found) if (c.second && c.first !in out) out.add(c.first)
                out
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    fun stop(context: Context) {
        session++
        pendingAction = null
        vpnPending = false
        pollJob?.cancel()
        pollJob = null
        scope.launch {
            rejectPendingRequest()
            runCatching { TerracottaAndroidAPI.setWaiting() }
        }
        val stop = Intent(context, TerracottaVpnService::class.java).setAction(TerracottaVpnService.ACTION_STOP)
        runCatching { ContextCompat.startForegroundService(context, stop) }
        mainHandler.post {
            guestCode = ""
            LinkStore.leave()
            snapshot = TerracottaSnapshot()
            lastError = null
        }
        startPolling()
    }

    fun onVpnResult(granted: Boolean) {
        vpnPending = false
        val action = pendingAction
        pendingAction = null
        if (!granted) {
            scope.launch {
                rejectPendingRequest()
                runCatching { TerracottaAndroidAPI.setWaiting() }
            }
            val stop = Intent(appContext, TerracottaVpnService::class.java)
                .setAction(TerracottaVpnService.ACTION_STOP)
            runCatching { appContext?.let { ContextCompat.startForegroundService(it, stop) } }
            mainHandler.post {
                lastError = "未授予 VPN 权限，无法建立联机隧道"
                LinkStore.leave()
                snapshot = TerracottaSnapshot()
            }
            return
        }
        mainHandler.post {
            runCatching { action?.invoke() }.onFailure {
                lastError = it.message ?: "联机启动失败"
            }
        }
    }

    fun onVpnRevoked() {
        session++
        pendingAction = null
        vpnPending = false
        scope.launch {
            rejectPendingRequest()
            runCatching { TerracottaAndroidAPI.setWaiting() }
        }
        mainHandler.post {
            guestCode = ""
            LinkStore.leave()
            snapshot = TerracottaSnapshot()
            lastError = "系统已断开 VPN 连接"
        }
    }

    fun clearPending() {
        pendingAction = null
        vpnPending = false
    }

    private fun requestOrRun(activity: Activity, action: () -> Unit) {
        val intent = VpnService.prepare(activity)
        if (intent != null) {
            pendingAction = action
            vpnPending = true
            activity.startActivityForResult(intent, REQUEST_VPN)
        } else {
            vpnPending = false
            action()
        }
    }

    private fun onNativeVpnRequest() {
        vpnPending = true
        val context = appContext ?: return
        if (VpnService.prepare(context) == null) {
            startVpnService(context)
        }
    }

    private fun startVpnService(context: Context) {
        val intent = Intent(context, TerracottaVpnService::class.java)
            .setAction(TerracottaVpnService.ACTION_START)
        runCatching { ContextCompat.startForegroundService(context, intent) }
    }

    // Close a pending native VPN request so the callback thread does not spin until the 30s timeout.
    private fun rejectPendingRequest() {
        runCatching {
            TerracottaAndroidAPI.getPendingVpnServiceRequest().reject()
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        val currentSession = session
        pollJob = scope.launch {
            while (isActive) {
                if (!initialized) {
                    delay(500)
                    continue
                }
                runCatching { TerracottaAndroidAPI.getState() }
                    .onSuccess { raw ->
                        if (session != currentSession) return@launch
                        val parsed = parse(raw)
                        if (parsed.index > snapshot.index) {
                            mainHandler.post {
                                if (session == currentSession) apply(parsed)
                            }
                        }
                    }
                    .onFailure { mainHandler.post { lastError = it.message ?: "读取联机状态失败" } }
                delay(500)
            }
        }
    }

    private fun parse(raw: String): TerracottaSnapshot {
        val json = JSONObject(raw)
        return TerracottaSnapshot(
            index = json.optInt("index", -1),
            state = json.optString("state", "waiting"),
            room = json.optString("room"),
            url = json.optString("url"),
            profiles = json.optJSONArray("profiles")?.length() ?: 0,
            errorType = json.optInt("type", -1)
        )
    }

    private fun apply(next: TerracottaSnapshot) {
        snapshot = next
        if (next.isError) {
            lastError = next.errorLabel(next.errorType)
            LinkStore.leave()
        }
        when {
            next.isHostReady -> {
                LinkStore.updateRoom(next.room, true, next.profiles.coerceAtLeast(1))
                lastError = null
            }
            next.isGuestReady -> {
                LinkStore.updateRoom(guestCode, false, next.profiles.coerceAtLeast(1))
                lastError = null
            }
            next.state == "host-scanning" || next.state == "host-starting" ||
                next.state == "guest-connecting" || next.state == "guest-starting" -> {
                LinkStore.updateStatus(next.label)
            }
            next.isWaiting -> {
                LinkStore.updateStatus("等待连接")
            }
        }
        if (TerracottaVpnService.running) {
            val service = Intent(appContext, TerracottaVpnService::class.java)
                .setAction(TerracottaVpnService.ACTION_UPDATE)
                .putExtra(TerracottaVpnService.EXTRA_STATE, next.label)
            runCatching { appContext?.startService(service) }
        }
    }
}
