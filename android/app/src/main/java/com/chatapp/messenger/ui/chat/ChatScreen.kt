package com.chatapp.messenger.ui.chat

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material.icons.filled.Info
import android.Manifest
import android.content.ClipData
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Shortcut
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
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
import com.chatapp.messenger.data.Media
import com.chatapp.messenger.data.Message
import com.chatapp.messenger.data.Prefs
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import com.chatapp.messenger.data.VoicePlayer
import com.chatapp.messenger.data.VoiceRecorder
import com.chatapp.messenger.data.previewOf
import com.chatapp.messenger.push.Notifications
import com.chatapp.messenger.ui.common.ChatAvatar
import com.chatapp.messenger.ui.common.Delivery
import com.chatapp.messenger.ui.common.deliveryOf
import com.chatapp.messenger.ui.common.chatTitle
import com.chatapp.messenger.ui.common.dayLabel
import com.chatapp.messenger.ui.common.formatDuration
import com.chatapp.messenger.ui.common.lastSeenText
import com.chatapp.messenger.ui.common.sameDay
import com.chatapp.messenger.ui.home.rememberTypers
import com.chatapp.messenger.ui.theme.Brand
import com.chatapp.messenger.ui.theme.LocalChatColors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import java.io.File

val EMOJIS = ("😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😋 😛 😝 😜 🤪 🤨 🧐 🤓 😎 🤩 🥳 😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🤭 🤫 🤥 😶 😐 😑 😬 🙄 😯 😦 😧 😮 😲 🥱 😴 🤤 😪 😵 🤐 🥴 🤢 🤮 🤧 😷 🤒 🤕 🤑 🤠 😈 👻 💀 👽 🤖 💩 " +
  "👋 🤚 ✋ 🖖 👌 🤌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 👐 🤲 🤝 🙏 💪 " +
  "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 💯 ✨ ⭐ 🌟 🔥 💥 🎉 🎊 🎁 🎂 🍰 ☕ 🍕 🍔 🍟 🍿 🍩 🍪 🍫 🥂 ⚽ 🏏 🏀 🎮 🎵 🎶 📷 📞 💻 📱 ✅ ❌ ❓ ❗ 💤 🙈 🙉 🙊 🐶 🐱 🐼 🦁 🐵 🌹 🌸 🌈 ☀️ 🌙 ⚡ ☔")
  .split(" ").filter { it.isNotBlank() }

private val REACTIONS = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

