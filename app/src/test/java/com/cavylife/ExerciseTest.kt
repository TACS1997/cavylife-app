package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import kotlin.random.Random

class ExerciseTest {
    private val zone = ZoneId.of("Europe/Lisbon")

    private fun ex(id: String, eq: String, primary: String, mech: String? = "compound", force: String? = "push", cat: String = "strength",
                   level: String = "beginner", secondary: List<String> = emptyList(), name: String = id) =
        Ex(id, name, force, level, mech, eq, listOf(primary), secondary, listOf("Do it."), cat, listOf("$id/0.jpg", "$id/1.jpg"))

    private val db = listOf(
        ex("Push-Up", "body only", "chest", secondary = listOf("triceps")),
        ex("Bench", "barbell", "chest", name = "Barbell Bench Press"),
        ex("Fly", "dumbbell", "chest", mech = "isolation", name = "Dumbbell Flyes"),
        ex("Squat", "body only", "quadriceps", name = "Bodyweight Squat"),
        ex("Lunge", "body only", "quadriceps"),
        ex("Pull-Up", "body only", "lats", force = "pull", name = "Pullups"),
        ex("Row", "dumbbell", "middle back", force = "pull"),
        ex("Deadlift", "barbell", "hamstrings", force = "pull", level = "expert", name = "Barbell Deadlift"),
        ex("Bridge", "body only", "glutes"),
        ex("Leg Curl", "machine", "hamstrings", mech = "isolation", force = "pull", name = "Lying Leg Curls"),
        ex("Crunch", "body only", "abdominals", mech = "isolation"),
        ex("Plank", "body only", "abdominals", mech = "isolation", force = "static"),
        ex("Press", "dumbbell", "shoulders", name = "Dumbbell Shoulder Press"),
        ex("Dips", "body only", "triceps", name = "Bench Dips"),
        ex("Curl", "dumbbell", "biceps", mech = "isolation", force = "pull"),
        ex("Calf", "body only", "calves", mech = "isolation"),
        ex("Hamstring Stretch", "body only", "hamstrings", force = "static", cat = "stretching"),
        ex("Chest Stretch", "body only", "chest", force = "static", cat = "stretching"),
        ex("Walk", "machine", "quadriceps", cat = "cardio", name = "Walking, Treadmill"),
    ) + BUILTIN_EXERCISES
    private val withCardio = db + listOf(ex("Jog", "machine", "quadriceps", cat = "cardio", name = "Jogging, Treadmill"),
        ex("Run", "machine", "quadriceps", cat = "cardio", name = "Running, Treadmill"), ex("Bike", "machine", "quadriceps", cat = "cardio", name = "Bicycling, Stationary"))
    private val home = setOf("body")
    private val gym = GEAR.toSet()
    private fun byId(id: String) = db.first { it.id == id }

    private fun gen(gear: Set<String>, minutes: Int, focus: Focus, goal: Goal = Goal.MUSCLE, exp: Experience = Experience.EXPERIENCED,
                    workouts: List<Workout> = emptyList(), custom: Set<String> = emptySet(), seed: Int = 1, warmup: Boolean = false,
                    cooldown: Boolean = false, avoid: Set<Avoid> = emptySet(), supersets: Boolean = false, days: Int? = null,
                    favs: Set<String> = emptySet(), hidden: Set<String> = emptySet(), feel: Feel = Feel.NORMAL) =
        generate(db, GenRequest(gear, minutes, focus, custom, feel, warmup, cooldown, avoid, supersets), goal, exp, workouts, days, favs, hidden, T, zone, Random(seed))

    @Test fun parsesDatabaseJson() {
        val j = """[{"name":"3/4 Sit-Up","force":"pull","level":"beginner","mechanic":null,"equipment":null,
            "primaryMuscles":["abdominals"],"secondaryMuscles":[],"instructions":["Lie down."],"category":"strength",
            "images":["3_4_Sit-Up/0.jpg","3_4_Sit-Up/1.jpg"],"id":"3_4_Sit-Up"}]"""
        val e = parseExercises(j).single()
        assertEquals("3_4_Sit-Up", e.id); assertEquals("body only", e.equipment); assertNull(e.mechanic)
        assertEquals(listOf("abdominals"), e.primary); assertEquals(Move.CORE, moveFor(e))
    }

    @Test fun movesFromFields() {
        val m = db.associate { it.id to moveFor(it) }
        assertEquals(Move.PUSH, m["Bench"]); assertEquals(Move.SQUAT, m["Squat"]); assertEquals(Move.LUNGE, m["Lunge"])
        assertEquals(Move.PULL, m["Pull-Up"]); assertEquals(Move.HINGE, m["Deadlift"]); assertEquals(Move.STRETCH, m["Hamstring Stretch"])
        assertEquals(Move.WHEEL, moveFor(Activity.RUN)); assertEquals(Move.SWIM, moveFor(Activity.SWIM))
    }

    @Test fun caloriesFromMet() {
        val run = Workout(1, 0, 30 * 60_000L, Activity.RUN)
        assertEquals(392, kcal(run, 80.0, 0))
        assertEquals(294, kcal(run.copy(intensity = 0), 80.0, 0))
        assertEquals(320, stepsKcal(8000, 80.0))
    }

    @Test fun gearRules() {
        fun needs(e: Ex) = gearFor(e)
        assertEquals(listOf(setOf("barbell"), setOf("bench")), needs(byId("Bench")))
        assertEquals(listOf(setOf("pullup_bar")), needs(byId("Pull-Up")))
        assertEquals(listOf(setOf("leg_curl")), needs(byId("Leg Curl")))
        assertEquals(listOf(setOf("lat_pulldown", "cable")), needs(ex("x", "cable", "lats", name = "Wide-Grip Lat Pulldown")))
        assertEquals(listOf(setOf("barbell"), setOf("rack", "smith")), needs(ex("x", "barbell", "quadriceps", name = "Barbell Squat")))
        assertEquals(listOf(setOf("dumbbells"), setOf("bench")), needs(ex("x", "dumbbell", "chest", name = "Incline Dumbbell Press")))
        assertEquals(listOf(setOf("leg_press")), needs(ex("x", "machine", "quadriceps", name = "Leg Press")))
        assertTrue(gearOk(byId("Squat"), home)); assertFalse(gearOk(byId("Pull-Up"), home))
        assertEquals(listOf(setOf("lat_pulldown")), needs(byId("cl_lat_pulldown_machine")))
        val old = migrateGear(setOf("body only", "machine"))
        assertTrue("body" in old && "leg_press" in old && "pullup_bar" in old)
        assertEquals(setOf("body", "bench"), migrateGear(setOf("body", "bench")))
    }

