package com.chatapp.messenger.ui.chat

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shortcut
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.chatapp.messenger.data.Chat
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.LocalStore
import com.chatapp.messenger.data.Message
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.User
import com.chatapp.messenger.data.VoicePlayer
import com.chatapp.messenger.data.previewOf
import com.chatapp.messenger.ui.common.Ticks
import com.chatapp.messenger.ui.common.deliveryOf
import com.chatapp.messenger.ui.common.formatDuration
import com.chatapp.messenger.ui.common.formatSize
import com.chatapp.messenger.ui.common.timeOf
import com.chatapp.messenger.ui.theme.Brand
import com.chatapp.messenger.ui.theme.LocalChatColors

private val nameColors = listOf(0xFF1976F3, 0xFF0096C7, 0xFFE0457B, 0xFFE58E1A, 0xFF11A37F, 0xFFC2410C, 0xFF7C3AED, 0xFF0F766E).map { Color(it) }
private val urlRegex = Regex("""(https?://[^\s]+[^\s.,:;"')\]])|(www\.[^\s]+[^\s.,:;"')\]])""")
private val emojiOnly = Regex("""^(?:\p{So}|\p{Sk}|\p{Cs}|‍|️|\s){1,16}$""")

fun nameColor(uid: String) = nameColors[(uid.hashCode() and 0x7fffffff) % nameColors.size]

@Composable
fun SystemMessage(text: String, senderName: String) {
  Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
    Text(
      if (senderName.isNotBlank()) "$senderName $text" else text,
      fontSize = 12.5.sp, color = LocalChatColors.current.muted, fontWeight = FontWeight.Medium,
      modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(LocalChatColors.current.systemBubble).padding(horizontal = 14.dp, vertical = 6.dp),
    )
  }
}

