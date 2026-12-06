package top.tcraft.launcher.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import top.tcraft.launcher.ui.theme.BackOut15
import top.tcraft.launcher.ui.theme.TclColors

private const val PICKAXE_PATH =
    "M 963.6 858.2 410.816 305.504 C 508.116 213.304 609.204 196.8 711.104 128.6 " +
        "837.11367 49.573762 879.34045 50.334062 751.5 49.5 611.3 52 471.8 96.2 353.3 182.4 " +
        "309.8 155.7 252.1 161.2 214.5 198.9 176.9 236.6 171.3 294.2 198 337.7 111.8 456.3 " +
        "67.6 595.8 65.1 735.9 63.315254 883.82034 65.077966 837.29308 144.2 695.488 212.4 " +
        "593.588 228.888 492.4 321.088 395.2 L 873.9 948 c 0.60001 0.59999 1.6 0.6 2.2 0 " +
        "l 87.5 -87.5 c 0.6 -0.7 0.6 -1.6 0 -2.3 z"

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
                55f at 250
                -20f at 600 using androidx.compose.animation.core.FastOutSlowInEasing
                30f at 1500 using androidx.compose.animation.core.LinearEasing
                55f at 2400 using BackOut15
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
                0f at 2399
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "spark"
    )
    val path = remember { PathParser().parsePathString(PICKAXE_PATH).toPath() }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Canvas(Modifier.size(size * 1.28f, size)) {
            val k = this.size.height / 47f
            val scale = 35f / 948f * k
            val left = this.size.width / 2f - 30f * k
            val top = 0f
            withTransform({
                translate(left, top)
                scale(scale, scale, pivot = Offset.Zero)
                rotate(angle, pivot = Offset(55f, 40f))
                translate(-62f, -45f)
            }) {
                drawPath(path, color, style = Stroke(width = 2f / scale))
            }
            if (spark > 0.05f) {
                val y = top + 41f * k
                val centerX = left + 10f * k
                drawLine(
                    color.copy(alpha = spark),
                    Offset(centerX - 6f * k, y),
                    Offset(centerX - 10f * k, y - 7f * k),
                    strokeWidth = 2f * k
                )
                drawLine(
                    color.copy(alpha = spark),
                    Offset(centerX + 6f * k, y),
                    Offset(centerX + 11f * k, y - 7f * k),
                    strokeWidth = 2f * k
                )
            }
        }
        if (!text.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            TclText(text, 12f, TclColors.TextSecondary, maxLines = 1)
        }
    }
}

@Composable
fun TclLoadCard(
    title: String,
    stage: String,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "loadCard")
    val shift by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 3200
                -0.35f at 0 using LinearEasing
                1.35f at 3200 using LinearEasing
            },
            repeatMode = RepeatMode.Restart
        ),
        label = "barShift"
    )
    Box(
        modifier
            .widthIn(max = 380.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(TclColors.CardTop.copy(alpha = 0.72f))
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TclLoading(size = 34.dp)
                Spacer(Modifier.width(10.dp))
                TclText(title, 13f, TclColors.Text, FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(9.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(TclColors.Line.copy(alpha = 0.45f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.26f)
                        .height(4.dp)
                        .offset(x = (shift * 250).dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(TclColors.Accent)
                )
            }
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TclText(stage, 11.5f, TclColors.TextSecondary, maxLines = 1, modifier = Modifier.weight(1f))
            }
        }
    }
}
