package com.cavylife

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.ZoneId

/** Add or edit an entry on a whole page: when, how long and how hard, then a card per exercise with its sets. Save stays in sight. */
@Composable
fun LogEditDialog(w: Workout?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val joined = w?.parts?.isNotEmpty() == true // its length and effort come from the entries inside it
    var activity by remember { mutableStateOf(w?.activity ?: Activity.WALK) }
    var name by remember { mutableStateOf(w?.name ?: "") }
    var min by remember { mutableIntStateOf(w?.let { durationMin(it, 0) } ?: 30) }
    var intensity by remember { mutableIntStateOf(w?.intensity ?: 1) }
    var start by remember { mutableStateOf(w?.start ?: (System.currentTimeMillis() - 30 * 60_000L)) }
    var km by remember { mutableDoubleStateOf(w?.km ?: 0.0) }
    var pickTime by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf<Int?>(null) } // the exercise to change; steps.size = a new one
    var leaving by remember { mutableStateOf(false) }
    val steps = remember { mutableStateListOf(*(w?.steps ?: emptyList()).toTypedArray()) }
    fun now() = listOf(activity, name, min, intensity, start, km, steps.toList())
    val first = remember { now() }
    val leave = { if (now() == first) onDismiss() else leaving = true }
    val ok = min in 1..1440 && (activity != Activity.OTHER || name.isNotBlank())

    fun save() {
        val base = w ?: Workout(System.currentTimeMillis(), start, null, activity)
        val kept = if (activity == Activity.WEIGHTS || joined) steps.map { it.copy(sets = it.sets.map { x -> x.copy(done = true) }) }.filter { it.sets.isNotEmpty() } else base.steps
        val moved = start - base.start
        App.store.update { logWorkout(it, if (joined) base.copy(start = start, end = base.end!! + moved, steps = kept, parts = base.parts.map { p -> p.copy(start = p.start + moved, end = p.end?.plus(moved)) })
            else base.copy(start = start, end = if (w != null && min == durationMin(w, 0)) w.end!! + moved else start + min * 60_000L, activity = activity,
                name = if (activity == Activity.OTHER) name.trim() else base.name.takeIf { activity == base.activity }.orEmpty(), intensity = intensity, steps = kept,
                km = if (activity.goesFar()) km else if (activity == base.activity) base.km else 0.0)) }
        onDismiss()
    }

    Dialog(leave, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.imePadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(leave) { Icon(Icons.Rounded.Close, stringResource(R.string.cancel)) }
                    Text(stringResource(if (w == null) R.string.log_activity else R.string.edit_entry), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Button(::save, enabled = ok) { Text(stringResource(R.string.save)) }
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Part {
                        if (!joined) Box {
                            var open by remember { mutableStateOf(false) }
                            OutlinedButton({ open = true }, Modifier.fillMaxWidth()) {
                                Text("${activityEmoji(activity)} ${activityName(ctx, activity)}".calmIf(), Modifier.weight(1f)); Icon(Icons.Rounded.ArrowDropDown, null)
                            }
                            DropdownMenu(open, { open = false }) {
                                for (a in Activity.entries - Activity.STAIRS) DropdownMenuItem({ Text("${activityEmoji(a)} ${activityName(ctx, a)}".calmIf()) }, { activity = a; open = false })
                            }
                        }
                        if (activity == Activity.OTHER) OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.activity_name)) }, singleLine = true)
                        OutlinedButton({ pickTime = true }, Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.started_at, "${dayFmt().format(Instant.ofEpochMilli(start).atZone(zone))} ${fmtClock(start, zone)}"))
                        }
                        if (joined) Text(stringResource(R.string.ed_joined), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.minutes), Modifier.weight(1f))
                                EditNum("$min", stringResource(R.string.minutes), Modifier.width(150.dp), { min = (min - 1).coerceAtLeast(1) }, { min = (min + 1).coerceAtMost(1440) }) { min = it.toInt().coerceIn(0, 1440) }
                            }
                            if (activity.goesFar()) KmField(km) { km = it }
                            IntensityChips(intensity) { intensity = it }
                        }
                    }
                    if (activity == Activity.WEIGHTS || joined) {
                        for (i in steps.indices) ExerciseEditCard(steps[i], i > 0, i < steps.lastIndex, { steps[i] = it }, { by -> steps.add(i + by, steps.removeAt(i)) }, { picking = i }, { steps.removeAt(i) })
                        OutlinedButton({ picking = steps.size }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.add_exercise)) }
                    }
                }
            }
        }
    }
    if (pickTime) TimeDialog(stringResource(R.string.started), "", start, { pickTime = false }, anyDate = true) { start = it; pickTime = false; null }
    picking?.let { i -> ExercisePicker(remember { ExDb.all(ctx) }, { picking = null }) { e ->
        val timed = e.timedOwn || e.category == "stretching" || e.category == "cardio"
        val old = steps.getOrNull(i)
        val new = Step(e.id, listOf(SetLog(if (e.category == "cardio") 600 else if (timed) 30 else 10, 0.0, true)), timed = timed)
        // Changing keeps the sets when both are counted the same way.
        if (old == null) steps.add(new) else steps[i] = if (old.timed == timed) old.copy(exId = e.id) else new
        picking = null
    } }
    if (leaving) AlertDialog({ leaving = false }, title = { Text(stringResource(R.string.ed_leave)) },
        confirmButton = { TextButton({ leaving = false; onDismiss() }) { Text(stringResource(R.string.discard), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ leaving = false }) { Text(stringResource(R.string.ed_stay)) } })
}

