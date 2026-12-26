package com.cavylife

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.ui.draw.clip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.format.TextStyle

/** Open the workout maker (from the Workouts tab, a week day or the widget). */
val makerOpen = mutableStateOf(false)

/** The Exercise tab's sub-tab, kept so closing the maker lands back on Workouts. */
val exercisePage = mutableIntStateOf(0) // 0 Workouts, 1 Move, 2 Records

private enum class Page { DAYS, SPLIT, PLACE, GEAR, TIME, FOCUS, FEEL, EXTRAS, AVOID, WEEK, PREVIEW }

/** The maker's answers, saved in the state so leaving the screen (or the app) and coming back continues where you were. */
data class Draft(
    val page: String = "", val single: Boolean = false, val minutes: Int = 45, val supersets: Boolean = false,
    val focus: Focus = Focus.AUTO, val custom: Set<String> = emptySet(), val feel: Feel = Feel.NORMAL,
    val warmup: Boolean = true, val cooldown: Boolean = false, val avoid: Set<Avoid> = emptySet(),
    val plan: List<Step>? = null, val planFocus: Focus? = null, val why: Why? = null, val previewDay: Int? = null,
    val cardio: Cardio? = null, val cardioBlock: Boolean? = null, // null: the cavy picks
)

fun draftJson(d: Draft): String = JSONObject().put("page", d.page).put("single", d.single).put("minutes", d.minutes).put("supersets", d.supersets)
    .put("focus", d.focus.name).put("custom", JSONArray(d.custom.toList())).put("feel", d.feel.name).put("warmup", d.warmup).put("cooldown", d.cooldown)
    .put("avoid", JSONArray(d.avoid.map { it.name })).put("plan", d.plan?.let { JSONArray(it.map(::stepJson)) } ?: JSONObject.NULL)
    .put("planFocus", d.planFocus?.name ?: JSONObject.NULL).put("why", d.why?.name ?: JSONObject.NULL).put("previewDay", d.previewDay ?: JSONObject.NULL)
    .put("cardio", d.cardio?.name ?: JSONObject.NULL).put("cardioBlock", d.cardioBlock ?: JSONObject.NULL).toString()

fun parseDraft(json: String?): Draft? = json?.let { runCatching {
    val o = JSONObject(it)
    fun strs(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { i -> a.getString(i) } } ?: emptyList()
    Draft(o.optString("page"), o.optBoolean("single"), o.optInt("minutes", 45), o.optBoolean("supersets"),
        Focus.valueOf(o.optString("focus", "AUTO")), strs("custom").toSet(), Feel.valueOf(o.optString("feel", "NORMAL")),
        o.optBoolean("warmup", true), o.optBoolean("cooldown"), strs("avoid").map { a -> Avoid.valueOf(a) }.toSet(),
        if (o.isNull("plan")) null else steps(o.optJSONArray("plan")),
        if (o.isNull("planFocus")) null else Focus.valueOf(o.getString("planFocus")),
        if (o.isNull("why")) null else Why.valueOf(o.getString("why")),
        if (o.isNull("previewDay")) null else o.getInt("previewDay"),
        if (!o.has("cardio") || o.isNull("cardio")) null else runCatching { Cardio.valueOf(o.getString("cardio")) }.getOrNull(),
        if (!o.has("cardioBlock") || o.isNull("cardioBlock")) null else o.getBoolean("cardioBlock"))
}.getOrNull() }

/** Opens the maker: continues a saved draft of the same kind, or starts fresh. */
fun openMaker(single: Boolean, previewDay: Int? = null) {
    App.store.update { s ->
        val old = parseDraft(s.makerDraft)
        val d = when {
            previewDay != null -> (old ?: Draft()).copy(single = false, page = Page.PREVIEW.name, previewDay = previewDay)
            old != null && old.single == single && old.page != Page.PREVIEW.name -> old
            else -> s.settings.let { st -> Draft(single = single, minutes = st.defMinutes, supersets = st.defSupersets, warmup = st.defWarmup, cooldown = st.defCooldown) }
        }
        s.copy(makerDraft = draftJson(d))
    }
    makerOpen.value = true
}

private fun closeMaker(clear: Boolean) {
    if (clear) App.store.update { it.copy(makerDraft = null) }
    exercisePage.intValue = 0
    makerOpen.value = false
}

/** Gear grouped for the tick lists. */
val GEAR_GROUPS = listOf(
    R.string.gear_free to listOf("body", "dumbbells", "barbell", "rack", "bench", "ez_bar", "kettlebells", "bands", "pullup_bar", "dip_bars", "med_ball", "exercise_ball", "foam_roll"),
    R.string.gear_machines to listOf("cable", "lat_pulldown", "row_machine", "chest_press", "shoulder_press", "pec_deck", "leg_press", "hack_squat",
        "leg_curl", "leg_extension", "hip_machine", "calf_machine", "smith", "glute_machine", "other_machines"),
    R.string.gear_extras to listOf("plate_loaded", "landmine", "belt_squat", "assisted_machine", "rotary_torso", "preacher", "ghd", "reverse_hyper", "back_ext", "seated_calf"),
    R.string.gear_attach to listOf("cable_rope", "cable_vbar", "cable_handle", "ankle_strap"),
    R.string.gear_func to listOf("trx", "sliders", "ab_wheel", "sandbag", "battle_ropes", "plyo_box", "sled"),
    R.string.gear_cardio to listOf("treadmill", "bike", "rower", "elliptical", "stairs", "other"),
)

