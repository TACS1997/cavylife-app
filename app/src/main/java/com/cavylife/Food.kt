package com.cavylife

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

// Food module (1.37): foods inside meals, daily targets from profile + goal, adjusted by the weight trend.

/** A food, values per 100 g. [unit]: "u" one piece, "s" slice, "t" spoon, "g" glass/cup, of [unitG] grams. Ids: "u…" USDA, "m…" your own. */
data class Food(val id: String, val en: String, val pt: String, val group: String,
                val k: Double, val p: Double, val c: Double, val f: Double, val fi: Double = 0.0, val unit: String? = null, val unitG: Double? = null,
                val stores: String = "", val pack: Double? = null, // letters of the shops known to sell it (STORES), pack size in g or ml
                val orig: String = "") // the name printed on the packet, when [en] and [pt] are translations of it

/** What was eaten: its own totals, so editing or deleting a food never changes past days. food "quick" = typed kcal. */
data class FoodEntry(val food: String, val name: String, val g: Double, val k: Double, val p: Double, val c: Double, val f: Double)

/** A saved combo ("my breakfast"): log it all with one tap. */
data class Recipe(val id: Long, val name: String, val items: List<FoodEntry>)

enum class Sex { MALE, FEMALE }
enum class Diet { BALANCED, LOW_CARB, KETO, HIGH_PROTEIN, VEGETARIAN, VEGAN }

/** [activity]: 0 mostly sitting, 1 on your feet, 2 physical work. [kcal]: your own daily target instead of the calculated one. */
data class FoodProfile(val birthYear: Int, val sex: Sex, val activity: Int = 0, val diet: Diet = Diet.BALANCED, val kcal: Int? = null,
                       val move: Boolean = true) // the kcal of exercise count towards what can be eaten

data class FoodState(
    val profile: FoodProfile? = null, // null = setup not done yet
    val mine: List<Food> = emptyList(), // your own foods
    val recipes: List<Recipe> = emptyList(),
    val recent: List<String> = emptyList(), // food ids, newest first
    val favs: Set<String> = emptySet(),
    val prefs: FoodPrefs = FoodPrefs(),
    val plan: List<Planned> = emptyList(), // the week plan (Plan.kt)
    val bought: Set<String> = emptySet(), // shopping list: food ids ticked as bought
    val have: Set<String> = emptySet(), // shopping list: food ids already at home (left off)
)

data class Macros(val k: Double = 0.0, val p: Double = 0.0, val c: Double = 0.0, val f: Double = 0.0) {
    operator fun plus(o: Macros) = Macros(k + o.k, p + o.p, c + o.c, f + o.f)
}

fun entryOf(food: Food, g: Double, name: String) = FoodEntry(food.id, name, g, food.k * g / 100, food.p * g / 100, food.c * g / 100, food.f * g / 100)
fun FoodEntry.macros() = Macros(k, p, c, f)

/** Typed calories (and optional macros), no food behind them. */
fun quickEntry(name: String, kcal: Double, p: Double = 0.0, c: Double = 0.0, f: Double = 0.0) = FoodEntry("quick", name, 0.0, kcal, p, c, f)

/** A meal's totals: its foods, else its estimated kcal (eating out), else unknown (null). */
fun mealMacros(m: Meal): Macros? = when {
    m.foods.isNotEmpty() -> m.foods.fold(Macros()) { a, e -> a + e.macros() }
    m.kcal != null -> Macros(m.kcal.toDouble())
    else -> null
}

/** One day: totals of the meals with something logged, and how many meals have nothing (only "I ate"). */
data class FoodDay(val total: Macros, val unknown: Int, val meals: List<Meal>)

fun foodDay(meals: List<Meal>, day: LocalDate, zone: ZoneId): FoodDay {
    val on = meals.filter { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() == day }.sortedBy { it.at }
    return FoodDay(on.mapNotNull(::mealMacros).fold(Macros()) { a, m -> a + m }, on.count { mealMacros(it) == null }, on)
}

/** Eating-out estimate for a meal size: 0 small, 1 normal, 2 big. */
fun outKcal(size: Int) = when (size) { 0 -> 500; 2 -> 1200; else -> 800 }

/** Adds [items] to meal [mealId] (diabetic mode: its carbs follow the foods). */
fun addFoods(s: AppState, mealId: Long, items: List<FoodEntry>): AppState = s.copy(
    meals = s.meals.map { m -> if (m.id != mealId) m else m.copy(foods = m.foods + items).let { x -> if (s.has(Module.DIABETES)) x.copy(carbs = x.foods.sumOf { it.c }.roundToInt()) else x } },
    food = s.food.copy(recent = (items.map { it.food }.filter { it != "quick" } + s.food.recent).distinct().take(30)),
)

