package com.calmtv.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Soft, low-contrast palettes: slate and sage with a muted teal accent.
private val Dark = darkColorScheme(
    primary = Color(0xFF8CC3BA),
    onPrimary = Color(0xFF0F2B28),
    primaryContainer = Color(0xFF24413E),
    onPrimaryContainer = Color(0xFFCDE8E2),
    secondary = Color(0xFFA9B8C2),
    onSecondary = Color(0xFF1A242B),
    secondaryContainer = Color(0xFF2A353C),
    onSecondaryContainer = Color(0xFFD5DFE5),
    background = Color(0xFF14191C),
    onBackground = Color(0xFFE2E7E9),
    surface = Color(0xFF14191C),
    onSurface = Color(0xFFE2E7E9),
    surfaceVariant = Color(0xFF232B30),
    onSurfaceVariant = Color(0xFF9DA9AF),
    surfaceContainerLowest = Color(0xFF101417),
    surfaceContainerLow = Color(0xFF181E21),
    surfaceContainer = Color(0xFF1B2226),
    surfaceContainerHigh = Color(0xFF222A2E),
    surfaceContainerHighest = Color(0xFF293236),
    outline = Color(0xFF3A464D),
    outlineVariant = Color(0xFF2B353B),
    error = Color(0xFFE5A4A0),
    onError = Color(0xFF3B1210),
)

private val Light = lightColorScheme(
    primary = Color(0xFF2F6B64),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E8E3),
    onPrimaryContainer = Color(0xFF0F2B28),
    secondary = Color(0xFF57656E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3E8E6),
    onSecondaryContainer = Color(0xFF1E2A30),
    background = Color(0xFFF6F5F1),
    onBackground = Color(0xFF1E2528),
    surface = Color(0xFFF6F5F1),
    onSurface = Color(0xFF1E2528),
    surfaceVariant = Color(0xFFEAE8E2),
    onSurfaceVariant = Color(0xFF5D696F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF9F8F5),
    surfaceContainer = Color(0xFFF0EEE9),
    surfaceContainerHigh = Color(0xFFEAE8E2),
    surfaceContainerHighest = Color(0xFFE4E2DC),
    outline = Color(0xFFCFCBC2),
    outlineVariant = Color(0xFFE0DDD6),
    error = Color(0xFFB4554F),
    onError = Color(0xFFFFFFFF),
)

private val CalmShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val CalmType = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Medium),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Medium, fontSize = 21.sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Medium),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.Medium),
    )
}

@Composable
fun CalmTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        shapes = CalmShapes,
        typography = CalmType,
        content = content,
    )
}
