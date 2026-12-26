package com.cavylife

import java.time.Instant
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt

/** Body stages by minutes fasted. Estimates only (sources disagree on exact times). */
enum class Stage(val fromMin: Int) {
    FED(0), SUGAR_DROP(240), GLYCOGEN(480), FAT_BURN(720), KETOSIS(960),
    DEEP_KETOSIS(1080), AUTOPHAGY(1440), LONG(2160), EXTENDED(2880),
}

fun stageAt(elapsedMin: Long): Stage = Stage.entries.last { it.fromMin <= elapsedMin.coerceAtLeast(0) }
fun nextStage(s: Stage): Stage? = Stage.entries.getOrNull(s.ordinal + 1)
fun elapsedMin(f: Fast, now: Long): Long = ((f.end ?: now) - f.start) / 60_000

/** New goal for the next fast and the running one (12h .. max). Finished fasts keep theirs. */
fun setGoal(s: AppState, min: Int): AppState {
    val g = min.coerceIn(720, maxFast(s))
    return s.copy(goalMin = g, fasts = s.fasts.map { if (it.end == null) it.copy(goalMin = g) else it })
}

/** Max fast is 12-48h; lowering it pulls the goal (and the running fast) down with it. */
fun setMaxFast(s: AppState, max: Int): AppState {
    val m = max.coerceIn(720, MAX_FAST)
    val withMax = s.copy(settings = s.settings.copy(maxFastMin = m))
    return if (s.goalMin > m || (s.activeFast?.goalMin ?: 0) > m) setGoal(withMax, minOf(s.goalMin, m)) else withMax
}

/** "Calm to power": one colour per stage (ring, stage text, widget bar, notification). */
fun stageColor(st: Stage): Long = when (st) {
    Stage.FED -> 0xFF4A90D9; Stage.SUGAR_DROP -> 0xFF2BB3A8; Stage.GLYCOGEN -> 0xFF4CAF50; Stage.FAT_BURN -> 0xFF9CCC3C
    Stage.KETOSIS -> 0xFFF2C12E; Stage.DEEP_KETOSIS -> 0xFFF28C28; Stage.AUTOPHAGY -> 0xFFE86AA6; Stage.LONG, Stage.EXTENDED -> 0xFFE8505B
}

fun startingGoal(e: Experience) = when (e) { Experience.NEW -> 720; Experience.SOME -> 840; Experience.EXPERIENCED -> 960 }

/** Guide length of the eating window; 0 when the goal is a day or longer. */
fun windowTargetMin(goalMin: Int) = max(0, 1440 - goalMin)
/** The window starts at the first meal after the fast (none yet: null). Uses the current plan's goal,
 *  so switching 18:6 -> 16:8 mid-window gives 8h at once. */
fun windowEnd(lastEnded: Fast, goalMin: Int, meals: List<Meal>): Long? {
    val end = lastEnded.end ?: return null
    val w = windowTargetMin(goalMin)
    if (w == 0) return null
    val first = meals.filter { it.at >= end }.minOfOrNull { it.at } ?: return null
    return first + w * 60_000L
}

fun waterTargetMl(s: AppState): Int {
    s.settings.waterTargetMl?.let { return it }
    if (s.weights.isEmpty()) return 2000
    return ((refKg(s, System.currentTimeMillis()) * 35) / 50.0).roundToInt() * 50
}

fun waterTodayMl(drinks: List<Drink>, now: Long, zone: ZoneId): Int {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return drinks.filter { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() == today }.sumOf { it.ml }
}

enum class EditError { START_IN_FUTURE, END_BEFORE_START, OVERLAPS_PREVIOUS, ALREADY_FASTING, NOT_FASTING }

sealed interface EditResult {
    data class Ok(val state: AppState) : EditResult
    data class Err(val reason: EditError) : EditResult
}

