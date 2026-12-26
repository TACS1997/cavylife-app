package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset

class CoachStatusTest {
    private val h = 3_600_000L
    private val now = 100L * 24 * h
    private fun fast(i: Int, hours: Int, goal: Int = 16 * 60) = Fast(i.toLong(), now - i * 24 * h - hours * h, now - i * 24 * h, goal, hunger = 2, energy = 4)

    @Test fun coachSaysWhatItWatches() {
        val base = AppState(goalMin = 16 * 60)
        assertEquals(CoachStatus.NoFasts, coachStatus(base, now))
        assertEquals(CoachStatus.Off, coachStatus(base.copy(settings = base.settings.copy(autoAdjust = false)), now))
        assertEquals(CoachStatus.Building(2, 16 * 60 + 30), coachStatus(base.copy(fasts = listOf(fast(2, 17), fast(1, 17))), now))
        assertEquals(CoachStatus.Struggled, coachStatus(base.copy(fasts = listOf(fast(2, 17), fast(1, 10))), now))
        assertEquals(CoachStatus.AtMax, coachStatus(base.copy(goalMin = 1200, fasts = listOf(fast(1, 21, 1200))), now))
        val raised = base.copy(fasts = listOf(fast(1, 17)), settings = base.settings.copy(lastIncreaseAt = now - 24 * h))
        assertEquals(CoachStatus.Wait(now + 2 * 24 * h), coachStatus(raised, now))
    }

    @Test fun mealSummaryCountsTheWeek() {
        val meals = (1..4).map { Meal(it.toLong(), now - it * 24 * h + 13 * h) } + Meal(9, now - 10 * 24 * h)
        val m = mealSummary(AppState(goalMin = 16 * 60, meals = meals), now, ZoneOffset.UTC)
        assertEquals(4, m.meals7)
        assertEquals(13 * 60, m.firstMeal)
    }
}
