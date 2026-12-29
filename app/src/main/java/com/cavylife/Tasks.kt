package com.cavylife

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

// ---- Tasks: lists to tick off, like Google Tasks (own order, details, subtasks, star, optional date, time and repeat) ----

/**
 * [day] and [min] (minute of that day) are optional. [rep]: "" = once, "d" daily, "b" Monday to Friday, "w" weekly, "m31" monthly on the 31st
 * (or the month's last day), "y29" yearly on the 29th. [parent]: a subtask of that task. [from]: the repeating task this one came after.
 * [snooze]: the reminder comes again then. [changed]: last edited then (0 = not since it was made, which its id tells).
 */
data class Task(val id: Long, val list: Long, val name: String, val note: String = "", val day: LocalDate? = null, val min: Int? = null, val rep: String = "",
                val star: Boolean = false, val done: Long? = null, val parent: Long? = null, val from: Long? = null, val snooze: Long? = null, val changed: Long = 0)

/** [name] empty = "My tasks" in the app's language. */
data class TaskList(val id: Long, val name: String)

/** [items] is in your own order. [at]: the list on screen, or [STARRED], [TODAY] or [RECENT]. [past]: ticked tasks since deleted (id, when): their carrots stay. */
data class TaskState(val lists: List<TaskList> = listOf(TaskList(1, "")), val items: List<Task> = emptyList(), val at: Long = 1, val past: List<Pair<Long, Long>> = emptyList())

const val STARRED = -1L
const val TODAY = -2L
const val RECENT = -3L
/** A ticked task stays in its place, crossed out, this long: a second tap brings it back. */
const val TICK_MS = 5_000L

