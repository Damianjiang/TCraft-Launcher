package top.tcraft.launcher.ui.pages

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.AccountStore
import top.tcraft.launcher.R
import top.tcraft.launcher.Skins
import top.tcraft.launcher.model.AccountItem
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.LocalTclDialogAnim
import top.tcraft.launcher.ui.components.LocalTclDialogDismiss
import top.tcraft.launcher.ui.components.Skin3DView
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclDialogWindow
import top.tcraft.launcher.ui.components.tclDialogTransform
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclInputField
import top.tcraft.launcher.ui.components.TclPic
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.invalidateAvatars
import top.tcraft.launcher.ui.components.tclPress
import top.tcraft.launcher.ui.theme.TclColors

private data class SkinSource(val title: String, val info: String, val icon: Int)

private val skinSources = listOf(
    SkinSource("默认", "根据玩家名自动选择默认皮肤", TclIcons.user),
    SkinSource("Steve", "经典 Steve 皮肤", TclIcons.user),
    SkinSource("Alex", "细手臂 Alex 皮肤", TclIcons.user),
    SkinSource("正版玩家皮肤", "输入一个正版 ID，套用它当前使用的皮肤", TclIcons.globe),
    SkinSource("本地皮肤图片文件", "从手机中选择一张 64×32 或 64×64 的皮肤图片", TclIcons.image),
    SkinSource("LittleSkin 皮肤站", "输入 LittleSkin 上的角色名，直接拉取该角色皮肤", TclIcons.cloud_download),
    SkinSource("自定义皮肤站", "填写 Blessing Skin 等站点的 CSL 地址与角色名", TclIcons.server)
)

