package com.chatapp.messenger.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One accent the user can pick in Settings > Appearance. */
@Immutable
data class Accent(val key: String, val label: String, val light: Color, val dark: Color, val second: Color)

val Accents = listOf(
  Accent("violet", "Violet", Color(0xFF5B4BDB), Color(0xFF7C6CF2), Color(0xFF9B5DE5)),
  Accent("ocean", "Ocean", Color(0xFF1E6FD9), Color(0xFF4C8FEA), Color(0xFF00B4D8)),
  Accent("teal", "Teal", Color(0xFF00897B), Color(0xFF14A394), Color(0xFF43C59E)),
  Accent("rose", "Rose", Color(0xFFD6336C), Color(0xFFE5578A), Color(0xFFF77F5E)),
  Accent("amber", "Amber", Color(0xFFB45F06), Color(0xFFD9822B), Color(0xFFE9B949)),
)

fun accentOf(key: String): Accent = Accents.firstOrNull { it.key == key } ?: Accents.first()

val ReadBlue = Color(0xFF3FA9F5)
val OnlineGreen = Color(0xFF22C55E)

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
  val accent: Color,
  val accentSecond: Color,
) {
  /** Soft two-colour wash, used for avatars, headers and the send button. */
  val accentBrush: Brush get() = Brush.linearGradient(listOf(accent, accentSecond))
}

private fun lightChat(a: Accent) = ChatColors(
  chatBackground = lerp(Color(0xFFF4F5F9), a.light, 0.04f),
  bubbleIn = Color.White,
  bubbleOut = lerp(a.light, Color.White, 0.84f),
  systemBubble = lerp(a.light, Color.White, 0.9f),
  muted = Color(0xFF6B7280),
  topBar = Color.White,
  onTopBar = Color(0xFF14161C),
  divider = Color(0xFFE8EAF0),
  accent = a.light,
  accentSecond = a.second,
)

private fun darkChat(a: Accent) = ChatColors(
  chatBackground = Color(0xFF0E1116),
  bubbleIn = Color(0xFF1B1F27),
  bubbleOut = lerp(a.dark, Color(0xFF0E1116), 0.62f),
  systemBubble = Color(0xFF1B1F27),
  muted = Color(0xFF98A1B0),
  topBar = Color(0xFF13161C),
  onTopBar = Color(0xFFECEEF3),
  divider = Color(0xFF232833),
  accent = a.dark,
  accentSecond = a.second,
)

val LocalChatColors = staticCompositionLocalOf { lightChat(Accents.first()) }

/** The current accent colour. Kept under its old name so every screen follows the chosen accent. */
val Brand: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary

private fun lightScheme(a: Accent) = lightColorScheme(
  primary = a.light,
  onPrimary = Color.White,
  primaryContainer = lerp(a.light, Color.White, 0.85f),
  onPrimaryContainer = lerp(a.light, Color.Black, 0.55f),
  secondary = a.second,
  onSecondary = Color.White,
  secondaryContainer = lerp(a.light, Color.White, 0.88f),
  onSecondaryContainer = lerp(a.light, Color.Black, 0.5f),
  background = Color.White,
  surface = Color.White,
  onSurface = Color(0xFF14161C),
  surfaceVariant = Color(0xFFF1F2F6),
  onSurfaceVariant = Color(0xFF555B66),
  surfaceContainer = Color(0xFFF6F7FA),
  surfaceContainerHigh = Color(0xFFF0F1F5),
  outline = Color(0xFFD5D8E0),
  outlineVariant = Color(0xFFE8EAF0),
)

private fun darkScheme(a: Accent) = darkColorScheme(
  primary = a.dark,
  onPrimary = Color.White,
  primaryContainer = lerp(a.dark, Color(0xFF0E1116), 0.6f),
  onPrimaryContainer = Color(0xFFECEEF3),
  secondary = a.second,
  onSecondary = Color.White,
  secondaryContainer = lerp(a.dark, Color(0xFF0E1116), 0.7f),
  onSecondaryContainer = Color(0xFFECEEF3),
  background = Color(0xFF0E1116),
  surface = Color(0xFF0E1116),
  onSurface = Color(0xFFECEEF3),
  surfaceVariant = Color(0xFF1B1F27),
  onSurfaceVariant = Color(0xFFB3BAC6),
  surfaceContainer = Color(0xFF13161C),
  surfaceContainerHigh = Color(0xFF1B1F27),
  outline = Color(0xFF2C3240),
  outlineVariant = Color(0xFF232833),
)

private val AppShapes = Shapes(
  extraSmall = RoundedCornerShape(8.dp),
  small = RoundedCornerShape(12.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(32.dp),
)

private val AppType = Typography().run {
  copy(
    headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
  )
}

/** themeMode: "system", "light" or "dark". accent: a key from [Accents]. */
@Composable
fun ChatTheme(themeMode: String = "system", accent: String = "violet", content: @Composable () -> Unit) {
  val dark = when (themeMode) {
    "light" -> false
    "dark" -> true
    else -> isSystemInDarkTheme()
  }
  val a = accentOf(accent)
  CompositionLocalProvider(LocalChatColors provides if (dark) darkChat(a) else lightChat(a)) {
    MaterialTheme(
      colorScheme = if (dark) darkScheme(a) else lightScheme(a),
      shapes = AppShapes,
      typography = AppType,
      content = content,
    )
  }
}
