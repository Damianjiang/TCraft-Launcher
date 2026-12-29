package top.tcraft.launcher.ui.pages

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.tcraft.launcher.AccountStore
import top.tcraft.launcher.AuthCharacter
import top.tcraft.launcher.AuthService
import top.tcraft.launcher.AuthSession
import top.tcraft.launcher.Lang
import top.tcraft.launcher.Skins
import top.tcraft.launcher.ui.TclDialog
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.UiController
import top.tcraft.launcher.ui.components.DialogButtons
import top.tcraft.launcher.ui.components.DialogTitle
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.tclText

@Composable
fun AddAccountDialog(ui: UiController) {
    DialogTitle("添加账户")
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 15.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        AccountMethodRow(
            TclIcons.badge_check,
            "微软账号",
            "使用微软账号登录，支持正版皮肤与跨设备同步"
        ) { ui.show(TclDialog.MsLoginInfo) }
        AccountMethodRow(
            TclIcons.user,
            "离线账号",
            "无需正版账号，输入玩家名即可直接游玩"
        ) { ui.show(TclDialog.OfflineLogin) }
        AccountMethodRow(
            TclIcons.globe,
            "LittleSkin / 第三方 Yggdrasil",
            "使用 LittleSkin 账号登录并加载其皮肤，第三方 Yggdrasil 外置登录"
        ) { ui.show(TclDialog.YggdrasilLogin()) }
        AccountMethodRow(
            TclIcons.key_round,
            "统一通行证",
            "使用服务器码登录第三方服务器"
        ) { ui.show(TclDialog.NideLogin) }
    }
    DialogButtons {
        TclButton("取消", TclButtonType.Normal) { ui.close() }
    }
}

@Composable
private fun AccountMethodRow(icon: Int, title: String, desc: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(5.dp))
            .clickNoRipple(onClick)
            .padding(start = 1.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
            TclIcon(icon, 17.dp, TclColors.Text)
        }
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            TclText(title, 14f, TclColors.Text, FontWeight.Normal, maxLines = 1)
            TclText(
                desc,
                11.5f,
                TclColors.Text.copy(alpha = 0.55f),
                maxLines = 1
            )
        }
    }
}

@Composable
fun MsLoginInfoDialog(ui: UiController) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clientId = top.tcraft.launcher.MicrosoftAuth.DEFAULT_CLIENT_ID
    var info by remember { mutableStateOf<top.tcraft.launcher.DeviceCodeInfo?>(null) }
    var status by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun begin() {
        if (loading) return
        loading = true
        error = null
        info = null
        status = "正在获取设备码…"
        scope.launch {
            runCatching { top.tcraft.launcher.MicrosoftAuth.start(clientId) }
                .onSuccess { started ->
                    info = started
                    status = "请在 ${started.verificationUri} 输入代码"
                    runCatching {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                            as android.content.ClipboardManager
                        clipboard.setPrimaryClip(
                            android.content.ClipData.newPlainText("device code", started.userCode)
                        )
                    }
                    runCatching {
                        top.tcraft.launcher.MicrosoftAuth.poll(clientId, started) { status = it }
                    }.onSuccess { account ->
                        AccountStore.addMicrosoft(account)
                        ui.close()
                        ui.toast("已添加微软账户", account.name)
                    }.onFailure {
                        loading = false
                        error = it.message ?: "授权失败"
                    }
                }
                .onFailure {
                    loading = false
                    error = it.message ?: "无法获取设备码"
                }
        }
    }

    LaunchedEffect(Unit) { begin() }

    DialogTitle("登录微软账号")
    Column(Modifier.fillMaxWidth().padding(start = 7.dp, end = 7.dp, top = 12.dp)) {
        TclText(
            "正在获取设备码，拿到代码后到浏览器打开授权页输入即可。",
            11.5f,
            TclColors.TextSecondary,
            lineHeight = 16f
        )
        Spacer(Modifier.height(8.dp))
        info?.let { code ->
            GlassCode(code.userCode)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TclButton("复制代码", TclButtonType.Normal, Modifier.height(28.dp)) {
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                        as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("device code", code.userCode))
                    ui.toast("已复制", code.userCode)
                }
                TclButton("打开授权页", TclButtonType.Highlight, Modifier.height(28.dp)) {
                    runCatching {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(code.verificationUri)))
                    }.onFailure { ui.toast("无法打开浏览器", code.verificationUri) }
                }
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                TclText(status, 11f, TclColors.TextSecondary)
            }
        }
        if (info == null && status.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            TclText(status, 11f, TclColors.TextSecondary)
        }
        error?.let {
            Spacer(Modifier.height(6.dp))
            TclText(it, 11f, TclColors.Red, lineHeight = 16f)
        }
        Spacer(Modifier.height(10.dp))
        DialogButtons(topPadding = 0.dp, endPadding = 0.dp, spacing = 8.dp) {
            TclButton("取消", TclButtonType.Normal) { ui.close() }
            TclButton(
                if (loading) "等待授权…" else "重新获取",
                TclButtonType.Highlight,
                enabled = !loading
            ) { begin() }
        }
    }
}

