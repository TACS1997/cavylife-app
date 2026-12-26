package com.cavylife

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

/** Where a moment sits on a 24 h dial: degrees, midnight at the top, clockwise (6:00 right, 12:00 bottom, 18:00 left). */
fun dialDeg(at: Long, zone: ZoneId): Float {
    val t = Instant.ofEpochMilli(at).atZone(zone)
    return -90f + 360f * (t.hour * 60 + t.minute + t.second / 60f) / 1440f
}

/** The arc from [from] to [to] on the dial: start angle and sweep (at most a full day). */
fun dialArc(from: Long, to: Long, zone: ZoneId): Pair<Float, Float> = dialDeg(from, zone) to (360f * ((to - from).coerceIn(0, 86_400_000L) / 86_400_000f))

/** What the 24 h dial shows: the fast (done and still to go), the eating window, last night's sleep, the last day's events. */
data class DialParts(
    val fastDone: Pair<Long, Long>? = null, val fastToGo: Pair<Long, Long>? = null,
    val fastPast: Pair<Long, Long>? = null, // the last finished fast, the part inside the last 24 h
    val window: Pair<Long, Long>? = null, val sleep: Pair<Long, Long>? = null, val events: List<RingEvent> = emptyList(),
)

fun dialParts(s: AppState, now: Long, zone: ZoneId): DialParts {
    val dayAgo = now - 86_400_000L
    val f = s.activeFast
    val last = s.fasts.filter { it.end != null }.maxByOrNull { it.end!! }
    val wEnd = if (f == null) last?.let { windowEnd(it, s.goalMin, s.meals) } else null
    val night = if (s.has(Module.SLEEP)) lastNight(s.sleeps, now, zone) else null
    return DialParts(
        fastDone = f?.let { maxOf(it.start, dayAgo) to now },
        fastToGo = f?.let { now to (it.start + it.goalMin * 60_000L) }?.takeIf { it.second > it.first }?.let { it.first to minOf(it.second, now + 86_400_000L - 60_000L) },
        fastPast = if (f == null) last?.takeIf { it.end!! > dayAgo }?.let { maxOf(it.start, dayAgo) to it.end!! } else null,
        window = if (f == null && last != null && wEnd != null && wEnd > now) maxOf(last.end!!, dayAgo) to wEnd else null,
        sleep = night?.let { it.bed to it.wake },
        events = ringEvents(s, dayAgo, now),
    )
}

/**
 * The 24 h clock: hours round the edge, the fast as a coloured arc (faint where it is still to come), the eating window in
 * green, last night's sleep inside, a dot for each thing done in the last 24 h and a hand pointing at now.
 */
