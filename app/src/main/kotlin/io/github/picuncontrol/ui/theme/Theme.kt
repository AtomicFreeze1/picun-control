package io.github.picuncontrol.ui.theme

import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

val LocalGlassColors = staticCompositionLocalOf { LightGlass }

/** False when the user switched animations off in the system developer/accessibility settings. */
val LocalAnimationsEnabled = staticCompositionLocalOf { true }

object Glass {
  val colors: GlassColors
    @Composable get() = LocalGlassColors.current
}

private fun schemeFor(g: GlassColors) = if (g.isDark) {
  darkColorScheme(
    primary = g.blue,
    onPrimary = Color.White,
    primaryContainer = g.blue.copy(alpha = 0.22f),
    onPrimaryContainer = g.textPrimary,
    secondary = g.indigo,
    secondaryContainer = g.fillStrong,
    onSecondaryContainer = g.textPrimary,
    tertiary = g.teal,
    background = g.backgroundTop,
    onBackground = g.textPrimary,
    surface = g.dialog,
    onSurface = g.textPrimary,
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = g.textSecondary,
    surfaceContainer = g.dialog,
    surfaceContainerHigh = g.dialog,
    surfaceContainerHighest = Color(0xFF2C2C2E),
    outline = g.separator,
    outlineVariant = g.separator,
    error = g.red,
    onError = Color.White,
    errorContainer = g.red.copy(alpha = 0.2f),
    onErrorContainer = g.textPrimary,
    inverseSurface = Color(0xFFF2F2F7),
    inverseOnSurface = Color.Black,
  )
} else {
  lightColorScheme(
    primary = g.blue,
    onPrimary = Color.White,
    primaryContainer = g.blue.copy(alpha = 0.14f),
    onPrimaryContainer = g.textPrimary,
    secondary = g.indigo,
    secondaryContainer = g.fillStrong,
    onSecondaryContainer = g.textPrimary,
    tertiary = g.teal,
    background = g.backgroundTop,
    onBackground = g.textPrimary,
    surface = g.dialog,
    onSurface = g.textPrimary,
    surfaceVariant = Color(0xFFE5E5EA),
    onSurfaceVariant = g.textSecondary,
    surfaceContainer = g.dialog,
    surfaceContainerHigh = g.dialog,
    surfaceContainerHighest = Color(0xFFE5E5EA),
    outline = g.separator,
    outlineVariant = g.separator,
    error = g.red,
    onError = Color.White,
    errorContainer = g.red.copy(alpha = 0.14f),
    onErrorContainer = g.textPrimary,
    inverseSurface = Color(0xFF1C1C1E),
    inverseOnSurface = Color.White,
  )
}

private val GlassShapes = Shapes(
  extraSmall = RoundedCornerShape(10.dp),
  small = RoundedCornerShape(14.dp),
  medium = RoundedCornerShape(20.dp),
  large = RoundedCornerShape(26.dp),
  extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun PicunControlTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val glass = if (darkTheme) DarkGlass else LightGlass
  val context = LocalContext.current
  val animations = remember(context) {
    runCatching {
      Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }.getOrDefault(true)
  }
  val scheme = remember(glass) { schemeFor(glass) }
  CompositionLocalProvider(
    LocalGlassColors provides glass,
    LocalAnimationsEnabled provides animations,
  ) {
    MaterialTheme(
      colorScheme = scheme,
      typography = Typography,
      shapes = GlassShapes,
      content = content,
    )
  }
}
