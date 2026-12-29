package com.cavylife

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.IsoFields

/** Someone you train with on this phone: their cavy colour, experience and body weight (for their first weights). */
/** [uid]: their phone's id when they were met with two phones, so a later connect updates the same partner. */
data class Partner(val id: Long, val name: String, val fur: Fur = Fur.GINGER, val experience: Experience = Experience.SOME, val kg: Double? = null, val uid: String? = null)

fun partnersJson(l: List<Partner>) = JSONArray(l.map {
    JSONObject().put("id", it.id).put("name", it.name).put("fur", it.fur.name).put("exp", it.experience.name).put("kg", it.kg ?: JSONObject.NULL).put("uid", it.uid ?: JSONObject.NULL)
})

fun parsePartners(a: JSONArray?): List<Partner> = if (a == null) emptyList() else (0 until a.length()).map { i ->
    val o = a.getJSONObject(i)
    Partner(o.getLong("id"), o.optString("name", ""), runCatching { Fur.valueOf(o.getString("fur")) }.getOrDefault(Fur.GINGER),
        runCatching { Experience.valueOf(o.getString("exp")) }.getOrDefault(Experience.SOME), if (o.isNull("kg")) null else o.optDouble("kg"),
        if (!o.has("uid") || o.isNull("uid")) null else o.getString("uid"))
}

/** The partner's side of a couples workout as a workout of their own (their sets in place of mine). */
fun Workout.asPartner() = copy(steps = steps.map { it.copy(sets = it.pSets, pSets = emptyList()) }, partner = null)

/** The partner's own history: their side of every finished couples workout with them. */
fun partnerWorkouts(s: AppState, id: Long) = s.workouts.filter { it.partner == id && it.end != null }.map { it.asPartner() }

/** The partner's weight for [exId]: their last working weight, else [mine] scaled by body weight (to 2.5 kg). */
fun partnerKg(s: AppState, id: Long, exId: String, mine: Double): Double {
    partnerWorkouts(s, id).sortedByDescending { it.start }
        .firstNotNullOfOrNull { w -> w.steps.firstOrNull { it.exId == exId }?.sets?.lastOrNull { it.done && !it.warm }?.kg }?.let { return it }
    val p = s.partners.firstOrNull { it.id == id }?.kg ?: return mine
    val me = currentKg(s)
    if (me <= 0 || mine <= 0) return mine
    return roundW(mine * p / me)
}

/** Gives every step of a couples workout one partner set per set of mine (new ones start at the partner's weight). */
fun withPartnerSets(s: AppState, w: Workout): Workout {
    val id = w.partner ?: return w
    if (w.steps.all { it.pSets.size == it.sets.size }) return w
    return w.copy(steps = w.steps.map { st ->
        if (st.pSets.size == st.sets.size) st
        else st.copy(pSets = st.sets.mapIndexed { j, x -> st.pSets.getOrNull(j) ?: x.again().copy(kg = if (x.kg > 0) partnerKg(s, id, st.exId, x.kg) else 0.0) })
    })
}

/** A set the partner was not there for (they joined part-way): marked done with nothing in it, and dropped when the workout ends. */
fun SetLog.skipped() = done && reps == 0

/** Partner [id] joins the running workout: what I have done stays mine alone, every set still to do gets one of theirs. */
fun joinPartner(s: AppState, id: Long): AppState = if (s.activeWorkout?.partner != null) s else updateActive(s) { w ->
    withPartnerSets(s, w.copy(partner = id, pTurn = false, steps = w.steps.map { it.copy(pSets = emptyList()) }))
        .let { x -> x.copy(steps = x.steps.map { st -> st.copy(pSets = st.pSets.mapIndexed { j, q -> if (st.sets[j].done) SetLog(0, done = true, warm = q.warm) else q }) }) }
}

/**
 * Done on a couples workout. My set: the partner goes next, no rest (their set is my rest). The partner's set: back to
 * me, then the usual rest and moving on, as if my set had just been ticked. Unticking my set works as before.
 */
fun tickCouples(s: AppState, i: Int, j: Int, now: Long): AppState = onHostSide(s) { tickCouplesHost(it, i, j, now) }

