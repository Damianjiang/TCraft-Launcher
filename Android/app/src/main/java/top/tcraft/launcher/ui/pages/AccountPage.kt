@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package top.tcraft.launcher.ui.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import top.tcraft.launcher.Lang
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.tcraft.launcher.AccountStore
import top.tcraft.launcher.AuthService
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.Skins
import top.tcraft.launcher.model.AccountItem
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.AccountAvatar
import top.tcraft.launcher.ui.components.invalidateAvatars
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.PageEnterBlock
import top.tcraft.launcher.ui.components.LocalTclDialogAnim
import top.tcraft.launcher.ui.components.LocalTclDialogDismiss
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclDialogWindow
import top.tcraft.launcher.ui.components.tclDialogTransform
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclIconTextButton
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
    var skinPicker by remember { mutableStateOf<AccountItem?>(null) }
    var platformServer by remember { mutableStateOf<String?>(null) }

    fun refreshCurrent() {
        val account = current ?: return
        if (refreshing) return
        if (!account.online) {
            invalidateAvatars()
            onToast("已刷新", "账户列表与头像已重新读取。")
            return
        }
        refreshing = true
        scope.launch {
            val result = runCatching { top.tcraft.launcher.AuthService.refreshAccount(account) }
            if (result.isSuccess) {
                val updated = withRemoteSkin(context, result.getOrThrow())
                AccountStore.replace(currentIndex, updated)
                invalidateAvatars()
                onToast("已刷新皮肤！", updated.name)
            } else {
                onToast("刷新失败", result.exceptionOrNull()?.message ?: "请重新登录")
            }
            refreshing = false
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 560.dp
        val edge = if (narrow) 14.dp else 25.dp
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = edge, end = edge, top = 10.dp, bottom = 10.dp)
        ) {
            PageEnterBlock(0) {
                FlowRow(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 15.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TclIconTextButton(TclIcons.user_plus, "添加账户") {
                        showDialog(TclDialog.AddAccount)
                    }
                    TclIconTextButton(TclIcons.refresh_cw, if (refreshing) "刷新中" else "刷新") {
                        refreshCurrent()
                    }
                    if (current != null && current.online && current.userType == "legacy") {
                        TclIconTextButton(TclIcons.layers, "账户平台") {
                            platformServer = current.server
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
                            onSelect = {
                                AccountStore.select(index)
                                onToast("已切换启动账户。", account.name)
                            },
                            onToast = onToast,
                            showDialog = showDialog,
                            onEditSkin = { skinPicker = it },
                            onPlatform = { platformServer = it.server },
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
                        openUrl = { openUrl(context, it, onToast) },
                        onEditSkin = { skinPicker = current }
                    )
                }
                Spacer(Modifier.height(15.dp))
            }
        }
    }

    val picking = skinPicker
    if (picking != null) {
        SkinPickerDialog(
            account = picking,
            onDismiss = { skinPicker = null },
            onToast = onToast
        )
    }

    val platform = platformServer
    if (platform != null) {
        PlatformAccountsDialog(
            server = platform,
            onDismiss = { platformServer = null },
            onToast = onToast,
            onAdd = { target ->
                platformServer = null
                showDialog(TclDialog.YggdrasilLogin(target))
            }
        )
    }
}

@Composable
private fun AccountRow(
    account: AccountItem,
    current: Boolean,
    onSelect: () -> Unit,
    onToast: (String, String) -> Unit,
    showDialog: (TclDialog) -> Unit,
    onEditSkin: (AccountItem) -> Unit,
    onPlatform: (AccountItem) -> Unit,
    context: Context
) {
    val rowShape = RoundedCornerShape(6.dp)
    val type = if (account.userType == "legacy" && account.online) platformLabel(account.server) else loginType(account)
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
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compactRow = maxWidth < 420.dp
            if (compactRow) {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) { AccountRadio(current) }
                        Box(Modifier.width(42.dp), contentAlignment = Alignment.CenterStart) { AccountFace(account) }
                        Column(Modifier.weight(1f)) { AccountTexts(account, info) }
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        AccountActions(account, onToast, showDialog, onEditSkin, onPlatform, context)
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) { AccountRadio(current) }
                    Box(Modifier.width(46.dp), contentAlignment = Alignment.CenterStart) { AccountFace(account) }
                    Column(Modifier.weight(1f)) { AccountTexts(account, info) }
                    AccountActions(account, onToast, showDialog, onEditSkin, onPlatform, context)
                }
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
            .background(Color.Black.copy(alpha = 0.20f))
            .border(1.dp, TclColors.Line, RoundedCornerShape(4.dp))
    ) {
        AccountAvatar(account, 32.dp)
    }
}

@Composable
private fun AccountRadio(selected: Boolean) {
    val duration = animDuration(180, LauncherPrefs.animSpeed)
    val border by androidx.compose.animation.animateColorAsState(
        targetValue = if (selected) TclColors.Accent else TclColors.Text,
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
                    .background(TclColors.Accent)
            )
        }
    }
}

