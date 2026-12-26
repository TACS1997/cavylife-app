package com.cavylife

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// Pure rules behind the Progress tab and the coach. Times in epoch ms, lengths in minutes.

private const val MIN = 60_000L
private const val HOUR = 60 * MIN
private const val DAY = 24 * HOUR

private fun finished(s: AppState) = s.fasts.filter { it.end != null }.sortedByDescending { it.end }
fun lenMin(f: Fast) = (f.end!! - f.start) / MIN
fun reachedGoal(f: Fast) = f.end != null && lenMin(f) >= f.goalMin
private fun day(at: Long, zone: ZoneId) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

// ---- Fasts ----

data class Streak(val current: Int, val best: Int)

/** A streak day = a fast ending that day reached its goal. Today still counts as "not yet" rather than broken. */
fun streak(s: AppState, now: Long, zone: ZoneId): Streak {
    val days = s.fasts.filter(::reachedGoal).map { day(it.end!!, zone) }.toSortedSet()
    var best = 0; var run = 0; var prev: LocalDate? = null
    for (d in days) { run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1; best = max(best, run); prev = d }
    val today = day(now, zone)
    var d = if (today in days) today else today.minusDays(1)
    var current = 0
    while (d in days) { current++; d = d.minusDays(1) }
    return Streak(current, best)
}

data class FastStats(val count: Int, val avgMin: Int, val longestMin: Int, val goalPct: Int)

fun fastStats(s: AppState): FastStats {
    val f = finished(s)
    if (f.isEmpty()) return FastStats(0, 0, 0, 0)
    return FastStats(f.size, f.map(::lenMin).average().toInt(), f.maxOf(::lenMin).toInt(), f.count(::reachedGoal) * 100 / f.size)
}

/** Day → the longest fast that ended that day. */
fun dayMarks(s: AppState, zone: ZoneId): Map<LocalDate, Fast> =
    finished(s).groupBy { day(it.end!!, zone) }.mapValues { (_, l) -> l.maxBy(::lenMin) }

fun hungerByHour(s: AppState, zone: ZoneId): IntArray {
    val out = IntArray(24)
    for (h in s.hunger) out[Instant.ofEpochMilli(h.at).atZone(zone).hour]++
    return out
}

/** end = null adds a fast that is still going (only one may run, and no fast may come after it). */
fun addPastFast(s: AppState, start: Long, end: Long?, now: Long): EditResult {
    if (end == null) {
        if (s.activeFast != null) return EditResult.Err(EditError.ALREADY_FASTING)
        if (start > now) return EditResult.Err(EditError.START_IN_FUTURE)
        if (s.fasts.any { (it.end ?: Long.MAX_VALUE) > start }) return EditResult.Err(EditError.OVERLAPS_PREVIOUS)
        val id = max(now, (s.fasts.maxOfOrNull { it.id } ?: 0) + 1)
        return EditResult.Ok(s.copy(fasts = s.fasts + Fast(id, start, null, minOf(s.goalMin, maxFast(s)))))
    }
    if (start > now || end > now) return EditResult.Err(EditError.START_IN_FUTURE)
    if (end <= start) return EditResult.Err(EditError.END_BEFORE_START)
    if (s.fasts.any { start < (it.end ?: Long.MAX_VALUE) && it.start < end }) return EditResult.Err(EditError.OVERLAPS_PREVIOUS)
    val id = max(now, (s.fasts.maxOfOrNull { it.id } ?: 0) + 1)
    return EditResult.Ok(s.copy(fasts = (s.fasts + Fast(id, start, end, s.goalMin)).sortedBy { it.start }))
}

fun deleteFast(s: AppState, id: Long) = s.copy(fasts = s.fasts.filter { it.id != id }, hunger = s.hunger.filter { it.fastId != id })

// ---- Coach (design 5.5; it only suggests, the user accepts) ----

