package com.cavylife

import androidx.compose.foundation.interaction.collectIsDraggedAsState
import kotlinx.coroutines.isActive
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.sp
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.ZoneId

enum class Tab { HOME, PROGRESS, HABITS, FOOD, ME }

/** The mini games device, opened from the normal app (long-press the Home cavy, or Me > Your cavy > Games). */
val gamesOpen = mutableStateOf(false)

/** Set from outside the screen (exercise widget) to switch tabs. */
val openTab = mutableStateOf<Tab?>(null)

/** Undo bar shared by every tab (e.g. a deleted log entry). */
val appSnack = androidx.compose.material3.SnackbarHostState()

/** Shows [text] with Undo for 8 s; [undo] runs if it is tapped. */
suspend fun offerUndo(text: String, undoLabel: String, undo: () -> Unit) {
    appSnack.currentSnackbarData?.dismiss()
    val r = kotlinx.coroutines.withTimeoutOrNull(8_000) { appSnack.showSnackbar(text, undoLabel, duration = androidx.compose.material3.SnackbarDuration.Indefinite) }
    if (r == null) appSnack.currentSnackbarData?.dismiss()
    if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) undo()
}

@Composable
fun AppScreen(saved: AppState) {
    val shownIn = androidx.compose.ui.platform.LocalContext.current
    val s = remember(saved, androidx.compose.ui.platform.LocalConfiguration.current) { saved.copy(habits = saved.habits.localized(shownIn)) }
    var tab by rememberSaveable { mutableStateOf(if (s.activeWorkout != null) Tab.HABITS else Tab.HOME) }
    var info by rememberSaveable { mutableStateOf<Int?>(null) } // open "How fasting works": stage ordinal, or -1 for the top
    // Notifications off (e.g. after restoring a backup, which skips setup): ask on open. Android stops asking after two refusals.
    val notifAsk = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { App.instance.refresh() }
    LaunchedEffect(Unit) {
        if (s.profile != null && android.os.Build.VERSION.SDK_INT >= 33 && !Alarms.canNotify(App.instance)) notifAsk.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
    // The third tab is Habits; the exercise screens open inside it, and right away while a workout is on or with Habits switched off.
    val working = s.activeWorkout != null
    LaunchedEffect(working) { if (working) exerciseOpen.value = true }
    val exercising = s.has(Module.EXERCISE) && (exerciseOpen.value || working || !s.has(Module.HABITS))
    val pending = openTab.value
    LaunchedEffect(pending) { if (pending != null) { tab = pending; info = null; openTab.value = null } }
    // Rest over while the app is open (any tab): beep here; the alarm skips its notification then.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(s.restUntil) {
        val left = s.restUntil - System.currentTimeMillis()
        if (left <= 0) return@LaunchedEffect
        if (s.settings.restSound && s.settings.restWarn && left > 3_500) {
            kotlinx.coroutines.delay(left - 3_000)
            repeat(3) { Sounds.tick(); kotlinx.coroutines.delay(1_000) }
        } else kotlinx.coroutines.delay(left)
        restAlert(ctx)
    }
    if (s.has(Module.WARDROBE) && !s.serious()) Rewards(s) // serious mode: still earned, shown later
    val tabs = visibleTabs(s)
    LaunchedEffect(tabs) { if (tab !in tabs) tab = Tab.HOME } // its module was just switched off
    // Not only in diabetic mode (they were inside its block, so the heart page and the scale screenshot never showed for others).
    if (heartPageOpen.value) HeartPage(s) { heartPageOpen.value = false }
    if (compPageOpen.value) CompPage(s)
    CompImport()
    if (stepsOpen.value) StepsDialog(s) { stepsOpen.value = false }
    if (stairsPage.value) StairsPage(s) // before the stairs question, so "+ Stairs" on the page opens on top
    if (stairsOpen.value) StairsDialog(s) { stairsOpen.value = false }
    if (readingPage.value) ReadingPage(s)
    if (readOpen.value) ReadDialog(s) { readOpen.value = false }
    if (cravingsPage.value) CravingsPage(s)
    if (shoppingPage.value) ShoppingPage(s)
    HabitDialogs(s)
    TaskPages(s)
    NotePages(s)
    if (shopAddOpen.value) ShopPicker(s) { shopAddOpen.value = false }
    // Diabetic mode: first-time setup (doctor note, type, medicines), readings, warnings, and asking at fast/workout start and end.
    if (s.has(Module.DIABETES)) {
        if (s.settings.diabType == 0) DiabetesSetupDialog(s)
        glucoseAsk.value?.let { tag -> GlucoseDialog(s, tag) { glucoseAsk.value = null } }
        glucoseWarn.value?.let { w -> GlucoseWarnDialog(s, w) { glucoseWarn.value = null } }
        if (glucosePageOpen.value) GlucosePage(s) { glucosePageOpen.value = false }
        val fastId = s.activeFast?.id
        var prevFast by remember { mutableStateOf(fastId) }
        LaunchedEffect(fastId) {
            if (fastId != prevFast && "fast" in s.settings.diabPrompts) glucoseAsk.value = if (fastId != null) "fast_start" else "fast_end"
            prevFast = fastId
        }
        val wId = s.activeWorkout?.takeIf { it.activity != Activity.STAIRS }?.id
        var prevW by remember { mutableStateOf(wId) }
        LaunchedEffect(wId) {
            if (wId != prevW && "workout" in s.settings.diabPrompts) glucoseAsk.value = if (wId != null) "workout_start" else "workout_end"
            prevW = wId
        }
    }
    // After an update: what changed, once.
    val newNotes = notesToShow(s.settings.notesSeen, BuildConfig.VERSION_CODE)
    if (newNotes.isNotEmpty()) ReleaseNotesDialog(s, newNotes) {
        App.store.update { it.copy(settings = it.settings.copy(notesSeen = BuildConfig.VERSION_CODE)) }
    } else if (s.profile != null) { LevelUpPopup(s); RecapPopup(s); HintPopup() } // one popup at a time: notes first
    // Tamagotchi mode: the whole app is the pet device (the dialogs above still open over it).
    if (s.petOn()) { TamaScreen(s); return }
    if (gamesOpen.value) androidx.compose.ui.window.Dialog({ gamesOpen.value = false }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        LaunchedEffect(Unit) { TamaUi.reset(); TamaUi.go("games") }
        TamaScreen(s, gamesOnly = true) { gamesOpen.value = false; TamaUi.reset() }
    }
    var meReset by rememberSaveable { mutableIntStateOf(0) } // tapping Me again (or from elsewhere) returns to the Me list
    // Back: inner pages handle it first (their handlers come later); then info page → Home tab → press twice to exit.
    var armed by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(info != null) { info = null }
    androidx.activity.compose.BackHandler(info == null && tab != Tab.HOME) { tab = Tab.HOME }
    androidx.activity.compose.BackHandler(info == null && tab == Tab.HABITS && exercising && !working && s.has(Module.HABITS)) { exerciseOpen.value = false }
    androidx.activity.compose.BackHandler(info == null && tab == Tab.HOME && !armed) {
        armed = true
        android.widget.Toast.makeText(ctx, R.string.back_again, android.widget.Toast.LENGTH_SHORT).show()
    }
    LaunchedEffect(armed) { if (armed) { kotlinx.coroutines.delay(2000); armed = false } }
    Scaffold(
        topBar = { UpdateBanner() },
        snackbarHost = { androidx.compose.material3.SnackbarHost(appSnack) },
        bottomBar = {
            NavigationBar {
                for (t in tabs) NavigationBarItem(
                    selected = tab == t, onClick = {
                        // A bottom-bar tap always lands on that menu's main page (closes library, maker, settings areas).
                        // Tapping the menu already on its main page scrolls it back to the top.
                        val sub = info != null || (t == Tab.HABITS && (libraryOpen.value || makerOpen.value || exercising && !working && s.has(Module.HABITS))) || (t == Tab.ME && meAreaOpen.value)
                        if (tab == t && !sub) scrollTop[t] = (scrollTop[t] ?: 0) + 1
                        // The secret way in: 10 taps on Home within 4 s.
                        if (t == Tab.HOME && !s.serious() && homeTaps.tap(System.currentTimeMillis())) { switchTama(true); return@NavigationBarItem }
                        tab = t; info = null
                        barTap.value = t to ((barTap.value?.second ?: 0) + 1)
                        when (t) { Tab.ME -> meReset++; Tab.HABITS -> { libraryOpen.value = false; makerOpen.value = false; if (!working) exerciseOpen.value = false }; else -> {} }
                    },
                    // One line always: a long word (Progresso, Exercício) shrinks a little instead of breaking.
                    icon = { Icon(if (t == Tab.HABITS && !s.has(Module.HABITS)) Icons.Rounded.FitnessCenter else if (t == Tab.ME && s.serious()) Icons.Rounded.Person else t.icon, null) }, label = { Text(stringResource(if (t == Tab.HABITS && !s.has(Module.HABITS)) R.string.tab_exercise else t.label), maxLines = 1, softWrap = false,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize)) },
                )
            }
        },
    ) { pad ->
        val m = Modifier.padding(pad).fillMaxSize()
        val openInfo = info
        @Composable fun page(t: Tab, f: Modifier) = when (t) {
            Tab.HOME -> HomeScreen(s, f) { info = it.ordinal }
            Tab.PROGRESS -> ProgressScreen(s, f)
            Tab.HABITS -> if (!exercising) HabitsScreen(s, f) else androidx.compose.foundation.layout.Column(f) {
                if (s.has(Module.HABITS) && !working && !libraryOpen.value && !makerOpen.value) androidx.compose.material3.TextButton({ exerciseOpen.value = false }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null); Text(" " + stringResource(R.string.tab_habits)) }
                ExerciseScreen(s, Modifier.fillMaxSize())
            }
            Tab.FOOD -> FoodScreen(s, f)
            Tab.ME -> MeScreen(s, f, meReset) { info = -1 }
        }
        if (openInfo != null) FastingInfo(Stage.entries.getOrNull(openInfo), m) { info = null }
        else if (s.settings.mainSwipe) {
            // Swipe between main tabs: inner pagers (Progress, Exercise) scroll first, then hand the swipe over at their last page.
            val pager = androidx.compose.foundation.pager.rememberPagerState(tabs.indexOf(tab).coerceAtLeast(0)) { tabs.size }
            mainPager = pager; mainTabs = tabs
            androidx.compose.runtime.DisposableEffect(pager) { onDispose { if (mainPager === pager) mainPager = null } }
            FollowTab(pager, tab, tabs) { tab = it }
            SnapWhenStuck(pager)
            // Workout, maker and library have their own side swipes.
            val busy = s.activeWorkout != null || makerOpen.value || libraryOpen.value
            androidx.compose.foundation.pager.HorizontalPager(pager, m, beyondViewportPageCount = 1, flingBehavior = easySwipe(pager), key = { tabs[it].ordinal }, // a page keeps its state when a module hides another tab
                 userScrollEnabled = !(busy && tab == Tab.HABITS), verticalAlignment = Alignment.Top) { i ->
                page(tabs[i], Modifier.fillMaxSize())
            }
        }
        else androidx.compose.animation.AnimatedContent(tab, m, label = "tabs", transitionSpec = { slideFade(targetState.ordinal > initialState.ordinal) }) { t ->
            page(t, Modifier.fillMaxSize())
        }
    }
}

