package top.tcraft.launcher

import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicLong

object AppLog {
    private const val MAX_LOG_BYTES = 1L * 1024 * 1024
    private const val KEEP_BACKUPS = 2
    private const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000

    private var logDir: File? = null
    private var appContext: Context? = null
    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    @Volatile
    private var cachedPrefs: SharedPreferences? = null

    private val queue = ConcurrentLinkedQueue<String>()
    private val pendingBytes = AtomicLong(0L)
    private val flushSignal = Object()
    private val flushThread = Thread(::flushLoop, "tcl-log-flush").apply {
        isDaemon = true
        start()
    }

    init {
        Runtime.getRuntime().addShutdownHook(Thread { flush() })
    }

    private fun prefs(): SharedPreferences? {
        cachedPrefs?.let { return it }
        synchronized(this) {
            cachedPrefs?.let { return it }
            val app = appContext ?: return null
            val created = app.getSharedPreferences("tcl_launcher", Context.MODE_PRIVATE)
            cachedPrefs = created
            return created
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        val dir = File(context.filesDir, "logs")
        if (!dir.exists()) dir.mkdirs()
        logDir = dir
        pruneOldLogs()
        log("App", "TCraft Launcher ${BuildConfig.VERSION_NAME} started")
        log("App", "Android ${android.os.Build.VERSION.RELEASE} (${android.os.Build.VERSION.SDK_INT})")
    }

    private fun pruneOldLogs() {
        val dir = logDir ?: return
        val cutoff = System.currentTimeMillis() - MAX_AGE_MS
        dir.listFiles()?.filter { it.isFile && it.name.startsWith("launcher.log") }?.forEach { file ->
            if (file.lastModified() < cutoff) runCatching { file.delete() }
        }
    }

    private fun rotateIfNeeded() {
        val dir = logDir ?: return
        val current = File(dir, "launcher.log")
        if (!current.exists() || current.length() < MAX_LOG_BYTES) return
        for (index in KEEP_BACKUPS downTo 2) {
            val older = File(dir, "launcher.log.$index")
            if (older.exists()) older.delete()
        }
        val previous = File(dir, "launcher.log.1")
        if (previous.exists()) previous.renameTo(File(dir, "launcher.log.2"))
        current.renameTo(previous)
    }

    fun file(): File {
        val dir = logDir ?: return File("launcher.log")
        return File(dir, "launcher.log")
    }

    fun log(tag: String, message: String) {
        val level = prefs()?.getInt("UiLogLevel", 0) ?: 0
        val lower = message.lowercase(Locale.ROOT)
        val isError = lower.contains("error") || lower.contains("fatal") ||
            lower.contains("失败") || lower.contains("异常") || lower.contains("crash")
        val isWarn = isError || lower.contains("warn") || lower.contains("警告")
        if ((level >= 2 && !isError) || (level == 1 && !isWarn)) return
        val time = synchronized(stamp) { stamp.format(Date()) }
        val line = "$time [$tag] $message\n"
        queue.offer(line)
        pendingBytes.addAndGet(line.length.toLong())
        if (pendingBytes.get() >= 4 * 1024) signalFlush()
    }

    private fun flushLoop() {
        while (true) {
            runCatching {
                synchronized(flushSignal) {
                    flushSignal.wait(2000L)
                }
            }
            flush()
        }
    }

    @Synchronized
    private fun flush() {
        val builder = StringBuilder()
        var drained = 0L
        while (true) {
            val line = queue.poll() ?: break
            builder.append(line)
            drained += line.length
        }
        if (drained == 0L) return
        pendingBytes.addAndGet(-drained)
        runCatching {
            val file = file()
            file.parentFile?.mkdirs()
            rotateIfNeeded()
            file.appendText(builder.toString())
        }
    }

    private fun signalFlush() {
        synchronized(flushSignal) { flushSignal.notifyAll() }
    }

    fun readTail(maxLines: Int = 600, maxBytes: Int = 384 * 1024): String {
        flush()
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
            flush()
            queue.clear()
            pendingBytes.set(0L)
            file().writeText("")
            log("App", "Log cleared")
        }
    }

    fun sizeBytes(): Long = runCatching { file().length() }.getOrDefault(0L)
}