private fun struggled(f: Fast, taps: List<HungerTap>): Boolean {
    val len = f.end!! - f.start
    return lenMin(f) < f.goalMin || (f.hunger ?: 0) >= 4 || taps.any { it.fastId == f.id && it.at >= f.start + len * 3 / 4 }
}
private fun comfortable(f: Fast, taps: List<HungerTap>) =
    reachedGoal(f) && (f.hunger ?: 3) <= 3 && (f.energy ?: 3) >= 3 && !struggled(f, taps)

/** New goal to suggest, or null. Down after 2 of the last 3 fasts struggled (incl. the newest); up +30 after 3 comfortable fasts at this goal. */
fun coachSuggestion(s: AppState, now: Long): Int? {
    if (!s.has(Module.COACH)) return null
    if (!s.settings.autoAdjust) return null
    val done = finished(s)
    val newest = done.firstOrNull() ?: return null
    if (newest.id == s.settings.coachHandled) return null
    val recent = done.take(3)
    if (struggled(newest, s.hunger) && recent.count { struggled(it, s.hunger) } >= 2) {
        val cut = if (lenMin(newest) < newest.goalMin - 60) 60 else 30
        return max(720, s.goalMin - cut).takeIf { it < s.goalMin }
    }
    val atGoal = done.takeWhile { it.goalMin == s.goalMin }.take(3)
    if (atGoal.size == 3 && atGoal.all { comfortable(it, s.hunger) } && now - s.settings.lastIncreaseAt >= 3 * DAY)
        return minOf(s.goalMin + 30, maxFast(s)).takeIf { it > s.goalMin }
    return null
}

/** What the coach is watching when it has no suggestion (its card shows this instead of hiding). */
sealed interface CoachStatus {
    data object Off : CoachStatus // coach suggestions turned off in the plan
    data object NoFasts : CoachStatus
    data object Struggled : CoachStatus // newest fast was hard: one more and it suggests easier
    data object AtMax : CoachStatus
    data class Wait(val until: Long) : CoachStatus // moved up less than 3 days ago
    data class Building(val good: Int, val next: Int) : CoachStatus // comfortable fasts in a row at this goal (of 3), next goal
}

fun coachStatus(s: AppState, now: Long): CoachStatus? {
    if (!s.has(Module.COACH)) return null
    if (!s.settings.autoAdjust) return CoachStatus.Off
    val done = finished(s)
    val newest = done.firstOrNull() ?: return CoachStatus.NoFasts
    if (struggled(newest, s.hunger)) return CoachStatus.Struggled
    if (s.goalMin >= maxFast(s)) return CoachStatus.AtMax
    val until = s.settings.lastIncreaseAt + 3 * DAY
    if (now < until) return CoachStatus.Wait(until)
    val good = done.takeWhile { it.goalMin == s.goalMin && comfortable(it, s.hunger) }.size.coerceAtMost(3)
    return CoachStatus.Building(good, minOf(s.goalMin + 30, maxFast(s)))
}

private fun handled(s: AppState) = s.settings.copy(coachHandled = finished(s).firstOrNull()?.id ?: 0)
fun acceptCoach(s: AppState, goal: Int, now: Long): AppState {
    val up = goal > s.goalMin
    return setGoal(s, goal).let { it.copy(settings = handled(s).copy(lastIncreaseAt = if (up) now else s.settings.lastIncreaseAt)) }
}
fun dismissCoach(s: AppState) = s.copy(settings = handled(s))

// ---- Body ----

/** 5 gentle steps from BMI: <18.5, <22, <25, <30, 30+. */
fun bodyShape(heightCm: Int, kg: Double): Int {
    val bmi = kg / (heightCm / 100.0).pow(2)
    return when { bmi < 18.5 -> 0; bmi < 22 -> 1; bmi < 25 -> 2; bmi < 30 -> 3; else -> 4 }
}
/** [kg] null = latest weight. No height or weight: the middle shape. */
fun shapeOf(s: AppState, kg: Double?): Int {
    val latest = s.weights.maxByOrNull { it.at }?.kg
    // Today's shape follows body fat when a scale gave it (BMI calls muscular people overweight); past weights stay on BMI.
    if (kg == null || kg == latest) fatShape(s, System.currentTimeMillis())?.let { return it }
    val h = s.profile?.heightCm ?: return 2
    val w = kg ?: latest ?: return 2
    return bodyShape(h, w)
}

