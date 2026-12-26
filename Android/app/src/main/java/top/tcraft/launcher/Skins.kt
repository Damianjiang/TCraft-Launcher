package top.tcraft.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import top.tcraft.launcher.model.AccountItem
import java.io.File
import java.net.URI
import java.net.URL
import java.util.LinkedHashMap
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private const val HEAD_CACHE_MAX = 24
private const val FULL_CACHE_MAX = 12

private class BitmapLru(private val max: Int) {
    private val map = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean = size > max
    }

    operator fun get(key: String): Bitmap? = synchronized(map) { map[key] }

    operator fun set(key: String, value: Bitmap) = synchronized(map) { map[key] = value }

    fun clear() = synchronized(map) { map.clear() }
}

object Skins {
    private val headCache = BitmapLru(HEAD_CACHE_MAX)
    private val fullCache = BitmapLru(FULL_CACHE_MAX)

    fun dir(context: Context): File = File(context.filesDir, "TCL/Skins").apply { mkdirs() }

    fun clear() {
        headCache.clear()
        fullCache.clear()
    }

    fun sourceOf(skin: String): Int = when {
        skin.isBlank() -> 0
        builtinName(skin) == "Steve" -> 1
        builtinName(skin) == "Alex" -> 2
        else -> 4
    }

    private fun builtinName(skin: String): String? {
        val name = skin.substringAfterLast('/').substringAfterLast('\\').lowercase(Locale.ROOT)
        return when (name) {
            "steve", "steve.png" -> "Steve"
            "alex", "alex.png" -> "Alex"
            else -> null
        }
    }

    fun resolve(context: Context, skin: String): String {
        if (skin.isBlank()) return skin
        builtinName(skin)?.let { return it }
        val file = File(skin)
        if (file.isAbsolute) return skin
        val relative = skin.replace('\\', '/').removePrefix("Skins/")
        return File(dir(context), relative).absolutePath
    }