@Composable
fun DayChip(label: String) {
  Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
    Text(
      label, fontSize = 12.sp, color = LocalChatColors.current.muted, fontWeight = FontWeight.SemiBold,
      modifier = Modifier.shadow(1.dp, CircleShape).clip(CircleShape).background(LocalChatColors.current.bubbleIn)
        .padding(horizontal = 14.dp, vertical = 5.dp),
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
  m: Message,
  chat: Chat,
  users: Map<String, User>,
  first: Boolean,
  highlight: String,
  selected: Boolean,
  selectionMode: Boolean,
  starred: Boolean,
  focused: Boolean,
  fontScale: Float,
  onClick: () -> Unit,
  onLongPress: () -> Unit,
  onDoubleTap: () -> Unit,
  onQuoteClick: (String) -> Unit,
  onImageClick: (String) -> Unit,
) {
  val mine = m.senderId == Repo.uid
  val colors = LocalChatColors.current
  val context = LocalContext.current
  val big = 20.dp
  val small = 6.dp
  val shape = RoundedCornerShape(
    topStart = if (!mine && first) small else big, topEnd = if (mine && first) small else big,
    bottomStart = if (mine) big else big, bottomEnd = big,
  )
  val content = if (mine) colors.onBubbleOut else colors.onBubbleIn
  val muted = if (mine) colors.mutedOnOut else colors.muted
  val rowBg = when {
    selected -> Brand.copy(alpha = 0.16f)
    focused -> Brand.copy(alpha = 0.10f)
    else -> Color.Transparent
  }

  Row(
    Modifier.fillMaxWidth().background(rowBg)
      .then(if (selectionMode) Modifier.clickable(onClick = onClick) else Modifier)
      .padding(start = if (mine) 52.dp else 10.dp, end = if (mine) 10.dp else 52.dp, top = if (first) 6.dp else 1.5.dp, bottom = if (m.reactions.isNotEmpty()) 16.dp else 1.5.dp),
    horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (selectionMode && !mine) {
      SelectDot(selected); Spacer(Modifier.width(8.dp))
    }
    Box(Modifier.weight(1f, fill = false)) {
      Box(
        Modifier.widthIn(min = 84.dp, max = 320.dp)
          .then(if (!mine) Modifier.shadow(0.6.dp, shape) else Modifier)
          .clip(shape)
          .then(if (mine) Modifier.background(colors.bubbleOut) else Modifier.background(colors.bubbleIn))
          .combinedClickable(onClick = onClick, onLongClick = onLongPress, onDoubleClick = if (selectionMode) null else onDoubleTap),
      ) {
        CompositionLocalProvider(LocalContentColor provides content) {
          Column(Modifier.width(IntrinsicSize.Max).padding(4.dp)) {
            if (chat.isGroup && !mine && first) {
              Text(
                ContactBook.displayName(users[m.senderId]), color = nameColor(m.senderId), fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 3.dp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
              )
            }
            if (m.forwarded && !m.deletedForEveryone) Row(Modifier.padding(start = 8.dp, top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Shortcut, null, tint = muted, modifier = Modifier.size(14.dp))
              Text(" Forwarded", fontSize = 12.sp, fontStyle = FontStyle.Italic, color = muted)
            }
            m.replyTo?.takeIf { !m.deletedForEveryone }?.let { r ->
              Row(
                Modifier.fillMaxWidth().padding(2.dp).clip(RoundedCornerShape(12.dp))
                  .background(if (mine) Color.White.copy(alpha = 0.16f) else Brand.copy(alpha = 0.07f)).clickable { onQuoteClick(r.id) },
              ) {
                Box(Modifier.width(4.dp).height(50.dp).background(if (mine) Color.White else nameColor(r.senderId)))
                Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                  Text(
                    ContactBook.displayName(users[r.senderId]), color = if (mine) Color.White else nameColor(r.senderId),
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                  )
                  Text(previewOf(r.type, stripFormatting(r.text)).ifBlank { "Message" }, fontSize = 13.sp, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
              }
            }
            val meta: @Composable (Color) -> Unit = { tint ->
              Row(verticalAlignment = Alignment.CenterVertically) {
                if (starred) Icon(Icons.Default.Star, "Starred", tint = tint, modifier = Modifier.size(12.dp).padding(end = 2.dp))
                if (m.edited && !m.deletedForEveryone) Text("edited · ", fontSize = 11.sp, color = tint)
                Text(timeOf(context, m.createdAt), fontSize = 11.sp, color = tint)
                if (mine && !m.deletedForEveryone) {
                  Spacer(Modifier.width(3.dp))
                  Ticks(
                    deliveryOf(chat, m.createdAt, m.pending), tint = tint,
                    readTint = if (tint == Color.White) Color(0xFFB8F5E9) else colors.readOnOut,
                  )
                }
              }
            }
            when {
              m.deletedForEveryone -> TextWithMeta(
                AnnotatedString(if (mine) "🚫 You deleted this message" else "🚫 This message was deleted"),
                italic = true, scale = fontScale, muted = muted, meta = meta,
              )
              m.type == "image" -> {
                Box {
                  AsyncImage(
                    m.mediaUrl, "Photo", contentScale = ContentScale.Crop,
                    modifier = Modifier.width(260.dp).heightIn(min = 120.dp, max = 330.dp).clip(RoundedCornerShape(16.dp)).clickable { onImageClick(m.mediaUrl) },
                  )
                  if (m.text.isBlank()) Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    meta(Color.White)
                  }
                }
                if (m.text.isNotBlank()) TextWithMeta(formatMessage(m.text, highlight, mine), scale = fontScale, muted = muted, meta = meta)
              }
              m.type == "voice" -> VoiceContent(m, mine, muted, meta)
              m.type == "document" -> {
                Row(
                  Modifier.fillMaxWidth().padding(2.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (mine) Color.White.copy(alpha = 0.16f) else Brand.copy(alpha = 0.07f))
                    .clickable { com.chatapp.messenger.data.Blobs.open(context, m.mediaUrl, m.fileName, m.mimeType) }
                    .padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(if (mine) Color.White.copy(alpha = 0.22f) else Brand.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                  ) { Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null, tint = if (mine) Color.White else Brand, modifier = Modifier.size(24.dp)) }
                  Spacer(Modifier.width(10.dp))
                  Column(Modifier.weight(1f)) {
                    Text(m.fileName.ifBlank { "Document" }, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(formatSize(m.fileSize) + " · " + m.fileName.substringAfterLast('.', "file").uppercase(), fontSize = 12.sp, color = muted)
                  }
                }
                Box(Modifier.fillMaxWidth().padding(end = 6.dp, bottom = 2.dp, top = 2.dp), contentAlignment = Alignment.CenterEnd) { meta(muted) }
              }
              m.type == "location" -> {
                val open = {
                  runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${m.lat},${m.lng}?q=${m.lat},${m.lng}(Shared location)")))
                  }
                }
                Box(
                  Modifier.width(260.dp).height(140.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFE3E8F4)).clickable { open() },
                  contentAlignment = Alignment.Center,
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.LocationOn, null, tint = Color(0xFFFF4D6D), modifier = Modifier.size(44.dp))
                    Text("%.5f, %.5f".format(m.lat, m.lng), fontSize = 12.sp, color = Color(0xFF3B3F55))
                    Text("Open in Maps", fontSize = 12.sp, color = Brand, fontWeight = FontWeight.SemiBold)
                  }
                  Box(Modifier.align(Alignment.BottomEnd).padding(6.dp)) { meta(Color(0xFF3B3F55)) }
                }
              }
              else -> {
                val bigEmoji = emojiOnly.matches(m.text) && m.text.isNotBlank()
                TextWithMeta(formatMessage(m.text, highlight, mine), big = bigEmoji, scale = fontScale, muted = muted, meta = meta)
              }
            }
          }
        }
      }
      if (m.reactions.isNotEmpty() && !m.deletedForEveryone) {
        val counts = m.reactions.values.groupingBy { it }.eachCount()
        Row(
          Modifier.align(if (mine) Alignment.BottomEnd else Alignment.BottomStart).offset(x = if (mine) (-10).dp else 10.dp, y = 18.dp)
            .shadow(2.dp, CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 7.dp, vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
          counts.entries.take(3).forEach { Text(it.key, fontSize = 13.sp) }
          if (m.reactions.size > 1) Text("${m.reactions.size}", fontSize = 11.sp, color = colors.muted, fontWeight = FontWeight.SemiBold)
        }
      }
    }
    if (selectionMode && mine) {
      Spacer(Modifier.width(8.dp)); SelectDot(selected)
    }
  }
}

