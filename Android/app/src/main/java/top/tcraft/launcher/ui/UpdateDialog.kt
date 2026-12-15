package top.tcraft.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.BuildConfig
import top.tcraft.launcher.DownloadMonitor
import top.tcraft.launcher.Lang
import top.tcraft.launcher.UpdateCenter
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclLoading
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.TclColors

@Composable
fun UpdateDialogHost() {
    if (!UpdateCenter.visible) return
    val phase = UpdateCenter.phase
    val info = UpdateCenter.info
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(20.dp)

    BackHandler(enabled = true) { UpdateCenter.dismiss() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .clickable(interactionSource = interaction, indication = null) { },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth(0.9f)
                .clip(shape)
                .background(TclColors.cardBrush)
                .border(1.dp, TclColors.CardBorder, shape)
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

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        TclButton(Lang.translate("取消"), TclButtonType.Normal, Modifier.height(30.dp)) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.DOWNLOADING -> {
                        TclButton(Lang.translate("取消下载"), TclButtonType.Normal, Modifier.height(30.dp)) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.READY -> {
                        TclButton(Lang.translate("安装"), TclButtonType.Highlight, Modifier.height(30.dp)) {
                            UpdateCenter.install()
                        }
                        TclButton(Lang.translate("取消"), TclButtonType.Normal, Modifier.height(30.dp)) {
                            UpdateCenter.dismiss()
                        }
                        TclButton(Lang.translate("重新下载"), TclButtonType.Normal, Modifier.height(30.dp)) {
                            UpdateCenter.redownload()
                        }
                    }
                    UpdateCenter.Phase.LATEST -> {
                        TclButton(Lang.translate("关闭"), TclButtonType.Normal, Modifier.height(30.dp)) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.ERROR -> {
                        TclButton(Lang.translate("重试"), TclButtonType.Highlight, Modifier.height(30.dp)) {
                            UpdateCenter.retry()
                        }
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

// Speed and active connections share one muted line under the progress bar.
private fun downloadStats(): String {
    if (UpdateCenter.speed <= 0L) return Lang.translate("正在连接…")
    val speed = DownloadMonitor.formatBytes(UpdateCenter.speed) + "/s"
    if (UpdateCenter.connections <= 1) return speed
    return speed + " · " + UpdateCenter.connections + " " + Lang.translate("线程")
}