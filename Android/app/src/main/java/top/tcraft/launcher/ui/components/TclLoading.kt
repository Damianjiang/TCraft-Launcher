package top.tcraft.launcher.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.PickaxeStage
import top.tcraft.launcher.ui.theme.TclColors
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.drawscope.rotate

@Composable
private fun rememberPickaxeTime(active: Boolean): androidx.compose.runtime.State<Float> {
    val transition = rememberInfiniteTransition(label = "tclPickaxe")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = PickaxeStage.CYCLE_MS,
        animationSpec = infiniteRepeatable(
            animation = tween(PickaxeStage.CYCLE_MS.toInt(), easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tclPickaxeTime"
    )
}

@Composable
fun TclLoading(
    modifier: Modifier = Modifier,
    size: Dp = 76.dp,
    text: String? = null,
    color: Color = TclColors.Accent,
    active: Boolean = true,
    width: Dp? = null,
    height: Dp? = null
) {
    val h = height ?: size
    val hasText = !text.isNullOrEmpty()
    val w = width ?: (if (hasText) (h * 2.4f).coerceAtLeast(160.dp) else (h * 1.6f).coerceAtLeast(56.dp))
    val stageH = PickaxeStage.stageHeightFor(h.value, hasText)
    val k = stageH / PickaxeStage.H

    // Read animation clock in draw phase so frames only invalidate draw, not composition.
    val clock = if (active) rememberPickaxeTime(true) else null
    val path = remember { PathParser().parsePathString(PickaxeStage.PATH).toPath() }
    val sparkPath = remember { PathParser().parsePathString(PickaxeStage.SPARK_PATH).toPath() }
    val bounds = remember { path.getBounds() }
    val gs = remember(bounds) { PickaxeStage.GLYPH_H / bounds.height.coerceAtLeast(0.001f) }
    val gw = remember(bounds, gs) { bounds.width * gs }
    val glyphCx = PickaxeStage.GLYPH_LEFT_X + gw / 2f

    Box(modifier = modifier.width(w).height(h), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(Modifier.width(PickaxeStage.W.dp * k).height(PickaxeStage.H.dp * k)) {
                Canvas(Modifier.fillMaxSize()) {
                    val t = clock?.value ?: 0f
                    val angle = if (active) PickaxeStage.angleAt(t) else PickaxeStage.REST_ANGLE
                    val alpha = if (active) PickaxeStage.sparkAlphaAt(t) else 0f
                    val stageScale = this.size.height / PickaxeStage.H
                    withTransform({
                        scale(stageScale, stageScale, pivot = Offset.Zero)
                    }) {
                        drawRect(
                            color = color,
                            topLeft = Offset(PickaxeStage.BAR_X, PickaxeStage.BAR_Y),
                            size = Size(PickaxeStage.BAR_W, PickaxeStage.BAR_H)
                        )
                        if (alpha > 0f) {
                            val sc = color.copy(alpha = alpha)
                            drawSpark(
                                sparkPath,
                                PickaxeStage.SPARK_LEFT_X + PickaxeStage.sparkDxAt(t, -1f),
                                PickaxeStage.SPARK_Y + PickaxeStage.sparkDyAt(t),
                                PickaxeStage.SPARK_LEFT_ROT,
                                sc
                            )
                            drawSpark(
                                sparkPath,
                                PickaxeStage.SPARK_RIGHT_X + PickaxeStage.sparkDxAt(t, 1f),
                                PickaxeStage.SPARK_Y + PickaxeStage.sparkDyAt(t),
                                PickaxeStage.SPARK_RIGHT_ROT,
                                sc
                            )
                        }
                        withTransform({
                            rotate(angle, pivot = Offset(PickaxeStage.PIVOT_X, PickaxeStage.PIVOT_Y))
                            translate(
                                glyphCx - bounds.center.x * gs,
                                PickaxeStage.GLYPH_CY - bounds.center.y * gs
                            )
                            scale(gs, gs, pivot = Offset.Zero)
                        }) {
                            drawPath(
                                path,
                                color,
                                style = Stroke(
                                    width = 2f / gs,
                                    miter = 10f,
                                    cap = StrokeCap.Butt,
                                    join = StrokeJoin.Miter
                                )
                            )
                        }
                    }
                }
            }
            if (hasText) {
                TclText(text.orEmpty(), 16f, TclColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun DrawScope.drawSpark(path: Path, x: Float, y: Float, rotation: Float, color: Color) {
    withTransform({
        translate(x, y)
        rotate(rotation, pivot = Offset.Zero)
    }) {
        drawPath(path, color)
    }
}

@Composable
fun TclLoadCard(
    title: String,
    stage: String,
    modifier: Modifier = Modifier,
    progress: Float = -1f
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(TclColors.cardBrush, shape)
            .border(1.dp, TclColors.CardBorder, shape)
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TclLoading(width = 56.dp, height = 40.dp, color = TclColors.Accent)
                Spacer(Modifier.width(10.dp))
                TclText(
                    title,
                    13.5f,
                    TclColors.Text,
                    FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (progress >= 0f) {
                val v = progress.coerceIn(0f, 1f)
                Box(
                    Modifier
                        .widthIn(max = 300.dp)
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(TclColors.Gray6)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(v)
                            .height(4.dp)
                            .background(TclColors.Accent)
                    )
                }
            }
            Row(
                Modifier.widthIn(max = 300.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TclText(
                    stage,
                    12f,
                    TclColors.Gray2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TclText(
                    if (progress >= 0f) "${kotlin.math.round(progress.coerceIn(0f, 1f) * 100).toInt()}%" else "",
                    11f,
                    TclColors.Gray3,
                    maxLines = 1
                )
            }
        }
    }
}
