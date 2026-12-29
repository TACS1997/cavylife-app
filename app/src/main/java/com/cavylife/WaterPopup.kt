package com.cavylife

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.delay
import java.time.ZoneId

/** "+ water" from a widget or notification: adds a glass and shows a popup with Undo for a few seconds. */
class WaterPopup : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val now = System.currentTimeMillis()
        if (savedInstanceState == null) App.store.update { addDrink(it, it.settings.glassMl, now) }
        NotificationManagerCompat.from(this).cancel(100 + EventKind.WATER.ordinal) // the "drink water" reminder is answered
        val s = App.store.state.value
        val drink = s.drinks.maxByOrNull { it.id } ?: return finish()
        val text = getString(R.string.water_added, drink.ml, fmtLitres(waterTodayMl(s.drinks, now, ZoneId.systemDefault()), 2), fmtLitres(waterTargetMl(s))) +
            if (lateForWater(s, now, ZoneId.systemDefault())) "\n" + "🌙 ".calmIf(s) + cavyLine(s, R.string.water_late, R.string.water_late_plain, s.profile?.cavyName?.ifBlank { null } ?: "Bolota") else ""
        setContent {
            CavyTheme(s.settings.dark, s.settings.palette, s.serious(), s.settings.calm) {
                LaunchedEffect(Unit) { delay(4_000); finish() }
                Box(Modifier.fillMaxSize().clickable(MutableInteractionSource(), null) { finish() }, contentAlignment = Alignment.BottomCenter) {
                    Card(Modifier.navigationBarsPadding().padding(24.dp), elevation = CardDefaults.cardElevation(8.dp)) {
                        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(text, Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold)
                            TextButton({ App.store.update { deleteDrink(it, drink.id) }; finish() }) { Text(getString(R.string.undo)) }
                        }
                    }
                }
            }
        }
    }
}
