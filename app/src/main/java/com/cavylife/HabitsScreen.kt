package com.cavylife

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Inside the Habits tab: the exercise screens are open (Back returns to Habits). */
val exerciseOpen = mutableStateOf(false)
/** A page of Habits: "breath", "med", "mood", "thanks", "focus". */
val calmPage = mutableStateOf<String?>(null)
val habitPage = mutableStateOf<Long?>(null)
val habitAdd = mutableStateOf(false)

/** From anywhere: the exercise screens. */
fun openExercise() { exerciseOpen.value = true; openTab.value = Tab.HABITS }

private fun upd(f: (HabitState) -> HabitState) = App.store.update { it.copy(habits = f(it.habits)) }
private fun day(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
private fun euros(v: Double) = java.text.NumberFormat.getCurrencyInstance().apply { currency = java.util.Currency.getInstance("EUR") }.format(v)
private val MOODS = listOf("😣", "😕", "😐", "🙂", "😄")

/** Today's habits: those of today, and "X times a week" ones until the week is complete. */
private fun todays(st: HabitState, today: LocalDate) = st.list.filter { h -> dueOn(h, today) && (h.perWeek == 0 || st.mark(h.id, today) != null || weekCount(st, h, today) < h.perWeek) }

/** Everything the habits open over the screen: called once by the app root. */
@Composable
fun HabitDialogs(s: AppState) {
    habitPage.value?.let { id -> s.habits.list.firstOrNull { it.id == id }?.let { HabitPage(s, it) } }
    if (habitAdd.value) HabitAdd(s)
    when (calmPage.value) { "mood" -> MoodPage(s); "thanks" -> ThanksPage(s); "breath", "med", "focus" -> TimerPage(s, calmPage.value!!) }
    // The timer ends on any screen: sound here, a notification when the app is closed (Alarms).
    val ctx = LocalContext.current
    val t = s.habits.timer
    LaunchedEffect(t) {
        if (t == null) return@LaunchedEffect
        val late = System.currentTimeMillis() - t.end
        if (late < 0) delay(-late)
        if (!App.instance.foreground) return@LaunchedEffect // the alarm ends it, with a notification
        upd { endTimer(it, System.currentTimeMillis()) }
        if (late < 60_000) Sounds.rest(ctx, s.settings.restTone)
    }
}

/** Home card: today's habits, ticked right there. */
@Composable
fun HabitsCard(s: AppState, now: Long, zone: ZoneId) {
    val today = day(now, zone)
    val list = todays(s.habits, today)
    val done = list.count { s.habits.mark(it.id, today)?.done == true }
    val open = { openTab.value = Tab.HABITS }
    val title = stringResource(R.string.hb_today)
    if (LocalHalf.current) {
        HalfCard(Icons.Rounded.TaskAlt, title, if (list.isEmpty()) "–" else "$done / ${list.size}", if (list.isEmpty()) stringResource(R.string.hb_none_short) else null, onClick = open) {
            if (list.isNotEmpty()) LinearProgressIndicator({ done.toFloat() / list.size }, Modifier.fillMaxWidth(), color = areaColour(Area.HABITS))
        }
        return
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = open)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CardHeader(Icons.Rounded.TaskAlt, title, action = { if (list.isNotEmpty()) Text("$done / ${list.size}", fontWeight = FontWeight.Bold) })
            if (list.isEmpty()) Text(stringResource(R.string.hb_none_short), color = MaterialTheme.colorScheme.onSurfaceVariant)
            // Only what is left: the card stays small.
            for (h in list.filter { s.habits.mark(it.id, today).let { m -> m == null || !m.done && !m.skip } }.take(4)) HabitRow(s, h, today)
        }
    }
}

