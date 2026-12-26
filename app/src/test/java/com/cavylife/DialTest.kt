package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class DialTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private fun at(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, d, h, m).atZone(zone).toInstant().toEpochMilli()

    @Test fun midnightTopSixRightNoonBottom() {
        assertEquals(-90f, dialDeg(at(17, 0), zone), 0.01f)
        assertEquals(0f, dialDeg(at(17, 6), zone), 0.01f)
        assertEquals(90f, dialDeg(at(17, 12), zone), 0.01f)
        assertEquals(180f, dialArc(at(16, 20), at(17, 8), zone).second, 0.01f) // 12 h = half the dial
    }

    @Test fun drinksCloseTogetherAreOneDot() {
        // 9:00, 9:10, 9:25 are one group (gaps ≤ 20 min, like the timeline); 11:00 is its own.
        val s = AppState(drinks = listOf(Drink(1, at(17, 9), 200), Drink(2, at(17, 9, 10), 200), Drink(3, at(17, 9, 25), 250), Drink(4, at(17, 11), 300)))
        val water = ringEvents(s, at(17, 0), at(17, 23)).filter { it.kind == RingKind.WATER }
        assertEquals(listOf(RingEvent(at(17, 9, 25), RingKind.WATER, 1), RingEvent(at(17, 11), RingKind.WATER, 4)), water)
        assertEquals(650, drinkGroup(s, 1).sumOf { it.ml })
    }

    @Test fun runningFastShowsDoneAndToGo() {
        val s = AppState(fasts = listOf(Fast(1, at(16, 20), null, 16 * 60)))
        val p = dialParts(s, at(17, 8), zone)
        assertEquals(at(16, 20) to at(17, 8), p.fastDone)
        assertEquals(at(17, 8) to at(17, 12), p.fastToGo)
        assertNull(p.window)
    }

    @Test fun afterTheFastTheEatingWindowShows() {
        val s = logMeal(AppState(fasts = listOf(Fast(1, at(16, 20), at(17, 12), 16 * 60))), at(17, 12), 1)
        val p = dialParts(s, at(17, 14), zone)
        assertNull(p.fastDone)
        assertNotNull(p.window)
        assertEquals(at(16, 20) to at(17, 12), p.fastPast) // the fast that just ended still shows, faded
    }
}
