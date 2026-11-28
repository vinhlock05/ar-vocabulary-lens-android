package vn.edu.se405.arvocabulary

import org.junit.Assert.*
import org.junit.Test

class GeometryTest {
    private val basis = floatArrayOf(10f,20f,410f,20f,10f,220f)
    @Test fun rotatedBoxesMapBackToTheSameRawRegion() {
        val expected = Box(50f,40f,130f,100f)
        val cases = listOf(
            0 to floatArrayOf(40f,20f,120f,80f),
            90 to floatArrayOf(120f,40f,180f,120f),
            180 to floatArrayOf(280f,120f,360f,180f),
            270 to floatArrayOf(20f,280f,80f,360f))
        cases.forEach { (rotation, b) ->
            assertEquals(expected, ImageMapping(400,200,rotation,basis).box(b[0],b[1],b[2],b[3]))
        }
    }
    @Test fun mappingHandlesCroppedPreview() {
        val mapping = ImageMapping(400,200,0,floatArrayOf(-100f,0f,700f,0f,-100f,400f))
        assertEquals(300f, mapping.point(200f,100f).first, 0.01f)
        assertEquals(200f, mapping.point(200f,100f).second, 0.01f)
    }
    @Test fun smoothingDoesNotMixClassesOrDuplicateOneOldMatch() {
        val old = Detection("cup",.9f,Box(0f,0f,100f,100f))
        val moved = Detection("cup",.8f,Box(10f,0f,110f,100f))
        val other = moved.copy(word="book")
        val result = smoothDetections(listOf(old), listOf(moved,moved,other))
        assertEquals(6.5f,result[0].box.left,0.001f)
        assertEquals(moved,result[1])
        assertEquals(other,result[2])
    }
    @Test fun stabilizerBridgesShortDropoutButExpiresFromLastActualDetection() {
        val stabilizer = DetectionStabilizer(graceMs = 350)
        val cup = Detection("cup", .9f, Box(0f,0f,100f,100f))
        assertEquals(listOf(cup), stabilizer.update(listOf(cup), 1000))
        assertEquals(listOf(cup), stabilizer.update(emptyList(), 1200))
        assertEquals(emptyList<Detection>(), stabilizer.update(emptyList(), 1351))
    }
    @Test fun stabilizerKeepsSameClassObjectsDistinctAndResets() {
        val stabilizer = DetectionStabilizer()
        val first = Detection("cup", .9f, Box(0f,0f,100f,100f))
        val second = Detection("cup", .8f, Box(200f,0f,300f,100f))
        stabilizer.update(listOf(first,second),1000)
        val results = stabilizer.update(listOf(first.copy(box=Box(10f,0f,110f,100f))),1100)
        assertEquals(2,results.size)
        assertEquals(4.5f,results[0].box.left,0.001f)
        assertEquals(second,results[1])
        stabilizer.reset()
        assertTrue(stabilizer.update(emptyList(),1150).isEmpty())
    }
}
