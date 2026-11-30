package vn.edu.se405.arvocabulary

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.min

/**
 * Draws on top of the camera: viewfinder corners, live detection brackets (mint, tappable),
 * anchored vocabulary cards (amber pin + card) and the manual-placement reticle.
 */
class DetectionOverlay(context: Context) : View(context) {
    var detections: DetectionBatch? = null
    var scene = SceneState("Đang khởi động")
    var placing = false
    /** Areas covered by the top/bottom panels; labels are kept out of them. */
    var safeTop = 0f
    var safeBottom = 0f
    var onPlace: ((Float, Float) -> Unit)? = null
    /** Tap on a live detection box: anchor that word at the object. */
    var onPlaceAtObject: ((String, Box) -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    private val sans = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    private val sansBold = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

    fun liveDetections(): List<Detection>? = detections
        ?.takeIf { scene.tracking && SystemClock.uptimeMillis() - it.capturedAt < STALE_MS }?.items

    /** Box of a currently visible object with this word, used by the word chips. */
    fun liveBoxFor(word: String): Box? = liveDetections()?.firstOrNull { it.word == word }?.box

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        drawViewfinder(canvas)
        liveDetections()?.forEach { drawDetection(canvas, it) }
        scene.labels.forEach { drawCard(canvas, it) }
        if (placing) drawReticle(canvas)
        // Expire old boxes even if no new inference result arrives.
        postInvalidateDelayed(100)
    }

    private fun stroke(color: Int, widthDp: Float) {
        paint.style = Paint.Style.STROKE; paint.strokeWidth = context.dp(widthDp); paint.color = color
        paint.strokeCap = Paint.Cap.ROUND
    }

    private fun fill(color: Int) { paint.style = Paint.Style.FILL; paint.color = color }

    /** Four L-shaped corners: the camera view reads as a viewfinder, matching the slides. */
    private fun corners(canvas: Canvas, r: RectF, len: Float) {
        canvas.drawLine(r.left, r.top, r.left + len, r.top, paint); canvas.drawLine(r.left, r.top, r.left, r.top + len, paint)
        canvas.drawLine(r.right - len, r.top, r.right, r.top, paint); canvas.drawLine(r.right, r.top, r.right, r.top + len, paint)
        canvas.drawLine(r.left, r.bottom, r.left + len, r.bottom, paint); canvas.drawLine(r.left, r.bottom - len, r.left, r.bottom, paint)
        canvas.drawLine(r.right - len, r.bottom, r.right, r.bottom, paint); canvas.drawLine(r.right, r.bottom - len, r.right, r.bottom, paint)
    }

    private fun drawViewfinder(canvas: Canvas) {
        val inset = context.dp(14f)
        stroke(Color.argb(110, 255, 255, 255), 2f)
        corners(canvas, RectF(inset, safeTop + inset, width - inset, height - safeBottom - inset), context.dp(26f))
    }

    private fun drawDetection(canvas: Canvas, detection: Detection) {
        val b = detection.box
        val r = RectF(b.left, b.top, b.right, b.bottom)
        fill(Color.argb(28, 98, 230, 187))
        canvas.drawRoundRect(r, context.dp(6f), context.dp(6f), paint)
        stroke(Palette.MINT, 3f)
        corners(canvas, r, min(context.dp(26f), min(r.width(), r.height()) * 0.3f))
        // "+" target in the middle tells the audience the box is tappable.
        val cx = r.centerX(); val cy = r.centerY(); val arm = context.dp(9f)
        fill(Color.argb(150, 14, 26, 36)); canvas.drawCircle(cx, cy, context.dp(16f), paint)
        stroke(Palette.MINT, 2.5f)
        canvas.drawLine(cx - arm, cy, cx + arm, cy, paint); canvas.drawLine(cx, cy - arm, cx, cy + arm, paint)
        val text = "${detection.word}  ${(detection.score * 100).toInt()}%"
        tag(canvas, text, r.left, r.top - context.dp(8f))
    }

