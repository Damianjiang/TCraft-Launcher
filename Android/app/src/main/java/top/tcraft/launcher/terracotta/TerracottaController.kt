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
        0 -> "无法连接房主，请检查联机码"
        1 -> "房主连接被重置"
        2 -> "访客端 EasyTier 异常退出"
        3 -> "房主端 EasyTier 异常退出"
        4 -> "联机服务器连接被重置"
        5 -> "联机码格式不受支持"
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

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
            }.onFailure {
                lastError = it.message ?: "Terracotta 初始化失败"
                initialized = false
            }
        }
    }

    fun beginHost(activity: Activity, player: String) {
        ensure(activity)
        if (!initialized) return
        requestOrRun(activity) {
            runCatching {
                TerracottaAndroidAPI.setWaiting()
                LinkStore.prepare(true)
                TerracottaAndroidAPI.setScanning(null, player, extraNodes())
            }.onFailure { lastError = it.message ?: "创建房间失败" }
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
        requestOrRun(activity) {
            runCatching {
                TerracottaAndroidAPI.setWaiting()
                LinkStore.prepare(false)
                LinkStore.updateRoom(clean, false, 1)
                val accepted = TerracottaAndroidAPI.setGuesting(clean, player, extraNodes())
                if (!accepted) {
                    lastError = "联机码校验失败"
                    LinkStore.leave()
                }
            }.onFailure { lastError = it.message ?: "加入房间失败" }
        }
        return true
    }

    private fun extraNodes(): List<String> {
        val fixed = listOf(
            "https://etnode.zkitefly.eu.org/node1",
            "tcp://225284.xyz:11010",
            "tcp://et1.fuis.top:11010"
        )
        return when (LauncherPrefs.settingInt("LinkPeer", 0)) {
            in 1..3 -> listOf(fixed[LauncherPrefs.settingInt("LinkPeer", 0) - 1])
            4 -> LauncherPrefs.settingString("LinkCustomPeer")
                .split(',', '，')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            else -> emptyList()
        }
    }

    fun stop(context: Context) {
        pollJob?.cancel()
        pollJob = null
        if (initialized) {
            runCatching { TerracottaAndroidAPI.setWaiting() }
        }
        val stop = Intent(context, TerracottaVpnService::class.java).setAction(TerracottaVpnService.ACTION_STOP)
        runCatching { ContextCompat.startForegroundService(context, stop) }
        LinkStore.leave()
        snapshot = TerracottaSnapshot()
    }

    fun onVpnResult(granted: Boolean) {
        vpnPending = false
        if (!granted) {
            lastError = "未授予 VPN 权限，无法建立联机隧道"
            pendingAction = null
            return
        }
        val action = pendingAction
        pendingAction = null
        runCatching { action?.invoke() }.onFailure {
            lastError = it.message ?: "联机启动失败"
        }
    }

    fun onVpnRevoked() {
        vpnPending = false
        LinkStore.updateStatus("系统已断开 VPN 连接")
        runCatching { TerracottaAndroidAPI.setWaiting() }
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

    private fun startPolling() {
        pollJob?.takeIf { it.isActive }?.let { return }
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                if (!initialized) {
                    delay(500)
                    continue
                }
                runCatching { TerracottaAndroidAPI.getState() }
                    .onSuccess { raw ->
                        val parsed = parse(raw)
                        if (parsed.index > snapshot.index) {
                            mainHandler.post { apply(parsed) }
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
