package top.tcraft.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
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
        fun onExit()
    }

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
    // Reserved extension callback, assigned by future callers.
    var onEdited: (() -> Unit)? = null

    private var instanceName = ""
    private var items: MutableList<GameControlItem> = ControlLayoutStore.defaults()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(118, 18, 20, 16)
        style = Paint.Style.FILL
    }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 214, 190, 134)
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
    }
    private val editStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(214, 190, 134)
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 248, 230)
        textAlign = Paint.Align.CENTER
        textSize = 30f
        isFakeBoldText = true
        setShadowLayer(4f, 0f, 2f, Color.argb(180, 0, 0, 0))
    }

    private val pointerButton = HashMap<Int, String>()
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

    fun bind(name: String) {
        if (instanceName == name && items.isNotEmpty()) return
        instanceName = name
        Thread {
            val loaded = ControlLayoutStore.load(context, name)
            post {
                items = loaded
                selectedId = null
                invalidate()
            }
        }.apply { isDaemon = true; this.name = "tcraft-layout" }.start()
    }

    fun save() {
        if (instanceName.isBlank()) return
        ControlLayoutStore.save(context, instanceName, items)
    }

    fun releaseAll() {
        pointerButton.values.distinct().forEach { itemId ->
            items.firstOrNull { it.id == itemId }?.let { press(it, false) }
        }
        pointerButton.clear()
        releaseJoystick()
        lookPointer = -1
    }

    fun resetLayout() {
        items = ControlLayoutStore.defaults()
        selectedId = null
        onEdited?.invoke()
        invalidate()
    }

    fun addItem(item: GameControlItem) {
        items.add(item)
        selectedId = item.id
        onEdited?.invoke()
        invalidate()
    }

    fun removeSelected() {
        val id = selectedId ?: return
        items.removeAll { it.id == id }
        selectedId = null
        onEdited?.invoke()
        invalidate()
    }

    fun scaleSelected(factor: Float) {
        val item = selected() ?: return
        item.size = (item.size * factor).coerceIn(0.6f, 1.8f)
        onEdited?.invoke()
        invalidate()
    }

    fun selectedLabel(): String = selected()?.label.orEmpty()

    private fun selected(): GameControlItem? = items.firstOrNull { it.id == selectedId }

    private fun radius(item: GameControlItem): Float =
        30f * resources.displayMetrics.density * item.size

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!controlsVisible) return
        items.forEach { item ->
            if (!item.visible) return@forEach
            val cx = item.x * width
            val cy = item.y * height
            val r = radius(item)
            if (item.joystick) {
                val outer = r * 1.18f
                canvas.drawCircle(cx, cy, outer, fill)
                canvas.drawCircle(cx, cy, outer, stroke)
                val knob = r * 0.44f
                val kx = cx + joystickX * r * 0.82f
                val ky = cy + joystickY * r * 0.82f
                canvas.drawCircle(kx, ky, knob, fill)
                canvas.drawCircle(kx, ky, knob, stroke)
                if (editMode && item.id == selectedId) {
                    canvas.drawCircle(cx, cy, outer + 8f, editStroke)
                }
                text.textSize = r * 0.34f
                val offset = (text.descent() + text.ascent()) / 2f
                canvas.drawText(Lang.translate("移动"), cx, cy + outer + r * 0.48f - offset, text)
                return@forEach
            }
            canvas.drawCircle(cx, cy, r, fill)
            canvas.drawCircle(cx, cy, r, stroke)
            if (editMode && item.id == selectedId) {
                canvas.drawCircle(cx, cy, r + 8f, editStroke)
            }
            val base = r * 0.62f
            text.textSize = if (item.label.length > 1) base * 0.72f else base
            val offset = (text.descent() + text.ascent()) / 2f
            canvas.drawText(Lang.translate(item.label), cx, cy - offset, text)
        }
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
                if (item?.joystick == true) {
                    joystickPointer = id
                    joystickItemId = item.id
                    updateJoystick(item, x, y)
                } else if (item != null) {
                    pointerButton[id] = item.id
                    press(item, true)
                } else {
                    lookPointer = id
                    lastX = x
                    lastY = y
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (index in 0 until event.pointerCount) {
                    val id = event.getPointerId(index)
                    if (id == joystickPointer) {
                        val item = items.firstOrNull { it.id == joystickItemId } ?: continue
                        updateJoystick(item, event.getX(index), event.getY(index))
                    } else if (id == lookPointer && pointerButton[id] == null) {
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
                pointerButton.remove(id)?.let { itemId ->
                    items.firstOrNull { it.id == itemId }?.let { press(it, false) }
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
                item.x = (editStartX + dx / width).coerceIn(0.03f, 0.97f)
                item.y = (editStartY + dy / height).coerceIn(0.03f, 0.97f)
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

    private fun press(item: GameControlItem, down: Boolean) {
        if (item.chat) {
            if (down) listener?.onChat()
            return
        }
        if (item.isMouse) listener?.onMouse(item.mouseButton, down)
        else if (item.keyCode != KeyEvent.KEYCODE_UNKNOWN) listener?.onKey(item.keyCode, down)
    }
}
