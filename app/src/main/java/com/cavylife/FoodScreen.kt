package com.cavylife

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

private val UNITS = listOf("u", "s", "t", "g")
@Composable private fun unitName(u: String?) = stringArrayResource(R.array.fd_unit_names).getOrElse(UNITS.indexOf(u)) { "" }
private fun Double.g() = if (this % 1.0 == 0.0) "%.0f".format(this) else "%.1f".format(this)

/** A new meal at [at]: ends a running fast first (only asked about on screen, see [fastingAsk]). */
private fun newMeal(s: AppState, at: Long): AppState {
    val ended = if (s.activeFast != null && at >= s.activeFast!!.start) (endFast(s, at, at, null, null, null, "") as? EditResult.Ok)?.state ?: s else s
    return logMeal(ended, at, 1)
}

/** When a new meal is made on [day]: now today, else 13:00 that day. */
private fun mealTime(day: LocalDate, zone: ZoneId): Long =
    if (day == LocalDate.now(zone)) System.currentTimeMillis() else day.atTime(13, 0).atZone(zone).toInstant().toEpochMilli()

/** The Food tab: today's calories and macros against the targets, each meal with its foods, and adding food. */
@Composable
fun FoodScreen(s: AppState, modifier: Modifier) {
    val zone = ZoneId.systemDefault()
    val now = rememberNow()
    var day by remember { mutableStateOf(LocalDate.now(zone)) }
    var setup by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<Long?>(null) } // meal id; NEW = a new meal
    var out by remember { mutableStateOf(false) }
    var quickFor by remember { mutableStateOf<Long?>(null) }
    var askFast by remember { mutableStateOf<(() -> Unit)?>(null) }
    // A new meal today while fasting: ask before it ends the fast.
    fun fastingAsk(go: () -> Unit) { if (day == LocalDate.now(zone) && s.activeFast != null) askFast = go else go() }
    Column(modifier.verticalScroll(rememberTopScroll(Tab.FOOD)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (s.food.profile == null) { FoodSetup(s, null); return@Column }
        val t = remember(s.food, s.weights, s.workouts, s.profile, day) { foodTargets(s, now, zone, day) }
        val d = remember(s.meals, day) { foodDay(s.meals, day, zone) }
        // Day: ‹ date ›, and the targets button.
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ day = day.minusDays(1) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.back)) }
            Text(if (day == LocalDate.now(zone)) stringResource(R.string.today) else dateFmt("EEE d MMM").format(day), Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            IconButton({ day = day.plusDays(1) }, enabled = day < LocalDate.now(zone)) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.more_right)) }
            IconButton({ setup = true }) { Icon(Icons.Rounded.Tune, stringResource(R.string.fd_targets), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (t != null) DaySummary(d, t)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                // To the last meal of the day if it was in the last 90 minutes, else a new meal.
                val recent = d.meals.lastOrNull()?.takeIf { day == LocalDate.now(zone) && System.currentTimeMillis() - it.at < 90 * 60_000L }
                if (recent != null) picker = recent.id else fastingAsk { picker = NEW }
            }, Modifier.weight(1f)) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.fd_add_food), maxLines = 1) }
            FilledTonalButton({ fastingAsk { out = true } }, Modifier.weight(1f)) { Icon(Icons.Rounded.Restaurant, null); Text(" " + stringResource(R.string.fd_ate_out), maxLines = 1) }
        }
        if (day == LocalDate.now(zone)) PlanCard(s) { items, done ->
            // Into the meal of the last 90 minutes, else a new meal now (asks first while fasting).
            val recent = d.meals.lastOrNull()?.takeIf { System.currentTimeMillis() - it.at < 90 * 60_000L }
            if (recent != null) { App.store.update { addFoods(it, recent.id, items) }; done() }
            else fastingAsk { val at = System.currentTimeMillis(); App.store.update { addFoods(newMeal(it, at), at, items) }; done() }
        }
        if (s.has(Module.SHOPPING)) OutlinedButton({ shoppingPage.value = true }, Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.ShoppingCart, null); Text(" " + stringResource(R.string.sh_title) + s.shop.items.count { !it.cart }.let { if (it > 0) " ($it)" else "" })
        }
        if (d.meals.isEmpty()) EmptyState(stringResource(R.string.fd_no_meals))
        for (m in d.meals.reversed()) MealFoods(s, m, onAdd = { picker = m.id }, onQuick = { quickFor = m.id })
        Spacer(Modifier.height(24.dp))
    }
    if (setup) FoodSetup(s) { setup = false }
    askFast?.let { go ->
        AlertDialog({ askFast = null }, title = { Text(stringResource(R.string.fd_add_food)) },
            text = { Text(stringResource(R.string.eat_end_fast_text, fmtHm((System.currentTimeMillis() - (s.activeFast?.start ?: 0)) / 60_000))) },
            confirmButton = { Button({ askFast = null; go() }) { Text(stringResource(R.string.end_and_eat)) } },
            dismissButton = { TextButton({ askFast = null }) { Text(stringResource(R.string.cancel)) } })
    }
    picker?.let { id -> FoodPicker(s, if (id == NEW) null else id, mealTime(day, zone), { picker = null }) }
    if (out) AteOutDialog(mealTime(day, zone)) { out = false }
    quickFor?.let { id -> QuickAddDialog({ quickFor = null }) { e -> App.store.update { addFoods(it, id, listOf(e)) }; quickFor = null } }
}

