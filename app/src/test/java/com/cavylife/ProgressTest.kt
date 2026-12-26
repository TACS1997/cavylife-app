package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ProgressTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val D = 24 * H

    /** A finished fast ending [daysAgo] days before T at 08:00, lasting [hours]. */
    private fun f(id: Long, daysAgo: Int, hours: Double, goal: Int = 960, hunger: Int? = 2, energy: Int? = 4): Fast {
        val end = T - daysAgo * D
        return Fast(id, end - (hours * H).toLong(), end, goal, hunger, energy, 3)
    }

    @Test fun streakCountsGoalDaysEndingTodayOrYesterday() {
        val s = AppState(fasts = listOf(f(1, 4, 16.0), f(2, 2, 16.5), f(3, 1, 17.0), f(4, 0, 16.0)))
        assertEquals(Streak(3, 3), streak(s, T + H, zone))
        // Today not done yet: streak still runs from yesterday.
        val y = AppState(fasts = listOf(f(2, 2, 16.5), f(3, 1, 17.0)))
        assertEquals(2, streak(y, T + H, zone).current)
        // Missed day breaks it; best remembers.
        val broken = AppState(fasts = listOf(f(1, 5, 16.0), f(2, 4, 16.0), f(3, 3, 16.0), f(4, 1, 10.0)))
        assertEquals(Streak(0, 3), streak(broken, T + H, zone))
    }

    @Test fun statsAndHeatmap() {
        val s = AppState(fasts = listOf(f(1, 1, 16.0), f(2, 0, 12.0), Fast(9, T, null, 960)))
        val st = fastStats(s)
        assertEquals(2, st.count); assertEquals(840, st.avgMin); assertEquals(960, st.longestMin); assertEquals(50, st.goalPct)
        val days = dayMarks(s, zone)
        assertTrue(reachedGoal(days[Instant.ofEpochMilli(T - D).atZone(zone).toLocalDate()]!!))
        assertEquals(2L, days[Instant.ofEpochMilli(T).atZone(zone).toLocalDate()]!!.id)
    }

    @Test fun hungerByHourUsesLocalHour() {
        val s = AppState(hunger = listOf(HungerTap(T, 1), HungerTap(T + 10 * M, 1), HungerTap(T + 3 * H, 1)))
        val h = hungerByHour(s, zone)
        assertEquals(2, h[8]); assertEquals(1, h[11]); assertEquals(3, h.sum())
    }

    @Test fun coachSuggestsShorterAfterStruggles() {
        val s = AppState(goalMin = 960, fasts = listOf(f(1, 2, 16.0), f(2, 1, 15.5), f(3, 0, 14.5)))
        assertEquals(900, coachSuggestion(s, T)) // newest ended >1h early: -60
        val mild = AppState(goalMin = 960, fasts = listOf(f(1, 1, 16.0, hunger = 4), f(2, 0, 15.5)))
        assertEquals(930, coachSuggestion(mild, T))
        assertNull(coachSuggestion(mild.copy(settings = Settings(modulesOff = setOf("COACH"))), T)) // coach module off
        assertNull(coachSuggestion(s.copy(settings = Settings(coachHandled = 3)), T)) // answered
        assertNull(coachSuggestion(s.copy(settings = Settings(autoAdjust = false)), T))
        assertNull(coachSuggestion(AppState(goalMin = 720, fasts = listOf(f(1, 1, 8.0, 720), f(2, 0, 8.0, 720))), T)) // floor 12h
    }

    @Test fun coachSuggestsLongerAfterThreeComfortableFasts() {
        val s = AppState(goalMin = 960, fasts = listOf(f(1, 2, 16.0), f(2, 1, 16.2), f(3, 0, 16.5)))
        assertEquals(990, coachSuggestion(s, T))
        assertNull(coachSuggestion(s.copy(settings = Settings(lastIncreaseAt = T - D)), T)) // within 3 days
        assertNull(coachSuggestion(s.copy(settings = Settings(maxFastMin = 960)), T)) // at max
        // Fasts at an older goal don't count toward an increase.
        assertNull(coachSuggestion(AppState(goalMin = 990, fasts = s.fasts), T))
        // A late hungry tap makes a fast a struggle.
        val tapped = s.copy(hunger = listOf(HungerTap(T - H, 3)))
        assertNull(coachSuggestion(tapped, T))
    }

    @Test fun acceptAndDismiss() {
        val s = AppState(goalMin = 960, fasts = listOf(f(1, 2, 16.0), f(2, 1, 16.2), f(3, 0, 16.5)))
        val a = acceptCoach(s, 990, T)
        assertEquals(990, a.goalMin); assertEquals(3L, a.settings.coachHandled); assertEquals(T, a.settings.lastIncreaseAt)
        assertNull(coachSuggestion(a, T))
        val d = dismissCoach(s)
        assertEquals(960, d.goalMin); assertNull(coachSuggestion(d, T))
    }

    @Test fun bodyShapeFromBmi() {
        assertEquals(0, bodyShape(180, 55.0)) // 17.0
        assertEquals(1, bodyShape(180, 70.0)) // 21.6
        assertEquals(2, bodyShape(180, 78.0)) // 24.1
        assertEquals(3, bodyShape(180, 90.0)) // 27.8
        assertEquals(4, bodyShape(180, 100.0)) // 30.9
        assertEquals(2, shapeOf(AppState(), null))
    }

    @Test fun goalDateFromTrend() {
        val ws = (0..20).map { Weight(T - (20 - it) * D, 90.0 - it * 0.1) } // -0.7 kg/week
        val at = goalDate(ws, 85.0, T)!!
        val days = (at - T) / D
        assertTrue("$days", days in 25..40) // ~3 kg left at 0.1 kg per day
        assertNull(goalDate(ws, 95.0, T)) // moving away
        assertNull(goalDate(ws.take(2), 85.0, T)) // too little data
    }

    @Test fun addDeletePastFasts() {
        val s = AppState(fasts = listOf(f(1, 1, 16.0)))
        val added = (addPastFast(s, T - 3 * D, T - 3 * D + 14 * H, T) as EditResult.Ok).state
        assertEquals(2, added.fasts.size)
        assertEquals(EditResult.Err(EditError.OVERLAPS_PREVIOUS), addPastFast(s, T - D - 2 * H, T - D + H, T))
        assertEquals(EditResult.Err(EditError.END_BEFORE_START), addPastFast(s, T - 2 * H, T - 3 * H, T))
        assertEquals(EditResult.Err(EditError.START_IN_FUTURE), addPastFast(s, T - H, T + H, T))
    }

    @Test fun addOngoingFast() {
        val s = AppState(fasts = listOf(Fast(1, T - 2 * D, T - 2 * D + 16 * H, 960)))
        val added = (addPastFast(s, T - D, null, T) as EditResult.Ok).state
        assertEquals(T - D, added.activeFast!!.start)
        assertEquals(EditResult.Err(EditError.ALREADY_FASTING), addPastFast(added, T - H, null, T))
        assertEquals(EditResult.Err(EditError.OVERLAPS_PREVIOUS), addPastFast(s, T - 2 * D + H, null, T))
        assertEquals(1, deleteFast(added, 1).fasts.size)
    }

    @Test fun healthConnectWeightsMergeWithoutDuplicates() {
        val s = AppState(weights = listOf(Weight(T, 80.0)))
        val m = mergeWeights(s, listOf(Weight(T, 80.0, "healthconnect"), Weight(T + D, 79.5, "healthconnect")), T + D)
        assertEquals(2, m.weights.size)
        assertEquals(T + D, m.settings.lastHcImport)
        assertEquals(m, mergeWeights(m, listOf(Weight(T + D, 79.5, "healthconnect")), T + D))
    }

    @Test fun insightsNeedEnoughData() {
        val few = AppState(fasts = (1..5).map { f(it.toLong(), it, 16.0) })
        assertTrue(insights(few, zone).isEmpty())
        // 12 fasts over 3 weeks: evening starts (ending 08:00 after 16h = 16:00 start) all reach goal; ones started late fail.
        val many = AppState(fasts = (1..12).map { i -> if (i % 2 == 0) f(i.toLong(), i * 2, 16.0) else f(i.toLong(), i * 2, 10.0) },
            hunger = (1..10).map { HungerTap(T - it * D + 3 * H, 1) })
        val ins = insights(many, zone)
        assertTrue(ins.toString(), ins.any { it is Insight.HungerPeak && it.hour == 11 })
    }

    @Test fun weighReminderMondayUnlessWeighedRecently() {
        val p = Profile(Goal.LOSE_WEIGHT, emptySet(), 180, null, Experience.NEW, 1200, "B", Fur.GINGER)
        val s = AppState(profile = p) // T is Thursday 2026-12-03
        val e = nextEvents(s, T, zone).single { it.kind == EventKind.WEIGH }
        val d = Instant.ofEpochMilli(e.at).atZone(zone)
        assertEquals(java.time.DayOfWeek.MONDAY, d.dayOfWeek); assertEquals(8, d.hour)
        assertTrue(nextEvents(s.copy(settings = Settings(notif = Notif(weigh = false))), T, zone).none { it.kind == EventKind.WEIGH })
    }

    @Test fun forecastToGoal() {
        val ws = (0..20).map { Weight(T - (20 - it) * D, 90.0 - it * 0.1) }
        val s = AppState(weights = ws, profile = Profile(Goal.LOSE_WEIGHT, emptySet(), 175, 85.0, Experience.SOME, 1200, "B", Fur.GINGER))
        val f = forecast(s, T)!!
        assertTrue(f.perWeek < 0)
        val more = forecast(s, T, WHAT_IFS.toSet())!!
        assertTrue(more.perWeek < f.perWeek) // what-if helps
        assertTrue(more.date!! < f.date!!)
        assertTrue(f.dateLo!! <= f.date!! && f.date!! <= f.dateHi!!)
        // No trend yet: habits alone (fasts + workouts) still give a forecast.
        val fresh = s.copy(weights = listOf(Weight(T, 90.0)), fasts = (1..4).map { Fast(it.toLong(), T - it * D - 16 * H, T - it * D, 960) })
        assertTrue(forecast(fresh, T)!!.perWeek < 0)
        assertNull(forecast(s.copy(profile = s.profile!!.copy(targetKg = null)), T))
    }
}
