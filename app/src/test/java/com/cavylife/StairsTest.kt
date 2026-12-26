package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StairsTest {
    private val zone = ZoneId.of("UTC")
    private val now = LocalDate.of(2026, 12, 10).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    private val h = 3_600_000L

    @Test fun logAddsAStairsEntry() {
        val s = logStairs(AppState(), 4, now)
        val w = s.workouts.single()
        assertEquals(Activity.STAIRS, w.activity); assertEquals(4, w.flights); assertEquals(now, w.end)
    }

    @Test fun flightsTodayAddUp() {
        val s = logStairs(logStairs(logStairs(AppState(), 3, now - 30 * h), 2, now - h), 5, now)
        assertEquals(7, flightsToday(s.workouts, now, zone))
    }

    @Test fun kcalAbout2PerFlightAt70kg() = assertEquals(23, kcal(logStairs(AppState(), 10, now).workouts.single(), 70.0, now))

    @Test fun legsGetALittleLoad() {
        val load = activityLoad(logStairs(AppState(), 10, now).workouts.single())
        assertEquals(setOf("quadriceps", "glutes", "calves"), load.keys)
        assertTrue(load.values.all { it in 0.05..0.5 })
    }

    @Test fun stairsAreNotWorkoutsForCarrotsButTheGoalPays() {
        val s = logStairs(logStairs(AppState(), 6, now - h), 5, now)
        val ledger = coinLedger(s, zone, now)
        assertTrue(ledger.none { it.kind == "workout" })
        assertEquals(1, ledger.count { it.kind == "stairs" })
        assertEquals(0, stats(s, now, zone).workouts)
        assertEquals(11, stats(s, now, zone).flights)
    }
}
