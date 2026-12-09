package top.tcraft.launcher.ui.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.tcraft.launcher.Haptics
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.model.Instance
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.PageEnterBlock
import top.tcraft.launcher.ui.components.tclPress
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration
import java.time.LocalTime

@Composable
fun HomePage(
    instance: Instance?,
    accountName: String?,
    onLaunch: () -> Unit,
    onOpenVersionSelect: () -> Unit,
    onOpenInstanceSettings: () -> Unit,
    onOpenFolder: () -> Unit = {},
    onCreateShortcut: () -> Unit = {},
    onExportPack: () -> Unit = {}
) {
    var menuOpen by remember { mutableStateOf(false) }
    var menuClosedAt by remember { mutableStateOf(0L) }
    fun closeMenu() {
        menuOpen = false
        menuClosedAt = System.currentTimeMillis()
    }
    val greeting = remember(top.tcraft.launcher.Lang.version) {
        val hour = LocalTime.now().hour
        when {
            hour <= 5 -> top.tcraft.launcher.Lang.translate("夜深了")
            hour <= 11 -> top.tcraft.launcher.Lang.translate("早上好")
            hour <= 17 -> top.tcraft.launcher.Lang.translate("下午好")
            else -> top.tcraft.launcher.Lang.translate("晚上好")
        }
    }
    val account = accountName?.takeIf { it.isNotBlank() }
    val greetText = if (account == null) greeting else "$greeting，$account"
    val subText = if (account == null) top.tcraft.launcher.Lang.translate("欢迎回到 TCL")
    else top.tcraft.launcher.Lang.translate("欢迎回来，今天也要玩得开心")
    val shadow = Shadow(Color.Black.copy(alpha = 0.65f), Offset(0.7f, 0.7f), 4f)
    val subShadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0.7f, 0.7f), 3f)
    val menuLift = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.roundToPx() }

    Box(Modifier.fillMaxSize()) {
        if (LauncherPrefs.settingBool("SystemDebugMode", false)) {
            var logLines by remember { mutableStateOf<List<String>>(emptyList()) }
            LaunchedEffect(Unit) {
                logLines = runCatching {
                    top.tcraft.launcher.AppLog.readTail(14).ifBlank { "暂无启动日志。" }.lines()
                }.getOrDefault(listOf("暂无启动日志。"))
            }
            PageEnterBlock(
                0,
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 25.dp, top = 20.dp)
                    .widthIn(max = 520.dp)
            ) {
                GlassCard(title = "启动日志") {
                    logLines.forEach { line ->
                        TclText(line, 10.5f, TclColors.TextSecondary, lineHeight = 14f, maxLines = 2)
                    }
                }
            }
        }
        if (menuOpen) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickNoRipple { closeMenu() }
            )
        }
        PageEnterBlock(
            1,
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 30.dp, bottom = 25.dp)
        ) {
            Column(
                Modifier.width(330.dp),
                horizontalAlignment = Alignment.End
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    androidx.compose.material3.Text(
                        text = greetText,
                        style = TextStyle(
                            fontSize = 19.sp,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            shadow = shadow
                        )
                    )
                    Spacer(Modifier.height(3.dp))
                    androidx.compose.material3.Text(
                        text = subText,
                        style = TextStyle(
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.95f),
                            shadow = subShadow
                        )
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().height(54.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LaunchButton(
                        instance = instance,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            closeMenu()
                            onLaunch()
                        }
                    )
                    Spacer(Modifier.width(6.dp))
                    MenuButton(open = menuOpen) {
                        if (menuOpen) {
                            closeMenu()
                        } else if (System.currentTimeMillis() - menuClosedAt > 250) {
                            menuOpen = true
                        }
                    }
                }
            }
        }

        val menuEnter: EnterTransition = if (LauncherPrefs.menuAnimation) {
            fadeIn(tween(130, easing = androidx.compose.animation.core.LinearEasing)) +
                scaleIn(
                    initialScale = 0.94f,
                    animationSpec = tween(
                        animDuration(220, LauncherPrefs.animSpeed),
                        easing = top.tcraft.launcher.ui.theme.BackOut15
                    )
                ) +
                slideInVertically(
                    animationSpec = tween(
                        animDuration(220, LauncherPrefs.animSpeed),
                        easing = top.tcraft.launcher.ui.theme.FluentOut3
                    ),
                    initialOffsetY = { menuLift }
                )
        } else {
            EnterTransition.None
        }
        val menuExit: ExitTransition = if (LauncherPrefs.menuAnimation) {
            fadeOut(tween(80, easing = androidx.compose.animation.core.LinearEasing)) +
                scaleOut(
                    targetScale = 0.96f,
                    animationSpec = tween(
                        animDuration(90, LauncherPrefs.animSpeed),
                        easing = androidx.compose.animation.core.LinearEasing
                    )
                )
        } else {
            ExitTransition.None
        }
        val opacity = LauncherPrefs.menuOpacity
        var menuAlpha = maxOf(TclColors.cardBg.alpha, 0.85f) * opacity / 100f
        if (opacity > 0) menuAlpha = maxOf(menuAlpha, 0.30f)

        AnimatedVisibility(
            visible = menuOpen,
            enter = menuEnter,
            exit = menuExit,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 30.dp, bottom = 85.dp)
        ) {
            Column(
                Modifier
                    .width(204.dp)
                    .heightIn(max = 220.dp)
                    .shadow(18.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .background(TclColors.DialogBg.copy(alpha = menuAlpha))
            ) {
                Column(
                    Modifier
                        .padding(8.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    MenuRow(TclIcons.layers, "版本选择") {
                        closeMenu()
                        onOpenVersionSelect()
                    }
                    Spacer(Modifier.height(2.dp))
                    MenuRow(
                        TclIcons.settings,
                        "版本设置",
                        enabled = instance != null
                    ) {
                        closeMenu()
                        onOpenInstanceSettings()
                    }
                    Spacer(Modifier.height(2.dp))
                    MenuRow(TclIcons.folder_open, "打开游戏目录", enabled = instance != null) {
                        closeMenu()
                        onOpenFolder()
                    }
                    Spacer(Modifier.height(2.dp))
                    MenuRow(TclIcons.external_link, "创建桌面快捷方式", enabled = instance != null) {
                        closeMenu()
                        onCreateShortcut()
                    }
                    Spacer(Modifier.height(2.dp))
                    MenuRow(TclIcons.packageIcon, "导出整合包", enabled = instance != null) {
                        closeMenu()
                        onExportPack()
                    }
                }
            }
        }
    }
}

