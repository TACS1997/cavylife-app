package com.cavylife

import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.layout.height
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** Finished entries that count (walks under 10 min are left out), newest first. */
fun logEntries(s: AppState) = s.workouts.filter { it.end != null && it.counts() }.sortedByDescending { it.start }

/** Move → Activity log card: the last 3, See all, and a "join these?" suggestion. */
@Composable
fun ActivityLogCard(s: AppState) {
    val done = logEntries(s)
    var all by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Workout?>(null) }
    if (LocalHalf.current) {
        val ctx = LocalContext.current
        val last = done.firstOrNull()
        HalfCard(Icons.Rounded.EditNote, stringResource(R.string.card_log), last?.let { "${it.emoji.ifEmpty { activityEmoji(it.activity) }} ${workoutTitle(ctx, it)}".calmIf() },
            last?.let { "${dayFmt().format(Instant.ofEpochMilli(it.start).atZone(ZoneId.systemDefault()))} · ${lengthText(it, 0)}" } ?: stringResource(R.string.log_empty),
            onClick = last?.let { { detail = it } }) {
            for (w in done.drop(1).take(2)) Text("${w.emoji.ifEmpty { activityEmoji(w.activity) }} ${workoutTitle(ctx, w)} · ${dayFmt().format(Instant.ofEpochMilli(w.start).atZone(ZoneId.systemDefault()))}".calmIf(),
                Modifier.clickable { detail = w }, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (done.isNotEmpty()) OutlinedButton({ all = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.see_all, done.size), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
    } else ExCard(stringResource(R.string.card_log), {
        // ⋮ instead of long-pressing a row (long-press is for arranging cards now).
        if (done.isNotEmpty()) androidx.compose.foundation.layout.Box {
            var menu by remember { mutableStateOf(false) }
            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
                androidx.compose.material3.DropdownMenuItem({ Text(stringResource(R.string.see_all, done.size)) }, { menu = false; all = true })
            }
        }
    }) {
        duplicateGroup(s)?.let { ids -> DuplicateCard(s, ids) } ?: joinSuggestion(s)?.let { ids -> JoinSuggestionCard(s, ids) }
        if (done.isEmpty()) EmptyState(stringResource(R.string.log_empty))
        for (w in done.take(3)) LogRow(s, w, selected = null, onClick = { detail = w }, onLong = null)
        if (done.size > 3) TextButton({ all = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.see_all, done.size)) }
    }
    if (all) LogAllDialog(s) { all = false }
    detail?.let { d -> s.workouts.firstOrNull { it.id == d.id }?.let { WorkoutPage(s, it) { detail = null } } ?: run { detail = null } }
}

/** The same entry twice (e.g. imported from two apps): keep one? */
@Composable
private fun DuplicateCard(s: AppState, ids: List<Long>) {
    val ctx = LocalContext.current
    val w = s.workouts.first { it.id == ids.first() }
    Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(12.dp)) {
            Text(stringResource(R.string.dupes_q, ids.size, workoutTitle(ctx, w)), fontWeight = FontWeight.SemiBold)
            val zone = ZoneId.systemDefault()
            Text("${dayFmt().format(Instant.ofEpochMilli(w.start).atZone(zone))} ${fmtClock(w.start, zone)} · ${lengthText(w, 0)}", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton({ App.store.update { it.copy(keepDupes = it.keepDupes + ids) } }) { Text(stringResource(R.string.keep_both)) }
                TextButton({ App.store.update { keepOne(it, ids) }; buzz() }) { Text(stringResource(R.string.keep_one)) }
            }
        }
    }
}

/** Join, with Undo for a few seconds (Split stays in the entry afterwards). */
private fun joinWithUndo(scope: kotlinx.coroutines.CoroutineScope, ctx: android.content.Context, ids: Set<Long>) {
    val first = App.store.state.value.workouts.filter { it.id in ids }.minByOrNull { it.start }?.id ?: return
    App.store.update { joinWorkouts(it, ids) }
    buzz()
    scope.launch { offerUndo(ctx.getString(R.string.joined), ctx.getString(R.string.undo)) { App.store.update { splitWorkout(it, first) } } }
}

