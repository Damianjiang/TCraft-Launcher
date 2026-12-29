package top.tcraft.launcher.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.hoverable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.LauncherPerformance
import top.tcraft.launcher.PickaxeStage
import top.tcraft.launcher.Haptics
import top.tcraft.launcher.R
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.theme.BackOut2
import top.tcraft.launcher.ui.theme.BackOut15
import top.tcraft.launcher.ui.theme.BarGrowCurve
import top.tcraft.launcher.ui.theme.CardShape
import top.tcraft.launcher.ui.theme.FluentIn2
import top.tcraft.launcher.ui.theme.FluentOut2
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.FluentOut4
import top.tcraft.launcher.ui.theme.FxEaseIn
import top.tcraft.launcher.ui.theme.FxEaseOut
import top.tcraft.launcher.ui.theme.LeftItemEnterCurve
import top.tcraft.launcher.ui.theme.RightItemEnterCurve
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration
import top.tcraft.launcher.ui.theme.tclText
import kotlin.math.roundToInt

class PageMotionState {
    val phase = mutableIntStateOf(0)
    val exitClock = Animatable(0f)
    val enterClock = Animatable(0f)
    var exitSpanBase = 110f
    var enterSpanBase = 600f
    var interruptEnterBaseMs = -1f
    var sidebarCounter: (() -> Int)? = null
}

val LocalPageMotion = compositionLocalOf<PageMotionState?> { null }
val LocalPageEnterEnabled = compositionLocalOf { true }
val LocalInsidePageBlock = compositionLocalOf { false }

private fun sidebarItemDelayBaseMs(index: Int): Float {
    var d = 0
    val n = index.coerceAtLeast(0)
    repeat(n) { d += maxOf(15 - it, 7) * 2 }
    return d.toFloat()
}

suspend fun runPageTransition(
    motion: PageMotionState,
    speed: Int,
    exitSpanBase: Float,
    commit: () -> Unit
) {
    motion.exitSpanBase = exitSpanBase
    val prevPhase = motion.phase.value
    val fromExitP = motion.exitClock.value.coerceIn(0f, 1f)
    val interruptEnterMs = motion.enterClock.value * motion.enterSpanBase

    if (prevPhase != 2) {
        motion.interruptEnterBaseMs = if (prevPhase == 3) interruptEnterMs else -1f
        if (prevPhase != 1) motion.exitClock.snapTo(0f)
        motion.phase.value = 1
        val dur = animDuration(exitSpanBase.roundToInt(), speed).coerceAtLeast(1)
        val startP = if (prevPhase == 1) fromExitP else 0f
        motion.exitClock.animateTo(
            1f,
            tween(((1f - startP) * dur).toInt().coerceAtLeast(1), easing = LinearEasing)
        )
    }

    motion.phase.value = 2
    motion.interruptEnterBaseMs = -1f
    commit()
    withFrameNanos { }
    delay(animDuration(30, speed).toLong())

    val sideCount = motion.sidebarCounter?.invoke() ?: 0
    val sideSpan = if (sideCount > 0) sidebarItemDelayBaseMs(sideCount - 1) + 300f else 0f
    val spanBase = maxOf(600f, sideSpan)
    motion.enterSpanBase = spanBase
    motion.enterClock.snapTo(0f)
    motion.phase.value = 3
    motion.enterClock.animateTo(
        1f,
        tween(animDuration(spanBase.roundToInt(), speed).coerceAtLeast(1), easing = LinearEasing)
    )
    motion.phase.value = 0
}

fun Modifier.pageTransitionInputBlock(motion: PageMotionState?): Modifier =
    if (motion == null) this else pointerInput(motion) {
        awaitEachGesture {
            val pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial
            while (true) {
                val event = awaitPointerEvent(pass)
                if (motion.phase.value != 0) event.changes.forEach { it.consume() }
                if (event.changes.none { it.pressed }) break
            }
        }
    }

@Composable
fun PageEnterBlock(
    index: Int,
    modifier: Modifier = Modifier,
    rise: Float = 16f,
    content: @Composable BoxScope.() -> Unit
) {
    val inBlock = LocalInsidePageBlock.current
    if (index < 0 || inBlock) {
        Box(modifier, content = content)
        return
    }
    val motion = LocalPageMotion.current
    val enabled = LocalPageEnterEnabled.current
    if (motion == null || !enabled) {
        Box(modifier, content = content)
        return
    }
    val risePx = with(LocalDensity.current) { rise.dp.toPx() }
    val exitShiftPx = with(LocalDensity.current) { 6.dp.toPx() }
    val layer = Modifier.graphicsLayer {
        val m = motion
        when (m.phase.value) {
            1 -> {
                val u = m.exitClock.value.coerceIn(0f, 1f)
                val t = u * m.exitSpanBase
                val d = 15f * index.coerceIn(0, 4)
                val localU = ((t - d) / 70f).coerceIn(0f, 1f)
                val startA: Float
                val startY: Float
                if (m.interruptEnterBaseMs >= 0f) {
                    val it = m.interruptEnterBaseMs
                    val id = minOf(index.coerceAtLeast(0), 10) * 25f
                    startA = FluentOut2.transform(((it - id) / 100f).coerceIn(0f, 1f))
                    startY = -risePx * (1f - RightItemEnterCurve.transform(((it - id) / 350f).coerceIn(0f, 1f)))
                } else {
                    startA = 1f
                    startY = 0f
                }
                alpha = startA * (1f - localU)
                translationY = startY + (-exitShiftPx - startY) * localU
            }
            2 -> {
                alpha = 0f
                translationY = -risePx
            }
            3 -> {
                val t = m.enterClock.value * m.enterSpanBase
                val d = minOf(index.coerceAtLeast(0), 10) * 25f
                alpha = FluentOut2.transform(((t - d) / 100f).coerceIn(0f, 1f))
                val move = RightItemEnterCurve.transform(((t - d) / 350f).coerceIn(0f, 1f))
                translationY = -risePx * (1f - move)
            }
            else -> {
                alpha = 1f
                translationY = 0f
            }
        }
    }
    CompositionLocalProvider(LocalInsidePageBlock provides true) {
        Box(modifier.then(layer), content = content)
    }
}

val LocalSidebarItemCounter = compositionLocalOf<CascadeCounter?> { null }
class SidebarPresence {
    var count by mutableIntStateOf(0)
}
val LocalSidebarPresence = compositionLocalOf<SidebarPresence?> { null }
val LocalSidebarHoverLocked = compositionLocalOf { false }

fun sidebarItemDelayMs(index: Int, speed: Int): Int {
    return animDuration(sidebarItemDelayBaseMs(index).roundToInt(), speed)
}

@Composable
fun SidebarItemMotion(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val presence = LocalSidebarPresence.current
    val counter = LocalSidebarItemCounter.current
    val index = remember(counter) { counter?.next() ?: -1 }
    DisposableEffect(presence) {
        presence?.let { it.count += 1 }
        onDispose {
            presence?.let { if (it.count > 0) it.count -= 1 }
        }
    }
    val motion = LocalPageMotion.current
    if (index < 0 || motion == null) {
        Box(modifier, content = content)
        return
    }
    val slidePx = with(LocalDensity.current) { 25.dp.toPx() }
    val exitShiftPx = with(LocalDensity.current) { 6.dp.toPx() }
    val layer = Modifier.graphicsLayer {
        val m = motion
        when (m.phase.value) {
            1 -> {
                val t = m.exitClock.value * m.exitSpanBase
                val cnt = maxOf(presence?.count ?: 1, 1)
                val d = kotlin.math.round(70.0 / cnt * index.coerceAtLeast(0)).toFloat()
                val localU = ((t - d) / 50f).coerceIn(0f, 1f)
                val startA: Float
                val startX: Float
                if (m.interruptEnterBaseMs >= 0f) {
                    val it = m.interruptEnterBaseMs
                    val id = sidebarItemDelayBaseMs(index)
                    startA = FluentOut2.transform(((it - id) / 100f).coerceIn(0f, 1f))
                    startX = -slidePx * (1f - LeftItemEnterCurve.transform(((it - id) / 300f).coerceIn(0f, 1f)))
                } else {
                    startA = 1f
                    startX = 0f
                }
                alpha = startA * (1f - localU)
                translationX = startX + (-exitShiftPx - startX) * localU
            }
            2 -> {
                alpha = 0f
                translationX = -slidePx
            }
            3 -> {
                val t = m.enterClock.value * m.enterSpanBase
                val d = sidebarItemDelayBaseMs(index)
                alpha = FluentOut2.transform(((t - d) / 100f).coerceIn(0f, 1f))
                val move = LeftItemEnterCurve.transform(((t - d) / 300f).coerceIn(0f, 1f))
                translationX = -slidePx * (1f - move)
            }
            else -> {
                alpha = 1f
                translationX = 0f
            }
        }
    }
    Box(modifier.then(layer), content = content)
}

