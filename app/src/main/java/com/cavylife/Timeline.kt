package com.cavylife

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** What a line of the timeline is. PLAN_*: still to come today (drawn dashed, below "now"). */
enum class TKind { FAST_START, FAST_END, MEAL, WATER, MED, GLUCOSE, WEIGHT, SLEEP, STAIRS, STEPS, WORKOUT, COINS, BADGE, PLAN_MEAL, PLAN_MED, PLAN_WORKOUT, READ, CRAVING, HABIT, TASK }

/** One line: [ref] finds the thing again (an id, a med id, minutes, steps...), [extra] and [text] carry what it needs to say. */
data class TEntry(val at: Long, val kind: TKind, val ref: Long = 0, val extra: Long = 0, val text: String = "") {
    val planned get() = kind.name.startsWith("PLAN_")
}

/** Two workouts can end in the same second (one from the watch), with equal carrot lines: a repeated list key closes the app, so repeats get a number. */
fun uniqueKeys(keys: List<String>): List<String> { val seen = HashMap<String, Int>(); return keys.map { k -> val n = seen.merge(k, 1, Int::plus)!!; if (n == 1) k else "$k#$n" } }

/** The day of the oldest thing the timeline shows, or null with nothing logged. */
fun firstLogDay(s: AppState, zone: ZoneId): LocalDate? = listOfNotNull(
    s.fasts.minOfOrNull { it.start }, s.meals.minOfOrNull { it.at }, s.drinks.minOfOrNull { it.at }, s.reads.minOfOrNull { it.at }, s.cravings.minOfOrNull { it.at }, s.tasks.items.mapNotNull { it.done }.minOrNull(), s.doseLogs.minOfOrNull { it.at },
    s.glucose.minOfOrNull { it.at }, s.weights.minOfOrNull { it.at }, s.sleeps.minOfOrNull { it.end }, s.workouts.minOfOrNull { it.start },
    s.stepCounts.keys.minOrNull()?.let { LocalDate.parse(it).atStartOfDay(zone).toInstant().toEpochMilli() },
).minOrNull()?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }

/** Planned meal-plan slots get a usual time of day (minutes): breakfast 8:00 ... evening snack 21:30. */
private val SLOT_MIN = mapOf('b' to 480, 'x' to 630, 'l' to 780, 'a' to 990, 's' to 960, 'd' to 1170, 'e' to 1290)

/**
 * Everything done on [day], oldest first; for today also what is still planned (meal plan, doses due, the plan's workout).
 * [ledger] is the carrot ledger (worked out once for all days).
 */
