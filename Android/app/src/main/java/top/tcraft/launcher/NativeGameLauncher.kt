package top.tcraft.launcher

import android.app.Activity
import android.content.Context
import android.os.Build
import android.view.Surface
import com.oracle.dalvik.VMLauncher
import com.tungsten.fclauncher.bridge.FCLBridge
import com.tungsten.fclauncher.bridge.FCLBridgeCallback
import org.json.JSONObject
import org.lwjgl.glfw.CallbackBridge
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.TimeZone

object NativeGameLauncher {
    private val LWJGL_JARS = listOf(
        "lwjgl-3.3.3-merged-modules.jar", "lwjgl-openal.jar",
        "lwjgl-stb.jar", "lwjgl-tinyfd.jar", "lwjgl-nanovg.jar", "lwjgl-freetype.jar"
    )

    // Keys this launcher owns exclusively (paths derived from the current
    // APK/JRE install). Matching version JSON or user JVM options are purged
    // and re-added with the correct value.
    private val PURGE_ARGS = listOf(
        "-Xms", "-Xmx", "-d32", "-d64", "-Xint",
        "-XX:+UseTransparentHugePages", "-XX:+UseLargePagesInMetaspace", "-XX:+UseLargePages",
        "-Dorg.lwjgl.opengl.libname", "-Dorg.lwjgl.freetype.libname",
        "-XX:ActiveProcessorCount",
        "-Djava.library.path", "-Djava.home",
        "-Dorg.lwjgl.openal.libname", "-Dorg.lwjgl.spvc.libname",
        "-Dorg.lwjgl.system.allocator", "-Dorg.lwjgl.librarypath", "-Dorg.lwjgl.egl.libname",
        // Java-version-specific options; buildArgs alone decides them. A stale
        // Java 8 -Xbootclasspath/p or awt.toolkit makes Java 17+ reject the VM.
        "-Dawt.toolkit", "-Djava.awt.graphicsenv", "-Djava.awt.headless",
        "-Dcacio.", "-Dswing.defaultlaf",
        "-Xbootclasspath/p", "-Xbootclasspath/a",
        "-Dsun.stdout.encoding", "-Dsun.stderr.encoding",
        "-Dstdout.encoding", "-Dstderr.encoding"
    )

    // Added only on Java 8: the JRE8 VM uses its own default collector, so
    // stored or custom G1 flags must not reach it.
    private val JAVA8_GC_PURGE = listOf("-XX:+UseG1GC", "-XX:MaxGCPauseMillis")

    // Java 9+ module opens for Caciocavallo; Java 8 rejects these options.
    private val CACIO_MODULE_OPENS = listOf(
        "--add-exports=java.desktop/java.awt=ALL-UNNAMED",
        "--add-exports=java.desktop/java.awt.peer=ALL-UNNAMED",
        "--add-exports=java.desktop/sun.awt.image=ALL-UNNAMED",
        "--add-exports=java.desktop/sun.java2d=ALL-UNNAMED",
        "--add-exports=java.desktop/java.awt.dnd.peer=ALL-UNNAMED",
        "--add-exports=java.desktop/sun.awt=ALL-UNNAMED",
        "--add-exports=java.desktop/sun.awt.event=ALL-UNNAMED",
        "--add-exports=java.desktop/sun.awt.datatransfer=ALL-UNNAMED",
        "--add-exports=java.desktop/sun.font=ALL-UNNAMED",
        "--add-exports=java.base/sun.security.action=ALL-UNNAMED",
        "--add-opens=java.base/java.util=ALL-UNNAMED",
        "--add-opens=java.desktop/java.awt=ALL-UNNAMED",
        "--add-opens=java.desktop/sun.font=ALL-UNNAMED",
        "--add-opens=java.desktop/sun.java2d=ALL-UNNAMED",
        "--add-opens=java.base/java.lang.reflect=ALL-UNNAMED",
        "--add-opens=java.base/java.net=ALL-UNNAMED"
    )

    private var currentBridge: FCLBridge? = null
    private val originalPath = System.getenv("PATH").orEmpty()

    private var surface: Surface? = null
    // Byte offset of latest.log before this launch; exit classification must only
    // read what THIS run wrote, never older self-check blocks or earlier game logs.
    @Volatile private var logStartOffset = 0L
    private var outerOnExit: ((Int) -> Unit)? = null
    private var outerOnError: ((String) -> Unit)? = null
    private var outerOnReady: (() -> Unit)? = null
    @Volatile private var readySent = false
    @Volatile private var forcedStarted = false
    @Volatile private var jvmLaunched = false
    @Volatile private var logWritten = false
    private val logLock = Any()
    @Volatile private var reportedFailure = false
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    // Started means a ready log line or launchJVM().
    val gameStarted: Boolean get() = readySent || jvmLaunched

    fun markGameStarted() {
        forcedStarted = true
    }

