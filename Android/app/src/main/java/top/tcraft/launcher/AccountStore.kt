package top.tcraft.launcher

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import top.tcraft.launcher.model.AccountItem
import java.util.UUID

object AccountStore {
    var accounts by mutableStateOf<List<AccountItem>>(emptyList())
        private set

    var selected by mutableIntStateOf(0)
        private set

    private var prefs: SharedPreferences? = null
    private var legacySkinMigrated = false

    val current: AccountItem?
        get() = accounts.getOrNull(selected)

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.getSharedPreferences("tcl_launcher", Context.MODE_PRIVATE)
        load()
    }

    fun select(index: Int) {
        if (index !in accounts.indices || index == selected) return
        selected = index
        persist()
    }

    fun addOffline(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        accounts = accounts + AccountItem(
            name = clean,
            loginType = "离线登录",
            online = false,
            userType = "offline",
            uuid = offlineUuid(clean),
            // Blank means "default": the model (Steve/Alex) is derived from the
            // player name/uuid at render time instead of being frozen to Steve.
            skin = ""
        )
        selected = accounts.lastIndex
        persist()
    }

    fun addMicrosoft(account: AccountItem) {
        val existing = accounts.indexOfFirst { it.uuid == account.uuid && account.uuid.isNotBlank() }
        if (existing >= 0) {
            val next = accounts.toMutableList()
            next[existing] = account
            accounts = next
            selected = existing
        } else {
            accounts = accounts + account
            selected = accounts.lastIndex
        }
        persist()
    }

    fun addYggdrasil(
        name: String,
        server: String,
        uuid: String = offlineUuid(name),
        accessToken: String = "",
        clientToken: String = "",
        skin: String = ""
    ) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val id = uuid.ifBlank { offlineUuid(clean) }
        val target = server.trim().trimEnd('/')
        val existing = accounts.indexOfFirst {
            it.userType == "legacy" && it.server.trimEnd('/') == target &&
                it.uuid.replace("-", "").equals(id.replace("-", ""), true)
        }
        val account = AccountItem(
            name = clean,
            loginType = "第三方登录",
            online = true,
            userType = "legacy",
            uuid = id,
            server = target,
            accessToken = accessToken,
            clientToken = clientToken,
            skin = skin.ifBlank { Skins.defaultGender(id) }
        )
        if (existing >= 0) {
            val next = accounts.toMutableList()
            next[existing] = account
            accounts = next
            selected = existing
        } else {
            accounts = accounts + account
            selected = accounts.lastIndex
        }
        Skins.clear()
        persist()
    }

    fun addNide(
        name: String,
        server: String,
        uuid: String = offlineUuid(name),
        accessToken: String = "",
        clientToken: String = "",
        skin: String = ""
    ) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val id = uuid.ifBlank { offlineUuid(clean) }
        val code = server.trim().trim('/').substringBefore('/')
        val existing = accounts.indexOfFirst {
            it.userType == "nide" && it.server.trim('/') == code &&
                it.uuid.replace("-", "").equals(id.replace("-", ""), true)
        }
        val account = AccountItem(
            name = clean,
            loginType = "统一通行证",
            online = true,
            userType = "nide",
            uuid = id,
            server = code,
            accessToken = accessToken,
            clientToken = clientToken,
            skin = skin.ifBlank { Skins.defaultGender(id) }
        )
        if (existing >= 0) {
            val next = accounts.toMutableList()
            next[existing] = account
            accounts = next
            selected = existing
        } else {
            accounts = accounts + account
            selected = accounts.lastIndex
        }
        Skins.clear()
        persist()
    }

    fun replace(index: Int, account: AccountItem) {
        if (index !in accounts.indices) return
        val next = accounts.toMutableList()
        next[index] = account
        accounts = next
        persist()
    }

    fun remove(index: Int) {
        if (index !in accounts.indices) return
        val next = accounts.toMutableList().apply { removeAt(index) }
        accounts = next
        selected = when {
            next.isEmpty() -> 0
            selected > index -> selected - 1
            selected == index -> index.coerceAtMost(next.lastIndex)
            else -> selected
        }
        persist()
    }

    fun setSkin(index: Int, skin: String) {
        if (index !in accounts.indices) return
        val next = accounts.toMutableList()
        next[index] = next[index].copy(skin = skin)
        accounts = next
        Skins.clear()
        persist()
    }

    private fun load() {
        legacySkinMigrated = false
        val raw = prefs?.getString("AccountsJson", null) ?: return
        val parsed = runCatching {
            val array = JSONArray(raw)
            val list = ArrayList<AccountItem>(array.length())
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val storedType = item.optString("userType", "offline")
                // Older builds hardcoded "Steve" at creation, freezing the model.
                // Treat that stored value as "default" so the name decides again.
                val storedSkin = item.optString("skin")
                val migratedSkin = if (storedType == "offline" &&
                    (storedSkin == "Steve" || storedSkin == "Steve.png")
                ) "" else storedSkin
                val migrated = migratedSkin != storedSkin
                if (migrated) legacySkinMigrated = true
                list.add(
                    AccountItem(
                        name = item.optString("name"),
                        loginType = item.optString("loginType", "离线登录"),
                        online = item.optBoolean("online", false),
                        userType = if (storedType == "msa") "microsoft" else storedType,
                        uuid = item.optString("uuid"),
                        server = item.optString("server"),
                        accessToken = item.optString("accessToken"),
                        clientToken = item.optString("clientToken"),
                        refreshToken = item.optString("refreshToken"),
                        xuid = item.optString("xuid"),
                        skin = migratedSkin
                    )
                )
            }
            list
        }
        if (parsed.isFailure) {
            AppLog.log("AccountStore", "账号数据解析失败，已备份为 AccountsJson.bak")
            prefs?.edit()?.putString("AccountsJson.bak", raw)?.apply()
            return
        }
        val list = parsed.getOrNull() ?: return
        if (list.isNotEmpty()) {
            accounts = list
            selected = (prefs?.getInt("SelectedAccount", 0) ?: 0).coerceIn(0, list.lastIndex)
            if (legacySkinMigrated) {
                legacySkinMigrated = false
                persist()
            }
        }
    }

    private fun persist() {
        val store = prefs ?: return
        val array = JSONArray()
        accounts.forEach { account ->
            array.put(
                JSONObject()
                    .put("name", account.name)
                    .put("loginType", account.loginType)
                    .put("online", account.online)
                    .put("userType", account.userType)
                    .put("uuid", account.uuid)
                    .put("server", account.server)
                    .put("accessToken", account.accessToken)
                    .put("clientToken", account.clientToken)
                    .put("refreshToken", account.refreshToken)
                    .put("xuid", account.xuid)
                    .put("skin", account.skin)
            )
        }
        store.edit()
            .putString("AccountsJson", array.toString())
            .putInt("SelectedAccount", selected)
            .apply()
    }

    private fun offlineUuid(name: String): String {
        return UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray()).toString().replace("-", "")
    }
}
