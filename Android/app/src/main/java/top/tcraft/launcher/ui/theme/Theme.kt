package top.tcraft.launcher.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class ThemePreset(val name: String, val color: Color, val hidden: Boolean = false)

val ThemePresets = listOf(
    ThemePreset("云溪蓝", Color(0xFF1370F3)),
    ThemePreset("竹露青", Color(0xFF3B8F7A)),
    ThemePreset("松涧绿", Color(0xFF2F7A43)),
    ThemePreset("杏阳黄", Color(0xFFD6A01E)),
    ThemePreset("檀木棕", Color(0xFF87592E)),
    ThemePreset("墨夜黑", Color(0xFF30343E)),
    ThemePreset("桃霞粉", Color(0xFFE2749A), true),
    ThemePreset("星雾紫", Color(0xFF7357C8), true),
    ThemePreset("暮霞金", Color(0xFFC98A2B), true),
    ThemePreset("熔岩橙", Color(0xFFE8621D)),
    ThemePreset("赤焰红", Color(0xFFD23329)),
    ThemePreset("海盐蓝", Color(0xFF3F9CC7)),
    ThemePreset("七曜彩", Color(0xFFE05A8A)),
    ThemePreset("曜光彩", Color(0xFF7A54D6)),
    ThemePreset("自定义", Color(0xFF1370F3)),
    ThemePreset("青柠绿", Color(0xFF86BF2A)),
    ThemePreset("薄荷绿", Color(0xFF2FBF92)),
    ThemePreset("靛夜蓝", Color(0xFF24408F)),
    ThemePreset("葡萄紫", Color(0xFF8B3FC0)),
    ThemePreset("雾霭蓝", Color(0xFF5B7A94)),
    ThemePreset("玫瑰金", Color(0xFFD99A8A), true),
    ThemePreset("深海青", Color(0xFF0E6B7A)),
    ThemePreset("苔藓绿", Color(0xFF5D7A3A)),
    ThemePreset("橄榄金", Color(0xFF8A7B2F)),
    ThemePreset("落霞橙", Color(0xFFD97A45)),
    ThemePreset("豆沙红", Color(0xFFA85757)),
    ThemePreset("藕荷紫", Color(0xFFA273B8), true),
    ThemePreset("墨松绿", Color(0xFF2B5F52)),
    ThemePreset("石板灰", Color(0xFF55606E)),
    ThemePreset("柠檬黄", Color(0xFFC9B52A)),
    ThemePreset("月白蓝", Color(0xFF6F8FB8))
)

class TclPalette(
    val Accent: Color,
    val AccentDark: Color,
    val AccentLight: Color,
    val AccentPale: Color,
    val AccentPale2: Color,
    val AccentPale3: Color,
    val AccentText: Color,
    val titleEdge: Color,
    val titleCenter: Color,
    val titleBrush: Brush,
    val bodyBrush: Brush,
    val cardBrush: Brush,
    val cardBg: Color,
    val fieldBg: Color,
    val CardBorder: Color,
    val Sidebar: Color,
    val DialogBg: Color,
    val dark: Boolean = false
) {
    val Text = if (dark) Color(0xFFE6E8EB) else Color(0xFF343D4A)
    val TextSecondary = if (dark) Color(0xFFA8ADB5) else Color(0xFF737373)
    val TextTertiary = if (dark) Color(0xFF8B939E) else Color(0xFF8C8C8C)
    val TextFaint = if (dark) Color(0xFF6E757F) else Color(0xFFA6A6A6)
    val Line = if (dark) Color(0xFF3B4047) else Color(0xFFCCCCCC)

    val Green = if (dark) Color(0xFF4CC98A) else Color(0xFF2BA55C)
    val Red = if (dark) Color(0xFFFF6B6B) else Color(0xFFFF4C4C)
    val RedDark = if (dark) Color(0xFFFF7A6E) else Color(0xFFCE2111)
    val Orange = if (dark) Color(0xFFF2A34C) else Color(0xFFE8871E)
}

