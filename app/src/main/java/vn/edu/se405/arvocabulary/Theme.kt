package vn.edu.se405.arvocabulary

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.widget.TextView

/** "Spatial Blueprint" palette shared with the seminar slides: mint = what the system sees, amber = anchored content. */
object Palette {
    val INK = Color.rgb(14, 26, 36)
    val PANEL = Color.argb(236, 14, 26, 36)
    val LINE = Color.rgb(42, 66, 85)
    val MINT = Color.rgb(98, 230, 187)
    val AMBER = Color.rgb(255, 206, 117)
    val TEXT = Color.rgb(221, 233, 244)
    val MUTED = Color.rgb(151, 174, 197)
}

fun Context.dp(value: Float): Float = value * resources.displayMetrics.density
fun Context.dpi(value: Int): Int = dp(value.toFloat()).toInt()

fun Context.label(text: String, sizeSp: Float, color: Int = Palette.TEXT, mono: Boolean = false, bold: Boolean = false) =
    TextView(this).apply {
        this.text = text
        textSize = sizeSp
        setTextColor(color)
        typeface = Typeface.create(if (mono) Typeface.MONOSPACE else Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        if (mono) letterSpacing = 0.08f
    }

fun Context.panelBackground() = GradientDrawable().apply {
    setColor(Palette.PANEL)
    cornerRadius = dp(16f)
    setStroke(dpi(1), Palette.LINE)
}

/** Pill-shaped button: filled mint for the main action, outlined for secondary ones. */
fun Context.pillButton(text: String, primary: Boolean, onClick: () -> Unit) = label(text, 14f, if (primary) Palette.INK else Palette.TEXT, bold = true).apply {
    gravity = Gravity.CENTER
    setPadding(dpi(16), dpi(10), dpi(16), dpi(10))
    val shape = GradientDrawable().apply {
        cornerRadius = dp(999f)
        if (primary) setColor(Palette.MINT) else { setColor(Color.TRANSPARENT); setStroke(dpi(1), Palette.LINE) }
    }
    background = RippleDrawable(ColorStateList.valueOf(Color.argb(60, 255, 255, 255)), shape, null)
    isClickable = true
    setOnClickListener { onClick() }
}

/** Small outlined chip for a detected word: "cup · cái cốc". */
fun Context.wordChip(word: String, onClick: () -> Unit) = label("$word · ${vocabularyFor(word).meaning}", 13f, Palette.MINT, bold = true).apply {
    setPadding(dpi(12), dpi(7), dpi(12), dpi(7))
    val shape = GradientDrawable().apply { cornerRadius = dp(999f); setColor(Color.argb(40, 98, 230, 187)); setStroke(dpi(1), Palette.MINT) }
    background = RippleDrawable(ColorStateList.valueOf(Color.argb(60, 98, 230, 187)), shape, null)
    isClickable = true
    setOnClickListener { onClick() }
}

fun dotDrawable(color: Int, sizePx: Int) = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color)
    setSize(sizePx, sizePx)
}