private val Tab.icon get() = when (this) {
    Tab.HOME -> Icons.Rounded.Home; Tab.PROGRESS -> Icons.Rounded.ShowChart
    Tab.HABITS -> Icons.Rounded.TaskAlt; Tab.FOOD -> Icons.Rounded.Restaurant; Tab.ME -> Icons.Rounded.Pets
}
private val Tab.label get() = when (this) {
    Tab.HOME -> R.string.tab_home; Tab.PROGRESS -> R.string.tab_progress
    Tab.HABITS -> R.string.tab_habits; Tab.FOOD -> R.string.tab_food; Tab.ME -> R.string.tab_me
}



/** A bottom-bar tap moves the pager; a swipe moves the tab. Never animates while a finger is moving the pages (that fought the swipe). */
@Composable
fun FollowTab(pager: androidx.compose.foundation.pager.PagerState, tab: Tab, tabs: List<Tab>, set: (Tab) -> Unit) {
    // Only a finger counts as "moving": while the pages still slide from the tap before, a new tap must win.
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    var going by remember { mutableStateOf(false) } // a tap is moving the pages: where they pass is not a choice
    LaunchedEffect(tab, tabs) {
        val i = tabs.indexOf(tab)
        if (i < 0 || dragged || pager.settledPage == i && !pager.isScrollInProgress) return@LaunchedEffect
        going = true
        try { pager.goTo(i) } finally { if (isActive) going = false } // cancelled by the next tap: that one goes on
    }
    LaunchedEffect(pager.settledPage, going) { if (!going) tabs.getOrNull(pager.settledPage)?.let { if (it != tab) set(it) } }
}

