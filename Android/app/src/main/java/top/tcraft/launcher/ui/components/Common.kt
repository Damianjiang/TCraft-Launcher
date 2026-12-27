package top.tcraft.launcher.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.LauncherPerformance
import top.tcraft.launcher.Haptics
import top.tcraft.launcher.R
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.theme.CardShape
import top.tcraft.launcher.ui.theme.FluentOut2
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.FluentOut4
import top.tcraft.launcher.ui.theme.FluentIn2
import top.tcraft.launcher.ui.theme.BackOut15
import top.tcraft.launcher.ui.theme.BackOut2
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration
import top.tcraft.launcher.ui.theme.tclText
import kotlin.math.roundToInt

@Composable
fun PageEnterBlock(
    index: Int,
    modifier: Modifier = Modifier,
    rise: Float = 20f,
    content: @Composable BoxScope.() -> Unit
) {
    val animationsOn = LauncherPerformance.animationsEnabled(LocalContext.current)
    val bounce = LauncherPrefs.pageBounce
    val enterEnabled = LocalPageEnterEnabled.current
    val on = animationsOn && enterEnabled && bounce
    val alpha = remember { Animatable(if (on) 0f else 1f) }
    val lift = remember { Animatable(if (on) 0f else 1f) }
    LaunchedEffect(animationsOn, enterEnabled, bounce) {
        if (!on) {
            alpha.snapTo(1f)
            lift.snapTo(1f)
            return@LaunchedEffect
        }
        // Reset the start state on every entrance or toggle.
        alpha.snapTo(0f)
        lift.snapTo(0f)
        val delayMs = (index.coerceAtLeast(0) * 22).coerceAtMost(132)
        delay(delayMs.toLong())
        launch { alpha.animateTo(1f, tween(130, easing = FluentOut2)) }
        lift.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 520f))
    }
    val density = LocalDensity.current.density
    val layer = if (on) {
        Modifier.graphicsLayer {
            this.alpha = alpha.value
            translationY = -rise * density * (1f - lift.value)
        }
    } else {
        Modifier
    }
    Box(modifier.then(layer), content = content)
}

val LocalPageEnterEnabled = compositionLocalOf { true }
val LocalPageExit = compositionLocalOf<Animatable<Float, androidx.compose.animation.core.AnimationVector1D>?> { null }
@Stable
class SidebarCoverState {
    val width = Animatable(0f)
    private val reports = androidx.compose.runtime.mutableStateMapOf<String, Float>()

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

class CascadeCounter(private val start: Int = 0, private val maxAnimated: Int = 5) {
    private var index = start - 1
    fun next(): Int {
        index += 1
        // 只给前几个可见组件做弹跳层，避免长页面一次创建几十个动画层造成掉帧。
        return if (index < start + maxAnimated) index else -1
    }
}

val LocalCascadeCounter = compositionLocalOf<CascadeCounter?> { null }
val LocalSidebarOnRight = compositionLocalOf { false }
private val EaseOutCss = CubicBezierEasing(0f, 0f, 0.58f, 1f)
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
    val context = LocalContext.current
    val density = LocalDensity.current.density
    // Page transitions follow the animation setting, not the low-memory mode.
    val animate = LauncherPerformance.animationsEnabled(context)
    val riseIn = 8f * density
    val riseOut = -7f * density
    var shown by remember { mutableStateOf(section) }
    var pending by remember { mutableStateOf<String?>(null) }
    val progress = remember { Animatable(0f) }

