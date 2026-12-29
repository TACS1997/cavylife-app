package com.cavylife

import org.json.JSONArray
import org.json.JSONObject

enum class Goal { LOSE_WEIGHT, HEALTH, DISCIPLINE, MUSCLE }
enum class Experience { NEW, SOME, EXPERIENCED }
enum class Fur { GINGER, WHITE, BLACK_WHITE, TRICOLOUR, NELITO, OSCAR }

/** Guinea pig breeds, by their coat: short, rosettes, plush, long, curly, crowned, crested, hairless. */
enum class Breed(val hairy: Boolean = false) { AMERICAN, ABYSSINIAN(true), TEDDY(true), PERUVIAN(true), TEXEL(true), CORONET(true), CRESTED, SKINNY }
enum class DarkMode { SYSTEM, LIGHT, DARK }
enum class Palette { HAY, PASTEL, BOLD, OCEAN, FOREST, BERRY }
/** The colours of serious mode. */
enum class Calm { SLATE, NAVY, FOREST, WINE, SAND, MONO }

data class Profile(
    val mainGoal: Goal,
    val extraGoals: Set<Goal>,
    val heightCm: Int,
    val targetKg: Double?,
    val experience: Experience,
    val usualStartMin: Int, // minutes after midnight
    val cavyName: String,
    val fur: Fur,
)

/** end == null: still running. */
data class Fast(
    val id: Long, val start: Long, val end: Long?, val goalMin: Int,
    val hunger: Int? = null, val energy: Int? = null, val mood: Int? = null, val note: String = "",
)

data class Drink(val id: Long, val at: Long, val ml: Int)
data class Weight(val at: Long, val kg: Double, val source: String = "manual")
data class HungerTap(val at: Long, val fastId: Long)

/** A meal: [size] 0 snack, 1 meal, 2 big meal. */
data class Meal(val id: Long, val at: Long, val size: Int = 1, val note: String = "", val carbs: Int? = null, // carbs (g): diabetic mode
                val foods: List<FoodEntry> = emptyList(), // Food module: what was in it
                val kcal: Int? = null, // estimated kcal without foods (eating out)
                val out: Boolean = false) // eaten out

data class Notif(
    val startReminder: Boolean = true, val goalReached: Boolean = true, val stages: Boolean = true,
    val water: Boolean = true, val windowClosing: Boolean = true, val electrolytes: Boolean = true,
    val weigh: Boolean = true,
    // For a smartwatch (Notify for Mi Band etc. forward normal alerting notifications, not ongoing or grouped ones):
    val watchFast: Boolean = false, val watchRemind: Boolean = false, val watchRest: Boolean = false, val watchMilestones: Boolean = false,
    val weekly: Boolean = true, // Sunday evening week report
    val reading: Boolean = true, // no pages logged yet today (Settings.readRemindMin)
)

