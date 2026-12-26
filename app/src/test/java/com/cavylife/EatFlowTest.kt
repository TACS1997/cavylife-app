package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** "Comer": the meal (with its foods) and the end of the fast happen only on Save, together. */
class EatFlowTest {
    private val h = 3_600_000L
    private val rice = FoodEntry("x1", "Arroz", 150.0, 195.0, 4.0, 42.0, 0.5)

    @Test fun savingWhileFastingEndsTheFastAtTheMealTime() {
        val s = AppState(fasts = listOf(Fast(1, 0, null, 16 * 60)))
        val (x, ended) = saveNewMeal(s, 17 * h, 1, "", null, listOf(rice), 17 * h)
        assertEquals(1L, ended)
        assertEquals(17 * h, x.fasts.single().end)
        assertEquals(listOf(rice), x.meals.single().foods)
    }

    @Test fun aMealBeforeTheFastStartedLeavesTheFastRunning() {
        val s = AppState(fasts = listOf(Fast(1, 10 * h, null, 16 * 60)))
        val (x, ended) = saveNewMeal(s, 9 * h, 1, "", null, emptyList(), 12 * h)
        assertNull(ended)
        assertNull(x.fasts.single().end)
        assertEquals(1, x.meals.size)
    }

    @Test fun howItWentIsSavedOnTheEndedFast() {
        val s = rateFast(AppState(fasts = listOf(Fast(1, 0, 17 * h, 16 * 60))), 1, 2, 4, 5, " ok ")
        assertEquals(Fast(1, 0, 17 * h, 16 * 60, 2, 4, 5, "ok"), s.fasts.single())
    }
}
