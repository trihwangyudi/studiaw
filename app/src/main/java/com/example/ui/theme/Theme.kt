package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
  primary = StudioDarkAmber,
  onPrimary = StudioOnDarkAmber,
  primaryContainer = StudioDarkAmberContainer,
  onPrimaryContainer = StudioOnDarkAmberContainer,
  secondary = StudioDarkSage,
  onSecondary = StudioOnDarkSage,
  secondaryContainer = StudioDarkSageContainer,
  onSecondaryContainer = StudioOnDarkSageContainer,
  tertiary = StudioDarkSky,
  onTertiary = StudioOnDarkSky,
  tertiaryContainer = StudioDarkSkyContainer,
  onTertiaryContainer = StudioOnDarkSkyContainer,
  background = StudioDarkBg,
  onBackground = StudioDarkText,
  surface = StudioDarkSurface,
  onSurface = StudioDarkText,
  surfaceVariant = StudioDarkSurfaceVariant,
  onSurfaceVariant = StudioDarkMuted,
  outline = StudioDarkOutline,
  error = StudioDarkError,
)

private val LightColorScheme = lightColorScheme(
  primary = StudioTerracotta,
  onPrimary = StudioOnTerracotta,
  primaryContainer = StudioTerracottaContainer,
  onPrimaryContainer = StudioOnTerracottaContainer,
  secondary = StudioMoss,
  onSecondary = StudioOnMoss,
  secondaryContainer = StudioMossContainer,
  onSecondaryContainer = StudioOnMossContainer,
  tertiary = StudioSky,
  onTertiary = StudioOnSky,
  tertiaryContainer = StudioSkyContainer,
  onTertiaryContainer = StudioOnSkyContainer,
  background = StudioCreamBg,
  onBackground = StudioInkText,
  surface = StudioParchmentSurface,
  onSurface = StudioInkText,
  surfaceVariant = StudioSurfaceVariant,
  onSurfaceVariant = StudioInkMuted,
  outline = StudioOutline,
  error = StudioError,
)

val StudioShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(22.dp),
)

@Composable
fun GhibliStudioTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
  MaterialTheme(
    colorScheme = colorScheme,
    typography = StudioTypography,
    shapes = StudioShapes,
    content = content,
  )
}
