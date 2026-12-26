package fitwithform.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

class Squat(private val side: String = "left", private val view: String = "side",
            pause: Boolean = false, private val target: Double = if (view == "side") 105.0 else 0.30) : ExerciseAnalyzer {
    private data class Sample(val time: Long, val left: Limb, val right: Limb)
    private data class Stance(val height: Double, val span: Double, val thigh: Double,
                              val leftOffset: Double, val rightOffset: Double)
    private val cycle = Cycle(if (pause) 1000L else 0L)
    private val samples = ArrayDeque<Sample>()
    private var stance: Stance? = null
    var stanceLabel = "calibrating"
        private set

    init {
        require(side in listOf("left", "right") && view in listOf("front", "side"))
    }

    override fun reset() {
        cycle.reset()
        clearStance()
    }

    private fun clearStance() {
        samples.clear()
        stance = null
        stanceLabel = "calibrating"
    }

    override fun update(frame: PoseFrame): RepEvent? {
        val now = frame.timestampMs
        if (cycle.last?.let { now <= it } == true) return null
        if (view == "front") return front(frame)
        val leg = frame.limb(side, true) ?: return cycle.update(now, null)
        val bend = leg.bend ?: return cycle.update(now, null)
        val (hip, knee, ankle) = leg
        val checks = mutableMapOf<String, Boolean>()
        if (bend <= target) checks["insufficient_depth"] = hip.y < knee.y
        frame.point("${side}_shoulder")?.let {
            if (it.x != hip.x || it.y != hip.y) {
                val lean = Math.toDegrees(atan2(abs(it.x - hip.x), hip.y - it.y))
                checks["torso_lean"] = lean > 50
            }
        }
        val heel = frame.point("${side}_heel")
        val toe = frame.point("${side}_foot_index")
        if (heel != null && toe != null) {
            val shin = hypot(knee.x - ankle.x, knee.y - ankle.y)
            checks["heel_lift"] = toe.y - heel.y > 0.2 * shin
        }
        return cycle.track(now, bend, target, checks)
    }

    private fun smooth(select: (Sample) -> Limb): Limb {
        if (samples.size < 3) return select(samples.last())
        val legs = samples.map(select)
        fun medianPoint(get: (Limb) -> Point) = Point(
            legs.map { get(it).x }.median(), legs.map { get(it).y }.median(), 1.0
        )
        return Limb(medianPoint { it.start }, medianPoint { it.joint }, medianPoint { it.end })
    }

    private fun calibrate(current: Stance) {
        val old = stance
        val base = if (old == null) current else current.copy(
            height = maxOf(current.height, old.height * 0.99),
            thigh = 0.8 * old.thigh + 0.2 * current.thigh
        )
        stance = base
        val ratio = base.span / base.height
        val narrow = if (stanceLabel == "narrow") 0.35 else 0.30
        val wide = if (stanceLabel == "wide") 0.55 else 0.60
        stanceLabel = when {
            ratio < narrow -> "narrow"
            ratio > wide -> "wide"
            else -> "standard"
        }
    }

    private fun front(frame: PoseFrame): RepEvent? {
        val now = frame.timestampMs
        val l = frame.limb("left", true)
        val r = frame.limb("right", true)
        if (l == null || r == null) {
            clearStance()
            return cycle.update(now, null)
        }
        samples.addLast(Sample(now, l, r))
        while (samples.size > 3 || now - samples.first().time > 100) samples.removeFirst()
        val left = smooth { it.left }
        val right = smooth { it.right }
        val span = abs(left.end.x - right.end.x)
        val sign = if (left.end.x < right.end.x) 1 else -1
        val height = ((left.end.y - left.start.y) + (right.end.y - right.start.y)) / 2
        val thigh = ((left.joint.y - left.start.y) + (right.joint.y - right.start.y)) / 2
        if (span <= 0 || height <= 0) return cycle.update(now, null)
        val current = Stance(height, span, thigh, sign * (left.joint.x - left.end.x),
                             sign * (right.end.x - right.joint.x))
        val base = stance
        if (base == null) {
            if (thigh < 0.35 * height || span < 0.15 * height) return cycle.update(now, null)
            calibrate(current)
            return cycle.update(now, Position.START)
        }
        val drop = (base.height - height) / base.height
        val departure = if (cycle.active) 0.10 else 0.16
        // Sparse frames can miss the maximum standing height between fast reps.
        // Only accept a near-standing return with both legs extended after depth.
        val extended = cycle.reached && drop in 0.10..0.14 && thigh >= 0.85 * base.thigh &&
            (left.bend ?: 0.0) >= 170 && (right.bend ?: 0.0) >= 170
        if (drop < departure || extended) {
            if (drop < 0.05 && thigh >= 0.35 * height) calibrate(current)
            return cycle.update(now, Position.START)
        }
        val limit = if (drop >= 0.50) base.thigh / 3 else base.thigh / 4
        val depth = drop >= target && thigh <= limit + maxOf(0.0, 0.30 - target) * base.height
        val checks = mutableMapOf<String, Boolean>()
        if (span / base.span in 0.5..1.6) {
            val tolerance = maxOf(0.12 * base.span, 0.04 * base.height)
            checks["knees_inward"] = current.leftOffset - base.leftOffset > tolerance ||
                current.rightOffset - base.rightOffset > tolerance
        }
        return cycle.update(now, if (depth) Position.TARGET else Position.BETWEEN, checks)
    }
}
