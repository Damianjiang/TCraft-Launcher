package top.tcraft.launcher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tcraft.launcher.Haptics
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.R
import top.tcraft.launcher.TclFonts
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.theme.BarGrowCurve
import top.tcraft.launcher.ui.theme.FluentIn2
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration
import top.tcraft.launcher.ui.theme.tclText
import kotlin.math.min

@Composable
fun PcRawText(
    text: String,
    size: Float,
    color: Color = TclColors.Text,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    lineHeight: Float = size * 1.45f,
    textAlign: TextAlign? = null
) {
    val fontScale = TclFonts.fontScale
    Text(
        text = text,
        modifier = modifier,
        style = tclText(size, color, weight, lineHeight).copy(textAlign = textAlign ?: TextAlign.Unspecified),
        maxLines = maxLines,
        overflow = overflow
    )
}

fun loaderIconRes(name: String): Int = when (name) {
    "Fabric.png" -> R.drawable.fabric
    "Anvil.png" -> R.drawable.anvil
    "NeoForge.png" -> R.drawable.neoforge
    "GrassPath.png" -> R.drawable.grass_path
    "OptiFabric.png" -> R.drawable.optifabric
    "Egg.png" -> R.drawable.egg
    "CommandBlock.png" -> R.drawable.commandblock
    "GoldBlock.png" -> R.drawable.goldblock
    "CobbleStone.png" -> R.drawable.cobblestone
    "NoIcon.png" -> R.drawable.no_icon
    else -> R.drawable.grass
}

@Composable
fun TclListItem(
    icon: (@Composable () -> Unit)?,
    title: String,
    info: String? = null,
    height: Dp = 42.dp,
    selected: Boolean = false,
    infoColor: Color? = null,
    modifier: Modifier = Modifier,
    actions: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val speed = LauncherPrefs.animSpeed
    val context = androidx.compose.ui.platform.LocalContext.current

    val listScale = remember { Animatable(1f) }
    LaunchedEffect(pressed, hovered, selected, speed) {
        if (speed <= 0) {
            listScale.snapTo(1f)
            return@LaunchedEffect
        }
        when {
            pressed && !selected -> listScale.animateTo(
                0.98f,
                tween(animDuration(108, speed).coerceAtLeast(1), easing = FluentOut3)
            )
            listScale.value < 0.999f -> listScale.animateTo(
                1f,
                tween(animDuration(if (hovered) 144 else 540, speed).coerceAtLeast(1), easing = FluentOut3)
            )
            else -> Unit
        }
    }
    val listBg by animateColorAsState(
        targetValue = when {
            pressed && !selected -> TclColors.AccentPale2
            hovered -> TclColors.ListHoverBg
            else -> Color.Transparent
        },
        animationSpec = tween(
            animDuration(if (pressed || hovered) 120 else 180, speed).coerceAtLeast(1),
            easing = FluentOut3
        ),
        label = "pcListBg"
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
        label = "pcListTitle"
    )
    val normalInfo = if (selected) TclColors.AccentLight else TclColors.Gray2
    val shownInfoColor by animateColorAsState(
        targetValue = infoColor ?: normalInfo,
        animationSpec = tween(animDuration(120, speed).coerceAtLeast(1), easing = LinearEasing),
        label = "pcListInfo"
    )
    val barColor = TclColors.Accent
    val barRadius = 2.5.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer {
                scaleX = listScale.value
                scaleY = listScale.value
            }
            .clip(RoundedCornerShape(4.dp))
            .background(listBg)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = onClick != null
            ) {
                if (onClick != null) {
                    Haptics.click(context)
                    onClick()
                }
            }
            .padding(start = 1.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(5.dp)
                .height(height)
                .drawBehind {
                    val hPx = barHeight.value * density
                    if (hPx > 0f && barAlpha.value > 0f) {
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(0f, (size.height - hPx) / 2f),
                            size = Size(5.dp.toPx(), hPx),
                            cornerRadius = CornerRadius(barRadius.toPx(), barRadius.toPx()),
                            alpha = barAlpha.value
                        )
                    }
                }
        )
        if (icon != null) {
            Spacer(Modifier.width(2.dp))
            Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) { icon() }
            Spacer(Modifier.width(9.dp))
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            PcRawText(
                text = title,
                size = if (height < 40.dp) 13f else 14f,
                color = titleColor,
                maxLines = 1,
                lineHeight = if (height < 40.dp) 16f else 18f
            )
            if (!info.isNullOrEmpty()) {
                PcRawText(
                    text = info,
                    size = 11.5f,
                    color = shownInfoColor,
                    maxLines = 1,
                    lineHeight = 14f
                )
            }
        }
        if (actions != null) {
            Spacer(Modifier.width(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = { actions() }
            )
        }
    }
}

