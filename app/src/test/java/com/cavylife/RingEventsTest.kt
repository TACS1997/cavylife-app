package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Test

class RingEventsTest {
    private val h = 3_600_000L
    private val t0 = 1_800_000_000_000L

    @Test fun onlyEventsInsideTheWindowAndInTimeOrder() {
        val s = AppState(
            workouts = listOf(Workout(1, t0 + 2 * h, t0 + 3 * h, Activity.RUN), Workout(2, t0 - 5 * h, t0 - 4 * h, Activity.RUN)),
            drinks = listOf(Drink(1, t0 + h, 250)),
            hunger = listOf(HungerTap(t0 + 4 * h, 9)),
            meals = listOf(Meal(1, t0 + 5 * h)),
            doseLogs = listOf(DoseLog(3, t0 + 6 * h, t0 + 6 * h, taken = true), DoseLog(3, t0 + 7 * h, t0 + 7 * h, taken = false)),
        )
        val e = ringEvents(logStairs(s, 3, t0 + 8 * h), t0, t0 + 10 * h)
        assertEquals(listOf(RingKind.WATER, RingKind.WORKOUT, RingKind.HUNGER, RingKind.MEAL, RingKind.MED, RingKind.STAIRS), e.map { it.kind })
    }

    @Test fun shortWalksAreLeftOut() {
        val s = AppState(workouts = listOf(Workout(1, t0, t0 + 5 * 60_000L, Activity.WALK)))
        assertEquals(emptyList<RingEvent>(), ringEvents(s, t0 - h, t0 + h))
    }
}