fun timelineDay(s: AppState, day: LocalDate, zone: ZoneId, now: Long, ledger: List<CoinEntry> = emptyList()): List<TEntry> {
    val from = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val to = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    fun inDay(t: Long) = t in from until to
    val out = mutableListOf<TEntry>()
    for (f in s.fasts) {
        if (inDay(f.start)) out += TEntry(f.start, TKind.FAST_START, f.id, f.goalMin.toLong())
        f.end?.let { if (inDay(it)) out += TEntry(it, TKind.FAST_END, f.id, (it - f.start) / 60_000, if (it - f.start >= f.goalMin * 60_000L) "goal" else "") }
    }
    if (s.has(Module.MEALS) || s.has(Module.FOOD)) for (m in s.meals) if (inDay(m.at)) out += TEntry(m.at, TKind.MEAL, m.id)
    // Drinks minutes apart are one line (text = how many); it opens to each drink.
    if (s.has(Module.WATER)) for (g in drinkGroups(s.drinks.filter { inDay(it.at) }))
        out += TEntry(g.last().at, TKind.WATER, g.first().id, g.sumOf { it.ml }.toLong(), if (g.size > 1) "${g.size}" else "")
    if (s.has(Module.READING)) for (r in s.reads) if (inDay(r.at)) out += TEntry(r.at, TKind.READ, r.id, r.pages.toLong(), s.books.firstOrNull { it.id == r.book }?.title ?: "")
    if (s.has(Module.HABITS)) for (m in s.habits.marks) if (m.done && inDay(m.at)) s.habits.list.firstOrNull { it.id == m.habit }?.let { h -> out += TEntry(m.at, TKind.HABIT, h.id, text = h.emoji + "|" + h.name) }
    if (s.has(Module.TASKS)) for (t in s.tasks.items) if (t.parent == null && t.done != null && inDay(t.done)) out += TEntry(t.done, TKind.TASK, t.id, text = t.name)
    if (s.has(Module.FOOD)) for (c in s.cravings) if (inDay(c.at)) out += TEntry(c.at, TKind.CRAVING, c.id, if (c.ate) 1 else 0, if (c.sweet) "sweet" else "salty")
    if (s.has(Module.MEDICINE)) for (d in s.doseLogs) if (inDay(d.at)) out += TEntry(d.at, TKind.MED, d.medId, d.due,
        if (!d.taken) "skip" else if (d.at - d.due > 60 * 60_000L) "late" else "")
    if (s.has(Module.DIABETES)) for (g in s.glucose) if (inDay(g.at)) out += TEntry(g.at, TKind.GLUCOSE, g.id, g.mgdl.toLong())
    if (s.has(Module.BODY)) for (w in s.weights) if (inDay(w.at)) out += TEntry(w.at, TKind.WEIGHT, w.at, text = fmtKg(w.kg))
    if (s.has(Module.SLEEP)) nights(s.sleeps, zone).firstOrNull { it.date == day }?.let { out += TEntry(it.wake, TKind.SLEEP, it.minutes.toLong(), it.bed) }
    if (s.has(Module.EXERCISE)) {
        for (w in s.workouts) { val e = w.end ?: continue
            if (w.activity == Activity.STAIRS) { if (inDay(e)) out += TEntry(e, TKind.STAIRS, w.id, w.flights.toLong()) }
            else if (w.counts() && inDay(w.start)) out += TEntry(w.start, TKind.WORKOUT, w.id)
        }
        s.stepCounts[day.toString()]?.takeIf { it > 0 }?.let { out += TEntry(minOf(to - 60_000, maxOf(from, now)), TKind.STEPS, it.toLong()) }
    }
    if (s.has(Module.WARDROBE) && !s.serious()) {
        for (c in ledger) if (c.n > 0 && inDay(c.at)) out += TEntry(c.at, TKind.COINS, c.n.toLong(), text = c.kind)
        for ((id, t) in s.badgeDates) if (inDay(t)) out += TEntry(t, TKind.BADGE, text = id)
    }
    // Still to come today.
    if (day == Instant.ofEpochMilli(now).atZone(zone).toLocalDate()) {
        if (s.has(Module.FOOD)) for (p in s.food.plan) if (p.day == day.toString() && !p.logged && !p.out) {
            val at = from + (SLOT_MIN[p.slot] ?: 780) * 60_000L
            if (at > now) out += TEntry(at, TKind.PLAN_MEAL, SLOTS.indexOf(p.slot).toLong(), text = p.meal)
        }
        if (s.has(Module.MEDICINE)) for ((m, due) in dosesToday(s, now, zone)) if (due > now && doseLog(s, m.id, due) == null) out += TEntry(due, TKind.PLAN_MED, m.id, due)
        s.week?.takeIf { s.has(Module.EXERCISE) }?.let { w ->
            val done = weekDone(w, s.workouts, zone)
            w.items.firstOrNull { weekDate(w, it.day) == day && it.day !in done && s.activeWorkout == null }?.let {
                out += TEntry(maxOf(now + 60_000, from + 18 * 3_600_000L), TKind.PLAN_WORKOUT, it.day.toLong(), it.steps.count { st -> st.kind == "main" }.toLong(), it.focus)
            }
        }
    }
    return out.sortedBy { it.at }
}

private fun kindArea(k: TKind): Area? = when (k) {
    TKind.MEAL, TKind.PLAN_MEAL, TKind.CRAVING -> Area.FOOD; TKind.READ -> Area.READING; TKind.HABIT, TKind.TASK -> Area.HABITS; TKind.WATER -> Area.WATER; TKind.MED, TKind.PLAN_MED -> Area.MEDS
    TKind.GLUCOSE -> Area.GLUCOSE; TKind.WEIGHT -> Area.WEIGHT; TKind.SLEEP -> Area.SLEEP
    TKind.STAIRS, TKind.STEPS, TKind.WORKOUT, TKind.PLAN_WORKOUT -> Area.EXERCISE
    else -> null
}