/** A habit on [d]: emoji, name, streak; tick it, or + for a number. */
@Composable
private fun HabitRow(s: AppState, h: Habit, d: LocalDate) {
    val st = s.habits
    val m = st.mark(h.id, d)
    val run = remember(st.marks, h, d) { streaks(st, h, d).first }
    Row(Modifier.fillMaxWidth().clickable { habitPage.value = h.id }, verticalAlignment = Alignment.CenterVertically) {
        Text(h.emoji, style = MaterialTheme.typography.titleLarge)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 6.dp)) {
            Text(h.name, fontWeight = FontWeight.SemiBold)
            val line = listOfNotNull(if (h.goal > 0) "${m?.n ?: 0} / ${h.goal} ${h.unit}".trim() else null,
                if (h.perWeek > 0) stringResource(R.string.hb_this_week, weekCount(st, h, d), h.perWeek) else null,
                if (m?.skip == true) stringResource(R.string.hb_day_off) else null,
                if (run > 1) (if (h.perWeek > 0) pluralStringResource(R.plurals.hb_weeks, run, run) else pluralStringResource(R.plurals.hb_days, run, run)) else null)
            if (line.isNotEmpty()) Text(line.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        fun set(n: Int) { upd { setMark(it, h, d, n, System.currentTimeMillis()) }; buzz() }
        if (h.goal > 0) {
            val step = maxOf(1, h.goal / 10)
            if ((m?.n ?: 0) > 0) IconButton({ set(m!!.n - step) }) { Icon(Icons.Rounded.Remove, stringResource(R.string.sh_less)) }
            FilledTonalIconButton({ set((m?.n ?: 0) + step) }) { Icon(if (m?.done == true) Icons.Rounded.Check else Icons.Rounded.Add, stringResource(R.string.sh_more)) }
        } else Checkbox(m?.done == true, { set(if (it) 1 else 0) })
    }
}

/** The small cards that open another page, two to a row unless changed in Arrange. */
val HABIT_TILES = setOf("tasks", "notes", "pc", "exercise", "read", "shopping", "water", "sleep", "steps", "stairs", "cravings", "meds", "games", "wardrobe").filter { PC_HERE || it != "pc" }.toSet()
val HABIT_CARDS = listOf("hb_list") + HABIT_TILES + listOf("hb_mind", "hb_quit", "hb_focus")

