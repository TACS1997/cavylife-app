package com.cavylife

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The ⋮ menu at the top of a workout's page does what its lines say. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkoutPageTest {
    @get:Rule val rule = createComposeRule()
    private val noon = java.time.LocalDate.now().minusDays(1).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val min = 60_000L
    private var closed = false
    private fun str(id: Int) = App.instance.getString(id)
    private fun list() = App.store.state.value.workouts

    private fun open(id: Long) {
        App.store.update { AppState(workouts = listOf(
            Workout(1, noon, noon + 30 * min, Activity.WEIGHTS, steps = listOf(Step("x", listOf(SetLog(8, 40.0, true))))),
            Workout(2, noon + 60 * min, noon + 90 * min, Activity.RUN))) }
        rule.setContent { val s by App.store.state.collectAsState(); s.workouts.firstOrNull { it.id == id }?.let { WorkoutPage(s, it) { closed = true } } }
    }
    private fun menu(line: Int) { rule.onNodeWithContentDescription(str(R.string.more)).performClick(); rule.waitForIdle(); rule.onNodeWithText(str(line)).performClick(); rule.waitForIdle() }

    @Test fun joinThenSplit() {
        open(1)
        menu(R.string.join); rule.onNodeWithText(str(R.string.join)).performClick(); rule.waitForIdle()
        assertEquals(1, list().size); assertTrue(closed)
        menu(R.string.split)
        assertEquals(listOf(1L, 2L), list().map { it.id })
    }

    @Test fun saveAsRoutine() {
        open(1)
        menu(R.string.save_routine)
        rule.onNode(hasSetTextAction()).performTextInput("Push"); rule.onNodeWithText(str(R.string.save)).performClick(); rule.waitForIdle()
        assertEquals(listOf("Push"), App.store.state.value.routines.map { it.name })
        rule.onAllNodesWithText(str(R.string.save)).assertCountEquals(0)
    }

    @Test fun aFriendsFileBecomesARoutine() {
        App.store.update { AppState() }
        val f = java.io.File(App.instance.cacheDir, "from-chat.bin")
        f.writeText("hello"); assertEquals(false, importRoutineAndSay(App.instance, android.net.Uri.fromFile(f)))
        f.writeText(routineFileJson("Legs", listOf(Step("x", listOf(SetLog(8, 40.0, true)))))); assertTrue(importRoutineAndSay(App.instance, android.net.Uri.fromFile(f)))
        assertEquals(listOf("Legs"), App.store.state.value.routines.map { it.name })
    }

    @Test fun aFriendsOwnExerciseComesAlongOnce() {
        App.store.update { AppState() }
        val jpg = java.io.ByteArrayOutputStream().also { android.graphics.Bitmap.createBitmap(20, 10, android.graphics.Bitmap.Config.ARGB_8888).compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        val f = java.io.File(App.instance.cacheDir, "own.json")
        f.writeText(routineFileJson("Core", listOf(Step("own_5", listOf(SetLog(8)))), listOf(OwnEx("own_5", "Prancha", "abdominals", emptyList(), "body", "compound", null, "") to jpg)))
        repeat(2) { assertTrue(importRoutineAndSay(App.instance, android.net.Uri.fromFile(f))) }
        val own = App.store.state.value.ownExercises.single()
        assertEquals("own/own_5.jpg", own.photo); assertTrue(java.io.File(App.instance.filesDir, own.photo!!).length() > 0)
        assertEquals("Prancha", ExDb.byId(App.instance, "own_5")?.name)
    }

    @Test fun deleteAsksFirst() {
        open(2)
        menu(R.string.delete); assertEquals(2, list().size)
        rule.onNodeWithText(str(R.string.delete)).performClick(); rule.waitForIdle()
        assertEquals(listOf(1L), list().map { it.id })
    }
}
