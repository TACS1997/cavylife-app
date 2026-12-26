package com.cavylife

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------- Weekly pill box (medicine) ----------------

enum class Pill { TAKEN, LATE, SKIPPED, MISSED, DUE, NONE }

/**
 * The pill box for the week of [now] (Monday to Sunday): one row per dose time of day (all medicines together), one
 * compartment per day. Taken, taken late (over an hour), skipped, missed (past, never answered), still due, or no dose.
 */
fun weekPills(s: AppState, now: Long, zone: ZoneId): Pair<List<Int>, List<List<Pill>>> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val monday = today.minusDays(today.dayOfWeek.value - 1L)
    val days = (0..6).map { monday.plusDays(it.toLong()) }
    val slots = s.meds.flatMap { it.times }.distinct().sorted()
    val rows = slots.map { min ->
        days.map { d ->
            val doses = s.meds.filter { min in it.times }.flatMap { m -> dosesOn(m, d, zone).filter { due -> Instant.ofEpochMilli(due).atZone(zone).let { it.hour * 60 + it.minute } == min }.map { m to it } }
            if (doses.isEmpty()) Pill.NONE
            else {
                val states = doses.map { (m, due) ->
                    val log = doseLog(s, m.id, due)
                    when {
                        log == null -> if (due > now) Pill.DUE else if (m.optional) Pill.NONE else Pill.MISSED
                        !log.taken -> if (m.optional) Pill.NONE else Pill.SKIPPED
                        log.at - due > 60 * 60_000L -> Pill.LATE
                        else -> Pill.TAKEN
                    }
                }
                // The worst one shows: missed, skipped, still due, late, then taken.
                listOf(Pill.MISSED, Pill.SKIPPED, Pill.DUE, Pill.LATE, Pill.TAKEN, Pill.NONE).first { it in states }
            }
        }
    }
    return slots to rows
}

/** The weekly pill box: a compartment per day and dose time, filled in when taken. [big] adds day letters and times. */
@Composable
fun PillBox(s: AppState, now: Long, zone: ZoneId, big: Boolean, modifier: Modifier = Modifier) {
    val (slots, rows) = weekPills(s, now, zone)
    if (slots.isEmpty()) return
    val cell = if (big) 30.dp else 15.dp
    val gap = if (big) 5.dp else 3.dp
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().dayOfWeek.value - 1
    val box = areaColour(Area.MEDS)
    val loc = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val letters = java.time.DayOfWeek.entries.map { it.getDisplayName(java.time.format.TextStyle.NARROW, loc) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        if (big) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Box(Modifier.width(44.dp))
            for (i in 0..6) Text(letters.getOrElse(i) { "" }, Modifier.width(cell), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
                fontWeight = if (i == today) FontWeight.Bold else FontWeight.Normal, color = if (i == today) LocalAccentText.current else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        for ((r, row) in rows.withIndex()) Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
            if (big) Text("%02d:%02d".format(slots[r] / 60, slots[r] % 60), Modifier.width(44.dp), style = MaterialTheme.typography.labelMedium)
            for ((i, p) in row.withIndex()) {
                val shape = RoundedCornerShape(if (big) 8.dp else 4.dp)
                val fill = when (p) {
                    Pill.TAKEN -> Color(0xFF6BA368); Pill.LATE -> Color(0xFFE0A93B); Pill.SKIPPED -> Color(0xFFE8505B)
                    Pill.MISSED -> Color(0xFFE8505B).copy(alpha = 0.35f); Pill.DUE -> Color.Transparent; Pill.NONE -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                }
                Box(Modifier.size(cell).background(fill, shape)
                    .border(if (i == today) 2.dp else 1.dp, if (p == Pill.NONE) Color.Transparent else if (i == today) box else box.copy(alpha = 0.5f), shape))
            }
        }
    }
}

// ---------------- Plate (food) ----------------

/**
 * Today's plate: the rim fills with kcal eaten against the target (food colour), the middle is split by where the kcal
 * came from (protein, carbs, fat), and each meal sits round the rim at its time of day, bigger for more kcal.
 */