private fun kindEmoji(e: TEntry) = when (e.kind) {
    TKind.FAST_START -> "⏳"; TKind.FAST_END -> if (e.text == "goal") "🏁" else "⏹️"; TKind.MEAL, TKind.PLAN_MEAL -> "🥗"; TKind.WATER -> "💧"
    TKind.MED, TKind.PLAN_MED -> "💊"; TKind.GLUCOSE -> "🩸"; TKind.WEIGHT -> "⚖️"; TKind.SLEEP -> "😴"; TKind.STAIRS -> "🪜"; TKind.STEPS -> "👟"
    TKind.WORKOUT, TKind.PLAN_WORKOUT -> "🏋️"; TKind.COINS -> "🥕"; TKind.BADGE -> "🏅"
    TKind.READ -> "📖"; TKind.HABIT -> e.text.substringBefore('|'); TKind.TASK -> "☑️"; TKind.CRAVING -> if (e.text == "sweet") "🍬" else "🥨"
}

/** Title and detail of a line, in words. */
@Composable
private fun entryText(s: AppState, e: TEntry, zone: ZoneId): Pair<String, String> {
    val ctx = LocalContext.current
    return when (e.kind) {
        TKind.FAST_START -> stringResource(R.string.tl_fast_start) to stringResource(R.string.tl_goal, fmtGoal(e.extra.toInt()))
        TKind.FAST_END -> stringResource(R.string.tl_fast_end) to fmtHm(e.extra) + if (e.text == "goal") " · " + stringResource(R.string.tl_goal_ok) else ""
        TKind.MEAL -> {
            val m = s.meals.firstOrNull { it.id == e.ref }
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val name = m?.foods?.takeIf { it.isNotEmpty() }?.joinToString(", ") { entryName(ctx, it) } ?: m?.note?.ifBlank { null } ?: stringArrayResource(R.array.meal_sizes)[m?.size ?: 1]
            val kcal = m?.let { mealMacros(it)?.k?.roundToInt() }
            name to (kcal?.let { "$it kcal" } ?: "")
        }
        TKind.WATER -> stringResource(R.string.card_water) to (e.text.toIntOrNull()?.let { stringResource(R.string.drinks_n, it, e.extra.toInt()) } ?: "${e.extra} ml")
        TKind.MED -> (s.meds.firstOrNull { it.id == e.ref }?.name ?: "💊") to stringResource(when (e.text) { "skip" -> R.string.tl_skipped; "late" -> R.string.tl_late; else -> R.string.med_taken })
        TKind.GLUCOSE -> stringResource(R.string.gl_title) to "${e.extra} mg/dL"
        TKind.WEIGHT -> stringResource(R.string.tl_weigh) to "${e.text} kg"
        TKind.SLEEP -> stringResource(R.string.sleep_title) to "${fmtHm(e.ref)} · ${fmtClock(e.extra, zone)} – ${fmtClock(e.at, zone)}"
        TKind.STAIRS -> stringResource(R.string.card_stairs) to flightsText(e.extra.toInt())
        TKind.STEPS -> stringResource(R.string.tl_steps) to "%,d".format(e.ref)
        TKind.WORKOUT -> s.workouts.firstOrNull { it.id == e.ref }?.let { w -> workoutTitle(ctx, w) to "${lengthText(w, 0)} · ~${kcal(w, metKg(s), 0)} kcal" } ?: ("🏋️" to "")
        TKind.COINS -> "+${e.ref} 🥕" to coinReason(e.text)
        TKind.BADGE -> stringResource(R.string.tl_badge) to (BADGES.firstOrNull { it.id == e.text }?.let { it.emoji + " " + badgeName(it) } ?: "")
        TKind.READ -> androidx.compose.ui.res.pluralStringResource(R.plurals.rh_n_pages, e.extra.toInt(), e.extra.toInt()) to e.text
        TKind.HABIT -> e.text.substringAfter('|') to stringResource(R.string.hb_done)
        TKind.TASK -> e.text to stringResource(R.string.tk_done)
        TKind.CRAVING -> stringResource(if (e.text == "sweet") R.string.cr_sweet else R.string.cr_salty) to stringResource(if (e.extra == 1L) R.string.cr_ate else R.string.cr_passed)
        TKind.PLAN_MEAL -> (remember(e.text) { MealDb.options(ctx, s).firstOrNull { it.key == e.text }?.name } ?: e.text) to
            stringArrayResource(R.array.plan_slots).getOrElse(e.ref.toInt()) { "" }
        TKind.PLAN_MED -> (s.meds.firstOrNull { it.id == e.ref }?.name ?: "💊") to stringResource(R.string.tl_due)
        TKind.PLAN_WORKOUT -> stringResource(R.string.tl_plan_workout) to stringResource(R.string.tl_n_exercises, e.extra.toInt())
    }
}

