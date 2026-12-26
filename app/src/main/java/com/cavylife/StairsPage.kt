package com.cavylife

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.drawText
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

// ---- Stairs page: flights over time, and the height climbed against landmarks ----

/** One flight of stairs ≈ one storey ≈ 3 m. */
const val FLIGHT_M = 3.0

/** Landmark heights in metres, small to huge; names in R.array.landmarks, same order. */
val LANDMARKS = listOf(15.0, 30.0, 93.0, 96.0, 110.0, 330.0, 443.0, 828.0, 1993.0, 2351.0, 4806.0, 5895.0, 8849.0, 100_000.0)

/** Saved stairs sessions. */
fun stairsDone(ws: List<Workout>) = ws.filter { it.activity == Activity.STAIRS && it.end != null }

/** Index of the first landmark not reached yet (LANDMARKS.size when all are). */
fun nextLandmark(m: Double) = LANDMARKS.indexOfFirst { it > m }.let { if (it < 0) LANDMARKS.size else it }

/** What [m] metres equals: the tallest landmark it reaches (or the smallest one) and how many of it. */
fun landmarkEquivalent(m: Double): Pair<Int, Double> {
    val i = LANDMARKS.indexOfLast { it <= m }.coerceAtLeast(0)
    return i to m / LANDMARKS[i]
}

/** Flights per bucket: the last 7 days, the days of the last 30, or the last 12 months; buckets before the first stairs day left out. */
fun stairsBuckets(ws: List<Workout>, period: Int, today: LocalDate, zone: ZoneId): List<Pair<LocalDate, Int>> {
    val done = stairsDone(ws)
    val first = done.minOfOrNull { it.start }?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: return emptyList()
    fun day(w: Workout) = Instant.ofEpochMilli(w.start).atZone(zone).toLocalDate()
    return if (period < 2) {
        val days = if (period == 0) 7 else 30
        (days - 1 downTo 0).map { today.minusDays(it.toLong()) }.filter { !it.isBefore(first) }
            .map { d -> d to done.filter { day(it) == d }.sumOf { it.flights } }
    } else {
        (11 downTo 0).map { YearMonth.from(today).minusMonths(it.toLong()) }.filter { it >= YearMonth.from(first) }
            .map { m -> m.atDay(1) to done.filter { YearMonth.from(day(it)) == m }.sumOf { it.flights } }
    }
}

val stairsPage = mutableStateOf(false)

