package top.tcraft.launcher.ui

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.delay
import top.tcraft.launcher.BatteryOptimization
import top.tcraft.launcher.GameLauncher
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.JreManager
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.NativeGameLauncher
import top.tcraft.launcher.R
import top.tcraft.launcher.RendererPolicy
import top.tcraft.launcher.StorageAccess
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.PageHeader
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclLoading
import top.tcraft.launcher.ui.components.TclPic
import top.tcraft.launcher.ui.components.TclRadio
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration

private const val STEP_WELCOME = 0
private const val STEP_PERMISSION = 1
private const val STEP_RUNTIME = 2
private const val STEP_COUNT = 3

@Composable
@Suppress("DEPRECATION") // LocalLifecycleOwner keeps working with the current Compose BOM.
fun FirstRunSetup(
    onFinished: () -> Unit,
    onLanguage: () -> Unit = {},
    onOpenUrl: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val recommendedMajor = remember {
        InstanceStore.selected?.let { GameLauncher.requiredJavaMajor(context, it) } ?: 21
    }
    // Read the reveal timeline only in the draw phase.
    val speed = LauncherPrefs.animSpeed
    val reveal = remember { Animatable(if (speed <= 0) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (speed <= 0) {
            reveal.snapTo(1f)
            return@LaunchedEffect
        }
        reveal.animateTo(1f, tween(animDuration(900, speed), easing = LinearEasing))
    }
    val nativeSupported = remember { NativeGameLauncher.isSupported(context) }
    val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()

    var step by remember { mutableIntStateOf(STEP_WELCOME) }
    val permissions = remember {
        PermissionState(
            StorageAccess.hasStorage(context),
            StorageAccess.hasNotification(context),
            BatteryOptimization.ignored(context)
        )
    }

    var javaMajor by remember { mutableIntStateOf(recommendedMajor) }

    // The last step hands Java installation to the task system, then returns
    // home; nothing blocking runs on this page, so nothing needs cancelling.
    fun finishSetup() {
        LauncherPrefs.setSetting("LaunchAdvanceRenderer", RendererPolicy.MOBILE_GLUES)
        onFinished()
    }

    fun startJavaTask(major: Int): Boolean {
        if (!JreManager.archSupported(major)) return false
        return InstallManager.startJava(context, major)
    }

    val legacyStorage = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissions.storage = StorageAccess.hasStorage(context)
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissions.notification = StorageAccess.hasNotification(context)
    }

    fun refreshPermissions(showFeedback: Boolean = false) {
        val storage = StorageAccess.hasStorage(context)
        val notification = StorageAccess.hasNotification(context)
        val battery = BatteryOptimization.ignored(context)
        // Poll must not recompose when values are unchanged.
        if (permissions.storage != storage) permissions.storage = storage
        if (permissions.notification != notification) permissions.notification = notification
        if (permissions.battery != battery) permissions.battery = battery
        if (showFeedback) {
            Toast.makeText(
                context,
                if (permissions.storage) Lang.translate("权限状态已刷新") else Lang.translate("应用目录可直接使用；自定义目录需要所有文件访问"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var setupForeground by remember { mutableStateOf(true) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> setupForeground = true
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> setupForeground = false
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> refreshPermissions()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestStorage() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            StorageAccess.openAllFilesSettings(context)
        } else {
            legacyStorage.launch(StorageAccess.legacyPermissions())
        }
    }

    LaunchedEffect(step, setupForeground) {
        if (step == STEP_PERMISSION && setupForeground) {
            while (true) {
                delay(900)
                refreshPermissions()
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < 600.dp
        val edge = if (narrow) 14.dp else 28.dp
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxSize()) {
                SetupTopBar(step, onLanguage)

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        Modifier
                            .align(Alignment.TopCenter)
                            .widthIn(max = 820.dp)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(
                                start = edge,
                                end = edge,
                                top = if (narrow) 16.dp else 22.dp,
                                bottom = 26.dp
                            )
                    ) {
                        StepTransition(step) {
                            if (step != STEP_WELCOME) {
                                PageHeader(
                                    when (step) {
                                        STEP_PERMISSION -> "访问权限"
                                        else -> "运行环境"
                                    },
                                    when (step) {
                                        STEP_PERMISSION -> "确认 TCraft 能读写游戏目录"
                                        else -> "检查设备架构与 Java 运行时"
                                    }
                                )
                            }
                            when (step) {
                                STEP_WELCOME -> WelcomeStep(reveal, onOpenUrl)
                                STEP_PERMISSION -> PermissionStep(
                                    permissions = permissions,
                                    onStorage = ::requestStorage,
                                    onBattery = { BatteryOptimization.request(context) },
                                    onNotification = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            StorageAccess.openNotificationSettings(context)
                                        }
                                    }
                                )
                                STEP_RUNTIME -> RuntimeStep(
                                    abi = abi,
                                    nativeSupported = nativeSupported,
                                    javaMajor = javaMajor,
                                    onSelectJava = { javaMajor = it },
                                    onInstallJava = { major ->
                                        javaMajor = major
                                        startJavaTask(major)
                                        finishSetup()
                                    }
                                )
                            }
                        }
                    }
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = edge, end = edge, top = 10.dp, bottom = 14.dp)
                ) {
                    val barShape = RoundedCornerShape(18.dp)
                    val barDensity = LocalDensity.current.density
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val p = if (step == STEP_WELCOME) {
                                    ((reveal.value - 0.30f) / 0.35f).coerceIn(0f, 1f)
                                } else 1f
                                alpha = p
                                translationY = 18f * barDensity * (1f - p)
                            }
                            .shadow(
                                16.dp,
                                barShape,
                                ambientColor = Color.Black.copy(alpha = 0.28f),
                                spotColor = Color.Black.copy(alpha = 0.28f)
                            )
                            .clip(barShape)
                            .background(TclColors.cardBg.copy(alpha = 0.55f))
                            .border(1.dp, TclColors.CardBorder, barShape)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (step) {
                            STEP_WELCOME -> {
                                Spacer(Modifier.weight(1f))
                                TclButton("开始配置", TclButtonType.Theme) { step = STEP_PERMISSION }
                            }
                            else -> {
                                if (step == STEP_PERMISSION) {
                                    TclButton("刷新状态", TclButtonType.Normal) {
                                        refreshPermissions(showFeedback = true)
                                    }
                                } else {
                                    TclButton("上一步", TclButtonType.Normal) {
                                        step = (step - 1).coerceAtLeast(STEP_PERMISSION)
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                TclButton("忽略", TclButtonType.Normal) { finishSetup() }
                                Spacer(Modifier.width(10.dp))
                                when (step) {
                                    STEP_PERMISSION -> TclButton("下一步",
                                        TclButtonType.Theme
                                    ) {
                                        refreshPermissions()
                                        step = STEP_RUNTIME
                                    }
                                    else -> TclButton(
                                        "继续",
                                        TclButtonType.Theme,
                                        enabled = nativeSupported
                                    ) {
                                        if (!JreManager.installed(context, javaMajor)) {
                                            startJavaTask(javaMajor)
                                        }
                                        finishSetup()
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

@Composable
private fun SetupTopBar(step: Int, onLanguage: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(TclColors.titleBrush)
            .statusBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(LauncherPrefs.titleBarHeight.dp)
                .padding(start = 19.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TclPic(R.drawable.logo, 26.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                TclText("TCL", 17f, Color.White, FontWeight.Bold, lineHeight = 20f, maxLines = 1)
            }
            TclIconButton(TclIcons.languages, 26.dp, 15.dp, Color.White, onClick = onLanguage)
            Spacer(Modifier.width(10.dp))
            TclText(
                "${step + 1} / $STEP_COUNT",
                10.5f,
                Color.White.copy(alpha = 0.86f),
                maxLines = 1
            )
        }
    }
}

@Stable
private class PermissionState(
    storage: Boolean,
    notification: Boolean,
    battery: Boolean
) {
    var storage by mutableStateOf(storage)
    var notification by mutableStateOf(notification)
    var battery by mutableStateOf(battery)
}

private typealias Reveal = Animatable<Float, AnimationVector1D>

private fun Float.easeOut(): Float = FluentOut3.transform(this)

@Composable
private fun WelcomeStep(reveal: Reveal, onOpenUrl: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = if (LocalConfiguration.current.screenWidthDp > 600) 34.dp else 22.dp, bottom = 24.dp)
    ) {
        RevealHeadline(reveal)
        Spacer(Modifier.height(14.dp))
        RevealLine(reveal, 0.30f, 0.62f, "配置一些必要选项，然后就可以开始使用。", 14f, Color.White.copy(alpha = 0.80f))
        Spacer(Modifier.height(8.dp))
        RevealLine(reveal, 0.44f, 0.76f, "继续表示你已阅读并同意以下文档", 11f, Color.White.copy(alpha = 0.55f))
        Spacer(Modifier.height(8.dp))
        RevealLegalLinks(reveal, onOpenUrl)
    }
}

@Composable
private fun RevealHeadline(reveal: Reveal) {
    val density = LocalDensity.current.density
    val text = "Welcome"
    val stagger = 0.07f
    val span = 0.42f
    Column {
        Row {
            text.forEachIndexed { index, ch ->
                Box(Modifier.graphicsLayer {
                    val p = ((reveal.value - index * stagger) / span).coerceIn(0f, 1f)
                    val eased = p.easeOut()
                    alpha = eased
                    translationY = -26f * density * (1f - eased)
                }) {
                    TclText(ch.toString(), 48f, Color.White, FontWeight.Bold, lineHeight = 56f)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .width(56.dp)
                .height(2.dp)
                .graphicsLayer {
                    val p = ((reveal.value - 0.36f) / 0.34f).coerceIn(0f, 1f)
                    alpha = p
                    scaleX = p.easeOut()
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .background(TclColors.Accent)
        )
    }
}

@Composable
private fun RevealLine(
    reveal: Reveal,
    start: Float,
    end: Float,
    text: String,
    size: Float,
    color: Color
) {
    val density = LocalDensity.current.density
    Box(Modifier.graphicsLayer {
        val p = ((reveal.value - start) / (end - start)).coerceIn(0f, 1f)
        val eased = p.easeOut()
        alpha = eased
        translationY = 16f * density * (1f - eased)
    }) {
        TclText(text, size, color, lineHeight = size * 1.5f)
    }
}

@Composable
private fun RevealLegalLinks(reveal: Reveal, onOpenUrl: (String) -> Unit) {
    val density = LocalDensity.current.density
    Row(
        Modifier.graphicsLayer {
            val p = ((reveal.value - 0.56f) / 0.34f).coerceIn(0f, 1f)
            val eased = p.easeOut()
            alpha = eased
            translationY = 12f * density * (1f - eased)
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        LegalText("用户协议") { onOpenUrl(LauncherPrefs.TERMS_URL) }
        Spacer(Modifier.width(10.dp))
        TclText("·", 12f, Color.White.copy(alpha = 0.45f))
        Spacer(Modifier.width(10.dp))
        LegalText("隐私政策") { onOpenUrl(LauncherPrefs.PRIVACY_URL) }
    }
}

@Composable
private fun LegalText(text: String, onClick: () -> Unit) {
    TclText(
        text,
        12f,
        Color.White.copy(alpha = 0.92f),
        FontWeight.Medium,
        modifier = Modifier.clickNoRipple(onClick),
        maxLines = 1,
        decoration = androidx.compose.ui.text.style.TextDecoration.Underline
    )
}

@Composable
private fun StepTransition(step: Int, content: @Composable ColumnScope.() -> Unit) {
    val speed = LauncherPrefs.animSpeed
    val progress = remember { Animatable(1f) }
    val lastStep = remember { intArrayOf(step) }
    val direction = remember { intArrayOf(1) }
    LaunchedEffect(step) {
        if (step == lastStep[0]) return@LaunchedEffect
        direction[0] = if (step > lastStep[0]) 1 else -1
        lastStep[0] = step
        if (speed <= 0) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(1f, tween(animDuration(280, speed), easing = FluentOut3))
    }
    val density = LocalDensity.current.density
    val pickaxeActive by remember { derivedStateOf { progress.value < 0.999f } }
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.graphicsLayer {
            val p = progress.value
            alpha = p
            translationX = direction[0] * 28f * density * (1f - p)
            translationY = 14f * density * (1f - p)
        }, content = content)
        TclLoading(
            size = 26.dp,
            active = pickaxeActive,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 4.dp, end = 4.dp)
                .graphicsLayer { alpha = 1f - progress.value }
        )
    }
}

@Composable
private fun SetupSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    GlassCard(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        title = title,
        content = content
    )
}

@Composable
private fun PermissionStep(
    permissions: PermissionState,
    onStorage: () -> Unit,
    onNotification: () -> Unit,
    onBattery: () -> Unit
) {
    SetupSection(Lang.translate("存储与后台")) {
        TclText("授权后，新实例会写入共享目录；未授权则退回应用私有目录，之后可在设置中更改。",
            11f,
            TclColors.TextSecondary,
            lineHeight = 16f
        )
        Spacer(Modifier.height(4.dp))
        EnvRow(
            icon = TclIcons.key_round,
            title = Lang.translate("所有文件访问"),
            summary = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Lang.translate("读写共享游戏目录时需要")
            } else {
                Lang.translate("读取与写入游戏目录")
            },
            status = if (permissions.storage) Lang.translate("已授权") else Lang.translate("未授权"),
            statusColor = if (permissions.storage) TclColors.Green else TclColors.RedDark,
            action = {
                TclButton(
                    if (permissions.storage) Lang.translate("重新授权") else Lang.translate("去授权"),
                    TclButtonType.Normal,
                    Modifier.height(28.dp)
                ) { onStorage() }
            }
        )
        DividerLine()
        EnvRow(
            icon = TclIcons.cloud_download,
            title = Lang.translate("通知权限"),
            summary = Lang.translate("下载与安装任务会在通知栏常驻，避免后台被系统回收"),
            status = if (permissions.notification) Lang.translate("已授权") else Lang.translate("未授权"),
            statusColor = if (permissions.notification) TclColors.Green else TclColors.RedDark,
            action = {
                TclButton("去授权", TclButtonType.Normal, Modifier.height(28.dp)) { onNotification() }
            }
        )
        DividerLine()
        EnvRow(
            icon = TclIcons.smartphone,
            title = Lang.translate("忽略电池优化"),
            summary = Lang.translate("允许启动器在后台继续完成下载与安装"),
            status = if (permissions.battery) Lang.translate("已允许") else Lang.translate("未允许"),
            statusColor = if (permissions.battery) TclColors.Green else TclColors.RedDark,
            action = {
                TclButton(
                    if (permissions.battery) Lang.translate("查看") else Lang.translate("去允许"),
                    TclButtonType.Normal,
                    Modifier.height(28.dp)
                ) { onBattery() }
            }
        )
        Spacer(Modifier.height(6.dp))
        TclText("授权后返回本页会自动刷新；常驻通知可在「设置 → 系统 → 下载」中关闭。",
            11f,
            TclColors.TextTertiary,
            lineHeight = 16f
        )
    }
}

@Composable
private fun RuntimeStep(
    abi: String,
    nativeSupported: Boolean,
    javaMajor: Int,
    onSelectJava: (Int) -> Unit,
    onInstallJava: (Int) -> Unit
) {
    val context = LocalContext.current
    SetupSection(Lang.translate("设备与原生库")) {
        EnvRow(
            icon = TclIcons.cpu,
            title = Lang.translate("设备架构"),
            summary = "$abi · ${Lang.translate("游戏进程架构")}",
            status = if (nativeSupported) Lang.translate("支持") else Lang.translate("不支持"),
            statusColor = if (nativeSupported) TclColors.Green else TclColors.RedDark
        )
        DividerLine()
        EnvRow(
            icon = TclIcons.layers,
            title = Lang.translate("原生桥 libfcl"),
            summary = if (nativeSupported) Lang.translate("已随安装包提供") else Lang.translate("当前安装包缺少对应架构"),
            status = if (nativeSupported) Lang.translate("就绪") else Lang.translate("缺失"),
            statusColor = if (nativeSupported) TclColors.Green else TclColors.RedDark
        )
        if (!nativeSupported) {
            Spacer(Modifier.height(6.dp))
            TclText("当前设备无法启动游戏，请安装 arm64-v8a 版本。", 10.5f, TclColors.RedDark)
        }
    }
    Spacer(Modifier.height(10.dp))
    SetupSection(Lang.translate("Java 运行时")) {
        TclText("新实例默认使用 Java $javaMajor，游戏要求的版本不同时会自动切换。",
            10.5f,
            TclColors.TextTertiary,
            lineHeight = 15f
        )
        Spacer(Modifier.height(2.dp))
        val majors = listOf(8, 17, 21, 25)
        majors.forEachIndexed { index, major ->
            val installed = JreManager.installed(context, major)
            val supported = JreManager.archSupported(major)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TclRadio(javaMajor == major, "Java $major", enabled = supported) { onSelectJava(major) }
                Spacer(Modifier.weight(1f))
                TclText(
                    when {
                        !supported -> "$abi · ${Lang.translate("不支持")}"
                        installed -> Lang.translate("已安装")
                        else -> "约 ${JreManager.downloadMb(major)} MB"
                    },
                    10f,
                    when {
                        !supported -> TclColors.TextFaint
                        installed -> TclColors.Green
                        else -> TclColors.TextTertiary
                    }
                )
                Spacer(Modifier.width(6.dp))
                TclButton(
                    if (installed) Lang.translate("重装") else Lang.translate("安装"),
                    TclButtonType.Normal,
                    Modifier.height(26.dp),
                    enabled = supported
                ) { onInstallJava(major) }
            }
            if (index != majors.lastIndex) DividerLine()
        }
    }
    Spacer(Modifier.height(8.dp))
    TclText("点「继续」立刻回到首页，Java 会在任务悬浮球中后台下载，可随时取消。",
        10f,
        TclColors.TextTertiary,
        lineHeight = 15f
    )
}

@Composable
private fun EnvRow(
    icon: Int,
    title: String,
    summary: String,
    status: String,
    statusColor: Color,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclIcon(icon, 18.dp, TclColors.TextSecondary)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            TclText(title, 13f, TclColors.Text, maxLines = 1)
            if (summary.isNotBlank()) {
                TclText(summary, 11f, TclColors.TextTertiary, maxLines = 2, lineHeight = 15f)
            }
        }
        Spacer(Modifier.width(6.dp))
        TclText(status, 11f, statusColor, maxLines = 1)
        if (action != null) {
            Spacer(Modifier.width(7.dp))
            action()
        }
    }
}
