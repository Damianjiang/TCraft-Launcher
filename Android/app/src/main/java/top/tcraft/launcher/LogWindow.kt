package top.tcraft.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.RandomAccessFile

class LogWindow(context: Context, private val path: String, private val onClose: () -> Unit) :
    FrameLayout(context) {

    private val text = TextView(context).apply {
        setTextColor(Color.rgb(220, 220, 214))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
        typeface = Typeface.MONOSPACE
        setTextIsSelectable(true)
        setPadding(12, 8, 12, 8)
    }
    private val scroll = ScrollView(context).apply {
        setBackgroundColor(Color.argb(210, 18, 20, 26))
        addView(text, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    private val handler = Handler(Looper.getMainLooper())
    private var lastLength = 0L
    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1000L)
        }
    }

    init {
        val close = TextView(context).apply {
            this.text = Lang.translate("关闭日志窗口")
            setTextColor(Color.rgb(255, 248, 230))
            textSize = 12f
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(180, 30, 34, 42))
            setPadding(16, 8, 16, 8)
            setOnClickListener { onClose() }
        }
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(close, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.TOP))
        refresh()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        handler.post(tick)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    private fun refresh() {
        val file = File(path)
        if (!file.isFile || file.length() == lastLength) return
        lastLength = file.length()
        val tail = runCatching {
            val bytes = minOf(file.length(), 32 * 1024L)
            if (bytes <= 0L) return@runCatching ""
            val raf = RandomAccessFile(file, "r")
            raf.seek(file.length() - bytes)
            val buf = ByteArray(bytes.toInt())
            raf.readFully(buf)
            raf.close()
            buf.toString(Charsets.UTF_8)
        }.getOrDefault("")
        text.text = if (tail.isEmpty()) Lang.translate("暂无日志") else tail
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }
}
