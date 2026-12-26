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

private val LightColors = lightColorScheme(
    primary = BrassGold,
    onPrimary = Color.White,
    primaryContainer = BrassContainer,
    onPrimaryContainer = OnBrassContainer,
    secondary = ConservatoryInk,
    onSecondary = Color.White,
    secondaryContainer = ConservatoryInkContainer,
    onSecondaryContainer = OnConservatoryInkContainer,
    tertiary = TuningEmerald,
    onTertiary = Color.White,
    tertiaryContainer = TuningEmeraldContainer,
    onTertiaryContainer = Color(0xFF002114),
    error = TuningCrimson,
    onError = Color.White,
    errorContainer = TuningCrimsonContainer,
    onErrorContainer = Color(0xFF410E0B),
    background = ParchmentBackground,
    onBackground = OnParchment,
    surface = ParchmentSurface,
    onSurface = OnParchment,
    surfaceVariant = ParchmentSurfaceVariant,
    onSurfaceVariant = OnParchmentMuted,
    outline = ParchmentOutline,
    outlineVariant = ParchmentOutlineVariant
)

private val DarkColors = darkColorScheme(
    primary = BrassGoldLight,
    onPrimary = Color(0xFF281800),
    primaryContainer = DarkBrassContainer,
    onPrimaryContainer = OnDarkBrassContainer,
    secondary = Color(0xFFB3C7DC),
    onSecondary = Color(0xFF152536),
    secondaryContainer = DarkInkContainer,
    onSecondaryContainer = OnDarkInkContainer,
    tertiary = TuningEmeraldDark,
    onTertiary = Color(0xFF003824),
    tertiaryContainer = Color(0xFF0B4631),
    onTertiaryContainer = Color(0xFFB6F2D6),
    error = Color(0xFFF28B82),
    onError = Color(0xFF490D0A),
    errorContainer = Color(0xFF5D221F),
    onErrorContainer = Color(0xFFFCDAD6),
    background = ObsidianBackground,
    onBackground = OnObsidian,
    surface = ObsidianSurface,
    onSurface = OnObsidian,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = OnObsidianMuted,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PentagramaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
