package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Two phones: the host and the joining phone stay in step through the wire (always the host's side). */
class CouplesLinkTest {
    private val T = 1_700_000_000_000L
    private val step = Step("a", List(2) { SetLog(10, 20.0) }, pSets = List(2) { SetLog(8, 10.0) })
    private val hostW = Workout(5, T, null, Activity.WEIGHTS, steps = listOf(step), partner = 1)
    private fun host(w: Workout = hostW) = AppState(workouts = listOf(w), partners = listOf(Partner(1, "Guest")))
    private fun send(from: AppState) = wireSide(from.activeWorkout!!)

    @Test fun guestStartsFromTheWireOnItsOwnSide() {
        val g = applyLinked(AppState(), send(host()), 0, guest = true, partner = 2).activeWorkout!!
        assertTrue(g.pFirst)
        assertEquals(8, g.steps[0].sets[0].reps) // the guest's own sets are "mine" there
        assertEquals(20.0, g.steps[0].pSets[0].kg, 0.0)
        assertTrue(g.pTurn) // the host goes first: the partner's set is on screen
        assertEquals(2L, g.partner)
    }

    @Test fun turnsStayInStepAcrossPhones() {
        var h = host()
        var g = applyLinked(AppState(), send(h), 0, guest = true, partner = 2)
        // Host does set 1: the guest's turn on both phones.
        h = tickCouples(h, 0, 0, T)
        assertTrue(h.activeWorkout!!.pTurn)
        g = applyLinked(g, send(h), h.restUntil, guest = true, partner = 2)
        val gw = g.activeWorkout!!
        assertFalse(gw.pTurn)
        assertEquals(0, couplesSet(gw.steps[0], gw.pTurn, gw.pFirst))
        // Guest does their set 1 on their phone: rest, then the host's set 2.
        g = tickCouples(g, 0, 0, T + 1000)
        assertTrue(g.activeWorkout!!.steps[0].sets[0].done)
        assertTrue(g.activeWorkout!!.pTurn)
        assertTrue(g.restUntil > T)
        h = applyLinked(h, send(g), g.restUntil, guest = false, partner = 1)
        val hw = h.activeWorkout!!
        assertFalse(hw.pTurn)
        assertTrue(hw.steps[0].pSets[0].done)
        assertEquals(1, couplesSet(hw.steps[0], hw.pTurn, hw.pFirst))
        assertEquals(g.restUntil, h.restUntil)
    }

    @Test fun togetherTicksBothOnTheGuestPhone() {
        var g = applyLinked(AppState(), send(host(hostW.copy(steps = listOf(step.copy(together = true))))), 0, guest = true, partner = 2)
        assertFalse(g.activeWorkout!!.pTurn)
        g = tickCouples(g, 0, 0, T)
        val st = g.activeWorkout!!.steps[0]
        assertTrue(st.sets[0].done && st.pSets[0].done)
    }

    @Test fun joiningPartWayStartsAtTheNextSet() {
        val mine = listOf(SetLog(8, 60.0, true), SetLog(8, 60.0), SetLog(8, 60.0))
        val w = Workout(1, T, null, Activity.WEIGHTS, steps = listOf(Step("done", List(2) { SetLog(10, 40.0, true) }), Step("now", mine, restSec = 60)), current = 1)
        var s = joinPartner(AppState(workouts = listOf(w), partners = listOf(Partner(2, "Ana"))), 2)
        fun a() = s.activeWorkout!!
        assertEquals(1, couplesSet(a().steps[1], a().pTurn))
        // The other phone joins now, and shows the same set as the host's turn.
        val g = applyLinked(AppState(), send(s), 0, guest = true, partner = 1, now = T + 900_000).activeWorkout!!
        assertEquals(T + 900_000, g.start); assertTrue(g.pTurn); assertEquals(1, couplesSet(g.steps[1], g.pTurn, g.pFirst))
        // My set 2, their set 2, then my set 3.
        s = tickCouples(s, 1, 1, T); assertTrue(a().pTurn); assertEquals(1, couplesSet(a().steps[1], true))
        s = tickCouples(s, 1, 1, T); assertFalse(a().pTurn); assertEquals(2, couplesSet(a().steps[1], false))
        // Back: their set 2, my set 2, then my set 1 alone (they were not there for it).
        val b = couplesBack(couplesBack(couplesBack(s)!!)!!)!!.activeWorkout!!
        assertFalse(b.pTurn); assertFalse(b.steps[1].sets[0].done)
        // What they were not there for is not in the finished workout.
        val end = finishWorkout(s, T + 1_000_000).workouts.single()
        assertEquals(listOf(0, 1), end.steps.map { it.pSets.size }); assertEquals(listOf(2, 2), end.steps.map { it.sets.size })
        assertEquals(s, joinPartner(s, 3)) // someone is already in
    }

    @Test fun mirrorTwiceIsTheSame() {
        val w = hostW.copy(pTurn = true)
        assertEquals(w, w.mirrored().mirrored())
    }

    @Test fun rejoinKeepsSetsDoneOnEitherPhone() {
        val h = hostW.copy(steps = listOf(step.copy(sets = listOf(SetLog(10, 20.0, done = true), SetLog(9, 20.0)))))
        // Offline, the guest did their set 1 with 12 reps and typed the host's set 2 as 11 (not done).
        val g = hostW.copy(steps = listOf(step.copy(sets = listOf(SetLog(10, 20.0), SetLog(11, 20.0)), pSets = listOf(SetLog(12, 10.0, done = true), SetLog(8, 10.0)))))
        val m = mergeRejoin(h, g).steps[0]
        assertTrue(m.sets[0].done)
        assertEquals(9, m.sets[1].reps) // the host's own phone has the host's numbers
        assertEquals(12, m.pSets[0].reps)
        assertTrue(m.pSets[0].done)
        // A different plan: the host's wins.
        assertEquals(h, mergeRejoin(h, g.copy(steps = emptyList())))
    }

    @Test fun partnerUpdatedByPhoneId() {
        val (s1, id) = upsertPartner(AppState(), Partner(0, "Ana", Fur.WHITE, kg = 60.0, uid = "x"), T)
        val (s2, id2) = upsertPartner(s1, Partner(0, "Ana B", Fur.GINGER, uid = "x"), T + 1)
        assertEquals(id, id2)
        assertEquals(1, s2.partners.size)
        assertEquals("Ana B", s2.partners[0].name)
        assertEquals(60.0, s2.partners[0].kg!!, 0.0) // no weight sent: keep the old one
    }

    @Test fun backUndoesOnePersonAtATime() {
        var h = host(hostW.copy(steps = listOf(step, step), current = 1))
        h = tickCouples(h, 1, 0, T)             // me: set 1 done, partner's turn
        h = tickCouples(h, 1, 0, T + 1000)      // partner: set 1 done, my turn on set 2
        h = couplesBack(h)!!                    // back: the partner's set 1 again
        assertTrue(h.activeWorkout!!.pTurn); assertFalse(h.activeWorkout!!.steps[1].pSets[0].done); assertTrue(h.activeWorkout!!.steps[1].sets[0].done)
        h = couplesBack(h)!!                    // back: my set 1 again
        assertFalse(h.activeWorkout!!.pTurn); assertFalse(h.activeWorkout!!.steps[1].sets[0].done)
        h = couplesBack(h)!!                    // back: the exercise before
        assertEquals(0, h.activeWorkout!!.current)
        assertEquals(null, couplesBack(h))      // nothing more here: the screen leaves
    }

    @Test fun treadmillSpeedByLevelAndBuild() {
        assertEquals(5.0, treadmillSpeed(Cardio.WALK, Experience.SOME, 170, 65.0), 0.0)
        assertEquals(10.5, treadmillSpeed(Cardio.RUN, Experience.EXPERIENCED, 170, 70.0), 0.0)
        assertEquals(6.5, treadmillSpeed(Cardio.JOG, Experience.NEW, 170, 70.0), 0.0)
        assertEquals(8.0, treadmillSpeed(Cardio.JOG, Experience.SOME, 185, 75.0), 0.0) // taller: longer stride
        assertEquals(6.0, treadmillSpeed(Cardio.JOG, Experience.SOME, 170, 110.0), 0.0) // heavy build: gentler (floor 6)
        assertEquals(Cardio.JOG, treadmillPace("Jogging, Treadmill")); assertEquals(null, treadmillPace("Barbell Squat"))
    }
}
