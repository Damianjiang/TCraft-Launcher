package top.tcraft.launcher

// Shared stage for the pickaxe loader: 60x48 box, ground line near the bottom
// The whole swing stays above that line, the deepest stroke just touches it
object PickaxeStage {
    const val PATH =
        "M 963.6 858.2 410.816 305.504 C 508.116 213.304 609.204 196.8 711.104 128.6 " +
            "837.11367 49.573762 879.34045 50.334062 751.5 49.5 611.3 52 471.8 96.2 353.3 182.4 " +
            "309.8 155.7 252.1 161.2 214.5 198.9 176.9 236.6 171.3 294.2 198 337.7 111.8 456.3 " +
            "67.6 595.8 65.1 735.9 63.315254 883.82034 65.077966 837.29308 144.2 695.488 212.4 " +
            "593.588 228.888 492.4 321.088 395.2 L 873.9 948 c 0.60001 0.59999 1.6 0.6 2.2 0 " +
            "l 87.5 -87.5 c 0.6 -0.7 0.6 -1.6 0 -2.3 z"

    const val W = 60f
    const val H = 48f

    // Center of the ground line, the struck edge stops exactly here
    const val GROUND_Y = 40f
    const val GROUND_X0 = 6f
    const val GROUND_X1 = 44f
    const val IMPACT_X = 17f

    // Pivot on the handle end, the glyph's bottom right corner, so the swing stays in frame
    // Glyph is 21x21 centered at (32.5, 13.5), corner lands on (43, 24)
    // Pivot sits 15 above the ground and keeps a 30 degree tilt at impact
    const val PIVOT_X = 43f
    const val PIVOT_Y = 24f
    const val GLYPH_H = 21f
    const val GLYPH_CX = 32.5f
    const val GLYPH_CY = 13.5f

    // Lift, strike, recover, rest
    const val REST_ANGLE = 0f
    const val STRIKE_ANGLE = -75f
    const val LIFT_ANGLE = -30f

    // One cycle is 2.4s with impact fixed at 0.6s
    const val CYCLE_MS = 2400f
    const val REST_MS = 250f
    const val STRIKE_MS = 600f
    const val LIFT_MS = 1450f
    const val DEBRIS_MS = 220f

    // Piecewise motion shared by every pickaxe loader so the Compose and View
    // renderers play identical frames from a single linear time driver
    fun angleAt(t: Float): Float {
        val c = ((t % CYCLE_MS) + CYCLE_MS) % CYCLE_MS
        return when {
            c <= REST_MS -> REST_ANGLE
            c <= STRIKE_MS -> lerp(REST_ANGLE, STRIKE_ANGLE, easeIn((c - REST_MS) / (STRIKE_MS - REST_MS)))
            c <= LIFT_MS -> lerp(STRIKE_ANGLE, LIFT_ANGLE, easeOut((c - STRIKE_MS) / (LIFT_MS - STRIKE_MS)))
            else -> lerp(LIFT_ANGLE, REST_ANGLE, easeOutCubic((c - LIFT_MS) / (CYCLE_MS - LIFT_MS)))
        }
    }

    fun debrisAt(t: Float): Float {
        val c = t % CYCLE_MS
        return if (c <= STRIKE_MS) 0f else ((c - STRIKE_MS) / DEBRIS_MS).coerceIn(0f, 1f)
    }

    fun flashAt(t: Float): Float {
        val c = t % CYCLE_MS
        if (c < STRIKE_MS || c > STRIKE_MS + 150f) return 0f
        return 1f - (c - STRIKE_MS) / 150f
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
    private fun easeIn(t: Float) = t * t
    private fun easeOut(t: Float) = 1f - (1f - t) * (1f - t)
    private fun easeOutCubic(t: Float) = 1f - Math.pow((1f - t).toDouble(), 3.0).toFloat()
}
