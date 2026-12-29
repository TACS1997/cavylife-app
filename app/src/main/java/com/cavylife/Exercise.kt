package com.cavylife

import org.json.JSONArray
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.random.Random

/** One free-exercise-db exercise. Missing equipment counts as body only. */
/** [needs] overrides the gear rules (built-in machines, own exercises); [timedOwn] = an own exercise done in seconds. */
data class Ex(
    val id: String, val name: String, val force: String?, val level: String, val mechanic: String?, val equipment: String,
    val primary: List<String>, val secondary: List<String>, val instructions: List<String>, val category: String, val images: List<String>,
    val needs: List<Set<String>>? = null, val timedOwn: Boolean = false,
)

fun parseExercises(json: String): List<Ex> {
    val a = JSONArray(json)
    fun list(o: org.json.JSONObject, k: String) = o.optJSONArray(k)?.let { l -> (0 until l.length()).map { l.getString(it) } } ?: emptyList()
    fun str(o: org.json.JSONObject, k: String) = if (o.isNull(k)) null else o.optString(k).ifEmpty { null }
    return (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        Ex(o.getString("id"), o.getString("name"), str(o, "force"), o.optString("level", "beginner"), str(o, "mechanic"),
            str(o, "equipment") ?: "body only", list(o, "primaryMuscles"), list(o, "secondaryMuscles"), list(o, "instructions"),
            o.optString("category", "strength"), list(o, "images"))
    }
}

val MUSCLES = listOf("chest", "shoulders", "biceps", "triceps", "forearms", "abdominals", "lats", "middle back", "lower back",
    "traps", "neck", "quadriceps", "hamstrings", "glutes", "calves", "adductors", "abductors")
private val BIG = setOf("quadriceps", "hamstrings", "glutes", "chest", "lats", "middle back", "lower back")
fun recoveryHours(muscle: String) = if (muscle in BIG) 48 else 36

// ---------------- Cavy moves ----------------

enum class Move { SQUAT, PUSH, PULL, HINGE, LUNGE, CORE, JUMP, STRETCH, CARRY, WHEEL, BIKE, SWIM, MACHINE, CABLE, OVERHEAD }

/** The cavy drawing for an exercise with no photo: shows its equipment (machine stack, cable tower, kettlebell overhead). */
fun drawMoveFor(e: Ex): Move {
    val n = e.name.lowercase()
    return when {
        e.equipment == "kettlebells" && ("halo" in n || "overhead" in n) -> Move.OVERHEAD
        e.equipment == "machine" && e.category != "cardio" -> Move.MACHINE
        e.equipment == "cable" -> Move.CABLE
        else -> moveFor(e)
    }
}

fun moveFor(e: Ex): Move {
    val p = e.primary
    val n = e.name.lowercase()
    return when {
        e.category == "stretching" -> Move.STRETCH
        e.category == "cardio" && listOf("walk", "run", "jog").any { it in n } -> Move.WHEEL
        e.category == "cardio" || e.category == "plyometrics" -> Move.JUMP
        e.category == "strongman" -> Move.CARRY
        "abdominals" in p -> Move.CORE
        ("quadriceps" in p || "glutes" in p || "adductors" in p || "abductors" in p) ->
            if (listOf("lunge", "split", "step").any { it in n }) Move.LUNGE else Move.SQUAT
        "hamstrings" in p || "lower back" in p -> Move.HINGE
        "calves" in p -> Move.SQUAT
        e.force == "pull" -> Move.PULL
        e.force == "push" -> Move.PUSH
        else -> Move.CARRY
    }
}

fun moveFor(a: Activity) = when (a) {
    Activity.WALK, Activity.RUN -> Move.WHEEL
    Activity.BIKE -> Move.BIKE
    Activity.SWIM -> Move.SWIM
    Activity.WEIGHTS -> Move.PUSH
    Activity.YOGA -> Move.STRETCH
    Activity.HIIT -> Move.JUMP
    Activity.OTHER -> Move.CARRY
    Activity.STAIRS -> Move.LUNGE
}

// ---------------- Calories (estimates) ----------------

/** MET values (Compendium of Physical Activities, rounded). Intensity 0/1/2 scales them a little. */
fun met(a: Activity, intensity: Int): Double {
    val base = when (a) {
        Activity.WALK -> 3.5; Activity.RUN -> 9.8; Activity.BIKE -> 7.5; Activity.SWIM -> 7.0
        Activity.WEIGHTS -> 5.0; Activity.YOGA -> 2.5; Activity.HIIT -> 8.0; Activity.OTHER -> 5.0
        Activity.STAIRS -> 8.0 // Compendium: stair climbing
    }
    return base * when (intensity) { 0 -> 0.75; 2 -> 1.3; else -> 1.0 }
}

/** Walks under 10 minutes are not a workout: hidden from the log, no kcal, coins or badges (steps still count). */
fun Workout.counts() = !(activity == Activity.WALK && end != null && end - start < 10 * 60_000L)

/** A joined entry counts the time of the entries in it (once where they overlap), not the hours between them. */
fun durationMin(w: Workout, now: Long): Int =
    ((if (w.parts.isEmpty()) (w.end ?: now) - w.start else overlaps(w.parts, now).sumOf { (len, _) -> len }) / 60_000L).toInt().coerceAtLeast(0)

/** The stretches of time [ws] cover: how long each is, and which of them run in it. */
private fun overlaps(ws: List<Workout>, now: Long): List<Pair<Long, List<Workout>>> =
    ws.flatMap { listOf(it.start, it.end ?: now) }.distinct().sorted().zipWithNext { a, b -> (b - a) to ws.filter { it.start <= a && (it.end ?: now) >= b } }.filter { it.second.isNotEmpty() }

/** kcal of several entries. The same time logged twice (the gym here and a run on the watch) counts once, at the higher of the two. */
fun kcalOf(ws: List<Workout>, kg: Double, now: Long): Int {
    val flat = ws.flatMap { it.parts.ifEmpty { listOf(it) } }
    val each = flat.associateWith { kcal(it, kg, now).toDouble() }
    val (none, long) = flat.partition { (it.end ?: now) <= it.start }
    return Math.round(none.sumOf { each.getValue(it) } + overlaps(long, now).sumOf { (len, on) -> on.maxOf { each.getValue(it) / ((it.end ?: now) - it.start) } * len }).toInt()
}
fun kcal(w: Workout, kg: Double, now: Long): Int =
    if (w.parts.isNotEmpty()) kcalOf(w.parts, kg, now)
    else if (w.activity == Activity.STAIRS) Math.round(met(w.activity, 1) * kg * w.flights * STAIR_SEC / 3600.0).toInt() // about 15 s a flight
    else (met(w.activity, w.intensity) * kg * durationMin(w, now) / 60.0).toInt()
/** About 0.04 kcal per step for 80 kg. */
fun stepsKcal(steps: Int, kg: Double) = (steps * kg * 0.0005).toInt()

// ---------------- Generator ----------------

enum class Focus { AUTO, FULL, UPPER, LOWER, PUSH, PULL, LEGS, CUSTOM, FULL_LEGS, FULL_BACK, FULL_CHEST }

/** Focuses the user picks directly (the FULL_* emphasis days only come from a week split). */
val PICKABLE_FOCUS = Focus.entries.filter { it <= Focus.CUSTOM }

/** How the week is split. PPL starts with legs, then back, then chest + arms. */
enum class SplitKind(val days: List<Focus>) {
    PPL(listOf(Focus.LEGS, Focus.PULL, Focus.PUSH)), FULL(listOf(Focus.FULL)), UPPER_LOWER(listOf(Focus.UPPER, Focus.LOWER)),
    EMPHASIS(listOf(Focus.FULL_LEGS, Focus.FULL_BACK, Focus.FULL_CHEST)),
}

fun defaultSplit(days: Int?) = when { days == null || days <= 1 -> SplitKind.FULL; days == 2 || days == 4 -> SplitKind.UPPER_LOWER; else -> SplitKind.PPL }

val FOCUS_MUSCLES = mapOf(
    Focus.FULL to listOf("chest", "lats", "quadriceps", "hamstrings", "shoulders", "abdominals", "glutes", "middle back"),
    Focus.UPPER to listOf("chest", "lats", "shoulders", "middle back", "biceps", "triceps"),
    Focus.LOWER to listOf("quadriceps", "hamstrings", "glutes", "calves", "abdominals"),
    Focus.PUSH to listOf("chest", "shoulders", "triceps"),
    Focus.PULL to listOf("lats", "middle back", "biceps", "traps"),
    Focus.LEGS to listOf("quadriceps", "hamstrings", "glutes", "calves"),
    // Full body leading with one area: it is listed twice so it gets more exercises.
    Focus.FULL_LEGS to listOf("quadriceps", "hamstrings", "glutes", "quadriceps", "chest", "lats", "shoulders", "abdominals"),
    Focus.FULL_BACK to listOf("lats", "middle back", "lats", "biceps", "quadriceps", "chest", "hamstrings", "abdominals"),
    Focus.FULL_CHEST to listOf("chest", "shoulders", "chest", "triceps", "biceps", "lats", "glutes", "abdominals"),
)

/** How an exercise is programmed: big lifts heavy, isolation lighter, holds in seconds. */
enum class Kind { BIG, MULTI, ISO, CORE, TIMED }

private val BIG_LIFTS = listOf("squat", "deadlift", "bench press", "military press", "shoulder press", "overhead press",
    "bent over barbell row", "pullups", "pull-up", "chin-up", "hip thrust", "leg press", "dips")

fun kindOf(e: Ex): Kind {
    val n = e.name.lowercase()
    return when {
        e.timedOwn || e.force == "static" || e.category == "stretching" || e.category == "cardio" -> Kind.TIMED
        "abdominals" in e.primary -> Kind.CORE
        e.mechanic == "compound" && BIG_LIFTS.any { it in n } && "lunge" !in n -> Kind.BIG
        e.mechanic == "compound" -> Kind.MULTI
        else -> Kind.ISO
    }
}

