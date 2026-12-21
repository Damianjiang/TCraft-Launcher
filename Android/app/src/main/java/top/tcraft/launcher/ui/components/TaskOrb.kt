package top.tcraft.launcher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.theme.BackOut15
import top.tcraft.launcher.ui.theme.BackOut2
import top.tcraft.launcher.ui.theme.FluentOut4
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration

// Mirrors MainWindow.extraButton + taskProgressArc from the desktop build:
// a 40dp accent circle, accentPale3 list glyph, and a 2dp white progress arc.
@Composable
fun TaskOrb(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    visible: Boolean = true
) {
    val appear = remember { Animatable(0f) }
    val press = remember { Animatable(1f) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    LaunchedEffect(visible) {
        if (visible) {
            appear.animateTo(1f, tween(animDuration(220, LauncherPrefs.animSpeed), easing = BackOut2))
        } else {
            appear.animateTo(0f, tween(animDuration(140, LauncherPrefs.animSpeed)))
        }
    }
    LaunchedEffect(pressed) {
        if (pressed) {
            press.animateTo(0.85f, tween(animDuration(800, LauncherPrefs.animSpeed), easing = FluentOut4))
        } else {
            press.animateTo(1f, tween(animDuration(300, LauncherPrefs.animSpeed), easing = BackOut15))
        }
    }

    // Desktop uses Tasks.overall(): average of running tasks, 1 when all done.
    val progress by animateFloatAsState(
        targetValue = overallProgress(),
        animationSpec = tween(animDuration(220, LauncherPrefs.animSpeed)),
        label = "taskOrbProgress"
    )

    Box(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = appear.value * press.value
                scaleY = appear.value * press.value
                alpha = appear.value
            }
            .shadow(10.dp, CircleShape)
            .clip(CircleShape)
            .background(TclColors.Accent)
            .clickable(interactionSource = interaction, indication = null, enabled = visible, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(size)) {
            val stroke = 2.dp.toPx()
            val arcSize = androidx.compose.ui.geometry.Size(
                this.size.width - stroke * 2f,
                this.size.height - stroke * 2f
            )
            drawArc(
                color = Color.White.copy(alpha = 0.9f),
                startAngle = 90f,
                sweepAngle = -360f * progress.coerceIn(0.02f, 1f),
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(stroke, stroke),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Butt)
            )
        }
        TclIcon(TclIcons.layout_list, size * 0.4f, TclColors.AccentPale3)
    }
}

private fun overallProgress(): Float {
    val tasks = InstallManager.tasks
    val active = tasks.filter { it.state == InstallManager.STATE_RUNNING }
    if (active.isNotEmpty()) return active.map { it.progress.coerceIn(0f, 1f) }.average().toFloat()
    if (tasks.any { it.state == InstallManager.STATE_DONE } && !tasks.any { it.state == InstallManager.STATE_FAILED }) return 1f
    return if (tasks.isEmpty()) 1f else 0f
}