    private fun postUi(block: () -> Unit) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) block()
        else mainHandler.post(block)
    }

    private enum class FailCategory {
        JRE_MISSING, JRE_CORRUPT, ASSETS_INCOMPLETE, RENDERER_UNAVAILABLE,
        GL_EGL_INIT, GL_VERSION, MOD_LOADER, OTHER
    }

    data class Spec(
        val javaPath: String,
        val gameRoot: String,
        val dataRoot: String,
        val version: String,
        val jvmArgs: ArrayList<String>,
        val gameArgs: ArrayList<String>,
        val logPath: String,
        val width: Int,
        val height: Int,
        val renderer: Int = 0,
        val javaMajor: Int = 21
    )

    fun isSupported(context: Context): Boolean {
        if (!Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }) return false
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        return File(nativeDir, "libpojavexec.so").isFile &&
            File(nativeDir, "libfcl.so").isFile &&
            File(nativeDir, "libpojavexec_awt.so").isFile
    }

    fun prepare(context: Context, javaMajor: Int = 21, onProgress: (String) -> Unit = {}): String? =
        prepareDetailed(context, javaMajor) { text, _, _ -> onProgress(text) }

    fun prepareDetailed(
        context: Context,
        javaMajor: Int = 21,
        onProgress: (String, Float, Boolean) -> Unit
    ): String? {
        if (!isSupported(context)) return "当前设备缺少 arm64 原生运行库，无法启动游戏"
        val runtimeError = runCatching {
            ensureRuntimeAssets(context) { text, done, total ->
                val fraction = if (total > 0) done.toFloat() / total.toFloat() else 0f
                onProgress("解压 $text", fraction * 0.08f, false)
            }
        }.exceptionOrNull()
        if (runtimeError != null) return "运行库解压失败：${runtimeError.message ?: runtimeError.javaClass.simpleName}"
        var mapped = 0.08f
        if (!JreManager.ensureDetailed(
                context,
                javaMajor,
                onProgress = { text, value ->
                    mapped = 0.08f + value.coerceIn(0f, 1f) * 0.92f
                    onProgress(text, mapped, false)
                },
                onDetail = { text, _, _ -> onProgress("解压 $text", mapped, false) }
            )
        ) {
            return "Java $javaMajor 运行时准备失败，请检查网络、存储空间或手动指定 Java"
        }
        MobileGluesConfig.prepare(context)
        return null
    }

    fun start(
        context: Context,
        surface: Surface,
        spec: Spec,
        onExit: (Int) -> Unit,
        onError: (String) -> Unit,
        onReady: () -> Unit = {}
    ) {
        this.surface = surface
        outerOnExit = onExit
        outerOnError = onError
        outerOnReady = onReady
        reportedFailure = false
        logStartOffset = runCatching { File(spec.logPath).length() }.getOrDefault(0L)
        logWritten = false
        readySent = false
        forcedStarted = false
        jvmLaunched = false
        runCatching { File(spec.logPath).parentFile?.mkdirs() }
        Thread {
            LaunchTrace.mark(context, "native-thread")
            // Native library loading must stay off the UI thread.
            LaunchTrace.mark(context, "fcl-init-start")
            val initError = runCatching { FCLBridge.init(context) }.exceptionOrNull()
            LaunchTrace.mark(context, "fcl-init-end", "error=${initError?.javaClass?.simpleName ?: "none"}")
            if (initError != null) {
                val message = initError.message ?: initError.javaClass.simpleName
                if (spec.logPath.isNotBlank()) {
                    runCatching {
                        val log = File(spec.logPath)
                        log.parentFile?.mkdirs()
                        log.appendText("原生运行库初始化失败：$message\n${initError.stackTraceToString()}")
                    }
                }
                postUi { onError("原生运行库初始化失败：$message") }
                return@Thread
            }
            LaunchTrace.mark(context, "assets-start")
            val assetsError = runCatching { ensureRuntimeAssets(context) }.exceptionOrNull()
            LaunchTrace.mark(context, "assets-end", "error=${assetsError?.message?.take(120) ?: "none"}")
            if (assetsError != null) {
                fail(context, FailCategory.ASSETS_INCOMPLETE, assetsError.message ?: assetsError.javaClass.simpleName)
                return@Thread
            }
            beginAttempt(context, spec)
        }.apply { name = "tcl-native-init"; isDaemon = true }.start()
    }

    // Exactly one JVM per game process; re-entering it from the exit callback crashes the native layer.
    private fun beginAttempt(context: Context, spec: Spec) {
        LaunchTrace.mark(context, "begin-attempt", "renderer=${spec.renderer}")
        val resolved = RendererPolicy.resolveRenderer(context, spec.renderer, spec.version)
        if (resolved.renderer == RendererPolicy.GL4ES && resolved.reason != null &&
            resolved.reason!!.contains(RendererPolicy.GL4ES_LIB)
        ) {
            fail(context, FailCategory.RENDERER_UNAVAILABLE, resolved.reason)
            return
        }
        LaunchTrace.mark(context, "renderer-resolved", resolved.pojavId)
        if (resolved.renderer != RendererPolicy.GL4ES && !probeRendererLoad(context, spec, resolved)) {
            fail(context, FailCategory.RENDERER_UNAVAILABLE,
                "渲染库 ${resolved.glName} 无法加载，请在实例设置里切换渲染器")
            return
        }

        val args = runCatching { buildArgs(context, spec, resolved) }.getOrElse { t ->
            val category = if (t is LaunchAbort) t.category else FailCategory.OTHER
            fail(context, category, t.message ?: t.javaClass.simpleName)
            return
        }

        val bridge = FCLBridge()
        currentBridge = bridge
        bridge.logPath = spec.logPath
        bridge.gameDir = spec.dataRoot
        bridge.renderer = resolved.pojavId
        bridge.java = spec.javaPath
        writeSelfCheck(context, spec, resolved, args)

        val callback = object : FCLBridgeCallback {
            override fun onCursorModeChange(mode: Int) {}

            override fun onLog(log: String) {
                val lower = log.lowercase()
                if (launcherLogPrefixes.any { lower.trimStart().startsWith(it) }) return
                appendGameLog(spec.logPath, log)
                // Pre-JVM probe lines include library paths; only output after launchJVM()
                // confirms the game started.
                if (!readySent && jvmLaunched && !lower.contains("dlopen:") &&
                    (lower.contains("lwjgl") || lower.contains("setting user") ||
                        lower.contains("openal") || lower.contains("sound engine") ||
                        lower.contains("created display") || lower.contains("using GL") ||
                        lower.contains("minecraft") || lower.contains("launchwrapper"))
                ) {
                    readySent = true
                    postUi { outerOnReady?.invoke() }
                }
            }

            override fun onExit(code: Int) {
                handleExit(context, spec, resolved, code)
            }
        }

        bridge.thread = Thread({ runGame(context, bridge, spec, resolved, args) }, "tcl-game")
            .apply { priority = Thread.MAX_PRIORITY }

        (context as? Activity)?.runOnUiThread {
            LaunchTrace.mark(context, "bridge-execute")
            runCatching { bridge.execute(surface, callback) }
                .onFailure { fail(context, FailCategory.OTHER, it.message ?: it.javaClass.simpleName) }
        } ?: fail(context, FailCategory.OTHER, "游戏只能在 Activity 中启动")
    }

    private fun probeRendererLoad(
        context: Context,
        spec: Spec,
        resolved: RendererPolicy.ResolvedRenderer
    ): Boolean {
        val lib = File(context.applicationInfo.nativeLibraryDir, resolved.glName)
        if (!lib.isFile) return false
        return runCatching {
            val bridge = FCLBridge()
            bridge.setThread(Thread.currentThread())
            bridge.setLogPath(spec.logPath)
            val lwjglNatives = File(context.filesDir, "runtime/lwjgl/natives")
            val libPath = JavaRuntime.libraryPath(
                context,
                spec.javaPath,
                lwjglNatives
            )
            bridge.setLdLibraryPath(libPath)
            if (resolved.isMg) {
                bridge.setenv("LIBGL_ES", "3")
                bridge.setenv("LIBGL_EGL", resolved.eglName)
                bridge.setenv("MG_DIR_PATH", MobileGluesConfig.prepare(context).absolutePath)
            } else {
                bridge.setenv("LIBGL_ES", "2")
            }
            bridge.dlopen(lib.absolutePath) != 0L
        }.getOrDefault(false)
    }

    private fun applyLaunchPriority(context: Context) {
        LauncherPrefs.syncFromDisk()
        val level = LauncherPrefs.settingInt("LaunchPriority", 1).coerceIn(0, 4)
        val nice = when (level) {
            0 -> android.os.Process.THREAD_PRIORITY_DISPLAY
            2 -> android.os.Process.THREAD_PRIORITY_BACKGROUND
            3 -> android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY
            4 -> android.os.Process.THREAD_PRIORITY_URGENT_AUDIO
            else -> android.os.Process.THREAD_PRIORITY_DEFAULT
        }
        val applied = runCatching {
            android.os.Process.setThreadPriority(nice)
            nice
        }.getOrElse {
            runCatching {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY)
                android.os.Process.THREAD_PRIORITY_DISPLAY
            }.getOrDefault(android.os.Process.THREAD_PRIORITY_DEFAULT)
        }
        LaunchTrace.mark(context, "launch-priority level=$level nice=$applied")
    }

    private fun runGame(
        context: Context,
        bridge: FCLBridge,
        spec: Spec,
        resolved: RendererPolicy.ResolvedRenderer,
        args: List<String>
    ) {
        var exit = -1
        LaunchTrace.mark(context, "run-game")
        applyLaunchPriority(context)
        try {
            val layout = JavaRuntime.layout(spec.javaPath)
                ?: throw LaunchAbort(FailCategory.JRE_MISSING, "未找到内置 Java，请先在设置中重新安装 Java 运行时")
            if (!JreManager.isComplete(File(spec.javaPath))) {
                throw LaunchAbort(FailCategory.JRE_CORRUPT, "Java 运行时缺少 libjava/libjvm，请在设置中重新安装 Java")
            }

            val nativeDir = context.applicationInfo.nativeLibraryDir
            val lwjglDir = File(context.filesDir, "runtime/lwjgl")
            val lwjglNatives = File(lwjglDir, "natives")
            val libPath = JavaRuntime.libraryPath(
                context, spec.javaPath, lwjglNatives
            )
            val modLoaders = detectModLoaders(spec)
            writeGameOptions(spec)

            val env = linkedMapOf(
                "HOME" to spec.dataRoot,
                "JAVA_HOME" to layout.home.absolutePath,
                "FCL_NATIVEDIR" to nativeDir,
                "POJAV_NATIVEDIR" to nativeDir,
                "TMPDIR" to context.cacheDir.absolutePath,
                "PATH" to File(layout.home, "bin").absolutePath + ":" + originalPath,
                "LD_LIBRARY_PATH" to libPath,
                "POJAV_RENDERER" to resolved.pojavId,
                "POJAVEXEC_EGL" to resolved.eglName,
                "ALSOFT_DRIVERS" to "opensl",
                "FORCE_VSYNC" to "false",
                "DALVIK_JAVAVM" to FCLBridge.getJavaVMPointer().toString(),
                "DALVIK_APPLICATION" to FCLBridge.jObjectToString(context.applicationContext).orEmpty()
            )
            if (modLoaders.contains("forge")) env["INST_FORGE"] = "1"
            if (modLoaders.contains("neoforge")) env["INST_NEOFORGE"] = "1"
            if (modLoaders.contains("fabric")) env["INST_FABRIC"] = "1"
            if (modLoaders.contains("quilt")) env["INST_QUILT"] = "1"
            if (modLoaders.contains("optifine")) env["INST_OPTIFINE"] = "1"
            if (modLoaders.contains("liteloader")) env["INST_LITELOADER"] = "1"

            if (resolved.isMg) {
                val mgDir = MobileGluesConfig.prepare(context)
                env["LIBGL_ES"] = "3"
                env["LIBGL_EGL"] = resolved.eglName
                env["MG_DIR_PATH"] = mgDir.absolutePath
                if (LauncherPrefs.settingBool("MgCountLaunch", true)) env["MG_COUNT_LAUNCH"] = "1"
            } else {
                env["LIBGL_ES"] = "2"
                env["LIBGL_MIPMAP"] = "3"
                env["LIBGL_NORMALIZE"] = "1"
                env["LIBGL_NOINTOVLHACK"] = "1"
                env["LIBGL_NOERROR"] = "1"
            }

            // SDL needs absolute paths to bundled GL/EGL files.
            val eglFile = File(nativeDir, resolved.eglName)
            if (eglFile.isFile) env["SDL_EGL_LIBRARY"] = eglFile.absolutePath
            val glFile = File(nativeDir, resolved.glName)
            if (glFile.isFile) env["SDL_OPENGL_LIBRARY"] = glFile.absolutePath

            env.forEach { (key, value) -> bridge.setenv(key, value) }
            bridge.setLdLibraryPath(libPath)
            LaunchTrace.mark(context, "game-dir", spec.dataRoot)
            bridge.receiveLog("Renderer: ${RendererPolicy.label(resolved.renderer)} (${resolved.pojavId})\n")
            bridge.receiveLog("Env: POJAV_RENDERER=${resolved.pojavId} POJAVEXEC_EGL=${resolved.eglName} SDL_OPENGL=${resolved.glName}\n")

            val jreLoadFailures = openJreLibraries(bridge, layout)
            if (jreLoadFailures.isNotEmpty()) {
                LaunchTrace.mark(context, "jre-dlopen-failed", jreLoadFailures.joinToString(",").take(200))
                bridge.receiveLog("JRE libraries failed to load: ${jreLoadFailures.joinToString(", ")}\n")
            }
            if (!openGraphicsLibraries(bridge, nativeDir, resolved.glName)) {
                throw LaunchAbort(FailCategory.RENDERER_UNAVAILABLE, "内置渲染库无法加载")
            }

            bridge.chdir(spec.dataRoot)
            bridge.setupExitTrap(bridge)
            FCLBridge.initializeHooks()
            val argv = listOf(spec.javaPath) + args
            writeLaunchArgs(context, argv)
            val xmx = argv.firstOrNull { it.startsWith("-Xmx") }?.removePrefix("-Xmx") ?: "?"
            LaunchTrace.mark(context, "launch-jvm", "args=${argv.size} xmx=$xmx")
            jvmLaunched = true
            exit = VMLauncher.launchJVM(argv.toTypedArray())
        } catch (abort: LaunchAbort) {
            bridge.receiveLog("启动中止：${abort.message}\n")
            classifyAndFail(context, abort.category, abort.message.orEmpty())
        } catch (t: Throwable) {
            bridge.receiveLog("启动异常：$t\n")
            classifyAndFail(context, FailCategory.OTHER, t.message ?: t.javaClass.simpleName)
        } finally {
            LaunchTrace.mark(context, "jvm-exited", "code=$exit")
            bridge.onExit(exit)
        }
    }

    // The native logger thread delivers JVM stdout/stderr; persist every chunk.
    private fun appendGameLog(path: String, text: String) {
        if (path.isBlank() || text.isEmpty()) return
        synchronized(logLock) {
            runCatching {
                val file = File(path)
                file.parentFile?.mkdirs()
                if (!logWritten) {
                    file.writeText(text, Charsets.UTF_8)
                    logWritten = true
                    logStartOffset = 0L
                } else {
                    file.appendText(text, Charsets.UTF_8)
                }
            }
        }
    }

    private fun writeLaunchArgs(context: Context, args: List<String>) {
        runCatching {
            val dir = File(context.filesDir, "logs").apply { mkdirs() }
            val file = File(dir, "launch_selfcheck.log")
            if (file.length() > 256 * 1024L) file.delete()
            val masked = ArrayList<String>(args.size)
            var hideNext = false
            for (arg in args) {
                when {
                    hideNext -> { masked.add("***"); hideNext = false }
                    arg == "--accessToken" -> { masked.add(arg); hideNext = true }
                    else -> masked.add(arg)
                }
            }
            FileOutputStream(file, true).use { out ->
                out.write("--- JVM Args ---\n".toByteArray(Charsets.UTF_8))
                masked.forEach { out.write((it + "\n").toByteArray(Charsets.UTF_8)) }
            }
        }
    }

    private class LaunchAbort(val category: FailCategory, message: String) : Exception(message)

    // Preload JRE libraries in dependency order; failures are reported so a
    // broken runtime is visible before JLI_Launch.
    private fun openJreLibraries(bridge: FCLBridge, layout: JavaRuntimeLayout): List<String> {
        val priority = listOf(
            "libjli.so", "libjvm.so", "libtinyiconv.so", "libfreetype.so", "libverify.so", "libjava.so",
            "libnet.so", "libnio.so", "libawt.so", "libawt_headless.so", "libfontmanager.so"
        )
        val all = ArrayList<File>()
        walk(layout.home, all)
        val ordered = all.filter { it.name.endsWith(".so") }
            .sortedBy { priority.indexOf(it.name).let { i -> if (i < 0) 999 else i } }
        val failed = ArrayList<String>()
        ordered.forEach { file ->
            val handle = runCatching { bridge.dlopen(file.absolutePath) }.getOrDefault(0L)
            if (handle == 0L) failed.add(file.name)
        }
        return failed
    }

    // Preload sound, renderer and libSDL3.so before initializeHooks(); the
    // native dlsym hook lazily dlopens SDL3 and crashes the process if that
    // happens from inside the hook.
    private fun openGraphicsLibraries(bridge: FCLBridge, nativeDir: String, glName: String): Boolean {
        val native = File(nativeDir)
        var rendererLoaded = false
        listOf("libopenal.so", glName, "libSDL3.so")
            .forEach { name ->
                val lib = File(native, name)
                if (lib.isFile) {
                    val handle = runCatching { bridge.dlopen(lib.absolutePath) }.getOrDefault(0L)
                    if (name == glName) {
                        rendererLoaded = handle != 0L
                        bridge.receiveLog(
                            "Renderer library $name: ${if (rendererLoaded) "loaded" else "load failed"}\n"
                        )
                    } else if (name == "libSDL3.so" && handle == 0L) {
                        bridge.receiveLog("SDL3 preload failed\n")
                    }
                } else if (name == glName) {
                    bridge.receiveLog("Renderer library missing: $name\n")
                }
            }
        return rendererLoaded
    }

    private fun resolveBundledLib(nativeDir: String, libName: String): String {
        val bundled = File(nativeDir, libName)
        return if (bundled.isFile) bundled.absolutePath else libName
    }

    private fun writeSelfCheck(
        context: Context,
        spec: Spec,
        resolved: RendererPolicy.ResolvedRenderer,
        args: List<String>
    ) {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val layout = JavaRuntime.layout(spec.javaPath)
        val libJava = layout?.let { File(it.libDir, "libjava.so") }
        val libJvm = layout?.let { File(it.jvmDir, "libjvm.so") }
        val requiredNative = listOf(
            "libpojavexec.so", "libfcl.so", "libopenal.so", resolved.glName
        ) + if (resolved.eglName != RendererPolicy.SYSTEM_EGL) listOf(resolved.eglName) else emptyList()
        val missingNative = requiredNative.filter { !File(nativeDir, it).isFile }
        val cpIndex = args.indexOf("-cp")
        val cpEntries = if (cpIndex >= 0 && cpIndex + 1 < args.size) {
            args[cpIndex + 1].split(File.pathSeparator).filter { it.isNotBlank() }
        } else emptyList()
        val missingCp = cpEntries.count { !File(it).isFile }
        val clientJarArg = args.firstOrNull { it.startsWith("-Dminecraft.client.jar=") }
            ?.removePrefix("-Dminecraft.client.jar=").orEmpty()
        val jli = layout?.let { File(it.jliDir, "libjli.so") }
        val cacioDir = File(
            context.filesDir,
            if (JavaRuntime.majorVersion(layout?.home ?: File(spec.javaPath)) <= 8) {
                "runtime/caciocavallo"
            } else "runtime/caciocavallo17"
        )
        val xmxArg = args.firstOrNull { it.startsWith("-Xmx") }?.removePrefix("-Xmx").orEmpty()
        val memInfo = android.app.ActivityManager.MemoryInfo()
        runCatching {
            (context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager)
                .getMemoryInfo(memInfo)
        }
        val lines = listOf(
            "--- 启动自检 ---",
            "Java 路径: ${spec.javaPath} (存在=${File(spec.javaPath).isFile})",
            "Java 版本: ${JavaRuntime.majorVersion(layout?.home ?: File(spec.javaPath))}",
            "JRE 目录: ${layout?.home?.absolutePath ?: "未识别"}",
            "libjava.so: ${libJava?.isFile ?: false}  libjvm.so: ${libJvm?.isFile ?: false}",
            "原生目录: $nativeDir",
            "缺失原生库: ${if (missingNative.isEmpty()) "无" else missingNative.joinToString("、")}",
            "渲染器库: ${resolved.glName} (存在=${File(nativeDir, resolved.glName).isFile})",
            "渲染器: ${RendererPolicy.label(resolved.renderer)}  ID=${resolved.pojavId}  EGL=${resolved.eglName}  GL=${resolved.glName}",
            "渲染器降级: ${resolved.downgraded}  原因: ${resolved.reason ?: "无"}",
            "启动参数条数: ${args.size}",
            "Classpath 条目: ${cpEntries.size} (缺失 $missingCp)",
            "主类: ${args.getOrNull(args.indexOf("mio.Wrapper") + 1).orEmpty().ifBlank { "未识别" }}",
            "客户端 JAR: ${clientJarArg.ifBlank { "未设置" }} (存在=${clientJarArg.isNotBlank() && File(clientJarArg).isFile})",
            "libjli.so: ${jli?.absolutePath ?: "未识别"} (存在=${jli?.isFile ?: false})",
            "Cacio 目录: ${cacioDir.absolutePath} (存在=${cacioDir.isDirectory})",
            "Xmx: ${xmxArg.ifBlank { "未设置" }}  可用内存: ${memInfo.availMem / 1024L / 1024L}MB  低内存: ${memInfo.lowMemory}",
            "内存档位: ${if (LauncherPrefs.settingInt("LaunchRamType", 0) == 0) "自动" else "自定义"}  可设上限: ${AutoRam.maxSettingMb(context)}MB",
            "GC 参数: ${args.filter { (it.startsWith("-XX:+Use") && it.endsWith("GC")) || it.startsWith("-XX:MaxGCPauseMillis") }.joinToString("、").ifBlank { "无（JVM 默认）" }}",
            "Java 分支: ${if (JavaRuntime.majorVersion(layout?.home ?: File(spec.javaPath)) <= 8) "Java 8 (bootclasspath/p)" else "Java 9+ (bootclasspath/a)"}  模块开放参数: ${args.count { it.startsWith("--add-exports") || it.startsWith("--add-opens") }} 项  cmp位置: ${args.indexOf("-cp")}/${args.size}"
        )
        // Keep launch self-checks out of latest.log, which redirectStdio() and
        // LaunchTrace.gameLogTail() use for real JVM output.
        runCatching {
            val dir = File(context.filesDir, "logs")
            dir.mkdirs()
            FileOutputStream(File(dir, "launch_selfcheck.log"), true).use { out ->
                lines.forEach { out.write((it + "\n").toByteArray(Charsets.UTF_8)) }
            }
        }
    }

    private fun handleExit(
        context: Context,
        spec: Spec,
        resolved: RendererPolicy.ResolvedRenderer,
        code: Int
    ) {
        LaunchTrace.mark(context, "handle-exit", "code=$code started=$gameStarted forcedPanel=$forcedStarted")
        if (reportedFailure) return
        if (code == 0) {
            if (!gameStarted) {
                classifyAndFail(
                    context,
                    FailCategory.OTHER,
                    "游戏核心尚未启动就已退出（退出码 0），请查看 latest.log 或切换渲染器后重试"
                )
                return
            }
            postUi { outerOnExit?.invoke(0) }
            return
        }
        val tail = runCatching { tailLog(spec.logPath) }.getOrDefault("")
        val category = classifyExit(code, tail)
        val graphicsFailure = category == FailCategory.GL_EGL_INIT ||
            category == FailCategory.GL_VERSION || category == FailCategory.RENDERER_UNAVAILABLE
        val suggestion = if (graphicsFailure) {
            RendererPolicy.fallback(context, resolved, spec.version)?.let {
                "；下次启动可改用 ${RendererPolicy.label(it.renderer)}"
            }.orEmpty()
        } else ""
        // Surface the real JVM error instead of a generic "check latest.log".
        val errorLines = tail.lines().filter { line ->
            val l = line.lowercase(Locale.US)
            "error" in l || "exception" in l || "caused by" in l || "could not" in l ||
                "unable to" in l || "failed" in l || "错误" in l || "异常" in l || "失败" in l
        }.takeLast(3).joinToString(" | ").take(240)
        val detail = buildString {
            append(reasonFor(category, tail))
            if (category == FailCategory.OTHER && errorLines.isNotBlank()) {
                append("：").append(errorLines)
            }
            append(suggestion)
        }
        // Report and let the crash UI close the process. Never start a second JVM here.
        classifyAndFail(context, category, detail)
    }

    private fun fail(context: Context, category: FailCategory, message: String) {
        if (reportedFailure) return
        reportedFailure = true
        LaunchTrace.mark(context, "fail", "$category ${message.take(160)}")
        val detail = actionableMessage(category, message)
        postUi { outerOnError?.invoke(detail) }
    }

    private fun classifyAndFail(context: Context, category: FailCategory, message: String) {
        fail(context, category, message)
    }

    // Launcher-written lines must not be read as GL failures; matching a bare
    // "egl"/"gles" substring misclassified every exit as GL_EGL_INIT.
    private val launcherLogPrefixes = listOf(
        "--- 启动自检 ---", "java 路径:", "java 版本:", "jre 目录:", "libjava.so:",
        "原生目录:", "缺失原生库:", "渲染器库:", "渲染器:", "渲染器降级:",
        "启动参数条数:", "主类:", "内存档位:", "gc 参数:", "java 分支:", "renderer:", "env:", "renderer library", "invoke ", "========"
    )

    private fun classifyExit(code: Int, tail: String): FailCategory {
        val source = tail.lowercase(Locale.US).lines()
            .filterNot { line -> launcherLogPrefixes.any { line.trimStart().startsWith(it) } }
            .joinToString("\n")
        return when {
            "unsupportedclassversionerror" in source -> FailCategory.JRE_CORRUPT
            "unsatisfiedlinkerror" in source && (
                "libjava" in source || "libjvm" in source || "libjli" in source
            ) -> FailCategory.JRE_CORRUPT
            "egl_bad_" in source || "eglinitialize" in source || "could not create egl" in source ||
                "eglcontext" in source || "glfw error" in source || "opengl context" in source ||
                "gl context" in source || "could not create gl" in source -> FailCategory.GL_EGL_INIT
            // 不能只匹配 "gl version"：崩溃报告的系统信息行里也会出现
            // "Backend API: ... GL version 4.0.0"，会把所有游戏崩溃误判成 GL 版本不足。
            "opengl es version" in source || "gl version is insufficient" in source ||
                "gl version insufficient" in source || "version is insufficient" in source ||
                "opengl es 3." in source && ("required" in source || "unsupported" in source) ->
                FailCategory.GL_VERSION
            "modlauncher" in source || "fabricloader" in source || "forge" in source ||
                "mixin" in source -> FailCategory.MOD_LOADER
            else -> FailCategory.OTHER
        }
    }

    private fun reasonFor(category: FailCategory, tail: String): String = when (category) {
        FailCategory.JRE_MISSING -> "未找到内置 Java，请先在设置中重新安装 Java 运行时"
        FailCategory.JRE_CORRUPT -> "Java 运行时缺少 libjava/libjvm，请在设置中重新安装 Java"
        FailCategory.ASSETS_INCOMPLETE -> "运行库解压不完整，请重新安装启动器"
        FailCategory.RENDERER_UNAVAILABLE -> "所选渲染器缺少必要的原生库，请在实例设置里切换其他渲染器"
        FailCategory.GL_EGL_INIT -> "图形渲染初始化失败，可切换渲染器后重试"
        FailCategory.GL_VERSION -> "设备 OpenGL 版本不足，建议切换到 GL4ES 渲染器"
        FailCategory.MOD_LOADER -> "模组或加载器依赖不完整"
        FailCategory.OTHER -> "请查看 latest.log 末尾日志"
    }

    private fun actionableMessage(category: FailCategory, detail: String): String = when (category) {
        FailCategory.JRE_MISSING -> reasonFor(category, detail)
        FailCategory.JRE_CORRUPT -> reasonFor(category, detail)
        FailCategory.ASSETS_INCOMPLETE -> reasonFor(category, detail)
        FailCategory.RENDERER_UNAVAILABLE ->
            if (detail.isNotBlank() && detail != reasonFor(category, detail)) {
                "${reasonFor(category, detail)}：$detail"
            } else reasonFor(category, detail)
        FailCategory.GL_EGL_INIT, FailCategory.GL_VERSION ->
            if (detail.isNotBlank() && detail != reasonFor(category, detail)) detail
            else reasonFor(category, detail)
        FailCategory.MOD_LOADER -> reasonFor(category, detail)
        FailCategory.OTHER -> detail
    }

    private fun tailLog(logPath: String): String {
        val file = File(logPath)
        if (!file.isFile) return ""
        return runCatching {
            val maxBytes = 256 * 1024L
            val raf = java.io.RandomAccessFile(file, "r")
            raf.use {
                val len = it.length()
                // Never classify on stale self-check blocks from previous launches.
                val start = maxOf(logStartOffset.coerceIn(0L, len), len - maxBytes)
                it.seek(start)
                val bytes = ByteArray((len - start).toInt())
                it.readFully(bytes)
                String(bytes, Charsets.UTF_8).lines().takeLast(120).joinToString("\n")
            }
        }.getOrDefault("")
    }

    // JVM argument pipeline: cacio/basic -D options -> version and user JVM
    // options -> purge owned keys -> final args -> -cp -> add-exports ->
    // mio.Wrapper -> main class -> game args. All Java versions share this
    // path; only actualMajor branches.

    private data class VersionJvmArgs(
        val options: List<String>,
        val classpath: String,
        val mainClass: String
    )

    private fun parseVersionJvmArgs(raw: List<String>): VersionJvmArgs {
        val cpIndex = raw.indexOf("-cp")
        if (cpIndex < 0 || cpIndex + 2 >= raw.size) {
            throw LaunchAbort(FailCategory.OTHER, "缺少 -cp 参数")
        }
        return VersionJvmArgs(
            options = raw.subList(0, cpIndex).toList(),
            classpath = raw[cpIndex + 1],
            mainClass = raw[cpIndex + 2]
        )
    }

    // Skip -D keys already supplied by version/user args; non -D options
    // deduplicate by full value so version JSON module args stay intact.
    private fun addOverridable(target: MutableList<String>, source: List<String>, supplied: List<String>) {
        source.forEach { option ->
            if (option.startsWith("-D")) {
                val key = option.substringBefore('=')
                if (supplied.none { it.startsWith(key) }) target.add(option)
            } else if (option !in supplied) {
                target.add(option)
            }
        }
    }

    // Java 8 and Java 9+ need different AWT stacks; never mix them.
    private fun cacioJavaArgs(spec: Spec, isJava8: Boolean, cacioDir: File): List<String> {
        val args = ArrayList<String>()
        args.add("-Djava.awt.headless=false")
        args.add("-Dcacio.managed.screensize=${spec.width}x${spec.height}")
        args.add("-Dcacio.font.fontmanager=sun.awt.X11FontManager")
        args.add("-Dcacio.font.fontscaler=sun.font.FreetypeFontScaler")
        args.add("-Dswing.defaultlaf=javax.swing.plaf.nimbus.NimbusLookAndFeel")
        if (isJava8) {
            args.add("-Dawt.toolkit=net.java.openjdk.cacio.ctc.CTCToolkit")
            args.add("-Djava.awt.graphicsenv=net.java.openjdk.cacio.ctc.CTCGraphicsEnvironment")
        } else {
            args.add("-Dawt.toolkit=com.github.caciocavallosilano.cacio.ctc.CTCToolkit")
            args.add("-Djava.awt.graphicsenv=com.github.caciocavallosilano.cacio.ctc.CTCGraphicsEnvironment")
            File(cacioDir, "cacio-agent.jar").takeIf { it.isFile }?.let {
                args.add("-javaagent:${it.absolutePath}")
            }
            args.addAll(CACIO_MODULE_OPENS)
        }
        val jars = cacioDir.listFiles { file -> file.isFile && file.name.endsWith(".jar") }
            ?.sortedBy { it.name }?.joinToString(":") { it.absolutePath }.orEmpty()
        if (jars.isNotBlank()) {
            args.add("-Xbootclasspath/${if (isJava8) "p" else "a"}:$jars")
        }
        return args
    }

    // Base -D options shared by all Java versions.
    private fun launcherJavaOptions(
        context: Context,
        spec: Spec,
        layout: JavaRuntimeLayout,
        actualMajor: Int,
        clientJar: File,
        nativeDir: String
    ): List<String> {
        val args = ArrayList<String>()
        args.add("-Dfile.encoding=UTF-8")
        args.add("-Duser.language=${Locale.getDefault().language}")
        args.add("-Duser.country=${Locale.getDefault().country}")
        args.add("-Duser.timezone=${TimeZone.getDefault().id}")
        args.add("-Dos.name=Linux")
        args.add("-Dos.version=Android-${Build.VERSION.RELEASE}")
        args.add("-Duser.home=${spec.dataRoot}")
        args.add("-Djava.io.tmpdir=${context.cacheDir.absolutePath}")
        args.add("-Djna.boot.library.path=$nativeDir")
        args.add("-Dorg.lwjgl.vulkan.libname=libvulkan.so")
        args.add("-Dglfwstub.initEgl=false")
        args.add("-Dfml.earlyprogresswindow=false")
        args.add("-Dloader.disable_forked_guis=true")
        args.add("-Dsodium.checks.issue2561=false")
        args.add("-Djdk.lang.Process.launchMechanism=FORK")
        args.add("-Dcpu.name=${cpuName()}")
        args.add("-Dminecraft.client.jar=${clientJar.absolutePath}")
        args.add("-Dfml.ignoreInvalidMinecraftCertificates=true")
        args.add("-Dfml.ignorePatchDiscrepancies=true")
        args.add("-Djava.rmi.server.useCodebaseOnly=true")
        args.add("-Dcom.sun.jndi.rmi.object.trustURLCodebase=false")
        args.add("-Dcom.sun.jndi.cosnaming.object.trustURLCodebase=false")
        args.add("-Dlog4j2.formatMsgNoLookups=true")
        if (actualMajor < 19) {
            args.add("-Dsun.stdout.encoding=UTF-8")
            args.add("-Dsun.stderr.encoding=UTF-8")
        } else {
            args.add("-Dstdout.encoding=UTF-8")
            args.add("-Dstderr.encoding=UTF-8")
        }
        File(layout.home, "resolv.conf").takeIf { it.isFile }?.let {
            args.add("-Dext.net.resolvPath=${it.absolutePath}")
        }
        // BASE64 intrinsics only affect x86_64/amd64, and JDK 8 lacks the
        // flag; arm64 never emits it.
        if (needsBase64IntrinsicsDisabled(actualMajor, layout.arch)) {
            args.add("-XX:-UseBASE64Intrinsics")
        }
        return args
    }

    private fun needsBase64IntrinsicsDisabled(major: Int, arch: String): Boolean {
        // x86_64/amd64 only; this build ships arm64-v8a so the branch is
        // never taken. Exact patch-level gating is skipped as conservative.
        if (arch != "x86_64" && arch != "amd64") return false
        return major in setOf(18, 19, 20, 22, 23, 24, 26)
    }

    // Final options appended after purge; version/user args cannot override them.
    private fun finalJavaArgs(
        ramMb: Int,
        minRamMb: Int?,
        libraryPath: String,
        nativeDir: String,
        lwjglNatives: File,
        glAbs: String,
        eglAbs: String
    ): List<String> {
        val args = ArrayList<String>()
        // Emit -Xms only when the user configured a fixed minimum; otherwise
        // keep the initial heap small.
        if (minRamMb != null) args.add("-Xms${minRamMb}M")
        args.add("-Xmx${ramMb}M")
        args.add("-Djava.library.path=$libraryPath")
        args.add("-Dorg.lwjgl.opengl.libname=$glAbs")
        args.add("-Dorg.lwjgl.egl.libname=$eglAbs")
        args.add("-Dorg.lwjgl.openal.libname=$nativeDir/libopenal.so")
        // Point at the LWJGL natives libfreetype.so, not the older JRE copy;
        // add only when the file exists.
        File(lwjglNatives, "libfreetype.so").takeIf { it.isFile }?.let {
            args.add("-Dorg.lwjgl.freetype.libname=${it.absolutePath}")
        }
        args.add("-Dorg.lwjgl.spvc.libname=spirv-cross-c-shared")
        args.add("-Dorg.lwjgl.system.allocator=system")
        args.add("-Dorg.lwjgl.librarypath=${lwjglNatives.absolutePath}")
        args.add("-XX:ActiveProcessorCount=${Runtime.getRuntime().availableProcessors().coerceAtLeast(2)}")
        return args
    }

    // Classpath order: lwjgl core, merged modules, remaining jars, then the
    // LWJGL2 bridge last.
    private fun buildLaunchClassPath(
        versionClasspath: String,
        lwjglDir: File,
        gameDir: File,
        spec: Spec
    ): String {
        val jars = ArrayList<String>()
        File(lwjglDir, "lwjgl.jar").takeIf { it.isFile }?.let { jars.add(it.absolutePath) }
        LWJGL_JARS.forEach { name ->
            File(lwjglDir, name).takeIf { it.isFile }?.let { jars.add(it.absolutePath) }
        }
        if (versionUsesLwjgl2(spec)) {
            File(lwjglDir, "lwjgl-lwjglx.jar").takeIf { it.isFile }?.let { jars.add(it.absolutePath) }
        }
        File(gameDir, "MioLaunchWrapper.jar").takeIf { it.isFile }?.let { jars.add(it.absolutePath) }
        if (versionClasspath.isNotBlank()) {
            jars.addAll(versionClasspath.split(File.pathSeparator).filter { it.isNotBlank() })
        }
        return jars.joinToString(File.pathSeparator)
    }

    private fun buildArgs(context: Context, spec: Spec, resolved: RendererPolicy.ResolvedRenderer): List<String> {
        val layout = JavaRuntime.layout(spec.javaPath)
            ?: throw LaunchAbort(FailCategory.JRE_MISSING, "Java 路径无效")
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val lwjglDir = File(context.filesDir, "runtime/lwjgl")
        val lwjglNatives = File(lwjglDir, "natives")
        val gameDir = File(context.filesDir, "runtime/game")
        val actualMajor = JavaRuntime.majorVersion(layout.home).takeIf { it > 0 } ?: spec.javaMajor
        val isJava8 = actualMajor <= 8
        val cacioDir = File(context.filesDir, if (isJava8) "runtime/caciocavallo" else "runtime/caciocavallo17")
        val clientJar = resolveClientJar(spec.gameRoot, spec.version)
        val libraryPath = JavaRuntime.libraryPath(
            context, spec.javaPath, lwjglNatives
        )
        val version = parseVersionJvmArgs(spec.jvmArgs)
        // The ram value is decided by GameLauncher/AutoRam; read it before purging.
        val ramMb = version.options.firstOrNull { it.startsWith("-Xmx") }
            ?.removePrefix("-Xmx")?.removeSuffix("M")?.toIntOrNull()
            ?.let { AutoRam.clampMb(context, it) }
            ?: AutoRam.recommendedMb(context)
        // Optional fixed minimum heap; absent by default so the VM starts with
        // a small committed heap and grows only as the game needs it.
        val minRamMb = version.options.firstOrNull { it.startsWith("-Xms") }
            ?.removePrefix("-Xms")?.removeSuffix("M")?.toIntOrNull()
            ?.takeIf { it > 0 }?.coerceAtMost(ramMb)
        // Remove every launcher-owned option before de-duplication so stale
        // Java 8 or Java 17+ options never leak across runtimes.
        val purgeArgs = if (isJava8) PURGE_ARGS + JAVA8_GC_PURGE else PURGE_ARGS
        val keptVersionOptions = version.options.filterNot { option ->
            purgeArgs.any { option.startsWith(it) } ||
                (option.startsWith("-javaagent:") &&
                    (option.contains("MioLibPatcher.jar") || option.contains("cacio-agent.jar")))
        }

        // 1) cacio options -> MioLibPatcher agent -> base -D options
        val options = ArrayList<String>()
        addOverridable(options, cacioJavaArgs(spec, isJava8, cacioDir), keptVersionOptions)
        File(gameDir, "MioLibPatcher.jar").takeIf { it.isFile }?.let {
            options.add("-javaagent:${it.absolutePath}")
        }
        addOverridable(
            options,
            launcherJavaOptions(context, spec, layout, actualMajor, clientJar, nativeDir),
            keptVersionOptions
        )

        // 2) version JSON and user JVM options (highest priority except owned keys)
        options.addAll(keptVersionOptions)

        // 3) final args appended after purge and not overridable by user/version
        val glAbs = resolveBundledLib(nativeDir, resolved.glName)
        val eglAbs = resolveBundledLib(nativeDir, resolved.eglName)
        options.addAll(finalJavaArgs(ramMb, minRamMb, libraryPath, nativeDir, lwjglNatives, glAbs, eglAbs))

        // 4) -cp followed by the full classpath
        val launchClassPath = buildLaunchClassPath(version.classpath, lwjglDir, gameDir, spec)
        if (launchClassPath.isBlank() || version.mainClass.isBlank()) {
            throw LaunchAbort(FailCategory.OTHER, "JVM 参数构造失败：classpath 或主类为空")
        }

        // 5) main-class package add-exports -> mio.Wrapper -> main class -> game args
        val exports = if (isJava8) emptyList() else {
            val pkg = version.mainClass.substringBeforeLast('.', "")
            val arg = "--add-exports=$pkg/$pkg=ALL-UNNAMED"
            if (pkg.isBlank() || arg in options) emptyList() else listOf(arg)
        }
        return options + listOf("-cp", launchClassPath) + exports +
            listOf("mio.Wrapper", version.mainClass) + spec.gameArgs
    }

    private fun versionUsesLwjgl2(spec: Spec): Boolean {
        var current = File(spec.gameRoot, "versions/${spec.version}")
        var guard = 0
        while (guard < 8) {
            guard++
            val json = File(current, "${current.name}.json")
            if (!json.isFile) break
            val root = runCatching { JSONObject(json.readText()) }.getOrNull() ?: break
            val libraries = root.optJSONArray("libraries")
            if (libraries != null) {
                for (i in 0 until libraries.length()) {
                    val name = libraries.optJSONObject(i)?.optString("name").orEmpty()
                    if (name.startsWith("org.lwjgl.lwjgl:")) return true
                }
            }
            val parent = root.optString("inheritsFrom")
            if (parent.isBlank()) break
            current = File(spec.gameRoot, "versions/$parent")
        }
        return false
    }

    private fun writeGameOptions(spec: Spec) {
        runCatching {
            val dir = File(spec.dataRoot).apply { mkdirs() }
            val options = File(dir, "options.txt")
            if (!options.isFile) {
                options.writeText("lang:zh_cn\nsoundCategory_master:1.0\n", Charsets.UTF_8)
            }
            val splash = File(dir, "config/splash.properties")
            if (!splash.isFile) {
                splash.parentFile?.mkdirs()
                splash.writeText("enabled=false\n", Charsets.UTF_8)
            }
        }
    }

    private fun resolveClientJar(gameRoot: String, version: String): File {
        val direct = File(gameRoot, "versions/$version/$version.jar")
        if (direct.isFile) return direct
        val json = File(gameRoot, "versions/$version/$version.json")
        val parent = runCatching { JSONObject(json.readText()).optString("inheritsFrom") }.getOrDefault("")
        if (parent.isNotBlank()) {
            val inherited = File(gameRoot, "versions/$parent/$parent.jar")
            if (inherited.isFile) return inherited
        }
        return direct
    }

    private fun detectModLoaders(spec: Spec): Set<String> {
        val names = LinkedHashSet<String>()
        var current = File(spec.gameRoot, "versions/${spec.version}")
        var guard = 0
        while (guard < 8) {
            guard++
            val json = File(current, "${current.name}.json")
            if (!json.isFile) break
            val root = runCatching { JSONObject(json.readText()) }.getOrNull() ?: break
            root.optJSONArray("libraries")?.let { array ->
                for (i in 0 until array.length()) {
                    val name = array.optJSONObject(i)?.optString("name").orEmpty().lowercase()
                    when {
                        name.contains("net.neoforged") || name.contains("neoforge") -> names.add("neoforge")
                        name.contains("minecraftforge") || name.contains("forge") -> names.add("forge")
                        name.contains("fabric-loader") || name.contains("net.fabricmc") -> names.add("fabric")
                        name.contains("quilt-loader") || name.contains("org.quiltmc") -> names.add("quilt")
                        name.contains("optifine") -> names.add("optifine")
                        name.contains("liteloader") -> names.add("liteloader")
                    }
                }
            }
            val parent = root.optString("inheritsFrom")
            if (parent.isBlank()) break
            current = File(spec.gameRoot, "versions/$parent")
        }
        return names
    }

    private fun cpuName(): String {
        val model = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL else ""
        return model.ifBlank { Build.HARDWARE }.ifBlank { Build.DEVICE }
    }

    fun shutdown() {
        runCatching { currentBridge?.isSurfaceDestroyed = true }
        runCatching { android.os.Process.killProcess(android.os.Process.myPid()) }
    }

    fun markSurfaceDestroyed() {
        runCatching { currentBridge?.isSurfaceDestroyed = true }
    }

    fun attachSurface(surface: Surface) {
        runCatching { CallbackBridge.setupBridgeWindow(surface) }
    }

    private fun runtimeMarker(context: Context): File =
        File(File(context.filesDir, "runtime"), ".runtime-version")

    // Cover installs keep filesDir.
    private fun runtimeStamp(context: Context): String = runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        "${BuildConfig.VERSION_CODE}:${info.lastUpdateTime}"
    }.getOrDefault("${BuildConfig.VERSION_CODE}:0")

    private fun clearStaleRuntime(context: Context) {
        val runtime = File(context.filesDir, "runtime")
        val marker = runtimeMarker(context)
        val current = runtimeStamp(context)
        val installed = runCatching { marker.readText().trim() }.getOrDefault("")
        if (installed == current) return
        listOf("lwjgl", "caciocavallo", "caciocavallo17", "game", "forge")
            .map { File(runtime, it) }
            .forEach { dir -> runCatching { dir.deleteRecursively() } }
        runCatching { File(runtime, "authlib-injector.jar").delete() }
        LaunchTrace.mark(context, "runtime-cleared", "from=$installed to=$current")
    }

    fun ensureRuntimeAssets(context: Context, onProgress: (String, Int, Int) -> Unit = { _, _, _ -> }) {
        val runtime = File(context.filesDir, "runtime")
        clearStaleRuntime(context)
        val required = runtimeRequired(context)
        if (required.all { it.isFile && it.length() > 0L }) {
            onProgress("运行库", 1, 1)
            return
        }
        val roots = listOf(
            "runtime/lwjgl" to File(runtime, "lwjgl"),
            "runtime/caciocavallo" to File(runtime, "caciocavallo"),
            "runtime/caciocavallo17" to File(runtime, "caciocavallo17"),
            "runtime/game" to File(runtime, "game"),
            "runtime/forge" to File(runtime, "forge")
        ) + if (context.assets.list("runtime")?.contains("authlib-injector.jar") == true) {
            listOf("runtime/authlib-injector.jar" to File(runtime, "authlib-injector.jar"))
        } else {
            emptyList()
        }
        val total = roots.sumOf { countAssetFiles(context, it.first) }
        var done = 0
        roots.forEach { (assetPath, dest) ->
            copyAssetDir(context, assetPath, dest) { copied ->
                done++
                onProgress(copied, done, total)
            }
        }
        val missing = required.filter { !it.isFile || it.length() == 0L }
        if (missing.isNotEmpty()) {
            throw IllegalStateException("运行库解压不完整：${missing.joinToString("、") { it.name }}")
        }
        runtimeMarker(context).writeText(runtimeStamp(context))
    }

    // Recheck extraction every launch.
    private fun runtimeRequired(context: Context): List<File> {
        val runtime = File(context.filesDir, "runtime")
        return listOf(
            File(runtime, "game/MioLaunchWrapper.jar"),
            File(runtime, "game/MioLibPatcher.jar"),
            File(runtime, "lwjgl/lwjgl.jar"),
            File(runtime, "lwjgl/lwjgl-3.3.3-merged-modules.jar"),
            File(runtime, "lwjgl/lwjgl-lwjglx.jar"),
            File(runtime, "lwjgl/lwjgl-openal.jar"),
            File(runtime, "lwjgl/lwjgl-stb.jar"),
            File(runtime, "lwjgl/lwjgl-tinyfd.jar"),
            File(runtime, "lwjgl/lwjgl-nanovg.jar"),
            File(runtime, "lwjgl/lwjgl-freetype.jar"),
            File(runtime, "lwjgl/natives/liblwjgl.so"),
            File(runtime, "lwjgl/natives/liblwjgl_opengl.so"),
            File(runtime, "lwjgl/natives/liblwjgl_stb.so"),
            File(runtime, "lwjgl/natives/liblwjgl_tinyfd.so"),
            File(runtime, "lwjgl/natives/liblwjgl_nanovg.so"),
            File(runtime, "lwjgl/natives/libfreetype.so"),
            File(runtime, "caciocavallo/version"),
            File(runtime, "caciocavallo17/version"),
            File(runtime, "caciocavallo17/cacio-agent.jar"),
            File(runtime, "forge/ForgeInstallerBridge.jar")
        )
    }

    private fun countAssetFiles(context: Context, assetPath: String): Int {
        val children = context.assets.list(assetPath).orEmpty()
        return if (children.isEmpty()) 1 else children.sumOf { countAssetFiles(context, "$assetPath/$it") }
    }

    private fun copyAssetDir(
        context: Context,
        assetPath: String,
        dest: File,
        onFile: (String) -> Unit = {}
    ) {
        val children = context.assets.list(assetPath).orEmpty()
        if (children.isEmpty()) {
            onFile(assetPath.substringAfterLast('/'))
            dest.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            }
            if (dest.name.endsWith(".so")) dest.setExecutable(true, false)
            return
        }
        dest.mkdirs()
        for (child in children) {
            copyAssetDir(context, "$assetPath/$child", File(dest, child), onFile)
        }
    }

    private fun walk(dir: File, out: MutableList<File>) {
        dir.listFiles()?.forEach { file ->
            if (file.isDirectory) walk(file, out) else out.add(file)
        }
    }
}
