package top.tcraft.launcher

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import top.tcraft.launcher.ui.theme.TclColors
import java.io.File
import java.io.RandomAccessFile

class GameCrashActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LauncherPrefs.init(this)
        Lang.reloadFromPrefs()
        val code = intent.getIntExtra(EXTRA_CODE, -1)
        val stage = intent.getStringExtra(EXTRA_STAGE).orEmpty()
        val logPath = intent.getStringExtra(EXTRA_LOG).orEmpty()
        val reason = failureReason(stage, logPath)
        val body = buildReport(code, stage, reason, logPath)

        val pad = dp(20)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = TclGameDialog.card(this@GameCrashActivity)
            setPadding(pad, dp(26), pad, pad)
        }
        root.addView(TextView(this).apply {
            text = Lang.translate("游戏启动失败")
            setTextColor(TclColors.Red.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = Lang.translate("可以复制下面的问题信息发给开发者，或返回启动器重试。")
            setTextColor(TclColors.TextSecondary.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(6), 0, dp(12))
        })
        root.addView(TextView(this).apply {
            text = Lang.translate("失败原因")
            setTextColor(TclColors.Accent.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        val reasonView = TextView(this).apply {
            text = reason
            setTextColor(TclColors.Text.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = TclGameDialog.card(this@GameCrashActivity)
        }
        root.addView(reasonView, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6); bottomMargin = dp(12) })

        val detail = TextView(this).apply {
            text = colorize(body)
            setTextColor(TclColors.Text.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextIsSelectable(true)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(TclColors.fieldBg.toArgb())
        }
        root.addView(
            ScrollView(this).apply {
                isVerticalScrollBarEnabled = true
                isScrollbarFadingEnabled = false
                addView(detail)
            },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(12)
            layoutParams = lp
        }
        val copyButton = TclGameDialog.actionButton(this, Lang.translate("复制问题")) {}
        copyButton.setOnClickListener {
            val manager = getSystemService(ClipboardManager::class.java)
            manager?.setPrimaryClip(ClipData.newPlainText("TCraft 崩溃信息", body))
            copyButton.text = Lang.translate("已复制")
        }
        row.addView(copyButton, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(8) })
        row.addView(TclGameDialog.actionButton(this, Lang.translate("返回启动器"), highlight = true) {
            startActivity(Intent(this@GameCrashActivity, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            })
            finish()
        }, LinearLayout.LayoutParams(0, dp(42), 1f))
        root.addView(row)
        setContentView(root)
    }

    private fun failureReason(stage: String, logPath: String): String = buildString {
        val analyzed = runCatching {
            val log = File(logPath)
            val f = File(log.parentFile, "crash-analysis.txt")
            if (!f.isFile) return@runCatching null
            val text = f.readText()
            val start = text.indexOf("===== ")
            val described = if (start >= 0) {
                text.substring(start).substringBefore("\n===== latest.log").trim()
            } else {
                text.substringBefore("\n===== ").lines()
                    .filterNot { it.startsWith("退出码：") || it.startsWith("原因：") }
                    .joinToString("\n").trim()
            }
            described.takeIf { it.isNotBlank() }
        }.getOrNull()
        appendLine(analyzed ?: stage.ifBlank { "游戏进程异常退出" })
        val last = LaunchTrace.lastLines(this@GameCrashActivity, 40).lines()
            .lastOrNull { it.isNotBlank() && !it.startsWith("===") && "[END]" !in it }
        if (last != null) appendLine("${Lang.translate("最后停留阶段")}：$last")
        appendLine(Lang.translate("常见原因：Java 版本与游戏版本不匹配、内存分配过大被系统回收、渲染器与设备 GPU 不匹配、模组依赖不完整。"))
    }.trim()

    private fun colorize(text: String): android.text.SpannableString {
        val spannable = android.text.SpannableString(text)
        var offset = 0
        text.lines().forEach { line ->
            val lower = line.lowercase()
            val color = when {
                lower.contains("error") || lower.contains("exception") || lower.contains("fatal") || lower.contains("错误") -> TclColors.Red.toArgb()
                lower.contains("warn") || lower.contains("警告") -> TclColors.Orange.toArgb()
                line.startsWith("【") -> TclColors.Accent.toArgb()
                else -> TclColors.Text.toArgb()
            }
            spannable.setSpan(
                android.text.style.ForegroundColorSpan(color),
                offset, (offset + line.length).coerceAtMost(text.length),
                android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            offset += line.length + 1
        }
        return spannable
    }

    private fun buildReport(code: Int, stage: String, reason: String, logPath: String): String = buildString {
        appendLine("【游戏启动失败报告】")
        appendLine("设备：${android.os.Build.BRAND} ${android.os.Build.MODEL} / Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
        appendLine("ABI：${android.os.Build.SUPPORTED_ABIS.joinToString(", ")}")
        appendLine("退出码：$code")
        appendLine("失败阶段：$stage")
        appendLine("失败原因：$reason")
        appendLine()
        appendLine("【启动阶段追踪】")
        appendLine(LaunchTrace.lastLines(this@GameCrashActivity, 120))
        appendLine()
        appendLine("【游戏日志末尾】")
        appendLine(if (logPath.isBlank()) "（没有日志路径）" else tail(logPath))
    }

    private fun tail(path: String): String = runCatching {
        val f = File(path)
        if (!f.isFile) return "（日志不存在）"
        val bytes = minOf(f.length(), 64 * 1024L)
        if (bytes <= 0L) return "（日志为空）"
        val raf = RandomAccessFile(f, "r")
        raf.seek(f.length() - bytes)
        val buf = ByteArray(bytes.toInt())
        raf.readFully(buf)
        raf.close()
        buf.toString(Charsets.UTF_8).lines().takeLast(100).joinToString("\n")
    }.getOrDefault("（日志读取失败）")

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val EXTRA_CODE = "exitCode"
        private const val EXTRA_STAGE = "stage"
        private const val EXTRA_LOG = "logPath"

        fun start(context: Context, code: Int, stage: String, logPath: String) {
            val intent = Intent(context, GameCrashActivity::class.java).apply {
                putExtra(EXTRA_CODE, code)
                putExtra(EXTRA_STAGE, stage)
                putExtra(EXTRA_LOG, logPath)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
