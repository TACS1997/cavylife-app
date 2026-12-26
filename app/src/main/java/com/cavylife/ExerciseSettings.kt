package com.cavylife

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private fun upd(f: (Settings) -> Settings) = App.store.update { it.copy(settings = f(it.settings)) }

@Composable
private fun SwitchRow(label: Int, on: Boolean, set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(stringResource(label), Modifier.weight(1f)); Switch(on, set)
}

@Composable
private fun Hint(r: Int) = Text(stringResource(r), style = MaterialTheme.typography.bodySmall)

/** Me → Exercise → Week and split. */
@Composable
fun ExWeekSettings(s: AppState) {
    val st = s.settings
    var open by remember { mutableStateOf<Int?>(0) }
    Accordion(R.string.days_week, 0, open, { open = it }) {
        WeekdayPicker(st.trainDays) { sel -> upd { it.copy(trainDays = sel, daysPerWeek = sel.size.takeIf { n -> n > 0 }) } }
    }
    Accordion(R.string.mk_split_q, 1, open, { open = it }) {
        if (st.trainDays.size >= 2) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { SplitPicker(st.trainDays.size, st.split) { k -> upd { it.copy(split = k) } } }
        else Hint(R.string.es_pick_days)
    }
}

/** Me → Exercise → Places and equipment. */
@Composable
fun ExPlaces(s: AppState) {
    val ctx = LocalContext.current
    var editPlace by remember { mutableStateOf<Place?>(null) }
    for (pl in s.places) Row(verticalAlignment = Alignment.CenterVertically) {
        Text((if (pl.id == 1L) "🏠 " else "🏋️ ") + placeName(ctx, pl), Modifier.weight(1f))
        Text((if (pl.equipment.size == 1) stringResource(R.string.mk_item) else stringResource(R.string.mk_items, pl.equipment.size)), style = MaterialTheme.typography.bodySmall)
        IconButton({ editPlace = pl }) { Icon(Icons.Rounded.Edit, stringResource(R.string.edit_place), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    TextButton({ editPlace = Place(0, "", setOf("body")) }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.add_place)) }
    editPlace?.let { PlaceDialog(it, s.places.size > 1) { editPlace = null } }
}

/** Me → Exercise → Workout defaults. */
@Composable
fun ExDefaults(s: AppState) {
    val st = s.settings
    var open by remember { mutableStateOf<Int?>(0) }
    Accordion(R.string.mk_time, 0, open, { open = it }) {
        val mins = listOf(20, 30, 45, 60, 75, 90)
        Segmented(mins.map { "$it" }, mins.indexOf(st.defMinutes)) { i -> upd { it.copy(defMinutes = mins[i]) } }
        Hint(R.string.es_minutes)
    }
    Accordion(R.string.mk_extras, 1, open, { open = it }) {
        SwitchRow(R.string.mk_warmup, st.defWarmup) { v -> upd { it.copy(defWarmup = v) } }
        SwitchRow(R.string.mk_cooldown, st.defCooldown) { v -> upd { it.copy(defCooldown = v) } }
        SwitchRow(R.string.mk_supersets, st.defSupersets) { v -> upd { it.copy(defSupersets = v) } }
    }
    Accordion(R.string.es_rest, 2, open, { open = it }) {
        val scales = listOf(0.75 to R.string.es_rest_short, 1.0 to R.string.es_rest_normal, 1.25 to R.string.es_rest_long)
        Segmented(scales.map { stringResource(it.second) }, scales.indexOfFirst { it.first == st.restScale }) { i -> upd { it.copy(restScale = scales[i].first) } }
        Text(stringResource(R.string.es_machine_rest), Modifier.padding(top = 8.dp))
        val extra = listOf(0, 30, 60, 90)
        Segmented(extra.map { "+$it s" }, extra.indexOf(st.machineRestSec)) { i -> upd { it.copy(machineRestSec = extra[i]) } }
        Hint(R.string.es_machine_rest_hint)
    }
}

/** Me → Exercise → Alerts and units. */
@Composable
fun ExAlerts(s: AppState) {
    val st = s.settings
    var open by remember { mutableStateOf<Int?>(0) }
    Accordion(R.string.es_alerts_only, 0, open, { open = it }) {
        SwitchRow(R.string.es_rest_sound, st.restSound) { v -> upd { it.copy(restSound = v) } }
        if (st.restSound) {
            val ctx = LocalContext.current
            Text(stringResource(R.string.es_rest_tone))
            val tones = androidx.compose.ui.res.stringArrayResource(R.array.rest_tones)
            for ((i, name) in tones.withIndex()) Row(Modifier.fillMaxWidth().clickable { upd { it.copy(restTone = i) }; Sounds.rest(ctx, i) }, verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.RadioButton(st.restTone == i, { upd { it.copy(restTone = i) }; Sounds.rest(ctx, i) })
                Text(name, Modifier.weight(1f))
                IconButton({ Sounds.rest(ctx, i) }) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.play)) }
            }
            // Volume (of the phone's media volume), with a test button.
            Text(stringResource(R.string.es_rest_volume, st.restVolume))
            Row(verticalAlignment = Alignment.CenterVertically) {
                var v by remember(st.restVolume) { mutableStateOf(st.restVolume.toFloat()) }
                androidx.compose.material3.Slider(v, { v = it }, Modifier.weight(1f), valueRange = 0f..100f, steps = 9,
                    onValueChangeFinished = { upd { it.copy(restVolume = v.toInt()) }; Sounds.rest(ctx, st.restTone) })
                IconButton({ Sounds.rest(ctx, st.restTone) }) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.play)) }
            }
            SwitchRow(R.string.es_rest_warn, st.restWarn) { v -> upd { it.copy(restWarn = v) } }
        }
        SwitchRow(R.string.es_rest_vibrate, st.restVibrate) { v -> upd { it.copy(restVibrate = v) } }
        SwitchRow(R.string.es_workout_notif, st.workoutNotif) { v -> upd { it.copy(workoutNotif = v) } }
        SwitchRow(R.string.es_screen_on, st.screenOnWorkout) { v -> upd { it.copy(screenOnWorkout = v) } }
    }
    Accordion(R.string.es_units, 1, open, { open = it }) {
        Segmented(listOf("kg", "lb"), if (st.lb) 1 else 0) { i -> upd { it.copy(lb = i == 1) } }
        Text(stringResource(R.string.es_w_step, wUnit()))
        val steps = listOf(0.5, 1.0, 1.25, 2.5, 5.0)
        Segmented(steps.map { fmtKg(it) }, steps.indexOf(st.wStep)) { i -> upd { it.copy(wStep = steps[i]) } }
        Text(stringResource(R.string.es_input))
        Segmented(listOf(stringResource(R.string.es_keypad), stringResource(R.string.es_wheel)), if (st.wheel) 1 else 0) { i -> upd { it.copy(wheel = i == 1) } }
    }
}

