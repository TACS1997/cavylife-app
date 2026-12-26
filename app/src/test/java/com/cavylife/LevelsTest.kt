package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class LevelsTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val monday = LocalDate.of(2026, 12, 7)
    private val T = monday.atStartOfDay(zone).toInstant().toEpochMilli()
    private val H = 3_600_000L

    @Test fun boughtLevelGiftSwapsForAFreeItemOfAboutThatPrice() {
        val s = AppState(owned = setOf("monocle"))
        assertEquals(listOf("monocle"), swapsDue(s, 10))
        assertTrue(swapsDue(s, 9).isEmpty())
        val choices = swapChoices(s, "monocle")
        assertTrue(choices.isNotEmpty() && choices.all { it.price in 63..117 && it.id != "monocle" && it.id !in LEVEL_ITEMS })
        val after = swapLevelItem(s, "monocle", choices.first().id)
        assertTrue(swapsDue(after, 10).isEmpty())
        assertEquals(coinsSpent(s), coinsSpent(after)) // the picked item is free
    }

    @Test fun levelsGrowSlowerEachTime() {
        assertEquals(Level(1, 0, 100), levelOf(0))
        assertEquals(Level(2, 0, 200), levelOf(100))
        assertEquals(Level(2, 150, 200), levelOf(250))
        assertEquals(3, levelOf(300).n)
    }

    @Test fun xpFromWhatYouDo() {
        val s = AppState(goalMin = 960,
            fasts = listOf(Fast(1, T, T + 17 * H, 960), Fast(2, T + 24 * H, T + 30 * H, 960)), // one at goal, one short
            workouts = listOf(Workout(3, T, T + H, Activity.WEIGHTS), Workout(4, T, T + 60_000, Activity.STAIRS, flights = 12)),
            drinks = listOf(Drink(5, T + H, 3000)), settings = Settings(waterTargetMl = 2000))
        assertEquals(10 + 10 + 5 + 10 + 2 + 3, xp(s, zone))
    }

    @Test fun recapOfLastWeek() {
        val s = AppState(fasts = listOf(Fast(1, T, T + 17 * H, 960), Fast(2, T - 48 * H, T - 30 * H, 960)),
            workouts = listOf(Workout(3, T + 30 * H, T + 31 * H, Activity.WEIGHTS)),
            weights = listOf(Weight(T - 24 * H, 80.0), Weight(T + 100 * H, 79.2)))
        val r = weekRecap(s, monday, zone)
        assertEquals(1, r.fasts); assertEquals(1, r.goals); assertEquals(17 * 60L, r.longestMin)
        assertEquals(1, r.workouts); assertEquals(60, r.workoutMin); assertEquals(-0.8, r.weightChange!!, 0.001)
        assertEquals(monday, lastMonday(LocalDate.of(2026, 12, 16)))
        assertTrue(weekRecap(s, monday.plusWeeks(2), zone).empty)
    }

    @Test fun latestMeasurementPerPart() {
        val l = listOf(Measure(1, T, "waist", 90.0), Measure(2, T + H, "waist", 87.5), Measure(3, T, "arm", 33.0))
        assertEquals(listOf(Triple("waist", 87.5, -2.5), Triple("arm", 33.0, null)), latestMeasures(l))
    }

    @Test fun discardTakesBackItsBadges() {
        // A stairs session still going (not saved) earned a stairs badge; discarding it takes the badge back, keeps the rest.
        val going = Workout(9, T, null, Activity.STAIRS, flights = 500)
        val done = Workout(8, T - 48 * H, T - 47 * H, Activity.WEIGHTS)
        val s = AppState(workouts = listOf(done, going), badgeDates = mapOf("first_workout" to T, "stairs_100" to T))
        val after = cancelWorkout(s, T, zone)
        assertEquals(listOf(done), after.workouts)
        assertEquals(setOf("first_workout"), after.badgeDates.keys)
    }
}
