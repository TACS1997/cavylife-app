package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutHistoryTest {
    private val T = 1_700_000_000_000L
    private val H = 3_600_000L
    private val gym = Workout(1, T, T + H, Activity.WEIGHTS, steps = listOf(
        Step("bench", listOf(SetLog(8, 60.0, done = true), SetLog(8, 60.0, done = true), SetLog(5, 30.0, done = true, warm = true))),
        Step("walk", listOf(SetLog(300, done = true)), timed = true, kind = "warmup")))
    private val run = Workout(2, T + 2 * H, T + 3 * H, Activity.RUN)

    @Test fun kinds() {
        assertEquals(LogKind.GYM, logKind(gym)); assertEquals(LogKind.COUPLES, logKind(gym.copy(partner = 3)))
        assertEquals(LogKind.CARDIO, logKind(run)); assertEquals(LogKind.STAIRS, logKind(run.copy(activity = Activity.STAIRS)))
    }

    @Test fun searchFindsTitleOrExercise() {
        val names = mapOf("bench" to "Supino com barra")
        assertTrue(matchesLog(gym, "supino", "Peito", names::get))
        assertTrue(matchesLog(gym, "PEI", "Peito", names::get))
        assertTrue(matchesLog(gym, "", "x", names::get))
        assertFalse(matchesLog(run, "supino", "Corrida", names::get))
    }

    @Test fun periodTotals() {
        val p = periodStats(listOf(gym, run), T, T + 4 * H) { if (it == "bench") "chest" else null }
        assertEquals(2, p.workouts); assertEquals(120, p.minutes)
        assertEquals(960.0, p.lifted, 0.0) // warm-up set not counted
        assertEquals(2, p.sets); assertEquals(mapOf("chest" to 2), p.muscleSets)
        assertEquals(0, periodStats(listOf(gym), T + H, T + 4 * H) { null }.workouts)
    }
}
