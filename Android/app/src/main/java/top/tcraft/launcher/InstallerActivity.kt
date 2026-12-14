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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val java = intent.getStringExtra(EXTRA_JAVA).orEmpty()
        val root = intent.getStringExtra(EXTRA_ROOT).orEmpty()
        val installer = intent.getStringExtra(EXTRA_INSTALLER).orEmpty()
        val bridgeJar = intent.getStringExtra(EXTRA_BRIDGE).orEmpty()
        val mirror = intent.getStringExtra(EXTRA_MIRROR).orEmpty()
        val logPath = intent.getStringExtra(EXTRA_LOG).orEmpty()
        val resultPath = intent.getStringExtra(EXTRA_RESULT).orEmpty()
        if (java.isBlank() || root.isBlank() || installer.isBlank() || bridgeJar.isBlank() || resultPath.isBlank()) {
            finish()
            return
        }
        installerThread = Thread({
            val result = runCatching {
                launch(java, root, installer, bridgeJar, mirror, logPath)
            }
            val text = result.fold(
                onSuccess = { "OK:$it" },
                onFailure = { "ERR:${it.message ?: it.javaClass.simpleName}" }
            )
            val writeResult = runCatching { File(resultPath).writeText(text) }
            if (writeResult.isFailure) {
                // Fall back to the install log so callers are not left waiting silently.
                runCatching {
                    File(logPath).appendText("\n[installer] result write failed: ${writeResult.exceptionOrNull()?.message}\n")
                }
            }
            runOnUiThread { finish() }
        }, "tcl-forge-installer")
        installerThread?.start()
    }

    override fun onDestroy() {
        runCatching { installerThread?.interrupt() }
        installerThread = null
        super.onDestroy()
    }

    private fun launch(
        java: String,
        root: String,
        installer: String,
        bridgeJar: String,
        mirror: String,
        logPath: String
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
        val args = arrayOf(
            java,
            "-Djava.awt.headless=true",
            "-Djava.home=${layout.home.absolutePath}",
            "-Djava.library.path=$libraryPath",
            "-Djava.io.tmpdir=${cacheDir.absolutePath}",
            "-Duser.home=$root",
            "-Dfile.encoding=UTF-8",
            "-cp",
            "$installer:${bridgeJar}",
            "tcraft.ForgeInstallerBridge",
            root,
            installer,
            mirror,
            "1"
        )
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
        private const val EXTRA_JAVA = "java"
        private const val EXTRA_ROOT = "root"
        private const val EXTRA_INSTALLER = "installer"
        private const val EXTRA_BRIDGE = "bridge"
        private const val EXTRA_MIRROR = "mirror"
        private const val EXTRA_LOG = "log"
        private const val EXTRA_RESULT = "result"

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
    }
}