/** Smoothed weight (exponential moving average), one point per entry, oldest first. */
fun weightTrend(ws: List<Weight>): List<Pair<Long, Double>> {
    var t: Double? = null
    return ws.sortedBy { it.at }.map { w -> t = t?.let { it + 0.25 * (w.kg - it) } ?: w.kg; w.at to t!! }
}

/** When the trend reaches [target], from the slope of the last 28 days. Null if too little data or moving away. */
fun goalDate(ws: List<Weight>, target: Double?, now: Long): Long? {
    if (target == null) return null
    val pts = weightTrend(ws).filter { it.first >= now - 28 * DAY }
    if (pts.size < 3 || pts.last().first - pts.first().first < 7 * DAY) return null
    val xs = pts.map { (it.first - pts.first().first).toDouble() / DAY }
    val ys = pts.map { it.second }
    val mx = xs.average(); val my = ys.average()
    val slope = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / xs.indices.sumOf { (xs[it] - mx).pow(2) } // kg per day
    val left = target - ys.last()
    if (slope == 0.0 || left / slope <= 0 || left / slope > 730) return null
    return now + (left / slope * DAY).toLong()
}

/**
 * Weight forecast: [perWeek] kg (negative = losing), when the [target] is reached and a likely range (null = not on the way).
 * [sure] 0 rough guess, 1 fair, 2 good; [weighIns] is how many weigh-ins it used.
 */
data class Forecast(val fromAt: Long, val fromKg: Double, val target: Double, val perWeek: Double, val date: Long?, val dateLo: Long?, val dateHi: Long?,
                    val sure: Int = 0, val weighIns: Int = 0)

// shortcut: a fast of 16 h+ is counted as ~400 kcal less eaten and 7700 kcal = 1 kg; replace with intake logging if meals ever get calories.
private const val FAST_KCAL = 400.0
private const val KCAL_PER_KG = 7700.0
private const val LONGER_KCAL = 100.0 // each fast 2 h longer: about 100 kcal less eaten
private const val LESS_KCAL = 200.0 // a snack less a day

/** What-if ideas on the weight forecast (Settings.whatIf). */
val WHAT_IFS = listOf("longer", "workout", "less")

/**
 * Where the weight is heading, from whatever there is. With few weigh-ins it leans on habits (fasts and workouts of the
 * last weeks); each new weigh-in moves it towards the real slope of the last 8 weeks, and the likely range narrows.
 * [extra] are what-if ideas added on top.
 */
