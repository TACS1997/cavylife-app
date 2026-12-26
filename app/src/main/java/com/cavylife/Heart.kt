package com.cavylife

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

// =====================================================================================
// Heart & stress (opt-in module): heart rate from Health Connect (Notify for Mi Band, Mi Fitness, Zepp... write it there),
// kept as 30-minute averages per day. Stress is an estimate, never a medical number:
//  - from HRV (RMSSD) when the watch writes it: lower than your own 2-week normal = more stressed;
//  - otherwise from heart rate above your resting level while not training or asleep.
// =====================================================================================

/** One day: [b] 48 half-hour average heart rates (0 = no reading), [rest] resting heart rate, [hrv] average RMSSD (ms). */
data class HeartDay(val b: List<Int>, val rest: Int? = null, val hrv: Double? = null)

const val HEART_KEEP_DAYS = 120L

/** Half-hour averages per day from raw (time, bpm) samples. */
fun heartBuckets(samples: List<Pair<Long, Int>>, zone: ZoneId): Map<String, List<Int>> =
    samples.groupBy { (t, _) -> Instant.ofEpochMilli(t).atZone(zone).toLocalDate().toString() }.mapValues { (_, l) ->
        val sum = IntArray(48); val n = IntArray(48)
        for ((t, bpm) in l) { val z = Instant.ofEpochMilli(t).atZone(zone); val k = z.hour * 2 + z.minute / 30; sum[k] += bpm; n[k]++ }
        List(48) { if (n[it] == 0) 0 else Math.round(sum[it].toFloat() / n[it]) }
    }

/** Resting heart rate of a day without a watch value: the 10th percentile of its half-hours (needs 6 of them). */
fun restFromBuckets(b: List<Int>): Int? = b.filter { it > 0 }.sorted().takeIf { it.size >= 6 }?.let { it[(it.size - 1) / 10] }

private fun median(l: List<Double>): Double? = l.sorted().takeIf { it.isNotEmpty() }?.let { s -> if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2 }

/** Your own normal resting heart rate on [day]: the median of the 14 days up to it. */
fun restBaseline(s: AppState, day: LocalDate): Int? =
    median((0L until 14L).mapNotNull { s.heart[day.minusDays(it).toString()]?.rest?.toDouble() })?.let { Math.round(it).toInt() }

/**
 * Resting heart rate up 5+ bpm on each of your last 3 days with a reading (within 4 days) against your normal of the 2 weeks
 * before them (needs 5 days): often a sign of poor recovery, a cold coming, stress or little sleep. Returns how many bpm up.
 */
fun restHigh(s: AppState, day: LocalDate): Int? {
    val recent = (0L..3L).mapNotNull { s.heart[day.minusDays(it).toString()]?.rest?.let { r -> it to r } }.take(3)
    if (recent.size < 3) return null
    val from = recent.last().first + 1
    val base = median((from until from + 14).mapNotNull { s.heart[day.minusDays(it).toString()]?.rest?.toDouble() }.takeIf { it.size >= 5 } ?: return null) ?: return null
    val up = recent.minOf { it.second } - base
    return if (up >= 5) Math.round(up).toInt() else null
}

/** Your own normal HRV on [day]: the median of the 14 days before it (needs 3). */
fun hrvBaseline(s: AppState, day: LocalDate): Double? =
    (1L..14L).mapNotNull { s.heart[day.minusDays(it).toString()]?.hrv }.takeIf { it.size >= 3 }?.let { median(it) }

/** 0 calm, 1 some, 2 high: heart rate against your usual awake rate (+10 % and +25 %). */
fun hrLevel(bpm: Int, awake: Int) = when { bpm < awake * 1.10 -> 0; bpm < awake * 1.25 -> 1; else -> 2 }

/**
 * Your usual heart rate awake and at rest (07:00–23:00, not training or asleep): the median over the 14 days up to [day].
 * Stress is measured against this, not the sleeping resting rate, which every normal waking hour is well above.
 */
fun awakeBaseline(s: AppState, day: LocalDate, zone: ZoneId): Int? {
    val all = (0L until 14L).flatMap { n ->
        val d = day.minusDays(n); val b = s.heart[d.toString()]?.b ?: return@flatMap emptyList()
        val busy = busyHalfHours(s, d, zone)
        (14 until 46).filter { it !in busy && b[it] > 0 }.map { b[it].toDouble() }
    }
    return all.takeIf { it.size >= 6 }?.let { median(it) }?.let { Math.round(it).toInt() }
}

/** Half-hours (start times) of [day] spent training or asleep: their heart rate says nothing about stress. */
fun busyHalfHours(s: AppState, day: LocalDate, zone: ZoneId): Set<Int> {
    val from = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val spans = s.workouts.mapNotNull { w -> w.end?.let { w.start to it } } + s.sleeps.map { it.start to it.end }
    return (0 until 48).filter { k -> val a = from + k * 1_800_000L; val b = a + 1_800_000L; spans.any { (x, y) -> x < b && a < y } }.toSet()
}

