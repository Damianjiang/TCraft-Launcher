package top.tcraft.launcher

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object LinkStore {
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

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.getSharedPreferences("tcl_launcher", Context.MODE_PRIVATE)
    }

    fun prepare(isHost: Boolean) {
        host = isHost
        connecting = true
        connected = false
        roomCode = ""
        peers = if (isHost) listOf("你") else listOf("你", "房主")
        memberCount = 1
        status = if (isHost) "正在创建联机房间" else "正在连接房主"
    }

    fun updateRoom(code: String, isHost: Boolean, members: Int) {
        roomCode = code
        host = isHost
        connecting = false
        connected = true
        memberCount = members.coerceAtLeast(1)
        peers = if (isHost) {
            buildList {
                add("你")
                repeat((memberCount - 1).coerceAtLeast(0)) { add("成员 ${it + 1}") }
            }
        } else {
            buildList {
                add("你")
                repeat((memberCount - 1).coerceAtLeast(0)) { add("房主") }
            }
        }
        status = if (isHost) "房间已创建，等待好友加入" else "已连接房主"
        prefs?.edit()
            ?.putString("LinkRoomCode", code)
            ?.putBoolean("LinkRoomHost", isHost)
            ?.apply()
    }

    fun updateStatus(text: String) {
        status = text
    }

    fun leave() {
        roomCode = ""
        host = false
        connecting = false
        connected = false
        peers = emptyList()
        memberCount = 0
        status = ""
        prefs?.edit()?.remove("LinkRoomCode")?.remove("LinkRoomHost")?.apply()
    }
}
