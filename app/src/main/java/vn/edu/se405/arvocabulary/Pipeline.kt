package vn.edu.se405.arvocabulary

/** The four demo stages, in the order the presenter walks through them (matches the slides). */
enum class Stage(val label: String) {
    TRACKING("TRACKING"),
    PLANE("MẶT PHẲNG"),
    DETECTION("NHẬN DIỆN"),
    ANCHOR("ANCHOR"),
}

data class PipelineState(val tracking: Boolean, val planeReady: Boolean, val detecting: Boolean, val anchored: Boolean) {
    fun isDone(stage: Stage): Boolean = when (stage) {
        Stage.TRACKING -> tracking
        Stage.PLANE -> planeReady
        Stage.DETECTION -> detecting
        Stage.ANCHOR -> anchored
    }
    /**
     * First stage not reached yet, or null once a card is anchored: after that the object may leave
     * the frame (detection off) and the demo is still complete.
     */
    val nextStage: Stage? get() = if (anchored) null else Stage.values().firstOrNull { !isDone(it) }
}

/** Nothing counts as done while ARCore is not tracking: planes, boxes and anchors are unreliable then. */
fun pipelineState(scene: SceneState, hasLiveDetections: Boolean) = PipelineState(
    tracking = scene.tracking,
    planeReady = scene.tracking && scene.planeCount > 0,
    detecting = scene.tracking && hasLiveDetections,
    anchored = scene.tracking && scene.anchorCount > 0,
)

/** One concrete instruction for the next stage, shown in the bottom panel. */
fun nextStepHint(state: PipelineState): String = when (state.nextStage) {
    Stage.TRACKING -> "Giữ máy ổn định và lia thật chậm để AR định vị."
    Stage.PLANE -> "Lia chậm qua mặt bàn có vân để tìm mặt phẳng."
    Stage.DETECTION -> "Đưa cốc, chai, sách, ghế hoặc laptop vào khung hình."
    Stage.ANCHOR -> "Chạm vào khung xanh để neo thẻ từ vựng."
    null -> "Đi vòng quanh bàn: thẻ vẫn đứng yên tại chỗ."
}
