package com.cavylife

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneOffset

// ---- What products cost: your own prices (typed or paid) and Open Prices, a free database people fill in from shelves and receipts ----

/** [key]: see [priceKey]. [store] "" = not said. [price] for one [unit] ("u", "pack", "kg" or "L"). [mine]: typed or paid by you. */
data class Price(val key: String, val store: String, val unit: String, val price: Double, val at: Long, val mine: Boolean = true)

/** Packaged products by barcode, whichever list they came from ("o", "x" or scanned "b"); anything else by its id. */
fun priceKey(id: String) = if (id.length > 7 && id[0] in "oxb" && id.drop(1).all(Char::isDigit)) id.drop(1) else id
fun baseUnit(u: String) = when (u) { "g" -> "kg"; "ml" -> "L"; else -> u }

/** Every known price by product: yours first, newest first, one for each shop and unit; an open price only where you have none. */
fun priceBook(st: ShopState, open: List<Price>): Map<String, List<Price>> {
    val paid = st.trips.flatMap { t -> t.items.mapNotNull { i -> i.price?.let { Price(priceKey(i.key), i.store.ifEmpty { t.store }, baseUnit(i.unit), it, t.at) } } }
    return ((st.prices + paid).sortedByDescending { it.at } + open.sortedByDescending { it.at }).distinctBy { Triple(it.key, it.store, it.unit) }.groupBy { it.key }
}

/** The price to show for a product: the one of [store] when there is one, else the first known. */
fun shownPrice(l: List<Price>?, store: String?): Price? = l?.firstOrNull { store != null && it.store == store } ?: l?.firstOrNull()

/** A lower price for the same unit in another shop. */
fun cheaper(l: List<Price>?, than: Price?): Price? =
    if (than == null || than.store.isEmpty()) null else l?.filter { it.unit == than.unit && it.store.isNotEmpty() && it.store != than.store && it.price < than.price - 0.004 }?.minByOrNull { it.price }

/** Remembers what [key] costs in [store], also for that product on the list. */
fun setPrice(st: ShopState, key: String, store: String, unit: String, price: Double, now: Long): ShopState {
    val k = priceKey(key); val u = baseUnit(unit)
    return st.copy(prices = (listOf(Price(k, store, u, price, now)) + st.prices.filter { it.key != k || it.store != store || it.unit != u }).take(3000),
        items = st.items.map { i ->
            if (priceKey(i.key) != k || i.store != store) i
            else if (baseUnit(i.unit) == u) i.copy(price = price)
            else if (i.price == null) i.copy(price = price, unit = u) // first price, given per kilo: so is the item
            else i
        })
}

/** Fruit and vegetables have no barcode: Open Prices names them by category. */
private val FRESH = mapOf("en:apples" to "u168204", "en:bananas" to "u173944", "en:oranges" to "u169097", "en:pears" to "u169118", "en:strawberries" to "u167762", "en:watermelons" to "u167765",
    "en:pineapples" to "u169124", "en:mangoes" to "u169910", "en:kiwis" to "u168153", "en:peaches" to "u169928", "en:plums" to "u169949", "en:cherries" to "u171719", "en:avocados" to "u171705",
    "en:lemons" to "u167746", "en:broccoli" to "u169967", "en:carrots" to "u170393", "en:tomatoes" to "u170457", "en:cucumbers" to "u168409", "en:onions" to "u170000", "en:zucchini" to "u169291",
    "en:garlic" to "u169230", "en:pumpkins" to "u168449", "en:eggplants" to "u169229")

/** Open Prices records -> prices in the chains the app knows, at most two years old, without offers. */
fun openPrices(a: JSONArray, today: LocalDate): List<Price> = (0 until a.length()).mapNotNull { n ->
    val o = a.getJSONObject(n)
    val shop = norm(o.optJSONObject("location")?.optString("osm_name").orEmpty())
    val store = STORES.entries.firstOrNull { Regex("\\b" + norm(it.value) + "\\b").containsMatchIn(shop) }?.key ?: return@mapNotNull null
    val date = runCatching { LocalDate.parse(o.optString("date")) }.getOrNull()?.takeIf { it > today.minusYears(2) && it <= today.plusDays(1) } ?: return@mapNotNull null
    val price = (if (o.optBoolean("price_is_discounted")) o.optDouble("price_without_discount") else o.optDouble("price")).takeIf { it > 0 && it < 1000 } ?: return@mapNotNull null // NaN fails too
    if (o.optString("currency") != "EUR") return@mapNotNull null
    val key = if (o.optString("type") == "PRODUCT") o.optString("product_code").takeIf { it.isNotEmpty() && it.all(Char::isDigit) } else FRESH[o.optString("category_tag")]
    Price(key ?: return@mapNotNull null, store, if (o.optString("price_per") == "KILOGRAM") "kg" else "u", price, date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), mine = false)
}

/** The open prices on this phone: the list that comes with the app, then a fresh one at most once a week. */
object OpenPrices {
    val list = mutableStateOf<List<Price>>(emptyList())
    private const val URL_PT = "https://prices.openfoodfacts.org/api/v1/prices?location__osm_address_country_code=PT&size=100&order_by=-date&page="
    private val FIELDS = listOf("type", "product_code", "category_tag", "price", "price_is_discounted", "price_without_discount", "price_per", "currency", "date")

    /** Nothing about the user is sent: plain GETs of the public list for Portugal. Offline: the list already here. */
    suspend fun load(ctx: Context) = withContext(Dispatchers.IO) {
        val f = File(ctx.filesDir, "open_prices.json")
        fun show(t: String) { openPrices(JSONArray(t), LocalDate.now()).let { if (it.isNotEmpty()) list.value = it } }
        if (list.value.isEmpty()) runCatching { show(f.readText()) }.onFailure { runCatching { show(ctx.assets.open("open_prices.json").bufferedReader().readText()) } }
        if (android.os.Build.FINGERPRINT == "robolectric" || System.currentTimeMillis() - f.lastModified() < 7 * 86_400_000L) return@withContext
        runCatching {
            val all = JSONArray()
            var page = 1; var pages = 1
            while (page <= minOf(pages, 40)) {
                val c = URL(URL_PT + page).openConnection() as HttpURLConnection
                c.connectTimeout = 15_000; c.readTimeout = 15_000
                c.setRequestProperty("User-Agent", "CavyLife/${BuildConfig.VERSION_NAME} (Android)")
                val o = try { JSONObject(c.inputStream.bufferedReader().readText()) } finally { c.disconnect() }
                pages = o.getInt("pages"); page++
                val items = o.getJSONArray("items")
                for (i in 0 until items.length()) items.getJSONObject(i).let { x ->
                    all.put(JSONObject().apply { for (k in FIELDS) if (!x.isNull(k)) put(k, x.get(k)); put("location", JSONObject().put("osm_name", x.optJSONObject("location")?.optString("osm_name").orEmpty())) }) }
            }
            if (openPrices(all, LocalDate.now()).isEmpty()) return@runCatching // an odd answer never replaces a good list
            val t = all.toString()
            File(ctx.filesDir, "open_prices.tmp").let { it.writeText(t); it.renameTo(f) }
            show(t)
        }
    }
}

internal fun Price.json(): JSONObject = JSONObject().put("k", key).put("s", store).put("u", unit).put("p", price).put("at", at)
internal fun priceFrom(o: JSONObject) = Price(o.getString("k"), o.optString("s"), o.optString("u", "u"), o.getDouble("p"), o.optLong("at"))
