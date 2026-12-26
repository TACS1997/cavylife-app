package com.cavylife

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.roundToInt

// Food plan (1.40): a week of meals from the built-in meals (assets/meals.json, tools/meals.py) and your recipes,
// fitted to your diet, allergies, dislikes, time, skill, budget and cuisines, sized to your daily target; plus a shopping list.

/** A built-in meal. [slot]: b breakfast, m main (lunch or dinner), s snack. [skill] 0 easy, 1 some. [cost] 0 cheap, 1 normal, 2 pricier. [steps]: (en, pt). */
data class BuiltMeal(val id: String, val en: String, val pt: String, val slot: Char, val min: Int, val skill: Int, val cost: Int, val cuisine: String,
                     val items: List<Pair<String, Double>>, val steps: List<Pair<String, String>> = emptyList())

/** What to plan around. [slots]: the meals you want ([MEAL_SLOTS]); null = the ones in your eating window. [avoid]: allergen keys ([ALLERGENS]). [budget] 0 cheap only, 1 up to normal, 2 any. [cuisines] empty = all. */
data class FoodPrefs(val dislikes: Set<String> = emptySet(), val avoid: Set<String> = emptySet(), val maxMin: Int = 60, val easyOnly: Boolean = false,
                     val slots: Set<Char>? = null, val budget: Int = 2, val cuisines: Set<String> = emptySet())

/** One meal in the plan: [meal] "b:<built-in id>" or "r:<recipe id>", [x] portion (1 = as written). */
data class Planned(val day: String, val slot: Char, val meal: String, val x: Double = 1.0, val out: Boolean = false, val logged: Boolean = false)

val ALLERGENS = listOf("gluten", "milk", "egg", "fish", "shellfish", "nuts", "peanut", "soy")
val CUISINES = listOf("pt", "med", "asian", "mex", "intl")

private val GLUTEN = setOf("u169737", "u168910", "u174924", "u172688", "u172793", "u174910", "u173904", "u169700", "u175037", "u174648", "u171646",
    "u174899", "u172746", "u174987", "u172715", "u174950", "u172704", "u172758", "u172783", "u170317", "u170693", "u173321")
private val SHELL = setOf("u175180", "u174249", "u174223")
private val SEEDS = setOf("u170554", "u169414", "u170562")
private val PEANUT = setOf("u173806", "u172470")
private val SOY = setOf("u172475", "u172446", "u168411")

/** Allergens in a food (by id, or its group for whole groups). */
fun allergensOf(id: String, group: String?): Set<String> = buildSet {
    if (id in GLUTEN) add("gluten")
    if (group == "dairy" || id == "u173180" || id == "u167587") add("milk")
    if (group == "egg" || id == "u171009") add("egg")
    if (group == "fish") add(if (id in SHELL) "shellfish" else "fish")
    if (group == "nuts" && id !in SEEDS) add("nuts")
    if (id in PEANUT) add("peanut")
    if (id in SOY) add("soy")
}

/** The meals of a day, in order: breakfast, morning snack, lunch, afternoon snack, dinner, evening snack ('s' = a snack in older plans). */
val MEAL_SLOTS = listOf('b', 'x', 'l', 'a', 'd', 'e')
/** When each meal usually happens (minutes after midnight). */
private val SLOT_TIMES = mapOf('b' to 390..600, 'x' to 570..690, 'l' to 720..870, 'a' to 930..1050, 'd' to 1080..1290, 'e' to 1260..1380)

/**
 * The meals that fall in your eating window: the fast starts at [fastStartMin] and lasts [goalMin], so you eat from its end until
 * 30 minutes before the next one. A meal fits when at least 30 minutes of its usual time is in the window; none = just dinner.
 */
fun fastingSlots(fastStartMin: Int, goalMin: Int): List<Char> {
    val len = 1440 - goalMin - 30
    if (len < 30) return listOf('d')
    val from = (fastStartMin + goalMin) % 1440
    fun overlap(r: IntRange) = listOf(-1440, 0, 1440).maxOf { sh -> (minOf(r.last, from + len + sh) - maxOf(r.first, from + sh)).coerceAtLeast(0) }
    return MEAL_SLOTS.filter { overlap(SLOT_TIMES.getValue(it)) >= 30 }.ifEmpty { listOf('d') }
}

