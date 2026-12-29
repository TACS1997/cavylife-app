package com.cavylife

import org.json.JSONArray
import org.json.JSONObject

enum class Activity { WALK, RUN, BIKE, SWIM, WEIGHTS, YOGA, HIIT, OTHER, STAIRS } // new ones go last: names arrays follow this order

/** One set: reps done (or planned) at [kg] (0 = body weight). [done] once ticked during the workout. */
/** [reps] are seconds for a timed step. [warm] = warm-up set (not counted for records or weekly sets). */
data class SetLog(val reps: Int, val kg: Double = 0.0, val done: Boolean = false, val warm: Boolean = false,
                  val speed: Double = 0.0, // treadmill: km/h (0 = the suggested one)
                  val effort: Int = 0, // tapped after Done: 1 easy, 2 good, 3 hard (0 = not said)
                  val km: Double = 0.0) { // cardio: how far, when the user says it (0 = not said)
    /** The same set, still to do: how far it went is not copied. */
    fun again() = copy(done = false, km = 0.0)
}

/** One exercise of a workout: its sets, the rep range aimed for and the rest between sets. */
/** [kind] main / warmup / cooldown. Steps sharing a [group] are a superset: rest only after the last of them. */
data class Step(
    val exId: String, val sets: List<SetLog>, val repsLo: Int = 8, val repsHi: Int = 12, val restSec: Int = 60,
    val timed: Boolean = false, val group: Int? = null, val kind: String = "main",
    val pSets: List<SetLog> = emptyList(), // couples workout: the partner's sets, one per set of mine
    val together: Boolean? = null, // couples: both do it at the same time (null = cardio/timed together, else take turns)
)

/**
 * A workout or any logged activity. end == null: running now. Strength workouts keep a list of [steps]
 * (a routine is the same list saved). [intensity] 0 light, 1 moderate, 2 hard.
 */
data class Workout(
    val id: Long, val start: Long, val end: Long?, val activity: Activity,
    val name: String = "", val intensity: Int = 1, val steps: List<Step> = emptyList(),
    val source: String = "manual", val hcId: String? = null, val avgHr: Int? = null, val maxHr: Int? = null,
    val current: Int = 0, // step on screen during the workout
    val emoji: String = "", val move: String? = null, // own activities
    val focus: String? = null, // generated workouts: the focus, for the weekly plan rotation
    val planDay: Int? = null, // started from this week's plan: its weekday (1 = Monday)
    val parts: List<Workout> = emptyList(), // a joined entry: the original entries, so it can be split again
    val place: Long? = null, // gym workouts since 1.24: the Place it was done at
    val partner: Long? = null, // couples workout: the Partner trained with (their sets are in each step's pSets)
    val pTurn: Boolean = false, // couples workout running: the partner's set is next
    val flights: Int = 0, // STAIRS: flights climbed
    val pFirst: Boolean = false, // two phones, the joining phone: the partner (the host) goes first in each set
    val km: Double = 0.0, // runs, walks, rides...: how far, when the user says it (0 = not said); gym cardio has it on the set
)

/** One planned workout of the week on [day] (1 = Monday … 7 = Sunday). */
data class WeekItem(val day: Int, val focus: String, val steps: List<Step>)

/** The saved plan for the 7 days from [start] (epoch day it was made); items run in date order from that day. */
data class WeekPlan(val start: Long, val items: List<WeekItem>)

/** The date of weekday [day] (1 = Monday) inside [w]'s 7 days. */
fun weekDate(w: WeekPlan, day: Int): java.time.LocalDate = java.time.LocalDate.ofEpochDay(w.start).let { it.plusDays(((day - it.dayOfWeek.value + 7) % 7).toLong()) }

/** An exercise the user made. [gear] one equipment id; [kind] compound / isolation / timed; [photo] file in files/own/. */
data class OwnEx(
    val id: String, val name: String, val primary: String, val secondary: List<String>, val gear: String,
    val kind: String, val photo: String?, val steps: String,
)

