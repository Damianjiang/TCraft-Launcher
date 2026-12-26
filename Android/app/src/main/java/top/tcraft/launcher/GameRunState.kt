package top.tcraft.launcher

import android.app.ActivityManager
import android.content.Context
import java.io.File

object GameRunState {
    private const val MARKER = ".game-running"
    private const val CRASH_MARKER = ".last-crash"

    private fun marker(context: Context): File = File(context.filesDir, MARKER)

    private fun crashMarker(context: Context): File = File(context.filesDir, CRASH_MARKER)

    private fun crashSummary(context: Context): File = File(context.filesDir, "$CRASH_MARKER.txt")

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

    fun markCrash(context: Context, instanceName: String, summary: String) {
        runCatching {
            crashMarker(context).parentFile?.mkdirs()
            crashMarker(context).writeText(instanceName, Charsets.UTF_8)
            crashSummary(context).writeText(summary, Charsets.UTF_8)
        }
    }

    fun clearCrash(context: Context) {
        runCatching {
            crashMarker(context).delete()
            crashSummary(context).delete()
        }
    }

    fun pendingCrash(context: Context): Pair<String, String>? = runCatching {
        if (!crashMarker(context).isFile) return null
        val name = crashMarker(context).readText(Charsets.UTF_8).trim()
        val summary = runCatching { crashSummary(context).readText(Charsets.UTF_8).trim() }.getOrDefault("")
        name to summary
    }.getOrNull()

    fun processAlive(context: Context): Boolean {
        return runCatching {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val name = context.packageName + ":game"
            manager.runningAppProcesses?.any { it.processName == name } ?: false
        }.getOrDefault(true)
    }

    fun isRunning(context: Context): Boolean = marked(context) && processAlive(context)

    fun instanceName(context: Context): String =
        runCatching { marker(context).readText(Charsets.UTF_8).trim() }.getOrDefault("")
}