    @Test fun repsDependOnTheExercise() {
        assertEquals(Kind.BIG, kindOf(byId("Bench"))); assertEquals(Kind.ISO, kindOf(byId("Fly")))
        assertEquals(Kind.CORE, kindOf(byId("Crunch"))); assertEquals(Kind.TIMED, kindOf(byId("Plank")))
        assertEquals(Kind.MULTI, kindOf(byId("Row")))
        assertEquals(Scheme(4, 6, 10, 150), scheme(byId("Bench"), Goal.MUSCLE, Experience.SOME))
        assertEquals(Scheme(3, 10, 15, 45), scheme(byId("Fly"), Goal.LOSE_WEIGHT, Experience.SOME))
        assertEquals(Scheme(3, 30, 60, 33, timed = true), scheme(byId("Plank"), Goal.LOSE_WEIGHT, Experience.SOME))
        assertEquals(3, scheme(byId("Bench"), Goal.MUSCLE, Experience.SOME, Feel.TIRED).sets)
        assertEquals(5, scheme(byId("Bench"), Goal.MUSCLE, Experience.SOME, Feel.GREAT).sets)
        assertEquals(3, scheme(byId("Bench"), Goal.MUSCLE, Experience.NEW).sets)
        // Not always 12–15 any more for lose weight.
        assertTrue(gen(gym, 60, Focus.FULL, goal = Goal.LOSE_WEIGHT).steps.map { it.repsLo }.toSet().size > 1)
    }

    @Test fun generatorUsesOnlyPlaceGearLevelAndAvoids() {
        val ids = gen(home, 45, Focus.FULL, goal = Goal.LOSE_WEIGHT, exp = Experience.NEW).steps.map { it.exId }
        assertTrue(ids.isNotEmpty())
        assertTrue(ids.all { gearOk(byId(it), home) })
        assertFalse("Hamstring Stretch" in ids)
        assertEquals(ids.size, ids.toSet().size)
        assertFalse(gen(gym, 90, Focus.LEGS, exp = Experience.NEW).steps.any { it.exId == "Deadlift" })
        val knees = gen(gym, 90, Focus.LEGS, avoid = setOf(Avoid.KNEES))
        assertTrue(knees.steps.none { moveFor(byId(it.exId)) in setOf(Move.SQUAT, Move.LUNGE) })
        assertTrue(gen(gym, 90, Focus.PUSH, hidden = setOf("Bench", "Push-Up")).steps.none { it.exId == "Bench" || it.exId == "Push-Up" })
    }

    @Test fun generatorSizeFollowsTimeAndBigLiftsFirst() {
        val short = gen(gym, 20, Focus.FULL)
        val long = gen(gym, 90, Focus.FULL)
        assertTrue(short.steps.size in 2..3); assertTrue(long.steps.size > short.steps.size)
        val kinds = long.steps.map { kindOf(byId(it.exId)).ordinal }
        assertEquals(kinds.sorted(), kinds)
        assertEquals(listOf("Curl"), gen(gym, 30, Focus.CUSTOM, custom = setOf("biceps")).steps.map { it.exId })
        assertTrue(long.minutes in 40..120)
    }

    @Test fun warmUpAndCoolDown() {
        val p = gen(gym, 60, Focus.LEGS, warmup = true, cooldown = true)
        val w = p.steps.first()
        assertEquals("warmup", w.kind); assertEquals("Walk", w.exId); assertEquals(480, w.sets.single().reps); assertTrue(w.timed)
        assertEquals("cl_march", gen(home, 30, Focus.FULL, warmup = true).steps.first().exId)
        val first = p.steps.first { it.kind == "main" && !it.timed }
        assertEquals(2, first.sets.count { it.warm })
        val cool = p.steps.filter { it.kind == "cooldown" }
        assertTrue(cool.isNotEmpty()); assertTrue(cool.all { byId(it.exId).category == "stretching" && it.sets.single().reps == 30 })
    }

    @Test fun supersetsPairNeighbours() {
        val groups = gen(gym, 30, Focus.UPPER, supersets = true, seed = 7).steps.mapNotNull { it.group }
        assertTrue(groups.isNotEmpty())
        assertTrue(groups.groupBy { it }.values.all { it.size == 2 })
        val a = Step("a", listOf(SetLog(10)), restSec = 60, group = 1); val b = Step("b", listOf(SetLog(10)), restSec = 60, group = 1)
        assertEquals(estimateMin(listOf(a.copy(group = null), b.copy(group = null))) - 1, estimateMin(listOf(a, b)))
    }

    private fun done(exId: String, end: Long, vararg sets: SetLog, focus: String? = null) =
        Workout(end - H, end - H, end, Activity.WEIGHTS, steps = listOf(Step(exId, sets.map { it.copy(done = true) }, 8, 12, 90)), focus = focus)

    @Test fun weeklyPlanAndSets() {
        assertEquals(Focus.FULL, plannedFocus(null, emptyList()))
        assertEquals(Focus.LOWER, plannedFocus(4, listOf(done("Bench", T - 30 * H, SetLog(8, 40.0), focus = "UPPER"))))
        assertEquals(Focus.PUSH, plannedFocus(5, listOf(done("Row", T - 30 * H, SetLog(8, 20.0), focus = "PULL"))))
        assertEquals(Focus.LEGS, plannedFocus(6, emptyList()))
        assertEquals(Focus.FULL, plannedFocus(3, emptyList(), "FULL"))
        // T is Thursday 3 Dec 2026: Monday counts, last Saturday does not.
        val ws = listOf(done("Push-Up", T - 48 * H, SetLog(10), SetLog(10), SetLog(10, warm = true)), done("Push-Up", T - 5 * 24 * H, SetLog(10)))
        val m = weeklySets(ws, db.associateBy { it.id }, T, zone)
        assertEquals(2.0, m["chest"]!!, 0.0); assertEquals(1.0, m["triceps"]!!, 0.0)
        val p = gen(gym, 45, Focus.AUTO, days = 4)
        assertEquals(Focus.UPPER, p.focus); assertEquals(Why.PLAN, p.why)
    }

    @Test fun autoFocusAvoidsJustTrainedMuscles() {
        val legsYesterday = listOf(done("Squat", T - 20 * H, SetLog(12)), done("Bridge", T - 20 * H, SetLog(12)), done("Deadlift", T - 20 * H, SetLog(5, 60.0)))
        val rec = recovery(legsYesterday, db.associateBy { it.id }, T)
        assertTrue(rec.getValue("quadriceps").ready < 0.5f); assertEquals(28, rec.getValue("quadriceps").hoursLeft)
        assertEquals(1f, rec.getValue("chest").ready)
        val p = gen(gym, 45, Focus.AUTO, workouts = legsYesterday, seed = 5)
        assertEquals(Why.RESTED, p.why)
        assertTrue(p.steps.map { byId(it.exId).primary.first() }.none { it in setOf("quadriceps", "glutes", "hamstrings") })
    }

    @Test fun progressionSuggestion() {
        assertEquals(SetLog(8, 22.5), suggestion(listOf(SetLog(12, 20.0), SetLog(12, 20.0)), 8, 12))
        assertEquals(SetLog(11, 20.0), suggestion(listOf(SetLog(12, 20.0), SetLog(10, 20.0)), 8, 12))
        assertEquals(SetLog(16, 0.0), suggestion(listOf(SetLog(15), SetLog(15)), 12, 15))
        assertEquals(SetLog(45), suggestion(listOf(SetLog(40)), 30, 60, timed = true))
        val hist = listOf(done("Bench", T - 48 * H, SetLog(10, 40.0), SetLog(8, 20.0, warm = true)), done("Bench", T - 96 * H, SetLog(8, 35.0)))
        assertEquals(listOf(SetLog(10, 40.0, true)), lastSets(hist, "Bench"))
        val st = stepFor(byId("Bench"), Goal.MUSCLE, Experience.SOME, hist)
        assertEquals(SetLog(6, 42.5), st.sets.first()); assertEquals(4, st.sets.size)
    }