/** A quick-start activity the user added on Move. */
data class CustomActivity(val id: Long, val name: String, val emoji: String, val intensity: Int, val move: String)

/** A place with the equipment there (free-exercise-db equipment names). Blank name = built-in Home/Gym, shown translated. */
data class Place(val id: Long, val name: String, val equipment: Set<String>)

data class Routine(val id: Long, val name: String, val steps: List<Step>)

val DEFAULT_PLACES = listOf(Place(1, "", setOf("body")), Place(2, "", GEAR.toSet()))

// ---- JSON ----

fun stepJson(st: Step) = JSONObject().put("ex", st.exId).put("lo", st.repsLo).put("hi", st.repsHi).put("rest", st.restSec)
    .put("timed", st.timed).put("group", st.group ?: JSONObject.NULL).put("kind", st.kind)
    .put("sets", setsJson(st.sets)).put("pSets", setsJson(st.pSets)).put("together", st.together ?: JSONObject.NULL)

private fun setsJson(l: List<SetLog>) = JSONArray(l.map { JSONObject().put("r", it.reps).put("kg", it.kg).put("d", it.done).put("w", it.warm).apply { if (it.speed > 0) put("sp", it.speed); if (it.effort > 0) put("ef", it.effort); if (it.km > 0) put("km", it.km) } })
private fun parseSets(a: JSONArray?) = a?.let { (0 until it.length()).map { i -> it.getJSONObject(i).let { s -> SetLog(s.getInt("r"), s.optDouble("kg", 0.0), s.optBoolean("d", false), s.optBoolean("w", false), s.optDouble("sp", 0.0), s.optInt("ef", 0), s.optDouble("km", 0.0)) } } } ?: emptyList()

fun parseStep(o: JSONObject) = Step(
    o.getString("ex"),
    parseSets(o.optJSONArray("sets")),
    o.optInt("lo", 8), o.optInt("hi", 12), o.optInt("rest", 60),
    o.optBoolean("timed", false), if (!o.has("group") || o.isNull("group")) null else o.getInt("group"), o.optString("kind", "main"),
    parseSets(o.optJSONArray("pSets")), if (!o.has("together") || o.isNull("together")) null else o.getBoolean("together"),
)