private data class Hsl(val hue: Float, val sat: Float, val light: Float)

private fun hslOf(color: Color): Hsl {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = max(r, max(g, b))
    val min = min(r, min(g, b))
    val l = (max + min) / 2f
    val d = max - min
    val s = if (d == 0f) 0f else d / (1f - abs(2f * l - 1f))
    val h = when {
        d == 0f -> 0f
        max == r -> ((g - b) / d % 6f + 6f) % 6f * 60f
        max == g -> ((b - r) / d + 2f) * 60f
        else -> ((r - g) / d + 4f) * 60f
    }
    return Hsl(h, s, l)
}

fun hsl(hue: Float, satPercent: Float, lightPercent: Float): Color {
    val s = (satPercent / 100f).coerceIn(0f, 1f)
    val l = (lightPercent / 100f).coerceIn(0f, 1f)
    val c = (1f - abs(2f * l - 1f)) * s
    val hp = (((hue % 360f) + 360f) % 360f) / 60f
    val x = c * (1f - abs(hp % 2f - 1f))
    val r1: Float
    val g1: Float
    val b1: Float
    when {
        hp < 1f -> { r1 = c; g1 = x; b1 = 0f }
        hp < 2f -> { r1 = x; g1 = c; b1 = 0f }
        hp < 3f -> { r1 = 0f; g1 = c; b1 = x }
        hp < 4f -> { r1 = 0f; g1 = x; b1 = c }
        hp < 5f -> { r1 = x; g1 = 0f; b1 = c }
        else -> { r1 = c; g1 = 0f; b1 = x }
    }
    val m = l - c / 2f
    return Color(
        (r1 + m).coerceIn(0f, 1f),
        (g1 + m).coerceIn(0f, 1f),
        (b1 + m).coerceIn(0f, 1f)
    )
}

private fun hsb(hue: Float, saturation: Float, brightness: Float): Color {
    val h = (((hue % 360f) + 360f) % 360f) / 60f
    val c = brightness * saturation
    val x = c * (1f - abs(h % 2f - 1f))
    val m = brightness - c
    val r1: Float
    val g1: Float
    val b1: Float
    when {
        h < 1f -> { r1 = c; g1 = x; b1 = 0f }
        h < 2f -> { r1 = x; g1 = c; b1 = 0f }
        h < 3f -> { r1 = 0f; g1 = c; b1 = x }
        h < 4f -> { r1 = 0f; g1 = x; b1 = c }
        h < 5f -> { r1 = x; g1 = 0f; b1 = c }
        else -> { r1 = c; g1 = 0f; b1 = x }
    }
    return Color(
        (r1 + m).coerceIn(0f, 1f),
        (g1 + m).coerceIn(0f, 1f),
        (b1 + m).coerceIn(0f, 1f)
    )
}

private fun hsbSat(color: Color): Float {
    val max = max(color.red, max(color.green, color.blue))
    val min = min(color.red, min(color.green, color.blue))
    return if (max <= 0f) 0f else (max - min) / max
}

private fun linear(v: Float): Double =
    if (v <= 0.03928f) v / 12.92 else ((v + 0.055) / 1.055).toDouble().pow(2.4)

private fun luminance(c: Color): Double =
    0.2126 * linear(c.red) + 0.7152 * linear(c.green) + 0.0722 * linear(c.blue)

private class ProportionalGradient(
    private val x0: Float,
    private val y0: Float,
    private val x1: Float,
    private val y1: Float,
    private val colors: List<Color>
) : ShaderBrush() {
    override fun createShader(size: Size): Shader = LinearGradientShader(
        from = Offset(size.width * x0, size.height * y0),
        to = Offset(size.width * x1, size.height * y1),
        colors = colors
    )
}