private sealed interface Row_ {
  data class Day(val label: String, val key: String) : Row_
  data class Msg(val m: Message, val first: Boolean) : Row_
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class)
@Composable
fun ChatScreen(nav: NavController, chatId: String) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val keyboard = LocalSoftwareKeyboardController.current
  val clipboard = LocalClipboard.current
  val colors = LocalChatColors.current

  val chat by remember(chatId) { Repo.chatFlow(chatId) }.collectAsState(Session.chats.value.firstOrNull { it.id == chatId })
  val users by Session.users.collectAsState()
  val meUser by Session.me.collectAsState()
  // How many recent messages to load; grows by 60 when you scroll up. One listener that switches
  // to the bigger query, so the list no longer goes blank and jumps while older messages load.
  val limitFlow = remember(chatId) { MutableStateFlow(60L) }
  val limit by limitFlow.collectAsState()
  val messages by remember(chatId) { limitFlow.flatMapLatest { Repo.messagesFlow(chatId, it) } }.collectAsState(emptyList())

  var text by remember(chatId) { mutableStateOf(com.chatapp.messenger.data.LocalStore.draft(chatId)) }
  var replyTo by remember { mutableStateOf<Message?>(null) }
  var editing by remember { mutableStateOf<Message?>(null) }
  var actionFor by remember { mutableStateOf<Message?>(null) }
  var forwardMsg by remember { mutableStateOf<Message?>(null) }
  var deleteMsg by remember { mutableStateOf<Message?>(null) }
  var viewImage by remember { mutableStateOf<String?>(null) }
  var pendingImage by remember { mutableStateOf<Uri?>(null) }
  var pendingVideo by remember { mutableStateOf<Uri?>(null) }
  var cameraChoice by remember { mutableStateOf(false) }
  var showEmoji by remember { mutableStateOf(false) }
  var showAttach by remember { mutableStateOf(false) }
  var menu by remember { mutableStateOf(false) }
  var searching by remember { mutableStateOf(false) }
  var muteDialog by remember { mutableStateOf(false) }
  var showPoll by remember { mutableStateOf(false) }
  var disappearDialog by remember { mutableStateOf(false) }
  var viewOnceMsg by remember { mutableStateOf<Message?>(null) }
  var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }
  var search by remember { mutableStateOf("") }
  var uploads by remember { mutableIntStateOf(0) }
  var askLocation by remember { mutableStateOf(false) }
  var recordingMs by remember { mutableLongStateOf(-1L) }
  val recorder = remember { VoiceRecorder(context) }
  val listState = rememberLazyListState()
  val wallpaper = remember { Prefs.wallpaper(context) }
  val wallpaperImage = remember { Prefs.wallpaperImage(context) }

  // ----- lifecycle: open chat, read receipts, typing -----
  val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
  val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
  DisposableEffect(chatId) {
    Repo.openChatId = chatId
    Notifications.cancelChat(context, chatId)
    onDispose {
      if (Repo.openChatId == chatId) Repo.openChatId = null
      Repo.setTyping(chatId, false)
      VoicePlayer.stop()
      recorder.cancel()
    }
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
  LaunchedEffect(text, editing) { if (editing == null) com.chatapp.messenger.data.LocalStore.setDraft(chatId, text) }
  var unseen by remember { mutableIntStateOf(0) }
  var infoMsg by remember { mutableStateOf<Message?>(null) }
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
  LaunchedEffect(messages, now) { Repo.sweepExpired(c, messages); Repo.sweepOpenedViewOnce(c, messages) }
  val visible = remember(messages, clearedAt, search, now) {
    messages.filter { it.createdAt > clearedAt && Repo.uid !in it.deletedFor && (it.expiresAt == 0L || it.expiresAt > now) }
      .filter { search.isBlank() || (!it.deletedForEveryone && it.text.contains(search, ignoreCase = true)) }
  }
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
  // Load older messages when scrolled to the top.
  LaunchedEffect(listState, rows.size) {
    snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { idx ->
      if (idx >= rows.size - 4 && messages.size >= limit) limitFlow.value = limit + 60
    }
  }
  // Jump to the newest message when I send one.
  LaunchedEffect(messages.lastOrNull()?.id) {
    val last = messages.lastOrNull() ?: return@LaunchedEffect
    if (last.senderId == Repo.uid || listState.firstVisibleItemIndex <= 2) listState.animateScrollToItem(0)
    else unseen++
  }
  LaunchedEffect(listState.firstVisibleItemIndex) { if (listState.firstVisibleItemIndex <= 2) unseen = 0 }
  val showScrollDown by remember { derivedStateOf { listState.firstVisibleItemIndex > 4 } }

  // ----- launchers -----
  fun launchUpload(block: suspend () -> Unit) {
    uploads++
    scope.launch {
      try { block() } catch (e: Exception) {
        Toast.makeText(context, e.localizedMessage ?: "Upload failed", Toast.LENGTH_LONG).show()
      } finally { uploads-- }
    }
  }
  val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
    when {
      uris.size == 1 -> pendingImage = uris.first()
      uris.size > 1 -> {
        val r = replyTo; replyTo = null
        launchUpload { uris.forEachIndexed { i, u -> Repo.sendImage(context, c, u, "", if (i == 0) r else null) } }
      }
    }
  }
  val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) pendingVideo = uri
  }
  val pickDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) { val r = replyTo; replyTo = null; launchUpload { Repo.sendDocument(context, c, uri, r) } }
  }
  var cameraUri by remember { mutableStateOf<Uri?>(null) }
  var cameraVideoFile by remember { mutableStateOf<String?>(null) }
  var cameraVideo by remember { mutableStateOf(false) }
  val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) pendingImage = cameraUri }
  // Record a clip with the phone's camera app, then show it with a caption box before sending.
  val recordVideo = rememberLauncherForActivityResult(com.chatapp.messenger.data.RecordVideo()) { res ->
    val f = cameraVideoFile?.let { File(it) }
    when {
      !res.ok -> f?.delete()
      f != null && f.length() > 0 -> pendingVideo = cameraUri
      res.returned != null -> pendingVideo = res.returned
      else -> Toast.makeText(context, "Couldn't record the video", Toast.LENGTH_SHORT).show()
    }
  }
  fun openCamera() {
    try {
      if (cameraVideo) {
        val f = File(context.cacheDir, "camera_${System.currentTimeMillis()}.mp4")
        cameraVideoFile = f.absolutePath
        cameraUri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
        recordVideo.launch(cameraUri!!)
      } else {
        val f = File(context.cacheDir, "camera_${System.currentTimeMillis()}.jpg")
        cameraUri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
        takePhoto.launch(cameraUri!!)
      }
    } catch (_: android.content.ActivityNotFoundException) {
      Toast.makeText(context, "No camera app found on this phone", Toast.LENGTH_LONG).show()
    }
  }
  val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) openCamera() }
  fun startCamera(video: Boolean) {
    cameraChoice = false
    cameraVideo = video
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) openCamera()
    else cameraPermission.launch(Manifest.permission.CAMERA)
  }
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
    else {
      val mentions = if (c.isGroup) c.members.filter { it != Repo.uid && t.contains("@" + ContactBook.displayName(users[it])) } else emptyList()
      Repo.sendText(c, t, replyTo, mentions = mentions); replyTo = null
    }
    text = ""
  }

  BackHandler(showEmoji || searching || editing != null) {
    when {
      showEmoji -> showEmoji = false
      searching -> { searching = false; search = "" }
      else -> { editing = null; text = "" }
    }
  }

  Scaffold(
    topBar = {
      if (searching) {
        TopAppBar(
          navigationIcon = { IconButton({ searching = false; search = "" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
          title = {
            BasicTextField(
              search, { search = it }, singleLine = true, cursorBrush = SolidColor(Brand),
              textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
              decorationBox = { inner -> if (search.isEmpty()) Text("Search…", color = colors.muted); inner() },
            )
          },
          actions = { if (search.isNotBlank()) Text(if (visible.isEmpty()) "No results" else "${visible.size} found", color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(end = 16.dp)) },
        )
      } else TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.topBar),
        navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        title = {
          Row(Modifier.clickable { nav.navigate("info/$chatId") }, verticalAlignment = Alignment.CenterVertically) {
            ChatAvatar(c, users, 38.dp)
            Spacer(Modifier.width(10.dp))
            Column {
              Text(chatTitle(c, users), fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
              val typers = rememberTypers(c)
              val sub = when {
                typers.isNotEmpty() -> if (c.isGroup) "${ContactBook.displayName(users[typers.first()])} is typing…" else "typing…"
                c.isGroup -> c.members.map { ContactBook.displayName(users[it]) }.sortedBy { it == "You" }.joinToString(", ")
                blockedMe || iBlocked -> ""
                else -> lastSeenText(context, other)
              }
              if (sub.isNotBlank()) Text(sub, fontSize = 13.sp, color = if (typers.isNotEmpty()) Brand else colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
              DropdownMenuItem({ Text("Starred messages") }, { menu = false; nav.navigate("starred/$chatId") })
              if (isMember) DropdownMenuItem(
                { Text("Disappearing messages" + if (c.disappearAfter > 0) " · " + com.chatapp.messenger.data.disappearLabel(c.disappearAfter) else "") },
                { menu = false; disappearDialog = true },
              )
              val muted = com.chatapp.messenger.ui.common.isMuted(c)
              DropdownMenuItem({ Text(if (muted) "Unmute notifications" else "Mute notifications") }, {
                menu = false
                if (muted) com.chatapp.messenger.ui.common.unmute(c) else muteDialog = true
              })
              DropdownMenuItem({ Text("Export chat") }, {
                menu = false
                scope.launch {
                  val all = Repo.fetchAllMessages(chatId).filter { Repo.uid !in it.deletedFor && it.createdAt > clearedAt }
                  val fmt = java.text.SimpleDateFormat("d MMM yyyy, h:mm a", java.util.Locale.getDefault())
                  val body = all.joinToString("\n") { m ->
                    val who = if (m.senderId == Repo.uid) "You" else ContactBook.displayName(users[m.senderId])
                    "[" + fmt.format(java.util.Date(m.createdAt)) + "] " + who + ": " + (if (m.deletedForEveryone) "(deleted)" else m.text.ifBlank { previewOf(m.type, m.text) })
                  }
                  val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, body)
                    putExtra(android.content.Intent.EXTRA_SUBJECT, "Chat with " + chatTitle(c, users))
                  }
                  context.startActivity(android.content.Intent.createChooser(send, "Export chat"))
                }
              })
              DropdownMenuItem({ Text("Clear chat") }, { menu = false; Repo.clearChat(chatId) })
              if (other != null) DropdownMenuItem({ Text(if (iBlocked) "Unblock" else "Block") }, { menu = false; Repo.setBlocked(other.uid, !iBlocked) })
            }
          }
        },
      )
    },
  ) { padding ->
    Column(
      Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()
        .background(if (wallpaper != 0L) Color(wallpaper) else colors.chatBackground),
    ) {
      if (uploads > 0) {
        val videoProgress by com.chatapp.messenger.data.VideoCompress.progress.collectAsState()
        val vp = videoProgress
        if (vp != null) {
          LinearProgressIndicator({ vp / 100f }, Modifier.fillMaxWidth(), color = Brand)
          Text(
            "Preparing video… $vp%", fontSize = 12.sp, color = colors.muted,
            modifier = Modifier.fillMaxWidth().background(colors.chatBackground.copy(alpha = 0.85f)).padding(horizontal = 12.dp, vertical = 2.dp),
          )
        } else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Brand)
      }
      Box(Modifier.weight(1f)) {
        if (wallpaperImage != null) AsyncImage(
          model = wallpaperImage, contentDescription = null, contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        val baseDensity = androidx.compose.ui.platform.LocalDensity.current
        val msgScale by com.chatapp.messenger.data.LocalStore.fontScale.collectAsState()
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(baseDensity.density, baseDensity.fontScale * msgScale)) {
        LazyColumn(state = listState, reverseLayout = true, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
          items(rows, key = { r -> when (r) { is Row_.Day -> r.key; is Row_.Msg -> r.m.id } }) { r ->
            Box(Modifier.animateItem()) { when (r) {
              is Row_.Day -> DayChip(r.label)
              is Row_.Msg -> if (r.m.type == "system") {
                SystemMessage(r.m.text, if (r.m.senderId.isBlank()) "" else ContactBook.displayName(users[r.m.senderId]))
              } else SwipeToReply(enabled = isMember && !r.m.deletedForEveryone, onReply = { replyTo = r.m; editing = null }) { MessageBubble(
                // Only the values this bubble shows are passed in, so a bubble is redrawn only when
                // they change, not every time someone types or a contact's online status updates.
                m = r.m, isGroup = c.isGroup,
                senderName = if (c.isGroup) ContactBook.displayName(users[r.m.senderId]) else "",
                replySenderName = r.m.replyTo?.let { ContactBook.displayName(users[it.senderId]) }.orEmpty(),
                delivery = if (r.m.senderId == Repo.uid) deliveryOf(c, r.m.createdAt, r.m.pending) else Delivery.Read,
                first = r.first, highlight = search,
                selected = actionFor?.id == r.m.id,
                onLongPress = { actionFor = r.m },
                onDoubleTap = { if (!r.m.deletedForEveryone) Repo.react(chatId, r.m, "❤️") },
                onQuoteClick = { id ->
                  val idx = rows.indexOfFirst { it is Row_.Msg && it.m.id == id }
                  if (idx >= 0) scope.launch { listState.animateScrollToItem(idx) }
                  else Toast.makeText(context, "Original message isn't loaded", Toast.LENGTH_SHORT).show()
                },
                onImageClick = { viewImage = it },
                onVote = { i -> if (isMember) Repo.vote(chatId, r.m, i) },
                onViewOnce = { viewOnceMsg = r.m },
              ) }
            } }
          }
          if (rows.isEmpty() && search.isBlank()) item {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
              Text(
                "🔒 Messages are stored securely in your Chat App account. Say hi!",
                fontSize = 12.5.sp, color = colors.muted,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(colors.systemBubble).padding(10.dp),
              )
            }
          }
        }
        }
        if (showScrollDown) SmallFloatingActionButton(
          { scope.launch { listState.animateScrollToItem(0) } },
          modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
          containerColor = MaterialTheme.colorScheme.surface,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = if (unseen > 0) 10.dp else 0.dp)) {
            if (unseen > 0) Text("$unseen", fontWeight = FontWeight.Bold, color = Brand, fontSize = 13.sp)
            Icon(Icons.Default.KeyboardArrowDown, "Scroll down")
          }
        }
      }

      // ----- bars above the composer -----
      replyTo?.let { r ->
        ComposerBanner(ContactBook.displayName(users[r.senderId]), previewOf(r.type, r.text), Icons.AutoMirrored.Filled.Reply) { replyTo = null }
      }
      editing?.let { e -> ComposerBanner("Edit message", e.text, Icons.Default.Edit) { editing = null; text = "" } }

      if (c.isGroup && isMember && editing == null) mentionQuery(text)?.let { q ->
        MentionBar(c.members.mapNotNull { users[it] }, q) { u ->
          text = text.substring(0, text.lastIndexOf('@')) + "@" + ContactBook.displayName(u) + " "
        }
      }
      when {
        !isMember -> InfoBar("You can't send messages to this group because you're no longer a member.")
        iBlocked -> InfoBar("You blocked this contact. Tap to unblock.") { other?.let { Repo.setBlocked(it.uid, false) } }
        else -> Composer(
          text = text, onText = { text = it },
          recordingMs = recordingMs,
          showEmoji = showEmoji,
          onEmojiToggle = { showEmoji = !showEmoji; if (showEmoji) keyboard?.hide() else keyboard?.show() },
          onAttach = { showAttach = true },
          onCamera = { cameraChoice = true },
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
      if (showEmoji && isMember && !iBlocked) EmojiStickerPanel(
        onEmoji = { e -> text += e },
        onSticker = { uri -> val r = replyTo; replyTo = null; launchUpload { Repo.sendSticker(context, c, uri, r) } },
      )
    }
  }

  // ----- sheets & dialogs -----
  if (showAttach) ModalBottomSheet(onDismissRequest = { showAttach = false }) {
    Column(Modifier.fillMaxWidth().padding(16.dp, 8.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
      AttachOption(Icons.AutoMirrored.Filled.InsertDriveFile, "Document", Color(0xFF1976F3)) { showAttach = false; pickDoc.launch(arrayOf("*/*")) }
      AttachOption(Icons.Default.CameraAlt, "Camera", Color(0xFFFF2E74)) {
        showAttach = false
        cameraChoice = true
      }
      AttachOption(Icons.Default.Image, "Photos", Color(0xFF00B8A9)) {
        showAttach = false; pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
      }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
      AttachOption(Icons.Default.Videocam, "Video", Color(0xFFF97316)) {
        showAttach = false; pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
      }
      AttachOption(Icons.Default.LocationOn, "Location", Color(0xFF1FA855)) {
        showAttach = false
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
          ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (granted) askLocation = true
        else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
      }
      AttachOption(Icons.Default.Poll, "Poll", Color(0xFF14B8A6)) { showAttach = false; showPoll = true }
    }
    }
  }

  if (showPoll) PollDialog(onDismiss = { showPoll = false }) { q, options ->
    showPoll = false
    Repo.sendPoll(c, q, options)
  }

  if (disappearDialog) DisappearingDialog(c.disappearAfter, onDismiss = { disappearDialog = false }) { ms ->
    disappearDialog = false
    if (ms != c.disappearAfter) Repo.setDisappearing(c, ms)
  }

  viewOnceMsg?.let { m -> ViewOnceViewer(chatId, m) { viewOnceMsg = null } }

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

  // Camera: take a photo or record a video.
  if (cameraChoice) ModalBottomSheet(onDismissRequest = { cameraChoice = false }) {
    Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp, 16.dp, 32.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
      AttachOption(Icons.Default.CameraAlt, "Photo", Color(0xFFFF2E74)) { startCamera(video = false) }
      AttachOption(Icons.Default.Videocam, "Video", Color(0xFFF97316)) { startCamera(video = true) }
    }
  }

  pendingVideo?.let { uri ->
    VideoSendDialog(uri, onDismiss = { pendingVideo = null }) { caption ->
      pendingVideo = null
      val r = replyTo; replyTo = null
      launchUpload { Repo.sendVideo(context, c, uri, caption, r) }
    }
  }

  pendingImage?.let { uri ->
    ImageSendDialog(uri, onDismiss = { pendingImage = null }) { caption, once ->
      pendingImage = null
      val r = replyTo; replyTo = null
      launchUpload { Repo.sendImage(context, c, uri, caption, r, viewOnce = once) }
    }
  }

  actionFor?.let { m ->
    val mine = m.senderId == Repo.uid
    ModalBottomSheet(onDismissRequest = { actionFor = null }) {
      if (!m.deletedForEveryone) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        REACTIONS.forEach { e ->
          Text(
            e, fontSize = 30.sp,
            modifier = Modifier.clip(CircleShape)
              .background(if (m.reactions[Repo.uid] == e) Brand.copy(alpha = 0.25f) else Color.Transparent)
              .clickable { Repo.react(chatId, m, e); actionFor = null }.padding(8.dp),
          )
        }
      }
      Column(Modifier.padding(bottom = 24.dp)) {
        if (!m.deletedForEveryone && isMember) SheetAction(Icons.AutoMirrored.Filled.Reply, "Reply") { replyTo = m; editing = null; actionFor = null }
        if (!m.deletedForEveryone) {
          val starred = Repo.uid in m.starredBy
          SheetAction(Icons.Default.Star, if (starred) "Unstar" else "Star") { Repo.setStarred(chatId, m, !starred); actionFor = null }
        }
        if (!m.deletedForEveryone && m.text.isNotBlank()) SheetAction(Icons.Default.ContentCopy, "Copy") {
          scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("message", m.text))) }
          actionFor = null
        }
        if (m.type == "sticker" && !m.deletedForEveryone && m.mediaUrl.isNotBlank()) SheetAction(Icons.Default.BookmarkAdd, "Save sticker") {
          actionFor = null
          scope.launch {
            try {
              val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                if (com.chatapp.messenger.data.Blobs.isBlob(m.mediaUrl)) com.chatapp.messenger.data.Blobs.file(m.mediaUrl).readBytes()
                else error("This sticker can't be saved")
              }
              com.chatapp.messenger.data.Stickers.save(context, bytes, com.chatapp.messenger.data.Stickers.mimeOf(bytes) ?: "image/webp")
              Toast.makeText(context, "Sticker saved. Find it under Stickers next to the emoji.", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
              Toast.makeText(context, e.localizedMessage ?: "Couldn't save the sticker", Toast.LENGTH_LONG).show()
            }
          }
        }
        if (mine && !m.deletedForEveryone) SheetAction(Icons.Default.Info, "Info") { infoMsg = m; actionFor = null }
        if (!m.deletedForEveryone && !m.viewOnce && m.type != "poll") SheetAction(Icons.Default.Shortcut, "Forward") { forwardMsg = m; actionFor = null }
        if (mine && m.type == "text" && !m.deletedForEveryone && System.currentTimeMillis() - m.createdAt < 15 * 60_000) {
          SheetAction(Icons.Default.Edit, "Edit") { editing = m; replyTo = null; text = m.text; actionFor = null }
        }
        SheetAction(Icons.Default.Delete, "Delete") { deleteMsg = m; actionFor = null }
      }
    }
  }

  infoMsg?.let { m ->
    val fmt = java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.getDefault())
    AlertDialog(
      onDismissRequest = { infoMsg = null },
      title = { Text("Message info") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Sent " + fmt.format(java.util.Date(m.createdAt)))
          c.members.filter { it != Repo.uid }.forEach { uid ->
            val readTs = c.read[uid] ?: 0L
            Text(ContactBook.displayName(users[uid]) + ": " + if (readTs >= m.createdAt) "Read" else "Delivered", color = colors.muted)
          }
        }
      },
      confirmButton = { TextButton({ infoMsg = null }) { Text("OK") } },
    )
  }

  deleteMsg?.let { m ->
    val canEveryone = m.senderId == Repo.uid && !m.deletedForEveryone && System.currentTimeMillis() - m.createdAt < 48 * 3600_000L
    AlertDialog(
      onDismissRequest = { deleteMsg = null },
      title = { Text("Delete message?") },
      confirmButton = {
        Column(horizontalAlignment = Alignment.End) {
          if (canEveryone) TextButton({ Repo.deleteForEveryone(c, m); deleteMsg = null }) { Text("Delete for everyone") }
          TextButton({ Repo.deleteForMe(chatId, m); deleteMsg = null }) { Text("Delete for me") }
          TextButton({ deleteMsg = null }) { Text("Cancel") }
        }
      },
    )
  }

  forwardMsg?.let { m -> ForwardDialog(onDismiss = { forwardMsg = null }) { targets -> Repo.forward(m, targets); forwardMsg = null; Toast.makeText(context, "Forwarded", Toast.LENGTH_SHORT).show() } }

  viewImage?.let { url -> ImageViewer(url) { viewImage = null } }
}

