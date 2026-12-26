package com.cavylife

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId

// ---- Cravings: something sweet or salty wanted, and whether it was eaten ----

data class Craving(val id: Long, val at: Long, val sweet: Boolean, val ate: Boolean)

fun addCraving(s: AppState, sweet: Boolean, ate: Boolean, at: Long) =
    s.copy(cravings = s.cravings + Craving(maxOf(at, (s.cravings.maxOfOrNull { it.id } ?: 0) + 1), at, sweet, ate))

/** [sweet] or salty ones since [from]: how many were eaten, and how many passed. */
fun cravingCount(l: List<Craving>, sweet: Boolean, from: Long) = l.filter { it.sweet == sweet && it.at >= from }.partition { it.ate }.let { (a, b) -> a.size to b.size }

/** The hour of the day they come most often, once there are 5; null when no hour has two. */
fun cravingHour(l: List<Craving>, zone: ZoneId): Int? =
    if (l.size < 5) null else l.groupingBy { Instant.ofEpochMilli(it.at).atZone(zone).hour }.eachCount().maxByOrNull { it.value }?.takeIf { it.value > 1 }?.key

val cravingsPage = mutableStateOf(false)
private const val DAY = 86_400_000L

@Composable
private fun kindName(sweet: Boolean) = (if (sweet) "🍬 " else "🥨 ").calmIf() + stringResource(if (sweet) R.string.cr_sweet else R.string.cr_salty)

/** The two buttons; each asks whether it was eaten. */
@Composable
private fun CravingButtons() {
    var ask by remember { mutableStateOf<Boolean?>(null) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (sweet in listOf(true, false)) FilledTonalButton({ ask = sweet }, Modifier.weight(1f)) { Text(kindName(sweet), maxLines = 1) }
    }
    ask?.let { sweet ->
        fun save(ate: Boolean) { App.store.update { addCraving(it, sweet, ate, System.currentTimeMillis()) }; buzz(); ask = null }
        AlertDialog({ ask = null }, title = { Text(kindName(sweet)) }, text = { Text(stringResource(R.string.cr_ask)) },
            confirmButton = { TextButton({ save(true) }) { Text(stringResource(R.string.cr_ate)) } },
            dismissButton = { TextButton({ save(false) }) { Text(stringResource(R.string.cr_passed)) } })
    }
}

@Composable
private fun Counts(s: AppState, days: Int) {
    val from = System.currentTimeMillis() - days * DAY
    for (sweet in listOf(true, false)) cravingCount(s.cravings, sweet, from).let { (ate, passed) ->
        Text(kindName(sweet) + ": " + stringResource(R.string.cr_counts, ate, passed), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun CravingsCard(s: AppState) = Card(Modifier.fillMaxWidth().clickable { cravingsPage.value = true }) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CardHeader(Icons.Rounded.Cookie, stringResource(R.string.cr_title))
        CravingButtons()
        if (s.cravings.isNotEmpty()) { Text(stringResource(R.string.cr_7), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Counts(s, 7) }
    }
}

@Composable
fun CravingsPage(s: AppState) {
    val zone = ZoneId.systemDefault()
    FullPage(stringResource(R.string.cr_title), onClose = { cravingsPage.value = false }) {
        Text(stringResource(R.string.cr_note), color = MaterialTheme.colorScheme.onSurfaceVariant)
        CravingButtons()
        if (s.cravings.isEmpty()) return@FullPage
        Part(stringResource(R.string.cr_7)) { Counts(s, 7) }
        Part(stringResource(R.string.cr_30)) {
            Counts(s, 30)
            cravingHour(s.cravings.filter { it.at >= System.currentTimeMillis() - 30 * DAY }, zone)?.let { h -> Text(stringResource(R.string.cr_hour, hhmm(h * 60), hhmm((h + 1) % 24 * 60))) }
        }
        Part(stringResource(R.string.history)) {
            var shown by remember { mutableIntStateOf(20) }
            for (c in s.cravings.sortedByDescending { it.at }.take(shown)) Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(kindName(c.sweet) + " · " + stringResource(if (c.ate) R.string.cr_ate else R.string.cr_passed))
                    Text(dateFmt("EEE d MMM").format(Instant.ofEpochMilli(c.at).atZone(zone)) + " · " + fmtClock(c.at, zone), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton({ App.store.update { it.copy(cravings = it.cravings.filter { x -> x.id != c.id }) } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (s.cravings.size > shown) TextButton({ shown += 50 }) { Text(stringResource(R.string.rh_more)) }
        }
    }
}
