package com.cavylife

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.ZoneId

/** Real guinea pig colours for own fur and patches (names in R.array.cavy_colours, same order). */
val CAVY_COLOURS = listOf(0xFFFAF3E8, 0xFFFFF0D2, 0xFFF0C890, 0xFFE8A84A, 0xFFE8893A, 0xFFB5652E, 0xFF6B4430, 0xFF9A7650, 0xFFB7A6B5, 0xFF8E8C8A, 0xFF2E2826)
    .map { it.toInt() }
private val EAR_COLOURS = listOf(0xFFF0BDB4, 0xFFE8D5B5, 0xFFC8692A, 0xFF8E8C8A, 0xFF3A3330).map { it.toInt() }
private val NOSE_COLOURS = listOf(0xFFE87A8C, 0xFF8A5A48, 0xFF2E2826).map { it.toInt() }

/** The coats only Domino and Toffee's friends get: shown once VIP is on. */
val VIP_FURS = setOf(Fur.NELITO, Fur.OSCAR)

private fun setMaker(f: (CavyMaker) -> CavyMaker) = App.store.update { it.copy(settings = it.settings.copy(maker = f(it.settings.maker))) }

/** Picks a coat; a VIP coat remembers the one before it, to go back to when VIP turns off. */
fun pickFur(s: AppState, f: Fur): AppState {
    val old = s.profile?.fur ?: return s
    val prev = if (f in VIP_FURS && old !in VIP_FURS) old else s.settings.prevFur
    // Domino and Toffee come as they really are; other coats keep the rest of the look.
    val maker = when (f) {
        Fur.NELITO -> CavyMaker(Breed.AMERICAN, earL = 0xFF4A3A30.toInt(), earR = 0xFFF0BDB4.toInt(), size = 1)
        Fur.OSCAR -> CavyMaker(Breed.PERUVIAN, earL = OSCAR_EAR, earR = OSCAR_EAR, size = 2)
        else -> s.settings.maker.copy(base = null, patch = null, patch2 = null)
    }
    return s.copy(profile = s.profile.copy(fur = f), settings = s.settings.copy(prevFur = prev, maker = maker))
}

