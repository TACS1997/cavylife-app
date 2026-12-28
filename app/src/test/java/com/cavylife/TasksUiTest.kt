package com.cavylife

import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real page and the widget's tap, with real touches. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h900dp-xhdpi")
class TasksUiTest {
    @get:Rule val rule = createComposeRule()
    private val items get() = App.store.state.value.tasks.items
    private fun ctx(id: Int) = App.instance.getString(id)

    @Before fun fill() { App.store.replace(AppState(tasks = TaskState(items = listOf(Task(1, 1, "One"), Task(2, 1, "Two"), Task(3, 1, "Three")))))
        rule.setContent { val s by App.store.state.collectAsStateWithLifecycle(); CavyTheme(DarkMode.LIGHT, Palette.HAY) { if (tasksPage.value) TaskPages(s) } }
        tasksPage.value = true; rule.waitForIdle() }
    @After fun close() { tasksPage.value = false; taskPage.value = null }

    @Test fun typeAddAndTick() {
        rule.onNode(hasSetTextAction()).performTextInput("Pay rent tomorrow at 10")
        rule.onNodeWithText(ctx(R.string.fd_add)).performClick()
        assertEquals("Pay rent", items[0].name); assertEquals(600, items[0].min); assertEquals(java.time.LocalDate.now().plusDays(1), items[0].day)
        rule.onAllNodesWithContentDescription(ctx(R.string.tk_tick))[1].performClick()
        assertNotNull(items.first { it.name == "One" }.done)
        rule.onNodeWithContentDescription(ctx(R.string.tk_untick)).performClick()
        assertNull(items.first { it.name == "One" }.done)
    }

    @Test fun holdAndDragDown() {
        val h = with(rule.density) { 48f * density }
        rule.onNodeWithText("One").performTouchInput { down(center); advanceEventTime(700); repeat(12) { moveBy(Offset(0f, h * 1.3f / 12)); advanceEventTime(16) }; up() }
        rule.waitForIdle()
        assertEquals(listOf("Two", "One", "Three"), items.map { it.name }); assertNull(taskPage.value)
    }

    @Test fun swipeLeftDeletesAndUndoes() {
        rule.onNodeWithText("Two").performTouchInput { swipeLeft(startX = centerX, endX = centerX - 400f) }
        rule.waitForIdle(); assertEquals(listOf("One", "Three"), items.map { it.name })
        rule.onNodeWithText(ctx(R.string.undo)).performClick(); assertEquals(listOf("One", "Two", "Three"), items.map { it.name })
    }

    @Test fun widgetTap() {
        val i = android.content.Intent(App.instance, TaskTap::class.java)
        val a = Robolectric.buildActivity(TaskTap::class.java, i.putExtra("tick", 2L)).create().get()
        assertTrue(a.isFinishing); assertNotNull(items[1].done)
        val rows = TaskRows(App.instance, 7).apply { onDataSetChanged() }
        assertEquals(3, rows.count) // still there, crossed out
        val o = Robolectric.buildActivity(TaskTap::class.java, android.content.Intent(App.instance, TaskTap::class.java).putExtra("open", 3L)).create().get()
        assertEquals(3L, org.robolectric.Shadows.shadowOf(o).nextStartedActivity.getLongExtra("task", 0))
    }
}
