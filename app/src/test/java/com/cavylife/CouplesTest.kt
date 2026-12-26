package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CouplesTest {
    private val ana = Partner(7, "Ana", Fur.WHITE, Experience.NEW, 56.0)
    private fun base() = AppState(partners = listOf(ana), weights = listOf(Weight(1, 80.0)))
    private val bench = Step("Bench", List(2) { SetLog(8, 60.0) }, restSec = 90)

    @Test fun partnerStartsAtScaledWeightThenTakesTurns() {
        var s = startWorkout(base(), Activity.WEIGHTS, 1000, listOf(bench), partner = 7)
        val w = s.activeWorkout!!
        assertEquals(7L, w.partner)
        assertEquals(42.5, w.steps[0].pSets[0].kg, 0.01) // 60 × 56/80 = 42 → 42.5
        s = tickCouples(s, 0, 0, 2000)
        assertTrue(s.activeWorkout!!.pTurn); assertEquals(0L, s.restUntil) // partner's set is my rest
        assertEquals(0, couplesSet(s.activeWorkout!!.steps[0], true))
        s = tickCouples(s, 0, 0, 3000)
        val after = s.activeWorkout!!
        assertFalse(after.pTurn)
        assertTrue(after.steps[0].sets[0].done && after.steps[0].pSets[0].done)
        assertTrue(s.restUntil > 3000) // rest only after the partner's set
        assertEquals(1, couplesSet(after.steps[0], false))
    }

    @Test fun resultsAndHistory() {
        var s = startWorkout(base(), Activity.WEIGHTS, 1000, listOf(bench), partner = 7)
        for (j in 0..1) { s = tickCouples(s, 0, j, 2000L + j); s = tickCouples(s, 0, j, 3000L + j) }
        s = finishWorkout(s, 5000)
        val w = s.workouts.last()
        val r = couplesResult(s, w)
        assertTrue(r.teamGoal)
        assertEquals(2 * 8 * 60.0, r.meLifted, 0.01)
        assertEquals(1, partnerWorkouts(s, 7).size)
        assertEquals(42.5, partnerKg(s, 7, "Bench", 60.0), 0.01) // now from her own history
        assertEquals(listOf(ana), parsePartners(partnersJson(listOf(ana))))
        assertEquals(w.steps, parseWorkouts(workoutsJson(listOf(w))).single().steps)
    }

    @Test fun pickedPartnerIsUsedOnce() {
        pickPartner(7); assertEquals(7L, takePartner()); assertEquals(null, takePartner())
    }

    @Test fun togetherTicksBothAtOnce() {
        val tread = Step("Treadmill", listOf(SetLog(600)), timed = true)
        var s = startWorkout(base(), Activity.WEIGHTS, 1000, listOf(tread, bench), partner = 7)
        assertTrue(s.activeWorkout!!.steps[0].isTogether())
        assertFalse(s.activeWorkout!!.steps[1].isTogether())
        s = tickCouples(s, 0, 0, 2000)
        val w = s.activeWorkout!!
        assertFalse(w.pTurn)
        assertTrue(w.steps[0].sets[0].done && w.steps[0].pSets[0].done)
        assertEquals(1, w.current)
        s = setTogether(s, 1, true)
        assertTrue(s.activeWorkout!!.steps[1].isTogether())
    }

    @Test fun mainPartnerStats() {
        var s = startWorkout(base(), Activity.WEIGHTS, 1000, listOf(bench), partner = 7)
        for (j in 0..1) { s = tickCouples(s, 0, j, 2000L + j); s = tickCouples(s, 0, j, 3000L + j) }
        s = finishWorkout(s, 600_000)
        val st = partnerStats(s, 7, 700_000, java.time.ZoneId.of("UTC"))
        assertEquals(1, st.workouts); assertEquals(1, st.teamGoals)
        assertEquals(2 * 8 * 60.0 + 2 * 8 * 42.5, st.liftedTogether, 0.01)
        assertEquals(1, partnerTraining(s).size)
    }
}
