package top.tcraft.launcher

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.core.view.WindowCompat
import android.widget.FrameLayout
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tungsten.fclauncher.bridge.FCLBridge
import com.tungsten.fclauncher.keycodes.AndroidKeycodeMap
import com.tungsten.fclauncher.keycodes.FCLKeycodes
import org.lwjgl.glfw.CallbackBridge
import top.tcraft.launcher.model.Instance
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

class GameActivity : Activity(), SurfaceHolder.Callback, GameControlView.Listener {
    private lateinit var surfaceView: SurfaceView
    private lateinit var controlView: GameControlView
    private lateinit var launchOverlay: GameLaunchOverlay
    private lateinit var root: FrameLayout
    private lateinit var menuView: GameMenuView
    private lateinit var gamepad: GamepadHandler
    private var editBar: View? = null
    private var performanceView: TextView? = null
    private var performanceVisible = false
    private var mouseGrabbed = false
    private var gamepadWanted = true
    private var lookSensitivity = 1f
    private val overlayHandler = Handler(Looper.getMainLooper())
    private val screenshotThread = HandlerThread("tcraft-screenshot").apply { start() }
    private val screenshotHandler = Handler(screenshotThread.looper)
    private val performanceTick = object : Runnable {
        override fun run() {
            if (!performanceVisible) return
            Thread {
                val fps = runCatching { FCLBridge.getFps() }.getOrDefault(0)
                val memory = runCatching {
                    val manager = getSystemService(ActivityManager::class.java)
                    val info = ActivityManager.MemoryInfo()
                    manager.getMemoryInfo(info)
                    val used = (info.totalMem - info.availMem) / 1024L / 1024L
                    val total = info.totalMem / 1024L / 1024L
                    "$used / $total MB"
                }.getOrDefault("未知")
                overlayHandler.post {
                    performanceView?.text = "FPS $fps  |  $memory"
                }
                overlayHandler.postDelayed(this, 1000L)
            }.apply { isDaemon = true; name = "tcraft-perf" }
        }
    }
    private val launchStageTick1 = Runnable {
        if (launchOverlay.visibility == View.VISIBLE) {
            launchOverlay.setStage(Lang.translate("游戏仍在启动，请稍候…"))
        }
    }
    private val launchStageTick2 = Runnable {
        if (launchOverlay.visibility == View.VISIBLE) {
            launchOverlay.setStage(Lang.translate("启动时间较长，仍在加载游戏核心…"))
        }
    }
    private val launchStageTick3 = Runnable {
        if (launchOverlay.visibility == View.VISIBLE) {
            menuView.visibility = View.VISIBLE
            menuView.setGameInfo(instance.version, RendererPolicy.label(spec.renderer))
            menuView.setGamepadConnected(gamepad.hasGamepad(this@GameActivity))
            launchOverlay.setStage(Lang.translate("启动时间较长，可点右下角按钮查看日志或退出"))
        }
    }
    private var started = false
    private var lastBack = 0L
    private lateinit var spec: NativeGameLauncher.Spec
    private lateinit var instance: Instance
    private var fullscreen = true
    private var launchVisibility = 5
    private var errorDialog: AlertDialog? = null
    private val dialogs = mutableListOf<AlertDialog>()
    private val killRunnable = Runnable {
        android.os.Process.killProcess(android.os.Process.myPid())
    }

