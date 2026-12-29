package com.cavylife

import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Switch
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.HealthConnectClient
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

val MOVE_CARDS = listOf("today", "quick", "extip", "log")
val RECORD_CARDS = listOf("weekly", "prs", "cardio", "stepsChart", "recovery")

@Composable
fun ExerciseScreen(s: AppState, modifier: Modifier) {
    finishedWorkout.value?.let { id -> WorkoutSummary(s, id) { finishedWorkout.value = null } }
    val mode = if (libraryOpen.value) 3 else if (s.activeWorkout != null) 2 else if (makerOpen.value) 1 else 0
    androidx.compose.animation.AnimatedContent(mode, modifier, label = "exercise", transitionSpec = { slideFade(targetState > initialState) }) { m ->
        when (m) {
            3 -> LibraryScreen(s, Modifier.fillMaxSize())
            2 -> s.activeWorkout?.let { WorkoutScreen(s, it, Modifier.fillMaxSize()) }
            1 -> MakerScreen(s, Modifier.fillMaxSize())
            else -> ExerciseTabs(s, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun ExerciseTabs(s: AppState, modifier: Modifier) {
    // Plain remember (not saved): entering by a main swipe always lands on the tab on that side.
    val pager = androidx.compose.runtime.remember { androidx.compose.foundation.pager.PagerState(entryPage(Tab.HABITS, 2) ?: exercisePage.intValue) { 3 } }
    SnapWhenStuck(pager)
    FaceTheSwipe(Tab.HABITS, pager, 2)
    androidx.compose.runtime.LaunchedEffect(pager.currentPage) { exercisePage.intValue = pager.currentPage }
    val scope = rememberCoroutineScope()
    Column(modifier) {
        PrimaryTabRow(pager.currentPage) {
            for ((i, r) in listOf(R.string.e_workouts, R.string.e_move, R.string.e_records).withIndex())
                Tab(pager.currentPage == i, { scope.launch { pager.animateScrollToPage(i) } }, text = { Text(stringResource(r)) })
        }
        HorizontalPager(pager, Modifier.fillMaxSize().keepSwipeInside(), flingBehavior = easySwipe(pager), verticalAlignment = Alignment.Top) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberTopScroll(Tab.HABITS)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (page) {
                    0 -> WorkoutsTab(s) // the main tab (owner, 1.26)
                    1 -> MoveTab(s)
                    else -> RecordsTab(s)
                }
            }
        }
    }
}

@Composable
fun ExCard(title: String, action: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            CardHeader(null, title, action = action)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
fun dayFmt(): DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", LocalConfiguration.current.locales[0])

/** Start an activity now (Other asks for a name first). */
fun startActivity(a: Activity, name: String = "", intensity: Int = 1) =
    App.store.update { startWorkout(it, a, System.currentTimeMillis(), name = name, intensity = intensity) }

// ---------------- Move ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MoveTab(s: AppState) {
    val ctx = LocalContext.current
    val now = rememberNow()
    val zone = ZoneId.systemDefault()
    var edit by remember { mutableStateOf<Workout?>(null) }
    var adding by remember { mutableStateOf(false) }
    var other by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Workout?>(null) }
    var editQuick by remember { mutableStateOf(false) }
    val kg = currentKg(s)
    ArrangedCards(s, "move", MOVE_CARDS) { card -> when (card) {
        "today" -> if (LocalHalf.current) {
            val steps = todaySteps(s, now, zone)
            val kcal = todayWorkouts(s.workouts, now, zone).sumOf { kcal(it, metKg(s), now) } + stepsKcal(steps, kg)
            HalfCard(Icons.AutoMirrored.Rounded.DirectionsRun, stringResource(R.string.today), "${todayMinutes(s.workouts, now, zone)} min", "~$kcal kcal", container = MaterialTheme.colorScheme.primaryContainer) {
                for (w in todayWorkouts(s.workouts, now, zone).take(3)) Text("${w.emoji.ifEmpty { activityEmoji(w.activity) }} ${workoutTitle(ctx, w)} · ${lengthText(w, now)}".calmIf(),
                    style = MaterialTheme.typography.bodySmall, maxLines = 1)
                if (s.settings.healthConnect) {
                    Text(stringResource(R.string.steps_of, steps, s.settings.stepGoal), style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator({ (steps.toFloat() / s.settings.stepGoal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = areaColour(Area.EXERCISE))
                } else CavyMoveView(cavyLook(s, now, zone).copy(headband = true), Move.WHEEL, Modifier.size(56.dp).align(Alignment.CenterHorizontally))
            }
        } else Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CavyMoveView(cavyLook(s, now, zone).copy(headband = true), Move.WHEEL, Modifier.size(96.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    val today = todayWorkouts(s.workouts, now, zone)
                    val steps = todaySteps(s, now, zone)
                    val kcal = today.sumOf { kcal(it, metKg(s), now) } + stepsKcal(steps, kg)
                    Text(stringResource(R.string.today), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.today_move, todayMinutes(s.workouts, now, zone), kcal), fontWeight = FontWeight.SemiBold)
                    if (s.settings.healthConnect) Column(Modifier.clickable { stepsOpen.value = true }) {
                        Text(stringResource(R.string.steps_of, steps, s.settings.stepGoal))
                        LinearProgressIndicator({ (steps.toFloat() / s.settings.stepGoal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 4.dp), color = areaColour(Area.EXERCISE))
                        if (steps >= s.settings.stepGoal) Text(cavyLine(R.string.steps_done, R.string.steps_done_plain, s.profile?.cavyName ?: "Bolota"))
                    }
                    Text(stringResource(R.string.kcal_estimate), style = MaterialTheme.typography.labelSmall)
                }
            }
            HealthMoreButton(s)
        }
        "quick" -> ExCard(stringResource(R.string.card_quick), { IconButton({ editQuick = true }) { Icon(Icons.Rounded.Edit, stringResource(R.string.edit), tint = MaterialTheme.colorScheme.onSurfaceVariant) } }) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (k in quickKeys(s)) FilledTonalButton({
                    if (k == Activity.OTHER.name) other = true else if (k == Activity.STAIRS.name) stairsOpen.value = true else App.store.update { startQuick(it, k, System.currentTimeMillis()) }
                }) { Text(quickLabel(ctx, s, k).calmIf()) }
            }
            OutlinedButton({ adding = true }, Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.log_activity)) }
        }
        "extip" -> ExCard(stringResource(R.string.card_extip)) {
            val t = exerciseTip(s, now, zone)
            val general = androidx.compose.ui.res.stringArrayResource(R.array.extips_general)
            Text(if (t == ExTip.WALK_AFTER_MEAL) general[pickTip(general.size)] else stringResource(exTipText(t)),
                style = if (LocalHalf.current) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge) // half card: normal size, not huge
        }
        "log" -> ActivityLogCard(s)
    }}
    ArrangeButton("move", MOVE_CARDS)
    if (edit?.activity == Activity.STAIRS) StairsDialog(s, edit) { edit = null }
    else if (adding || edit != null) LogEditDialog(edit) { adding = false; edit = null }
    if (other) OtherDialog({ other = false }) { name, i -> other = false; startActivity(Activity.OTHER, name, i) }
    if (editQuick) QuickEditDialog(s) { editQuick = false }
}