@Composable
private fun GlassCode(code: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(TclColors.fieldBg)
            .border(1.dp, TclColors.AccentPale2, RoundedCornerShape(6.dp))
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        TclText(code, 19f, TclColors.Text, FontWeight.Bold)
    }
}

@Composable
fun OfflineLoginDialog(ui: UiController) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var name by remember { mutableStateOf("") }
    val clean = name.trim()
    val valid = clean.isNotEmpty()
    val mcNameValid = clean.length in 1..16 && clean.all { it == '_' || it.isLetterOrDigit() && it.code < 128 }
    DialogTitle("添加离线模式账户")
    Column(Modifier.fillMaxWidth().padding(start = 7.dp, end = 7.dp, top = 15.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclText("用户名", 14f, TclColors.Text)
            Spacer(Modifier.width(15.dp))
            DialogField(
                value = name,
                onValueChange = { if (it.length <= 60) name = it },
                placeholder = "建议使用英文字符、数字以及下划线命名，且长度不超过 16 个字符",
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(12.dp))
        TclText(
            "购买 Minecraft",
            14f,
            TclColors.AccentDark,
            modifier = Modifier
                .clickNoRipple {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse(
                                    "https://www.minecraft.net/zh-hans/store/minecraft-java-bedrock-edition-pc"
                                )
                            )
                        )
                    }.onFailure { ui.toast("打开链接失败", it.message ?: "未知错误") }
                }
                .padding(start = 2.dp, bottom = 12.dp)
        )
        DialogButtons(topPadding = 0.dp) {
            if (!valid) {
                TclText(
                    "必填项",
                    13f,
                    TclColors.Red,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            TclButton("登录", TclButtonType.Highlight, enabled = valid) {
                val add = {
                    AccountStore.addOffline(clean)
                    ui.close()
                    ui.toast("已添加账户", clean)
                }
                if (!mcNameValid) {
                    ui.show(
                        TclDialog.Confirm(
                            title = "警告",
                            message = "离线模式账户用户名建议仅使用英文字符、数字以及下划线，且长度不超过 16 个字符。确定要继续吗？",
                            confirmText = "确定",
                            danger = false,
                            onConfirm = add
                        )
                    )
                } else {
                    add()
                }
            }
            TclButton("取消", TclButtonType.Normal) { ui.close() }
        }
    }
}

