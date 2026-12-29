package com.cavylife

import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle

// ---------------- Workouts tab (1.19): today first, the week, stats, tiles; each stat opens its own page ----------------

val WORKOUT_CARDS = listOf("today", "week", "last", "weekly", "recovery", "partners", "mainpartner", "tiles")
val WORKOUT_HALVES = setOf("weekly", "recovery")

/** Which full page is open over the Workouts tab: recovery, weekly, routines, own. */
val workoutsPage = mutableStateOf<String?>(null)

/** The week plan shown now: this week's, or next week's when made ahead. */
private fun shownWeek(s: AppState) = s.week?.takeIf { w -> LocalDate.now().toEpochDay() - w.start in -7..6 }

private fun currentGear(s: AppState) = (s.places.firstOrNull { it.id == s.settings.lastPlace } ?: s.places.firstOrNull())?.equipment ?: setOf("body")

/** The maker, ready to make one workout for [muscles] (they are picked on its focus page). */
fun openMakerFor(muscles: Set<String>) {
    App.store.update { s ->
        val st = s.settings
        s.copy(makerDraft = draftJson(Draft(single = true, minutes = st.defMinutes, supersets = st.defSupersets, warmup = st.defWarmup, cooldown = st.defCooldown,
            focus = Focus.CUSTOM, custom = muscles)))
    }
    workoutsPage.value = null
    makerOpen.value = true
}