/** The meals to plan: your choice, else the ones in your eating window ([auto]). */
fun planSlots(p: FoodPrefs, auto: List<Char>): List<Char> = (p.slots?.toList() ?: auto).sortedBy { MEAL_SLOTS.indexOf(it) }.ifEmpty { listOf('d') }

private fun share(c: Char) = when (c) { 'b' -> 0.25; 'l' -> 0.35; 'd' -> 0.30; else -> 0.10 }

/** A plan option, built-in or recipe, with its foods at portion 1. */
data class PlanOption(val key: String, val name: String, val slot: Char?, val items: List<FoodEntry>, val min: Int, val skill: Int, val cost: Int, val cuisine: String?,
                      val steps: List<String> = emptyList(), val swaps: List<Pair<String, String?>> = emptyList(), val alt: String = "") {
    val k get() = items.sumOf { it.k }
}

/** What to use instead of a food you don't like or can't eat ([swaps]: in order of preference), and the small extras that can just be left out. */
class Swaps(val swaps: Map<String, List<String>>, val drop: Set<String>, val words: Map<String, Pair<List<String>, List<String>>> = emptyMap())

// ---- meal text after a swap or a left-out food ----

// Compiling these patterns is slow and the same few hundred come back for every meal: compile each once.
private val rxCache = java.util.concurrent.ConcurrentHashMap<String, Regex>()
private fun rx(pattern: String) = rxCache.getOrPut(pattern) { Regex(pattern) }
private fun has(text: String, word: String) = text.contains(word, ignoreCase = true)

private fun w(word: String) = "(?<![\\p{L}])" + Regex.escape(word) + "(?![\\p{L}])"
// "salt and pepper" / "black pepper" are the spice, not the vegetable.
private const val NOT_SPICE = "(?<!salt and )(?<!salt, )(?<!black )"

/** Whether [text] still mentions any of [words]. */
fun mentions(text: String, words: List<String>) = words.any { has(text, it) && rx("(?i)$NOT_SPICE" + w(it)).containsMatchIn(text) }

/** [text] with [words] changed to [to] (a capital stays a capital). */
fun swapWords(text: String, words: List<String>, to: String): String =
    words.sortedByDescending { it.length }.fold(text) { t, word ->
        if (!has(t, word)) t else rx("(?i)$NOT_SPICE" + w(word)).replace(t) { m -> if (m.value[0].isUpperCase()) to.replaceFirstChar { it.uppercase() } else to }
    }

/** [text] without [words] where they hang on a list ("apple and almonds" → "apple", "the onion, garlic" → "garlic"). */
fun dropWords(text: String, words: List<String>, pt: Boolean): String {
    val joins = if (pt) "(\\s*,\\s*|\\s+(?:e|com)\\s+)" else "(\\s*,\\s*|\\s+(?:and|with|or|plus)\\s+)"
    val art = if (pt) "(?:(?:o|a|os|as|um|uma|uns|umas)\\s+)?" else "(?:(?:the|an|a|some|a few)\\s+)?"
    val adj = if (pt) "" else "(?:(?:chopped|sliced|crushed|grated|diced|toasted|ground)\\s+)?"
    val after = if (pt) "(?:\\s+(?:picad[ao]s?|às rodelas|aos cubos))?" else ""
    var t = text
    for (word in words.sortedByDescending { it.length }) {
        if (!has(t, word)) continue
        t = rx("(?i)$joins$art$adj$NOT_SPICE" + w(word) + after).replace(t, "")
        t = rx("(?i)(?<![\\p{L}])$adj" + Regex.escape(word) + "(?![\\p{L}])" + after + (if (pt) "(\\s*,\\s*|\\s+e\\s+)" else "(\\s*,\\s*|\\s+and\\s+)")).replace(t, "")
    }
    return t.trim().replaceFirstChar { it.uppercase() }
}

/**
 * A built-in meal as you'd make it: each food you don't like or can't eat ([p]) becomes the first good swap (same grams),
 * or is left out when it's a small extra; if one can't be either, it stays (and [suits] leaves the meal out).
 */
