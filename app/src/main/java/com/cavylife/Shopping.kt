package com.cavylife

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZoneId
import kotlin.math.ceil

// ---- Shopping list: what to buy, in which shop, what it costs; past shops give the usual items and last prices ----

/** The chains the products carry (Food.stores letters, tools/build_foods.py); any other shop is kept by its own name. */
val STORES = linkedMapOf("c" to "Continente", "p" to "Pingo Doce", "l" to "Lidl", "m" to "Mercadona", "a" to "Auchan", "d" to "Aldi", "i" to "Intermarché", "n" to "Minipreço")
fun storeName(id: String) = STORES[id] ?: id

/** Shop sections in walking order; names in the string-array shop_aisles. */
val AISLES = listOf("fruit", "veg", "grain", "meat", "fish", "egg", "dairy", "legume", "nuts", "fat", "spice", "sweet", "fast", "drink", "baby", "hygiene", "pharm", "clean", "paper", "pet", "home", "mine")
private val EDIBLE = AISLES.take(13).toSet()
val SHOP_UNITS = listOf("u", "pack", "kg", "g", "L", "ml")

/** [key]: the food's id, or "s:name" for a typed one. [store] "" = any. [price]: for one [unit] (g and ml: for a kilo or litre). */
data class ShopItem(val id: Long, val key: String, val name: String, val aisle: String, val store: String = "", val qty: Double = 1.0, val unit: String = "u",
                    val note: String = "", val price: Double? = null, val cart: Boolean = false)

/** A finished shop. */
data class ShopTrip(val at: Long, val store: String, val items: List<ShopItem>)

data class ShopState(
    val items: List<ShopItem> = emptyList(),
    val trips: List<ShopTrip> = emptyList(), // newest first
    val stores: List<String> = emptyList(), // shops you added
    val mine: List<Food> = emptyList(), // items you typed
    val at: String? = null, // the shop chosen on the page; null = all
    val begun: Long = 0, // shopping since; 0 = not shopping
    val lastTip: String = "", // the popup of the last shop: another one next time
    val budget: String? = null, // the PocketSafe budget the total is compared with
    val prices: List<Price> = emptyList(), // typed by you; what you paid is in [trips]
    val favs: Set<String> = emptySet(), // starred products (their ids)
)

fun lineTotal(i: ShopItem) = i.price?.let { it * i.qty / if (i.unit == "g" || i.unit == "ml") 1000 else 1 }
fun total(l: List<ShopItem>) = l.sumOf { lineTotal(it) ?: 0.0 }

/** What the budget still has once [l] is paid, to the cent; below 0 = too much. Prices are in euros: null for another currency. */
fun leftAfter(b: PocketBudget, l: List<ShopItem>): Double? = if (b.currency == "EUR") Math.round((b.left - total(l)) * 100) / 100.0 else null

/** What to buy in [store]: its items and those for any shop. */
fun inStore(l: List<ShopItem>, store: String?) = if (store == null) l else l.filter { it.store == store || it.store.isEmpty() }

/** What the total on the add page counts: the page's own list; with another shop chosen there, everything, so the value never drops by choosing. */
fun counted(st: ShopState, store: String?) = if (store == st.at) inStore(st.items, store) else st.items

/** Your last price for it, in that shop if there is one. */
fun lastPrice(st: ShopState, key: String, unit: String, store: String): Double? {
    val seen = priceBook(st, emptyList())[priceKey(key)].orEmpty().filter { it.unit == baseUnit(unit) }
    return (seen.firstOrNull { it.store == store } ?: seen.firstOrNull().takeIf { store.isEmpty() })?.price
}

/** Adds [i] with its last price; already on the list for that shop: unchanged. */
fun addShop(st: ShopState, i: ShopItem): ShopState {
    if (st.items.any { it.key == i.key && it.store == i.store && !it.cart }) return st
    val id = maxOf(System.currentTimeMillis(), (st.items.maxOfOrNull { it.id } ?: 0) + 1)
    return st.copy(items = st.items + i.copy(id = id, cart = false, price = i.price ?: lastPrice(st, i.key, i.unit, i.store)))
}

/** One tap on − or +. */
fun stepOf(unit: String) = when (unit) { "g", "ml" -> 50.0; "kg", "L" -> 0.5; else -> 1.0 }

