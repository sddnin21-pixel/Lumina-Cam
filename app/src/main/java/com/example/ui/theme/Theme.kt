package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LuminaDarkColorScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = PureBlack,
    primaryContainer = AmberGoldDim,
    onPrimaryContainer = AmberGold,
    secondary = TextPrimary,
    onSecondary = PureBlack,
    secondaryContainer = GlassSurfaceElevated,
    onSecondaryContainer = TextPrimary,
    error = CinemaRed,
    onError = PureBlack,
    errorContainer = CinemaRedDim,
    onErrorContainer = CinemaRed,
    background = PureBlack,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = GlassSurface,
    onSurfaceVariant = TextSecondary,
    outline = GlassBorder,
    outlineVariant = GlassBorderStrong
)

val LuminaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun LuminaCamTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LuminaDarkColorScheme,
        typography = LuminaTypography,
        shapes = LuminaShapes,
        content = content
    )
}
