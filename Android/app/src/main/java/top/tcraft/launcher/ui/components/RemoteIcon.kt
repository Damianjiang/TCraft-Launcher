package top.tcraft.launcher.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.tcraft.launcher.BuildConfig
import top.tcraft.launcher.NetworkSettings
import top.tcraft.launcher.ui.theme.TclColors
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

// Project icons from the resource sites, memory then disk cache, fallback is a local block icon
object RemoteIcons {
    private val memory = ConcurrentHashMap<String, ImageBitmap>()
    private val failed = ConcurrentHashMap<String, Boolean>()
    private const val MAX_MEMORY = 240

    fun cached(url: String) = memory[url]
    fun isFailed(url: String) = failed.containsKey(url)

    suspend fun load(context: android.content.Context, url: String): ImageBitmap? {
        if (url.isBlank()) return null
        memory[url]?.let { return it }
        if (failed.containsKey(url)) return null
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                readDisk(context, url) ?: download(context, url)?.also { saveDisk(context, url, it) }
            }.getOrNull()
        } ?: run {
            failed[url] = true
            return null
        }
        if (memory.size > MAX_MEMORY) memory.clear()
        val image = bitmap.asImageBitmap()
        memory[url] = image
        return image
    }

    private fun cacheFile(context: android.content.Context, url: String): File {
        val dir = File(context.cacheDir, "remote-icons").apply { mkdirs() }
        val hash = MessageDigest.getInstance("SHA-1")
            .digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, hash)
    }

    private fun readDisk(context: android.content.Context, url: String): Bitmap? {
        val file = cacheFile(context, url)
        if (!file.isFile || file.length() == 0L) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    private fun saveDisk(context: android.content.Context, url: String, bitmap: Bitmap) {
        runCatching {
            cacheFile(context, url).outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    private fun download(context: android.content.Context, url: String): Bitmap? {
        val connection = NetworkSettings.connection(URL(url)).apply {
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.use { BitmapFactory.decodeStream(it) }
        } finally {
            connection.disconnect()
        }
    }
}

// Empty URL or a failed fetch falls back to the category block icon
@Composable
fun RemoteIcon(
    url: String,
    size: Dp,
    fallback: Int,
    corner: Dp = 6.dp,
    padding: Dp = 0.dp
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = RemoteIcons.cached(url), key1 = url) {
        value = RemoteIcons.cached(url)
        if (value == null && url.isNotBlank()) value = RemoteIcons.load(context, url)
    }
    val image = bitmap
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(if (image == null) TclColors.Accent.copy(alpha = 0.14f) else TclColors.cardBg),
        contentAlignment = Alignment.Center
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            TclPic(fallback, size - padding * 2 - 6.dp)
        }
    }
}

