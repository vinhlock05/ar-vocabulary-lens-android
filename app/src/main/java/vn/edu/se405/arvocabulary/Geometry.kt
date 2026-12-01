package vn.edu.se405.arvocabulary

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun contains(x: Float, y: Float) = x in left..right && y in top..bottom
    fun iou(other: Box): Float {
        val area = max(0f, min(right, other.right) - max(left, other.left)) *
            max(0f, min(bottom, other.bottom) - max(top, other.top))
        val union = (right-left)*(bottom-top) + (other.right-other.left)*(other.bottom-other.top) - area
        return if (union > 0f) area / union else 0f
    }
    fun blend(next: Box, weight: Float = 0.65f) = Box(
        left + (next.left-left)*weight, top + (next.top-top)*weight,
        right + (next.right-right)*weight, bottom + (next.bottom-bottom)*weight)

    /**
     * Screen points for anchoring a card at a detected object. [ObjectPlacement.front] is tried best
     * first: the bottom edge (where the object meets the table), the table just in front, a point just
     * inside the box, then the edge left and right of centre. The two base points measure its width.
     */
    fun placement(gapPx: Float, viewHeight: Float): ObjectPlacement {
        val centerX = (left + right) / 2f
        val width = right - left
        val edgeY = bottom - (bottom - top) * 0.02f
        val front = listOf(centerX to edgeY, centerX to bottom + gapPx, centerX to bottom - (bottom - top) * 0.08f,
            left + width * 0.25f to edgeY, right - width * 0.25f to edgeY)
            .filter { it.second in 0f..viewHeight }
        return ObjectPlacement(front, left + width * BASE_INSET to edgeY, right - width * BASE_INSET to edgeY,
            1f - 2f * BASE_INSET)
    }
}

/** Width samples sit this far inside the box corners, where boxes are least reliable. */
const val BASE_INSET = 0.2f
/** A card never moves more than this from the front edge, whatever the measured width. */
const val MAX_FOOTPRINT_SHIFT_M = 0.10f

/** [sampledWidthRatio]: share of the box width between [baseLeft] and [baseRight]. */
data class ObjectPlacement(val front: List<Pair<Float, Float>>, val baseLeft: Pair<Float, Float>,
    val baseRight: Pair<Float, Float>, val sampledWidthRatio: Float)

/**
 * The box's bottom edge hits the table at the object's front. Moves that point half the object's
 * width further from the camera (along the table) so the card sits under the object's centre and
 * stays there when the user walks around it.
 */
fun footprintCenter(front: FloatArray, camera: FloatArray, up: FloatArray, objectWidthM: Float): FloatArray {
    if (objectWidthM.isNaN() || objectWidthM <= 0f) return front.copyOf()
    val d = FloatArray(3) { front[it] - camera[it] }
    val alongUp = d[0]*up[0] + d[1]*up[1] + d[2]*up[2]
    val flat = FloatArray(3) { d[it] - alongUp * up[it] }
    val length = sqrt(flat[0]*flat[0] + flat[1]*flat[1] + flat[2]*flat[2])
    if (length < 1e-3f) return front.copyOf()
    val shift = min(objectWidthM / 2f, MAX_FOOTPRINT_SHIFT_M)
    return FloatArray(3) { front[it] + flat[it] / length * shift }
}

/**
 * 0 when (x, z) is inside [polygon] (x,z pairs in the plane's local frame), otherwise the distance
 * to its nearest edge. Lets a hit just past the scanned area still count as "on the table".
 */
fun distanceOutsidePolygon(x: Float, z: Float, polygon: FloatArray): Float {
    val n = polygon.size / 2
    if (n < 3) return Float.POSITIVE_INFINITY
    var inside = false
    var nearest = Float.POSITIVE_INFINITY
    for (i in 0 until n) {
        val ax = polygon[2*i]; val az = polygon[2*i+1]
        val j = (i + 1) % n
        val bx = polygon[2*j]; val bz = polygon[2*j+1]
        if ((az > z) != (bz > z) && x < (bx - ax) * (z - az) / (bz - az) + ax) inside = !inside
        val ex = bx - ax; val ez = bz - az
        val lengthSq = ex*ex + ez*ez
        val t = if (lengthSq > 0f) (((x - ax)*ex + (z - az)*ez) / lengthSq).coerceIn(0f, 1f) else 0f
        val dx = x - (ax + t*ex); val dz = z - (az + t*ez)
        nearest = min(nearest, sqrt(dx*dx + dz*dz))
    }
    return if (inside) 0f else nearest
}