/** Which full page a line opens (null: none). */
private sealed interface TOpen {
    data class FastP(val f: Fast) : TOpen; data class MealP(val m: Meal) : TOpen; data class WaterP(val d: Drink) : TOpen
    data class WaterG(val first: Long) : TOpen
    data class WorkoutP(val w: Workout) : TOpen
    data object Meds : TOpen; data object Glucose : TOpen; data object Weight : TOpen; data object Sleep : TOpen
    data object Reading : TOpen; data object Cravings : TOpen; data class HabitP(val id: Long) : TOpen; data class TaskP(val id: Long) : TOpen
}

/** The full page for a line (edit or delete is done there). */
@Composable
private fun OpenPage(s: AppState, o: TOpen, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    when (o) {
        is TOpen.FastP -> FastPage(s, o.f, onDismiss)
        is TOpen.MealP -> MealDialog(o.m, o.m.at, onDismiss) { onDismiss() }
        is TOpen.WaterP -> WaterDialog(o.d, s.settings.glassMl, onDismiss) { ml -> App.store.update { editDrink(it, o.d.id, ml) }; onDismiss() }
        is TOpen.WaterG -> DrinkGroupDialog(s, o.first, onDismiss)
        is TOpen.WorkoutP -> WorkoutPage(s, o.w, onDismiss)
        TOpen.Meds -> MedsDialog(s, onDismiss)
        TOpen.Glucose -> GlucosePage(s, onDismiss)
        TOpen.Weight -> WeightMapDialog(s, onDismiss)
        TOpen.Sleep -> SleepMapDialog(s, System.currentTimeMillis(), zone, onDismiss)
        // Shown by the app root; this only opens them.
        TOpen.Reading -> LaunchedEffect(Unit) { readingPage.value = true; onDismiss() }
        is TOpen.HabitP -> LaunchedEffect(Unit) { habitPage.value = o.id; onDismiss() }
        is TOpen.TaskP -> LaunchedEffect(Unit) { taskPage.value = o.id; onDismiss() }
        TOpen.Cravings -> LaunchedEffect(Unit) { cravingsPage.value = true; onDismiss() }
    }
}

private fun openFor(s: AppState, e: TEntry): TOpen? = when (e.kind) {
    TKind.FAST_START, TKind.FAST_END -> s.fasts.firstOrNull { it.id == e.ref }?.let { TOpen.FastP(it) }
    TKind.MEAL -> s.meals.firstOrNull { it.id == e.ref }?.let { TOpen.MealP(it) }
    TKind.WATER -> e.text.toIntOrNull()?.let { TOpen.WaterG(e.ref) } ?: s.drinks.firstOrNull { it.id == e.ref }?.let { TOpen.WaterP(it) }
    TKind.WORKOUT, TKind.STAIRS -> s.workouts.firstOrNull { it.id == e.ref }?.let { TOpen.WorkoutP(it) }
    TKind.MED, TKind.PLAN_MED -> TOpen.Meds
    TKind.GLUCOSE -> TOpen.Glucose
    TKind.WEIGHT -> TOpen.Weight
    TKind.SLEEP -> TOpen.Sleep
    TKind.READ -> TOpen.Reading
    TKind.CRAVING -> TOpen.Cravings
    TKind.HABIT -> TOpen.HabitP(e.ref)
    TKind.TASK -> TOpen.TaskP(e.ref)
    else -> null
}