/** Stress level of each half-hour of [day] (null: no reading, training or asleep). */
fun stressLevels(s: AppState, day: LocalDate, zone: ZoneId): List<Int?> {
    val d = s.heart[day.toString()] ?: return List(48) { null }
    val awake = awakeBaseline(s, day, zone) ?: return List(48) { null }
    val busy = busyHalfHours(s, day, zone)
    return d.b.mapIndexed { k, bpm -> if (bpm <= 0 || k in busy) null else hrLevel(bpm, awake) }
}

/**
 * The day's stress (0 calm, 1 some, 2 high) and whether it came from HRV. HRV under 80 % of your normal = high,
 * over 105 % = calm. Without HRV: high when a quarter of the awake, resting half-hours are high, calm when most are calm.
 */
fun dayStress(s: AppState, day: LocalDate, zone: ZoneId): Pair<Int, Boolean>? {
    val d = s.heart[day.toString()] ?: return null
    val base = hrvBaseline(s, day)
    if (d.hrv != null && base != null) return (when { d.hrv < base * 0.8 -> 2; d.hrv > base * 1.05 -> 0; else -> 1 }) to true
    val lv = stressLevels(s, day, zone).filterNotNull().takeIf { it.size >= 4 } ?: return null
    return (when { lv.count { it == 2 } * 4 >= lv.size -> 2; lv.count { it == 0 } * 3 >= lv.size * 2 -> 0; else -> 1 }) to false
}

/** New days replace old ones; days older than [HEART_KEEP_DAYS] go. */
fun mergeHeart(s: AppState, found: Map<String, HeartDay>, today: LocalDate): AppState {
    val oldest = today.minusDays(HEART_KEEP_DAYS).toString()
    return s.copy(heart = (s.heart + found).filterKeys { it >= oldest })
}

// ---------------- screens ----------------

val heartPageOpen = mutableStateOf(false)
private val STRESS_COLOURS = listOf(Color(0xFF4F9A47), Color(0xFFC47A0C), Color(0xFFD1453F)) // calm, some, high (with a word, never colour alone)

