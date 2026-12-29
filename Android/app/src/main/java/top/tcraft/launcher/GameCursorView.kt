package top.tcraft.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Small dedicated overlay for the virtual mouse pointer.
 * Keeping the cursor in its own tiny View avoids invalidating the whole
 * full-screen control overlay on every touch/mouse move.
 */
class GameCursorView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private var cursorSize = 11.5f * d
    private val padding = ceil(3f * d)
    var viewSize: Int = ceil(cursorSize * 1.15f + padding * 2f).toInt().coerceAtLeast(1)
        private set
    private var pointerEnabled = true
    private var offsetX = 0f
    private var offsetY = 0f
    private var hotspotOffset = 0f
    private var hasPosition = false
    private var lastX = 0f
    private var lastY = 0f

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(110, 0, 0, 0)
        style = Paint.Style.FILL
    }
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 0, 0, 0)
        style = Paint.Style.STROKE
        strokeWidth = 2.0f * d
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val path = Path()
    private var cursorVisible = false

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        setBackgroundColor(Color.TRANSPARENT)
        rebuildPath()
        visibility = View.INVISIBLE
    }

    private fun rebuildPath() {
        val x = padding
        val y = padding
        val s = cursorSize
        path.reset()
        path.apply {
            moveTo(x, y)
            lineTo(x, y + s)
            lineTo(x + s * 0.27f, y + s * 0.75f)
            lineTo(x + s * 0.46f, y + s * 1.04f)
            lineTo(x + s * 0.64f, y + s * 0.96f)
            lineTo(x + s * 0.45f, y + s * 0.69f)
            lineTo(x + s * 0.78f, y + s * 0.69f)
            close()
        }
    }

    // Match ZL2's virtual pointer: shown by default on touch devices, hidden
    // when a physical mouse takes over. Size and offsets follow menu options.
    fun applySettings(context: Context) {
        pointerEnabled = !GameMenuOptions.bool(context, GameMenuOptions.PHYSICAL_MOUSE)
        val size = GameMenuOptions.int(context, GameMenuOptions.MOUSE_SIZE, 15).coerceIn(5, 60)
        cursorSize = size * d
        offsetX = GameMenuOptions.int(context, GameMenuOptions.MOUSE_OFFSET_X).coerceIn(-100, 100) * d
        offsetY = GameMenuOptions.int(context, GameMenuOptions.MOUSE_OFFSET_Y).coerceIn(-100, 100) * d
        hotspotOffset = cursorSize *
            GameMenuOptions.int(context, GameMenuOptions.CURSOR_OFFSET).coerceIn(-50, 50) / 100f
        viewSize = ceil(cursorSize * 1.15f + padding * 2f).toInt().coerceAtLeast(1)
        rebuildPath()
        (layoutParams as? FrameLayout.LayoutParams)?.let { params ->
            if (params.width != viewSize || params.height != viewSize) {
                params.width = viewSize
                params.height = viewSize
                layoutParams = params
            }
        }
        if (hasPosition) applyTranslation()
        when {
            !pointerEnabled && cursorVisible -> {
                cursorVisible = false
                visibility = View.INVISIBLE
            }
            pointerEnabled && hasPosition && !cursorVisible -> {
                cursorVisible = true
                visibility = View.VISIBLE
            }
        }
        requestLayout()
        invalidate()
    }

    private fun applyTranslation() {
        translationX = lastX - padding + offsetX + hotspotOffset
        translationY = lastY - padding + offsetY + hotspotOffset
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(viewSize, viewSize)
    }

    fun setCursor(x: Float, y: Float, visible: Boolean) {
        val targetVisible = visible && pointerEnabled
        var changed = false
        if (cursorVisible != targetVisible) {
            cursorVisible = targetVisible
            visibility = if (cursorVisible) View.VISIBLE else View.INVISIBLE
            changed = true
        }
        // Hiding must not reset the remembered position to top-left.
        if (!targetVisible) {
            if (changed) invalidate()
            return
        }
        lastX = x
        lastY = y
        hasPosition = true
        val targetTx = x - padding + offsetX + hotspotOffset
        val targetTy = y - padding + offsetY + hotspotOffset
        if (abs(translationX - targetTx) > 0.1f) {
            translationX = targetTx
            changed = true
        }
        if (abs(translationY - targetTy) > 0.1f) {
            translationY = targetTy
            changed = true
        }
        if (cursorVisible && changed) invalidate()
    }

    fun syncVisibility() {
        // Do not flash the pointer at the top-left before any position exists.
        val targetVisible = pointerEnabled && hasPosition
        if (cursorVisible == targetVisible) return
        cursorVisible = targetVisible
        visibility = if (cursorVisible) View.VISIBLE else View.INVISIBLE
        if (cursorVisible) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!cursorVisible) return
        canvas.save()
        canvas.translate(0.8f * d, 1.2f * d)
        canvas.drawPath(path, shadowPaint)
        canvas.restore()
        canvas.drawPath(path, outlinePaint)
        canvas.drawPath(path, fillPaint)
    }
}