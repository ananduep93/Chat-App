package com.chatapp.messenger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val Brand = Color(0xFF00A884)
val BrandDark = Color(0xFF008069)
val ReadBlue = Color(0xFF53BDEB)
val OnlineGreen = Color(0xFF25D366)

/** Chat-specific colours that Material's scheme has no slot for. */
@Immutable
data class ChatColors(
  val chatBackground: Color,
  val bubbleIn: Color,
  val bubbleOut: Color,
  val systemBubble: Color,
  val muted: Color,
  val topBar: Color,
  val onTopBar: Color,
  val divider: Color,
)

private val LightChat = ChatColors(
  chatBackground = Color(0xFFEFEAE2),
  bubbleIn = Color.White,
  bubbleOut = Color(0xFFD9FDD3),
  systemBubble = Color(0xFFFFEECD),
  muted = Color(0xFF667781),
  topBar = Color.White,
  onTopBar = Color(0xFF111B21),
  divider = Color(0xFFE9EDEF),
)

private val DarkChat = ChatColors(
  chatBackground = Color(0xFF0B141A),
  bubbleIn = Color(0xFF202C33),
  bubbleOut = Color(0xFF005C4B),
  systemBubble = Color(0xFF182229),
  muted = Color(0xFF8696A0),
  topBar = Color(0xFF0B141A),
  onTopBar = Color(0xFFE9EDEF),
  divider = Color(0xFF222D34),
)

val LocalChatColors = staticCompositionLocalOf { LightChat }

private val LightScheme = lightColorScheme(
  primary = Brand,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFD9FDD3),
  onPrimaryContainer = Color(0xFF0B3D2E),
  secondary = BrandDark,
  background = Color.White,
  surface = Color.White,
  onSurface = Color(0xFF111B21),
  surfaceVariant = Color(0xFFF0F2F5),
  onSurfaceVariant = Color(0xFF54656F),
  surfaceContainer = Color(0xFFF7F8FA),
  outline = Color(0xFFD1D7DB),
)

private val DarkScheme = darkColorScheme(
  primary = Brand,
  onPrimary = Color(0xFF0B141A),
  primaryContainer = Color(0xFF005C4B),
  onPrimaryContainer = Color(0xFFE9EDEF),
  secondary = Brand,
  background = Color(0xFF0B141A),
  surface = Color(0xFF0B141A),
  onSurface = Color(0xFFE9EDEF),
  surfaceVariant = Color(0xFF202C33),
  onSurfaceVariant = Color(0xFFAEBAC1),
  surfaceContainer = Color(0xFF111B21),
  outline = Color(0xFF2A3942),
)

/** themeMode: "system", "light" or "dark". */
@Composable
fun ChatTheme(themeMode: String = "system", content: @Composable () -> Unit) {
  val dark = when (themeMode) {
    "light" -> false
    "dark" -> true
    else -> isSystemInDarkTheme()
  }
  androidx.compose.runtime.CompositionLocalProvider(LocalChatColors provides if (dark) DarkChat else LightChat) {
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
  }
}