/** The Habits tab: today, the way to every other page, calm moments, things to quit, focus. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitsScreen(s: AppState, modifier: Modifier) {
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    val today = day(now, zone)
    val st = s.habits
    var quitEdit by remember { mutableStateOf<Quit?>(null) }
    var quitNew by remember { mutableStateOf(false) }
    var meds by remember { mutableStateOf(false) }
    var sleep by remember { mutableStateOf(false) }
    var water by remember { mutableStateOf(false) }
    var pc by remember { mutableStateOf(false) }
    if (pc) PcDialog { pc = false }
    Column(modifier.verticalScroll(rememberTopScroll(Tab.HABITS)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        val list = todays(st, today)
        val done = list.count { st.mark(it.id, today)?.done == true }
        // The way to the other pages.
        val tiles = buildMap<String, Triple<String, Pair<String, String>, () -> Unit>> {
            @Composable fun name(m: Module) = stringArrayResource(R.array.module_names)[m.ordinal]
            if (s.has(Module.EXERCISE)) {
                val n = s.workouts.count { it.end != null && it.counts() && it.activity != Activity.STAIRS && !day(it.start, zone).isBefore(today.minusDays(today.dayOfWeek.value - 1L)) }
                put("exercise", Triple("🏋️", name(Module.EXERCISE) to pluralStringResource(R.plurals.hb_workouts, n, n)) { exerciseOpen.value = true })
            }
            if (s.has(Module.TASKS)) { val n = s.tasks.items.count { it.parent == null && it.done == null }; put("tasks", Triple("☑️", name(Module.TASKS) to if (n == 0) stringResource(R.string.tk_none_short) else pluralStringResource(R.plurals.tk_left, n, n)) { tasksPage.value = true }) }
            if (s.has(Module.NOTES)) { val n = board(s.notes, "").size; put("notes", Triple("🗒️", name(Module.NOTES) to if (n == 0) stringResource(R.string.no_new) else pluralStringResource(R.plurals.no_count, n, n)) { notesPage.value = true }) }
            if (PC_HERE && (s.has(Module.TASKS) || s.has(Module.NOTES))) put("pc", Triple("💻", stringResource(R.string.pc_title) to "") { pc = true })
            put("read", Triple("📖", name(Module.READING) to if (s.has(Module.READING)) stringResource(R.string.rh_today, pagesOn(s, today, zone), s.settings.readGoal) else stringResource(R.string.hb_try)) {
                if (!s.has(Module.READING)) App.store.update { it.copy(settings = it.settings.copy(modulesOn = it.settings.modulesOn + Module.READING.name)) }
                readingPage.value = true })
            if (s.has(Module.SHOPPING)) { val n = s.shop.items.count { !it.cart }; put("shopping", Triple("🛒", name(Module.SHOPPING) to if (n == 0) stringResource(R.string.sh_none_short) else pluralStringResource(R.plurals.sh_left, n, n)) { shoppingPage.value = true }) }
            if (s.has(Module.WATER)) put("water", Triple("💧", name(Module.WATER) to fmtLitres(waterTodayMl(s.drinks, now, zone), 2) + " / " + fmtLitres(waterTargetMl(s)) + " L") { water = true })
            if (s.has(Module.SLEEP)) put("sleep", Triple("😴", name(Module.SLEEP) to (nights(s.sleeps, zone).firstOrNull { it.date == today }?.let { fmtHm(it.minutes.toLong()) } ?: "")) { sleep = true })
            if (s.has(Module.EXERCISE)) {
                put("steps", Triple("👟", stringResource(R.string.tl_steps) to (s.stepCounts[today.toString()]?.let { "%,d".format(it) } ?: "")) { stepsOpen.value = true })
                put("stairs", Triple("🪜", stringResource(R.string.card_stairs) to s.workouts.filter { it.activity == Activity.STAIRS && day(it.start, zone) == today }.sumOf { it.flights }.let { flightsText(it) }) { stairsPage.value = true })
            }
            if (s.has(Module.FOOD)) put("cravings", Triple("🍬", stringResource(R.string.cr_title) to "") { cravingsPage.value = true })
            if (s.has(Module.MEDICINE)) put("meds", Triple("💊", name(Module.MEDICINE) to dosesToday(s, now, zone).let { d -> if (d.isEmpty()) "" else "${d.count { (m, due) -> doseLog(s, m.id, due) != null }} / ${d.size}" }) { meds = true })
            put("games", Triple("🎮", stringResource(R.string.hb_games) to "") { gamesOpen.value = true })
            if (s.has(Module.WARDROBE) && !s.serious()) put("wardrobe", Triple("🎩", stringResource(R.string.hb_wardrobe) to "") { wardrobeOpen.value = true })
        }
        ArrangedCards(s, "habits", HABIT_CARDS, halves = HABIT_TILES) { card ->
            when (card) {
                "hb_list" -> Part(stringResource(R.string.hb_today), action = { TextButton({ habitAdd.value = true }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.hb_new)) } }) {
                    if (st.list.isEmpty()) EmptyState(stringResource(R.string.hb_empty))
                    else if (list.isEmpty()) Text(stringResource(R.string.hb_nothing_today), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else LinearProgressIndicator({ done.toFloat() / list.size }, Modifier.fillMaxWidth(), color = areaColour(Area.HABITS))
                    for (h in list) HabitRow(s, h, today)
                    if (today in st.full) Text(stringResource(R.string.hb_all_done).calmIf(), fontWeight = FontWeight.SemiBold, color = LocalAccentText.current)
                    val other = st.list - list.toSet()
                    if (other.isNotEmpty()) {
                        Text(stringResource(R.string.hb_not_today), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (h in other) AssistChip({ habitPage.value = h.id }, { Text(h.emoji + " " + h.name) }) }
                    }
                }
                "hb_mind" -> Part(stringResource(R.string.hb_mind)) {
                    val mood = st.moods.filter { day(it.at, zone) == today }.maxByOrNull { it.at }
                    val min = stringResource(R.string.hb_min)
                    fun mins(k: String) = calmMin(st, k, today, zone).let { if (it > 0) "$it $min" else "" }
                    for (row in listOf(listOf(Triple("🌬️", R.string.hb_breath, "breath") to mins("breath"), Triple("🧘", R.string.hb_med, "med") to mins("med")),
                        listOf(Triple("🙂", R.string.hb_mood, "mood") to (mood?.let { MOODS[it.mood - 1] } ?: ""), Triple("🌼", R.string.hb_thanks, "thanks") to (if (st.thanks.any { it.day == today }) "✓" else ""))))
                        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((x, line) in row) Tile(x.first, stringResource(x.second), line, Modifier.weight(1f).fillMaxHeight()) { calmPage.value = x.third } }
                }
                "hb_quit" -> Part(stringResource(R.string.hb_quit), action = { TextButton({ quitNew = true }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.fd_add)) } }) {
                    if (st.quits.isEmpty()) Text(stringResource(R.string.hb_quit_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    for (q in st.quits) QuitRow(q, now, zone) { quitEdit = q }
                }
                "hb_focus" -> Part(stringResource(R.string.hb_focus)) {
                    val min = calmMin(st, "focus", today, zone)
                    Text(if (min > 0) stringResource(R.string.hb_focus_today, min) else stringResource(R.string.hb_focus_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ calmPage.value = "focus" }, Modifier.weight(1f)) { Text(stringResource(R.string.hb_focus_open), textAlign = TextAlign.Center) }
                        // The phone-free evening is a habit like the others, with a reminder.
                        val idea = stringResource(R.string.hb_evening)
                        val mine = st.list.firstOrNull { it.name == idea }
                        OutlinedButton({ if (mine == null) upd { it.copy(list = it.list + Habit(now, idea, "📵", remind = 21 * 60 + 30, from = today)) }; habitPage.value = mine?.id ?: now }, Modifier.weight(1f)) {
                            Text(idea, textAlign = TextAlign.Center) }
                    }
                }
                else -> tiles[card]?.let { (e, t, go) -> Tile(e, t.first, t.second, Modifier.fillMaxSize(), go) }
            }
        }
        ArrangeButton("habits", HABIT_CARDS)
        Spacer(Modifier.height(24.dp))
    }
    if (water) WaterDialog(null, s.settings.glassMl, { water = false }) { ml -> App.store.update { addDrink(it, ml, System.currentTimeMillis()) }; water = false }
    if (sleep) SleepMapDialog(s, now, zone) { sleep = false }
    if (meds) MedsDialog(s) { meds = false }
    if (quitNew) QuitDialog(null) { quitNew = false }
    quitEdit?.let { QuitDialog(it) { quitEdit = null } }
}

@Composable
private fun Tile(emoji: String, title: String, line: String, modifier: Modifier, onClick: () -> Unit) =
    Card(onClick, modifier) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, style = MaterialTheme.typography.titleLarge)
            Column(Modifier.padding(start = 10.dp)) {
                FitWords(title, MaterialTheme.typography.titleSmall, maxLines = 2)
                if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

@Composable
private fun QuitRow(q: Quit, now: Long, zone: ZoneId, onEdit: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    val free = daysFree(q, now, zone)
    Column(Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(q.emoji, style = MaterialTheme.typography.titleLarge)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(q.name, fontWeight = FontWeight.SemiBold)
                Text(if (q.limit == 0) pluralStringResource(R.plurals.hb_free, free, free)
                    else stringResource(R.string.hb_limit_today, q.uses.count { day(it, zone) == day(now, zone) }, q.limit) + " · " + pluralStringResource(R.plurals.hb_within, free, free))
                Text(listOfNotNull(stringResource(R.string.hb_best, bestFree(q, now, zone)), moneySaved(q, now).takeIf { it >= 0.01 }?.let { stringResource(R.string.hb_saved, euros(it)) }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton({ if (q.limit == 0) ask = true else use(q) }) { Text(stringResource(if (q.limit == 0) R.string.hb_slip else R.string.hb_one_more)) }
        }
    }
    if (ask) AlertDialog({ ask = false }, title = { Text(stringResource(R.string.hb_slip)) }, text = { Text(stringResource(R.string.hb_slip_text)) },
        confirmButton = { TextButton({ use(q); ask = false }) { Text(stringResource(R.string.hb_slip_ok)) } }, dismissButton = { TextButton({ ask = false }) { Text(stringResource(R.string.cancel)) } })
}
private fun use(q: Quit) = upd { x -> x.copy(quits = x.quits.map { if (it.id == q.id) it.copy(uses = it.uses + System.currentTimeMillis()) else it }) }

/** What to quit or cut down: five ready ones or your own. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuitDialog(q: Quit?, onDismiss: () -> Unit) {
    val ready = stringArrayResource(R.array.hb_quits).map { it.split("|") }
    var name by remember { mutableStateOf(q?.name ?: "") }
    var emoji by remember { mutableStateOf(q?.emoji ?: "🚫") }
    var cut by remember { mutableStateOf((q?.limit ?: 0) > 0) }
    var limit by remember { mutableStateOf(q?.limit?.takeIf { it > 0 }?.toString() ?: "") }
    var usual by remember { mutableStateOf(q?.usual?.takeIf { it > 0 }?.toString() ?: "") }
    var price by remember { mutableStateOf(q?.price?.takeIf { it > 0 }?.let { "%.2f".format(it) } ?: "") }
    val p = price.replace(',', '.').toDoubleOrNull()
    val ok = name.isNotBlank() && (!cut || (limit.toIntOrNull() ?: 0) > 0) && (price.isBlank() || p != null && p >= 0)
    AlertDialog(onDismiss, title = { Text(stringResource(R.string.hb_quit)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (q == null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((e, n) in ready) OneChip(name == n, { name = n; emoji = e }, { Text("$e $n") }) }
            OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.hb_name)) })
            Segmented(listOf(stringResource(R.string.hb_stop), stringResource(R.string.hb_cut)), if (cut) 1 else 0) { cut = it == 1 }
            if (cut) Num(stringResource(R.string.hb_limit), limit) { limit = it }
            Num(stringResource(R.string.hb_usual), usual) { usual = it }
            OutlinedTextField(price, { price = it.take(8) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.hb_price)) }, suffix = { Text("€") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            if (q != null) TextButton({ upd { x -> x.copy(quits = x.quits.filter { it.id != q.id }) }; onDismiss() }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton({
        val now = System.currentTimeMillis()
        val lim = if (cut) limit.toInt() else 0; val us = usual.toIntOrNull() ?: 0
        upd { x -> if (q == null) x.copy(quits = x.quits + Quit(now, name.trim(), emoji, now, lim, us, p ?: 0.0))
            else x.copy(quits = x.quits.map { if (it.id == q.id) it.copy(name = name.trim(), emoji = emoji, limit = lim, usual = us, price = p ?: 0.0) else it }) }
        onDismiss()
    }, enabled = ok) { Text(stringResource(R.string.save)) } }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}

@Composable
private fun Num(label: String, v: String, onChange: (String) -> Unit) = OutlinedTextField(v, { onChange(it.filter(Char::isDigit).take(5)) }, Modifier.fillMaxWidth(), singleLine = true,
    label = { Text(label) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

/** Ready ideas (emoji|name|goal|unit; "#" starts a group), or your own from scratch. */
@Composable
private fun HabitAdd(s: AppState) {
    var form by remember { mutableStateOf<Habit?>(null) }
    val today = LocalDate.now()
    val close = { habitAdd.value = false }
    val own = Habit(0, "", "✨", from = today)
    FullPage(stringResource(R.string.hb_new), onClose = close) {
        Button({ form = own }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Edit, null); Text(" " + stringResource(R.string.hb_own)) }
        val have = s.habits.list.map { it.name }.toSet()
        for (l in stringArrayResource(R.array.hb_ideas)) {
            if (l.startsWith("#")) { Text(l.drop(1), style = MaterialTheme.typography.titleSmall, color = LocalAccentText.current); continue }
            val (e, n, g, u) = l.split("|")
            Row(Modifier.fillMaxWidth().clickable(enabled = n !in have) { form = own.copy(name = n, emoji = e, goal = g.toInt(), unit = u) }, verticalAlignment = Alignment.CenterVertically) {
                Text(e, style = MaterialTheme.typography.titleLarge)
                Text(n + if (g != "0") " ($g $u)" else "", Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp))
                if (n in have) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) else Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
    form?.let { h -> HabitForm(h, { form = null }) { form = null; close() } }
}

