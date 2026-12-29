package com.cavylife

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Pictures of each arranged screen with every card that allows it set to half, so the half versions can be looked at
 * without a phone. Run: gradlew :app:testDebugUnitTest -Pshots=true --tests com.cavylife.ShotTest, pictures in app/build/shots
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h2600dp-xxhdpi")
class ShotTest {
    @get:Rule val rule = createComposeRule()

    // -Pshotlang=pt renders every picture in Portuguese (names get a pt_ prefix).
    private val lang = System.getProperty("shotlang").orEmpty()
    private val pre = if (lang.isEmpty()) "" else "${lang}_"

    @Before fun only() {
        assumeTrue(System.getProperty("shots") == "true")
        if (lang.isNotEmpty()) org.robolectric.RuntimeEnvironment.setQualifiers("+$lang")
        // -Pshotw=360 renders at a narrower phone width (where long Portuguese words break first).
        System.getProperty("shotw").orEmpty().takeIf { it.isNotEmpty() }?.let { org.robolectric.RuntimeEnvironment.setQualifiers("+w${it}dp") }
    }

    private val now = System.currentTimeMillis()
    private val h = 3_600_000L
    private val day = 24 * h

    private fun state(halves: Boolean = true, serious: Boolean = false): AppState {
        val screens = mapOf("home" to HOME_CARDS, "fasts" to FASTS_CARDS, "body" to BODY_CARDS, "insights" to INSIGHT_CARDS,
            "move" to MOVE_CARDS, "workouts" to WORKOUT_CARDS, "records" to RECORD_CARDS)
        // Photos need the camera file provider, which unit tests don't have.
        val layout = screens.mapValues { (sc, ids) -> ids.map { if (it == "photos") "-photos" else if (halves && it in HALF_OK[sc].orEmpty()) "$it@h" else it } }
        return AppState(
            profile = Profile(Goal.LOSE_WEIGHT, emptySet(), 175, 72.0, Experience.SOME, 20 * 60, "Bolota", Fur.GINGER),
            goalMin = 16 * 60,
            fasts = (1..8).map { i -> Fast(i.toLong(), now - i * day - 17 * h, now - i * day - (if (i % 3 == 0) 3 else 0) * h, 16 * 60) },
            weights = (0..6).map { i -> Weight(now - (6 - i) * 5 * day, 80.0 - i * 0.6) },
            drinks = listOf(Drink(1, now - 3 * h, 250), Drink(2, now - h, 330)),
            hunger = listOf(HungerTap(now - day - 5 * h, 1), HungerTap(now - 2 * day - 4 * h, 2)),
            meds = listOf(Med(1, "Vitamin D", "1000 IU", listOf(23 * 60 + 50))),
            sleeps = listOf(Sleep(now - 12 * h, now - 4 * h)),
            stepCounts = (0L..6L).associate { LocalDate.now().minusDays(it).toString() to (6400 + it.toInt() * 900) },
            settings = Settings(healthConnect = true, layout = layout, serious = serious),
            workouts = listOf(gym(now - 3 * day, 60.0), gym(now - day, 65.0)),
            partners = listOf(Partner(7, "Ana", Fur.WHITE, Experience.NEW, 56.0)),
        )
    }

    private fun gym(at: Long, kg: Double) = Workout(at, at, at + h, Activity.WEIGHTS, focus = "PUSH", place = 2, steps = listOf(
        Step("Barbell_Bench_Press_-_Medium_Grip", List(3) { SetLog(8, kg, done = true) }),
        Step("Barbell_Squat", List(3) { SetLog(6, kg + 20, done = true) }),
        Step("Pullups", List(3) { SetLog(10, done = true) }),
    ))