fun forecast(s: AppState, now: Long, extra: Set<String> = emptySet()): Forecast? {
    val target = s.profile?.targetKg ?: return null
    val trend = weightTrend(s.weights)
    val (at, kg) = trend.lastOrNull() ?: return null
    val kgBody = s.weights.maxByOrNull { it.at }!!.kg
    val month = now - 28 * DAY
    // Habits over the weeks the app has actually been used (1 to 4), so a new user is not averaged over empty weeks.
    val first = listOfNotNull(s.fasts.minOfOrNull { it.start }, s.workouts.minOfOrNull { it.start }).minOrNull() ?: now
    val weeks = ((now - maxOf(month, first)) / (7.0 * DAY)).coerceIn(1.0, 4.0)
    val fastsWeek = s.fasts.count { it.end != null && it.end >= month && it.end - it.start >= 16 * HOUR } / weeks
    val recent = s.workouts.filter { it.end != null && it.end >= month && it.counts() }
    // A what-if workout is at least 45 min moderate, even if the logged ones were short.
    val workoutKcal = maxOf(recent.map { kcal(it, kgBody, now) }.average().takeIf { !it.isNaN() } ?: 0.0, 6.0 * kgBody * 0.75)
    val habits = -(fastsWeek * FAST_KCAL + recent.sumOf { kcal(it, kgBody, now) } / weeks) / KCAL_PER_KG
    // Real slope of the raw weigh-ins of the last 8 weeks, trusted more with more of them over a longer time.
    val pts = s.weights.filter { it.at >= now - 56 * DAY }.sortedBy { it.at }
    val days = if (pts.size >= 2) (pts.last().at - pts.first().at).toDouble() / DAY else 0.0
    val trust = if (days >= 2) min(1.0, days / 28) * min(1.0, pts.size / 6.0) else 0.0
    val observed = if (trust > 0) {
        val xs = pts.map { (it.at - pts.first().at).toDouble() / DAY }
        val ys = pts.map { it.kg }
        val mx = xs.average(); val my = ys.average()
        xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / xs.indices.sumOf { (xs[it] - mx).pow(2) } * 7
    } else 0.0
    val more = (if ("longer" in extra) (if (fastsWeek < 1) 7.0 else fastsWeek) * LONGER_KCAL else 0.0) +
        (if ("workout" in extra) workoutKcal else 0.0) + (if ("less" in extra) 7 * LESS_KCAL else 0.0)
    val perWeek = trust * observed + (1 - trust) * habits - more / KCAL_PER_KG
    fun dateAt(rate: Double): Long? {
        val left = target - kg
        if (abs(left) < 0.05) return now
        if (rate == 0.0 || left / rate <= 0 || left / rate > 156) return null // wrong way or past 3 years
        return at + (left / rate * 7 * DAY).toLong()
    }
    val sure = if (trust >= 0.75) 2 else if (trust >= 0.3) 1 else 0
    // Likely range: wide while it is a guess, narrower as weigh-ins come in.
    val spread = 0.6 - 0.4 * trust
    return Forecast(at, kg, target, perWeek, dateAt(perWeek), dateAt(perWeek * (1 + spread)), dateAt(perWeek * (1 - spread)), sure, pts.size.coerceAtLeast(1))
}

fun logWeight(s: AppState, kg: Double, at: Long) = s.copy(weights = s.weights + Weight(at, kg))
fun deleteWeight(s: AppState, at: Long) = s.copy(weights = s.weights.filter { it.at != at })

/** Health Connect weights, skipping any moment already logged. */
fun mergeWeights(s: AppState, incoming: List<Weight>, now: Long): AppState {
    val have = s.weights.map { it.at }.toHashSet()
    val add = incoming.filter { have.add(it.at) }
    return s.copy(weights = s.weights + add, settings = s.settings.copy(lastHcImport = now))
}

// ---- Insights: only with 10+ finished fasts over 14+ days ----

sealed interface Insight {
    data class StartTime(val earlyPct: Int, val latePct: Int) : Insight // started before / after 20:00
    data class HungerPeak(val hour: Int) : Insight
    data class LengthEnergy(val longBetter: Boolean) : Insight // energy on 16h+ fasts vs shorter
    data class WeightWeek(val kgPerWeek: Double) : Insight
}

const val INSIGHT_MIN_FASTS = 10

fun insights(s: AppState, zone: ZoneId): List<Insight> {
    val done = finished(s)
    if (done.size < INSIGHT_MIN_FASTS || done.first().end!! - done.last().start < 14 * DAY) return emptyList()
    val out = mutableListOf<Insight>()
    val (early, late) = done.partition { Instant.ofEpochMilli(it.start).atZone(zone).hour in 4..19 }
    if (early.size >= 3 && late.size >= 3) {
        val e = early.count(::reachedGoal) * 100 / early.size
        val l = late.count(::reachedGoal) * 100 / late.size
        if (kotlin.math.abs(e - l) >= 20) out += Insight.StartTime(e, l)
    }
    val hours = hungerByHour(s, zone)
    if (hours.sum() >= 10) out += Insight.HungerPeak(hours.indices.maxBy { hours[it] })
    val rated = done.filter { it.energy != null }
    val (long, short) = rated.partition { lenMin(it) >= 960 }
    if (long.size >= 3 && short.size >= 3) {
        val diff = long.mapNotNull { it.energy }.average() - short.mapNotNull { it.energy }.average()
        if (kotlin.math.abs(diff) >= 0.5) out += Insight.LengthEnergy(diff > 0)
    }
    val recent = s.weights.filter { it.at >= done.first().end!! - 14 * DAY }.sortedBy { it.at }
    if (recent.size >= 2 && recent.last().at - recent.first().at >= 7 * DAY)
        out += Insight.WeightWeek((recent.last().kg - recent.first().kg) / ((recent.last().at - recent.first().at).toDouble() / (7 * DAY)))
    return out
}

