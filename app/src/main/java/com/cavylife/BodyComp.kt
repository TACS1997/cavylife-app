package com.cavylife

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/**
 * One weigh-in on a smart scale (Renpho...): values by key, see [COMP_KEYS]. From a screenshot, typed, or Health Connect
 * ("waterKg" there: body water as a mass, shown as %).
 */
data class BodyComp(val at: Long, val v: Map<String, Double>, val source: String = "manual")

/** fat %, muscle kg, lean (fat-free) kg, skeletal muscle %, subcutaneous fat %, visceral level, body water %, bone kg, protein %, BMR kcal, metabolic age. */
val COMP_KEYS = listOf("fat", "muscle", "lean", "skeletal", "subfat", "visceral", "water", "bone", "protein", "bmr", "age")
private val KG_KEYS = setOf("weight", "muscle", "lean", "bone")
/** Anything outside these is a misread, not a body. */
private val COMP_RANGE = mapOf("weight" to 25.0..300.0, "fat" to 3.0..70.0, "muscle" to 15.0..150.0, "lean" to 20.0..160.0, "skeletal" to 10.0..75.0,
    "subfat" to 2.0..70.0, "visceral" to 1.0..59.0, "water" to 20.0..80.0, "bone" to 0.5..8.0, "protein" to 5.0..30.0, "bmr" to 800.0..4000.0, "age" to 10.0..100.0)
private const val DAY = 86_400_000L

/** Values within 10 minutes of each other are one weigh-in (Health Connect has a record per kind). */
fun groupComp(vals: List<Triple<Long, String, Double>>): List<BodyComp> {
    val out = mutableListOf<BodyComp>()
    for ((t, k, v) in vals.sortedBy { it.first }) {
        val last = out.lastOrNull()
        if (last != null && t - last.at <= 10 * 60_000L) out[out.lastIndex] = last.copy(v = last.v + (k to v))
        else out += BodyComp(t, mapOf(k to v), "healthconnect")
    }
    return out
}

/** Adds a weigh-in; one within 10 minutes of it is merged (new values win). Its weight, if any, goes to the weight log too. */
fun addComp(s: AppState, c: BodyComp): AppState {
    val near = s.comps.firstOrNull { kotlin.math.abs(it.at - c.at) <= 10 * 60_000L }
    val comps = if (near == null) s.comps + c.copy(v = c.v - "weight") else s.comps.map { if (it === near) it.copy(v = it.v + (c.v - "weight")) else it }
    val w = c.v["weight"]?.takeIf { kg -> s.weights.none { kotlin.math.abs(it.at - c.at) <= 10 * 60_000L } }
    return s.copy(comps = comps.sortedBy { it.at }, weights = if (w != null) s.weights + Weight(c.at, w, c.source) else s.weights)
}

/** Each value's newest reading from the last 60 days (older ones say little about today), plus body water as % and lean mass from fat %. */
fun compNow(s: AppState, now: Long): Map<String, Double> {
    val m = mutableMapOf<String, Double>()
    for (c in s.comps.filter { now - it.at in 0..60 * DAY }.sortedBy { it.at }) m += c.v
    val kg = s.weights.maxByOrNull { it.at }?.kg
    if ("water" !in m && kg != null) m["waterKg"]?.let { m["water"] = it / kg * 100 }
    if ("lean" !in m && kg != null) m["fat"]?.let { m["lean"] = kg * (1 - it / 100) }
    return m
}

/** Katch-McArdle resting energy from lean mass (kcal/day): more exact than height/age formulas once body fat is known. */
fun katchBmr(leanKg: Double) = 370 + 21.6 * leanKg

/**
 * The weight protein and water targets go by: your weight, but with a known body fat, the weight you would have at 20 % fat
 * when you carry more (extra fat needs little protein or water). Without a scale reading: your weight.
 */
fun refKg(s: AppState, now: Long): Double {
    val kg = currentKg(s)
    return compNow(s, now)["lean"]?.let { minOf(kg, it / 0.8) } ?: kg
}