@Composable
private fun JoinSuggestionCard(s: AppState, ids: List<Long>) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val parts = s.workouts.filter { it.id in ids }.sortedBy { it.start }
    Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(12.dp)) {
            Text(stringResource(R.string.join_q, parts.size), fontWeight = FontWeight.SemiBold)
            Text(parts.joinToString(" + ") { "${activityEmoji(it.activity)} ${workoutTitle(ctx, it)}" }.calmIf(), style = MaterialTheme.typography.bodySmall, maxLines = 3)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton({ App.store.update { it.copy(noJoin = it.noJoin + ids.drop(1)) } }) { Text(stringResource(R.string.no_thanks)) }
                TextButton({ joinWithUndo(scope, ctx, ids.toSet()) }) { Text(stringResource(R.string.join)) }
            }
        }
    }
}

/** One entry: emoji, title (gym: focus + exercises), day, time, length, kcal. [selected] non-null = selection mode. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LogRow(s: AppState, w: Workout, selected: Boolean?, onClick: () -> Unit, onLong: (() -> Unit)?) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val fmt = dayFmt()
    Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = onLong, onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (selected != null) Checkbox(selected, { onClick() })
        if (!LocalSerious.current) Text(w.emoji.ifEmpty { activityEmoji(w.activity) }, fontSize = 22.sp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            ScrollText(workoutTitle(ctx, w), fontWeight = FontWeight.SemiBold)
            val hr = w.avgHr?.let { " · ❤️ $it" } ?: ""
            Text("${fmt.format(Instant.ofEpochMilli(w.start).atZone(zone))} ${fmtClock(w.start, zone)} · ${lengthText(w, 0)} · ~${kcal(w, metKg(s), 0)} kcal$hr" +
                (s.partners.firstOrNull { it.id == w.partner }?.let { " · 💞 ${it.name}".calmIf() } ?: ""),
                style = MaterialTheme.typography.bodySmall)
            // Gym: the exercises with their best set, and what was lifted.
            val main = w.steps.filter { it.kind == "main" && it.sets.any { x -> x.done } }
            if (main.isNotEmpty()) {
                val lifted = main.filter { !it.timed }.sumOf { st -> st.sets.filter { it.done && !it.warm }.sumOf { it.kg * it.reps } }
                Text(main.joinToString(" · ") { st -> (ExDb.byId(ctx, st.exId)?.let { ExDb.name(ctx, it) } ?: st.exId) + " " +
                    (st.sets.filter { it.done && !it.warm }.maxByOrNull { it.kg * 1000 + it.reps }?.let { setText(it, st.timed) } ?: "") } +
                    (if (lifted > 0) " · " + fmtW(Math.round(lifted).toDouble()) else ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Every entry, full screen. Long-press to select; then Join or Delete. */
@Composable
private fun LogAllDialog(s: AppState, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sel = remember { mutableStateListOf<Long>() }
    var detail by remember { mutableStateOf<Workout?>(null) }
    var askDelete by remember { mutableStateOf(false) }
    var view by remember { mutableIntStateOf(0) } // list, calendar, stats
    if (askDelete) ConfirmDelete(sel.size, { askDelete = false }) {
        askDelete = false
        val gone = s.workouts.filter { it.id in sel }
        App.store.update { st -> sel.fold(st) { a, id -> deleteWorkout(a, id) } }
        sel.clear()
        scope.launch { offerUndo(ctx.getString(R.string.deleted_n, gone.size), ctx.getString(R.string.undo)) { App.store.update { restoreWorkouts(it, gone) } } }
    }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ if (sel.isEmpty()) onDismiss() else sel.clear() }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                    Text(if (sel.isEmpty()) stringResource(R.string.card_log) else stringResource(R.string.n_selected, sel.size),
                        style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    if (sel.size >= 2) TextButton({ joinWithUndo(scope, ctx, sel.toSet()); sel.clear() }) { Text(stringResource(R.string.join)) }
                    if (sel.isNotEmpty()) IconButton({ askDelete = true }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                HistoryViews(s, view, { view = it; sel.clear() }, { detail = it }) { done ->
                    if (sel.isEmpty()) Text(stringResource(R.string.log_hint), Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (done.isEmpty()) EmptyState(stringResource(R.string.log_none_found))
                    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                        items(done, key = { it.id }) { w ->
                            fun toggle() { if (w.id in sel) sel.remove(w.id) else sel.add(w.id) }
                            LogRow(s, w, if (sel.isEmpty()) null else w.id in sel, onClick = { if (sel.isEmpty()) detail = w else toggle() }, onLong = ::toggle)
                        }
                    }
                }
            }
        }
    }
    detail?.let { d -> s.workouts.firstOrNull { it.id == d.id }?.let { WorkoutPage(s, it) { detail = null } } ?: run { detail = null } }
}

