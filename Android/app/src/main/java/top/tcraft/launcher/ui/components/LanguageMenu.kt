@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package top.tcraft.launcher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.ui.theme.BackOut15
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration

// Language dropdown drawn on the root layer; avoids opening a separate popup window from the title bar.
// Animation matches desktop Ui.expandIn / closeMenuCard: fade 130ms, scale 0.94->1 and
// translateY 10->0 over 220ms with back-out / fluent-out easing, and the reverse on close.
@Composable
fun LanguageMenuOverlay(
    open: Boolean,
    topOffset: Dp,
    endOffset: Dp,
    onDismiss: () -> Unit
) {
    var rendered by remember { mutableStateOf(open) }
    val alpha = remember { Animatable(if (open) 1f else 0f) }
    val menuScale = remember { Animatable(if (open) 1f else 0.94f) }
    val menuY = remember { Animatable(if (open) 0f else 10f) }

    LaunchedEffect(open) {
        if (open) {
            rendered = true
            alpha.snapTo(0f)
            menuScale.snapTo(0.94f)
            menuY.snapTo(10f)
            launch { alpha.animateTo(1f, tween(animDuration(130, LauncherPrefs.animSpeed))) }
            launch {
                menuScale.animateTo(
                    1f,
                    tween(animDuration(220, LauncherPrefs.animSpeed), easing = BackOut15)
                )
            }
            launch {
                menuY.animateTo(0f, tween(animDuration(220, LauncherPrefs.animSpeed), easing = FluentOut3))
            }
        } else if (rendered) {
            launch { alpha.animateTo(0f, tween(animDuration(80, LauncherPrefs.animSpeed))) }
            launch { menuScale.animateTo(0.96f, tween(animDuration(90, LauncherPrefs.animSpeed))) }
            delay(animDuration(90, LauncherPrefs.animSpeed).toLong())
            rendered = false
        }
    }
    if (!rendered) return

    Box(Modifier.fillMaxSize().zIndex(16f)) {
        Box(
            Modifier.matchParentSize().clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { if (open) onDismiss() }
        )
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = topOffset, end = endOffset)
                .width(210.dp)
                .graphicsLayer {
                    this.alpha = alpha.value
                    scaleX = menuScale.value
                    scaleY = menuScale.value
                    translationY = menuY.value
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                }
                .shadow(
                    18.dp,
                    RoundedCornerShape(10.dp),
                    ambientColor = TclColors.Text.copy(alpha = 0.26f),
                    spotColor = TclColors.Text.copy(alpha = 0.32f)
                )
                .clip(RoundedCornerShape(10.dp))
                .background(TclColors.DialogBg)
                .border(1.dp, TclColors.Text.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                .padding(8.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .verticalScroll(rememberScrollState())
        ) {
            Lang.languageLabels().forEachIndexed { index, name ->
                TclPopupMenuRow(
                    text = (if (index == Lang.mode) "✓  " else "") + Lang.translate(name),
                    selected = index == Lang.mode
                ) {
                    onDismiss()
                    Lang.switchTo(index)
                }
            }
        }
    }
}

@Composable
fun TclLanguageChips(modifier: Modifier = Modifier) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Lang.languageLabels().forEachIndexed { index, name ->
            TclButton(
                name,
                if (index == Lang.mode) TclButtonType.Highlight else TclButtonType.Normal,
                Modifier.height(28.dp)
            ) { Lang.switchTo(index) }
        }
    }
}
