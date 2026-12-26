package com.cavylife

import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.ZoneId

private fun hm(min: Int) = "%02d:%02d".format(min / 60, min % 60)

/**
 * Home card: the next dose big (Taken, ⋯ for Skip / Snooze, a small ⚠ when there is something to know), today's other
 * doses as small chips (tap for Taken / Skip / Undo), the on-time streak. ⚙ opens the medicine page.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedsCard(s: AppState, now: Long, zone: ZoneId) {
    var open by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var warn by remember { mutableStateOf<Pair<Med, Long>?>(null) }
    var refills by remember { mutableStateOf(false) }
    var timeOf by remember { mutableStateOf<Pair<Med, Long>?>(null) } // "Taken earlier": when
    val today = dosesToday(s, now, zone).sortedBy { (m, due) -> doseAt(s, m.id, due) }
    val next = today.firstOrNull { (m, due) -> doseLog(s, m.id, due) == null }
    if (LocalHalf.current) {
        val title = stringResource(R.string.med_title)
        when {
            s.meds.isEmpty() -> HalfCard(Icons.Rounded.Medication, title, null, stringResource(R.string.med_none)) {
                FilledTonalButton({ adding = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.med_add), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
            next == null -> HalfCard(Icons.Rounded.Medication, title, if (today.isEmpty()) null else "✅", stringResource(if (today.isEmpty()) R.string.med_none_today else R.string.med_all_done), onClick = { open = true }) {
                medStreak(s, now, zone).takeIf { it > 0 }?.let { Text(stringResource(R.string.med_streak, it), style = MaterialTheme.typography.bodySmall) }
            }
            else -> {
                val (m, due) = next
                val taken = today.count { (mm, d) -> doseLog(s, mm.id, d)?.taken == true }
                val sub = listOfNotNull(m.dose.ifBlank { null }, when (m.food) { 1 -> stringResource(R.string.med_with_food); 2 -> stringResource(R.string.med_empty); else -> null })
                HalfCard(Icons.Rounded.Medication, title, m.name, listOfNotNull(stringResource(R.string.med_next, fmtClock(doseAt(s, m.id, due), zone)), sub.joinToString(" · ").ifBlank { null },
                    if (today.size > 1) stringResource(R.string.taken_of, taken, today.size) else null).joinToString("\n"), onClick = { open = true }) {
                    // The rest of today's doses still to come, then the on-time streak.
                    for ((om, od) in today.filter { (mm, d) -> doseLog(s, mm.id, d) == null && !(mm.id == m.id && d == due) }.take(3))
                        Text("${fmtClock(doseAt(s, om.id, od), zone)} · ${om.name}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    medStreak(s, now, zone).takeIf { it > 0 }?.let { Text(stringResource(R.string.med_streak, it), style = MaterialTheme.typography.bodySmall) }
                    daysLeft(m)?.let { Text(stringResource(R.string.med_days_left, it), style = MaterialTheme.typography.bodySmall) }
                    val week = s.doseLogs.count { it.medId == m.id && it.taken && it.at > now - 7 * 86_400_000L }
                    Text(stringResource(R.string.med_week_taken, week), style = MaterialTheme.typography.bodySmall)
                    Button({ App.store.update { takeDose(it, m.id, due, System.currentTimeMillis()) }; buzz() }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Check, null); Text(" " + stringResource(R.string.med_taken), maxLines = 1)
                    }
                }
            }
        }
        if (open) MedsDialog(s) { open = false }
        if (adding) MedEditDialog(null) { adding = false }
        return
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CardHeader(Icons.Rounded.Medication, stringResource(R.string.med_title), action = {
                if (s.meds.any { needsRefill(it) }) IconButton({ refills = true }) { Icon(Icons.Rounded.Inventory2, stringResource(R.string.med_refill_title)) }
                if (s.meds.isNotEmpty()) IconButton({ open = true }) { Icon(Icons.Rounded.Settings, stringResource(R.string.med_manage), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            })
            if (s.meds.isNotEmpty() && !LocalSerious.current) PillBox(s, now, zone, big = false) // this week's pill box
            if (s.meds.isEmpty()) {
                Text(stringResource(R.string.med_none), style = MaterialTheme.typography.bodySmall)
                FilledTonalButton({ adding = true }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.med_add)) }
            } else if (next == null) {
                Text(stringResource(if (today.isEmpty()) R.string.med_none_today else R.string.med_all_done), style = MaterialTheme.typography.bodyLarge)
            } else {
                // One compact row: what and when on the left, Taken (and more) on the right.
                val (m, due) = next
                val at = doseAt(s, m.id, due)
                val warning = foodClash(s, m, at) != null || emptyStomachClash(s, m, at)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (m.insulin && s.has(Module.DIABETES) && s.activeFast != null)
                            Text(stringResource(R.string.med_insulin_fast), style = MaterialTheme.typography.bodySmall, color = Color(0xFFD9443F))
                        Text(stringResource(R.string.med_next, fmtClock(at, zone)), style = MaterialTheme.typography.labelMedium, color = LocalAccentText.current)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            if (warning) IconButton({ warn = m to due }, Modifier.size(32.dp)) { Icon(Icons.Rounded.WarningAmber, stringResource(R.string.med_warning), tint = Color(0xFFE0A93B)) }
                        }
                        val sub = listOfNotNull(m.dose.ifBlank { null }, when (m.food) { 1 -> stringResource(R.string.med_with_food); 2 -> stringResource(R.string.med_empty); else -> null })
                        if (sub.isNotEmpty()) Text(sub.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button({ App.store.update { takeDose(it, m.id, due, System.currentTimeMillis()) }; buzz() }) {
                        Icon(Icons.Rounded.Check, null); Text(" " + stringResource(R.string.med_taken))
                    }
                    Box {
                        var menu by remember { mutableStateOf(false) }
                        IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text(stringResource(R.string.med_taken_earlier)) }, { menu = false; timeOf = m to due })
                            DropdownMenuItem({ Text(stringResource(R.string.med_snooze)) }, { menu = false; App.store.update { snoozeDose(it, m.id, due, System.currentTimeMillis()) } })
                            DropdownMenuItem({ Text(stringResource(R.string.med_skip)) }, { menu = false; App.store.update { skipDose(it, m.id, due, System.currentTimeMillis()) } })
                        }
                    }
                }
            }
            // Today's doses as small chips with drawn icons: taken, skipped, to come.
            if (today.size > 1 || (today.isNotEmpty() && next == null)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((m, due) in today) DoseChip(s, m, due, zone)
                }
            }
            // Small footer: on-time streak and pills left.
            val footer = listOfNotNull(medStreak(s, now, zone).takeIf { it > 0 }?.let { stringResource(R.string.med_streak, it) },
                (next?.first ?: s.meds.firstOrNull())?.let { m -> daysLeft(m)?.let { stringResource(R.string.med_days_left, it) } })
            if (footer.isNotEmpty()) Text(footer.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (open) MedsDialog(s) { open = false }
    if (adding) MedEditDialog(null) { adding = false }
    warn?.let { (m, due) -> MedWarningDialog(s, m, due, zone) { warn = null } }
    timeOf?.let { (m, due) -> DoseTimeDialog(s, m, due) { timeOf = null } }
    if (refills) AlertDialog({ refills = false }, { TextButton({ refills = false }) { Text(stringResource(R.string.ok)) } },
        title = { Text("📦 " + stringResource(R.string.med_refill_title)) },
        text = { Column { for (m in s.meds.filter { needsRefill(it) }) Text(stringResource(R.string.med_refill_card, m.name, daysLeft(m) ?: 0)) } })
}

/** A small chip for one of today's doses; tap for Taken / Skip, or Undo once answered. */
@Composable
private fun DoseChip(s: AppState, m: Med, due: Long, zone: ZoneId) {
    val log = doseLog(s, m.id, due)
    var menu by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(false) }
    Box {
        AssistChip({ menu = true }, { Text(fmtClock(doseAt(s, m.id, due), zone) + " " + m.name) }, leadingIcon = {
            Icon(if (log == null) Icons.Rounded.RadioButtonUnchecked else if (log.taken) Icons.Rounded.CheckCircle else Icons.Rounded.SkipNext, null, Modifier.size(18.dp),
                tint = if (log?.taken == true) Color(0xFF6BA368) else MaterialTheme.colorScheme.onSurfaceVariant)
        })
        DropdownMenu(menu, { menu = false }) {
            if (log == null) {
                DropdownMenuItem({ Text(stringResource(R.string.med_taken)) }, { menu = false; App.store.update { takeDose(it, m.id, due, System.currentTimeMillis()) } })
                DropdownMenuItem({ Text(stringResource(R.string.med_taken_earlier)) }, { menu = false; pick = true })
                DropdownMenuItem({ Text(stringResource(R.string.med_skip)) }, { menu = false; App.store.update { skipDose(it, m.id, due, System.currentTimeMillis()) } })
            } else {
                if (log.taken) DropdownMenuItem({ Text(stringResource(R.string.med_change_time)) }, { menu = false; pick = true })
                DropdownMenuItem({ Text(stringResource(R.string.undo)) }, { menu = false; App.store.update { undoDose(it, m.id, due) } })
            }
        }
    }
    if (pick) DoseTimeDialog(s, m, due) { pick = false }
}

