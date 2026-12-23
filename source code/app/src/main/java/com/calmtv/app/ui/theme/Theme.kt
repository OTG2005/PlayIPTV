package com.calmtv.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calmtv.app.R
import com.calmtv.app.data.ThemeMode

/** Every colour of the Cinema Velvet design. One set for dark ("obsidian"), one for light ("pearl"). */
@Immutable
data class VelvetColors(
    val dark: Boolean,
    val base: Color,          // page colour under the wallpaper
    val scrim: Color,         // colour that artwork fades into behind text
    val text: Color,
    val body: Color,          // longer reading text
    val soft: Color,          // secondary text on artwork
    val muted: Color,
    val card: Color, val cardBorder: Color,
    val elev: Color, val elevBorder: Color,
    val glass: Color, val glassBorder: Color,
    val dock: Color, val dockBorder: Color,
    val chip: Color, val chipBorder: Color, val chipText: Color,
    val control: Color,       // quiet header buttons
    val button: Color, val buttonBorder: Color, // secondary "glass" button
    val cta: Color, val onCta: Color,           // the one dominant button
    val accent: Color, val onAccent: Color,
    val accentSoft: Color, val accentSoftText: Color,
    val dockSelected: Color, val dockSelectedText: Color,
    val resume: Color,
    val sky: Color, val skySoft: Color,
    val amber: Color,
    val live: Color, val liveText: Color, val liveSoft: Color,
    val track: Color,         // empty part of a progress bar
    val well: Color,          // inset areas inside a card
    val line: Color,
    val artBadge: Color,      // small labels on top of artwork
    val tiles: List<Pair<Color, Color>>,     // initials tiles: background to text
    val art: List<Pair<Color, Color>>,       // stand-ins for missing artwork
    val heroArt: List<Color>, val heroOrb: Color,
)

private val Ink = Color(0xFF0F172A)
private val Obsidian = Color(0xFF0D0E12)
private val Snow = Color(0xFFF8FAFC)

val VelvetDark = VelvetColors(
    dark = true,
    base = Obsidian, scrim = Obsidian,
    text = Snow, body = Color(0xFFE2E8F0), soft = Color(0xFFCBD5E1), muted = Color(0xFF94A3B8),
    card = Color(0xFF161820).copy(alpha = 0.78f), cardBorder = Color.White.copy(alpha = 0.10f),
    elev = Color(0xFF1E212B).copy(alpha = 0.84f), elevBorder = Color.White.copy(alpha = 0.14f),
    glass = Color(0xFF12141B).copy(alpha = 0.80f), glassBorder = Color.White.copy(alpha = 0.15f),
    // A little more opaque than the mock-up's 0.90, standing in for its background blur.
    dock = Color(0xFF161820).copy(alpha = 0.95f), dockBorder = Color.White.copy(alpha = 0.12f),
    chip = Color(0xFF1E212B).copy(alpha = 0.78f), chipBorder = Color.Transparent, chipText = Color(0xFFCBD5E1),
    control = Color.White.copy(alpha = 0.09f),
    button = Color.White.copy(alpha = 0.11f), buttonBorder = Color.White.copy(alpha = 0.16f),
    cta = Snow, onCta = Obsidian,
    accent = Color(0xFFE52E4D), onAccent = Color.White,
    accentSoft = Color(0xFFE52E4D).copy(alpha = 0.22f), accentSoftText = Color.White,
    dockSelected = Color(0xFFE52E4D).copy(alpha = 0.22f), dockSelectedText = Color.White,
    resume = Color(0xFFFF758F),
    sky = Color(0xFF38BDF8), skySoft = Color(0xFF38BDF8).copy(alpha = 0.20f),
    amber = Color(0xFFFBBF24),
    live = Color(0xFF34D399), liveText = Color(0xFF34D399), liveSoft = Color(0xFF34D399).copy(alpha = 0.16f),
    track = Color.White.copy(alpha = 0.18f),
    well = Obsidian.copy(alpha = 0.68f),
    line = Color.White.copy(alpha = 0.10f),
    artBadge = Obsidian.copy(alpha = 0.82f),
    tiles = listOf(
        Color(0xFF1F2937) to Color(0xFF38BDF8),
        Color(0xFF31141E) to Color(0xFFFF758F),
        Color(0xFF1E293B) to Color(0xFF34D399),
    ),
    art = listOf(
        Color(0xFF3E1422) to Obsidian,
        Color(0xFF10253A) to Obsidian,
        Color(0xFF1F2032) to Obsidian,
        Color(0xFF4A172D) to Obsidian,
    ),
    heroArt = listOf(Color(0xFF1E1022), Color(0xFF4A172D), Obsidian),
    heroOrb = Color(0xFFE52E4D).copy(alpha = 0.34f),
)