enum class Feel { TIRED, NORMAL, GREAT }

data class Scheme(val sets: Int, val lo: Int, val hi: Int, val rest: Int, val timed: Boolean = false)

/**
 * Sets, reps (seconds when timed) and rest by kind of exercise (ACSM / Schoenfeld ranges), shifted by goal,
 * experience and today's energy.
 */
fun scheme(e: Ex, goal: Goal, exp: Experience, feel: Feel = Feel.NORMAL): Scheme {
    if (e.category == "cardio") return Scheme(1, 1200, 1200, 0, timed = true) // a walk or run is one 20 min block, not 3 x 30 s
    val k = kindOf(e)
    val base = when (k) {
        Kind.BIG -> Scheme(3, 6, 10, 150)
        Kind.MULTI -> Scheme(3, 8, 12, 90)
        Kind.ISO -> Scheme(3, 10, 15, 60)
        Kind.CORE -> Scheme(3, 12, 20, 45)
        Kind.TIMED -> Scheme(3, 30, 60, 45, timed = true)
    }
    var sets = base.sets + if (goal == Goal.MUSCLE && (k == Kind.BIG || k == Kind.MULTI)) 1 else 0
    if (exp == Experience.NEW) sets = minOf(sets, 3)
    sets += when (feel) { Feel.TIRED -> -1; Feel.GREAT -> 1; Feel.NORMAL -> 0 }
    val f = when (goal) { Goal.LOSE_WEIGHT, Goal.HEALTH -> 0.75; Goal.DISCIPLINE -> 0.85; Goal.MUSCLE -> 1.0 }
    return base.copy(sets = sets.coerceIn(2, 5), rest = (base.rest * f).toInt().coerceAtLeast(30))
}

private fun levelOk(level: String, exp: Experience) = when (exp) {
    Experience.NEW -> level == "beginner"
    Experience.SOME -> level != "expert"
    Experience.EXPERIENCED -> true
}

/** Exercises for a place's gear: not hidden, no stretches or cardio (those are warm-up / cool-down). */
fun usable(db: List<Ex>, gear: Set<String>, hidden: Set<String> = emptySet()) =
    db.filter { it.id !in hidden && it.category != "stretching" && it.category != "cardio" && gearOk(it, gear) }

enum class Avoid { KNEES, LOWER_BACK, SHOULDERS, WRISTS, NECK }

/** Exercises that load a sore area. */
fun loads(e: Ex, a: Avoid): Boolean {
    val n = e.name.lowercase()
    val m = moveFor(e)
    return when (a) {
        Avoid.KNEES -> m == Move.SQUAT || m == Move.LUNGE || m == Move.JUMP || "quadriceps" in e.primary
        Avoid.LOWER_BACK -> m == Move.HINGE || "lower back" in e.primary + e.secondary ||
            e.category in setOf("olympic weightlifting", "strongman", "powerlifting")
        Avoid.SHOULDERS -> "shoulders" in e.primary || listOf("overhead", "military", "behind the neck", "dip").any { it in n }
        Avoid.WRISTS -> "forearms" in e.primary || listOf("push-up", "pushup", "wrist", "front squat", "clean").any { it in n }
        Avoid.NECK -> "neck" in e.primary || "traps" in e.primary
    }
}

data class Rec(val ready: Float, val hoursLeft: Int)

private fun working(st: Step) = st.kind == "main"

private val LEGS = listOf("quadriceps", "hamstrings", "glutes", "calves")

private fun moveMuscles(m: Move?): List<String> = when (m) {
    Move.SQUAT, Move.LUNGE, Move.JUMP, Move.WHEEL, Move.BIKE -> LEGS
    Move.PUSH -> listOf("chest", "shoulders", "triceps"); Move.PULL -> listOf("lats", "middle back", "biceps")
    Move.HINGE -> listOf("hamstrings", "glutes", "lower back"); Move.CORE -> listOf("abdominals")
    Move.CARRY -> listOf("traps", "forearms", "abdominals"); Move.SWIM -> listOf("lats", "shoulders", "chest", "triceps")
    else -> emptyList()
}

/**
 * Muscles a session without logged exercises (a run, a ride, a class, an import) tires, and how much: 1 is like a hard
 * lifting session for them. Scaled by how long (45 min = 1) and how hard it was.
 */
fun activityLoad(w: Workout): Map<String, Double> {
    if (w.steps.isNotEmpty() || w.end == null) return emptyMap()
    // Stairs: a light leg load that grows with the flights (20 flights = 0.3 of a hard session).
    if (w.activity == Activity.STAIRS) return listOf("quadriceps", "glutes", "calves").associateWith { (0.3 * w.flights / 20).coerceIn(0.05, 0.5) }
    val (muscles, share) = when (w.activity) {
        Activity.WALK -> LEGS to 0.1
        Activity.RUN -> LEGS to 0.8
        Activity.BIKE -> listOf("quadriceps", "glutes", "calves") to 0.6
        Activity.SWIM -> moveMuscles(Move.SWIM) to 0.6
        Activity.HIIT -> (LEGS + listOf("abdominals", "shoulders", "chest")) to 0.7
        Activity.YOGA, Activity.STAIRS -> emptyList<String>() to 0.0
        Activity.WEIGHTS, Activity.OTHER -> moveMuscles(w.move?.let { runCatching { Move.valueOf(it) }.getOrNull() }) to 0.6
    }
    val minutes = (w.end - w.start) / 60_000.0
    val f = share * (minutes / 45).coerceIn(0.3, 1.5) * (0.7 + 0.3 * w.intensity.coerceIn(0, 2))
    return muscles.associateWith { f }
}

/** Readiness per muscle: hours since last trained ÷ hours it needs (secondary muscles need half). Runs, rides and other free sessions count too. */
fun recovery(workouts: List<Workout>, db: Map<String, Ex>, now: Long): Map<String, Rec> {
    val r = MUSCLES.associateWith { Rec(1f, 0) }.toMutableMap()
    for (w in workouts.flatMap { listOf(it) + it.parts }) {
        val end = w.end ?: continue
        val hours = (now - end) / 3_600_000.0
        for ((m, load) in activityLoad(w)) {
            val need = recoveryHours(m) * load.coerceAtMost(1.0)
            if (need <= 0) continue
            val ready = (hours / need).toFloat().coerceIn(0f, 1f)
            if (ready < (r[m]?.ready ?: 1f)) r[m] = Rec(ready, kotlin.math.ceil(need - hours).toInt().coerceAtLeast(0))
        }
        for (st in w.steps) {
            if (!working(st) || st.sets.none { it.done && !it.warm }) continue
            val e = db[st.exId] ?: continue
            for ((muscles, share) in listOf(e.primary to 1.0, e.secondary to 0.5)) for (m in muscles) {
                val need = recoveryHours(m) * share
                val ready = (hours / need).toFloat().coerceIn(0f, 1f)
                if (ready < (r[m]?.ready ?: 1f)) r[m] = Rec(ready, kotlin.math.ceil(need - hours).toInt().coerceAtLeast(0))
            }
        }
    }
    return r
}

const val WEEKLY_TARGET = 10

/**
 * Hard sets a muscle should get each week. Dose-response meta-analyses (Schoenfeld 2017, Pelland 2026) show more growth
 * with more sets, with diminishing returns: about 10 to 20 a week, helper muscles counting half.
 */
fun weeklyTarget(exp: Experience) = when (exp) { Experience.NEW -> 10; Experience.SOME -> 12; Experience.EXPERIENCED -> 16 }
const val WEEKLY_CAP = 20

/**
 * A lighter week every 5th week of steady training (each week with 2+ finished workouts): fewer sets, about 10% lighter,
 * so fatigue clears and the next block starts fresh. Counted back from this week.
 */
fun isDeloadWeek(workouts: List<Workout>, now: Long, zone: ZoneId): Boolean {
    val week = { at: Long -> Instant.ofEpochMilli(at).atZone(zone).toLocalDate().with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)) }
    val perWeek = workouts.filter { it.end != null && it.steps.any { st -> st.kind == "main" } }.groupingBy { week(it.start) }.eachCount()
    var w = week(now).minusWeeks(1)
    var streak = 0
    while ((perWeek[w] ?: 0) >= 2) { streak++; w = w.minusWeeks(1) }
    return streak > 0 && streak % 4 == 0 // weeks 1-4 of training, week 5 easier
}

/** Working sets per muscle since Monday: main muscle 1 per set, other muscles ½. */
fun weeklySets(workouts: List<Workout>, db: Map<String, Ex>, now: Long, zone: ZoneId): Map<String, Double> {
    val monday = mondayOf(now, zone)
    return setsIn(workouts, db, monday.atStartOfDay(zone).toInstant().toEpochMilli(), Long.MAX_VALUE)
}

private fun mondayOf(at: Long, zone: ZoneId) =
    Instant.ofEpochMilli(at).atZone(zone).toLocalDate().with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))

/** Working sets per muscle of the workouts started in [from, to). */
fun setsIn(workouts: List<Workout>, db: Map<String, Ex>, from: Long, to: Long): Map<String, Double> {
    val out = mutableMapOf<String, Double>()
    for (w in workouts) {
        if (w.end == null || w.start < from || w.start >= to) continue
        for (st in w.steps) {
            if (!working(st)) continue
            val e = db[st.exId] ?: continue
            val n = st.sets.count { it.done && !it.warm }.toDouble()
            if (n == 0.0) continue
            for (m in e.primary) out[m] = (out[m] ?: 0.0) + n
            for (m in e.secondary) out[m] = (out[m] ?: 0.0) + n / 2
        }
    }
    return out
}

