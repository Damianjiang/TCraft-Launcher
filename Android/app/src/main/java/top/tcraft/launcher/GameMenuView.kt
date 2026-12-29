package top.tcraft.launcher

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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import com.tungsten.fclauncher.keycodes.FCLKeycodes
import top.tcraft.launcher.terracotta.TerracottaController
import kotlin.math.abs
import kotlin.math.min

class GameMenuView(context: Context) : FrameLayout(context) {
    private companion object {
        const val MP = ViewGroup.LayoutParams.MATCH_PARENT
        const val WP = ViewGroup.LayoutParams.WRAP_CONTENT
    }

    interface Listener {
        fun onResumeGame()
        fun onEditControls()
        fun onResetControls()
        fun onCommandInput()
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
        fun onOverlaySettingChanged(key: String)
        fun onHostRoom(): Boolean
        fun onJoinRoom(code: String): Boolean
        fun onLeaveRoom()
        fun onQuickInputManage()
        fun onSendKey()
        fun onServerList()
        fun onImportResources()
        fun onUndoEdit()
        fun onRedoEdit()
        fun onGamepadBinding()
        fun onGamepadResetMapper()
        fun onLogWindow()
    }

    var listener: Listener? = null

    private val prefs = context.getSharedPreferences("game_overlay", Context.MODE_PRIVATE)
    private val dialogs = mutableListOf<TclGameDialog>()

    private val drawerAlpha = 128
    private val cardAlpha = 32
    private val accent = Color.rgb(247, 202, 104)
    private val textColor = Color.rgb(248, 248, 250)
    private val muted = Color.rgb(205, 209, 220)
    private val strokeColor = Color.argb(78, 255, 255, 255)
    private val ballSize = dp(44)
    private val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val longPressTimeout = android.view.ViewConfiguration.getLongPressTimeout().toLong()

    private val categoryNames = listOf(
        "功能", "手势", "鼠标", "手柄", "陀螺仪", "调试", "联机", "终端"
    ).map(Lang::translate)
    private val categoryIcons = listOf(
        R.drawable.ic_sliders_horizontal, R.drawable.ic_smartphone,
        R.drawable.ic_grid_2x2, R.drawable.ic_puzzle,
        R.drawable.ic_rotate_ccw, R.drawable.ic_wrench,
        R.drawable.ic_network, R.drawable.ic_scroll_text
    )

    private val keyNames = listOf("F8", "F9", "F10", "F11", "F12", "Enter", "Tab", "Esc", "空格", "左 Shift")
    private val keyValues = listOf(
        FCLKeycodes.KEY_F8,
        FCLKeycodes.KEY_F9,
        FCLKeycodes.KEY_F10,
        FCLKeycodes.KEY_F11,
        FCLKeycodes.KEY_F12,
        FCLKeycodes.KEY_ENTER,
        FCLKeycodes.KEY_TAB,
        FCLKeycodes.KEY_ESC,
        FCLKeycodes.KEY_SPACE,
        FCLKeycodes.KEY_LEFTSHIFT
    )
    private val modifierNames = listOf("无", "Shift", "Ctrl", "Alt")

    private val ball: ImageView
    private val scrim: View
    private val leftScroll: ScrollView
    private val rightScroll: ScrollView
    private val leftPanel: LinearLayout
    private val rightPanel: LinearLayout
    private val tabBar: LinearLayout
    private val content: LinearLayout
    private val tabButtons = mutableListOf<ImageView>()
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
    private var downTime = 0L
    private var dragging = false
    private var menuOpen = false
    private var drawerWidthPx = dp(300)
    private var drawerDragStartX = 0f
    private var drawerDragStartY = 0f
    private var drawerDragOriginX = 0f
    private var drawerDragBaseX = 0f
    private var drawerDragging = false
    private var drawerVerticalLocked = false
    private var performanceOn = false
    private var mouseGrabbed = false
    private var rotationMode = 0
    private var selectedTab = 0
    private var menuBgAlpha = 0
    private var ballLocked = false
    private var ballMini = false
    private var ballAlpha = 0.78f
    private var fullscreenState = true

