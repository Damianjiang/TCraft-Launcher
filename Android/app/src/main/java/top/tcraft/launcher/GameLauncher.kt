package top.tcraft.launcher

import android.content.Context
import top.tcraft.launcher.ui.components.RemoteIcons
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

object GameLauncher {
    const val EXTRA_GAME_EXIT = "game_exit"

    private val launchLock = Any()
    private val launching = AtomicBoolean(false)
    val isLaunching: Boolean get() = launching.get()

    @Volatile
    var runningInstance: String? = null
        private set
    @Volatile
    var lastStatus: String = ""
        private set

    @Volatile
    private var runningProcess: Process? = null

    fun requiredJavaMajor(context: Context, instance: top.tcraft.launcher.model.Instance): Int =
        runCatching {
            requiredJavaMajor(loadVersionWithInheritance(File(instance.gameDir), instance.version))
        }.getOrDefault(21)

    fun preflight(
        context: Context,
        instance: top.tcraft.launcher.model.Instance,
        merged: org.json.JSONObject? = null,
        javaMajor: Int? = null
    ): String? {
        if (!NativeGameLauncher.isSupported(context)) return "当前设备缺少 arm64 原生运行库，无法启动游戏"
        val loginRequirement = InstanceConfig.loginRequire(instance.name)
        if (loginRequirement > 0) {
            val account = AccountStore.current
            val allowed = when (loginRequirement) {
                1 -> account != null && account.online && account.userType == "microsoft"
                2 -> account != null && (account.userType == "nide" || (account.userType == "legacy" && account.online))
                else -> account != null && account.online
            }
            if (!allowed) {
                return when (loginRequirement) {
                    1 -> "该实例要求正版登录，请先在账号页切换为正版账户"
                    2 -> "该实例要求第三方登录，请先在账号页切换为第三方账户"
                    else -> "该实例不允许离线登录，请先在账号页切换为在线账户"
                }
            }
        }
        if (instance.gameDir.isBlank()) return "当前实例还没有本地游戏目录，请先在下载页安装一个版本"
        val gameRoot = File(instance.gameDir)
        if (!gameRoot.isDirectory) return "实例目录不存在：${instance.gameDir}"
        val versionDir = File(gameRoot, "versions/${instance.version}")
        val versionJson = File(versionDir, "${instance.version}.json")
        if (!versionJson.isFile) return "缺少版本 JSON，请重新下载"
        if (!File(versionDir, "${instance.version}.jar").isFile) {
            val parent = runCatching {
                JSONObject(versionJson.readText()).optString("inheritsFrom")
            }.getOrNull().orEmpty()
            if (parent.isBlank() || !File(gameRoot, "versions/$parent/$parent.jar").isFile) {
                return "缺少客户端 JAR，请重新下载"
            }
        }
        val mergedJson = merged ?: loadVersionWithInheritance(gameRoot, instance.version)
            ?: return "版本 JSON 无法解析"
        val missing = missingLibraries(mergedJson, gameRoot)
        if (missing.isNotEmpty()) {
            val sample = missing.take(2).joinToString("、")
            return "缺少 ${missing.size} 个运行库（$sample 等），请在下载页重新安装该版本"
        }
        val indexId = mergedJson.optJSONObject("assetIndex")?.optString("id").orEmpty()
        if (indexId.isNotBlank() && !File(gameRoot, "assets/indexes/$indexId.json").isFile) {
            return "缺少资源索引 $indexId.json，请重新下载该版本"
        }
        val runtimeError = runCatching { NativeGameLauncher.ensureRuntimeAssets(context) }.exceptionOrNull()
        if (runtimeError != null) {
            return "运行库解压失败：${runtimeError.message ?: runtimeError.javaClass.simpleName}"
        }
        if (!File(context.filesDir, "runtime/game/MioLaunchWrapper.jar").isFile ||
            !File(context.filesDir, "runtime/lwjgl/lwjgl.jar").isFile
        ) {
            return "运行库解压不完整，请重新安装启动器"
        }
        val configuredJava = InstanceConfig.javaPath(instance.name).ifBlank {
            LauncherPrefs.settingString("LaunchJavaPath")
        }
        if (configuredJava.isNotBlank() && !JreManager.isComplete(File(configuredJava))) {
            return "指定的 Java 路径不可用或文件不完整：$configuredJava"
        }
        if (configuredJava.isBlank()) {
            val major = javaMajor ?: requiredJavaMajor(context, instance)
            val auto = JreManager.javaPath(context, major)
            if (!JreManager.isComplete(auto)) return "Java $major 运行时尚未就绪，启动时会自动下载并解压"
        }
        return null
    }