    @Test fun recordsAndPrsIgnoreWarmUps() {
        val hist = listOf(done("Bench", T - 96 * H, SetLog(8, 35.0)), done("Bench", T - 48 * H, SetLog(12, 40.0), SetLog(6, 40.0), SetLog(3, 60.0, warm = true)))
        assertEquals(SetLog(12, 40.0, true), records(hist).single().set)
        assertTrue(isPr(hist, "Bench", SetLog(5, 42.5)))
        assertFalse(isPr(hist, "Bench", SetLog(12, 40.0)))
        assertFalse(isPr(hist, "Squat", SetLog(20)))
        assertEquals(2, history(hist, "Bench").size)
        val runs = listOf(Workout(1, 0, 30 * 60_000L, Activity.RUN), Workout(2, 100 * H, 100 * H + 40 * 60_000L, Activity.RUN))
        assertTrue(isCardioPr(runs, runs[1])); assertFalse(isCardioPr(runs, runs[0]))
    }

    @Test fun swapKeepsMuscleAndGear() {
        assertEquals(setOf("Bench", "Fly", "cl_chest_press_machine", "cl_pec_deck", "cl_cable_fly_low_high"),
            swapOptions(db, byId("Push-Up"), gym).map { it.id }.toSet())
        assertTrue(swapOptions(db, byId("Push-Up"), home).isEmpty())
    }

    @Test fun workoutLifecycle() {
        var s = startWorkout(AppState(), Activity.WEIGHTS, T, listOf(Step("Bench", listOf(SetLog(10, 40.0), SetLog(10, 40.0)))), focus = "FULL")
        assertEquals("FULL", s.activeWorkout!!.focus)
        assertEquals(s, startWorkout(s, Activity.RUN, T + 1))
        s = updateActive(s) { w -> w.copy(steps = w.steps.map { st -> st.copy(sets = listOf(st.sets[0].copy(done = true), st.sets[1])) }) }
        s = finishWorkout(s, T + H)
        assertEquals(1, s.workouts.single().steps.single().sets.size)
        assertTrue(finishWorkout(startWorkout(AppState(), Activity.WEIGHTS, T, listOf(Step("Bench", listOf(SetLog(10))))), T + H).workouts.isEmpty())
        assertEquals(1, finishWorkout(startWorkout(AppState(), Activity.WALK, T), T + H).workouts.size)
    }

    @Test fun healthConnectMergeSkipsDuplicates() {
        val manual = Workout(1, T, T + H, Activity.RUN)
        val s = AppState(workouts = listOf(manual, Workout(2, T - 10 * H, T - 9 * H, Activity.WALK, source = "healthconnect", hcId = "a")))
        val found = listOf(
            Workout(3, T - 10 * H, T - 9 * H, Activity.WALK, source = "healthconnect", hcId = "a"),
            Workout(4, T + 10 * 60_000L, T + 50 * 60_000L, Activity.RUN, source = "healthconnect", hcId = "b"),
            Workout(5, T - 30 * H, T - 29 * H, Activity.BIKE, source = "healthconnect", hcId = "c"),
        )
        assertEquals(listOf(5L, 2L, 1L), mergeWorkouts(s, found).workouts.map { it.id })
    }

    @Test fun quickButtonsAndTips() {
        val pad = CustomActivity(9, "Padel", "🎾", 2, "JUMP")
        var s = AppState(customActivities = listOf(pad))
        assertEquals(Activity.entries.map { it.name } + "c:9", quickKeys(s))
        s = s.copy(settings = s.settings.copy(quick = listOf("c:9", "RUN", "-WALK")))
        assertEquals("c:9", quickKeys(s).first()); assertFalse("WALK" in quickKeys(s)); assertTrue("SWIM" in quickKeys(s))
        val w = startQuick(s, "c:9", T).activeWorkout!!
        assertEquals("Padel", w.name); assertEquals("🎾", w.emoji); assertEquals(2, w.intensity); assertEquals("JUMP", w.move)
        assertEquals(ExTip.LONG_FAST, exerciseTip(AppState(fasts = listOf(Fast(1, T - 17 * H, null, 960))), T, zone))
        assertEquals(ExTip.WALK_AFTER_MEAL, exerciseTip(AppState(), T, zone))
    }

    @Test fun routinesRestartWithProgression() {
        val w = done("Bench", T - 48 * H, SetLog(5, 20.0, warm = true), SetLog(12, 40.0), SetLog(12, 40.0))
        var s = AppState(workouts = listOf(w))
        s = saveRoutine(s, w, "Chest", T)
        assertTrue(s.routines.single().steps.single().sets.none { it.done })
        assertEquals(listOf(SetLog(5, 20.0, warm = true), SetLog(8, 42.5), SetLog(8, 42.5)), routineSteps(s.routines.single(), s.workouts).single().sets)
        assertEquals(70.0, currentKg(AppState()), 0.0)
    }

    @Test fun tickingSetsRestsAndSupersets() {
        val a = Step("A", listOf(SetLog(10), SetLog(10)), restSec = 90, group = 1)
        val b = Step("B", listOf(SetLog(10), SetLog(10)), restSec = 90, group = 1)
        val c = Step("C", listOf(SetLog(10, 20.0, warm = true), SetLog(10)), restSec = 120)
        val warm = Step("Walk", listOf(SetLog(300)), timed = true, kind = "warmup", restSec = 0)
        var s = startWorkout(AppState(), Activity.WEIGHTS, T, listOf(warm, a, b, c))
        s = tickSet(s, 0, 0, T); assertEquals(1, s.activeWorkout!!.current); assertEquals(0L, s.restUntil)
        s = tickSet(s, 1, 0, T); assertEquals(2, s.activeWorkout!!.current); assertEquals(0L, s.restUntil) // straight to partner
        s = tickSet(s, 2, 0, T); assertEquals(1, s.activeWorkout!!.current); assertEquals(T + 90_000, s.restUntil) // rest, back to A
        s = tickSet(s, 1, 1, T); s = tickSet(s, 2, 1, T)
        assertEquals(3, s.activeWorkout!!.current)
        s = tickSet(s, 3, 0, T); assertEquals(T + 60_000, s.restUntil) // shorter rest after a warm-up set
        s = tickSet(s, 3, 0, T); assertFalse(s.activeWorkout!!.steps[3].sets[0].done) // untick
    }

    @Test fun resetChosenParts() {
        val s = sampleState()
        val r = resetParts(s, setOf(ResetPart.WATER, ResetPart.WORKOUTS))
        assertTrue(r.drinks.isEmpty() && r.workouts.isEmpty() && r.routines.isEmpty() && r.ownExercises.isEmpty())
        assertEquals(s.fasts, r.fasts); assertEquals(s.weights, r.weights); assertEquals(s.profile, r.profile)
        assertEquals(Settings(backupTree = "content://tree/x"), resetParts(s, setOf(ResetPart.SETTINGS)).settings)
        assertEquals(AppState(), resetParts(s, setOf(ResetPart.EVERYTHING)))
    }

