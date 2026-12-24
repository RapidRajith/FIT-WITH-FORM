package fitwithform.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CycleTest {
    @Test fun acceptsDurationAndGapAtExactBoundaries() {
        val cycle = Cycle()
        cycle.update(0, Position.START)
        cycle.update(500, Position.TARGET)
        cycle.update(600, Position.BETWEEN)
        assertEquals(RepOutcome.COMPLETED, cycle.update(750, Position.START)?.outcome)
        cycle.update(800, Position.TARGET)
        cycle.update(900, Position.BETWEEN)
        assertNull(cycle.update(1049, Position.START))
    }

    @Test fun holdMustBeContinuousAndStaleFramesCannotBreakIt() {
        for (hold in listOf(299L, 300L)) {
            val cycle = Cycle(300)
            cycle.update(0, Position.START)
            cycle.update(100, Position.TARGET)
            cycle.update(350, Position.BETWEEN)
            cycle.update(400, Position.TARGET)
            cycle.update(400 + hold, Position.TARGET)
            assertNull(cycle.update(450, null))
            cycle.update(800, Position.BETWEEN)
            val expected = if (hold == 300L) RepOutcome.COMPLETED else RepOutcome.INCOMPLETE
            assertEquals(expected, cycle.update(900, Position.START)?.outcome)
        }
    }

    @Test fun zeroLengthLimbHasNoAngle() {
        val p = Point(1.0, 0.0, 1.0)
        assertNull(angle(p, p, Point(0.0, 1.0, 1.0)))
    }
}
