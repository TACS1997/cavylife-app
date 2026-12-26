package com.cavylife

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.pow

// ---- Habits: your own (done, a number, or X times a week), things to quit or cut down, calm moments, focus timer ----

/** [goal] > 0: a number to reach ([unit]), else done or not. [perWeek] > 0: that many times in a week, else on [days] (1 = Monday). [remind]: minute of the day. */
data class Habit(val id: Long, val name: String, val emoji: String, val goal: Int = 0, val unit: String = "", val days: Set<Int> = (1..7).toSet(), val perWeek: Int = 0,
                 val remind: Int? = null, val from: LocalDate)

/** One habit on one day. [done] is kept as it was then: changing the goal later does not undo old days (or their carrots). [skip]: a day off that breaks nothing. */
data class Mark(val habit: Long, val day: LocalDate, val at: Long, val n: Int = 0, val done: Boolean = false, val skip: Boolean = false)

/** Something to stop ([limit] 0) or keep under [limit] a day. [usual] a day at [price] each, before: works out the money saved. [uses]: each time it happened. */
data class Quit(val id: Long, val name: String, val emoji: String, val start: Long, val limit: Int = 0, val usual: Int = 0, val price: Double = 0.0, val uses: List<Long> = emptyList())

/** [mood] 1 (bad) to 5 (great). */
data class MoodLog(val at: Long, val mood: Int, val note: String = "")
data class Thanks(val day: LocalDate, val things: List<String>)
/** Minutes of "breath", "med" (meditation) or "focus". */
data class CalmLog(val at: Long, val kind: String, val min: Int)
/** The running timer; [kind] as in [CalmLog], or "break". */
data class CalmTimer(val kind: String, val end: Long, val min: Int)

data class HabitState(
    val list: List<Habit> = emptyList(), val marks: List<Mark> = emptyList(),
    val full: Map<LocalDate, Long> = emptyMap(), // days with every habit due that day done, and when
    val quits: List<Quit> = emptyList(), val moods: List<MoodLog> = emptyList(), val thanks: List<Thanks> = emptyList(), val calm: List<CalmLog> = emptyList(),
    val timer: CalmTimer? = null,
)

