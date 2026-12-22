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

    private var currentBridge: FCLBridge? = null
    private val originalPath = System.getenv("PATH").orEmpty()

    @Volatile private var attempts = 0
    private var surface: Surface? = null
    private var outerOnExit: ((Int) -> Unit)? = null
    private var outerOnError: ((String) -> Unit)? = null
    private var outerOnReady: (() -> Unit)? = null
    @Volatile private var readySent = false
    @Volatile private var forcedStarted = false
    @Volatile private var jvmLaunched = false
    @Volatile private var reportedFailure = false
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    // "Started" means a ready log line or a real launchJVM() call.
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
        attempts = 0
        reportedFailure = false
        readySent = false
        forcedStarted = false
        jvmLaunched = false
        runCatching { File(spec.logPath).parentFile?.mkdirs() }
        Thread {
            LaunchTrace.mark(context, "native-thread")
            // Loading the native libraries on the UI thread blocks the launch panel's first frames.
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
            beginAttempt(context, spec, null)
        }.apply { name = "tcl-native-init"; isDaemon = true }.start()
    }

    private fun beginAttempt(context: Context, spec: Spec, prior: RendererPolicy.ResolvedRenderer?) {
        LaunchTrace.mark(context, "begin-attempt", "renderer=${spec.renderer} attempt=$attempts")
        val resolved = prior ?: RendererPolicy.resolveRenderer(context, spec.renderer, spec.version)
        if (resolved.renderer == RendererPolicy.GL4ES && resolved.reason != null &&
            resolved.reason!!.contains(RendererPolicy.GL4ES_LIB)
        ) {
            fail(context, FailCategory.RENDERER_UNAVAILABLE, resolved.reason)
            return
        }
        LaunchTrace.mark(context, "renderer-resolved", resolved.pojavId)
        if (resolved.renderer != RendererPolicy.GL4ES && !probeRendererLoad(context, spec, resolved)) {
            val fallback = RendererPolicy.fallback(context, resolved)
            if (fallback != null) {
                attempts++
                beginAttempt(context, spec, fallback)
            } else {
                fail(context, FailCategory.RENDERER_UNAVAILABLE, "内置渲染库无法加载")
            }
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
        writeSelfCheck(context, spec, resolved, args, bridge)

        val callback = object : FCLBridgeCallback {
            override fun onCursorModeChange(mode: Int) {}

            override fun onLog(log: String) {
                val lower = log.lowercase()
                if (!readySent && (lower.contains("lwjgl") || lower.contains("setting user") ||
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
            val versionNatives = File(File(spec.gameRoot, "versions/${spec.version}"), "natives")
            val libPath = JavaRuntime.libraryPath(
                context,
                spec.javaPath,
                lwjglNatives,
                listOf(versionNatives, File(context.applicationInfo.nativeLibraryDir))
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

    private fun runGame(
        context: Context,
        bridge: FCLBridge,
        spec: Spec,
        resolved: RendererPolicy.ResolvedRenderer,
        args: List<String>
    ) {
        var exit = -1
        LaunchTrace.mark(context, "run-game")
        try {
            val layout = JavaRuntime.layout(spec.javaPath)
                ?: throw LaunchAbort(FailCategory.JRE_MISSING, "未找到内置 Java，请先在设置中重新安装 Java 运行时")
            if (!JreManager.isComplete(File(spec.javaPath))) {
                throw LaunchAbort(FailCategory.JRE_CORRUPT, "Java 运行时缺少 libjava/libjvm，请在设置中重新安装 Java")
            }

            val nativeDir = context.applicationInfo.nativeLibraryDir
            val lwjglDir = File(context.filesDir, "runtime/lwjgl")
            val lwjglNatives = File(lwjglDir, "natives")
            val versionNatives = File(File(spec.gameRoot, "versions/${spec.version}"), "natives")
            val libPath = JavaRuntime.libraryPath(
                context, spec.javaPath, lwjglNatives, listOf(versionNatives, File(nativeDir))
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

            // SDL resolves GL/EGL by absolute path; only set when the bundled file actually exists.
            val eglFile = File(nativeDir, resolved.eglName)
            if (eglFile.isFile) env["SDL_EGL_LIBRARY"] = eglFile.absolutePath
            val glFile = File(nativeDir, resolved.glName)
            if (glFile.isFile) env["SDL_OPENGL_LIBRARY"] = glFile.absolutePath

            env.forEach { (key, value) -> bridge.setenv(key, value) }
            bridge.setLdLibraryPath(libPath)
            bridge.receiveLog("Renderer: ${RendererPolicy.label(resolved.renderer)} (${resolved.pojavId})\n")
            bridge.receiveLog("Env: POJAV_RENDERER=${resolved.pojavId} POJAVEXEC_EGL=${resolved.eglName} SDL_OPENGL=${resolved.glName}\n")

            openJreLibraries(bridge, layout)
            if (!openGraphicsLibraries(bridge, nativeDir, resolved.glName)) {
                throw LaunchAbort(FailCategory.RENDERER_UNAVAILABLE, "内置渲染库无法加载")
            }

            bridge.chdir(spec.dataRoot)
            bridge.setupExitTrap(bridge)
            FCLBridge.initializeHooks()
            LaunchTrace.mark(context, "launch-jvm", "args=${args.size}")
            jvmLaunched = true
            exit = VMLauncher.launchJVM((listOf(spec.javaPath) + args).toTypedArray())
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

    private class LaunchAbort(val category: FailCategory, message: String) : Exception(message)

    // Reference JRE dlopen order: jli, jvm, freetype, verify, java, net, nio, awt, awt_headless.
    private fun openJreLibraries(bridge: FCLBridge, layout: JavaRuntimeLayout) {
        val priority = listOf(
            "libjli.so", "libjvm.so", "libfreetype.so", "libverify.so", "libjava.so",
            "libnet.so", "libnio.so", "libawt.so", "libawt_headless.so", "libfontmanager.so"
        )
        val all = ArrayList<File>()
        walk(layout.home, all)
        val ordered = all.filter { it.name.endsWith(".so") }
            .sortedBy { priority.indexOf(it.name).let { i -> if (i < 0) 999 else i } }
        ordered.forEach { runCatching { bridge.dlopen(it.absolutePath) } }
    }

    private fun openGraphicsLibraries(bridge: FCLBridge, nativeDir: String, glName: String): Boolean {
        val native = File(nativeDir)
        var rendererLoaded = false
        listOf("libopenal.so", glName, "libawt_xawt.so", "libawt_headless.so", "libjnidispatch.so", "libandroidnsbypass.so")
            .forEach { name ->
                val lib = File(native, name)
                if (lib.isFile) {
                    val handle = runCatching { bridge.dlopen(lib.absolutePath) }.getOrDefault(0L)
                    if (name == glName) {
                        rendererLoaded = handle != 0L
                        bridge.receiveLog(
                            "Renderer library $name: ${if (rendererLoaded) "loaded" else "load failed"}\n"
                        )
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
        args: List<String>,
        bridge: FCLBridge
    ) {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val layout = JavaRuntime.layout(spec.javaPath)
        val libJava = layout?.let { File(it.libDir, "libjava.so") }
        val libJvm = layout?.let { File(it.jvmDir, "libjvm.so") }
        val requiredNative = listOf(
            "libpojavexec.so", "libfcl.so", "libopenal.so", resolved.glName
        ) + if (resolved.eglName != RendererPolicy.SYSTEM_EGL) listOf(resolved.eglName) else emptyList()
        val missingNative = requiredNative.filter { !File(nativeDir, it).isFile }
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
            "启动参数条数: ${args.size}"
        )
        runCatching {
            File(spec.logPath).parentFile?.mkdirs()
            FileOutputStream(spec.logPath, true).use { out ->
                lines.forEach { out.write((it + "\n").toByteArray(Charsets.UTF_8)) }
            }
        }
        lines.forEach { bridge.receiveLog(it + "\n") }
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
        val retryable = category == FailCategory.GL_EGL_INIT ||
            category == FailCategory.GL_VERSION || category == FailCategory.RENDERER_UNAVAILABLE
        if (retryable && attempts < 1) {
            val fallback = RendererPolicy.fallback(context, resolved)
            if (fallback != null) {
                attempts++
                (context as? Activity)?.runOnUiThread { beginAttempt(context, spec, fallback) }
                    ?: beginAttempt(context, spec, fallback)
                return
            }
        }
        classifyAndFail(context, category, reasonFor(category, tail))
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

    private fun classifyExit(code: Int, tail: String): FailCategory {
        val source = tail.lowercase(Locale.US)
        return when {
            "unsupportedclassversionerror" in source -> FailCategory.JRE_CORRUPT
            "unsatisfiedlinkerror" in source && (
                "libjava" in source || "libjvm" in source || "libjli" in source
            ) -> FailCategory.JRE_CORRUPT
            "egl" in source || "glfw error" in source || "opengl context" in source ||
                "gles" in source || "eglcontext" in source -> FailCategory.GL_EGL_INIT
            "opengl es version" in source || "gl version" in source || "version is insufficient" in source ->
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
        FailCategory.GL_EGL_INIT -> reasonFor(category, detail)
        FailCategory.GL_VERSION -> reasonFor(category, detail)
        FailCategory.MOD_LOADER -> reasonFor(category, detail)
        FailCategory.OTHER -> detail
    }

    private fun tailLog(logPath: String): String {
        val file = File(logPath)
        if (!file.isFile) return ""
        return runCatching {
            val maxBytes = 256 * 1024
            val raf = java.io.RandomAccessFile(file, "r")
            raf.use {
                val len = it.length()
                val start = (len - maxBytes).coerceAtLeast(0L)
                it.seek(start)
                val bytes = ByteArray((len - start).toInt())
                it.readFully(bytes)
                String(bytes, Charsets.UTF_8).lines().takeLast(120).joinToString("\n")
            }
        }.getOrDefault("")
    }

    private fun buildArgs(context: Context, spec: Spec, resolved: RendererPolicy.ResolvedRenderer): List<String> {
        val layout = JavaRuntime.layout(spec.javaPath)
            ?: throw LaunchAbort(FailCategory.JRE_MISSING, "Java 路径无效")
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val lwjglDir = File(context.filesDir, "runtime/lwjgl")
        val lwjglNatives = File(lwjglDir, "natives")
        val actualMajor = JavaRuntime.majorVersion(layout.home).takeIf { it > 0 } ?: spec.javaMajor
        val isJava8 = actualMajor <= 8
        val cacioDir = File(context.filesDir, if (isJava8) "runtime/caciocavallo" else "runtime/caciocavallo17")
        val gameDir = File(context.filesDir, "runtime/game")
        val versionDir = File(spec.gameRoot, "versions/${spec.version}")
        val nativesDir = File(versionDir, "natives")
        val clientJar = resolveClientJar(spec.gameRoot, spec.version)

        val args = ArrayList(spec.jvmArgs)
        val cpIndex = args.indexOf("-cp")
        if (cpIndex < 0 || cpIndex + 1 >= args.size) {
            throw LaunchAbort(FailCategory.OTHER, "缺少 -cp 参数")
        }
        val oldClasspath = args[cpIndex + 1]
        val jars = ArrayList<String>()
        File(lwjglDir, "lwjgl.jar").takeIf { it.isFile }?.let { jars.add(it.absolutePath) }
        if (versionUsesLwjgl2(spec)) {
            File(lwjglDir, "lwjgl-lwjglx.jar").takeIf { it.isFile }?.let { jars.add(it.absolutePath) }
        }
        LWJGL_JARS.forEach { name ->
            File(lwjglDir, name).takeIf { it.isFile }?.let { jars.add(it.absolutePath) }
        }
        File(gameDir, "MioLaunchWrapper.jar").takeIf { it.isFile }?.let { jars.add(it.absolutePath) }
        if (oldClasspath.isNotBlank()) jars.addAll(oldClasspath.split(File.pathSeparator))
        args[cpIndex + 1] = jars.joinToString(File.pathSeparator)

        val extras = ArrayList<String>()
        args.removeAll { it.startsWith("-Djava.library.path=") }
        args.removeAll { it.startsWith("-Djava.home=") }
        val libraryPath = JavaRuntime.libraryPath(
            context, spec.javaPath, lwjglNatives, listOf(nativesDir, File(nativeDir))
        )
        extras.add("-Djava.library.path=$libraryPath")
        extras.add("-Djava.home=${layout.home.absolutePath}")
        extras.add("-Dos.name=Linux")
        extras.add("-Dos.version=Android-${Build.VERSION.RELEASE}")
        extras.add("-Djava.awt.headless=false")
        extras.add("-Dcacio.managed.screensize=${spec.width}x${spec.height}")
        extras.add("-Dcacio.font.fontmanager=sun.awt.X11FontManager")
        extras.add("-Dcacio.font.fontscaler=sun.font.FreetypeFontScaler")
        extras.add("-Dswing.defaultlaf=javax.swing.plaf.nimbus.NimbusLookAndFeel")
        if (isJava8) {
            extras.add("-Dawt.toolkit=net.java.openjdk.cacio.ctc.CTCToolkit")
            extras.add("-Djava.awt.graphicsenv=net.java.openjdk.cacio.ctc.CTCGraphicsEnvironment")
        } else {
            extras.add("-Dawt.toolkit=com.github.caciocavallosilano.cacio.ctc.CTCToolkit")
            extras.add("-Djava.awt.graphicsenv=com.github.caciocavallosilano.cacio.ctc.CTCGraphicsEnvironment")
        }

        // Only pass an absolute path when the library is really bundled here.
        val glAbs = resolveBundledLib(nativeDir, resolved.glName)
        val eglAbs = resolveBundledLib(nativeDir, resolved.eglName)
        extras.add("-Dorg.lwjgl.opengl.libname=$glAbs")
        extras.add("-Dorg.lwjgl.egl.libname=$eglAbs")
        extras.add("-Dorg.lwjgl.openal.libname=$nativeDir/libopenal.so")
        val freetype = File(lwjglNatives, "libfreetype.so")
        val jreFreetype = File(layout.libDir, "libfreetype.so")
        val freetypePath = when {
            freetype.isFile -> freetype
            jreFreetype.isFile -> jreFreetype
            else -> null
        }
        if (freetypePath != null) extras.add("-Dorg.lwjgl.freetype.libname=${freetypePath.absolutePath}")
        extras.add("-Dorg.lwjgl.librarypath=${lwjglNatives.absolutePath}")
        extras.add("-Dorg.lwjgl.system.allocator=system")
        extras.add("-Dorg.lwjgl.vulkan.libname=libvulkan.so")
        extras.add("-Dorg.lwjgl.spvc.libname=spirv-cross-c-shared")
        extras.add("-Dglfwstub.initEgl=false")
        extras.add("-Dfml.earlyprogresswindow=false")
        extras.add("-Dloader.disable_forked_guis=true")
        extras.add("-XX:ActiveProcessorCount=${Runtime.getRuntime().availableProcessors().coerceAtLeast(2)}")
        extras.add("-Duser.language=${Locale.getDefault().language}")
        extras.add("-Duser.country=${Locale.getDefault().country}")
        extras.add("-Duser.timezone=${TimeZone.getDefault().id}")
        extras.add("-Dsodium.checks.issue2561=false")
        extras.add("-Djdk.lang.Process.launchMechanism=FORK")
        extras.add("-Dcpu.name=${cpuName()}")
        File(layout.home, "resolv.conf").takeIf { it.isFile }?.let {
            extras.add("-Dext.net.resolvPath=${it.absolutePath}")
        }
        extras.add("-Duser.home=${spec.dataRoot}")
        extras.add("-Djava.io.tmpdir=${context.cacheDir.absolutePath}")
        extras.add("-Djna.boot.library.path=$nativeDir")
        extras.add("-Dminecraft.client.jar=${clientJar.absolutePath}")
        File(gameDir, "MioLibPatcher.jar").takeIf { it.isFile }?.let {
            extras.add("-javaagent:${it.absolutePath}")
        }
        extras.add("-Dfml.ignoreInvalidMinecraftCertificates=true")
        extras.add("-Dfml.ignorePatchDiscrepancies=true")
        extras.add("-Djava.rmi.server.useCodebaseOnly=true")
        extras.add("-Dcom.sun.jndi.rmi.object.trustURLCodebase=false")
        extras.add("-Dcom.sun.jndi.cosnaming.object.trustURLCodebase=false")
        extras.add("-Dlog4j2.formatMsgNoLookups=true")
        if (actualMajor < 19) {
            extras.add("-Dsun.stdout.encoding=UTF-8")
            extras.add("-Dsun.stderr.encoding=UTF-8")
        } else {
            extras.add("-Dstdout.encoding=UTF-8")
            extras.add("-Dstderr.encoding=UTF-8")
        }

        if (!isJava8) {
            val mainClass = args.getOrNull(cpIndex + 2).orEmpty()
            val pkg = mainClass.substringBeforeLast('.', "")
            if (pkg.isNotBlank()) {
                extras.add("--add-exports=$pkg/$pkg=ALL-UNNAMED")
            }
            extras.add("--add-exports=java.desktop/java.awt=ALL-UNNAMED")
            extras.add("--add-exports=java.desktop/java.awt.peer=ALL-UNNAMED")
            extras.add("--add-exports=java.desktop/sun.awt.image=ALL-UNNAMED")
            extras.add("--add-exports=java.desktop/sun.java2d=ALL-UNNAMED")
            extras.add("--add-exports=java.desktop/java.awt.dnd.peer=ALL-UNNAMED")
            extras.add("--add-exports=java.desktop/sun.awt=ALL-UNNAMED")
            extras.add("--add-exports=java.desktop/sun.awt.event=ALL-UNNAMED")
            extras.add("--add-exports=java.desktop/sun.awt.datatransfer=ALL-UNNAMED")
            extras.add("--add-exports=java.desktop/sun.font=ALL-UNNAMED")
            extras.add("--add-exports=java.base/sun.security.action=ALL-UNNAMED")
            extras.add("--add-opens=java.base/java.util=ALL-UNNAMED")
            extras.add("--add-opens=java.desktop/java.awt=ALL-UNNAMED")
            extras.add("--add-opens=java.desktop/sun.font=ALL-UNNAMED")
            extras.add("--add-opens=java.desktop/sun.java2d=ALL-UNNAMED")
            extras.add("--add-opens=java.base/java.lang.reflect=ALL-UNNAMED")
            extras.add("--add-opens=java.base/java.net=ALL-UNNAMED")
        }
        val cacioJars = cacioDir.listFiles { file -> file.isFile && file.name.endsWith(".jar") }
            ?.sortedBy { it.name }?.joinToString(":") { it.absolutePath }.orEmpty()
        if (cacioJars.isNotBlank()) {
            extras.add("-Xbootclasspath/${if (isJava8) "p" else "a"}:$cacioJars")
        }
        if (!isJava8) {
            File(cacioDir, "cacio-agent.jar").takeIf { it.isFile }?.let {
                extras.add("-javaagent:${it.absolutePath}")
            }
        }

        // Drop flags obsolete for newer JVMs instead of letting the JVM reject the whole launch.
        args.removeAll { it == "-Xincgc" && actualMajor > 8 }

        args.addAll(cpIndex, extras)
        val mainIndex = args.indexOf("-cp") + 2
        if (mainIndex in args.indices) args.add(mainIndex, "mio.Wrapper")
        args.addAll(spec.gameArgs)
        return args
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

    // An APK updated over an old install keeps filesDir.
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

    // Recheck every launch; an old version marker must not hide an incomplete extraction.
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
