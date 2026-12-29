package top.tcraft.launcher.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import top.tcraft.launcher.AccountStore
import top.tcraft.launcher.GameLauncher
import top.tcraft.launcher.InstanceConfig
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.InstallManager
import top.tcraft.launcher.JreManager
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.LauncherPerformance
import top.tcraft.launcher.NativeGameLauncher
import top.tcraft.launcher.PortablePlugins
import top.tcraft.launcher.R
import top.tcraft.launcher.SetupSearchIndex
import top.tcraft.launcher.model.Instance
import top.tcraft.launcher.ui.components.AccountBadge
import top.tcraft.launcher.ui.components.DialogButtons
import top.tcraft.launcher.ui.components.DialogTitle
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.ImportPanelHost
import top.tcraft.launcher.ui.components.LanguageMenuOverlay
import top.tcraft.launcher.ui.components.LocalPageEnterEnabled
import top.tcraft.launcher.ui.components.LocalSidebarCover
import top.tcraft.launcher.ui.components.LocalSidebarCoverSlot
import top.tcraft.launcher.ui.components.SidebarCoverState
import top.tcraft.launcher.ui.components.LocalSidebarOnRight
import top.tcraft.launcher.ui.components.SearchField
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclIcon
import top.tcraft.launcher.ui.components.TclDialogOverlay
import top.tcraft.launcher.ui.components.TclIconButton
import top.tcraft.launcher.ui.components.TclPic
import top.tcraft.launcher.ui.components.rememberTclDialogAnim
import top.tcraft.launcher.ui.components.tclDialogTransform
import top.tcraft.launcher.ui.components.TclRadio
import top.tcraft.launcher.ui.components.TaskOrb
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.components.TitleTab
import top.tcraft.launcher.ui.components.clickNoRipple
import top.tcraft.launcher.ui.components.sidebarSurfaceColor
import top.tcraft.launcher.ui.pages.AccountPage
import top.tcraft.launcher.ui.pages.AddAccountDialog
import top.tcraft.launcher.ui.pages.ConfirmDialog
import top.tcraft.launcher.ui.pages.DontClickEffectHost
import top.tcraft.launcher.ui.pages.DownloadPage
import top.tcraft.launcher.ui.pages.ResourceDetailPage
import top.tcraft.launcher.ui.pages.GlueSettingsDialog
import top.tcraft.launcher.ui.pages.HomePage
import top.tcraft.launcher.ui.pages.InputDialog
import top.tcraft.launcher.ui.pages.InstanceDetailPage
import top.tcraft.launcher.ui.pages.InstancePage
import top.tcraft.launcher.ui.pages.LinkPage
import top.tcraft.launcher.ui.pages.MsLoginInfoDialog
import top.tcraft.launcher.ui.pages.NideLoginDialog
import top.tcraft.launcher.ui.pages.OfflineLoginDialog
import top.tcraft.launcher.ui.pages.OtherPage
import top.tcraft.launcher.ui.pages.runPluginCommand
import top.tcraft.launcher.ui.pages.SettingsPage
import top.tcraft.launcher.ui.pages.TaskCenter
import top.tcraft.launcher.ui.pages.YggdrasilLoginDialog
import androidx.compose.ui.layout.onGloballyPositioned
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.FluentIn2
import top.tcraft.launcher.ui.theme.FluentIn3
import top.tcraft.launcher.ui.theme.FluentOut5
import top.tcraft.launcher.ui.theme.BackOut2
import top.tcraft.launcher.ui.theme.BackOut15
import top.tcraft.launcher.ui.theme.EaseOutBackWeak
import top.tcraft.launcher.ui.theme.animDuration
import top.tcraft.launcher.ui.components.LocalPageMotion
import top.tcraft.launcher.ui.components.PageMotionState
import top.tcraft.launcher.ui.components.runPageTransition
import top.tcraft.launcher.ui.components.pageTransitionInputBlock
import top.tcraft.launcher.ui.components.LocalInsidePageBlock
import top.tcraft.launcher.ui.components.LocalCascadeCounter
import top.tcraft.launcher.ui.components.CascadeCounter
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

private val mainTabs = listOf(
    Triple("launch", "启动", TclIcons.play),
    Triple("instance", "实例", TclIcons.box),
    Triple("download", "下载", TclIcons.download),
    Triple("link", "联机", TclIcons.globe),
    Triple("other", "更多", TclIcons.grid_2x2)
)

private fun mainTabHidden(key: String): Boolean {
    val hideKey = when (key) {
        "launch" -> "UiHiddenLaunch"
        "instance" -> "UiHiddenInstance"
        "download" -> "UiHiddenDownload"
        "link" -> "UiHiddenLink"
        "other" -> "UiHiddenOther"
        else -> null
    } ?: return false
    return LauncherPrefs.settingBool(hideKey, false)
}

private fun visibleMainTabs(): List<Triple<String, String, Int>> =
    mainTabs.filter { !mainTabHidden(it.first) }.ifEmpty { mainTabs }

private fun navHighlight(route: String): String = when (route) {
    "instance", "instanceDetail", "versions" -> "instance"
    "resourceDetail" -> "download"
    "settings" -> "launch"
    "tasks" -> ""
    else -> route
}

private val EaseOutCss = CubicBezierEasing(0f, 0f, 0.58f, 1f)

internal object LaunchUiState {
    val busy = mutableStateOf(false)
    val progress = mutableStateOf("")

    fun begin() {
        progress.value = "正在准备…"
        busy.value = true
    }

    fun update(text: String) {
        val clean = text.trim()
        if (clean.isNotEmpty()) progress.value = clean
    }

    fun finish() {
        busy.value = false
        progress.value = ""
    }
}

@Stable
private class LauncherAppState(val ui: UiController, val context: Context) {
    val route = mutableStateOf("launch")
    val lastMain = mutableStateOf("launch")
    val instanceSection = mutableStateOf("overview")
    val settingsSection = mutableStateOf("launch")
    val otherSection = mutableStateOf("about")
    val downloadDrill = mutableStateOf("")
    val downloadDrillBack = mutableStateOf<(() -> Unit)?>(null)
    val pendingResource = mutableStateOf<top.tcraft.launcher.ResourceInfo?>(null)
    val resourceReloadTick = mutableIntStateOf(0)
    val downloadCategory = mutableStateOf(
        LauncherPrefs.settingString("DownloadCategory", "原版游戏").let {
            if (it == "原版游戏" || it in top.tcraft.launcher.model.ResourceCatalog.categories) it else "原版游戏"
        }
    )

    fun openMain(key: String) {
        route.value = key
        lastMain.value = key
    }

    fun openTasks() {
        if (route.value in listOf("launch", "instance", "download", "link", "other")) {
            lastMain.value = route.value
        }
        route.value = "tasks"
    }

    fun setDownloadCategory(value: String) {
        downloadCategory.value = value
        LauncherPrefs.setSetting("DownloadCategory", value)
    }

    fun openResource(info: top.tcraft.launcher.ResourceInfo) {
        if (route.value == "download") lastMain.value = "download"
        pendingResource.value = info
        resourceReloadTick.value += 1
        route.value = "resourceDetail"
    }

    fun launchSelectedGame() {
        if (LaunchUiState.busy.value || GameLauncher.isLaunching ||
            top.tcraft.launcher.GameRunState.isRunning(context)) return
        LaunchUiState.begin()
        val done = { LaunchUiState.finish() }
        val instance = InstanceStore.selected
        if (instance == null) {
            done()
            openMain("download")
            return
        }
        val major = GameLauncher.requiredJavaMajor(context, instance)
        val manual = InstanceConfig.javaPath(instance.name).ifBlank {
            LauncherPrefs.settingString("LaunchJavaPath")
        }
        val javaReady =
            (manual.isNotBlank() && JreManager.isComplete(java.io.File(manual))) ||
                JreManager.runtimePresent(context, major)
        if (!NativeGameLauncher.isSupported(context)) {
            ui.show(
                TclDialog.Info(
                    "无法启动游戏",
                    "当前安装包缺少这台设备需要的运行库，请安装 arm64-v8a 版本。"
                )
            )
            done()
        } else if (!javaReady) {
            val task = InstallManager.javaTask(major)
            val message = if (task != null) {
                "Java $major 正在下载（${(task.progress * 100).toInt()}%），完成后才能启动游戏。请到「设置 → 运行环境」查看进度。"
            } else {
                "Java $major 还没有配置。请先到「设置 → 运行环境」安装 Java 和运行库，再启动游戏。"
            }
            ui.show(
                TclDialog.Confirm(
                    "运行环境未配置",
                    message,
                    confirmText = "前往配置",
                    danger = false,
                    onConfirm = {
                        lastMain.value = "launch"
                        settingsSection.value = "runtime"
                        route.value = "settings"
                    }
                )
            )
            done()
        } else {
            GameLauncher.launch(
                context,
                instance,
                onProgress = { text -> LaunchUiState.update(text) },
                onResult = { error, _ ->
                    done()
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        if (error != null) ui.show(TclDialog.Info("无法启动游戏", error))
                    }
                }
            )
        }
    }
}

private val LocalLauncherAppState = staticCompositionLocalOf<LauncherAppState> { error("no app state") }

