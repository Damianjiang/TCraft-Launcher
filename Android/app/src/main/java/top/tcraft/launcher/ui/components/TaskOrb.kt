package top.tcraft.launcher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.TclColors

@Composable
fun TaskOrb(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 40.dp,
    visible: Boolean = true
) {
    val progress by animateFloatAsState(
        targetValue = InstallManager.progress.coerceIn(0f, 1f),
        animationSpec = tween(260),
        label = "taskOrbProgress"
    )
    val appear by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            if (visible) 220 else 140,
            easing = if (visible) top.tcraft.launcher.ui.theme.BackOut15 else androidx.compose.animation.core.LinearEasing
        ),
        label = "taskOrbAppear"
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press = remember { Animatable(1f) }
    LaunchedEffect(pressed) {
        if (pressed) press.animateTo(0.86f, tween(90))
        else press.animateTo(1f, tween(180, easing = FluentOut3))
    }
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = appear * press.value
                scaleY = appear * press.value
                alpha = appear
            }
            .clip(CircleShape)
            .background(TclColors.Accent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = visible,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        TclIcon(
            TclIcons.layout_list,
            size * 0.45f,
            Color.White
        )
        Canvas(Modifier.size(size * 0.9f)) {
            val stroke = 1.8.dp.toPx()
            drawArc(
                color = Color.White.copy(alpha = 0.95f),
                startAngle = -90f,
                sweepAngle = -360f * progress.coerceAtLeast(0.02f),
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(stroke / 2f, stroke / 2f),
                size = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
    }
}
