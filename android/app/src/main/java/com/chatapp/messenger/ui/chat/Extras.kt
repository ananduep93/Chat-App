package com.chatapp.messenger.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.chatapp.messenger.data.Blobs
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.Message
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import com.chatapp.messenger.data.User
import com.chatapp.messenger.data.disappearLabel
import com.chatapp.messenger.data.previewOf
import com.chatapp.messenger.ui.common.chatTitle
import com.chatapp.messenger.ui.common.formatDuration
import com.chatapp.messenger.ui.theme.Brand
import com.chatapp.messenger.ui.theme.LocalChatColors
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

// ---------------- polls ----------------

@Composable
fun PollDialog(onDismiss: () -> Unit, onSend: (String, List<String>) -> Unit) {
  var question by remember { mutableStateOf("") }
  val options = remember { mutableStateListOf("", "") }
  val ready = question.isNotBlank() && options.count { it.isNotBlank() } >= 2
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Create poll") },
    text = {
      Column(Modifier.heightIn(max = 460.dp)) {
        OutlinedTextField(question, { question = it.take(300) }, label = { Text("Question") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.weight(1f, fill = false)) {
          items(options.size) { i ->
            Row(verticalAlignment = Alignment.CenterVertically) {
              OutlinedTextField(
                options[i], { options[i] = it.take(100) }, label = { Text("Option ${i + 1}") }, singleLine = true,
                modifier = Modifier.weight(1f).padding(vertical = 3.dp),
              )
              if (options.size > 2) IconButton({ options.removeAt(i) }) { Icon(Icons.Default.Close, "Remove option") }
            }
          }
        }
        if (options.size < 10) TextButton({ options.add("") }) {
          Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Add option")
        }
      }
    },
    confirmButton = {
      TextButton({ onSend(question.trim(), options.map { it.trim() }.filter { it.isNotEmpty() }) }, enabled = ready) { Text("Send") }
    },
    dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun PollContent(m: Message, onVote: (Int) -> Unit, meta: @Composable (Color) -> Unit) {
  val colors = LocalChatColors.current
  val total = m.votes.size
  val mine = m.votes[Repo.uid]
  Column(Modifier.width(270.dp).padding(horizontal = 8.dp, vertical = 6.dp)) {
    Text(m.text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    Text(if (mine == null) "Tap an option to vote" else "Tap your choice again to take your vote back", fontSize = 12.sp, color = colors.muted)
    Spacer(Modifier.height(6.dp))
    m.pollOptions.forEachIndexed { i, option ->
      val count = m.votes.values.count { it == i }
      val share = if (total == 0) 0f else count.toFloat() / total
      Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onVote(i) }.padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            if (mine == i) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, null,
            tint = if (mine == i) Brand else colors.muted, modifier = Modifier.size(20.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(option, modifier = Modifier.weight(1f), fontSize = 15.sp)
          Text("$count", fontSize = 13.sp, color = colors.muted)
        }
        LinearProgressIndicator(
          progress = { share }, color = Brand, trackColor = colors.muted.copy(alpha = 0.2f),
          modifier = Modifier.fillMaxWidth().padding(start = 28.dp, top = 4.dp).height(5.dp).clip(CircleShape),
        )
      }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Text(if (total == 1) "1 vote" else "$total votes", fontSize = 12.sp, color = colors.muted, modifier = Modifier.weight(1f))
      meta(colors.muted)
    }
  }
}

// ---------------- video ----------------

@Composable
fun VideoContent(m: Message, meta: @Composable (Color) -> Unit) {
  val context = LocalContext.current
  Box(
    Modifier.width(260.dp).height(200.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black)
      .clickable { Blobs.open(context, m.mediaUrl, m.fileName.ifBlank { "video.mp4" }, m.mimeType.ifBlank { "video/mp4" }) },
    contentAlignment = Alignment.Center,
  ) {
    if (m.thumbUrl.isNotBlank()) AsyncImage(m.thumbUrl, "Video", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    Box(Modifier.size(54.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
      Icon(Icons.Default.PlayArrow, "Play video", tint = Color.White, modifier = Modifier.size(36.dp))
    }
    if (m.durationMs > 0) Text(
      formatDuration(m.durationMs), color = Color.White, fontSize = 12.sp,
      modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(6.dp))
        .background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 6.dp, vertical = 2.dp),
    )
    Box(
      Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(8.dp))
        .background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 6.dp, vertical = 2.dp),
    ) { meta(Color.White) }
  }
}

// ---------------- view once ----------------

@Composable
fun ViewOnceContent(m: Message, mine: Boolean, onOpen: () -> Unit, meta: @Composable (Color) -> Unit) {
  val colors = LocalChatColors.current
  val opened = Repo.uid in m.openedBy
  val canOpen = !mine && !opened && m.mediaUrl.isNotBlank()
  Row(
    Modifier.padding(4.dp).clip(RoundedCornerShape(12.dp))
      .then(if (canOpen) Modifier.clickable(onClick = onOpen) else Modifier)
      .padding(horizontal = 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      Modifier.size(30.dp).clip(CircleShape).background(if (canOpen) Brand else colors.muted.copy(alpha = 0.3f)),
      contentAlignment = Alignment.Center,
    ) { Text("1", color = Color.White, fontWeight = FontWeight.Bold) }
    Spacer(Modifier.width(10.dp))
    Text(
      when {
        mine -> if (m.openedBy.isNotEmpty()) "Opened" else "Photo · view once"
        opened -> "Opened"
        else -> "Photo · tap to view once"
      },
      fontSize = 15.sp, modifier = Modifier.padding(end = 12.dp),
    )
    meta(colors.muted)
  }
}

