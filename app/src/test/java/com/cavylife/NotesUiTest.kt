package com.cavylife

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w400dp-h900dp-xhdpi")
class NotesUiTest {
    @get:Rule val rule = createComposeRule()
    private val items get() = App.store.state.value.notes.items
    private fun ctx(id: Int) = App.instance.getString(id)

    @Before fun open() { App.store.replace(AppState(notes = NoteState(listOf(Note(1, "One", "first"), Note(2, "Two", "second"), Note(3, "Safe", "hidden words", lock = true)))))
        rule.setContent { val s by App.store.state.collectAsStateWithLifecycle(); CavyTheme(DarkMode.LIGHT, Palette.HAY) { NotePages(s) } }
        notesPage.value = true; rule.waitForIdle() }
    @After fun close() { notesPage.value = false; notePage.value = null; noteUnlocked.clear() }

    @Test fun writesANoteAndForgetsAnEmptyOne() {
        rule.onNodeWithText(ctx(R.string.no_new), substring = true).performClick(); rule.waitForIdle()
        rule.onAllNodes(hasSetTextAction() and !hasText(ctx(R.string.no_search), substring = true))[0].performTextInput("Title")
        rule.onAllNodesWithContentDescription(ctx(R.string.back)).onLast().performClick(); rule.waitForIdle()
        assertEquals("Title", items.last().title); assertEquals(4, items.size)
        rule.onNodeWithText(ctx(R.string.no_new), substring = true).performClick(); rule.waitForIdle(); assertEquals(5, items.size)
        rule.onAllNodesWithContentDescription(ctx(R.string.back)).onLast().performClick(); rule.waitForIdle(); assertEquals(4, items.size)
    }

    @Test fun lockedShowsOnlyItsTitle() { rule.onNodeWithText("Safe", substring = true).assertExists(); rule.onNodeWithText("hidden words").assertDoesNotExist() }

    @Test fun holdPickBinAndUndo() {
        rule.onNodeWithText("One").performTouchInput { longClick() }
        rule.onNodeWithText("Two").performClick(); assertNull(notePage.value)
        rule.onNodeWithContentDescription(ctx(R.string.delete)).performClick()
        assertTrue(items.all { it.gone == null }) // asks first
        rule.onNodeWithText(ctx(R.string.delete)).performClick()
        assertEquals(setOf(1L, 2L), items.filter { it.gone != null }.map { it.id }.toSet())
        rule.onNodeWithText(ctx(R.string.undo)).performClick(); assertTrue(items.all { it.gone == null })
    }
}
