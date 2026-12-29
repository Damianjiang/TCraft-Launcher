package top.tcraft.launcher

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.PathParser
import androidx.compose.ui.graphics.toArgb
import top.tcraft.launcher.ui.theme.TclColors
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import android.graphics.Color
import android.graphics.RectF

class GameLaunchOverlay(context: Context) : FrameLayout(context) {
    private val mask = View(context)
    private val panel = FrameLayout(context)
    private val content = LinearLayout(context)
    private val title = TextView(context)
    private val pickaxe = PickaxeView(context)
    private val nameView = TextView(context)
    private val progress = ProgressView(context)
    private val infoLayout = LinearLayout(context)
    private val hintBox = FrameLayout(context)
    private val hintText = TextView(context)
    private val stageValue = TextView(context)
    private val accountValue = TextView(context)
    private val percentValue = TextView(context)
    private val cancelButton = TextView(context)

    private var progressAnimator: ValueAnimator? = null
    private var displayedProgress = 0f
    private var shown = false
    private var closing = false
    private var shownAt = 0L
    private var state = State.HIDDEN
    private val hideHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var pendingHide: Runnable? = null
    private var pendingClose: Runnable? = null
    private var pendingForceReveal: Runnable? = null

    private val minShowMs = 400L
    private val forceRevealMs = 10000L

    private enum class State { HIDDEN, WAITING, FAILURE, FINISHED }

    var onCancel: (() -> Unit)? = null
    var onForceReveal: (() -> Unit)? = null

    private fun panelBgColor() = TclColors.PanelBg.toArgb()
    private fun textColor() = TclColors.Text.toArgb()
    private fun accentColor() = TclColors.Accent.toArgb()