/** One exercise while editing: photo, name and ⋮ (change, move, delete), a table of its sets, + Set. */
@Composable
private fun ExerciseEditCard(st: Step, up: Boolean, down: Boolean, set: (Step) -> Unit, move: (Int) -> Unit, onChange: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val e = remember(st.exId) { ExDb.byId(ctx, st.exId) }
    val cardio = st.timed && e?.category == "cardio"
    val stack = e?.let { stackOf(it) } ?: 0
    fun put(j: Int, n: SetLog) = set(st.copy(sets = st.sets.mapIndexed { k, o -> if (k == j) n else o }))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (e != null) ExThumb(e, Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)))
                Text(e?.let { ExDb.name(ctx, it) } ?: st.exId, Modifier.weight(1f).padding(start = 12.dp), fontWeight = FontWeight.SemiBold)
                Box {
                    var menu by remember { mutableStateOf(false) }
                    IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.ed_change)) }, { menu = false; onChange() })
                        if (up) DropdownMenuItem({ Text(stringResource(R.string.ed_up)) }, { menu = false; move(-1) })
                        if (down) DropdownMenuItem({ Text(stringResource(R.string.ed_down)) }, { menu = false; move(1) })
                        DropdownMenuItem({ Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }, { menu = false; onDelete() })
                    }
                }
            }
            val a = if (cardio) "min" else if (st.timed) "s" else stringResource(R.string.reps)
            val b = if (cardio) kmUnit() else if (st.timed) null else wUnit()
            Row(Modifier.padding(top = 8.dp, end = 40.dp)) {
                Text("#", Modifier.width(24.dp), style = MaterialTheme.typography.labelMedium)
                for (h in listOfNotNull(a, b)) Text(h, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            }
            for ((j, x) in st.sets.withIndex()) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${j + 1}", Modifier.width(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                val by = if (cardio) 60 else if (st.timed) 5 else 1
                val top = if (cardio) 36_000 else if (st.timed) 3600 else 999
                fun reps(v: Int) = put(j, x.copy(reps = v.coerceIn(1, top)))
                EditNum(if (cardio) fmtKg(x.reps / 60.0) else "${x.reps}", a, Modifier.weight(1f), { reps(x.reps - by) }, { reps(x.reps + by) }) { reps(if (cardio) Math.round(it * 60).toInt() else it.toInt()) }
                if (cardio) KmField(x.km, Modifier.weight(1f).padding(vertical = 2.dp), st.sets.size) { put(j, x.copy(km = it)) }
                else if (!st.timed) {
                    fun kg(v: Double) = put(j, x.copy(kg = v.coerceAtLeast(0.0)))
                    fun nudge(d: Int) = kg(if (stack > 0 && (x.kg > 0 || d > 0)) stackMove(x.kg, stack, if (x.kg > 0) d else 0) else typedKg((wNum(x.kg).toDouble() + d).coerceAtLeast(0.0)))
                    EditNum(wNum(x.kg), wUnit(), Modifier.weight(1f), { nudge(-1) }, { nudge(1) }) { kg(typedKg(it, stack)) }
                }
                IconButton({ set(st.copy(sets = st.sets.filterIndexed { k, _ -> k != j }, pSets = if (st.pSets.size == st.sets.size) st.pSets.filterIndexed { k, _ -> k != j } else st.pSets)) }, Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.remove_set), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton({ set(st.copy(sets = st.sets + (st.sets.lastOrNull() ?: SetLog(st.repsLo)).again().copy(done = true))) }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.add_set)) }
        }
    }
}

/** − number +, the number can be typed too (blank or bad input is ignored). */
@Composable
private fun EditNum(shown: String, what: String, modifier: Modifier, minus: () -> Unit, plus: () -> Unit, type: (Double) -> Unit) {
    var t by remember(shown) { mutableStateOf(shown) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(minus, Modifier.size(38.dp)) { Icon(Icons.Rounded.Remove, stringResource(R.string.sh_less) + " " + what, Modifier.size(20.dp)) }
        BasicTextField(t, { v -> t = v.filter { it.isDigit() || it == '.' || it == ',' }.take(5); t.toNum()?.let(type) },
            Modifier.weight(1f).padding(vertical = 2.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surface).padding(vertical = 10.dp), singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        IconButton(plus, Modifier.size(38.dp)) { Icon(Icons.Rounded.Add, stringResource(R.string.sh_more) + " " + what, Modifier.size(20.dp)) }
    }
}

/** The other finished entries of [w]'s day. */
fun sameDay(s: AppState, w: Workout, zone: ZoneId): List<Workout> {
    fun day(x: Workout) = Instant.ofEpochMilli(x.start).atZone(zone).toLocalDate()
    return s.workouts.filter { it.id != w.id && it.end != null && it.counts() && day(it) == day(w) }.sortedBy { it.start }
}

/** Pick which entries of the same day become one workout with [w]. */
@Composable
fun JoinDialog(s: AppState, w: Workout, onDismiss: () -> Unit, onJoin: (Set<Long>) -> Unit) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val list = sameDay(s, w, zone)
    var sel by remember { mutableStateOf(if (list.size == 1) setOf(list[0].id) else emptySet()) }
    AlertDialog(onDismiss, title = { Text(stringResource(R.string.join_with)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            for (x in list) {
                fun flip() { sel = if (x.id in sel) sel - x.id else sel + x.id }
                Row(Modifier.fillMaxWidth().clickable { flip() }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(x.id in sel, { flip() })
                    Column(Modifier.weight(1f)) {
                        Text(workoutTitle(ctx, x), fontWeight = FontWeight.SemiBold)
                        Text("${fmtClock(x.start, zone)} · ${lengthText(x, 0)}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }, confirmButton = { TextButton({ onJoin(sel + w.id) }, enabled = sel.isNotEmpty()) { Text(stringResource(R.string.join)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}
