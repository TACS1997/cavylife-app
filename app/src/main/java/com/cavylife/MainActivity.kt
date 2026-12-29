package com.cavylife

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() { // AppCompat: in-app language on Android 11-12
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleStart(intent)
        Rescue.check(this)
        setContent {
            val s by App.store.state.collectAsStateWithLifecycle()
            if (Rescue.open.value) { androidx.compose.material3.MaterialTheme { Surface { RescueScreen(s) } }; return@setContent }
            // While a workout runs the screen stays on (setting, on by default): no unlocking between sets.
            val view = androidx.compose.ui.platform.LocalView.current
            val keepOn = s.settings.screenOnWorkout && s.workouts.any { it.end == null }
            androidx.compose.runtime.DisposableEffect(keepOn) { view.keepScreenOn = keepOn; onDispose { view.keepScreenOn = false } }
            CavyTheme(s.settings.dark, s.settings.palette, s.serious(), s.settings.calm) {
                // Tamagotchi mode: every screen and dialog of the app in the pixel style (LCD colours, pixel font).
                val tama = s.settings.tama.on && s.profile != null
                @Composable fun content() = Surface {
                    // Debug only: `am start ... --ez preview true` shows every cavy look.
                    if (BuildConfig.DEBUG && intent.getBooleanExtra("preview", false)) CavyPreview()
                    else if (s.profile == null) Onboarding() else AppScreen(s)
                }
                if (tama) PixelTheme(s.settings.tama.lcd) { content() } else content()
            }
        }
    }

    // Each time the app comes to the front, the tips change.
    override fun onStart() { super.onStart(); newTips(); noteBack(); purgeNotes(this) }
    override fun onStop() { super.onStop(); noteLeave() }

    // Permission may have been granted in settings meanwhile: put the live notification back.
    // Also pick up new Health Connect weights.
    override fun onResume() {
        super.onResume()
        App.instance.foreground = true
        App.instance.refresh()
        val today = java.time.LocalDate.now().toString() // a new day the app was opened (fun badge)
        if (App.store.state.value.settings.lastOpen != today)
            App.store.update { it.copy(settings = it.settings.copy(openDays = it.settings.openDays + 1, lastOpen = today)) }
        lifecycleScope.launch { runCatching { Health.importAll(this@MainActivity) } }
        if (App.store.state.value.settings.healthConnect) Health.scheduleBackground(this) // kept if already there
        // Steps were behind other apps: they only updated when the app was opened. Now they follow every minute while it is open.
        stepsJob?.cancel()
        stepsJob = lifecycleScope.launch { while (true) { kotlinx.coroutines.delay(60_000); runCatching { Health.refreshSteps(this@MainActivity) } } }
    }

    private var stepsJob: kotlinx.coroutines.Job? = null

    override fun onPause() {
        super.onPause()
        stepsJob?.cancel()
        App.instance.foreground = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleStart(intent)
    }

    /** Coming from a widget: tasks or notes left open would cover the page asked for. */
    private fun closePages() { tasksPage.value = false; taskPage.value = null; notesPage.value = false; notePage.value = null }

    /** Tasks and notes live in Habits: going back from them lands there, as if opened in the app. */
    private fun overHabits() { closePages(); exerciseOpen.value = false; openTab.value = Tab.HABITS }

    /** Exercise widget button: start that activity (unless one is running) and show the Exercise tab. */
    private fun handleStart(i: Intent?) {
        // Text or a link shared from another app: a new note.
        if (i?.action == Intent.ACTION_SEND && i.type?.startsWith("text/") == true && i.hasExtra(Intent.EXTRA_TEXT)) {
            val text = i.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty().trim().take(20_000)
            if (text.isNotEmpty() && App.store.state.value.profile != null) openNewNote(Note(0, i.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().trim().take(200), text))
            i.action = null
        }
        // From the notes widget: a note, a new one (-1) or the board (0).
        if (i?.hasExtra("note") == true && App.store.state.value.profile != null) {
            val id = i.getLongExtra("note", 0); i.removeExtra("note"); overHabits()
            if (id < 0) openNewNote() else { notesPage.value = true; notePage.value = id.takeIf { it > 0 } }
        }
        // A routine a friend shared: save it.
        if (i?.action == Intent.ACTION_VIEW || i?.action == Intent.ACTION_SEND) {
            val uri = i.data ?: androidx.core.content.IntentCompat.getParcelableExtra(i, Intent.EXTRA_STREAM, android.net.Uri::class.java)
            if (uri != null && i.type?.startsWith("image/") == true) { compImage.value = uri; openTab.value = Tab.PROGRESS } // a Renpho screenshot: read it
            else if (uri != null && App.store.state.value.profile != null) {
                val name = importRoutineFile(this, uri)
                android.widget.Toast.makeText(this, if (name != null) getString(R.string.routine_imported, name) else getString(R.string.routine_bad), android.widget.Toast.LENGTH_LONG).show()
                if (name != null) { exercisePage.intValue = 0; openExercise() }
            }
            i.action = null
        }
        // `--es tab EXERCISE`: just open a tab (EXERCISE is inside Habits) (used to check screens over adb); `--es wardrobe 2` opens the wardrobe on that tab.
        i?.getStringExtra("tab")?.let { t -> i.removeExtra("tab"); closePages(); if (t == "EXERCISE") openExercise() else runCatching { Tab.valueOf(t) }.getOrNull()?.let { openTab.value = it } }
        i?.getStringExtra("wardrobe")?.toIntOrNull()?.let { wardrobeTab.intValue = it; wardrobeOpen.value = true; i.removeExtra("wardrobe") }
        // From the tasks widget or a reminder: the tasks page, and on it the task.
        if (i?.hasExtra("task") == true && App.store.state.value.profile != null) {
            overHabits()
            // The free space of a tasks widget: the page on that widget's list.
            if (i.hasExtra("list")) { val l = i.getLongExtra("list", 0); App.store.update { it.copy(tasks = it.tasks.copy(at = l)) } }
            tasksPage.value = true; taskPage.value = i.getLongExtra("task", 0).takeIf { it > 0 }; i.removeExtra("task"); i.removeExtra("list")
        }
        val k = i?.getStringExtra(EXTRA_START) ?: return
        i.removeExtra(EXTRA_START)
        if (App.store.state.value.profile == null) return
        // MAKER opens the workout maker; anything else is a quick button key (built-in or own activity).
        if (k == "MAKER") openMaker(single = App.store.state.value.settings.trainDays.size < 2)
        else if (k == Activity.STAIRS.name) { stairsOpen.value = true; return } // asks the flights over the screen you were on
        else if (k == Activity.OTHER.name) openExercise()
        else App.store.update { startQuick(it, k, System.currentTimeMillis()) }
        openExercise()
    }

    companion object { const val EXTRA_START = "start" }
}
