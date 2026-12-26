package com.cavylife

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import java.time.Instant
import java.time.ZoneId

/** A blood ketone reading (β-hydroxybutyrate, mmol/L) from a finger-prick meter. */
data class Ketone(val at: Long, val mmol: Double)

/** Light nutritional ketosis starts at 0.5 mmol/L (the usual line in studies and meters). */
const val KETOSIS_MMOL = 0.5

/** Every reading: the ketone log plus the ones logged with glucose in diabetic mode. */
fun allKetones(s: AppState) = s.ketones + s.glucose.mapNotNull { g -> g.ketones?.let { Ketone(g.at, it) } }

/**
 * Your own ketosis hour: for each fast where a reading reached 0.5 mmol/L, the hour it was crossed (straight line between
 * the last reading under it and the first one over it; with no reading under it, the hour of that first one). Median over
 * fasts and how many fasts it is from; null with none.
 */
fun ketosisHour(s: AppState, now: Long): Pair<Double, Int>? {
    val ks = allKetones(s).sortedBy { it.at }
    val hours = s.fasts.mapNotNull { f ->
        val end = f.end ?: now
        val pts = ks.filter { it.at in f.start..end }.map { (it.at - f.start) / 3_600_000.0 to it.mmol }
        val i = pts.indexOfFirst { it.second >= KETOSIS_MMOL }.takeIf { it >= 0 } ?: return@mapNotNull null
        if (i == 0) pts[0].first
        else { val (h0, m0) = pts[i - 1]; val (h1, m1) = pts[i]; h0 + (h1 - h0) * (KETOSIS_MMOL - m0) / (m1 - m0) }
    }.sorted()
    if (hours.isEmpty()) return null
    val mid = hours.size / 2
    return (if (hours.size % 2 == 1) hours[mid] else (hours[mid - 1] + hours[mid]) / 2) to hours.size
}

/** Progress > Fasts card: log a reading (the hour into the fast is noted), the latest ones, and your own ketosis hour. */
@Composable
fun KetoneCard(s: AppState) {
    val now = rememberNow()
    val zone = ZoneId.systemDefault()
    var logging by remember { mutableStateOf(false) }
    if (logging) KetoneDialog { logging = false }
    Part(stringResource(R.string.ket_title), action = { TextButton({ logging = true }) { Text(stringResource(R.string.ket_log)) } }) {
        val mine = ketosisHour(s, now)
        Text(mine?.let { (h, n) -> stringResource(R.string.ket_yours, "%.0f".format(h), n) } ?: stringResource(R.string.ket_none),
            fontWeight = if (mine != null) FontWeight.SemiBold else null)
        val df = dayFmt()
        for (k in s.ketones.sortedByDescending { it.at }.take(5)) Row {
            val f = s.fasts.firstOrNull { k.at in it.start..(it.end ?: now) }
            Text("${df.format(Instant.ofEpochMilli(k.at).atZone(zone))} ${fmtClock(k.at, zone)}" + (f?.let { " · " + stringResource(R.string.ket_into, (k.at - it.start) / 3_600_000) } ?: ""),
                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Text("%.1f mmol/L".format(k.mmol), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
        }
        Text(stringResource(R.string.ket_info), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun KetoneDialog(onDismiss: () -> Unit) {
    var t by remember { mutableStateOf("") }
    val v = t.replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..10.0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ket_title)) },
        text = { OutlinedTextField(t, { t = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(4) }, singleLine = true, label = { Text("mmol/L") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)) },
        confirmButton = { TextButton({ App.store.update { it.copy(ketones = it.ketones + Ketone(System.currentTimeMillis(), v!!)) }; onDismiss() }, enabled = v != null) {
            Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
