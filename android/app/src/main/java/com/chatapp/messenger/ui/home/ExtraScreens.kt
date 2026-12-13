package com.chatapp.messenger.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.LocalStore
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import com.chatapp.messenger.data.previewOf
import com.chatapp.messenger.ui.chat.formatMessage
import com.chatapp.messenger.ui.chat.stripFormatting
import com.chatapp.messenger.ui.common.Avatar
import com.chatapp.messenger.ui.common.chatTitle
import com.chatapp.messenger.ui.common.listTime
import com.chatapp.messenger.ui.theme.Brand
import com.chatapp.messenger.ui.theme.BrandGradient
import com.chatapp.messenger.ui.theme.LocalChatColors

/** All starred messages, newest star first. [chatId] limits the list to one chat. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StarredScreen(nav: NavController, chatId: String?) {
  val starred by LocalStore.starred.collectAsState()
  val chats by Session.chats.collectAsState()
  val users by Session.users.collectAsState()
  val context = LocalContext.current
  val colors = LocalChatColors.current
  val list = remember(starred, chatId) { starred.filter { chatId == null || it.chatId == chatId }.sortedByDescending { it.starredAt } }

  Scaffold(
    containerColor = MaterialTheme.colorScheme.background,
    topBar = {
      TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        title = {
          Column {
            Text("Starred messages", fontWeight = FontWeight.SemiBold)
            if (chatId != null) chats.firstOrNull { it.id == chatId }?.let {
              Text(chatTitle(it, users), fontSize = 13.sp, color = colors.muted)
            }
          }
        },
        actions = {
          if (list.isNotEmpty()) TextButton({ list.forEach { LocalStore.unstar(it.messageId) } }) { Text("Unstar all") }
        },
      )
    },
  ) { padding ->
    LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      if (list.isEmpty()) item {
        EmptyState(Icons.Default.Star, "No starred messages", "Long-press a message and tap the star to find it here quickly.")
      }
      items(list, key = { it.messageId }) { s ->
        val chat = chats.firstOrNull { it.id == s.chatId }
        val sender = if (s.senderId == Repo.uid) "You" else ContactBook.displayName(users[s.senderId])
        Column(
          Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { nav.navigate("chat/${s.chatId}?focus=${s.messageId}") }.padding(14.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(users[s.senderId]?.photoUrl, sender, 30.dp)
            Spacer(Modifier.width(10.dp))
            Text(
              sender + (chat?.let { " ▸ " + chatTitle(it, users) } ?: ""),
              fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text(listTime(context, s.createdAt), fontSize = 12.sp, color = colors.muted)
          }
          Spacer(Modifier.height(8.dp))
          Text(
            if (s.type == "text") formatMessage(s.text, "", onBrand = false)
            else androidx.compose.ui.text.AnnotatedString(previewOf(s.type, stripFormatting(s.text))),
            fontSize = 15.sp, maxLines = 6, overflow = TextOverflow.Ellipsis,
          )
          Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Star, null, tint = Color(0xFFFFB020), modifier = Modifier.size(16.dp))
            Text(
              "Unstar", color = Brand, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(start = 4.dp).clip(RoundedCornerShape(8.dp)).clickable { LocalStore.unstar(s.messageId) }.padding(4.dp),
            )
          }
        }
      }
    }
  }
}

/** Full-screen cover shown while the app lock is active. */
@Composable
fun LockScreen(onUnlock: () -> Unit) {
  LaunchedEffect(Unit) { onUnlock() }
  Box(
    Modifier.fillMaxSize()
      .background(Brush.verticalGradient(listOf(Color(0xFF0C2A5A), Color(0xFF0B1220))))
      // Swallow touches so nothing underneath can be used.
      .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
      Box(Modifier.size(96.dp).clip(RoundedCornerShape(32.dp)).background(BrandGradient), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Lock, null, tint = Color.White, modifier = Modifier.size(44.dp))
      }
      Spacer(Modifier.height(24.dp))
      Text("Chat App is locked", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
      Spacer(Modifier.height(8.dp))
      Text(
        "Unlock with your fingerprint, face or screen lock to continue.",
        color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(32.dp))
      Row(
        Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onUnlock)
          .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(Icons.Default.Fingerprint, null, tint = Color.White)
        Spacer(Modifier.width(10.dp))
        Text("Unlock", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
      }
    }
  }
}