    init {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        isClickable = true

        mask.setBackgroundColor(android.graphics.Color.BLACK)
        mask.alpha = 0f
        addView(mask, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        panel.clipChildren = true
        panel.elevation = dp(26f).toFloat()
        val panelParams = LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START or Gravity.CENTER_VERTICAL)
        addView(panel, panelParams)

        val rightBorder = View(context).apply {
            setBackgroundColor(TclColors.Gray3.toArgb())
        }
        panel.addView(
            rightBorder,
            LayoutParams(dp(1f), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END or Gravity.TOP)
        )

        val scroll = ScrollView(context).apply {
            isFillViewport = true
            overScrollMode = OVER_SCROLL_NEVER
            clipToPadding = false
            clipChildren = false
        }
        panel.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))

        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(26f), dp(26f), dp(26f), dp(24f))
        content.clipToPadding = false
        content.clipChildren = false
        scroll.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        title.text = Lang.translate("正在启动游戏")
        title.setTextColor(accentColor())
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
        title.typeface = Typeface.DEFAULT_BOLD
        content.addView(title, linearParams(matchWidth = true))

        val line = View(context).apply { setBackgroundColor(accentColor()) }
        val lineParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2f))
        lineParams.topMargin = dp(2f)
        content.addView(line, lineParams)

        val pickaxeParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(76f), 1f)
        pickaxeParams.topMargin = dp(6f)
        pickaxeParams.bottomMargin = dp(2f)
        content.addView(pickaxe, pickaxeParams)

        nameView.setTextColor(TclColors.Gray2.toArgb())
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        nameView.gravity = Gravity.CENTER
        nameView.maxLines = 1
        nameView.ellipsize = android.text.TextUtils.TruncateAt.END
        val nameParams = linearParams(matchWidth = true)
        nameParams.topMargin = dp(4f)
        content.addView(nameView, nameParams)

        val progressParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4f))
        progressParams.topMargin = dp(16f)
        progressParams.bottomMargin = dp(14f)
        content.addView(progress, progressParams)

        infoLayout.orientation = LinearLayout.VERTICAL
        val infoParams = linearParams(matchWidth = true)
        content.addView(infoLayout, infoParams)
        infoLayout.addView(infoRow("当前步骤", stageValue), linearParams(matchWidth = true))
        infoLayout.addView(infoRow("登录方式", accountValue), topParams(5f))
        infoLayout.addView(infoRow("启动进度", percentValue), topParams(5f))

        val hintFrame = View(context).apply {
            background = GradientDrawable().apply {
                setColor(android.graphics.Color.TRANSPARENT)
                setStroke(dp(1f), withAlpha(TclColors.Gray1.toArgb(), 0.5f))
                cornerRadius = dp(3f).toFloat()
            }
        }
        hintBox.clipChildren = false
        val frameLp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        frameLp.topMargin = dp(8f)
        hintBox.addView(hintFrame, frameLp)

        val hintBody = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11f), dp(21f), dp(11f), dp(10f))
        }
        hintText.setTextColor(textColor())
        hintText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        hintText.gravity = Gravity.CENTER
        hintText.setLineSpacing(0f, 1.25f)
        hintBody.addView(hintText, linearParams(matchWidth = true))
        val bodyLp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        bodyLp.topMargin = dp(8f)
        hintBox.addView(hintBody, bodyLp)

        val hintTitle = TextView(context).apply {
            text = Lang.translate("你知道吗")
            setTextColor(TclColors.Gray1.toArgb())
            alpha = 0.5f
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dp(8f), 0, dp(8f), 0)
            setBackgroundColor(panelBgColor())
        }
        val hintTitleParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL
        )
        hintBox.addView(hintTitle, hintTitleParams)
        val hintParams = linearParams(matchWidth = true)
        hintParams.topMargin = dp(6f)
        hintParams.bottomMargin = dp(2f)
        content.addView(hintBox, hintParams)
        hintBox.visibility = View.GONE

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        cancelButton.text = Lang.translate("取消")
        cancelButton.gravity = Gravity.CENTER
        cancelButton.setTextColor(textColor())
        cancelButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        cancelButton.typeface = Typeface.DEFAULT_BOLD
        cancelButton.setPadding(dp(18f), 0, dp(18f), 0)
        cancelButton.minWidth = dp(70f)
        cancelButton.background = GradientDrawable().apply {
            setColor(TclColors.HalfWhite.toArgb())
            setStroke(dp(1f), textColor())
            cornerRadius = dp(4f).toFloat()
        }
        cancelButton.setOnClickListener { onCancel?.invoke() }
        val cancelParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34f))
        actions.addView(cancelButton, cancelParams)
        val actionsParams = linearParams(matchWidth = true)
        actionsParams.topMargin = dp(18f)
        content.addView(actions, actionsParams)

        accountValue.text = loginMethodText()
        percentValue.text = "0 %"
        hintText.text = randomHint()
        progress.setProgress(0f)
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
        return android.graphics.Color.argb(a, android.graphics.Color.red(color), android.graphics.Color.green(color), android.graphics.Color.blue(color))
    }

    private fun loginMethodText(): String {
        val a = AccountStore.current ?: return Lang.translate("离线登录")
        return when {
            a.online && (a.userType == "microsoft" || a.userType == "msa") -> Lang.translate("正版登录")
            a.userType == "nide" -> Lang.translate("统一通行证")
            a.userType == "legacy" && a.online -> Lang.translate("第三方登录")
            else -> Lang.translate("离线登录")
        }
    }

    private fun randomHint(): String = Lang.translate("你知道吗：") + Lang.translate(HINTS.random())

    fun bind(instanceName: String) {
        nameView.text = if (instanceName.isBlank()) Lang.translate("未选择版本") else instanceName
        accountValue.text = loginMethodText()
    }

    fun showPanel() {
        if (shown) return
        shown = true
        closing = false
        state = State.WAITING
        shownAt = System.currentTimeMillis()
        visibility = VISIBLE
        alpha = 1f
        bringToFront()

        title.text = Lang.translate("正在启动游戏")
        title.setTextColor(accentColor())
        hintText.text = randomHint()
        hintBox.visibility = View.GONE
        infoLayout.visibility = View.VISIBLE
        percentValue.text = "0 %"
        progress.setProgress(0f)
        displayedProgress = 0f
        progressAnimator?.cancel()

        val screenW = resources.displayMetrics.widthPixels
        val targetWidth = min(dp(364f), screenW)
        (content.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
            lp.width = targetWidth
            content.layoutParams = lp
        }

        mask.animate().cancel()
        mask.alpha = 0f
        mask.animate().alpha(0.25f).setDuration(200L).setInterpolator(LinearInterpolator()).start()

        content.animate().cancel()
        content.alpha = 0f
        content.scaleX = 0.8f
        content.scaleY = 0.8f
        content.animate().alpha(1f).setStartDelay(100L).setDuration(150L)
            .setInterpolator(TimeInterpolator { input -> PickaxeStage.fxEaseOut(input.toDouble()).toFloat() }).start()
        content.animate().scaleX(1f).scaleY(1f).setStartDelay(100L).setDuration(500L)
            .setInterpolator(TimeInterpolator { input -> PickaxeStage.easeBackP(1.5, input.toDouble()).toFloat() }).start()

        val panelLp = panel.layoutParams as LayoutParams
        panelLp.width = 0
        panel.layoutParams = panelLp
        ValueAnimator.ofInt(0, targetWidth).apply {
            duration = 190L
            interpolator = TimeInterpolator { input -> PickaxeStage.fxEaseOut(input.toDouble()).toFloat() }
            addUpdateListener {
                val lp = panel.layoutParams as LayoutParams
                lp.width = it.animatedValue as Int
                panel.layoutParams = lp
            }
            start()
        }

        pickaxe.start()
        startProgress()
        val force = Runnable {
            pendingForceReveal = null
            if (state != State.WAITING) return@Runnable
            onForceReveal?.invoke()
            finish()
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
        pendingClose?.let { hideHandler.removeCallbacks(it) }
        pendingClose = null
        progressAnimator?.cancel()
        progress.setProgress(1f)
        displayedProgress = 1f
        title.setTextColor(android.graphics.Color.rgb(235, 120, 110))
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
        if (progressValue >= 0f) animateProgressTo(progressValue.coerceIn(0f, 1f))
    }

    private fun animateProgressTo(target: Float) {
        if (state != State.WAITING) return
        progressAnimator?.cancel()
        val from = displayedProgress
        if (kotlin.math.abs(target - from) < 0.005f) {
            displayedProgress = target
            progress.setProgress(target)
            percentValue.text = String.format(Locale.ROOT, "%.1f %%", target * 100)
            return
        }
        progressAnimator = ValueAnimator.ofFloat(from, target).apply {
            duration = 250L
            interpolator = TimeInterpolator { input -> PickaxeStage.fxEaseBoth(input.toDouble()).toFloat() }
            addUpdateListener {
                val v = it.animatedValue as Float
                displayedProgress = v
                progress.setProgress(v)
                percentValue.text = String.format(Locale.ROOT, "%.1f %%", v * 100)
            }
            start()
        }
    }

    fun finish() {
        if (state != State.WAITING) return
        cancelForceReveal()
        pendingHide?.let { hideHandler.removeCallbacks(it) }
        pendingHide = null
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
        if (state == State.FINISHED && closing) return
        pendingHide = null
        cancelForceReveal()
        pendingForceReveal = null
        state = State.FINISHED
        progressAnimator?.cancel()
        progress.setProgress(1f)
        displayedProgress = 1f
        stageValue.text = Lang.translate("启动完成")
        percentValue.text = "100 %"
        // Replace progress details with the hint card once the game surface is ready.
        infoLayout.visibility = View.GONE
        hintBox.visibility = View.VISIBLE
        val token = Runnable { closeAnimated() }
        pendingClose = token
        hideHandler.postDelayed(token, 150L)
    }

    private fun closeAnimated() {
        pendingClose = null
        if (closing) return
        closing = true

        mask.animate().cancel()
        mask.animate().alpha(0f).setDuration(180L).setInterpolator(LinearInterpolator()).start()

        content.animate().cancel()
        content.animate().alpha(0f).setDuration(80L).setInterpolator(LinearInterpolator()).start()
        content.animate().scaleX(0.8f).scaleY(0.8f).setDuration(150L)
            .setInterpolator(TimeInterpolator { input -> PickaxeStage.fluentOut(2.0, input.toDouble()).toFloat() })
            .start()

        val from = panel.width.coerceAtLeast(0)
        ValueAnimator.ofInt(from, 0).apply {
            duration = 240L
            interpolator = TimeInterpolator { input -> PickaxeStage.fxEaseIn(input.toDouble()).toFloat() }
            addUpdateListener {
                val lp = panel.layoutParams as LayoutParams
                lp.width = it.animatedValue as Int
                panel.layoutParams = lp
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (!closing) return
                    visibility = GONE
                    shown = false
                    closing = false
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
        pendingClose?.let { hideHandler.removeCallbacks(it) }
        pendingClose = null
        state = State.FINISHED
        closing = true
        mask.animate().cancel()
        content.animate().cancel()
        visibility = GONE
        shown = false
        closing = false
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
        pendingClose?.let { hideHandler.removeCallbacks(it) }
        pendingClose = null
        progressAnimator?.cancel()
        pickaxe.stop()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        release()
    }

    private fun startProgress() {
        progressAnimator?.cancel()
    }

    private fun infoRow(label: String, value: TextView): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val key = TextView(context).apply {
            text = Lang.translate(label)
            setTextColor(textColor())
            alpha = 0.5f
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
        }
        row.addView(key, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        value.setTextColor(textColor())
        value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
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

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).roundToInt()

    private class ProgressView(context: Context) : View(context) {
        private val track = Paint(Paint.ANTI_ALIAS_FLAG)
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val trackColor = TclColors.Gray3.toArgb()
        private val accentLightColor = TclColors.AccentLight.toArgb()
        private val accentColorValue = TclColors.Accent.toArgb()
        private var progress = 0f

        init {
            track.color = android.graphics.Color.argb(
                (0.25f * 255).toInt(),
                android.graphics.Color.red(trackColor),
                android.graphics.Color.green(trackColor),
                android.graphics.Color.blue(trackColor)
            )
        }

        fun setProgress(value: Float) {
            progress = value.coerceIn(0f, 1f)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val h = height.toFloat()
            canvas.drawRect(0f, 0f, width.toFloat(), h, track)
            val fillW = width * progress
            if (fillW > 0f) {
                fill.shader = LinearGradient(
                    0f, 0f, fillW, 0f,
                    intArrayOf(accentLightColor, accentColorValue),
                    floatArrayOf(0f, 0.6f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRect(0f, 0f, fillW, h, fill)
            }
        }
    }

    private class PickaxeView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.BUTT
            strokeJoin = Paint.Join.MITER
            strokeMiter = 10f
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val sparkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val path: Path = PathParser.createPathFromPathData(PickaxeStage.PATH) ?: Path()
        private val bounds: android.graphics.RectF = RectHolder.computeBounds(path)
        private val glyphScale = PickaxeStage.GLYPH_H / bounds.height().coerceAtLeast(1f)
        private val glyphCx = PickaxeStage.GLYPH_LEFT_X + (bounds.width() * glyphScale) / 2f
        private val sparkShape = Path()
        private val animator = ValueAnimator.ofFloat(0f, PickaxeStage.CYCLE_MS).apply {
            duration = PickaxeStage.CYCLE_MS.toLong()
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = LinearInterpolator()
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
            invalidate()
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
            val color = accentColorValue()
            paint.color = color
            fillPaint.color = color
            sparkPaint.color = color

            val density = resources.displayMetrics.density
            val viewHeightDp = height / density
            val stageHDp = PickaxeStage.stageHeightFor(viewHeightDp, false)
            val scale = (stageHDp * density) / PickaxeStage.H
            val stageW = PickaxeStage.W * scale
            val stageH = PickaxeStage.H * scale

            canvas.save()
            canvas.translate((width - stageW) / 2f, (height - stageH) / 2f)
            canvas.scale(scale, scale)

            // Layer order: bar, left spark, right spark, pickaxe on top.
            fillPaint.alpha = 255
            canvas.drawRect(
                PickaxeStage.BAR_X,
                PickaxeStage.BAR_Y,
                PickaxeStage.BAR_X + PickaxeStage.BAR_W,
                PickaxeStage.BAR_Y + PickaxeStage.BAR_H,
                fillPaint
            )

            val t = if (wantRun) animator.animatedValue as? Float ?: 0f else 0f
            val sparkAlpha = if (wantRun) PickaxeStage.sparkAlphaAt(t) else 0f
            if (sparkAlpha > 0f) {
                drawSpark(
                    canvas,
                    PickaxeStage.SPARK_LEFT_X + PickaxeStage.sparkDxAt(t, -1f),
                    PickaxeStage.SPARK_Y + PickaxeStage.sparkDyAt(t),
                    PickaxeStage.SPARK_LEFT_ROT,
                    withAlpha(color, sparkAlpha)
                )
                drawSpark(
                    canvas,
                    PickaxeStage.SPARK_RIGHT_X + PickaxeStage.sparkDxAt(t, 1f),
                    PickaxeStage.SPARK_Y + PickaxeStage.sparkDyAt(t),
                    PickaxeStage.SPARK_RIGHT_ROT,
                    withAlpha(color, sparkAlpha)
                )
            }

            val angle = if (wantRun) PickaxeStage.angleAt(t) else PickaxeStage.REST_ANGLE
            canvas.save()
            canvas.rotate(angle, PickaxeStage.PIVOT_X, PickaxeStage.PIVOT_Y)
            canvas.translate(
                glyphCx - bounds.centerX() * glyphScale,
                PickaxeStage.GLYPH_CY - bounds.centerY() * glyphScale
            )
            canvas.scale(glyphScale, glyphScale)
            paint.strokeWidth = 2f / glyphScale
            canvas.drawPath(path, paint)
            canvas.restore()
            canvas.restore()
        }

        private fun accentColorValue() = TclColors.Accent.toArgb()

        private fun withAlpha(color: Int, alpha: Float): Int {
            val a = (alpha.coerceIn(0f, 1f) * 255).roundToInt()
            return android.graphics.Color.argb(
                a,
                android.graphics.Color.red(color),
                android.graphics.Color.green(color),
                android.graphics.Color.blue(color)
            )
        }

        private fun drawSpark(canvas: Canvas, tx: Float, ty: Float, rotationDeg: Float, color: Int) {
            val rad = Math.toRadians(rotationDeg.toDouble())
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            // Local points (0,0), (2,0), (1,4) rotated then translated.
            val x0 = tx
            val y0 = ty
            val x1 = tx + 2f * c
            val y1 = ty + 2f * s
            val x2 = tx + (1f * c - 4f * s)
            val y2 = ty + (1f * s + 4f * c)
            sparkShape.reset()
            sparkShape.moveTo(x0, y0)
            sparkShape.lineTo(x1, y1)
            sparkShape.lineTo(x2, y2)
            sparkShape.close()
            sparkPaint.color = color
            canvas.drawPath(sparkShape, sparkPaint)
        }
    }

    private object RectHolder {
        @Suppress("DEPRECATION")
        fun computeBounds(p: Path): android.graphics.RectF = android.graphics.RectF().also { p.computeBounds(it, true) }
    }

    companion object {
        private val HINTS = listOf(
            "Minecraft 的钻石剑其实是参考了经典传说中石中剑的造型！(๑•̀ㅂ•́)و",
            "苦力怕是因为代码 Bug 而诞生的，原本作者只是想制作一头猪……",
            "Minecraft 最初只是一个洞穴游戏，后来才变成了沙盒生存游戏。",
            "Enderman = Slender Man + Minecraft。",
            "金苹果曾经需要八个金块来合成，后来才改为八个金锭。",
            "村庄与掠夺更新让村庄拥有了职业与工作站，这一切都源于村民 AI 重写。",
            "红石电路的设计灵感来自于现实中的数字逻辑电路。",
            "Minecraft 的世界生成基于柏林噪声，这就是地形看起来自然的原因……",
            "史蒂夫的默认名字其实来自社区投票，而亚历克斯则来自另一场投票。",
            "在基岩版中，玩家可以利用一些特性实现快速移动，社区称之为管道飞行。",
            "1.16 下界更新重做了整个下界群系，是史上最大的一次维度更新之一。",
            "Minecraft 是全球销量最高的电子游戏，没有之一。٩(ˊᗜˋ*)۶",
            "创造模式的物品栏曾经非常简陋，连搜索框都没有。",
            "潜影贝的设定参考了现实中的装饰性贝壳与收纳箱的混合体。",
            "养蜂人村民的蜂箱会吸引蜜蜂，而且蜜蜂会记住自己的家。(•̀ᴗ•́)"
        )
    }
}
