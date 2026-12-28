package com.cavylife

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.unit.dp

/**
 * Parts of the app that can be switched off; fasting is the core and always on. Data is kept while a module is off;
 * its tabs, cards and notifications are hidden. [paid] marks what a future paid tier could hold: everything is free now.
 * Names and descriptions are the string-arrays module_names / module_notes, in this order.
 */
enum class Module(val emoji: String, val paid: Boolean = false, val optIn: Boolean = false) {
    WATER("💧"), BODY("⚖️"), SLEEP("😴"), EXERCISE("🏋️"), MEALS("🥗"), WARDROBE("🥕"), COACH("🧭"), MEDICINE("💊"), COUPLES("💞"),
    DIABETES("🩸", optIn = true), // off until chosen: it changes fasting limits
    FOOD("🍽️"), // food tab: what you eat, daily targets
    HEART("❤️", optIn = true), // heart rate and stress map from Health Connect
    READING("📖", optIn = true), // pages read per book, a daily goal
    SHOPPING("🛒"), // shopping list by shop
    HABITS("✅"), // the Habits tab: own habits, things to quit, calm moments, focus
    TASKS("☑️"), // lists to tick off, with a widget
    NOTES("🗒️"), // a board of cards: text, lists, photos
}

fun AppState.has(m: Module) = if (m == Module.DIABETES) false else if (m.optIn) m.name in settings.modulesOn else m.name !in settings.modulesOff

/** Which module each arrangeable card belongs to (cards not listed are fasting cards, always available). */
val CARD_MODULE = mapOf(
    "water" to Module.WATER, "weight" to Module.BODY, "shape" to Module.BODY, "photos" to Module.BODY, "sleep" to Module.SLEEP,
    "glucose" to Module.DIABETES, "steps" to Module.EXERCISE, "stairs" to Module.EXERCISE, "mealtips" to Module.MEALS, "coach" to Module.COACH, "meds" to Module.MEDICINE, "partners" to Module.COUPLES, "mainpartner" to Module.COUPLES, "food" to Module.FOOD, "cravings" to Module.FOOD, "reading" to Module.READING, "shopping" to Module.SHOPPING, "habits" to Module.HABITS, "tasks" to Module.TASKS, "exercise" to Module.EXERCISE, "wardrobe" to Module.WARDROBE, "heart" to Module.HEART, "ready" to Module.SLEEP,
)

/** The main tabs shown: the Habits one holds the exercise screens too, so either module keeps it. */
fun visibleTabs(s: AppState) = Tab.entries.filter { (it != Tab.HABITS || s.has(Module.HABITS) || s.has(Module.EXERCISE)) && (it != Tab.FOOD || s.has(Module.FOOD)) }

/** A switch per module with its one-line note: setup and Me > Modules. */
@Composable
fun ModuleSwitches(off: Set<String>, on: Set<String>, onChange: (Set<String>, Set<String>) -> Unit) {
    val names = stringArrayResource(R.array.module_names)
    val notes = stringArrayResource(R.array.module_notes)
    for (m in Module.entries - Module.DIABETES) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(m.emoji, style = MaterialTheme.typography.titleLarge)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(names[m.ordinal], style = MaterialTheme.typography.titleSmall)
            Text(notes[m.ordinal], style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (m.optIn) Switch(m.name in on, { v -> onChange(off, if (v) on + m.name else on - m.name) })
        else Switch(m.name !in off, { v -> onChange(if (v) off - m.name else off + m.name, on) })
    }
}