// ---------------- composer ----------------

@Composable
private fun Composer(
  text: String,
  onText: (String) -> Unit,
  recordingMs: Long,
  showEmoji: Boolean,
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

  Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.Bottom) {
    val enterSend by com.chatapp.messenger.data.LocalStore.enterToSend.collectAsState()
    Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) {
      if (recordingMs >= 0) {
        Row(Modifier.padding(horizontal = 16.dp).height(50.dp), verticalAlignment = Alignment.CenterVertically) {
          Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFEA0038)))
          Spacer(Modifier.width(10.dp))
          Text(formatDuration(recordingMs), fontSize = 16.sp)
          Spacer(Modifier.weight(1f))
          Text(if (slide < -200) "Release to cancel" else "‹ Slide to cancel", color = colors.muted)
        }
      } else Row(verticalAlignment = Alignment.Bottom) {
        IconButton(onEmojiToggle) { Icon(if (showEmoji) Icons.Default.Keyboard else Icons.Default.EmojiEmotions, "Emoji", tint = colors.muted) }
        BasicTextField(
          value = text, onValueChange = onText, maxLines = 6, cursorBrush = SolidColor(Brand),
          textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp),
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (enterSend) androidx.compose.ui.text.input.ImeAction.Send else androidx.compose.ui.text.input.ImeAction.Default),
          keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { onSend() }),
          decorationBox = { inner -> Box { if (text.isEmpty()) Text("Message", color = colors.muted, fontSize = 17.sp); inner() } },
          modifier = Modifier.weight(1f).padding(vertical = 13.dp),
        )
        IconButton(onAttach) { Icon(Icons.Default.AttachFile, "Attach", tint = colors.muted) }
        if (text.isEmpty()) IconButton(onCamera) { Icon(Icons.Default.CameraAlt, "Camera", tint = colors.muted) }
      }
    }
    Spacer(Modifier.width(6.dp))
    val sendMode = text.isNotBlank()
    Box(
      Modifier.size(50.dp).clip(CircleShape).background(colors.accentBrush)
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
    Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
      .background(MaterialTheme.colorScheme.surface).padding(start = 12.dp, top = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, null, tint = Brand, modifier = Modifier.size(18.dp))
    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
      Text(title, color = Brand, fontWeight = FontWeight.Medium, fontSize = 13.sp)
      Text(body, color = LocalChatColors.current.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    IconButton(onClose) { Icon(Icons.Default.Close, "Cancel") }
  }
}