private fun readyColor(r: Float) = Color(if (r >= 1f) 0xFF6BA368 else if (r >= 0.5f) 0xFFF2A03A else 0xFFE8505B)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutsTab(s: AppState) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val scope = rememberCoroutineScope()
    val names = stringArrayResource(R.array.focuses)
    val now = rememberNow()
    val week = shownWeek(s)
    val today = LocalDate.now(zone)
    var askToday by remember { mutableStateOf<WeekItem?>(null) }
    var together by remember { mutableStateOf(false) }
    if (together) TrainTogetherDialog(s, s.week?.let { wk ->
        val zone = java.time.ZoneId.systemDefault()
        wk.items.firstOrNull { weekDate(wk, it.day) == java.time.LocalDate.now(zone) && it.day !in weekDone(wk, s.workouts, zone) }?.let { item -> { askToday = item } }
    }) { together = false }
    var busy by remember { mutableStateOf(false) }
    ArrangedCards(s, "workouts", WORKOUT_CARDS, halves = WORKOUT_HALVES) { card -> val half = LocalHalf.current; when (card) {
        "today" -> if (half) {
            val done = week?.let { weekDone(it, s.workouts, zone) }.orEmpty()
            val item = week?.items?.firstOrNull { weekDate(week, it.day) == today }
            val todo = item != null && item.day !in done
            HalfCard(Icons.Rounded.FitnessCenter, stringResource(R.string.today), when {
                todo -> names[Focus.valueOf(item!!.focus).ordinal]
                item != null -> stringResource(R.string.wk_today_done)
                week != null -> stringResource(R.string.wk_rest_day)
                else -> stringResource(R.string.wk_no_plan)
            }, when {
                todo -> stringResource(R.string.mk_summary, item!!.steps.count { it.kind == "main" }, estimateMin(item.steps))
                week == null -> plainText(R.string.wk_no_plan_note, R.string.wk_no_plan_note_plain)
                else -> week.items.firstOrNull { it.day !in done && weekDate(week, it.day).isAfter(today) }
                    ?.let { n -> stringResource(R.string.wk_next, dayName(n.day, TextStyle.FULL), names[Focus.valueOf(n.focus).ordinal]) }
            },
                container = MaterialTheme.colorScheme.primaryContainer) {
                if (todo) for (st in item!!.steps.filter { it.kind == "main" }.take(3)) ExDb.byId(ctx, st.exId)?.let {
                    Text("• " + ExDb.name(ctx, it), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                if (todo) Button({ askToday = item }, Modifier.fillMaxWidth(), enabled = !busy) { Icon(Icons.Rounded.PlayArrow, null); Text(" " + stringResource(R.string.start_now), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                else OutlinedButton({ openMaker(single = s.settings.trainDays.size < 2 || s.week != null) }, Modifier.fillMaxWidth()) {
                    Text(stringResource(if (s.week == null) R.string.plan_week else R.string.one_workout), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        } else Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val done = week?.let { weekDone(it, s.workouts, zone) }.orEmpty()
                val item = week?.items?.firstOrNull { weekDate(week, it.day) == today }
                val next = week?.items?.firstOrNull { it.day !in done && !weekDate(week, it.day).isBefore(today) && it != item }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        when {
                            item != null && item.day !in done -> {
                                Text(stringResource(R.string.today).uppercase() + " · " + names[Focus.valueOf(item.focus).ordinal], style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.mk_summary, item.steps.count { it.kind == "main" }, estimateMin(item.steps)))
                            }
                            item != null -> Text(stringResource(R.string.wk_today_done), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            week != null -> Text(stringResource(R.string.wk_rest_day), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            else -> {
                                Text(stringResource(R.string.wk_no_plan), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(plainText(R.string.wk_no_plan_note, R.string.wk_no_plan_note_plain))
                            }
                        }
                        if ((item == null || item.day in done) && next != null) Text(stringResource(R.string.wk_next, dayName(next.day, TextStyle.FULL), names[Focus.valueOf(next.focus).ordinal]),
                            Modifier.clickable { openMaker(false, next.day) }.padding(vertical = 4.dp), color = LocalAccentText.current)
                    }
                    if (item != null && item.day !in done) MiniBody(item.steps.filter { it.kind == "main" }.mapNotNull { ExDb.byId(ctx, it.exId)?.primary?.firstOrNull() }.toSet(), Modifier.size(80.dp))
                    else CavyMoveView(cavyLook(s, now, zone).copy(headband = true), Move.PUSH, Modifier.size(80.dp))
                }
                if (item != null && item.day !in done) Button({ askToday = item }, Modifier.fillMaxWidth().height(52.dp), enabled = !busy) {
                    Icon(Icons.Rounded.PlayArrow, null); Text(" " + stringResource(R.string.start_now), fontSize = 18.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val days = s.settings.trainDays.size
                    OutlinedButton({ openMaker(single = false) }, Modifier.weight(1f)) { Text(stringResource(if (s.week == null) R.string.plan_week else R.string.replan_week), textAlign = TextAlign.Center) }
                    OutlinedButton({ openMaker(single = true) }, Modifier.weight(1f)) { Text(stringResource(if (days >= 2) R.string.one_workout else R.string.generate), textAlign = TextAlign.Center) }
                }
                TextButton({ startActivity(Activity.WEIGHTS) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.empty_workout)) }
                if (s.has(Module.COUPLES)) FilledTonalButton({ together = true }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Groups, null); Text(" " + stringResource(R.string.train_together))
                }
            }
        }
        "week" -> if (week != null) ExCard(stringResource(if (week.start > today.toEpochDay()) R.string.next_week else R.string.this_week)) {
            var open by remember { mutableStateOf(false) }
            val done = weekDone(week, s.workouts, zone)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (d in 1..7) {
                    val date = LocalDate.ofEpochDay(week.start).plusDays(d - 1L)
                    val it = week.items.firstOrNull { i -> i.day == d }
                    val isToday = date == today
                    val bg = when { d in done -> Color(0xFF6BA368); it != null -> MaterialTheme.colorScheme.primary.copy(alpha = if (date.isBefore(today)) 0.35f else 1f); else -> Color.Transparent }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(enabled = it != null) { openMaker(false, d) }) {
                        Text(dayName(d, TextStyle.NARROW), style = MaterialTheme.typography.labelMedium, fontWeight = if (isToday) FontWeight.Bold else null)
                        Box(Modifier.padding(top = 4.dp).size(36.dp).clip(CircleShape).background(bg)
                            .border(if (isToday) BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), CircleShape),
                            contentAlignment = Alignment.Center) {
                            Text(when { d in done -> "✓"; it != null -> names[Focus.valueOf(it.focus).ordinal].take(1); else -> "·" },
                                color = if (it != null || d in done) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            TextButton({ open = !open }) { Text(stringResource(if (open) R.string.wk_hide_week else R.string.wk_see_week)) }
            if (open) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { WeekList(s, week) { day -> openMaker(false, day) } }
        }
        "last" -> s.workouts.filter { it.end != null && it.activity == Activity.WEIGHTS && it.steps.isNotEmpty() }.maxByOrNull { it.start }?.let { w ->
            var page by remember { mutableStateOf(false) }
            if (page) WorkoutPage(s, w) { page = false }
            if (half) {
                val title = w.focus?.let { f -> runCatching { names[Focus.valueOf(f).ordinal] }.getOrNull() } ?: w.name.ifBlank { activityName(ctx, w.activity) }
                val sets = w.steps.sumOf { st -> st.sets.count { it.done && !it.warm } }
                HalfCard(Icons.Rounded.FitnessCenter, stringResource(R.string.card_last), title,
                    "${dayFmt().format(Instant.ofEpochMilli(w.start).atZone(zone))} · ${fmtClock(w.start, zone)}" +
                        (w.place?.let { id -> s.places.firstOrNull { it.id == id } }?.let { "\n" + placeName(ctx, it) } ?: ""), onClick = { page = true }) {
                    Text(stringResource(R.string.wk_last_line, sets, durationMin(w, 0)), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    if (!LocalSerious.current) SetSlices(w, 48.dp)
                    for (st in w.steps.filter { it.kind == "main" }.take(3)) ExDb.byId(ctx, st.exId)?.let {
                        Text("• " + ExDb.name(ctx, it), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
                return@let
            }
            Card(Modifier.fillMaxWidth().clickable { page = true }) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (LocalSerious.current) Text("🏋️", fontSize = 28.sp) else SetSlices(w, 44.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(stringResource(R.string.card_last), style = MaterialTheme.typography.titleSmall)
                        val title = w.focus?.let { f -> runCatching { names[Focus.valueOf(f).ordinal] }.getOrNull() } ?: w.name.ifBlank { activityName(ctx, w.activity) }
                        val sets = w.steps.sumOf { st -> st.sets.count { it.done && !it.warm } }
                        Text("$title · ${dayFmt().format(Instant.ofEpochMilli(w.start).atZone(zone))} · " +
                            stringResource(R.string.wk_last_line, sets, durationMin(w, 0)), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        "weekly" -> {
            val db = remember(s.workouts) { ExDb.all(ctx).associateBy { it.id } }
            val target = weeklyTarget(s.profile?.experience ?: Experience.SOME)
            val ws = weeklySets(s.workouts, db, now, zone)
            val shown = MUSCLES.filter { it != "neck" }
            HalfCard(Icons.Rounded.BarChart, stringResource(R.string.card_weekly).calmIf(), null,
                stringResource(R.string.wk_on_target, shown.count { (ws[it] ?: 0.0) >= target }, shown.size), onClick = { workoutsPage.value = "weekly" }) {
                if (!LocalSerious.current) MuscleRadar(radarValues(ws, target), 96.dp, Modifier.align(Alignment.CenterHorizontally))
                for (m in shown.sortedByDescending { ws[it] ?: 0.0 }.take(4)) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(muscleName(ctx, m), Modifier.width(84.dp).padding(end = 4.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) // "Quadríceps" fits
                    LinearProgressIndicator({ ((ws[m] ?: 0.0) / target).toFloat().coerceIn(0f, 1f) }, Modifier.weight(1f))
                }
            }
        }
        "recovery" -> {
            val db = remember(s.workouts) { ExDb.all(ctx).associateBy { it.id } }
            val rec = recovery(s.workouts, db, now)
            val tired = rec.filter { it.value.ready < 1f }.keys
            HalfCard(Icons.Rounded.Healing, stringResource(R.string.card_recovery), null,
                if (tired.isEmpty()) stringResource(R.string.all_ready) else stringResource(R.string.wk_recovering, tired.size), onClick = { workoutsPage.value = "recovery" }) {
                MiniBody(tired, Modifier.fillMaxWidth().height(110.dp), Color(0xFFF2A03A))
            }
        }
        "partners" -> if (s.has(Module.COUPLES)) PartnerTrainingCard(s)
        "mainpartner" -> if (s.has(Module.COUPLES)) MainPartnerCard(s)
        "tiles" -> if (half) Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxSize().padding(vertical = 6.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                for ((icon, label, go) in listOf(
                    Triple(Icons.AutoMirrored.Rounded.MenuBook, stringResource(R.string.library).replace("📚", "").trim()) { libraryOpen.value = true },
                    Triple(Icons.AutoMirrored.Rounded.Assignment, stringResource(R.string.card_routines) + " (${s.routines.size})") { workoutsPage.value = "routines" },
                    Triple(Icons.Rounded.Edit, stringResource(R.string.card_own) + " (${s.ownExercises.size})") { workoutsPage.value = "own" },
                )) Row(Modifier.fillMaxWidth().clickable(onClick = go).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon); Text(label, Modifier.padding(start = 10.dp), style = MaterialTheme.typography.labelMedium, maxLines = 2) // two lines: long PT names were cut
                }
            }
        } else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            @Composable fun RowScope.tile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) = Card(Modifier.weight(1f).aspectRatio(1f).clickable(onClick = onClick)) {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    IconBadge(icon, Modifier.padding(bottom = 6.dp), size = 44.dp)
                    Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 2)
                }
            }
            tile(Icons.AutoMirrored.Rounded.MenuBook, stringResource(R.string.library).replace("📚", "").trim()) { libraryOpen.value = true }
            tile(Icons.AutoMirrored.Rounded.Assignment, stringResource(R.string.card_routines) + " (${s.routines.size})") { workoutsPage.value = "routines" }
            tile(Icons.Rounded.Edit, stringResource(R.string.card_own) + " (${s.ownExercises.size})") { workoutsPage.value = "own" }
        }
    }}
    ArrangeButton("workouts", WORKOUT_CARDS)
    askToday?.let { it ->
        TodayDialog({ askToday = null }) { feel, avoid ->
            askToday = null
            busy = true
            scope.launch {
                val steps = adjustForToday(it.steps, feel, avoid, ExDb.all(ctx), currentGear(s), s.settings.hidden)
                ExDb.prefetch(ctx, steps.map { st -> st.exId }) { _, _ -> }
                busy = false
                App.store.update { st -> startWorkout(st, Activity.WEIGHTS, System.currentTimeMillis(), steps, focus = it.focus, planDay = it.day, partner = takePartner()) }
            }
        }
    }
    when (workoutsPage.value) {
        "recovery" -> FullPage("💤 " + stringResource(R.string.card_recovery)) { RecoveryPage(s) }
        "weekly" -> FullPage(stringResource(R.string.card_weekly)) { WeeklySetsPage(s) }
        "routines" -> FullPage("📋 " + stringResource(R.string.card_routines)) { RoutinesPage(s) }
        "own" -> FullPage("✏️ " + stringResource(R.string.card_own)) { OwnPage(s) }
        "partners" -> FullPage(stringResource(R.string.cp_training_title)) { PartnerTrainingPage(s) }
        "mainpartner" -> FullPage(stringResource(R.string.cp_main_title)) { MainPartnerPage(s) }
    }
}

/** A full-screen page with a back arrow over the Workouts tab. */
@Composable
fun FullPage(title: String, onClose: () -> Unit = { workoutsPage.value = null }, action: @Composable () -> Unit = {}, bottom: @Composable () -> Unit = {},
             secure: Boolean = false, tint: androidx.compose.ui.graphics.Color? = null, content: @Composable ColumnScope.() -> Unit) { // secure: no screenshots, blank in the app switcher
    val close = onClose
    androidx.compose.ui.window.Dialog(close, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false,
        securePolicy = if (secure) androidx.compose.ui.window.SecureFlagPolicy.SecureOn else androidx.compose.ui.window.SecureFlagPolicy.Inherit)) {
        // The page shrinks for the keyboard, so the bottom bar stays in sight above it.
        val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        @Suppress("DEPRECATION") LaunchedEffect(window) { window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }
        Surface(Modifier.fillMaxSize(), color = tint ?: MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
            Column {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(close) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        action()
                    }
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        content()
                        Spacer(Modifier.height(24.dp))
                    }
                }
                bottom()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecoveryPage(s: AppState) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val now = rememberNow()
    val db = remember { ExDb.all(ctx).associateBy { it.id } }
    val rec = recovery(s.workouts, db, now)
    var picked by remember { mutableStateOf<String?>(null) }
    Text(stringResource(R.string.wk_rec_note), style = MaterialTheme.typography.bodyMedium)
    BodyMap({ m -> readyColor(rec[m]?.ready ?: 1f).copy(alpha = 0.85f) }, picked) { picked = it }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((c, r) in listOf(1f to R.string.wk_rested, 0.6f to R.string.wk_recovering_short, 0f to R.string.wk_just_trained)) Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(readyColor(c)))
            Text(" " + stringResource(r), style = MaterialTheme.typography.labelMedium)
        }
    }
    picked?.let { m ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(muscleName(ctx, m), style = MaterialTheme.typography.titleMedium)
                val left = rec[m]?.hoursLeft ?: 0
                Text(if (left > 0) stringResource(R.string.ready_in, muscleName(ctx, m), left) else stringResource(R.string.muscle_ready, muscleName(ctx, m)), color = readyColor(rec[m]?.ready ?: 1f))
                val last = lastSession(s.workouts, db, m)
                if (last == null) Text(stringResource(R.string.wk_never))
                else {
                    Text(stringResource(R.string.wk_last_trained, dayFmt().format(Instant.ofEpochMilli(last.first.start).atZone(zone))), fontWeight = FontWeight.SemiBold)
                    for (st in last.second) Text("• " + (db[st.exId]?.let { ExDb.name(ctx, it) } ?: st.exId) + " · " + stringResource(R.string.wk_sets, st.sets.count { it.done && !it.warm }), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    Text(stringResource(R.string.wk_ready_now), style = MaterialTheme.typography.titleMedium)
    var sel by remember { mutableStateOf(setOf<String>()) }
    val ready = MUSCLES.filter { it != "neck" && (rec[it]?.ready ?: 1f) >= 1f }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (m in ready) ManyChip(m in sel, { sel = if (m in sel) sel - m else sel + m }, { Text(muscleName(ctx, m)) }) }
    Button({ openMakerFor(sel) }, Modifier.fillMaxWidth(), enabled = sel.isNotEmpty()) { Text(stringResource(R.string.wk_make_for_these)) }
    Text(stringResource(R.string.wk_last7), style = MaterialTheme.typography.titleMedium)
    val fmt = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", LocalConfiguration.current.locales[0])
    for ((d, ms) in trainedByDay(s.workouts, db, now, zone)) Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        MiniBody(ms, Modifier.size(40.dp))
        Column(Modifier.padding(start = 10.dp)) {
            Text(if (d == LocalDate.now(zone)) stringResource(R.string.today) else fmt.format(d), fontWeight = FontWeight.SemiBold)
            Text(if (ms.isEmpty()) stringResource(R.string.wk_rest) else ms.joinToString(", ") { muscleName(ctx, it) }, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeeklySetsPage(s: AppState) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val now = rememberNow()
    val all = remember { ExDb.all(ctx) }
    val db = remember { all.associateBy { it.id } }
    val target = weeklyTarget(s.profile?.experience ?: Experience.SOME)
    val ws = weeklySets(s.workouts, db, now, zone)
    val hist = weeklySetsHistory(s.workouts, db, now, zone)
    val muscles = MUSCLES.filter { it != "neck" }.sortedByDescending { ws[it] ?: 0.0 } // most done first
    Text(stringResource(R.string.wk_sets_note, target), style = MaterialTheme.typography.bodyMedium)
    // The web: dashed ring = the weekly target, the filled shape = this week.
    if (!LocalSerious.current) MuscleRadar(radarValues(ws, target), 260.dp, Modifier.fillMaxWidth().wrapContentWidth(), labels = stringArrayResource(R.array.radar_groups).toList())
    // This week, per muscle; tap one for its weeks and exercises.
    var open by remember { mutableStateOf<String?>(null) }
    for (m in muscles) {
        val v = ws[m] ?: 0.0
        Row(Modifier.fillMaxWidth().clickable { open = if (open == m) null else m }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(muscleName(ctx, m), Modifier.width(110.dp), style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator({ (v / target).toFloat().coerceIn(0f, 1f) }, Modifier.weight(1f), color = if (v >= target) Color(0xFF6BA368) else MaterialTheme.colorScheme.primary)
            Text(" ${"%.0f".format(v)}/$target", Modifier.width(52.dp), style = MaterialTheme.typography.bodySmall)
        }
        if (open == m) Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val fmt = dayFmt()
                val weeks = hist.takeLast(8)
                if (weeks.size >= 2) LineGraph(weeks.map { (it.second[m] ?: 0.0).toFloat() }, Modifier.fillMaxWidth().height(110.dp), colour = areaColour(Area.EXERCISE), ref = target.toFloat(), low = 0f,
                    xLabels = listOf(0 to fmt.format(weeks.first().first), weeks.lastIndex to fmt.format(weeks.last().first)).distinctBy { it.first },
                    pointLabel = { i, y -> "${fmt.format(weeks[i].first)}: ${y.toInt()}" })
                for ((w, sets) in weeks.reversed()) Text("${fmt.format(w)}: ${"%.0f".format(sets[m] ?: 0.0)}", style = MaterialTheme.typography.bodySmall)
                val used = s.workouts.filter { it.end != null && it.start >= LocalDate.now(zone).minusWeeks(4).atStartOfDay(zone).toInstant().toEpochMilli() }
                    .flatMap { it.steps }.filter { st -> st.sets.any { it.done } && db[st.exId]?.primary?.contains(m) == true }.map { it.exId }.distinct()
                if (used.isNotEmpty()) Text(stringResource(R.string.wk_used, used.mapNotNull { db[it]?.let { e -> ExDb.name(ctx, e) } }.joinToString(", ")), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    // Total sets each week, from the first week.
    if (hist.size >= 2) {
        Text(stringResource(R.string.wk_trend), style = MaterialTheme.typography.titleMedium)
        val fmt = dayFmt()
        LineGraph(hist.map { it.second.values.sum().toFloat() }, Modifier.fillMaxWidth().height(140.dp), colour = areaColour(Area.EXERCISE), low = 0f,
            xLabels = listOf(0 to fmt.format(hist.first().first), hist.lastIndex to fmt.format(hist.last().first)).distinctBy { it.first },
            pointLabel = { i, y -> "${fmt.format(hist[i].first)}: ${y.toInt()}" })
    }
    // What to add: muscles under target, with exercises you can do here.
    val usableHere = remember(s.places, s.settings.lastPlace) { usable(all, currentGear(s), s.settings.hidden) }
    val under = muscles.filter { (ws[it] ?: 0.0) < target }.sortedBy { ws[it] ?: 0.0 }.take(4)
    if (under.isNotEmpty()) {
        Text(stringResource(R.string.wk_add), style = MaterialTheme.typography.titleMedium)
        for (m in under) {
            val ex = suggestFor(usableHere, m, s.settings.favs)
            Text("• " + muscleName(ctx, m) + " (${"%.0f".format(ws[m] ?: 0.0)}/$target)" + if (ex.isNotEmpty()) ": " + ex.joinToString(", ") { ExDb.name(ctx, it) } else "", style = MaterialTheme.typography.bodyMedium)
        }
    }
    // For your goal and weight target.
    val p = s.profile
    if (p != null) {
        val goal = goalMuscles(p.mainGoal, p.targetKg, s.weights.maxByOrNull { it.at }?.kg, ws, target)
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.wk_for_goal), style = MaterialTheme.typography.titleMedium)
                Text(stringArrayResource(R.array.wk_goal_why)[p.mainGoal.ordinal], style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (m in goal) AssistChip({}, { Text(muscleName(ctx, m)) }) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({
                        val st = s.settings
                        val req = GenRequest(currentGear(s), st.defMinutes, Focus.CUSTOM, goal.toSet(), Feel.NORMAL, st.defWarmup, st.defCooldown, emptySet(), st.defSupersets,
                            currentKg(s), st.exWeights, st.split)
                        val plan = generate(all, req, p.mainGoal, p.experience, s.workouts, st.trainDays.size.takeIf { it > 0 }, st.favs, st.hidden, System.currentTimeMillis(), zone)
                        val name = goal.take(3).joinToString(" + ") { muscleName(ctx, it) }
                        App.store.update { it.copy(routines = it.routines + Routine(System.currentTimeMillis(), name, plan.steps)) }
                        Toast.makeText(ctx, ctx.getString(R.string.wk_routine_saved, name), Toast.LENGTH_LONG).show()
                    }, Modifier.weight(1f), enabled = goal.isNotEmpty()) { Text(stringResource(R.string.wk_make_routine), textAlign = TextAlign.Center) }
                    OutlinedButton({ openMakerFor(goal.toSet()) }, Modifier.weight(1f), enabled = goal.isNotEmpty()) { Text(stringResource(R.string.wk_make_for_these), textAlign = TextAlign.Center) }
                }
            }
        }
    }
}

@Composable
fun RoutinesPage(s: AppState) {
    val ctx = LocalContext.current
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) importRoutineAndSay(ctx, uri) }
    // Any type: chat apps often save the file without saying it is JSON. A wrong file only gets a message.
    OutlinedButton({ pick.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.FileOpen, null); Text(" " + stringResource(R.string.routine_import)) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    if (s.routines.isEmpty()) EmptyState(stringResource(R.string.routines_empty))
    for (r in s.routines) Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.name, fontWeight = FontWeight.SemiBold)
                Text(r.steps.mapNotNull { ExDb.byId(ctx, it.exId)?.let { e -> ExDb.name(ctx, e) } }.joinToString(", "), style = MaterialTheme.typography.bodySmall, maxLines = 3)
            }
            TextButton({
                busy = true
                scope.launch {
                    val steps = routineSteps(r, s.workouts) { id -> ExDb.byId(ctx, id)?.let { stackOf(it, s.settings) } ?: 0 }
                    ExDb.prefetch(ctx, steps.map { it.exId }) { _, _ -> }
                    busy = false
                    workoutsPage.value = null
                    App.store.update { startWorkout(it, Activity.WEIGHTS, System.currentTimeMillis(), steps, partner = takePartner()) }
                }
            }, enabled = !busy) { Text(stringResource(R.string.start)) }
            IconButton({ App.store.update { it.copy(routines = it.routines.filter { x -> x.id != r.id }) } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun OwnPage(s: AppState) {
    val ctx = LocalContext.current
    var adding by remember { mutableStateOf(false) }
    if (s.ownExercises.isEmpty()) EmptyState(stringResource(R.string.own_empty))
    for (o in s.ownExercises) Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            MiniBody(setOf(o.primary), Modifier.size(44.dp))
            Text(o.name, Modifier.weight(1f).padding(start = 10.dp), fontWeight = FontWeight.SemiBold)
            Text(muscleName(ctx, o.primary), style = MaterialTheme.typography.bodySmall)
            IconButton({ App.store.update { it.copy(ownExercises = it.ownExercises.filter { x -> x.id != o.id }) } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
    Button({ adding = true }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.new_exercise)) }
    if (adding) OwnExerciseDialog { adding = false }
}
