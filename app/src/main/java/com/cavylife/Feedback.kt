package com.cavylife

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Me > About > Give feedback / report a bug: sent as an issue on the private code repo, so nobody needs a GitHub account.
 * The token (keystore.properties feedbackToken -> BuildConfig) can only read/write issues of that one repo.
 */
/** Crashes on this phone, kept in a small file until a bug report sends them (stack traces only, no personal data). */
object Crashes {
    private fun file() = java.io.File(App.instance.filesDir, "crashes.txt")

    fun install() {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            save(e)
            before?.uncaughtException(t, e)
        }
    }

    fun save(e: Throwable) {
        runCatching {
            val entry = "=== ${java.time.Instant.now()} · ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" + e.stackTraceToString().take(4000) + "\n"
            file().writeText(((if (file().exists()) file().readText() else "") + entry).takeLast(12_000)) // the last few only
        }
    }

    /** Work outside the screens (widgets, notifications): a failure there is written down but never closes the app or stops it from opening. */
    fun guard(f: () -> Unit) { runCatching(f).onFailure(::save) }

    fun recent(): String? = file().takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }
    fun clear() { file().delete() }
}

object Feedback {
    private const val URL_ISSUES = "https://api.github.com/repos/TACS1997/cavylife-app/issues"
    val ready get() = BuildConfig.FEEDBACK_TOKEN.isNotBlank()

    /** [bug]: a problem, else an idea. True when GitHub took it. */
    suspend fun send(bug: Boolean, text: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val title = (if (bug) "[Bug] " else "[Idea] ") + text.lines().first().take(70)
            val crashes = if (bug) Crashes.recent() else null
            val body = text + (crashes?.let { "\n\n<details><summary>Recent crashes</summary>\n\n```\n$it```\n</details>" } ?: "") + "\n\n---\nCavyLife ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}"
            val c = URL(URL_ISSUES).openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 15_000; c.readTimeout = 15_000
            c.setRequestProperty("Authorization", "Bearer ${BuildConfig.FEEDBACK_TOKEN}")
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(JSONObject().put("title", title).put("body", body).toString().toByteArray()) }
            val ok = c.responseCode in 200..299
            if (ok && crashes != null) Crashes.clear()
            c.disconnect(); ok
        }.getOrDefault(false)
    }
}

@Composable
fun FeedbackDialog(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var kind by remember { mutableIntStateOf(0) } // 0 idea, 1 bug
    var text by remember { mutableStateOf("") }
    var state by remember { mutableIntStateOf(0) } // 0 writing, 1 sending, 2 sent, 3 failed
    AlertDialog(onDismiss, title = { Text(stringResource(R.string.feedback)) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                !Feedback.ready -> Text(stringResource(R.string.fb_not_ready))
                state == 2 -> androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    MiniCavy(48.dp); Text(stringResource(R.string.fb_sent), Modifier.weight(1f))
                }
                else -> {
                    Segmented(stringArrayResource(R.array.fb_kinds).toList(), kind) { kind = it }
                    OutlinedTextField(text, { text = it.take(2000) }, Modifier.fillMaxWidth().heightIn(min = 120.dp), label = { Text(stringResource(if (kind == 1) R.string.fb_bug_hint else R.string.fb_idea_hint)) })
                    if (kind == 1 && remember { Crashes.recent() != null }) Text(stringResource(R.string.fb_crashes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.fb_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (state == 1) CircularProgressIndicator()
                    if (state == 3) Text(stringResource(R.string.fb_failed), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }, confirmButton = {
        if (Feedback.ready && state != 2) TextButton({
            state = 1
            scope.launch { state = if (Feedback.send(kind == 1, text.trim())) 2 else 3 }
        }, enabled = text.isNotBlank() && state != 1) { Text(stringResource(R.string.fb_send)) }
        else { val uri = androidx.compose.ui.platform.LocalUriHandler.current
            TextButton({ if (!Feedback.ready) runCatching { uri.openUri("https://github.com/TACS1997/cavylife-app/issues") }; onDismiss() }) { Text(stringResource(R.string.ok)) } }
    }, dismissButton = { if (Feedback.ready && state != 2) TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}