fun setFoods(s: AppState, mealId: Long, items: List<FoodEntry>): AppState = s.copy(
    meals = s.meals.map { m -> if (m.id != mealId) m else m.copy(foods = items).let { x -> if (s.has(Module.DIABETES)) x.copy(carbs = x.foods.sumOf { it.c }.roundToInt()) else x } })

/** Mifflin-St Jeor resting energy (kcal/day). */
fun bmr(kg: Double, cm: Int, age: Int, sex: Sex) = 10 * kg + 6.25 * cm - 5 * age + if (sex == Sex.MALE) 5 else -161

/**
 * kcal a day to add or take away from how the weight really moves (last 3 weeks, at least 3 weigh-ins over 10+ days):
 * losing weight but not going down -> -150; going down faster than 1 % a week -> +150; building muscle but going down -> +150,
 * going up more than 0.5 kg a week -> -100.
 */
fun trendAdjust(s: AppState, now: Long): Int {
    val goal = s.profile?.mainGoal ?: return 0
    val w = s.weights.filter { it.at in (now - 21 * DAY)..now }.sortedBy { it.at }
    if (w.size < 3 || w.last().at - w.first().at < 10 * DAY) return 0
    val perWeek = (w.last().kg - w.first().kg) / ((w.last().at - w.first().at).toDouble() / (7 * DAY))
    return when (goal) {
        Goal.LOSE_WEIGHT -> if (perWeek > -0.1) -150 else if (perWeek < -0.01 * w.last().kg) 150 else 0
        Goal.MUSCLE -> if (perWeek < 0) 150 else if (perWeek > 0.5) -100 else 0
        else -> 0
    }
}

/** [kcal] for the day: the goal plus [moved], what the day's exercise burned. */
data class Targets(val kcal: Int, val p: Int, val c: Int, val f: Int, val adjust: Int, val moved: Int = 0)

/** Daily targets, or null before the Food setup (or without a profile). The exercise of [day] is added to it; null (plans for other days): the average of the last 2 weeks. */
fun foodTargets(s: AppState, now: Long, zone: ZoneId, day: LocalDate? = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()): Targets? {
    val fp = s.food.profile ?: return null
    val pr = s.profile ?: return null
    val kg = currentKg(s)
    val age = (Instant.ofEpochMilli(now).atZone(zone).year - fp.birthYear).coerceIn(14, 100)
    // With lean mass from a smart scale: Katch-McArdle; otherwise Mifflin-St Jeor from height, age and sex.
    val rest = compNow(s, now)["lean"]?.let { katchBmr(it) } ?: bmr(kg, pr.heightCm, age, fp.sex)
    val workouts = if (day != null || !fp.move) 0.0 else kcalOf(s.workouts.filter { it.end != null && it.start in (now - 14 * DAY)..now }, metKg(s, now), now) * 0.85 / 14
    val moved = if (day == null || !fp.move) 0 else kcalOf(s.workouts.filter { it.end != null && it.counts() && Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() == day }, metKg(s, now), now)
    val tdee = rest * listOf(1.2, 1.375, 1.55)[fp.activity.coerceIn(0, 2)] + workouts
    val adjust = trendAdjust(s, now)
    val goalFactor = when (pr.mainGoal) { Goal.LOSE_WEIGHT -> 0.8; Goal.MUSCLE -> 1.1; else -> 1.0 }
    val floor = maxOf(rest, if (fp.sex == Sex.MALE) 1500.0 else 1200.0)
    val kcal = (fp.kcal ?: (((tdee * goalFactor + adjust).coerceAtLeast(floor)) / 10).roundToInt() * 10) + moved
    val pPerKg = if (pr.mainGoal == Goal.MUSCLE || fp.diet == Diet.HIGH_PROTEIN) 2.0 else 1.6
    val p = (refKg(s, now) * pPerKg).roundToInt()
    // Keto / low-carb: carbs fixed (30 / 100 g), fat is the rest. Others: fat 30 % of kcal, carbs the rest.
    val fixedCarbs = when (fp.diet) { Diet.KETO -> 30.0; Diet.LOW_CARB -> 100.0; else -> null }
    val f: Double; val c: Double
    if (fixedCarbs != null) { c = fixedCarbs; f = ((kcal - p * 4 - c * 4) / 9.0).coerceAtLeast(0.0) }
    else { f = kcal * 0.30 / 9; c = ((kcal - p * 4 - f * 9) / 4).coerceAtLeast(0.0) }
    return Targets(kcal, p, c.roundToInt(), f.roundToInt(), if (fp.kcal == null) adjust else 0, moved)
}

