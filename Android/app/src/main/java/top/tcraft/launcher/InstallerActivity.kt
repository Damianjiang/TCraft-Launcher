package top.tcraft.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.oracle.dalvik.VMLauncher
import com.tungsten.fclauncher.bridge.FCLBridge
import java.io.File

class InstallerActivity : Activity() {
    private var installerThread: Thread? = null
    private var resultPath: String = ""

    @Volatile
    private var resultWritten = false

    private fun writeResult(path: String, text: String) {
        val target = File(path)
        target.parentFile?.mkdirs()
        target.writeText(text, Charsets.UTF_8)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val java = intent.getStringExtra(EXTRA_JAVA).orEmpty()
        val root = intent.getStringExtra(EXTRA_ROOT).orEmpty()
        val installer = intent.getStringExtra(EXTRA_INSTALLER).orEmpty()
        val bridgeJar = intent.getStringExtra(EXTRA_BRIDGE).orEmpty()
        val mirror = intent.getStringExtra(EXTRA_MIRROR).orEmpty()
        val logPath = intent.getStringExtra(EXTRA_LOG).orEmpty()
        val resultPath = intent.getStringExtra(EXTRA_RESULT).orEmpty()
        val mainClass = intent.getStringExtra(EXTRA_MAIN_CLASS).orEmpty()
        val progArgs = intent.getStringArrayListExtra(EXTRA_PROG_ARGS).orEmpty()
        if (java.isBlank() || root.isBlank() || installer.isBlank() || resultPath.isBlank() ||
            (mainClass.isBlank() && bridgeJar.isBlank())
        ) {
            if (resultPath.isNotBlank()) {
                resultWritten = true
                runCatching { writeResult(resultPath, "ERR:" + Lang.translate("安装参数无效")) }
            }
            finish()
            android.os.Process.killProcess(android.os.Process.myPid())
            return
        }
        this.resultPath = resultPath
        if (!activeJvm.compareAndSet(false, true)) {
            resultWritten = true
            runCatching { writeResult(resultPath, "ERR:" + Lang.translate("安装器已在运行")) }
            finish()
            android.os.Process.killProcess(android.os.Process.myPid())
            return
        }
        installerThread = Thread({
            val result = runCatching {
                launch(java, root, installer, bridgeJar, mirror, logPath, mainClass, progArgs)
            }
            val text = result.fold(
                onSuccess = { "OK:$it" },
                onFailure = { "ERR:${it.message ?: it.javaClass.simpleName}" }
            )
            val writeResult = runCatching { writeResult(resultPath, text) }
            if (writeResult.isSuccess) resultWritten = true
            if (writeResult.isFailure) {
                runCatching {
                    File(logPath).appendText("\n[installer] result write failed: ${writeResult.exceptionOrNull()?.message}\n")
                }
            }
            runOnUiThread { finish() }
            // VMLauncher.launchJVM must run once per process; end this process after result is flushed.
            android.os.Process.killProcess(android.os.Process.myPid())
        }, "tcl-forge-installer")
        installerThread?.start()
    }

    override fun onDestroy() {
        val finishing = isFinishing
        if (finishing && resultPath.isNotBlank() && !File(resultPath).isFile) {
            resultWritten = true
            runCatching { writeResult(resultPath, "ERR:" + Lang.translate("安装器已中止")) }
        }
        runCatching { installerThread?.interrupt() }
        installerThread = null
        super.onDestroy()
        if (finishing) android.os.Process.killProcess(android.os.Process.myPid())
    }

