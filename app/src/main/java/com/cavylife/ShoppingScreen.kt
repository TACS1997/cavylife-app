package com.cavylife

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt


val shoppingPage = mutableStateOf(false)
val shopAddOpen = mutableStateOf(false)

private fun upd(f: (ShopState) -> ShopState) = App.store.update { it.copy(shop = f(it.shop)) }
private fun updItem(id: Long, f: (ShopItem) -> ShopItem) = upd { st -> st.copy(items = st.items.map { if (it.id == id) f(it) else it }) }
private fun Double.q() = if (this % 1.0 == 0.0) "%.0f".format(this) else "%.2f".format(this).trimEnd('0')
private fun money(v: Double, currency: String = "EUR") = java.text.NumberFormat.getCurrencyInstance().apply { runCatching { this.currency = java.util.Currency.getInstance(currency) } }.format(v)

@Composable private fun unitName(u: String) = stringArrayResource(R.array.shop_units)[SHOP_UNITS.indexOf(u).coerceAtLeast(0)]
@Composable private fun aisleName(a: String) = stringArrayResource(R.array.shop_aisles).let { it.getOrElse(AISLES.indexOf(a)) { _ -> it.last() } }
@Composable private fun qtyText(i: ShopItem) = i.qty.q() + " " + unitName(i.unit)

/** Every shop to pick from: the chains, then your own. */
private fun stores(st: ShopState) = STORES.keys + st.stores

private fun tipText(ctx: Context, t: ShopTip): String {
    val a = t.args
    return when (t.id) {
        "over" -> ctx.getString(R.string.sh_tip_over, money(a[0] as Double))
        "over_drop" -> ctx.getString(R.string.sh_tip_over_drop, money(a[0] as Double), a[1])
        "sweets_lose" -> ctx.getString(R.string.sh_tip_sweets_lose, a[0])
        "sweets" -> ctx.getString(R.string.sh_tip_sweets, a[0])
        "drinks" -> ctx.getString(R.string.sh_tip_drinks, a[0], a[1])
        "noveg" -> ctx.getString(R.string.sh_tip_noveg)
        "noprotein" -> ctx.getString(R.string.sh_tip_noprotein)
        "money" -> ctx.getString(R.string.sh_tip_money, money(a[0] as Double), money(a[1] as Double))
        else -> ctx.getString(R.string.sh_tip_forgot, a[0])
    }
}
private fun tipEmoji(id: String) = when (id) { "over", "over_drop", "money" -> "💶"; "sweets", "sweets_lose" -> "🍬"; "drinks" -> "🥤"; "noveg" -> "🥦"; "noprotein" -> "🥚"; else -> "🤔" }

/** Puts [f] on the list with the price the page shows, unless that is another shop's. */
private fun putFood(ctx: Context, book: Map<String, List<Price>>, f: Food, store: String?, t: Typed = Typed("")) {
    val p = shownPrice(book[priceKey(f.id)], store)?.takeIf { store == null || it.store == store || it.store.isEmpty() }
    val unit = t.unit ?: p?.unit ?: "u"
    upd { addMore(it, ShopItem(0, f.id, foodName(ctx, f), if (f.group in AISLES) f.group else "mine", store ?: "", t.qty, unit, price = p?.price?.takeIf { _ -> p.unit == baseUnit(unit) })) }
}

/** An item of your own; it goes to the section of the closest known food ("maçãs vermelhas" -> fruit). */
private fun putTyped(ctx: Context, s: AppState, book: Map<String, List<Price>>, t: Typed, store: String?, id: String = "s:" + norm(t.name)) {
    val all = ShopDb.all(ctx, s); val keys = ShopDb.keys(ctx, s)
    val like = foodSearch(t.name, all, keys).firstOrNull() ?: foodSearch(t.name.substringBefore(' '), all, keys).firstOrNull()
    val f = Food(id, t.name, t.name, like?.group ?: "mine", 0.0, 0.0, 0.0, 0.0)
    upd { x -> if (x.mine.any { it.id == id }) x else x.copy(mine = (listOf(f) + x.mine).take(300)) }
    putFood(ctx, book, f, store, t); buzz()
}

/** Scans a barcode and puts the product on the list; a code nobody knows asks for the name. [onMsg]: what to say meanwhile. */
@Composable
private fun rememberScan(s: AppState, book: Map<String, List<Price>>, store: String?, onMsg: (Int?) -> Unit, onDone: (String) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var named by remember { mutableStateOf<String?>(null) }
    named?.let { code -> NameDialog(stringResource(R.string.sh_unknown_code), "", { named = null }) { n -> if (n.isNotBlank()) { putTyped(ctx, s, book, Typed(n.trim()), store, "x$code"); onDone(n.trim()) }; named = null } }
    return {
        scanCode(ctx) { code ->
            val known = ShopDb.all(ctx, s).firstOrNull { it.id == "o$code" || it.id == "x$code" || it.id == "b$code" }
            if (known != null) { putFood(ctx, book, known, store); onDone(foodName(ctx, known)); return@scanCode }
            onMsg(R.string.fd_scan_looking)
            scope.launch {
                val r = runCatching { Barcodes.lookup(code) }
                onMsg(if (r.isFailure) R.string.fd_scan_offline else null)
                val f = r.getOrNull()
                if (f != null) { App.store.update { it.copy(food = it.food.copy(mine = listOf(f) + it.food.mine)) }; putFood(ctx, book, f, store); onDone(foodName(ctx, f)) } else named = code
            }
        }
    }
}

/** The phone's own voice typing. */
@Composable
internal fun rememberVoice(onNone: () -> Unit, onText: (String) -> Unit): () -> Unit {
    val go = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onText) }
    return { runCatching { go.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, java.util.Locale.getDefault().toLanguageTag())) }.onFailure { onNone() } }
}

