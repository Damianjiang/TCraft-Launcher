package top.tcraft.launcher

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLog {
    private var logDir: File? = null
    private var appContext: Context? = null
    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun init(context: Context) {
        appContext = context.applicationContext
        val dir = File(context.filesDir, "logs")
        if (!dir.exists()) dir.mkdirs()
        logDir = dir
        log("App", "TCraft Launcher ${BuildConfig.VERSION_NAME} started")
        log("App", "Android ${android.os.Build.VERSION.RELEASE} (${android.os.Build.VERSION.SDK_INT})")
    }

    fun file(): File {
        val dir = logDir ?: return File("launcher.log")
        return File(dir, "launcher.log")
    }

    fun log(tag: String, message: String) {
        val level = appContext
            ?.getSharedPreferences("tcl_launcher", Context.MODE_PRIVATE)
            ?.getInt("UiLogLevel", 0) ?: 0
        val lower = message.lowercase(Locale.ROOT)
        val isError = lower.contains("error") || lower.contains("fatal") ||
            lower.contains("失败") || lower.contains("异常") || lower.contains("crash")
        val isWarn = isError || lower.contains("warn") || lower.contains("警告")
        if ((level >= 2 && !isError) || (level == 1 && !isWarn)) return
        val file = file()
        runCatching {
            file.parentFile?.mkdirs()
            file.appendText("${stamp.format(Date())} [$tag] $message\n")
        }
    }

    fun readTail(maxLines: Int = 600, maxBytes: Int = 384 * 1024): String {
        val file = file()
        if (!file.isFile) return ""
        return runCatching {
            val start = (file.length() - maxBytes).coerceAtLeast(0L)
            val bytes = file.inputStream().use { input ->
                input.skip(start)
                input.readBytes()
            }
            val text = bytes.toString(Charsets.UTF_8).trimStart('\uFEFF')
            val lines = text.split('\n')
            lines.takeLast(maxLines).joinToString("\n").trimEnd()
        }.getOrElse { "读取日志失败：${it.message}" }
    }

    fun filter(text: String, level: Int, query: String): String {
        if (text.isBlank()) return ""
        val needle = query.trim().lowercase(Locale.ROOT)
        return text.lineSequence().filter { line ->
            val lower = line.lowercase(Locale.ROOT)
            val levelOk = when (level) {
                1 -> lower.contains("warn") || lower.contains("error") || lower.contains("失败")
                2 -> lower.contains("error") || lower.contains("失败")
                else -> true
            }
            levelOk && (needle.isEmpty() || lower.contains(needle))
        }.joinToString("\n")
    }

    fun clear() {
        runCatching {
            file().writeText("")
            log("App", "Log cleared")
        }
    }

    fun sizeBytes(): Long = runCatching { file().length() }.getOrDefault(0L)

    fun listFiles(): List<File> {
        val dir = logDir ?: return emptyList()
        return runCatching {
            dir.listFiles()
                ?.filter { it.isFile && (it.name.endsWith(".log") || it.name.endsWith(".txt")) }
                ?.sortedBy { it.name }
                ?: emptyList()
        }.getOrDefault(emptyList())
    }
}