@Stable
class SidebarCoverState {
    val width = Animatable(0f)
    private val reports = mutableStateMapOf<String, Float>()

    fun report(slot: String, px: Float) {
        reports[slot] = px
    }

    fun clear(slot: String) {
        reports.remove(slot)
    }

    fun target(slot: String): Float? = reports[slot]
}

val LocalSidebarCover = compositionLocalOf<SidebarCoverState?> { null }
val LocalSidebarCoverSlot = compositionLocalOf<String?> { null }
val LocalInSidebar = compositionLocalOf { false }

class CascadeCounter(private val start: Int = 0, private val maxAnimated: Int = 24) {
    private var index = start - 1
    fun next(): Int {
        index += 1
        return if (index - start < maxAnimated) index else -1
    }
}

val LocalCascadeCounter = compositionLocalOf<CascadeCounter?> { null }
val LocalSidebarOnRight = compositionLocalOf { false }
private val LocalCompactSidebarClose = compositionLocalOf<(() -> Unit)?> { null }

@Composable
fun AutoCascadeContent(resetKey: Any? = Unit, start: Int = 0, content: @Composable () -> Unit) {
    val counter = remember(resetKey, start) { CascadeCounter(start) }
    CompositionLocalProvider(LocalCascadeCounter provides counter) {
        content()
    }
}

@Composable
fun AnimatedSectionHost(
    section: String,
    modifier: Modifier = Modifier,
    content: @Composable (String) -> Unit
) {
    val motion = remember { PageMotionState() }
    var shown by remember { mutableStateOf(section) }

    LaunchedEffect(section) {
        if (section == shown) {
            if (motion.phase.value != 0) {
                motion.interruptEnterBaseMs = -1f
                motion.phase.value = 0
            }
            return@LaunchedEffect
        }
        val speed = LauncherPrefs.animSpeed
        if (speed <= 0) {
            motion.phase.value = 0
            shown = section
            return@LaunchedEffect
        }
        runPageTransition(motion, speed, exitSpanBase = 130f) {
            shown = section
        }
    }

    Box(modifier.clipToBounds().pageTransitionInputBlock(motion)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (motion.phase.value == 2) 0f else 1f }
        ) {
            key(shown) {
                CompositionLocalProvider(
                    LocalPageMotion provides motion,
                    LocalPageEnterEnabled provides true,
                    LocalInsidePageBlock provides false,
                    LocalSidebarItemCounter provides null,
                    LocalCascadeCounter provides remember { CascadeCounter(0, 24) }
                ) {
                    Box(Modifier.fillMaxSize()) {
                        content(shown)
                    }
                }
            }
        }
    }
}

@Composable
fun TclExpand(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val speed = LauncherPrefs.animSpeed
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (speed <= 0) {
            androidx.compose.animation.EnterTransition.None
        } else {
            expandVertically(
                animationSpec = tween(animDuration(180, speed).coerceAtLeast(1), easing = FxEaseOut),
                expandFrom = Alignment.Top
            )
        },
        exit = if (speed <= 0) {
            androidx.compose.animation.ExitTransition.None
        } else {
            shrinkVertically(
                animationSpec = tween(animDuration(150, speed).coerceAtLeast(1), easing = FxEaseIn),
                shrinkTowards = Alignment.Top
            )
        },
        content = { content() }
    )
}

private class PressSpec(val start: Float, val target: Float, val mode: Int)

private fun pressSpecScale(p: Float, spec: PressSpec): Float {
    val t = p.coerceIn(0f, 1f)
    return when (spec.mode) {
        1 -> (spec.start + (spec.target - spec.start) * PickaxeStage.fluentOut(5.0, (t * 8.75f).coerceAtMost(1f).toDouble()) -
            0.01 * PickaxeStage.fluentOut(3.0, t.toDouble())).toFloat()
        2 -> (spec.start + (spec.target - spec.start) * PickaxeStage.fluentOut(4.0, t.toDouble())).toFloat()
        3 -> (spec.start + (1f - spec.start) * PickaxeStage.fluentOut(3.0, t.toDouble())).toFloat()
        4 -> (spec.start + (1.05 - spec.start) * PickaxeStage.easeBackP(2.0, t.toDouble()) -
            0.05 * PickaxeStage.fluentOut(4.0, t.toDouble())).toFloat()
        else -> spec.target
    }
}

@Composable
fun Modifier.tclPress(
    pressed: Boolean,
    target: Float,
    popRelease: Boolean = false,
    enabled: Boolean = true
): Modifier {
    val progress = remember { Animatable(1f) }
    var spec by remember {
        mutableStateOf(PressSpec(1f, if (pressed) target else 1f, if (pressed) (if (popRelease) 2 else 1) else 0))
    }
    val speed = LauncherPrefs.animSpeed
    LaunchedEffect(pressed, target, popRelease, enabled, speed) {
        if (!enabled) {
            progress.snapTo(1f)
            spec = PressSpec(1f, 1f, 0)
            return@LaunchedEffect
        }
        if (speed <= 0) {
            val dest = if (pressed) (if (popRelease) target else (target - 0.01f)) else 1f
            progress.snapTo(1f)
            spec = PressSpec(dest, dest, 0)
            return@LaunchedEffect
        }
        val cur = pressSpecScale(progress.value, spec)
        if (!pressed && spec.mode == 0) return@LaunchedEffect
        val mode = when {
            pressed -> if (popRelease) 2 else 1
            popRelease -> 4
            else -> 3
        }
        spec = PressSpec(cur, target, mode)
        progress.snapTo(0f)
        if (mode == 3) delay(animDuration(10, speed).toLong())
        val ms = when (mode) {
            1 -> 700
            2 -> 400
            4 -> 250
            else -> 300
        }
        progress.animateTo(1f, tween(animDuration(ms, speed).coerceAtLeast(1), easing = LinearEasing))
    }
    return graphicsLayer {
        val s = pressSpecScale(progress.value, spec)
        scaleX = s
        scaleY = s
    }
}


@Composable
fun TclIcon(id: Int, size: Dp, tint: Color = TclColors.Text, modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(id),
        contentDescription = null,
        modifier = modifier.size(size),
        tint = tint
    )
}

@Composable
fun TclPic(id: Int, size: Dp, modifier: Modifier = Modifier, alpha: Float = 1f) {
    androidx.compose.foundation.Image(
        painter = painterResource(id),
        contentDescription = null,
        modifier = modifier
            .size(size)
            .alpha(alpha)
    )
}

@Composable
fun TclText(
    text: String,
    size: Float,
    color: Color = TclColors.Text,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    lineHeight: Float = size * 1.45f,
    decoration: TextDecoration? = null
) {
    @Suppress("UNUSED_VARIABLE")
    val langRevision = top.tcraft.launcher.Lang.version
    val fontScale = top.tcraft.launcher.TclFonts.fontScale
    val style = remember(size, color, weight, lineHeight, decoration, fontScale) {
        tclText(size, color, weight, lineHeight).copy(textDecoration = decoration)
    }
    Text(
        text = top.tcraft.launcher.Lang.translate(text),
        modifier = modifier,
        style = style,
        maxLines = maxLines,
        overflow = overflow
    )
}

