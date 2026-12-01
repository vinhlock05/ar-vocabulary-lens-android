package vn.edu.se405.arvocabulary

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sqrt

class PlacementAndVocabularyTest {
    private fun assertPoint(expected: FloatArray, actual: FloatArray) =
        assertArrayEquals(expected, actual, 1e-4f)

    @Test fun placementTriesBottomEdgeThenTableInFrontThenInsideTheBox() {
        val placement = Box(100f,200f,300f,400f).placement(gapPx = 30f, viewHeight = 1000f)
        assertEquals(listOf(200f to 396f, 200f to 430f, 200f to 384f, 150f to 396f, 250f to 396f), placement.front)
    }
    @Test fun placementSamplesBaseWidthInsideTheBoxCorners() {
        val placement = Box(100f,200f,300f,400f).placement(gapPx = 30f, viewHeight = 1000f)
        assertEquals(140f to 396f, placement.baseLeft)
        assertEquals(260f to 396f, placement.baseRight)
        assertEquals(0.6f, placement.sampledWidthRatio, 1e-6f)
    }
    @Test fun placementDropsPointsOutsideTheView() {
        val placement = Box(100f,800f,300f,990f).placement(gapPx = 30f, viewHeight = 1000f)
        assertTrue(placement.front.all { it.second in 0f..1000f })
        assertFalse(placement.front.contains(200f to 1020f))
    }

    @Test fun footprintCenterMovesFrontEdgeAwayFromCameraByHalfTheWidth() {
        val center = footprintCenter(front = floatArrayOf(0f,0f,-1f), camera = floatArrayOf(0f,0.4f,0f),
            up = floatArrayOf(0f,1f,0f), objectWidthM = 0.08f)
        assertPoint(floatArrayOf(0f,0f,-1.04f), center)
    }
    @Test fun footprintCenterShiftIsCappedForWideObjects() {
        val center = footprintCenter(floatArrayOf(0f,0f,-1f), floatArrayOf(0f,0.4f,0f), floatArrayOf(0f,1f,0f), 0.6f)
        assertPoint(floatArrayOf(0f,0f,-1f - MAX_FOOTPRINT_SHIFT_M), center)
    }
    @Test fun footprintCenterKeepsFrontWhenCameraIsStraightAbove() {
        val center = footprintCenter(floatArrayOf(0.2f,0f,-1f), floatArrayOf(0.2f,0.5f,-1f), floatArrayOf(0f,1f,0f), 0.08f)
        assertPoint(floatArrayOf(0.2f,0f,-1f), center)
    }
    @Test fun footprintCenterIgnoresInvalidWidth() {
        val front = floatArrayOf(0f,0f,-1f)
        assertPoint(front, footprintCenter(front, floatArrayOf(0f,0.4f,0f), floatArrayOf(0f,1f,0f), Float.NaN))
        assertPoint(front, footprintCenter(front, floatArrayOf(0f,0.4f,0f), floatArrayOf(0f,1f,0f), -0.1f))
    }

    private val square = floatArrayOf(-0.5f,-0.5f, 0.5f,-0.5f, 0.5f,0.5f, -0.5f,0.5f)
    @Test fun pointInsidePolygonIsAtDistanceZero() {
        assertEquals(0f, distanceOutsidePolygon(0.1f, -0.2f, square), 1e-6f)
    }
    @Test fun pointOutsidePolygonMeasuresToNearestEdge() {
        assertEquals(0.1f, distanceOutsidePolygon(0.6f, 0f, square), 1e-5f)
        assertEquals(sqrt(0.02f), distanceOutsidePolygon(0.6f, 0.6f, square), 1e-5f)
    }
    @Test fun degeneratePolygonIsTreatedAsFarAway() {
        assertEquals(Float.POSITIVE_INFINITY, distanceOutsidePolygon(0f, 0f, floatArrayOf(0f,0f, 1f,0f)), 0f)
    }

    @Test fun everyDemoClassHasPronunciationAndVietnameseMeaning() {
        listOf("bottle","cup","book","chair","laptop").forEach { word ->
            val entry = vocabularyFor(word)
            assertEquals(word, entry.word)
            assertTrue("$word ipa", entry.ipa.startsWith("/") && entry.ipa.endsWith("/"))
            assertTrue("$word meaning", entry.meaning.isNotBlank())
        }
        assertEquals("cái cốc", vocabularyFor("cup").meaning)
    }
    @Test fun unknownWordFallsBackWithoutCrashing() {
        val entry = vocabularyFor("banana")
        assertEquals("banana", entry.word)
        assertEquals("", entry.ipa)
        assertEquals("", entry.meaning)
    }
}
