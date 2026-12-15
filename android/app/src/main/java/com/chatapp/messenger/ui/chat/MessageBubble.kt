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
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shortcut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.chatapp.messenger.data.Message
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.VoicePlayer
import com.chatapp.messenger.data.previewOf
import com.chatapp.messenger.ui.common.Ticks
import com.chatapp.messenger.ui.common.Delivery
import com.chatapp.messenger.ui.common.formatDuration
import com.chatapp.messenger.ui.common.formatSize
import com.chatapp.messenger.ui.common.timeOf
import com.chatapp.messenger.ui.theme.Brand
import com.chatapp.messenger.ui.theme.LocalChatColors

private val nameColors = listOf(0xFF1FA855, 0xFF35A5E0, 0xFFE542A3, 0xFFF79F1B, 0xFF7F66FF, 0xFFD3396D, 0xFF029D8B, 0xFFB4876E).map { Color(it) }
private val urlRegex = Regex("""(https?://[^\s]+[^\s.,:;"')\]])|(www\.[^\s]+[^\s.,:;"')\]])""")
private val mentionRegex = Regex("""(?<=^|\s)@[\p{L}\p{N}_.]+""")
private val emojiOnly = Regex("""^(?:\p{So}|\p{Sk}|\p{Cs}|‍|️|\s){1,16}$""")

fun nameColor(uid: String) = nameColors[(uid.hashCode() and 0x7fffffff) % nameColors.size]

@Composable
fun SystemMessage(text: String, senderName: String) {
  Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
    Text(
      if (senderName.isNotBlank()) "$senderName $text" else text,
      fontSize = 12.5.sp, color = LocalChatColors.current.muted,
      modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(LocalChatColors.current.systemBubble).padding(horizontal = 12.dp, vertical = 5.dp),
    )
  }
}