    private fun shot(name: String, scroll: Boolean = true, halves: Boolean = true, serious: Boolean = false, screen: Boolean = false,
                     edit: (AppState) -> AppState = { it }, body: @Composable (AppState) -> Unit) {
        val s = edit(state(halves, serious))
        if (!name.endsWith("_edit")) editingScreen.value = null // Arrange mode is global: don't carry it into other pictures
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CavyTheme(s.settings.dark.takeIf { it == DarkMode.DARK } ?: DarkMode.LIGHT, Palette.HAY, s.serious(), s.settings.calm) {
                Surface { if (scroll) Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) { body(s) } else body(s) }
            }
        }
        rule.mainClock.advanceTimeBy(1500)
        if (screen) com.github.takahirom.roborazzi.captureScreenRoboImage("build/shots/$pre$name.png") // dialogs are their own windows
        else rule.onRoot().captureRoboImage("build/shots/$pre$name.png")
        textIssues(name)
    }

    /**
     * Words broken in the middle across two lines ("Progress / o"), in every window of the picture:
     * appended to build/shots/text_issues_<lang>.txt so a whole run can be checked at once.
     */
    private fun textIssues(name: String) {
        val out = java.io.File("build/shots/text_issues_${lang.ifEmpty { "en" }}.txt")
        val nodes = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
        for (n in nodes) {
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            n.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            for (r in layouts) if (brokenWord(r)) out.appendText("$name\tBROKEN\t${r.layoutInput.text.text.replace('\n', ' ').take(90)}\n")
        }
    }

    @Test fun glucose() = shot("glucose", screen = true, edit = { it.copy(glucose = (0 until 21).map { i ->
        Glucose(i.toLong(), now - (20 - i) * 8 * h, listOf(95, 132, 168, 88, 210, 104, 66, 142, 121, 189, 99, 156)[i % 12]) }) }) { GlucosePage(it) {} }
    private val sleepy: (AppState) -> AppState = { s -> s.copy(settings = s.settings.copy(healthConnect = true), sleeps = (1..9).map { d ->
        val wake = now - d * 24 * h; Sleep(wake - (7 * h + d * 600_000L), wake, src = if (d == 2) 1 else 0) }) }
    private val hearty: (AppState) -> AppState = { s ->
        val today = LocalDate.now()
        s.copy(settings = s.settings.copy(modulesOn = s.settings.modulesOn + Module.HEART.name), heart = (0L..40L).associate { d ->
            val r = java.util.Random(d)
            today.minusDays(d).toString() to HeartDay(List(48) { k -> when { k < 14 -> 54 + r.nextInt(5); k in 28..30 && d % 4 == 0L -> 98 + r.nextInt(8)
                k in 36..37 -> 120 + r.nextInt(15); else -> 68 + r.nextInt(14) } }.let { if (d == 0L) it.mapIndexed { k, v -> if (k > 30) 0 else v } else it }, 55 + (d % 3).toInt())
        }) }
    @Test fun heart() = shot("heart", screen = true, edit = hearty) { HeartPage(it) {} }
    // A busy day from a watch (many short sleep pieces and walks): first 5 lines, the rest behind Show all.
    @Test fun heartBusy() = shot("heart_busy", screen = true, edit = { s -> hearty(s).let { x -> val d0 = LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        x.copy(sleeps = (0 until 6).map { Sleep(d0 + it * 40 * 60_000L, d0 + it * 40 * 60_000L + 30 * 60_000L) }, workouts = (0 until 4).map { Workout(100L + it, d0 + (8 + it) * h, d0 + (8 + it) * h + 20 * 60_000L, Activity.WALK) }) } }) { HeartPage(it) {} }
    private val reader: (AppState) -> AppState = { s ->
        s.copy(settings = s.settings.copy(modulesOn = s.settings.modulesOn + Module.READING.name),
            books = listOf(Book(1, "Ensaio sobre a cegueira", "José Saramago", 312, 40), Book(2, "O Principezinho", "Antoine de Saint-Exupéry", 96, done = now - 9 * day)),
            reads = (0L..11L).filter { it != 7L }.map { ReadLog(100 + it, now - it * day - h, 1, listOf(14, 25, 21, 32, 8, 20, 27)[(it % 7).toInt()]) },
            cravings = (0L..8L).map { Craving(it + 1, now - it * day - (it % 3) * h, it % 3 != 0L, it % 2 == 0L) }) }
    @Test fun reading() = shot("reading", edit = reader) { ReadingCard(it, now, java.time.ZoneId.systemDefault()); CravingsCard(it) }
    @Test fun readingPageFull() = shot("reading_page", screen = true, edit = reader) { ReadingPage(it) }
    @Test fun readingNoBook() = shot("reading_no_book", screen = true, edit = { reader(it).let { x -> x.copy(books = x.books.drop(1), reads = emptyList()) } }) { ReadingPage(it) }
    @Test fun readingCardNoBook() = shot("reading_card_no_book", edit = { reader(it).let { x -> x.copy(books = emptyList(), reads = emptyList()) } }) { ReadingCard(it, now, java.time.ZoneId.systemDefault()) }
    @Test fun exerciseSteps() = shot("exercise_steps", scroll = false) { ExDetail(it, ExDb.byId(androidx.compose.ui.platform.LocalContext.current, "Barbell_Curl")!!, {}) {} }
    @Test fun packedNames() = shot("packed_names", screen = true) { ShopPicker(it, "sweet") {} }
    @Test fun cravingsFull() = shot("cravings_page", screen = true, edit = reader) { CravingsPage(it) }
    private val shopper: (AppState) -> AppState = { s ->
        fun i(id: Long, n: String, a: String, st: String = "", q: Double = 1.0, u: String = "u", p: Double? = null, c: Boolean = false, note: String = "") = ShopItem(id, "s:$n", n, a, st, q, u, note, p, c)
        val l = listOf(i(1, "Bananas", "fruit", "p", 1.0, "kg", 1.29), i(2, "Brócolos", "veg", "p", 1.0, "u", 1.49), i(3, "Leite meio-gordo", "dairy", "l", 6.0, "u", 0.86, note = "sem lactose"),
            i(4, "Bolachas Maria", "sweet", "l", 2.0, "pack", 0.99), i(5, "Chocolate de leite", "sweet", "l", 1.0, "u", 1.99), i(6, "Gomas", "sweet", "", 1.0), i(7, "Vinho tinto", "drink", "p", 2.0, "u", 3.49),
            i(8, "Detergente da loiça", "clean", "", 1.0, "u", 1.75), i(9, "Pão de forma", "grain", "l", 1.0, "u", 1.19, true))
        s.copy(shop = ShopState(l, listOf(ShopTrip(now - 4 * day, "p", l.take(5)), ShopTrip(now - 11 * day, "l", l.drop(2))), stores = listOf("Talho do Zé"), begun = now)) }
    @Test fun shoppingCards() = shot("shopping_card", edit = shopper) { ShoppingCard(it); androidx.compose.runtime.CompositionLocalProvider(LocalHalf provides true) { ShoppingCard(it) } }
    @Test fun shoppingPageFull() = shot("shopping_page", screen = true, edit = { shopper(it).let { x -> x.copy(shop = x.shop.copy(begun = 0, trips = x.shop.trips + ShopTrip(now - 20 * day, "p", listOf(ShopItem(20, "s:o", "Ovos", "egg"), ShopItem(21, "s:c", "Café", "drink"), ShopItem(22, "s:p", "Papel higiénico", "paper"), ShopItem(23, "s:i", "Iogurte natural", "dairy"))))) } }) { ShoppingPage(it) }
    @Test fun shoppingTyping() = shot("shopping_typing", screen = true, edit = { shopper(it).let { x -> x.copy(shop = x.shop.copy(begun = 0)) } }) { ShoppingPage(it, "2 leites") }
    @Test fun shoppingNoPriceInCart() = shot("shopping_no_price_cart", screen = true, edit = { shopper(it).let { x -> x.copy(shop = x.shop.copy(items = x.shop.items.map { i -> i.copy(cart = i.price == null) })) } }) { ShoppingPage(it) }
    @Test fun shoppingInShop() = shot("shopping_in_shop", screen = true, edit = { shopper(it).let { x -> x.copy(shop = x.shop.copy(at = "l")) } }) { ShoppingPage(it) }
    /** Swiping: far enough to the left takes off, to the right edits, a short one does nothing. */
    @Test fun shoppingSwipe() {
        val did = mutableListOf<String>()
        rule.setContent { SwipeRow({ did += "edit" }, { did += "off" }) { androidx.compose.material3.Text("Leite", Modifier.fillMaxWidth().padding(20.dp)) } }
        fun swipe(dx: Float) { rule.onNode(androidx.compose.ui.test.hasText("Leite")).performTouchInput { down(center); repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(dx * density / 10, 0f)) }; up() }; rule.waitForIdle() }
        swipe(-40f); assertEquals(emptyList<String>(), did); swipe(-150f); assertEquals(listOf("off"), did); swipe(150f); assertEquals(listOf("off", "edit"), did)
    }
    @Test fun shoppingTotalBar() = shot("shopping_total_bar", edit = shopper) { val l = it.shop.items; val b = PocketBudget("1", "Alimentação", 120.0, "EUR", 0)
        for (x in listOf(b, b.copy(left = 5.0), b.copy(currency = "USD"))) TotalBar(l, x, null) { androidx.compose.material3.Button({}) { androidx.compose.material3.Text("Concluído") } } }
    @Test fun shoppingDropFields() = shot("shopping_drop_fields") { DropField("Loja", listOf("", "p"), "p", { storeName(it) }) {}; DropField("Secção", AISLES, "dairy", { "🥛 Laticínios" }) {} }
    @Test fun shoppingEmpty() = shot("shopping_empty", screen = true) { ShoppingPage(it) }
    @Test fun shoppingPicker() = shot("shopping_picker", screen = true, edit = { shopper(it).let { x -> x.copy(shop = x.shop.copy(at = "l", trips = emptyList())) } }) { ShopPicker(it) {} }
    @Test fun shoppingPickerPrices() { OpenPrices.list.value = openPrices(org.json.JSONArray(java.io.File("src/main/assets/open_prices.json").readText()), java.time.LocalDate.now())
        shot("shopping_picker_prices", screen = true, edit = { x -> x.copy(shop = ShopState(items = listOf(ShopItem(1, "u173944", "Banana", "fruit", "p", 2.0, "kg", price = 1.15)), at = "p", prices = listOf(Price("u173944", "p", "kg", 1.15, System.currentTimeMillis())))) }) { ShopPicker(it, "dairy") {} }
        OpenPrices.list.value = emptyList() }
    @Test fun shoppingPickerStart() = shot("shopping_picker_start", screen = true, edit = { shopper(it).let { x -> x.copy(shop = x.shop.copy(favs = setOf("u173944"), prices = listOf(Price("u173944", "l", "kg", 1.09, System.currentTimeMillis()), Price("u173944", "p", "kg", 0.99, 1766000000000)),
        mine = x.shop.items.map { i -> Food(i.key, i.name, i.name, i.aisle, 0.0, 0.0, 0.0, 0.0) })) } }) { ShopPicker(it) {} }
    @Test fun shoppingTip() = shot("shopping_tip", screen = true) { ShopTipDialog(ShopTip("over_drop", listOf(12.4, "Gomas, Vinho tinto"))) {} }
    private val habitual: (AppState) -> AppState = { s ->
        val t = LocalDate.now(); val z = java.time.ZoneId.systemDefault()
        val l = listOf(Habit(1, "Copo de água ao acordar", "💧", from = t.minusDays(30)), Habit(2, "Ler", "📖", 20, "min", from = t.minusDays(30)), Habit(3, "Alongar", "🤸", perWeek = 3, from = t.minusDays(30)),
            Habit(4, "Regar as plantas", "🪴", days = setOf(t.plusDays(1).dayOfWeek.value), from = t))
        var h = HabitState(l)
        for (d in 30L downTo 0L) { if (d % 9 != 4L) h = setMark(h, l[0], t.minusDays(d), 1, now - d * day, skip = d == 6L); if (d % 3 != 0L) h = setMark(h, l[1], t.minusDays(d), 20, now - d * day); if (d % 2 == 0L) h = setMark(h, l[2], t.minusDays(d), 1, now - d * day) }
        h = setMark(h, l[1], t, 8, now)
        reader(shopper(s)).copy(habits = h.copy(quits = listOf(Quit(1, "Tabaco", "🚬", now - 40 * day, 0, 12, 0.28, listOf(now - 12 * day)), Quit(2, "Café", "☕", now - 9 * day, 2, 4, 0.8, listOf(now - 2 * h0))),
            moods = listOf(MoodLog(now - h0, 4, "Passeio ao sol"), MoodLog(now - day, 2, "")), thanks = listOf(Thanks(t.minusDays(1), listOf("Almoço em família", "Dormi bem"))), calm = listOf(CalmLog(now - h0, "med", 10), CalmLog(now - 2 * h0, "focus", 25)))) }
    private val h0 = 3_600_000L
    @Test fun habitsPage() = shot("habits", scroll = false, edit = habitual) { HabitsScreen(it, Modifier) }
    private fun app(name: String, ex: Boolean, edit: (AppState) -> AppState = { it }) { exerciseOpen.value = ex; openTab.value = Tab.HABITS
        shot(name, scroll = false, edit = { s -> edit(habitual(s)).let { it.copy(settings = it.settings.copy(notesSeen = 999, hints = false, recapSeen = 99_999, levelSeen = 99)) } }) { AppScreen(it) }
        exerciseOpen.value = false }
    @Test fun habitsApp() = app("habits_app", false)
    @Test fun habitsAppExercise() = app("habits_app_ex", true)
    @Test fun habitsAppOff() = app("habits_app_off", false) { it.copy(settings = it.settings.copy(modulesOff = setOf("HABITS"))) }
    @Test fun habitsArrange() { editingScreen.value = "habits"
        shot("habits_arrange", scroll = false, edit = { habitual(it).let { s -> s.copy(settings = s.settings.copy(layout = s.settings.layout + ("habits" to listOf("water@h", "hb_list@c", "exercise", "-games@h")))) } }) { HabitsScreen(it, Modifier) }
        editingScreen.value = null }
    @Test fun habitsEmpty() = shot("habits_empty", scroll = false) { HabitsScreen(it, Modifier) }
    @Test fun habitsCards() = shot("habits_card", edit = habitual) { HabitsCard(it, now, java.time.ZoneId.systemDefault()); androidx.compose.runtime.CompositionLocalProvider(LocalHalf provides true) { HabitsCard(it, now, java.time.ZoneId.systemDefault()) } }
    @Test fun habitsOne() = shot("habits_one", screen = true, edit = habitual) { HabitPage(it, it.habits.list[0]) }
    @Test fun habitsAdd() { habitAdd.value = true; shot("habits_add", screen = true, edit = habitual) { HabitDialogs(it) }; habitAdd.value = false }
    @Test fun habitsBreath() { calmPage.value = "breath"; shot("habits_breath", screen = true, edit = habitual) { HabitDialogs(it) }; calmPage.value = null }
    @Test fun habitsMood() { calmPage.value = "mood"; shot("habits_mood", screen = true, edit = habitual) { HabitDialogs(it) }; calmPage.value = null }
    private val busy: (AppState) -> AppState = { s -> val t = LocalDate.now(); val z = java.time.ZoneId.systemDefault()
        val l = listOf(Task(1, 1, "Pagar a renda", "Referência no email", t.minusDays(1), 600, "m1"), Task(2, 1, "Arrumar o roupeiro", star = true), Task(3, 1, "Tirar a roupa de verão", parent = 2), Task(4, 1, "Levar sacos para doar", parent = 2, done = now),
            Task(5, 1, "Marcar dentista", day = t.plusDays(1), min = 9 * 60 + 30), Task(6, 1, "Comprar prenda para a Ana e papel de embrulho que não seja de Natal"), Task(7, 1, "Lavar o carro", done = now), Task(8, 1, "Ligar à avó", done = now - day), Task(9, 1, "Trocar lâmpada", done = now - 2 * day), Task(10, 2, "Relatório"))
        s.copy(tasks = TaskState(listOf(TaskList(1, ""), TaskList(2, "Trabalho")), l)) }
    private val written: (AppState) -> AppState = { s -> s.copy(notes = NoteState(listOf(
        Note(1, "Compras para a festa", lines = listOf(NoteLine("Velas"), NoteLine("Guardanapos"), NoteLine("Sumo"), NoteLine("Balões", true)), colour = 3, pin = true, labels = setOf("Casa"), at = 9),
        Note(2, "Wifi da casa nova", "Rede: Cavia\nPalavra-passe no router", colour = 6, pin = true, at = 8), Note(3, "Códigos", "1234", lock = true, at = 7),
        Note(4, "", "Ideia: um vídeo do porquinho a comer pimento em câmara lenta, com música de filme de ação e legendas dramáticas.", colour = 4, at = 6), Note(5, "Livros", "O Principezinho\nEnsaio sobre a cegueira", labels = setOf("Ler", "Casa"), at = 5),
        Note(6, "Viagem", "Comboio às 9h", colour = 8, at = 4), Note(7, "Receita", "Bolo de cenoura", colour = 2, at = 3)), listOf("Casa", "Ler"))) }
    @Test fun notes() = shot("notes", screen = true, edit = written) { NotesPage(it) }
    @Test @Config(qualifiers = "+night") fun notesPicked() = shot("notes_picked", screen = true, edit = written) { NotesPage(it, pickedAtStart = setOf(1, 4)) }
    @Test fun notesEmpty() = shot("notes_empty", screen = true) { NotesPage(it) }
    @Test fun noteOne() = shot("note_one", screen = true, edit = written) { NotePage(it, it.notes.items[0]) }
    @Test fun noteColour() = shot("note_colour", screen = true, edit = written) { NotePage(it, it.notes.items[1].copy(colour = 0xFF3A7F6B.toInt())) }
    @Test fun noteText() = shot("note_text", screen = true, edit = written) { NotePage(it, it.notes.items[1]) }
    @Test fun notesWidget() { App.store.update { written(it) }
        shot("notes_widget") { androidx.compose.ui.viewinterop.AndroidView({ c -> android.widget.LinearLayout(c).apply { orientation = android.widget.LinearLayout.VERTICAL; setBackgroundColor(c.getColor(R.color.widget_bg))
            val rows = NoteRows(App.instance).apply { onDataSetChanged() }; for (i in 0 until rows.count) addView(rows.getViewAt(i).apply(c, this)) } }) } }
    /** Every colour of serious mode, light and dark, on the same cards. */
    @Test fun calmColours() = shot("calm", edit = busy) { s -> for (c in Calm.entries) androidx.compose.foundation.layout.Row { for (d in listOf(DarkMode.LIGHT, DarkMode.DARK)) CavyTheme(d, Palette.HAY, true, c) {
        Surface(Modifier.weight(1f)) { Column(Modifier.padding(12.dp)) { androidx.compose.runtime.CompositionLocalProvider(LocalHalf provides true) { TasksCard(s) }
            androidx.compose.material3.FilledTonalButton({}) { androidx.compose.material3.Text(c.name) }; androidx.compose.material3.LinearProgressIndicator({ 0.6f }) } } } } }
    @Test fun pcArea() {
        val p = App.instance.getSharedPreferences("drive", 0); p.edit().putBoolean("on", true).putBoolean("pc", true).putString("pin", "a:b").commit()
        shot("pc_area", scroll = false) { MeScreen(it, Modifier, 0, R.string.me_backup) {} }; p.edit().clear().commit()
    }
    @Test fun seriousArea() = shot("serious_area", scroll = false, serious = true, edit = { it.copy(settings = it.settings.copy(calm = Calm.WINE)) }) { MeScreen(it, Modifier, 0, R.string.serious_mode) {} }
    @Test fun tasks() = shot("tasks", screen = true, edit = busy) { TasksPage(it, "regar as plantas sexta às 18h", showDone = true) }
    @Test fun tasksStarred() = shot("tasks_starred", screen = true, edit = { s -> busy(s).let { it.copy(tasks = it.tasks.copy(at = STARRED, items = it.tasks.items + Task(30, 2, "Enviar relatório", done = now - day))) } }) { TasksPage(it, showDone = true) }
    @Test fun foodSetupOff() = shot("food_setup_off", edit = { it.copy(food = FoodState(FoodProfile(1990, Sex.MALE, 1, move = false))) }) { FoodSetup(it, null) }
    @Test fun tasksEmpty() = shot("tasks_empty", screen = true) { TasksPage(it) }
    @Test fun taskOne() = shot("task_one", screen = true, edit = busy) { TaskPage(it, it.tasks.items[0]) }
    @Test fun taskSubs() = shot("task_subs", screen = true, edit = busy) { TaskPage(it, it.tasks.items[1]) }
    @Test fun tasksCard() = shot("tasks_card", edit = busy) { TasksCard(it); androidx.compose.runtime.CompositionLocalProvider(LocalHalf provides true) { TasksCard(it) } }
    /** The real widget layouts, header and rows, light and dark, as the launcher would inflate them. */
    private fun widgetShot(name: String) { App.store.update { busy(it) }
        shot(name) { androidx.compose.ui.viewinterop.AndroidView({ c -> android.widget.LinearLayout(c).apply { orientation = android.widget.LinearLayout.VERTICAL
            val app = App.instance; val rows = TaskRows(app, 5).apply { onDataSetChanged() }
            addView(android.widget.RemoteViews(app.packageName, R.layout.widget_tasks).apply { setTextViewText(R.id.title, viewName(app, App.store.state.value.tasks, 1) + " ▾"); setTextViewText(R.id.count, "4"); setViewVisibility(R.id.empty, android.view.View.GONE) }.apply(c, this), android.widget.LinearLayout.LayoutParams(-1, 160))
            val list = android.widget.LinearLayout(c).apply { orientation = android.widget.LinearLayout.VERTICAL; setBackgroundColor(c.getColor(R.color.widget_bg)) }
            for (i in 0 until rows.count) list.addView(rows.getViewAt(i).apply(c, list)); addView(list)
            addView(android.widget.RemoteViews(app.packageName, R.layout.widget_tasks_preview).apply(c, this), android.widget.LinearLayout.LayoutParams(-1, 700).apply { topMargin = 60 }) } }) } }
    @Test fun tasksWidget() = widgetShot("tasks_widget")
    @Test @Config(qualifiers = "+night") fun tasksWidgetNight() = widgetShot("tasks_widget_night")
    @Test fun foodPicker() = shot("food_picker", screen = true, edit = { it.copy(food = it.food.copy(recent = listOf("u173804", "c39525"), mine = listOf(Food("m1", "Leite", "Leite", "mine", 47.0, 3.3, 4.9, 1.6, unit = "g", unitG = 200.0)))) }) { FoodPicker(it, null, now, {}) }
    @Test fun hintTry() = shot("hint_try", screen = true) { HintDialog(HINTS.first()) {} }
    @Test fun hintAdvice() = shot("hint_advice", screen = true) { HintDialog(HINTS.first { h -> h.id == "protein" }) {} }
    @Test fun heartCard() = shot("heart_card", edit = hearty) { HeartCard(it, now, java.time.ZoneId.systemDefault()) }
    @Test fun sleepMap() = shot("sleep_map", screen = true, edit = sleepy) { SleepMapDialog(it, now, java.time.ZoneId.systemDefault()) {} }
    @Test fun sleepEdit() = shot("sleep_edit", screen = true, edit = sleepy) { SleepEditDialog(nights(it.sleeps, java.time.ZoneId.systemDefault()).last()) {} }
    @Test fun sleepAdd() = shot("sleep_add", screen = true) { SleepEditDialog(null) {} }
    @Test fun segmented() = shot("segmented") { Column(Modifier.size(220.dp, 200.dp)) { Segmented(listOf("Idea / opinion", "Bug"), 0) {} } }
    @Test fun home() = shot("home", scroll = false) { HomeScreen(it, Modifier) {} }
    // The 24 h clock while fasting, with a cavy background (scene) and dots for water, meals and a workout.
    @Test fun homeDial() = shot("home_dial", scroll = false, halves = false, edit = { it.copy(settings = it.settings.copy(homeDial = true), fasts = it.fasts + Fast(99, now - 14 * h, null, 16 * 60)) }) { HomeScreen(it, Modifier) {} }
    // Screens with no picture before (checked for broken words in Portuguese).
    @Test fun exerciseScreen() = shot("exercise_screen", scroll = false) { ExerciseScreen(it, Modifier) }
    @Test fun progressScreen() = shot("progress_screen", scroll = false) { ProgressScreen(it, Modifier) }
    @Test fun timelinePage() = shot("timeline_page", screen = true) { TimelinePage(it) {} }
    @Test fun compPage() = shot("comp_page", screen = true, edit = { it.copy(comps = listOf(BodyComp(now - 9 * day, mapOf("fat" to 24.0, "lean" to 58.0), "scale"), BodyComp(now - day, mapOf("fat" to 23.1, "lean" to 58.4, "muscle" to 54.2, "visceral" to 9.0, "water" to 55.1), "scale"))) }) { CompPage(it) }
    @Test fun readyWeek() = shot("ready_week") { ReadinessCard(it, now, java.time.ZoneId.systemDefault()); WeekCard(it) }
    @Test fun homeFull() = shot("home_full", scroll = false, halves = false) { HomeScreen(it, Modifier) {} }
    @Test fun fastsFull() = shot("fasts_full", halves = false) { FastsTab(it) }
    @Test fun homeSerious() = shot("home_serious", scroll = false, halves = false, serious = true) { HomeScreen(it, Modifier) {} }
    @Test fun fastsSerious() = shot("fasts_serious", halves = false, serious = true) { FastsTab(it) }
    @Test fun fasts() = shot("fasts") { FastsTab(it) }
    @Test fun body() = shot("body") { BodyTab(it) }
    @Test fun insights() = shot("insights") { InsightsTab(it) }
    @Test fun move() = shot("move") { MoveTab(it) }
    @Test fun workouts() = shot("workouts") { WorkoutsTab(it) }
    @Test fun records() = shot("records") { RecordsTab(it) }
    @Test fun me() = shot("me", scroll = false) { MeScreen(it, Modifier, 0) {} }
    @Test fun exPicker() = shot("ex_picker", scroll = false) { ExercisePicker(ExDb.all(androidx.compose.ui.platform.LocalContext.current).filter { e -> e.category != "stretching" }, {}) {} }
    @Test fun exSwap() = shot("ex_swap", scroll = false) { ExDb.all(androidx.compose.ui.platform.LocalContext.current).let { l -> ExercisePicker(l.filter { e -> e.primary.firstOrNull() == "chest" }, {}, surprise = true, others = l) {} } }
    @Test fun library() = shot("library", scroll = false) { LibraryScreen(it, Modifier) }
    @Test fun maker() = shot("maker", scroll = false) { MakerScreen(it, Modifier) }
    @Test fun wardrobe() = shot("wardrobe", scroll = false) { WardrobeDialog(it) }
    @Test fun workoutRunning() = shot("workout_running", scroll = false) {
        val w = it.workouts.last().copy(id = 99, start = now - 600_000, end = null, steps = it.workouts.last().steps.map { st -> st.copy(sets = st.sets.map { x -> x.copy(done = false) }) })
        WorkoutScreen(it.copy(workouts = it.workouts + w), w, Modifier)
    }
    private fun joinedDay(s: AppState): AppState {
        val at = now - 2 * h
        val gym = Workout(50, at, at + 37 * 60_000L, Activity.WEIGHTS, steps = listOf(Step("Jogging_Treadmill", listOf(SetLog(1205, done = true)), timed = true), Step("Bicycling_Stationary", listOf(SetLog(900, done = true)), timed = true)))
        val run = Workout(51, at + 5 * 60_000L, at + 36 * 60_000L, Activity.RUN, avgHr = 169, maxHr = 188)
        return joinWorkouts(s.copy(workouts = listOf(gym(now - h, 60.0).copy(id = 52, end = now - h / 2), gym, run)), setOf(50L, 51L))
    }
    @Test fun joinedPage() = shot("joined_page", scroll = false, edit = ::joinedDay) { WorkoutPage(it, it.workouts.first { w -> w.id == 50L }) {} }
    @Test fun routines() = shot("routines", edit = { it.copy(routines = listOf(Routine(1, "Pernas", it.workouts.last().steps))) }) { RoutinesPage(it) }
    @Test fun joinDialog() = shot("join_dialog", scroll = false, edit = ::joinedDay) { JoinDialog(it, it.workouts.first { w -> w.id == 50L }, {}) {} }
    @Test fun editPage() = shot("edit_page", scroll = false) { LogEditDialog(it.workouts.last()) {} }
    @Test fun editJoined() = shot("edit_joined", scroll = false, edit = ::joinedDay) { s -> LogEditDialog(s.workouts.first { w -> w.id == 50L }) {} }
    @Test fun foodMoved() = shot("food_moved", scroll = false, edit = { joinedDay(it).copy(food = FoodState(FoodProfile(1990, Sex.MALE, 1))) }) { FoodScreen(it, Modifier) }
    @Test fun workoutPage() = shot("workout_page", scroll = false) { WorkoutPage(it, it.workouts.last()) {} }
    private fun couples(s: AppState, pTurn: Boolean, done: Boolean): Workout {
        val base = s.workouts.last()
        return base.copy(id = 77, start = now - 1_800_000, end = if (done) now else null, partner = 7, pTurn = pTurn,
            steps = base.steps.map { st -> st.copy(sets = st.sets.mapIndexed { j, x -> x.copy(done = done || j == 0) },
                pSets = st.sets.mapIndexed { j, x -> x.copy(kg = (x.kg * 0.7 / 2.5).toInt() * 2.5, reps = x.reps + j, done = done) }) })
    }
    @Test fun couplesRunning() = shot("couples_running", scroll = false) {
        val w = couples(it, pTurn = true, done = false)
        WorkoutScreen(it.copy(workouts = it.workouts + w), w, Modifier)
    }
    @Test fun couplesSummary() = shot("couples_summary", scroll = false) {
        val w = couples(it, pTurn = false, done = true)
        WorkoutSummary(it.copy(workouts = it.workouts + w), 77) {}
    }
    private fun running(s: AppState, steps: List<Step>, at: Int = 0) = Workout(99, now - 600_000, null, Activity.WEIGHTS, focus = "PUSH", place = 2, steps = steps, current = at)
    @Config(qualifiers = "w412dp-h835dp-xxhdpi")
    @Test fun supersetRunning() = shot("superset", scroll = false) {
        val w = running(it, listOf(Step("Barbell_Bench_Press_-_Medium_Grip", List(3) { j -> SetLog(8, 60.0, done = j < 2) }, group = 1), Step("Pullups", List(3) { j -> SetLog(10, done = j < 1) }, group = 1)), 1)
        WorkoutScreen(it.copy(workouts = it.workouts + w), w, Modifier)
    }
    @Config(qualifiers = "w360dp-h640dp-xxhdpi")
    @Test fun cardioKm() = shot("cardio_km", scroll = false) {
        val id = Cardio.RUN.exName.let { n -> ExDb.all(androidx.test.core.app.ApplicationProvider.getApplicationContext()).first { e -> e.name == n }.id }
        val old = Workout(98, now - day, now - day + h, Activity.WEIGHTS, steps = listOf(Step(id, listOf(SetLog(1205, done = true, km = 3.2)), 1200, 1200, timed = true)))
        val w = running(it, listOf(Step(id, listOf(SetLog(1205, km = 3.4)), 1200, 1200, timed = true)))
        WorkoutScreen(it.copy(workouts = it.workouts + old + w), w, Modifier)
    }
    @Test fun runSummary() = shot("run_summary", scroll = false) { WorkoutSummary(it.copy(workouts = it.workouts + Workout(99, now - 1_800_000, now, Activity.RUN, km = 5.2)), 99) {} }
    @Test fun pcDialog() = shot("pc_dialog", screen = true) { PcDialog {} }
    @Test fun joinRunning() = shot("join", scroll = false) { s -> TrainTogetherDialog(s.copy(workouts = s.workouts + Workout(99, now, null, Activity.WEIGHTS)), null, joining = true) {} }
    @Test fun statIcons() = shot("stat") { androidx.compose.foundation.layout.Row { for (d in listOf(150, 48, 24)) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_stat), null, Modifier.size(d.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(androidx.compose.ui.graphics.Color.Black))
        androidx.compose.foundation.Image(LiveNotification.ringPicture(androidx.compose.ui.platform.LocalContext.current, it, .6f, 0xFF3E7D4F.toInt()).asImageBitmap(), null, Modifier.size(96.dp)) } }
    @Test fun appIcon() = shot("icon") { androidx.compose.foundation.layout.Box(Modifier.size(300.dp)) { for (r in listOf(R.drawable.ic_bg, R.drawable.ic_fg)) androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(r), null, Modifier.size(300.dp)) } }
    @Test fun seriousHabits() = shot("serious_habits", scroll = false, serious = true) { HabitsScreen(it, Modifier) }
    @Test fun seriousMe() = shot("serious_me", scroll = false, serious = true) { MeScreen(it, Modifier, 0) {} }
    @Test fun trainTogether() = shot("train_together", scroll = false) { TrainTogetherDialog(it, {}) {} }
    @Test fun arrangeHome() { editingScreen.value = "home"; shot("home_edit", scroll = false) { HomeScreen(it, Modifier) {} } }

    // Every Me area opened, every dialog, the VIP coats and the glass at several levels: for the PT/EN look check.
    @Test fun meAreas() {
        val areas = listOf(R.string.me_cavy, R.string.me_goals, R.string.me_fasting, R.string.me_water, R.string.me_steps, R.string.me_notifications,
            R.string.es_week, R.string.es_places, R.string.es_defaults, R.string.es_alerts, R.string.es_lists, R.string.me_modules, R.string.me_look,
            R.string.serious_mode, R.string.hc_title, R.string.me_backup, R.string.health_title, R.string.me_reset, R.string.me_about)
        val s = state()
        rule.mainClock.autoAdvance = false
        var area by androidx.compose.runtime.mutableStateOf<Int?>(null)
        rule.setContent { CavyTheme(DarkMode.LIGHT, Palette.HAY, false) { Surface { androidx.compose.runtime.key(area) { MeScreen(s, Modifier, 0, area) {} } } } }
        for (a in areas) {
            area = a
            rule.mainClock.advanceTimeBy(1500)
            rule.onRoot().captureRoboImage("build/shots/${pre}me_area_${org.robolectric.RuntimeEnvironment.getApplication().resources.getResourceEntryName(a)}.png")
            textIssues("me_area_" + org.robolectric.RuntimeEnvironment.getApplication().resources.getResourceEntryName(a))
        }
    }
    private fun withFur(f: Fur): (AppState) -> AppState = { it.copy(profile = it.profile!!.copy(fur = f), settings = it.settings.copy(vip = true)) }
    @Test fun meOscar() = shot("me_oscar", scroll = false, edit = withFur(Fur.OSCAR)) { MeScreen(it, Modifier, 0) {} }
    @Test fun meNelito() = shot("me_nelito", scroll = false, edit = withFur(Fur.NELITO)) { MeScreen(it, Modifier, 0) {} }
    @Test fun cavyMaker() = shot("cavy_maker", screen = true, edit = withFur(Fur.OSCAR)) { CavyMakerDialog(it) {} }
    // New cowboy hat next to other hats, plus recoloured items (1.36).
    @Test fun hats() = shot("hats") { s ->
        val base = cavyLook(s, now, java.time.ZoneId.systemDefault()).copy(body = true)
        for (row in listOf(listOf("cowboy_hat" to null, "cowboy_hat" to 0xFF2B2118.toInt(), "top_hat" to null), listOf("beanie" to 0xFFE8505B.toInt(), "witch_hat" to 0xFF6BC57A.toInt(), "cap" to 0xFFFFC93C.toInt())))
            androidx.compose.foundation.layout.Row { for ((id, c) in row) CavyView(base.copy(outfit = mapOf("HAT" to id, "NECK" to "scarf"), tints = listOfNotNull(c?.let { id to it }, c?.let { "scarf" to it }).toMap()), Modifier.size(130.dp), force = true) }
    }
    // The share picture of a long couples workout: every set, partner sets, the picture grows taller.
    @Test fun shareCard() {
        assumeTrue(System.getProperty("shots") == "true")
        val s = state()
        val w = gym(now - h, 60.0).let { g -> g.copy(partner = 7, steps = (g.steps + g.steps + g.steps).map { it.copy(sets = List(5) { i -> SetLog(8, 60.0 + i * 2.5, done = true) }, pSets = List(5) { SetLog(10, 30.0, done = true) }) }) }
        val bmp = workoutCard(org.robolectric.RuntimeEnvironment.getApplication(), s, w, true, CardBg(0xFFF2A65A.toInt(), 0xFFE8505B.toInt(), 0xFFFFFFFF.toInt()))
        java.io.File("build/shots").mkdirs()
        java.io.File("build/shots/${pre}share_card.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
    // A middle-size workout: should fit the 9:16 picture with the small cavy, records marked per set.
    @Test fun shareCardFits() {
        assumeTrue(System.getProperty("shots") == "true")
        val s = state()
        val w = gym(now - h, 70.0).let { g -> g.copy(steps = (g.steps + g.steps.take(2)).map { it.copy(sets = List(4) { i -> SetLog(8, 70.0 + i * 2.5, done = true) }) }) }
        val bmp = workoutCard(org.robolectric.RuntimeEnvironment.getApplication(), s, w, true, CardBg(0xFFF2A65A.toInt(), 0xFFE8505B.toInt(), 0xFFFFFFFF.toInt()))
        java.io.File("build/shots/${pre}share_fits.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
    // Food tab (1.37): setup before, then a day with meals (foods, eating out, one with nothing logged).
    private fun planned(s: AppState): AppState {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val st = s.copy(food = FoodState(FoodProfile(1990, Sex.MALE, 1), prefs = FoodPrefs(slots = setOf('b', 'l', 'a', 'd'))))
        val foods = FoodDb.all(ctx, st).associateBy { it.id }
        val plan = makePlan(java.time.LocalDate.now(), MealDb.options(ctx, st), Diet.BALANCED, st.food.prefs, foods, 2200)
        return st.copy(food = st.food.copy(plan = plan.mapIndexed { i, p -> if (i == 1) p.copy(out = true) else p }, have = setOf("u171413"), bought = setOf("u170457")))
    }
    @Test fun foodPlan() = shot("food_plan", scroll = false, edit = ::planned) { FoodScreen(it, Modifier) }
    @Test fun foodShopping() = shot("food_shopping", screen = true, edit = ::planned) { s ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        ShoppingDialog(s, MealDb.options(ctx, s).associateBy { it.key }, FoodDb.all(ctx, s).associateBy { it.id }) {}
    }
    @Test fun foodMealPage() = shot("food_meal_page", screen = true, edit = ::planned) { s ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val o = MealDb.options(ctx, s).first { it.key == "b:bacalhau_bras" }
        val swapped = MealDb.options(ctx, s, FoodPrefs(dislikes = setOf("u170000"))).first { it.key == o.key }
        MealPage(swapped, Planned(java.time.LocalDate.now().toString(), 'd', o.key, 1.2), {}, {}, {}, onLog = {})
    }
    @Test fun foodPlanPage() = shot("food_plan_page", screen = true, edit = ::planned) { s ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        val days = s.food.plan.map { it.day }.distinct()
        PlanPage(s, days, MealDb.options(ctx, s).associateBy { it.key }, java.time.LocalDate.now(), {}, {}, { _, _, _ -> }, {}, {}, {}, {})
    }
    @Test fun foodPrefs() = shot("food_prefs", screen = true, edit = ::planned) { s ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        PrefsDialog(s, FoodDb.all(ctx, s).associateBy { it.id }, {}) {}
    }
    @Test fun foodSetup() = shot("food_setup", scroll = false) { FoodScreen(it, Modifier) }
    @Test fun foodToday() = shot("food_today", scroll = false, edit = { s ->
        val rice = Food("u1", "White rice", "Arroz branco", "grain", 130.0, 2.7, 28.2, 0.3)
        val chicken = Food("u2", "Chicken breast", "Peito de frango", "meat", 165.0, 31.0, 0.0, 3.6)
        val today = java.time.LocalDate.now()
        fun t(h: Int) = today.atTime(h, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        s.copy(food = FoodState(FoodProfile(1990, Sex.MALE, 1)), meals = listOf(Meal(t(8), t(8)),
            Meal(t(13), t(13), foods = listOf(entryOf(rice, 180.0, "White rice"), entryOf(chicken, 150.0, "Chicken breast"), quickEntry("Custard tart", 210.0))),
            Meal(t(14), t(14), kcal = 800, out = true, note = "Tasca do Zé")))
    }) { FoodScreen(it, Modifier) }
    // Open mouth (hungry) has no "w" over it; calm one keeps it.
    @Test fun mouths() = shot("mouths") { s ->
        val base = cavyLook(s, now, java.time.ZoneId.systemDefault()).copy(thirsty = false, headband = false, cheeks = 0f, outfit = emptyMap())
        androidx.compose.foundation.layout.Row { for (m in listOf(Mood.RUMBLING, Mood.CALM, Mood.PEEKISH)) CavyView(base.copy(mood = m), Modifier.size(170.dp), force = true) }
    }
    @Test fun glasses() = shot("glasses") {
        androidx.compose.foundation.layout.Row { for (f in listOf(0f, 0.5f, 0.9f, 1f, 1.4f)) GlassView(f, Modifier.padding(4.dp).size(70.dp)) }
    }
    @Test fun water() = shot("d_water", screen = true) { WaterDialog(null, 250, {}) {} }
    // Dialogs with a focused text box (end fast, meal, weight, partner, log edit, own exercise) never go idle here: check them on the phone.
    @Test fun today() = shot("d_today", screen = true) { TodayDialog({}) { _, _ -> } }
    @Test fun steps() = shot("d_steps", screen = true) { StepsDialog(it) {} }
    @Test fun licences() = shot("d_licences", screen = true) { LicencesDialog {} }
    @Test fun moods() = shot("d_moods", screen = true) { MoodsDialog {} }
    @Test fun weightMap() = shot("d_weight_map", screen = true) { WeightMapDialog(it) {} }
    @Test fun share() = shot("d_share", screen = true) { ShareDialog(it, it.workouts.last()) {} }
    @Test fun onboarding() = shot("onboarding", scroll = false) { Onboarding() }
    @Test fun vipBig() = shot("vip_big", edit = withFur(Fur.OSCAR)) { s ->
        CavyView(cavyLook(s, now, java.time.ZoneId.systemDefault()), Modifier.size(360.dp))
        CavyView(cavyLook(s.copy(profile = s.profile!!.copy(fur = Fur.NELITO)), now, java.time.ZoneId.systemDefault()), Modifier.size(360.dp))
    }
    @Test fun homeRing() = shot("home_ring", scroll = false, halves = false, edit = { s ->
        val f = Fast(99, now - 10 * h, null, 16 * 60)
        logStairs(s.copy(fasts = s.fasts + f, drinks = listOf(Drink(5, now - 8 * h, 250), Drink(6, now - 3 * h, 330)),
            hunger = listOf(HungerTap(now - 5 * h, 99)), doseLogs = listOf(DoseLog(1, now - 7 * h, now - 7 * h, true)),
            workouts = s.workouts + Workout(500, now - 6 * h, now - 5 * h, Activity.RUN)), 4, now - 2 * h)
    }) { HomeScreen(it, Modifier) {} }
    @Test fun stairs() = shot("d_stairs", screen = true) { StairsDialog(it) {} }
    @Test fun stairsPage() = shot("stairs_page", screen = true) {
        val now = System.currentTimeMillis(); val d = 86_400_000L
        val ws = (0 until 1).map { k -> Workout(9000L + k, now - k * d, now - k * d + 60_000, Activity.STAIRS, flights = 4 + (k * 7) % 9) }
        StairsPage(it.copy(workouts = it.workouts + ws))
    }
    private val diab: (AppState) -> AppState = { s ->
        val f = Fast(99, now - 10 * h, null, 16 * 60)
        addGlucose(addGlucose(s.copy(fasts = s.fasts + f, settings = s.settings.copy(modulesOn = setOf("DIABETES"), diabType = 1, diabMeds = setOf("insulin"))), 112, now - 6 * h), 84, now - h)
    }
    @Test fun glucoseHome() = shot("home_glucose", scroll = false, halves = false, edit = diab) { HomeScreen(it, Modifier) {} }
    @Test fun glucoseLow() = shot("d_glucose_low", screen = true, edit = diab) { GlucoseWarnDialog(it, GlucoseWarn(GlucoseAlert.LOW)) {} }
    @Test fun glucoseUrgent() = shot("d_glucose_urgent", screen = true, edit = diab) { GlucoseWarnDialog(it, GlucoseWarn(GlucoseAlert.URGENT_LOW, KetoneAlert.RED)) {} }
    @Test fun diabSetup() = shot("d_diab_setup", screen = true) { DiabetesSetupDialog(it) }
    private val couplesDone: (AppState) -> AppState = { s ->
        val w = couples(s, pTurn = false, done = true).copy(end = now - h)
        s.copy(workouts = s.workouts + w, settings = s.settings.copy(mainPartner = 7))
    }
    @Test fun workoutsCouples() = shot("workouts_couples", edit = couplesDone) { WorkoutsTab(it) }
    // The gym workout must fit a real phone screen without scrolling (height minus the bottom bar).
    @Config(qualifiers = "w412dp-h835dp-xxhdpi")
    @Test fun workoutFits() = shot("workout_fit", scroll = false) {
        val w = it.workouts.last().copy(id = 99, start = now - 600_000, end = null, steps = it.workouts.last().steps.map { st -> st.copy(sets = st.sets.map { x -> x.copy(done = false) }) })
        WorkoutScreen(it.copy(workouts = it.workouts + w), w, Modifier)
    }
    @Config(qualifiers = "w360dp-h560dp-xxhdpi")
    @Test fun workoutFitsSmall() = shot("workout_fit_small", scroll = false) {
        val w = it.workouts.last().copy(id = 99, start = now - 600_000, end = null, steps = it.workouts.last().steps.map { st -> st.copy(sets = st.sets.map { x -> x.copy(done = false) }) })
        WorkoutScreen(it.copy(workouts = it.workouts + w), w, Modifier)
    }
    @Config(qualifiers = "w412dp-h835dp-xxhdpi")
    @Test fun couplesTogetherFits() = shot("couples_fit", scroll = false) {
        val w = couples(it, pTurn = false, done = false).let { x -> x.copy(steps = x.steps.mapIndexed { k, st -> if (k == 0) st.copy(together = true) else st }) }
        WorkoutScreen(it.copy(workouts = it.workouts + w), w, Modifier)
    }
    @Config(qualifiers = "w412dp-h835dp-xxhdpi")
    @Test fun couplesTheirSide() {
        // After my Done it is Ana's turn: the screen switches to her side by itself.
        shot("couples_their_side", scroll = false) { WorkoutScreen(it.copy(workouts = it.workouts + couples(it, pTurn = true, done = false)), couples(it, pTurn = true, done = false), Modifier) }
        viewOther.value = null
    }
    @Test fun couplesTogether() = shot("couples_together", scroll = false) {
        val w = couples(it, pTurn = false, done = false).let { x -> x.copy(steps = x.steps.mapIndexed { k, st -> if (k == 0) st.copy(together = true) else st }) }
        WorkoutScreen(it.copy(workouts = it.workouts + w), w, Modifier)
    }
}
