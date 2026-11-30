package vn.edu.se405.arvocabulary

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.UnavailableApkTooOldException
import com.google.ar.core.exceptions.UnavailableArcoreNotInstalledException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException
import java.util.Locale

/** Lifecycle and wiring: ARCore session ↔ renderer (GL thread) ↔ detector (worker) ↔ HUD (UI thread). */
class MainActivity : Activity(), Hud.Actions {
    private lateinit var hud: Hud
    private lateinit var detector: FrameDetector
    private lateinit var renderer: ArRenderer
    private var session: Session? = null
    private var installRequested = false
    private var permissionRequested = false
    private var selectedWord: String? = null
    private var active = false
    private var lastScene = SceneState("")
    private var lastBatch: DetectionBatch? = null
    /** Frame age when the UI received [lastBatch] (camera capture → result on screen). */
    private var lastBatchAgeMs = 0L
    private var resultCounter = 0
    private var lastLogAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hud = Hud(this, this)
        setContentView(hud.root)
        detector = FrameDetector(this, { batch -> runOnUiThread { if (active && !isDestroyed) showDetections(batch) } },
            { message -> runOnUiThread { if (!isDestroyed) onDetectorStatus(message) } })
        @Suppress("DEPRECATION")
        renderer = ArRenderer(detector, { windowManager.defaultDisplay.rotation },
            { scene -> runOnUiThread { if (active && !isDestroyed) onScene(scene) } },
            { message -> runOnUiThread { if (!isDestroyed) hud.notice(message) } })
        hud.surface.setEGLContextClientVersion(2)
        hud.surface.preserveEGLContextOnPause = true
        hud.surface.setRenderer(renderer)
        hud.overlay.onPlaceAtObject = { word, box -> placeAt(word, box) }
        hud.overlay.onPlace = { x, y -> selectedWord?.let { renderer.place(it, x, y) } }
    }

    private fun onDetectorStatus(message: String) {
        hud.showAiStatus(message)
        // Only a model load failure is surfaced in the hint; per-frame errors stay in the detail line.
        if (message.startsWith(MODEL_LOAD_FAILED)) hud.notice(message, Long.MAX_VALUE / 2)
    }

    private fun placeAt(word: String, box: Box) {
        selectedWord = word
        hud.setManual(false)
        renderer.placeAtObject(word, box.placementPoints(dp(24f), hud.overlay.height.toFloat()))
    }

    // ── Hud.Actions ──────────────────────────────────────────
    override fun placeWord(word: String) {
        val box = hud.overlay.liveBoxFor(word)
        if (box != null) placeAt(word, box) else hud.notice("Không còn thấy '$word'. Hướng camera vào vật rồi chạm lại.")
    }

    override fun toggleManual() {
        val word = selectedWord
        if (word == null) { hud.notice("Chạm một khung xanh hoặc một từ trước để chọn từ."); return }
        val activating = !hud.overlay.placing
        hud.setManual(activating)
        hud.notice(if (activating) "Chạm lên mặt bàn để đặt '$word'. Vòng tròn xanh: có mặt phẳng." else "Đã thoát chế độ đặt thủ công.")
    }

    override fun clearCards() { renderer.clear(); hud.notice("Đã xóa các thẻ AR.") }

    // ── Detection results + metrics ──────────────────────────
    private fun showDetections(batch: DetectionBatch) {
        hud.overlay.detections = batch; hud.overlay.invalidate()
        lastBatch = batch
        resultCounter++
        val age = SystemClock.uptimeMillis() - batch.capturedAt
        lastBatchAgeMs = age
        hud.showWords(if (age < STALE_MS) batch.items.map { it.word }.distinct() else emptyList())
    }

    /** Scene updates arrive ~30/s whether or not ARCore is tracking, so metrics are logged from here. */
    private fun onScene(scene: SceneState) {
        lastScene = scene
        hud.showScene(scene)
        val now = SystemClock.uptimeMillis()
        if (lastLogAt == 0L) { lastLogAt = now; return }
        if (now - lastLogAt < 1000) return
        val rate = resultCounter * 1000f / (now - lastLogAt)
        resultCounter = 0; lastLogAt = now
        // AI fields only count if a result arrived in the last second; otherwise "na" (e.g. not tracking).
        val batch = lastBatch?.takeIf { now - it.capturedAt < 1000 }
        val ai = batch?.inferenceMs?.toString() ?: "na"
        val prep = batch?.prepMs?.toString() ?: "na"
        val age = batch?.let { lastBatchAgeMs.toString() } ?: "na"
        hud.showMetrics(String.format(Locale.US, "AI %s ms · TIỀN XỬ LÝ %s ms · %.1f KQ/S · TUỔI FRAME %s ms", ai, prep, rate, age))
        // One line per second; collected by tools/record_metrics.ps1 for the 10-minute run.
        Log.i(METRICS_TAG, String.format(Locale.US,
            "ai_ms=%s prep_ms=%s results_per_s=%.2f frame_age_ms=%s battery_c=%s tracking=%b planes=%d anchors=%d",
            ai, prep, rate, age, batteryCelsius()?.toString() ?: "na", scene.tracking, scene.planeCount, scene.anchorCount))
    }

    private fun batteryCelsius(): Float? = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        ?.takeIf { it != Int.MIN_VALUE }?.let { it / 10f }

    // ── Lifecycle ────────────────────────────────────────────
    override fun onResume() {
        super.onResume()
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            if (!permissionRequested) {
                permissionRequested = true; requestPermissions(arrayOf(Manifest.permission.CAMERA), CAMERA_REQUEST)
            } else hud.showStatus("Cần quyền camera. Mở Cài đặt ứng dụng để cấp quyền rồi quay lại.")
            return
        }
        startAr()
    }

    private fun startAr() {
        if (active) return
        try {
            val current = session ?: createSession() ?: return
            current.resume()
            renderer.session = current
            active = true; detector.setActive(true)
            // Fresh metrics window after every resume so a long pause does not skew results_per_s.
            lastBatch = null; resultCounter = 0; lastLogAt = 0L
            hud.surface.onResume()
        } catch (e: Exception) {
            hud.showStatus(when (e) {
                is UnavailableDeviceNotCompatibleException -> "Máy này không hỗ trợ ARCore."
                is UnavailableUserDeclinedInstallationException -> "Cần cài Google Play Services for AR. Mở lại app để thử."
                is UnavailableApkTooOldException, is UnavailableArcoreNotInstalledException -> "Hãy cài/cập nhật Google Play Services for AR."
                is CameraNotAvailableException -> "Camera đang bận. Đóng ứng dụng dùng camera rồi mở lại."
                else -> "Không khởi động được AR: ${e.message}"
            })
        }
    }

    /** Returns null while Google Play Services for AR is being installed. */
    private fun createSession(): Session? {
        when (ArCoreApk.getInstance().requestInstall(this, !installRequested)) {
            ArCoreApk.InstallStatus.INSTALL_REQUESTED -> { installRequested = true; return null }
            ArCoreApk.InstallStatus.INSTALLED -> Unit
        }
        val created = Session(this)
        try {
            created.configure(Config(created).apply {
                planeFindingMode = Config.PlaneFindingMode.HORIZONTAL
                focusMode = Config.FocusMode.AUTO
                updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
            })
            renderer.sensorOrientation = getSystemService(CameraManager::class.java)
                .getCameraCharacteristics(created.cameraConfig.cameraId)
                .get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        } catch (e: Exception) { created.close(); throw e }
        session = created
        return created
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == CAMERA_REQUEST && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startAr()
        else hud.showStatus("Cần quyền camera để nhận diện và chạy AR.")
    }

    override fun onPause() {
        active = false; detector.setActive(false)
        hud.surface.onPause(); session?.pause()
        hud.overlay.detections = null
        hud.showScene(SceneState("AR tạm dừng"))
        hud.showWords(emptyList())
        super.onPause()
    }

    override fun onDestroy() {
        renderer.session = null; renderer.releaseAnchors()
        session?.close(); session = null; detector.close()
        super.onDestroy()
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density

    private companion object {
        const val CAMERA_REQUEST = 100
        const val STALE_MS = 700L
        const val METRICS_TAG = "ARVL_METRICS"
        const val MODEL_LOAD_FAILED = "Không tải được mô hình"
    }
}