data class Settings(
    val maxFastMin: Int = 1200,
    val glassMl: Int = 250,
    val waterTargetMl: Int? = null, // null = 35 ml × kg
    val dark: DarkMode = DarkMode.SYSTEM,
    val notif: Notif = Notif(),
    val awakeFromMin: Int = 480,
    val awakeToMin: Int = 1320,
    val backupTree: String? = null,
    val lastBackupAt: Long = 0,
    val lastUpdateCheck: Long = 0,
    val countMe: Boolean = true, val counted: String = "", // the monthly count: on, and the last month counted ("2027-01")
    val palette: Palette = Palette.HAY,
    val autoAdjust: Boolean = true, // the coach may suggest a new goal (it always asks first)
    val coachHandled: Long = 0, // id of the newest finished fast the coach suggestion was answered for
    val lastIncreaseAt: Long = 0, // goal increases at most every 3 days
    val healthConnect: Boolean = false, // import weight from Health Connect
    val lastHcImport: Long = 0,
    val layout: Map<String, List<String>> = emptyMap(), // screen -> card ids in order, "-id" = hidden
    val stepGoal: Int = 8000,
    val stairsGoal: Int = 10, // flights a day
    val machineRestSec: Int = 30, // extra rest when the next exercise is a different one (moving to another machine)
    val showAllDrinks: Boolean = false,
    val serious: Boolean = false, // serious mode: no cavy, no animations, neutral words (gym in public)
    val calm: Calm = Calm.SLATE, // its colours
    val seriousAuto: Boolean = false, // serious mode turns on by itself while a workout runs
    val lastHcWorkouts: Long = 0,
    val lastPlace: Long = 1, // place of the last generated workout (swap uses its equipment)
    val daysPerWeek: Int? = null, // training days a week for the weekly plan; null = not asked yet
    val favs: Set<String> = emptySet(), // exercise ids picked more often
    val hidden: Set<String> = emptySet(), // exercise ids never suggested
    val quick: List<String> = emptyList(), // Move quick buttons in order ("WALK", "c:<id>"; "-" = hidden); empty = defaults
    val trainDays: Set<Int> = emptySet(), // weekdays for the weekly plan, 1 = Monday
    val exWeights: Map<String, Double> = emptyMap(), // last weight the user set per exercise
    val speeds: Map<String, Double> = emptyMap(), // last treadmill speed (km/h) the user set per exercise
    val exNotes: Map<String, String> = emptyMap(), // a note per exercise (seat height, grip...)
    val exRest: Map<String, Int> = emptyMap(), // rest (s) per exercise, once changed on the rest card
    val exStack: Map<String, Int> = emptyMap(), // machine weight stack per exercise: 0 none, 10 or 15 lb plates (unset = default, see stackOf)
    val split: String? = null, // SplitKind name for the week; null = by number of days
    val defMinutes: Int = 45, val defWarmup: Boolean = true, val defCooldown: Boolean = false, val defSupersets: Boolean = false,
    val restScale: Double = 1.0, // 0.75 shorter, 1 normal, 1.25 longer
    val restSound: Boolean = true, val restVibrate: Boolean = true, val workoutNotif: Boolean = true, val screenOnWorkout: Boolean = true,
    val lb: Boolean = false, // exercise weights shown in pounds (stored in kg)
    val wStep: Double = 2.5, // − / + step for set weights, in the shown unit (used whole, see wholeStep)
    val wheel: Boolean = false, // tapping a set number opens a wheel instead of a keypad
    val restTone: Int = 0, // 0 beep, 1 double beep, 2 cavy wheek, 3 phone sound
    val restVolume: Int = 80, // % of the media volume for rest sounds
    val tama: TamaSet = TamaSet(), // Tamagotchi mode: on/off, look, icons, game carrots
    val homeDial: Boolean = false, // Home opens on the 24 h dial instead of the fasting ring
    val cavySounds: Boolean = true, // wheeks, chatter, purr (never when the phone is on silent)
    val tints: Map<String, Int> = emptyMap(), // wardrobe item id -> its chosen main colour
    val restWarn: Boolean = false, // 3-2-1 ticks before the rest ends
    val mainSwipe: Boolean = false, // swipe between the main tabs
    val vip: Boolean = false, // easter egg: every wardrobe item unlocked
    val cavyFx: Set<String> = CAVY_FX.toSet(), // 3D looks switched on: shade, shadow, shine, tilt, moves
    val eatNotif: Boolean = true, // ongoing eating-window notification
    val modulesOff: Set<String> = emptySet(), // Module names switched off (all on by default)
    val modulesOn: Set<String> = emptySet(), // opt-in modules switched on (Module.optIn, e.g. diabetic mode)
    // Diabetic mode (docs/diabetes-safety.md): type 0 = not answered yet, 1, 2 (also prediabetes)
    val diabType: Int = 0, val diabMeds: Set<String> = emptySet(), // "insulin", "sulfonylurea", "sglt2"
    val diabCapMin: Int = 0, // longest fast while diabetic mode is on; 0 = by type (24 h / 36 h)
    val diabPrompts: Set<String> = setOf("fast"), // ask for a reading: "fast" start/end, "workout" before/after, "meal" 2 h after
    val glucoseHc: Boolean = false, // also read blood glucose from Health Connect
    val mainPartner: Long? = null, // couples: the partner on the Main partner card
    val myName: String = "", // two phones: the name shown on the partner's phone
    val myUid: String = "", // two phones: this phone's id (made on first connect)
    val levelSeen: Int = 0, // cavy level already celebrated (0: not yet known, set quietly)
    val recapSeen: Long = 0, // epoch day of the Monday whose weekly recap was shown
    val levelSwaps: Map<String, String> = emptyMap(), // level gift already bought -> the free item picked instead
    val maker: CavyMaker = CavyMaker(), // Make your cavy: breed, own colours, eyes, ears, nose, size
    val prevFur: Fur? = null, // the coat worn before a VIP coat, to go back to when VIP turns off
    val pokes: Int = 0, val openDays: Int = 0, val lastOpen: String = "", val notesSeen: Int = 0, val tried: Set<String> = emptySet(), val shares: Int = 0, // fun badges
    val readGoal: Int = 20, val readRemindMin: Int = 21 * 60, // reading: pages a day, reminder time
    val hints: Boolean = true, val hintAt: Long = 0, val hintSeen: Map<String, Long> = emptyMap(), // popups with ideas: on, last one, when each was shown (Long.MAX_VALUE = never again)
)

val CAVY_FX = listOf("shade", "shadow", "shine", "tilt", "moves")

