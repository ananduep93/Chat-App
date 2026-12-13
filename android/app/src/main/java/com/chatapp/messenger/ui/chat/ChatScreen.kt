package com.chatapp.messenger.ui.chat

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Shortcut
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.chatapp.messenger.call.CallActivity
import com.chatapp.messenger.data.Chat
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.LocalStore
import com.chatapp.messenger.data.Media
import com.chatapp.messenger.data.Message
import com.chatapp.messenger.data.Prefs
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import com.chatapp.messenger.data.User
import com.chatapp.messenger.data.VoicePlayer
import com.chatapp.messenger.data.VoiceRecorder
import com.chatapp.messenger.data.previewOf
import com.chatapp.messenger.push.Notifications
import com.chatapp.messenger.ui.common.ChatAvatar
import com.chatapp.messenger.ui.common.CountBadge
import com.chatapp.messenger.ui.common.GradientCircleButton
import com.chatapp.messenger.ui.common.SwipeRow
import com.chatapp.messenger.ui.common.SwipeSpec
import com.chatapp.messenger.ui.common.chatTitle
import com.chatapp.messenger.ui.common.dayLabel
import com.chatapp.messenger.ui.common.formatDuration
import com.chatapp.messenger.ui.common.lastSeenText
import com.chatapp.messenger.ui.common.sameDay
import com.chatapp.messenger.ui.common.timeOf
import com.chatapp.messenger.ui.home.rememberTypers
import com.chatapp.messenger.ui.theme.Brand
import com.chatapp.messenger.ui.theme.BrandGradient
import com.chatapp.messenger.ui.theme.Danger
import com.chatapp.messenger.ui.theme.LocalChatColors
import com.chatapp.messenger.ui.theme.OnlineGreen
import com.chatapp.messenger.ui.theme.ReadBlue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val EMOJIS = ("😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😋 😛 😝 😜 🤪 🤨 🧐 🤓 😎 🤩 🥳 😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🤭 🤫 🤥 😶 😐 😑 😬 🙄 😯 😦 😧 😮 😲 🥱 😴 🤤 😪 😵 🤐 🥴 🤢 🤮 🤧 😷 🤒 🤕 🤑 🤠 😈 👻 💀 👽 🤖 💩 " +
  "👋 🤚 ✋ 🖖 👌 🤌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 👐 🤲 🤝 🙏 💪 " +
  "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 💯 ✨ ⭐ 🌟 🔥 💥 🎉 🎊 🎁 🎂 🍰 ☕ 🍕 🍔 🍟 🍿 🍩 🍪 🍫 🥂 ⚽ 🏏 🏀 🎮 🎵 🎶 📷 📞 💻 📱 ✅ ❌ ❓ ❗ 💤 🙈 🙉 🙊 🐶 🐱 🐼 🦁 🐵 🌹 🌸 🌈 ☀️ 🌙 ⚡ ☔")
  .split(" ").filter { it.isNotBlank() }

private val REACTIONS = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

private sealed interface Row_ {
  data class Day(val label: String, val key: String) : Row_
  data class Msg(val m: Message, val first: Boolean) : Row_
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(nav: NavController, chatId: String, focus: String? = null) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val keyboard = LocalSoftwareKeyboardController.current
  val clipboard = LocalClipboard.current
  val haptics = LocalHapticFeedback.current
  val colors = LocalChatColors.current

  val chat by remember(chatId) { Repo.chatFlow(chatId) }.collectAsState(Session.chats.value.firstOrNull { it.id == chatId })
  val users by Session.users.collectAsState()
  val meUser by Session.me.collectAsState()
  val starredList by LocalStore.starred.collectAsState()
  val starredIds = remember(starredList) { starredList.map { it.messageId }.toSet() }
  val fontScale by LocalStore.fontScale.collectAsState()
  val enterToSend by LocalStore.enterToSend.collectAsState()
  var limit by remember { mutableLongStateOf(60L) }
  val messages by remember(chatId, limit) { Repo.messagesFlow(chatId, limit) }.collectAsState(emptyList())

  var text by remember { mutableStateOf(LocalStore.draft(chatId)) }
  var replyTo by remember { mutableStateOf<Message?>(null) }
  var editing by remember { mutableStateOf<Message?>(null) }
  var actionFor by remember { mutableStateOf<Message?>(null) }
  var infoFor by remember { mutableStateOf<Message?>(null) }
  var forwardMsgs by remember { mutableStateOf<List<Message>>(emptyList()) }
  var deleteMsgs by remember { mutableStateOf<List<Message>>(emptyList()) }
  val selected = remember { mutableStateListOf<String>() }
  var viewImage by remember { mutableStateOf<String?>(null) }
  var pendingImage by remember { mutableStateOf<Uri?>(null) }
  var showEmoji by remember { mutableStateOf(false) }
  var showAttach by remember { mutableStateOf(false) }
  var menu by remember { mutableStateOf(false) }
  var searching by remember { mutableStateOf(false) }
  var search by remember { mutableStateOf("") }
  var matchIdx by remember { mutableIntStateOf(0) }
  var uploads by remember { mutableIntStateOf(0) }
  var askLocation by remember { mutableStateOf(false) }
  var recordingMs by remember { mutableLongStateOf(-1L) }
  var focusId by remember { mutableStateOf(focus) }
  var flashId by remember { mutableStateOf<String?>(null) }
  var newCount by remember { mutableIntStateOf(0) }
  val recorder = remember { VoiceRecorder(context) }
  val listState = rememberLazyListState()
  val wallpaper = remember { Prefs.wallpaper(context) }

