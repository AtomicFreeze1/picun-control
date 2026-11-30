package io.github.picuncontrol.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Colours of the "liquid glass" look: system-style accent colours, translucent
 * fills for glass surfaces, and the soft colour fields drawn behind them.
 */
@Immutable
data class GlassColors(
  val isDark: Boolean,
  // Backdrop
  val backgroundTop: Color,
  val backgroundBottom: Color,
  val blobs: List<Color>,
  // Glass surfaces
  val glassTop: Color,
  val glassBottom: Color,
  val glassBar: Color,
  val glassBarFallback: Color,
  val strokeHighlight: Color,
  val strokeShade: Color,
  val sheen: Color,
  val dialog: Color,
  // Controls
  val fill: Color,
  val fillStrong: Color,
  val segmentThumb: Color,
  val thumb: Color,
  val separator: Color,
  // Text
  val textPrimary: Color,
  val textSecondary: Color,
  val textTertiary: Color,
  // Accents
  val blue: Color,
  val green: Color,
  val orange: Color,
  val red: Color,
  val indigo: Color,
  val purple: Color,
  val pink: Color,
  val teal: Color,
  val yellow: Color,
  val mint: Color,
) {
  val accent: Color get() = blue
}

val LightGlass = GlassColors(
  isDark = false,
  backgroundTop = Color(0xFFE8EEF9),
  backgroundBottom = Color(0xFFF6EEF4),
  blobs = listOf(
    Color(0x997FB0FF),
    Color(0x80C69BFF),
    Color(0x7378E0D2),
    Color(0x66FFB0C6),
  ),
  glassTop = Color(0xA6FFFFFF),
  glassBottom = Color(0x80FFFFFF),
  glassBar = Color(0xB3F7F8FC),
  glassBarFallback = Color(0xE6F7F8FC),
  strokeHighlight = Color(0xF2FFFFFF),
  strokeShade = Color(0x14000000),
  sheen = Color(0x59FFFFFF),
  dialog = Color(0xFFF7F7FA),
  fill = Color(0x1F767680),
  fillStrong = Color(0x33767680),
  segmentThumb = Color(0xFFFFFFFF),
  thumb = Color(0xFFFFFFFF),
  separator = Color(0x1F3C3C43),
  textPrimary = Color(0xF0000000),
  textSecondary = Color(0x993C3C43),
  textTertiary = Color(0x593C3C43),
  blue = Color(0xFF007AFF),
  green = Color(0xFF34C759),
  orange = Color(0xFFFF9500),
  red = Color(0xFFFF3B30),
  indigo = Color(0xFF5856D6),
  purple = Color(0xFFAF52DE),
  pink = Color(0xFFFF2D55),
  teal = Color(0xFF30B0C7),
  yellow = Color(0xFFFFCC00),
  mint = Color(0xFF00C7BE),
)

val DarkGlass = GlassColors(
  isDark = true,
  backgroundTop = Color(0xFF05070D),
  backgroundBottom = Color(0xFF0B0F1D),
  blobs = listOf(
    Color(0x8C1E50DC),
    Color(0x737A2BD9),
    Color(0x590E8C8C),
    Color(0x4DC2185B),
  ),
  glassTop = Color(0x24FFFFFF),
  glassBottom = Color(0x10FFFFFF),
  glassBar = Color(0xA6101218),
  glassBarFallback = Color(0xEB101218),
  strokeHighlight = Color(0x40FFFFFF),
  strokeShade = Color(0x0AFFFFFF),
  sheen = Color(0x14FFFFFF),
  dialog = Color(0xFF1C1C1F),
  fill = Color(0x3D767680),
  fillStrong = Color(0x5C767680),
  segmentThumb = Color(0xFF636366),
  thumb = Color(0xFFFFFFFF),
  separator = Color(0x33FFFFFF),
  textPrimary = Color(0xFFFFFFFF),
  textSecondary = Color(0x99EBEBF5),
  textTertiary = Color(0x4DEBEBF5),
  blue = Color(0xFF0A84FF),
  green = Color(0xFF30D158),
  orange = Color(0xFFFF9F0A),
  red = Color(0xFFFF453A),
  indigo = Color(0xFF5E5CE6),
  purple = Color(0xFFBF5AF2),
  pink = Color(0xFFFF375F),
  teal = Color(0xFF40C8E0),
  yellow = Color(0xFFFFD60A),
  mint = Color(0xFF63E6E2),
)
