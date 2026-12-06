package top.tcraft.launcher

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.min

class GameMenuView(context: Context) : FrameLayout(context) {
    interface Listener {
        fun onResumeGame()
        fun onEditControls()
        fun onChat()
        fun onScreenshot()
        fun onTogglePerformance(): Boolean
        fun onToggleMouse(): Boolean
        fun onToggleGamepad(): Boolean
        fun onToggleTouchControls(): Boolean
        fun onOpenLog()
        fun onReturnLauncher()
        fun onExitGame()
        fun onMenuVisibility(open: Boolean)
    }

    var listener: Listener? = null

    private val prefs = context.getSharedPreferences("game_overlay", Context.MODE_PRIVATE)
    private val accent = Color.rgb(214, 190, 134)
    private val textColor = Color.rgb(255, 248, 230)
    private val muted = Color.rgb(180, 176, 166)
    private val panelColor = Color.argb(244, 26, 25, 22)
    private val ballSize = dp(54)
    private val touchSlop = dp(8).toFloat()

    private val ball: TextView
    private val panel: LinearLayout
    private val panelScroll: ScrollView
    private lateinit var info: TextView
    private lateinit var performanceRow: TextView
    private lateinit var mouseRow: TextView
    private lateinit var gamepadRow: TextView
    private lateinit var touchRow: TextView
    private lateinit var logRow: TextView
    private var gamepadConnected = false
    private var gamepadEnabled = true
    private var touchVisible = true
    private var crashAvailable = false
    private var ballX = -1f
    private var ballY = -1f
    private var downRawX = 0f
    private var downRawY = 0f
    private var startBallX = 0f
    private var startBallY = 0f
    private var dragging = false
    private var menuOpen = false
    private var performanceOn = false
    private var mouseGrabbed = false

