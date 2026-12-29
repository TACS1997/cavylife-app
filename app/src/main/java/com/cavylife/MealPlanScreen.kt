package com.cavylife

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.roundToInt

internal val SLOTS = listOf('b', 'x', 'l', 'a', 'd', 'e', 's') // names: plan_slots

/** The meals in your eating window (from your fasting start and goal); breakfast, lunch and dinner without a profile. */
fun autoSlots(s: AppState): List<Char> = s.profile?.let { fastingSlots(it.usualStartMin, s.goalMin) } ?: listOf('b', 'l', 'd')
private val GROUPS = listOf("veg", "fruit", "meat", "fish", "egg", "dairy", "legume", "grain", "nuts", "fat", "sweet", "drink", "fast", "mine")

/** A fresh week plan from today with the current preferences and target; past days are dropped, the shopping list starts again. */
private fun newPlan(s: AppState, all: List<PlanOption>, foods: Map<String, Food>, zone: ZoneId): AppState {
    val diet = s.food.profile?.diet ?: Diet.BALANCED
    val kcal = foodTargets(s, System.currentTimeMillis(), zone, day = null)?.kcal
    return s.copy(food = s.food.copy(plan = makePlan(LocalDate.now(zone), all, diet, s.food.prefs, foods, kcal, System.nanoTime(), autoSlots(s)), bought = emptySet(), have = emptySet()))
}

/** The Food tab's plan: a day at a time (chips), each meal with log / change / eating out; full screen, shopping list and preferences on top. */
@Composable
fun PlanCard(s: AppState, onLog: (List<FoodEntry>, () -> Unit) -> Unit) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val foods = remember(s.food.mine) { FoodDb.all(ctx, s).associateBy { it.id } }
    val all = remember(s.food.mine, s.food.recipes, s.food.prefs) { MealDb.options(ctx, s) }
    val byKey = remember(all) { all.associateBy { it.key } }
    var prefs by remember { mutableStateOf(false) }
    var shop by remember { mutableStateOf(false) }
    var askNew by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }
    var browse by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<Int?>(null) }
    val days = s.food.plan.map { it.day }.distinct().filter { LocalDate.parse(it) >= today }
    var day by remember(days) { mutableStateOf(days.firstOrNull()) }
    fun log(i: Int, o: PlanOption, pm: Planned) = onLog(scaled(o, pm.x)) {
        App.store.update { st -> st.copy(food = st.food.copy(plan = st.food.plan.mapIndexed { j, q -> if (j == i) q.copy(logged = true) else q })) }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.plan_title), Modifier.weight(1f).clickable(enabled = days.isNotEmpty()) { full = true }, style = MaterialTheme.typography.titleMedium)
                if (days.isNotEmpty()) {
                    IconButton({ full = true }) { Icon(Icons.Rounded.OpenInFull, stringResource(R.string.plan_full)) }
                    IconButton({ shop = true }) { Icon(Icons.Rounded.ShoppingCart, stringResource(R.string.shop_title)) }
                }
                IconButton({ prefs = true }) { Icon(Icons.Rounded.Tune, stringResource(R.string.plan_prefs)) }
            }
            if (days.isEmpty()) {
                Text(stringResource(R.string.plan_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button({ prefs = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.plan_make)) }
                return@Column
            }
            ScrollRow {
                for (d in days) OneChip(d == day, { day = d }, { Text(dayLabel(d, today)) })
            }
            PlanDay(s, day, byKey, today, { open = it }) { i, o, pm -> log(i, o, pm) }
        }
    }
    if (full) PlanPage(s, days, byKey, today, onDismiss = { full = false }, onOpen = { open = it }, onLog = { i, o, pm -> log(i, o, pm) },
        onShop = { shop = true }, onNew = { askNew = true }, onPrefs = { prefs = true }, onBrowse = { browse = true })
    open?.let { i ->
        val pm = s.food.plan.getOrNull(i); val o = pm?.let { byKey[it.meal] }
        if (pm == null || o == null) { open = null; return@let }
        MealPage(o, pm, onDismiss = { open = null },
            onChange = {
                App.store.update { st -> st.copy(food = st.food.copy(plan = changePlanned(st.food.plan, i, all, st.food.profile?.diet ?: Diet.BALANCED, st.food.prefs, foods,
                    foodTargets(st, System.currentTimeMillis(), zone, day = null)?.kcal, System.nanoTime(), autoSlots(st)))) }
            },
            onOut = { App.store.update { st -> st.copy(food = st.food.copy(plan = st.food.plan.mapIndexed { j, q -> if (j == i) q.copy(out = !q.out) else q })) } },
            onLog = if (pm.day == today.toString() && !pm.logged && !pm.out) ({ log(i, o, pm); open = null }) else null)
    }
    if (prefs) PrefsDialog(s, foods, { prefs = false }) { p ->
        App.store.update { st -> st.copy(food = st.food.copy(prefs = p)).let { x -> newPlan(x, MealDb.options(ctx, x), foods, zone) } }; prefs = false
    }
    if (browse) MealsDialog(s, s.food.prefs, foods) { browse = false }
    if (askNew) AlertDialog({ askNew = false }, title = { Text(stringResource(R.string.plan_new)) }, text = { Text(stringResource(R.string.plan_new_q)) },
        confirmButton = { Button({ App.store.update { newPlan(it, all, foods, zone) }; askNew = false }) { Text(stringResource(R.string.plan_new)) } },
        dismissButton = { TextButton({ askNew = false }) { Text(stringResource(R.string.cancel)) } })
    if (shop) ShoppingDialog(s, byKey, foods) { shop = false }
}

