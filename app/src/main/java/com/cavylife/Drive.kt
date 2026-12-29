package com.cavylife

import android.app.PendingIntent
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Google Drive auto-sync: the user's own Drive, hidden app folder (appDataFolder, scope drive.appdata), nothing else
 * of theirs is visible to the app. One data file (cavylife-data.zip) is saved about a minute after each change;
 * each progress photo is uploaded once as photo-<name>. Sync state lives in SharedPreferences, not in the app data,
 * so saving it never triggers another sync.
 */
object DriveSync {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    private const val DATA = "cavylife-data.zip"
    private const val API = "https://www.googleapis.com/drive/v3/files"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("drive", Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = prefs(ctx).getBoolean("on", false)
    fun lastSync(ctx: Context) = prefs(ctx).getLong("last", 0L)
    fun needsSignIn(ctx: Context) = prefs(ctx).getBoolean("signin", false)
    fun setEnabled(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("on", on).putBoolean("signin", false).apply()

    // ---- Tasks and notes on the PC: see Pc.kt ----
    fun pc(ctx: Context) = enabled(ctx) && prefs(ctx).getBoolean("pc", false)
    fun pin(ctx: Context): String? = prefs(ctx).getString("pin", null)
    fun setPin(ctx: Context, hash: String?) { prefs(ctx).edit().putString("pin", hash).apply(); schedule(ctx, 1) }
    fun setPc(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("pc", on).apply(); schedulePc(ctx); schedule(ctx, 1) }

    /** Looks for changes made on the PC every 15 minutes, also with the app closed; and at once ([now]) when it opens. */
    fun schedulePc(ctx: Context, now: Boolean = false) {
        val wm = WorkManager.getInstance(ctx); val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        if (!pc(ctx)) { wm.cancelUniqueWork("pc"); return }
        wm.enqueueUniquePeriodicWork("pc", androidx.work.ExistingPeriodicWorkPolicy.KEEP, androidx.work.PeriodicWorkRequestBuilder<PcWorker>(15, TimeUnit.MINUTES).setConstraints(net).build())
        if (now) wm.enqueueUniqueWork("pc-now", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<PcWorker>().setConstraints(net).build())
    }

    /** Takes in what was changed on the PC. True when there was something. */
    private fun pull(tk: String, files: Map<String, String>): Boolean {
        val o = files[PC_EDITS]?.let { JSONObject(download(tk, it).decodeToString()) } ?: return false
        val before = App.store.state.value.pcSeen
        if ((0 until (o.optJSONArray("edits")?.length() ?: 0)).none { o.getJSONArray("edits").getJSONObject(it).getLong("n") > before }) return false
        App.store.update { applyEdits(it, o, System.currentTimeMillis(), java.time.ZoneId.systemDefault()) }
        App.store.flush() // on the disk before the page is told that it arrived
        return true
    }

    private fun put(tk: String, files: Map<String, String>, name: String, bytes: ByteArray) = files[name]?.let { update(tk, it, bytes) } ?: create(tk, name, bytes)
    private fun writePc(ctx: Context, tk: String, files: Map<String, String>) = put(tk, files, PC_FILE,
        pcFile(App.store.state.value, pin(ctx), ctx.localized().resources.configuration.locales[0].language, System.currentTimeMillis()).toString().toByteArray())

    suspend fun pullPc(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        if (App.store.state.value.profile == null) return@withContext true
        val tk = token(ctx) ?: return@withContext false
        synchronized(this@DriveSync) { val files = list(tk); if (pull(tk, files)) writePc(ctx, tk, files) }
        true
    }

    fun request(): AuthorizationRequest = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()

    /** Asks Google for access. Either a token now, or a [PendingIntent] the screen must show (first time / access removed). */
    suspend fun authorize(ctx: Context): AuthorizationResult = suspendCancellableCoroutine { c ->
        Identity.getAuthorizationClient(ctx).authorize(request())
            .addOnSuccessListener { c.resume(it) }.addOnFailureListener { c.resumeWithException(it) }
    }

    private suspend fun token(ctx: Context): String? {
        val r = authorize(ctx)
        if (r.hasResolution()) { prefs(ctx).edit().putBoolean("signin", true).apply(); return null }
        return r.accessToken
    }

    /** Save soon (debounced: a burst of changes gives one upload), only with a network. */
    fun schedule(ctx: Context, delaySec: Long = 60) {
        if (!enabled(ctx)) return
        WorkManager.getInstance(ctx).enqueueUniqueWork("drive-sync", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<DriveWorker>().setInitialDelay(delaySec, TimeUnit.SECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    // ---- Drive REST (v3) ----

    private fun open(url: String, tk: String, method: String = "GET"): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = method; connectTimeout = 20_000; readTimeout = 60_000
        setRequestProperty("Authorization", "Bearer $tk")
    }

    private fun check(c: HttpURLConnection): HttpURLConnection {
        if (c.responseCode !in 200..299) throw java.io.IOException("Drive ${c.responseCode}: ${c.errorStream?.readBytes()?.decodeToString()?.take(200)}")
        return c
    }

    /** name -> id of every file in the app folder. */
    private fun list(tk: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        var page: String? = null
        do {
            val url = "$API?spaces=appDataFolder&pageSize=1000&fields=nextPageToken,files(id,name)" + (page?.let { "&pageToken=" + URLEncoder.encode(it, "UTF-8") } ?: "")
            val o = JSONObject(check(open(url, tk)).inputStream.readBytes().decodeToString())
            val files = o.optJSONArray("files")
            if (files != null) for (i in 0 until files.length()) files.getJSONObject(i).let { out[it.getString("name")] = it.getString("id") }
            page = o.optString("nextPageToken").ifEmpty { null }
        } while (page != null)
        return out
    }

    private fun create(tk: String, name: String, bytes: ByteArray) {
        val b = "cavylife${System.nanoTime()}"
        val meta = JSONObject().put("name", name).put("parents", org.json.JSONArray().put("appDataFolder")).toString()
        val c = open("$UPLOAD?uploadType=multipart", tk, "POST")
        c.doOutput = true
        c.setRequestProperty("Content-Type", "multipart/related; boundary=$b")
        c.outputStream.use { o ->
            o.write("--$b\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$b\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray())
            o.write(bytes)
            o.write("\r\n--$b--\r\n".toByteArray())
        }
        check(c).inputStream.close()
    }

    private fun update(tk: String, id: String, bytes: ByteArray) {
        val c = open("$UPLOAD/$id?uploadType=media", tk, "POST")
        c.setRequestProperty("X-HTTP-Method-Override", "PATCH") // HttpURLConnection has no PATCH
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/octet-stream")
        c.outputStream.use { it.write(bytes) }
        check(c).inputStream.close()
    }

    private fun download(tk: String, id: String): ByteArray = check(open("$API/$id?alt=media", tk)).inputStream.use { it.readBytes() }
    private fun delete(tk: String, id: String) { open("$API/$id", tk, "DELETE").responseCode }

    private fun photoDir(ctx: Context) = File(ctx.filesDir, "photos").apply { mkdirs() }

    /** Upload now: the data file, new photos, and remove photos deleted on the phone. False when sign-in is needed. */
    suspend fun upload(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        // Never save an empty app (a file that failed to load, or Reset everything) over the copy on Drive.
        if (App.store.state.value.profile == null) return@withContext true
        val tk = token(ctx) ?: return@withContext false
        val files = list(tk)
        if (pc(ctx)) synchronized(this@DriveSync) { pull(tk, files); writePc(ctx, tk, files) } else files[PC_FILE]?.let { delete(tk, it) }
        val bytes = ByteArrayOutputStream().also { writeBackup(App.store.state.value, it) }.toByteArray()
        put(tk, files, DATA, bytes)
        val local = photoDir(ctx).listFiles().orEmpty().filter { it.isFile }.associateBy { "photo-" + it.name } +
            App.store.state.value.notes.items.flatMap { it.photos }.map { File(noteDir(ctx), it) }.filter { it.isFile }.associateBy { "note-" + it.name }
        for ((name, f) in local) if (name !in files) create(tk, name, f.readBytes())
        for ((name, id) in files) if ((name.startsWith("photo-") || name.startsWith("note-")) && name !in local) delete(tk, id)
        prefs(ctx).edit().putLong("last", System.currentTimeMillis()).putBoolean("signin", false).apply()
        true
    }

    /** What is saved on Drive (null when nothing is there yet); photos are copied back to the phone. */
    suspend fun restore(ctx: Context): AppState? = withContext(Dispatchers.IO) {
        val tk = token(ctx) ?: return@withContext null
        val files = list(tk)
        val id = files[DATA] ?: return@withContext null
        val s = readBackup(download(tk, id).inputStream())
        val dir = photoDir(ctx)
        for ((name, fid) in files) if (name.startsWith("photo-")) {
            val f = File(dir, name.removePrefix("photo-"))
            if (!f.exists()) f.writeBytes(download(tk, fid))
        } else if (name.startsWith("note-")) {
            val f = File(noteDir(ctx), name.removePrefix("note-"))
            if (!f.exists()) f.writeBytes(download(tk, fid))
        }
        s
    }
}

class DriveWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result = try {
        if (!DriveSync.enabled(applicationContext)) Result.success()
        else if (DriveSync.upload(applicationContext)) Result.success() else Result.failure() // needs sign-in: shown in Me > Backup
    } catch (e: Exception) { Result.retry() }
}

class PcWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result = try {
        if (!DriveSync.pc(applicationContext) || DriveSync.pullPc(applicationContext)) Result.success() else Result.failure()
    } catch (e: Exception) { Result.retry() }
}

/** Me > Backup and the setup screen: Drive on/off, Sync now, Restore. [setup]: only the Restore button (new phone). */
@androidx.compose.runtime.Composable
fun DriveSection(setup: Boolean = false) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var on by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(DriveSync.enabled(ctx)) }
    var busy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var msg by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var confirmRestore by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var pending by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<(suspend () -> Unit)?>(null) }
    // Runs [then] (an action that needs Drive access) and reports errors.
    suspend fun go(then: suspend () -> Unit) = try { then() } catch (e: Exception) { msg = ctx.getString(R.string.drive_error, e.message ?: "") } finally { busy = false }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val then = pending; pending = null
        if (res.resultCode == android.app.Activity.RESULT_OK && then != null) scope.launch { go(then) } else { busy = false; msg = ctx.getString(R.string.drive_cancelled) }
    }
    fun withAccess(then: suspend () -> Unit) {
        busy = true; msg = null
        scope.launch {
            try {
                val r = DriveSync.authorize(ctx)
                if (r.hasResolution()) { pending = then; launcher.launch(androidx.activity.result.IntentSenderRequest.Builder(r.pendingIntent!!.intentSender).build()) }
                else go(then)
            } catch (e: Exception) { busy = false; msg = ctx.getString(R.string.drive_error, e.message ?: "") }
        }
    }

    val restore: suspend () -> Unit = {
        val s = DriveSync.restore(ctx)
        if (s == null) msg = ctx.getString(R.string.drive_nothing)
        else { App.store.replace(s); DriveSync.setEnabled(ctx, true); on = true; msg = ctx.getString(R.string.drive_restored) }
    }
    if (confirmRestore) AlertDialog({ confirmRestore = false },
        title = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.drive_restore_q)) },
        text = { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.drive_restore_text)) },
        confirmButton = { TextButton({ confirmRestore = false; withAccess(restore) }) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.drive_restore)) } },
        dismissButton = { TextButton({ confirmRestore = false }) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.cancel)) } })

    androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        if (setup) {
            OutlinedButton({ withAccess(restore) }, enabled = !busy) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.drive_restore_setup)) }
        } else {
            androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.drive_title), style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.drive_auto), androidx.compose.ui.Modifier.weight(1f))
                androidx.compose.material3.Switch(on, { v ->
                    if (v) withAccess { DriveSync.setEnabled(ctx, true); on = true; DriveSync.upload(ctx); msg = ctx.getString(R.string.drive_saved) }
                    else { DriveSync.setEnabled(ctx, false); on = false }
                }, enabled = !busy)
            }
            androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.drive_note), style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            if (on) androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ withAccess { DriveSync.upload(ctx); msg = ctx.getString(R.string.drive_saved) } }, enabled = !busy) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.drive_sync_now)) }
                OutlinedButton({ confirmRestore = true }, enabled = !busy) { androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.drive_restore)) }
            }
            if (on && DriveSync.needsSignIn(ctx)) androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(R.string.drive_signin), color = androidx.compose.material3.MaterialTheme.colorScheme.error)
            if (on) androidx.compose.material3.Text(DriveSync.lastSync(ctx).let { if (it == 0L) androidx.compose.ui.res.stringResource(R.string.backup_never)
                else androidx.compose.ui.res.stringResource(R.string.drive_last, java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()))) },
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
        }
        if (PC_HERE && !setup && on) PcSection()
        if (busy) androidx.compose.material3.LinearProgressIndicator(androidx.compose.ui.Modifier.fillMaxWidth())
        msg?.let { androidx.compose.material3.Text(it, style = androidx.compose.material3.MaterialTheme.typography.bodySmall) }
    }
}
