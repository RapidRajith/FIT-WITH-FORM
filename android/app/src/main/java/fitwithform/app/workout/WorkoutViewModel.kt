package fitwithform.app.workout

import androidx.lifecycle.ViewModel
import fitwithform.core.*

enum class Exercise(val title: String, val variation: String? = null) {
    SQUAT("Squats", "Pause"), PUSH("Push-ups", "Knee"), PULL("Pull-ups", "Chest-to-bar"),
    LUNGE("Reverse lunge"), SPLIT("Bulgarian split squat");
    val unilateral get() = this == LUNGE || this == SPLIT
}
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
    var alternate = false
        private set
    val variant get() = if (alternate) exercise.variation ?: "Standard" else "Standard"
    var loadText = ""
    var goalText = ""
    val goal get() = goalText.toIntOrNull() ?: 15
    var milestoneDemo = false
        private set
    var lastFeedback = ""
        private set
    var targetText = ""
    var voice = false
    var history = false
    var historyDemo = false
    var recorded = false
    var voiceEvent = 0
        private set
    var elapsedMs = 0L
        private set
    val errors = mutableMapOf<String, Int>()
    val score = FormScore()
    val dropTarget get() = front && exercise != Exercise.PULL
    val defaultTarget get() = when {
        dropTarget -> if (exercise == Exercise.SQUAT) 30 else 45
        exercise == Exercise.PUSH -> 100
        exercise == Exercise.LUNGE -> 110
        else -> 105
    }
    val load get() = loadText.replace(',', '.').toDoubleOrNull()
    val target get() = targetText.replace(',', '.').toDoubleOrNull() ?: defaultTarget.toDouble()
    private val threshold get() = if (dropTarget) target / 100 else target
    fun invalidInput(): String? {
        if (goalText.isNotBlank() && goalText.toIntOrNull()?.let { it in 1..999 } != true)
            return "Enter a rep goal from 1 to 999."
        val kg = load
        if (loadText.isNotBlank() && (kg == null || !kg.isFinite() || kg < 0)) return "Enter a nonnegative load in kg."
        val range = if (dropTarget) 20.0..70.0 else 45.0..140.0
        if (targetText.isNotBlank() && targetText.replace(',', '.').toDoubleOrNull()?.let { it in range } != true)
            return if (dropTarget) "Enter a drop from 20 to 70%." else "Enter an angle from 45 to 140 degrees."
        return null
    }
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

    fun select(type: Exercise, frontal: Boolean, limb: String, variation: Boolean = alternate) {
        if (stage != Stage.SETUP) return
        alternate = type == exercise && variation && type.variation != null
        val newFront = type == Exercise.PULL || (frontal && !type.unilateral && !(alternate && type == Exercise.PUSH))
        if (exercise != type || newFront != front) targetText = ""
        exercise = type
        front = newFront
        side = limb
    }

    fun start(replay: Boolean, milestones: Boolean = false) {
        if (stage != Stage.SETUP) return
        demo = replay
        milestoneDemo = replay && milestones
        stage = Stage.ACTIVE
        reset()
    }

    private fun invalidate() {
        generation++
        lastTime = Long.MIN_VALUE
        tracking = false
        analyzer = null
        cue = ""
        lastFeedback = ""
    }

    fun freshInput() {
        invalidate()
        if (stage != Stage.ACTIVE) return
        analyzer = when (exercise) {
            Exercise.SQUAT -> Squat(side, view, alternate, threshold)
            Exercise.PUSH -> if (front) PushUp(side, view, target = threshold)
                             else PushUp.sideView(side, alternate, threshold)
            Exercise.PULL -> if (demo) PullUp(Demo.BAR, side, alternate, threshold) else null
            Exercise.LUNGE, Exercise.SPLIT -> SplitLeg(side, exercise == Exercise.SPLIT, threshold)
        }
    }

    fun pushUpHint(): String? {
        if (front || demo) return null
        val push = analyzer as? PushUp ?: return null
        val angle = push.elbowAngle?.toInt()
            ?: return "Keep your $side shoulder, elbow and wrist visible. Check the selected side."
        val hint = when {
            push.depthReached -> "Return to ${push.returnAngle.toInt()}°"
            push.inProgress -> "Depth target ${target.toInt()}°"
            !push.ready -> "Start with arms extended"
            cue.isNotEmpty() -> cue
            else -> "Ready • Depth target ${target.toInt()}°"
        }
        return "${side.replaceFirstChar { it.uppercase() }} elbow $angle° • $hint"
    }

    fun calibrate(y: Double) {
        if (exercise == Exercise.PULL && !demo && stage == Stage.ACTIVE) {
            invalidate()
            analyzer = PullUp(y, side, alternate, threshold)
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
        score.clear()
        errors.clear()
        elapsedMs = 0
        recorded = false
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
        loadText = ""
        reset()
    }

    fun accept(token: Long, frame: PoseFrame) {
        if (token != generation || stage != Stage.ACTIVE || frame.timestampMs <= lastTime) return
        if (lastTime != Long.MIN_VALUE) elapsedMs += frame.timestampMs - lastTime
        lastTime = frame.timestampMs
        if (demo) demoIndex++
        val joints = if (exercise == Exercise.SQUAT || exercise.unilateral) listOf("hip","knee","ankle")
                     else listOf("shoulder","elbow","wrist")
        val sides = if (front && exercise != Exercise.PULL) listOf("left","right") else listOf(side)
        tracking = sides.all { s -> joints.all { frame.point("${s}_$it") != null } } &&
            (exercise != Exercise.PULL || alternate || frame.point("left_mouth") != null && frame.point("right_mouth") != null) &&
            (!exercise.unilateral || frame.point("${side}_heel") != null && frame.point("${side}_foot_index") != null &&
                frame.point(if (side == "left") "right_ankle" else "left_ankle") != null)
        val event = analyzer?.update(frame) ?: return
        totals = totals.plus(event)
        lastFeedback = when (event.outcome) {
            RepOutcome.COMPLETED -> if (event.errors.isEmpty()) celebration(totals.completed) else "Check form"
            RepOutcome.INCOMPLETE -> "Partial rep"
            RepOutcome.UNASSESSABLE -> "Tracking lost"
        }
        score.add(event)
        event.errors.forEach { errors[it] = (errors[it] ?: 0) + 1 }
        if (event.outcome != RepOutcome.COMPLETED || event.errors.isNotEmpty()) voiceEvent++
        cue = when (event.outcome) {
            RepOutcome.UNASSESSABLE -> "Tracking lost. Return to the starting position."
            RepOutcome.INCOMPLETE -> "Incomplete. Reach full depth or height, then return."
            RepOutcome.COMPLETED -> event.errors.joinToString(" ") { cues[it] ?: it.replace('_',' ') }
                .ifEmpty { "Rep complete" }
        }
    }

    private val cues = mapOf(
        "split_squat_heel_lift" to "Keep your lead heel down.",
        "split_squat_forward_lean" to "Keep your torso more upright.",
        "lunge_forward_lean" to "Keep your torso more upright.",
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