    @Test fun bodyWeightAndStartingWeights() {
        assertEquals(0.64, bodyShare(byId("Push-Up"))!!, 0.0); assertEquals(1.0, bodyShare(byId("Pull-Up"))!!, 0.0)
        assertNull(bodyShare(byId("Bench"))); assertNull(bodyShare(byId("Plank")))
        assertEquals(0.0, startKg(byId("Push-Up"), 100.0, Experience.SOME, Goal.MUSCLE), 0.0)
        assertEquals(40.0, startKg(byId("Bench"), 100.0, Experience.SOME, Goal.MUSCLE), 0.0)
        assertEquals(12.5, startKg(byId("Press"), 100.0, Experience.SOME, Goal.MUSCLE), 0.0) // dumbbell press: 12 % a hand
        assertEquals(32.5, startKg(byId("Bench"), 100.0, Experience.NEW, Goal.MUSCLE), 0.0)
        assertEquals(40.0, stepFor(byId("Bench"), Goal.MUSCLE, Experience.SOME, emptyList(), bodyKg = 100.0).sets.first().kg, 0.0)
        assertEquals(55.0, stepFor(byId("Bench"), Goal.MUSCLE, Experience.SOME, emptyList(), bodyKg = 100.0, remembered = mapOf("Bench" to 55.0)).sets.first().kg, 0.0)
    }

    @Test fun weekPlanFollowsTheChosenDays() {
        val req = GenRequest(gym, 45, Focus.AUTO)
        val mon = T + 4 * 24 * H // Monday 7 December
        fun week(days: Set<Int>, now: Long = mon, split: String? = null, done: List<Workout> = emptyList()) =
            makeWeek(db, req.copy(split = split), Goal.MUSCLE, Experience.EXPERIENCED, done, days, emptySet(), emptySet(), now, zone, Random(3))
        // 3 days: legs, back, chest + arms by default, each exercise with one more set (each muscle once a week).
        val w = week(setOf(1, 3, 5))
        assertEquals(listOf(1, 3, 5), w.items.map { it.day }); assertEquals(listOf("LEGS", "PULL", "PUSH"), w.items.map { it.focus })
        val plain = week(setOf(1, 3, 5), split = "FULL")
        assertTrue(plain.items.all { it.focus == "FULL" && it.steps.isNotEmpty() })
        fun sets(p: WeekPlan) = p.items.first().steps.first { it.kind == "main" && !it.timed }.sets.count { !it.warm }
        assertTrue(sets(w) > sets(plain) || sets(w) == 5)
        assertEquals(listOf("FULL_LEGS", "FULL_BACK", "FULL_CHEST"), week(setOf(1, 3, 5), split = "EMPHASIS").items.map { it.focus })
        assertEquals(listOf("UPPER", "LOWER", "UPPER", "LOWER"), week(setOf(1, 2, 4, 5)).items.map { it.focus })
        // Monday to Sunday: made on Thursday, only Friday is left; the split carries on after the last workout (legs -> pull).
        val legs = Workout(5, T - 30 * H, T - 29 * H, Activity.WEIGHTS, focus = "LEGS")
        val thu = week(setOf(1, 3, 5), now = T, done = listOf(legs))
        assertEquals(java.time.LocalDate.of(2026, 11, 30).toEpochDay(), thu.start)
        assertEquals(listOf(5), thu.items.map { it.day }); assertEquals(listOf("PULL"), thu.items.map { it.focus })
        assertEquals(java.time.LocalDate.of(2026, 12, 4), weekDate(thu, 5))
        // No training day left this week: next week.
        val next = week(setOf(1, 3), now = T)
        assertEquals(java.time.LocalDate.of(2026, 12, 7).toEpochDay(), next.start); assertEquals(listOf(1, 3), next.items.map { it.day })
        val did = Workout(5, mon + 10 * H, mon + 11 * H, Activity.WEIGHTS, planDay = 1)
        assertEquals(setOf(1), weekDone(w, listOf(did), zone)); assertEquals(3, nextWeekItem(w, listOf(did), zone)!!.day)
        assertEquals(java.time.LocalDate.of(2026, 12, 7), weekDate(w, 1)); assertEquals(java.time.LocalDate.of(2026, 12, 11), weekDate(w, 5))
    }

    @Test fun workoutsPagesNumbers() {
        val byId = db.associateBy { it.id }
        fun done(id: String, n: Int) = Step(id, List(n) { SetLog(8, 20.0, done = true) })
        // Thursday 3 Dec: bench 3 sets + push-ups 2 (triceps half); the week before, squats 4.
        val thu = Workout(1, T, T + H, Activity.WEIGHTS, steps = listOf(done("Bench", 3), done("Push-Up", 2)))
        val prev = Workout(2, T - 7 * 24 * H, T - 7 * 24 * H + H, Activity.WEIGHTS, steps = listOf(done("Squat", 4)))
        val ws = listOf(prev, thu)
        assertEquals(5.0, weeklySets(ws, byId, T + 2 * H, zone)["chest"]!!, 0.0)
        assertEquals(1.0, weeklySets(ws, byId, T + 2 * H, zone)["triceps"]!!, 0.0)
        val hist = weeklySetsHistory(ws, byId, T + 2 * H, zone)
        assertEquals(listOf(java.time.LocalDate.of(2026, 11, 23), java.time.LocalDate.of(2026, 11, 30)), hist.map { it.first }) // starts at the first week
        assertEquals(4.0, hist.first().second["quadriceps"]!!, 0.0)
        // Losing weight: the big muscles, least trained first; chest (5 sets) comes after the untrained ones.
        val g = goalMuscles(Goal.LOSE_WEIGHT, 70.0, 80.0, mapOf("chest" to 5.0), 10)
        assertEquals(4, g.size); assertEquals("quadriceps", g.first()); assertTrue("chest" !in g)
        // Muscle goal with a higher weight target: main movers.
        assertTrue("biceps" in goalMuscles(Goal.MUSCLE, 90.0, 80.0, MUSCLES.associateWith { 12.0 } - "biceps", 10))
        // Last session for a muscle, and the last 7 days.
        assertEquals(1L, lastSession(ws, byId, "triceps")!!.first.id)
        assertEquals(2L, lastSession(ws, byId, "quadriceps")!!.first.id)
        val days = trainedByDay(ws, byId, T + 2 * H, zone)
        assertEquals(7, days.size); assertEquals(setOf("chest"), days.first().second); assertTrue(days.drop(1).all { it.second.isEmpty() })
        suggestFor(db, "chest", setOf("Bench")).let { assertEquals("Bench", it.first().id); assertTrue(it.size == 2 && it.all { e -> "chest" in e.primary }) }
    }