/** Text typed in the list: "2 leites" -> 2 leites, "1,5 kg de batatas" -> 1.5 kg batatas; no number = 1. [unit] null = not said. */
data class Typed(val name: String, val qty: Double = 1.0, val unit: String? = null)
private val TYPED = Regex("(\\d{1,4}(?:[.,]\\d{1,2})?)\\s*(?:(kg|g|l|ml)\\b\\s*|x\\s+|\\s)(?:de\\s+|of\\s+)?(\\p{L}.*)", RegexOption.IGNORE_CASE)
fun typedItem(text: String): Typed {
    val m = TYPED.matchEntire(text.trim()) ?: return Typed(text.trim())
    val n = m.groupValues[1].replace(',', '.').toDouble()
    return if (n <= 0) Typed(text.trim()) else Typed(m.groupValues[3], n, m.groupValues[2].lowercase().let { if (it == "l") "L" else it }.ifEmpty { null })
}

/** [addShop], but typed again it means more of it. */
fun addMore(st: ShopState, i: ShopItem): ShopState {
    val on = st.items.firstOrNull { it.key == i.key && it.store == i.store && it.unit == i.unit && !it.cart } ?: return addShop(st, i)
    return st.copy(items = st.items.map { if (it.id == on.id) it.copy(qty = it.qty + i.qty) else it })
}

/** Products of the last shops that are not on the list, the latest first. */
fun recent(st: ShopState): List<ShopItem> {
    val on = st.items.map { it.key }.toSet()
    return st.trips.flatMap { it.items }.distinctBy { it.key }.filter { it.key !in on }.take(9)
}

/** Bought in at least 2 of the last 10 shops, the most frequent first; after a single shop, everything in it. */
fun usual(st: ShopState): List<ShopItem> {
    val last = st.trips.take(10)
    return last.flatMap { t -> t.items.distinctBy { it.key } }.groupBy { it.key }.values.filter { it.size >= minOf(2, last.size) }.sortedByDescending { it.size }.map { it.first().copy(note = "") }
}

/** In at least 3 of the last 5 shops but not on the list. */
fun forgotten(st: ShopState): List<ShopItem> {
    val on = st.items.map { it.key }.toSet()
    return st.trips.take(5).flatMap { t -> t.items.distinctBy { it.key } }.groupBy { it.key }.values.filter { it.size >= 3 && it[0].key !in on }.map { it[0] }
}

/** The cart becomes a past shop; what was not bought stays on the list. */
fun finishShop(st: ShopState, now: Long): ShopState {
    val got = inStore(st.items, st.at).filter { it.cart }
    if (got.isEmpty()) return st.copy(begun = 0)
    val store = st.at ?: got.map { it.store }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: ""
    // An item for any shop was bought here: its price is this shop's price.
    val trip = ShopTrip(now, store, got.map { it.copy(cart = false, store = it.store.ifEmpty { store }) })
    return st.copy(items = st.items - got.toSet(), trips = (listOf(trip) + st.trips).take(100), begun = 0)
}

/** Foods bought in the last [days] days, newest first, for the food picker (only those with nutrition). */
fun boughtFoods(st: ShopState, now: Long, days: Int = 14): List<String> =
    st.trips.filter { it.at > now - days * 86_400_000L }.flatMap { it.items }.map { it.key }.filter { !it.startsWith("x") && !it.startsWith("s:") }.distinct()

/** Grams or ml of a line; a pack without a known size counts as [pack]. */
private fun amountOf(i: ShopItem, f: Food?, pack: Double) = i.qty * when (i.unit) { "kg", "L" -> 1000.0; "g", "ml" -> 1.0; else -> f?.pack ?: pack }

private val SPIRITS = Regex("\\b(gin|vodka|whisky|rum|licor|aguardente|ginjinha|brandy|liqueur)\\b")
private val WINE = Regex("\\b(vinho|espumante|champanhe|moscatel|sangria|vermute|wine|champagne)\\b")
private val BEER = Regex("\\b(cervejas?|sidra|radler|beer|cider)\\b")
private val SODA = Regex("\\b(refrigerante|cola|coca|pepsi|fanta|sumol|seven|7up|sprite|ice tea|iced tea|nectar|groselha|ginger ale|tonica|energetica|red bull|monster|limonada|guarana|soda)\\b")
private val LIGHT = Regex("\\b(zero|light|diet|0%|sem (acucar|alcool)|sugar.free|alcohol.free)\\b")

