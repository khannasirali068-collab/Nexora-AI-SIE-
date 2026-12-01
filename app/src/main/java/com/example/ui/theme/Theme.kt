package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val NexoraDarkColorScheme =
  darkColorScheme(
    primary = StudioAmber,
    onPrimary = OnStudioAmber,
    primaryContainer = StudioAmberContainer,
    onPrimaryContainer = StudioAmber,
    secondary = OpticalCyan,
    onSecondary = OnOpticalCyan,
    secondaryContainer = OpticalCyanContainer,
    onSecondaryContainer = OpticalCyan,
    tertiary = StudioViolet,
    onTertiary = ObsidianCanvas,
    tertiaryContainer = StudioVioletContainer,
    onTertiaryContainer = StudioViolet,
    background = ObsidianCanvas,
    onBackground = IvoryText,
    surface = SlateSurface,
    onSurface = IvoryText,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = MutedSilverText,
    outline = SlateBorder,
    outlineVariant = SlateBorder,
    error = RoseAlert,
    onError = IvoryText,
    errorContainer = RoseContainer,
    onErrorContainer = RoseAlert,
  )

val NexoraShapes =
  Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun NexoraTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = NexoraDarkColorScheme,
    typography = NexoraTypography,
    shapes = NexoraShapes,
    content = content,
  )
}