    @Test fun restFollowsTheRestSetting() {
        val st = Step("Squat", listOf(SetLog(8, 40.0), SetLog(8, 40.0)), restSec = 100)
        val s = startWorkout(AppState(), Activity.WEIGHTS, T, listOf(st))
        assertEquals(T + 100_000, tickSet(s, 0, 0, T).restUntil)
        assertEquals(T + 125_000, tickSet(s.copy(settings = s.settings.copy(restScale = 1.25)), 0, 0, T).restUntil)
    }

    @Test fun shortWalksDoNotCount() {
        assertFalse(Workout(1, T, T + 9 * M, Activity.WALK).counts())
        assertTrue(Workout(1, T, T + 10 * M, Activity.WALK).counts())
        assertTrue(Workout(1, T, T + 5 * M, Activity.RUN).counts())
        assertTrue(Workout(1, T, null, Activity.WALK).counts()) // still running
    }

    @Test fun joinAndSuggest() {
        val a = Workout(1, T, T + 20 * M, Activity.WEIGHTS, steps = listOf(Step("Bench", listOf(SetLog(8, 50.0, true)))))
        val b = Workout(2, T + 25 * M, T + 40 * M, Activity.WEIGHTS, steps = listOf(Step("Row", listOf(SetLog(10, 20.0, true)))))
        val c = Workout(3, T + 42 * M, T + 60 * M, Activity.RUN, source = "healthconnect", hcId = "hc1")
        val far = Workout(4, T + 5 * H, T + 6 * H, Activity.WALK)
        val s = AppState(workouts = listOf(a, b, c, far))
        assertEquals(listOf(1L, 2L, 3L), joinSuggestion(s))
        val j = joinWorkouts(s, setOf(1L, 2L, 3L))
        assertEquals(2, j.workouts.size)
        val w = j.workouts.first { it.id == 1L }
        assertEquals(T, w.start); assertEquals(T + 60 * M, w.end); assertEquals(Activity.WEIGHTS, w.activity)
        assertEquals(listOf("Bench", "Row"), w.steps.map { it.exId })
        assertTrue("hc1" in j.hcGone) // a joined import is not imported again
        assertNull(joinSuggestion(j))
        assertNull(joinSuggestion(s.copy(noJoin = setOf(2L, 3L))))
    }

    @Test fun routineFileRoundTrip() {
        val steps = listOf(Step("Bench", listOf(SetLog(8, 50.0, true), SetLog(8, 50.0, true)), 6, 10, 90))
        val r = parseRoutineFile(routineFileJson("Push day", steps), 7)!!
        assertEquals("Push day", r.name)
        assertEquals("Bench", r.steps.single().exId)
        assertFalse(r.steps.single().sets.any { it.done }) // shared as a plan, not as done sets
        assertNull(parseRoutineFile("{\"a\":1}", 7))
        assertNull(parseRoutineFile("not json", 7))
    }

    @Test fun aSharedRoutineBringsTheSendersOwnExercises() {
        val mine = OwnEx("own_123", "Prancha do Rui", "abdominals", listOf("glutes"), "body", "timed", "own/own_123.jpg", "Fica quieto")
        val text = routineFileJson("Core", listOf(Step("own_123", listOf(SetLog(30)))), listOf(mine to byteArrayOf(1, 2, 3)))
        val (e, jpg) = parseRoutineOwn(text).single()
        assertEquals(mine.copy(photo = null), e); assertEquals(listOf<Byte>(1, 2, 3), jpg?.toList())
        assertEquals(emptyList<Any>(), parseRoutineOwn(routineFileJson("Old", emptyList()))) // nothing of their own
        assertEquals(emptyList<Any>(), parseRoutineOwn(text.replace("own_123", "own_1/../../x"))) // the id names a file
        assertEquals(emptyList<Any>(), parseRoutineOwn(text.replace("abdominals", "wings")))
    }

    @Test fun duplicatesIdsAndSplit() {
        val a = Workout(T, T, T + 30 * M, Activity.RUN, source = "healthconnect", hcId = "a")
        val b = a.copy(hcId = "b") // same id and values, from another app
        val s = uniqueIds(AppState(workouts = listOf(a, b)))
        assertEquals(2, s.workouts.map { it.id }.toSet().size)
        val dup = duplicateGroup(s)!!
        assertEquals(2, dup.size)
        val kept = keepOne(s, dup)
        assertEquals(1, kept.workouts.size)
        assertTrue("b" in kept.hcGone || "a" in kept.hcGone)
        assertNull(duplicateGroup(s.copy(keepDupes = dup.toSet())))
        // Imports never reuse an id.
        val m = mergeWorkouts(AppState(workouts = listOf(Workout(T, T, T + M, Activity.WALK))), listOf(Workout(T, T + 2 * H, T + 3 * H, Activity.RUN, hcId = "z")))
        assertEquals(2, m.workouts.map { it.id }.toSet().size)
        // A run joined to weights is kept as a part, and split brings both back.
        val wts = Workout(1, T, T + 20 * M, Activity.WEIGHTS, steps = listOf(Step("Bench", listOf(SetLog(8, 50.0, true)))))
        val run = Workout(2, T + 25 * M, T + 40 * M, Activity.RUN, avgHr = 150)
        val j = joinWorkouts(AppState(workouts = listOf(wts, run)), setOf(1L, 2L))
        val w = j.workouts.single()
        assertEquals(listOf(Activity.WEIGHTS, Activity.RUN), w.parts.map { it.activity })
        assertEquals(kcal(wts, 80.0, 0) + kcal(run, 80.0, 0), kcal(w, 80.0, 0))
        val back = splitWorkout(j, w.id)
        assertEquals(listOf(1L, 2L), back.workouts.map { it.id })
        assertEquals(150, back.workouts[1].avgHr)
    }

    @Test fun joinedIsOneWorkout() {
        fun sets(vararg kg: Double) = kg.map { SetLog(8, it, true) }
        val gym = Workout(1, T, T + 37 * M, Activity.WEIGHTS, steps = listOf(Step("Bike", listOf(SetLog(900, done = true)), timed = true), Step("Bench", sets(40.0))))
        val watch = Workout(2, T + 5 * M, T + 36 * M, Activity.RUN, avgHr = 169)
        val later = Workout(3, T + 3 * H, T + 3 * H + 4 * M, Activity.WEIGHTS, steps = listOf(Step("Bench", sets(45.0, 50.0))))
        val walk = Workout(4, T + 4 * H, T + 4 * H + 20 * M, Activity.WALK)
        val s = AppState(workouts = listOf(gym, watch, later, walk))
        assertEquals(listOf(2L, 3L, 4L), sameDay(s, gym, java.time.ZoneOffset.UTC).map { it.id })
        val w = joinWorkouts(s, setOf(1L, 2L, 3L)).workouts.first { it.id == 1L }
        assertEquals(listOf("Bike", "Bench"), w.steps.map { it.exId }) // the same exercise once, with every set
        assertEquals(listOf(40.0, 45.0, 50.0), w.steps[1].sets.map { it.kg })
        assertEquals(41, durationMin(w, 0)) // 37 + 4 min: not the hours between, nor the watch's time twice
        // 31 min at the run's kcal, the other 6 at the gym's, and the later 4 min.
        val g = kcal(gym, 80.0, 0); val r = kcal(watch, 80.0, 0)
        assertEquals(r + g * 6.0 / 37 + kcal(later, 80.0, 0), kcal(w, 80.0, 0).toDouble(), 1.0)
        assertEquals(kcalOf(listOf(gym, watch), 80.0, 0), kcalOf(joinWorkouts(s, setOf(1L, 2L)).workouts.first().parts, 80.0, 0))
        assertEquals(emptyList<Workout>(), ownParts(w)); assertEquals(169, heartOf(w))
        assertEquals(listOf(4L), ownParts(joinWorkouts(s, setOf(1L, 2L, 4L)).workouts.first()).map { it.id }) // a walk of its own stays
    }

