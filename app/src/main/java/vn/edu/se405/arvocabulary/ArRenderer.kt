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
        /** Tries each screen point in order; [atObject] means points came from a detection box. */
        data class Place(val word: String,val points: List<Pair<Float,Float>>,val atObject: Boolean): Command
        data object Clear: Command
    }
    fun place(word: String,x: Float,y: Float) { commands.add(Command.Place(word,listOf(x to y),false)) }
    fun placeAtObject(word: String,points: List<Pair<Float,Float>>) {
        commands.add(Command.Place(word,points,true))
    }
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
                        val hit = if (tracking) command.points.firstNotNullOfOrNull { (x,y) -> planeHit(frame,x,y) } else null
                        val where = if (command.atObject) "dưới vật" else "tại điểm chạm"
                        if (hit != null) {
                            // One card per word: re-tapping moves it instead of stacking duplicates.
                            anchors.filter { it.first == command.word }.forEach { it.second.detach() }
                            anchors.removeAll { it.first == command.word }
                            if (anchors.size >= MAX_ANCHORS) anchors.removeAt(0).second.detach()
                            anchors.add(command.word to hit.createAnchor())
                            onMessage("Đã neo '${command.word}' $where · thẻ đứng yên trên mặt bàn")
                        } else onMessage("Chưa thấy mặt bàn $where. Lia máy chậm quanh vật rồi chạm lại.")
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
                    !tracking -> trackingHint(camera.trackingFailureReason)
                    planeCount == 0 -> "Đang tìm mặt bàn"
                    else -> "AR đang theo dõi · $planeCount mặt phẳng"
                }
                onScene(SceneState(message,tracking,canPlace,
                    if (tracking) projectLabels(camera) else emptyList(),anchors.size,planeCount))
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
            Matrix.multiplyMV(clip,0,vp,0,floatArrayOf(p.tx(),p.ty(),p.tz(),1f),0)
            if (clip[3] <= 0f || clip[2] < -clip[3] || clip[2] > clip[3]) return@mapNotNull null
            val x=(clip[0]/clip[3]+1f)*width/2f
            val y=(1f-clip[1]/clip[3])*height/2f
            if (x !in 0f..width.toFloat() || y !in 0f..height.toFloat()) return@mapNotNull null
            WorldLabel(vocabularyFor(word),x,y,(height*projection[5]*0.035f/(2f*clip[3])).coerceIn(18f,70f))
        }
    }

    companion object {
        const val MAX_ANCHORS = 8
    }
}