  // ----- lifecycle: open chat, read receipts, typing, drafts -----
  val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
  val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
  val latestText by rememberUpdatedState(text)
  val latestEditing by rememberUpdatedState(editing)
  DisposableEffect(chatId) {
    Repo.openChatId = chatId
    Notifications.cancelChat(context, chatId)
    onDispose {
      if (Repo.openChatId == chatId) Repo.openChatId = null
      if (latestEditing == null) LocalStore.setDraft(chatId, latestText)
      Repo.setTyping(chatId, false)
      VoicePlayer.stop()
      recorder.cancel()
    }
  }
  LaunchedEffect(text) {
    if (editing != null) return@LaunchedEffect
    delay(500)
    LocalStore.setDraft(chatId, text)
  }
  val c = chat
  val receipts = meUser?.readReceipts ?: true
  LaunchedEffect(c?.unread?.get(Repo.uid), c?.lastMessage?.ts, resumed) {
    if (c == null || !resumed) return@LaunchedEffect
    val last = c.lastMessage
    val needsRead = (c.unread[Repo.uid] ?: 0) > 0 ||
      (receipts && last != null && last.senderId != Repo.uid && (c.read[Repo.uid] ?: 0) < last.ts)
    if (needsRead) Repo.markRead(chatId, receipts)
  }
  var typingSent by remember { mutableStateOf(false) }
  LaunchedEffect(text) {
    if (text.isBlank() || editing != null) {
      if (typingSent) { Repo.setTyping(chatId, false); typingSent = false }
      return@LaunchedEffect
    }
    if (!typingSent) { Repo.setTyping(chatId, true); typingSent = true }
    delay(4000)
    Repo.setTyping(chatId, false); typingSent = false
  }

