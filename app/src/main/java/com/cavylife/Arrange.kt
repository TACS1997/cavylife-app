package com.cavylife

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.*
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.offset
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** How much room a card takes: the whole width, half (two side by side), or one line that opens the card when tapped. */
enum class CardSize { FULL, HALF, COMPACT }

/** One card of a screen as the user arranged it. */
data class CardSlot(val id: String, val on: Boolean = true, val size: CardSize = CardSize.FULL)

/**
 * Saved layout → slots: "id", "-id" (hidden), with "@h" (half) or "@c" (compact) after the id. Unknown ids are dropped;
 * cards added in a later version go to their default place, shown.
 */
fun slots(saved: List<String>?, defaults: List<String>, halves: Set<String> = emptySet()): List<CardSlot> {
    val known = saved.orEmpty().map { raw ->
        val on = !raw.startsWith("-")
        val (id, size) = raw.removePrefix("-").split("@").let { it[0] to it.getOrNull(1) }
        CardSlot(id, on, when (size) { "h" -> CardSize.HALF; "c" -> CardSize.COMPACT; else -> CardSize.FULL })
    }.filter { it.id in defaults }.distinctBy { it.id }
    val out = known.toMutableList()
    for ((i, d) in defaults.withIndex()) if (out.none { it.id == d }) out.add(minOf(i, out.size), CardSlot(d, size = if (d in halves) CardSize.HALF else CardSize.FULL))
    return out
}

fun saveSlots(list: List<CardSlot>) = list.map { (if (it.on) "" else "-") + it.id + when (it.size) { CardSize.HALF -> "@h"; CardSize.COMPACT -> "@c"; else -> "" } }

/** Card ids to show on [screen], in the user's order. */
fun visibleCards(s: AppState, screen: String, defaults: List<String>) =
    slots(s.settings.layout[screen], defaults).filter { it.on && CARD_MODULE[it.id]?.let { m -> s.has(m) } != false }.map { it.id }

/** The title of every arrangeable card (ArrangeTest checks each screen's list is covered). */
val CARD_NAMES = mapOf(
    "hb_list" to R.string.hb_today, "exercise" to R.string.tab_exercise, "read" to R.string.rh_title, "games" to R.string.hb_games, "wardrobe" to R.string.hb_wardrobe,
    "hb_mind" to R.string.hb_mind, "hb_quit" to R.string.hb_quit, "hb_focus" to R.string.hb_focus,
    "cravings" to R.string.cr_title, "reading" to R.string.rh_title, "shopping" to R.string.sh_title, "habits" to R.string.hb_today, "tasks" to R.string.tk_title, "notes" to R.string.no_title, "pc" to R.string.pc_title,
    "coach" to R.string.card_coach, "food" to R.string.tab_food, "meds" to R.string.med_title, "stairs" to R.string.card_stairs, "partners" to R.string.cp_training_title, "mainpartner" to R.string.cp_main_title, "glucose" to R.string.gl_title, "weight" to R.string.weight, "water" to R.string.card_water, "heart" to R.string.hr_title, "timeline" to R.string.tl_title, "tip" to R.string.todays_tip,
    "streak" to R.string.card_streak, "stats" to R.string.card_stats, "calendar" to R.string.heatmap_title,
    "hunger" to R.string.hunger_by_hour, "history" to R.string.history, "shape" to R.string.start_vs_now,
    "photos" to R.string.photos, "measures" to R.string.meas_title, "comp" to R.string.comp_title, "ketones" to R.string.ket_title, "ready" to R.string.rd_title, "week" to R.string.wr_title, "recap" to R.string.card_recap, "goal" to R.string.card_goal, "patterns" to R.string.your_patterns, "tips" to R.string.tips_for_goal,
    "today" to R.string.today, "quick" to R.string.card_quick, "extip" to R.string.card_extip, "log" to R.string.card_log,
    "generator" to R.string.card_generator, "routines" to R.string.card_routines, "own" to R.string.card_own, "prs" to R.string.card_prs,
    "cardio" to R.string.card_cardio, "weekly" to R.string.card_weekly, "stepsChart" to R.string.card_steps_chart, "recovery" to R.string.card_recovery,
    "steps" to R.string.card_steps, "trend" to R.string.card_trend, "recent" to R.string.recent_weights, "sleep" to R.string.sleep_title, "mealtips" to R.string.card_mealtips, "library" to R.string.library,
    "week" to R.string.this_week, "last" to R.string.card_last, "stats" to R.string.card_stats_ex, "tiles" to R.string.card_tiles,
)

