package vn.edu.se405.arvocabulary

/**
 * CPU copy of a YUV_420_888 camera image. Android guarantees the U and V planes share
 * row stride and pixel stride (pixel stride 1 = planar I420, 2 = semi-planar NV21/NV12).
 */
class YuvPlanes(
    val width: Int, val height: Int,
    val y: ByteArray, val yRowStride: Int, val yPixelStride: Int,
    val u: ByteArray, val v: ByteArray, val uvRowStride: Int, val uvPixelStride: Int,
)

/**
 * BT.601 limited-range YUV → ARGB, integer math. Works on plain arrays (copied once per plane)
 * instead of one ByteBuffer.get per pixel, which was the slowest step of the frame pipeline.
 */
fun yuv420ToArgb(p: YuvPlanes, out: IntArray) {
    for (row in 0 until p.height) {
        val yRow = row * p.yRowStride
        val uvRow = (row shr 1) * p.uvRowStride
        var o = row * p.width
        for (col in 0 until p.width) {
            val uvIndex = uvRow + (col shr 1) * p.uvPixelStride
            val luminance = 298 * ((p.y[yRow + col * p.yPixelStride].toInt() and 255) - 16).coerceAtLeast(0)
            val uu = (p.u[uvIndex].toInt() and 255) - 128
            val vv = (p.v[uvIndex].toInt() and 255) - 128
            val r = ((luminance + 409 * vv + 128) shr 8).coerceIn(0, 255)
            val g = ((luminance - 100 * uu - 208 * vv + 128) shr 8).coerceIn(0, 255)
            val b = ((luminance + 516 * uu + 128) shr 8).coerceIn(0, 255)
            out[o++] = (255 shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
}
