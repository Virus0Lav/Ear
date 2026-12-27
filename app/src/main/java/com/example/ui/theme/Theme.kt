package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PenWriteDarkScheme = darkColorScheme(
    primary = AccentCyan,
    onPrimary = ObsidianCanvas,
    primaryContainer = AccentCyanDim,
    onPrimaryContainer = AccentCyan,
    secondary = AccentEmerald,
    onSecondary = ObsidianCanvas,
    secondaryContainer = AccentEmeraldDim,
    onSecondaryContainer = AccentEmerald,
    tertiary = AccentAmber,
    onTertiary = ObsidianCanvas,
    tertiaryContainer = AccentAmberDim,
    onTertiaryContainer = AccentAmber,
    error = AccentCoral,
    onError = TextPrimary,
    errorContainer = AccentCoralDim,
    onErrorContainer = AccentCoral,
    background = ObsidianCanvas,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorderSubtle,
)

private val PenWriteShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun PenWriteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PenWriteDarkScheme,
        typography = Typography,
        shapes = PenWriteShapes,
        content = content,
    )
}
