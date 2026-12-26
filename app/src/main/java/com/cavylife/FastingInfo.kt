package com.cavylife

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** "How fasting works": one card per stage; opens scrolled to [start] when given. */
@Composable
fun FastingInfo(start: Stage?, modifier: Modifier, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val bodies = stringArrayResource(R.array.info_bodies)
    val feels = stringArrayResource(R.array.info_feels)
    val tips = stringArrayResource(R.array.info_tips)
    val research = stringArrayResource(R.array.info_researches)
    val ranges = stringArrayResource(R.array.stage_ranges)
    val sources = stringArrayResource(R.array.info_source_list)
    // Item 0 is the intro, so stage i is item i + 1.
    val list = rememberLazyListState(initialFirstVisibleItemIndex = start?.let { it.ordinal + 1 } ?: 0)
    Column(modifier) {
        Row(Modifier.padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
            Text(stringResource(R.string.how_fasting_works), style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(stringResource(R.string.info_intro), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            itemsIndexed(Stage.entries - Stage.EXTENDED) { // the app plans fasts up to 48 h
                i, st ->
                val col = Color(stageColor(st))
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(14.dp).background(col, CircleShape))
                            Spacer(Modifier.width(10.dp))
                            Text("${stageEmoji(st)} ${stageName(st)}", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = col, fontWeight = FontWeight.SemiBold)
                            Text(ranges[i], style = MaterialTheme.typography.labelLarge)
                        }
                        Part(stringResource(R.string.info_body), bodies[i])
                        Part(stringResource(R.string.info_feel), feels[i])
                        Part(stringResource(R.string.info_tip), tips[i])
                        Part(stringResource(R.string.info_research), research[i])
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.info_sources), style = MaterialTheme.typography.titleSmall)
                    for (src in sources) Text("• $src", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun Part(title: String, text: String) {
    Text(title, style = MaterialTheme.typography.labelLarge, color = LocalAccentText.current)
    Text(text, style = MaterialTheme.typography.bodyMedium)
}
