package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Test

class LayoutHungerTest {
    @Test fun arrangeKeepsSavedOrderAndAddsNewCards() {
        val defaults = listOf("a", "b", "c", "d")
        assertEquals(defaults.map { it to true }, arrange(null, defaults))
        // Saved: c first, b hidden; d is new since then; x no longer exists.
        assertEquals(listOf("c" to true, "a" to true, "b" to false, "d" to true), arrange(listOf("c", "a", "-b", "x"), defaults))
        assertEquals(listOf("c", "a", "-b", "d"), saveArrange(listOf("c" to true, "a" to true, "b" to false, "d" to true)))
    }

    @Test fun hungerTapsCanBeMovedWithinTheirFastAndDeleted() {
        val s = AppState(fasts = listOf(Fast(1, T, T + 16 * H, 960), Fast(2, T + 20 * H, null, 960)),
            hunger = listOf(HungerTap(T + H, 1), HungerTap(T + 21 * H, 2)))
        val moved = (moveHunger(s, s.hunger[0], T + 2 * H, T + 22 * H) as EditResult.Ok).state
        assertEquals(T + 2 * H, moved.hunger.first { it.fastId == 1L }.at)
        assertEquals(EditResult.Err(EditError.OVERLAPS_PREVIOUS), moveHunger(s, s.hunger[0], T + 17 * H, T + 22 * H)) // outside its fast
        assertEquals(EditResult.Err(EditError.START_IN_FUTURE), moveHunger(s, s.hunger[1], T + 23 * H, T + 22 * H))
        assertEquals(listOf(HungerTap(T + 21 * H, 2)), deleteHunger(s, s.hunger[0]).hunger)
    }

    @Test fun layoutSurvivesJson() {
        val s = AppState(settings = Settings(layout = mapOf("home" to listOf("water", "-tip"))))
        assertEquals(s, parseState(s.toJson()))
    }

    @Test fun aStoppedSwipeFinishesTheWayItWent() {
        assertEquals(2, snapTarget(1, 1.2f, 4)); assertEquals(0, snapTarget(1, 0.7f, 4)) // past 15 %: on to the next page
        assertEquals(1, snapTarget(1, 1.1f, 4)); assertEquals(1, snapTarget(1, 0.9f, 4)) // a small nudge goes back
        assertEquals(3, snapTarget(3, 3.4f, 4))
    }

    @Test fun aNewCardGoesToItsDefaultPlace() {
        assertEquals(listOf("a" to true, "new" to true, "b" to false), arrange(listOf("a", "-b"), listOf("a", "new", "b")))
    }
}
