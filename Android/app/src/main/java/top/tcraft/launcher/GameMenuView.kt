package top.tcraft.launcher

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import top.tcraft.launcher.terracotta.TerracottaController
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
        fun onRotate(mode: Int)
        fun onOpenLog()
        fun onReturnLauncher()
        fun onExitGame()
        fun onMenuVisibility(open: Boolean)
        // In-game Terracotta multiplayer, like the FCL dialog bound to the game menu.
        fun onHostRoom(): Boolean
        fun onJoinRoom(code: String): Boolean
        fun onLeaveRoom()
    }

    var listener: Listener? = null

    private val prefs = context.getSharedPreferences("game_overlay", Context.MODE_PRIVATE)
    private val dialogs = mutableListOf<AlertDialog>()
    private val accent = Color.rgb(214, 190, 134)
    private val textColor = Color.rgb(255, 248, 230)
    private val muted = Color.rgb(180, 176, 166)
    private val panelColor = Color.argb(244, 26, 25, 22)
    private val ballSize = dp(54)
    private val touchSlop = dp(8).toFloat()
    private val tabNames = listOf("仪表", "触控", "鼠标", "手柄", "旋转", "联机", "终端").map(Lang::translate)

    private val ball: TextView
    private val scrim: View
    private val panel: LinearLayout
    private val panelScroll: ScrollView
    private val tabBar: LinearLayout
    private val content: LinearLayout
    private val tabButtons = mutableListOf<TextView>()
    private lateinit var info: TextView
    private var performanceRow: TextView? = null
    private var mouseRow: TextView? = null
    private var gamepadRow: TextView? = null
    private var touchRow: TextView? = null
    private var logRow: TextView? = null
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
    private var panelWidthPx = dp(332)
    private var drawerDragStartX = 0f
    private var drawerDragStartY = 0f
    private var drawerDragging = false
    private var performanceOn = false
    private var mouseGrabbed = false
    private var rotationMode = 0
    private var selectedTab = 0

    init {
        setWillNotDraw(true)
        rotationMode = prefs.getInt("rotation_mode", 0).coerceIn(0, 2)
        ball = TextView(context).apply {
            text = "T"
            gravity = Gravity.CENTER
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            isClickable = true
            isFocusable = true
            background = circle(panelColor, accent, 2)
            elevation = dp(8).toFloat()
            contentDescription = Lang.translate("TCraft 游戏菜单")
        }
        panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        tabBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(8))
        }
        content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        panelScroll = ScrollView(context).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = true
            elevation = dp(12).toFloat()
            background = rounded(panelColor, accent, 16)
            addView(panel, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            visibility = View.INVISIBLE
        }
        // FCL-style side drawer: full-height panel slides in from the left edge.
        scrim = View(context).apply {
            setBackgroundColor(Color.argb(46, 0, 0, 0))
            visibility = View.GONE
            isClickable = true
            setOnClickListener { hideMenu() }
        }
        addView(scrim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(ball, LayoutParams(ballSize, ballSize))
        addView(panelScroll, LayoutParams(dp(332), LayoutParams.MATCH_PARENT, Gravity.START))
        panelScroll.setOnTouchListener { _, event -> handleDrawerDrag(event) }
        buildPanel()
        ball.setOnTouchListener { view, event -> handleBallTouch(view, event) }
    }

    private fun buildPanel() {
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            text = Lang.translate("游戏菜单")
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
        header.addView(title, LinearLayout.LayoutParams(0, dp(36), 1f))
        header.addView(close, LinearLayout.LayoutParams(dp(36), dp(36)))
        panel.addView(header)

        info = TextView(context).apply {
            setTextColor(muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(0, 0, 0, dp(2))
        }
        panel.addView(info)

        tabNames.forEachIndexed { index, name ->
            val tab = TextView(context).apply {
                text = name
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                isClickable = true
                setOnClickListener { selectTab(index) }
            }
            tabBar.addView(tab, LinearLayout.LayoutParams(0, dp(32), 1f).apply {
                marginEnd = dp(3)
            })
            tabButtons.add(tab)
        }
        panel.addView(tabBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        panel.addView(content, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        selectTab(0)
    }

    private fun selectTab(index: Int) {
        selectedTab = index.coerceIn(0, tabNames.lastIndex)
        tabButtons.forEachIndexed { i, tab ->
            val active = i == selectedTab
            tab.setTextColor(if (active) accent else muted)
            tab.background = rounded(
                if (active) Color.argb(34, 214, 190, 134) else Color.TRANSPARENT,
                Color.TRANSPARENT,
                8
            )
        }
        rebuildContent()
    }

    private fun rebuildContent() {
        content.removeAllViews()
        performanceRow = null
        mouseRow = null
        gamepadRow = null
        touchRow = null
        logRow = null
        when (selectedTab) {
            0 -> buildDashboard()
            1 -> buildTouchTab()
            2 -> buildMouseTab()
            3 -> buildGamepadTab()
            4 -> buildRotationTab()
            5 -> buildLinkTab()
            else -> buildTerminalTab()
        }
    }

    private fun buildDashboard() {
        content.addView(menuRow("继续游戏") {
            hideMenu()
            listener?.onResumeGame()
        })
        content.addView(menuRow("编辑控件") {
            hideMenu()
            listener?.onEditControls()
        })
        content.addView(menuRow("游戏内聊天") {
            hideMenu()
            listener?.onChat()
        })
        content.addView(menuRow("截图") {
            hideMenu()
            listener?.onScreenshot()
        })
        content.addView(menuRow("返回启动器") {
            hideMenu()
            trackDialog(AlertDialog.Builder(context)
                .setTitle(Lang.translate("返回启动器"))
                .setMessage(Lang.translate("游戏会退出，未保存的世界进度可能丢失。确定返回吗？"))
                .setPositiveButton(Lang.translate("返回")) { _, _ -> listener?.onReturnLauncher() }
                .setNegativeButton(Lang.translate("取消"), null)
                .create()).show()
        })
        content.addView(menuRow("退出游戏") {
            hideMenu()
            trackDialog(AlertDialog.Builder(context)
                .setTitle(Lang.translate("退出游戏"))
                .setMessage(Lang.translate("确定退出当前游戏吗？未保存的世界进度可能丢失。"))
                .setPositiveButton(Lang.translate("退出")) { _, _ -> listener?.onExitGame() }
                .setNegativeButton(Lang.translate("取消"), null)
                .create()).show()
        })
    }

    private fun buildTouchTab() {
        content.addView(sectionLabel("触控"))
        touchRow = menuRow("") {
            touchVisible = listener?.onToggleTouchControls() ?: !touchVisible
            updateTouchRow()
        }
        content.addView(touchRow)
        updateTouchRow()
        content.addView(menuRow("编辑当前控件布局") {
            hideMenu()
            listener?.onEditControls()
        })
        content.addView(hint("隐藏控件后仍可通过悬浮球打开菜单并重新显示。"))
    }

    private fun buildMouseTab() {
        content.addView(sectionLabel("鼠标"))
        mouseRow = menuRow("") {
            mouseGrabbed = listener?.onToggleMouse() ?: !mouseGrabbed
            updateMouseRow()
        }
        content.addView(mouseRow)
        updateMouseRow()
        content.addView(hint("指针模式用于点击菜单和按钮；抓取模式用于转动视角。"))
    }

    private fun buildGamepadTab() {
        content.addView(sectionLabel("手柄"))
        gamepadRow = menuRow("") {
            if (!gamepadConnected) {
                info.text = Lang.translate("未检测到手柄，请连接蓝牙或 USB 手柄")
                return@menuRow
            }
            gamepadEnabled = listener?.onToggleGamepad() ?: !gamepadEnabled
            updateGamepadRow()
        }
        content.addView(gamepadRow)
        updateGamepadRow()
        content.addView(hint("按键映射由启动器「控制设置」统一管理。"))
    }

    private fun buildRotationTab() {
        content.addView(sectionLabel("屏幕旋转"))
        val labels = listOf("跟随重力感应", "锁定横屏", "锁定反向横屏")
        labels.forEachIndexed { mode, label ->
            content.addView(menuRow(Lang.translate(label) + if (rotationMode == mode) "  ✓" else "") {
                rotationMode = mode
                prefs.edit().putInt("rotation_mode", mode).apply()
                listener?.onRotate(mode)
                rebuildContent()
            })
        }
        content.addView(hint("部分设备的重力感应方向相反，可手动锁定。"))
    }

    private fun buildTerminalTab() {
        content.addView(sectionLabel("运行时"))
        performanceRow = menuRow("") {
            performanceOn = listener?.onTogglePerformance() ?: !performanceOn
            updatePerformanceRow()
        }
        content.addView(performanceRow)
        updatePerformanceRow()
        logRow = menuRow(if (crashAvailable) "查看崩溃日志" else "查看运行日志") {
            hideMenu()
            listener?.onOpenLog()
        }
        content.addView(logRow)
        content.addView(menuRow("复制设备信息") {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("TCraft", info.text))
            info.text = "${info.text} · ${Lang.translate("已复制")}"
        })
    }

    private fun buildLinkTab() {
        content.addView(sectionLabel("联机"))
        val link = LinkStore
        val snapshot = TerracottaController.snapshot
        when {
            link.connected -> {
                val isHost = link.host
                content.addView(plainRow(
                    if (isHost) Lang.translate("房间已创建，等待好友加入")
                    else Lang.translate("已连接房主，可开始游戏") +
                        "（" + Lang.translate("服务器 IP 已可粘贴到多人游戏列表") + "）"
                ))
                val code = if (isHost) link.roomCode else snapshot.url
                if (code.isNotBlank()) {
                    content.addView(codeRow(code))
                    content.addView(menuRow(if (isHost) "复制联机码" else "复制服务器地址") {
                        copyLinkCode(code, if (isHost) "联机码" else "服务器地址")
                    })
                }
                content.addView(menuRow(if (isHost) "关闭房间" else "离开房间") {
                    hideMenu()
                    listener?.onLeaveRoom()
                })
            }
            link.connecting -> {
                content.addView(plainRow(link.status.ifBlank { Lang.translate("正在建立联机") }))
                content.addView(menuRow("取消") {
                    hideMenu()
                    listener?.onLeaveRoom()
                })
            }
            else -> {
                content.addView(menuRow("创建房间") {
                    val started = listener?.onHostRoom() ?: false
                    if (!started) {
                        hideMenu()
                        android.widget.Toast.makeText(
                            context,
                            TerracottaController.lastError
                                ?: Lang.translate("联机未初始化，请重试"),
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        hideMenu()
                    }
                })
                content.addView(hint(Lang.translate("房主需先在单人游戏中「对局域网开放」。")))
                content.addView(menuRow("加入房间") { showJoinRoomDialog() })
            }
        }
        content.addView(hint(Lang.translate("首次使用需允许 VPN 权限；联机期间请保持系统通知常驻。")))
    }

    private fun plainRow(text: String): TextView = TextView(context).apply {
        this.text = Lang.translate(text)
        setTextColor(muted)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(dp(12), dp(4), dp(12), dp(4))
    }

    private fun codeRow(code: String): TextView = TextView(context).apply {
        text = code
        setTextColor(accent)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        typeface = Typeface.MONOSPACE
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
        setPadding(dp(10), 0, dp(10), 0)
        isClickable = true
        background = rounded(Color.argb(30, 214, 190, 134), Color.TRANSPARENT, 10)
        setOnClickListener { copyLinkCode(code, "联机码") }
        contentDescription = Lang.translate("点击复制联机码")
    }

    private fun copyLinkCode(code: String, label: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("TCraft-Link", code))
        android.widget.Toast.makeText(
            context,
            Lang.translate("已复制") + " " + Lang.translate(label),
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    private fun showJoinRoomDialog() {
        val input = EditText(context).apply {
            setHint(Lang.translate("粘贴朋友发给你的联机码"))
            setSingleLine(true)
            setTextColor(textColor)
            setHintTextColor(muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            isAllCaps = true
        }
        val wrap = FrameLayout(context).apply {
            setPadding(dp(16), dp(10), dp(16), dp(4))
            addView(input, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val dialog = trackDialog(AlertDialog.Builder(context)
            .setTitle(Lang.translate("加入房间"))
            .setView(wrap)
            .setPositiveButton(Lang.translate("加入")) { _, _ ->
                val ok = listener?.onJoinRoom(input.text.toString().trim()) ?: false
                if (ok) hideMenu() else {
                    android.widget.Toast.makeText(
                        context,
                        TerracottaController.lastError
                            ?: Lang.translate("联机码无效或格式不受支持"),
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
            .setNegativeButton(Lang.translate("取消"), null)
            .create())
        dialog.show()
    }

    private fun sectionLabel(text: String): TextView = TextView(context).apply {
        this.text = Lang.translate(text)
        setTextColor(accent)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setPadding(dp(2), dp(2), 0, dp(4))
    }

    private fun hint(text: String): TextView = TextView(context).apply {
        this.text = Lang.translate(text)
        setTextColor(muted)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        setPadding(dp(2), dp(6), dp(2), dp(2))
    }

    private fun menuRow(label: String, action: () -> Unit): TextView = TextView(context).apply {
        text = Lang.translate(label)
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), 0, dp(12), 0)
        isClickable = true
        background = rounded(Color.argb(22, 255, 255, 255), Color.TRANSPARENT, 10)
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42)).apply {
            bottomMargin = dp(5)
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
        performanceRow?.text = Lang.translate("性能信息：") + Lang.translate(if (performanceOn) "开" else "关")
    }

    private fun updateMouseRow() {
        mouseRow?.text = Lang.translate("鼠标：") + Lang.translate(if (mouseGrabbed) "已抓取" else "指针模式")
    }

    private fun updateGamepadRow() {
        gamepadRow?.text = Lang.translate(
            when {
                !gamepadConnected -> "手柄：未连接"
                gamepadEnabled -> "手柄：已连接 · 开启"
                else -> "手柄：已连接 · 关闭"
            }
        )
        gamepadRow?.alpha = if (gamepadConnected) 1f else 0.5f
    }

    private fun updateTouchRow() {
        touchRow?.text = Lang.translate("触控控件：") + Lang.translate(if (touchVisible) "显示" else "隐藏")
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
        logRow?.text = Lang.translate(if (value) "查看崩溃日志" else "查看运行日志")
    }

    fun showMenu() {
        if (menuOpen) return
        menuOpen = true
        panelScroll.visibility = View.VISIBLE
        panelScroll.translationX = -panelWidthPx.toFloat()
        panelScroll.animate().translationX(0f).setDuration(220)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        scrim.visibility = View.VISIBLE
        ball.text = "×"
        listener?.onMenuVisibility(true)
        // Refresh the multiplayer tab so it shows the live Terracotta state.
        if (selectedTab == 5) rebuildContent()
    }

    fun hideMenu() {
        if (!menuOpen) return
        menuOpen = false
        panelScroll.animate().translationX(-panelWidthPx.toFloat()).setDuration(200)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .withEndAction { panelScroll.visibility = View.INVISIBLE }
            .start()
        scrim.visibility = View.GONE
        ball.text = "T"
        listener?.onMenuVisibility(false)
    }

    // Drag the open drawer to the right to dismiss it, like the FCL side drawer.
    private fun handleDrawerDrag(event: MotionEvent): Boolean {
        if (!menuOpen) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                drawerDragStartX = event.x
                drawerDragStartY = event.y
                drawerDragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - drawerDragStartX
                val dy = event.y - drawerDragStartY
                if (!drawerDragging && abs(dx) > dp(8).toFloat() && abs(dx) > abs(dy)) drawerDragging = true
                if (drawerDragging) {
                    panelScroll.animate().cancel()
                    panelScroll.translationX = (-panelWidthPx + dx).coerceIn(-panelWidthPx.toFloat(), 0f)
                }
                return drawerDragging
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!drawerDragging) return false
                drawerDragging = false
                if (panelScroll.translationX > -panelWidthPx * 0.4f) hideMenu()
                else panelScroll.animate().translationX(0f).setDuration(180).start()
                return true
            }
        }
        return false
    }

    fun isMenuOpen(): Boolean = menuOpen

    private fun trackDialog(dialog: AlertDialog): AlertDialog {
        dialogs.add(dialog)
        return dialog
    }

    fun releaseDialogs() {
        dialogs.forEach { runCatching { it.dismiss() } }
        dialogs.clear()
    }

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
        panelWidthPx = min(dp(332), (w * 0.72f).toInt())
        val params = panelScroll.layoutParams
        if (params.width != panelWidthPx) {
            params.width = panelWidthPx
            panelScroll.layoutParams = params
        }
        panelScroll.translationX = -panelWidthPx.toFloat()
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