/** A database exercise that shows each piece of gear being used (its photo is the gear's picture). */
val GEAR_PHOTO = mapOf(
    "body" to "Pushups", "dumbbells" to "Dumbbell Bicep Curl", "barbell" to "Barbell Curl", "rack" to "Barbell Squat",
    "bench" to "Dumbbell Bench Press", "ez_bar" to "EZ-Bar Curl", "kettlebells" to "One-Arm Kettlebell Swings", "bands" to "Band Pull Apart",
    "pullup_bar" to "Pullups", "dip_bars" to "Parallel Bar Dip", "med_ball" to "Medicine Ball Chest Pass", "exercise_ball" to "Exercise Ball Crunch",
    "foam_roll" to "Calves-SMR", "cable" to "Cable Crossover", "lat_pulldown" to "Wide-Grip Lat Pulldown", "row_machine" to "Seated Cable Rows",
    "chest_press" to "Leverage Chest Press", "shoulder_press" to "Machine Shoulder (Military) Press", "pec_deck" to "Butterfly",
    "leg_press" to "Leg Press", "hack_squat" to "Hack Squat", "leg_curl" to "Lying Leg Curls", "leg_extension" to "Leg Extensions",
    "hip_machine" to "Thigh Abductor", "calf_machine" to "Standing Calf Raises", "smith" to "Smith Machine Squat", "glute_machine" to "Barbell Hip Thrust",
    "other_machines" to "Leverage Iso Row", "treadmill" to "Jogging, Treadmill", "bike" to "Bicycling, Stationary", "rower" to "Rowing, Stationary",
    "elliptical" to "Elliptical Trainer", "stairs" to "Stairmaster", "other" to "Atlas Stones",
    "plate_loaded" to "Leverage High Row", "landmine" to "Landmine 180's", "belt_squat" to "Belt Squat", "assisted_machine" to "Assisted Pull-Up Machine",
    "rotary_torso" to "Torso Rotation Machine", "preacher" to "Preacher Curl", "ghd" to "Glute Ham Raise", "reverse_hyper" to "Reverse Hyperextension",
    "back_ext" to "Hyperextensions (Back Extensions)", "seated_calf" to "Seated Calf Raise", "cable_rope" to "Triceps Pushdown - Rope Attachment",
    "cable_vbar" to "Triceps Pushdown - V-Bar Attachment", "cable_handle" to "Standing One-Arm Cable Curl", "ankle_strap" to "One-Legged Cable Kickback",
    "trx" to "Suspended Row", "sliders" to "Sliding Lateral Lunge", "ab_wheel" to "Ab Roller", "sandbag" to "Sandbag Load", "battle_ropes" to "Battling Ropes",
    "plyo_box" to "Front Box Jump", "sled" to "Sled Push",
)

fun gearName(ctx: android.content.Context, g: String): String = ctx.resources.getStringArray(R.array.gear)[GEAR.indexOf(g).coerceAtLeast(0)]

/**
 * Gear like the exercise list: a search box, then each group as a 2-column grid of photo cards (a photo of an exercise
 * that uses it, or its drawing), ticked ones highlighted, and All / None per group.
 */
@Composable
fun GearPicker(sel: Set<String>, set: (Set<String>) -> Unit) {
    val ctx = LocalContext.current
    val byName = remember { ExDb.all(ctx).associateBy { it.name } }
    var q by remember { mutableStateOf("") }
    OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, label = { Text(stringResource(R.string.search)) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) })
    for ((title, all) in GEAR_GROUPS) {
        val items = all.filter { matches(q, Lang.bothItem(ctx, R.array.gear, GEAR.indexOf(it).coerceAtLeast(0))) }
        if (items.isEmpty()) continue
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            val allOn = items.all { it in sel }
            TextButton({ set(if (allOn) sel - items.toSet() else sel + items) }) { Text(stringResource(if (allOn) R.string.gear_none else R.string.gear_all)) }
        }
        for (pair in items.chunked(2)) Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (g in pair) {
                val on = g in sel
                Card(Modifier.weight(1f).clickable { set(if (on) sel - g else sel + g) }, shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh),
                    border = if (on) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null) {
                    Box {
                        GEAR_PHOTO[g]?.let { byName[it] }?.let { ExThumb(it, Modifier.fillMaxWidth().aspectRatio(1.15f)) }
                            ?: Box(Modifier.fillMaxWidth().aspectRatio(1.15f), contentAlignment = Alignment.Center) { Text("🏋️", fontSize = 32.sp) }
                        Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                            Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(Color.White),
                            tint = if (on) MaterialTheme.colorScheme.primary else Color.Gray)
                    }
                    ScrollText(gearName(ctx, g), Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** A big tappable list row with a tick at the end. */
@Composable
fun BigRow(checked: Boolean, onClick: () -> Unit, single: Boolean = false, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            content()
            if (single) androidx.compose.material3.RadioButton(checked, onClick) else Checkbox(checked, { onClick() })
        }
    }
}