private const val NEW = -1L

/** Eaten vs target, kcal left, and protein / carbs / fat bars. */
@Composable
private fun DaySummary(d: FoodDay, t: Targets) {
    val kcal = d.total.k.roundToInt()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val left = t.kcal - kcal
            Text(if (left >= 0) stringResource(R.string.fd_left, left) else stringResource(R.string.fd_over, -left),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = if (left >= 0) Color.Unspecified else MaterialTheme.colorScheme.error)
            Text(stringResource(R.string.fd_eaten, kcal, t.kcal), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (t.moved > 0) Text(stringResource(R.string.fd_moved, t.kcal - t.moved, t.moved), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            LinearProgressIndicator({ (kcal.toFloat() / t.kcal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(8.dp), color = areaColour(Area.FOOD))
            val mc = macroColours()
            // Where today's kcal came from (protein and carbs 4 kcal/g, fat 9), once something is eaten.
            // The plate: kcal round the rim, protein / carbs / fat in the middle, each meal on the rim at its time.
            if (!LocalSerious.current) Row(verticalAlignment = Alignment.CenterVertically) {
                Plate(d.meals, d.total, t.kcal, 150.dp, java.time.ZoneId.systemDefault(), tappable = true)
                Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for ((i, r) in listOf(R.string.fd_protein, R.string.fd_carbs, R.string.fd_fat).withIndex()) Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(mc[i], androidx.compose.foundation.shape.CircleShape)); Text(" " + stringResource(r), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(stringResource(R.string.plate_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            for ((k, row) in listOf(Triple(R.string.fd_protein, d.total.p, t.p), Triple(R.string.fd_carbs, d.total.c, t.c), Triple(R.string.fd_fat, d.total.f, t.f)).withIndex()) {
                val (label, v, goal) = row
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(label), Modifier.width(84.dp), style = MaterialTheme.typography.labelMedium)
                    LinearProgressIndicator({ if (goal <= 0) 0f else (v / goal).toFloat().coerceIn(0f, 1f) }, Modifier.weight(1f), color = if (LocalSerious.current) MaterialTheme.colorScheme.primary else mc[k])
                    Text(" ${v.roundToInt()}/$goal g", Modifier.width(84.dp), style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
            // Spread out: the day's protein over about 4 meals (~0.4 g/kg each) builds more muscle than one big serving (Schoenfeld & Aragon 2018).
            Text(stringResource(R.string.fd_protein_meal, t.p / 4), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (d.unknown > 0) Text(stringResource(R.string.fd_unknown, d.unknown), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (t.adjust != 0) Text(if (t.adjust < 0) plainText(R.string.fd_adjust_down, R.string.fd_adjust_down_plain, -t.adjust) else plainText(R.string.fd_adjust_up, R.string.fd_adjust_up_plain, t.adjust),
                style = MaterialTheme.typography.bodySmall, color = LocalAccentText.current)
        }
    }
}

/** One meal: time, its total, every food (tap to change the amount), + food, quick add, save as recipe. */
@Composable
private fun MealFoods(s: AppState, m: Meal, onAdd: () -> Unit, onQuick: () -> Unit) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    var edit by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    var editMeal by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(fmtClock(m.at, zone) + " · " + (if (m.out) stringResource(R.string.fd_ate_out) else stringResource(R.string.fd_meal)) + (if (m.note.isNotBlank()) " · ${m.note}" else ""),
                    Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                mealMacros(m)?.let { Text("${it.k.roundToInt()} kcal", style = MaterialTheme.typography.labelLarge, color = LocalAccentText.current) }
                Box {
                    var menu by remember { mutableStateOf(false) }
                    IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.edit)) }, { menu = false; editMeal = true }, leadingIcon = { Icon(Icons.Rounded.Edit, null) })
                        DropdownMenuItem({ Text(stringResource(R.string.fd_quick)) }, { menu = false; onQuick() })
                        if (m.foods.isNotEmpty()) DropdownMenuItem({ Text(stringResource(R.string.fd_save_recipe)) }, { menu = false; saving = true })
                        DropdownMenuItem({ Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }, { menu = false; deleting = true },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) })
                    }
                }
            }
            for ((i, e) in m.foods.withIndex()) Row(Modifier.fillMaxWidth().clickable { edit = i }.padding(vertical = 6.dp, horizontal = 0.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(entryName(ctx, e), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    if (e.g > 0) Text("${e.g.g()} ${entryUnit(ctx, e)} · P ${e.p.roundToInt()} · C ${e.c.roundToInt()} · F ${e.f.roundToInt()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("${e.k.roundToInt()} kcal", Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodySmall)
            }
            if (m.foods.isEmpty() && m.kcal == null) Text(stringResource(R.string.fd_meal_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onAdd) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.fd_add_food)) }
        }
    }
    edit?.let { i ->
        val e = m.foods.getOrNull(i) ?: run { edit = null; return@let }
        val food = FoodDb.byId(ctx, s, e.food)
        fun put(list: List<FoodEntry>) { App.store.update { setFoods(it, m.id, list) }; edit = null }
        if (food == null) AlertDialog({ edit = null }, title = { Text(entryName(ctx, e)) }, text = { Text("${e.k.roundToInt()} kcal") },
            confirmButton = { TextButton({ edit = null }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton({ put(m.foods - e) }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } })
        else AmountDialog(food, e.g, onDismiss = { edit = null }, onDelete = { put(m.foods.filterIndexed { j, _ -> j != i }) }) { g ->
            put(m.foods.mapIndexed { j, x -> if (j == i) entryOf(food, g, x.name) else x })
        }
    }
    if (editMeal) MealDialog(m, m.at, { editMeal = false }) { editMeal = false }
    if (deleting) AlertDialog({ deleting = false }, title = { Text(stringResource(R.string.fd_delete_meal)) },
        text = { Text(fmtClock(m.at, zone) + (mealMacros(m)?.let { " · ${it.k.roundToInt()} kcal" } ?: "")) },
        confirmButton = { TextButton({ App.store.update { deleteMeal(it, m.id) }; deleting = false }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.cancel)) } })
    if (saving) NameDialog(stringResource(R.string.fd_save_recipe), "", { saving = false }) { name ->
        App.store.update { it.copy(food = it.food.copy(recipes = it.food.recipes + Recipe(System.currentTimeMillis(), name, m.foods))) }; saving = false
    }
}