/** New ([h].id 0) or edited habit: name, how it is marked, which days, reminder. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HabitForm(h: Habit, onDismiss: () -> Unit, onSaved: () -> Unit) {
    var name by remember { mutableStateOf(h.name) }
    var emoji by remember { mutableStateOf(h.emoji) }
    var how by remember { mutableIntStateOf(if (h.perWeek > 0) 2 else if (h.goal > 0) 1 else 0) } // done, number, times a week
    var goal by remember { mutableStateOf(h.goal.takeIf { it > 0 }?.toString() ?: "") }
    var unit by remember { mutableStateOf(h.unit) }
    var days by remember { mutableStateOf(h.days) }
    var per by remember { mutableIntStateOf(h.perWeek.takeIf { it > 0 } ?: 3) }
    var remind by remember { mutableStateOf(h.remind) }
    var pick by remember { mutableStateOf(false) }
    if (pick) { TimeOnlyDialog(remind ?: (9 * 60), { pick = false }) { remind = it; pick = false }; return }
    val ok = name.isNotBlank() && (how != 1 || (goal.toIntOrNull() ?: 0) > 0) && (how == 2 || days.isNotEmpty())
    AlertDialog(onDismiss, title = { Text(stringResource(if (h.id == 0L) R.string.hb_new else R.string.hb_edit)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(emoji, { emoji = it.takeLast(4) }, Modifier.width(76.dp), singleLine = true)
                OutlinedTextField(name, { name = it.take(60) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.hb_name)) })
            }
            Segmented(listOf(stringResource(R.string.hb_done_not), stringResource(R.string.hb_number), stringResource(R.string.hb_times)), how) { how = it }
            if (how == 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { Num(stringResource(R.string.hb_goal), goal) { goal = it } }
                OutlinedTextField(unit, { unit = it.take(12) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.hb_unit)) })
            }
            if (how == 2) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (n in 1..6) OneChip(per == n, { per = n }, { Text("$n×") }) }
            else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (d in java.time.DayOfWeek.entries) ManyChip(d.value in days, { days = if (d.value in days) days - d.value else days + d.value }, { Text(d.getDisplayName(java.time.format.TextStyle.SHORT, androidx.compose.ui.platform.LocalConfiguration.current.locales[0])) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.hb_remind), Modifier.weight(1f))
                remind?.let { r -> TextButton({ pick = true }) { Text(hhmm(r)) } }
                Switch(remind != null, { remind = if (it) 9 * 60 else null })
            }
        }
    }, confirmButton = { TextButton({
        val x = h.copy(id = if (h.id == 0L) System.currentTimeMillis() else h.id, name = name.trim(), emoji = emoji.trim().ifEmpty { "✨" }, goal = if (how == 1) goal.toInt() else 0, unit = if (how == 1) unit.trim() else "",
            days = if (how == 2) (1..7).toSet() else days, perWeek = if (how == 2) per else 0, remind = remind)
        upd { st -> st.copy(list = if (h.id == 0L) st.list + x else st.list.map { if (it.id == x.id) x else it }) }
        onSaved()
    }, enabled = ok) { Text(stringResource(R.string.save)) } }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** One habit: strength, streaks, the last five weeks (tap a day to change it), day off, edit, delete. */