/** The shop, in a menu; how many are left to buy in each. */
@Composable
private fun StoreMenu(st: ShopState, store: String?, none: String, modifier: Modifier = Modifier, onNew: (() -> Unit)? = null, onPick: (String?) -> Unit) = Box(modifier) {
    var open by remember { mutableStateOf(false) }
    TextButton({ open = true }, contentPadding = PaddingValues(horizontal = 4.dp)) {
        Text(store?.let(::storeName) ?: none, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Icon(Icons.Rounded.ArrowDropDown, null, tint = MaterialTheme.colorScheme.onSurface)
    }
    DropdownMenu(open, { open = false }) {
        for (id in listOf<String?>(null) + stores(st)) {
            val n = st.items.count { !it.cart && (id == null || it.store == id) }
            DropdownMenuItem({ Text((id?.let(::storeName) ?: none) + if (n > 0) " ($n)" else "") }, { open = false; onPick(id) }, trailingIcon = { if (id == store) Icon(Icons.Rounded.Check, null) })
        }
        if (onNew != null) DropdownMenuItem({ Text(stringResource(R.string.sh_new_store)) }, { open = false; onNew() }, leadingIcon = { Icon(Icons.Rounded.Add, null) })
    }
}

/** − how many +; at the last one − takes it off the list. */
@Composable
private fun Stepper(on: ShopItem, modifier: Modifier = Modifier, onRemove: () -> Unit) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    val step = stepOf(on.unit)
    @Composable fun key(icon: androidx.compose.ui.graphics.vector.ImageVector, what: Int, f: () -> Unit) =
        Box(Modifier.size(40.dp).clickable(onClick = f), Alignment.Center) { Icon(icon, stringResource(what), Modifier.size(20.dp)) }
    if (on.qty <= step) key(Icons.Rounded.Delete, R.string.sh_remove, onRemove) else key(Icons.Rounded.Remove, R.string.sh_less) { updItem(on.id) { it.copy(qty = it.qty - step) } }
    Text(on.qty.q() + if (on.unit == "u") "" else " " + unitName(on.unit), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
    key(Icons.Rounded.Add, R.string.sh_more) { updItem(on.id) { it.copy(qty = it.qty + step) } }
}

/** Swipe right to edit, left to take off; the same two for screen readers. */
@Composable
internal fun SwipeRow(onEdit: () -> Unit, onRemove: () -> Unit, content: @Composable () -> Unit) {
    val limit = with(LocalDensity.current) { 88.dp.toPx() }
    val x = remember { Animatable(0f) }
    var moved by remember { mutableFloatStateOf(0f) } // not [x]: that one may still be a step behind when the finger lifts
    val scope = rememberCoroutineScope()
    val edit = stringResource(R.string.edit); val off = stringResource(R.string.sh_remove)
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().semantics { customActions = listOf(CustomAccessibilityAction(edit) { onEdit(); true }, CustomAccessibilityAction(off) { onRemove(); true }) }
        // On the box that stays put: on the part that moves, the finger would seem to stand still.
        .draggable(rememberDraggableState { d -> moved = (moved + d).coerceIn(-1.4f * limit, 1.4f * limit); scope.launch { x.snapTo(moved) } }, Orientation.Horizontal, onDragStopped = {
                val end = moved; moved = 0f
                if (end >= limit) onEdit() else if (end <= -limit) onRemove()
                x.animateTo(0f)
        })) {
        if (x.value != 0f) Row(Modifier.matchParentSize().background(if (x.value > 0) cs.primaryContainer else cs.errorContainer).padding(horizontal = 24.dp),
            if (x.value > 0) Arrangement.Start else Arrangement.End, Alignment.CenterVertically) {
            Icon(if (x.value > 0) Icons.Rounded.Edit else Icons.Rounded.Delete, null, tint = if (x.value > 0) cs.onPrimaryContainer else cs.onErrorContainer)
        }
        Box(Modifier.offset { IntOffset(x.value.roundToInt(), 0) }.background(cs.surfaceContainerHighest)) { content() }
    }
}

/** Home card: how much is left to buy, and where. */
@Composable
fun ShoppingCard(s: AppState) {
    val left = s.shop.items.filter { !it.cart }
    val title = stringResource(R.string.sh_title)
    val count = if (left.isEmpty()) stringResource(R.string.sh_none_short) else pluralStringResource(R.plurals.sh_left, left.size, left.size)
    val any = stringResource(R.string.sh_any)
    val where = left.groupBy { it.store }.entries.sortedByDescending { it.value.size }.take(3).joinToString(" · ") { (if (it.key.isEmpty()) any else storeName(it.key)) + " " + it.value.size }
    if (LocalHalf.current) {
        HalfCard(Icons.Rounded.ShoppingCart, title, count, where.ifEmpty { null }, onClick = { shoppingPage.value = true }) {
            Button({ shopAddOpen.value = true }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.fd_add)) }
        }
        return
    }
    Card(Modifier.fillMaxWidth().clickable { shoppingPage.value = true }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardHeader(Icons.Rounded.ShoppingCart, title)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(count, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (where.isNotEmpty()) Text(where, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button({ shopAddOpen.value = true }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.fd_add)) }
            }
        }
    }
}

/**
 * The list: a box to type in, then a card for each section, what you bought lately and past shops. While shopping: how far you are,
 * what is still missing, and the cart below it. The total against PocketSafe is always at the bottom.
 */
