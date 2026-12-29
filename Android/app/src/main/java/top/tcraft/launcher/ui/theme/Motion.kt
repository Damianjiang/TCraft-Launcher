package top.tcraft.launcher.ui.theme

import androidx.compose.animation.core.Easing
import top.tcraft.launcher.PickaxeStage

val FluentOut2 = Easing { t -> PickaxeStage.fluentOut(2.0, t.toDouble()).toFloat() }
val FluentOut3 = Easing { t -> PickaxeStage.fluentOut(3.0, t.toDouble()).toFloat() }
val FluentOut4 = Easing { t -> PickaxeStage.fluentOut(4.0, t.toDouble()).toFloat() }
val FluentOut5 = Easing { t -> PickaxeStage.fluentOut(5.0, t.toDouble()).toFloat() }

val FluentIn2 = Easing { t -> (t * t) }
val FluentIn3 = Easing { t -> (t * t * t) }

val BackOut2 = Easing { t -> PickaxeStage.easeBackP(2.0, t.toDouble()).toFloat() }
val BackOut15 = Easing { t -> PickaxeStage.easeBackP(1.5, t.toDouble()).toFloat() }

val FxEaseIn = Easing { t -> PickaxeStage.fxEaseIn(t.toDouble()).toFloat() }
val FxEaseOut = Easing { t -> PickaxeStage.fxEaseOut(t.toDouble()).toFloat() }
val FxEaseBoth = Easing { t -> PickaxeStage.fxEaseBoth(t.toDouble()).toFloat() }

val EaseOutBackWeak = Easing { t ->
    val u = 1.0 - t
    (1.0 - u * u * kotlin.math.cos(1.5 * Math.PI * t)).toFloat()
}

val LeftItemEnterCurve = Easing { t ->
    val s = (t * 1.5f).coerceAtMost(1f)
    ((5.0 * PickaxeStage.fluentOut(3.0, s.toDouble()) +
        20.0 * PickaxeStage.easeBackP(2.0, t.toDouble())) / 25.0).toFloat()
}

val RightItemEnterCurve = Easing { t ->
    val s = (t * 1.4f).coerceAtMost(1f)
    ((5.0 * PickaxeStage.fluentOut(3.0, s.toDouble()) +
        11.0 * PickaxeStage.easeBackP(1.5, t.toDouble())) / 16.0).toFloat()
}

val BarGrowCurve = Easing { t ->
    val s = (t * 1.5f).coerceAtMost(1f)
    (0.4 * PickaxeStage.fluentOut(2.0, s.toDouble()) +
        0.6 * PickaxeStage.easeBackP(2.0, t.toDouble())).toFloat()
}

val FloatBtnShowCurve = Easing { t ->
    (0.3 * PickaxeStage.fluentOut(2.0, t.toDouble()) +
        0.7 * PickaxeStage.easeBackP(2.0, t.toDouble())).toFloat()
}