/** kcal of an alcoholic or sugary drink on the list, 0 for anything else. */
internal fun drinkKcal(i: ShopItem, f: Food?): Double {
    if (i.aisle != "drink") return 0.0
    val n = norm(i.name)
    if (LIGHT.containsMatchIn(n)) return 0.0
    val (k, pack) = when {
        SPIRITS.containsMatchIn(n) -> 230.0 to 700.0; WINE.containsMatchIn(n) -> 80.0 to 750.0; BEER.containsMatchIn(n) -> 43.0 to 330.0
        SODA.containsMatchIn(n) -> 40.0 to 1000.0; else -> return 0.0
    }
    return (f?.k?.takeIf { it > 0 } ?: k) * amountOf(i, f, pack) / 100
}

private val NOT_TREAT = Regex("\\b(acucar|adocante|stevia|mel|cacau|sem acucar|fermento|sugar|honey|sweetener|proteina|protein|gelatina|pastilhas?|bolachas? de (agua|arroz))\\b")
/** A sweet or a salty snack (not sugar, honey and the like). */
internal fun treat(i: ShopItem) = !NOT_TREAT.containsMatchIn(norm(i.name)) && (i.aisle == "sweet" || inTaste(Food("", i.name, i.name, i.aisle, 0.0, 0.0, 0.0, 0.0), false))

/** Advice on a list: [id] picks the text, [args] fill it. */
data class ShopTip(val id: String, val args: List<Any> = emptyList())

/** What stands out in [l], the most important first. [left]: money available in PocketSafe, null = unknown. */
fun shopTips(s: AppState, l: List<ShopItem>, foods: (String) -> Food?, left: Double?, now: Long, zone: ZoneId): List<ShopTip> {
    val out = mutableListOf<ShopTip>()
    val sum = total(l)
    val lose = s.profile?.mainGoal == Goal.LOSE_WEIGHT || s.profile?.extraGoals?.contains(Goal.LOSE_WEIGHT) == true
    val food = l.filter { it.aisle in EDIBLE }
    val treats = food.filter(::treat)
    if (left != null && sum > left) {
        // What could stay behind: treats and sweet drinks with a price, the dearest first, until it fits.
        var over = sum - left
        val drop = (treats + l.filter { drinkKcal(it, foods(it.key)) > 0 }).distinct().filter { lineTotal(it) != null }.sortedByDescending { lineTotal(it) }.takeWhile { val go = over > 0; over -= lineTotal(it)!!; go }
        out += if (drop.isEmpty()) ShopTip("over", listOf(sum - left)) else ShopTip("over_drop", listOf(sum - left, drop.joinToString(", ") { it.name }))
    }
    if (treats.size >= (if (lose) 3 else 4) && treats.size * 4 >= food.size) out += ShopTip(if (lose) "sweets_lose" else "sweets", listOf(treats.size))
    val kcal = l.sumOf { drinkKcal(it, foods(it.key)) }
    val target = foodTargets(s, now, zone, day = null)?.kcal ?: 2000
    if (kcal >= target * 0.5) out += ShopTip("drinks", listOf((kcal / 10).toInt() * 10, (kcal * 100 / target).toInt()))
    if (food.size >= 6) {
        if (food.none { it.aisle == "veg" || it.aisle == "fruit" }) out += ShopTip("noveg")
        if (food.none { it.aisle in setOf("meat", "fish", "egg", "legume", "dairy") }) out += ShopTip("noprotein")
    }
    val past = s.shop.trips.take(8).map { total(it.items) }.filter { it > 0 }
    if (past.size >= 3 && sum > past.average() * 1.3) out += ShopTip("money", listOf(sum, past.average()))
    forgotten(s.shop).takeIf { it.isNotEmpty() }?.let { f -> out += ShopTip("forgot", listOf(f.take(4).joinToString(", ") { it.name })) }
    return out
}

/** The popup when a shop begins: over the money first, else one that was not the last one shown. */
fun shopPopup(tips: List<ShopTip>, last: String): ShopTip? =
    tips.firstOrNull { it.id.startsWith("over") } ?: tips.firstOrNull { it.id != last } ?: tips.firstOrNull()