/** Put deleted entries back (and let their Health Connect sessions be imported again). */
fun restoreWorkouts(s: AppState, ws: List<Workout>) =
    s.copy(workouts = (s.workouts + ws.filter { w -> s.workouts.none { it.id == w.id } }).sortedBy { it.start }, hcGone = s.hcGone - ws.mapNotNull { it.hcId }.toSet())


/** Add or edit an entry: type, start, length, intensity; for a gym workout also its exercises and sets. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogEditDialog(w: Workout?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    var activity by remember { mutableStateOf(w?.activity ?: Activity.WALK) }
    var name by remember { mutableStateOf(w?.name ?: "") }
    var minutes by remember { mutableStateOf(w?.let { durationMin(it, 0).toString() } ?: "30") }
    var intensity by remember { mutableIntStateOf(w?.intensity ?: 1) }
    var start by remember { mutableStateOf(w?.start ?: (System.currentTimeMillis() - 30 * 60_000L)) }
    var km by remember { mutableDoubleStateOf(w?.km ?: 0.0) }
    var pickTime by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val steps = remember { mutableStateListOf(*(w?.steps ?: emptyList()).toTypedArray()) }
    val min = minutes.toIntOrNull()?.takeIf { it in 1..1440 }
    val fmt = dayFmt()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (w == null) R.string.log_activity else R.string.edit_entry)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (a in Activity.entries - Activity.STAIRS) OneChip(activity == a, { activity = a }, { Text("${activityEmoji(a)} ${activityName(ctx, a)}".calmIf()) })
                }
                if (activity == Activity.OTHER) OutlinedTextField(name, { name = it.take(30) }, label = { Text(stringResource(R.string.activity_name)) }, singleLine = true)
                TextButton({ pickTime = true }) { Text(stringResource(R.string.started_at, "${fmt.format(Instant.ofEpochMilli(start).atZone(zone))} ${fmtClock(start, zone)}")) }
                NumField(minutes, { minutes = it }, stringResource(R.string.minutes))
                if (activity.goesFar()) KmField(km) { km = it }
                IntensityChips(intensity) { intensity = it }
                if (activity == Activity.WEIGHTS) {
                    Text(stringResource(R.string.exercises), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
                    for ((i, st) in steps.withIndex()) {
                        val e = ExDb.byId(ctx, st.exId)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(e?.let { ExDb.name(ctx, it) } ?: st.exId, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            IconButton({ steps.removeAt(i) }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        for ((j, set) in st.sets.withIndex()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            fun put(n: SetLog) { steps[i] = st.copy(sets = st.sets.mapIndexed { k, o -> if (k == j) n else o }) }
                            if (e?.category == "cardio" && st.timed) {
                                SmallNum(fmtKg(set.reps / 60.0), "min", Modifier.weight(1f)) { v -> v.toNum()?.let { put(set.copy(reps = Math.round(it * 60).toInt().coerceIn(1, 36_000))) } }
                                KmField(set.km, Modifier.weight(1f), st.sets.size) { put(set.copy(km = it)) }
                            } else SmallNum("${set.reps}", if (st.timed) "s" else stringResource(R.string.reps), Modifier.weight(1f)) { v -> v.toIntOrNull()?.let { put(set.copy(reps = it.coerceIn(1, if (st.timed) 3600 else 999))) } }
                            if (!st.timed) SmallNum(wNum(set.kg), wUnit(), Modifier.weight(1f)) { v -> v.toNum()?.let { put(set.copy(kg = typedKg(it.coerceAtLeast(0.0)))) } }
                            IconButton({ steps[i] = st.copy(sets = st.sets.filterIndexed { k, _ -> k != j }) }) { Icon(Icons.Rounded.Close, stringResource(R.string.delete)) }
                        }
                        TextButton({ steps[i] = st.copy(sets = st.sets + (st.sets.lastOrNull() ?: SetLog(st.repsLo)).again().copy(done = true)) }) {
                            Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.add_set))
                        }
                    }
                    TextButton({ adding = true }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.add_exercise)) }
                }
            }
        },
        confirmButton = {
            TextButton({
                val base = w ?: Workout(System.currentTimeMillis(), start, null, activity)
                val kept = if (activity == Activity.WEIGHTS) steps.map { it.copy(sets = it.sets.map { x -> x.copy(done = true) }) }.filter { it.sets.isNotEmpty() } else base.steps
                App.store.update { logWorkout(it, base.copy(start = start, end = start + min!! * 60_000L, activity = activity,
                    name = if (activity == Activity.OTHER) name.trim() else base.name.takeIf { activity == base.activity }.orEmpty(), intensity = intensity, steps = kept, km = if (activity.goesFar()) km else if (activity == base.activity) base.km else 0.0)) }
                onDismiss()
            }, enabled = min != null && (activity != Activity.OTHER || name.isNotBlank())) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (pickTime) TimeDialog(stringResource(R.string.started), "", start, { pickTime = false }) { start = it; pickTime = false; null }
    if (adding) ExercisePicker(remember { ExDb.all(ctx) }, { adding = false }) { e ->
        steps.add(Step(e.id, listOf(SetLog(10, 0.0, true)), timed = e.timedOwn || e.category == "stretching")); adding = false
    }
}

/** A small number box that saves as you type (blank or bad input is ignored). */
@Composable
private fun SmallNum(value: String, unit: String, modifier: Modifier, set: (String) -> Unit) {
    var t by remember(value) { mutableStateOf(value) }
    OutlinedTextField(t, { t = it.take(6); set(it.replace(',', '.')) }, modifier, singleLine = true, suffix = { Text(unit) },
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
}

/** Delete [n] entries? (they can still be brought back with Undo right after). */
@Composable
fun ConfirmDelete(n: Int, onDismiss: () -> Unit, onYes: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.delete_entries_q, n)) },
    confirmButton = { TextButton(onYes) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
)

