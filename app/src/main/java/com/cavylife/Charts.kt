package com.cavylife

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.luminance

/**
 * One fixed colour per area, the same in every chart, card icon and (later) the timeline. Dark theme uses the owner's
 * pastels (mockups); light theme a deeper step of the same hue so lines and bars keep 3:1 contrast on the cream cards.
 */
enum class Area(val dark: Long, val light: Long) {
    WATER(0xFF7CC4F0, 0xFF2F8FC9), MEDS(0xFFE88AB0, 0xFFC94F84), WEIGHT(0xFFC3A3F0, 0xFF8A62C9), FOOD(0xFFF6B04A, 0xFFC47A0C),
    SLEEP(0xFF9AA5F5, 0xFF5562CC), EXERCISE(0xFFA8D5A0, 0xFF4F9A47), GLUCOSE(0xFFF07A7A, 0xFFD1453F), READING(0xFF6CCFC0, 0xFF1F8F80), SHOP(0xFFE8A08C, 0xFFB65A41), HABITS(0xFFC9B6F2, 0xFF7B5BC4),
}

/** The area's colour; serious mode stays plain (the theme colour). */
@Composable
fun areaColour(a: Area): Color = if (LocalSerious.current) MaterialTheme.colorScheme.primary
    else Color(if (MaterialTheme.colorScheme.background.luminance() < 0.5f) a.dark else a.light)

/** Protein / carbs / fat, told apart from each other (validated set: blue, yellow, magenta), light and dark steps. */
@Composable
fun macroColours(): List<Color> = if (MaterialTheme.colorScheme.background.luminance() < 0.5f)
    listOf(Color(0xFF338CED), Color(0xFFD28E05), Color(0xFFE24D8B)) else listOf(Color(0xFF257DE0), Color(0xFFF2A600), Color(0xFFEE7FAC))

/**
 * A donut: [slices] (name, value, colour) round the ring with a small gap between them, [centre] text inside, and a
 * legend under it (colour + name + share) so the colours never carry the meaning alone. Empty ring when all are 0.
 */
