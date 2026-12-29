package com.cavylife

import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * Lag check: a year of heavy use (daily fasts, weights, 8 drinks, 2 meals, 5 workouts a week, nights, 120 days of heart
 * rate, scale weigh-ins) and how long each calculation the screens repeat takes. Many screens redraw every second, so
 * anything that runs there must stay well under a few ms. Prints the times; fails above 40 ms (a clear slowdown).
 */
class PerfTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val H = 3_600_000L; private val D = 24 * H
    private val today = LocalDate.of(2026, 12, 18)
    private val now = today.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    private val profile = Profile(Goal.LOSE_WEIGHT, emptySet(), 175, 70.0, Experience.SOME, 20 * 60, "Bolota", Fur.GINGER)

    fun big(): AppState {
        val days = 365
        val fasts = (1..days).map { d -> val st = now - d * D - 4 * H; Fast(d.toLong(), st, st + 16 * H + (d % 5) * H, 16 * 60, 3, 3, 3) } + Fast(9999, now - 10 * H, null, 16 * 60)
        val weights = (0 until days).map { Weight(now - it * D - 3 * H, 100.0 - it * 0.02) }
        val drinks = (0 until days).flatMap { d -> (0 until 8).map { k -> Drink(d * 100L + k, now - d * D - k * H, 250) } }
        val meals = (0 until days).flatMap { d -> (0 until 2).map { k -> Meal(d * 10L + k, now - d * D - 2 * H - k * 3 * H) } }
        val sets = List(4) { SetLog(10, 60.0, true) }
        val workouts = (0 until days).filter { it % 7 < 5 }.map { d -> Workout(d.toLong(), now - d * D - 6 * H, now - d * D - 5 * H, Activity.WEIGHTS, steps = List(6) { Step("ex$it", sets) }) }
        val sleeps = (0 until days).map { d -> val e = today.minusDays(d.toLong()).atTime(7, 0).atZone(zone).toInstant().toEpochMilli(); Sleep(e - 7 * H, e, 90, 90, 220, 20) }
        val heart = (0L until 120L).associate { d -> today.minusDays(d).toString() to HeartDay(List(48) { 60 + it % 30 }, 58 + (d % 4).toInt(), 45.0 + d % 7) }
        val comps = (0 until 100).map { BodyComp(now - it * 3 * D - 3 * H, mapOf("fat" to 25.0 - it * 0.02, "lean" to 75.0)) }
        val steps = (0L until days).associate { today.minusDays(it).toString() to 8000 }
        return AppState(profile = profile, fasts = fasts, weights = weights, drinks = drinks, meals = meals, workouts = workouts, sleeps = sleeps,
            heart = heart, comps = comps, stepCounts = steps, food = FoodState(FoodProfile(1990, Sex.MALE)))
    }

    private fun time(name: String, f: () -> Any?): Double {
        repeat(3) { f() } // warm up
        // The fastest of 20 runs: a busy computer (a release builds next to the tests; it failed three) only makes runs slower, slow code is slow in all of them.
        val ms = List(20) { val t0 = System.nanoTime(); f(); (System.nanoTime() - t0) / 1e6 }.min()
        println("PERF %-22s %7.2f ms".format(name, ms))
        return ms
    }

    @Test fun everyRepeatedCalculationIsFast() {
        val s = big()
        val ledger = coinLedger(s, zone, now)
        val t = mapOf(
            "cavyLook" to time("cavyLook") { cavyLook(s, now, zone) },
            "stats" to time("stats") { stats(s, now, zone) },
            "coinLedger" to time("coinLedger") { coinLedger(s, zone, now) },
            "streak" to time("streak") { streak(s, now, zone) },
            "nextEvents" to time("nextEvents") { nextEvents(s, now, zone) },
            "foodTargets" to time("foodTargets") { foodTargets(s, now, zone) },
            "forecast" to time("forecast") { forecast(s, now) },
            "timelineDay" to time("timelineDay") { timelineDay(s, today, zone, now, ledger) },
            "dialParts" to time("dialParts") { dialParts(s, now, zone) },
            "readiness" to time("readiness") { readiness(s, now, zone) },
            "weekReport" to time("weekReport") { weekReport(s, now, zone) },
            "dayStress" to time("dayStress") { dayStress(s, today, zone) },
            "fatLean" to time("fatLean") { fatLean(s) },
            "compNow+metKg" to time("compNow+metKg") { metKg(s, now) },
            "shapeOf" to time("shapeOf") { shapeOf(s, null) },
            "exerciseTip" to time("exerciseTip") { exerciseTip(s, now, zone) },
            "needs(tama)" to time("needs(tama)") { needs(s, now, zone) },
            "mealTips" to time("mealTips") { mealTips(s, now, zone) },
            "coachStatus" to time("coachStatus") { coachStatus(s, now) },
            "json save" to time("json save") { s.toJson() },
        )
        val slow = t.filter { it.value > 40 }
        check(slow.isEmpty()) { "slow: $slow" }
    }

    /** The same year as a backup file, to load into the emulator for a lag check (app/build/perf-backup.json). */
    @Test fun writeBigBackup() { java.io.File("build/perf-backup.json").writeText(big().toJson()) }
}
