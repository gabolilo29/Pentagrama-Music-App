package com.pentasax.desktop.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Shared Penta Sax palette: Archival Parchment & Burnished Brass (light) / Concert Stage Obsidian (dark)
val BrassGold = Color(0xFFB8862B)
val BrassGoldBright = Color(0xFFE0B45A)
val BrassNavy = Color(0xFF172435)
val ParchmentBg = Color(0xFFF6F1E7)
val ParchmentCard = Color(0xFFFFFCF6)
val ParchmentOutline = Color(0xFFD9CDB8)
val ObsidianBg = Color(0xFF0E141C)
val ObsidianSurface = Color(0xFF16202C)
val ObsidianOutline = Color(0xFF2B3B4F)
val TuneGreen = Color(0xFF1F9D68)
val TuneAmber = Color(0xFFD98A1B)
val TuneRed = Color(0xFFC94444)

private val PentaSaxLightColors = lightColorScheme(
    primary = BrassNavy,
    onPrimary = Color(0xFFFFFCF6),
    primaryContainer = Color(0xFFDDE6F2),
    onPrimaryContainer = Color(0xFF0D1B2A),
    secondary = BrassGold,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3E4C4),
    onSecondaryContainer = Color(0xFF3E2900),
    tertiary = TuneGreen,
    onTertiary = Color.White,
    background = ParchmentBg,
    onBackground = Color(0xFF1A222C),
    surface = ParchmentCard,
    onSurface = Color(0xFF1A222C),
    surfaceVariant = Color(0xFFECE4D5),
    onSurfaceVariant = Color(0xFF4F5A67),
    outline = ParchmentOutline
)

private val PentaSaxDarkColors = darkColorScheme(
    primary = BrassGoldBright,
    onPrimary = Color(0xFF1E1400),
    primaryContainer = Color(0xFF26384F),
    onPrimaryContainer = Color(0xFFE8EEF5),
    secondary = Color(0xFF9FB8D8),
    onSecondary = Color(0xFF0D1B2A),
    secondaryContainer = Color(0xFF2A3B52),
    onSecondaryContainer = Color(0xFFE0E8F2),
    tertiary = Color(0xFF45C990),
    onTertiary = Color(0xFF042618),
    background = ObsidianBg,
    onBackground = Color(0xFFEFECE6),
    surface = ObsidianSurface,
    onSurface = Color(0xFFEFECE6),
    surfaceVariant = Color(0xFF1F2C3D),
    onSurfaceVariant = Color(0xFFB3BFCE),
    outline = ObsidianOutline
)

@Composable
fun PentaSaxDesktopTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) PentaSaxDarkColors else PentaSaxLightColors,
        content = content
    )
}
