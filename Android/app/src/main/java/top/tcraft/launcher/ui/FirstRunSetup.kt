package top.tcraft.launcher.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.tcraft.launcher.GameLauncher
import top.tcraft.launcher.GamePaths
import top.tcraft.launcher.InstanceStore
import top.tcraft.launcher.JreManager
import top.tcraft.launcher.LauncherPrefs
import top.tcraft.launcher.NativeGameLauncher
import top.tcraft.launcher.RendererPolicy
import top.tcraft.launcher.ui.components.DividerLine
import top.tcraft.launcher.ui.components.TclButton
import top.tcraft.launcher.ui.components.TclButtonType
import top.tcraft.launcher.ui.components.TclCheckbox
import top.tcraft.launcher.ui.components.TclRadio
import top.tcraft.launcher.ui.components.TclText
import top.tcraft.launcher.ui.theme.TclColors

@Composable
fun FirstRunSetup(
    onFinished: () -> Unit,
    onManualSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val selected = InstanceStore.selected
    val recommendedMajor = remember(selected?.name, selected?.version) {
        selected?.let { GameLauncher.requiredJavaMajor(context, it) } ?: 21
    }
    val nativeSupported = remember { NativeGameLauncher.isSupported(context) }
    val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
    val javaMajors = listOf(8, 17, 21, 25)

    var step by remember { mutableIntStateOf(0) }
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
        error = null
        message = "正在检查原生桥与 Java $javaMajor…"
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
                step = 2
            } else {
                error = problem
                message = "初始化未完成"
            }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .zIndex(40f)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0D1218), Color(0xFF18202A), Color(0xFF0F151C))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth(0.94f)
                .heightIn(max = maxHeight - 28.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFFFFFFFF))
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    TclText("初始化运行环境", 22f, TclColors.AccentDark, FontWeight.Bold, lineHeight = 28f)
                    TclText(
                        "首次启动先确认存储、Java 和图形后端，之后会自动进入启动页。",
                        12f,
                        TclColors.TextSecondary,
                        lineHeight = 18f
                    )
                }
                TclText("${(step + 1).coerceAtMost(3)} / 3", 11.5f, TclColors.TextTertiary)
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(TclColors.AccentDark)
            )
            Spacer(Modifier.height(16.dp))

            when (step) {
                0 -> {
                    SetupSectionTitle("设备与存储")
                    SetupStatusRow(
                        "设备架构",
                        "$abi · ${if (nativeSupported) "支持原生启动" else "不支持原生启动"}",
                        nativeSupported
                    )
                    DividerLine()
                    SetupStatusRow(
                        "原生桥 libfcl",
                        if (nativeSupported) "已打包并可加载" else "当前安装包没有对应架构的原生库",
                        nativeSupported
                    )
                    DividerLine()
                    SetupStatusRow("游戏目录", gameRootPath, true)
                    Spacer(Modifier.height(12.dp))
                    TclText("游戏存储位置", 12.5f, TclColors.Text, FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    TclRadio(!storageExternal, "应用内部存储") { chooseStorage(false) }
                    Spacer(Modifier.height(3.dp))
                    TclRadio(storageExternal, "应用外部存储（Android/data）") { chooseStorage(true) }
                    Spacer(Modifier.height(6.dp))
                    TclText(
                        "切换存储位置只影响新建实例，已有实例目录不会自动搬动。",
                        10.5f,
                        TclColors.TextTertiary,
                        lineHeight = 15f
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TclButton("稍后手动配置", TclButtonType.Normal, Modifier.height(34.dp)) {
                            onManualSettings()
                        }
                        Spacer(Modifier.weight(1f))
                        TclButton("下一步", TclButtonType.Highlight, Modifier.height(34.dp)) {
                            step = 1
                        }
                    }
                }

                1 -> {
                    SetupSectionTitle("Java 与图形后端")
                    TclText(
                        if (selected == null) "当前没有实例，先按 Java $recommendedMajor 准备运行环境。"
                        else "当前实例需要 Java $recommendedMajor，下面可以选择要预先准备的版本。",
                        11.5f,
                        TclColors.TextSecondary,
                        lineHeight = 17f
                    )
                    Spacer(Modifier.height(8.dp))
                    javaMajors.forEach { major ->
                        val path = JreManager.javaPath(context, major)
                        val installed = path.isFile
                        val bundled = JreManager.bundled(context, major)
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TclRadio(javaMajor == major, "Java $major") { javaMajor = major }
                            Spacer(Modifier.weight(1f))
                            TclText(
                                when {
                                    installed -> "已就绪"
                                    bundled -> "内置，初始化时解压"
                                    JreManager.remoteSupported(major) -> "需联网下载约 38 MB"
                                    else -> "当前包未内置"
                                },
                                10.5f,
                                if (installed) TclColors.Green else TclColors.TextTertiary
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    TclCheckbox(forceJava, "强制所有实例使用这个 Java（不推荐）") { forceJava = it }
                    Spacer(Modifier.height(12.dp))
                    TclText("图形后端", 12.5f, TclColors.Text, FontWeight.Medium)
                    RendererPolicy.GLOBAL_OPTIONS.forEach { option ->
                        val label = when (option) {
                            RendererPolicy.GL4ES -> "GL4ES（兼容优先）"
                            RendererPolicy.VGPU -> "VGPU（实验）"
                            else -> "MobileGlues（默认）"
                        }
                        TclRadio(renderer == option, label) { renderer = option }
                    }
                    Spacer(Modifier.height(6.dp))
                    TclText(
                        "MobileGlues 适用于 Minecraft 1.17 及以上；低版本会自动回退 GL4ES。",
                        10.5f,
                        TclColors.TextTertiary,
                        lineHeight = 15f
                    )
                    if (message.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        TclText(message, 11.5f, TclColors.TextSecondary, lineHeight = 16f)
                    }
                    error?.let {
                        Spacer(Modifier.height(6.dp))
                        TclText(it, 11.5f, TclColors.RedDark, lineHeight = 16f)
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TclButton("上一步", TclButtonType.Normal, Modifier.height(34.dp), enabled = !busy) {
                            step = 0
                        }
                        Spacer(Modifier.weight(1f))
                        TclButton("稍后手动配置", TclButtonType.Normal, Modifier.height(34.dp), enabled = !busy) {
                            LauncherPrefs.setSetting("LaunchAdvanceRenderer", renderer)
                            onManualSettings()
                        }
                        TclButton(
                            if (busy) "初始化中…" else "开始初始化",
                            TclButtonType.Highlight,
                            Modifier.height(34.dp),
                            enabled = !busy
                        ) {
                            LauncherPrefs.setSetting("LaunchAdvanceRenderer", renderer)
                            prepareRuntime()
                        }
                    }
                }

                else -> {
                    SetupSectionTitle("环境检查完成")
                    SetupStatusRow("设备架构", abi, nativeSupported)
                    DividerLine()
                    SetupStatusRow("游戏存储", gameRootPath, true)
                    DividerLine()
                    SetupStatusRow("Java $javaMajor", JreManager.javaPath(context, javaMajor).absolutePath, true)
                    DividerLine()
                    SetupStatusRow("图形后端", RendererPolicy.globalLabel(renderer), true)
                    DividerLine()
                    SetupStatusRow(
                        "Java 选择",
                        if (forceJava) "所有实例强制使用 Java $javaMajor" else "按实例版本自动选择",
                        !forceJava
                    )
                    Spacer(Modifier.height(12.dp))
                    TclText(
                        if (nativeSupported) "运行环境已就绪，可以开始下载或启动游戏。"
                        else "当前设备不支持 arm64 原生启动，仍可使用下载、实例和设置功能。",
                        11.5f,
                        if (nativeSupported) TclColors.TextSecondary else TclColors.RedDark,
                        lineHeight = 17f
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TclButton("完成", TclButtonType.Highlight, Modifier.height(34.dp)) {
                            onFinished()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupSectionTitle(text: String) {
    TclText(text, 13f, TclColors.Text, FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun SetupStatusRow(title: String, value: String, ok: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(3.5.dp))
                .background(if (ok) TclColors.Green else TclColors.RedDark)
        )
        Spacer(Modifier.width(8.dp))
        TclText(title, 12f, TclColors.Text, modifier = Modifier.width(104.dp), maxLines = 1)
        TclText(value, 11f, TclColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 2)
    }
}