    init {
        setWillNotDraw(true)
        rotationMode = prefs.getInt("rotation_mode", 0).coerceIn(0, 2)
        menuBgAlpha = prefs.getInt("menu_alpha_v2", drawerAlpha).coerceIn(20, 200)
        ballLocked = prefs.getBoolean("ball_locked", false)
        ballMini = prefs.getBoolean("ball_mini", false)
        ballAlpha = (prefs.getInt("ball_alpha", 78).coerceIn(20, 100)) / 100f
        selectedTab = prefs.getInt("last_tab", 0).coerceIn(0, categoryNames.lastIndex)

        ball = ImageView(context).apply {
            setImageResource(R.drawable.ic_tcraft_orb)
            scaleType = ImageView.ScaleType.FIT_CENTER
            isClickable = true
            isFocusable = true
            background = circle(Color.argb(menuBgAlpha, 20, 22, 28), Color.argb(170, 255, 255, 255), 2)
            elevation = dp(8).toFloat()
            alpha = orbAlpha()
            contentDescription = Lang.translate("TCraft 游戏菜单")
        }
        leftPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(Color.argb(menuBgAlpha, 20, 22, 28), strokeColor, 8)
        }
        rightPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = rounded(Color.argb(menuBgAlpha, 20, 22, 28), strokeColor, 8)
        }
        tabBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        leftScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            elevation = dp(10).toFloat()
            addView(leftPanel, ViewGroup.LayoutParams(MP, WP))
            visibility = View.INVISIBLE
        }
        rightScroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            elevation = dp(10).toFloat()
            addView(rightPanel, ViewGroup.LayoutParams(MP, WP))
            visibility = View.INVISIBLE
        }
        scrim = View(context).apply {
            setBackgroundColor(Color.argb(56, 0, 0, 0))
            visibility = View.GONE
            isClickable = true
            setOnClickListener { hideMenu() }
        }
        addView(scrim, LayoutParams(MP, MP))
        addView(ball, LayoutParams(ballSize, ballSize))
        addView(leftScroll, LayoutParams(dp(300), MP, Gravity.START))
        addView(rightScroll, LayoutParams(dp(300), MP, Gravity.END))
        leftScroll.setOnTouchListener { _, event -> handleDrawerDrag(event, false) }
        rightScroll.setOnTouchListener { _, event -> handleDrawerDrag(event, true) }
        buildLeftPanel()
        buildRightPanel()
        applyBallMode()
        applyBallVisibility()
        ball.setOnTouchListener { view, event -> handleBallTouch(view, event) }
    }

    private fun buildLeftPanel() {
        leftPanel.addView(panelTitle(Lang.translate("控件与快捷操作")))
        info = TextView(context).apply {
            setTextColor(muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(2), dp(2), dp(2), dp(8))
            setShadowLayer(1f, 0f, 1f, Color.argb(200, 0, 0, 0))
        }
        leftPanel.addView(info)
        leftPanel.addView(sectionLabel("快捷操作"))
        leftPanel.addView(actionRow(Lang.translate("继续游戏")) {
            hideMenu()
            listener?.onResumeGame()
        })
        leftPanel.addView(actionRow(Lang.translate("编辑控件布局")) {
            hideMenu()
            listener?.onEditControls()
        })
        leftPanel.addView(actionRow(Lang.translate("重置控件布局")) {
            hideMenu()
            confirm(Lang.translate("重置控件布局"), Lang.translate("将恢复默认控件布局，已保存的自定义布局会被覆盖。")) {
                listener?.onResetControls()
            }
        })
        leftPanel.addView(actionRow(Lang.translate("游戏内聊天")) {
            hideMenu()
            listener?.onChat()
        })
        leftPanel.addView(actionRow(Lang.translate("快捷输入 / 命令")) {
            hideMenu()
            listener?.onCommandInput()
        })
        leftPanel.addView(actionRow(Lang.translate("截图")) {
            hideMenu()
            listener?.onScreenshot()
        })
        leftPanel.addView(actionRow(Lang.translate("查看运行日志")) {
            hideMenu()
            listener?.onOpenLog()
        })
        leftPanel.addView(actionRow(Lang.translate("返回启动器")) {
            hideMenu()
            confirm(Lang.translate("返回启动器"), Lang.translate("游戏会退出，未保存的世界进度可能丢失。确定返回吗？")) {
                listener?.onReturnLauncher()
            }
        })
        leftPanel.addView(actionRow(Lang.translate("强制退出")) {
            hideMenu()
            confirm(Lang.translate("退出游戏"), Lang.translate("确定退出当前游戏吗？未保存的世界进度可能丢失。")) {
                listener?.onExitGame()
            }
        })
        leftPanel.addView(sectionLabel("悬浮球"))
        leftPanel.addView(switchRow(Lang.translate("锁定悬浮球位置"), ballLocked) { checked ->
            ballLocked = checked
            prefs.edit().putBoolean("ball_locked", checked).apply()
        })
        leftPanel.addView(switchRow(Lang.translate("迷你悬浮球"), ballMini) { checked ->
            ballMini = checked
            prefs.edit().putBoolean("ball_mini", checked).apply()
            applyBallMode()
        })
        leftPanel.addView(optionSwitch("隐藏悬浮球", GameMenuOptions.HIDE_MENU_VIEW))
        leftPanel.addView(ballAlphaRow())
        leftPanel.addView(hint("锁定时悬浮球不可拖动；迷你化后仍可点击打开菜单。"))
    }

    private fun buildRightPanel() {
        rightPanel.addView(panelTitle(Lang.translate("游戏设置")))
        categoryNames.forEachIndexed { index, name ->
            val tab = ImageView(context).apply {
                setImageResource(categoryIcons[index])
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(6), dp(6), dp(6), dp(6))
                isClickable = true
                contentDescription = name
                setOnClickListener { selectTab(index) }
            }
            tabBar.addView(tab, LinearLayout.LayoutParams(0, dp(38), 1f))
            tabButtons.add(tab)
        }
        rightPanel.addView(tabBar, LinearLayout.LayoutParams(MP, WP))
        rightPanel.addView(content, LinearLayout.LayoutParams(MP, WP))
        selectTab(selectedTab)
    }

    private fun selectTab(index: Int) {
        selectedTab = index.coerceIn(0, categoryNames.lastIndex)
        prefs.edit().putInt("last_tab", selectedTab).apply()
        tabButtons.forEachIndexed { i, tab ->
            val active = i == selectedTab
            tab.imageTintList = android.content.res.ColorStateList.valueOf(if (active) accent else muted)
            tab.background = rounded(
                if (active) Color.argb(46, 255, 255, 255) else Color.TRANSPARENT,
                if (active) accent else Color.TRANSPARENT,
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
            0 -> buildFunctionTab()
            1 -> buildGestureTab()
            2 -> buildMouseTab()
            3 -> buildGamepadTab()
            4 -> buildGyroTab()
            5 -> buildDebugTab()
            6 -> buildLinkTab()
            else -> buildTerminalTab()
        }
    }

    private fun buildFunctionTab() {
        content.addView(sectionLabel(categoryNames[0]))
        content.addView(actionRow(Lang.translate("强制退出")) {
            hideMenu()
            confirm(Lang.translate("退出游戏"), Lang.translate("确定退出当前游戏吗？未保存的世界进度可能丢失。")) {
                listener?.onExitGame()
            }
        })
        performanceRow = actionRow("") {
            performanceOn = listener?.onTogglePerformance() ?: !performanceOn
            updatePerformanceRow()
        }
        content.addView(performanceRow)
        updatePerformanceRow()
        if (LinkFeature.enabled(context)) {
            content.addView(actionRow(Lang.translate("打开联机")) { selectTab(6) })
        }
        content.addView(actionRow(Lang.translate("快捷输入 / 命令")) {
            hideMenu()
            listener?.onCommandInput()
        })
        content.addView(switchRow(
            Lang.translate("软键盘调整画面"),
            LauncherPrefs.settingBool("LaunchSoftKeyAdjust", true)
        ) { putSetting("LaunchSoftKeyAdjust", it) })
        content.addView(switchRow(
            Lang.translate("全屏（忽略刘海）"),
            fullscreenState
        ) { putSetting("LaunchFullscreen", it) })
        content.addView(sliderRow(
            Lang.translate("菜单不透明度"), (menuBgAlpha * 100 + 127) / 255, 10, 80, "%"
        ) { percent ->
            menuBgAlpha = ((percent * 255 + 50) / 100).coerceIn(20, 200)
            prefs.edit().putInt("menu_alpha_v2", menuBgAlpha).commit()
            applyMenuAlpha()
        })
        content.addView(hint("背景透明度可调；文字已切换为高对比浅色配色。"))
        content.addView(optionSwitch("强制分辨率", GameMenuOptions.FORCE_RESOLUTION))
        if (GameMenuOptions.bool(context, GameMenuOptions.FORCE_RESOLUTION)) {
            content.addView(optionNumber("强制分辨率宽度", GameMenuOptions.FORCE_RESOLUTION_WIDTH, 1920, 320, 4096))
            content.addView(optionNumber("强制分辨率高度", GameMenuOptions.FORCE_RESOLUTION_HEIGHT, 1080, 240, 4096))
        }
        content.addView(optionSlider("窗口缩放", GameMenuOptions.WINDOW_SCALE, 100, 25, 200, "%"))
        content.addView(actionRow(Lang.translate("快捷输入文本管理")) {
            hideMenu()
            listener?.onQuickInputManage()
        })
        content.addView(actionRow(Lang.translate("发送按键")) {
            hideMenu()
            listener?.onSendKey()
        })
        content.addView(actionRow(Lang.translate("多人游戏服务器列表")) {
            hideMenu()
            listener?.onServerList()
        })
        content.addView(actionRow(Lang.translate("导入资源包 / 材质包")) {
            hideMenu()
            listener?.onImportResources()
        })
    }

    private fun buildGestureTab() {
        content.addView(sectionLabel(categoryNames[1]))
        touchRow = actionRow("") {
            touchVisible = listener?.onToggleTouchControls() ?: !touchVisible
            updateTouchRow()
        }
        content.addView(touchRow)
        updateTouchRow()
        content.addView(sliderRow(
            Lang.translate("视角灵敏度"),
            LauncherPrefs.settingInt("LaunchLookSensitivity", 100), 25, 300, "%"
        ) { value ->
            putSetting("LaunchLookSensitivity", value)
        })
        content.addView(sliderRow(
            Lang.translate("触控控件透明度"),
            LauncherPrefs.settingInt("LaunchTouchOpacity", 100), 30, 100, "%"
        ) { value ->
            putSetting("LaunchTouchOpacity", value)
        })
        content.addView(actionRow(Lang.translate("编辑控件布局")) {
            hideMenu()
            listener?.onEditControls()
        })
        content.addView(hint("短按与长按屏幕可代替左右键：建造模式短按右键、长按左键；战斗模式短按左键、长按右键。"))
        content.addView(actionRow(Lang.translate("切换手势模式")) {
            val next = if (GameMenuOptions.int(context, GameMenuOptions.GESTURE_MODE) ==
                GameMenuOptions.GESTURE_BUILD) GameMenuOptions.GESTURE_FIGHT else GameMenuOptions.GESTURE_BUILD
            GameMenuOptions.set(context, GameMenuOptions.GESTURE_MODE, next)
            notifySetting(GameMenuOptions.GESTURE_MODE)
            toast(Lang.translate(if (next == GameMenuOptions.GESTURE_BUILD) "当前手势模式：建造" else "当前手势模式：战斗"))
            rebuildContent()
        })
        content.addView(optionSwitch("禁用手势", GameMenuOptions.DISABLE_GESTURE))
        content.addView(optionChoice("手势模式", GameMenuOptions.GESTURE_MODE, listOf("建造", "战斗")))
        content.addView(optionSwitch("禁用左手触摸", GameMenuOptions.DISABLE_LEFT_TOUCH))
        content.addView(optionSwitch("滑动加速", GameMenuOptions.SLIDE_ACCELERATION))
        content.addView(optionSwitch("距离加速", GameMenuOptions.DISTANCE_ACCELERATION))
        content.addView(optionSwitch("同时视图控制", GameMenuOptions.SIMULTANEOUS_CONTROL))
        content.addView(optionSwitch("按住功能键转动视角", GameMenuOptions.HOLD_KEY_LOOK))
        content.addView(optionSwitch("隐藏全部控件", GameMenuOptions.HIDE_ALL_VIEWS))
        content.addView(sectionLabel("布局编辑"))
        content.addView(optionSwitch("自动贴合", GameMenuOptions.AUTO_FIT))
        content.addView(optionSlider("贴合距离", GameMenuOptions.AUTO_FIT_DIST, 0, 0, 40, "dp"))
        content.addView(optionSwitch("仅吸附相邻控件", GameMenuOptions.SNAP_ADJACENT_ONLY))
        content.addView(optionSwitch("显示控件边界", GameMenuOptions.SHOW_BOUNDARY))
        content.addView(optionSwitch("跨组编辑", GameMenuOptions.CROSS_GROUP_EDIT))
        content.addView(actionRow(Lang.translate("撤销布局编辑")) { listener?.onUndoEdit() })
        content.addView(actionRow(Lang.translate("重做布局编辑")) { listener?.onRedoEdit() })
    }

    private fun buildMouseTab() {
        content.addView(sectionLabel(categoryNames[2]))
        mouseRow = actionRow("") {
            mouseGrabbed = listener?.onToggleMouse() ?: !mouseGrabbed
            updateMouseRow()
        }
        content.addView(mouseRow)
        updateMouseRow()
        content.addView(sliderRow(
            Lang.translate("抓取模式灵敏度"),
            LauncherPrefs.settingInt("LaunchLookSensitivity", 100), 25, 300, "%"
        ) { value ->
            putSetting("LaunchLookSensitivity", value)
        })
        content.addView(sliderRow(
            Lang.translate("指针模式灵敏度"),
            LauncherPrefs.settingInt("LaunchCursorSensitivity", 100), 25, 300, "%"
        ) { value ->
            putSetting("LaunchCursorSensitivity", value)
        })
        content.addView(hint("指针模式用于点击菜单和按钮；抓取模式用于转动视角。"))
        content.addView(optionChoice("鼠标移动模式", GameMenuOptions.MOUSE_MOVE_MODE, listOf("点击", "滑动")))
        content.addView(optionSlider("指针偏移", GameMenuOptions.CURSOR_OFFSET, 0, -50, 50, "%"))
        content.addView(optionSlider("鼠标大小", GameMenuOptions.MOUSE_SIZE, 15, 5, 60, "px"))
        content.addView(optionSlider("鼠标偏移 X", GameMenuOptions.MOUSE_OFFSET_X, 0, -100, 100, "px"))
        content.addView(optionSlider("鼠标偏移 Y", GameMenuOptions.MOUSE_OFFSET_Y, 0, -100, 100, "px"))
        content.addView(optionSwitch("物理鼠标模式", GameMenuOptions.PHYSICAL_MOUSE))
        content.addView(optionChoice("抓取指针热键", GameMenuOptions.CAPTURE_POINTER_KEY, keyNames, keyValues))
        content.addView(optionChoice("抓取指针修饰键", GameMenuOptions.CAPTURE_POINTER_MODIFIER, modifierNames))
        content.addView(optionChoice("输入法切换热键", GameMenuOptions.IME_TOGGLE_KEY, keyNames, keyValues))
        content.addView(optionChoice("输入法切换修饰键", GameMenuOptions.IME_TOGGLE_MODIFIER, modifierNames))
    }

    private fun buildGamepadTab() {
        content.addView(sectionLabel(categoryNames[3]))
        gamepadRow = actionRow("") {
            if (!gamepadConnected) {
                info.text = Lang.translate("未检测到手柄，请连接蓝牙或 USB 手柄")
                return@actionRow
            }
            gamepadEnabled = listener?.onToggleGamepad() ?: !gamepadEnabled
            updateGamepadRow()
        }
        content.addView(gamepadRow)
        updateGamepadRow()
        content.addView(sliderRow(
            Lang.translate("手柄灵敏度"),
            LauncherPrefs.settingInt("LaunchGamepadSensitivity", 100), 25, 300, "%"
        ) { value ->
            putSetting("LaunchGamepadSensitivity", value)
        })
        content.addView(sliderRow(
            Lang.translate("摇杆死区"),
            LauncherPrefs.settingInt("LaunchGamepadDeadzone", 18), 0, 100, "%"
        ) { value ->
            putSetting("LaunchGamepadDeadzone", value)
        })
        content.addView(optionChoice("手柄输入模式", GameMenuOptions.GAMEPAD_INPUT_MODE, listOf("自动", "鼠标", "键盘")))
        content.addView(actionRow(Lang.translate("手柄按键绑定")) {
            hideMenu()
            listener?.onGamepadBinding()
        })
        content.addView(actionRow(Lang.translate("重置手柄映射")) {
            hideMenu()
            listener?.onGamepadResetMapper()
        })
    }

    private fun buildGyroTab() {
        content.addView(sectionLabel(categoryNames[4]))
        content.addView(switchRow(
            Lang.translate("启用陀螺仪"),
            LauncherPrefs.settingBool("LaunchGyroEnabled", false)
        ) { putSetting("LaunchGyroEnabled", it) })
        content.addView(switchRow(
            Lang.translate("反转 X 轴"),
            LauncherPrefs.settingBool("LaunchGyroInvertX", false)
        ) { putSetting("LaunchGyroInvertX", it) })
        content.addView(switchRow(
            Lang.translate("反转 Y 轴"),
            LauncherPrefs.settingBool("LaunchGyroInvertY", false)
        ) { putSetting("LaunchGyroInvertY", it) })
        content.addView(sliderRow(
            Lang.translate("X 轴灵敏度"),
            LauncherPrefs.settingInt("LaunchGyroSensitivityX", 100), 0, 300, "%"
        ) { value ->
            putSetting("LaunchGyroSensitivityX", value)
        })
        content.addView(sliderRow(
            Lang.translate("Y 轴灵敏度"),
            LauncherPrefs.settingInt("LaunchGyroSensitivityY", 100), 0, 300, "%"
        ) { value ->
            putSetting("LaunchGyroSensitivityY", value)
        })
        content.addView(hint("设备无陀螺仪传感器时开关会自动保持关闭。"))
    }

    private fun buildDebugTab() {
        content.addView(sectionLabel(categoryNames[5]))
        content.addView(switchRow(Lang.translate("锁定悬浮球位置"), ballLocked) { checked ->
            ballLocked = checked
            prefs.edit().putBoolean("ball_locked", checked).apply()
        })
        content.addView(switchRow(Lang.translate("迷你悬浮球"), ballMini) { checked ->
            ballMini = checked
            prefs.edit().putBoolean("ball_mini", checked).apply()
            applyBallMode()
        })
        content.addView(optionSwitch("隐藏悬浮球", GameMenuOptions.HIDE_MENU_VIEW))
        content.addView(ballAlphaRow())
        content.addView(switchRow(
            Lang.translate("性能信息（FPS / 内存）"),
            LauncherPrefs.settingBool("LaunchShowPerformance", false)
        ) { checked ->
            putSetting("LaunchShowPerformance", checked)
            if (checked != performanceOn) performanceOn = listener?.onTogglePerformance() ?: checked
            updatePerformanceRow()
        })
        content.addView(switchRow(
            Lang.translate("最高刷新率"),
            LauncherPrefs.settingBool("LaunchMaxRefreshRate", true)
        ) { putSetting("LaunchMaxRefreshRate", it) })
        content.addView(actionRow(if (crashAvailable) "查看崩溃日志" else "查看运行日志") {
            hideMenu()
            listener?.onOpenLog()
        }.also { logRow = it })
        content.addView(actionRow(Lang.translate("复制设备信息")) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("TCraft", info.text))
            toast(Lang.translate("已复制"))
        })
        content.addView(optionSwitch("显示游戏日志", GameMenuOptions.SHOW_LOG))
        content.addView(optionSwitch("自动显示游戏日志", GameMenuOptions.AUTO_SHOW_LOG))
        content.addView(optionSwitch("显示启动进度", GameMenuOptions.SHOW_LAUNCH_PROGRESS))
        content.addView(optionSwitch("持续性能模式", GameMenuOptions.PERFORMANCE_MODE))
        content.addView(actionRow(Lang.translate("日志窗口")) {
            hideMenu()
            listener?.onLogWindow()
        })
    }

    // Multiplayer requires the launcher-side feature gate.
    private fun buildLinkTab() {
        content.addView(sectionLabel(categoryNames[6]))
        if (!LinkFeature.enabled(context)) {
            content.addView(plainRow("联机功能尚未启用"))
            content.addView(hint("请先退出游戏，回到启动器 APP 的「联机」页同意安全协议并启用该功能，再重新进入游戏；之后才能在此创建或加入联机房间。"))
            return
        }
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
                    content.addView(actionRow(if (isHost) "复制联机码" else "复制服务器地址") {
                        copyLinkCode(code, if (isHost) "联机码" else "服务器地址")
                    })
                }
                content.addView(actionRow(if (isHost) "关闭房间" else "离开房间") {
                    hideMenu()
                    listener?.onLeaveRoom()
                })
            }
            link.connecting -> {
                content.addView(plainRow(link.status.ifBlank { Lang.translate("正在建立联机") }))
                content.addView(actionRow("取消") {
                    hideMenu()
                    listener?.onLeaveRoom()
                })
            }
            else -> {
                content.addView(actionRow("创建房间") {
                    val started = listener?.onHostRoom() ?: false
                    if (!started) {
                        hideMenu()
                        toast(TerracottaController.lastError ?: Lang.translate("联机未初始化，请重试"))
                    } else {
                        hideMenu()
                    }
                })
                content.addView(hint(Lang.translate("房主需先在单人游戏中「对局域网开放」。")))
                content.addView(actionRow("加入房间") { showJoinRoomDialog() })
            }
        }
        content.addView(hint(Lang.translate("首次使用需允许 VPN 权限；联机期间请保持系统通知常驻。")))
    }

    private fun buildTerminalTab() {
        content.addView(sectionLabel(categoryNames[7]))
        content.addView(actionRow(Lang.translate("查看运行日志")) {
            hideMenu()
            listener?.onOpenLog()
        })
        content.addView(sectionLabel("屏幕旋转"))
        val labels = listOf("跟随重力感应", "锁定横屏", "锁定反向横屏")
        labels.forEachIndexed { mode, label ->
            content.addView(actionRow(Lang.translate(label) + if (rotationMode == mode) "  ✓" else "") {
                rotationMode = mode
                prefs.edit().putInt("rotation_mode", mode).apply()
                listener?.onRotate(mode)
                rebuildContent()
            })
        }
        content.addView(actionRow(Lang.translate("复制设备信息")) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("TCraft", info.text))
            toast(Lang.translate("已复制"))
        })
    }

    private fun panelTitle(text: String): TextView = TextView(context).apply {
        this.text = text
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setShadowLayer(1f, 0f, 1f, Color.argb(200, 0, 0, 0))
        setPadding(0, 0, 0, dp(10))
    }

    private fun sectionLabel(text: String): TextView = TextView(context).apply {
        this.text = Lang.translate(text)
        setTextColor(accent)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(2), dp(6), 0, dp(4))
        setShadowLayer(1f, 0f, 1f, Color.argb(200, 0, 0, 0))
    }

    private fun hint(text: String): TextView = TextView(context).apply {
        this.text = Lang.translate(text)
        setTextColor(muted)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        setPadding(dp(2), dp(6), dp(2), dp(2))
        setShadowLayer(1f, 0f, 1f, Color.argb(200, 0, 0, 0))
    }

    private fun plainRow(text: String): TextView = TextView(context).apply {
        this.text = Lang.translate(text)
        setTextColor(muted)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(dp(12), dp(4), dp(12), dp(4))
        setShadowLayer(1f, 0f, 1f, Color.argb(200, 0, 0, 0))
    }

    private fun card(): GradientDrawable = rounded(
        Color.argb(cardAlpha, 255, 255, 255), strokeColor, 10
    )

    private fun actionRow(label: String, action: () -> Unit): TextView = TextView(context).apply {
        text = Lang.translate(label)
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), 0, dp(12), 0)
        isClickable = true
        background = card()
        setShadowLayer(1f, 0f, 1f, Color.argb(200, 0, 0, 0))
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(MP, dp(40)).apply { bottomMargin = dp(5) }
    }

    private fun switchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = card()
            setPadding(dp(12), 0, dp(8), 0)
            val text = TextView(context).apply {
                this.text = Lang.translate(label)
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setShadowLayer(1f, 0f, 1f, Color.argb(200, 0, 0, 0))
            }
            val sw = Switch(context).apply {
                isChecked = checked
                setOnCheckedChangeListener { _, value -> onChange(value) }
            }
            addView(text, LinearLayout.LayoutParams(0, WP, 1f))
            addView(sw, LinearLayout.LayoutParams(WP, WP))
            layoutParams = LinearLayout.LayoutParams(MP, dp(42)).apply { bottomMargin = dp(5) }
        }

    private fun sliderRow(
        label: String,
        value: Int,
        minValue: Int,
        maxValue: Int,
        unit: String,
        onChange: (Int) -> Unit
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = card()
        setPadding(dp(12), dp(6), dp(12), dp(4))
        val head = TextView(context).apply {
            text = Lang.translate(label) + "  " + value + unit
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setShadowLayer(1f, 0f, 1f, Color.argb(200, 0, 0, 0))
        }
        val seek = SeekBar(context).apply {
            max = maxValue - minValue
            progress = (value - minValue).coerceIn(0, max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val actual = minValue + progress
                    head.text = Lang.translate(label) + "  " + actual + unit
                    if (fromUser) onChange(actual)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar?) = Unit
            })
        }
        addView(head)
        addView(seek, LinearLayout.LayoutParams(MP, WP))
        layoutParams = LinearLayout.LayoutParams(MP, WP).apply { bottomMargin = dp(5) }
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
        background = card()
        setOnClickListener { copyLinkCode(code, "联机码") }
        contentDescription = Lang.translate("点击复制联机码")
    }

    private fun optionSwitch(label: String, key: String): LinearLayout =
        switchRow(Lang.translate(label), GameMenuOptions.bool(context, key, GameMenuOptions.defaults(key) as? Boolean ?: false)) {
            GameMenuOptions.set(context, key, it)
            notifySetting(key)
            rebuildContent()
        }

    private fun optionSlider(
        label: String, key: String, fallback: Int, minValue: Int, maxValue: Int, unit: String
    ): LinearLayout = sliderRow(
        Lang.translate(label),
        GameMenuOptions.int(context, key, fallback), minValue, maxValue, unit
    ) {
        GameMenuOptions.set(context, key, it)
        notifySetting(key)
    }

    private fun optionChoice(
        label: String, key: String, names: List<String>, values: List<Int>? = null,
        onChange: ((Int) -> Unit)? = null
    ): TextView {
        val stored = GameMenuOptions.int(context, key, 0)
        val current = (values?.indexOf(stored) ?: stored).coerceIn(0, names.lastIndex)
        return actionRow(Lang.translate(label) + "：" + Lang.translate(names[current])) {
            TclGameDialog.show(
                context,
                title = Lang.translate(label),
                items = names.map(Lang::translate),
                onItem = { which ->
                    GameMenuOptions.set(context, key, values?.getOrElse(which) { which } ?: which)
                    notifySetting(key)
                    onChange?.invoke(which)
                    rebuildContent()
                },
                negative = Lang.translate("取消") to {}
            )?.let { trackDialog(it) }
        }
    }

    private fun optionNumber(label: String, key: String, fallback: Int, min: Int, max: Int): TextView {
        val value = GameMenuOptions.int(context, key, fallback)
        return actionRow(Lang.translate(label) + "：" + value) {
            val input = EditText(context).apply {
                setText(value.toString())
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
            }
            TclGameDialog.show(
                context,
                title = Lang.translate(label),
                content = input,
                positive = Lang.translate("确定") to {
                    val parsed = input.text.toString().toIntOrNull()?.coerceIn(min, max)
                    if (parsed != null) {
                        GameMenuOptions.set(context, key, parsed)
                        notifySetting(key)
                        rebuildContent()
                    }
                },
                negative = Lang.translate("取消") to {}
            )?.let { trackDialog(it) }
        }
    }

    // commit() must be synchronous; :game can die at any time.
    private fun putSetting(key: String, value: Any) {
        LauncherPrefs.setSetting(key, value, sync = true)
        notifySetting(key)
    }

    private fun notifySetting(key: String) {
        listener?.onOverlaySettingChanged(key)
    }

    private fun confirm(title: String, message: String, onConfirm: () -> Unit) {
        TclGameDialog.show(
            context,
            title = title,
            message = message,
            positive = Lang.translate("确定") to { onConfirm() },
            negative = Lang.translate("取消") to {}
        )?.let { trackDialog(it) }
    }

    private fun toast(text: String) {
        android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun copyLinkCode(code: String, label: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("TCraft-Link", code))
        toast(Lang.translate("已复制") + " " + Lang.translate(label))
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
            addView(input, ViewGroup.LayoutParams(MP, WP))
        }
        val dialog = TclGameDialog.show(
            context,
            title = Lang.translate("加入房间"),
            content = wrap,
            positive = Lang.translate("加入") to {
                val ok = listener?.onJoinRoom(input.text.toString().trim()) ?: false
                if (ok) hideMenu() else {
                    toast(TerracottaController.lastError ?: Lang.translate("联机码无效或格式不受支持"))
                }
            },
            negative = Lang.translate("取消") to {}
        )
        dialog?.let { trackDialog(it); it.showKeyboard(input) }
    }

    private fun applyMenuAlpha() {
        val fill = Color.argb(menuBgAlpha, 20, 22, 28)
        leftPanel.background = rounded(fill, strokeColor, 8)
        rightPanel.background = rounded(fill, strokeColor, 8)
        ball.background = circle(fill, Color.argb(170, 255, 255, 255), 2)
    }

    // The orb artwork is a square logo; keep it inside the circle's inscribed
    // square and clip the whole view to the circle so nothing can spill out.
    private fun applyBallIconBounds(size: Int) {
        val pad = (size * 0.19f).toInt().coerceAtLeast(dp(4))
        ball.setPadding(pad, pad, pad, pad)
        ball.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setOval(0, 0, view.width, view.height)
            }
        }
        ball.clipToOutline = true
    }

    private fun applyBallMode() {
        val size = if (ballMini) dp(32) else ballSize
        val params = ball.layoutParams
        if (params.width != size) {
            params.width = size
            params.height = size
            ball.layoutParams = params
        }
        applyBallIconBounds(size)
        ball.alpha = orbAlpha()
    }

    // ZL2's menu-ball opacity, applied to the whole ball. Mini mode keeps the
    // slightly lower alpha it always had relative to the configured value.
    private fun orbAlpha(): Float =
        if (ballMini) (ballAlpha * 0.77f).coerceAtLeast(0.2f) else ballAlpha

    private fun ballAlphaRow(): LinearLayout = sliderRow(
        "悬浮球透明度", (ballAlpha * 100).toInt(), 20, 100, "%"
    ) { percent ->
        ballAlpha = percent / 100f
        prefs.edit().putInt("ball_alpha", percent).commit()
        ball.alpha = if (menuOpen) 0.95f else orbAlpha()
    }

    fun applyBallVisibility() {
        ball.visibility = if (GameMenuOptions.bool(context, GameMenuOptions.HIDE_MENU_VIEW)) {
            View.INVISIBLE
        } else {
            View.VISIBLE
        }
    }

    fun isBallHidden(): Boolean = ball.visibility != View.VISIBLE

    fun restoreBall() {
        GameMenuOptions.set(context, GameMenuOptions.HIDE_MENU_VIEW, false)
        applyBallVisibility()
        leftPanel.removeAllViews()
        buildLeftPanel()
        rebuildContent()
    }

    fun setFullscreen(value: Boolean) {
        fullscreenState = value
        if (selectedTab == 0) rebuildContent()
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
        drawerDragging = false
        drawerVerticalLocked = false
        leftScroll.animate().cancel()
        rightScroll.animate().cancel()
        val dual = width >= dp(600)
        leftScroll.visibility = if (dual) View.VISIBLE else View.INVISIBLE
        rightScroll.visibility = View.VISIBLE
        if (dual) {
            leftScroll.translationX = -drawerWidthPx.toFloat()
            leftScroll.animate().translationX(0f).setDuration(220)
                .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        }
        rightScroll.translationX = drawerWidthPx.toFloat()
        rightScroll.animate().translationX(0f).setDuration(220)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        scrim.visibility = View.VISIBLE
        ball.rotation = 45f
        ball.alpha = 0.95f
        listener?.onMenuVisibility(true)
        rebuildContent()
    }

    fun hideMenu() {
        if (!menuOpen) return
        menuOpen = false
        drawerDragging = false
        drawerVerticalLocked = false
        leftScroll.animate().cancel()
        rightScroll.animate().cancel()
        leftScroll.animate().translationX(-drawerWidthPx.toFloat()).setDuration(200)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .withEndAction { leftScroll.visibility = View.INVISIBLE }.start()
        rightScroll.animate().translationX(drawerWidthPx.toFloat()).setDuration(200)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .withEndAction { rightScroll.visibility = View.INVISIBLE }.start()
        scrim.visibility = View.GONE
        ball.rotation = 0f
        ball.alpha = orbAlpha()
        listener?.onMenuVisibility(false)
    }

    private fun handleDrawerDrag(event: MotionEvent, right: Boolean): Boolean {
        if (!menuOpen) return false
        val view = if (right) rightScroll else leftScroll
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                drawerDragStartX = event.x
                drawerDragStartY = event.y
                drawerDragOriginX = event.x
                drawerDragBaseX = view.translationX
                drawerDragging = false
                drawerVerticalLocked = false
                // Consume DOWN or MOVE/UP are lost.
                view.onTouchEvent(event)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - drawerDragStartX
                val dy = event.y - drawerDragStartY
                if (!drawerDragging) {
                    if (abs(dy) > dp(8).toFloat() && abs(dy) > abs(dx)) {
                        drawerVerticalLocked = true
                    }
                    val closingDir = if (right) dx > 0 else dx < 0
                    // Only intercept clear horizontal close-direction drags to avoid jitter while scrolling vertically.
                    if (!drawerVerticalLocked && closingDir &&
                        abs(dx) > dp(22).toFloat() && abs(dx) > abs(dy) * 1.8f
                    ) {
                        drawerDragging = true
                        drawerDragOriginX = event.x
                        view.animate().cancel()
                        val cancel = MotionEvent.obtain(event)
                        cancel.action = MotionEvent.ACTION_CANCEL
                        view.onTouchEvent(cancel)
                        cancel.recycle()
                    }
                }
                if (drawerDragging) {
                    val delta = event.x - drawerDragOriginX
                    view.translationX = if (right) {
                        (drawerDragBaseX + delta).coerceIn(0f, drawerWidthPx.toFloat())
                    } else {
                        (drawerDragBaseX + delta).coerceIn(-drawerWidthPx.toFloat(), 0f)
                    }
                    return true
                }
                return view.onTouchEvent(event)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!drawerDragging) {
                    drawerVerticalLocked = false
                    return view.onTouchEvent(event)
                }
                drawerDragging = false
                drawerVerticalLocked = false
                val shouldClose = if (right) {
                    view.translationX > drawerWidthPx * 0.4f
                } else {
                    view.translationX < -drawerWidthPx * 0.4f
                }
                if (shouldClose) hideMenu()
                else view.animate().translationX(0f).setDuration(160)
                    .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
                return true
            }
        }
        return false
    }

    fun isMenuOpen(): Boolean = menuOpen

    private fun trackDialog(dialog: TclGameDialog): TclGameDialog {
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
                downTime = event.eventTime
                dragging = false
                ball.background = circle(Color.argb(110, 20, 22, 28), Color.argb(150, 255, 255, 255), 2)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!dragging && !ballLocked && (abs(dx) > touchSlop || abs(dy) > touchSlop)) dragging = true
                if (dragging) {
                    ballX = (startBallX + dx).coerceIn(0f, (width - view.width).toFloat())
                    ballY = (startBallY + dy).coerceIn(0f, (height - view.height).toFloat())
                    view.x = ballX
                    view.y = ballY
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    // Ratios keep the ball on screen after rotation.
                    prefs.edit()
                        .putFloat("ball_rx", if (width > 0) ballX / width else 0.8f)
                        .putFloat("ball_ry", if (height > 0) ballY / height else 0.28f)
                        .apply()
                } else if (event.eventTime - downTime <= longPressTimeout) {
                    if (menuOpen) hideMenu() else showMenu()
                }
                ball.background = circle(Color.argb(menuBgAlpha, 20, 22, 28), Color.argb(170, 255, 255, 255), 2)
                dragging = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                ball.background = circle(Color.argb(menuBgAlpha, 20, 22, 28), Color.argb(170, 255, 255, 255), 2)
                dragging = false
                return true
            }
        }
        return false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (ballX < 0f) {
            val rx = prefs.getFloat("ball_rx", -1f)
            val ry = prefs.getFloat("ball_ry", -1f)
            if (rx >= 0f && ry >= 0f) {
                ballX = rx * w
                ballY = ry * h
            } else {
                ballX = prefs.getFloat("ball_x", w - ballSize - dp(12).toFloat())
                ballY = prefs.getFloat("ball_y", h * 0.28f)
                prefs.edit()
                    .putFloat("ball_rx", if (w > 0) ballX / w else 0.8f)
                    .putFloat("ball_ry", if (h > 0) ballY / h else 0.28f)
                    .apply()
            }
        }
        // Size callbacks can arrive before layout.
        val bw = if (ball.width > 0) ball.width else if (ballMini) dp(32) else ballSize
        val bh = if (ball.height > 0) ball.height else bw
        ballX = ballX.coerceIn(0f, (w - bw).toFloat())
        ballY = ballY.coerceIn(0f, (h - bh).toFloat())
        ball.x = ballX
        ball.y = ballY
        drawerWidthPx = min(dp(300), (w - dp(64)) / 2).coerceAtLeast(dp(160))
        listOf(leftScroll, rightScroll).forEach { scroll ->
            val params = scroll.layoutParams as LayoutParams
            if (params.width != drawerWidthPx || params.topMargin != dp(15)) {
                params.width = drawerWidthPx
                params.topMargin = dp(15)
                params.bottomMargin = dp(15)
                scroll.layoutParams = params
            }
        }
        if (!menuOpen) {
            leftScroll.translationX = -drawerWidthPx.toFloat()
            rightScroll.translationX = drawerWidthPx.toFloat()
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
