package top.tcraft.launcher.ui

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.BuildConfig
import top.tcraft.launcher.DownloadMonitor
import top.tcraft.launcher.GameLauncher
import top.tcraft.launcher.GamePaths
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.JreManager
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.NativeGameLauncher
import top.tcraft.launcher.R
import top.tcraft.launcher.RendererPolicy
import top.tcraft.launcher.StorageAccess
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclLoading
import top.tcraft.launcher.ui.components.TclPic
import top.tcraft.launcher.ui.components.TclProgress
import top.tcraft.launcher.ui.components.TclRadio
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.TclColors
import kotlin.math.roundToInt

private const val STEP_PERMISSION = 0
private const val STEP_RUNTIME = 1
private const val STEP_COUNT = 2

@Composable
fun FirstRunSetup(onFinished: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selected = InstanceStore.selected
    val recommendedMajor = remember(selected?.name, selected?.version) {
        selected?.let { GameLauncher.requiredJavaMajor(context, it) } ?: 21
    }
    val nativeSupported = remember { NativeGameLauncher.isSupported(context) }
    val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()

    var step by remember { mutableIntStateOf(STEP_PERMISSION) }
    var storageGranted by remember { mutableStateOf(StorageAccess.hasStorage(context)) }
    var notificationGranted by remember { mutableStateOf(StorageAccess.hasNotification(context)) }

    var javaMajor by remember { mutableIntStateOf(recommendedMajor) }
    var renderer by remember {
        mutableIntStateOf(
            LauncherPrefs.settingInt("LaunchAdvanceRenderer", RendererPolicy.MOBILE_GLUES)
                .takeIf { it in RendererPolicy.GLOBAL_OPTIONS }
                ?: RendererPolicy.MOBILE_GLUES
        )
    }
    var installingJava by remember { mutableIntStateOf(0) }
    var runtimeBusy by remember { mutableStateOf(false) }
    var runtimeStarted by remember { mutableStateOf(false) }
    var runtimeProgress by remember { mutableStateOf(0f) }
    var runtimeReady by remember { mutableStateOf(false) }
    var runtimeMessage by remember { mutableStateOf("") }
    var runtimeError by remember { mutableStateOf<String?>(null) }
    var preparedJava by remember { mutableIntStateOf(0) }
    var preparedRenderer by remember { mutableIntStateOf(-1) }

    val legacyStorage = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        storageGranted = StorageAccess.hasStorage(context)
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        notificationGranted = StorageAccess.hasNotification(context)
    }

    fun refreshPermissions(showFeedback: Boolean = false) {
        storageGranted = StorageAccess.hasStorage(context)
        notificationGranted = StorageAccess.hasNotification(context)
        if (showFeedback) {
            Toast.makeText(
                context,
                if (storageGranted) Lang.translate("权限状态已刷新") else Lang.translate("应用目录可直接使用；自定义目录需要所有文件访问"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) refreshPermissions()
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

    LaunchedEffect(step) {
        if (step == STEP_PERMISSION) {
            while (true) {
                delay(900)
                refreshPermissions()
            }
        }
    }

    fun prepareRuntime() {
        if (runtimeBusy) return
        if (runtimeReady && preparedJava == javaMajor && preparedRenderer == renderer) {
            onFinished()
            return
        }
        runtimeBusy = true
        runtimeStarted = true
        runtimeProgress = 0f
        runtimeReady = false
        runtimeError = null
        runtimeMessage = "正在检查原生运行库与 Java $javaMajor…"
        LauncherPrefs.setSetting("LaunchAdvanceRenderer", renderer)
        scope.launch {
            val problem = withContext(Dispatchers.IO) {
                NativeGameLauncher.prepareDetailed(context, javaMajor) { progress, value, _ ->
                    scope.launch {
                        runtimeMessage = progress
                        runtimeProgress = value.coerceIn(0f, 1f)
                    }
                }
            }
            runtimeBusy = false
            if (problem == null) {
                val javaPath = JreManager.javaPath(context, javaMajor)
                LauncherPrefs.setSetting("JavaDefaultPath", javaPath.absolutePath)
                runtimeMessage = "Java $javaMajor 与原生运行库已就绪"
                runtimeProgress = 1f
                preparedJava = javaMajor
                preparedRenderer = renderer
                runtimeReady = true
            } else {
                runtimeError = problem
                runtimeMessage = "环境检查未通过"
            }
        }
    }

    val overlayVisible = runtimeBusy || installingJava != 0
    BackHandler(enabled = overlayVisible) { }

    BoxWithConstraints(Modifier.fillMaxSize().background(TclColors.DialogBg)) {
        val compact = maxWidth < 600.dp
        Row(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (!compact) {
                SetupRail(step)
                Box(Modifier.width(1.dp).fillMaxHeight().background(TclColors.Line))
            }

            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (compact) 14.dp else 22.dp,
                            end = if (compact) 14.dp else 22.dp,
                            top = 16.dp,
                            bottom = 13.dp
                        ),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(Modifier.weight(1f)) {
                        TclText(
                            when (step) {
                                STEP_PERMISSION -> Lang.translate("访问权限")
                                else -> Lang.translate("运行环境")
                            },
                            19f,
                            TclColors.Text,
                            FontWeight.Bold,
                            lineHeight = 24f
                        )
                        Spacer(Modifier.height(2.dp))
                        TclText(
                            when (step) {
                                STEP_PERMISSION -> Lang.translate("确认 TCraft 能读写游戏目录")
                                else -> Lang.translate("检查设备架构、Java 与图形后端")
                            },
                            10.5f,
                            TclColors.TextTertiary,
                            lineHeight = 15f
                        )
                    }
                    TclText("${step + 1} / $STEP_COUNT", 10f, TclColors.TextTertiary, maxLines = 1)
                }
                DividerLine()

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        Modifier
                            .align(Alignment.TopCenter)
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(
                                start = if (compact) 14.dp else 22.dp,
                                end = if (compact) 14.dp else 22.dp,
                                top = 12.dp,
                                bottom = 18.dp
                            )
                    ) {
                        when (step) {
                            STEP_PERMISSION -> PermissionStep(
                                storageGranted = storageGranted,
                                notificationGranted = notificationGranted,
                                onStorage = ::requestStorage,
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
                                renderer = renderer,
                                installingJava = installingJava,
                                busy = runtimeBusy,
                                onSelectJava = {
                                    javaMajor = it
                                    runtimeReady = false
                                    runtimeError = null
                                },
                                onSelectRenderer = {
                                    renderer = it
                                    runtimeReady = false
                                    runtimeError = null
                                    LauncherPrefs.setSetting("LaunchAdvanceRenderer", it)
                                },
                                onInstallJava = { major ->
                                    if (installingJava == 0) {
                                        installingJava = major
                                        runtimeStarted = true
                                        runtimeProgress = 0f
                                        runtimeReady = false
                                        runtimeMessage = "正在准备 Java $major…"
                                        scope.launch {
                                            val ok = withContext(Dispatchers.IO) {
                                                JreManager.ensureDetailed(
                                                    context,
                                                    major,
                                                    onProgress = { progress, value ->
                                                        scope.launch {
                                                            runtimeMessage = progress
                                                            runtimeProgress = value.coerceIn(0f, 1f)
                                                        }
                                                    },
                                                    onDetail = { name, _, _ ->
                                                        scope.launch { runtimeMessage = "${Lang.translate("正在解压")} $name" }
                                                    }
                                                )
                                            }
                                            installingJava = 0
                                            runtimeMessage = if (ok) {
                                                "Java $major 已安装"
                                            } else {
                                                "Java $major 安装失败，请检查网络和存储空间"
                                            }
                                            if (ok) runtimeProgress = 1f
                                            if (ok && javaMajor == major) runtimeReady = false
                                        }
                                    }
                                }
                            )
                        }
                        if (runtimeStarted && runtimeMessage.isNotBlank() && step == STEP_RUNTIME && !overlayVisible) {
                            Spacer(Modifier.height(10.dp))
                            RuntimeProgressCard(
                                message = runtimeMessage,
                                progress = runtimeProgress,
                                active = false,
                                ready = runtimeReady,
                                failed = runtimeError != null
                            )
                        }
                        runtimeError?.let {
                            Spacer(Modifier.height(6.dp))
                            TclText(it, 10.5f, TclColors.RedDark, lineHeight = 15f)
                        }
                    }
                }

                DividerLine()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(TclColors.DialogBg)
                        .padding(horizontal = if (compact) 10.dp else 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (step == STEP_PERMISSION) {
                        TclButton(Lang.translate("刷新状态"), TclButtonType.Normal, Modifier.height(32.dp)) {
                            refreshPermissions(showFeedback = true)
                        }
                    } else {
                        TclButton(Lang.translate("上一步"), TclButtonType.Normal, Modifier.height(32.dp), enabled = !runtimeBusy) {
                            step = (step - 1).coerceAtLeast(STEP_PERMISSION)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    TclText("${step + 1} / $STEP_COUNT", 10f, TclColors.TextTertiary, maxLines = 1)
                    Spacer(Modifier.weight(1f))
                    TclButton(
                        Lang.translate("忽略"),
                        TclButtonType.Normal,
                        Modifier.height(32.dp),
                        enabled = !runtimeBusy
                    ) { onFinished() }
                    Spacer(Modifier.width(8.dp))
                    when (step) {
                        STEP_PERMISSION -> TclButton(
                            Lang.translate("下一步"),
                            TclButtonType.Normal,
                            Modifier.height(32.dp)
                        ) {
                            refreshPermissions()
                            step = STEP_RUNTIME
                        }
                        else -> {
                            val done = runtimeReady &&
                                preparedJava == javaMajor &&
                                preparedRenderer == renderer
                            TclButton(
                                if (runtimeBusy) Lang.translate("正在准备…") else if (done) Lang.translate("完成") else Lang.translate("下一步"),
                                TclButtonType.Normal,
                                Modifier.height(32.dp),
                                enabled = !runtimeBusy && installingJava == 0 && nativeSupported
                            ) {
                                prepareRuntime()
                            }
                        }
                    }
                }
            }
        }

        if (overlayVisible) {
            RuntimeProgressOverlay(runtimeMessage, runtimeProgress)
        }
    }
}

