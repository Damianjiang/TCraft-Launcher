package top.tcraft.launcher.ui.components

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File

private class VideoLoop(context: Context, file: File) {
    val player = MediaPlayer()
    private var surface: Surface? = null
    private var prepared = false

    init {
        player.setDataSource(file.absolutePath)
        player.isLooping = true
        player.setVolume(0f, 0f)
        player.setOnPreparedListener {
            prepared = true
            if (surface != null) runCatching { player.start() }
        }
        player.setOnErrorListener { _, _, _ -> true }
        player.prepareAsync()
    }

    fun attach(texture: SurfaceTexture) {
        val next = Surface(texture)
        surface?.release()
        surface = next
        runCatching {
            player.setSurface(next)
            if (prepared) player.start()
        }
    }

    fun detach() {
        runCatching { player.setSurface(null) }
        surface?.release()
        surface = null
    }

    fun release() {
        runCatching { player.stop() }
        runCatching { player.release() }
        surface?.release()
        surface = null
    }
}

@Composable
fun VideoWallpaperView(file: File, alpha: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val loop = remember(file.absolutePath) { VideoLoop(context, file) }
    DisposableEffect(loop) {
        onDispose { loop.release() }
    }
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                        loop.attach(texture)
                    }

                    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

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