fun buildPalette(
    base: Color,
    componentOpacity: Float,
    colorful: Boolean = true,
    titleHueOffset: Float = 0f,
    dark: Boolean = false
): TclPalette {
    val hsl = hslOf(base)
    val satP = hsl.sat * 100f
    val lightP = hsl.light * 100f
    val accentDark = hsl(hsl.hue, satP, (lightP - 10f).coerceAtLeast(if (dark) 30f else 8f))
    val accentLight = hsl(hsl.hue, satP, lightP + 10f)
    // Desktop Theme.accentText(): dark text on light surfaces, light text on dark surfaces.
    val accentText = if (dark) accentLight else accentDark
    // Desktop dark surfaces keep the accent hue in the translucent pale layers.
    val accentPale = if (dark) base else hsl(hsl.hue, satP, lightP + 25f)
    val accentPale2 = if (dark) base.copy(alpha = 0.22f) else hsl(hsl.hue, satP, lightP + 36f)
    val accentPale3 = if (dark) accentLight else hsl(hsl.hue, satP, lightP + 42f)

    val hsb = hsbSat(base)
    var topL = if (dark) 0.38f else 0.54f
    var edgeL = if (dark) 0.32f else 0.48f
    while (luminance(hsl(hsl.hue, hsb * 100f, topL * 100f)) > 0.2 && topL > 0.26f) {
        topL -= 0.02f
        edgeL -= 0.02f
    }
    val titleHue = hsl.hue + titleHueOffset
    val edge = hsl(titleHue, hsb * 100f, edgeL * 100f)
    val center = hsl(titleHue, hsb * 100f, topL * 100f)
    val titleBrush = Brush.horizontalGradient(listOf(edge, center, center, edge))

    val op = componentOpacity.coerceIn(0f, 1f)
    val cardAlpha = min(1f, 245f * op / 255f)
    val cardTop: Color
    val cardBottom: Color
    val cardMid: Color
    if (dark) {
        val darkBase = hsl(hsl.hue, (hsb * 26f).coerceAtMost(28f), 17f)
        cardTop = darkBase.copy(alpha = min(1f, cardAlpha + 0.08f))
        cardBottom = darkBase.copy(alpha = max(0.42f, cardAlpha * 0.88f))
        cardMid = darkBase.copy(alpha = cardTop.alpha + (cardBottom.alpha - cardTop.alpha) * 0.35f)
    } else {
        cardTop = Color.White.copy(alpha = min(1f, cardAlpha + 0.10f))
        cardBottom = Color.White.copy(alpha = max(0.08f, cardAlpha * 0.86f))
        cardMid = Color.White.copy(
            alpha = cardTop.alpha + (cardBottom.alpha - cardTop.alpha) * 0.35f
        )
    }
    val cardBrush: Brush = ProportionalGradient(0f, 0f, 0f, 1f, listOf(cardTop, cardMid, cardBottom))
    val fieldAlpha = min(1f, (245f * op + 25f) / 255f)

    val bodyBrush: Brush = when {
        dark && !colorful -> Brush.linearGradient(listOf(Color(0xFF121417), Color(0xFF121417)))
        dark -> {
            val bodySat = (hsb * 38f).coerceAtMost(30f)
            ProportionalGradient(
                0.9f, 0f, 0.1f, 1f,
                listOf(
                    hsl(hsl.hue - 15f, bodySat, 11f),
                    hsl(hsl.hue, bodySat, 13f),
                    hsl(hsl.hue + 15f, bodySat, 10f)
                )
            )
        }
        !colorful -> Brush.linearGradient(listOf(Color(0xFFF5F5F5), Color(0xFFF5F5F5)))
        else -> {
            val bodySat = hsb * 80f
            ProportionalGradient(
                0.9f, 0f, 0.1f, 1f,
                listOf(
                    hsl(hsl.hue - 15f, bodySat, 91f),
                    hsl(hsl.hue, bodySat, 91f),
                    hsl(hsl.hue + 15f, bodySat, 91f)
                )
            )
        }
    }

    return TclPalette(
        Accent = base,
        AccentDark = accentDark,
        AccentLight = accentLight,
        AccentPale = accentPale,
        AccentPale2 = accentPale2,
        AccentPale3 = accentPale3,
        AccentText = accentText,
        titleEdge = edge,
        titleCenter = center,
        titleBrush = titleBrush,
        bodyBrush = bodyBrush,
        cardBrush = cardBrush,
        cardBg = if (dark) hsl(hsl.hue, (hsb * 22f).coerceAtMost(24f), 17f).copy(alpha = cardAlpha)
        else Color.White.copy(alpha = cardAlpha),
        fieldBg = if (dark) hsl(hsl.hue, (hsb * 20f).coerceAtMost(22f), 23f).copy(alpha = min(1f, fieldAlpha + 0.10f))
        else Color.White.copy(alpha = fieldAlpha),
        CardBorder = if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.55f),
        Sidebar = if (dark) Color(0xFF16181C).copy(alpha = 210f / 255f) else Color.White.copy(alpha = 150f / 255f),
        // Match the desktop Theme.dark dialogBg.
        DialogBg = if (dark) Color(0xFF222831) else Color(0xFFFBFBFB),
        dark = dark
    )
}

