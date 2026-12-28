package com.cavylife

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** REFRESH is silent: it only redraws the live notification and widgets (stage change, window end). */
/** REST: the workout rest timer ended (always on while working out). */
enum class EventKind { START_REMINDER, GOAL_REACHED, STAGE, WATER, WINDOW_CLOSING, ELECTROLYTES, REFRESH, WEIGH, REST, MED, GLUCOSE, WATCH_HOUR, WEEKLY, READ, HABIT, TIMER, TASK } // WATCH_HOUR: hourly fasting time for the watch

/** [med] and [due]: which medicine dose a MED event is for; [med] is also the habit of a HABIT event and the task of a TASK one. */
data class Event(val at: Long, val kind: EventKind, val stage: Stage? = null, val med: Long? = null, val due: Long? = null)

private const val MIN = 60_000L
private const val HOUR = 60 * MIN

// Wall-clock time, so clock-change days (23 or 25 hours) still give the right hour.
fun dayAt(d: LocalDate, minute: Int, zone: ZoneId) =
    d.atTime(LocalTime.of(minute / 60 % 24, minute % 60)).atZone(zone).toInstant().toEpochMilli() + (minute / 1440) * 1440 * MIN

/** Reminder hours must span at least 2 hours, or water reminders could never fit. */
fun validAwake(fromMin: Int, toMin: Int) = toMin - fromMin >= 120

/** [at] is inside the reminder hours (Me > Notifications: "Reminders between X and Y"). */
fun inReminderHours(s: AppState, at: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Boolean {
    val t = java.time.Instant.ofEpochMilli(at).atZone(zone)
    return (t.hour * 60 + t.minute) in s.settings.awakeFromMin until s.settings.awakeToMin
}

/** Every upcoming notification after [now] for the enabled kinds, soonest first. Pure: same state → same list. */
fun nextEvents(s: AppState, now: Long, zone: ZoneId): List<Event> {
    val n = s.settings.notif
    val out = mutableListOf<Event>()
    val f = s.activeFast
    if (f != null) {
        for (st in Stage.entries.drop(1)) out += Event(f.start + st.fromMin * MIN, if (n.stages || n.watchFast) EventKind.STAGE else EventKind.REFRESH, st)
        out += Event(f.start + f.goalMin * MIN, EventKind.REFRESH)
        if (n.goalReached || n.watchFast || n.watchMilestones) out += Event(f.start + f.goalMin * MIN, EventKind.GOAL_REACHED)
        if (n.watchFast) out += Event(f.start + ((now - f.start) / HOUR + 1) * HOUR, EventKind.WATCH_HOUR)
        if (n.electrolytes) {
            var e = f.start + 24 * HOUR
            while (e <= now) e += 12 * HOUR
            out += Event(e, EventKind.ELECTROLYTES)
        }
    } else {
        val last = s.fasts.filter { it.end != null }.maxByOrNull { it.end!! }
        last?.let { windowEnd(it, s.goalMin, s.meals) }?.let {
            if (n.windowClosing) out += Event(it - 30 * MIN, EventKind.WINDOW_CLOSING)
            out += Event(it, EventKind.REFRESH)
        }
        val p = s.profile
        if (n.startReminder && p != null) {
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val t = dayAt(today, p.usualStartMin, zone)
            out += Event(if (t > now) t else dayAt(today.plusDays(1), p.usualStartMin, zone), EventKind.START_REMINDER)
        }
    }
    if (n.water && s.has(Module.WATER)) out += Event(nextWater(s, now, zone), EventKind.WATER)
    if (n.weigh && s.profile != null && s.has(Module.BODY)) {
        // Monday at wake-up time; skipped when it fires if a weight was logged in the last 3 days.
        var d = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        while (d.dayOfWeek != java.time.DayOfWeek.MONDAY || dayAt(d, s.settings.awakeFromMin, zone) <= now) d = d.plusDays(1)
        out += Event(dayAt(d, s.settings.awakeFromMin, zone), EventKind.WEIGH)
    }
    if (n.weekly && s.profile != null) {
        // Sunday at 19:00 (earlier if your day ends before 19:30): the week report.
        val at = minOf(19 * 60, s.settings.awakeToMin - 30)
        var d = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        while (d.dayOfWeek != java.time.DayOfWeek.SUNDAY || dayAt(d, at, zone) <= now) d = d.plusDays(1)
        out += Event(dayAt(d, at, zone), EventKind.WEEKLY)
    }
    if (n.reading && s.profile != null && s.has(Module.READING)) { // skipped when it fires if today's goal is met
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val t = dayAt(today, s.settings.readRemindMin, zone)
        out += Event(if (t > now) t else dayAt(today.plusDays(1), s.settings.readRemindMin, zone), EventKind.READ)
    }
    if (s.has(Module.HABITS)) {
        out += habitEvents(s, now, zone)
        s.habits.timer?.let { out += Event(it.end, EventKind.TIMER) }
    }
    if (s.has(Module.TASKS)) out += taskEvents(s, now, zone)
    if (s.activeWorkout != null && s.restUntil > 0) out += Event(s.restUntil, EventKind.REST)
    if (s.has(Module.MEDICINE)) out += nextMedEvents(s, now, zone)
    nextGlucoseCheck(s, now, zone)?.let { out += Event(it, EventKind.GLUCOSE) } // diabetic mode check reminders
    return out.filter { it.at > now }.sortedBy { it.at }
}

/** Water stops 2 h before bed so the night is not broken by trips to the toilet (at least 1 h of the day stays for drinking). */
fun waterEndMin(s: AppState) = (s.settings.awakeToMin - 120).coerceAtLeast(s.settings.awakeFromMin + 60)

/** In the last 2 h before bed: time for small sips only. */
fun lateForWater(s: AppState, now: Long, zone: ZoneId): Boolean {
    val m = Instant.ofEpochMilli(now).atZone(zone).let { it.hour * 60 + it.minute }
    return m >= waterEndMin(s) && m < s.settings.awakeToMin
}

/** 2 h after the last drink (or after waking up), until 2 h before bed. Whether to actually remind is decided when it fires. */
private fun nextWater(s: AppState, now: Long, zone: ZoneId): Long {
    val from = s.settings.awakeFromMin
    val to = waterEndMin(s)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val wake = dayAt(today, from, zone)
    var next = maxOf(s.drinks.maxOfOrNull { it.at } ?: 0L, wake) + 2 * HOUR
    while (next <= now) next += 2 * HOUR
    val nextDay = Instant.ofEpochMilli(next).atZone(zone).toLocalDate()
    val minute = Instant.ofEpochMilli(next).atZone(zone).let { it.hour * 60 + it.minute }
    if (nextDay != today || minute >= to) return dayAt(today.plusDays(1), from, zone) + 2 * HOUR
    return next
}
