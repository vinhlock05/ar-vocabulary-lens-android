package vn.edu.se405.arvocabulary

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.*
import com.google.ar.core.*
import com.google.ar.core.exceptions.*

class MainActivity : Activity() {
    private lateinit var surface: GLSurfaceView
    private lateinit var overlay: DetectionOverlay
    private lateinit var detector: FrameDetector
    private lateinit var renderer: ArRenderer
    private lateinit var arStatus: TextView
    private lateinit var aiStatus: TextView
    private lateinit var metrics: TextView
    private lateinit var hint: TextView
    private lateinit var placeButton: Button
    private lateinit var wordsRow: LinearLayout
    private var session: Session? = null
    private var installRequested=false
    private var permissionRequested=false
    private var selectedWord: String? = null
    private var shownWords = emptyList<String>()
    private var lastResultAt=0L
    private var lastNoticeAt=0L
    private var active=false
    private var resultCounter=0
    private var counterStarted=0L
    private var resultRate=0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        detector=FrameDetector(this,{ batch -> runOnUiThread {
            if (active && !isDestroyed) showDetections(batch)
        } },{ message -> runOnUiThread { if (!isDestroyed) aiStatus.text=message } })
        renderer=ArRenderer(detector,{ windowManager.defaultDisplay.rotation },{ scene -> runOnUiThread {
            if (active && !isDestroyed) {
                overlay.scene=scene; overlay.invalidate(); arStatus.text=scene.message
                if (SystemClock.uptimeMillis()-lastResultAt > 700) updateWords(emptyList())
                if (SystemClock.uptimeMillis()-lastNoticeAt > 5000 && !overlay.placing) {
                    hint.text=if (selectedWord == null) "Hướng camera vào vật → chạm tên để chọn từ."
                        else "Đã chọn '$selectedWord'. Bấm Đặt thẻ AR, rồi chạm mặt bàn."
                }
            }
        } },{ message -> runOnUiThread { if (!isDestroyed) notice(message) } })
        surface.setEGLContextClientVersion(2)
        surface.preserveEGLContextOnPause=true
        surface.setRenderer(renderer)
        overlay.onChoose={ chooseWord(it) }
        overlay.onPlace={ x,y -> selectedWord?.let { word -> renderer.place(word,x,y) } }
    }

    private fun buildUi() {
        val root=FrameLayout(this).apply { setBackgroundColor(Color.rgb(8,19,33)) }
        root.setOnApplyWindowInsetsListener { view,insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars=insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom)
            } else view.setPadding(insets.systemWindowInsetLeft,insets.systemWindowInsetTop,
                insets.systemWindowInsetRight,insets.systemWindowInsetBottom)
            insets
        }
        surface=GLSurfaceView(this)
        root.addView(surface,FrameLayout.LayoutParams(-1,-1))
        overlay=DetectionOverlay(this)
        root.addView(overlay,FrameLayout.LayoutParams(-1,-1))
        val top=panel()
        top.addView(text("SE405  /  MOBILE AR",11,Color.rgb(98,230,187)))
        top.addView(text("AR Vocabulary Lens",25,Color.WHITE).apply { typeface=Typeface.DEFAULT_BOLD })
        arStatus=text("Đang khởi động AR…",12)
        aiStatus=text("Đang tải mô hình trên thiết bị…",12)
        metrics=text("AI: —  ·  Kết quả: —/s  ·  Tuổi frame: —",11,Color.rgb(151,174,197))
        top.addView(arStatus); top.addView(aiStatus); top.addView(metrics)
        root.addView(top,FrameLayout.LayoutParams(-1,-2,Gravity.TOP).apply { setMargins(dp(12),dp(12),dp(12),0) })

        val bottom=panel()
        bottom.addView(text("BỘ VẬT DEMO",10,Color.rgb(98,230,187)))
        bottom.addView(text("bottle  ·  cup  ·  book  ·  chair  ·  laptop",12))
        wordsRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        bottom.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled=false; addView(wordsRow) })
        hint=text("Hướng camera vào vật → chạm tên để chọn từ.",13)
        bottom.addView(hint)
        val buttons=LinearLayout(this)
        placeButton=Button(this).apply {
            text="Đặt thẻ AR"; isAllCaps=false; isEnabled=false
            setOnClickListener {
                this@MainActivity.overlay.placing=!this@MainActivity.overlay.placing
                text=if (this@MainActivity.overlay.placing) "Xong đặt thẻ" else "Đặt thẻ AR"
                notice(if (this@MainActivity.overlay.placing) "Chạm mặt bàn để đặt '$selectedWord'. Tâm xanh: có mặt phẳng."
                    else "Có thể chọn từ khác hoặc tiếp tục nhận diện.")
            }
        }
        buttons.addView(placeButton,LinearLayout.LayoutParams(0,dp(48),1f))
        buttons.addView(Button(this).apply {
            text="Xóa thẻ"; isAllCaps=false
            setOnClickListener { renderer.clear(); notice("Đã yêu cầu xóa các thẻ AR.") }
        },LinearLayout.LayoutParams(0,dp(48),1f))
        bottom.addView(buttons)
        bottom.addView(text("Thẻ neo tại mặt bàn; không tự chạy theo vật di chuyển.",10,Color.rgb(151,174,197)))
        root.addView(bottom,FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM).apply { setMargins(dp(12),0,dp(12),dp(12)) })
        setContentView(root)
    }

    private fun showDetections(batch: DetectionBatch) {
        overlay.detections=batch; overlay.invalidate()
        val now=SystemClock.uptimeMillis()
        lastResultAt=batch.capturedAt
        if (counterStarted == 0L) counterStarted=now
        resultCounter++
        if (now-counterStarted >= 1000) {
            resultRate=resultCounter*1000f/(now-counterStarted)
            resultCounter=0; counterStarted=now
        }
        metrics.text="AI: ${batch.inferenceMs} ms  ·  Kết quả: %.1f/s  ·  Tuổi frame: %d ms".format(resultRate,now-batch.capturedAt)
        updateWords(if (now-batch.capturedAt < 700) batch.items.map { it.word }.distinct() else emptyList())
    }

    private fun updateWords(words: List<String>) {
        if (words == shownWords) return
        shownWords=words; wordsRow.removeAllViews()
        words.forEach { word -> wordsRow.addView(Button(this).apply {
            text=word; isAllCaps=false; minWidth=dp(64)
            setOnClickListener { chooseWord(word) }
        },LinearLayout.LayoutParams(-2,dp(42))) }
    }
    private fun chooseWord(word: String) {
        selectedWord=word; placeButton.isEnabled=true
        overlay.placing=false; placeButton.text="Đặt thẻ AR"
        notice("Đã chọn '$word'. Bấm Đặt thẻ AR, rồi chạm mặt bàn.")
    }
    private fun notice(message: String) { hint.text=message; lastNoticeAt=SystemClock.uptimeMillis() }

    override fun onResume() {
        super.onResume()
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            if (!permissionRequested) {
                permissionRequested=true; requestPermissions(arrayOf(Manifest.permission.CAMERA),100)
            } else arStatus.text="Cần quyền camera. Mở Cài đặt ứng dụng để cấp quyền rồi quay lại."
            return
        }
        startAr()
    }

    private fun startAr() {
        if (active) return
        try {
            if (session == null) {
                when (ArCoreApk.getInstance().requestInstall(this,!installRequested)) {
                    ArCoreApk.InstallStatus.INSTALL_REQUESTED -> { installRequested=true; return }
                    ArCoreApk.InstallStatus.INSTALLED -> Unit
                }
                val created=Session(this)
                try {
                    val config=Config(created).apply {
                        planeFindingMode=Config.PlaneFindingMode.HORIZONTAL
                        focusMode=Config.FocusMode.AUTO
                        updateMode=Config.UpdateMode.LATEST_CAMERA_IMAGE
                    }
                    created.configure(config)
                    val manager=getSystemService(CameraManager::class.java)
                    renderer.sensorOrientation=manager.getCameraCharacteristics(created.cameraConfig.cameraId)
                        .get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
                    session=created
                } catch (e: Exception) { created.close(); throw e }
            }
            session!!.resume()
            renderer.session=session
            active=true; detector.setActive(true)
            surface.onResume()
        } catch (e: Exception) {
            arStatus.text=when(e) {
                is UnavailableDeviceNotCompatibleException -> "Máy này không hỗ trợ ARCore. Cần điện thoại Android tương thích."
                is UnavailableUserDeclinedInstallationException -> "Cần cài Google Play Services for AR. Mở lại app để thử."
                is UnavailableApkTooOldException,is UnavailableArcoreNotInstalledException -> "Hãy cài/cập nhật Google Play Services for AR rồi mở lại app."
                is CameraNotAvailableException -> "Camera đang bận. Đóng ứng dụng dùng camera rồi mở lại."
                else -> "Không khởi động được AR: ${e.message}"
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int,permissions: Array<out String>,grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if (requestCode == 100 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startAr()
        else arStatus.text="Cần quyền camera để nhận diện và chạy AR."
    }
    override fun onPause() {
        active=false; detector.setActive(false)
        surface.onPause(); session?.pause()
        overlay.detections=null; overlay.scene=SceneState("AR tạm dừng")
        updateWords(emptyList())
        super.onPause()
    }
    override fun onDestroy() {
        renderer.session=null; renderer.releaseAnchors()
        session?.close(); session=null; detector.close()
        super.onDestroy()
    }
    private fun dp(value: Int)=(value*resources.displayMetrics.density).toInt()
    private fun text(value: String,size: Int,color: Int=Color.rgb(221,233,244))=TextView(this).apply {
        text=value; textSize=size.toFloat(); setTextColor(color); setPadding(0,dp(3),0,dp(3))
    }
    private fun panel()=LinearLayout(this).apply {
        orientation=LinearLayout.VERTICAL; setPadding(dp(16),dp(12),dp(16),dp(12))
        background=GradientDrawable().apply { setColor(Color.argb(225,8,19,33)); cornerRadius=dp(18).toFloat() }
    }
}
