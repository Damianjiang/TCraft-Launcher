package top.tcraft.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot

class GameControlView(context: Context) : View(context) {
    interface Listener {
        fun onKey(keyCode: Int, down: Boolean)
        fun onMouse(button: Int, down: Boolean)
        fun onLook(dx: Float, dy: Float)
        fun onCursorPosition(x: Float, y: Float) {}
        fun onChat()
        fun onCommand()
        fun onKeyboard()
        fun onExit()
        fun isGrabbing(): Boolean
    }

    private class CachedLabel(var text: String, var textSize: Float)

    var listener: Listener? = null
    var inputEnabled: Boolean = true
    var controlsVisible: Boolean = true
        set(value) {
            field = value
            if (!value) releaseAll()
            invalidate()
        }
    var editMode: Boolean = false
        set(value) {
            field = value
            if (!value) selectedId = null
            invalidate()
        }
    var selectedId: String? = null
        private set
    var onEdited: (() -> Unit)? = null
    var onSelectionChanged: (() -> Unit)? = null
    var onItemLongPress: (() -> Unit)? = null

    fun setBoundaryVisible(value: Boolean) {
        showBoundary = value
        invalidate()
    }

    fun setEditorGrid(value: Boolean) {
        editorGrid = value
        invalidate()
    }

    fun toggleEditorGrid() {
        editorGrid = !editorGrid
        invalidate()
    }

    fun editorGridEnabled(): Boolean = editorGrid

    // Editor-only overrides, not persisted in user settings.
    fun setEditorSnap(enabled: Boolean) {
        autoFit = enabled
        invalidate()
    }

    fun editorSnapEnabled(): Boolean = autoFit

    fun setEditorSnapAdjacentOnly(value: Boolean) {
        snapAdjacentOnly = value
        invalidate()
    }

    fun editorSnapAdjacentOnly(): Boolean = snapAdjacentOnly

    fun setEditorCrossGroup(value: Boolean) {
        crossGroupEdit = value
        invalidate()
    }

    fun editorCrossGroup(): Boolean = crossGroupEdit

    fun setEditorPreview(value: Boolean) {
        editMode = !value
        inputEnabled = !value
        showBoundary = !value
        invalidate()
    }

    fun editorPreviewEnabled(): Boolean = !editMode

    fun refreshEdited() {
        clearCache()
        onEdited?.invoke()
        invalidate()
    }

    // Editor shows controls even when hidden in game.
    fun prepareEditor() {
        hideAll = false
        controlsVisible = true
        showBoundary = true
        invalidate()
    }

    private val history = ControlEditHistory()
    private var hideAll = false
    private var externalAutoHide = false
    private var disableGesture = false
    private var disableLeftTouch = false
    private var slideAcceleration = false
    private var distanceAcceleration = false
    private var simultaneousControl = false
    private var gestureMode = 0
    private var windowScale = 1f
    private var mouseSize = 15
    private var mouseOffsetX = 0
    private var mouseOffsetY = 0
    private var cursorOffset = 0f
    private var physicalMouse = false
    private var mouseMoveMode = 0
    private var gameCursorVisible = false
    private var gameCursorX = 0f
    private var gameCursorY = 0f
    private var itemBarWidth = 1f
    private var itemBarHeight = 1f
    private var autoFit = true
    private var autoFitDist = 0f
    private var snapAdjacentOnly = false
    private var showBoundary = false
    private var crossGroupEdit = false
    private var clickStartX = 0f
    private var clickStartY = 0f
    private var longPressFired = false
    private var editHistoryPushed = false
    private val gestureHoldTask = Runnable {
        if (!editMode && lookPointer != -1 && !disableGesture && gestureGrabbing) {
            holdButton = if (gestureMode == GameMenuOptions.GESTURE_BUILD) 0 else 1
            listener?.onMouse(holdButton, true)
            invalidate()
        }
    }

    private val longPressTask = Runnable {
        if (editMode && !longPressFired && selected() != null) {
            longPressFired = true
            cancelEditDrag()
            onItemLongPress?.invoke()
            invalidate()
        }
    }