/** Make your cavy: breed, coat or own colours, eyes, ears, nose and body size, with a live preview on top. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CavyMakerDialog(s: AppState, onClose: () -> Unit) {
    val m = s.settings.maker
    val fur = s.profile?.fur ?: Fur.GINGER
    val look = cavyLook(s, System.currentTimeMillis(), ZoneId.systemDefault()).copy(mood = Mood.CALM, thirsty = false, cheeks = 0f, headband = false, trophy = false)
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                    Text(stringResource(R.string.make_cavy), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton({ App.store.update { it.copy(settings = it.settings.copy(maker = CavyMaker())) } }) { Text(stringResource(R.string.mk_reset)) }
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CavyView(look, Modifier.size(190.dp), alive = true, force = true) }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val sizes3 = stringArrayResource(R.array.size3_names)
                    Part(stringResource(R.string.mk_breed)) {
                    val breeds = stringArrayResource(R.array.breed_names)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (b in Breed.entries) OneChip(m.breed == b, { setMaker { it.copy(breed = b) } }, { Text(breeds[b.ordinal]) })
                    }
                    }
                    Part(stringResource(R.string.mk_coat)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (f in Fur.entries.filter { s.settings.vip || it !in VIP_FURS })
                            OneChip(m.base == null && fur == f, { App.store.update { pickFur(it, f) } }, { Text(furName(f)) })
                    }
                    androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.mk_own), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Switch(m.base != null, { on -> setMaker { if (on) it.copy(base = CAVY_COLOURS[3]) else it.copy(base = null, patch = null, patch2 = null) } })
                    }
                    if (m.base != null) {
                        Text(stringResource(R.string.mk_fur), style = MaterialTheme.typography.labelLarge)
                        Swatches(CAVY_COLOURS, m.base, none = false) { c -> setMaker { it.copy(base = c) } }
                        Text(stringResource(R.string.mk_patch), style = MaterialTheme.typography.labelLarge)
                        Swatches(CAVY_COLOURS, m.patch, none = true) { c -> setMaker { it.copy(patch = c) } }
                        Text(stringResource(R.string.mk_patch2), style = MaterialTheme.typography.labelLarge)
                        Swatches(CAVY_COLOURS, m.patch2, none = true) { c -> setMaker { it.copy(patch2 = c) } }
                    }
                    }
                    Part(stringResource(R.string.mk_eyes)) {
                    val eyes = stringArrayResource(R.array.eye_names)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in eyes.indices) OneChip(m.eyes == i, { setMaker { it.copy(eyes = i) } }, { Text(eyes[i]) })
                    }
                    }
                    Part(stringResource(R.string.mk_ears)) {
                    val shapes = stringArrayResource(R.array.ear_shapes)
                    val poses = stringArrayResource(R.array.ear_positions)
                    Text(stringResource(R.string.mk_shape), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in shapes.indices) OneChip(m.earShape == i, { setMaker { it.copy(earShape = i) } }, { Text(shapes[i]) })
                    }
                    Text(stringResource(R.string.mk_position), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in poses.indices) OneChip(m.earPos == i, { setMaker { it.copy(earPos = i) } }, { Text(poses[i]) })
                    }
                    if (m.earPos == 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OneChip(!m.flopRight, { setMaker { it.copy(flopRight = false) } }, { Text(stringResource(R.string.mk_left_down)) })
                        OneChip(m.flopRight, { setMaker { it.copy(flopRight = true) } }, { Text(stringResource(R.string.mk_right_down)) })
                    }
                    Text(stringResource(R.string.mk_ear_size), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in sizes3.indices) OneChip(m.earSize == i, { setMaker { it.copy(earSize = i) } }, { Text(sizes3[i]) })
                    }
                    Text(stringResource(R.string.mk_left_ear), style = MaterialTheme.typography.labelLarge)
                    Swatches(EAR_COLOURS, m.earL, none = true, noneLabel = R.string.mk_auto) { c -> setMaker { it.copy(earL = c) } }
                    Text(stringResource(R.string.mk_right_ear), style = MaterialTheme.typography.labelLarge)
                    Swatches(EAR_COLOURS, m.earR, none = true, noneLabel = R.string.mk_auto) { c -> setMaker { it.copy(earR = c) } }
                    }
                    Part(stringResource(R.string.mk_nose)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in sizes3.indices) OneChip(m.noseSize == i, { setMaker { it.copy(noseSize = i) } }, { Text(sizes3[i]) })
                    }
                    Swatches(NOSE_COLOURS, m.nose ?: NOSE_COLOURS[0], none = false) { c -> setMaker { it.copy(nose = c.takeIf { it != NOSE_COLOURS[0] }) } }
                    }
                    Part(stringResource(R.string.mk_size)) {
                    val sizes = stringArrayResource(R.array.size_names)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OneChip(m.size < 0, { setMaker { it.copy(size = -1) } }, { Text(stringResource(R.string.mk_size_auto)) })
                        for (i in sizes.indices) OneChip(m.size == i, { setMaker { it.copy(size = i) } }, { Text(sizes[i]) })
                    }
                    Text(stringResource(R.string.mk_size_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Round colour buttons; [none] adds a first "none" (or [noneLabel]) choice that sets null. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Swatches(cols: List<Int>, picked: Int?, none: Boolean, noneLabel: Int = R.string.mk_none, pick: (Int?) -> Unit) {
    val names = stringArrayResource(R.array.cavy_colours)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (none) OneChip(picked == null, { pick(null) }, { Text(stringResource(noneLabel)) })
        for (c in cols) {
            val on = picked == c
            val label = CAVY_COLOURS.indexOf(c).takeIf { it >= 0 }?.let { names[it] } ?: ""
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color(c))
                .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .clickable { pick(c) }.semantics { contentDescription = label })
        }
    }
}
