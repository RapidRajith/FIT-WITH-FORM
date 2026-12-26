package fitwithform.app.workout

import fitwithform.core.*
import kotlin.test.*
import org.json.JSONObject

class PhaseFiveTest {
    @Test fun allVariants() {
        for (type in Exercise.entries) for (front in listOf(true, false)) {
            val vm = WorkoutViewModel()
            vm.select(type, front, "right")
            vm.select(type, front, "right", true)
            vm.loadText = "12.5"
            vm.start(true)
            repeat(Demo.length(vm)) { vm.accept(vm.generation, Demo.frame(vm)) }
            assertEquals(Totals(1,1,1,1), vm.totals, "$type $front")
            assertEquals(2, vm.score.count)
            assertEquals(12.5, vm.load)
            vm.reset()
            assertNull(vm.score.average)
        }
    }

    @Test fun targetsAndLoadValidation() {
        val vm = WorkoutViewModel()
        vm.loadText = "-2"
        assertNotNull(vm.invalidInput())
        vm.loadText = "0"
        vm.targetText = "71"
        assertNotNull(vm.invalidInput())
        vm.targetText = "70"
        assertNull(vm.invalidInput())
        vm.start(true)
        repeat(Demo.size) { vm.accept(vm.generation, Demo.frame(vm)) }
        assertEquals(0, vm.totals.completed)
        assertEquals(3, vm.totals.incomplete)
    }

    @Test fun scoreExcludesMissingChecksAndUnfinishedReps() {
        val score = FormScore()
        score.add(RepEvent(0, RepOutcome.COMPLETED))
        score.add(RepEvent(1, RepOutcome.INCOMPLETE, setOf("a")))
        assertNull(score.average)
        score.add(RepEvent(2, RepOutcome.COMPLETED, setOf("a","b"), setOf("a","unseen")))
        assertEquals(50.0, score.average)
    }

    @Test fun legacyAndWeightedRecords() {
        val old = Record.decode(JSONObject("""{"date":1,"exercise":"Squats","view":"front","clean":3}"""))
        assertNull(old.load)
        assertEquals("Standard", old.variant)
        assertNull(old.score)
        val loaded = old.copy(load = 15.0, scored = 3, scoreSum = 300.0)
        assertEquals(75.0, weightedScore(listOf(old, loaded, old.copy(scored = 1))))
    }

    @Test fun voiceCooldown() {
        val limiter = CueLimiter()
        assertTrue(limiter.allow("Lift", 0))
        assertFalse(limiter.allow("Other", 2400))
        assertFalse(limiter.allow("Lift", 5999))
        assertTrue(limiter.allow("Lift", 6000))
    }
}
