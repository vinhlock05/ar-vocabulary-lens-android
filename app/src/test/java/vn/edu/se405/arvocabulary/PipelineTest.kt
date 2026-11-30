package vn.edu.se405.arvocabulary

import org.junit.Assert.*
import org.junit.Test

class PipelineTest {
    private fun scene(tracking: Boolean = true, planes: Int = 0, anchors: Int = 0) =
        SceneState("", tracking = tracking, planeCount = planes, anchorCount = anchors)

    @Test fun nothingIsDoneWhileNotTracking() {
        val state = pipelineState(scene(tracking = false, planes = 2, anchors = 1), hasLiveDetections = true)
        Stage.values().forEach { assertFalse(it.name, state.isDone(it)) }
        assertEquals(Stage.TRACKING, state.nextStage)
    }
    @Test fun stagesLightUpInSeminarOrder() {
        assertEquals(Stage.PLANE, pipelineState(scene(), false).nextStage)
        assertEquals(Stage.DETECTION, pipelineState(scene(planes = 1), false).nextStage)
        assertEquals(Stage.ANCHOR, pipelineState(scene(planes = 1), true).nextStage)
        val done = pipelineState(scene(planes = 1, anchors = 1), false)
        assertNull(done.nextStage)
        assertTrue(done.isDone(Stage.ANCHOR))
    }
    @Test fun hintAlwaysNamesTheNextAction() {
        assertTrue(nextStepHint(pipelineState(scene(), false)).contains("mặt bàn"))
        assertTrue(nextStepHint(pipelineState(scene(planes = 1), false)).contains("vào khung hình"))
        assertTrue(nextStepHint(pipelineState(scene(planes = 1), true)).contains("Chạm"))
        assertTrue(nextStepHint(pipelineState(scene(planes = 1, anchors = 1), false)).contains("vòng quanh"))
    }
}
