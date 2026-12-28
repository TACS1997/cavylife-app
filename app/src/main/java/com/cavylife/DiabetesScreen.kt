package com.cavylife

import android.content.Intent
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bloodtype
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId

/** Ask for a reading: the tag says why ("fast_start", "fast_end", "workout_start", "workout_end", "meal", "check", or "" when the user tapped Log). */
val glucoseAsk = mutableStateOf<String?>(null)
val glucosePageOpen = mutableStateOf(false)
/** A warning to show after a reading (or "I feel low"). */
val glucoseWarn = mutableStateOf<GlucoseWarn?>(null)

data class GlucoseWarn(val alert: GlucoseAlert? = null, val ketones: KetoneAlert? = null, val symptoms: Boolean = false)

private val RED = Color(0xFFD9443F)
private val AMBER = Color(0xFFE0A93B)
private val GREEN = Color(0xFF6BA368)

fun glucoseColor(mg: Int) = when { mg < 70 -> RED; mg <= 90 || mg > 180 -> AMBER; else -> GREEN } // amber: 70-90 (recheck while fasting) or above 180

/** Log a reading (mg/dL) and, when it matters, blood ketones. Then shows what the reading means. */
@Composable
fun GlucoseDialog(s: AppState, tag: String, onDismiss: () -> Unit) {
    var mg by remember { mutableStateOf("") }
    var ket by remember { mutableStateOf("") }
    val askWhy = when (tag) {
        "fast_start" -> R.string.gl_ask_fast_start; "fast_end" -> R.string.gl_ask_fast_end
        "workout_start" -> R.string.gl_ask_workout_start; "workout_end" -> R.string.gl_ask_workout_end
        "meal" -> R.string.gl_ask_meal; else -> null
    }
    val value = mg.toIntOrNull()?.takeIf { it in 20..600 }
    val k = ket.replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..10.0 }
    AlertDialog(onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Bloodtype, null, tint = RED) },
        title = { Text(stringResource(R.string.gl_log)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                askWhy?.let { Text(stringResource(it)) }
                OutlinedTextField(mg, { mg = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.gl_value)) }, suffix = { Text("mg/dL") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(ket, { ket = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(4) }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text(stringResource(R.string.gl_ketones)) }, suffix = { Text("mmol/L") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                if (s.activeFast?.let { sglt2Warning(s, it.goalMin) } == true) Text(stringResource(R.string.gl_sglt2), color = AMBER, style = MaterialTheme.typography.bodySmall)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(if (tag.isEmpty()) R.string.cancel else R.string.skip)) } },
        confirmButton = {
            TextButton({
                val now = System.currentTimeMillis()
                App.store.update { addGlucose(it, value!!, now, k, tag) }
                val st = App.store.state.value
                val a = glucoseAlert(value!!, st.activeFast != null, st.settings)
                val ka = k?.let { ketoneAlert(it) }?.takeIf { it != KetoneAlert.OK }
                if (a != GlucoseAlert.OK || ka != null) glucoseWarn.value = GlucoseWarn(a.takeIf { it != GlucoseAlert.OK }, ka)
                onDismiss()
            }, enabled = value != null) { Text(stringResource(R.string.save)) }
        })
}