/** Me → Exercise → My lists: favourites, hidden, remembered weights, routines, own exercises. */
@Composable
fun ExLists(s: AppState) {
    val ctx = LocalContext.current
    val st = s.settings
    var open by remember { mutableStateOf<Int?>(null) }
    var newOwn by remember { mutableStateOf(false) }
    fun exName(id: String) = ExDb.byId(ctx, id)?.let { ExDb.name(ctx, it) } ?: id
    @Composable fun none() = Hint(R.string.es_none)
    PhotosAllRow()
    Accordion(R.string.es_favs, 0, open, { open = it }) {
        if (st.favs.isEmpty()) none()
        for (id in st.favs.sortedBy { exName(it) }) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(exName(id), Modifier.weight(1f))
            IconButton({ upd { it.copy(favs = it.favs - id) } }) { Icon(Icons.Rounded.Favorite, stringResource(R.string.favourite), tint = Color(0xFFE8505B)) }
        }
    }
    Accordion(R.string.es_hidden, 1, open, { open = it }) {
        if (st.hidden.isEmpty()) none()
        for (id in st.hidden.sortedBy { exName(it) }) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(exName(id), Modifier.weight(1f))
            IconButton({ upd { it.copy(hidden = it.hidden - id) } }) { Icon(Icons.Rounded.Visibility, stringResource(R.string.es_show_again)) }
        }
    }
    Accordion(R.string.es_weights, 2, open, { open = it }) {
        if (st.exWeights.isEmpty()) none()
        for ((id, kg) in st.exWeights.entries.sortedBy { exName(it.key) }) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(exName(id), Modifier.weight(1f))
            IconButton({ upd { it.copy(exWeights = it.exWeights + (id to (kg - wStep()).coerceAtLeast(0.0))) } }) { Icon(Icons.Rounded.Remove, null) }
            Text(fmtW(kg), fontWeight = FontWeight.SemiBold)
            IconButton({ upd { it.copy(exWeights = it.exWeights + (id to kg + wStep())) } }) { Icon(Icons.Rounded.Add, null) }
            IconButton({ upd { it.copy(exWeights = it.exWeights - id) } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    Accordion(R.string.card_routines, 3, open, { open = it }) {
        if (s.routines.isEmpty()) Hint(R.string.routines_empty)
        for (r in s.routines) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.name, Modifier.weight(1f))
            IconButton({ App.store.update { it.copy(routines = it.routines.filter { x -> x.id != r.id }) } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    Accordion(R.string.card_own, 4, open, { open = it }) {
        for (o in s.ownExercises) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(o.name); Text(muscleName(ctx, o.primary), style = MaterialTheme.typography.bodySmall) }
            IconButton({ App.store.update { it.copy(ownExercises = it.ownExercises.filter { x -> x.id != o.id }) } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        TextButton({ newOwn = true }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.new_exercise)) }
    }
    if (newOwn) OwnExerciseDialog { newOwn = false }
}

/** One-time download of every exercise photo, so pickers and the library work offline. */
@Composable
fun PhotosAllRow() {
    val ctx = LocalContext.current
    val prog = PhotoDownload.progress.value
    val left = remember(prog) { if (prog == null) PhotoDownload.missing(ctx).size else 0 }
    if (prog == null && left == 0) { Hint(R.string.photos_all_done); return }
    Part(stringResource(R.string.photos_all)) {
    if (prog != null) {
        androidx.compose.material3.LinearProgressIndicator({ prog.first.toFloat() / prog.second.coerceAtLeast(1) }, Modifier.fillMaxWidth())
        Text("${prog.first} / ${prog.second}", style = MaterialTheme.typography.bodySmall)
    } else FilledTonalButton({ PhotoDownload.start(ctx) }) {
        Text(stringResource(R.string.photos_all_btn, left, (left * 38 / 1024).coerceAtLeast(1)))
    }
    if (PhotoDownload.failed.intValue > 0 && prog == null) Text(stringResource(R.string.photos_failed, PhotoDownload.failed.intValue), color = MaterialTheme.colorScheme.error)
    }
}
