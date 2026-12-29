package top.tcraft.launcher

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

// The Terracotta core runs in the :game process while the launcher UI runs in
// the main process. Room state lives in its own preferences file with exactly
// one writer (:game) and one reader (main process); sharing tcl_launcher would
// mean two processes doing full-map commit()/apply() and overwriting settings.
object LinkStore {
    private const val PREFS = "tcl_link_room"
    private const val KEY_CONNECTED = "LinkRoomConnected"
    private const val KEY_CONNECTING = "LinkRoomConnecting"
    private const val KEY_HOST = "LinkRoomHost"
    private const val KEY_CODE = "LinkRoomCode"
    private const val KEY_STATUS = "LinkRoomStatus"
    private const val KEY_MEMBERS = "LinkRoomMembers"
    private const val KEY_URL = "LinkRoomServerUrl"
    private const val KEY_ERROR = "LinkRoomLastError"

    var roomCode by mutableStateOf("")
        private set
    var host by mutableStateOf(false)
        private set
    var connecting by mutableStateOf(false)
        private set
    var connected by mutableStateOf(false)
        private set
    var peers by mutableStateOf<List<String>>(emptyList())
        private set
    var status by mutableStateOf("")
        private set
    var memberCount by mutableStateOf(0)
        private set
    var serverUrl by mutableStateOf("")
        private set
    var lastError by mutableStateOf<String?>(null)
        private set

    private var appCtx: Context? = null
    private var prefs: SharedPreferences? = null
    @Volatile
    private var isWriter: Boolean? = null

    fun init(context: Context) {
        val ctx = context.applicationContext
        appCtx = ctx
        if (prefs == null) {
            prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        }
        syncFromDisk()
    }

    // Commit (not apply): :game can be killed right after a state change.
    // Only :game writes; the main process is read-only to avoid full-map races.
    private fun persist() {
        val ctx = appCtx
        if (ctx == null || !isGameProcess(ctx)) return
        val p = prefs ?: ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { prefs = it }
        p.edit()
            .putBoolean(KEY_CONNECTED, connected)
            .putBoolean(KEY_CONNECTING, connecting)
            .putBoolean(KEY_HOST, host)
            .putString(KEY_CODE, roomCode)
            .putString(KEY_STATUS, status)
            .putInt(KEY_MEMBERS, memberCount)
            .putString(KEY_URL, serverUrl)
            .putString(KEY_ERROR, lastError.orEmpty())
            .commit()
    }

    private fun isGameProcess(context: Context): Boolean {
        isWriter?.let { return it }
        val name = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            android.app.Application.getProcessName()
        } else {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            val pid = android.os.Process.myPid()
            manager?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
        }
        val result = name == "${context.packageName}:game"
        isWriter = result
        return result
    }

    // MODE_MULTI_PROCESS is the only hook that makes SharedPreferencesImpl
    // reload the XML when another process changed it (startReloadIfChangedUnexpectedly).
    // Without it the main process would keep reading its stale in-memory map.
    @Suppress("DEPRECATION")
    fun syncFromDisk(context: Context? = null) {
        val ctx = context?.applicationContext ?: appCtx ?: return
        appCtx = ctx
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_MULTI_PROCESS)
        prefs = p
        val nConnected = p.getBoolean(KEY_CONNECTED, false)
        val nConnecting = p.getBoolean(KEY_CONNECTING, false)
        val nHost = p.getBoolean(KEY_HOST, false)
        val nCode = p.getString(KEY_CODE, "") ?: ""
        val nStatus = p.getString(KEY_STATUS, "") ?: ""
        val nMembers = p.getInt(KEY_MEMBERS, 0)
        val nUrl = p.getString(KEY_URL, "") ?: ""
        val nError = (p.getString(KEY_ERROR, "") ?: "").ifBlank { null }
        // Only write state when a value changed; polling must not recompose pages.
        if (connected != nConnected) connected = nConnected
        if (connecting != nConnecting) connecting = nConnecting
        if (host != nHost) host = nHost
        if (roomCode != nCode) roomCode = nCode
        if (status != nStatus) status = nStatus
        if (memberCount != nMembers) memberCount = nMembers
        if (serverUrl != nUrl) serverUrl = nUrl
        if (lastError != nError) lastError = nError
        val expected = if (connected || connecting) {
            buildList {
                add("你")
                repeat((memberCount - 1).coerceAtLeast(0)) { add(if (host) "成员 ${it + 1}" else "房主") }
            }
        } else emptyList()
        if (peers != expected) peers = expected
    }

    fun prepare(isHost: Boolean) {
        host = isHost
        connecting = true
        connected = false
        roomCode = ""
        serverUrl = ""
        lastError = null
        peers = if (isHost) listOf("你") else listOf("你", "房主")
        memberCount = 1
        status = if (isHost) "正在创建联机房间" else "正在连接房主"
        persist()
    }

    fun updateRoom(code: String, isHost: Boolean, members: Int) {
        roomCode = code
        host = isHost
        connecting = false
        connected = true
        lastError = null
        memberCount = members.coerceAtLeast(1)
        peers = buildList {
            add("你")
            repeat((memberCount - 1).coerceAtLeast(0)) { add(if (isHost) "成员 ${it + 1}" else "房主") }
        }
        status = if (isHost) "房间已创建，等待好友加入" else "已连接房主"
        persist()
    }

    fun updateStatus(text: String) {
        if (status == text) return
        status = text
        persist()
    }

    // Clearing errors is done explicitly on a successful room transition, so
    // a VPN revoke / permission denial message survives the next snapshot.
    fun publishSnapshot(url: String, profiles: Int, label: String) {
        var changed = false
        if (url.isNotBlank() && serverUrl != url) { serverUrl = url; changed = true }
        if (profiles > 0 && connected && memberCount != profiles.coerceAtLeast(1)) {
            memberCount = profiles.coerceAtLeast(1); changed = true
        }
        if (!connected && label.isNotBlank() && status != label) { status = label; changed = true }
        if (changed) persist()
    }

    fun setError(message: String?) {
        if (lastError == message) return
        lastError = message
        persist()
    }

    fun leave() {
        roomCode = ""
        host = false
        connecting = false
        connected = false
        peers = emptyList()
        memberCount = 0
        status = ""
        serverUrl = ""
        lastError = null
        persist()
    }
}
