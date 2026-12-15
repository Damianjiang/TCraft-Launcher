package top.tcraft.launcher

import android.content.Context
import android.os.Build
import top.tcraft.launcher.model.Instance
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GameFailure(
    val title: String,
    val summary: String,
    val detail: String,
    val logPath: String,
    val reportPath: String
)

object GameErrorReporter {
    fun build(
        context: Context,
        instance: Instance,
        spec: NativeGameLauncher.Spec?,
        stage: String,
        exitCode: Int,
        throwable: Throwable? = null
    ): GameFailure {
        val dataRoot = spec?.dataRoot?.takeIf { it.isNotBlank() } ?: InstancePaths.dataDir(instance).absolutePath
        val logFile = File(dataRoot, "logs/latest.log")
        val crashDir = File(dataRoot, "crash-reports")
        val logTail = tail(logFile, 260)
        val crashTail = crashDir.listFiles()
            ?.filter { it.isFile }
            ?.maxByOrNull { it.lastModified() }
            ?.let { tail(it, 180) }
            .orEmpty()
        val reason = reason(exitCode, throwable, logTail + "\n" + crashTail)
        val renderer = spec?.let { RendererPolicy.label(it.renderer) } ?: "未指定"
        val resolved = spec?.let {
            runCatching { RendererPolicy.resolveRenderer(context, it.renderer, instance.version) }.getOrNull()
        }
        val rendererId = resolved?.pojavId ?: ""
        val rendererReason = resolved?.reason
        val javaMajor = spec?.javaMajor ?: 0
        val javaPath = spec?.javaPath.orEmpty()
        val version = instance.version.ifBlank { spec?.version.orEmpty() }
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val report = File(dataRoot, "logs/crash-$timestamp.txt")
        val detail = buildString {
            appendLine("阶段：$stage")
            appendLine("退出码：$exitCode")
            appendLine("实例：${instance.name}")
            appendLine("版本：$version")
            appendLine("加载器：${instance.loader}")
            appendLine("渲染器：$renderer${if (rendererId.isNotBlank()) "（$rendererId）" else ""}")
            if (!rendererReason.isNullOrBlank()) appendLine("渲染器说明：$rendererReason")
            appendLine("Java：$javaMajor  $javaPath")
            appendLine("设备：${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} / ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("游戏目录：$dataRoot")
            appendLine("运行日志：${logFile.absolutePath}")
            if (throwable != null) {
                appendLine()
                appendLine("异常：${throwable.javaClass.name}: ${throwable.message.orEmpty()}")
                appendLine(throwable.stackTraceToString().take(6000))
            }
            appendLine()
            appendLine("判断：$reason")
            appendLine()
            appendLine("latest.log 末尾：")
            appendLine(logTail.ifBlank { "没有生成 latest.log" })
            if (crashTail.isNotBlank()) {
                appendLine()
                appendLine("crash-reports 末尾：")
                appendLine(crashTail)
            }
        }
        runCatching {
            report.parentFile?.mkdirs()
            report.writeText(detail, Charsets.UTF_8)
        }
        return GameFailure(
            title = if (exitCode == 0) "游戏已退出" else "游戏启动失败",
            summary = reason,
            detail = detail,
            logPath = logFile.absolutePath,
            reportPath = report.absolutePath
        )
    }

    fun latestReport(context: Context, instance: Instance): File? {
        val dir = File(InstancePaths.dataDir(instance), "logs")
        return dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("crash-") && it.name.endsWith(".txt") }
            ?.maxByOrNull { it.lastModified() }
    }

    private fun reason(exitCode: Int, throwable: Throwable?, text: String): String {
        val source = (throwable?.toString().orEmpty() + "\n" + text).lowercase(Locale.US)
        return when {
            "unsupportedclassversionerror" in source -> "Java 版本与游戏不匹配，请更换匹配的 Java 运行时"
            "unsatisfiedlinkerror" in source && ("libjava" in source || "libjvm" in source || "libjli" in source) ->
                "Java 运行时缺少 libjava/libjvm，请在设置中重新安装 Java"
            "运行库解压不完整" in source || "解压不完整" in source -> "运行库解压不完整，请重新安装启动器"
            "outofmemoryerror" in source -> "内存不足，请降低内存分配或关闭后台应用"
            "noclassdeffounderror" in source || "classnotfoundexception" in source -> "缺少依赖或加载器文件不完整"
            "nosuchmethoderror" in source -> "模组或加载器版本不兼容"
            "modlauncher" in source || "fabricloader" in source || "forge" in source || "mixin" in source ->
                "模组或加载器依赖不完整"
            "opengl es version" in source || "gl version" in source || "version is insufficient" in source ->
                "设备 OpenGL 版本不足，建议切换到 GL4ES 渲染器"
            "glfw error" in source || "egl" in source || "gles" in source || "opengl context" in source ->
                "图形渲染初始化失败，可切换渲染器后重试"
            "openal" in source || "audio" in source -> "声音设备初始化失败"
            "permission denied" in source || "eacces" in source -> "文件权限不足，请检查游戏目录"
            throwable != null -> "${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()}"
            exitCode != 0 -> "游戏进程异常退出，退出码 $exitCode"
            else -> "游戏正常退出"
        }
    }

    private fun tail(file: File, lines: Int): String {
        if (!file.isFile) return ""
        return runCatching {
            val maxBytes = 256 * 1024
            val raf = java.io.RandomAccessFile(file, "r")
            raf.use {
                val len = it.length()
                val start = (len - maxBytes).coerceAtLeast(0L)
                it.seek(start)
                val bytes = ByteArray((len - start).toInt())
                it.readFully(bytes)
                String(bytes, Charsets.UTF_8).lines().takeLast(lines).joinToString("\n")
            }
        }.getOrDefault("")
    }
}
