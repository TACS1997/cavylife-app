package com.cavylife

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/**
 * Two phones: the host ([asHost]) picks who leads and shows a QR; the other phone scans it. Connected, the host goes on to
 * pick the workout ([onDone] with the partner's id); the joining phone waits here until the workout arrives.
 */
@Composable
fun TwoPhonesDialog(s: AppState, asHost: Boolean, onDone: (Long?) -> Unit) {
    val ctx = LocalContext.current
    val status by Link.status.collectAsState()
    val peer by Link.peerName.collectAsState()
    val busy by Link.busy.collectAsState()
    val problem by Link.problem.collectAsState()
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(status) { slow = false; if (status == Link.Status.WAITING) { kotlinx.coroutines.delay(25_000); slow = true } }
    var name by remember { mutableStateOf(s.settings.myName) }
    var lead by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(status != Link.Status.OFF && Link.host == asHost) }
    var error by remember { mutableStateOf<Int?>(null) }
    fun go() {
        App.store.update { it.copy(settings = it.settings.copy(myName = name.trim())) }
        if (asHost) { Link.startHost(ctx, lead); started = true; return }
        GmsBarcodeScanning.getClient(ctx, GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()).startScan()
            .addOnSuccessListener { b -> if (Link.join(ctx, b.rawValue ?: "")) started = true else error = R.string.tp_bad_qr }
            .addOnFailureListener { error = R.string.tp_scan_failed }
    }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.all { it }) go() else error = R.string.tp_perm }
    LaunchedEffect(status) { if (asHost && started && status == Link.Status.CONNECTED) onDone(Link.partnerId) }
    val arrived = !asHost && Link.linked(s.activeWorkout)
    LaunchedEffect(arrived) { if (arrived) onDone(null) }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text(stringResource(R.string.tp_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    !started -> {
                        Text(stringResource(R.string.tp_note))
                        OutlinedTextField(name, { name = it.take(20) }, label = { Text(stringResource(R.string.tp_your_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        if (asHost) Segmented(listOf(stringResource(R.string.tp_both), stringResource(R.string.tp_i_lead)), if (lead) 1 else 0) { lead = it == 1 }
                        Button({ error = null; perms.launch(Link.permissions()) }, Modifier.fillMaxWidth(), enabled = name.isNotBlank()) {
                            Text(stringResource(if (asHost) R.string.tp_show_qr else R.string.tp_scan))
                        }
                    }
                    asHost && status == Link.Status.WAITING -> {
                        Image(remember { Link.qrBitmap().asImageBitmap() }, null, Modifier.size(240.dp).align(Alignment.CenterHorizontally))
                        Text(stringResource(R.string.tp_scan_hint), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                    status == Link.Status.CONNECTED -> {
                        Text(stringResource(R.string.tp_connected, peer), style = MaterialTheme.typography.titleMedium)
                        if (!asHost) Text(stringResource(if (busy) R.string.tp_busy else R.string.tp_wait_start, peer))
                    }
                    else -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("  " + stringResource(R.string.tp_searching))
                    }
                }
                if (status == Link.Status.WAITING || status == Link.Status.LOST) (Link.off(ctx)?.let { stringResource(it) } ?: problem?.let { stringResource(R.string.tp_failed, it) }
                    ?: if (slow && !asHost) stringResource(R.string.tp_slow) else null)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton({ onDone(null) }) { Text(stringResource(R.string.close)) } },
        dismissButton = if (started) { { TextButton({ Link.stop(); started = false }) { Text(stringResource(R.string.tp_stop)) } } } else null,
    )
}

/** Running shared workout: who it is with, out of reach, or who leads. */
@Composable
fun LinkBanner(w: Workout) {
    val status by Link.status.collectAsState()
    val peer by Link.peerName.collectAsState()
    val lead by Link.hostLeads.collectAsState()
    if (!Link.linked(w)) return
    val lost = status != Link.Status.CONNECTED
    Text("📱 " + when {
        lost -> stringResource(R.string.tp_lost, peer)
        lead && !Link.host -> stringResource(R.string.tp_led, peer)
        else -> stringResource(R.string.tp_connected, peer)
    }, style = MaterialTheme.typography.labelLarge, color = if (lost) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
}
