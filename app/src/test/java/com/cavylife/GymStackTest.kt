package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** 1.62: machine weight stacks, per-exercise start weights, optional medicines, SETUP preview, smooth runner. */
class GymStackTest {
    private fun ex(name: String, eq: String, mech: String? = "compound") =
        Ex(name, name, "push", "beginner", mech, eq, listOf("chest"), emptyList(), listOf("Do it."), "strength", emptyList())
    private fun lb(kg: Double) = Math.round(kg * LB).toInt()

    @Test fun stacksGoByTensToAHundredThenFifteens() {
        assertEquals(listOf(10.0, 20.0, 30.0), stackLevelsLb(10).take(3))
        assertEquals(listOf(90.0, 100.0, 115.0, 130.0), stackLevelsLb(10).subList(8, 12))
        assertEquals(listOf(15.0, 30.0, 45.0), stackLevelsLb(15).take(3))
        assertEquals(100, lb(stackMove(44.0, 10)))      // 97 lb snaps to the 100 lb pin
        assertEquals(115, lb(stackMove(100 / LB, 10, 1))) // one pin up from 100 is 115
        assertEquals(90, lb(stackMove(100 / LB, 10, -1)))
        assertEquals(45, lb(stackMove(30 / LB, 15, 1)))
        assertEquals(10, lb(stackMove(0.0, 10, -3)))      // never under the lightest pin
        assertEquals("10" to "100", stackLabel(100 / LB, 10))
    }

    @Test fun suggestionsLandOnRealPins() {
        val last = List(3) { SetLog(12, 80 / LB) } // top of 8–12 at 80 lb: next pin
        assertEquals(90, lb(suggestion(last, 8, 12, stack = 10).kg))
        assertEquals(90, lb(suggestion(last, 8, 12, stack = 15).kg)) // 80 is not a 15 pin: nearest (75) + 1 = 90
        val heavy = List(3) { SetLog(5, 130 / LB) } // fell short: lighter, at least one pin
        assertEquals(115, lb(suggestion(heavy, 8, 12, stack = 10).kg))
        assertTrue(suggestion(last, 8, 12).kg % 2.5 == 0.0) // no stack: the usual 2.5 kg grain
    }

    @Test fun changingTheMachineMovesTheRunningExercise() {
        val sets = listOf(SetLog(10, 100 / LB, done = true), SetLog(10, 100 / LB), SetLog(10, 0.0))
        val s = AppState(workouts = listOf(Workout(1, 1, null, Activity.WEIGHTS, steps = listOf(Step("a", sets, pSets = sets), Step("b", sets)))))
        val r = restack(s, "a", 15)
        assertEquals(15, r.settings.exStack["a"])
        assertEquals(listOf(100, 105, 0), r.workouts[0].steps[0].sets.map { lb(it.kg) }) // done and empty sets stay
        assertEquals(listOf(100, 105, 0), r.workouts[0].steps[0].pSets.map { lb(it.kg) })
        assertEquals(sets, r.workouts[0].steps[1].sets) // another exercise
        assertEquals(48.0, restack(r, "a", 0).workouts[0].steps[0].sets[1].kg, 0.0) // free: whole kilos
    }

    @Test fun weightsShowNoHalves() {
        assertEquals("45", wNum(100 / LB)); assertEquals("63", wNum(62.5))
        assertEquals(100 / LB, typedKg(45.0, 10), 0.0) // typing what is shown keeps the pin, so it still equals the record
        assertEquals(46.0, typedKg(46.0, 10), 0.0)
        assertEquals(listOf(1, 1, 2, 5), listOf(0.5, 1.25, 2.5, 5.0).map(::wholeStep))
        assertEquals(65.0, nudge(62.5, 1), 0.0); assertEquals(0.0, nudge(1.0, -1), 0.0)
        val rec = SetLog(12, 100 / LB)
        assertTrue(better(beat(rec, false), rec)); assertEquals(13, beat(rec, false).reps); assertEquals(180, beat(SetLog(120), true).reps)
    }

    @Test fun firstTimeEasyMovesTwoPins() {
        val sets = List(3) { SetLog(10, 50 / LB) }
        assertEquals(70, lb(easyBump(sets, 0, 2.5, stack = 10, n = 2)[1].kg))
        assertEquals(30, lb(hardDrop(sets, 0, 2.5, stack = 10, n = 2)[2].kg))
        assertEquals(55.0, easyBump(List(2) { SetLog(10, 50.0) }, 0, 2.5, n = 2)[1].kg, 0.01)
    }

