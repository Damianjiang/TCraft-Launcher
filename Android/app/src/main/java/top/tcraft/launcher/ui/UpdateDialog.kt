package top.tcraft.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.tcraft.launcher.BuildConfig
import top.tcraft.launcher.DownloadMonitor
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.MiscService
import top.tcraft.launcher.UpdateCenter
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclLoading
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.BackOut2
import top.tcraft.launcher.ui.theme.FluentIn2
import top.tcraft.launcher.ui.theme.FluentOut2
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration

@Composable
fun UpdateDialogHost() {
    val visible = UpdateCenter.visible
    var alive by remember { mutableStateOf(visible) }
    var shownPhase by remember { mutableStateOf(UpdateCenter.phase) }
    var shownInfo by remember { mutableStateOf(UpdateCenter.info) }

    SideEffect {
        if (visible) {
            shownPhase = UpdateCenter.phase
            shownInfo = UpdateCenter.info
            alive = true
        }
    }

    val mask = remember { Animatable(0f) }
    val cardAlpha = remember { Animatable(0f) }
    val cardY = remember { Animatable(40f) }
    val cardRotate = remember { Animatable(-4f) }

    LaunchedEffect(visible) {
        if (visible) {
            alive = true
            launch {
                mask.animateTo(
                    0.353f,
                    tween(animDuration(200, LauncherPrefs.animSpeed), easing = LinearEasing)
                )
            }
            cardAlpha.snapTo(0f)
            cardY.snapTo(40f)
            cardRotate.snapTo(-4f)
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
        } else if (alive) {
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
            if (!UpdateCenter.visible) alive = false
        }
    }

    if (!alive && !visible) return
    val phase = shownPhase
    val info = shownInfo
    val interaction = remember { MutableInteractionSource() }
    val context = LocalContext.current
    // Match desktop Dialogs.msgCard and Theme.modalMask.
    val shape = RoundedCornerShape(7.dp)

    BackHandler(enabled = true) { UpdateCenter.dismiss() }

    Box(
        Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = mask.value))
            .clickable(interactionSource = interaction, indication = null) { },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(0.9f)
                .graphicsLayer {
                    alpha = cardAlpha.value
                    translationY = cardY.value * density
                    rotationZ = cardRotate.value
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                }
                .shadow(
                    22.dp,
                    shape,
                    ambientColor = TclColors.Text.copy(alpha = 0.32f),
                    spotColor = TclColors.Text.copy(alpha = 0.32f)
                )
                .clip(shape)
                .background(TclColors.DialogBg)
                .padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (phase == UpdateCenter.Phase.CHECKING || phase == UpdateCenter.Phase.DOWNLOADING) {
                    TclLoading(size = 36.dp)
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    TclText(
                        Lang.translate("启动器更新"),
                        15f,
                        TclColors.Text,
                        FontWeight.Bold,
                        maxLines = 1
                    )
                    TclText(
                        "TCraft Launcher · v${BuildConfig.VERSION_NAME}",
                        10f,
                        TclColors.TextTertiary,
                        maxLines = 1
                    )
                }
                if (phase == UpdateCenter.Phase.DOWNLOADING) {
                    TclText(
                        "${(UpdateCenter.progress * 100).toInt()}%",
                        20f,
                        TclColors.Accent,
                        FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            when (phase) {
                UpdateCenter.Phase.CHECKING -> {
                    TclText(Lang.translate("正在检查更新…"), 11.5f, TclColors.TextSecondary)
                }
                UpdateCenter.Phase.AVAILABLE -> {
                    TclText(
                        "${Lang.translate("发现新版本")} v${info?.versionName.orEmpty()}",
                        12f,
                        TclColors.Text,
                        lineHeight = 17f
                    )
                    val notes = info?.notes.orEmpty().trim()
                    if (notes.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        TclText(
                            notes,
                            10.5f,
                            TclColors.TextTertiary,
                            maxLines = 5,
                            lineHeight = 15f
                        )
                    }
                }
                UpdateCenter.Phase.DOWNLOADING -> {
                    TclText(UpdateCenter.message, 11.5f, TclColors.TextSecondary)
                    Spacer(Modifier.height(10.dp))
                    TclProgress(UpdateCenter.progress, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    TclText(
                        downloadStats(),
                        10.5f,
                        TclColors.TextTertiary,
                        maxLines = 1
                    )
                }
                UpdateCenter.Phase.READY -> {
                    TclText(
                        Lang.translate("下载完成，请安装"),
                        13.5f,
                        TclColors.Green,
                        FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    TclText(
                        if (UpdateCenter.usingCache) {
                            Lang.translate("安装包来自缓存，未重复下载")
                        } else {
                            Lang.translate("安装包已保存到启动器缓存")
                        },
                        10.5f,
                        TclColors.TextTertiary,
                        lineHeight = 15f
                    )
                    info?.let {
                        Spacer(Modifier.height(4.dp))
                        TclText("v${it.versionName}", 11.5f, TclColors.TextSecondary)
                    }
                }
                UpdateCenter.Phase.LATEST -> {
                    TclText(
                        "${Lang.translate("已是最新版本")} v${BuildConfig.VERSION_NAME}",
                        11.5f,
                        TclColors.TextSecondary
                    )
                }
                UpdateCenter.Phase.ERROR -> {
                    TclText(
                        UpdateCenter.message,
                        11.5f,
                        TclColors.RedDark,
                        lineHeight = 16f
                    )
                }
                UpdateCenter.Phase.IDLE -> Unit
            }

            // Match the desktop Updates.java action area: right-aligned, 12dp gap, 15dp top padding.
            Spacer(Modifier.height(15.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                when (phase) {
                    UpdateCenter.Phase.CHECKING -> {
                        TclButton(Lang.translate("取消"), TclButtonType.Normal, Modifier.height(30.dp)) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.AVAILABLE -> {
                        TclButton(Lang.translate("下载并安装"), TclButtonType.Highlight, Modifier.height(30.dp)) {
                            UpdateCenter.download()
                        }
                        Spacer(Modifier.width(12.dp))
                        TclButton(Lang.translate("取消"), TclButtonType.Normal, Modifier.height(30.dp)) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.DOWNLOADING -> {
                        TclButton(Lang.translate("取消"), TclButtonType.Normal, Modifier.height(30.dp)) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.READY -> {
                        TclButton(Lang.translate("安装"), TclButtonType.Highlight, Modifier.height(30.dp)) {
                            UpdateCenter.install()
                        }
                        Spacer(Modifier.width(12.dp))
                        TclButton(Lang.translate("重新下载"), TclButtonType.Normal, Modifier.height(30.dp)) {
                            UpdateCenter.redownload()
                        }
                        Spacer(Modifier.width(12.dp))
                        TclButton(Lang.translate("取消"), TclButtonType.Normal, Modifier.height(30.dp)) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.LATEST -> {
                        TclButton(Lang.translate("确定"), TclButtonType.Highlight, Modifier.height(30.dp)) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.ERROR -> {
                        TclButton(Lang.translate("重试"), TclButtonType.Highlight, Modifier.height(30.dp)) {
                            UpdateCenter.retry()
                        }
                        Spacer(Modifier.width(12.dp))
                        TclButton(Lang.translate("打开下载页"), TclButtonType.Normal, Modifier.height(30.dp)) {
                            MiscService.openUrl(context, RELEASES_URL)
                        }
                        Spacer(Modifier.width(12.dp))
                        TclButton(Lang.translate("关闭"), TclButtonType.Normal, Modifier.height(30.dp)) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.IDLE -> Unit
                }
            }
        }
    }
}

// GitHub Releases page opened from the failure dialog.
private const val RELEASES_URL = "https://github.com/Damianjiang/TCraft-Launcher/releases"

// Speed and active connections share one muted line under the progress bar.
private fun downloadStats(): String {
    if (UpdateCenter.speed <= 0L) return Lang.translate("正在连接…")
    val speed = DownloadMonitor.formatBytes(UpdateCenter.speed) + "/s"
    if (UpdateCenter.connections <= 1) return speed
    return speed + " · " + UpdateCenter.connections + " " + Lang.translate("线程")
}