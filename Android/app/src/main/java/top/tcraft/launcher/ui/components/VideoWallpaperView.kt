package top.tcraft.launcher.ui.components

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import top.tcraft.launcher.AppLog
import java.io.File

private class VideoLoop(
    context: Context,
    file: File,
    private val onError: (what: Int, extra: Int) -> Unit
) {
    val player = MediaPlayer()
    var failed = false
        private set
    private var surface: Surface? = null
    private var prepared = false
    private var textureView: TextureView? = null
    private var viewWidth = 0
    private var viewHeight = 0
    private val transform = Matrix()

    init {
        runCatching {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
            )
            player.setDataSource(context, Uri.fromFile(file))
            player.isLooping = true
            player.setVolume(0f, 0f)
            player.setOnPreparedListener {
                prepared = true
                updateTransform()
                if (surface != null) runCatching { player.start() }
            }
            player.setOnVideoSizeChangedListener { _, _, _ -> updateTransform() }
            player.setOnErrorListener { _, what, extra ->
                AppLog.log("Wallpaper", "video playback error what=$what extra=$extra")
                onError(what, extra)
                true
            }
            player.prepareAsync()
        }.onFailure {
            AppLog.log("Wallpaper", "video init failed: ${it.message}")
            failed = true
        }
    }

    fun attach(view: TextureView, texture: SurfaceTexture, width: Int, height: Int) {
        val next = Surface(texture)
        surface?.release()
        surface = next
        textureView = view
        viewWidth = width
        viewHeight = height
        runCatching {
            player.setSurface(next)
            updateTransform()
            if (prepared) player.start()
        }
    }

    fun resize(width: Int, height: Int) {
        viewWidth = width
        viewHeight = height
        updateTransform()
    }

    private fun updateTransform() {
        val view = textureView ?: return
        val vw = player.videoWidth
        val vh = player.videoHeight
        if (vw <= 0 || vh <= 0 || viewWidth <= 0 || viewHeight <= 0) return
        val scale = maxOf(viewWidth / vw.toFloat(), viewHeight / vh.toFloat())
        transform.reset()
        transform.setScale(scale, scale)
        transform.postTranslate((viewWidth - vw * scale) / 2f, (viewHeight - vh * scale) / 2f)
        view.setTransform(transform)
    }

    fun detach() {
        runCatching { player.setSurface(null) }
        surface?.release()
        surface = null
        textureView = null
        viewWidth = 0
        viewHeight = 0
    }

    fun pause() {
        runCatching { if (player.isPlaying) player.pause() }
    }

    fun resume() {
        runCatching { if (prepared && surface != null && !player.isPlaying) player.start() }
    }

    fun release() {
        runCatching {
            player.setOnPreparedListener(null)
            player.setOnVideoSizeChangedListener(null)
            player.setOnErrorListener(null)
        }
        runCatching { player.stop() }
        runCatching { player.release() }
        surface?.release()
        surface = null
        textureView = null
    }
}

@Suppress("DEPRECATION")
@Composable
fun VideoWallpaperView(file: File, alpha: Float, modifier: Modifier = Modifier, onError: () -> Unit = {}) {
    val context = LocalContext.current
    val loop = remember(file.absolutePath) {
        VideoLoop(context, file) { _, _ -> onError() }
    }
    LaunchedEffect(loop) {
        if (loop.failed) onError()
    }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, loop) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> loop.resume()
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> loop.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            loop.release()
        }
    }
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                        loop.attach(this@apply, texture, width, height)
                    }

                    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
                        loop.resize(width, height)
                    }

                    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                        loop.detach()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                }
            }
        },
        modifier = modifier.graphicsLayer { this.alpha = alpha.coerceIn(0f, 1f) }
    )
}
