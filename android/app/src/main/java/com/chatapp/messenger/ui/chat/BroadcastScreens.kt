package com.chatapp.messenger.ui.chat

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.chatapp.messenger.data.Broadcasts
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import com.chatapp.messenger.ui.contacts.MemberPicker
import com.chatapp.messenger.ui.theme.Brand
import com.chatapp.messenger.ui.theme.LocalChatColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BroadcastListsScreen(nav: NavController) {
  val lists by Broadcasts.lists.collectAsState()
  val users by Session.users.collectAsState()
  Scaffold(
    topBar = {
      TopAppBar(
        navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        title = { Text("Broadcast lists") },
      )
    },
    floatingActionButton = {
      FloatingActionButton({ nav.navigate("broadcastnew") }, containerColor = Brand, contentColor = Color.White) {
        Icon(Icons.Default.Add, "New list")
      }
    },
  ) { padding ->
    LazyColumn(Modifier.padding(padding).fillMaxSize()) {
      item {
        Text(
          "Send one message to many people at once. Each person gets it as a private message from you, " +
            "and their replies come to your normal chat with them.",
          color = LocalChatColors.current.muted, modifier = Modifier.padding(16.dp),
        )
      }
      items(lists, key = { it.id }) { b ->
        ListItem(
          leadingContent = {
            Box(Modifier.size(46.dp).clip(CircleShape).background(LocalChatColors.current.accentBrush), contentAlignment = Alignment.Center) {
              Icon(Icons.Default.Campaign, null, tint = Color.White)
            }
          },
          headlineContent = { Text(b.name) },
          supportingContent = {
            Text(b.members.joinToString(", ") { ContactBook.displayName(users[it]) }, maxLines = 1, overflow = TextOverflow.Ellipsis)
          },
          modifier = Modifier.clickable { nav.navigate("broadcast/${b.id}") },
        )
      }
    }
  }
}

@Composable
fun NewBroadcastScreen(nav: NavController) {
  var picked by remember { mutableStateOf<List<String>?>(null) }
  var name by remember { mutableStateOf("") }
  val chosen = picked
  if (chosen == null) {
    MemberPicker("New broadcast", exclude = setOf(Repo.uid), onBack = { nav.popBackStack() }, onNext = { picked = it.map { u -> u.uid } }, nextIcon = Icons.Default.Check)
  } else AlertDialog(
    onDismissRequest = { picked = null },
    title = { Text("Name this list") },
    text = { OutlinedTextField(name, { name = it.take(50) }, placeholder = { Text("e.g. Class friends") }, singleLine = true) },
    confirmButton = {
      TextButton({
        val id = Broadcasts.create(name.trim(), chosen)
        nav.navigate("broadcast/$id") { popUpTo("broadcastnew") { inclusive = true } }
      }) { Text("Create") }
    },
    dismissButton = { TextButton({ picked = null }) { Text("Back") } },
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BroadcastSendScreen(nav: NavController, id: String) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val lists by Broadcasts.lists.collectAsState()
  val users by Session.users.collectAsState()
  val b = lists.firstOrNull { it.id == id }
  var text by remember { mutableStateOf("") }
  var sending by remember { mutableStateOf(false) }
  var confirmDelete by remember { mutableStateOf(false) }
  val sent = remember { mutableStateListOf<String>() }
  if (b == null) { nav.popBackStack(); return }
  Scaffold(topBar = {
    TopAppBar(
      navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
      title = {
        Column {
          Text(b.name)
          Text("${b.members.size} recipients", style = MaterialTheme.typography.bodySmall, color = LocalChatColors.current.muted)
        }
      },
      actions = { IconButton({ confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete list") } },
    )
  }) { padding ->
    Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
      LazyColumn(Modifier.weight(1f).fillMaxWidth().background(LocalChatColors.current.chatBackground), reverseLayout = true) {
        items(sent.reversed()) { t ->
          Box(Modifier.fillMaxWidth().padding(10.dp, 4.dp), contentAlignment = Alignment.CenterEnd) {
            Text(
              t, modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(LocalChatColors.current.bubbleOut).padding(12.dp, 8.dp),
            )
          }
        }
        item {
          Text(
            "To: " + b.members.joinToString(", ") { ContactBook.displayName(users[it]) },
            color = LocalChatColors.current.muted, modifier = Modifier.padding(16.dp),
          )
        }
      }
      Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(text, { text = it }, placeholder = { Text("Message") }, maxLines = 5, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Box(
          Modifier.size(52.dp).clip(CircleShape).background(LocalChatColors.current.accentBrush)
            .clickable(enabled = text.isNotBlank() && !sending) {
              val t = text.trim(); text = ""; sending = true
              scope.launch {
                val n = Broadcasts.send(b, t)
                sending = false
                sent.add(t)
                Toast.makeText(context, "Sent to $n of ${b.members.size}", Toast.LENGTH_SHORT).show()
              }
            },
          contentAlignment = Alignment.Center,
        ) { Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = Color.White) }
      }
      Spacer(Modifier.height(4.dp))
    }
  }
  if (confirmDelete) AlertDialog(
    onDismissRequest = { confirmDelete = false },
    title = { Text("Delete this broadcast list?") },
    text = { Text("Messages already sent stay in each chat.") },
    confirmButton = { TextButton({ confirmDelete = false; Broadcasts.delete(b.id); nav.popBackStack() }) { Text("Delete") } },
    dismissButton = { TextButton({ confirmDelete = false }) { Text("Cancel") } },
  )
}

