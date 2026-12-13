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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddIcCall
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DonutLarge
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.chatapp.messenger.data.LocalStore
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import com.chatapp.messenger.data.Status
import com.chatapp.messenger.data.User
import com.chatapp.messenger.data.previewOf
import com.chatapp.messenger.ui.chat.stripFormatting
import com.chatapp.messenger.ui.common.Avatar
import com.chatapp.messenger.ui.common.ChatAvatar
import com.chatapp.messenger.ui.common.CountBadge
import com.chatapp.messenger.ui.common.SwipeRow
import com.chatapp.messenger.ui.common.SwipeSpec
import com.chatapp.messenger.ui.common.Ticks
import com.chatapp.messenger.ui.common.chatTitle
import com.chatapp.messenger.ui.common.deliveryOf
import com.chatapp.messenger.ui.common.listTime
import com.chatapp.messenger.ui.status.ImageStatusDialog
import com.chatapp.messenger.ui.theme.Accent
import com.chatapp.messenger.ui.theme.Brand
import com.chatapp.messenger.ui.theme.BrandGradient
import com.chatapp.messenger.ui.theme.Danger
import com.chatapp.messenger.ui.theme.LocalChatColors
import com.chatapp.messenger.ui.theme.OnlineGreen
import com.chatapp.messenger.ui.theme.ScreenTitle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: NavController) {
  var tab by rememberSaveable { mutableStateOf(0) }
  var query by rememberSaveable { mutableStateOf("") }
  var showArchived by rememberSaveable { mutableStateOf(false) }
  var statusImage by remember { mutableStateOf<Uri?>(null) }
  val chats by Session.chats.collectAsState()
  val unreadChats = chats.count { (it.unread[Repo.uid] ?: 0) > 0 && Repo.uid !in it.archivedBy }
  val pickStatus = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { statusImage = it }
  val colors = LocalChatColors.current

  BackHandler(query.isNotEmpty() || showArchived || tab != 0) {
    when {
      query.isNotEmpty() -> query = ""
      showArchived -> showArchived = false
      else -> tab = 0
    }
  }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      if (showArchived) {
        TopAppBar(
          navigationIcon = { IconButton({ showArchived = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
          title = { Text("Archived", fontWeight = FontWeight.SemiBold) },
          colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
      } else {
        HomeHeader(
          title = when (tab) { 0 -> "Chats"; 1 -> "Updates"; else -> "Calls" },
          query = query, onQuery = { query = it }, showSearch = tab == 0,
          onCamera = { pickStatus.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
          onNewGroup = { nav.navigate("newgroup") },
          onStarred = { nav.navigate("starred") },
          onArchived = { tab = 0; showArchived = true },
          onSettings = { nav.navigate("settings") },
        )
      }
    },
    bottomBar = {
      if (!showArchived) NavigationBar(containerColor = colors.topBar, tonalElevation = 0.dp) {
        val itemColors = NavigationBarItemDefaults.colors(
          selectedIconColor = Brand, selectedTextColor = Brand, indicatorColor = Brand.copy(alpha = 0.14f),
          unselectedIconColor = colors.muted, unselectedTextColor = colors.muted,
        )
        NavigationBarItem(
          selected = tab == 0, onClick = { tab = 0 }, label = { Text("Chats", fontWeight = FontWeight.SemiBold) }, colors = itemColors,
          icon = {
            BadgedBox(badge = { if (unreadChats > 0) Badge(containerColor = Brand, contentColor = Color.White) { Text("$unreadChats") } }) {
              Icon(if (tab == 0) Icons.AutoMirrored.Filled.Chat else Icons.Outlined.Chat, null)
            }
          },
        )
        NavigationBarItem(
          selected = tab == 1, onClick = { tab = 1; query = "" }, label = { Text("Updates", fontWeight = FontWeight.SemiBold) }, colors = itemColors,
          icon = { Icon(if (tab == 1) Icons.Default.DonutLarge else Icons.Outlined.DonutLarge, null) },
        )
        NavigationBarItem(
          selected = tab == 2, onClick = { tab = 2; query = "" }, label = { Text("Calls", fontWeight = FontWeight.SemiBold) }, colors = itemColors,
          icon = { Icon(if (tab == 2) Icons.Default.Call else Icons.Outlined.Call, null) },
        )
      }
    },
    floatingActionButton = {
      if (query.isEmpty() && !showArchived) when (tab) {
        0 -> GradientFab(Icons.Default.Edit, "New chat") { nav.navigate("contacts/chat") }
        1 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Box(
            Modifier.size(44.dp).shadow(3.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp))
              .background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable { nav.navigate("status/new") },
            contentAlignment = Alignment.Center,
          ) { Icon(Icons.Default.Edit, "Text status", tint = Brand) }
          Spacer(Modifier.height(14.dp))
          GradientFab(Icons.Default.CameraAlt, "Photo status") {
            pickStatus.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
          }
        }
        else -> GradientFab(Icons.Default.AddIcCall, "New call") { nav.navigate("contacts/call") }
      }
    },
  ) { padding ->
    Box(Modifier.padding(padding)) {
      when {
        query.isNotBlank() && !showArchived -> SearchResults(nav, query)
        tab == 0 || showArchived -> ChatsTab(nav, archived = showArchived, onOpenArchived = { showArchived = true })
        tab == 1 -> UpdatesTab(nav)
        else -> CallsTab(nav)
      }
    }
  }

  statusImage?.let { uri -> ImageStatusDialog(uri, onDismiss = { statusImage = null }) }
}

@Composable
private fun HomeHeader(
  title: String,
  query: String,
  onQuery: (String) -> Unit,
  showSearch: Boolean,
  onCamera: () -> Unit,
  onNewGroup: () -> Unit,
  onStarred: () -> Unit,
  onArchived: () -> Unit,
  onSettings: () -> Unit,
) {
  val colors = LocalChatColors.current
  var menu by remember { mutableStateOf(false) }
  val me by Session.me.collectAsState()
  Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).statusBarsPadding().padding(top = 6.dp)) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(title, style = ScreenTitle, modifier = Modifier.weight(1f))
      HeaderIcon(Icons.Default.CameraAlt, "Camera", onCamera)
      Box {
        HeaderIcon(Icons.Default.MoreVert, "Menu") { menu = true }
        DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(16.dp)) {
          DropdownMenuItem({ Text("New group") }, { menu = false; onNewGroup() })
          DropdownMenuItem({ Text("Starred messages") }, { menu = false; onStarred() })
          DropdownMenuItem({ Text("Archived chats") }, { menu = false; onArchived() })
          DropdownMenuItem({ Text("Settings") }, { menu = false; onSettings() })
        }
      }
      Box(Modifier.padding(end = 8.dp).clip(CircleShape).clickable(onClick = onSettings)) {
        Avatar(me?.photoUrl, me?.name.orEmpty(), 34.dp)
      }
    }
    if (showSearch) {
      Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).clip(RoundedCornerShape(16.dp))
          .background(colors.searchField).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Default.Search, null, tint = colors.muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        BasicTextField(
          value = query, onValueChange = onQuery, singleLine = true,
          textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
          cursorBrush = SolidColor(Brand),
          decorationBox = { inner -> Box { if (query.isEmpty()) Text("Search chats, people, messages", color = colors.muted); inner() } },
          modifier = Modifier.weight(1f).padding(vertical = 13.dp),
        )
        if (query.isNotEmpty()) Icon(
          Icons.Default.Close, "Clear", tint = colors.muted,
          modifier = Modifier.size(20.dp).clip(CircleShape).clickable { onQuery("") },
        )
      }
    } else Spacer(Modifier.height(8.dp))
  }
}