@Stable
private class PageCallbacks(private val state: LauncherAppState) {
    private val ui get() = state.ui
    val showDialog: (TclDialog) -> Unit = { ui.show(it) }
    val onToast: (String, String) -> Unit = { a, b -> ui.toast(a, b) }
    val onSelectInstance: (Instance) -> Unit = { InstanceStore.select(it) }
    val onOpenDownload: () -> Unit = { state.openMain("download") }
    val onVersionChosen: () -> Unit = { state.openMain("launch") }
    val onOpenDetail: (Instance) -> Unit = {
        InstanceStore.select(it)
        state.instanceSection.value = "overview"
        state.route.value = "instanceDetail"
    }
    val onOpenInstanceSettings: (Instance) -> Unit = {
        InstanceStore.select(it)
        state.instanceSection.value = "settings"
        state.route.value = "instanceDetail"
    }
    val onOpenExport: (Instance) -> Unit = {
        InstanceStore.select(it)
        state.instanceSection.value = "export"
        state.route.value = "instanceDetail"
    }
    val onCategory: (String) -> Unit = { state.setDownloadCategory(it) }
    val onDrill: (String, (() -> Unit)?) -> Unit = { title, backAction ->
        state.downloadDrill.value = title
        state.downloadDrillBack.value = backAction
    }
    val onOpenResource: (top.tcraft.launcher.ResourceInfo) -> Unit = { state.openResource(it) }
    val onOtherSection: (String) -> Unit = { state.otherSection.value = it }
    val onOtherSettings: () -> Unit = {
        state.lastMain.value = "other"
        state.route.value = "settings"
    }
    val onOtherAccount: () -> Unit = {
        state.lastMain.value = "other"
        state.route.value = "account"
    }
    val onDetailSection: (String) -> Unit = { state.instanceSection.value = it }
    val onDetailBack: () -> Unit = { state.route.value = "instance" }
    val onDetailDownload: () -> Unit = {
        state.lastMain.value = "launch"
        state.route.value = "download"
    }
    val onDetailCategory: (String) -> Unit = {
        state.setDownloadCategory(it)
        state.lastMain.value = "launch"
        state.route.value = "download"
    }
    val onSettingsSection: (String) -> Unit = { state.settingsSection.value = it }
    val onSettingsBack: () -> Unit = { state.route.value = state.lastMain.value }
    val onSettingsInstance: () -> Unit = {
        if (InstanceStore.selected != null) {
            state.instanceSection.value = "settings"
            state.route.value = "instanceDetail"
        } else {
            ui.toast("没有可用的实例", "请先下载游戏")
        }
    }
    val onLaunch: () -> Unit = { state.launchSelectedGame() }
    val onOpenEngine: () -> Unit = {
        state.otherSection.value = "engine"
        state.openMain("other")
    }
    val onVersionSelect: () -> Unit = { state.route.value = "versions" }
    val onHomeInstanceSettings: () -> Unit = {
        if (InstanceStore.selected != null) {
            state.instanceSection.value = "overview"
            state.route.value = "instanceDetail"
        } else {
            ui.toast("没有可用的实例", "请先下载游戏")
        }
    }
}


@Composable
private fun LauncherPages(target: String) {
    val state = LocalLauncherAppState.current
    val ui = state.ui
    val cb = remember { PageCallbacks(state) }
    val selected = InstanceStore.selected
    when (target) {
        "instance" -> InstancePage(
            selected = selected,
            onSelect = cb.onSelectInstance,
            onOpenDetail = cb.onOpenDetail,
            onOpenSettings = cb.onOpenInstanceSettings,
            onOpenExport = cb.onOpenExport,
            onOpenDownload = cb.onOpenDownload,
            showDialog = cb.showDialog,
            onToast = cb.onToast
        )
        "versions" -> InstancePage(
            selected = selected,
            selectMode = true,
            onSelect = cb.onSelectInstance,
            onVersionChosen = cb.onVersionChosen,
            onOpenDetail = cb.onOpenDetail,
            onOpenSettings = cb.onOpenInstanceSettings,
            onOpenExport = cb.onOpenExport,
            onOpenDownload = cb.onOpenDownload,
            showDialog = cb.showDialog,
            onToast = cb.onToast
        )
        "download" -> DownloadPage(
            category = state.downloadCategory.value,
            onCategory = cb.onCategory,
            onDrill = cb.onDrill,
            showDialog = cb.showDialog,
            onToast = cb.onToast,
            onOpenResource = cb.onOpenResource
        )
        "resourceDetail" -> {
            ResourceDetailPage(
                info = state.pendingResource.value ?: top.tcraft.launcher.ResourceInfo(),
                showDialog = cb.showDialog,
                onToast = cb.onToast,
                onOpenDependency = { dep ->
                    state.pendingResource.value = dep
                    state.resourceReloadTick.value += 1
                },
                onOpenTasks = { state.openTasks() }
            )
        }
        "link" -> LinkPage(showDialog = cb.showDialog)
        "other" -> OtherPage(
            section = state.otherSection.value,
            onSection = cb.onOtherSection,
            onOpenSettings = cb.onOtherSettings,
            onOpenAccount = cb.onOtherAccount,
            showDialog = cb.showDialog,
            onToast = cb.onToast
        )
        "instanceDetail" -> {
            val detailInstance = selected ?: InstanceStore.instances.firstOrNull()
            if (detailInstance == null) {
                LaunchedEffect(Unit) {
                    ui.toast("实例不存在", "请先下载游戏")
                    state.route.value = "instance"
                }
            } else {
                InstanceDetailPage(
                    instance = detailInstance,
                    section = state.instanceSection.value,
                    onSection = cb.onDetailSection,
                    onBack = cb.onDetailBack,
                    onOpenDownload = cb.onDetailDownload,
                    onOpenDownloadCategory = cb.onDetailCategory,
                    showDialog = cb.showDialog,
                    onToast = cb.onToast
                )
            }
        }
        "settings" -> SettingsPage(
            section = state.settingsSection.value,
            onSection = cb.onSettingsSection,
            onBack = cb.onSettingsBack,
            showDialog = cb.showDialog,
            onToast = cb.onToast,
            onOpenInstanceSettings = cb.onSettingsInstance,
            onOpenEngine = cb.onOpenEngine
        )
        "tasks" -> TaskCenter()
        "account" -> AccountPage(
            showDialog = cb.showDialog,
            onToast = cb.onToast
        )
        else -> HomePage(
            instance = selected,
            accountName = AccountStore.current?.name,
            onLaunch = cb.onLaunch,
            onOpenVersionSelect = cb.onVersionSelect,
            onOpenInstanceSettings = cb.onHomeInstanceSettings
        )
    }
}

private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.consumeAllPointerInput() {
    while (true) {
        val event = awaitPointerEvent()
        event.changes.forEach { it.consume() }
        if (event.changes.none { it.pressed }) break
    }
}

@Composable
private fun PageSwitcher(
    route: String,
    routeKey: Any,
    modifier: Modifier = Modifier,
    onShown: (String) -> Unit = {}
) {
    val motion = remember { PageMotionState() }
    var shown by remember { mutableStateOf(route) }
    var shownKey by remember { mutableStateOf(routeKey) }

    LaunchedEffect(route, routeKey) {
        if (route == shown && routeKey == shownKey) {
            if (motion.phase.value != 0) {
                motion.interruptEnterBaseMs = -1f
                motion.phase.value = 0
            }
            return@LaunchedEffect
        }
        val speed = LauncherPrefs.animSpeed
        if (speed <= 0) {
            motion.interruptEnterBaseMs = -1f
            motion.phase.value = 0
            shown = route
            shownKey = routeKey
            return@LaunchedEffect
        }
        LauncherPerformance.watchJank(2500L)
        runPageTransition(motion, speed, exitSpanBase = 110f) {
            shown = route
            shownKey = routeKey
        }
    }

    val coverState = remember { SidebarCoverState() }
    LaunchedEffect(shown) { onShown(shown) }
    LaunchedEffect(shown) {
        withFrameNanos { }
        snapshotFlow { coverState.target(shown) ?: 0f }
            .collect { target ->
                if (kotlin.math.abs(coverState.width.value - target) < 0.5f) return@collect
                if (LauncherPrefs.animSpeed <= 0) {
                    coverState.width.snapTo(target)
                } else {
                    coverState.width.animateTo(
                        target,
                        tween(animDuration(180, LauncherPrefs.animSpeed).coerceAtLeast(1), easing = FluentOut5)
                    )
                }
            }
    }
    val sidebarColor = sidebarSurfaceColor()
    val sidebarOnRight = LocalSidebarOnRight.current
    Box(
        modifier
            .clipToBounds()
            .pageTransitionInputBlock(motion)
            .drawBehind {
                val w = coverState.width.value.coerceAtMost(size.width)
                if (w <= 0f) return@drawBehind
                val rectX = if (sidebarOnRight) size.width - w else 0f
                drawRect(
                    color = sidebarColor,
                    topLeft = androidx.compose.ui.geometry.Offset(rectX, 0f),
                    size = androidx.compose.ui.geometry.Size(w, size.height)
                )
                val shadowWidth = 5f * density
                if (sidebarOnRight) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.05f)),
                            startX = rectX - shadowWidth,
                            endX = rectX
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(rectX - shadowWidth, 0f),
                        size = androidx.compose.ui.geometry.Size(shadowWidth, size.height)
                    )
                } else {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.05f), Color.Transparent),
                            startX = rectX + w,
                            endX = rectX + w + shadowWidth
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(rectX + w, 0f),
                        size = androidx.compose.ui.geometry.Size(shadowWidth, size.height)
                    )
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (motion.phase.value == 2) 0f else 1f }
        ) {
            key(shown, shownKey) {
                CompositionLocalProvider(
                    LocalPageMotion provides motion,
                    LocalPageEnterEnabled provides true,
                    LocalSidebarCover provides coverState,
                    LocalSidebarCoverSlot provides shown,
                    LocalInsidePageBlock provides false,
                    LocalCascadeCounter provides remember { CascadeCounter(0, 24) }
                ) {
                    LauncherPages(shown)
                }
            }
        }
    }
}

