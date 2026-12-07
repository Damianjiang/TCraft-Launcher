@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package top.tcraft.launcher.ui.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.tcraft.launcher.AccountStore
import top.tcraft.launcher.AuthService
import top.tcraft.launcher.MicrosoftAuth
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.R
import top.tcraft.launcher.model.AccountItem
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.AccountAvatar
import top.tcraft.launcher.ui.components.AccountBadge
import top.tcraft.launcher.ui.components.Skin3DView
import top.tcraft.launcher.ui.components.invalidateAvatars
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.PageEnterBlock
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclIconTextButton
import top.tcraft.launcher.ui.components.TclPic
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration

@Composable
fun AccountPage(
    showDialog: (TclDialog) -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accounts = AccountStore.accounts
    val currentIndex = AccountStore.selected
    val current = AccountStore.current
    var refreshing by remember { mutableStateOf(false) }

    fun refreshCurrent() {
        val account = current ?: return
        if (refreshing) return
        refreshing = true
        scope.launch {
            runCatching { top.tcraft.launcher.AuthService.refreshAccount(account) }
                .onSuccess {
                    AccountStore.replace(currentIndex, it)
                    onToast("已刷新账户", it.name)
                }
                .onFailure { onToast("刷新失败", it.message ?: "请重新登录") }
            refreshing = false
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 560.dp
        val edge = if (narrow) 16.dp else 25.dp
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = edge, end = edge, top = 10.dp, bottom = 10.dp)
        ) {
            PageEnterBlock(0) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 15.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TclIconTextButton(TclIcons.user_plus, "添加账户") {
                        showDialog(TclDialog.AddAccount)
                    }
                    TclIconTextButton(TclIcons.refresh_cw, if (refreshing) "刷新中" else "刷新") {
                        refreshCurrent()
                    }
                    if (current != null && current.online && current.userType == "legacy") {
                        TclIconTextButton(TclIcons.layers, "账户平台") {
                            showDialog(
                                TclDialog.Info(
                                    "账户平台",
                                    "当前账户所在平台：${platformLabel(current.server)}\n可在该平台管理角色与皮肤。"
                                )
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            PageEnterBlock(1) {
                GlassCard(
                    title = "账户列表",
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 20.dp)
                ) {
                    if (accounts.isEmpty()) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            TclText(
                                "尚未添加任何账户，请使用左侧的「添加账户」。",
                                13f,
                                TclColors.Text.copy(alpha = 0.55f)
                            )
                        }
                    }
                    accounts.forEachIndexed { index, account ->
                        AccountRow(
                            account = account,
                            current = index == currentIndex,
                            narrow = narrow,
                            onSelect = { AccountStore.select(index) },
                            onToast = onToast,
                            showDialog = showDialog,
                            context = context
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }

            Spacer(Modifier.height(15.dp))
            if (current != null && current.online && current.userType == "microsoft") {
                PageEnterBlock(2) {
                    SkinCard(
                        account = current,
                        narrow = narrow,
                        onToast = onToast,
                        showDialog = showDialog,
                        openUrl = { openUrl(context, it, onToast) }
                    )
                }
                Spacer(Modifier.height(15.dp))
            }
        }
    }
}

@Composable
private fun AccountRow(
    account: AccountItem,
    current: Boolean,
    narrow: Boolean,
    onSelect: () -> Unit,
    onToast: (String, String) -> Unit,
    showDialog: (TclDialog) -> Unit,
    context: Context
) {
    val rowShape = RoundedCornerShape(6.dp)
    val type = loginType(account)
    val info = type + if (current) " · 当前账户" else ""
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rowBg by androidx.compose.animation.animateColorAsState(
        targetValue = if (pressed) TclColors.AccentPale3.copy(alpha = 190f * 0.5f / 255f) else TclColors.cardBg,
        animationSpec = tween(animDuration(if (pressed) 120 else 0, LauncherPrefs.animSpeed)),
        label = "accountRowBg"
    )

    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(rowShape)
            .background(rowBg)
            .border(1.dp, TclColors.AccentPale2, rowShape)
            .clickable(
                interactionSource = interaction,
                indication = null
            ) {
                top.tcraft.launcher.Haptics.click(context)
                if (!current) onSelect()
            }
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
    ) {
        if (narrow) {
            Column(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccountRadio(current)
                    Spacer(Modifier.width(6.dp))
                    AccountFace(account)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        AccountTexts(account, info)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AccountActions(account, onToast, showDialog, context, compact = true)
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) { AccountRadio(current) }
                Box(Modifier.width(46.dp), contentAlignment = Alignment.CenterStart) { AccountFace(account) }
                Column(Modifier.weight(1f)) { AccountTexts(account, info) }
                AccountActions(account, onToast, showDialog, context, compact = false)
            }
        }
    }
}