@Composable
fun DayChip(label: String) {
  Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
    Text(
      label.uppercase(), fontSize = 12.sp, color = LocalChatColors.current.muted,
      modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(LocalChatColors.current.bubbleIn).padding(horizontal = 12.dp, vertical = 5.dp),
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
  m: Message,
  isGroup: Boolean,
  senderName: String,
  replySenderName: String,
  delivery: Delivery,
  first: Boolean,
  highlight: String,
  selected: Boolean,
  onLongPress: () -> Unit,
  onDoubleTap: () -> Unit,
  onQuoteClick: (String) -> Unit,
  onImageClick: (String) -> Unit,
  onVote: (Int) -> Unit = {},
  onViewOnce: () -> Unit = {},
) {
  val mine = m.senderId == Repo.uid
  val colors = LocalChatColors.current
  val context = LocalContext.current
  val shape = RoundedCornerShape(
    topStart = if (!mine && first) 6.dp else 18.dp, topEnd = if (mine && first) 6.dp else 18.dp,
    bottomStart = 18.dp, bottomEnd = 18.dp,
  )
  Box(
    Modifier.fillMaxWidth()
      .background(if (selected) Brand.copy(alpha = 0.18f) else Color.Transparent)
      .padding(start = if (mine) 56.dp else 10.dp, end = if (mine) 10.dp else 56.dp, top = if (first) 6.dp else 1.dp, bottom = if (m.reactions.isNotEmpty()) 14.dp else 1.dp),
    contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart,
  ) {
    Box {
      if (m.type == "sticker" && !m.deletedForEveryone) StickerMessage(
        m, mine, showSender = isGroup && !mine && first, senderName, replySenderName, delivery,
        onLongPress, onDoubleTap, onQuoteClick,
      ) else Surface(
        color = if (mine) colors.bubbleOut else colors.bubbleIn,
        shape = shape, shadowElevation = if (mine) 0.dp else 1.dp,
        modifier = Modifier.widthIn(min = 80.dp, max = 320.dp)
          .combinedClickable(onClick = {}, onLongClick = onLongPress, onDoubleClick = onDoubleTap),
      ) {
        Column(Modifier.width(IntrinsicSize.Max).padding(4.dp)) {
          if (isGroup && !mine && first) {
            Text(
              senderName, color = nameColor(m.senderId), fontSize = 13.sp,
              fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 2.dp),
              maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
          }
          if (m.forwarded && !m.deletedForEveryone) Row(Modifier.padding(start = 6.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Shortcut, null, tint = colors.muted, modifier = Modifier.size(14.dp))
            Text(" Forwarded", fontSize = 12.sp, fontStyle = FontStyle.Italic, color = colors.muted)
          }
          m.replyTo?.takeIf { !m.deletedForEveryone }?.let { r ->
            Row(
              Modifier.fillMaxWidth().padding(2.dp).clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.06f)).clickable { onQuoteClick(r.id) },
            ) {
              Box(Modifier.width(4.dp).height(48.dp).background(nameColor(r.senderId)))
              Column(Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                Text(replySenderName, color = nameColor(r.senderId), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                Text(previewOf(r.type, r.text).ifBlank { "Message" }, fontSize = 13.sp, color = colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
              }
            }
          }
          val meta: @Composable (Color) -> Unit = { tint ->
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (Repo.uid in m.starredBy && !m.deletedForEveryone) Text("★ ", fontSize = 11.sp, color = tint)
              if (m.expiresAt > 0 && !m.deletedForEveryone) Text("⏱ ", fontSize = 10.sp, color = tint)
              if (m.edited && !m.deletedForEveryone) Text("Edited ", fontSize = 11.sp, color = tint)
              Text(timeOf(context, m.createdAt), fontSize = 11.sp, color = tint)
              if (mine && !m.deletedForEveryone) {
                Spacer(Modifier.width(3.dp))
                Ticks(delivery, tint = tint)
              }
            }
          }
          when {
            m.deletedForEveryone -> TextWithMeta(
              AnnotatedString(if (mine) "🚫 You deleted this message" else "🚫 This message was deleted"),
              italic = true, meta = meta,
            )
            m.type == "image" && m.viewOnce -> ViewOnceContent(m, mine, onViewOnce, meta)
            m.type == "video" -> {
              VideoContent(m, meta)
              if (m.text.isNotBlank()) TextWithMeta(remember(m.text, highlight) { linkify(m.text, highlight) }, meta = meta)
            }
            m.type == "poll" -> PollContent(m, onVote, meta)
            m.type == "image" -> {
              Box {
                AsyncImage(
                  m.mediaUrl, "Photo", contentScale = ContentScale.Crop,
                  modifier = Modifier.width(260.dp).heightIn(min = 120.dp, max = 330.dp).clip(RoundedCornerShape(8.dp)).clickable { onImageClick(m.mediaUrl) },
                )
                if (m.text.isBlank()) Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                  meta(Color.White)
                }
              }
              if (m.text.isNotBlank()) TextWithMeta(remember(m.text, highlight) { linkify(m.text, highlight) }, meta = meta)
            }
            m.type == "voice" -> VoiceContent(m, meta)
            m.type == "document" -> {
              Row(
                Modifier.fillMaxWidth().padding(2.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.06f))
                  .clickable { com.chatapp.messenger.data.Blobs.open(context, m.mediaUrl, m.fileName, m.mimeType) }
                  .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null, tint = Color(0xFF5E97F6), modifier = Modifier.size(34.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                  Text(m.fileName.ifBlank { "Document" }, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                  Text(
                    formatSize(m.fileSize) + " · " + m.fileName.substringAfterLast('.', "file").uppercase(),
                    fontSize = 12.sp, color = colors.muted,
                  )
                }
              }
              Box(Modifier.fillMaxWidth().padding(end = 4.dp, bottom = 2.dp), contentAlignment = Alignment.CenterEnd) { meta(colors.muted) }
            }
            m.type == "location" -> {
              val open = {
                runCatching {
                  context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${m.lat},${m.lng}?q=${m.lat},${m.lng}(Shared location)")))
                }
              }
              Box(
                Modifier.width(260.dp).height(140.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFDDE8D5)).clickable { open() },
                contentAlignment = Alignment.Center,
              ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  Icon(Icons.Default.LocationOn, null, tint = Color(0xFFE53935), modifier = Modifier.size(44.dp))
                  Text("%.5f, %.5f".format(m.lat, m.lng), fontSize = 12.sp, color = Color(0xFF3B4A54))
                  Text("Tap to open in Maps", fontSize = 12.sp, color = Brand, fontWeight = FontWeight.Medium)
                }
                Box(Modifier.align(Alignment.BottomEnd).padding(6.dp)) { meta(Color(0xFF3B4A54)) }
              }
            }
            else -> {
              // Remembered: the link and emoji checks used to run again on every redraw of every bubble.
              val big = remember(m.text) { emojiOnly.matches(m.text) && m.text.isNotBlank() }
              val styled = remember(m.text, highlight) { linkify(m.text, highlight) }
              TextWithMeta(styled, big = big, meta = meta)
            }
          }
        }
      }
      if (m.reactions.isNotEmpty() && !m.deletedForEveryone) {
        val counts = m.reactions.values.groupingBy { it }.eachCount()
        Row(
          Modifier.align(if (mine) Alignment.BottomEnd else Alignment.BottomStart).offset(x = if (mine) (-8).dp else 8.dp, y = 16.dp)
            .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 6.dp, vertical = 1.dp),
          horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
          counts.entries.take(3).forEach { Text(it.key, fontSize = 13.sp) }
          if (m.reactions.size > 1) Text("${m.reactions.size}", fontSize = 11.sp, color = colors.muted)
        }
      }
    }
  }
}