  if (c == null) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand) }
    return
  }
  val isMember = Repo.uid in c.members
  val other = if (c.isGroup) null else users[c.other(Repo.uid)]
  val iBlocked = other != null && meUser?.blocked?.contains(other.uid) == true
  val blockedMe = other != null && other.blocked.contains(Repo.uid)
  val clearedAt = c.clearedAt[Repo.uid] ?: 0

  // ----- rows (newest first, because the list is reversed) -----
  val visible = messages.filter { it.createdAt > clearedAt && Repo.uid !in it.deletedFor }
  val rows = remember(visible) {
    val out = mutableListOf<Row_>()
    var prev: Message? = null
    for (m in visible) {
      if (prev == null || !sameDay(prev.createdAt, m.createdAt)) { out += Row_.Day(dayLabel(m.createdAt), "d" + m.id); prev = null }
      val first = prev == null || prev.senderId != m.senderId || prev.type == "system" || m.createdAt - prev.createdAt > 5 * 60_000
      out += Row_.Msg(m, first)
      prev = m
    }
    out.reversed()
  }
  // Search: indices of matching rows, newest first. Arrows move between them.
  val matches = remember(rows, search) {
    if (search.isBlank()) emptyList()
    else rows.indices.filter { i -> (rows[i] as? Row_.Msg)?.m?.let { !it.deletedForEveryone && it.text.contains(search, ignoreCase = true) } == true }
  }
  LaunchedEffect(search) { matchIdx = 0 }
  LaunchedEffect(matchIdx, matches) {
    matches.getOrNull(matchIdx)?.let { listState.animateScrollToItem(it) }
  }
  // Load older messages when scrolled to the top.
  LaunchedEffect(listState, rows.size) {
    snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { idx ->
      if (idx >= rows.size - 4 && messages.size >= limit) limit += 60
    }
  }
  // Jump to a message opened from "Starred messages", loading older pages until it's found.
  LaunchedEffect(focusId, rows) {
    val f = focusId ?: return@LaunchedEffect
    if (messages.isEmpty()) return@LaunchedEffect
    val idx = rows.indexOfFirst { it is Row_.Msg && it.m.id == f }
    when {
      idx >= 0 -> { listState.scrollToItem(idx); flashId = f; focusId = null }
      messages.size >= limit && limit < 3000 -> limit += 200
      else -> { focusId = null; Toast.makeText(context, "That message is no longer in this chat", Toast.LENGTH_SHORT).show() }
    }
  }
  LaunchedEffect(flashId) { if (flashId != null) { delay(2200); flashId = null } }
  // Jump to the newest message when I send one; count new ones while scrolled up.
  LaunchedEffect(messages.lastOrNull()?.id) {
    val last = messages.lastOrNull() ?: return@LaunchedEffect
    if (last.senderId == Repo.uid || listState.firstVisibleItemIndex <= 2) listState.animateScrollToItem(0)
    else newCount++
  }
  val showScrollDown by remember { derivedStateOf { listState.firstVisibleItemIndex > 4 } }
  LaunchedEffect(showScrollDown) { if (!showScrollDown) newCount = 0 }

  val selectedMsgs = visible.filter { it.id in selected }
  val selectionMode = selected.isNotEmpty()

  // ----- launchers -----
  fun launchUpload(block: suspend () -> Unit) {
    uploads++
    scope.launch {
      try { block() } catch (e: Exception) {
        Toast.makeText(context, e.localizedMessage ?: "Upload failed", Toast.LENGTH_LONG).show()
      } finally { uploads-- }
    }
  }
  val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { pendingImage = it }
  val pickDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) { val r = replyTo; replyTo = null; launchUpload { Repo.sendDocument(context, c, uri, r) } }
  }
  var cameraUri by remember { mutableStateOf<Uri?>(null) }
  val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) pendingImage = cameraUri }
  fun openCamera() {
    val f = File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg")
    cameraUri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
    takePhoto.launch(cameraUri!!)
  }
  val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) openCamera() }
  val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
    if (it) Toast.makeText(context, "Hold the mic button to record", Toast.LENGTH_SHORT).show()
  }
  val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
    if (r.values.any { it }) askLocation = true
  }
  val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

  fun send() {
    val t = text.trim()
    if (t.isEmpty()) return
    val e = editing
    if (e != null) { Repo.editText(c, e, t); editing = null }
    else { Repo.sendText(c, t, replyTo); replyTo = null }
    text = ""
    LocalStore.setDraft(chatId, "")
  }

  fun startReply(m: Message) {
    if (m.deletedForEveryone || !isMember || iBlocked) return
    replyTo = m; editing = null
    keyboard?.show()
  }

  fun copyMessages(list: List<Message>) {
    val body = if (list.size == 1) list.first().text
    else list.sortedBy { it.createdAt }.joinToString("\n") {
      "[${timeOf(context, it.createdAt)}] ${ContactBook.displayName(users[it.senderId])}: ${it.text.ifBlank { previewOf(it.type, "") }}"
    }
    scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("messages", body))) }
    Toast.makeText(context, if (list.size == 1) "Message copied" else "${list.size} messages copied", Toast.LENGTH_SHORT).show()
  }

  fun exportChat() {
    Toast.makeText(context, "Preparing export…", Toast.LENGTH_SHORT).show()
    scope.launch {
      runCatching {
        val all = Repo.fetchAllMessages(chatId).filter { it.createdAt > clearedAt && Repo.uid !in it.deletedFor }
        val fmt = SimpleDateFormat("dd/MM/yyyy, HH:mm", Locale.getDefault())
        val title = chatTitle(c, users)
        val body = buildString {
          appendLine("Chat with $title — exported ${fmt.format(Date())}")
          appendLine()
          all.forEach { m ->
            val who = if (m.type == "system") "" else ContactBook.displayName(users[m.senderId]) + ": "
            val what = when {
              m.deletedForEveryone -> "<message deleted>"
              m.type == "text" || m.type == "system" -> m.text
              m.type == "image" -> "<photo>" + if (m.text.isNotBlank()) " ${m.text}" else ""
              m.type == "voice" -> "<voice message ${formatDuration(m.durationMs)}>"
              m.type == "document" -> "<document: ${m.fileName}>"
              m.type == "location" -> "<location: https://maps.google.com/?q=${m.lat},${m.lng}>"
              else -> m.text
            }
            appendLine("${fmt.format(Date(m.createdAt))} - $who$what")
          }
        }
        val safe = title.replace(Regex("[^A-Za-z0-9 _-]"), "").ifBlank { "chat" }
        val f = File(context.cacheDir, "Chat with $safe.txt").apply { writeText(body) }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
          .putExtra(Intent.EXTRA_SUBJECT, "Chat with $title").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Export chat"))
      }.onFailure { Toast.makeText(context, it.localizedMessage ?: "Export failed", Toast.LENGTH_LONG).show() }
    }
  }

  BackHandler(showEmoji || searching || editing != null || selectionMode) {
    when {
      selectionMode -> selected.clear()
      showEmoji -> showEmoji = false
      searching -> { searching = false; search = "" }
      else -> { editing = null; text = "" }
    }
  }

  Scaffold(
    containerColor = if (wallpaper != 0L) Color(wallpaper) else colors.chatBackground,
    topBar = {
      when {
        selectionMode -> TopAppBar(
          colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.topBar),
          navigationIcon = { IconButton({ selected.clear() }) { Icon(Icons.Default.Close, "Clear selection") } },
          title = { Text("${selected.size}", fontWeight = FontWeight.SemiBold) },
          actions = {
            val one = selectedMsgs.singleOrNull()
            val live = selectedMsgs.filter { !it.deletedForEveryone }
            if (one != null && !one.deletedForEveryone && isMember && !iBlocked) {
              IconButton({ startReply(one); selected.clear() }) { Icon(Icons.AutoMirrored.Filled.Reply, "Reply") }
            }
            if (live.isNotEmpty()) {
              val allStarred = live.all { it.id in starredIds }
              IconButton({
                live.forEach { LocalStore.setStarred(it, !allStarred) }
                Toast.makeText(context, if (allStarred) "Unstarred" else "Starred", Toast.LENGTH_SHORT).show()
                selected.clear()
              }) { Icon(if (allStarred) Icons.Default.Star else Icons.Default.StarBorder, if (allStarred) "Unstar" else "Star") }
            }
            if (live.any { it.text.isNotBlank() }) IconButton({ copyMessages(live.filter { it.text.isNotBlank() }); selected.clear() }) {
              Icon(Icons.Default.ContentCopy, "Copy")
            }
            if (live.isNotEmpty()) IconButton({ forwardMsgs = live.sortedBy { it.createdAt }; selected.clear() }) { Icon(Icons.Default.Shortcut, "Forward") }
            IconButton({ deleteMsgs = selectedMsgs; selected.clear() }) { Icon(Icons.Default.Delete, "Delete") }
            if (one != null && !one.deletedForEveryone) IconButton({ actionFor = one; selected.clear() }) { Icon(Icons.Default.MoreVert, "More") }
          },
        )
        searching -> TopAppBar(
          colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.topBar),
          navigationIcon = { IconButton({ searching = false; search = "" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
          title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
              BasicTextField(
                search, { search = it }, singleLine = true, cursorBrush = SolidColor(Brand),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                decorationBox = { inner -> Box { if (search.isEmpty()) Text("Search messages…", color = colors.muted); inner() } },
                modifier = Modifier.weight(1f),
              )
              if (search.isNotBlank()) Text(
                if (matches.isEmpty()) "0/0" else "${matchIdx + 1}/${matches.size}",
                fontSize = 13.sp, color = colors.muted, modifier = Modifier.padding(horizontal = 6.dp),
              )
            }
          },
          actions = {
            IconButton({ if (matchIdx < matches.size - 1) matchIdx++ }, enabled = matchIdx < matches.size - 1) { Icon(Icons.Default.KeyboardArrowUp, "Older match") }
            IconButton({ if (matchIdx > 0) matchIdx-- }, enabled = matchIdx > 0) { Icon(Icons.Default.KeyboardArrowDown, "Newer match") }
          },
        )
        else -> TopAppBar(
          colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.topBar),
          navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
          title = {
            Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { nav.navigate("info/$chatId") }.padding(vertical = 4.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
              Box {
                ChatAvatar(c, users, 40.dp)
                if (other?.isOnlineNow() == true && other.showLastSeen && !blockedMe) Box(
                  Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape).background(colors.topBar).padding(2.dp).clip(CircleShape).background(OnlineGreen)
                )
              }
              Spacer(Modifier.width(10.dp))
              Column {
                Text(chatTitle(c, users), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val typers = rememberTypers(c)
                val sub = when {
                  typers.isNotEmpty() -> if (c.isGroup) "${ContactBook.displayName(users[typers.first()])} is typing…" else "typing…"
                  c.isGroup -> "${c.members.size} members · " + c.members.map { ContactBook.displayName(users[it]) }.sortedBy { it == "You" }.joinToString(", ")
                  blockedMe || iBlocked -> ""
                  else -> lastSeenText(context, other)
                }
                if (sub.isNotBlank()) Text(
                  sub, fontSize = 12.5.sp,
                  color = if (typers.isNotEmpty() || sub == "online") Brand else colors.muted,
                  fontWeight = if (typers.isNotEmpty() || sub == "online") FontWeight.Medium else FontWeight.Normal,
                  maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
              }
            }
          },
          actions = {
            if (!c.isGroup && other != null && !iBlocked) {
              IconButton({ context.startActivity(CallActivity.outgoingIntent(context, other.uid, true)) }) { Icon(Icons.Default.Videocam, "Video call") }
              IconButton({ context.startActivity(CallActivity.outgoingIntent(context, other.uid, false)) }) { Icon(Icons.Default.Call, "Voice call") }
            }
            Box {
              IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
              DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text(if (c.isGroup) "Group info" else "View contact") }, { menu = false; nav.navigate("info/$chatId") })
                DropdownMenuItem({ Text("Search") }, { menu = false; searching = true })
                DropdownMenuItem({ Text("Starred messages") }, { menu = false; nav.navigate("starred?chat=$chatId") })
                val muted = Repo.uid in c.mutedBy
                DropdownMenuItem({ Text(if (muted) "Unmute notifications" else "Mute notifications") }, { menu = false; Repo.setMuted(chatId, !muted) })
                val pinned = Repo.uid in c.pinnedBy
                DropdownMenuItem({ Text(if (pinned) "Unpin chat" else "Pin chat") }, { menu = false; Repo.setPinned(chatId, !pinned) })
                DropdownMenuItem({ Text("Export chat") }, { menu = false; exportChat() })
                DropdownMenuItem({ Text("Clear chat") }, { menu = false; Repo.clearChat(chatId) })
                if (other != null) DropdownMenuItem({ Text(if (iBlocked) "Unblock" else "Block") }, { menu = false; Repo.setBlocked(other.uid, !iBlocked) })
              }
            }
          },
        )
      }
    },
  ) { padding ->
    Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
      if (uploads > 0) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Brand)
      Box(Modifier.weight(1f)) {
        LazyColumn(state = listState, reverseLayout = true, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
          items(rows, key = { r -> when (r) { is Row_.Day -> r.key; is Row_.Msg -> r.m.id } }) { r ->
            when (r) {
              is Row_.Day -> DayChip(r.label)
              is Row_.Msg -> if (r.m.type == "system") {
                SystemMessage(r.m.text, if (r.m.senderId.isBlank()) "" else ContactBook.displayName(users[r.m.senderId]))
              } else {
                val m = r.m
                val canReply = !m.deletedForEveryone && isMember && !iBlocked && !selectionMode
                SwipeRow(start = if (canReply) SwipeSpec(Icons.AutoMirrored.Filled.Reply, "Reply", Brand) { startReply(m) } else null) {
                  MessageBubble(
                    m = m, chat = c, users = users, first = r.first, highlight = search,
                    selected = m.id in selected,
                    selectionMode = selectionMode,
                    starred = m.id in starredIds,
                    focused = flashId == m.id || (searching && matches.getOrNull(matchIdx)?.let { rows.getOrNull(it) } == r),
                    fontScale = fontScale,
                    onClick = { if (selectionMode) { if (m.id in selected) selected.remove(m.id) else selected.add(m.id) } },
                    onLongPress = {
                      haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                      if (m.id in selected) selected.remove(m.id) else selected.add(m.id)
                    },
                    onDoubleTap = { if (!m.deletedForEveryone) Repo.react(chatId, m, "❤️") },
                    onQuoteClick = { id ->
                      val idx = rows.indexOfFirst { it is Row_.Msg && it.m.id == id }
                      if (idx >= 0) scope.launch { listState.animateScrollToItem(idx); flashId = id }
                      else focusId = id
                    },
                    onImageClick = { viewImage = it },
                  )
                }
              }
            }
          }
          if (rows.isEmpty() && search.isBlank()) item {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
              Column(
                Modifier.clip(RoundedCornerShape(20.dp)).background(colors.systemBubble).padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Icon(Icons.Default.Lock, null, tint = Brand, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(6.dp))
                Text("No messages yet", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("Say hi 👋 — tip: *bold*, _italic_, ~strike~ and `code` work here", fontSize = 12.5.sp, color = colors.muted)
              }
            }
          }
        }
        androidx.compose.animation.AnimatedVisibility(
          visible = showScrollDown, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut(),
          modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp),
        ) {
          Box {
            Box(
              Modifier.size(42.dp).shadow(4.dp, CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable { scope.launch { listState.animateScrollToItem(0) } },
              contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.KeyboardArrowDown, "Scroll to newest", tint = Brand) }
            if (newCount > 0) CountBadge(newCount, modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-6).dp))
          }
        }
      }

      // ----- bars above the composer -----
      replyTo?.let { r ->
        ComposerBanner(
          if (r.senderId == Repo.uid) "Replying to yourself" else "Replying to " + ContactBook.displayName(users[r.senderId]),
          previewOf(r.type, stripFormatting(r.text)), Icons.AutoMirrored.Filled.Reply,
        ) { replyTo = null }
      }
      editing?.let { e -> ComposerBanner("Editing message", e.text, Icons.Default.Edit) { editing = null; text = "" } }

      when {
        !isMember -> InfoBar("You can't send messages to this group because you're no longer a member.")
        iBlocked -> InfoBar("You blocked this contact. Tap to unblock.") { other?.let { Repo.setBlocked(it.uid, false) } }
        else -> Composer(
          text = text, onText = { text = it },
          recordingMs = recordingMs,
          showEmoji = showEmoji,
          enterToSend = enterToSend,
          onEmojiToggle = { showEmoji = !showEmoji; if (showEmoji) keyboard?.hide() else keyboard?.show() },
          onAttach = { showAttach = true },
          onCamera = {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) openCamera()
            else cameraPermission.launch(Manifest.permission.CAMERA)
          },
          onSend = { send() },
          hasMic = hasMic,
          onAskMic = { micPermission.launch(Manifest.permission.RECORD_AUDIO) },
          onRecordStart = {
            VoicePlayer.stop()
            if (recorder.start()) {
              recordingMs = 0
              scope.launch { while (recordingMs >= 0) { recordingMs = recorder.elapsedMs(); delay(200) } }
            }
          },
          onRecordEnd = { cancelled ->
            recordingMs = -1
            if (cancelled) recorder.cancel()
            else {
              val res = recorder.stop()
              if (res == null) Toast.makeText(context, "Hold to record, release to send", Toast.LENGTH_SHORT).show()
              else { val r = replyTo; replyTo = null; launchUpload { Repo.sendVoice(c, res.first, res.second, r) } }
            }
          },
        )
      }
      if (showEmoji && isMember && !iBlocked) EmojiPanel { e -> text += e }
    }
  }

  // ----- sheets & dialogs -----
  if (showAttach) ModalBottomSheet(onDismissRequest = { showAttach = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
    Text("Share", fontWeight = FontWeight.SemiBold, fontSize = 18.sp, modifier = Modifier.padding(start = 24.dp, bottom = 8.dp))
    Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp, 16.dp, 32.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
      AttachOption(Icons.AutoMirrored.Filled.InsertDriveFile, "Document", Color(0xFF1976F3)) { showAttach = false; pickDoc.launch(arrayOf("*/*")) }
      AttachOption(Icons.Default.CameraAlt, "Camera", Color(0xFFFF4D6D)) {
        showAttach = false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) openCamera()
        else cameraPermission.launch(Manifest.permission.CAMERA)
      }
      AttachOption(Icons.Default.Image, "Gallery", Color(0xFF00A3FF)) {
        showAttach = false; pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
      }
      AttachOption(Icons.Default.LocationOn, "Location", Color(0xFF11A37F)) {
        showAttach = false
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
          ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (granted) askLocation = true
        else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
      }
    }
  }

  if (askLocation) AlertDialog(
    onDismissRequest = { askLocation = false },
    title = { Text("Send your current location?") },
    text = { Text("Your phone's current position will be shared in this chat.") },
    confirmButton = {
      TextButton({
        askLocation = false
        val r = replyTo; replyTo = null
        launchUpload {
          val loc = Media.currentLocation(context) ?: error("Couldn't get your location. Turn on location and try again.")
          Repo.sendLocation(c, loc.latitude, loc.longitude, r)
        }
      }) { Text("Send") }
    },
    dismissButton = { TextButton({ askLocation = false }) { Text("Cancel") } },
  )

  pendingImage?.let { uri ->
    ImageSendDialog(uri, onDismiss = { pendingImage = null }) { caption ->
      pendingImage = null
      val r = replyTo; replyTo = null
      launchUpload { Repo.sendImage(context, c, uri, caption, r) }
    }
  }

  actionFor?.let { m ->
    val mine = m.senderId == Repo.uid
    ModalBottomSheet(onDismissRequest = { actionFor = null }, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
      if (!m.deletedForEveryone) Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(CircleShape).background(colors.chip).padding(6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
      ) {
        REACTIONS.forEach { e ->
          Text(
            e, fontSize = 28.sp,
            modifier = Modifier.clip(CircleShape)
              .background(if (m.reactions[Repo.uid] == e) Brand.copy(alpha = 0.25f) else Color.Transparent)
              .clickable { Repo.react(chatId, m, e); actionFor = null }.padding(8.dp),
          )
        }
      }
      Column(Modifier.padding(top = 8.dp, bottom = 24.dp)) {
        if (!m.deletedForEveryone && isMember && !iBlocked) SheetAction(Icons.AutoMirrored.Filled.Reply, "Reply") { startReply(m); actionFor = null }
        if (!m.deletedForEveryone && m.text.isNotBlank()) SheetAction(Icons.Default.ContentCopy, "Copy") { copyMessages(listOf(m)); actionFor = null }
        if (!m.deletedForEveryone) SheetAction(Icons.Default.Shortcut, "Forward") { forwardMsgs = listOf(m); actionFor = null }
        if (!m.deletedForEveryone) {
          val st = m.id in starredIds
          SheetAction(if (st) Icons.Default.Star else Icons.Default.StarBorder, if (st) "Unstar" else "Star") { LocalStore.setStarred(m, !st); actionFor = null }
        }
        if (mine && m.type == "text" && !m.deletedForEveryone && System.currentTimeMillis() - m.createdAt < 15 * 60_000) {
          SheetAction(Icons.Default.Edit, "Edit") { editing = m; replyTo = null; text = m.text; actionFor = null }
        }
        if (mine && !m.deletedForEveryone) SheetAction(Icons.Default.Info, "Message info") { infoFor = m; actionFor = null }
        SheetAction(Icons.Default.Delete, "Delete", danger = true) { deleteMsgs = listOf(m); actionFor = null }
      }
    }
  }

  infoFor?.let { m -> MessageInfoSheet(m, c, users) { infoFor = null } }

  if (deleteMsgs.isNotEmpty()) {
    val list = deleteMsgs
    val canEveryone = list.all { it.senderId == Repo.uid && !it.deletedForEveryone && System.currentTimeMillis() - it.createdAt < 48 * 3600_000L }
    AlertDialog(
      onDismissRequest = { deleteMsgs = emptyList() },
      title = { Text(if (list.size == 1) "Delete message?" else "Delete ${list.size} messages?") },
      confirmButton = {
        Column(horizontalAlignment = Alignment.End) {
          if (canEveryone) TextButton({ list.forEach { Repo.deleteForEveryone(c, it) }; deleteMsgs = emptyList() }) { Text("Delete for everyone", color = Danger) }
          TextButton({ list.forEach { Repo.deleteForMe(chatId, it); LocalStore.unstar(it.id) }; deleteMsgs = emptyList() }) { Text("Delete for me") }
          TextButton({ deleteMsgs = emptyList() }) { Text("Cancel") }
        }
      },
    )
  }

  if (forwardMsgs.isNotEmpty()) ForwardDialog(onDismiss = { forwardMsgs = emptyList() }) { targets ->
    forwardMsgs.forEach { Repo.forward(it, targets) }
    Toast.makeText(context, "Forwarded to ${targets.size} chat" + if (targets.size > 1) "s" else "", Toast.LENGTH_SHORT).show()
    forwardMsgs = emptyList()
  }

  viewImage?.let { url -> ImageViewer(url) { viewImage = null } }
}

