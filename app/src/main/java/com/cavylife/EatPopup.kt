package com.cavylife

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.ZoneId

/** "Eat" from the widget: logs a meal (asking first to end a running fast), with Undo for a few seconds. */
class EatPopup : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val before = App.store.state.value
        val fast = before.activeFast
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        fun eat() {
            App.store.update { s ->
                val ended = if (s.activeFast != null) (endFast(s, now, now, null, null, null, "") as? EditResult.Ok)?.state ?: s else s
                logMeal(ended, now, 1)
            }
        }
        if (fast == null && savedInstanceState == null) eat()
        setContent {
            CavyTheme(before.settings.dark, before.settings.palette, before.serious(), before.settings.calm) {
                var asking by remember { mutableStateOf(fast != null) }
                if (!asking) LaunchedEffect(Unit) { delay(4_000); finish() }
                Box(Modifier.fillMaxSize().clickable(MutableInteractionSource(), null) { finish() }, contentAlignment = Alignment.BottomCenter) {
                    Card(Modifier.navigationBarsPadding().padding(24.dp), elevation = CardDefaults.cardElevation(8.dp)) {
                        if (asking) Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CavyView(cavyLook(before, now, zone), Modifier.size(56.dp))
                                Text(getString(R.string.eat_end_fast_text, fmtHm((now - fast!!.start) / 60_000)), fontWeight = FontWeight.SemiBold)
                            }
                            Row(Modifier.padding(top = 8.dp)) {
                                TextButton({ finish() }) { Text(getString(R.string.cancel)) }
                                Button({ eat(); asking = false }) { Text(getString(R.string.end_and_eat)) }
                            }
                        } else Row(Modifier.padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            CavyView(cavyLook(App.store.state.value, System.currentTimeMillis(), zone), Modifier.size(48.dp))
                            Text(getString(R.string.meal_logged, fmtClock(now, zone)), Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold)
                            TextButton({ App.store.replace(App.store.state.value.copy(fasts = before.fasts, meals = before.meals)); finish() }) { Text(getString(R.string.undo)) }
                        }
                    }
                }
            }
        }
    }
}
