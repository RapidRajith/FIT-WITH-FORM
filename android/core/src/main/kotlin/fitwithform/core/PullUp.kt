package fitwithform.core

import kotlin.math.abs

class PullUp(private val barY: Double, private val side: String = "left",
             private val chest: Boolean = false, private val target: Double = 105.0) : ExerciseAnalyzer {
    private data class Sample(val time: Long, val bend: Double, val other: Double?)
    private val cycle = Cycle(retainDescent = true)
    private val samples = ArrayDeque<Sample>()
    private val pending = mutableMapOf<String, Long>()
    private var peak = 0.0
    private var returnAngle = 160.0
    private var bias = 0.0
    private var hangOffset = 0.0
    private var hangScale = 0.0

    init {
        require(barY.isFinite() && side in listOf("left", "right"))
    }

    override fun reset() {
        cycle.reset()
        clearTracking()
    }

    private fun clearTracking() {
        samples.clear()
        pending.clear()
        peak = 0.0
        returnAngle = 160.0
        bias = 0.0
        hangScale = 0.0
    }

    private fun sustained(key: String, failed: Boolean, now: Long): Boolean {
        if (!failed) {
            pending.remove(key)
            return false
        }
        return now - pending.getOrPut(key) { now } >= 130
    }

    override fun update(frame: PoseFrame): RepEvent? {
        val now = frame.timestampMs
        cycle.last?.let {
            if (now <= it) return null
            if (now - it > 200) pending.clear()
            if (now - it > 500) clearTracking()
        }
        val arm = frame.limb(side)
        val raw = arm?.bend
        val left = frame.point("left_mouth")
        val right = frame.point("right_mouth")
        if (arm == null || raw == null || (!chest && (left == null || right == null))) {
            clearTracking()
            return cycle.update(now, null)
        }
        val otherRaw = frame.limb(if (side == "left") "right" else "left")?.bend
        samples.addLast(Sample(now, raw, otherRaw))
        while (now - samples.first().time > 90) samples.removeFirst()
        val bend = samples.map { it.bend }.median()
        val other = otherRaw?.let { samples.mapNotNull { it.other }.median() }
        if (other == null) pending.remove("uneven_pull")
        val offset = arm.start.x - arm.end.x
        if (bend >= returnAngle || (!cycle.ready && bend >= 150)) {
            peak = maxOf(peak, bend)
            returnAngle = (peak - 8).coerceIn(150.0, 160.0)
            bias = other?.let { (bend - it).coerceIn(-8.0, 8.0) } ?: 0.0
            hangOffset = offset
            hangScale = arm.length
            pending.clear()
            return cycle.update(now, Position.START)
        }
        val clearance = if (chest) arm.start.y else (checkNotNull(left).y + checkNotNull(right).y) / 2 + 0.18 * arm.length
        val position = when {
            bend <= target && clearance <= barY -> Position.TARGET
            bend <= returnAngle - 15 || cycle.active -> Position.BETWEEN
            cycle.ready -> return cycle.update(now, Position.START)
            else -> Position.BETWEEN
        }
        if (!cycle.ready) return cycle.update(now, position)
        val checks = mutableMapOf<String, Boolean>()
        if (hangScale > 0) {
            val shift = abs(offset - hangOffset) / hangScale
            checks["lateral_swing"] = sustained("lateral_swing", shift > 0.6, now)
        }
        if (other != null) {
            val gap = abs(bend - other - bias)
            checks["uneven_pull"] = sustained("uneven_pull", gap > 20, now)
        }
        return cycle.update(now, position, checks)
    }
}