/** Make room for a fast starting at [start]: finished fasts that end after it are cut back to it, or dropped if they start after it. */
fun trimOverlaps(s: AppState, start: Long, keepId: Long? = null): AppState = s.copy(fasts = s.fasts.mapNotNull { f ->
    when {
        f.id == keepId || f.end == null || f.end <= start -> f
        f.start >= start -> null
        else -> f.copy(end = start)
    }
})

fun startFast(s: AppState, start: Long, now: Long): EditResult {
    if (s.activeFast != null) return EditResult.Err(EditError.ALREADY_FASTING)
    if (start > now) return EditResult.Err(EditError.START_IN_FUTURE)
    // Starting before the last fast's recorded end means it really ended earlier: shorten it.
    val t = trimOverlaps(s, start)
    val id = max(now, (s.fasts.maxOfOrNull { it.id } ?: 0) + 1)
    return EditResult.Ok(t.copy(fasts = t.fasts + Fast(id, start, null, minOf(s.goalMin, maxFast(s)))))
}

fun endFast(s: AppState, end: Long, now: Long, hunger: Int?, energy: Int?, mood: Int?, note: String): EditResult {
    val f = s.activeFast ?: return EditResult.Err(EditError.NOT_FASTING)
    if (end > now) return EditResult.Err(EditError.START_IN_FUTURE)
    if (end < f.start) return EditResult.Err(EditError.END_BEFORE_START)
    val done = f.copy(end = end, hunger = hunger, energy = energy, mood = mood, note = note)
    return EditResult.Ok(s.copy(fasts = s.fasts.map { if (it.id == f.id) done else it }))
}

/** The longest fast the app plans for (48 h). */
const val MAX_FAST = 2880

/** Undo "End fast": the last fast runs again, if it ended under 30 min ago and nothing was eaten or started since. */
fun resumeFast(s: AppState, now: Long): AppState? {
    if (s.activeFast != null) return null
    val f = s.fasts.filter { it.end != null }.maxByOrNull { it.end!! } ?: return null
    if (now - f.end!! > 30 * 60_000L || s.meals.any { it.at >= f.end }) return null
    return s.copy(fasts = s.fasts.map { if (it.id == f.id) it.copy(end = null, hunger = null, energy = null, mood = null) else it })
}

/** Change the times of any fast (end = null: running; a finished fast can carry on only if it is the latest). */
fun editFast(s: AppState, id: Long, start: Long, end: Long?, now: Long): EditResult {
    val f = s.fasts.firstOrNull { it.id == id } ?: return EditResult.Err(EditError.NOT_FASTING)
    if (start > now || (end != null && end > now)) return EditResult.Err(EditError.START_IN_FUTURE)
    if (end != null && end < start) return EditResult.Err(EditError.END_BEFORE_START)
    if (end == null && f.end != null && s.activeFast != null) return EditResult.Err(EditError.ALREADY_FASTING)
    if (end == null && f.end != null && s.fasts.any { it.id != id && it.start > f.start }) return EditResult.Err(EditError.OVERLAPS_PREVIOUS)
    // The running fast wins: earlier fasts it now overlaps are shortened. Finished fasts may not overlap.
    if (end == null) return EditResult.Ok(trimOverlaps(s, start, id).let { t -> t.copy(fasts = t.fasts.map { if (it.id == id) it.copy(start = start, end = null) else it }) })
    val others = s.fasts.filter { it.id != id }
    // Fasts may not overlap any other fast.
    val myEnd = end ?: Long.MAX_VALUE
    if (others.any { start < (it.end ?: Long.MAX_VALUE) && it.start < myEnd }) return EditResult.Err(EditError.OVERLAPS_PREVIOUS)
    return EditResult.Ok(s.copy(fasts = s.fasts.map { if (it.id == id) it.copy(start = start, end = end) else it }))
}

fun addDrink(s: AppState, ml: Int, at: Long): AppState {
    val id = max(at, (s.drinks.maxOfOrNull { it.id } ?: 0) + 1)
    return s.copy(drinks = s.drinks + Drink(id, at, ml))
}
fun editDrink(s: AppState, id: Long, ml: Int) = s.copy(drinks = s.drinks.map { if (it.id == id) it.copy(ml = ml) else it })
fun deleteDrink(s: AppState, id: Long) = s.copy(drinks = s.drinks.filter { it.id != id })