@Composable
fun TclHint(
    text: String,
    type: Int = 0,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    fgOverride: Color? = null,
    borderOverride: Color? = null,
    bgOverride: Color? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    translate: Boolean = true
) {
    val dark = TclColors.dark
    val fa = (LauncherPrefs.componentOpacity / 100f).coerceIn(0f, 1f)
    val bg: Color
    val border: Color
    val fg: Color
    val iconRes: Int
    when (type) {
        1 -> {
            bg = if (dark) Color(0xFFF57A00).copy(alpha = min(0.24f, fa)) else Color(0xFFFFEBD7).copy(alpha = fa)
            border = Color(0xFFF57A00)
            fg = if (dark) Color(0xFFFFA94D) else Color(0xFFD86C00)
            iconRes = TclIcons.triangle_alert
        }
        2 -> {
            bg = if (dark) Color(0xFFD82929).copy(alpha = min(0.26f, fa)) else Color(0xFFFFDDDF).copy(alpha = fa)
            border = if (dark) Color(0xFFFF7B7B) else Color(0xFFD82929)
            fg = if (dark) Color(0xFFFF8F8F) else Color(0xFFBF0B0B)
            iconRes = TclIcons.circle_minus
        }
        else -> {
            bg = (if (dark) Color(0xFF2F3742) else TclColors.Brush7).copy(alpha = fa)
            border = TclColors.AccentLight
            fg = if (dark) TclColors.AccentLight else TclColors.AccentDark
            iconRes = TclIcons.info
        }
    }
    val realFg = fgOverride ?: fg
    val inBlock = LocalInsidePageBlock.current
    val counter = LocalCascadeCounter.current
    val slot = remember(counter, inBlock) { if (inBlock || counter == null) -1 else counter.next() }

    val body: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(7.dp))
                .background(bgOverride ?: bg)
                .border(1.dp, borderOverride ?: border, RoundedCornerShape(7.dp))
                .then(if (onClick != null) Modifier.clickNoRipple(onClick) else Modifier)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TclIcon(icon ?: iconRes, 16.dp, realFg)
            PcRawText(
                text = if (translate) Lang.translate(text) else text,
                size = 12.5f,
                color = realFg,
                modifier = Modifier.weight(1f),
                maxLines = Int.MAX_VALUE
            )
            if (trailing != null) trailing()
        }
    }
    if (slot >= 0) {
        PageEnterBlock(slot, modifier) { body() }
    } else {
        Box(modifier.fillMaxWidth()) { body() }
    }
}

@Composable
fun UiPager(
    page: Int,
    totalPages: Int,
    totalItems: Int,
    onPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val pages = totalPages.coerceAtLeast(1)
    val cur = page.coerceIn(0, pages - 1)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val label = String.format(
            java.util.Locale.ROOT,
            Lang.translate("第 %d / %d 页 · 共 %d 项"),
            cur + 1,
            pages,
            totalItems
        )
        PcRawText(label, 11.5f, TclColors.Gray2, maxLines = 1)
        Spacer(Modifier.weight(1f))
        TclButton("上一页", TclButtonType.Normal, enabled = cur > 0) {
            if (cur > 0) onPage(cur - 1)
        }
        Spacer(Modifier.width(8.dp))
        TclButton("下一页", TclButtonType.Normal, enabled = cur + 1 < pages) {
            if (cur + 1 < pages) onPage(cur + 1)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PcFlowRow(
    modifier: Modifier = Modifier,
    horizontalGap: Dp = 12.dp,
    verticalGap: Dp = 8.dp,
    endAligned: Boolean = false,
    content: @Composable () -> Unit
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(
            horizontalGap,
            if (endAligned) Alignment.End else Alignment.Start
        ),
        verticalArrangement = Arrangement.spacedBy(verticalGap),
        content = { content() }
    )
}
