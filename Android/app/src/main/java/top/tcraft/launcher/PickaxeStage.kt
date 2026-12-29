package top.tcraft.launcher

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow

object PickaxeStage {
    const val PATH =
        "M 963.6 858.2 410.816 305.504 C 508.116 213.304 609.204 196.8 711.104 128.6 " +
            "837.11367 49.573762 879.34045 50.334062 751.5 49.5 611.3 52 471.8 96.2 353.3 182.4 " +
            "309.8 155.7 252.1 161.2 214.5 198.9 176.9 236.6 171.3 294.2 198 337.7 111.8 456.3 " +
            "67.6 595.8 65.1 735.9 63.315254 883.82034 65.077966 837.29308 144.2 695.488 212.4 " +
            "593.588 228.888 492.4 321.088 395.2 L 873.9 948 c 0.60001 0.59999 1.6 0.6 2.2 0 " +
            "l 87.5 -87.5 c 0.6 -0.7 0.6 -1.6 0 -2.3 z"

    const val SPARK_PATH = "M0,0L2,0L1,4z"

    const val W = 60f
    const val H = 47f

    const val BAR_X = 0f
    const val BAR_Y = H - 2f
    const val BAR_W = 25f
    const val BAR_H = 2f

    const val PIVOT_X = 40f
    const val PIVOT_Y = 36f
    const val GLYPH_H = 35f
    const val GLYPH_LEFT_X = 10f
    const val GLYPH_CY = 6f + 17.5f

    const val SPARK_LEFT_X = 7f
    const val SPARK_RIGHT_X = 14f
    const val SPARK_Y = 41f
    const val SPARK_LEFT_ROT = -45f
    const val SPARK_RIGHT_ROT = 45f

    const val REST_ANGLE = 55f
    const val CYCLE_MS = 2400f

    fun clamp01(t: Double): Double = if (t < 0.0) 0.0 else if (t > 1.0) 1.0 else t

    fun fluentOut(p: Double, t: Double): Double = 1.0 - (1.0 - t).pow(p)

    fun easeBackP(p: Double, t: Double): Double = 1.0 - (1.0 - t).pow(p) * cos(1.5 * PI * t)

    // Ease-in: quadratic ramp below 0.2, linear slope above.
    fun fxEaseIn(t: Double): Double {
        val x = clamp01(t)
        val y = if (x < 0.2) (25.0 / 9.0) * x * x else (10.0 / 9.0) * x - (1.0 / 9.0)
        return clamp01(y)
    }

    // Ease-out: linear slope below 0.8, quadratic ramp above.
    fun fxEaseOut(t: Double): Double {
        val x = clamp01(t)
        val y = if (x <= 0.8) {
            (10.0 / 9.0) * x
        } else {
            -(25.0 / 9.0) * x * x + (50.0 / 9.0) * x - (16.0 / 9.0)
        }
        return clamp01(y)
    }

    // Symmetric ease-in-out piecewise curve.
    fun fxEaseBoth(t: Double): Double {
        val x = clamp01(t)
        val y = when {
            x < 0.2 -> 3.125 * x * x
            x > 0.8 -> -3.125 * x * x + 6.25 * x - 2.125
            else -> 1.25 * x - 0.125
        }
        return clamp01(y)
    }

    fun stageHeightFor(height: Float, hasText: Boolean): Float {
        val reserve = if (hasText) 24f else 2f
        return (height - reserve).coerceIn(18f, H)
    }

    private fun cycleTime(t: Float): Float = ((t % CYCLE_MS) + CYCLE_MS) % CYCLE_MS

    fun angleAt(t: Float): Float {
        val c = cycleTime(t)
        return when {
            c <= 250f -> 55f
            c <= 600f -> {
                val u = (c - 250f) / 350f
                (55.0 + (-20.0 - 55.0) * fxEaseIn(u.toDouble())).toFloat()
            }
            c <= 1500f -> {
                val u = (c - 600f) / 900f
                (-20.0 + (30.0 - -20.0) * fxEaseOut(u.toDouble())).toFloat()
            }
            else -> {
                val u = (c - 1500f) / 900f
                (30.0 + (55.0 - 30.0) * fluentOut(3.0, u.toDouble())).toFloat()
            }
        }
    }

    fun sparkAlphaAt(t: Float): Float {
        val c = cycleTime(t)
        return when {
            c < 1499f -> 0f
            c < 1500f -> c - 1499f
            c <= 1500f -> 1f
            c < 1650f -> (1.0 - (c - 1500f) / 150f).toFloat()
            else -> 0f
        }
    }

    private fun flyProgress(c: Float): Float {
        if (c <= 1500f) return 0f
        if (c <= 1680f) {
            val u = (c - 1500f) / 180.0
            return fluentOut(3.0, u).toFloat()
        }
        val u = ((c - 1680f) / 720f).coerceIn(0f, 1f)
        return 1f - u
    }

    fun sparkDxAt(t: Float, sign: Float): Float = 5f * sign * flyProgress(cycleTime(t))

    fun sparkDyAt(t: Float): Float = -6f * flyProgress(cycleTime(t))
}