/** Text with the time+ticks tucked into the last line's bottom-right corner. */
@Composable
private fun TextWithMeta(text: AnnotatedString, italic: Boolean = false, big: Boolean = false, meta: @Composable (Color) -> Unit) {
  val colors = LocalChatColors.current
  Box(Modifier.padding(start = 6.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)) {
    Text(
      buildAnnotatedString {
        append(text)
        // Invisible spacer that reserves room for the time on the last line.
        withStyle(SpanStyle(color = Color.Transparent, fontSize = 11.sp)) { append(" ".repeat(if (big) 2 else 18)) }
      },
      fontSize = if (big) 38.sp else 15.5.sp, lineHeight = if (big) 46.sp else 21.sp,
      fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
      color = if (italic) colors.muted else MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.padding(bottom = if (big) 12.dp else 0.dp),
    )
    Box(Modifier.align(Alignment.BottomEnd).offset(y = 3.dp)) { meta(colors.muted) }
  }
}

@Composable
private fun VoiceContent(m: Message, meta: @Composable (Color) -> Unit) {
  val st by VoicePlayer.state.collectAsState()
  val active = st.url == m.mediaUrl
  val progress = if (active && st.durationMs > 0) st.positionMs.toFloat() / st.durationMs else 0f
  Column(Modifier.width(250.dp).padding(start = 2.dp, end = 6.dp, top = 2.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton({ VoicePlayer.toggle(m.mediaUrl) }) {
        if (active && !st.playing && st.durationMs == 0) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        else Icon(if (active && st.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play", tint = LocalChatColors.current.muted, modifier = Modifier.size(34.dp))
      }
      Column(Modifier.weight(1f)) {
        LinearProgressIndicator(
          progress = { progress }, color = Brand, trackColor = LocalChatColors.current.muted.copy(alpha = 0.3f),
          modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
        )
      }
    }
    Row(Modifier.fillMaxWidth().padding(start = 48.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(
        formatDuration(if (active && st.positionMs > 0) st.positionMs.toLong() else m.durationMs),
        fontSize = 11.sp, color = LocalChatColors.current.muted, modifier = Modifier.weight(1f),
      )
      meta(LocalChatColors.current.muted)
    }
  }
}

/** Clickable links plus search highlighting. */
fun linkify(text: String, highlight: String): AnnotatedString = buildAnnotatedString {
  var last = 0
  val linkStyle = TextLinkStyles(SpanStyle(color = Color(0xFF027EB5), textDecoration = TextDecoration.Underline))
  fun searchable(s: String) {
    if (highlight.isBlank()) { append(s); return }
    var i = 0
    val lower = s.lowercase()
    val q = highlight.lowercase()
    while (true) {
      val j = lower.indexOf(q, i)
      if (j < 0) break
      append(s.substring(i, j))
      withStyle(SpanStyle(background = Color(0xFFFFE58F), color = Color.Black)) { append(s.substring(j, j + q.length)) }
      i = j + q.length
    }
    append(s.substring(i))
  }
  // @mentions are shown in bold accent colour.
  fun plain(s: String) {
    var at = 0
    for (mm in mentionRegex.findAll(s)) {
      searchable(s.substring(at, mm.range.first))
      withStyle(SpanStyle(color = Color(0xFF1976F3), fontWeight = FontWeight.SemiBold)) { append(mm.value) }
      at = mm.range.last + 1
    }
    searchable(s.substring(at))
  }
  for (match in urlRegex.findAll(text)) {
    plain(text.substring(last, match.range.first))
    val url = match.value.let { if (it.startsWith("http")) it else "https://$it" }
    withLink(LinkAnnotation.Url(url, linkStyle)) { append(match.value) }
    last = match.range.last + 1
  }
  plain(text.substring(last))
}

/** A sticker: shown on its own without a bubble, animated if the file is animated. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickerMessage(
  m: Message,
  mine: Boolean,
  showSender: Boolean,
  senderName: String,
  replySenderName: String,
  delivery: Delivery,
  onLongPress: () -> Unit,
  onDoubleTap: () -> Unit,
  onQuoteClick: (String) -> Unit,
) {
  val colors = LocalChatColors.current
  val context = LocalContext.current
  val chip = Modifier.clip(RoundedCornerShape(10.dp)).background(if (mine) colors.bubbleOut else colors.bubbleIn)
  Column(
    horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
    modifier = Modifier.combinedClickable(onClick = {}, onLongClick = onLongPress, onDoubleClick = onDoubleTap),
  ) {
    if (showSender) Text(
      senderName, color = nameColor(m.senderId), fontSize = 13.sp, fontWeight = FontWeight.Medium,
      maxLines = 1, overflow = TextOverflow.Ellipsis,
      modifier = chip.padding(horizontal = 8.dp, vertical = 2.dp),
    )
    if (m.forwarded) Row(chip.padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(Icons.Default.Shortcut, null, tint = colors.muted, modifier = Modifier.size(14.dp))
      Text(" Forwarded", fontSize = 12.sp, fontStyle = FontStyle.Italic, color = colors.muted)
    }
    m.replyTo?.let { r ->
      Row(Modifier.padding(top = 2.dp).widthIn(max = 240.dp).then(chip).clickable { onQuoteClick(r.id) }) {
        Box(Modifier.width(4.dp).height(44.dp).background(nameColor(r.senderId)))
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
          Text(replySenderName, color = nameColor(r.senderId), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
          Text(previewOf(r.type, r.text).ifBlank { "Message" }, fontSize = 13.sp, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
    AsyncImage(
      m.mediaUrl, "Sticker", contentScale = ContentScale.Fit,
      modifier = Modifier.padding(vertical = 2.dp).size(150.dp),
    )
    Row(chip.padding(horizontal = 7.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
      if (Repo.uid in m.starredBy) Text("★ ", fontSize = 11.sp, color = colors.muted)
      if (m.expiresAt > 0) Text("⏱ ", fontSize = 10.sp, color = colors.muted)
      Text(timeOf(context, m.createdAt), fontSize = 11.sp, color = colors.muted)
      if (mine) {
        Spacer(Modifier.width(3.dp))
        Ticks(delivery, tint = colors.muted)
      }
    }
  }
}
