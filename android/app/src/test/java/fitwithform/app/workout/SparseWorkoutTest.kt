package fitwithform.app.workout

import fitwithform.core.Point
import fitwithform.core.PoseFrame
import kotlin.test.Test
import kotlin.test.assertEquals

class SparseWorkoutTest {
    @Test fun pullUpNeedsClearanceDescentAndHangEvenAfterRevisitingBar() {
        val vm = WorkoutViewModel()
        vm.select(Exercise.PULL, true, "left")
        vm.start(false)
        vm.calibrate(0.0)
        var ms = 0L
        fun sample(x: Double, y: Double, mouth: Double) {
            vm.accept(vm.generation, PoseFrame(ms, mapOf(
                "left_shoulder" to Point(x, y, 1.0),
                "left_elbow" to Point(0.0, 1.0, 1.0),
                "left_wrist" to Point(0.0, 0.0, 1.0),
                "left_mouth" to Point(0.0, mouth, 1.0),
                "right_mouth" to Point(1.0, mouth, 1.0)
            )))
            ms += 150
        }
        fun hang() = sample(0.0, 2.0, 1.0)
        fun mid() = sample(1.0, 2.0, 0.5)
        fun top() = sample(1.0, 1.0, -0.5)
        hang()
        mid()
        top()
        mid()
        top()
        assertEquals(0, vm.totals.completed)
        hang()
        assertEquals(1, vm.totals.completed)
        mid()
        sample(1.0, 1.0, 0.1)
        mid()
        hang()
        assertEquals(1, vm.totals.incomplete)
        mid()
        top()
        hang()
        assertEquals(2, vm.totals.incomplete)
    }

    @Test fun squatReturnNeedsBothLegsExtendedWhenStandingHeightIsUndersampled() {
        val vm = WorkoutViewModel()
        vm.select(Exercise.SQUAT, true, "left")
        vm.start(false)
        var ms = 0L
        fun sample(height: Double, kneeY: Double = 100.0, kneeShift: Double = 0.0) {
            val points = buildMap {
                for ((side, x) in listOf("left" to 50.0, "right" to 150.0)) {
                    put("${side}_hip", Point(x, 200 - height, 1.0))
                    put("${side}_knee", Point(if (side == "left") x + kneeShift else x, kneeY, 1.0))
                    put("${side}_ankle", Point(x, 200.0, 1.0))
                }
            }
            vm.accept(vm.generation, PoseFrame(ms, points))
            ms += 160
        }
        sample(200.0)
        repeat(2) {
            sample(140.0)
            sample(90.0)
            sample(130.0)
            // Both segments project 12% shorter at the next standing position.
            sample(176.0, kneeY = 112.0, kneeShift = 24.0)
            assertEquals(it, vm.totals.completed)
            sample(176.0, kneeY = 112.0)
            assertEquals(it + 1, vm.totals.completed)
        }
    }
}