/** Health Connect sessions the app skips, each with Bring back (sessions deleted on purpose can stay gone). */
@Composable
fun RemovedImportsDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val s by App.store.state.collectAsStateWithLifecycle()
    var list by remember { mutableStateOf<List<Workout>?>(null) }
    LaunchedEffect(Unit) { list = runCatching { Health.removedImports(ctx) }.getOrDefault(emptyList()) }
    val zone = ZoneId.systemDefault()
    val fmt = dayFmt()
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.hc_removed)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.hc_removed_note), style = MaterialTheme.typography.bodySmall)
            val l = list
            when {
                l == null -> CircularProgressIndicator(Modifier.padding(16.dp))
                l.none { w -> s.hcGone.contains(w.hcId) } -> Text(stringResource(R.string.hc_removed_none), Modifier.padding(top = 12.dp))
                else -> for (w in l.filter { s.hcGone.contains(it.hcId) }) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!LocalSerious.current) { Text(activityEmoji(w.activity), fontSize = 22.sp); Spacer(Modifier.width(8.dp)) }
                    Column(Modifier.weight(1f)) {
                        Text(workoutTitle(ctx, w), fontWeight = FontWeight.SemiBold)
                        Text("${fmt.format(Instant.ofEpochMilli(w.start).atZone(zone))} ${fmtClock(w.start, zone)} · ${lengthText(w, 0)}", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton({ App.store.update { bringBack(it, w) } }) { Text(stringResource(R.string.bring_back)) }
                }
            }
        }
    }, confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.close)) } })
}

