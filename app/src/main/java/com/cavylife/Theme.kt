package com.cavylife

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.core.os.LocaleListCompat
import kotlinx.coroutines.delay

// Every palette is built from a few base colours; containers/surfaces are blends so all six look consistent.
private class Base(val primary: Long, val secondary: Long, val tertiary: Long, val bgLight: Long, val bgDark: Long, val ink: Long, val night: Long = primary) // night: the main colour on dark pages

private fun base(p: Palette) = when (p) {
    Palette.HAY -> Base(0xFFF28C28, 0xFFC9A032, 0xFF6BA368, 0xFFFFF6E5, 0xFF2B2118, 0xFF2B2118)
    Palette.PASTEL -> Base(0xFFE88AAE, 0xFF7CC8B0, 0xFFA48BD8, 0xFFFFF4F8, 0xFF2A2230, 0xFF3A2A35)
    Palette.BOLD -> Base(0xFFFF6B1A, 0xFF00A6A6, 0xFFFFC300, 0xFFFFFFFF, 0xFF16191D, 0xFF16191D)
    Palette.OCEAN -> Base(0xFF2F7BD8, 0xFF2BB3C0, 0xFF5AC8A0, 0xFFF1F7FD, 0xFF0F1C2B, 0xFF10243A)
    Palette.FOREST -> Base(0xFF4E8A4B, 0xFF9C7A4E, 0xFFD9A441, 0xFFF4F6EC, 0xFF18211A, 0xFF1E2A1C)
    Palette.BERRY -> Base(0xFF9B4DCA, 0xFFE0508A, 0xFF5C6BC0, 0xFFFBF3FB, 0xFF221A2A, 0xFF2D1F35)
}

/** Serious mode's calm colours (they replace the palette while it is on). */
private fun base(c: Calm) = when (c) {
    Calm.SLATE -> Base(0xFF4F6272, 0xFF6E7B88, 0xFF5D8A78, 0xFFF3F4F6, 0xFF15181C, 0xFF1D232A)
    Calm.NAVY -> Base(0xFF2F4B7C, 0xFF5F7596, 0xFF4F8490, 0xFFF2F4F8, 0xFF12161F, 0xFF161E2E, 0xFF7FA0D4)
    Calm.FOREST -> Base(0xFF3F6B4F, 0xFF6F7F6A, 0xFF8A7B4F, 0xFFF3F5F1, 0xFF131814, 0xFF18221B, 0xFF7DAE8B)
    Calm.WINE -> Base(0xFF7D3B4A, 0xFF8A6E73, 0xFF6E7391, 0xFFF7F3F3, 0xFF1B1416, 0xFF2A191D, 0xFFB8626F)
    Calm.SAND -> Base(0xFF806743, 0xFF8A7F70, 0xFF6B8074, 0xFFF7F4EE, 0xFF1A1713, 0xFF29231A, 0xFFC6AB80)
    Calm.MONO -> Base(0xFF2B2B2B, 0xFF6B6B6B, 0xFF8A8A8A, 0xFFF6F6F6, 0xFF121212, 0xFF1A1A1A, 0xFFDADADA)
}

private fun scheme(b: Base, dark: Boolean): ColorScheme {
    val primary = Color(if (dark) b.night else b.primary); val secondary = Color(b.secondary); val tertiary = Color(b.tertiary)
    if (!dark) {
        val bg = Color(b.bgLight); val ink = Color(b.ink)
        val brand = primary
        return lightColorScheme(
            // Text on filled buttons: white only where it reads (4.5:1), else the dark ink.
            primary = primary, onPrimary = if (contrast(Color.White, primary) >= 4.5f) Color.White else ink,
            primaryContainer = lerp(bg, brand, 0.25f), onPrimaryContainer = ink,
            secondary = secondary, onSecondary = Color.White,
            secondaryContainer = lerp(bg, secondary, 0.25f), onSecondaryContainer = ink,
            tertiary = tertiary, onTertiary = Color.White,
            tertiaryContainer = lerp(bg, tertiary, 0.22f), onTertiaryContainer = ink,
            background = bg, onBackground = ink, surface = bg, onSurface = ink,
            // Cards (surfaceContainerHighest) are a warm white lifted off the cream page, not an orange tint.
            surfaceContainerLowest = lerp(bg, Color.White, 0.8f),
            surfaceContainerLow = lerp(bg, brand, 0.04f), surfaceContainer = lerp(bg, brand, 0.08f),
            surfaceContainerHigh = lerp(bg, brand, 0.12f), surfaceContainerHighest = lerp(bg, Color.White, 0.65f),
            surfaceVariant = lerp(bg, brand, 0.14f), onSurfaceVariant = lerp(ink, bg, 0.3f),
            outline = lerp(ink, bg, 0.55f), outlineVariant = lerp(ink, bg, 0.8f),
        )
    }
    val bg = Color(b.bgDark); val ink = Color(0xFFF3EAE0)
    val p2 = lerp(primary, Color.White, 0.2f); val s2 = lerp(secondary, Color.White, 0.2f); val t2 = lerp(tertiary, Color.White, 0.2f)
    return darkColorScheme(
        primary = p2, onPrimary = bg,
        primaryContainer = lerp(bg, primary, 0.4f), onPrimaryContainer = ink,
        secondary = s2, onSecondary = bg,
        secondaryContainer = lerp(bg, secondary, 0.35f), onSecondaryContainer = ink,
        tertiary = t2, onTertiary = bg,
        tertiaryContainer = lerp(bg, tertiary, 0.35f), onTertiaryContainer = ink,
        background = bg, onBackground = ink, surface = bg, onSurface = ink,
        surfaceContainerLow = lerp(bg, primary, 0.05f), surfaceContainer = lerp(bg, primary, 0.09f),
        surfaceContainerHigh = lerp(bg, primary, 0.13f), surfaceContainerHighest = lerp(bg, Color.White, 0.09f),
        surfaceVariant = lerp(bg, primary, 0.16f), onSurfaceVariant = lerp(ink, bg, 0.25f),
        outline = lerp(ink, bg, 0.55f), outlineVariant = lerp(ink, bg, 0.8f),
    )
}