    // One 210ms cross fade; effect cancellation handles rapid clicks.
    LaunchedEffect(section) {
        if (section == shown && pending == null) return@LaunchedEffect
        if (section == shown || !animate) {
            shown = section
            pending = null
            progress.snapTo(0f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        pending = section
        // Compose the incoming pane first so layout cost cannot eat the timeline.
        withFrameNanos { }
        progress.animateTo(1f, tween(210, easing = LinearEasing))
        shown = section
        pending = null
        progress.snapTo(0f)
    }

    // Two-slot cross fade; key(slot) keeps the winning pane alive.
    val incoming = pending?.takeIf { it != shown }
    val slots = listOfNotNull(shown, incoming)
    Box(modifier) {
        for (slot in slots) {
            key(slot) {
                val outgoing = incoming != null && slot == shown
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        when {
                            outgoing -> {
                                val f = FluentIn2.transform(progress.value)
                                alpha = 1f - f
                                translationY = riseOut * f
                            }
                            incoming != null -> {
                                val f = FluentOut3.transform(progress.value)
                                alpha = f
                                translationY = riseIn * (1f - f)
                            }
                            else -> {
                                alpha = 1f
                                translationY = 0f
                            }
                        }
                    }
                ) {
                    // 分区切换沿用轻量淡入位移，避免和弹跳动画叠加造成卡顿。
                    CompositionLocalProvider(LocalPageEnterEnabled provides false) {
                        content(slot)
                    }
                }
            }
        }
        // Block input during the cross fade.
        if (incoming != null) {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                            if (event.changes.none { it.pressed }) break
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun Modifier.tclPress(pressed: Boolean, target: Float): Modifier {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(pressed) {
        if (LauncherPrefs.animSpeed <= 0) {
            scale.snapTo(if (pressed) target else 1f)
            return@LaunchedEffect
        }
        if (pressed) {
            scale.animateTo(target, tween(animDuration(80, LauncherPrefs.animSpeed), easing = FluentOut4))
        } else if (scale.value < 0.999f) {
            delay(animDuration(10, LauncherPrefs.animSpeed).toLong())
            scale.animateTo(1f, tween(animDuration(300, LauncherPrefs.animSpeed), easing = BackOut2))
        }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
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
    val style = remember(size, color, weight, lineHeight, decoration) {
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
    trailing: (@Composable () -> Unit)? = null,
    onHeaderClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val counter = LocalCascadeCounter.current
    val slot = remember(counter) { counter?.next() ?: -1 }
    val headerInteraction = remember { MutableInteractionSource() }
    val headerPressed by headerInteraction.collectIsPressedAsState()
    val headerBg by animateColorAsState(
        targetValue = if (headerPressed && onHeaderClick != null) TclColors.AccentPale2 else Color.Transparent,
        animationSpec = tween(if (headerPressed) 120 else 180, easing = LinearEasing),
        label = "cardHeaderPress"
    )
    val body: @Composable () -> Unit = {
        Box(
            modifier = (if (slot >= 0) Modifier else modifier)
                .fillMaxWidth()
                .clip(CardShape)
                .background(brush = TclColors.cardBrush, shape = CardShape)
                .border(1.dp, TclColors.CardBorder, CardShape)
        ) {
            Column(Modifier.fillMaxWidth()) {
                if (title != null) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(
                                if (onHeaderClick != null) {
                                    Modifier
                                        .tclPress(headerPressed, 0.99f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(headerBg)
                                        .clickable(
                                            interactionSource = headerInteraction,
                                            indication = null,
                                            onClick = onHeaderClick
                                        )
                                } else {
                                    Modifier
                                }
                            )
                            .padding(start = 15.dp, end = 15.dp, top = 12.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TclText(title, 13f, TclColors.Text, FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (trailing != null) trailing()
                    }
                }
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
                    content = content
                )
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
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val context = LocalContext.current
    val baseBg = when (type) {
        TclButtonType.Theme -> TclColors.AccentDark
        TclButtonType.Dark -> Color(0xFF19191E).copy(alpha = 214f / 255f)
        else -> if (TclColors.dark) Color.White.copy(alpha = 22f / 255f) else Color.White.copy(alpha = 85f / 255f)
    }
    val hoverBg = when (type) {
        TclButtonType.Theme -> TclColors.Accent
        TclButtonType.Dark -> Color(0xFF29292F).copy(alpha = 230f / 255f)
        TclButtonType.Red -> if (TclColors.dark) TclColors.Red.copy(alpha = 0.20f) else Color(0xFFFBDDDD).copy(alpha = 128f / 255f)
        else -> TclColors.AccentPale3
    }
    val baseBorder = when (type) {
        TclButtonType.Theme, TclButtonType.Dark -> Color.Transparent
        TclButtonType.Red -> TclColors.RedDark
        TclButtonType.Highlight -> TclColors.AccentDark
        else -> TclColors.Text
    }
    val hoverBorder = when (type) {
        TclButtonType.Theme, TclButtonType.Dark -> Color.Transparent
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
    val colorMs = animDuration(if (pressed) 100 else if (type == TclButtonType.Theme) 100 else 200, LauncherPrefs.animSpeed)
    val bg by animateColorAsState(if (pressed) hoverBg else baseBg, tween(colorMs, easing = FluentOut3), label = "btnBg")
    val borderColor by animateColorAsState(
        if (pressed) hoverBorder else baseBorder,
        tween(colorMs, easing = FluentOut3),
        label = "btnBorder"
    )
    val textColor by animateColorAsState(
        if (pressed) hoverText else baseText,
        tween(colorMs, easing = FluentOut3),
        label = "btnText"
    )
    Box(
        modifier = modifier
            .heightIn(min = 34.dp)
            .widthIn(min = 64.dp)
            .tclPress(pressed, 0.955f)
            .clip(RoundedCornerShape(4.dp))
            .background(if (enabled) bg else baseBg.copy(alpha = 0.35f))
            .border(1.dp, if (enabled) borderColor else baseBorder.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
            .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
                Haptics.click(context)
                onClick()
            }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        TclText(
            text,
            13f,
            if (enabled) textColor else textColor.copy(alpha = 0.5f),
            FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
fun TclIconButton(
    icon: Int,
    size: Dp = 28.dp,
    iconSize: Dp = 16.dp,
    tint: Color = TclColors.Text,
    background: Color = Color.Transparent,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val context = LocalContext.current
    val shownTint by animateColorAsState(
        targetValue = if (pressed) TclColors.Accent else tint,
        animationSpec = tween(animDuration(if (pressed) 120 else 150, LauncherPrefs.animSpeed)),
        label = "iconTint"
    )
    val shownBg by animateColorAsState(
        targetValue = if (pressed && background == Color.Transparent) {
            Color.White.copy(alpha = 50f / 255f)
        } else {
            background
        },
        animationSpec = tween(animDuration(if (pressed) 120 else 150, LauncherPrefs.animSpeed)),
        label = "iconBg"
    )
    Box(
        Modifier
            .size(size)
            .tclPress(pressed, 0.9f)
            .clip(RoundedCornerShape(5.dp))
            .background(shownBg)
            .clickable(interactionSource = interaction, indication = null) {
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
    onClick: () -> Unit
) {
    val fg = if (highlight) TclColors.Accent else TclColors.Text
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val context = LocalContext.current
    val bg by animateColorAsState(
        targetValue = if (pressed) {
            TclColors.AccentPale2
        } else {
            TclColors.AccentPale3.copy(alpha = 1f / 255f)
        },
        animationSpec = tween(animDuration(if (pressed) 70 else 100, LauncherPrefs.animSpeed)),
        label = "iconTextBg"
    )
    Row(
        Modifier
            .height(27.dp)
            .tclPress(pressed, 0.97f)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null) {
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
    onClick: () -> Unit
) {
    val duration = animDuration(120, LauncherPrefs.animSpeed)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val context = LocalContext.current
    val bg by animateColorAsState(
        targetValue = when {
            selected -> Color.White
            pressed -> Color(0xFFEAF2FE).copy(alpha = 120f / 255f)
            else -> Color(0xFFEAF2FE).copy(alpha = 1f / 255f)
        },
        animationSpec = tween(
            if (pressed) animDuration(60, LauncherPrefs.animSpeed) else if (!selected) {
                animDuration(150, LauncherPrefs.animSpeed)
            } else {
                duration
            }
        ),
        label = "titleTabBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) TclColors.Accent else Color.White,
        animationSpec = tween(duration),
        label = "titleTabFg"
    )
    Row(
        Modifier
            .height(27.dp)
            .clip(RoundedCornerShape(13.5.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null) {
                Haptics.click(context)
                onClick()
            }
            .padding(horizontal = if (iconOnly) 8.dp else if (compact) 7.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        TclIcon(icon, if (compact) 14.dp else 16.dp, fg)
        if (!iconOnly) {
            Spacer(Modifier.width(if (compact) 5.dp else 8.dp))
            TclText(
                text,
                if (compact) 12f else 13f,
                fg,
                FontWeight.Medium,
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
fun Sidebar(
    width: Dp,
    contentPadding: PaddingValues = PaddingValues(vertical = 6.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val onRight = LocalSidebarOnRight.current
    val exit = LocalPageExit.current
    val cover = LocalSidebarCover.current
    val slot = LocalSidebarCoverSlot.current
    val widthPx = with(LocalDensity.current) { width.toPx() }
    val sidebarColor = TclColors.Sidebar
    LaunchedEffect(widthPx, cover, slot) {
        if (cover == null || slot == null) return@LaunchedEffect
        cover.report(slot, widthPx)
    }
    androidx.compose.runtime.DisposableEffect(cover, slot) {
        onDispose {
            if (cover != null && slot != null) cover.clear(slot)
        }
    }
    Box(
        Modifier
            .width(width)
            .fillMaxHeight()
            .then(if (cover == null) Modifier.background(sidebarColor) else Modifier)
            .graphicsLayer {
                val p = exit?.value ?: 0f
                alpha = 1f - p
                scaleX = 1f - 0.03f * p
                scaleY = 1f - 0.03f * p
            }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(contentPadding)
        ) {
            content()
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
    sidebar: @Composable ColumnScope.() -> Unit,
    content: @Composable RowScope.() -> Unit
) {
    val onRight = LocalSidebarOnRight.current
    val exit = LocalPageExit.current
    val exitRise = with(LocalDensity.current) { 10.dp.toPx() }
    val cascadedSidebar: @Composable ColumnScope.() -> Unit = {
        AutoCascadeContent { this.sidebar() }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 640.dp
        if (!compact) {
            Row(Modifier.fillMaxSize()) {
                if (!onRight) Sidebar(width, contentPadding, cascadedSidebar)
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val p = exit?.value ?: 0f
                            alpha = 1f - p
                            translationY = -exitRise * p
                        }
                ) { content() }
                if (onRight) Sidebar(width, contentPadding, cascadedSidebar)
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
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .graphicsLayer {
                            val p = exit?.value ?: 0f
                            alpha = 1f - p
                            translationY = -exitRise * p
                        }
                ) { content() }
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
                        LocalSidebarCoverSlot provides null
                    ) {
                        Sidebar(drawerWidth, contentPadding, cascadedSidebar)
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
    iconTint: Color = if (selected) TclColors.Accent else TclColors.Text,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val context = LocalContext.current
    val closeCompactSidebar = LocalCompactSidebarClose.current
    val listScale = remember { Animatable(1f) }
    LaunchedEffect(pressed) {
        if (LauncherPrefs.animSpeed <= 0) {
            listScale.snapTo(if (pressed) 0.98f else 1f)
            return@LaunchedEffect
        }
        if (pressed) {
            listScale.animateTo(0.98f, tween(animDuration(108, LauncherPrefs.animSpeed), easing = FluentOut3))
        } else if (listScale.value < 0.999f) {
            listScale.animateTo(1f, tween(animDuration(144, LauncherPrefs.animSpeed), easing = FluentOut3))
        }
    }
    val listBg by animateColorAsState(
        targetValue = if (pressed) TclColors.AccentPale2 else Color.Transparent,
        animationSpec = tween(
            animDuration(if (pressed) 120 else 180, LauncherPrefs.animSpeed),
            easing = LinearEasing
        ),
        label = "sideItemBg"
    )
    val counter = LocalCascadeCounter.current
    val slot = remember(counter) { counter?.next() ?: -1 }
    val body: @Composable BoxScope.() -> Unit = {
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
                .clickable(interactionSource = interaction, indication = null) {
                    Haptics.click(context)
                    closeCompactSidebar?.invoke()
                    onClick()
                }
                .padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(if (selected) TclColors.Accent else Color.Transparent)
            )
            Spacer(Modifier.width(2.dp))
            Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
                TclIcon(icon, 16.dp, iconTint)
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                TclText(
                    title,
                    if (height >= 40.dp) 14f else 13f,
                    if (selected) TclColors.Accent else TclColors.Text,
                    FontWeight.Normal,
                    maxLines = 1
                )
                if (!subtitle.isNullOrEmpty()) {
                    TclText(
                        subtitle,
                        11.5f,
                        if (selected) TclColors.AccentLight else TclColors.TextSecondary,
                        maxLines = 1,
                        lineHeight = 13f
                    )
                }
            }
            if (trailing != null) {
                val showActions = hovered || LauncherPrefs.listButtonsAlways
                Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
                    if (showActions) trailing()
                }
            }
        }
    }
    if (slot >= 0) {
        PageEnterBlock(slot, Modifier.fillMaxWidth(), rise = 12f) { body() }
    } else {
        Box(Modifier.fillMaxWidth()) { body() }
    }
}

@Composable
fun SidebarLabel(
    text: String,
    modifier: Modifier = Modifier,
    alpha: Float = 0.6f,
    contentPadding: PaddingValues = PaddingValues(start = 13.dp, top = 8.dp, bottom = 4.dp)
) {
    TclText(
        text,
        12f,
        TclColors.Text.copy(alpha = alpha),
        modifier = modifier.padding(contentPadding),
        maxLines = 1
    )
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

private fun popupBackground(pct: Int): Color {
    val base = TclColors.DialogBg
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
            launch { alpha.animateTo(1f, tween(animDuration(130, LauncherPrefs.animSpeed))) }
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
            launch { alpha.animateTo(0f, tween(animDuration(80, LauncherPrefs.animSpeed))) }
            launch { menuScale.animateTo(0.96f, tween(animDuration(90, LauncherPrefs.animSpeed))) }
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
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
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
                .border(1.dp, TclColors.Text.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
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
    val duration = animDuration(180, LauncherPrefs.animSpeed)
    val border by animateColorAsState(
        targetValue = if (checked) TclColors.AccentDark else TclColors.Text,
        animationSpec = tween(duration),
        label = "checkboxBorder"
    )
    val mark by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(duration),
        label = "checkboxMark"
    )
    Row(
        Modifier.clickNoRipple { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .padding(start = 1.dp)
                .size(18.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(TclColors.fieldBg)
                .border(1.1.dp, border, RoundedCornerShape(3.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (mark > 0.01f) {
                TclIcon(
                    TclIcons.check,
                    11.dp,
                    TclColors.AccentDark,
                    Modifier.scale(mark).alpha(mark)
                )
            }
        }
        Spacer(Modifier.width(7.dp))
        TclText(text, 13f, TclColors.Text)
    }
}

@Composable
fun TclRadio(selected: Boolean, text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val duration = animDuration(180, LauncherPrefs.animSpeed)
    val border by animateColorAsState(
        targetValue = if (selected) TclColors.AccentDark else (if (enabled) TclColors.Text else TclColors.TextFaint),
        animationSpec = tween(duration),
        label = "radioBorder"
    )
    val dot by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(duration),
        label = "radioDot"
    )
    Row(
        Modifier.clickNoRipple { if (enabled) onClick() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(19.dp, 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(TclColors.fieldBg)
                    .border(1.1.dp, border, CircleShape)
            )
            if (dot > 0.01f) {
                Box(
                    Modifier
                        .size(9.dp)
                        .scale(dot)
                        .alpha(dot)
                        .clip(CircleShape)
                        .background(TclColors.AccentDark)
                )
            }
        }
        Spacer(Modifier.width(7.dp))
        TclText(text, 13f, if (enabled) TclColors.Text else TclColors.TextFaint, maxLines = 1)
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
    // A degenerate range (memory ceiling equal to floor) would divide by zero
    // and pass NaN width into drawRoundRect; guard the span itself.
    val span = max - min
    val fraction = if (span > 0f) ((value - min) / span).coerceIn(0f, 1f) else 0f
    val gestures = if (enabled) Modifier
        .pointerInput(min, max) {
            detectTapGestures { offset ->
                val f = (offset.x / widthPx).coerceIn(0f, 1f)
                onValueChange(min + f * span)
            }
        }
        .pointerInput(min, max) {
            detectHorizontalDragGestures { change, _ ->
                val f = (change.position.x / widthPx).coerceIn(0f, 1f)
                onValueChange(min + f * span)
            }
        } else Modifier
    Box(
        modifier
            .fillMaxWidth()
            .height(20.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .then(gestures)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val trackH = 4.dp.toPx()
            drawRoundRect(
                color = TclColors.Line.copy(alpha = 0.85f),
                topLeft = Offset(0f, cy - trackH / 2),
                size = Size(size.width, trackH),
                cornerRadius = CornerRadius(trackH / 2)
            )
            drawRoundRect(
                color = TclColors.Accent,
                topLeft = Offset(0f, cy - trackH / 2),
                size = Size(size.width * fraction, trackH),
                cornerRadius = CornerRadius(trackH / 2)
            )
            val x = size.width * fraction
            drawCircle(Color.White.copy(alpha = 0.9f), 7.dp.toPx(), Offset(x, cy))
            drawCircle(TclColors.Accent, 5.5.dp.toPx(), Offset(x, cy))
            drawCircle(Color.White, 5.5.dp.toPx(), Offset(x, cy), style = Stroke(1.5.dp.toPx()))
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
    Column(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TclText(label, 12.5f, if (enabled) TclColors.Text else TclColors.TextFaint, modifier = Modifier.weight(1f))
            TclText(
                "${value.roundToInt()}$suffix",
                11.5f,
                if (enabled) TclColors.TextSecondary else TclColors.TextFaint
            )
        }
        TclSlider(value, onChange, min = min, max = max, enabled = enabled)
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
        val compact = maxWidth < 430.dp
        if (compact) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (onClick != null) Modifier.clickNoRipple(onClick) else Modifier)
                    .padding(vertical = 5.dp)
            ) {
                TclText(label, 12.5f, TclColors.Text, lineHeight = 17f)
                if (description != null) {
                    TclText(description, 11.5f, TclColors.TextTertiary, lineHeight = 15f)
                }
                Spacer(Modifier.height(5.dp))
                control()
            }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(if (onClick != null) Modifier.clickNoRipple(onClick) else Modifier)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    TclText(label, 12.5f, TclColors.Text)
                    if (description != null) {
                        TclText(description, 11.5f, TclColors.TextTertiary, lineHeight = 15f)
                    }
                }
                Spacer(Modifier.width(8.dp))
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
    val counter = LocalCascadeCounter.current
    val slot = remember(counter) { counter?.next() ?: -1 }
    val body: @Composable () -> Unit = {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 500.dp
            if (compact) {
                Column(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
                    TclText(title, 22f, TclColors.Text, FontWeight.Bold, lineHeight = 28f)
                    TclText(subtitle, 12f, TclColors.Text.copy(alpha = 0.55f), lineHeight = 17f)
                    if (action != null) {
                        Spacer(Modifier.height(8.dp))
                        action()
                    }
                }
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        TclText(title, 30f, TclColors.Text, FontWeight.Bold, lineHeight = 38f)
                        TclText(subtitle, 13f, TclColors.Text.copy(alpha = 0.55f), lineHeight = 18f)
                    }
                    if (action != null) action()
                }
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