@Composable
fun Plate(meals: List<Meal>, total: Macros, target: Int?, size: Dp, zone: ZoneId, modifier: Modifier = Modifier, tappable: Boolean = false) {
    var open by remember { mutableStateOf<Meal?>(null) } // a meal dot was tapped
    open?.let { m -> PlateMealDialog(m, zone) { open = null } }
    val rim = MaterialTheme.colorScheme.surfaceVariant
    val plate = MaterialTheme.colorScheme.surfaceContainerHighest
    val centre = MaterialTheme.colorScheme.surfaceContainer
    val ink = MaterialTheme.colorScheme.onSurface
    val food = areaColour(Area.FOOD)
    val mc = macroColours()
    val kcal = total.k.roundToInt()
    val macros = listOf(total.p * 4, total.c * 4, total.f * 9).map { it.toFloat() }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        // A tap near a meal's dot shows that meal (the closest one when dots touch).
        Canvas(Modifier.size(size).then(if (!tappable) Modifier else Modifier.pointerInput(meals) {
            detectTapGestures { p ->
                val c = Offset(this.size.width / 2f, this.size.height / 2f)
                val rRim = minOf(this.size.width, this.size.height) * (0.5f - 0.07f)
                open = meals.map { m -> m to (Math.toRadians(dialDeg(m.at, zone).toDouble()).let { rad -> Offset(c.x + rRim * cos(rad).toFloat(), c.y + rRim * sin(rad).toFloat()) } - p).getDistance() }
                    .filter { it.second < 16.dp.toPx() }.minByOrNull { it.second }?.first
            }
        })) {
            val c = Offset(this.size.width / 2, this.size.height / 2)
            val w = this.size.minDimension * 0.07f
            val rRim = this.size.minDimension / 2 - w
            drawCircle(rim, rRim, c, style = Stroke(w))
            target?.takeIf { it > 0 }?.let { t ->
                drawArc(food, -90f, 360f * (kcal.toFloat() / t).coerceIn(0f, 1f), false, Offset(c.x - rRim, c.y - rRim), Size(2 * rRim, 2 * rRim), style = Stroke(w, cap = StrokeCap.Round))
            }
            val rIn = rRim - w * 1.4f
            drawCircle(plate, rIn, c)
            val sum = macros.sum()
            if (sum > 0) {
                var start = -90f
                val rPie = rIn * 0.78f
                for ((i, v) in macros.withIndex()) {
                    val sweep = 360f * v / sum
                    if (sweep > 0.5f) drawArc(mc[i].copy(alpha = 0.85f), start, sweep, true, Offset(c.x - rPie, c.y - rPie), Size(2 * rPie, 2 * rPie))
                    start += sweep
                }
            }
            if (size >= 120.dp) drawCircle(centre, rIn * 0.5f, c) // a clear middle for the number
            // Meals round the rim at their time of day (midnight at the top).
            for (m in meals) {
                val k = (mealMacros(m)?.k ?: outKcal(m.size).toDouble()).toFloat()
                val rad = Math.toRadians(dialDeg(m.at, zone).toDouble())
                val p = Offset(c.x + rRim * cos(rad).toFloat(), c.y + rRim * sin(rad).toFloat())
                val r = w * (0.55f + 0.6f * (k / 900f).coerceIn(0f, 1f))
                drawCircle(Color.White, r + 2.dp.toPx(), p); drawCircle(food, r, p)
            }
        }
        if (size >= 120.dp) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$kcal", fontSize = (size.value / 8).sp, fontWeight = FontWeight.Bold, color = ink)
            Text("kcal", style = MaterialTheme.typography.labelSmall, color = ink)
        }
    }
}

// ---------------- Weight gauge ----------------

/** How far from the start weight to the goal: 0 at the start, 1 at the goal (either direction), clamped. */
fun gaugeFraction(start: Double, goal: Double, now: Double): Float =
    if (kotlin.math.abs(goal - start) < 0.05) 1f else ((start - now) / (start - goal)).toFloat().coerceIn(0f, 1f)