private fun dayOf(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
private fun monday(d: LocalDate): LocalDate = d.minusDays(d.dayOfWeek.value - 1L)

fun HabitState.mark(habit: Long, day: LocalDate) = marks.firstOrNull { it.habit == habit && it.day == day }

/** The marks of one habit by day: worked out once, then asked for many days. */
private fun HabitState.of(h: Habit) = marks.filter { it.habit == h.id }.associateBy { it.day }

/** Asked for on [d]: a habit on certain days, those days; X times a week, any day. */
fun dueOn(h: Habit, d: LocalDate) = h.perWeek > 0 || d.dayOfWeek.value in h.days

/** Times done in the week of [d]. */
fun weekCount(st: HabitState, h: Habit, d: LocalDate) = monday(d).let { m -> st.marks.count { it.habit == h.id && it.done && !it.day.isBefore(m) && it.day.isBefore(m.plusWeeks(1)) } }

/** Every habit asked for on [day] is done (days off don't count; "X times a week" ones don't either). */
private fun allDone(st: HabitState, day: LocalDate): Boolean {
    val due = st.list.filter { it.perWeek == 0 && dueOn(it, day) && !it.from.isAfter(day) }.map { st.mark(it.id, day) }
    return due.any { it?.done == true } && due.all { it != null && (it.done || it.skip) }
}

/** Sets [h] on [day]: [n] of its number (1 = done, 0 = not), or a day off. */
fun setMark(st: HabitState, h: Habit, day: LocalDate, n: Int, now: Long, skip: Boolean = false): HabitState {
    val old = st.mark(h.id, day)
    val done = !skip && n >= maxOf(1, h.goal)
    val rest = st.marks.filter { it !== old }
    val x = st.copy(marks = if (n <= 0 && !skip) rest else rest + Mark(h.id, day, if (done && old?.done == true) old.at else now, maxOf(0, n), done, skip))
    return x.copy(full = if (!allDone(x, day)) x.full - day else if (day in x.full) x.full else x.full + (day to now))
}

/** Half of the strength is made (or lost) in 13 chances: one missed day hardly shows (the same idea as Loop Habit Tracker). */
private const val HALF = 13.0

/** The day tracking starts: when it was added, or an earlier day marked by hand. */
private fun first(h: Habit, m: Map<LocalDate, Mark>) = minOf(h.from, m.keys.minOrNull() ?: h.from)

/** 0..1: how settled the habit is. Today (or this week) only counts once it is done; days off are left out. */
fun strength(st: HabitState, h: Habit, today: LocalDate): Double {
    val m = st.of(h)
    var v = 0.0
    if (h.perWeek > 0) {
        var w = monday(first(h, m))
        val keep = 0.5.pow(h.perWeek / HALF)
        while (!w.isAfter(today)) {
            val week = (0L..6L).mapNotNull { m[w.plusDays(it)] }
            val need = h.perWeek - week.count { it.skip }
            val x = if (need <= 0) null else (week.count { it.done }.toDouble() / need).coerceAtMost(1.0)
            if (x != null && (x >= 1 || w != monday(today))) v = v * keep + x * (1 - keep)
            w = w.plusWeeks(1)
        }
        return v
    }
    val keep = 0.5.pow(1 / HALF)
    var d = first(h, m)
    while (!d.isAfter(today)) {
        val k = m[d]
        if ((dueOn(h, d) || k?.done == true) && k?.skip != true && (d != today || k?.done == true)) {
            val x = if (k == null) 0.0 else if (k.done) 1.0 else k.n.toDouble() / maxOf(1, h.goal)
            v = v * keep + x.coerceIn(0.0, 1.0) * (1 - keep)
        }
        d = d.plusDays(1)
    }
    return v
}

/** Days in a row (weeks for "X times a week"): now and the best ever. Days off and days not asked for don't break it, nor does today until it ends. */
fun streaks(st: HabitState, h: Habit, today: LocalDate): Pair<Int, Int> {
    val m = st.of(h)
    var run = 0; var best = 0
    if (h.perWeek > 0) {
        var w = monday(first(h, m))
        while (!w.isAfter(today)) {
            val week = (0L..6L).mapNotNull { m[w.plusDays(it)] }
            val need = h.perWeek - week.count { it.skip }
            if (need > 0) { if (week.count { it.done } >= need) run++ else if (w != monday(today)) run = 0 }
            best = maxOf(best, run); w = w.plusWeeks(1)
        }
        return run to best
    }
    var d = first(h, m)
    while (!d.isAfter(today)) {
        val k = m[d]
        if (k?.done == true) run++ else if (dueOn(h, d) && k?.skip != true && d != today) run = 0
        best = maxOf(best, run); d = d.plusDays(1)
    }
    return run to best
}

/** Carrots and XP: 1 for each habit done, at most 5 a day. */
const val HABIT_MAX = 5
fun paidMarks(st: HabitState): List<Mark> = st.marks.filter { it.done }.groupBy { it.day }.values.flatMap { l -> l.sortedBy { it.at }.take(HABIT_MAX) }

/** Quitting: whole days since the last time. Cutting down: days in a row within the limit, before today. */
fun daysFree(q: Quit, now: Long, zone: ZoneId): Int {
    if (q.limit == 0) return ((now - (q.uses.maxOrNull() ?: q.start)) / 86_400_000L).toInt().coerceAtLeast(0)
    val by = q.uses.groupingBy { dayOf(it, zone) }.eachCount()
    val today = dayOf(now, zone)
    if ((by[today] ?: 0) > q.limit) return 0
    var d = today.minusDays(1); var n = 0
    while (!d.isBefore(dayOf(q.start, zone)) && (by[d] ?: 0) <= q.limit) { n++; d = d.minusDays(1) }
    return n
}

/** The longest run ever, counted the same way. */
fun bestFree(q: Quit, now: Long, zone: ZoneId): Int {
    if (q.limit == 0) return (listOf(q.start) + q.uses.sorted() + now).zipWithNext { a, b -> ((b - a) / 86_400_000L).toInt() }.max().coerceAtLeast(0)
    val by = q.uses.groupingBy { dayOf(it, zone) }.eachCount()
    var d = dayOf(q.start, zone); var run = 0; var best = 0
    while (d.isBefore(dayOf(now, zone))) { run = if ((by[d] ?: 0) <= q.limit) run + 1 else 0; best = maxOf(best, run); d = d.plusDays(1) }
    return best
}

/** What the usual amount would have cost since the start, minus what was used. */
fun moneySaved(q: Quit, now: Long): Double = ((now - q.start) / 86_400_000.0 * q.usual - q.uses.count { it >= q.start }).coerceAtLeast(0.0) * q.price

/** The timer is over: logs its minutes and clears it (a break is not logged). Safe to call twice: the screen and the alarm both do. */
fun endTimer(st: HabitState, now: Long): HabitState {
    val t = st.timer ?: return st
    if (now < t.end) return st
    return st.copy(timer = null, calm = if (t.kind == "break") st.calm else st.calm + CalmLog(t.end, t.kind, t.min))
}

/** Minutes of [kind] on [day]. */
fun calmMin(st: HabitState, kind: String, day: LocalDate, zone: ZoneId) = st.calm.filter { it.kind == kind && dayOf(it.at, zone) == day }.sumOf { it.min }

/** The next reminder of each habit that has one; skipped when it fires if the habit is done. */
fun habitEvents(s: AppState, now: Long, zone: ZoneId): List<Event> {
    val today = dayOf(now, zone)
    return s.habits.list.mapNotNull { h ->
        val m = h.remind ?: return@mapNotNull null
        (0L..7L).map { today.plusDays(it) }.firstOrNull { dueOn(h, it) && dayAt(it, m, zone) > now }?.let { Event(dayAt(it, m, zone), EventKind.HABIT, med = h.id) }
    }
}

// ---- JSON ----

private fun <T> JSONArray?.list(f: (JSONObject) -> T) = if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }
private fun JSONArray?.longs() = if (this == null) emptyList() else (0 until length()).map { getLong(it) }

