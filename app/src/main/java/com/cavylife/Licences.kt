package com.cavylife

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Credit, licence and link for one thing the app uses. */
private data class Credit(val name: String, val what: Int, val licence: String, val file: String, val url: String)

private val CREDITS = listOf(
    Credit("free-exercise-db", R.string.lic_exdb, "Unlicense", "unlicense.txt", "https://github.com/yuhonas/free-exercise-db"),
    Credit("Wikimedia Commons (meal photos)", R.string.lic_meal_photos, "CC0 / Public domain / CC BY / CC BY-SA (each photo, listed)", "meal-photos.txt", "https://commons.wikimedia.org"),
    Credit("ANSES Ciqual 2020 (French food composition table)", R.string.lic_ciqual, "CC BY 4.0", "cc-by-4.0.txt", "https://ciqual.anses.fr"),
    Credit("Open Food Facts", R.string.lic_off, "Open Database License (ODbL 1.0)", "odbl-1.0.txt", "https://world.openfoodfacts.org"),
    Credit("USDA FoodData Central (SR Legacy)", R.string.lic_usda, "Public domain (CC0 1.0)", "usda-public-domain.txt", "https://fdc.nal.usda.gov"),
    Credit("wger", R.string.lic_wger, "CC BY-SA 4.0 / 3.0", "cc-by-sa-4.0.txt", "https://wger.de"),
    Credit("Exercise photos by personaltrainertoronto, Eric Astrauskas (Flickr)", R.string.lic_ptinto, "CC BY 2.0", "cc-by-2.0.txt", "https://www.flickr.com/photos/personaltrainertoronto/"),
    Credit("Kettlebell halo photo by tacofleur (Pixabay)", R.string.lic_pixabay, "Pixabay Content License", "pixabay.txt", "https://pixabay.com/photos/kettlebell-halo-exercise-2052793/"),
    Credit("Dip and pull-up machine, by Teemeah (Wikimedia Commons)", R.string.lic_wm, "CC BY-SA 4.0", "cc-by-sa-4.0.txt", "https://commons.wikimedia.org/wiki/File:Dip_and_pull-up_machine.jpg"),
    Credit("AndroidX (Activity, AppCompat, Lifecycle, WorkManager)", R.string.lic_androidx, "Apache 2.0", "apache-2.0.txt", "https://developer.android.com/jetpack/androidx"),
    Credit("Jetpack Compose + Material 3 + Material Icons", R.string.lic_compose, "Apache 2.0", "apache-2.0.txt", "https://developer.android.com/compose"),
    Credit("Health Connect client", R.string.lic_health, "Apache 2.0", "apache-2.0.txt", "https://developer.android.com/health-and-fitness/guides/health-connect"),
    Credit("Rubik typeface by The Rubik Project Authors", R.string.lic_font, "SIL Open Font License 1.1", "ofl-1.1-rubik.txt", "https://github.com/googlefonts/rubik"),
    Credit("Silkscreen typeface by The Silkscreen Project Authors", R.string.lic_pixel_font, "SIL Open Font License 1.1", "ofl-1.1-silkscreen.txt", "https://github.com/googlefonts/silkscreen"),
    Credit("ZXing", R.string.lic_zxing, "Apache 2.0", "apache-2.0.txt", "https://github.com/zxing/zxing"),
    Credit("Google Play services: sign-in, Nearby, code scanner", R.string.lic_gms, "Android Software Development Kit License", "android-sdk.txt", "https://developer.android.com/studio/terms"),
    Credit("Kotlin + kotlinx.coroutines", R.string.lic_kotlin, "Apache 2.0", "apache-2.0.txt", "https://kotlinlang.org"),
)

/** Me → About → Licences: privacy note, credits, and each licence's full text. */
@Composable
fun LicencesDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    var text by remember { mutableStateOf<Credit?>(null) }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.licences), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onDismiss) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.privacy_title), fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.privacy_text))
                    }
                }
                for (c in CREDITS) Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(c.name, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(c.what), style = MaterialTheme.typography.bodySmall)
                        Text(stringResource(R.string.lic_licence, c.licence), style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton({ text = if (text == c) null else c }) { Text(stringResource(R.string.lic_read)) }
                            TextButton({ runCatching { uri.openUri(c.url) } }) { Text(stringResource(R.string.lic_site)) }
                        }
                        if (text == c) Text(remember(c.file) { runCatching { ctx.assets.open("licences/${c.file}").bufferedReader().readText() }.getOrDefault("") },
                            fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}
