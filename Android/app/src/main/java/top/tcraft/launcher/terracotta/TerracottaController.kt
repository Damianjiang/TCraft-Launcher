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
import kotlinx.coroutines.withTimeoutOrNull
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

    fun reportError(message: String) {
        lastError = message
        LinkStore.setError(message)
    }

    private fun setError(message: String?) {
        if (lastError != message) lastError = message
        LinkStore.setError(message)
    }
    var metadata by mutableStateOf("")
        private set

    private var appContext: Context? = null
    private var pendingAction: (() -> Unit)? = null
    private var guestCode: String = ""
    private var pollJob: Job? = null
    private var nodesJob: Job? = null
    @Volatile
    private var publicNodes: List<NodeEntry> = emptyList()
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
            // The core lives in :game; initialize the disk-backed UI mirror in
            // that same process so state changes reach the launcher process.
            LinkStore.init(app)
            runCatching {
                val info = TerracottaAndroidAPI.initialize(app) { onNativeVpnRequest() }
                metadata = "Terracotta ${info.terracottaVersion} · EasyTier ${info.easyTierVersion}"
                initialized = true
                setError(null)
                startPolling()
                nodesJob = scope.launch { publicNodes = fetchPublicNodes() }
            }.onFailure {
                setError(it.message ?: "Terracotta 初始化失败")
                initialized = false
            }
        }
    }

    fun beginHost(activity: Activity, player: String): Boolean {
        ensure(activity)
        if (!initialized) return false
        setError(null)
        startPolling(true)
        LinkStore.prepare(true)
        requestOrRun(activity) {
            scope.launch {
                runCatching {
                    awaitNodes()
                    TerracottaAndroidAPI.setWaiting()
                    TerracottaAndroidAPI.setScanning(null, player, extraNodes())
                }.onFailure {
                    mainHandler.post {
                        setError(it.message ?: "创建房间失败")
                        LinkStore.leave()
                    }
                }
            }
        }
        return true
    }

    fun beginGuest(activity: Activity, code: String, player: String): Boolean {
        ensure(activity)
        if (!initialized) return false
        val clean = code.trim().uppercase()
        val valid = runCatching { TerracottaAndroidAPI.parseRoomCode(clean) != null }.getOrDefault(false)
        if (!valid) {
            setError("联机码无效或格式不受支持")
            return false
        }
        guestCode = clean
        setError(null)
        startPolling(true)
        LinkStore.prepare(false)
        requestOrRun(activity) {
            scope.launch {
                runCatching {
                    awaitNodes()
                    TerracottaAndroidAPI.setWaiting()
                    val accepted = TerracottaAndroidAPI.setGuesting(clean, player, extraNodes())
                    if (!accepted) {
                        mainHandler.post {
                            setError("联机码校验失败")
                            LinkStore.leave()
                        }
                    }
                }.onFailure {
                    mainHandler.post { setError(it.message ?: "加入房间失败") }
                }
            }
        }
        return true
    }

    private data class NodeEntry(val address: String, val allowRelay: Boolean, val load: Double)

    // Desktop PageLink.resolvePeers(): custom override, fixed peer followed by
    // the other built-in fallbacks, discovered non-relay nodes plus a capped
    // number of relay nodes, and finally the built-in peers as fallback.
    private fun extraNodes(): List<String> {
        val peer = LauncherPrefs.settingInt("LinkPeer", 0).coerceIn(0, 4)
        val custom = LauncherPrefs.settingString("LinkCustomPeer").ifBlank {
            LauncherPrefs.settingString("LinkRelay")
        }
        fun splitCustom(): List<String> = custom
            .split(Regex("[,;\\s]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (peer == 4 && custom.isNotBlank()) return splitCustom()
        if (peer in 1..3) {
            val chosen = defaultPeers[peer - 1]
            val out = mutableListOf(chosen)
            for (fallback in defaultPeers) {
                if (fallback != chosen && !out.contains(fallback)) out.add(fallback)
            }
            return out
        }
        if (custom.isNotBlank()) return splitCustom()
        val nodes = publicNodes
        if (nodes.isNotEmpty()) {
            val out = mutableListOf<String>()
            for (n in nodes) if (!n.allowRelay && !out.contains(n.address)) out.add(n.address)
            var relays = LauncherPrefs.settingInt("LinkRelayCount", 2).coerceIn(0, 5)
            for (n in nodes) {
                if (relays <= 0) break
                if (n.allowRelay && !out.contains(n.address)) {
                    out.add(n.address)
                    relays--
                }
            }
            if (out.isNotEmpty()) return out
        }
        return defaultPeers
    }

    // Node discovery runs once at init; host/guest must not start with an
    // empty candidate list just because the HTTP request is still in flight.
    private suspend fun awaitNodes() {
        val job = nodesJob ?: return
        withTimeoutOrNull(6000L) { job.join() }
    }

    private fun fetchPublicNodes(): List<NodeEntry> {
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
                val found = mutableListOf<NodeEntry>()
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
                    found.add(NodeEntry(address, m.optBoolean("allow_relay", false), load))
                }
                found.sortBy { it.load }
                val out = mutableListOf<NodeEntry>()
                for (c in found) if (c !in out) out.add(c)
                out
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    fun stop(context: Context) {
        // The core lives in :game, but LinkPage can request a stop from the
        // main process. Route the command through the VPN service, which runs
        // in :game and can call the native setWaiting()/reject() there.
        val stop = Intent(context, TerracottaVpnService::class.java)
            .setAction(TerracottaVpnService.ACTION_STOP)
        runCatching { ContextCompat.startForegroundService(context, stop) }
        if (!initialized) {
            mainHandler.post {
                LinkStore.leave()
                snapshot = TerracottaSnapshot()
                setError(null)
            }
        }
    }

    // Called by TerracottaVpnService in the :game process only.
    fun onServiceStop() {
        session++
        pendingAction = null
        vpnPending = false
        pollJob?.cancel()
        pollJob = null
        scope.launch {
            rejectPendingRequest()
            runCatching { TerracottaAndroidAPI.setWaiting() }
        }
        mainHandler.post {
            guestCode = ""
            LinkStore.leave()
            snapshot = TerracottaSnapshot()
            setError(null)
        }
        // Only keep polling when this process actually owns a native core;
        // a service-only :game process must not stay alive for an idle loop.
        if (initialized) startPolling()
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
            mainHandler.post {
                LinkStore.leave()
                snapshot = TerracottaSnapshot()
                setError("未授予 VPN 权限，无法建立联机隧道")
            }
            return
        }
        mainHandler.post {
            runCatching { action?.invoke() }.onFailure {
                setError(it.message ?: "联机启动失败")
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
            setError("系统已断开 VPN 连接")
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
        val context = appContext ?: return
        if (VpnService.prepare(context) == null) {
            vpnPending = true
            startVpnService(context)
            return
        }
        // This callback runs on a native thread with no Activity to show the
        // consent dialog. Reject instead of leaving native blocked for 30s;
        // the normal entry (requestOrRun) asks for consent before starting.
        rejectPendingRequest()
        vpnPending = false
        mainHandler.post { setError("当前环境无法申请 VPN 权限") }
    }

    private fun startVpnService(context: Context) {
        val intent = Intent(context, TerracottaVpnService::class.java)
            .setAction(TerracottaVpnService.ACTION_START)
        runCatching { ContextCompat.startForegroundService(context, intent) }
    }

    // Close pending VPN requests so callbacks do not spin.
    private fun rejectPendingRequest() {
        runCatching {
            TerracottaAndroidAPI.getPendingVpnServiceRequest().reject()
        }
    }

    private fun startPolling(fast: Boolean = false) {
        pollJob?.cancel()
        val currentSession = session
        pollJob = scope.launch {
            var idle = !fast
            while (isActive) {
                if (!initialized) {
                    delay(500)
                    continue
                }
                runCatching { TerracottaAndroidAPI.getState() }
                    .onSuccess { raw ->
                        if (session != currentSession) return@launch
                        val parsed = parse(raw)
                        idle = parsed.state == "waiting"
                        if (parsed.index > snapshot.index) {
                            mainHandler.post {
                                if (session == currentSession) apply(parsed)
                            }
                        }
                    }
                    .onFailure {
                        val message = it.message ?: "读取联机状态失败"
                        mainHandler.post { setError(message) }
                    }
                // Idle sessions poll once a second; active rooms stay at 500ms.
                delay(if (idle) 1000L else 500L)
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
            setError(next.errorLabel(next.errorType))
            LinkStore.leave()
        }
        when {
            next.isHostReady -> {
                LinkStore.updateRoom(next.room, true, next.profiles.coerceAtLeast(1))
                setError(null)
            }
            next.isGuestReady -> {
                LinkStore.updateRoom(guestCode, false, next.profiles.coerceAtLeast(1))
                setError(null)
            }
            next.state == "host-scanning" || next.state == "host-starting" ||
                next.state == "guest-connecting" || next.state == "guest-starting" -> {
                LinkStore.updateStatus(next.label)
            }
            next.isWaiting -> {
                LinkStore.updateStatus("等待连接")
            }
        }
        // Mirror the native snapshot for the launcher process; the core and
        // this controller live in :game while LinkPage lives in the main one.
        LinkStore.publishSnapshot(url = next.url, profiles = next.profiles, label = next.label)
        if (TerracottaVpnService.running) {
            val service = Intent(appContext, TerracottaVpnService::class.java)
                .setAction(TerracottaVpnService.ACTION_UPDATE)
                .putExtra(TerracottaVpnService.EXTRA_STATE, next.label)
            runCatching { appContext?.startService(service) }
        }
    }
}