/** Home card: today's resting heart rate, the latest reading and the day's stress. */
@Composable
fun HeartCard(s: AppState, now: Long, zone: ZoneId) {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val d = s.heart[today.toString()]
    val latest = d?.b?.withIndex()?.lastOrNull { it.value > 0 }
    val stress = remember(s.heart, s.workouts, s.sleeps, today) { dayStress(s, today, zone) }
    val words = stringArrayResource(R.array.hr_levels)
    Card(Modifier.fillMaxWidth().clickable { heartPageOpen.value = true }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardHeader(Icons.Rounded.MonitorHeart, stringResource(R.string.hr_title))
            if (d == null || latest == null) {
                // No reading today yet is not a lost connection: only ask again when the permission is really gone.
                val ctx = LocalContext.current
                val allowed by produceState<Boolean?>(null, s.heart) { value = runCatching { Health.heartAllowed(ctx) }.getOrDefault(false) }
                val last = s.heart.entries.filter { e -> e.value.b.any { it > 0 } }.maxByOrNull { it.key }
                if (allowed == false || last == null) { HeartConnect(s); return@Column }
                val i = last.value.b.indexOfLast { it > 0 }
                Text(stringResource(R.string.hr_waiting, dateFmt("EEE d MMM").format(LocalDate.parse(last.key)), "%02d:%02d".format(i / 2, i % 2 * 30), last.value.b[i]),
                    style = MaterialTheme.typography.bodyMedium)
                HeartCheck(s)
                return@Column
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(latest?.let { "${it.value}" } ?: "–", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text(" bpm", Modifier.padding(bottom = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    (restBaseline(s, today) ?: d.rest)?.let { Text(stringResource(R.string.hr_rest, it), style = MaterialTheme.typography.bodyMedium) }
                    stress?.let { (lv, _) -> Text(stringResource(R.string.hr_stress_is, words[lv]), color = STRESS_COLOURS[lv], fontWeight = FontWeight.SemiBold) }
                }
            }
            restHigh(s, today)?.let { Text(stringResource(R.string.hr_rest_up, it), style = MaterialTheme.typography.bodySmall, color = STRESS_COLOURS[1]) }
            latest?.let { Text(stringResource(R.string.hr_at, "%02d:%02d".format(it.index / 2, it.index % 2 * 30)), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** No heart data yet: why, and a button to allow it in Health Connect. */
@Composable
private fun HeartConnect(s: AppState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var missing by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(Health.permissionContract()) { granted ->
        if (granted.isNotEmpty()) {
            App.store.update { it.copy(settings = it.settings.copy(healthConnect = true)) }
            scope.launch { runCatching { Health.importAll(ctx) } }
        }
    }
    Text(stringResource(R.string.hr_none), style = MaterialTheme.typography.bodyMedium)
    Button({ if (Health.available(ctx)) ask.launch(Health.PERMS) else missing = true }) { Text(stringResource(R.string.hr_connect)) }
    if (missing) Text(stringResource(R.string.hc_missing), color = MaterialTheme.colorScheme.error)
}

/** The map: a day's heart rate line (stress-coloured dots) with what you were doing, and a month calendar of resting HR and stress. */
@Composable
fun HeartPage(s: AppState, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    var day by remember { mutableStateOf(today) }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    val words = stringArrayResource(R.array.hr_levels)
    FullPage(stringResource(R.string.hr_title), onDismiss) {
        if (s.heart.isEmpty()) { Part(stringResource(R.string.hr_title)) { HeartConnect(s) }; return@FullPage }
        Part(stringResource(R.string.hr_day)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ day = day.minusDays(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous)) }
                Text(if (day == today) stringResource(R.string.today) else dateFmt("EEE d MMM").format(day), Modifier.weight(1f), textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold)
                IconButton({ day = day.plusDays(1) }, enabled = day < today) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next)) }
            }
            val d = s.heart[day.toString()]
            val rest = restBaseline(s, day) ?: d?.rest
            if (d == null || d.b.none { it > 0 }) Text(stringResource(R.string.hr_no_day), Modifier.padding(vertical = 24.dp))
            else {
                val v = d.b.map { if (it > 0) it.toFloat() else null }
                val awake = awakeBaseline(s, day, zone)
                val hi = maxOf(v.filterNotNull().max() + 10f, (awake ?: 70) * 1.4f)
                // Some / high stress zones shaded behind the line, from your usual awake rate; the dashed line is resting.
                val bands = awake?.let { a -> listOf(Triple(a * 1.10f, a * 1.25f, STRESS_COLOURS[1].copy(alpha = 0.10f)), Triple(a * 1.25f, hi, STRESS_COLOURS[2].copy(alpha = 0.10f))) }.orEmpty()
                LineGraph(v, Modifier.fillMaxWidth().height(200.dp), colour = Color(0xFFD1453F), dot = awake?.let { a -> { b -> STRESS_COLOURS[hrLevel(b.toInt(), a)] } },
                    low = minOf(40f, v.filterNotNull().min() - 5f), high = hi, ref = rest?.toFloat(), bands = bands,
                    xLabels = listOf(0 to "0h", 12 to "6h", 24 to "12h", 36 to "18h", 47 to "24h"),
                    pointLabel = { i, b -> "%02d:%02d · %d bpm".format(i / 2, i % 2 * 30, b.toInt()) })
                val known = d.b.filter { it > 0 }
                Text(stringResource(R.string.hr_day_line, rest ?: 0, known.average().toInt(), known.max()), style = MaterialTheme.typography.bodyMedium)
                dayStress(s, day, zone)?.let { (lv, fromHrv) ->
                    Text(stringResource(R.string.hr_stress_is, words[lv]) + " · " + stringResource(if (fromHrv) R.string.hr_from_hrv else R.string.hr_from_hr),
                        color = STRESS_COLOURS[lv], fontWeight = FontWeight.SemiBold)
                }
                HeartDayEvents(s, day, zone)
            }
        }
        Part(stringResource(R.string.hr_month)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ month = month.minusMonths(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous)) }
                Text(dateFmt("MMMM yyyy").format(month.atDay(1)).replaceFirstChar { it.uppercase() }, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                IconButton({ month = month.plusMonths(1) }, enabled = month < YearMonth.from(today)) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next)) }
            }
            HeartCalendar(s, month, today, zone) { day = it }
            // Legend: colour and word together.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((i, w) in words.withIndex()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).background(STRESS_COLOURS[i], RoundedCornerShape(3.dp))); Text(" $w", style = MaterialTheme.typography.bodySmall)
                }
            }
            Text(stringResource(R.string.hr_month_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Part(stringResource(R.string.hr_about)) { HeartCheck(s); Text(stringResource(R.string.hr_about_text), style = MaterialTheme.typography.bodySmall) }
    }
}

