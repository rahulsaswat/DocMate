package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object DocuMateTokens {
  val ScreenPadding = 16.dp
  val CardCornerRadius = 14.dp
  val HeaderCornerRadius = 20.dp
  val BorderWidth = 1.dp
  val ItemSpacing = 12.dp
  val SectionSpacing = 20.dp

  @Composable
  fun activeNavTint(): Color =
    if (LocalDocuMateIsDark.current) ActiveNavRedDark else PrimaryRed
}

val LocalDocuMateIsDark = staticCompositionLocalOf { false }

private val LightColorScheme =
  lightColorScheme(
    primary = PrimaryRed,
    onPrimary = Color.White,
    primaryContainer = LightRed,
    onPrimaryContainer = DarkRed,
    secondary = DarkRed,
    onSecondary = Color.White,
    secondaryContainer = LightRed,
    onSecondaryContainer = DarkRed,
    background = BackgroundWhite,
    onBackground = TextPrimaryLight,
    surface = BackgroundWhite,
    onSurface = TextPrimaryLight,
    surfaceVariant = SurfaceSecondaryLight,
    surfaceContainerLow = SurfaceSecondaryLight,
    surfaceContainer = SurfaceSecondaryLight,
    onSurfaceVariant = TextSecondaryLight,
    outline = HairlineBorderLight,
    outlineVariant = HairlineBorderLight,
    error = DarkRed,
    onError = Color.White,
  )

private val DarkColorScheme =
  darkColorScheme(
    primary = PrimaryRedDark,
    onPrimary = Color.White,
    primaryContainer = DarkRedContainer,
    onPrimaryContainer = OnLightRedDark,
    secondary = PrimaryRedDark,
    onSecondary = Color.White,
    secondaryContainer = DarkRedContainer,
    onSecondaryContainer = OnLightRedDark,
    background = BackgroundDark,
    onBackground = TextPrimaryDark,
    surface = BackgroundDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SurfaceSecondaryDark,
    surfaceContainerLow = SurfaceSecondaryDark,
    surfaceContainer = SurfaceSecondaryDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = HairlineBorderDark,
    outlineVariant = HairlineBorderDark,
    error = Color(0xFFEF5350),
    onError = Color.White,
  )

val DocuMateShapes =
  Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
    large = RoundedCornerShape(DocuMateTokens.CardCornerRadius),
  )

@Composable
fun DocuMateTheme(
  darkTheme: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

  CompositionLocalProvider(LocalDocuMateIsDark provides darkTheme) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = Typography,
      shapes = DocuMateShapes,
      content = content,
    )
  }
}