@Composable
fun LauncherApp(
    startWithIntro: Boolean = true,
    onFirstFrame: () -> Unit = {},
    playIntroTrigger: Int = 0
) {
    val ui = remember { UiController() }
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val firstFrameReported = remember { AtomicBoolean(false) }
    val state = remember { LauncherAppState(ui, context) }
    var route by state.route
    var lastMain by state.lastMain
    if (route in mainTabs.map { it.first } && mainTabHidden(route)) {
        route = visibleMainTabs().first().first
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val selected = InstanceStore.selected
    var instanceSection by state.instanceSection
    var settingsSection by state.settingsSection
    if (setupSectionHidden(settingsSection)) {
        settingsSection = listOf(
            "launch", "link", "ui", "system", "mobile", "runtime", "control",
            "java", "log", "cache", "network", "more"
        ).first { !setupSectionHidden(it) }
    }
    var otherSection by state.otherSection
    var downloadCategory by state.downloadCategory
    var downloadDrill by state.downloadDrill
    var downloadDrillBack by state.downloadDrillBack
    var pendingResource by state.pendingResource
    var resourceReloadTick by state.resourceReloadTick
    var searchOpen by remember { mutableStateOf(false) }
    val onPageShown: (String) -> Unit = remember { {} }
    var languageMenuOpen by remember { mutableStateOf(false) }
    val initialLegal = remember { LauncherPrefs.legalNeedsAcceptance() }
    var legalVisible by remember { mutableStateOf(initialLegal) }
    var setupVisible by remember {
        mutableStateOf(!LauncherPrefs.setupCompleted)
    }
    var lastBackAt by remember { mutableStateOf(0L) }
    val introClock = remember { Animatable(if (startWithIntro) 0f else 1f) }

    val inSub = route == "instanceDetail" || route == "account" ||
        route == "tasks" || route == "settings" || route == "versions" ||
        route == "resourceDetail" ||
        (route == "download" && downloadDrill.isNotEmpty())
    val subTitle = when {
        route == "resourceDetail" -> pendingResource?.name?.takeIf { it.isNotEmpty() }
            ?: Lang.translate("资源详情")
        route == "download" && downloadDrill.isNotEmpty() -> downloadDrill
        route == "instanceDetail" -> Lang.translate("版本设置 - %s").replace(
            "%s",
            selected?.name ?: Lang.translate("未知版本")
        )
        route == "account" -> Lang.translate("账户管理")
        route == "tasks" -> Lang.translate("任务管理")
        route == "settings" -> Lang.translate("设置")
        route == "versions" -> Lang.translate("版本选择")
        else -> ""
    }
    LaunchedEffect(route) {
        if (downloadDrill.isNotEmpty()) downloadDrill = ""
        if (downloadDrillBack != null) downloadDrillBack = null
    }
    LaunchedEffect(playIntroTrigger) {
        if (playIntroTrigger > 0 || (startWithIntro && playIntroTrigger == 0 && introClock.value < 1f)) {
            introClock.snapTo(0f)
            introClock.animateTo(1f, tween(700, easing = LinearEasing))
        }
    }
    val logoAlpha = 1f

    fun openMain(key: String) {
        route = key
        lastMain = key
    }

    fun setDownloadCategory(value: String) {
        downloadCategory = value
        LauncherPrefs.setSetting("DownloadCategory", value)
    }

    fun launchSelectedGame() {
        if (LaunchUiState.busy.value || GameLauncher.isLaunching ||
            top.tcraft.launcher.GameRunState.isRunning(context)) return
        LaunchUiState.begin()
        val done = { LaunchUiState.finish() }
        val instance = selected
        if (instance == null) {
            done()
            openMain("download")
            return
        }
        val major = GameLauncher.requiredJavaMajor(context, instance)
        val manual = InstanceConfig.javaPath(instance.name).ifBlank {
            LauncherPrefs.settingString("LaunchJavaPath")
        }
        val javaReady =
            (manual.isNotBlank() && JreManager.isComplete(java.io.File(manual))) ||
                JreManager.runtimePresent(context, major)
        if (!NativeGameLauncher.isSupported(context)) {
            ui.show(
                TclDialog.Info(
                    "无法启动游戏",
                    "当前安装包缺少这台设备需要的运行库，请安装 arm64-v8a 版本。"
                )
            )
            done()
        } else if (!javaReady) {
            val task = InstallManager.javaTask(major)
            val message = if (task != null) {
                "Java $major 正在下载（${(task.progress * 100).toInt()}%），完成后才能启动游戏。请到「设置 → 运行环境」查看进度。"
            } else {
                "Java $major 还没有配置。请先到「设置 → 运行环境」安装 Java 和运行库，再启动游戏。"
            }
            ui.show(
                TclDialog.Confirm(
                    "运行环境未配置",
                    message,
                    confirmText = "前往配置",
                    danger = false,
                    onConfirm = {
                        searchOpen = false
                        lastMain = "launch"
                        settingsSection = "runtime"
                        route = "settings"
                    }
                )
            )
            done()
        } else {
            GameLauncher.launch(
                context,
                instance,
                onProgress = { text -> LaunchUiState.update(text) },
                onResult = { error, _ ->
                    done()
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        if (error != null) ui.show(TclDialog.Info("无法启动游戏", error))
                    }
                }
            )
        }
    }

    fun openAccount() {
        if (route in listOf("launch", "instance", "download", "link", "other")) {
            lastMain = route
        }
        route = "account"
    }

    fun back() {
        if (route == "download" && downloadDrill.isNotEmpty()) {
            val action = downloadDrillBack
            downloadDrill = ""
            downloadDrillBack = null
            action?.invoke()
            return
        }
        route = when (route) {
            "instanceDetail" -> "instance"
            "settings" -> lastMain
            "account" -> lastMain
            else -> lastMain
        }
    }

    fun openTasks() {
        if (route in listOf("launch", "instance", "download", "link", "other")) lastMain = route
        route = "tasks"
    }

    var taskCompletionHandled by remember { mutableLongStateOf(0L) }
    LaunchedEffect(InstallManager.completedAt, InstallManager.running) {
        val at = InstallManager.completedAt
        if (at <= 0L || at == taskCompletionHandled || InstallManager.running) return@LaunchedEffect
        taskCompletionHandled = at
        kotlinx.coroutines.delay(1000L)
        if (route != "tasks") return@LaunchedEffect
        ui.toast("任务已完成", "所有任务已结束，已返回")
        route = lastMain
    }

    var javaErrorHandled by remember { mutableLongStateOf(0L) }
    LaunchedEffect(InstallManager.completedAt) {
        val at = InstallManager.completedAt
        if (at <= 0L || at == javaErrorHandled) return@LaunchedEffect
        javaErrorHandled = at
        val result = InstallManager.lastResult ?: return@LaunchedEffect
        val major = InstallManager.lastFailedJavaMajor
        if (result.success || major <= 0 || result.title != "Java $major 下载失败") return@LaunchedEffect
        val detail = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val related = top.tcraft.launcher.AppLog.readTail(300).lines().filter {
                it.contains("Jre", ignoreCase = true) || it.contains("Java ", ignoreCase = true) ||
                    it.contains("节点", ignoreCase = true)
            }
            buildString {
                append("Java $major 安装失败\n")
                append("原因：").append(top.tcraft.launcher.JreManager.lastError ?: result.message).append('\n')
                append("任务：").append(result.title).append('\n')
                append("架构：").append(top.tcraft.launcher.JreManager.abiTag()).append('\n')
                append("\n最近相关日志：\n")
                append(if (related.isEmpty()) "(无)" else related.takeLast(60).joinToString("\n"))
            }
        }
        ui.show(
            TclDialog.ErrorReport(
                title = Lang.translate("Java 安装失败"),
                summary = Lang.translate("Java # 没能安装完成。可以复制问题信息发给开发者，或直接重试下载。")
                    .replace("#", major.toString()),
                detail = detail,
                onRetry = { InstallManager.startJava(context, major) }
            )
        )
    }

    LaunchedEffect(Unit) {
        LauncherPrefs.addLaunch()
    }

    LaunchedEffect(legalVisible, setupVisible) {
        if (legalVisible || setupVisible) return@LaunchedEffect
        kotlinx.coroutines.delay(2500L)
        top.tcraft.launcher.UpdateCenter.startup(context)
    }

    val pendingReport = top.tcraft.launcher.CrashReporter.pendingReport
    LaunchedEffect(pendingReport, legalVisible, setupVisible) {
        val report = pendingReport ?: return@LaunchedEffect
        if (legalVisible || setupVisible) return@LaunchedEffect
        kotlinx.coroutines.delay(400L)
        ui.show(TclDialog.CrashReport(report.first, report.second))
        top.tcraft.launcher.CrashReporter.consumeReport()
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var foreground by remember { mutableStateOf(true) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> foreground = true
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> foreground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(2000L)
        var lastRunning: Boolean? = null
        while (true) {
            // ActivityManager IPC only while visible; background adds no wakeups.
            if (foreground) {
                val running = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    top.tcraft.launcher.GameRunState.isRunning(context)
                }
                if (lastRunning != running) {
                    lastRunning = running
                    if (running) {
                        top.tcraft.launcher.MusicPlayer.onGameStarted()
                    } else {
                        top.tcraft.launcher.MusicPlayer.onGameEnded()
                    }
                }
            }
            kotlinx.coroutines.delay(4000L)
        }
    }

    val wallpaperVersion = top.tcraft.launcher.WallpaperStore.version
    val wallpaperFile = remember(wallpaperVersion) {
        top.tcraft.launcher.WallpaperStore.current(context)
    }
    var wallpaperBitmap by remember(wallpaperFile?.absolutePath) {
        androidx.compose.runtime.mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    }
    LaunchedEffect(wallpaperFile?.absolutePath, setupVisible) {
        if (setupVisible) {
            wallpaperBitmap = null
            return@LaunchedEffect
        }
        val file = wallpaperFile
        wallpaperBitmap = if (file == null) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { decodeWallpaperBitmap(context, file) }.getOrNull()
        }
    }
    val wallpaperSuit = top.tcraft.launcher.WallpaperStore.suit()
    val wallpaperScale = when (wallpaperSuit) {
        1 -> ContentScale.None
        2 -> ContentScale.Fit
        3 -> ContentScale.FillBounds
        4 -> ContentScale.Crop
        in 5..12 -> ContentScale.Fit
        else -> ContentScale.Crop
    }
    val wallpaperAlign = when (wallpaperSuit) {
        5 -> Alignment.TopStart
        6 -> Alignment.TopEnd
        7 -> Alignment.BottomStart
        8 -> Alignment.BottomEnd
        9 -> Alignment.CenterStart
        10 -> Alignment.CenterEnd
        11 -> Alignment.TopCenter
        12 -> Alignment.BottomCenter
        else -> Alignment.Center
    }
    val videoVersion = top.tcraft.launcher.VideoWallpaperStore.version
    val videoFile = remember(videoVersion) { top.tcraft.launcher.VideoWallpaperStore.current(context) }
    var videoFailed by remember(videoVersion) { mutableStateOf(false) }
    val heavyVisuals = remember { top.tcraft.launcher.LauncherPerformance.heavyVisualsAllowed(context) }
    val rotateMinutes = remember(wallpaperVersion) { top.tcraft.launcher.WallpaperStore.rotateMinutes() }
    val wallpaperCount by produceState(0, wallpaperVersion) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            top.tcraft.launcher.WallpaperStore.list(context).size
        }
    }
    LaunchedEffect(rotateMinutes, wallpaperCount, setupVisible, foreground) {
        if (setupVisible || !foreground) return@LaunchedEffect
        if (rotateMinutes > 0 && wallpaperCount > 1) {
            while (true) {
                delay(rotateMinutes * 60_000L)
                if (!foreground) return@LaunchedEffect
                top.tcraft.launcher.WallpaperStore.next(context)
            }
        }
    }

    val baseDensity = LocalDensity.current
    val configuration = LocalConfiguration.current
    val designWidth = if (configuration.screenWidthDp > configuration.screenHeightDp) 720f else 450f
    val scaleFactor = LauncherPrefs.appScale / 100f
    val designDensity = remember(
        configuration.screenWidthDp,
        configuration.screenHeightDp,
        baseDensity.density,
        baseDensity.fontScale,
        scaleFactor
    ) {
        val raw = configuration.screenWidthDp * baseDensity.density / designWidth * scaleFactor
        val floor = baseDensity.density * 0.80f * scaleFactor
        val ceil = baseDensity.density * 1.18f * scaleFactor
        Density(
            density = raw.coerceIn(floor, ceil),
            fontScale = baseDensity.fontScale
        )
    }
    val density = designDensity
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    val cutoutTop = with(density) { WindowInsets.displayCutout.getTop(this).toDp() }
    val cutoutBottom = with(density) { WindowInsets.displayCutout.getBottom(this).toDp() }
    val cutoutLeft = with(density) { WindowInsets.displayCutout.getLeft(this, layoutDirection).toDp() }
    val cutoutRight = with(density) { WindowInsets.displayCutout.getRight(this, layoutDirection).toDp() }
    val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val navBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val notchSafe = LauncherPrefs.notchSafe
    val safeLeft = if (notchSafe) cutoutLeft else 0.dp
    val safeRight = if (notchSafe) cutoutRight else 0.dp
    val topInset = if (notchSafe) maxOf(statusTop, cutoutTop) else statusTop
    val bottomInset = maxOf(navBottom, cutoutBottom)
    val sidebarSetting = LauncherPrefs.sidebarSide
    val sidebarOnRight = when (sidebarSetting) {
        1 -> false
        2 -> true
        else -> cutoutLeft > cutoutRight
    }

    CompositionLocalProvider(
        LocalUi provides ui,
        LocalDensity provides designDensity,
        LocalSidebarOnRight provides sidebarOnRight,
        LocalLauncherAppState provides state
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(TclColors.bodyBrush)
                .onGloballyPositioned {
                    if (firstFrameReported.compareAndSet(false, true)) {
                        top.tcraft.launcher.CrashReporter.markStable(context)
                        onFirstFrame()
                    }
                }
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val tMs = introClock.value * 700f
                        val introAlpha = if (tMs <= 100f) 0f else if (tMs <= 350f) ((tMs - 100f) / 250f) else 1f
                        val rotU = ((tMs - 100f) / 500f).coerceIn(0f, 1f)
                        val yU = ((tMs - 100f) / 600f).coerceIn(0f, 1f)
                        val introRotate = if (tMs <= 100f) -4f else -4f * (1f - EaseOutBackWeak.transform(rotU))
                        val introYDp = if (tMs <= 100f) 60f else 60f * (1f - EaseOutBackWeak.transform(yU))
                        alpha = (LauncherPrefs.windowOpacity / 100f).coerceIn(0.4f, 1f) * introAlpha
                        translationY = introYDp * density.density
                        rotationZ = introRotate
                        scaleX = 1f
                        scaleY = 1f
                    }
            ) {
            val builtinWallpaper by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { decodeBuiltinWallpaper(context) }.getOrNull()
                }
            }
            val builtin = builtinWallpaper
            if (builtin != null) {
                Image(
                    bitmap = builtin,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Image(
                    painter = painterResource(R.drawable.wallpaper),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            if (videoFile != null && !videoFailed && !setupVisible) {
                top.tcraft.launcher.ui.components.VideoWallpaperView(
                    file = videoFile,
                    alpha = top.tcraft.launcher.WallpaperStore.opacity() / 100f,
                    modifier = Modifier.fillMaxSize(),
                    onError = {
                        videoFailed = true
                        ui.toast("背景视频无法播放", "已恢复背景图片或默认背景")
                    }
                )
                val dim = top.tcraft.launcher.WallpaperStore.dim() / 100f
                if (dim > 0f) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = dim))
                    )
                }
            }
            val shownWallpaper = wallpaperBitmap
            if (shownWallpaper != null) {
                Image(
                    bitmap = shownWallpaper,
                    contentDescription = "自定义背景",
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = if (videoFile == null || videoFailed) top.tcraft.launcher.WallpaperStore.opacity() / 100f else 0f
                        }
                        .blur(if (!heavyVisuals) 0.dp else top.tcraft.launcher.WallpaperStore.blur().dp),
                    contentScale = wallpaperScale,
                    alignment = wallpaperAlign
                )
                val dim = top.tcraft.launcher.WallpaperStore.dim() / 100f
                if ((videoFile == null || videoFailed) && dim > 0f) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = dim))
                    )
                }
            }

            if (setupVisible) {
                FirstRunSetup(
                    onFinished = {
                        LauncherPrefs.completeSetup()
                        setupVisible = false
                    },
                    onLanguage = { languageMenuOpen = true },
                    onOpenUrl = { url -> openBrowser(context, url) }
                )
                BackHandler(enabled = true) { }
            } else {
            Column(
                Modifier
                    .fillMaxSize()
            ) {
                TitleBar(
                    inSub = inSub,
                    subTitle = subTitle,
                    route = route,
                    topInset = topInset,
                    safeStart = safeLeft,
                    safeEnd = safeRight,
                    logoAlpha = logoAlpha,
                    onBack = { back() },
                    onTab = { openMain(it) },
                    onAccount = { openAccount() },
                    onSearch = { searchOpen = true },
                    onMusic = {
                        val music = top.tcraft.launcher.MusicPlayer
                        if (music.available == 0) {
                            ui.toast("背景音乐", "把音乐文件放进 数据目录/TCL/Music 后再试")
                        } else if (music.playPause(context)) {
                            val failure = music.error
                            if (failure.isNotBlank()) {
                                ui.toast("背景音乐", failure)
                            } else {
                                ui.toast(
                                    if (music.playing) "正在播放" else "正在准备播放",
                                    music.trackName
                                )
                            }
                        } else {
                            ui.toast("背景音乐", music.error.ifBlank { "无法播放，请检查音频文件" })
                        }
                    },
                    onTasks = { openTasks() },
                    onLanguage = { languageMenuOpen = !languageMenuOpen },
                    onMinimize = {
                        val home = Intent(Intent.ACTION_MAIN).apply {
                            addCategory(Intent.CATEGORY_HOME)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        context.startActivity(home)
                    },
                    onClose = { activity?.finish() }
                )

                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(start = safeLeft, end = safeRight, bottom = bottomInset)
                ) {
                    Column(Modifier.fillMaxSize()) {
                        PageSwitcher(
                            route,
                            if (route == "resourceDetail") "resourceDetail-$resourceReloadTick" else route,
                            Modifier.weight(1f).fillMaxWidth(),
                            onPageShown
                        )
                    }
                    TaskOrb(
                        onClick = { openTasks() },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 15.dp, bottom = 14.dp),
                        visible = top.tcraft.launcher.InstallManager.running && route != "tasks" && !legalVisible && !setupVisible
                    )
            }
            }

            SearchOverlay(
                open = searchOpen,
                instances = InstanceStore.instances,
                onClose = { searchOpen = false },
                onOpenMain = {
                    searchOpen = false
                    openMain(it)
                },
                onOpenVersions = {
                    searchOpen = false
                    route = "versions"
                },
                onOpenInstance = {
                    searchOpen = false
                    InstanceStore.select(it)
                    if (LauncherPrefs.settingBool("UiHiddenFunctionInstanceModify", false)) {
                        launchSelectedGame()
                    } else {
                        instanceSection = "overview"
                        route = "instanceDetail"
                    }
                },
                onOpenSettingsSection = { section ->
                    searchOpen = false
                    lastMain = route.takeIf { it in listOf("launch", "instance", "download", "link", "other") } ?: "launch"
                    settingsSection = section
                    route = "settings"
                },
                onOpenOtherSection = { section ->
                    searchOpen = false
                    if (section == "tasks") {
                        openTasks()
                    } else {
                        otherSection = section
                        openMain("other")
                    }
                },
                onOpenDownloadCategory = { category ->
                    searchOpen = false
                    setDownloadCategory(category)
                    openMain("download")
                },
                onOpenInstanceSection = { section ->
                    searchOpen = false
                    val current = selected
                    if (current == null) {
                        instanceSection = section
                        openMain("instance")
                        ui.toast("没有可用的实例", "请先下载游戏")
                    } else {
                        instanceSection = section
                        route = "instanceDetail"
                    }
                },
                onLaunchGame = {
                    searchOpen = false
                    launchSelectedGame()
                },
                onCheckUpdate = {
                    searchOpen = false
                    top.tcraft.launcher.UpdateCenter.check(context, true)
                },
                onOpenAccount = {
                    searchOpen = false
                    openAccount()
                },
                onRunPluginCommand = { plugin, cmd ->
                    searchOpen = false
                    runPluginCommand(context, plugin, cmd, scope) { a, b -> ui.toast(a, b) }
                }
            )
            }
            }
        }

        DialogHost()
        DontClickEffectHost()

        if (legalVisible) {
            LegalDialog(
                onAccept = {
                    LauncherPrefs.acceptLegal()
                    legalVisible = false
                },
                onDecline = {
                    activity?.finishAffinity()
                }
            )
            BackHandler(enabled = true) { }
        }

        ImportPanelHost()
        UpdateDialogHost()
        if (languageMenuOpen) BackHandler { languageMenuOpen = false }
        LanguageMenuOverlay(
            open = languageMenuOpen,
            topOffset = topInset + LauncherPrefs.titleBarHeight.dp + 4.dp,
            endOffset = safeRight + 10.dp,
            onDismiss = { languageMenuOpen = false }
        )
        ToastHost(ui)

        BackHandler(enabled = !legalVisible && !setupVisible) {
            when {
                ui.dialog != null -> ui.close()
                languageMenuOpen -> languageMenuOpen = false
                searchOpen -> searchOpen = false
                inSub -> back()
                route == "settings" -> back()
                route == "account" -> back()
                route != "launch" -> openMain("launch")
                else -> {
                    val now = android.os.SystemClock.uptimeMillis()
                    if (now - lastBackAt <= 2000) {
                        activity?.finish()
                    } else {
                        lastBackAt = now
                        ui.toast("再按一次退出", "返回桌面")
                    }
                }
            }
        }
    }
}

