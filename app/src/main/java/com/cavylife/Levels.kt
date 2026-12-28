package com.cavylife

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

// ---- Cavy levels: XP from what you do; levels never go down ----

/** XP: a fast 10 (+5 at its goal), a workout 10, a day at the water goal 3, a day at the reading goal 3, a habit or a task done 1 (up to 5 a day of each), every 5 flights of stairs 1. */
fun xp(s: AppState, zone: ZoneId): Int {
    val fasts = s.fasts.filter { it.end != null }
    val workouts = s.workouts.filter { it.end != null && it.counts() }
    val target = waterTargetMl(s)
    val waterDays = s.drinks.groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.count { (_, d) -> d.sumOf { it.ml } >= target }
    return fasts.size * 10 + fasts.count { reachedGoal(it) } * 5 +
        workouts.count { it.activity != Activity.STAIRS } * 10 + workouts.filter { it.activity == Activity.STAIRS }.sumOf { it.flights } / 5 +
        waterDays * 3 + readDays(s, zone).size * 3 + paidMarks(s.habits).size + paidTasks(s.tasks, zone).size
}

/** Level [n], with [into] of the [need] XP toward the next one (level n to n+1 takes 100 × n XP). */
data class Level(val n: Int, val into: Int, val need: Int)

fun levelOf(xp: Int): Level {
    var n = 1; var left = xp
    while (left >= 100 * n) { left -= 100 * n; n++ }
    return Level(n, left, 100 * n)
}

/** Wardrobe items a level unlocks (they can still be bought with carrots before that). */
val LEVEL_ITEMS = mapOf("witch_hat" to 5, "monocle" to 10, "pearls" to 15, "space" to 20)

/** Level gifts reached that were already bought with carrots and not yet swapped for a free item. */
fun swapsDue(s: AppState, level: Int) = LEVEL_ITEMS.filter { (id, at) -> level >= at && id in s.owned && id !in s.settings.levelSwaps }.keys.toList()

/** Free picks instead of level gift [id]: carrot items not owned, price within 30 %; none in range = the 3 closest. */
fun swapChoices(s: AppState, id: String): List<Item> {
    val p = ITEMS.firstOrNull { it.id == id }?.price ?: return emptyList()
    val free = ITEMS.filter { it.price > 0 && it.id !in s.owned && it.id !in LEVEL_ITEMS }
    return free.filter { kotlin.math.abs(it.price - p) <= p * 0.3 }.ifEmpty { free.sortedBy { kotlin.math.abs(it.price - p) }.take(3) }
}

fun swapLevelItem(s: AppState, id: String, pick: String) =
    s.copy(owned = s.owned + pick, settings = s.settings.copy(levelSwaps = s.settings.levelSwaps + (id to pick)))

// ---- Weekly recap: last week (Monday to Sunday) ----

data class Recap(
    val monday: LocalDate, val fasts: Int, val goals: Int, val longestMin: Long, val workouts: Int, val workoutMin: Int,
    val waterDays: Int, val weightChange: Double?, val prs: Int, val flights: Int,
) {
    val empty get() = fasts == 0 && workouts == 0 && waterDays == 0 && flights == 0
}

fun weekRecap(s: AppState, monday: LocalDate, zone: ZoneId): Recap {
    fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    val from = ms(monday); val to = ms(monday.plusWeeks(1))
    val fasts = s.fasts.filter { it.end != null && it.end in from until to }
    val ws = s.workouts.filter { it.end != null && it.counts() && it.start in from until to }
    val target = waterTargetMl(s)
    val waterDays = s.drinks.filter { it.at in from until to }.groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }
        .count { (_, d) -> d.sumOf { it.ml } >= target }
    val lastIn = s.weights.filter { it.at in from until to }.maxByOrNull { it.at }
    val lastBefore = s.weights.filter { it.at < from }.maxByOrNull { it.at }
    val before = s.workouts.filter { it.end != null && it.start < from }
    val prs = ws.sumOf { w -> w.steps.count { st -> st.kind == "main" && st.sets.filter { it.done && !it.warm }.maxByOrNull { it.kg * 1000 + it.reps }?.let { isPr(before, st.exId, it) } == true } }
    return Recap(monday, fasts.size, fasts.count { reachedGoal(it) }, fasts.maxOfOrNull { lenMin(it) } ?: 0,
        ws.count { it.activity != Activity.STAIRS }, ws.filter { it.activity != Activity.STAIRS }.sumOf { durationMin(it, 0) }, waterDays,
        if (lastIn != null && lastBefore != null) Math.round((lastIn.kg - lastBefore.kg) * 10) / 10.0 else null, prs,
        ws.filter { it.activity == Activity.STAIRS }.sumOf { it.flights })
}

/** The Monday of the week before [today]'s. */
fun lastMonday(today: LocalDate): LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1)

// ---- Body measurements ----

/** One measurement of a body [part] (see [MEASURE_PARTS]) in cm. */
data class Measure(val id: Long, val at: Long, val part: String, val cm: Double)

val MEASURE_PARTS = listOf("waist", "hips", "chest", "arm", "thigh", "neck")

/** The latest of each part, with the change since that part's first measurement (null when there is only one). */
fun latestMeasures(l: List<Measure>): List<Triple<String, Double, Double?>> = MEASURE_PARTS.mapNotNull { p ->
    val m = l.filter { it.part == p }.sortedBy { it.at }
    m.lastOrNull()?.let { last -> Triple(p, last.cm, if (m.size > 1) Math.round((last.cm - m.first().cm) * 10) / 10.0 else null) }
}