fun optionOf(m: BuiltMeal, foods: Map<String, Food>, pt: Boolean, p: FoodPrefs = FoodPrefs(), sw: Swaps? = null): PlanOption? {
    fun bad(id: String) = id in p.dislikes || allergensOf(id, foods[id]?.group).any { it in p.avoid }
    fun name(f: Food) = if (pt && f.pt.isNotBlank()) f.pt else f.en
    val ids = m.items.map { it.first }.toMutableSet()
    val swaps = mutableListOf<Pair<String, String?>>()
    var title = if (pt) m.pt else m.en
    var steps = m.steps.map { if (pt) it.second else it.first }
    fun words(id: String) = sw?.words?.get(id)?.let { if (pt) it.second else it.first }.orEmpty()
    val items = m.items.mapNotNull { (id, g) ->
        val f = foods[id] ?: return null
        if (sw == null || !bad(id)) return@mapNotNull entryOf(f, g, name(f))
        val alt = sw.swaps[id].orEmpty().firstOrNull { it !in ids && !bad(it) && foods[it] != null }?.let { foods[it] }
        val mine = words(id)
        // Left out: only a small extra that isn't what the meal is called after.
        val canDrop = id in sw.drop && dropWords(title, mine, pt).let { !mentions(it, mine) }
        when {
            alt != null -> {
                ids += alt.id; swaps += name(f) to name(alt)
                words(alt.id).firstOrNull()?.let { to -> title = swapWords(title, mine, to); steps = steps.map { swapWords(it, mine, to) } }
                entryOf(alt, g, name(alt))
            }
            canDrop -> {
                swaps += name(f) to null
                title = dropWords(title, mine, pt)
                // A step that still talks about it after the lists are cut was only about it: gone.
                steps = steps.map { dropWords(it, mine, pt) }.filter { it.length > 3 && !mentions(it, mine) }
                null
            }
            else -> entryOf(f, g, name(f))
        }
    }
    // Foods you don't like that the steps only mention in passing ("boil it with an onion"): out of the lists too.
    if (sw != null) {
        val kept = items.flatMap { words(it.food) }.toSet()
        for (id in p.dislikes) words(id).filter { it !in kept }.takeIf { it.isNotEmpty() }?.let { ws -> steps = steps.map { dropWords(it, ws, pt) } }
    }
    return PlanOption("b:${m.id}", title, m.slot, items, m.min, m.skill, m.cost, m.cuisine, steps, swaps, if (pt) m.en else m.pt)
}
fun optionOf(r: Recipe) = PlanOption("r:${r.id}", r.name, null, r.items, 0, 0, 0, null)

/** Whether [o] suits the diet, allergies and dislikes (always), and the limits kept at [level]: 3 all, 2 no cuisine, 1 no budget either, 0 none. */
fun suits(o: PlanOption, diet: Diet, p: FoodPrefs, foods: Map<String, Food>, level: Int = 3): Boolean {
    val groups = o.items.map { foods[it.food]?.group }
    val c = o.items.sumOf { it.c }
    val dietOk = when (diet) {
        Diet.VEGETARIAN -> groups.none { it == "meat" || it == "fish" }
        Diet.VEGAN -> groups.none { it == "meat" || it == "fish" || it == "dairy" || it == "egg" } && o.items.none { it.food == "u169640" }
        Diet.KETO -> c <= 15
        Diet.LOW_CARB -> c <= 40
        else -> true
    }
    if (!dietOk || o.items.any { it.food in p.dislikes || allergensOf(it.food, foods[it.food]?.group).any { a -> a in p.avoid } }) return false
    if (o.key.startsWith("r:")) return true // your recipe: you know how long it takes
    return (level < 1 || (o.min <= p.maxMin && (!p.easyOnly || o.skill == 0))) && (level < 2 || o.cost <= p.budget) &&
        (level < 3 || p.cuisines.isEmpty() || o.cuisine in p.cuisines)
}

/**
 * Options for a slot: built-in meals of that slot (mains for lunch and dinner) + recipes whose size fits it. When the limits leave
 * too few for a varied week (7 mains, 4 others), cuisine, then budget, then time/skill are let go, in that order; diet, allergies
 * and dislikes never are. High protein: only the more protein-rich half.
 */
