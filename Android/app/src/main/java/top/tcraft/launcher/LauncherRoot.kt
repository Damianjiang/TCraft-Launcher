package top.tcraft.launcher

import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import top.tcraft.launcher.ui.LauncherApp
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.WindowMode

@Composable
fun LauncherRoot(activity: ComponentActivity) {
    var ready by remember { mutableStateOf(false) }
    var showBoot by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val startedAt = SystemClock.elapsedRealtime()
        LauncherPrefs.init(activity)
        AccountStore.init(activity)
        InstanceStore.init(activity)
        InstanceConfig.init(activity)
        FavoriteStore.init(activity)
        HistoryStore.init(activity)
        LinkStore.init(activity)
        AppLog.init(activity)
        WindowMode.apply(activity)
        val elapsed = SystemClock.elapsedRealtime() - startedAt
        if (elapsed < 200L) delay(200L - elapsed)
        ready = true
    }

    LaunchedEffect(ready) {
        if (ready) {
            delay(16L)
            showBoot = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (ready) {
            LauncherApp(startWithIntro = false)
        }
        AnimatedVisibility(
            visible = showBoot,
            enter = fadeIn(tween(0)),
            exit = fadeOut(tween(190, easing = LinearEasing))
        ) {
            BootScreen()
        }
    }
}

@Composable
private fun BootScreen() {
    val pulse = rememberInfiniteTransition(label = "bootPulse")
    val progress by pulse.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(980, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bootProgress"
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF151A21), Color(0xFF1D232B), Color(0xFF141920))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.padding(horizontal = 42.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(R.drawable.logo),
                contentDescription = "TCraft Launcher",
                modifier = Modifier.size(92.dp)
            )
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "TCraftLauncher",
                    color = Color(0xFFF4F6F8),
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.2.sp
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    "启动中",
                    color = Color(0xFFB8C1CB),
                    fontSize = 13.sp,
                    letterSpacing = 1.5.sp
                )
            }
            Spacer(Modifier.height(26.dp))
            Box(
                Modifier
                    .width(184.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.10f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(TclColors.Accent.copy(alpha = 0.35f), TclColors.Accent)
                            )
                        )
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "正在载入配置与账户",
                color = Color(0xFF85909C),
                fontSize = 11.sp
            )
        }
        Text(
            "v${BuildConfig.VERSION_NAME}",
            color = Color(0xFF6E7883),
            fontSize = 10.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 22.dp)
        )
    }
}