val VelvetLight = VelvetColors(
    dark = false,
    base = Color(0xFFF2F3F7), scrim = Color(0xFFF4F5F9),
    text = Ink, body = Color(0xFF1E293B), soft = Color(0xFF334155), muted = Color(0xFF475569),
    card = Color.White.copy(alpha = 0.80f), cardBorder = Ink.copy(alpha = 0.09f),
    elev = Color.White.copy(alpha = 0.92f), elevBorder = Ink.copy(alpha = 0.12f),
    glass = Color.White.copy(alpha = 0.86f), glassBorder = Ink.copy(alpha = 0.12f),
    dock = Color.White.copy(alpha = 0.96f), dockBorder = Ink.copy(alpha = 0.10f),
    chip = Color.White.copy(alpha = 0.82f), chipBorder = Ink.copy(alpha = 0.09f), chipText = Color(0xFF334155),
    control = Ink.copy(alpha = 0.07f),
    button = Ink.copy(alpha = 0.07f), buttonBorder = Ink.copy(alpha = 0.14f),
    cta = Color(0xFF11131A), onCta = Color.White,
    accent = Color(0xFFDC1E3E), onAccent = Color.White,
    accentSoft = Color(0xFFDC1E3E).copy(alpha = 0.13f), accentSoftText = Color(0xFF9F1239),
    dockSelected = Color(0xFFDC1E3E).copy(alpha = 0.12f), dockSelectedText = Color(0xFFDC1E3E),
    resume = Color(0xFFDC1E3E),
    sky = Color(0xFF0369A1), skySoft = Color(0xFF0284C7).copy(alpha = 0.14f),
    amber = Color(0xFFB45309),
    live = Color(0xFF059669), liveText = Color(0xFF047857), liveSoft = Color(0xFF059669).copy(alpha = 0.12f),
    track = Ink.copy(alpha = 0.12f),
    well = Ink.copy(alpha = 0.05f),
    line = Ink.copy(alpha = 0.10f),
    artBadge = Color.White.copy(alpha = 0.92f),
    tiles = listOf(
        Color(0xFFE0F2FE) to Color(0xFF0369A1),
        Color(0xFFFFE4E6) to Color(0xFFBE123C),
        Color(0xFFDCFCE7) to Color(0xFF047857),
    ),
    art = listOf(
        Color(0xFF9F1239) to Color(0xFF1E1B2E),
        Color(0xFF0369A1) to Ink,
        Color(0xFF334155) to Ink,
        Color(0xFF9F1239) to Color(0xFF1E1B2E),
    ),
    heroArt = listOf(Color(0xFFFCE7ED), Color(0xFFE2E8F0), Color(0xFFDBEAFE)),
    heroOrb = Color(0xFFDC1E3E).copy(alpha = 0.22f),
)

private val LocalVelvet = staticCompositionLocalOf { VelvetDark }

/** Shorthand used by all screens: `Velvet.colors.accent`. */
object Velvet {
    val colors: VelvetColors @Composable get() = LocalVelvet.current
}

// Material components (dialogs, text fields, ripples) get matching opaque colours.
private fun materialScheme(v: VelvetColors) = if (v.dark) darkColorScheme(
    primary = v.accent, onPrimary = v.onAccent,
    primaryContainer = Color(0xFF3B1520), onPrimaryContainer = Color.White,
    secondary = v.sky, onSecondary = Obsidian,
    background = v.base, onBackground = v.text, surface = v.base, onSurface = v.text,
    surfaceVariant = Color(0xFF1E212B), onSurfaceVariant = v.muted,
    surfaceContainerLowest = v.base, surfaceContainerLow = Color(0xFF12141B), surfaceContainer = Color(0xFF161820),
    surfaceContainerHigh = Color(0xFF1A1D26), surfaceContainerHighest = Color(0xFF1E212B),
    outline = Color(0xFF3A3F4D), outlineVariant = Color(0xFF282C38),
    error = Color(0xFFFF758F), onError = Obsidian,
) else lightColorScheme(
    primary = v.accent, onPrimary = v.onAccent,
    primaryContainer = Color(0xFFFBE0E5), onPrimaryContainer = Color(0xFF9F1239),
    secondary = v.sky, onSecondary = Color.White,
    background = v.base, onBackground = v.text, surface = v.base, onSurface = v.text,
    surfaceVariant = Color(0xFFE6E8EF), onSurfaceVariant = v.muted,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White, surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE6E8EF),
    outline = Color(0xFFBFC5D0), outlineVariant = Color(0xFFDDE1E9),
    error = Color(0xFFBE123C), onError = Color.White,
)

private val VelvetShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: Float = 0f) = TextStyle(
    fontFamily = Inter, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = tracking.sp,
)

private val VelvetType = Typography(
    displaySmall = style(30, 36, FontWeight.SemiBold, -0.75f),
    headlineLarge = style(28, 34, FontWeight.SemiBold, -0.7f),
    headlineMedium = style(26, 32, FontWeight.SemiBold, -0.6f),
    headlineSmall = style(24, 29, FontWeight.SemiBold, -0.6f),
    titleLarge = style(20, 28, FontWeight.SemiBold, -0.5f),
    titleMedium = style(16, 22, FontWeight.SemiBold, -0.1f),
    titleSmall = style(14, 20, FontWeight.SemiBold),
    bodyLarge = style(15, 22),
    bodyMedium = style(14, 20),
    bodySmall = style(12, 17),
    labelLarge = style(14, 20, FontWeight.SemiBold),
    labelMedium = style(12, 16, FontWeight.SemiBold),
    labelSmall = style(12, 16, FontWeight.Medium),
)

/** Digits of equal width, so times and counters don't jiggle. */
fun TextStyle.tabular() = copy(fontFeatureSettings = "tnum")

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
}

@Composable
fun CalmTheme(dark: Boolean, content: @Composable () -> Unit) {
    val velvet = if (dark) VelvetDark else VelvetLight
    MaterialTheme(colorScheme = materialScheme(velvet), shapes = VelvetShapes, typography = VelvetType) {
        CompositionLocalProvider(LocalVelvet provides velvet, LocalContentColor provides velvet.text, content = content)
    }
}