@Composable
private fun AccountActions(
    account: AccountItem,
    onToast: (String, String) -> Unit,
    showDialog: (TclDialog) -> Unit,
    onEditSkin: (AccountItem) -> Unit,
    onPlatform: (AccountItem) -> Unit,
    context: Context
) {
    val iconSize = 28.dp
    val iconGlyph = 15.dp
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
                    onEditSkin(account)
                }
            }
            if (account.userType == "microsoft") {
                TclIconButton(TclIcons.shirt, iconSize, iconGlyph, Color(0xFF808080)) {
                    openUrl(context, "https://www.minecraft.net/profile", onToast)
                }
            } else if (account.userType == "legacy") {
                TclIconButton(TclIcons.layers, iconSize, iconGlyph, Color(0xFF808080)) {
                    onPlatform(account)
                }
            }
            TclIconButton(TclIcons.refresh_cw, iconSize, iconGlyph, Color(0xFF808080)) {
                if (refreshing) return@TclIconButton
                if (!account.online) {
                    onToast("离线账户", "离线账户不需要刷新登录状态。")
                } else {
                    refreshing = true
                    scope.launch {
                        val result = runCatching { AuthService.refreshAccount(account) }
                        if (result.isSuccess) {
                            val updated = withRemoteSkin(context, result.getOrThrow())
                            if (index >= 0) AccountStore.replace(index, updated)
                            invalidateAvatars()
                            onToast("已刷新皮肤！", updated.name)
                        } else {
                            onToast("刷新失败", result.exceptionOrNull()?.message ?: "请重新登录账户")
                        }
                        refreshing = false
                    }
                }
            }
        } else {
            TclIconButton(TclIcons.refresh_cw, iconSize, iconGlyph, Color(0xFF808080)) {
                invalidateAvatars()
                onToast("已刷新。", account.name)
            }
        }
        TclIconButton(TclIcons.copy, iconSize, iconGlyph, Color(0xFF808080)) {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("UUID", formatUuid(account.uuid)))
            onToast("已复制到剪贴板。", formatUuid(account.uuid))
        }
        if (!account.online) {
            TclIconButton(TclIcons.palette, iconSize, iconGlyph, Color(0xFF808080)) {
                onEditSkin(account)
            }
        }
        TclIconButton(TclIcons.trash_2, iconSize, iconGlyph, Color(0xFF808080)) {
            if (AccountStore.accounts.size <= 1) {
                onToast("无法删除", "至少需要保留一个账户。")
                return@TclIconButton
            }
            showDialog(
                TclDialog.Confirm(
                    title = "删除账户",
                    message = "确定要删除账户 ${account.name} 吗？此操作不可撤销。",
                    onConfirm = {
                        AccountStore.remove(index)
                        onToast("账户已删除", account.name)
                    }
                , confirmText = "删除", danger = true)
            )
        }
    }
}

@Composable
private fun SkinCard(
    account: AccountItem,
    narrow: Boolean,
    onToast: (String, String) -> Unit,
    openUrl: (String) -> Unit,
    onEditSkin: (AccountItem) -> Unit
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
                    SkinButtons(account, onToast, openUrl, onEditSkin)
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    SkinPreview(account)
                    Spacer(Modifier.width(20.dp))
                    Column(Modifier.weight(1f)) {
                        SkinHint(account)
                        Spacer(Modifier.height(12.dp))
                        SkinButtons(account, onToast, openUrl, onEditSkin)
                    }
                }
            }
        }
    }
}

