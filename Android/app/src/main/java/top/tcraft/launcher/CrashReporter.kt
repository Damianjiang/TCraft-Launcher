package top.tcraft.launcher

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashReporter {
    private const val CRASH_FILE = "last_crash.txt"
    private const val ERROR_MARK = "错误："

    private fun crashFile(context: Context): File =
        File(File(context.filesDir, "logs").apply { mkdirs() }, CRASH_FILE)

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

    fun record(context: Context, thread: Thread, error: Throwable) {
        val trace = android.util.Log.getStackTraceString(error).trim()
        val report = buildString {
            appendLine("【TCraft 崩溃报告】")
            appendLine("时间：${stamp()}")
            append(deviceLines(context))
            appendLine("线程：${thread.name}")
            appendLine(ERROR_MARK)
            appendLine(trace)
        }
        runCatching { crashFile(context).writeText(report) }
        runCatching {
            val dir = File(context.filesDir, "logs")
            File(dir, "launcher.log").appendText("${stamp()}.000 [Crash] ${thread.name}: $trace\n")
        }
    }

    // Returns (short summary, full report) once and clears the pending crash.
    fun takePending(context: Context): Pair<String, String>? = runCatching {
        val file = crashFile(context)
        if (!file.isFile) return null
        val text = file.readText()
        file.delete()
        if (text.isBlank()) return null
        summarize(text) to text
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