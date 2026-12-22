package top.tcraft.launcher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.PathParser
import androidx.compose.ui.graphics.toArgb
import top.tcraft.launcher.ui.theme.TclColors
import kotlin.math.min

class GameLaunchOverlay(context: Context) : FrameLayout(context) {
    private val panel = FrameLayout(context)
    private val content = LinearLayout(context)
    private val title = TextView(context)
    private val pickaxe = PickaxeView(context)
    private val nameView = TextView(context)
    private val progress = ProgressView(context)
    private val stageValue = TextView(context)
    private val accountValue = TextView(context)
    private val percentValue = TextView(context)
    private val hintText = TextView(context)
    private val cancelButton = TextView(context)

    private var progressAnimator: ValueAnimator? = null
    private var shown = false
    private var shownAt = 0L
    private var state = State.HIDDEN
    private val hideHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var pendingHide: Runnable? = null
    private var pendingForceReveal: Runnable? = null

    // The pickaxe must stay visible for at least this long even if the JVM exits early.
    private val minShowMs = 1200L
    private val forceRevealMs = 10000L

    private enum class State { HIDDEN, WAITING, FAILURE, FINISHED }

    var onCancel: (() -> Unit)? = null
    var onForceReveal: (() -> Unit)? = null

    init {
        setBackgroundColor(Color.argb(64, 0, 0, 0))
        isClickable = true
        panel.setBackgroundColor(TclColors.DialogBg.toArgb())
        panel.elevation = dp(26f).toFloat()
        panel.clipChildren = true
        val panelParams = LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START or Gravity.CENTER_VERTICAL)
        addView(panel, panelParams)

        val scroll = ScrollView(context).apply {
            isFillViewport = true
            overScrollMode = OVER_SCROLL_NEVER
            setPadding(dp(26f), dp(22f), dp(26f), dp(20f))
            clipToPadding = false
        }
        panel.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        content.orientation = LinearLayout.VERTICAL
        scroll.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        title.text = Lang.translate("正在启动游戏")
        title.setTextColor(TclColors.Accent.toArgb())
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
        title.typeface = Typeface.DEFAULT_BOLD
        content.addView(title, linearParams(matchWidth = true))