@Composable
private fun SelectDot(selected: Boolean) {
  if (selected) Icon(Icons.Default.CheckCircle, "Selected", tint = Brand, modifier = Modifier.size(22.dp))
  else Box(Modifier.size(22.dp).clip(CircleShape).background(LocalChatColors.current.muted.copy(alpha = 0.25f)))
}

/** Text with the time+ticks tucked into the last line's bottom-right corner. */
@Composable
private fun TextWithMeta(
  text: AnnotatedString,
  italic: Boolean = false,
  big: Boolean = false,
  scale: Float = 1f,
  muted: Color,
  meta: @Composable (Color) -> Unit,
) {
  Box(Modifier.padding(start = 8.dp, end = 6.dp, top = 3.dp, bottom = 3.dp)) {
    Text(
      buildAnnotatedString {
        append(text)
        // Invisible spacer that reserves room for the time on the last line.
        withStyle(SpanStyle(color = Color.Transparent, fontSize = 11.sp)) { append(" ".repeat(if (big) 2 else 20)) }
      },
      fontSize = if (big) 38.sp else (15.5f * scale).sp, lineHeight = if (big) 46.sp else (21.5f * scale).sp,
      fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
      color = if (italic) muted else LocalContentColor.current,
      modifier = Modifier.padding(bottom = if (big) 12.dp else 0.dp),
    )
    Box(Modifier.align(Alignment.BottomEnd).offset(y = 3.dp)) { meta(muted) }
  }
}

