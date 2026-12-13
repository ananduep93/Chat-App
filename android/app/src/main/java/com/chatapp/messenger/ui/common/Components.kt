package com.chatapp.messenger.ui.common

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.chatapp.messenger.data.Chat
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.User
import com.chatapp.messenger.ui.theme.LocalChatColors
import com.chatapp.messenger.ui.theme.ReadBlue
import com.chatapp.messenger.ui.theme.Brand
import com.chatapp.messenger.ui.theme.BrandGradient
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val avatarGradients = listOf(
  0xFF1976F3 to 0xFF7DBBFF, 0xFF00B4DB to 0xFF0083B0, 0xFFFF5E9C to 0xFFFF9A8B, 0xFFF7971E to 0xFFFFD200,
  0xFF11998E to 0xFF38EF7D, 0xFFFC466B to 0xFF3F5EFB, 0xFF8E2DE2 to 0xFF4A00E0, 0xFF00D1B2 to 0xFF1976F3,
).map { (a, b) -> Brush.linearGradient(listOf(Color(a), Color(b))) }
private val groupGradient = Brush.linearGradient(listOf(Color(0xFF7F7FD5), Color(0xFF86A8E7)))

@Composable
fun Avatar(url: String?, name: String, size: Dp, modifier: Modifier = Modifier, group: Boolean = false) {
  Box(modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
    if (!url.isNullOrBlank()) {
      AsyncImage(model = url, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
    } else {
      val bg = if (name.isBlank()) groupGradient else avatarGradients[(name.hashCode() and 0x7fffffff) % avatarGradients.size]
      Box(Modifier.size(size).background(if (group) groupGradient else bg), contentAlignment = Alignment.Center) {
        val letters = name.split(" ").filter { it.isNotBlank() && it[0].isLetter() }.take(2).joinToString("") { it.take(1).uppercase() }
        if (group || letters.isEmpty()) {
          Icon(if (group) Icons.Default.Group else Icons.Default.Person, null, tint = Color.White, modifier = Modifier.size(size * 0.6f))
        } else {
          Text(letters, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.4f).sp)
        }
      }
    }
  }
}

@Composable
fun ChatAvatar(chat: Chat, users: Map<String, User>, size: Dp, modifier: Modifier = Modifier) {
  if (chat.isGroup) Avatar(chat.photoUrl, chat.name, size, modifier, group = chat.photoUrl.isBlank())
  else {
    val u = users[chat.other(Repo.uid)]
    Avatar(u?.photoUrl, ContactBook.displayName(u), size, modifier)
  }
}

fun chatTitle(chat: Chat, users: Map<String, User>): String =
  if (chat.isGroup) chat.name else ContactBook.displayName(users[chat.other(Repo.uid)]).let { if (it == "Unknown") "…" else it }

enum class Delivery { Pending, Sent, Delivered, Read }

@Composable
fun Ticks(state: Delivery, modifier: Modifier = Modifier, tint: Color = LocalChatColors.current.muted, readTint: Color = ReadBlue) {
  val size = Modifier.size(16.dp)
  when (state) {
    Delivery.Pending -> Icon(Icons.Default.AccessTime, "Sending", tint = tint, modifier = modifier.then(Modifier.size(13.dp)))
    Delivery.Sent -> Icon(Icons.Default.Done, "Sent", tint = tint, modifier = modifier.then(size))
    Delivery.Delivered -> Icon(Icons.Default.DoneAll, "Delivered", tint = tint, modifier = modifier.then(size))
    Delivery.Read -> Icon(Icons.Default.DoneAll, "Read", tint = readTint, modifier = modifier.then(size))
  }
}

/** Ticks for my message, from the per-member delivered/read watermarks stored on the chat. */
fun deliveryOf(chat: Chat, createdAt: Long, pending: Boolean): Delivery {
  if (pending) return Delivery.Pending
  val others = chat.members.filter { it != Repo.uid }
  if (others.isEmpty()) return Delivery.Read
  if (others.all { (chat.read[it] ?: 0) >= createdAt }) return Delivery.Read
  if (others.all { (chat.delivered[it] ?: 0) >= createdAt }) return Delivery.Delivered
  return Delivery.Sent
}

// ---------- time formatting ----------

fun timeOf(context: Context, ms: Long): String = DateFormat.getTimeFormat(context).format(Date(ms))

private fun dayStart(ms: Long) = Calendar.getInstance().apply {
  timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis

fun sameDay(a: Long, b: Long) = dayStart(a) == dayStart(b)

fun dayLabel(ms: Long): String {
  val today = dayStart(System.currentTimeMillis())
  val d = dayStart(ms)
  return when {
    d == today -> "Today"
    today - d <= 86_400_000L + 3_600_000L && today > d -> "Yesterday"
    today - d < 6 * 86_400_000L -> SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(ms))
    else -> java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(Date(ms))
  }
}

fun listTime(context: Context, ms: Long): String = when {
  ms <= 0 -> ""
  sameDay(ms, System.currentTimeMillis()) -> timeOf(context, ms)
  else -> dayLabel(ms).let { if (it.length > 10) java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(Date(ms)) else it }
}

