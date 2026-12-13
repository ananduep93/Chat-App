package com.chatapp.messenger.ui.profile

import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.TextFields
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.chatapp.messenger.call.CallActivity
import com.chatapp.messenger.data.Chat
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.Prefs
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import com.chatapp.messenger.data.User
import com.chatapp.messenger.ui.common.Avatar
import com.chatapp.messenger.ui.common.ChatAvatar
import com.chatapp.messenger.ui.common.chatTitle
import com.chatapp.messenger.ui.common.lastSeenText
import com.chatapp.messenger.ui.contacts.MemberPicker
import com.chatapp.messenger.ui.home.PersonRow
import com.chatapp.messenger.ui.home.SectionLabel
import com.chatapp.messenger.ui.home.launchOpenChat
import com.chatapp.messenger.ui.theme.Brand
import com.chatapp.messenger.ui.theme.LocalChatColors
import kotlinx.coroutines.launch

// ---------------- contact / group info ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatInfoScreen(nav: NavController, chatId: String) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val chat by remember(chatId) { Repo.chatFlow(chatId) }.collectAsState(Session.chats.value.firstOrNull { it.id == chatId })
  val users by Session.users.collectAsState()
  val me by Session.me.collectAsState()
  var adding by remember { mutableStateOf(false) }
  var editName by remember { mutableStateOf(false) }
  var memberMenu by remember { mutableStateOf<User?>(null) }
  var confirmLeave by remember { mutableStateOf(false) }
  val c = chat ?: return
  val isAdmin = Repo.uid in c.admins
  val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) scope.launch { runCatching { Repo.setGroupPhoto(context, chatId, uri) } }
  }

  if (adding) {
    MemberPicker("Add members", exclude = c.members.toSet(), onBack = { adding = false }, onNext = { picked ->
      Repo.addMembers(c, picked.map { it.uid }, picked.joinToString(", ") { ContactBook.displayName(it) })
      adding = false
    })
    return
  }

  val other = if (c.isGroup) null else users[c.other(Repo.uid)]
  val blocked = other != null && me?.blocked?.contains(other.uid) == true

  Scaffold(topBar = {
    TopAppBar(
      navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
      title = { Text(if (c.isGroup) "Group info" else "Contact info") },
    )
  }) { padding ->
    LazyColumn(Modifier.padding(padding)) {
      item {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
          Box {
            ChatAvatar(c, users, 130.dp)
            if (c.isGroup && isAdmin) Box(
              Modifier.align(Alignment.BottomEnd).size(40.dp).clip(CircleShape).background(Brand)
                .clickable { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
              contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.CameraAlt, "Change photo", tint = Color.White, modifier = Modifier.size(20.dp)) }
          }
          Spacer(Modifier.height(12.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(chatTitle(c, users), fontSize = 24.sp, fontWeight = FontWeight.Medium)
            if (c.isGroup && isAdmin) IconButton({ editName = true }) { Icon(Icons.Default.Edit, "Edit name", tint = LocalChatColors.current.muted) }
          }
          if (other != null) {
            Text(other.phone, color = LocalChatColors.current.muted, fontSize = 16.sp)
            if (!ContactBook.isSaved(other) && other.name.isNotBlank()) Text("~${other.name}", color = LocalChatColors.current.muted)
            lastSeenText(context, other).takeIf { it.isNotBlank() }?.let { Text(it, color = LocalChatColors.current.muted, fontSize = 13.sp) }
          } else Text("Group · ${c.members.size} members", color = LocalChatColors.current.muted)
          if (other != null && !blocked) Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            InfoAction(Icons.Default.Call, "Audio") { context.startActivity(CallActivity.outgoingIntent(context, other.uid, false)) }
            InfoAction(Icons.Default.Videocam, "Video") { context.startActivity(CallActivity.outgoingIntent(context, other.uid, true)) }
          }
        }
        HorizontalDivider(thickness = 8.dp, color = MaterialTheme.colorScheme.surfaceVariant)
      }
      item {
        val about = if (c.isGroup) c.description else other?.about.orEmpty()
        if (about.isNotBlank() || (c.isGroup && isAdmin)) ListItem(
          headlineContent = { Text(about.ifBlank { "Add group description" }) },
          supportingContent = { Text(if (c.isGroup) "Description" else "About") },
          modifier = if (c.isGroup && isAdmin) Modifier.clickable { editName = true } else Modifier,
        )
        val muted = com.chatapp.messenger.ui.common.isMuted(c)
        var muteDialog by remember { mutableStateOf(false) }
        ListItem(
          headlineContent = { Text("Mute notifications") },
          supportingContent = if (muted) {{ Text(com.chatapp.messenger.ui.common.muteLabel(c)) }} else null,
          leadingContent = { Icon(Icons.AutoMirrored.Filled.VolumeOff, null) },
          trailingContent = {
            Switch(muted, { on -> if (on) muteDialog = true else com.chatapp.messenger.ui.common.unmute(c) })
          },
        )
        if (muteDialog) com.chatapp.messenger.ui.common.MuteDialog(c) { muteDialog = false }
        HorizontalDivider(thickness = 8.dp, color = MaterialTheme.colorScheme.surfaceVariant)
      }
      if (c.isGroup) {
        item { SectionLabel("${c.members.size} members") }
        if (isAdmin) item {
          ListItem(
            headlineContent = { Text("Add members") },
            leadingContent = { Box(Modifier.size(42.dp).clip(CircleShape).background(Brand), contentAlignment = Alignment.Center) { Icon(Icons.Default.PersonAdd, null, tint = Color.White) } },
            modifier = Modifier.clickable { adding = true },
          )
        }
        items(c.members.sortedBy { if (it == Repo.uid) "" else ContactBook.displayName(users[it]) }, key = { it }) { uid ->
          val u = users[uid]
          Box {
            PersonRow(
              u?.photoUrl, ContactBook.displayName(u), u?.about.orEmpty(),
              trailing = { if (uid in c.admins) Text("Group admin", color = Brand, fontSize = 12.sp, modifier = Modifier.border(1.dp, Brand, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp)) },
            ) { if (uid != Repo.uid && u != null) memberMenu = u }
            androidx.compose.material3.DropdownMenu(memberMenu?.uid == uid, { memberMenu = null }) {
              androidx.compose.material3.DropdownMenuItem({ Text("Message ${ContactBook.displayName(u)}") }, {
                memberMenu = null; scope.launchOpenChat(nav, uid)
              })
              if (isAdmin) {
                val admin = uid in c.admins
                androidx.compose.material3.DropdownMenuItem({ Text(if (admin) "Dismiss as admin" else "Make group admin") }, {
                  memberMenu = null; Repo.setAdmin(c, uid, !admin)
                })
                androidx.compose.material3.DropdownMenuItem({ Text("Remove ${ContactBook.displayName(u)}") }, {
                  memberMenu = null; Repo.removeMember(c, uid, ContactBook.displayName(u))
                })
              }
            }
          }
        }
        item {
          HorizontalDivider(thickness = 8.dp, color = MaterialTheme.colorScheme.surfaceVariant)
          if (Repo.uid in c.members) DangerItem(Icons.AutoMirrored.Filled.ExitToApp, "Exit group") { confirmLeave = true }
        }
      } else if (other != null) {
        item {
          DangerItem(Icons.Default.Block, if (blocked) "Unblock ${ContactBook.displayName(other)}" else "Block ${ContactBook.displayName(other)}") {
            Repo.setBlocked(other.uid, !blocked)
          }
        }
      }
      item { DangerItem(Icons.Default.Delete, "Clear chat") { Repo.clearChat(chatId); nav.popBackStack() } }
    }
  }

  if (editName) EditGroupDialog(c, onDismiss = { editName = false })
  if (confirmLeave) AlertDialog(
    onDismissRequest = { confirmLeave = false },
    title = { Text("Exit \"${c.name}\"?") },
    confirmButton = { TextButton({ Repo.leaveGroup(c); confirmLeave = false; nav.popBackStack("home", false) }) { Text("Exit", color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton({ confirmLeave = false }) { Text("Cancel") } },
  )
}

@Composable
private fun EditGroupDialog(c: Chat, onDismiss: () -> Unit) {
  var name by remember { mutableStateOf(c.name) }
  var desc by remember { mutableStateOf(c.description) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Edit group") },
    text = {
      Column {
        OutlinedTextField(name, { name = it.take(60) }, label = { Text("Group name") }, singleLine = true)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(desc, { desc = it.take(500) }, label = { Text("Description") }, maxLines = 4)
      }
    },
    confirmButton = {
      TextButton({
        if (name.isNotBlank()) {
          Repo.updateGroup(c.id, mapOf("name" to name.trim(), "description" to desc.trim()))
          if (name.trim() != c.name) Repo.sendSystem(c.id, "changed the group name to \"${name.trim()}\"")
        }
        onDismiss()
      }) { Text("Save") }
    },
    dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun InfoAction(icon: ImageVector, label: String, onClick: () -> Unit) {
  Column(
    Modifier.clip(MaterialTheme.shapes.medium).border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
      .clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Icon(icon, label, tint = Brand)
    Text(label, fontSize = 13.sp)
  }
}

@Composable
private fun DangerItem(icon: ImageVector, label: String, onClick: () -> Unit) {
  ListItem(
    headlineContent = { Text(label, color = MaterialTheme.colorScheme.error) },
    leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.error) },
    modifier = Modifier.clickable(onClick = onClick),
  )
}

// ---------------- settings ----------------

private val WALLPAPERS = listOf(0L, 0xFFD7E3D4, 0xFFF2E7D5, 0xFFCFE0F0, 0xFFF4D9DF, 0xFF2A3942, 0xFF102A24)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(nav: NavController, onSignedOut: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val me by Session.me.collectAsState()
  val users by Session.users.collectAsState()
  val theme by Prefs.theme.collectAsState()
  var editProfile by remember { mutableStateOf(false) }
  var themeDialog by remember { mutableStateOf(false) }
  var wallpaperDialog by remember { mutableStateOf(false) }
  val pickWallpaper = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) scope.launch {
      runCatching { Prefs.setWallpaperImage(context, uri) }
        .onSuccess { android.widget.Toast.makeText(context, "Wallpaper set", android.widget.Toast.LENGTH_SHORT).show() }
        .onFailure { android.widget.Toast.makeText(context, "Couldn't use that photo", android.widget.Toast.LENGTH_SHORT).show() }
    }
  }
  var logoutDialog by remember { mutableStateOf(false) }
  var blockedDialog by remember { mutableStateOf(false) }
  val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
    if (uri != null) scope.launch { runCatching { Repo.saveProfile(me?.name.orEmpty(), me?.about, uri, context) } }
  }

  Scaffold(topBar = {
    TopAppBar(
      navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
      title = { Text("Settings") },
    )
  }) { padding ->
    LazyColumn(Modifier.padding(padding)) {
      item {
        Row(Modifier.fillMaxWidth().clickable { editProfile = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
          Box {
            Avatar(me?.photoUrl, me?.name.orEmpty(), 64.dp)
            Box(
              Modifier.align(Alignment.BottomEnd).size(24.dp).clip(CircleShape).background(Brand)
                .clickable { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
              contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.CameraAlt, "Change photo", tint = Color.White, modifier = Modifier.size(14.dp)) }
          }
          Spacer(Modifier.width(16.dp))
          Column(Modifier.weight(1f)) {
            Text(me?.name.orEmpty(), fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Text(me?.about.orEmpty(), color = LocalChatColors.current.muted, maxLines = 1)
            Text(me?.phone.orEmpty(), color = LocalChatColors.current.muted, fontSize = 13.sp)
          }
          Icon(Icons.Default.Edit, "Edit", tint = Brand)
        }
        HorizontalDivider()
      }
      item { SectionLabel("Privacy") }
      item {
        ListItem(
          headlineContent = { Text("Last seen and online") },
          supportingContent = { Text("If off, others can't see when you were last online") },
          leadingContent = { Icon(Icons.Default.Visibility, null) },
          trailingContent = { Switch(me?.showLastSeen ?: true, { Repo.updateMe(mapOf("showLastSeen" to it)) }) },
        )
        ListItem(
          headlineContent = { Text("Read receipts") },
          supportingContent = { Text("If off, you won't send blue ticks") },
          leadingContent = { Icon(Icons.Default.DoneAll, null) },
          trailingContent = { Switch(me?.readReceipts ?: true, { Repo.updateMe(mapOf("readReceipts" to it)) }) },
        )
        ListItem(
          headlineContent = { Text("Blocked contacts") },
          supportingContent = { Text("${me?.blocked?.size ?: 0}") },
          leadingContent = { Icon(Icons.Default.Block, null) },
          modifier = Modifier.clickable { blockedDialog = true },
        )
        val lockOn by com.chatapp.messenger.security.AppLock.enabled.collectAsState()
        ListItem(
          headlineContent = { Text("App lock") },
          supportingContent = { Text("Ask for your fingerprint, face or screen lock to open the app") },
          leadingContent = { Icon(Icons.Default.Lock, null) },
          trailingContent = {
            Switch(lockOn, { on ->
              (context as? androidx.fragment.app.FragmentActivity)?.let { com.chatapp.messenger.security.AppLock.setEnabled(it, on) }
            })
          },
        )
      }
      item { SectionLabel("Chats") }
      item {
        ListItem(
          headlineContent = { Text("Starred messages") },
          leadingContent = { Icon(Icons.Default.Star, null) },
          modifier = Modifier.clickable { nav.navigate("starred") },
        )
        ListItem(
          headlineContent = { Text("Theme") },
          supportingContent = { Text(when (theme) { "light" -> "Light"; "dark" -> "Dark"; else -> "System default" }) },
          leadingContent = { Icon(Icons.Default.DarkMode, null) },
          modifier = Modifier.clickable { themeDialog = true },
        )
        AccentPicker()
        run {
          val scale by com.chatapp.messenger.data.LocalStore.fontScale.collectAsState()
          val enter by com.chatapp.messenger.data.LocalStore.enterToSend.collectAsState()
          ListItem(
            headlineContent = { Text("Message text size") },
            supportingContent = { Text(when { scale < 0.95f -> "Small"; scale > 1.05f -> "Large"; else -> "Default" }) },
            leadingContent = { Icon(Icons.Default.TextFields, null) },
            modifier = Modifier.clickable {
              com.chatapp.messenger.data.LocalStore.setFontScale(when { scale < 0.95f -> 1f; scale > 1.05f -> 0.88f; else -> 1.15f })
            },
          )
          ListItem(
            headlineContent = { Text("Enter is send") },
            supportingContent = { Text("Use the keyboard's send key instead of a new line") },
            leadingContent = { Icon(Icons.AutoMirrored.Filled.Send, null) },
            trailingContent = { Switch(enter, { com.chatapp.messenger.data.LocalStore.setEnterToSend(it) }) },
          )
        }
        ListItem(
          headlineContent = { Text("Wallpaper") },
          leadingContent = { Icon(Icons.Default.Wallpaper, null) },
          modifier = Modifier.clickable { wallpaperDialog = true },
        )
      }
      item { SectionLabel("Notifications") }
      item {
        var stayConnected by remember { mutableStateOf(com.chatapp.messenger.data.Prefs.backgroundConnection(context)) }
        ListItem(
          headlineContent = { Text("Stay connected in background") },
          supportingContent = {
            Text(
              if (com.chatapp.messenger.push.PushSender.enabled) "Usually not needed: messages arrive as push notifications. Turn on only if notifications are late. Keeps the app running with a permanent notification."
              else "Keeps the app running with a permanent notification so messages arrive when it's closed. Off: the app stops when you leave it."
            )
          },
          leadingContent = { Icon(Icons.Default.Notifications, null) },
          trailingContent = {
            Switch(stayConnected, { on ->
              stayConnected = on
              com.chatapp.messenger.data.Prefs.setBackgroundConnection(context, on)
              if (on) com.chatapp.messenger.push.SyncService.start(context) else com.chatapp.messenger.push.SyncService.stop(context)
            })
          },
        )
        ListItem(
          headlineContent = { Text("Notification settings") },
          supportingContent = { Text("Message preview, tones, vibration, pop-ups and group notifications") },
          leadingContent = { Icon(Icons.Default.Notifications, null) },
          modifier = Modifier.clickable { nav.navigate("settings/notifications") },
        )
        ListItem(
          headlineContent = { Text("Run in background") },
          supportingContent = { Text("Allow Chat App to ignore battery saving so messages and calls arrive when it's closed") },
          leadingContent = { Icon(Icons.Default.Lock, null) },
          modifier = Modifier.clickable {
            val pm = context.getSystemService(android.os.PowerManager::class.java)
            if (pm.isIgnoringBatteryOptimizations(context.packageName)) {
              android.widget.Toast.makeText(context, "Already allowed", android.widget.Toast.LENGTH_SHORT).show()
            } else runCatching {
              @android.annotation.SuppressLint("BatteryLife")
              val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + context.packageName))
              context.startActivity(i)
            }
          },
        )
      }
      item { SectionLabel("Account") }
      item {
        ListItem(
          headlineContent = { Text("Security") },
          supportingContent = { Text("Messages are stored in your Firebase project and protected by its security rules") },
          leadingContent = { Icon(Icons.Default.Lock, null) },
        )
        ListItem(
          headlineContent = { Text("Check for updates") },
          supportingContent = { Text("You have version " + com.chatapp.messenger.BuildConfig.VERSION_NAME) },
          leadingContent = { Icon(Icons.Default.SystemUpdate, null) },
          modifier = Modifier.clickable {
            scope.launch {
              if (!com.chatapp.messenger.update.Updater.check(force = true))
                android.widget.Toast.makeText(context, "You have the latest version", android.widget.Toast.LENGTH_SHORT).show()
            }
          },
        )
        DangerItem(Icons.AutoMirrored.Filled.Logout, "Log out") { logoutDialog = true }
        Text(
          "Chat App " + com.chatapp.messenger.BuildConfig.VERSION_NAME, color = LocalChatColors.current.muted, fontSize = 12.sp,
          modifier = Modifier.fillMaxWidth().padding(24.dp),
        )
      }
    }
  }

  if (editProfile) {
    var name by remember { mutableStateOf(me?.name.orEmpty()) }
    var about by remember { mutableStateOf(me?.about.orEmpty()) }
    AlertDialog(
      onDismissRequest = { editProfile = false },
      title = { Text("Profile") },
      text = {
        Column {
          OutlinedTextField(name, { name = it.take(40) }, label = { Text("Name") }, singleLine = true)
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(about, { about = it.take(140) }, label = { Text("About") }, maxLines = 3)
          Text("This name is shown to people who haven't saved your number.", fontSize = 12.sp, color = LocalChatColors.current.muted, modifier = Modifier.padding(top = 8.dp))
        }
      },
      confirmButton = {
        TextButton({
          if (name.isNotBlank()) Repo.updateMe(mapOf("name" to name.trim(), "about" to about.trim()))
          editProfile = false
        }) { Text("Save") }
      },
      dismissButton = { TextButton({ editProfile = false }) { Text("Cancel") } },
    )
  }

  if (themeDialog) AlertDialog(
    onDismissRequest = { themeDialog = false },
    title = { Text("Choose theme") },
    text = {
      Column {
        listOf("system" to "System default", "light" to "Light", "dark" to "Dark").forEach { (k, label) ->
          Row(Modifier.fillMaxWidth().clickable { Prefs.setTheme(context, k); themeDialog = false }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(theme == k, { Prefs.setTheme(context, k); themeDialog = false })
            Text(label)
          }
        }
      }
    },
    confirmButton = {},
  )

  if (wallpaperDialog) AlertDialog(
    onDismissRequest = { wallpaperDialog = false },
    title = { Text("Chat wallpaper") },
    text = {
      Column {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WALLPAPERS.forEach { color ->
          Box(
            Modifier.size(34.dp).clip(CircleShape)
              .background(if (color == 0L) LocalChatColors.current.chatBackground else Color(color))
              .border(2.dp, if (Prefs.wallpaper(context) == color) Brand else MaterialTheme.colorScheme.outline, CircleShape)
              .clickable { Prefs.setWallpaper(context, color); wallpaperDialog = false },
          )
        }
      }
      Spacer(Modifier.height(12.dp))
      TextButton({
        wallpaperDialog = false
        pickWallpaper.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
      }) { Icon(Icons.Default.Wallpaper, null); Spacer(Modifier.width(8.dp)); Text("Choose a photo") }
      }
    },
    confirmButton = { TextButton({ wallpaperDialog = false }) { Text("Done") } },
  )

  if (blockedDialog) AlertDialog(
    onDismissRequest = { blockedDialog = false },
    title = { Text("Blocked contacts") },
    text = {
      val list = me?.blocked.orEmpty()
      if (list.isEmpty()) Text("No blocked contacts")
      else Column {
        list.forEach { uid ->
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(ContactBook.displayName(users[uid]).let { if (it == "Unknown") uid.take(8) else it }, modifier = Modifier.weight(1f))
            TextButton({ Repo.setBlocked(uid, false) }) { Text("Unblock") }
          }
        }
      }
    },
    confirmButton = { TextButton({ blockedDialog = false }) { Text("Close") } },
  )

  if (logoutDialog) AlertDialog(
    onDismissRequest = { logoutDialog = false },
    title = { Text("Log out?") },
    text = { Text("Your chats stay saved in the database. Log in again with the same number to see them.") },
    confirmButton = {
      TextButton({ logoutDialog = false; com.chatapp.messenger.push.SyncService.stop(context); scope.launch { Repo.signOut(); onSignedOut() } }) { Text("Log out", color = MaterialTheme.colorScheme.error) }
    },
    dismissButton = { TextButton({ logoutDialog = false }) { Text("Cancel") } },
  )
}

@Composable
private fun AccentPicker() {
  val context = LocalContext.current
  val current by Prefs.accent.collectAsState()
  ListItem(
    headlineContent = { Text("Accent colour") },
    supportingContent = {
      Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        com.chatapp.messenger.ui.theme.Accents.forEach { a ->
          val on = a.key == current
          Box(
            Modifier.size(34.dp).clip(CircleShape)
              .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(a.light, a.second)))
              .border(if (on) 3.dp else 0.dp, if (on) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
              .clickable { Prefs.setAccent(context, a.key) },
            contentAlignment = Alignment.Center,
          ) {
            if (on) Icon(Icons.Default.Check, a.label, tint = Color.White, modifier = Modifier.size(18.dp))
          }
        }
      }
    },
    leadingContent = { Icon(Icons.Default.Palette, null) },
  )
}