@Composable
private fun dayLabel(d: String, today: LocalDate) =
    if (d == today.toString()) stringResource(R.string.today) else dateFmt("EEE d").format(LocalDate.parse(d))

/** One day of the plan: each meal (tap to open it in full), with Log it for today's. */
@Composable
private fun PlanDay(s: AppState, day: String?, byKey: Map<String, PlanOption>, today: LocalDate, onOpen: (Int) -> Unit, onLog: (Int, PlanOption, Planned) -> Unit) {
    val slotNames = stringArrayResource(R.array.plan_slots)
    for ((i, pm) in s.food.plan.withIndex()) {
        if (pm.day != day) continue
        val o = byKey[pm.meal] ?: continue
        Row(Modifier.fillMaxWidth().clickable { onOpen(i) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            MealThumb(pm.meal)
            Column(Modifier.weight(1f)) {
                Text(slotNames[SLOTS.indexOf(pm.slot).coerceAtLeast(0)], style = MaterialTheme.typography.labelMedium, color = LocalAccentText.current)
                Text(o.name, fontWeight = FontWeight.SemiBold, textDecoration = if (pm.out) TextDecoration.LineThrough else null)
                Text(when {
                    pm.logged -> "✓ " + stringResource(R.string.plan_logged)
                    pm.out -> stringResource(R.string.plan_out)
                    else -> "${(o.k * pm.x).roundToInt()} kcal" + if (o.min > 0) " · " + stringResource(R.string.plan_min, o.min) else ""
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (pm.day == today.toString() && !pm.logged && !pm.out) FilledTonalButton({ onLog(i, o, pm) }) { Text(stringResource(R.string.plan_log)) }
        }
    }
}

/** The plan full screen: a tab per day, swipe between days; shopping list, new plan, preferences and the meals that fit on top. */
@Composable
internal fun PlanPage(s: AppState, days: List<String>, byKey: Map<String, PlanOption>, today: LocalDate, onDismiss: () -> Unit, onOpen: (Int) -> Unit,
                     onLog: (Int, PlanOption, Planned) -> Unit, onShop: () -> Unit, onNew: () -> Unit, onPrefs: () -> Unit, onBrowse: () -> Unit) {
    val pager = androidx.compose.foundation.pager.rememberPagerState { days.size }
    val scope = rememberCoroutineScope()
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    FitWords(stringResource(R.string.plan_title), MaterialTheme.typography.titleLarge, Modifier.weight(1f))
                    IconButton(onBrowse) { Icon(Icons.Rounded.MenuBook, stringResource(R.string.plan_meals)) }
                    IconButton(onShop) { Icon(Icons.Rounded.ShoppingCart, stringResource(R.string.shop_title)) }
                    IconButton(onNew) { Icon(Icons.Rounded.Refresh, stringResource(R.string.plan_new)) }
                    IconButton(onPrefs) { Icon(Icons.Rounded.Tune, stringResource(R.string.plan_prefs)) }
                }
                if (days.isEmpty()) { EmptyState(stringResource(R.string.plan_none)); return@Column }
                ScrollableTabRow(pager.currentPage.coerceAtMost(days.lastIndex), edgePadding = 8.dp) {
                    for ((k, d) in days.withIndex()) Tab(pager.currentPage == k, { scope.launch { pager.animateScrollToPage(k) } }, text = { Text(dayLabel(d, today)) })
                }
                androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize()) { k ->
                    val d = days.getOrNull(k)
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val ms = s.food.plan.filter { it.day == d && !it.out }.mapNotNull { pm -> byKey[pm.meal]?.let { it.k * pm.x } }
                        Text(stringResource(R.string.plan_day_kcal, ms.sum().roundToInt()), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        PlanDay(s, d, byKey, today, onOpen, onLog)
                    }
                }
            }
        }
    }
}

