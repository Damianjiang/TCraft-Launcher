package top.tcraft.launcher

import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import top.tcraft.launcher.ui.LauncherApp

@Composable
fun LauncherRoot(activity: ComponentActivity) {
    // Compose the home screen first; load data in parallel in the background.
    LaunchedEffect(Unit) {
        val started = SystemClock.elapsedRealtime()
        withContext(Dispatchers.IO) {
            coroutineScope {
                val accounts = async { runCatching { AccountStore.init(activity) } }
                val instances = async { runCatching { InstanceStore.init(activity) } }
                val config = async { runCatching { InstanceConfig.init(activity) } }
                val logs = async { runCatching { AppLog.init(activity) } }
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
                logs.await().onFailure {
                    AppLog.log("Startup", "AppLog init failed: ${it.message}")
                }
                folders.await().onFailure {
                    AppLog.log("Startup", "GameFolders init failed: ${it.message}")
                }
            }
            // Fonts and local stores are not needed for the first frame.
            runCatching { TclFonts.refresh(activity) }
            runCatching { FavoriteStore.init(activity) }
            runCatching { HistoryStore.init(activity) }
            runCatching { LinkStore.init(activity) }
            runCatching { MusicPlayer.init(activity) }
        }
        AppLog.log("Startup", "Data ready in ${SystemClock.elapsedRealtime() - started}ms")
    }

    LauncherApp(
        startWithIntro = false,
        onFirstFrame = { activity.reportFullyDrawn() }
    )
}