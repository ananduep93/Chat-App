package com.chatapp.messenger.ui.share

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.chatapp.messenger.SharedContent
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import com.chatapp.messenger.ui.common.ChatAvatar
import com.chatapp.messenger.ui.common.chatTitle
import kotlinx.coroutines.launch

/** Shown when text or a photo is shared into the app from another app. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharePickerScreen(nav: NavController, content: SharedContent?, onFinished: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val chats by Session.chats.collectAsState()
  val users by Session.users.collectAsState()
  if (content == null) { nav.popBackStack(); return }
  Scaffold(topBar = {
    TopAppBar(
      navigationIcon = { IconButton({ onFinished(); nav.popBackStack() }) { Icon(Icons.Default.Close, "Cancel") } },
      title = { Text("Send to…") },
    )
  }) { padding ->
    LazyColumn(Modifier.padding(padding)) {
      items(chats.sortedByDescending { it.lastMessage?.ts ?: it.updatedAt }, key = { it.id }) { chat ->
        Row(
          Modifier.fillMaxWidth().clickable {
            onFinished()
            scope.launch {
              try {
                content.image?.let { Repo.sendImage(context, chat, it, content.text.orEmpty(), null) }
                  ?: content.text?.let { Repo.sendText(chat, it, null) }
              } catch (e: Exception) {
                Toast.makeText(context, e.localizedMessage ?: "Couldn't send", Toast.LENGTH_LONG).show()
              }
            }
            nav.navigate("chat/${chat.id}") { popUpTo("home") }
          }.padding(horizontal = 16.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ChatAvatar(chat, users, 46.dp)
          Spacer(Modifier.width(14.dp))
          Text(chatTitle(chat, users), fontSize = 16.sp)
        }
      }
    }
  }
}