/** The meals that fit [p] right now (no limit let go), by kind; tap one to read it. */
@Composable
internal fun MealsDialog(s: AppState, p: FoodPrefs, foods: Map<String, Food>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val diet = s.food.profile?.diet ?: Diet.BALANCED
    val fit = remember(p) { MealDb.options(ctx, s, p).filter { it.key.startsWith("b:") && suits(it, diet, p, foods) } }
    var open by remember { mutableStateOf<PlanOption?>(null) }
    var q by remember { mutableStateOf("") }
    val kinds = stringArrayResource(R.array.plan_kinds)
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text(stringResource(R.string.plan_meals_n, fit.size), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                }
                // Search in either language (names and ingredients).
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true, label = { Text(stringResource(R.string.search)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) })
                LazyColumn(Modifier.fillMaxSize(), rememberTopList(q), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    for ((k, slot) in listOf('b', 'm', 's').withIndex()) {
                        val list = fit.filter { it.slot == slot && matches(q, listOf(it.name, it.alt) + it.items.flatMap { e -> listOfNotNull(foods[e.food]?.en, foods[e.food]?.pt) }) }
                            .sortedBy { it.name }
                        if (list.isEmpty() && q.isNotBlank()) continue
                        item(key = "h$slot") { Text("${kinds[k]} · ${list.size}", Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium, color = LocalAccentText.current) }
                        items(list, key = { it.key }) { o ->
                            Row(Modifier.fillMaxWidth().clickable { open = o }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                              MealThumb(o.key)
                              Column(Modifier.weight(1f)) {
                                Text(o.name, fontWeight = FontWeight.SemiBold)
                                if (q.isNotBlank() && o.alt.isNotBlank() && o.alt != o.name) Text(o.alt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${o.k.roundToInt()} kcal · " + stringResource(R.string.plan_min, o.min) + if (o.swaps.isNotEmpty()) " · " + stringResource(R.string.plan_swapped_short) else "",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                              }
                            }
                        }
                    }
                }
            }
        }
    }
    open?.let { o -> MealPage(o, Planned("", if (o.slot == 'm') 'l' else o.slot ?: 'l', o.key), { open = null }, {}, {}, null, actions = false) }
}