@Composable
private fun AccountTexts(account: AccountItem, info: String) {
    TclText(account.name, 13f, TclColors.Text, FontWeight.SemiBold, maxLines = 1)
    Spacer(Modifier.height(1.dp))
    TclText(info, 12f, TclColors.Text.copy(alpha = 0.55f), maxLines = 1)
}

@Composable
private fun AccountFace(account: AccountItem) {
    Box(
        Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF2C2C2C))
            .border(1.dp, TclColors.Text.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
    ) {
        AccountAvatar(account, 32.dp)
    }
}

@Composable
private fun AccountRadio(selected: Boolean) {
    val duration = animDuration(180, LauncherPrefs.animSpeed)
    val border by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) TclColors.AccentDark else TclColors.Text,
        animationSpec = tween(duration),
        label = "accountRadioBorder"
    )
    val dot by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(duration),
        label = "accountRadioDot"
    )
    Box(Modifier.size(19.dp, 18.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.333f))
                .border(1.1.dp, border, RoundedCornerShape(50))
        )
        if (dot > 0.01f) {
            Box(
                Modifier
                    .size(9.dp)
                    .alpha(dot)
                    .clip(RoundedCornerShape(50))
                    .background(TclColors.AccentDark)
            )
        }
    }
}

@Composable
private fun AccountActions(
    account: AccountItem,
    onToast: (String, String) -> Unit,
    showDialog: (TclDialog) -> Unit,
    context: Context,
    compact: Boolean
) {
    val iconSize = if (compact) 26.dp else 28.dp
    val iconGlyph = if (compact) 14.dp else 15.dp
    val scope = rememberCoroutineScope()
    var refreshing by remember(account.uuid) { mutableStateOf(false) }
    val index = AccountStore.accounts.indexOf(account)
    Row(
        Modifier.padding(end = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (account.online) {
            TclIconButton(TclIcons.scan_face, iconSize, iconGlyph, Color(0xFF808080)) {
                if (account.uuid.isBlank()) {
                    onToast("查看皮肤", "当前账户没有可用的皮肤档案。")
                } else {
                    openUrl(context, "https://crafatar.com/skins/${account.uuid}", onToast)
                    onToast("已打开皮肤原图", "长按图片可保存为 PNG")
                }
            }
            if (account.userType == "microsoft") {
                TclIconButton(TclIcons.shirt, iconSize, iconGlyph, Color(0xFF808080)) {
                    openUrl(context, "https://www.minecraft.net/profile", onToast)
                }
            } else if (account.userType == "legacy") {
                TclIconButton(TclIcons.layers, iconSize, iconGlyph, Color(0xFF808080)) {
                    showDialog(
                        TclDialog.Info(
                            "账户平台",
                            "当前账户所在平台：${platformLabel(account.server)}\n可在该平台管理角色与皮肤。"
                        )
                    )
                }
            }
            TclIconButton(TclIcons.refresh_cw, iconSize, iconGlyph, Color(0xFF808080)) {
                if (refreshing) return@TclIconButton
                if (!account.online) {
                    onToast("离线账户", "离线账户不需要刷新登录状态。")
                } else {
                    refreshing = true
                    scope.launch {
                        runCatching { AuthService.refreshAccount(account) }
                            .onSuccess {
                                if (index >= 0) AccountStore.replace(index, it)
                                invalidateAvatars()
                                onToast("已刷新账户", it.name)
                            }
                            .onFailure { onToast("刷新失败", it.message ?: "请重新登录账户") }
                        refreshing = false
                    }
                }
            }
        } else {
            TclIconButton(TclIcons.refresh_cw, iconSize, iconGlyph, Color(0xFF808080)) {
                onToast("离线账户", "离线账户不需要刷新登录状态。")
            }
        }
        TclIconButton(TclIcons.copy, iconSize, iconGlyph, Color(0xFF808080)) {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("UUID", formatUuid(account.uuid)))
            onToast("已复制到剪贴板。", formatUuid(account.uuid))
        }
        if (!account.online) {
            TclIconButton(TclIcons.palette, iconSize, iconGlyph, Color(0xFF808080)) {
                showDialog(
                    TclDialog.Info(
                        "离线皮肤",
                        "离线账户的皮肤由游戏内皮肤模组或服务器皮肤插件决定。" +
                            "启动器会使用当前玩家名生成离线 UUID，不会伪造正版皮肤。"
                    )
                )
            }
        }
        val index = AccountStore.accounts.indexOf(account)
        TclIconButton(TclIcons.trash_2, iconSize, iconGlyph, Color(0xFF808080)) {
            showDialog(
                TclDialog.Confirm(
                    title = "删除账户",
                    message = "确定要删除账户 ${account.name} 吗？此操作不可撤销。",
                    onConfirm = {
                        AccountStore.remove(index)
                        onToast("账户已删除", account.name)
                    }
                )
            )
        }
    }
}

