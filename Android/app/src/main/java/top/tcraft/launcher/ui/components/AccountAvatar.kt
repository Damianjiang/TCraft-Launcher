package top.tcraft.launcher.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.tcraft.launcher.BuildConfig
import top.tcraft.launcher.NetworkSettings
import top.tcraft.launcher.Skins
import top.tcraft.launcher.model.AccountItem
import java.net.URL
import java.util.Collections
import java.util.LinkedHashMap

private const val AVATAR_CACHE_MAX = 200
private val avatarCache = Collections.synchronizedMap(LinkedHashMap<String, ImageBitmap>())
private var avatarVersion by mutableIntStateOf(0)

private fun putAvatarCache(key: String, bitmap: ImageBitmap) {
    synchronized(avatarCache) {
        avatarCache[key] = bitmap
        if (avatarCache.size > AVATAR_CACHE_MAX) {
            val oldest = avatarCache.keys.firstOrNull()
            if (oldest != null) avatarCache.remove(oldest)
        }
    }
}

// desktop clips the head with a 3px rounded square
private val HeadShape = RoundedCornerShape(3.dp)

fun invalidateAvatars() {
    avatarCache.clear()
    Skins.clear()
    avatarVersion++
}

@Composable
fun AccountAvatar(account: AccountItem, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { size.roundToPx() }.coerceAtLeast(1)
    val version = avatarVersion
    // signed-in accounts without a local skin read the official head instead
    val remoteHead = account.online && account.skin.isBlank() && account.uuid.isNotBlank()
    val key = "${account.skin}|${account.uuid}|$pixels"
    val image by produceState<ImageBitmap?>(
        initialValue = avatarCache[key],
        key1 = key,
        key2 = version
    ) {
        // the slot keeps the previous key's bitmap, so always re-resolve
        value = avatarCache[key]
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            if (remoteHead) {
                fetchHead(account.uuid, pixels)?.also { putAvatarCache(key, it) }
            } else {
                Skins.head(context, account, pixels)?.asImageBitmap()?.also { putAvatarCache(key, it) }
            }
        }
    }
    Box(
        modifier
            .size(size)
            .clip(HeadShape)
            .background(Color.Black.copy(alpha = 0.20f)),
        contentAlignment = Alignment.Center
    ) {
        val bitmap = image
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = account.name,
                modifier = Modifier.size(size),
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.None
            )
        }
    }
}

private fun fetchHead(uuid: String, pixels: Int): ImageBitmap? = runCatching {
    val id = uuid.replace("-", "")
    val size = pixels.coerceAtLeast(64)
    val connection = NetworkSettings.connection(
        URL("https://crafatar.com/avatars/$id?overlay&size=$size")
    ).apply {
        connectTimeout = NetworkSettings.timeoutMs()
        readTimeout = NetworkSettings.timeoutMs()
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
    }
    try {
        if (connection.responseCode !in 200..299) return@runCatching null
        connection.inputStream.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
    } finally {
        connection.disconnect()
    }
}.getOrNull()