/**
 * Cards that still read well at half width, per screen (same id can differ: Records "weekly" is a long list).
 * Any other card can only be full or small: button rows, charts, lists and week strips break at half.
 */
val HALF_OK = mapOf(
    "home" to setOf("tasks", "reading", "shopping", "habits", "glucose", "coach", "mealtips", "food", "weight", "water", "meds", "steps", "stairs", "sleep", "tip"),
    "habits" to HABIT_TILES,
    "fasts" to setOf("streak", "stats", "history"), "body" to setOf("shape", "weight"),
    "insights" to setOf("coach", "goal", "patterns", "tips"), "move" to setOf("today", "extip", "log"),
    "workouts" to setOf("today", "last", "weekly", "recovery", "partners", "mainpartner", "tiles"), "records" to setOf("weekly", "prs", "cardio", "recovery"),
)

/** True inside a card shown at half width: such cards draw their short version (usually a [HalfCard]). */
val LocalHalf = compositionLocalOf { false }

/**
 * The short version of a card for half width: icon + title, a big value, a small line, then [extra] (a button, a bar).
 * Fills the height of its row so two cards side by side match.
 */
@Composable
fun HalfCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, value: String?, line: String? = null, onClick: (() -> Unit)? = null,
             container: Color = MaterialTheme.colorScheme.surfaceContainerHighest, extra: @Composable ColumnScope.() -> Unit = {}) {
    Card(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        colors = CardDefaults.cardColors(containerColor = container)) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CardHeader(icon, title, Modifier.padding(bottom = 2.dp), small = true)
                if (value != null) Text(value.calmIf(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (line != null) Text(line.calmIf(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = extra)
        }
    }
}

/** Every screen's arrangeable cards, for the check above. */
val ALL_CARD_LISTS get() = listOf(HOME_CARDS, FASTS_CARDS, BODY_CARDS, INSIGHT_CARDS, MOVE_CARDS, WORKOUT_CARDS, RECORD_CARDS, HABIT_CARDS)

@Composable
private fun cardName(id: String) = CARD_NAMES[id]?.let { stringResource(it) } ?: id

/** The screen being arranged right now (its cards show handles, size and hide buttons). */
val editingScreen = mutableStateOf<String?>(null)

/**
 * A screen's cards as the user arranged them: in order, half cards two to a row, compact ones as a line that opens.
 * In edit mode: hold a card to lift and move it (the others slide aside), drag its corner grip to snap between
 * full, half and small, and use the eye to show or hide it.
 */
@Composable
fun ArrangedCards(s: AppState, screen: String, defaults: List<String>, modifier: Modifier = Modifier, halves: Set<String> = emptySet(), content: @Composable (String) -> Unit) {
    val editing = editingScreen.value == screen
    val canHalf = HALF_OK[screen].orEmpty()
    val saved = slots(s.settings.layout[screen], defaults, halves).filter { CARD_MODULE[it.id]?.let { m -> s.has(m) } != false }
        .map { if (it.size == CardSize.HALF && it.id !in canHalf) it.copy(size = CardSize.FULL) else it }
    val work = remember(editing) { mutableStateListOf(*saved.toTypedArray()) }
    val list = if (editing) work else saved.filter { it.on }
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val bring = remember { BringIntoViewRequester() }
    // Android back while arranging: keep the changes and leave Arrange (same as Done).
    androidx.activity.compose.BackHandler(editing) {
        App.store.update { it.copy(settings = it.settings.copy(layout = it.settings.layout + (screen to saveSlots(work)))) }
        editingScreen.value = null
    }

    // Where each card sits (layout target, container coordinates) and its sliding animation.
    val rects = remember { mutableMapOf<String, Rect>() }
    val emptyIds = remember { mutableStateMapOf<String, Boolean>() } // cards with nothing to show today
    val slide = remember { mutableMapOf<String, Animatable<Offset, AnimationVector2D>>() }
    var origin by remember { mutableStateOf(Offset.Zero) }       // container top-left in the window
    var dragId by remember { mutableStateOf<String?>(null) }
    var finger by remember { mutableStateOf(Offset.Zero) }       // finger in the window
    var grab by remember { mutableStateOf(Offset.Zero) }         // where the card was held, inside the card

    fun swapIfOver() {
        val id = dragId ?: return
        val me = rects[id] ?: return
        val c = finger - origin - grab + Offset(me.width / 2, me.height / 2)
        val at = work.indexOfFirst { it.id == id }
        val (tid, t) = rects.entries.firstOrNull { it.key != id && it.value.contains(c) } ?: return
        val to = work.indexOfFirst { it.id == tid }
        if (at < 0 || to < 0) return
        val sameRow = abs(t.top - me.top) < 1f
        // Only cross once past the target's middle, so cards of different sizes don't flip back and forth.
        val past = if (sameRow) (if (to > at) c.x > t.center.x else c.x < t.center.x) else (if (to > at) c.y > t.center.y else c.y < t.center.y)
        if (!past) return
        work.add(to, work.removeAt(at))
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // Auto-scroll: keep a band around the finger on screen while dragging near an edge.
    LaunchedEffect(dragId) {
        if (dragId == null) return@LaunchedEffect
        val band = with(density) { 72.dp.toPx() }
        while (true) {
            withFrameNanos { }
            val f = finger - origin
            bring.bringIntoView(Rect(f.x - 1, f.y - band, f.x + 1, f.y + band))
            swapIfOver()
        }
    }

    @Composable fun one(slot: CardSlot) {
        val lifted = slot.id == dragId
        val scale by animateFloatAsState(if (lifted) 1.03f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "lift")
        val shape = MaterialTheme.shapes.medium
        Box(Modifier.zIndex(if (lifted) 1f else 0f).then(if (editing) Modifier else Modifier.holdToArrange {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); editingScreen.value = screen
        }).graphicsLayer {
            scaleX = scale; scaleY = scale
            if (lifted) { shadowElevation = 12.dp.toPx(); this.shape = shape; clip = false }
        }) {
            Box(Modifier.fillMaxHeight().alpha(if (editing && !slot.on) 0.4f else 1f), propagateMinConstraints = true) {
                // Knows whether the card drew anything at all (a forced row height would hide that from its size).
                Layout({
                    CompositionLocalProvider(LocalHalf provides (slot.size == CardSize.HALF)) {
                        if (slot.size == CardSize.COMPACT) Compact(slot.id) { content(slot.id) } else content(slot.id)
                    }
                }) { ms, c ->
                    if ((emptyIds[slot.id] == true) != ms.isEmpty()) emptyIds[slot.id] = ms.isEmpty()
                    val ps = ms.map { it.measure(c) }
                    layout(ps.maxOfOrNull { it.width } ?: c.minWidth, ps.maxOfOrNull { it.height } ?: c.minHeight) { ps.forEach { it.place(0, 0) } }
                }
                // A card with nothing to show today (no coach tip, no meal tips) still needs a body to arrange it by.
                if (editing && emptyIds[slot.id] == true) Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(cardName(slot.id), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.arrange_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (editing) {
                val cs = MaterialTheme.colorScheme
                // Cover: blocks the card's own buttons and holds the long-press drag.
                Box(Modifier.matchParentSize()
                    .border(if (lifted) 2.dp else 1.dp, if (lifted) cs.primary else cs.outlineVariant, shape)
                    .pointerInput(slot.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { p ->
                                val r = rects[slot.id] ?: return@detectDragGesturesAfterLongPress
                                grab = p; finger = origin + r.topLeft + p; dragId = slot.id
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragEnd = { dragId = null }, onDragCancel = { dragId = null },
                        ) { ch, d -> ch.consume(); finger += d; swapIfOver() }
                    })
                // Size + show/hide, top-right.
                val compact = slot.size == CardSize.COMPACT
                // Small cards are one line high: the chip sits left of the grip so both can be pressed.
                // On the card's top edge like a tag, so it doesn't cover the title (half cards are narrow).
                Surface(Modifier.align(if (compact) Alignment.CenterEnd else Alignment.TopEnd).offset(y = if (compact) 0.dp else (-14).dp).padding(end = if (compact) 52.dp else 12.dp), shape = CircleShape, color = cs.secondaryContainer, contentColor = cs.onSecondaryContainer, shadowElevation = 1.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(when (slot.size) { CardSize.FULL -> R.string.size_full; CardSize.HALF -> R.string.size_half; CardSize.COMPACT -> R.string.size_compact }),
                            Modifier.clip(CircleShape).clickable {
                                // Tap the size name: Full → Half (if it fits) → Small → Full.
                                val i = work.indexOfFirst { it.id == slot.id }
                                if (i >= 0) {
                                    val order = listOf(CardSize.FULL, CardSize.HALF, CardSize.COMPACT).filter { it != CardSize.HALF || slot.id in canHalf }
                                    work[i] = work[i].copy(size = order[(order.indexOf(work[i].size) + 1) % order.size])
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge)
                        IconButton({ work.indexOfFirst { it.id == slot.id }.takeIf { it >= 0 }?.let { work[it] = work[it].copy(on = !work[it].on) } }, Modifier.size(32.dp)) {
                            Icon(if (slot.on) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, stringResource(R.string.arrange_hide), Modifier.size(20.dp))
                        }
                    }
                }
                ResizeGrip(slot, slot.id in canHalf, Modifier.align(Alignment.BottomEnd)) { size ->
                    val i = work.indexOfFirst { it.id == slot.id }
                    if (i >= 0 && work[i].size != size) { work[i] = work[i].copy(size = size); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                }
            }
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (editing) Text(stringResource(R.string.arrange_hint), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Layout(
            content = { list.forEach { slot -> key(slot.id) { one(slot) } } },
            modifier = Modifier.bringIntoViewRequester(bring).onGloballyPositioned { origin = it.positionInWindow() },
        ) { ms, c ->
            val w = c.maxWidth
            val vGap = 12.dp.roundToPx(); val hGap = 10.dp.roundToPx()
            val half = (w - hGap) / 2
            val ids = list.map { it.id }
            val placeables = arrayOfNulls<Placeable>(ms.size)
            val pos = arrayOfNulls<IntOffset>(ms.size)
            // Empty cards (outside Arrange) take no room and don't break up a pair of halves.
            val shown = ms.indices.filter { editing || emptyIds[ids[it]] != true }
            for (k in ms.indices - shown.toSet()) { placeables[k] = ms[k].measure(Constraints.fixed(0, 0)); pos[k] = IntOffset.Zero }
            var y = 0; var n = 0
            while (n < shown.size) {
                val i = shown[n]
                val j = shown.getOrNull(n + 1)
                val a = list[i]
                if (a.size == CardSize.HALF) {
                    val pair = j != null && list[j].size == CardSize.HALF
                    // Side by side: both get the taller one's height (intrinsics; a card that can't tell keeps its own).
                    val rowH = if (pair) runCatching { maxOf(ms[i].maxIntrinsicHeight(half), ms[j!!].maxIntrinsicHeight(half)) }.getOrNull() else null
                    val cs = if (rowH != null && rowH > 0) Constraints.fixed(half, rowH) else Constraints.fixedWidth(half)
                    val pa = ms[i].measure(cs); placeables[i] = pa; pos[i] = IntOffset(0, y)
                    var h = pa.height
                    if (pair) { val pb = ms[j!!].measure(cs); placeables[j] = pb; pos[j] = IntOffset(half + hGap, y); h = maxOf(h, pb.height) }
                    if (h > 0) y += h + vGap
                    n += if (pair) 2 else 1
                } else {
                    val p = ms[i].measure(Constraints.fixedWidth(w)); placeables[i] = p; pos[i] = IntOffset(0, y)
                    if (p.height > 0) y += p.height + vGap
                    n++
                }
            }
            val height = (y - vGap).coerceAtLeast(0)
            rects.keys.retainAll(ids.toSet())
            layout(w, height) {
                for (k in ms.indices) {
                    val p = placeables[k]!!; val to = pos[k]!!; val id = ids[k]
                    val target = Offset(to.x.toFloat(), to.y.toFloat())
                    val old = rects[id]
                    rects[id] = Rect(target, Size(p.width.toFloat(), p.height.toFloat()))
                    val anim = slide.getOrPut(id) { Animatable(target, Offset.VectorConverter) }
                    if (old != null && old.topLeft != target && anim.targetValue != target) {
                        if (editing) scope.launch(start = CoroutineStart.UNDISPATCHED) { anim.animateTo(target, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) }
                        else scope.launch(start = CoroutineStart.UNDISPATCHED) { anim.snapTo(target) }
                    }
                    val at = if (id == dragId) finger - origin - grab else anim.value
                    p.place(at.x.roundToInt(), at.y.roundToInt())
                }
            }
        }
        if (editing) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ work.clear(); work.addAll(defaults.map { CardSlot(it, size = if (it in halves) CardSize.HALF else CardSize.FULL) }) }, Modifier.weight(1f)) { Text(stringResource(R.string.reset)) }
            Button({
                App.store.update { it.copy(settings = it.settings.copy(layout = it.settings.layout + (screen to saveSlots(work)))) }
                editingScreen.value = null
            }, Modifier.weight(1f)) { Text(stringResource(R.string.done)) }
        }
    }
}

/**
 * Bottom-right grip (cards not in [HALF_OK] skip half): drag left to make a card half width, right for full, up to fold it to one line, down to open it again.
 * Snaps as the finger crosses each threshold.
 */
@Composable
private fun ResizeGrip(slot: CardSlot, canHalf: Boolean, modifier: Modifier, onSize: (CardSize) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val now by rememberUpdatedState(slot)
    Box(modifier.size(48.dp)
        .pointerInput(slot.id) {
            var start = slot; var total = Offset.Zero
            detectDragGestures(onDragStart = { start = now; total = Offset.Zero }) { ch, d ->
                ch.consume(); total += d
                val step = 48.dp.toPx()
                val small = if (start.size == CardSize.COMPACT) total.y < step else total.y < -step * 1.5f
                val wide = if (start.size == CardSize.HALF) total.x > step else total.x > -step * 1.5f
                onSize(if (small) CardSize.COMPACT else if (wide || !canHalf) CardSize.FULL else CardSize.HALF)
            }
        }, contentAlignment = Alignment.BottomEnd) {
        Surface(Modifier.size(30.dp), shape = RoundedCornerShape(topStart = 15.dp, bottomEnd = 12.dp), color = cs.primary, contentColor = cs.onPrimary) {
            Icon(Icons.Rounded.OpenInFull, stringResource(R.string.arrange_resize), Modifier.padding(7.dp).rotate(90f))
        }
    }
}

/**
 * A card folded to one line: its name and an arrow. Tapping opens the card itself in its place (no second title), and
 * the page scrolls until all of it shows. Tapping its top (the title band, where the line was) folds it again.
 */
@Composable
private fun Compact(id: String, content: @Composable () -> Unit) {
    var open by remember(id) { mutableStateOf(false) }
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(open) { if (open) { withFrameNanos { }; withFrameNanos { }; bring.bringIntoView() } }
    if (!open) Card(Modifier.fillMaxWidth().clickable { open = true }) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(cardName(id), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.size_open))
        }
    } else Box(Modifier.bringIntoViewRequester(bring)) {
        content()
        // The left part of the top strip folds (the right end keeps the card's own buttons); a small ▲ shows it.
        Box(Modifier.align(Alignment.TopStart).fillMaxWidth(0.7f).height(52.dp).clickable { open = false })
        Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.size_fold), Modifier.align(Alignment.TopCenter).size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "Arrange" at the bottom of a screen, centred on every screen: puts the screen's cards in edit mode. */
@Composable
fun ArrangeButton(screen: String, @Suppress("UNUSED_PARAMETER") defaults: List<String>) {
    if (editingScreen.value == screen) return
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton({ editingScreen.value = screen }) {
            Icon(Icons.Rounded.SwapVert, null)
            Text(stringResource(R.string.arrange))
        }
    }
}

/**
 * Holding a card still (a bit longer than a normal long-press) turns on Arrange. Watches without stealing touches, so
 * taps and scrolling still work; moving cancels the hold.
 */
private fun Modifier.holdToArrange(onHold: () -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // A long hold (about 1.5 s): a finger resting on a card while scrolling must not start arranging.
        val cancelled = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis + 1000) {
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                // Moved or lifted: not a hold. (Cards have no long-press of their own; their menus are ⋮ buttons.)
                if (!c.pressed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            }
            true
        } ?: false
        if (cancelled) return@awaitEachGesture
        onHold()
        // Swallow the rest of this touch so the card's own tap doesn't fire on release.
        do { val e = awaitPointerEvent(PointerEventPass.Initial); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed })
    }
}
