package com.cavylife

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId

/**
 * One exercise over time: best set and estimated one-rep max, a graph of the best estimate per session, the note, and
 * every session with its sets (newest first).
 */
@Composable
fun ExerciseHistoryPage(s: AppState, e: Ex, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val hist = remember(s.workouts, e.id) { exerciseHistory(s.workouts, e.id) }
    FullPage(ExDb.name(ctx, e), onClose) {
        s.settings.exNotes[e.id]?.takeIf { it.isNotBlank() }?.let { Text("📝 $it".calmIf(), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (hist.isEmpty()) { EmptyState(stringResource(R.string.exh_none)); return@FullPage }
        val weighted = hist.any { (_, sets) -> sets.any { it.kg > 0 } }
        if (weighted) {
            val best = hist.flatMap { it.second }.maxBy { e1rm(it) }
            Part(null) {
                Row {
                    for ((v, l) in listOf(fmtW(e1rm(best)) to stringResource(R.string.exh_1rm), setText(best) to stringResource(R.string.exh_best),
                        "${hist.size}" to stringResource(R.string.exh_sessions)))
                        Column(Modifier.weight(1f)) {
                            Text(v, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(l, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                }
            }
            if (hist.size >= 2) Part(stringResource(R.string.exh_graph)) {
                val pts = hist.map { (_, sets) -> sets.maxOf { e1rm(it) }.toFloat() }
                val df = dayFmt()
                LineGraph(pts, Modifier.fillMaxWidth().height(160.dp), colour = areaColour(Area.EXERCISE), yLabel = { wNum(it.toDouble()) },
                    pointLabel = { i, v -> "${df.format(Instant.ofEpochMilli(hist[i].first.start).atZone(zone))}: ${fmtW(v.toDouble())}" })
            }
        }
        Part(stringResource(R.string.history)) {
            for ((w, sets) in hist.asReversed().take(30)) Column(Modifier.padding(vertical = 4.dp)) {
                Text(dayFmt().format(Instant.ofEpochMilli(w.start).atZone(zone)), fontWeight = FontWeight.SemiBold)
                Text(sets.joinToString("  ") { setText(it, e.category == "cardio" || kindOf(e) == Kind.TIMED) + effortMark(it) },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** How a set felt, as a short mark after it: easy ↓, hard ↑. */
fun effortMark(x: SetLog) = when (x.effort) { 1 -> " ↓"; 3 -> " ↑"; else -> "" }

/** A note for an exercise (seat height, grip...), kept and shown during workouts. */
@Composable
fun ExerciseNoteDialog(s: AppState, exId: String, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(s.settings.exNotes[exId].orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.exh_note)) },
        text = { OutlinedTextField(text, { text = it.take(120) }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.exh_note_hint)) }) },
        confirmButton = { TextButton({
            App.store.update { st -> st.copy(settings = st.settings.copy(exNotes = if (text.isBlank()) st.settings.exNotes - exId else st.settings.exNotes + (exId to text.trim()))) }
            onDismiss()
        }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