// ---------------- message info ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageInfoSheet(m: Message, chat: Chat, users: Map<String, User>, onDismiss: () -> Unit) {
  val context = LocalContext.current
  val colors = LocalChatColors.current
  val others = chat.members.filter { it != Repo.uid }
  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
      Text("Message info", fontWeight = FontWeight.Bold, fontSize = 20.sp)
      Spacer(Modifier.height(12.dp))
      Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(BrandGradient).padding(14.dp)) {
        Column {
          Text(previewOf(m.type, stripFormatting(m.text)).ifBlank { "Message" }, color = Color.White, maxLines = 4, overflow = TextOverflow.Ellipsis)
          Text("Sent ${dayLabel(m.createdAt).lowercase()} at ${timeOf(context, m.createdAt)}", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
        }
      }
      Spacer(Modifier.height(16.dp))
      val read = others.filter { (chat.read[it] ?: 0) >= m.createdAt }
      val delivered = others.filter { it !in read && (chat.delivered[it] ?: 0) >= m.createdAt }
      val pending = others.filter { it !in read && it !in delivered }
      InfoGroup("Read by", Icons.Default.DoneAll, ReadBlue, read, users)
      InfoGroup("Delivered to", Icons.Default.DoneAll, colors.muted, delivered, users)
      InfoGroup("Not delivered yet", Icons.Default.Done, colors.muted, pending, users)
      Text(
        "People who turned off read receipts show as delivered.",
        fontSize = 12.sp, color = colors.muted, modifier = Modifier.padding(top = 10.dp),
      )
    }
  }
}

