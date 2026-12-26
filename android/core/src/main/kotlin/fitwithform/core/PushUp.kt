package fitwithform.core

import kotlin.math.abs
import kotlin.math.hypot

class PushUp(private val side: String = "left", private val view: String = "side",
             private val startAngle: Double = 160.0, private val knee: Boolean = false,
             private val target: Double = if (view == "side") 100.0 else 0.45) : ExerciseAnalyzer {
    private data class Top(val left: Double, val right: Double, val width: Double)
    private var top: Top? = null
    private val cycle = Cycle()
    var elbowAngle: Double? = null
        private set
    val ready get() = cycle.ready
    val inProgress get() = cycle.active
    val depthReached get() = cycle.reached
    val returnAngle get() = startAngle

    companion object {
        // Phone side views can project a straight arm as a smaller 2D angle.
        // Preserve separation from the depth target for custom shallow reps.
        fun sideView(side: String, knee: Boolean, target: Double) =
            PushUp(side, startAngle = maxOf(140.0, target + 20.0), knee = knee, target = target)
    }

    init {
        require(side in listOf("left", "right") && view in listOf("front", "side"))
        require(!knee || view == "side")
        require(startAngle > target + 15 && startAngle <= 180)
    }

    override fun reset() {
        cycle.reset()
        top = null
        elbowAngle = null
    }

    override fun update(frame: PoseFrame): RepEvent? {
        val now = frame.timestampMs
        if (cycle.last?.let { now <= it } == true) return null
        if (view == "front") return front(frame)
        elbowAngle = null
        val arm = frame.limb(side) ?: return cycle.update(now, null)
        val bend = arm.bend ?: return cycle.update(now, null)
        elbowAngle = bend
        val hip = frame.point("${side}_hip")
        val foot = frame.point(if (knee) "${side}_knee" else "${side}_ankle")
        val checks = mutableMapOf<String, Boolean>()
        if (hip != null && foot != null) {
            val dx = foot.x - arm.start.x
            val dy = foot.y - arm.start.y
            val length = hypot(dx, dy)
            if (length > 0 && abs(dx) >= 0.6 * length) {
                val sign = if (dx > 0) 1 else -1
                val shift = (abs(dx) * (hip.y - arm.start.y) -
                    dy * (hip.x - arm.start.x) * sign) / (length * length)
                checks["hip_sag"] = shift > 0.08
                checks["hip_pike"] = shift < -0.08
            }
        }
        return cycle.track(now, bend, target, checks, startAngle)
    }

    private fun front(frame: PoseFrame): RepEvent? {
        val now = frame.timestampMs
        val left = frame.limb("left") ?: return cycle.update(now, null)
        val right = frame.limb("right") ?: return cycle.update(now, null)
        val l = left.end.y - left.start.y
        val r = right.end.y - right.start.y
        val width = abs(left.start.x - right.start.x)
        if (width <= 0 || minOf(l, r) <= 0) return cycle.update(now, null)
        if (top == null) {
            if ((left.bend ?: 0.0) < 155 || (right.bend ?: 0.0) < 155)
                return cycle.update(now, null)
            top = Top(l, r, width)
        }
        val base = checkNotNull(top)
        if (width / base.width !in 0.7..1.3) return cycle.update(now, null)
        val dl = (base.left - l) / base.left
        val dr = (base.right - r) / base.right
        val departure = if (cycle.active) 0.08 else 0.16
        val position = when {
            maxOf(dl, dr) < departure -> Position.START
            (dl + dr) / 2 >= target -> Position.TARGET
            else -> Position.BETWEEN
        }
        return cycle.update(now, position, mapOf("uneven_pushup" to (abs(dl - dr) > 0.16)))
    }
}
