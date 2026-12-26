package com.cavylife

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Watch apps that pass phone notifications on and write heart rate to Health Connect (also listed in the manifest <queries>). */
val WATCH_APPS = listOf(
    "com.mc.miband1" to "Notify for Mi Band", "com.xiaomi.wearable" to "Mi Fitness", "com.xiaomi.hm.health" to "Zepp Life",
    "com.huami.watch.hmwatchmanager" to "Zepp", "nodomain.freeyourgadget.gadgetbridge" to "Gadgetbridge", "com.huawei.health" to "Huawei Health",
    "com.samsung.android.app.watchmanager" to "Galaxy Wearable", "com.google.android.apps.wear.companion" to "Pixel Watch",
    "com.google.android.wearable.app" to "Wear OS", "com.garmin.android.apps.connectmobile" to "Garmin Connect", "com.fitbit.FitbitMobile" to "Fitbit",
)

/** An installed watch app: can it read notifications, and is it free of battery limits (else the phone closes it at night)? */
data class WatchApp(val pkg: String, val name: String, val listener: Boolean, val unrestricted: Boolean) {
    val ok get() = listener && unrestricted
}

fun watchApps(ctx: Context): List<WatchApp> {
    val listeners = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners").orEmpty()
    val pm = ctx.getSystemService(PowerManager::class.java)
    return WATCH_APPS.filter { (p, _) -> runCatching { ctx.packageManager.getPackageInfo(p, 0) }.isSuccess }
        .map { (p, n) -> WatchApp(p, n, "$p/" in listeners, pm.isIgnoringBatteryOptimizations(p)) }
}

/** A Health Connect writer's name for people: the watch app's, else the package. */
fun appName(pkg: String) = WATCH_APPS.firstOrNull { it.first == pkg }?.second ?: pkg

/** The watch app's settings (battery is in there; on Xiaomi also turn on Autostart). */
fun openAppSettings(ctx: Context, pkg: String) =
    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

/** Rechecked every time the app comes back (the fix is done in Settings, outside CavyLife). */
@Composable
fun rememberWatchApps(): List<WatchApp> {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf(emptyList<WatchApp>()) }
    LifecycleResumeEffect(Unit) { apps = runCatching { watchApps(ctx) }.getOrDefault(emptyList()); onPauseOrDispose { } }
    return apps
}

/** What is wrong with one watch app and the button to fix it. */
@Composable
fun WatchAppFix(a: WatchApp) {
    val ctx = LocalContext.current
    Text(a.name, fontWeight = FontWeight.SemiBold)
    if (!a.listener) {
        Text(stringResource(R.string.wd_listener, a.name), style = MaterialTheme.typography.bodySmall)
        TextButton({ ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Text(stringResource(R.string.open_settings)) }
    }
    if (!a.unrestricted) {
        Text(stringResource(R.string.wd_battery, a.name), style = MaterialTheme.typography.bodySmall)
        TextButton({ openAppSettings(ctx, a.pkg) }) { Text(stringResource(R.string.open_settings)) }
    }
    if (a.ok) Text(stringResource(R.string.wd_ok), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
}

/** Home: only when watch alerts are on and a watch app can be stopped by the phone. */
@Composable
fun WatchAlert(s: AppState) {
    val n = s.settings.notif
    if (!(n.watchFast || n.watchRemind || n.watchRest || n.watchMilestones || s.has(Module.HEART))) return
    val bad = rememberWatchApps().filter { !it.ok }
    if (bad.isEmpty()) return
    Card(Modifier.fillMaxWidth().padding(top = 12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CardHeader(Icons.Rounded.Watch, stringResource(R.string.wd_title))
            Text(stringResource(R.string.wd_why), style = MaterialTheme.typography.bodySmall)
            for (a in bad) WatchAppFix(a)
        }
    }
}