/** Drinks a few minutes apart shown as one (each still editable inside): each drink joins the one before if within [gapMin]. Oldest first. */
fun drinkGroups(drinks: List<Drink>, gapMin: Int = 20): List<List<Drink>> {
    val out = mutableListOf<MutableList<Drink>>()
    for (d in drinks.sortedBy { it.at }) out.lastOrNull()?.takeIf { d.at - it.last().at <= gapMin * 60_000L }?.add(d) ?: out.add(mutableListOf(d))
    return out
}

fun tapHungry(s: AppState, at: Long): AppState {
    val f = s.activeFast ?: return s
    return s.copy(hunger = s.hunger + HungerTap(at, f.id))
}

fun logMeal(s: AppState, at: Long, size: Int, note: String = "", carbs: Int? = null) = s.copy(meals = (s.meals + Meal(at, at, size, note.trim(), carbs)).sortedBy { it.at })
/**
 * A new meal saved from the meal dialog, with its foods: while fasting (and after the fast started) the fast ends at the
 * meal's time. Returns the new state and the id of the fast it ended (null if none), for "how did it go".
 */
fun saveNewMeal(s: AppState, at: Long, size: Int, note: String, carbs: Int?, foods: List<FoodEntry>, now: Long): Pair<AppState, Long?> {
    val f = s.activeFast?.takeIf { at >= it.start }
    val ended = f?.let { (endFast(s, at, now, null, null, null, "") as? EditResult.Ok)?.state }
    val meal = logMeal(ended ?: s, at, size, note, carbs)
    return (if (foods.isEmpty()) meal else addFoods(meal, at, foods)) to f?.id?.takeIf { ended != null }
}

/** How an ended fast went (hunger, energy, mood 1–5, a note), told after it ended. */
fun rateFast(s: AppState, id: Long, hunger: Int, energy: Int, mood: Int, note: String) =
    s.copy(fasts = s.fasts.map { if (it.id == id) it.copy(hunger = hunger, energy = energy, mood = mood, note = note.trim()) else it })
fun editMeal(s: AppState, m: Meal) = s.copy(meals = s.meals.map { if (it.id == m.id) m else it }.sortedBy { it.at })
fun deleteMeal(s: AppState, id: Long) = s.copy(meals = s.meals.filter { it.id != id })

/** Today's meals, newest first. */
fun todayMeals(s: AppState, now: Long, zone: ZoneId): List<Meal> {
    val day = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return s.meals.filter { java.time.Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() == day }.sortedByDescending { it.at }
}

enum class MealTipKind { LATE_MEALS, WINDOW_UNUSED, FIRST_MEAL, START_FROM_MEAL, MANY_SNACKS }

/** A meal-based tip; [a]/[b] are numbers for the text (count, minutes of day, minutes). */
data class MealTip(val kind: MealTipKind, val a: Int = 0, val b: Int = 0)

private const val DAY_MS = 86_400_000L

private fun median(l: List<Int>) = l.sorted()[l.size / 2]

/** The meals card when there is nothing to fix: meals logged in 7 days, usual first meal (minutes), window used (median minutes). */
data class MealSummary(val meals7: Int, val firstMeal: Int?, val windowUsed: Int?)

