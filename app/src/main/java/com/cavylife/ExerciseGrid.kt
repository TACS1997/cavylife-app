package com.cavylife

import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.ZoneId
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Small first photos for lists, decoded at 1/4 size and kept in memory. */
private val thumbs = LruCache<String, ImageBitmap>(120)

/** An exercise's first photo, small (the cavy doing the move when there is none). */
@Composable
fun ExThumb(e: Ex, modifier: Modifier) {
    val ctx = LocalContext.current
    val img = e.images.firstOrNull()
    val pic by produceState(img?.let { thumbs.get(it) }, img) {
        if (img != null && value == null) value = ExDb.photo(ctx, img)?.let { f ->
            // ImageDecoder: BitmapFactory with inSampleSize broke some JPEGs (a green cast and a smeared band).
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(f)) { d, info, _ ->
                    val big = maxOf(info.size.width, info.size.height)
                    if (big > 480) d.setTargetSize(info.size.width * 480 / big, info.size.height * 480 / big)
                    d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                } }.getOrNull()
            }
        }?.asImageBitmap()?.also { thumbs.put(img, it) }
    }
    Box(modifier.background(Color.White), contentAlignment = Alignment.Center) {
        val p = pic
        when {
            p != null -> Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            img == null -> ExCavyView(cavyLook(App.store.state.value, System.currentTimeMillis(), ZoneId.systemDefault()).copy(headband = true), e, Modifier.fillMaxSize(0.85f))
            else -> MiniCavy(40.dp)
        }
    }
}

/**
 * The one exercise list used everywhere: two photo cards per row, the name underneath, ☆ favourite in the corner and
 * ⓘ for everything about it. Tapping the card picks it ([onPick]).
 */
@Composable
/** [onInfo]: what ⓘ does; by default a full info page with a Choose button (the library opens its own page instead). */
fun ExerciseGrid(items: List<Ex>, modifier: Modifier = Modifier, header: (@Composable () -> Unit)? = null, top: Any? = null, onInfo: ((Ex) -> Unit)? = null, onPick: (Ex) -> Unit) {
    // A new search (or filter) starts at the top of the results.
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    androidx.compose.runtime.LaunchedEffect(top) { grid.scrollToItem(0) }
    val ctx = LocalContext.current
    val favs = App.store.state.value.settings.favs
    var info by remember { mutableStateOf<Ex?>(null) }
    LazyVerticalGrid(GridCells.Fixed(2), modifier, grid, contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        header?.let { h -> item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) { h() } }
        items(items, key = { it.id }) { e ->
            val fav = e.id in favs
            Card(Modifier.fillMaxWidth().clickable { onPick(e) }, shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Box {
                    ExThumb(e, Modifier.fillMaxWidth().aspectRatio(1.15f))
                    IconButton({ App.store.update { it.copy(settings = it.settings.copy(favs = if (fav) it.settings.favs - e.id else it.settings.favs + e.id)) } },
                        Modifier.align(Alignment.TopEnd).size(40.dp)) {
                        Icon(if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, stringResource(R.string.favourite),
                            tint = if (fav) Color(0xFFF2B01E) else Color.Gray)
                    }
                    // ⓘ: a small white badge, with a full-size touch area around it.
                    Box(Modifier.align(Alignment.BottomEnd).size(44.dp).clickable { if (onInfo != null) onInfo(e) else info = e }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Info, stringResource(R.string.how_to), Modifier.size(26.dp).clip(CircleShape).background(Color.White), tint = Color.DarkGray)
                    }
                }
                // Long names slide sideways instead of being cut.
                val searching = ((top as? String) ?: ((top as? List<*>)?.firstOrNull() as? String)).orEmpty().isNotBlank()
                val alt = if (!searching) null else otherName(ctx, e.name, ExDb.ptName(ctx, e))
                ScrollText(ExDb.name(ctx, e), Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 14.dp, bottom = if (alt == null) 14.dp else 0.dp),
                    style = MaterialTheme.typography.bodyMedium)
                // Searching: the name in the other language too.
                if (alt != null) Text(alt, Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
    info?.let { e -> ExInfoDialog(e, { info = null }) { info = null; onPick(e) } }
}

/** Full info on one exercise over the list, with a button to pick it. */
@Composable
fun ExInfoDialog(e: Ex, onDismiss: () -> Unit, onPick: (() -> Unit)?) {
    val ctx = LocalContext.current
    val s by App.store.state.collectAsStateWithLifecycle()
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    ScrollText(ExDb.name(ctx, e), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    if (onPick != null) Button(onPick, Modifier.padding(end = 8.dp)) { Text(stringResource(R.string.choose)) }
                }
                ExDetail(s, e, {}, showAdd = false) {}
            }
        }
    }
}

/** Pick an exercise: full screen, search (both languages), 🎲 pick for me, new own exercise, then the grid. */
@Composable
fun ExercisePicker(options: List<Ex>, onDismiss: () -> Unit, surprise: Boolean = false, others: List<Ex> = emptyList(), onPick: (Ex) -> Unit) {
    val ctx = LocalContext.current
    // The lists are fixed while the picker is open: callers rebuild them on every redraw (the workout timer redraws each second),
    // and redoing the sorting and search texts each time made the list lag.
    val options = remember { options }
    val others = remember { others }
    var q by remember { mutableStateOf("") }
    // Swapping: same muscle first; the chips switch to any other muscle, and search looks through everything.
    var muscle by remember { mutableStateOf<String?>(null) }
    val searching = q.isNotBlank()
    val pool = remember(searching, muscle) { when {
        others.isEmpty() -> options
        searching -> options + others.filter { o -> options.none { it.id == o.id } }
        muscle == null -> options
        else -> others.filter { it.primary.firstOrNull() == muscle }
    } }
    var newOwn by remember { mutableStateOf(false) }
    if (newOwn) OwnExerciseDialog { newOwn = false }
    val optionIds = remember { options.map { it.id }.toSet() }
    val named = remember(pool) { pool.sortedBy { ExDb.name(ctx, it) }.sortedByDescending { it.id in optionIds } }
    val texts = remember(pool) { pool.associate { it.id to exSearchTexts(ctx, it) } }
    val favs = App.store.state.value.settings.favs
    // Favourites first, then A-Z.
    val shown = remember(named, q, favs) { named.filter { matches(q, texts[it.id].orEmpty()) }.sortedByDescending { it.id in favs } }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text(stringResource(if (surprise && muscle == null) R.string.pick_same_muscle else R.string.pick_exercise), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton({ newOwn = true }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.new_exercise)) }
                }
                Column(Modifier.padding(horizontal = 12.dp)) {
                    if (surprise && pool.isNotEmpty()) Button({ onPick(pool.random()) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.pick_for_me)) }
                    if (others.isNotEmpty()) {
                        val same = options.firstOrNull()?.primary?.firstOrNull()
                        val muscles = remember { others.mapNotNull { it.primary.firstOrNull() }.distinct().filter { it != same }.sortedBy { muscleName(ctx, it) } }
                        ScrollRow(Modifier.padding(vertical = 6.dp)) {
                            OneChip(muscle == null, { muscle = null }, { Text(stringResource(R.string.same_muscle)) })
                            for (m in muscles) OneChip(muscle == m, { muscle = m }, { Text(muscleName(ctx, m)) })
                        }
                    }
                    OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.search)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) })
                    if (shown.isEmpty()) Text(stringResource(R.string.no_exercises), Modifier.padding(top = 8.dp))
                }
                ExerciseGrid(shown, Modifier.fillMaxSize(), top = q to muscle, onPick = onPick)
            }
        }
    }
}
