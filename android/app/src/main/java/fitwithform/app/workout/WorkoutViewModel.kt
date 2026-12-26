package fitwithform.app.workout

import androidx.lifecycle.ViewModel
import fitwithform.core.*

enum class Exercise(val title: String) { SQUAT("Squats"), PUSH("Push-ups"), PULL("Pull-ups") }
enum class Stage { SETUP, ACTIVE, PAUSED, FINISHED }

data class Totals(val clean: Int = 0, val flagged: Int = 0, val incomplete: Int = 0,
                  val unknown: Int = 0) {
    val completed get() = clean + flagged
    fun plus(event: RepEvent) = when (event.outcome) {
        RepOutcome.INCOMPLETE -> copy(incomplete = incomplete + 1)
        RepOutcome.UNASSESSABLE -> copy(unknown = unknown + 1)
        RepOutcome.COMPLETED -> if (event.errors.isEmpty()) copy(clean = clean + 1)
                                else copy(flagged = flagged + 1)
    }
}

class WorkoutViewModel : ViewModel() {
    var exercise = Exercise.SQUAT
        private set
    var front = true
        private set
    var side = "left"
        private set
    var demo = false
        private set
    var stage = Stage.SETUP
        private set
    var totals = Totals()
        private set
    @Volatile var generation = 0L
        private set
    var cue = ""
        private set
    var demoIndex = 0
        private set
    var tracking = false
        private set
    private var analyzer: ExerciseAnalyzer? = null
    private var lastTime = Long.MIN_VALUE
    val needsBar get() = exercise == Exercise.PULL && analyzer == null
    val view get() = if (front) "front" else "side"

    fun select(type: Exercise, frontal: Boolean, limb: String) {
        if (stage != Stage.SETUP) return
        exercise = type
        front = frontal || type == Exercise.PULL
        side = limb
    }

    fun start(replay: Boolean) {
        if (stage != Stage.SETUP) return
        demo = replay
        stage = Stage.ACTIVE
        reset()
    }

    private fun invalidate() {
        generation++
        lastTime = Long.MIN_VALUE
        tracking = false
        analyzer = null
        cue = ""
    }

    fun freshInput() {
        invalidate()
        if (stage != Stage.ACTIVE) return
        analyzer = when (exercise) {
            Exercise.SQUAT -> Squat(side, view)
            Exercise.PUSH -> PushUp(side, view)
            Exercise.PULL -> if (demo) PullUp(Demo.BAR, side) else null
        }
    }

    fun calibrate(y: Double) {
        if (exercise == Exercise.PULL && !demo && stage == Stage.ACTIVE) {
            invalidate()
            analyzer = PullUp(y, side)
        }
    }

    fun pause() {
        if (stage != Stage.ACTIVE) return
        stage = Stage.PAUSED
        invalidate()
    }

    fun resume() {
        if (stage != Stage.PAUSED) return
        stage = Stage.ACTIVE
        freshInput()
    }

    fun reset() {
        if (stage == Stage.FINISHED) return
        totals = Totals()
        demoIndex = 0
        freshInput()
    }

    fun finish() {
        if (stage == Stage.SETUP || stage == Stage.FINISHED) return
        stage = Stage.FINISHED
        invalidate()
    }

    fun setup() {
        stage = Stage.SETUP
        demo = false
        reset()
    }

    fun accept(token: Long, frame: PoseFrame) {
        if (token != generation || stage != Stage.ACTIVE || frame.timestampMs <= lastTime) return
        lastTime = frame.timestampMs
        if (demo) demoIndex++
        val joints = if (exercise == Exercise.SQUAT) listOf("hip","knee","ankle")
                     else listOf("shoulder","elbow","wrist")
        val sides = if (front && exercise != Exercise.PULL) listOf("left","right") else listOf(side)
        tracking = sides.all { s -> joints.all { frame.point("${s}_$it") != null } } &&
            (exercise != Exercise.PULL || frame.point("left_mouth") != null && frame.point("right_mouth") != null)
        val event = analyzer?.update(frame) ?: return
        totals = totals.plus(event)
        cue = when (event.outcome) {
            RepOutcome.UNASSESSABLE -> "Tracking lost. Return to the starting position."
            RepOutcome.INCOMPLETE -> "Incomplete. Reach full depth or height, then return."
            RepOutcome.COMPLETED -> event.errors.joinToString(" ") { cues[it] ?: it.replace('_',' ') }
                .ifEmpty { "Rep complete" }
        }
    }

    private val cues = mapOf(
        "knees_inward" to "Keep knees aligned over feet.",
        "torso_lean" to "Keep your torso more upright.",
        "heel_lift" to "Keep heels down.",
        "insufficient_depth" to "Aim for a deeper squat within your range.",
        "hip_pike" to "Lower your hips.",
        "hip_sag" to "Raise your hips.",
        "uneven_pushup" to "Press evenly with both arms.",
        "uneven_pull" to "Pull evenly with both arms.",
        "lateral_swing" to "Reduce sideways swing."
    )
}