@Composable
private fun InfoBar(text: String, onClick: (() -> Unit)? = null) {
  Text(
    text, color = LocalChatColors.current.muted, fontSize = 14.sp,
    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
      .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(18.dp),
  )
}

@Composable
internal fun EmojiPanel(onPick: (String) -> Unit) {
  LazyVerticalGrid(
    columns = GridCells.Adaptive(46.dp),
    modifier = Modifier.fillMaxWidth().height(260.dp).background(MaterialTheme.colorScheme.surface),
    contentPadding = PaddingValues(8.dp),
  ) {
    items(EMOJIS) { e ->
      Box(Modifier.size(46.dp).clickable { onPick(e) }, contentAlignment = Alignment.Center) { Text(e, fontSize = 26.sp) }
    }
  }
}

@Composable
private fun AttachOption(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
  Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick).padding(8.dp)) {
    Box(Modifier.size(56.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) { Icon(icon, label, tint = Color.White) }
    Spacer(Modifier.height(6.dp))
    Text(label, fontSize = 13.sp)
  }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, onClick: () -> Unit) {
  ListItem(
    headlineContent = { Text(label) },
    leadingContent = { Icon(icon, null) },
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

/** Shows a recorded or picked video, plays it, and lets you add a caption before sending. */
@Composable
private fun VideoSendDialog(uri: Uri, onDismiss: () -> Unit, onSend: (String) -> Unit) {
  var caption by remember { mutableStateOf("") }
  Dialog(onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Column(Modifier.fillMaxSize().background(Color.Black).imePadding()) {
      IconButton(onDismiss, Modifier.padding(top = 32.dp)) { Icon(Icons.Default.Close, "Cancel", tint = Color.White) }
      VideoPlayerSurface(uri, Modifier.weight(1f).fillMaxWidth())
      Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
          caption, { caption = it }, placeholder = { Text("Add a caption…") }, maxLines = 3,
          modifier = Modifier.weight(1f),
          colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Brand,
          ),
        )
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(52.dp).clip(CircleShape).background(Brand).clickable { onSend(caption.trim()) }, contentAlignment = Alignment.Center) {
          Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = Color.White)
        }
      }
    }
  }
}

