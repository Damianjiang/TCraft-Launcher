package top.tcraft.launcher

import android.content.Context
import java.io.File

object JarExecutor {
    fun run(context: Context, jar: File, major: Int = 21, onDone: (Boolean, String) -> Unit) {
        Thread {
            val layout = JavaRuntime.layout(JreManager.javaPath(context, major).absolutePath)
            val java = layout?.home?.let { File(it, "bin/java") }
            if (java == null || !java.isFile) {
                android.os.Handler(android.os.Looper.getMainLooper()).post { onDone(false, "Java runtime is not ready") }
                return@Thread
            }
            val log = File(File(context.filesDir, "logs"), "jar-executor.log").apply { parentFile?.mkdirs() }
            val code = runCatching {
                val process = ProcessBuilder(java.absolutePath, "-jar", jar.absolutePath)
                    .directory(jar.parentFile)
                    .redirectErrorStream(true)
                    .redirectOutput(log)
                    .start()
                process.waitFor()
            }.getOrDefault(-1)
            android.os.Handler(android.os.Looper.getMainLooper()).post { onDone(code == 0, log.absolutePath) }
        }.apply { isDaemon = true; name = "tcl-jar-executor" }.start()
    }
}