@Composable
private fun SkinPreview(account: AccountItem) {
    Box(
        Modifier
            .size(112.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Color.White.copy(alpha = 0.06f)),
        contentAlignment = Alignment.Center
    ) {
        AccountAvatar(account, 64.dp)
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
    openUrl: (String) -> Unit,
    onEditSkin: (AccountItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshing by remember(account.uuid) { mutableStateOf(false) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SkinButton("修改皮肤", true) { onEditSkin(account) }
        SkinButton("更换披风", false) {
            onToast("披风设置", "请在官网的个人资料页更换披风。")
            openUrl("https://www.minecraft.net/profile")
        }
        SkinButton("保存皮肤文件", false) {
            val bitmap = Skins.fullSkin(context, account)
            if (bitmap == null) {
                onToast("保存皮肤文件", "当前账户没有可用的皮肤档案。")
            } else {
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val dir = context.getExternalFilesDir(null) ?: context.filesDir
                            val target = java.io.File(dir, "TCraft-${account.name}.png")
                            target.outputStream().use {
                                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                            }
                            target
                        }
                    }
                    result.onSuccess { onToast("已保存皮肤文件", it.absolutePath) }
                        .onFailure { onToast("保存失败", it.message ?: "无法写入文件") }
                }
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

private suspend fun withRemoteSkin(context: Context, account: AccountItem): AccountItem {
    if (!account.online || account.userType !in listOf("legacy", "nide")) return account
    val skin = withContext(Dispatchers.IO) {
        runCatching {
            Skins.fetchYggdrasilSkin(
                context,
                AuthService.apiRoot(account),
                account.uuid,
                account.name
            )
        }.getOrNull()
    }
    return if (skin.isNullOrBlank()) account else account.copy(skin = skin)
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

private fun serverKey(server: String?): String {
    var value = server.orEmpty().trim().trimEnd('/').lowercase()
    val cut = value.lastIndexOf("/api/yggdrasil")
    if (cut > 0) value = value.substring(0, cut)
    return value
}

@Composable
private fun PlatformAccountsDialog(
    server: String,
    onDismiss: () -> Unit,
    onToast: (String, String) -> Unit,
    onAdd: (String) -> Unit
) {
    val context = LocalContext.current
    val selected = AccountStore.selected
    val groups = AccountStore.accounts.mapIndexedNotNull { index, item ->
        if (item.userType == "legacy" && item.online) index to item else null
    }.groupBy { serverKey(it.second.server) }.values.toList()
    TclDialogWindow(onDismiss = onDismiss) {
        val dismissDialog = LocalTclDialogDismiss.current
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .width((maxWidth * 0.92f).coerceAtMost(460.dp))
                    .tclDialogTransform(LocalTclDialogAnim.current)
                    .shadow(
                        20.dp,
                        RoundedCornerShape(7.dp),
                        ambientColor = TclColors.Text.copy(alpha = 0.32f),
                        spotColor = TclColors.Text.copy(alpha = 0.32f)
                    )
                    .clip(RoundedCornerShape(7.dp))
                    .background(TclColors.DialogBg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 18.dp)
            ) {
                TclText(
                    "账户平台",
                    21f,
                    TclColors.AccentDark,
                    FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 7.dp, end = 70.dp, bottom = 9.dp)
                )
                Box(Modifier.fillMaxWidth().height(2.dp).background(TclColors.AccentDark))
                Column(Modifier.fillMaxWidth().padding(start = 7.dp, end = 7.dp, top = 15.dp)) {
                    TclText(
                        "当前平台：${Lang.translate(platformLabel(server))}。这里列出已添加的第三方账户，点击即可切换启动账户。",
                        12f,
                        TclColors.TextSecondary,
                        lineHeight = 17f
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        groups.forEachIndexed { groupIndex, group ->
                            if (groupIndex > 0) Spacer(Modifier.height(8.dp))
                            TclText(
                                platformLabel(group.first().second.server.orEmpty()),
                                12f,
                                TclColors.Accent,
                                FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 5.dp, top = 4.dp, bottom = 2.dp)
                            )
                            group.forEach { (index, item) ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickNoRipple {
                                            AccountStore.select(index)
                                            onToast("已切换启动账户。", item.name)
                                            dismissDialog()
                                        }
                                        .padding(end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        Modifier
                                            .width(5.dp)
                                            .fillMaxHeight()
                                            .padding(vertical = 6.dp)
                                            .background(
                                                if (index == selected) TclColors.Accent else Color.Transparent
                                            )
                                    )
                                    Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
                                        AccountAvatar(item, 26.dp)
                                    }
                                    Spacer(Modifier.width(9.dp))
                                    Column(Modifier.weight(1f)) {
                                        TclText(
                                            item.name,
                                            14f,
                                            if (index == selected) TclColors.Accent else TclColors.Text,
                                            FontWeight.Normal,
                                            maxLines = 1
                                        )
                                        TclText(
                                            formatUuid(item.uuid),
                                            11.5f,
                                            if (index == selected) TclColors.AccentLight
                                            else TclColors.Text.copy(alpha = 0.55f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        if (groups.isEmpty()) {
                            TclText(
                                "还没有已添加的第三方账户。",
                                12f,
                                TclColors.Text.copy(alpha = 0.7f),
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TclButton("打开平台", TclButtonType.Theme, Modifier.height(32.dp)) {
                            try {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse(
                                            if (server.contains("littleskin.cn", true)) {
                                                "${server.trimEnd('/').substringBefore("/api/yggdrasil")}/user?lang=zh_CN"
                                            } else {
                                                server.trimEnd('/').substringBefore("/api/yggdrasil")
                                            }
                                        )
                                    )
                                )
                            } catch (e: Exception) {
                                onToast("无法打开平台", server)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        TclButton("添加账户", TclButtonType.Normal, Modifier.height(32.dp)) { onAdd(server) }
                        Spacer(Modifier.width(8.dp))
                        TclButton("关闭", TclButtonType.Normal, Modifier.height(32.dp)) { dismissDialog() }
                    }
                }
            }
        }
    }
}
