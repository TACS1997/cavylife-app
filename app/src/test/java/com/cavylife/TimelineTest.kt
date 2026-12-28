package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class TimelineTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private fun at(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, d, h, m).atZone(zone).toInstant().toEpochMilli()

    @Test fun aDayInOrderWithOnlyItsOwnThings() {
        var s = AppState(fasts = listOf(Fast(1, at(16, 20), at(17, 12), 16 * 60)))
        s = addDrink(s, 250, at(17, 9))
        s = logMeal(s, at(17, 12, 30), 1)
        s = addDrink(s, 250, at(16, 22)) // yesterday
        val day = timelineDay(s, LocalDate.of(2026, 12, 17), zone, at(17, 23))
        assertEquals(listOf(TKind.WATER, TKind.FAST_END, TKind.MEAL), day.map { it.kind })
        assertEquals(16 * 60L, day.first { it.kind == TKind.FAST_END }.extra) // 20:00 -> 12:00 = 16 h
        assertEquals("goal", day.first { it.kind == TKind.FAST_END }.text)
        val yesterday = timelineDay(s, LocalDate.of(2026, 12, 16), zone, at(17, 23))
        assertEquals(listOf(TKind.FAST_START, TKind.WATER), yesterday.map { it.kind })
    }

    @Test fun twoWorkoutsEndingTogetherKeepTheirOwnKeys() { // issue 6: the timeline closed the app
        val s = AppState(workouts = listOf(Workout(1, at(17, 9), at(17, 10), Activity.WEIGHTS, steps = listOf(Step("x", listOf(SetLog(10, 20.0, done = true))))), Workout(2, at(17, 9, 5), at(17, 10), Activity.RUN)))
        val coins = timelineDay(s, LocalDate.of(2026, 12, 17), zone, at(17, 23), coinLedger(s, zone, at(17, 23))).filter { it.kind == TKind.COINS && it.text == "workout" }
        assertEquals(2, coins.size); assertEquals(coins[0], coins[1])
        assertEquals(listOf("a", "b", "a#2", "a#3"), uniqueKeys(listOf("a", "b", "a", "a")))
    }

    @Test fun plannedThingsOnlyTodayAndOnlyLater() {
        val med = Med(1, "Pill", "", listOf(8 * 60, 20 * 60), since = 0)
        val s = AppState(meds = listOf(med))
        val today = timelineDay(s, LocalDate.of(2026, 12, 17), zone, at(17, 12))
        assertEquals(listOf(TKind.PLAN_MED), today.map { it.kind }) // 08:00 is past and not taken: not planned any more
        assertTrue(today.all { it.planned })
        assertTrue(timelineDay(s, LocalDate.of(2026, 12, 16), zone, at(17, 12)).isEmpty()) // past days: only what was done
    }
}