@Composable
private fun RuntimeProgressOverlay(message: String, progress: Float) {
    val interaction = remember { MutableInteractionSource() }
    var stats by remember { mutableStateOf(DownloadMonitor.snapshot()) }
    LaunchedEffect(Unit) {
        while (true) {
            stats = DownloadMonitor.snapshot()
            delay(400)
        }
    }
    val downloading = stats.active > 0 && stats.total > 0L
    val target = if (downloading) stats.percent else progress.coerceIn(0f, 1f)
    val shown by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(420, easing = LinearEasing),
        label = "runtimeProgress"
    )
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .clickable(interactionSource = interaction, indication = null) { },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .widthIn(max = 430.dp)
                .fillMaxWidth(0.88f)
                .clip(shape)
                .background(TclColors.cardBrush)
                .border(1.dp, TclColors.CardBorder, shape)
                .padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TclLoading(size = 44.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    TclText(
                        Lang.translate("正在准备运行环境"),
                        15f,
                        TclColors.Text,
                        FontWeight.Bold,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(3.dp))
                    TclText(
                        Lang.translate(message).ifBlank { Lang.translate("下载中") },
                        10.5f,
                        TclColors.TextSecondary,
                        maxLines = 2,
                        lineHeight = 15f
                    )
                }
                Spacer(Modifier.width(10.dp))
                TclText(
                    "${(shown * 100).roundToInt()}%",
                    24f,
                    TclColors.Accent,
                    FontWeight.Bold,
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(16.dp))
            TclProgress(shown, Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                RuntimeStat(
                    Lang.translate("速度"),
                    if (downloading && stats.speed > 0L) "${DownloadMonitor.formatBytes(stats.speed)}/s" else "—",
                    Modifier.weight(1f)
                )
                RuntimeStat(
                    Lang.translate("已下载"),
                    if (downloading) {
                        "${DownloadMonitor.formatBytes(stats.bytes)} / ${DownloadMonitor.formatBytes(stats.total)}"
                    } else {
                        "—"
                    },
                    Modifier.weight(1.5f)
                )
                RuntimeStat(
                    Lang.translate("线程"),
                    if (downloading) JreManager.activeConnections.coerceAtLeast(1).toString() else "—",
                    Modifier.weight(0.7f)
                )
            }
            Spacer(Modifier.height(14.dp))
            TclText(
                Lang.translate("安装完成前请勿退出应用。"),
                10f,
                TclColors.TextTertiary,
                lineHeight = 15f
            )
        }
    }
}