private fun titleInnerTransform(mode: Int, t: Float): Pair<Float, Float> {
    return when (mode) {
        1 -> {
            val end = maxOf(350f, 200f + 150f)
            val a = if (t <= 200f) 0f else ((t - 200f) / (end - 200f)).coerceIn(0f, 1f)
            val x = if (t <= 200f) -16f else -16f * (1f - BackOut15.transform(((t - 200f) / 350f).coerceIn(0f, 1f)))
            Pair(a, x)
        }
        2 -> {
            val a = 1f - (t / 150f).coerceIn(0f, 1f)
            val x = if (t <= 150f) -18f * FluentIn3.transform((t / 150f).coerceIn(0f, 1f)) else -18f
            Pair(a, x)
        }
        else -> Pair(1f, 0f)
    }
}

private fun titleNavTransform(mode: Int, t: Float): Pair<Float, Float> {
    return when (mode) {
        1 -> {
            val a = if (t <= 150f) 1f - (t / 150f).coerceIn(0f, 1f) else 0f
            val x = if (t <= 150f) 12f * FluentIn2.transform((t / 150f).coerceIn(0f, 1f)) else 12f
            Pair(a, x)
        }
        2 -> {
            val end = maxOf(150f, 350f)
            val a = if (t <= 200f) 0f else ((t - 200f) / (end - 200f)).coerceIn(0f, 1f)
            val x = if (t <= 200f) 12f else 12f * (1f - BackOut2.transform(((t - 200f) / 350f).coerceIn(0f, 1f)))
            Pair(a, x)
        }
        else -> Pair(1f, 0f)
    }
}

