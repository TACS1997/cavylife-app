package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriousTest {
    @Test fun emojiGoAndSpacesClose() {
        assertEquals("Eat now", calm("🥬 Eat now"))
        assertEquals("2 day streak", calm("🔥 2 day streak"))
        assertEquals("Weigh-in day", calm("Weigh-in day ⚖️"))
        assertEquals("Next set! Bolota is cheering", calm("Next set! Bolota is cheering 💪"))
        assertEquals("16h 15m", calm("16h 15m"))
    }

    @Test fun nothingOfTheCavyIsLeft() {
        val s = AppState().let { it.copy(settings = it.settings.copy(serious = true, restTone = 2, tama = it.settings.tama.copy(on = true))) }
        val normal = s.copy(settings = s.settings.copy(serious = false))
        assertFalse(s.petOn()); assertTrue(normal.petOn())
        assertEquals(0, s.restTone()); assertEquals(2, normal.restTone())
        assertEquals(R.drawable.ic_stat_plain, statIcon(s)); assertEquals(R.drawable.ic_stat, statIcon(normal))
    }

    @Test fun theMonthlyCountIsKept() {
        val s = AppState().let { it.copy(settings = it.settings.copy(countMe = false, counted = "2027-01")) }
        parseState(s.toJson()).settings.let { assertFalse(it.countMe); assertEquals("2027-01", it.counted) }
        assertTrue(parseState("{}").settings.countMe)
    }

    @Test fun onBySwitchOrDuringWorkouts() {
        val s = AppState()
        assertFalse(s.serious())
        assertTrue(s.copy(settings = s.settings.copy(serious = true)).serious())
        val auto = s.copy(settings = s.settings.copy(seriousAuto = true))
        assertFalse(auto.serious())
        // The chosen colours are kept; data from before them, or a colour this version does not know, gives slate.
        val sand = s.copy(settings = s.settings.copy(calm = Calm.SAND)).toJson()
        assertEquals(Calm.SAND, parseState(sand).settings.calm); assertEquals(Calm.SLATE, parseState(sand.replace("\"SAND\"", "\"X\"")).settings.calm)
        assertTrue(auto.copy(workouts = listOf(Workout(1, 1, null, Activity.WEIGHTS))).serious())
    }
}
