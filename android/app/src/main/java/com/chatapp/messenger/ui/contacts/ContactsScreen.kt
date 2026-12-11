package com.chatapp.messenger.ui.contacts

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.chatapp.messenger.call.CallActivity
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.User
import com.chatapp.messenger.ui.common.Avatar
import com.chatapp.messenger.ui.home.PersonRow
import com.chatapp.messenger.ui.home.SectionLabel
import com.chatapp.messenger.ui.home.launchOpenChat
import com.chatapp.messenger.ui.theme.Brand
import com.chatapp.messenger.ui.theme.LocalChatColors
import kotlinx.coroutines.launch

private const val INVITE_TEXT = "Let's chat on Chat App! It's a fast, simple app for messages and calls."

/** mode: "chat" (start a chat) or "call" (pick someone to call). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(nav: NavController, mode: String) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val onApp by ContactBook.onApp.collectAsState()
  val notOnApp by ContactBook.notOnApp.collectAsState()
  val loading by ContactBook.loading.collectAsState()
  var hasPermission by remember { mutableStateOf(ContactBook.hasPermission(context)) }
  var searching by remember { mutableStateOf(false) }
  var query by remember { mutableStateOf("") }
  val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
    hasPermission = ok
    if (ok) scope.launch { ContactBook.refresh(context) }
  }
  val q = query.trim().lowercase()
  val users = onApp.filter { q.isEmpty() || ContactBook.displayName(it).lowercase().contains(q) || it.phone.contains(q) }
  val invites = notOnApp.filter { q.isEmpty() || it.name.lowercase().contains(q) || it.phone.contains(q) }

  fun invite(phone: String?) {
    val intent = if (phone != null) Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).putExtra("sms_body", INVITE_TEXT)
    else Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, INVITE_TEXT), "Invite a friend")
    runCatching { context.startActivity(intent) }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        title = {
          if (searching) SearchField(query) { query = it }
          else Column {
            Text(if (mode == "call") "Select contact" else "Select contact", fontSize = 19.sp)
            Text("${onApp.size} contacts", fontSize = 13.sp, color = LocalChatColors.current.muted)
          }
        },
        actions = {
          IconButton({ searching = !searching; query = "" }) { Icon(if (searching) Icons.Default.Close else Icons.Default.Search, "Search") }
          IconButton({ scope.launch { ContactBook.refresh(context) } }) { Icon(Icons.Default.Refresh, "Refresh") }
        },
      )
    },
  ) { padding ->
    Column(Modifier.padding(padding)) {
      if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Brand)
      if (!hasPermission) {
        Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
          Text("Allow access to your contacts to see which of your friends use Chat App.", color = LocalChatColors.current.muted)
          Spacer(Modifier.height(16.dp))
          Button({ askPermission.launch(Manifest.permission.READ_CONTACTS) }) { Text("Allow contacts") }
        }
        return@Column
      }
      LazyColumn(Modifier.fillMaxSize()) {
        if (mode == "chat" && q.isEmpty()) {
          item {
            ActionRow(Icons.Default.Group, "New group") { nav.navigate("newgroup") { popUpTo("home") } }
          }
          item { ActionRow(Icons.Default.Share, "Invite friends") { invite(null) } }
        }
        if (users.isNotEmpty()) item { SectionLabel("Contacts on Chat App") }
        items(users, key = { it.uid }) { u ->
          PersonRow(
            u.photoUrl, ContactBook.displayName(u), u.about,
            trailing = {
              if (mode == "call") Row {
                IconButton({ context.startActivity(CallActivity.outgoingIntent(context, u.uid, false)); nav.popBackStack() }) { Icon(Icons.Default.Call, "Voice call", tint = Brand) }
                IconButton({ context.startActivity(CallActivity.outgoingIntent(context, u.uid, true)); nav.popBackStack() }) { Icon(Icons.Default.Videocam, "Video call", tint = Brand) }
              }
            },
          ) {
            if (mode == "call") { context.startActivity(CallActivity.outgoingIntent(context, u.uid, false)); nav.popBackStack() }
            else scope.launchOpenChat(nav, u.uid, replaceCurrent = true)
          }
        }
        if (!loading && users.isEmpty() && q.isEmpty()) item {
          Text(
            "None of your contacts are on Chat App yet. Invite them below. Contacts appear here once they sign up with the number saved in your phone.",
            color = LocalChatColors.current.muted, modifier = Modifier.padding(20.dp),
          )
        }
        if (invites.isNotEmpty()) item { SectionLabel("Invite to Chat App") }
        items(invites, key = { "i" + it.phone }) { c ->
          PersonRow(null, c.name, c.phone, trailing = { TextButton({ invite(c.phone) }) { Text("Invite", color = Brand) } }) { invite(c.phone) }
        }
      }
    }
  }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit) {
  BasicTextField(
    value = value, onValueChange = onChange, singleLine = true,
    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
    cursorBrush = SolidColor(Brand),
    decorationBox = { inner -> if (value.isEmpty()) Text("Search name or number…", color = LocalChatColors.current.muted); inner() },
    modifier = Modifier.fillMaxWidth(),
  )
}

@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
  Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(Brand), contentAlignment = Alignment.Center) {
      Icon(icon, null, tint = Color.White)
    }
    Spacer(Modifier.width(14.dp))
    Text(label, fontSize = 16.sp, fontWeight = FontWeight.Medium)
  }
}

/** Pick members (from contacts on the app), then name the group. Also used to add members to an existing group. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberPicker(
  title: String,
  exclude: Set<String>,
  onBack: () -> Unit,
  onNext: (List<User>) -> Unit,
  nextIcon: androidx.compose.ui.graphics.vector.ImageVector = Icons.AutoMirrored.Filled.ArrowForward,
) {
  val contacts by ContactBook.onApp.collectAsState()
  val selected = remember { mutableStateListOf<User>() }
  var query by remember { mutableStateOf("") }
  val list = contacts.filter { it.uid !in exclude }
    .filter { query.isBlank() || ContactBook.displayName(it).lowercase().contains(query.lowercase()) }
  Scaffold(
    topBar = {
      TopAppBar(
        navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        title = {
          Column {
            Text(title, fontSize = 19.sp)
            Text(if (selected.isEmpty()) "Add members" else "${selected.size} of ${list.size} selected", fontSize = 13.sp, color = LocalChatColors.current.muted)
          }
        },
      )
    },
    floatingActionButton = {
      if (selected.isNotEmpty()) FloatingActionButton({ onNext(selected.toList()) }, containerColor = Brand, contentColor = Color.White) {
        Icon(nextIcon, "Next")
      }
    },
  ) { padding ->
    Column(Modifier.padding(padding)) {
      if (selected.isNotEmpty()) LazyRow(Modifier.padding(vertical = 8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(selected, key = { it.uid }) { u ->
          Column(Modifier.width(60.dp).clickable { selected.remove(u) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(u.photoUrl, ContactBook.displayName(u), 48.dp)
            Text(ContactBook.displayName(u), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
      OutlinedTextField(query, { query = it }, placeholder = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp))
      LazyColumn(Modifier.fillMaxSize()) {
        if (list.isEmpty()) item { Text("No contacts on Chat App to add.", color = LocalChatColors.current.muted, modifier = Modifier.padding(24.dp)) }
        items(list, key = { it.uid }) { u ->
          val on = selected.any { it.uid == u.uid }
          PersonRow(
            u.photoUrl, ContactBook.displayName(u), u.about,
            trailing = { if (on) Box(Modifier.size(24.dp).clip(CircleShape).background(Brand), contentAlignment = Alignment.Center) { Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) } },
          ) { if (on) selected.removeAll { it.uid == u.uid } else selected.add(u) }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewGroupScreen(nav: NavController) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var members by remember { mutableStateOf<List<User>?>(null) }
  var name by remember { mutableStateOf("") }
  var photo by remember { mutableStateOf<Uri?>(null) }
  var busy by remember { mutableStateOf(false) }
  var error by remember { mutableStateOf<String?>(null) }
  val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { photo = it ?: photo }

  val chosen = members
  if (chosen == null) {
    MemberPicker("New group", exclude = setOf(Repo.uid), onBack = { nav.popBackStack() }, onNext = { members = it })
    return
  }
  Scaffold(
    topBar = {
      TopAppBar(
        navigationIcon = { IconButton({ members = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        title = { Text("New group") },
      )
    },
    floatingActionButton = {
      FloatingActionButton(
        onClick = {
          if (name.isBlank() || busy) return@FloatingActionButton
          busy = true
          scope.launch {
            try {
              val id = Repo.createGroup(context, name, chosen.map { it.uid }, photo)
              nav.navigate("chat/$id") { popUpTo("home") }
            } catch (e: Exception) {
              error = e.localizedMessage
            } finally { busy = false }
          }
        },
        containerColor = Brand, contentColor = Color.White,
      ) { if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp) else Icon(Icons.Default.Check, "Create") }
    },
  ) { padding ->
    Column(Modifier.padding(padding).padding(16.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
          contentAlignment = Alignment.Center,
        ) {
          if (photo != null) AsyncImage(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
          else Icon(Icons.Default.AddAPhoto, "Group photo", tint = LocalChatColors.current.muted)
        }
        Spacer(Modifier.width(16.dp))
        OutlinedTextField(name, { name = it.take(60) }, label = { Text("Group name") }, singleLine = true, modifier = Modifier.weight(1f))
      }
      if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
      Spacer(Modifier.height(24.dp))
      Text("Members: ${chosen.size}", color = LocalChatColors.current.muted)
      Spacer(Modifier.height(8.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(chosen, key = { it.uid }) { u ->
          Column(Modifier.width(60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(u.photoUrl, ContactBook.displayName(u), 48.dp)
            Text(ContactBook.displayName(u), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
  }
}