/** Sets per muscle for every week (by its Monday), from the first week with a strength workout to this week. */
fun weeklySetsHistory(workouts: List<Workout>, db: Map<String, Ex>, now: Long, zone: ZoneId): List<Pair<java.time.LocalDate, Map<String, Double>>> {
    val first = workouts.filter { it.end != null && it.steps.any(::working) }.minOfOrNull { it.start } ?: return emptyList()
    var w = mondayOf(first, zone)
    val last = mondayOf(now, zone)
    val out = mutableListOf<Pair<java.time.LocalDate, Map<String, Double>>>()
    while (!w.isAfter(last)) {
        out += w to setsIn(workouts, db, w.atStartOfDay(zone).toInstant().toEpochMilli(), w.plusWeeks(1).atStartOfDay(zone).toInstant().toEpochMilli())
        w = w.plusWeeks(1)
    }
    return out
}

/**
 * Muscles to train more for the goal: each goal leans on some muscles (losing weight: the big ones that burn the most;
 * muscle: the main movers; health: posture and the legs; discipline: a balanced body). A weight target below (or above)
 * the current weight adds the losing (or building) ones. Those furthest under this week's [target] come first.
 */
fun goalMuscles(goal: Goal, targetKg: Double?, currentKg: Double?, week: Map<String, Double>, target: Int): List<String> {
    val lose = listOf("quadriceps", "glutes", "hamstrings", "lats", "middle back", "chest")
    val build = listOf("chest", "lats", "shoulders", "quadriceps", "glutes", "hamstrings", "biceps", "triceps")
    val base = when (goal) {
        Goal.LOSE_WEIGHT -> lose
        Goal.MUSCLE -> build
        Goal.HEALTH -> listOf("glutes", "middle back", "lower back", "abdominals", "quadriceps", "hamstrings")
        Goal.DISCIPLINE -> listOf("quadriceps", "chest", "lats", "glutes", "abdominals", "shoulders")
    }
    val extra = when {
        targetKg == null || currentKg == null -> emptyList()
        targetKg < currentKg - 1 -> lose
        targetKg > currentKg + 1 -> build
        else -> emptyList()
    }
    val all = (base + extra).distinct()
    val under = all.filter { (week[it] ?: 0.0) < target }.sortedBy { (week[it] ?: 0.0) / target }
    return (under.ifEmpty { all }).take(4)
}

/** The last finished workout that worked [muscle] (main or helper), with its steps for that muscle. */
fun lastSession(workouts: List<Workout>, db: Map<String, Ex>, muscle: String): Pair<Workout, List<Step>>? {
    for (w in workouts.filter { it.end != null }.sortedByDescending { it.start }) {
        val steps = w.steps.filter { st -> working(st) && st.sets.any { it.done && !it.warm } && db[st.exId]?.let { muscle in it.primary || muscle in it.secondary } == true }
        if (steps.isNotEmpty()) return w to steps
    }
    return null
}

/** The muscles worked (main muscle of a done set) on each of the last [days] days, today first. */
fun trainedByDay(workouts: List<Workout>, db: Map<String, Ex>, now: Long, zone: ZoneId, days: Int = 7): List<Pair<java.time.LocalDate, Set<String>>> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return (0 until days).map { k ->
        val d = today.minusDays(k.toLong())
        d to workouts.filter { it.end != null && Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() == d }
            .flatMap { w -> w.steps.filter { st -> working(st) && st.sets.any { it.done && !it.warm } }.flatMap { db[it.exId]?.primary.orEmpty() } }.toSet()
    }
}

/** A few exercises for [muscle] from [usableDb]: favourites first, then compound moves. */
fun suggestFor(usableDb: List<Ex>, muscle: String, favs: Set<String>, n: Int = 2) =
    usableDb.filter { muscle in it.primary }.sortedWith(compareBy({ it.id !in favs }, { it.mechanic != "compound" }, { it.name })).take(n)

/** Days a week → split: up to 3 full body, 4 upper/lower, 5–6 push/pull/legs. */
fun splitFor(days: Int?, choice: String? = null) = (choice?.let { c -> SplitKind.entries.firstOrNull { it.name == c } } ?: defaultSplit(days)).days

/** The weekly plan's next focus: the one after the last generated workout's. */
fun plannedFocus(days: Int?, workouts: List<Workout>, choice: String? = null): Focus {
    val split = splitFor(days, choice)
    val last = workouts.filter { it.focus != null && it.end != null }.maxByOrNull { it.start }?.focus
    return split[(split.indexOfFirst { it.name == last } + 1) % split.size]
}

/** The latest finished workout's ticked working sets for [exId], or null if never done. */
fun lastSets(workouts: List<Workout>, exId: String): List<SetLog>? =
    workouts.filter { it.end != null }.sortedByDescending { it.start }
        .firstNotNullOfOrNull { w -> w.steps.firstOrNull { it.exId == exId }?.sets?.filter { it.done && !it.warm }?.takeIf { it.isNotEmpty() } }

/**
 * Double progression: +1 rep (+5 s when timed) until every set reaches the top of the range, then more weight and back to
 * the bottom ([inc] kg: 5 for big lower-body lifts, else 2.5). A session that fell clearly short of the range
 * (2+ reps under it) means the weight was too heavy: about 10% lighter next time.
 */
/**
 * The grain suggested weights are rounded to: whole kilos, or 5 kg with a − / + step of 5.
 * shortcut: lb users keep a 2.5 kg grain (shown as whole pounds); upgrade if they ask for steps of 5 lb.
 */
fun kgGrain(): Double = runCatching { App.store.state.value.settings }.getOrNull()?.let { st -> if (st.lb) null else if (wholeStep(st.wStep) == 5) 5.0 else 1.0 } ?: 2.5
fun roundW(kg: Double, g: Double = kgGrain()) = Math.round(kg / g) * g
/** A weight increase on that grain: 2.5 -> 2 with step 1, 5 with step 5. */
fun incW(inc: Double, g: Double = kgGrain()) = if (g == 2.5) inc else maxOf(g, Math.floor(inc / g) * g)

/**
 * Machine weight stacks, in lb plates: [step] 10 = 10, 20 … 100 then +15 (115, 130 …); 15 = 15, 30, 45 …; 0 = no stack.
 * Weights stay in kg; these give the kg of a real pin.
 */
fun stackLevelsLb(step: Int): List<Double> = when (step) {
    10 -> (1..10).map { it * 10.0 } + (1..27).map { 100.0 + it * 15 }
    15 -> (1..34).map { it * 15.0 }
    else -> emptyList()
}
/** Index of the pin nearest [kg]. */
fun stackPin(kg: Double, step: Int) = stackLevelsLb(step).withIndex().minBy { Math.abs(it.value / LB - kg) }.index
/** The pin [by] plates from the one nearest [kg] (0 = snap), in kg. */
fun stackMove(kg: Double, step: Int, by: Int = 0): Double = stackLevelsLb(step).let { l -> l[(stackPin(kg, step) + by).coerceIn(0, l.lastIndex)] / LB }
/** The heaviest pin at or under [kg] (the lightest one when lighter). */
fun stackFloor(kg: Double, step: Int) = stackLevelsLb(step).let { l -> (l.lastOrNull { it / LB <= kg + 0.01 } ?: l.first()) / LB }
/** "Pin 10 · 100 lb" for a stack weight. */
fun stackLabel(kg: Double, step: Int) = stackLevelsLb(step)[stackPin(kg, step)].let { "${stackPin(kg, step) + 1}" to fmtKg(it) }
/** This exercise's stack: the one chosen in its ⋮ menu, else 10 lb steps on stack machines and cables (not plate-loaded levers). */
fun stackOf(e: Ex, st: Settings = App.store.state.value.settings) = st.exStack[e.id]
    ?: if ((e.equipment == "machine" || e.equipment == "cable") && !e.name.lowercase().let { "lever" in it || "smith" in it }) 10 else 0
/** The machine of [exId] now has [stack]: every set still to do in the running workout (the partner's too) moves to its pins, or to whole weights without one. */
fun restack(s: AppState, exId: String, stack: Int): AppState {
    fun move(l: List<SetLog>) = l.map { q -> if (q.done || q.kg <= 0) q else q.copy(kg = if (stack > 0) stackMove(q.kg, stack) else typedKg(if (s.settings.lb) q.kg * LB else q.kg)) }
    return updateActive(s.copy(settings = s.settings.copy(exStack = s.settings.exStack + (exId to stack)))) { w ->
        w.copy(steps = w.steps.map { if (it.exId == exId) it.copy(sets = move(it.sets), pSets = move(it.pSets)) else it }) }
}
fun stackOfOrNone(e: Ex) = runCatching { stackOf(e) }.getOrDefault(0)

fun suggestion(last: List<SetLog>, lo: Int, hi: Int, timed: Boolean = false, inc: Double = incW(2.5), stack: Int = 0): SetLog {
    val kg = last.maxOf { it.kg }
    val reps = last.filter { it.kg == kg }.minOf { it.reps }
    // Effort tapped last time: any Hard -> repeat it; all Easy -> more weight now (from the bottom of the range).
    val said = last.filter { it.effort > 0 }
    val hard = said.any { it.effort == 3 }
    val easy = said.isNotEmpty() && said.all { it.effort == 1 }
    val up = if (stack > 0) stackMove(kg, stack, 1) else roundW(kg + inc)
    val same = if (stack > 0) stackMove(kg, stack) else keep(kg)
    val less = if (stack > 0) minOf(stackFloor(kg * 0.9, stack), stackMove(kg, stack, -1)) else roundW(kg * 0.9).coerceAtLeast(kgGrain())
    return when {
        timed -> SetLog(minOf(reps + 5, hi.coerceAtLeast(reps)), kg)
        hard && kg > 0 -> SetLog(reps, same)
        easy && kg > 0 && reps >= lo -> SetLog(lo, up)
        reps >= hi && kg > 0 -> SetLog(lo, up)
        kg > 0 && reps <= lo - 2 -> SetLog(lo, less)
        else -> SetLog(reps + 1, same)
    }
}

