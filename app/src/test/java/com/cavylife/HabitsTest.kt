package com.cavylife

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset

class HabitsTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 23) // a Wednesday
    private fun at(d: LocalDate, h: Int = 12) = d.atTime(h, 0).toInstant(zone).toEpochMilli()
    private val h = Habit(1, "Ler", "📖", from = today.minusDays(60))
    private fun st(vararg l: Habit) = HabitState(list = l.toList())
    private fun HabitState.did(x: Habit, back: Long, n: Int = 1, skip: Boolean = false) = today.minusDays(back).let { setMark(this, x, it, n, at(it), skip) }

    @Test fun streakIgnoresTodayAndDaysOff() {
        var s = st(h); for (i in 1L..5L) s = s.did(h, i)
        assertEquals(5 to 5, streaks(s, h, today))
        assertEquals(6 to 6, streaks(s.did(h, 0), h, today))
        s = s.did(h, 3, 0, skip = true); assertEquals(4 to 4, streaks(s, h, today))
        assertEquals(2, streaks(s.did(h, 3, 0), h, today).first) // taken off: a missed day again
        val weekdays = h.copy(days = (1..5).toSet()); var w = st(weekdays); for (i in listOf(1L, 2L, 5L, 6L)) w = w.did(weekdays, i) // Tue, Mon, Fri, Thu
        assertEquals(4, streaks(w, weekdays, today).first)
    }

    @Test fun strengthGrowsSlowlyAndOneMissHardlyHurts() {
        var s = st(h); for (i in 1L..60L) s = s.did(h, i)
        val full = strength(s, h, today); assertTrue("$full", full > 0.94)
        val miss = strength(s.did(h, 1, 0), h, today); assertTrue(miss < full && miss > full - 0.08)
        val off = strength(s.did(h, 1, 0, skip = true), h, today); assertTrue(off > full - 0.01)
        assertEquals(0.0, strength(st(h), h, today), 0.0)
        val n = h.copy(goal = 10); var half = st(n); for (i in 1L..60L) half = half.did(n, i, 5)
        assertEquals(0.48, strength(half, n, today), 0.03); assertTrue(half.marks.none { it.done })
    }

    @Test fun timesAWeek() {
        val x = h.copy(perWeek = 3, from = today.minusDays(16)) // three whole weeks
        var s = st(x); for (i in listOf(4L, 6L, 8L, 11L, 12L, 14L)) s = s.did(x, i)
        assertEquals(2 to 2, streaks(s, x, today)); assertEquals(0, weekCount(s, x, today))
        s = s.did(x, 0).did(x, 1).did(x, 2); assertEquals(3, streaks(s, x, today).first); assertEquals(3, weekCount(s, x, today))
        assertTrue(s.full.isEmpty()) // no bonus from these alone
    }

    @Test fun carrotsAndXpAreCapped() {
        val l = (1L..7L).map { Habit(it, "$it", "x", from = today) }
        var s = st(*l.toTypedArray()); for (x in l.take(6)) s = s.did(x, 0)
        fun coins(k: HabitState) = coinLedger(AppState(habits = k), zone, at(today)).sumOf { it.n }
        assertEquals(5, coins(s)); assertEquals(5, xp(AppState(habits = s), zone))
        s = s.did(l[6], 0, 0, skip = true); assertEquals(8, coins(s)) // the last one is a day off: all done
        s = s.did(l[0], 0, 0); assertEquals(5, coins(s)); assertTrue(s.full.isEmpty())
        assertEquals(5, coins(s.copy(list = emptyList()))) // deleting habits takes nothing back
        val ledger = coinLedger(AppState(habits = s), zone, at(today)); assertEquals(ledger.size, ledger.map { it.key }.toSet().size)
    }

    @Test fun quitting() {
        val now = at(today)
        val q = Quit(1, "Tabaco", "🚬", at(today.minusDays(10)), usual = 10, price = 0.25)
        assertEquals(10, daysFree(q, now, zone)); assertEquals(25.0, moneySaved(q, now), 0.01)
        val slip = q.copy(uses = listOf(at(today.minusDays(3)))); assertEquals(3, daysFree(slip, now, zone)); assertEquals(7, bestFree(slip, now, zone)); assertEquals(24.75, moneySaved(slip, now), 0.01)
        val cut = q.copy(limit = 2, uses = List(3) { at(today.minusDays(4)) } + at(today)); assertEquals(3, daysFree(cut, now, zone)); assertEquals(6, bestFree(cut, now, zone))
        assertEquals(0, daysFree(cut.copy(uses = List(3) { now }), now, zone))
        assertEquals(0.0, moneySaved(q.copy(uses = List(500) { now }), now), 0.0)
    }

    @Test fun timerLogsOnceAndBreaksDoNot() {
        val s = HabitState(timer = CalmTimer("focus", 1000, 25))
        assertEquals(s, endTimer(s, 999)); val e = endTimer(s, 1000); assertNull(e.timer); assertEquals(25, e.calm.single().min); assertEquals(e, endTimer(e, 2000))
        assertTrue(endTimer(s.copy(timer = CalmTimer("break", 1000, 5)), 1000).calm.isEmpty())
    }

    @Test fun remindersOnlyOnItsDaysAndWithTheModule() {
        val x = h.copy(days = setOf(5), remind = 9 * 60) // Fridays
        val s = AppState(habits = st(x))
        val e = nextEvents(s, at(today), zone).single { it.kind == EventKind.HABIT }
        assertEquals(dayAt(today.plusDays(2), 540, zone), e.at); assertEquals(1L, e.med)
        assertTrue(nextEvents(s.copy(settings = Settings(modulesOff = setOf("HABITS"))), at(today), zone).none { it.kind == EventKind.HABIT })
        val t = s.copy(habits = s.habits.copy(timer = CalmTimer("med", at(today) + 5000, 5))); assertTrue(nextEvents(t, at(today), zone).any { it.kind == EventKind.TIMER })
    }

    @Test fun stateSurvivesSaving() {
        val s = st(h.copy(remind = 540, goal = 3, unit = "min", days = setOf(1, 2))).did(h, 0, 3).copy(full = mapOf(today to 5L), quits = listOf(Quit(3, "Café", "☕", 4, 2, 5, 0.8, listOf(6, 7))),
            moods = listOf(MoodLog(8, 4, "sol")), thanks = listOf(Thanks(today, listOf("a", "b"))), calm = listOf(CalmLog(9, "med", 5)), timer = CalmTimer("breath", 99, 3))
        assertEquals(s, parseState(AppState(habits = s).toJson()).habits); assertEquals(HabitState(), parseHabits(null))
    }

    @Test fun ideasAreWellFormedInBothLanguages() {
        val l = listOf("values", "values-pt").map { d ->
            val t = File("src/main/res/$d/strings.xml").readText()
            Regex("<item>(.*?)</item>").findAll(t.substringAfter("name=\"hb_ideas\"").substringBefore("</string-array>")).map { it.groupValues[1] }.toList() }
        assertEquals(l[0].size, l[1].size)
        for (x in l.flatten().filter { !it.startsWith("\\#") }) { val p = x.split("|"); assertEquals(x, 4, p.size); assertTrue(x, p[2].toInt() >= 0) }
    }
}