private fun tickCouplesHost(s: AppState, i: Int, j: Int, now: Long): AppState {
    val w = s.activeWorkout ?: return s
    val st = w.steps.getOrNull(i) ?: return s
    // Together (treadmills side by side...): one Done ticks both sets, then the usual rest and moving on. No turns.
    if (st.isTogether() && !w.pTurn) {
        val set = st.sets.getOrNull(j) ?: return s
        if (set.done) return tickSet(s, i, j, now)
        val s1 = updateActive(s) { x -> x.copy(steps = x.steps.mapIndexed { k, o -> if (k != i) o else o.copy(pSets = o.pSets.mapIndexed { m, q -> if (m == j) q.copy(done = true) else q }) }) }
        return tickSet(s1, i, j, now)
    }
    if (!w.pTurn) {
        val set = st.sets.getOrNull(j) ?: return s
        if (set.done || st.pSets.getOrNull(j)?.done != false) return tickSet(s, i, j, now)
        return updateActive(s) { x -> x.copy(pTurn = true, steps = x.steps.mapIndexed { k, o -> if (k != i) o else o.copy(sets = o.sets.mapIndexed { m, q -> if (m == j) q.copy(done = true) else q }) }) }
            .copy(restUntil = 0)
    }
    // Partner's set done; my set j is undone for a moment so tickSet starts the rest and moves on like a normal tick.
    val s1 = updateActive(s) { x -> x.copy(pTurn = false, steps = x.steps.mapIndexed { k, o ->
        if (k != i) o else o.copy(sets = o.sets.mapIndexed { m, q -> if (m == j) q.copy(done = false) else q },
            pSets = o.pSets.mapIndexed { m, q -> if (m == j) q.copy(done = true) else q })
    }) }
    return tickSet(s1, i, j, now)
}

/** Both partners do this exercise at the same time: the user's choice, else cardio and timed exercises. */
fun Step.isTogether() = together ?: timed

/** Flip an exercise between together and taking turns (couples workout running). */
fun setTogether(s: AppState, i: Int, on: Boolean): AppState = onHostSide(s) { x -> setTogetherHost(x, i, on) }
private fun setTogetherHost(s: AppState, i: Int, on: Boolean): AppState = updateActive(s) { w -> w.copy(pTurn = false, steps = w.steps.mapIndexed { k, o -> if (k == i) o.copy(together = on) else o }) }

/** The set on screen in a couples workout: the partner's set after mine was done, else my first undone one. */
fun couplesSet(st: Step, pTurn: Boolean, pFirst: Boolean = false): Int =
    if (pFirst) couplesSet(st.swapped(), if (st.isTogether()) false else !pTurn)
    else if (pTurn) st.sets.indices.firstOrNull { st.sets[it].done && st.pSets.getOrNull(it)?.done == false } ?: 0
    else st.sets.indexOfFirst { !it.done }.takeIf { it >= 0 } ?: st.sets.lastIndex

/** How a couples workout went: totals, team goal, last-set duels, who beat their own last time more, total vs last time. */
data class CouplesResult(
    val meLifted: Double, val partnerLifted: Double, val teamGoal: Boolean,
    val duelMe: Int, val duelPartner: Int, val betterMe: Int, val betterPartner: Int, val lastTotal: Double?,
)

private fun work(w: Workout) = w.steps.filter { it.kind == "main" }.flatMap { st -> st.sets.filter { it.done && !it.warm } }
private fun lifted(w: Workout) = work(w).sumOf { it.kg * it.reps }
private fun score(x: SetLog) = x.kg * 1000 + x.reps

fun couplesResult(s: AppState, w: Workout): CouplesResult {
    val pw = w.asPartner()
    val main = w.steps.filter { it.kind == "main" }
    var duelMe = 0; var duelP = 0
    for (st in main) {
        val a = st.sets.lastOrNull { it.done && !it.warm }; val b = st.pSets.lastOrNull { it.done && !it.warm }
        if (a != null && b != null) { if (a.reps > b.reps) duelMe++ else if (b.reps > a.reps) duelP++ }
    }
    // Beat your own last time: exercises where the best set beats that person's best before this workout.
    fun better(mine: Workout, before: List<Workout>): Int {
        val old = records(before).associateBy { it.exId }
        return mine.steps.filter { it.kind == "main" }.count { st ->
            val best = st.sets.filter { it.done && !it.warm }.maxByOrNull(::score) ?: return@count false
            old[st.exId]?.let { score(best) > score(it.set) } ?: false
        }
    }
    val earlier = s.workouts.filter { it.end != null && it.start < w.start }
    val id = w.partner
    val lastCouple = earlier.filter { it.partner != null && it.partner == id }.maxByOrNull { it.start }
    return CouplesResult(
        meLifted = lifted(w), partnerLifted = lifted(pw),
        teamGoal = w.steps.isNotEmpty() && w.steps.all { st -> st.sets.isNotEmpty() && st.sets.all { it.done } && st.pSets.size == st.sets.size && st.pSets.all { it.done } },
        duelMe = duelMe, duelPartner = duelP,
        betterMe = better(w, earlier), betterPartner = if (id == null) 0 else better(pw, partnerWorkouts(s, id).filter { it.start < w.start }),
        lastTotal = lastCouple?.let { lifted(it) + lifted(it.asPartner()) },
    )
}