/**
 * A workout on a whole page: when (day, start → end, length), where (place), effort (kcal, sets, volume, heart rate),
 * the muscles it worked, and every exercise with its sets (🏆 where a record was set). "More" has edit, share and delete.
 */
@Composable
fun WorkoutPage(s: AppState, w: Workout, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val scope = rememberCoroutineScope()
    var routineName by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    val recList = remember(s.workouts) { records(s.workouts).filter { it.at == w.start } }
    val recs = recList.map { it.exId }.toSet()
    var showRecs by remember { mutableStateOf(false) }
    // The records of this workout: each exercise's new best set and the best before it.
    if (showRecs) {
        val before = remember(s.workouts) { records(s.workouts.filter { it.start < w.start }).associateBy { it.exId } }
        androidx.compose.material3.AlertDialog(onDismissRequest = { showRecs = false }, title = { Text(("🏆 " + stringResource(R.string.wp_records, recList.size)).calmIf()) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (r in recList) {
                    val st = w.steps.firstOrNull { it.exId == r.exId }
                    Column {
                        Text(ExDb.byId(ctx, r.exId)?.let { ExDb.name(ctx, it) } ?: r.exId, fontWeight = FontWeight.SemiBold)
                        Text(setText(r.set, st?.timed == true) + "  " + (before[r.exId]?.let { stringResource(R.string.wp_rec_was, setText(it.set, st?.timed == true)) }
                            ?: stringResource(R.string.wp_rec_first)), style = MaterialTheme.typography.bodySmall)
                    }
                }
            } },
            confirmButton = { TextButton({ showRecs = false }) { Text(stringResource(R.string.close)) } })
    }
    val main = w.steps.filter { it.kind == "main" }
    val sets = main.sumOf { st -> st.sets.count { it.done && !it.warm } }
    val volume = main.sumOf { st -> st.sets.filter { it.done && !it.warm }.sumOf { it.kg * it.reps } }
    val muscles = main.mapNotNull { ExDb.byId(ctx, it.exId)?.primary?.firstOrNull() }.toSet()
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.close)) }
                    Text("${w.emoji.ifEmpty { activityEmoji(w.activity) }} ${workoutTitle(ctx, w)}".calmIf(), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Part(stringResource(R.string.wp_when)) {
                    Text(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", LocalConfiguration.current.locales[0]).format(Instant.ofEpochMilli(w.start).atZone(zone)),
                        fontWeight = FontWeight.SemiBold)
                    Text("${fmtClock(w.start, zone)} → ${w.end?.let { fmtClock(it, zone) } ?: "…"} · ${lengthText(w, 0)}")
                }
                w.place?.let { id -> s.places.firstOrNull { it.id == id } }?.let { p -> Part(stringResource(R.string.wp_where)) { Text(placeName(ctx, p), fontWeight = FontWeight.SemiBold) } }
                Part(stringResource(R.string.wp_effort)) {
                    if (main.isNotEmpty() && !LocalSerious.current) SetSlices(w, 140.dp, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 4.dp), tappable = true) // one slice per set, one colour per exercise
                    Text(stringResource(R.string.today_move, durationMin(w, 0), kcal(w, metKg(s), 0)))
                    paceText(w)?.let { Text(it) }
                    if (main.isNotEmpty()) Text(stringResource(R.string.wp_sets_volume, sets, "%.0f".format(volume)))
                    if (w.avgHr != null) Text(stringResource(R.string.heart_rate, w.avgHr, w.maxHr ?: w.avgHr))
                    if (recs.isNotEmpty()) Text(("🏆 " + stringResource(R.string.wp_records, recs.size)).calmIf() + " ›", Modifier.clickable { showRecs = true },
                        color = LocalAccentText.current, fontWeight = FontWeight.SemiBold)
                    if (w.source == "healthconnect") Text(stringResource(R.string.from_hc), style = MaterialTheme.typography.bodySmall)
                    // A joined entry: each part with its own time and calories.
                    for (pt in w.parts.filter { it.steps.isEmpty() }) Text("${pt.emoji.ifEmpty { activityEmoji(pt.activity) }} ${activityName(ctx, pt)} · ${fmtClock(pt.start, zone)} · " +
                        ("${lengthText(pt, 0)} · ~${kcal(pt, metKg(s), 0)} kcal" + (pt.avgHr?.let { " · ❤️ $it" } ?: "")).calmIf(), fontWeight = FontWeight.SemiBold)
                }
                // Couples: what the partner did, exercise by exercise.
                s.partners.firstOrNull { it.id == w.partner }?.let { p -> Part(stringResource(R.string.cp_with, p.name)) {
                    for (st in w.steps.filter { it.pSets.isNotEmpty() }) ExDb.byId(ctx, st.exId)?.let { e ->
                        Text(ExDb.name(ctx, e), fontWeight = FontWeight.SemiBold)
                        Text(st.pSets.joinToString("  ") { setText(it, st.timed) }, style = MaterialTheme.typography.bodySmall)
                    }
                } }
                if (muscles.isNotEmpty()) Part(stringResource(R.string.wp_muscles)) {
                    MiniBody(muscles, Modifier.fillMaxWidth().height(180.dp))
                    Text(muscles.joinToString(" · ") { muscleName(ctx, it) }, style = MaterialTheme.typography.bodySmall)
                }
                if (w.steps.isNotEmpty()) Part(stringResource(R.string.wp_exercises)) {
                    for (st in w.steps) {
                        val e = ExDb.byId(ctx, st.exId) ?: continue
                        Text(((if (st.exId in recs) "🏆 " else "") + ExDb.name(ctx, e)).calmIf(), fontWeight = FontWeight.SemiBold)
                        Text(st.sets.joinToString("  ") { setText(it, st.timed) }, style = MaterialTheme.typography.bodySmall)
                    }
                }
                // Actions right on the page: edit comes back here updated; delete closes the page.
                routineName?.let { OutlinedTextField(it, { v -> routineName = v.take(30) }, label = { Text(stringResource(R.string.routine_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                if (routineName != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ routineName = null }, Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
                    Button({ App.store.update { saveRoutine(it, w, routineName!!.trim(), System.currentTimeMillis()) }; routineName = null }, Modifier.weight(1f),
                        enabled = routineName!!.isNotBlank()) { Text(stringResource(R.string.save)) }
                } else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({ editing = true }) { Text(stringResource(R.string.edit)) }
                    FilledTonalButton({ sharing = true }) { Text(stringResource(R.string.share)) }
                    if (w.steps.isNotEmpty()) FilledTonalButton({ routineName = "" }) { Text(stringResource(R.string.save_routine)) }
                    if (w.parts.isNotEmpty()) FilledTonalButton({ App.store.update { splitWorkout(it, w.id) }; onDismiss() }) { Text(stringResource(R.string.split)) }
                    OutlinedButton({ askDelete = true }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    if (editing) { if (w.activity == Activity.STAIRS) StairsDialog(s, w) { editing = false } else LogEditDialog(w) { editing = false } }
    if (sharing) ShareDialog(s, w) { sharing = false }
    if (askDelete) ConfirmDelete(1, { askDelete = false }) {
        askDelete = false
        App.store.update { deleteWorkout(it, w.id) }
        onDismiss()
        scope.launch { offerUndo(ctx.getString(R.string.deleted_n, 1), ctx.getString(R.string.undo)) { App.store.update { restoreWorkouts(it, listOf(w)) } } }
    }
}
