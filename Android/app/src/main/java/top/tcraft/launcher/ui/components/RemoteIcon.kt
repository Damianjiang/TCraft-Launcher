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
import androidx.compose.ui.platform.LocalDensity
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
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap

private const val MAX_MEMORY = 240
private const val MAX_ICON_PX = 128
private const val FAILED_TTL_MS = 30_000L
private const val FAILED_LIMIT = 512

// Project icons from the resource sites, memory then disk cache, fallback is a local block icon
object RemoteIcons {
    // access-order LRU, eldest entry drops first
    private val memory = object : LinkedHashMap<String, ImageBitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
            size > MAX_MEMORY
    }
    private val failed = ConcurrentHashMap<String, Long>()

    fun cached(url: String): ImageBitmap? {
        synchronized(memory) {
            val hit = memory[url] ?: return null
            memory[url] = hit
            return hit
        }
    }

    fun clearMemory() {
        synchronized(memory) { memory.clear() }
        failed.clear()
    }

    suspend fun load(context: android.content.Context, url: String, targetPx: Int = MAX_ICON_PX): ImageBitmap? {
        if (url.isBlank()) return null
        cached(url)?.let { return it }
        if (isFailed(url)) return null
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                readDisk(context, url, targetPx) ?: download(url, targetPx)?.also { saveDisk(context, url, it) }
            }.getOrNull()
        } ?: run {
            markFailed(url)
            return null
        }
        val image = bitmap.asImageBitmap()
        synchronized(memory) { memory[url] = image }
        return image
    }

    private fun isFailed(url: String): Boolean {
        val until = failed[url] ?: return false
        if (until <= System.currentTimeMillis()) {
            failed.remove(url)
            return false
        }
        return true
    }

    private fun markFailed(url: String) {
        failed[url] = System.currentTimeMillis() + FAILED_TTL_MS
        if (failed.size > FAILED_LIMIT) {
            val now = System.currentTimeMillis()
            failed.keys.removeAll { (failed[it] ?: 0L) <= now }
            if (failed.size > FAILED_LIMIT) {
                val oldest = failed.entries.sortedBy { it.value }
                    .take(failed.size - FAILED_LIMIT)
                    .map { it.key }
                oldest.forEach { failed.remove(it) }
            }
        }
    }

    private fun cacheFile(context: android.content.Context, url: String): File {
        val dir = File(context.cacheDir, "remote-icons").apply { mkdirs() }
        val hash = MessageDigest.getInstance("SHA-1")
            .digest(url.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, hash)
    }

    private fun readDisk(context: android.content.Context, url: String, targetPx: Int): Bitmap? {
        val file = cacheFile(context, url)
        if (!file.isFile || file.length() == 0L) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val sample = sampleSize(bounds.outWidth, bounds.outHeight, targetPx)
        return runCatching {
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
        }.getOrNull()
    }

    private fun saveDisk(context: android.content.Context, url: String, bitmap: Bitmap) {
        runCatching {
            cacheFile(context, url).outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    private fun download(url: String, targetPx: Int): Bitmap? {
        val connection = NetworkSettings.connection(URL(url)).apply {
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            val bytes = connection.inputStream.use { it.readBytes() }
            decodeBytes(bytes, targetPx)
        } finally {
            connection.disconnect()
        }
    }

    private fun decodeBytes(bytes: ByteArray, targetPx: Int): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val sample = sampleSize(bounds.outWidth, bounds.outHeight, targetPx)
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun sampleSize(w: Int, h: Int, targetPx: Int): Int {
        if (w <= 0 || h <= 0) return 1
        var sample = 1
        var longSide = maxOf(w, h)
        while (longSide / sample > targetPx) sample *= 2
        return sample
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
    val density = LocalDensity.current
    val targetPx = with(density) { size.toPx().toInt() }.coerceIn(64, MAX_ICON_PX)
    val bitmap by produceState<ImageBitmap?>(initialValue = RemoteIcons.cached(url), key1 = url) {
        value = RemoteIcons.cached(url)
        if (value == null && url.isNotBlank()) value = RemoteIcons.load(context, url, targetPx)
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
