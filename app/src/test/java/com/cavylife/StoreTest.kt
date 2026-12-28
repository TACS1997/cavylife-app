package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StoreTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun roundTripKeepsEverything() {
        val s = sampleState()
        assertEquals(s, parseState(s.toJson()))
    }

    @Test fun missingFieldsUseDefaults() = assertEquals(AppState(), parseState("{}"))

    @Test fun corruptFileIsKeptAndStartsEmpty() {
        val dir = tmp.root
        File(dir, "data.json").writeText("{oops")
        val st = Store(dir)
        assertEquals(AppState(), st.state.value)
        assertTrue(File(dir, "data.bad.json").exists())
    }

    @Test fun updatePersists() {
        val dir = tmp.root
        val st = Store(dir)
        st.update { it.copy(goalMin = 900) }
        assertEquals(900, st.state.value.goalMin) // the screen sees it at once
        st.update { it.copy(goalMin = 960) }; st.flush() // saved in the background, newest wins
        assertEquals(960, Store(dir).state.value.goalMin)
    }

    /** Up to 1.86 a widget or notification that hung kept every later change off the disk; an update then lost them. */
    @Test fun savesEvenWhileAWidgetHangs() {
        val hang = java.util.concurrent.CountDownLatch(1); val inside = java.util.concurrent.CountDownLatch(1)
        val st = Store(tmp.root)
        st.onChange = { inside.countDown(); hang.await() }
        try {
            st.update { it.copy(goalMin = 900) }
            assertTrue(inside.await(5, java.util.concurrent.TimeUnit.SECONDS))
            st.update { addDrink(it, 250, System.currentTimeMillis()) }
            Thread.sleep(500)
            assertEquals(listOf(250), parseState(File(tmp.root, "data.json").readText()).drinks.map { it.ml })
        } finally { hang.countDown() }
    }

    /** The saved file is older than the last glasses (the app was closed before saving): they come back, deleted ones do not. */
    @Test fun waterSurvivesALostSave() {
        val now = System.currentTimeMillis()
        val st = Store(tmp.root)
        st.update { addDrink(it.copy(goalMin = 900), 200, now - 5000) }; st.flush()
        val old = File(tmp.root, "data.json").readText()
        st.update { addDrink(it, 250, now - 4000) }; st.update { addDrink(it, 300, now - 3000) }; st.update { addDrink(it, 500, now - 2000) }
        val ids = st.state.value.drinks.map { it.id }
        st.update { deleteDrink(it, ids[2]) }; st.update { editDrink(it, ids[1], 330) }; st.flush()
        File(tmp.root, "data.json").writeText(old)
        File(tmp.root, "drinks.log").appendText("+ 12") // cut off while writing
        val back = Store(tmp.root)
        assertEquals(listOf(200, 330, 500), back.state.value.drinks.map { it.ml })
        assertEquals(900, back.state.value.goalMin)
        assertEquals(back.state.value, Store(tmp.root).state.value.copy()) // and again, from the shortened log
    }

    @Test fun oldWaterInTheLogIsLeftAlone() {
        val day = 86_400_000L; val now = System.currentTimeMillis()
        val st = Store(tmp.root)
        st.update { addDrink(it, 200, now - 5 * day) }; st.flush()
        assertEquals(listOf(200), Store(tmp.root).state.value.drinks.map { it.ml })
        assertEquals("", File(tmp.root, "drinks.log").readText())
    }
}