fun dayName(d: Int, style: TextStyle = TextStyle.SHORT): String = DayOfWeek.of(d).getDisplayName(style, java.util.Locale.getDefault())

/** Seven round weekday buttons in one line. */
@Composable
fun WeekdayPicker(sel: Set<Int>, set: (Set<Int>) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (d in 1..7) Surface(Modifier.size(42.dp).clickable { set(if (d in sel) sel - d else sel + d) }, shape = CircleShape,
            color = if (d in sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh) {
            Box(contentAlignment = Alignment.Center) {
                Text(dayName(d, TextStyle.NARROW), fontWeight = FontWeight.Bold,
                    color = if (d in sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MakerScreen(s: AppState, modifier: Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = s.profile ?: return
    val now = rememberNow()
    val zone = ZoneId.systemDefault()
    val d = parseDraft(s.makerDraft) ?: Draft()
    fun save(n: Draft) = App.store.update { it.copy(makerDraft = draftJson(n)) }
    val weekMode = !d.single
    val pages = Page.entries.filter {
        when (it) {
            Page.DAYS -> weekMode && s.settings.trainDays.size < 2
            Page.SPLIT -> weekMode
            Page.FOCUS -> !weekMode
            Page.WEEK -> weekMode
            Page.PREVIEW -> !weekMode || d.previewDay != null
            // A week is made ahead: how you feel and what is sore are asked when a day's workout starts.
            Page.FEEL, Page.AVOID -> !weekMode
            else -> true
        }
    }
    val page = pages.firstOrNull { it.name == d.page } ?: pages.first()
    val at = pages.indexOf(page)
    var forward by remember { mutableStateOf(true) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var editPlace by remember { mutableStateOf<Place?>(null) }
    var confirmRemake by remember { mutableStateOf(false) }
    val place = s.places.firstOrNull { it.id == s.settings.lastPlace } ?: s.places.firstOrNull()
    val gear = place?.equipment ?: setOf("body")
    fun req() = GenRequest(gear, d.minutes, d.focus, d.custom, if (weekMode) Feel.NORMAL else d.feel, d.warmup, d.cooldown,
        if (weekMode) emptySet() else d.avoid, d.supersets, currentKg(s), s.settings.exWeights, s.settings.split, d.cardio, d.cardioBlock)
    var askToday by remember { mutableStateOf<Triple<List<Step>, String?, Int>?>(null) }

    fun make(from: Draft) {
        val t = System.currentTimeMillis()
        if (weekMode) {
            val w = makeWeek(ExDb.all(ctx), req(), p.mainGoal, p.experience, s.workouts, s.settings.trainDays, s.settings.favs, s.settings.hidden, t, zone)
            App.store.update { it.copy(week = w, makerDraft = draftJson(from.copy(page = Page.WEEK.name))) }
        } else {
            val pl = generate(ExDb.all(ctx), req(), p.mainGoal, p.experience, s.workouts, s.settings.trainDays.size.takeIf { it > 0 },
                s.settings.favs, s.settings.hidden, t, zone)
            save(from.copy(page = Page.PREVIEW.name, plan = pl.steps, planFocus = pl.focus, why = pl.why))
        }
    }
    fun go(delta: Int) {
        forward = delta > 0
        // From a week day's preview, back returns to the week.
        if (delta < 0 && page == Page.PREVIEW && d.previewDay != null) { save(d.copy(page = Page.WEEK.name, previewDay = null)); return }
        val next = at + delta
        if (next < 0) { closeMaker(false); return }
        val target = pages[next.coerceAtMost(pages.lastIndex)]
        if (delta > 0 && (target == Page.WEEK || (target == Page.PREVIEW && !weekMode))) make(d) else save(d.copy(page = target.name))
    }
    BackHandler { if (progress == null) go(-1) }
    val nextOk = when (page) {
        Page.DAYS -> s.settings.trainDays.size >= 2; Page.PLACE -> place != null; Page.FOCUS -> d.focus != Focus.CUSTOM || d.custom.isNotEmpty(); else -> true
    }

    // Steps shown on the preview: the single plan, or one day of the week.
    val dayItem = d.previewDay?.let { day -> s.week?.items?.firstOrNull { it.day == day } }
    val previewSteps = if (dayItem != null) dayItem.steps else d.plan.orEmpty()
    fun setPreview(steps: List<Step>) {
        if (dayItem != null) App.store.update { st -> st.copy(week = st.week?.let { w -> w.copy(items = w.items.map { if (it.day == dayItem.day) it.copy(steps = steps) else it }) }) }
        else save(d.copy(plan = steps))
    }
    fun start(steps: List<Step>, focus: String?, planDay: Int?) = scope.launch {
        progress = 0 to 1
        ExDb.prefetch(ctx, steps.map { it.exId }) { a, b -> progress = a to b }
        progress = null
        App.store.update { startWorkout(it, Activity.WEIGHTS, System.currentTimeMillis(), steps, focus = focus, planDay = planDay, partner = takePartner()).copy(makerDraft = null) }
        exercisePage.intValue = 0
        makerOpen.value = false
    }

    askToday?.let { (steps, focus, day) ->
        TodayDialog({ askToday = null }) { feel, avoid ->
            askToday = null
            start(adjustForToday(steps, feel, avoid, ExDb.all(ctx), gear, s.settings.hidden), focus, day)
        }
    }

    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ go(-1) }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
            LinearProgressIndicator({ (at + 1f) / pages.size }, Modifier.weight(1f).padding(horizontal = 8.dp))
            IconButton({ closeMaker(true) }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
        }
        // Swipe right goes back, swipe left goes to the next question (making the plan itself needs the Next button).
        val makesPlan = pages.getOrNull(at + 1).let { it == Page.WEEK || (it == Page.PREVIEW && !weekMode) }
        val swipe = with(androidx.compose.ui.platform.LocalDensity.current) { 80.dp.toPx() }
        AnimatedContent(page, Modifier.weight(1f).pointerInput(page, nextOk, makesPlan) {
            var dx = 0f
            detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
                if (progress == null) when {
                    dx > swipe -> go(-1)
                    dx < -swipe && nextOk && !makesPlan && at < pages.lastIndex && page != Page.WEEK && page != Page.PREVIEW -> go(1)
                }
            }) { _, amount -> dx += amount }
        }, label = "maker", transitionSpec = { slideFade(forward) }) { pg ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val look = cavyLook(s, now, zone).copy(headband = true)
                if (pg != Page.PREVIEW && pg != Page.WEEK) CavyMoveView(look, listOf(Move.PUSH, Move.SQUAT, Move.PULL, Move.WHEEL, Move.JUMP, Move.STRETCH, Move.CARRY, Move.CORE)[pg.ordinal % 8],
                    Modifier.size(110.dp).align(Alignment.CenterHorizontally))
                @Composable fun title(r: Int) = Text(stringResource(r), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                when (pg) {
                    Page.DAYS -> {
                        title(R.string.mk_which_days)
                        Text(stringResource(R.string.mk_days_note), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        WeekdayPicker(s.settings.trainDays) { sel -> App.store.update { it.copy(settings = it.settings.copy(trainDays = sel, daysPerWeek = sel.size.takeIf { n -> n > 0 })) } }
                        if (s.settings.trainDays.size >= 2) Text(stringResource(R.string.mk_split, splitName(ctx, s.settings.trainDays.size, s.settings.split)), fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        TextButton({ save(Draft(single = true)) }, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.mk_only_today)) }
                    }
                    Page.SPLIT -> {
                        title(R.string.mk_split_q)
                        PickHint(true)
                        Text(stringResource(R.string.mk_split_note), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        SplitPicker(s.settings.trainDays.size, s.settings.split) { k -> App.store.update { it.copy(settings = it.settings.copy(split = k)) } }
                    }
                    Page.PLACE -> {
                        title(R.string.mk_place)
                        PickHint(true)
                        for (pl in s.places) BigRow(pl.id == place?.id, { App.store.update { it.copy(settings = it.settings.copy(lastPlace = pl.id)) } }, single = true) {
                            Text(if (pl.id == 1L) "🏠" else "🏋️", fontSize = 32.sp, modifier = Modifier.padding(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(placeName(ctx, pl), style = MaterialTheme.typography.titleMedium)
                                Text((if (pl.equipment.size == 1) stringResource(R.string.mk_item) else stringResource(R.string.mk_items, pl.equipment.size)), style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton({ editPlace = pl }) { Icon(Icons.Rounded.Edit, stringResource(R.string.edit_place), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        OutlinedButton({ editPlace = Place(0, "", setOf("body")) }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.add_place)) }
                    }
                    Page.GEAR -> {
                        title(R.string.mk_gear)
                        PickHint(false)
                        Text(stringResource(R.string.mk_gear_note, place?.let { placeName(ctx, it) } ?: ""), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        GearPicker(gear) { sel -> place?.let { pl -> App.store.update { st -> st.copy(places = st.places.map { if (it.id == pl.id) it.copy(equipment = sel + "body") else it }) } } }
                    }
                    Page.TIME -> {
                        title(R.string.mk_time)
                        PickHint(true)
                        for (m in listOf(20, 30, 45, 60, 75, 90)) BigRow(d.minutes == m, { save(d.copy(minutes = m, supersets = m <= 30)) }, single = true) {
                            Text("⏱️", fontSize = 28.sp, modifier = Modifier.padding(8.dp))
                            Text("$m min", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.mk_supersets), fontWeight = FontWeight.SemiBold)
                                Text(stringResource(R.string.mk_supersets_note), style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(d.supersets, { save(d.copy(supersets = it)) })
                        }
                    }
                    Page.FOCUS -> {
                        title(R.string.mk_focus)
                        PickHint(true)
                        val names = stringArrayResource(R.array.focuses)
                        Text(stringResource(R.string.mk_auto_note, names[plannedFocus(s.settings.daysPerWeek, s.workouts).ordinal]), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        for (f in PICKABLE_FOCUS) BigRow(d.focus == f, { save(d.copy(focus = f)) }, single = true) {
                            val ms = FOCUS_MUSCLES[f].orEmpty().toSet()
                            if (ms.isNotEmpty()) MiniBody(ms, Modifier.size(64.dp)) else Text(if (f == Focus.AUTO) "✨" else "🎯", fontSize = 32.sp, modifier = Modifier.padding(12.dp))
                            Text(names[f.ordinal], Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
                        }
                        if (d.focus == Focus.CUSTOM) {
                            fun flip(m: String) = save(d.copy(custom = if (m in d.custom) d.custom - m else d.custom + m))
                            Text(stringResource(R.string.mk_tap_body), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), fontWeight = FontWeight.SemiBold)
                            val on = MaterialTheme.colorScheme.primary
                            BodyMap({ if (it in d.custom) on else null }, null) { m -> m?.let(::flip) }
                            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (m in MUSCLES) ManyChip(m in d.custom, { flip(m) }, { Text(muscleName(ctx, m)) })
                            }
                        }
                    }
                    Page.FEEL -> {
                        title(R.string.mk_feel)
                        PickHint(true)
                        SleepHint(s)
                        for ((i, label) in stringArrayResource(R.array.feelings).withIndex()) BigRow(d.feel.ordinal == i, { save(d.copy(feel = Feel.entries[i])) }, single = true) {
                            CavyView(look.copy(headband = false, mood = listOf(Mood.CALM, Mood.PEEKISH, Mood.GLOWING)[i]), Modifier.size(64.dp))
                            Text(label, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Page.EXTRAS -> {
                        title(R.string.mk_extras)
                        PickHint(false)
                        BigRow(d.warmup, { save(d.copy(warmup = !d.warmup)) }) {
                            CavyMoveView(look, Move.WHEEL, Modifier.size(64.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(stringResource(R.string.mk_warmup), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.mk_warmup_note), style = MaterialTheme.typography.bodySmall) }
                        }
                        // The cardio part (auto by goal and time, or on/off) and what the warm-up and cardio run on.
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(stringResource(R.string.mk_cardio), style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.mk_cardio_note), style = MaterialTheme.typography.bodySmall)
                                Segmented(listOf(stringResource(R.string.mk_auto), stringResource(R.string.on), stringResource(R.string.off)),
                                    when (d.cardioBlock) { null -> 0; true -> 1; false -> 2 }) { save(d.copy(cardioBlock = when (it) { 1 -> true; 2 -> false; else -> null })) }
                                Text(stringResource(R.string.mk_cardio_on), style = MaterialTheme.typography.labelLarge)
                                val names = stringArrayResource(R.array.cardio_names)
                                ScrollRow {
                                    OneChip(d.cardio == null, { save(d.copy(cardio = null)) }, { Text(stringResource(R.string.mk_auto)) })
                                    for (c in Cardio.entries.filter { it.gear in gear }) OneChip(d.cardio == c, { save(d.copy(cardio = c)) }, { Text(names[c.ordinal]) })
                                }
                            }
                        }
                        BigRow(d.cooldown, { save(d.copy(cooldown = !d.cooldown)) }) {
                            CavyMoveView(look, Move.STRETCH, Modifier.size(64.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(stringResource(R.string.mk_cooldown), style = MaterialTheme.typography.titleMedium); Text(stringResource(R.string.mk_cooldown_note), style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                    Page.AVOID -> {
                        title(R.string.mk_avoid)
                        PickHint(false)
                        Text(stringResource(R.string.mk_avoid_note), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        val areaMuscles = listOf(setOf("quadriceps"), setOf("lower back"), setOf("shoulders"), setOf("forearms"), setOf("neck", "traps"))
                        for ((i, label) in stringArrayResource(R.array.avoid_areas).withIndex()) {
                            val a = Avoid.entries[i]
                            BigRow(a in d.avoid, { save(d.copy(avoid = if (a in d.avoid) d.avoid - a else d.avoid + a)) }) {
                                MiniBody(areaMuscles[i], Modifier.size(64.dp), Color(0xFFE8505B))
                                Text(label, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                    Page.WEEK -> s.week?.let { w ->
                        title(R.string.mk_week_title)
                        Text(stringResource(R.string.mk_week_note), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        WeekList(s, w) { day -> save(d.copy(page = Page.PREVIEW.name, previewDay = day)) }
                    }
                    Page.PREVIEW -> Preview(s, previewSteps, dayItem?.focus?.let { Focus.valueOf(it) } ?: d.planFocus ?: Focus.FULL,
                        if (dayItem != null) Why.PLAN else d.why ?: Why.CHOSEN, gear, progress, d.feel, dayItem?.day, ::setPreview)
                }
            }
        }
        val bottom = Modifier.fillMaxWidth().padding(16.dp)
        when (page) {
            Page.WEEK -> s.week?.let { w ->
                val next = nextWeekItem(w, s.workouts, zone)
                Column(bottom) {
                TextButton({ closeMaker(true) }, Modifier.fillMaxWidth(), enabled = progress == null) { Text(stringResource(R.string.save_for_later)) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ confirmRemake = true }, Modifier.weight(1f), enabled = progress == null) { Text(stringResource(R.string.regenerate)) }
                    if (next != null) Button({ askToday = Triple(next.steps, next.focus, next.day) }, Modifier.weight(1f), enabled = progress == null) {
                        Text(stringResource(R.string.start_now))
                    }
                }
                }
            }
            Page.PREVIEW -> Row(bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dayItem == null) OutlinedButton({ confirmRemake = true }, Modifier.weight(1f), enabled = progress == null) { Text(stringResource(R.string.regenerate)) }
                Button({
                    val focus = dayItem?.focus ?: d.planFocus?.takeIf { it != Focus.CUSTOM }?.name
                    if (dayItem != null) askToday = Triple(previewSteps, focus, dayItem.day) else start(previewSteps, focus, null)
                }, Modifier.weight(1f),
                    enabled = progress == null && previewSteps.isNotEmpty()) { Text(stringResource(R.string.start_workout)) }
            }
            else -> Button({ go(1) }, bottom, enabled = nextOk) { Text(stringResource(R.string.next)) }
        }
    }
    editPlace?.let { PlaceDialog(it, s.places.size > 1) { editPlace = null } }
    if (confirmRemake) AlertDialog(
        onDismissRequest = { confirmRemake = false },
        title = { Text(stringResource(R.string.remake_q)) },
        text = { Text(stringResource(if (page == Page.WEEK) R.string.remake_week_text else R.string.remake_text)) },
        confirmButton = { TextButton({ confirmRemake = false; make(d) }) { Text(stringResource(R.string.regenerate)) } },
        dismissButton = { TextButton({ confirmRemake = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The week's workouts: day, focus, size, done or next. */
@Composable
fun WeekList(s: AppState, w: WeekPlan, onOpen: (Int) -> Unit) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val done = weekDone(w, s.workouts, zone)
    val next = nextWeekItem(w, s.workouts, zone)
    val names = stringArrayResource(R.array.focuses)
    for (it in w.items) {
        val main = it.steps.filter { st -> st.kind == "main" }
        Card(Modifier.fillMaxWidth().clickable { onOpen(it.day) }, colors = CardDefaults.cardColors(containerColor = when {
            it.day in done -> MaterialTheme.colorScheme.secondaryContainer
            it == next -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainer
        })) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                MiniBody(main.mapNotNull { st -> ExDb.byId(ctx, st.exId)?.primary?.firstOrNull() }.toSet(), Modifier.size(56.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    val day = if (weekDate(w, it.day) == java.time.LocalDate.now(zone)) stringResource(R.string.today) else dayName(it.day, TextStyle.FULL).replaceFirstChar { c -> c.uppercase() }
                    Text("$day · ${names[Focus.valueOf(it.focus).ordinal]}", style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.mk_summary, main.size, estimateMin(it.steps)), style = MaterialTheme.typography.bodySmall)
                }
                if (it.day in done) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                else if (it == next) Text(stringResource(R.string.next_up), color = LocalAccentText.current, fontWeight = FontWeight.Bold)
            }
        }
    }
}

fun splitKind(days: Int, choice: String?) = SplitKind.entries.firstOrNull { it.name == choice } ?: defaultSplit(days)

fun splitName(ctx: android.content.Context, days: Int, choice: String?) = ctx.getString(when (splitKind(days, choice)) {
    SplitKind.FULL -> R.string.split_full; SplitKind.UPPER_LOWER -> R.string.split_ul; SplitKind.PPL -> R.string.split_ppl; SplitKind.EMPHASIS -> R.string.split_emph
})

/** The week splits as big rows: a mini body per day, the name, what each day trains; the default for [days] is marked. */
@Composable
fun SplitPicker(days: Int, choice: String?, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    val names = stringArrayResource(R.array.focuses)
    val sel = splitKind(days, choice)
    for (k in SplitKind.entries) BigRow(k == sel, { onPick(k.name) }, single = true) {
        Column(Modifier.weight(1f)) {
            Row { for (f in k.days) MiniBody(FOCUS_MUSCLES[f].orEmpty().toSet(), Modifier.size(52.dp)) }
            Text(splitName(ctx, days, k.name).replaceFirstChar { it.uppercase() } + if (k == defaultSplit(days)) " ⭐" else "", style = MaterialTheme.typography.titleMedium)
            Text(k.days.joinToString(" → ") { names[it.ordinal] }, style = MaterialTheme.typography.bodySmall)
        }
    }
    Text(stringResource(R.string.split_star), style = MaterialTheme.typography.bodySmall)
}

/** What the workout is: body map, why, time, equipment, and each exercise (favourite / change / remove). */
@Composable
private fun Preview(s: AppState, steps: List<Step>, focus: Focus, why: Why, gear: Set<String>, progress: Pair<Int, Int>?, feel: Feel, day: Int?, onChange: (List<Step>) -> Unit) {
    val ctx = LocalContext.current
    val p = s.profile ?: return
    val names = stringArrayResource(R.array.focuses)
    var info by remember { mutableStateOf(false) }
    var changeAt by remember { mutableStateOf<Int?>(null) }
    var removeAt by remember { mutableStateOf<Int?>(null) }
    val main = steps.filter { it.kind == "main" }.mapNotNull { ExDb.byId(ctx, it.exId) }
    val primary = main.flatMap { it.primary }.toSet()
    val secondary = main.flatMap { it.secondary }.toSet() - primary
    Text((day?.let { dayName(it, TextStyle.FULL).replaceFirstChar { c -> c.uppercase() } + " · " } ?: "") + names[focus.ordinal], style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(R.string.mk_summary, main.size, estimateMin(steps)), fontWeight = FontWeight.SemiBold)
    Text(stringResource(when (why) { Why.PLAN -> R.string.why_plan; Why.RESTED -> R.string.why_rested; Why.CHOSEN -> R.string.why_chosen; Why.MUSCLES -> R.string.why_muscles }, names[focus.ordinal]))
    if (steps.isEmpty()) { Text(stringResource(R.string.generate_none), color = MaterialTheme.colorScheme.error); return }
    val strong = MaterialTheme.colorScheme.primary
    BodyMap({ m -> when (m) { in primary -> strong; in secondary -> strong.copy(alpha = 0.4f); else -> null } }, null) {}
    Text(stringResource(R.string.mk_muscles, primary.joinToString { muscleName(ctx, it) }), style = MaterialTheme.typography.bodySmall)
    // This week's hard sets per muscle after this workout, against the weekly target.
    val now = System.currentTimeMillis(); val zone = java.time.ZoneId.systemDefault()
    val week = remember(steps) {
        val byId = ExDb.all(ctx).associateBy { it.id }
        val w = weeklySets(s.workouts, byId, now, zone).toMutableMap()
        for (st in steps.filter { it.kind == "main" }) byId[st.exId]?.let { e ->
            val n = st.sets.count { !it.warm }.toDouble()
            e.primary.forEach { m -> w[m] = (w[m] ?: 0.0) + n }; e.secondary.forEach { m -> w[m] = (w[m] ?: 0.0) + n / 2 }
        }
        primary.associateWith { (w[it] ?: 0.0) }
    }
    val target = weeklyTarget(p.experience)
    Text(stringResource(R.string.mk_week_sets, target) + "\n" + week.entries.joinToString(" · ") { (m, v) -> "${muscleName(ctx, m)} ${"%.0f".format(v)}/$target" },
        style = MaterialTheme.typography.bodySmall)
    if (p.experience != Experience.NEW && isDeloadWeek(s.workouts, now, zone))
        Text(stringResource(R.string.mk_deload), color = LocalAccentText.current, style = MaterialTheme.typography.bodyMedium)
    val exs = steps.mapNotNull { ExDb.byId(ctx, it.exId) }
    val need = exs.flatMap { e -> gearFor(e).mapNotNull { grp -> grp.firstOrNull { it in gear } } }.toSet() - "body"
    if (need.isNotEmpty()) Text(stringResource(R.string.mk_equipment, need.joinToString { gearName(ctx, it) }))
    progress?.let { (a, b) ->
        Text(stringResource(R.string.downloading_photos, a, b))
        LinearProgressIndicator({ a.toFloat() / b }, Modifier.fillMaxWidth())
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.mk_exercises), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        IconButton({ info = true }) { Icon(Icons.Rounded.Info, stringResource(R.string.what_buttons), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    for ((i, st) in steps.withIndex()) {
        val e = ExDb.byId(ctx, st.exId) ?: continue
        val fav = e.id in s.settings.favs
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text(ExDb.name(ctx, e), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ExPhoto(e, Modifier.size(72.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                        val tag = when (st.kind) { "warmup" -> stringResource(R.string.warm_up); "cooldown" -> stringResource(R.string.cool_down); "cardio" -> stringResource(R.string.cardio_part); else -> null }
                            ?: st.group?.let { stringResource(R.string.superset_n, it) }
                        tag?.let { Text(it, color = LocalAccentText.current, style = MaterialTheme.typography.labelLarge) }
                        Text(stepTarget(ctx, st))
                        Text(e.primary.joinToString { muscleName(ctx, it) }, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (st.kind == "main") {
                        IconButton({ App.store.update { it.copy(settings = it.settings.copy(favs = if (fav) it.settings.favs - e.id else it.settings.favs + e.id)) } }) {
                            Icon(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, stringResource(R.string.favourite), tint = if (fav) Color(0xFFE8505B) else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton({ changeAt = i }) { Icon(Icons.Rounded.SwapHoriz, stringResource(R.string.change)) }
                    }
                    IconButton({ removeAt = i }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    if (info) AlertDialog(
        onDismissRequest = { info = false },
        title = { Text(stringResource(R.string.what_buttons)) },
        text = { Text(stringResource(R.string.buttons_help)) },
        confirmButton = { TextButton({ info = false }) { Text(stringResource(R.string.ok)) } },
    )
    changeAt?.let { i ->
        val e = ExDb.byId(ctx, steps[i].exId)
        if (e == null) changeAt = null
        else ChangeExercise(s, e, gear, { changeAt = null }) { n ->
            val st = steps[i]
            onChange(steps.toMutableList().also { it[i] = stepFor(n, p.mainGoal, p.experience, s.workouts, feel, currentKg(s), s.settings.exWeights).copy(group = st.group, kind = st.kind) })
            changeAt = null
        }
    }
    removeAt?.let { i ->
        AlertDialog(
            onDismissRequest = { removeAt = null },
            title = { Text(stringResource(R.string.remove_q)) },
            text = { Text(ExDb.byId(ctx, steps[i].exId)?.let { ExDb.name(ctx, it) } ?: "") },
            confirmButton = { TextButton({ onChange(steps.filterIndexed { j, _ -> j != i }); removeAt = null }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ removeAt = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Change an exercise: ask "just this time / never again", then pick (or let the cavy pick) one for the same muscle. */
@Composable
fun ChangeExercise(s: AppState, e: Ex, gear: Set<String>, onDismiss: () -> Unit, onPick: (Ex) -> Unit) {
    val ctx = LocalContext.current
    var never by remember { mutableStateOf<Boolean?>(null) }
    when (val nv = never) {
        null -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.change_q)) },
            text = { Text(stringResource(R.string.change_text)) },
            confirmButton = { TextButton({ never = true }) { Text(stringResource(R.string.change_never)) } },
            dismissButton = { TextButton({ never = false }) { Text(stringResource(R.string.change_once)) } },
        )
        else -> ExercisePicker(remember(nv) { swapOptions(ExDb.all(ctx), e, gear, s.settings.hidden + if (nv) setOf(e.id) else emptySet()) }, onDismiss, surprise = true,
            others = remember { usable(ExDb.all(ctx), gear, s.settings.hidden).filter { it.id != e.id } }) { n ->
            if (nv) App.store.update { it.copy(settings = it.settings.copy(hidden = it.settings.hidden + e.id)) }
            onPick(n)
        }
    }
}

/** "3 × 8–12" or "3 × 30 s" or "8 min". */
fun stepTarget(ctx: android.content.Context, st: Step): String {
    val work = st.sets.count { !it.warm }
    val warm = st.sets.count { it.warm }.takeIf { it > 0 }?.let { ctx.getString(R.string.plus_warm_sets, it) } ?: ""
    val kg = st.sets.firstOrNull { !it.warm }?.kg?.takeIf { it > 0 }?.let { " · ${fmtW(it)}" } ?: ""
    return when {
        st.timed && st.repsLo >= 120 -> "${st.repsLo / 60} min"
        st.timed -> "$work × ${st.repsLo} s"
        else -> "$work × ${st.repsLo}–${st.repsHi}$kg$warm"
    }
}

/** Starting a day of the week plan: how do you feel, anything sore? The workout adapts (sets, swaps). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TodayDialog(onDismiss: () -> Unit, onStart: (Feel, Set<Avoid>) -> Unit) {
    val s = App.store.state.value
    // After a short night the dialog starts on Tired (one set less).
    // ...or on a low readiness morning (short sleep, raised resting heart rate, low HRV).
    var feel by remember { mutableStateOf(if (poorNight(s, System.currentTimeMillis(), java.time.ZoneId.systemDefault()) ||
        readiness(s, System.currentTimeMillis(), java.time.ZoneId.systemDefault())?.level == 0) Feel.TIRED else Feel.NORMAL) }
    var avoid by remember { mutableStateOf(setOf<Avoid>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mk_feel)) },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SleepHint(s)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((i, label) in stringArrayResource(R.array.feelings).withIndex()) OneChip(feel.ordinal == i, { feel = Feel.entries[i] }, { Text(label) })
                }
                Text(stringResource(R.string.mk_avoid), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((i, label) in stringArrayResource(R.array.avoid_areas).withIndex()) {
                        val a = Avoid.entries[i]
                        ManyChip(a in avoid, { avoid = if (a in avoid) avoid - a else avoid + a }, { Text(label) })
                    }
                }
            }
        },
        confirmButton = { TextButton({ onStart(feel, avoid) }) { Text(stringResource(R.string.start_workout)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** "You slept 5 h 20 min last night: Tired is a good pick" after a short or poor night. */
@Composable
private fun SleepHint(s: AppState) {
    val now = System.currentTimeMillis(); val zone = java.time.ZoneId.systemDefault()
    if (!poorNight(s, now, zone)) return
    val n = lastNight(s.sleeps, now, zone) ?: return
    val m = n.minutes
    Text(if (m < 360) stringResource(R.string.sleep_short_workout, m / 60, m % 60) else stringResource(R.string.sleep_poor_workout, nightScore(s, n) ?: 0),
        color = LocalAccentText.current, style = MaterialTheme.typography.bodyMedium)
}