/** Make your cavy. Colours are ARGB; null = from the coat. [eyes] 0 black, 1 brown, 2 ruby. [size] 0 slim .. 4 chubby, -1 = from BMI. */
data class CavyMaker(
    val breed: Breed = Breed.AMERICAN, val base: Int? = null, val patch: Int? = null, val patch2: Int? = null,
    val eyes: Int = 0, val earL: Int? = null, val earR: Int? = null, val nose: Int? = null, val size: Int = -1,
    val earShape: Int = 0, val earSize: Int = 1, val noseSize: Int = 1, // shape 0 round, 1 pointy, 2 long; sizes 0..2
    val earPos: Int = 0, val flopRight: Boolean = false, // position 0 up, 1 one up and one down ([flopRight] picks which), 2 floppy
) {
    fun json(): JSONObject = JSONObject().put("breed", breed.name).put("base", base ?: NULL).put("patch", patch ?: NULL).put("patch2", patch2 ?: NULL)
        .put("eyes", eyes).put("earL", earL ?: NULL).put("earR", earR ?: NULL).put("nose", nose ?: NULL).put("size", size)
        .put("earShape", earShape).put("earSize", earSize).put("noseSize", noseSize).put("earPos", earPos).put("flopRight", flopRight)
    companion object {
        private fun JSONObject.col(k: String) = if (isNull(k) || !has(k)) null else getInt(k)
        fun from(o: JSONObject?): CavyMaker {
            if (o == null) return CavyMaker()
            val shape = o.optInt("earShape", 0) // 1.9 kept positions in the shape (3 one up one down, 4 floppy)
            return CavyMaker(runCatching { Breed.valueOf(o.getString("breed")) }.getOrDefault(Breed.AMERICAN),
                o.col("base"), o.col("patch"), o.col("patch2"), o.optInt("eyes", 0), o.col("earL") ?: o.col("ear"), o.col("earR") ?: o.col("ear"),
                o.col("nose"), o.optInt("size", -1), if (shape > 2) 0 else shape, o.optInt("earSize", 1), o.optInt("noseSize", 1),
                if (shape > 2) shape - 2 else o.optInt("earPos", 0), o.optBoolean("flopRight", false))
        }
    }
}

data class AppState(
    val profile: Profile? = null, // null = onboarding not done
    val healthNoteSeen: Boolean = false,
    val goalMin: Int = 720,
    val fasts: List<Fast> = emptyList(),
    val drinks: List<Drink> = emptyList(),
    val books: List<Book> = emptyList(), val reads: List<ReadLog> = emptyList(),
    val cravings: List<Craving> = emptyList(),
    val shop: ShopState = ShopState(), // shopping list, past shops
    val habits: HabitState = HabitState(),
    val tasks: TaskState = TaskState(),
    val notes: NoteState = NoteState(),
    val pcSeen: Long = 0, // the last change made on the PC page that is already in here
    val weights: List<Weight> = emptyList(),
    val hunger: List<HungerTap> = emptyList(),
    val settings: Settings = Settings(),
    val workouts: List<Workout> = emptyList(),
    val places: List<Place> = DEFAULT_PLACES,
    val routines: List<Routine> = emptyList(),
    val stepCounts: Map<String, Int> = emptyMap(), // ISO date -> steps (Health Connect)
    val restUntil: Long = 0, // rest timer of the running workout ends here
    val ownExercises: List<OwnEx> = emptyList(),
    val customActivities: List<CustomActivity> = emptyList(),
    val week: WeekPlan? = null,
    val makerDraft: String? = null, // the workout maker's answers (JSON), so leaving and coming back keeps them
    val meals: List<Meal> = emptyList(),
    val owned: Set<String> = emptySet(), // wardrobe items bought with coins
    val wear: Map<String, String> = emptyMap(), // Slot name → item id worn
    val badgeDates: Map<String, Long> = emptyMap(), // badge id → when it was first seen earned
    val coinsSeen: Int = 0, // coins earned already shown in a "+N 🥕" popup
    val boughtAt: Map<String, Long> = emptyMap(), // item id → when it was bought (carrot history)
    val exPhotos: Map<String, String> = emptyMap(), // exercise id → your own photo of it (files/own/..., never shared)
    val toilet: List<Toilet> = emptyList(), // pee and poop log
    val sleeps: List<Sleep> = emptyList(), // sleep sessions from Health Connect, last 120 days
    val sleepRatings: Map<String, Int> = emptyMap(), // wake-up date (ISO) -> how you slept, 1-5
    val meds: List<Med> = emptyList(), // medicine module
    val glucose: List<Glucose> = emptyList(), // diabetic mode readings
    val heart: Map<String, HeartDay> = emptyMap(), // Heart & stress module: per day (yyyy-mm-dd), from Health Connect
    val measures: List<Measure> = emptyList(), // body measurements (cm)
    val comps: List<BodyComp> = emptyList(), // body composition (smart scale: Renpho screenshot or Health Connect), see BodyComp.kt
    val ketones: List<Ketone> = emptyList(), // blood ketone readings, see Ketones.kt
    val doseLogs: List<DoseLog> = emptyList(),
    val snoozed: Map<String, Long> = emptyMap(), // "medId@due" -> remind again at
    val hcGone: Set<String> = emptySet(), // Health Connect sessions deleted or joined here: never imported again
    val noJoin: Set<Long> = emptySet(), // workout ids whose "join with the one before?" was answered No
    val keepDupes: Set<Long> = emptySet(), // identical entries the user chose to keep
    val partners: List<Partner> = emptyList(), // people to train with on this phone (couples workouts)
    val coinKeys: Set<String>? = null, // carrot ledger lines already shown (null = before 1.1: all count as seen)
    val food: FoodState = FoodState(), // Food module: setup, your foods, recipes, recent
) {
    val activeFast: Fast? get() = fasts.lastOrNull { it.end == null }
    val activeWorkout: Workout? get() = workouts.lastOrNull { it.end == null }
}

// ---- JSON (missing fields fall back to defaults, so later versions can add fields) ----

