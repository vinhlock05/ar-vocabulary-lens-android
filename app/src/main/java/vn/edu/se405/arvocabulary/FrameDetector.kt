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
import java.nio.ByteBuffer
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
        val capturedAt: Long, val startedAt: Long, val generation: Int, val prepMs: Long)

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
                                    request.capturedAt, now-request.startedAt, request.prepMs)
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
                val prepStarted = SystemClock.uptimeMillis()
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
                val startedAt = SystemClock.uptimeMillis()
                pending = Request(mpImage,mapping,capturedAt,startedAt,submittedGeneration,startedAt-prepStarted)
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

    // Reused across frames: only the single worker thread touches them.
    private var yBytes = ByteArray(0)
    private var uBytes = ByteArray(0)
    private var vBytes = ByteArray(0)
    private var pixels = IntArray(0)

    private fun yuvToBitmap(image: Image): Bitmap {
        val (y, u, v) = image.planes
        yBytes = copyPlane(y.buffer, yBytes)
        uBytes = copyPlane(u.buffer, uBytes)
        vBytes = copyPlane(v.buffer, vBytes)
        val count = image.width * image.height
        if (pixels.size != count) pixels = IntArray(count)
        yuv420ToArgb(YuvPlanes(image.width, image.height, yBytes, y.rowStride, y.pixelStride,
            uBytes, vBytes, u.rowStride, u.pixelStride), pixels)
        return Bitmap.createBitmap(pixels, image.width, image.height, Bitmap.Config.ARGB_8888)
    }

    /** Bulk-copies a plane from its current position; reuses [reuse] when the size matches. */
    private fun copyPlane(buffer: ByteBuffer, reuse: ByteArray): ByteArray {
        val source = buffer.duplicate()
        val out = if (reuse.size == source.remaining()) reuse else ByteArray(source.remaining())
        source.get(out)
        return out
    }
}