    private fun launch(
        java: String,
        root: String,
        installer: String,
        bridgeJar: String,
        mirror: String,
        logPath: String,
        mainClass: String,
        progArgs: List<String>
    ): Int {
        val layout = JavaRuntime.layout(java) ?: throw IllegalStateException("Java 路径无效")
        val bridge = FCLBridge()
        bridge.setGameDir(root)
        bridge.setJava(java)
        bridge.setLogPath(logPath)
        bridge.setThread(Thread.currentThread())
        val nativeDir = applicationInfo.nativeLibraryDir
        val lwjglNatives = File(filesDir, "runtime/lwjgl/natives")
        val libraryPath = JavaRuntime.libraryPath(this, java, lwjglNatives)
        val env = linkedMapOf(
            "HOME" to root,
            "JAVA_HOME" to layout.home.absolutePath,
            "FCL_NATIVEDIR" to nativeDir,
            "POJAV_NATIVEDIR" to nativeDir,
            "TMPDIR" to cacheDir.absolutePath,
            "PATH" to File(layout.home, "bin").absolutePath + ":/system/bin",
            "LD_LIBRARY_PATH" to libraryPath
        )
        env.forEach { (key, value) -> bridge.setenv(key, value) }
        bridge.setLdLibraryPath(libraryPath)
        walk(layout.home).filter { it.name.endsWith(".so") }
            .sortedBy { it.name }
            .forEach { bridge.dlopen(it.absolutePath) }
        for (name in listOf("libawt_xawt.so", "libawt_headless.so", "libfreetype.so", "libjnidispatch.so")) {
            val lib = File(nativeDir, name)
            if (lib.isFile) bridge.dlopen(lib.absolutePath)
        }
        bridge.chdir(root)
        bridge.redirectStdio(logPath)
        bridge.setupExitTrap(bridge)
        val jvmArgs = listOf(
            java,
            "-Djava.awt.headless=true",
            "-Djava.home=${layout.home.absolutePath}",
            "-Djava.library.path=$libraryPath",
            "-Djava.io.tmpdir=${cacheDir.absolutePath}",
            "-Duser.home=$root",
            "-Dfile.encoding=UTF-8"
        )
        val args = if (mainClass.isNotBlank()) {
            (jvmArgs + listOf("-cp", installer, mainClass) + progArgs).toTypedArray()
        } else {
            (jvmArgs + listOf(
                "-cp",
                "$installer:$bridgeJar",
                "tcraft.ForgeInstallerBridge",
                root,
                installer,
                mirror,
                "1"
            )).toTypedArray()
        }
        return VMLauncher.launchJVM(args)
    }

    private fun walk(dir: File): List<File> {
        val result = ArrayList<File>()
        val stack = ArrayDeque<File>()
        stack.add(dir)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            current.listFiles()?.forEach { file ->
                if (file.isDirectory) stack.add(file) else result.add(file)
            }
        }
        return result
    }

    companion object {
        private val activeJvm = java.util.concurrent.atomic.AtomicBoolean(false)

        private const val EXTRA_JAVA = "java"
        private const val EXTRA_ROOT = "root"
        private const val EXTRA_INSTALLER = "installer"
        private const val EXTRA_BRIDGE = "bridge"
        private const val EXTRA_MIRROR = "mirror"
        private const val EXTRA_LOG = "log"
        private const val EXTRA_RESULT = "result"
        private const val EXTRA_MAIN_CLASS = "mainClass"
        private const val EXTRA_PROG_ARGS = "progArgs"

        fun intent(
            context: Context,
            java: String,
            root: String,
            installer: String,
            bridge: String,
            mirror: String,
            log: String,
            result: String
        ): Intent = Intent(context, InstallerActivity::class.java).apply {
            putExtra(EXTRA_JAVA, java)
            putExtra(EXTRA_ROOT, root)
            putExtra(EXTRA_INSTALLER, installer)
            putExtra(EXTRA_BRIDGE, bridge)
            putExtra(EXTRA_MIRROR, mirror)
            putExtra(EXTRA_LOG, log)
            putExtra(EXTRA_RESULT, result)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        fun mainIntent(
            context: Context,
            java: String,
            root: String,
            classPath: String,
            mainClass: String,
            args: List<String>,
            log: String,
            result: String
        ): Intent = Intent(context, InstallerActivity::class.java).apply {
            putExtra(EXTRA_JAVA, java)
            putExtra(EXTRA_ROOT, root)
            putExtra(EXTRA_INSTALLER, classPath)
            putExtra(EXTRA_BRIDGE, "")
            putExtra(EXTRA_MIRROR, "")
            putExtra(EXTRA_LOG, log)
            putExtra(EXTRA_RESULT, result)
            putExtra(EXTRA_MAIN_CLASS, mainClass)
            putStringArrayListExtra(EXTRA_PROG_ARGS, ArrayList(args))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
