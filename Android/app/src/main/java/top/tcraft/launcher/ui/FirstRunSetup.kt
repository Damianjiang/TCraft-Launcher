package top.tcraft.launcher.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.GameLauncher
import top.tcraft.launcher.GamePaths
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.JreManager
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.NativeGameLauncher
import top.tcraft.launcher.R
import top.tcraft.launcher.RendererPolicy
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.GlassCard
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclCheckbox
import top.tcraft.launcher.ui.components.TclPic
import top.tcraft.launcher.ui.components.TclRadio
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.TclColors

@Composable
fun FirstRunSetup(
    onFinished: () -> Unit,
    onManualSettings: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val selected = InstanceStore.selected
    val recommendedMajor = remember(selected?.name, selected?.version) {
        selected?.let { GameLauncher.requiredJavaMajor(context, it) } ?: 21
    }
    val nativeSupported = remember { NativeGameLauncher.isSupported(context) }
    val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()

    var storageExternal by remember { mutableStateOf(GamePaths.isExternal(context)) }
    var gameRootPath by remember { mutableStateOf(GamePaths.root(context).absolutePath) }
    var javaMajor by remember { mutableIntStateOf(recommendedMajor) }
    var renderer by remember {
        mutableIntStateOf(
            LauncherPrefs.settingInt("LaunchAdvanceRenderer", RendererPolicy.MOBILE_GLUES)
                .takeIf { it in RendererPolicy.GLOBAL_OPTIONS }
                ?: RendererPolicy.MOBILE_GLUES
        )
    }
    var forceJava by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var javaInstallingMajor by remember { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun chooseStorage(external: Boolean) {
        if (external) {
            if (!GamePaths.externalAvailable(context)) {
                error = "当前设备没有可用的应用外部存储目录"
                return
            }
            val target = GamePaths.externalRoot(context)
            if (target.mkdirs() || target.isDirectory) {
                LauncherPrefs.setSetting("GameRoot", target.absolutePath)
                storageExternal = true
                gameRootPath = target.absolutePath
                error = null
            } else {
                error = "无法创建外部游戏目录：${target.absolutePath}"
            }
        } else {
            LauncherPrefs.setSetting("GameRoot", "")
            storageExternal = false
            gameRootPath = GamePaths.root(context).absolutePath
            error = null
        }
    }

    fun prepareRuntime() {
        if (busy) return
        busy = true
        ready = false
        error = null
        message = "正在检查原生桥与 Java $javaMajor…"
        LauncherPrefs.setSetting("LaunchAdvanceRenderer", renderer)
        scope.launch {
            val problem = withContext(Dispatchers.IO) {
                NativeGameLauncher.prepare(context, javaMajor) { progress ->
                    scope.launch { message = progress }
                }
            }
            busy = false
            if (problem == null) {
                val javaPath = JreManager.javaPath(context, javaMajor)
                LauncherPrefs.setSetting("JavaDefaultPath", javaPath.absolutePath)
                LauncherPrefs.setSetting("LaunchJavaPath", if (forceJava) javaPath.absolutePath else "")
                message = "运行环境已就绪：Java $javaMajor 与原生库均可用"
                ready = true
            } else {
                error = problem
                message = "初始化未完成"
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0D1218), Color(0xFF1A232D), Color(0xFF0F151C))
                )
            )
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TclPic(R.drawable.logo, 30.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    TclText("初始化运行环境", 21f, Color.White, FontWeight.Bold, lineHeight = 26f)
                    TclText(
                        "先准备存储、Java 和图形后端，完成后进入启动页。",
                        11f,
                        Color.White.copy(alpha = 0.72f),
                        lineHeight = 16f
                    )
                }
                TclText(if (ready) "已就绪" else "首次启动", 10.5f, Color.White.copy(alpha = 0.62f))
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 8.dp)
                ) {
                    GlassCard(title = "设备与存储") {
                        SetupInfoRow(
                            "设备架构",
                            "$abi · ${if (nativeSupported) "支持原生启动" else "不支持原生启动"}",
                            nativeSupported
                        )
                        DividerLine()
                        SetupInfoRow(
                            "原生桥 libfcl",
                            if (nativeSupported) "已打包并可加载" else "当前安装包没有对应架构的原生库",
                            nativeSupported
                        )
                        DividerLine()
                        SetupInfoRow("游戏目录", gameRootPath, true)
                        Spacer(Modifier.height(10.dp))
                        TclRadio(!storageExternal, "应用内部存储") { chooseStorage(false) }
                        Spacer(Modifier.height(2.dp))
                        TclRadio(storageExternal, "应用外部存储（Android/data）") { chooseStorage(true) }
                        Spacer(Modifier.height(4.dp))
                        TclText(
                            "切换存储位置只影响新建实例，已有实例目录不会自动搬动。",
                            10.5f,
                            TclColors.TextTertiary,
                            lineHeight = 15f
                        )
                    }
                    Spacer(Modifier.height(12.dp))

                    GlassCard(title = "Java 运行时") {
                        TclText(
                            if (selected == null) "当前没有实例，先按 Java $recommendedMajor 准备运行环境。"
                            else "当前实例需要 Java $recommendedMajor，可以预先准备其他版本。",
                            11.5f,
                            TclColors.TextSecondary,
                            lineHeight = 17f
                        )
                        Spacer(Modifier.height(4.dp))
                        listOf(8, 17, 21, 25).forEachIndexed { index, major ->
                            val path = JreManager.javaPath(context, major)
                            val installed = path.isFile
                            val bundled = JreManager.bundled(context, major)
                            val status = when {
                                installed -> "已安装"
                                bundled -> "内置，安装时解压"
                                JreManager.remoteSupported(major) -> "需联网下载"
                                else -> "当前包未内置"
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TclRadio(javaMajor == major, "Java $major") {
                                    javaMajor = major
                                    ready = false
                                    error = null
                                }
                                Spacer(Modifier.weight(1f))
                                TclText(
                                    status,
                                    10.5f,
                                    if (installed) TclColors.Green else TclColors.TextTertiary
                                )
                                Spacer(Modifier.width(6.dp))
                                TclButton(
                                    if (javaInstallingMajor == major) "安装中…" else if (installed) "重新安装" else "安装",
                                    TclButtonType.Normal,
                                    Modifier.height(24.dp),
                                    enabled = javaInstallingMajor == 0 && (!installed || bundled || JreManager.remoteSupported(major))
                                ) {
                                    javaInstallingMajor = major
                                    message = "正在准备 Java $major…"
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) {
                                            JreManager.ensure(context, major) { progress ->
                                                scope.launch { message = progress }
                                            }
                                        }
                                        javaInstallingMajor = 0
                                        message = if (ok) {
                                            "Java $major 已安装：${JreManager.javaPath(context, major).absolutePath}"
                                        } else {
                                            "Java $major 安装失败"
                                        }
                                    }
                                }
                            }
                            if (index != 3) DividerLine()
                        }
                        TclCheckbox(forceJava, "强制所有实例使用这个 Java（不推荐）") { forceJava = it }
                    }
                    Spacer(Modifier.height(12.dp))

                    GlassCard(title = "图形后端") {
                        RendererPolicy.GLOBAL_OPTIONS.forEach { option ->
                            TclRadio(renderer == option, RendererPolicy.globalLabel(option)) {
                                renderer = option
                                LauncherPrefs.setSetting("LaunchAdvanceRenderer", option)
                                ready = false
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        TclText(
                            "MobileGlues 适用于 Minecraft 1.17 及以上；低版本会自动回退 GL4ES。渲染器的详细参数可在“设置 → 运行环境 → MobileGlues 设置”中调整，改动会自动保存。",
                            10.5f,
                            TclColors.TextTertiary,
                            lineHeight = 16f
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xE60D1218))
                    .padding(horizontal = 22.dp, vertical = 12.dp)
            ) {
                if (message.isNotBlank()) {
                    TclText(
                        message,
                        11f,
                        if (ready) TclColors.Green else Color.White.copy(alpha = 0.72f),
                        lineHeight = 16f
                    )
                }
                error?.let {
                    Spacer(Modifier.height(4.dp))
                    TclText(it, 11f, TclColors.Red, lineHeight = 16f)
                }
                if (message.isNotBlank() || error != null) Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    TclButton(
                        "稍后手动配置",
                        TclButtonType.Normal,
                        Modifier.weight(1f).height(36.dp),
                        enabled = !busy
                    ) {
                        onManualSettings()
                    }
                    TclButton(
                        if (busy) "正在准备…" else if (ready) "进入启动器" else "初始化运行环境",
                        TclButtonType.Highlight,
                        Modifier.weight(1f).height(36.dp),
                        enabled = !busy
                    ) {
                        if (ready) onFinished() else prepareRuntime()
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupInfoRow(title: String, value: String, ok: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(7.dp)
                .height(7.dp)
                .background(if (ok) TclColors.Green else TclColors.RedDark, androidx.compose.foundation.shape.CircleShape)
        )
        Spacer(Modifier.width(8.dp))
        TclText(title, 12f, TclColors.Text, modifier = Modifier.width(112.dp), maxLines = 1)
        TclText(value, 11f, TclColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 2)
    }
}