    // Default model follows the player name via the offline UUID; a valid
    // stored UUID wins so online accounts keep Mojang's model choice.
    fun defaultGender(account: AccountItem): String {
        val uuid = account.uuid.replace("-", "")
        if (uuid.length == 32) return defaultGender(account.uuid)
        val name = account.name.trim()
        if (name.isEmpty()) return "Steve"
        val offline = java.util.UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray()).toString()
        return defaultGender(offline)
    }

    fun defaultGender(uuid: String): String {
        val u = uuid.replace("-", "")
        if (u.length != 32) return "Steve"
        return runCatching {
            val a = u[7].digitToInt(16)
            val b = u[15].digitToInt(16)
            val c = u[23].digitToInt(16)
            val d = u[31].digitToInt(16)
            if ((a xor b xor c xor d) % 2 == 1) "Alex" else "Steve"
        }.getOrDefault("Steve")
    }

    fun fullSkin(context: Context, account: AccountItem): Bitmap? {
        val raw = account.skin.ifBlank { defaultGender(account) }
        val skin = builtinName(raw) ?: raw
        val resolved = if (skin == "Steve" || skin == "Alex") skin else resolve(context, skin)
        val key = "$resolved|${account.uuid}"
        fullCache[key]?.let { return it }
        val bitmap = when (skin) {
            "Steve" -> decodeResource(context, R.drawable.steve)
            "Alex" -> decodeResource(context, R.drawable.alex)
            else -> decodeFile(resolved)
        } ?: decodeResource(context, R.drawable.steve)
        if (bitmap != null) fullCache[key] = bitmap
        return bitmap
    }

    fun head(context: Context, account: AccountItem, sizePx: Int): Bitmap? {
        val key = "${account.skin}|${account.uuid}|$sizePx"
        headCache[key]?.let { return it }
        val skin = fullSkin(context, account) ?: return null
        val head = headOf(skin, sizePx)
        headCache[key] = head
        return head
    }

    fun headOf(skin: Bitmap, size: Int): Bitmap {
        val scale = max(1, skin.width / 64)
        val tex = 8 * scale
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            val ty = texel(y, size, tex)
            for (x in 0 until size) {
                val tx = texel(x, size, tex)
                val face = pixelAt(skin, 8 * scale + tx, 8 * scale + ty)
                val hat = if (skin.width >= 64 * scale && skin.height >= 64 * scale) {
                    pixelAt(skin, 40 * scale + tx, 8 * scale + ty)
                } else {
                    0
                }
                pixels[y * size + x] = hatOver(hat, face)
            }
        }
        out.setPixels(pixels, 0, size, 0, 0, size, size)
        return out
    }

    fun decodeFile(path: String): Bitmap? = runCatching {
        val file = File(path)
        if (!file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth < 64 || bounds.outHeight < 32 || bounds.outWidth % 32 != 0) return null
        BitmapFactory.decodeFile(path)
    }.getOrNull()

    fun isValidSkinBytes(bytes: ByteArray): Boolean {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        return bounds.outWidth >= 64 && bounds.outHeight >= 32 && bounds.outWidth % 32 == 0
    }

    fun materialize(context: Context, skin: String): String = when (builtinName(skin)) {
        "Steve" -> copyBundled(context, R.drawable.steve, "steve")
        "Alex" -> copyBundled(context, R.drawable.alex, "alex")
        else -> resolve(context, skin)
    }

    private fun copyBundled(context: Context, id: Int, name: String): String {
        val target = File(context.cacheDir, "skin-$name.png")
        if (!target.exists()) runCatching {
            context.resources.openRawResource(id).use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
        }
        return target.absolutePath
    }

    fun importLocal(context: Context, uri: Uri, accountName: String): String {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("无法读取图片")
        if (!isValidSkinBytes(bytes)) throw IllegalStateException("需要 64×32 或 64×64 的皮肤图片")
        val target = File(dir(context), "${safeName(accountName)}-${System.currentTimeMillis()}.png")
        target.writeBytes(bytes)
        clear()
        return target.absolutePath
    }

    fun download(context: Context, url: String, accountName: String): String {
        val connection = NetworkSettings.connection(URL(url)).apply {
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        }
        val bytes = try {
            if (connection.responseCode !in 200..299) throw IllegalStateException("HTTP ${connection.responseCode}")
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
        if (!isValidSkinBytes(bytes)) throw IllegalStateException("返回的不是皮肤图片")
        val target = File(dir(context), "${safeName(accountName)}-${System.currentTimeMillis()}.png")
        target.writeBytes(bytes)
        clear()
        return target.absolutePath
    }

    fun fetchMojangSkin(context: Context, nameOrUuid: String, accountName: String): String {
        val id = nameOrUuid.trim()
        val uuid = if (id.matches(Regex("[0-9a-fA-F]{32}"))) id.lowercase(Locale.ROOT) else mojangUuid(id)
        val endpoint = "https://sessionserver.mojang.com/session/minecraft/profile/$uuid"
        var url = ""
        for (candidate in listOf("$endpoint?unsigned=false", endpoint)) {
            url = parseSkinUrl(runCatching { httpGet(candidate) }.getOrDefault(""))
            if (url.isNotEmpty()) break
        }
        if (url.isEmpty()) throw IllegalStateException("没取到皮肤地址，该玩家可能用的是默认皮肤")
        return download(context, absoluteSkinUrl(url, endpoint), accountName)
    }

    fun fetchYggdrasilSkin(context: Context, apiRoot: String, uuid: String, accountName: String): String {
        var root = apiRoot.trim().trimEnd('/')
        if (!root.startsWith("http://") && !root.startsWith("https://")) root = "https://$root"
        val id = uuid.replace("-", "").lowercase(Locale.ROOT)
        if (id.isBlank()) throw IllegalStateException("缺少角色 UUID")
        val endpoint = "$root/sessionserver/session/minecraft/profile/$id"
        var url = ""
        for (candidate in listOf("$endpoint?unsigned=false", endpoint)) {
            url = parseSkinUrl(runCatching { httpGet(candidate) }.getOrDefault(""))
            if (url.isNotEmpty()) break
        }
        if (url.isEmpty()) throw IllegalStateException("这个角色还没有设置皮肤")
        return download(context, absoluteSkinUrl(url, root), accountName)
    }

    fun fetchCslSkin(context: Context, base: String, who: String, accountName: String): String {
        var site = base.trim().ifBlank { "https://littleskin.cn" }
        if (!site.startsWith("http://") && !site.startsWith("https://")) site = "https://$site"
        while (site.endsWith("/")) site = site.dropLast(1)
        val csl = if (site.lowercase(Locale.ROOT).endsWith("/csl")) site else "$site/csl"
        val body = httpGet("$csl/${java.net.URLEncoder.encode(who, "UTF-8")}.json")
        val json = org.json.JSONObject(body)
        if (json.optString("username").isEmpty()) throw IllegalStateException("皮肤站上没有这个角色：$who")
        val textures = json.optJSONObject("textures") ?: json.optJSONObject("skins")
        var hash = textures?.optString("slim").orEmpty()
        if (hash.isEmpty()) hash = textures?.optString("default").orEmpty()
        var url = ""
        for (key in listOf("SKIN", "skin")) {
            val node = textures?.optJSONObject(key) ?: continue
            url = node.optString("url")
            if (url.isNotEmpty()) break
        }
        if (url.isEmpty()) {
            val raw = json.opt("skin")
            url = when (raw) {
                is String -> raw
                is org.json.JSONObject -> raw.optString("url")
                else -> ""
            }
        }
        if (url.isEmpty() && hash.isNotEmpty()) url = "$csl/textures/$hash"
        if (url.isEmpty()) throw IllegalStateException("皮肤站返回里没有皮肤地址，这个角色可能还没上传皮肤")
        return download(context, url, accountName)
    }

    private fun absoluteSkinUrl(url: String, root: String): String = when {
        url.startsWith("http://") -> "https://" + url.removePrefix("http://")
        url.startsWith("https://") -> url
        else -> runCatching {
            URI.create(root).resolve("/" + url.removePrefix("/")).toString()
        }.getOrElse { throw IllegalStateException("皮肤地址无效：$url") }
    }

    private fun mojangUuid(name: String): String {
        val body = runCatching {
            httpGet("https://api.mojang.com/users/profiles/minecraft/${java.net.URLEncoder.encode(name, "UTF-8")}")
        }.getOrElse { throw IllegalStateException("查不到这个正版玩家：$name") }
        val id = org.json.JSONObject(body).optString("id")
        if (id.isEmpty()) throw IllegalStateException("查不到这个正版玩家：$name")
        return id
    }

    private fun parseSkinUrl(profile: String): String {
        runCatching {
            val props = org.json.JSONObject(profile).optJSONArray("properties") ?: return ""
            for (i in 0 until props.length()) {
                val p = props.optJSONObject(i) ?: continue
                if (p.optString("name") != "textures") continue
                val decoded = String(
                    android.util.Base64.decode(p.optString("value"), android.util.Base64.DEFAULT),
                    Charsets.UTF_8
                )
                val textures = org.json.JSONObject(decoded).optJSONObject("textures") ?: return ""
                val skin = textures.optJSONObject("SKIN") ?: textures.optJSONObject("skin")
                val url = skin?.optString("url").orEmpty()
                if (url.isNotEmpty()) return url
            }
        }
        return ""
    }

    private fun httpGet(url: String): String {
        val connection = NetworkSettings.connection(URL(url)).apply {
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (connection.responseCode !in 200..299) throw IllegalStateException("HTTP ${connection.responseCode}")
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun decodeResource(context: Context, id: Int): Bitmap? =
        runCatching { BitmapFactory.decodeResource(context.resources, id) }.getOrNull()

    private fun pixelAt(bitmap: Bitmap, x: Int, y: Int): Int =
        bitmap.getPixel(min(x, bitmap.width - 1), min(y, bitmap.height - 1))

    private fun texel(p: Int, out: Int, tex: Int): Int = min(tex - 1, ((p + 0.5) * tex / out).toInt())

    private fun hatOver(hat: Int, face: Int): Int {
        val ha = hat ushr 24 and 0xFF
        if (ha == 0) return face
        if (ha == 0xFF) return hat
        val fa = face ushr 24 and 0xFF
        val a = ha + fa * (0xFF - ha) / 0xFF
        if (a == 0) return 0
        val r = ((hat shr 16 and 0xFF) * ha + (face shr 16 and 0xFF) * fa * (0xFF - ha) / 0xFF) / a
        val g = ((hat shr 8 and 0xFF) * ha + (face shr 8 and 0xFF) * fa * (0xFF - ha) / 0xFF) / a
        val b = ((hat and 0xFF) * ha + (face and 0xFF) * fa * (0xFF - ha) / 0xFF) / a
        return a shl 24 or (r shl 16) or (g shl 8) or b
    }

    private fun safeName(name: String): String =
        name.replace(Regex("[^0-9A-Za-z_\\-]"), "_").ifBlank { "skin" }
}
