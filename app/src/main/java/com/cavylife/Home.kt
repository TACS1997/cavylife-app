package com.cavylife

import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.IconButton
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun fmtHms(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
}
/** The one way durations are written: "45m", "17h", "16h 05m" (no-break space, so it never splits). */
fun fmtHm(min: Long): String = when {
    min < 60 -> "${min}m"
    min % 60 == 0L -> "${min / 60}h"
    else -> "${min / 60}h\u00A0${"%02d".format(min % 60)}m"
}
fun fmtGoal(min: Int): String = fmtHm(min.toLong())
fun fmtClock(at: Long, zone: ZoneId): String = DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(at).atZone(zone))
fun fmtLitres(ml: Int, digits: Int = 1) = "%.${digits}f".format(ml / 1000.0)

@Composable fun stageName(s: Stage) = stringArrayResource(R.array.stage_names)[s.ordinal]
@Composable fun stageDesc(s: Stage) = stringArrayResource(R.array.stage_desc)[s.ordinal]
internal sealed interface Sheet {
    data object Start : Sheet
    data object End : Sheet

    data class Water(val drink: Drink?) : Sheet
    data object Weight : Sheet
    data class MealEdit(val meal: Meal?, val at: Long) : Sheet // meal == null: a new one, saved (and the fast ended) only on Save
    data class FastFeel(val fastId: Long) : Sheet // after a meal ended the fast: how it went (can be skipped)
    data class Hunger(val tap: HungerTap) : Sheet
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(s: AppState, modifier: Modifier, onInfo: (Stage) -> Unit) {
    val now = rememberNow()
    val zone = ZoneId.systemDefault()
    val look = cavyLook(s, now, zone)
    val fast = s.activeFast
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var ringTap by remember { mutableStateOf<RingEvent?>(null) } // a badge on the ring was tapped
    var ringPick by remember { mutableStateOf<List<RingEvent>?>(null) } // overlapping badges: choose one
    var ringWorkout by remember { mutableStateOf<Long?>(null) }
    var ringMeds by remember { mutableStateOf(false) }
    var ringDrinks by remember { mutableStateOf<Long?>(null) } // a group of drinks on the ring (first drink's id)
    var dial by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(s.settings.homeDial) } // ring or 24 h clock
    val ctx = LocalContext.current
    // Errors are returned to the open dialog, which shows them (a snackbar would hide behind it).
    fun apply(r: EditResult): EditError? = when (r) {
        is EditResult.Ok -> { App.store.replace(r.state); sheet = null; buzz(50); null }
        is EditResult.Err -> r.reason
    }

    // Eat now: the meal is saved at once (closing the box keeps it), then opens to adjust size, time or note.
    // Nothing is saved until the meal dialog's Save: Cancel leaves the day (and a running fast) as it was.
    fun eatNow() { sheet = Sheet.MealEdit(null, System.currentTimeMillis()) }

