package top.tcraft.launcher.ui.components

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.Lang
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.TclColors

data class ImportPanelState(
    val title: String = "正在导入",
    val target: String = "",
    val step: String = "准备中",
    val done: Int = 0,
    val total: Int = 0,
    val note: String = "",
    val finished: Boolean = false,
    val failed: Boolean = false
)

// Global left-side import drawer; pages push step text and counters only.
object ImportUI {
    var state by mutableStateOf<ImportPanelState?>(null)
        private set

    val busy: Boolean
        get() = state?.let { !it.finished } ?: false

    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private var generation = 0

    fun begin(title: String, target: String, total: Int = 0) {
        generation++
        val gen = generation
        handler.post {
            if (gen == generation) {
                state = ImportPanelState(title = title, target = target, total = total)
            }
        }
    }

    fun progress(step: String, done: Int = 0, total: Int = 0) {
        val gen = generation
        handler.post {
            if (gen != generation) return@post
            val current = state ?: return@post
            if (current.finished) return@post
            state = current.copy(
                step = step,
                done = done.coerceAtLeast(0),
                total = if (total > 0) total else current.total
            )
        }
    }

    fun finish(step: String = "导入完成", note: String = "", after: (() -> Unit)? = null) {
        val gen = generation
        handler.post {
            if (gen != generation) return@post
            val current = state ?: return@post
            state = current.copy(
                step = step,
                note = note,
                done = if (current.total > 0) current.total else current.done,
                finished = true,
                failed = false
            )
        }
        handler.postDelayed({
            if (gen == generation) {
                state = null
                after?.invoke()
            }
        }, 720)
    }

    fun fail(message: String) {
        val gen = generation
        handler.post {
            if (gen != generation) return@post
            val current = state ?: return@post
            state = current.copy(
                step = "导入失败",
                note = message,
                finished = true,
                failed = true
            )
        }
        handler.postDelayed({
            if (gen == generation) state = null
        }, 2200)
    }

    fun close() {
        generation++
        state = null
    }
}

@Composable
fun ImportPanelHost() {
    val current = ImportUI.state
    var lastState by remember { mutableStateOf<ImportPanelState?>(null) }
    LaunchedEffect(current) {
        if (current != null) lastState = current
    }
    val shown = current ?: lastState
    val visible = current != null

    // Swallow the system back gesture while an import task is running.
    BackHandler(enabled = ImportUI.busy) { }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200, easing = LinearEasing)),
        exit = fadeOut(tween(180, easing = LinearEasing))
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.26f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { }
        ) {
            if (shown != null) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val width = minOf(364.dp, maxWidth - 20.dp)
                    AnimatedVisibility(
                        visible = visible,
                        enter = slideInHorizontally(
                            animationSpec = tween(190, easing = FluentOut3),
                            initialOffsetX = { -it }
                        ),
                        exit = slideOutHorizontally(
                            animationSpec = tween(180, easing = FluentOut3),
                            targetOffsetX = { -it }
                        ),
                        modifier = Modifier.align(Alignment.CenterStart)
                    ) {
                        ImportPanelBody(shown, width)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportPanelBody(state: ImportPanelState, width: androidx.compose.ui.unit.Dp) {
    val accent = if (state.failed) TclColors.Red else TclColors.Accent
    val fraction: Float? = when {
        state.finished -> 1f
        state.total > 0 -> (state.done.toFloat() / state.total).coerceIn(0f, 1f)
        else -> null
    }
    Column(
        Modifier
            .width(width)
            .widthIn(max = 364.dp)
            .fillMaxHeight()
            .background(TclColors.DialogBg)
            .border(1.dp, TclColors.Line.copy(alpha = 0.65f))
            .padding(start = 26.dp, end = 26.dp, top = 26.dp, bottom = 24.dp)
    ) {
        TclText(
            state.title,
            23f,
            accent,
            FontWeight.Bold,
            maxLines = 1
        )
        Spacer(Modifier.height(2.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(accent.copy(alpha = 0.18f))
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(96.dp),
            contentAlignment = Alignment.Center
        ) {
            TclLoading(size = 76.dp, color = accent)
        }
        if (state.target.isNotBlank()) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TclText(
                    state.target,
                    13f,
                    TclColors.TextSecondary,
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(12.dp))
        ImportProgressBar(fraction = fraction, finished = state.finished, failed = state.failed)
        Spacer(Modifier.height(16.dp))

        Row(Modifier.fillMaxWidth()) {
            Column(
                Modifier.weight(0.9f),
                horizontalAlignment = Alignment.End
            ) {
                ImportKey(Lang.translate("当前步骤"))
                Spacer(Modifier.height(5.dp))
                ImportKey(Lang.translate("进度"))
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1.7f)) {
                TclText(
                    state.step.ifBlank { Lang.translate("准备中") },
                    12f,
                    TclColors.Text,
                    maxLines = 2,
                    lineHeight = 16f
                )
                Spacer(Modifier.height(5.dp))
                Row {
                    val count = when {
                        state.failed -> ""
                        state.finished && state.total <= 0 -> Lang.translate("完成")
                        state.total > 0 -> "${state.done} / ${state.total}"
                        state.done > 0 -> "${state.done} 个文件"
                        else -> ""
                    }
                    val percent = when {
                        state.failed -> Lang.translate("失败")
                        state.finished -> "100 %"
                        state.total > 0 -> "${(state.done * 100 / state.total).coerceIn(0, 100)} %"
                        else -> ""
                    }
                    if (count.isNotBlank()) {
                        TclText(count, 12f, TclColors.TextSecondary, maxLines = 1)
                    }
                    if (count.isNotBlank() && percent.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                    }
                    if (percent.isNotBlank()) {
                        TclText(
                            percent,
                            12f,
                            if (state.failed) TclColors.Red else TclColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))
        if (state.note.isNotBlank()) {
            TclText(
                state.note,
                11.5f,
                if (state.failed) TclColors.Red else TclColors.TextSecondary,
                lineHeight = 16f
            )
        }
    }
}

@Composable
private fun ImportKey(text: String) {
    TclText(
        text,
        12.5f,
        TclColors.Text.copy(alpha = 0.5f),
        maxLines = 1
    )
}

@Composable
private fun ImportProgressBar(fraction: Float?, finished: Boolean, failed: Boolean) {
    val animated by animateFloatAsState(
        targetValue = fraction ?: 0f,
        animationSpec = tween(160, easing = LinearEasing),
        label = "importBar"
    )
    val brush = if (failed) {
        Brush.horizontalGradient(listOf(TclColors.Red.copy(alpha = 0.7f), TclColors.Red))
    } else {
        Brush.horizontalGradient(listOf(TclColors.AccentLight, TclColors.Accent))
    }
    val transition = rememberInfiniteTransition(label = "importIndeterminate")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing)
        ),
        label = "importPhase"
    )
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(6.dp)
            .background(TclColors.Text.copy(alpha = 0.13f))
    ) {
        if (fraction != null || finished) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animated.coerceIn(0f, 1f))
                    .background(brush)
            )
        } else {
            val segment = 92.dp
            Box(
                Modifier
                    .offset(x = (maxWidth - segment) * phase)
                    .width(segment)
                    .fillMaxHeight()
                    .background(brush)
            )
        }
    }
}
