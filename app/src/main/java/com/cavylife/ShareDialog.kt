package com.cavylife

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/** Share a workout: Picture (tall or square), Text, or a File a friend opens in CavyLife; each tab shows exactly what will be sent. */
@Composable
fun ShareDialog(s: AppState, w: Workout, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val tabs = listOfNotNull(R.string.share_picture, R.string.share_text, R.string.share_file.takeIf { w.steps.isNotEmpty() })
    val pager = rememberPagerState { tabs.size }
    val scope = rememberCoroutineScope()
    var tall by remember { mutableStateOf(true) }
    // Backgrounds: the app's own look first (light or dark, your palette), then each palette, plain light and plain dark.
    val cs = MaterialTheme.colorScheme
    val white = 0xFFFFFFFF.toInt()
    val bgs = listOf(CardBg(cs.surfaceContainerHigh.toArgb(), cs.primaryContainer.toArgb(), cs.onSurface.toArgb())) +
        Palette.entries.map { p -> paletteSwatch(p).let { CardBg(it[0].toArgb(), it[1].toArgb(), white) } } +
        listOf(CardBg(0xFFFFF8EE.toInt(), 0xFFF3E3CC.toInt(), 0xFF3D2B1F.toInt()), CardBg(0xFF1E1E1E.toInt(), 0xFF3A3A3A.toInt(), white))
    var bgIx by remember { mutableIntStateOf(0) }
    val card = remember(tall, w, bgIx) { workoutCard(ctx, s, w, tall, bgs[bgIx]) }
    val text = remember(w) { workoutText(ctx, s, w) }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text(stringResource(R.string.share), style = MaterialTheme.typography.titleLarge)
                }
                PrimaryTabRow(pager.currentPage) {
                    for ((i, t) in tabs.withIndex()) Tab(pager.currentPage == i, { scope.launch { pager.animateScrollToPage(i) } }, text = { Text(stringResource(t)) })
                }
                HorizontalPager(pager, Modifier.weight(1f), verticalAlignment = Alignment.Top) { page ->
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        when (tabs[page]) {
                            R.string.share_picture -> {
                                Segmented(listOf(stringResource(R.string.share_tall), stringResource(R.string.share_square)), if (tall) 0 else 1) { tall = it == 0 }
                                ScrollRow(spacing = 8.dp) {
                                    for ((i, b) in bgs.withIndex()) Box(Modifier.size(40.dp).clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(Color(b.from), Color(b.to))))
                                        .border(if (i == bgIx) 3.dp else 1.dp, if (i == bgIx) cs.primary else cs.outlineVariant, CircleShape)
                                        .clickable { bgIx = i }, contentAlignment = Alignment.Center) {
                                        if (i == 0) Text("🎨")
                                    }
                                }
                                Image(card.asImageBitmap(), null, Modifier.fillMaxWidth(if (tall) 0.75f else 1f).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.FillWidth)
                            }
                            R.string.share_text -> Card(Modifier.fillMaxWidth()) { Text(text, Modifier.padding(16.dp)) }
                            else -> {
                                Card(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            MiniCavy(32.dp); Text(workoutTitle(ctx, w), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                                        }
                                        for (st in w.steps) ExDb.byId(ctx, st.exId)?.let { e ->
                                            Text("• ${ExDb.name(ctx, e)} · ${st.sets.count { !it.warm }} × ${if (st.timed) "${st.repsLo} s" else "${st.repsLo}–${st.repsHi}"}")
                                        }
                                    }
                                }
                                Text(stringResource(R.string.share_file_note), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Button({
                    when (tabs[pager.currentPage]) {
                        R.string.share_picture -> shareBitmap(ctx, card)
                        R.string.share_text -> shareText(ctx, s, w)
                        else -> shareRoutineFile(ctx, w)
                    }
                }, Modifier.fillMaxWidth().padding(16.dp).height(52.dp)) {
                    Icon(Icons.Rounded.Share, null); Text("  " + stringResource(R.string.share))
                }
            }
        }
    }
}
