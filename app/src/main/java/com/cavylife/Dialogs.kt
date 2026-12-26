package com.cavylife

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

/** Pick "now" or a day (today / yesterday / 2 days ago) + time. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimeDialog(
    title: String, note: String, initial: Long?, onDismiss: () -> Unit,
    anyDate: Boolean = false, // also "Pick a date": any past day from a calendar (fasts, stairs)
    onOk: (Long) -> EditError?, // null = done
) {
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(initial ?: System.currentTimeMillis()).atZone(zone)
    val today = LocalDate.now(zone)
    // Not clamped: a fast that started 3+ days ago keeps its real day when you just press OK.
    val initialDays = (today.toEpochDay() - start.toLocalDate().toEpochDay()).toInt().coerceAtLeast(0)
    var daysAgo by remember { mutableIntStateOf(initialDays) }
    val time = rememberTimePickerState(start.hour, start.minute, true)
    var error by remember { mutableStateOf<EditError?>(null) }
    var calendar by remember { mutableStateOf(false) }
    if (calendar) {
        val dp = androidx.compose.material3.rememberDatePickerState(today.minusDays(daysAgo.toLong()).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
            })
        androidx.compose.material3.DatePickerDialog({ calendar = false }, confirmButton = {
            TextButton({
                dp.selectedDateMillis?.let { ms -> daysAgo = (today.toEpochDay() - Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate().toEpochDay()).toInt().coerceAtLeast(0) }
                calendar = false
            }) { Text(stringResource(R.string.ok)) }
        }, dismissButton = { TextButton({ calendar = false }) { Text(stringResource(R.string.cancel)) } }) { androidx.compose.material3.DatePicker(dp) }
        return
    }
    fun picked(): Long {
        val at = today.minusDays(daysAgo.toLong()).atTime(LocalTime.of(time.hour, time.minute)).atZone(zone).toInstant().toEpochMilli()
        // "Today 23:00" picked at 01:00 means last night.
        return if (daysAgo == 0 && at > System.currentTimeMillis()) at - 86_400_000L else at
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(note)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    for ((i, r) in listOf(R.string.today, R.string.yesterday, R.string.two_days_ago).withIndex())
                        OneChip(daysAgo == i, { daysAgo = i }, { Text(stringResource(r)) })
                    if (initialDays > 2 && !anyDate) OneChip(daysAgo == initialDays, { daysAgo = initialDays }, { Text(stringResource(R.string.days_ago, initialDays)) })
                    // Any day: the chip shows the picked date once it is older than 2 days.
                    if (anyDate) OneChip(daysAgo > 2, { calendar = true }, {
                        Text(if (daysAgo > 2) dateFmt("d MMM yyyy").format(today.minusDays(daysAgo.toLong())) else stringResource(R.string.pick_date))
                    })
                }
                TimeInput(time)
                error?.let { Text(stringResource(errorRes(it)), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton({ error = onOk(picked()) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = {
            Row {
                if (initial == null) TextButton({ error = onOk(System.currentTimeMillis()) }) { Text(stringResource(R.string.now)) }
                TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
fun EndFastDialog(onDismiss: () -> Unit, fixedAt: Long? = null, onOk: (at: Long, hunger: Int, energy: Int, mood: Int, note: String) -> EditError?) {
    var hunger by remember { mutableFloatStateOf(3f) }
    var energy by remember { mutableFloatStateOf(3f) }
    var mood by remember { mutableFloatStateOf(3f) }
    var note by remember { mutableStateOf("") }
    var pickTime by remember { mutableStateOf(false) }
    fun done(at: Long) = onOk(at, hunger.roundToInt(), energy.roundToInt(), mood.roundToInt(), note.trim())
    if (pickTime) {
        TimeDialog(stringResource(R.string.end_fast), stringResource(R.string.when_ended), null, { pickTime = false }) { done(it) }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.how_was_it)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Rating(stringResource(R.string.rate_hunger), hunger, listOf("😌", "🙂", "😐", "😣", "😫")) { hunger = it }
                Rating(stringResource(R.string.rate_energy), energy, listOf("🪫", "😴", "😐", "🙂", "⚡")) { energy = it }
                Rating(stringResource(R.string.rate_mood), mood, listOf("😞", "🙁", "😐", "🙂", "😄")) { mood = it }
                OutlinedTextField(note, { note = it.take(300) }, label = { Text(stringResource(R.string.note_optional)) }, modifier = Modifier.fillMaxWidth())
            }
        },
        // [fixedAt]: the fast already ended (a meal ended it): only how it went, Save or Skip.
        confirmButton = { TextButton({ done(fixedAt ?: System.currentTimeMillis()) }) { Text(stringResource(if (fixedAt != null) R.string.save else R.string.end_now)) } },
        dismissButton = {
            if (fixedAt != null) TextButton(onDismiss) { Text(stringResource(R.string.skip)) } else Row {
                TextButton({ pickTime = true }) { Text(stringResource(R.string.ended_earlier)) }
                TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@Composable
private fun Rating(label: String, v: Float, faces: List<String>, set: (Float) -> Unit) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            Text(faces[v.roundToInt() - 1])
        }
        Slider(v, { set(it) }, valueRange = 1f..5f, steps = 3)
    }
}

/** Choose the amount for a drink (new or existing). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WaterDialog(drink: Drink?, glassMl: Int, onDismiss: () -> Unit, onOk: (Int) -> Unit) {
    var custom by remember { mutableStateOf((drink?.ml ?: glassMl).toString()) }
    val ml = custom.toIntOrNull()
    val valid = ml != null && ml in 10..3000
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (drink == null) R.string.add_water else R.string.edit_water)) },
        text = {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (a in listOf(150, 250, 330, 500)) OneChip(ml == a, { custom = a.toString() }, { Text("$a ml") })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(custom, { custom = it.filter(Char::isDigit).take(4) }, label = { Text(stringResource(R.string.custom_ml)) },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(160.dp))
                }
            }
        },
        confirmButton = { TextButton({ onOk(ml!!) }, enabled = valid) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