fun mealSummary(s: AppState, now: Long, zone: ZoneId): MealSummary {
    val meals = s.meals.filter { it.at in (now - 14 * DAY_MS)..now }
    val firsts = meals.groupBy { java.time.Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.values
        .map { d -> java.time.Instant.ofEpochMilli(d.minOf { it.at }).atZone(zone).let { it.hour * 60 + it.minute } }
    val windowMin = windowTargetMin(s.goalMin)
    val spans = s.fasts.filter { it.end != null }.sortedBy { it.start }.takeLast(7).mapNotNull { f ->
        val inWin = meals.filter { it.at >= f.end!! && it.at <= f.end + windowMin * 60_000L }
        if (inWin.isEmpty()) null else ((inWin.maxOf { it.at } - f.end!!) / 60_000L).toInt()
    }
    return MealSummary(meals.count { it.at > now - 7 * DAY_MS }, if (firsts.size >= 3) median(firsts) else null, if (spans.size >= 2) median(spans) else null)
}

/** How fasting fits the meals of the last two weeks (window fit, first meal, fast start, snacks). */
fun mealTips(s: AppState, now: Long, zone: ZoneId): List<MealTip> {
    val out = mutableListOf<MealTip>()
    val meals = s.meals.filter { it.at in (now - 14 * DAY_MS)..now }
    if (meals.isEmpty()) return out
    val done = s.fasts.filter { it.end != null }.sortedBy { it.start }
    val windowMin = windowTargetMin(s.goalMin)
    // Meals after the eating window closed, before the next fast (last 7 days).
    // Next fast start found once per fast (binary search), not per meal; only fasts whose gap reaches the last 7 days matter.
    val starts = s.fasts.map { it.start }.sorted()
    val recent = done.map { f ->
        val i = starts.binarySearch(f.end!!).let { if (it >= 0) it + 1 else -it - 1 }
        f.end + windowMin * 60_000L + 30 * 60_000L to (starts.getOrNull(i) ?: Long.MAX_VALUE)
    }.filter { it.second > now - 7 * DAY_MS }
    val late = meals.filter { m -> m.at > now - 7 * DAY_MS && recent.any { (after, nextStart) -> m.at > after && m.at < nextStart } }
    if (late.size >= 3 && s.goalMin > 12 * 60) out += MealTip(MealTipKind.LATE_MEALS, late.size, s.goalMin - 60)
    // Windows where the meals took less than half the time allowed.
    val spans = done.takeLast(7).mapNotNull { f ->
        val inWin = meals.filter { it.at >= f.end!! && it.at <= f.end + windowMin * 60_000L }
        if (inWin.isEmpty()) null else ((inWin.maxOf { it.at } - f.end!!) / 60_000L).toInt()
    }
    if (spans.size >= 3 && windowMin >= 120 && spans.all { it <= windowMin / 2 }) out += MealTip(MealTipKind.WINDOW_UNUSED, median(spans) / 60 + 1, s.goalMin + 60)
    // Usual first meal of the day → when to start fasting.
    val firsts = meals.groupBy { java.time.Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }.values
        .map { d -> java.time.Instant.ofEpochMilli(d.minOf { it.at }).atZone(zone).let { it.hour * 60 + it.minute } }
    s.profile?.let { p ->
        if (firsts.size >= 4) {
            val first = median(firsts)
            val start = (first + windowMin) % 1440
            val diff = kotlin.math.abs(start - p.usualStartMin).let { minOf(it, 1440 - it) }
            if (diff >= 60) out += MealTip(MealTipKind.FIRST_MEAL, first, start)
        }
    }
    // Fasts started long after the last meal: the fast could count from the meal.
    val gaps = done.filter { it.start > now - 14 * DAY_MS }.mapNotNull { f ->
        meals.filter { it.at < f.start && it.at > f.start - 6 * 3_600_000L }.maxOfOrNull { it.at }?.let { ((f.start - it) / 60_000L).toInt() }
    }
    if (gaps.size >= 3 && median(gaps) >= 45) out += MealTip(MealTipKind.START_FROM_MEAL, median(gaps))
    // Many snacks yesterday.
    val yesterday = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate().minusDays(1)
    val y = s.meals.filter { java.time.Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() == yesterday }
    if (y.count { it.size == 0 } >= 3 || y.size >= 5) out += MealTip(MealTipKind.MANY_SNACKS, y.size)
    return out
}

/** The last meal in the 6 hours before [now]: a fast started now probably began then. */
fun lastMealBefore(s: AppState, now: Long) = s.meals.filter { it.at <= now && it.at > now - 6 * 3_600_000L }.maxByOrNull { it.at }
