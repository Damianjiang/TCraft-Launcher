package top.tcraft.launcher

import android.graphics.drawable.ColorDrawable
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import top.tcraft.launcher.ui.LauncherApp
import top.tcraft.launcher.ui.theme.FxEaseBoth

@Composable
fun LauncherRoot(activity: ComponentActivity) {
    var dataReady by remember { mutableStateOf(false) }
    var splashGone by remember { mutableStateOf(false) }
    var introTick by remember { mutableIntStateOf(0) }
    val splashAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        val started = SystemClock.elapsedRealtime()
        withContext(Dispatchers.IO) {
            coroutineScope {
                val accounts = async { runCatching { AccountStore.init(activity) } }
                val instances = async { runCatching { InstanceStore.init(activity) } }
                val config = async { runCatching { InstanceConfig.init(activity) } }
                val folders = async { runCatching { GameFolders.init(activity) } }

                accounts.await().onFailure {
                    AppLog.log("Startup", "AccountStore init failed: ${it.message}")
                }
                instances.await().onFailure {
                    AppLog.log("Startup", "InstanceStore init failed: ${it.message}")
                }
                config.await().onFailure {
                    AppLog.log("Startup", "InstanceConfig init failed: ${it.message}")
                }
                folders.await().onFailure {
                    AppLog.log("Startup", "GameFolders init failed: ${it.message}")
                }
            }
            runCatching { TclFonts.refresh(activity) }
            runCatching { FavoriteStore.init(activity) }
            runCatching { HistoryStore.init(activity) }
            runCatching { LinkStore.init(activity) }
            runCatching { MusicPlayer.init(activity) }
        }
        AppLog.log("Startup", "Data ready in ${SystemClock.elapsedRealtime() - started}ms")
        dataReady = true
    }

    LaunchedEffect(dataReady) {
        if (!dataReady || splashGone) return@LaunchedEffect
        withFrameNanos { }
        // Prevent the XML window-background logo from ghosting behind the intro.
        activity.window.setBackgroundDrawable(
            ColorDrawable(android.graphics.Color.parseColor("#1B1F26"))
        )
        withFrameNanos { }
        // Fade the splash logo out over 180 ms before revealing and animating the main UI.
        splashAlpha.animateTo(0f, tween(180, easing = FxEaseBoth))
        splashGone = true
        introTick = 1
    }

    Box(Modifier.fillMaxSize()) {
        LauncherApp(
            startWithIntro = true,
            onFirstFrame = { activity.reportFullyDrawn() },
            playIntroTrigger = introTick
        )
        if (!splashGone) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = splashAlpha.value }
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xFF151A21),
                            0.5f to Color(0xFF1D232B),
                            1f to Color(0xFF141920)
                        )
                    )
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.logo),
                    contentDescription = null,
                    modifier = Modifier.size(92.dp)
                )
            }
        }
    }
}
