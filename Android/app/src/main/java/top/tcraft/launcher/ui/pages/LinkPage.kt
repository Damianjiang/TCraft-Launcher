package top.tcraft.launcher.ui.pages

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.AccountStore
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.LinkStore
import top.tcraft.launcher.terracotta.TerracottaController
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.PageEnterBlock
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.TclColors

@Composable
fun LinkPage(showDialog: (TclDialog) -> Unit) {
    if (LinkStore.connected) {
        LinkRoom()
        return
    }
    val context = LocalContext.current
    val activity = context as? Activity
    val playerName = AccountStore.current?.name ?: "TCraftPlayer"
    val createRoom = {
        if (activity == null) {
            android.widget.Toast.makeText(context, top.tcraft.launcher.Lang.translate("当前环境无法申请 VPN 权限"), android.widget.Toast.LENGTH_SHORT).show()
        } else {
            TerracottaController.beginHost(activity, playerName)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 680.dp
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            PageEnterBlock(0) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (narrow) {
                        Column(
                            Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            LinkCard(
                                icon = TclIcons.create_room,
                                title = "创建房间",
                                desc = "邀请朋友加入你的单人游戏。",
                                modifier = Modifier.fillMaxWidth().widthIn(max = 340.dp)
                            ) { createRoom() }
                            LinkCard(
                                icon = TclIcons.join_room,
                                title = "加入房间",
                                desc = "粘贴朋友发给你的联机码，加入朋友的房间。",
                                modifier = Modifier.fillMaxWidth().widthIn(max = 340.dp)
                            ) { showDialog(TclDialog.JoinRoom) }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            LinkCard(
                                icon = TclIcons.create_room,
                                title = "创建房间",
                                desc = "邀请朋友加入你的单人游戏。",
                                modifier = Modifier.width(320.dp)
                            ) { createRoom() }
                            LinkCard(
                                icon = TclIcons.join_room,
                                title = "加入房间",
                                desc = "粘贴朋友发给你的联机码，加入朋友的房间。",
                                modifier = Modifier.width(320.dp)
                            ) { showDialog(TclDialog.JoinRoom) }
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .widthIn(max = 660.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(TclColors.cardBg)
                            .border(0.5.dp, Color.Black.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
                            .padding(start = 20.dp, end = 18.dp, top = 15.dp, bottom = 15.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .width(3.dp)
                                .height(40.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(TclColors.Accent.copy(alpha = 0.75f))
                        )
                        Spacer(Modifier.width(14.dp))
                        TclText(
                            "联机基于 EasyTier 虚拟局域网，房间内只有 Minecraft 的流量会被转发。\n" +
                                "无需管理员权限；房主在单人游戏中「对局域网开放」后即可创建房间。",
                            13f,
                            TclColors.TextSecondary,
                            lineHeight = 21f
                        )
                    }
                }
            }
        }
        PageEnterBlock(
            1,
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 15.dp)
        ) {
            TclText(
                "TCraft",
                12.5f,
                TclColors.Text.copy(alpha = 0.4f)
            )
        }
    }
}

@Composable
private fun LinkRoom() {
    val context = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 640.dp
        Box(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (narrow) 16.dp else 32.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            PageEnterBlock(0) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassCard(title = if (LinkStore.host) "房间已创建" else "已加入房间") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        if (TerracottaController.snapshot.isError) TclColors.RedDark
                                        else if (LinkStore.roomCode.isNotBlank()) TclColors.Green
                                        else TclColors.Accent
                                    )
                            )
                            Spacer(Modifier.width(8.dp))
                            TclText(
                                LinkStore.status.ifBlank { "正在建立联机隧道" },
                                13f,
                                TclColors.Text,
                                FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TclText("${LinkStore.memberCount.coerceAtLeast(1)}/8 人", 11.5f, TclColors.TextSecondary)
                        }
                        Spacer(Modifier.height(12.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(TclColors.AccentPale2.copy(alpha = 0.55f))
                                .padding(vertical = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            TclText(
                                LinkStore.roomCode.ifBlank { "正在获取联机码…" },
                                if (LinkStore.roomCode.length > 20) 20f else 24f,
                                if (LinkStore.roomCode.isBlank()) TclColors.TextSecondary else TclColors.AccentDark,
                                FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TclText(
                                if (LinkStore.host) "把联机码发给朋友，对方在「加入房间」中输入即可。" else "等待房主在单人游戏中「对局域网开放」，隧道会自动发现房间。",
                                11.5f,
                                TclColors.TextSecondary,
                                modifier = Modifier.weight(1f),
                                lineHeight = 17f
                            )
                        }
                        TerracottaController.lastError?.let { error ->
                            Spacer(Modifier.height(8.dp))
                            TclText(error, 11f, TclColors.RedDark, lineHeight = 16f)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TclButton("复制联机码", TclButtonType.Theme) {
                                if (LinkStore.roomCode.isBlank()) {
                                    android.widget.Toast.makeText(context, top.tcraft.launcher.Lang.translate("联机码尚未生成"), android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(
                                        ClipData.newPlainText("联机码", LinkStore.roomCode)
                                    )
                                    android.widget.Toast.makeText(context, top.tcraft.launcher.Lang.translate("已复制联机码"), android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                            TclButton("离开房间", TclButtonType.Red) {
                                TerracottaController.stop(context)
                            }
                        }
                    }
                    GlassCard(title = "房间成员") {
                        LinkStore.peers.forEach { peer ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(34.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(TclColors.AccentPale2),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TclIcon(TclIcons.user, 13.dp, TclColors.AccentDark)
                                }
                                Spacer(Modifier.width(9.dp))
                                TclText(peer, 12.5f, TclColors.Text)
                                Spacer(Modifier.weight(1f))
                                TclText(
                                    if (peer == "房主" || (LinkStore.host && peer == "你")) "房主" else "成员",
                                    10.5f,
                                    TclColors.TextTertiary
                                )
                            }
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(TclColors.cardBg)
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TclIcon(TclIcons.info, 14.dp, TclColors.TextSecondary)
                        Spacer(Modifier.width(8.dp))
                        TclText(
                            "联机由 Terracotta + EasyTier 提供真实虚拟局域网，仅转发 Minecraft 流量；请保持 VPN 通知常驻。",
                            11f,
                            TclColors.TextSecondary,
                            lineHeight = 16f
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkCard(
    icon: Int,
    title: String,
    desc: String,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.985f else 1f, label = "linkCardPress")
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(
        modifier
            .height(190.dp)
            .scale(scale)
            .clip(RoundedCornerShape(16.dp))
            .background(TclColors.cardBg)
            .border(1.dp, Color.Black.copy(alpha = 0.086f), RoundedCornerShape(16.dp))
            .clickable(interactionSource = interaction, indication = null) {
                top.tcraft.launcher.Haptics.click(context)
                onClick()
            }
            .padding(start = 22.dp, end = 24.dp, top = 26.dp, bottom = 24.dp)
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(TclColors.Accent),
            contentAlignment = Alignment.Center
        ) {
            TclIcon(icon, 24.dp, Color.White)
        }
        Spacer(Modifier.height(12.dp))
        TclText(title, 19f, TclColors.Text, FontWeight.Bold, lineHeight = 24f)
        Spacer(Modifier.height(4.dp))
        TclText(desc, 13f, TclColors.TextSecondary, lineHeight = 19f)
    }
}
