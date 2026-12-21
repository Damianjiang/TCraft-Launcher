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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.Deferred
import top.tcraft.launcher.BuildConfig
import top.tcraft.launcher.InstanceIcon
import top.tcraft.launcher.LauncherPerformance
import top.tcraft.launcher.NetworkSettings
import top.tcraft.launcher.model.Instance
import top.tcraft.launcher.ui.theme.TclColors
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap

private const val MAX_ICON_PX = 128
private const val FAILED_TTL_MS = 30_000L
private const val FAILED_LIMIT = 512
private const val DISK_LIMIT = 120

// Project icons from the resource sites, memory then disk cache, fallback is a local block icon
object RemoteIcons {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // access-order LRU, eldest entry drops first; sized by process memory class
    private val memory = LinkedHashMap<String, ImageBitmap>(16, 0.75f, true)
    private var memoryBytes = 0L
    private var entryCap = 0
    private var byteCap = 0L

    private val failed = ConcurrentHashMap<String, Long>()
    private val inFlight = ConcurrentHashMap<String, Deferred<ImageBitmap?>>()
    // Disk files currently being decoded, kept out of eviction
    private val diskInUse = ConcurrentHashMap.newKeySet<String>()

    fun cached(url: String): ImageBitmap? {
        synchronized(memory) {
            val hit = memory[url] ?: return null
            memory[url] = hit
            return hit
        }
    }

    fun clearMemory() {
        synchronized(memory) {
            memory.clear()
            memoryBytes = 0L
        }
        failed.clear()
    }

    // Called from Activity.onTrimMemory: drop pressure when the system reclaims memory
    fun trimMemory(level: Int) {
        synchronized(memory) {
            if (level >= 20) {
                memory.clear()
                memoryBytes = 0L
                return
            }
            val drop = memory.size / 2
            repeat(drop) {
                if (memory.isEmpty()) return
                val eldest = memory.entries.first()
                memoryBytes -= bitmapBytes(eldest.value)
                memory.remove(eldest.key)
            }
        }
    }

    suspend fun load(context: android.content.Context, url: String, targetPx: Int = MAX_ICON_PX): ImageBitmap? {
        if (url.isBlank()) return null
        cached(url)?.let { return it }
        if (isFailed(url)) return null
        ensureCapacity(context)

        // Collapse simultaneous requests for the same URL onto one deferred job
        val deferred = scope.async(Dispatchers.IO) {
            runCatching {
                readDisk(context, url, targetPx)
                    ?: download(context, url, targetPx)?.also { saveDisk(context, url, it) }
            }.getOrNull()?.asImageBitmap()
        }
        val existing = inFlight.putIfAbsent(url, deferred)
        if (existing != null) {
            deferred.cancel()
            return existing.await()
        }
        val bitmap = try {
            deferred.await()
        } finally {
            inFlight.remove(url)
        }
        if (bitmap == null) {
            markFailed(url)
            return null
        }
        putMemory(url, bitmap)
        return bitmap
    }

    private fun ensureCapacity(context: android.content.Context) {
        if (entryCap > 0) return
        val low = LauncherPerformance.lowMemory(context)
        val memClass = LauncherPerformance.memoryClassMb(context)
        entryCap = if (low) 24 else (memClass * 1.5f).toInt().coerceIn(48, 120)
        byteCap = if (low) 4L * 1024 * 1024 else memClass * 1024L * 1024L / 8
    }

    private fun putMemory(url: String, image: ImageBitmap) {
        synchronized(memory) {
            memoryBytes += bitmapBytes(image)
            memory[url] = image
            while (memory.isNotEmpty() && (memory.size > entryCap || memoryBytes > byteCap)) {
                val eldest = memory.entries.first()
                memoryBytes -= bitmapBytes(eldest.value)
                memory.remove(eldest.key)
            }
        }
    }

    private fun bitmapBytes(image: ImageBitmap): Int =
        runCatching { image.asAndroidBitmap().byteCount }.getOrDefault(0)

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
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sample = sampleSize(bounds.outWidth, bounds.outHeight, targetPx)
        diskInUse.add(file.name)
        return try {
            BitmapFactory.decodeFile(file.absolutePath, decodeOptions(sample))
        } catch (e: Throwable) {
            null
        } finally {
            diskInUse.remove(file.name)
        }
    }

    private fun saveDisk(context: android.content.Context, url: String, bitmap: Bitmap) {
        runCatching {
            cacheFile(context, url).outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
        evictOldDisk(context)
    }

    private fun evictOldDisk(context: android.content.Context) {
        val dir = File(context.cacheDir, "remote-icons")
        val files = dir.listFiles() ?: return
        if (files.size <= DISK_LIMIT) return
        files.sortedBy { it.lastModified() }
            .take(files.size - DISK_LIMIT)
            .filter { it.name !in diskInUse }
            .forEach { runCatching { it.delete() } }
    }

    private fun download(context: android.content.Context, url: String, targetPx: Int): Bitmap? {
        val connection = NetworkSettings.connection(URL(url)).apply {
            connectTimeout = NetworkSettings.timeoutMs()
            readTimeout = NetworkSettings.timeoutMs()
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}")
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            val bytes = connection.inputStream.use { it.readBytes() }
            decodeBytes(context, bytes, targetPx)
        } finally {
            connection.disconnect()
        }
    }

    private fun decodeBytes(context: android.content.Context, bytes: ByteArray, targetPx: Int): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sample = sampleSize(bounds.outWidth, bounds.outHeight, targetPx)
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions(sample))
    }

    private fun decodeOptions(sample: Int): BitmapFactory.Options {
        val options = BitmapFactory.Options()
        options.inSampleSize = sample
        // ARGB_8888 keeps the alpha channel; RGB_565 would flatten transparent icons to black
        options.inPreferredConfig = Bitmap.Config.ARGB_8888
        return options
    }

    private fun sampleSize(w: Int, h: Int, targetPx: Int): Int {
        if (w <= 0 || h <= 0) return 1
        var sample = 1
        var longSide = maxOf(w, h)
        while (longSide / sample > targetPx) sample *= 2
        return sample
    }
}

@Composable
fun InstanceIconView(instance: Instance, size: Dp, corner: Dp = 6.dp, padding: Dp = 0.dp) {
    if (instance.customIcon.isBlank() || InstanceIcon.file(instance) == null) {
        RemoteIcon("", size, instance.icon, corner, padding)
        return
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = with(density) { size.toPx().toInt() }.coerceIn(64, 256)
    val bitmap by produceState<ImageBitmap?>(
        initialValue = InstanceIcon.bitmap(instance)?.asImageBitmap(),
        key1 = instance.name,
        key2 = targetPx
    ) {
        value = InstanceIcon.bitmap(instance)?.asImageBitmap()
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
            TclPic(instance.icon, size - padding * 2 - 6.dp)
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
    val density = LocalDensity.current
    val targetPx = with(density) { size.toPx().toInt() }.coerceIn(64, MAX_ICON_PX)
    val bitmap by produceState<ImageBitmap?>(
        initialValue = RemoteIcons.cached(url),
        key1 = url,
        key2 = targetPx
    ) {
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