/** Slides to the page next door; a page further away opens at once (sliding there had to draw every page between, and looked stuck). */
suspend fun androidx.compose.foundation.pager.PagerState.goTo(i: Int) =
    if (kotlin.math.abs(currentPage - i) <= 1) animateScrollToPage(i) else scrollToPage(i)

/** The main-tab pager while main swipe is on (null otherwise). */
var mainPager: androidx.compose.foundation.pager.PagerState? = null

/** The main tabs in [mainPager]'s pages (some can be hidden by modules). */
var mainTabs: List<Tab> = Tab.entries

/** Swiping into a main tab that has its own tabs: land on its tab on the side you came from (first from the left, [last] from the right). */
fun entryPage(me: Tab, last: Int): Int? {
    val from = mainPager?.settledPage?.let { mainTabs.getOrNull(it)?.ordinal } ?: return null
    return when { from < me.ordinal -> 0; from > me.ordinal -> last; else -> null }
}

/**
 * While another main tab is showing, keep [pager] on the inner tab facing it (first if it is to the left, [last] if to
 * the right), so the next swipe in lands there: Home → Progress opens Fasts, Exercise → Progress opens the last tab.
 */
@Composable
fun FaceTheSwipe(me: Tab, pager: androidx.compose.foundation.pager.PagerState, last: Int) {
    // A bottom-bar tap always opens the first inner tab (only a swipe lands on the facing side).
    val tap = barTap.value
    LaunchedEffect(tap) { if (tap?.first == me) pager.scrollToPage(0) }
    val mp = mainPager ?: return
    LaunchedEffect(mp.settledPage) {
        val at = mainTabs.getOrNull(mp.settledPage)?.ordinal ?: return@LaunchedEffect
        if (at == me.ordinal) { if (barTap.value?.first == me) barTap.value = null; return@LaunchedEffect }
        pager.scrollToPage(if (at < me.ordinal || barTap.value?.first == me) 0 else last)
    }
}

