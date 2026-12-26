package com.cavylife

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

// ---- The workout history page: list (search + type), calendar, and stats per week/month vs the one before ----

/** Kinds for the history filter, in the chips' order. */
enum class LogKind { ALL, GYM, COUPLES, CARDIO, STAIRS, OTHER }

fun logKind(w: Workout): LogKind = when {
    w.partner != null -> LogKind.COUPLES
    w.activity == Activity.WEIGHTS -> LogKind.GYM
    w.activity == Activity.STAIRS -> LogKind.STAIRS
    w.activity in setOf(Activity.WALK, Activity.RUN, Activity.BIKE, Activity.SWIM, Activity.HIIT) -> LogKind.CARDIO
    else -> LogKind.OTHER
}

/** The workout's title or any of its exercises (names given by [exName]) contains [q] (case and accents ignored). */
fun matchesLog(w: Workout, q: String, title: String, exName: (String) -> String?): Boolean {
    if (q.isBlank()) return true
    fun norm(x: String) = java.text.Normalizer.normalize(x.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
    val n = norm(q.trim())
    return norm(title).contains(n) || w.steps.any { st -> exName(st.exId)?.let { norm(it).contains(n) } == true }
}

/** Totals for a period: workouts, minutes, lifted (kg × reps), working sets, and working sets per main muscle. */
data class PeriodStats(val workouts: Int, val minutes: Int, val lifted: Double, val sets: Int, val muscleSets: Map<String, Int>)

fun periodStats(ws: List<Workout>, from: Long, to: Long, muscleOf: (String) -> String?): PeriodStats {
    val inside = ws.filter { it.end != null && it.counts() && it.start in from until to }
    val work = inside.flatMap { w -> w.steps.filter { it.kind == "main" && !it.timed }.map { st -> st to st.sets.filter { it.done && !it.warm } } }
    return PeriodStats(
        workouts = inside.size,
        minutes = inside.sumOf { durationMin(it, 0) },
        lifted = work.sumOf { (_, sets) -> sets.sumOf { it.kg * it.reps } },
        sets = work.sumOf { it.second.size },
        muscleSets = work.mapNotNull { (st, sets) -> muscleOf(st.exId)?.let { it to sets.size } }.groupBy({ it.first }, { it.second })
            .mapValues { it.value.sum() }.filterValues { it > 0 },
    )
}

/** List / calendar / stats switcher at the top of the history page. */
@Composable
fun HistoryViews(s: AppState, view: Int, onView: (Int) -> Unit, onOpen: (Workout) -> Unit, list: @Composable (List<Workout>) -> Unit) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(LogKind.ALL) }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Segmented(stringArrayResource(R.array.log_views).toList(), view, onView)
        if (view == 0) {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.log_search)) })
            val names = stringArrayResource(R.array.log_kinds)
            ScrollRow { for (k in LogKind.entries) OneChip(kind == k, { kind = k }, { Text(names[k.ordinal]) }) }
        }
    }
    val all = logEntries(s)
    when (view) {
        // key: a new search or filter starts the list at the top
        0 -> androidx.compose.runtime.key(q, kind) { list(all.filter { (kind == LogKind.ALL || logKind(it) == kind) && matchesLog(it, q, workoutTitle(ctx, it)) { id -> ExDb.byId(ctx, id)?.let { e -> listOfNotNull(e.name, ExDb.ptName(ctx, e)).joinToString(" ") } } }) }
        1 -> Column(Modifier.verticalScroll(rememberScrollState())) { WorkoutCalendar(all, onOpen) }
        else -> Column(Modifier.verticalScroll(rememberScrollState())) { WorkoutStats(s) }
    }
}

