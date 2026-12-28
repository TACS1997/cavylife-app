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
