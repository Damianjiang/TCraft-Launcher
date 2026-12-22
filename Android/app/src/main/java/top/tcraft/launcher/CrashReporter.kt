package top.tcraft.launcher

import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashReporter {
    private const val CRASH_FILE = "last_crash.txt"
    private const val WATCHDOG_FILE = "launch_watchdog.txt"
    private const val PENDING_FILE = "pending_exit.txt"
    private const val ERROR_MARK = "错误："
    private const val STABLE_MARK = "应用已稳定启动"

    private var installed = false

    private fun logDir(context: Context): File =
        File(context.filesDir, "logs").apply { mkdirs() }

    private fun crashFile(context: Context): File = File(logDir(context), CRASH_FILE)
    private fun watchdogFile(context: Context): File = File(logDir(context), WATCHDOG_FILE)
    private fun pendingFile(context: Context): File = File(logDir(context), PENDING_FILE)

    private fun stamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

    private fun deviceLines(context: Context): String = buildString {
        appendLine("应用版本：${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("设备：${Build.BRAND} ${Build.MODEL}")
        appendLine("系统：Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("ABI：${Build.SUPPORTED_ABIS.joinToString(", ")}")
        val locale = runCatching {
            context.resources.configuration.locales[0].toLanguageTag()
        }.getOrDefault("")
        appendLine("语言设置：${Lang.mode}（生效 ${Lang.activeMode()}），系统区域 $locale")
    }

    var pendingReport by mutableStateOf<Pair<String, String>?>(null)
        private set

    fun checkPending(context: Context) {
        Thread {
            val result = takePending(context) ?: return@Thread
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                pendingReport = result
            }
        }.apply { isDaemon = true; name = "tcl-crash-check" }.start()
    }

    fun consumeReport() {
        pendingReport = null
    }

    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(app, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    fun markLaunch(context: Context) {
        runCatching {
            val watchdog = watchdogFile(context)
            if (watchdog.isFile) {
                val text = watchdog.readText()
                if (text.isNotBlank() && !text.contains(STABLE_MARK)) {
                    pendingFile(context).writeText(text)
                }
            }
            val text = "启动时间：${stamp()}\n未完成启动，进程可能已退出。\n"
            watchdog.writeText(text)
        }
    }

    fun markStable(context: Context) {
        runCatching {
            val file = watchdogFile(context)
            if (file.isFile) file.appendText("$STABLE_MARK：${stamp()}\n")
        }
        runCatching {
            File(logDir(context), "launcher.log").appendText(
                "${stamp()}.000 [Crash] $STABLE_MARK\n"
            )
        }
    }

    fun markCleanExit(context: Context) {
        runCatching { watchdogFile(context).delete() }
    }

    fun record(context: Context, thread: Thread, error: Throwable) {
        val trace = android.util.Log.getStackTraceString(error).trim()
        val report = buildString {
            appendLine("【TCraft 崩溃报告】")
            appendLine("时间：${stamp()}")
            append(deviceLines(context))
            appendLine("线程：${thread.name}")
            appendLine(ERROR_MARK)
            appendLine(trace)
            appendLine()
            appendLine("【最近日志】")
            appendLine(AppLog.readTail(120, 48 * 1024))
        }
        runCatching { crashFile(context).writeText(report) }
        runCatching {
            File(logDir(context), "launcher.log").appendText(
                "${stamp()}.000 [Crash] ${thread.name}: $trace\n"
            )
        }
        AppLog.log("Crash", "${thread.name}: ${error.javaClass.simpleName}: ${error.message}")
    }

    fun takePending(context: Context): Pair<String, String>? {
        val crash = takeCrashFile(context)
        if (crash != null) return crash
        val pending = takePendingExit(context)
        if (pending != null) return pending
        // Native signals and LMK kills never reach the uncaught exception handler.
        return LaunchTrace.takeAbnormal(context)?.also { LaunchTrace.finishReport(context) }
    }

    private fun takeCrashFile(context: Context): Pair<String, String>? = runCatching {
        val file = crashFile(context)
        if (!file.isFile) return null
        val text = file.readText()
        file.delete()
        if (text.isBlank()) return null
        summarize(text) to text
    }.getOrNull()

    // Only a launch that never reached the first frame is reported.
    private fun takePendingExit(context: Context): Pair<String, String>? = runCatching {
        val file = pendingFile(context)
        if (!file.isFile) return null
        val previous = file.readText().trim()
        file.delete()
        if (previous.isBlank()) return null
        val report = buildString {
            appendLine("【TCraft 异常退出报告】")
            appendLine("检测时间：${stamp()}")
            append(deviceLines(context))
            appendLine("上次启动未完成主界面绘制，可能被系统回收或发生原生崩溃。")
            appendLine(previous)
            appendLine()
            appendLine("【最近日志】")
            appendLine(AppLog.readTail(120, 48 * 1024))
        }
        val summary = buildString {
            appendLine("上次启动未完成，进程异常退出。")
            appendLine(previous.lines().firstOrNull().orEmpty().take(240))
        }
        summary to report
    }.getOrNull()

    private fun summarize(report: String): String {
        val index = report.indexOf(ERROR_MARK)
        val body = if (index >= 0) report.substring(index + ERROR_MARK.length) else report
        val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return "未知错误"
        val picked = ArrayList<String>()
        picked.add(lines.first().take(240))
        lines.drop(1).firstOrNull { it.contains("top.tcraft") }?.let { picked.add(it.take(200)) }
        return picked.joinToString("\n")
    }
}
