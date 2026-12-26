package fitwithform.app.workout

import kotlin.test.*
import fitwithform.core.Point
import fitwithform.core.PoseFrame
import kotlin.math.cos
import kotlin.math.sin

class WorkoutTest {
    @Test fun sidePushUpsCountProjectedExtensionButRejectShallowReps() {
        for (side in listOf("left", "right")) {
            val vm = WorkoutViewModel()
            vm.select(Exercise.PUSH, false, side)
            vm.start(false)
            var time = 0L
            fun observe(degrees: Int) {
                val radians = Math.toRadians(degrees.toDouble())
                vm.accept(vm.generation, PoseFrame(time, mapOf(
                    "${side}_shoulder" to Point(0.0, 1.0, 1.0),
                    "${side}_elbow" to Point(0.0, 0.0, 1.0),
                    "${side}_wrist" to Point(sin(radians), cos(radians), 1.0)
                )))
                time += 150
            }
            listOf(148, 120, 95).forEach(::observe)
            assertTrue(vm.pushUpHint()!!.contains("Return to 140°"))
            listOf(119, 142, 145, 118, 112, 120, 148).forEach(::observe)
            assertEquals(Totals(clean = 1, incomplete = 1), vm.totals)
        }
    }

    @Test fun shallowCustomTargetKeepsSeparateReturnAngle() {
        val vm = WorkoutViewModel()
        vm.select(Exercise.PUSH, false, "left")
        vm.targetText = "140"
        assertNull(vm.invalidInput())
        vm.start(false)
        assertEquals(Stage.ACTIVE, vm.stage)
    }

    @Test fun pausePreservesCompletedAttemptsAndResumeDoesNotDuplicate() {
        val vm = WorkoutViewModel()
        vm.start(true)
        repeat(20) { vm.accept(vm.generation, Demo.frame(vm)) }
        vm.pause()
        assertEquals(Totals(1, 1), vm.totals)
        vm.resume()
        repeat(20) { vm.accept(vm.generation, Demo.frame(vm)) }
        assertEquals(Totals(1, 1, 1, 1), vm.totals)
    }

    @Test fun allModesAndSummaries() {
        for (type in Exercise.entries) for (front in listOf(false, true)) for (side in listOf("left", "right")) {
            val vm = WorkoutViewModel()
            vm.select(type, front, side)
            vm.start(true)
            repeat(Demo.size) { vm.accept(vm.generation, Demo.frame(vm)) }
            val total = vm.totals
            assertEquals(Totals(1,1,1,1), total, "$type $front $side")
            vm.finish()
            vm.finish()
            vm.reset()
            assertEquals(total, vm.totals)
            assertEquals(Stage.FINISHED, vm.stage)
            vm.setup()
            assertEquals(Totals(), vm.totals)
        }
    }

    @Test fun pauseAndResetRejectStaleInput() {
        val vm = WorkoutViewModel()
        vm.start(true)
        val old = vm.generation
        repeat(5) { vm.accept(old, Demo.frame(vm)) }
        vm.pause()
        vm.accept(old, Demo.frame(vm))
        vm.resume()
        vm.accept(old, Demo.frame(vm))
        assertEquals(5, vm.demoIndex)
        repeat(5) { vm.accept(vm.generation, Demo.frame(vm)) }
        assertEquals(Totals(), vm.totals)
        repeat(10) { vm.accept(vm.generation, Demo.frame(vm)) }
        assertTrue(vm.cue.contains("knees"))
        val previous = vm.generation
        vm.reset()
        vm.accept(previous, Demo.frame(vm))
        assertEquals(0, vm.demoIndex)
        assertEquals(Totals(), vm.totals)
    }

    @Test fun cameraPullRequiresNewBarOnGeometryChange() {
        val vm = WorkoutViewModel()
        vm.select(Exercise.PULL, false, "left")
        vm.start(false)
        assertTrue(vm.front && vm.needsBar)
        vm.calibrate(90.0)
        assertFalse(vm.needsBar)
        vm.freshInput()
        assertTrue(vm.needsBar)
    }
}
