package top.tcraft.launcher.ui.components

import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.theme.BackOut15
import top.tcraft.launcher.ui.theme.BackOut2
import top.tcraft.launcher.ui.theme.FluentOut4
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration
import kotlin.math.abs
import kotlin.math.min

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
    val liquid = remember { LiquidState() }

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
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        while (isActive) {
            liquid.setProgress(overallProgress())
            delay(1000L)
        }
    }
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        var last = 0L
        while (isActive && visible) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (last != 0L) liquid.tick(min(0.05f, (now - last) / 1_000_000_000f))
                last = now
            }
        }
    }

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
            liquid.draw(this, size.toPx())
        }
        TclIcon(TclIcons.layout_list, size * 0.4f, TclColors.AccentPale3)
    }
}

private fun sinF(value: Float): Float = kotlin.math.sin(value.toDouble()).toFloat()

private fun overallProgress(): Float {
    val tasks = InstallManager.tasks
    val active = tasks.filter { it.state == InstallManager.STATE_RUNNING }
    if (active.isNotEmpty()) return active.map { it.progress.coerceIn(0f, 1f) }.average().toFloat()
    if (tasks.any { it.state == InstallManager.STATE_DONE } && !tasks.any { it.state == InstallManager.STATE_FAILED }) return 1f
    return if (tasks.isEmpty()) 1f else 0f
}

private class LiquidState {
    private var frame by mutableLongStateOf(0L)
    private var target = 0f
    private var level = 0f
    private var slosh = 0f
    private var sloshVelocity = 0f
    private var phase = 0f

    fun setProgress(value: Float) {
        val p = value.coerceIn(0f, 1f)
        val delta = p - target
        if (abs(delta) > 0.0005f) sloshVelocity += delta * 22f
        target = p
    }

    fun tick(dt: Float) {
        level += (target - level) * min(1f, dt * 7f)
        sloshVelocity += (-34f * slosh - 5.4f * sloshVelocity) * dt
        slosh += sloshVelocity * dt
        phase += dt * 3.1f
        frame++
    }

    fun draw(scope: DrawScope, side: Float) {
        frame
        val density = side / 40f
        val surface = side * (1f - level)
        if (surface >= side) return
        val amp = min(3.4f, 1f + abs(slosh) * 2.2f) * density
        val sway = (sinF(phase * 0.7f) * 1.2f + slosh * 6f) * density
        scope.fillWave(
            side, surface - 1.4f * density + sinF(phase * 0.9f) * 0.8f * density,
            amp * 1.35f, phase * 0.72f, 1.1f, Color.White.copy(alpha = 0.15f), sway * 0.7f, density
        )
        scope.fillWave(
            side, surface, amp, phase, 1.45f,
            Color.White.copy(alpha = 0.34f), sway, density
        )
    }

    private fun DrawScope.fillWave(
        side: Float,
        baseY: Float,
        amp: Float,
        ph: Float,
        freqScale: Float,
        color: Color,
        sway: Float,
        density: Float
    ) {
        val path = Path()
        path.moveTo(-2f * density, side + 2f * density)
        val step = maxOf(1.5f * density, side / 24f)
        var x = -2f * density
        while (x <= side + 2f * density) {
            val t = x / side
            val y = baseY +
                amp * sinF(t * 2f * Math.PI.toFloat() * freqScale + ph) +
                amp * 0.55f * sinF(t * 2f * Math.PI.toFloat() * freqScale * 1.8f - ph * 1.2f) +
                sway * sinF(t * Math.PI.toFloat())
            path.lineTo(x, maxOf(-2f * density, y))
            x += step
        }
        path.lineTo(side + 2f * density, side + 2f * density)
        path.close()
        drawPath(path, color)
    }
}
