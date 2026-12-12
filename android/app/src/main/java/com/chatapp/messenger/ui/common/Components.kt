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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val avatarColors = listOf(
  0xFF6366F1, 0xFF0EA5E9, 0xFFEC4899, 0xFFF59E0B, 0xFF8B5CF6, 0xFF14B8A6, 0xFFEF4444, 0xFF22C55E,
).map { Color(it) }

@Composable
fun Avatar(url: String?, name: String, size: Dp, modifier: Modifier = Modifier, group: Boolean = false) {
  Box(modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
    if (!url.isNullOrBlank()) {
      AsyncImage(model = url, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
    } else {
      val bg = if (name.isBlank()) Color(0xFF8696A0) else avatarColors[(name.hashCode() and 0x7fffffff) % avatarColors.size]
      val base = if (group) Color(0xFF64748B) else bg
      Box(
        Modifier.size(size).background(
          androidx.compose.ui.graphics.Brush.linearGradient(listOf(base, androidx.compose.ui.graphics.lerp(base, Color.White, 0.28f)))
        ),
        contentAlignment = Alignment.Center,
      ) {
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
fun Ticks(state: Delivery, modifier: Modifier = Modifier, tint: Color = LocalChatColors.current.muted) {
  val size = Modifier.size(16.dp)
  when (state) {
    Delivery.Pending -> Icon(Icons.Default.AccessTime, "Sending", tint = tint, modifier = modifier.then(Modifier.size(13.dp)))
    Delivery.Sent -> Icon(Icons.Default.Done, "Sent", tint = tint, modifier = modifier.then(size))
    Delivery.Delivered -> Icon(Icons.Default.DoneAll, "Delivered", tint = tint, modifier = modifier.then(size))
    Delivery.Read -> Icon(Icons.Default.DoneAll, "Read", tint = ReadBlue, modifier = modifier.then(size))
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
