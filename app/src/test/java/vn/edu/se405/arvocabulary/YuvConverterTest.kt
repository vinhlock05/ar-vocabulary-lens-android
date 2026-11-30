package vn.edu.se405.arvocabulary

import org.junit.Assert.assertArrayEquals
import org.junit.Test
import kotlin.random.Random

class YuvConverterTest {
    /** The original per-pixel conversion, kept here as the reference the fast path must match exactly. */
    private fun reference(p: YuvPlanes): IntArray = IntArray(p.width * p.height) { i ->
        val row = i / p.width; val col = i % p.width
        val yy = (p.y[row * p.yRowStride + col * p.yPixelStride].toInt() and 255) - 16
        val uu = (p.u[(row / 2) * p.uvRowStride + (col / 2) * p.uvPixelStride].toInt() and 255) - 128
        val vv = (p.v[(row / 2) * p.uvRowStride + (col / 2) * p.uvPixelStride].toInt() and 255) - 128
        val luminance = 298 * yy.coerceAtLeast(0)
        val r = ((luminance + 409 * vv + 128) shr 8).coerceIn(0, 255)
        val g = ((luminance - 100 * uu - 208 * vv + 128) shr 8).coerceIn(0, 255)
        val b = ((luminance + 516 * uu + 128) shr 8).coerceIn(0, 255)
        (255 shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun planes(width: Int, height: Int, yRowStride: Int, uvPixelStride: Int, seed: Int): YuvPlanes {
        val rnd = Random(seed)
        val uvRowStride = (width / 2) * uvPixelStride + 4 // padded rows, like real camera buffers
        return YuvPlanes(width, height,
            ByteArray(yRowStride * height).also { rnd.nextBytes(it) }, yRowStride, 1,
            ByteArray(uvRowStride * (height / 2)).also { rnd.nextBytes(it) },
            ByteArray(uvRowStride * (height / 2)).also { rnd.nextBytes(it) }, uvRowStride, uvPixelStride)
    }

    @Test fun matchesReferenceForPlanarAndSemiPlanarLayouts() {
        listOf(1, 2).forEach { uvPixelStride ->
            val p = planes(width = 64, height = 48, yRowStride = 72, uvPixelStride = uvPixelStride, seed = uvPixelStride)
            val out = IntArray(64 * 48)
            yuv420ToArgb(p, out)
            assertArrayEquals(reference(p), out)
        }
    }
}
