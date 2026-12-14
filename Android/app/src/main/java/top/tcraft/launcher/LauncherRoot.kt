package top.tcraft.launcher

import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.tcraft.launcher.ui.LauncherApp

@Composable
fun LauncherRoot(activity: ComponentActivity) {
    var ready by remember { mutableStateOf(false) }
    var mainReady by remember { mutableStateOf(false) }
    var bootVisible by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(0.04f) }
    var status by remember { mutableStateOf("准备 TCL 启动器中…") }
    var detail by remember { mutableStateOf("读取本地配置") }

    LaunchedEffect(Unit) {
        progress = 0.10f
        status = "载入账户与实例…"
        detail = "账户列表 / 实例列表"
        val started = SystemClock.elapsedRealtime()
        withContext(Dispatchers.IO) {
            coroutineScope {
                val accounts = async { runCatching { AccountStore.init(activity) } }
                val instances = async { runCatching { InstanceStore.init(activity) } }
                val config = async { runCatching { InstanceConfig.init(activity) } }
                val logs = async { runCatching { AppLog.init(activity) } }

                accounts.await().onFailure { AppLog.log("Startup", "AccountStore init failed: ${it.message}") }
                withContext(Dispatchers.Main) {
                    progress = 0.34f
                    status = "正在载入账户…"
                    detail = AccountStore.accounts.size.toString() + " 个账户"
                }
                instances.await().onFailure { AppLog.log("Startup", "InstanceStore init failed: ${it.message}") }
                withContext(Dispatchers.Main) {
                    progress = 0.52f
                    status = "正在载入实例…"
                    detail = InstanceStore.instances.size.toString() + " 个实例"
                }
                config.await().onFailure { AppLog.log("Startup", "InstanceConfig init failed: ${it.message}") }
                logs.await().onFailure { AppLog.log("Startup", "AppLog init failed: ${it.message}") }
                withContext(Dispatchers.Main) {
                    progress = 0.68f
                    status = "正在检查游戏目录…"
                    detail = "文件夹列表 / 本地版本"
                }
                runCatching { GameFolders.init(activity) }
                    .onFailure { AppLog.log("Startup", "GameFolders init failed: ${it.message}") }
            }
        }
        progress = 0.82f
        status = "正在打开主界面…"
        detail = GameFolders.current.ifBlank {
            GamePaths.root(activity).absolutePath
        }
        ready = true
        AppLog.log("Startup", "Data ready in ${SystemClock.elapsedRealtime() - started}ms")
        withContext(Dispatchers.IO) {
            // Large custom fonts must not block the first frame; Compose refreshes when done.
            runCatching { TclFonts.refresh(activity) }
            runCatching { FavoriteStore.init(activity) }
            runCatching { HistoryStore.init(activity) }
            runCatching { LinkStore.init(activity) }
        }
        delay(1800L)
        withContext(Dispatchers.IO) { runCatching { MusicPlayer.init(activity) } }
    }

    LaunchedEffect(mainReady) {
        if (!mainReady) return@LaunchedEffect
        progress = 0.99f
        status = "启动完成"
        detail = ""
        delay(120L)
        bootVisible = false
        activity.reportFullyDrawn()
        AppLog.log(
            "Startup",
            "UI ready in ${SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()}ms"
        )
    }

    Box(Modifier.fillMaxSize()) {
        if (ready) {
            LauncherApp(startWithIntro = false, onFirstFrame = { mainReady = true })
        }
        AnimatedVisibility(
            visible = bootVisible,
            exit = fadeOut(tween(140, easing = LinearEasing))
        ) {
            BootScreen(progress, status, detail)
        }
    }
}

@Composable
private fun BootScreen(progress: Float, status: String, detail: String) {
    val shown by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(320, easing = LinearEasing),
        label = "bootProgress"
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF141920))
            .pointerInput(Unit) { detectTapGestures(onTap = {}) },
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .padding(horizontal = 18.dp)
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .height(168.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Color(0xFFFBFBFB))
                .border(1.dp, Color(0xFFE3E6EA), RoundedCornerShape(13.dp))
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.logo),
                contentDescription = "TCraft Launcher",
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    Lang.translate("TCraft Launcher"),
                    color = Color(0xFF343D4A),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        Lang.translate(status),
                        color = Color(0xFF737373),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        Lang.translate("${(shown * 100f).toInt()}%"),
                        color = Color(0xFF737373),
                        fontSize = 11.sp
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    Lang.translate(detail),
                    color = Color(0xFF8C8C8C),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(11.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFE6E8EB))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(shown)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF1370F3))
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    Lang.translate("v${BuildConfig.VERSION_NAME}"),
                    color = Color(0xFF8C8C8C),
                    fontSize = 9.5.sp
                )
            }
        }
    }
}
