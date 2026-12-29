package com.cavylife

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType

// How far a run, walk, ride... went. Always the user's own number, always optional. Stored in km; shown in miles with pounds.
private const val MILE = 1.609344

fun kmUnit() = if (useLb()) "mi" else "km"
fun kmShown(km: Double) = Math.round((if (useLb()) km / MILE else km) * 100) / 100.0
fun typedKm(v: Double) = v.coerceIn(0.0, 1000.0) * if (useLb()) MILE else 1.0
private fun num(v: Double) = "%.2f".format(v).trimEnd('0').trimEnd('.', ',')
fun fmtKm(km: Double) = num(kmShown(km)) + " " + kmUnit()

/** Activities where a distance makes sense. */
fun Activity.goesFar() = this != Activity.WEIGHTS && this != Activity.YOGA && this != Activity.STAIRS

/** Everything done in it: its own distance and the cardio machines' (ticked sets). */
fun Workout.distance() = km + steps.sumOf { st -> st.sets.filter { it.done }.sumOf { it.km } }

/** "5:46 min/km" for a run or a walk, "18.3 km/h" for the rest; null without a distance or for a swim. */
fun paceText(w: Workout): String? {
    val far = kmShown(w.km); val min = ((w.end ?: return null) - w.start) / 60_000.0
    if (far <= 0 || min <= 0 || w.parts.isNotEmpty() || !w.activity.goesFar() || w.activity == Activity.SWIM) return null
    if (w.activity != Activity.RUN && w.activity != Activity.WALK) return "%.1f %s/h".format(far / (min / 60), kmUnit())
    val sec = Math.round(min * 60 / far)
    return "%d:%02d min/%s".format(sec / 60, sec % 60, kmUnit())
}

/** The box for it; saves as you type, empty = not said. [key] changes when the box is reused for another set. */
@Composable
fun KmField(km: Double, modifier: Modifier = Modifier.fillMaxWidth(), key: Any? = null, onChange: (Double) -> Unit) {
    var t by remember(key) { mutableStateOf(if (km > 0) num(kmShown(km)) else "") }
    OutlinedTextField(t, { v -> t = v.filter { it.isDigit() || it == '.' || it == ',' }.take(6); if (t.isEmpty()) onChange(0.0) else t.toNum()?.let { onChange(typedKm(it)) } }, modifier,
        singleLine = true, label = if (key == null) { { Text(stringResource(R.string.km_field)) } } else null, suffix = { Text(kmUnit()) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
}
