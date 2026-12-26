package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

class TamaTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private fun at(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, d, h, m).atZone(zone).toInstant().toEpochMilli()

    @Test fun settingsSavedAndLoaded() {
        val t = TamaSet(on = true, shape = "round", shell = "glitter", lcd = "amber", px = 4, scene = "night", dots = false,
            icons = listOf("sleep", "drink", "meds", "weigh", "train", "stats", "games", "setup"), beeps = false, buzz = false,
            best = mapOf("runner" to 120), carrots = mapOf("2026-12-17" to 3), carrotAt = mapOf("2026-12-17" to 5L))
        val s = AppState().let { it.copy(settings = it.settings.copy(tama = t)) }
        assertEquals(t, parseState(s.toJson()).settings.tama)
        assertEquals(TamaSet(), parseState(AppState().toJson()).settings.tama) // older saves: off, defaults
    }

    @Test fun tenQuickTapsOnly() {
        val taps = Taps()
        assertFalse((0 until 9).any { taps.tap(1000L + it * 300) })
        assertTrue(taps.tap(1000L + 9 * 300))
        val slow = Taps()
        assertFalse((0 until 12).any { slow.tap(it * 500L) }) // 12 taps over 6 s: never 10 within 4 s
    }

    @Test fun needsComeFromWhatYouLogged() {
        val fasting = AppState(fasts = listOf(Fast(1, at(16, 20), null, 16 * 60)))
        val n = needs(fasting, at(17, 7), zone)
        assertEquals(4, n.food) // never hungry while fasting
        assertTrue(n.water >= 3) // no thirst before 09:00
        val dry = needs(fasting, at(17, 18), zone)
        assertEquals(0, dry.water)
        val drank = (1..12).fold(fasting) { s, i -> addDrink(s, 250, at(17, 8 + i % 9)) }
        assertEquals(4, needs(drank, at(17, 18), zone).water)
    }

    @Test fun looksAreGentleAndInOrder() {
        val fine = Needs(4, 4, 4, 4, 4)
        assertEquals(PetLook.OK, petLook(fine, 12, false, false))
        assertEquals(PetLook.HAPPY, petLook(Needs(0, 0, 0, 0, 0), 12, false, true))
        assertEquals(PetLook.SLEEPY, petLook(fine, 23, false, false))
        assertEquals(PetLook.THIRSTY, petLook(fine.copy(water = 1), 12, false, false))
        assertEquals(PetLook.MEDS, petLook(fine.copy(meds = 0), 12, false, false))
        assertEquals(PetLook.SAD, petLook(Needs(2, 2, 2, 1, 2), 12, false, false))
    }

    @Test fun tenGameCarrotsADayAndTheyCount() {
        var s = AppState()
        repeat(10) { s = winGameCarrot(s, at(17, 10), zone)!! }
        assertNull(winGameCarrot(s, at(17, 11), zone))
        assertEquals(10, gameCarrotsToday(s, at(17, 12), zone))
        assertEquals(1, winGameCarrot(s, at(18, 9), zone)!!.let { gameCarrotsToday(it, at(18, 9), zone) }) // a new day
        assertEquals(10, coinLedger(s, zone).filter { it.kind == "games" }.sumOf { it.n })
    }

    @Test fun bestScores() {
        var s = withBest(AppState(), "runner", 50)
        s = withBest(s, "runner", 30)
        assertEquals(50, s.settings.tama.best["runner"])
        assertEquals(60, withBest(s, "runner", 60).settings.tama.best["runner"])
    }

    @Test fun runnerDuckInTheAirDropsFast() {
        val jump = RunnerGame(Random(1)).apply { size(107, 78); reset(); obs.clear(); key('B'); advance(4f) }
        val drop = RunnerGame(Random(1)).apply { size(107, 78); reset(); obs.clear(); key('B'); advance(4f); key('C') }
        repeat(3) { jump.advance(1f); drop.advance(1f) }
        assertTrue(drop.y < jump.y - 5f)
    }

    @Test fun runnerJumpsHayAndDucksBirds() {
        val g = RunnerGame(Random(1)); g.size(107, 78); val ground = g.ground()
        g.obs += RunnerGame.Ob(20f, ground - 6f, "hay")
        assertTrue(g.hit()) // standing in the hay
        g.obs.clear(); g.obs += RunnerGame.Ob(20f, ground - 6f, "hay"); g.y = 12f
        assertFalse(g.hit()) // jumped over it
        g.y = 0f; g.obs.clear(); g.obs += RunnerGame.Ob(20f, ground - 12f, "bird")
        assertTrue(g.hit())
        g.duck = 10f
        assertFalse(g.hit()) // ducked under it
        var won = 0; g.onCarrot = { won++; true }
        g.duck = 0f; g.obs.clear(); g.obs += RunnerGame.Ob(20f, ground - 24f, "carrot"); g.y = 20f
        assertFalse(g.hit()); assertEquals(1, won)
    }

    @Test fun cupsFollowTheTreat() {
        val g = CupsGame(Random(5)); g.size(107, 78)
        var guard = 0
        while (g.phase != "pick" && guard++ < 2000) g.step()
        assertEquals("pick", g.phase)
        val slot = g.pos[g.under] // where the treat ended up after the shuffle
        g.key(listOf('A', 'B', 'C')[slot])
        assertTrue(g.won)
        repeat(30) { g.step() }
        g.key('B')
        assertEquals(2, g.round)
    }

    @Test fun catchEndsAfterThreeJunks() {
        val g = CatchGame(Random(2)); g.size(107, 78)
        repeat(3) { g.items += CatchGame.Item(g.x, g.ground() - 10f, "candy", true, 0f); g.step() }
        assertTrue(g.over)
    }
}