@Composable
fun DialogTitle(text: String) {
    TclText(
        text,
        23f,
        TclColors.AccentDark,
        FontWeight.SemiBold,
        modifier = Modifier.padding(start = 7.dp, end = 70.dp),
        lineHeight = 29f
    )
    Spacer(Modifier.height(9.dp))
    Box(
        Modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(TclColors.AccentDark)
    )
}

@Composable
fun DialogButtons(
    topPadding: Dp = 6.dp,
    endPadding: Dp = 7.dp,
    spacing: Dp = 12.dp,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(top = topPadding, end = endPadding),
        horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
fun Modifier.clickNoRipple(onClick: () -> Unit): Modifier {
    val context = LocalContext.current
    val view = LocalView.current
    val interaction = remember { MutableInteractionSource() }
    return this.clickable(
        interactionSource = interaction,
        indication = null,
        onClick = {
            Haptics.click(context, view)
            onClick()
        }
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    contentPadding: PaddingValues? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onHeaderClick: (() -> Unit)? = null,
    collapsed: Boolean? = null,
    spacing: Dp = 2.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val inBlock = LocalInsidePageBlock.current
    val counter = LocalCascadeCounter.current
    val slot = remember(counter) { if (inBlock || counter == null) -1 else counter.next() }
    val cardInteraction = remember { MutableInteractionSource() }
    val hovered by cardInteraction.collectIsHoveredAsState()
    val speed = LauncherPrefs.animSpeed
    val glowColor = TclColors.Accent.copy(alpha = 0.16f)
    val shineBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.26f),
            0.55f to Color.White.copy(alpha = 0.04f),
            1f to Color.Transparent
        )
    }
    val titleColor by animateColorAsState(
        targetValue = if (hovered) TclColors.AccentText else TclColors.Text,
        animationSpec = tween(animDuration(100, speed), easing = LinearEasing),
        label = "cardTitleColor"
    )
    val body: @Composable () -> Unit = {
        val cardMod = (if (slot >= 0 || inBlock) Modifier else modifier)
            .fillMaxWidth()
            .then(
                if (hovered && !LauncherPerformance.lowMemory()) {
                    Modifier.shadow(
                        elevation = 11.dp,
                        shape = CardShape,
                        clip = false,
                        ambientColor = glowColor,
                        spotColor = glowColor
                    )
                } else Modifier
            )
            .hoverable(cardInteraction)
            .clip(CardShape)
            .background(brush = TclColors.cardBrush, shape = CardShape)
            .border(1.dp, TclColors.CardBorder, CardShape)
        Box(modifier = cardMod) {
            Column(Modifier.fillMaxWidth()) {
                if (title != null) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(
                                if (onHeaderClick != null) {
                                    Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = onHeaderClick
                                    )
                                } else Modifier
                            )
                            .padding(start = 15.dp, end = 15.dp, top = 12.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (leading != null) {
                            leading()
                            Spacer(Modifier.width(8.dp))
                        }
                        TclText(
                            title,
                            13f,
                            titleColor,
                            FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (trailing != null) {
                            Spacer(Modifier.width(8.dp))
                            trailing()
                        }
                        if (collapsed != null) {
                            val chevronAngle by animateFloatAsState(
                                targetValue = if (collapsed) 0f else 180f,
                                animationSpec = tween(animDuration(180, speed).coerceAtLeast(1), easing = FluentOut3),
                                label = "cardChevron"
                            )
                            if (trailing == null) Spacer(Modifier.width(8.dp))
                            TclIcon(
                                TclIcons.chevron_down,
                                14.dp,
                                TclColors.Text,
                                Modifier.rotate(chevronAngle)
                            )
                        }
                    }
                }
                val cardBody: @Composable () -> Unit = {
                    CompositionLocalProvider(LocalCascadeCounter provides null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    contentPadding ?: if (title == null) {
                                        PaddingValues(start = 15.dp, end = 15.dp, top = 14.dp, bottom = 14.dp)
                                    } else {
                                        PaddingValues(start = 15.dp, end = 15.dp, top = 0.dp, bottom = 14.dp)
                                    }
                                ),
                            verticalArrangement = Arrangement.spacedBy(spacing),
                            content = content
                        )
                    }
                }
                if (collapsed != null) {
                    TclExpand(visible = !collapsed) { cardBody() }
                } else {
                    cardBody()
                }
            }
            if (title != null) {
                Canvas(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(topStart = 13.dp, topEnd = 13.dp))
                ) {
                    drawRect(
                        brush = shineBrush,
                        topLeft = Offset.Zero,
                        size = size
                    )
                }
            }
        }
    }
    if (slot >= 0) {
        PageEnterBlock(slot, modifier) { body() }
    } else {
        body()
    }
}

enum class TclButtonType { Normal, Theme, Red, Highlight, Dark }