@Composable
fun Dial24(s: AppState, now: Long, zone: ZoneId, modifier: Modifier = Modifier,
           onMark: (List<RingEvent>) -> Unit = {}, center: @Composable () -> Unit) {
    val parts = dialParts(s, now, zone)
    var band by remember { mutableStateOf<Pair<Int, Pair<Long, Long>>?>(null) } // a tapped circle: its title and span
    band?.let { (title, span) ->
        val (a, b) = span
        AlertDialog({ band = null }, title = { Text(stringResource(title)) },
            text = { Text(fmtClock(a, zone) + "–" + fmtClock(b, zone) + " · " + fmtHm((b - a) / 60_000)) },
            confirmButton = { TextButton({ band = null }) { Text(stringResource(R.string.close)) } })
    }
    val track = MaterialTheme.colorScheme.surfaceVariant
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val fastCol = s.activeFast?.let { Color(stageColor(stageAt(elapsedMin(it, now)))) } ?: MaterialTheme.colorScheme.primary
    val eatCol = Color(0xFF6BA368)
    val sleepCol = areaColour(Area.SLEEP)
    val hand = MaterialTheme.colorScheme.onSurface
    val dotCols = mapOf(
        RingKind.WATER to areaColour(Area.WATER), RingKind.MEAL to areaColour(Area.FOOD), RingKind.MED to areaColour(Area.MEDS),
        RingKind.GLUCOSE to areaColour(Area.GLUCOSE), RingKind.WORKOUT to areaColour(Area.EXERCISE), RingKind.STAIRS to areaColour(Area.EXERCISE),
        RingKind.HUNGER to MaterialTheme.colorScheme.tertiary,
    )
    Box(modifier.size(300.dp).padding(8.dp), contentAlignment = Alignment.Center) {
        // A tap on a dot shows what it is (every dot close to it); anywhere else on the clock does the ring's tap (edit the fast start).
        Canvas(Modifier.fillMaxSize().pointerInput(parts) {
            detectTapGestures { p ->
                val c = Offset(size.width / 2f, size.height / 2f)
                val w = 18.dp.toPx()
                val rOuter = minOf(size.width, size.height) / 2f - w * 1.6f
                fun dist(e: RingEvent) = Math.toRadians(dialDeg(e.at, zone).toDouble()).let { rad ->
                    (Offset(c.x + rOuter * cos(rad).toFloat(), c.y + rOuter * sin(rad).toFloat()) - p).getDistance() }
                val hit = parts.events.firstOrNull { dist(it) < w * 1.3f }
                // Every dot under the finger (overlaps are picked from a list); close drinks are already one dot.
                if (hit != null) { onMark(parts.events.filter { dist(it) < w * 1.3f }); return@detectTapGestures }
                // A circle: which band by the distance from the middle, which moment by the angle (in the last 24 h, or the next for what is to come).
                val rSleep = rOuter - w * 1.4f
                val d = (p - c).getDistance()
                val turn = ((Math.toDegrees(kotlin.math.atan2((p.y - c.y).toDouble(), (p.x - c.x).toDouble())) + 90 + 360) % 360) / 360
                val nowTurn = ((dialDeg(now, zone) + 90 + 360) % 360) / 360
                val past = now - (((nowTurn - turn + 1) % 1) * 86_400_000L).toLong()
                val future = past + 86_400_000L
                fun Pair<Long, Long>?.has(t: Long) = this != null && t in first..second
                band = when {
                    kotlin.math.abs(d - rOuter) < w * 0.9f -> when {
                        parts.fastDone.has(past) -> R.string.dial_fast_done to parts.fastDone!!
                        parts.fastToGo.has(future) -> R.string.dial_fast_to_go to parts.fastToGo!!
                        parts.fastPast.has(past) -> R.string.dial_fast_past to parts.fastPast!!
                        parts.window.has(past) || parts.window.has(future) -> R.string.dial_window to parts.window!!
                        else -> null
                    }
                    kotlin.math.abs(d - rSleep) < w * 0.7f && parts.sleep.has(past) -> R.string.dial_sleep to parts.sleep!!
                    else -> null
                }
            }
        }) {
            val c = Offset(size.width / 2, size.height / 2)
            val w = 18.dp.toPx()
            val rOuter = size.minDimension / 2 - w * 1.6f // fast / window band
            val rSleep = rOuter - w * 1.4f // sleep band
            fun band(r: Float, from: Long, to: Long, col: Color, width: Float, dashed: Boolean = false) {
                val (start, sweep) = dialArc(from, to, zone)
                if (sweep <= 0.5f) return
                drawArc(col, start, sweep, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r),
                    style = Stroke(width, cap = StrokeCap.Round, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null))
            }
            drawCircle(track, rOuter, c, style = Stroke(w))
            drawCircle(track.copy(alpha = 0.5f), rSleep, c, style = Stroke(w * 0.6f))
            hourMarks(c, rOuter + w * 1.15f, hand)
            parts.fastPast?.let { (a, b) -> band(rOuter, a, b, fastCol.copy(alpha = 0.55f), w) }
            parts.window?.let { (a, b) -> band(rOuter, a, b, eatCol, w) }
            parts.fastToGo?.let { (a, b) -> band(rOuter, a, b, fastCol.copy(alpha = 0.3f), w, dashed = true) }
            parts.fastDone?.let { (a, b) -> band(rOuter, a, b, fastCol, w) }
            parts.sleep?.let { (a, b) -> band(rSleep, a, b, sleepCol, w * 0.6f) }
            for (e in parts.events.sortedBy { it.kind.ordinal }) {
                val rad = Math.toRadians(dialDeg(e.at, zone).toDouble())
                val p = Offset(c.x + rOuter * cos(rad).toFloat(), c.y + rOuter * sin(rad).toFloat())
                drawCircle(Color.White, w * 0.42f, p)
                drawCircle(dotCols[e.kind] ?: ink, w * 0.3f, p)
            }
            // The hand: from the rim of the middle to past the band, pointing at now.
            val rad = Math.toRadians(dialDeg(now, zone).toDouble())
            val dir = Offset(cos(rad).toFloat(), sin(rad).toFloat())
            drawLine(hand, c + dir * (rSleep - w * 0.4f), c + dir * (rOuter + w * 0.7f), 3.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(hand, 5.dp.toPx(), c + dir * (rOuter + w * 0.7f))
        }
        center()
    }
}

/** Hour ticks round the dial, with 0, 6, 12 and 18 written. */
private fun DrawScope.hourMarks(c: Offset, r: Float, ink: Color) {
    val paint = android.graphics.Paint().apply { color = ink.toArgb(); textSize = 14.dp.toPx(); typeface = android.graphics.Typeface.DEFAULT_BOLD; textAlign = android.graphics.Paint.Align.CENTER; isAntiAlias = true }
    for (h in 0 until 24) {
        val rad = Math.toRadians(-90.0 + 15.0 * h)
        val d = Offset(cos(rad).toFloat(), sin(rad).toFloat())
        if (h % 6 == 0) drawIntoCanvas { it.nativeCanvas.drawText("$h", c.x + d.x * r, c.y + d.y * r + paint.textSize / 3, paint) }
        else drawLine(ink.copy(alpha = 0.5f), c + d * (r - 3.dp.toPx()), c + d * (r + 3.dp.toPx()), 1.5.dp.toPx(), cap = StrokeCap.Round)
    }
}
