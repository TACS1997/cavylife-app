package com.cavylife

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// ---- The app closed by itself twice in a row: a plain screen instead of the one that breaks, so nobody has to reinstall (and lose data) ----

private const val LOOP_MS = 10 * 60_000L

/** Two crashes in the last ten minutes, not counting those before [seen] (already answered on the rescue screen). */
fun crashLoop(crashes: List<Long>, seen: Long, now: Long) = crashes.count { it > seen && it > now - LOOP_MS } >= 2

object Rescue {
    val open = mutableStateOf(false)
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("rescue", Context.MODE_PRIVATE)

    /** What Android wrote down about the last times the app died: also freezes and native crashes, which [Crashes] cannot catch. */
    private fun exits(ctx: Context) = runCatching { ctx.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 10) }.getOrDefault(emptyList())
        .filter { it.reason in listOf(ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR) }

    fun check(ctx: Context) { open.value = crashLoop(exits(ctx).map { it.timestamp }, prefs(ctx).getLong("seen", 0), System.currentTimeMillis()) }
    fun done(ctx: Context) { prefs(ctx).edit().putLong("seen", System.currentTimeMillis()).apply(); open.value = false }

    fun report(ctx: Context) = "CavyLife does not open\n\n" + exits(ctx).joinToString("\n") { "${java.time.Instant.ofEpochMilli(it.timestamp)} reason ${it.reason}: ${it.description}" }
}

@Composable
fun RescueScreen(s: AppState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var sent by remember { mutableIntStateOf(0) } // 1 sending, 2 sent, 3 failed
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.rescue_title), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.rescue_text))
        Button({
            // No key for direct reports in this build: the person chooses where to send the text.
            if (!Feedback.ready) runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, Rescue.report(ctx) + "\n\n" + Crashes.recent().orEmpty()), null)) }
            else { sent = 1; scope.launch { sent = if (Feedback.send(true, Rescue.report(ctx))) 2 else 3 } }
        }, Modifier.fillMaxWidth(), enabled = sent == 0 || sent == 3) { Text(stringResource(R.string.rescue_send)) }
        if (sent == 2) Text(stringResource(R.string.fb_sent))
        if (sent == 3) Text(stringResource(R.string.fb_failed), color = MaterialTheme.colorScheme.error)
        if (s.activeWorkout != null) OutlinedButton({ val at = System.currentTimeMillis(); App.store.update { finishWorkout(it, at) }; Rescue.done(ctx) }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.rescue_workout)) }
        OutlinedButton({ Rescue.done(ctx) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.rescue_open)) }
    }
}
