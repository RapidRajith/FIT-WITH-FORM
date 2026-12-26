package fitwithform.core

import com.google.gson.Gson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReplayParityTest {
    private data class Frame(val ms: Long, val points: Map<String, List<Double>>)
    private data class Event(val ms: Long, val outcome: RepOutcome,
                             val assessed: Set<String>, val errors: Set<String>)
    private data class Case(val name: String, val exercise: String, val side: String,
                            val view: String, val bar_y: Double?, val frames: List<Frame>,
                            val events: List<Event>, val variant: String?)

    @Test fun sharedReplays() {
        val cases = checkNotNull(javaClass.getResourceAsStream("/pose_replays.json"))
            .bufferedReader().use { Gson().fromJson(it, Array<Case>::class.java) }
        assertTrue(cases.isNotEmpty())
        for (case in cases) {
            val analyzer: ExerciseAnalyzer = when (case.exercise) {
                "squat" -> Squat(case.side, case.view, case.variant == "pause")
                "pushup" -> PushUp(case.side, case.view, knee = case.variant == "knee")
                "pullup" -> PullUp(checkNotNull(case.bar_y), case.side, case.variant == "chest-to-bar")
                "split", "lunge" -> SplitLeg(case.side, case.exercise == "split")
                else -> error(case.exercise)
            }
            repeat(2) {
                val actual = case.frames.mapNotNull { frame ->
                    analyzer.update(PoseFrame(frame.ms, frame.points.mapValues { (_, v) ->
                        Point(v[0], v[1], v[2])
                    }))
                }
                val expected = case.events.map { RepEvent(it.ms, it.outcome, it.assessed, it.errors) }
                assertEquals(expected, actual, case.name)
                analyzer.reset()
            }
        }
    }
}
