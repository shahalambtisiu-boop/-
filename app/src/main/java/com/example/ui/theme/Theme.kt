package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldLight,
    onPrimaryContainer = EmeraldDark,
    secondary = RoyalAccent,
    onSecondary = Color.White,
    secondaryContainer = RoyalLight,
    onSecondaryContainer = RoyalAccent,
    tertiary = PurpleSuggest,
    onTertiary = Color.White,
    tertiaryContainer = PurpleLight,
    onTertiaryContainer = PurpleSuggest,
    error = CrimsonDanger,
    onError = Color.White,
    errorContainer = CrimsonLight,
    onErrorContainer = CrimsonDanger,
    background = SurfaceBg,
    onBackground = SlateText,
    surface = CardWhite,
    onSurface = SlateText,
    surfaceVariant = Color(0xFFEEF3F0),
    onSurfaceVariant = MutedSlate,
    outline = BorderGray
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = Color(0xFF042619),
    primaryContainer = Color(0xFF0E4530),
    onPrimaryContainer = EmeraldLight,
    secondary = Color(0xFF93C5FD),
    onSecondary = Color(0xFF0F2557),
    secondaryContainer = Color(0xFF1E3A8A),
    onSecondaryContainer = RoyalLight,
    tertiary = Color(0xFFC4B5FD),
    onTertiary = Color(0xFF2E1065),
    tertiaryContainer = Color(0xFF4C1D95),
    onTertiaryContainer = PurpleLight,
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = CrimsonLight,
    background = SurfaceDarkBg,
    onBackground = Color(0xFFE2E8F0),
    surface = CardDarkSurface,
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFF1F2D27),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = BorderDark
)

val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

@Composable
fun MadrasaRoutineTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
