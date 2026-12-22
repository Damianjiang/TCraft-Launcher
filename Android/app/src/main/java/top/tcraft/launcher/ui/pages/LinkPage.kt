@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package top.tcraft.launcher.ui.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LinkFeature
import top.tcraft.launcher.LinkStore
import top.tcraft.launcher.terracotta.TerracottaController
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.PageEnterBlock
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclCheckbox
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.TclColors

@Composable
fun LinkPage(showDialog: (TclDialog) -> Unit) {
    val context = LocalContext.current
    var featureEnabled by remember { mutableStateOf(LinkFeature.enabled(context)) }
    if (!featureEnabled) {
        LinkFeatureGate {
            LinkFeature.setEnabled(context, true)
            featureEnabled = true
        }
        return
    }
    if (LinkStore.connected) {
        LinkRoom(showDialog)
        return
    }
    if (LinkStore.connecting) {
        LinkConnecting()
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 680.dp
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (narrow) 14.dp else 0.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Spacer(Modifier.height(12.dp))
                TerracottaController.lastError?.let { message ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .widthIn(max = 660.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(TclColors.RedDark.copy(alpha = 0.08f))
                            .border(0.5.dp, TclColors.RedDark.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 11.dp)
                    ) {
                        TclText(message, 12f, TclColors.RedDark, lineHeight = 17f)
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 660.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(TclColors.cardBg)
                        .border(0.5.dp, Color.Black.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
                        .padding(start = 20.dp, end = 18.dp, top = 15.dp, bottom = 15.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TclText(
                        "联机入口在游戏内",
                        14.5f,
                        TclColors.Text,
                        FontWeight.Bold
                    )
                    TclText(
                        "创建 / 加入房间在游戏的悬浮球「联机」页签里操作（对照 FCL 的做法，本页不提供创建入口）：\n" +
                            "房主：开单人游戏并在游戏里「对局域网开放」后，点悬浮球 → 联机 → 创建房间，把联机码发给朋友。\n" +
                            "访客：在游戏里点悬浮球 → 联机 → 加入房间，粘贴联机码即可。",
                        12f,
                        TclColors.TextSecondary,
                        lineHeight = 19f
                    )
                    TclText(
                        "节点可在 设置 → 联机 调整；首次使用需允许 VPN 权限，隧道运行期间请保持通知常驻。",
                        11.5f,
                        TclColors.TextTertiary,
                        lineHeight = 17f
                    )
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
                        "联机基于 EasyTier 虚拟局域网，房间内只有 Minecraft 的流量会被转发，无需管理员权限。",
                        13f,
                        TclColors.TextSecondary,
                        lineHeight = 21f
                    )
                }
                Spacer(Modifier.height(8.dp))
                TclText(
                    "TCraft",
                    12.5f,
                    TclColors.Text.copy(alpha = 0.4f)
                )
            }
        }
    }
}

@Composable
private fun LinkFeatureGate(onEnable: () -> Unit) {
    var agreed by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 680.dp
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (narrow) 14.dp else 0.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Spacer(Modifier.height(12.dp))
                GlassCard(title = Lang.translate("启用联机功能")) {
                    TclText("联机基于 EasyTier 虚拟局域网，仅用于在您已授权的设备之间连通 Minecraft。启用前请先确认以下事项：",
                        12f,
                        TclColors.TextSecondary,
                        lineHeight = 19f
                    )
                    Spacer(Modifier.height(10.dp))
                    TclCheckbox(
                        checked = agreed,
                        text = Lang.translate("我确认不会将该联机工具用于非法用途"),
                        onChange = { agreed = it }
                    )
                    Spacer(Modifier.height(6.dp))
                    TclText("启用后，游戏内悬浮球「联机」页签才能创建或加入联机房间；此前该入口不可用。",
                        11.5f,
                        TclColors.TextTertiary,
                        lineHeight = 17f
                    )
                    Spacer(Modifier.height(12.dp))
                    TclButton("启用该功能",
                        TclButtonType.Theme,
                        Modifier.height(34.dp),
                        enabled = agreed,
                        onClick = onEnable
                    )
                }
                Spacer(Modifier.height(8.dp))
                TclText("TCraft", 12.5f, TclColors.Text.copy(alpha = 0.4f))
            }
        }
    }
}

@Composable
private fun LinkConnecting() {
    val context = LocalContext.current
    val status = LinkStore.status.ifBlank { "正在建立虚拟局域网" }
    val error = TerracottaController.lastError
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(20.dp))
            GlassCard(Modifier.fillMaxWidth().widthIn(max = 520.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TclIcon(TclIcons.network, 26.dp, TclColors.Accent)
                    Spacer(Modifier.width(10.dp))
                    TclText(
                        if (LinkStore.host) "正在创建联机房间" else "正在连接房主",
                        19f,
                        TclColors.Accent,
                        FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                TclText(status, 13.5f, TclColors.Text, lineHeight = 20f)
                Spacer(Modifier.height(6.dp))
                TclText(
                    "首次联机需要允许 VPN 权限。房主请先在游戏里「对局域网开放」，再回到这里等待房间创建完成。",
                    12f,
                    TclColors.TextSecondary,
                    lineHeight = 18f
                )
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    TclText(it, 11.5f, TclColors.RedDark, lineHeight = 17f)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    TclButton("取消", TclButtonType.Normal) {
                        TerracottaController.stop(context)
                    }
                }
            }
        }
    }
}

@Composable
private fun LinkRoom(showDialog: (TclDialog) -> Unit) {
    val context = LocalContext.current
    val snapshot = TerracottaController.snapshot
    val address = snapshot.url
    Box(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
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
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TclIcon(TclIcons.network, 28.dp, TclColors.Accent)
                        Spacer(Modifier.width(10.dp))
                        TclText(
                            if (LinkStore.host) "已创建房间" else "已加入房间",
                            20f,
                            TclColors.Accent,
                            FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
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
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            codeSegments(LinkStore.roomCode).forEach { seg ->
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(TclColors.AccentPale2.copy(alpha = 0.55f))
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    TclText(seg, 15f, TclColors.AccentDark, FontWeight.Bold)
                                }
                            }
                        }
                    }
                    TerracottaController.lastError?.let { error ->
                        Spacer(Modifier.height(8.dp))
                        TclText(error, 11f, TclColors.RedDark, lineHeight = 16f)
                    }
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (LinkStore.host) {
                            TclButton("复制联机码", TclButtonType.Highlight) {
                                copyText(context, LinkStore.roomCode, "联机码")
                            }
                        }
                        TclButton(if (LinkStore.host) "关闭" else "离开", TclButtonType.Normal) {
                            leaveRoom(showDialog, context)
                        }
                    }
                    Spacer(Modifier.height(13.dp))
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

private fun codeSegments(code: String): List<String> {
    if (code.isBlank()) return emptyList()
    val parts = code.split('-').filter { it.isNotBlank() }
    if (parts.size > 1) return parts
    return code.trim().chunked(4)
}

private fun copyText(context: Context, text: String, label: String) {
    if (text.isBlank()) {
        android.widget.Toast.makeText(context, Lang.translate("内容尚未生成"), android.widget.Toast.LENGTH_SHORT).show()
        return
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    android.widget.Toast.makeText(context, Lang.translate("已复制") + " $label", android.widget.Toast.LENGTH_SHORT).show()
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
            TclText(value, 12f, TclColors.Text)
        }
    }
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
