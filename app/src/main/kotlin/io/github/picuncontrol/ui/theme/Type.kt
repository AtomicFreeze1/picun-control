package io.github.picuncontrol.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
  fontFamily = FontFamily.Default,
  fontWeight = weight,
  fontSize = size.sp,
  lineHeight = line.sp,
  letterSpacing = if (tracking == 0.0) TextUnit.Unspecified else tracking.sp,
)

/**
 * A compact, tight-tracked type ramp in the spirit of system "Large Title /
 * Headline / Body / Footnote" styles, mapped onto the Material 3 slots.
 */
val Typography = Typography(
  displaySmall = style(40, 46, FontWeight.Bold, -0.8),
  headlineLarge = style(34, 41, FontWeight.Bold, -0.6), // large title
  headlineMedium = style(28, 34, FontWeight.Bold, -0.4),
  headlineSmall = style(22, 28, FontWeight.SemiBold, -0.3),
  titleLarge = style(20, 25, FontWeight.SemiBold, -0.2),
  titleMedium = style(17, 22, FontWeight.SemiBold, -0.2), // headline
  titleSmall = style(15, 20, FontWeight.SemiBold, -0.1),
  bodyLarge = style(17, 22, FontWeight.Normal, -0.2), // body
  bodyMedium = style(15, 20, FontWeight.Normal, -0.1), // subheadline
  bodySmall = style(13, 18, FontWeight.Normal), // footnote
  labelLarge = style(15, 20, FontWeight.SemiBold, -0.1),
  labelMedium = style(12, 16, FontWeight.Medium), // caption
  labelSmall = style(11, 13, FontWeight.Medium, 0.1),
)