/** A month of workout days (dot = workouts that day); tap a day to see and open them. Starts at the first workout's month. */
@Composable
private fun WorkoutCalendar(all: List<Workout>, onOpen: (Workout) -> Unit) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val byDay = remember(all) { all.groupBy { Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() } }
    val first = byDay.keys.minOrNull()?.let { YearMonth.from(it) } ?: YearMonth.from(today)
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var picked by remember { mutableStateOf<LocalDate?>(today) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ month = month.minusMonths(1) }, enabled = month > first) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous)) }
            Text(month.format(java.time.format.DateTimeFormatter.ofPattern("LLLL yyyy", ctx.resources.configuration.locales[0])).replaceFirstChar { it.uppercase() },
                Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            IconButton({ month = month.plusMonths(1) }, enabled = month < YearMonth.from(today)) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next)) }
        }
        Row { for (d in DayOfWeek.entries) Text(d.getDisplayName(java.time.format.TextStyle.NARROW, ctx.resources.configuration.locales[0]), Modifier.weight(1f),
            textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        val start = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        for (week in 0 until 6) {
            val days = (0 until 7).map { start.plusDays((week * 7 + it).toLong()) }
            if (days.first().isAfter(month.atEndOfMonth())) break
            Row {
                for (d in days) {
                    val inMonth = YearMonth.from(d) == month
                    val n = byDay[d]?.size ?: 0
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (n > 0 && inMonth) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background)
                        .then(if (d == picked) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)) else Modifier)
                        .clickable(enabled = inMonth) { picked = d }, contentAlignment = Alignment.Center) {
                        if (inMonth) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${d.dayOfMonth}", fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal)
                            if (n > 0) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { repeat(minOf(n, 3)) { Box(Modifier.size(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)) } }
                        }
                    }
                }
            }
        }
        picked?.let { d ->
            val list = byDay[d].orEmpty()
            Text(dayFmt().format(d), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            if (list.isEmpty()) Text(stringResource(R.string.log_no_day), color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (w in list) Card(Modifier.fillMaxWidth().clickable { onOpen(w) }) {
                Column(Modifier.padding(12.dp)) {
                    Text("${w.emoji.ifEmpty { activityEmoji(w.activity) }} ${workoutTitle(ctx, w)}".calmIf(), fontWeight = FontWeight.SemiBold)
                    Text("${fmtClock(w.start, zone)} · ${lengthText(w, 0)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** This week or month against the one before: workouts, time, lifted, sets, and sets per muscle. */
@Composable
private fun WorkoutStats(s: AppState) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    var monthly by remember { mutableStateOf(false) }
    val today = LocalDate.now(zone)
    val (from, prevFrom) = if (monthly) today.withDayOfMonth(1).let { it to it.minusMonths(1) }
        else today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { it to it.minusWeeks(1) }
    fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    val muscle = { id: String -> ExDb.byId(ctx, id)?.primary?.firstOrNull() }
    val now = periodStats(s.workouts, ms(from), ms(today.plusDays(1)), muscle)
    val before = periodStats(s.workouts, ms(prevFrom), ms(from), muscle)
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Segmented(listOf(stringResource(R.string.this_week), stringResource(R.string.log_this_month)), if (monthly) 1 else 0) { monthly = it == 1 }
        Text(stringResource(if (monthly) R.string.log_vs_month else R.string.log_vs_week), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        @Composable
        fun line(label: String, a: Double, b: Double, fmt: (Double) -> String) = Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            Text(fmt(a), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            val d = a - b
            Text(if (d == 0.0) "  =" else (if (d > 0) "  ↑ " else "  ↓ ") + fmt(kotlin.math.abs(d)), style = MaterialTheme.typography.labelLarge,
                color = if (d > 0) androidx.compose.ui.graphics.Color(0xFF4E8A4B) else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Part(null) {
            line(stringResource(R.string.log_workouts), now.workouts.toDouble(), before.workouts.toDouble()) { "${it.toInt()}" }
            line(stringResource(R.string.log_time), now.minutes.toDouble(), before.minutes.toDouble()) { fmtHm(it.toLong()) }
            line(stringResource(R.string.log_lifted), now.lifted, before.lifted) { fmtW(Math.round(it).toDouble()) }
            line(stringResource(R.string.log_sets), now.sets.toDouble(), before.sets.toDouble()) { "${it.toInt()}" }
        }
        if (now.muscleSets.isNotEmpty() || before.muscleSets.isNotEmpty()) Part(stringResource(R.string.log_sets_muscle)) {
            for (m in (now.muscleSets.keys + before.muscleSets.keys).sortedByDescending { now.muscleSets[it] ?: 0 })
                line(muscleName(ctx, m), (now.muscleSets[m] ?: 0).toDouble(), (before.muscleSets[m] ?: 0).toDouble()) { "${it.toInt()}" }
        }
    }
}