@Composable
fun TclButton(
    text: String,
    type: TclButtonType = TclButtonType.Normal,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = 34.dp,
    raw: Boolean = false,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val active = (hovered || pressed) && enabled
    val context = LocalContext.current
    val speed = LauncherPrefs.animSpeed
    val baseBg = when (type) {
        TclButtonType.Theme -> TclColors.AccentDark
        TclButtonType.Dark -> TclColors.DarkBtnBg
        else -> TclColors.HalfWhite
    }
    val hoverBg = when (type) {
        TclButtonType.Theme -> TclColors.Accent
        TclButtonType.Dark -> TclColors.DarkBtnHover
        TclButtonType.Red -> TclColors.RedBack
        else -> TclColors.Brush7
    }
    val baseBorder = when (type) {
        TclButtonType.Theme -> Color.Transparent
        TclButtonType.Dark -> Color.White
        TclButtonType.Red -> TclColors.RedDark
        TclButtonType.Highlight -> TclColors.AccentDark
        else -> TclColors.Text
    }
    val hoverBorder = when (type) {
        TclButtonType.Theme -> Color.Transparent
        TclButtonType.Dark -> Color.White
        TclButtonType.Red -> TclColors.Red
        else -> TclColors.Accent
    }
    val baseText = when (type) {
        TclButtonType.Theme, TclButtonType.Dark -> Color.White
        TclButtonType.Red -> TclColors.RedDark
        TclButtonType.Highlight -> TclColors.AccentDark
        else -> TclColors.Text
    }
    val hoverText = when (type) {
        TclButtonType.Theme, TclButtonType.Dark -> Color.White
        TclButtonType.Red -> TclColors.Red
        else -> TclColors.Accent
    }
    val disabledText = when (type) {
        TclButtonType.Theme -> TclColors.AccentPale
        TclButtonType.Dark -> TclColors.AccentPale2
        else -> TclColors.Gray4
    }
    val inMs = animDuration(100, speed).coerceAtLeast(1)
    val outMs = animDuration(if (type == TclButtonType.Theme) 100 else 200, speed).coerceAtLeast(1)
    val bg by animateColorAsState(
        if (active) hoverBg else baseBg,
        tween(if (active) inMs else outMs, easing = FluentOut3),
        label = "btnBg"
    )
    val borderColor by animateColorAsState(
        if (active) hoverBorder else baseBorder,
        tween(if (active) inMs else outMs, easing = LinearEasing),
        label = "btnBorder"
    )
    val textColor by animateColorAsState(
        if (active) hoverText else baseText,
        tween(if (active) inMs else outMs, easing = LinearEasing),
        label = "btnText"
    )
    Box(
        modifier = modifier
            .heightIn(min = minHeight)
            .widthIn(min = 64.dp)
            .tclPress(pressed, 0.955f, popRelease = false, enabled = enabled)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .then(
                if (type != TclButtonType.Theme) {
                    Modifier.border(1.dp, if (enabled) borderColor else TclColors.Gray4, RoundedCornerShape(4.dp))
                } else Modifier
            )
            .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
                Haptics.click(context)
                onClick()
            }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        if (raw) {
            PcRawText(
                text = text,
                size = 13f,
                color = if (enabled) textColor else disabledText,
                weight = FontWeight.Bold,
                maxLines = 1
            )
        } else {
            TclText(
                text,
                13f,
                if (enabled) textColor else disabledText,
                FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TclIconButton(
    icon: Int,
    size: Dp = 28.dp,
    iconSize: Dp = 16.dp,
    tint: Color = Color(0xFF808080),
    background: Color = Color.Transparent,
    pressedScale: Float = 0.9f,
    popRelease: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val active = hovered || pressed
    val context = LocalContext.current
    val speed = LauncherPrefs.animSpeed
    val shownTint by animateColorAsState(
        targetValue = if (active) TclColors.Accent else tint,
        animationSpec = tween(animDuration(if (active) 120 else 150, speed).coerceAtLeast(1), easing = LinearEasing),
        label = "iconTint"
    )
    val shownBg by animateColorAsState(
        targetValue = if (active && background == Color.Transparent) {
            Color.White.copy(alpha = 50f / 255f)
        } else {
            background
        },
        animationSpec = tween(animDuration(if (active) 120 else 150, speed).coerceAtLeast(1), easing = LinearEasing),
        label = "iconBg"
    )
    Box(
        Modifier
            .size(size)
            .tclPress(pressed, pressedScale, popRelease = popRelease, enabled = enabled)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clip(CircleShape)
            .background(shownBg)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
                Haptics.click(context)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        TclIcon(icon, iconSize, shownTint)
    }
}

@Composable
fun TclIconTextButton(
    icon: Int,
    text: String,
    highlight: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val baseFg = if (highlight) TclColors.Accent else TclColors.Text
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val context = LocalContext.current
    val speed = LauncherPrefs.animSpeed
    val bg by animateColorAsState(
        targetValue = when {
            !enabled -> TclColors.SemiTransparent
            pressed -> TclColors.AccentPale2
            hovered -> TclColors.ListHoverBg
            else -> TclColors.SemiTransparent
        },
        animationSpec = tween(
            animDuration(if (pressed) 70 else if (hovered) 100 else 100, speed).coerceAtLeast(1),
            easing = LinearEasing
        ),
        label = "iconTextBg"
    )
    val fg by animateColorAsState(
        targetValue = when {
            !enabled -> TclColors.Gray5
            hovered || pressed -> TclColors.Accent
            else -> baseFg
        },
        animationSpec = tween(
            animDuration(if (hovered || pressed) 100 else 150, speed).coerceAtLeast(1),
            easing = LinearEasing
        ),
        label = "iconTextFg"
    )
    Row(
        Modifier
            .height(27.dp)
            .tclPress(pressed, 0.97f, popRelease = false, enabled = enabled)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
                Haptics.click(context)
                onClick()
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        TclIcon(icon, 16.dp, fg)
        TclText(text, 13f, fg, maxLines = 1)
    }
}

@Composable
fun TitleTab(
    text: String,
    icon: Int,
    selected: Boolean,
    compact: Boolean = false,
    iconOnly: Boolean = false,
    fontSize: Float? = null,
    onClick: () -> Unit
) {
    val fSize = fontSize ?: if (compact) 12f else 13f
    val tight = fSize < 12.6f
    val gapDp = if (tight) maxOf(3f, 8f * fSize / 13f).dp else 10.dp
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val context = LocalContext.current
    val transparentPill = Color(234, 242, 254, 1)
    val hoverPill = Color(234, 242, 254, 50)
    val pressPill = Color(234, 242, 254, 120)
    val bg by animateColorAsState(
        targetValue = when {
            selected -> Color.White
            pressed && !selected -> pressPill
            hovered && !selected -> hoverPill
            else -> transparentPill
        },
        animationSpec = tween(if (selected) 120 else if (pressed) 60 else if (hovered) 90 else 150, easing = LinearEasing),
        label = "titleTabBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) TclColors.Accent else Color.White,
        animationSpec = tween(120, easing = LinearEasing),
        label = "titleTabFg"
    )
    val hPad = if (tight) 1.dp else 2.dp
    Row(
        Modifier
            .height(27.dp)
            .clip(RoundedCornerShape(13.5.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null) {
                Haptics.click(context)
                onClick()
            }
            .padding(horizontal = hPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.padding(
                start = if (iconOnly) 7.dp else if (tight) gapDp else 10.dp,
                end = if (iconOnly) 7.dp else 0.dp
            )
        ) {
            TclIcon(icon, 16.dp, fg)
        }
        if (!iconOnly) {
            TclText(
                text,
                fSize,
                fg,
                FontWeight.Normal,
                modifier = Modifier.padding(
                    start = if (tight) gapDp else 10.dp,
                    end = if (tight) 0.dp else 10.dp
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
fun AccountBadge(account: top.tcraft.launcher.model.AccountItem?, onClick: () -> Unit, showName: Boolean = true) {
    Row(
        Modifier
            .height(26.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(Color.White.copy(alpha = 0.18f))
            .clickNoRipple(onClick)
            .padding(start = 5.dp, end = if (showName) 10.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (account != null) {
            AccountAvatar(account, 18.dp)
        } else {
            Box(
                Modifier
                    .size(18.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xFF2C2C2C))
            ) {
                TclPic(top.tcraft.launcher.R.drawable.steve_head, 18.dp)
            }
        }
        if (showName) {
            Spacer(Modifier.width(7.dp))
            TclText(
                account?.name ?: top.tcraft.launcher.Lang.translate("未登录"),
                12.5f,
                Color.White,
                modifier = Modifier.widthIn(max = 90.dp),
                maxLines = 1
            )
        }
    }
}

@Composable
fun sidebarSurfaceColor(): Color {
    val context = LocalContext.current
    val wpVersion = top.tcraft.launcher.WallpaperStore.version
    val videoVersion = top.tcraft.launcher.VideoWallpaperStore.version
    val wpOpacity = remember(wpVersion) { top.tcraft.launcher.WallpaperStore.opacity() }
    val hasVideo = remember(videoVersion) { top.tcraft.launcher.VideoWallpaperStore.current(context) != null }
    return if (wpOpacity > 0 || hasVideo) TclColors.SidebarWallpaper else TclColors.Sidebar
}

@Composable
fun Sidebar(
    width: Dp,
    contentPadding: PaddingValues = PaddingValues(vertical = 6.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val onRight = LocalSidebarOnRight.current
    val cover = LocalSidebarCover.current
    val slot = LocalSidebarCoverSlot.current
    val widthPx = with(LocalDensity.current) { width.toPx() }
    val compactDrawer = LocalCompactSidebarClose.current != null
    val sidebarColor = if (compactDrawer) TclColors.Sidebar else sidebarSurfaceColor()
    val presence = remember { SidebarPresence() }
    val itemCounter = remember { CascadeCounter(0, Int.MAX_VALUE) }
    val motion = LocalPageMotion.current

    LaunchedEffect(widthPx, cover, slot) {
        if (cover == null || slot == null) return@LaunchedEffect
        cover.report(slot, widthPx)
    }
    DisposableEffect(cover, slot) {
        onDispose {
            if (cover != null && slot != null) cover.clear(slot)
        }
    }
    DisposableEffect(motion, presence) {
        if (motion != null) motion.sidebarCounter = { presence.count }
        onDispose {
            if (motion != null) motion.sidebarCounter = null
        }
    }
    Box(
        Modifier
            .width(width)
            .fillMaxHeight()
            .then(if (cover == null) Modifier.background(sidebarColor) else Modifier)
            .graphicsLayer {
                if (presence.count == 0 && motion != null) {
                    val m = motion
                    when (m.phase.value) {
                        1 -> {
                            val t = m.exitClock.value * m.exitSpanBase
                            val sU = (t / 110f).coerceIn(0f, 1f)
                            val s = 1f - 0.05f * FluentIn2.transform(sU)
                            scaleX = s
                            scaleY = s
                            alpha = if (t <= 30f) 1f else (1f - (t - 30f) / 80f).coerceIn(0f, 1f)
                        }
                        2 -> {
                            alpha = 0f
                        }
                        3 -> {
                            val t = m.enterClock.value * m.enterSpanBase
                            alpha = (t / 100f).coerceIn(0f, 1f)
                            val s = 0.96f + 0.04f * BackOut2.transform((t / 400f).coerceIn(0f, 1f))
                            scaleX = s
                            scaleY = s
                        }
                        else -> Unit
                    }
                }
            }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(contentPadding)
        ) {
            CompositionLocalProvider(
                LocalInSidebar provides true,
                LocalSidebarPresence provides presence,
                LocalSidebarItemCounter provides itemCounter
            ) {
                content()
            }
        }
        if (cover == null) {
            Box(
                Modifier
                    .align(if (onRight) Alignment.CenterStart else Alignment.CenterEnd)
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            if (onRight) {
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.05f))
                            } else {
                                listOf(Color.Black.copy(alpha = 0.05f), Color.Transparent)
                            }
                        )
                    )
            )
        }
    }
}

@Composable
fun SidebarScaffold(
    width: Dp,
    contentPadding: PaddingValues = PaddingValues(vertical = 6.dp),
    compactLabel: String = "菜单",
    showSidebar: Boolean = true,
    sidebar: @Composable ColumnScope.() -> Unit,
    content: @Composable RowScope.() -> Unit
) {
    val onRight = LocalSidebarOnRight.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Keep a persistent sidebar like the desktop layout except on ultra-narrow windows.
        val compact = maxWidth < 340.dp
        if (!compact) {
            val effectiveWidth = minOf(width, maxOf(120.dp, maxWidth * 0.34f))
            Row(Modifier.fillMaxSize()) {
                if (!onRight && showSidebar) Sidebar(effectiveWidth, contentPadding, sidebar)
                Row(Modifier.weight(1f).fillMaxHeight(), content = content)
                if (onRight && showSidebar) Sidebar(effectiveWidth, contentPadding, sidebar)
            }
        } else {
            var open by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TclIconButton(TclIcons.list, 26.dp, 14.dp) { open = true }
                    Spacer(Modifier.width(4.dp))
                    TclText(top.tcraft.launcher.Lang.translate(compactLabel), 11.5f, TclColors.TextSecondary, maxLines = 1)
                }
                Row(Modifier.weight(1f).fillMaxWidth(), content = content)
            }
            if (open) {
                BackHandler { open = false }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.30f))
                        .clickNoRipple { open = false }
                )
                val drawerWidth = minOf(width, maxWidth * 0.86f)
                Box(
                    Modifier
                        .width(drawerWidth)
                        .fillMaxHeight()
                        .align(Alignment.CenterStart)
                        .shadow(10.dp)
                ) {
                    CompositionLocalProvider(
                        LocalCompactSidebarClose provides { open = false },
                        LocalSidebarCover provides null,
                        LocalSidebarCoverSlot provides null,
                        LocalPageMotion provides null,
                        LocalPageEnterEnabled provides false
                    ) {
                        Sidebar(drawerWidth, contentPadding, sidebar)
                    }
                }
            }
        }
    }
}