    private val menuListener = object : GameMenuView.Listener {
        override fun onResumeGame() {
            controlView.inputEnabled = true
        }

        override fun onEditControls() {
            enterControlEdit()
        }

        override fun onChat() {
            this@GameActivity.onChat()
        }

        override fun onScreenshot() {
            takeScreenshot()
        }

        override fun onTogglePerformance(): Boolean {
            setPerformanceVisible(!performanceVisible)
            return performanceVisible
        }

        override fun onToggleMouse(): Boolean {
            mouseGrabbed = !CallbackBridge.isGrabbing()
            CallbackBridge.nativeSetGrabbing(mouseGrabbed)
            menuView.setMouseGrabbed(mouseGrabbed)
            return mouseGrabbed
        }

        override fun onToggleGamepad(): Boolean {
            gamepadWanted = !gamepadWanted
            gamepad.enabled = gamepadWanted && !menuView.isMenuOpen()
            return gamepadWanted
        }

        override fun onToggleTouchControls(): Boolean {
            controlView.controlsVisible = !controlView.controlsVisible
            return controlView.controlsVisible
        }

        override fun onRotate(mode: Int) {
            requestedOrientation = when (mode) {
                1 -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                2 -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        }

        override fun onOpenLog() {
            showRuntimeLog()
        }

        override fun onReturnLauncher() {
            returnToLauncher()
        }

        override fun onExitGame() {
            finishGame()
        }

        override fun onMenuVisibility(open: Boolean) {
            if (open && ::controlView.isInitialized) controlView.releaseAll()
            if (::gamepad.isInitialized) gamepad.enabled = gamepadWanted && !open
            if (::controlView.isInitialized) controlView.inputEnabled = !open
            if (open && ::gamepad.isInitialized) {
                gamepad.refreshSettings()
                menuView.setGamepadConnected(gamepad.hasGamepad(this@GameActivity))
                menuView.setTouchControlsVisible(controlView.controlsVisible)
                menuView.setCrashAvailable(GameErrorReporter.latestReport(this@GameActivity, instance) != null)
            }
        }

        override fun onHostRoom(): Boolean {
            val playerName = AccountStore.current?.name ?: "TCraftPlayer"
            val controller = top.tcraft.launcher.terracotta.TerracottaController
            if (!controller.initialized) return false
            controller.beginHost(this@GameActivity, playerName)
            return true
        }

        override fun onJoinRoom(code: String): Boolean {
            val playerName = AccountStore.current?.name ?: "TCraftPlayer"
            return top.tcraft.launcher.terracotta.TerracottaController.beginGuest(this@GameActivity, code, playerName)
        }

        override fun onLeaveRoom() {
            top.tcraft.launcher.terracotta.TerracottaController.stop(this@GameActivity)
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == top.tcraft.launcher.terracotta.TerracottaController.REQUEST_VPN) {
            top.tcraft.launcher.terracotta.TerracottaController.onVpnResult(resultCode == RESULT_OK)
        }
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LauncherPrefs.init(this)
        Lang.reloadFromPrefs()
        AccountStore.init(this)
        lookSensitivity = (LauncherPrefs.settingInt("LaunchLookSensitivity", 100).coerceIn(25, 300)) / 100f
        InstanceConfig.init(this)
        HistoryStore.init(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        val payload = intent.getStringExtra(EXTRA_LAUNCH_FILE)
            ?.let { LaunchPayload.read(this, it) }
        if (payload != null) {
            instance = payload.instance
            spec = payload.spec
            fullscreen = payload.fullscreen
            launchVisibility = payload.visibility
        } else {
            instance = Instance(
                name = intent.getStringExtra(EXTRA_NAME).orEmpty(),
                version = intent.getStringExtra(EXTRA_VERSION).orEmpty(),
                loader = intent.getStringExtra(EXTRA_LOADER).orEmpty(),
                icon = intent.getIntExtra(EXTRA_ICON, 0),
                lastPlayed = "",
                gameDir = intent.getStringExtra(EXTRA_GAME_DIR).orEmpty()
            )
            launchVisibility = intent.getIntExtra(EXTRA_VISIBILITY, LauncherPrefs.settingInt("LaunchVisibility", 5))
            fullscreen = if (intent.hasExtra(EXTRA_FULLSCREEN)) {
                intent.getBooleanExtra(EXTRA_FULLSCREEN, true)
            } else {
                InstanceConfig.fullscreen(instance.name)
            }
            spec = NativeGameLauncher.Spec(
                javaPath = intent.getStringExtra(EXTRA_JAVA).orEmpty(),
                gameRoot = intent.getStringExtra(EXTRA_GAME_ROOT).orEmpty(),
                dataRoot = intent.getStringExtra(EXTRA_DATA_ROOT).orEmpty()
                    .ifBlank { intent.getStringExtra(EXTRA_GAME_ROOT).orEmpty() },
                version = instance.version,
                jvmArgs = intent.getStringArrayListExtra(EXTRA_JVM_ARGS) ?: arrayListOf(),
                gameArgs = intent.getStringArrayListExtra(EXTRA_GAME_ARGS) ?: arrayListOf(),
                logPath = intent.getStringExtra(EXTRA_LOG).orEmpty(),
                width = intent.getIntExtra(EXTRA_WIDTH, 1280),
                height = intent.getIntExtra(EXTRA_HEIGHT, 720),
                renderer = intent.getIntExtra(EXTRA_RENDERER, 0),
                javaMajor = intent.getIntExtra(EXTRA_JAVA_MAJOR, 21)
            )
        }
        val custom = InstanceConfig.customInfo(instance.name)
            .ifBlank { LauncherPrefs.settingString("LaunchCustomInfo", "TCL").trim() }
        val gameTitle = InstanceConfig.windowTitle(instance.name)
            .ifBlank { LauncherPrefs.settingString("LaunchWindowTitle").trim() }
        val taskTitle = listOf(gameTitle, custom).filter { it.isNotBlank() }.joinToString(" · ")
            .ifBlank { "Minecraft" }
        setTitle(taskTitle)
        setTaskDescription(ActivityManager.TaskDescription(taskTitle))
        if (instance.name.isBlank() || spec.javaPath.isBlank()) {
            setContentView(TextView(this).apply {
                text = Lang.translate("启动参数丢失，请返回启动器重试")
                setTextColor(android.graphics.Color.WHITE)
                textSize = 18f
                gravity = Gravity.CENTER
            })
            GameRunState.clear(this)
            finish()
            return
        }
        GameRunState.mark(this, instance.name)

        root = FrameLayout(this)
        surfaceView = SurfaceView(this)
        surfaceView.holder.setFormat(android.graphics.PixelFormat.RGBA_8888)
        surfaceView.holder.addCallback(this)
        controlView = GameControlView(this).apply {
            listener = this@GameActivity
            setBackgroundColor(Color.TRANSPARENT)
            bind(instance.name)
            alpha = (LauncherPrefs.settingInt("LaunchTouchOpacity", 100).coerceIn(30, 100)) / 100f
        }
        menuView = GameMenuView(this).apply {
            listener = menuListener
            visibility = View.INVISIBLE
        }
        gamepad = GamepadHandler()
        launchOverlay = GameLaunchOverlay(this).apply {
            bind(instance.name)
            onCancel = { finishGame() }
        }
        root.addView(surfaceView, FrameLayout.LayoutParams(-1, -1))
        root.addView(controlView, FrameLayout.LayoutParams(-1, -1))
        root.addView(launchOverlay, FrameLayout.LayoutParams(-1, -1))
        root.addView(menuView, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        launchOverlay.showPanel()
        menuView.setGamepadConnected(gamepad.hasGamepad(this))
        menuView.setTouchControlsVisible(controlView.controlsVisible)
        menuView.setCrashAvailable(GameErrorReporter.latestReport(this, instance) != null)
        applyFullscreen()
        if (fullscreen) hideSystemBars()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (started) {
            NativeGameLauncher.attachSurface(holder.surface)
            return
        }
        launchOverlay.setStage(Lang.translate("正在加载游戏核心"), 0.08f)
        try {
            NativeGameLauncher.start(
                this,
                holder.surface,
                spec,
                onExit = { code ->
                    GameLauncher.nativeExited(this, instance, code)
                    GameRunState.clear(this)
                    if (code == 0) {
                        launchOverlay.hideNow()
                        showToast("游戏已退出")
                        reopenLauncherIfNeeded()
                        exitProcessSoon()
                    } else {
                        launchOverlay.markFailure(Lang.translate("游戏进程异常退出"))
                        showGameError(
                            buildFailure(
                                stage = "游戏进程",
                                exitCode = code
                            )
                        )
                    }
                },
                onError = { message ->
                    GameLauncher.nativeExited(this, instance, -1)
                    GameRunState.clear(this)
                    launchOverlay.markFailure(Lang.translate("原生启动失败"))
                    showGameError(
                        buildFailure(
                            stage = "原生启动",
                            exitCode = -1,
                            throwable = IllegalStateException(message)
                        )
                    )
                },
                onReady = {
                    launchOverlay.finish()
                    menuView.visibility = View.VISIBLE
                    menuView.setGameInfo(instance.version, RendererPolicy.label(spec.renderer))
                    menuView.setMouseGrabbed(CallbackBridge.isGrabbing())
                    menuView.setGamepadConnected(gamepad.hasGamepad(this))
                }
            )
            started = true
        } catch (t: Throwable) {
            started = false
            GameLauncher.nativeExited(this, instance, -1)
            GameRunState.clear(this)
            launchOverlay.markFailure(Lang.translate("打开游戏画面失败"))
            showGameError(
                buildFailure(
                    stage = "打开游戏画面",
                    exitCode = -1,
                    throwable = t
                )
            )
            return
        }
        surfaceView.postDelayed(launchStageTick1, 8000)
        surfaceView.postDelayed(launchStageTick2, 30000)
        surfaceView.postDelayed(launchStageTick3, 45000)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        CallbackBridge.sendScreenSize(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        NativeGameLauncher.markSurfaceDestroyed()
    }

    override fun onKey(keyCode: Int, down: Boolean) {
        val mapped = AndroidKeycodeMap.convertKeycode(keyCode)
        if (mapped != FCLKeycodes.KEY_UNKNOWN) {
            CallbackBridge.sendKeycode(mapped, '\u0000', 0, CallbackBridge.getCurrentMods(), down)
        }
    }

    override fun onMouse(button: Int, down: Boolean) {
        CallbackBridge.sendMouseButton(button, down)
    }

    override fun onChat() {
        openTextInput(false)
    }

    override fun onCommand() {
        openTextInput(true)
    }

    private fun openTextInput(command: Boolean) {
        CallbackBridge.sendKeycode(FCLKeycodes.KEY_T, '\u0000', 0, 0, true)
        CallbackBridge.sendKeycode(FCLKeycodes.KEY_T, '\u0000', 0, 0, false)
        val input = android.widget.EditText(this).apply {
            hint = Lang.translate("输入聊天内容或命令")
            setSingleLine(true)
            setTextColor(android.graphics.Color.WHITE)
            setHintTextColor(android.graphics.Color.LTGRAY)
            setBackgroundColor(android.graphics.Color.argb(220, 24, 24, 24))
            setPadding(24, 12, 24, 12)
            if (command) setText("/")
        }
        val dialog = trackDialog(android.app.AlertDialog.Builder(this)
            .setTitle(Lang.translate("游戏内聊天"))
            .setView(input)
            .setPositiveButton(Lang.translate("发送")) { _, _ -> sendChat(input.text.toString(), command) }
            .setNegativeButton(Lang.translate("取消"), null)
            .create())
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        dialog.show()
        input.requestFocus()
        input.setSelection(input.text.length)
    }

    private fun sendChat(text: String, command: Boolean) {
        val body = if (command) {
            if (text.startsWith("/")) text else "/$text"
        } else {
            text
        }
        for (ch in body) {
            if (!ch.isISOControl()) CallbackBridge.sendChar(ch)
        }
        CallbackBridge.sendKeycode(FCLKeycodes.KEY_ENTER, '\u0000', 0, 0, true)
        CallbackBridge.sendKeycode(FCLKeycodes.KEY_ENTER, '\u0000', 0, 0, false)
    }

    override fun onLook(dx: Float, dy: Float) {
        if (CallbackBridge.isGrabbing()) {
            FCLBridge.pushEventLookDelta(dx * lookSensitivity, dy * lookSensitivity)
        } else {
            CallbackBridge.sendCursorPos(
                CallbackBridge.mouseX + dx * lookSensitivity,
                CallbackBridge.mouseY + dy * lookSensitivity
            )
        }
    }

    override fun onExit() {
        finishGame()
    }

    private fun enterControlEdit() {
        menuView.visibility = View.GONE
        if (::gamepad.isInitialized) gamepad.enabled = false
        controlView.releaseAll()
        controlView.inputEnabled = true
        controlView.editMode = true
        showEditBar()
    }

    private fun exitControlEdit(save: Boolean) {
        if (save) controlView.save()
        controlView.editMode = false
        editBar?.visibility = View.GONE
        menuView.visibility = View.VISIBLE
        if (::gamepad.isInitialized) gamepad.enabled = true
    }

    private fun showEditBar() {
        editBar?.let { root.removeView(it) }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.argb(235, 26, 25, 22))
                setStroke(dp(1), Color.rgb(214, 190, 134))
            }
        }
        bar.addView(barButton("完成") { exitControlEdit(true) })
        bar.addView(barButton("添加") { showCatalogDialog(rebind = false) })
        bar.addView(barButton("按键") {
            if (controlView.selectedLabel().isBlank()) {
                showToast("请先选中一个控件")
            } else {
                showCatalogDialog(rebind = true)
            }
        })
        bar.addView(barButton("连击") {
            if (controlView.selectedLabel().isBlank()) {
                showToast("请先选中一个控件")
            } else {
                controlView.setSelectedRepeat(!controlView.selectedRepeat())
            }
        })
        bar.addView(barButton("缩小") { controlView.scaleSelected(0.9f) })
        bar.addView(barButton("放大") { controlView.scaleSelected(1.1f) })
        bar.addView(barButton("透明度") {
            if (controlView.selectedLabel().isBlank()) {
                showToast("请先选中一个控件")
            } else {
                showOpacityDialog()
            }
        })
        bar.addView(barButton("删除") {
            if (controlView.selectedLabel().isBlank()) {
                showToast("请先选中一个控件")
            } else {
                controlView.removeSelected()
            }
        })
        bar.addView(barButton("重置") {
            trackDialog(AlertDialog.Builder(this)
                .setTitle(Lang.translate("重置控件"))
                .setMessage(Lang.translate("恢复默认控件布局？当前布局会被覆盖。"))
                .setPositiveButton(Lang.translate("重置")) { _, _ -> controlView.resetLayout() }
                .setNegativeButton(Lang.translate("取消"), null)
                .create()).show()
        })
        val scroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(bar)
        }
        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            dp(48),
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        ).apply { topMargin = dp(10) }
        root.addView(scroll, params)
        editBar = scroll
    }

    private fun barButton(label: String, action: () -> Unit): TextView = TextView(this).apply {
        text = Lang.translate(label)
        setTextColor(Color.rgb(255, 248, 230))
        textSize = 13f
        gravity = Gravity.CENTER
        setPadding(dp(10), 0, dp(10), 0)
        isClickable = true
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.MATCH_PARENT
        )
    }

    private fun showCatalogDialog(rebind: Boolean) {
        val current = controlView.selected()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(6))
        }
        var dialogRef: AlertDialog? = null
        GameControlCatalog.groups().forEach { group ->
            val title = TextView(this).apply {
                text = group.title
                setTextColor(Color.rgb(214, 190, 134))
                textSize = 12f
                setPadding(0, dp(8), 0, dp(4))
            }
            content.addView(title)
            group.options.forEach { option ->
                val bound = current != null && matches(current, option)
                val row = TextView(this).apply {
                    text = (if (bound) "✓ " else "") + Lang.translate(option.label)
                    setTextColor(if (bound) Color.rgb(214, 190, 134) else Color.rgb(255, 248, 230))
                    textSize = 14f
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    setOnClickListener {
                        if (rebind) controlView.rebindSelected(option) else controlView.addFromOption(option)
                        dialogRef?.dismiss()
                    }
                }
                content.addView(row)
            }
        }
        val scroll = ScrollView(this).apply { addView(content) }
        dialogRef = trackDialog(AlertDialog.Builder(this)
            .setTitle(Lang.translate(if (rebind) "选择按键" else "添加控件"))
            .setView(scroll)
            .setNegativeButton(Lang.translate("取消"), null)
            .create())
        dialogRef?.show()
    }

    private fun matches(item: GameControlItem, option: ControlOption): Boolean =
        item.keyCode == option.keyCode && item.mouseButton == option.mouseButton &&
            item.chat == option.chat && item.command == option.command && item.joystick == option.joystick

    private fun showOpacityDialog() {
        val seek = android.widget.SeekBar(this).apply {
            max = 100
            progress = (controlView.selectedOpacity() * 100).toInt()
            setPadding(dp(16), dp(16), dp(16), dp(8))
        }
        trackDialog(AlertDialog.Builder(this)
            .setTitle(Lang.translate("透明度"))
            .setView(seek)
            .setPositiveButton(Lang.translate("确定")) { _, _ -> controlView.setSelectedOpacity(seek.progress / 100f) }
            .setNegativeButton(Lang.translate("取消"), null)
            .create()).show()
    }

    private fun setPerformanceVisible(value: Boolean) {
        performanceVisible = value
        menuView.setPerformanceVisible(value)
        if (value) {
            val view = performanceView ?: TextView(this).apply {
                setTextColor(Color.rgb(255, 248, 230))
                textSize = 11f
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    cornerRadius = dp(8).toFloat()
                    setColor(Color.argb(185, 20, 20, 18))
                }
                performanceView = this
                root.addView(
                    this,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    ).apply { topMargin = dp(12) }
                )
            }
            view.visibility = View.VISIBLE
            overlayHandler.removeCallbacks(performanceTick)
            overlayHandler.post(performanceTick)
        } else {
            overlayHandler.removeCallbacks(performanceTick)
            performanceView?.visibility = View.GONE
        }
    }

    private fun takeScreenshot() {
        if (surfaceView.width <= 0 || surfaceView.height <= 0) {
            showToast("画面尚未准备好")
            return
        }
        if (!canAllocateBitmap(surfaceView.width, surfaceView.height)) {
            showToast("内存不足，无法截图")
            return
        }
        val bitmap = runCatching {
            Bitmap.createBitmap(surfaceView.width, surfaceView.height, Bitmap.Config.ARGB_8888)
        }.getOrNull()
        if (bitmap == null) {
            showToast("内存不足，无法截图")
            return
        }
        PixelCopy.request(
            surfaceView,
            bitmap,
            { result ->
                if (isFinishing || isDestroyed) {
                    bitmap.recycle()
                } else if (result == PixelCopy.SUCCESS) {
                    saveScreenshot(bitmap)
                } else {
                    bitmap.recycle()
                    showToast("截图失败")
                }
            },
            overlayHandler
        )
    }

    private fun canAllocateBitmap(width: Int, height: Int): Boolean = runCatching {
        val manager = getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        val required = width.toLong() * height.toLong() * 4
        required < info.availMem / 2
    }.getOrDefault(true)

    private fun saveScreenshot(bitmap: Bitmap) {
        screenshotHandler.post {
            // Compress once, reuse the same bytes for file and album
            val bytes = runCatching {
                ByteArrayOutputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    out.toByteArray()
                }
            }.getOrNull()
            bitmap.recycle()
            if (bytes == null) {
                overlayHandler.post { showToast("截图保存失败：内存不足") }
                return@post
            }
            runCatching {
                val name = "TCraft_${System.currentTimeMillis()}.png"
                val local = File(InstancePaths.dataDir(instance), "screenshots/$name")
                local.parentFile?.mkdirs()
                FileOutputStream(local).use { output -> output.write(bytes) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/TCraft")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("无法创建相册条目")
                    contentResolver.openOutputStream(uri).use { output ->
                        if (output == null) throw IllegalStateException("无法写入相册")
                        output.write(bytes)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    contentResolver.update(uri, values, null, null)
                    overlayHandler.post { showToast("截图已保存到相册和实例") }
                } else {
                    MediaScannerConnection.scanFile(this, arrayOf(local.absolutePath), arrayOf("image/png"), null)
                    overlayHandler.post { showToast("截图已保存到 ${local.absolutePath}") }
                }
            }.onFailure {
                AppLog.log("Screenshot", "save failed: ${it.stackTraceToString()}")
                overlayHandler.post { showToast("截图保存失败：${it.message ?: it.javaClass.simpleName}") }
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onPause() {
        if (::controlView.isInitialized) {
            controlView.releaseAll()
            if (controlView.editMode) controlView.save()
        }
        if (::gamepad.isInitialized) gamepad.releaseAll()
        dismissDialogs()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (::gamepad.isInitialized) {
            gamepad.refreshSettings()
            gamepad.invalidateGamepadCache()
            if (::menuView.isInitialized) menuView.setGamepadConnected(gamepad.hasGamepad(this))
        }
    }

    override fun onDestroy() {
        errorDialog?.dismiss()
        dismissDialogs()
        if (::menuView.isInitialized) menuView.releaseDialogs()
        overlayHandler.removeCallbacks(performanceTick)
        if (::surfaceView.isInitialized) {
            surfaceView.removeCallbacks(launchStageTick1)
            surfaceView.removeCallbacks(launchStageTick2)
            surfaceView.removeCallbacks(launchStageTick3)
        }
        if (::controlView.isInitialized) {
            controlView.releaseAll()
            controlView.save()
        }
        if (::gamepad.isInitialized) gamepad.releaseAll()
        if (::launchOverlay.isInitialized) launchOverlay.release()
        screenshotThread.quitSafely()
        NativeGameLauncher.shutdown()
        super.onDestroy()
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (::gamepad.isInitialized && gamepad.onMotion(event)) return true
        return super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (::gamepad.isInitialized && gamepad.onKey(event)) return true
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (::menuView.isInitialized && menuView.isMenuOpen()) {
                    menuView.hideMenu()
                    return true
                }
                if (::controlView.isInitialized && controlView.editMode) {
                    exitControlEdit(true)
                    return true
                }
                val now = System.currentTimeMillis()
                if (now - lastBack < 2000) {
                    finishGame()
                    return true
                }
                lastBack = now
                CallbackBridge.sendKeycode(FCLKeycodes.KEY_ESC, '\u0000', 0, 0, true)
                CallbackBridge.sendKeycode(FCLKeycodes.KEY_ESC, '\u0000', 0, 0, false)
                showToast("再按一次退出游戏")
            }
            return true
        }
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
            return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP) {
            val mapped = AndroidKeycodeMap.convertKeycode(code)
            if (mapped != FCLKeycodes.KEY_UNKNOWN) {
                CallbackBridge.sendKeycode(mapped, event.unicodeChar.toChar(), event.scanCode, CallbackBridge.getCurrentMods(), event.action == KeyEvent.ACTION_DOWN)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun buildFailure(stage: String, exitCode: Int, throwable: Throwable? = null): GameFailure {
        return runCatching {
            GameErrorReporter.build(this, instance, spec, stage, exitCode, throwable)
        }.getOrElse {
            GameFailure(
                title = "游戏异常",
                summary = throwable?.message ?: it.message ?: "无法读取崩溃信息",
                detail = buildString {
                    appendLine("阶段：$stage")
                    appendLine("退出码：$exitCode")
                    appendLine(throwable?.stackTraceToString() ?: it.stackTraceToString())
                },
                logPath = "",
                reportPath = ""
            )
        }
    }

    private fun showGameError(failure: GameFailure) {
        if (isFinishing || isDestroyed) return
        menuView.visibility = View.GONE
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(6))
        }
        val summary = TextView(this).apply {
            text = Lang.translate(failure.summary)
            setTextColor(Color.rgb(255, 248, 230))
            textSize = 14f
            setPadding(0, 0, 0, dp(8))
        }
        val detail = TextView(this).apply {
            text = failure.detail
            setTextColor(Color.rgb(210, 208, 200))
            textSize = 11f
            setTextIsSelectable(true)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(Color.argb(55, 255, 255, 255))
        }
        val scroll = ScrollView(this).apply {
            addView(detail)
            isVerticalScrollBarEnabled = true
        }
        content.addView(summary)
        content.addView(
            scroll,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(210))
        )
        content.addView(dialogAction("查看日志") {
            showRuntimeLog()
        })
        content.addView(dialogAction("复制错误日志") {
            val clipboard = getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText("TCraft 错误日志", failure.detail))
            showToast("错误日志已复制")
        })
        content.addView(dialogAction("返回启动器") {
            errorDialog?.dismiss()
            returnToLauncher()
        })
        content.addView(dialogAction("退出游戏") {
            errorDialog?.dismiss()
            exitProcessSoon()
        })
        errorDialog = AlertDialog.Builder(this)
            .setTitle(Lang.translate(failure.title))
            .setView(content)
            .setCancelable(false)
            .create()
            .also {
                it.setCanceledOnTouchOutside(false)
                it.show()
            }
    }

    private fun dialogAction(label: String, action: () -> Unit): Button = Button(this).apply {
        text = Lang.translate(label)
        textSize = 13f
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(44)
        ).apply { topMargin = dp(2) }
    }

    private fun trackDialog(dialog: AlertDialog): AlertDialog {
        dialogs.add(dialog)
        return dialog
    }

    private fun dismissDialogs() {
        dialogs.forEach { runCatching { it.dismiss() } }
        dialogs.clear()
    }

    private fun showRuntimeLog() {
        val report = GameErrorReporter.latestReport(this, instance)
        val log = java.io.File(InstancePaths.dataDir(instance), "logs/latest.log")
        val file = report ?: log
        Thread {
            val text = if (file.isFile) {
                tailText(file, 500)
            } else {
                Lang.translate("还没有生成日志。")
            }
            overlayHandler.post { showRuntimeLogDialog(text, report != null) }
        }.apply { isDaemon = true; name = "tcraft-log" }
    }

    private fun showRuntimeLogDialog(text: String, isReport: Boolean) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(6))
        }
        val detail = TextView(this).apply {
            this.text = text
            textSize = 10.5f
            setTextIsSelectable(true)
            setTextColor(Color.rgb(220, 220, 214))
        }
        content.addView(ScrollView(this).apply { addView(detail) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(360)))
        content.addView(dialogAction("复制日志") {
            getSystemService(ClipboardManager::class.java)
                ?.setPrimaryClip(ClipData.newPlainText("TCraft 日志", text))
            showToast("日志已复制")
        })
        content.addView(dialogAction("关闭") { errorDialog?.dismiss() })
        errorDialog = trackDialog(AlertDialog.Builder(this)
            .setTitle(Lang.translate(if (isReport) "最近崩溃日志" else "运行日志"))
            .setView(content)
            .create())
        errorDialog?.show()
    }

    private fun tailText(file: java.io.File, maxLines: Int): String {
        return runCatching {
            val raf = java.io.RandomAccessFile(file, "r")
            raf.use {
                val len = it.length()
                val maxBytes = 256 * 1024
                val start = (len - maxBytes).coerceAtLeast(0L)
                it.seek(start)
                val bytes = ByteArray((len - start).toInt())
                it.readFully(bytes)
                val lines = String(bytes, Charsets.UTF_8).lines()
                lines.takeLast(maxLines).joinToString("\n")
            }
        }.getOrDefault(Lang.translate("日志读取失败"))
    }

    private fun returnToLauncher() {
        GameLauncher.nativeExited(this, instance, 0)
        GameRunState.clear(this)
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(GameLauncher.EXTRA_GAME_EXIT, instance.name)
                }
            )
        }
        exitProcessSoon()
    }

    private fun showToast(message: String) {
        android.widget.Toast.makeText(this, Lang.translate(message), android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun exitProcessSoon() {
        overlayHandler.removeCallbacks(killRunnable)
        overlayHandler.postDelayed(killRunnable, 500)
    }

    private fun finishGame() {
        GameLauncher.nativeExited(this, instance, 0)
        GameRunState.clear(this)
        reopenLauncherIfNeeded()
        exitProcessSoon()
    }

    private fun reopenLauncherIfNeeded() {
        if (launchVisibility != 3 && launchVisibility != 5) return
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                    putExtra(GameLauncher.EXTRA_GAME_EXIT, instance.name)
                }
            )
        }
    }

    private fun applyFullscreen() {
        if (!fullscreen) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowCompat.setDecorFitsSystemWindows(window, true)
                window.insetsController?.show(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            } else {
                @Suppress("DEPRECATION")
                window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
        }
    }

    private fun hideSystemBars() {
        if (!fullscreen) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyFullscreen()
            if (fullscreen) hideSystemBars()
        }
    }

    companion object {
        const val EXTRA_NAME = "game_name"
        const val EXTRA_VERSION = "game_version"
        const val EXTRA_LOADER = "game_loader"
        const val EXTRA_ICON = "game_icon"
        const val EXTRA_GAME_DIR = "game_dir"
        const val EXTRA_GAME_ROOT = "game_root"
        const val EXTRA_DATA_ROOT = "game_data_root"
        const val EXTRA_JAVA = "game_java"
        const val EXTRA_JVM_ARGS = "game_jvm_args"
        const val EXTRA_GAME_ARGS = "game_game_args"
        const val EXTRA_LOG = "game_log"
        const val EXTRA_WIDTH = "game_width"
        const val EXTRA_HEIGHT = "game_height"
        const val EXTRA_RENDERER = "game_renderer"
        const val EXTRA_JAVA_MAJOR = "game_java_major"
        const val EXTRA_FULLSCREEN = "game_fullscreen"
        const val EXTRA_VISIBILITY = "game_visibility"
        const val EXTRA_LAUNCH_FILE = "game_launch_file"

        fun intent(context: android.content.Context, instance: Instance, spec: NativeGameLauncher.Spec): Intent {
            val fullscreen = InstanceConfig.fullscreen(instance.name)
            val visibility = LauncherPrefs.settingInt("LaunchVisibility", 5)
            val payload = LaunchPayload.write(context, instance, spec, fullscreen, visibility)
            return Intent(context, GameActivity::class.java).apply {
                if (payload != null) {
                    putExtra(EXTRA_LAUNCH_FILE, payload.absolutePath)
                } else {
                    putExtra(EXTRA_NAME, instance.name)
                    putExtra(EXTRA_VERSION, instance.version)
                    putExtra(EXTRA_LOADER, instance.loader)
                    putExtra(EXTRA_ICON, instance.icon)
                    putExtra(EXTRA_GAME_DIR, instance.gameDir)
                    putExtra(EXTRA_GAME_ROOT, spec.gameRoot)
                    putExtra(EXTRA_DATA_ROOT, spec.dataRoot)
                    putExtra(EXTRA_JAVA, spec.javaPath)
                    putStringArrayListExtra(EXTRA_JVM_ARGS, spec.jvmArgs)
                    putStringArrayListExtra(EXTRA_GAME_ARGS, spec.gameArgs)
                    putExtra(EXTRA_LOG, spec.logPath)
                    putExtra(EXTRA_WIDTH, spec.width)
                    putExtra(EXTRA_HEIGHT, spec.height)
                    putExtra(EXTRA_RENDERER, spec.renderer)
                    putExtra(EXTRA_JAVA_MAJOR, spec.javaMajor)
                    putExtra(EXTRA_FULLSCREEN, fullscreen)
                    putExtra(EXTRA_VISIBILITY, visibility)
                }
            }
        }
    }
}


