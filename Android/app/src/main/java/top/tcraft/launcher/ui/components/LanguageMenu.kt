@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package top.tcraft.launcher.ui.components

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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import top.tcraft.launcher.Lang
import top.tcraft.launcher.ui.theme.TclColors

// Language dropdown drawn on the root layer; avoids opening a separate popup window from the title bar.
@Composable
fun LanguageMenuOverlay(topOffset: Dp, endOffset: Dp, onDismiss: () -> Unit) {
    Box(Modifier.fillMaxSize().zIndex(16f)) {
        Box(Modifier.matchParentSize().clickNoRipple { onDismiss() })
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .padding(top = topOffset, end = endOffset)
                .width(210.dp)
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