private val NULL = JSONObject.NULL
private fun JSONObject.intOrNull(k: String) = if (!has(k) || isNull(k)) null else getInt(k)
private fun JSONObject.longOrNull(k: String) = if (!has(k) || isNull(k)) null else getLong(k)
private fun JSONObject.doubleOrNull(k: String) = if (!has(k) || isNull(k)) null else getDouble(k)
private fun JSONObject.strOrNull(k: String) = if (!has(k) || isNull(k)) null else getString(k)
private fun JSONObject.strings(k: String) = optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
private fun JSONArray?.objs() = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

fun AppState.toJson(): String {
    val p = profile?.let {
        JSONObject().put("mainGoal", it.mainGoal.name).put("extraGoals", JSONArray(it.extraGoals.map { g -> g.name }))
            .put("heightCm", it.heightCm).put("targetKg", it.targetKg ?: NULL).put("experience", it.experience.name)
            .put("usualStartMin", it.usualStartMin).put("cavyName", it.cavyName).put("fur", it.fur.name)
    }
    val n = settings.notif
    val st = settings
    return JSONObject()
        .put("version", 1)
        .put("profile", p ?: NULL)
        .put("healthNoteSeen", healthNoteSeen)
        .put("goalMin", goalMin)
        .put("fasts", JSONArray(fasts.map {
            JSONObject().put("id", it.id).put("start", it.start).put("end", it.end ?: NULL).put("goalMin", it.goalMin)
                .put("hunger", it.hunger ?: NULL).put("energy", it.energy ?: NULL).put("mood", it.mood ?: NULL).put("note", it.note)
        }))
        .put("drinks", JSONArray(drinks.map { JSONObject().put("id", it.id).put("at", it.at).put("ml", it.ml) }))
        .put("books", JSONArray(books.map { JSONObject().put("id", it.id).put("title", it.title).put("author", it.author).put("pages", it.pages ?: NULL).put("start", it.start).put("done", it.done ?: NULL) }))
        .put("reads", JSONArray(reads.map { JSONObject().put("id", it.id).put("at", it.at).put("book", it.book).put("pages", it.pages) }))
        .put("cravings", JSONArray(cravings.map { JSONObject().put("id", it.id).put("at", it.at).put("sweet", it.sweet).put("ate", it.ate) }))
        .put("weights", JSONArray(weights.map { JSONObject().put("at", it.at).put("kg", it.kg).put("source", it.source) }))
        .put("workouts", workoutsJson(workouts)).put("places", placesJson(places)).put("routines", routinesJson(routines)).put("partners", partnersJson(partners))
        .put("stepCounts", stepsJson(stepCounts)).put("restUntil", restUntil)
        .put("ownExercises", ownJson(ownExercises)).put("customActivities", customJson(customActivities))
        .put("week", weekJson(week)).put("makerDraft", makerDraft ?: NULL)
        .put("owned", JSONArray(owned.toList())).put("wear", JSONObject(wear)).put("badgeDates", JSONObject(badgeDates)).put("coinsSeen", coinsSeen)
        .put("toilet", JSONArray(toilet.map { JSONArray(listOf(it.id, it.at, it.poop, it.v)) })).put("boughtAt", JSONObject(boughtAt)).put("exPhotos", JSONObject(exPhotos)).put("sleeps", JSONArray(sleeps.map { JSONArray(listOf(it.start, it.end, it.deep, it.rem, it.light, it.awake, it.src)) })).put("sleepRatings", JSONObject(sleepRatings)).put("meds", JSONArray(meds.map { m -> JSONObject().put("id", m.id).put("name", m.name).put("dose", m.dose).put("times", JSONArray(m.times))
            .put("days", JSONArray(m.days.toList())).put("food", m.food).put("pills", m.pills ?: NULL).put("perDose", m.perDose).put("since", m.since).put("insulin", m.insulin).put("optional", m.optional) }))
        .put("doseLogs", JSONArray(doseLogs.map { JSONArray(listOf(it.medId, it.due, it.at, it.taken)) })).put("snoozed", JSONObject(snoozed)).put("hcGone", JSONArray(hcGone.toList())).put("noJoin", JSONArray(noJoin.toList())).put("keepDupes", JSONArray(keepDupes.toList())).put("coinKeys", coinKeys?.let { JSONArray(it.toList()) } ?: NULL)
        .put("meals", JSONArray(meals.map { JSONObject().put("id", it.id).put("at", it.at).put("size", it.size).put("note", it.note).put("carbs", it.carbs ?: NULL)
            .apply { if (it.foods.isNotEmpty()) put("foods", JSONArray(it.foods.map { e -> e.json() })); if (it.kcal != null) put("kcal", it.kcal); if (it.out) put("out", true) } }))
        .put("food", food.json()).put("shop", shop.json()).put("habits", habits.json()).put("tasks", tasks.json()).put("notes", notes.json()).put("pcSeen", pcSeen)
        .put("measures", JSONArray(measures.map { JSONObject().put("id", it.id).put("at", it.at).put("p", it.part).put("cm", it.cm) }))
        .put("ketones", JSONArray(ketones.map { JSONObject().put("at", it.at).put("mmol", it.mmol) }))
        .put("comps", JSONArray(comps.map { JSONObject().put("at", it.at).put("src", it.source).put("v", JSONObject(it.v)) }))
        .put("heart", JSONObject().apply { for ((k, d) in heart) put(k, JSONObject().put("b", JSONArray(d.b)).put("rest", d.rest ?: NULL).put("hrv", d.hrv ?: NULL)) })
        .put("glucose", JSONArray(glucose.map { JSONObject().put("id", it.id).put("at", it.at).put("mg", it.mgdl).put("ket", it.ketones ?: NULL).put("tag", it.tag).put("src", it.source) }))
        .put("hunger", JSONArray(hunger.map { JSONObject().put("at", it.at).put("fastId", it.fastId) }))
        .put("settings", JSONObject()
            .put("maxFastMin", st.maxFastMin).put("glassMl", st.glassMl).put("waterTargetMl", st.waterTargetMl ?: NULL)
            .put("dark", st.dark.name).put("awakeFromMin", st.awakeFromMin).put("awakeToMin", st.awakeToMin)
            .put("backupTree", st.backupTree ?: NULL).put("lastBackupAt", st.lastBackupAt).put("lastUpdateCheck", st.lastUpdateCheck).put("countMe", st.countMe).put("counted", st.counted)
            .put("palette", st.palette.name).put("autoAdjust", st.autoAdjust)
            .put("coachHandled", st.coachHandled).put("lastIncreaseAt", st.lastIncreaseAt)
            .put("healthConnect", st.healthConnect).put("lastHcImport", st.lastHcImport)
            .put("layout", JSONObject().apply { for ((k, v) in st.layout) put(k, JSONArray(v)) })
            .put("stepGoal", st.stepGoal).put("stairsGoal", st.stairsGoal).put("machineRestSec", st.machineRestSec).put("showAllDrinks", st.showAllDrinks).put("serious", st.serious).put("calm", st.calm.name).put("seriousAuto", st.seriousAuto).put("lastHcWorkouts", st.lastHcWorkouts).put("lastPlace", st.lastPlace)
            .put("daysPerWeek", st.daysPerWeek ?: NULL).put("favs", JSONArray(st.favs.toList())).put("hidden", JSONArray(st.hidden.toList()))
            .put("quick", JSONArray(st.quick)).put("trainDays", JSONArray(st.trainDays.sorted()))
            .put("exWeights", JSONObject().apply { for ((k, v) in st.exWeights) put(k, v) })
            .put("speeds", JSONObject().apply { for ((k, v) in st.speeds) put(k, v) })
            .put("exNotes", JSONObject().apply { for ((k, v) in st.exNotes) put(k, v) })
            .put("exRest", JSONObject().apply { for ((k, v) in st.exRest) put(k, v) })
            .put("exStack", JSONObject().apply { for ((k, v) in st.exStack) put(k, v) })
            .put("split", st.split ?: NULL).put("defMinutes", st.defMinutes).put("defWarmup", st.defWarmup).put("defCooldown", st.defCooldown)
            .put("defSupersets", st.defSupersets).put("restScale", st.restScale).put("restSound", st.restSound).put("restVibrate", st.restVibrate)
            .put("workoutNotif", st.workoutNotif).put("screenOnWorkout", st.screenOnWorkout).put("lb", st.lb).put("wStep", st.wStep).put("wheel", st.wheel)
            .put("restTone", st.restTone).put("restVolume", st.restVolume).put("cavySounds", st.cavySounds).put("homeDial", st.homeDial).put("tama", st.tama.json()).put("tints", JSONObject().apply { for ((k, v) in st.tints) put(k, v) }).put("restWarn", st.restWarn).put("mainSwipe", st.mainSwipe)
            .put("vip", st.vip).put("cavyFx", JSONArray(st.cavyFx.toList())).put("eatNotif", st.eatNotif).put("modulesOff", JSONArray(st.modulesOff.toList())).put("modulesOn", JSONArray(st.modulesOn.toList())).put("diabType", st.diabType).put("diabMeds", JSONArray(st.diabMeds.toList())).put("diabCapMin", st.diabCapMin).put("diabPrompts", JSONArray(st.diabPrompts.toList())).put("glucoseHc", st.glucoseHc).put("mainPartner", st.mainPartner ?: NULL).put("myName", st.myName).put("myUid", st.myUid).put("levelSeen", st.levelSeen).put("recapSeen", st.recapSeen).put("levelSwaps", JSONObject(st.levelSwaps))
            .put("maker", st.maker.json()).put("prevFur", st.prevFur?.name ?: NULL).put("pokes", st.pokes).put("openDays", st.openDays).put("lastOpen", st.lastOpen).put("notesSeen", st.notesSeen)
            .put("tried", JSONArray(st.tried.toList())).put("shares", st.shares).put("readGoal", st.readGoal).put("readRemindMin", st.readRemindMin)
            .put("hints", st.hints).put("hintAt", st.hintAt).put("hintSeen", JSONObject(st.hintSeen))
            .put("notif", JSONObject().put("startReminder", n.startReminder).put("goalReached", n.goalReached)
                .put("stages", n.stages).put("water", n.water).put("windowClosing", n.windowClosing).put("electrolytes", n.electrolytes).put("weigh", n.weigh)
                .put("watchFast", n.watchFast).put("watchRemind", n.watchRemind).put("watchRest", n.watchRest).put("watchMilestones", n.watchMilestones).put("weekly", n.weekly).put("reading", n.reading)))
        .toString()
}

