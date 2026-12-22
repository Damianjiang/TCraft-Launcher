package top.tcraft.launcher

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import top.tcraft.launcher.ui.theme.TclColors

class TclGameDialog private constructor(
    private val context: Context,
    private val host: FrameLayout,
    private val overlay: FrameLayout
) {
    var onDismiss: (() -> Unit)? = null
    private var dismissed = false

    fun dismiss() {
        if (dismissed) return
        dismissed = true
        runCatching {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(overlay.windowToken, 0)
        }
        overlay.animate().alpha(0f).setDuration(140).start()
        cardView().animate()
            .alpha(0f)
            .scaleX(0.94f)
            .scaleY(0.94f)
            .translationYBy(dp(context, 16f).toFloat())
            .setDuration(160)
            .withEndAction { runCatching { host.removeView(overlay) } }
            .start()
        onDismiss?.invoke()
    }

    private fun cardView(): View = overlay.getChildAt(0)

    fun showKeyboard(view: View) {
        view.requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
    }

    companion object {
        private fun dp(context: Context, value: Float): Int =
            (value * context.resources.displayMetrics.density).toInt()

        fun card(context: Context): GradientDrawable = GradientDrawable().apply {
            cornerRadius = dp(context, 14f).toFloat()
            val base = TclColors.DialogBg.toArgb()
            setColor(Color.argb(238, Color.red(base), Color.green(base), Color.blue(base)))
            setStroke(dp(context, 1f), TclColors.CardBorder.toArgb())
        }

        fun row(context: Context, label: String, highlight: Boolean = false, raw: Boolean = false): TextView = TextView(context).apply {
            text = if (raw) label else Lang.translate(label)
            setTextColor(if (highlight) TclColors.Accent.toArgb() else TclColors.Text.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            val v = dp(context, 11f)
            val h = dp(context, 12f)
            setPadding(h, v, h, v)
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 8f).toFloat()
                setColor(TclColors.fieldBg.toArgb())
                setStroke(dp(context, 1f), TclColors.CardBorder.toArgb())
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(context, 6f)
            layoutParams = lp
        }

        fun section(context: Context, label: String): TextView = TextView(context).apply {
            text = Lang.translate(label)
            setTextColor(TclColors.Accent.toArgb())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(context, 10f), 0, dp(context, 2f))
        }

        fun actionButton(
            context: Context,
            label: String,
            danger: Boolean = false,
            highlight: Boolean = false,
            onClick: () -> Unit
        ): TextView = TextView(context).apply {
            text = Lang.translate(label)
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setTypeface(typeface, Typeface.BOLD)
            val bg = when {
                highlight -> TclColors.Accent.toArgb()
                danger -> TclColors.Red.toArgb()
                else -> TclColors.fieldBg.toArgb()
            }
            setTextColor(if (highlight || danger) Color.WHITE else TclColors.Text.toArgb())
            background = GradientDrawable().apply {
                cornerRadius = dp(context, 6f).toFloat()
                setColor(bg)
                if (!highlight && !danger) setStroke(dp(context, 1f), TclColors.Line.toArgb())
            }
            val pad = dp(context, 10f)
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
            dismissOnOutside: Boolean = true
        ): TclGameDialog? {
            val host = (context as? Activity)?.window?.decorView as? FrameLayout ?: return null
            val overlay = FrameLayout(context).apply {
                setBackgroundColor(Color.argb(140, 0, 0, 0))
                isClickable = true
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            }
            val dialog = TclGameDialog(context, host, overlay)
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = card(context)
                val pad = dp(context, 18f)
                setPadding(pad, dp(context, 16f), pad, dp(context, 12f))
                elevation = dp(context, 18f).toFloat()
            }
            val screen = context.resources.displayMetrics
            val width = minOf(dp(context, 360f), screen.widthPixels - dp(context, 48f))
            val cardParams = FrameLayout.LayoutParams(width, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            cardParams.setMargins(dp(context, 24f), dp(context, 24f), dp(context, 24f), dp(context, 24f))

            card.addView(TextView(context).apply {
                text = Lang.translate(title)
                setTextColor(TclColors.Accent.toArgb())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                setTypeface(typeface, Typeface.BOLD)
            })
            if (!message.isNullOrBlank()) {
                card.addView(TextView(context).apply {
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
                body.layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(context, 300f)
                )
                card.addView(body)
            }
            items?.forEachIndexed { index, label ->
                card.addView(row(context, label).apply {
                    setOnClickListener {
                        dialog.dismiss()
                        onItem?.invoke(index)
                    }
                })
            }
            if (positive != null || negative != null || neutral != null) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    lp.topMargin = dp(context, 12f)
                    layoutParams = lp
                }
                neutral?.let { (label, action) ->
                    row.addView(actionButton(context, label) {
                        dialog.dismiss()
                        action()
                    }, LinearLayout.LayoutParams(0, dp(context, 40f), 1f).apply {
                        marginEnd = dp(context, 8f)
                    })
                }
                negative?.let { (label, action) ->
                    row.addView(actionButton(context, label) {
                        dialog.dismiss()
                        action()
                    }, LinearLayout.LayoutParams(0, dp(context, 40f), 1f).apply {
                        marginEnd = dp(context, 8f)
                    })
                }
                positive?.let { (label, action) ->
                    row.addView(actionButton(context, label, highlight = true) {
                        dialog.dismiss()
                        action()
                    }, LinearLayout.LayoutParams(0, dp(context, 40f), 1f))
                }
                card.addView(row)
            }
            if (dismissOnOutside) overlay.setOnClickListener { dialog.dismiss() }
            card.isClickable = true
            overlay.addView(card, cardParams)
            host.addView(overlay)
            overlay.alpha = 0f
            card.alpha = 0f
            card.scaleX = 0.94f
            card.scaleY = 0.94f
            card.translationY = dp(context, 18f).toFloat()
            overlay.animate().alpha(1f).setDuration(170).start()
            card.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(240)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f))
                .start()
            return dialog
        }
    }
}