/** Last time's weight again, on the grain: the number shown (62.5 kg -> 63), or the 5 kg step below. */
private fun keep(kg: Double, g: Double = kgGrain()) = if (kg <= 0 || kg % g == 0.0) kg else if (g == 1.0) roundW(kg, g) else maxOf(g, Math.floor(kg / g) * g)

/** Set [cur] becomes [v]; a new working weight also goes to the sets still to do after it. */
fun withSet(sets: List<SetLog>, cur: Int, v: SetLog): List<SetLog> {
    val moved = sets.getOrNull(cur)?.let { it.kg != v.kg && !it.warm } == true
    return sets.mapIndexed { k, o -> if (k == cur) v else if (moved && k > cur && !o.done && !o.warm) o.copy(kg = v.kg) else o }
}

/** Takes set [j] off a step (and the partner's set at the same place). Done sets and the last set stay. */
fun withoutSet(st: Step, j: Int): Step {
    if (st.sets.size <= 1 || st.sets.getOrNull(j)?.done != false) return st
    return st.copy(sets = st.sets.filterIndexed { k, _ -> k != j }, pSets = st.pSets.filterIndexed { k, _ -> k != j })
}

/** The set the − button takes off: the last one not done yet (null = none). */
fun lastUndone(st: Step): Int? = st.sets.indexOfLast { !it.done }.takeIf { it >= 0 && st.sets.size > 1 }

/**
 * "Easy" on set [done]: the sets still to do at that weight or lighter go up right away: [n] steps of [inc]
 * (or [n] pins on a [stack]). The first time on an exercise n is 2: the start weight was only a guess.
 */
fun easyBump(sets: List<SetLog>, done: Int, inc: Double, stack: Int = 0, n: Int = 1): List<SetLog> {
    val kg = sets.getOrNull(done)?.kg ?: return sets
    if (kg <= 0) return sets
    val up = if (stack > 0) stackMove(kg, stack, n) else roundW(kg + inc * n)
    return sets.mapIndexed { i, q -> if (i > done && !q.done && !q.warm && q.kg <= kg) q.copy(kg = up) else q }
}

/** "Hard" on set [done]: the sets still to do at that weight or heavier go down by [n] × [dec] or pins (body weight: 2 reps fewer, at least 1). */
fun hardDrop(sets: List<SetLog>, done: Int, dec: Double, stack: Int = 0, n: Int = 1): List<SetLog> {
    val kg = sets.getOrNull(done)?.kg ?: return sets
    val down = if (stack > 0) stackMove(kg, stack, -n) else roundW(kg - dec * n).coerceAtLeast(kgGrain()).coerceAtMost(kg)
    return sets.mapIndexed { i, q -> when {
        i <= done || q.done || q.warm -> q
        kg > 0 && q.kg >= kg -> q.copy(kg = down)
        kg <= 0 && q.kg <= 0 -> q.copy(reps = (q.reps - 2).coerceAtLeast(1))
        else -> q
    } }
}

/** How much weight to add once the top of the range is reached. */
fun increment(e: Ex) = incW(if (kindOf(e) == Kind.BIG && moveFor(e).let { it == Move.SQUAT || it == Move.HINGE }) 5.0 else 2.5)

/** Share of body weight lifted in a body-weight exercise (push-up ≈ 64 %), or null when it uses equipment weight. */
fun bodyShare(e: Ex): Double? {
    if (e.equipment != "body only" || kindOf(e) == Kind.TIMED) return null
    val n = e.name.lowercase()
    return when {
        "bench dip" in n -> 0.5
        "dip" in n || "pull" in n || "chin" in n || "muscle up" in n -> 1.0
        else -> when (moveFor(e)) {
            Move.PUSH -> 0.64; Move.SQUAT, Move.LUNGE -> 0.7; Move.JUMP -> 0.8; Move.HINGE -> 0.5; Move.CORE -> 0.3; else -> 0.6
        }
    }
}

/**
 * First-time weight from body weight (common strength-standard ratios, kept a little light), by equipment and move,
 * scaled by experience and goal, rounded to 2.5 kg. Body-weight exercises start with 0 kg extra.
 */
fun startKg(e: Ex, bodyKg: Double, exp: Experience, goal: Goal, stack: Int = 0): Double {
    if (bodyKg <= 0 || bodyShare(e) != null || kindOf(e) == Kind.TIMED) return 0.0
    val ratio = startRatio(e)
    val f = (when (exp) { Experience.NEW -> 0.8; Experience.SOME -> 1.0; Experience.EXPERIENCED -> 1.3 }) *
        (if (goal == Goal.LOSE_WEIGHT || goal == Goal.HEALTH) 0.9 else 1.0)
    val kg = bodyKg * ratio * f
    return if (stack > 0) stackMove(kg, stack) else roundW(kg).coerceAtLeast(kgGrain())
}

/** Share of body weight a beginner-to-intermediate lifter starts this exercise with, by equipment and what it is. */
fun startRatio(e: Ex): Double {
    val m = moveFor(e)
    val iso = kindOf(e) == Kind.ISO
    val n = e.name.lowercase()
    fun has(vararg w: String) = w.any { it in n }
    return when (e.equipment) {
        "barbell" -> when { iso -> 0.2; m == Move.SQUAT || m == Move.HINGE -> 0.5; has("shoulder", "military", "overhead") -> 0.25
            m == Move.PULL -> 0.35; else -> 0.4 }
        "dumbbell" -> when { // per hand
            has("lateral", "front raise", "rear delt", "reverse fly", "upright") -> 0.04
            has("curl", "kickback", "fly", "flye", "pullover", "extension") -> 0.06
            has("shrug", "deadlift", "farmer") -> 0.15
            has("row") -> 0.14
            has("press", "bench") -> 0.12
            iso -> 0.06; else -> 0.1 }
        "kettlebells" -> 0.12
        "e-z curl bar" -> 0.15
        else -> when { // machines and cables
            has("leg press") -> 1.0
            has("hack squat", "calf") -> 0.5
            has("abduct", "adduct", "hip ") -> 0.35
            has("leg extension") -> 0.3
            has("leg curl", "hamstring curl") -> 0.25
            has("pulldown", "pull-down", "pull down") -> 0.4
            has("row") -> 0.35
            has("chest press", "bench press", "incline press") -> 0.35
            has("shoulder press", "overhead press") -> 0.25
            has("pec deck", "butterfly", "rear delt") -> 0.25
            has("crossover", "cable fly", "flye", " fly") -> 0.1
            has("lateral raise", "front raise") -> 0.08
            has("face pull") -> 0.15
            has("curl", "pushdown", "push-down", "triceps", "tricep") -> 0.15
            has("crunch", "ab ", "abdominal", "woodchop", "rotation") -> 0.2
            has("kickback", "glute") -> 0.1
            iso -> 0.2; else -> 0.35 }
    }
}

/**
 * A step for [e] with its scheme. Weight: last time's progression, else the weight the user last set for it,
 * else a recommendation from body weight.
 */
fun stepFor(e: Ex, goal: Goal, exp: Experience, workouts: List<Workout>, feel: Feel = Feel.NORMAL,
            bodyKg: Double = 0.0, remembered: Map<String, Double> = emptyMap(), stack: Int = stackOfOrNone(e)): Step {
    val sc = scheme(e, goal, exp, feel)
    val sug = lastSets(workouts, e.id)?.let { suggestion(it, sc.lo, sc.hi, sc.timed, increment(e), stack) }
        ?: SetLog(sc.lo, remembered[e.id]?.let { if (stack > 0 && it > 0) stackMove(it, stack) else it } ?: startKg(e, bodyKg, exp, goal, stack))
    return Step(e.id, List(sc.sets) { sug }, sc.lo, sc.hi, sc.rest, timed = sc.timed)
}

/**
 * A planned workout made earlier, fitted to today: [feel] tired = one set less, great = one more (main exercises);
 * an exercise that loads a sore area becomes a same-muscle one that does not, or is left out.
 */
fun adjustForToday(steps: List<Step>, feel: Feel, avoid: Set<Avoid>, db: List<Ex>, gear: Set<String>, hidden: Set<String> = emptySet()): List<Step> {
    val byId = db.associateBy { it.id }
    val used = steps.map { it.exId }.toMutableSet()
    return steps.mapNotNull { st ->
        val e = byId[st.exId]
        val swapped = if (e == null || avoid.none { loads(e, it) }) st else {
            val alt = swapOptions(db, e, gear, hidden).firstOrNull { a -> a.id !in used && avoid.none { loads(a, it) } } ?: return@mapNotNull null
            used += alt.id
            st.copy(exId = alt.id)
        }
        if (swapped.kind != "main") return@mapNotNull swapped
        val work = swapped.sets.filter { !it.warm }
        when (feel) {
            Feel.TIRED -> if (work.size > 1) swapped.copy(sets = swapped.sets.dropLast(1)) else swapped
            Feel.GREAT -> swapped.copy(sets = swapped.sets + (work.lastOrNull() ?: SetLog(swapped.repsLo)).copy(done = false))
            Feel.NORMAL -> swapped
        }
    }
}

/** Other exercises for the same main muscle with the place's gear. */
fun swapOptions(db: List<Ex>, e: Ex, gear: Set<String>, hidden: Set<String> = emptySet()) =
    usable(db, gear, hidden).filter { it.id != e.id && it.primary.firstOrNull() == e.primary.firstOrNull() }

data class GenRequest(
    val gear: Set<String>, val minutes: Int, val focus: Focus, val custom: Set<String> = emptySet(), val feel: Feel = Feel.NORMAL,
    val warmup: Boolean = true, val cooldown: Boolean = false, val avoid: Set<Avoid> = emptySet(), val supersets: Boolean = false,
    val bodyKg: Double = 0.0, val remembered: Map<String, Double> = emptyMap(), val split: String? = null,
    val cardio: Cardio? = null, // warm-up and cardio part on this (null: the cavy picks)
    val cardioBlock: Boolean? = null, // a 10-15 min cardio part (null: when the goal and the time fit)
)

