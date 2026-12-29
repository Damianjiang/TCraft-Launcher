package top.tcraft.launcher.ui.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.GameRunState
import top.tcraft.launcher.PortablePlugins
import top.tcraft.launcher.PluginException
import top.tcraft.launcher.TemplateCtx
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.model.Instance
import top.tcraft.launcher.ui.LocalUi
import top.tcraft.launcher.ui.TclIcons
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.PageEnterBlock
import top.tcraft.launcher.ui.components.tclPress
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.InstanceIconView
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration
import java.time.LocalTime
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.text.style.TextOverflow
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.BackOut2
import top.tcraft.launcher.ui.components.AutoCascadeContent
import top.tcraft.launcher.ui.components.SideNavItem
import top.tcraft.launcher.ui.components.popupBackground
import top.tcraft.launcher.Lang

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomePage(
    instance: Instance?,
    accountName: String?,
    onLaunch: () -> Unit,
    onOpenVersionSelect: () -> Unit,
    onOpenInstanceSettings: () -> Unit
) {
    val hideSelect = LauncherPrefs.settingBool("UiHiddenFunctionSelect", false)
    val hideModify = LauncherPrefs.settingBool("UiHiddenFunctionInstanceModify", false)
    var menuOpen by remember { mutableStateOf(false) }
    var menuClosedAt by remember { mutableStateOf(0L) }
    val closeMenu = remember {
        {
            menuOpen = false
            menuClosedAt = System.currentTimeMillis()
        }
    }
    androidx.compose.runtime.LaunchedEffect(hideSelect) {
        if (hideSelect) closeMenu()
    }
    val animationsOn = LauncherPrefs.animSpeed > 0 && LauncherPrefs.menuAnimation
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
    val shadow = remember { Shadow(Color.Black.copy(alpha = 0.65f), Offset(0.7f, 0.7f), 4f) }
    val subShadow = remember { Shadow(Color.Black.copy(alpha = 0.6f), Offset(0.7f, 0.7f), 3f) }
    val density = LocalDensity.current
    val menuLift = remember(density) { with(density) { 10.dp.roundToPx() } }
    val context = LocalContext.current
    var pendingCrash by remember {
        mutableStateOf(GameRunState.pendingCrash(context))
    }
    fun dismissCrash() {
        GameRunState.clearCrash(context)
        pendingCrash = null
    }

    Box(Modifier.fillMaxSize()) {
        pendingCrash?.let { crash ->
            CrashHintCard(
                instanceName = crash.first,
                summary = crash.second,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 24.dp, top = 22.dp),
                onDismiss = ::dismissCrash
            )
        }
        val ui = LocalUi.current
        val uiScope = rememberCoroutineScope()
        val debugLogs = LauncherPrefs.settingBool("SystemDebugMode", false)
        val pluginCommands = PortablePlugins.plugins
            .filter { !it.desktopOnly && PortablePlugins.isEnabled(it.id) }
            .flatMap { plugin -> plugin.commands.map { plugin to it } }
        if (debugLogs || pluginCommands.isNotEmpty()) {
            var logLines by remember { mutableStateOf<List<String>>(emptyList()) }
            LaunchedEffect(debugLogs) {
                if (!debugLogs) return@LaunchedEffect
                logLines = withContext(Dispatchers.IO) {
                    runCatching {
                        top.tcraft.launcher.AppLog.readTail(14).ifBlank { "暂无启动日志。" }.lines()
                    }.getOrDefault(listOf("暂无启动日志。"))
                }
            }
            Column(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 25.dp, end = 25.dp, top = 25.dp, bottom = 150.dp)
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(15.dp)
            ) {
                AutoCascadeContent(resetKey = "launchTop") {
                    if (debugLogs) {
                        GlassCard(title = "启动日志") {
                            logLines.forEach { line ->
                                TclText(line, 12f, TclColors.Gray2, lineHeight = 17f)
                            }
                        }
                    }
                    if (pluginCommands.isNotEmpty()) {
                        GlassCard(title = "插件扩展") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pluginCommands.forEach { (plugin, cmd) ->
                                    TclButton(cmd.name, TclButtonType.Normal) {
                                        val store = PortablePlugins.store(context, plugin.id)
                                        val runner = PluginActionRunner(
                                            context, plugin, store, emptyMap(),
                                            { t, s -> ui.toast(t, s) }, {}, {}
                                        )
                                        val ctx = TemplateCtx(null, "", store.snapshot(), emptyMap(), plugin)
                                        uiScope.launch {
                                            runCatching { runner.execute(cmd.action, ctx) }
                                                .onFailure {
                                                    val reason = (it as? PluginException)?.let { e ->
                                                        Lang.translate(e.reason) + e.detail
                                                    } ?: (it.message ?: "")
                                                    ui.toast(Lang.translate("插件运行失败"), reason)
                                                }
                                        }
                                    }
                                }
                            }
                        }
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
                Modifier
                    .widthIn(max = 330.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.End
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    androidx.compose.material3.Text(
                        text = greetText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
                    Modifier.fillMaxWidth().height(56.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LaunchButton(
                        instance = instance,
                        busy = top.tcraft.launcher.ui.LaunchUiState.busy.value,
                        progress = top.tcraft.launcher.ui.LaunchUiState.progress.value,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            closeMenu()
                            onLaunch()
                        }
                    )
                    if (!hideSelect) {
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
        }

        val menuEnter: EnterTransition = if (animationsOn) {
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
        val menuExit: ExitTransition = if (animationsOn) {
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
        AnimatedVisibility(
            visible = menuOpen,
            enter = menuEnter,
            exit = menuExit,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 30.dp, bottom = 87.dp)
        ) {
            Column(
                Modifier
                    .width(204.dp)
                    .heightIn(max = 220.dp)
                    .shadow(18.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .background(popupBackground(LauncherPrefs.menuOpacity))
            ) {
                Column(
                    Modifier
                        .padding(8.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (!hideSelect) {
                        MenuRow(TclIcons.layers, "版本选择") {
                            closeMenu()
                            onOpenVersionSelect()
                        }
                        if (!hideModify) {
                            MenuRow(
                                TclIcons.settings,
                                "版本设置",
                                enabled = instance != null
                            ) {
                                closeMenu()
                                onOpenInstanceSettings()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LaunchButton(
    instance: Instance?,
    busy: Boolean,
    progress: String,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(8.dp)
    val bg by animateColorAsState(
        targetValue = if ((hovered || pressed) && !busy) TclColors.Accent else TclColors.AccentDark,
        animationSpec = tween(animDuration(100, LauncherPrefs.animSpeed).coerceAtLeast(1), easing = FluentOut3),
        label = "launchBg"
    )
    val sweep = if (busy && LauncherPrefs.animSpeed > 0) {
        val transition = rememberInfiniteTransition(label = "launchSweep")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1300, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "launchSweepValue"
        )
    } else null
    Box(
        modifier = modifier
            .height(56.dp)
            .tclPress(pressed && !busy, 0.96f)
            .shadow(10.dp, shape, ambientColor = Color(0xFF1A2233).copy(alpha = 0.25f))
            .clip(shape)
            // Always use an opaque background; the old 0.65 alpha let wallpaper blocks show through buttons.
            .background(bg)
            .clickNoRipple({ if (!busy) onClick() }),
        contentAlignment = Alignment.Center
    ) {
        if (sweep != null) {
            val sweepValue = sweep.value
            Canvas(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
            ) {
                drawRect(Color.White.copy(alpha = 0.16f))
                val segment = size.width * 0.36f
                val start = (size.width + segment) * sweepValue - segment
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.85f),
                            Color.Transparent
                        ),
                        startX = start,
                        endX = start + segment
                    ),
                    topLeft = Offset(start, 0f),
                    size = Size(segment, size.height)
                )
            }
        }
        Column(
            Modifier.padding(horizontal = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TclText(
                if (busy) "正在启动游戏" else if (instance != null) "启动游戏" else "下载游戏",
                15f,
                Color.White,
                FontWeight.SemiBold,
                lineHeight = 18f,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            if (busy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    BusyDots()
                    TclText(
                        progress.ifBlank { "正在准备…" },
                        11f,
                        Color.White.copy(alpha = 0.9f),
                        lineHeight = 13f,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (instance != null) InstanceIconView(instance, 15.dp, corner = 4.dp)
                    TclText(
                        if (instance != null) versionLine(instance) else "尚未创建实例",
                        11f,
                        Color.White.copy(alpha = 0.86f),
                        lineHeight = 13f,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 206.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BusyDots() {
    val transition = rememberInfiniteTransition(label = "launchDots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "launchDotsPhase"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        repeat(3) { index ->
            val dist = (phase - index + 3f) % 3f
            val alpha = if (dist < 1f) 0.35f + 0.65f * (1f - dist) else 0.35f
            Box(
                Modifier
                    .size(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = alpha))
            )
        }
    }
}

private fun versionLine(instance: Instance): String {
    val version = instance.version.ifBlank { "未知版本" }
    val loader = instance.loader
    return if (loader.isBlank() || loader == "原版") version else "$version · $loader"
}

@Composable
private fun MenuButton(open: Boolean, onClick: () -> Unit) {
    val rotation by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = tween(
            animDuration(240, LauncherPrefs.animSpeed).coerceAtLeast(1),
            easing = BackOut2
        ),
        label = "chevron"
    )
    Box(
        Modifier
            .width(48.dp)
            .height(56.dp)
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
    Box(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f)) {
        SideNavItem(
            title = text,
            icon = icon,
            selected = false,
            height = 42.dp,
            iconTint = TclColors.Text,
            enabled = enabled,
            iconSize = 17.dp,
            onClick = onClick
        )
    }
}

@Composable
private fun CrashHintCard(
    instanceName: String,
    summary: String,
    modifier: Modifier,
    onDismiss: () -> Unit
) {
    val lang = top.tcraft.launcher.Lang
    Row(
        modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(TclColors.AccentDark.copy(alpha = 0.92f))
            .shadow(8.dp, RoundedCornerShape(10.dp))
            .clickNoRipple(onDismiss)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            TclText(lang.translate("上次游戏异常退出"), 14f, Color.White, FontWeight.SemiBold, lineHeight = 18f)
            Spacer(Modifier.height(3.dp))
            val detail = listOf(instanceName, summary).filter { it.isNotBlank() }.joinToString(" · ")
            if (detail.isNotBlank()) {
                TclText(detail, 11.5f, Color.White.copy(alpha = 0.9f), maxLines = 2, lineHeight = 15f)
            }
            Spacer(Modifier.height(4.dp))
            TclText(
                lang.translate("点击关闭；完整崩溃报告见 实例 → 诊断 → 崩溃分析。"),
                10f,
                Color.White.copy(alpha = 0.65f)
            )
        }
    }
}
