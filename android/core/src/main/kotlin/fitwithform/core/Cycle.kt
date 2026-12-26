package fitwithform.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

internal enum class Position { START, BETWEEN, TARGET }

internal fun angle(a: Point, b: Point, c: Point): Double? {
    val ax = a.x - b.x
    val ay = a.y - b.y
    val cx = c.x - b.x
    val cy = c.y - b.y
    if ((ax == 0.0 && ay == 0.0) || (cx == 0.0 && cy == 0.0)) return null
    return Math.toDegrees(atan2(abs(ax * cy - ay * cx), ax * cx + ay * cy))
}

internal data class Limb(val start: Point, val joint: Point, val end: Point) {
    val bend get() = angle(start, joint, end)
    val length get() = hypot(start.x - joint.x, start.y - joint.y)
}

internal fun PoseFrame.limb(side: String, leg: Boolean = false): Limb? {
    val first = if (leg) "hip" else "shoulder"
    val mid = if (leg) "knee" else "elbow"
    val last = if (leg) "ankle" else "wrist"
    return Limb(point("${side}_$first") ?: return null,
                point("${side}_$mid") ?: return null,
                point("${side}_$last") ?: return null)
}

internal fun List<Double>.median(): Double {
    val values = sorted()
    return (values[(size - 1) / 2] + values[size / 2]) / 2
}

internal class Cycle(private val holdMs: Long = 0, private val retainDescent: Boolean = false) {
    var last: Long? = null
        private set
    var ready = false
        private set
    private var departure: Long? = null
    val active get() = departure != null
    private var targetSince: Long? = null
    var reached = false
        private set
    private var returning = false
    private val assessed = mutableSetOf<String>()
    private val errors = mutableSetOf<String>()

    fun reset() {
        last = null
        ready = false
        departure = null
        targetSince = null
        reached = false
        returning = false
        assessed.clear()
        errors.clear()
    }

    fun track(now: Long, bend: Double, target: Double, checks: Map<String, Boolean>,
              start: Double = 160.0): RepEvent? {
        val position = when {
            bend >= start -> Position.START
            bend <= target -> Position.TARGET
            active || bend <= start - 15 -> Position.BETWEEN
            else -> Position.START
        }
        return update(now, position, checks)
    }

    fun update(now: Long, position: Position?, checks: Map<String, Boolean> = emptyMap()): RepEvent? {
        val previous = last
        if (previous != null && now <= previous) return null
        if (position == null || (previous != null && now - previous > 500)) {
            val interrupted = active
            reset()
            last = now
            ready = position == Position.START
            return if (interrupted) RepEvent(now, RepOutcome.UNASSESSABLE) else null
        }
        last = now
        if (!ready) {
            ready = position == Position.START
            return null
        }
        if (position == Position.START) {
            val began = departure ?: return null
            val outcome = if (returning) RepOutcome.COMPLETED else RepOutcome.INCOMPLETE
            val result = if (now - began >= 250)
                RepEvent(now, outcome, assessed.toSet(), errors.toSet()) else null
            reset()
            last = now
            ready = true
            return result
        }
        if (!active) departure = now
        if (position == Position.TARGET) {
            val since = targetSince ?: now
            targetSince = since
            if (now - since >= holdMs) reached = true
        } else {
            targetSince = null
        }
        // A pull-up can revisit the bar before the next hang. Keep evidence of
        // the observed descent, but still require a full hang to close the rep.
        returning = reached && (position == Position.BETWEEN || (retainDescent && returning))
        assessed.addAll(checks.keys)
        checks.forEach { (key, failed) -> if (failed) errors.add(key) }
        return null
    }
}