@Composable
fun ShoppingPage(saved: AppState, typed: String = "") {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val s = remember(saved, LocalConfiguration.current) { saved.copy(shop = saved.shop.localized(ctx, saved)) } // only to show: changes go to the saved list
    val st = s.shop
    val list = inStore(st.items, st.at)
    val toBuy = list.filter { !it.cart }
    val cart = list.filter { it.cart }
    var edit by remember { mutableStateOf<Long?>(null) }
    var newStore by remember { mutableStateOf(false) }
    var askStore by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var pickBudget by remember { mutableStateOf(false) }
    var popup by remember { mutableStateOf<ShopTip?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    var q by remember { mutableStateOf(typed) }
    var gone by remember { mutableStateOf<ShopItem?>(null) } // just taken off: can come back
    LaunchedEffect(gone) { if (gone != null) { delay(7000); gone = null } }
    LaunchedEffect(Unit) { OpenPrices.load(ctx) }
    val open = OpenPrices.list.value
    val book = remember(st.prices, st.trips, open) { priceBook(st, open) }
    val inShop = st.begun > 0
    val budgets = rememberBudgets()
    val budget = budgets.firstOrNull { it.id == st.budget }
    val left = budget?.left?.takeIf { budget.currency == "EUR" }
    var priceOf by remember { mutableStateOf<Long?>(null) }
    var menu by remember { mutableStateOf(false) }
    var allTips by remember { mutableStateOf(false) }
    val tips = remember(list, budget, s.profile, st.trips) { shopTips(s, list, { ShopDb.byKey(ctx, s, it) }, left, System.currentTimeMillis(), zone) }
    fun begin(store: String?) {
        val now = System.currentTimeMillis()
        val l = inStore(st.items, store)
        val tip = shopPopup(shopTips(s, l, { ShopDb.byKey(ctx, s, it) }, left, now, zone), st.lastTip).takeIf { l.isNotEmpty() && !s.serious() }
        upd { it.copy(at = store, begun = now, lastTip = tip?.id ?: it.lastTip) }
        popup = tip
    }
    fun tick(i: ShopItem) {
        if (!i.cart && st.begun == 0L) begin(st.at) // ticked without "Start shopping"
        updItem(i.id) { it.copy(cart = !i.cart) }
        if (!i.cart && i.price == null) priceOf = i.id // now in the hand: the price is on the shelf
    }
    fun off(i: ShopItem) { upd { x -> x.copy(items = x.items.filter { it.id != i.id }) }; gone = i }
    val aisles = stringArrayResource(R.array.shop_aisles)
    val units = stringArrayResource(R.array.shop_units)
    val title = stringResource(R.string.sh_title)
    val addedText = stringResource(R.string.sh_added_n)
    fun share() {
        val text = title + (st.at?.let { " · " + storeName(it) } ?: "") + "\n" + toBuy.sortedBy { AISLES.indexOf(it.aisle) }.groupBy { it.aisle }.entries.joinToString("\n") { (a, l) ->
            "\n" + aisles.getOrElse(AISLES.indexOf(a)) { aisles.last() } + "\n" + l.joinToString("\n") { i ->
                "• " + i.name + " · " + i.qty.q() + " " + units[SHOP_UNITS.indexOf(i.unit).coerceAtLeast(0)] + (if (st.at == null && i.store.isNotEmpty()) " · " + storeName(i.store) else "") + if (i.note.isNotBlank()) " (${i.note})" else "" } }
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
    }
    val pocket = remember { PocketSafe.installed(ctx) }
    val scan = rememberScan(s, book, st.at, { msg = it?.let(ctx::getString) }) { q = ""; msg = null; buzz() }
    val noVoice = stringResource(R.string.sh_no_voice)
    val speak = rememberVoice({ msg = noVoice }) { q = it.take(60) }
    FullPage(if (inShop) st.at?.let(::storeName) ?: title else title, onClose = { shoppingPage.value = false }, action = {
        if (inShop) IconButton({ shopAddOpen.value = true }) { Icon(Icons.Rounded.Add, stringResource(R.string.sh_add)) }
        if (st.items.isNotEmpty() || pocket || inShop) Box {
            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.sh_menu)) }
            DropdownMenu(menu, { menu = false }) {
                if (inShop) DropdownMenuItem({ Text(stringResource(R.string.sh_stop)) }, { menu = false; upd { it.copy(begun = 0) } }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) })
                if (toBuy.isNotEmpty()) DropdownMenuItem({ Text(stringResource(R.string.shop_share)) }, { menu = false; share() }, leadingIcon = { Icon(Icons.Rounded.Share, null) })
                if (pocket) DropdownMenuItem({ Text(stringResource(R.string.sh_ps_pick)) }, { menu = false; pickBudget = true }, leadingIcon = { Icon(Icons.Rounded.Euro, null) })
                if (st.items.isNotEmpty()) DropdownMenuItem({ Text(stringResource(R.string.sh_clear)) }, { menu = false; clear = true }, leadingIcon = { Icon(Icons.Rounded.Delete, null) })
            }
        }
    }, bottom = {
        gone?.let { i ->
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.inverseSurface).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.sh_removed, i.name), Modifier.weight(1f), color = MaterialTheme.colorScheme.inverseOnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton({ upd { x -> if (x.items.any { it.id == i.id }) x else x.copy(items = (x.items + i).sortedBy { it.id }) }; gone = null }) { Text(stringResource(R.string.undo), color = MaterialTheme.colorScheme.inversePrimary) }
            }
        }
        if (list.isNotEmpty() || pocket || inShop) TotalBar(list, budget, if (pocket) ({ pickBudget = true }) else null) {
            if (inShop) Button({ upd { finishShop(it, System.currentTimeMillis()) }; buzz(); msg = null }) { Icon(Icons.Rounded.Check, null); Text(" " + stringResource(R.string.sh_finish)) }
            else if (list.isNotEmpty()) Button({ if (st.at == null) askStore = true else begin(st.at) }) { Icon(Icons.Rounded.ShoppingCart, null); Text(" " + stringResource(R.string.sh_start)) }
        }
    }) {
        @Composable fun line(i: ShopItem, aisle: Boolean = false) = key(i.id) { SwipeRow({ edit = i.id }, { off(i) }) { ItemRow(i, st.at == null, aisle, !inShop, { tick(i) }, { priceOf = i.id }, { off(i) }) { edit = i.id } } }
        if (inShop) {
            Row { Text(stringResource(R.string.sh_progress, cart.size, list.size), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium); total(cart).let { if (it > 0) Text(money(it), style = MaterialTheme.typography.titleMedium) } }
            LinearProgressIndicator({ if (list.isEmpty()) 0f else cart.size / list.size.toFloat() }, Modifier.fillMaxWidth().height(10.dp), color = MaterialTheme.colorScheme.tertiary, trackColor = MaterialTheme.colorScheme.outlineVariant, drawStopIndicator = {})
            if (toBuy.isNotEmpty()) ListCard { toBuy.sortedBy { AISLES.indexOf(it.aisle) }.forEachIndexed { n, i -> if (n > 0) HorizontalDivider(); line(i, true) } }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StoreMenu(st, st.at, stringResource(R.string.sh_all_stores), Modifier.weight(1f), { newStore = true }) { id -> upd { it.copy(at = id) } }
                if (toBuy.isNotEmpty()) Text(pluralStringResource(R.plurals.sh_left, toBuy.size, toBuy.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val t = remember(q) { typedItem(q) }
            val found = remember(q, st.mine, s.food.mine, st.at) { if (t.name.isBlank()) emptyList() else ShopDb.search(t.name, ShopDb.all(ctx, s), ShopDb.keys(ctx, s), st.at).take(6) }
            // "leites" is the Leite that exists; anything else becomes an item of your own.
            fun enter() {
                if (t.name.isBlank()) return
                val same = found.firstOrNull { singular(norm(foodName(ctx, it))) == singular(norm(t.name)) }
                if (same != null) { putFood(ctx, book, same, st.at, t); buzz() } else putTyped(ctx, s, book, t, st.at)
                q = ""; msg = null
            }
            OutlinedTextField(q, { q = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.large, placeholder = { Text(stringResource(R.string.sh_box), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Add, null, tint = LocalAccentText.current) }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { enter() },
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest, focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                trailingIcon = {
                    if (q.isNotBlank()) Button(::enter, Modifier.padding(end = 6.dp)) { Text(stringResource(R.string.fd_add)) }
                    else Row { IconButton(speak) { Icon(Icons.Rounded.Mic, stringResource(R.string.sh_voice)) }; IconButton(scan) { Icon(Icons.Rounded.QrCodeScanner, stringResource(R.string.fd_scan)) } }
                })
            if (found.isNotEmpty()) ListCard { found.forEachIndexed { n, f -> if (n > 0) HorizontalDivider()
                PickRow(ctx, f, st.items.firstOrNull { it.key == f.id && it.store == (st.at ?: "") && !it.cart }, book[priceKey(f.id)], st.at) { putFood(ctx, book, f, st.at, t); buzz() } } }
            FilledTonalButton({ shopAddOpen.value = true }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.GridView, null); Text(" " + stringResource(R.string.sh_by_section)) }
            val usual = usual(st).filter { u -> st.items.none { it.key == u.key } }
            if (q.isBlank() && (usual.isNotEmpty() || s.food.plan.isNotEmpty())) ScrollRow {
                if (usual.isNotEmpty()) AssistChip({
                    upd { x -> usual.fold(x) { a, i -> addShop(a, i) } }; msg = addedText.format(usual.size)
                }, { Text(stringResource(R.string.sh_usual, usual.size)) }, leadingIcon = { Icon(Icons.Rounded.Replay, null) })
                if (s.food.plan.isNotEmpty()) AssistChip({
                    val foods = FoodDb.all(ctx, s).associateBy { it.id }
                    val need = shopping(s.food.plan, LocalDate.now(zone), MealDb.options(ctx, s).associateBy { it.key }).filterKeys { it !in s.food.have }
                    val new = planItems(need, foods) { foodName(ctx, it) }.filter { p -> st.items.none { it.key == p.key } }
                    upd { x -> new.fold(x) { a, i -> addShop(a, i) } }; msg = addedText.format(new.size)
                }, { Text(stringResource(R.string.sh_from_plan)) }, leadingIcon = { Icon(Icons.Rounded.Restaurant, null) })
            }
        }
        msg?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = LocalAccentText.current) }
        if (!inShop && q.isBlank()) {
            // Advice in one line; tap for all of it.
            if (tips.isNotEmpty()) Row(Modifier.fillMaxWidth().clickable { allTips = !allTips }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (t in if (allTips) tips.take(3) else tips.take(1)) Text(tipEmoji(t.id) + " " + tipText(ctx, t), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (allTips) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
                }
                if (!allTips && tips.size > 1) Text(" +" + (minOf(tips.size, 3) - 1), style = MaterialTheme.typography.labelLarge, color = LocalAccentText.current)
                Icon(if (allTips) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, stringResource(if (allTips) R.string.show_less else R.string.sh_more), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (st.items.isEmpty()) EmptyState(stringResource(R.string.sh_empty))
            else if (list.isEmpty()) EmptyState(stringResource(R.string.sh_empty_store))
            for ((a, l) in toBuy.sortedBy { AISLES.indexOf(it.aisle) }.groupBy { it.aisle }) key(a) { ListCard(a, l) { l.forEachIndexed { n, i -> if (n > 0) HorizontalDivider(); line(i) } } }
        }
        if (cart.isNotEmpty()) {
            Text(stringResource(R.string.sh_cart, cart.size), style = MaterialTheme.typography.titleSmall, color = LocalAccentText.current)
            ListCard { cart.forEachIndexed { n, i -> if (n > 0) HorizontalDivider(); line(i, inShop) } }
        }
        val lately = remember(st.trips, st.items) { recent(st) }
        if (!inShop && q.isBlank() && lately.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.sh_recent), style = MaterialTheme.typography.titleSmall, color = LocalAccentText.current)
            for (l in lately.chunked(3)) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in l) Card({ upd { x -> addShop(x, i.copy(store = st.at ?: i.store, note = "", price = null)) }; buzz() }, Modifier.weight(1f).fillMaxHeight(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(productEmoji(i.name, i.aisle), style = MaterialTheme.typography.headlineSmall)
                        FitWords(i.name, MaterialTheme.typography.labelLarge, maxLines = 3, textAlign = TextAlign.Center)
                    }
                }
                repeat(3 - l.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (!inShop && q.isBlank() && st.trips.isNotEmpty()) Part(stringResource(R.string.sh_past)) {
            var open by remember { mutableStateOf<Long?>(null) }
            for (t in st.trips.take(10)) Column(Modifier.fillMaxWidth().clickable { open = if (open == t.at) null else t.at }.padding(vertical = 4.dp)) {
                Row {
                    Text(dateFmt("EEE d MMM").format(Instant.ofEpochMilli(t.at).atZone(zone)) + (if (t.store.isEmpty()) "" else " · " + storeName(t.store)), Modifier.weight(1f))
                    total(t.items).let { if (it > 0) Text(money(it), fontWeight = FontWeight.SemiBold) }
                }
                Text(if (open == t.at) t.items.joinToString("\n") { "• " + it.name + (lineTotal(it)?.let { p -> " · " + money(p) } ?: "") } else pluralStringResource(R.plurals.sh_items, t.items.size, t.items.size),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (open == t.at) TextButton({ upd { x -> x.copy(trips = x.trips.filter { it.at != t.at }) } }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
    st.items.firstOrNull { it.id == edit }?.let { i -> ItemDialog(s, i) { edit = null } }
    st.items.firstOrNull { it.id == priceOf }?.let { i ->
        val store = i.store.ifEmpty { st.at ?: "" }
        PriceDialog(i.name, store, baseUnit(i.unit), i.price, onDismiss = { priceOf = null }) { p, u ->
            upd { x -> setPrice(x.copy(items = x.items.map { if (it.id == i.id) it.copy(price = p, unit = if (baseUnit(it.unit) == u) it.unit else u) else it }), i.key, store, u, p, System.currentTimeMillis()) }; priceOf = null }
    }
    if (newStore) NameDialog(stringResource(R.string.sh_new_store), "", { newStore = false }) { n ->
        // "lidl" typed by hand is the Lidl already there.
        val id = stores(st).firstOrNull { norm(storeName(it)) == norm(n.trim()) } ?: n.trim().take(30)
        if (id.isNotBlank()) upd { it.copy(stores = if (id in stores(it)) it.stores else it.stores + id, at = id) }; newStore = false }
    if (askStore) AlertDialog({ askStore = false }, title = { Text(stringResource(R.string.sh_where)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            // Shops with something on the list first.
            for (id in stores(st).sortedByDescending { id -> st.items.count { it.store == id && !it.cart } }) TextButton({ askStore = false; begin(id) }, Modifier.fillMaxWidth()) {
                Text(storeName(id) + st.items.count { it.store == id && !it.cart }.let { if (it > 0) " ($it)" else "" }, Modifier.fillMaxWidth()) }
        }
    }, confirmButton = { TextButton({ askStore = false; begin(null) }) { Text(stringResource(R.string.sh_other_store)) } }, dismissButton = { TextButton({ askStore = false }) { Text(stringResource(R.string.cancel)) } })
    if (clear) AlertDialog({ clear = false }, title = { Text(stringResource(R.string.sh_clear)) }, text = { Text(pluralStringResource(R.plurals.sh_clear_q, list.size, list.size)) },
        confirmButton = { TextButton({ upd { x -> x.copy(items = x.items - list.toSet(), begun = 0) }; clear = false }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ clear = false }) { Text(stringResource(R.string.cancel)) } })
    if (pickBudget) AlertDialog({ pickBudget = false }, title = { Text(stringResource(R.string.sh_ps_pick)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (budgets.isEmpty()) Text(stringResource(R.string.sh_ps_off))
            for (b in budgets) Row(Modifier.fillMaxWidth().clickable { upd { it.copy(budget = b.id) }; pickBudget = false }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(b.id == st.budget, null); Text(b.name, Modifier.weight(1f).padding(start = 8.dp)); Text(money(b.left, b.currency))
            }
        }
    }, confirmButton = { if (budgets.isEmpty()) TextButton({ pickBudget = false; PocketSafe.open(ctx) }) { Text(stringResource(R.string.sh_ps_open)) }
        else if (st.budget != null) TextButton({ upd { it.copy(budget = null) }; pickBudget = false }) { Text(stringResource(R.string.sh_ps_none)) } },
        dismissButton = { TextButton({ pickBudget = false }) { Text(stringResource(R.string.cancel)) } })
    popup?.let { ShopTipDialog(it) { popup = null } }
}

@Composable
internal fun ShopTipDialog(t: ShopTip, onDismiss: () -> Unit) = AlertDialog(onDismiss,
    title = { Text(stringResource(R.string.sh_tip_title), Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
    text = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tipEmoji(t.id), style = MaterialTheme.typography.displaySmall)
            Text(tipText(LocalContext.current, t), textAlign = TextAlign.Center)
        }
    }, confirmButton = { Button(onDismiss) { Text(stringResource(R.string.ok)) } })

/** Items in one card; with a section: its colour, name and what it adds up to on top. */
@Composable
internal fun ListCard(aisle: String? = null, l: List<ShopItem> = emptyList(), content: @Composable ColumnScope.() -> Unit) = Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(MaterialTheme.colorScheme.surfaceContainerHighest)) {
    if (aisle != null) Row(Modifier.fillMaxWidth().background(aisleTint(aisle)).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(aisleEmoji(aisle) + " " + aisleName(aisle), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        total(l).let { if (it > 0) Text(money(it), style = MaterialTheme.typography.titleSmall) }
    }
    content()
}

@Composable
private fun ItemRow(i: ShopItem, showStore: Boolean, showAisle: Boolean, steps: Boolean, onTick: () -> Unit, onPrice: () -> Unit, onOff: () -> Unit, onEdit: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(onClick = onEdit).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    IconButton(onTick) { Icon(if (i.cart) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, stringResource(R.string.sh_tick), tint = if (i.cart) MaterialTheme.colorScheme.primary else soft) }
    Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
        Text(i.name, textDecoration = if (i.cart) TextDecoration.LineThrough else null, color = if (i.cart) soft else MaterialTheme.colorScheme.onSurface)
        val step = steps && !i.cart
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (step) Stepper(i, Modifier.offset(x = (-10).dp), onOff)
            val more = listOfNotNull(if (step) null else qtyText(i), storeName(i.store).takeIf { showStore && it.isNotEmpty() }, aisleName(i.aisle).takeIf { showAisle }, i.note.ifBlank { null }).joinToString(" · ")
            if (more.isNotEmpty()) Text(more, style = MaterialTheme.typography.bodySmall, color = soft)
        }
    }
    TextButton(onPrice, contentPadding = PaddingValues(horizontal = 12.dp)) {
        val sum = lineTotal(i)
        Text(sum?.let { money(it) } ?: stringResource(R.string.sh_add_price), color = if (sum == null) LocalAccentText.current else MaterialTheme.colorScheme.onSurface)
    }
}

/** PocketSafe's shared budgets, asked again each time the app comes to the front: the amounts change there. */
@Composable
private fun rememberBudgets(): List<PocketBudget> {
    val ctx = LocalContext.current
    var l by remember { mutableStateOf<List<PocketBudget>>(emptyList()) }
    LaunchedEffect(tipSeed.intValue) { l = withContext(Dispatchers.IO) { PocketSafe.budgets(ctx) } }
    return l
}

/** Always in sight at the bottom: how many, what they add up to, and what the PocketSafe budget still has after paying them. */
@Composable
internal fun TotalBar(list: List<ShopItem>, budget: PocketBudget?, onBudget: (() -> Unit)?, button: @Composable () -> Unit) = Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, tonalElevation = 3.dp) {
    val sum = total(list)
    val left = budget?.let { leftAfter(it, list) }
    val over = left != null && left < 0
    val none = list.count { it.price == null }
    val unpriced = if (none > 0) stringResource(R.string.sh_unpriced, none) else null
    var info by remember { mutableStateOf(false) }
    if (info) AlertDialog({ info = false }, title = { Text(stringResource(R.string.sh_info)) }, text = {
        Text(listOfNotNull(stringResource(R.string.sh_info_text), unpriced, stringResource(R.string.sh_info_exact)).joinToString("\n\n"))
    }, confirmButton = { TextButton({ info = false }) { Text(stringResource(R.string.ok)) } })
    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).then(if (onBudget != null) Modifier.clickable(onClick = onBudget) else Modifier)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(money(sum), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                IconButton({ info = true }, Modifier.size(40.dp)) { Icon(Icons.Rounded.Info, stringResource(R.string.sh_info), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (list.isNotEmpty()) Text(pluralStringResource(R.plurals.sh_items, list.size, list.size) + if (unpriced != null) " · $unpriced" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (budget != null) Text(when {
                left == null -> stringResource(R.string.sh_ps_left, budget.name, money(budget.left, budget.currency))
                over -> stringResource(R.string.sh_over, money(-left))
                else -> stringResource(R.string.sh_ps_after, budget.name, money(left), money(budget.left))
            }, style = MaterialTheme.typography.bodyMedium, color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            else if (onBudget != null) Text(stringResource(R.string.sh_ps_pick), style = MaterialTheme.typography.bodySmall, color = LocalAccentText.current)
        }
        button()
    }
}

/** Only the price, for one piece, pack, kilo or litre; kept for that shop. */
@Composable
internal fun PriceDialog(name: String, store: String, unit: String, price: Double?, about: List<String> = emptyList(), onDismiss: () -> Unit, onOk: (Double, String) -> Unit) {
    var text by remember { mutableStateOf(price?.let { "%.2f".format(it) } ?: "") }
    var u by remember { mutableStateOf(unit) }
    val p = text.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it < 100_000 }
    AlertDialog(onDismiss, title = { Text(name) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (store.isEmpty()) stringResource(R.string.sh_price_any) else stringResource(R.string.sh_price_at, storeName(store)), color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (a in about) Text(a, style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(text, { text = it.take(9) }, Modifier.fillMaxWidth(), singleLine = true, isError = text.isNotBlank() && p == null, label = { Text(stringResource(R.string.sh_price, unitName(u))) },
                suffix = { Text("€") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            ScrollRow { for (x in listOf("u", "pack", "kg", "L")) OneChip(u == x, { u = x }, { Text(unitName(x)) }) }
        }
    }, confirmButton = { TextButton({ onOk(p!!, u) }, enabled = p != null) { Text(stringResource(R.string.save)) } }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.sh_not_now)) } })
}

