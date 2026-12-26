package com.cavylife

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole app: a moment after opening, one idea pops up; Try it opens that part and it is not shown again. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h2600dp-xxhdpi")
class HintPopupTest {
    @get:Rule val rule = createComposeRule()

    @Test fun tryItOpensTheFeature() {
        App.store.update { AppState(profile = Profile(Goal.HEALTH, emptySet(), 175, 72.0, Experience.SOME, 20 * 60, "B", Fur.GINGER), healthNoteSeen = true,
            settings = Settings(openDays = 9, notesSeen = BuildConfig.VERSION_CODE, recapSeen = 99_999, levelSeen = 99, modulesOff = setOf("WARDROBE"),
                hintSeen = HINTS.filter { it.id != "reading" }.associate { it.id to Long.MAX_VALUE })) }
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        rule.mainClock.autoAdvance = false
        rule.setContent { val s by App.store.state.collectAsState(); CavyTheme(DarkMode.LIGHT, Palette.HAY, false) { AppScreen(s) } }
        rule.mainClock.advanceTimeBy(500)
        rule.onAllNodesWithText(ctx.getString(R.string.hi_reading_t)).let { assertEquals(0, it.fetchSemanticsNodes().size) }
        rule.mainClock.advanceTimeBy(3000)
        rule.onNodeWithText(ctx.getString(R.string.hi_go_try)).performClick()
        rule.mainClock.advanceTimeBy(1500)
        val s = App.store.state.value
        assertTrue(s.has(Module.READING)); assertTrue(readingPage.value)
        rule.onNodeWithText(ctx.getString(R.string.rh_none)).assertExists()
        assertTrue(s.settings.hintAt > 0 && s.settings.hintSeen.containsKey("reading"))
        readingPage.value = false
        assertTrue(hintsDue(s, System.currentTimeMillis(), java.time.ZoneId.systemDefault()).isEmpty())
    }
}