@Composable
fun Donut(slices: List<Triple<String, Float, Color>>, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 120.dp,
          centre: String? = null, sub: String? = null, legend: Boolean = true) {
    val total = slices.sumOf { it.second.toDouble() }.toFloat()
    val track = MaterialTheme.colorScheme.surfaceVariant
    val gap = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = this.size.minDimension * 0.16f
                val r = androidx.compose.ui.geometry.Size(this.size.minDimension - w, this.size.minDimension - w)
                val o = Offset(w / 2, w / 2)
                drawArc(track, 0f, 360f, false, o, r, style = Stroke(w))
                if (total > 0f) {
                    var a = -90f
                    for ((_, v, c) in slices) if (v > 0f) {
                        val sweep = 360f * v / total
                        drawArc(c, a, sweep, false, o, r, style = Stroke(w))
                        if (slices.count { it.second > 0f } > 1) drawArc(gap, a + sweep - 1f, 2f, false, o, r, style = Stroke(w + 2f)) // surface gap between slices
                        a += sweep
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                centre?.let { Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                sub?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        if (legend) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((name, v, c) in slices) Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(c, androidx.compose.foundation.shape.CircleShape))
                Text("  $name" + if (total > 0f) " · ${(100 * v / total).roundToInt()}%" else "", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/**
 * The app's one line graph: a smooth line through [values] (null = no data: skipped, the line joins the days either
 * side), a soft fill under it, a dot per value (coloured by [dot]) and an optional dashed [ref] line. [low]/[high] fix
 * the scale; [yTicks] are labelled on the left with [yLabel], [xLabels] (index to text) under the line.
 * [smooth] = false joins the dots with straight lines (the curve rounds off peaks). [bands] shade value ranges (from, to, colour) behind the line, e.g. a target range.
 * Tapping a dot shows its value ([pointLabel], or the y label) in a bubble; tapping again or elsewhere hides it.
 */
@Composable
fun LineGraph(values: List<Float?>, modifier: Modifier, colour: Color = MaterialTheme.colorScheme.primary, dot: ((Float) -> Color)? = null,
              ref: Float? = null, low: Float? = null, high: Float? = null, yTicks: List<Float> = emptyList(), yLabel: (Float) -> String = { "%.0f".format(it) },
              xLabels: List<Pair<Int, String>> = emptyList(), pointLabel: ((Int, Float) -> String)? = null, line: List<Float?>? = null, dashed: List<Float?>? = null,
              bands: List<Triple<Float, Float, Color>> = emptyList(), smooth: Boolean = true) {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val known = values.filterNotNull() + listOfNotNull(ref) + yTicks + line.orEmpty().filterNotNull() + dashed.orEmpty().filterNotNull()
    if (values.filterNotNull().isEmpty()) return
    val lo = low ?: known.min(); val hi = (high ?: known.max()).let { if (it - lo < 1e-3f) lo + 1f else it }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val text = remember(ink) { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = ink.toArgb(); textSize = with(density) { 11.dp.toPx() } } }
    val bubbleBg = MaterialTheme.colorScheme.inverseSurface.toArgb()
    val bubbleInk = MaterialTheme.colorScheme.inverseOnSurface.toArgb()
    val bubbleText = remember(bubbleInk) { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = bubbleInk; textSize = with(density) { 13.dp.toPx() }; isFakeBoldText = true } }
    var picked by remember(values) { mutableStateOf<Int?>(null) }
    val left = if (yTicks.isEmpty()) 8f else yTicks.maxOf { text.measureText(yLabel(it)) } + 12f
    val right = 10f
    fun xAt(i: Int, w: Float) = if (values.size == 1) (left + w - right) / 2 else left + (w - left - right) * i / (values.size - 1)
    Canvas(modifier.pointerInput(values) {
        detectTapGestures { pos ->
            // The nearest dot within a finger's width.
            val hit = values.indices.filter { values[it] != null }.minByOrNull { abs(xAt(it, size.width.toFloat()) - pos.x) }
                ?.takeIf { abs(xAt(it, size.width.toFloat()) - pos.x) < 48.dp.toPx() }
            picked = if (hit == picked) null else hit
        }
    }) {
        val bottom = if (xLabels.isEmpty()) 8f else text.textSize + 12f
        val top = 10f
        fun x(i: Int) = xAt(i, size.width)
        fun y(v: Float) = top + (size.height - top - bottom) * (1 - (v - lo) / (hi - lo))
        for ((from, to, c) in bands) {
            val y0 = y(to.coerceIn(lo, hi)); val y1 = y(from.coerceIn(lo, hi))
            if (y1 > y0) drawRect(c, Offset(left, y0), androidx.compose.ui.geometry.Size(size.width - right - left, y1 - y0))
        }
        for (t in yTicks) {
            drawLine(grid, Offset(left, y(t)), Offset(size.width - right, y(t)), 1f)
            drawContext.canvas.nativeCanvas.drawText(yLabel(t), 0f, y(t) + text.textSize / 3, text)
        }
        for ((i, l) in xLabels) {
            val w = text.measureText(l)
            drawContext.canvas.nativeCanvas.drawText(l, (x(i) - w / 2).coerceIn(left, size.width - w), size.height - 2f, text)
        }
        ref?.let { drawLine(ink, Offset(left, y(it)), Offset(size.width - right, y(it)), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))) }
        // [line] given: the curve follows it (e.g. a trend) and [values] are only dots.
        val r = (line ?: values).withIndex().filter { it.value != null }.map { Offset(x(it.index), y(it.value!!)) }
        if (r.size >= 2) {
            val line = Path().apply {
                moveTo(r[0].x, r[0].y)
                if (!smooth) for (k in 1 until r.size) lineTo(r[k].x, r[k].y)
                else for (k in 1 until r.size) { val m = Offset((r[k - 1].x + r[k].x) / 2, (r[k - 1].y + r[k].y) / 2); quadraticTo(r[k - 1].x, r[k - 1].y, m.x, m.y) }
                lineTo(r.last().x, r.last().y)
            }
            val base = size.height - bottom
            val fill = Path().apply { addPath(line); lineTo(r.last().x, base); lineTo(r[0].x, base); close() }
            drawPath(fill, Brush.verticalGradient(listOf(colour.copy(alpha = 0.25f), colour.copy(alpha = 0f)), startY = top, endY = base))
            drawPath(line, colour, style = Stroke(5f))
        }
        // A dashed straight line, e.g. a forecast.
        dashed?.withIndex()?.filter { it.value != null }?.map { Offset(x(it.index), y(it.value!!)) }?.takeIf { it.size >= 2 }?.let { p ->
            drawPath(Path().apply { moveTo(p[0].x, p[0].y); for (o in p.drop(1)) lineTo(o.x, o.y) }, colour, style = Stroke(4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
        }
        for ((i, v) in values.withIndex()) if (v != null) {
            val big = i == picked
            drawCircle(Color.White, if (big) 12f else 7f, Offset(x(i), y(v)))
            drawCircle(dot?.invoke(v) ?: colour, if (big) 9f else 5f, Offset(x(i), y(v)))
        }
        picked?.let { i -> values.getOrNull(i)?.let { v ->
            val label = pointLabel?.invoke(i, v) ?: yLabel(v)
            val w = bubbleText.measureText(label) + 28f; val h = bubbleText.textSize + 22f
            val bx = (x(i) - w / 2).coerceIn(0f, size.width - w)
            val by = (y(v) - h - 18f).let { if (it < 0f) y(v) + 18f else it } // above the dot, or below when there is no room
            val nc = drawContext.canvas.nativeCanvas
            nc.drawRoundRect(bx, by, bx + w, by + h, h / 2, h / 2, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = bubbleBg })
            nc.drawText(label, bx + 14f, by + h / 2 + bubbleText.textSize / 3, bubbleText)
        } }
    }
}

private val DOWN = Color(0xFF6BA368)
private val UP = Color(0xFFE8505B)

/**
 * The weight change map: the last 60 days of weigh-ins with their 7-day average and the target, then weekly averages.
 */
@Composable
fun WeightMapDialog(s: AppState, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val byDay = remember(s.weights) { dailyWeights(s.weights, zone) }
    var info by remember { mutableStateOf(false) }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text("⚖️ " + stringResource(R.string.wmap_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton({ info = true }) { Icon(Icons.Rounded.Info, stringResource(R.string.wmap_info_title), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // How far along: from the first weigh-in to the goal.
                    if (!LocalSerious.current) gaugeOf(s)?.let { (a, g, n) -> WeightGauge(a, g, n, 220.dp, Modifier.align(Alignment.CenterHorizontally)) }
                    if (byDay.size < 2) { Text(stringResource(R.string.wmap_none)); return@Column }
                    // From the first weigh-in (at most 60 days): each weigh-in a dot, the 7-day average as the line, the target dashed when near.
                    val past = chartDays(byDay.firstKey(), today, 60)
                    val n = past.size
                    // The forecast pace as a dashed line through today's average, over the same days (the date is in words below).
                    val fc = remember(s.weights, s.fasts, s.workouts) { forecast(s, System.currentTimeMillis()) }
                    val reach = fc?.date?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }?.takeIf { it > today }
                    val days = past
                    val dots = past.map { byDay[it]?.toFloat() }
                    val trend = weightTrend7(past, byDay).map { it?.toFloat() }
                    val start = trend.last()
                    val ahead = if (fc == null || reach == null || start == null || n < 2) null
                        else days.indices.map { i -> start + (fc.perWeek * (i - n + 1) / 7.0).toFloat() }
                    val goal = s.profile?.targetKg?.toFloat()
                    val data = (dots + trend + ahead.orEmpty()).filterNotNull()
                    val target = goal?.takeIf { it in data.min() - 3f..data.max() + 3f } // far away: in words, so the line keeps its detail
                    val all = data + listOfNotNull(target)
                    val lo = kotlin.math.floor(all.min() - 0.5f); val hi = kotlin.math.ceil(all.max() + 0.5f)
                    val dFmt = dateFmt("d MMM")
                    Text(stringResource(R.string.wmap_line, n), fontWeight = FontWeight.SemiBold)
                    LineGraph(dots, Modifier.fillMaxWidth().height(220.dp), colour = areaColour(Area.WEIGHT), line = trend, dashed = ahead, ref = target, low = lo, high = hi,
                        yTicks = listOf(lo, (lo + hi) / 2, hi), yLabel = { "%.1f".format(it) },
                        xLabels = listOf(0 to dFmt.format(days.first()), n / 2 to dFmt.format(days[n / 2]), n - 1 to dFmt.format(today)).distinctBy { it.first },
                        pointLabel = { i, v -> "${dFmt.format(days[i])}: %.1f kg".format(v) })
                    if (reach != null && fc != null) Text(stringResource(R.string.forecast_date, "%.1f".format(fc.target), dateFmt("d MMM yyyy").format(reach)), color = MaterialTheme.colorScheme.tertiary)
                    if (goal != null && target == null) Text(stringResource(R.string.target_is, "%.1f".format(goal)), color = MaterialTheme.colorScheme.tertiary)
                    Text(stringResource(R.string.wmap_legend), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    // Weekly average weight, newest first, with the change from the week before.
                    Text(stringResource(R.string.wmap_weeks), fontWeight = FontWeight.SemiBold)
                    for ((mon, avg, change) in weekAverages(byDay).take(8)) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.wmap_week_of, dFmt.format(mon)), Modifier.weight(1f))
                        Text("%.1f kg".format(avg), fontWeight = FontWeight.SemiBold)
                        Text(change?.let { (if (it < -0.05) "▼" else if (it > 0.05) "▲" else "•") + " %.1f".format(abs(it)) } ?: "",
                            Modifier.width(64.dp), textAlign = TextAlign.End,
                            color = if (change == null || abs(change) <= 0.05) MaterialTheme.colorScheme.onSurfaceVariant else if (change < 0) DOWN else UP)
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
    if (info) AlertDialog({ info = false }, { TextButton({ info = false }) { Text(stringResource(R.string.ok)) } },
        title = { Text(stringResource(R.string.wmap_info_title)) }, text = { Text(stringResource(R.string.wmap_info)) })
}