@Composable
private fun VoiceContent(m: Message, mine: Boolean, muted: Color, meta: @Composable (Color) -> Unit) {
  val st by VoicePlayer.state.collectAsState()
  val active = st.url == m.mediaUrl
  val progress = if (active && st.durationMs > 0) st.positionMs.toFloat() / st.durationMs else 0f
  val accent = if (mine) Color.White else Brand
  Column(Modifier.width(250.dp).padding(start = 2.dp, end = 8.dp, top = 4.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        Modifier.size(42.dp).clip(CircleShape).background(if (mine) Color.White.copy(alpha = 0.22f) else Brand.copy(alpha = 0.12f))
          .clickable { VoicePlayer.toggle(m.mediaUrl) },
        contentAlignment = Alignment.Center,
      ) {
        if (active && !st.playing && st.durationMs == 0) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = accent)
        else Icon(if (active && st.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play", tint = accent, modifier = Modifier.size(26.dp))
      }
      Spacer(Modifier.width(10.dp))
      Waveform(seed = m.id, progress = progress, played = accent, rest = muted.copy(alpha = 0.45f), modifier = Modifier.weight(1f))
    }
    Row(Modifier.fillMaxWidth().padding(start = 52.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(
        formatDuration(if (active && st.positionMs > 0) st.positionMs.toLong() else m.durationMs),
        fontSize = 11.sp, color = muted, modifier = Modifier.weight(1f),
      )
      meta(muted)
    }
  }
}

/** Decorative waveform bars (stable per message) that fill as the voice note plays. */
@Composable
private fun Waveform(seed: String, progress: Float, played: Color, rest: Color, modifier: Modifier = Modifier) {
  val bars = 28
  val heights = androidx.compose.runtime.remember(seed) {
    val rnd = java.util.Random(seed.hashCode().toLong())
    List(bars) { 0.25f + rnd.nextFloat() * 0.75f }
  }
  Row(modifier.height(28.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
    heights.forEachIndexed { i, h ->
      Box(
        Modifier.width(3.dp).height((28 * h).dp).clip(CircleShape)
          .background(if (i.toFloat() / bars < progress) played else rest)
      )
    }
  }
}

// ---------------- rich text ----------------

private data class Fmt(val regex: Regex, val style: SpanStyle)

private val formats = listOf(
  Fmt(Regex("""(?<![\w*])\*(?!\s)([^*\n]+?)(?<!\s)\*(?![\w*])"""), SpanStyle(fontWeight = FontWeight.Bold)),
  Fmt(Regex("""(?<![\w_])_(?!\s)([^_\n]+?)(?<!\s)_(?![\w_])"""), SpanStyle(fontStyle = FontStyle.Italic)),
  Fmt(Regex("""(?<![\w~])~(?!\s)([^~\n]+?)(?<!\s)~(?![\w~])"""), SpanStyle(textDecoration = TextDecoration.LineThrough)),
  Fmt(Regex("""`([^`\n]+)`"""), SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x22888888))),
)

/** Removes the *bold* / _italic_ / ~strike~ / `code` markers, for previews. */
fun stripFormatting(text: String): String {
  var out = text
  formats.forEach { f -> out = f.regex.replace(out) { it.groupValues[1] } }
  return out
}

/** WhatsApp-style formatting, clickable links and search highlighting. */
fun formatMessage(text: String, highlight: String, onBrand: Boolean): AnnotatedString = buildAnnotatedString {
  val linkStyle = TextLinkStyles(
    SpanStyle(color = if (onBrand) Color.White else Color(0xFF4F6BFF), textDecoration = TextDecoration.Underline, fontWeight = FontWeight.Medium)
  )
  fun plain(s: String) {
    if (highlight.isBlank()) { append(s); return }
    var i = 0
    val lower = s.lowercase()
    val q = highlight.lowercase()
    while (true) {
      val j = lower.indexOf(q, i)
      if (j < 0) break
      append(s.substring(i, j))
      withStyle(SpanStyle(background = Color(0xFFFFE066), color = Color.Black)) { append(s.substring(j, j + q.length)) }
      i = j + q.length
    }
    append(s.substring(i))
  }
  fun linked(s: String) {
    var last = 0
    for (match in urlRegex.findAll(s)) {
      plain(s.substring(last, match.range.first))
      val url = match.value.let { if (it.startsWith("http")) it else "https://$it" }
      withLink(LinkAnnotation.Url(url, linkStyle)) { append(match.value) }
      last = match.range.last + 1
    }
    plain(s.substring(last))
  }
  fun styled(s: String) {
    var pos = 0
    while (pos < s.length) {
      // Earliest formatting span from here on.
      val hit = formats.mapNotNull { f -> f.regex.find(s, pos)?.let { f to it } }.minByOrNull { it.second.range.first }
      if (hit == null) { linked(s.substring(pos)); break }
      val (f, mr) = hit
      linked(s.substring(pos, mr.range.first))
      withStyle(f.style) { styled(mr.groupValues[1]) }
      pos = mr.range.last + 1
    }
  }
  styled(text)
}

/** Kept for callers that only need links + highlight. */
fun linkify(text: String, highlight: String): AnnotatedString = formatMessage(text, highlight, onBrand = false)
