package top.tcraft.launcher.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.TclColors

private const val PICKAXE_PATH =
    "M 963.6 858.2 410.816 305.504 C 508.116 213.304 609.204 196.8 711.104 128.6 " +
        "837.11367 49.573762 879.34045 50.334062 751.5 49.5 611.3 52 471.8 96.2 353.3 182.4 " +
        "309.8 155.7 252.1 161.2 214.5 198.9 176.9 236.6 171.3 294.2 198 337.7 111.8 456.3 " +
        "67.6 595.8 65.1 735.9 63.315254 883.82034 65.077966 837.29308 144.2 695.488 212.4 " +
        "593.588 228.888 492.4 321.088 395.2 L 873.9 948 c 0.60001 0.59999 1.6 0.6 2.2 0 " +
        "l 87.5 -87.5 c 0.6 -0.7 0.6 -1.6 0 -2.3 z"

private const val STAGE_W = 60f
private const val STAGE_H = 47f
private val JfxEaseIn = CubicBezierEasing(0.42f, 0f, 1f, 1f)
private val JfxEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

@Composable
fun TclLoading(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    text: String? = null,
    color: Color = TclColors.Accent
) {
    val transition = rememberInfiniteTransition(label = "tclLoading")
    val angle by transition.animateFloat(
        initialValue = 55f,
        targetValue = 55f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 2400
                55f at 0 using LinearEasing
                55f at 250 using LinearEasing
                -20f at 600 using JfxEaseIn
                30f at 1500 using JfxEaseOut
                55f at 2400 using FluentOut3
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "pickaxeSwing"
    )
    val spark by transition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 2400
                0f at 0
                0f at 1499
                1f at 1500
                0f at 1650
                0f at 2400
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "spark"
    )
    val sparkFly by transition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 2400
                0f at 0
                0f at 1500
                1f at 1680 using FluentOut3
                0f at 2400 using LinearEasing
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "sparkFly"
    )
    val path = remember { PathParser().parsePathString(PICKAXE_PATH).toPath() }
    val bounds = remember { path.getBounds() }
    val sparkPath = remember {
        Path().apply {
            moveTo(0f, 0f)
            lineTo(2f, 0f)
            lineTo(1f, 4f)
            close()
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        val targetHeight = size.value
        Box(Modifier.width(size * 1.4f).height(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.width(size * 1.4f).height(size)) {
                val k = (targetHeight - 2f).coerceAtLeast(14f) / STAGE_H
                val stageW = STAGE_W * k
                val stageH = STAGE_H * k
                val left = (this.size.width - stageW) / 2f
                val top = (this.size.height - stageH) / 2f
                withTransform({
                    translate(left, top)
                    scale(k, k, pivot = Offset.Zero)
                }) {
                    drawLine(color, Offset(0f, 48f), Offset(25f, 48f), strokeWidth = 2f)
                    if (spark > 0.05f) {
                        val dx = 5f * sparkFly
                        val dy = 6f * sparkFly
                        withTransform({
                            translate(7f - dx, 41f - dy)
                            rotate(-45f, pivot = Offset.Zero)
                        }) {
                            drawPath(sparkPath, color.copy(alpha = spark))
                        }
                        withTransform({
                            translate(14f + dx, 41f - dy)
                            rotate(45f, pivot = Offset.Zero)
                        }) {
                            drawPath(sparkPath, color.copy(alpha = spark))
                        }
                    }
                    withTransform({
                        rotate(angle, pivot = Offset(55f, 40f))
                        translate(
                            10f + bounds.width * (35f / bounds.height) / 2f - bounds.center.x * (35f / bounds.height),
                            6f + 17.5f - bounds.center.y * (35f / bounds.height)
                        )
                        scale(35f / bounds.height, 35f / bounds.height, pivot = Offset.Zero)
                    }) {
                        drawPath(path, color, style = Stroke(width = 2f / (35f / bounds.height)))
                    }
                }
            }
        }
        if (!text.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            TclText(text, 16f, TclColors.Text, maxLines = 1)
        }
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
                TclLoading(size = 40.dp)
                Spacer(Modifier.width(10.dp))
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
                TclText("", 11f, TclColors.TextTertiary)
            }
        }
    }
}
