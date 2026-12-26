package com.cavylife

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

fun String.toNum(): Double? = replace(',', '.').trim().toDoubleOrNull()

@Composable fun goalName(g: Goal) = stringResource(when (g) {
    Goal.LOSE_WEIGHT -> R.string.goal_lose; Goal.HEALTH -> R.string.goal_health
    Goal.DISCIPLINE -> R.string.goal_discipline; Goal.MUSCLE -> R.string.goal_muscle
})
@Composable fun furName(f: Fur) = stringResource(when (f) {
    Fur.GINGER -> R.string.fur_ginger; Fur.WHITE -> R.string.fur_white
    Fur.BLACK_WHITE -> R.string.fur_black_white; Fur.TRICOLOUR -> R.string.fur_tricolour
    Fur.NELITO -> R.string.fur_nelito; Fur.OSCAR -> R.string.fur_oscar
})
@Composable fun expName(e: Experience) = stringResource(when (e) {
    Experience.NEW -> R.string.exp_new; Experience.SOME -> R.string.exp_some; Experience.EXPERIENCED -> R.string.exp_experienced
})

/** Body numbers with their checks, shared by onboarding and the Me tab. */
fun bodyError(height: String, weight: String, target: String, main: Goal): Int? {
    val h = height.toNum(); val w = weight.toNum(); val t = target.toNum()
    return when {
        h == null || h !in 100.0..250.0 -> R.string.err_height
        w == null || w !in 30.0..300.0 -> R.string.err_weight
        target.isNotBlank() && (t == null || t !in 30.0..300.0) -> R.string.err_target
        main == Goal.LOSE_WEIGHT && target.isBlank() -> R.string.err_target_needed
        else -> null
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun Onboarding() {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var main by rememberSaveable { mutableStateOf(Goal.LOSE_WEIGHT) }
    var extras by rememberSaveable { mutableStateOf("") }
    var height by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf("") }
    var exp by rememberSaveable { mutableStateOf(Experience.NEW) }
    var name by rememberSaveable { mutableStateOf("Bolota") }
    var fur by rememberSaveable { mutableStateOf(Fur.GINGER) }
    var goal by rememberSaveable { mutableIntStateOf(960) }
    var max by rememberSaveable { mutableIntStateOf(1200) }
    var auto by rememberSaveable { mutableStateOf(true) }
    var modsOff by rememberSaveable { mutableStateOf("") } // Module names switched off, comma separated
    var modsOn by rememberSaveable { mutableStateOf("") } // opt-in modules switched on (diabetic mode)
    val time = rememberTimePickerState(20, 0, true)
    val extraSet = extras.split(",").filter { it.isNotBlank() }.map { Goal.valueOf(it) }.toSet()

    fun finish() {
        val now = System.currentTimeMillis()
        App.store.update {
            it.copy(
                profile = Profile(main, extraSet - main, height.toNum()!!.toInt(), target.toNum(), exp, time.hour * 60 + time.minute, name.trim().ifBlank { "Bolota" }, fur),
                healthNoteSeen = true,
                // Experienced users chose their own plan; new ones start gently.
                goalMin = if (exp == Experience.NEW) startingGoal(exp) else minOf(goal, max),
                settings = it.settings.copy(notesSeen = BuildConfig.VERSION_CODE, maxFastMin = max, autoAdjust = auto, modulesOff = modsOff.split(",").filter { m -> m.isNotBlank() }.toSet(), modulesOn = modsOn.split(",").filter { m -> m.isNotBlank() }.toSet()),
                weights = it.weights + Weight(now, weight.toNum()!!),
            )
        }
    }
    // Ask for notifications before leaving setup: once the profile is saved this screen is gone and can't ask any more.
    val notifAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { finish() }
    fun done() = if (Build.VERSION.SDK_INT >= 33 && !Alarms.canNotify(App.instance)) notifAsk.launch(Manifest.permission.POST_NOTIFICATIONS) else finish()

    val bodyErr = bodyError(height, weight, target, main)
    val last = 8
    val skipPlan = exp == Experience.NEW // the plan page is only for people who fasted before
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            CavyView(CavyLook(if (page == last) Mood.DETERMINED else Mood.CALM, false, if (page == 0) 1f else 0f, fur), Modifier.size(150.dp))
            Spacer(Modifier.height(12.dp))
            when (page) {
                0 -> {
                    Title(stringResource(R.string.ob_welcome))
                    Body(stringResource(R.string.ob_language))
                    val cur = currentLanguage()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OneChip(cur == null, { setLanguage(null) }, { Text(stringResource(R.string.lang_phone)) })
                        OneChip(cur == "en", { setLanguage("en") }, { Text("English") })
                        OneChip(cur == "pt", { setLanguage("pt") }, { Text("Português") })
                    }
                    // New phone: bring everything back from Google Drive instead of setting up again.
                    Spacer(Modifier.height(16.dp))
                    DriveSection(setup = true)
                }
                1 -> {
                    Title(stringResource(R.string.ob_main_goal))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (g in Goal.entries) OneChip(main == g, { main = g }, { Text(goalName(g)) })
                    }
                    Spacer(Modifier.height(16.dp))
                    Body(stringResource(R.string.ob_extra_goals))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (g in Goal.entries.filter { it != main }) ManyChip(g in extraSet, {
                            extras = (if (g in extraSet) extraSet - g else extraSet + g).joinToString(",") { it.name }
                        }, { Text(goalName(g)) })
                    }
                }
                2 -> {
                    Title(stringResource(R.string.ob_body))
                    NumField(height, { height = it }, stringResource(R.string.height_cm))
                    NumField(weight, { weight = it }, stringResource(R.string.weight_kg))
                    NumField(target, { target = it }, stringResource(if (main == Goal.LOSE_WEIGHT) R.string.target_kg else R.string.target_kg_optional))
                    if (bodyErr != null && height.isNotBlank() && weight.isNotBlank()) Text(stringResource(bodyErr), color = MaterialTheme.colorScheme.error)
                }
                3 -> {
                    Title(stringResource(R.string.ob_experience))
                    for (e in Experience.entries) OneChip(exp == e, { exp = e }, { Text(expName(e)) }, Modifier.fillMaxWidth())
                    Body(stringResource(R.string.ob_experience_note))
                }
                4 -> {
                    Title(stringResource(R.string.ob_plan))
                    FastingPlanEditor(goal, max, auto, { goal = it.coerceIn(720, max) }, { m -> max = m.coerceIn(720, MAX_FAST); goal = minOf(goal, max) }, { auto = it })
                }
                5 -> {
                    Title(stringResource(R.string.ob_start_time))
                    Body(stringResource(R.string.ob_start_time_note))
                    TimeInput(time)
                }
                6 -> {
                    Title(stringResource(R.string.ob_cavy))
                    OutlinedTextField(name, { name = it.take(20) }, label = { Text(stringResource(R.string.cavy_name)) }, singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (f in Fur.entries - VIP_FURS) OneChip(fur == f, { fur = f }, { Text(furName(f)) })
                    }
                }
                7 -> {
                    Title(stringResource(R.string.ob_modules))
                    Body(stringResource(R.string.modules_note))
                    ModuleSwitches(modsOff.split(",").filter { it.isNotBlank() }.toSet(), modsOn.split(",").filter { it.isNotBlank() }.toSet()) { off, on -> modsOff = off.joinToString(","); modsOn = on.joinToString(",") }
                }
                else -> {
                    Title(stringResource(R.string.health_title))
                    Body(stringResource(R.string.health_text))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (page > 0) TextButton({ page = if (page == 5 && skipPlan) 3 else page - 1 }) { Text(stringResource(R.string.back)) } else Spacer(Modifier)
            val canGo = page != 2 || bodyErr == null
            Button({ if (page == last) done() else page = if (page == 3 && skipPlan) 5 else page + 1 }, enabled = canGo) {
                Text(stringResource(if (page == last) R.string.ob_understand else R.string.next))
            }
        }
    }
}

@Composable fun Title(t: String) = Text(t, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 12.dp))
@Composable fun Body(t: String) = Text(t, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp))

@Composable
fun NumField(v: String, set: (String) -> Unit, label: String) = OutlinedTextField(
    v, { set(it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)) }, label = { Text(label) }, singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
)
