package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class WardrobeTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val D = 24 * H

    @Test fun coinsBadgesAndShopping() {
        // Two 16 h fasts on following days (streak), one short fast, a workout, 3 water days at 2 L, one weigh-in.
        val fasts = listOf(Fast(1, T - 2 * D - 16 * H, T - 2 * D, 16 * 60), Fast(2, T - D - 16 * H, T - D, 16 * 60), Fast(3, T - 10 * H, T - 5 * H, 16 * 60))
        val drinks = (0..2).map { Drink(it.toLong(), T - it * D, 2000) }
        var s = AppState(fasts = fasts, drinks = drinks, weights = listOf(Weight(T, 80.0)),
            workouts = listOf(Workout(9, T - 3 * H, T - 2 * H, Activity.RUN)), settings = Settings(waterTargetMl = 2000))
        assertEquals(10 + 15 + 8 + 9 + 1, coinsEarned(s, zone))
        val st = stats(s, T, zone)
        assertEquals(2, st.goalFasts); assertEquals(2, st.bestStreak); assertEquals(3, st.waterDays); assertEquals(1, st.workouts)
        val earned = earnedBadges(st)
        assertTrue("first_fast" in earned && "first_workout" in earned); assertFalse("streak_3" in earned)
        assertEquals(earned, newBadges(s, earned))
        // The party hat comes with the first fast badge; the beanie (40) is bought, the chef hat (50) is too dear after that.
        val party = ITEMS.first { it.id == "party_hat" }
        assertTrue(unlocked(s, party, earned))
        s = buy(s, ITEMS.first { it.id == "beanie" }, zone); assertEquals(3, coins(s, zone))
        assertEquals(s, buy(s, ITEMS.first { it.id == "chef_hat" }, zone))
        s = wearToggle(s, party); assertEquals("party_hat", s.wear["HAT"])
        s = wearToggle(s, ITEMS.first { it.id == "beanie" }); assertEquals("beanie", s.wear["HAT"])
        s = wearToggle(s, ITEMS.first { it.id == "beanie" }); assertTrue("HAT" !in s.wear)
        assertEquals(ITEMS.size, ITEMS.map { it.id }.toSet().size)
        assertTrue(ITEMS.all { (it.price > 0) != (it.badge != null) && (it.badge == null || BADGES.any { b -> b.id == it.badge }) })
    }

    @Test fun ledgerMatchesCoins() {
        val fasts = listOf(Fast(1, T - 2 * D - 16 * H, T - 2 * D, 16 * 60), Fast(2, T - D - 16 * H, T - D, 16 * 60))
        var s = AppState(fasts = fasts, drinks = listOf(Drink(1, T, 2000)), weights = listOf(Weight(T, 80.0)),
            workouts = listOf(Workout(9, T - 3 * H, T - 2 * H, Activity.RUN), Workout(10, T - 3 * H, T - 3 * H + 5 * M, Activity.WALK)),
            settings = Settings(waterTargetMl = 2000))
        val l = coinLedger(s, zone, T)
        assertEquals(coinsEarned(s, zone), l.sumOf { it.n })
        assertEquals(10 + 15 + 8 + 3 + 1, l.sumOf { it.n }) // the 5-minute walk earns nothing
        s = buy(s, ITEMS.first { it.id == "glasses" }, zone, T)
        assertEquals(T, s.boughtAt["glasses"])
        assertEquals(-30, spendLedger(s).single().n)
    }

    @Test fun newCoinEntries() {
        val f = Fast(1, T - 16 * H, T, 16 * 60)
        val s = AppState(fasts = listOf(f))
        val seen = coinLedger(s, zone, T).map { it.key }.toSet()
        // Editing the fast keeps its key: no new popup.
        val edited = s.copy(fasts = listOf(f.copy(end = T + H)))
        assertTrue(newEntries(coinLedger(edited, zone, T + H), seen).isEmpty())
        val more = edited.copy(workouts = listOf(Workout(5, T, T + H, Activity.RUN)))
        assertEquals(listOf("workout@5"), newEntries(coinLedger(more, zone, T + H), seen).map { it.key })
    }

    @Test fun badgesOfTheSameChallengeStayTogether() {
        val ids = badgeOrder(BADGES).map { it.id }
        assertEquals(BADGES.size, ids.size)
        val hours = ids.indexOf("hours_100")
        assertEquals(listOf("hours_100", "hours_500", "hours_1000"), ids.subList(hours, hours + 3))
        val fasts = ids.indexOf("first_fast")
        assertEquals(listOf("first_fast", "fasts_10", "fasts_50", "fasts_100", "fasts_250"), ids.subList(fasts, fasts + 5))
        assertEquals(ids.indexOf("first_workout") + 1, ids.indexOf("workouts_10"))
    }
}