@Composable
fun SideNavItem(
    title: String,
    icon: Int,
    selected: Boolean = false,
    subtitle: String? = null,
    height: Dp = 34.dp,
    iconTint: Color = TclColors.Text,
    trailing: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    iconSize: Dp = 17.dp,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val context = LocalContext.current
    val closeCompactSidebar = LocalCompactSidebarClose.current
    val hoverLocked = LocalSidebarHoverLocked.current
    val speed = LauncherPrefs.animSpeed
    val listScale = remember { Animatable(1f) }
    LaunchedEffect(pressed, hovered, hoverLocked, selected, speed) {
        if (speed <= 0) {
            listScale.snapTo(1f)
            return@LaunchedEffect
        }
        when {
            pressed && enabled && !selected && !hoverLocked ->
                listScale.animateTo(0.98f, tween(animDuration(108, speed).coerceAtLeast(1), easing = FluentOut3))
            listScale.value < 0.999f && !hoverLocked ->
                listScale.animateTo(
                    1f,
                    tween(animDuration(if (hovered) 144 else 540, speed).coerceAtLeast(1), easing = FluentOut3)
                )
            else -> Unit
        }
    }
    val listBg by animateColorAsState(
        targetValue = when {
            pressed && enabled && !selected && !hoverLocked -> TclColors.AccentPale2
            hovered && enabled && !hoverLocked -> TclColors.ListHoverBg
            else -> Color.Transparent
        },
        animationSpec = tween(
            animDuration(if ((pressed || hovered) && !hoverLocked) 120 else 180, speed).coerceAtLeast(1),
            easing = FluentOut3
        ),
        label = "sideItemBg"
    )

    val barTargetDp = if (selected) (height.value - 12f).coerceAtLeast(0f) else 0f
    val barHeight = remember { Animatable(barTargetDp) }
    val barAlpha = remember { Animatable(if (selected) 1f else 0f) }
    LaunchedEffect(selected, barTargetDp, speed) {
        if (speed <= 0) {
            barHeight.snapTo(barTargetDp)
            barAlpha.snapTo(if (selected) 1f else 0f)
            return@LaunchedEffect
        }
        coroutineScope {
            launch {
                barHeight.animateTo(
                    barTargetDp,
                    tween(
                        animDuration(if (selected) 300 else 120, speed).coerceAtLeast(1),
                        easing = if (selected) BarGrowCurve else FluentIn2
                    )
                )
            }
            if (selected) {
                barAlpha.animateTo(1f, tween(animDuration(30, speed).coerceAtLeast(1), easing = LinearEasing))
            } else {
                delay(animDuration(40, speed).toLong())
                barAlpha.animateTo(0f, tween(animDuration(110, speed).coerceAtLeast(1), easing = LinearEasing))
            }
        }
    }
    val titleColor by animateColorAsState(
        targetValue = if (selected) TclColors.Accent else TclColors.Text,
        animationSpec = tween(animDuration(if (selected) 200 else 120, speed).coerceAtLeast(1), easing = LinearEasing),
        label = "listTitleFg"
    )
    val infoColor by animateColorAsState(
        targetValue = if (selected) TclColors.AccentLight else TclColors.Gray2,
        animationSpec = tween(animDuration(if (selected) 200 else 120, speed).coerceAtLeast(1), easing = LinearEasing),
        label = "listInfoFg"
    )
    val barColor = TclColors.Accent
    val barRadius = 2.5.dp

    val body: @Composable BoxScope.() -> Unit = {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .drawBehind {
                    val hPx = barHeight.value * this.density
                    if (hPx > 0f && barAlpha.value > 0f) {
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(-1.dp.toPx(), (size.height - hPx) / 2f),
                            size = Size(5.dp.toPx(), hPx),
                            cornerRadius = CornerRadius(barRadius.toPx(), barRadius.toPx()),
                            alpha = barAlpha.value
                        )
                    }
                }
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(height)
                    .graphicsLayer {
                        scaleX = listScale.value
                        scaleY = listScale.value
                    }
                    .clip(RoundedCornerShape(4.dp))
                    .background(listBg)
                    .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
                        Haptics.click(context)
                        closeCompactSidebar?.invoke()
                        onClick()
                    }
                    .padding(start = 6.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
                    TclIcon(icon, iconSize, iconTint)
                }
                Spacer(Modifier.width(9.dp))
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    TclText(
                        title,
                        if (height < 40.dp) 13f else 14f,
                        titleColor,
                        FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrEmpty()) {
                        TclText(
                            subtitle,
                            11.5f,
                            infoColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 14f
                        )
                    }
                }
                if (trailing != null) {
                    Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
                        trailing()
                    }
                }
            }
        }
    }

    if (LocalInSidebar.current) {
        SidebarItemMotion(Modifier.fillMaxWidth(), content = body)
    } else {
        val counter = LocalCascadeCounter.current
        val inBlock = LocalInsidePageBlock.current
        val slot = remember(counter, inBlock) { if (counter == null || inBlock) -1 else counter.next() }
        if (slot >= 0) {
            PageEnterBlock(slot, Modifier.fillMaxWidth()) { body() }
        } else {
            Box(Modifier.fillMaxWidth(), content = body)
        }
    }
}