@Composable
private fun LaunchButton(instance: Instance?, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(8.dp)
    val bg by androidx.compose.animation.animateColorAsState(
        targetValue = if (pressed) TclColors.Accent else TclColors.AccentDark,
        animationSpec = tween(100),
        label = "launchBg"
    )
    Box(
        modifier = modifier
            .height(54.dp)
            .tclPress(pressed, 0.96f)
            .shadow(10.dp, shape, ambientColor = Color(0xFF1A2233).copy(alpha = 0.25f))
            .clip(shape)
            .background(bg)
            .clickNoRipple(onClick)
    ) {
        TclText(
            if (instance != null) "启动游戏" else "下载游戏",
            14f,
            Color.White,
            FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = (-7.5).dp),
            lineHeight = 17f
        )
        TclText(
            instance?.name ?: "未找到可用的游戏版本",
            11f,
            Color.White.copy(alpha = 0.95f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 15.dp, end = 15.dp, bottom = 10.dp),
            lineHeight = 13f,
            maxLines = 1
        )
    }
}

@Composable
private fun MenuButton(open: Boolean, onClick: () -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = tween(
            animDuration(240, LauncherPrefs.animSpeed),
            easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
        ),
        label = "chevron"
    )
    Box(
        Modifier
            .width(48.dp)
            .height(54.dp)
            .shadow(10.dp, RoundedCornerShape(10.dp), ambientColor = Color(0xFF1A2233).copy(alpha = 0.25f))
            .clip(RoundedCornerShape(10.dp))
            .background(TclColors.AccentDark)
            .clickNoRipple(onClick),
        contentAlignment = Alignment.Center
    ) {
        TclIcon(
            TclIcons.chevron_down,
            30.dp,
            Color.White,
            modifier = Modifier.rotate(rotation)
        )
    }
}

@Composable
private fun MenuRow(icon: Int, text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.98f else 1f,
        animationSpec = tween(animDuration(if (pressed) 108 else 144, LauncherPrefs.animSpeed)),
        label = "menuRowScale"
    )
    val bg by animateColorAsState(
        targetValue = if (pressed && enabled) TclColors.AccentPale2 else Color.Transparent,
        animationSpec = tween(animDuration(if (pressed) 120 else 180, LauncherPrefs.animSpeed)),
        label = "menuRowBg"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .scale(scale)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null
            ) {
                Haptics.click(context)
                onClick()
            }
            .padding(horizontal = 8.dp)
            .alpha(if (enabled) 1f else 0.45f),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclIcon(icon, 17.dp, TclColors.Text)
        Spacer(Modifier.width(9.dp))
        TclText(text, 13f, TclColors.Text)
    }
}
