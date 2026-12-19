package fitwithform.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PoseFrameTest {
    @Test
    fun usesThePythonLandmarkConfidenceBoundary() {
        val threshold = Point(42.0, 10.0, 0.6)
        val frame = PoseFrame(100L, mapOf(
            "threshold" to threshold,
            "low" to Point(42.0, 10.0, 0.59),
            "invalidCoordinate" to Point(Double.NaN, 10.0, 1.0),
            "invalidConfidence" to Point(42.0, 10.0, Double.POSITIVE_INFINITY),
        ))

        assertEquals(threshold, frame.point("threshold"))
        assertNull(frame.point("low"))
        assertNull(frame.point("invalidCoordinate"))
        assertNull(frame.point("invalidConfidence"))
        assertNull(frame.point("missing"))
    }
}
