package com.cavylife

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// ---- Popups on open: "try this" for things not used yet, and advice from your own data ----

private const val DAY = 86_400_000L

/** [advice]: comes from your data (may return after a week); else a part of the app never used (after a month). [go] opens it. */
class Hint(val id: String, val emoji: String, val title: Int, val text: Int, val advice: Boolean = false,
           val due: (AppState, Long, ZoneId) -> Boolean, val go: () -> Unit)

private fun me(area: Int): () -> Unit = { openMeArea.value = area; openTab.value = Tab.ME }
private fun tab(t: Tab): () -> Unit = { openTab.value = t }
private fun AppState.food() = has(Module.FOOD) && food.profile != null

/** Average protein of the last 3 days with foods logged (today is not over yet), or null with fewer. */
private fun protein3(s: AppState, now: Long, zone: ZoneId): Double? {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val l = (1L..7L).map { foodDay(s.meals, today.minusDays(it), zone) }.filter { it.total.k > 0 && it.unknown == 0 }.take(3)
    return if (l.size < 3) null else l.sumOf { it.total.p } / 3
}

val HINTS = listOf(
    Hint("reading", "📖", R.string.hi_reading_t, R.string.hi_reading, due = { s, _, _ -> !s.has(Module.READING) || s.books.isEmpty() && s.reads.isEmpty() }) {
        App.store.update { it.copy(settings = it.settings.copy(modulesOn = it.settings.modulesOn + Module.READING.name)) }; readingPage.value = true },
    Hint("cravings", "🍬", R.string.hi_cravings_t, R.string.hi_cravings, due = { s, _, _ -> s.has(Module.FOOD) && s.cravings.isEmpty() }) { cravingsPage.value = true },
    Hint("food", "🍽️", R.string.hi_food_t, R.string.hi_food, due = { s, _, _ -> s.has(Module.FOOD) && s.food.profile == null }, go = tab(Tab.FOOD)),
    Hint("scan", "🏷️", R.string.hi_scan_t, R.string.hi_scan, due = { s, _, _ -> s.food() && s.food.mine.none { it.id.startsWith("b") } }, go = tab(Tab.FOOD)),
    Hint("mealplan", "📅", R.string.hi_mealplan_t, R.string.hi_mealplan, due = { s, _, _ -> s.food() && s.food.plan.isEmpty() }, go = tab(Tab.FOOD)),
    Hint("recipes", "📋", R.string.hi_recipes_t, R.string.hi_recipes, due = { s, _, _ -> s.food() && s.food.recipes.isEmpty() && s.meals.count { it.foods.size > 1 } >= 5 }, go = tab(Tab.FOOD)),
    Hint("shopping", "🛒", R.string.hi_shopping_t, R.string.hi_shopping, due = { s, _, _ -> s.has(Module.SHOPPING) && s.shop.items.isEmpty() && s.shop.trips.isEmpty() }) { shoppingPage.value = true },
    Hint("habits", "✅", R.string.hi_habits_t, R.string.hi_habits, due = { s, _, _ -> s.has(Module.HABITS) && s.habits.list.isEmpty() }) { openTab.value = Tab.HABITS; habitAdd.value = true },
    Hint("tasks", "☑️", R.string.hi_tasks_t, R.string.hi_tasks, due = { s, _, _ -> s.has(Module.TASKS) && s.tasks.items.isEmpty() && s.tasks.past.isEmpty() }) { tasksPage.value = true },
    Hint("notes", "🗒️", R.string.hi_notes_t, R.string.hi_notes, due = { s, _, _ -> s.has(Module.NOTES) && s.notes.items.isEmpty() }) { notesPage.value = true },
    Hint("breath", "🌬️", R.string.hi_breath_t, R.string.hi_breath, due = { s, _, _ -> s.has(Module.HABITS) && s.habits.calm.isEmpty() }) { calmPage.value = "breath" },
    Hint("maker", "🏋️", R.string.hi_maker_t, R.string.hi_maker, due = { s, _, _ -> s.has(Module.EXERCISE) && s.workouts.none { it.activity != Activity.STAIRS } }) {
        openMaker(single = true); openExercise() },
    Hint("routines", "📋", R.string.hi_routines_t, R.string.hi_routines, due = { s, _, _ -> s.has(Module.EXERCISE) && s.routines.isEmpty() && s.workouts.count { it.activity == Activity.WEIGHTS } >= 5 }, go = ::openExercise),
    Hint("stairs", "🪜", R.string.hi_stairs_t, R.string.hi_stairs, due = { s, _, _ -> s.has(Module.EXERCISE) && s.workouts.none { it.activity == Activity.STAIRS } }) { stairsPage.value = true },
    Hint("games", "🎮", R.string.hi_games_t, R.string.hi_games, due = { s, _, _ -> s.settings.tama.carrots.isEmpty() }) { gamesOpen.value = true },
    Hint("wardrobe", "🎩", R.string.hi_wardrobe_t, R.string.hi_wardrobe, due = { s, _, z -> s.has(Module.WARDROBE) && s.owned.isEmpty() && coins(s, z) >= ITEMS.filter { it.price > 0 }.minOf { it.price } }) { wardrobeOpen.value = true },
    Hint("measures", "📏", R.string.hi_measures_t, R.string.hi_measures, due = { s, _, _ -> s.has(Module.BODY) && s.measures.isEmpty() && s.weights.size >= 3 }) { progressPage.value = R.string.p_body; openTab.value = Tab.PROGRESS },
    Hint("health", "⌚", R.string.hi_health_t, R.string.hi_health, due = { s, _, _ -> !s.settings.healthConnect }, go = me(R.string.hc_title)),
    Hint("heart", "❤️", R.string.hi_heart_t, R.string.hi_heart, due = { s, _, _ -> s.settings.healthConnect && !s.has(Module.HEART) }, go = me(R.string.me_modules)),
    Hint("dial", "🕐", R.string.hi_dial_t, R.string.hi_dial, due = { s, _, _ -> !s.settings.homeDial }, go = me(R.string.me_look)),
    // Advice from your own numbers.
    Hint("backup", "💾", R.string.hi_backup_t, R.string.hi_backup, true, { s, _, _ -> s.settings.backupTree == null && !DriveSync.enabled(App.instance) }, me(R.string.me_backup)),
    Hint("water", "💧", R.string.hi_water_t, R.string.hi_water, true, { s, now, z ->
        val today = Instant.ofEpochMilli(now).atZone(z).toLocalDate()
        s.has(Module.WATER) && s.drinks.any { it.at < now - 3 * DAY } && s.drinks.any { it.at > now - 4 * DAY } &&
            (1L..3L).all { d -> s.drinks.filter { Instant.ofEpochMilli(it.at).atZone(z).toLocalDate() == today.minusDays(d) }.sumOf { it.ml } < waterTargetMl(s) * 0.6 } }, me(R.string.me_water)),
    Hint("weigh", "⚖️", R.string.hi_weigh_t, R.string.hi_weigh, true, { s, now, _ -> s.has(Module.BODY) && (s.weights.maxOfOrNull { it.at } ?: now) < now - 14 * DAY }) { progressPage.value = R.string.p_body; openTab.value = Tab.PROGRESS },
    Hint("move", "🏃", R.string.hi_move_t, R.string.hi_move, true, { s, now, _ -> s.has(Module.EXERCISE) && s.workouts.size >= 3 && s.workouts.maxOf { it.start } < now - 5 * DAY }, ::openExercise),
    Hint("protein", "🥚", R.string.hi_protein_t, R.string.hi_protein, true, { s, now, z -> s.has(Module.FOOD) && protein3(s, now, z)?.let { p -> foodTargets(s, now, z)?.let { p < it.p * 0.7 } } == true }, tab(Tab.FOOD)),
    Hint("sweets", "🍓", R.string.hi_sweets_t, R.string.hi_sweets, true, { s, now, _ -> s.has(Module.FOOD) && cravingCount(s.cravings, true, now - 7 * DAY).first >= 4 }) { cravingsPage.value = true },
    Hint("readmore", "📚", R.string.hi_readmore_t, R.string.hi_readmore, true, { s, now, _ -> s.has(Module.READING) && openBooks(s).isNotEmpty() && (s.reads.maxOfOrNull { it.at } ?: now) < now - 3 * DAY }) { readingPage.value = true },
)