/** What else happened that day, to read the line by: workouts, sleep and the fast. */
@Composable
private fun HeartDayEvents(s: AppState, day: LocalDate, zone: ZoneId) {
    val from = day.atStartOfDay(zone).toInstant().toEpochMilli(); val to = from + 86_400_000L
    fun span(a: Long, b: Long) = fmtClock(maxOf(a, from), zone) + "–" + fmtClock(minOf(b, to - 60_000), zone)
    val what = stringArrayResource(R.array.hr_event_kinds) // workout, sleep, fast
    // In time order, one per line (a watch can write many short pieces: one long run-on line was hard to read).
    val lines = (s.workouts.filter { it.end != null && it.start < to && it.end > from }.map { it.start to "🏋️ ${what[0]} " + span(it.start, it.end!!) } +
        s.sleeps.filter { it.start < to && it.end > from }.map { it.start to "😴 ${what[1]} " + span(it.start, it.end) } +
        s.fasts.filter { it.start < to && (it.end ?: Long.MAX_VALUE) > from }.map { it.start to "⏳ ${what[2]} " + span(it.start, it.end ?: minOf(System.currentTimeMillis(), to)) })
        .sortedBy { it.first }.map { it.second }
    var all by remember(day) { mutableStateOf(false) }
    for (l in if (all) lines else lines.take(5))
        Text(l.calmIf(), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    if (lines.size > 5) TextButton({ all = !all }) { Text(if (all) stringResource(R.string.show_less) else stringResource(R.string.show_all_n, lines.size)) }
}

/** A month: each day coloured by its stress, with its resting heart rate; tap a day to see its line. */
@Composable
private fun HeartCalendar(s: AppState, month: YearMonth, today: LocalDate, zone: ZoneId, onDay: (LocalDate) -> Unit) {
    val first = month.atDay(1)
    val lead = first.dayOfWeek.value - 1
    val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val loc = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
        Row { for (w in java.time.DayOfWeek.entries) Text(w.getDisplayName(java.time.format.TextStyle.NARROW, loc), Modifier.weight(1f), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall, color = ink) }
        for (week in cells.chunked(7)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (k in 0 until 7) {
                val d = week.getOrNull(k)
                Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                    if (d == null) return@Box
                    val lv = if (d > today) null else dayStress(s, d, zone)?.first
                    val rest = s.heart[d.toString()]?.rest
                    Column(Modifier.matchParentSize().background(lv?.let { STRESS_COLOURS[it].copy(alpha = 0.35f) } ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        RoundedCornerShape(6.dp)).clickable(enabled = d <= today) { onDay(d) }, horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        Text("${d.dayOfMonth}", style = MaterialTheme.typography.labelSmall, color = ink)
                        rest?.let { Text("$it", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

/**
 * Where heart rate comes from, and a check that always answers: Health Connect's newest reading and the app that wrote it
 * (old = the watch app stopped sending), or that Health Connect has none at all (the watch app is not writing it there).
 */
@Composable
private fun HeartCheck(s: AppState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    var checkedAt by remember { mutableStateOf<Long?>(null) }
    // Unit = still looking; null = Health Connect has no heart rate from the last 3 days.
    val last by produceState<Any?>(Unit, s.heart, tick) { value = runCatching { Health.lastHeart(ctx) }.getOrNull() }
    val zone = ZoneId.systemDefault()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when (val l = last) {
        Unit -> {}
        null -> {
            Text(stringResource(R.string.hr_none_in_hc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            TextButton({ runCatching { ctx.startActivity(android.content.Intent(androidx.health.connect.client.HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) } }) {
                Text(stringResource(R.string.hr_open_hc)) }
        }
        is Pair<*, *> -> {
            val at = l.first as Instant; val pkg = l.second as String
            val old = System.currentTimeMillis() - at.toEpochMilli() > 3 * 3_600_000L
            Text(stringResource(R.string.hr_source, dateFmt("EEE d MMM").format(at.atZone(zone)) + " " + fmtClock(at.toEpochMilli(), zone), appName(pkg)),
                style = MaterialTheme.typography.bodySmall, color = if (old) MaterialTheme.colorScheme.error else muted)
            if (old) {
                Text(stringResource(R.string.hr_source_old, appName(pkg)), style = MaterialTheme.typography.bodySmall)
                TextButton({ openAppSettings(ctx, pkg) }) { Text(stringResource(R.string.open_settings)) }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton({
            checking = true
            scope.launch {
                // The check works even if the Health Connect switch was off in the app (the permission is what counts).
                if (runCatching { Health.heartAllowed(ctx) }.getOrDefault(false) && !App.store.state.value.settings.healthConnect)
                    App.store.update { it.copy(settings = it.settings.copy(healthConnect = true)) }
                runCatching { Health.importAll(ctx) }
                tick++; checking = false; checkedAt = System.currentTimeMillis()
            }
        }, enabled = !checking) { Text(stringResource(if (checking) R.string.hr_checking else R.string.hr_sync)) }
        checkedAt?.let { Text(stringResource(R.string.hr_checked_at, fmtClock(it, zone)), style = MaterialTheme.typography.labelSmall, color = muted) }
    }
}