fun lastSeenText(context: Context, user: User?): String {
  if (user == null) return ""
  if (user.isOnlineNow()) return "online"
  if (!user.showLastSeen || user.lastSeen <= 0) return ""
  val label = dayLabel(user.lastSeen)
  val day = when (label) { "Today" -> "today"; "Yesterday" -> "yesterday"; else -> label }
  return "last seen $day at ${timeOf(context, user.lastSeen)}"
}

fun formatDuration(ms: Long): String {
  val s = (ms / 1000).coerceAtLeast(0)
  return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

fun formatSize(bytes: Long): String = when {
  bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1048576.0)
  bytes >= 1024 -> "%d kB".format(bytes / 1024)
  else -> "$bytes B"
}

@Composable
fun rememberContext(): Context = LocalContext.current

// ---------- swipe gestures ----------

/** One side of a [SwipeRow]: what to show while dragging and what happens past the threshold. */
class SwipeSpec(val icon: androidx.compose.ui.graphics.vector.ImageVector, val label: String, val color: Color, val action: () -> Unit)

/**
 * Row that can be dragged sideways to trigger an action (swipe to reply / archive / pin).
 * [start] is revealed when dragging right, [end] when dragging left. The row springs back afterwards.
 */
@Composable
fun SwipeRow(
  modifier: Modifier = Modifier,
  start: SwipeSpec? = null,
  end: SwipeSpec? = null,
  threshold: Dp = 72.dp,
  fullBackground: Boolean = false,
  content: @Composable () -> Unit,
) {
  val scope = androidx.compose.runtime.rememberCoroutineScope()
  val offset = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
  val density = androidx.compose.ui.platform.LocalDensity.current
  val limit = with(density) { threshold.toPx() }
  val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
  val startState = androidx.compose.runtime.rememberUpdatedState(start)
  val endState = androidx.compose.runtime.rememberUpdatedState(end)
  var armed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

  Box(modifier) {
    val v = offset.value
    val spec = if (v > 0) start else if (v < 0) end else null
    if (spec != null) {
      val progress = (kotlin.math.abs(v) / limit).coerceIn(0f, 1f)
      Box(
        Modifier.matchParentSize()
          .then(if (fullBackground) Modifier.background(spec.color.copy(alpha = 0.18f + 0.6f * progress)) else Modifier)
          .padding(horizontal = 22.dp),
        contentAlignment = if (v > 0) Alignment.CenterStart else Alignment.CenterEnd,
      ) {
        Box(
          Modifier.size(36.dp).graphicsLayerScale(0.6f + 0.4f * progress).clip(CircleShape)
            .background(if (fullBackground) Color.White.copy(alpha = 0.25f) else spec.color.copy(alpha = 0.15f + 0.85f * progress)),
          contentAlignment = Alignment.Center,
        ) { Icon(spec.icon, spec.label, tint = Color.White, modifier = Modifier.size(20.dp)) }
      }
    }
    Box(
      Modifier
        .offset { androidx.compose.ui.unit.IntOffset(offset.value.toInt(), 0) }
        .pointerInput(Unit) {
          detectHorizontalDragGestures(
            onDragEnd = {
              val value = offset.value
              val s = if (value > 0) startState.value else endState.value
              if (kotlin.math.abs(value) >= limit) s?.action?.invoke()
              armed = false
              scope.launch { offset.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.7f)) }
            },
            onDragCancel = { armed = false; scope.launch { offset.animateTo(0f) } },
          ) { change, drag ->
            val next = offset.value + drag
            val allowed = when {
              next > 0 && startState.value == null -> 0f
              next < 0 && endState.value == null -> 0f
              else -> next.coerceIn(-limit * 1.6f, limit * 1.6f)
            }
            if (allowed != offset.value) change.consume()
            val nowArmed = kotlin.math.abs(allowed) >= limit
            if (nowArmed && !armed) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            armed = nowArmed
            scope.launch { offset.snapTo(allowed) }
          }
        },
    ) { content() }
  }
}

private fun Modifier.graphicsLayerScale(scale: Float) = this.graphicsLayer(scaleX = scale, scaleY = scale)

/** Circular button filled with the brand gradient. */
@Composable
fun GradientCircleButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  description: String,
  modifier: Modifier = Modifier,
  size: Dp = 50.dp,
  onClick: () -> Unit,
) {
  Box(
    modifier.size(size).shadow(6.dp, CircleShape, ambientColor = Brand, spotColor = Brand).clip(CircleShape)
      .background(BrandGradient).clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) { Icon(icon, description, tint = Color.White) }
}

/** Small rounded counter badge in the brand colour. */
@Composable
fun CountBadge(count: Int, muted: Boolean = false, modifier: Modifier = Modifier) {
  Box(
    modifier.clip(CircleShape)
      .background(if (muted) Brush.linearGradient(listOf(LocalChatColors.current.muted, LocalChatColors.current.muted)) else BrandGradient)
      .padding(horizontal = 7.dp, vertical = 2.dp),
    contentAlignment = Alignment.Center,
  ) { Text(if (count > 99) "99+" else "$count", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}
