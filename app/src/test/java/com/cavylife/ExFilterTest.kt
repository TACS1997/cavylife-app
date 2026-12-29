package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Test

class ExFilterTest {
    private fun ex(id: String, main: String, also: List<String> = emptyList(), gear: String? = null, type: String = "strength", level: String = "beginner") =
        Ex(id, id, "push", level, null, "body only", listOf(main), also, emptyList(), type, emptyList(), needs = gear?.let { listOf(setOf(it)) } ?: emptyList())

    private val all = listOf(ex("press", "chest", listOf("triceps"), "barbell", level = "intermediate"), ex("pushup", "chest"), ex("dip", "triceps", gear = "dip_bars"), ex("run", "quadriceps", type = "cardio"))
    private fun ids(f: ExFilter) = all.filter { f.ok(it, setOf("dip"), setOf("press", "dip")) }.map { it.id }

    @Test fun eachFilterAloneAndTogether() {
        assertEquals(4, ids(ExFilter()).size)
        assertEquals(listOf("press", "dip"), ids(ExFilter(muscles = setOf("triceps"))))
        assertEquals(listOf("pushup", "run"), ids(ExFilter(gears = setOf("body")))) // no gear needed
        assertEquals(listOf("press", "pushup", "run"), ids(ExFilter(gears = setOf("body", "barbell"))))
        assertEquals(listOf("run"), ids(ExFilter(types = setOf("cardio"))))
        assertEquals(listOf("press"), ids(ExFilter(levels = setOf("intermediate"))))
        assertEquals(listOf("dip"), ids(ExFilter(favs = true, done = true)))
        assertEquals(emptyList<String>(), ids(ExFilter(muscles = setOf("chest"), favs = true)))
        assertEquals(listOf(false, true), all.filter { ExFilter(muscles = setOf("triceps")).ok(it, emptySet(), emptySet()) }.map { ExFilter(muscles = setOf("triceps")).main(it) })
    }

    @Test fun doneBeforeNeedsAFinishedWorkoutAndADoneSet() {
        val steps = listOf(Step("press", listOf(SetLog(8, 60.0, true))), Step("dip", listOf(SetLog(8, 0.0))))
        assertEquals(setOf("press"), doneExercises(listOf(Workout(1, 1, 2, Activity.WEIGHTS, steps = steps))))
        assertEquals(emptySet<String>(), doneExercises(listOf(Workout(1, 1, null, Activity.WEIGHTS, steps = steps))))
    }
}