@Composable
private fun SkinCard(
    account: AccountItem,
    narrow: Boolean,
    onToast: (String, String) -> Unit,
    showDialog: (TclDialog) -> Unit,
    openUrl: (String) -> Unit
) {
    GlassCard(
        title = "正版皮肤与披风",
        contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 20.dp)
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stack = narrow || maxWidth < 520.dp
            if (stack) {
                Column(Modifier.fillMaxWidth()) {
                    SkinPreview(account)
                    Spacer(Modifier.height(12.dp))
                    SkinHint(account)
                    Spacer(Modifier.height(12.dp))
                    SkinButtons(account, onToast, showDialog, openUrl)
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    SkinPreview(account)
                    Spacer(Modifier.width(20.dp))
                    Column(Modifier.weight(1f)) {
                        SkinHint(account)
                        Spacer(Modifier.height(12.dp))
                        SkinButtons(account, onToast, showDialog, openUrl)
                    }
                }
            }
        }
    }
}

@Composable
private fun SkinPreview(account: AccountItem) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Skin3DView(
            uuid = account.uuid,
            modifier = Modifier
                .width(152.dp)
                .height(190.dp)
        )
        Spacer(Modifier.height(3.dp))
        TclText(
            "拖动旋转 · 自动展示",
            9f,
            TclColors.TextTertiary
        )
    }
}

@Composable
private fun SkinHint(account: AccountItem) {
    TclText(
        "当前正版账户：${account.name}。修改皮肤 / 披风后会同步刷新账户头像与标题栏徽章；皮肤文件也可另存为 PNG。",
        12f,
        TclColors.Text.copy(alpha = 0.6f),
        lineHeight = 18f,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(max = 430.dp)
    )
}