private const val DAY = 86_400_000L

// ---- the food list (assets/foods.json, from USDA FoodData Central SR Legacy, public domain) + your own foods ----

object FoodDb {
    @Volatile private var base: List<Food>? = null

    /** foods.json (USDA basics) + foods_pt.json (Portuguese dishes from CIQUAL and recipes, products sold in Portugal from Open Food Facts; tools/build_foods.py). */
    @Synchronized fun base(ctx: Context): List<Food> = base ?: listOf("foods.json", "foods_pt.json").flatMap { read(ctx, it) }.also { base = it }

    fun read(ctx: Context, name: String): List<Food> = runCatching {
        val a = JSONArray(ctx.assets.open(name).bufferedReader().readText())
        (0 until a.length()).map { foodFrom(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    @Volatile private var keys: List<String>? = null
    /** [foodKeys] of the built-in foods: 14,000 names, so worked out once, off the main thread when the app starts (App). */
    @Synchronized fun baseKeys(ctx: Context): List<String> = keys ?: foodKeys(base(ctx)).also { keys = it }

    fun all(ctx: Context, s: AppState): List<Food> = s.food.mine + base(ctx)
    fun byId(ctx: Context, s: AppState, id: String) = all(ctx, s).firstOrNull { it.id == id }

    @Volatile private var index: Map<String, Food>? = null
    /** A built-in food by id, quickly (the list has ~14,000). */
    fun baseById(ctx: Context, id: String): Food? = (index ?: base(ctx).associateBy { it.id }.also { index = it })[id]
}

/**
 * A logged food's name in the app's language now: an entry keeps the name it had when it was picked (in the language of
 * that moment), so look the food up again; foods not in the list (quick add, eaten out) keep their saved name.
 */
private fun entryFood(ctx: Context, e: FoodEntry) = App.store.state.value.food.mine.firstOrNull { it.id == e.food } ?: FoodDb.baseById(ctx, e.food)
fun entryUnit(ctx: Context, e: FoodEntry) = foodUnit(entryFood(ctx, e))
fun entryName(ctx: Context, e: FoodEntry): String =
    entryFood(ctx, e)?.let { foodName(ctx, it) }?.takeIf { it.isNotBlank() } ?: e.name

/** The name on the packet, when what the app shows is a translation of it: to find the product on the shelf. */
fun packName(ctx: Context, f: Food) = f.orig.takeIf { it.isNotBlank() && !"${foodName(ctx, f)} (".startsWith("$it (", ignoreCase = true) } // the brand comes after it, in brackets

fun foodName(ctx: Context, f: Food) = if (ctx.resources.configuration.locales[0].language == "pt" && f.pt.isNotBlank()) f.pt else f.en

// ---- JSON ----

fun foodFrom(o: JSONObject) = Food(o.getString("id"), o.optString("en", o.optString("pt")), o.optString("pt"), o.optString("g", "mine"),
    o.optDouble("k", 0.0), o.optDouble("p", 0.0), o.optDouble("c", 0.0), o.optDouble("f", 0.0), o.optDouble("fi", 0.0),
    if (o.has("u") && !o.isNull("u")) o.getString("u") else null, if (o.has("ug") && !o.isNull("ug")) o.getDouble("ug") else null,
    o.optString("s"), if (o.has("z")) o.getDouble("z") else null, o.optString("n"))

fun Food.json() = JSONObject().put("id", id).put("en", en).put("pt", pt).put("g", group).put("k", k).put("p", p).put("c", c).put("f", f).put("fi", fi)
    .apply { if (unit != null) put("u", unit).put("ug", unitG); if (stores.isNotEmpty()) put("s", stores); if (pack != null) put("z", pack); if (orig.isNotEmpty()) put("n", orig) }

fun FoodEntry.json(): JSONArray = JSONArray().put(food).put(name).put(g).put(k).put(p).put(c).put(f)
fun entryFrom(a: JSONArray) = FoodEntry(a.getString(0), a.getString(1), a.getDouble(2), a.getDouble(3), a.getDouble(4), a.getDouble(5), a.getDouble(6))

fun FoodState.json(): JSONObject = JSONObject()
    .put("profile", profile?.let { JSONObject().put("born", it.birthYear).put("sex", it.sex.name).put("act", it.activity).put("diet", it.diet.name).put("kcal", it.kcal ?: JSONObject.NULL).put("move", it.move) } ?: JSONObject.NULL)
    .put("mine", JSONArray(mine.map { it.json() }))
    .put("recipes", JSONArray(recipes.map { r -> JSONObject().put("id", r.id).put("name", r.name).put("items", JSONArray(r.items.map { it.json() })) }))
    .put("recent", JSONArray(recent)).put("favs", JSONArray(favs.toList()))
    .put("prefs", prefs.json()).put("plan", JSONArray(plan.map { it.json() })).put("bought", JSONArray(bought.toList())).put("have", JSONArray(have.toList()))

fun parseFoodState(o: JSONObject?): FoodState {
    if (o == null) return FoodState()
    fun arr(k: String) = o.optJSONArray(k) ?: JSONArray()
    val pr = o.optJSONObject("profile")
    return FoodState(
        profile = pr?.let { FoodProfile(it.getInt("born"), runCatching { Sex.valueOf(it.getString("sex")) }.getOrDefault(Sex.FEMALE), it.optInt("act", 0),
            runCatching { Diet.valueOf(it.optString("diet")) }.getOrDefault(Diet.BALANCED), if (it.isNull("kcal")) null else it.optInt("kcal"), it.optBoolean("move", true)) },
        mine = arr("mine").let { a -> (0 until a.length()).map { foodFrom(a.getJSONObject(it)) } },
        recipes = arr("recipes").let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { r ->
            Recipe(r.getLong("id"), r.getString("name"), r.getJSONArray("items").let { x -> (0 until x.length()).map { entryFrom(x.getJSONArray(it)) } }) } } },
        recent = arr("recent").let { a -> (0 until a.length()).map { a.getString(it) } },
        favs = arr("favs").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() },
        prefs = parsePrefs(o.optJSONObject("prefs")),
        plan = arr("plan").let { a -> (0 until a.length()).mapNotNull { runCatching { plannedFrom(a.getJSONArray(it)) }.getOrNull() } },
        bought = arr("bought").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() },
        have = arr("have").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() },
    )
}

