package com.cavylife

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * One sleep session, with minutes in each stage when the watch records them (-1 = no stages).
 * [src]: 0 from Health Connect, 1 typed or edited by you (wins over Health Connect), 2 a night you deleted (hides it).
 */
data class Sleep(val start: Long, val end: Long, val deep: Int = -1, val rem: Int = -1, val light: Int = -1, val awake: Int = -1, val src: Int = 0) {
    val staged get() = deep >= 0
    /** Minutes asleep: the stages without awake time, or the whole session when there are no stages. */
    val asleep get() = if (staged) deep + rem + light else ((end - start) / 60_000).toInt()
}

/**
 * A sleep day: total minutes asleep (naps included), and when the main sleep began and ended. When any piece had
 * stages, [deep], [rem], [light] and [awake] add up those pieces (else -1).
 */
data class Night(val date: LocalDate, val minutes: Int, val bed: Long, val wake: Long,
                 val deep: Int = -1, val rem: Int = -1, val light: Int = -1, val awake: Int = -1)

/**
 * Sleep days: pieces less than 2 hours apart join into one sleep first (watches split a night at midnight), then each
 * sleep counts on the day it ended, naps and day sleep included (night shifts work too). Bed and wake come from the
 * longest sleep of the day. Days with no sleep data simply have no entry, so they never pull an average down.
 */
fun nights(sleeps: List<Sleep>, zone: ZoneId): List<Night> {
    class Block(val start: Long, var end: Long, val parts: MutableList<Sleep>)
    val blocks = mutableListOf<Block>()
    for (p in sleeps.filter { it.end > it.start && it.src != 2 }.sortedBy { it.start }) {
        val b = blocks.lastOrNull()
        if (b != null && p.start - b.end < 2 * 3_600_000L) { b.end = maxOf(b.end, p.end); b.parts += p }
        else blocks += Block(p.start, p.end, mutableListOf(p))
    }
    return blocks.groupBy { Instant.ofEpochMilli(it.end).atZone(zone).toLocalDate() }
        .map { (d, l) ->
            val main = l.maxBy { it.end - it.start }
            val parts = l.flatMap { onePerOverlap(it.parts) }
            val st = parts.filter { it.staged }
            fun sum(f: (Sleep) -> Int) = if (st.isEmpty()) -1 else st.sumOf(f)
            Night(d, parts.sumOf { it.asleep }, main.start, main.end, sum { it.deep }, sum { it.rem }, sum { it.light }, sum { it.awake })
        }
        .sortedBy { it.date }
}

/**
 * Records that overlap are the same sleep written twice (two apps, or a half-synced night next to the full one):
 * keep one of each overlapping group, the one with stages, else the longest, so no minute counts twice.
 */
fun onePerOverlap(parts: List<Sleep>): List<Sleep> {
    val groups = mutableListOf<MutableList<Sleep>>()
    var end = Long.MIN_VALUE
    for (p in parts.sortedBy { it.start }) {
        if (groups.isEmpty() || p.start >= end) { groups += mutableListOf(p); end = p.end } else { groups.last() += p; end = maxOf(end, p.end) }
    }
    return groups.map { g -> g.maxWith(compareBy<Sleep>({ it.staged }, { it.end - it.start })) }
}

/** Last night, if you woke up today. */
fun lastNight(sleeps: List<Sleep>, now: Long, zone: ZoneId): Night? =
    nights(sleeps, zone).lastOrNull { it.date == Instant.ofEpochMilli(now).atZone(zone).toLocalDate() }

/** Average minutes over the last 7 nights with data. */
fun sleepAverage(sleeps: List<Sleep>, now: Long, zone: ZoneId): Int? {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return nights(sleeps, zone).filter { it.date > today.minusDays(7) && it.date <= today }.map { it.minutes }.takeIf { it.isNotEmpty() }?.average()?.toInt()
}

/**
 * Under 6 hours last night. Sleep restriction raises hunger (about 250 kcal more a day, Zhu 2019 meta-analysis) and
 * lowers the quality of multi-joint lifts (Knowles 2018), so the app starts easier and warns during a fast.
 */
