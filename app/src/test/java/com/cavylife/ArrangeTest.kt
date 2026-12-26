package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Test

class ArrangeTest {
    @Test fun halfCardsBelongToTheirScreen() {
        val screens = mapOf("home" to HOME_CARDS, "fasts" to FASTS_CARDS, "body" to BODY_CARDS, "workouts" to WORKOUT_CARDS, "move" to MOVE_CARDS, "records" to RECORD_CARDS, "insights" to INSIGHT_CARDS, "habits" to HABIT_CARDS)
        assertEquals(emptyList<String>(), HALF_OK.flatMap { (sc, ids) -> ids.filter { it !in screens.getValue(sc) } })
        assertEquals(emptySet<String>(), WORKOUT_HALVES - HALF_OK.getValue("workouts"))
    }
    @Test fun everyArrangeableCardHasAName() {
        assertEquals(emptyList<String>(), ALL_CARD_LISTS.flatten().filter { it !in CARD_NAMES })
    }

    @Test fun slotsKeepOrderSizeAndOldLayouts() {
        val d = listOf("a", "b", "c", "d")
        // Old format (no sizes) still works; a card added later goes to its default place.
        assertEquals(listOf(CardSlot("b"), CardSlot("a", on = false), CardSlot("c"), CardSlot("d")), slots(listOf("b", "-a", "c"), d))
        val mine = listOf(CardSlot("c", size = CardSize.HALF), CardSlot("a", on = false, size = CardSize.COMPACT), CardSlot("b"), CardSlot("d", size = CardSize.HALF))
        assertEquals(listOf("c@h", "-a@c", "b", "d@h"), saveSlots(mine))
        assertEquals(mine, slots(saveSlots(mine), d))
        assertEquals(listOf(CardSlot("a"), CardSlot("b"), CardSlot("c"), CardSlot("d")), slots(listOf("zzz@h"), d)) // unknown dropped
    }
}
