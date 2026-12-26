package com.cavylife

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * A medicine. [times] minutes after midnight; [days] weekdays 1 = Monday … 7 (empty = every day); [food] 0 any time,
 * 1 with food, 2 on an empty stomach; [pills] left (null = not counted), [perDose] pills per dose; [since] when it was
 * added (no doses before it).
 */
data class Med(
    val id: Long, val name: String, val dose: String = "", val times: List<Int> = listOf(9 * 60), val days: Set<Int> = emptySet(),
    val food: Int = 0, val pills: Int? = null, val perDose: Int = 1, val since: Long = 0,
    val insulin: Boolean = false, // diabetic mode: warns about lows when taken during a fast
    val optional: Boolean = false, // not mandatory (a supplement): one quiet reminder, never counts as missed (streak, pill box, pet)
)

/** A dose answered: planned for [due], answered at [at], [taken] or skipped. */
data class DoseLog(val medId: Long, val due: Long, val at: Long, val taken: Boolean)

private const val MIN = 60_000L

/** Planned dose times of [m] on [d] (none before it was added). */
fun dosesOn(m: Med, d: LocalDate, zone: ZoneId): List<Long> =
    if (m.days.isNotEmpty() && d.dayOfWeek.value !in m.days) emptyList()
    else m.times.sorted().map { d.atStartOfDay(zone).plusMinutes(it.toLong()).toInstant().toEpochMilli() }.filter { it >= m.since }

fun doseLog(s: AppState, medId: Long, due: Long) = s.doseLogs.lastOrNull { it.medId == medId && it.due == due }

/** Today's doses, in time order. */
fun dosesToday(s: AppState, now: Long, zone: ZoneId): List<Pair<Med, Long>> {
    val d = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return s.meds.flatMap { m -> dosesOn(m, d, zone).map { m to it } }.sortedBy { it.second }
}

/** Reminders for the doses not answered yet, today and tomorrow (a snoozed dose rings again at its snooze time). */
fun nextMedEvents(s: AppState, now: Long, zone: ZoneId): List<Event> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return s.meds.flatMap { m ->
        (dosesOn(m, today, zone) + dosesOn(m, today.plusDays(1), zone)).filter { doseLog(s, m.id, it) == null }.map { due ->
            Event(s.snoozed["${m.id}@$due"]?.takeIf { it > due } ?: due, EventKind.MED, med = m.id, due = due)
        }
    }.filter { it.at > now }.sortedBy { it.at }
}

/** Takes a dose (one dose's pills come off the count). */
fun takeDose(s: AppState, medId: Long, due: Long, now: Long): AppState {
    if (doseLog(s, medId, due) != null) return s
    return s.copy(doseLogs = s.doseLogs + DoseLog(medId, due, now, true),
        meds = s.meds.map { if (it.id == medId && it.pills != null) it.copy(pills = maxOf(0, it.pills - it.perDose)) else it })
}

fun skipDose(s: AppState, medId: Long, due: Long, now: Long): AppState =
    if (doseLog(s, medId, due) != null) s else s.copy(doseLogs = s.doseLogs + DoseLog(medId, due, now, false))

/** Changes when an answered dose was taken (or skipped). */
fun setDoseTime(s: AppState, medId: Long, due: Long, at: Long): AppState {
    val log = doseLog(s, medId, due) ?: return s
    return s.copy(doseLogs = s.doseLogs.map { if (it === log) it.copy(at = at) else it })
}

/** Undo an answer (a taken dose gives its pills back). */
fun undoDose(s: AppState, medId: Long, due: Long): AppState {
    val log = doseLog(s, medId, due) ?: return s
    return s.copy(doseLogs = s.doseLogs - log,
        meds = s.meds.map { if (it.id == medId && it.pills != null && log.taken) it.copy(pills = it.pills + it.perDose) else it })
}

/** When a dose is really due: moved or snoozed later today, else its planned time. */
fun doseAt(s: AppState, medId: Long, due: Long) = s.snoozed["$medId@$due"]?.takeIf { it > due } ?: due

/** Only today: this dose moves to [to] (reminded then); the usual time stays. */
fun moveToday(s: AppState, medId: Long, due: Long, to: Long) = s.copy(snoozed = s.snoozed + ("$medId@$due" to to))

/** Every day: the dose time of [due] becomes the clock time of [to]. */
fun moveEveryDay(s: AppState, medId: Long, due: Long, to: Long, zone: ZoneId): AppState {
    fun min(at: Long) = Instant.ofEpochMilli(at).atZone(zone).let { it.hour * 60 + it.minute }
    val old = min(due); val new = min(to)
    return s.copy(meds = s.meds.map { m -> if (m.id == medId) m.copy(times = m.times.map { if (it == old) new else it }.distinct().sorted()) else m })
}

/** Remind again in 10 minutes. */
fun snoozeDose(s: AppState, medId: Long, due: Long, now: Long) = s.copy(snoozed = s.snoozed + ("$medId@$due" to now + 10 * MIN))

/** Days of pills left (null = not counted). */
fun daysLeft(m: Med): Int? {
    val perDay = m.perDose * m.times.size * (if (m.days.isEmpty()) 7 else m.days.size) / 7.0
    return m.pills?.let { if (perDay <= 0) null else (it / perDay).toInt() }
}

/** A week or less of pills left. */
fun needsRefill(m: Med) = (daysLeft(m) ?: Int.MAX_VALUE) <= 7

/**
 * Days in a row with every dose taken on time (within an hour), back from yesterday; today counts once its doses are
 * more than an hour past. Days with no doses do not break it.
 */
fun medStreak(s: AppState, now: Long, zone: ZoneId): Int {
    if (s.meds.isEmpty()) return 0
    val first = Instant.ofEpochMilli(s.meds.minOf { it.since }).atZone(zone).toLocalDate()
    var d = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    var n = 0
    while (!d.isBefore(first)) {
        val due = s.meds.filter { !it.optional }.flatMap { m -> dosesOn(m, d, zone).filter { it < now - 60 * MIN }.map { m.id to it } }
        if (due.isNotEmpty()) {
            if (due.all { (id, t) -> doseLog(s, id, t)?.let { it.taken && it.at - t <= 60 * MIN } == true }) n++ else break
        }
        d = d.minusDays(1)
    }
    return n
}

/**
 * A "with food" dose that falls inside the running fast: the time the fast reaches its goal, to take it then instead.
 * Null when there is no clash.
 */
fun foodClash(s: AppState, m: Med, due: Long): Long? {
    if (m.food != 1) return null
    val f = s.activeFast ?: return null
    val end = f.start + f.goalMin * MIN
    return if (due >= f.start && due < end) end else null
}

/** An "empty stomach" dose inside the eating window: a reminder to keep it away from meals. */
fun emptyStomachClash(s: AppState, m: Med, due: Long): Boolean {
    if (m.food != 2 || s.activeFast != null) return false
    val last = s.fasts.filter { it.end != null }.maxByOrNull { it.end!! } ?: return false
    val end = windowEnd(last, s.goalMin, s.meals) ?: return false
    return due in last.end!!..end
}