@Composable
fun SkinPickerDialog(
    account: AccountItem,
    onDismiss: () -> Unit,
    onToast: (String, String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isOnlineAccount = account.online
    val initialType = Skins.sourceOf(account.skin)
    var type by remember(account.uuid) { mutableIntStateOf(initialType) }
    var preview by remember(account.uuid) { mutableStateOf(initialSkin(account, initialType)) }
    var previewPath by remember(account.uuid) { mutableStateOf<String?>(null) }
    var nameInput by remember { mutableStateOf("") }
    var apiInput by remember { mutableStateOf("") }
    var fetchDialog by remember { mutableIntStateOf(-1) }
    var fetchDismiss by remember { mutableStateOf<(() -> Unit)?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(preview) {
        val skin = preview.ifBlank { Skins.defaultGender(account) }
        previewPath = withContext(Dispatchers.IO) {
            runCatching { Skins.materialize(context, skin) }.getOrDefault("")
        }
    }

    fun pick(index: Int) {
        if (busy) return
        type = index
        when (index) {
            0 -> preview = Skins.defaultGender(account)
            1 -> preview = "Steve"
            2 -> preview = "Alex"
            3, 5, 6 -> if (!isOnlineAccount) fetchDialog = index
        }
    }

    val localPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null || isOnlineAccount) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            runCatching {
                withContext(Dispatchers.IO) { Skins.importLocal(context, uri, account.name) }
            }.onSuccess {
                preview = it
                type = 4
            }.onFailure {
                onToast("导入失败", it.message ?: "请选择 PNG 皮肤")
            }
            busy = false
        }
    }

    fun fetch() {
        if (isOnlineAccount || busy) return
        val who = nameInput.trim()
        if (who.isEmpty()) {
            onToast("缺少玩家名", "请先填写玩家名 / 角色名再获取皮肤。")
            return
        }
        if (type == 6 && apiInput.trim().isEmpty()) {
            onToast("缺少皮肤站地址", "请填写 Blessing Skin 等站点的 CSL 地址。")
            return
        }
        busy = true
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    when (type) {
                        3 -> Skins.fetchMojangSkin(context, who, account.name)
                        5 -> Skins.fetchCslSkin(context, "https://littleskin.cn", who, account.name)
                        else -> Skins.fetchCslSkin(context, apiInput.trim(), who, account.name)
                    }
                }
            }
            result.onSuccess {
                preview = it
                fetchDismiss?.invoke()
                onToast("已获取皮肤", who)
            }.onFailure {
                onToast("获取皮肤失败", it.message ?: "请检查玩家名或网络")
            }
            busy = false
        }
    }

    TclDialogWindow(onDismiss = onDismiss) {
        val dismissDialog = LocalTclDialogDismiss.current
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val sideBySide = maxWidth >= 380.dp
            val cardWidth = if (sideBySide) (maxWidth * 0.92f).coerceAtMost(580.dp) else maxWidth * 0.94f
            val contentHeight = (maxHeight - 160.dp).coerceIn(150.dp, 560.dp)
            val availableHeight = contentHeight - 15.dp
            val previewHeight = if (sideBySide) availableHeight else (availableHeight * 0.42f).coerceAtMost(180.dp)
            val previewWidth = (previewHeight * 0.9f)
                .coerceAtMost(if (sideBySide) cardWidth * 0.44f else cardWidth * 0.5f)
                .coerceAtLeast(96.dp)
            val previewBoxHeight = (previewWidth / 0.9f).coerceAtMost(previewHeight)
            Column(
                Modifier
                    .width(cardWidth)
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
                    "${if (isOnlineAccount) "查看皮肤" else "编辑皮肤"} - ${account.name}",
                    23f,
                    TclColors.AccentDark,
                    FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 7.dp, end = 70.dp, bottom = 9.dp)
                )
                Box(Modifier.fillMaxWidth().height(2.dp).background(TclColors.AccentDark))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(contentHeight)
                        .padding(start = 7.dp, end = 7.dp, top = 15.dp)
                ) {
                    if (sideBySide) {
                        Row(
                            Modifier.fillMaxHeight(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            PreviewBox(account, previewPath, previewWidth, previewBoxHeight)
                            Column(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState())
                            ) {
                                SourceList(account, type) { index ->
                                    if (index == 4 && !isOnlineAccount) localPicker.launch("image/png") else pick(index)
                                }
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxHeight()) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                PreviewBox(account, previewPath, previewWidth, previewBoxHeight)
                            }
                            Spacer(Modifier.height(10.dp))
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                                SourceList(account, type) { index ->
                                    if (index == 4 && !isOnlineAccount) localPicker.launch("image/png") else pick(index)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().padding(start = 7.dp, end = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TclText(
                        if (isOnlineAccount) "拖动模型可旋转查看；此窗口只做预览，不会修改皮肤。"
                        else "拖动模型可旋转查看，选好来源后点「确定」生效。",
                        13f,
                        TclColors.Text.copy(alpha = 0.72f),
                        modifier = Modifier.weight(1f),
                        lineHeight = 18f,
                        maxLines = 2
                    )
                    if (isOnlineAccount) {
                        if (account.userType == "legacy") {
                            Spacer(Modifier.width(10.dp))
                            TclButton("打开平台", TclButtonType.Theme, Modifier.height(32.dp)) {
                                openPlatform(context, account.server, onToast)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        TclButton("关闭", TclButtonType.Normal, Modifier.height(32.dp)) { dismissDialog() }
                    } else {
                        Spacer(Modifier.width(10.dp))
                        TclButton("取消", TclButtonType.Normal, Modifier.height(32.dp)) { dismissDialog() }
                        Spacer(Modifier.width(10.dp))
                        TclButton("确定", TclButtonType.Highlight, Modifier.height(32.dp), enabled = !busy) {
                            if (preview.isBlank()) {
                                onToast("还没有可用的皮肤预览", "先选择一个来源并获取成功后，再点「确定」。")
                                return@TclButton
                            }
                            val index = AccountStore.accounts.indexOfFirst { item -> item.uuid == account.uuid }
                                .let { if (it >= 0) it else AccountStore.accounts.indexOf(account) }
                            if (index < 0) {
                                onToast("保存失败", "账户已不存在。")
                                return@TclButton
                            }
                            // Store a blank marker for the default option so the
                            // model keeps following the player name.
                            val saved = if (type == 0) "" else preview
                            AccountStore.setSkin(index, saved)
                            invalidateAvatars()
                            onToast("皮肤已更换", "${account.name} · ${skinLabel(saved)}")
                            dismissDialog()
                        }
                    }
                }
            }
        }
    }
    if (fetchDialog >= 0) {
        SkinFetchDialog(
            type = fetchDialog,
            nameInput = nameInput,
            apiInput = apiInput,
            busy = busy,
            onName = { nameInput = it },
            onApi = { apiInput = it },
            onFetch = ::fetch,
            onDismiss = { fetchDialog = -1 },
            onRegisterDismiss = { fetchDismiss = it }
        )
    }
}

@Composable
private fun PreviewBox(
    account: AccountItem,
    path: String?,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp
) {
    var animated by remember { mutableStateOf(true) }
    var zoom by remember { mutableFloatStateOf(1f) }
    val buttonBg = TclColors.DialogBg.copy(alpha = 0.85f)
    Box(
        Modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(5.dp))
            .background(TclColors.fieldBg)
    ) {
        Skin3DView(
            uuid = account.uuid,
            skinFile = path,
            animated = animated,
            zoomTarget = zoom,
            modifier = Modifier.fillMaxSize()
        )
        Box(Modifier.fillMaxSize().padding(6.dp)) {
            Row(
                Modifier.align(Alignment.BottomStart),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TclIconButton(TclIcons.plus, 26.dp, 14.dp, TclColors.Text, buttonBg) {
                    zoom = (zoom + 0.2f).coerceIn(0.6f, 2.2f)
                }
                TclIconButton(TclIcons.minus, 26.dp, 14.dp, TclColors.Text, buttonBg) {
                    zoom = (zoom - 0.2f).coerceIn(0.6f, 2.2f)
                }
            }
            Box(Modifier.align(Alignment.BottomEnd)) {
                TclIconButton(
                    if (animated) TclIcons.pause else TclIcons.play,
                    26.dp,
                    14.dp,
                    TclColors.Text,
                    buttonBg
                ) { animated = !animated }
            }
        }
    }
}

