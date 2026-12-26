package top.tcraft.launcher.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.ui.theme.BackOut2
import top.tcraft.launcher.ui.theme.FluentIn2
import top.tcraft.launcher.ui.theme.FluentOut2
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.animDuration

@Stable
class TclDialogAnim {
    val mask = Animatable(0f)
    val cardAlpha = Animatable(0f)
    val cardY = Animatable(40f)
    val cardRotate = Animatable(-4f)

    suspend fun enter() {
        cardAlpha.snapTo(0f)
        cardY.snapTo(40f)
        cardRotate.snapTo(-4f)
        coroutineScope {
            launch {
                mask.animateTo(
                    0.353f,
                    tween(animDuration(200, LauncherPrefs.animSpeed), easing = LinearEasing)
                )
            }
            delay(animDuration(60, LauncherPrefs.animSpeed).toLong())
            launch {
                cardAlpha.animateTo(
                    1f,
                    tween(animDuration(120, LauncherPrefs.animSpeed), easing = LinearEasing)
                )
            }
            launch {
                cardY.animateTo(
                    0f,
                    tween(animDuration(300, LauncherPrefs.animSpeed), easing = BackOut2)
                )
            }
            launch {
                cardRotate.animateTo(
                    0f,
                    tween(animDuration(300, LauncherPrefs.animSpeed), easing = FluentOut2)
                )
            }
        }
    }

    suspend fun exit() {
        coroutineScope {
            delay(animDuration(20, LauncherPrefs.animSpeed).toLong())
            launch {
                cardAlpha.animateTo(
                    0f,
                    tween(animDuration(80, LauncherPrefs.animSpeed), easing = LinearEasing)
                )
            }
            launch {
                cardY.animateTo(
                    20f,
                    tween(animDuration(150, LauncherPrefs.animSpeed), easing = FluentOut3)
                )
            }
            launch {
                cardRotate.animateTo(
                    6f,
                    tween(animDuration(150, LauncherPrefs.animSpeed), easing = FluentIn2)
                )
            }
            launch {
                mask.animateTo(
                    0f,
                    tween(
                        animDuration(200, LauncherPrefs.animSpeed),
                        delayMillis = animDuration(30, LauncherPrefs.animSpeed),
                        easing = LinearEasing
                    )
                )
            }
            delay(animDuration(230, LauncherPrefs.animSpeed).toLong())
        }
    }
}

@Composable
fun rememberTclDialogAnim(): TclDialogAnim = remember { TclDialogAnim() }

fun Modifier.tclDialogTransform(anim: TclDialogAnim): Modifier = graphicsLayer {
    alpha = anim.cardAlpha.value
    translationY = anim.cardY.value * density
    rotationZ = anim.cardRotate.value
    transformOrigin = TransformOrigin(0f, 0.5f)
}

val LocalTclDialogAnim = staticCompositionLocalOf<TclDialogAnim> { error("TclDialogAnim is not provided") }
val LocalTclDialogDismiss = staticCompositionLocalOf<() -> Unit> { {} }

@Composable
fun TclDialogWindow(
    onDismiss: () -> Unit,
    dismissible: Boolean = true,
    dismissOnMask: Boolean = true,
    content: @Composable BoxWithConstraintsScope.() -> Unit
) {
    val anim = rememberTclDialogAnim()
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                anim.exit()
                onDismiss()
            }
        }
    }
    val requestClose: () -> Unit = if (dismissible) close else ({})
    Dialog(
        onDismissRequest = requestClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = false
        )
    ) {
        val view = LocalView.current
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        SideEffect { dialogWindow?.setDimAmount(0f) }
        if (!dismissible) BackHandler(enabled = true) { }
        CompositionLocalProvider(
            LocalTclDialogAnim provides anim,
            LocalTclDialogDismiss provides close
        ) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = anim.mask.value))
                    .then(
                        if (dismissOnMask && dismissible) Modifier.clickNoRipple { requestClose() }
                        else Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                    ),
                contentAlignment = Alignment.Center,
                content = content
            )
        }
    }
    LaunchedEffect(Unit) { anim.enter() }
}

@Composable
fun TclDialogOverlay(
    anim: TclDialogAnim,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    content: @Composable BoxWithConstraintsScope.() -> Unit
) {
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = anim.mask.value))
            .then(
                onDismiss?.let { Modifier.clickNoRipple(it) }
                    ?: Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}
