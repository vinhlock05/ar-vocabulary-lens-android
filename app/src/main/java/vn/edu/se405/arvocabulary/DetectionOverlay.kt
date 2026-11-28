package vn.edu.se405.arvocabulary

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View

class DetectionOverlay(context: Context) : View(context) {
    var detections: DetectionBatch? = null
    var scene = SceneState("Đang khởi động")
    var placing = false
    var onChoose: ((String) -> Unit)? = null
    var onPlace: ((Float,Float) -> Unit)? = null
    private val density=resources.displayMetrics.density
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val mint=Color.rgb(98,230,187)
    private val amber=Color.rgb(255,206,117)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val batch=detections
        if (scene.tracking && batch != null && SystemClock.uptimeMillis()-batch.capturedAt < 700) {
            batch.items.forEach { detection ->
                val b=detection.box
                paint.style=Paint.Style.STROKE; paint.strokeWidth=2*density; paint.color=mint
                canvas.drawRoundRect(b.left,b.top,b.right,b.bottom,8*density,8*density,paint)
                label(canvas,"${detection.word}  ${(detection.score*100).toInt()}%",
                    b.left.coerceIn(4*density,(width-140*density).coerceAtLeast(4*density)),
                    b.top.coerceAtLeast(28*density),16*density,mint,false)
            }
        }
        scene.labels.forEach { label(canvas,"${it.word} · AR",it.x,it.y,it.sizePx,amber,true) }
        if (placing) {
            paint.color=if (scene.canPlace) mint else Color.WHITE
            paint.style=Paint.Style.STROKE; paint.strokeWidth=2*density
            canvas.drawCircle(width/2f,height/2f,12*density,paint)
            canvas.drawLine(width/2f-20*density,height/2f,width/2f+20*density,height/2f,paint)
            canvas.drawLine(width/2f,height/2f-20*density,width/2f,height/2f+20*density,paint)
        }
        // Expire old boxes even if no new inference result arrives.
        postInvalidateDelayed(100)
    }

    private fun label(canvas: Canvas,text: String,x: Float,y: Float,size: Float,color: Int,center: Boolean) {
        paint.style=Paint.Style.FILL; paint.textSize=size; paint.typeface=android.graphics.Typeface.DEFAULT_BOLD
        val textWidth=paint.measureText(text); val padding=8*density
        val left=if (center) x-textWidth/2-padding else x
        paint.color=Color.argb(225,8,19,33)
        canvas.drawRoundRect(RectF(left,y-size-padding,left+textWidth+2*padding,y+padding),8*density,8*density,paint)
        paint.color=color; canvas.drawText(text,left+padding,y,paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            performClick()
            if (placing) onPlace?.invoke(event.x,event.y)
            else if (scene.tracking) detections?.takeIf { SystemClock.uptimeMillis()-it.capturedAt < 700 }
                ?.items?.firstOrNull { it.box.contains(event.x,event.y) }?.let { onChoose?.invoke(it.word) }
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }
}
