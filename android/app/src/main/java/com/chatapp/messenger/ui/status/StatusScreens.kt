package com.chatapp.messenger.ui.status

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import com.chatapp.messenger.ui.common.Avatar
import com.chatapp.messenger.ui.common.listTime
import com.chatapp.messenger.ui.theme.Brand
import kotlinx.coroutines.launch

private val STATUS_COLORS = listOf(0xFF00A884, 0xFF5E35B1, 0xFFD81B60, 0xFF1E88E5, 0xFFF4511E, 0xFF6D4C41, 0xFF37474F, 0xFFC0CA33)

/** Text status: type on a coloured background. */
@Composable
fun StatusComposerScreen(nav: NavController) {
  var text by remember { mutableStateOf("") }
  var colorIdx by remember { mutableIntStateOf(0) }
  val color = STATUS_COLORS[colorIdx]
  Box(Modifier.fillMaxSize().background(Color(color)).systemBarsPadding().imePadding()) {
    Row(Modifier.fillMaxWidth().padding(8.dp)) {
      IconButton({ nav.popBackStack() }) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
      Spacer(Modifier.weight(1f))
      IconButton({ colorIdx = (colorIdx + 1) % STATUS_COLORS.size }) { Icon(Icons.Default.Palette, "Colour", tint = Color.White) }
    }
    BasicTextField(
      value = text, onValueChange = { text = it.take(700) },
      textStyle = TextStyle(color = Color.White, fontSize = 30.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium),
      cursorBrush = SolidColor(Color.White),
      decorationBox = { inner ->
        Box(contentAlignment = Alignment.Center) {
          if (text.isEmpty()) Text("Type a status", color = Color.White.copy(alpha = 0.6f), fontSize = 30.sp, textAlign = TextAlign.Center)
          inner()
        }
      },
      modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(24.dp),
    )
    if (text.isNotBlank()) Box(
      Modifier.align(Alignment.BottomEnd).padding(16.dp).size(56.dp).clip(CircleShape).background(Color.White)
        .clickable { Repo.postTextStatus(text.trim(), color); nav.popBackStack() },
      contentAlignment = Alignment.Center,
    ) { Icon(Icons.AutoMirrored.Filled.Send, "Post", tint = Color(color)) }
  }
}

/** Photo status: preview + caption, then upload. */
@Composable
fun ImageStatusDialog(uri: Uri, onDismiss: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var caption by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  Dialog(onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().imePadding()) {
      IconButton(onDismiss) { Icon(Icons.Default.Close, "Cancel", tint = Color.White) }
      AsyncImage(uri, "Preview", contentScale = ContentScale.Fit, modifier = Modifier.weight(1f).fillMaxWidth())
      Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
          caption, { caption = it }, placeholder = { Text("Add a caption…") }, maxLines = 3, modifier = Modifier.weight(1f),
          colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Brand),
        )
        Spacer(Modifier.width(8.dp))
        Box(
          Modifier.size(52.dp).clip(CircleShape).background(Brand).clickable(enabled = !busy) {
            busy = true
            scope.launch {
              try {
                Repo.postImageStatus(context, uri, caption.trim())
                Toast.makeText(context, "Status posted", Toast.LENGTH_SHORT).show()
                onDismiss()
              } catch (e: Exception) {
                Toast.makeText(context, e.localizedMessage ?: "Upload failed", Toast.LENGTH_LONG).show()
              } finally { busy = false }
            }
          },
          contentAlignment = Alignment.Center,
        ) {
          if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
          else Icon(Icons.AutoMirrored.Filled.Send, "Post", tint = Color.White)
        }
      }
    }
  }
}

/** Shows one user's statuses one after another, 5 s each. Tap right/left to skip, hold to pause. */
@Composable
fun StatusViewerScreen(nav: NavController, userId: String) {
  val context = LocalContext.current
  val users by Session.users.collectAsState()
  val all by remember(userId) { Repo.statusesFlow(listOf(userId)) }.collectAsState(null)
  val list = all?.filter { it.userId == userId }.orEmpty()
  val mine = userId == Repo.uid
  // Start at the first unseen status.
  var index by remember(all == null) { mutableIntStateOf(list.indexOfFirst { Repo.uid !in it.viewers && !mine }.coerceAtLeast(0)) }
  var paused by remember { mutableStateOf(false) }
  var showViewers by remember { mutableStateOf(false) }
  val progress = remember { Animatable(0f) }

  if (all != null && list.isEmpty()) { LaunchedEffect(Unit) { nav.popBackStack() }; return }
  if (list.isEmpty()) { Box(Modifier.fillMaxSize().background(Color.Black)); return }
  val i = index.coerceIn(0, list.lastIndex)
  val s = list[i]
  val user = users[userId]

  LaunchedEffect(s.id) { Repo.markStatusViewed(s); progress.snapTo(0f) }
  LaunchedEffect(s.id, paused, showViewers) {
    if (paused || showViewers) { progress.stop(); return@LaunchedEffect }
    val remaining = ((1f - progress.value) * 5000).toInt()
    progress.animateTo(1f, tween(remaining, easing = LinearEasing))
    if (i < list.lastIndex) index = i + 1 else nav.popBackStack()
  }

  Box(
    Modifier.fillMaxSize().background(if (s.type == "text") Color(s.bgColor) else Color.Black)
      .pointerInput(s.id) {
        detectTapGestures(
          onPress = { paused = true; tryAwaitRelease(); paused = false },
          onTap = { o -> if (o.x < size.width / 3) { if (i > 0) index = i - 1 } else { if (i < list.lastIndex) index = i + 1 else nav.popBackStack() } },
        )
      },
  ) {
    if (s.type == "image") AsyncImage(s.mediaUrl, "Status", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    else Text(s.text, color = Color.White, fontSize = 30.sp, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(24.dp))

    Column(Modifier.fillMaxWidth().systemBarsPadding().padding(8.dp)) {
      Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        list.forEachIndexed { k, _ ->
          LinearProgressIndicator(
            progress = { if (k < i) 1f else if (k == i) progress.value else 0f },
            color = Color.White, trackColor = Color.White.copy(alpha = 0.35f),
            modifier = Modifier.weight(1f).height(3.dp).clip(CircleShape),
          )
        }
      }
      Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
        Avatar(user?.photoUrl, ContactBook.displayName(user), 38.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
          Text(if (mine) "My status" else ContactBook.displayName(user), color = Color.White, fontWeight = FontWeight.Medium)
          Text(listTime(context, s.createdAt), color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        }
        if (mine) IconButton({ Repo.deleteStatus(s) }) { Icon(Icons.Default.Delete, "Delete", tint = Color.White) }
      }
    }
    if (s.type == "image" && s.text.isNotBlank()) Text(
      s.text, color = Color.White, textAlign = TextAlign.Center,
      modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).padding(16.dp).padding(bottom = 48.dp),
    )
    if (mine) Row(
      Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(16.dp).clickable { showViewers = true },
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(Icons.Default.Visibility, null, tint = Color.White)
      Text("  ${s.viewers.size}", color = Color.White)
    }
  }

  if (showViewers) AlertDialog(
    onDismissRequest = { showViewers = false },
    title = { Text("Viewed by ${s.viewers.size}") },
    text = {
      Column {
        if (s.viewers.isEmpty()) Text("No views yet")
        s.viewers.forEach { uid -> Text(ContactBook.displayName(users[uid]), modifier = Modifier.padding(vertical = 4.dp)) }
      }
    },
    confirmButton = { TextButton({ showViewers = false }) { Text("Close") } },
  )
}
