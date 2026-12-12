package top.tcraft.launcher

import android.content.Context
import android.os.Build
import android.view.Surface
import com.oracle.dalvik.VMLauncher
import com.tungsten.fclauncher.bridge.FCLBridge
import com.tungsten.fclauncher.bridge.FCLBridgeCallback
import java.io.File
import java.io.FileOutputStream
import org.json.JSONObject
import org.lwjgl.glfw.CallbackBridge

object NativeGameLauncher {
    private var currentBridge: FCLBridge? = null
    private val originalPath = System.getenv("PATH").orEmpty()

    private data class RendererRuntime(
        val name: String,
        val egl: String,
        val graphics: String,
        val mobileGlues: Boolean
    )

    private fun rendererRuntime(context: Context, renderer: Int): RendererRuntime {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        val mobileGlues = renderer == RendererPolicy.MOBILE_GLUES &&
            File(nativeDir, "libmobileglues.so").isFile
        if (mobileGlues) {
            return RendererRuntime(
                name = "opengles3_mobileglues",
                egl = "libmobileglues.so",
                graphics = "libmobileglues.so",
                mobileGlues = true
            )
        }
        val vgpu = renderer == RendererPolicy.VGPU && File(nativeDir, "libvgpu.so").isFile
        return RendererRuntime(
            name = if (vgpu) "opengles2_vgpu" else "opengles2",
            egl = "libEGL.so",
            graphics = if (vgpu) "libvgpu.so" else "libgl4es_114.so",
            mobileGlues = false
        )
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
        return File(nativeDir, "libpojavexec.so").isFile && File(nativeDir, "libfcl.so").isFile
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
        try {
            FCLBridge.init(context)
        } catch (t: Throwable) {
            onError("原生运行库初始化失败：${t.message ?: t.javaClass.simpleName}")
            return
        }
        Thread {
            try {
                ensureRuntimeAssets(context)
                val args = buildArgs(context, spec)
                val bridge = FCLBridge()
                currentBridge = bridge
                bridge.logPath = spec.logPath
                bridge.gameDir = spec.dataRoot
                bridge.renderer = rendererRuntime(context, spec.renderer).name
                bridge.java = spec.javaPath
                var readySent = false
                bridge.thread = Thread({
                    val priority = when (LauncherPrefs.settingInt("LaunchPriority", 1)) {
                        0 -> android.os.Process.THREAD_PRIORITY_DISPLAY
                        2 -> android.os.Process.THREAD_PRIORITY_BACKGROUND
                        3 -> android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY
                        4 -> android.os.Process.THREAD_PRIORITY_URGENT_AUDIO
                        else -> android.os.Process.THREAD_PRIORITY_DEFAULT
                    }
                    runCatching { android.os.Process.setThreadPriority(priority) }
                    runGame(context, bridge, spec, args)
                }, "tcl-game").apply { priority = Thread.MAX_PRIORITY }
                (context as? android.app.Activity)?.runOnUiThread {
                    bridge.execute(surface, object : FCLBridgeCallback {
                        override fun onCursorModeChange(mode: Int) {}
                        override fun onLog(log: String) {
                            val lower = log.lowercase()
                            if (!readySent && (lower.contains("lwjgl") || lower.contains("setting user") ||
                                        lower.contains("openal") || lower.contains("sound engine") ||
                                        lower.contains("created display") || lower.contains("using GL"))) {
                                readySent = true
                                (context as? android.app.Activity)?.runOnUiThread { onReady() }
                            }
                        }
                        override fun onExit(code: Int) {
                            (context as? android.app.Activity)?.runOnUiThread { onExit(code) }
                        }
                    })
                } ?: onError("游戏只能在 Activity 中启动")
            } catch (t: Throwable) {
                val message = "原生启动器初始化失败：${t.message ?: t.javaClass.simpleName}"
                (context as? android.app.Activity)?.runOnUiThread { onError(message) } ?: onError(message)
            }
        }.apply { name = "tcl-native-init" }.start()
    }

