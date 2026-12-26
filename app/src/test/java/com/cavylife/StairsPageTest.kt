package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StairsPageTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val today = LocalDate.of(2026, 12, 10)
    private fun at(d: LocalDate) = d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    @Test fun landmarksAheadAndEquivalent() {
        assertEquals(0, nextLandmark(0.0)); assertEquals(5, nextLandmark(150.0)); assertEquals(LANDMARKS.size, nextLandmark(1e6))
        val (k, times) = landmarkEquivalent(220.0) // 2 Cristo Reis (not yet an Eiffel Tower)
        assertEquals(4, k); assertEquals(2.0, times, 0.001)
        assertEquals(0, landmarkEquivalent(3.0).first) // under a house: a part of one
    }

    @Test fun bucketsStartAtFirstStairsDay() {
        val ws = listOf(Workout(1, at(today.minusDays(2)), at(today.minusDays(2)) + 60_000, Activity.STAIRS, flights = 4),
            Workout(2, at(today), at(today) + 60_000, Activity.STAIRS, flights = 6),
            Workout(3, at(today), null, Activity.STAIRS, flights = 50)) // still going: not counted
        val week = stairsBuckets(ws, 0, today, zone)
        assertEquals(listOf(4, 0, 6), week.map { it.second })
        assertEquals(listOf(10), stairsBuckets(ws, 2, today, zone).map { it.second })
    }
}