@Composable
private fun InfoGroup(title: String, icon: ImageVector, tint: Color, uids: List<String>, users: Map<String, User>) {
  if (uids.isEmpty()) return
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)) {
    Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text("$title · ${uids.size}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
  }
  uids.forEach { uid ->
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
      com.chatapp.messenger.ui.common.Avatar(users[uid]?.photoUrl, ContactBook.displayName(users[uid]), 34.dp)
      Spacer(Modifier.width(12.dp))
      Text(ContactBook.displayName(users[uid]), fontSize = 15.sp)
    }
  }
  HorizontalDivider(Modifier.padding(top = 6.dp), color = LocalChatColors.current.divider)
}

// ---------------- composer ----------------

@Composable
private fun Composer(
  text: String,
  onText: (String) -> Unit,
  recordingMs: Long,
  showEmoji: Boolean,
  enterToSend: Boolean,
  onEmojiToggle: () -> Unit,
  onAttach: () -> Unit,
  onCamera: () -> Unit,
  onSend: () -> Unit,
  hasMic: Boolean,
  onAskMic: () -> Unit,
  onRecordStart: () -> Unit,
  onRecordEnd: (cancelled: Boolean) -> Unit,
) {
  val colors = LocalChatColors.current
  val hasMicState by rememberUpdatedState(hasMic)
  val startState by rememberUpdatedState(onRecordStart)
  val endState by rememberUpdatedState(onRecordEnd)
  val askState by rememberUpdatedState(onAskMic)
  var slide by remember { mutableStateOf(0f) }

  Row(
    Modifier.fillMaxWidth().background(colors.topBar).padding(horizontal = 8.dp, vertical = 8.dp),
    verticalAlignment = Alignment.Bottom,
  ) {
    Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp)).background(colors.searchField)) {
      if (recordingMs >= 0) {
        Row(Modifier.padding(horizontal = 16.dp).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.size(10.dp).clip(CircleShape).background(Danger))
          Spacer(Modifier.width(10.dp))
          Text(formatDuration(recordingMs), fontSize = 16.sp, fontWeight = FontWeight.Medium)
          Spacer(Modifier.weight(1f))
          Text(if (slide < -200) "Release to cancel" else "‹ Slide to cancel", color = if (slide < -200) Danger else colors.muted)
        }
      } else Row(verticalAlignment = Alignment.Bottom) {
        IconButton(onEmojiToggle) { Icon(if (showEmoji) Icons.Default.Keyboard else Icons.Default.EmojiEmotions, "Emoji", tint = colors.muted) }
        BasicTextField(
          value = text, onValueChange = onText, maxLines = 6, cursorBrush = SolidColor(Brand),
          textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.5.sp),
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (enterToSend) ImeAction.Send else ImeAction.Default,
          ),
          keyboardActions = KeyboardActions(onSend = { onSend() }),
          decorationBox = { inner -> Box { if (text.isEmpty()) Text("Message", color = colors.muted, fontSize = 16.5.sp); inner() } },
          modifier = Modifier.weight(1f).padding(vertical = 12.dp),
        )
        IconButton(onAttach) { Icon(Icons.Default.AttachFile, "Attach", tint = colors.muted) }
        if (text.isEmpty()) IconButton(onCamera) { Icon(Icons.Default.CameraAlt, "Camera", tint = colors.muted) }
      }
    }
    Spacer(Modifier.width(8.dp))
    val sendMode = text.isNotBlank()
    Box(
      Modifier.size(48.dp).shadow(6.dp, CircleShape, ambientColor = Brand, spotColor = Brand).clip(CircleShape)
        .background(if (recordingMs >= 0) androidx.compose.ui.graphics.Brush.linearGradient(listOf(Danger, Danger)) else BrandGradient)
        .then(
          if (sendMode) Modifier.clickable(onClick = onSend)
          else Modifier.pointerInput(Unit) {
            awaitEachGesture {
              val down = awaitFirstDown()
              if (!hasMicState) { askState(); return@awaitEachGesture }
              startState()
              slide = 0f
              while (true) {
                val ev = awaitPointerEvent()
                val change = ev.changes.firstOrNull { it.id == down.id } ?: break
                slide = change.position.x - down.position.x
                change.consume()
                if (!change.pressed) break
              }
              endState(slide < -200)
              slide = 0f
            }
          }
        ),
      contentAlignment = Alignment.Center,
    ) {
      Icon(if (sendMode) Icons.AutoMirrored.Filled.Send else Icons.Default.Mic, if (sendMode) "Send" else "Hold to record", tint = Color.White)
    }
  }
}

