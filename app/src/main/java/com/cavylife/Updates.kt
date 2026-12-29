package com.cavylife

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** "v0.10" vs "0.9": dot-separated numbers, missing parts = 0; anything unparseable is never newer. */
fun isNewer(remoteTag: String, local: String): Boolean {
    fun parts(v: String): List<Int>? = v.removePrefix("v").split('.').map { it.toIntOrNull() ?: return null }
    val r = parts(remoteTag) ?: return false
    val l = parts(local) ?: return false
    for (i in 0 until maxOf(r.size, l.size)) {
        val a = r.getOrElse(i) { 0 }; val b = l.getOrElse(i) { 0 }
        if (a != b) return a > b
    }
    return false
}

data class Release(val tag: String, val apkUrl: String, val notes: String)

object Updater {
    private const val LATEST = "https://api.github.com/repos/TACS1997/cavylife-app/releases/latest"
    private const val COUNT = "https://github.com/TACS1997/cavylife-app/releases/download/count"
    val available = MutableStateFlow<Release?>(null)
    val busy = MutableStateFlow(false)

    /** Nothing about the user is sent: a plain GET of the public release list. */
    suspend fun checkLatest(): Release? = withContext(Dispatchers.IO) {
        try {
            val c = URL(LATEST).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 10_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            if (c.responseCode != 200) return@withContext null
            val o = JSONObject(c.inputStream.bufferedReader().readText())
            val assets = o.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(".apk") }
                ?: return@withContext null
            Release(o.getString("tag_name"), apk.getString("browser_download_url"), o.optString("body", ""))
        } catch (e: Exception) { null }
    }

    /**
     * How many people use the app: once a month every phone downloads that month's one-line file, and GitHub counts the downloads
     * (read with tools/users.sh). No id, nothing about the person. Off in Me > About.
     * shortcut: the files exist up to 2030-12 (tools/users.sh make adds more), a missing one is simply not counted.
     */
    suspend fun count(month: String = java.time.YearMonth.now().toString()) {
        val st = App.store.state.value.settings
        if (BuildConfig.DEBUG || !st.countMe || st.counted == month) return
        val ok = withContext(Dispatchers.IO) { runCatching {
            val c = URL("$COUNT/$month.txt").openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 10_000
            (c.responseCode == 200).also { c.inputStream.use { it.readBytes() } }
        }.getOrDefault(false) }
        if (ok) App.store.update { it.copy(settings = it.settings.copy(counted = month)) }
    }

    /** Returns true if a newer version exists. */
    suspend fun check(): Boolean {
        val r = checkLatest()
        App.store.update { it.copy(settings = it.settings.copy(lastUpdateCheck = System.currentTimeMillis())) }
        val newer = r != null && isNewer(r.tag, BuildConfig.VERSION_NAME)
        available.value = if (newer) r else null
        return newer
    }

    suspend fun install(ctx: Context, r: Release) {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        busy.value = true
        val file = try {
            withContext(Dispatchers.IO) {
                try {
                    val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
                    val f = File(dir, "CavyLife.apk")
                    URL(r.apkUrl).openStream().use { i -> f.outputStream().use { i.copyTo(it) } }
                    f
                } catch (e: Exception) { null }
            }
        } finally { busy.value = false }
        if (file == null) return
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Checks at most once a day when the app opens; shows a banner when there's a new version. */
@Composable
fun UpdateBanner() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val r by Updater.available.collectAsStateWithLifecycle()
    val busy by Updater.busy.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        if (System.currentTimeMillis() - App.store.state.value.settings.lastUpdateCheck > 24 * 3_600_000L) Updater.check()
        Updater.count()
    }
    val rel = r ?: return
    Surface(color = MaterialTheme.colorScheme.primaryContainer) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.update_available, rel.tag.removePrefix("v")), Modifier.weight(1f))
            Button({ scope.launch { Updater.install(ctx, rel) } }, enabled = !busy) {
                Text(stringResource(if (busy) R.string.downloading else R.string.update))
            }
        }
    }
}
