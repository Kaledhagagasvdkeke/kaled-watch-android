package org.dpdns.kaledhagag1.cinema.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

private val CinemaDarkScheme = darkColorScheme(
  primary = GoldPrimary,
  onPrimary = GoldInk,
  primaryContainer = Color(0xFF33270B),
  onPrimaryContainer = GoldStrong,
  secondary = SubTeal,
  onSecondary = ObsidianBg,
  tertiary = DubRed,
  background = ObsidianBg,
  onBackground = TextPrimary,
  surface = ObsidianSurface,
  onSurface = TextPrimary,
  surfaceVariant = ObsidianSurfaceHigh,
  onSurfaceVariant = TextMuted,
  outline = BorderSubtle,
  outlineVariant = BorderGold,
)

@Composable
fun CinemaTheme(content: @Composable () -> Unit) {
  CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
    MaterialTheme(
      colorScheme = CinemaDarkScheme,
      typography = CinemaTypography,
      content = content,
    )
  }
}