    @Test fun adjustPlannedWorkoutForToday() {
        val steps = listOf(Step("Squat", List(3) { SetLog(10) }), Step("Push-Up", List(3) { SetLog(10) }))
        val gear = setOf("body")
        // Sore knees: the squat is swapped for another quad move that spares the knees, or dropped.
        val sore = adjustForToday(steps, Feel.NORMAL, setOf(Avoid.KNEES), db, gear)
        assertFalse(sore.any { it.exId == "Squat" })
        assertTrue(sore.any { it.exId == "Push-Up" })
        assertEquals(2, adjustForToday(steps, Feel.TIRED, emptySet(), db, gear).first().sets.size)
        assertEquals(4, adjustForToday(steps, Feel.GREAT, emptySet(), db, gear).first().sets.size)
        assertEquals(steps, adjustForToday(steps, Feel.NORMAL, emptySet(), db, gear))
    }
    // ---- Exercise tools ----

    @Test fun effortTapSteersNextTime() {
        val good = List(3) { SetLog(10, 50.0, done = true) }
        assertEquals(SetLog(11, 50.0), suggestion(good, 8, 12))
        assertEquals(SetLog(8, 52.5), suggestion(good.map { it.copy(effort = 1) }, 8, 12)) // all easy: more weight already
        assertEquals(SetLog(10, 50.0), suggestion(good.mapIndexed { i, x -> if (i == 2) x.copy(effort = 3) else x }, 8, 12)) // a hard one: repeat
    }

    @Test fun platesOnEachSide() {
        assertEquals(listOf(20.0, 2.5), platesPerSide(65.0, 20.0, PLATES_KG))
        assertEquals(emptyList<Double>(), platesPerSide(20.0, 20.0, PLATES_KG))
        assertEquals(null, platesPerSide(15.0, 20.0, PLATES_KG))
        assertEquals(null, platesPerSide(21.0, 20.0, PLATES_KG)) // 0.5 a side cannot be made
        assertEquals(listOf(45.0, 25.0), platesPerSide(185.0, 45.0, PLATES_LB))
    }

    @Test fun oneRepMaxAndHistory() {
        assertEquals(60.0, e1rm(SetLog(1, 60.0)), 0.0)
        assertEquals(80.0, e1rm(SetLog(10, 60.0)), 0.001)
        val w1 = Workout(1, T - 172_800_000L, T - 169_200_000L, Activity.WEIGHTS, steps = listOf(Step("Bench", listOf(SetLog(8, 60.0, done = true), SetLog(8, 60.0)))))
        val w2 = Workout(2, T - 86_400_000L, T - 82_800_000L, Activity.WEIGHTS, steps = listOf(Step("Squat", listOf(SetLog(5, 80.0, done = true)))))
        val h = exerciseHistory(listOf(w2, w1), "Bench")
        assertEquals(1, h.size); assertEquals(1, h[0].second.size) // only done sets, only sessions with it
    }

    @Test fun restKeptPerExercise() {
        val s = AppState(settings = Settings(exRest = mapOf("Bench" to 180)))
        val w = startWorkout(s, Activity.WEIGHTS, T, listOf(Step("Bench", listOf(SetLog(8)), restSec = 90), Step("Curl", listOf(SetLog(10)), restSec = 60))).activeWorkout!!
        assertEquals(listOf(180, 60), w.steps.map { it.restSec })
    }

    // ---- Warm-up and cardio part ----

    @Test fun cavyPicksCardioByLevelAndKnees() {
        val gym = setOf("treadmill", "bike", "stairs")
        assertEquals(Cardio.WALK, autoCardio(gym, Experience.NEW, knees = false, block = false))
        assertEquals(Cardio.JOG, autoCardio(gym, Experience.SOME, knees = false, block = true))
        assertEquals(Cardio.JOG, autoCardio(gym, Experience.EXPERIENCED, knees = false, block = false)) // warm-up: never a full run
        assertEquals(Cardio.RUN, autoCardio(gym, Experience.EXPERIENCED, knees = false, block = true))
        assertEquals(Cardio.BIKE, autoCardio(gym, Experience.EXPERIENCED, knees = true, block = true)) // sore knees: no pounding
        assertEquals(Cardio.WALK, autoCardio(setOf("treadmill"), Experience.SOME, knees = true, block = false))
        assertEquals(null, autoCardio(setOf("body"), Experience.SOME, knees = false, block = false))
    }

    @Test fun cardioPartFollowsGoalAndTime() {
        fun min(goal: Goal, minutes: Int, on: Boolean? = null) = cardioBlockMin(GenRequest(setOf("treadmill"), minutes, Focus.FULL, cardioBlock = on), goal)
        assertEquals(10, min(Goal.LOSE_WEIGHT, 45)); assertEquals(15, min(Goal.HEALTH, 60)); assertEquals(0, min(Goal.LOSE_WEIGHT, 30))
        assertEquals(0, min(Goal.MUSCLE, 45)); assertEquals(15, min(Goal.MUSCLE, 60))
        assertEquals(0, min(Goal.LOSE_WEIGHT, 60, on = false)); assertEquals(10, min(Goal.MUSCLE, 30, on = true))
    }

    @Test fun weightLossRunsFirstMuscleRunsLast() {
        fun g(goal: Goal, cardio: Cardio? = null) = generate(withCardio, GenRequest(gym, 60, Focus.FULL, warmup = true, cardio = cardio), goal, Experience.EXPERIENCED,
            emptyList(), null, emptySet(), emptySet(), T, zone, Random(1)).steps
        val lose = g(Goal.LOSE_WEIGHT)
        assertEquals(listOf("Walk", "Jog"), lose.take(2).map { it.exId }) // warm-up: walk, then jog
        assertEquals("cardio", lose[2].kind); assertEquals("Run", lose[2].exId); assertEquals(900, lose[2].sets.single().reps)
        val muscle = g(Goal.MUSCLE)
        assertEquals("cardio", muscle.last().kind)
        assertTrue(muscle.take(2).none { it.kind == "cardio" })
        // Picked in the maker: the bike for both.
        val bike = g(Goal.HEALTH, Cardio.BIKE)
        assertEquals("Bike", bike.first().exId); assertEquals("Bike", bike.first { it.kind == "cardio" }.exId)
    }
}

class Gear13Test {
    private val all = parseExercises(java.io.File("src/main/assets/exercises.json").readText()) +
        BUILTIN_EXERCISES.map { e -> WGER_PHOTOS[e.id]?.let { e.copy(images = it) } ?: e } + WGER_EXERCISES