/** Cardio for the warm-up and the cardio part: a machine (the treadmill at three paces) and its exercise in the list. */
enum class Cardio(val gear: String, val exName: String) {
    WALK("treadmill", "Walking, Treadmill"), JOG("treadmill", "Jogging, Treadmill"), RUN("treadmill", "Running, Treadmill"),
    BIKE("bike", "Bicycling, Stationary"), ROW("rower", "Rowing, Stationary"), ELLIPTICAL("elliptical", "Elliptical Trainer"), STAIRS("stairs", "Stairmaster"),
}

/** The treadmill pace of an exercise from its name (walk, jog or run), null for any other exercise. */
fun treadmillPace(exName: String): Cardio? = listOf(Cardio.WALK, Cardio.JOG, Cardio.RUN).firstOrNull { it.exName == exName }

/**
 * A comfortable treadmill speed (km/h, to 0.5) for [pace]: walk ~5, jog ~7.5, run ~9.5, faster for the experienced and
 * the tall (longer stride), slower for beginners and for a heavy build (easier on the joints).
 */
fun treadmillSpeed(pace: Cardio, exp: Experience, heightCm: Int?, kg: Double?): Double {
    var v = when (pace) { Cardio.RUN -> 9.5; Cardio.JOG -> 7.5; else -> 5.0 }
    val moving = pace != Cardio.WALK
    v += when (exp) { Experience.NEW -> if (moving) -1.0 else -0.5; Experience.SOME -> 0.0; Experience.EXPERIENCED -> if (moving) 1.0 else 0.5 }
    if (heightCm != null) v += (heightCm - 170) / 10.0 * (if (moving) 0.4 else 0.3)
    if (heightCm != null && kg != null && heightCm > 0) {
        val bmi = kg / ((heightCm / 100.0) * (heightCm / 100.0))
        if (bmi >= 30) v -= if (moving) 1.0 else 0.5
        if (bmi >= 35) v -= 0.5
    }
    val (lo, hi) = when (pace) { Cardio.RUN -> 8.0 to 14.0; Cardio.JOG -> 6.0 to 10.0; else -> 3.5 to 6.5 }
    return (v.coerceIn(lo, hi) * 2).roundToInt() / 2.0
}

/** The cardio the cavy picks: on a treadmill by level (walk for beginners or sore knees); else the gentlest machine there. */
fun autoCardio(gear: Set<String>, exp: Experience, knees: Boolean, block: Boolean): Cardio? {
    if ("treadmill" in gear && !knees) return when {
        exp == Experience.NEW -> Cardio.WALK
        block && exp == Experience.EXPERIENCED -> Cardio.RUN
        else -> Cardio.JOG
    }
    val machines = listOf(Cardio.BIKE, Cardio.ELLIPTICAL, Cardio.ROW) + if (knees) emptyList() else listOf(Cardio.STAIRS)
    return machines.firstOrNull { it.gear in gear } ?: Cardio.WALK.takeIf { "treadmill" in gear }
}

/** Minutes of the cardio part, 0 when there is none: weight loss, health and discipline from 45 min, muscle from 60 min. */
fun cardioBlockMin(req: GenRequest, goal: Goal): Int {
    val on = req.cardioBlock ?: (req.minutes >= if (goal == Goal.MUSCLE) 60 else 45)
    return if (!on) 0 else if (req.minutes >= 60) 15 else 10
}

/**
 * Steps of [c] for [min] minutes; a jogging or running warm-up starts with 3 min of walking (all walking if the list has
 * no such exercise). Empty when the list lacks the exercise.
 */
fun cardioSteps(db: List<Ex>, c: Cardio, min: Int, kind: String): List<Step> {
    if (min <= 0) return emptyList()
    fun step(x: Cardio, m: Int) = db.firstOrNull { it.name == x.exName }?.let { Step(it.id, listOf(SetLog(m * 60)), m * 60, m * 60, 0, timed = true, kind = kind) }
    if (kind == "warmup" && (c == Cardio.JOG || c == Cardio.RUN) && min > 4) {
        val pace = step(c, min - 3) ?: return listOfNotNull(step(Cardio.WALK, min))
        return listOfNotNull(step(Cardio.WALK, 3), pace)
    }
    return listOfNotNull(step(c, min))
}

/** Why the maker chose this focus (shown on the preview). */
enum class Why { PLAN, RESTED, CHOSEN, MUSCLES }

/** [week]: each trained muscle's working sets this week after this workout, and its weekly target. */
data class Plan(val steps: List<Step>, val focus: Focus, val why: Why, val minutes: Int,
                val week: Map<String, Pair<Double, Int>> = emptyMap(), val deload: Boolean = false)


private fun round25(kg: Double) = roundW(kg)

/** Estimated minutes: ~40 s per set (or its seconds), rests (none inside a superset), 1 min to set up each exercise. */
fun estimateMin(steps: List<Step>): Int {
    var sec = 0
    for ((i, st) in steps.withIndex()) {
        val restAfter = st.group == null || steps.getOrNull(i + 1)?.group != st.group
        sec += 60 + st.sets.sumOf { (if (st.timed) it.reps else 40) + if (restAfter) st.restSec else 0 }
    }
    return (sec + 59) / 60
}

fun generate(
    db: List<Ex>, req: GenRequest, goal: Goal, exp: Experience, workouts: List<Workout>, daysPerWeek: Int?,
    favs: Set<String>, hidden: Set<String>, now: Long, zone: ZoneId, rnd: Random = Random.Default,
): Plan {
    val byId = db.associateBy { it.id }
    val rec = recovery(workouts, byId, now)
    val weekly = weeklySets(workouts, byId, now, zone)
    fun readiness(ms: List<String>) = ms.map { rec[it]?.ready ?: 1f }.average()
    val (f, why) = when (req.focus) {
        Focus.AUTO -> {
            val planned = plannedFocus(daysPerWeek, workouts, req.split)
            // The plan wins unless one of its muscles is still under half recovered.
            if (FOCUS_MUSCLES.getValue(planned).all { (rec[it]?.ready ?: 1f) >= 0.5f }) planned to Why.PLAN
            else listOf(Focus.FULL, Focus.UPPER, Focus.LOWER, Focus.PUSH, Focus.PULL, Focus.LEGS).maxBy { readiness(FOCUS_MUSCLES.getValue(it)) } to Why.RESTED
        }
        Focus.CUSTOM -> Focus.CUSTOM to Why.MUSCLES
        else -> req.focus to Why.CHOSEN
    }
    // Most rested first, then the ones with the fewest sets this week.
    val wanted = (if (f == Focus.CUSTOM) req.custom.toList() else FOCUS_MUSCLES.getValue(f))
        .sortedWith(compareByDescending<String> { rec[it]?.ready ?: 1f }.thenBy { weekly[it] ?: 0.0 })
    // Recovery: muscles still under half recovered, or already at the weekly cap, sit this one out (keep at least two).
    val target = weeklyTarget(exp)
    val fresh = wanted.filter { (rec[it]?.ready ?: 1f) >= 0.5f && (weekly[it] ?: 0.0) < WEEKLY_CAP }
    val muscles = if (f == Focus.CUSTOM || fresh.size < 2) wanted else fresh
    if (muscles.isEmpty()) return Plan(emptyList(), f, why, 0)
    val deload = exp != Experience.NEW && isDeloadWeek(workouts, now, zone)
    val allowed = usable(db, req.gear, hidden).filter { e -> levelOk(e.level, exp) && e.primary.isNotEmpty() && req.avoid.none { loads(e, it) } }

    val warmMin = if (!req.warmup) 0 else if (req.minutes <= 30) 5 else 8
    val coolMin = if (req.cooldown) 3 else 0
    val knees = Avoid.KNEES in req.avoid
    val blockCardio = req.cardio?.takeIf { it.gear in req.gear } ?: autoCardio(req.gear, exp, knees, block = true)
    val block = blockCardio?.let { cardioSteps(db, it, cardioBlockMin(req, goal), "cardio") }.orEmpty()
    val blockMin = block.sumOf { it.repsLo } / 60
    val typical = Scheme(3, 8, 12, (90 * when (goal) { Goal.LOSE_WEIGHT, Goal.HEALTH -> 0.75; Goal.DISCIPLINE -> 0.85; Goal.MUSCLE -> 1.0 }).toInt())
    var perEx = typical.sets * (0.75 + typical.rest / 60.0) + 1
    if (req.supersets) perEx *= 0.7
    val n = ((req.minutes - warmMin - coolMin - blockMin) / perEx).toInt().coerceIn(2, 10)

    // Exercise choice: favourites, and the same lift for a block of about 5 weeks so progress shows, then a different one.
    val runs = exerciseRuns(workouts)
    fun score(e: Ex, later: Boolean): Double {
        var sc = rnd.nextDouble() * 0.6
        if (e.id in favs) sc += 1.0
        runs[e.id]?.let { (first, last) ->
            val recent = now - last < 14 * DAY
            if (recent && now - first < 35 * DAY) sc += 0.8 else if (recent) sc -= 1.2
        }
        if (e.images.isNotEmpty()) sc += 0.2
        if (later && e.equipment in setOf("machine", "cable", "dumbbell")) sc += 0.2 // stable, easy to push hard
        return sc
    }
    fun pick(pool: List<Ex>, later: Boolean): Ex = pool.maxBy { score(it, later) }
    val picks = mutableListOf<Ex>()
    var i = 0
    while (picks.size < n && i < n * 4) {
        val m = muscles[i % muscles.size]
        val c = allowed.filter { m in it.primary && it !in picks }
        // First round: compound moves; later rounds anything for that muscle.
        val pool = if (i < muscles.size) c.filter { it.mechanic == "compound" }.ifEmpty { c } else c
        if (pool.isNotEmpty()) picks += pick(pool, i >= muscles.size)
        i++
    }
    var main = picks.sortedBy { kindOf(it).ordinal }.map { stepFor(it, goal, exp, workouts, req.feel, req.bodyKg, req.remembered) }
    // Weekly volume: one more set for a muscle well behind its target (spread over the training days left), one less near the cap.
    val doneThisWeek = workouts.count { it.end != null && it.start >= weekStart(now, zone) && it.steps.any { st -> st.kind == "main" } }
    val daysLeft = ((daysPerWeek ?: 3) - doneThisWeek).coerceAtLeast(1)
    main = main.map { st ->
        val m = byId[st.exId]?.primary?.firstOrNull() ?: return@map st
        val have = weekly[m] ?: 0.0
        val sets = st.sets.size + when {
            st.timed -> 0
            have >= WEEKLY_CAP - 4 -> -1
            exp != Experience.NEW && (target - have) / daysLeft >= 6 -> 1
            else -> 0
        }
        st.copy(sets = List(sets.coerceIn(2, 5)) { st.sets.first() })
    }
    if (deload) main = main.map { st ->
        st.copy(sets = List((st.sets.size * 0.6).toInt().coerceAtLeast(2)) { st.sets.first().let { s -> s.copy(kg = if (s.kg > 0) round25(s.kg * 0.9) else 0.0) } })
    }
    if (req.supersets) { // pair neighbours that push and pull (or work different muscles)
        val out = main.toMutableList()
        var g = 1; var j = 0
        while (j < out.size - 1) {
            val a = byId[out[j].exId]; val b = byId[out[j + 1].exId]
            if (a != null && b != null && (a.force != b.force || a.primary != b.primary) && !out[j].timed && !out[j + 1].timed) {
                out[j] = out[j].copy(group = g); out[j + 1] = out[j + 1].copy(group = g); g++; j += 2
            } else j++
        }
        main = out
    }
    // Ramp-up sets before the first big lift: 50% × 8 and 75% × 4 of today's weight (light weight when unknown).
    val firstBig = main.indexOfFirst { st -> byId[st.exId]?.let { kindOf(it) == Kind.BIG || kindOf(it) == Kind.MULTI } == true && !st.timed }
    if (req.warmup && firstBig >= 0) {
        val st = main[firstBig]
        val kg = st.sets.first().kg
        val ramp = listOf(SetLog(8, round25(kg * 0.5), warm = true), SetLog(4, round25(kg * 0.75), warm = true))
        main = main.toMutableList().also { it[firstBig] = st.copy(sets = ramp + st.sets) }
    }
    val steps = mutableListOf<Step>()
    if (req.warmup) {
        val c = req.cardio?.takeIf { it.gear in req.gear } ?: autoCardio(req.gear, exp, knees, block = false)
        val warm = c?.let { cardioSteps(db, it, warmMin, "warmup") }.orEmpty()
        if (warm.isNotEmpty()) steps += warm
        else byId["cl_march"]?.let { steps += Step(it.id, listOf(SetLog(warmMin * 60)), warmMin * 60, warmMin * 60, 0, timed = true, kind = "warmup") }
    }
    // The cardio part: before the weights for weight loss, health and discipline; after them for muscle (lifting fresh comes first).
    if (goal != Goal.MUSCLE) steps += block
    steps += main
    if (goal == Goal.MUSCLE) steps += block
    if (req.cooldown) {
        val trained = main.mapNotNull { byId[it.exId]?.primary?.firstOrNull() }.distinct()
        val stretches = db.filter { it.category == "stretching" && it.id !in hidden && gearOk(it, req.gear + "body") && it.primary.firstOrNull() in trained }
            .groupBy { it.primary.first() }.values.map { it.random(rnd) }.take(4)
        steps += stretches.map { Step(it.id, listOf(SetLog(30)), 30, 30, 0, timed = true, kind = "cooldown") }
    }
    val after = weekly.toMutableMap()
    for (st in main) {
        val e = byId[st.exId] ?: continue
        val n = st.sets.count { !it.warm }.toDouble()
        for (m in e.primary) after[m] = (after[m] ?: 0.0) + n
        for (m in e.secondary) after[m] = (after[m] ?: 0.0) + n / 2
    }
    val shown = main.mapNotNull { byId[it.exId]?.primary?.firstOrNull() }.distinct()
    return Plan(steps, f, why, estimateMin(steps), shown.associateWith { (after[it] ?: 0.0) to target }, deload)
}

