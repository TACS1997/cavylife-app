package com.cavylife

import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Opens the camera scanner; [onCode] gets the digits of the barcode. */
fun scanCode(ctx: android.content.Context, onCode: (String) -> Unit) {
    GmsBarcodeScanning.getClient(ctx, GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E).build()).startScan()
        .addOnSuccessListener { b -> b.rawValue?.filter { it.isDigit() }.orEmpty().ifBlank { null }?.let(onCode) }
}

/** Packaged foods by barcode, from Open Food Facts (ODbL). A scanned food is kept in your own foods as "b<code>", so it works offline next time. */
object Barcodes {
    /** The product, or null when Open Food Facts has no kcal for it; throws when offline. */
    suspend fun lookup(code: String): Food? = withContext(Dispatchers.IO) {
        val c = URL("https://world.openfoodfacts.org/api/v2/product/$code.json?fields=product_name,product_name_pt,product_name_en,brands,nutriments,serving_quantity")
            .openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "CavyLife/${BuildConfig.VERSION_NAME} (Android)")
        try { if (c.responseCode == 404) null else offFood(code, JSONObject(c.inputStream.bufferedReader().readText())) } finally { c.disconnect() }
    }
}

/** Products sold in Portugal by name, online (search.openfoodfacts.org), for what the built-in list does not have. Throws when offline. */
object OffSearch {
    suspend fun search(q: String): List<Food> = withContext(Dispatchers.IO) {
        val query = java.net.URLEncoder.encode("$q AND countries:\"en:portugal\"", "UTF-8")
        val c = URL("https://search.openfoodfacts.org/search?q=$query&page_size=25&langs=pt&fields=code,product_name,product_name_pt,product_name_en,brands,nutriments,serving_quantity")
            .openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 10_000
        c.setRequestProperty("User-Agent", "CavyLife/${BuildConfig.VERSION_NAME} (Android)")
        try {
            val hits = JSONObject(c.inputStream.bufferedReader().readText()).optJSONArray("hits") ?: return@withContext emptyList()
            (0 until hits.length()).mapNotNull { i ->
                val h = hits.getJSONObject(i)
                // This service gives brands as a list like ["xx:continente"]: the barcode reader wants "Continente".
                h.optJSONArray("brands")?.let { b -> h.put("brands", b.optString(0).substringAfter(':').replaceFirstChar { it.uppercase() }) }
                offFood(h.optString("code"), JSONObject().put("product", h))
            }.filter(::believable)
        } finally { c.disconnect() }
    }
}

/** Label numbers that add up: kcal within 20 % (or 15 kcal) of 4 x protein + 4 x carbs + 9 x fat + 2 x fibre (same rule as the built-in list). */
fun believable(f: Food) = f.k in 0.0..900.0 && f.p + f.c + f.f <= 105 && kotlin.math.abs(f.k - (4 * f.p + 4 * f.c + 9 * f.f + 2 * f.fi)) <= maxOf(15.0, 0.2 * f.k)

/** Open Food Facts answer -> a food per 100 g; null without a product or its kcal. */
fun offFood(code: String, o: JSONObject): Food? {
    val p = o.optJSONObject("product") ?: return null
    val n = p.optJSONObject("nutriments") ?: return null
    fun v(k: String) = n.optDouble("${k}_100g").takeIf { !it.isNaN() }
    val kcal = v("energy-kcal") ?: v("energy")?.let { it / 4.184 } ?: return null // energy alone is kJ
    fun s(k: String) = p.optString(k).trim()
    val brand = s("brands").substringBefore(',').trim()
    fun named(x: String) = x.ifBlank { s("product_name") }.ifBlank { code }.let { if (brand.isNotBlank() && !it.contains(brand, true)) "$it ($brand)" else it }
    val serving = p.optDouble("serving_quantity").takeIf { !it.isNaN() && it > 0 }
    return Food("b$code", named(s("product_name_en")), named(s("product_name_pt")), "mine", kcal, v("proteins") ?: 0.0, v("carbohydrates") ?: 0.0, v("fat") ?: 0.0,
        v("fiber") ?: 0.0, serving?.let { "u" }, serving)
}
