package com.cavylife

import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Favorite

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.Instant
import java.time.ZoneId

/** The partner's cavy: my cavy's look in their fur colour. */
@Composable
fun partnerLook(s: AppState, p: Partner) = cavyLook(s, rememberNow(), ZoneId.systemDefault()).copy(fur = p.fur, outfit = emptyMap(), headband = true, thirsty = false)

@Composable
private fun trainLevel(e: Experience) = stringResource(when (e) { Experience.NEW -> R.string.cp_exp_new; Experience.SOME -> R.string.cp_exp_some; Experience.EXPERIENCED -> R.string.cp_exp_exp })

/**
 * "Train together": pick who (or add someone), then how to start: today's plan ([onPlan]), the cavy's maker, a routine
 * or a free workout. The partner is remembered for the next gym workout started in the next minutes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
// joining: someone comes into the workout already running, instead of starting one.
fun TrainTogetherDialog(s: AppState, onPlan: (() -> Unit)?, joining: Boolean = false, onDismiss: () -> Unit) {
    if (joining && s.activeWorkout?.partner != null) LaunchedEffect(Unit) { onDismiss() } // the other phone is in
    var who by remember { mutableStateOf(s.partners.lastOrNull()?.id) }
    var editing by remember { mutableStateOf<Partner?>(null) }
    var adding by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<Partner?>(null) }
    var phones by remember { mutableStateOf<Boolean?>(null) } // two phones: true = show my QR, false = scan theirs
    val link by Link.status.collectAsState()
    var two by remember { mutableStateOf(link != Link.Status.OFF) }
    phones?.let { asHost -> TwoPhonesDialog(s, asHost) { id -> phones = null; if (id != null) who = id else if (!asHost && Link.linked(App.store.state.value.activeWorkout)) onDismiss() } }
    editing?.let { p -> PartnerEditDialog(p) { editing = null } }
    if (adding) PartnerEditDialog(null) { id -> adding = false; if (id != null) who = id }
    history?.let { p -> PartnerPage(s, p) { history = null } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.train_together)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Segmented(listOf(stringResource(R.string.cp_one_phone), stringResource(R.string.tp_title)), if (two) 1 else 0) { two = it == 1 }
                Text(stringResource(if (two) R.string.tp_note else R.string.cp_one_note), style = MaterialTheme.typography.bodySmall)
                if (two) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({ phones = true }, Modifier.weight(1f)) { Text(stringResource(R.string.tp_show_qr), maxLines = 2) }
                    if (!joining) FilledTonalButton({ phones = false }, Modifier.weight(1f)) { Text(stringResource(R.string.tp_scan), maxLines = 2) }
                }
                if (!two) Text(stringResource(R.string.cp_who), style = MaterialTheme.typography.titleSmall)
                if (!two) for (p in s.partners) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { who = p.id }
                    .background(if (who == p.id) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CavyView(partnerLook(s, p), Modifier.size(44.dp), bubble = false)
                    Text(p.name, Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.titleMedium)
                    IconButton({ history = p }) { Icon(Icons.Rounded.History, stringResource(R.string.cp_history)) }
                    IconButton({ editing = p }) { Icon(Icons.Rounded.Edit, stringResource(R.string.edit), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (!two) TextButton({ adding = true }) { Icon(Icons.Rounded.PersonAdd, null); Text(" " + stringResource(R.string.cp_add)) }
                val id = (if (!two) who else Link.partnerId.takeIf { link == Link.Status.CONNECTED && Link.host })?.takeIf { w -> s.partners.any { it.id == w } }
                if (joining) Text(stringResource(R.string.cp_join_note), style = MaterialTheme.typography.bodySmall)
                if (joining && !two) Button({ Link.stop(); onDismiss(); who?.let { p -> App.store.update { joinPartner(it, p) } } }, Modifier.fillMaxWidth(), enabled = id != null) { Text(stringResource(R.string.cp_join)) }
                if (id != null && !joining) {
                    // On one phone a link left open from before must not take this workout.
                    fun pick() { if (!two) Link.stop(); pickPartner(id) }
                    Text(stringResource(R.string.cp_how), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
                    if (onPlan != null) Button({ pick(); onDismiss(); onPlan() }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.cp_plan)) }
                    FilledTonalButton({ pick(); onDismiss(); openMaker(single = true) }, Modifier.fillMaxWidth()) { Text(plainText(R.string.cp_maker, R.string.cp_maker_plain)) }
                    FilledTonalButton({ pick(); onDismiss(); workoutsPage.value = "routines" }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.cp_routine)) }
                    OutlinedButton({
                        if (!two) Link.stop(); onDismiss()
                        App.store.update { startWorkout(it, Activity.WEIGHTS, System.currentTimeMillis(), partner = id) }
                    }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.cp_free)) }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Add or edit a partner: name, cavy colour, training experience, body weight (for their first weights). Returns the id. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartnerEditDialog(p: Partner?, onDone: (Long?) -> Unit) {
    var name by remember { mutableStateOf(p?.name ?: "") }
    var fur by remember { mutableStateOf(p?.fur ?: Fur.WHITE) }
    var exp by remember { mutableStateOf(p?.experience ?: Experience.SOME) }
    var kg by remember { mutableStateOf(p?.kg?.let { fmtKg(it) } ?: "") }
    var askDelete by remember { mutableStateOf(false) }
    if (askDelete && p != null) ConfirmDelete(1, { askDelete = false }) {
        // Their sets stay inside the shared workouts; only the profile goes.
        App.store.update { it.copy(partners = it.partners.filter { x -> x.id != p.id }) }
        askDelete = false; onDone(null)
    }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text(stringResource(if (p == null) R.string.cp_new else R.string.cp_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(20) }, label = { Text(stringResource(R.string.cp_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (f in Fur.entries) OneChip(fur == f, { fur = f }, { Text(furName(f)) })
                }
                Segmented(Experience.entries.map { trainLevel(it) }, exp.ordinal) { exp = Experience.entries[it] }
                OutlinedTextField(kg, { kg = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(5) }, label = { Text(stringResource(R.string.cp_kg)) },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                if (p != null) TextButton({ askDelete = true }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton({
                val k = kg.replace(',', '.').toDoubleOrNull()?.takeIf { it in 25.0..300.0 }
                val id = p?.id ?: System.currentTimeMillis()
                val np = Partner(id, name.trim(), fur, exp, k)
                App.store.update { st -> st.copy(partners = if (p == null) st.partners + np else st.partners.map { if (it.id == id) np else it }) }
                onDone(id)
            }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton({ onDone(null) }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A partner's own history: workouts together, couple streak, their records and their recent workouts. */
