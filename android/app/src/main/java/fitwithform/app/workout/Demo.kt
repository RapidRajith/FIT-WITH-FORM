package fitwithform.app.workout

import fitwithform.core.Point
import fitwithform.core.PoseFrame
import kotlin.math.cos
import kotlin.math.sin

/** Four synthetic cycles. The same analyzers used for the camera determine all outcomes. */
object Demo {
    const val BAR = 90.0
    const val STEP = 150L
    private val motion = listOf(0.0, 0.0, 0.45, 0.72, 1.0, 1.0, 0.65, 0.4, 0.0, 0.0)
    val size = motion.size * 4
    private val pauseMotion = motion.take(5) + List(7) { 1.0 } + motion.drop(5)
    fun length(vm: WorkoutViewModel) = sequence(vm).size * if (vm.milestoneDemo) 35 else 4
    private fun sequence(vm: WorkoutViewModel) =
        if (vm.exercise == Exercise.SQUAT && vm.alternate) pauseMotion else motion

    fun frame(vm: WorkoutViewModel): PoseFrame {
        val index = vm.demoIndex
        val motion = sequence(vm)
        val attempt = if (vm.milestoneDemo) 0 else index / motion.size
        val phase = index % motion.size
        val depth = motion[phase] * when {
            attempt != 2 -> 1.0
            vm.exercise == Exercise.PUSH && !vm.front -> 0.65 // 118° enters the rep but misses 100°.
            else -> 0.48
        }
        val flagged = attempt == 1
        val points = mutableMapOf<String, Point>()
        fun point(name: String, x: Double, y: Double) {
            points[name] = Point(x, y, 1.0)
        }
        for (side in listOf("left", "right")) {
            val s = if (side == "left") 1 else -1
            val x = 200.0 + s * 55
            if (!vm.front && side != vm.side) continue
            val angle = Math.toRadians(95 * depth)
            when (vm.exercise) {
                Exercise.LUNGE, Exercise.SPLIT -> {
                    val elevated = vm.exercise == Exercise.SPLIT
                    val rear = if (side == "left") "right" else "left"
                    val hx = 260 - 100 * sin(angle)
                    val hy = 300 - 100 * cos(angle)
                    point("${side}_hip", hx, hy)
                    point("${side}_knee", 260.0, 300.0)
                    point("${side}_ankle", 260.0, 400.0)
                    point("${side}_heel", 250.0, 410.0)
                    point("${side}_foot_index", 295.0, 410.0)
                    point("${side}_shoulder", hx + if (flagged) 145 * depth else 0.0, hy - 95)
                    point("${rear}_hip", hx - 10, hy)
                    point("${rear}_knee", hx - 35, hy + 75)
                    point("${rear}_ankle", if (elevated) 65.0 else 260 - 180 * depth, if (elevated) 345.0 else 400.0)
                }
                Exercise.SQUAT -> {
                    val hx = if (vm.front) x else 235 - 100 * sin(angle)
                    val hy = if (vm.front) 190 + 118 * depth else 300 - 100 * cos(angle)
                    val foot = if (vm.front) x else 235.0
                    point("${side}_hip", hx, hy)
                    point("${side}_knee", foot - if (flagged && vm.front) s * 30 * depth else 0.0, 300.0)
                    point("${side}_ankle", foot, 410.0)
                    point("${side}_shoulder", hx, hy - 115)
                    point("${side}_elbow", hx + s * 28, hy - 55)
                    point("${side}_wrist", hx - s * 25, hy - 85)
                    point("${side}_heel", foot, 420 - if (flagged) 40 * depth else 0.0)
                    point("${side}_foot_index", foot + s * 24, 420.0)
                }
                Exercise.PUSH -> {
                    val drop = depth * if (flagged && side == "right") 0.36 else 0.68
                    val sx = if (vm.front) x else 135 - 70 * sin(angle)
                    val sy = if (vm.front) 170 + 150 * drop else 250 - 70 * cos(angle)
                    point("${side}_shoulder", sx, sy)
                    point("${side}_elbow", if (vm.front) x + s * 55 * depth else 135.0, 250.0)
                    point("${side}_wrist", if (vm.front) x else 135.0, 320.0)
                    if (vm.front) {
                        point("${side}_hip", 200 + s * 30.0, sy - 46)
                        point("${side}_knee", 200 + s * 22.0, sy - 80)
                        point("${side}_ankle", 200 + s * 12.0, sy - 110)
                    }
                    if (!vm.front) {
                        point("${side}_hip", (sx + 360) / 2, (sy + 300) / 2 + if (flagged) 50 * depth else 0.0)
                        point("${side}_knee", (sx + 1080) / 4, (sy + 900) / 4)
                        point("${side}_ankle", 360.0, 300.0)
                    }
                }
                Exercise.PULL -> {
                    val y = 245 - 155 * depth
                    val shift = if (flagged) 95 * depth else 0.0
                    point("${side}_shoulder", x + shift, y)
                    point("${side}_elbow", x + shift / 2 + s * 54 * depth, (y + BAR) / 2 + 50 * depth)
                    point("${side}_wrist", x, BAR)
                    point("${side}_mouth", 200 + shift + s * 10, y - 36)
                    point("${side}_hip", x + shift, y + 120)
                    point("${side}_knee", x + shift, y + 180)
                    point("${side}_ankle", x + shift, y + 240)
                }
            }
        }
        if (attempt == 3 && phase == 4) points.clear()
        return PoseFrame(index * STEP, points)
    }
}