/** What to do now. Red for lows, very high sugar and ketones; the fast ends only when the user taps. */
@Composable
fun GlucoseWarnDialog(s: AppState, w: GlucoseWarn, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val urgent = w.alert == GlucoseAlert.URGENT_LOW || w.ketones == KetoneAlert.URGENT
    val red = urgent || w.symptoms || w.alert == GlucoseAlert.LOW || w.alert == GlucoseAlert.HIGH || w.ketones == KetoneAlert.RED
    val breakFast = red || w.ketones == KetoneAlert.AMBER
    val title = when {
        w.ketones == KetoneAlert.URGENT -> R.string.gw_ket_urgent_t
        w.alert == GlucoseAlert.URGENT_LOW -> R.string.gw_urgent_low_t
        w.symptoms || w.alert == GlucoseAlert.LOW -> if (s.activeFast != null) R.string.gw_low_t else R.string.gw_low_nofast_t
        w.ketones == KetoneAlert.RED -> R.string.gw_ket_red_t
        w.alert == GlucoseAlert.HIGH -> R.string.gw_high_t
        w.ketones == KetoneAlert.AMBER -> R.string.gw_ket_amber_t
        w.alert == GlucoseAlert.CHECK_KETONES -> R.string.gw_ketones_t
        else -> R.string.gw_recheck_t
    }
    val body = buildList {
        if (w.symptoms) add(R.string.gw_symptoms)
        when (w.alert) {
            GlucoseAlert.URGENT_LOW -> { add(R.string.gw_low_steps); add(R.string.gw_urgent_low) }
            GlucoseAlert.LOW -> add(R.string.gw_low_steps)
            GlucoseAlert.HIGH -> add(R.string.gw_high)
            GlucoseAlert.CHECK_KETONES -> add(R.string.gw_ketones)
            GlucoseAlert.RECHECK -> add(R.string.gw_recheck)
            else -> if (w.symptoms) add(R.string.gw_low_steps)
        }
        when (w.ketones) {
            KetoneAlert.AMBER -> add(R.string.gw_ket_amber); KetoneAlert.RED -> add(R.string.gw_ket_red); KetoneAlert.URGENT -> add(R.string.gw_ket_urgent)
            else -> {}
        }
        add(R.string.gw_not_doctor)
    }
    AlertDialog(onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.WarningAmber, null, Modifier.size(40.dp), tint = if (red) RED else AMBER) },
        title = { Text(stringResource(title), color = if (red) RED else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (b in body) Text(stringResource(b)) } },
        // One OK only: the right button is OK when there is no fast to end.
        dismissButton = if (!urgent && !(breakFast && s.activeFast != null)) null else ({
            if (urgent) TextButton({ ctx.startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:112")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Text(stringResource(R.string.gw_call)) }
            else TextButton(onDismiss) { Text(stringResource(R.string.ok)) }
        }),
        confirmButton = {
            if (breakFast && s.activeFast != null) Button({
                val now = System.currentTimeMillis()
                App.store.update { st -> (endFast(st, now, now, null, null, null, ctx.getString(R.string.gw_fast_note)) as? EditResult.Ok)?.state ?: st }
                onDismiss()
            }, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = RED)) { Text(stringResource(R.string.gw_end_fast)) }
            else TextButton(onDismiss) { Text(stringResource(R.string.ok)) }
        })
}

/** Home card: last reading in its colour, when the next check is due, Log and (during a fast) "I feel low". */
@Composable
fun GlucoseCard(s: AppState, now: Long, zone: ZoneId) {
    val last = s.glucose.maxByOrNull { it.at }
    val next = nextGlucoseCheck(s, now, zone)
    val fasting = s.activeFast != null
    if (LocalHalf.current) {
        HalfCard(Icons.Rounded.Bloodtype, stringResource(R.string.gl_title), last?.let { "${it.mgdl} mg/dL" },
            listOfNotNull(last?.let { fmtClock(it.at, zone) }, next?.let { stringResource(R.string.gl_next, fmtClock(it, zone)) }).joinToString("\n").ifBlank { null },
            onClick = { glucosePageOpen.value = true }) {
            Button({ glucoseAsk.value = "" }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.gl_log_short)) }
            if (fasting) OutlinedButton({ glucoseWarn.value = GlucoseWarn(symptoms = true) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.gl_feel_low), color = RED) }
        }
        return
    }
    Card(Modifier.fillMaxWidth().clickable { glucosePageOpen.value = true }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CardHeader(Icons.Rounded.Bloodtype, stringResource(R.string.gl_title))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (last != null) {
                        Text("${last.mgdl} mg/dL", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = glucoseColor(last.mgdl))
                        Text(fmtClock(last.at, zone) + (last.ketones?.let { " · ${"%.1f".format(it)} mmol/L" } ?: ""), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else Text(stringResource(R.string.gl_none), style = MaterialTheme.typography.bodyMedium)
                    next?.let { Text(stringResource(R.string.gl_next, fmtClock(it, zone)), style = MaterialTheme.typography.bodySmall, color = LocalAccentText.current) }
                }
                Button({ glucoseAsk.value = "" }) { Text(stringResource(R.string.gl_log_short)) }
            }
            if (fasting) OutlinedButton({ glucoseWarn.value = GlucoseWarn(symptoms = true) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.gl_feel_low), color = RED) }
            if (s.activeFast?.let { sglt2Warning(s, it.goalMin) } == true) Text(stringResource(R.string.gl_sglt2), style = MaterialTheme.typography.bodySmall, color = AMBER)
        }
    }
}