fun HabitState.json(): JSONObject = JSONObject()
    .put("list", JSONArray(list.map { JSONObject().put("id", it.id).put("n", it.name).put("e", it.emoji).put("g", it.goal).put("u", it.unit).put("d", JSONArray(it.days.sorted())).put("w", it.perWeek).put("r", it.remind ?: JSONObject.NULL).put("f", it.from.toString()) }))
    .put("marks", JSONArray(marks.map { JSONObject().put("h", it.habit).put("d", it.day.toString()).put("at", it.at).put("n", it.n).put("ok", it.done).put("s", it.skip) }))
    .put("full", JSONObject().apply { for ((d, at) in full) put(d.toString(), at) })
    .put("quits", JSONArray(quits.map { JSONObject().put("id", it.id).put("n", it.name).put("e", it.emoji).put("at", it.start).put("l", it.limit).put("u", it.usual).put("p", it.price).put("x", JSONArray(it.uses)) }))
    .put("moods", JSONArray(moods.map { JSONObject().put("at", it.at).put("m", it.mood).put("t", it.note) }))
    .put("thanks", JSONArray(thanks.map { JSONObject().put("d", it.day.toString()).put("t", JSONArray(it.things)) }))
    .put("calm", JSONArray(calm.map { JSONObject().put("at", it.at).put("k", it.kind).put("m", it.min) }))
    .put("timer", timer?.let { JSONObject().put("k", it.kind).put("e", it.end).put("m", it.min) } ?: JSONObject.NULL)

fun parseHabits(o: JSONObject?): HabitState = if (o == null) HabitState() else HabitState(
    o.optJSONArray("list").list { Habit(it.getLong("id"), it.getString("n"), it.optString("e"), it.optInt("g"), it.optString("u"), it.optJSONArray("d").longs().map { d -> d.toInt() }.toSet(), it.optInt("w"),
        if (it.isNull("r")) null else it.getInt("r"), LocalDate.parse(it.getString("f"))) },
    o.optJSONArray("marks").list { Mark(it.getLong("h"), LocalDate.parse(it.getString("d")), it.getLong("at"), it.optInt("n"), it.optBoolean("ok"), it.optBoolean("s")) },
    o.optJSONObject("full")?.let { f -> f.keys().asSequence().associate { LocalDate.parse(it) to f.getLong(it) } } ?: emptyMap(),
    o.optJSONArray("quits").list { Quit(it.getLong("id"), it.getString("n"), it.optString("e"), it.getLong("at"), it.optInt("l"), it.optInt("u"), it.optDouble("p", 0.0), it.optJSONArray("x").longs()) },
    o.optJSONArray("moods").list { MoodLog(it.getLong("at"), it.getInt("m"), it.optString("t")) },
    o.optJSONArray("thanks").list { t -> Thanks(LocalDate.parse(t.getString("d")), t.getJSONArray("t").let { a -> (0 until a.length()).map { a.getString(it) } }) },
    o.optJSONArray("calm").list { CalmLog(it.getLong("at"), it.getString("k"), it.getInt("m")) },
    o.optJSONObject("timer")?.let { CalmTimer(it.getString("k"), it.getLong("e"), it.getInt("m")) })
