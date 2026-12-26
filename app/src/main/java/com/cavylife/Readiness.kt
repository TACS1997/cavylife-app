package com.cavylife

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

// ---------------- readiness ----------------

/** Today's readiness 0-100 and the parts it came from (each 0-100, null = no data). */
data class Readiness(val score: Int, val sleep: Int?, val rest: Int?, val hrv: Int?) {
    /** 0 low (under 50), 1 ok, 2 good (70+). */
    val level get() = when { score < 50 -> 0; score < 70 -> 1; else -> 2 }
}

/**
 * One morning number, the average of what there is: sleep (last night against 7.5 h), resting heart rate (each bpm over your
 * 2-week normal takes 10 off) and HRV (against your 2-week normal: 60 % of it or less = 0, 110 % or more = 100).
 * Short sleep, a raised resting rate and a low HRV each go with poorer recovery; this is a guide, not a measurement.
 */
fun readiness(s: AppState, now: Long, zone: ZoneId): Readiness? {
    val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val sleep = lastNight(s.sleeps, now, zone)?.minutes?.takeIf { it > 0 }?.let { ((it / 450.0) * 100).coerceAtMost(100.0).roundToInt() }
    fun normal(f: (HeartDay) -> Double?) = (1L..14L).mapNotNull { s.heart[day.minusDays(it).toString()]?.let(f) }.takeIf { it.size >= 5 }?.sorted()?.let { it[it.size / 2] }
    val today = s.heart[day.toString()] ?: s.heart[day.minusDays(1).toString()]
    val rest = today?.rest?.let { r -> normal { it.rest?.toDouble() }?.let { b -> (100 - 10 * (r - b)).coerceIn(0.0, 100.0).roundToInt() } }
    val hrv = today?.hrv?.let { v -> normal { it.hrv }?.let { b -> ((v / b - 0.6) / 0.5 * 100).coerceIn(0.0, 100.0).roundToInt() } }
    val parts = listOfNotNull(sleep, rest, hrv).takeIf { it.isNotEmpty() } ?: return null
    return Readiness(parts.average().roundToInt(), sleep, rest, hrv)
}

/** Home card: the score, what it came from and what to do with it. */
@Composable
fun ReadinessCard(s: AppState, now: Long, zone: ZoneId) {
    val r = remember(s.sleeps, s.heart, now / 3_600_000) { readiness(s, now, zone) } ?: return
    val colours = listOf(MaterialTheme.colorScheme.error, androidx.compose.ui.graphics.Color(0xFFC47A0C), androidx.compose.ui.graphics.Color(0xFF4F9A47))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CardHeader(Icons.Rounded.BatteryChargingFull, stringResource(R.string.rd_title))
            Row(verticalAlignment = androidx.compose.ui.Alignment.Bottom) {
                Text("${r.score}", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = colours[r.level])
                Text(" / 100 · " + stringArrayResource(R.array.rd_levels)[r.level], Modifier.padding(bottom = 4.dp), color = colours[r.level], fontWeight = FontWeight.SemiBold)
            }
            Text(listOfNotNull(r.sleep?.let { stringResource(R.string.rd_sleep, it) }, r.rest?.let { stringResource(R.string.rd_rest, it) },
                r.hrv?.let { stringResource(R.string.rd_hrv, it) }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringArrayResource(R.array.rd_advice)[r.level], style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// ---------------- week report ----------------

/** The last 7 days against the 7 before. Changes are null without data on both sides. */
data class WeekReport(
    val fasts: Int, val avgFastH: Double?, val goalsHit: Int, val workouts: Int, val workoutMin: Int,
    val kgChange: Double?, val fatKgChange: Double?, val leanKgChange: Double?, val sleepMin: Int?, val restHr: Int?, val restHrChange: Int?,
)

fun weekReport(s: AppState, now: Long, zone: ZoneId): WeekReport {
    val day = 86_400_000L
    val from = now - 7 * day
    val fasts = s.fasts.filter { it.end != null && it.end > from && it.end <= now }
    val ws = s.workouts.filter { it.end != null && it.start in from..now && it.counts() }
    fun avgKg(a: Long, b: Long) = s.weights.filter { it.at in a until b }.map { it.kg }.takeIf { it.isNotEmpty() }?.average()
    val kgChange = avgKg(from, now + 1)?.let { n -> avgKg(from - 7 * day, from)?.let { n - it } }
    val pts = fatLean(s)
    fun avgPt(a: Long, b: Long, f: (FatLean) -> Double) = pts.filter { it.at in a until b }.map(f).takeIf { it.isNotEmpty() }?.average()
    val fatChange = avgPt(from, now + 1) { it.fatKg }?.let { n -> avgPt(from - 7 * day, from) { it.fatKg }?.let { n - it } }
    val leanChange = avgPt(from, now + 1) { it.leanKg }?.let { n -> avgPt(from - 7 * day, from) { it.leanKg }?.let { n - it } }
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val sleepMin = nights(s.sleeps, zone).filter { it.date > today.minusDays(7) && it.date <= today }.map { it.minutes }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
    fun rest(from: Long, to: Long) = (from until to).mapNotNull { s.heart[today.minusDays(it).toString()]?.rest }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
    val restNow = rest(0, 7)
    return WeekReport(fasts.size, fasts.map { (it.end!! - it.start) / 3_600_000.0 }.takeIf { it.isNotEmpty() }?.average(), fasts.count { reachedGoal(it) },
        ws.size, ws.sumOf { durationMin(it, now) }, kgChange, fatChange, leanChange, sleepMin, restNow, restNow?.let { n -> rest(7, 14)?.let { n - it } })
}

/** The report as lines of text (notification and sharing). */
fun weekText(ctx: Context, r: WeekReport): String = listOfNotNull(
    ctx.getString(R.string.wr_fasts, r.fasts, r.goalsHit) + (r.avgFastH?.let { " · " + ctx.getString(R.string.wr_avg_h, "%.1f".format(it)) } ?: ""),
    ctx.getString(R.string.wr_workouts, r.workouts, r.workoutMin),
    r.kgChange?.let { ctx.getString(R.string.wr_weight, "%+.1f".format(it)) },
    if (r.fatKgChange != null && r.leanKgChange != null) ctx.getString(R.string.wr_fat_lean, "%+.1f".format(r.fatKgChange), "%+.1f".format(r.leanKgChange)) else null,
    r.sleepMin?.let { ctx.getString(R.string.wr_sleep, fmtHm(it.toLong())) },
    r.restHr?.let { ctx.getString(R.string.wr_rest, it) + (r.restHrChange?.let { c -> " (%+d)".format(c) } ?: "") },
).joinToString("\n")

/** Progress > Insights card: this week, with Share. */
@Composable
fun WeekCard(s: AppState) {
    val ctx = LocalContext.current
    val now = rememberNow()
    val text = remember(s, now / 3_600_000) { weekText(ctx, weekReport(s, now, ZoneId.systemDefault())) }
    Part(stringResource(R.string.wr_title), action = { TextButton({
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, ctx.getString(R.string.wr_title) + "\n" + text), null))
    }) { Text(stringResource(R.string.share)) } }) {
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