/** One choice out of [options], in a menu that opens from the field. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DropField(label: String, options: List<String>, value: String, name: @Composable (String) -> String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }) {
        OutlinedTextField(name(value), {}, Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable), readOnly = true, singleLine = true, label = { Text(label) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) })
        ExposedDropdownMenu(open, { open = false }) {
            for (o in options) DropdownMenuItem({ Text(name(o)) }, { onPick(o); open = false }, trailingIcon = { if (o == value) Icon(Icons.Rounded.Check, null) })
        }
    }
}

/** One item: how much, which shop, price, note, section. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ItemDialog(s: AppState, i: ShopItem, onDismiss: () -> Unit) {
    var qty by remember { mutableStateOf(i.qty.q()) }
    var unit by remember { mutableStateOf(i.unit) }
    var store by remember { mutableStateOf(i.store) }
    var aisle by remember { mutableStateOf(i.aisle) }
    var price by remember { mutableStateOf(i.price?.let { "%.2f".format(it) } ?: "") }
    var note by remember { mutableStateOf(i.note) }
    fun num(t: String) = t.replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 && it < 100_000 }
    val n = num(qty)?.takeIf { it > 0 }
    val ok = n != null && (price.isBlank() || num(price) != null)
    val step = stepOf(unit)
    AlertDialog(onDismiss, title = { Text(i.name) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ qty = ((n ?: step) - step).coerceAtLeast(step).q() }) { Icon(Icons.Rounded.Remove, stringResource(R.string.sh_less)) }
                OutlinedTextField(qty, { qty = it.take(8) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.sh_qty)) }, isError = n == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                IconButton({ qty = ((n ?: 0.0) + step).q() }) { Icon(Icons.Rounded.Add, stringResource(R.string.sh_more)) }
            }
            ScrollRow { for (u in SHOP_UNITS) OneChip(unit == u, { unit = u }, { Text(unitName(u)) }) }
            OutlinedTextField(price, { price = it.take(9) }, Modifier.fillMaxWidth(), singleLine = true, isError = !(price.isBlank() || num(price) != null),
                label = { Text(stringResource(R.string.sh_price, unitName(when (unit) { "g" -> "kg"; "ml" -> "L"; else -> unit }))) }, suffix = { Text("€") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(note, { note = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.sh_note)) })
            val any = stringResource(R.string.sh_any)
            DropField(stringResource(R.string.sh_store), listOf("") + stores(s.shop), store, { it.ifEmpty { null }?.let(::storeName) ?: any }) { store = it }
            DropField(stringResource(R.string.sh_section), AISLES, aisle, { aisleEmoji(it) + " " + aisleName(it) }) { aisle = it }
            TextButton({ upd { st -> st.copy(items = st.items.filter { it.id != i.id }) }; onDismiss() }) { Text(stringResource(R.string.sh_remove), color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { TextButton({
        val p = num(price)
        upd { x -> x.copy(items = x.items.map { if (it.id == i.id) it.copy(qty = n!!, unit = unit, store = store, aisle = aisle, price = p, note = note.trim()) else it })
            .let { y -> if (p != null && p > 0 && p != i.price) setPrice(y, i.key, store, unit, p, System.currentTimeMillis()) else y } }
        onDismiss() }, enabled = ok) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}

private val COOKED = Regex("\\b(cozid|assad|frit|grelhad|estrelad|mexid|cozinhad)")

/**
 * Adding products: favourites and usual ones first, then the shop's sections; tapping a section opens its products as tiles in
 * place. Stays open to add several; the total is always at the bottom.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShopPicker(s: AppState, start: String? = null, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val st = s.shop
    var store by remember { mutableStateOf(st.at) }
    var q by remember { mutableStateOf("") }
    val all = remember(st.mine, s.food.mine) { ShopDb.all(ctx, s) }
    val keys = remember(all) { ShopDb.keys(ctx, s) }
    var tab by remember { mutableStateOf(start) } // the open section: "basics" or an aisle
    var allFirst by remember { mutableStateOf(false) }
    var priceOf by remember { mutableStateOf<Food?>(null) }
    LaunchedEffect(Unit) { OpenPrices.load(ctx) }
    val open = OpenPrices.list.value
    val book = remember(st.prices, st.trips, open) { priceBook(st, open) }
    val budget = rememberBudgets().firstOrNull { it.id == st.budget }
    var msg by remember { mutableStateOf<Int?>(null) }
    val scan = rememberScan(s, book, store, { msg = it }) { q = it }
    val speak = rememberVoice({ msg = R.string.sh_no_voice }) { q = it.take(60) }
    val t = remember(q) { typedItem(q) }
    val shown = remember(q, tab, store, all, open) { // not on [book]: tiles must not jump when you type a price
        fun own(f: Food) = store in STORES && store!! in f.stores
        when {
            t.name.isNotBlank() -> ShopDb.search(t.name, all, keys, store)
            tab == null -> emptyList()
            // Plain items (a banana, bleach), not brands: walking order.
            tab == "basics" -> all.filter { it.id[0] in "uc" && !COOKED.containsMatchIn(norm(it.pt)) || it.id[0] == 'x' && !it.id.drop(1).all(Char::isDigit) }.sortedWith(compareBy({ AISLES.indexOf(it.group) }, { norm(foodName(ctx, it)) }))
            // With a price (in this shop) first, then what the shop sells, plain items before brands.
            else -> all.filter { it.group == tab }.map { it to norm(foodName(ctx, it)) }.sortedWith(compareBy({ book[priceKey(it.first.id)]?.any { p -> store == null || p.store == store } != true }, { !own(it.first) }, { it.first.id[0] == 'o' || it.first.id.drop(1).all(Char::isDigit) }, { it.second })).map { it.first }
        }.distinctBy { it.id }
    }
    val first = remember(st.favs, st.trips, all) { (st.favs.mapNotNull { ShopDb.byKey(ctx, s, it) }.sortedBy { norm(foodName(ctx, it)) } + usual(st).mapNotNull { ShopDb.byKey(ctx, s, it.key) }).distinctBy { it.id } }
    val firstRows = first.take(if (allFirst) first.size else 6).chunked(3)
    val sections = listOf("basics") + AISLES
    val pos = rememberLazyListState()
    LaunchedEffect(q, store) { pos.scrollToItem(0) }
    LaunchedEffect(tab) { tab?.let { pos.scrollToItem((if (first.isEmpty()) 0 else firstRows.size + 1) + sections.indexOf(it)) } } // its name at the top
    fun back() { if (q.isNotEmpty()) q = "" else if (tab != null) tab = null else onDismiss() }
    @Composable fun tiles(l: List<Food>) = Row(Modifier.padding(bottom = 8.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (f in l) key(f.id) { Tile(ctx, f, st.items.firstOrNull { it.key == f.id && it.store == (store ?: "") && !it.cart }, book[priceKey(f.id)], store, f.id in st.favs, Modifier.weight(1f).fillMaxHeight(), { priceOf = f }) { putFood(ctx, book, f, store, t); buzz() } }
        repeat(3 - l.size) { Spacer(Modifier.weight(1f)) }
    }
    Dialog(::back, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text(stringResource(R.string.sh_add), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    IconButton(scan) { Icon(Icons.Rounded.QrCodeScanner, stringResource(R.string.fd_scan)) }
                }
                Column(Modifier.padding(horizontal = 12.dp)) {
                    OutlinedTextField(q, { q = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.extraLarge, placeholder = { Text(stringResource(R.string.sh_search), maxLines = 1) }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = { if (q.isNotEmpty()) IconButton({ q = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.sh_clear_search)) } else IconButton(speak) { Icon(Icons.Rounded.Mic, stringResource(R.string.sh_voice)) } })
                    StoreMenu(st, store, stringResource(R.string.sh_any)) { store = it }
                    msg?.let { Text(stringResource(it), style = MaterialTheme.typography.labelLarge) }
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), pos, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    if (q.isNotBlank()) {
                        item(key = "new") {
                            OutlinedButton({ putTyped(ctx, s, book, t, store); q = "" }, Modifier.fillMaxWidth().padding(bottom = 8.dp)) { Icon(Icons.Rounded.Add, null); Text(" " + stringResource(R.string.sh_add_typed, t.name), maxLines = 1) }
                        }
                        items(shown.chunked(3), key = { it[0].id }) { tiles(it) }
                    } else {
                        if (first.isNotEmpty()) {
                            item(key = "first") {
                                Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(stringResource(R.string.sh_fav_usual), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = LocalAccentText.current)
                                    if (first.size > 6 && !allFirst) TextButton({ allFirst = true }) { Text(stringResource(R.string.show_all_n, first.size)) }
                                }
                            }
                            items(firstRows, key = { "f" + it[0].id }) { tiles(it) }
                        }
                        for (a in sections) {
                            stickyHeader(key = "h$a") {
                                Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                                    HorizontalDivider()
                                    Row(Modifier.fillMaxWidth().clickable { tab = if (tab == a) null else a }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (a == "basics") "🧺" else aisleEmoji(a), Modifier.width(40.dp), style = MaterialTheme.typography.titleLarge)
                                        Text(if (a == "basics") stringResource(R.string.sh_basics) else aisleName(a), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                        val n = st.items.count { it.aisle == a && !it.cart }
                                        if (n > 0) Text(stringResource(R.string.sh_on_list, n), style = MaterialTheme.typography.bodySmall, color = LocalAccentText.current)
                                        Icon(if (tab == a) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, stringResource(if (tab == a) R.string.show_less else R.string.sh_more), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            if (tab == a) {
                                if (store in STORES && a != "basics") item(key = "note") {
                                    Text(stringResource(R.string.sh_store_note, storeName(store!!)), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                items(shown.chunked(3), key = { it[0].id }) { tiles(it) }
                            }
                        }
                    }
                }
                TotalBar(counted(st, store), budget, null) { Button(onDismiss) { Text(stringResource(R.string.done)) } }
            }
        }
    }
    priceOf?.let { f ->
        val now = shownPrice(book[priceKey(f.id)], store)
        PriceDialog(foodName(ctx, f), store ?: "", now?.unit ?: "u", now?.price?.takeIf { now.mine && now.store == (store ?: "") }, listOfNotNull(now?.let { priceText(it) + " · " + priceFrom(it, true) }, cheaperText(book[priceKey(f.id)], now)), { priceOf = null }) { p, u ->
            upd { setPrice(it, f.id, store ?: "", u, p, System.currentTimeMillis()) }; priceOf = null }
    }
}

@Composable private fun priceText(p: Price) = money(p.price) + if (p.unit == "u") "" else " / " + unitName(p.unit)
/** The shop and the day of a price; [full]: also that it is not yours. */
@Composable private fun priceFrom(p: Price, full: Boolean): String {
    val day = Instant.ofEpochMilli(p.at).atZone(ZoneId.systemDefault())
    return listOfNotNull(storeName(p.store).ifEmpty { null }, dateFmt(if (day.year == LocalDate.now().year) "d MMM" else "MMM yyyy").format(day), if (p.mine || !full) null else stringResource(R.string.sh_open_data)).joinToString(" · ")
}
@Composable private fun cheaperText(l: List<Price>?, p: Price?) = cheaper(l, p)?.let { stringResource(R.string.sh_cheaper, storeName(it.store), money(it.price)) }
/** The pack's size. */
@Composable private fun sizeText(f: Food) = f.pack?.let { p -> if (p >= 1000) (p / 1000).q() + if (liquid(f)) " L" else " kg" else p.q() + " " + foodUnit(f) }