/** What could be shown now: at most one popup a day, none in the first days, none shown again too soon. */
fun hintsDue(s: AppState, now: Long, zone: ZoneId): List<Hint> {
    val st = s.settings
    if (!st.hints || s.profile == null || st.openDays < 3 || st.tama.on || s.serious() || s.activeWorkout != null || now - st.hintAt < 20 * 3_600_000L) return emptyList()
    return HINTS.filter { h -> (st.hintSeen[h.id] ?: 0) < now - (if (h.advice) 7 else 30) * DAY && h.due(s, now, zone) }
}

/** Carrots, badges, a new level or last week's recap are waiting to be shown: those come first. */
private fun rewardWaiting(s: AppState, now: Long, zone: ZoneId): Boolean =
    s.settings.recapSeen < lastMonday(LocalDate.now(zone)).toEpochDay() || s.settings.levelSeen < levelOf(xp(s, zone)).n ||
        s.has(Module.WARDROBE) && (s.coinKeys == null || newEntries(coinLedger(s, zone, now), s.coinKeys).isNotEmpty() || newBadges(s, earnedBadges(stats(s, now, zone))).isNotEmpty())

private fun mark(id: String, at: Long, now: Long) = App.store.update { it.copy(settings = it.settings.copy(hintAt = now, hintSeen = it.settings.hintSeen + (id to at))) }

/** One random hint a moment after the app is opened. */
@Composable
fun HintPopup() {
    var hint by remember { mutableStateOf<Hint?>(null) }
    LaunchedEffect(tipSeed.intValue) { // a new value each time the app comes to the front
        kotlinx.coroutines.delay(1_500)
        val s = App.store.state.value; val now = System.currentTimeMillis(); val zone = ZoneId.systemDefault()
        if (hint != null || rewardWaiting(s, now, zone)) return@LaunchedEffect
        hint = hintsDue(s, now, zone).randomOrNull()?.also { mark(it.id, now, now) }
    }
    hint?.let { HintDialog(it) { hint = null } }
}

@Composable
fun HintDialog(h: Hint, onDismiss: () -> Unit) = AlertDialog(onDismiss,
    title = { Text(stringResource(h.title), Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
    text = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(h.emoji, style = MaterialTheme.typography.displaySmall)
            Text(stringResource(if (h.advice) R.string.hi_advice else R.string.hi_try), style = MaterialTheme.typography.labelLarge, color = LocalAccentText.current)
            Text(stringResource(h.text), textAlign = TextAlign.Center)
            TextButton({ mark(h.id, Long.MAX_VALUE, System.currentTimeMillis()); onDismiss() }) { Text(stringResource(R.string.hi_never)) }
        }
    },
    confirmButton = { Button({ onDismiss(); h.go() }) { Text(stringResource(if (h.advice) R.string.hi_go else R.string.hi_go_try)) } },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.not_now)) } })