@Composable
private fun RuntimeStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        TclText(label, 9.5f, TclColors.TextTertiary, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        TclText(value, 11.5f, TclColors.Text, FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun SetupSection(title: String, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(shape)
            .background(TclColors.cardBrush)
            .border(1.dp, TclColors.CardBorder, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(TclColors.Accent)
            )
            Spacer(Modifier.width(8.dp))
            TclText(title, 12.5f, TclColors.Text, FontWeight.Bold, maxLines = 1)
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun SetupRail(step: Int) {
    Column(
        Modifier
            .width(152.dp)
            .fillMaxHeight()
            .padding(start = 16.dp, end = 14.dp, top = 16.dp, bottom = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TclPic(R.drawable.logo, 24.dp)
            Spacer(Modifier.width(8.dp))
            Column {
                TclText("TCraft", 14f, TclColors.Text, FontWeight.Bold, maxLines = 1)
                TclText(Lang.translate("初始设置"), 9.5f, TclColors.TextTertiary, maxLines = 1)
            }
        }
        Spacer(Modifier.height(24.dp))
        SetupRailItem(1, Lang.translate("访问权限"), step == STEP_PERMISSION)
        SetupRailItem(2, Lang.translate("运行环境"), step == STEP_RUNTIME)
        Spacer(Modifier.weight(1f))
        TclText("v${BuildConfig.VERSION_NAME}", 9f, TclColors.TextFaint, maxLines = 1)
    }
}

@Composable
private fun SetupRailItem(index: Int, title: String, active: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(2.dp)
                .height(26.dp)
                .background(if (active) TclColors.Accent else Color.Transparent)
        )
        Spacer(Modifier.width(10.dp))
        Column {
            TclText(
                "0$index",
                8.5f,
                if (active) TclColors.Accent else TclColors.TextFaint,
                maxLines = 1
            )
            TclText(
                title,
                12.5f,
                if (active) TclColors.Text else TclColors.TextSecondary,
                if (active) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PermissionStep(
    storageGranted: Boolean,
    notificationGranted: Boolean,
    onStorage: () -> Unit,
    onNotification: () -> Unit
) {
    SetupSection(Lang.translate("访问权限")) {
        TclText(
            Lang.translate("授权后，新实例会写入共享目录；未授权则退回应用私有目录，之后可在设置中更改。"),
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
            status = if (storageGranted) Lang.translate("已授权") else Lang.translate("未授权"),
            statusColor = if (storageGranted) TclColors.Green else TclColors.RedDark,
            action = {
                TclButton(
                    if (storageGranted) Lang.translate("重新授权") else Lang.translate("去授权"),
                    TclButtonType.Normal,
                    Modifier.height(28.dp)
                ) { onStorage() }
            }
        )
        DividerLine()
        EnvRow(
            icon = TclIcons.circle_help,
            title = Lang.translate("通知权限"),
            summary = Lang.translate("后台下载、安装完成提醒"),
            status = if (notificationGranted) Lang.translate("已授权") else Lang.translate("可选"),
            statusColor = if (notificationGranted) TclColors.Green else TclColors.TextTertiary,
            action = {
                TclButton(Lang.translate("去授权"), TclButtonType.Normal, Modifier.height(28.dp)) { onNotification() }
            }
        )
        Spacer(Modifier.height(6.dp))
        TclText(
            Lang.translate("授权后返回本页会自动刷新；如果系统没有跳转，请到系统设置 → 应用 → TCraft → 权限中手动开启。"),
            10f,
            TclColors.TextTertiary,
            lineHeight = 15f
        )
    }
}

@Composable
private fun RuntimeProgressCard(
    message: String,
    progress: Float,
    active: Boolean,
    ready: Boolean,
    failed: Boolean
) {
    val accent = when {
        failed -> TclColors.Red
        ready -> TclColors.Green
        else -> TclColors.Accent
    }
    SetupSection(Lang.translate("环境准备进度")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TclText(
                    Lang.translate(message).ifBlank { Lang.translate("准备中") },
                    12f,
                    TclColors.Text,
                    maxLines = 2,
                    lineHeight = 17f
                )
                TclText(
                    when {
                        failed -> Lang.translate("安装失败，请查看下方错误")
                        ready -> Lang.translate("已准备完成")
                        active -> Lang.translate("正在解压并安装，请稍候")
                        progress >= 0.999f -> Lang.translate("已完成")
                        else -> Lang.translate("等待继续")
                    },
                    10f,
                    if (failed) TclColors.RedDark else TclColors.TextTertiary,
                    lineHeight = 14f
                )
            }
            Spacer(Modifier.width(12.dp))
            TclText(
                "${(progress.coerceIn(0f, 1f) * 100).roundToInt()} %",
                14f,
                accent,
                FontWeight.Bold,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(8.dp))
        TclProgress(progress, Modifier.fillMaxWidth())
    }
}

@Composable
private fun RuntimeStep(
    abi: String,
    nativeSupported: Boolean,
    javaMajor: Int,
    renderer: Int,
    installingJava: Int,
    busy: Boolean,
    onSelectJava: (Int) -> Unit,
    onSelectRenderer: (Int) -> Unit,
    onInstallJava: (Int) -> Unit
) {
    val context = LocalContext.current
    SetupSection(Lang.translate("运行环境")) {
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
            TclText(Lang.translate("当前设备无法启动游戏，请安装 arm64-v8a 版本。"), 10.5f, TclColors.RedDark)
        }
    }
    Spacer(Modifier.height(10.dp))
    SetupSection(Lang.translate("Java 运行时")) {
        TclText(
            Lang.translate("新实例默认使用 Java $javaMajor，游戏要求的版本不同时会自动切换。"),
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
                    when {
                        installingJava == major -> Lang.translate("安装中…")
                        installed -> Lang.translate("重装")
                        else -> Lang.translate("安装")
                    },
                    TclButtonType.Normal,
                    Modifier.height(26.dp),
                    enabled = installingJava == 0 && !busy && supported
                ) { onInstallJava(major) }
            }
            if (index != majors.lastIndex) DividerLine()
        }
    }
    Spacer(Modifier.height(10.dp))
    SetupSection(Lang.translate("图形后端")) {
        RendererPolicy.GLOBAL_OPTIONS.forEach { option ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 34.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TclRadio(renderer == option, RendererPolicy.globalLabel(option)) { onSelectRenderer(option) }
            }
        }
        TclText(
            Lang.translate("MobileGlues 适用于 1.17 及以上；低版本会自动回退 GL4ES。"),
            10f,
            TclColors.TextTertiary,
            lineHeight = 15f
        )
    }
    Spacer(Modifier.height(8.dp))
    TclText(
        Lang.translate("忽略后仍可进入主界面，之后在「设置 → 运行环境」继续配置。"),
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
        Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclIcon(icon, 16.dp, TclColors.TextSecondary)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            TclText(title, 12.5f, TclColors.Text, maxLines = 1)
            if (summary.isNotBlank()) {
                TclText(summary, 9.5f, TclColors.TextTertiary, maxLines = 2, lineHeight = 13f)
            }
        }
        Spacer(Modifier.width(6.dp))
        TclText(status, 10f, statusColor, maxLines = 1)
        if (action != null) {
            Spacer(Modifier.width(7.dp))
            action()
        }
    }
}