    @org.junit.Test fun everyNewGearHasExercisesAndANameAndOldPlacesKeepThem() {
        val names = java.io.File("src/main/res/values/strings.xml").readText().substringAfter("<string-array name=\"gear\">").substringBefore("</string-array>").split("<item>").size - 1
        org.junit.Assert.assertEquals(GEAR.size, names)
        val newGear = GEAR.drop(GEAR.indexOf("plate_loaded"))
        for (g in newGear) org.junit.Assert.assertTrue("no exercise for $g", all.any { e -> gearFor(e).any { g in it } })
        // A place that had every pre-1.3 tick can still do every exercise after the update.
        val old = addGear13(GEAR.take(GEAR.indexOf("plate_loaded")).toSet())
        org.junit.Assert.assertEquals(emptyList<String>(), all.filter { !gearOk(it, old) }.map { it.name })
        for (g in newGear) println("$g: " + all.filter { e -> gearFor(e).any { g in it } }.joinToString { it.name })
    }
}

class SmartMakerTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val day = 86_400_000L
    private fun gymDay(at: Long, ex: String = "Bench", sets: Int = 3) =
        Workout(at, at, at + 3_600_000, Activity.WEIGHTS, steps = listOf(Step(ex, List(sets) { SetLog(8, 50.0, done = true) })))

    @Test fun progressionDropsAfterAMissedSession() {
        assertEquals(SetLog(8, 45.0), suggestion(listOf(SetLog(5, 50.0), SetLog(6, 50.0)), 8, 12))
        assertEquals(SetLog(6, 105.0), suggestion(listOf(SetLog(10, 100.0), SetLog(10, 100.0)), 6, 10, inc = 5.0))
        assertEquals(SetLog(8, 50.0), suggestion(listOf(SetLog(7, 50.0)), 8, 12)) // one short: just try +1
    }

    @Test fun deloadOnTheFifthSteadyWeek() {
        // 4 previous weeks with 2 workouts each → this week is lighter; 3 weeks → not yet.
        val four = (1..4).flatMap { w -> listOf(T - w * 7 * day, T - w * 7 * day + day) }.map { gymDay(it) }
        assertTrue(isDeloadWeek(four, T, zone))
        assertFalse(isDeloadWeek(four.drop(2), T, zone))
        assertFalse(isDeloadWeek(emptyList(), T, zone))
    }

    @Test fun keepsALiftForABlockThenRotates() {
        val runs = exerciseRuns(listOf(gymDay(T - 30 * day), gymDay(T - 20 * day), gymDay(T - 5 * day)))
        assertEquals(T - 30 * day to T - 5 * day, runs["Bench"])
        // A gap over 3 weeks starts a new run.
        assertEquals(T - 5 * day to T - 5 * day, exerciseRuns(listOf(gymDay(T - 40 * day), gymDay(T - 5 * day)))["Bench"])
    }

    @Test fun weeklyTargetsByExperience() {
        assertEquals(10, weeklyTarget(Experience.NEW)); assertEquals(16, weeklyTarget(Experience.EXPERIENCED))
        assertTrue(WEEKLY_CAP in 18..22)
    }

    @Test fun chartsStartAtTheFirstValue() {
        val d = java.time.LocalDate.of(2026, 12, 7)
        assertEquals(listOf(d.minusDays(2), d.minusDays(1), d), chartDays(d.minusDays(2), d, 60))
        assertEquals(14, chartDays(d.minusDays(100), d, 14).size); assertEquals(d, chartDays(d.minusDays(100), d, 14).last())
        assertEquals(listOf(d), chartDays(null, d, 14))
    }

    @Test fun weightMapTrendAndWeeks() {
        val ws = listOf(Weight(T, 80.0, "manual"), Weight(T + 3_600_000L, 79.8, "manual"), Weight(T + 2 * day, 79.0, "manual"))
        val d = dailyWeights(ws, zone)
        assertEquals(listOf(79.8, 79.0), d.values.toList()) // the day's last weight counts; days without weigh-ins are skipped
        val today = java.time.Instant.ofEpochMilli(T).atZone(zone).toLocalDate()
        val days = (0..9).map { today.plusDays(it.toLong()) }
        val tr = weightTrend7(days, d)
        assertEquals(79.8, tr[0]!!, 1e-9); assertEquals(79.8, tr[1]!!, 1e-9); assertEquals(79.4, tr[2]!!, 1e-9) // average of the last 7 days
        assertEquals(79.0, tr[7]!!, 1e-9); assertEquals(null, tr[9]) // more than 7 days after the last weigh-in: no trend
        // Thursday 3 Dec and Saturday 5 Dec are one week (Monday 30 Nov): its average, no change (no week before).
        val wk = weekAverages(d)
        assertEquals(1, wk.size); assertEquals(java.time.LocalDate.of(2026, 11, 30), wk[0].first); assertEquals(79.4, wk[0].second, 1e-9); assertEquals(null, wk[0].third)
        val more = weekAverages(dailyWeights(ws + Weight(T + 7 * day, 78.0, "manual"), zone))
        assertEquals(-1.4, more[0].third!!, 1e-9) // newest first, change from the week before
    }

    @Test fun sleepNightsAndShortNight() {
        // T is noon; last night 23:30 → 05:00 in two pieces (5 h 15 min asleep).
        val bed = T - 8 * 3_600_000L - 30 * 60_000L // T is 08:00: in bed at 23:30
        val sl = listOf(Sleep(bed, bed + 3 * 3_600_000L), Sleep(bed + 3 * 3_600_000L + 15 * 60_000L, bed + 5 * 3_600_000L + 30 * 60_000L))
        val n = lastNight(sl, T, zone)!!
        assertEquals(315, n.minutes); assertEquals(bed, n.bed)
        assertTrue(shortNight(sl, T, zone))
        assertFalse(shortNight(listOf(Sleep(bed, bed + 8 * 3_600_000L)), T, zone))
        assertEquals(315, sleepAverage(sl, T, zone))
        // A nap counts toward the day's total but does not move bedtime; day sleep (night shift) is a sleep day too.
        val nap = Sleep(T + 5 * 3_600_000L, T + 6 * 3_600_000L)
        val withNap = nights(sl + nap, zone).single()
        assertEquals(375, withNap.minutes); assertEquals(bed, withNap.bed)
        val daySleep = Sleep(T, T + 8 * 3_600_000L)
        assertEquals(480, nights(listOf(daySleep), zone).single().minutes)
        // A night split at midnight by the watch is one night, on the day you woke up (no 1-hour "night" the day before).
        val mid = java.time.LocalDate.of(2026, 12, 3).atStartOfDay(zone).toInstant().toEpochMilli()
        val split = nights(listOf(Sleep(mid - 3_600_000L, mid - 60_000L), Sleep(mid, mid + 7 * 3_600_000L)), zone)
        assertEquals(1, split.size); assertEquals(479, split.single().minutes); assertEquals(mid - 3_600_000L, split.single().bed)
        // Merging keeps one copy per start and drops very old sessions.
        assertEquals(2, mergeSleeps(sl, sl + Sleep(T - 200 * day, T - 199 * day), T).size)
    }
}

