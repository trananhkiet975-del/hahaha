package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PlayForgeColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnCyan,
    primaryContainer = ElectricCyanDim.copy(alpha = 0.22f),
    onPrimaryContainer = ElectricCyan,
    secondary = CyberAmber,
    onSecondary = OnAmber,
    secondaryContainer = CyberAmber.copy(alpha = 0.18f),
    onSecondaryContainer = CyberAmber,
    tertiary = EmeraldMint,
    onTertiary = OnMint,
    background = MidnightBg,
    onBackground = TextPrimary,
    surface = SurfaceSlate,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceTint = ElectricCyan,
    surfaceContainerLowest = MidnightBg,
    surfaceContainerLow = SurfaceSlate,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceHighest,
    surfaceContainerHighest = SurfaceHighest,
    outline = OutlineSubtle,
    outlineVariant = OutlineSubtle.copy(alpha = 0.6f),
    error = SignalCoral,
    onError = OnCoral,
    errorContainer = SignalCoral.copy(alpha = 0.18f),
    onErrorContainer = SignalCoral,
)

private val PlayForgeShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun PlayForgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PlayForgeColorScheme,
        typography = PlayForgeTypography,
        shapes = PlayForgeShapes,
        content = content,
    )
}