@Composable
fun StairsPage(s: AppState) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val ft = useLb()
    val names = stringArrayResource(R.array.landmarks)
    fun h(m: Double) = if (ft) "%,d ft".format(Math.round(m * 3.281)) else "%,d m".format(Math.round(m))
    val done = stairsDone(s.workouts)
    val total = done.sumOf { it.flights }
    val climbed = total * FLIGHT_M
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant().toEpochMilli()
    val week = done.filter { it.start >= monday }.sumOf { it.flights }
    FullPage(stringResource(R.string.stairs_page), onClose = { stairsPage.value = false }) {
        // Totals and the button to log more.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(flightsText(total), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.st_climbed, h(climbed)), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button({ stairsOpen.value = true }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.card_stairs)) }
        }
        // This week as a landmark.
        if (week > 0) Part(null) {
            val (k, times) = landmarkEquivalent(week * FLIGHT_M)
            Text(stringResource(R.string.st_week, flightsText(week), h(week * FLIGHT_M)), fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.st_equals, "%.1f".format(times), names[k]), style = MaterialTheme.typography.titleMedium, color = LocalAccentText.current)
        }
        // The cavy on its way up the next landmark.
        val next = nextLandmark(climbed)
        if (next < LANDMARKS.size) Part(null) {
            // How high up this landmark you are, from the ground (15 m of 30 m = halfway).
            val f = (climbed / LANDMARKS[next]).toFloat().coerceIn(0f, 1f)
            Text(stringResource(R.string.st_next, names[next]), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            ClimbPicture(s, f, Modifier.fillMaxWidth().height(170.dp))
            LinearProgressIndicator({ f }, Modifier.fillMaxWidth())
            val left = Math.ceil((LANDMARKS[next] - climbed) / FLIGHT_M).toInt()
            Text(stringResource(R.string.st_to_go, flightsText(left), h(LANDMARKS[next])), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Flights over time.
        var period by remember { mutableIntStateOf(0) }
        Part(stringResource(R.string.st_graph)) {
            Segmented(stringArrayResource(R.array.st_periods).toList(), period) { period = it }
            val b = remember(s.workouts, period) { stairsBuckets(s.workouts, period, today, zone) }
            if (b.isEmpty()) Text(stringResource(R.string.st_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
            else StairsBars(b, period)
        }
        // Every landmark: reached ones ticked, the rest still ahead.
        Part(stringResource(R.string.st_ladder)) {
            for ((i, m) in LANDMARKS.withIndex()) Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                val reached = climbed >= m
                Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = if (reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                Text(names[i], Modifier.weight(1f).padding(start = 8.dp), fontWeight = if (i == next) FontWeight.Bold else FontWeight.Normal,
                    color = if (reached || i == next) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(h(m), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(R.string.st_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A mountain with the cavy [f] of the way up its slope. */
@Composable
private fun ClimbPicture(s: AppState, f: Float, modifier: Modifier) {
    val hill = MaterialTheme.colorScheme.secondaryContainer
    val peak = MaterialTheme.colorScheme.primary
    val now = rememberNow()
    BoxWithConstraints(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val p = Path().apply { moveTo(0f, size.height); lineTo(size.width * 0.7f, size.height * 0.08f); lineTo(size.width, size.height); close() }
            drawPath(p, hill)
            drawCircle(peak, 7f, Offset(size.width * 0.7f, size.height * 0.08f))
        }
        val cavy = 56.dp
        // Along the left slope, from the foot to the top.
        val x = maxWidth * 0.7f * f - cavy / 2
        val y = maxHeight - (maxHeight * 0.92f) * f - cavy
        CavyView(cavyLook(s, now, ZoneId.systemDefault()).copy(headband = true), Modifier.size(cavy).offset(x.coerceAtLeast(0.dp), y.coerceAtLeast(0.dp)))
    }
}

@Composable
internal fun StairsBars(b: List<Pair<LocalDate, Int>>, period: Int, bar: androidx.compose.ui.graphics.Color = areaColour(Area.EXERCISE), most: Int = R.string.st_most) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val loc = ctx.resources.configuration.locales[0]
    val top = b.maxOf { it.second }.coerceAtLeast(1)
    Text(stringResource(most, top), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    // One slot per day (week, month) or month (year), whatever the data: a single day stays a single thin bar.
    val slots = listOf(7, 30, 12)[period]
    val onBar = MaterialTheme.colorScheme.onSurface
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val small = MaterialTheme.typography.labelSmall.copy(color = onBar)
    Canvas(Modifier.fillMaxWidth().height(130.dp)) {
        val slot = size.width / slots
        val room = 16.dp.toPx() // space above the tallest bar for its number
        for ((k, p) in b.withIndex()) {
            val hgt = (size.height - room) * p.second / top
            drawRoundRect(bar, Offset(k * slot + slot * 0.18f, size.height - hgt), Size(slot * 0.64f, hgt), CornerRadius(6f, 6f))
            if (period != 1 && p.second > 0) {
                val t = measurer.measure("${p.second}", small)
                drawText(t, topLeft = Offset(k * slot + (slot - t.size.width) / 2, size.height - hgt - t.size.height))
            }
        }
    }
    Row(Modifier.fillMaxWidth()) {
        for ((k, p) in b.withIndex()) {
            val label = when (period) {
                0 -> p.first.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, loc)
                1 -> if (k % 5 == 0 || k == b.lastIndex) "${p.first.dayOfMonth}" else ""
                else -> p.first.month.getDisplayName(java.time.format.TextStyle.NARROW, loc)
            }
            Text(label, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
        }
        repeat(slots - b.size) { Spacer(Modifier.weight(1f)) }
    }
}