var TclColors by mutableStateOf(buildPalette(ThemePresets[23].color, 0.5f))
private var currentThemeColor = ThemePresets[23].color
private var currentOpacity = 0.5f
private var currentColorful = true
private var currentTitleHueOffset = 0f
private var currentDark = false

fun applyThemeColor(
    color: Color,
    opacity: Float = currentOpacity,
    colorful: Boolean = currentColorful,
    titleHueOffset: Float = currentTitleHueOffset,
    dark: Boolean = currentDark
) {
    currentThemeColor = color
    currentOpacity = opacity
    currentColorful = colorful
    currentTitleHueOffset = titleHueOffset
    currentDark = dark
    TclColors = buildPalette(color, opacity, colorful, titleHueOffset, dark)
}

fun applyDarkMode(dark: Boolean) {
    applyThemeColor(currentThemeColor, currentOpacity, currentColorful, currentTitleHueOffset, dark)
}

fun applyComponentOpacity(opacity: Float) {
    applyThemeColor(currentThemeColor, opacity, currentColorful, currentTitleHueOffset)
}

fun applyBackgroundColorful(colorful: Boolean) {
    applyThemeColor(currentThemeColor, currentOpacity, colorful, currentTitleHueOffset)
}

fun applyThemePreset(index: Int) {
    val safe = index.coerceIn(ThemePresets.indices)
    var color = ThemePresets[safe].color
    if (safe == 12) {
        val hue = (hslOf(currentThemeColor).hue + 7f) % 360f
        // HSB brightness is the channel max (0..1); keep it on the HSB scale like desktop.
        val max = max(color.red, max(color.green, color.blue))
        color = hsb(hue, 0.85f, max)
    } else if (safe == 13) {
        color = hsl((Math.random() * 360).toFloat(), 75f, 58f)
    }
    applyThemeColor(color, titleHueOffset = 0f)
}

fun tclText(
    size: Float,
    color: Color = TclColors.Text,
    weight: FontWeight = FontWeight.Normal,
    lineHeight: Float = size * 1.5f
) = TextStyle(
    fontSize = size.sp,
    color = color,
    fontWeight = weight,
    lineHeight = lineHeight.sp,
    fontFamily = top.tcraft.launcher.TclFonts.family
)

val CardShape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)

fun animDuration(baseMs: Int, speedPercent: Int): Int {
    if (speedPercent <= 0) return 0
    return (baseMs * 100f / speedPercent.coerceIn(10, 200)).toInt().coerceAtLeast(0)
}