/** Throws on JSON that doesn't parse. */
fun parseState(json: String): AppState = uniqueIds(parseRaw(json))

private fun parseRaw(json: String): AppState {
    val o = JSONObject(json)
    val d = AppState()
    val ds = Settings()
    val dn = Notif()
    val s = o.optJSONObject("settings") ?: JSONObject()
    val n = s.optJSONObject("notif") ?: JSONObject()
    return AppState(
        profile = o.optJSONObject("profile")?.let {
            Profile(
                Goal.valueOf(it.getString("mainGoal")),
                it.optJSONArray("extraGoals")?.let { a -> (0 until a.length()).map { i -> Goal.valueOf(a.getString(i)) }.toSet() } ?: emptySet(),
                it.getInt("heightCm"), it.doubleOrNull("targetKg"), Experience.valueOf(it.getString("experience")),
                it.getInt("usualStartMin"), it.getString("cavyName"), Fur.valueOf(it.getString("fur")),
            )
        },
        healthNoteSeen = o.optBoolean("healthNoteSeen", d.healthNoteSeen),
        goalMin = o.optInt("goalMin", d.goalMin),
        fasts = o.optJSONArray("fasts").objs().map {
            Fast(it.getLong("id"), it.getLong("start"), it.longOrNull("end"), it.getInt("goalMin"),
                it.intOrNull("hunger"), it.intOrNull("energy"), it.intOrNull("mood"), it.optString("note", ""))
        },
        drinks = o.optJSONArray("drinks").objs().map { Drink(it.getLong("id"), it.getLong("at"), it.getInt("ml")) },
        books = o.optJSONArray("books").objs().map { Book(it.getLong("id"), it.getString("title"), it.optString("author", ""), it.intOrNull("pages"), it.optInt("start"), it.longOrNull("done")) },
        reads = o.optJSONArray("reads").objs().map { ReadLog(it.getLong("id"), it.getLong("at"), it.getLong("book"), it.getInt("pages")) },
        cravings = o.optJSONArray("cravings").objs().map { Craving(it.getLong("id"), it.getLong("at"), it.getBoolean("sweet"), it.getBoolean("ate")) },
        weights = o.optJSONArray("weights").objs().map { Weight(it.getLong("at"), it.getDouble("kg"), it.optString("source", "manual")) },
        hunger = o.optJSONArray("hunger").objs().map { HungerTap(it.getLong("at"), it.getLong("fastId")) },
        settings = Settings(
            maxFastMin = s.optInt("maxFastMin", ds.maxFastMin),
            glassMl = s.optInt("glassMl", ds.glassMl),
            waterTargetMl = s.intOrNull("waterTargetMl"),
            dark = s.strOrNull("dark")?.let { DarkMode.valueOf(it) } ?: ds.dark,
            notif = Notif(
                n.optBoolean("startReminder", dn.startReminder), n.optBoolean("goalReached", dn.goalReached),
                n.optBoolean("stages", dn.stages), n.optBoolean("water", dn.water),
                n.optBoolean("windowClosing", dn.windowClosing), n.optBoolean("electrolytes", dn.electrolytes),
                n.optBoolean("weigh", dn.weigh),
                n.optBoolean("watchFast"), n.optBoolean("watchRemind"), n.optBoolean("watchRest"), n.optBoolean("watchMilestones"),
                n.optBoolean("weekly", dn.weekly), n.optBoolean("reading", dn.reading),
            ),
            awakeFromMin = s.optInt("awakeFromMin", ds.awakeFromMin),
            awakeToMin = s.optInt("awakeToMin", ds.awakeToMin),
            backupTree = s.strOrNull("backupTree"),
            lastBackupAt = s.optLong("lastBackupAt", ds.lastBackupAt),
            lastUpdateCheck = s.optLong("lastUpdateCheck", ds.lastUpdateCheck),
            countMe = s.optBoolean("countMe", ds.countMe), counted = s.optString("counted", ds.counted),
            palette = s.strOrNull("palette")?.let { runCatching { Palette.valueOf(it) }.getOrNull() } ?: ds.palette,
            autoAdjust = s.optBoolean("autoAdjust", ds.autoAdjust),
            coachHandled = s.optLong("coachHandled", ds.coachHandled),
            lastIncreaseAt = s.optLong("lastIncreaseAt", ds.lastIncreaseAt),
            healthConnect = s.optBoolean("healthConnect", ds.healthConnect),
            lastHcImport = s.optLong("lastHcImport", ds.lastHcImport),
            layout = s.optJSONObject("layout")?.let { o -> o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } } } } ?: ds.layout,
            stepGoal = s.optInt("stepGoal", ds.stepGoal), stairsGoal = s.optInt("stairsGoal", ds.stairsGoal), machineRestSec = s.optInt("machineRestSec", ds.machineRestSec),
            showAllDrinks = s.optBoolean("showAllDrinks", ds.showAllDrinks),
            serious = s.optBoolean("serious", ds.serious), calm = s.strOrNull("calm")?.let { runCatching { Calm.valueOf(it) }.getOrNull() } ?: ds.calm, seriousAuto = s.optBoolean("seriousAuto", ds.seriousAuto),
            lastHcWorkouts = s.optLong("lastHcWorkouts", ds.lastHcWorkouts),
            lastPlace = s.optLong("lastPlace", ds.lastPlace),
            daysPerWeek = s.intOrNull("daysPerWeek"),
            favs = s.strings("favs").toSet(), hidden = s.strings("hidden").toSet(), quick = s.strings("quick"),
            trainDays = s.optJSONArray("trainDays")?.let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() } ?: emptySet(),
            exWeights = s.optJSONObject("exWeights")?.let { w -> w.keys().asSequence().associateWith { w.getDouble(it) } } ?: emptyMap(),
            speeds = s.optJSONObject("speeds")?.let { w -> w.keys().asSequence().associateWith { w.getDouble(it) } } ?: emptyMap(),
            exNotes = s.optJSONObject("exNotes")?.let { w -> w.keys().asSequence().associateWith { w.getString(it) } } ?: emptyMap(),
            exRest = s.optJSONObject("exRest")?.let { w -> w.keys().asSequence().associateWith { w.getInt(it) } } ?: emptyMap(),
            exStack = s.optJSONObject("exStack")?.let { w -> w.keys().asSequence().associateWith { w.getInt(it) } } ?: emptyMap(),
            split = if (s.isNull("split")) null else s.optString("split").ifEmpty { null },
            defMinutes = s.optInt("defMinutes", ds.defMinutes), defWarmup = s.optBoolean("defWarmup", ds.defWarmup),
            defCooldown = s.optBoolean("defCooldown", ds.defCooldown), defSupersets = s.optBoolean("defSupersets", ds.defSupersets),
            restScale = s.optDouble("restScale", ds.restScale), restSound = s.optBoolean("restSound", ds.restSound),
            restVibrate = s.optBoolean("restVibrate", ds.restVibrate), workoutNotif = s.optBoolean("workoutNotif", ds.workoutNotif), screenOnWorkout = s.optBoolean("screenOnWorkout", ds.screenOnWorkout), lb = s.optBoolean("lb", ds.lb),
            wStep = s.optDouble("wStep", ds.wStep), wheel = s.optBoolean("wheel", ds.wheel), restTone = s.optInt("restTone", ds.restTone), restVolume = s.optInt("restVolume", ds.restVolume), cavySounds = s.optBoolean("cavySounds", ds.cavySounds), homeDial = s.optBoolean("homeDial", ds.homeDial), tama = TamaSet.from(s.optJSONObject("tama")),
            tints = s.optJSONObject("tints")?.let { w -> w.keys().asSequence().associateWith { w.getInt(it) } } ?: emptyMap(),
            restWarn = s.optBoolean("restWarn", ds.restWarn), mainSwipe = s.optBoolean("mainSwipe", ds.mainSwipe),
            vip = s.optBoolean("vip", false), cavyFx = if (s.has("cavyFx")) s.strings("cavyFx").toSet() else ds.cavyFx, eatNotif = s.optBoolean("eatNotif", true), modulesOff = if (s.has("modulesOff")) s.strings("modulesOff").toSet() else emptySet(), modulesOn = s.strings("modulesOn").toSet(), diabType = s.optInt("diabType"), diabMeds = s.strings("diabMeds").toSet(), diabCapMin = s.optInt("diabCapMin"), diabPrompts = if (s.has("diabPrompts")) s.strings("diabPrompts").toSet() else ds.diabPrompts, glucoseHc = s.optBoolean("glucoseHc", false), mainPartner = if (s.isNull("mainPartner") || !s.has("mainPartner")) null else s.getLong("mainPartner"), myName = s.optString("myName", ""), myUid = s.optString("myUid", ""), levelSeen = s.optInt("levelSeen"), recapSeen = s.optLong("recapSeen"), levelSwaps = s.optJSONObject("levelSwaps")?.let { r -> r.keys().asSequence().associateWith { r.getString(it) } } ?: emptyMap(),
            maker = CavyMaker.from(s.optJSONObject("maker")), prevFur = s.optString("prevFur").let { f -> Fur.entries.firstOrNull { it.name == f } },
            pokes = s.optInt("pokes"), openDays = s.optInt("openDays"), lastOpen = s.optString("lastOpen"), notesSeen = s.optInt("notesSeen"), tried = s.strings("tried").toSet(), shares = s.optInt("shares"),
            readGoal = s.optInt("readGoal", ds.readGoal).coerceAtLeast(1), readRemindMin = s.optInt("readRemindMin", ds.readRemindMin),
            hints = s.optBoolean("hints", ds.hints), hintAt = s.optLong("hintAt"), hintSeen = s.optJSONObject("hintSeen")?.let { m -> m.keys().asSequence().associateWith { m.getLong(it) } } ?: emptyMap(),
        ),
        workouts = parseWorkouts(o.optJSONArray("workouts")),
        places = parsePlaces(o.optJSONArray("places")),
        routines = parseRoutines(o.optJSONArray("routines")),
        partners = parsePartners(o.optJSONArray("partners")),
        stepCounts = parseStepCounts(o.optJSONObject("stepCounts")),
        restUntil = o.optLong("restUntil", 0),
        ownExercises = parseOwn(o.optJSONArray("ownExercises")),
        customActivities = parseCustom(o.optJSONArray("customActivities")),
        week = parseWeek(o.optJSONObject("week")),
        makerDraft = o.strOrNull("makerDraft"),
        owned = o.strings("owned").toSet(),
        wear = o.optJSONObject("wear")?.let { w -> w.keys().asSequence().associateWith { w.getString(it) } } ?: emptyMap(),
        badgeDates = o.optJSONObject("badgeDates")?.let { w -> w.keys().asSequence().associateWith { w.getLong(it) } } ?: emptyMap(),
        coinsSeen = o.optInt("coinsSeen", 0),
        boughtAt = o.optJSONObject("boughtAt")?.let { w -> w.keys().asSequence().associateWith { w.getLong(it) } } ?: emptyMap(),
        toilet = o.optJSONArray("toilet")?.let { a -> (0 until a.length()).map { a.getJSONArray(it).let { x -> Toilet(x.getLong(0), x.getLong(1), x.getBoolean(2), x.optInt(3)) } } } ?: emptyList(),
        sleeps = o.optJSONArray("sleeps")?.let { a -> (0 until a.length()).map { a.getJSONArray(it).let { x -> Sleep(x.getLong(0), x.getLong(1), x.optInt(2, -1), x.optInt(3, -1), x.optInt(4, -1), x.optInt(5, -1), x.optInt(6, 0)) } } } ?: emptyList(),
        sleepRatings = o.optJSONObject("sleepRatings")?.let { r -> r.keys().asSequence().associateWith { r.getInt(it) } } ?: emptyMap(),
        meds = o.optJSONArray("meds")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).let { m ->
            Med(m.getLong("id"), m.getString("name"), m.optString("dose"), m.optJSONArray("times")?.let { x -> (0 until x.length()).map { x.getInt(it) } } ?: emptyList(),
                m.optJSONArray("days")?.let { x -> (0 until x.length()).map { x.getInt(it) }.toSet() } ?: emptySet(),
                m.optInt("food", 0), m.intOrNull("pills"), m.optInt("perDose", 1), m.optLong("since", 0), m.optBoolean("insulin", false), m.optBoolean("optional", false))
        } } } ?: emptyList(),
        doseLogs = o.optJSONArray("doseLogs")?.let { a -> (0 until a.length()).map { a.getJSONArray(it).let { x -> DoseLog(x.getLong(0), x.getLong(1), x.getLong(2), x.getBoolean(3)) } } } ?: emptyList(),
        snoozed = o.optJSONObject("snoozed")?.let { r -> r.keys().asSequence().associateWith { r.getLong(it) } } ?: emptyMap(),
        exPhotos = o.optJSONObject("exPhotos")?.let { w -> w.keys().asSequence().associateWith { w.getString(it) } } ?: emptyMap(),
        hcGone = o.strings("hcGone").toSet(),
        keepDupes = o.optJSONArray("keepDupes")?.let { a -> (0 until a.length()).map { a.getLong(it) }.toSet() } ?: emptySet(),
        coinKeys = if (o.has("coinKeys") && !o.isNull("coinKeys")) o.strings("coinKeys").toSet() else null,
        noJoin = o.optJSONArray("noJoin")?.let { a -> (0 until a.length()).map { a.getLong(it) }.toSet() } ?: emptySet(),
        meals = o.optJSONArray("meals").objs().map { Meal(it.getLong("id"), it.getLong("at"), it.optInt("size", 1), it.optString("note", ""), it.intOrNull("carbs"),
            it.optJSONArray("foods")?.let { a -> (0 until a.length()).map { i -> entryFrom(a.getJSONArray(i)) } } ?: emptyList(), it.intOrNull("kcal"), it.optBoolean("out", false)) },
        food = parseFoodState(o.optJSONObject("food")), shop = parseShop(o.optJSONObject("shop")), habits = parseHabits(o.optJSONObject("habits")), tasks = parseTasks(o.optJSONObject("tasks")), notes = parseNotes(o.optJSONObject("notes")), pcSeen = o.optLong("pcSeen"),
        measures = o.optJSONArray("measures").objs().map { Measure(it.getLong("id"), it.getLong("at"), it.getString("p"), it.getDouble("cm")) },
        ketones = o.optJSONArray("ketones").objs().map { Ketone(it.getLong("at"), it.getDouble("mmol")) },
        comps = o.optJSONArray("comps").objs().map { c -> val v = c.getJSONObject("v")
            BodyComp(c.getLong("at"), v.keys().asSequence().associateWith { v.getDouble(it) }, c.optString("src", "manual")) },
        heart = o.optJSONObject("heart")?.let { h -> h.keys().asSequence().associateWith { k -> h.getJSONObject(k).let { d ->
            HeartDay(d.getJSONArray("b").let { a -> List(a.length()) { a.getInt(it) } }, if (d.isNull("rest")) null else d.getInt("rest"), if (d.isNull("hrv")) null else d.getDouble("hrv")) } } } ?: emptyMap(),
        glucose = o.optJSONArray("glucose").objs().map { Glucose(it.getLong("id"), it.getLong("at"), it.getInt("mg"), if (it.isNull("ket") || !it.has("ket")) null else it.getDouble("ket"), it.optString("tag"), it.optString("src", "manual")) },
    )
}