/** One line: time, the day's line with a coloured dot (dashed when planned), emoji, title and detail. */
@Composable
private fun EntryRow(s: AppState, e: TEntry, zone: ZoneId, onOpen: (() -> Unit)?) {
    val colour = kindArea(e.kind)?.let { areaColour(it) } ?: MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.outlineVariant
    val (title, detail) = entryText(s, e, zone)
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier), verticalAlignment = Alignment.CenterVertically) {
        Text(fmtClock(e.at, zone), Modifier.width(52.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Canvas(Modifier.width(24.dp).height(52.dp)) {
            val x = size.width / 2
            drawLine(line, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx(), pathEffect = if (e.planned) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null)
            if (e.planned) drawCircle(colour, 6.dp.toPx(), Offset(x, size.height / 2), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            else drawCircle(colour, 6.dp.toPx(), Offset(x, size.height / 2))
        }
        Text(kindEmoji(e), Modifier.padding(start = 6.dp, end = 8.dp))
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = if (e.planned) FontWeight.Normal else FontWeight.SemiBold, maxLines = 2,
                color = if (e.planned) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

@Composable
private fun NowLine() = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(stringResource(R.string.tl_now), Modifier.width(52.dp), style = MaterialTheme.typography.labelMedium, color = LocalAccentText.current, fontWeight = FontWeight.Bold)
    Box(Modifier.weight(1f).height(2.dp).background(LocalAccentText.current))
}

/**
 * The timeline: today at the top (what was done, the "now" line, then what is still planned, dashed), then each earlier
 * day below with its date as a header that stays on top. Scrolling down loads more days; the calendar jumps to a day.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TimelineList(s: AppState, modifier: Modifier = Modifier, header: (@Composable () -> Unit)? = null) {
    val zone = ZoneId.systemDefault()
    val now = rememberNow()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    var shown by remember { mutableIntStateOf(14) } // days loaded
    val ledger = remember(s.fasts, s.workouts, s.drinks, s.stepCounts, s.weights, s.reads, s.settings.readGoal, s.habits) { if (s.has(Module.WARDROBE)) coinLedger(s, zone, now) else emptyList() }
    // The first day anything was logged: no loading past it.
    val first = remember(s) { firstLogDay(s, zone) ?: today }
    val maxDays = java.time.temporal.ChronoUnit.DAYS.between(first, today).toInt() + 1
    // Past days with nothing logged are left out; today always shows.
    val days = remember(s, shown, today, now / 60_000) {
        (0 until minOf(shown, maxDays)).map { today.minusDays(it.toLong()) }.map { it to timelineDay(s, it, zone, now, ledger) }.filter { (d, l) -> d == today || l.isNotEmpty() }
    }
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf<TOpen?>(null) }
    var pick by remember { mutableStateOf(false) }
    var jumpTo by remember { mutableStateOf<LocalDate?>(null) }
    open?.let { OpenPage(s, it) { open = null } }
    LaunchedEffect(state) { // near the end: load two more weeks
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { if (it >= state.layoutInfo.totalItemsCount - 5 && shown < maxDays) shown += 14 }
    }
    val fmt = dateFmt("EEEE d MMMM")
    // Index of each day's header in the list (header + rows (+ now line today) + empty note).
    val headerIndex = remember(days) {
        var i = if (header != null) 1 else 0
        days.map { (d, l) -> val at = i; i += 1 + l.size + (if (d == today) 1 + (if (l.isEmpty()) 1 else 0) else 0); d to at }.toMap()
    }
    LaunchedEffect(jumpTo, headerIndex) {
        val d = jumpTo ?: return@LaunchedEffect
        val want = java.time.temporal.ChronoUnit.DAYS.between(d, today).toInt() + 1
        if (want > shown && shown < maxDays) { shown = want + 7; return@LaunchedEffect }
        // That day, or the closest earlier day with something logged.
        (headerIndex[d] ?: headerIndex.filterKeys { it < d }.maxByOrNull { it.key }?.value)?.let { state.scrollToItem(it) }; jumpTo = null
    }
    if (pick) {
        val ps = rememberDatePickerState(System.currentTimeMillis())
        DatePickerDialog({ pick = false }, confirmButton = { TextButton({
            ps.selectedDateMillis?.let { jumpTo = Instant.ofEpochMilli(it).atZone(ZoneId.of("UTC")).toLocalDate().coerceAtMost(today) }; pick = false
        }) { Text(stringResource(R.string.ok)) } }, dismissButton = { TextButton({ pick = false }) { Text(stringResource(R.string.cancel)) } }) { DatePicker(ps) }
    }
    LazyColumn(modifier, state = state) {
        if (header != null) item { header() }
        for ((d, list) in days) {
            stickyHeader(key = "h$d") {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (d == today) stringResource(R.string.today) else fmt.format(d).replaceFirstChar { it.uppercase() }, Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium, color = LocalAccentText.current, fontWeight = FontWeight.Bold)
                        IconButton({ pick = true }) { Icon(Icons.Rounded.CalendarMonth, stringResource(R.string.tl_jump), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
            // Most recent first: later today's plan on top, then the now line, then what was logged, newest first.
            val past = list.filter { !it.planned }.reversed(); val plan = list.filter { it.planned }.reversed()
            if (d == today) {
                val planKeys = uniqueKeys(plan.map { "p${it.kind}${it.at}${it.ref}" })
                items(plan.size, key = { planKeys[it] }) { n -> val e = plan[n]
                    EntryRow(s, e, zone, when (e.kind) {
                        TKind.PLAN_MEAL -> { { openTab.value = Tab.FOOD } }
                        TKind.PLAN_WORKOUT -> { { openExercise() } }
                        else -> openFor(s, e)?.let { o -> { open = o } }
                    })
                }
                item(key = "now") { Box(Modifier.padding(horizontal = 16.dp)) { NowLine() } }
                if (list.isEmpty()) item(key = "e$d") {
                    Text(stringResource(R.string.tl_nothing), Modifier.padding(start = 92.dp, top = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val pastKeys = uniqueKeys(past.map { "${it.kind}${it.at}${it.ref}${it.text}" })
            items(past.size, key = { pastKeys[it] }) { n -> val e = past[n]; EntryRow(s, e, zone, openFor(s, e)?.let { o -> { open = o } }) }
        }
    }
}

/** Full-screen timeline (from the Home card). */
@Composable
fun TimelinePage(s: AppState, onDismiss: () -> Unit) = Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                Text(stringResource(R.string.tl_title), style = MaterialTheme.typography.titleLarge)
            }
            TimelineList(s, Modifier.fillMaxSize().padding(horizontal = 8.dp))
        }
    }
}