@Composable
fun PartnerPage(s: AppState, p: Partner, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val theirs = partnerWorkouts(s, p.id).sortedByDescending { it.start }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.close)) }
                    Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                }
                CavyView(partnerLook(s, p), Modifier.size(120.dp).align(Alignment.CenterHorizontally))
                Part(null) {
                    Text(if (theirs.isEmpty()) stringResource(R.string.cp_none) else stringResource(R.string.cp_workouts, theirs.size), fontWeight = FontWeight.SemiBold)
                    coupleStreak(s, System.currentTimeMillis(), zone).takeIf { it > 1 }?.let { Text(stringResource(R.string.cr_streak, it)) }
                    p.kg?.let { Text(stringResource(R.string.cp_kg) + ": " + fmtKg(it)) }
                    Text(trainLevel(p.experience), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val recs = records(theirs)
                if (recs.isNotEmpty()) Part(stringResource(R.string.card_prs)) {
                    for (r in recs) ExDb.byId(ctx, r.exId)?.let { e ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(ExDb.name(ctx, e), Modifier.weight(1f))
                            Text(setText(r.set), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (theirs.isNotEmpty()) Part(stringResource(R.string.history)) {
                    for (w in theirs.take(20)) {
                        val sets = w.steps.sumOf { st -> st.sets.count { it.done && !it.warm } }
                        Text("${dayFmt().format(Instant.ofEpochMilli(w.start).atZone(zone))} · ${workoutTitle(ctx, w)}", fontWeight = FontWeight.SemiBold, maxLines = 2)
                        Text(stringResource(R.string.wk_last_line, sets, durationMin(w, 0)), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Running couples workout: both cavies, the one whose turn it is lit up. */
@Composable
fun TurnBanner(s: AppState, w: Workout, look: CavyLook) {
    val p = s.partners.firstOrNull { it.id == w.partner } ?: return
    if (w.steps.getOrNull(w.current)?.isTogether() == true) { // both at the same time: both cavies lit, no turns
        // Tap a cavy to put that person's side on screen.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            CavyView(look, Modifier.size(48.dp).clickable { viewOther.value = null }, bubble = false)
            CavyView(partnerLook(s, p), Modifier.size(48.dp).clickable { viewOther.value = w.id }, bubble = false)
            Text(stringResource(R.string.cp_together_now, p.name), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleSmall, color = LocalAccentText.current)
        }
        return
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((mine, name) in listOf(true to stringResource(R.string.cp_you), false to p.name)) {
            val on = mine != w.pTurn
            val shown = mine != (viewOther.value == w.id) // whose side is on screen: tap a name to switch
            Surface({ viewOther.value = if (mine) null else w.id }, Modifier.weight(1f), shape = RoundedCornerShape(16.dp),
                color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = if (shown) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CavyView(if (mine) look else partnerLook(s, p), Modifier.size(if (on) 52.dp else 40.dp), bubble = false)
                    Column(Modifier.padding(start = 6.dp)) {
                        Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        if (on) Text(if (mine) stringResource(R.string.cp_your_turn) else stringResource(R.string.cp_their_turn), style = MaterialTheme.typography.labelMedium,
                            color = LocalAccentText.current)
                    }
                }
            }
        }
    }
}

/** The couples part of the workout summary: totals and the four friendly challenges. */
@Composable
fun CouplesSummary(s: AppState, w: Workout) {
    val p = s.partners.firstOrNull { it.id == w.partner } ?: return
    val r = couplesResult(s, w)
    Part(stringResource(R.string.cp_with, p.name)) {
        CavyView(partnerLook(s, p).copy(trophy = r.teamGoal), Modifier.size(90.dp).align(Alignment.CenterHorizontally), bubble = false)
        Text(stringResource(R.string.cr_lifted, "%.0f".format(r.meLifted), p.name, "%.0f".format(r.partnerLifted)), fontWeight = FontWeight.SemiBold)
        Text(stringResource(if (r.teamGoal) R.string.cr_team_yes else R.string.cr_team_no), color = if (r.teamGoal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.cr_duel, r.duelMe, r.duelPartner, p.name))
        Text(stringResource(R.string.cr_better, r.betterMe, p.name, r.betterPartner))
        val total = "%.0f".format(r.meLifted + r.partnerLifted)
        Text(r.lastTotal?.let { stringResource(R.string.cr_total_last, total, "%.0f".format(it)) } ?: stringResource(R.string.cr_total, total))
        coupleStreak(s, System.currentTimeMillis(), ZoneId.systemDefault()).takeIf { it > 1 }?.let { Text(stringResource(R.string.cr_streak, it), fontWeight = FontWeight.SemiBold) }
    }
}

/** Workouts card: every workout done with a partner, newest first; opens the full list. */
@Composable
fun PartnerTrainingCard(s: AppState) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val all = partnerTraining(s)
    if (all.isEmpty()) return
    val name = { w: Workout -> s.partners.firstOrNull { it.id == w.partner }?.name ?: "" }
    // Full width: the last workouts together as rows with the partner's cavy.
    if (!LocalHalf.current) {
        Card(Modifier.fillMaxWidth().clickable { workoutsPage.value = "partners" }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CardHeader(Icons.Rounded.Groups, stringResource(R.string.cp_training_title))
                Text(if (all.size == 1) stringResource(R.string.cp_one_together) else stringResource(R.string.cp_n_together, all.size),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                for (w in all.take(3)) Row(verticalAlignment = Alignment.CenterVertically) {
                    s.partners.firstOrNull { it.id == w.partner }?.let { CavyView(partnerLook(s, it), Modifier.size(36.dp), bubble = false) }
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(workoutTitle(ctx, w), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text("${dayFmt().format(Instant.ofEpochMilli(w.start).atZone(zone))} · ${name(w)}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        return
    }
    HalfCard(Icons.Rounded.Groups, stringResource(R.string.cp_training_title), if (all.size == 1) stringResource(R.string.cp_one_together) else stringResource(R.string.cp_n_together, all.size), null,
        onClick = { workoutsPage.value = "partners" }) {
        for (w in all.take(3)) Text("${dayFmt().format(Instant.ofEpochMilli(w.start).atZone(zone))} · ${name(w)} · ${workoutTitle(ctx, w)}",
            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

@Composable
fun PartnerTrainingPage(s: AppState) {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    var open by remember { mutableStateOf<Workout?>(null) }
    open?.let { w -> WorkoutPage(s, w) { open = null } }
    for (w in partnerTraining(s)) Card(Modifier.fillMaxWidth().clickable { open = w }) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            s.partners.firstOrNull { it.id == w.partner }?.let { CavyView(partnerLook(s, it), Modifier.size(44.dp), bubble = false) }
            Column(Modifier.padding(start = 10.dp)) {
                Text("${s.partners.firstOrNull { it.id == w.partner }?.name ?: ""} · ${workoutTitle(ctx, w)}", fontWeight = FontWeight.SemiBold)
                Text("${dayFmt().format(Instant.ofEpochMilli(w.start).atZone(zone))} ${fmtClock(w.start, zone)} · ${lengthText(w, 0)}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Workouts card: a few numbers about the main partner (choose one first); opens every stat we have. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MainPartnerCard(s: AppState) {
    if (s.partners.isEmpty()) return
    val zone = ZoneId.systemDefault()
    val p = s.partners.firstOrNull { it.id == s.settings.mainPartner }
    if (p == null) {
        HalfCard(Icons.Rounded.Favorite, stringResource(R.string.cp_main_title), null, stringResource(R.string.cp_main_pick)) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (x in s.partners) OneChip(false, { App.store.update { it.copy(settings = it.settings.copy(mainPartner = x.id)) } }, { Text(x.name) })
            }
        }
        return
    }
    val st = partnerStats(s, p.id, System.currentTimeMillis(), zone)
    // Full width: their cavy and name, then the four numbers side by side.
    if (!LocalHalf.current) {
        Card(Modifier.fillMaxWidth().clickable { workoutsPage.value = "mainpartner" }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CardHeader(Icons.Rounded.Favorite, stringResource(R.string.cp_main_title))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CavyView(partnerLook(s, p), Modifier.size(64.dp), bubble = false)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(p.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        st.lastAt?.let { Text(stringResource(R.string.cp_last_together, dayFmt().format(Instant.ofEpochMilli(it).atZone(zone))),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    for ((v, l) in listOf("${st.workouts}" to stringResource(R.string.cp_s_workouts), "${st.streakWeeks}" to stringResource(R.string.cp_s_streak),
                        fmtW(st.liftedTogether) to stringResource(R.string.cp_s_lifted), "${st.duelsMe} : ${st.duelsThem}" to stringResource(R.string.cp_s_duels)))
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(v, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(l, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                }
            }
        }
        return
    }
    HalfCard(Icons.Rounded.Favorite, stringResource(R.string.cp_main_title), p.name, listOfNotNull(
        if (st.workouts == 1) stringResource(R.string.cp_one_together) else stringResource(R.string.cp_n_together, st.workouts),
        st.streakWeeks.takeIf { it > 0 }?.let { if (it == 1) stringResource(R.string.cp_streak_week) else stringResource(R.string.cp_streak_weeks, it) },
        stringResource(R.string.cp_lifted_together, fmtW(st.liftedTogether)),
        stringResource(R.string.cp_duels, st.duelsMe, st.duelsThem),
        st.lastAt?.let { stringResource(R.string.cp_last_together, dayFmt().format(Instant.ofEpochMilli(it).atZone(zone))) },
    ).joinToString("\n"), onClick = { workoutsPage.value = "mainpartner" }) {
        CavyView(partnerLook(s, p), Modifier.size(56.dp).align(Alignment.CenterHorizontally), bubble = false)
    }
}

/** Every stat about the main partner, then their records and history (Partner page), and a way to pick another main partner. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MainPartnerPage(s: AppState) {
    val zone = ZoneId.systemDefault()
    val p = s.partners.firstOrNull { it.id == s.settings.mainPartner } ?: return
    val st = partnerStats(s, p.id, System.currentTimeMillis(), zone)
    var page by remember { mutableStateOf(false) }
    if (page) PartnerPage(s, p) { page = false }
    Row(verticalAlignment = Alignment.CenterVertically) {
        CavyView(partnerLook(s, p), Modifier.size(72.dp), bubble = false)
        Text(p.name, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.headlineSmall)
    }
    Part(stringResource(R.string.cp_stats)) {
        for ((label, value) in listOf(
            stringResource(R.string.cp_s_workouts) to "${st.workouts}",
            stringResource(R.string.cp_s_minutes) to "${st.minutes} min",
            stringResource(R.string.cp_s_streak) to "${st.streakWeeks}",
            stringResource(R.string.cp_s_lifted) to fmtW(st.liftedTogether),
            stringResource(R.string.cp_s_duels) to "${st.duelsMe} : ${st.duelsThem}",
            stringResource(R.string.cp_s_team) to "${st.teamGoals}",
            stringResource(R.string.cp_s_improved) to "${st.improvedMe} : ${st.improvedThem}",
            stringResource(R.string.cp_s_last) to (st.lastAt?.let { dayFmt().format(Instant.ofEpochMilli(it).atZone(zone)) } ?: "—"),
        )) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(label, Modifier.weight(1f)); Text(value, fontWeight = FontWeight.SemiBold)
        }
    }
    OutlinedButton({ page = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.cp_their_records)) }
    if (s.partners.size > 1) Part(stringResource(R.string.cp_main_change)) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (x in s.partners) OneChip(x.id == p.id, { App.store.update { it.copy(settings = it.settings.copy(mainPartner = x.id)) } }, { Text(x.name) })
        }
    }
}