class FreeSessionRecoveryTest {
    @Test fun aRunTiresTheLegsAWalkBarely() {
        val run = Workout(1, T - 3_600_000L * 3, T - 3_600_000L * 2, Activity.RUN, intensity = 1)
        val rec = recovery(listOf(run), emptyMap(), T)
        assertTrue(rec.getValue("quadriceps").ready < 0.2f)
        assertEquals(1f, rec.getValue("chest").ready)
        val walk = Workout(2, T - 3_600_000L * 3, T - 3_600_000L * 2, Activity.WALK, intensity = 0)
        assertTrue(recovery(listOf(walk), emptyMap(), T).getValue("quadriceps").ready > 0.3f)
        // Inside a joined workout the run part counts too.
        val joined = Workout(3, T - 3_600_000L * 4, T - 3_600_000L * 2, Activity.WEIGHTS, steps = listOf(Step("x", emptyList())), parts = listOf(run))
        assertTrue(recovery(listOf(joined), emptyMap(), T).getValue("hamstrings").ready < 0.2f)
    }

    @Test fun sleepQualityFromStagesAndRating() {
        val zone = java.time.ZoneId.of("Europe/Lisbon")
        val m = 60_000L
        val bed = T - 500 * m // T is 08:00
        // 8 h in bed: 30 min awake, 70 deep, 100 REM, 280 light: 7.5 h asleep, plenty of deep and REM.
        val good = Sleep(bed, bed + 480 * m, deep = 70, rem = 100, light = 280, awake = 30)
        val n = nights(listOf(good), zone).single()
        assertEquals(450, n.minutes) // with stages, only time asleep counts
        assertEquals(98, sleepScore(n, null))
        assertEquals(49, sleepScore(n, 1)) // a bad morning rating pulls it down (average of both)
        // Restless: 2 h awake, little deep or REM.
        val bad = nights(listOf(Sleep(bed, bed + 480 * m, deep = 10, rem = 20, light = 330, awake = 120)), zone).single()
        assertTrue(sleepScore(bad, null)!! < 50)
        // No stages: only the rating gives a score; nothing at all: no score.
        val plain = nights(listOf(Sleep(bed, bed + 480 * m)), zone).single()
        assertEquals(75, sleepScore(plain, 4)); assertEquals(null, sleepScore(plain, null))
        // A poor night (short, or a low score) makes the workout start on Tired; 8 h of good sleep does not.
        val date = n.date.toString()
        assertTrue(poorNight(AppState(sleeps = listOf(Sleep(bed, bed + 480 * m, deep = 10, rem = 20, light = 330, awake = 120))), T, zone))
        assertFalse(poorNight(AppState(sleeps = listOf(good)), T, zone))
        assertTrue(poorNight(AppState(sleeps = listOf(Sleep(bed, bed + 480 * m)), sleepRatings = mapOf(date to 1)), T, zone))
    }

    @Test fun easyRaisesTheRestOfTheSetsNow() {
        val sets = listOf(SetLog(10, 20.0, warm = true, done = true), SetLog(10, 60.0, done = true, effort = 1), SetLog(10, 60.0), SetLog(8, 60.0))
        assertEquals(listOf(20.0, 60.0, 62.5, 62.5), easyBump(sets, 1, 2.5).map { it.kg })
        val bw = sets.map { it.copy(kg = 0.0) }
        assertEquals(bw, easyBump(bw, 1, 2.5))
        val heavier = listOf(SetLog(10, 60.0, done = true), SetLog(6, 70.0)) // already heavier: left alone
        assertEquals(heavier, easyBump(heavier, 0, 2.5))
    }

    @Test fun changedWeightCarriesToLaterSetsThenEasyGoesAboveIt() {
        val sets = listOf(SetLog(10, 20.0, warm = true), SetLog(10, 60.0), SetLog(10, 60.0), SetLog(8, 60.0, done = true))
        val moved = withSet(sets, 1, SetLog(10, 70.0))
        assertEquals(listOf(20.0, 70.0, 70.0, 60.0), moved.map { it.kg }) // warm-up and done sets kept
        assertEquals(listOf(20.0, 70.0, 72.5, 60.0), easyBump(moved, 1, 2.5).map { it.kg })
        assertEquals(listOf(20.0, 70.0, 67.5, 60.0), hardDrop(moved, 1, 2.5).map { it.kg })
        assertEquals(listOf(20.0, 60.0, 60.0, 60.0), withSet(sets, 1, SetLog(12, 60.0)).map { it.kg }) // reps only: nothing moves
    }

    @Test fun removingASetKeepsDoneOnesAndTheLastOne() {
        val st = Step("x", listOf(SetLog(10, 60.0, done = true), SetLog(10, 60.0), SetLog(8, 65.0)), pSets = listOf(SetLog(10, 40.0, done = true), SetLog(10, 40.0), SetLog(8, 45.0)))
        assertEquals(2, lastUndone(st))
        val two = withoutSet(st, 1)
        assertEquals(listOf(60.0, 65.0), two.sets.map { it.kg }); assertEquals(listOf(40.0, 45.0), two.pSets.map { it.kg })
        assertEquals(st, withoutSet(st, 0)) // done: stays
        val one = Step("x", listOf(SetLog(10)))
        assertEquals(one, withoutSet(one, 0)); assertEquals(null, lastUndone(one)) // the only set stays
        assertEquals(null, lastUndone(Step("x", listOf(SetLog(10, done = true), SetLog(10, done = true)))))
    }

    @Test fun wholeKiloStepNeverSuggestsHalves() {
        assertEquals(63.0, roundW(62.6, 1.0), 0.0)
        assertEquals(2.0, incW(2.5, 1.0), 0.0); assertEquals(5.0, incW(5.0, 1.0), 0.0); assertEquals(5.0, incW(2.5, 5.0), 0.0)
        assertEquals(2.5, incW(2.5, 2.5), 0.0) // default step: unchanged
        assertEquals(62.5, roundW(62.5, 2.5), 0.0)
    }

    @Test fun hardLowersTheRestOfTheSetsNow() {
        val sets = listOf(SetLog(6, 60.0, done = true, effort = 3), SetLog(8, 60.0), SetLog(8, 62.5), SetLog(8, 50.0))
        assertEquals(listOf(60.0, 57.5, 57.5, 50.0), hardDrop(sets, 0, 2.5).map { it.kg })
        val bw = listOf(SetLog(10, done = true), SetLog(10), SetLog(1))
        assertEquals(listOf(10, 8, 1), hardDrop(bw, 0, 2.5).map { it.reps })
    }

    @Test fun outdoorWalkAndRunFitAnyWorkoutAsOneBlock() {
        for (e in OUTDOOR_CARDIO) {
            org.junit.Assert.assertTrue(gearOk(e, emptySet())) // no gear: home, gym or park
            val sc = scheme(e, Goal.HEALTH, Experience.NEW, Feel.TIRED)
            org.junit.Assert.assertEquals(1, sc.sets); org.junit.Assert.assertEquals(1200, sc.lo); org.junit.Assert.assertTrue(sc.timed)
            org.junit.Assert.assertEquals(Move.WHEEL, moveFor(e))
        }
    }
}