/** Weeks in a row (this one or the last, back) with at least one couples workout. */
fun coupleStreak(s: AppState, now: Long, zone: ZoneId): Int {
    fun week(at: Long) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate().let { it.get(IsoFields.WEEK_BASED_YEAR) * 100 + it.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) }
    val weeks = s.workouts.filter { it.end != null && it.partner != null }.map { Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() }.toSet()
    var d = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val have = weeks.map { it.get(IsoFields.WEEK_BASED_YEAR) * 100 + it.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) }.toSet()
    if (week(now) !in have) d = d.minusWeeks(1)
    var n = 0
    while (have.contains(d.get(IsoFields.WEEK_BASED_YEAR) * 100 + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))) { n++; d = d.minusWeeks(1) }
    return n
}

/** A partner picked in "Train together", for the next gym workout started within 10 minutes (plan, routine, maker or free). */
private var pickedPartner: Pair<Long, Long>? = null
fun pickPartner(id: Long?) { pickedPartner = id?.let { it to System.currentTimeMillis() } }
fun takePartner(): Long? = (pickedPartner?.takeIf { System.currentTimeMillis() - it.second < 10 * 60_000L }?.first
    ?: Link.partnerId.takeIf { Link.host && Link.status.value != Link.Status.OFF }).also { pickedPartner = null } // two phones: the connected partner

/** Everything done with one partner: for the Main partner card and its page. Duels: last-set duels won by each. */
data class PartnerStats(
    val workouts: Int, val streakWeeks: Int, val liftedTogether: Double, val duelsMe: Int, val duelsThem: Int,
    val teamGoals: Int, val improvedMe: Int, val improvedThem: Int, val lastAt: Long?, val minutes: Int,
)

fun partnerStats(s: AppState, id: Long, now: Long, zone: ZoneId): PartnerStats {
    val ws = s.workouts.filter { it.end != null && it.partner == id }
    val rs = ws.map { couplesResult(s, it) }
    val only = s.copy(workouts = ws)
    return PartnerStats(
        workouts = ws.size, streakWeeks = coupleStreak(only, now, zone),
        liftedTogether = rs.sumOf { it.meLifted + it.partnerLifted },
        duelsMe = rs.sumOf { it.duelMe }, duelsThem = rs.sumOf { it.duelPartner }, teamGoals = rs.count { it.teamGoal },
        improvedMe = rs.sumOf { it.betterMe }, improvedThem = rs.sumOf { it.betterPartner },
        lastAt = ws.maxOfOrNull { it.start }, minutes = ws.sumOf { ((it.end!! - it.start) / 60_000L).toInt() },
    )
}

/** Every workout done with any partner, newest first. */
fun partnerTraining(s: AppState) = s.workouts.filter { it.end != null && it.partner != null }.sortedByDescending { it.start }

// ---- Two phones ----
// Both phones hold the same workout. On the wire it is always the host's side; the joining phone keeps its own side
// (its sets as "mine") with pFirst, and runs the turn rules on the host's side, so both phones agree on whose turn it is.

/** My sets and the partner's swapped (a partner without sets yet gets mine, not done). */
fun Step.swapped() = copy(sets = pSets.ifEmpty { sets.map { it.copy(done = false) } }, pSets = sets)

/** The workout seen from the other phone. On a together exercise nobody waits; otherwise the other side's turn is the opposite. */
fun Workout.mirrored(): Workout {
    val ss = steps.map { it.swapped() }
    return copy(steps = ss, pTurn = if (ss.getOrNull(current)?.isTogether() == true) false else !pTurn, pFirst = !pFirst)
}

/** Runs [f] on the host's side of the running workout (the joining phone flips there and back). */
private fun onHostSide(s: AppState, f: (AppState) -> AppState): AppState {
    val w = s.activeWorkout ?: return s
    if (!w.pFirst) return f(s)
    fun flip(x: AppState) = x.copy(workouts = x.workouts.map { if (it.id == w.id) it.mirrored() else it })
    return flip(f(flip(s)))
}

/** The running workout as sent to the other phone: the host's side. */
fun wireSide(w: Workout) = if (w.pFirst) w.mirrored() else w

/**
 * Back together after the phones lost each other: the host's plan wins; a set done on either phone stays done,
 * otherwise each person's own phone has their numbers. Both workouts are the host's side.
 */
