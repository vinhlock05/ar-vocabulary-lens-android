package vn.edu.se405.arvocabulary

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.Image
import android.os.SystemClock
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class FrameDetector(context: Context, private val onResult: (DetectionBatch) -> Unit,
    private val onStatus: (String) -> Unit) : AutoCloseable {
    private val worker = Executors.newSingleThreadExecutor()
    private val busy = AtomicBoolean(false)
    @Volatile private var detector: ObjectDetector? = null
    @Volatile private var active = false
    @Volatile private var generation = 0
    @Volatile private var pending: Request? = null
    private val stabilizer = DetectionStabilizer()
    private var stabilizerGeneration = -1
    private data class Request(val image: MPImage, val mapping: ImageMapping,
        val capturedAt: Long, val startedAt: Long, val generation: Int)

    init {
        worker.execute {
            try {
                val options = ObjectDetector.ObjectDetectorOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("efficientdet-lite0.tflite").build())
                    .setRunningMode(RunningMode.LIVE_STREAM)
                    .setScoreThreshold(0.5f)
                    .setMaxResults(5)
                    .setCategoryAllowlist(listOf("bottle","cup","book","chair","laptop"))
                    .setResultListener { result, _ ->
                        val request = pending
                        try {
                            if (request != null && active && request.generation == generation) {
                                val detections = result.detections().mapNotNull { detection ->
                                    val category = detection.categories().maxByOrNull { it.score() }
                                        ?: return@mapNotNull null
                                    val box = detection.boundingBox()
                                    Detection(category.categoryName(), category.score(),
                                        request.mapping.box(box.left,box.top,box.right,box.bottom))
                                }
                                val now = SystemClock.uptimeMillis()
                                if (stabilizerGeneration != request.generation) {
                                    stabilizer.reset()
                                    stabilizerGeneration = request.generation
                                }
                                val batch = DetectionBatch(stabilizer.update(detections,request.capturedAt),
                                    request.capturedAt, now-request.startedAt)
                                onResult(batch)
                            }
                        } finally { finishRequest() }
                    }
                    .setErrorListener { error ->
                        onStatus("Nhận diện gặp lỗi: ${error.message}")
                        finishRequest()
                    }.build()
                detector = ObjectDetector.createFromOptions(context.applicationContext, options)
                onStatus("AI sẵn sàng · 5 loại vật")
            } catch (e: Exception) {
                onStatus("Không tải được mô hình: ${e.message}")
            }
        }
    }

    fun setActive(value: Boolean) { active = value; generation++ }
    fun reserve(): Boolean = active && detector != null && busy.compareAndSet(false,true)
    fun cancelReservation() { busy.set(false) }

    /** Takes ownership of the ARCore Image. It is always closed on the worker. */
    fun submit(image: Image, mapping: ImageMapping, capturedAt: Long) {
        val submittedGeneration = generation
        worker.execute {
            try {
                val bitmap = image.use { cameraImage ->
                    if (!active || submittedGeneration != generation) return@use null
                    yuvToBitmap(cameraImage)
                }
                if (bitmap == null) { cancelReservation(); return@execute }
                val upright = if (mapping.rotation == 0) bitmap else {
                    val matrix = Matrix().apply { postRotate(mapping.rotation.toFloat()) }
                    Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,matrix,false)
                        .also { if (it !== bitmap) bitmap.recycle() }
                }
                val mpImage = BitmapImageBuilder(upright).build()
                pending = Request(mpImage,mapping,capturedAt,SystemClock.uptimeMillis(),submittedGeneration)
                detector!!.detectAsync(mpImage,capturedAt)
            } catch (e: Exception) {
                // Image.use has closed the CPU image, including when conversion fails.
                finishRequest()
                onStatus("Không xử lý được frame: ${e.message}")
            }
        }
    }

    private fun finishRequest() {
        pending?.image?.close()
        pending = null
        busy.set(false)
    }

    override fun close() {
        setActive(false)
        worker.execute { detector?.close(); detector = null; finishRequest() }
        worker.shutdown()
    }

    private fun yuvToBitmap(image: Image): Bitmap {
        val width = image.width
        val height = image.height
        val y = image.planes[0]; val u = image.planes[1]; val v = image.planes[2]
        val yb = y.buffer; val ub = u.buffer; val vb = v.buffer
        val yBase = yb.position(); val uBase = ub.position(); val vBase = vb.position()
        val pixels = IntArray(width*height)
        for (row in 0 until height) for (col in 0 until width) {
            val yy = (yb.get(yBase+row*y.rowStride+col*y.pixelStride).toInt() and 255)-16
            val uu = (ub.get(uBase+(row/2)*u.rowStride+(col/2)*u.pixelStride).toInt() and 255)-128
            val vv = (vb.get(vBase+(row/2)*v.rowStride+(col/2)*v.pixelStride).toInt() and 255)-128
            val luminance = 298*yy.coerceAtLeast(0)
            val r = ((luminance+409*vv+128) shr 8).coerceIn(0,255)
            val g = ((luminance-100*uu-208*vv+128) shr 8).coerceIn(0,255)
            val b = ((luminance+516*uu+128) shr 8).coerceIn(0,255)
            pixels[row*width+col] = (255 shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(pixels,width,height,Bitmap.Config.ARGB_8888)
    }
}
