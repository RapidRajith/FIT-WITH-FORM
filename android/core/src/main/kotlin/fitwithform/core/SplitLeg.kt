package fitwithform.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** Reverse lunge or rear-foot-elevated split squat, viewed from the lead side. */
class SplitLeg(private val side: String, private val elevated: Boolean,
               private val target: Double = if (elevated) 105.0 else 110.0) : ExerciseAnalyzer {
    private val cycle = Cycle()
    private val rear = if (side == "left") "right_ankle" else "left_ankle"
    override fun reset() = cycle.reset()

    override fun update(frame: PoseFrame): RepEvent? {
        val now = frame.timestampMs
        fun lost() = cycle.update(now, null)
        val leg = frame.limb(side, true) ?: return lost()
        val bend = leg.bend ?: return lost()
        val (hip, knee, ankle) = leg
        val heel = frame.point("${side}_heel") ?: return lost()
        val toe = frame.point("${side}_foot_index") ?: return lost()
        val other = frame.point(rear) ?: return lost()
        val shin = hypot(knee.x - ankle.x, knee.y - ankle.y)
        if (abs(toe.x - heel.x) < 0.12 * shin) return lost()
        val facing = if (toe.x > heel.x) 1 else -1
        val split = facing * (ankle.x - other.x) / shin
        val checks = mutableMapOf<String, Boolean>()
        if (elevated) {
            if (split < 0.5 || ankle.y - other.y < 0.2 * shin) return lost()
            if (bend >= 155 || (!cycle.active && bend > 145)) return cycle.update(now, Position.START)
            checks["split_squat_heel_lift"] = toe.y - heel.y > 0.2 * shin
        } else {
            if (split <= 0.35) return if (bend >= 155) cycle.update(now, Position.START) else lost()
            if (split < 0.8 || bend > target) return cycle.update(now, Position.BETWEEN)
        }
        frame.point("${side}_shoulder")?.let {
            if (it.x != hip.x || it.y != hip.y) {
                val lean = Math.toDegrees(atan2(facing * (it.x - hip.x), hip.y - it.y))
                if (elevated) checks["split_squat_forward_lean"] = lean > 50
                else checks["lunge_forward_lean"] = lean > 40
            }
        }
        return cycle.update(now, if (bend <= target) Position.TARGET else Position.BETWEEN, checks)
    }
}