@Composable
fun SidebarLabel(
    text: String,
    modifier: Modifier = Modifier,
    alpha: Float = 0.6f,
    contentPadding: PaddingValues = PaddingValues(start = 13.dp, top = 8.dp, bottom = 4.dp)
) {
    val body: @Composable () -> Unit = {
        TclText(
            text,
            12f,
            TclColors.Text.copy(alpha = alpha),
            modifier = Modifier.fillMaxWidth().padding(contentPadding),
            maxLines = 1
        )
    }
    if (LocalInSidebar.current && text.isNotEmpty()) {
        SidebarItemMotion(modifier.fillMaxWidth()) { body() }
    } else {
        Box(modifier) { body() }
    }
}

@Composable
fun SearchField(
    value: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    focusRequester: FocusRequester? = null,
    onValueChange: (String) -> Unit
) {
    val fieldTextSize = if (height < 34.dp) 11f else 13.5f
    Row(
        modifier
            .height(height)
            .clip(RoundedCornerShape(14.dp))
            .background(TclColors.cardBg)
            .padding(start = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclIcon(TclIcons.search, 14.dp, TclColors.Text)
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                TclText(placeholder, fieldTextSize, TclColors.TextFaint, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = fieldTextSize.sp, color = TclColors.Text),
                cursorBrush = SolidColor(TclColors.Accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            )
        }
        if (value.isNotEmpty()) {
            TclIconButton(TclIcons.x, 24.dp, 12.dp, TclColors.TextSecondary) { onValueChange("") }
        }
    }
}

@Composable
fun TclInputField(
    value: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    height: Dp = 32.dp,
    onImeAction: (() -> Unit)? = null,
    onValueChange: (String) -> Unit
) {
    Row(
        modifier
            .height(height)
            .clip(RoundedCornerShape(3.dp))
            .background(TclColors.fieldBg)
            .border(1.dp, TclColors.AccentPale, RoundedCornerShape(3.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                TclText(placeholder, 13f, TclColors.TextFaint, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.sp, color = TclColors.Text),
                cursorBrush = SolidColor(TclColors.Accent),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = if (onImeAction != null) androidx.compose.ui.text.input.ImeAction.Search else androidx.compose.ui.text.input.ImeAction.Default
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onSearch = { onImeAction?.invoke() },
                    onDone = { onImeAction?.invoke() }
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun ComboBox(
    text: String,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    onClick: () -> Unit
) {
    val arrow by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(animDuration(180, LauncherPrefs.animSpeed), easing = FluentOut3),
        label = "comboArrow"
    )
    Row(
        modifier
            .height(30.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(TclColors.fieldBg)
            .border(1.dp, TclColors.AccentPale, RoundedCornerShape(3.dp))
            .clickNoRipple(onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclText(text, 13f, TclColors.Text, modifier = Modifier.weight(1f), maxLines = 1)
        TclIcon(
            TclIcons.chevron_down,
            12.dp,
            TclColors.TextSecondary,
            modifier = Modifier.graphicsLayer { rotationZ = arrow }
        )
    }
}

@Composable
fun TclDropdown(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    width: Dp = 156.dp,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        ComboBox(
            options.getOrElse(selected.coerceIn(0, options.lastIndex.coerceAtLeast(0))) { "" },
            Modifier.width(width),
            expanded = expanded
        ) {
            expanded = true
        }
        TclPopupMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            width = width
        ) {
            options.forEachIndexed { index, option ->
                TclPopupMenuRow(
                    text = option,
                    selected = index == selected
                ) {
                    expanded = false
                    if (index != selected) onSelect(index)
                }
            }
        }
    }
}

@Composable
fun EditableCombo(
    value: String,
    options: List<String>,
    modifier: Modifier = Modifier,
    width: Dp = 156.dp,
    placeholder: String = "",
    onValueChange: (String) -> Unit,
    onSelect: (String) -> Unit,
    onImeAction: (() -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }
    val arrow by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(animDuration(180, LauncherPrefs.animSpeed), easing = FluentOut3),
        label = "editableComboArrow"
    )
    Box(modifier) {
        Row(
            Modifier
                .width(width)
                .height(30.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(TclColors.fieldBg)
                .border(1.dp, TclColors.AccentPale, RoundedCornerShape(3.dp))
                .padding(start = 8.dp, end = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    TclText(placeholder, 13f, TclColors.TextFaint, maxLines = 1)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = tclText(13f, TclColors.Text),
                    cursorBrush = SolidColor(TclColors.Accent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = if (onImeAction != null) {
                            androidx.compose.ui.text.input.ImeAction.Search
                        } else {
                            androidx.compose.ui.text.input.ImeAction.Default
                        }
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onSearch = { onImeAction?.invoke() },
                        onDone = { onImeAction?.invoke() }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(
                Modifier
                    .size(24.dp)
                    .clickNoRipple { expanded = true },
                contentAlignment = Alignment.Center
            ) {
                TclIcon(
                    TclIcons.chevron_down,
                    12.dp,
                    TclColors.TextSecondary,
                    modifier = Modifier.graphicsLayer { rotationZ = arrow }
                )
            }
        }
        TclPopupMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            width = width
        ) {
            options.forEach { option ->
                TclPopupMenuRow(
                    text = option,
                    selected = option == value
                ) {
                    expanded = false
                    onSelect(option)
                }
            }
        }
    }
}

internal fun popupBackground(pct: Int): Color {
    val base = TclColors.cardBg
    val value = pct.coerceIn(0, 100)
    var alpha = maxOf(base.alpha, 0.85f) * value / 100f
    if (value > 0) alpha = maxOf(alpha, 0.30f)
    return base.copy(alpha = alpha)
}

@Composable
fun TclPopupMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    width: Dp = 180.dp,
    alignment: Alignment = Alignment.TopEnd,
    content: @Composable ColumnScope.() -> Unit
) {
    var rendered by remember { mutableStateOf(expanded) }
    val menuAnim = LauncherPrefs.menuAnimation
    val alpha = remember { Animatable(if (expanded) 1f else 0f) }
    val menuScale = remember { Animatable(if (expanded) 1f else 0.94f) }
    val menuY = remember { Animatable(if (expanded) 0f else 10f) }
    LaunchedEffect(expanded) {
        if (expanded) {
            rendered = true
            if (!menuAnim) {
                alpha.snapTo(1f)
                menuScale.snapTo(1f)
                menuY.snapTo(0f)
                return@LaunchedEffect
            }
            alpha.snapTo(0f)
            menuScale.snapTo(0.94f)
            menuY.snapTo(10f)
            launch { alpha.animateTo(1f, tween(animDuration(130, LauncherPrefs.animSpeed), easing = LinearEasing)) }
            launch {
                menuScale.animateTo(
                    1f,
                    tween(animDuration(220, LauncherPrefs.animSpeed), easing = BackOut15)
                )
            }
            launch {
                menuY.animateTo(0f, tween(animDuration(220, LauncherPrefs.animSpeed), easing = FluentOut3))
            }
        } else if (rendered) {
            if (!menuAnim) {
                rendered = false
                return@LaunchedEffect
            }
            launch { alpha.animateTo(0f, tween(animDuration(80, LauncherPrefs.animSpeed), easing = LinearEasing)) }
            launch { menuScale.animateTo(0.96f, tween(animDuration(90, LauncherPrefs.animSpeed), easing = LinearEasing)) }
            kotlinx.coroutines.delay(animDuration(90, LauncherPrefs.animSpeed).toLong())
            rendered = false
        }
    }
    if (!rendered) return
    val density = LocalDensity.current
    val densityScale = density.density
    Popup(
        alignment = alignment,
        offset = IntOffset(0, with(density) { 34.dp.roundToPx() }),
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Column(
            Modifier
                .graphicsLayer {
                    this.alpha = alpha.value
                    scaleX = menuScale.value
                    scaleY = menuScale.value
                    translationY = menuY.value * densityScale
                }
                .width(width)
                .heightIn(max = 320.dp)
                .shadow(
                    18.dp,
                    RoundedCornerShape(10.dp),
                    ambientColor = TclColors.Text.copy(alpha = 0.26f),
                    spotColor = TclColors.Text.copy(alpha = 0.32f)
                )
                .clip(RoundedCornerShape(10.dp))
                .background(popupBackground(LauncherPrefs.menuOpacity))
                .padding(8.dp)
                .verticalScroll(rememberScrollState()),
            content = content
        )
    }
}

@Composable
fun TclPopupMenuRow(
    text: String,
    selected: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Transparent)
            .clickNoRipple(onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclText(
            text,
            12.5f,
            when {
                danger -> TclColors.Red
                selected -> TclColors.AccentText
                else -> TclColors.Text
            },
            if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )
    }
}

@Composable
fun TclCheckbox(checked: Boolean, text: String, onChange: (Boolean) -> Unit) {
    val enabled = true
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val speed = LauncherPrefs.animSpeed
    val context = LocalContext.current

    val boxScale = remember { Animatable(1f) }
    val checkScale = remember { Animatable(if (checked) 1f else 0f) }
    var wasPressed by remember { mutableStateOf(false) }

    LaunchedEffect(pressed, speed) {
        if (!enabled) return@LaunchedEffect
        if (speed <= 0) {
            boxScale.snapTo(1f)
            if (!pressed) checkScale.snapTo(if (checked) 1f else 0f)
            wasPressed = pressed
            return@LaunchedEffect
        }
        if (pressed) {
            boxScale.animateTo(16.5f / 18f, tween(animDuration(1000, speed).coerceAtLeast(1), easing = FluentOut4))
        } else if (wasPressed) {
            coroutineScope {
                launch { boxScale.animateTo(1f, tween(animDuration(400, speed).coerceAtLeast(1), easing = FluentOut4)) }
                checkScale.animateTo(
                    if (checked) 1f else 0f,
                    tween(animDuration(500, speed).coerceAtLeast(1), easing = FluentOut4)
                )
            }
        }
        wasPressed = pressed
    }

    LaunchedEffect(checked, speed, enabled) {
        if (!wasPressed || !enabled) {
            if (speed <= 0) {
                checkScale.snapTo(if (checked) 1f else 0f)
            } else if (!checked && checkScale.value > 0.001f) {
                checkScale.animateTo(0f, tween(animDuration(135, speed).coerceAtLeast(1), easing = FluentIn2))
            } else if (checked && checkScale.value < 0.999f) {
                checkScale.animateTo(
                    1f,
                    tween(animDuration(300, speed).coerceAtLeast(1), easing = BackOut2),
                    initialVelocity = 0f
                )
            }
        }
    }

    val accentText = TclColors.AccentText
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> TclColors.Gray5
            hovered || pressed -> TclColors.Accent
            checked -> accentText
            else -> TclColors.Text
        },
        animationSpec = tween(
            animDuration(if (hovered || pressed) 100 else 150, speed).coerceAtLeast(1),
            easing = LinearEasing
        ),
        label = "checkboxBorder"
    )
    val textColor by animateColorAsState(
        targetValue = when {
            !enabled -> TclColors.Gray5
            hovered || pressed -> TclColors.Accent
            else -> TclColors.Text
        },
        animationSpec = tween(
            animDuration(if (hovered || pressed) 100 else 200, speed).coerceAtLeast(1),
            easing = LinearEasing
        ),
        label = "checkboxText"
    )
    val boxBg by animateColorAsState(
        targetValue = if (pressed && enabled) TclColors.ListHoverBg else TclColors.HalfWhite,
        animationSpec = tween(animDuration(120, speed).coerceAtLeast(1), easing = LinearEasing),
        label = "checkboxBg"
    )

    val checkPath = remember {
        androidx.compose.ui.graphics.vector.PathParser()
            .parsePathString("M0,6L1.5,4.5 4.5,7.5 10.5,1.5 12,3 4.5,10.5 0,6z")
            .toPath()
    }

    Row(
        Modifier.clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled
        ) {
            Haptics.click(context)
            onChange(!checked)
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(18.dp)
                .graphicsLayer {
                    scaleX = boxScale.value
                    scaleY = boxScale.value
                }
                .clip(RoundedCornerShape(3.dp))
                .background(boxBg)
                .border(1.1.dp, borderColor, RoundedCornerShape(3.dp)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val s = checkScale.value
                if (s > 0.001f) {
                    val sPx = s * density
                    val cxPx = size.width / 2f
                    val cyPx = size.height / 2f
                    withTransform({
                        translate(cxPx - 6f * sPx, cyPx - 6f * sPx)
                        scale(sPx, sPx, pivot = Offset.Zero)
                    }) {
                        drawPath(checkPath, borderColor)
                    }
                }
            }
        }
        Spacer(Modifier.width(7.dp))
        TclText(text, 13f, textColor)
    }
}