@Composable
private fun ComposerBanner(title: String, body: String, icon: ImageVector, onClose: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().background(LocalChatColors.current.topBar).padding(start = 12.dp, top = 8.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(Modifier.width(4.dp).height(38.dp).clip(CircleShape).background(BrandGradient))
    Spacer(Modifier.width(10.dp))
    Icon(icon, null, tint = Brand, modifier = Modifier.size(18.dp))
    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
      Text(title, color = Brand, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
      Text(body, color = LocalChatColors.current.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    IconButton(onClose) { Icon(Icons.Default.Close, "Cancel") }
  }
}

@Composable
private fun InfoBar(text: String, onClick: (() -> Unit)? = null) {
  Text(
    text, color = LocalChatColors.current.muted, fontSize = 14.sp,
    modifier = Modifier.fillMaxWidth().background(LocalChatColors.current.topBar)
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(18.dp).navigationBarsPadding(),
  )
}

@Composable
private fun EmojiPanel(onPick: (String) -> Unit) {
  LazyVerticalGrid(
    columns = GridCells.Adaptive(46.dp),
    modifier = Modifier.fillMaxWidth().height(260.dp).background(LocalChatColors.current.topBar),
    contentPadding = PaddingValues(8.dp),
  ) {
    items(EMOJIS) { e ->
      Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).clickable { onPick(e) }, contentAlignment = Alignment.Center) { Text(e, fontSize = 26.sp) }
    }
  }
}

