package fitwithform.app.workout

import kotlin.test.*

class MilestoneTest {
    @Test fun milestonesStartAfterEachThreshold() {
        for ((n, label) in listOf(10 to "Good rep", 11 to "Amazing", 20 to "Amazing",
                21 to "Extraordinary", 30 to "Extraordinary", 31 to "Insane", 41 to "Unstoppable",
                51 to "Legendary", 61 to "Incredible", 101 to "Incredible")) {
            assertTrue(celebration(n).startsWith(label))
        }
    }

    @Test fun extendedReplayAndReset() {
        for (type in Exercise.entries) {
            val vm = WorkoutViewModel()
            vm.select(type, true, "left")
            vm.start(true, true)
            repeat(Demo.length(vm)) { vm.accept(vm.generation, Demo.frame(vm)) }
            assertEquals(35, vm.totals.completed, type.name)
            assertTrue(vm.lastFeedback.startsWith("Insane"))
            vm.reset()
            assertEquals("", vm.lastFeedback)
            assertEquals(0, vm.totals.completed)
        }
    }

    @Test fun flaggedOrPartialAttemptsKeepTheirOwnFeedback() {
        val vm = WorkoutViewModel()
        vm.goalText = "0"
        assertNotNull(vm.invalidInput())
        vm.goalText = "12"
        assertEquals(12, vm.goal)
        vm.start(true)
        repeat(20) { vm.accept(vm.generation, Demo.frame(vm)) }
        assertEquals("Check form", vm.lastFeedback)
        repeat(10) { vm.accept(vm.generation, Demo.frame(vm)) }
        assertEquals("Partial rep", vm.lastFeedback)
        assertEquals(2, vm.totals.completed)
    }
}