    @Test fun machinesStartAtDifferentWeights() {
        val kgs = listOf("Leg Press", "Leg Extensions", "Lat Pulldown", "Pec Deck Fly", "Triceps Pushdown", "Machine Lateral Raise")
            .map { startKg(ex(it, "machine"), 80.0, Experience.SOME, Goal.MUSCLE) }
        assertEquals(kgs.size, kgs.distinct().size)
        assertTrue(kgs[0] > kgs[2] && kgs[2] > kgs.last())
        val remembered = stepFor(ex("Chest Press", "machine"), Goal.MUSCLE, Experience.SOME, emptyList(), bodyKg = 80.0, remembered = mapOf("Chest Press" to 42.5), stack = 10)
        assertEquals(90, lb(remembered.sets.first().kg)) // a typed 42.5 kg lands on the 90 lb pin
        val pinned = startKg(ex("Lat Pulldown", "cable"), 80.0, Experience.SOME, Goal.MUSCLE, stack = 10)
        assertTrue(stackLevelsLb(10).any { Math.abs(it - pinned * LB) < 0.01 })
    }

    @Test fun stackDefaultsAndChoice() {
        val st = Settings()
        assertEquals(10, stackOf(ex("Chest Press", "machine"), st))
        assertEquals(0, stackOf(ex("Lever Chest Press", "machine"), st)) // plate-loaded
        assertEquals(0, stackOf(ex("Bench", "barbell"), st))
        assertEquals(15, stackOf(ex("Chest Press", "machine"), st.copy(exStack = mapOf("Chest Press" to 15))))
        val back = parseState(AppState(settings = st.copy(exStack = mapOf("a" to 15, "b" to 0))).toJson())
        assertEquals(mapOf("a" to 15, "b" to 0), back.settings.exStack)
    }

    @Test fun optionalMedicineNeverCountsAsMissed() {
        val zone = ZoneId.of("Europe/Lisbon")
        val day = LocalDate.of(2026, 12, 3)
        fun at(d: LocalDate, h: Int) = d.atTime(h, 0).atZone(zone).toInstant().toEpochMilli()
        val must = Med(1, "Pill", times = listOf(9 * 60), since = at(day.minusDays(10), 0))
        val supp = Med(2, "Vit D", times = listOf(9 * 60), since = at(day.minusDays(10), 0), optional = true)
        var s = AppState(meds = listOf(must, supp))
        for (k in 1..3) s = takeDose(s, 1, at(day.minusDays(k.toLong()), 9), at(day.minusDays(k.toLong()), 9))
        assertEquals(3, medStreak(s, at(day, 8), zone)) // the supplement never taken: streak still 3
        assertEquals(true, parseState(s.toJson()).meds.last().optional)
        assertEquals(4, needs(s, at(day.minusDays(1), 12), zone).meds) // pet: only the mandatory one counts
        val box = weekPills(AppState(meds = listOf(supp)), at(day, 12), zone).second.single()
        assertTrue(Pill.MISSED !in box && Pill.SKIPPED !in box) // never red for a supplement
    }

    @Test fun setupPreviewsTheCursorAndKeepsTheSavedLook() {
        val t = TamaSet(shell = "pink", lcd = "green")
        assertEquals(t, tamaPreview(t, "home", "shell" to 2))
        val k = TAMA_SHELLS.keys.toList()[2]
        assertEquals(t.copy(shell = k), tamaPreview(t, "setup", "shell" to 2))
        assertEquals(t.copy(px = 4), tamaPreview(t, "setup", "px" to 2))
        assertEquals(t, tamaPreview(t, "setup", "slots" to 1)) // not a look menu
    }

    @Test fun runnerMovesTheSameWhateverTheFrameRate() {
        val a = RunnerGame(Random(1)); val b = RunnerGame(Random(1))
        a.size(107, 78); b.size(107, 78)
        repeat(40) { a.advance(1f) }        // 30 ms ticks
        repeat(80) { b.advance(0.5f) }      // 60 Hz frames
        assertNotEquals(0, a.obs.size)
        assertEquals(a.obs.size, b.obs.size)
        for ((p, q) in a.obs.zip(b.obs)) assertEquals(p.x, q.x, 0.5f) // same place, within half a pixel
        assertEquals(a.score.toDouble(), b.score.toDouble(), 1.0)
    }

}