        val line = View(context).apply { setBackgroundColor(TclColors.Accent.copy(alpha = 0.35f).toArgb()) }
        val lineParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2f))
        lineParams.topMargin = dp(6f)
        content.addView(line, lineParams)

        val pickaxeParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(96f))
        pickaxeParams.topMargin = dp(8f)
        content.addView(pickaxe, pickaxeParams)

        nameView.setTextColor(TclColors.TextSecondary.toArgb())
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        nameView.gravity = Gravity.CENTER
        nameView.maxLines = 1
        val nameParams = linearParams(matchWidth = true)
        nameParams.topMargin = dp(2f)
        content.addView(nameView, nameParams)

        val progressParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10f))
        progressParams.topMargin = dp(16f)
        content.addView(progress, progressParams)

        val info = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val infoParams = linearParams(matchWidth = true)
        infoParams.topMargin = dp(12f)
        content.addView(info, infoParams)
        info.addView(infoRow("当前步骤", stageValue), linearParams(matchWidth = true))
        info.addView(infoRow("登录方式", accountValue), topParams(5f))
        info.addView(infoRow("启动进度", percentValue), topParams(5f))

        val hint = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11f), dp(11f), dp(11f), dp(10f))
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke(dp(1f), TclColors.Line.copy(alpha = 0.65f).toArgb())
                cornerRadius = dp(3f).toFloat()
            }
        }
        val hintParams = linearParams(matchWidth = true)
        hintParams.topMargin = dp(14f)
        content.addView(hint, hintParams)
        val hintTitle = TextView(context).apply {
            text = Lang.translate("你知道吗")
            setTextColor(TclColors.TextTertiary.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        }
        hint.addView(hintTitle, linearParams(matchWidth = true))
        hintText.setTextColor(TclColors.Text.toArgb())
        hintText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        hintText.alpha = 0.9f
        val hintTextParams = linearParams(matchWidth = true)
        hintTextParams.topMargin = dp(3f)
        hint.addView(hintText, hintTextParams)

        cancelButton.text = Lang.translate("取消")
        cancelButton.gravity = Gravity.CENTER
        cancelButton.setTextColor(TclColors.Text.toArgb())
        cancelButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        cancelButton.setPadding(dp(12f), dp(7f), dp(12f), dp(7f))
        cancelButton.background = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            setStroke(dp(1f), TclColors.Line.toArgb())
            cornerRadius = dp(3f).toFloat()
        }
        cancelButton.setOnClickListener { onCancel?.invoke() }
        val cancelParams = LinearLayout.LayoutParams(dp(96f), dp(36f))
        cancelParams.gravity = Gravity.END
        cancelParams.topMargin = dp(16f)
        content.addView(cancelButton, cancelParams)

        stageValue.text = Lang.translate("准备启动")
        accountValue.text = AccountStore.current?.let {
            Lang.translate(if (it.userType == "microsoft") "微软登录" else "离线登录")
        } ?: Lang.translate("离线登录")
        percentValue.text = "0 %"
        hintText.text = Lang.translate(HINTS.random())
        progress.setProgress(0f)
    }

    fun bind(instanceName: String) {
        nameView.text = if (instanceName.isBlank()) Lang.translate("未选择版本") else instanceName
    }

    fun showPanel() {
        if (shown) return
        shown = true
        state = State.WAITING
        shownAt = System.currentTimeMillis()
        visibility = VISIBLE
        alpha = 1f
        bringToFront()
        val targetWidth = min(dp(364f), (resources.displayMetrics.widthPixels * 0.92f).toInt())
        content.alpha = 0f
        content.scaleX = 0.8f
        content.scaleY = 0.8f
        val widthAnimator = ValueAnimator.ofInt(0, targetWidth).apply {
            duration = 190
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                panel.layoutParams = (panel.layoutParams as LayoutParams).also { params -> params.width = it.animatedValue as Int }
                panel.requestLayout()
            }
        }
        widthAnimator.start()
        content.animate().alpha(1f).setStartDelay(100).setDuration(150)
            .setInterpolator(DecelerateInterpolator()).start()
        content.animate().scaleX(1f).scaleY(1f).setStartDelay(100).setDuration(500)
            .setInterpolator(OvershootInterpolator(1.2f)).start()
        pickaxe.start()
        startProgress()
        val force = Runnable {
            pendingForceReveal = null
            if (state != State.WAITING) return@Runnable
            onForceReveal?.invoke()
            runFinish()
        }
        pendingForceReveal = force
        hideHandler.postDelayed(force, forceRevealMs)
    }

    fun markFailure(stage: String) {
        if (state == State.HIDDEN || state == State.FINISHED) return
        state = State.FAILURE
        cancelForceReveal()
        pendingHide?.let { hideHandler.removeCallbacks(it) }
        pendingHide = null
        progressAnimator?.cancel()
        progress.setProgress(1f)
        title.setTextColor(Color.rgb(235, 120, 110))
        stageValue.text = stage
        percentValue.text = "—"
        pickaxe.stop()
    }

    fun setProgressVisible(value: Boolean) {
        progress.visibility = if (value) View.VISIBLE else View.GONE
        percentValue.visibility = if (value) View.VISIBLE else View.GONE
    }

    fun setStage(text: String, progressValue: Float = -1f) {
        stageValue.text = text
        if (progressValue >= 0f) progress.setProgress(progressValue.coerceIn(0f, 1f))
    }

    fun finish() {
        if (state != State.WAITING) return
        cancelForceReveal()
        val remain = minShowMs - (System.currentTimeMillis() - shownAt)
        if (remain > 0) {
            val token = Runnable { runFinish() }
            pendingHide = token
            hideHandler.postDelayed(token, remain)
        } else {
            runFinish()
        }
    }

    private fun runFinish() {
        if (state == State.FINISHED) return
        state = State.FINISHED
        pendingHide = null
        cancelForceReveal()
        setStage(Lang.translate("游戏窗口已打开"), 1f)
        percentValue.text = "100 %"
        progressAnimator?.cancel()
        animate().alpha(0f).setDuration(180).start()
        content.animate().alpha(0f).setDuration(80).start()
        content.animate().scaleX(0.8f).scaleY(0.8f).setDuration(150)
            .setInterpolator(DecelerateInterpolator()).start()
        val from = panel.width
        ValueAnimator.ofInt(from, 0).apply {
            duration = 240
            interpolator = android.view.animation.AccelerateInterpolator()
            addUpdateListener {
                panel.layoutParams = (panel.layoutParams as LayoutParams).also { params ->
                    params.width = it.animatedValue as Int
                }
                panel.requestLayout()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    visibility = GONE
                    pickaxe.stop()
                }
            })
            start()
        }
    }

    fun hideNow() {
        cancelForceReveal()
        pendingHide?.let { hideHandler.removeCallbacks(it) }
        pendingHide = null
        if (shownAt > 0L) {
            val remain = minShowMs - (System.currentTimeMillis() - shownAt)
            if (remain > 0) {
                val token = Runnable { hideNow() }
                pendingHide = token
                hideHandler.postDelayed(token, remain)
                return
            }
        }
        state = State.FINISHED
        visibility = GONE
        pickaxe.stop()
        progressAnimator?.cancel()
    }

    private fun cancelForceReveal() {
        pendingForceReveal?.let { hideHandler.removeCallbacks(it) }
        pendingForceReveal = null
    }

    fun release() {
        cancelForceReveal()
        pendingHide?.let { hideHandler.removeCallbacks(it) }
        pendingHide = null
        progressAnimator?.cancel()
        pickaxe.stop()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        release()
    }

    private fun startProgress() {
        progressAnimator?.cancel()
        hideHandler.postDelayed(Runnable {
            if (state != State.WAITING) return@Runnable
            progressAnimator = ValueAnimator.ofFloat(0.03f, 0.9f).apply {
                duration = 90000
                interpolator = DecelerateInterpolator(1.6f)
                addUpdateListener {
                    val value = it.animatedValue as Float
                    progress.setProgress(value)
                    percentValue.text = "${(value * 100).toInt()} %"
                }
                start()
            }
        }, 350L)
    }

    private fun infoRow(label: String, value: TextView): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val key = TextView(context).apply {
            text = Lang.translate(label)
            setTextColor(TclColors.TextTertiary.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        }
        row.addView(key, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        value.setTextColor(TclColors.Text.toArgb())
        value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        value.gravity = Gravity.END
        row.addView(value, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return row
    }

    private fun linearParams(matchWidth: Boolean = false): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            if (matchWidth) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

    private fun topParams(top: Float): LinearLayout.LayoutParams = linearParams(matchWidth = true).apply {
        topMargin = dp(top)
    }

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()

    private class ProgressView(context: Context) : View(context) {
        private val track = Paint(Paint.ANTI_ALIAS_FLAG)
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private var progress = 0f

        init {
            track.color = TclColors.Line.copy(alpha = 0.35f).toArgb()
            fill.shader = LinearGradient(
                0f, 0f, 1f, 0f,
                intArrayOf(TclColors.AccentLight.toArgb(), TclColors.Accent.toArgb()),
                floatArrayOf(0f, 0.6f),
                Shader.TileMode.CLAMP
            )
        }

        fun setProgress(value: Float) {
            progress = value.coerceIn(0f, 1f)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val h = resources.displayMetrics.density * 4f
            val top = (height - h) / 2f
            canvas.drawRect(0f, top, width.toFloat(), top + h, track)
            if (progress > 0f) {
                fill.shader?.setLocalMatrix(android.graphics.Matrix().apply {
                    setScale(width.toFloat(), 1f)
                })
                canvas.drawRect(0f, top, width * progress, top + h, fill)
            }
        }
    }

    private class PickaxeView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = TclColors.Accent.toArgb()
        }
        private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = TclColors.Accent.toArgb()
        }
        private val path: Path = PathParser.createPathFromPathData(PickaxeStage.PATH) ?: Path()
        private val bounds = boundsOf(path)
        private val glyphScale = PickaxeStage.GLYPH_H / bounds.height().coerceAtLeast(1f)
        private val shard = Path()
        private val animator = ValueAnimator.ofFloat(0f, PickaxeStage.CYCLE_MS).apply {
            duration = PickaxeStage.CYCLE_MS.toLong()
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener { invalidate() }
        }

        private var wantRun = false

        fun start() {
            wantRun = true
            applyRun()
        }

        fun stop() {
            wantRun = false
            applyRun()
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            applyRun()
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            applyRun()
        }

        override fun onVisibilityChanged(changedView: View, visibility: Int) {
            super.onVisibilityChanged(changedView, visibility)
            applyRun()
        }

        private fun applyRun() {
            if (wantRun && isAttachedToWindow && visibility == VISIBLE) {
                if (!animator.isStarted) animator.start()
            } else {
                animator.cancel()
            }
        }

        override fun onDraw(canvas: Canvas) {
            if (height <= 0 || width <= 0) return
            val t = animator.animatedValue as? Float ?: 0f
            val angle = PickaxeStage.angleAt(t)
            val debris = PickaxeStage.debrisAt(t)
            val flash = PickaxeStage.flashAt(t)

            val k = (height - 2f) / PickaxeStage.H
            val stageW = PickaxeStage.W * k
            val stageH = PickaxeStage.H * k
            val left = (width - stageW) / 2f
            val top = (height - stageH) / 2f
            canvas.save()
            canvas.translate(left, top)
            canvas.scale(k, k)
            canvas.clipRect(0f, 0f, PickaxeStage.W, PickaxeStage.H)

            val groundY = PickaxeStage.GROUND_Y
            paint.strokeWidth = 1.1f
            paint.alpha = 72
            canvas.drawLine(
                PickaxeStage.GROUND_X0 + 5f, groundY + 3.2f,
                PickaxeStage.GROUND_X1 - 6f, groundY + 3.2f, paint
            )
            paint.alpha = 255
            paint.strokeWidth = 2.2f
            canvas.drawLine(PickaxeStage.GROUND_X0, groundY, PickaxeStage.GROUND_X1, groundY, paint)
            if (flash > 0.01f) {
                paint.strokeWidth = 2.2f + 2.4f * flash
                canvas.drawLine(
                    PickaxeStage.IMPACT_X - 4.5f, groundY,
                    PickaxeStage.IMPACT_X + 4.5f, groundY, paint
                )
                paint.strokeWidth = 2.2f
            }

            if (debris > 0.02f) drawDebris(canvas, debris)

            val glyphSave = canvas.save()
            canvas.clipRect(0f, 0f, PickaxeStage.W, PickaxeStage.GROUND_Y)
            canvas.rotate(angle, PickaxeStage.PIVOT_X, PickaxeStage.PIVOT_Y)
            canvas.translate(
                PickaxeStage.GLYPH_CX - bounds.centerX() * glyphScale,
                PickaxeStage.GLYPH_CY - bounds.centerY() * glyphScale
            )
            canvas.scale(glyphScale, glyphScale)
            paint.strokeWidth = 2.2f / glyphScale
            canvas.drawPath(path, paint)
            canvas.restoreToCount(glyphSave)

            canvas.restore()
        }

        private fun drawDebris(canvas: Canvas, progress: Float) {
            val eased = 1f - (1f - progress) * (1f - progress)
            val alpha = (1f - eased).coerceIn(0f, 1f)
            if (alpha <= 0.02f) return
            val y = PickaxeStage.GROUND_Y
            val x = PickaxeStage.IMPACT_X
            sparkPaint.alpha = (alpha * 0.9f * 255).toInt()
            shardAt(canvas, x - 3.4f - 6.5f * eased, y - 1.2f - 7.4f * eased, -34f + 26f * eased, 1.5f)
            sparkPaint.alpha = (alpha * 0.85f * 255).toInt()
            shardAt(canvas, x + 3.2f + 5.6f * eased, y - 1.4f - 6.2f * eased, 30f - 22f * eased, 1.25f)
            sparkPaint.alpha = (alpha * 0.7f * 255).toInt()
            shardAt(canvas, x + 0.6f, y - 2.2f - 9.2f * eased, 12f + 18f * eased, 0.95f)
            sparkPaint.alpha = 255
        }

        // Path.getBounds() is API 34, computeBounds is the only option at minSdk 26.
        @Suppress("DEPRECATION")
        private fun boundsOf(p: Path): RectF = RectF().also { p.computeBounds(it, true) }

        private fun shardAt(canvas: Canvas, x: Float, y: Float, rotation: Float, size: Float) {
            shard.reset()
            shard.moveTo(x - size, y + size * 0.5f)
            shard.lineTo(x + size * 0.7f, y - size)
            shard.lineTo(x + size, y + size * 0.8f)
            shard.close()
            canvas.save()
            canvas.rotate(rotation, x, y)
            canvas.drawPath(shard, sparkPaint)
            canvas.restore()
        }
    }

    companion object {
        private val HINTS = listOf(
            "首次启动会校验游戏文件，之后启动会更快。",
            "可以在设置里调整内存、渲染器和触控布局。",
            "启动失败时可在任务详情里查看完整日志。",
            "长按游戏画面可以打开菜单，随时返回启动器。"
        )
    }
}