/** The last bottom-bar tap: which menu, and a count so tapping the same one again still counts. */
val barTap = androidx.compose.runtime.mutableStateOf<Pair<Tab, Int>?>(null)

/**
 * Where a swipe that stopped between pages should finish: the page in the direction of the drag once it moved more than
 * 15 % of a page from [settled], else back to [settled]. [at] is the position in pages (page + offset fraction).
 * (An inner pager at its edge keeps the fling, so the main pager only gets the drag: nearest-page snapping sent short
 * swipes back.)
 */
fun snapTarget(settled: Int, at: Float, pages: Int): Int = when {
    at - settled > 0.15f -> settled + 1
    settled - at > 0.15f -> settled - 1
    else -> settled
}.coerceIn(0, pages - 1)

/**
 * For an inner pager (tabs inside a main tab): a swipe that moved the inner tabs stays inside, even when it runs past
 * their last tab. Only a swipe that starts at the edge moves on to the next main tab (else one long swipe jumped
 * Body → Insights → next menu).
 */
@Composable
fun Modifier.keepSwipeInside(): Modifier {
    val conn = androidx.compose.runtime.remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var moved = false
            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset,
                                      source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (consumed.x != 0f) moved = true
                return if (moved) androidx.compose.ui.geometry.Offset(available.x, 0f) else androidx.compose.ui.geometry.Offset.Zero
            }
            override suspend fun onPostFling(consumed: androidx.compose.ui.unit.Velocity, available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                val keep = moved; moved = false
                return if (keep) available else androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }
    return this.then(Modifier.nestedScroll(conn))
}

/** Slow swipes change page once dragged 15 % of the way (default is half), so a swipe handed over from an inner pager is not sent back. */
@Composable
fun easySwipe(pager: androidx.compose.foundation.pager.PagerState) =
    androidx.compose.foundation.pager.PagerDefaults.flingBehavior(pager, snapPositionalThreshold = 0.15f)

/** A swipe that ends between two pages (an interrupted fling) finishes in the direction it was going instead of staying halfway. */
@Composable
fun SnapWhenStuck(pager: androidx.compose.foundation.pager.PagerState) {
    LaunchedEffect(pager) {
        androidx.compose.runtime.snapshotFlow { pager.isScrollInProgress }.collect { moving ->
            if (!moving && kotlin.math.abs(pager.currentPageOffsetFraction) > 0.001f) {
                kotlinx.coroutines.delay(80)
                if (!pager.isScrollInProgress && kotlin.math.abs(pager.currentPageOffsetFraction) > 0.001f)
                    pager.animateScrollToPage(snapTarget(pager.settledPage, pager.currentPage + pager.currentPageOffsetFraction, pager.pageCount))
            }
        }
    }
}

/** Bumped when the bottom-bar menu already on screen is tapped again: its page scrolls back to the top. */
val scrollTop = androidx.compose.runtime.mutableStateMapOf<Tab, Int>()

/** A list state that jumps back to the top whenever one of [keys] (a search, a filter) changes. */
@Composable
fun rememberTopList(vararg keys: Any?): androidx.compose.foundation.lazy.LazyListState {
    val st = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(*keys) { st.scrollToItem(0) }
    return st
}

/** A page's scroll state that goes back to the top when its menu is tapped again. */
@Composable
fun rememberTopScroll(tab: Tab): androidx.compose.foundation.ScrollState {
    val st = androidx.compose.foundation.rememberScrollState()
    val n = scrollTop[tab] ?: 0
    LaunchedEffect(n) { if (n > 0) st.animateScrollTo(0) }
    return st
}