fun sampleState() = AppState(
    profile = Profile(Goal.LOSE_WEIGHT, setOf(Goal.DISCIPLINE, Goal.MUSCLE), 178, null, Experience.SOME, 1200, "Bolota", Fur.TRICOLOUR),
    healthNoteSeen = true,
    goalMin = 870,
    fasts = listOf(
        Fast(1L, 1_000L, 50_000L, 840, 2, 4, 3, "easy one"),
        Fast(2L, 90_000L, null, 870),
    ),
    drinks = listOf(Drink(5L, 91_000L, 330)),
    books = listOf(Book(1L, "Os Maias", "Eça", 700, 12, null), Book(2L, "Sem páginas", done = 9L)), reads = listOf(ReadLog(3L, 92_000L, 1L, 25)),
    cravings = listOf(Craving(4L, 93_000L, sweet = true, ate = false)),
    shop = ShopState(listOf(ShopItem(1L, "o1", "Leite", "dairy", "l", 2.0, "pack", "magro", 0.89)), stores = listOf("Talho"), at = "l", begun = 3L),
    habits = HabitState(listOf(Habit(1L, "Ler", "📖", from = java.time.LocalDate.of(2026, 12, 1))), timer = CalmTimer("med", 7L, 5)),
    tasks = TaskState(listOf(TaskList(1L, ""), TaskList(2L, "Casa")), listOf(Task(3L, 2L, "Limpar", "bem", java.time.LocalDate.of(2026, 12, 30), 600, "w", true)), 2L, listOf(4L to 5L)),
    notes = NoteState(listOf(Note(5L, "Título", "", listOf(NoteLine("a", true)), 3, true, setOf("Casa"), listOf("1.jpg"), true, at = 9L)), listOf("Casa")),
    weights = listOf(Weight(10L, 82.5), Weight(20L, 82.1, "healthconnect")),
    hunger = listOf(HungerTap(95_000L, 2L)),
    settings = Settings(
        maxFastMin = 1080, glassMl = 300, waterTargetMl = 2500, dark = DarkMode.DARK,
        notif = Notif(startReminder = false, stages = false, weigh = false, reading = false), awakeFromMin = 420, awakeToMin = 1380,
        backupTree = "content://tree/x", lastBackupAt = 7L, lastUpdateCheck = 8L,
        palette = Palette.OCEAN, autoAdjust = false, coachHandled = 2L, lastIncreaseAt = 9L,
        healthConnect = true, lastHcImport = 11L, stepGoal = 9000, lastHcWorkouts = 12L, lastPlace = 7L, daysPerWeek = 4,
        favs = setOf("Squat"), hidden = setOf("Lunge"), quick = listOf("c:5", "-WALK"),
        trainDays = setOf(1, 3, 5), exWeights = mapOf("Squat" to 42.5), showAllDrinks = true,
        split = "PPL", defMinutes = 60, defWarmup = false, defCooldown = true, defSupersets = true, restScale = 1.25,
        restSound = false, restVibrate = false, workoutNotif = false, screenOnWorkout = false, lb = true,
        readGoal = 30, readRemindMin = 1200, hints = false, hintAt = 14L, hintSeen = mapOf("stairs" to 5L, "dial" to Long.MAX_VALUE),
    ),
    workouts = listOf(
        Workout(30L, 1_000L, 2_000L, Activity.WEIGHTS, steps = listOf(Step("Push-Ups", listOf(SetLog(10, 0.0, true, warm = true), SetLog(8)), 8, 12, 90, timed = true, group = 2, kind = "warmup")), current = 1),
        Workout(31L, 3_000L, 4_000L, Activity.RUN, source = "healthconnect", hcId = "abc", avgHr = 140, maxHr = 170),
        Workout(32L, 5_000L, null, Activity.OTHER, name = "Padel", intensity = 2, emoji = "🎾", move = "JUMP", focus = "FULL"),
    ),
    places = listOf(Place(1, "", setOf("body")), Place(7, "Hotel", setOf("dumbbells", "body"))),
    routines = listOf(Routine(40L, "Legs", listOf(Step("Squat", listOf(SetLog(12, 40.0)))))),
    stepCounts = mapOf("2026-12-03" to 6400),
    restUntil = 99L,
    ownExercises = listOf(OwnEx("own_1", "Band walk", "glutes", listOf("abductors"), "bands", "isolation", "own/own_1.jpg", "Step sideways.")),
    customActivities = listOf(CustomActivity(5, "Padel", "🎾", 2, "JUMP")),
    week = WeekPlan(20_000L, listOf(WeekItem(1, "PUSH", listOf(Step("Squat", listOf(SetLog(8, 20.0))))))),
    meds = listOf(Med(7, "Vit D", "1 pill", listOf(540, 1260), setOf(1, 3), 1, 30, 2, 5L)), doseLogs = listOf(DoseLog(7, 100L, 160L, true)),
    snoozed = mapOf("7@100" to 700L), sleepRatings = mapOf("2026-12-03" to 4),
    sleeps = listOf(Sleep(1L, 2L), Sleep(3L, 4L, 60, 90, 200, 20)),
    makerDraft = "{\"page\":\"TIME\"}",
    meals = listOf(Meal(50L, 6_000L, 2, "pasta")),
    owned = setOf("beanie"), wear = mapOf("HAT" to "beanie"), badgeDates = mapOf("first_fast" to 7L), coinsSeen = 33,
)