/** A product to tap: on the list it takes its section's colour and gets − and +; tap the price to set yours, the star for a favourite. */
@Composable
private fun Tile(ctx: Context, f: Food, on: ShopItem?, prices: List<Price>?, store: String?, fav: Boolean, modifier: Modifier, onPrice: () -> Unit, onAdd: () -> Unit) =
    Card({ if (on == null) onAdd() else updItem(on.id) { it.copy(qty = it.qty + stepOf(it.unit)) } }, modifier, colors = CardDefaults.cardColors(if (on != null) aisleTint(f.group) else MaterialTheme.colorScheme.surfaceContainerHighest)) {
        val soft = MaterialTheme.colorScheme.onSurfaceVariant
        Box(Modifier.fillMaxWidth()) {
            Text(productEmoji(foodName(ctx, f), f.group), Modifier.align(Alignment.Center).padding(top = 8.dp), style = MaterialTheme.typography.headlineMedium)
            Box(Modifier.align(Alignment.TopEnd).size(40.dp).clickable { upd { it.copy(favs = if (fav) it.favs - f.id else it.favs + f.id) } }, Alignment.Center) {
                Icon(if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, stringResource(R.string.sh_fav), Modifier.size(20.dp), tint = if (fav) MaterialTheme.colorScheme.primary else soft) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FitWords(foodName(ctx, f).removeSuffix(" (" + storeName(store ?: "") + ")"), MaterialTheme.typography.labelLarge, maxLines = 4, textAlign = TextAlign.Center)
            packName(ctx, f)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = soft, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
            sizeText(f)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = soft) }
            val p = shownPrice(prices, store)
            Column(Modifier.fillMaxWidth().clickable(onClick = onPrice).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(p?.let { priceText(it) } ?: stringResource(R.string.sh_add_price), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (p == null) LocalAccentText.current else MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                if (p != null) Text(priceFrom(if (p.store == store) p.copy(store = "") else p, false), style = MaterialTheme.typography.labelSmall, color = soft, textAlign = TextAlign.Center)
                cheaperText(prices, p)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = LocalAccentText.current, textAlign = TextAlign.Center) }
            }
            if (on != null) Stepper(on) { upd { x -> x.copy(items = x.items.filter { it.id != on.id }) } }
        }
    }

/** A suggestion under the box: tap to add it; once on the list, − and + change how many. */
@Composable
private fun PickRow(ctx: Context, f: Food, on: ShopItem?, prices: List<Price>?, store: String?, onAdd: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(enabled = on == null, onClick = onAdd).heightIn(min = 60.dp).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(productEmoji(foodName(ctx, f), f.group), Modifier.width(40.dp), style = MaterialTheme.typography.titleLarge)
    val p = shownPrice(prices, store)
    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
        Text(foodName(ctx, f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        packName(ctx, f)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Text(listOfNotNull(sizeText(f), p?.let { priceText(it) }, p?.let { storeName(it.store).ifEmpty { null } }).joinToString(" · ").ifEmpty { aisleName(f.group) }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (on == null) FilledTonalIconButton(onAdd) { Icon(Icons.Rounded.Add, stringResource(R.string.fd_add)) }
    else Stepper(on) { upd { x -> x.copy(items = x.items.filter { it.id != on.id }) } }
}