@Composable
private fun SkinButtons(
    account: AccountItem,
    onToast: (String, String) -> Unit,
    showDialog: (TclDialog) -> Unit,
    openUrl: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var uploading by remember { mutableStateOf(false) }
    var refreshing by remember(account.uuid) { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (account.userType != "microsoft" || account.accessToken.isBlank()) {
            onToast("修改皮肤", "请先使用微软正版账户登录后再上传皮肤。")
            return@rememberLauncherForActivityResult
        }
        uploading = true
        scope.launch {
            val result = runCatching {
                val bytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } ?: throw IllegalStateException("无法读取图片")
                val latest = withContext(Dispatchers.IO) {
                    runCatching { AuthService.refreshAccount(account) }.getOrDefault(account)
                }
                if (latest.accessToken != account.accessToken) {
                    val index = AccountStore.accounts.indexOfFirst { it.uuid == account.uuid }
                    if (index >= 0) AccountStore.replace(index, latest)
                }
                withContext(Dispatchers.IO) { MicrosoftAuth.uploadSkin(latest.accessToken, bytes, false) }
            }
            uploading = false
            result.onSuccess {
                invalidateAvatars()
                onToast("皮肤已上传", "Minecraft 将在下次进入游戏时使用新皮肤。")
            }.onFailure {
                onToast("上传失败", it.message ?: "请检查网络或重新登录账户。")
            }
        }
    }
    val libraryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = java.io.File(context.filesDir, "TCL/Skins").apply { mkdirs() }
                    val target = java.io.File(dir, "skin-${System.currentTimeMillis()}.png")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    } ?: throw IllegalStateException("无法读取图片")
                    target
                }
            }
            result.onSuccess { onToast("已加入本地皮肤库", it.name) }
                .onFailure { onToast("导入失败", it.message ?: "请选择 PNG 皮肤") }
        }
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SkinButton(if (uploading) "上传中…" else "修改皮肤", true) {
            if (uploading) return@SkinButton
            picker.launch("image/png")
        }
        SkinButton("导入本地皮肤", false) {
            libraryPicker.launch("image/png")
        }
        SkinButton("本地皮肤库", false) {
            val dir = java.io.File(context.filesDir, "TCL/Skins").apply { mkdirs() }
            showDialog(TclDialog.FileBrowser("本地皮肤库", dir.absolutePath))
        }
        SkinButton("更换披风", false) {
            onToast("披风设置", "请在官网的个人资料页更换披风。")
            openUrl("https://www.minecraft.net/profile")
        }
        SkinButton("保存皮肤文件", false) {
            val uuid = account.uuid.replace("-", "")
            if (uuid.isBlank()) {
                onToast("保存皮肤文件", "当前账户没有可用的皮肤档案。")
            } else {
                openUrl("https://crafatar.com/skins/$uuid")
                onToast("保存皮肤文件", "已打开皮肤原图，长按图片即可保存。")
            }
        }
        SkinButton(if (refreshing) "刷新中…" else "刷新皮肤", false) {
            if (refreshing) return@SkinButton
            refreshing = true
            scope.launch {
                val result = runCatching { AuthService.refreshAccount(account) }
                result.onSuccess { latest ->
                    val index = AccountStore.accounts.indexOfFirst { it.uuid == account.uuid }
                    if (index >= 0) AccountStore.replace(index, latest)
                    invalidateAvatars()
                    onToast("已刷新皮肤", latest.name)
                }.onFailure {
                    onToast("刷新失败", it.message ?: "请重新登录账户")
                }
                refreshing = false
            }
        }
        SkinButton("兑换 CDKEY", false) {
            openUrl("https://www.minecraft.net/zh-hans/redeem")
        }
        SkinButton("官网管理", false) {
            openUrl("https://www.minecraft.net/profile")
        }
    }
}

@Composable
private fun SkinButton(text: String, highlight: Boolean, onClick: () -> Unit) {
    TclButton(
        text,
        if (highlight) TclButtonType.Theme else TclButtonType.Normal,
        Modifier
            .widthIn(min = 110.dp)
            .height(32.dp),
        onClick = onClick
    )
}

private fun loginType(account: AccountItem): String = when {
    account.userType == "microsoft" -> "正版登录"
    account.userType == "nide" -> "统一通行证"
    account.userType == "legacy" && account.online -> "第三方登录"
    else -> "离线登录"
}

private fun platformLabel(server: String?): String {
    val value = server.orEmpty()
    return when {
        value.contains("littleskin", true) -> "LittleSkin"
        value.contains("mc-user", true) -> "统一通行证"
        value.isBlank() -> "第三方皮肤站"
        else -> value
    }
}

private fun formatUuid(uuid: String): String {
    val clean = uuid.replace("-", "")
    if (clean.length != 32) return uuid
    return clean.substring(0, 8) + "-" + clean.substring(8, 12) + "-" +
        clean.substring(12, 16) + "-" + clean.substring(16, 20) + "-" + clean.substring(20)
}

private fun openUrl(context: Context, url: String, onToast: (String, String) -> Unit) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        onToast("无法打开网页", url)
    }
}
