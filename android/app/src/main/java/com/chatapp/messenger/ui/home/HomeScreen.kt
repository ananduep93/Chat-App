package com.chatapp.messenger.ui.home

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddIcCall
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.chatapp.messenger.call.CallActivity
import com.chatapp.messenger.data.CallLog
import com.chatapp.messenger.data.Chat
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import com.chatapp.messenger.data.Status
import com.chatapp.messenger.data.User
import com.chatapp.messenger.data.previewOf
import com.chatapp.messenger.ui.common.Avatar
import com.chatapp.messenger.ui.common.ChatAvatar
import com.chatapp.messenger.ui.common.Ticks
import com.chatapp.messenger.ui.common.chatTitle
import com.chatapp.messenger.ui.common.deliveryOf
import com.chatapp.messenger.ui.common.listTime
import com.chatapp.messenger.ui.status.ImageStatusDialog
import com.chatapp.messenger.ui.theme.Brand
import com.chatapp.messenger.ui.theme.LocalChatColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: NavController) {
  var tab by rememberSaveable { mutableStateOf(0) }
  var searching by rememberSaveable { mutableStateOf(false) }
  var query by rememberSaveable { mutableStateOf("") }
  var showArchived by rememberSaveable { mutableStateOf(false) }
  var menu by remember { mutableStateOf(false) }
  var statusImage by remember { mutableStateOf<Uri?>(null) }
  val chats by Session.chats.collectAsState()
  val unreadChats = chats.count { (it.unread[Repo.uid] ?: 0) > 0 && Repo.uid !in it.archivedBy }
  val pickStatus = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { statusImage = it }

  BackHandler(searching || showArchived) { searching = false; query = ""; showArchived = false }

  Scaffold(
    topBar = {
      if (searching) {
        TopAppBar(
          navigationIcon = { IconButton({ searching = false; query = "" }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
          title = {
            BasicTextField(
              value = query, onValueChange = { query = it }, singleLine = true,
              textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
              cursorBrush = SolidColor(Brand),
              decorationBox = { inner -> if (query.isEmpty()) Text("Search…", color = LocalChatColors.current.muted); inner() },
              modifier = Modifier.fillMaxWidth(),
            )
          },
        )
      } else if (showArchived) {
        TopAppBar(
          navigationIcon = { IconButton({ showArchived = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
          title = { Text("Archived") },
        )
      } else {
        TopAppBar(
          title = {
            Text(
              when (tab) { 0 -> "Chat App"; 1 -> "Updates"; else -> "Calls" },
              style = if (tab == 0) MaterialTheme.typography.headlineSmall.copy(brush = LocalChatColors.current.accentBrush)
                else MaterialTheme.typography.headlineSmall.copy(color = MaterialTheme.colorScheme.onSurface),
              fontWeight = FontWeight.ExtraBold, fontSize = 26.sp,
            )
          },
          actions = {
            IconButton({ pickStatus.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
              Icon(Icons.Default.CameraAlt, "Camera")
            }
            IconButton({ searching = true }) { Icon(Icons.Default.Search, "Search") }
            Box {
              IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
              DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text("New group") }, { menu = false; nav.navigate("newgroup") })
                DropdownMenuItem({ Text("Broadcast lists") }, { menu = false; nav.navigate("broadcasts") })
                DropdownMenuItem({ Text("Archived chats") }, { menu = false; tab = 0; showArchived = true })
                DropdownMenuItem({ Text("Starred messages") }, { menu = false; nav.navigate("starred") })
                DropdownMenuItem({ Text("Settings") }, { menu = false; nav.navigate("settings") })
              }
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        )
      }
    },
    bottomBar = {
      if (!searching && !showArchived) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        NavigationBarItem(
          selected = tab == 0, onClick = { tab = 0 }, label = { Text("Chats") },
          icon = {
            BadgedBox(badge = { if (unreadChats > 0) Badge(containerColor = Brand) { Text("$unreadChats") } }) {
              Icon(if (tab == 0) Icons.AutoMirrored.Filled.Chat else Icons.Outlined.Chat, null)
            }
          },
        )
        NavigationBarItem(
          selected = tab == 1, onClick = { tab = 1 }, label = { Text("Updates") },
          icon = { Icon(if (tab == 1) Icons.Default.DonutLarge else Icons.Outlined.DonutLarge, null) },
        )
        NavigationBarItem(
          selected = tab == 2, onClick = { tab = 2 }, label = { Text("Calls") },
          icon = { Icon(if (tab == 2) Icons.Default.Call else Icons.Outlined.Call, null) },
        )
      }
    },
    floatingActionButton = {
      if (!searching && !showArchived) when (tab) {
        0 -> FloatingActionButton({ nav.navigate("contacts/chat") }, containerColor = Brand, contentColor = Color.White) {
          Icon(Icons.Default.Add, "New chat")
        }
        1 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
          SmallFloatingActionButton({ nav.navigate("status/new") }, containerColor = MaterialTheme.colorScheme.surfaceVariant) {
            Icon(Icons.Default.Edit, "Text status")
          }
          Spacer(Modifier.height(16.dp))
          FloatingActionButton(
            { pickStatus.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            containerColor = Brand, contentColor = Color.White,
          ) { Icon(Icons.Default.CameraAlt, "Photo status") }
        }
        else -> FloatingActionButton({ nav.navigate("contacts/call") }, containerColor = Brand, contentColor = Color.White) {
          Icon(Icons.Default.AddIcCall, "New call")
        }
      }
    },
  ) { padding ->
    Box(Modifier.padding(padding)) {
      when {
        searching -> SearchResults(nav, query)
        tab == 0 || showArchived -> ChatsTab(nav, archived = showArchived, onOpenArchived = { showArchived = true })
        tab == 1 -> UpdatesTab(nav)
        else -> CallsTab(nav)
      }
    }
  }

  statusImage?.let { uri -> ImageStatusDialog(uri, onDismiss = { statusImage = null }) }
}

// ---------------- Chats ----------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatsTab(nav: NavController, archived: Boolean, onOpenArchived: () -> Unit) {
  val chats by Session.chats.collectAsState()
  val users by Session.users.collectAsState()
  val names by ContactBook.names.collectAsState()
  var filter by rememberSaveable { mutableStateOf("all") }
  val me = Repo.uid

  // Direct chats with no messages yet stay hidden until someone writes.
  val loaded by Session.chatsLoaded.collectAsState()
  val visible = remember(chats) { chats.filter { it.isGroup || it.lastMessage != null } }
  val archivedCount = remember(visible) { visible.count { me in it.archivedBy } }
  val list = remember(visible, archived, filter) {
    visible
      .filter { (me in it.archivedBy) == archived }
      .filter {
        when (filter) {
          "unread" -> (it.unread[me] ?: 0) > 0
          "groups" -> it.isGroup
          else -> true
        }
      }
      .sortedWith(compareByDescending<Chat> { me in it.pinnedBy }.thenByDescending { it.lastMessage?.ts ?: it.updatedAt })
  }

  LazyColumn(Modifier.fillMaxSize()) {
    if (!archived) item {
      Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("all" to "All", "unread" to "Unread", "groups" to "Groups").forEach { (k, label) ->
          FilterChip(selected = filter == k, onClick = { filter = k }, label = { Text(label) }, shape = RoundedCornerShape(20.dp))
        }
      }
    }
    if (!archived && archivedCount > 0) item {
      Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpenArchived).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Default.Archive, null, tint = LocalChatColors.current.muted)
        Spacer(Modifier.width(28.dp))
        Text("Archived", fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text("$archivedCount", color = Brand, fontSize = 13.sp)
      }
    }
    if (list.isEmpty() && loaded) item {
      Text(
        if (archived) "No archived chats" else "Tap + to start a chat with your contacts",
        color = LocalChatColors.current.muted, modifier = Modifier.fillMaxWidth().padding(40.dp),
      )
    }
    items(list, key = { it.id }) { chat -> Box(Modifier.animateItem()) { ChatRow(nav, chat, users, names.size) } }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(nav: NavController, chat: Chat, users: Map<String, User>, @Suppress("UNUSED_PARAMETER") namesVersion: Int) {
  val context = LocalContext.current
  val me = Repo.uid
  var menu by remember { mutableStateOf(false) }
  var muteDialog by remember { mutableStateOf(false) }
  val unread = chat.unread[me] ?: 0
  val muted = com.chatapp.messenger.ui.common.isMuted(chat)
  val typers = rememberTypers(chat)
  val last = chat.lastMessage
  val cleared = (chat.clearedAt[me] ?: 0) >= (last?.ts ?: 0) && chat.clearedAt[me] != null

  Box {
    Row(
      Modifier.fillMaxWidth()
        .combinedClickable(onClick = { nav.navigate("chat/${chat.id}") }, onLongClick = { menu = true })
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ChatAvatar(chat, users, 52.dp)
      Spacer(Modifier.width(14.dp))
      Column(Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(chatTitle(chat, users), fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
          Text(listTime(context, last?.ts ?: 0), fontSize = 12.sp, color = if (unread > 0) Brand else LocalChatColors.current.muted)
        }
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            when {
              typers.isNotEmpty() -> Text(
                if (chat.isGroup) "${ContactBook.displayName(users[typers.first()])} is typing…" else "typing…",
                color = Brand, fontSize = 14.sp, maxLines = 1,
              )
              last != null && !cleared -> {
                if (last.senderId == me && last.type != "deleted" && last.type != "system") {
                  Ticks(deliveryOf(chat, last.ts, false))
                  Spacer(Modifier.width(3.dp))
                }
                val prefix = if (chat.isGroup && last.senderId != me && last.type != "system") ContactBook.displayName(users[last.senderId]) + ": " else ""
                Text(
                  prefix + previewOf(last.type, last.text),
                  color = LocalChatColors.current.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
          if (muted) Icon(Icons.AutoMirrored.Filled.VolumeOff, "Muted", tint = LocalChatColors.current.muted, modifier = Modifier.size(18.dp).padding(start = 4.dp))
          if (me in chat.pinnedBy) Icon(Icons.Default.PushPin, "Pinned", tint = LocalChatColors.current.muted, modifier = Modifier.size(18.dp).padding(start = 4.dp))
          if (unread > 0) {
            Spacer(Modifier.width(6.dp))
            Box(
              Modifier.clip(CircleShape).background(if (muted) LocalChatColors.current.muted else Brand).padding(horizontal = 7.dp, vertical = 2.dp),
              contentAlignment = Alignment.Center,
            ) { Text(if (unread > 99) "99+" else "$unread", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
          }
        }
      }
    }
    DropdownMenu(menu, { menu = false }) {
      val pinned = me in chat.pinnedBy
      DropdownMenuItem({ Text(if (pinned) "Unpin chat" else "Pin chat") }, { menu = false; Repo.setPinned(chat.id, !pinned) })
      DropdownMenuItem({ Text(if (muted) "Unmute notifications" else "Mute notifications") }, {
        menu = false
        if (muted) com.chatapp.messenger.ui.common.unmute(chat) else muteDialog = true
      })
      val archived = me in chat.archivedBy
      DropdownMenuItem({ Text(if (archived) "Unarchive chat" else "Archive chat") }, { menu = false; Repo.setArchived(chat.id, !archived) })
      if (unread > 0) DropdownMenuItem({ Text("Mark as read") }, { menu = false; Repo.markRead(chat.id, true) })
      DropdownMenuItem({ Text("Clear chat") }, { menu = false; Repo.clearChat(chat.id) })
    }
  }
  if (muteDialog) com.chatapp.messenger.ui.common.MuteDialog(chat) { muteDialog = false }
  HorizontalDivider(Modifier.padding(start = 82.dp), color = LocalChatColors.current.divider, thickness = 0.5.dp)
}

/** Members currently typing (value set within the last 10 s and not cleared). */
@Composable
fun rememberTypers(chat: Chat): List<String> {
  var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
  val active = chat.typing.filter { (uid, ts) -> uid != Repo.uid && ts > 0 && tick - ts < 10_000 }.keys.toList()
  LaunchedEffect(chat.typing) {
    tick = System.currentTimeMillis()
    while (chat.typing.any { it.value > 0 }) { delay(2000); tick = System.currentTimeMillis() }
  }
  return active
}

// ---------------- Search ----------------

@Composable
private fun SearchResults(nav: NavController, query: String) {
  val chats by Session.chats.collectAsState()
  val users by Session.users.collectAsState()
  val contacts by ContactBook.onApp.collectAsState()
  val q = query.trim().lowercase()
  val chatHits = chats.filter { q.isNotEmpty() && (chatTitle(it, users).lowercase().contains(q) || it.lastMessage?.text?.lowercase()?.contains(q) == true) }
  val directWith = chats.filter { !it.isGroup }.map { it.other(Repo.uid) }.toSet()
  val contactHits = contacts.filter { q.isNotEmpty() && it.uid !in directWith && (ContactBook.displayName(it).lowercase().contains(q) || it.phone.contains(q)) }
  val scope = rememberCoroutineScope()
  LazyColumn(Modifier.fillMaxSize()) {
    if (chatHits.isNotEmpty()) item { SectionLabel("Chats") }
    items(chatHits, key = { "c" + it.id }) { chat -> ChatRow(nav, chat, users, 0) }
    if (contactHits.isNotEmpty()) item { SectionLabel("Contacts") }
    items(contactHits, key = { "u" + it.uid }) { u ->
      PersonRow(u.photoUrl, ContactBook.displayName(u), u.about) {
        scope.launchOpenChat(nav, u.uid)
      }
    }
    if (q.isNotEmpty() && chatHits.isEmpty() && contactHits.isEmpty()) item {
      Text("No results for \"$query\"", color = LocalChatColors.current.muted, modifier = Modifier.padding(32.dp))
    }
  }
}

fun kotlinx.coroutines.CoroutineScope.launchOpenChat(nav: NavController, uid: String, replaceCurrent: Boolean = false) {
  launch {
    val id = Repo.openDirectChat(uid)
    nav.navigate("chat/$id") { if (replaceCurrent) nav.currentDestination?.id?.let { popUpTo(it) { inclusive = true } } }
  }
}

@Composable
fun SectionLabel(text: String) {
  Text(text, color = Brand, fontWeight = FontWeight.Medium, fontSize = 14.sp, modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp))
}

@Composable
fun PersonRow(photo: String?, name: String, subtitle: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null, onClick: () -> Unit) {
  Row(
    modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Avatar(photo, name, 46.dp)
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
      Text(name, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
      if (subtitle.isNotBlank()) Text(subtitle, fontSize = 14.sp, color = LocalChatColors.current.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    trailing?.invoke()
  }
}

// ---------------- Updates (status) ----------------

@Composable
private fun UpdatesTab(nav: NavController) {
  val contacts by ContactBook.onApp.collectAsState()
  val users by Session.users.collectAsState()
  val me by Session.me.collectAsState()
  val statuses by remember(contacts) { Repo.statusesFlow(contacts.map { it.uid }) }.collectAsState(emptyList())
  val context = LocalContext.current
  val byUser = statuses.groupBy { it.userId }
  val mine = byUser[Repo.uid].orEmpty()
  val others = byUser.filterKeys { it != Repo.uid }
    .entries.sortedByDescending { e -> e.value.maxOf { it.createdAt } }
  val (unseen, seen) = others.partition { e -> e.value.any { Repo.uid !in it.viewers } }

  LazyColumn(Modifier.fillMaxSize()) {
    item { Text("Status", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(16.dp)) }
    item {
      Row(
        Modifier.fillMaxWidth().clickable { if (mine.isNotEmpty()) nav.navigate("status/${Repo.uid}") else nav.navigate("status/new") }
          .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box {
          StatusRing(mine, size = 54) { Avatar(me?.photoUrl, me?.name.orEmpty(), 48.dp) }
          if (mine.isEmpty()) Box(
            Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape).background(Brand).border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
            contentAlignment = Alignment.Center,
          ) { Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
        }
        Spacer(Modifier.width(14.dp))
        Column {
          Text("My status", fontWeight = FontWeight.Medium, fontSize = 16.sp)
          Text(
            if (mine.isEmpty()) "Tap to add status update" else listTime(context, mine.last().createdAt),
            color = LocalChatColors.current.muted, fontSize = 14.sp,
          )
        }
      }
    }
    if (unseen.isNotEmpty()) item { SectionLabel("Recent updates") }
    items(unseen, key = { "n" + it.key }) { e -> StatusRow(nav, users[e.key], e.value) }
    if (seen.isNotEmpty()) item { SectionLabel("Viewed updates") }
    items(seen, key = { "s" + it.key }) { e -> StatusRow(nav, users[e.key], e.value) }
    if (others.isEmpty()) item {
      Text("Status updates from your contacts will show up here. They disappear after 24 hours.", color = LocalChatColors.current.muted, modifier = Modifier.padding(24.dp))
    }
  }
}

@Composable
private fun StatusRow(nav: NavController, user: User?, list: List<Status>) {
  val context = LocalContext.current
  Row(
    Modifier.fillMaxWidth().clickable { user?.let { nav.navigate("status/${it.uid}") } }.padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    StatusRing(list, size = 54) { Avatar(user?.photoUrl, ContactBook.displayName(user), 48.dp) }
    Spacer(Modifier.width(14.dp))
    Column {
      Text(ContactBook.displayName(user), fontWeight = FontWeight.Medium, fontSize = 16.sp)
      Text(listTime(context, list.maxOf { it.createdAt }), color = LocalChatColors.current.muted, fontSize = 14.sp)
    }
  }
}

@Composable
fun StatusRing(list: List<Status>, size: Int, content: @Composable () -> Unit) {
  val unseen = list.any { Repo.uid !in it.viewers && it.userId != Repo.uid }
  val color = when {
    list.isEmpty() -> Color.Transparent
    unseen || list.all { it.userId == Repo.uid } -> Brand
    else -> LocalChatColors.current.muted
  }
  Box(Modifier.size(size.dp).border(2.dp, color, CircleShape), contentAlignment = Alignment.Center) { content() }
}

// ---------------- Calls ----------------

@Composable
private fun CallsTab(nav: NavController) {
  val logs by remember { Repo.callLogFlow() }.collectAsState(emptyList())
  val users by Session.users.collectAsState()
  val context = LocalContext.current
  val favourites = ContactBook.onApp.collectAsState().value.take(8)

  LazyColumn(Modifier.fillMaxSize()) {
    if (favourites.isNotEmpty()) {
      item { SectionLabel("Quick call") }
      item {
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
          items(favourites, key = { it.uid }) { u ->
            Column(
              Modifier.width(64.dp).clickable { context.startActivity(CallActivity.outgoingIntent(context, u.uid, false)) },
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Avatar(u.photoUrl, ContactBook.displayName(u), 52.dp)
              Text(ContactBook.displayName(u), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }
    item { SectionLabel("Recent") }
    if (logs.isEmpty()) item {
      Text("No calls yet. Tap the call button to call a contact.", color = LocalChatColors.current.muted, modifier = Modifier.padding(24.dp))
    }
    items(logs, key = { it.id }) { log -> CallRow(log, users[if (log.callerId == Repo.uid) log.calleeId else log.callerId]) }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CallRow(log: CallLog, peer: User?) {
  val context = LocalContext.current
  val outgoing = log.callerId == Repo.uid
  val missed = !outgoing && log.status in listOf("missed", "cancelled", "busy")
  var menu by remember { mutableStateOf(false) }
  Box {
    Row(
      Modifier.fillMaxWidth()
        .combinedClickable(onClick = { peer?.let { context.startActivity(CallActivity.outgoingIntent(context, it.uid, log.video)) } }, onLongClick = { menu = true })
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Avatar(peer?.photoUrl, ContactBook.displayName(peer), 48.dp)
      Spacer(Modifier.width(14.dp))
      Column(Modifier.weight(1f)) {
        Text(ContactBook.displayName(peer), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (missed) Color(0xFFEA0038) else MaterialTheme.colorScheme.onSurface)
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            if (outgoing) Icons.AutoMirrored.Filled.CallMade else Icons.AutoMirrored.Filled.CallReceived, null,
            tint = if (missed) Color(0xFFEA0038) else Brand, modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          val dur = if (log.answeredAt > 0 && log.endedAt > log.answeredAt) " · " + com.chatapp.messenger.ui.common.formatDuration(log.endedAt - log.answeredAt) else ""
          Text("${com.chatapp.messenger.ui.common.dayLabel(log.createdAt)}, ${com.chatapp.messenger.ui.common.timeOf(context, log.createdAt)}$dur", color = LocalChatColors.current.muted, fontSize = 14.sp)
        }
      }
      Icon(if (log.video) Icons.Default.Videocam else Icons.Default.Call, "Call back", tint = Brand)
    }
    DropdownMenu(menu, { menu = false }) {
      DropdownMenuItem({ Text("Voice call") }, { menu = false; peer?.let { context.startActivity(CallActivity.outgoingIntent(context, it.uid, false)) } })
      DropdownMenuItem({ Text("Video call") }, { menu = false; peer?.let { context.startActivity(CallActivity.outgoingIntent(context, it.uid, true)) } })
      DropdownMenuItem({ Text("Delete from call log") }, { menu = false; Repo.deleteCallLog(log.id) })
    }
  }
}
