package top.tcraft.launcher

import android.app.Activity
import android.app.ActivityManager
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
import android.view.InputDevice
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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import top.tcraft.launcher.ui.theme.TclColors
import com.tungsten.fclauncher.bridge.FCLBridge
import com.tungsten.fclauncher.keycodes.AndroidKeycodeMap
import com.tungsten.fclauncher.keycodes.FCLKeycodes
import org.lwjgl.glfw.CallbackBridge
import top.tcraft.launcher.model.Instance
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

class GameActivity : Activity(), SurfaceHolder.Callback, GameControlView.Listener {
    private var lastLetterboxWidth = -1
    private var lastLetterboxHeight = -1

    private lateinit var surfaceView: SurfaceView
    private lateinit var controlView: GameControlView
    private lateinit var cursorView: GameCursorView
    private lateinit var keyboardInput: android.widget.EditText
    private var keyboardShown = false
    private lateinit var launchOverlay: GameLaunchOverlay
    private lateinit var root: FrameLayout
    private var menuView: GameMenuView? = null
    private var unregisterExternalInput: (() -> Unit)? = null
    private lateinit var gamepad: GamepadHandler
    private lateinit var gyro: GyroInput
    private var editBar: View? = null
    private var logWindow: LogWindow? = null
    private var performanceView: TextView? = null
    private var performanceVisible = false
    private var mouseGrabbed = false
    private var gamepadWanted = true
    private var lookSensitivity = 1f
    private var cursorSensitivity = 1f
    private val overlayHandler = Handler(Looper.getMainLooper())
    private val screenshotThread = HandlerThread("tcraft-screenshot").apply { start() }
    private val screenshotHandler = Handler(screenshotThread.looper)
    private val performanceThread = HandlerThread("tcraft-perf").apply { start() }
    private val performanceHandler = Handler(performanceThread.looper)
    private val performanceTick = object : Runnable {
        override fun run() {
            if (!performanceVisible) return
            performanceHandler.post {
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
                    if (!performanceVisible) return@post
                    performanceView?.text = "FPS $fps  |  $memory"
                    overlayHandler.postDelayed(this, 1000L)
                }
            }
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
            revealMenu()
            launchOverlay.setStage(Lang.translate("启动时间较长，可点右下角按钮查看日志或退出"))
        }
    }
    private var started = false
    private var lastBack = 0L
    private lateinit var spec: NativeGameLauncher.Spec
    private lateinit var instance: Instance
    private var fullscreen = true
    private var launchVisibility = 5
    private var errorDialog: TclGameDialog? = null
    private val dialogs = mutableListOf<TclGameDialog>()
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

        override fun onResetControls() {
            controlView.resetLayout()
            controlView.save()
        }

        override fun onCommandInput() {
            this@GameActivity.onCommand()
        }

        override fun onOverlaySettingChanged(key: String) {
            applyOverlaySetting(key)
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
            menuView?.setMouseGrabbed(mouseGrabbed)
            if (::controlView.isInitialized) resetCursorToCenter()
            return mouseGrabbed
        }

        override fun onToggleGamepad(): Boolean {
            gamepadWanted = !gamepadWanted
            gamepad.enabled = gamepadWanted && menuView?.isMenuOpen() != true
            return gamepadWanted
        }

        override fun onToggleTouchControls(): Boolean {
            val next = !controlView.controlsVisible
            if (next) {
                // Manual control visibility overrides the hide-all setting and auto-hide.
                GameMenuOptions.set(this@GameActivity, GameMenuOptions.HIDE_ALL_VIEWS, false)
                GameMenuOptions.set(this@GameActivity, GameMenuOptions.AUTO_HIDE_EXTERNAL, false)
                controlView.showControlsNow()
            } else {
                controlView.controlsVisible = false
            }
            return next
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
                gamepad.refreshSettings(this@GameActivity)
                menuView?.setGamepadConnected(gamepad.hasGamepad(this@GameActivity))
                menuView?.setTouchControlsVisible(controlView.controlsVisible)
                menuView?.setCrashAvailable(GameErrorReporter.latestReport(this@GameActivity, instance) != null)
            }
        }

        private fun linkFeatureReady(): Boolean {
            if (LinkFeature.enabled(this@GameActivity)) return true
            top.tcraft.launcher.terracotta.TerracottaController.reportError(
                top.tcraft.launcher.Lang.translate("请先在启动器「联机」页完成合规确认并启用联机功能")
            )
            return false
        }

        override fun onHostRoom(): Boolean {
            if (!linkFeatureReady()) return false
            val playerName = AccountStore.current?.name ?: "TCraftPlayer"
            // beginHost initializes the Terracotta core on first use; the old
            // initialized check here made the very first "create room" fail.
            return top.tcraft.launcher.terracotta.TerracottaController
                .beginHost(this@GameActivity, playerName)
        }

        override fun onJoinRoom(code: String): Boolean {
            if (!linkFeatureReady()) return false
            val playerName = AccountStore.current?.name ?: "TCraftPlayer"
            return top.tcraft.launcher.terracotta.TerracottaController.beginGuest(this@GameActivity, code, playerName)
        }

        override fun onLeaveRoom() {
            top.tcraft.launcher.terracotta.TerracottaController.stop(this@GameActivity)
        }

        override fun onQuickInputManage() {
            showQuickInputManager()
        }

        override fun onSendKey() {
            showSendKeyDialog()
        }

        override fun onServerList() {
            showServerListDialog()
        }

        override fun onImportResources() {
            GameResourceImport.showTargetDialog(
                this@GameActivity, instance, { trackDialog(it) }, { showToast(it) }
            )
        }

        override fun onUndoEdit() {
            if (::controlView.isInitialized) controlView.undo()
        }

        override fun onRedoEdit() {
            if (::controlView.isInitialized) controlView.redo()
        }

        override fun onGamepadBinding() {
            showGamepadBindingDialog()
        }

        override fun onGamepadResetMapper() {
            GamepadMapper.reset(this@GameActivity)
            if (::gamepad.isInitialized) gamepad.refreshSettings(this@GameActivity)
            android.widget.Toast.makeText(this@GameActivity, Lang.translate("已重置手柄映射"), android.widget.Toast.LENGTH_SHORT).show()
        }

        override fun onLogWindow() {
            val next = !GameMenuOptions.bool(this@GameActivity, GameMenuOptions.SHOW_LOG)
            GameMenuOptions.set(this@GameActivity, GameMenuOptions.SHOW_LOG, next)
            syncLogWindow()
        }
    }

    private fun ensureMenu(): GameMenuView {
        menuView?.let { return it }
        val view = GameMenuView(this).apply {
            listener = menuListener
            visibility = View.INVISIBLE
        }
        view.setFullscreen(LauncherPrefs.settingBool("LaunchFullscreen", true))
        view.setPerformanceVisible(performanceVisible)
        if (::root.isInitialized) root.addView(view, FrameLayout.LayoutParams(-1, -1))
        view.setGamepadConnected(gamepad.hasGamepad(this))
        view.setTouchControlsVisible(controlView.controlsVisible)
        view.setCrashAvailable(GameErrorReporter.latestReport(this, instance) != null)
        menuView = view
        return view
    }

    // Failure UI lives in :crash to survive :game kills.
    private fun showCrashActivity(code: Int, stage: String) {
        LaunchTrace.mark(this, "crash-page", stage)
        runCatching {
            if (::instance.isInitialized) GameLauncher.nativeExited(this, instance, code)
        }
        runCatching { GameRunState.clear(this) }
        GameCrashActivity.start(this, code, stage, if (::spec.isInitialized) spec.logPath else "")
        exitProcessSoon()
    }

    private fun revealGameSurface() {
        if (controlView.visibility == View.VISIBLE) return
        LaunchTrace.mark(this, "reveal-surface")
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.BLACK))
        surfaceView.alpha = 1f
        controlView.visibility = View.VISIBLE
        syncLogWindow()
    }

    private fun revealMenu() {
        val view = ensureMenu()
        view.visibility = View.VISIBLE
        view.setGameInfo(instance.version, RendererPolicy.label(spec.renderer))
        view.setMouseGrabbed(CallbackBridge.isGrabbing())
        view.setGamepadConnected(gamepad.hasGamepad(this))
        startExternalInputWatch()
    }

    private fun startExternalInputWatch() {
        if (unregisterExternalInput != null) return
        var lastHidden = false
        unregisterExternalInput = ExternalInputDetector.register(this) { state ->
            val wanted = state.present && GameMenuOptions.bool(this, GameMenuOptions.AUTO_HIDE_EXTERNAL, false)
            if (::controlView.isInitialized) controlView.setExternalAutoHide(wanted)
            if (wanted != lastHidden) {
                lastHidden = wanted
                if (wanted) {
                    val label = state.names.firstOrNull().orEmpty().ifBlank { "外接键鼠" }
                    showToast(Lang.translate("检测到外接键鼠，已隐藏触控控件") + " · " + label)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == top.tcraft.launcher.terracotta.TerracottaController.REQUEST_VPN) {
            top.tcraft.launcher.terracotta.TerracottaController.onVpnResult(resultCode == RESULT_OK)
        } else if (requestCode == GameResourceImport.REQUEST_PICK) {
            GameResourceImport.onResult(this, resultCode, data, { trackDialog(it) }, { showToast(it) })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LaunchTrace.begin(this)
        LaunchTrace.mark(this, "onCreate")

        WindowCompat.setDecorFitsSystemWindows(window, false)
        root = FrameLayout(this).apply {
            clipToPadding = false
            clipChildren = false
        }
        launchOverlay = GameLaunchOverlay(this)
        root.addView(launchOverlay, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        root.post { applyFullscreen() }
        LaunchTrace.mark(this, "content-set")
        launchOverlay.showPanel()
        LaunchTrace.mark(this, "panel-shown")
        launchOverlay.post {
            val error = runCatching { initializeAfterFirstFrame() }.exceptionOrNull()
            if (error != null) {
                LaunchTrace.mark(this, "post-first-frame-error", error.stackTraceToString().take(400))
                showCrashActivity(-1, "游戏界面初始化失败：${error.message ?: error.javaClass.simpleName}")
            }
        }
    }

    private fun initializeAfterFirstFrame() {
        LaunchTrace.mark(this, "post-first-frame")
        LauncherPrefs.init(this)
        // :game can be reused for another launch; reload settings committed
        // by the main process since the last game session.
        LauncherPrefs.syncFromDisk()
        Lang.reloadFromPrefs()
        AccountStore.init(this)
        lookSensitivity = (LauncherPrefs.settingInt("LaunchLookSensitivity", 100).coerceIn(25, 300)) / 100f
        cursorSensitivity = (LauncherPrefs.settingInt("LaunchCursorSensitivity", 100).coerceIn(25, 300)) / 100f
        InstanceConfig.init(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyOverlaySetting("LaunchSoftKeyAdjust")
        applyOverlaySetting("LaunchMaxRefreshRate")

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
        LaunchTrace.setSession(
            this, instance.name, instance.version,
            RendererPolicy.label(spec.renderer), spec.logPath
        )
        LaunchTrace.mark(this, "payload", "${if (payload != null) "file" else "extras"}")
        val custom = InstanceConfig.customInfo(instance.name)
            .ifBlank { LauncherPrefs.settingString("LaunchCustomInfo", "TCL").trim() }
        val gameTitle = InstanceConfig.windowTitle(instance.name)
            .ifBlank { LauncherPrefs.settingString("LaunchWindowTitle").trim() }
        val taskTitle = listOf(gameTitle, custom).filter { it.isNotBlank() }.joinToString(" · ")
            .ifBlank { "Minecraft" }
        setTitle(taskTitle)
        @Suppress("DEPRECATION")
        setTaskDescription(ActivityManager.TaskDescription(taskTitle))
        if (instance.name.isBlank() || spec.javaPath.isBlank()) {
            showCrashActivity(-1, "启动参数丢失")
            return
        }
        GameRunState.mark(this, instance.name)
        GameSessionService.start(this, instance.name)
        LaunchTrace.mark(this, "game-service")

        surfaceView = SurfaceView(this)
        surfaceView.holder.setFormat(android.graphics.PixelFormat.RGBA_8888)
        surfaceView.holder.addCallback(this)
        // The surface must stay VISIBLE or surfaceCreated never fires.
        surfaceView.alpha = 0f
        controlView = GameControlView(this).apply {
            listener = this@GameActivity
            visibility = View.INVISIBLE
            setBackgroundColor(Color.TRANSPARENT)
            bind(instance.name)
            alpha = (LauncherPrefs.settingInt("LaunchTouchOpacity", 100).coerceIn(30, 100)) / 100f
        }
        cursorView = GameCursorView(this)
        cursorView.applySettings(this)
        gyro = GyroInput(
            this,
            isGrabbing = { CallbackBridge.isGrabbing() },
            onDelta = { dx, dy -> FCLBridge.pushEventLookDelta(dx, dy) }
        )
        gyro.apply()
        gamepad = GamepadHandler()
        launchOverlay.bind(instance.name)
        launchOverlay.onCancel = { finishGame() }
        launchOverlay.onForceReveal = {
            LaunchTrace.mark(this@GameActivity, "force-reveal")
            NativeGameLauncher.markGameStarted()
            revealGameSurface()
            revealMenu()
            if (::controlView.isInitialized) controlView.post { resetCursorToCenter() }
        }
        root.addView(surfaceView, 0, FrameLayout.LayoutParams(-1, -1))
        root.addView(controlView, 1, FrameLayout.LayoutParams(-1, -1))
        root.addView(cursorView, 2, FrameLayout.LayoutParams(cursorView.viewSize, cursorView.viewSize))
        LaunchTrace.mark(this, "views-ready")
        root.viewTreeObserver.addOnGlobalLayoutListener {
            val w = root.width
            val h = root.height
            if (FCLBridge.FORCE_RESOLUTION && w > 0 &&
                (w != lastLetterboxWidth || h != lastLetterboxHeight)
            ) {
                applyForceResolutionLayout()
            }
        }
        GameMenuOptions.KEYS.forEach { applyMenuOption(it) }
        setPerformanceVisible(LauncherPrefs.settingBool("LaunchShowPerformance", false))
        applyFullscreen()
        launchOverlay.post { showGamepadModePromptIfNeeded() }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (started) {
            NativeGameLauncher.attachSurface(holder.surface)
            return
        }
        launchOverlay.setStage(Lang.translate("正在加载游戏核心"), 0.08f)
        LaunchTrace.mark(this, "surface-created")
        try {
            NativeGameLauncher.start(
                this,
                holder.surface,
                spec,
                onExit = { code ->
                    LaunchTrace.mark(this, "onExit", "code=$code started=${NativeGameLauncher.gameStarted}")
                    GameLauncher.nativeExited(this, instance, code)
                    GameRunState.clear(this)
                    if (code == 0 && NativeGameLauncher.gameStarted) {
                        LaunchTrace.end(this, "游戏正常退出")
                        launchOverlay.hideNow()
                        showToast("游戏已退出")
                        reopenLauncherIfNeeded()
                        exitProcessSoon()
                    } else if (code != 0) {
                        launchOverlay.markFailure(Lang.translate("游戏进程异常退出"))
                        showCrashActivity(code, "游戏进程异常退出")
                    }
                },
                onError = { message ->
                    LaunchTrace.mark(this, "onError", message.take(200))
                    launchOverlay.markFailure(Lang.translate("原生启动失败"))
                    showCrashActivity(-1, "原生启动失败：$message")
                },
                onReady = {
                    LaunchTrace.mark(this, "onReady")
                    applyFullscreen()
                    revealGameSurface()
                    launchOverlay.finish()
                    revealMenu()
                    controlView.post { resetCursorToCenter() }
                }
            )
            started = true
        } catch (t: Throwable) {
            started = false
            launchOverlay.markFailure(Lang.translate("打开游戏画面失败"))
            showCrashActivity(-1, "打开游戏画面失败：${t.message ?: t.javaClass.simpleName}")
            return
        }
        surfaceView.postDelayed(launchStageTick1, 8000)
        surfaceView.postDelayed(launchStageTick2, 30000)
        surfaceView.postDelayed(launchStageTick3, 45000)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (FCLBridge.FORCE_RESOLUTION) {
            CallbackBridge.sendScreenSize(FCLBridge.FORCE_RESOLUTION_WIDTH, FCLBridge.FORCE_RESOLUTION_HEIGHT)
        } else {
            CallbackBridge.sendScreenSize(width, height)
        }
    }

    private fun applyForceResolutionLayout() {
        if (!::surfaceView.isInitialized) return
        val params = surfaceView.layoutParams as? FrameLayout.LayoutParams ?: return
        val screenWidth = root.width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val screenHeight = root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        lastLetterboxWidth = screenWidth
        lastLetterboxHeight = screenHeight
        if (FCLBridge.FORCE_RESOLUTION) {
            FCLBridge.FORCE_RESOLUTION_SCALE = screenHeight.toFloat() / FCLBridge.FORCE_RESOLUTION_HEIGHT
            params.width = (FCLBridge.FORCE_RESOLUTION_WIDTH * FCLBridge.FORCE_RESOLUTION_SCALE).toInt()
            params.height = screenHeight
            FCLBridge.FORCE_RESOLUTION_START_SIZE = (screenWidth - params.width) / 2
            surfaceView.translationX = FCLBridge.FORCE_RESOLUTION_START_SIZE.toFloat()
        } else {
            FCLBridge.FORCE_RESOLUTION_SCALE = -1f
            FCLBridge.FORCE_RESOLUTION_START_SIZE = -1
            params.width = FrameLayout.LayoutParams.MATCH_PARENT
            params.height = FrameLayout.LayoutParams.MATCH_PARENT
            surfaceView.translationX = 0f
        }
        surfaceView.layoutParams = params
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
        if (!down && ::controlView.isInitialized) {
            controlView.postDelayed({
                if (!controlView.editMode && ::cursorView.isInitialized) cursorView.syncVisibility()
            }, 180)
        }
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
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setTextColor(TclColors.Text.toArgb())
            setHintTextColor(TclColors.TextTertiary.toArgb())
            setBackgroundColor(TclColors.fieldBg.toArgb())
            setPadding(24, 12, 24, 12)
            if (command) setText("/")
        }
        val dialog = TclGameDialog.show(
            this,
            title = Lang.translate("游戏内聊天"),
            content = input,
            positive = Lang.translate("发送") to { sendChat(input.text.toString(), command) },
            negative = Lang.translate("取消") to {}
        )
        dialog?.let { trackDialog(it); it.showKeyboard(input) }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                dialog?.dismiss()
                sendChat(input.text.toString(), command)
                true
            } else false
        }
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
            // ZL2 keeps the virtual pointer visible in capture mode too.
            if (::controlView.isInitialized && controlView.width > 0 && controlView.height > 0) {
                val gw = CallbackBridge.windowWidth.takeIf { it > 0 } ?: controlView.width
                val gh = CallbackBridge.windowHeight.takeIf { it > 0 } ?: controlView.height
                showCursorAtGame(
                    CallbackBridge.mouseX.coerceIn(0f, (gw - 1).coerceAtLeast(0).toFloat()),
                    CallbackBridge.mouseY.coerceIn(0f, (gh - 1).coerceAtLeast(0).toFloat())
                )
            }
        } else if (::controlView.isInitialized && controlView.width > 0 && controlView.height > 0) {
            val gw = CallbackBridge.windowWidth.takeIf { it > 0 } ?: controlView.width
            val gh = CallbackBridge.windowHeight.takeIf { it > 0 } ?: controlView.height
            val gx = (CallbackBridge.mouseX + dx * cursorSensitivity).coerceIn(0f, (gw - 1).coerceAtLeast(0).toFloat())
            val gy = (CallbackBridge.mouseY + dy * cursorSensitivity).coerceIn(0f, (gh - 1).coerceAtLeast(0).toFloat())
            CallbackBridge.sendCursorPos(gx, gy)
            showCursorAtGame(gx, gy)
        }
    }

    // External mouse hover uses absolute coordinates; pointer mode uses relative motion in onLook.
    override fun onCursorPosition(x: Float, y: Float) {
        if (!::controlView.isInitialized) return
        val vw = controlView.width.takeIf { it > 0 } ?: return
        val vh = controlView.height.takeIf { it > 0 } ?: return
        val gw = CallbackBridge.windowWidth.takeIf { it > 0 } ?: vw
        val gh = CallbackBridge.windowHeight.takeIf { it > 0 } ?: vh
        val gx = (x / vw * gw).coerceIn(0f, (gw - 1).coerceAtLeast(0).toFloat())
        val gy = (y / vh * gh).coerceIn(0f, (gh - 1).coerceAtLeast(0).toFloat())
        CallbackBridge.sendCursorPos(gx, gy)
        setCursorVisual(x.coerceIn(0f, vw.toFloat()), y.coerceIn(0f, vh.toFloat()), true)
    }

    private fun setCursorVisual(x: Float, y: Float, visible: Boolean) {
        if (::cursorView.isInitialized) cursorView.setCursor(x, y, visible)
    }

    private fun showCursorAtGame(gx: Float, gy: Float) {
        if (!::controlView.isInitialized) return
        val vw = controlView.width.takeIf { it > 0 } ?: return
        val vh = controlView.height.takeIf { it > 0 } ?: return
        val gw = CallbackBridge.windowWidth.takeIf { it > 0 } ?: vw
        val gh = CallbackBridge.windowHeight.takeIf { it > 0 } ?: vh
        setCursorVisual(gx / gw * vw, gy / gh * vh, true)
    }

    private fun resetCursorToCenter() {
        if (!::controlView.isInitialized) return
        val vw = controlView.width.takeIf { it > 0 } ?: root.width.takeIf { it > 0 } ?: return
        val vh = controlView.height.takeIf { it > 0 } ?: root.height.takeIf { it > 0 } ?: return
        val gw = CallbackBridge.windowWidth.takeIf { it > 0 } ?: vw
        val gh = CallbackBridge.windowHeight.takeIf { it > 0 } ?: vh
        CallbackBridge.sendCursorPos(gw / 2f, gh / 2f)
        setCursorVisual(vw / 2f, vh / 2f, true)
    }

    override fun onKeyboard() {
        if (!::keyboardInput.isInitialized) {
            keyboardInput = android.widget.EditText(this).apply {
                alpha = 0f
                isFocusable = true
                isFocusableInTouchMode = true
                setSingleLine(true)
                imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        if (s == null || count <= 0) return
                        for (i in start until minOf(start + count, s.length)) {
                            if (!s[i].isISOControl()) CallbackBridge.sendChar(s[i])
                        }
                    }
                    override fun afterTextChanged(s: android.text.Editable?) {}
                })
                setOnEditorActionListener { _, actionId, _ ->
                    if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                        CallbackBridge.sendKeycode(FCLKeycodes.KEY_ENTER, '\u0000', 0, 0, true)
                        CallbackBridge.sendKeycode(FCLKeycodes.KEY_ENTER, '\u0000', 0, 0, false)
                        text?.clear()
                        hideKeyboardInput()
                        true
                    } else false
                }
            }
            root.addView(keyboardInput, FrameLayout.LayoutParams(1, 1))
        }
        if (keyboardShown) {
            hideKeyboardInput()
            return
        }
        keyboardInput.text?.clear()
        keyboardInput.requestFocus()
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
        imm?.showSoftInput(keyboardInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        keyboardShown = true
    }

    private fun hideKeyboardInput() {
        if (!::keyboardInput.isInitialized) return
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
        imm?.hideSoftInputFromWindow(keyboardInput.windowToken, 0)
        keyboardInput.clearFocus()
        keyboardShown = false
    }

    override fun isGrabbing(): Boolean = CallbackBridge.isGrabbing()

    override fun onExit() {
        finishGame()
    }

    private fun enterControlEdit() {
        menuView?.visibility = View.GONE
        setCursorVisual(0f, 0f, false)
        if (::gamepad.isInitialized) gamepad.enabled = false
        controlView.releaseAll()
        controlView.inputEnabled = true
        controlView.editMode = true
        controlView.setEditorGrid(true)
        controlView.setBoundaryVisible(GameMenuOptions.bool(this, GameMenuOptions.SHOW_BOUNDARY, true))
        showEditBar()
    }

    private fun exitControlEdit(save: Boolean) {
        if (save) controlView.save()
        controlView.editMode = false
        controlView.setEditorGrid(false)
        controlView.setBoundaryVisible(GameMenuOptions.bool(this, GameMenuOptions.SHOW_BOUNDARY))
        editBar?.visibility = View.GONE
        menuView?.visibility = View.VISIBLE
        if (::cursorView.isInitialized) cursorView.syncVisibility()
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
            TclGameDialog.show(
                this,
                title = Lang.translate("重置控件"),
                message = Lang.translate("恢复默认控件布局？当前布局会被覆盖。"),
                positive = Lang.translate("重置") to { controlView.resetLayout() },
                negative = Lang.translate("取消") to {}
            )?.let { trackDialog(it) }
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
        var dialogRef: TclGameDialog? = null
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
        dialogRef = TclGameDialog.show(
            this,
            title = Lang.translate(if (rebind) "选择按键" else "添加控件"),
            content = scroll,
            negative = Lang.translate("取消") to {}
        )
        dialogRef?.let { trackDialog(it) }
    }

    private fun matches(item: GameControlItem, option: ControlOption): Boolean =
        item.keyCode == option.keyCode && item.mouseButton == option.mouseButton &&
            item.chat == option.chat && item.command == option.command && item.joystick == option.joystick &&
            item.keyboard == option.keyboard && item.directionStyle == option.directionStyle

    private fun showOpacityDialog() {
        val seek = android.widget.SeekBar(this).apply {
            max = 100
            progress = (controlView.selectedOpacity() * 100).toInt()
            setPadding(dp(16), dp(16), dp(16), dp(8))
        }
        TclGameDialog.show(
            this,
            title = Lang.translate("透明度"),
            content = seek,
            positive = Lang.translate("确定") to { controlView.setSelectedOpacity(seek.progress / 100f) },
            negative = Lang.translate("取消") to {}
        )?.let { trackDialog(it) }
    }

    @Suppress("DEPRECATION")
    private fun showGamepadModePromptIfNeeded() {
        if (GameMenuOptions.bool(this, GameMenuOptions.GAMEPAD_PROMPTED)) return
        if (!::gamepad.isInitialized || !gamepad.hasGamepad(this)) return
        GameMenuOptions.set(this, GameMenuOptions.GAMEPAD_PROMPTED, true)
        TclGameDialog.show(
            this,
            title = Lang.translate("手柄输入模式"),
            message = Lang.translate("检测到手柄。可在悬浮球「手柄」分类选择自动、鼠标或键盘输入模式。"),
            positive = Lang.translate("确定") to {}
        )?.let { trackDialog(it) }
    }

    private fun showQuickInputManager() {
        val items = QuickInputStore.list(this)
        val labels = items + Lang.translate("添加快捷文本")
        TclGameDialog.show(
            this,
            title = Lang.translate("快捷输入文本管理"),
            items = labels,
            onItem = { which ->
                if (which == items.size) {
                    val input = android.widget.EditText(this).apply {
                        hint = Lang.translate("输入文本")
                        setTextColor(TclColors.Text.toArgb())
                        setHintTextColor(TclColors.TextTertiary.toArgb())
                    }
                    val add = TclGameDialog.show(
                        this,
                        title = Lang.translate("添加快捷文本"),
                        content = input,
                        positive = Lang.translate("确定") to {
                            val text = input.text.toString().trim()
                            if (text.isNotBlank()) {
                                QuickInputStore.save(this, QuickInputStore.list(this) + text)
                            }
                        },
                        negative = Lang.translate("取消") to {}
                    )
                    add?.let { trackDialog(it); it.showKeyboard(input) }
                } else {
                    sendChat(items[which], true)
                }
            },
            neutral = Lang.translate("清空") to { QuickInputStore.save(this, emptyList()) },
            negative = Lang.translate("取消") to {}
        )?.let { trackDialog(it) }
    }

    private fun showSendKeyDialog() {
        val names = listOf("F8", "F9", "F10", "F11", "F12", "Enter", "Tab", "Esc", "空格", "左 Shift")
        val values = listOf(
            FCLKeycodes.KEY_F8, FCLKeycodes.KEY_F9, FCLKeycodes.KEY_F10,
            FCLKeycodes.KEY_F11, FCLKeycodes.KEY_F12, FCLKeycodes.KEY_ENTER,
            FCLKeycodes.KEY_TAB, FCLKeycodes.KEY_ESC, FCLKeycodes.KEY_SPACE,
            FCLKeycodes.KEY_LEFTSHIFT
        )
        TclGameDialog.show(
            this,
            title = Lang.translate("发送按键"),
            items = names,
            onItem = { which ->
                CallbackBridge.sendKeycode(values[which], '\u0000', 0, 0, true)
                CallbackBridge.sendKeycode(values[which], '\u0000', 0, 0, false)
            },
            negative = Lang.translate("取消") to {}
        )?.let { trackDialog(it) }
    }

    private fun showServerListDialog() {
        val servers = ServerListStore.list(this)
        if (servers.isEmpty()) {
            TclGameDialog.show(
                this,
                title = Lang.translate("多人游戏服务器列表"),
                message = Lang.translate("还没有保存服务器，可在实例设置的服务器分区添加。"),
                positive = Lang.translate("确定") to {}
            )?.let { trackDialog(it) }
            return
        }
        val labels = servers.map { "${it.name} · ${it.address}" }.toTypedArray()
        TclGameDialog.show(
            this,
            title = Lang.translate("多人游戏服务器列表"),
            items = labels.toList(),
            onItem = { which ->
                val address = servers[which].address
                val clipboard = getSystemService(android.content.ClipboardManager::class.java)
                clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("server", address))
                showToast("已复制服务器地址")
            },
            negative = Lang.translate("取消") to {}
        )?.let { trackDialog(it) }
    }

    private fun showGamepadBindingDialog() {
        val names = listOf("A / 跳跃", "B / 潜行", "X / 攻击", "Y / 使用", "LB / 快捷栏", "RB / 快捷栏")
        val codes = listOf(
            android.view.KeyEvent.KEYCODE_BUTTON_A, android.view.KeyEvent.KEYCODE_BUTTON_B,
            android.view.KeyEvent.KEYCODE_BUTTON_X, android.view.KeyEvent.KEYCODE_BUTTON_Y,
            android.view.KeyEvent.KEYCODE_BUTTON_L1, android.view.KeyEvent.KEYCODE_BUTTON_R1
        )
        val targets = listOf("空格", "Shift", "鼠标左键", "鼠标右键", "1", "2")
        val targetCodes = listOf(
            FCLKeycodes.KEY_SPACE, FCLKeycodes.KEY_LEFTSHIFT,
            GamepadHandler.MOUSE_LEFT_BINDING, GamepadHandler.MOUSE_RIGHT_BINDING,
            FCLKeycodes.KEY_1, FCLKeycodes.KEY_2
        )
        TclGameDialog.show(
            this,
            title = Lang.translate("手柄按键绑定"),
            items = names,
            onItem = { button ->
                TclGameDialog.show(
                    this,
                    title = names[button],
                    items = targets,
                    onItem = { target ->
                        val map = GamepadMapper.bindings(this)
                        map[codes[button]] = targetCodes[target]
                        GamepadMapper.save(this, map)
                        if (::gamepad.isInitialized) gamepad.refreshSettings(this)
                    },
                    negative = Lang.translate("取消") to {}
                )?.let { trackDialog(it) }
            },
            negative = Lang.translate("取消") to {}
        )?.let { trackDialog(it) }
    }

    private fun toggleLogWindow() {
        logWindow?.let { existing ->
            if (::root.isInitialized) root.removeView(existing)
            logWindow = null
            return
        }
        val path = if (::spec.isInitialized) spec.logPath else ""
        val view = LogWindow(this, path) { toggleLogWindow() }
        if (::root.isInitialized) {
            root.addView(view, FrameLayout.LayoutParams(-1, -1))
            logWindow = view
        }
    }

    private fun syncLogWindow() {
        if (!::root.isInitialized) return
        val show = GameMenuOptions.bool(this, GameMenuOptions.SHOW_LOG)
        val auto = GameMenuOptions.bool(this, GameMenuOptions.AUTO_SHOW_LOG)
        val beforeFirstFrame = !::controlView.isInitialized || controlView.visibility != View.VISIBLE
        val want = show || (auto && beforeFirstFrame)
        if (want && logWindow == null) {
            val path = if (::spec.isInitialized) spec.logPath else ""
            val view = LogWindow(this, path) { toggleLogWindow() }
            root.addView(view, FrameLayout.LayoutParams(-1, -1))
            logWindow = view
        } else if (!want && logWindow != null) {
            root.removeView(logWindow)
            logWindow = null
        }
    }

    @Suppress("DEPRECATION")
    private fun applyOverlaySetting(key: String) {
        when (key) {
            "LaunchLookSensitivity" ->
                lookSensitivity = (LauncherPrefs.settingInt(key, 100).coerceIn(25, 300)) / 100f
            "LaunchCursorSensitivity" ->
                cursorSensitivity = (LauncherPrefs.settingInt(key, 100).coerceIn(25, 300)) / 100f
            "LaunchTouchOpacity" ->
                if (::controlView.isInitialized) {
                    controlView.alpha = (LauncherPrefs.settingInt(key, 100).coerceIn(30, 100)) / 100f
                }
            "LaunchGamepadSensitivity", "LaunchGamepadDeadzone" ->
                if (::gamepad.isInitialized) gamepad.refreshSettings(this)
            "LaunchGyroEnabled", "LaunchGyroInvertX", "LaunchGyroInvertY",
            "LaunchGyroSensitivityX", "LaunchGyroSensitivityY" ->
                if (::gyro.isInitialized) gyro.apply()
            "LaunchMaxRefreshRate" -> applyRefreshRate()
            "LaunchSoftKeyAdjust" -> window.setSoftInputMode(
                if (LauncherPrefs.settingBool(key, true)) WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                else WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            )
            "LaunchFullscreen" -> {
                fullscreen = LauncherPrefs.settingBool(key, true)
                menuView?.setFullscreen(fullscreen)
                applyFullscreen()
            }
        }
        if (key in GameMenuOptions.KEYS) applyMenuOption(key)
    }

    private fun applyMenuOption(key: String) {
        when (key) {
            GameMenuOptions.FORCE_RESOLUTION, GameMenuOptions.FORCE_RESOLUTION_WIDTH,
            GameMenuOptions.FORCE_RESOLUTION_HEIGHT -> {
                FCLBridge.FORCE_RESOLUTION = GameMenuOptions.bool(this, GameMenuOptions.FORCE_RESOLUTION)
                FCLBridge.FORCE_RESOLUTION_WIDTH = GameMenuOptions.int(this, GameMenuOptions.FORCE_RESOLUTION_WIDTH, 1920)
                FCLBridge.FORCE_RESOLUTION_HEIGHT = GameMenuOptions.int(this, GameMenuOptions.FORCE_RESOLUTION_HEIGHT, 1080)
                applyForceResolutionLayout()
            }
            GameMenuOptions.PERFORMANCE_MODE -> {
                window.setSustainedPerformanceMode(GameMenuOptions.bool(this, key))
            }
            GameMenuOptions.SHOW_LAUNCH_PROGRESS -> {
                if (::launchOverlay.isInitialized) {
                    launchOverlay.setProgressVisible(GameMenuOptions.bool(this, key, true))
                }
            }
            GameMenuOptions.GAMEPAD_INPUT_MODE -> {
                if (::gamepad.isInitialized) gamepad.refreshSettings(this)
            }
            GameMenuOptions.SHOW_LOG, GameMenuOptions.AUTO_SHOW_LOG -> syncLogWindow()
            GameMenuOptions.HIDE_MENU_VIEW -> {
                menuView?.applyBallVisibility()
                if (GameMenuOptions.bool(this, key)) {
                    showToast(Lang.translate("悬浮球已隐藏，按音量键唤回菜单"))
                }
            }
            GameMenuOptions.AUTO_HIDE_EXTERNAL -> {
                val state = ExternalInputDetector.sniff(this)
                val wanted = state.present && GameMenuOptions.bool(this, key, false)
                if (::controlView.isInitialized) controlView.setExternalAutoHide(wanted)
            }
            GameMenuOptions.PHYSICAL_MOUSE, GameMenuOptions.MOUSE_SIZE,
            GameMenuOptions.CURSOR_OFFSET, GameMenuOptions.MOUSE_OFFSET_X,
            GameMenuOptions.MOUSE_OFFSET_Y ->
                if (::cursorView.isInitialized) cursorView.applySettings(this)
        }
        if (::controlView.isInitialized) controlView.applyOptions(this)
    }

    private fun applyRefreshRate() {
        val wanted = LauncherPrefs.settingBool("LaunchMaxRefreshRate", true)
        @Suppress("DEPRECATION")
        val best = if (wanted) {
            windowManager.defaultDisplay.supportedModes.maxByOrNull { it.refreshRate }?.modeId ?: 0
        } else 0
        val params = window.attributes
        if (params.preferredDisplayModeId != best) {
            params.preferredDisplayModeId = best
            window.attributes = params
        }
    }

    private fun setPerformanceVisible(value: Boolean) {
        performanceVisible = value
        menuView?.setPerformanceVisible(value)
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
        if (::gyro.isInitialized) gyro.onPause()
        dismissDialogs()
        super.onPause()
    }

    override fun onTrimMemory(level: Int) {
        LaunchTrace.mark(this, "onTrimMemory", "level=$level")
        super.onTrimMemory(level)
    }

    override fun onLowMemory() {
        LaunchTrace.mark(this, "onLowMemory")
        super.onLowMemory()
    }

    override fun onResume() {
        super.onResume()
        applyFullscreen()
        if (::gyro.isInitialized) gyro.onResume()
        if (::gamepad.isInitialized) {
            gamepad.refreshSettings(this)
            gamepad.invalidateGamepadCache()
            menuView?.setGamepadConnected(gamepad.hasGamepad(this))
        }
    }

    override fun onDestroy() {
        unregisterExternalInput?.invoke()
        unregisterExternalInput = null
        errorDialog?.dismiss()
        dismissDialogs()
        menuView?.releaseDialogs()
        overlayHandler.removeCallbacks(performanceTick)
        performanceHandler.removeCallbacksAndMessages(null)
        performanceThread.quitSafely()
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
        if (::gyro.isInitialized) gyro.release()
        if (::launchOverlay.isInitialized) launchOverlay.release()
        LaunchTrace.mark(this, "onDestroy", "changingConfig=$isChangingConfigurations")
        val configChange = isChangingConfigurations
        screenshotThread.quitSafely()
        if (!configChange) {
            GameSessionService.stop(this)
            NativeGameLauncher.shutdown()
        }
        super.onDestroy()
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (handleExternalMouse(event)) return true
        if (::gamepad.isInitialized && gamepad.onMotion(event)) return true
        return super.dispatchGenericMotionEvent(event)
    }

    private fun handleExternalMouse(event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_MOUSE) &&
            !event.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)
        ) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_MOVE -> {
                if (CallbackBridge.isGrabbing()) {
                    val dx = event.getAxisValue(MotionEvent.AXIS_X).takeIf { it != 0f } ?: event.x
                    val dy = event.getAxisValue(MotionEvent.AXIS_Y).takeIf { it != 0f } ?: event.y
                    FCLBridge.pushEventLookDelta(dx * lookSensitivity, dy * lookSensitivity)
                } else {
                    onCursorPosition(event.x, event.y)
                }
            }
            MotionEvent.ACTION_BUTTON_PRESS -> {
                if (event.actionButton == MotionEvent.BUTTON_PRIMARY) return false
                CallbackBridge.sendMouseButton(mouseButton(event.actionButton), true)
            }
            MotionEvent.ACTION_BUTTON_RELEASE -> {
                if (event.actionButton == MotionEvent.BUTTON_PRIMARY) return false
                CallbackBridge.sendMouseButton(mouseButton(event.actionButton), false)
            }
            MotionEvent.ACTION_SCROLL -> CallbackBridge.sendScroll(
                event.getAxisValue(MotionEvent.AXIS_HSCROLL).toDouble(),
                event.getAxisValue(MotionEvent.AXIS_VSCROLL).toDouble()
            )
            else -> return false
        }
        return true
    }

    private fun mouseButton(button: Int): Int = when (button) {
        MotionEvent.BUTTON_PRIMARY -> 0
        MotionEvent.BUTTON_SECONDARY -> 1
        MotionEvent.BUTTON_TERTIARY -> 2
        MotionEvent.BUTTON_BACK -> 3
        MotionEvent.BUTTON_FORWARD -> 4
        else -> 0
    }

    private fun handleMenuHotkey(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val mapped = AndroidKeycodeMap.convertKeycode(event.keyCode)
        val modifier = when {
            event.isShiftPressed -> 1
            event.isCtrlPressed -> 2
            event.isAltPressed -> 3
            else -> 0
        }
        val captureKey = GameMenuOptions.int(this, GameMenuOptions.CAPTURE_POINTER_KEY, FCLKeycodes.KEY_F8)
        val captureMod = GameMenuOptions.int(this, GameMenuOptions.CAPTURE_POINTER_MODIFIER)
        if (mapped == captureKey && modifier == captureMod) {
            val grabbing = !CallbackBridge.isGrabbing()
            CallbackBridge.nativeSetGrabbing(grabbing)
            menuView?.setMouseGrabbed(grabbing)
            return true
        }
        val imeKey = GameMenuOptions.int(this, GameMenuOptions.IME_TOGGLE_KEY, FCLKeycodes.KEY_ENTER)
        val imeMod = GameMenuOptions.int(this, GameMenuOptions.IME_TOGGLE_MODIFIER, 1)
        if (mapped == imeKey && modifier == imeMod) {
            openTextInput(false)
            return true
        }
        return false
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (handleMenuHotkey(event)) return true
        if (::gamepad.isInitialized && gamepad.onKey(event)) return true
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (menuView?.isMenuOpen() == true) {
                    menuView?.hideMenu()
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
            if (menuView?.isBallHidden() == true) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    menuView?.restoreBall()
                    menuView?.showMenu()
                }
                return true
            }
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

    private fun trackDialog(dialog: TclGameDialog): TclGameDialog {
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
        content.addView(detail, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        errorDialog = TclGameDialog.show(
            this,
            title = Lang.translate(if (isReport) "最近崩溃日志" else "运行日志"),
            content = content,
            neutral = Lang.translate("复制日志") to {
                getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("TCraft 日志", text))
                showToast("日志已复制")
            },
            negative = Lang.translate("关闭") to {}
        )
        errorDialog?.let { trackDialog(it) }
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
        LaunchTrace.end(this, "返回启动器")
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
        LaunchTrace.end(this, "退出游戏")
        GameLauncher.nativeExited(this, instance, 0)
        GameRunState.clear(this)
        reopenLauncherIfNeeded()
        exitProcessSoon()
    }

    private fun reopenLauncherIfNeeded() {
        // Performance mode detached the launcher process; bring it back when
        // the game ends so the user is not left without a launcher.
        val reopen = launchVisibility == 3 || launchVisibility == 5 ||
            LauncherPrefs.settingBool("SystemPerformanceMode", false)
        if (!reopen) return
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

    // The game window always fills the screen; the fullscreen flag only passes --fullscreen to Minecraft.
    private fun applyFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val attrs = window.attributes
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            else
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            if (attrs.layoutInDisplayCutoutMode != mode) {
                attrs.layoutInDisplayCutoutMode = mode
                window.attributes = attrs
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let {
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            }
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

    private fun hideSystemBars() = applyFullscreen()

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyFullscreen()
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
                // Plain extras are the fallback when typed extras fail.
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
                payload?.let { putExtra(EXTRA_LAUNCH_FILE, it.absolutePath) }
            }
        }
    }
}


