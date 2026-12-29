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

    /** The title and the rows of a widget change together when its list does. */
    @Test fun widgetFollowsItsList() {
        App.store.update { it.copy(tasks = it.tasks.copy(lists = it.tasks.lists + TaskList(9, "Casa"), items = it.tasks.items + Task(20, 9, "Limpar"))) }
        val id = 5
        // As the launcher does it: rows are only accepted inside its own kind of view.
        fun widget() = android.appwidget.AppWidgetHostView(App.instance).let { taskViews(App.instance, id).apply(App.instance, it).also(it::addView) }
        fun title() = widget().findViewById<android.widget.TextView>(R.id.title).text.toString()
        fun rows() = widget().findViewById<android.widget.ListView>(R.id.rows).adapter.count
        assertTrue(title().startsWith(ctx(R.string.tk_mine))); assertEquals(3, rows())
        App.instance.getSharedPreferences("taskwidget", 0).edit().putLong("w$id", 9).commit()
        assertTrue(title().startsWith("Casa")); assertEquals(1, rows())
        // Its free space opens the page on that list; the rows leave that space free.
        val v = widget(); v.measure(android.view.View.MeasureSpec.makeMeasureSpec(600, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(1200, android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, 600, 1200)
        assertTrue(v.findViewById<android.view.View>(R.id.rows).height < 400)
        v.findViewById<android.view.View>(R.id.root).performClick()
        val i = org.robolectric.Shadows.shadowOf(App.instance).nextStartedActivity
        assertEquals(9L, i.getLongExtra("list", 0)); assertEquals(0L, i.getLongExtra("task", -1))
        assertNotEquals(newList("Obras"), newList("Obras 2")); assertEquals("Obras 2", App.store.state.value.tasks.lists.last().name)
    }

    /** More rows than fit: the list takes the whole widget, so it can be scrolled. */
    @Test fun fullWidgetsLetTheListScroll() {
        App.store.update { it.copy(tasks = it.tasks.copy(items = it.tasks.items + (30L..50L).map { n -> Task(n, 1, "T$n") }), notes = NoteState((1L..20L).map { n -> Note(n, "N$n", "a") })) }
        for (r in listOf(taskViews(App.instance, 77), noteViews(App.instance, 78))) {
            val v = android.appwidget.AppWidgetHostView(App.instance).let { h -> r.apply(App.instance, h).also(h::addView) }
            v.measure(android.view.View.MeasureSpec.makeMeasureSpec(600, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(700, android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, 600, 700)
            val l = v.findViewById<android.widget.ListView>(R.id.rows)
            assertTrue(l.adapter.count >= 20); assertTrue(l.canScrollVertically(1))
            assertFalse(v.findViewById<android.view.View>(R.id.root).isClickable); assertTrue(v.findViewById<android.view.View>(R.id.head).isClickable)
        }
    }

    @Test fun openingATaskIsReadyToWrite() {
        rule.onNodeWithText("Two").performClick(); rule.waitForIdle()
        // Robolectric gives no focus to a second window: the keyboard was seen on the emulator.
        rule.onNode(hasSetTextAction() and hasText("Two")).performTextInput("!") // at the end
        rule.onNodeWithText(ctx(R.string.tk_finish), substring = true).assertExists()
        rule.mainClock.advanceTimeBy(1000); rule.waitForIdle(); assertEquals("Two!", items[1].name); assertTrue(items[1].changed > 0)
    }

    @Test fun appFollowsTheWidgetsList() {
        App.store.update { it.copy(tasks = it.tasks.copy(lists = it.tasks.lists + TaskList(9, "Casa"), at = 1)) }
        App.instance.getSharedPreferences("taskwidget", 0).edit().putLong("w6", 9).commit()
        Robolectric.buildActivity(TaskTap::class.java, android.content.Intent(App.instance, TaskTap::class.java).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, 6).putExtra("tick", 1L)).create()
        assertEquals(9L, App.store.state.value.tasks.at)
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