@Composable
private fun AttachOption(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
  Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(8.dp)) {
    Box(
      Modifier.size(58.dp).clip(RoundedCornerShape(18.dp))
        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(color, color.copy(alpha = 0.7f)))),
      contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White) }
    Spacer(Modifier.height(6.dp))
    Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
  }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, danger: Boolean = false, onClick: () -> Unit) {
  val tint = if (danger) Danger else MaterialTheme.colorScheme.onSurface
  ListItem(
    headlineContent = { Text(label, color = tint) },
    leadingContent = { Icon(icon, null, tint = if (danger) Danger else Brand) },
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    modifier = Modifier.clickable(onClick = onClick),
  )
}

@Composable
fun ImageViewer(url: String, onClose: () -> Unit) {
  Dialog(onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
      AsyncImage(url, "Photo", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
      IconButton(onClose, Modifier.align(Alignment.TopStart).padding(top = 32.dp)) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
    }
  }
}

@Composable
private fun ImageSendDialog(uri: Uri, onDismiss: () -> Unit, onSend: (String) -> Unit) {
  var caption by remember { mutableStateOf("") }
  Dialog(onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Column(Modifier.fillMaxSize().background(Color.Black).imePadding()) {
      IconButton(onDismiss, Modifier.padding(top = 32.dp)) { Icon(Icons.Default.Close, "Cancel", tint = Color.White) }
      AsyncImage(uri, "Preview", contentScale = ContentScale.Fit, modifier = Modifier.weight(1f).fillMaxWidth())
      Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
          caption, { caption = it }, placeholder = { Text("Add a caption…") }, maxLines = 3,
          modifier = Modifier.weight(1f), shape = RoundedCornerShape(24.dp),
          colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Brand,
          ),
        )
        Spacer(Modifier.width(8.dp))
        GradientCircleButton(Icons.AutoMirrored.Filled.Send, "Send", size = 52.dp) { onSend(caption.trim()) }
      }
    }
  }
}

