package top.tcraft.launcher.ui.pages

import android.graphics.Color.HSVToColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import top.tcraft.launcher.ui.LocalUi
import top.tcraft.launcher.ui.components.LocalTclDialogAnim
import top.tcraft.launcher.ui.components.LocalTclDialogDismiss
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclDialogWindow
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.tclDialogTransform
import top.tcraft.launcher.ui.theme.TclColors

@Composable
fun DontClickDialog(onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    TclDialogWindow(onDismiss = onDismiss) {
        val dismiss = LocalTclDialogDismiss.current
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 520.dp)
                    .tclDialogTransform(LocalTclDialogAnim.current)
                    .shadow(
                        20.dp,
                        RoundedCornerShape(12.dp),
                        ambientColor = TclColors.Text.copy(alpha = 0.32f),
                        spotColor = TclColors.Text.copy(alpha = 0.32f)
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .background(TclColors.DialogBg)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                TclText("千万别点", 18f, TclColors.Text, FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                TclText("三个按钮一模一样… 挑一个？", 13f, TclColors.TextSecondary)
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    for (i in 0..2) {
                        if (i > 0) Spacer(Modifier.width(12.dp))
                        TclButton(
                            "真点啊",
                            if (i == 1) TclButtonType.Red else TclButtonType.Normal,
                            Modifier.height(34.dp)
                        ) {
                            dismiss()
                            onPick(i)
                        }
                    }
                }
            }
        }
    }
}

// Full-screen overlay mirroring the three desktop pranks.
@Composable
fun DontClickEffectHost() {
    val ui = LocalUi.current
    val effect = ui.eggEffect ?: return
    val opacity = remember { Animatable(1f) }
    var hue by remember { mutableStateOf(0f) }
    LaunchedEffect(effect) {
        val name = when (effect) {
            0 -> "bro，这可是闪光弹啊！"
            1 -> "哎哟 白屏了"
            else -> "彩虹攻击 ——"
        }
        ui.toast(name, "别慌 几秒就好")
        when (effect) {
            0 -> {
                opacity.snapTo(1f)
                opacity.animateTo(0f, tween(1400))
            }
            1 -> {
                opacity.snapTo(0.94f)
                delay(1100)
                opacity.animateTo(0f, tween(1900))
            }
            else -> {
                opacity.snapTo(0.72f)
                repeat(18) { i ->
                    hue = (i * 37f + (0..23).random()) % 360f
                    delay(110)
                }
                opacity.animateTo(0f, tween(2200))
            }
        }
        ui.clearEgg()
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = opacity.value }
            .background(
                if (effect == 2) Brush.linearGradient(rainbowColors(hue))
                else SolidColor(Color.White)
            )
    )
}

private fun rainbowColors(shift: Float): List<Color> =
    (0..6).map { i ->
        Color(HSVToColor(floatArrayOf((shift + i * 60f) % 360f, 0.8f, 1f)))
    }
