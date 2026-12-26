package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

const val H = 3_600_000L
const val M = 60_000L
val T: Long = ZonedDateTime.of(2026, 12, 3, 8, 0, 0, 0, ZoneId.of("Europe/Lisbon")).toInstant().toEpochMilli()

private fun ok(r: EditResult) = (r as EditResult.Ok).state

class FastingTest {
    @Test fun stages() {
        assertEquals(Stage.FED, stageAt(0))
        assertEquals(Stage.SUGAR_DROP, stageAt(240))
        assertEquals(Stage.FAT_BURN, stageAt(720))
        assertEquals(Stage.KETOSIS, stageAt(1000))
        assertEquals(Stage.EXTENDED, stageAt(5000))
        assertEquals(Stage.KETOSIS, nextStage(Stage.FAT_BURN))
        assertNull(nextStage(Stage.EXTENDED))
    }

    @Test fun startingGoals() {
        assertEquals(720, startingGoal(Experience.NEW))
        assertEquals(840, startingGoal(Experience.SOME))
        assertEquals(960, startingGoal(Experience.EXPERIENCED))
    }

    @Test fun windowClampsForLongGoals() {
        assertEquals(480, windowTargetMin(960))
        assertEquals(0, windowTargetMin(1440))
        assertEquals(0, windowTargetMin(2000))
        val meal = listOf(Meal(1, T + 18 * H, 2))
        assertNull(windowEnd(Fast(1, T, T + 24 * H, 1440), 1440, meal))
        assertEquals(T + 18 * H + 8 * H, windowEnd(Fast(1, T, T + 16 * H, 960), 960, meal))
        // Plan changed 18:6 -> 16:8 after the fast: the window follows the new plan.
        assertEquals(T + 18 * H + 8 * H, windowEnd(Fast(1, T, T + 18 * H, 1080), 960, meal))
    }

    @Test fun windowStartsAtFirstMealAfterFast() {
        val f = Fast(1, T, T + 16 * H, 960)
        assertNull(windowEnd(f, 960, emptyList()))
        assertNull(windowEnd(f, 960, listOf(Meal(1, T - H, 2)))) // a meal before the fast does not count
        assertEquals(T + 17 * H + 8 * H, windowEnd(f, 960, listOf(Meal(2, T + 19 * H, 1), Meal(3, T + 17 * H, 2))))
    }

    @Test fun finishedLatestFastCanCarryOn() {
        val s = AppState(fasts = listOf(Fast(1, T - 40 * H, T - 24 * H, 960), Fast(2, T - 20 * H, T - 4 * H, 960)))
        assertNull(ok(editFast(s, 2, T - 20 * H, null, T)).fasts.last().end)
        // Only the latest one, and not while another fast runs.
        assertEquals(EditResult.Err(EditError.OVERLAPS_PREVIOUS), editFast(s, 1, T - 40 * H, null, T))
        val running = s.copy(fasts = s.fasts + Fast(3, T - H, null, 960))
        assertEquals(EditResult.Err(EditError.ALREADY_FASTING), editFast(running, 2, T - 20 * H, null, T))
    }

    @Test fun startCapsGoalToMax() {
        val s = AppState(goalMin = 1500, settings = Settings(maxFastMin = 1200))
        assertEquals(1200, ok(startFast(s, T, T)).activeFast!!.goalMin)
    }

    @Test fun startInThePastIsAllowed() {
        assertEquals(T - 2 * H, ok(startFast(AppState(), T - 2 * H, T)).activeFast!!.start)
    }

    @Test fun rejectsStartInFuture() =
        assertEquals(EditResult.Err(EditError.START_IN_FUTURE), startFast(AppState(), T + M, T))

    @Test fun rejectsSecondFast() {
        val s = ok(startFast(AppState(), T, T))
        assertEquals(EditResult.Err(EditError.ALREADY_FASTING), startFast(s, T + H, T + H))
    }

    @Test fun rejectsEndBeforeStart() {
        val s = ok(startFast(AppState(), T, T))
        assertEquals(EditResult.Err(EditError.END_BEFORE_START), endFast(s, T - 1, T + H, null, null, null, ""))
    }

    @Test fun rejectsEndWhenNotFasting() =
        assertEquals(EditResult.Err(EditError.NOT_FASTING), endFast(AppState(), T, T, null, null, null, ""))

