package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class KetoneHeartTest {
    private val H = 3_600_000L

    @Test fun ketosisHourIsTheMedianCrossingOverFasts() {
        val f1 = Fast(1, 0, 30 * H, 24 * 60); val f2 = Fast(2, 100 * H, 130 * H, 24 * 60); val f3 = Fast(3, 200 * H, 210 * H, 16 * 60)
        val s = AppState(fasts = listOf(f1, f2, f3), ketones = listOf(
            Ketone(16 * H, 0.3), Ketone(20 * H, 0.7), // crossed at 18 h
            Ketone(100 * H + 22 * H, 0.9), // first reading already over: 22 h
            Ketone(200 * H + 9 * H, 0.2))) // never reached
        assertEquals(20.0 to 2, ketosisHour(s, 300 * H))
        assertNull(ketosisHour(AppState(fasts = listOf(f1)), 300 * H))
    }

    @Test fun restingHeartRateUpThreeDays() {
        val today = LocalDate.of(2026, 12, 18)
        fun days(recent: Int) = (0L..20L).associate { d -> today.minusDays(d).toString() to HeartDay(List(48) { 70 }, if (d < 3) recent else 58) }
        assertEquals(6, restHigh(AppState(heart = days(64)), today))
        assertNull(restHigh(AppState(heart = days(61)), today))
        assertNull(restHigh(AppState(heart = days(64).filterKeys { it != today.minusDays(1).toString() && it != today.minusDays(2).toString() }), today))
    }
}