@Composable
fun YggdrasilLoginDialog(ui: UiController, initialServer: String = "https://littleskin.cn/api/yggdrasil") {
    val context = androidx.compose.ui.platform.LocalContext.current
    var server by remember { mutableStateOf(initialServer) }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var session by remember { mutableStateOf<AuthSession?>(null) }
    val scope = rememberCoroutineScope()
    val valid = server.isNotBlank() && user.isNotBlank() && password.isNotEmpty() && !loading

    fun add(pickedSession: AuthSession, character: AuthCharacter) {
        loading = true
        error = null
        scope.launch {
            try {
                val finalSession = if (pickedSession.selected?.uuid == character.uuid) {
                    pickedSession
                } else {
                    AuthService.select(pickedSession, character)
                }
                val chosen = finalSession.selected ?: character
                val skin = withContext(Dispatchers.IO) {
                    runCatching {
                        Skins.fetchYggdrasilSkin(
                            context,
                            finalSession.server,
                            chosen.uuid,
                            chosen.name
                        )
                    }.getOrDefault(Skins.defaultGender(chosen.uuid))
                }
                AccountStore.addYggdrasil(
                    chosen.name,
                    finalSession.server,
                    chosen.uuid,
                    finalSession.accessToken,
                    finalSession.clientToken,
                    skin
                )
                ui.close()
                ui.toast("已添加账户", chosen.name)
            } catch (e: Exception) {
                loading = false
                session = null
                error = e.message ?: "登录失败"
            }
        }
    }

    val pending = session
    if (pending != null && pending.selected == null) {
        RolePickerDialog(
            session = pending,
            loading = loading,
            error = error,
            onPick = { add(pending, it) },
            onCancel = { ui.close() }
        )
        return
    }

    DialogTitle("登录第三方账户")
    Column(Modifier.fillMaxWidth().padding(start = 7.dp, end = 7.dp, top = 15.dp)) {
        TclText(
            "皮肤站 API 地址，一般以 /api/yggdrasil 结尾（如 LittleSkin）。",
            11.5f,
            TclColors.TextSecondary,
            lineHeight = 16f
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            DialogField(
                value = server,
                onValueChange = { server = it },
                placeholder = "认证服务器，例如 https://littleskin.cn/api/yggdrasil",
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            TclButton("打开平台", TclButtonType.Normal, Modifier.width(78.dp).height(32.dp)) {
                var raw = server.trim().substringBefore("/authserver").trimEnd('/')
                val cut = raw.lowercase().lastIndexOf("/api/yggdrasil")
                if (cut > 0) raw = raw.substring(0, cut)
                val url = if (raw.contains("littleskin.cn", true)) "$raw/user?lang=zh_CN" else raw
                if (url.isBlank()) {
                    ui.toast("打开平台", "请先填写皮肤站地址")
                } else {
                    runCatching {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                    }.onFailure { ui.toast("无法打开浏览器", url) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        DialogField(user, { user = it }, "用户名")
        Spacer(Modifier.height(8.dp))
        DialogField(password, { password = it }, "密码", password = true)
        error?.let {
            Spacer(Modifier.height(6.dp))
            TclText(it, 11f, TclColors.Red, lineHeight = 16f)
        }
        Spacer(Modifier.height(8.dp))
        DialogButtons(topPadding = 0.dp, endPadding = 0.dp, spacing = 8.dp) {
            TclButton("取消", TclButtonType.Normal) { ui.close() }
            TclButton(if (loading) "登录中…" else "登录并添加", TclButtonType.Highlight, enabled = valid) {
                loading = true
                error = null
                scope.launch {
                    try {
                        val result = AuthService.yggdrasil(server, user, password)
                        val selected = result.selected
                        if (selected == null) {
                            session = result
                            loading = false
                        } else {
                            add(result, selected)
                        }
                    } catch (e: Exception) {
                        loading = false
                        error = e.message ?: "登录失败"
                    }
                }
            }
        }
    }
}

@Composable
private fun RolePickerDialog(
    session: AuthSession,
    loading: Boolean,
    error: String?,
    onPick: (AuthCharacter) -> Unit,
    onCancel: () -> Unit
) {
    DialogTitle("选择角色")
    Column(Modifier.fillMaxWidth().padding(start = 7.dp, end = 7.dp, top = 12.dp)) {
        TclText(
            "这个账号有多个角色，选一个用来启动游戏。",
            11.5f,
            TclColors.TextSecondary,
            lineHeight = 16f
        )
        Spacer(Modifier.height(8.dp))
        session.available.forEach { character ->
            TclButton(character.name, TclButtonType.Normal, Modifier.fillMaxWidth().height(34.dp), enabled = !loading) {
                onPick(character)
            }
            Spacer(Modifier.height(6.dp))
        }
        error?.let {
            TclText(it, 11f, TclColors.Red, lineHeight = 16f)
            Spacer(Modifier.height(6.dp))
        }
        DialogButtons(topPadding = 0.dp, endPadding = 0.dp, spacing = 8.dp) {
            TclButton("取消", TclButtonType.Normal) { onCancel() }
        }
    }
}

@Composable
fun NideLoginDialog(ui: UiController) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var code by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var session by remember { mutableStateOf<AuthSession?>(null) }
    val scope = rememberCoroutineScope()
    val valid = code.isNotBlank() && user.isNotBlank() && password.isNotEmpty() && !loading

    fun add(pickedSession: AuthSession, character: AuthCharacter) {
        loading = true
        error = null
        scope.launch {
            try {
                val finalSession = if (pickedSession.selected?.uuid == character.uuid) {
                    pickedSession
                } else {
                    AuthService.select(pickedSession, character)
                }
                val chosen = finalSession.selected ?: character
                val skin = withContext(Dispatchers.IO) {
                    runCatching {
                        Skins.fetchYggdrasilSkin(
                            context,
                            finalSession.server,
                            chosen.uuid,
                            chosen.name
                        )
                    }.getOrDefault(Skins.defaultGender(chosen.uuid))
                }
                val serverCode = runCatching { AuthService.nideCode(code) }.getOrDefault("")
                AccountStore.addNide(
                    chosen.name,
                    serverCode,
                    chosen.uuid,
                    finalSession.accessToken,
                    finalSession.clientToken,
                    skin
                )
                ui.close()
                ui.toast("已添加账户", chosen.name)
            } catch (e: Exception) {
                loading = false
                session = null
                error = e.message ?: "登录失败"
            }
        }
    }

    val pending = session
    if (pending != null && pending.selected == null) {
        RolePickerDialog(
            session = pending,
            loading = loading,
            error = error,
            onPick = { add(pending, it) },
            onCancel = { ui.close() }
        )
        return
    }

    DialogTitle("登录统一通行证")
    Column(Modifier.fillMaxWidth().padding(start = 7.dp, end = 7.dp, top = 15.dp)) {
        DialogField(code, { code = it }, "服务器码（联系服务器管理员获取）")
        Spacer(Modifier.height(8.dp))
        DialogField(user, { user = it }, "用户名")
        Spacer(Modifier.height(8.dp))
        DialogField(password, { password = it }, "密码", password = true)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclText("没有账号？", 12f, TclColors.TextSecondary)
            TclText(
                "注册账号",
                12f,
                TclColors.AccentDark,
                modifier = Modifier
                    .clickNoRipple {
                        val serverCode = runCatching { AuthService.nideCode(code) }.getOrDefault("")
                        if (serverCode.isBlank()) {
                            ui.toast("需要服务器码", "注册页地址由服务器码决定，请先填写服务器码。")
                        } else {
                            val url = "https://login.mc-user.com:233/$serverCode/register"
                            runCatching {
                                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                            }.onFailure { ui.toast("无法打开浏览器", url) }
                        }
                    }
                    .padding(start = 2.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        error?.let {
            TclText(it, 11f, TclColors.Red, lineHeight = 16f)
            Spacer(Modifier.height(6.dp))
        }
        DialogButtons(topPadding = 0.dp, endPadding = 0.dp, spacing = 8.dp) {
            TclButton("取消", TclButtonType.Normal) { ui.close() }
            TclButton(if (loading) "登录中…" else "登录并添加", TclButtonType.Highlight, enabled = valid) {
                loading = true
                error = null
                scope.launch {
                    try {
                        val result = AuthService.nide(code, user, password)
                        val selected = result.selected
                        if (selected == null) {
                            session = result
                            loading = false
                        } else {
                            add(result, selected)
                        }
                    } catch (e: Exception) {
                        loading = false
                        error = e.message ?: "登录失败"
                    }
                }
            }
        }
    }
}

@Composable
fun ConfirmDialog(ui: UiController, dialog: TclDialog.Confirm) {
    DialogTitle(dialog.title)
    Spacer(Modifier.height(12.dp))
    TclText(dialog.message, 12.5f, TclColors.TextSecondary, lineHeight = 19f)
    Spacer(Modifier.height(16.dp))
    DialogButtons {
        TclButton(
            Lang.translate(dialog.confirmText),
            if (dialog.danger) TclButtonType.Red else TclButtonType.Highlight
        ) {
            ui.close()
            dialog.onConfirm()
        }
        TclButton("取消", TclButtonType.Normal) { ui.close() }
    }
}

@Composable
fun InputDialog(ui: UiController, dialog: TclDialog.Input) {
    var value by remember(dialog.initial) { mutableStateOf(dialog.initial) }
    DialogTitle(dialog.title)
    Spacer(Modifier.height(10.dp))
    TclText(dialog.hint, 12f, TclColors.TextSecondary, lineHeight = 18f)
    Spacer(Modifier.height(10.dp))
    DialogField(value, { value = it }, dialog.initial, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(14.dp))
    DialogButtons {
        TclButton("确定", TclButtonType.Highlight, enabled = value.trim().isNotEmpty()) {
            ui.close()
            dialog.onConfirm(value.trim())
        }
        TclButton("取消", TclButtonType.Normal) { ui.close() }
    }
}

@Composable
fun DialogField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    password: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .height(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(TclColors.fieldBg)
            .border(1.dp, TclColors.AccentPale2, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(
                Lang.translate(placeholder),
                style = tclText(11.5f, TclColors.TextFaint),
                maxLines = 1
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 13.sp, color = TclColors.Text),
            cursorBrush = SolidColor(TclColors.Accent),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