private const val DAY = 86_400_000L

private fun weekStart(now: Long, zone: ZoneId) = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    .with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant().toEpochMilli()

/** For each exercise: when its current run started (no gap over 3 weeks) and when it was last done. */
fun exerciseRuns(workouts: List<Workout>): Map<String, Pair<Long, Long>> {
    val out = mutableMapOf<String, Pair<Long, Long>>()
    for (w in workouts.filter { it.end != null }.sortedBy { it.start }) for (st in w.steps) {
        if (st.kind != "main" || st.sets.none { it.done }) continue
        val prev = out[st.exId]
        out[st.exId] = if (prev == null || w.start - prev.second > 21 * DAY) w.start to w.start else prev.first to w.start
    }
    return out
}

// ---------------- Records ----------------

data class Record(val exId: String, val set: SetLog, val at: Long)

fun better(a: SetLog, b: SetLog) = a.kg > b.kg || (a.kg == b.kg && a.reps > b.reps)

/** Best ticked set per exercise (heaviest, then most reps), newest first. */
fun records(workouts: List<Workout>): List<Record> {
    val best = mutableMapOf<String, Record>()
    for (w in workouts.filter { it.end != null }) for (st in w.steps.filter { it.kind == "main" }) for (set in st.sets.filter { it.done && !it.warm }) {
        val r = best[st.exId]
        if (r == null || better(set, r.set)) best[st.exId] = Record(st.exId, set, w.start)
    }
    return best.values.sortedByDescending { it.at }
}

/** A set beats every earlier finished workout's best for the exercise (needs an earlier best). */
fun isPr(workouts: List<Workout>, exId: String, set: SetLog): Boolean {
    val prev = records(workouts).firstOrNull { it.exId == exId } ?: return false
    return better(set, prev.set)
}

/** The set that just beats [r]: the same weight, one more rep (or a bit longer). */
fun beat(r: SetLog, timed: Boolean) = SetLog(r.reps + if (!timed) 1 else if (r.reps >= 120) 60 else 5, r.kg)

/** Best (heaviest) ticked set per finished workout for [exId], oldest first: the Records chart. */
fun history(workouts: List<Workout>, exId: String) = workouts.filter { it.end != null }.sortedBy { it.start }.mapNotNull { w ->
    w.steps.filter { it.exId == exId && it.kind == "main" }.flatMap { it.sets.filter { s -> s.done && !s.warm } }.maxByOrNull { it.kg * 1000 + it.reps }?.let { w.start to it }
}

/** Longest session per non-strength activity. */
fun cardioBests(workouts: List<Workout>) = workouts.filter { it.end != null && it.activity != Activity.WEIGHTS && it.activity != Activity.STAIRS }
    .groupBy { it.activity }.mapValues { (_, l) -> l.maxBy { it.end!! - it.start } }

/** A finished cardio session longer than all earlier ones of its activity. */
fun isCardioPr(workouts: List<Workout>, w: Workout): Boolean {
    if (w.activity == Activity.WEIGHTS || w.activity == Activity.STAIRS || w.end == null) return false
    val prev = workouts.filter { it.id != w.id && it.activity == w.activity && it.end != null && it.start < w.start }
    return prev.isNotEmpty() && prev.all { it.end!! - it.start < w.end - w.start }
}

// ---------------- Move tab helpers ----------------

/** Move's quick buttons in the user's order with show/hide: built-in activity names and "c:<id>" for own activities. */
fun quickButtons(s: AppState) = arrange(s.settings.quick.ifEmpty { null }, Activity.entries.map { it.name } + s.customActivities.map { "c:${it.id}" })
    .filter { (k, _) -> !k.startsWith("c:") || s.customActivities.any { "c:${it.id}" == k } }

fun quickKeys(s: AppState) = quickButtons(s).filter { it.second }.map { it.first }

/** Starts a quick button's activity. */
fun startQuick(s: AppState, key: String, now: Long): AppState {
    if (key.startsWith("c:")) {
        val c = s.customActivities.firstOrNull { "c:${it.id}" == key } ?: return s
        return startWorkout(s, Activity.OTHER, now, name = c.name, intensity = c.intensity, emoji = c.emoji, move = c.move)
    }
    return startWorkout(s, runCatching { Activity.valueOf(key) }.getOrNull() ?: return s, now)
}

// ---------------- Stairs ----------------

const val STAIR_SEC = 15

/** "Took the stairs": one entry per tap, ending now. */
fun logStairs(s: AppState, flights: Int, now: Long): AppState {
    if (flights <= 0) return s
    val id = maxOf(now, (s.workouts.maxOfOrNull { it.id } ?: 0) + 1)
    return s.copy(workouts = s.workouts + Workout(id, now - flights * STAIR_SEC * 1000L, now, Activity.STAIRS, flights = flights))
}

fun flightsOn(workouts: List<Workout>, day: java.time.LocalDate, zone: ZoneId) =
    workouts.filter { it.activity == Activity.STAIRS && Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() == day }.sumOf { it.flights }

fun flightsToday(workouts: List<Workout>, now: Long, zone: ZoneId) = flightsOn(workouts, Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), zone)

fun todayWorkouts(workouts: List<Workout>, now: Long, zone: ZoneId): List<Workout> {
    val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return workouts.filter { it.counts() && Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() == day }
}

fun todayMinutes(workouts: List<Workout>, now: Long, zone: ZoneId) = todayWorkouts(workouts, now, zone).sumOf { durationMin(it, now) }

fun todaySteps(s: AppState, now: Long, zone: ZoneId) = s.stepCounts[Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString()] ?: 0

enum class ExTip { HR_UP, LONG_FAST, FASTED_CARDIO, PROTEIN, REST_DAY, WALK_AFTER_MEAL }