    private var instanceName = ""
    private var boundSchemeId: String? = null
    private var editorGrid = true
    private var items: MutableList<GameControlItem> = ControlLayoutStore.defaults()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(34, 214, 190, 134)
        strokeWidth = 1f
        style = Paint.Style.STROKE
    }
    private val editStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(214, 190, 134)
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 248, 230)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        setShadowLayer(4f, 0f, 2f, Color.argb(180, 0, 0, 0))
    }
    private val scratchRect = RectF()
    private val cursorFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val cursorOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 0, 0, 0)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val cursorShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(90, 0, 0, 0)
        style = Paint.Style.FILL
    }

    private val normalFill = Color.argb(118, 18, 20, 16)
    private val pressedFill = Color.argb(176, 96, 86, 48)
    private val normalStroke = Color.argb(220, 214, 190, 134)

    private val labelCache = HashMap<String, CachedLabel>()
    private var cachedLangVersion = -1

    private val pointerMap = HashMap<Int, String>()
    private val pressedIds = HashSet<String>()
    private var lookPointer = -1
    private var lastX = 0f
    private var lastY = 0f
    private var editPointer = -1
    private var editDownX = 0f
    private var editDownY = 0f
    private var editStartX = 0f
    private var editStartY = 0f
    private var joystickPointer = -1
    private var joystickItemId: String? = null
    private var joystickX = 0f
    private var joystickY = 0f
    private val joystickKeys = HashSet<Int>()
    private var padPointer = -1
    private var padItemId: String? = null
    private var padDirection = 0
    private var gestureDownTime = 0L
    private var gestureDownX = 0f
    private var gestureDownY = 0f
    private var holdButton = -1
    private var gestureGrabbing = false

    private val handler = Handler(Looper.getMainLooper())
    private var repeatItem: GameControlItem? = null
    private val repeatTask = object : Runnable {
        override fun run() {
            val target = repeatItem ?: return
            tapOnce(target)
            handler.postDelayed(this, REPEAT_INTERVAL)
        }
    }

    fun applyOptions(context: Context) {
        hideAll = GameMenuOptions.bool(context, GameMenuOptions.HIDE_ALL_VIEWS) || externalAutoHide
        disableGesture = GameMenuOptions.bool(context, GameMenuOptions.DISABLE_GESTURE)
        disableLeftTouch = GameMenuOptions.bool(context, GameMenuOptions.DISABLE_LEFT_TOUCH)
        slideAcceleration = GameMenuOptions.bool(context, GameMenuOptions.SLIDE_ACCELERATION)
        distanceAcceleration = GameMenuOptions.bool(context, GameMenuOptions.DISTANCE_ACCELERATION)
        simultaneousControl = GameMenuOptions.bool(context, GameMenuOptions.SIMULTANEOUS_CONTROL)
        gestureMode = GameMenuOptions.int(context, GameMenuOptions.GESTURE_MODE)
        windowScale = GameMenuOptions.int(context, GameMenuOptions.WINDOW_SCALE, 100) / 100f
        mouseSize = GameMenuOptions.int(context, GameMenuOptions.MOUSE_SIZE, 15)
        mouseOffsetX = GameMenuOptions.int(context, GameMenuOptions.MOUSE_OFFSET_X)
        mouseOffsetY = GameMenuOptions.int(context, GameMenuOptions.MOUSE_OFFSET_Y)
        cursorOffset = GameMenuOptions.int(context, GameMenuOptions.CURSOR_OFFSET) / 100f
        physicalMouse = GameMenuOptions.bool(context, GameMenuOptions.PHYSICAL_MOUSE)
        mouseMoveMode = GameMenuOptions.int(context, GameMenuOptions.MOUSE_MOVE_MODE)
        itemBarWidth = GameMenuOptions.int(context, GameMenuOptions.ITEM_BAR_WIDTH, 100) / 100f
        itemBarHeight = GameMenuOptions.int(context, GameMenuOptions.ITEM_BAR_HEIGHT, 100) / 100f
        autoFit = GameMenuOptions.bool(context, GameMenuOptions.AUTO_FIT, true)
        autoFitDist = GameMenuOptions.int(context, GameMenuOptions.AUTO_FIT_DIST).toFloat()
        snapAdjacentOnly = GameMenuOptions.bool(context, GameMenuOptions.SNAP_ADJACENT_ONLY)
        showBoundary = GameMenuOptions.bool(context, GameMenuOptions.SHOW_BOUNDARY, true)
        crossGroupEdit = GameMenuOptions.bool(context, GameMenuOptions.CROSS_GROUP_EDIT)
        invalidate()
    }

    fun setGameCursor(x: Float, y: Float, visible: Boolean) {
        val changed = gameCursorVisible != visible ||
            kotlin.math.abs(gameCursorX - x) > 0.5f || kotlin.math.abs(gameCursorY - y) > 0.5f
        gameCursorVisible = visible
        gameCursorX = x
        gameCursorY = y
        if (changed) invalidate()
    }

    fun setExternalAutoHide(value: Boolean) {
        if (externalAutoHide == value) return
        externalAutoHide = value
        hideAll = GameMenuOptions.bool(context, GameMenuOptions.HIDE_ALL_VIEWS) || value
        invalidate()
    }

    fun canUndo(): Boolean = history.canUndo()

    fun canRedo(): Boolean = history.canRedo()

    fun undo() {
        val next = history.undo(items) ?: return
        items = next.toMutableList()
        if (items.none { it.id == selectedId }) selectedId = null
        clearCache()
        onSelectionChanged?.invoke()
        onEdited?.invoke()
        invalidate()
    }

    fun redo() {
        val next = history.redo(items) ?: return
        items = next.toMutableList()
        if (items.none { it.id == selectedId }) selectedId = null
        clearCache()
        onSelectionChanged?.invoke()
        onEdited?.invoke()
        invalidate()
    }

    fun pushHistory() {
        history.push(items)
    }

    fun bind(name: String) {
        boundSchemeId = null
        if (instanceName == name && items.isNotEmpty()) return
        instanceName = name
        Thread {
            val loaded = loadBoundScheme(name)
            post {
                releaseAll()
                items = loaded
                selectedId = null
                clearCache()
                invalidate()
            }
        }.apply { isDaemon = true; this.name = "tcraft-layout" }.start()
    }

    fun bindScheme(id: String) {
        boundSchemeId = id
        instanceName = ""
        Thread {
            val loaded = ControlLayoutStore.simplifyLegacy(
                ControlSchemeStore.load(context, id)?.items ?: ControlLayoutStore.defaults()
            )
            post {
                releaseAll()
                items = loaded
                selectedId = null
                history.clear()
                clearCache()
                invalidate()
                onSelectionChanged?.invoke()
            }
        }.apply { isDaemon = true; this.name = "tcraft-layout-editor" }.start()
    }

    private fun loadBoundScheme(name: String): MutableList<GameControlItem> {
        val schemeId = ControlSchemeStore.resolveId(context, name)
        ControlSchemeStore.load(context, schemeId)?.let { return ControlLayoutStore.simplifyLegacy(it.items) }
        ControlSchemeStore.migrateLegacy(context, name)?.let { return ControlLayoutStore.simplifyLegacy(it.items) }
        return ControlLayoutStore.simplifyLegacy(ControlLayoutStore.load(context, name))
    }

    fun save() {
        val explicit = boundSchemeId
        if (!explicit.isNullOrBlank()) {
            ControlSchemeStore.load(context, explicit)?.let {
                it.items = items.toMutableList()
                ControlSchemeStore.save(context, it)
            }
            return
        }
        if (instanceName.isBlank()) return
        val schemeId = ControlSchemeStore.resolveId(context, instanceName)
        ControlSchemeStore.load(context, schemeId)?.let {
            it.items = items.toMutableList()
            ControlSchemeStore.save(context, it)
            return
        }
        ControlLayoutStore.save(context, instanceName, items)
    }

    fun releaseAll() {
        pressedIds.forEach { id ->
            items.firstOrNull { it.id == id }?.let { sendItem(it, false) }
        }
        pressedIds.clear()
        pointerMap.clear()
        stopRepeat()
        handler.removeCallbacks(gestureHoldTask)
        if (holdButton >= 0) {
            listener?.onMouse(holdButton, false)
            holdButton = -1
        }
        releaseJoystick()
        releaseDirectionPad()
        if (lookPointer != -1 && !gestureGrabbing && mouseMoveMode == GameMenuOptions.MODE_SLIDE) {
            listener?.onMouse(0, false)
        }
        lookPointer = -1
    }

    fun resetLayout() {
        pushHistory()
        items = ControlLayoutStore.defaults()
        selectedId = null
        clearCache()
        onEdited?.invoke()
        invalidate()
    }

    fun addItem(item: GameControlItem) {
        pushHistory()
        items.add(item)
        selectedId = item.id
        clearCache()
        onEdited?.invoke()
        invalidate()
    }

    fun removeSelected() {
        val id = selectedId ?: return
        pushHistory()
        items.removeAll { it.id == id }
        pressedIds.remove(id)
        selectedId = null
        clearCache()
        onEdited?.invoke()
        invalidate()
    }

    fun scaleSelected(factor: Float) {
        val item = selected() ?: return
        pushHistory()
        item.size = (item.size * factor).coerceIn(0.6f, 1.8f)
        clearCache()
        onEdited?.invoke()
        invalidate()
    }

    fun itemsSnapshot(): List<GameControlItem> = items

    fun notifyEdited() {
        pushHistory()
        clearCache()
        onEdited?.invoke()
        invalidate()
    }

    fun selected(): GameControlItem? = items.firstOrNull { it.id == selectedId }

    fun selectedLabel(): String = selected()?.label.orEmpty()

    fun selectedOpacity(): Float = selected()?.opacity ?: 1f

    fun setSelectedOpacity(value: Float) {
        pushHistory()
        selected()?.opacity = value.coerceIn(0.3f, 1f)
        onEdited?.invoke()
        invalidate()
    }

    fun selectedRepeat(): Boolean = selected()?.repeat ?: false

    fun setSelectedRepeat(value: Boolean) {
        pushHistory()
        selected()?.repeat = value
        onEdited?.invoke()
        invalidate()
    }

    fun rebindSelected(option: ControlOption) {
        val item = selected() ?: return
        pushHistory()
        item.keyCode = option.keyCode
        item.mouseButton = option.mouseButton
        item.chat = option.chat
        item.command = option.command
        item.joystick = option.joystick
        item.keyboard = option.keyboard
        item.directionStyle = option.directionStyle
        item.label = option.label
        clearCache()
        onEdited?.invoke()
        invalidate()
    }

    fun addFromOption(option: ControlOption) {
        addItem(
            GameControlItem(
                label = option.label,
                keyCode = option.keyCode,
                mouseButton = option.mouseButton,
                chat = option.chat,
                command = option.command,
                joystick = option.joystick,
                keyboard = option.keyboard,
                directionStyle = option.directionStyle,
                x = 0.5f,
                y = 0.5f,
                size = if (option.joystick) 1.45f else 1f
            )
        )
    }

    private fun clearCache() {
        labelCache.clear()
        cachedLangVersion = Lang.version
    }

    private fun radius(item: GameControlItem): Float =
        30f * resources.displayMetrics.density * item.size * windowScale

    private fun itemBarRect(): RectF? {
        if (!controlsVisible || hideAll || editMode) return null
        val density = resources.displayMetrics.density
        val cell = 22f * density * itemBarHeight
        val total = cell * 9 * itemBarWidth
        val left = (width - total) / 2f
        val top = height - cell - 8f * density + mouseOffsetY
        return RectF(left, top, left + total, top + cell)
    }

    private fun hitItemBar(x: Float, y: Float): Boolean =
        itemBarRect()?.contains(x, y) ?: false

    private fun itemBarSlot(x: Float): Int {
        val rect = itemBarRect() ?: return -1
        val cell = rect.width() / 9f
        return ((x - rect.left) / cell).toInt() + 1
    }

    private fun drawItemBar(canvas: Canvas) {
        val density = resources.displayMetrics.density
        val cell = 22f * density * itemBarHeight
        val total = cell * 9 * itemBarWidth
        val left = (width - total) / 2f
        val top = height - cell - 8f * density + mouseOffsetY
        fillPaint.color = normalFill
        fillPaint.alpha = 90
        strokePaint.color = normalStroke
        strokePaint.alpha = 150
        for (i in 0 until 9) {
            val x = left + i * cell * itemBarWidth
            scratchRect.set(x, top, x + cell * itemBarWidth, top + cell)
            canvas.drawRoundRect(scratchRect, 3f * density, 3f * density, fillPaint)
            canvas.drawRoundRect(scratchRect, 3f * density, 3f * density, strokePaint)
        }
        if (physicalMouse) {
            val mx = width / 2f + mouseOffsetX + cursorOffset * width
            val my = height / 2f + mouseOffsetY
            val r = mouseSize * density / 2f
            strokePaint.alpha = 230
            canvas.drawCircle(mx, my, r, strokePaint)
        }
    }

    private fun drawEditorGrid(canvas: Canvas) {
        if (!editMode || !editorGrid) return
        val step = 48f * resources.displayMetrics.density
        var x = step
        while (x < width) {
            canvas.drawLine(x, 0f, x, height.toFloat(), gridPaint)
            x += step
        }
        var y = step
        while (y < height) {
            canvas.drawLine(0f, y, width.toFloat(), y, gridPaint)
            y += step
        }
    }

    private fun drawBoundaries(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        if (!showBoundary || !editMode) return
        scratchRect.set(cx - r, cy - r, cx + r, cy + r)
        canvas.drawRoundRect(scratchRect, r * 0.32f, r * 0.32f, editStroke)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!controlsVisible || hideAll) {
            drawGameCursor(canvas)
            return
        }
        if (Lang.version != cachedLangVersion) clearCache()
        drawEditorGrid(canvas)
        drawItemBar(canvas)
        items.forEach { item ->
            if (!item.visible) return@forEach
            val cx = item.x * width
            val cy = item.y * height
            val r = radius(item)
            drawBoundaries(canvas, cx, cy, if (item.joystick && item.directionStyle == 1) r * 1.5f else r)
            val cached = labelCache.getOrPut(item.id) { CachedLabel(Lang.translate(item.label), 0f) }
            val pressed = pressedIds.contains(item.id)
            if (item.joystick && item.directionStyle == 1) {
                drawDirectionPad(canvas, item, cx, cy, r, cached)
            } else if (item.joystick) {
                drawJoystick(canvas, item, cx, cy, r, cached, pressed)
            } else {
                drawButton(canvas, item, cx, cy, r, cached, pressed)
            }
        }
        drawGameCursor(canvas)
    }

    // 非抓取模式下 Minecraft 菜单没有系统指针，这里画一个虚拟鼠标箭头跟随手指/鼠标。
    private fun drawGameCursor(canvas: Canvas) {
        if (editMode || !gameCursorVisible) return
        if (listener?.isGrabbing() == true) return
        val d = resources.displayMetrics.density
        val s = 17f * d
        val x = gameCursorX
        val y = gameCursorY
        val path = Path().apply {
            moveTo(x, y)
            lineTo(x, y + s)
            lineTo(x + s * 0.27f, y + s * 0.75f)
            lineTo(x + s * 0.46f, y + s * 1.04f)
            lineTo(x + s * 0.64f, y + s * 0.96f)
            lineTo(x + s * 0.45f, y + s * 0.69f)
            lineTo(x + s * 0.78f, y + s * 0.69f)
            close()
        }
        cursorShadow.color = Color.argb(110, 0, 0, 0)
        canvas.drawPath(path, cursorShadow)
        cursorOutline.strokeWidth = 2.6f * d
        canvas.drawPath(path, cursorOutline)
        cursorFill.color = Color.WHITE
        canvas.drawPath(path, cursorFill)
    }

    private fun drawButton(
        canvas: Canvas,
        item: GameControlItem,
        cx: Float,
        cy: Float,
        r: Float,
        cached: CachedLabel,
        pressed: Boolean
    ) {
        val alpha = (255 * item.opacity).toInt()
        fillPaint.color = if (pressed) pressedFill else normalFill
        fillPaint.alpha = alpha
        scratchRect.set(cx - r, cy - r, cx + r, cy + r)
        when (item.style) {
            1 -> canvas.drawCircle(cx, cy, r, fillPaint)
            2 -> canvas.drawRect(scratchRect, fillPaint)
            else -> canvas.drawRoundRect(scratchRect, r * 0.32f, r * 0.32f, fillPaint)
        }
        strokePaint.color = normalStroke
        strokePaint.alpha = (220 * item.opacity).toInt()
        when (item.style) {
            1 -> canvas.drawCircle(cx, cy, r, strokePaint)
            2 -> canvas.drawRect(scratchRect, strokePaint)
            else -> canvas.drawRoundRect(scratchRect, r * 0.32f, r * 0.32f, strokePaint)
        }
        if (editMode && item.id == selectedId) {
            scratchRect.set(cx - r - 8f, cy - r - 8f, cx + r + 8f, cy + r + 8f)
            canvas.drawRoundRect(scratchRect, r * 0.36f, r * 0.36f, editStroke)
        }
        if (cached.textSize <= 0f) {
            cached.textSize = if (cached.text.length > 1) r * 0.62f * 0.72f else r * 0.62f
        }
        textPaint.textSize = cached.textSize
        val offset = (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(cached.text, cx, cy - offset, textPaint)
    }

    private fun padRect(canvas: Canvas, cx: Float, cy: Float, half: Float, active: Boolean) {
        fillPaint.color = if (active) pressedFill else normalFill
        fillPaint.alpha = (150 * padItemOpacity).toInt()
        scratchRect.set(cx - half, cy - half, cx + half, cy + half)
        canvas.drawRoundRect(scratchRect, half * 0.4f, half * 0.4f, fillPaint)
        strokePaint.color = normalStroke
        strokePaint.alpha = (220 * padItemOpacity).toInt()
        canvas.drawRoundRect(scratchRect, half * 0.4f, half * 0.4f, strokePaint)
    }

    private var padItemOpacity = 1f

    private fun drawDirectionPad(
        canvas: Canvas,
        item: GameControlItem,
        cx: Float,
        cy: Float,
        r: Float,
        cached: CachedLabel
    ) {
        padItemOpacity = item.opacity
        val half = r * 0.42f
        val step = r * 0.92f
        padRect(canvas, cx, cy - step, half, padDirection == 1)
        padRect(canvas, cx, cy + step, half, padDirection == 2)
        padRect(canvas, cx - step, cy, half, padDirection == 3)
        padRect(canvas, cx + step, cy, half, padDirection == 4)
        padRect(canvas, cx, cy, half * 0.72f, false)
        if (editMode && item.id == selectedId) {
            val outer = step + half + 8f
            scratchRect.set(cx - outer, cy - outer, cx + outer, cy + outer)
            canvas.drawRoundRect(scratchRect, r * 0.36f, r * 0.36f, editStroke)
        }
        cached.textSize = r * 0.30f
        textPaint.textSize = cached.textSize
        val offset = (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(cached.text, cx, cy + step + half + r * 0.4f - offset, textPaint)
    }

    private fun drawJoystick(
        canvas: Canvas,
        item: GameControlItem,
        cx: Float,
        cy: Float,
        r: Float,
        cached: CachedLabel,
        pressed: Boolean
    ) {
        val outer = r * 1.18f
        fillPaint.color = if (pressed) pressedFill else normalFill
        fillPaint.alpha = (118 * item.opacity).toInt()
        canvas.drawCircle(cx, cy, outer, fillPaint)
        strokePaint.color = normalStroke
        strokePaint.alpha = (220 * item.opacity).toInt()
        canvas.drawCircle(cx, cy, outer, strokePaint)
        val knob = r * 0.44f
        val kx = cx + joystickX * r * 0.82f
        val ky = cy + joystickY * r * 0.82f
        fillPaint.alpha = (160 * item.opacity).toInt()
        canvas.drawCircle(kx, ky, knob, fillPaint)
        canvas.drawCircle(kx, ky, knob, strokePaint)
        if (editMode && item.id == selectedId) {
            canvas.drawCircle(cx, cy, outer + 8f, editStroke)
        }
        cached.textSize = r * 0.34f
        textPaint.textSize = cached.textSize
        val offset = (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(cached.text, cx, cy + outer + r * 0.48f - offset, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!inputEnabled) return false
        if (editMode) return handleEditTouch(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                val id = event.getPointerId(index)
                val x = event.getX(index)
                val y = event.getY(index)
                handler.removeCallbacks(gestureHoldTask)
                if (holdButton >= 0) {
                    listener?.onMouse(holdButton, false)
                    holdButton = -1
                }
                if (disableLeftTouch && x < width / 2f) return true
                if (hitItemBar(x, y)) {
                    val slot = itemBarSlot(x)
                    if (slot in 1..9) {
                        listener?.onKey(KeyEvent.KEYCODE_0 + slot, true)
                        listener?.onKey(KeyEvent.KEYCODE_0 + slot, false)
                    }
                    return true
                }
                if (!simultaneousControl && event.pointerCount > 1 && lookPointer == -1 &&
                    joystickPointer == -1 && padPointer == -1) return true
                val item = if (controlsVisible) findItem(x, y) else null
                when {
                    item?.joystick == true && item.directionStyle == 1 -> {
                        padPointer = id
                        padItemId = item.id
                        updateDirectionPad(item, x, y)
                    }
                    item?.joystick == true -> {
                        joystickPointer = id
                        joystickItemId = item.id
                        updateJoystick(item, x, y)
                    }
                    item != null -> {
                        pointerMap[id] = item.id
                        press(item, true)
                    }
                    lookPointer == -1 -> {
                        lookPointer = id
                        lastX = x
                        lastY = y
                        gestureDownTime = System.currentTimeMillis()
                        gestureDownX = x
                        gestureDownY = y
                        gestureGrabbing = listener?.isGrabbing() == true
                        if (!disableGesture && gestureGrabbing) {
                            handler.postDelayed(gestureHoldTask, GESTURE_HOLD_MS)
                        }
                        clickStartX = x
                        clickStartY = y
                        if (!gestureGrabbing) {
                            listener?.onCursorPosition(x, y)
                            if (mouseMoveMode == GameMenuOptions.MODE_SLIDE) listener?.onMouse(0, true)
                        }
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (index in 0 until event.pointerCount) {
                    val id = event.getPointerId(index)
                    if (id == padPointer) {
                        val item = items.firstOrNull { it.id == padItemId } ?: continue
                        updateDirectionPad(item, event.getX(index), event.getY(index))
                    } else if (id == joystickPointer) {
                        val item = items.firstOrNull { it.id == joystickItemId } ?: continue
                        updateJoystick(item, event.getX(index), event.getY(index))
                    } else if (id == lookPointer) {
                        val x = event.getX(index)
                        val y = event.getY(index)
                        if (!gestureGrabbing) {
                            // 指针模式：手指/鼠标指到哪，游戏光标就到哪。
                            listener?.onCursorPosition(x, y)
                            lastX = x
                            lastY = y
                        } else {
                            val dx = x - lastX
                            val dy = y - lastY
                            var scale = 1f
                            if (slideAcceleration) scale *= 1f + kotlin.math.min(kotlin.math.abs(dx) + kotlin.math.abs(dy), 80f) / 160f
                            if (distanceAcceleration) scale *= 1.15f
                            if (gestureMode == GameMenuOptions.GESTURE_FIGHT) scale *= 1.2f
                            listener?.onLook(dx * scale, dy * scale)
                            if (System.currentTimeMillis() - gestureDownTime < GESTURE_HOLD_MS &&
                                (kotlin.math.abs(dx) > 1f || kotlin.math.abs(dy) > 1f)) {
                                handler.removeCallbacks(gestureHoldTask)
                            }
                            lastX = x
                            lastY = y
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                val index = event.actionIndex
                val id = event.getPointerId(index)
                if (id == padPointer) {
                    releaseDirectionPad()
                    padPointer = -1
                    padItemId = null
                }
                if (id == joystickPointer) {
                    releaseJoystick()
                    joystickPointer = -1
                    joystickItemId = null
                }
                pointerMap.remove(id)?.let { itemId ->
                    if (pointerMap.values.count { it == itemId } == 0) {
                        items.firstOrNull { it.id == itemId }?.let { press(it, false) }
                    }
                }
                if (id == lookPointer) {
                    handler.removeCallbacks(gestureHoldTask)
                    val held = holdButton >= 0
                    if (held) {
                        listener?.onMouse(holdButton, false)
                        holdButton = -1
                    }
                    val shortTap = System.currentTimeMillis() - gestureDownTime <= 100 &&
                        kotlin.math.abs(event.getX(index) - gestureDownX) <= 10f &&
                        kotlin.math.abs(event.getY(index) - gestureDownY) <= 10f
                    if (gestureGrabbing) {
                        if (!disableGesture && shortTap && !held) {
                            val tap = if (gestureMode == GameMenuOptions.GESTURE_BUILD) 1 else 0
                            listener?.onMouse(tap, true)
                            listener?.onMouse(tap, false)
                        }
                    } else {
                        val upX = event.getX(index)
                        val upY = event.getY(index)
                        listener?.onCursorPosition(upX, upY)
                        if (mouseMoveMode == GameMenuOptions.MODE_SLIDE) {
                            if (!held) listener?.onMouse(0, false)
                        } else if (kotlin.math.abs(upX - clickStartX) < 12f &&
                            kotlin.math.abs(upY - clickStartY) < 12f
                        ) {
                            listener?.onMouse(0, true)
                            listener?.onMouse(0, false)
                        }
                        // 点击后游戏可能马上切换抓取状态，稍后重绘一次以隐藏/显示指针。
                        postDelayed({ invalidate() }, 160)
                    }
                    lookPointer = -1
                }
                if (event.actionMasked == MotionEvent.ACTION_CANCEL) releaseAll()
            }
        }
        return true
    }

    private fun updateDirectionPad(item: GameControlItem, x: Float, y: Float) {
        val dx = x - item.x * width
        val dy = y - item.y * height
        val threshold = radius(item) * 0.35f
        val dir = if (kotlin.math.abs(dx) < threshold && kotlin.math.abs(dy) < threshold) 0
            else if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                if (dx > 0f) 4 else 3
            } else {
                if (dy > 0f) 2 else 1
            }
        if (dir != padDirection) {
            padDirection = dir
            setJoystickKey(KeyEvent.KEYCODE_W, dir == 1)
            setJoystickKey(KeyEvent.KEYCODE_S, dir == 2)
            setJoystickKey(KeyEvent.KEYCODE_A, dir == 3)
            setJoystickKey(KeyEvent.KEYCODE_D, dir == 4)
            invalidate()
        }
    }

    private fun releaseDirectionPad() {
        joystickKeys.toList().forEach { listener?.onKey(it, false) }
        joystickKeys.clear()
        padDirection = 0
        invalidate()
    }

    private fun updateJoystick(item: GameControlItem, x: Float, y: Float) {
        val cx = item.x * width
        val cy = item.y * height
        val limit = radius(item) * 0.82f
        var dx = x - cx
        var dy = y - cy
        val distance = hypot(dx, dy)
        if (distance > limit && distance > 0f) {
            dx = dx / distance * limit
            dy = dy / distance * limit
        }
        joystickX = (dx / limit).coerceIn(-1f, 1f)
        joystickY = (dy / limit).coerceIn(-1f, 1f)
        val dead = 0.26f
        setJoystickKey(KeyEvent.KEYCODE_W, joystickY < -dead)
        setJoystickKey(KeyEvent.KEYCODE_S, joystickY > dead)
        setJoystickKey(KeyEvent.KEYCODE_A, joystickX < -dead)
        setJoystickKey(KeyEvent.KEYCODE_D, joystickX > dead)
        invalidate()
    }

    private fun setJoystickKey(keyCode: Int, down: Boolean) {
        val changed = if (down) joystickKeys.add(keyCode) else joystickKeys.remove(keyCode)
        if (changed) listener?.onKey(keyCode, down)
    }

    private fun releaseJoystick() {
        joystickKeys.toList().forEach { listener?.onKey(it, false) }
        joystickKeys.clear()
        joystickX = 0f
        joystickY = 0f
        invalidate()
    }

    private fun press(item: GameControlItem, down: Boolean) {
        if (item.chat) {
            if (down) listener?.onChat()
            return
        }
        if (item.command) {
            if (down) listener?.onCommand()
            return
        }
        if (item.keyboard) {
            if (down) listener?.onKeyboard()
            return
        }
        if (down) {
            if (pressedIds.add(item.id)) {
                startRepeat(item)
                sendItem(item, true)
            }
        } else {
            if (pressedIds.remove(item.id)) {
                stopRepeat()
                sendItem(item, false)
            }
        }
    }

    private fun sendItem(item: GameControlItem, down: Boolean) {
        if (item.isMouse) {
            listener?.onMouse(item.mouseButton, down)
        } else if (item.keyCode != KeyEvent.KEYCODE_UNKNOWN) {
            listener?.onKey(item.keyCode, down)
        }
    }

    private fun tapOnce(item: GameControlItem) {
        if (item.isMouse) {
            listener?.onMouse(item.mouseButton, true)
            listener?.onMouse(item.mouseButton, false)
        } else if (item.keyCode != KeyEvent.KEYCODE_UNKNOWN) {
            listener?.onKey(item.keyCode, true)
            listener?.onKey(item.keyCode, false)
        }
    }

    private fun startRepeat(item: GameControlItem) {
        stopRepeat()
        if (!item.repeat) return
        repeatItem = item
        handler.postDelayed(repeatTask, REPEAT_INTERVAL)
    }

    private fun stopRepeat() {
        handler.removeCallbacks(repeatTask)
        repeatItem = null
    }

    private fun cancelEditDrag() {
        editPointer = -1
        handler.removeCallbacks(longPressTask)
    }

    private fun handleEditTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                handler.removeCallbacks(longPressTask)
                longPressFired = false
                editHistoryPushed = false
                val x = event.x
                val y = event.y
                val item = findItem(x, y)
                selectedId = item?.id
                onSelectionChanged?.invoke()
                if (item != null) {
                    editPointer = event.getPointerId(0)
                    editDownX = x
                    editDownY = y
                    editStartX = item.x
                    editStartY = item.y
                    handler.postDelayed(longPressTask, LONG_PRESS_MS)
                }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (longPressFired) return true
                val item = selected() ?: return true
                val index = event.findPointerIndex(editPointer)
                if (index < 0) return true
                val dx = event.getX(index) - editDownX
                val dy = event.getY(index) - editDownY
                if (hypot(dx, dy) > 8f * resources.displayMetrics.density) {
                    handler.removeCallbacks(longPressTask)
                    if (!editHistoryPushed) {
                        pushHistory()
                        editHistoryPushed = true
                    }
                }
                item.x = (editStartX + dx / width).coerceIn(BOUND_X, 1f - BOUND_X)
                item.y = (editStartY + dy / height).coerceIn(BOUND_Y, 1f - BOUND_Y)
                if (autoFit) snapItem(item)
                onEdited?.invoke()
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressTask)
                editPointer = -1
                invalidate()
            }
        }
        return true
    }

    private fun snapItem(item: GameControlItem) {
        val threshold = (autoFitDist + 8f) * resources.displayMetrics.density / width
        val candidates = items.filter {
            it.id != item.id && it.visible &&
                (crossGroupEdit || (it.group == item.group && it.joystick == item.joystick))
        }
            .let { all -> if (snapAdjacentOnly) all.filter { kotlin.math.abs(it.x - item.x) < threshold * 3 || kotlin.math.abs(it.y - item.y) < threshold * 3 } else all }
        candidates.firstOrNull { kotlin.math.abs(it.x - item.x) < threshold }?.let { item.x = it.x }
        candidates.firstOrNull { kotlin.math.abs(it.y - item.y) < threshold }?.let { item.y = it.y }
    }

    private fun findItem(x: Float, y: Float): GameControlItem? {
        var best: GameControlItem? = null
        var bestDist = Float.MAX_VALUE
        for (item in items) {
            if (!item.visible) continue
            val dist = hypot(x - item.x * width, y - item.y * height)
            val hit = radius(item) * (if (item.joystick && item.directionStyle == 1) 1.6f else 1.15f)
            if (dist <= hit && dist < bestDist) {
                best = item
                bestDist = dist
            }
        }
        return best
    }

    companion object {
        private const val LONG_PRESS_MS = 500L
        private const val GESTURE_HOLD_MS = 400L
        private const val REPEAT_INTERVAL = 300L
        private const val BOUND_X = 0.04f
        private const val BOUND_Y = 0.05f
    }
}