/** Home card: today's last few things and what comes next; tap for the whole timeline. */
@Composable
fun TimelineCard(s: AppState, now: Long, zone: ZoneId) {
    var page by remember { mutableStateOf(false) }
    if (page) TimelinePage(s) { page = false }
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val list = remember(s, today, now / 60_000) { timelineDay(s, today, zone, now) }
    val past = list.filter { !it.planned }; val next = list.firstOrNull { it.planned }
    if (LocalHalf.current) {
        HalfCard(Icons.Rounded.Timeline, stringResource(R.string.tl_title), stringResource(R.string.tl_today_n, past.size),
            past.lastOrNull()?.let { fmtClock(it.at, zone) + " " + kindEmoji(it) }, onClick = { page = true }) {}
        return
    }
    Card(Modifier.fillMaxWidth().clickable { page = true }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CardHeader(Icons.Rounded.Timeline, stringResource(R.string.tl_title))
            // Most recent first, like the full timeline: what comes next, now, then the last three.
            next?.let { EntryRow(s, it, zone, null) }
            Box(Modifier.padding(start = 0.dp)) { NowLine() }
            if (past.isEmpty()) Text(stringResource(R.string.tl_nothing), style = MaterialTheme.typography.bodySmall)
            for (e in past.takeLast(3).reversed()) EntryRow(s, e, zone, null)
            Text(stringResource(R.string.tl_open), style = MaterialTheme.typography.labelLarge, color = LocalAccentText.current, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** The drinks grouped with [firstId] (as the timeline and the ring group them), as they are now. */
fun drinkGroup(s: AppState, firstId: Long): List<Drink> = drinkGroups(s.drinks).firstOrNull { g -> g.any { it.id == firstId } }.orEmpty()

/** A group of drinks: each one to edit on its own (a delete inside shrinks the group). */
@Composable
fun DrinkGroupDialog(s: AppState, firstId: Long, onDismiss: () -> Unit) {
    var editing by remember { mutableStateOf<Drink?>(null) }
    val group = drinkGroup(s, firstId)
    editing?.let { d -> WaterDialog(d, s.settings.glassMl, { editing = null }) { ml -> App.store.update { editDrink(it, d.id, ml) }; editing = null } }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.card_water)) },
        text = { Column { if (group.isEmpty()) Text(stringResource(R.string.tl_nothing)) else DrinkRows(listOf(group), ZoneId.systemDefault(), startOpen = true) { editing = it } } },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.close)) } })
}