fun shortNight(sleeps: List<Sleep>, now: Long, zone: ZoneId) = lastNight(sleeps, now, zone)?.let { it.minutes in 1 until 360 } == true

/**
 * Sleep quality 0-100 (null = nothing to go on). From stages: time asleep (40, full at 7.5 h), efficiency asleep / in bed
 * (20, from 80 % to 95 %), deep sleep (20, full at 15 % of sleep) and REM (20, full at 20 %), common healthy ranges
 * (Ohayon 2004; National Sleep Foundation 2017). A morning [rating] 1-5 counts 0-100 and is averaged with it.
 */
fun sleepScore(n: Night, rating: Int?): Int? {
    val stages = if (n.deep < 0 || n.minutes <= 0) null else {
        val asleep = n.minutes.toDouble()
        val dur = minOf(asleep / 450, 1.0) * 40
        val eff = ((asleep / (asleep + n.awake) - 0.80) / 0.15).coerceIn(0.0, 1.0) * 20
        val deep = minOf(n.deep / asleep / 0.15, 1.0) * 20
        val rem = minOf(n.rem / asleep / 0.20, 1.0) * 20
        dur + eff + deep + rem
    }
    val parts = listOfNotNull(stages, rating?.let { (it - 1) * 25.0 })
    return if (parts.isEmpty()) null else kotlin.math.round(parts.average()).toInt()
}

/** The score of [n] with its morning rating (ratings are kept by wake-up date). */
fun nightScore(s: AppState, n: Night) = sleepScore(n, s.sleepRatings[n.date.toString()])

/** A short (under 6 h) or poor (score under 50) night: workouts start easier and a hunger heads-up shows. */
fun poorNight(s: AppState, now: Long, zone: ZoneId): Boolean {
    val n = lastNight(s.sleeps, now, zone) ?: return false
    return n.minutes in 1 until 360 || (nightScore(s, n) ?: 100) < 50
}

/**
 * What Health Connect has from [from] on replaces what was stored there (a record it rewrote or deleted, e.g. a night
 * saved half-synced, goes away); older sessions stay. Only the last 120 days are kept.
 */
fun mergeSleeps(old: List<Sleep>, found: List<Sleep>, now: Long, from: Long = Long.MIN_VALUE): List<Sleep> {
    val mine = old.filter { it.src != 0 } // your own nights and deletions stay, and Health Connect may not write over them
    val hc = found.filter { f -> mine.none { overlaps(it, f.start, f.end) } }
    return (old.filter { it.start < from || it.src != 0 }.associateBy { it.start to it.src } + hc.associateBy { it.start to 0 }).values
        .filter { now - it.end < 120 * 86_400_000L }.sortedBy { it.start }
}

private fun overlaps(a: Sleep, start: Long, end: Long) = a.start < end && start < a.end

/** Why a typed night can't be saved, or null: it must end by now, after it starts, and last at most 24 h. */
fun nightError(start: Long, end: Long, now: Long): EditError? = when {
    end > now -> EditError.START_IN_FUTURE
    end <= start || end - start > 24 * 3_600_000L -> EditError.END_BEFORE_START
    else -> null
}

/** Your own sleep from [start] to [end]; it replaces whatever it overlaps and, when editing, the night [old] (bed to wake). */
fun withNight(sleeps: List<Sleep>, old: Night?, start: Long, end: Long): List<Sleep> =
    sleeps.filterNot { overlaps(it, start, end) || (old != null && overlaps(it, old.bed, old.wake)) } + Sleep(start, end, src = 1) +
        listOfNotNull(old?.let { Sleep(it.bed, it.wake, src = 2) }) // the old times stay hidden, so a trimmed bit can't come back

/** Delete a night: its records go, and a marker keeps Health Connect from bringing it back. */
fun withoutNight(sleeps: List<Sleep>, n: Night): List<Sleep> = sleeps.filterNot { overlaps(it, n.bed, n.wake) } + Sleep(n.bed, n.wake, src = 2)