fun steps(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { parseStep(a.getJSONObject(it)) }

fun workoutsJson(l: List<Workout>): JSONArray = JSONArray(l.map {
    JSONObject().put("id", it.id).put("start", it.start).put("end", it.end ?: JSONObject.NULL).put("activity", it.activity.name)
        .put("name", it.name).put("intensity", it.intensity).put("steps", JSONArray(it.steps.map(::stepJson)))
        .put("source", it.source).put("hcId", it.hcId ?: JSONObject.NULL).put("avgHr", it.avgHr ?: JSONObject.NULL)
        .put("maxHr", it.maxHr ?: JSONObject.NULL).put("current", it.current)
        .put("emoji", it.emoji).put("move", it.move ?: JSONObject.NULL).put("focus", it.focus ?: JSONObject.NULL)
        .put("planDay", it.planDay ?: JSONObject.NULL).put("parts", workoutsJson(it.parts)).put("place", it.place ?: JSONObject.NULL)
        .put("partner", it.partner ?: JSONObject.NULL).put("pTurn", it.pTurn).put("flights", it.flights).put("pFirst", it.pFirst).put("km", it.km)
})

fun parseWorkouts(a: JSONArray?): List<Workout> = if (a == null) emptyList() else (0 until a.length()).map { i ->
    val o = a.getJSONObject(i)
    fun optLong(k: String) = if (!o.has(k) || o.isNull(k)) null else o.getLong(k)
    fun optInt(k: String) = if (!o.has(k) || o.isNull(k)) null else o.getInt(k)
    Workout(
        o.getLong("id"), o.getLong("start"), optLong("end"),
        runCatching { Activity.valueOf(o.getString("activity")) }.getOrDefault(Activity.OTHER),
        o.optString("name", ""), o.optInt("intensity", 1), steps(o.optJSONArray("steps")), o.optString("source", "manual"),
        if (o.isNull("hcId")) null else o.optString("hcId").ifEmpty { null }, optInt("avgHr"), optInt("maxHr"), o.optInt("current", 0),
        o.optString("emoji", ""), if (o.isNull("move")) null else o.optString("move").ifEmpty { null },
        if (o.isNull("focus")) null else o.optString("focus").ifEmpty { null },
        optInt("planDay"), parseWorkouts(o.optJSONArray("parts")), optLong("place"), optLong("partner"), o.optBoolean("pTurn", false), o.optInt("flights"), o.optBoolean("pFirst", false), o.optDouble("km", 0.0),
    )
}

fun placesJson(l: List<Place>) = JSONArray(l.map { JSONObject().put("id", it.id).put("name", it.name).put("eq", JSONArray(it.equipment.toList())).put("v", 13) })
fun parsePlaces(a: JSONArray?) = if (a == null) DEFAULT_PLACES else (0 until a.length()).map { i ->
    val o = a.getJSONObject(i)
    val eq = migrateGear(o.optJSONArray("eq")?.let { e -> (0 until e.length()).map { e.getString(it) }.toSet() } ?: emptySet())
    Place(o.getLong("id"), o.optString("name", ""), if (o.optInt("v") < 13) addGear13(eq) else eq)
}

fun ownJson(l: List<OwnEx>) = JSONArray(l.map {
    JSONObject().put("id", it.id).put("name", it.name).put("primary", it.primary).put("secondary", JSONArray(it.secondary))
        .put("gear", it.gear).put("kind", it.kind).put("photo", it.photo ?: JSONObject.NULL).put("steps", it.steps)
})
fun parseOwn(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { i ->
    val o = a.getJSONObject(i)
    OwnEx(o.getString("id"), o.getString("name"), o.getString("primary"),
        o.optJSONArray("secondary")?.let { s -> (0 until s.length()).map { s.getString(it) } } ?: emptyList(),
        o.optString("gear", "body"), o.optString("kind", "compound"), if (o.isNull("photo")) null else o.optString("photo"), o.optString("steps", ""))
}

fun customJson(l: List<CustomActivity>) = JSONArray(l.map {
    JSONObject().put("id", it.id).put("name", it.name).put("emoji", it.emoji).put("intensity", it.intensity).put("move", it.move)
})
fun parseCustom(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { i ->
    val o = a.getJSONObject(i); CustomActivity(o.getLong("id"), o.getString("name"), o.optString("emoji", "⭐"), o.optInt("intensity", 1), o.optString("move", "JUMP"))
}

fun routinesJson(l: List<Routine>) = JSONArray(l.map { JSONObject().put("id", it.id).put("name", it.name).put("steps", JSONArray(it.steps.map(::stepJson))) })
fun parseRoutines(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { i ->
    val o = a.getJSONObject(i); Routine(o.getLong("id"), o.optString("name", ""), steps(o.optJSONArray("steps")))
}

fun stepsJson(m: Map<String, Int>) = JSONObject().apply { for ((k, v) in m) put(k, v) }
fun parseStepCounts(o: JSONObject?) = o?.keys()?.asSequence()?.associateWith { o.getInt(it) } ?: emptyMap()

fun weekJson(w: WeekPlan?) = if (w == null) JSONObject.NULL else JSONObject().put("monday", w.start)
    .put("items", JSONArray(w.items.map { JSONObject().put("day", it.day).put("focus", it.focus).put("steps", JSONArray(it.steps.map(::stepJson))) }))

fun parseWeek(o: JSONObject?) = o?.let {
    WeekPlan(it.getLong("monday"), it.optJSONArray("items")?.let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { x ->
        WeekItem(x.getInt("day"), x.getString("focus"), steps(x.optJSONArray("steps"))) } } } ?: emptyList())
}