@Composable
fun TclRadio(selected: Boolean, text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val speed = LauncherPrefs.animSpeed
    val context = LocalContext.current
    val accentText = TclColors.AccentText
    val border by animateColorAsState(
        targetValue = when {
            !enabled -> TclColors.Gray5
            hovered || pressed -> TclColors.Accent
            selected -> accentText
            else -> TclColors.Text
        },
        animationSpec = tween(animDuration(if (hovered || pressed) 100 else 150, speed).coerceAtLeast(1), easing = LinearEasing),
        label = "radioBorder"
    )
    val labelColor by animateColorAsState(
        targetValue = when {
            !enabled -> TclColors.Gray5
            hovered || pressed -> TclColors.Accent
            else -> TclColors.Text
        },
        animationSpec = tween(animDuration(if (hovered || pressed) 100 else 200, speed).coerceAtLeast(1), easing = LinearEasing),
        label = "radioText"
    )
    val dotScale = remember { Animatable(if (selected) 1f else 0f) }
    LaunchedEffect(selected, speed) {
        if (speed <= 0) {
            dotScale.snapTo(if (selected) 1f else 0f)
        } else if (selected) {
            dotScale.animateTo(1f, tween(animDuration(390, speed).coerceAtLeast(1), easing = BackOut2))
        } else {
            dotScale.animateTo(0f, tween(animDuration(150, speed).coerceAtLeast(1), easing = FxEaseIn))
        }
    }
    Row(
        Modifier.clickable(interactionSource = interaction, indication = null, enabled = enabled) {
            Haptics.click(context)
            onClick()
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(19.dp, 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(TclColors.HalfWhite)
                    .border(1.1.dp, border, CircleShape)
            )
            Box(
                Modifier
                    .size(9.dp)
                    .graphicsLayer {
                        scaleX = dotScale.value
                        scaleY = dotScale.value
                    }
                    .clip(CircleShape)
                    .background(border)
            )
        }
        Spacer(Modifier.width(7.dp))
        TclText(text, 13f, labelColor, maxLines = 1)
    }
}

