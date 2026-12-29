package com.cavylife

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stairs
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.ZoneId

/** "Took the stairs" asks for the flights: from Home, Move, the exercise widget or the live notification. */
val stairsOpen = mutableStateOf(false)

/** How long an entry was, for lists: minutes, or flights for stairs. */
@Composable
fun lengthText(w: Workout, now: Long) = if (w.activity == Activity.STAIRS) flightsText(w.flights) else "${durationMin(w, now)} min" + (w.distance().takeIf { it > 0 }?.let { " · " + fmtKm(it) } ?: "")

@Composable
fun flightsText(n: Int) = if (n == 1) stringResource(R.string.stairs_flight) else stringResource(R.string.stairs_flights, n)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StairsDialog(s: AppState, edit: Workout? = null, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var n by remember { mutableIntStateOf(edit?.flights ?: 1) }
    // Editing an entry: only when it was and how many flights.
    var at by remember { mutableStateOf(edit?.end ?: System.currentTimeMillis()) }
    var pickTime by remember { mutableStateOf(false) }
    if (pickTime) { TimeDialog(stringResource(R.string.stairs_when), "", at, { pickTime = false }, anyDate = true) { at = it; pickTime = false; null }; return }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Stairs, null) },
        title = { Text(stringResource(R.string.stairs_title)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (edit != null) OutlinedButton({ pickTime = true }) {
                    val z = ZoneId.systemDefault()
                    Text(dateFmt("EEE d MMM").format(java.time.Instant.ofEpochMilli(at).atZone(z)) + " · " + fmtClock(at, z))
                }
                Text(stringResource(R.string.stairs_ask), style = MaterialTheme.typography.titleMedium)
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ n = (n - 1).coerceAtLeast(1) }) { Icon(Icons.Rounded.Remove, null) }
                    Text("$n", Modifier.widthIn(min = 72.dp), fontSize = 40.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    IconButton({ n = (n + 1).coerceAtMost(200) }) { Icon(Icons.Rounded.Add, null) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (q in listOf(2, 3, 5, 10)) OutlinedButton({ n = q }) { Text("$q") }
                }
                Text(stringResource(R.string.stairs_hint), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
        confirmButton = {
            TextButton({
                if (edit != null) App.store.update { st -> st.copy(workouts = st.workouts.map { w ->
                    if (w.id == edit.id) w.copy(start = at - n * STAIR_SEC * 1000L, end = at, flights = n) else w }) }
                else {
                    App.store.update { logStairs(it, n, System.currentTimeMillis()) }
                    android.widget.Toast.makeText(ctx, ctx.getString(R.string.stairs_logged, n), android.widget.Toast.LENGTH_SHORT).show()
                }
                onDismiss()
            }) { Text(stringResource(R.string.save)) }
        },
    )
}

/** Home card: today's flights against the daily goal, and a button to log more. */
@Composable
fun StairsCard(s: AppState, now: Long, zone: ZoneId) {
    val today = flightsToday(s.workouts, now, zone)
    val goal = s.settings.stairsGoal.coerceAtLeast(1)
    val kcal = todayWorkouts(s.workouts, now, zone).filter { it.activity == Activity.STAIRS }.sumOf { kcal(it, metKg(s), now) }
    if (LocalHalf.current) {
        HalfCard(Icons.Rounded.Stairs, stringResource(R.string.card_stairs), flightsText(today),
            stringResource(R.string.stairs_today, today, goal) + "\n~$kcal kcal", onClick = { stairsPage.value = true }) {
            LinearProgressIndicator({ (today.toFloat() / goal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = areaColour(Area.EXERCISE))
            Button({ stairsOpen.value = true }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.card_stairs)) }
        }
        return
    }
    Card(Modifier.fillMaxWidth().clickable { stairsPage.value = true }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CardHeader(Icons.Rounded.Stairs, stringResource(R.string.card_stairs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.stairs_today, today, goal), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("~$kcal kcal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button({ stairsOpen.value = true }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.stairs_title)) }
            }
            LinearProgressIndicator({ (today.toFloat() / goal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = areaColour(Area.EXERCISE))
        }
    }
}

/** The stairs question over whatever is on screen (exercise widget button, live notification action). */
class StairsPopup : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val s = App.store.state.value
        setContent { CavyTheme(s.settings.dark, s.settings.palette, s.serious(), s.settings.calm) { StairsDialog(App.store.state.value) { finish() } } }
    }
}
