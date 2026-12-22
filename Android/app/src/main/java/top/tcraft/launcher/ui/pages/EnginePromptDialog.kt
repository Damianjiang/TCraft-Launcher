package top.tcraft.launcher.ui.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tcraft.launcher.EngineManager
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.BackOut2
import top.tcraft.launcher.ui.theme.FluentIn2
import top.tcraft.launcher.ui.theme.FluentOut2
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration

internal sealed interface EnginePrompt {
    data object Loading : EnginePrompt
    data class Offer(val manifest: EngineManager.Manifest, val update: Boolean) : EnginePrompt
    data class Downloading(
        val manifest: EngineManager.Manifest,
        val update: Boolean,
        val progress: Float,
        val status: String
    ) : EnginePrompt

    data class Failed(
        val manifest: EngineManager.Manifest?,
        val update: Boolean,
        val message: String
    ) : EnginePrompt
}

internal fun EnginePrompt.isUpdate(): Boolean = when (this) {
    is EnginePrompt.Offer -> update
    is EnginePrompt.Downloading -> update
    is EnginePrompt.Failed -> update
    EnginePrompt.Loading -> false
}

@Composable
internal fun EnginePromptDialog(
    state: EnginePrompt,
    installedVersion: Int,
    onDownload: (EngineManager.Manifest, Boolean) -> Unit,
    onRetry: (EngineManager.Manifest?, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val manifest = when (state) {
        is EnginePrompt.Offer -> state.manifest
        is EnginePrompt.Downloading -> state.manifest
        is EnginePrompt.Failed -> state.manifest
        EnginePrompt.Loading -> null
    }
    val update = when (state) {
        is EnginePrompt.Offer -> state.update
        is EnginePrompt.Downloading -> state.update
        is EnginePrompt.Failed -> state.update
        EnginePrompt.Loading -> false
    }
    val title = when {
        state is EnginePrompt.Failed -> "中文搜索引擎"
        update -> "更新中文引擎"
        else -> "您使用的是中文"
    }
    val body = when (state) {
        EnginePrompt.Loading -> "正在读取引擎信息…"
        is EnginePrompt.Failed -> "无法获取引擎信息，请检查网络后重试。\n${state.message}"
        else -> {
            val size = manifest?.size ?: 0L
            val kb = (size + 1023) / 1024
            val prefix = if (update) "发现新版本 v${manifest?.version}，当前版本 v$installedVersion。\n" else ""
            prefix + "是否下载可用的中文引擎包？\n" +
                "下载页支持中文搜索 Mod、整合包与资源包。\n" +
                "引擎只保存在本地，不会写入游戏目录。（$kb KB）"
        }
    }
    val view = LocalView.current
    val dialogWindow = (view.parent as? DialogWindowProvider)?.window
    SideEffect { dialogWindow?.setDimAmount(0f) }

    val mask = remember { Animatable(0f) }
    val cardAlpha = remember { Animatable(0f) }
    val cardY = remember { Animatable(40f) }
    val cardRotate = remember { Animatable(-4f) }
    LaunchedEffect(Unit) {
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

    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    fun dismissAnimated() {
        if (closing) return
        closing = true
        scope.launch {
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
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = { dismissAnimated() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = mask.value))
                .padding(22.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 430.dp)
                    .graphicsLayer {
                        alpha = cardAlpha.value
                        translationY = cardY.value * density
                        rotationZ = cardRotate.value
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    }
                    .shadow(
                        20.dp,
                        RoundedCornerShape(7.dp),
                        ambientColor = TclColors.Text.copy(alpha = 0.32f),
                        spotColor = TclColors.Text.copy(alpha = 0.32f)
                    )
                    .clip(RoundedCornerShape(7.dp))
                    .background(TclColors.DialogBg)
                    .padding(20.dp)
            ) {
                val titleColor = if (state is EnginePrompt.Failed) TclColors.RedDark else TclColors.AccentDark
                Column {
                    TclText(title, 20f, titleColor, FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(titleColor.copy(alpha = 0.85f))
                    )
                    Spacer(Modifier.height(12.dp))
                    TclText(body, 13f, TclColors.Text, lineHeight = 21f)
                    when (state) {
                        EnginePrompt.Loading -> {
                            Spacer(Modifier.height(12.dp))
                            EngineIndeterminateBar()
                            Spacer(Modifier.height(14.dp))
                        }
                        is EnginePrompt.Downloading -> {
                            Spacer(Modifier.height(12.dp))
                            TclProgress(state.progress)
                            Spacer(Modifier.height(6.dp))
                            TclText(state.status, 11f, TclColors.TextTertiary)
                            Spacer(Modifier.height(14.dp))
                        }
                        else -> Spacer(Modifier.height(16.dp))
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (state) {
                            EnginePrompt.Loading -> {
                                TclButton("以后再说", TclButtonType.Normal) { dismissAnimated() }
                            }
                            is EnginePrompt.Offer -> {
                                TclButton(if (update) "更新" else "下载引擎", TclButtonType.Highlight) {
                                    onDownload(state.manifest, state.update)
                                }
                                TclButton("以后再说", TclButtonType.Normal) { dismissAnimated() }
                            }
                            is EnginePrompt.Downloading -> {
                                TclButton(
                                    if (update) "更新" else "下载引擎",
                                    TclButtonType.Highlight,
                                    enabled = false
                                ) {}
                                TclButton("取消", TclButtonType.Normal) { dismissAnimated() }
                            }
                            is EnginePrompt.Failed -> {
                                TclButton("重试", TclButtonType.Highlight) {
                                    onRetry(state.manifest, state.update)
                                }
                                TclButton("关闭", TclButtonType.Normal) { dismissAnimated() }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineIndeterminateBar() {
    val transition = rememberInfiniteTransition()
    val fraction by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(TclColors.AccentPale2)
    ) {
        Box(
            Modifier
                .offset(x = maxWidth * fraction)
                .width(maxWidth * 0.35f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(TclColors.Accent)
        )
    }
}