/** A half-circle gauge from the start weight (left) to the goal (right), filled up to now, with a needle. */
@Composable
fun WeightGauge(start: Double, goal: Double, now: Double, width: Dp, modifier: Modifier = Modifier, labels: Boolean = width >= 160.dp) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val col = areaColour(Area.WEIGHT)
    val ink = MaterialTheme.colorScheme.onSurface
    val f = gaugeFraction(start, goal, now)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(width, width / 2 + 6.dp), contentAlignment = Alignment.BottomCenter) {
            Canvas(Modifier.size(width, width / 2 + 6.dp)) {
                val w = this.size.width * 0.09f
                val r = this.size.width / 2 - w / 2
                val c = Offset(this.size.width / 2, this.size.height - 3.dp.toPx())
                val tl = Offset(c.x - r, c.y - r)
                drawArc(track, 180f, 180f, false, tl, Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round))
                drawArc(col, 180f, 180f * f, false, tl, Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round))
                val rad = Math.toRadians(180.0 + 180.0 * f)
                val tip = Offset(c.x + (r - w) * cos(rad).toFloat(), c.y + (r - w) * sin(rad).toFloat())
                drawLine(ink, c, tip, 3.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(ink, 5.dp.toPx(), c)
            }
            if (labels) Text("%.1f".format(now), Modifier.padding(bottom = width / 7), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (labels) Row(Modifier.width(width)) {
            Text("%.1f".format(start), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.weight(1f))
            Text("🎯 %.1f".format(goal), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Start (first weigh-in), goal and latest weight, when there is a goal and a weigh-in. */
fun gaugeOf(s: AppState): Triple<Double, Double, Double>? {
    val goal = s.profile?.targetKg ?: return null
    val ws = s.weights.sortedBy { it.at }
    val first = ws.firstOrNull()?.kg ?: return null
    return Triple(first, goal, ws.last().kg)
}


// ---------------- Muscle radar (weekly sets) ----------------

/** The radar's 8 corners: muscles grouped so the web stays readable (names: radar_groups). */
val RADAR_GROUPS = listOf(
    listOf("chest"), listOf("shoulders"), listOf("biceps", "triceps", "forearms"), listOf("abdominals"),
    listOf("lats", "middle back", "lower back", "traps"), listOf("glutes", "abductors", "adductors"), listOf("quadriceps"), listOf("hamstrings", "calves"),
)

/** Each group's share of its weekly target (sets of its busiest muscle / target), 0..1.5. */
fun radarValues(sets: Map<String, Double>, target: Int): List<Float> =
    RADAR_GROUPS.map { g -> (g.maxOf { sets[it] ?: 0.0 } / target.coerceAtLeast(1)).toFloat().coerceIn(0f, 1.5f) }

/** A spider web: one spoke per muscle group, the target as the dashed ring, this week's sets as the filled shape. */
@Composable
fun MuscleRadar(values: List<Float>, size: Dp, modifier: Modifier = Modifier, labels: List<String>? = null) {
    val web = MaterialTheme.colorScheme.outlineVariant
    val col = areaColour(Area.EXERCISE)
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier.size(size)) {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val r = this.size.minDimension / 2 * (if (labels != null) 0.62f else 0.9f) / 1.2f // room for 120 %
        val n = values.size
        fun at(i: Int, v: Float): Offset { val a = Math.toRadians(-90.0 + 360.0 * i / n); return Offset(c.x + r * v * cos(a).toFloat(), c.y + r * v * sin(a).toFloat()) }
        for (k in listOf(0.5f, 1f)) {
            val p = androidx.compose.ui.graphics.Path().apply { for (i in 0 until n) at(i, k).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }; close() }
            drawPath(p, web, style = Stroke(if (k == 1f) 2.dp.toPx() else 1.dp.toPx(),
                pathEffect = if (k == 1f) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null))
        }
        for (i in 0 until n) drawLine(web, c, at(i, 1.2f), 1.dp.toPx())
        val shape = androidx.compose.ui.graphics.Path().apply { for (i in 0 until n) at(i, values[i].coerceAtMost(1.2f)).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }; close() }
        drawPath(shape, col.copy(alpha = 0.35f)); drawPath(shape, col, style = Stroke(2.dp.toPx()))
        if (labels != null) {
            val paint = android.graphics.Paint().apply { color = ink.toArgb(); textSize = 11.dp.toPx(); textAlign = android.graphics.Paint.Align.CENTER; isAntiAlias = true }
            for (i in 0 until n) {
                val p = at(i, 1.45f)
                drawIntoCanvas { it.nativeCanvas.drawText(labels[i], p.x, p.y + paint.textSize / 3, paint) }
            }
        }
    }
}


// ---------------- Workout set slices ----------------

private val SLICE_COLOURS = listOf(0xFF4F9A47, 0xFF2F8FC9, 0xFFC47A0C, 0xFF8A62C9, 0xFFC94F84, 0xFF5562CC, 0xFFD1453F).map { Color(it) }

