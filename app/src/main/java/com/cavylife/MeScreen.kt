package com.cavylife

import androidx.compose.material.icons.rounded.Bloodtype

import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.CalendarMonth
import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material3.Icon
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun upd(f: (Settings) -> Settings) = App.store.update { it.copy(settings = f(it.settings)) }
private fun updProfile(f: (Profile) -> Profile) = App.store.update { s -> s.copy(profile = s.profile?.let(f)) }
internal fun hhmm(min: Int) = "%02d:%02d".format(min / 60, min % 60)

/** Settings search: each area's title plus the labels inside it (matched in both languages). */
private val SEARCH_KEYS = mapOf(
    R.string.me_cavy to listOf(R.string.cavy_name, R.string.tm_games_row, R.string.open_wardrobe, R.string.wardrobe, R.string.moods),
    R.string.me_goals to listOf(R.string.ob_main_goal, R.string.ob_extra_goals, R.string.height_cm, R.string.weight_kg, R.string.target_kg),
    R.string.me_fasting to listOf(R.string.plan_presets, R.string.max_fast, R.string.plan_auto, R.string.usual_start),
    R.string.me_water to listOf(R.string.glass_size, R.string.water_target),
    R.string.me_steps to listOf(R.string.step_goal, R.string.stairs_goal),
    R.string.me_notifications to listOf(R.string.nt_start, R.string.nt_goal, R.string.nt_stages, R.string.nt_water, R.string.nt_window, R.string.nt_electrolytes, R.string.nt_weigh, R.string.nt_reading, R.string.nt_hints, R.string.awake_hours),
    R.string.nt_watch_head to listOf(R.string.nt_watch_hint, R.string.nt_watch_fast, R.string.nt_watch_remind, R.string.nt_watch_rest, R.string.nt_watch_milestones),
    R.string.es_week to listOf(R.string.days_week, R.string.mk_split_q, R.string.es_pick_days),
    R.string.es_places to listOf(R.string.mk_items, R.string.edit_place, R.string.add_place),
    R.string.es_defaults to listOf(R.string.mk_time, R.string.mk_warmup, R.string.mk_cooldown, R.string.mk_supersets, R.string.es_rest, R.string.es_machine_rest),
    R.string.es_alerts to listOf(R.string.es_rest_sound, R.string.es_rest_vibrate, R.string.es_workout_notif, R.string.es_units, R.string.es_rest_tone, R.string.es_rest_warn, R.string.es_w_step, R.string.es_input),
    R.string.es_lists to listOf(R.string.es_favs, R.string.es_hidden, R.string.es_weights, R.string.card_routines, R.string.card_own, R.string.photos_all),
    R.string.me_modules to listOf(R.string.me_modules),
    R.string.me_look to listOf(R.string.dial_title, R.string.dial_default, R.string.palette, R.string.dark_mode, R.string.ob_language, R.string.main_swipe),
    R.string.serious_mode to listOf(R.string.serious_auto, R.string.palette),
    R.string.hc_title to listOf(R.string.hc_import, R.string.hc_reconnect),
    R.string.me_backup to listOf(R.string.backup_export, R.string.backup_import, R.string.backup_choose_folder, R.string.drive_title, R.string.drive_restore),
    R.string.how_fasting_works to emptyList(),
    R.string.health_title to emptyList(),
    R.string.me_reset to listOf(R.string.reset_button),
    R.string.me_about to listOf(R.string.check_updates, R.string.share_app, R.string.feedback, R.string.licences, R.string.whats_new, R.string.github_page, R.string.count_on),
)

private fun areaMatches(ctx: android.content.Context, title: Int, q: String) =
    matches(q, (listOf(title) + SEARCH_KEYS[title].orEmpty()).flatMap { Lang.both(ctx, it) })

/** What the settings search box holds (rows that do not match are hidden). */
private val LocalQuery = androidx.compose.runtime.staticCompositionLocalOf { "" }

/** True while a Me settings area is open (a menu tap then closes it instead of scrolling). */
val meAreaOpen = androidx.compose.runtime.mutableStateOf(false)

