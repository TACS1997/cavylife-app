package com.cavylife

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// ---- Cavy level: a small badge (Home and Me), a page explaining it, and a popup on each new level ----

@Composable
fun rememberLevel(s: AppState): Level = remember(s.fasts, s.workouts, s.drinks, s.reads, s.settings.readGoal, s.habits.marks, s.tasks.items) { levelOf(xp(s, ZoneId.systemDefault())) }

/** "Lv 4": tap for the level page. */
@Composable
fun LevelBadge(s: AppState) {
    val lv = rememberLevel(s)
    var open by remember { mutableStateOf(false) }
    if (open) LevelDialog(s, lv) { open = false }
    Surface({ open = true }, shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(stringResource(R.string.lv_short, lv.n), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
    }
}

/** The level, the XP to the next one, how XP is earned, and what levels unlock. */
@Composable
fun LevelDialog(s: AppState, lv: Level, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.lv_level, lv.n)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LinearProgressIndicator({ lv.into.toFloat() / lv.need }, Modifier.fillMaxWidth())
                Text(stringResource(R.string.lv_xp, lv.into, lv.need, lv.n + 1), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.lv_how), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                for ((id, at) in LEVEL_ITEMS.entries.sortedBy { it.value }) ITEMS.firstOrNull { it.id == id }?.let { item ->
                    Text((if (lv.n >= at) "✓ " else "🔒 ").calmIf() + stringResource(R.string.lv_level, at) + ": " + itemName(item) +
                        (s.settings.levelSwaps[id]?.let { p -> ITEMS.firstOrNull { it.id == p } }?.let { " → " + itemName(it) } ?: ""),
                        color = if (lv.n >= at) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                for (id in swapsDue(s, lv.n)) SwapPicker(s, id) // still there if the level-up popup was closed without picking
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}

/** A new level reached: the cavy celebrates and shows what it unlocked. The first time the level is just noted. */
@Composable
fun LevelUpPopup(s: AppState) {
    val lv = rememberLevel(s)
    val seen = s.settings.levelSeen
    LaunchedEffect(seen, lv.n) { if (seen == 0) App.store.update { it.copy(settings = it.settings.copy(levelSeen = lv.n)) } }
    if (seen == 0 || lv.n <= seen || s.serious()) return
    val done = { App.store.update { it.copy(settings = it.settings.copy(levelSeen = lv.n)) } }
    val name = s.profile?.cavyName ?: "Bolota"
    AlertDialog(
        onDismissRequest = done,
        title = { Text(stringResource(R.string.lv_up_title, lv.n), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CavyView(cavyLook(s, rememberNow(), ZoneId.systemDefault()).copy(trophy = true), Modifier.size(120.dp))
                Text(cavyLine(R.string.lv_up_text, R.string.lv_up_plain, name), textAlign = TextAlign.Center)
                val due = remember { swapsDue(s, lv.n) } // kept while open, so the picker stays after a pick
                for ((id, at) in LEVEL_ITEMS) if (at in (seen + 1)..lv.n) ITEMS.firstOrNull { it.id == id }?.let {
                    if (id in due) SwapPicker(s, id)
                    else Text(stringResource(R.string.lv_unlocked, itemName(it)), fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = { TextButton(done) { Text(stringResource(R.string.ok)) } },
    )
}

/** A level gift that was already bought: pick a free item of about the same price instead. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwapPicker(s: AppState, id: String) {
    val item = ITEMS.firstOrNull { it.id == id } ?: return
    val picked = s.settings.levelSwaps[id]?.let { p -> ITEMS.firstOrNull { it.id == p } }
    if (picked != null) { Text(stringResource(R.string.lv_swapped, itemName(picked)), fontWeight = FontWeight.SemiBold); return }
    Text(stringResource(R.string.lv_swap, itemName(item)), textAlign = TextAlign.Center)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        for (c in swapChoices(s, id)) OutlinedButton({ App.store.update { swapLevelItem(it, id, c.id) }; buzz() }) { Text(itemName(c) + " · 🥕 ${c.price}".calmIf()) }
    }
}

// ---- Weekly recap: once a week a popup about the week before, and a "Last week" card ----

@Composable
private fun RecapLines(r: Recap) {
    if (r.empty) { Text(stringResource(R.string.rc_none)); return }
    // The proudest line of the week gets a star: a record, else the longest fast at goal, else the workouts.
    val best = when { r.prs > 0 -> "prs"; r.goals > 0 -> "longest"; r.workouts > 0 -> "workouts"; else -> "" }
    @Composable fun line(key: String, text: String) = Text((if (key == best) "⭐ " else "").calmIf() + text, fontWeight = if (key == best) FontWeight.Bold else FontWeight.Normal)
    if (r.fasts > 0) line("fasts", stringResource(R.string.rc_fasts, r.fasts, r.goals))
    if (r.longestMin > 0) line("longest", stringResource(R.string.rc_longest, fmtHm(r.longestMin)))
    if (r.workouts > 0) line("workouts", stringResource(R.string.rc_workouts, r.workouts, fmtHm(r.workoutMin.toLong())))
    if (r.flights > 0) line("flights", stringResource(R.string.rc_flights, r.flights))
    if (r.waterDays > 0) line("water", stringResource(R.string.rc_water, r.waterDays))
    r.weightChange?.let { line("weight", stringResource(R.string.rc_weight, "%+.1f kg".format(it))) }
    if (r.prs > 0) line("prs", stringResource(R.string.rc_prs, r.prs))
}

private fun recapText(ctx: android.content.Context, r: Recap): String = buildList {
    add(ctx.getString(R.string.rc_title))
    if (r.fasts > 0) add(ctx.getString(R.string.rc_fasts, r.fasts, r.goals))
    if (r.workouts > 0) add(ctx.getString(R.string.rc_workouts, r.workouts, fmtHm(r.workoutMin.toLong())))
    if (r.waterDays > 0) add(ctx.getString(R.string.rc_water, r.waterDays))
    if (r.prs > 0) add(ctx.getString(R.string.rc_prs, r.prs))
    add("CavyLife")
}.joinToString("\n")

@Composable
private fun shareRecap(r: Recap): () -> Unit {
    val ctx = LocalContext.current
    return { ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
        .putExtra(android.content.Intent.EXTRA_TEXT, recapText(ctx, r)), null)) }
}

/** On the first open of a new week: last week, once (only if something happened). */
@Composable
fun RecapPopup(s: AppState) {
    val zone = ZoneId.systemDefault()
    val monday = lastMonday(LocalDate.now(zone))
    if (s.settings.recapSeen >= monday.toEpochDay()) return
    val r = remember(monday) { weekRecap(s, monday, zone) }
    val done = { App.store.update { it.copy(settings = it.settings.copy(recapSeen = monday.toEpochDay())) } }
    if (r.empty) { LaunchedEffect(monday) { done() }; return }
    val share = shareRecap(r)
    AlertDialog(
        onDismissRequest = done,
        title = { Text(stringResource(R.string.rc_title)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!s.serious()) CavyView(cavyLook(s, rememberNow(), zone), Modifier.size(90.dp).align(Alignment.CenterHorizontally))
            RecapLines(r)
        } },
        confirmButton = { TextButton(done) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton({ share(); done() }) { Text(stringResource(R.string.share)) } },
    )
}

/** Progress → Insights: "Last week" card. */
@Composable
fun RecapCard(s: AppState) {
    val zone = ZoneId.systemDefault()
    val monday = lastMonday(LocalDate.now(zone))
    val r = remember(s.fasts, s.workouts, s.drinks, s.weights, monday) { weekRecap(s, monday, zone) }
    val share = shareRecap(r)
    Part(stringResource(R.string.card_recap), action = { if (!r.empty) TextButton(share) { Text(stringResource(R.string.share)) } }) { RecapLines(r) }
}

// ---- Body measurements: card on Progress → Body, a dialog to measure, a graph per part ----

@Composable
fun MeasuresCard(s: AppState) {
    val parts = stringArrayResource(R.array.measure_parts)
    val inch = useLb()
    var logging by remember { mutableStateOf(false) }
    var graph by remember { mutableStateOf<String?>(null) }
    if (logging) MeasureDialog { logging = false }
    graph?.let { p -> MeasureGraph(s, p, parts[MEASURE_PARTS.indexOf(p)]) { graph = null } }
    Part(stringResource(R.string.meas_title), action = { TextButton({ logging = true }) { Text(stringResource(R.string.meas_log)) } }) {
        val latest = latestMeasures(s.measures)
        if (latest.isEmpty()) Text(stringResource(R.string.meas_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
        for ((p, cm, change) in latest) Row(Modifier.fillMaxWidth().clickable { graph = p }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Straighten, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            Text(parts[MEASURE_PARTS.indexOf(p)], Modifier.weight(1f).padding(start = 8.dp))
            Text(lenText(cm, inch), fontWeight = FontWeight.Bold)
            change?.takeIf { it != 0.0 }?.let { Text("  " + (if (it < 0) "↓ " else "↑ ") + lenText(kotlin.math.abs(it), inch), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        // Waist-to-height ratio: under 0.5 is healthy for everyone (NICE 2022); it flags belly fat that BMI misses.
        val waist = latest.firstOrNull { it.first == "waist" }?.second
        val h = s.profile?.heightCm
        if (waist != null && h != null) (waist / h).let { r ->
            Text(stringResource(R.string.meas_whtr, "%.2f".format(r)) + " · " + stringResource(if (r < 0.5) R.string.meas_whtr_ok else if (r < 0.6) R.string.meas_whtr_up else R.string.meas_whtr_high),
                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = if (r < 0.5) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
        }
    }
}

/** cm, or inches when the app uses pounds. */
fun lenText(cm: Double, inch: Boolean) = if (inch) "%.1f in".format(cm / 2.54) else "%.1f cm".format(cm)

@Composable
private fun MeasureDialog(onDismiss: () -> Unit) {
    val parts = stringArrayResource(R.array.measure_parts)
    val inch = useLb()
    val vals = remember { mutableStateMapOf<String, String>() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.meas_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.meas_hint), style = MaterialTheme.typography.bodySmall)
                for ((i, p) in MEASURE_PARTS.withIndex()) OutlinedTextField(vals[p].orEmpty(), { vals[p] = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) },
                    Modifier.fillMaxWidth(), singleLine = true, label = { Text(parts[i] + if (inch) " (in)" else " (cm)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = { TextButton({
            val now = System.currentTimeMillis()
            val add = MEASURE_PARTS.mapIndexedNotNull { i, p -> vals[p]?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it > 0 }?.let { v ->
                Measure(now + i, now, p, if (inch) v * 2.54 else v) } }
            if (add.isNotEmpty()) App.store.update { it.copy(measures = it.measures + add) }
            onDismiss()
        }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun MeasureGraph(s: AppState, part: String, name: String, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val inch = useLb()
    val l = s.measures.filter { it.part == part }.sortedBy { it.at }
    val df = dayFmt()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (l.size >= 2) LineGraph(l.map { (if (inch) it.cm / 2.54 else it.cm).toFloat() }, Modifier.fillMaxWidth().height(150.dp), colour = areaColour(Area.WEIGHT),
                    yLabel = { "%.0f".format(it) }, pointLabel = { i, v -> "${df.format(Instant.ofEpochMilli(l[i].at).atZone(zone))}: %.1f".format(v) })
                for (m in l.asReversed().take(10)) Row {
                    Text(df.format(Instant.ofEpochMilli(m.at).atZone(zone)), Modifier.weight(1f))
                    Text(lenText(m.cm, inch), fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton({ App.store.update { it.copy(measures = it.measures.filter { x -> !(x.part == part && x.id == l.lastOrNull()?.id) }) }; onDismiss() },
            enabled = l.isNotEmpty()) { Text(stringResource(R.string.delete_last)) } },
    )
}