@Composable
internal fun HabitPage(s: AppState, h: Habit) {
    val st = s.habits
    val today = LocalDate.now()
    var edit by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf(false) }
    FullPage(h.emoji + " " + h.name, onClose = { habitPage.value = null }) {
        val (run, best) = remember(st.marks, h) { streaks(st, h, today) }
        val power = remember(st.marks, h) { (strength(st, h, today) * 100).roundToInt() }
        Part(stringResource(R.string.hb_strength)) {
            Text("$power %", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            LinearProgressIndicator({ power / 100f }, Modifier.fillMaxWidth(), color = areaColour(Area.HABITS))
            Text(stringResource(R.string.hb_strength_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val w = h.perWeek > 0
            @Composable fun len(n: Int) = pluralStringResource(if (w) R.plurals.hb_weeks else R.plurals.hb_days, n, n)
            Text(stringResource(R.string.hb_run, len(run), len(best)))
        }
        Part { HabitRow(s, h, today)
            val off = st.mark(h.id, today)?.skip == true
            OutlinedButton({ upd { setMark(it, h, today, 0, System.currentTimeMillis(), skip = !off) } }, Modifier.fillMaxWidth()) { Text(stringResource(if (off) R.string.hb_undo_off else R.string.hb_take_off)) }
        }
        Part(stringResource(R.string.hb_last_weeks)) {
            Text(stringResource(R.string.hb_tap_day), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val monday = today.minusDays(today.dayOfWeek.value - 1L).minusWeeks(4)
            val colour = areaColour(Area.HABITS)
            val fmt = dateFmt("d MMMM")
            val words = listOf(stringResource(R.string.hb_done), stringResource(R.string.hb_day_off), stringResource(R.string.hb_missed))
            for (w in 0L..4L) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in 0L..6L) {
                    val d = monday.plusDays(w * 7 + i)
                    val m = st.mark(h.id, d)
                    val state = if (m?.done == true) words[0] else if (m?.skip == true) words[1] else words[2]
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (m?.done == true) colour else if (m != null && m.n > 0) colour.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = if (d.isAfter(today)) 0.3f else 1f))
                        .then(if (d.isAfter(today)) Modifier else Modifier.clickable {
                            val now = System.currentTimeMillis()
                            // none -> done -> day off -> none
                            upd { x -> x.mark(h.id, d).let { k -> if (k == null || !k.done && !k.skip) setMark(x, h, d, maxOf(1, h.goal), now) else if (k.done) setMark(x, h, d, 0, now, skip = true) else setMark(x, h, d, 0, now) } }
                        }).semantics { contentDescription = fmt.format(d) + ", " + state }, contentAlignment = Alignment.Center) {
                        Text(if (m?.skip == true) "–" else "${d.dayOfMonth}", style = MaterialTheme.typography.labelMedium, color = if (m?.done == true) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ edit = true }, Modifier.weight(1f)) { Icon(Icons.Rounded.Edit, null); Text(" " + stringResource(R.string.hb_edit)) }
            OutlinedButton({ del = true }, Modifier.weight(1f)) { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error); Text(" " + stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
        }
    }
    if (edit) HabitForm(h, { edit = false }) { edit = false }
    // Its days stay in the saved data, so carrots and XP already earned are not taken back.
    if (del) AlertDialog({ del = false }, title = { Text(h.name) }, text = { Text(stringResource(R.string.hb_delete_q)) },
        confirmButton = { TextButton({ habitPage.value = null; upd { x -> x.copy(list = x.list.filter { it.id != h.id }) } }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ del = false }) { Text(stringResource(R.string.cancel)) } })
}