// ---------------- @mentions ----------------

/** The @word being typed at the end of the text, or null. */
fun mentionQuery(text: String): String? {
  val at = text.lastIndexOf('@')
  if (at < 0 || (at > 0 && !text[at - 1].isWhitespace())) return null
  val q = text.substring(at + 1)
  return if (q.contains('\n') || q.length > 24) null else q
}

@Composable
fun MentionBar(members: List<User>, query: String, onPick: (User) -> Unit) {
  val hits = members.filter { it.uid != Repo.uid && ContactBook.displayName(it).contains(query, ignoreCase = true) }.take(8)
  if (hits.isEmpty()) return
  Row(
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).horizontalScroll(rememberScrollState()).padding(6.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    hits.forEach { u ->
      Text(
        "@" + ContactBook.displayName(u), color = Brand, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Brand.copy(alpha = 0.12f))
          .clickable { onPick(u) }.padding(horizontal = 12.dp, vertical = 6.dp),
      )
    }
  }
}

// ---------------- disappearing messages ----------------

val DISAPPEAR_CHOICES = listOf(0L, 86_400_000L, 7 * 86_400_000L, 90 * 86_400_000L)

@Composable
fun DisappearingDialog(current: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Disappearing messages") },
    text = {
      Column {
        Text(
          "New messages in this chat will vanish for everyone after the time you pick. Older messages stay.",
          fontSize = 14.sp, color = LocalChatColors.current.muted,
        )
        Spacer(Modifier.height(8.dp))
        DISAPPEAR_CHOICES.forEach { ms ->
          Row(Modifier.fillMaxWidth().clickable { onPick(ms) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(current == ms, { onPick(ms) })
            Text(disappearLabel(ms))
          }
        }
      }
    },
    confirmButton = {},
  )
}

// ---------------- starred messages ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarredScreen(nav: NavController, onlyChat: String? = null) {
  val chats by Session.chats.collectAsState()
  val users by Session.users.collectAsState()
  val ids = remember(chats, onlyChat) {
    (if (onlyChat != null) listOf(onlyChat) else chats.sortedByDescending { it.updatedAt }.map { it.id }).take(40)
  }
  val flow = remember(ids) {
    if (ids.isEmpty()) flowOf(emptyList())
    else combine(ids.map { Repo.starredFlow(it) }) { parts -> parts.flatMap { it }.sortedByDescending { it.createdAt } }
  }
  val starred by flow.collectAsState(initial = emptyList())
  Scaffold(topBar = {
    TopAppBar(
      navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
      title = { Text("Starred messages") },
    )
  }) { padding ->
    LazyColumn(Modifier.padding(padding).fillMaxSize()) {
      if (starred.isEmpty()) item {
        Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
          Icon(Icons.Default.Star, null, tint = Brand, modifier = Modifier.size(48.dp))
          Spacer(Modifier.height(10.dp))
          Text("Press and hold a message, then tap Star to find it here later.", color = LocalChatColors.current.muted)
        }
      }
      items(starred, key = { it.chatId + it.id }) { m ->
        val chat = chats.firstOrNull { it.id == m.chatId }
        ListItem(
          overlineContent = {
            Text(
              ContactBook.displayName(users[m.senderId]) + (chat?.let { " · " + chatTitle(it, users) } ?: ""),
              maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
          },
          headlineContent = { Text(previewOf(m.type, m.text).ifBlank { "Message" }, maxLines = 3, overflow = TextOverflow.Ellipsis) },
          trailingContent = { IconButton({ Repo.setStarred(m.chatId, m, false) }) { Icon(Icons.Default.Star, "Unstar", tint = Brand) } },
          modifier = Modifier.clickable { nav.navigate("chat/${m.chatId}") },
        )
      }
    }
  }
}

/**
 * Shows a view-once photo. The photo is loaded into memory first (no copy is kept on the phone),
 * and only then marked as opened, so a slow or failed download doesn't use up the one view.
 * Screenshots are blocked while it's on screen.
 */
@Composable
fun ViewOnceViewer(chatId: String, m: Message, onClose: () -> Unit) {
  var bitmap by remember(m.id) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
  var failed by remember(m.id) { mutableStateOf<String?>(null) }
  LaunchedEffect(m.id) {
    try {
      val bytes = Blobs.readOnce(m.mediaUrl)
      val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
      } ?: error("Couldn't show this photo")
      bitmap = bmp.asImageBitmap()
      Repo.markOpened(chatId, m)
    } catch (e: kotlinx.coroutines.CancellationException) {
      throw e
    } catch (e: Exception) {
      failed = e.localizedMessage ?: "Couldn't load this photo"
    }
  }
  androidx.compose.ui.window.Dialog(onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
      val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
      window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
      onDispose { window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
      val b = bitmap
      when {
        b != null -> androidx.compose.foundation.Image(b, "View-once photo", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        failed != null -> Text(failed.orEmpty(), color = Color.White, modifier = Modifier.padding(24.dp))
        else -> androidx.compose.material3.CircularProgressIndicator(color = Brand)
      }
      IconButton(onClose, Modifier.align(Alignment.TopStart).padding(top = 32.dp)) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
    }
  }
}
