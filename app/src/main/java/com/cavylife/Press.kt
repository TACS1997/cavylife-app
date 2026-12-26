package com.cavylife

import androidx.compose.ui.unit.dp

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/*
 * Every button in the app squishes a little when pressed and springs back (same names as Material's, so call sites
 * stay the same; files use these instead of importing Material's). Cheap: one spring per button, only while touched.
 */

@Composable
private fun pressy(src: MutableInteractionSource, deep: Float = 0.92f): Modifier {
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) deep else 1f, spring(dampingRatio = 0.4f, stiffness = 700f), label = "press")
    return Modifier.graphicsLayer { scaleX = s; scaleY = s }
}

/** Less side padding than Material (24 dp): long Portuguese labels fit in half cards without breaking words. */
private val BTN_PAD = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp) // androidx.compose.ui.unit.dp

@Composable
fun Button(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, colors: ButtonColors = ButtonDefaults.buttonColors(), content: @Composable RowScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    androidx.compose.material3.Button(onClick, modifier.then(pressy(src)), enabled, contentPadding = BTN_PAD, colors = colors, interactionSource = src, content = content)
}

@Composable
fun FilledTonalButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    androidx.compose.material3.FilledTonalButton(onClick, modifier.then(pressy(src)), enabled, contentPadding = BTN_PAD, interactionSource = src, content = content)
}

@Composable
fun OutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    androidx.compose.material3.OutlinedButton(onClick, modifier.then(pressy(src)), enabled, contentPadding = BTN_PAD, interactionSource = src, content = content)
}

@Composable
fun TextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    androidx.compose.material3.TextButton(onClick, modifier.then(pressy(src)), enabled, interactionSource = src,
        colors = ButtonDefaults.textButtonColors(contentColor = LocalAccentText.current), content = content)
}

@Composable
fun IconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) {
    val src = remember { MutableInteractionSource() }
    androidx.compose.material3.IconButton(onClick, modifier.then(pressy(src, 0.82f)), enabled, interactionSource = src, content = content)
}