@Composable
private fun HeaderIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
  IconButton(onClick) { Icon(icon, label, tint = MaterialTheme.colorScheme.onSurface) }
}

@Composable
private fun GradientFab(icon: ImageVector, label: String, onClick: () -> Unit) {
  Box(
    Modifier.size(58.dp).shadow(10.dp, RoundedCornerShape(20.dp), ambientColor = Brand, spotColor = Brand)
      .clip(RoundedCornerShape(20.dp)).background(BrandGradient).clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) { Icon(icon, label, tint = Color.White) }
}

// ---------------- Chats ----------------

@Composable
private fun FilterPill(label: String, selected: Boolean, count: Int = 0, onClick: () -> Unit) {
  val colors = LocalChatColors.current
  Row(
    Modifier.clip(CircleShape)
      .then(if (selected) Modifier.background(BrandGradient) else Modifier.background(colors.chip))
      .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
    if (count > 0) {
      Spacer(Modifier.width(6.dp))
      Text("$count", color = if (selected) Color.White.copy(alpha = 0.85f) else Brand, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
private fun ChatsTab(nav: NavController, archived: Boolean, onOpenArchived: () -> Unit) {
  val chats by Session.chats.collectAsState()
  val users by Session.users.collectAsState()
  val names by ContactBook.names.collectAsState()
  val drafts by LocalStore.drafts.collectAsState()
  var filter by rememberSaveable { mutableStateOf("all") }
  val me = Repo.uid
  val colors = LocalChatColors.current

  // Direct chats with no messages yet stay hidden until someone writes (unless I left a draft).
  val visible = chats.filter { it.isGroup || it.lastMessage != null || drafts[it.id] != null }
  val archivedCount = visible.count { me in it.archivedBy }
  val active = visible.filter { (me in it.archivedBy) == archived }
  val unreadCount = active.count { (it.unread[me] ?: 0) > 0 }
  val list = active
    .filter {
      when (filter) {
        "unread" -> (it.unread[me] ?: 0) > 0
        "groups" -> it.isGroup
        "direct" -> !it.isGroup
        "drafts" -> drafts[it.id] != null
        else -> true
      }
    }
    .sortedWith(compareByDescending<Chat> { me in it.pinnedBy }.thenByDescending { it.lastMessage?.ts ?: it.updatedAt })

  LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
    if (!archived) item {
      LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterPill("All", filter == "all") { filter = "all" } }
        item { FilterPill("Unread", filter == "unread", unreadCount) { filter = "unread" } }
        item { FilterPill("Groups", filter == "groups") { filter = "groups" } }
        item { FilterPill("Direct", filter == "direct") { filter = "direct" } }
        if (drafts.isNotEmpty()) item { FilterPill("Drafts", filter == "drafts", drafts.size) { filter = "drafts" } }
      }
    }
    if (!archived && archivedCount > 0) item {
      Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpenArchived).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(18.dp)).background(colors.chip), contentAlignment = Alignment.Center) {
          Icon(Icons.Default.Archive, null, tint = Brand)
        }
        Spacer(Modifier.width(14.dp))
        Text("Archived", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text("$archivedCount", color = Brand, fontSize = 13.sp, fontWeight = FontWeight.Bold)
      }
    }
    if (list.isEmpty()) item {
      EmptyState(
        icon = if (archived) Icons.Default.Archive else Icons.AutoMirrored.Filled.Chat,
        title = when {
          archived -> "No archived chats"
          filter == "unread" -> "You're all caught up"
          filter != "all" -> "Nothing here yet"
          else -> "Start a conversation"
        },
        body = if (archived) "Swipe a chat left to archive it." else "Tap the pencil button to message your contacts.",
      )
    }
    items(list, key = { it.id }) { chat -> ChatRow(nav, chat, users, names.size, drafts[chat.id]) }
  }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String) {
  Column(Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(84.dp).clip(RoundedCornerShape(28.dp)).background(Brand.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
      Icon(icon, null, tint = Brand, modifier = Modifier.size(38.dp))
    }
    Spacer(Modifier.height(18.dp))
    Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    Spacer(Modifier.height(6.dp))
    Text(body, color = LocalChatColors.current.muted, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRow(nav: NavController, chat: Chat, users: Map<String, User>, @Suppress("UNUSED_PARAMETER") namesVersion: Int, draft: String?) {
  val context = LocalContext.current
  val me = Repo.uid
  val colors = LocalChatColors.current
  var menu by remember { mutableStateOf(false) }
  val unread = chat.unread[me] ?: 0
  val muted = me in chat.mutedBy
  val pinned = me in chat.pinnedBy
  val archived = me in chat.archivedBy
  val typers = rememberTypers(chat)
  val last = chat.lastMessage
  val cleared = (chat.clearedAt[me] ?: 0) >= (last?.ts ?: 0) && chat.clearedAt[me] != null
  val other = if (chat.isGroup) null else users[chat.other(me)]

  SwipeRow(
    fullBackground = true,
    start = if (unread > 0) SwipeSpec(Icons.Default.MarkChatRead, "Mark as read", Accent) { Repo.markRead(chat.id, true) }
    else SwipeSpec(if (pinned) Icons.Outlined.PushPin else Icons.Default.PushPin, if (pinned) "Unpin" else "Pin", Brand) { Repo.setPinned(chat.id, !pinned) },
    end = SwipeSpec(if (archived) Icons.Default.Unarchive else Icons.Default.Archive, if (archived) "Unarchive" else "Archive", Color(0xFF8E8EA8)) {
      Repo.setArchived(chat.id, !archived)
    },
  ) {
    Box(Modifier.background(MaterialTheme.colorScheme.background)) {
      Row(
        Modifier.fillMaxWidth()
          .combinedClickable(onClick = { nav.navigate("chat/${chat.id}") }, onLongClick = { menu = true })
          .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box {
          ChatAvatar(chat, users, 54.dp)
          if (other?.isOnlineNow() == true && other.showLastSeen) Box(
            Modifier.align(Alignment.BottomEnd).size(15.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background)
              .padding(2.5.dp).clip(CircleShape).background(OnlineGreen)
          )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              chatTitle(chat, users), fontSize = 16.5.sp, fontWeight = if (unread > 0) FontWeight.Bold else FontWeight.SemiBold,
              maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text(
              listTime(context, last?.ts ?: 0), fontSize = 12.sp,
              color = if (unread > 0) Brand else colors.muted, fontWeight = if (unread > 0) FontWeight.SemiBold else FontWeight.Normal,
            )
          }
          Spacer(Modifier.height(3.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
              when {
                typers.isNotEmpty() -> Text(
                  if (chat.isGroup) "${ContactBook.displayName(users[typers.first()])} is typing…" else "typing…",
                  color = Brand, fontSize = 14.sp, maxLines = 1, fontWeight = FontWeight.Medium,
                )
                !draft.isNullOrBlank() -> {
                  Text("Draft: ", color = Danger, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                  Text(draft.replace('\n', ' '), color = colors.muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                last != null && !cleared -> {
                  if (last.senderId == me && last.type != "deleted" && last.type != "system") {
                    Ticks(deliveryOf(chat, last.ts, false))
                    Spacer(Modifier.width(3.dp))
                  }
                  val prefix = if (chat.isGroup && last.senderId != me && last.type != "system") ContactBook.displayName(users[last.senderId]) + ": " else ""
                  Text(
                    prefix + previewOf(last.type, stripFormatting(last.text)),
                    color = if (unread > 0) MaterialTheme.colorScheme.onSurface else colors.muted,
                    fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
            if (muted) Icon(Icons.AutoMirrored.Filled.VolumeOff, "Muted", tint = colors.muted, modifier = Modifier.size(18.dp).padding(start = 4.dp))
            if (pinned) Icon(Icons.Default.PushPin, "Pinned", tint = colors.muted, modifier = Modifier.size(18.dp).padding(start = 4.dp))
            if (unread > 0) {
              Spacer(Modifier.width(6.dp))
              CountBadge(unread.toInt(), muted = muted)
            }
          }
        }
      }
      DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(16.dp)) {
        DropdownMenuItem({ Text(if (pinned) "Unpin chat" else "Pin chat") }, { menu = false; Repo.setPinned(chat.id, !pinned) })
        DropdownMenuItem({ Text(if (muted) "Unmute notifications" else "Mute notifications") }, { menu = false; Repo.setMuted(chat.id, !muted) })
        DropdownMenuItem({ Text(if (archived) "Unarchive chat" else "Archive chat") }, { menu = false; Repo.setArchived(chat.id, !archived) })
        if (unread > 0) DropdownMenuItem({ Text("Mark as read") }, { menu = false; Repo.markRead(chat.id, true) })
        if (!draft.isNullOrBlank()) DropdownMenuItem({ Text("Discard draft") }, { menu = false; LocalStore.setDraft(chat.id, "") })
        DropdownMenuItem({ Text("Clear chat", color = Danger) }, { menu = false; Repo.clearChat(chat.id) })
      }
    }
  }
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
  val drafts by LocalStore.drafts.collectAsState()
  val starred by LocalStore.starred.collectAsState()
  val context = LocalContext.current
  val q = query.trim().lowercase()
  val chatHits = chats.filter { q.isNotEmpty() && (chatTitle(it, users).lowercase().contains(q) || it.lastMessage?.text?.lowercase()?.contains(q) == true) }
  val directWith = chats.filter { !it.isGroup }.map { it.other(Repo.uid) }.toSet()
  val contactHits = contacts.filter { q.isNotEmpty() && it.uid !in directWith && (ContactBook.displayName(it).lowercase().contains(q) || it.phone.contains(q)) }
  val starHits = starred.filter { q.isNotEmpty() && it.text.lowercase().contains(q) }
  val scope = rememberCoroutineScope()
  LazyColumn(Modifier.fillMaxSize()) {
    if (chatHits.isNotEmpty()) item { SectionLabel("Chats") }
    items(chatHits, key = { "c" + it.id }) { chat -> ChatRow(nav, chat, users, 0, drafts[chat.id]) }
    if (contactHits.isNotEmpty()) item { SectionLabel("Contacts") }
    items(contactHits, key = { "u" + it.uid }) { u ->
      PersonRow(u.photoUrl, ContactBook.displayName(u), u.about) {
        scope.launchOpenChat(nav, u.uid)
      }
    }
    if (starHits.isNotEmpty()) item { SectionLabel("Starred messages") }
    items(starHits, key = { "s" + it.messageId }) { s ->
      val chat = chats.firstOrNull { it.id == s.chatId }
      PersonRow(
        users[s.senderId]?.photoUrl, ContactBook.displayName(users[s.senderId]) + (chat?.let { " · " + chatTitle(it, users) } ?: ""),
        stripFormatting(s.text) + "  ·  " + listTime(context, s.createdAt),
      ) { nav.navigate("chat/${s.chatId}?focus=${s.messageId}") }
    }
    if (q.isNotEmpty() && chatHits.isEmpty() && contactHits.isEmpty() && starHits.isEmpty()) item {
      EmptyState(Icons.Default.Search, "No results", "Nothing matches \"$query\".")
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
  Text(
    text.uppercase(), color = Brand, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 0.8.sp,
    modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp),
  )
}

@Composable
fun PersonRow(photo: String?, name: String, subtitle: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null, onClick: () -> Unit) {
  Row(
    modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Avatar(photo, name, 48.dp)
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
      Text(name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

  LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 140.dp)) {
    // Story strip: me first, then unseen updates.
    item {
      LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
          StoryBubble(
            label = "My status",
            onClick = { if (mine.isNotEmpty()) nav.navigate("status/${Repo.uid}") else nav.navigate("status/new") },
          ) {
            Box {
              StatusRing(mine, size = 66) { Avatar(me?.photoUrl, me?.name.orEmpty(), 58.dp) }
              if (mine.isEmpty()) Box(
                Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape).background(BrandGradient)
                  .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                contentAlignment = Alignment.Center,
              ) { Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
            }
          }
        }
        items(unseen, key = { "strip" + it.key }) { e ->
          val u = users[e.key]
          StoryBubble(ContactBook.displayName(u), onClick = { u?.let { nav.navigate("status/${it.uid}") } }) {
            StatusRing(e.value, size = 66) { Avatar(u?.photoUrl, ContactBook.displayName(u), 58.dp) }
          }
        }
      }
    }
    item {
      Text(
        if (mine.isEmpty()) "Share a photo or text update — it disappears after 24 hours."
        else "Your status was updated ${listTime(context, mine.last().createdAt)} · seen by ${mine.flatMap { it.viewers }.toSet().size}",
        color = LocalChatColors.current.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
      )
    }
    if (unseen.isNotEmpty()) item { SectionLabel("Recent updates") }
    items(unseen, key = { "n" + it.key }) { e -> StatusRow(nav, users[e.key], e.value) }
    if (seen.isNotEmpty()) item { SectionLabel("Viewed updates") }
    items(seen, key = { "s" + it.key }) { e -> StatusRow(nav, users[e.key], e.value) }
    if (others.isEmpty()) item {
      EmptyState(Icons.Default.DonutLarge, "No updates yet", "Status updates from your contacts will show up here.")
    }
  }
}

@Composable
private fun StoryBubble(label: String, onClick: () -> Unit, avatar: @Composable () -> Unit) {
  Column(
    Modifier.width(72.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    avatar()
    Spacer(Modifier.height(6.dp))
    Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
  }
}

@Composable
private fun StatusRow(nav: NavController, user: User?, list: List<Status>) {
  val context = LocalContext.current
  Row(
    Modifier.fillMaxWidth().clickable { user?.let { nav.navigate("status/${it.uid}") } }.padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    StatusRing(list, size = 56) { Avatar(user?.photoUrl, ContactBook.displayName(user), 48.dp) }
    Spacer(Modifier.width(14.dp))
    Column {
      Text(ContactBook.displayName(user), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
      Text("${list.size} update" + (if (list.size > 1) "s" else "") + " · " + listTime(context, list.maxOf { it.createdAt }), color = LocalChatColors.current.muted, fontSize = 14.sp)
    }
  }
}

@Composable
fun StatusRing(list: List<Status>, size: Int, content: @Composable () -> Unit) {
  val unseen = list.any { Repo.uid !in it.viewers && it.userId != Repo.uid }
  val ring = when {
    list.isEmpty() -> null
    unseen || list.all { it.userId == Repo.uid } -> BrandGradient
    else -> null
  }
  val mod = when {
    ring != null -> Modifier.border(2.5.dp, ring, CircleShape)
    list.isNotEmpty() -> Modifier.border(2.dp, LocalChatColors.current.muted.copy(alpha = 0.5f), CircleShape)
    else -> Modifier
  }
  Box(Modifier.size(size.dp).then(mod), contentAlignment = Alignment.Center) { content() }
}

// ---------------- Calls ----------------

@Composable
private fun CallsTab(nav: NavController) {
  val logs by remember { Repo.callLogFlow() }.collectAsState(emptyList())
  val users by Session.users.collectAsState()
  val context = LocalContext.current
  val favourites = ContactBook.onApp.collectAsState().value.take(10)
  var missedOnly by rememberSaveable { mutableStateOf(false) }
  val shown = if (missedOnly) logs.filter { it.callerId != Repo.uid && it.status in listOf("missed", "cancelled", "busy") } else logs

  LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
    if (favourites.isNotEmpty()) {
      item { SectionLabel("Quick call") }
      item {
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
          items(favourites, key = { it.uid }) { u ->
            Column(
              Modifier.width(68.dp).clip(RoundedCornerShape(16.dp))
                .clickable { context.startActivity(CallActivity.outgoingIntent(context, u.uid, false)) }.padding(vertical = 4.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Avatar(u.photoUrl, ContactBook.displayName(u), 54.dp)
              Spacer(Modifier.height(4.dp))
              Text(ContactBook.displayName(u), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            }
          }
        }
      }
    }
    item {
      Row(Modifier.padding(start = 16.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterPill("All calls", !missedOnly) { missedOnly = false }
        FilterPill("Missed", missedOnly) { missedOnly = true }
      }
    }
    if (shown.isEmpty()) item {
      EmptyState(Icons.Default.Call, if (missedOnly) "No missed calls" else "No calls yet", "Tap the call button to call a contact.")
    }
    items(shown, key = { it.id }) { log -> CallRow(log, users[if (log.callerId == Repo.uid) log.calleeId else log.callerId]) }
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
      Avatar(peer?.photoUrl, ContactBook.displayName(peer), 50.dp)
      Spacer(Modifier.width(14.dp))
      Column(Modifier.weight(1f)) {
        Text(ContactBook.displayName(peer), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (missed) Danger else MaterialTheme.colorScheme.onSurface)
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            if (outgoing) Icons.AutoMirrored.Filled.CallMade else Icons.AutoMirrored.Filled.CallReceived, null,
            tint = if (missed) Danger else OnlineGreen, modifier = Modifier.size(16.dp),
          )
          Spacer(Modifier.width(6.dp))
          val dur = if (log.answeredAt > 0 && log.endedAt > log.answeredAt) " · " + com.chatapp.messenger.ui.common.formatDuration(log.endedAt - log.answeredAt) else ""
          Text("${com.chatapp.messenger.ui.common.dayLabel(log.createdAt)}, ${com.chatapp.messenger.ui.common.timeOf(context, log.createdAt)}$dur", color = LocalChatColors.current.muted, fontSize = 14.sp)
        }
      }
      Box(Modifier.size(42.dp).clip(CircleShape).background(Brand.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        Icon(if (log.video) Icons.Default.Videocam else Icons.Default.Call, "Call back", tint = Brand, modifier = Modifier.size(20.dp))
      }
    }
    DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(16.dp)) {
      DropdownMenuItem({ Text("Voice call") }, { menu = false; peer?.let { context.startActivity(CallActivity.outgoingIntent(context, it.uid, false)) } })
      DropdownMenuItem({ Text("Video call") }, { menu = false; peer?.let { context.startActivity(CallActivity.outgoingIntent(context, it.uid, true)) } })
      DropdownMenuItem({ Text("Delete from call log", color = Danger) }, { menu = false; Repo.deleteCallLog(log.id) })
    }
  }
}