/**
 * Search the food list (both languages), recent, favourites, your foods and recipes; each food added goes straight into the meal,
 * or, with [onPick], is handed back (the meal dialog keeps them until its Save) and [pending] shows what is picked so far.
 */
@Composable
internal fun FoodPicker(s: AppState, mealId: Long?, newAt: Long, onDismiss: () -> Unit,
                        onPick: ((List<FoodEntry>) -> Unit)? = null, pending: List<FoodEntry> = emptyList()) {
    val ctx = LocalContext.current
    var target by remember { mutableStateOf(mealId) }
    var q by remember { mutableStateOf("") }
    val all = remember(s.food.mine) { FoodDb.all(ctx, s) }
    val keys = remember(all) { foodKeys(s.food.mine) + FoodDb.baseKeys(ctx) }
    val bought = remember(s.shop.trips) { boughtFoods(s.shop, System.currentTimeMillis()) }
    // Just been shopping: what was bought comes first. 9 bought, 0 recent, 1 favourites, 2 mine, 3 recipes, 4 all, 5 built-in meals, 6 past meals, 7 sweets, 8 salty
    var tab by remember { mutableIntStateOf(if (boughtFoods(s.shop, System.currentTimeMillis(), 3).isNotEmpty()) 9 else if (s.food.recent.isEmpty()) 4 else 0) }
    var amountOf by remember { mutableStateOf<Food?>(null) }
    var portionOf by remember { mutableStateOf<PlanOption?>(null) }
    val builtIn = remember { MealDb.options(ctx, s).filter { it.key.startsWith("b:") }.sortedBy { it.name } } // the built-in meals, any diet
    val past = remember(s.meals) { pastMeals(s.meals) }
    var newFood by remember { mutableStateOf(false) }
    var quick by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf<String?>(null) }
    var scanned by remember { mutableStateOf<String?>(null) }
    var showPicked by remember { mutableStateOf(false) }
    val picked = if (onPick != null) pending else target?.let { id -> s.meals.firstOrNull { it.id == id }?.foods }.orEmpty() // a barcode Open Food Facts doesn't know: type it in
    var scanMsg by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    fun scan() = scanCode(ctx) { code ->
        all.firstOrNull { it.id == "b$code" || it.id == "o$code" }?.let { amountOf = it; return@scanCode } // built-in products work offline
        scanMsg = R.string.fd_scan_looking
        scope.launch {
            val f = runCatching { Barcodes.lookup(code) }
            scanMsg = if (f.isFailure) R.string.fd_scan_offline else null
            f.getOrNull()?.let { x -> App.store.update { it.copy(food = it.food.copy(mine = listOf(x) + it.food.mine)) }; amountOf = x }
            if (f.isSuccess && f.getOrNull() == null) scanned = code
        }
    }
    fun add(items: List<FoodEntry>, what: String) {
        if (onPick != null) { onPick(items); added = what; buzz(); return }
        App.store.update { st ->
            val id = target ?: newAt
            val x = if (target == null) newMeal(st, newAt) else st
            target = id
            addFoods(x, id, items)
        }
        added = what; buzz()
    }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text(stringResource(R.string.fd_add_food), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, softWrap = false, // one line, smaller when Done shows
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp), maxFontSize = MaterialTheme.typography.titleLarge.fontSize))
                    IconButton(::scan) { Icon(Icons.Rounded.QrCodeScanner, stringResource(R.string.fd_scan)) }
                    TextButton({ quick = true }) { Text(stringResource(R.string.fd_quick)) }
                    if (added != null) Button(onDismiss, Modifier.padding(end = 8.dp)) { Text(stringResource(R.string.done)) }
                }
                Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.fd_search)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) })
                    if (q.isBlank() || tab in setOf(5, 7, 8)) ScrollRow {
                        stringArrayResource(R.array.fd_lists).let { l -> for (i in listOf(9, 0, 5, 7, 8, 6, 3, 1, 2, 4)) if (i != 9 || bought.isNotEmpty()) OneChip(tab == i, { tab = i }, { Text(l[i]) }) } // whole meals near the front
                    }
                    scanMsg?.let { Text(stringResource(it), style = MaterialTheme.typography.labelLarge) }
                    if (picked.isNotEmpty()) OutlinedButton({ showPicked = true }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Checklist, null); Text(" " + stringResource(R.string.fd_picked, picked.size, picked.sumOf { it.k }.roundToInt()))
                    }
                    added?.let { Text("✓ " + stringResource(R.string.fd_added, it), style = MaterialTheme.typography.labelLarge, color = LocalAccentText.current) }
                }
                // Online results: asked once typing pauses (600 ms), without the products already in the list.
                var online by remember { mutableStateOf<List<Food>?>(null) }
                var onlineFailed by remember { mutableStateOf(false) }
                LaunchedEffect(q) {
                    online = null; onlineFailed = false
                    if (q.trim().length < 3) return@LaunchedEffect
                    kotlinx.coroutines.delay(600)
                    val r = runCatching { OffSearch.search(q.trim()) }
                    onlineFailed = r.isFailure
                    val have = all.map { it.id.drop(1) }.toHashSet()
                    online = r.getOrDefault(emptyList()).filter { it.id.drop(1) !in have }
                }
                val shown = remember(q, tab, all, s.food.recent, s.food.favs, bought) {
                    when {
                        tab == 5 -> emptyList()
                        q.isNotBlank() -> foodSearch(q, all, keys).filter { tab !in 7..8 || inTaste(it, tab == 7) }
                        tab == 9 -> bought.mapNotNull { id -> all.firstOrNull { it.id == id } }
                        tab >= 7 -> all.filter { inTaste(it, tab == 7) }.sortedWith(compareBy({ it.id.startsWith("o") }, { foodName(ctx, it) })) // plain foods before shop products
                        tab == 0 -> s.food.recent.mapNotNull { id -> all.firstOrNull { it.id == id } }
                        tab == 1 -> all.filter { it.id in s.food.favs }
                        tab == 2 -> s.food.mine
                        tab == 3 || tab == 6 -> emptyList()
                        else -> all.sortedBy { foodName(ctx, it) }
                    }
                }
                LazyColumn(Modifier.fillMaxSize(), rememberTopList(q, tab), contentPadding = PaddingValues(12.dp)) {
                    if (q.isBlank() && tab == 2) item { OutlinedButton({ newFood = true }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.fd_new_food)) } }
                    if (q.isBlank() && tab == 3) {
                        if (s.food.recipes.isEmpty()) item { EmptyState(stringResource(R.string.fd_no_recipes)) }
                        items(s.food.recipes, key = { it.id }) { r ->
                            Row(Modifier.fillMaxWidth().clickable { add(r.items, r.name) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.name, fontWeight = FontWeight.SemiBold)
                                    Text(r.items.joinToString(", ") { entryName(ctx, it) }, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                }
                                Text("${r.items.sumOf { it.k }.roundToInt()} kcal", style = MaterialTheme.typography.bodySmall)
                                IconButton({ App.store.update { it.copy(food = it.food.copy(recipes = it.food.recipes.filter { x -> x.id != r.id })) } }) {
                                    Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (tab == 5) {
                        val list = builtIn.filter { matches(q, listOf(it.name, it.alt)) }
                        if (list.isEmpty()) item { Text(stringResource(R.string.fd_nothing), Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        items(list, key = { it.key }) { o ->
                            Row(Modifier.fillMaxWidth().clickable { portionOf = o }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                MealThumb(o.key)
                                Column(Modifier.weight(1f)) {
                                    Text(o.name, fontWeight = FontWeight.SemiBold)
                                    Text("${o.k.roundToInt()} kcal · " + o.items.joinToString(", ") { entryName(ctx, it) }, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                            }
                        }
                    }
                    if (q.isBlank() && tab == 6) {
                        if (past.isEmpty()) item { EmptyState(stringResource(R.string.fd_no_past)) }
                        items(past, key = { it.id }) { m ->
                            Row(Modifier.fillMaxWidth().clickable { add(m.foods, m.foods.joinToString(", ") { entryName(ctx, it) }) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(m.foods.joinToString(", ") { entryName(ctx, it) }, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                    Text(dateFmt("EEE d MMM, HH:mm").format(java.time.Instant.ofEpochMilli(m.at).atZone(java.time.ZoneId.systemDefault())),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("${m.foods.sumOf { it.k }.roundToInt()} kcal", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (shown.isEmpty() && tab != 5 && !(q.isBlank() && tab >= 2) && (online.isNullOrEmpty() || tab >= 7)) item { Text(stringResource(R.string.fd_nothing), Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(shown, key = { it.id }) { f ->
                        val fav = f.id in s.food.favs
                        Row(Modifier.fillMaxWidth().clickable { amountOf = f }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(foodName(ctx, f), style = MaterialTheme.typography.bodyLarge)
                                (packName(ctx, f) ?: if (q.isNotBlank()) otherName(ctx, f.en, f.pt) else null)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                Text(stringResource(R.string.fd_per100, f.k.roundToInt(), foodUnit(f)) + (f.unitG?.let { " · 1 ${unitName(f.unit)} ${it.g()} ${foodUnit(f)}" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton({ App.store.update { it.copy(food = it.food.copy(favs = if (fav) it.food.favs - f.id else it.food.favs + f.id)) } }) {
                                Icon(if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, stringResource(R.string.favourite), tint = if (fav) Color(0xFFF2B01E) else Color.Gray)
                            }
                        }
                    }
                    // More supermarket products online (Open Food Facts), after the built-in ones; a picked one is kept in your foods.
                    if (q.trim().length >= 3 && tab !in setOf(5, 7, 8)) {
                        item { Text(stringResource(if (online == null) R.string.fd_online_looking else if (onlineFailed) R.string.fd_online_off else R.string.fd_online_head),
                            Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        items(online.orEmpty(), key = { "net" + it.id }) { f ->
                            Row(Modifier.fillMaxWidth().clickable {
                                App.store.update { st -> if (st.food.mine.any { it.id == f.id }) st else st.copy(food = st.food.copy(mine = listOf(f) + st.food.mine)) }
                                amountOf = f
                            }.padding(vertical = 4.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(foodName(ctx, f), style = MaterialTheme.typography.bodyLarge)
                                    Text(stringResource(R.string.fd_per100, f.k.roundToInt(), foodUnit(f)) + " · 🌐", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    portionOf?.let { o -> PortionDialog(o, { portionOf = null }) { x -> add(scaled(o, x), o.name); portionOf = null } }
    amountOf?.let { f -> AmountDialog(f, null, { amountOf = null }) { g -> add(listOf(entryOf(f, g, foodName(ctx, f))), foodName(ctx, f)); amountOf = null } }
    if (newFood) MyFoodDialog({ newFood = false }) { f -> App.store.update { it.copy(food = it.food.copy(mine = listOf(f) + it.food.mine)) }; newFood = false; amountOf = f }
    scanned?.let { code -> MyFoodDialog({ scanned = null }, code) { f -> App.store.update { it.copy(food = it.food.copy(mine = listOf(f) + it.food.mine)) }; scanned = null; amountOf = f } }
    // What is in this meal so far; remove any of it.
    if (showPicked) AlertDialog({ showPicked = false }, title = { Text(stringResource(R.string.fd_picked_title)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (picked.isEmpty()) Text(stringResource(R.string.fd_meal_empty))
            for ((i, e) in picked.withIndex()) Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(entryName(ctx, e))
                    Text((if (e.g > 0) "${e.g.roundToInt()} ${entryUnit(ctx, e)} · " else "") + "${e.k.roundToInt()} kcal", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // Picking for the meal dialog: removing is done there (✕), nothing is saved here yet.
                if (onPick == null) IconButton({ App.store.update { st -> target?.let { id -> setFoods(st, id, picked.filterIndexed { j, _ -> j != i }) } ?: st } }) {
                    Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }, confirmButton = { TextButton({ showPicked = false }) { Text(stringResource(R.string.ok)) } })
    if (quick) QuickAddDialog({ quick = false }) { e -> add(listOf(e), e.name); quick = false }
}

/** A built-in meal: its photo, what is in it, and how much of it (half to double). */
@Composable
private fun PortionDialog(o: PlanOption, onDismiss: () -> Unit, onOk: (Double) -> Unit) {
    val ctx = LocalContext.current
    var x by remember { mutableStateOf(1.0) }
    AlertDialog(onDismiss, title = { Text(o.name) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MealThumb(o.key, 120.dp)
            Text(o.items.joinToString(", ") { "${entryName(ctx, it)} ${(it.g * x).roundToInt()} ${entryUnit(ctx, it)}" }, style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.fd_portion), style = MaterialTheme.typography.labelMedium)
            val sizes = listOf(0.5, 1.0, 1.5, 2.0)
            Segmented(listOf("½×", "1×", "1½×", "2×"), sizes.indexOf(x)) { x = sizes[it] }
            val m = scaled(o, x)
            Text("${m.sumOf { it.k }.roundToInt()} kcal · P ${m.sumOf { it.p }.roundToInt()} g · C ${m.sumOf { it.c }.roundToInt()} g · F ${m.sumOf { it.f }.roundToInt()} g", fontWeight = FontWeight.SemiBold)
        }
    }, confirmButton = { TextButton({ onOk(x) }) { Text(stringResource(R.string.fd_add)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** Meals you logged with foods, newest first, each different list of foods once: tap one to eat it again. */
fun pastMeals(meals: List<Meal>): List<Meal> =
    meals.filter { it.foods.isNotEmpty() }.sortedByDescending { it.at }.distinctBy { m -> m.foods.map { it.name }.sorted() }.take(40)

/** How much: pieces / slices / spoons / glasses when the food has a portion, else grams (ml for drinks); shows kcal and macros as you change it. */
@Composable
private fun AmountDialog(f: Food, g0: Double?, onDismiss: () -> Unit, onDelete: (() -> Unit)? = null, onOk: (Double) -> Unit) {
    val ctx = LocalContext.current
    val ug = f.unitG
    val u = foodUnit(f)
    val uName = stringResource(if (u == "ml") R.string.fd_ml else R.string.fd_grams)
    var byUnit by remember { mutableStateOf(ug != null && (g0 == null || (g0 / ug) % 0.5 == 0.0)) }
    var count by remember { mutableDoubleStateOf(if (ug != null && g0 != null) g0 / ug else 1.0) }
    var grams by remember { mutableStateOf((g0 ?: 100.0).g()) }
    val g = if (byUnit && ug != null) count * ug else grams.replace(',', '.').toDoubleOrNull() ?: 0.0
    val e = entryOf(f, g, "")
    AlertDialog(onDismiss, title = { Text(foodName(ctx, f)) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (ug != null) Segmented(listOf(unitName(f.unit) + " (${ug.g()} $u)", uName), if (byUnit) 0 else 1) { byUnit = it == 0; if (!byUnit) grams = g.g() }
            if (byUnit && ug != null) Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ count = (count - 0.5).coerceAtLeast(0.5) }) { Icon(Icons.Rounded.Remove, null) }
                Text(count.g(), Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton({ count += 0.5 }) { Icon(Icons.Rounded.Add, null) }
            } else OutlinedTextField(grams, { grams = it }, Modifier.fillMaxWidth(), singleLine = true, suffix = { Text(u) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), label = { Text(uName) })
            Text("${e.k.roundToInt()} kcal", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            // Where the numbers come from, when it is not a measured value.
            when (f.id.firstOrNull()) {
                'r' -> Text(stringResource(R.string.fd_src_recipe), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                'o', 'b' -> Text(stringResource(R.string.fd_src_off), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {}
            }
            Text("${stringResource(R.string.fd_protein)} ${e.p.roundToInt()} g · ${stringResource(R.string.fd_carbs)} ${e.c.roundToInt()} g · ${stringResource(R.string.fd_fat)} ${e.f.roundToInt()} g",
                style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton({ onOk(g) }, enabled = g > 0) { Text(stringResource(R.string.ok)) } },
        dismissButton = {
            if (onDelete != null) TextButton(onDelete) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            else TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
        })
}

@Composable
private fun numField(label: String, v: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) =
    OutlinedTextField(v, onChange, modifier, singleLine = true, label = { Text(label, maxLines = 1) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))

private fun String.num() = replace(',', '.').toDoubleOrNull()

/** Calories (and, if you know them, protein / carbs / fat) typed in, without a food. */
@Composable
private fun QuickAddDialog(onDismiss: () -> Unit, onOk: (FoodEntry) -> Unit) {
    var name by remember { mutableStateOf("") }
    var k by remember { mutableStateOf("") }; var p by remember { mutableStateOf("") }; var c by remember { mutableStateOf("") }; var f by remember { mutableStateOf("") }
    val quickName = stringResource(R.string.fd_quick)
    AlertDialog(onDismiss, title = { Text(quickName) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.fd_name)) })
            numField("kcal", k, { k = it }, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                numField(stringResource(R.string.fd_protein), p, { p = it }, Modifier.weight(1f))
                numField(stringResource(R.string.fd_carbs), c, { c = it }, Modifier.weight(1f))
                numField(stringResource(R.string.fd_fat), f, { f = it }, Modifier.weight(1f))
            }
        }
    }, confirmButton = { TextButton({ onOk(quickEntry(name.trim().ifBlank { quickName }, k.num() ?: 0.0, p.num() ?: 0.0, c.num() ?: 0.0, f.num() ?: 0.0)) }, enabled = (k.num() ?: 0.0) > 0) {
        Text(stringResource(R.string.ok)) } }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** Your own food: name and values per 100 g, and optionally the grams of one portion. */
@Composable
private fun MyFoodDialog(onDismiss: () -> Unit, code: String? = null, onOk: (Food) -> Unit) {
    var name by remember { mutableStateOf("") }
    var k by remember { mutableStateOf("") }; var p by remember { mutableStateOf("") }; var c by remember { mutableStateOf("") }; var f by remember { mutableStateOf("") }
    var portion by remember { mutableStateOf("") }
    AlertDialog(onDismiss, title = { Text(stringResource(R.string.fd_new_food)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (code != null) Text(stringResource(R.string.fd_scan_missing), style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.fd_name)) })
            Text(stringResource(R.string.fd_per100_head), style = MaterialTheme.typography.labelLarge)
            numField("kcal", k, { k = it }, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                numField(stringResource(R.string.fd_protein), p, { p = it }, Modifier.weight(1f))
                numField(stringResource(R.string.fd_carbs), c, { c = it }, Modifier.weight(1f))
                numField(stringResource(R.string.fd_fat), f, { f = it }, Modifier.weight(1f))
            }
            numField(stringResource(R.string.fd_portion_g), portion, { portion = it }, Modifier.fillMaxWidth())
        }
    }, confirmButton = {
        TextButton({
            val n = name.trim()
            onOk(Food(code?.let { "b$it" } ?: "m${System.currentTimeMillis()}", n, n, "mine", k.num() ?: 0.0, p.num() ?: 0.0, c.num() ?: 0.0, f.num() ?: 0.0,
                unit = portion.num()?.takeIf { it > 0 }?.let { "u" }, unitG = portion.num()?.takeIf { it > 0 }))
        }, enabled = name.isNotBlank() && (k.num() ?: -1.0) >= 0) { Text(stringResource(R.string.save)) }
    }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** Eating out: a meal with an estimated size (small / normal / big) or typed kcal, and a note. */
@Composable
private fun AteOutDialog(at: Long, onDismiss: () -> Unit) {
    var size by remember { mutableIntStateOf(1) }
    var kcal by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    AlertDialog(onDismiss, title = { Text(stringResource(R.string.fd_ate_out)) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((i, l) in stringArrayResource(R.array.fd_out_sizes).withIndex()) OneChip(size == i && kcal.isBlank(), { size = i; kcal = "" }, { Text(l) })
            numField(stringResource(R.string.fd_out_kcal), kcal, { kcal = it }, Modifier.fillMaxWidth())
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.fd_out_note)) })
        }
    }, confirmButton = {
        TextButton({
            val k = kcal.num()?.roundToInt() ?: outKcal(size)
            App.store.update { s -> newMeal(s, at).let { x -> x.copy(meals = x.meals.map { if (it.id == at) it.copy(size = size, kcal = k, out = true, note = note.trim()) else it }) } }
            buzz(); onDismiss()
        }) { Text(stringResource(R.string.save)) }
    }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}

@Composable
internal fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(onDismiss, title = { Text(title) }, text = {
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.fd_name)) })
    }, confirmButton = { TextButton({ onOk(name.trim()) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/**
 * Food setup: year born, body, your day, diet, own kcal; shows the targets it gives. [onDone] null = shown inline on the
 * Food tab before the first setup, else a dialog from the targets button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoodSetup(s: AppState, onDone: (() -> Unit)?) {
    val fp = s.food.profile
    var born by remember { mutableStateOf(fp?.birthYear?.toString() ?: "") }
    var sex by remember { mutableStateOf(fp?.sex) }
    var act by remember { mutableIntStateOf(fp?.activity ?: 0) }
    var diet by remember { mutableStateOf(fp?.diet ?: Diet.BALANCED) }
    var own by remember { mutableStateOf(fp?.kcal?.toString() ?: "") }
    var move by remember { mutableStateOf(fp?.move ?: true) }
    val year = LocalDate.now().year
    val ok = born.toIntOrNull()?.let { it in (year - 100)..(year - 14) } == true && sex != null
    val draft = if (ok) FoodProfile(born.toInt(), sex!!, act, diet, own.toIntOrNull()?.takeIf { it >= 800 }, move) else null
    val t = draft?.let { foodTargets(s.copy(food = s.food.copy(profile = it)), System.currentTimeMillis(), ZoneId.systemDefault(), LocalDate.MIN) }
    val body: @Composable ColumnScope.() -> Unit = {
        Text(plainText(R.string.fd_setup_note, R.string.fd_setup_note_plain), style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(born, { born = it.filter(Char::isDigit).take(4) }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.fd_born)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        Text(stringResource(R.string.fd_sex), style = MaterialTheme.typography.labelLarge)
        Segmented(stringArrayResource(R.array.fd_sexes).toList(), sex?.ordinal ?: -1) { sex = Sex.entries[it] }
        Text(stringResource(R.string.fd_activity), style = MaterialTheme.typography.labelLarge)
        Segmented(stringArrayResource(R.array.fd_activities).toList(), act) { act = it }
        Text(stringResource(R.string.fd_diet), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((i, l) in stringArrayResource(R.array.fd_diets).withIndex()) OneChip(diet.ordinal == i, { diet = Diet.entries[i] }, { Text(l) })
        }
        numField(stringResource(R.string.fd_own_kcal), own, { own = it.filter(Char::isDigit).take(4) }, Modifier.fillMaxWidth())
        if (t != null) Text(stringResource(R.string.fd_target_line, t.kcal - t.moved, t.p, t.c, t.f), style = MaterialTheme.typography.titleSmall, color = LocalAccentText.current)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.fd_move), Modifier.weight(1f)); androidx.compose.material3.Switch(move, { move = it })
        }
        Text(stringResource(if (move) R.string.fd_moved_note else R.string.fd_move_off), style = MaterialTheme.typography.bodySmall)
        if (s.profile == null) Text(stringResource(R.string.fd_need_profile), color = MaterialTheme.colorScheme.error)
    }
    fun save() { if (draft != null) App.store.update { it.copy(food = it.food.copy(profile = draft)) }; onDone?.invoke() }
    if (onDone == null) Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.fd_setup_title), style = MaterialTheme.typography.titleLarge)
            body()
            Button(::save, Modifier.fillMaxWidth(), enabled = draft != null) { Text(stringResource(R.string.save)) }
        }
    } else AlertDialog(onDone, title = { Text(stringResource(R.string.fd_targets)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), content = body)
    }, confirmButton = { TextButton(::save, enabled = draft != null) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDone) { Text(stringResource(R.string.cancel)) } })
}

/** Home card: kcal left today and protein; tap opens the Food tab. */
@Composable
fun FoodCard(s: AppState, now: Long, zone: ZoneId) {
    val t = remember(s.food, s.weights, s.workouts, s.profile) { foodTargets(s, now, zone) }
    val d = remember(s.meals) { foodDay(s.meals, LocalDate.now(zone), zone) }
    val open = { openTab.value = Tab.FOOD }
    val kcal = d.total.k.roundToInt()
    val title = stringResource(R.string.tab_food)
    if (LocalHalf.current) {
        HalfCard(Icons.Rounded.Restaurant, title, t?.let { "${(it.kcal - kcal)}" }, t?.let { stringResource(R.string.fd_left_short) + "\n" + stringResource(R.string.fd_eaten, kcal, it.kcal) }
            ?: stringResource(R.string.fd_setup_title), onClick = open) {
            if (t != null) LinearProgressIndicator({ (kcal.toFloat() / t.kcal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = areaColour(Area.FOOD))
        }
        return
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = open)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardHeader(Icons.Rounded.Restaurant, title)
            if (t == null) Text(stringResource(R.string.fd_setup_title), style = MaterialTheme.typography.titleMedium)
            else {
                val left = t.kcal - kcal
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!LocalSerious.current) Plate(d.meals, d.total, t.kcal, 64.dp, zone, Modifier.padding(end = 12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (left >= 0) stringResource(R.string.fd_left, left) else stringResource(R.string.fd_over, -left), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        LinearProgressIndicator({ (kcal.toFloat() / t.kcal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = areaColour(Area.FOOD))
                        Text("${stringResource(R.string.fd_protein)} ${d.total.p.roundToInt()}/${t.p} g · ${stringResource(R.string.fd_eaten, kcal, t.kcal)}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (t.moved > 0) Text(stringResource(R.string.fd_moved, t.kcal - t.moved, t.moved), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
