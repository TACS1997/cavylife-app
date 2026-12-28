package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private fun at(day: Int, h: Int, m: Int = 0, month: Int = 12) = ZonedDateTime.of(2026, month, day, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private val profile = Profile(Goal.HEALTH, emptySet(), 170, null, Experience.NEW, 20 * 60, "Bolota", Fur.GINGER)
    private fun fasting(start: Long, goal: Int = 960, notif: Notif = Notif()) =
        AppState(profile = profile, fasts = listOf(Fast(1, start, null, goal)), settings = Settings(notif = notif))

    @Test fun weekReportSundayAtSeven() {
        val thu = java.time.LocalDate.of(2026, 12, 17).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val at = nextEvents(fasting(thu), thu, zone).single { it.kind == EventKind.WEEKLY }.at
        assertEquals(java.time.LocalDate.of(2026, 12, 20).atTime(19, 0), java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDateTime())
    }

    @Test fun stagesAndGoalWhileFasting() {
        val s = fasting(T)
        val ev = nextEvents(s, T, zone)
        val stages = ev.filter { it.kind == EventKind.STAGE }
        assertEquals(Stage.SUGAR_DROP, stages[0].stage); assertEquals(T + 4 * H, stages[0].at)
        assertEquals(Stage.GLYCOGEN, stages[1].stage); assertEquals(T + 8 * H, stages[1].at)
        assertEquals(T + 16 * H, ev.single { it.kind == EventKind.GOAL_REACHED }.at)
        assertEquals(ev.sortedBy { it.at }, ev)
        assertTrue(ev.all { it.at > T })
    }

    @Test fun disabledKindsAreSkipped() {
        val ev = nextEvents(fasting(T, notif = Notif(stages = false)), T, zone)
        assertTrue(ev.none { it.kind == EventKind.STAGE })
    }

    @Test fun noWindowClosingAfterDayLongGoal() {
        val s = AppState(profile = profile, goalMin = 1440, fasts = listOf(Fast(1, T - 24 * H, T, 1440)))
        assertTrue(nextEvents(s, T, zone).none { it.kind == EventKind.WINDOW_CLOSING })
    }

    @Test fun windowClosingHalfHourBefore() {
        val s = AppState(profile = profile, goalMin = 960, fasts = listOf(Fast(1, T - 16 * H, T, 960)), meals = listOf(Meal(1, T, 2)))
        assertEquals(T + 8 * H - 30 * M, nextEvents(s, T, zone).single { it.kind == EventKind.WINDOW_CLOSING }.at)
    }

    @Test fun startReminderTodayOrTomorrow() {
        val s = AppState(profile = profile)
        assertEquals(at(3, 20), nextEvents(s, at(3, 19), zone).single { it.kind == EventKind.START_REMINDER }.at)
        assertEquals(at(4, 20), nextEvents(s, at(3, 21), zone).single { it.kind == EventKind.START_REMINDER }.at)
        assertTrue(nextEvents(fasting(at(3, 18)), at(3, 19), zone).none { it.kind == EventKind.START_REMINDER })
    }

    @Test fun waterWaitsForAwakeHours() {
        val s = AppState(profile = profile)
        val w = nextEvents(s, at(3, 23), zone).single { it.kind == EventKind.WATER }.at
        assertTrue(w >= at(4, 8))
        assertTrue(w <= at(4, 10))
    }

    @Test fun waterTwoHoursAfterLastDrink() {
        val s = AppState(profile = profile, drinks = listOf(Drink(1, at(3, 12), 250)))
        assertEquals(at(3, 14), nextEvents(s, at(3, 13), zone).single { it.kind == EventKind.WATER }.at)
    }

    @Test fun noWaterRemindersTwoHoursBeforeBed() { // bed at 22:00 by default
        fun next(drinkAt: Long) = nextEvents(AppState(profile = profile, drinks = listOf(Drink(1, drinkAt, 250))), drinkAt + 60_000, zone).single { it.kind == EventKind.WATER }.at
        assertEquals(at(3, 19), next(at(3, 17)))
        assertEquals(at(4, 10), next(at(3, 18) + 30 * 60_000))
        assertTrue(lateForWater(AppState(), at(3, 20) + 60_000, zone)); assertFalse(lateForWater(AppState(), at(3, 19), zone))
    }

    @Test fun sameStateSameEvents() { // e.g. after a reboot
        val s = fasting(T)
        assertEquals(nextEvents(s, T + H, zone), nextEvents(s, T + H, zone))
    }

    @Test fun electrolytesEvery12hAfterADay() {
        val s = fasting(T, goal = 1200)
        assertEquals(T + 24 * H, nextEvents(s, T + 20 * H, zone).single { it.kind == EventKind.ELECTROLYTES }.at)
        assertEquals(T + 36 * H, nextEvents(s, T + 25 * H, zone).single { it.kind == EventKind.ELECTROLYTES }.at)
    }

    @Test fun silentRefreshAtStagesEvenWithNotificationsOff() {
        val off = Notif(false, false, false, false, false, false, false, weekly = false)
        val ev = nextEvents(fasting(T, notif = off), T, zone)
        assertEquals(T + 4 * H, ev.first { it.kind == EventKind.REFRESH }.at)
        assertTrue(ev.none { it.kind != EventKind.REFRESH })
    }

    @Test fun silentRefreshWhenWindowEnds() {
        val s = AppState(profile = profile, goalMin = 960, fasts = listOf(Fast(1, T - 16 * H, T, 960)), meals = listOf(Meal(1, T, 2)), settings = Settings(notif = Notif(windowClosing = false)))
        assertTrue(nextEvents(s, T, zone).any { it.kind == EventKind.REFRESH && it.at == T + 8 * H })
    }

    @Test fun startReminderRightOnClockChangeDay() {
        // Lisbon leaves summer time on 2026-10-25: the day has 25 hours.
        val s = AppState(profile = profile)
        assertEquals(at(25, 20, month = 10), nextEvents(s, at(25, 19, month = 10), zone).single { it.kind == EventKind.START_REMINDER }.at)
    }

    @Test fun awakeHoursNeedTwoHours() {
        assertTrue(validAwake(480, 1320))
        assertTrue(!validAwake(1320, 480))
        assertTrue(!validAwake(480, 540))
    }

    @Test fun restTimerAlarmOnlyWhileWorkingOut() {
        val s = AppState(workouts = listOf(Workout(1, T, null, Activity.WEIGHTS)), restUntil = T + 90_000)
        assertEquals(T + 90_000, nextEvents(s, T, zone).single { it.kind == EventKind.REST }.at)
        assertTrue(nextEvents(s.copy(workouts = emptyList()), T, zone).none { it.kind == EventKind.REST })
        assertTrue(nextEvents(s, T + 100_000, zone).none { it.kind == EventKind.REST })
    }

    @Test fun modulesOffMeansNoTheirReminders() {
        val all = Settings(notif = Settings().notif.copy(water = true, weigh = true))
        val on = AppState(profile = profile, settings = all)
        assertTrue(nextEvents(on, at(3, 9), zone).any { it.kind == EventKind.WATER })
        assertTrue(nextEvents(on, at(3, 9), zone).any { it.kind == EventKind.WEIGH })
        val off = on.copy(settings = all.copy(modulesOff = setOf("WATER", "BODY")))
        assertTrue(nextEvents(off, at(3, 9), zone).none { it.kind == EventKind.WATER || it.kind == EventKind.WEIGH })
        assertTrue(cavyLook(on, at(3, 15), zone).thirsty); assertFalse(cavyLook(off, at(3, 15), zone).thirsty)
        assertEquals(listOf(Tab.HOME, Tab.PROGRESS, Tab.FOOD, Tab.ME), visibleTabs(on.copy(settings = all.copy(modulesOff = setOf("EXERCISE", "HABITS")))))
        assertEquals(Tab.entries.toList(), visibleTabs(on.copy(settings = all.copy(modulesOff = setOf("EXERCISE")))))
        assertEquals(listOf(Tab.HOME, Tab.PROGRESS, Tab.HABITS, Tab.ME), visibleTabs(on.copy(settings = all.copy(modulesOff = setOf("FOOD")))))
        assertEquals(listOf("timeline", "tip"), visibleCards(off.copy(settings = off.settings.copy(modulesOff = off.settings.modulesOff + "SHOPPING" + "TASKS" + "NOTES" + "HABITS" + "COACH" + "MEALS" + "SLEEP" + "EXERCISE" + "MEDICINE" + "FOOD")), "home", HOME_CARDS))
    }
}