    @Test fun endStoresRating() {
        val s = ok(endFast(ok(startFast(AppState(), T, T)), T + 16 * H, T + 16 * H, 2, 4, 5, "nice"))
        val f = s.fasts.single()
        assertEquals(T + 16 * H, f.end); assertEquals(2, f.hunger); assertEquals(4, f.energy); assertEquals(5, f.mood); assertEquals("nice", f.note)
        assertNull(s.activeFast)
    }

    @Test fun runningFastShortensEarlierOnes() {
        val ended = ok(endFast(ok(startFast(AppState(), T - 20 * H, T - 20 * H)), T, T, null, null, null, ""))
        val started = ok(startFast(ended, T - H, T + H))
        assertEquals(T - H, started.fasts.first().end)
        assertEquals(T - H, started.activeFast!!.start)
        val running = ok(startFast(ended, T + 2 * H, T + 2 * H))
        val id = running.activeFast!!.id
        val edited = ok(editFast(running, id, T - H, null, T + 3 * H))
        assertEquals(T - H, edited.activeFast!!.start)
        assertEquals(T - H, edited.fasts.first { it.end != null }.end)
        assertEquals(T + H, ok(editFast(running, id, T + H, null, T + 3 * H)).activeFast!!.start)
    }

    @Test fun finishedFastsMayNotOverlap() {
        val a = ok(endFast(ok(startFast(AppState(), T - 20 * H, T - 20 * H)), T - 10 * H, T, null, null, null, ""))
        val b = ok(endFast(ok(startFast(a, T - 5 * H, T)), T - H, T, null, null, null, ""))
        val bId = b.fasts.last().id
        assertEquals(EditResult.Err(EditError.OVERLAPS_PREVIOUS), editFast(b, bId, T - 12 * H, T - H, T))
    }

    @Test fun trimOverlapsMakesRoom() {
        val ended = ok(endFast(ok(startFast(AppState(), T - 20 * H, T - 20 * H)), T, T, null, null, null, ""))
        val cut = trimOverlaps(ended, T - H)
        assertEquals(T - H, cut.fasts.single().end)
        assertEquals(T - 2 * H, ok(startFast(trimOverlaps(ended, T - 2 * H), T - 2 * H, T + H)).activeFast!!.start)
        assertTrue(trimOverlaps(ended, T - 21 * H).fasts.isEmpty()) // fully covered: dropped
        assertEquals(ended, trimOverlaps(ended, T + H)) // no overlap: untouched
    }

    @Test fun editRejectsNonsense() {
        val s = ok(startFast(AppState(), T, T))
        val id = s.activeFast!!.id
        assertEquals(EditResult.Err(EditError.START_IN_FUTURE), editFast(s, id, T + 2 * H, null, T + H))
        assertEquals(EditResult.Err(EditError.END_BEFORE_START), editFast(s, id, T, T - M, T + H))
    }

    @Test fun fastPastGoalKeepsRunning() {
        val s = ok(startFast(AppState(goalMin = 960), T, T))
        val now = T + 37 * H
        assertTrue(s.activeFast != null)
        assertEquals(Stage.LONG, stageAt(elapsedMin(s.activeFast!!, now)))
    }

    @Test fun elapsedIgnoresZoneChange() {
        // Epoch millis carry no zone: travelling / DST cannot change the elapsed time.
        val f = Fast(1, T, null, 960)
        assertEquals(600L, elapsedMin(f, T + 10 * H))
    }

    @Test fun waterResetsAtLocalMidnight() {
        val lisbon = ZoneId.of("Europe/Lisbon")
        val midnight = ZonedDateTime.of(2026, 12, 4, 0, 0, 0, 0, lisbon).toInstant().toEpochMilli()
        val drinks = listOf(Drink(1, midnight - 10 * M, 250), Drink(2, midnight + 10 * M, 330))
        assertEquals(330, waterTodayMl(drinks, midnight + 20 * M, lisbon))
    }

    @Test fun waterTargetFromWeight() {
        assertEquals(2800, waterTargetMl(AppState(weights = listOf(Weight(T, 80.0)))))
        assertEquals(2850, waterTargetMl(AppState(weights = listOf(Weight(T, 82.0))))) // 2870 → nearest 50 = 2850
        assertEquals(2000, waterTargetMl(AppState(weights = listOf(Weight(T, 80.0)), settings = Settings(waterTargetMl = 2000))))
        assertEquals(2000, waterTargetMl(AppState()))
    }