/** Gentle fasting-aware tip for the Move tab; never blocks anything. */
fun exerciseTip(s: AppState, now: Long, zone: ZoneId): ExTip {
    if (restHigh(s, Instant.ofEpochMilli(now).atZone(zone).toLocalDate()) != null) return ExTip.HR_UP
    val f = s.activeFast
    if (f != null && elapsedMin(f, now) >= 16 * 60) return ExTip.LONG_FAST
    if (f != null && elapsedMin(f, now) >= 12 * 60) return ExTip.FASTED_CARDIO
    if (f == null && todayWorkouts(s.workouts, now, zone).any { it.activity == Activity.WEIGHTS && it.end != null }) return ExTip.PROTEIN
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val days = s.workouts.map { Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() }.filter { !it.isBefore(today.minusDays(5)) }.toSet()
    if (days.size >= 5) return ExTip.REST_DAY
    return ExTip.WALK_AFTER_MEAL
}

// ---------------- State changes ----------------

fun startWorkout(
    s: AppState, a: Activity, now: Long, steps: List<Step> = emptyList(), name: String = "", intensity: Int = 1,
    emoji: String = "", move: String? = null, focus: String? = null, planDay: Int? = null, partner: Long? = null,
): AppState {
    if (s.activeWorkout != null) return s
    val place = if (a == Activity.WEIGHTS) s.settings.lastPlace else null
    // Rest changed on the rest card for an exercise is kept for it.
    val steps = steps.map { st -> s.settings.exRest[st.exId]?.let { st.copy(restSec = it) } ?: st }
    val w = Workout(now, now, null, a, name, intensity, steps, emoji = emoji, move = move, focus = focus, planDay = planDay, place = place,
        partner = partner.takeIf { a == Activity.WEIGHTS })
    return s.copy(workouts = s.workouts + withPartnerSets(s, w), restUntil = 0)
}

/** Ends the running workout. Unticked sets are dropped; a strength workout with nothing ticked is not kept. */
fun finishWorkout(s: AppState, now: Long): AppState {
    val w = s.activeWorkout ?: return s
    val steps = w.steps.map { st -> st.copy(sets = st.sets.filter { it.done && !(w.partner != null && it.skipped()) }, pSets = st.pSets.filter { it.done && !it.skipped() }) }.filter { it.sets.isNotEmpty() || it.pSets.isNotEmpty() }
    val keep = w.activity != Activity.WEIGHTS || steps.isNotEmpty()
    val rest = s.workouts.filter { it.id != w.id }
    return s.copy(workouts = if (keep) rest + w.copy(end = now, steps = steps) else rest, restUntil = 0)
}

fun cancelWorkout(s: AppState, now: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): AppState {
    val left = s.copy(workouts = s.workouts.filter { it.end != null }, restUntil = 0)
    // Badges it alone earned are taken back (so they can be earned, and celebrated, again for real).
    val earned = earnedBadges(stats(left, now, zone))
    return left.copy(badgeDates = left.badgeDates.filterKeys { it in earned })
}

fun updateActive(s: AppState, f: (Workout) -> Workout): AppState {
    val w = s.activeWorkout ?: return s
    // Couples: exercises added or swapped get the partner's sets too.
    return s.copy(workouts = s.workouts.map { if (it.id == w.id) withPartnerSets(s, f(it)) else it })
}

fun logWorkout(s: AppState, w: Workout) = s.copy(workouts = (s.workouts.filter { it.id != w.id } + w).sortedBy { it.start })
/** Deleting an imported session also keeps it from coming back on the next import. */
fun deleteWorkout(s: AppState, id: Long) = s.copy(workouts = s.workouts.filter { it.id != id },
    hcGone = s.hcGone + listOfNotNull(s.workouts.firstOrNull { it.id == id }?.hcId))

/**
 * Several log entries become one workout: earliest start to latest end, every exercise in time order (keeps the first id).
 * The originals are kept as [Workout.parts] (a run stays a run inside it) so it can be split again.
 */
fun joinWorkouts(s: AppState, ids: Set<Long>): AppState {
    val chosen = s.workouts.filter { it.id in ids && it.end != null }.sortedBy { it.start }
    if (chosen.size < 2) return s
    val parts = chosen.flatMap { it.parts.ifEmpty { listOf(it) } }.sortedBy { it.start }
    val main = parts.firstOrNull { it.steps.isNotEmpty() } ?: parts.maxBy { it.end!! - it.start }
    val joined = chosen.first().copy(
        start = parts.first().start, end = parts.maxOf { it.end!! }, activity = main.activity, name = main.name, emoji = main.emoji, move = main.move,
        intensity = parts.maxOf { it.intensity }, km = parts.sumOf { it.km }, steps = sameTogether(parts.flatMap { it.steps }), source = "manual", hcId = null,
        avgHr = main.avgHr, maxHr = parts.mapNotNull { it.maxHr }.maxOrNull(), focus = main.focus, parts = parts,
        place = main.place, partner = main.partner, planDay = parts.firstNotNullOfOrNull { it.planDay },
    )
    return s.copy(workouts = (s.workouts.filter { it.id !in ids } + joined).sortedBy { it.start }, hcGone = s.hcGone + parts.mapNotNull { it.hcId })
}

/** The same exercise in two joined entries becomes one, with the sets of both. */
fun sameTogether(steps: List<Step>): List<Step> = steps.groupBy { Triple(it.exId, it.kind, it.timed) }.values.map { l -> l[0].copy(sets = l.flatMap { it.sets }, pSets = l.flatMap { it.pSets }) }

/**
 * The runs, walks... inside a joined entry that are something of their own. One recorded while the gym workout was going on
 * (at least half of it) is the watch's copy of that workout: it gives its heart rate and kcal, but is no exercise of its own.
 */
fun ownParts(w: Workout): List<Workout> {
    val gym = w.parts.filter { it.steps.isNotEmpty() }
    return w.parts.filter { p -> p.steps.isEmpty() && gym.sumOf { (minOf(it.end!!, p.end!!) - maxOf(it.start, p.start)).coerceAtLeast(0) } * 2 < (p.end!! - p.start).coerceAtLeast(1) }
}

/** Heart rate of an entry; a joined one without its own takes the average of its parts, by their length. */
fun heartOf(w: Workout): Int? = w.avgHr ?: w.parts.filter { it.avgHr != null && it.end!! > it.start }.takeIf { it.isNotEmpty() }
    ?.let { l -> Math.round(l.sumOf { it.avgHr!! * (it.end!! - it.start).toDouble() } / l.sumOf { it.end!! - it.start }).toInt() }

/** Undo a join: the parts come back as their own entries. */
fun splitWorkout(s: AppState, id: Long): AppState {
    val w = s.workouts.firstOrNull { it.id == id } ?: return s
    if (w.parts.isEmpty()) return s
    return uniqueIds(s.copy(workouts = (s.workouts.filter { it.id != id } + w.parts).sortedBy { it.start },
        hcGone = s.hcGone - w.parts.mapNotNull { it.hcId }.toSet()))
}

/** A skipped Health Connect session comes back into the log. */
fun bringBack(s: AppState, w: Workout): AppState =
    uniqueIds(s.copy(workouts = (s.workouts + w).sortedBy { it.start }, hcGone = s.hcGone - listOfNotNull(w.hcId).toSet()))

/** Every workout gets its own id (two identical imports used to share one, so deleting one deleted both). */
fun uniqueIds(s: AppState): AppState {
    if (s.workouts.map { it.id }.toSet().size == s.workouts.size) return s
    val seen = HashSet<Long>()
    var next = (s.workouts.maxOfOrNull { it.id } ?: 0) + 1
    return s.copy(workouts = s.workouts.map { w -> if (seen.add(w.id)) w else w.copy(id = next++).also { seen.add(it.id) } })
}

/** The same entry twice (same activity, times and everything else, e.g. imported from two apps): the first such group. */
fun duplicateGroup(s: AppState): List<Long>? =
    s.workouts.filter { it.end != null && it.id !in s.keepDupes }
        .groupBy { it.copy(id = 0, hcId = null, source = "") }.values.firstOrNull { it.size > 1 }?.map { it.id }

/** Keep the first of [ids]; the others go (and are not imported again). */
fun keepOne(s: AppState, ids: List<Long>): AppState = ids.drop(1).fold(s) { a, id -> deleteWorkout(a, id) }

/** Log entries less than 15 min apart look like one workout: the first such run of ids, unless answered No. */
fun joinSuggestion(s: AppState): List<Long>? {
    val done = s.workouts.filter { it.end != null && it.counts() }.sortedBy { it.start }
    var run = mutableListOf<Workout>()
    for (w in done) {
        val prev = run.lastOrNull()
        if (prev != null && w.start - prev.end!! < 15 * 60_000L && w.id !in s.noJoin) run += w
        else { if (run.size > 1) break; run = mutableListOf(w) }
    }
    return run.takeIf { it.size > 1 }?.map { it.id }
}

/** Health Connect sessions not imported yet (same hcId) and not overlapping a manual entry of the same activity. */
fun mergeWorkouts(s: AppState, found: List<Workout>): AppState {
    val ids = s.workouts.mapNotNull { it.hcId }.toSet() + s.hcGone
    val add = found.filter { f -> f.hcId !in ids && s.workouts.none { it.activity == f.activity && it.end != null && it.start < f.end!! && f.start < it.end } }
    return if (add.isEmpty()) s else uniqueIds(s.copy(workouts = (s.workouts + add).sortedBy { it.start }))
}

/** A routine's steps for a new workout: same exercises and set count, prefilled with last time's progression. */
fun routineSteps(r: Routine, workouts: List<Workout>, stackOf: (String) -> Int = { 0 }) = r.steps.map { st ->
    val work = st.sets.filter { !it.warm }
    val sug = lastSets(workouts, st.exId)?.let { suggestion(it, st.repsLo, st.repsHi, st.timed, stack = stackOf(st.exId)) } ?: work.firstOrNull() ?: SetLog(st.repsLo)
    st.copy(sets = st.sets.filter { it.warm }.map { it.copy(done = false) } + List(work.size.coerceAtLeast(1)) { sug.copy(done = false) })
}

