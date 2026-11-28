package vn.edu.se405.arvocabulary

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import com.google.ar.core.*
import com.google.ar.core.exceptions.NotYetAvailableException
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class ArRenderer(private val detector: FrameDetector, private val displayRotation: () -> Int,
    private val onScene: (SceneState) -> Unit, private val onMessage: (String) -> Unit) : GLSurfaceView.Renderer {
    @Volatile var session: Session? = null
    @Volatile var sensorOrientation: Int = 90
    private val background = CameraBackground()
    private var width = 1; private var height = 1
    private var lastDetectionAt = 0L; private var lastUiAt = 0L
    private val commands = ConcurrentLinkedQueue<Command>()
    private val anchors = mutableListOf<Pair<String,Anchor>>()
    private sealed interface Command {
        data class Place(val word: String,val x: Float,val y: Float): Command
        data object Clear: Command
    }
    fun place(word: String,x: Float,y: Float) { commands.add(Command.Place(word,x,y)) }
    fun clear() { commands.add(Command.Clear) }
    fun releaseAnchors() { anchors.forEach { it.second.detach() }; anchors.clear(); commands.clear() }

    override fun onSurfaceCreated(gl: GL10?,config: EGLConfig?) {
        GLES20.glClearColor(0.03f,0.07f,0.12f,1f)
        background.create()
    }
    override fun onSurfaceChanged(gl: GL10?,width: Int,height: Int) {
        this.width=width; this.height=height; GLES20.glViewport(0,0,width,height)
    }
    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val current = session ?: return
        try {
            val rotation = displayRotation()
            current.setDisplayGeometry(rotation,width,height)
            current.setCameraTextureName(background.textureId)
            val frame = current.update()
            background.draw(frame)
            val camera = frame.camera
            val tracking = camera.trackingState == TrackingState.TRACKING
            while (true) {
                when (val command=commands.poll() ?: break) {
                    Command.Clear -> releaseAnchors()
                    is Command.Place -> {
                        val hit = if (tracking) planeHit(frame,command.x,command.y) else null
                        if (hit != null) {
                            if (anchors.size >= 8) anchors.removeAt(0).second.detach()
                            anchors.add(command.word to hit.createAnchor())
                            onMessage("Đã đặt '${command.word}' · thẻ neo tại mặt bàn")
                        } else onMessage("Chưa thấy mặt bàn tại điểm chạm. Lia máy chậm rồi thử lại.")
                    }
                }
            }
            val now = SystemClock.uptimeMillis()
            if (tracking && now-lastDetectionAt >= 150 && detector.reserve()) {
                try {
                    val image = frame.acquireCameraImage()
                    try {
                        val basis = FloatArray(6)
                        frame.transformCoordinates2d(Coordinates2d.IMAGE_PIXELS,
                            floatArrayOf(0f,0f,image.width.toFloat(),0f,0f,image.height.toFloat()),
                            Coordinates2d.VIEW,basis)
                        val imageRotation = (sensorOrientation-rotation*90+360)%360
                        detector.submit(image,ImageMapping(image.width,image.height,imageRotation,basis),now)
                        lastDetectionAt = now
                    } catch (e: Exception) { image.close(); detector.cancelReservation(); throw e }
                } catch (_: NotYetAvailableException) { detector.cancelReservation() }
                catch (e: Exception) { detector.cancelReservation(); throw e }
            }
            if (now-lastUiAt >= 33) {
                val canPlace = tracking && planeHit(frame,width/2f,height/2f) != null
                val planeCount = current.getAllTrackables(Plane::class.java).count {
                    it.trackingState == TrackingState.TRACKING && it.type == Plane.Type.HORIZONTAL_UPWARD_FACING
                }
                val message = when {
                    !tracking -> "Lia máy chậm để AR định vị · ${camera.trackingFailureReason}"
                    planeCount == 0 -> "Đang tìm mặt bàn · lia camera chậm qua bề mặt có họa tiết"
                    else -> "AR đang theo dõi · $planeCount mặt phẳng · ${anchors.size}/8 thẻ"
                }
                onScene(SceneState(message,tracking,canPlace,
                    if (tracking) projectLabels(camera) else emptyList(),anchors.size))
                lastUiAt=now
            }
        } catch (e: Exception) {
            onScene(SceneState("AR tạm dừng: ${e.javaClass.simpleName}"))
        }
    }

    private fun planeHit(frame: Frame,x: Float,y: Float): HitResult? = frame.hitTest(x,y).firstOrNull {
        val plane=it.trackable as? Plane
        plane != null && plane.trackingState == TrackingState.TRACKING &&
            plane.type == Plane.Type.HORIZONTAL_UPWARD_FACING && plane.isPoseInPolygon(it.hitPose)
    }

    /** Screen-facing labels projected from real 3D anchors; no depth occlusion in this MVP. */
    private fun projectLabels(camera: Camera): List<WorldLabel> {
        val view=FloatArray(16); val projection=FloatArray(16); val vp=FloatArray(16)
        camera.getViewMatrix(view,0); camera.getProjectionMatrix(projection,0,0.05f,50f)
        Matrix.multiplyMM(vp,0,projection,0,view,0)
        return anchors.mapNotNull { (word,anchor) ->
            if (anchor.trackingState != TrackingState.TRACKING) return@mapNotNull null
            val p=anchor.pose
            val clip=FloatArray(4)
            Matrix.multiplyMV(clip,0,vp,0,floatArrayOf(p.tx(),p.ty()+0.06f,p.tz(),1f),0)
            if (clip[3] <= 0f || clip[2] < -clip[3] || clip[2] > clip[3]) return@mapNotNull null
            val x=(clip[0]/clip[3]+1f)*width/2f
            val y=(1f-clip[1]/clip[3])*height/2f
            if (x !in 0f..width.toFloat() || y !in 0f..height.toFloat()) return@mapNotNull null
            WorldLabel(word,x,y,(height*projection[5]*0.035f/(2f*clip[3])).coerceIn(18f,70f))
        }
    }
}
