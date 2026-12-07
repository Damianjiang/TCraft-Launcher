package top.tcraft.launcher.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.tcraft.launcher.AccountStore
import top.tcraft.launcher.BuildConfig
import top.tcraft.launcher.model.AccountItem
import top.tcraft.launcher.NetworkSettings
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

private val avatarCache = ConcurrentHashMap<String, ImageBitmap>()
private var avatarVersion by mutableIntStateOf(0)

fun invalidateAvatars() {
    avatarCache.clear()
    avatarVersion++
}

@Composable
fun AccountAvatar(account: AccountItem, size: Dp, modifier: Modifier = Modifier) {
    val uuid = account.uuid.replace("-", "")
    val version = avatarVersion
    val remote by produceState<ImageBitmap?>(initialValue = avatarCache[uuid], key1 = uuid, key2 = version) {
        if (uuid.isBlank() || avatarCache.containsKey(uuid)) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val connection = NetworkSettings.connection(URL("https://crafatar.com/avatars/$uuid?overlay&size=64"))
                    .apply {
                        connectTimeout = NetworkSettings.timeoutMs()
                        readTimeout = NetworkSettings.timeoutMs()
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
                    }
                try {
                    if (connection.responseCode !in 200..299) return@runCatching null
                    val bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                    bitmap?.asImageBitmap()?.also { avatarCache[uuid] = it }
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
        }
    }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(androidx.compose.ui.graphics.Color(0x22000000)),
        contentAlignment = Alignment.Center
    ) {
        val bitmap = remote
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = account.name,
                modifier = Modifier.size(size).clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            TclPic(AccountStore.avatarOf(account), size, modifier = Modifier.clip(CircleShape))
        }
    }
}
