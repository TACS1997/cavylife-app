package com.cavylife

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Stairs
import androidx.compose.material.icons.rounded.Bloodtype
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import java.time.ZoneId

// Shared look: change things here and every screen follows (dialogs, empty states).

/**
 * The app's dialog: Material's AlertDialog that pops in with a soft spring.
 * Same name and parameters, so screens just use AlertDialog(...) from this package.
 */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit, confirmButton: @Composable () -> Unit, modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null, icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null, text: (@Composable () -> Unit)? = null,
    properties: androidx.compose.ui.window.DialogProperties = androidx.compose.ui.window.DialogProperties(),
) {
    val a = remember { Animatable(0f) }
    val still = LocalSerious.current
    LaunchedEffect(Unit) { if (still) a.snapTo(1f) else a.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 420f)) }
    androidx.compose.material3.AlertDialog(onDismissRequest, confirmButton, modifier.graphicsLayer {
        alpha = a.value.coerceIn(0f, 1f); scaleX = 0.85f + 0.15f * a.value; scaleY = 0.85f + 0.15f * a.value
    }, dismissButton, icon, title, text, properties = properties)
}

/** Nothing here yet: a small sleepy cavy and a friendly hint. */
@Composable
fun EmptyState(text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        CavyView(cavyLook(App.store.state.value, System.currentTimeMillis(), ZoneId.systemDefault()).copy(outfit = emptyMap()), Modifier.size(56.dp))
        Text(text, Modifier.padding(start = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One line that slides sideways when it does not fit (like Imaganizer), instead of being cut with "…". */
@Composable
fun ScrollText(
    text: String, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = androidx.compose.material3.LocalTextStyle.current,
    fontWeight: androidx.compose.ui.text.font.FontWeight? = null, color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
) = Text(text, modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, repeatDelayMillis = 1500),
    style = style, fontWeight = fontWeight, color = color, maxLines = 1)

/** A drawn icon in a soft circle of its colour: the one icon style of card headers. */
@Composable
fun IconBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 32.dp,
              tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary) {
    Box(modifier.size(size).background(tint.copy(alpha = 0.14f), CircleShape), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Icon(icon, null, Modifier.size(size * 0.6f), tint = tint)
    }
}

/**
 * Card header: a quiet one-line label (small plain icon, muted title, optional action), so the card's own numbers and
 * text lead. Put it first inside the card's padded column.
 */
@Composable
fun CardHeader(icon: androidx.compose.ui.graphics.vector.ImageVector?, title: String, modifier: Modifier = Modifier,
               small: Boolean = false, action: (@Composable () -> Unit)? = null) {
    Row(modifier.androidx_heightIn(), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) androidx.compose.material3.Icon(icon, null, Modifier.padding(end = 8.dp).size(if (small) 18.dp else 20.dp),
            tint = areaOf(icon)?.let { areaColour(it) } ?: MaterialTheme.colorScheme.primary)
        Text(title.calmIf(), Modifier.weight(1f), style = if (small) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (small) 2 else 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        action?.invoke()
    }
}

/** The area a card icon stands for, so every card of that area wears its colour (others keep the theme colour). */
private fun areaOf(icon: androidx.compose.ui.graphics.vector.ImageVector): Area? = with(androidx.compose.material.icons.Icons.Rounded) {
    when (icon) {
        WaterDrop -> Area.WATER; Medication -> Area.MEDS; MonitorWeight -> Area.WEIGHT; Restaurant, Cookie -> Area.FOOD
        Bedtime -> Area.SLEEP; FitnessCenter, Stairs -> Area.EXERCISE; Bloodtype -> Area.GLUCOSE; ShoppingCart -> Area.SHOP; TaskAlt -> Area.HABITS
        else -> if (icon == androidx.compose.material.icons.Icons.AutoMirrored.Rounded.DirectionsWalk) Area.EXERCISE
            else if (icon == androidx.compose.material.icons.Icons.AutoMirrored.Rounded.MenuBook) Area.READING else null
    }
}

private fun Modifier.androidx_heightIn() = this.then(Modifier.heightIn(min = 32.dp))


/**
 * A row that scrolls sideways. A small round arrow sits on each edge that has more to show (tap it to scroll), so
 * nothing hidden off to the side goes unnoticed.
 */
@Composable
fun ScrollRow(modifier: Modifier = Modifier, spacing: androidx.compose.ui.unit.Dp = 6.dp,
              state: androidx.compose.foundation.ScrollState = androidx.compose.foundation.rememberScrollState(),
              content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Box(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(state), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically, content = content)
        @Composable
        fun edge(align: Alignment, forward: Boolean) = androidx.compose.material3.Surface(
            onClick = { scope.launch { state.animateScrollBy(if (forward) state.viewportSize * 0.7f else -state.viewportSize * 0.7f) } },
            modifier = Modifier.align(align).size(30.dp), shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest, shadowElevation = 3.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(if (forward) androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight
                    else androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    androidx.compose.ui.res.stringResource(if (forward) R.string.more_right else R.string.more_left), Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (state.canScrollBackward) edge(Alignment.CenterStart, false)
        if (state.canScrollForward) edge(Alignment.CenterEnd, true)
    }
}
