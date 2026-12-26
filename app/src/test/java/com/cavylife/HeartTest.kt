package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HeartTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val day = LocalDate.of(2026, 12, 10)
    private fun at(d: LocalDate, h: Int, m: Int = 0) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private fun flat(bpm: Int) = List(48) { bpm }

    @Test fun samplesBecomeHalfHourAverages() {
        val b = heartBuckets(listOf(at(day, 8, 0) to 60, at(day, 8, 20) to 80, at(day, 8, 40) to 100, at(day.plusDays(1), 0, 5) to 55), zone)
        assertEquals(70, b.getValue(day.toString())[16]) // 08:00–08:30
        assertEquals(100, b.getValue(day.toString())[17])
        assertEquals(0, b.getValue(day.toString())[18]) // no reading
        assertEquals(55, b.getValue(day.plusDays(1).toString())[0])
    }

    @Test fun restingIsALowPercentile() {
        assertNull(restFromBuckets(listOf(60, 70) + List(46) { 0 })) // too few readings
        assertEquals(55, restFromBuckets(listOf(52, 55, 60, 65, 70, 75, 80, 85, 90, 95, 100, 110) + List(36) { 0 }))
    }

    @Test fun stressFromHeartRateSkipsTrainingAndSleep() {
        val b = flat(60).toMutableList().apply { for (k in 20..23) this[k] = 95; for (k in 36..39) this[k] = 130 } // 10–12h high, 18–20h a workout
        val s = AppState(heart = (0L..13L).associate { day.minusDays(it).toString() to HeartDay(flat(60), rest = 60) } + (day.toString() to HeartDay(b, rest = 60)),
            workouts = listOf(Workout(1, at(day, 18), at(day, 20), Activity.WEIGHTS)))
        val lv = stressLevels(s, day, zone)
        assertEquals(2, lv[20]); assertEquals(0, lv[10]) // 95 vs resting 60: high; 60: calm
        assertNull(lv[36]) // training: not stress
        assertEquals(1, hrLevel(70, 60)); assertEquals(2, hrLevel(75, 60))
        assertEquals(0 to false, dayStress(s, day, zone)) // 4 high of 44 awake half-hours: still mostly calm
        val tense = s.copy(heart = s.heart + (day.toString() to HeartDay(flat(60).mapIndexed { k, v -> if (k % 3 == 0) 100 else v }, rest = 60)))
        assertEquals(2, dayStress(tense, day, zone)!!.first)
    }

    @Test fun hrvAgainstYourOwnNormalWins() {
        val past = (1L..14L).associate { day.minusDays(it).toString() to HeartDay(flat(60), rest = 60, hrv = 50.0) }
        assertEquals(2 to true, dayStress(AppState(heart = past + (day.toString() to HeartDay(flat(60), 60, 35.0))), day, zone)) // 35 < 40
        assertEquals(0 to true, dayStress(AppState(heart = past + (day.toString() to HeartDay(flat(60), 60, 60.0))), day, zone))
    }

    @Test fun keptForAHundredTwentyDaysAndSaved() {
        val s = mergeHeart(AppState(heart = mapOf(day.minusDays(200).toString() to HeartDay(flat(60)))), mapOf(day.toString() to HeartDay(flat(70), 58, 42.5)), day)
        assertEquals(setOf(day.toString()), s.heart.keys)
        assertEquals(s.heart, parseState(s.toJson()).heart)
        assertEquals(58, restBaseline(s, day))
    }

    @Test fun drinksMinutesApartAreOneLine() {
        val m = 60_000L
        val g = drinkGroups(listOf(Drink(3, 50 * m, 250), Drink(1, 0, 250), Drink(2, 15 * m, 250), Drink(4, 65 * m, 500)))
        assertEquals(listOf(listOf(1L, 2L), listOf(3L, 4L)), g.map { l -> l.map { it.id } }) // 0, 15 | 50, 65 (each within 20 min of the one before)
        assertTrue(drinkGroups(emptyList()).isEmpty())
    }
}