/** A built-in meal's photo (assets/meal_photos, from Wikimedia Commons, see Licences), or nothing. */
object MealPhotos {
    private val cache = HashMap<String, androidx.compose.ui.graphics.ImageBitmap?>()
    fun get(ctx: android.content.Context, key: String): androidx.compose.ui.graphics.ImageBitmap? = synchronized(cache) {
        cache.getOrPut(key) {
            if (!key.startsWith("b:")) null
            else runCatching { ctx.assets.open("meal_photos/${key.drop(2)}.webp").use { android.graphics.BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull()
        }
    }
}

@Composable
internal fun MealThumb(key: String, size: androidx.compose.ui.unit.Dp = 56.dp) {
    val ctx = LocalContext.current
    val img = remember(key) { MealPhotos.get(ctx, key) }
    Box(Modifier.padding(end = 12.dp).size(size).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Rounded.Restaurant, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun scaled(o: PlanOption, x: Double) = o.items.map { it.copy(g = it.g * x, k = it.k * x, p = it.p * x, c = it.c * x, f = it.f * x) }

/** A planned meal in full: how long, how hard, macros, the ingredients sized for you, the steps; Change, Eating out, Log it. */
@Composable
internal fun MealPage(o: PlanOption, pm: Planned, onDismiss: () -> Unit, onChange: () -> Unit, onOut: () -> Unit, onLog: (() -> Unit)?, actions: Boolean = true) {
    val items = scaled(o, pm.x)
    val m = Macros(items.sumOf { it.k }, items.sumOf { it.p }, items.sumOf { it.c }, items.sumOf { it.f })
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text(stringArrayResource(R.array.plan_slots)[SLOTS.indexOf(pm.slot).coerceAtLeast(0)], Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium, color = LocalAccentText.current)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val ctx = LocalContext.current
                    remember(o.key) { MealPhotos.get(ctx, o.key) }?.let {
                        Image(it, null, Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop)
                    }
                    Text(o.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    if (o.key.startsWith("b:")) Text(listOf(stringResource(R.string.plan_min, o.min), stringArrayResource(R.array.plan_skills)[o.skill.coerceIn(0, 1)],
                        stringArrayResource(R.array.plan_costs)[o.cost.coerceIn(0, 2)]).joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Card(Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.fd_target_line, m.k.roundToInt(), m.p.roundToInt(), m.c.roundToInt(), m.f.roundToInt()), Modifier.padding(12.dp))
                    }
                    if (o.swaps.isNotEmpty()) Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.plan_swapped), fontWeight = FontWeight.SemiBold)
                            for ((a, b) in o.swaps) Text(if (b != null) "$a → $b" else stringResource(R.string.plan_left_out, a), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text(stringResource(R.string.plan_ingredients), style = MaterialTheme.typography.titleMedium)
                    if (pm.x != 1.0) Text(stringResource(R.string.plan_sized), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    for (e in items) Row {
                        Text("• ", color = LocalAccentText.current)
                        Text(entryName(LocalContext.current, e), Modifier.weight(1f))
                        if (e.g > 0) Text("${e.g.roundToInt()} ${entryUnit(LocalContext.current, e)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (o.steps.isNotEmpty()) {
                        Text(stringResource(R.string.plan_steps), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
                        for ((n, st) in o.steps.withIndex()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(shape = androidx.compose.foundation.shape.CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(28.dp)) {
                                Box(contentAlignment = Alignment.Center) { Text("${n + 1}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer) }
                            }
                            Text(st, Modifier.weight(1f).padding(top = 3.dp))
                        }
                        Text(stringResource(R.string.plan_taste), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (actions && !pm.logged) Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ onChange() }, Modifier.weight(1f)) { Text(stringResource(R.string.plan_change), maxLines = 1) }
                    OutlinedButton({ onOut(); onDismiss() }, Modifier.weight(1f)) { Text(stringResource(if (pm.out) R.string.plan_not_out else R.string.plan_out), maxLines = 1) }
                    if (onLog != null) Button(onLog, Modifier.weight(1f)) { Text(stringResource(R.string.plan_log), maxLines = 1) }
                }
            }
        }
    }
}

/** Food preferences for the plan: meals a day, time, skill, budget, cuisines, allergies and dislikes. Saving makes a new plan. */
@Composable
internal fun PrefsDialog(s: AppState, foods: Map<String, Food>, onDismiss: () -> Unit, onSave: (FoodPrefs) -> Unit) {
    val ctx = LocalContext.current
    var p by remember { mutableStateOf(s.food.prefs) }
    var q by remember { mutableStateOf("") }
    var browse by remember { mutableStateOf(false) }
    val diet = s.food.profile?.diet ?: Diet.BALANCED
    val counts = remember(p) { fitCounts(MealDb.options(ctx, s, p), diet, p, foods) }
    // Dislikes: any food the built-in meals use.
    val used = remember { MealDb.all(ctx).flatMap { m -> m.items.map { it.first } }.distinct().mapNotNull { foods[it] }.sortedBy { foodName(ctx, it) } }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text(stringResource(R.string.plan_prefs), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Which meals: by default the ones in your eating window; tap any to choose them yourself.
                    val auto = remember { autoSlots(s) }
                    val chosen = p.slots ?: auto.toSet()
                    Text(stringResource(R.string.pf_meals), style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.pf_follow_fast))
                            s.profile?.let { pr ->
                                val from = (pr.usualStartMin + s.goalMin) % 1440
                                Text(stringResource(R.string.pf_window, hhmm(from), hhmm(pr.usualStartMin)), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Switch(p.slots == null, { p = p.copy(slots = if (it) null else auto.toSet()) })
                    }
                    val slotNames = stringArrayResource(R.array.plan_slots)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (c in MEAL_SLOTS) ManyChip(c in chosen, {
                            val n = if (c in chosen) chosen - c else chosen + c
                            if (n.isNotEmpty()) p = p.copy(slots = n)
                        }, { Text(slotNames[SLOTS.indexOf(c)]) })
                    }
                    Text(stringResource(R.string.pf_time), style = MaterialTheme.typography.titleSmall)
                    ScrollRow { for (m in listOf(15, 30, 45, 60)) OneChip(p.maxMin == m, { p = p.copy(maxMin = m) }, { Text(if (m == 60) "60+ min" else "$m min") }) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.pf_easy), Modifier.weight(1f))
                        Switch(p.easyOnly, { p = p.copy(easyOnly = it) })
                    }
                    Text(stringResource(R.string.pf_budget), style = MaterialTheme.typography.titleSmall)
                    Segmented(stringArrayResource(R.array.pf_budgets).toList(), p.budget) { p = p.copy(budget = it) }
                    Text(stringResource(R.string.pf_cuisines), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((i, n) in stringArrayResource(R.array.pf_cuisine_names).withIndex()) { val c = CUISINES[i]
                            ManyChip(c in p.cuisines, { p = p.copy(cuisines = if (c in p.cuisines) p.cuisines - c else p.cuisines + c) }, { Text(n) }) }
                    }
                    Text(stringResource(R.string.pf_avoid), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((i, n) in stringArrayResource(R.array.pf_allergen_names).withIndex()) { val a = ALLERGENS[i]
                            ManyChip(a in p.avoid, { p = p.copy(avoid = if (a in p.avoid) p.avoid - a else p.avoid + a) }, { Text(n) }) }
                    }
                    Text(stringResource(R.string.pf_dislikes), style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.fd_search)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) })
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (f in used) if (f.id in p.dislikes || q.isBlank() || matches(q, listOf(f.en, f.pt)))
                            ManyChip(f.id in p.dislikes, { p = p.copy(dislikes = if (f.id in p.dislikes) p.dislikes - f.id else p.dislikes + f.id) },
                                { Text(foodName(ctx, f) + if (q.isNotBlank()) otherName(ctx, f.en, f.pt)?.let { " · $it" }.orEmpty() else "") })
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (browse) MealsDialog(s, p, foods) { browse = false }
                // Live: how many meals fit these choices (updates with every change); tap to see them.
                Surface(Modifier.fillMaxWidth().clickable { browse = true }, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.pf_count, counts.first + counts.second + counts.third), fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.pf_count_kinds, counts.first, counts.second, counts.third), style = MaterialTheme.typography.bodySmall)
                            if (counts.second < 7) Text(stringResource(R.string.pf_count_few), style = MaterialTheme.typography.bodySmall, color = LocalAccentText.current)
                        }
                        Text(stringResource(R.string.pf_see), color = LocalAccentText.current, fontWeight = FontWeight.SemiBold)
                    }
                }
                Button({ onSave(p) }, Modifier.fillMaxWidth().padding(16.dp)) { Text(stringResource(R.string.pf_save)) }
            }
        }
    }
}

