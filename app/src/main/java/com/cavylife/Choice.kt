package com.cavylife

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** One part of a menu, like the Me list: a small coloured heading (optional) and its own card. */
@Composable
fun Part(title: String? = null, action: (@Composable () -> Unit)? = null, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    // The title lives inside the card (no small label floating above it).
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            if (title != null || action != null) CardHeader(null, title.orEmpty(), action = action)
            content()
        }
    }
}

// One choice = round dot (or a joined bar); many choices = square tick box. Same look everywhere.

@Composable
fun OneChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier) =
    FilterChip(selected, onClick, label, modifier, leadingIcon = {
        Icon(if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked, null, Modifier.size(18.dp))
    })

@Composable
fun ManyChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier) =
    FilterChip(selected, onClick, label, modifier, leadingIcon = {
        Icon(if (selected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, null, Modifier.size(18.dp))
    })

/** A joined bar for a few short one-choice options. */
@Composable
fun Segmented(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
        for ((i, l) in labels.withIndex()) SegmentedButton(i == selected, { onSelect(i) }, SegmentedButtonDefaults.itemShape(i, labels.size), Modifier.weight(1f).fillMaxHeight(), icon = {}) { FitWords(l, MaterialTheme.typography.labelLarge, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
    }
}

/** "Pick one" / "Pick any" under a question. */
@Composable
fun PickHint(single: Boolean) = Text(stringResource(if (single) R.string.pick_one else R.string.pick_any),
    style = MaterialTheme.typography.labelLarge, color = LocalAccentText.current, modifier = Modifier.fillMaxWidth(),
    textAlign = androidx.compose.ui.text.style.TextAlign.Center)

/** A section that opens and closes; [open] is the section shown (one at a time). */
@Composable
fun Accordion(title: Int, key: Int, open: Int?, onToggle: (Int?) -> Unit, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable { onToggle(if (open == key) null else key) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Icon(if (open == key) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
        }
        AnimatedVisibility(open == key) { Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { content() } }
    }
}

/**
 * Text that never breaks a word in the middle ("Sobretu / do"): when a line ends inside a word, the letters shrink a step and
 * it is laid out again (down to 70 %). Done after layout, not by measuring first, so it also works inside rows that ask for
 * intrinsic sizes (segmented buttons), where BoxWithConstraints crashes.
 */
@Composable
fun FitWords(text: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE,
             textAlign: androidx.compose.ui.text.style.TextAlign? = null) {
    var scale by remember(text) { androidx.compose.runtime.mutableFloatStateOf(1f) }
    Text(text, modifier, style = style.copy(fontSize = style.fontSize * scale), maxLines = maxLines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = textAlign,
        onTextLayout = { r -> if (scale > 0.7f && brokenWord(r)) scale -= 0.05f })
}

/** A line of [r] ends in the middle of a word. */
fun brokenWord(r: androidx.compose.ui.text.TextLayoutResult): Boolean {
    val t = r.layoutInput.text.text
    return (0 until r.lineCount - 1).any { l -> r.getLineEnd(l).let { e -> e in 1 until t.length && t[e - 1].isLetterOrDigit() && t[e].isLetterOrDigit() } }
}