/** When a dose was taken: logs it at that time ("Taken earlier"), or moves the time of one already taken. */
@Composable
fun DoseTimeDialog(s: AppState, m: Med, due: Long, onDismiss: () -> Unit) {
    val log = doseLog(s, m.id, due)
    TimeDialog(stringResource(R.string.med_when_taken, m.name), "", log?.at ?: System.currentTimeMillis(), onDismiss) { at ->
        App.store.update { if (doseLog(it, m.id, due) == null) takeDose(it, m.id, due, at) else setDoseTime(it, m.id, due, at) }
        onDismiss(); null
    }
}

/** The ⚠ of a dose: why, and for a "with food" dose in the fast, move it only today or every day (confirmed, with Undo). */
@Composable
private fun MedWarningDialog(s: AppState, m: Med, due: Long, zone: ZoneId, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val at = doseAt(s, m.id, due)
    val end = foodClash(s, m, at)
    fun done(text: String, before: AppState) {
        onDismiss()
        scope.launch { offerUndo(text, ctx.getString(R.string.undo)) { App.store.update { it.copy(meds = before.meds, snoozed = before.snoozed) } } } // only what the move changed: water etc. logged meanwhile stays
    }
    AlertDialog(onDismiss, title = { Text("⚠️ " + m.name) }, text = {
        Text(if (end != null) stringResource(R.string.med_food_clash, fmtClock(end, zone)) else stringResource(R.string.med_empty_clash))
    }, confirmButton = {
        if (end != null) Column(horizontalAlignment = Alignment.End) {
            TextButton({ val b = App.store.state.value; App.store.update { moveToday(it, m.id, due, end) }; done(ctx.getString(R.string.med_moved_today, m.name, fmtClock(end, zone)), b) }) {
                Text(stringResource(R.string.med_move_today, fmtClock(end, zone))) }
            TextButton({ val b = App.store.state.value; App.store.update { moveEveryDay(it, m.id, due, end, zone) }; done(ctx.getString(R.string.med_moved_always, m.name, fmtClock(end, zone)), b) }) {
                Text(stringResource(R.string.med_move_always, fmtClock(end, zone))) }
            TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
        } else TextButton(onDismiss) { Text(stringResource(R.string.ok)) }
    })
}

