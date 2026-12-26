package top.tcraft.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.BuildConfig
import top.tcraft.launcher.DownloadMonitor
import top.tcraft.launcher.Lang
import top.tcraft.launcher.MiscService
import top.tcraft.launcher.UpdateCenter
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.components.TclDialogOverlay
import top.tcraft.launcher.ui.components.rememberTclDialogAnim
import top.tcraft.launcher.ui.components.tclDialogTransform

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

    val anim = rememberTclDialogAnim()

    LaunchedEffect(visible) {
        if (visible) {
            alive = true
            anim.enter()
        } else if (alive) {
            anim.exit()
            if (!UpdateCenter.visible) alive = false
        }
    }

    if (!alive && !visible) return
    val phase = shownPhase
    val info = shownInfo
    val context = LocalContext.current
    val shape = RoundedCornerShape(7.dp)

    BackHandler(enabled = true) { UpdateCenter.dismiss() }

    TclDialogOverlay(anim) {
        val cardWidth = minOf(520.dp, (maxWidth - 32.dp).coerceAtLeast(280.dp))
        val logHeight = minOf(190.dp, maxHeight * 0.30f).coerceAtLeast(110.dp)
        Column(
            Modifier
                .width(cardWidth)
                .tclDialogTransform(anim)
                .shadow(
                    20.dp,
                    shape,
                    ambientColor = TclColors.Text.copy(alpha = 0.32f),
                    spotColor = TclColors.Text.copy(alpha = 0.32f)
                )
                .clip(shape)
                .background(TclColors.DialogBg)
                .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 18.dp)
        ) {
            TclText(
                Lang.translate(titleFor(phase)),
                23f,
                TclColors.AccentText,
                FontWeight.SemiBold,
                modifier = Modifier.padding(start = 7.dp, end = 70.dp, bottom = 9.dp),
                maxLines = 1
            )
            Box(Modifier.fillMaxWidth().height(2.dp).background(TclColors.AccentDark))

            Column(
                Modifier.padding(start = 7.dp, end = 7.dp, top = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (phase) {
                    UpdateCenter.Phase.CHECKING -> {
                        TclText("正在检查更新…", 11.5f, TclColors.TextSecondary)
                    }
                    UpdateCenter.Phase.AVAILABLE -> {
                        TclText(
                            Lang.translate("最新版本：v%s")
                                .replace("%s", info?.versionName.orEmpty()),
                            14f,
                            TclColors.AccentText,
                            FontWeight.Bold
                        )
                        TclText(
                            Lang.translate("当前版本：v%s")
                                .replace("%s", BuildConfig.VERSION_NAME),
                            13f,
                            TclColors.Text
                        )
                        val versions = info?.versions ?: 1
                        val logTitle = when {
                            versions > 2 -> Lang.translate("更新日志（仅显示最近 2 个版本）")
                            versions > 1 -> Lang.translate("更新日志（含 %d 个版本）")
                                .replace("%d", versions.toString())
                            else -> Lang.translate("更新日志")
                        }
                        TclText(logTitle, 12.5f, TclColors.Text, FontWeight.SemiBold)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .height(logHeight)
                                .clip(RoundedCornerShape(6.dp))
                                .background(TclColors.fieldBg)
                                .border(1.dp, TclColors.CardBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 9.dp, vertical = 7.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            TclText(
                                info?.notes.orEmpty().trim()
                                    .ifBlank { Lang.translate("该版本未填写更新日志。") },
                                12f,
                                TclColors.TextSecondary,
                                lineHeight = 17f
                            )
                        }
                    }
                    UpdateCenter.Phase.DOWNLOADING -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TclText(UpdateCenter.message, 11.5f, TclColors.TextSecondary)
                            Spacer(Modifier.weight(1f))
                            TclText(
                                "${(UpdateCenter.progress * 100).toInt()}%",
                                20f,
                                TclColors.Accent,
                                FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        TclProgress(UpdateCenter.progress, Modifier.fillMaxWidth())
                        TclText(
                            downloadStats(),
                            10.5f,
                            TclColors.TextTertiary,
                            maxLines = 1
                        )
                    }
                    UpdateCenter.Phase.READY -> {
                        TclText("下载完成，请安装",
                            13.5f,
                            TclColors.Green,
                            FontWeight.Bold
                        )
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
                        info?.let { TclText("v${it.versionName}", 11.5f, TclColors.TextSecondary) }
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
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 7.dp, end = 7.dp, top = 15.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (phase) {
                    UpdateCenter.Phase.CHECKING -> {
                        ActionButton(Lang.translate("取消"), TclButtonType.Normal) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.AVAILABLE -> {
                        ActionButton(Lang.translate("立即更新"), TclButtonType.Highlight) {
                            UpdateCenter.download()
                        }
                        Spacer(Modifier.width(12.dp))
                        ActionButton(Lang.translate("忽略此版本"), TclButtonType.Normal) {
                            val tag = UpdateCenter.ignore()
                            if (tag.isNotBlank()) {
                                val text = Lang.translate("v%s 之后不再自动提示").replace("%s", tag)
                                android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        ActionButton(Lang.translate("前往下载"), TclButtonType.Normal) {
                            UpdateCenter.openDownloadPage()
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.DOWNLOADING -> {
                        ActionButton(Lang.translate("取消"), TclButtonType.Normal) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.READY -> {
                        ActionButton(Lang.translate("安装"), TclButtonType.Highlight) {
                            UpdateCenter.install()
                        }
                        Spacer(Modifier.width(12.dp))
                        ActionButton(Lang.translate("重新下载"), TclButtonType.Normal) {
                            UpdateCenter.redownload()
                        }
                        Spacer(Modifier.width(12.dp))
                        ActionButton(Lang.translate("取消"), TclButtonType.Normal) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.LATEST -> {
                        ActionButton(Lang.translate("确定"), TclButtonType.Highlight) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.ERROR -> {
                        ActionButton(Lang.translate("重试"), TclButtonType.Highlight) {
                            UpdateCenter.retry()
                        }
                        Spacer(Modifier.width(12.dp))
                        ActionButton(Lang.translate("打开下载页"), TclButtonType.Normal) {
                            MiscService.openUrl(context, RELEASES_URL)
                        }
                        Spacer(Modifier.width(12.dp))
                        ActionButton(Lang.translate("关闭"), TclButtonType.Normal) {
                            UpdateCenter.dismiss()
                        }
                    }
                    UpdateCenter.Phase.IDLE -> Unit
                }
            }
        }
    }
}

@Composable
private fun ActionButton(text: String, type: TclButtonType, onClick: () -> Unit) {
    TclButton(text, type, Modifier.height(34.dp), onClick = onClick)
}

private fun titleFor(phase: UpdateCenter.Phase): String = when (phase) {
    UpdateCenter.Phase.CHECKING -> "正在检查更新"
    UpdateCenter.Phase.AVAILABLE -> "发现更新"
    UpdateCenter.Phase.DOWNLOADING -> "正在下载更新"
    UpdateCenter.Phase.READY -> "更新完成"
    UpdateCenter.Phase.LATEST -> "已是最新版本"
    UpdateCenter.Phase.ERROR -> "无法检查更新"
    UpdateCenter.Phase.IDLE -> "启动器更新"
}

private const val RELEASES_URL = "https://github.com/Damianjiang/TCraft-Launcher/releases"

private fun downloadStats(): String {
    if (UpdateCenter.speed <= 0L) return Lang.translate("正在连接…")
    val speed = DownloadMonitor.formatBytes(UpdateCenter.speed) + "/s"
    if (UpdateCenter.connections <= 1) return speed
    return speed + " · " + UpdateCenter.connections + " " + Lang.translate("线程")
}
