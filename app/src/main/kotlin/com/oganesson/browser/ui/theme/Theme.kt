package com.oganesson.browser.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class ThemeMode {
  SYSTEM,
  LIGHT,
  DARK,
}

private val OganessonLightColorScheme = lightColorScheme(
  primary = OgLightPrimary,
  onPrimary = OgLightOnPrimary,
  primaryContainer = OgLightPrimaryContainer,
  onPrimaryContainer = OgLightOnPrimaryContainer,
  secondary = OgLightSecondary,
  onSecondary = OgLightOnSecondary,
  secondaryContainer = OgLightSecondaryContainer,
  onSecondaryContainer = OgLightOnSecondaryContainer,
  tertiary = OgLightTertiary,
  onTertiary = OgLightOnTertiary,
  tertiaryContainer = OgLightTertiaryContainer,
  onTertiaryContainer = OgLightOnTertiaryContainer,
  background = OgLightBackground,
  onBackground = OgLightOnBackground,
  surface = OgLightSurface,
  onSurface = OgLightOnSurface,
  surfaceVariant = OgLightSurfaceVariant,
  onSurfaceVariant = OgLightOnSurfaceVariant,
  surfaceContainerLowest = OgLightSurfaceContainerLowest,
  surfaceContainerLow = OgLightSurfaceContainerLow,
  surfaceContainer = OgLightSurfaceContainer,
  surfaceContainerHigh = OgLightSurfaceContainerHigh,
  outline = OgLightOutline,
  outlineVariant = OgLightOutlineVariant,
)

private val OganessonDarkColorScheme = darkColorScheme(
  primary = OgDarkPrimary,
  onPrimary = OgDarkOnPrimary,
  primaryContainer = OgDarkPrimaryContainer,
  onPrimaryContainer = OgDarkOnPrimaryContainer,
  secondary = OgDarkSecondary,
  onSecondary = OgDarkOnSecondary,
  secondaryContainer = OgDarkSecondaryContainer,
  onSecondaryContainer = OgDarkOnSecondaryContainer,
  tertiary = OgDarkTertiary,
  onTertiary = OgDarkOnTertiary,
  tertiaryContainer = OgDarkTertiaryContainer,
  onTertiaryContainer = OgDarkOnTertiaryContainer,
  background = OgDarkBackground,
  onBackground = OgDarkOnBackground,
  surface = OgDarkSurface,
  onSurface = OgDarkOnSurface,
  surfaceVariant = OgDarkSurfaceVariant,
  onSurfaceVariant = OgDarkOnSurfaceVariant,
  surfaceContainerLowest = OgDarkSurfaceContainerLowest,
  surfaceContainerLow = OgDarkSurfaceContainerLow,
  surfaceContainer = OgDarkSurfaceContainer,
  surfaceContainerHigh = OgDarkSurfaceContainerHigh,
  outline = OgDarkOutline,
  outlineVariant = OgDarkOutlineVariant,
)

private val IncognitoColorScheme = darkColorScheme(
  primary = OgIncognitoPrimary,
  onPrimary = OgIncognitoBackground,
  primaryContainer = OgIncognitoPrimaryContainer,
  onPrimaryContainer = OgDarkOnSurface,
  secondary = OgDarkSecondary,
  onSecondary = OgDarkOnSecondary,
  secondaryContainer = OgIncognitoSurfaceContainerHigh,
  onSecondaryContainer = OgDarkOnSurface,
  tertiary = OgDarkTertiary,
  onTertiary = OgDarkOnTertiary,
  tertiaryContainer = TorPurpleContainer,
  onTertiaryContainer = OgDarkOnTertiaryContainer,
  background = OgIncognitoBackground,
  onBackground = OgDarkOnBackground,
  surface = OgIncognitoSurface,
  onSurface = OgDarkOnSurface,
  surfaceVariant = OgIncognitoSurfaceContainerHigh,
  onSurfaceVariant = OgDarkOnSurfaceVariant,
  surfaceContainerLowest = OgDarkSurfaceContainerLowest,
  surfaceContainerLow = OgIncognitoSurfaceContainer,
  surfaceContainer = OgIncognitoSurfaceContainer,
  surfaceContainerHigh = OgIncognitoSurfaceContainerHigh,
  outline = OgDarkOutline,
  outlineVariant = OgDarkOutlineVariant,
)

@Composable
fun OganessonTheme(
  themeMode: ThemeMode = ThemeMode.SYSTEM,
  dynamicColor: Boolean = false,
  isIncognito: Boolean = false,
  content: @Composable () -> Unit,
) {
  val useDark = when (themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
  }

  val effectiveDark = isIncognito || useDark

  val colorScheme = when {
    isIncognito -> IncognitoColorScheme
    dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      val context = LocalContext.current
      if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    }
    useDark -> OganessonDarkColorScheme
    else -> OganessonLightColorScheme
  }

  val view = LocalView.current
  if (!view.isInEditMode) {
    SideEffect {
      val window = (view.context as? Activity)?.window ?: return@SideEffect
      val controller = WindowCompat.getInsetsController(window, view)
      controller.isAppearanceLightStatusBars = !effectiveDark
      controller.isAppearanceLightNavigationBars = !effectiveDark
    }
  }

  MaterialTheme(
    colorScheme = colorScheme,
    typography = OganessonTypography,
    content = content,
  )
}