    private fun runGame(context: Context, bridge: FCLBridge, spec: Spec, args: List<String>) {
        var exit = -1
        try {
            val layout = JavaRuntime.layout(spec.javaPath)
                ?: throw IllegalStateException("Java 路径无效")
            if (!JreManager.isComplete(File(spec.javaPath))) {
                throw IllegalStateException("Java 运行时缺少 libjava/libjvm，请在设置中重新安装 Java")
            }
            val nativeDir = context.applicationInfo.nativeLibraryDir
            val runtime = rendererRuntime(context, spec.renderer)
            val lwjglDir = File(context.filesDir, "runtime/lwjgl")
            val lwjglNatives = File(lwjglDir, "natives")
            val libPath = JavaRuntime.libraryPath(context, spec.javaPath, lwjglNatives)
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
                "POJAV_RENDERER" to runtime.name,
                "POJAVEXEC_EGL" to runtime.egl,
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
            if (runtime.mobileGlues) {
                env["LIBGL_ES"] = "3"
                env["LIBGL_EGL"] = "libmobileglues.so"
                env["MG_DIR_PATH"] = MobileGluesConfig.prepare(context).absolutePath
                if (LauncherPrefs.settingBool("MgCountLaunch", true)) env["MG_COUNT_LAUNCH"] = "1"
            } else {
                env["LIBGL_ES"] = "2"
                env["LIBGL_MIPMAP"] = "3"
                env["LIBGL_NORMALIZE"] = "1"
                env["LIBGL_NOINTOVLHACK"] = "1"
                env["LIBGL_NOERROR"] = "1"
            }
            env.forEach { (key, value) -> bridge.setenv(key, value) }
            bridge.setLdLibraryPath(libPath)

            val jreLibs = ArrayList<File>()
            walk(layout.home, jreLibs)
            val order = listOf(
                "libjli.so", "libjvm.so", "libjava.so", "libnet.so", "libnio.so",
                "libzip.so", "libjimage.so", "libverify.so", "libawt.so",
                "libawt_headless.so", "libfontmanager.so", "libfreetype.so"
            )
            jreLibs.filter { it.name.endsWith(".so") }
                .sortedBy { order.indexOf(it.name).let { index -> if (index < 0) 999 else index } }
                .forEach { bridge.dlopen(it.absolutePath) }

            val graphicsLib = runtime.graphics
            for (name in listOf("libawt_xawt.so", graphicsLib, "libopenal.so", "libjnidispatch.so", "libandroidnsbypass.so")) {
                val lib = File(nativeDir, name)
                if (lib.isFile) bridge.dlopen(lib.absolutePath)
            }

            bridge.chdir(spec.dataRoot)
            bridge.setupExitTrap(bridge)
            FCLBridge.initializeHooks()
            exit = VMLauncher.launchJVM((listOf(spec.javaPath) + args).toTypedArray())
        } catch (t: Throwable) {
            bridge.receiveLog("启动异常：${t}\n")
        } finally {
            bridge.onExit(exit)
        }
    }

    private fun buildArgs(context: Context, spec: Spec): List<String> {
        val layout = JavaRuntime.layout(spec.javaPath)
            ?: throw IllegalStateException("Java 路径无效")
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
            throw IllegalStateException("缺少 -cp 参数")
        }
        val oldClasspath = args[cpIndex + 1]
        val jars = ArrayList<String>()
        File(lwjglDir, "lwjgl.jar").takeIf { it.isFile }?.let { jars.add(it.absolutePath) }
        if (versionUsesLwjgl2(spec)) {
            File(lwjglDir, "lwjgl-lwjglx.jar").takeIf { it.isFile }?.let { jars.add(it.absolutePath) }
        }
        lwjglDir.listFiles { file ->
            file.isFile && file.name.endsWith(".jar") &&
                file.name != "lwjgl.jar" && file.name != "lwjgl-lwjglx.jar"
        }
            ?.sortedBy { it.name }
            ?.forEach { jars.add(it.absolutePath) }
        File(gameDir, "MioLaunchWrapper.jar").takeIf { it.isFile }?.let { jars.add(it.absolutePath) }
        if (oldClasspath.isNotBlank()) jars.addAll(oldClasspath.split(File.pathSeparator))
        args[cpIndex + 1] = jars.joinToString(File.pathSeparator)

        val extras = ArrayList<String>()
        val runtime = rendererRuntime(context, spec.renderer)
        val graphicsLib = runtime.graphics
        args.removeAll { it.startsWith("-Djava.library.path=") }
        args.removeAll { it.startsWith("-Djava.home=") }
        val libraryPath = JavaRuntime.libraryPath(
            context,
            spec.javaPath,
            lwjglNatives,
            listOf(nativesDir, File(nativeDir))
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
        extras.add("-Dorg.lwjgl.opengl.libname=$graphicsLib")
        extras.add("-Dorg.lwjgl.egl.libname=${runtime.egl}")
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
        extras.add("-Dglfwstub.initEgl=false")
        extras.add("-Dfml.earlyprogresswindow=false")
        extras.add("-Dloader.disable_forked_guis=true")
        extras.add("-XX:ActiveProcessorCount=${Runtime.getRuntime().availableProcessors().coerceAtLeast(2)}")
        extras.add("-Duser.language=zh")
        extras.add("-Duser.country=CN")
        extras.add("-Duser.timezone=${java.util.TimeZone.getDefault().id}")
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
        if (!isJava8) {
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

    fun ensureRuntimeAssets(context: Context, onProgress: (String, Int, Int) -> Unit = { _, _, _ -> }) {
        val runtime = File(context.filesDir, "runtime")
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
        File(runtime, ".assets-${BuildConfig.VERSION_CODE}").writeText("ready")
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
            File(runtime, "lwjgl/lwjgl-freetype.jar"),
            File(runtime, "lwjgl/natives/liblwjgl.so"),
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
