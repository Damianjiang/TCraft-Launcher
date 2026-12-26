package top.tcraft.launcher

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.animation.TimeInterpolator
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.Property
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.LinearInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.animation.core.Easing
import androidx.compose.ui.graphics.toArgb
import top.tcraft.launcher.ui.theme.BackOut2
import top.tcraft.launcher.ui.theme.FluentIn2
import top.tcraft.launcher.ui.theme.FluentOut2
import top.tcraft.launcher.ui.theme.FluentOut3
import top.tcraft.launcher.ui.theme.TclColors
import top.tcraft.launcher.ui.theme.animDuration

class TclEditorDialog private constructor(
    private val context: Context,
    private val host: FrameLayout,
    private val overlay: FrameLayout
) {
    private var dismissed = false
    private val running = ArrayList<ObjectAnimator>()

    private fun cardView(): View = overlay.getChildAt(0)

    private fun ms(base: Int): Long = animDuration(base, LauncherPrefs.animSpeed).toLong()

    private fun curve(easing: Easing): TimeInterpolator = TimeInterpolator { input -> easing.transform(input) }

    private fun play(
        target: View,
        property: Property<View, Float>,
        from: Float,
        to: Float,
        baseMs: Int,
        easing: Easing? = null,
        delayMs: Long = 0L
    ): ObjectAnimator = ObjectAnimator.ofFloat(target, property, *floatArrayOf(from, to)).apply {
        duration = ms(baseMs)
        startDelay = delayMs
        interpolator = if (easing == null) LinearInterpolator() else curve(easing)
        running.add(this)
        start()
    }

    // Same enter curve as the launcher dialog: mask 200, delay 60, alpha 120, move 300.
    fun playEnter() {
        val card = cardView()
        card.pivotX = 0f
        card.pivotY = card.height / 2f
        play(overlay, View.ALPHA, 0f, 1f, 200)
        val delay = ms(60)
        play(card, View.ALPHA, 0f, 1f, 120, delayMs = delay)
        play(card, View.TRANSLATION_Y, dp(context, 40f).toFloat(), 0f, 300, BackOut2, delay)
        play(card, View.ROTATION, -4f, 0f, 300, FluentOut2, delay)
    }

    fun dismiss() {
        if (dismissed) return
        dismissed = true
        runCatching {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(overlay.windowToken, 0)
        }
        running.forEach { it.cancel() }
        running.clear()
        val card = cardView()
        val delay = ms(20)
        play(card, View.ALPHA, card.alpha, 0f, 80, delayMs = delay)
        play(card, View.TRANSLATION_Y, card.translationY, dp(context, 20f).toFloat(), 150, FluentOut3, delay)
        play(card, View.ROTATION, card.rotation, 6f, 150, FluentIn2, delay)
        play(overlay, View.ALPHA, overlay.alpha, 0f, 200, delayMs = delay + ms(30))
        overlay.postDelayed({ runCatching { host.removeView(overlay) } }, delay + ms(230))
    }

    fun showKeyboard(view: View) {
        view.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
    }

    companion object {
        private fun dp(context: Context, value: Float): Int =
            (value * context.resources.displayMetrics.density).toInt()

        fun cardBackground(context: Context): GradientDrawable = GradientDrawable().apply {
            cornerRadius = dp(context, 7f).toFloat()
            setColor(TclColors.DialogBg.toArgb())
            setStroke(dp(context, 1f), TclColors.CardBorder.toArgb())
        }

        fun titleView(context: Context, title: String): TextView = TextView(context).apply {
            setText(Lang.translate(title))
            setTextColor(TclColors.AccentDark.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(context, 7f), 0, dp(context, 70f), dp(context, 9f))
        }

        fun divider(context: Context): View = View(context).apply {
            setBackgroundColor(TclColors.AccentDark.toArgb())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 2f))
        }

        fun row(context: Context, label: String, highlight: Boolean = false, raw: Boolean = false): TextView = TextView(context).apply {
            text = if (raw) label else Lang.translate(label)
            setTextColor(if (highlight) TclColors.AccentDark.toArgb() else TclColors.Text.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            val v = dp(context, 9f)
            val h = dp(context, 10f)
            setPadding(h, v, h, v)
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 4f).toFloat()
                setColor(TclColors.fieldBg.toArgb())
                setStroke(dp(context, 1f), TclColors.AccentPale.toArgb())
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(context, 6f) }
        }

        fun note(context: Context, text: String): TextView = TextView(context).apply {
            setText(Lang.translate(text))
            setTextColor(TclColors.TextSecondary.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setPadding(dp(context, 10f), 0, dp(context, 10f), dp(context, 2f))
        }

        fun switchRow(
            context: Context,
            label: String,
            checked: Boolean,
            onChecked: (Boolean) -> Unit
        ): LinearLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 4f).toFloat()
                setColor(TclColors.fieldBg.toArgb())
                setStroke(dp(context, 1f), TclColors.AccentPale.toArgb())
            }
            val v = dp(context, 8f)
            val h = dp(context, 10f)
            setPadding(h, v, h, v)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(context, 6f) }
            addView(TextView(context).apply {
                setText(Lang.translate(label))
                setTextColor(TclColors.Text.toArgb())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(android.widget.Switch(context).apply {
                isChecked = checked
                setOnCheckedChangeListener { _, value -> onChecked(value) }
            })
        }

        fun section(context: Context, label: String): TextView = TextView(context).apply {
            text = Lang.translate(label)
            setTextColor(TclColors.AccentDark.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(context, 12f), 0, dp(context, 2f))
        }

        fun key(context: Context, label: String, weight: Float): TextView = TextView(context).apply {
            text = Lang.translate(label)
            setTextColor(TclColors.Text.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
            setPadding(dp(context, 2f), dp(context, 8f), dp(context, 2f), dp(context, 8f))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 4f).toFloat()
                setColor(TclColors.fieldBg.toArgb())
                setStroke(dp(context, 1f), TclColors.AccentPale.toArgb())
            }
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight).apply {
                marginEnd = dp(context, 3f)
            }
        }

        fun tab(context: Context, label: String, selected: Boolean, weight: Float): TextView = TextView(context).apply {
            text = Lang.translate(label)
            setTextColor(if (selected) Color.WHITE else TclColors.Text.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(context, 4f), dp(context, 8f), dp(context, 4f), dp(context, 8f))
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 4f).toFloat()
                setColor(if (selected) TclColors.AccentDark.toArgb() else TclColors.fieldBg.toArgb())
                if (!selected) setStroke(dp(context, 1f), TclColors.CardBorder.toArgb())
            }
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
        }

        // Mirrors TclButton: 4dp corners, 34dp height, 13sp bold, press feedback.
        fun dialogButton(
            context: Context,
            label: String,
            highlight: Boolean = false,
            onClick: () -> Unit
        ): TextView = TextView(context).apply {
            text = Lang.translate(label)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, Typeface.BOLD)
            minHeight = dp(context, 34f)
            minimumWidth = dp(context, 64f)
            val pad = dp(context, 18f)
            setPadding(pad, 0, pad, 0)
            val baseBg = if (TclColors.dark) Color.argb(22, 255, 255, 255) else Color.argb(85, 255, 255, 255)
            val baseBorder = (if (highlight) TclColors.AccentDark else TclColors.Text).toArgb()
            val hoverBg = TclColors.AccentPale3.toArgb()
            val hoverBorder = TclColors.Accent.toArgb()
            val shape = GradientDrawable().apply {
                cornerRadius = dp(context, 4f).toFloat()
                setColor(baseBg)
                setStroke(dp(context, 1f), baseBorder)
            }
            background = shape
            setTextColor(baseBorder)
            isClickable = true
            fun blend(from: Int, to: Int, p: Float): Int = Color.argb(
                (Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * p).toInt(),
                (Color.red(from) + (Color.red(to) - Color.red(from)) * p).toInt(),
                (Color.green(from) + (Color.green(to) - Color.green(from)) * p).toInt(),
                (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * p).toInt()
            )
            var progress = 0f
            var anim: ValueAnimator? = null
            fun applyTint(p: Float) {
                progress = p
                shape.setColor(blend(baseBg, hoverBg, p))
                shape.setStroke(dp(context, 1f), blend(baseBorder, hoverBorder, p))
                setTextColor(blend(baseBorder, hoverBorder, p))
            }
            fun tintTo(target: Float, baseMs: Int) {
                anim?.cancel()
                val duration = animDuration(baseMs, LauncherPrefs.animSpeed).toLong()
                if (duration <= 0L) { applyTint(target); return }
                anim = ValueAnimator.ofFloat(progress, target).apply {
                    this.duration = duration
                    interpolator = TimeInterpolator { input -> FluentOut3.transform(input) }
                    addUpdateListener { applyTint(it.animatedValue as Float) }
                    start()
                }
            }
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        tintTo(1f, 100)
                        v.animate().scaleX(0.955f).scaleY(0.955f)
                            .setDuration(animDuration(100, LauncherPrefs.animSpeed).toLong()).start()
                    }
                    MotionEvent.ACTION_UP -> {
                        tintTo(0f, 200)
                        v.animate().scaleX(1f).scaleY(1f)
                            .setDuration(animDuration(200, LauncherPrefs.animSpeed).toLong()).start()
                        v.performClick()
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        tintTo(0f, 200)
                        v.animate().scaleX(1f).scaleY(1f)
                            .setDuration(animDuration(200, LauncherPrefs.animSpeed).toLong()).start()
                    }
                }
                true
            }
            setOnClickListener { onClick() }
        }

        fun actionButton(
            context: Context,
            label: String,
            highlight: Boolean = false,
            onClick: () -> Unit
        ): TextView = TextView(context).apply {
            text = Lang.translate(label)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(if (highlight) TclColors.AccentDark.toArgb() else TclColors.Text.toArgb())
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 6f).toFloat()
                setColor(if (highlight) TclColors.AccentPale2.toArgb() else TclColors.DialogBg.toArgb())
                setStroke(dp(context, 1f), if (highlight) TclColors.AccentDark.toArgb() else TclColors.Text.toArgb())
            }
            val pad = dp(context, 8f)
            setPadding(pad, pad, pad, pad)
            isClickable = true
            setOnClickListener { onClick() }
        }

        fun show(
            context: Context,
            title: String,
            message: String? = null,
            content: View? = null,
            items: List<String>? = null,
            onItem: ((Int) -> Unit)? = null,
            positive: Pair<String, () -> Unit>? = null,
            negative: Pair<String, () -> Unit>? = null,
            neutral: Pair<String, () -> Unit>? = null,
            dismissOnOutside: Boolean = true,
            widthDp: Int = 420,
            contentHeightDp: Int = 340,
            footer: View? = null
        ): TclEditorDialog? {
            val host = (context as? Activity)?.window?.decorView as? FrameLayout ?: return null
            val overlay = FrameLayout(context).apply {
                setBackgroundColor(Color.argb(90, 0, 0, 0))
                isClickable = true
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            val dialog = TclEditorDialog(context, host, overlay)
            val dialogCard = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable().apply {
                    cornerRadius = dp(context, 7f).toFloat()
                    setColor(TclColors.DialogBg.toArgb())
                }
                setPadding(dp(context, 22f), dp(context, 22f), dp(context, 22f), dp(context, 18f))
                elevation = dp(context, 20f).toFloat()
            }
            val screen = context.resources.displayMetrics
            val width = minOf(dp(context, widthDp.toFloat()), screen.widthPixels - dp(context, 48f))
            val cardParams = FrameLayout.LayoutParams(width, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            val margin = if (widthDp == 420) dp(context, 24f) else dp(context, 8f)
            cardParams.setMargins(margin, margin, margin, margin)

            dialogCard.addView(titleView(context, title))
            dialogCard.addView(divider(context))
            if (!message.isNullOrBlank()) {
                dialogCard.addView(TextView(context).apply {
                    text = Lang.translate(message)
                    setTextColor(TclColors.TextSecondary.toArgb())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setLineSpacing(dp(context, 3f).toFloat(), 1f)
                    val top = dp(context, 10f)
                    setPadding(0, top, 0, top)
                })
            }
            if (content != null) {
                val body = if (content is ScrollView) content else ScrollView(context).apply {
                    addView(content, FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT
                    ))
                }
                val heightCap = screen.heightPixels - dp(context, if (contentHeightDp == 340) 220f else 110f)
                body.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    minOf(dp(context, contentHeightDp.toFloat()), heightCap)
                )
                dialogCard.addView(body)
            }
            if (footer != null) dialogCard.addView(footer)
            items?.forEachIndexed { index, label ->
                dialogCard.addView(row(context, label).apply {
                    setOnClickListener {
                        dialog.dismiss()
                        onItem?.invoke(index)
                    }
                })
            }
            if (positive != null || negative != null || neutral != null) {
                val buttonRow = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END or Gravity.CENTER_VERTICAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(context, 6f); marginEnd = dp(context, 7f) }
                }
                val buttons = ArrayList<View>()
                fun add(label: String, highlight: Boolean, action: () -> Unit) {
                    buttons.add(dialogButton(context, label, highlight) {
                        dialog.dismiss()
                        action()
                    })
                }
                positive?.let { (label, action) -> add(label, true, action) }
                negative?.let { (label, action) -> add(label, false, action) }
                neutral?.let { (label, action) -> add(label, false, action) }
                buttons.forEachIndexed { index, button ->
                    buttonRow.addView(button, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { if (index != buttons.lastIndex) marginEnd = dp(context, 12f) })
                }
                dialogCard.addView(buttonRow)
            }
            if (dismissOnOutside) overlay.setOnClickListener { dialog.dismiss() }
            dialogCard.isClickable = true
            overlay.addView(dialogCard, cardParams)
            host.addView(overlay)
            overlay.alpha = 0f
            dialogCard.alpha = 0f
            dialogCard.translationY = dp(context, 40f).toFloat()
            dialogCard.rotation = -4f
            overlay.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    overlay.viewTreeObserver.removeOnPreDrawListener(this)
                    dialog.playEnter()
                    return true
                }
            })
            return dialog
        }
    }
}
