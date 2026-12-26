package com.cavylife

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Long lists: the newest 7 [items] (already newest first) here, and a "See all" button that opens every item on a
 * full-screen page with a search box ([text] is what the search matches).
 */
@Composable
fun <T> SevenAndAll(items: List<T>, title: String, text: (T) -> String, row: @Composable (T) -> Unit) {
    var all by remember { mutableStateOf(false) }
    for (x in items.take(7)) row(x)
    if (items.size > 7) TextButton({ all = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.see_all, items.size)) }
    if (all) Dialog({ all = false }, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ all = false }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text(title, style = MaterialTheme.typography.titleLarge)
                }
                var q by remember { mutableStateOf("") }
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), label = { Text(stringResource(R.string.search)) }, singleLine = true)
                val shown = if (q.isBlank()) items else items.filter { text(it).contains(q.trim(), ignoreCase = true) }
                LazyColumn(state = rememberTopList(q), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { items(shown) { row(it) } }
            }
        }
    }
}