/** "🎾 Padel" for an own activity, "🚶 Walk" for a built-in one. */
fun quickLabel(ctx: android.content.Context, s: AppState, k: String): String {
    if (k.startsWith("c:")) return s.customActivities.firstOrNull { "c:${it.id}" == k }?.let { "${it.emoji} ${it.name}" } ?: k
    val a = Activity.valueOf(k)
    return "${activityEmoji(a)} ${activityName(ctx, a)}"
}

/** Show/hide and order Move's quick buttons, and add own activities. */
@Composable
private fun QuickEditDialog(s: AppState, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val items = remember { androidx.compose.runtime.mutableStateListOf(*quickButtons(s).toTypedArray()) }
    var adding by remember { mutableStateOf(false) }
    // New own activities join the list as they are added.
    for (c in s.customActivities) if (items.none { it.first == "c:${c.id}" }) items.add("c:${c.id}" to true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.card_quick)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for ((i, it) in items.withIndex()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(quickLabel(ctx, s, it.first).calmIf(), Modifier.weight(1f))
                    IconButton({ items.add(i - 1, items.removeAt(i)) }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, null) }
                    IconButton({ items.add(i + 1, items.removeAt(i)) }, enabled = i < items.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, null) }
                    if (it.first.startsWith("c:")) IconButton({
                        val id = it.first.removePrefix("c:").toLong()
                        items.removeAt(i); App.store.update { st -> st.copy(customActivities = st.customActivities.filter { c -> c.id != id }) }
                    }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Switch(it.second, { on -> items[i] = it.first to on })
                }
                TextButton({ adding = true }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.add_activity)) }
            }
        },
        confirmButton = { TextButton({ App.store.update { it.copy(settings = it.settings.copy(quick = saveArrange(items))) }; onDismiss() }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (adding) CustomActivityDialog { adding = false }
}

private val EMOJIS = listOf("🎾", "⚽", "🏀", "🏐", "🥊", "💃", "🧗", "⛷️", "🏄", "🛹", "🥾", "🏓", "🤸", "🧘", "🚣", "⭐")
private val MOVES_FOR_OWN = listOf(Move.JUMP, Move.WHEEL, Move.STRETCH, Move.CARRY, Move.PUSH, Move.SQUAT, Move.SWIM, Move.BIKE)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomActivityDialog(onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf(EMOJIS.first()) }
    var intensity by remember { mutableIntStateOf(1) }
    var move by remember { mutableStateOf(Move.JUMP) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_activity)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it.take(20) }, label = { Text(stringResource(R.string.activity_name)) }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (e in EMOJIS) FilterChip(emoji == e, { emoji = e }, { Text(e, fontSize = 20.sp) }) }
                IntensityChips(intensity) { intensity = it }
                if (!LocalSerious.current) Text(stringResource(R.string.cavy_move), Modifier.padding(top = 8.dp))
                if (!LocalSerious.current) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (m in MOVES_FOR_OWN) FilterChip(move == m, { move = m }, { CavyMoveView(cavyLook(App.store.state.value, System.currentTimeMillis(), ZoneId.systemDefault()), m, Modifier.size(40.dp)) })
                }
            }
        },
        confirmButton = {
            TextButton({
                App.store.update { it.copy(customActivities = it.customActivities + CustomActivity(System.currentTimeMillis(), name.trim(), emoji, intensity, move.name)) }
                onDismiss()
            }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

fun exTipText(t: ExTip) = when (t) {
    ExTip.LONG_FAST -> R.string.extip_long_fast; ExTip.FASTED_CARDIO -> R.string.extip_fasted_cardio
    ExTip.PROTEIN -> R.string.extip_protein; ExTip.HR_UP -> R.string.extip_hr_up; ExTip.REST_DAY -> R.string.extip_rest_day; ExTip.WALK_AFTER_MEAL -> R.string.extip_walk
}

/** Health Connect is on but steps/workouts weren't allowed yet (older versions only asked for weight). */
@Composable
fun HealthMoreButton(s: AppState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val missing by produceState(false, s.settings.healthConnect, tick) {
        value = s.settings.healthConnect && Health.available(ctx) &&
            !HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions().containsAll(Health.PERMS)
    }
    val ask = rememberLauncherForActivityResult(Health.permissionContract()) { tick++; scope.launch { runCatching { Health.importAll(ctx) } } }
    if (missing) TextButton({ ask.launch(Health.PERMS) }, Modifier.padding(start = 8.dp, bottom = 8.dp)) { Text(stringResource(R.string.hc_allow_more)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OtherDialog(onDismiss: () -> Unit, onOk: (String, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    var intensity by remember { mutableIntStateOf(1) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringArrayResource(R.array.activities)[Activity.OTHER.ordinal]) },
        text = {
            Column {
                OutlinedTextField(name, { name = it.take(30) }, label = { Text(stringResource(R.string.activity_name)) }, singleLine = true)
                IntensityChips(intensity) { intensity = it }
            }
        },
        confirmButton = { TextButton({ onOk(name.trim(), intensity) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.start)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IntensityChips(v: Int, set: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        for ((i, label) in stringArrayResource(R.array.intensities).withIndex()) OneChip(v == i, { set(i) }, { Text(label) })
    }
}

fun setText(set: SetLog, timed: Boolean = false) = (if (timed) secText(set.reps) else if (set.kg > 0) "${set.reps}×${fmtW(set.kg)}" else "${set.reps}×") + if (set.km > 0) " · " + fmtKm(set.km) else ""

/** "45 s", "20 min" or, from two minutes on, "20 min 5 s". */
fun secText(sec: Int) = if (sec < 120) "$sec s" else "${sec / 60} min" + if (sec % 60 > 0) " ${sec % 60} s" else ""

// ---------------- Workouts ----------------



/** Name a place and tick the equipment it has. */
@Composable
fun PlaceDialog(pl: Place, canDelete: Boolean, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(placeName(ctx, pl).takeIf { pl.id != 0L } ?: "") }
    var eq by remember { mutableStateOf(pl.equipment) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (pl.id == 0L) R.string.add_place else R.string.edit_place)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it.take(20) }, label = { Text(stringResource(R.string.place_name)) }, singleLine = true)
                Text(stringResource(R.string.equipment_here), Modifier.padding(top = 8.dp))
                GearPicker(eq) { eq = it + "body" }
                if (pl.id != 0L && canDelete) TextButton({
                    App.store.update { it.copy(places = it.places.filter { x -> x.id != pl.id }) }; onDismiss()
                }) { Text(stringResource(R.string.delete_place), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton({
                val keepBlank = pl.name.isBlank() && pl.id != 0L && name == placeName(ctx, pl)
                val saved = Place(if (pl.id == 0L) System.currentTimeMillis() else pl.id, if (keepBlank) "" else name.trim(), eq)
                App.store.update { st ->
                    st.copy(places = if (pl.id == 0L) st.places + saved else st.places.map { if (it.id == pl.id) saved else it },
                        settings = st.settings.copy(lastPlace = saved.id))
                }
                onDismiss()
            }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Make an own exercise: name, muscles, equipment, type, optional photo and steps. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnExerciseDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }
    var primary by remember { mutableStateOf<String?>(null) }
    var secondary by remember { mutableStateOf(setOf<String>()) }
    var gear by remember { mutableStateOf("body") }
    var kind by remember { mutableStateOf("compound") }
    var steps by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<android.net.Uri?>(null) }
    val pick = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { photo = it }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_exercise)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text(stringResource(R.string.place_name)) }, singleLine = true)
                Text(stringResource(R.string.main_muscle), Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (m in MUSCLES) OneChip(primary == m, { primary = m }, { Text(muscleName(ctx, m)) }) }
                Text(stringResource(R.string.other_muscles), Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (m in MUSCLES.filter { it != primary }) ManyChip(m in secondary, { secondary = if (m in secondary) secondary - m else secondary + m }, { Text(muscleName(ctx, m)) })
                }
                Text(stringResource(R.string.equipment_here), Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (g in GEAR) OneChip(gear == g, { gear = g }, { Text(gearName(ctx, g)) }) }
                Text(stringResource(R.string.ex_type), Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((i, k) in listOf("compound", "isolation", "timed").withIndex()) OneChip(kind == k, { kind = k }, { Text(stringArrayResource(R.array.ex_types)[i]) })
                }
                OutlinedTextField(steps, { steps = it.take(600) }, label = { Text(stringResource(R.string.own_steps)) }, minLines = 3, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                TextButton({ pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Text(stringResource(if (photo == null) R.string.add_photo else R.string.photo_added))
                }
            }
        },
        confirmButton = {
            TextButton({
                val id = "own_${System.currentTimeMillis()}"
                val file = photo?.let { uri -> runCatching { saveOwnPhoto(ctx, uri, id) }.getOrNull() }
                App.store.update { it.copy(ownExercises = it.ownExercises + OwnEx(id, name.trim(), primary!!, secondary.toList(), gear, kind, file, steps.trim())) }
                onDismiss()
            }, enabled = name.isNotBlank() && primary != null) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Pick an exercise from [options], with a search box. */
// ---------------- Records ----------------

@Composable
internal fun RecordsTab(s: AppState) {
    val ctx = LocalContext.current
    val now = rememberNow()
    val zone = ZoneId.systemDefault()
    val fmt = dayFmt()
    var chart by remember { mutableStateOf<String?>(null) }
    ArrangedCards(s, "records", RECORD_CARDS) { card -> val half = LocalHalf.current; when (card) {
        "weekly" -> if (half) {
            val ws = weeklySets(s.workouts, ExDb.all(ctx).associateBy { it.id }, now, zone)
            val shown = MUSCLES.filter { it != "neck" }
            HalfCard(Icons.Rounded.BarChart, stringResource(R.string.card_weekly), null, stringResource(R.string.wk_on_target, shown.count { (ws[it] ?: 0.0) >= WEEKLY_TARGET }, shown.size)) {
                for (m in shown.sortedByDescending { ws[it] ?: 0.0 }.take(4)) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(muscleName(ctx, m), Modifier.width(64.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    LinearProgressIndicator({ ((ws[m] ?: 0.0) / WEEKLY_TARGET).toFloat().coerceIn(0f, 1f) }, Modifier.weight(1f), color = areaColour(Area.EXERCISE))
                }
            }
        } else ExCard(stringResource(R.string.card_weekly)) {
            val ws = weeklySets(s.workouts, ExDb.all(ctx).associateBy { it.id }, now, zone)
            Text(stringResource(R.string.weekly_note, WEEKLY_TARGET), style = MaterialTheme.typography.bodySmall)
            for (m in MUSCLES.filter { it != "neck" }.sortedByDescending { ws[it] ?: 0.0 }) {
                val v = ws[m] ?: 0.0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(muscleName(ctx, m), Modifier.width(110.dp), style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator({ (v / WEEKLY_TARGET).toFloat().coerceIn(0f, 1f) }, Modifier.weight(1f),
                        color = areaColour(Area.EXERCISE))
                    Text(" ${"%.0f".format(v)}", Modifier.width(32.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        "prs" -> if (half) {
            val recs = records(s.workouts)
            var all by remember { mutableStateOf(false) }
            HalfCard(Icons.Rounded.EmojiEvents, stringResource(R.string.card_prs), if (recs.isEmpty()) null else "${recs.size}", if (recs.isEmpty()) stringResource(R.string.prs_empty) else null,
                onClick = if (recs.isEmpty()) null else ({ all = true })) {
                for (r in recs.take(3)) ExDb.byId(ctx, r.exId)?.let { e ->
                    Text("${ExDb.name(ctx, e)} · ${setText(r.set)}", style = MaterialTheme.typography.bodySmall, maxLines = 2)
                }
                if (recs.size > 3) Text("+${recs.size - 3}", style = MaterialTheme.typography.labelMedium, color = LocalAccentText.current)
            }
            if (all) AlertDialog({ all = false }, { TextButton({ all = false }) { Text(stringResource(R.string.close)) } },
                title = { Text("🏆 " + stringResource(R.string.prs_all)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        for (r in recs) {
                            val e = ExDb.byId(ctx, r.exId) ?: continue
                            Row(Modifier.fillMaxWidth().clickable { all = false; chart = r.exId }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(ExDb.name(ctx, e), Modifier.weight(1f))
                                Text("${setText(r.set)} · ${fmt.format(Instant.ofEpochMilli(r.at).atZone(zone))}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                })
        } else ExCard(stringResource(R.string.card_prs)) {
            val recs = records(s.workouts)
            if (recs.isEmpty()) EmptyState(stringResource(R.string.prs_empty))
            for (r in recs) {
                val e = ExDb.byId(ctx, r.exId) ?: continue
                Row(Modifier.fillMaxWidth().clickable { chart = r.exId }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!LocalSerious.current) Text("🏆", fontSize = 20.sp)
                    Spacer(Modifier.width(8.dp))
                    Text(ExDb.name(ctx, e), Modifier.weight(1f))
                    Text("${setText(r.set)} · ${fmt.format(Instant.ofEpochMilli(r.at).atZone(zone))}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        "cardio" -> if (half) {
            val best = cardioBests(s.workouts)
            val cardio = s.workouts.filter { it.end != null && it.activity != Activity.WEIGHTS }
            val week = cardio.filter { it.start > now - 7 * 86_400_000L }
            val last = cardio.maxByOrNull { it.start }
            HalfCard(Icons.Rounded.Timer, stringResource(R.string.card_cardio), if (week.isEmpty()) null else stringResource(R.string.cardio_week, week.size, week.sumOf { durationMin(it, now) }),
                listOfNotNull(if (best.isEmpty()) stringResource(R.string.cardio_empty) else null,
                    last?.let { stringResource(R.string.cardio_last, "${activityName(ctx, it)} · ${durationMin(it, now)} min · ${fmt.format(Instant.ofEpochMilli(it.start).atZone(zone))}") })
                    .joinToString("\n").ifBlank { null }) {
                for ((a, w) in best.entries.take(3)) Text("${activityEmoji(a)} ${durationMin(w, now)} min".calmIf(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        } else ExCard(stringResource(R.string.card_cardio)) {
            val best = cardioBests(s.workouts)
            if (best.isEmpty()) EmptyState(stringResource(R.string.cardio_empty))
            for ((a, w) in best) Text("${activityEmoji(a)} ${activityName(ctx, a)}: ${durationMin(w, now)} min · ${fmt.format(Instant.ofEpochMilli(w.start).atZone(zone))}".calmIf())
        }
        "stepsChart" -> ExCard(stringResource(R.string.card_steps_chart)) {
            if (!s.settings.healthConnect) Text(stringResource(R.string.steps_need_hc))
            else Column(Modifier.clickable { stepsOpen.value = true }) { StepsChart(s, now, zone) }
        }
        "recovery" -> if (half) {
            val rec = recovery(s.workouts, ExDb.all(ctx).associateBy { it.id }, now)
            val tired = rec.filter { it.value.hoursLeft > 0 }.keys
            HalfCard(Icons.Rounded.Healing, stringResource(R.string.card_recovery), null, if (tired.isEmpty()) stringResource(R.string.all_ready) else stringResource(R.string.wk_recovering, tired.size)) {
                MiniBody(tired, Modifier.fillMaxWidth().height(90.dp), Color(0xFFF2A03A))
                for ((m, r) in rec.filter { it.value.hoursLeft > 0 }.entries.sortedBy { it.value.hoursLeft }.take(3))
                    Text(stringResource(R.string.ready_in, muscleName(ctx, m), r.hoursLeft), style = MaterialTheme.typography.bodySmall)
            }
        } else ExCard(stringResource(R.string.card_recovery)) {
            val rec = recovery(s.workouts, ExDb.all(ctx).associateBy { it.id }, now)
            RecoveryMap(rec)
            val tired = rec.filter { it.value.hoursLeft > 0 }.entries.sortedBy { it.value.hoursLeft }
            if (tired.isEmpty()) Text(stringResource(R.string.all_ready))
            for ((m, r) in tired) Text(stringResource(R.string.ready_in, muscleName(ctx, m), r.hoursLeft), style = MaterialTheme.typography.bodySmall)
        }
    }}
    ArrangeButton("records", RECORD_CARDS)
    chart?.let { id -> RecordChart(s, id) { chart = null } }
}

/** Opens the steps history page (StepsDialog) from anywhere steps are shown. */
val stepsOpen = mutableStateOf(false)

/** Steps history: the last 60 days as a chart, then every day (newest 7 + See all). */
@Composable
fun StepsDialog(s: AppState, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    androidx.compose.ui.window.Dialog(onDismiss, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text("👣 " + stringResource(R.string.card_steps_chart), style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!s.settings.healthConnect || s.stepCounts.isEmpty()) Text(stringResource(R.string.steps_need_hc))
                    else {
                        StepsChart(s, now, zone, 60)
                        val goal = s.settings.stepGoal
                        val fmt = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
                        SevenAndAll(s.stepCounts.entries.sortedByDescending { it.key }, stringResource(R.string.card_steps_chart), { fmt.format(java.time.LocalDate.parse(it.key)) }) { (d, n) ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(fmt.format(java.time.LocalDate.parse(d)), Modifier.weight(1f))
                                Text("$n", fontWeight = FontWeight.SemiBold, color = stepsColor(n, goal))
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun StepsChart(s: AppState, now: Long, zone: ZoneId, max: Int = 14) {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val days = chartDays(s.stepCounts.filterValues { it > 0 }.keys.minOfOrNull { java.time.LocalDate.parse(it) }, today, max)
    val counts = days.map { s.stepCounts[it.toString()] ?: 0 }
    val goal = s.settings.stepGoal
    val top = maxOf(goal, counts.max()).toFloat() * 1.1f
    val dFmt = java.time.format.DateTimeFormatter.ofPattern("d MMM", androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
    LineGraph(counts.map { it.toFloat() }, Modifier.fillMaxWidth().height(140.dp), colour = areaColour(Area.EXERCISE), dot = { stepsColor(it.toInt(), goal) }, ref = goal.toFloat(), low = 0f, high = top,
        yTicks = listOf(0f, goal.toFloat()), yLabel = { if (it >= 1000) "${(it / 1000).toInt()}k" else "0" },
        xLabels = listOf(0 to dFmt.format(days.first()), days.lastIndex to dFmt.format(days.last())).distinctBy { it.first }, pointLabel = { i, v -> "${dFmt.format(days[i])}: ${v.toInt()}" })
    Text(stringResource(R.string.steps_avg, counts.average().toInt(), goal), style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.steps_legend), style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun RecordChart(s: AppState, exId: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val pts = history(s.workouts, exId)
    val e = ExDb.byId(ctx, exId)
    val weighted = pts.any { it.second.kg > 0 }
    val vals = pts.map { if (weighted) it.second.kg.toFloat() else it.second.reps.toFloat() }
    val color = areaColour(Area.EXERCISE)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(e?.let { ExDb.name(ctx, it) } ?: exId) },
        text = {
            Column {
                Text(stringResource(if (weighted) R.string.best_kg_each else R.string.best_reps_each))
                if (vals.size >= 2) Canvas(Modifier.fillMaxWidth().height(140.dp).padding(vertical = 8.dp)) {
                    val lo = vals.min(); val hi = vals.max().coerceAtLeast(lo + 1)
                    val pos = vals.mapIndexed { i, v -> Offset(size.width * i / (vals.size - 1), size.height * (1 - (v - lo) / (hi - lo))) }
                    for (i in 1 until pos.size) drawLine(color, pos[i - 1], pos[i], 5f)
                    for (o in pos) drawCircle(color, 8f, o)
                }
                val fmt = dayFmt()
                for ((at, set) in pts.reversed().take(8)) Text("${fmt.format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))}: ${setText(set)}", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}

// ---------------- Recovery map ----------------

/** Red under a quarter of the goal, then orange, yellow, light green, and green once reached. */
fun stepsColor(steps: Int, goal: Int): Color {
    val f = steps.toFloat() / goal
    return Color(when { f >= 1f -> 0xFF3E9B4F; f >= 0.75f -> 0xFF9BCB6B; f >= 0.5f -> 0xFFF2C94C; f >= 0.25f -> 0xFFF2A03A; else -> 0xFFE8505B })
}

@Composable
private fun RecoveryMap(rec: Map<String, Rec>) {
    val ctx = LocalContext.current
    var picked by remember { mutableStateOf<String?>(null) }
    BodyMap({ m -> val r = rec[m]?.ready ?: 1f; Color(if (r >= 1f) 0xFF6BA368 else if (r >= 0.5f) 0xFFF2A03A else 0xFFE8505B).copy(alpha = 0.85f) }, picked) { picked = it }
    picked?.let { m ->
        val left = rec[m]?.hoursLeft ?: 0
        Text(if (left > 0) stringResource(R.string.ready_in, muscleName(ctx, m), left) else stringResource(R.string.muscle_ready, muscleName(ctx, m)),
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}