/** Seconds of breathe in, hold, out, hold. */
private val BREATHS = listOf(listOf(4, 0, 6, 0), listOf(4, 4, 4, 4), listOf(4, 7, 8, 0))

/** Breathing, meditation or focus: pick the minutes, start; the timer goes on if you leave. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimerPage(s: AppState, kind: String) {
    val zone = ZoneId.systemDefault()
    val st = s.habits
    val choices = when (kind) { "breath" -> listOf(1, 3, 5, 10); "med" -> listOf(3, 5, 10, 15, 20); else -> listOf(15, 25, 45, 60) }
    var min by remember { mutableIntStateOf(when (kind) { "breath" -> 3; "med" -> 5; else -> 25 }) }
    var way by remember { mutableIntStateOf(0) }
    val t = st.timer?.takeIf { it.kind == kind || kind == "focus" && it.kind == "break" }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(t) { while (t != null) { now = System.currentTimeMillis(); delay(200) } }
    val view = LocalView.current
    DisposableEffect(t != null) { view.keepScreenOn = t != null; onDispose { view.keepScreenOn = false } }
    fun start(k: String, m: Int) = upd { it.copy(timer = CalmTimer(k, System.currentTimeMillis() + m * 60_000L, m)) }
    FullPage(stringResource(when (kind) { "breath" -> R.string.hb_breath; "med" -> R.string.hb_med; else -> R.string.hb_focus }), onClose = { calmPage.value = null }) {
        Text(stringResource(when (kind) { "breath" -> R.string.hb_breath_note; "med" -> R.string.hb_med_note; else -> R.string.hb_focus_note }), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (t == null) {
            if (kind == "breath") {
                val names = stringArrayResource(R.array.hb_breaths)
                Column { for ((i, n) in names.withIndex()) OneChip(way == i, { way = i }, { Text(n) }) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (m in choices) OneChip(min == m, { min = m }, { Text("$m " + stringResource(R.string.hb_min)) }) }
            Button({ start(kind, min) }, Modifier.fillMaxWidth().height(52.dp)) { Icon(Icons.Rounded.PlayArrow, null); Text(" " + stringResource(R.string.hb_start)) }
            if (kind == "focus") OutlinedButton({ start("break", if (min >= 45) 10 else 5) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.hb_break, if (min >= 45) 10 else 5)) }
        } else {
            val left = ((t.end - now + 999) / 1000).coerceAtLeast(0)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (kind == "breath") {
                    val b = BREATHS[way]
                    val into = ((t.min * 60_000L - (t.end - now)).coerceAtLeast(0) / 1000 % b.sum()).toInt()
                    val step = b.runningFold(0, Int::plus).drop(1).indexOfFirst { into < it }
                    var started by remember { mutableStateOf(false) } // so the first breath in grows too
                    LaunchedEffect(Unit) { started = true }
                    val big = started && step <= 1
                    val size by animateFloatAsState(if (big) 1f else 0.5f, tween(b[step].coerceAtLeast(1) * 1000, easing = LinearEasing), label = "breath")
                    Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxSize().scale(size).clip(CircleShape).background(areaColour(Area.HABITS).copy(alpha = 0.35f)))
                        Text(stringArrayResource(R.array.hb_breath_steps)[step], style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    }
                } else if (t.kind == "break") Text(stringResource(R.string.hb_break_now), style = MaterialTheme.typography.titleMedium)
                Text("%d:%02d".format(left / 60, left % 60), style = if (kind == "breath") MaterialTheme.typography.titleLarge else MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
                OutlinedButton({ upd { it.copy(timer = null) } }) { Text(stringResource(R.string.hb_stop_timer)) }
            }
        }
        val log = st.calm.filter { it.kind == kind }
        if (log.isNotEmpty()) Part(stringResource(R.string.history)) {
            for ((d, l) in log.groupBy { day(it.at, zone) }.toSortedMap(reverseOrder()).entries.take(14)) Row {
                Text(dateFmt("EEE d MMM").format(d), Modifier.weight(1f)); Text("${l.sumOf { it.min }} " + stringResource(R.string.hb_min), fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun MoodPage(s: AppState) {
    val zone = ZoneId.systemDefault()
    var pick by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf("") }
    val names = stringArrayResource(R.array.hb_moods)
    FullPage(stringResource(R.string.hb_mood), onClose = { calmPage.value = null }) {
        Text(stringResource(R.string.hb_mood_q), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for ((i, e) in MOODS.withIndex()) Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (pick == i + 1) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.background)
                .clickable { pick = i + 1 }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(e, style = MaterialTheme.typography.headlineMedium); FitWords(names[i], MaterialTheme.typography.labelMedium, maxLines = 1) }
        }
        OutlinedTextField(note, { note = it.take(200) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.hb_why)) })
        Button({ upd { it.copy(moods = it.moods + MoodLog(System.currentTimeMillis(), pick, note.trim())) }; pick = 0; note = ""; buzz() }, Modifier.fillMaxWidth(), enabled = pick > 0) { Text(stringResource(R.string.save)) }
        if (s.habits.moods.isNotEmpty()) Part(stringResource(R.string.history)) {
            for (m in s.habits.moods.sortedByDescending { it.at }.take(60)) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(MOODS[m.mood - 1], style = MaterialTheme.typography.titleLarge)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    if (m.note.isNotEmpty()) Text(m.note)
                    Text(dateFmt("EEE d MMM").format(day(m.at, zone)) + " · " + fmtClock(m.at, zone), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton({ upd { x -> x.copy(moods = x.moods - m) } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

@Composable
private fun ThanksPage(s: AppState) {
    val today = LocalDate.now()
    val old = s.habits.thanks.firstOrNull { it.day == today }
    val v = remember { mutableStateListOf(*Array(3) { old?.things?.getOrNull(it) ?: "" }) }
    FullPage(stringResource(R.string.hb_thanks), onClose = { calmPage.value = null }) {
        Text(stringResource(R.string.hb_thanks_q), color = MaterialTheme.colorScheme.onSurfaceVariant)
        for (i in 0..2) OutlinedTextField(v[i], { v[i] = it.take(200) }, Modifier.fillMaxWidth(), label = { Text("${i + 1}") })
        Button({ val t = v.map { it.trim() }.filter { it.isNotEmpty() }
            upd { x -> x.copy(thanks = x.thanks.filter { it.day != today } + Thanks(today, t)) }; buzz(); calmPage.value = null }, Modifier.fillMaxWidth(), enabled = v.any { it.isNotBlank() }) { Text(stringResource(R.string.save)) }
        for (t in s.habits.thanks.filter { it.day != today }.sortedByDescending { it.day }.take(60)) Part(dateFmt("EEE d MMM").format(t.day)) { for (x in t.things) Text("• $x") }
    }
}
