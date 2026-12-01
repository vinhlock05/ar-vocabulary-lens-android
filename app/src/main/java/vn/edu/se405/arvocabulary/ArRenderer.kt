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
    /** Placements still waiting for the table to be found under them (GL thread only). */
    private val pending = mutableListOf<Pending>()
    private sealed interface Command {
        /** Tries each screen point in order; a non-null [placement] means the points came from a detection box. */
        data class Place(val word: String,val points: List<Pair<Float,Float>>,val placement: ObjectPlacement?): Command
        data object Clear: Command
    }
    private data class Pending(val command: Command.Place,val until: Long,val announced: Boolean = false)
    fun place(word: String,x: Float,y: Float) { commands.add(Command.Place(word,listOf(x to y),null)) }
    fun placeAtObject(word: String,placement: ObjectPlacement) {
        commands.add(Command.Place(word,placement.front,placement))
    }
    fun clear() { commands.add(Command.Clear) }
    fun releaseAnchors() { anchors.forEach { it.second.detach() }; anchors.clear(); commands.clear(); pending.clear() }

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
            val now = SystemClock.uptimeMillis()
            while (true) {
                when (val command=commands.poll() ?: break) {
                    Command.Clear -> releaseAnchors()
                    is Command.Place -> {
                        pending.removeAll { it.command.word == command.word }
                        pending.add(Pending(command,now+PLACE_RETRY_MS))
                    }
                }
            }
            updatePending(frame,tracking,now)
            dropLostAnchors()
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
                // getAllTrackables also returns planes already merged into a bigger one (subsumed);
                // counting those made a single desk read as "21 planes".
                val planeCount = current.getAllTrackables(Plane::class.java).count { isUsablePlane(it) }
                val message = when {
                    // Anchors survive a tracking loss; say so, so the user does not re-place every card.
                    !tracking && anchors.isNotEmpty() -> trackingHint(camera.trackingFailureReason) + " · thẻ vẫn được giữ"
                    !tracking -> trackingHint(camera.trackingFailureReason)
                    planeCount == 0 -> "Đang tìm mặt bàn"
                    else -> "AR đang theo dõi · đã thấy mặt bàn"
                }
                onScene(SceneState(message,tracking,canPlace,
                    if (tracking) projectLabels(camera) else emptyList(),anchors.size,planeCount))
                lastUiAt=now
            }
        } catch (e: Exception) {
            onScene(SceneState("AR tạm dừng: ${e.javaClass.simpleName}"))
        }
    }

    /**
     * Retries each waiting placement every frame for up to [PLACE_RETRY_MS]: the table under an object
     * is often scanned a moment after the tap, so failing on the first frame was too strict.
     */
    private fun updatePending(frame: Frame,tracking: Boolean,now: Long) {
        val iterator = pending.listIterator()
        while (iterator.hasNext()) {
            val item = iterator.next()
            val where = if (item.command.placement != null) "dưới vật" else "tại điểm chạm"
            when {
                tracking && tryPlace(frame,item.command) -> {
                    iterator.remove()
                    onMessage("Đã neo '${item.command.word}' $where · thẻ đứng yên trên mặt bàn")
                }
                now >= item.until -> {
                    iterator.remove()
                    onMessage("Chưa thấy mặt bàn $where. Lia máy chậm quanh vật rồi chạm lại.")
                }
                !item.announced -> {
                    iterator.set(item.copy(announced = true))
                    onMessage("Đang tìm mặt bàn $where · giữ máy và lia chậm")
                }
            }
        }
    }

    private fun tryPlace(frame: Frame,command: Command.Place): Boolean {
        val hit = command.points.firstNotNullOfOrNull { (x,y) -> planeHit(frame,x,y) } ?: return false
        val anchor = command.placement?.let { anchorUnderObject(frame,hit,it) } ?: hit.createAnchor()
        // One card per word: re-tapping moves it instead of stacking duplicates.
        anchors.filter { it.first == command.word }.forEach { it.second.detach() }
        anchors.removeAll { it.first == command.word }
        if (anchors.size >= MAX_ANCHORS) anchors.removeAt(0).second.detach()
        anchors.add(command.word to anchor)
        return true
    }

    /**
     * Measures the object's width on the table from two base points, then anchors under the centre
     * of its footprint instead of at its front edge. Returns null (caller keeps the front hit) when
     * the width cannot be measured sensibly.
     */
    private fun anchorUnderObject(frame: Frame,front: HitResult,placement: ObjectPlacement): Anchor? {
        val plane = front.trackable as? Plane ?: return null
        fun onPlane(point: Pair<Float,Float>) =
            frame.hitTest(point.first,point.second).firstOrNull { it.trackable == plane }?.hitPose
        val left = onPlane(placement.baseLeft) ?: return null
        val right = onPlane(placement.baseRight) ?: return null
        val dx = right.tx()-left.tx(); val dy = right.ty()-left.ty(); val dz = right.tz()-left.tz()
        val width = kotlin.math.sqrt(dx*dx+dy*dy+dz*dz) / placement.sampledWidthRatio
        if (width !in MIN_OBJECT_WIDTH_M..MAX_OBJECT_WIDTH_M) return null
        val center = footprintCenter(front.hitPose.translation,frame.camera.pose.translation,
            plane.centerPose.yAxis,width)
        return plane.createAnchor(Pose(center,front.hitPose.rotationQuaternion))
    }

    /** ARCore gives up on an anchor for good when it reports STOPPED; remove it and tell the user. */
    private fun dropLostAnchors() {
        val lost = anchors.filter { it.second.trackingState == TrackingState.STOPPED }
        if (lost.isEmpty()) return
        anchors.removeAll(lost)
        onMessage("Mất thẻ '${lost.first().first}'. Chạm lại vật để neo lại.")
    }

    /**
     * A hit on a tracked, upward-facing plane. Hits inside the scanned polygon win; otherwise a hit
     * at most [POLYGON_MARGIN_M] past its edge still counts, since the patch right under an object
     * is often the last part of the table ARCore sees.
     */
    private fun planeHit(frame: Frame,x: Float,y: Float): HitResult? {
        val hits = frame.hitTest(x,y).filter { (it.trackable as? Plane)?.let(::isUsablePlane) == true }
        return hits.firstOrNull { (it.trackable as Plane).isPoseInPolygon(it.hitPose) }
            ?: hits.firstOrNull { nearPolygon(it.trackable as Plane,it.hitPose) }
    }

    /** A tracked, upward-facing plane (table, floor) that has not been merged into another plane. */
    private fun isUsablePlane(plane: Plane) = plane.trackingState == TrackingState.TRACKING &&
        plane.type == Plane.Type.HORIZONTAL_UPWARD_FACING && plane.subsumedBy == null

    private fun nearPolygon(plane: Plane,pose: Pose): Boolean {
        val local = plane.centerPose.inverse().transformPoint(pose.translation)
        val buffer = plane.polygon.duplicate().apply { rewind() }
        val polygon = FloatArray(buffer.remaining()).also { buffer.get(it) }
        return distanceOutsidePolygon(local[0],local[2],polygon) <= POLYGON_MARGIN_M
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
        const val PLACE_RETRY_MS = 1500L
        const val POLYGON_MARGIN_M = 0.10f
        const val MIN_OBJECT_WIDTH_M = 0.02f
        const val MAX_OBJECT_WIDTH_M = 1.0f
    }
}