/** Searchable text of each food (both names, accents and case removed), made once per list: typing never re-normalises thousands of names. */
fun foodKeys(all: List<Food>) = all.map { f -> listOf(norm(f.en), norm(f.pt), norm(f.orig)).filter { it.isNotEmpty() }.distinct().let { n -> (n + n.map(::singular)).joinToString("\n") } }

/** Portuguese and English plurals to the singular, word by word, so "rissóis" finds "Rissol" and "pastéis" "Pastel". */
fun singular(text: String) = text.split(' ').joinToString(" ") { w ->
    when {
        w.length <= 3 -> w
        w.endsWith("ois") -> w.dropLast(3) + "ol"
        w.endsWith("eis") -> w.dropLast(3) + "el"
        w.endsWith("ais") -> w.dropLast(3) + "al"
        w.endsWith("oes") || w.endsWith("aes") -> w.dropLast(3) + "ao"
        w.endsWith("ns") -> w.dropLast(2) + "m"
        w.endsWith("res") || w.endsWith("zes") -> w.dropLast(2)
        w.endsWith("s") && !w.endsWith("ss") -> w.dropLast(1)
        else -> w
    }
}

/**
 * Foods with every word of [q] in a name, best first: a name starting with it, then a word starting with it, then anywhere;
 * dishes and basics before branded products ("o…" ids), then the shorter name ("Rissol de camarão" before a long product name).
 */
fun foodSearch(q: String, all: List<Food>, keys: List<String>): List<Food> {
    val words = singular(norm(q.trim())).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val first = words.first()
    val wordStart = Regex("\\b" + Regex.escape(first))
    // Rank worked out once per match (not per comparison while sorting).
    return all.indices.filter { i -> words.all { it in keys[i] } }.map { i ->
        val n = keys[i].split('\n')
        val where = if (n.any { it.startsWith(first) }) 0 else if (n.any { wordStart.containsMatchIn(it) }) 1 else 2
        Triple(i, where * 2 + if (all[i].id.startsWith("o")) 1 else 0, keys[i].length)
    }.sortedWith(compareBy({ it.second }, { it.third })).map { all[it.first] }
}