private fun dayOf(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

fun TaskState.task(id: Long?) = items.firstOrNull { it.id == id }
fun TaskState.subs(id: Long) = items.filter { it.parent == id }
/** The list new tasks go to when the page shows [view]. */
fun TaskState.target(view: Long = at) = lists.firstOrNull { it.id == view } ?: lists.first()
fun TaskState.newId(now: Long) = maxOf(now, (items.maxOfOrNull { it.id } ?: 0) + 1)
fun late(t: Task, today: LocalDate) = t.done == null && t.day != null && t.day.isBefore(today)

/** [new] with the time on what was edited in it. Ticking is no edit: the row would jump away from the finger. */
fun stamped(old: TaskState, new: TaskState, now: Long): TaskState {
    val by = old.items.associateBy { it.id }
    return new.copy(items = new.items.map { t -> val o = by[t.id]; if (o != null && o != t && o.done == t.done) t.copy(changed = now) else t })
}

/** The tasks (not subtasks) of a list, of all by last change (a subtask counts for its task), of the starred ones or of today with what is late; those just ticked still show. */
fun open(st: TaskState, view: Long, now: Long, today: LocalDate): List<Task> {
    val l = st.items.filter { it.parent == null && (it.done == null || it.done > now - TICK_MS) }
    return when (view) {
        STARRED -> l.filter { it.star }
        TODAY -> l.filter { it.day != null && !it.day.isAfter(today) }.sortedWith(compareBy({ it.day }, { it.min ?: -1 }))
        RECENT -> { val at = st.items.groupingBy { it.parent ?: it.id }.fold(0L) { a, t -> maxOf(a, t.id, t.changed) }; l.sortedByDescending { at[it.id] } }
        else -> l.filter { it.list == view }
    }
}

/** For the Home card: today and late, then starred, then the list last used. */
fun first(st: TaskState, now: Long, today: LocalDate, n: Int) = (open(st, TODAY, now, today) + open(st, STARRED, now, today) + open(st, st.target().id, now, today)).distinctBy { it.id }.take(n)

/** Ticked tasks of a list (all lists for starred and today), the latest first. */
fun completed(st: TaskState, view: Long, now: Long) = st.items.filter { it.parent == null && it.done != null && it.done <= now - TICK_MS && (view < 0 || it.list == view) }.sortedByDescending { it.done }

/** The next date of a repeating task: after its own date and after today. */
fun nextDay(rep: String, day: LocalDate, today: LocalDate): LocalDate {
    val after = maxOf(day, today)
    val dom = rep.drop(1).toIntOrNull() ?: day.dayOfMonth
    fun on(m: YearMonth) = m.atDay(minOf(dom, m.lengthOfMonth()))
    return when (rep.first()) {
        'd' -> after.plusDays(1)
        'b' -> generateSequence(after.plusDays(1)) { it.plusDays(1) }.first { it.dayOfWeek < DayOfWeek.SATURDAY }
        'w' -> generateSequence(day.plusWeeks(1)) { it.plusWeeks(1) }.first { it.isAfter(after) }
        'm' -> generateSequence(1L) { it + 1 }.map { on(YearMonth.from(day).plusMonths(it)) }.first { it.isAfter(after) }
        else -> generateSequence(1L) { it + 1 }.map { on(YearMonth.from(day).plusYears(it)) }.first { it.isAfter(after) }
    }
}

/** Ticks a task (and its open subtasks) or brings it back. A repeating one leaves its next one behind; bringing it back takes that away again. */
fun tick(st: TaskState, id: Long, now: Long, zone: ZoneId): TaskState {
    val t = st.task(id) ?: return st
    if (t.done != null) {
        val next = st.items.firstOrNull { it.from == id && it.done == null }
        val gone = if (next == null) emptySet() else st.subs(next.id).map { it.id }.toSet() + next.id
        // Subtasks closed together with it (same moment) open again; so does the task above, else the subtask would be hidden in a done one.
        return st.copy(items = st.items.filter { it.id !in gone }.map {
            when {
                it.id == id -> it.copy(done = null, rep = next?.rep ?: it.rep)
                it.parent == id && it.done == t.done || it.id == t.parent && it.done != null -> it.copy(done = null)
                else -> it
            } })
    }
    val closed = st.items.map { if (it.id == id) it.copy(done = now, rep = "", snooze = null) else if (it.parent == id && it.done == null) it.copy(done = now) else it }
    if (t.rep.isEmpty() || t.day == null) return st.copy(items = closed)
    val new = st.newId(now)
    val next = t.copy(id = new, day = nextDay(t.rep, t.day, dayOf(now, zone)), from = id, snooze = null)
    val subs = st.subs(id).mapIndexed { i, x -> x.copy(id = new + 1 + i, parent = new, done = null) }
    return st.copy(items = closed.flatMap { if (it.id == id) listOf(next) + subs + it else listOf(it) })
}

/** Adds [t] on top of its list, or a subtask at the end of its task's. */
fun addTask(st: TaskState, t: Task, now: Long): TaskState = t.copy(id = st.newId(now)).let { x -> st.copy(items = if (x.parent == null) listOf(x) + st.items else st.items + x) }

/** Deletes tasks with their subtasks; what was ticked keeps its carrots. */
fun deleteTasks(st: TaskState, ids: Set<Long>): TaskState {
    val (gone, rest) = st.items.partition { it.id in ids || it.parent in ids }
    return st.copy(items = rest, past = st.past + gone.filter { it.parent == null && it.done != null }.map { it.id to it.done!! })
}

/** Undo of a delete: [old] is the state before it. Anything changed meanwhile stays. */
fun restore(st: TaskState, old: TaskState, ids: Set<Long>): TaskState {
    val back = old.items.filter { (it.id in ids || it.parent in ids) && st.task(it.id) == null }
    val at = old.items.withIndex().associate { it.value.id to it.index }
    // New tasks (not known then) stay on top, where they were put.
    return st.copy(items = (st.items + back).sortedBy { at[it.id] ?: -1 }, past = st.past.filter { p -> back.none { it.id == p.first } })
}

/** Deletes a list and what is in it; the last one is only emptied. */
fun deleteList(st: TaskState, id: Long): TaskState {
    val x = deleteTasks(st, st.items.filter { it.list == id }.map { it.id }.toSet())
    val lists = x.lists.filter { it.id != id }.ifEmpty { listOf(TaskList(1, "")) }
    return x.copy(lists = lists, at = if (x.at == id) lists.first().id else x.at)
}

/** Puts the tasks named in [order] in that order, in the places they already take; the others don't move. */
fun reorder(st: TaskState, order: List<Long>): TaskState {
    val by = st.items.associateBy { it.id }
    val next = order.mapNotNull { by[it] }.iterator(); val set = order.toSet()
    return st.copy(items = st.items.map { if (it.id in set && next.hasNext()) next.next() else it })
}

/** Moves a task with its subtasks to another list. */
fun moveTask(st: TaskState, id: Long, list: Long) = st.copy(items = st.items.map { if (it.id == id || it.parent == id) it.copy(list = list) else it })

/** Carrots and XP: 1 for each task ticked (not subtasks), at most 5 a day: id and when. */
const val TASK_MAX = 5
fun paidTasks(st: TaskState, zone: ZoneId): List<Pair<Long, Long>> =
    (st.items.filter { it.parent == null && it.done != null }.map { it.id to it.done!! } + st.past).groupBy { dayOf(it.second, zone) }.values.flatMap { l -> l.sortedBy { it.second }.take(TASK_MAX) }

/** Reminders: only tasks with a time, or snoozed. */
fun taskEvents(s: AppState, now: Long, zone: ZoneId): List<Event> = s.tasks.items.filter { it.done == null }.mapNotNull { t ->
    val at = t.snooze?.takeIf { it > now } ?: if (t.day != null && t.min != null) dayAt(t.day, t.min, zone) else return@mapNotNull null
    if (at > now) Event(at, EventKind.TASK, med = t.id) else null
}

/** The tasks as text to send: [day] writes a date. */
fun taskText(title: String, l: List<Task>, st: TaskState, day: (Task) -> String): String = title + "\n" + l.filter { it.done == null }.joinToString("\n") { t ->
    fun line(x: Task) = "☐ " + x.name + day(x).let { if (it.isEmpty()) "" else " ($it)" } + if (x.note.isBlank()) "" else "\n   " + x.note.trim().replace("\n", "\n   ")
    (listOf(line(t)) + st.subs(t.id).filter { it.done == null }.map { "   " + line(it).replace("\n", "\n   ") }).joinToString("\n")
}

// ---- "pay the rent tomorrow at 10": the date and time in what was typed, Portuguese and English ----

/** [name]: the text without the date. */
data class TypedTask(val name: String, val day: LocalDate? = null, val min: Int? = null)

private const val PRE = "(?:\\b(?:para|no|na|em|a|on|for|by|this|este|esta|next|proxim[oa]|ate)\\s+){0,3}"
private val WEEKDAYS = listOf("segunda|monday", "terca|tuesday", "quarta|wednesday", "quinta|thursday", "sexta|friday", "sabado|saturday", "domingo|sunday")
private val MONTHS = listOf("janeiro|january", "fevereiro|february", "marco|march", "abril|april", "maio|may", "junho|june", "julho|july", "agosto|august", "setembro|september", "outubro|october", "novembro|november", "dezembro|december")
private val MONTH = MONTHS.joinToString("|")
private val IN_DAYS = Regex("\\b(?:daqui a|dentro de|em|in)\\s+(\\d{1,3})\\s+(dias?|days?|semanas?|weeks?)\\b")
private val SOON = Regex("$PRE\\b(depois de amanha|day after tomorrow|amanha|tomorrow|hoje|today)\\b")
private val DAY_MONTH = Regex("$PRE\\b(?:dia\\s+)?(\\d{1,2})(?:\\s+de\\s+|\\s+)($MONTH)\\b(?:\\s+(?:de\\s+)?(\\d{4})\\b)?")
private val MONTH_DAY = Regex("$PRE\\b($MONTH)\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b(?!\\s*[:h])(?:,?\\s+(\\d{4})\\b)?")
private val SLASH = Regex("$PRE\\b(?:dia\\s+)?(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}))?\\b(?!/)")
private val FRACTIONS = setOf("1/2", "1/3", "2/3", "1/4", "3/4")
private val ON_DAY = Regex("$PRE\\bdia\\s+(\\d{1,2})\\b")
// "segunda", "quarta"... also mean second, fourth: only with "-feira", after "na", "próxima"..., or as the last word.
private val WEEKDAY = Regex("((?:\\b(?:para|no|na|a|on|this|este|esta|next|proxim[oa]|ate)\\s+)*)\\b(${WEEKDAYS.joinToString("|")})(-feira|\\s+feira)?\\b")
private val NOON = Regex("\\b(?:ao\\s+|at\\s+)?(meio-dia|meio dia|noon)\\b|\\b(?:a\\s+|at\\s+)(meia-noite|meia noite|midnight)\\b")
private val AMPM = Regex("\\b(?:at\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)\\b")
private val CLOCK = Regex("\\b(?:(?:as|a|at|pelas)\\s+)?([01]?\\d|2[0-3])(?::([0-5]\\d)|h([0-5]\\d)?)(?:\\s*(?:horas|h))?\\b")
private val AT = Regex("\\b(?:as|at|pelas)\\s+([01]?\\d|2[0-3])(?:\\s*horas?)?\\b(?!\\s*[%€$/,.:]?\\d)")

/** Finds a date and a time in [text]; a time alone means its next moment. Nothing sure: the text as it is. */
fun typedTask(text: String, now: Long, zone: ZoneId): TypedTask {
    val raw = Normalizer.normalize(text.trim(), Normalizer.Form.NFC)
    // Without accents but letter for letter, so places in one are places in the other.
    val n = String(CharArray(raw.length) { i -> norm(raw[i].toString()).singleOrNull() ?: raw[i] })
    val today = dayOf(now, zone)
    val cuts = mutableListOf<IntRange>()
    fun free(m: MatchResult) = cuts.none { it.first <= m.range.last && m.range.first <= it.last }
    fun month(w: String) = MONTHS.indexOfFirst { w in it.split("|") } + 1
    fun date(d: Int, m: Int, y: Int?): LocalDate? = runCatching {
        if (y != null) LocalDate.of(y, m, d) else LocalDate.of(today.year, m, d).let { if (it.isBefore(today)) it.plusYears(1) else it } }.getOrNull()

    var day: LocalDate? = null
    fun take(r: Regex, f: (MatchResult) -> LocalDate?) { if (day == null) for (m in r.findAll(n)) { val d = f(m) ?: continue; day = d; cuts += m.range; break } }
    fun MatchResult.g(i: Int) = groupValues[i]
    take(IN_DAYS) { m -> m.g(1).toLong().let { if (m.g(2)[0] in "sw") today.plusWeeks(it) else today.plusDays(it) } }
    take(SOON) { m -> when (m.g(1)) { "hoje", "today" -> today; "amanha", "tomorrow" -> today.plusDays(1); else -> today.plusDays(2) } }
    take(DAY_MONTH) { m -> date(m.g(1).toInt(), month(m.g(2)), m.g(3).toIntOrNull()) }
    take(MONTH_DAY) { m -> date(m.g(2).toInt(), month(m.g(1)), m.g(3).toIntOrNull()) }
    // "1/2 dose" is a fraction; "dia 1/2" is not.
    take(SLASH) { m -> if (m.value in FRACTIONS) null else date(m.g(1).toInt(), m.g(2).toInt(), m.g(3).toIntOrNull()) }
    take(ON_DAY) { m -> val d = m.g(1).toInt(); if (d !in 1..31) null else generateSequence(YearMonth.from(today)) { it.plusMonths(1) }.filter { it.lengthOfMonth() >= d }.map { it.atDay(d) }.first { !it.isBefore(today) } }

    var min: Int? = null
    fun time(r: Regex, f: (MatchResult) -> Int?) { if (min == null) for (m in r.findAll(n)) { if (!free(m)) continue; val t = f(m) ?: continue; min = t; cuts += m.range; break } }
    time(NOON) { m -> if (m.g(1).isNotEmpty()) 12 * 60 else 0 }
    time(AMPM) { m -> val h = m.g(1).toInt(); val x = m.g(2).ifEmpty { "0" }.toInt(); if (h !in 1..12 || x > 59) null else (h % 12 + if (m.g(3) == "pm") 12 else 0) * 60 + x }
    time(CLOCK) { m -> m.g(1).toInt() * 60 + (m.g(2) + m.g(3)).ifEmpty { "0" }.toInt() }
    // "as 10 maçãs" without the accent is not a time, unless it ends there.
    time(AT) { m -> if (n[m.range.first] == 'a' && n[m.range.first + 1] == 's' && raw[m.range.first] in "aA" && n.drop(m.range.last + 1).any { it.isLetterOrDigit() }) null else m.g(1).toInt() * 60 }

    // After the time is known: "ligar ao Rui sexta às 10" has its weekday last too.
    take(WEEKDAY) { m ->
        val i = WEEKDAYS.indexOfFirst { m.g(2) in it.split("|") }
        val sure = i >= 5 || m.g(3).isNotEmpty() || m.g(2).endsWith("day") || m.g(1).split(Regex("\\s+")).any { it.isNotEmpty() && it != "a" } ||
            n.indices.none { k -> k > m.range.last && n[k].isLetterOrDigit() && cuts.none { k in it } }
        if (!sure || !free(m)) null else (1L..7L).map { today.plusDays(it) }.first { it.dayOfWeek.value == i + 1 }
    }
    if (day == null && min != null) day = if (LocalTime.of(min!! / 60, min!! % 60).isAfter(Instant.ofEpochMilli(now).atZone(zone).toLocalTime())) today else today.plusDays(1)
    if (day == null) return TypedTask(raw)
    val rest = raw.filterIndexed { i, _ -> cuts.none { i in it } }.replace(Regex("\\s+"), " ").trim(' ', ',', '-', '·')
    return if (rest.isEmpty()) TypedTask(raw) else TypedTask(rest, day, min)
}

// ---- JSON ----

fun TaskState.json(): JSONObject = JSONObject().put("at", at)
    .put("lists", JSONArray(lists.map { JSONObject().put("id", it.id).put("n", it.name) }))
    .put("items", JSONArray(items.map { t -> JSONObject().put("id", t.id).put("l", t.list).put("n", t.name).apply {
        if (t.note.isNotEmpty()) put("t", t.note); t.day?.let { put("d", it.toString()) }; t.min?.let { put("m", it) }; if (t.rep.isNotEmpty()) put("r", t.rep)
        if (t.star) put("s", true); t.done?.let { put("ok", it) }; t.parent?.let { put("p", it) }; t.from?.let { put("f", it) }; t.snooze?.let { put("z", it) }; if (t.changed > 0) put("c", t.changed) } }))
    .put("past", JSONArray(past.map { JSONArray(listOf(it.first, it.second)) }))

fun parseTasks(o: JSONObject?): TaskState {
    if (o == null) return TaskState()
    fun JSONObject.long(k: String) = if (has(k)) getLong(k) else null
    fun <T> arr(k: String, f: (JSONArray, Int) -> T) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { f(a, it) } } ?: emptyList()
    return TaskState(arr("lists") { a, i -> a.getJSONObject(i).let { TaskList(it.getLong("id"), it.optString("n")) } }.ifEmpty { TaskState().lists },
        arr("items") { a, i -> a.getJSONObject(i).let { Task(it.getLong("id"), it.getLong("l"), it.getString("n"), it.optString("t"), it.optString("d").ifEmpty { null }?.let(LocalDate::parse),
            if (it.has("m")) it.getInt("m") else null, it.optString("r"), it.optBoolean("s"), it.long("ok"), it.long("p"), it.long("f"), it.long("z"), it.optLong("c")) } },
        o.optLong("at", 1), arr("past") { a, i -> a.getJSONArray(i).let { it.getLong(0) to it.getLong(1) } })
}
