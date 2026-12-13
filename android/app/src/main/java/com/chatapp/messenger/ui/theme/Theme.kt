package com.chatapp.messenger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* "Ocean" design: blue brand, teal accent, soft neutral surfaces. */

val Brand = Color(0xFF1976F3)
val BrandDark = Color(0xFF0F5FD1)
val BrandLight = Color(0xFF4FA3FF)
val Accent = Color(0xFF00D1B2)
val ReadBlue = Color(0xFF1EB6F0)
val OnlineGreen = Color(0xFF2ED47A)
val Danger = Color(0xFFFF4D6D)

/** Brand gradient used for the send button, FABs, outgoing bubbles and highlights. */
val BrandGradient = Brush.linearGradient(listOf(Brand, BrandLight))
val AccentGradient = Brush.linearGradient(listOf(Brand, Accent))

/** Chat-specific colours that Material's scheme has no slot for. */
@Immutable
data class ChatColors(
  val chatBackground: Color,
  val bubbleIn: Color,
  val bubbleOut: Brush,
  val onBubbleIn: Color,
  val onBubbleOut: Color,
  val mutedOnOut: Color,
  val readOnOut: Color,
  val systemBubble: Color,
  val muted: Color,
  val topBar: Color,
  val onTopBar: Color,
  val divider: Color,
  val chip: Color,
  val searchField: Color,
  val dark: Boolean,
)

private val LightChat = ChatColors(
  chatBackground = Color(0xFFF1F5FA),
  bubbleIn = Color.White,
  bubbleOut = Brush.linearGradient(listOf(Color(0xFF1976F3), Color(0xFF4FA3FF))),
  onBubbleIn = Color(0xFF121C2E),
  onBubbleOut = Color.White,
  mutedOnOut = Color.White.copy(alpha = 0.78f),
  readOnOut = Color(0xFFB8F5E9),
  systemBubble = Color(0xFFE3EEFB),
  muted = Color(0xFF667389),
  topBar = Color.White,
  onTopBar = Color(0xFF121C2E),
  divider = Color(0xFFE8EEF5),
  chip = Color(0xFFE8F1FD),
  searchField = Color(0xFFF1F0F7),
  dark = false,
)

private val DarkChat = ChatColors(
  chatBackground = Color(0xFF0B1220),
  bubbleIn = Color(0xFF1A2535),
  bubbleOut = Brush.linearGradient(listOf(Color(0xFF1565D8), Color(0xFF3D95FF))),
  onBubbleIn = Color(0xFFE8EEF6),
  onBubbleOut = Color.White,
  mutedOnOut = Color.White.copy(alpha = 0.72f),
  readOnOut = Color(0xFF9AF0DF),
  systemBubble = Color(0xFF152033),
  muted = Color(0xFF8A97AD),
  topBar = Color(0xFF101A2B),
  onTopBar = Color(0xFFE8EEF6),
  divider = Color(0xFF1E2A3F),
  chip = Color(0xFF16263F),
  searchField = Color(0xFF172134),
  dark = true,
)

val LocalChatColors = staticCompositionLocalOf { LightChat }

private val LightScheme = lightColorScheme(
  primary = Brand,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFDCEBFF),
  onPrimaryContainer = Color(0xFF0A2A5C),
  secondary = Accent,
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFDCEBFF),
  onSecondaryContainer = Color(0xFF0A2A5C),
  background = Color(0xFFF7FAFD),
  onBackground = Color(0xFF121C2E),
  surface = Color(0xFFF7FAFD),
  onSurface = Color(0xFF121C2E),
  surfaceVariant = Color(0xFFEBF1F8),
  onSurfaceVariant = Color(0xFF4F5D73),
  surfaceContainer = Color.White,
  surfaceContainerLow = Color(0xFFF3F7FB),
  surfaceContainerHigh = Color.White,
  surfaceContainerHighest = Color(0xFFEBF1F8),
  outline = Color(0xFFD3DCE8),
  outlineVariant = Color(0xFFE4EAF2),
  error = Danger,
)

private val DarkScheme = darkColorScheme(
  primary = BrandLight,
  onPrimary = Color.White,
  primaryContainer = Color(0xFF12418F),
  onPrimaryContainer = Color(0xFFDCEBFF),
  secondary = Accent,
  onSecondary = Color(0xFF00222E),
  secondaryContainer = Color(0xFF1A2C4A),
  onSecondaryContainer = Color(0xFFDCEBFF),
  background = Color(0xFF0B1220),
  onBackground = Color(0xFFE8EEF6),
  surface = Color(0xFF0B1220),
  onSurface = Color(0xFFE8EEF6),
  surfaceVariant = Color(0xFF172134),
  onSurfaceVariant = Color(0xFFAEBACB),
  surfaceContainer = Color(0xFF121C2E),
  surfaceContainerLow = Color(0xFF101828),
  surfaceContainerHigh = Color(0xFF1A2538),
  surfaceContainerHighest = Color(0xFF223048),
  outline = Color(0xFF2F3F58),
  outlineVariant = Color(0xFF22304A),
  error = Danger,
)

private val AppShapes = Shapes(
  extraSmall = RoundedCornerShape(8.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(18.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(32.dp),
)

private val base = Typography()
private val AppTypography = base.copy(
  headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
  headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
  headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
  titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
  titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
  labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

/** Large screen headline used by the home tabs. */
val ScreenTitle = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp)

/** themeMode: "system", "light" or "dark". */
@Composable
fun ChatTheme(themeMode: String = "system", content: @Composable () -> Unit) {
  val dark = when (themeMode) {
    "light" -> false
    "dark" -> true
    else -> isSystemInDarkTheme()
  }
  androidx.compose.runtime.CompositionLocalProvider(LocalChatColors provides if (dark) DarkChat else LightChat) {
    MaterialTheme(
      colorScheme = if (dark) DarkScheme else LightScheme,
      shapes = AppShapes,
      typography = AppTypography,
      content = content,
    )
  }
}