    fun resume(context: Context): Boolean {
        if (!GameRunState.isRunning(context)) return false
        val intent = android.content.Intent(context, GameActivity::class.java)
        intent.addFlags(
            android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        )
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun launch(
        context: Context,
        instance: top.tcraft.launcher.model.Instance,
        extraArgs: List<String> = emptyList(),
        onProgress: (String) -> Unit = {},
        onResult: (String?, String) -> Unit
    ) {
        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        if (GameRunState.isRunning(context.applicationContext)) {
            // 已经在运行：立即回调，避免调用方一直停在「正在启动游戏」。
            mainHandler.post { onResult(null, "") }
            return
        }
        if (!launching.compareAndSet(false, true)) {
            mainHandler.post { onResult(null, "") }
            return
        }
        val finishResult: (String?, String) -> Unit = { error, log ->
            launching.set(false)
            onResult(error, log)
        }
        // 同一阶段的数字变化（如 12/340）做节流，跨阶段立即刷新，保证进度文字始终跟着流程走。
        val progressTimes = java.util.concurrent.atomic.AtomicLong(0L)
        val progressTexts = java.util.concurrent.atomic.AtomicReference("")
        val emit: (String) -> Unit = { text ->
            val clean = text.trim()
            if (clean.isNotEmpty()) {
                val now = android.os.SystemClock.uptimeMillis()
                val lastAt = progressTimes.get()
                val lastText = progressTexts.get()
                val sameStage = lastText.isNotEmpty() &&
                    lastText.replace(Regex("[0-9]+"), "#") == clean.replace(Regex("[0-9]+"), "#")
                if (!sameStage || now - lastAt >= 150L) {
                    progressTexts.set(clean)
                    progressTimes.set(now)
                    mainHandler.post { onProgress(clean) }
                }
            }
        }
        Thread {
            try {
                val appContext = context.applicationContext
                val root = File(instance.gameDir)
                emit("正在准备…")
                val major = requiredJavaMajor(appContext, instance)
                val account = AccountStore.current
                if (account != null && account.online) {
                    emit("正在刷新账号登录…")
                    val index = AccountStore.selected
                    val refreshed = runCatching { runBlocking { AuthService.refreshAccount(account) } }
                    if (refreshed.isFailure) {
                        val reason = when (account.userType) {
                            "microsoft" -> "微软登录状态已失效"
                            "legacy" -> "外置登录已失效"
                            "nide" -> "统一通行证登录已失效"
                            else -> "在线账户登录状态已失效"
                        }
                        mainHandler.post {
                            finishResult(
                                "$reason：${refreshed.exceptionOrNull()?.message ?: "请重新登录"}",
                                ""
                            )
                        }
                        return@Thread
                    }
                    AccountStore.replace(index, refreshed.getOrThrow())
                }
                runPreCommand(instance, emit)
                val manualPath = InstanceConfig.javaPath(instance.name).ifBlank {
                    LauncherPrefs.settingString("LaunchJavaPath")
                }.trim()
                val manual = File(manualPath)
                if (manualPath.isNotBlank() && !JreManager.isComplete(manual)) {
                    mainHandler.post {
                        finishResult("指定的 Java 路径不可用或文件不完整：$manualPath", "")
                    }
                } else {
                    if (manualPath.isBlank()) emit("正在准备 Java 运行时…")
                    val ready = (manualPath.isNotBlank() && manual.isFile) || ensureJavaForLaunch(appContext, major, emit)
                    if (!ready) {
                        mainHandler.post {
                            finishResult("Java $major 还没下载好，请到设置 → Java 重新下载", "")
                        }
                    } else {
                        launchInternal(appContext, instance, major, extraArgs, { error, log ->
                            mainHandler.post {
                                finishResult(error, log)
                            }
                        }, emit)
                    }
                }
            } catch (t: Throwable) {
                launching.set(false)
                AppLog.log("GameLauncher", "启动线程异常：${t.javaClass.simpleName} ${t.message ?: ""}")
                mainHandler.post {
                    finishResult("启动失败：${t.message ?: t.javaClass.simpleName}", "")
                }
            }
        }.apply { isDaemon = true; name = "tcl-runtime" }.start()
    }

    private fun ensureJavaForLaunch(
        context: Context,
        major: Int,
        onProgress: (String) -> Unit = {}
    ): Boolean {
        JreManager.ensurePostProcessing(context, major)
        if (JreManager.installed(context, major)) return true
        InstallManager.startJava(context, major)
        var lastText = ""
        val deadline = System.currentTimeMillis() + 30L * 60L * 1000L
        while (System.currentTimeMillis() < deadline) {
            if (JreManager.installed(context, major)) return true
            val task = InstallManager.tasks.lastOrNull { it.javaMajor == major }
            if (task != null) {
                lastStatus = task.status
                if (task.state == InstallManager.STATE_FAILED || task.state == InstallManager.STATE_CANCELLED) return false
                val percent = (task.progress * 100f).toInt()
                val status = task.status.ifBlank { "正在准备 Java 运行时…" }
                val text = if (percent in 1..99 && !status.contains('%')) "$status $percent%" else status
                if (text != lastText) {
                    lastText = text
                    onProgress(text)
                }
            }
            Thread.sleep(400L)
        }
        return JreManager.installed(context, major)
    }

    private fun launchWidth(context: Context, name: String): Int =
        if (GameMenuOptions.bool(context, GameMenuOptions.FORCE_RESOLUTION))
            GameMenuOptions.int(context, GameMenuOptions.FORCE_RESOLUTION_WIDTH, 1920)
        else InstanceConfig.width(name)

    private fun launchHeight(context: Context, name: String): Int =
        if (GameMenuOptions.bool(context, GameMenuOptions.FORCE_RESOLUTION))
            GameMenuOptions.int(context, GameMenuOptions.FORCE_RESOLUTION_HEIGHT, 1080)
        else InstanceConfig.height(name)

    private fun launchInternal(
        context: Context,
        instance: top.tcraft.launcher.model.Instance,
        javaMajor: Int,
        extraArgs: List<String>,
        onResult: (String?, String) -> Unit,
        onProgress: (String) -> Unit
    ) {
        UpdateCenter.suspendForGame()
        if (InstanceConfig.optimizeRam(instance.name)) RemoteIcons.clearMemory()
        val repairRoot = File(instance.gameDir)
        val repairJson = loadVersionWithInheritance(repairRoot, instance.version)
        if (repairJson != null &&
            VersionRepository.repairRequired(repairRoot, instance.version, repairJson)
        ) {
            onProgress("正在检查游戏文件…")
            runCatching {
                runBlocking {
                    VersionRepository.repairGameFiles(
                        repairRoot,
                        instance.version,
                        repairJson,
                        onProgress = { text -> onProgress(text) }
                    )
                }
            }
        }
        onProgress("正在校验运行环境…")
        val problem = preflight(context, instance, repairJson, javaMajor)
        if (problem != null) {
            onResult(problem, "")
            return
        }
        synchronized(launchLock) {
            if (runningInstance != null && !GameRunState.isRunning(context)) {
                runningInstance = null
                GameRunState.clear(context)
            }
            if (runningInstance != null || GameRunState.isRunning(context)) {
                AppLog.log("GameLauncher", "忽略重复启动请求：${runningInstance ?: GameRunState.instanceName(context)}")
                onResult(null, "")
                return
            }
            if (GameRunState.marked(context)) GameRunState.clear(context)
        }
        val gameRoot = File(instance.gameDir)
        val dataRoot = InstancePaths.dataDir(instance)
        InstanceFiles.applyPreferredLanguage(instance)
        val versionDir = File(gameRoot, "versions/${instance.version}")
        val json = loadVersionWithInheritance(gameRoot, instance.version) ?: run {
            onResult("版本 JSON 无法解析", "")
            return
        }
        val parentVersion = runCatching {
            JSONObject(File(versionDir, "${instance.version}.json").readText()).optString("inheritsFrom")
        }.getOrDefault("")
        if (parentVersion.isNotBlank()) {
            val childJar = File(versionDir, "${instance.version}.jar")
            val parentJar = File(gameRoot, "versions/$parentVersion/$parentVersion.jar")
            if (!childJar.isFile && parentJar.isFile) {
                runCatching { parentJar.copyTo(childJar, overwrite = true) }
            }
        }
        val manualJava = InstanceConfig.javaPath(instance.name).ifBlank {
            LauncherPrefs.settingString("LaunchJavaPath")
        }
        val java = if (manualJava.isNotBlank() && File(manualJava).isFile) {
            manualJava
        } else {
            JreManager.javaPath(context, javaMajor).absolutePath
        }
        val actualJava = JavaRuntime.layout(java)?.home?.let { JavaRuntime.majorVersion(it) } ?: 0
        if (actualJava > 8 && actualJava < javaMajor) {
            onResult(
                "当前实例需要 Java $javaMajor，但选中的是 Java $actualJava，请在实例设置里更换 Java 运行时",
                ""
            )
            return
        }
        if (actualJava in 1..8 && javaMajor > 8) {
            onResult("当前实例需要 Java $javaMajor，但选中的是 Java $actualJava，请在实例设置里更换 Java 运行时", "")
            return
        }
        val mainClass = json.optString("mainClass")
        if (mainClass.isBlank()) {
            onResult("版本 JSON 缺少 mainClass", "")
            return
        }
        val libraries = ArrayList<String>()
        json.optJSONArray("libraries")?.let { array ->
            for (i in 0 until array.length()) {
                val library = array.optJSONObject(i) ?: continue
                if (!rulesAllow(library.optJSONArray("rules"))) continue
                val artifact = library.optJSONObject("downloads")?.optJSONObject("artifact")
                val path = artifact?.optString("path").orEmpty().ifBlank { GamePaths.mavenPath(library.optString("name")) }
                if (path.isNotBlank()) {
                    val file = File(gameRoot, "libraries/$path")
                    if (file.isFile) libraries.add(file.absolutePath)
                }
            }
        }
        val clientJarFile = File(versionDir, "${instance.version}.jar").takeIf { it.isFile }
            ?: parentVersion.takeIf { it.isNotBlank() }
                ?.let { File(gameRoot, "versions/$it/$it.jar") }?.takeIf { it.isFile }
            ?: File(versionDir, "${instance.version}.jar")
        val clientJar = clientJarFile.absolutePath
        libraries.add(clientJar)
        val classpath = libraries.joinToString(File.pathSeparator)
        onProgress("正在解压运行库…")
        val nativesError = runCatching { extractNatives(instance) }.exceptionOrNull()
        if (nativesError != null) {
            AppLog.log("Launcher", "extract natives failed: ${nativesError.stackTraceToString()}")
            onResult("原生运行库解压失败：${nativesError.message ?: nativesError.javaClass.simpleName}", "")
            return
        }
        val nativesDir = File(versionDir, "natives").absolutePath

        val assetIndex = json.optJSONObject("assetIndex")?.optString("id").orEmpty()
        val account = AccountStore.current
        val username = account?.name ?: "Player"
        val uuid = account?.uuid?.replace("-", "") ?: "00000000000000000000000000000000"
        val accessToken = account?.accessToken?.ifBlank { "0" } ?: "0"
        val userType = when (account?.userType) {
            "legacy" -> "mojang"
            "nide" -> "mojang"
            "microsoft" -> "msa"
            else -> "legacy"
        }

        val placeholders = mapOf(
            "\${auth_player_name}" to username,
            "\${version_name}" to instance.version,
            "\${game_directory}" to dataRoot.absolutePath,
            "\${assets_root}" to File(gameRoot, "assets").absolutePath,
            "\${assets_index_name}" to assetIndex,
            "\${auth_uuid}" to uuid,
            "\${auth_access_token}" to accessToken,
            "\${auth_session}" to "token:$accessToken:${account?.clientToken.orEmpty()}",
            "\${user_type}" to userType,
            "\${version_type}" to "TCraft Launcher",
            "\${game_assets}" to File(gameRoot, "assets/virtual/legacy").absolutePath,
            "\${user_properties}" to "{}",
            "\${clientid}" to "tcraft",
            "\${auth_xuid}" to (account?.xuid?.ifBlank { "0" } ?: "0"),
            "\${resolution_width}" to launchWidth(context, instance.name).toString(),
            "\${resolution_height}" to launchHeight(context, instance.name).toString(),
            "\${natives_directory}" to nativesDir,
            "\${library_directory}" to File(gameRoot, "libraries").absolutePath,
            "\${classpath}" to classpath,
            "\${classpath_separator}" to File.pathSeparator,
            "\${launcher_name}" to "TCraft",
            "\${launcher_version}" to BuildConfig.VERSION_NAME
        )

        AutoRam.apply(context)
        // Final clamp before -Xmx/-Xms is written; covers auto, custom,
        // the 4096MB legacy default and any oversized instance override.
        val ramMb = AutoRam.clampMb(context, InstanceConfig.ram(instance.name))
        val jvmArgs = ArrayList<String>()
        jvmArgs.add("-Xmx${ramMb}M")
        val lockMode = InstanceConfig.lockMemoryMode(instance.name)
        val lockMemory = when (lockMode) {
            1 -> true
            0 -> false
            else -> LauncherPrefs.settingBool("LaunchAdvanceLockMemory", false)
        }
        if (lockMemory) {
            jvmArgs.add("-Xms${ramMb}M")
        } else {
            val minimum = InstanceConfig.minRam(instance.name).coerceAtMost(ramMb)
            if (minimum > 0) jvmArgs.add("-Xms${minimum}M")
        }
        jvmArgs.add("-Dfile.encoding=UTF-8")
        jvmArgs.add("-Duser.language=zh")
        jvmArgs.add("-Duser.country=CN")
        jvmArgs.add("-Djava.library.path=$nativesDir")
        runCatching {
            val logId = json.optJSONObject("logging")?.optJSONObject("client")
                ?.optJSONObject("file")?.optString("id").orEmpty()
            val logConfig = File(gameRoot, "assets/log_configs/$logId")
            if (logId.isNotBlank() && logConfig.isFile) {
                jvmArgs.add("-Dlog4j.configurationFile=${logConfig.absolutePath}")
            }
        }
        LauncherPrefs.settingString("LaunchJvmArgs")
            .let { splitArgs(it) }
            .forEach { jvmArgs.add(it) }
        NetworkSettings.gameJvmArgs().forEach { jvmArgs.add(it) }
        val instanceIpStack = InstanceConfig.ipStack(instance.name)
        when (if (instanceIpStack >= 0) instanceIpStack else LauncherPrefs.settingInt("LaunchIpStack", 1)) {
            0 -> jvmArgs.add("-Djava.net.preferIPv4Stack=true")
            2 -> {
                jvmArgs.add("-Djava.net.preferIPv4Stack=false")
                jvmArgs.add("-Djava.net.preferIPv6Addresses=true")
            }
        }
        val instanceGc = InstanceConfig.gcMode(instance.name)
        when ((if (instanceGc >= 0) instanceGc else LauncherPrefs.settingInt("LaunchAdvanceGC", 3)).coerceIn(0, 4)) {
            0 -> {
                if (javaMajor >= 21) jvmArgs.add("-XX:+UseZGC")
                else if (javaMajor >= 17) {
                    jvmArgs.add("-XX:+UnlockExperimentalVMOptions")
                    jvmArgs.add("-XX:+UseZGC")
                }
            }
            1 -> if (javaMajor >= 21) {
                jvmArgs.add("-XX:+UseZGC")
                jvmArgs.add("-XX:+ZGenerational")
            }
            // Java 8 always uses the VM default GC: forcing G1 on the bundled
            // JRE8 can abort during VM creation with no JVM output. Custom flags
            // supplied by the user are still honoured below.
            2 -> if (actualJava > 8 || javaMajor > 8) jvmArgs.add("-XX:+UseG1GC")
            4 -> if (actualJava > 8 || javaMajor > 8) {
                jvmArgs.add("-XX:+UseG1GC")
                jvmArgs.add("-XX:MaxGCPauseMillis=50")
            }
        }
        InstanceConfig.jvmArgs(instance.name)
            .let { splitArgs(it) }
            .filter { it.startsWith("-") }
            .forEach { jvmArgs.add(it) }
        val brand = InstanceConfig.customInfo(instance.name)
            .ifBlank { LauncherPrefs.settingString("LaunchCustomInfo", "TCL") }
            .ifBlank { "TCraftLauncher" }
        jvmArgs.add("-Dminecraft.launcher.brand=$brand")
        val windowTitle = InstanceConfig.windowTitle(instance.name)
            .ifBlank { LauncherPrefs.settingString("LaunchWindowTitle") }
        if (windowTitle.isNotBlank()) jvmArgs.add("-Dminecraft.window.title=$windowTitle")
        json.optJSONObject("arguments")?.optJSONArray("jvm")?.let { array ->
            // 新版版本 JSON 的 arguments.jvm 里混有带 rules 的 JSON 对象（如仅 OSX/Windows/x86
            // 生效的参数），必须先按规则过滤再展开取值，不能直接 optString 塞进参数，
            // 否则 JSON 文本会被当成主类导致 “找不到或无法加载主类 {...}”。
            val rawArgs = ArrayList<String>(array.length())
            for (i in 0 until array.length()) {
                val item = array.opt(i)
                if (item is String) {
                    rawArgs.add(item)
                } else if (item is JSONObject) {
                    if (!rulesAllow(item.optJSONArray("rules"))) continue
                    when (val value = item.opt("value")) {
                        is String -> rawArgs.add(value)
                        is JSONArray -> for (j in 0 until value.length()) rawArgs.add(value.optString(j))
                    }
                }
            }
            var i = 0
            while (i < rawArgs.size) {
                val raw = rawArgs[i]
                if (raw == "-cp") {
                    i += 2
                    continue
                }
                if (raw == "\${classpath}") {
                    i++
                    continue
                }
                if (raw.isNotBlank()) jvmArgs.add(substitute(raw, placeholders))
                i++
            }
        }
        val classpathHead = InstanceConfig.classpathHead(instance.name).ifBlank {
            LauncherPrefs.settingString("LaunchAdvanceClasspathHead")
        }.trim()
        val classpathValue = if (classpathHead.isBlank()) classpath else {
            classpathHead.split(':', ';').filter { it.isNotBlank() }.joinToString(File.pathSeparator) +
                File.pathSeparator + classpath
        }
        val injectorServer = authlibServer(account)
        if (injectorServer.isNotBlank()) {
            val injector = ensureAuthlibInjector(context)
            if (injector == null) {
                onResult("外置登录组件释放失败，请重新安装启动器后再试", "")
                return
            }
            jvmArgs.add("-javaagent:${injector.absolutePath}=$injectorServer")
        }
        jvmArgs.add("-cp")
        jvmArgs.add(classpathValue)
        jvmArgs.add(mainClass)

        val gameArgs = ArrayList<String>()
        val legacyArgs = json.optString("minecraftArguments")
        if (legacyArgs.isNotBlank()) {
            legacyArgs.split(" ").filter { it.isNotBlank() }.forEach { gameArgs.add(substitute(it, placeholders)) }
        } else {
            json.optJSONObject("arguments")?.optJSONArray("game")?.let { array ->
                for (i in 0 until array.length()) {
                    val item = array.opt(i)
                    if (item is String && item.isNotBlank()) {
                        gameArgs.add(substitute(item, placeholders))
                    } else if (item is JSONObject) {
                        if (!rulesAllow(item.optJSONArray("rules"))) continue
                        val value = item.opt("value")
                        when (value) {
                            is String -> gameArgs.add(substitute(value, placeholders))
                            is JSONArray -> for (j in 0 until value.length()) {
                                gameArgs.add(substitute(value.optString(j), placeholders))
                            }
                        }
                    }
                }
            }
        }
        LauncherPrefs.settingString("LaunchGameArgs")
            .let { splitArgs(it) }
            .forEach { gameArgs.add(substitute(it, placeholders)) }
        InstanceConfig.gameArgs(instance.name)
            .let { splitArgs(it) }
            .forEach { gameArgs.add(substitute(it, placeholders)) }
        extraArgs.filter { it.isNotBlank() }.forEach { gameArgs.add(it) }
        val autoServer = InstanceConfig.serverEnter(instance.name).trim()
        if (autoServer.isNotBlank() && !gameArgs.contains("--server")) {
            val host: String
            val port: String
            if (autoServer.startsWith("[")) {
                val close = autoServer.indexOf(']')
                host = if (close > 0) autoServer.substring(1, close) else autoServer
                port = if (close > 0 && autoServer.length > close + 1 && autoServer[close + 1] == ':') {
                    autoServer.substring(close + 2)
                } else ""
            } else if (autoServer.count { it == ':' } == 1) {
                host = autoServer.substringBefore(':')
                port = autoServer.substringAfter(':')
            } else {
                host = autoServer
                port = ""
            }
            if (host.isNotBlank()) {
                gameArgs.add("--server")
                gameArgs.add(host)
                if ((port.toIntOrNull() ?: 0) in 1..65535) {
                    gameArgs.add("--port")
                    gameArgs.add(port)
                }
            }
        }

        if (InstanceConfig.fullscreen(instance.name) && !gameArgs.contains("--fullscreen")) {
            gameArgs.add("--fullscreen")
        }
        if (!gameArgs.contains("--width")) {
            gameArgs.add("--width")
            gameArgs.add(launchWidth(context, instance.name).toString())
        }
        if (!gameArgs.contains("--height")) {
            gameArgs.add("--height")
            gameArgs.add(launchHeight(context, instance.name).toString())
        }

        val logDir = File(dataRoot, "logs").apply { mkdirs() }
        val logFile = File(logDir, "latest.log")
        runCatching {
            val profiles = File(dataRoot, "launcher_profiles.json")
            if (!profiles.isFile) {
                profiles.writeText(
                    "{\"profiles\":{\"default\":{\"lastVersionId\":\"latest-release\"}},\"selectedProfile\":\"default\"}",
                    Charsets.UTF_8
                )
            }
        }
        if (NativeGameLauncher.isSupported(context)) {
            val renderer = RendererPolicy.resolve(
                global = LauncherPrefs.settingInt("LaunchAdvanceRenderer", RendererPolicy.MOBILE_GLUES),
                followGlobal = InstanceConfig.rendererFollowGlobal(instance.name),
                instance = InstanceConfig.renderer(instance.name),
                version = instance.version
            )
            val spec = NativeGameLauncher.Spec(
                javaPath = java,
                gameRoot = gameRoot.absolutePath,
                dataRoot = dataRoot.absolutePath,
                version = instance.version,
                jvmArgs = jvmArgs,
                gameArgs = gameArgs,
                logPath = logFile.absolutePath,
                width = launchWidth(context, instance.name),
                height = launchHeight(context, instance.name),
                renderer = renderer,
                javaMajor = javaMajor
            )
            val intent = GameActivity.intent(context, instance, spec)
            if (context !is android.app.Activity) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            GameRunState.mark(context, instance.name)
            onProgress("正在打开游戏窗口…")
            try {
                context.startActivity(intent)
            } catch (t: Throwable) {
                GameRunState.clear(context)
                onResult("无法打开游戏窗口：${t.message ?: t.javaClass.simpleName}", "")
                return
            }
            val visibility = LauncherPrefs.settingInt("LaunchVisibility", 5)
            if (visibility == 0 || visibility == 2) {
                (context as? android.app.Activity)?.let { activity ->
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        activity.finish()
                    }
                }
            }
            runningInstance = instance.name
            lastStatus = "游戏窗口已打开"
            InstanceStore.markPlayed(instance)
            HistoryStore.add(instance, "启动游戏", "内存 ${ramMb} MB")
            onResult(null, logFile.absolutePath)
            return
        }
        runningInstance = instance.name
        lastStatus = "启动中"
        onProgress("正在启动游戏进程…")
        runCatching {
            val command = ArrayList<String>().apply {
                add(java)
                addAll(jvmArgs)
                addAll(gameArgs)
            }
            val runtimeHome = File(java).parentFile?.parentFile
            val processBuilder = ProcessBuilder(command)
                .directory(dataRoot)
                .redirectErrorStream(true)
            runtimeHome?.let { home ->
                processBuilder.environment()["JAVA_HOME"] = home.absolutePath
                processBuilder.environment()["LD_LIBRARY_PATH"] = listOf(
                    File(home, "lib/server").absolutePath,
                    File(home, "lib").absolutePath,
                    context.applicationInfo.nativeLibraryDir
                ).joinToString(":")
            }
            val process = processBuilder.start()
            runningProcess = process
            Thread {
                runCatching {
                    FileOutputStream(logFile, false).use { output ->
                        process.inputStream.use { input ->
                            val buffer = ByteArray(8192)
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                output.write(buffer, 0, count)
                                output.flush()
                            }
                        }
                    }
                }
                val exit = runCatching { process.waitFor() }.getOrDefault(-1)
                runningProcess = null
                runningInstance = null
                lastStatus = if (exit == 0) "游戏已退出" else "游戏异常退出（$exit）"
                HistoryStore.add(instance, if (exit == 0) "游戏退出" else "异常退出", "退出码 $exit")
            }.apply { isDaemon = true; name = "tcl-game-log" }.start()
            runningInstance = instance.name
            lastStatus = "游戏进程已启动"
            InstanceStore.markPlayed(instance)
            HistoryStore.add(instance, "启动游戏", "内存 ${ramMb} MB")
            onResult(null, logFile.absolutePath)
        }.onFailure {
            runningInstance = null
            lastStatus = ""
            onResult("启动失败：${it.message}", "")
        }
    }

    fun nativeExited(context: Context, instance: top.tcraft.launcher.model.Instance, code: Int) {
        runningInstance = null
        runningProcess?.destroy()
        runningProcess = null
        GameRunState.clear(context)
        lastStatus = if (code == 0) "游戏已退出" else "游戏异常退出（$code）"
        if (code == 0) {
            GameRunState.clearCrash(context)
        } else if (LauncherPrefs.settingBool("LaunchCrashAnalysis", true)) {
            GameRunState.markCrash(context, instance.name, "游戏异常退出（退出码 $code）")
            Thread {
                runCatching {
                    val dataRoot = InstancePaths.dataDir(instance)
                    val logFile = File(dataRoot, "logs/latest.log")
                    if (logFile.isFile) {
                        val lines = tailLines(logFile, 200)
                        val lower = lines.map { it.lowercase() }
                        val reason = when {
                            lower.any { it.contains("unsupportedclassversionerror") } -> "Java 版本与游戏不匹配，请更换匹配的 Java 运行时"
                            lower.any { it.contains("unsatisfiedlinkerror") && (it.contains("libjava") || it.contains("libjvm") || it.contains("libjli")) } ->
                                "Java 运行时缺少 libjava/libjvm，请在设置中重新安装 Java"
                            lower.any { it.contains("outofmemoryerror") } -> "内存不足，请降低内存分配或关闭后台应用"
                            lower.any { it.contains("modlauncher") || it.contains("fabricloader") || it.contains("forge") || it.contains("mixin") } ->
                                "模组或加载器依赖不完整"
                            lower.any { it.contains("nosuchmethoderror") || it.contains("classnotfoundexception") } ->
                                "模组或加载器版本不兼容"
                            lower.any { it.contains("opengl es version") || it.contains("gl version") || it.contains("version is insufficient") } ->
                                "设备 OpenGL 版本不足，建议切换到 GL4ES 渲染器"
                            lower.any { it.contains("glfw error") || it.contains("egl") || it.contains("gles") || it.contains("opengl context") } ->
                                "图形渲染初始化失败，可切换渲染器后重试"
                            else -> "请查看 latest.log 末尾日志"
                        }
                        lastStatus = "游戏异常退出（$code）· $reason"
                        File(dataRoot, "logs/crash-analysis.txt").writeText(
                            "退出码：$code\n原因：$reason\n\n" + lines.takeLast(80).joinToString("\n"),
                            Charsets.UTF_8
                        )
                    }
                }.onFailure {
                    AppLog.log("Launcher", "crash analysis failed: ${it.stackTraceToString()}")
                }
            }.apply { isDaemon = true; name = "tcl-crash-analyze" }
        }
        HistoryStore.add(instance, if (code == 0) "游戏退出" else "异常退出", if (code == 0) "退出码 0" else lastStatus)
    }

    private fun tailLines(file: File, maxLines: Int): List<String> {
        return runCatching {
            val maxBytes = 256 * 1024
            val raf = java.io.RandomAccessFile(file, "r")
            raf.use {
                val len = it.length()
                val start = (len - maxBytes).coerceAtLeast(0L)
                it.seek(start)
                val bytes = ByteArray((len - start).toInt())
                it.readFully(bytes)
                String(bytes, Charsets.UTF_8).lines().takeLast(maxLines)
            }
        }.getOrDefault(emptyList())
    }

    fun onGameExit(instanceName: String) {
        if (runningInstance == instanceName) runningInstance = null
    }

    fun refreshRunning(context: Context) {
        if (GameRunState.marked(context) && !GameRunState.processAlive(context)) {
            runningInstance = null
            GameRunState.clear(context)
            return
        }
        if (runningInstance != null && !GameRunState.isRunning(context)) {
            runningInstance = null
            GameRunState.clear(context)
        }
    }

    private fun authlibServer(account: top.tcraft.launcher.model.AccountItem?): String {
        if (account == null || !account.online) return ""
        if (account.userType != "legacy" && account.userType != "nide") return ""
        return runCatching { AuthService.apiRoot(account).trimEnd('/') }.getOrDefault("")
    }

    private fun ensureAuthlibInjector(context: Context): File? {
        val target = File(context.filesDir, "runtime/authlib-injector.jar")
        if (target.isFile && target.length() > 0) return target
        return runCatching {
            target.parentFile?.mkdirs()
            context.assets.open("runtime/authlib-injector.jar").use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            }
            target.takeIf { it.isFile && it.length() > 0 }
        }.getOrNull()
    }

    private fun splitArgs(value: String): List<String> {
        val result = ArrayList<String>()
        val current = StringBuilder()
        var quote = '\u0000'
        var escaped = false
        value.forEach { ch ->
            if (escaped) {
                current.append(ch)
                escaped = false
            } else if (ch == '\\' && quote != '\'') {
                escaped = true
            } else if (quote != '\u0000') {
                if (ch == quote) quote = '\u0000' else current.append(ch)
            } else if (ch == '"' || ch == '\'') {
                quote = ch
            } else if (ch.isWhitespace()) {
                if (current.isNotEmpty()) {
                    result.add(current.toString())
                    current.clear()
                }
            } else {
                current.append(ch)
            }
        }
        if (escaped) current.append('\\')
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }

    private fun substitute(value: String, placeholders: Map<String, String>): String {
        var result = value
        placeholders.forEach { (key, replacement) -> result = result.replace(key, replacement) }
        return result
    }

    private fun rulesAllow(rules: JSONArray?): Boolean {
        if (rules == null) return true
        var allowed = false
        for (i in 0 until rules.length()) {
            val rule = rules.optJSONObject(i) ?: continue
            val action = rule.optString("action")
            val os = rule.optJSONObject("os")
            var matches = true
            if (os != null) {
                val name = os.optString("name")
                if (name.isNotBlank() && name != "linux" && name != "android") matches = false
                val arch = os.optString("arch")
                if (arch.isNotBlank() && !android.os.Build.SUPPORTED_ABIS.any { it.contains(arch) }) matches = false
            }
            val features = rule.optJSONObject("features")
            if (features != null) {
                val keys = features.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val expected = features.optBoolean(key, false)
                    val actual = when (key) {
                        "has_custom_resolution" -> true
                        "is_demo_user" -> false
                        "has_quick_plays_support" -> false
                        "is_quick_play_singleplayer" -> false
                        "is_quick_play_multiplayer" -> false
                        "is_quick_play_realms" -> false
                        else -> false
                    }
                    if (actual != expected) matches = false
                }
            }
            if (matches) allowed = action == "allow"
        }
        return allowed
    }

    fun extractNatives(instance: top.tcraft.launcher.model.Instance) {
        val gameRoot = File(instance.gameDir)
        val versionDir = File(gameRoot, "versions/${instance.version}")
        val target = File(versionDir, "natives").apply { mkdirs() }
        val json = loadVersionWithInheritance(gameRoot, instance.version) ?: return
        val jars = ArrayList<File>()
        json.optJSONArray("libraries")?.let { array ->
            for (i in 0 until array.length()) {
                val library = array.optJSONObject(i) ?: continue
                if (!rulesAllow(library.optJSONArray("rules"))) continue
                val downloads = library.optJSONObject("downloads") ?: continue
                val classifiers = downloads.optJSONObject("classifiers") ?: continue
                val declared = library.optJSONObject("natives")
                val key = if (declared != null) {
                    declared.optString(nativesKey())
                        .ifBlank { declared.optString("linux") }
                        .ifBlank { declared.optString("natives-linux") }
                } else {
                    listOf(nativesKey(), "natives-linux").firstOrNull { classifiers.has(it) }.orEmpty()
                }
                if (key.isBlank()) continue
                val native = classifiers.optJSONObject(key)
                    ?: classifiers.optJSONObject("natives-linux")
                    ?: continue
                val path = native.optString("path")
                if (path.isNotBlank()) jars.add(File(gameRoot, "libraries/$path"))
            }
        }
        jars.forEach { file ->
            if (!file.isFile) return@forEach
            runCatching {
                java.util.zip.ZipFile(file).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        val name = entry.name.substringAfterLast('/')
                        if (entry.isDirectory || !name.endsWith(".so")) continue
                        val out = File(target, name)
                        if (out.isFile && out.length() == entry.size) continue
                        zip.getInputStream(entry).use { input ->
                            FileOutputStream(out).use { output -> input.copyTo(output) }
                        }
                        out.setExecutable(true, false)
                    }
                }
            }
        }
    }

    private fun missingLibraries(json: JSONObject, gameRoot: File): List<String> {
        val missing = ArrayList<String>()
        json.optJSONArray("libraries")?.let { array ->
            for (i in 0 until array.length()) {
                val library = array.optJSONObject(i) ?: continue
                if (!rulesAllow(library.optJSONArray("rules"))) continue
                if (library.has("clientreq") && !library.optBoolean("clientreq", true)) continue
                val libraryName = library.optString("name")
                if (libraryName.startsWith("org.lwjgl") || libraryName.startsWith("net.java.jinput")) continue
                val downloads = library.optJSONObject("downloads")
                val artifact = downloads?.optJSONObject("artifact")
                if (artifact == null) {
                    val classifiers = downloads?.optJSONObject("classifiers")
                    val native = classifiers?.let { VersionRepository.nativeArtifact(library, it) }
                    val path = native?.optString("path").orEmpty()
                    if (path.isNotBlank() && !File(gameRoot, "libraries/$path").isFile) {
                        missing.add(File(path).name)
                    }
                    continue
                }
                val path = artifact?.optString("path").orEmpty().ifBlank { GamePaths.mavenPath(library.optString("name")) }
                if (path.isBlank()) continue
                val file = File(gameRoot, "libraries/$path")
                if (!file.isFile || file.length() == 0L) missing.add(file.name)
            }
        }
        return missing
    }

    private fun nativesKey(): String = when {
        android.os.Build.SUPPORTED_ABIS.any { it.contains("arm64") } -> "natives-linux-arm64"
        android.os.Build.SUPPORTED_ABIS.any { it.contains("armeabi") } -> "natives-linux-arm32"
        else -> "natives-linux"
    }

    private fun runPreCommand(
        instance: top.tcraft.launcher.model.Instance,
        onProgress: (String) -> Unit = {}
    ) {
        val instanceCommand = InstanceConfig.preCommand(instance.name)
        val command = instanceCommand.ifBlank { LauncherPrefs.settingString("LaunchPreCommand") }.trim()
        if (command.isBlank()) return
        val dataRoot = runCatching { InstancePaths.dataDir(instance) }.getOrNull() ?: return
        onProgress("正在执行启动前命令…")
        runCatching {
            val logDir = File(dataRoot, "logs").apply { mkdirs() }
            val process = ProcessBuilder("/system/bin/sh", "-c", command)
                .directory(dataRoot)
                .redirectErrorStream(true)
                .redirectOutput(File(logDir, "prelaunch.log"))
                .start()
            if (InstanceConfig.preCommandWait(instance.name)) {
                if (!process.waitFor(60, TimeUnit.SECONDS)) process.destroy()
            }
        }
    }

    private fun requiredJavaMajor(json: JSONObject?): Int {
        val declared = json?.optJSONObject("javaVersion")?.optInt("majorVersion", 0) ?: 0
        if (declared > 0) return declared
        val id = json?.optString("id").orEmpty()
        return when {
            id.contains("1.16") || id.contains("1.15") || id.contains("1.14") ||
                id.contains("1.13") || id.contains("1.12") -> 8
            id.contains("1.17") || id.contains("1.18") || id.contains("1.19") ||
                id.contains("1.20.1") || id.contains("1.20.2") || id.contains("1.20.3") ||
                id.contains("1.20.4") -> 17
            id.contains("1.20.5") || id.contains("1.20.6") || id.contains("1.21") -> 21
            id.contains("1.22") -> 25
            else -> 21
        }
    }

    internal fun loadVersionWithInheritance(root: File, id: String): JSONObject? {
        val file = File(root, "versions/$id/$id.json")
        val child = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return null
        val parentId = child.optString("inheritsFrom").ifBlank { return child }
        val parent = loadVersionWithInheritance(root, parentId) ?: return child
        return mergeVersion(parent, child)
    }

    private fun mergeVersion(parent: JSONObject, child: JSONObject): JSONObject {
        val merged = JSONObject(parent.toString())
        listOf("id", "mainClass", "type", "releaseTime", "time", "jar", "clientVersion", "complianceLevel").forEach { key ->
            if (child.has(key) && !child.isNull(key)) merged.put(key, child.get(key))
        }
        if (child.has("assetIndex")) merged.put("assetIndex", child.get("assetIndex"))
        if (child.has("javaVersion")) merged.put("javaVersion", child.get("javaVersion"))
        if (child.has("logging")) merged.put("logging", child.get("logging"))
        if (child.has("downloads")) merged.put("downloads", child.get("downloads"))
        if (child.optString("minecraftArguments").isNotBlank()) {
            merged.put("minecraftArguments", child.optString("minecraftArguments"))
        }
        merged.put("libraries", mergeLibraries(parent.optJSONArray("libraries"), child.optJSONArray("libraries")))
        merged.put("arguments", mergeVersionArguments(parent.optJSONObject("arguments"), child.optJSONObject("arguments")))
        return merged
    }

    private fun mergeLibraries(parent: JSONArray?, child: JSONArray?): JSONArray {
        val byName = LinkedHashMap<String, Any>()
        fun append(array: JSONArray?) {
            if (array == null) return
            for (i in 0 until array.length()) {
                val item = array.opt(i) ?: continue
                val name = if (item is JSONObject) item.optString("name") else item.toString()
                byName[name] = item
            }
        }
        append(parent)
        append(child)
        val result = JSONArray()
        byName.values.forEach { result.put(it) }
        return result
    }

    private fun mergeVersionArguments(parent: JSONObject?, child: JSONObject?): JSONObject {
        val result = JSONObject()
        val keys = LinkedHashSet<String>()
        parent?.keys()?.forEach { keys.add(it) }
        child?.keys()?.forEach { keys.add(it) }
        keys.forEach { key ->
            val left = parent?.optJSONArray(key)
            val right = child?.optJSONArray(key)
            if (left == null && right == null) return@forEach
            val array = JSONArray()
            left?.let { for (i in 0 until it.length()) array.put(it.opt(i)) }
            right?.let { for (i in 0 until it.length()) array.put(it.opt(i)) }
            result.put(key, array)
        }
        return result
    }
}

