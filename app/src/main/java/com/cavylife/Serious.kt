package com.cavylife

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource

/**
 * Serious mode, for using the app at a gym in public: no cavy, no animations, neutral words without the cavy's name or
 * fun emojis, graphite colours, no carrot counter or reward pop-ups (rewards are still earned). On by its switch, or by
 * itself while a workout runs when [Settings.seriousAuto] is on.
 */
fun AppState.serious() = settings.serious || (settings.seriousAuto && activeWorkout != null)

/** True on screens drawn in serious mode (set by CavyTheme). */
val LocalSerious = staticCompositionLocalOf { false }

/** The cavy line ([cavy], with the cavy's [name]) or, in serious mode, the plain line [plain]. */
@Composable
fun cavyLine(@StringRes cavy: Int, @StringRes plain: Int, name: String, vararg more: Any) =
    if (LocalSerious.current) stringResource(plain, *more) else stringResource(cavy, name, *more)

/** [cavy], or [plain] in serious mode, for lines that speak of the cavy without its name. */
@Composable
fun plainText(@StringRes cavy: Int, @StringRes plain: Int, vararg more: Any) = stringResource(if (LocalSerious.current) plain else cavy, *more)

/** The pet device (Tamagotchi mode) is on; serious mode puts it away. */
fun AppState.petOn() = settings.tama.on && !serious()

/** The icon of a notification in the status bar: a plain clock in serious mode. */
fun statIcon(s: AppState = App.store.state.value) = if (s.serious()) R.drawable.ic_stat_plain else R.drawable.ic_stat

/** The rest-over sound: a plain beep in place of the cavy's wheek in serious mode. */
fun AppState.restTone() = settings.restTone.takeUnless { serious() && it == 2 } ?: 0

private val EMOJI = Regex("[\\x{1F000}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{2B00}-\\x{2BFF}\\x{2190}-\\x{21FF}\\x{FE0F}\\x{200D}\\x{20E3}]")

/** [s] without emoji (and the spaces they leave). */
fun calm(s: String) = s.replace(EMOJI, "").replace(Regex(" {2,}"), " ").trim()

/** This text as shown now: without emoji in serious mode. */
@Composable
fun String.calmIf() = if (LocalSerious.current) calm(this) else this

/** Same for places outside Compose (notifications, widgets). */
fun String.calmIf(s: AppState) = if (s.serious()) calm(this) else this

/** [cavyLine] for notifications. */
fun android.content.Context.cavyLine(s: AppState, @StringRes cavy: Int, @StringRes plain: Int, name: String, vararg more: Any): String =
    if (s.serious()) getString(plain, *more) else getString(cavy, name, *more)

/** Switch the mode right away (Home, top corner). Turning it off also stops "on during workouts" if that is what turned it on. */
fun toggleSerious() = App.store.update { st ->
    val on = st.serious()
    st.copy(settings = st.settings.copy(serious = !on, seriousAuto = if (on && !st.settings.serious) false else st.settings.seriousAuto))
}

@Composable
fun SeriousButton(s: AppState) {
    val on = s.serious()
    IconButton(::toggleSerious) {
        Icon(if (on) Icons.Rounded.Work else Icons.Rounded.WorkOutline, stringResource(if (on) R.string.serious_off else R.string.serious_on))
    }
}
