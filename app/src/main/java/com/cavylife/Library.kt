package com.cavylife

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The exercise library is open (from the Workouts tab or the 📚 in a workout). */
val libraryOpen = mutableStateOf(false)

/** Every exercise: search, filter by muscle / gear / my gym / favourites, and a detail page. */
@Composable
fun LibraryScreen(s: AppState, modifier: Modifier) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var muscles by remember { mutableStateOf(setOf<String>()) }
    var gears by remember { mutableStateOf(setOf<String>()) }
    var titleAlpha by remember { mutableFloatStateOf(0f) }
    var mine by remember { mutableStateOf(false) }
    var favs by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Ex?>(null) }
    BackHandler { if (detail != null) { detail = null; titleAlpha = 0f } else libraryOpen.value = false }
    val place = s.places.firstOrNull { it.id == s.settings.lastPlace } ?: s.places.firstOrNull()
    val all = remember(s.ownExercises) { ExDb.all(ctx).map { it to ExDb.name(ctx, it) }.sortedBy { it.second } }
    val texts = remember(all) { all.associate { it.first.id to exSearchTexts(ctx, it.first) } }

    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ if (detail != null) { detail = null; titleAlpha = 0f } else libraryOpen.value = false }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
            // In an exercise the page title turns into its name once the name scrolls away.
            Box(Modifier.weight(1f)) {
                Text(stringResource(R.string.library), style = MaterialTheme.typography.titleLarge, modifier = Modifier.graphicsLayer(alpha = 1f - titleAlpha))
                detail?.let { ScrollText(ExDb.name(ctx, it), Modifier.graphicsLayer(alpha = titleAlpha), style = MaterialTheme.typography.titleLarge) }
            }
        }
        val d = detail
        if (d != null) { ExDetail(s, d, { titleAlpha = it }) { detail = null; titleAlpha = 0f }; return@Column }
        val shown = all.filter { (e, n) ->
            matches(q, texts[e.id].orEmpty()) &&
                (muscles.isEmpty() || e.primary.any { it in muscles } || e.secondary.any { it in muscles }) &&
                (gears.isEmpty() || gearFor(e).any { grp -> grp.any { it in gears } } || ("body" in gears && gearFor(e).isEmpty())) &&
                (!mine || place == null || gearOk(e, place.equipment)) && (!favs || e.id in s.settings.favs)
        }.sortedByDescending { it.first.id in s.settings.favs } // favourites first, then A-Z
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(q, { q = it }, label = { Text(stringResource(R.string.search)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            val byName = remember { ExDb.all(ctx).associateBy { it.name } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MultiDropdown(stringResource(R.string.lib_muscle), MUSCLES, muscles, { muscles = it }, { muscleName(ctx, it) }, Modifier.weight(1f)) { m ->
                    MiniBody(setOf(m), Modifier.size(36.dp))
                }
                MultiDropdown(stringResource(R.string.lib_gear), GEAR, gears, { gears = it }, { gearName(ctx, it) }, Modifier.weight(1f)) { g ->
                    GEAR_PHOTO[g]?.let { byName[it] }?.let { ExPhoto(it, Modifier.size(36.dp), zoom = false) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                place?.let { ManyChip(mine, { mine = !mine }, { Text("🏋️ " + placeName(ctx, it)) }) }
                ManyChip(favs, { favs = !favs }, { Text("⭐") })
            }
            Text(stringResource(R.string.lib_count, shown.size), style = MaterialTheme.typography.bodySmall)
        }
        // Same list as every exercise picker: photo cards, ☆ and ⓘ; tapping one opens it.
        ExerciseGrid(shown.map { it.first }, Modifier.fillMaxSize(), top = listOf(q, muscles, gears, mine, favs), onInfo = { detail = it }) { detail = it }
    }
}

/** One exercise: big photo (tap for full screen), muscles, gear, how-to, your best and history, favourite / hide, add to the running workout. */
@Composable
fun ExDetail(s: AppState, e: Ex, onTitle: (Float) -> Unit, showAdd: Boolean = true, onAdded: () -> Unit) {
    val ctx = LocalContext.current
    val fav = e.id in s.settings.favs
    val hidden = e.id in s.settings.hidden
    val scroll = rememberScrollState()
    var nameTop by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    var nameH by remember { mutableFloatStateOf(1f) }
    // 0 while the name is on screen, rising to 1 as it scrolls under the top bar.
    LaunchedEffect(scroll.value, nameTop) { onTitle(((scroll.value - nameTop) / nameH).coerceIn(0f, 1f)) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ExPhoto(e, Modifier.fillMaxWidth().height(240.dp))
        Text(stringResource(R.string.tap_full_screen), style = MaterialTheme.typography.labelSmall)
        Text(ExDb.name(ctx, e), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.onGloballyPositioned { c ->
            nameTop = c.positionInParent().y; nameH = c.size.height.toFloat().coerceAtLeast(1f)
        })
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniBody(e.primary.toSet(), Modifier.size(80.dp))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(e.primary.joinToString { muscleName(ctx, it) }, fontWeight = FontWeight.SemiBold)
                if (e.secondary.isNotEmpty()) Text(stringResource(R.string.lib_also, e.secondary.joinToString { muscleName(ctx, it) }), style = MaterialTheme.typography.bodySmall)
                Text(equipmentName(ctx, e), style = MaterialTheme.typography.bodySmall)
            }
            IconButton({ App.store.update { it.copy(settings = it.settings.copy(favs = if (fav) it.settings.favs - e.id else it.settings.favs + e.id)) } }) {
                Icon(if (fav) Icons.Rounded.Star else Icons.Rounded.StarBorder, stringResource(R.string.favourite), tint = if (fav) Color(0xFFF2B01E) else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton({ App.store.update { it.copy(settings = it.settings.copy(hidden = if (hidden) it.settings.hidden - e.id else it.settings.hidden + e.id)) } }) {
                Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, stringResource(if (hidden) R.string.es_show_again else R.string.never_show))
            }
        }
        if (hidden) Text(stringResource(R.string.lib_hidden), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        // Your own photo of the machine (kept on the phone only); it shows first everywhere.
        val ownPick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) runCatching { saveOwnPhoto(ctx, uri, "${e.id}_${System.currentTimeMillis()}") }.getOrNull()?.let { f ->
                App.store.update { it.copy(exPhotos = it.exPhotos + (e.id to f)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ ownPick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text(stringResource(if (e.id in s.exPhotos) R.string.ex_photo_change else R.string.ex_photo_add))
            }
            if (e.id in s.exPhotos) TextButton({ App.store.update { it.copy(exPhotos = it.exPhotos - e.id) } }) { Text(stringResource(R.string.ex_photo_remove)) }
        }
        if (showAdd && s.activeWorkout?.activity == Activity.WEIGHTS) Button({ addToWorkout(s, e); libraryOpen.value = false; onAdded() }, Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(stringResource(R.string.add_to_workout))
        }
        val hist = history(s.workouts, e.id)
        if (hist.isNotEmpty()) Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                records(s.workouts).firstOrNull { it.exId == e.id }?.let { Text("🏆 " + stringResource(R.string.lib_best, setText(it.set)), fontWeight = FontWeight.SemiBold) }
                val fmt = java.time.format.DateTimeFormatter.ofPattern("d MMM")
                for ((at, set) in hist.takeLast(5).reversed())
                    Text("${fmt.format(java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()))} · ${setText(set)}", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (e.instructions.isNotEmpty()) Text(stringResource(R.string.how_to), style = MaterialTheme.typography.titleMedium)
        Steps(e, androidx.compose.material3.LocalTextStyle.current)
        Spacer(Modifier.height(24.dp))
    }
}

/** The numbered steps in the app's language; a translation can show the original. */
@Composable
fun Steps(e: Ex, style: androidx.compose.ui.text.TextStyle) {
    val ctx = LocalContext.current
    val mine = remember(e.id) { ExDb.translated(ctx, e) }
    var original by remember(e.id) { mutableStateOf(false) }
    for ((n, line) in (mine.takeIf { !original } ?: e.instructions).withIndex()) Text("${n + 1}. $line", style = style)
    if (mine != null) TextButton({ original = !original }) { Text(stringResource(if (original) R.string.ex_translated else R.string.ex_original)) }
}

/** Full screen photos: the start and end photos play like a slow video; swipe or arrows to see each still; pinch to zoom, double tap to reset. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhotoViewer(e: Ex, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val pics by produceState<List<ImageBitmap>?>(null, e.id) { value = e.images.mapNotNull { ExDb.bitmap(ctx, it)?.asImageBitmap() } }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            Box {
                val l = pics.orEmpty()
                if (e.images.isEmpty()) ExCavyView(cavyLook(App.store.state.value, System.currentTimeMillis(), java.time.ZoneId.systemDefault()).copy(headband = true),
                    e, Modifier.fillMaxSize().padding(48.dp))
                else if (l.isEmpty()) Text(stringResource(if (pics == null) R.string.loading_photo else R.string.photo_offline), color = Color.White, modifier = Modifier.align(Alignment.Center))
                else {
                    val pager = rememberPagerState { l.size }
                    val scope = rememberCoroutineScope()
                    var playing by remember { mutableStateOf(l.size > 1) }
                    var scale by remember { mutableFloatStateOf(1f) }
                    var offset by remember { mutableStateOf(Offset.Zero) }
                    val dragged by pager.interactionSource.collectIsDraggedAsState()
                    if (dragged) playing = false
                    LaunchedEffect(playing) { while (playing) { delay(1200); pager.animateScrollToPage((pager.currentPage + 1) % l.size) } }
                    val tf = rememberTransformableState { zoom, pan, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f); offset = if (scale > 1f) offset + pan else Offset.Zero
                        if (zoom != 1f) playing = false
                    }
                    HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = scale == 1f) { i ->
                        Image(l[i], null, Modifier.fillMaxSize()
                            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)
                            .transformable(tf, canPan = { scale > 1f })
                            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { scale = 1f; offset = Offset.Zero }) }, contentScale = ContentScale.Fit)
                    }
                    Row(Modifier.align(Alignment.BottomCenter).padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ playing = false; scope.launch { pager.animateScrollToPage((pager.currentPage - 1 + l.size) % l.size) } }) { Text("‹", color = Color.White, style = MaterialTheme.typography.headlineMedium) }
                        IconButton({ playing = !playing }) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White) }
                        IconButton({ playing = false; scope.launch { pager.animateScrollToPage((pager.currentPage + 1) % l.size) } }) { Text("›", color = Color.White, style = MaterialTheme.typography.headlineMedium) }
                        Text(stringResource(if (pager.currentPage == 0) R.string.pos_start else R.string.pos_end), color = Color.White)
                    }
                }
                Row(Modifier.fillMaxWidth().align(Alignment.TopStart).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ExDb.name(ctx, e), color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    IconButton(onDismiss) { Icon(Icons.Rounded.Close, stringResource(R.string.close), tint = Color.White) }
                }
            }
        }
    }
}

/** A dropdown button ("Muscle: Any ▾" / "Muscle: 2 ▾") whose list has a tick box per value; it stays open while ticking. */
@Composable
fun <T> MultiDropdown(label: String, values: List<T>, sel: Set<T>, set: (Set<T>) -> Unit, name: (T) -> String, modifier: Modifier,
                      icon: @Composable (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton({ open = true }, Modifier.fillMaxWidth()) {
            Text("$label: " + when (sel.size) { 0 -> stringResource(R.string.lib_any); 1 -> name(sel.first()); else -> "${sel.size}" },
                Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Icon(Icons.Rounded.ArrowDropDown, null)
        }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.lib_any), fontWeight = FontWeight.SemiBold) }, { set(emptySet()); open = false })
            for (v in values) DropdownMenuItem({ Text(name(v)) }, { set(if (v in sel) sel - v else sel + v) },
                leadingIcon = { icon(v) }, trailingIcon = { Checkbox(v in sel, { set(if (v in sel) sel - v else sel + v) }) })
        }
    }
}