// ---- Hungry taps ----

/** Move a tap to [at]; it must stay inside its own fast and not in the future. */
fun moveHunger(s: AppState, tap: HungerTap, at: Long, now: Long): EditResult {
    if (at > now) return EditResult.Err(EditError.START_IN_FUTURE)
    val f = s.fasts.firstOrNull { it.id == tap.fastId } ?: return EditResult.Err(EditError.NOT_FASTING)
    if (at < f.start || at > (f.end ?: now)) return EditResult.Err(EditError.OVERLAPS_PREVIOUS)
    return EditResult.Ok(s.copy(hunger = s.hunger.map { if (it == tap) it.copy(at = at) else it }))
}
fun deleteHunger(s: AppState, tap: HungerTap) = s.copy(hunger = s.hunger.filter { it != tap })

// ---- Card layout (order + show/hide per screen) ----

/** Saved order first (unknown ids dropped), then any card added since, shown. */
fun arrange(saved: List<String>?, defaults: List<String>): List<Pair<String, Boolean>> {
    val known = saved.orEmpty().map { it.removePrefix("-") to !it.startsWith("-") }.filter { it.first in defaults }
    // A card added in a later version goes to its default place, shown.
    val out = known.toMutableList()
    for ((i, d) in defaults.withIndex()) if (out.none { it.first == d }) out.add(minOf(i, out.size), d to true)
    return out
}
fun saveArrange(cards: List<Pair<String, Boolean>>) = cards.map { (id, on) -> if (on) id else "-$id" }

/** Change per day with a weigh-in: that day's last weight minus the previous weigh-in day's last weight (kg). */
fun dailyWeights(ws: List<Weight>, zone: java.time.ZoneId): java.util.SortedMap<java.time.LocalDate, Double> =
    ws.sortedBy { it.at }.groupBy { java.time.Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.mapValues { it.value.last().kg }.toSortedMap()

/** The days a chart shows: from the [first] day with a value (no empty stretch before it), at most [max] days, up to [today]. */
fun chartDays(first: java.time.LocalDate?, today: java.time.LocalDate, max: Int): List<java.time.LocalDate> {
    val n = ((first?.let { java.time.temporal.ChronoUnit.DAYS.between(it, today) } ?: 0L) + 1).coerceIn(1L, max.toLong()).toInt()
    return (n - 1 downTo 0).map { today.minusDays(it.toLong()) }
}

/** For each of [days]: the average of the weigh-ins in the 7 days up to it (null when there were none). */
fun weightTrend7(days: List<java.time.LocalDate>, byDay: Map<java.time.LocalDate, Double>): List<Double?> =
    days.map { d -> (0L..6L).mapNotNull { byDay[d.minusDays(it)] }.takeIf { it.isNotEmpty() }?.average() }

/** Weeks (Monday) with weigh-ins, newest first: the week's average weight and its change from the week before (null for the first). */
fun weekAverages(byDay: Map<java.time.LocalDate, Double>): List<Triple<java.time.LocalDate, Double, Double?>> {
    val weeks = byDay.entries.groupBy { it.key.minusDays(it.key.dayOfWeek.value - 1L) }.mapValues { e -> e.value.map { it.value }.average() }.toSortedMap()
    return weeks.entries.toList().let { l -> l.mapIndexed { i, e -> Triple(e.key, e.value, if (i == 0) null else e.value - l[i - 1].value) } }.reversed()
}
