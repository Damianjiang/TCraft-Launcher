package top.tcraft.launcher

import android.app.ActivityManager
import android.content.Context
import java.io.File

object GameRunState {
    private const val MARKER = ".game-running"

    private fun marker(context: Context): File = File(context.filesDir, MARKER)

    fun mark(context: Context, instance: String) {
        runCatching {
            marker(context).parentFile?.mkdirs()
            marker(context).writeText(instance, Charsets.UTF_8)
        }
    }

    fun clear(context: Context) {
        runCatching { marker(context).delete() }
    }

    fun marked(context: Context): Boolean = runCatching { marker(context).isFile }.getOrDefault(false)

    fun processAlive(context: Context): Boolean {
        return runCatching {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val name = context.packageName + ":game"
            manager.runningAppProcesses?.any { it.processName == name } ?: true
        }.getOrDefault(true)
    }

    fun isRunning(context: Context): Boolean = marked(context) && processAlive(context)

    fun instanceName(context: Context): String =
        runCatching { marker(context).readText(Charsets.UTF_8).trim() }.getOrDefault("")
}
