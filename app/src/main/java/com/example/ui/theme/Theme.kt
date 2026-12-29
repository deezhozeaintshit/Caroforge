package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ForgeDarkColorScheme = darkColorScheme(
    primary = ForgeYellow,
    onPrimary = ForgeYellowOn,
    primaryContainer = ForgeYellowDim,
    onPrimaryContainer = ForgeYellow,
    secondary = ForgeBlue,
    onSecondary = ForgeObsidian,
    secondaryContainer = ForgeBlueBg,
    onSecondaryContainer = ForgeBlue,
    tertiary = ForgeEmerald,
    onTertiary = ForgeObsidian,
    tertiaryContainer = ForgeEmeraldBg,
    onTertiaryContainer = ForgeEmerald,
    error = ForgeCrimson,
    onError = ForgeTextPrimary,
    errorContainer = ForgeCrimsonBg,
    onErrorContainer = ForgeCrimson,
    background = ForgeObsidian,
    onBackground = ForgeTextPrimary,
    surface = ForgeSurface,
    onSurface = ForgeTextPrimary,
    surfaceVariant = ForgeSurfaceElevated,
    onSurfaceVariant = ForgeTextSecondary,
    surfaceContainerLowest = ForgeObsidian,
    surfaceContainerLow = ForgeSurface,
    surfaceContainer = ForgeSurfaceElevated,
    surfaceContainerHigh = ForgeSurfaceHigh,
    surfaceContainerHighest = ForgeBorder,
    outline = ForgeBorder,
    outlineVariant = ForgeBorderSubtle
)

val ForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun CarouselForgeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ForgeDarkColorScheme,
        typography = Typography,
        shapes = ForgeShapes,
        content = content
    )
}