/** Set to a settings area to open it (popups with ideas). */
val openMeArea = androidx.compose.runtime.mutableStateOf<Int?>(null)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MeScreen(s: AppState, modifier: Modifier, reset: Int, startArea: Int? = null, onInfo: () -> Unit) {
    val p = s.profile ?: return
    val st = s.settings
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var timeEdit by remember { mutableStateOf<Pair<Int, (Int) -> Unit>?>(null) }
    var confirmImport by remember { mutableStateOf<android.net.Uri?>(null) }
    var showPreview by remember { mutableStateOf(false) }
    var area by rememberSaveable(reset) { mutableStateOf(startArea) } // which settings area is open; null = the list
    var query by rememberSaveable(reset) { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(area) { meAreaOpen.value = area != null }
    androidx.compose.runtime.LaunchedEffect(openMeArea.value) { openMeArea.value?.let { area = it; openMeArea.value = null } }
    val listScroll = rememberTopScroll(Tab.ME) // kept here so coming back from an area returns to the same spot
    BackHandler(area != null) { area = null }
    fun say(res: Int) { scope.launch { snack.showSnackbar(ctx.getString(res)) } }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { writeBackup(App.store.state.value, it, noteDir(ctx)) } }.isSuccess }
            say(if (ok) R.string.backup_saved else R.string.backup_failed)
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> confirmImport = uri }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            upd { it.copy(backupTree = uri.toString()) }
            Backups.schedule(ctx, runNow = true)
            say(R.string.backup_folder_set)
        }
    }
    val notifAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { App.instance.refresh() }

    Box(modifier) {
        androidx.compose.animation.AnimatedContent(area, label = "me", transitionSpec = { slideFade(targetState != null) }) { open ->
        Column(Modifier.verticalScroll(if (open == null) listScroll else rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(if (open == null) 8.dp else 12.dp)) {
            if (open == null) {
                Header(s, p)
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.search_settings)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) } })
            }
            val q = if (open == null) query else ""
            if (q.isNotBlank() && SEARCH_KEYS.keys.none { areaMatches(ctx, it, q) }) Text(stringResource(R.string.no_results), Modifier.padding(16.dp))
            androidx.compose.runtime.CompositionLocalProvider(LocalQuery provides q) {
            // While searching, the matching rows sit in one card.
            val wrap: @Composable (@Composable () -> Unit) -> Unit = { body -> if (q.isBlank()) body() else Card(Modifier.fillMaxWidth()) { Column { body() } } }
            wrap {
            open?.let { o ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ area = null }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                    Text(stringResource(o), style = MaterialTheme.typography.titleLarge)
                }
            }
            Group(R.string.grp_you, open) {
            Area(R.string.me_cavy, Icons.Rounded.Pets, furName(p.fur).substringBefore(" ("), open, { area = it }, parts = true) {
                Part {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CavyView(force = true, look = CavyLook(Mood.CALM, false, 0f, p.fur, shape = cavyShape(s), fx = st.cavyFx, maker = st.maker), modifier = Modifier.size(90.dp), alive = true)
                    Spacer(Modifier.width(12.dp))
                    var name by remember(p.cavyName) { mutableStateOf(p.cavyName) }
                    OutlinedTextField(name, { name = it.take(20); if (it.isNotBlank()) updProfile { pr -> pr.copy(cavyName = it.trim().take(20)) } },
                        label = { Text(stringResource(R.string.cavy_name)) }, singleLine = true)
                }
                var maker by remember { mutableStateOf(false) }
                Button({ maker = true }, Modifier.fillMaxWidth()) { Text("🎨 " + stringResource(R.string.make_cavy)) }
                if (maker) CavyMakerDialog(s) { maker = false }
                if (s.has(Module.WARDROBE)) FilledTonalButton({ wardrobeOpen.value = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.open_wardrobe)) }
                FilledTonalButton({ gamesOpen.value = true }, Modifier.fillMaxWidth()) { Text("🎮 " + stringResource(R.string.tm_games_row)) }
                var moods by remember { mutableStateOf(false) }
                OutlinedButton({ moods = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.moods)) }
                if (moods) MoodsDialog { moods = false }
                Toggle(stringResource(R.string.cavy_sounds), st.cavySounds) { on -> App.store.update { it.copy(settings = it.settings.copy(cavySounds = on)) } }
                }
                Part(stringResource(R.string.cavy_3d)) {
                for ((k, r) in CAVY_FX.zip(listOf(R.string.fx_shade, R.string.fx_shadow, R.string.fx_shine, R.string.fx_tilt, R.string.fx_moves)))
                    Toggle(stringResource(r), k in st.cavyFx) { on -> App.store.update { it.copy(settings = it.settings.copy(cavyFx = if (on) it.settings.cavyFx + k else it.settings.cavyFx - k)) } }
                }
            }

            Area(R.string.me_goals, Icons.Rounded.Flag, s.weights.maxByOrNull { it.at }?.let { "%.1f kg".format(it.kg) } ?: goalName(p.mainGoal), open, { area = it }, parts = true) {
                Part(stringResource(R.string.part_main_goal)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (g in Goal.entries) OneChip(p.mainGoal == g, { updProfile { it.copy(mainGoal = g, extraGoals = it.extraGoals - g) } }, { Text(goalName(g)) })
                }
                }
                Part(stringResource(R.string.part_extra_goals)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (g in Goal.entries.filter { it != p.mainGoal }) ManyChip(g in p.extraGoals,
                        { updProfile { it.copy(extraGoals = if (g in it.extraGoals) it.extraGoals - g else it.extraGoals + g) } }, { Text(goalName(g)) })
                }
                }
                Part(stringResource(R.string.part_body)) { BodyEditor(s, p) { say(R.string.saved) } }
            }

            }

            Group(R.string.grp_fasting, open) {
            Area(R.string.me_fasting, Icons.Rounded.Timer, planName(s.goalMin), open, { area = it }, parts = true) {
                FastingPlanEditor(s.goalMin, st.maxFastMin, st.autoAdjust,
                    onGoal = { g -> App.store.update { setGoal(it, g) } },
                    onMax = { m -> App.store.update { setMaxFast(it, m) } },
                    onAuto = { v -> upd { it.copy(autoAdjust = v) } })
                Part { Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.usual_start, hhmm(p.usualStartMin)), Modifier.weight(1f))
                    TextButton({ timeEdit = p.usualStartMin to { m -> updProfile { it.copy(usualStartMin = m) } } }) { Text(stringResource(R.string.edit)) }
                } }
            }

            if (s.has(Module.WATER)) Area(R.string.me_water, Icons.Rounded.WaterDrop, "${fmtLitres(waterTargetMl(s))} L", open, { area = it }, parts = true) {
                Part(stringResource(R.string.glass_size)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (ml in listOf(150, 200, 250, 300, 330, 500)) OneChip(st.glassMl == ml, { upd { it.copy(glassMl = ml) } }, { Text("$ml ml") })
                }
                }
                val auto = waterTargetMl(s.copy(settings = st.copy(waterTargetMl = null)))
                Part(stringResource(R.string.water_target)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OneChip(st.waterTargetMl == null, { upd { it.copy(waterTargetMl = null) } }, { Text(stringResource(R.string.water_auto, fmtLitres(auto))) })
                    for (ml in listOf(1500, 2000, 2500, 3000, 3500)) OneChip(st.waterTargetMl == ml, { upd { it.copy(waterTargetMl = ml) } }, { Text("${fmtLitres(ml)} L") })
                }
                }
            }

            if (s.has(Module.EXERCISE)) Area(R.string.me_steps, Icons.AutoMirrored.Rounded.DirectionsWalk, "${st.stepGoal}", open, { area = it }) {
                Text(stringResource(R.string.step_goal))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (n in listOf(5000, 6000, 8000, 10000, 12000)) OneChip(st.stepGoal == n, { upd { it.copy(stepGoal = n) } }, { Text("$n") })
                }
                Text(stringResource(R.string.stairs_goal), Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (n in listOf(3, 5, 10, 15, 20, 30)) OneChip(st.stairsGoal == n, { upd { it.copy(stairsGoal = n) } }, { Text("$n") })
                }
            }

            Area(R.string.me_notifications, Icons.Rounded.Notifications, stringResource(R.string.notif_count, listOf(st.notif.startReminder, st.notif.goalReached, st.notif.stages, st.notif.water, st.notif.windowClosing, st.notif.electrolytes, st.notif.weigh).count { it }), open, { area = it }) {
                if (!Alarms.canNotify(ctx) && Build.VERSION.SDK_INT >= 33)
                    Button({ notifAsk.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text(stringResource(R.string.allow_notifications)) }
                val n = st.notif
                Toggle(stringResource(R.string.nt_start), n.startReminder) { v -> upd { it.copy(notif = it.notif.copy(startReminder = v)) } }
                Toggle(stringResource(R.string.nt_goal), n.goalReached) { v -> upd { it.copy(notif = it.notif.copy(goalReached = v)) } }
                Toggle(stringResource(R.string.nt_stages), n.stages) { v -> upd { it.copy(notif = it.notif.copy(stages = v)) } }
                Toggle(stringResource(R.string.nt_water), n.water) { v -> upd { it.copy(notif = it.notif.copy(water = v)) } }
                Toggle(stringResource(R.string.nt_window), n.windowClosing) { v -> upd { it.copy(notif = it.notif.copy(windowClosing = v)) } }
                Toggle(stringResource(R.string.nt_eat_live), st.eatNotif) { v -> upd { it.copy(eatNotif = v) } }
                Toggle(stringResource(R.string.nt_electrolytes), n.electrolytes) { v -> upd { it.copy(notif = it.notif.copy(electrolytes = v)) } }
                Toggle(stringResource(R.string.nt_weigh), n.weigh) { v -> upd { it.copy(notif = it.notif.copy(weigh = v)) } }
                if (s.has(Module.READING)) Toggle(stringResource(R.string.nt_reading), n.reading) { v -> upd { it.copy(notif = it.notif.copy(reading = v)) } }
                Toggle(stringResource(R.string.nt_hints), st.hints) { v -> upd { it.copy(hints = v) } }
                Toggle(stringResource(R.string.nt_weekly), n.weekly) { v -> upd { it.copy(notif = it.notif.copy(weekly = v)) } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.awake_hours, hhmm(st.awakeFromMin), hhmm(st.awakeToMin)), Modifier.weight(1f))
                    TextButton({ timeEdit = st.awakeFromMin to { m -> if (validAwake(m, st.awakeToMin)) upd { it.copy(awakeFromMin = m) } else say(R.string.err_awake) } }) { Text(hhmm(st.awakeFromMin)) }
                    TextButton({ timeEdit = st.awakeToMin to { m -> if (validAwake(st.awakeFromMin, m)) upd { it.copy(awakeToMin = m) } else say(R.string.err_awake) } }) { Text(hhmm(st.awakeToMin)) }
                }
            }
            // The watch has its own place: alerts sent so a watch app (Notify for Mi Band...) passes them on.
            Area(R.string.nt_watch_head, Icons.Rounded.Watch, stringResource(R.string.notif_count, listOf(st.notif.watchFast, st.notif.watchRemind, st.notif.watchRest, st.notif.watchMilestones).count { it }), open, { area = it }) {
                val n = st.notif
                Text(stringResource(R.string.nt_watch_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.nt_watch_hours, hhmm(st.awakeFromMin), hhmm(st.awakeToMin)), style = MaterialTheme.typography.bodySmall, color = LocalAccentText.current)
                Toggle(stringResource(R.string.nt_watch_fast), n.watchFast) { v -> upd { it.copy(notif = it.notif.copy(watchFast = v)) } }
                Toggle(stringResource(R.string.nt_watch_remind), n.watchRemind) { v -> upd { it.copy(notif = it.notif.copy(watchRemind = v)) } }
                Toggle(stringResource(R.string.nt_watch_rest), n.watchRest) { v -> upd { it.copy(notif = it.notif.copy(watchRest = v)) } }
                Toggle(stringResource(R.string.nt_watch_milestones), n.watchMilestones) { v -> upd { it.copy(notif = it.notif.copy(watchMilestones = v)) } }
                // Can the phone close the watch app at night? (Then alerts and heart rate both stop.)
                for (a in rememberWatchApps()) WatchAppFix(a)
                // Nothing on the watch? A test in 10 s (lock the phone meanwhile) and what to check in the watch app.
                var test by remember { mutableStateOf<String?>(null) }
                OutlinedButton({ test = Alarms.watchTest(ctx) ?: "sent" }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.watch_test)) }
                test?.let { r ->
                    Text(stringResource(when (r) { "app" -> R.string.watch_test_app; "channel" -> R.string.watch_test_channel; else -> R.string.watch_test_sent }),
                        style = MaterialTheme.typography.bodySmall)
                    if (r != "sent") TextButton({ ctx.startActivity(android.content.Intent(if (r == "channel") android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS else android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName).putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CH_WATCH)) }) {
                        Text(stringResource(R.string.open_settings)) }
                }
            }

            }

            if (s.has(Module.EXERCISE)) Group(R.string.grp_exercise, open) {
            Area(R.string.es_week, Icons.Rounded.CalendarMonth, st.trainDays.size.takeIf { it > 0 }?.let { stringResource(R.string.days_n, it) } ?: "", open, { area = it }, parts = true) { ExWeekSettings(s) }
            Area(R.string.es_places, Icons.Rounded.FitnessCenter, "${s.places.size}", open, { area = it }) { ExPlaces(s) }
            Area(R.string.es_defaults, Icons.Rounded.Timer, "${st.defMinutes} min", open, { area = it }, parts = true) { ExDefaults(s) }
            Area(R.string.es_alerts, Icons.Rounded.Notifications, if (st.lb) "lb" else "kg", open, { area = it }, parts = true) { ExAlerts(s) }
            Area(R.string.es_lists, Icons.Rounded.Favorite, "", open, { area = it }, parts = true) { ExLists(s) }
            }

            Group(R.string.grp_app, open) {
            if (s.has(Module.DIABETES)) Area(R.string.dm_title, androidx.compose.material.icons.Icons.Rounded.Bloodtype, stringResource(if (st.diabType == 1) R.string.dm_type1 else R.string.dm_type2), open, { area = it }, parts = true) { DiabetesSettings(s) }
            Area(R.string.me_modules, Icons.Rounded.Extension, stringResource(R.string.modules_on, Module.entries.count { s.has(it) }, Module.entries.size - 1), open, { area = it }) {
                Text(stringResource(R.string.modules_note), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 4.dp))
                ModuleSwitches(st.modulesOff, st.modulesOn) { off, on -> upd { it.copy(modulesOff = off, modulesOn = on) } }
            }
            Area(R.string.me_look, Icons.Rounded.Palette, paletteName(st.palette), open, { area = it }, parts = true) {
                Part(stringResource(R.string.dial_title)) { Toggle(stringResource(R.string.dial_default), st.homeDial) { on -> upd { it.copy(homeDial = on) } } }
                Part(stringResource(R.string.palette)) { for (pal in Palette.entries) PaletteRow(paletteSwatch(pal), paletteName(pal), st.palette == pal) { upd { it.copy(palette = pal) } } }
                Part(stringResource(R.string.dark_mode)) {
                val modes = listOf(DarkMode.SYSTEM to R.string.dark_system, DarkMode.LIGHT to R.string.dark_light, DarkMode.DARK to R.string.dark_dark)
                Segmented(modes.map { stringResource(it.second) }, modes.indexOfFirst { it.first == st.dark }) { i -> upd { it.copy(dark = modes[i].first) } }
                }
                Part(stringResource(R.string.part_language)) {
                val cur = currentLanguage()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OneChip(cur == null, { setLanguage(null) }, { Text(stringResource(R.string.lang_phone)) })
                    OneChip(cur == "en", { setLanguage("en") }, { Text("English") })
                    OneChip(cur == "pt", { setLanguage("pt") }, { Text("Português") })
                }
                }
                Part {
                Toggle(stringResource(R.string.main_swipe), st.mainSwipe) { v -> upd { it.copy(mainSwipe = v) } }
                Text(stringResource(R.string.main_swipe_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Area(R.string.serious_mode, Icons.Rounded.WorkOutline, stringResource(if (s.serious()) R.string.on else R.string.off), open, { area = it }) {
                Toggle(stringResource(R.string.serious_mode), st.serious) { v -> upd { it.copy(serious = v) } }
                Text(stringResource(R.string.serious_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.palette), style = MaterialTheme.typography.titleSmall, color = LocalAccentText.current)
                val calm = androidx.compose.ui.res.stringArrayResource(R.array.calm_names)
                for (c in Calm.entries) PaletteRow(calmSwatch(c), calm[c.ordinal], st.calm == c) { upd { it.copy(calm = c) } }
                Toggle(stringResource(R.string.serious_auto), st.seriousAuto) { v -> upd { it.copy(seriousAuto = v) } }
                Text(stringResource(R.string.serious_auto_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Area(R.string.hc_title, Icons.Rounded.Favorite, stringResource(if (st.healthConnect) R.string.on else R.string.off), open, { area = it }) {
                HealthConnectSettings(s)
            }

            Area(R.string.me_backup, Icons.Rounded.Backup, stringResource(if (st.backupTree != null) R.string.backup_daily_on else R.string.backup_manual), open, { area = it }) {
                Text(stringResource(R.string.backup_note), style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({ export.launch("CavyLife-backup-${LocalDate.now()}.zip") }) { Text(stringResource(R.string.backup_export)) }
                    FilledTonalButton({ import.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }) { Text(stringResource(R.string.backup_import)) }
                }
                FilledTonalButton({ folder.launch(null) }) {
                    Text(stringResource(if (st.backupTree == null) R.string.backup_choose_folder else R.string.backup_change_folder))
                }
                Text(if (st.lastBackupAt == 0L) stringResource(R.string.backup_never)
                    else stringResource(R.string.backup_last, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(Instant.ofEpochMilli(st.lastBackupAt).atZone(ZoneId.systemDefault()))))
                androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 8.dp))
                DriveSection()
            }

            if (open == null && areaMatches(ctx, R.string.how_fasting_works, q)) Row(Modifier.fillMaxWidth().clickable(onClick = onInfo).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                RowIcon(Icons.AutoMirrored.Rounded.MenuBook)
                Text(stringResource(R.string.how_fasting_works), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Area(R.string.health_title, Icons.Rounded.HealthAndSafety, "", open, { area = it }) { Text(stringResource(R.string.health_text)) }

            Area(R.string.me_reset, Icons.Rounded.RestartAlt, "", open, { area = it }) { ResetArea { export.launch("CavyLife-backup-${java.time.LocalDate.now()}.zip") } }

            // Easter egg: 5 quick taps on the ⓘ turn VIP on (a party, every wardrobe item) or off again.
            var taps by remember { mutableStateOf(listOf<Long>()) }
            var party by remember { mutableStateOf(false) }
            if (party) VipParty { party = false }
            Area(R.string.me_about, Icons.Rounded.Info, BuildConfig.VERSION_NAME, open, { area = it }, onIcon = {
                val now = System.currentTimeMillis()
                taps = (taps.filter { now - it < 2_500 } + now)
                if (taps.size >= 5) {
                    taps = emptyList()
                    val on = !App.store.state.value.settings.vip
                    App.store.update { setVip(it, on) }
                    if (on) party = true else say(R.string.vip_off)
                }
            }) {
                Text("CavyLife ${BuildConfig.VERSION_NAME} alpha", Modifier.padding(bottom = 4.dp))
                FilledTonalButton({ scope.launch { if (!Updater.check()) say(R.string.up_to_date) } }) { Text(stringResource(R.string.check_updates)) }
                TextButton({
                    val text = ctx.getString(R.string.share_app_text, "https://github.com/TACS1997/cavylife-app/releases/latest/download/CavyLife.apk")
                    ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), null))
                }) { Text("📤 " + stringResource(R.string.share_app)) }
                Toggle(stringResource(R.string.count_on), st.countMe) { v -> upd { it.copy(countMe = v) } }
                Text(stringResource(R.string.count_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                var fb by remember { mutableStateOf(false) }
                TextButton({ fb = true }) { Text("💬 " + stringResource(R.string.feedback)) }
                if (fb) FeedbackDialog { fb = false }
                var notes by remember { mutableStateOf(false) }
                TextButton({ notes = true }) { Text(stringResource(R.string.whats_new)) }
                if (notes) ReleaseNotesDialog(s, RELEASES) { notes = false }
                val web = androidx.compose.ui.platform.LocalUriHandler.current
                TextButton({ runCatching { web.openUri("https://github.com/TACS1997/cavylife-app") } }) { Text(stringResource(R.string.github_page)) }
                var lic by remember { mutableStateOf(false) }
                TextButton({ lic = true }) { Text(stringResource(R.string.licences)) }
                if (lic) LicencesDialog { lic = false }
                if (BuildConfig.DEBUG) TextButton({ showPreview = !showPreview }) { Text("Cavy preview (debug)") }
                if (showPreview) CavyPreview()
            }
            }
            }
            }
        }
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
    }

    timeEdit?.let { (min, set) -> TimeOnlyDialog(min, { timeEdit = null }) { set(it); timeEdit = null } }
    confirmImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmImport = null },
            title = { Text(stringResource(R.string.backup_import)) },
            text = { Text(stringResource(R.string.import_confirm)) },
            confirmButton = {
                TextButton({
                    confirmImport = null
                    scope.launch {
                        val restored = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)!!.use { readBackup(it, noteDir(ctx)) } }.getOrNull() }
                        // Keep this phone's backup folder: the permission for it doesn't travel with the file.
                        if (restored == null) say(R.string.import_failed)
                        else { App.store.replace(restored.copy(settings = restored.settings.copy(backupTree = App.store.state.value.settings.backupTree))); say(R.string.import_done) }
                    }
                }) { Text(stringResource(R.string.import_replace)) }
            },
            dismissButton = { TextButton({ confirmImport = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun BodyEditor(s: AppState, p: Profile, saved: () -> Unit) {
    // Keyed on the stored values, so an import (or another change) refreshes the fields instead of saving old ones back.
    var height by remember(p.heightCm) { mutableStateOf(p.heightCm.toString()) }
    var weight by remember(s.weights) { mutableStateOf(s.weights.maxByOrNull { it.at }?.kg?.toString() ?: "") }
    var target by remember(p.targetKg) { mutableStateOf(p.targetKg?.toString() ?: "") }
    val err = bodyError(height, weight, target, p.mainGoal)
    NumField(height, { height = it }, stringResource(R.string.height_cm))
    NumField(weight, { weight = it }, stringResource(R.string.weight_kg))
    NumField(target, { target = it }, stringResource(if (p.mainGoal == Goal.LOSE_WEIGHT) R.string.target_kg else R.string.target_kg_optional))
    if (err != null) Text(stringResource(err), color = MaterialTheme.colorScheme.error)
    Button({
        App.store.update { st ->
            val w = weight.toNum()!!
            val last = st.weights.maxByOrNull { it.at }?.kg
            st.copy(
                profile = st.profile?.copy(heightCm = height.toNum()!!.toInt(), targetKg = target.toNum()),
                weights = if (last == w) st.weights else st.weights + Weight(System.currentTimeMillis(), w),
            )
        }
        saved()
    }, enabled = err == null) { Text(stringResource(R.string.save)) }
}

/** In the list: a row with icon, title and current value. When open: its settings, full page. */
@Composable
private fun Area(title: Int, icon: ImageVector, value: String, open: Int?, onOpen: (Int) -> Unit, onIcon: (() -> Unit)? = null, parts: Boolean = false, content: @Composable () -> Unit) {
    val q = LocalQuery.current
    if (open == null && q.isNotBlank() && !areaMatches(LocalContext.current, title, q)) return
    when (open) {
        null -> Row(Modifier.fillMaxWidth().clickable { onOpen(title) }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onIcon == null) RowIcon(icon)
            else Row(Modifier.clickable(interactionSource = null, indication = null, onClick = onIcon)) { RowIcon(icon) } // no ripple: a secret
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
                if (q.isNotBlank()) Lang.other(LocalContext.current, title)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            // The value never squeezes the title onto two lines: it takes at most the space left and ends in "…".
            Text(value, Modifier.padding(start = 8.dp).widthIn(max = 130.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        title -> if (parts) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content() } else Part { content() }
        else -> {}
    }
}

@Composable
private fun RowIcon(icon: ImageVector) {
    Box(Modifier.size(36.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
    }
    Spacer(Modifier.width(14.dp))
}

/** A small heading and a card holding its rows (only in the list). */
@Composable
private fun Group(label: Int, open: Int?, content: @Composable () -> Unit) {
    if (open != null || LocalQuery.current.isNotBlank()) { content(); return }
    Text(stringResource(label).uppercase(), Modifier.padding(start = 8.dp, top = 8.dp), style = MaterialTheme.typography.labelMedium, color = LocalAccentText.current)
    Card(Modifier.fillMaxWidth()) { Column { content() } }
}

@Composable
private fun Header(s: AppState, p: Profile) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        CavyView(cavyLook(s, rememberNow(), ZoneId.systemDefault()), Modifier.size(130.dp), tappable = true, name = p.cavyName)
        if (!s.serious()) Text(p.cavyName, style = MaterialTheme.typography.headlineSmall)
        Text("${goalName(p.mainGoal)} · ${planName(s.goalMin)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!s.serious()) Box(Modifier.padding(top = 6.dp)) { LevelBadge(s) }
    }
}

@Composable
fun paletteName(p: Palette) = stringResource(when (p) {
    Palette.HAY -> R.string.pal_hay; Palette.PASTEL -> R.string.pal_pastel; Palette.BOLD -> R.string.pal_bold
    Palette.OCEAN -> R.string.pal_ocean; Palette.FOREST -> R.string.pal_forest; Palette.BERRY -> R.string.pal_berry
})

@Composable
private fun PaletteRow(swatch: List<androidx.compose.ui.graphics.Color>, name: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.RadioButton(selected, onClick)
        for (c in swatch) Box(Modifier.padding(end = 4.dp).size(22.dp).background(c, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(name)
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(on, set)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeOnlyDialog(min: Int, onDismiss: () -> Unit, onOk: (Int) -> Unit) {
    val t = rememberTimePickerState(min / 60, min % 60, true)
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { TimeInput(t) },
        confirmButton = { TextButton({ onOk(t.hour * 60 + t.minute) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Pick what to erase, offer a backup, then confirm twice (type RESET). */
@Composable
private fun ResetArea(backup: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val labels = androidx.compose.ui.res.stringArrayResource(R.array.reset_parts)
    var parts by remember { mutableStateOf(setOf<ResetPart>()) }
    var step by remember { mutableStateOf(0) } // 0 choose, 1 sure?, 2 type RESET
    var typed by remember { mutableStateOf("") }
    Text(stringResource(R.string.reset_note))
    // "Everything" ticks every part; unticking one part unticks "Everything"; ticking them all ticks it too.
    fun toggle(p: ResetPart) {
        val others = ResetPart.entries - ResetPart.EVERYTHING
        parts = when {
            p == ResetPart.EVERYTHING -> if (p in parts) emptySet() else ResetPart.entries.toSet()
            p in parts -> parts - p - ResetPart.EVERYTHING
            else -> (parts + p).let { n -> if (n.containsAll(others)) n + ResetPart.EVERYTHING else n }
        }
    }
    for (p in ResetPart.entries) Row(Modifier.fillMaxWidth().clickable { toggle(p) }, verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Checkbox(p in parts, { toggle(p) })
        Text(labels[p.ordinal])
    }
    OutlinedButton(backup) { Text(stringResource(R.string.reset_backup_first)) }
    Button({ step = 1 }, enabled = parts.isNotEmpty(), colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
        Text(stringResource(R.string.reset_button))
    }
    if (step == 1) AlertDialog(
        onDismissRequest = { step = 0 },
        title = { Text(stringResource(R.string.reset_sure)) },
        text = { Text(parts.sortedBy { it.ordinal }.joinToString("\n") { "• " + labels[it.ordinal] }) },
        confirmButton = { TextButton({ step = 2 }) { Text(stringResource(R.string.next), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ step = 0 }) { Text(stringResource(R.string.cancel)) } },
    )
    if (step == 2) AlertDialog(
        onDismissRequest = { step = 0; typed = "" },
        title = { Text(stringResource(R.string.reset_type)) },
        text = { OutlinedTextField(typed, { typed = it.uppercase().take(5) }, singleLine = true, label = { Text("RESET") }) },
        confirmButton = {
            TextButton({
                if (ResetPart.PHOTOS in parts || ResetPart.EVERYTHING in parts) for (d in listOf("photos", "exercises", "own"))
                    java.io.File(ctx.filesDir, d).deleteRecursively()
                if (ResetPart.EVERYTHING in parts) noteDir(ctx).deleteRecursively()
                App.store.replace(resetParts(App.store.state.value, parts))
                step = 0; typed = ""; parts = emptySet()
            }, enabled = typed == "RESET") { Text(stringResource(R.string.reset_button), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton({ step = 0; typed = "" }) { Text(stringResource(R.string.cancel)) } },
    )
}
