package com.cavylife

import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h2600dp-xxhdpi")
class WeightCarryTest {
    @get:Rule val rule = createComposeRule()

    @Test fun plusOnWeightCarries() {
        val now = System.currentTimeMillis()
        val w = Workout(99, now - 600_000, null, Activity.WEIGHTS, steps = listOf(Step("Barbell_Bench_Press_-_Medium_Grip", List(3) { SetLog(8, 60.0) })))
        App.store.update { AppState(profile = Profile(Goal.HEALTH, emptySet(), 175, 72.0, Experience.SOME, 20 * 60, "B", Fur.GINGER), workouts = listOf(w)) }
        rule.mainClock.autoAdvance = false
        rule.setContent { val s by App.store.state.collectAsState(); CavyTheme(DarkMode.LIGHT, Palette.HAY, false) { Surface { WorkoutScreen(s, s.activeWorkout!!, Modifier) } } }
        rule.mainClock.advanceTimeBy(1500)
        val buttons = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button))
        buttons[9].performClick() // the weight + (after the set pills, + and − set buttons)
        rule.mainClock.advanceTimeBy(500)
        org.junit.Assert.assertEquals(listOf(62.0, 62.0, 62.0), App.store.state.value.activeWorkout!!.steps[0].sets.map { it.kg })

    }
}