/** What to buy for the rest of the plan, by section: tick as bought, mark what's at home (left off), share as text. */
@Composable
internal fun ShoppingDialog(s: AppState, byKey: Map<String, PlanOption>, foods: Map<String, Food>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val today = LocalDate.now(ZoneId.systemDefault())
    val need = remember(s.food.plan) { shopping(s.food.plan, today, byKey) }
    val groupNames = stringArrayResource(R.array.shop_groups)
    fun amount(id: String, g: Double): String {
        val f = foods[id]
        val u = f?.unitG?.takeIf { f.unit == "u" && it > 0 }
        val grams = "${(ceil(g / 50) * 50).toInt()} ${foodUnit(f)}"
        return if (u != null) "$grams · ≈ ${ceil(g / u - 0.2).toInt().coerceAtLeast(1)}" else grams
    }
    fun name(id: String) = foods[id]?.let { foodName(ctx, it) } ?: id
    val toBuy = need.keys.filter { it !in s.food.have }.sortedWith(compareBy({ GROUPS.indexOf(foods[it]?.group ?: "mine").let { i -> if (i < 0) 99 else i } }, { name(it) }))
    val atHome = need.keys.filter { it in s.food.have }.sortedBy { name(it) }
    val shareText = stringResource(R.string.shop_title) + "\n" + toBuy.filter { it !in s.food.bought }.joinToString("\n") { "• ${name(it)} · ${amount(it, need[it]!!)}" }
    fun toggle(set: (FoodState) -> Set<String>, id: String, put: (FoodState, Set<String>) -> FoodState) =
        App.store.update { st -> st.copy(food = put(st.food, set(st.food).let { if (id in it) it - id else it + id })) }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text(stringResource(R.string.shop_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton({
                        ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, shareText), null))
                    }, enabled = toBuy.isNotEmpty()) { Icon(Icons.Rounded.Share, stringResource(R.string.shop_share)) }
                }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                    if (need.isEmpty()) item { EmptyState(stringResource(R.string.shop_empty)) }
                    else item { Text(stringResource(R.string.shop_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    var last: String? = null
                    for (id in toBuy) {
                        val g = foods[id]?.group ?: "mine"
                        if (g != last) { last = g; item(key = "h$g") {
                            Text(groupNames.getOrElse(GROUPS.indexOf(g)) { groupNames.last() }, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall, color = LocalAccentText.current) } }
                        item(key = id) { ShopRow(name(id), amount(id, need[id]!!), id in s.food.bought, false,
                            { toggle({ it.bought }, id) { f, v -> f.copy(bought = v) } }, { toggle({ it.have }, id) { f, v -> f.copy(have = v) } }) }
                    }
                    if (atHome.isNotEmpty()) item { Text(stringResource(R.string.shop_have), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleSmall, color = LocalAccentText.current) }
                    items(atHome, key = { "home$it" }) { id -> ShopRow(name(id), amount(id, need[id]!!), false, true, {}, { toggle({ it.have }, id) { f, v -> f.copy(have = v) } }) }
                }
            }
        }
    }
}

@Composable
private fun ShopRow(name: String, amount: String, bought: Boolean, home: Boolean, onBought: () -> Unit, onHome: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = !home, onClick = onBought), verticalAlignment = Alignment.CenterVertically) {
        if (!home) Checkbox(bought, { onBought() })
        Column(Modifier.weight(1f).padding(start = if (home) 12.dp else 0.dp, top = 6.dp, bottom = 6.dp)) {
            Text(name, textDecoration = if (bought) TextDecoration.LineThrough else null,
                color = if (bought || home) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
            Text(amount, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onHome) { Icon(if (home) Icons.Rounded.AddShoppingCart else Icons.Rounded.Home, stringResource(if (home) R.string.shop_need else R.string.shop_have_btn),
            tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
