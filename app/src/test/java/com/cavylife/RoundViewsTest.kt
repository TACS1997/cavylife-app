package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class RoundViewsTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private fun at(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, d, h, m).atZone(zone).toInstant().toEpochMilli()

    @Test fun pillBoxFillsByWhatHappened() {
        // Thu 17 Dec 2026, a pill at 08:00 and 20:00 every day since Monday 14.
        val med = Med(1, "Pill", "", listOf(8 * 60, 20 * 60), since = at(14, 0))
        val s = AppState(meds = listOf(med), doseLogs = listOf(
            DoseLog(1, at(14, 8), at(14, 8, 5), true), DoseLog(1, at(15, 8), at(15, 10), true), DoseLog(1, at(16, 8), at(16, 8), false)))
        val (slots, rows) = weekPills(s, at(17, 12), zone)
        assertEquals(listOf(480, 1200), slots)
        assertEquals(listOf(Pill.TAKEN, Pill.LATE, Pill.SKIPPED, Pill.MISSED, Pill.DUE, Pill.DUE, Pill.DUE), rows[0])
        assertEquals(Pill.MISSED, rows[1][0]); assertEquals(Pill.DUE, rows[1][3]) // Thursday 20:00 is still to come
    }

    @Test fun gaugeGoesFromStartToGoalEitherWay() {
        assertEquals(0.5f, gaugeFraction(100.0, 90.0, 95.0), 0.001f)
        assertEquals(0f, gaugeFraction(100.0, 90.0, 102.0), 0.001f) // above the start: nothing yet
        assertEquals(1f, gaugeFraction(100.0, 90.0, 88.0), 0.001f)
        assertEquals(0.5f, gaugeFraction(60.0, 70.0, 65.0), 0.001f) // gaining towards a goal works too
    }

    @Test fun radarTakesTheBusiestMuscleOfEachGroup() {
        val v = radarValues(mapOf("chest" to 12.0, "biceps" to 3.0, "triceps" to 6.0, "quadriceps" to 30.0), 12)
        assertEquals(8, v.size)
        assertEquals(1f, v[0], 0.001f) // chest on target
        assertEquals(0.5f, v[2], 0.001f) // arms: triceps 6 of 12
        assertEquals(1.5f, v[6], 0.001f) // capped
    }
}
