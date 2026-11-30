package vn.edu.se405.arvocabulary

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View

/** Four dots joined by a line; a stage lights up (mint, anchor amber) once the app has reached it. */
class PipelineStrip(context: Context) : View(context) {
    var state = PipelineState(tracking = false, planeReady = false, detecting = false, anchored = false)
        set(value) { if (field != value) { field = value; invalidate() } }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val radius = context.dp(5f)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), context.dpi(34))
    }

    override fun onDraw(canvas: Canvas) {
        val stages = Stage.values()
        val step = width / stages.size.toFloat()
        val cy = radius + context.dp(4f)
        stages.forEachIndexed { i, stage ->
            val cx = step * i + step / 2
            if (i < stages.size - 1) {
                val bothDone = state.isDone(stage) && state.isDone(stages[i + 1])
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = context.dp(1.5f)
                paint.color = if (bothDone) Palette.MINT else Palette.LINE
                canvas.drawLine(cx + radius + context.dp(4f), cy, cx + step - radius - context.dp(4f), cy, paint)
            }
            val done = state.isDone(stage)
            val accent = if (stage == Stage.ANCHOR) Palette.AMBER else Palette.MINT
            paint.style = if (done) Paint.Style.FILL else Paint.Style.STROKE
            paint.color = if (done) accent else if (stage == state.nextStage) Palette.TEXT else Palette.MUTED
            canvas.drawCircle(cx, cy, radius, paint)
            paint.style = Paint.Style.FILL
            paint.textSize = context.dp(9.5f)
            paint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            paint.textAlign = Paint.Align.CENTER
            paint.color = if (done) accent else if (stage == state.nextStage) Palette.TEXT else Palette.MUTED
            canvas.drawText(stage.label, cx, cy + radius + context.dp(14f), paint)
        }
    }
}