fun optionsFor(slot: Char, all: List<PlanOption>, diet: Diet, p: FoodPrefs, foods: Map<String, Food>, slotKcal: Double?): List<PlanOption> {
    fun fits(o: PlanOption) = o.slot == slot || (o.slot == 'm' && (slot == 'l' || slot == 'd')) || (o.slot == 's' && slot in "xae") ||
        (o.slot == null && (slotKcal == null || o.k in slotKcal * 0.5..slotKcal * 2.0))
    val mine = all.filter { fits(it) }
    val want = if (slot == 'l' || slot == 'd') 7 else 4 // snacks: up to 3 a day share the same pool
    var got = emptyList<PlanOption>()
    for (level in 3 downTo 0) { got = mine.filter { suits(it, diet, p, foods, level) }; if (got.size >= want) break }
    if (diet == Diet.HIGH_PROTEIN && got.size >= 2 * want)
        got = got.sortedByDescending { o -> o.items.sumOf { e -> e.p } / o.k.coerceAtLeast(1.0) }.take(maxOf(want, got.size / 2))
    return got
}

/** Portion that brings [o] near [slotKcal]: 0.6–1.6, in tenths. */
fun portion(o: PlanOption, slotKcal: Double?): Double =
    if (slotKcal == null || o.k <= 0) 1.0 else ((slotKcal / o.k).coerceIn(0.6, 1.6) * 10).roundToInt() / 10.0

/** A 7-day plan from [start]: each slot gets an option used least so far and not in the last 2 days, picked at random ([seed]) among those. */
fun makePlan(start: LocalDate, all: List<PlanOption>, diet: Diet, p: FoodPrefs, foods: Map<String, Food>, kcal: Int?, seed: Long = 0,
             auto: List<Char> = listOf('b', 'l', 'd')): List<Planned> {
    val rnd = java.util.Random(seed)
    val slots = planSlots(p, auto)
    val total = slots.sumOf { share(it) }
    val used = mutableMapOf<String, Int>()
    val out = mutableListOf<Planned>()
    for (d in 0 until 7) {
        val day = start.plusDays(d.toLong())
        val recent = out.filter { it.day >= day.minusDays(2).toString() }.map { it.meal }.toSet()
        val today = mutableSetOf<String>()
        for (slot in slots) {
            val target = kcal?.let { it * share(slot) / total }
            val opts = optionsFor(slot, all, diet, p, foods, target)
            val free = opts.filter { it.key !in today }
            val best = free.minOfOrNull { (used[it.key] ?: 0) * 2 + if (it.key in recent) 1 else 0 } ?: continue
            val pick = free.filter { (used[it.key] ?: 0) * 2 + (if (it.key in recent) 1 else 0) == best }.let { it[rnd.nextInt(it.size)] }
            used[pick.key] = (used[pick.key] ?: 0) + 1; today += pick.key
            out += Planned(day.toString(), slot, pick.key, portion(pick, target))
        }
    }
    return out
}

/** Another option for planned meal [i]: the least used one that isn't it. */
fun changePlanned(plan: List<Planned>, i: Int, all: List<PlanOption>, diet: Diet, p: FoodPrefs, foods: Map<String, Food>, kcal: Int?, seed: Long = 0,
                  auto: List<Char> = listOf('b', 'l', 'd')): List<Planned> {
    val pm = plan.getOrNull(i) ?: return plan
    val slots = planSlots(p, auto).let { if (pm.slot in it) it else it + pm.slot }
    val target = kcal?.let { it * share(pm.slot) / slots.sumOf { s -> share(s) } }
    val used = plan.groupingBy { it.meal }.eachCount()
    val sameDay = plan.filter { it.day == pm.day }.map { it.meal }.toSet()
    val free = optionsFor(pm.slot, all, diet, p, foods, target).filter { it.key != pm.meal && it.key !in sameDay }.ifEmpty { return plan }
    val least = free.minOf { used[it.key] ?: 0 }
    val pick = free.filter { (used[it.key] ?: 0) == least }.let { it[java.util.Random(seed).nextInt(it.size)] }
    return plan.mapIndexed { j, q -> if (j == i) q.copy(meal = pick.key, x = portion(pick, target), out = false, logged = false) else q }
}

/** How many options fit [p] with no limit let go, per kind: breakfasts, mains, snacks. */
fun fitCounts(all: List<PlanOption>, diet: Diet, p: FoodPrefs, foods: Map<String, Food>): Triple<Int, Int, Int> {
    val ok = all.filter { it.key.startsWith("b:") && suits(it, diet, p, foods) }
    return Triple(ok.count { it.slot == 'b' }, ok.count { it.slot == 'm' }, ok.count { it.slot == 's' })
}