fun mergeRejoin(host: Workout, guest: Workout): Workout {
    if (host.steps.map { it.exId } != guest.steps.map { it.exId }) return host
    fun pick(own: SetLog?, other: SetLog?): SetLog? = when { own == null -> other; other == null -> own; other.done && !own.done -> other; else -> own }
    return host.copy(current = maxOf(host.current, guest.current), steps = host.steps.zip(guest.steps) { h, g ->
        val n = maxOf(h.sets.size, g.sets.size)
        h.copy(sets = (0 until n).mapNotNull { pick(h.sets.getOrNull(it), g.sets.getOrNull(it)) },
            pSets = (0 until n).mapNotNull { pick(g.pSets.getOrNull(it), h.pSets.getOrNull(it)) })
    })
}

/** The other phone's workout ([wire], host's side) on this phone: replaces the running one, or starts it here. */
fun applyLinked(s: AppState, wire: Workout, restUntil: Long, guest: Boolean, partner: Long, now: Long = System.currentTimeMillis()): AppState {
    val local = if (guest) wire.mirrored() else wire
    val w = s.activeWorkout
    val nw = w?.copy(steps = local.steps, current = local.current, pTurn = local.pTurn, name = local.name, pFirst = guest)
        // Joined part-way: this phone's workout starts now, not when the other person started.
        ?: local.copy(start = if (local.steps.any { st -> st.sets.any { it.skipped() } }) now else wire.start, id = maxOf(wire.start, (s.workouts.maxOfOrNull { it.id } ?: 0) + 1), end = null, partner = partner, place = null,
            focus = null, planDay = null, pFirst = guest)
    return s.copy(workouts = if (w == null) s.workouts + nw else s.workouts.map { if (it.id == w.id) nw else it }, restUntil = restUntil)
}

/** The person on the other phone as a partner here: updated if met before (same phone id), else added. Returns its id. */
fun upsertPartner(s: AppState, p: Partner, now: Long): Pair<AppState, Long> {
    val old = s.partners.firstOrNull { p.uid != null && it.uid == p.uid }
    val id = old?.id ?: maxOf(now, (s.partners.maxOfOrNull { it.id } ?: 0) + 1)
    val np = p.copy(id = id, kg = p.kg ?: old?.kg)
    return s.copy(partners = if (old == null) s.partners + np else s.partners.map { if (it.id == id) np else it }) to id
}

/**
 * Back in a couples workout, one step at a time, undoing as it goes: the partner's turn goes back to my set (my Done
 * undone), then the set before (the partner's Done undone, their turn again), then the exercise before. The undone set
 * can be changed and done again.
 */
fun couplesBack(s: AppState): AppState? = s.activeWorkout?.let { onHostSide(s) { x -> stepBackHost(x) } }?.takeIf { it != s } // null: nothing left to undo here

private fun stepBackHost(s: AppState): AppState {
    val w = s.activeWorkout ?: return s
    val i = w.current.coerceIn(0, (w.steps.size - 1).coerceAtLeast(0))
    val st = w.steps.getOrNull(i)
    fun set(f: (Step) -> Step) = updateActive(s) { x -> x.copy(steps = x.steps.mapIndexed { k, o -> if (k == i) f(o) else o }) }.copy(restUntil = 0)
    if (st == null) return s
    // Partner's turn: back to my set (undone).
    if (w.pTurn) {
        val j = couplesSet(st, true)
        return set { o -> o.copy(sets = o.sets.mapIndexed { m, q -> if (m == j) q.copy(done = false) else q }) }.let { x -> updateActive(x) { it.copy(pTurn = false) } }
    }
    // My turn: the last set both did; together exercises undo both, turns go back to the partner's turn on it.
    val j = st.sets.indices.lastOrNull { st.sets[it].done }
    if (j != null) {
        if (st.isTogether()) return set { o -> o.copy(sets = o.sets.mapIndexed { m, q -> if (m == j) q.copy(done = false) else q },
            pSets = o.pSets.mapIndexed { m, q -> if (m == j) q.copy(done = false) else q }) }
        // A set from before they joined: only mine to undo.
        if (st.pSets.getOrNull(j)?.skipped() == true) return set { o -> o.copy(sets = o.sets.mapIndexed { m, q -> if (m == j) q.copy(done = false) else q }) }
        return set { o -> o.copy(pSets = o.pSets.mapIndexed { m, q -> if (m == j) q.copy(done = false) else q }) }.let { x -> updateActive(x) { it.copy(pTurn = true) } }
    }
    return if (i > 0) updateActive(s) { it.copy(current = i - 1, pTurn = false) } else s
}

/** The set the workout screen shows now (couples: whoever's turn it is), or null when the exercise has no sets. */
fun setOnScreen(w: Workout): Int? {
    val st = w.steps.getOrNull(w.current) ?: return null
    if (st.sets.isEmpty()) return null
    return if (w.partner != null) couplesSet(st, w.pTurn, w.pFirst) else st.sets.indexOfFirst { !it.done }.takeIf { it >= 0 } ?: st.sets.lastIndex
}