/** A workout as a round cake: one slice per set, one colour per exercise, full when done, pale when not (warm-ups thinner). */
@Composable
fun SetSlices(w: Workout, size: Dp, modifier: Modifier = Modifier, tappable: Boolean = false) {
    val sets = w.steps.withIndex().flatMap { (i, st) -> st.sets.withIndex().map { (j, x) -> Triple(i, j, x) } }
    if (sets.isEmpty()) return
    val track = MaterialTheme.colorScheme.surfaceVariant
    // Tap a slice (on the workout page): that exercise's slices stay bright and its name and set show underneath.
    var picked by remember(w.id) { mutableStateOf<Int?>(null) }
    val ctx = LocalContext.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Canvas(Modifier.size(size).then(if (!tappable) Modifier else Modifier.pointerInput(sets.size) { detectTapGestures { p ->
        val a = Math.toDegrees(atan2((p.y - this.size.height / 2).toDouble(), (p.x - this.size.width / 2).toDouble())) + 90
        val k = (((a + 360) % 360) / (360.0 / sets.size)).toInt().coerceIn(0, sets.lastIndex)
        picked = if (picked == k) null else k
    } })) {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val r = this.size.minDimension / 2
        val sweep = 360f / sets.size
        val gap = if (sets.size > 1) minOf(2f, sweep * 0.25f) else 0f
        val pickedEx = picked?.let { sets.getOrNull(it)?.first }
        for ((k, p) in sets.withIndex()) {
            val (i, _, set) = p
            val col = SLICE_COLOURS[i % SLICE_COLOURS.size].let { if (pickedEx != null && pickedEx != i) it.copy(alpha = 0.25f) else it }
            val rr = if (set.warm) r * 0.8f else r
            drawArc(track, -90f + k * sweep + gap / 2, sweep - gap, true, Offset(c.x - rr, c.y - rr), Size(2 * rr, 2 * rr))
            if (set.done) drawArc(col, -90f + k * sweep + gap / 2, sweep - gap, true, Offset(c.x - rr, c.y - rr), Size(2 * rr, 2 * rr))
        }
        drawCircle(track, r * 0.32f, c)
    }
    picked?.let { sets.getOrNull(it) }?.let { (i, j, set) ->
        val st = w.steps[i]
        val name = ExDb.byId(ctx, st.exId)?.let { ExDb.name(ctx, it) } ?: ""
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(SLICE_COLOURS[i % SLICE_COLOURS.size], RoundedCornerShape(3.dp)))
            Text(" $name · " + stringResource(if (set.warm) R.string.slice_warm else R.string.slice_set, j + 1, st.sets.size) + ": " +
                (if (set.done) setText(set, st.timed) else stringResource(R.string.slice_not_done)), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        }
    }
    if (tappable && picked == null) Text(stringResource(R.string.slice_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp))
    }
}

/** A meal from the plate: when, its kcal and macros, and each food in it. */
@Composable
private fun PlateMealDialog(m: Meal, zone: ZoneId, onDismiss: () -> Unit) {
    val sizes = androidx.compose.ui.res.stringArrayResource(R.array.meal_sizes)
    val mm = mealMacros(m)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    androidx.compose.material3.AlertDialog(onDismiss,
        title = { Text(sizes.getOrElse(m.size) { "" } + " · " + fmtClock(m.at, zone)) },
        text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (mm == null) Text(androidx.compose.ui.res.stringResource(R.string.plate_meal_none), color = muted)
            else {
                Text("${mm.k.roundToInt()} kcal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val names = listOf(R.string.fd_protein, R.string.fd_carbs, R.string.fd_fat).map { androidx.compose.ui.res.stringResource(it) }
                if (m.foods.isNotEmpty()) Text(names.zip(listOf(mm.p, mm.c, mm.f))
                    .joinToString(" · ") { (n, v) -> n + " ${v.roundToInt()} g" }, style = MaterialTheme.typography.bodySmall, color = muted)
            }
            for (e in m.foods) Row(Modifier.fillMaxWidth()) {
                Text(entryName(LocalContext.current, e), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("${e.g.roundToInt()} ${entryUnit(LocalContext.current, e)} · ${e.k.roundToInt()} kcal", style = MaterialTheme.typography.bodySmall, color = muted)
            }
            if (m.note.isNotBlank()) Text(m.note, style = MaterialTheme.typography.bodySmall, color = muted)
        } },
        confirmButton = { androidx.compose.material3.TextButton(onDismiss) { Text(androidx.compose.ui.res.stringResource(R.string.close)) } })
}