fun saveRoutine(s: AppState, w: Workout, name: String, now: Long) =
    s.copy(routines = s.routines + Routine(now, name, w.steps.map { st -> st.copy(sets = st.sets.map { it.again() }) }))

/** Latest weight, or 70 kg for calorie estimates before any is logged. */
fun currentKg(s: AppState) = s.weights.maxByOrNull { it.at }?.kg ?: 70.0

/**
 * Ticks or unticks set [j] of step [i]. After a tick: inside a superset go straight to the partner (no rest),
 * then rest and come back to the first exercise; otherwise rest (shorter after a warm-up set, none for warm-up /
 * cool-down steps) and move on once every set of the exercise is done.
 */
fun tickSet(s: AppState, i: Int, j: Int, now: Long): AppState {
    val w = s.activeWorkout ?: return s
    val st = w.steps.getOrNull(i) ?: return s
    val set = st.sets.getOrNull(j) ?: return s
    val ticked = !set.done
    val steps = w.steps.mapIndexed { k, o -> if (k != i) o else o.copy(sets = o.sets.mapIndexed { m, q -> if (m == j) q.copy(done = ticked) else q }) }
    if (!ticked) return updateActive(s) { it.copy(steps = steps) }
    val g = st.group
    val toPartner = g != null && steps.getOrNull(i + 1)?.let { it.group == g && it.sets.any { x -> !x.done } } == true
    val backToFirst = g != null && steps.getOrNull(i - 1)?.let { it.group == g && it.sets.any { x -> !x.done } } == true
    val next = when {
        toPartner -> i + 1
        backToFirst -> i - 1
        steps[i].sets.all { it.done } && i < steps.lastIndex -> i + 1
        else -> i
    }
    val restSec = if (toPartner || st.kind != "main") 0 else if (set.warm) minOf(st.restSec, 60) else st.restSec
    // Moving on to a different exercise (not a superset partner): extra time to walk to the next machine (Me > Exercise).
    val newMachine = restSec > 0 && !backToFirst && next != i && steps[next].exId != st.exId
    val ms = (restSec * 1000L * s.settings.restScale).toLong() + if (newMachine) s.settings.machineRestSec * 1000L else 0L
    return updateActive(s) { it.copy(steps = steps, current = next) }.copy(restUntil = if (restSec > 0) now + ms else 0)
}

enum class ResetPart { FASTS, WATER, WEIGHT, WORKOUTS, PHOTOS, SETTINGS, EVERYTHING }

/** Erases the chosen parts. EVERYTHING goes back to the first-start setup. Photos are files: the caller deletes them. */
fun resetParts(s: AppState, parts: Set<ResetPart>): AppState {
    if (ResetPart.EVERYTHING in parts) return AppState()
    var r = s
    if (ResetPart.FASTS in parts) r = r.copy(fasts = emptyList(), hunger = emptyList(), goalMin = s.profile?.let { startingGoal(it.experience) } ?: r.goalMin)
    if (ResetPart.WATER in parts) r = r.copy(drinks = emptyList())
    if (ResetPart.WEIGHT in parts) r = r.copy(weights = emptyList())
    if (ResetPart.WORKOUTS in parts) r = r.copy(workouts = emptyList(), routines = emptyList(), places = DEFAULT_PLACES, stepCounts = emptyMap(),
        restUntil = 0, ownExercises = emptyList(), customActivities = emptyList())
    if (ResetPart.SETTINGS in parts) r = r.copy(settings = Settings(backupTree = s.settings.backupTree))
    return r
}

/**
 * The week's plan: one workout per chosen weekday, following the split for that many days
 * (full body / upper-lower / push-pull-legs). Neighbouring days avoid repeating the same exercises.
 */
fun makeWeek(
    db: List<Ex>, req: GenRequest, goal: Goal, exp: Experience, workouts: List<Workout>, days: Set<Int>,
    favs: Set<String>, hidden: Set<String>, now: Long, zone: ZoneId, rnd: Random = Random.Default,
): WeekPlan {
    val split = splitFor(days.size, req.split)
    // Each muscle trained once a week (PPL / upper-lower on few days): one more set per exercise to keep ~10 sets a week.
    val once = split.size >= days.size && split.none { it == Focus.FULL || it.name.startsWith("FULL_") }
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    // This calendar week (Monday to Sunday) from today on; with no training day left, next week.
    val monday = today.minusDays(today.dayOfWeek.value - 1L)
    val left = days.filter { it >= today.dayOfWeek.value }.sorted()
    val (start, planDays) = if (left.isNotEmpty()) monday to left else monday.plusWeeks(1) to days.sorted()
    // The split carries on from the last generated workout, so the same muscles are not trained twice in a row across weeks.
    val last = workouts.filter { it.end != null && it.focus != null && split.any { f -> f.name == it.focus } }.maxByOrNull { it.start }
    val from = last?.let { w -> split.indexOfFirst { it.name == w.focus } + 1 } ?: 0
    var prev = emptySet<String>()
    val items = planDays.mapIndexed { i, d ->
        val f = split[(from + i) % split.size]
        val plan = generate(db, req.copy(focus = f), goal, exp, workouts, days.size, favs, hidden + prev, now, zone, rnd)
        prev = plan.steps.filter { it.kind == "main" }.map { it.exId }.toSet()
        WeekItem(d, f.name, if (!once) plan.steps else plan.steps.map { st ->
            if (st.kind != "main" || st.timed || st.sets.count { !it.warm } >= 5) st else st.copy(sets = st.sets + st.sets.last { !it.warm })
        })
    }
    return WeekPlan(start.toEpochDay(), items)
}

/** Weekdays of [week] already done (a finished workout started from that day's plan since the plan began). */
fun weekDone(week: WeekPlan, workouts: List<Workout>, zone: ZoneId): Set<Int> {
    val from = java.time.LocalDate.ofEpochDay(week.start).atStartOfDay(zone).toInstant().toEpochMilli()
    return workouts.filter { it.end != null && it.planDay != null && it.start >= from }.mapNotNull { it.planDay }.toSet()
}

/** The plan's next workout: the first one not done yet. */
fun nextWeekItem(week: WeekPlan, workouts: List<Workout>, zone: ZoneId) = weekDone(week, workouts, zone).let { d -> week.items.firstOrNull { it.day !in d } }

// ---------------- Things shown on the Home ring ----------------

enum class RingKind { WATER, HUNGER, MED, STAIRS, MEAL, GLUCOSE, WORKOUT }

/** Something that happened, placed on the ring at [at]. [ref] finds it again: workout, meal, drink or med id, or the hunger tap time. */
data class RingEvent(val at: Long, val kind: RingKind, val ref: Long)

/** Everything done between [from] and [to] (the running fast, or the eating window), oldest first. */
fun ringEvents(s: AppState, from: Long, to: Long): List<RingEvent> {
    fun inside(t: Long) = t in from..to
    val out = mutableListOf<RingEvent>()
    for (w in s.workouts) {
        val end = w.end ?: continue
        if (w.activity == Activity.STAIRS) { if (inside(end)) out += RingEvent(end, RingKind.STAIRS, w.id) }
        else if (w.counts() && inside(w.start)) out += RingEvent(w.start, RingKind.WORKOUT, w.id)
    }
    // Drinks close together are one dot, like the timeline (ref = the group's first drink, placed at its last).
    for (g in drinkGroups(s.drinks.filter { inside(it.at) })) out += RingEvent(g.last().at, RingKind.WATER, g.first().id)
    for (t in s.hunger) if (inside(t.at)) out += RingEvent(t.at, RingKind.HUNGER, t.at)
    for (m in s.meals) if (inside(m.at)) out += RingEvent(m.at, RingKind.MEAL, m.id)
    for (d in s.doseLogs) if (d.taken && inside(d.at)) out += RingEvent(d.at, RingKind.MED, d.medId)
    if (s.has(Module.DIABETES)) for (g in s.glucose) if (inside(g.at)) out += RingEvent(g.at, RingKind.GLUCOSE, g.id)
    return out.sortedBy { it.at }
}

/** Plates on each side of the bar for [total] (heaviest first), or null when it is less than the bar or cannot be made. */
fun platesPerSide(total: Double, bar: Double, plates: List<Double>): List<Double>? {
    if (total < bar) return null
    var left = (total - bar) / 2
    val out = mutableListOf<Double>()
    for (p in plates.sortedDescending()) while (left >= p - 1e-6) { out += p; left -= p }
    return out.takeIf { left < 0.01 }
}
val PLATES_KG = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)
val PLATES_LB = listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5)

/** Estimated one-rep max of a set (Epley): weight × (1 + reps / 30); the weight itself for a single. */
fun e1rm(set: SetLog): Double = if (set.reps <= 1) set.kg else set.kg * (1 + set.reps / 30.0)

/** Every finished session with this exercise, oldest first: the workout and its done working sets. */
fun exerciseHistory(workouts: List<Workout>, exId: String): List<Pair<Workout, List<SetLog>>> =
    workouts.filter { it.end != null }.sortedBy { it.start }.mapNotNull { w ->
        w.steps.filter { it.exId == exId }.flatMap { st -> st.sets.filter { it.done && !it.warm } }.takeIf { it.isNotEmpty() }?.let { w to it }
    }

/** This exercise's lifted weight (kg × reps, working sets) now minus last session's; null for no earlier session or no weight. */
fun volumeVsLast(before: List<Workout>, st: Step): Double? {
    if (st.kind != "main" || st.timed) return null
    val now = st.sets.filter { it.done && !it.warm }.sumOf { it.kg * it.reps }
    val last = lastSets(before, st.exId)?.sumOf { it.kg * it.reps } ?: return null
    return if (now <= 0 || last <= 0) null else Math.round(now - last).toDouble()
}