/** What to buy for the plan from [today] on (not eaten out, not logged yet): grams per food id. */
fun shopping(plan: List<Planned>, today: LocalDate, options: Map<String, PlanOption>): Map<String, Double> {
    val need = mutableMapOf<String, Double>()
    for (pm in plan) {
        if (pm.out || pm.logged || LocalDate.parse(pm.day) < today) continue
        for (e in options[pm.meal]?.items.orEmpty()) if (e.food != "quick" && e.g > 0) need[e.food] = (need[e.food] ?: 0.0) + e.g * pm.x
    }
    return need
}

object MealDb {
    @Volatile private var base: List<BuiltMeal>? = null
    fun all(ctx: Context): List<BuiltMeal> = base ?: runCatching {
        val a = JSONArray(ctx.assets.open("meals.json").bufferedReader().readText())
        (0 until a.length()).map { i -> a.getJSONObject(i).let { o ->
            BuiltMeal(o.getString("id"), o.getString("en"), o.getString("pt"), o.getString("slot")[0], o.getInt("min"), o.getInt("skill"), o.getInt("cost"),
                o.getString("cuisine"), o.getJSONArray("items").let { x -> (0 until x.length()).map { x.getJSONArray(it).let { y -> y.getString(0) to y.getDouble(1) } } },
                o.optJSONArray("steps")?.let { x -> (0 until x.length()).map { x.getJSONArray(it).let { y -> y.getString(0) to y.getString(1) } } }.orEmpty())
        } }
    }.getOrDefault(emptyList()).also { base = it }

    /** Every option: built-in meals in the app's language, then your recipes. */
    @Volatile private var sw: Swaps? = null
    fun swaps(ctx: Context): Swaps = sw ?: runCatching {
        val o = JSONObject(ctx.assets.open("swaps.json").bufferedReader().readText())
        val m = o.getJSONObject("swaps")
        Swaps(m.keys().asSequence().associateWith { k -> m.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } } },
            o.getJSONArray("drop").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() },
            o.optJSONObject("words")?.let { ws -> ws.keys().asSequence().associateWith { k -> ws.getJSONArray(k).let { a ->
                fun list(i: Int) = a.getJSONArray(i).let { x -> (0 until x.length()).map { x.getString(it) } }
                list(0) to list(1) } } }.orEmpty())
    }.getOrDefault(Swaps(emptyMap(), emptySet())).also { sw = it }

    /** Every option for [p] (default: your saved preferences): built-in meals with your swaps, in the app's language, then your recipes. */
    fun options(ctx: Context, s: AppState, p: FoodPrefs = s.food.prefs): List<PlanOption> {
        val foods = FoodDb.all(ctx, s).associateBy { it.id }
        val pt = ctx.resources.configuration.locales[0].language == "pt"
        val sw = swaps(ctx)
        return all(ctx).mapNotNull { optionOf(it, foods, pt, p, sw) } + s.food.recipes.map { optionOf(it) }
    }
}

// ---- JSON ----

fun FoodPrefs.json(): JSONObject = JSONObject().put("dis", JSONArray(dislikes.toList())).put("avoid", JSONArray(avoid.toList())).put("min", maxMin)
    .put("easy", easyOnly).put("slots", slots?.joinToString("") ?: JSONObject.NULL).put("budget", budget).put("cui", JSONArray(cuisines.toList()))

fun parsePrefs(o: JSONObject?): FoodPrefs {
    if (o == null) return FoodPrefs()
    fun set(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty()
    val slots = if (o.isNull("slots")) null else o.optString("slots").toSet().filter { it in MEAL_SLOTS }.toSet()
    return FoodPrefs(set("dis"), set("avoid"), o.optInt("min", 60), o.optBoolean("easy"), slots, o.optInt("budget", 2), set("cui"))
}

fun Planned.json(): JSONArray = JSONArray().put(day).put(slot.toString()).put(meal).put(x).put(out).put(logged)
fun plannedFrom(a: JSONArray) = Planned(a.getString(0), a.getString(1)[0], a.getString(2), a.getDouble(3), a.optBoolean(4), a.optBoolean(5))
