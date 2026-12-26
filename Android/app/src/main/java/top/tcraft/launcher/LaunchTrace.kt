package top.tcraft.launcher

import android.content.Context
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object LaunchTrace {
    private const val FILE = "launch_trace.txt"
    private const val END_MARK = "[END]"
    private const val MAX_BYTES = 64 * 1024L
    private val stamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val errorPattern = Regex(
        "(?i)(error|exception|fatal|signal|abort|tombstone|stacktrace|unsatisfied|outofmemory|anr|lowmemorykiller|lmkd|killed|sigsegv|sigbus|sigabrt|sigill|崩溃|错误|异常|失败)"
    )
    private val logcatPattern = Regex(
        "(?i)(^E/|^F/|fatal|libc|debug|tombstone|top\\.tcraft\\.launcher|lowmemorykiller|lmkd|killed|am_kill|anr|signal|sigsegv|sigbus|sigabrt|sigill|backtrace)"
    )

    private fun file(context: Context): File = File(File(context.filesDir, "logs"), FILE)

    private fun deviceLines(context: Context): String = buildString {
        appendLine("版本：${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("设备：${Build.BRAND} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("ABI：${Build.SUPPORTED_ABIS.joinToString(", ")}")
        appendLine("进程：${if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) android.app.Application.getProcessName() else "?"} pid=${android.os.Process.myPid()}")
        appendLine("APK 更新时间：${apkUpdateTime(context)}")
    }

    private fun apkUpdateTime(context: Context): String = runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        "${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(info.lastUpdateTime))} (${info.lastUpdateTime})"
    }.getOrDefault("未知")

    // Must be the first call in the game Activity.
    fun begin(context: Context) {
        val f = file(context)
        runCatching {
            f.parentFile?.mkdirs()
            FileOutputStream(f, false).use { out ->
                val head = buildString {
                    appendLine("=== 启动追踪 ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())} ===")
                    append(deviceLines(context))
                }
                out.write(head.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
        mark(context, "begin")
    }

    fun setSession(context: Context, instance: String, version: String, renderer: String, logPath: String) {
        mark(context, "session", "$instance / $version / $renderer")
        runCatching {
            FileOutputStream(file(context), true).use { out ->
                out.write("日志：$logPath\n".toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
    }

    fun mark(context: Context, stage: String, detail: String = "") {
        val f = file(context)
        runCatching {
            if (f.length() > MAX_BYTES) f.delete()
            val mem = Runtime.getRuntime().let { "${(it.totalMemory() - it.freeMemory()) / 1024 / 1024}/${it.maxMemory() / 1024 / 1024}MB" }
            val line = "${stamp.format(Date())} $stage ${if (detail.isBlank()) "" else detail + " "}$mem\n"
            FileOutputStream(f, true).use { out ->
                out.write(line.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
    }

    fun end(context: Context, reason: String) {
        mark(context, END_MARK, reason)
    }

    fun finishReport(context: Context) {
        mark(context, END_MARK, "已生成报告，等待下次启动")
    }

    fun lastLines(context: Context, count: Int = 80): String = runCatching {
        val f = file(context)
        if (!f.isFile) return ""
        val all = f.readLines(Charsets.UTF_8)
        all.takeLast(count).joinToString("\n")
    }.getOrDefault("")

    fun takeAbnormal(context: Context): Pair<String, String>? = runCatching {
        val text = lastLines(context, 120)
        if (text.isBlank() || text.lines().any { END_MARK in it }) return null
        val last = text.lines().lastOrNull { it.isNotBlank() && !it.startsWith("===") }.orEmpty()
        val tail = gameLogTail(context)
        val errors = errorOutput(context, text)
        val headline = errors.firstOrNull()?.take(240)
            ?: "未捕获到 Java 异常或原生错误输出（最后停留阶段：$last）"
        val report = buildString {
            appendLine("【游戏进程异常退出报告】")
            appendLine("检测时间：${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            append(deviceLines(context))
            appendLine()
            appendLine("【主要问题】")
            appendLine(headline)
            appendLine("进程未写入 [END] 标记，Java 崩溃处理器未生成异常报告。")
            appendLine("最后停留阶段：$last")
            appendLine()
            appendLine("【错误输出】")
            if (errors.isEmpty()) appendLine("（没有捕获到错误输出）")
            else errors.forEach { appendLine(it) }
            appendLine()
            appendLine("【启动阶段追踪】")
            appendLine(text)
            appendLine()
            appendLine("【游戏日志末尾】")
            appendLine(tail)
        }
        "游戏进程异常退出，${headline.take(120)}" to report
    }.getOrNull()

    private fun errorOutput(context: Context, trace: String): List<String> {
        val out = ArrayList<String>()
        val logPath = trace.lines().firstOrNull { it.startsWith("日志：") }?.removePrefix("日志：").orEmpty()
        val logFile = File(logPath)
        val dir = logFile.parentFile
        if (dir != null) {
            val analysis = File(dir, "crash-analysis.txt")
            if (analysis.isFile) {
                runCatching {
                    analysis.readLines(Charsets.UTF_8).filter { it.startsWith("原因：") || it.startsWith("退出码：") }
                        .forEach { out.add(it) }
                }
            }
        }
        if (logFile.isFile) {
            runCatching {
                tailText(logFile, 200).lines().filter { errorPattern.containsMatchIn(it) }
                    .take(30).forEach { out.add(it) }
            }
        }
        hsErrFiles(trace).forEach { file ->
            runCatching {
                file.readLines(Charsets.UTF_8).take(40).forEach { out.add("hs_err: $it") }
            }
        }
        val launcherLog = File(File(context.filesDir, "logs"), "launcher.log")
        if (launcherLog.isFile) {
            val since = runCatching {
                file(context).readLines(Charsets.UTF_8).firstOrNull { it.startsWith("=== 启动追踪 ") }
                    ?.removePrefix("=== 启动追踪 ")?.trimEnd(' ', '=')?.trim().orEmpty()
            }.getOrDefault("")
            runCatching {
                tailText(launcherLog, 200).lines()
                    .filter { "[Crash]" in it || errorPattern.containsMatchIn(it) }
                    .filter { "应用已稳定启动" !in it }
                    .filter { since.isBlank() || it.take(19) >= since }
                    .takeLast(20).forEach { out.add(it) }
            }
        }
        val selfCheck = File(File(context.filesDir, "logs"), "launch_selfcheck.log")
        if (selfCheck.isFile) {
            runCatching {
                tailText(selfCheck, 160).lines()
                    .filter { it.startsWith("redirectStdio:") && !it.contains("code=0 ") }
                    .takeLast(4).forEach { out.add(it) }
            }
        }
        val crashFile = File(File(context.filesDir, "logs"), "last_crash.txt")
        if (crashFile.isFile) {
            runCatching {
                crashFile.readText().lines().filter { it.isNotBlank() }.take(30).forEach { out.add(it) }
            }
        }
        readLogcat().forEach { out.add(it) }
        return out.distinct().take(80)
    }

    // HotSpot writes hs_err_pid<PID>.log into its working directory (the
    // instance directory) when its own crash handler fires.
    private fun hsErrFiles(trace: String): List<File> {
        val dir = trace.lines().lastOrNull { it.contains(" game-dir ") }
            ?.substringAfter(" game-dir ")
            ?.replace(Regex("\\s+\\d+/\\d+MB\\s*$"), "")
            ?.trim()
            ?.let { File(it) }
            ?: return emptyList()
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("hs_err_pid") && it.name.endsWith(".log") }
            ?.sortedByDescending { it.lastModified() }
            ?.take(1)
            .orEmpty()
    }

    // Native signals and LMK kills appear only in logcat.
    private fun readLogcat(): List<String> = runCatching {
        val process = ProcessBuilder("logcat", "-d", "-b", "main", "-b", "crash", "-t", "1500")
            .redirectErrorStream(true)
            .start()
        val all: List<String> = process.inputStream.bufferedReader(Charsets.UTF_8).readLines()
        val lines: List<String> = all
            .filter { logcatPattern.containsMatchIn(it) && errorPattern.containsMatchIn(it) }
            .takeLast(60)
        process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)
        process.destroy()
        if (lines.isNotEmpty()) lines
        else all.filter { it.isNotBlank() }.takeLast(8).map { "logcat-raw: $it" }
    }.getOrDefault(emptyList())

    private fun gameLogTail(context: Context): String = runCatching {
        val head = file(context).readLines(Charsets.UTF_8)
        val logPath = head.firstOrNull { it.startsWith("日志：") }?.removePrefix("日志：").orEmpty()
        val log = File(logPath)
        val game = if (logPath.isNotBlank() && log.isFile) tailText(log, 80) else ""
        val launcherLog = File(File(context.filesDir, "logs"), "launcher.log")
        val selfCheck = File(File(context.filesDir, "logs"), "launch_selfcheck.log")
        buildString {
            if (game.isBlank()) appendLine("（未找到游戏日志）") else appendLine(game)
            if (launcherLog.isFile) appendLine("--- 启动器日志 ---").appendLine(tailText(launcherLog, 30))
            if (selfCheck.isFile) appendLine("--- 启动自检 ---").appendLine(tailText(selfCheck, 160))
        }.trim().ifBlank { "（没有游戏日志）" }
    }.getOrDefault("（日志读取失败）")

    private fun tailText(f: File, lines: Int): String = runCatching {
        val bytes = minOf(f.length(), 64 * 1024L)
        val raf = java.io.RandomAccessFile(f, "r")
        raf.seek(f.length() - bytes)
        val buf = ByteArray(bytes.toInt())
        raf.readFully(buf)
        raf.close()
        buf.toString(Charsets.UTF_8).lines().takeLast(lines).joinToString("\n")
    }.getOrDefault("")
}