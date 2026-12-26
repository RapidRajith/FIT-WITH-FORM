package fitwithform.app.workout

import kotlin.test.*

class WorkoutTest {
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
