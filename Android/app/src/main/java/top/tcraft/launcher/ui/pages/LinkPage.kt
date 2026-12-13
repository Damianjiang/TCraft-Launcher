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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.AccountStore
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
        LinkRoom(showDialog)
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
                    Modifier.fillMaxWidth().padding(horizontal = if (narrow) 14.dp else 0.dp),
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
private fun LinkRoom(showDialog: (TclDialog) -> Unit) {
    val context = LocalContext.current
    val snapshot = TerracottaController.snapshot
    val address = snapshot.url
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 600.dp
        val tiny = maxWidth < 380.dp
        Box(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (compact) 16.dp else 32.dp, vertical = 20.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            PageEnterBlock(0) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlassCard(
                        contentPadding = PaddingValues(
                            horizontal = if (compact) 16.dp else 25.dp,
                            vertical = if (compact) 16.dp else 21.dp
                        )
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TclIcon(TclIcons.network, 28.dp, TclColors.Accent)
                            Spacer(Modifier.width(10.dp))
                            TclText(
                                if (LinkStore.host) "已创建房间" else "已加入房间",
                                20f,
                                TclColors.Accent,
                                FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1
                            )
                            if (!compact) {
                                if (LinkStore.host) {
                                    TclButton("复制联机码", TclButtonType.Highlight, Modifier.height(32.dp)) {
                                        copyText(context, LinkStore.roomCode, "联机码")
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                TclButton(if (LinkStore.host) "关闭" else "离开", TclButtonType.Normal, Modifier.height(32.dp)) {
                                    leaveRoom(showDialog, context)
                                }
                            }
                        }
                        Spacer(Modifier.height(9.dp))
                        TclText(
                            if (LinkStore.host) {
                                "把下面的联机码整段发给朋友，让他们在「加入房间」里粘贴即可。"
                            } else {
                                "如果多人游戏列表里没有自动出现房间，请选择「直接连接」，地址填下方地址。使用离线登录时不要手动输入 IP。"
                            },
                            14f,
                            TclColors.TextSecondary,
                            lineHeight = 21f
                        )
                        if (LinkStore.roomCode.isNotBlank()) {
                            Spacer(Modifier.height(7.dp))
                            TclText(
                                LinkStore.roomCode,
                                14f,
                                TclColors.AccentDark,
                                FontWeight.Bold,
                                lineHeight = 20f
                            )
                        }
                        TerracottaController.lastError?.let { error ->
                            Spacer(Modifier.height(8.dp))
                            TclText(error, 11f, TclColors.RedDark, lineHeight = 16f)
                        }
                        if (compact) {
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (LinkStore.host) {
                                    TclButton("复制联机码", TclButtonType.Highlight, Modifier.height(32.dp)) {
                                        copyText(context, LinkStore.roomCode, "联机码")
                                    }
                                }
                                TclButton(if (LinkStore.host) "关闭" else "离开", TclButtonType.Normal, Modifier.height(32.dp)) {
                                    leaveRoom(showDialog, context)
                                }
                            }
                        }
                        Spacer(Modifier.height(13.dp))
                        if (tiny) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(TclColors.cardBg)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                LinkInfoItem(
                                    TclIcons.activity,
                                    if (LinkStore.host) "网络延迟" else "与房主的延迟",
                                    "连接优化中",
                                    Modifier.fillMaxWidth()
                                )
                                LinkInfoHSeparator()
                                LinkInfoItem(
                                    TclIcons.user,
                                    "房间内人数",
                                    "${maxOf(LinkStore.memberCount, snapshot.profiles, 1)} 人",
                                    Modifier.fillMaxWidth()
                                )
                                LinkInfoHSeparator()
                                if (LinkStore.host) {
                                    LinkInfoItem(
                                        TclIcons.globe,
                                        "端口",
                                        address.substringAfterLast(':').ifBlank { "等待分配" },
                                        Modifier.fillMaxWidth()
                                    )
                                } else {
                                    LinkInfoItem(
                                        TclIcons.globe,
                                        "服务器 IP（点击复制）",
                                        address.ifBlank { "等待分配" },
                                        Modifier.fillMaxWidth()
                                    ) {
                                        copyText(context, address, "服务器地址")
                                    }
                                }
                            }
                        } else {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(TclColors.cardBg)
                                .padding(horizontal = 3.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LinkInfoItem(
                                TclIcons.activity,
                                if (LinkStore.host) "网络延迟" else "与房主的延迟",
                                "连接优化中",
                                Modifier.weight(1f)
                            )
                            LinkInfoDivider()
                            LinkInfoItem(
                                TclIcons.user,
                                "房间内人数",
                                "${maxOf(LinkStore.memberCount, snapshot.profiles, 1)} 人",
                                Modifier.weight(1f)
                            )
                            LinkInfoDivider()
                            if (LinkStore.host) {
                                LinkInfoItem(
                                    TclIcons.globe,
                                    "端口",
                                    address.substringAfterLast(':').ifBlank { "等待分配" },
                                    Modifier.weight(1f)
                                )
                            } else {
                                LinkInfoItem(
                                    TclIcons.globe,
                                    "服务器 IP（点击复制）",
                                    address.ifBlank { "等待分配" },
                                    Modifier.weight(1f)
                                ) {
                                    copyText(context, address, "服务器地址")
                                }
                            }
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

private fun copyText(context: Context, text: String, label: String) {
    if (text.isBlank()) {
        android.widget.Toast.makeText(context, top.tcraft.launcher.Lang.translate("内容尚未生成"), android.widget.Toast.LENGTH_SHORT).show()
        return
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    android.widget.Toast.makeText(context, top.tcraft.launcher.Lang.translate("已复制") + " $label", android.widget.Toast.LENGTH_SHORT).show()
}

private fun leaveRoom(showDialog: (TclDialog) -> Unit, context: Context) {
    showDialog(
        TclDialog.Confirm(
            "离开房间",
            "关闭房间后，所有成员都需要重新粘贴联机码才能加入。",
            "离开",
            true
        ) {
            TerracottaController.stop(context)
        }
    )
}

@Composable
private fun LinkInfoItem(
    icon: Int,
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclIcon(icon, 16.dp, TclColors.TextSecondary)
        Spacer(Modifier.width(7.dp))
        Column(Modifier.weight(1f)) {
            TclText(title, 11f, TclColors.TextTertiary, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            TclText(value, 12f, TclColors.Text, maxLines = 1)
        }
    }
}

@Composable
private fun LinkInfoDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(32.dp)
            .background(TclColors.AccentPale.copy(alpha = 0.45f))
    )
}

@Composable
private fun LinkInfoHSeparator() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(TclColors.AccentPale.copy(alpha = 0.45f))
    )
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