/** The meal plan's ingredients as list items: pieces when the food has them, else grams rounded up to 50. */
fun planItems(need: Map<String, Double>, foods: Map<String, Food>, name: (Food) -> String): List<ShopItem> = need.mapNotNull { (id, g) ->
    val f = foods[id] ?: return@mapNotNull null
    val piece = f.unitG?.takeIf { f.unit == "u" && it > 0 }
    if (piece != null) ShopItem(0, id, name(f), f.group, qty = ceil(g / piece - 0.2).coerceAtLeast(1.0))
    else ShopItem(0, id, name(f), f.group, qty = ceil(g / 50) * 50, unit = foodUnit(f))
}

/** The list and past shops with every product's name in the app's language now: an item keeps the name it had when it was added. */
fun ShopState.localized(ctx: Context, s: AppState): ShopState {
    fun ShopItem.now() = ShopDb.byKey(ctx, s, key)?.let { foodName(ctx, it) }?.takeIf { it.isNotBlank() }?.let { copy(name = it) } ?: this
    return copy(items = items.map { it.now() }, trips = trips.map { t -> t.copy(items = t.items.map { it.now() }) })
}

/** Everything a shop could have: your items, the foods, and assets/shop.json (things without nutrition: cleaning, hygiene, spices...). */
object ShopDb {
    @Volatile private var extra: Pair<List<Food>, List<String>>? = null
    @Synchronized private fun extra(ctx: Context) = extra ?: FoodDb.read(ctx, "shop.json").let { it to foodKeys(it) }.also { extra = it }

    fun warm(ctx: Context) { extra(ctx) }
    fun all(ctx: Context, s: AppState) = s.shop.mine + s.food.mine + extra(ctx).first + FoodDb.base(ctx)
    fun keys(ctx: Context, s: AppState) = foodKeys(s.shop.mine + s.food.mine) + extra(ctx).second + FoodDb.baseKeys(ctx)
    @Volatile private var index: Map<String, Food>? = null
    fun byKey(ctx: Context, s: AppState, key: String): Food? = s.shop.mine.firstOrNull { it.id == key } ?: s.food.mine.firstOrNull { it.id == key } ?: FoodDb.baseById(ctx, key)
        ?: (index ?: extra(ctx).first.associateBy { it.id }.also { index = it })[key]

    /** [q] in every shop's products, those of [store] first; the order of the search is kept inside each part. */
    fun search(q: String, all: List<Food>, keys: List<String>, store: String?): List<Food> = foodSearch(q, all, keys).sortedByDescending { store != null && store in STORES && store in it.stores }
}

// ---- JSON ----

private fun ShopItem.json() = JSONObject().put("id", id).put("k", key).put("n", name).put("a", aisle).put("s", store).put("q", qty).put("u", unit).put("t", note).put("p", price ?: JSONObject.NULL).put("c", cart)
private fun itemFrom(o: JSONObject) = ShopItem(o.getLong("id"), o.getString("k"), o.getString("n"), o.optString("a", "mine"), o.optString("s"), o.optDouble("q", 1.0), o.optString("u", "u"),
    o.optString("t"), if (o.isNull("p")) null else o.getDouble("p"), o.optBoolean("c"))
private fun <T> JSONArray?.list(f: (JSONObject) -> T) = if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }

fun ShopState.json(): JSONObject = JSONObject().put("items", JSONArray(items.map { it.json() }))
    .put("trips", JSONArray(trips.map { t -> JSONObject().put("at", t.at).put("s", t.store).put("i", JSONArray(t.items.map { it.json() })) }))
    .put("stores", JSONArray(stores)).put("mine", JSONArray(mine.map { it.json() })).put("at", at ?: JSONObject.NULL).put("begun", begun).put("tip", lastTip).put("budget", budget ?: JSONObject.NULL)
    .put("prices", JSONArray(prices.map { it.json() })).put("favs", JSONArray(favs.toList()))

fun parseShop(o: JSONObject?): ShopState = if (o == null) ShopState() else ShopState(o.optJSONArray("items").list(::itemFrom),
    o.optJSONArray("trips").list { ShopTrip(it.getLong("at"), it.optString("s"), it.optJSONArray("i").list(::itemFrom)) },
    o.optJSONArray("stores")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(), o.optJSONArray("mine").list(::foodFrom),
    if (o.isNull("at")) null else o.getString("at"), o.optLong("begun"), o.optString("tip"), if (o.isNull("budget")) null else o.getString("budget"),
    o.optJSONArray("prices").list(::priceFrom), o.optJSONArray("favs")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet())
