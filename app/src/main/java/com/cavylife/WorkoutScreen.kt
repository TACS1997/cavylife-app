package com.cavylife

import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Surface
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.ZoneId
import kotlin.random.Random

/** The workout that just finished: its summary shows on the Exercise tab. */
val finishedWorkout = mutableStateOf<Long?>(null)

fun fmtTimer(ms: Long): String {
    val sec = (ms / 1000).coerceAtLeast(0)
    return if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60) else "%d:%02d".format(sec / 60, sec % 60)
}

private fun edit(f: (Workout) -> Workout) = App.store.update { updateActive(it, f) }
private fun editStep(i: Int, f: (Step) -> Step) = edit { w -> w.copy(steps = w.steps.mapIndexed { j, st -> if (j == i) f(st) else st }) }

/** Beep + buzz when the rest is over and the app is open (the notification does it otherwise). */
fun restAlert(ctx: Context) {
    val st = App.store.state.value.settings
    if (st.restSound) Sounds.rest(ctx, App.store.state.value.restTone())
    if (st.restVibrate) runCatching { ctx.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), -1)) }
}

@Composable
fun WorkoutScreen(s: AppState, w: Workout, modifier: Modifier) {
    val ctx = LocalContext.current
    val now = rememberNow()
    val zone = ZoneId.systemDefault()
    val look = cavyLook(s, now, zone).copy(headband = true)
    var partyUntil by remember { mutableLongStateOf(0L) }
    var discard by remember { mutableStateOf(false) }
    var askFinish by remember { mutableStateOf(false) }
    var askEnd by remember { mutableStateOf(false) }
    var askBack by remember { mutableStateOf(false) }
    var askMore by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    // A new exercise on screen: back to the top so its photo and name show first.
    LaunchedEffect(w.current) { scroll.animateScrollTo(0) }
    val party = now < partyUntil
    val lead by Link.hostLeads.collectAsState()
    val linkStatus by Link.status.collectAsState()
    val locked = lead && linkStatus != Link.Status.OFF && Link.locked() // two phones, the host leads: only my own sets here
    // Back: previous exercise, then leave to Home (the workout keeps running).
    // Couples: back undoes one person at a time (partner -> me -> the set before -> the exercise before), then leaves.
    androidx.activity.compose.BackHandler {
        val couples = w.activity == Activity.WEIGHTS && w.partner != null && !locked
        if (couples) couplesBack(App.store.state.value)?.let { App.store.replace(it); viewOther.value = null } ?: run { openTab.value = Tab.HOME }
        else if (w.activity == Activity.WEIGHTS && w.current > 0) edit { it.copy(current = it.current - 1) } else openTab.value = Tab.HOME
    }

    var join by remember { mutableStateOf(false) } // someone joins this workout part-way
    if (join) TrainTogetherDialog(s, null, joining = true) { join = false }

    fun finish() {
        val at = System.currentTimeMillis()
        App.store.update { finishWorkout(it, at) }
        finishedWorkout.value = w.id
    }

    // Couples, the partner's side on screen: the whole screen takes the palette's third colour and a bar says whose side it is.
    // Couples: whose side is on screen follows the turn (their turn = exactly as if you tapped their name); tapping a name still switches.
    LaunchedEffect(w.id, w.pTurn, w.current) {
        if (w.partner != null && w.activity == Activity.WEIGHTS) {
            val st = w.steps.getOrNull(w.current)
            viewOther.value = if (w.pTurn && st != null && !st.isTogether() && st.pSets.isNotEmpty()) w.id else null
        }
    }
    val theirSide = w.partner != null && viewOther.value == w.id
    Box(modifier.then(if (theirSide) Modifier.background(androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.tertiary, 0.16f)) else Modifier)) {
        // Gym workouts fit the screen (no scrolling): the photo takes what is left. Other activities still scroll.
        val weights = w.activity == Activity.WEIGHTS
        Column(Modifier.fillMaxSize().then(if (weights) Modifier else Modifier.verticalScroll(scroll)).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(activityName(ctx, w), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Text(fmtTimer(now - w.start), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
                if (weights) {
                    Box {
                        var menu by remember { mutableStateOf(false) }
                        IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        DropdownMenu(menu, { menu = false }) {
                            // This exercise first, then the workout. Every option of the screen lives here.
                            // While it asks how the last set went, the exercise on screen is the one just done, not the next.
                            val ci = (effortPending(s, w, now)?.step ?: w.current).coerceIn(0, (w.steps.size - 1).coerceAtLeast(0))
                            w.steps.getOrNull(ci)?.let { st ->
                                DropdownMenuItem({ Text(stringResource(R.string.how_to)) }, { menu = false; exAction.value = "info" }, leadingIcon = { Icon(Icons.Rounded.Info, null) })
                                DropdownMenuItem({ Text(stringResource(R.string.exh_title)) }, { menu = false; exAction.value = "history" }, leadingIcon = { Icon(Icons.Rounded.History, null) })
                                DropdownMenuItem({ Text(stringResource(R.string.exh_note)) }, { menu = false; exAction.value = "note" }, leadingIcon = { Icon(Icons.Rounded.EditNote, null) })
                                val fav = st.exId in s.settings.favs
                                DropdownMenuItem({ Text(stringResource(R.string.favourite)) }, {
                                    menu = false
                                    App.store.update { it.copy(settings = it.settings.copy(favs = if (fav) it.settings.favs - st.exId else it.settings.favs + st.exId)) }
                                }, leadingIcon = { Icon(if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, null) })
                                // Machine weight stack: tap to go 10 lb → 15 lb → no stack; weights then snap to real pins.
                                ExDb.byId(ctx, st.exId)?.takeIf { !st.timed && (it.equipment == "machine" || it.equipment == "cable") }?.let { ex ->
                                    val sk = stackOf(ex, s.settings)
                                    DropdownMenuItem({ Text(stringResource(R.string.stack_menu, if (sk == 0) stringResource(R.string.stack_none) else stringResource(R.string.stack_lb, sk))) }, {
                                        val nx = when (sk) { 10 -> 15; 15 -> 0; else -> 10 }
                                        App.store.update { restack(it, ex.id, nx) }
                                    }, leadingIcon = { Icon(Icons.Rounded.FitnessCenter, null) })
                                }
                                if (!locked) DropdownMenuItem({ Text(stringResource(R.string.swap)) }, { menu = false; exAction.value = "swap" }, leadingIcon = { Icon(Icons.Rounded.SwapHoriz, null) })
                                if (w.partner != null && st.kind == "main" && !locked) DropdownMenuItem({ Text(stringResource(R.string.cp_together)) },
                                    { menu = false; App.store.update { setTogether(it, ci, !st.isTogether()) } },
                                    leadingIcon = { Icon(Icons.Rounded.Groups, null) }, trailingIcon = { Checkbox(st.isTogether(), null) })
                                if (!locked) DropdownMenuItem({ Text(stringResource(R.string.remove_exercise), color = MaterialTheme.colorScheme.error) }, { menu = false; exAction.value = "remove" },
                                    leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) })
                                HorizontalDivider()
                            }
                            if (w.partner == null && s.has(Module.COUPLES)) DropdownMenuItem({ Text(stringResource(R.string.train_together)) }, { menu = false; join = true }, leadingIcon = { Icon(Icons.Rounded.Groups, null) })
                            if (!locked) DropdownMenuItem({ Text(stringResource(R.string.add_exercise)) }, { menu = false; addingEx.value = true }, leadingIcon = { Icon(Icons.Rounded.Add, null) })
                            DropdownMenuItem({ Text(stringResource(R.string.library)) }, { menu = false; libraryOpen.value = true }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.MenuBook, null) })
                            if (Link.linked(w) && Link.host) DropdownMenuItem({ Text(stringResource(R.string.tp_partner_edits)) }, { menu = false; Link.setLead(!lead) },
                                trailingIcon = { Checkbox(!lead, { menu = false; Link.setLead(!lead) }) })
                            if (Link.linked(w)) DropdownMenuItem({ Text(stringResource(R.string.tp_stop)) }, { menu = false; Link.stop() })
                            DropdownMenuItem({ Text(stringResource(R.string.discard_workout), color = MaterialTheme.colorScheme.error) }, { menu = false; discard = true })
                        }
                    }
                }
                FilledTonalButton({ if (w.steps.any { st -> st.sets.any { !it.done } }) askFinish = true else finish() }) { Text(stringResource(R.string.finish)) }
            }
            LinkBanner(w)
            if (theirSide) s.partners.firstOrNull { it.id == w.partner }?.let { pp ->
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CavyView(partnerLook(s, pp), Modifier.size(40.dp), bubble = false)
                        Text(stringResource(R.string.cp_their_side, pp.name), Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton({ viewOther.value = null }) { Text(stringResource(R.string.cp_back_to_me)) }
                    }
                }
            }
            if (w.activity != Activity.WEIGHTS) {
                CavyMoveView(look.copy(trophy = party), w.move?.let { runCatching { Move.valueOf(it) }.getOrNull() } ?: moveFor(w.activity), Modifier.fillMaxWidth(), fast = w.activity == Activity.RUN,
                    periodMs = if (w.activity == Activity.RUN || w.activity == Activity.HIIT) 900 else 1600)
                Text(fmtTimer(now - w.start), fontSize = 56.sp, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.kcal_so_far, kcal(w, metKg(s), now)), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            } else StrengthPanel(s, w, look.copy(trophy = party), now, locked, Modifier.weight(1f), { partyUntil = System.currentTimeMillis() + 2_000 }) {
                // The last set of the last exercise: all done → ask to end; sets left earlier → offer to go back to them.
                val nw = App.store.state.value.activeWorkout
                // A free workout (started empty, not from a plan): ask what comes next instead of ending.
                if (nw != null && nw.focus == null && nw.planDay == null && nw.steps.all { st -> st.sets.all { it.done } }) askMore = true
                else if (nw != null && nw.steps.all { st -> st.sets.all { it.done } }) askEnd = true else askBack = true
            }
            if (w.activity != Activity.WEIGHTS) TextButton({ discard = true }) { Text(stringResource(R.string.discard_workout), color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(if (s.restUntil > now) 180.dp else 0.dp)) // room above the rest card (the photo shrinks for it)
        }
        if (s.restUntil > now) RestOverlay(s, w, look, now, Modifier.align(Alignment.BottomCenter))
        if (party) Confetti(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { partyUntil = 0 } })
    }
    if (askFinish) AlertDialog(
        onDismissRequest = { askFinish = false },
        title = { Text(stringResource(R.string.finish_q)) },
        text = { Text(stringResource(R.string.finish_undone, w.steps.sumOf { st -> st.sets.count { !it.done } })) },
        confirmButton = { TextButton({ askFinish = false; finish() }) { Text(stringResource(R.string.finish)) } },
        dismissButton = { TextButton({ askFinish = false }) { Text(stringResource(R.string.keep_going_btn)) } },
    )
    if (askEnd) AlertDialog(
        onDismissRequest = { askEnd = false },
        title = { Text(stringResource(R.string.end_all_done_q)) },
        text = { Text(stringResource(R.string.end_all_done_text)) },
        confirmButton = { TextButton({ askEnd = false; finish() }) { Text(stringResource(R.string.finish)) } },
        dismissButton = { TextButton({ askEnd = false }) { Text(stringResource(R.string.not_yet)) } },
    )
    if (askBack) {
        val back = w.steps.indexOfFirst { st -> st.sets.any { !it.done } }.coerceAtLeast(0)
        val name = w.steps.getOrNull(back)?.let { ExDb.byId(LocalContext.current, it.exId) }?.let { ExDb.name(LocalContext.current, it) } ?: ""
        AlertDialog(
            onDismissRequest = { askBack = false },
            title = { Text(stringResource(R.string.go_back_q)) },
            text = { Text(stringResource(R.string.go_back_text, w.steps.sumOf { st -> st.sets.count { !it.done } }, name)) },
            // The pending "how was that set?" pins the screen to the last exercise: drop it so the jump shows at once.
            confirmButton = { TextButton({ askBack = false; lastTicked.value = null; edit { it.copy(current = back) } }) { Text(stringResource(R.string.go_back)) } },
            dismissButton = { TextButton({ askBack = false; finish() }) { Text(stringResource(R.string.finish)) } },
        )
    }
    if (askMore) AlertDialog(
        onDismissRequest = { askMore = false },
        title = { Text(stringResource(R.string.more_q)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ askMore = false; addingEx.value = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.add_exercise)) }
                OutlinedButton({
                    askMore = false
                    edit { x -> x.copy(steps = x.steps.mapIndexed { k, st -> if (k != x.steps.lastIndex) st else st.copy(sets = st.sets + st.sets.last().again()) }, current = x.steps.lastIndex) }
                }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.one_more_set)) }
            }
        },
        confirmButton = { TextButton({ askMore = false; finish() }) { Text(stringResource(R.string.finish)) } },
    )
    if (discard) AlertDialog(
        onDismissRequest = { discard = false },
        title = { Text(stringResource(R.string.discard_workout)) },
        text = { Text(stringResource(R.string.discard_text)) },
        confirmButton = { TextButton({ App.store.update { cancelWorkout(it) }; discard = false }) { Text(stringResource(R.string.discard), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ discard = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** "Add exercise" asked from the header menu. */
private val addingEx = mutableStateOf(false)
/** Couples: the workout whose partner's side is on screen (tap their name in the turn banner; your own comes back). */
val viewOther = mutableStateOf<Long?>(null)
/** The set just ticked (for the effort tap and the rest kept per exercise on the rest card). */
data class Ticked(val workout: Long, val step: Int, val set: Int, val mine: Boolean)
val lastTicked = mutableStateOf<Ticked?>(null)
/** This exercise's option picked in the header menu: "info", "swap" or "remove". */
private val exAction = mutableStateOf<String?>(null)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun StrengthPanel(s: AppState, w: Workout, look: CavyLook, now: Long, locked: Boolean, modifier: Modifier, onPr: () -> Unit, onLastSet: () -> Unit) {
    val ctx = LocalContext.current
    val swapping = exAction.value == "swap"
    val info = exAction.value == "info"
    val removing = exAction.value == "remove"
    // Short phones, or two set cards (together): smaller set cards so everything still fits.
    val tight = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 780
    val resting = s.restUntil > now // the rest card needs room too
    var busy by remember { mutableStateOf(false) } // machine taken right now: swap for today
    var machineSeen by remember(w.id) { mutableStateOf(setOf<Int>()) } // exercises whose new machine was already shown
    val place = s.places.firstOrNull { it.id == s.settings.lastPlace } ?: Place(0, "", GEAR.toSet())
    var confirmTick by remember { mutableStateOf<Int?>(null) }
    var dropSet by remember { mutableStateOf<Int?>(null) } // set index asked to remove
    var askNext by remember { mutableStateOf(false) }
    val p = s.profile
    val finished = s.workouts.filter { it.end != null }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (w.steps.isEmpty()) {
        CavyMoveView(look, Move.PUSH, Modifier.fillMaxWidth(0.6f))
        Text(stringResource(R.string.add_first_exercise), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Button({ addingEx.value = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.add_exercise)) }
    } else {
        // Asking how the last set went: that exercise stays behind the question; the next one comes after.
        val i = (effortPending(s, w, now)?.step ?: w.current).coerceIn(0, w.steps.lastIndex)
        val st = w.steps[i]
        val e = ExDb.byId(ctx, st.exId)
        // Next with sets left asks first; the same rules for the buttons and for swiping.
        fun next() { if (i < w.steps.lastIndex) { if (st.sets.any { !it.done }) askNext = true else edit { it.copy(current = i + 1) } } }
        fun prev() {
            if (w.partner != null) couplesBack(App.store.state.value)?.let { App.store.replace(it); viewOther.value = null } // couples: undo one step
            else if (i > 0) edit { it.copy(current = i - 1) }
        }
        if (w.partner != null) TurnBanner(s, w, look)
        // Where you are in the workout: one segment per exercise (done ones filled), arrows to move.
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(::prev, enabled = (i > 0 || w.partner != null) && !locked) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.previous)) }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (k in w.steps.indices) Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(when {
                    k == i -> MaterialTheme.colorScheme.primary
                    w.steps[k].sets.isNotEmpty() && w.steps[k].sets.all { it.done } -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }))
            }
            Text("${i + 1} / ${w.steps.size}", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.labelLarge)
            IconButton(::next, enabled = i < w.steps.lastIndex && !locked) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next)) }
        }
        if (askNext) AlertDialog(
            onDismissRequest = { askNext = false },
            title = { Text(stringResource(R.string.next_q)) },
            text = { Text(stringResource(R.string.next_undone, st.sets.count { !it.done })) },
            confirmButton = { TextButton({ askNext = false; edit { it.copy(current = i + 1) } }) { Text(stringResource(R.string.next)) } },
            dismissButton = { TextButton({ askNext = false }) { Text(stringResource(R.string.stay)) } },
        )
        var drag by remember { mutableStateOf(0f) }
        val swipe = if (locked) Modifier else Modifier.pointerInput(i, w.steps.size) {
            detectHorizontalDragGestures(onDragStart = { drag = 0f }, onDragEnd = {
                if (drag < -size.width / 4f) next() else if (drag > size.width / 4f) prev()
            }) { _, dx -> drag += dx }
        }
        // The exercise slides in slowly when it changes.
        androidx.compose.animation.AnimatedContent(i, swipe.weight(1f), label = "exercise", transitionSpec = { slideFade(targetState > initialState, 500) }) { i ->
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val st = w.steps.getOrNull(i) ?: return@Column
        val e = ExDb.byId(ctx, st.exId)
        // A different machine from the exercise before, nothing done yet: show the machine first, with Busy / Not here.
        val gearHere = e?.let { machinesOf(it) }.orEmpty()
        val gearBefore = w.steps.getOrNull(i - 1)?.let { ExDb.byId(ctx, it.exId) }?.let { machinesOf(it) }
        if (e != null && !locked && gearHere.isNotEmpty() && gearBefore != null && gearHere != gearBefore && st.sets.none { it.done } && i !in machineSeen) {
            Text(stringResource(R.string.next_machine), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(gearHere.joinToString(" + ") { gearName(ctx, it) }, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            ExPhoto(e, Modifier.weight(1f, fill = false).heightIn(max = 260.dp).fillMaxWidth())
            Text(ExDb.name(ctx, e), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Button({ machineSeen = machineSeen + i }, Modifier.fillMaxWidth().height(56.dp)) { Text(stringResource(R.string.machine_ready)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ machineSeen = machineSeen + i; busy = true }, Modifier.weight(1f)) { Text(stringResource(R.string.machine_busy_short), maxLines = 2, textAlign = TextAlign.Center) }
                OutlinedButton({
                    // Not at this place: it leaves the place's gear (no more plans with it here), then pick another exercise.
                    if (place.id != 0L) App.store.update { x -> x.copy(places = x.places.map { if (it.id == place.id) it.copy(equipment = it.equipment - gearHere) else it }) }
                    machineSeen = machineSeen + i; busy = true
                }, Modifier.weight(1f)) { Text(stringResource(R.string.machine_not_here), maxLines = 2, textAlign = TextAlign.Center) }
            }
            return@Column
        }
        if (e != null) {
            // The photo takes the space the rest leaves (up to 220 dp): the screen never needs scrolling.
            var bigPhoto by remember { mutableStateOf(false) }
            if (bigPhoto) PhotoViewer(e) { bigPhoto = false }
            var squeezed by remember { mutableStateOf(false) } // too little room left for the photo to be seen or tapped
            val seen = with(androidx.compose.ui.platform.LocalDensity.current) { 60.dp.roundToPx() }
            BoxWithConstraints(Modifier.weight(1f, fill = false).heightIn(max = 220.dp).fillMaxWidth().onSizeChanged { squeezed = it.height < seen }) {
                ExPhoto(e, Modifier.fillMaxSize())
                // The cavy (or the partner's, on their turn) does the move in the photo's corner.
                if (maxHeight > 60.dp) ExCavyView(s.partners.firstOrNull { it.id == w.partner && viewOther.value == w.id }?.let { partnerLook(s, it) } ?: look, e,
                    Modifier.size(minOf(84.dp, maxHeight * 0.6f)).align(Alignment.BottomEnd))
                val tag = when (st.kind) { "warmup" -> stringResource(R.string.warm_up); "cooldown" -> stringResource(R.string.cool_down); "cardio" -> stringResource(R.string.cardio_part); else -> null }
                    ?: st.group?.let { g -> stringResource(R.string.superset_n, g) }
                tag?.let { Surface(Modifier.padding(8.dp).align(Alignment.TopStart), shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(it, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
                } }
            }
            // Tap the name: this exercise's history. Its note (seat height, grip...) right under it.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ExDb.name(ctx, e), Modifier.weight(1f).clickable { exAction.value = "history" }, style = MaterialTheme.typography.titleLarge, maxLines = if (tight || resting) 1 else 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                if (squeezed) IconButton({ bigPhoto = true }) { Icon(Icons.Rounded.Image, stringResource(R.string.ex_photo_open), tint = MaterialTheme.colorScheme.primary) }
            }
            s.settings.exNotes[e.id]?.takeIf { it.isNotBlank() }?.let { note ->
                Text("📝 $note".calmIf(), Modifier.clickable { exAction.value = "note" }, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            if (exAction.value == "history") ExerciseHistoryPage(s, e) { exAction.value = null }
            if (exAction.value == "note") ExerciseNoteDialog(s, e.id) { exAction.value = null }
            // Last time / try today are mine: hidden on the partner's turn.
            val last = lastSets(finished, e.id).takeIf { st.kind == "main" && !(w.partner != null && viewOther.value == w.id) }
            if (last != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.last_time, last.joinToString("  ") { setText(it, st.timed) }), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                val sug = suggestion(last, st.repsLo, st.repsHi, st.timed, increment(e), stackOf(e, s.settings))
                AssistChip({ editStep(i) { x -> x.copy(sets = x.sets.map { if (it.done || it.warm) it else sug }) } },
                    { Text(stringResource(R.string.try_today, setText(sug, st.timed)), maxLines = 1) }, Modifier.padding(start = 8.dp))
            }
            // How to do it (from the ⋮ menu): everything that used to sit under the name.
            if (info) AlertDialog(
                onDismissRequest = { exAction.value = null },
                title = { Text(ExDb.name(ctx, e)) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${e.primary.joinToString { muscleName(ctx, it) }} · ${equipmentName(ctx, e)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(if (st.timed) stringResource(R.string.target_secs, st.repsLo) else stringResource(R.string.target_reps, st.repsLo, st.repsHi), fontWeight = FontWeight.SemiBold)
                        bodyShare(e)?.let { share ->
                            val bw = currentKg(s)
                            Text(stringResource(R.string.body_share, (share * 100).toInt(), fmtKg(bw), fmtW(Math.round(bw * share).toDouble())), style = MaterialTheme.typography.bodySmall)
                        }
                        if (st.group != null) Text(stringResource(R.string.superset_hint), style = MaterialTheme.typography.bodySmall)
                        if (st.sets.any { it.warm }) Text(stringResource(R.string.warm_sets_hint), style = MaterialTheme.typography.bodySmall)
                        Steps(e, MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = { TextButton({ exAction.value = null }) { Text(stringResource(R.string.close)) } },
            )
        }
        // Couples: whose side is on screen (tap the partner's name in the banner for theirs, your own to come back).
        val other = w.partner != null && viewOther.value == w.id
        val partnerP = s.partners.firstOrNull { it.id == w.partner }
        // Treadmill walk / jog / run: a speed on the set card, suggested from level and build, remembered when changed.
        val pace = e?.let { treadmillPace(it.name) }
        fun speedFor(x: SetLog, mine: Boolean): Double? = pace?.let { pc ->
            x.speed.takeIf { it > 0 } ?: (if (mine) s.settings.speeds[st.exId] else null)
                ?: if (mine) treadmillSpeed(pc, p?.experience ?: Experience.SOME, p?.heightCm, currentKg(s).takeIf { it > 0 })
                else treadmillSpeed(pc, partnerP?.experience ?: Experience.SOME, null, partnerP?.kg)
        }
        fun setSpeed(j: Int, mine: Boolean, v: Double) {
            editStep(i) { x -> if (mine) x.copy(sets = x.sets.mapIndexed { k, o -> if (k == j) o.copy(speed = v) else o })
                else x.copy(pSets = x.pSets.mapIndexed { k, o -> if (k == j) o.copy(speed = v) else o }) }
            if (mine) App.store.update { it.copy(settings = it.settings.copy(speeds = it.settings.speeds + (st.exId to v))) }
        }
        fun tick(j: Int) {
            val set = st.sets[j]
            if (!w.pTurn && !set.done && !set.warm && st.kind == "main" && isPr(finished, st.exId, set)) onPr()
            // The speed shown is the speed done: keep it on the set.
            if (pace != null) editStep(i) { x -> x.copy(sets = x.sets.mapIndexed { k, o -> if (k == j && o.speed == 0.0) o.copy(speed = speedFor(o, true) ?: 0.0) else o },
                pSets = x.pSets.mapIndexed { k, o -> if (k == j && o.speed == 0.0) o.copy(speed = speedFor(o, false) ?: 0.0) else o }) }
            lastTicked.value = Ticked(w.id, i, j, mine = !w.pTurn || st.isTogether())
            // Couples: my Done hands the turn to the partner; theirs starts the rest.
            App.store.update { if (it.activeWorkout?.partner != null) tickCouples(it, i, j, System.currentTimeMillis()) else tickSet(it, i, j, System.currentTimeMillis()) }
            buzz()
            val nw = App.store.state.value.activeWorkout
            if (nw != null && i == nw.steps.lastIndex && nw.steps[i].sets.all { it.done } && nw.steps[i].pSets.all { it.done }) onLastSet()
        }
        // One set at a time: a pill for every set (✓ done), the current one big. Tap a pill to see or change that set.
        var picked by remember(i) { mutableStateOf<Int?>(null) }
        val pCur = st.pSets.indexOfFirst { !it.done }.takeIf { it >= 0 } ?: st.pSets.lastIndex
        val cur = (picked ?: if (other && !w.pTurn) pCur else if (w.partner != null) couplesSet(st, w.pTurn, w.pFirst) else st.sets.indexOfFirst { !it.done }.takeIf { it >= 0 } ?: st.sets.lastIndex)
            .coerceIn(0, st.sets.lastIndex.coerceAtLeast(0))
        val shown = if (other && st.pSets.size == st.sets.size) st.pSets else st.sets
        if (st.sets.isNotEmpty()) {
            // A superset goes back and forth: only this round's set, and what comes after it.
            val pair = st.group?.let { g -> listOf(i + 1, i - 1).firstOrNull { w.steps.getOrNull(it)?.group == g } }
            @Composable fun lessMore() {
                if (!locked) lastUndone(st)?.let { j -> IconButton({ dropSet = j }) { Icon(Icons.Rounded.Remove, stringResource(R.string.remove_set)) } }
                if (!locked) IconButton({ editStep(i) { x -> x.copy(sets = x.sets + (x.sets.lastOrNull()?.again() ?: SetLog(x.repsLo))) }; picked = null }) { Icon(Icons.Rounded.Add, stringResource(R.string.add_set)) }
            }
            if (pair != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (shown[cur].warm) stringResource(R.string.ss_warm, st.group!!) else stringResource(R.string.ss_now, st.group!!, shown.take(cur + 1).count { !it.warm }, shown.count { !it.warm }),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val other = w.steps[pair]
                    if (other.sets.any { !it.done }) ExDb.byId(ctx, other.exId)?.let { o -> Text(stringResource(if (pair > i) R.string.ss_next else R.string.ss_back, ExDb.name(ctx, o)),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                }
                // Done moved on to the other exercise: a tap by mistake can still be taken back (couples: the back arrow does it).
                val last = st.sets.indexOfLast { it.done }
                if (last >= 0 && w.partner == null) IconButton({ App.store.update { tickSet(it, i, last, System.currentTimeMillis()) } }) { Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.ss_undo)) }
                lessMore()
            } else {
            // The current set stays in view at the right, with the done ones before it (unless you scroll yourself).
            val pills = rememberScrollState()
            val rights = remember(i) { mutableStateMapOf<Int, Int>() }
            val curRight = rights[cur]
            LaunchedEffect(cur, curRight, pills.viewportSize) {
                if (curRight != null && pills.viewportSize > 0) pills.animateScrollTo((curRight - pills.viewportSize).coerceIn(0, pills.maxValue))
            }
            ScrollRow(state = pills) {
                var n = 0
                // Each set as a pill with its numbers (W = warm-up), ✓ once done; tap one to see or change it.
                for ((j, set) in shown.withIndex()) {
                    if (!set.warm) n++
                    val now = j == cur
                    Surface(Modifier.heightIn(min = 40.dp).onGloballyPositioned { c -> rights[j] = (c.positionInParent().x + c.size.width).toInt() }
                        .combinedClickable(onLongClick = { if (!locked && !set.done && st.sets.size > 1) dropSet = j }) { picked = j }, shape = CircleShape, color = when {
                        now -> MaterialTheme.colorScheme.primary
                        set.done -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }, contentColor = if (now) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (set.done) Icon(Icons.Rounded.Check, null, Modifier.padding(end = 4.dp).size(16.dp))
                            Text((if (set.warm) "W · " else "$n · ") + if (set.skipped()) "–" else setText(set, st.timed), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                if (!locked) IconButton({ editStep(i) { x -> x.copy(sets = x.sets + (x.sets.lastOrNull()?.again() ?: SetLog(x.repsLo))) }; picked = null }) {
                    Icon(Icons.Rounded.Add, stringResource(R.string.add_set))
                }
                // Takes off the last set still to do (long-press a set pill to pick another).
                if (!locked) lastUndone(st)?.let { j -> IconButton({ dropSet = j }) { Icon(Icons.Rounded.Remove, stringResource(R.string.remove_set)) } }
            }
            }
            val you = stringResource(R.string.cp_you)
            val them = partnerP?.name ?: ""
            // Together: the other person's numbers small above, the one on screen big below (one Done ticks both).
            if (w.partner != null && st.isTogether() && st.pSets.getOrNull(cur) != null) {
                val topMine = other
                val ts = if (topMine) st.sets[cur] else st.pSets[cur]
                BigSet(if (topMine) you else them, ts, st.timed, st.kind != "warmup", e?.let { bodyShare(it) } != null,
                    { v -> editStep(i) { x -> if (topMine) x.copy(sets = withSet(x.sets, cur, v)) else x.copy(pSets = withSet(x.pSets, cur, v)) } },
                    stack = e?.takeIf { !st.timed }?.let { stackOf(it, s.settings) } ?: 0, onTick = null, compact = true, speed = speedFor(ts, topMine), onSpeed = { setSpeed(cur, topMine, it) })
            }
            // Couples: the partner's side (their turn, or you switched to them): their own set and weights on the big card.
            val theirs = w.partner != null && st.pSets.getOrNull(cur) != null && other
            val set = if (theirs) st.pSets[cur] else st.sets[cur]
            val who = if (w.partner == null) "" else if (theirs) them else you
            // Their Done only on their turn (or together); with two phones, only when you may change their sets.
            val canTick = !(theirs && locked) && (w.partner == null || st.isTogether() || theirs == w.pTurn)
            // The record to beat, on my own set still to do; the button leaves once this set (or one before it) beats it.
            val rec = remember(s.workouts, st.exId) { records(s.workouts.filter { it.end != null }).firstOrNull { it.exId == st.exId }?.set }
            if (rec != null && !resting && !other && st.kind == "main" && !set.done && !set.warm && !better(set, rec) && st.sets.none { it.done && !it.warm && better(it, rec) })
                AssistChip({ editStep(i) { x -> x.copy(sets = x.sets.mapIndexed { k, o -> if (k == cur) o.copy(reps = beat(rec, st.timed).reps, kg = rec.kg) else o }) } },
                    { Text(stringResource(R.string.record_try, setText(rec, st.timed)).calmIf(), Modifier.padding(vertical = 6.dp), maxLines = 2) }, Modifier.fillMaxWidth())
            BigSet(who,
                set, st.timed, st.kind != "warmup", e?.let { bodyShare(it) } != null, { v ->
                    if (theirs) { editStep(i) { x -> x.copy(pSets = withSet(x.pSets, cur, v)) }; return@BigSet }
                    editStep(i) { x -> x.copy(sets = withSet(x.sets, cur, v)) }
                    // Remember a changed working weight for next time.
                    if (v.kg != set.kg && !set.warm) App.store.update { it.copy(settings = it.settings.copy(exWeights = it.settings.exWeights + (st.exId to v.kg))) }
                }, stack = e?.takeIf { !st.timed }?.let { stackOf(it, s.settings) } ?: 0, onTick = if (!canTick) null else ({
                // During rest: ask before ticking another set.
                if (!set.done && s.restUntil > System.currentTimeMillis()) confirmTick = cur else { tick(cur); picked = null }
            }), compact = tight || resting || (w.partner != null && st.isTogether()), far = e?.category == "cardio", speed = speedFor(set, !theirs), onSpeed = { setSpeed(cur, !theirs, it) },
                plates = if (e?.equipment == "barbell" && !st.timed) platesText(set.kg) else null)
        }
        dropSet?.let { j ->
            AlertDialog(
                onDismissRequest = { dropSet = null },
                title = { Text(stringResource(R.string.remove_set_q)) },
                text = { st.sets.getOrNull(j)?.let { Text(setText(it, st.timed)) } },
                confirmButton = { TextButton({ editStep(i) { x -> withoutSet(x, j) }; picked = null; dropSet = null }) { Text(stringResource(R.string.remove_set), color = MaterialTheme.colorScheme.error) } },
                dismissButton = { TextButton({ dropSet = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
        confirmTick?.let { j ->
            AlertDialog(
                onDismissRequest = { confirmTick = null },
                title = { Text(stringResource(R.string.end_rest_q)) },
                text = { Text(stringResource(R.string.end_rest_text)) },
                confirmButton = { TextButton({ App.store.update { it.copy(restUntil = 0) }; tick(j); confirmTick = null; picked = null }) { Text(stringResource(R.string.end_rest)) } },
                dismissButton = { TextButton({ confirmTick = null }) { Text(stringResource(R.string.keep_resting)) } },
            )
        }
        }
        }
        fun removeStep() {
            // The next exercise takes this place; its machine card shows if its machine differs from the one before.
            machineSeen = machineSeen.filter { it < i }.toSet() + machineSeen.filter { it > i }.map { it - 1 }
            edit { x -> x.copy(steps = x.steps.filterIndexed { k, _ -> k != i }, current = i.coerceAtMost(x.steps.lastIndex - 1).coerceAtLeast(0)) }
        }
        // Remove: ask why. No machine here → take it off this place's equipment; busy now → swap just for today; or just remove.
        if (removing && e != null) AlertDialog(
            onDismissRequest = { exAction.value = null },
            title = { Text(stringResource(R.string.remove_q)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(ExDb.name(ctx, e), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.no_machine_q))
                    val gear = gearFor(e).flatten().filter { it != "body" }.distinct()
                    var pick by remember { mutableStateOf(gear.toSet().takeIf { gear.size == 1 } ?: emptySet()) }
                    if (gear.isNotEmpty() && place.id != 0L) {
                        if (gear.size > 1) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (g in gear) ManyChip(g in pick, { pick = if (g in pick) pick - g else pick + g }, { Text(gearName(ctx, g)) })
                        }
                        FilledTonalButton({
                            App.store.update { st -> st.copy(places = st.places.map { if (it.id == place.id) it.copy(equipment = it.equipment - pick) else it }) }
                            exAction.value = null; removeStep()
                        }, Modifier.fillMaxWidth(), enabled = pick.isNotEmpty()) { Text(stringResource(R.string.not_at_place, placeName(ctx, place))) }
                    }
                    FilledTonalButton({ exAction.value = null; busy = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.machine_busy)) }
                    OutlinedButton({ exAction.value = null; removeStep() }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.just_remove), color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = { TextButton({ exAction.value = null }) { Text(stringResource(R.string.cancel)) } },
        )
        // The lists are built once per exercise: this screen redraws every second, and rebuilding them over the whole library made picking lag.
        if (busy && e != null && p != null) ExercisePicker(remember(e.id) { swapOptions(ExDb.all(ctx), e, place.equipment, s.settings.hidden) }, { busy = false }, surprise = true,
            others = remember(e.id) { usable(ExDb.all(ctx), place.equipment, s.settings.hidden).filter { it.id != e.id } }) { n ->
            editStep(i) { stepFor(n, p.mainGoal, p.experience, finished, Feel.NORMAL, currentKg(s), s.settings.exWeights).copy(group = st.group, kind = st.kind) }; busy = false
        }
        if (swapping && e != null && p != null) ChangeExercise(s, e, place.equipment, { exAction.value = null }) { n ->
            editStep(i) { stepFor(n, p.mainGoal, p.experience, finished, Feel.NORMAL, currentKg(s), s.settings.exWeights).copy(group = st.group, kind = st.kind) }; exAction.value = null
        }
    }
    }
    if (addingEx.value) ExercisePicker(remember { ExDb.all(ctx).let { all -> usable(all, place.equipment, s.settings.hidden) + all.filter { it.category == "cardio" && gearOk(it, place.equipment) } } }, { addingEx.value = false }) { n ->
        addToWorkout(s, n); addingEx.value = false
    }
}

/** Adds [e] at the end of the running workout and shows it. */
fun addToWorkout(s: AppState, e: Ex) {
    val p = s.profile
    val step = stepFor(e, p?.mainGoal ?: Goal.HEALTH, p?.experience ?: Experience.SOME, s.workouts.filter { it.end != null }, Feel.NORMAL, currentKg(s), s.settings.exWeights)
    edit { x -> x.copy(steps = x.steps + step, current = x.steps.size) }
}

/** The current set, big: reps (or seconds) and weight steppers, and a full-width tick button. */
@Composable
private fun BigSet(title: String, set: SetLog, timed: Boolean, weight: Boolean, extra: Boolean, onChange: (SetLog) -> Unit, stack: Int = 0, onTick: (() -> Unit)?, compact: Boolean = false,
                   speed: Double? = null, onSpeed: (Double) -> Unit = {}, far: Boolean = false, plates: String? = null) {
    var askKg by remember { mutableStateOf(false) }
    var askReps by remember { mutableStateOf(false) }
    val lb = useLb()
    if (askKg) NumberDialog(stringResource(R.string.weight_title, wUnit()), Math.round(if (lb) set.kg * LB else set.kg).toDouble(), 1.0, 0.0, if (lb) 700.0 else 300.0,
        { askKg = false }) { v -> onChange(set.copy(kg = typedKg(v, stack))); askKg = false }
    var askKm by remember { mutableStateOf(false) }
    if (askKm) NumberDialog(stringResource(R.string.km_field) + " · " + kmUnit(), kmShown(set.km), 0.1, 0.0, 300.0, { askKm = false }) { v -> onChange(set.copy(km = typedKm(v))); askKm = false }
    // From two minutes on the card counts minutes, so it asks for minutes too.
    if (askReps && timed && set.reps >= 120) NumberDialog(stringResource(R.string.minutes), set.reps / 60.0, 1.0, 1.0, 600.0, { askReps = false }) { v -> onChange(set.copy(reps = Math.round(v * 60).toInt())); askReps = false }
    else if (askReps) NumberDialog(stringResource(if (timed) R.string.seconds_title else R.string.reps), set.reps.toDouble(), if (timed) 5.0 else 1.0, if (timed) 5.0 else 1.0,
        if (timed) 3600.0 else 100.0, { askReps = false }) { v -> onChange(set.copy(reps = v.toInt())); askReps = false }
    Card(colors = CardDefaults.cardColors(containerColor = if (set.done) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(if (compact) 10.dp else 16.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 14.dp)) {
            if (title.isNotBlank()) Text(title, style = MaterialTheme.typography.titleMedium) // whose set (couples); the pills show which set
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 10.dp)) {
                if (timed) {
                    val step = if (set.reps >= 120) 60 else 5
                    Stepper(if (set.reps < 120) "${set.reps}" else if (set.reps % 60 == 0) "${set.reps / 60}" else fmtTimer(set.reps * 1000L), if (set.reps >= 120) "min" else "s",
                        { onChange(set.copy(reps = (set.reps - step).coerceAtLeast(5))) }, { askReps = true }, compact) { onChange(set.copy(reps = set.reps + step)) }
                    // Treadmill: the speed (km/h, or mph with pounds), in 0.5 km/h steps.
                    if (speed != null) Stepper(if (lb) "%.1f".format(speed / 1.609) else "%.1f".format(speed), if (lb) "mph" else "km/h",
                        { onSpeed((speed - 0.5).coerceAtLeast(1.0)) }, {}, compact) { onSpeed((speed + 0.5).coerceAtMost(25.0)) }
                } else Stepper("${set.reps}", stringResource(R.string.reps), { onChange(set.copy(reps = (set.reps - 1).coerceAtLeast(1))) }, { askReps = true }, compact) { onChange(set.copy(reps = set.reps + 1)) }
                if (weight && !timed) Stepper((if (extra) "+" else "") + wNum(set.kg), wUnit() + if (extra) " " + stringResource(R.string.extra) else "",
                    // On a machine stack − / + move one pin.
                    { onChange(set.copy(kg = if (stack == 0) nudge(set.kg, -1) else if (set.kg <= stackMove(0.0, stack) + 0.01) 0.0 else stackMove(set.kg, stack, -1))) },
                    { askKg = true }, compact) { onChange(set.copy(kg = if (stack == 0) nudge(set.kg, 1) else if (set.kg <= 0) stackMove(0.0, stack) else stackMove(set.kg, stack, 1))) }
            }
            if (far) TextButton({ askKm = true }) { Text(if (set.km > 0) fmtKm(set.km) else stringResource(R.string.km_add)) }
            plates?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (stack > 0 && weight && !timed && set.kg > 0) stackLabel(set.kg, stack).let { (pin, lb) ->
                Text(stringResource(R.string.stack_pin, pin, lb), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (onTick == null) {} // the partner's numbers when training together: one Done below ticks both
            else if (set.done) OutlinedButton(onTick, Modifier.fillMaxWidth()) { Text(stringResource(R.string.untick)) }
            else Button(onTick, Modifier.fillMaxWidth().height(if (compact) 52.dp else 64.dp)) { Text("✓ " + stringResource(R.string.done), fontSize = 18.sp) }
        }
    }
}

@Composable
private fun Stepper(value: String, unit: String, minus: () -> Unit, onTap: () -> Unit, compact: Boolean = false, plus: () -> Unit) {
    // One full-width row per number: big value in the middle, big − and + at the ends (no "+ −" pair between two numbers).
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val b = if (compact) 44.dp else 56.dp
        FilledTonalIconButton(minus, Modifier.size(b)) { Icon(Icons.Rounded.Remove, null) }
        // Tap the number to type it (or roll a wheel, see settings).
        Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onTap).padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
            Text(value, fontWeight = FontWeight.Bold, fontSize = if (compact) 30.sp else 40.sp)
            Text(" " + unit, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
        }
        FilledTonalIconButton(plus, Modifier.size(b)) { Icon(Icons.Rounded.Add, null) }
    }
}

/** The set just done, while resting and its "how was that set?" is not answered yet. */
private fun effortPending(s: AppState, w: Workout, now: Long): Ticked? {
    val t = lastTicked.value?.takeIf { it.workout == w.id && s.restUntil > now } ?: return null
    val set = w.steps.getOrNull(t.step)?.let { st -> (if (t.mine) st.sets else st.pSets).getOrNull(t.set) } ?: return null
    return t.takeIf { set.done && set.effort == 0 && !set.warm }
}

/** While resting the glass fills up (you recover as the cavy drinks); "+ glass" adds water to today. */
@Composable
private fun RestOverlay(s: AppState, w: Workout, look: CavyLook, now: Long, modifier: Modifier) {
    val left = s.restUntil - now
    val ctx = LocalContext.current
    var undo by remember { mutableStateOf<Long?>(null) } // drink id that can be undone
    var askSkip by remember { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    LaunchedEffect(undo) { if (undo != null) { delay(5_000); undo = null } }
    Card(modifier.fillMaxWidth().padding(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CavyView(look.copy(cheeks = 0.6f), Modifier.size(72.dp))
                GlassView(waterTodayMl(s.drinks, now, zone).toFloat() / waterTargetMl(s), Modifier.size(52.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.resting), style = MaterialTheme.typography.titleMedium)
                    Text(fmtTimer(left + 999), fontSize = 36.sp, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
                }
            }
            // How was that set? One tap (skipping = Good); the cavy uses it for next time's weight.
            val t = effortPending(s, w, now)
            if (t != null) {
                Text(stringResource(R.string.effort_q), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((k, label) in stringArrayResource(R.array.efforts).withIndex()) OutlinedButton({
                        // Easy: the sets still to do go up by the usual step right away; Hard: they go down by it.
                        val ex = ExDb.byId(ctx, w.steps[t.step].exId)
                        val inc = ex?.let { increment(it) } ?: 2.5
                        val sk = ex?.let { stackOf(it, s.settings) } ?: 0
                        // First time on this exercise the start weight was a guess: Easy / Hard move it twice as far.
                        val n = if (lastSets(s.workouts.filter { it.end != null }, w.steps[t.step].exId) == null) 2 else 1
                        fun said(l: List<SetLog>) = l.mapIndexed { m, q -> if (m == t.set) q.copy(effort = k + 1) else q }
                            .let { if (k == 0) easyBump(it, t.set, inc, sk, n) else if (k == 2) hardDrop(it, t.set, inc, sk, n) else it }
                        App.store.update { x -> updateActive(x) { wk -> wk.copy(steps = wk.steps.mapIndexed { si, st -> if (si != t.step) st else if (t.mine)
                            st.copy(sets = said(st.sets)) else st.copy(pSets = said(st.pSets)) }) } }
                    }, Modifier.weight(1f)) { Text(label, maxLines = 1) }
                }
            }
            // ±15 s also changes this exercise's rest from now on (and next time).
            fun moreRest(d: Int) = App.store.update { x ->
                val y = x.copy(restUntil = maxOf(System.currentTimeMillis() + 5_000, x.restUntil + d * 1000L))
                val st = t?.let { w.steps.getOrNull(it.step) } ?: return@update y
                val r = (st.restSec + d).coerceIn(15, 600)
                updateActive(y) { wk -> wk.copy(steps = wk.steps.mapIndexed { si, o -> if (si == t.step) o.copy(restSec = r) else o }) }
                    .let { z -> z.copy(settings = z.settings.copy(exRest = z.settings.exRest + (st.exId to r))) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ moreRest(-15) }, Modifier.weight(1f)) { Text("−15 s") }
                FilledTonalButton({ moreRest(15) }, Modifier.weight(1f)) { Text("+15 s") }
                Button({ askSkip = true }, Modifier.weight(1f)) { Text(stringResource(R.string.skip), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val id = undo
                if (id == null) TextButton({
                    val at = System.currentTimeMillis()
                    App.store.update { addDrink(it, it.settings.glassMl, at) }
                    undo = App.store.state.value.drinks.maxByOrNull { it.at }?.id
                }) { Text(stringResource(R.string.drank_water, s.settings.glassMl)) }
                else {
                    Text(stringResource(R.string.water_logged), Modifier.weight(1f))
                    TextButton({ App.store.update { deleteDrink(it, id) }; undo = null }) { Text(stringResource(R.string.undo)) }
                }
            }
        }
    }
    if (askSkip) AlertDialog(
        onDismissRequest = { askSkip = false },
        title = { Text(stringResource(R.string.skip_rest_q)) },
        text = { Text(stringResource(R.string.end_rest_text)) },
        confirmButton = { TextButton({ App.store.update { it.copy(restUntil = 0) }; askSkip = false }) { Text(stringResource(R.string.skip)) } },
        dismissButton = { TextButton({ askSkip = false }) { Text(stringResource(R.string.keep_resting)) } },
    )
}

/** Both database photos (start and end position), alternating every second. */
@Composable
fun ExPhoto(e: Ex, modifier: Modifier, zoom: Boolean = true) {
    val ctx = LocalContext.current
    var big by remember { mutableStateOf(false) }
    if (big) PhotoViewer(e) { big = false }
    val pics by produceState<List<ImageBitmap>?>(null, e.id) { value = e.images.mapNotNull { ExDb.bitmap(ctx, it)?.asImageBitmap() } }
    val now = rememberNow()
    // The photo at its own shape (rounded), the area's own background around it: no white bars. Loading/offline: a soft frame.
    Box(modifier.clip(RoundedCornerShape(12.dp)).then(if (pics.isNullOrEmpty()) Modifier.background(MaterialTheme.colorScheme.surfaceContainer) else Modifier).then(if (zoom) Modifier.clickable { big = true } else Modifier), contentAlignment = Alignment.Center) {
        val l = pics
        when {
            e.images.isEmpty() -> ExCavyView(cavyLook(App.store.state.value, now, ZoneId.systemDefault()).copy(headband = true), e, Modifier.fillMaxSize(0.9f))
            l == null -> CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            l.isEmpty() -> Text(stringResource(R.string.photo_offline), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
            else -> l[((now / 1000) % l.size).toInt()].let { b ->
                Image(b, null, Modifier.aspectRatio(b.width.toFloat() / b.height, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
            }
        }
    }
}

/** Falling confetti and a big "New record!" for a few seconds. */
@Composable
private fun Confetti(modifier: Modifier, text: Boolean = true) {
    if (LocalSerious.current) return
    val t by rememberInfiniteTransition(label = "confetti").animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val bits = remember { List(50) { Triple(Random.nextFloat(), Random.nextFloat(), Random.nextInt(5)) } }
    val colors = listOf(0xFFE8505B, 0xFFFFC93C, 0xFF6BA368, 0xFF4DA8E8, 0xFFA48BD8).map { Color(it) }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            for ((x, phase, c) in bits) {
                val y = ((t + phase) % 1f) * size.height
                drawRect(colors[c], Offset(x * size.width + 10f * kotlin.math.sin((t + phase) * 12f), y), Size(14f, 22f))
            }
        }
        if (text) Card(Modifier.align(Alignment.Center), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Text(stringResource(R.string.new_record), fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(20.dp))
        }
    }
}

/** After Finish: a full-screen party with stats, records (old → new), muscles worked, the exercises, the week and "save as routine". */
@Composable
fun WorkoutSummary(s: AppState, id: Long, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val w = s.workouts.firstOrNull { it.id == id }
    if (w == null) { // nothing ticked: not kept
        AlertDialog(onDismissRequest = onDismiss, text = { Text(stringResource(R.string.workout_not_saved)) },
            confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.ok)) } })
        return
    }
    val zone = ZoneId.systemDefault()
    val before = s.workouts.filter { it.end != null && it.start < w.start }
    val oldBest = records(before).associateBy { it.exId }
    val prs = w.steps.mapNotNull { st -> st.sets.filter { it.done && !it.warm }.maxByOrNull { it.kg * 1000 + it.reps }?.takeIf { isPr(before, st.exId, it) }?.let { st to it } }
    val cardioPr = isCardioPr(s.workouts, w)
    val work = w.steps.filter { it.kind == "main" }.flatMap { st -> st.sets.filter { it.done && !it.warm } }
    val lifted = work.sumOf { it.kg * it.reps }
    var routine by remember { mutableStateOf<String?>(null) }
    var sharing by remember { mutableStateOf(false) }
    androidx.compose.ui.window.Dialog(onDismiss, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box {
                Confetti(Modifier.fillMaxSize(), text = false)
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CavyView(cavyLook(s, System.currentTimeMillis(), zone).copy(headband = true, trophy = true), Modifier.size(150.dp))
                    Text(cavyLine(R.string.well_done, R.string.well_done_plain, s.profile?.cavyName ?: "Bolota"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text("${w.emoji.ifEmpty { activityEmoji(w.activity) }} ${activityName(ctx, w)}", style = MaterialTheme.typography.titleMedium)
                    if (w.partner != null) CouplesSummary(s, w)
                    // Big stat tiles, two per row.
                    val tiles = buildList {
                        add("⏱️" to "${durationMin(w, 0)} min"); add("🔥" to "${kcal(w, metKg(s), 0)} kcal")
                        if (work.isNotEmpty()) add("✅" to stringResource(R.string.tile_sets, work.size))
                        if (lifted > 0) add("🏋️" to fmtW(Math.round(lifted).toDouble()))
                        w.avgHr?.let { add("❤️" to stringResource(R.string.tile_hr, it, w.maxHr ?: it)) }
                    }
                    for (row in tiles.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for ((emo, v) in row) Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(emo, fontSize = 26.sp); Text(v, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                    // How far, right after finishing (the summary is where the watch or the machine is still in sight).
                    if (w.activity.goesFar()) KmField(w.km) { v -> App.store.update { x -> x.copy(workouts = x.workouts.map { if (it.id == w.id) it.copy(km = v) else it }) } }
                    paceText(w)?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                    if (cardioPr || prs.isNotEmpty()) Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(stringResource(R.string.new_record), style = MaterialTheme.typography.titleMedium)
                            if (cardioPr) Text(stringResource(R.string.cardio_pr))
                            for ((st, set) in prs) {
                                val old = oldBest[st.exId]?.set?.let { setText(it, st.timed) } ?: "–"
                                Text("🏆 ${ExDb.byId(ctx, st.exId)?.let { ExDb.name(ctx, it) } ?: st.exId}: $old → ${setText(set, st.timed)}", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    val main = w.steps.filter { it.kind == "main" && it.sets.any { s -> s.done } }.mapNotNull { ExDb.byId(ctx, it.exId) }
                    if (main.isNotEmpty()) {
                        val primary = main.flatMap { it.primary }.toSet()
                        val secondary = main.flatMap { it.secondary }.toSet() - primary
                        val strong = MaterialTheme.colorScheme.primary
                        Text(stringResource(R.string.muscles_worked), style = MaterialTheme.typography.titleMedium)
                        BodyMap({ m -> when (m) { in primary -> strong; in secondary -> strong.copy(alpha = 0.4f); else -> null } }, null) {}
                    }
                    if (w.steps.isNotEmpty()) Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (st in w.steps) {
                                val done = st.sets.filter { it.done }
                                if (done.isEmpty()) continue
                                val e = ExDb.byId(ctx, st.exId)
                                Text(e?.let { ExDb.name(ctx, it) } ?: st.exId, fontWeight = FontWeight.SemiBold)
                                Text(done.joinToString("  ") { (if (it.warm) "W " else "") + setText(it, st.timed) + effortMark(it) }, style = MaterialTheme.typography.bodySmall)
                                // Compared with the last session of this exercise (lifted: weight × reps).
                                volumeVsLast(before, st)?.let { d ->
                                    val up = d > 0
                                    Text(if (d == 0.0) stringResource(R.string.vs_same) else (if (up) "↑ " else "↓ ") + stringResource(R.string.vs_last, fmtW(kotlin.math.abs(d))),
                                        style = MaterialTheme.typography.labelLarge, color = if (up) Color(0xFF4E8A4B) else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    // This week: the plan's progress, or how many days moved.
                    val wk = s.week
                    val line = if (wk != null && w.planDay != null) {
                        val done = weekDone(wk, s.workouts, zone)
                        val next = nextWeekItem(wk, s.workouts, zone)
                        stringResource(R.string.week_progress, done.size, wk.items.size) + (next?.let { " · " + stringResource(R.string.next_day, dayName(it.day, java.time.format.TextStyle.FULL)) } ?: " 🎉")
                    } else weekDots(s, System.currentTimeMillis(), zone, ctx.resources.configuration.locales[0])
                    Text(stringResource(R.string.this_week) + ": " + line, textAlign = TextAlign.Center)
                    FilledTonalButton({ sharing = true }, Modifier.fillMaxWidth()) { Text("📤 " + stringResource(R.string.share)) }
                    if (sharing) ShareDialog(s, w) { sharing = false } // inside the party screen, so it opens on top
                    routine?.let { OutlinedTextField(it, { v -> routine = v.take(30) }, label = { Text(stringResource(R.string.routine_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                    if (w.steps.isNotEmpty()) {
                        if (routine == null) OutlinedButton({ routine = "" }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.save_routine)) }
                        else OutlinedButton({ App.store.update { saveRoutine(it, w, routine!!.trim(), System.currentTimeMillis()) }; routine = null }, Modifier.fillMaxWidth(),
                            enabled = routine!!.isNotBlank()) { Text(stringResource(R.string.save)) }
                    }
                    Button(onDismiss, Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.close)) }
                }
            }
        }
    }
}

/** Set one number exactly: a keypad, or a wheel in [step]s (Me → Exercise → Alerts and units). */
@Composable
private fun NumberDialog(title: String, value: Double, step: Double, min: Double, max: Double, onDismiss: () -> Unit, onOk: (Double) -> Unit) {
    val wheel = App.store.state.value.settings.wheel
    // Starts selected, so typing replaces the old number.
    var text by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(fmtKg(value), androidx.compose.ui.text.TextRange(0, fmtKg(value).length))) }
    val values = remember { generateSequence(min) { it + step }.takeWhile { it <= max + 1e-9 }.toList() }
    val start = values.indexOfFirst { it >= value - step / 2 }.coerceAtLeast(0)
    val list = androidx.compose.foundation.lazy.rememberLazyListState(start)
    val typed = text.text.replace(',', '.').toDoubleOrNull()?.takeIf { it in min..max }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (!wheel) {
                OutlinedTextField(text, { if (it.text.length <= 7) text = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                    textStyle = MaterialTheme.typography.headlineMedium,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                LaunchedEffect(Unit) { focus.requestFocus() }
            } else Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                // The middle row is the chosen value.
                Surface(Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {}
                androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 96.dp),
                    flingBehavior = androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior(list), horizontalAlignment = Alignment.CenterHorizontally) {
                    items(values.size) { k ->
                        Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
                            Text(fmtKg(values[k]), fontSize = if (k == list.firstVisibleItemIndex) 28.sp else 20.sp,
                                fontWeight = if (k == list.firstVisibleItemIndex) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ if (wheel) onOk(values[list.firstVisibleItemIndex.coerceIn(0, values.lastIndex)]) else typed?.let(onOk) }, enabled = wheel || typed != null) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The machines and gear an exercise needs (not the body), to tell when the next exercise moves to another one. */
private fun machinesOf(e: Ex): Set<String> = gearFor(e).flatten().filter { it != "body" }.toSet()

/** "Bar 20 + each side 20 · 2.5" for a barbell weight (in the user's units), or null when it cannot be made with plates. */
@Composable
private fun platesText(kg: Double): String? {
    if (kg <= 0) return null
    val lb = useLb()
    val bar = if (lb) 45.0 else 20.0
    fun n(x: Double) = if (x % 1.0 == 0.0) x.toInt().toString() else x.toString()
    val ps = platesPerSide(if (lb) Math.round(kg * LB).toDouble() else kg, bar, if (lb) PLATES_LB else PLATES_KG) ?: return null
    return stringResource(R.string.plates_line, n(bar), if (ps.isEmpty()) "–" else ps.joinToString(" · ") { n(it) })
}
