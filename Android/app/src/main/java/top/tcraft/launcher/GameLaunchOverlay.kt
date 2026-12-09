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

// Mirrors the desktop launch panel: left drawer, pickaxe loader, staged progress and cancel action.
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

    var onCancel: (() -> Unit)? = null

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

        val pickaxeParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(86f))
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
        val cancelParams = LinearLayout.LayoutParams(dp(86f), dp(36f))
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
        visibility = VISIBLE
        alpha = 1f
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
        content.animate().alpha(1f).setStartDelay(100).setDuration(150).start()
        content.animate().scaleX(1f).scaleY(1f).setStartDelay(100).setDuration(500)
            .setInterpolator(OvershootInterpolator(1.2f)).start()
        pickaxe.start()
        startProgress()
    }

    fun setStage(text: String, progressValue: Float = -1f) {
        stageValue.text = text
        if (progressValue >= 0f) progress.setProgress(progressValue.coerceIn(0f, 1f))
    }

    fun finish() {
        setStage(Lang.translate("游戏窗口已打开"), 1f)
        percentValue.text = "100 %"
        progressAnimator?.cancel()
        panel.animate().alpha(0f).setDuration(200).setListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                visibility = GONE
                pickaxe.stop()
            }
        }).start()
    }

    fun hideNow() {
        visibility = GONE
        pickaxe.stop()
        progressAnimator?.cancel()
    }

    private fun startProgress() {
        progressAnimator?.cancel()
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
        private val path: Path = PathParser.createPathFromPathData(PICKAXE_PATH) ?: Path()
        private val bounds = RectF(49f, 49f, 964f, 949f)
        private val sparkPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(2f, 0f)
            lineTo(1f, 4f)
            close()
        }
        private val animator = ValueAnimator.ofFloat(0f, 2400f).apply {
            duration = 2400
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener { invalidate() }
        }

        fun start() {
            if (!animator.isStarted) animator.start()
        }

        fun stop() {
            animator.cancel()
        }

        override fun onDraw(canvas: Canvas) {
            val t = animator.animatedValue as? Float ?: 0f
            val angle = when {
                t <= 250f -> 55f
                t <= 600f -> lerp(55f, -20f, easeIn((t - 250f) / 350f))
                t <= 1500f -> lerp(-20f, 30f, easeOut((t - 600f) / 900f))
                else -> lerp(30f, 55f, easeOut3((t - 1500f) / 900f))
            }
            val spark = when {
                t in 1499f..1650f -> 1f
                else -> 0f
            }
            val fly = when {
                t <= 1500f -> 0f
                t <= 1680f -> easeOut3((t - 1500f) / 180f)
                else -> 1f
            }
            val k = (height - 2f) / 47f
            val stageW = 60f * k
            val stageH = 47f * k
            val left = (width - stageW) / 2f
            val top = (height - stageH) / 2f
            canvas.save()
            canvas.translate(left, top)
            canvas.scale(k, k)
            paint.strokeWidth = 2f
            canvas.drawLine(0f, 48f, 25f, 48f, paint)
            if (spark > 0.05f) {
                val dx = 5f * fly
                val dy = 6f * fly
                sparkPaint.alpha = (spark * 255).toInt()
                drawSpark(canvas, 7f - dx, 41f - dy, -45f)
                drawSpark(canvas, 14f + dx, 41f - dy, 45f)
            }
            val scale = 35f / bounds.height()
            canvas.save()
            canvas.rotate(angle, 55f, 40f)
            canvas.translate(10f + bounds.width() * scale / 2f - bounds.centerX() * scale, 6f + 17.5f - bounds.centerY() * scale)
            canvas.scale(scale, scale)
            paint.strokeWidth = 2f / scale
            canvas.drawPath(path, paint)
            canvas.restore()
            canvas.restore()
        }

        private fun drawSpark(canvas: Canvas, x: Float, y: Float, rotation: Float) {
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(rotation)
            canvas.drawPath(sparkPath, sparkPaint)
            canvas.restore()
        }

        private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
        private fun easeIn(t: Float) = t * t
        private fun easeOut(t: Float) = 1f - (1f - t) * (1f - t)
        private fun easeOut3(t: Float) = 1f - Math.pow((1f - t).toDouble(), 3.0).toFloat()
    }

    companion object {
        private const val PICKAXE_PATH =
            "M 963.6 858.2 410.816 305.504 C 508.116 213.304 609.204 196.8 711.104 128.6 " +
                "837.11367 49.573762 879.34045 50.334062 751.5 49.5 611.3 52 471.8 96.2 353.3 182.4 " +
                "309.8 155.7 252.1 161.2 214.5 198.9 176.9 236.6 171.3 294.2 198 337.7 111.8 456.3 " +
                "67.6 595.8 65.1 735.9 63.315254 883.82034 65.077966 837.29308 144.2 695.488 212.4 " +
                "593.588 228.888 492.4 321.088 395.2 L 873.9 948 c 0.60001 0.59999 1.6 0.6 2.2 0 " +
                "l 87.5 -87.5 c 0.6 -0.7 0.6 -1.6 0 -2.3 z"

        private val HINTS = listOf(
            "首次启动会校验游戏文件，之后启动会更快。",
            "可以在设置里调整内存、渲染器和触控布局。",
            "启动失败时可在任务详情里查看完整日志。",
            "长按游戏画面可以打开菜单，随时返回启动器。"
        )
    }
}