@Composable
private fun TitleBar(
    inSub: Boolean,
    subTitle: String,
    route: String,
    topInset: Dp,
    safeStart: Dp,
    safeEnd: Dp,
    logoAlpha: Float,
    onBack: () -> Unit,
    onTab: (String) -> Unit,
    onAccount: () -> Unit,
    onSearch: () -> Unit,
    onMusic: () -> Unit,
    onTasks: () -> Unit,
    onLanguage: () -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val baseHeight = LauncherPrefs.titleBarHeight.dp
    val speed = LauncherPrefs.animSpeed
    val tbClock = remember { Animatable(1f) }
    val tbMode = remember { mutableIntStateOf(0) }
    var showNavGroup by remember { mutableStateOf(!inSub) }
    var prevInSub by remember { mutableStateOf(inSub) }
    var shownInnerTitle by remember { mutableStateOf(subTitle) }
    val innerTextAlpha = remember { Animatable(1f) }
    val pxPerDp = with(LocalDensity.current) { 1.dp.toPx() }

    LaunchedEffect(inSub, speed) {
        if (inSub == prevInSub) return@LaunchedEffect
        prevInSub = inSub
        if (speed <= 0) {
            tbMode.value = 0
            tbClock.snapTo(1f)
            showNavGroup = !inSub
            return@LaunchedEffect
        }
        showNavGroup = true
        tbMode.value = if (inSub) 1 else 2
        tbClock.snapTo(0f)
        tbClock.animateTo(1f, tween(animDuration(550, speed).coerceAtLeast(1), easing = LinearEasing))
        if (inSub) showNavGroup = false
        tbMode.value = 0
    }
    LaunchedEffect(subTitle, speed) {
        if (subTitle == shownInnerTitle) return@LaunchedEffect
        if (speed <= 0 || !inSub) {
            shownInnerTitle = subTitle
            innerTextAlpha.snapTo(1f)
            return@LaunchedEffect
        }
        innerTextAlpha.animateTo(0f, tween(animDuration(130, speed).coerceAtLeast(1), easing = LinearEasing))
        shownInnerTitle = subTitle
        innerTextAlpha.animateTo(1f, tween(animDuration(150, speed).coerceAtLeast(1), easing = LinearEasing))
    }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(TclColors.titleBrush)
    ) {
        val compact = maxWidth < 700.dp
        val tiny = maxWidth < 300.dp
        val barMaxWidth = maxWidth
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(topInset))
            if (tiny) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(baseHeight + 32.dp)
            ) {
                TinyTitleBar(
                    inSub = inSub,
                    subTitle = subTitle,
                    route = route,
                    baseHeight = baseHeight,
                    safeStart = safeStart,
                    safeEnd = safeEnd,
                    logoAlpha = logoAlpha,
                    onBack = onBack,
                    onTab = onTab,
                    onAccount = onAccount,
                    onSearch = onSearch,
                    onMusic = onMusic,
                    onLanguage = onLanguage,
                    onMinimize = onMinimize,
                    onClose = onClose
                )
            }
        } else {
        Row(
            Modifier
                .fillMaxWidth()
                .height(baseHeight)
                .padding(start = safeStart, end = safeEnd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.fillMaxSize()) {
                val blockLeft = tbMode.value != 0 || inSub
                val leftBlocker = if (blockLeft) {
                    Modifier.pointerInput(Unit) { awaitEachGesture { consumeAllPointerInput() } }
                } else Modifier
                val navGraphics = Modifier.graphicsLayer {
                    val pair = titleNavTransform(tbMode.value, tbClock.value * 550f)
                    alpha = pair.first
                    translationX = pair.second * pxPerDp
                }

                if (showNavGroup) {
                    val textMeasurer = rememberTextMeasurer()
                    val tabs = visibleMainTabs()
                    val labelStyle = remember { TextStyle(fontSize = 13.sp, fontFamily = top.tcraft.launcher.TclFonts.family) }
                    fun tabWidthDp(label: String, fs: Float, isIconOnly: Boolean): Float {
                        if (isIconOnly) return (7f + 16f + 7f + if (fs < 12.6f) 2f else 4f)
                        val tight = fs < 12.6f
                        val hPad = if (tight) 2f else 4f
                        val iconStart = if (tight) maxOf(3f, 8f * fs / 13f) else 10f
                        val lblStart = if (tight) iconStart else 10f
                        val lblEnd = if (tight) 0f else 10f
                        val st = TextStyle(fontSize = fs.sp, fontFamily = top.tcraft.launcher.TclFonts.family)
                        val tw = textMeasurer.measure(
                            androidx.compose.ui.text.AnnotatedString(Lang.translate(label)),
                            st
                        ).size.width / pxPerDp
                        return hPad + iconStart + 16f + lblStart + tw + lblEnd
                    }
                    val fullTabW = tabs.sumOf { tabWidthDp(it.second, 13f, false).toDouble() }.toFloat()
                    val fullSpacing = 10f
                    val fullNatural = fullTabW + fullSpacing * (tabs.size - 1).coerceAtLeast(0)
                    val logoPart = if (LauncherPrefs.logoType != 0) (if (LauncherPrefs.logoType == 3) 40f else 48f) else 0f
                    val badgeAvatarPart = if (LauncherPrefs.accountBadge) 26f else 0f
                    val badgeNameExtra = if (LauncherPrefs.accountBadge) 62f else 0f
                    val leftBase = 19f + logoPart + badgeAvatarPart
                    val iconCount = (if (top.tcraft.launcher.MusicPlayer.available > 0) 1 else 0) + 4
                    val rightUsed = 12f + iconCount * 28f + (iconCount - 1).coerceAtLeast(0) * 4f
                    val available = (barMaxWidth.value - leftBase - rightUsed - 16f).coerceAtLeast(0f)

                    val fullFits = fullNatural <= available
                    val candidateFs = (13f * available / fullNatural.coerceAtLeast(1f)).coerceIn(9f, 13f)
                    val fsAfter = if (fullFits) 13f else candidateFs
                    val tightAfter = fsAfter < 12.6f
                    val spacingAfter = if (tightAfter) maxOf(2f, 10f * fsAfter / 13f) else 10f
                    val wAtFs = tabs.sumOf { tabWidthDp(it.second, fsAfter, false).toDouble() }.toFloat() +
                        spacingAfter * (tabs.size - 1).coerceAtLeast(0)
                    val needIconOnly = !fullFits && wAtFs > available
                    val fsFinal = if (fullFits || wAtFs <= available) fsAfter else 9f
                    val tightFinal = fsFinal < 12.6f
                    val spacingFinal = when {
                        needIconOnly -> 6f
                        tightFinal -> maxOf(2f, 10f * fsFinal / 13f)
                        else -> 10f
                    }
                    val showBadgeName = !needIconOnly

                    Row(
                        Modifier
                            .align(Alignment.CenterStart)
                            .then(leftBlocker)
                            .then(navGraphics)
                            .padding(start = safeStart + 19.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val logoVisible = LauncherPrefs.logoType != 0
                        if (logoVisible) {
                            Box(Modifier.alpha(logoAlpha)) {
                                when (LauncherPrefs.logoType) {
                                    3 -> {
                                        val logoVersion = top.tcraft.launcher.WallpaperStore.version
                                        val customLogo = remember(logoVersion) {
                                            top.tcraft.launcher.WallpaperStore.logo(context)
                                        }
                                        val customBitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
                                            null,
                                            customLogo?.absolutePath
                                        ) {
                                            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                customLogo?.let { file ->
                                                    runCatching {
                                                        BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
                                                    }.getOrNull()
                                                }
                                            }
                                        }
                                        val custom = customBitmap
                                        if (custom != null) {
                                            Image(
                                                bitmap = custom,
                                                contentDescription = "启动器图标",
                                                modifier = Modifier.size(26.dp)
                                            )
                                        } else {
                                            TclPic(R.drawable.logo, 26.dp)
                                        }
                                    }
                                    else -> TclText(
                                        if (LauncherPrefs.logoType == 2) LauncherPrefs.logoText else "TCL",
                                        17f,
                                        Color.White,
                                        FontWeight.Bold,
                                        lineHeight = 20f,
                                        maxLines = 1
                                    )
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                        }
                        if (LauncherPrefs.accountBadge && !tiny) {
                            AccountBadge(
                                AccountStore.current,
                                onAccount,
                                showName = showBadgeName
                            )
                        }
                    }

                    Row(
                        Modifier
                            .then(
                                if (LauncherPrefs.titleLeft) {
                                    Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = safeStart + (leftBase + if (showBadgeName) badgeNameExtra else 0f).dp)
                                } else {
                                    Modifier.align(Alignment.Center)
                                }
                            )
                            .then(leftBlocker)
                            .then(navGraphics),
                        horizontalArrangement = Arrangement.spacedBy(spacingFinal.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tabs.forEach { (key, label, icon) ->
                            TitleTab(
                                label,
                                icon,
                                navHighlight(route) == key,
                                compact = tightFinal,
                                iconOnly = needIconOnly,
                                fontSize = fsFinal
                            ) { onTab(key) }
                        }
                    }
                }

                if (inSub || tbMode.value != 0) {
                    Row(
                        Modifier
                            .align(Alignment.CenterStart)
                            .widthIn(max = (barMaxWidth - 210.dp).coerceAtLeast(130.dp))
                            .graphicsLayer {
                                val pair = titleInnerTransform(tbMode.value, tbClock.value * 550f)
                                alpha = pair.first
                                translationX = pair.second * pxPerDp
                            }
                            .padding(start = safeStart + 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        TclIconButton(
                            TclIcons.arrow_left,
                            28.dp,
                            17.dp,
                            TclColors.AccentPale3,
                            onClick = onBack
                        )
                        TclText(
                            shownInnerTitle,
                            15f,
                            TclColors.AccentPale3,
                            modifier = Modifier.graphicsLayer { alpha = innerTextAlpha.value },
                            maxLines = 1
                        )
                    }
                }

                Row(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (top.tcraft.launcher.MusicPlayer.available > 0) {
                        TclIconButton(
                            TclIcons.music,
                            28.dp,
                            16.dp,
                            if (top.tcraft.launcher.MusicPlayer.playing) TclColors.Accent else Color.White,
                            onClick = onMusic
                        )
                    }
                    TclIconButton(TclIcons.search, 28.dp, 16.dp, Color.White, onClick = onSearch)
                    TclIconButton(TclIcons.languages, 28.dp, 17.dp, Color.White, onClick = onLanguage)
                    TclIconButton(TclIcons.minus, 28.dp, 16.dp, Color.White, onClick = onMinimize)
                    TclIconButton(TclIcons.x, 28.dp, 16.dp, Color.White, onClick = onClose)
                }
            }
        }
        }
        }
    }
}

