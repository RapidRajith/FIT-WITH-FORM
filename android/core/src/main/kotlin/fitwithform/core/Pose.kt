package fitwithform.core

data class Point(val x: Double, val y: Double, val confidence: Double)

data class PoseFrame(val timestampMs: Long, val landmarks: Map<String, Point>) {
    fun point(name: String): Point? = landmarks[name]?.takeIf {
        it.confidence.isFinite() && it.confidence >= 0.6 && it.x.isFinite() && it.y.isFinite()
    }
}

enum class RepOutcome {
    COMPLETED,
    INCOMPLETE,
    UNASSESSABLE,
}

data class RepEvent(
    val timestampMs: Long,
    val outcome: RepOutcome,
    val assessed: Set<String> = emptySet(),
    val errors: Set<String> = emptySet(),
)

interface ExerciseAnalyzer {
    fun update(frame: PoseFrame): RepEvent?
    fun reset()
}
