package com.cavylife

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/** The filters of every exercise list. An empty set means any; several values in one set mean any of them. */
data class ExFilter(
    val muscles: Set<String> = emptySet(), val gears: Set<String> = emptySet(), val types: Set<String> = emptySet(), val levels: Set<String> = emptySet(),
    val favs: Boolean = false, val done: Boolean = false,
) {
    fun ok(e: Ex, favIds: Set<String>, doneIds: Set<String>) =
        (muscles.isEmpty() || e.primary.any { it in muscles } || e.secondary.any { it in muscles }) &&
            (gears.isEmpty() || gearsOf(e).any { it in gears }) && (types.isEmpty() || e.category in types) && (levels.isEmpty() || e.level in levels) &&
            (!favs || e.id in favIds) && (!done || e.id in doneIds)

    /** Works the picked muscle as its main one (these come first). */
    fun main(e: Ex) = e.primary.any { it in muscles }
}

val EX_TYPES = listOf("strength", "powerlifting", "olympic weightlifting", "strongman", "plyometrics", "cardio", "stretching")
val EX_LEVELS = listOf("beginner", "intermediate", "expert")

private fun gearsOf(e: Ex) = gearFor(e).flatten().toSet().ifEmpty { setOf("body") }

/** Exercises with a set done in a finished workout. */
fun doneExercises(workouts: List<Workout>) =
    workouts.filter { it.end != null }.flatMap { w -> w.steps.filter { st -> st.sets.any { it.done } }.map { it.exId } }.toSet()

private fun arrayName(ctx: Context, array: Int, i: Int, raw: String) = ctx.resources.getStringArray(array).getOrNull(i) ?: raw

/** Muscle, equipment, type and level menus (only values found in [pool]), favourites, done before, and Clear. [anyMuscle]: what no muscle picked means. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExFilters(f: ExFilter, pool: List<Ex>, count: Int, anyMuscle: String? = null, chips: @Composable () -> Unit = {}, set: (ExFilter) -> Unit) {
    val ctx = LocalContext.current
    val byName = remember { ExDb.all(ctx).associateBy { it.name } }
    val muscles = remember(pool) { pool.flatMap { it.primary + it.secondary }.toSet().let { p -> MUSCLES.filter { it in p } } }
    val gears = remember(pool) { pool.flatMap { gearsOf(it) }.toSet().let { p -> GEAR.filter { it in p } } }
    val types = remember(pool) { pool.map { it.category }.toSet().let { p -> EX_TYPES.filter { it in p } } }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MultiDropdown(stringResource(R.string.lib_muscle), muscles, f.muscles, { set(f.copy(muscles = it)) }, { muscleName(ctx, it) }, Modifier.weight(1f), anyMuscle) { m ->
                MiniBody(setOf(m), Modifier.size(36.dp))
            }
            MultiDropdown(stringResource(R.string.lib_gear), gears, f.gears, { set(f.copy(gears = it)) }, { gearName(ctx, it) }, Modifier.weight(1f)) { g ->
                GEAR_PHOTO[g]?.let { byName[it] }?.let { ExPhoto(it, Modifier.size(36.dp), zoom = false) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MultiDropdown(stringResource(R.string.lib_type), types, f.types, { set(f.copy(types = it)) }, { arrayName(ctx, R.array.lib_types, EX_TYPES.indexOf(it), it) }, Modifier.weight(1f))
            MultiDropdown(stringResource(R.string.lib_level), EX_LEVELS, f.levels, { set(f.copy(levels = it)) }, { arrayName(ctx, R.array.lib_levels, EX_LEVELS.indexOf(it), it) }, Modifier.weight(1f))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            chips()
            ManyChip(f.favs, { set(f.copy(favs = !f.favs)) }, { Text(stringResource(R.string.lib_favs)) })
            ManyChip(f.done, { set(f.copy(done = !f.done)) }, { Text(stringResource(R.string.lib_done)) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (count == 0) stringResource(R.string.no_exercises) else stringResource(R.string.lib_count, count), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            if (f != ExFilter()) TextButton({ set(ExFilter()) }) { Text(stringResource(R.string.lib_clear)) }
        }
    }
}
