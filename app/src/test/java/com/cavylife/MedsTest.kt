package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class MedsTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val day = LocalDate.of(2026, 12, 3) // a Thursday; T is 08:00 that day
    private fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private val since = at(day.minusDays(30), 0)
    private val pill = Med(1, "Vit D", "1 pill", times = listOf(9 * 60, 21 * 60), since = since)

    @Test fun dosesFollowTimesAndWeekdays() {
        assertEquals(listOf(at(day, 9), at(day, 21)), dosesOn(pill, day, zone))
        val mondays = pill.copy(days = setOf(1))
        assertTrue(dosesOn(mondays, day, zone).isEmpty()); assertEquals(2, dosesOn(mondays, day.plusDays(4), zone).size)
        assertTrue(dosesOn(pill.copy(since = at(day, 12)), day, zone) == listOf(at(day, 21))) // none before it was added
    }

    @Test fun takeSkipSnoozeAndTheNextReminder() {
        var s = AppState(meds = listOf(pill.copy(pills = 10)))
        assertEquals(Event(at(day, 9), EventKind.MED, med = 1, due = at(day, 9)), nextMedEvents(s, T, zone).first())
        s = takeDose(s, 1, at(day, 9), at(day, 9, 5))
        assertEquals(9, s.meds.single().pills) // one pill per dose used up
        assertTrue(s.doseLogs.single().taken)
        assertEquals(at(day, 21), nextMedEvents(s, at(day, 9, 6), zone).first().at) // 09:00 answered: next is 21:00
        s = snoozeDose(s, 1, at(day, 21), at(day, 21))
        assertEquals(at(day, 21, 10), nextMedEvents(s, at(day, 21), zone).first().at) // snoozed 10 min
        s = skipDose(s, 1, at(day, 21), at(day, 21, 10))
        assertFalse(s.doseLogs.last().taken)
        assertEquals(at(day.plusDays(1), 9), nextMedEvents(s, at(day, 21, 11), zone).first().at)
    }

    @Test fun refillAndStreak() {
        val m = pill.copy(pills = 20, perDose = 1) // 2 a day: 10 days left
        assertEquals(10, daysLeft(m)); assertNull(daysLeft(pill))
        assertTrue(needsRefill(m.copy(pills = 14))); assertFalse(needsRefill(m))
        // Taken on time the last 3 days (within an hour), late 4 days ago: a 3-day streak.
        var s = AppState(meds = listOf(m))
        for (k in 1..3) for (h in listOf(9, 21)) s = takeDose(s, 1, at(day.minusDays(k.toLong()), h), at(day.minusDays(k.toLong()), h, 20))
        for (h in listOf(9, 21)) s = takeDose(s, 1, at(day.minusDays(4), h), at(day.minusDays(4), h) + 3 * 3_600_000L)
        assertEquals(3, medStreak(s, T, zone)) // today 09:00 is not due yet: today does not count either way
    }

    @Test fun withFoodDuringAFastIsFlagged() {
        val food = pill.copy(food = 1)
        val fasting = AppState(meds = listOf(food), fasts = listOf(Fast(9, at(day.minusDays(1), 20), null, 960)))
        assertEquals(at(day, 12), foodClash(fasting, food, at(day, 9))) // fast ends 12:00: move it there
        assertNull(foodClash(fasting, food, at(day, 21)))
        assertNull(foodClash(fasting, pill, at(day, 9))) // "any time" medicines are fine
    }

    @Test fun moveOnlyTodayOrEveryDay() {
        val food = pill.copy(food = 1)
        val s = AppState(meds = listOf(food), fasts = listOf(Fast(9, at(day.minusDays(1), 20), null, 960))) // fast ends 12:00
        val today = moveToday(s, 1, at(day, 9), at(day, 12))
        assertEquals(at(day, 12), doseAt(today, 1, at(day, 9))) // shown and reminded at 12:00
        assertEquals(at(day, 12), nextMedEvents(today, T, zone).first().at)
        assertNull(foodClash(today, food, doseAt(today, 1, at(day, 9))))
        assertEquals(listOf(9 * 60, 21 * 60), today.meds.single().times) // the usual time stays
        val always = moveEveryDay(s, 1, at(day, 9), at(day, 12), zone)
        assertEquals(listOf(12 * 60, 21 * 60), always.meds.single().times)
    }

    @Test fun takenEarlierAndChangeTheTime() {
        var s = takeDose(AppState(meds = listOf(pill)), 1, at(day, 9), at(day, 8, 30)) // "Taken earlier": 08:30
        assertEquals(at(day, 8, 30), s.doseLogs.single().at)
        s = setDoseTime(s, 1, at(day, 9), at(day, 9, 40))
        assertEquals(at(day, 9, 40), s.doseLogs.single().at)
        assertTrue(s.doseLogs.single().taken)
        assertEquals(s, setDoseTime(s, 1, at(day, 21), at(day, 21, 5))) // no log for that dose: nothing changes
    }
}