@Composable
private fun SourceList(account: AccountItem, type: Int, onClick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        skinSources.forEachIndexed { index, source ->
            SkinSourceRow(account, index, source, index == type) { onClick(index) }
        }
    }
}

@Composable
private fun SkinFetchDialog(
    type: Int,
    nameInput: String,
    apiInput: String,
    busy: Boolean,
    onName: (String) -> Unit,
    onApi: (String) -> Unit,
    onFetch: () -> Unit,
    onDismiss: () -> Unit,
    onRegisterDismiss: (() -> Unit) -> Unit
) {
    val source = skinSources[type]
    TclDialogWindow(onDismiss = onDismiss, dismissible = !busy, dismissOnMask = !busy) {
        val dismissDialog = LocalTclDialogDismiss.current
        LaunchedEffect(Unit) { onRegisterDismiss(dismissDialog) }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .width((maxWidth * 0.9f).coerceAtMost(420.dp))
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
                    .padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 18.dp)
            ) {
                TclText(source.title, 20f, TclColors.AccentDark, FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(2.dp).background(TclColors.AccentDark))
                Spacer(Modifier.height(14.dp))
                TclText(source.info, 12f, TclColors.TextSecondary, lineHeight = 18f)
                Spacer(Modifier.height(12.dp))
                TclInputField(nameInput, "玩家名 / 角色名", Modifier.fillMaxWidth(), 32.dp) { onName(it) }
                if (type == 6) {
                    Spacer(Modifier.height(6.dp))
                    TclInputField(apiInput, "皮肤站地址，例如 https://littleskin.cn/csl", Modifier.fillMaxWidth(), 32.dp) { onApi(it) }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TclButton("取消", TclButtonType.Normal, Modifier.height(32.dp), enabled = !busy) { dismissDialog() }
                    Spacer(Modifier.width(10.dp))
                    TclButton(
                        if (busy) "获取中…" else "获取皮肤",
                        TclButtonType.Theme,
                        Modifier.height(32.dp),
                        enabled = !busy
                    ) { onFetch() }
                }
            }
        }
    }
}

@Composable
private fun SkinSourceRow(
    account: AccountItem,
    index: Int,
    source: SkinSource,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val background by animateColorAsState(
        targetValue = when {
            pressed -> TclColors.AccentPale2
            selected -> Color.Transparent
            else -> Color.Transparent
        },
        animationSpec = tween(if (pressed) 120 else 180),
        label = "skinSourcePress"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(36.dp)
            .tclPress(pressed, 0.99f)
            .clip(RoundedCornerShape(4.dp))
            .background(background)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(5.dp)
                .fillMaxHeight()
                .padding(vertical = 6.dp)
                .background(if (selected) TclColors.Accent else Color.Transparent)
        )
        Box(Modifier.width(34.dp).padding(start = 2.dp, end = 9.dp), contentAlignment = Alignment.Center) {
            when (index) {
                0 -> TclPic(
                    if (Skins.defaultGender(account) == "Alex") R.drawable.alex_head
                    else R.drawable.steve_head,
                    18.dp
                )
                1 -> TclPic(R.drawable.steve_head, 18.dp)
                2 -> TclPic(R.drawable.alex_head, 18.dp)
                else -> TclIcon(source.icon, 17.dp, TclColors.Text)
            }
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            TclText(
                source.title,
                13f,
                if (selected) TclColors.Accent else TclColors.Text,
                FontWeight.Normal,
                maxLines = 1
            )
            TclText(
                source.info,
                11.5f,
                if (selected) TclColors.AccentLight else TclColors.TextTertiary,
                lineHeight = 14f,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun initialSkin(account: AccountItem, type: Int): String = when (type) {
    1 -> "Steve"
    2 -> "Alex"
    0 -> Skins.defaultGender(account)
    else -> account.skin
}

private fun skinLabel(skin: String): String = when (Skins.sourceOf(skin)) {
    1 -> "Steve"
    2 -> "Alex"
    0 -> "默认"
    else -> skin.substringAfterLast('/')
}

private fun openPlatform(
    context: android.content.Context,
    server: String?,
    onToast: (String, String) -> Unit
) {
    var raw = server.orEmpty().trim().trimEnd('/')
    val cut = raw.lowercase().lastIndexOf("/api/yggdrasil")
    if (cut > 0) raw = raw.substring(0, cut)
    val url = if (raw.contains("littleskin.cn", true)) "$raw/user?lang=zh_CN" else raw
    if (url.isBlank()) {
        onToast("没有平台地址", "请重新登录该账户。")
        return
    }
    runCatching {
        context.startActivity(
            android.content.Intent(
                android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse(url)
            )
        )
    }.onFailure { onToast("无法打开平台", url) }
}
