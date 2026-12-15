package top.tcraft.launcher.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.PickaxeStage
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.TclColors

private val JfxEaseIn = CubicBezierEasing(0.42f, 0f, 1f, 1f)
private val JfxEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

private class Motion(val angle: Float, val debris: Float, val flash: Float)

@Composable
private fun rememberPickaxeMotion(animated: Boolean): Motion {
    if (!animated) return Motion(PickaxeStage.REST_ANGLE, 0f, 0f)
    val transition = rememberInfiniteTransition(label = "tclLoading")
    val angle by transition.animateFloat(
        initialValue = PickaxeStage.REST_ANGLE,
        targetValue = PickaxeStage.REST_ANGLE,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = PickaxeStage.CYCLE_MS.toInt()
                PickaxeStage.REST_ANGLE at 0 using LinearEasing
                PickaxeStage.REST_ANGLE at PickaxeStage.REST_MS.toInt() using LinearEasing
                PickaxeStage.STRIKE_ANGLE at PickaxeStage.STRIKE_MS.toInt() using JfxEaseIn
                PickaxeStage.LIFT_ANGLE at PickaxeStage.LIFT_MS.toInt() using JfxEaseOut
                PickaxeStage.REST_ANGLE at PickaxeStage.CYCLE_MS.toInt() using FluentOut3
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "pickaxeSwing"
    )
    // Debris bursts on impact and fades out from the strike frame
    val debris by transition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = PickaxeStage.CYCLE_MS.toInt()
                0f at 0
                0f at PickaxeStage.STRIKE_MS.toInt()
                0.04f at PickaxeStage.STRIKE_MS.toInt() + 16
                1f at PickaxeStage.STRIKE_MS.toInt() + PickaxeStage.DEBRIS_MS.toInt()
                0f at PickaxeStage.STRIKE_MS.toInt() + PickaxeStage.DEBRIS_MS.toInt() + 40
                0f at PickaxeStage.CYCLE_MS.toInt()
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "pickaxeDebris"
    )
    val flash by transition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = PickaxeStage.CYCLE_MS.toInt()
                0f at 0
                0f at PickaxeStage.STRIKE_MS.toInt()
                1f at PickaxeStage.STRIKE_MS.toInt() + 30
                0f at PickaxeStage.STRIKE_MS.toInt() + 150
                0f at PickaxeStage.CYCLE_MS.toInt()
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "pickaxeFlash"
    )
    return Motion(angle, debris, flash)
}

@Composable
fun TclLoading(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    text: String? = null,
    color: Color = TclColors.Accent
) {
    // Only a zero animation speed (explicit user opt-out) freezes the pickaxe
    val animated = LauncherPrefs.animSpeed > 0
    val motion = rememberPickaxeMotion(animated)
    val angle = motion.angle
    val debris = motion.debris
    val flash = motion.flash
    val path = remember { PathParser().parsePathString(PickaxeStage.PATH).toPath() }
    val bounds = remember { path.getBounds() }
    val glyphScale = remember(bounds) { PickaxeStage.GLYPH_H / bounds.height }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Canvas(
            Modifier
                .width(size * 1.3f)
                .height(size)
                .clipToBounds()
        ) {
            val k = ((this.size.height - 2f) / PickaxeStage.H).coerceAtLeast(0.2f)
            val stageW = PickaxeStage.W * k
            val stageH = PickaxeStage.H * k
            val left = (this.size.width - stageW) / 2f
            val top = (this.size.height - stageH) / 2f
            withTransform({
                translate(left, top)
                scale(k, k, pivot = Offset.Zero)
            }) {
                drawGround(color, flash)
                // Clip at the ground line so no frame draws below it
                clipRect(0f, 0f, PickaxeStage.W, PickaxeStage.GROUND_Y) {
                    withTransform({
                        rotate(angle, pivot = Offset(PickaxeStage.PIVOT_X, PickaxeStage.PIVOT_Y))
                        translate(
                            PickaxeStage.GLYPH_CX - bounds.center.x * glyphScale,
                            PickaxeStage.GLYPH_CY - bounds.center.y * glyphScale
                        )
                        scale(glyphScale, glyphScale, pivot = Offset.Zero)
                    }) {
                        drawPath(
                            path,
                            color,
                            style = Stroke(
                                width = 2.2f / glyphScale,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
                drawDebris(color, debris)
            }
        }
        if (!text.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            TclText(text, 16f, TclColors.Text, maxLines = 1)
        }
    }
}

// Ground line with a fainter echo below it, thickened briefly at the impact point
private fun DrawScope.drawGround(color: Color, flash: Float) {
    val y = PickaxeStage.GROUND_Y
    drawLine(
        color.copy(alpha = 0.28f),
        Offset(PickaxeStage.GROUND_X0 + 5f, y + 3.2f),
        Offset(PickaxeStage.GROUND_X1 - 6f, y + 3.2f),
        strokeWidth = 1.1f,
        cap = StrokeCap.Round
    )
    drawLine(
        color,
        Offset(PickaxeStage.GROUND_X0, y),
        Offset(PickaxeStage.GROUND_X1, y),
        strokeWidth = 2.2f,
        cap = StrokeCap.Round
    )
    if (flash > 0.01f) {
        drawLine(
            color,
            Offset(PickaxeStage.IMPACT_X - 4.5f, y),
            Offset(PickaxeStage.IMPACT_X + 4.5f, y),
            strokeWidth = 2.2f + 2.4f * flash,
            cap = StrokeCap.Round
        )
    }
}

// Impact debris: two chunks fly out spinning, a small one drifts up, all fade with distance
private fun DrawScope.drawDebris(color: Color, progress: Float) {
    if (progress <= 0.02f) return
    val eased = 1f - (1f - progress) * (1f - progress)
    val alpha = (1f - eased).coerceIn(0f, 1f)
    if (alpha <= 0.02f) return
    val y = PickaxeStage.GROUND_Y
    val x = PickaxeStage.IMPACT_X
    shard(x - 3.4f - 6.5f * eased, y - 1.2f - 7.4f * eased, -34f + 26f * eased, 1.5f, color.copy(alpha = alpha * 0.9f))
    shard(x + 3.2f + 5.6f * eased, y - 1.4f - 6.2f * eased, 30f - 22f * eased, 1.25f, color.copy(alpha = alpha * 0.85f))
    shard(x + 0.6f, y - 2.2f - 9.2f * eased, 12f + 18f * eased, 0.95f, color.copy(alpha = alpha * 0.7f))
}

private fun DrawScope.shard(x: Float, y: Float, rotation: Float, size: Float, color: Color) {
    rotate(rotation, pivot = Offset(x, y)) {
        val shape = Path().apply {
            moveTo(x - size, y + size * 0.5f)
            lineTo(x + size * 0.7f, y - size)
            lineTo(x + size, y + size * 0.8f)
            close()
        }
        drawPath(shape, color)
    }
}

@Composable
fun TclLoadCard(
    title: String,
    stage: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(TclColors.cardBrush, shape)
            .border(1.dp, TclColors.CardBorder, shape)
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TclLoading(size = 60.dp)
                Spacer(Modifier.width(12.dp))
                TclText(
                    title,
                    13.5f,
                    TclColors.Text,
                    FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TclText(
                    stage,
                    12f,
                    TclColors.TextSecondary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