/** Maps detector coordinates in the rotated bitmap back to raw CPU pixels, then to AR view. */
data class ImageMapping(val width: Int, val height: Int, val rotation: Int, val viewBasis: FloatArray) {
    fun point(x: Float, y: Float): Pair<Float, Float> {
        val raw = when (rotation) {
            90 -> y to height - x
            180 -> width - x to height - y
            270 -> width - y to x
            else -> x to y
        }
        val u = raw.first / width
        val v = raw.second / height
        return (viewBasis[0] + u*(viewBasis[2]-viewBasis[0]) + v*(viewBasis[4]-viewBasis[0])) to
            (viewBasis[1] + u*(viewBasis[3]-viewBasis[1]) + v*(viewBasis[5]-viewBasis[1]))
    }
    fun box(left: Float, top: Float, right: Float, bottom: Float): Box {
        val points = listOf(point(left,top), point(right,top), point(left,bottom), point(right,bottom))
        return Box(points.minOf { it.first }, points.minOf { it.second },
            points.maxOf { it.first }, points.maxOf { it.second })
    }
}

data class Detection(val word: String, val score: Float, val box: Box)
/** [prepMs]: YUV → bitmap + rotation; [inferenceMs]: MediaPipe call to callback. */
data class DetectionBatch(val items: List<Detection>, val capturedAt: Long, val inferenceMs: Long, val prepMs: Long = 0)
/** [x],[y]: the anchor point on the table, projected to the screen. */
data class WorldLabel(val entry: VocabularyEntry, val x: Float, val y: Float, val sizePx: Float)
data class SceneState(val message: String, val tracking: Boolean = false,
    val canPlace: Boolean = false, val labels: List<WorldLabel> = emptyList(), val anchorCount: Int = 0,
    val planeCount: Int = 0)

/** Conservative smoothing within one class; does not claim persistent object identity. */
fun smoothDetections(previous: List<Detection>, current: List<Detection>): List<Detection> {
    val unused = previous.toMutableList()
    return current.map { detection ->
        val match = unused.filter { it.word == detection.word }
            .maxByOrNull { it.box.iou(detection.box) }
        if (match != null && match.box.iou(detection.box) > 0.35f) {
            unused.remove(match)
            detection.copy(box = match.box.blend(detection.box))
        } else detection
    }
}

/** Keeps short detector dropouts from flashing while bounding how long a stale box can remain. */
class DetectionStabilizer(private val graceMs: Long = 350L) {
    private data class Track(val detection: Detection, val lastSeen: Long)
    private var tracks = emptyList<Track>()

    fun reset() { tracks = emptyList() }

    fun update(current: List<Detection>, capturedAt: Long): List<Detection> {
        val unmatched = tracks.filter { capturedAt >= it.lastSeen && capturedAt - it.lastSeen <= graceMs }.toMutableList()
        val updated = current.map { detection ->
            val match = unmatched.filter { it.detection.word == detection.word }
                .maxByOrNull { it.detection.box.iou(detection.box) }
            val overlap = match?.detection?.box?.iou(detection.box) ?: 0f
            if (match != null && overlap > 0.35f) {
                unmatched.remove(match)
                // Follow larger movement faster to limit lag during camera motion.
                val weight = if (overlap < 0.65f) 0.8f else 0.45f
                Track(detection.copy(box = match.detection.box.blend(detection.box, weight)), capturedAt)
            } else Track(detection, capturedAt)
        }
        tracks = updated + unmatched
        return tracks.map { it.detection }
    }
}
