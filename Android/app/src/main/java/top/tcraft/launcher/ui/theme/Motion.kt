package top.tcraft.launcher.ui.theme

import androidx.compose.animation.core.Easing
import kotlin.math.cos

// Mirrors Ui.fluentOut / Ui.fluentIn / Ui.backOut from the desktop build.
val FluentOut2 = Easing { t -> 1f - Math.pow((1f - t).toDouble(), 2.0).toFloat() }
val FluentOut3 = Easing { t -> 1f - Math.pow((1f - t).toDouble(), 3.0).toFloat() }
val FluentOut4 = Easing { t -> 1f - Math.pow((1f - t).toDouble(), 4.0).toFloat() }
val FluentIn2 = Easing { t -> t * t }
val FluentIn3 = Easing { t -> t * t * t }
val BackOut2 = Easing { t ->
    (1.0 - Math.pow((1.0 - t).toDouble(), 2.0) * cos(1.5 * Math.PI * t)).toFloat()
}

val BackOut15 = Easing { t ->
    (1.0 - Math.pow((1.0 - t).toDouble(), 1.5) * cos(1.5 * Math.PI * t)).toFloat()
}

// Mirrors the window intro interpolator in MainWindow.playIntro.
val IntroBack = Easing { t ->
    val u = t - 1.0
    (1.0 + 1.9 * u * u * u + 0.9 * u * u).toFloat()
}
