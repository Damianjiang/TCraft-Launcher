package top.tcraft.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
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
        fun onChat()
        fun onCommand()
        fun onExit()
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

    private var instanceName = ""
    private var items: MutableList<GameControlItem> = ControlLayoutStore.defaults()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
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

    private val handler = Handler(Looper.getMainLooper())
    private var repeatItem: GameControlItem? = null
    private val repeatTask = object : Runnable {
        override fun run() {
            val target = repeatItem ?: return
            tapOnce(target)
            handler.postDelayed(this, REPEAT_INTERVAL)
        }
    }

    fun bind(name: String) {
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

    private fun loadBoundScheme(name: String): MutableList<GameControlItem> {
        val schemeId = ControlSchemeStore.resolveId(context, name)
        ControlSchemeStore.load(context, schemeId)?.let { return it.items }
        ControlSchemeStore.migrateLegacy(context, name)?.let { return it.items }
        return ControlLayoutStore.load(context, name)
    }

    fun save() {
        if (instanceName.isBlank()) return
        // In-game edits follow the effective scheme: an instance-bound one, or global.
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
        releaseJoystick()
        lookPointer = -1
    }

    fun resetLayout() {
        items = ControlLayoutStore.defaults()
        selectedId = null
        clearCache()
        onEdited?.invoke()
        invalidate()
    }

    fun addItem(item: GameControlItem) {
        items.add(item)
        selectedId = item.id
        clearCache()
        onEdited?.invoke()
        invalidate()
    }

    fun removeSelected() {
        val id = selectedId ?: return
        items.removeAll { it.id == id }
        pressedIds.remove(id)
        selectedId = null
        clearCache()
        onEdited?.invoke()
        invalidate()
    }

    fun scaleSelected(factor: Float) {
        val item = selected() ?: return
        item.size = (item.size * factor).coerceIn(0.6f, 1.8f)
        clearCache()
        onEdited?.invoke()
        invalidate()
    }

    fun selected(): GameControlItem? = items.firstOrNull { it.id == selectedId }

    fun selectedLabel(): String = selected()?.label.orEmpty()

    fun selectedOpacity(): Float = selected()?.opacity ?: 1f

    fun setSelectedOpacity(value: Float) {
        selected()?.opacity = value.coerceIn(0.3f, 1f)
        onEdited?.invoke()
        invalidate()
    }

    fun selectedRepeat(): Boolean = selected()?.repeat ?: false

    fun setSelectedRepeat(value: Boolean) {
        selected()?.repeat = value
        onEdited?.invoke()
        invalidate()
    }

    fun rebindSelected(option: ControlOption) {
        val item = selected() ?: return
        item.keyCode = option.keyCode
        item.mouseButton = option.mouseButton
        item.chat = option.chat
        item.command = option.command
        item.joystick = option.joystick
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
        30f * resources.displayMetrics.density * item.size

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!controlsVisible) return
        if (Lang.version != cachedLangVersion) clearCache()
        items.forEach { item ->
            if (!item.visible) return@forEach
            val cx = item.x * width
            val cy = item.y * height
            val r = radius(item)
            val cached = labelCache.getOrPut(item.id) { CachedLabel(Lang.translate(item.label), 0f) }
            val pressed = pressedIds.contains(item.id)
            if (item.joystick) {
                drawJoystick(canvas, item, cx, cy, r, cached, pressed)
            } else {
                drawButton(canvas, item, cx, cy, r, cached, pressed)
            }
        }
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
        canvas.drawRoundRect(scratchRect, r * 0.32f, r * 0.32f, fillPaint)
        strokePaint.color = normalStroke
        strokePaint.alpha = (220 * item.opacity).toInt()
        canvas.drawRoundRect(scratchRect, r * 0.32f, r * 0.32f, strokePaint)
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
                val item = if (controlsVisible) findItem(x, y) else null
                when {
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
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (index in 0 until event.pointerCount) {
                    val id = event.getPointerId(index)
                    if (id == joystickPointer) {
                        val item = items.firstOrNull { it.id == joystickItemId } ?: continue
                        updateJoystick(item, event.getX(index), event.getY(index))
                    } else if (id == lookPointer) {
                        val x = event.getX(index)
                        val y = event.getY(index)
                        listener?.onLook(x - lastX, y - lastY)
                        lastX = x
                        lastY = y
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                val index = event.actionIndex
                val id = event.getPointerId(index)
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
                if (id == lookPointer) lookPointer = -1
                if (event.actionMasked == MotionEvent.ACTION_CANCEL) releaseAll()
            }
        }
        return true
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

    private fun handleEditTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val x = event.x
                val y = event.y
                val item = findItem(x, y)
                selectedId = item?.id
                if (item != null) {
                    editPointer = event.getPointerId(0)
                    editDownX = x
                    editDownY = y
                    editStartX = item.x
                    editStartY = item.y
                }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val item = selected() ?: return true
                val index = event.findPointerIndex(editPointer)
                if (index < 0) return true
                val dx = event.getX(index) - editDownX
                val dy = event.getY(index) - editDownY
                item.x = (editStartX + dx / width).coerceIn(BOUND_X, 1f - BOUND_X)
                item.y = (editStartY + dy / height).coerceIn(BOUND_Y, 1f - BOUND_Y)
                onEdited?.invoke()
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                editPointer = -1
                invalidate()
            }
        }
        return true
    }

    private fun findItem(x: Float, y: Float): GameControlItem? {
        var best: GameControlItem? = null
        var bestDist = Float.MAX_VALUE
        for (item in items) {
            if (!item.visible) continue
            val dist = hypot(x - item.x * width, y - item.y * height)
            if (dist <= radius(item) * 1.15f && dist < bestDist) {
                best = item
                bestDist = dist
            }
        }
        return best
    }

    companion object {
        private const val REPEAT_INTERVAL = 300L
        private const val BOUND_X = 0.04f
        private const val BOUND_Y = 0.05f
    }
}