    init {
        setWillNotDraw(true)
        ball = TextView(context).apply {
            text = "T"
            gravity = Gravity.CENTER
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            isClickable = true
            isFocusable = true
            background = circle(panelColor, accent, 2)
            elevation = dp(8).toFloat()
            contentDescription = "TCraft 游戏菜单"
        }
        panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(panelColor, accent, 16)
        }
        panelScroll = ScrollView(context).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = true
            addView(panel, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            visibility = View.GONE
        }
        addView(ball, LayoutParams(ballSize, ballSize))
        addView(
            panelScroll,
            LayoutParams(dp(300), dp(390), Gravity.END or Gravity.BOTTOM).apply {
                rightMargin = dp(12)
                bottomMargin = dp(18)
            }
        )
        buildPanel()
        ball.setOnTouchListener { view, event -> handleBallTouch(view, event) }
    }

    private fun buildPanel() {
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            text = "游戏菜单"
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setTypeface(typeface, Typeface.BOLD)
        }
        val close = TextView(context).apply {
            text = "×"
            gravity = Gravity.CENTER
            setTextColor(muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            isClickable = true
            setOnClickListener { hideMenu() }
        }
        header.addView(title, LinearLayout.LayoutParams(0, dp(38), 1f))
        header.addView(close, LinearLayout.LayoutParams(dp(38), dp(38)))
        panel.addView(header)

        info = TextView(context).apply {
            setTextColor(muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, 0, 0, dp(8))
        }
        panel.addView(info)

        panel.addView(menuRow("继续游戏") {
            hideMenu()
            listener?.onResumeGame()
        })
        panel.addView(menuRow("编辑控件") {
            hideMenu()
            listener?.onEditControls()
        })
        panel.addView(menuRow("游戏内聊天") {
            hideMenu()
            listener?.onChat()
        })
        panel.addView(menuRow("截图") {
            hideMenu()
            listener?.onScreenshot()
        })
        performanceRow = menuRow("") {
            performanceOn = listener?.onTogglePerformance() ?: !performanceOn
            updatePerformanceRow()
        }
        panel.addView(performanceRow)
        mouseRow = menuRow("") {
            mouseGrabbed = listener?.onToggleMouse() ?: !mouseGrabbed
            updateMouseRow()
        }
        panel.addView(mouseRow)
        gamepadRow = menuRow("") {
            if (!gamepadConnected) {
                info.text = "未检测到手柄，请连接蓝牙或 USB 手柄"
                return@menuRow
            }
            gamepadEnabled = listener?.onToggleGamepad() ?: !gamepadEnabled
            updateGamepadRow()
        }
        panel.addView(gamepadRow)
        touchRow = menuRow("") {
            touchVisible = listener?.onToggleTouchControls() ?: !touchVisible
            updateTouchRow()
        }
        panel.addView(touchRow)
        logRow = menuRow("查看运行日志") {
            hideMenu()
            listener?.onOpenLog()
        }
        panel.addView(logRow)
        panel.addView(menuRow("返回启动器") {
            hideMenu()
            AlertDialog.Builder(context)
                .setTitle("返回启动器")
                .setMessage("游戏会退出，未保存的世界进度可能丢失。确定返回吗？")
                .setPositiveButton("返回") { _, _ -> listener?.onReturnLauncher() }
                .setNegativeButton("取消", null)
                .show()
        })
        panel.addView(menuRow("退出游戏") {
            hideMenu()
            AlertDialog.Builder(context)
                .setTitle("退出游戏")
                .setMessage("确定退出当前游戏吗？未保存的世界进度可能丢失。")
                .setPositiveButton("退出") { _, _ -> listener?.onExitGame() }
                .setNegativeButton("取消", null)
                .show()
        })
        updatePerformanceRow()
        updateMouseRow()
        updateGamepadRow()
        updateTouchRow()
    }

    private fun menuRow(label: String, action: () -> Unit): TextView = TextView(context).apply {
        text = label
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), 0, dp(12), 0)
        isClickable = true
        background = rounded(Color.argb(22, 255, 255, 255), Color.TRANSPARENT, 10)
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(44)).apply {
            bottomMargin = dp(6)
        }
    }

    fun setGameInfo(version: String, renderer: String) {
        info.text = "$version · $renderer"
    }

    fun setPerformanceVisible(value: Boolean) {
        performanceOn = value
        updatePerformanceRow()
    }

    fun setMouseGrabbed(value: Boolean) {
        mouseGrabbed = value
        updateMouseRow()
    }

    private fun updatePerformanceRow() {
        performanceRow.text = "性能信息：${if (performanceOn) "开" else "关"}"
    }

    private fun updateMouseRow() {
        mouseRow.text = "鼠标：${if (mouseGrabbed) "已抓取" else "指针模式"}"
    }

    private fun updateGamepadRow() {
        gamepadRow.text = when {
            !gamepadConnected -> "手柄：未连接"
            gamepadEnabled -> "手柄：已连接 · 开启"
            else -> "手柄：已连接 · 关闭"
        }
        gamepadRow.alpha = if (gamepadConnected) 1f else 0.5f
    }

    private fun updateTouchRow() {
        touchRow.text = "触控控件：${if (touchVisible) "显示" else "隐藏"}"
    }

    fun setGamepadConnected(value: Boolean) {
        if (value && !gamepadConnected) gamepadEnabled = true
        if (!value) gamepadEnabled = false
        gamepadConnected = value
        updateGamepadRow()
    }

    fun setTouchControlsVisible(value: Boolean) {
        touchVisible = value
        updateTouchRow()
    }

    fun setCrashAvailable(value: Boolean) {
        crashAvailable = value
        logRow.text = if (value) "查看崩溃日志" else "查看运行日志"
    }

    fun showMenu() {
        if (menuOpen) return
        menuOpen = true
        panelScroll.visibility = View.VISIBLE
        ball.text = "×"
        listener?.onMenuVisibility(true)
    }

    fun hideMenu() {
        if (!menuOpen) return
        menuOpen = false
        panelScroll.visibility = View.GONE
        ball.text = "T"
        listener?.onMenuVisibility(false)
    }

    fun isMenuOpen(): Boolean = menuOpen

    private fun handleBallTouch(view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                startBallX = view.x
                startBallY = view.y
                dragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) dragging = true
                if (dragging) {
                    ballX = (startBallX + dx).coerceIn(0f, (width - ballSize).toFloat())
                    ballY = (startBallY + dy).coerceIn(0f, (height - ballSize).toFloat())
                    view.x = ballX
                    view.y = ballY
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    prefs.edit().putFloat("ball_x", ballX).putFloat("ball_y", ballY).apply()
                } else if (menuOpen) {
                    hideMenu()
                } else {
                    showMenu()
                }
                dragging = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
        }
        return false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (ballX < 0f) {
            ballX = prefs.getFloat("ball_x", w - ballSize - dp(12).toFloat())
            ballY = prefs.getFloat("ball_y", h * 0.28f)
        }
        ballX = ballX.coerceIn(0f, (w - ballSize).toFloat())
        ballY = ballY.coerceIn(0f, (h - ballSize).toFloat())
        ball.x = ballX
        ball.y = ballY
        val maxHeight = (h - dp(24)).coerceAtLeast(dp(220))
        val params = panelScroll.layoutParams
        if (params.height > maxHeight) {
            params.height = min(maxHeight, dp(390))
            panelScroll.layoutParams = params
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(fill: Int, stroke: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fill)
            if (Color.alpha(stroke) > 0) setStroke(dp(1), stroke)
        }

    private fun circle(fill: Int, stroke: Int, strokeDp: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
            setStroke(dp(strokeDp), stroke)
        }
}