@Composable
fun TclSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val duration = animDuration(160, LauncherPrefs.animSpeed)
    val bg by animateColorAsState(
        targetValue = if (checked) TclColors.Accent else Color(0xFFC9C9C9),
        animationSpec = tween(duration),
        label = "switchBg"
    )
    val offset by animateDpAsState(
        targetValue = if (checked) 16.dp else 2.dp,
        animationSpec = tween(duration),
        label = "switchThumb"
    )
    Box(
        Modifier
            .width(32.dp)
            .height(18.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .clickNoRipple { onChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .padding(start = offset)
                .size(14.dp)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun TclSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    min: Float = 0f,
    max: Float = 100f,
    enabled: Boolean = true
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    val span = max - min
    val fraction = if (span > 0f) ((value - min) / span).coerceIn(0f, 1f) else 0f
    val speed = LauncherPrefs.animSpeed

    val displayFraction = remember { Animatable(fraction) }
    LaunchedEffect(fraction, speed) {
        if (speed <= 0 || span <= 0f) {
            displayFraction.snapTo(fraction)
            return@LaunchedEffect
        }
        val old = displayFraction.value
        val delta = kotlin.math.abs(fraction - old).coerceIn(0f, 1f)
        val ms = ((1.0 - Math.pow(1.0 - delta.toDouble(), 3.0)) * 300.0).roundToInt().coerceAtLeast(1)
        displayFraction.animateTo(fraction, tween(animDuration(ms, speed).coerceAtLeast(1), easing = FluentOut3))
    }

    var dragging by remember { mutableStateOf(false) }
    var hovered by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    LaunchedEffect(isHovered) { hovered = isHovered }

    val lineColor by animateColorAsState(
        targetValue = when {
            !enabled -> TclColors.Gray5
            dragging || hovered -> TclColors.Accent
            else -> TclColors.AccentPale
        },
        animationSpec = tween(
            animDuration(if (dragging || hovered) 40 else 100, speed).coerceAtLeast(1),
            easing = LinearEasing
        ),
        label = "sliderLine"
    )
    val dotScale = remember { Animatable(1f) }
    LaunchedEffect(dragging, speed) {
        if (speed <= 0) {
            dotScale.snapTo(if (dragging) 1.3f else 1f)
        } else if (dragging) {
            dotScale.animateTo(1.3f, tween(animDuration(40, speed).coerceAtLeast(1), easing = FluentOut3))
        } else {
            dotScale.animateTo(1f, tween(animDuration(200, speed).coerceAtLeast(1), easing = FluentOut3))
        }
    }

    val trackInsetPx = with(LocalDensity.current) { 10.dp.toPx() }
    val halfDotPx = with(LocalDensity.current) { 5.dp.toPx() }
    val gestures = if (enabled) {
        Modifier.pointerInput(min, max, widthPx, enabled) {
            awaitEachGesture {
                val down = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    .changes.firstOrNull() ?: return@awaitEachGesture
                dragging = true
                down.consume()
                fun emitAt(x: Float) {
                    val trackW = (widthPx - trackInsetPx).coerceAtLeast(1f)
                    val f = ((x - halfDotPx) / trackW).coerceIn(0f, 1f)
                    var v = min + f * span
                    if (span <= 200f) v = kotlin.math.round(v)
                    onValueChange(v.coerceIn(min, max))
                }
                emitAt(down.position.x)
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.pressed } ?: break
                    change.consume()
                    emitAt(change.position.x)
                }
                dragging = false
            }
        }
    } else Modifier

    Box(
        modifier
            .fillMaxWidth()
            .height(16.dp)
            .hoverable(interaction)
            .alpha(if (enabled) 1f else 0.42f)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .then(gestures)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val trackW = (size.width - trackInsetPx).coerceAtLeast(0f)
            val x = displayFraction.value * trackW
            val foreEnd = (x + 0.5f).coerceAtLeast(0f)
            val backStart = x + 0.5f
            val backW = (size.width - trackInsetPx - x).coerceAtLeast(0f)
            if (backW > 0f) {
                drawRect(
                    color = lineColor.copy(alpha = 0.3f),
                    topLeft = Offset(backStart, 7.5f * (size.height / 16f)),
                    size = Size(backW, (1f * size.height / 16f).coerceAtLeast(1f))
                )
            }
            if (foreEnd > 0f) {
                drawRect(
                    color = lineColor,
                    topLeft = Offset(0f, 7f * (size.height / 16f)),
                    size = Size(foreEnd, (2f * size.height / 16f).coerceAtLeast(1f))
                )
            }
            drawCircle(
                color = lineColor,
                radius = halfDotPx * dotScale.value,
                center = Offset(x, size.height / 2f)
            )
        }
    }
}

@Composable
fun SliderRow(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    suffix: String = "%",
    enabled: Boolean = true,
    onChange: (Float) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 420.dp
        val labelColor = if (enabled) TclColors.Text else TclColors.Gray5
        val valColor = if (enabled) TclColors.Text else TclColors.Gray5
        if (compact) {
            Column(Modifier.fillMaxWidth().heightIn(min = 38.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TclText(label, 13f, labelColor, modifier = Modifier.weight(1f))
                    TclText("${value.roundToInt()}$suffix", 12f, valColor)
                }
                Spacer(Modifier.height(2.dp))
                TclSlider(value, onChange, min = min, max = max, enabled = enabled)
            }
        } else {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 38.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TclText(label, 13f, labelColor, modifier = Modifier.widthIn(min = 150.dp))
                Spacer(Modifier.weight(1f))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TclSlider(value, onChange, modifier = Modifier.width(240.dp), min = min, max = max, enabled = enabled)
                    TclText("${value.roundToInt()}$suffix", 12f, valColor, modifier = Modifier.widthIn(min = 54.dp))
                }
            }
        }
    }
}

@Composable
fun TclProgress(progress: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(TclColors.AccentPale2)
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(3.dp))
                .background(TclColors.Accent)
        )
    }
}

@Composable
fun SettingRow(
    label: String,
    description: String? = null,
    onClick: (() -> Unit)? = null,
    control: @Composable () -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 270.dp
        val clickable = if (onClick != null) Modifier.clickNoRipple(onClick) else Modifier
        if (compact) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(clickable)
                    .heightIn(min = 38.dp)
                    .padding(vertical = 4.dp)
            ) {
                TclText(label, 13f, TclColors.Text, lineHeight = 17f)
                if (description != null) {
                    TclText(description, 11.5f, TclColors.Gray3, lineHeight = 15f)
                }
                Spacer(Modifier.height(5.dp))
                control()
            }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(clickable)
                    .heightIn(min = 38.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    TclText(label, 13f, TclColors.Text, lineHeight = 17f)
                    if (description != null) {
                        TclText(description, 11.5f, TclColors.Gray3, lineHeight = 15f)
                    }
                }
                control()
            }
        }
    }
}

@Composable
fun KVRow(key: String, value: String, keyWidth: Dp = 90.dp) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 360.dp
        if (compact) {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                TclText(key, 12.5f, TclColors.TextSecondary, lineHeight = 16f)
                TclText(value, 12.5f, TclColors.Text, lineHeight = 18f)
            }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 34.dp)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.Top
            ) {
                TclText(key, 12.5f, TclColors.TextSecondary, modifier = Modifier.width(keyWidth))
                TclText(value, 12.5f, TclColors.Text, modifier = Modifier.weight(1f), lineHeight = 18f)
            }
        }
    }
}

@Composable
fun Tag(text: String, color: Color) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        TclText(text, 11f, Color.White, FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun DividerLine(color: Color = TclColors.Line.copy(alpha = 0.55f)) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(color)
    )
}

@Composable
fun PageHeader(title: String, subtitle: String, action: (@Composable () -> Unit)? = null) {
    val inBlock = LocalInsidePageBlock.current
    val counter = LocalCascadeCounter.current
    val slot = remember(counter) { if (inBlock || counter == null) -1 else counter.next() }
    val headCol: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            TclText(title, 30f, TclColors.Text, FontWeight.Bold, lineHeight = 36f, maxLines = 1)
            TclText(subtitle, 13f, TclColors.Text.copy(alpha = 0.55f), lineHeight = 18f)
        }
    }
    val body: @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            if (action != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { headCol() }
                    Spacer(Modifier.width(12.dp))
                    action()
                }
            } else {
                headCol()
            }
        }
    }
    if (slot >= 0) {
        PageEnterBlock(slot) { body() }
    } else {
        body()
    }
}

@Composable
fun EmptyHint(text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        TclText(text, 11f, TclColors.TextTertiary)
    }
}

internal fun formatDownloads(value: Long): String = when {
    value >= 1_000_000 -> String.format("%.1fM", value / 1_000_000f)
    value >= 1_000 -> String.format("%.1fK", value / 1_000f)
    else -> value.toString()
}
