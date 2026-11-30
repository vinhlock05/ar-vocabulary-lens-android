package vn.edu.se405.arvocabulary

import kotlin.math.max
import kotlin.math.min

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
     * Screen points to hit-test when anchoring a card at a detected object, best first:
     * the table just in front of the object, then just inside its bottom edge.
     */
    fun placementPoints(gapPx: Float, viewHeight: Float): List<Pair<Float, Float>> {
        val centerX = (left + right) / 2f
        return listOf(centerX to bottom + gapPx, centerX to bottom - (bottom - top) * 0.08f)
            .filter { it.second in 0f..viewHeight }
    }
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