@Composable
private fun TinyTitleBar(
    inSub: Boolean,
    subTitle: String,
    route: String,
    baseHeight: Dp,
    safeStart: Dp,
    safeEnd: Dp,
    logoAlpha: Float,
    onBack: () -> Unit,
    onTab: (String) -> Unit,
    onAccount: () -> Unit,
    onSearch: () -> Unit,
    onMusic: () -> Unit,
    onLanguage: () -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = safeStart, end = safeEnd)
    ) {
        Row(
            Modifier.fillMaxWidth().height(baseHeight).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
                if (!inSub) {
                    if (LauncherPrefs.logoType != 0) {
                        Box(Modifier.alpha(logoAlpha)) {
                            if (LauncherPrefs.logoType == 3) {
                                TclPic(R.drawable.logo, 22.dp)
                            } else {
                                TclText(
                                    if (LauncherPrefs.logoType == 2) LauncherPrefs.logoText else "TCL",
                                    15f,
                                    Color.White,
                                    FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    if (LauncherPrefs.accountBadge) {
                        AccountBadge(AccountStore.current, onAccount, showName = false)
                    }
                }
                Spacer(Modifier.weight(1f))
            if (top.tcraft.launcher.MusicPlayer.available > 0) {
                TclIconButton(
                    TclIcons.music,
                    26.dp,
                    15.dp,
                    if (top.tcraft.launcher.MusicPlayer.playing) TclColors.Accent else Color.White,
                    onClick = onMusic
                )
            }
            TclIconButton(TclIcons.search, 26.dp, 15.dp, Color.White, onClick = onSearch)
            TclIconButton(TclIcons.languages, 26.dp, 16.dp, Color.White, onClick = onLanguage)
            TclIconButton(TclIcons.minus, 26.dp, 15.dp, Color.White, onClick = onMinimize)
            TclIconButton(TclIcons.x, 26.dp, 15.dp, Color.White, onClick = onClose)
        }
        Row(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (inSub) {
                TclIconButton(TclIcons.arrow_left, 26.dp, 15.dp, Color.White, onClick = onBack)
                Spacer(Modifier.width(4.dp))
                TclText(subTitle, 14f, Color.White, FontWeight.SemiBold, Modifier.weight(1f), 1)
            } else {
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    visibleMainTabs().forEach { (key, label, icon) ->
                        TitleTab(
                            label,
                            icon,
                            navHighlight(route) == key,
                            compact = true,
                            iconOnly = true
                        ) { onTab(key) }
                    }
                }
            }
        }
    }
}

private data class SearchHit(
    val title: String,
    val sub: String,
    val icon: Int,
    // Chinese source terms whose active translation is also matched, same
    // six-column idea as the desktop search index.
    val extra: List<String> = emptyList(),
    // Display columns, like desktop entries[4]/[5]: translated composites
    // are built once so English / Traditional results show translated text.
    val displayTitle: String = title,
    val displaySub: String = sub,
    // Must stay last: every call site uses the trailing-lambda syntax.
    val action: () -> Unit
)

@Composable
private fun SearchOverlay(
    open: Boolean,
    instances: List<Instance>,
    onClose: () -> Unit,
    onOpenMain: (String) -> Unit,
    onOpenVersions: () -> Unit,
    onOpenInstance: (Instance) -> Unit,
    onOpenSettingsSection: (String) -> Unit,
    onOpenOtherSection: (String) -> Unit,
    onOpenDownloadCategory: (String) -> Unit,
    onOpenInstanceSection: (String) -> Unit,
    onLaunchGame: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenAccount: () -> Unit,
    onRunPluginCommand: (top.tcraft.launcher.PortablePlugin, top.tcraft.launcher.PortableCommand) -> Unit
) {
    var rendered by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val layerAlpha = remember { androidx.compose.animation.core.Animatable(0f) }
    val cardAlpha = remember { androidx.compose.animation.core.Animatable(0f) }
    val cardScale = remember { androidx.compose.animation.core.Animatable(0.96f) }
    val cardY = remember { androidx.compose.animation.core.Animatable(8f) }

    LaunchedEffect(open) {
        if (open) {
            rendered = true
            layerAlpha.snapTo(0f)
            cardAlpha.snapTo(0f)
            cardScale.snapTo(0.96f)
            cardY.snapTo(8f)
            launch {
                layerAlpha.animateTo(
                    1f,
                    tween(animDuration(120, LauncherPrefs.animSpeed), easing = androidx.compose.animation.core.LinearEasing)
                )
            }
            launch {
                cardAlpha.animateTo(1f, tween(animDuration(180, LauncherPrefs.animSpeed), easing = EaseOutCss))
            }
            launch {
                cardScale.animateTo(1f, tween(animDuration(180, LauncherPrefs.animSpeed), easing = EaseOutCss))
            }
            launch {
                cardY.animateTo(0f, tween(animDuration(180, LauncherPrefs.animSpeed), easing = EaseOutCss))
            }
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
        } else if (rendered) {
            layerAlpha.animateTo(
                0f,
                tween(animDuration(120, LauncherPrefs.animSpeed), easing = androidx.compose.animation.core.LinearEasing)
            )
            rendered = false
        }
    }

    val hiddenLaunch = LauncherPrefs.settingBool("UiHiddenLaunch", false)
    val hiddenInstance = LauncherPrefs.settingBool("UiHiddenInstance", false)
    val hiddenDownload = LauncherPrefs.settingBool("UiHiddenDownload", false)
    val hiddenLink = LauncherPrefs.settingBool("UiHiddenLink", false)
    val hiddenOther = LauncherPrefs.settingBool("UiHiddenOther", false)
    val hideSelect = LauncherPrefs.settingBool("UiHiddenFunctionSelect", false)
    val hideSetup = LauncherPrefs.settingBool("UiHiddenPageSetup", false)
    val hideSetupLaunch = LauncherPrefs.settingBool("UiHiddenSetupLaunch", false)
    val hideSetupLink = LauncherPrefs.settingBool("UiHiddenSetupLink", false)
    val hideSetupUi = LauncherPrefs.settingBool("UiHiddenSetupUi", false)
    val hideSetupSystem = LauncherPrefs.settingBool("UiHiddenSetupSystem", false)
    val hideAbout = LauncherPrefs.settingBool("UiHiddenOtherAbout", false)
    val hideModUpdate = LauncherPrefs.settingBool("UiHiddenFunctionModUpdate", false)
    val portablePlugins = PortablePlugins.plugins
    val langRevisionForEntries = Lang.version
    val entries = remember(
        instances, hiddenLaunch, hiddenInstance, hiddenDownload, hiddenLink,
        hiddenOther, hideSelect, hideSetup,
        hideSetupLaunch, hideSetupLink, hideSetupUi, hideSetupSystem, hideAbout, hideModUpdate,
        portablePlugins, langRevisionForEntries
    ) {
        buildList {
        // Desktop builds a translated settings prefix plus the term.
        val settingsPrefix = Lang.translate("设置 -") + " "
        if (!hiddenLaunch) add(SearchHit("启动", "主页", TclIcons.play) { onOpenMain("launch") })
        if (!hideSelect) add(SearchHit("版本选择", "启动 → 版本选择", TclIcons.layers) { onOpenVersions() })
        if (!hiddenInstance) add(SearchHit("实例", "实例管理", TclIcons.box) { onOpenMain("instance") })
        if (!hiddenDownload) add(SearchHit("下载", "原版游戏与社区资源", TclIcons.download) { onOpenMain("download") })
        if (!hiddenLink) add(SearchHit("联机", "Terracotta 虚拟局域网", TclIcons.globe) { onOpenMain("link") })
        if (!hiddenOther) add(SearchHit("更多", "关于、新闻与实用工具", TclIcons.layers) { onOpenMain("other") })
        add(SearchHit("启动游戏", "启动当前实例", TclIcons.play) { onLaunchGame() })
        add(SearchHit("启动", "主页", TclIcons.play) { onOpenMain("launch") })
        add(SearchHit("版本选择", "启动 → 版本选择", TclIcons.layers) { onOpenVersions() })
        add(SearchHit("实例", "实例管理", TclIcons.box) { onOpenMain("instance") })
        add(SearchHit("下载", "原版游戏与社区资源", TclIcons.download) { onOpenMain("download") })
        add(SearchHit("联机", "Terracotta 虚拟局域网", TclIcons.globe) { onOpenMain("link") })
        add(SearchHit("更多", "关于、新闻与实用工具", TclIcons.layers) { onOpenMain("other") })
        add(SearchHit("检查更新", "启动器更新", TclIcons.refresh_cw) { onCheckUpdate() })
        if (!hiddenLink) {
            add(SearchHit("创建房间", "联机", TclIcons.create_room) { onOpenMain("link") })
            add(SearchHit("加入房间", "联机", TclIcons.join_room) { onOpenMain("link") })
        }
        if (!hiddenInstance) {
            add(SearchHit("导入整合包", "实例", TclIcons.package_plus) { onOpenMain("instance") })
            add(SearchHit("添加游戏目录", "实例", TclIcons.folder_plus) { onOpenMain("instance") })
        }
        add(SearchHit("更换皮肤", "账户管理", TclIcons.shirt) { onOpenAccount() })
        add(SearchHit("账户管理", "添加或切换账户", TclIcons.user) { onOpenAccount() })
        add(SearchHit("任务管理", "下载与安装任务", TclIcons.layout_list) { onOpenOtherSection("tasks") })
        if (!hiddenOther) {
            add(SearchHit("新闻", "更多 → Minecraft 新闻", TclIcons.newspaper) { onOpenOtherSection("news") })
            add(SearchHit("实用工具", "更多 → 实用工具", TclIcons.tool_case) { onOpenOtherSection("tools") })
            if (Lang.activeMode() != 1) add(SearchHit("中文引擎", "更多 → 中文引擎", TclIcons.languages) { onOpenOtherSection("engine") })
            add(SearchHit("插件", "更多 → 插件", TclIcons.puzzle) { onOpenOtherSection("plugins") })
            add(SearchHit("今日人品", "实用工具", TclIcons.coffee) { onOpenOtherSection("tools") })
            if (!hideAbout) {
                add(SearchHit("关于", "更多 → 关于", TclIcons.info) { onOpenOtherSection("about") })
                add(SearchHit("法律声明", "关于", TclIcons.scroll) { onOpenOtherSection("about") })
                add(SearchHit("开源地址", "关于", TclIcons.git_pull_request_arrow) { onOpenOtherSection("about") })
                add(SearchHit("参考与致谢", "关于", TclIcons.heart) { onOpenOtherSection("about") })
            }
        }
        add(SearchHit("原版游戏", "下载 → 原版游戏", TclIcons.box) { onOpenDownloadCategory("原版游戏") })
        listOf("Mod", "整合包", "数据包", "资源包", "光影包", "世界", "收藏夹").forEach { category ->
            add(SearchHit(category, "下载 → $category", TclIcons.download) {
                onOpenDownloadCategory(category)
            })
        }
        instances.forEach { instance ->
            add(SearchHit(instance.name, "实例 · ${instance.version}", TclIcons.box) {
                onOpenInstance(instance)
            })
        }
        val instanceSections = listOf(
            "概览" to "overview", "游戏选项" to "options", "设置" to "settings", "更新" to "updates",
            "模组" to "mods", "资源包" to "resourcepacks", "光影包" to "shaders",
            "存档" to "saves", "数据包" to "savesdatapack", "截图" to "screenshots",
            "原理图" to "schematics", "嵌套依赖" to "jarinjar", "整合包清单" to "complist",
            "服务器" to "server", "诊断" to "diagnostics", "历史" to "history", "导出" to "export"
        )
        instanceSections.forEach { (label, key) ->
            if (key == "updates" && hideModUpdate) return@forEach
            add(SearchHit("实例 - $label", "版本设置", TclIcons.settings) {
                onOpenInstanceSection(key)
            })
        }
        val setup = listOf(
            "启动" to "launch", "联机" to "link", "个性化" to "ui", "系统" to "system",
            "手机" to "mobile", "运行环境" to "runtime", "Java" to "java", "日志" to "log",
            "存储与清理" to "cache", "网络" to "network", "更多" to "more"
        )
        if (!hideSetup) {
            setup.forEach { (label, section) ->
                if (setupSectionHidden(section)) return@forEach
                add(SearchHit(
                    "设置 - $label",
                    "设置",
                    TclIcons.settings,
                    displayTitle = settingsPrefix + Lang.translate(label)
                ) {
                    onOpenSettingsSection(section)
                })
            }
        }
        val settingNames = listOf(
            "启动选项" to "launch", "默认版本隔离" to "launch", "游戏窗口标题" to "launch",
            "内存分配" to "launch", "联机设置" to "link", "主题" to "ui", "背景图片" to "ui",
            "背景音乐" to "ui", "自定义字体" to "ui", "外观模式" to "ui", "动画速度" to "ui",
            "界面缩放" to "mobile", "屏幕方向" to "mobile", "全屏显示" to "mobile",
            "文件下载源" to "system", "HTTP 代理" to "network", "测试当前代理" to "network",
            "语言" to "system", "Java 运行时" to "java", "启动日志" to "log",
            "存储与清理" to "cache", "下载源测速" to "network", "数据备份" to "more",
            "社区" to "more", "中文引擎" to "engine"
        )
        settingNames.forEach { (label, section) ->
            if (hideSetup && section != "engine") return@forEach
            if (setupSectionHidden(section)) return@forEach
            if (section == "engine" && Lang.activeMode() == 1) return@forEach
            if (none { it.title == "设置 - $label" }) {
                add(SearchHit(
                    "设置 - $label",
                    "设置",
                    TclIcons.settings,
                    displayTitle = settingsPrefix + Lang.translate(label)
                ) {
                    if (section == "engine") onOpenOtherSection("engine") else onOpenSettingsSection(section)
                })
            }
        }
        // Desktop MainWindow.searchEntries registers every indexed term as a
        // settings entry. Mirror it so all setting items are reachable from
        // the bottom-bar search, with translated-text matching.
        if (!hideSetup) {
            val seen = HashSet<String>()
            this@buildList.forEach { seen.add(it.title) }
            SetupSearchIndex.TERMS.forEach { (section, label) ->
                if (setupSectionHidden(section)) return@forEach
                val title = "设置 - $label"
                if (!seen.add(title)) return@forEach
                val sectionName = SetupSearchIndex.sectionName(section)
                add(SearchHit(
                    title,
                    "设置 - $sectionName",
                    TclIcons.settings,
                    extra = listOf(label, sectionName),
                    displayTitle = settingsPrefix + Lang.translate(label),
                    displaySub = settingsPrefix + Lang.translate(sectionName)
                ) { onOpenSettingsSection(section) })
            }
            add(SearchHit(
                "性能模式",
                "游戏启动后关闭启动器",
                TclIcons.cpu,
                extra = listOf("性能模式", "游戏启动后关闭启动器")
            ) { onOpenSettingsSection("launch") })
        }
        // Desktop also registers plugin pages and commands. Mirror those
        // dynamic entries so installed plugins are searchable too.
        // The table trims keys, so build the trailing space explicitly.
        val pluginCommandPrefix = Lang.translate("插件命令 ·") + " "
        portablePlugins.forEach { plugin ->
            plugin.pages.forEach { page ->
                add(SearchHit(page.title, "插件页面", TclIcons.puzzle) {
                    onOpenOtherSection("plugin:${plugin.id}:${page.id}")
                })
            }
            plugin.commands.forEach { cmd ->
                add(SearchHit(cmd.name, pluginCommandPrefix + plugin.displayName, TclIcons.package_plus) {
                    onRunPluginCommand(plugin, cmd)
                })
            }
        }
        add(SearchHit("崩溃分析", "任务管理", TclIcons.layout_list) {
            onOpenOtherSection("tasks")
        })
        }
        .map { hit ->
            // Desktop entries[4]/[5] are translated title and subtitle for
            // every entry, not only the composed setting ones.
            hit.copy(
                displayTitle = if (hit.displayTitle != hit.title) hit.displayTitle else Lang.translate(hit.title),
                displaySub = if (hit.displaySub != hit.sub) hit.displaySub else Lang.translate(hit.sub)
            )
        }
    }

    if (!rendered) return
    // Reading Lang.version here subscribes to language changes, so translated
    // match text is recomputed when the active language switches.
    val langRevision = Lang.version
    val filtered = remember(query, entries, langRevision) {
        val q = query.trim()
        entries.filter {
            q.isEmpty() || it.title.contains(q, ignoreCase = true) || it.sub.contains(q, ignoreCase = true) ||
                it.displayTitle.contains(q, ignoreCase = true) || it.displaySub.contains(q, ignoreCase = true) ||
                SetupSearchIndex.matches(it.title, q) || SetupSearchIndex.matches(it.sub, q) ||
                it.extra.any { term -> SetupSearchIndex.matches(term, q) }
        }.take(30)
    }

    Box(
        Modifier
            .fillMaxSize()
            .zIndex(10f)
            .graphicsLayer { alpha = layerAlpha.value }
            .background(Color.Black.copy(alpha = 0.20f))
            .clickNoRipple { onClose() }
    ) {
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 70.dp)
                .widthIn(max = 430.dp)
                .fillMaxWidth(0.92f)
                .graphicsLayer {
                    alpha = cardAlpha.value
                    scaleX = cardScale.value
                    scaleY = cardScale.value
                    translationY = cardY.value * density
                }
                .shadow(
                    18.dp,
                    RoundedCornerShape(10.dp),
                    ambientColor = TclColors.Text.copy(alpha = 0.3f),
                    spotColor = TclColors.Text.copy(alpha = 0.3f)
                )
                .clip(RoundedCornerShape(10.dp))
                .background(TclColors.DialogBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp)
        ) {
            SearchField(query, "搜索页面、实例与设置", Modifier.fillMaxWidth(), height = 34.dp, focusRequester = focusRequester) {
                query = it
            }
            Spacer(Modifier.height(8.dp))
            if (filtered.isNotEmpty()) {
                val rows = filtered.size.coerceAtMost(7)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height((rows * 40 - 2).dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    filtered.forEach { hit ->
                        SearchRow(hit.displayTitle, hit.displaySub, hit.icon) {
                            onClose()
                            hit.action()
                        }
                    }
                }
            } else {
                TclText(
                    "没有匹配的结果",
                    12f,
                    TclColors.TextTertiary.copy(alpha = 0.7f),
                    modifier = Modifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchRow(title: String, hint: String, icon: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickNoRipple(onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TclIcon(icon, 16.dp, TclColors.Text)
        Spacer(Modifier.width(8.dp))
        // Display columns are already translated; avoid a second lookup.
        androidx.compose.material3.Text(
            title,
            Modifier.weight(1f),
            style = top.tcraft.launcher.ui.theme.tclText(12.5f, TclColors.Text),
            maxLines = 1
        )
        androidx.compose.material3.Text(
            hint,
            style = top.tcraft.launcher.ui.theme.tclText(10.5f, TclColors.TextTertiary),
            maxLines = 1
        )
    }
}

@Composable
private fun DialogHost() {
    val ui = LocalUi.current
    var rendered by remember { mutableStateOf<TclDialog?>(null) }
    var visible by remember { mutableStateOf(false) }
    val anim = rememberTclDialogAnim()

    LaunchedEffect(ui.dialog) {
        val next = ui.dialog
        if (next != null) {
            rendered = next
            visible = true
            anim.enter()
        } else if (rendered != null) {
            anim.exit()
            if (ui.dialog == null) {
                visible = false
                rendered = null
            }
        }
    }

    if (!visible && ui.dialog == null) return
    val dialog = rendered ?: return
    TclDialogOverlay(
        anim,
        Modifier.zIndex(20f),
        onDismiss = { if (ui.dialog != null) ui.close() }
    ) {
        val compact = maxWidth < 400.dp
        val customCard = dialog as? TclDialog.CustomCard
        val cardMaxHeight = minOf(maxHeight - if (compact) 16.dp else 24.dp, 620.dp)
        val cardRadius = RoundedCornerShape(if (customCard != null) 12.dp else 7.dp)
        Column(
            Modifier
                .widthIn(max = customCard?.maxWidth?.dp ?: 410.dp)
                .fillMaxWidth(if (compact) 0.96f else 0.92f)
                .heightIn(max = cardMaxHeight)
                .tclDialogTransform(anim)
                .shadow(
                    if (customCard != null) 22.dp else 20.dp,
                    cardRadius,
                    ambientColor = TclColors.Text.copy(alpha = 0.8f),
                    spotColor = TclColors.Text.copy(alpha = 0.8f)
                )
                .clip(cardRadius)
                .background(TclColors.DialogBg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {}
                .verticalScroll(rememberScrollState())
                .then(
                    if (customCard != null) {
                        Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 16.dp)
                    } else {
                        Modifier.padding(
                            start = if (compact) 14.dp else 22.dp,
                            end = if (compact) 14.dp else 22.dp,
                            top = if (compact) 16.dp else 22.dp,
                            bottom = if (compact) 14.dp else 18.dp
                        )
                    }
                )
        ) {
            when (dialog) {
                is TclDialog.CustomCard -> dialog.content { ui.close() }
                is TclDialog.AddAccount -> AddAccountDialog(ui)
                is TclDialog.MsLoginInfo -> MsLoginInfoDialog(ui)
                is TclDialog.OfflineLogin -> OfflineLoginDialog(ui)
                is TclDialog.YggdrasilLogin -> YggdrasilLoginDialog(ui, dialog.server)
                is TclDialog.NideLogin -> NideLoginDialog(ui)
                is TclDialog.Confirm -> ConfirmDialog(ui, dialog)
                is TclDialog.Input -> InputDialog(ui, dialog)
                is TclDialog.Info -> {
                    DialogTitle(dialog.title)
                    Spacer(Modifier.height(14.dp))
                    TclText(dialog.message, 12.5f, TclColors.TextSecondary, lineHeight = 19f)
                    Spacer(Modifier.height(14.dp))
                    DialogButtons {
                        TclButton("确定", TclButtonType.Theme, Modifier.height(34.dp)) { ui.close() }
                    }
                }
                is TclDialog.Choice -> {
                    DialogTitle(dialog.title)
                    Spacer(Modifier.height(10.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 160.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        dialog.options.forEachIndexed { index, option ->
                            val pick = {
                                dialog.onPick(index)
                                ui.close()
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(40.dp)
                                    .clickNoRipple { pick() },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TclRadio(index == dialog.selected, option) { pick() }
                            }
                            if (index != dialog.options.lastIndex) DividerLine()
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    DialogButtons {
                        TclButton("取消", TclButtonType.Normal, Modifier.height(34.dp)) { ui.close() }
                    }
                }
                is TclDialog.FileBrowser -> FileBrowserDialog(ui, dialog)
                is TclDialog.ErrorReport -> {
                    val clipboard = LocalClipboardManager.current
                    DialogTitle(dialog.title)
                    Spacer(Modifier.height(10.dp))
                    TclText(dialog.summary, 11.5f, TclColors.TextSecondary, lineHeight = 17f)
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(TclColors.fieldBg)
                            .border(1.dp, TclColors.AccentPale, RoundedCornerShape(6.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        // Raw report text must not go through Lang.translate.
                        androidx.compose.material3.Text(
                            text = dialog.detail,
                            style = top.tcraft.launcher.ui.theme.tclText(
                                10.5f, TclColors.Text, FontWeight.Normal, 16f
                            )
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    DialogButtons {
                        TclButton("关闭", TclButtonType.Normal, Modifier.height(34.dp)) { ui.close() }
                        TclButton("复制问题", TclButtonType.Normal, Modifier.height(34.dp)) {
                            clipboard.setText(AnnotatedString(dialog.detail))
                            ui.toast("已复制问题信息", "请发送给开发者")
                        }
                        TclButton("重试", TclButtonType.Highlight, Modifier.height(34.dp)) {
                            ui.close()
                            dialog.onRetry()
                        }
                    }
                }
                is TclDialog.GlueSettings -> GlueSettingsDialog(ui)
                is TclDialog.CrashReport -> {
                    val clipboard = LocalClipboardManager.current
                    DialogTitle("上次运行异常报告")
                    Spacer(Modifier.height(10.dp))
                    TclText(
                        "按主要问题、错误输出、启动阶段与日志末尾排列，可复制发给开发者排查。",
                        11.5f,
                        TclColors.TextSecondary,
                        lineHeight = 17f
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(TclColors.fieldBg)
                            .border(1.dp, TclColors.AccentPale, RoundedCornerShape(6.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        androidx.compose.material3.Text(
                            text = dialog.report,
                            style = top.tcraft.launcher.ui.theme.tclText(
                                10.5f, TclColors.Text, FontWeight.Normal, 16f
                            )
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    DialogButtons {
                        TclButton("关闭", TclButtonType.Normal, Modifier.height(34.dp)) { ui.close() }
                        TclButton("复制给开发者", TclButtonType.Highlight, Modifier.height(34.dp)) {
                            clipboard.setText(AnnotatedString(dialog.report))
                            ui.toast("已复制崩溃信息", "请发送给开发者")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegalDialog(onAccept: () -> Unit, onDecline: () -> Unit) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val anim = rememberTclDialogAnim()

    LaunchedEffect(Unit) { anim.enter() }

    fun closeThen(action: () -> Unit) {
        if (closing) return
        closing = true
        scope.launch {
            anim.exit()
            action()
        }
    }

    BackHandler(enabled = true) { }
    TclDialogOverlay(anim, Modifier.zIndex(30f)) {
        Column(
            Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(0.92f)
                .heightIn(max = maxHeight - 28.dp)
                .tclDialogTransform(anim)
                .shadow(
                    24.dp,
                    RoundedCornerShape(8.dp),
                    ambientColor = TclColors.Text.copy(alpha = 0.34f),
                    spotColor = TclColors.Text.copy(alpha = 0.34f)
                )
                .clip(RoundedCornerShape(8.dp))
                .background(TclColors.DialogBg)
                .verticalScroll(rememberScrollState())
                .padding(start = 26.dp, end = 26.dp, top = 24.dp, bottom = 22.dp)
        ) {
            TclText("欢迎使用 TCraft Launcher", 24f, TclColors.AccentDark, FontWeight.SemiBold, lineHeight = 30f)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(TclColors.AccentDark)
            )
            TclText(
                "首次使用前，请阅读并同意以下法律文档：",
                14f,
                TclColors.Text,
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                lineHeight = 21f
            )
            Row(
                Modifier.padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegalLink("用户协议") {
                    openBrowser(context, LauncherPrefs.TERMS_URL)
                }
                TclText("·", 14f, TclColors.TextTertiary.copy(alpha = 0.7f))
                LegalLink("隐私政策") {
                    openBrowser(context, LauncherPrefs.PRIVACY_URL)
                }
            }
            TclText(
                "点击链接会打开浏览器。不同意将立即退出启动器。",
                12.5f,
                TclColors.TextSecondary,
                lineHeight = 18f
            )
            TclText(
                "协议版本 ${LauncherPrefs.LEGAL_VERSION}",
                11.5f,
                TclColors.TextTertiary,
                modifier = Modifier.padding(top = 10.dp)
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
            ) {
                TclButton("不同意并退出", TclButtonType.Normal, Modifier.height(34.dp)) {
                    closeThen(onDecline)
                }
                TclButton("同意并继续", TclButtonType.Highlight, Modifier.height(34.dp)) {
                    closeThen(onAccept)
                }
            }
        }
    }
}

@Composable
private fun LegalLink(text: String, onClick: () -> Unit) {
    TclText(
        text,
        14f,
        TclColors.AccentDark,
        FontWeight.Medium,
        modifier = Modifier.clickNoRipple(onClick),
        maxLines = 1,
        decoration = TextDecoration.Underline
    )
}

private fun openBrowser(context: Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.onFailure {
        android.widget.Toast.makeText(context, top.tcraft.launcher.Lang.translate("无法打开浏览器"), android.widget.Toast.LENGTH_SHORT).show()
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun decodeWallpaperBitmap(context: Context, file: java.io.File): androidx.compose.ui.graphics.ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val metrics = context.resources.displayMetrics
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= metrics.widthPixels && bounds.outHeight / (sample * 2) >= metrics.heightPixels) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
    }
    return BitmapFactory.decodeFile(file.absolutePath, options)?.asImageBitmap()
}

private fun decodeBuiltinWallpaper(context: Context): androidx.compose.ui.graphics.ImageBitmap? {
    val res = context.resources
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeResource(res, R.drawable.wallpaper, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val metrics = res.displayMetrics
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= metrics.widthPixels && bounds.outHeight / (sample * 2) >= metrics.heightPixels) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
    }
    return BitmapFactory.decodeResource(res, R.drawable.wallpaper, options)?.asImageBitmap()
}