/** Full page: readings over time and the list (delete a wrong one). */
@Composable
fun GlucosePage(s: AppState, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    FullPage(stringResource(R.string.gl_title), onDismiss) {
        var range by remember { mutableStateOf(1) } // 0 day, 1 week, 2 month, 3 all
        if (s.glucose.isNotEmpty()) Part(stringResource(R.string.gl_chart)) {
            Segmented(listOf(stringResource(R.string.gl_day), stringResource(R.string.gl_week), stringResource(R.string.gl_month), stringResource(R.string.gl_all)), range) { range = it }
            val since = System.currentTimeMillis() - longArrayOf(1, 7, 30, 0)[range] * 86_400_000L
            val pts = s.glucose.filter { range == 3 || it.at >= since }.sortedBy { it.at }
            if (pts.isEmpty()) Text(stringResource(R.string.gl_none_range), Modifier.padding(vertical = 24.dp))
            else {
                val v = pts.map { it.mgdl.toFloat() }
                val lo = minOf(50f, v.min() - 10f); val hi = maxOf(200f, v.max() + 20f)
                val dates = dayFmt()
                fun whenText(at: Long) = (if (range == 0) "" else dates.format(Instant.ofEpochMilli(at).atZone(zone)) + " ") + fmtClock(at, zone)
                // Four labels spread along the bottom: times for a day, dates otherwise.
                val xl = (0..3).map { it * (pts.size - 1) / 3 }.distinct().map { i ->
                    i to if (range == 0) fmtClock(pts[i].at, zone) else dates.format(Instant.ofEpochMilli(pts[i].at).atZone(zone)) }
                LineGraph(v, Modifier.fillMaxWidth().height(300.dp).padding(top = 8.dp), colour = areaColour(Area.GLUCOSE), dot = { glucoseColor(it.toInt()) }, low = lo, high = hi, smooth = false,
                    yTicks = listOf(70f, 100f, 140f, 180f, 250f, 300f, 400f).filter { it in lo..hi }, xLabels = xl,
                    pointLabel = { i, x -> "${x.toInt()} mg/dL · " + whenText(pts[i].at) },
                    bands = listOf(Triple(lo, 70f, RED.copy(alpha = 0.12f)), Triple(70f, 180f, GREEN.copy(alpha = 0.14f)), Triple(180f, hi, AMBER.copy(alpha = 0.12f))))
                val inRange = pts.count { it.mgdl in 70..180 } * 100 / pts.size
                // Time in range as a donut (below / in / above), each slice named in the legend.
                if (!LocalSerious.current) Donut(listOf(Triple(stringResource(R.string.gl_below), pts.count { it.mgdl < 70 }.toFloat(), RED),
                    Triple(stringResource(R.string.gl_in), pts.count { it.mgdl in 70..180 }.toFloat(), GREEN), Triple(stringResource(R.string.gl_above), pts.count { it.mgdl > 180 }.toFloat(), AMBER)),
                    Modifier.padding(vertical = 4.dp), size = 104.dp, centre = "$inRange%", sub = stringResource(R.string.gl_in_short))
                Text(stringResource(R.string.gl_stats, v.min().toInt(), v.average().toInt(), v.max().toInt(), inRange, pts.size), fontWeight = FontWeight.SemiBold)
            }
            Text(stringResource(R.string.gl_range_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Part(stringResource(R.string.gl_history)) {
            if (s.glucose.isEmpty()) Text(stringResource(R.string.gl_none))
            for (g in s.glucose.sortedByDescending { it.at }.take(50)) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${g.mgdl} mg/dL" + (g.ketones?.let { " · ${"%.1f".format(it)} mmol/L" } ?: ""), fontWeight = FontWeight.SemiBold, color = glucoseColor(g.mgdl))
                    Text(dayFmt().format(Instant.ofEpochMilli(g.at).atZone(zone)) + " " + fmtClock(g.at, zone), style = MaterialTheme.typography.bodySmall)
                }
                if (g.source == "manual") IconButton({ App.store.update { st -> st.copy(glucose = st.glucose.filter { it.id != g.id }) } }) {
                    Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** First time diabetic mode is on: the doctor note, then type and medicines (both changeable in Me > Diabetes). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiabetesSetupDialog(s: AppState) {
    var type by remember { mutableStateOf(0) }
    var meds by remember { mutableStateOf(setOf<String>()) }
    AlertDialog(onDismissRequest = {},
        icon = { Icon(Icons.Rounded.HealthAndSafety, null) },
        title = { Text(stringResource(R.string.dm_setup_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.dm_doctor_note))
                Text(stringResource(R.string.dm_type_q), fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OneChip(type == 1, { type = 1 }, { Text(stringResource(R.string.dm_type1)) })
                    OneChip(type == 2, { type = 2 }, { Text(stringResource(R.string.dm_type2)) })
                }
                DiabetesMedsChoice(meds) { meds = it }
            }
        },
        dismissButton = { TextButton({ App.store.update { it.copy(settings = it.settings.copy(modulesOn = it.settings.modulesOn - Module.DIABETES.name)) } }) { Text(stringResource(R.string.dm_not_now)) } },
        confirmButton = { TextButton({ App.store.update { it.copy(settings = it.settings.copy(diabType = type, diabMeds = meds)) } }, enabled = type > 0) { Text(stringResource(R.string.dm_understand)) } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiabetesMedsChoice(meds: Set<String>, onChange: (Set<String>) -> Unit) {
    Text(stringResource(R.string.dm_meds_q), fontWeight = FontWeight.SemiBold)
    val names = stringArrayResource(R.array.dm_meds)
    for ((i, key) in listOf("insulin", "sulfonylurea", "sglt2").withIndex()) Row(Modifier.fillMaxWidth().clickable { onChange(if (key in meds) meds - key else meds + key) },
        verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Checkbox(key in meds, { onChange(if (key in meds) meds - key else meds + key) })
        Text(names[i], style = MaterialTheme.typography.bodyMedium)
    }
}

/** Me > Diabetes: type, medicines, longest fast, when to ask for readings, Health Connect. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiabetesSettings(s: AppState) {
    val st = s.settings
    fun upd(f: (Settings) -> Settings) = App.store.update { it.copy(settings = f(it.settings)) }
    Part(stringResource(R.string.dm_type_q)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OneChip(st.diabType == 1, { upd { it.copy(diabType = 1) } }, { Text(stringResource(R.string.dm_type1)) })
            OneChip(st.diabType == 2, { upd { it.copy(diabType = 2) } }, { Text(stringResource(R.string.dm_type2)) })
        }
        DiabetesMedsChoice(st.diabMeds) { m -> upd { it.copy(diabMeds = m) } }
    }
    Part(stringResource(R.string.dm_cap)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OneChip(st.diabCapMin == 0, { upd { it.copy(diabCapMin = 0) } }, { Text(stringResource(R.string.dm_cap_auto, diabCap(st.copy(diabCapMin = 0)) / 60)) })
            for (h in listOf(16, 18, 20, 24, 36)) OneChip(st.diabCapMin == h * 60, { upd { it.copy(diabCapMin = h * 60) } }, { Text("${h}h") })
        }
        Text(stringResource(R.string.dm_cap_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Part(stringResource(R.string.dm_prompts)) {
        val labels = stringArrayResource(R.array.dm_prompts)
        for ((i, key) in listOf("fast", "workout", "meal").withIndex()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(labels[i], Modifier.weight(1f))
            Switch(key in st.diabPrompts, { v -> upd { it.copy(diabPrompts = if (v) it.diabPrompts + key else it.diabPrompts - key) } })
        }
        Text(stringResource(R.string.dm_checks_note, checkEveryMin(st) / 60), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Part(stringResource(R.string.hc_title)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.dm_hc), Modifier.weight(1f))
            Switch(st.glucoseHc, { v -> upd { it.copy(glucoseHc = v) } })
        }
        Text(stringResource(R.string.dm_hc_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Opens the reading dialog over whatever is on screen (check reminder notification). */
class GlucosePopup : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val s = App.store.state.value
        setContent {
            CavyTheme(s.settings.dark, s.settings.palette, s.serious(), s.settings.calm) {
                val warn = glucoseWarn.value
                var asking by remember { mutableStateOf(true) }
                if (asking) GlucoseDialog(App.store.state.value, intent.getStringExtra("tag") ?: "check") { asking = false; if (glucoseWarn.value == null) finish() }
                else if (warn != null) GlucoseWarnDialog(App.store.state.value, warn) { glucoseWarn.value = null; finish() }
                else LaunchedEffect(Unit) { finish() }
            }
        }
    }
}