/**
 * Body shape step 0-4 from body fat % (Gallagher et al. 2000, adults 20-39): men under 8 / 8-13 / 14-19 / 20-24 / 25+,
 * women under 21 / 21-26 / 27-32 / 33-38 / 39+. Null without a fat reading or the sex (then BMI is used).
 */
fun fatShape(s: AppState, now: Long): Int? {
    val fat = compNow(s, now)["fat"] ?: return null
    val cuts = when (s.food.profile?.sex ?: return null) { Sex.MALE -> listOf(8.0, 14.0, 20.0, 25.0); Sex.FEMALE -> listOf(21.0, 27.0, 33.0, 39.0) }
    return cuts.count { fat >= it }
}

// ---------------- reading a screenshot ----------------

/** A line of text the phone read, with its box on the picture. */
data class OcrLine(val text: String, val l: Int, val t: Int, val r: Int, val b: Int)

private val LABELS = listOf( // most specific first: "peso sem gordura" before "peso", skeletal before muscle mass
    "lean" to listOf("fat-free", "fat free", "lean body mass", "lean mass", "peso sem gordura", "sem gordura", "massa magra", "livre de gordura", "massa isenta"),
    "visceral" to listOf("visceral", "viceral"), // Renpho PT spells it "Viceral"
    "subfat" to listOf("subcutaneous", "subcutanea"),
    "skeletal" to listOf("skeletal", "esqueletic", "musculo es"), // "Percentual de músculo es…" (cut off)
    "muscle" to listOf("muscle mass", "massa muscular", "muscle"),
    "fat" to listOf("body fat", "gordura corporal", "bodyfat", "percentagem de gordura", "taxa de gordura", "percentual de gordura"), // not bare "gordura": "Gordura / subcutânea" is split in two lines
    "water" to listOf("body water", "agua corporal", "water", "agua"),
    "bone" to listOf("bone", "ossea", "osso"),
    "protein" to listOf("protein"),
    "age" to listOf("metabolic age", "body age", "idade metabolica", "idade corporal", "idade"),
    "bmr" to listOf("bmr", "basal metabolic", "metabolismo basal", "tmb"),
    "weight" to listOf("weight", "peso"),
)
private val NUM = Regex("""(\d{1,4}(?:[.,]\d{1,2})?)\s*(kg|lbs?|%|kcal)?""", RegexOption.IGNORE_CASE)

private fun normText(t: String) = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
private fun labelOf(t: String): Pair<String, String>? { val n = normText(t); for ((k, ws) in LABELS) for (w in ws) if (w in n) return k to w; return null }

/**
 * The body numbers in a scale app screenshot. Each label takes the number on its own line, else the nearest unused number
 * on the same row to its right, else just below or above it (tile layouts). Pounds become kg; impossible values are dropped.
 */
fun parseScale(lines: List<OcrLine>): Map<String, Double> {
    val used = mutableSetOf<Int>()
    val out = mutableMapOf<String, Double>()
    fun value(m: MatchResult, key: String): Double? {
        val x = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val v = if (key in KG_KEYS && m.groupValues[2].lowercase().startsWith("lb")) x * 0.45359237 else x
        return v.takeIf { it in COMP_RANGE.getValue(key) }
    }
    for ((i, ln) in lines.withIndex()) {
        val (key, word) = labelOf(ln.text) ?: continue
        if (key in out) continue
        val rest = normText(ln.text).substringAfter(word)
        NUM.find(rest)?.let { m -> value(m, key) }?.let { out[key] = it; used += i; continue }
        val h = (ln.b - ln.t).coerceAtLeast(1)
        val cy = (ln.t + ln.b) / 2
        val best = lines.withIndex().filter { (j, o) -> j != i && j !in used && labelOf(o.text) == null && NUM.containsMatchIn(o.text) }.mapNotNull { (j, o) ->
            val oy = (o.t + o.b) / 2
            val sameRow = kotlin.math.abs(oy - cy) < h * 0.7 && o.l >= ln.r - h
            val stacked = o.l < ln.r && o.r > ln.l && kotlin.math.abs(oy - cy) < h * 3.5
            when { sameRow -> j to (o.l - ln.r).toDouble(); stacked -> j to 10_000.0 + kotlin.math.abs(oy - cy); else -> null }
        }.sortedBy { it.second }.firstOrNull { (j, _) -> NUM.find(lines[j].text)?.let { value(it, key) } != null } ?: continue
        out[key] = value(NUM.find(lines[best.first].text)!!, key)!!; used += best.first
    }
    return out
}