@Composable
private fun ImageSendDialog(uri: Uri, onDismiss: () -> Unit, onSend: (String, Boolean) -> Unit) {
  var caption by remember { mutableStateOf("") }
  var once by remember { mutableStateOf(false) }
  Dialog(onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Column(Modifier.fillMaxSize().background(Color.Black).imePadding()) {
      IconButton(onDismiss, Modifier.padding(top = 32.dp)) { Icon(Icons.Default.Close, "Cancel", tint = Color.White) }
      AsyncImage(uri, "Preview", contentScale = ContentScale.Fit, modifier = Modifier.weight(1f).fillMaxWidth())
      Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
          caption, { caption = it }, placeholder = { Text("Add a caption…") }, maxLines = 3,
          modifier = Modifier.weight(1f),
          colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = Brand,
          ),
        )
        Spacer(Modifier.width(6.dp))
        // "1" button: the photo can be opened only once.
        Box(
          Modifier.size(40.dp).clip(CircleShape).background(if (once) Brand else Color.White.copy(alpha = 0.18f)).clickable { once = !once },
          contentAlignment = Alignment.Center,
        ) { Text("1", color = Color.White, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(52.dp).clip(CircleShape).background(Brand).clickable { onSend(caption.trim(), once) }, contentAlignment = Alignment.Center) {
          Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = Color.White)
        }
      }
    }
  }
}