    @Test fun drinksAddEditDelete() {
        var s = addDrink(AppState(), 250, T)
        s = addDrink(s, 500, T + M)
        assertEquals(2, s.drinks.size)
        val id = s.drinks.first().id
        s = editDrink(s, id, 150)
        assertEquals(150, s.drinks.first { it.id == id }.ml)
        s = deleteDrink(s, id)
        assertEquals(listOf(500), s.drinks.map { it.ml })
    }

    @Test fun hungryOnlyWhileFasting() {
        assertEquals(AppState(), tapHungry(AppState(), T))
        val s = ok(startFast(AppState(), T, T))
        assertEquals(1, tapHungry(s, T + H).hunger.size)
    }

    @Test fun changingGoalUpdatesRunningFast() {
        val s = ok(startFast(AppState(goalMin = 960), T, T))
        val g = setGoal(s, 1080)
        assertEquals(1080, g.goalMin)
        assertEquals(1080, g.activeFast!!.goalMin)
        assertEquals(1200, setGoal(s, 2000).goalMin) // capped at max (default 20h)
        assertEquals(720, setGoal(s, 300).goalMin)   // never below 12h
    }

    @Test fun loweringMaxLowersGoalAndRunningFast() {
        val s = ok(startFast(AppState(goalMin = 1200, settings = Settings(maxFastMin = 1440)), T, T))
        val m = setMaxFast(s, 960)
        assertEquals(960, m.settings.maxFastMin)
        assertEquals(960, m.goalMin)
        assertEquals(960, m.activeFast!!.goalMin)
        assertEquals(2880, setMaxFast(s, 3500).settings.maxFastMin) // never above 48h
    }

    @Test fun endedFastsKeepTheirGoal() {
        val s = ok(endFast(ok(startFast(AppState(goalMin = 960), T, T)), T + H, T + H, null, null, null, ""))
        assertEquals(960, setGoal(s, 1080).fasts.single().goalMin)
    }
}

class MealTest {
    private val zone = java.time.ZoneId.of("Europe/Lisbon")
    private val D = 24 * H

    @Test fun mealsAndTips() {
        var s = AppState(profile = sampleState().profile!!.copy(usualStartMin = 20 * 60), goalMin = 18 * 60)
        s = logMeal(s, T, 1, " pasta "); assertEquals("pasta", s.meals.single().note)
        s = editMeal(s, s.meals.single().copy(size = 2)); assertEquals(2, s.meals.single().size)
        assertEquals(1, todayMeals(s, T + H, zone).size)
        assertEquals(s.meals.single(), lastMealBefore(s, T + 2 * H)); org.junit.Assert.assertNull(lastMealBefore(s, T + 7 * H))
        s = deleteMeal(s, T); assertTrue(s.meals.isEmpty())
        // 18:6 fasts ending at 12:00 (T + 4h); meals at 13:00, then late meals at 20:00 (window closed at 18:00); fasts start 22:00.
        val noon = T + 4 * H
        val fasts = (1..5).map { d -> Fast(d.toLong(), noon - d * D - 14 * H, noon - d * D, 18 * 60) }
        s = s.copy(fasts = fasts)
        for (d in 1..5) { s = logMeal(s, noon - d * D + H, 1); s = logMeal(s, noon - d * D + 8 * H, 0) }
        val tips = mealTips(s, noon, zone).map { it.kind }
        assertTrue(MealTipKind.LATE_MEALS in tips)
        val first = mealTips(s, noon, zone).first { it.kind == MealTipKind.FIRST_MEAL }
        assertEquals(13 * 60, first.a); assertEquals(19 * 60, first.b) // first meal 13:00 + 6h window = start 19:00
        assertTrue(MealTipKind.START_FROM_MEAL in tips) // last meal 20:00, fast started 22:00
    }

    @Test fun resumeLastFast() {
        val ended = ok(endFast(ok(startFast(AppState(goalMin = 960), T, T)), T + 10 * H, T + 10 * H, 3, 3, 3, "x"))
        val back = resumeFast(ended, T + 10 * H + 5 * M)!!
        assertNull(back.activeFast!!.end)
        assertNull(back.activeFast!!.hunger)
        assertNull(resumeFast(ended, T + 10 * H + 31 * M)) // too late
        val ate = ended.copy(meals = listOf(Meal(1, T + 10 * H + 2 * M)))
        assertNull(resumeFast(ate, T + 10 * H + 5 * M)) // ate since
        assertNull(resumeFast(back, T + 10 * H + 6 * M)) // already running
    }
}