    Box(modifier) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberTopScroll(Tab.HOME)).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val name = s.profile?.cavyName ?: "Bolota"
            // Carrot coins, top right: opens the wardrobe.
            // Top right: the serious-mode switch, and the carrot coins (hidden while serious).
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SeriousButton(s)
                Spacer(Modifier.weight(1f))
                if (!s.serious()) { LevelBadge(s); Spacer(Modifier.width(8.dp)) }
                if (s.has(Module.WARDROBE) && !s.serious()) CoinChip(coins(s, zone)) { coinHistoryOpen.value = true }
            }
            if (fast != null) {
                // When it started (with the day when it was not today), instead of the goal (the ring already shows it).
                val startDay = java.time.Instant.ofEpochMilli(fast.start).atZone(zone).toLocalDate()
                Text(stringResource(R.string.fast_started_at, (if (startDay == java.time.LocalDate.now(zone)) "" else dateFmt("EEE ").format(startDay)) + fmtClock(fast.start, zone)),
                    style = MaterialTheme.typography.titleMedium)
                val elapsed = now - fast.start
                val goalMs = fast.goalMin * 60_000L
                // Each stage paints its own stretch of the ring ("calm to power" colours).
                val stops = Stage.entries.filter { it.fromMin * 60_000L <= elapsed }.map { it.fromMin * 60_000f / goalMs to Color(stageColor(it)) }
                // Past the goal the ring starts a new lap: only this lap's badges (older ones would sit at the wrong time).
                val lapStart = fast.start + (elapsed / goalMs.coerceAtLeast(1)) * goalMs
                val events = ringEvents(s, lapStart, now).map { (it.at - fast.start).toFloat() / goalMs to it }
                Ring(elapsed.toFloat() / goalMs, stops, running = !LocalSerious.current,
                    s = s, marks = events, onMark = { if (it.size == 1) ringTap = it[0] else ringPick = it }, dial = dial, now = now, onDial = { dial = !dial },
                    center = { CavyView(look.copy(scene = true), Modifier.size(104.dp), tappable = true, name = name) { gamesOpen.value = true } }) {
                    // Counts down to the goal, then up past it.
                    Text(if (elapsed < goalMs) fmtHms(goalMs - elapsed) else "+" + fmtHms(elapsed - goalMs), fontSize = 30.sp, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(if (elapsed < goalMs) R.string.left_to_goal else R.string.past_goal),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.fasted_for, fmtHms(elapsed)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (elapsed >= goalMs) Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.padding(bottom = 8.dp)) {
                    Text(stringResource(R.string.goal_done_overtime, fmtHm((elapsed - goalMs) / 60_000)), Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onTertiaryContainer)
                }
                val st = stageAt(elapsed / 60_000)
                // Only the stage's name here; what it means and the next stage open in a popup (the page under it was long).
                var stageOpen by remember { mutableStateOf(false) }
                Row(Modifier.clickable { stageOpen = true }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${stageEmoji(st)} ${stageName(st)}", style = MaterialTheme.typography.titleLarge, color = Color(stageColor(st)), fontWeight = FontWeight.SemiBold)
                    Icon(Icons.Rounded.Info, stringResource(R.string.how_fasting_works), Modifier.padding(start = 6.dp).size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (stageOpen) AlertDialog({ stageOpen = false },
                    title = { Text("${stageEmoji(st)} ${stageName(st)}", color = Color(stageColor(st))) },
                    text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stageDesc(st), style = MaterialTheme.typography.bodyLarge)
                        nextStage(st)?.let { n -> Text(stringResource(R.string.next_stage_in, stageName(n), fmtHm(n.fromMin - elapsed / 60_000)), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Text(stringResource(R.string.estimate_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } },
                    dismissButton = { TextButton({ stageOpen = false; onInfo(st) }) { Text(stringResource(R.string.how_fasting_works)) } },
                    confirmButton = { TextButton({ stageOpen = false }) { Text(stringResource(R.string.close)) } })
            } else {
                val last = s.fasts.filter { it.end != null }.maxByOrNull { it.end!! }
                val wEnd = last?.let { windowEnd(it, s.goalMin, s.meals) }
                Text(stringResource(R.string.next_goal, fmtGoal(minOf(s.goalMin, maxFast(s)))), style = MaterialTheme.typography.titleMedium)
                val windowLen = windowTargetMin(s.goalMin) * 60_000L
                // Fast ended, no meal yet: the window waits, full, until the first meal (same day only).
                val waiting = wEnd == null && last != null && windowLen > 0 && now - last.end!! < 86_400_000L
                val windowLeft = if (wEnd != null && wEnd > now) wEnd - now else if (waiting) windowLen else 0L
                // Eating window: the ring counts down (empties) as the window closes.
                // Meals in this window sit on the ring where the countdown was when you ate.
                val marks = if (wEnd != null) ringEvents(s, wEnd - windowLen, minOf(wEnd, now)).map { ((wEnd - it.at).toFloat() / windowLen) to it } else emptyList()
                Ring(windowLeft.toFloat() / windowLen.coerceAtLeast(1), listOf(0f to MaterialTheme.colorScheme.secondary), running = windowLeft > 0 && !waiting && !LocalSerious.current,
                    s = s, marks = marks, onMark = { if (it.size == 1) ringTap = it[0] else ringPick = it }, dial = dial, now = now, onDial = { dial = !dial },
                    center = { CavyView(look.copy(scene = true), Modifier.size(118.dp), tappable = true, name = name) { gamesOpen.value = true } }) {
                    if (windowLeft > 0) {
                        Text(fmtHms(windowLeft), fontSize = 30.sp, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
                        Text(stringResource(if (waiting) R.string.window_waits else R.string.until_next_fast), Modifier.widthIn(max = 170.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else Text(stringResource(R.string.ready), Modifier.widthIn(max = 170.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) // stays inside the ring (long in PT)
                }
                if (look.cheeks > 0) Text(cavyLine(R.string.cavy_eating, R.string.cavy_eating_plain, name), textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton({ eatNow() }, Modifier.weight(1f).height(52.dp)) { Text(stringResource(R.string.eat_now).calmIf()) }
                    Button({ sheet = Sheet.Start }, Modifier.weight(1f).height(52.dp)) { Text(stringResource(R.string.start_fast)) }
                }
                // Ended by mistake: for 30 min (and before eating) the last fast can carry on.
                if (resumeFast(s, now) != null) TextButton({ App.store.state.value.let { st -> resumeFast(st, System.currentTimeMillis())?.let(App.store::replace) } },
                    Modifier.padding(top = 4.dp)) { Text("↩ " + stringResource(R.string.resume_fast)) }
                Spacer(Modifier.height(12.dp))
                MealList(todayMeals(s, now, zone)) { sheet = Sheet.MealEdit(it, it.at) }
            }

            if (fast != null) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton({
                        val tap = HungerTap(System.currentTimeMillis(), fast.id)
                        App.store.update { it.copy(hunger = it.hunger + tap) }
                        scope.launch {
                            snack.currentSnackbarData?.dismiss()
                            val r = snack.showSnackbar(ctx.getString(R.string.hungry_tip), ctx.getString(R.string.undo), duration = SnackbarDuration.Long)
                            if (r == SnackbarResult.ActionPerformed) App.store.update { deleteHunger(it, tap) }
                        }
                    }, Modifier.weight(1f).height(52.dp)) { Text(stringResource(R.string.hungry)) }
                    Button({ sheet = Sheet.End }, Modifier.weight(1f).height(52.dp)) { Text(stringResource(R.string.end_fast)) }
                }
                OutlinedButton({ eatNow() }, Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp)) { Text(stringResource(R.string.eat_now).calmIf()) }
                HungerList(s.hunger.filter { it.fastId == fast.id }) { sheet = Sheet.Hunger(it) }
            }

            WatchAlert(s)
            ArrangedCards(s, "home", HOME_CARDS, Modifier.padding(top = 12.dp)) { card ->
                when (card) {
                    "coach" -> CoachCard(s)
                    "weight" -> WeightCard(s, onOpen = { progressPage.value = R.string.p_body; openTab.value = Tab.PROGRESS }) { sheet = Sheet.Weight }
                    "water" -> WaterCard(s, now, zone, look.thirsty, name) { sheet = it }
                    "timeline" -> TimelineCard(s, now, zone)
                    "tip" -> TipCard(s, now, zone)
                    "meds" -> MedsCard(s, now, zone)
                    "mealtips" -> MealTipsCard(s, now)
                    "steps" -> if (s.settings.healthConnect) StepsCard(s, now, zone)
                    "sleep" -> if (s.settings.healthConnect) SleepCard(s, now, zone)
                    "stairs" -> StairsCard(s, now, zone)
                    "food" -> FoodCard(s, now, zone)
                    "cravings" -> CravingsCard(s)
                    "reading" -> ReadingCard(s, now, zone)
                    "shopping" -> ShoppingCard(s)
                    "tasks" -> TasksCard(s)
                    "habits" -> HabitsCard(s, now, zone)
                    "glucose" -> GlucoseCard(s, now, zone)
                    "heart" -> if (s.has(Module.HEART)) HeartCard(s, now, zone)
                    "ready" -> if (s.settings.healthConnect) ReadinessCard(s, now, zone)
                }
            }
            ArrangeButton("home", HOME_CARDS)
            Spacer(Modifier.height(48.dp)) // room for the Undo bar
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }

    ringPick?.let { l -> RingPickDialog(s, l, { ringPick = null; ringTap = it }) { ringPick = null } }
    ringTap?.let { e ->
        RingEventDialog(s, e, onOpen = {
            when (e.kind) {
                RingKind.WORKOUT, RingKind.STAIRS -> ringWorkout = e.ref
                RingKind.MED -> ringMeds = true
                RingKind.MEAL -> s.meals.firstOrNull { it.id == e.ref }?.let { sheet = Sheet.MealEdit(it, it.at) }
                RingKind.HUNGER -> s.hunger.firstOrNull { it.at == e.ref }?.let { sheet = Sheet.Hunger(it) }
                RingKind.WATER -> if (drinkGroup(s, e.ref).size > 1) ringDrinks = e.ref else s.drinks.firstOrNull { it.id == e.ref }?.let { sheet = Sheet.Water(it) }
                RingKind.GLUCOSE -> glucosePageOpen.value = true
            }
        }) { ringTap = null }
    }
    ringWorkout?.let { id -> s.workouts.firstOrNull { it.id == id }?.let { WorkoutPage(s, it) { ringWorkout = null } } }
    if (ringMeds) MedsDialog(s) { ringMeds = false }
    ringDrinks?.let { DrinkGroupDialog(s, it) { ringDrinks = null } }
    when (val sh = sheet) {
        // Starts from the last meal when it was in the past 6 hours.
        Sheet.Start -> TimeDialog(stringResource(R.string.start_fast), stringResource(R.string.when_stopped_eating), lastMealBefore(s, System.currentTimeMillis())?.at, { sheet = null }, anyDate = true,
        ) { at -> apply(startFast(App.store.state.value, at, System.currentTimeMillis())) }
        Sheet.End -> EndFastDialog({ sheet = null }) { at, h, e, m, note ->
            apply(endFast(App.store.state.value, at, System.currentTimeMillis(), h, e, m, note)).also { err ->
                // Undo for 10 s in case End was pressed by mistake.
                if (err == null) scope.launch {
                    snack.currentSnackbarData?.dismiss()
                    val r = kotlinx.coroutines.withTimeoutOrNull(10_000) {
                        snack.showSnackbar(ctx.getString(R.string.fast_ended), ctx.getString(R.string.undo), duration = SnackbarDuration.Indefinite)
                    }
                    if (r == null) snack.currentSnackbarData?.dismiss()
                    if (r == SnackbarResult.ActionPerformed) resumeFast(App.store.state.value, System.currentTimeMillis())?.let(App.store::replace)
                }
            }
        }

        is Sheet.Water -> WaterDialog(sh.drink, s.settings.glassMl, { sheet = null }) { ml ->
            App.store.update { if (sh.drink == null) addDrink(it, ml, System.currentTimeMillis()) else editDrink(it, sh.drink.id, ml) }
            sheet = null
        }
        is Sheet.Hunger -> TimeDialog(stringResource(R.string.hungry), "", sh.tap.at, { sheet = null }) { at ->
            apply(moveHunger(App.store.state.value, sh.tap, at, System.currentTimeMillis()))
        }
        Sheet.Weight -> WeightDialog({ sheet = null }) { kg -> App.store.update { logWeight(it, kg, System.currentTimeMillis()) }; sheet = null }
        is Sheet.MealEdit -> MealDialog(sh.meal, sh.at, { sheet = null }) { ended -> buzz(50); sheet = ended?.let { Sheet.FastFeel(it) } }
        is Sheet.FastFeel -> {
            val f = s.fasts.firstOrNull { it.id == sh.fastId }
            if (f?.end == null) sheet = null
            else EndFastDialog({ sheet = null }, fixedAt = f.end) { _, h, e, m, note -> App.store.update { rateFast(it, f.id, h, e, m, note) }; sheet = null; null }
        }
        null -> {}
    }
}

fun errorRes(e: EditError) = when (e) {
    EditError.START_IN_FUTURE -> R.string.err_future; EditError.END_BEFORE_START -> R.string.err_end_before_start
    EditError.OVERLAPS_PREVIOUS -> R.string.err_overlap; EditError.ALREADY_FASTING -> R.string.err_already
    EditError.NOT_FASTING -> R.string.err_not_fasting
}

fun stageEmoji(s: Stage) = when (s) {
    Stage.FED -> "🍽️"; Stage.SUGAR_DROP -> "📉"; Stage.GLYCOGEN -> "🔋"; Stage.FAT_BURN -> "🔥"
    Stage.KETOSIS, Stage.DEEP_KETOSIS -> "⚡"; Stage.AUTOPHAGY -> "✨"; Stage.LONG, Stage.EXTENDED -> "⚠️"
}

/**
 * Progress ring (full circle = goal); past 1.0 a second lap is drawn in the tertiary colour.
 * While [running] the elapsed part wiggles like a soft wave, a pulse glows under the filled part and a light travels along it.
 */
@Composable
private fun Ring(progress: Float, stops: List<Pair<Float, Color>>, modifier: Modifier = Modifier, running: Boolean = false,
                 s: AppState? = null, marks: List<Pair<Float, RingEvent>> = emptyList(), onMark: (List<RingEvent>) -> Unit = {},
                 dial: Boolean = false, now: Long = 0, onDial: (() -> Unit)? = null,
                 center: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    // A small round switch on the corner: the fasting ring or the 24 h clock.
    if (onDial != null) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.TopEnd) {
                // The clock's bands leave little room in the middle: only the cavy there (centred on the clock), the numbers below it.
                if (dial && s != null) Dial24(s, now, ZoneId.systemDefault(), modifier, onMark, center)
                else Ring(progress, stops, modifier, running, s, marks, onMark, center = center, content = content)
                androidx.compose.material3.FilledTonalIconButton(onDial, Modifier.size(40.dp)) {
                    Icon(if (dial) Icons.Rounded.DonutLarge else Icons.Rounded.Schedule, stringResource(if (dial) R.string.dial_show_ring else R.string.dial_show_clock), Modifier.size(22.dp))
                }
            }
            if (dial && s != null) content()
        }
        return
    }
    val track = MaterialTheme.colorScheme.surfaceVariant
    val anim = rememberInfiniteTransition(label = "ring")
    val travel by anim.animateFloat(0f, 1f, infiniteRepeatable(tween(2800, easing = LinearEasing)), label = "travel")
    val pulse by anim.animateFloat(0.25f, 0.55f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "pulse")
    val phase by anim.animateFloat(0f, (2 * Math.PI).toFloat(), infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "wiggle")
    val now = stops.lastOrNull()?.second ?: MaterialTheme.colorScheme.primary
    // The ring itself does nothing on a tap: the fast start is edited from its own page (timeline / Progress), not by accident here.
    Box(modifier.size(300.dp).padding(8.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 18.dp.toPx()
            val c = Offset(size.width / 2, size.height / 2)
            val r = (size.minDimension - w * 2) / 2
            val amp = 0f // round ring (the wiggle made the badges look off the line); the glow and comet still show it is running
            // Arc as a path whose radius waves around the circle (7 bumps, drifting with phase).
            fun arc(startDeg: Float, sweepDeg: Float, col: Color, width: Float, wiggle: Boolean = true) {
                if (sweepDeg <= 0f) return
                val path = androidx.compose.ui.graphics.Path()
                val steps = (sweepDeg / 2f).toInt().coerceAtLeast(2)
                for (i in 0..steps) {
                    val deg = startDeg + sweepDeg * i / steps
                    val rad = Math.toRadians(deg.toDouble())
                    val rr = if (wiggle) r + amp * kotlin.math.sin(7 * rad + phase).toFloat() else r
                    val x = c.x + rr * kotlin.math.cos(rad).toFloat()
                    val y = c.y + rr * kotlin.math.sin(rad).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, col, style = Stroke(width, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
            val p = progress.coerceIn(0f, 2f)
            val filled = 360f * p.coerceAtMost(1f)
            arc(-90f + filled, 360f - filled, track, w, wiggle = false) // only the elapsed part wiggles
            if (running) arc(-90f, filled, now.copy(alpha = pulse * 0.5f), w * 1.9f)
            // Coloured stretches; past the goal the finished lap fades and the overtime lap draws bright over it.
            val lap = kotlin.math.floor(p)
            for ((i, s) in stops.withIndex()) {
                val end = stops.getOrNull(i + 1)?.first ?: p
                var from = s.first
                while (from < end) {
                    val lapEnd = minOf(end, kotlin.math.floor(from) + 1f)
                    val col = if (kotlin.math.floor(from) < lap) s.second.copy(alpha = 0.3f) else s.second
                    arc(-90f + 360f * (from - kotlin.math.floor(from)), 360f * (lapEnd - from), col, w)
                    from = lapEnd
                }
            }
            if (running) {
                val comet = 40f
                val head = -90f + (filled + comet) * travel - comet
                val from = maxOf(head, -90f)
                val to = minOf(head + comet, -90f + filled)
                arc(from, to - from, Color.White.copy(alpha = 0.55f), w * 0.5f)
                // "You are here" dot at the tip.
                val rad = Math.toRadians((-90f + 360f * (p - lap)).toDouble())
                val tip = Offset(c.x + r * kotlin.math.cos(rad).toFloat(), c.y + r * kotlin.math.sin(rad).toFloat())
                drawCircle(now, w * 0.8f, tip)
                drawCircle(Color.White, w * 0.5f, tip)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) { center(); content() }
        // Badges sit right on the ring line (the canvas is 284 dp, the stroke centre (284 − 2·18) / 2 = 124 dp from the middle).
        // They take the ring's own colour at that spot with a white icon, so they blend in but stay clear; water is a small dot.
        // Small ones first, so bigger ones sit on top. A tap hands over every badge close to it (overlaps are picked from a list).
        fun frac(f: Float) = f - kotlin.math.floor(f)
        fun colourAt(f: Float): Color = if (frac(f) > progress.coerceAtMost(1f) && progress < 1f) track
            else stops.lastOrNull { it.first <= frac(f) }?.second ?: stops.firstOrNull()?.second ?: track
        fun near(f: Float) = marks.filter { (g, _) -> kotlin.math.abs(frac(g) - frac(f)).let { d -> minOf(d, 1 - d) } < 0.035f }.map { it.second }
        for ((f, e) in marks.sortedBy { it.second.kind.ordinal }) {
            val rad = Math.toRadians((-90.0 + 360.0 * frac(f)))
            val r = 124f
            val at = Modifier.offset((r * kotlin.math.cos(rad)).toFloat().dp, (r * kotlin.math.sin(rad)).toFloat().dp)
            val bg = colourAt(f)
            val onBg = if (bg == track) MaterialTheme.colorScheme.onSurfaceVariant else Color.White
            if (e.kind == RingKind.WATER) {
                Box(at.size(18.dp).clickable { onMark(near(f)) }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(8.dp).background(Color(0xFF3A8FE0), CircleShape).then(Modifier.border(1.5.dp, Color.White.copy(alpha = 0.9f), CircleShape)))
                }
                continue
            }
            val badge = when (e.kind) { RingKind.WORKOUT -> 28.dp; RingKind.MEAL -> 26.dp; RingKind.STAIRS, RingKind.MED, RingKind.GLUCOSE -> 22.dp; else -> 20.dp }
            Surface(at.size(badge).clickable { onMark(near(f)) }, shape = CircleShape, color = bg,
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color.White.copy(alpha = 0.75f)), shadowElevation = 2.dp) {
                if (e.kind == RingKind.MEAL) {
                    val meal = s?.meals?.firstOrNull { it.id == e.ref }
                    Canvas(Modifier.fillMaxSize().padding(4.dp)) { drawIntoCanvas { drawMealIcon(it.nativeCanvas, size.minDimension, meal?.size ?: 1) } }
                } else Box(contentAlignment = Alignment.Center) { Icon(ringIcon(e.kind), null, Modifier.padding(4.dp).fillMaxSize(), tint = onBg) }
            }
        }
    }
}

/** Several badges overlap where you tapped: each one bigger, pick which to see. */
@Composable
private fun RingPickDialog(s: AppState, list: List<RingEvent>, onPick: (RingEvent) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ring_pick)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) { // many badges: the list scrolls
                for (e in list.sortedBy { it.at }) Row(Modifier.fillMaxWidth().clickable { onPick(e) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(Modifier.size(48.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                        if (e.kind == RingKind.MEAL) {
                            val meal = s.meals.firstOrNull { it.id == e.ref }
                            Canvas(Modifier.fillMaxSize().padding(8.dp)) { drawIntoCanvas { drawMealIcon(it.nativeCanvas, size.minDimension, meal?.size ?: 1) } }
                        } else Box(contentAlignment = Alignment.Center) { Icon(ringIcon(e.kind), null, Modifier.size(28.dp), tint = if (e.kind == RingKind.WATER) Color(0xFF3A8FE0) else MaterialTheme.colorScheme.primary) }
                    }
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(ringTitle(ctx, s, e), fontWeight = FontWeight.SemiBold)
                        Text(fmtClock(e.at, zone), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.close)) } })
}

/** Today's meals with their time; tap to edit. */
@Composable
private fun MealList(meals: List<Meal>, onEdit: (Meal) -> Unit) {
    val zone = ZoneId.systemDefault()
    val sizes = stringArrayResource(R.array.meal_sizes)
    for (m in meals) Row(Modifier.fillMaxWidth().clickable { onEdit(m) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(28.dp)) { drawIntoCanvas { drawMealIcon(it.nativeCanvas, size.minDimension, m.size) } }
        Spacer(Modifier.width(8.dp))
        Text("${fmtClock(m.at, zone)} · ${sizes[m.size]}" + if (m.note.isNotBlank()) " · ${m.note}" else "", Modifier.weight(1f))
        Icon(Icons.Rounded.Edit, stringResource(R.string.edit), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Log or edit a meal: time, size, note. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MealDialog(meal: Meal?, at: Long, onDismiss: () -> Unit, onDone: (endedFast: Long?) -> Unit) {
    val st = App.store.state.value
    var foods by remember { mutableStateOf(meal?.foods.orEmpty()) } // added here, saved with the meal
    var picking by remember { mutableStateOf(false) }
    if (picking) FoodPicker(st, null, at, { picking = false }, onPick = { foods = foods + it }, pending = foods)
    val zone = ZoneId.systemDefault()
    var size by remember { mutableIntStateOf(meal?.size ?: 1) }
    var note by remember { mutableStateOf(meal?.note ?: "") }
    var carbs by remember { mutableStateOf(meal?.carbs?.toString() ?: "") }
    var kcal by remember { mutableStateOf(meal?.kcal?.toString() ?: "") } // eating out: its estimate
    var time by remember { mutableLongStateOf(at) }
    var pick by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (meal == null) R.string.eat_now else R.string.edit_meal)) },
        text = {
            Column {
                TextButton({ pick = true }) { Text(stringResource(R.string.meal_at, fmtClock(time, zone))) }
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((i, label) in stringArrayResource(R.array.meal_sizes).withIndex()) androidx.compose.material3.FilterChip(size == i, { size = i }, { Text(label) }, leadingIcon = {
                        Canvas(Modifier.size(22.dp)) { drawIntoCanvas { drawMealIcon(it.nativeCanvas, this.size.minDimension, i) } }
                    })
                }
                // The foods in it (Food module): picked from the food list, removed with ✕; kept here until Save.
                if (st.has(Module.FOOD)) {
                    val ctx = LocalContext.current
                    for ((i, e) in foods.withIndex()) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entryName(ctx, e), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text("${e.k.roundToInt()} kcal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        IconButton({ foods = foods.filterIndexed { j, _ -> j != i } }, Modifier.size(36.dp)) { Icon(Icons.Rounded.Close, stringResource(R.string.delete), Modifier.size(18.dp)) }
                    }
                    if (foods.size > 1) Text(stringResource(R.string.meal_total_kcal, foods.sumOf { it.k }.roundToInt()), style = MaterialTheme.typography.labelLarge)
                    TextButton({ picking = true }) { Icon(Icons.Rounded.Add, null); Text(" " + stringResource(R.string.fd_add_food)) }
                }
                androidx.compose.material3.OutlinedTextField(note, { note = it.take(60) }, label = { Text(stringResource(R.string.meal_note)) }, singleLine = true)
                if (meal == null && st.activeFast?.let { time >= it.start } == true)
                    Text(stringResource(R.string.meal_ends_fast), style = MaterialTheme.typography.bodySmall, color = LocalAccentText.current)
                if (App.store.state.value.has(Module.DIABETES)) androidx.compose.material3.OutlinedTextField(carbs, { carbs = it.filter(Char::isDigit).take(3) },
                    label = { Text(stringResource(R.string.meal_carbs)) }, suffix = { Text("g") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                if (meal?.kcal != null) androidx.compose.material3.OutlinedTextField(kcal, { kcal = it.filter(Char::isDigit).take(4) },
                    label = { Text("kcal") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                if (meal != null) TextButton({ App.store.update { deleteMeal(it, meal.id) }; onDone(null) }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton({
                var ended: Long? = null
                App.store.update { s0 ->
                    if (meal == null) saveNewMeal(s0, time, size, note, carbs.toIntOrNull(), foods, System.currentTimeMillis()).let { (x, f) -> ended = f; x }
                    else editMeal(s0, meal.copy(at = time, size = size, note = note.trim(), carbs = carbs.toIntOrNull(),
                        kcal = if (meal.kcal != null) kcal.toIntOrNull() ?: meal.kcal else null)).let { x -> if (foods == meal.foods) x else setFoods(x, meal.id, foods) }
                }
                onDone(ended)
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
    if (pick) TimeDialog(stringResource(R.string.meal_time), "", time, { pick = false }) { time = it; pick = false; null }
}

/** What the meals say about the fasting plan, with a button to apply the suggestion. */
@Composable
fun MealTipsCard(s: AppState, now: Long) {
    val zone = ZoneId.systemDefault()
    val tips = remember(s, now / 60_000) { mealTips(s, now, zone) } // once a minute, not every second
    fun hm(min: Int) = "%02d:%02d".format(min / 60, min % 60)
    if (tips.isEmpty()) {
        // Nothing to fix: say so, with what the meals look like (or how to start).
        val m = mealSummary(s, now, zone)
        val lines = if (m.meals7 == 0) listOf(stringResource(R.string.ms_none))
        else listOfNotNull(stringResource(R.string.ms_meals, m.meals7), m.firstMeal?.let { stringResource(R.string.ms_first, hm(it)) },
            m.windowUsed?.let { stringResource(R.string.ms_window, fmtGoal(it), fmtGoal(windowTargetMin(s.goalMin))) })
        val head = if (m.meals7 == 0) null else stringResource(R.string.ms_fits)
        if (LocalHalf.current) HalfCard(Icons.Rounded.Restaurant, stringResource(R.string.card_mealtips), head, lines.joinToString("\n"))
        else Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CardHeader(Icons.Rounded.Restaurant, stringResource(R.string.card_mealtips))
                head?.let { Text(it, fontWeight = FontWeight.SemiBold) }
                for (l in lines) Text(l, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }
    if (LocalHalf.current) {
        val t = tips.first()
        HalfCard(Icons.Rounded.Restaurant, stringResource(R.string.card_mealtips), null, when (t.kind) {
            MealTipKind.LATE_MEALS -> stringResource(R.string.mt_late, t.a, fmtGoal(t.b))
            MealTipKind.WINDOW_UNUSED -> stringResource(R.string.mt_unused, t.a, fmtGoal(t.b))
            MealTipKind.FIRST_MEAL -> stringResource(R.string.mt_first, hm(t.a), hm(t.b))
            MealTipKind.START_FROM_MEAL -> stringResource(R.string.mt_start, t.a)
            MealTipKind.MANY_SNACKS -> stringResource(R.string.mt_snacks, t.a)
        }) {
            when (t.kind) {
                MealTipKind.LATE_MEALS, MealTipKind.WINDOW_UNUSED -> if (t.b in 720..s.settings.maxFastMin)
                    FilledTonalButton({ App.store.update { setGoal(it, t.b) } }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.mt_try, fmtGoal(t.b)), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                MealTipKind.FIRST_MEAL -> FilledTonalButton({ App.store.update { st -> st.copy(profile = st.profile?.copy(usualStartMin = t.b)) } }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.mt_set_start, hm(t.b)), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                else -> {}
            }
            if (tips.size > 1) Text("+${tips.size - 1}", style = MaterialTheme.typography.labelMedium, color = LocalAccentText.current)
        }
        return
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardHeader(Icons.Rounded.Restaurant, stringResource(R.string.card_mealtips))
            for (t in tips) {
                fun hm(min: Int) = "%02d:%02d".format(min / 60, min % 60)
                Text(when (t.kind) {
                    MealTipKind.LATE_MEALS -> stringResource(R.string.mt_late, t.a, fmtGoal(t.b))
                    MealTipKind.WINDOW_UNUSED -> stringResource(R.string.mt_unused, t.a, fmtGoal(t.b))
                    MealTipKind.FIRST_MEAL -> stringResource(R.string.mt_first, hm(t.a), hm(t.b))
                    MealTipKind.START_FROM_MEAL -> stringResource(R.string.mt_start, t.a)
                    MealTipKind.MANY_SNACKS -> stringResource(R.string.mt_snacks, t.a)
                })
                when (t.kind) {
                    MealTipKind.LATE_MEALS, MealTipKind.WINDOW_UNUSED -> if (t.b in 720..s.settings.maxFastMin)
                        TextButton({ App.store.update { setGoal(it, t.b) } }) { Text(stringResource(R.string.mt_try, fmtGoal(t.b))) }
                    MealTipKind.FIRST_MEAL -> TextButton({ App.store.update { st -> st.copy(profile = st.profile?.copy(usualStartMin = t.b)) } }) { Text(stringResource(R.string.mt_set_start, hm(t.b))) }
                    else -> {}
                }
            }
        }
    }
}

@Composable
private fun TipCard(s: AppState, now: Long, zone: ZoneId) {
    val arr = when (s.profile?.mainGoal ?: Goal.HEALTH) {
        Goal.LOSE_WEIGHT -> R.array.tips_lose; Goal.HEALTH -> R.array.tips_health
        Goal.DISCIPLINE -> R.array.tips_discipline; Goal.MUSCLE -> R.array.tips_muscle
    }
    val tips = stringArrayResource(arr)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            val half = LocalHalf.current
            CardHeader(Icons.Rounded.Lightbulb, stringResource(R.string.todays_tip), small = half)
            Text(tips[pickTip(tips.size)], Modifier.padding(top = 8.dp), style = if (half) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge) // the half card was in huge letters
        }
    }
}

/** Latest weight, change over the last ~2 weeks of trend, and a quick Log button. */
@Composable
private fun WeightCard(s: AppState, onOpen: () -> Unit, onLog: () -> Unit) {
    val ws = s.weights.sortedBy { it.at }
    val trend = weightTrend(ws)
    if (LocalHalf.current) {
        val last = ws.lastOrNull()
        val ref = trend.lastOrNull { it.first <= (last?.at ?: 0) - 14 * 86_400_000L } ?: trend.firstOrNull()
        val change = if (last != null && ref != null && trend.size >= 2) (trend.last().second - ref.second).let { d -> (if (d <= 0) "↘ " else "↗ ") + "%+.1f kg".format(d) } else null
        val bmi = s.profile?.heightCm?.let { h -> last?.let { stringResource(R.string.bmi, "%.1f".format(it.kg / (h / 100.0) / (h / 100.0))) } }
        HalfCard(Icons.Rounded.MonitorWeight, stringResource(R.string.weight), last?.let { "%.1f kg".format(it.kg) } ?: stringResource(R.string.weight_none),
            listOfNotNull(change, bmi, s.profile?.targetKg?.let { stringResource(R.string.target_is, "%.1f".format(it)) },
                s.profile?.targetKg?.let { t -> last?.let { kotlin.math.abs(it.kg - t).takeIf { d -> d >= 0.1 }?.let { d -> stringResource(R.string.weight_to_go, "%.1f".format(d)) } } },
                last?.let { stringResource(R.string.last_weighed, dayFmt().format(Instant.ofEpochMilli(it.at).atZone(ZoneId.systemDefault()))) }).joinToString("\n").ifBlank { null }, onClick = onOpen) {
            FilledTonalButton(onLog, Modifier.fillMaxWidth()) { Text(stringResource(R.string.log_weight), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
        return
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CardHeader(Icons.Rounded.MonitorWeight, stringResource(R.string.weight), action = { OutlinedButton(onLog) { Text(stringResource(R.string.log_weight)) } })
            Column {
                val last = ws.lastOrNull()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(last?.let { "%.1f kg".format(it.kg) } ?: stringResource(R.string.weight_none), Modifier.weight(1f), style = if (last != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                    if (!LocalSerious.current) gaugeOf(s)?.let { (a, g, n) -> WeightGauge(a, g, n, 96.dp) }
                }
                val ref = trend.lastOrNull { it.first <= (last?.at ?: 0) - 14 * 86_400_000L } ?: trend.firstOrNull()
                if (last != null && ref != null && trend.size >= 2) {
                    val d = trend.last().second - ref.second
                    Text((if (d <= 0) "↘ " else "↗ ") + "%+.1f kg".format(d), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

val HOME_CARDS = listOf("glucose", "coach", "mealtips", "food", "cravings", "timeline", "weight", "water", "habits", "tasks", "reading", "shopping", "meds", "steps", "stairs", "ready", "sleep", "heart", "tip")

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WaterCard(s: AppState, now: Long, zone: ZoneId, thirsty: Boolean, name: String, open: (Sheet) -> Unit) {
    val target = waterTargetMl(s)
    val today = waterTodayMl(s.drinks, now, zone)
    if (LocalHalf.current) {
        val todays = s.drinks.filter { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() == Instant.ofEpochMilli(now).atZone(zone).toLocalDate() }
        val last = todays.maxByOrNull { it.at }
        HalfCard(Icons.Rounded.WaterDrop, stringResource(R.string.card_water), "${fmtLitres(today, 2)} / ${fmtLitres(target)}",
            listOfNotNull(if (thirsty) cavyLine(R.string.cavy_thirsty, R.string.cavy_thirsty_plain, name) else null, last?.let { "${fmtClock(it.at, zone)} · ${it.ml} ml" },
                if (todays.isNotEmpty()) stringResource(R.string.glasses_today, todays.size) else null).joinToString("\n").ifBlank { null }, onClick = { open(Sheet.Water(null)) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassView(today.toFloat() / target, Modifier.size(36.dp))
                LinearProgressIndicator({ (today.toFloat() / target).coerceIn(0f, 1f) }, Modifier.weight(1f).padding(start = 8.dp), color = areaColour(Area.WATER))
            }
            Button({ App.store.update { addDrink(it, it.settings.glassMl, System.currentTimeMillis()) }; buzz() }, Modifier.fillMaxWidth()) {
                Text("+ ${s.settings.glassMl} ml", maxLines = 1)
            }
        }
        return
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            CardHeader(Icons.Rounded.WaterDrop, stringResource(R.string.card_water), action = { AssistChip({ open(Sheet.Water(null)) }, { Text("${s.settings.glassMl} ml") }) })
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassView(today.toFloat() / target, Modifier.size(44.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.water_of, fmtLitres(today, 2), fmtLitres(target)), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    LinearProgressIndicator({ (today.toFloat() / target).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 6.dp), color = areaColour(Area.WATER))
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    Modifier.size(48.dp).background(MaterialTheme.colorScheme.primary, CircleShape)
                        .clickable { App.store.update { addDrink(it, it.settings.glassMl, System.currentTimeMillis()) }; buzz() },
                    contentAlignment = Alignment.Center,
                ) { Text("+", color = MaterialTheme.colorScheme.onPrimary, fontSize = 26.sp) }
            }
            if (thirsty) Text(cavyLine(R.string.cavy_thirsty, R.string.cavy_thirsty_plain, name), color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            else if (lateForWater(s, now, zone)) Text(("🌙 " + cavyLine(R.string.water_late, R.string.water_late_plain, name)).calmIf(), color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            val todays = s.drinks.filter { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() == Instant.ofEpochMilli(now).atZone(zone).toLocalDate() }
            // Only the latest drink unless "Show all" is on (remembered).
            val all = s.settings.showAllDrinks
            // The toggle sits above the list, so the list opens below it and the button stays under the finger.
            // Drinks minutes apart are one line; open it to edit each.
            val groups = drinkGroups(todays).reversed()
            if (groups.size > 1) TextButton({ App.store.update { it.copy(settings = it.settings.copy(showAllDrinks = !all)) } }) {
                Text(if (all) stringResource(R.string.show_less) else stringResource(R.string.show_all_n, groups.size))
            }
            DrinkRows(if (all) groups else groups.take(1), zone) { open(Sheet.Water(it)) }
        }
    }
}

/** Drink lines, newest first: one drink with edit/delete, or a group ("10:05–10:20 · 3 drinks · 750 ml") that opens to its drinks. */
@Composable
fun DrinkRows(groups: List<List<Drink>>, zone: ZoneId, startOpen: Boolean = false, onEdit: (Drink) -> Unit) {
    var opened by remember { mutableStateOf(if (startOpen) groups.map { it.first().id }.toSet() else emptySet()) }
    @Composable fun one(d: Drink, indent: Boolean) = Row(Modifier.padding(start = if (indent) 16.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${fmtClock(d.at, zone)} · ${d.ml} ml", Modifier.weight(1f))
        IconButton({ onEdit(d) }) { Icon(Icons.Rounded.Edit, stringResource(R.string.edit), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        IconButton({ App.store.update { deleteDrink(it, d.id) } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    for (g in groups) {
        if (g.size == 1) { one(g.single(), false); continue }
        val key = g.first().id
        val isOpen = key in opened
        Row(Modifier.fillMaxWidth().clickable { opened = if (isOpen) opened - key else opened + key }, verticalAlignment = Alignment.CenterVertically) {
            val from = fmtClock(g.first().at, zone); val to = fmtClock(g.last().at, zone)
            Text((if (from == to) from else "$from–$to") + " · " + stringResource(R.string.drinks_n, g.size, g.sumOf { it.ml }), Modifier.weight(1f),
                fontWeight = FontWeight.SemiBold)
            Icon(if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, stringResource(R.string.edit), Modifier.padding(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (isOpen) for (d in g.reversed()) one(d, true)
    }
}

/** The running fast's (or any fast's) hungry taps, each editable and deletable. */
@Composable
fun HungerList(taps: List<HungerTap>, withDay: Boolean = false, onEdit: (HungerTap) -> Unit) {
    val zone = ZoneId.systemDefault()
    val dayF = DateTimeFormatter.ofPattern("d MMM ", androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
    for (h in if (withDay) taps else taps.sortedBy { it.at }) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val day = if (withDay) dayF.format(Instant.ofEpochMilli(h.at).atZone(zone)) else ""
        Text(stringResource(R.string.hungry_at, day + fmtClock(h.at, zone)), Modifier.weight(1f))
        IconButton({ onEdit(h) }) { Icon(Icons.Rounded.Edit, stringResource(R.string.edit), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        IconButton({ App.store.update { deleteHunger(it, h) } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun StepsCard(s: AppState, now: Long, zone: ZoneId) {
    val steps = todaySteps(s, now, zone)
    val goal = s.settings.stepGoal
    if (LocalHalf.current) {
        HalfCard(Icons.AutoMirrored.Rounded.DirectionsWalk, stringResource(R.string.card_steps), "%,d".format(steps),
            stringResource(R.string.steps_of, steps, goal) + "\n${(steps * 100L / goal.coerceAtLeast(1))}% · ~${stepsKcal(steps, currentKg(s))} kcal", onClick = { stepsOpen.value = true }) {
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val week = (0L..6L).mapNotNull { s.stepCounts[today.minusDays(it).toString()] }
            if (week.size >= 2) {
                Text(stringResource(R.string.steps_week_avg, "%,d".format(week.sum() / week.size)), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.steps_goal_days, week.count { it >= goal }, 7), style = MaterialTheme.typography.bodySmall)
            }
            LinearProgressIndicator({ (steps.toFloat() / goal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = areaColour(Area.EXERCISE))
        }
        return
    }
    Card(Modifier.fillMaxWidth().clickable { stepsOpen.value = true }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CardHeader(Icons.AutoMirrored.Rounded.DirectionsWalk, stringResource(R.string.card_steps))
            Column {
                Text(stringResource(R.string.steps_of, steps, goal).calmIf(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                LinearProgressIndicator({ (steps.toFloat() / goal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 6.dp), color = areaColour(Area.EXERCISE))
            }
        }
    }
}

/** Sleep quality colour: green 70 and up, amber 50-69, red under 50. */
fun qualityColor(q: Int) = if (q >= 70) Color(0xFF6BA368) else if (q >= 50) Color(0xFFE0A93B) else Color(0xFFE8505B)

/** Last night, the 7-night average, bed and wake times; after a short night during a fast, a hunger heads-up. */
@Composable
private fun SleepCard(s: AppState, now: Long, zone: ZoneId) {
    val night = lastNight(s.sleeps, now, zone)
    val avg = sleepAverage(s.sleeps, now, zone)
    fun hm(m: Int) = fmtHm(m.toLong())
    var map by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    if (map) SleepMapDialog(s, now, zone) { map = false }
    if (LocalHalf.current) {
        val q = night?.let { nightScore(s, it) }
        HalfCard(Icons.Rounded.Bedtime, stringResource(R.string.sleep_title), night?.let { hm(it.minutes) } ?: "–",
            night?.let { stringResource(R.string.sleep_times, fmtClock(it.bed, zone), fmtClock(it.wake, zone)) } ?: stringResource(R.string.sleep_none), onClick = { map = true }) {
            q?.let { Text(stringResource(R.string.sleep_quality, it), color = qualityColor(it), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium) }
            avg?.let {
                Text(stringResource(R.string.sleep_avg, hm(it)), style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator({ (it / 480f).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = areaColour(Area.SLEEP))
            }
        }
        return
    }
    if (info) AlertDialog(onDismissRequest = { info = false }, title = { Text(stringResource(R.string.sleep_info_title)) },
        text = { Text(stringResource(R.string.sleep_info) + "\n\n" + stringResource(R.string.sleep_quality_info), Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton({ info = false }) { Text(stringResource(R.string.ok)) } })
    Card(Modifier.fillMaxWidth().clickable { map = true }) {
        Box {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (night == null && avg == null) {
                CardHeader(Icons.Rounded.Bedtime, stringResource(R.string.sleep_title), action = { IconButton({ info = true }) { Icon(Icons.Rounded.Info, stringResource(R.string.sleep_info_title), tint = MaterialTheme.colorScheme.onSurfaceVariant) } })
                Text(stringResource(R.string.sleep_none), style = MaterialTheme.typography.bodySmall)
                return@Column
            }
            CardHeader(Icons.Rounded.Bedtime, night?.let { stringResource(R.string.sleep_last, hm(it.minutes)) } ?: stringResource(R.string.sleep_title),
                action = { IconButton({ info = true }) { Icon(Icons.Rounded.Info, stringResource(R.string.sleep_info_title), tint = MaterialTheme.colorScheme.onSurfaceVariant) } })
            night?.let { Text(stringResource(R.string.sleep_times, fmtClock(it.bed, zone), fmtClock(it.wake, zone)), style = MaterialTheme.typography.bodySmall) }
            night?.let { n ->
                nightScore(s, n)?.let { q -> Text(stringResource(R.string.sleep_quality, q), color = qualityColor(q), fontWeight = FontWeight.SemiBold) }
                if (n.deep >= 0) Text(stringResource(R.string.sleep_stages, hm(n.deep), hm(n.rem), hm(n.light), hm(n.awake)), style = MaterialTheme.typography.bodySmall)
                // The morning rating: tap a face (tap it again to clear); it counts in the quality score.
                val key = n.date.toString(); val rated = s.sleepRatings[key]
                Text(stringResource(R.string.sleep_rate_q), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((i, face) in listOf("😫", "😕", "😐", "🙂", "😴").withIndex()) {
                        val v = i + 1
                        Box(Modifier.size(40.dp).clip(CircleShape).background(if (rated == v) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable { App.store.update { st -> st.copy(sleepRatings = if (rated == v) st.sleepRatings - key else st.sleepRatings + (key to v)) } },
                            contentAlignment = Alignment.Center) { if (LocalSerious.current) Icon(SLEEP_FACES[i], null) else Text(face, fontSize = 22.sp) }
                    }
                }
            }
            avg?.let {
                Text(stringResource(R.string.sleep_avg, hm(it)), style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator({ (it / 480f).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 4.dp), color = areaColour(Area.SLEEP))
            }
            if (poorNight(s, now, zone)) Text(stringResource(if (s.activeFast != null) R.string.sleep_short_fast else R.string.sleep_short),
                color = LocalAccentText.current, style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.sleep_tap_map), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        }
    }
}

/**
 * The sleep map: one row per day for the last 14, each sleep piece (naps and day sleep too) drawn as a bar on the
 * whole day 00:00 → 24:00, then a line of hours slept,
 * green for 7 h or more, amber 6 to 7 h, red under 6 h; then the average and how regular the bedtimes were.
 */
@Composable
internal fun SleepMapDialog(s: AppState, now: Long, zone: ZoneId, onDismiss: () -> Unit) {
    val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val byNight = nights(s.sleeps, zone).associateBy { it.date }
    val days = chartDays(byNight.keys.minOrNull(), today, 14)
    val fmt = dayFmt()
    var editing by remember { mutableStateOf<Night?>(null) }
    var adding by remember { mutableStateOf(false) }
    if (editing != null || adding) SleepEditDialog(editing, { editing = null; adding = false })
    androidx.compose.ui.window.Dialog(onDismiss, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text("😴 " + stringResource(R.string.sleep_map), style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val recent = days.mapNotNull { byNight[it] }
                    if (recent.isEmpty()) Text(stringResource(R.string.sleep_none))
                    else {
                        // Hours slept per day (a sleep counts on the day you woke up); days without data are skipped.
                        val top = maxOf(12f, recent.maxOf { it.minutes } / 60f + 1f)
                        LineGraph(days.map { byNight[it]?.minutes?.div(60f) }, Modifier.fillMaxWidth().height(200.dp).padding(top = 8.dp), colour = areaColour(Area.SLEEP),
                            dot = { if (it >= 7f) Color(0xFF6BA368) else if (it >= 6f) Color(0xFFE0A93B) else Color(0xFFE8505B) }, ref = 7f, low = 0f, high = top,
                            yTicks = listOf(0f, 4f, 8f, 12f), yLabel = { "${it.toInt()} h" },
                            xLabels = listOf(0 to fmt.format(days.first()), days.size / 2 to fmt.format(days[days.size / 2]), days.lastIndex to fmt.format(days.last())).distinctBy { it.first },
                            pointLabel = { i, _ -> byNight[days[i]]!!.let { n -> "${fmt.format(n.date)}: ${fmtHm(n.minutes.toLong())}" } })
                        val avg = recent.map { it.minutes }.average().toInt()
                        Text(stringResource(R.string.sleep_map_avg, avg / 60, avg % 60, recent.size), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                        // Bedtime spread: minutes after 18:00 the night before, so midnight does not split the numbers.
                        val beds = recent.map { (it.bed - it.date.minusDays(1).atTime(18, 0).atZone(zone).toInstant().toEpochMilli()) / 60_000.0 }
                        val mean = beds.average()
                        val spread = kotlin.math.sqrt(beds.sumOf { (it - mean) * (it - mean) } / beds.size).toInt()
                        Text(stringResource(if (spread <= 30) R.string.sleep_regular else R.string.sleep_irregular, spread), style = MaterialTheme.typography.bodyMedium)
                        // Each night: bed and wake time of the main sleep, and the day's total.
                        Text(stringResource(R.string.sleep_tap_edit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        SevenAndAll(byNight.values.sortedByDescending { it.date }, stringResource(R.string.sleep_map), { fmt.format(it.date) }) { n ->
                        Row(Modifier.clickable { editing = n }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(fmt.format(n.date), Modifier.width(72.dp), style = MaterialTheme.typography.bodyMedium)
                            Text("${fmtClock(n.bed, zone)} – ${fmtClock(n.wake, zone)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            // The score as a small coloured badge, apart from the hours.
                            nightScore(s, n)?.let { q ->
                                Text("$q", Modifier.background(qualityColor(q), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                                    color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.width(16.dp))
                            }
                            Text(fmtHm(n.minutes.toLong()), fontWeight = FontWeight.SemiBold,
                                color = if (n.minutes >= 420) Color(0xFF6BA368) else if (n.minutes >= 360) Color(0xFFE0A93B) else Color(0xFFE8505B))
                        }
                        }
                    }
                    OutlinedButton({ adding = true }, Modifier.fillMaxWidth()) { Text("+ " + stringResource(R.string.sleep_add)) }
                    Text(stringResource(R.string.sleep_legend), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

/** Change a night's bed and wake time, or delete it ([night] null: add one). Your own nights win over Health Connect. */
@Composable
internal fun SleepEditDialog(night: Night?, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    var bed by remember { mutableStateOf(night?.bed ?: java.time.LocalDate.now(zone).minusDays(1).atTime(23, 0).atZone(zone).toInstant().toEpochMilli()) }
    var wake by remember { mutableStateOf(night?.wake ?: java.time.LocalDate.now(zone).atTime(7, 0).atZone(zone).toInstant().toEpochMilli().coerceAtMost(now)) }
    var pick by remember { mutableIntStateOf(0) } // 1 bed, 2 wake
    var error by remember { mutableStateOf<EditError?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val f = dateFmt("EEE d MMM, HH:mm")
    when (pick) {
        1 -> { TimeDialog(stringResource(R.string.sleep_bed), "", bed, { pick = 0 }, anyDate = true) { bed = it; pick = 0; error = null; null }; return }
        2 -> { TimeDialog(stringResource(R.string.sleep_wake), "", wake, { pick = 0 }, anyDate = true) { wake = it; pick = 0; error = null; null }; return }
    }
    if (confirmDelete && night != null) {
        AlertDialog({ confirmDelete = false }, title = { Text(stringResource(R.string.sleep_delete_q)) },
            confirmButton = { TextButton({ App.store.update { it.copy(sleeps = withoutNight(it.sleeps, night)) }; buzz(); onDismiss() }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(R.string.cancel)) } })
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (night == null) R.string.sleep_add else R.string.sleep_edit)) },
        text = {
            Column {
                for ((label, at, which) in listOf(Triple(R.string.sleep_bed, bed, 1), Triple(R.string.sleep_wake, wake, 2)))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
                            Text(f.format(Instant.ofEpochMilli(at).atZone(zone)))
                        }
                        TextButton({ pick = which }) { Text(stringResource(R.string.change)) }
                    }
                if (wake > bed) Text(fmtHm((wake - bed) / 60_000), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                error?.let { Text(stringResource(errorRes(it)), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
                Text(stringResource(R.string.sleep_own_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                if (night != null) TextButton({ confirmDelete = true }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton({
            error = nightError(bed, wake, System.currentTimeMillis())
            if (error == null) { App.store.update { it.copy(sleeps = withNight(it.sleeps, night, bed, wake)) }; buzz(50); onDismiss() }
        }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The sleep rating faces drawn (serious mode), worst to best. */
private val SLEEP_FACES = listOf(Icons.Rounded.SentimentVeryDissatisfied, Icons.Rounded.SentimentDissatisfied, Icons.Rounded.SentimentNeutral,
    Icons.Rounded.SentimentSatisfied, Icons.Rounded.SentimentVerySatisfied)

fun ringIcon(k: RingKind) = when (k) {
    RingKind.WORKOUT -> Icons.Rounded.FitnessCenter; RingKind.STAIRS -> Icons.Rounded.Stairs; RingKind.MED -> Icons.Rounded.Medication
    RingKind.HUNGER -> Icons.Rounded.SentimentDissatisfied; RingKind.GLUCOSE -> Icons.Rounded.Bloodtype; RingKind.MEAL -> Icons.Rounded.Restaurant
    RingKind.WATER -> Icons.Rounded.WaterDrop
}

/** Tapped a badge on the ring: what it is and when, with Open for its full page. */
@Composable
private fun RingEventDialog(s: AppState, e: RingEvent, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val w = s.workouts.firstOrNull { it.id == e.ref }
    val title = ringTitle(ctx, s, e)
    val detail = when (e.kind) {
        RingKind.WORKOUT -> w?.let { "${lengthText(it, 0)} · ~${kcal(it, metKg(s), 0)} kcal" }
        RingKind.STAIRS -> w?.let { "${flightsText(it.flights)} · ~${kcal(it, metKg(s), 0)} kcal" }
        RingKind.MED -> stringResource(R.string.med_taken)
        else -> null
    }
    AlertDialog(onDismissRequest = onDismiss,
        icon = { Icon(ringIcon(e.kind), null) },
        title = { Text(title.calmIf()) },
        text = { Text(fmtClock(e.at, zone) + (detail?.let { " · $it" } ?: "")) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.close)) } },
        confirmButton = { TextButton({ onDismiss(); onOpen() }) { Text(stringResource(R.string.ring_open)) } })
}

/** A ring badge in words: the workout's name, the medicine, "250 ml"... */
fun ringTitle(ctx: android.content.Context, s: AppState, e: RingEvent): String = when (e.kind) {
    RingKind.WORKOUT -> s.workouts.firstOrNull { it.id == e.ref }?.let { "${it.emoji.ifEmpty { activityEmoji(it.activity) }} ${workoutTitle(ctx, it)}".calmIf(s) } ?: ""
    RingKind.STAIRS -> ctx.getString(R.string.stairs_title)
    RingKind.MED -> s.meds.firstOrNull { it.id == e.ref }?.name ?: ctx.getString(R.string.med_title)
    RingKind.MEAL -> ctx.resources.getStringArray(R.array.meal_sizes)[s.meals.firstOrNull { it.id == e.ref }?.size ?: 1]
    RingKind.HUNGER -> ctx.getString(R.string.hungry)
    RingKind.WATER -> drinkGroup(s, e.ref).let { g -> if (g.size > 1) ctx.getString(R.string.drinks_n, g.size, g.sumOf { it.ml }) else "${g.firstOrNull()?.ml ?: 0} ml" }
    RingKind.GLUCOSE -> s.glucose.firstOrNull { it.id == e.ref }?.let { "${it.mgdl} mg/dL" } ?: ""
}