@Composable
fun ForwardDialog(onDismiss: () -> Unit, onForward: (List<Chat>) -> Unit) {
  val chats by Session.chats.collectAsState()
  val users by Session.users.collectAsState()
  val picked = remember { mutableStateListOf<String>() }
  var q by remember { mutableStateOf("") }
  val list = chats.sortedByDescending { it.lastMessage?.ts ?: it.updatedAt }
    .filter { q.isBlank() || chatTitle(it, users).contains(q, ignoreCase = true) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Forward to…") },
    text = {
      Column {
        BasicTextField(
          q, { q = it }, singleLine = true, cursorBrush = SolidColor(Brand),
          textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
          decorationBox = { inner -> Box { if (q.isEmpty()) Text("Search chats", color = LocalChatColors.current.muted); inner() } },
          modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LocalChatColors.current.searchField).padding(12.dp),
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.heightIn(max = 380.dp)) {
          items(list, key = { it.id }) { chat ->
            Row(
              Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .clickable { if (chat.id in picked) picked.remove(chat.id) else if (picked.size < 5) picked.add(chat.id) }.padding(vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              ChatAvatar(chat, users, 40.dp)
              Spacer(Modifier.width(12.dp))
              Text(chatTitle(chat, users), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
              Checkbox(chat.id in picked, onCheckedChange = null)
            }
          }
        }
        Text("Up to 5 chats", fontSize = 12.sp, color = LocalChatColors.current.muted)
      }
    },
    confirmButton = {
      TextButton(enabled = picked.isNotEmpty(), onClick = { onForward(chats.filter { it.id in picked }) }) {
        Icon(Icons.Default.Check, null); Text(" Send")
      }
    },
    dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
  )
}
