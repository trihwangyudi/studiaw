package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ToonDarkColorScheme = darkColorScheme(
  primary = ToonPrimary,
  onPrimary = ToonOnPrimary,
  primaryContainer = ToonPrimaryContainer,
  onPrimaryContainer = ToonOnPrimaryContainer,
  secondary = ToonCyan,
  onSecondary = ToonBg,
  secondaryContainer = ToonCyanContainer,
  onSecondaryContainer = ToonText,
  tertiary = ToonEmerald,
  onTertiary = ToonBg,
  tertiaryContainer = ToonEmeraldContainer,
  onTertiaryContainer = ToonText,
  background = ToonBg,
  onBackground = ToonText,
  surface = ToonSurface,
  onSurface = ToonText,
  surfaceVariant = ToonSurfaceVariant,
  onSurfaceVariant = ToonTextMuted,
  outline = ToonOutline,
  error = ToonError,
  errorContainer = ToonErrorContainer,
)

val StudioShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(20.dp),
)

@Composable
fun GhibliStudioTheme(
  darkTheme: Boolean = true,
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = ToonDarkColorScheme,
    typography = StudioTypography,
    shapes = StudioShapes,
    content = content,
  )
}
