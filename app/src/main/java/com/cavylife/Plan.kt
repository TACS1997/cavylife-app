package com.cavylife

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** Common plans: fasting hours : eating hours. */
val PLANS = listOf("14:10" to 840, "16:8" to 960, "18:6" to 1080, "20:4" to 1200, "OMAD" to 1380, "24h" to 1440, "36h" to 2160, "48h" to 2880)

fun planName(goalMin: Int): String = PLANS.firstOrNull { it.second == goalMin }?.first ?: fmtGoal(goalMin)

/** Goal presets + custom slider, max fast and auto-adjust; used in setup and in Me → Fasting plan. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FastingPlanEditor(goalMin: Int, maxMin: Int, auto: Boolean, onGoal: (Int) -> Unit, onMax: (Int) -> Unit, onAuto: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Part(stringResource(R.string.plan_presets)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((name, min) in PLANS) OneChip(goalMin == min, {
                    if (min > maxMin) onMax(min) // a longer plan raises the max with it (never past 48h)
                    onGoal(min)
                }, { Text(name) })
            }
        }
        Part(stringResource(R.string.plan_custom, fmtGoal(goalMin))) {
            // 30-minute steps from 12h to the max.
            val steps = (maxMin - 720) / 30
            if (steps > 0) Slider(goalMin.toFloat(), { onGoal((it / 30).toInt() * 30) }, valueRange = 720f..maxMin.toFloat(), steps = steps - 1)
        }
        Part(stringResource(R.string.max_fast, fmtGoal(maxMin))) {
            Slider(maxMin / 60f, { onMax(it.toInt() * 60) }, valueRange = 12f..48f, steps = 35)
            Text(stringResource(R.string.max_fast_note), style = MaterialTheme.typography.bodySmall)
        }
        Part {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.plan_auto))
                    Text(stringResource(R.string.plan_auto_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(auto, onAuto)
            }
        }
    }
}