/** Reads the picture on the phone (Google's text reader from Play services, works offline). */
/** null: the picture could not be read at all (the phone's text reader may still be downloading the first time). */
suspend fun readScale(ctx: Context, uri: Uri): Map<String, Double>? = suspendCoroutine { done ->
    val img = runCatching { com.google.mlkit.vision.common.InputImage.fromFilePath(ctx, uri) }.getOrElse { done.resume(null); return@suspendCoroutine }
    com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS).process(img)
        .addOnSuccessListener { r ->
            done.resume(parseScale(r.textBlocks.flatMap { it.lines }.map { l -> val b = l.boundingBox; OcrLine(l.text, b?.left ?: 0, b?.top ?: 0, b?.right ?: 0, b?.bottom ?: 0) }))
        }
        .addOnFailureListener { done.resume(null) }
}

// ---------------- screens ----------------

/** A screenshot to read (shared to CavyLife or picked), or [Uri.EMPTY] to type the numbers. */
val compImage = mutableStateOf<Uri?>(null)

/** Reads the shown picture and lets you check every number before saving. */
@Composable
fun CompImport() {
    val uri = compImage.value ?: return
    val ctx = LocalContext.current
    val names = stringArrayResource(R.array.comp_names)
    val vals = remember(uri) { mutableStateMapOf<String, String>() }
    var reading by remember(uri) { mutableStateOf(uri != Uri.EMPTY) }
    var found by remember(uri) { mutableIntStateOf(0) }
    var failed by remember(uri) { mutableStateOf(false) }
    LaunchedEffect(uri) {
        if (uri == Uri.EMPTY) return@LaunchedEffect
        val r = readScale(ctx, uri)
        failed = r == null
        r.orEmpty().forEach { (k, v) -> vals[k] = if (k == "bmr" || k == "age" || k == "visceral") "%.0f".format(v) else "%.1f".format(v) }
        found = r.orEmpty().size; reading = false
    }
    val keys = listOf("weight") + COMP_KEYS
    fun label(k: String) = if (k == "weight") ctx.getString(R.string.weight) + " (kg)" else names[COMP_KEYS.indexOf(k)]
    AlertDialog(
        onDismissRequest = { compImage.value = null },
        title = { Text(stringResource(R.string.comp_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (reading) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(stringResource(R.string.comp_reading)) }
                else if (uri != Uri.EMPTY) Text(if (failed) stringResource(R.string.comp_read_failed) else if (found == 0) stringResource(R.string.comp_none_read) else stringResource(R.string.comp_check, found), style = MaterialTheme.typography.bodySmall)
                for (k in keys) OutlinedTextField(vals[k].orEmpty(), { vals[k] = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) },
                    Modifier.fillMaxWidth(), singleLine = true, label = { Text(label(k)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = { TextButton({
            val v = vals.mapNotNull { (k, t) -> t.replace(',', '.').toDoubleOrNull()?.takeIf { it in COMP_RANGE.getValue(k) }?.let { k to it } }.toMap()
            if (v.isNotEmpty()) {
                App.store.update { addComp(it, BodyComp(System.currentTimeMillis(), v, if (uri == Uri.EMPTY) "manual" else "renpho")) }
                // Say it was saved and show it: the composition page.
                android.widget.Toast.makeText(ctx, ctx.getString(R.string.comp_saved, v.size), android.widget.Toast.LENGTH_LONG).show()
                compPageOpen.value = true
            }
            compImage.value = null
        }, enabled = !reading) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton({ compImage.value = null }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Body tab card: latest scale numbers with what is healthy, a tap shows the line; read a screenshot or type them. */
@Composable
fun CompCard(s: AppState) {
    val now = rememberNow()
    val names = stringArrayResource(R.array.comp_names)
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { it?.let { u -> compImage.value = u } }
    var graph by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf(false) }
    graph?.let { k -> CompGraph(s, k, names[COMP_KEYS.indexOf(k)]) { graph = null } }
    // The explanation in its own window: shown below a long card it was off-screen and the tap seemed to do nothing.
    if (info) AlertDialog({ info = false }, title = { Text(stringResource(R.string.comp_title)) },
        text = { Text(stringResource(R.string.comp_info), Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton({ info = false }) { Text(stringResource(R.string.ok)) } })
    Part(stringResource(R.string.comp_title), action = { TextButton({ info = true }) { Text("ⓘ") } }) {
        val m = compNow(s, now)
        if (COMP_KEYS.none { it in m }) Text(stringResource(R.string.comp_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val sex = s.food.profile?.sex
        for (k in COMP_KEYS) {
            val v = m[k] ?: continue
            Row(Modifier.fillMaxWidth().clickable { graph = k }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(names[COMP_KEYS.indexOf(k)])
                    compRange(k, sex)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Text(if (k == "bmr" || k == "age" || k == "visceral") "%.0f".format(v) else "%.1f".format(v), fontWeight = FontWeight.Bold)
            }
        }
        FatLeanLines(s)
        if (m["lean"] != null) Text(plainText(R.string.comp_used, R.string.comp_used_plain), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        if (s.comps.isNotEmpty()) OutlinedButton({ compPageOpen.value = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.comp_see_all)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }) { Text(stringResource(R.string.comp_read)) }
            OutlinedButton({ compImage.value = Uri.EMPTY }) { Text(stringResource(R.string.comp_type)) }
        }
    }
}

/** The healthy range shown under a value, where one is well established. */
@Composable
private fun compRange(k: String, sex: Sex?): String? = when (k) {
    "fat" -> when (sex) { Sex.MALE -> "8–19 %"; Sex.FEMALE -> "21–32 %"; null -> null }?.let { stringResource(R.string.comp_healthy, it) }
    "visceral" -> stringResource(R.string.comp_healthy, "1–9")
    "water" -> when (sex) { Sex.MALE -> "50–65 %"; Sex.FEMALE -> "45–60 %"; null -> null }?.let { stringResource(R.string.comp_healthy, it) }
    else -> null
}

@Composable
private fun CompGraph(s: AppState, key: String, name: String, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val l = s.comps.filter { key in it.v }.sortedBy { it.at }
    val df = dayFmt()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (l.size >= 2) LineGraph(l.map { it.v.getValue(key).toFloat() }, Modifier.fillMaxWidth().height(150.dp), colour = areaColour(Area.WEIGHT),
                    yLabel = { "%.0f".format(it) }, pointLabel = { i, v -> "${df.format(Instant.ofEpochMilli(l[i].at).atZone(zone))}: %.1f".format(v) })
                for (c in l.asReversed().take(10)) Row {
                    Text(df.format(Instant.ofEpochMilli(c.at).atZone(zone)), Modifier.weight(1f))
                    Text("%.1f".format(c.v.getValue(key)), fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton({ App.store.update { it.copy(comps = it.comps.filter { c -> c !== l.lastOrNull() }) }; onDismiss() },
            enabled = l.isNotEmpty()) { Text(stringResource(R.string.delete_last)) } },
    )
}

/**
 * What 1 MET is for you in kcal an hour: your resting energy / 24 (the Compendium of Physical Activities 2024 "corrected MET").
 * The plain MET x kg x hours assumes 1 kcal/kg/h, which overstates it for heavier or less muscular people. From lean mass
 * (Katch-McArdle) when a scale gave it, else Mifflin-St Jeor after the Food setup, else 1 kcal per kg.
 */
fun metKg(s: AppState, now: Long = System.currentTimeMillis()): Double {
    val kg = currentKg(s)
    compNow(s, now)["lean"]?.let { return katchBmr(it) / 24 }
    val fp = s.food.profile ?: return kg
    val h = s.profile?.heightCm ?: return kg
    val age = (Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).year - fp.birthYear).coerceIn(14, 100)
    return bmr(kg, h, age, fp.sex) / 24
}

/** A weigh-in split into fat and lean kg (scale weight that day x body fat %, or the scale's own fat-free mass). */
data class FatLean(val at: Long, val fatKg: Double, val leanKg: Double)

/** Every weigh-in with body fat or lean mass and a weight within 12 h of it, oldest first. */
fun fatLean(s: AppState): List<FatLean> = s.comps.sortedBy { it.at }.mapNotNull { c ->
    val kg = s.weights.filter { kotlin.math.abs(it.at - c.at) <= 12 * 3_600_000L }.minByOrNull { kotlin.math.abs(it.at - c.at) }?.kg ?: return@mapNotNull null
    val lean = c.v["lean"] ?: c.v["fat"]?.let { kg * (1 - it / 100) } ?: return@mapNotNull null
    FatLean(c.at, kg - lean, lean)
}

/** Fat and lean kg as two lines: losing fat while keeping or gaining muscle shows even when the scale stands still. */
@Composable
fun FatLeanLines(s: AppState) {
    val pts = fatLean(s)
    if (pts.size < 2) return
    val zone = ZoneId.systemDefault()
    val df = dayFmt()
    Text(stringResource(R.string.comp_fat_lean, "%+.1f".format(pts.last().fatKg - pts.first().fatKg), "%+.1f".format(pts.last().leanKg - pts.first().leanKg),
        df.format(Instant.ofEpochMilli(pts.first().at).atZone(zone))), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
    for ((label, vals, colour) in listOf(Triple(R.string.comp_fat_kg, pts.map { it.fatKg.toFloat() }, androidx.compose.ui.graphics.Color(0xFFC47A0C)),
        Triple(R.string.comp_lean_kg, pts.map { it.leanKg.toFloat() }, androidx.compose.ui.graphics.Color(0xFF4F9A47)))) {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
        LineGraph(vals, Modifier.fillMaxWidth().height(90.dp), colour = colour, yLabel = { "%.0f".format(it) },
            pointLabel = { i, v -> "${df.format(Instant.ofEpochMilli(pts[i].at).atZone(zone))}: %.1f kg".format(v) })
    }
}

// ---------------- Progress > Composition tab and the progress page ----------------

/** The composition page (from the Body composition card, or right after saving a scale screenshot). */
val compPageOpen = mutableStateOf(false)

@Composable
fun CompPage(s: AppState) = FullPage(stringResource(R.string.comp_title), { compPageOpen.value = false }) { CompTab(s) }

/** The weigh-in's weight: the weight log entry nearest to it (within 12 h). */
private fun weightAt(s: AppState, at: Long) = s.weights.filter { kotlin.math.abs(it.at - at) <= 12 * 3_600_000L }.minByOrNull { kotlin.math.abs(it.at - at) }?.kg

private fun fmtComp(k: String, v: Double) = if (k == "bmr" || k == "age" || k == "visceral") "%.0f".format(v) else "%.1f".format(v)

/** Everything the last weigh-in said (the whole screenshot), each value with its change since the one before and the healthy range. */
@Composable
fun CompTab(s: AppState) {
    val names = stringArrayResource(R.array.comp_names)
    val zone = ZoneId.systemDefault()
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { it?.let { u -> compImage.value = u } }
    var progress by remember { mutableStateOf(false) }
    if (progress) CompProgressPage(s) { progress = false }
    val list = s.comps.sortedBy { it.at }
    val last = list.lastOrNull()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton({ pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }, Modifier.weight(1f)) { Text(stringResource(R.string.comp_read)) }
        OutlinedButton({ compImage.value = Uri.EMPTY }) { Text(stringResource(R.string.comp_type)) }
    }
    if (last == null) { Part(stringResource(R.string.comp_title)) { Text(stringResource(R.string.comp_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }; return }
    val sources = androidx.compose.ui.res.stringArrayResource(R.array.comp_sources)
    val src = sources[listOf("renpho", "healthconnect", "manual").indexOf(last.source).coerceAtLeast(0)]
    Part(stringResource(R.string.comp_last, dateFmt("EEE d MMM, HH:mm").format(Instant.ofEpochMilli(last.at).atZone(zone)))) {
        Text(src, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val sex = s.food.profile?.sex
        val prevOf = { k: String -> list.dropLast(1).lastOrNull { k in it.v }?.v?.get(k) }
        // Weight and BMI first, then every value the scale gave, in the scale's order.
        val kg = weightAt(s, last.at)
        val rows = listOfNotNull(kg?.let { Triple(stringResource(R.string.weight) + " (kg)", "%.1f".format(it), null as String?) },
            kg?.let { w -> s.profile?.heightCm?.let { h -> Triple(stringResource(R.string.comp_bmi), "%.1f".format(w / (h / 100.0) / (h / 100.0)), "18.5–24.9") } })
        for ((n, v, range) in rows) CompRow(n, v, null, range?.let { stringResource(R.string.comp_healthy, it) })
        val m = last.v.toMutableMap()
        if ("water" !in m && kg != null) m["waterKg"]?.let { m["water"] = it / kg * 100 }
        if ("lean" !in m && kg != null) m["fat"]?.let { m["lean"] = kg * (1 - it / 100) }
        for (k in COMP_KEYS) {
            val v = m[k] ?: continue
            val d = prevOf(k)?.let { v - it }?.takeIf { kotlin.math.abs(it) >= 0.05 }
            CompRow(names[COMP_KEYS.indexOf(k)], fmtComp(k, v), d?.let { (if (it < 0) "↓ " else "↑ ") + fmtComp(k, kotlin.math.abs(it)) }, compRange(k, sex))
        }
        if (compNow(s, System.currentTimeMillis())["lean"] != null) Text(plainText(R.string.comp_used, R.string.comp_used_plain), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        Button({ progress = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.comp_progress)) }
    }
    Part(stringResource(R.string.hr_about)) { Text(stringResource(R.string.comp_info), style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun CompRow(name: String, value: String, change: String?, range: String?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name)
            range?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        change?.let { Text("$it  ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(value, fontWeight = FontWeight.Bold)
    }
}

/** Every value over time: a line per value with its change since the first reading, fat vs lean kg, and the list of weigh-ins. */
@Composable
private fun CompProgressPage(s: AppState, onDismiss: () -> Unit) {
    val names = stringArrayResource(R.array.comp_names)
    val zone = ZoneId.systemDefault()
    val df = dayFmt()
    val list = s.comps.sortedBy { it.at }
    FullPage(stringResource(R.string.comp_progress), onDismiss) {
        Part(stringResource(R.string.comp_fat_lean_title)) { FatLeanLines(s); if (fatLean(s).size < 2) Text(stringResource(R.string.comp_need_two), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        for (k in COMP_KEYS) {
            val pts = list.filter { k in it.v }
            if (pts.isEmpty()) continue
            Part(names[COMP_KEYS.indexOf(k)]) {
                val first = pts.first().v.getValue(k); val now = pts.last().v.getValue(k)
                Text(fmtComp(k, now) + if (pts.size > 1) "   (" + (if (now - first < 0) "↓ " else "↑ ") + fmtComp(k, kotlin.math.abs(now - first)) + " " +
                    stringResource(R.string.comp_since, df.format(Instant.ofEpochMilli(pts.first().at).atZone(zone))) + ")" else "", fontWeight = FontWeight.SemiBold)
                compRange(k, s.food.profile?.sex)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (pts.size >= 2) LineGraph(pts.map { it.v.getValue(k).toFloat() }, Modifier.fillMaxWidth().height(110.dp), colour = areaColour(Area.WEIGHT),
                    yLabel = { "%.0f".format(it) }, pointLabel = { i, v -> "${df.format(Instant.ofEpochMilli(pts[i].at).atZone(zone))}: ${fmtComp(k, v.toDouble())}" })
            }
        }
        Part(stringResource(R.string.comp_history)) {
            val sources = androidx.compose.ui.res.stringArrayResource(R.array.comp_sources)
            for (c in list.asReversed()) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dateFmt("d MMM yyyy, HH:mm").format(Instant.ofEpochMilli(c.at).atZone(zone)) + " · " +
                    sources[listOf("renpho", "healthconnect", "manual").indexOf(c.source).coerceAtLeast(0)] + " · " + stringResource(R.string.comp_n_values, c.v.size),
                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                IconButton({ App.store.update { it.copy(comps = it.comps.filter { x -> x !== c }) } }) {
                    Icon(androidx.compose.material.icons.Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
