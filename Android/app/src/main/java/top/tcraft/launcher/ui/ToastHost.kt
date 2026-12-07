package top.tcraft.launcher.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.FluentIn3
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration
import kotlin.math.max

@Composable
fun ToastHost(ui: UiController) {
    Box(Modifier.fillMaxSize().zIndex(5f), contentAlignment = Alignment.BottomEnd) {
        Column(
            Modifier.padding(end = 20.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ui.toasts.forEach { toast ->
                key(toast.id) {
                    ToastItem(toast) { ui.dismissToast(toast.id) }
                }
            }
        }
    }
}

@Composable
private fun ToastItem(toast: ToastMsg, onDismiss: () -> Unit) {
    val dm = LocalDensity.current
    val scope = rememberCoroutineScope()
    val alpha = remember(toast.id) { Animatable(0f) }
    val slide = remember(toast.id) { Animatable(28f) }
    val settle = remember(toast.id) { Animatable(0f) }
    var dragValue by remember(toast.id) { mutableFloatStateOf(0f) }
    var remaining by remember(toast.id) { mutableLongStateOf(toast.durationMs.toLong()) }
    var paused by remember(toast.id) { mutableStateOf(false) }
    var exiting by remember(toast.id) { mutableStateOf(false) }
        var widthPx by remember(toast.id) { mutableFloatStateOf(1f) }

    fun dismiss() {
        if (exiting) return
        exiting = true
        scope.launch {
            val from = dragValue
            if (from != 0f) {
                slide.snapTo(from)
                dragValue = 0f
            }
            launch { alpha.animateTo(0f, tween(animDuration(200, LauncherPrefs.animSpeed), easing = LinearEasing)) }
            launch { slide.animateTo(from + 60f, tween(animDuration(200, LauncherPrefs.animSpeed), easing = FluentIn3)) }
            delay(animDuration(200, LauncherPrefs.animSpeed).toLong())
            onDismiss()
        }
    }

    LaunchedEffect(toast.id) {
        if (LauncherPrefs.animSpeed <= 0) {
            alpha.snapTo(1f)
            slide.snapTo(0f)
            return@LaunchedEffect
        }
        launch { alpha.animateTo(1f, tween(animDuration(260, LauncherPrefs.animSpeed), easing = LinearEasing)) }
        launch { slide.animateTo(0f, tween(animDuration(260, LauncherPrefs.animSpeed), easing = FluentOut3)) }
    }

    LaunchedEffect(toast.pulse) {
        if (toast.pulse == 0 || LauncherPrefs.animSpeed <= 0) return@LaunchedEffect
        paused = true
        slide.snapTo(0f)
        slide.animateTo(-8f, tween(animDuration(70, LauncherPrefs.animSpeed), easing = FluentOut3))
        slide.animateTo(16f, tween(animDuration(70, LauncherPrefs.animSpeed), easing = LinearEasing))
        slide.animateTo(-8f, tween(animDuration(70, LauncherPrefs.animSpeed), easing = FluentOut3))
        slide.animateTo(0f, tween(animDuration(20, LauncherPrefs.animSpeed), easing = LinearEasing))
        paused = false
    }

    LaunchedEffect(toast.id, paused, exiting) {
        if (paused || exiting || remaining <= 0) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (remaining > 0 && !paused && !exiting) {
            withFrameNanos { now ->
                remaining = (remaining - (now - last) / 1_000_000L).coerceAtLeast(0L)
                last = now
            }
        }
        if (remaining <= 0 && !exiting) dismiss()
    }

    val typeColor = when (toast.type) {
        1 -> TclColors.Green
        2 -> TclColors.Orange
        3 -> TclColors.Red
        else -> TclColors.Accent
    }
    val icon = when (toast.type) {
        1 -> top.tcraft.launcher.ui.TclIcons.circle_check
        2 -> top.tcraft.launcher.ui.TclIcons.triangle_alert
        3 -> top.tcraft.launcher.ui.TclIcons.circle_minus
        else -> top.tcraft.launcher.ui.TclIcons.circle_help
    }
    val shape = RoundedCornerShape(8.dp)
    val fraction = (remaining.toFloat() / toast.durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)

    Column(
        Modifier
            .width(IntrinsicSize.Max)
            .widthIn(max = 420.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .graphicsLayer {
                this.alpha = if (exiting) alpha.value else alpha.value *
                    (1f - (dragValue / (widthPx / density)).coerceIn(0f, 1f) * 0.5f)
                translationX = (slide.value + dragValue) * density
            }
            .shadow(14.dp, shape, ambientColor = TclColors.Text.copy(alpha = 0.16f))
            .clip(shape)
    ) {
        Row(
            Modifier
                .background(TclColors.DialogBg.copy(alpha = 0.97f))
                .border(
                    1.dp,
                    TclColors.Line.copy(alpha = 0.55f),
                    RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                )
                .pointerInput(toast.id) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val startX = down.position.x
                        var moved = false
                        paused = true
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val dx = change.position.x - startX
                            if (!moved && dx > 8.dp.toPx()) {
                                moved = true
                            }
                            if (moved) {
                                dragValue = (dx / dm.density).coerceAtLeast(0f)
                                change.consume()
                            }
                            if (!change.pressed) break
                        }
                        paused = false
                        if (moved) {
                            val threshold = max(80.dp.toPx(), widthPx * 0.35f) / dm.density
                            if (dragValue >= threshold || remaining < 300) {
                                dismiss()
                            } else {
                                scope.launch {
                                    settle.snapTo(dragValue)
                                    settle.animateTo(
                                        0f,
                                        tween(animDuration(150, LauncherPrefs.animSpeed), easing = FluentOut3)
                                    ) { dragValue = value }
                                }
                            }
                        }
                    }
                }
                .padding(start = 12.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                TclIcon(icon, 18.dp, typeColor)
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.widthIn(max = 344.dp)) {
                TclText(toast.title, 12.5f, Color(0xFF404040), FontWeight.Bold, lineHeight = 17f)
                if (toast.sub.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    TclText(
                        toast.sub,
                        11.5f,
                        TclColors.TextSecondary,
                        lineHeight = 16f
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            TclIconButton(
                top.tcraft.launcher.ui.TclIcons.x,
                20.dp,
                12.dp,
                TclColors.TextSecondary
            ) { dismiss() }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(Color(0xFFEBEBEB))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(typeColor)
            )
        }
    }
}
