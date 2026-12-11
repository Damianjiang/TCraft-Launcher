package top.tcraft.launcher

import android.content.Context
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

object GameLauncher {
    const val EXTRA_GAME_EXIT = "game_exit"

    var runningInstance: String? = null
        private set
    var lastStatus: String = ""
        private set

    fun requiredJavaMajor(context: Context, instance: top.tcraft.launcher.model.Instance): Int =
        runCatching {
            requiredJavaMajor(loadVersionWithInheritance(File(instance.gameDir), instance.version))
        }.getOrDefault(21)

    fun preflight(context: Context, instance: top.tcraft.launcher.model.Instance): String? {
        if (!NativeGameLauncher.isSupported(context)) return "当前设备缺少 arm64 原生运行库，无法启动游戏"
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
        val merged = loadVersionWithInheritance(gameRoot, instance.version)
            ?: return "版本 JSON 无法解析"
        val missing = missingLibraries(merged, gameRoot)
        if (missing.isNotEmpty()) {
            val sample = missing.take(2).joinToString("、")
            return "缺少 ${missing.size} 个运行库（$sample 等），请在下载页重新安装该版本"
        }
        val indexId = merged.optJSONObject("assetIndex")?.optString("id").orEmpty()
        if (indexId.isNotBlank() && !File(gameRoot, "assets/indexes/$indexId.json").isFile) {
            return "缺少资源索引 $indexId.json，请重新下载该版本"
        }
        if (!File(context.filesDir, "runtime/game/MioLaunchWrapper.jar").isFile ||
            !File(context.filesDir, "runtime/lwjgl/lwjgl.jar").isFile
        ) {
            return "运行库尚未解压完成，请重新启动应用"
        }
        val configuredJava = InstanceConfig.javaPath(instance.name).ifBlank {
            LauncherPrefs.settingString("LaunchJavaPath")
        }
        if (configuredJava.isNotBlank() && !File(configuredJava).isFile) {
            return "指定的 Java 路径不存在：$configuredJava"
        }
        if (configuredJava.isBlank()) {
            val major = requiredJavaMajor(context, instance)
            val auto = JreManager.javaPath(context, major)
            if (!auto.isFile) return "Java $major 运行时尚未就绪，启动时会自动下载并解压"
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
        onResult: (String?, String) -> Unit
    ) {
        Thread {
            val root = File(instance.gameDir)
            val major = requiredJavaMajor(context, instance)
            val account = AccountStore.current
            if (account?.userType == "microsoft" && account.refreshToken.isNotBlank()) {
                val index = AccountStore.selected
                val refreshed = runCatching { runBlocking { AuthService.refreshAccount(account) } }
                if (refreshed.isFailure) {
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        onResult(
                            "微软登录状态已失效：${refreshed.exceptionOrNull()?.message ?: "请重新登录"}",
                            ""
                        )
                    }
                    return@Thread
                }
                AccountStore.replace(index, refreshed.getOrThrow())
            }
            if (LauncherPrefs.settingBool("LaunchOptimizeRam", true)) {
                runCatching { System.gc() }
            }
            runPreCommand(instance)
            val manualPath = InstanceConfig.javaPath(instance.name).ifBlank {
                LauncherPrefs.settingString("LaunchJavaPath")
            }.trim()
            val manual = File(manualPath)
            if (manualPath.isNotBlank() && !manual.isFile) {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    onResult("指定的 Java 路径不存在：$manualPath", "")
                }
            } else {
                val ready = manual.isFile || ensureJavaForLaunch(context, major)
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    if (!ready) onResult("Java $major 还没下载好，请到设置 → Java 重新下载", "")
                    else launchInternal(context, instance, major, extraArgs, onResult)
                }
            }
        }.apply { isDaemon = true; name = "tcl-runtime" }.start()
    }

    // A missing runtime goes through the install queue, no separate progress bar
    private fun ensureJavaForLaunch(context: Context, major: Int): Boolean {
        if (JreManager.installed(context, major)) return true
        InstallManager.startJava(context, major)
        val deadline = System.currentTimeMillis() + 30L * 60L * 1000L
        while (System.currentTimeMillis() < deadline) {
            if (JreManager.installed(context, major)) return true
            val task = InstallManager.tasks.lastOrNull { it.javaMajor == major }
            if (task != null) {
                lastStatus = task.status
                if (task.state == InstallManager.STATE_FAILED || task.state == InstallManager.STATE_CANCELLED) return false
            }
            Thread.sleep(400L)
        }
        return JreManager.installed(context, major)
    }

    private fun launchInternal(
        context: Context,
        instance: top.tcraft.launcher.model.Instance,
        javaMajor: Int,
        extraArgs: List<String>,
        onResult: (String?, String) -> Unit
    ) {
        val repairRoot = File(instance.gameDir)
        val repairJson = loadVersionWithInheritance(repairRoot, instance.version)
        if (repairJson != null) {
            runCatching {
                runBlocking { VersionRepository.repairLibraries(repairRoot, repairJson) }
            }
        }
        val problem = preflight(context, instance)
        if (problem != null) {
            onResult(problem, "")
            return
        }
        if (runningInstance != null && !GameRunState.isRunning(context)) {
            runningInstance = null
            GameRunState.clear(context)
        }
        if (runningInstance != null || GameRunState.isRunning(context)) {
            onResult("已有游戏正在运行：${runningInstance ?: GameRunState.instanceName(context)}", "")
            return
        }
        if (GameRunState.marked(context)) GameRunState.clear(context)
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
                val path = artifact?.optString("path").orEmpty().ifBlank { mavenPath(library.optString("name")) }
                if (path.isNotBlank()) {
                    val file = File(gameRoot, "libraries/$path")
                    if (file.isFile) libraries.add(file.absolutePath)
                }
            }
        }
        val clientJar = File(versionDir, "${instance.version}.jar").absolutePath
        libraries.add(clientJar)
        val classpath = libraries.joinToString(File.pathSeparator)
        runCatching { extractNatives(instance) }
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
            "\${resolution_width}" to InstanceConfig.width(instance.name).toString(),
            "\${resolution_height}" to InstanceConfig.height(instance.name).toString(),
            "\${natives_directory}" to nativesDir,
            "\${library_directory}" to File(gameRoot, "libraries").absolutePath,
            "\${classpath}" to classpath,
            "\${classpath_separator}" to File.pathSeparator,
            "\${launcher_name}" to "TCraft",
            "\${launcher_version}" to BuildConfig.VERSION_NAME
        )

        val jvmArgs = ArrayList<String>()
        jvmArgs.add("-Xmx${InstanceConfig.ram(instance.name)}M")
        val lockMode = InstanceConfig.lockMemoryMode(instance.name)
        val lockMemory = when (lockMode) {
            1 -> true
            0 -> false
            else -> LauncherPrefs.settingBool("LaunchAdvanceLockMemory", false)
        }
        if (lockMemory) {
            jvmArgs.add("-Xms${InstanceConfig.ram(instance.name)}M")
        } else {
            val minimum = InstanceConfig.minRam(instance.name)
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
        when ((if (instanceGc >= 0) instanceGc else LauncherPrefs.settingInt("LaunchAdvanceGC", 4)).coerceIn(0, 4)) {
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
            2 -> jvmArgs.add("-XX:+UseG1GC")
            4 -> {
                jvmArgs.add("-XX:+UseG1GC")
                jvmArgs.add("-XX:MaxGCPauseMillis=50")
            }
        }
        InstanceConfig.jvmArgs(instance.name)
            .let { splitArgs(it) }
            .filter { it.startsWith("-") }
            .forEach { jvmArgs.add(it) }
        json.optJSONObject("arguments")?.optJSONArray("jvm")?.let { array ->
            var i = 0
            while (i < array.length()) {
                val raw = array.optString(i)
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
            ensureAuthlibInjector(context)?.let {
                jvmArgs.add("-javaagent:${it.absolutePath}=$injectorServer")
            }
        }
        jvmArgs.add("-cp")
        jvmArgs.add(classpathValue)
        jvmArgs.add(mainClass)

        val gameArgs = ArrayList<String>()
        val legacyArgs = json.optString("minecraftArguments")
        if (legacyArgs.isNotBlank()) {
            legacyArgs.split(" ").filter { it.isNotBlank() }.forEach { gameArgs.add(substitute(it, placeholders)) }
        }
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
        LauncherPrefs.settingString("LaunchGameArgs")
            .let { splitArgs(it) }
            .forEach { gameArgs.add(substitute(it, placeholders)) }
        InstanceConfig.gameArgs(instance.name)
            .let { splitArgs(it) }
            .forEach { gameArgs.add(substitute(it, placeholders)) }
        extraArgs.filter { it.isNotBlank() }.forEach { gameArgs.add(it) }

        if (InstanceConfig.fullscreen(instance.name) && !gameArgs.contains("--fullscreen")) {
            gameArgs.add("--fullscreen")
        }
        if (!gameArgs.contains("--width")) {
            gameArgs.add("--width")
            gameArgs.add(InstanceConfig.width(instance.name).toString())
        }
        if (!gameArgs.contains("--height")) {
            gameArgs.add("--height")
            gameArgs.add(InstanceConfig.height(instance.name).toString())
        }

        val logDir = File(dataRoot, "logs").apply { mkdirs() }
        val logFile = File(logDir, "latest.log")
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
                width = InstanceConfig.width(instance.name),
                height = InstanceConfig.height(instance.name),
                renderer = renderer,
                javaMajor = javaMajor
            )
            val intent = GameActivity.intent(context, instance, spec)
            if (context !is android.app.Activity) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            GameRunState.mark(context, instance.name)
            try {
                context.startActivity(intent)
            } catch (t: Throwable) {
                GameRunState.clear(context)
                onResult("无法打开游戏窗口：${t.message ?: t.javaClass.simpleName}", "")
                return
            }
            val visibility = LauncherPrefs.settingInt("LaunchVisibility", 5)
            if (visibility == 0 || visibility == 2) {
                (context as? android.app.Activity)?.finish()
            }
            runningInstance = instance.name
            lastStatus = "游戏窗口已打开"
            InstanceStore.markPlayed(instance)
            HistoryStore.add(instance, "启动游戏", "内存 ${InstanceConfig.ram(instance.name)} MB")
            onResult(null, logFile.absolutePath)
            return
        }
        runningInstance = instance.name
        lastStatus = "启动中"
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
                    File(home, "lib").absolutePath,
                    File(home, "lib/server").absolutePath,
                    context.applicationInfo.nativeLibraryDir
                ).joinToString(":")
            }
            val process = processBuilder.start()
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
                runningInstance = null
                lastStatus = if (exit == 0) "游戏已退出" else "游戏异常退出（$exit）"
                HistoryStore.add(instance, if (exit == 0) "游戏退出" else "异常退出", "退出码 $exit")
            }.apply { isDaemon = true; name = "tcl-game-log" }.start()
            runningInstance = instance.name
            lastStatus = "游戏进程已启动"
            InstanceStore.markPlayed(instance)
            HistoryStore.add(instance, "启动游戏", "内存 ${InstanceConfig.ram(instance.name)} MB")
            onResult(null, logFile.absolutePath)
        }.onFailure {
            runningInstance = null
            lastStatus = ""
            onResult("启动失败：${it.message}", "")
        }
    }

    fun nativeExited(context: Context, instance: top.tcraft.launcher.model.Instance, code: Int) {
        runningInstance = null
        GameRunState.clear(context)
        lastStatus = if (code == 0) "游戏已退出" else "游戏异常退出（$code）"
        if (code != 0 && LauncherPrefs.settingBool("LaunchCrashAnalysis", true)) {
            runCatching {
                val dataRoot = InstancePaths.dataDir(instance)
                val logFile = File(dataRoot, "logs/latest.log")
                if (logFile.isFile) {
                    val lines = logFile.readLines().takeLast(200)
                    val reason = when {
                        lines.any { it.contains("UnsupportedClassVersionError") } -> "Java 版本与游戏不匹配"
                        lines.any { it.contains("OutOfMemoryError", true) } -> "内存不足，请降低内存分配或关闭后台应用"
                        lines.any { it.contains("NoSuchMethodError") || it.contains("ClassNotFoundException") } ->
                            "模组或加载器依赖不完整"
                        lines.any { it.contains("GLFW error", true) || it.contains("EGL", true) } ->
                            "图形渲染初始化失败，可尝试切换渲染器"
                        else -> "请查看 latest.log 末尾日志"
                    }
                    lastStatus = "游戏异常退出（$code）· $reason"
                    File(dataRoot, "logs/crash-analysis.txt").writeText(
                        "退出码：$code\n原因：$reason\n\n" + lines.takeLast(80).joinToString("\n"),
                        Charsets.UTF_8
                    )
                }
            }
        }
        HistoryStore.add(instance, if (code == 0) "游戏退出" else "异常退出", if (code == 0) "退出码 0" else lastStatus)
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
        return when (account.userType) {
            "legacy" -> account.server.trim().removeSuffix("/").removeSuffix("/authserver")
            "nide" -> {
                val code = account.server.trim()
                if (code.startsWith("http://") || code.startsWith("https://")) {
                    code.removeSuffix("/").removeSuffix("/authserver")
                } else if (code.isNotBlank()) {
                    "https://auth.mc-user.com:233/$code"
                } else ""
            }
            else -> ""
        }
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
                val downloads = library.optJSONObject("downloads")
                val artifact = downloads?.optJSONObject("artifact")
                if (artifact == null && downloads?.optJSONObject("classifiers") != null) continue
                val path = artifact?.optString("path").orEmpty().ifBlank { mavenPath(library.optString("name")) }
                if (path.isBlank()) continue
                val file = File(gameRoot, "libraries/$path")
                if (!file.isFile || file.length() == 0L) missing.add(file.name)
            }
        }
        return missing
    }

    private fun jsonLibraries(instance: top.tcraft.launcher.model.Instance): List<File> {
        val gameRoot = File(instance.gameDir)
        val versionDir = File(gameRoot, "versions/${instance.version}")
        val json = loadVersionWithInheritance(gameRoot, instance.version) ?: return emptyList()
        val result = ArrayList<File>()
        json.optJSONArray("libraries")?.let { array ->
            for (i in 0 until array.length()) {
                val library = array.optJSONObject(i) ?: continue
                if (!rulesAllow(library.optJSONArray("rules"))) continue
                val downloads = library.optJSONObject("downloads")
                val artifact = downloads?.optJSONObject("artifact")
                val path = artifact?.optString("path").orEmpty().ifBlank { mavenPath(library.optString("name")) }
                if (path.isNotBlank()) result.add(File(gameRoot, "libraries/$path"))
                downloads?.optJSONObject("classifiers")?.let { classifiers ->
                    val native = classifiers.optJSONObject(nativesKey())
                        ?: classifiers.optJSONObject("natives-linux")
                    native?.optString("path")?.takeIf { it.isNotBlank() }
                        ?.let { result.add(File(gameRoot, "libraries/$it")) }
                }
            }
        }
        return result
    }

    private fun nativesKey(): String = when {
        android.os.Build.SUPPORTED_ABIS.any { it.contains("arm64") } -> "natives-linux-arm64"
        android.os.Build.SUPPORTED_ABIS.any { it.contains("armeabi") } -> "natives-linux-arm32"
        else -> "natives-linux"
    }

    private fun mavenPath(name: String): String {
        val parts = name.trim().split(':')
        if (parts.size < 3) return ""
        val group = parts[0].replace('.', '/')
        val artifact = parts[1]
        val version = parts[2]
        val classifier = parts.getOrNull(3).orEmpty()
        val suffix = if (classifier.isBlank()) "" else "-$classifier"
        return "$group/$artifact/$version/$artifact-$version$suffix.jar"
    }

    private fun runPreCommand(instance: top.tcraft.launcher.model.Instance) {
        val instanceCommand = InstanceConfig.preCommand(instance.name)
        val command = instanceCommand.ifBlank { LauncherPrefs.settingString("LaunchPreCommand") }.trim()
        if (command.isBlank()) return
        val dataRoot = runCatching { InstancePaths.dataDir(instance) }.getOrNull() ?: return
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