    /** Mono label pill whose bottom-left corner sits at ([x], [bottom]). */
    private fun tag(canvas: Canvas, text: String, x: Float, bottom: Float) {
        paint.textSize = context.dp(13f); paint.typeface = mono
        val pad = context.dp(7f)
        val w = paint.measureText(text) + 2 * pad
        val h = context.dp(13f) + 2 * pad
        val left = x.clampSafe(context.dp(4f), width - w - context.dp(4f))
        val top = (bottom - h).clampSafe(safeTop + context.dp(4f), height - safeBottom - h)
        fill(Palette.PANEL)
        canvas.drawRoundRect(RectF(left, top, left + w, top + h), h / 2, h / 2, paint)
        fill(Palette.MINT)
        canvas.drawText(text, left + pad, top + pad + context.dp(11f), paint)
    }

    private fun drawCard(canvas: Canvas, label: WorldLabel) {
        val entry = label.entry
        // Renderer scales by distance in px; keep the card readable on high-density screens.
        val size = label.sizePx.coerceIn(context.dp(15f), context.dp(26f))
        // A pin hidden under a bar is not drawn: the bar covers that part of the camera view.
        if (label.y < safeTop || label.y > height - safeBottom) return
        val pin = RectF(label.x, label.y, label.x, label.y)
        // Pin on the table: ring + dot.
        stroke(Palette.AMBER, 2f); canvas.drawCircle(pin.left, pin.top, size * 0.45f, paint)
        fill(Palette.AMBER); canvas.drawCircle(pin.left, pin.top, size * 0.2f, paint)
        // Card above the pin, joined by a leader line.
        val pad = size * 0.55f
        paint.textSize = size; paint.typeface = sansBold
        val wordW = paint.measureText(entry.word)
        paint.textSize = size * 0.8f; paint.typeface = sans
        val ipaW = if (entry.ipa.isEmpty()) 0f else paint.measureText("  ${entry.ipa}")
        val meaningW = paint.measureText(entry.meaning)
        val w = maxOf(wordW + ipaW, meaningW) + 2 * pad
        val h = size + (if (entry.meaning.isEmpty()) 0f else size * 1.1f) + 2 * pad
        val leader = size * 1.6f
        val left = (pin.left - w / 2).clampSafe(0f, width - w)
        val top = (pin.top - leader - h).clampSafe(safeTop + context.dp(4f), height - safeBottom - h)
        stroke(Palette.AMBER, 1.5f)
        // Leader only when the card really sits above the pin (it may be pushed down near the top bar).
        if (top + h < pin.top - size * 0.45f) canvas.drawLine(pin.left, pin.top - size * 0.45f, pin.left, top + h, paint)
        val card = RectF(left, top, left + w, top + h)
        fill(Palette.PANEL); canvas.drawRoundRect(card, size * 0.5f, size * 0.5f, paint)
        stroke(Palette.AMBER, 1.5f); canvas.drawRoundRect(card, size * 0.5f, size * 0.5f, paint)
        val baseline = top + pad + size * 0.85f
        fill(Palette.AMBER); paint.textSize = size; paint.typeface = sansBold
        canvas.drawText(entry.word, left + pad, baseline, paint)
        if (entry.ipa.isNotEmpty()) {
            fill(Palette.MUTED); paint.textSize = size * 0.8f; paint.typeface = sans
            canvas.drawText("  ${entry.ipa}", left + pad + wordW, baseline, paint)
        }
        if (entry.meaning.isNotEmpty()) {
            fill(Color.WHITE); paint.textSize = size * 0.8f; paint.typeface = sans
            canvas.drawText(entry.meaning, left + pad, baseline + size * 1.1f, paint)
        }
    }

    private fun drawReticle(canvas: Canvas) {
        val color = if (scene.canPlace) Palette.MINT else Color.WHITE
        val cx = width / 2f; val cy = height / 2f
        stroke(color, 2f)
        canvas.drawCircle(cx, cy, context.dp(22f), paint)
        fill(color); canvas.drawCircle(cx, cy, context.dp(4f), paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            performClick()
            if (placing) onPlace?.invoke(event.x, event.y)
            else liveDetections()?.firstOrNull { it.box.contains(event.x, event.y) }
                ?.let { onPlaceAtObject?.invoke(it.word, it.box) }
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }

    private companion object {
        const val STALE_MS = 700L
    }
}

/** coerceIn that never throws: if the range is inverted (too little space), the lower bound wins. */
private fun Float.clampSafe(min: Float, max: Float): Float = if (max < min) min else coerceIn(min, max)