@Composable
fun ForwardDialog(onDismiss: () -> Unit, onForward: (List<Chat>) -> Unit) {
  val chats by Session.chats.collectAsState()
  val users by Session.users.collectAsState()
  val picked = remember { mutableStateListOf<String>() }
  val list = chats.sortedByDescending { it.lastMessage?.ts ?: it.updatedAt }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Forward to…") },
    text = {
      LazyColumn(Modifier.heightIn(max = 420.dp)) {
        items(list, key = { it.id }) { chat ->
          Row(
            Modifier.fillMaxWidth().clickable { if (chat.id in picked) picked.remove(chat.id) else if (picked.size < 5) picked.add(chat.id) }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ChatAvatar(chat, users, 40.dp)
            Spacer(Modifier.width(12.dp))
            Text(chatTitle(chat, users), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Checkbox(chat.id in picked, onCheckedChange = null)
          }
        }
      }
    },
    confirmButton = {
      TextButton(enabled = picked.isNotEmpty(), onClick = { onForward(list.filter { it.id in picked }) }) {
        Icon(Icons.Default.Check, null); Text(" Send")
      }
    },
    dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
  )
}


/** Drag a message to the right to reply to it. */
@Composable
private fun SwipeToReply(enabled: Boolean, onReply: () -> Unit, content: @Composable () -> Unit) {
  var dx by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
  val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
  Box(
    Modifier
      .then(
        if (!enabled) Modifier else Modifier.pointerInput(Unit) {
          detectHorizontalDragGestures(
            onDragEnd = {
              if (dx > 110f) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); onReply() }
              dx = 0f
            },
            onDragCancel = { dx = 0f },
          ) { change, amount -> change.consume(); dx = (dx + amount).coerceIn(0f, 150f) }
        },
      )
      .offset { androidx.compose.ui.unit.IntOffset(dx.toInt(), 0) },
  ) { content() }
}