/** Full page: every medicine (tap to edit), add, and the history of doses. */
@Composable
fun MedsDialog(s: AppState, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    var edit by remember { mutableStateOf<Med?>(null) }
    var adding by remember { mutableStateOf(false) }
    var timeOf by remember { mutableStateOf<DoseLog?>(null) } // tap a taken dose: change when
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text("💊 " + stringResource(R.string.med_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton({ adding = true }) { Icon(Icons.Rounded.Add, stringResource(R.string.med_add)) }
                }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (s.meds.isNotEmpty()) Part(stringResource(R.string.pill_week)) {
                        PillBox(s, System.currentTimeMillis(), zone, big = true, modifier = Modifier.align(Alignment.CenterHorizontally))
                        Text(stringResource(R.string.pill_legend), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Part(stringResource(R.string.med_list)) {
                        for (m in s.meds) Row(Modifier.fillMaxWidth().clickable { edit = m }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(m.name + if (m.dose.isNotBlank()) " · ${m.dose}" else "", fontWeight = FontWeight.SemiBold)
                                Text(m.times.sorted().joinToString(", ") { hm(it) } + " · " +
                                    (if (m.days.isEmpty()) stringResource(R.string.med_every_day) else m.days.sorted().joinToString(" ") { dayName(it) }),
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            daysLeft(m)?.let { Text(stringResource(R.string.med_pills_left, m.pills ?: 0), style = MaterialTheme.typography.bodySmall,
                                color = if (needsRefill(m)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                    Part(stringResource(R.string.med_history)) {
                        val fmt = dateFmt("EEE d MMM")
                        val logs = s.doseLogs.sortedByDescending { it.due }
                        if (logs.isEmpty()) Text(stringResource(R.string.med_history_none), style = MaterialTheme.typography.bodySmall)
                        SevenAndAll(logs, stringResource(R.string.med_history), { l -> s.meds.firstOrNull { it.id == l.medId }?.name.orEmpty() }) { l ->
                            Row(Modifier.fillMaxWidth().clickable(enabled = l.taken) { timeOf = l }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(fmt.format(Instant.ofEpochMilli(l.due).atZone(zone)) + " " + fmtClock(l.due, zone), Modifier.width(140.dp), style = MaterialTheme.typography.bodySmall)
                                Text(s.meds.firstOrNull { it.id == l.medId }?.name ?: "?", Modifier.weight(1f))
                                Text(if (!l.taken) "⏭️" else if (l.at - l.due <= 3_600_000L) "✅" else "🕒 " + fmtClock(l.at, zone))
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
    edit?.let { m -> MedEditDialog(m) { edit = null } }
    if (adding) MedEditDialog(null) { adding = false }
    timeOf?.let { l -> s.meds.firstOrNull { it.id == l.medId }?.let { m -> DoseTimeDialog(s, m, l.due) { timeOf = null } } ?: run { timeOf = null } }
}

/** Add ([med] null) or edit a medicine: name, dose, times, weekdays, food, pill count. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MedEditDialog(med: Med?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(med?.name ?: "") }
    var dose by remember { mutableStateOf(med?.dose ?: "") }
    var times by remember { mutableStateOf(med?.times ?: listOf(9 * 60)) }
    var days by remember { mutableStateOf(med?.days ?: emptySet()) }
    var food by remember { mutableIntStateOf(med?.food ?: 0) }
    var insulin by remember { mutableStateOf(med?.insulin ?: false) }
    var mandatory by remember { mutableStateOf(med?.optional != true) }
    var pills by remember { mutableStateOf(med?.pills?.toString() ?: "") }
    var perDose by remember { mutableStateOf((med?.perDose ?: 1).toString()) }
    var addTime by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    AlertDialog(onDismiss, title = { Text(stringResource(if (med == null) R.string.med_add else R.string.med_edit)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.med_name)) }, singleLine = true)
            OutlinedTextField(dose, { dose = it.take(40) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.med_dose)) }, singleLine = true)
            Text(stringResource(R.string.med_times), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (t in times.sorted()) InputChip(true, { if (times.size > 1) times = times - t }, { Text(hm(t)) },
                    trailingIcon = { if (times.size > 1) Icon(Icons.Rounded.Close, stringResource(R.string.delete), Modifier.size(16.dp)) })
                AssistChip({ addTime = true }, { Text("+ " + stringResource(R.string.med_add_time)) })
            }
            Text(stringResource(R.string.med_days) + if (days.isEmpty()) " · " + stringResource(R.string.med_every_day) else "", style = MaterialTheme.typography.labelLarge)
            WeekdayPicker(days) { days = it }
            Text(stringResource(R.string.med_food_q), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((i, r) in listOf(R.string.med_any, R.string.med_with_food, R.string.med_empty).withIndex())
                    OneChip(food == i, { food = i }, { Text(stringResource(r)) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { NumField(pills, { pills = it.filter(Char::isDigit).take(4) }, stringResource(R.string.med_pills)) }
                Box(Modifier.weight(1f)) { NumField(perDose, { perDose = it.filter(Char::isDigit).take(2) }, stringResource(R.string.med_per_dose)) }
            }
            if (App.store.state.value.has(Module.DIABETES)) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.med_insulin), Modifier.weight(1f)); androidx.compose.material3.Switch(insulin, { insulin = it })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.med_mandatory))
                    Text(stringResource(if (mandatory) R.string.med_mandatory_on else R.string.med_mandatory_off), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                androidx.compose.material3.Switch(mandatory, { mandatory = it })
            }
            if (med != null) TextButton({ deleting = true }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = {
        TextButton({
            val now = System.currentTimeMillis()
            val m = Med(med?.id ?: now, name.trim(), dose.trim(), times.distinct().sorted(), days, food, pills.toIntOrNull(), perDose.toIntOrNull()?.coerceAtLeast(1) ?: 1, med?.since ?: now, insulin, optional = !mandatory)
            App.store.update { s -> s.copy(meds = if (med == null) s.meds + m else s.meds.map { if (it.id == m.id) m else it }) }
            onDismiss()
        }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
    }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
    if (addTime) {
        val st = rememberTimePickerState(8, 0, true)
        AlertDialog({ addTime = false }, title = { Text(stringResource(R.string.med_add_time)) }, text = { TimeInput(st) },
            confirmButton = { TextButton({ times = times + (st.hour * 60 + st.minute); addTime = false }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton({ addTime = false }) { Text(stringResource(R.string.cancel)) } })
    }
    if (deleting && med != null) AlertDialog({ deleting = false }, title = { Text(stringResource(R.string.med_delete_q, med.name)) },
        text = { Text(stringResource(R.string.med_delete_note)) },
        confirmButton = { TextButton({ App.store.update { s -> s.copy(meds = s.meds.filter { it.id != med.id }) }; deleting = false; onDismiss() }) {
            Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.cancel)) } })
}