/** Swatch colours for the palette picker. */
fun paletteSwatch(p: Palette) = swatch(base(p))
fun calmSwatch(c: Calm) = swatch(base(c))
private fun swatch(b: Base) = b.let { listOf(Color(it.primary), Color(it.secondary), Color(it.tertiary)) }

@Composable
fun CavyTheme(dark: DarkMode, palette: Palette, serious: Boolean = false, calm: Calm = Calm.SLATE, content: @Composable () -> Unit) {
    speak(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
    val isDark = when (dark) { DarkMode.SYSTEM -> isSystemInDarkTheme(); DarkMode.LIGHT -> false; DarkMode.DARK -> true }
    val b = if (serious) base(calm) else base(palette)
    val cs = scheme(b, isDark)
    val accent = if (isDark) cs.primary else readable(cs.primary, cs.background, Color(b.ink))
    androidx.compose.runtime.CompositionLocalProvider(LocalSerious provides serious, LocalAccentText provides accent) {
        MaterialTheme(colorScheme = cs, typography = CavyType, shapes = CavyShapes, content = content)
    }
}

/** Rubik (variable, OFL) at the weights the type scale uses. */
private val Rubik = FontFamily(listOf(400, 500, 600, 700, 800).map { w ->
    Font(R.font.rubik, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
})

/**
 * Material type scale in Rubik, 20% larger than Material's default (owner: easier to read at arm's length), medium-bold:
 * body 500, labels 600, titles 700, big numbers 800.
 */
private val CavyType = Typography().run {
    fun TextStyle.r(w: Int) = copy(fontFamily = Rubik, fontWeight = FontWeight(w), fontSize = fontSize * 1.2f, lineHeight = lineHeight * 1.2f)
    // Numbers styles: same-width digits so stats line up and do not wobble (not body text: Rubik's tnum also spaces brackets).
    fun TextStyle.n(w: Int) = r(w).copy(fontFeatureSettings = "tnum")
    copy(
        displayLarge = displayLarge.n(800), displayMedium = displayMedium.n(800), displaySmall = displaySmall.n(800),
        headlineLarge = headlineLarge.n(800), headlineMedium = headlineMedium.n(800), headlineSmall = headlineSmall.n(700),
        titleLarge = titleLarge.r(700), titleMedium = titleMedium.r(700), titleSmall = titleSmall.r(700),
        bodyLarge = bodyLarge.r(500), bodyMedium = bodyMedium.r(500), bodySmall = bodySmall.r(500),
        labelLarge = labelLarge.r(600), labelMedium = labelMedium.r(600), labelSmall = labelSmall.r(600),
    )
}

/** Soft but not bubbly: 16 dp cards, 24 dp sheets and dialogs. */
private val CavyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp),
)

/** null = follow the phone. AppCompat keeps it for screens; our own copy is for notifications and widgets on Android 11-12. */
fun setLanguage(tag: String?) {
    App.instance.getSharedPreferences("lang", Context.MODE_PRIVATE).edit().putString("tag", tag).apply()
    AppCompatDelegate.setApplicationLocales(if (tag == null) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag))
}

/** Dates, money and decimals in the app's language too, not only the texts ("pt" alone would be Brazil's: € before the number). */
fun speak(l: java.util.Locale) {
    val x = if (l.language == "pt" && l.country.isEmpty()) java.util.Locale.forLanguageTag("pt-PT") else l
    if (java.util.Locale.getDefault() != x) java.util.Locale.setDefault(x)
}

/** A context in the app's chosen language (receivers and widgets don't get it automatically before Android 13). */
fun Context.localized(): Context {
    val tag = getSharedPreferences("lang", Context.MODE_PRIVATE).getString("tag", null) ?: return this
    val c = Configuration(resources.configuration)
    c.setLocales(LocaleList.forLanguageTags(tag))
    return createConfigurationContext(c)
}

fun currentLanguage(): String? = AppCompatDelegate.getApplicationLocales().takeIf { !it.isEmpty }?.get(0)?.language

/** The current time, refreshed every second (drives timers). */
@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000 - now % 1000); now = System.currentTimeMillis() } }
    return now
}

private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance(); val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

/** [c] darkened toward [ink] (stays warm) just enough to read at 4.5:1 on [bg]. */
internal fun readable(c: Color, bg: Color, ink: Color): Color {
    var t = 0f
    var out = c
    while (contrast(out, bg) < 4.5f && t < 1f) { t += 0.05f; out = lerp(c, ink, t) }
    return out
}

/** The palette colour for text (links, "Show all", text buttons): darkened in light mode until it reads at 4.5:1. */
val LocalAccentText = androidx.compose.runtime.staticCompositionLocalOf { Color.Unspecified }
