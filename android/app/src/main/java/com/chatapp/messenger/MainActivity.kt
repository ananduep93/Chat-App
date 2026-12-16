package com.chatapp.messenger

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.navigation.compose.NavHost
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.Prefs
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import com.chatapp.messenger.ui.chat.ChatScreen
import com.chatapp.messenger.ui.contacts.ContactsScreen
import com.chatapp.messenger.ui.contacts.NewGroupScreen
import com.chatapp.messenger.ui.home.HomeScreen
import com.chatapp.messenger.ui.login.LoginScreen
import com.chatapp.messenger.ui.profile.ChatInfoScreen
import com.chatapp.messenger.ui.profile.SettingsScreen
import com.chatapp.messenger.ui.share.SharePickerScreen
import com.chatapp.messenger.ui.status.StatusComposerScreen
import com.chatapp.messenger.ui.status.StatusViewerScreen
import com.chatapp.messenger.ui.theme.ChatTheme

/** Something shared into the app from another app: text, photos, or stickers (WebP files). */
data class SharedContent(val text: String?, val images: List<Uri>)

class MainActivity : androidx.fragment.app.FragmentActivity() {
  companion object {
    const val EXTRA_CHAT_ID = "chatId"
  }

  private val pendingChat = mutableStateOf<String?>(null)
  private var signedInDone = false
  val pendingShare = mutableStateOf<SharedContent?>(null)

  private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
    if (it[Manifest.permission.READ_CONTACTS] == true) lifecycleScope.launch { ContactBook.refresh(this@MainActivity) }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    readIntent(intent)
    val configured = Repo.isConfigured(this)
    // Already signed in: start reading the chat list now, while the screen is being drawn, so the
    // chats (from the copy saved on the phone) are there as soon as the home screen shows.
    if (configured && Repo.auth.currentUser != null) Session.start(lifecycleScope, this)
    setContent {
      val theme by Prefs.theme.collectAsState()
      val accent by Prefs.accent.collectAsState()
      ChatTheme(theme, accent) {
        Surface(color = MaterialTheme.colorScheme.background) {
          if (!configured) SetupNeededScreen() else androidx.compose.foundation.layout.Box {
            AppNav()
            com.chatapp.messenger.update.UpdatePrompt()
            val locked by com.chatapp.messenger.security.AppLock.locked.collectAsState()
            if (locked) LockScreen { com.chatapp.messenger.security.AppLock.unlock(this@MainActivity) }
          }
        }
      }
    }
  }

  override fun onStart() {
    super.onStart()
    com.chatapp.messenger.security.AppLock.onForeground()
  }

  override fun onStop() {
    super.onStop()
    if (!isChangingConfigurations) com.chatapp.messenger.security.AppLock.onBackground()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    readIntent(intent)
  }

  private fun readIntent(intent: Intent?) {
    intent ?: return
    intent.getStringExtra(EXTRA_CHAT_ID)?.let { pendingChat.value = it }
    if (intent.action == Intent.ACTION_SEND) {
      val text = intent.getStringExtra(Intent.EXTRA_TEXT)
      val image = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
      else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
      if (text != null || image != null) pendingShare.value = SharedContent(text, listOfNotNull(image))
    } else if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
      val text = intent.getStringExtra(Intent.EXTRA_TEXT)
      val images = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
      else @Suppress("DEPRECATION") intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)).orEmpty().take(30)
      if (images.isNotEmpty()) pendingShare.value = SharedContent(text, images)
    }
  }

  /** Called once the user is signed in with a profile. */
  fun onSignedIn() {
    Session.start(lifecycleScope, this)
    // The home screen runs this each time you come back to it; the rest is needed once.
    if (signedInDone) return
    signedInDone = true
    com.chatapp.messenger.push.SyncService.start(this)
    Repo.refreshPushToken()
    Repo.setOnline(true)
    val wanted = buildList {
      add(Manifest.permission.READ_CONTACTS)
      if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
    if (wanted.isNotEmpty()) permissions.launch(wanted.toTypedArray())
  }

  @Composable
  private fun AppNav() {
    val nav = rememberNavController()
    val start = if (Repo.auth.currentUser == null) "login" else "home"
    NavHost(
      nav, startDestination = start,
      enterTransition = { slideInHorizontally(tween(280)) { it / 5 } + fadeIn(tween(220)) },
      exitTransition = { slideOutHorizontally(tween(280)) { -it / 10 } + fadeOut(tween(200)) },
      popEnterTransition = { slideInHorizontally(tween(280)) { -it / 10 } + fadeIn(tween(220)) },
      popExitTransition = { slideOutHorizontally(tween(280)) { it / 5 } + fadeOut(tween(200)) },
    ) {
      composable("login") {
        LoginScreen(onDone = {
          nav.navigate("home") { popUpTo("login") { inclusive = true } }
        })
      }
      composable("home") {
        LaunchedEffect(Unit) {
          if (!Repo.hasProfile()) nav.navigate("login") { popUpTo("home") { inclusive = true } } else onSignedIn()
        }
        HomeScreen(nav)
        val chat by pendingChat
        LaunchedEffect(chat) { chat?.let { pendingChat.value = null; nav.navigate("chat/$it") } }
        val share by pendingShare
        LaunchedEffect(share) { if (share != null) nav.navigate("share") }
      }
      composable("chat/{id}") { ChatScreen(nav, it.arguments?.getString("id").orEmpty()) }
      composable("info/{id}") { ChatInfoScreen(nav, it.arguments?.getString("id").orEmpty()) }
      composable("contacts/{mode}") { ContactsScreen(nav, it.arguments?.getString("mode") ?: "chat") }
      composable("newgroup") { NewGroupScreen(nav) }
      composable("settings") { SettingsScreen(nav, onSignedOut = { relaunch() }) }
      composable("broadcasts") { com.chatapp.messenger.ui.chat.BroadcastListsScreen(nav) }
      composable("broadcastnew") { com.chatapp.messenger.ui.chat.NewBroadcastScreen(nav) }
      composable("broadcast/{id}") { com.chatapp.messenger.ui.chat.BroadcastSendScreen(nav, it.arguments?.getString("id").orEmpty()) }
      composable("starred") { com.chatapp.messenger.ui.chat.StarredScreen(nav) }
      composable("starred/{id}") { com.chatapp.messenger.ui.chat.StarredScreen(nav, it.arguments?.getString("id")) }
      composable("settings/notifications") { com.chatapp.messenger.ui.settings.NotificationSettingsScreen(nav) }
      composable("status/new") { StatusComposerScreen(nav) }
      composable("status/{uid}") { StatusViewerScreen(nav, it.arguments?.getString("uid").orEmpty()) }
      composable("share") {
        SharePickerScreen(nav, pendingShare.value, onFinished = { pendingShare.value = null })
      }
    }
  }

  private fun relaunch() {
    Session.stop()
    finish()
    startActivity(Intent(this, MainActivity::class.java))
  }
}

@Composable
private fun SetupNeededScreen() {
  Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.Start,
  ) {
    Text("Firebase setup needed", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(16.dp))
    Text(
      "This copy of Chat App was built without a Firebase config file, so it can't sign in or send messages yet.\n\n" +
        "1. Create a Firebase project and add an Android app with package name com.chatapp.messenger.\n" +
        "2. Download google-services.json and put it in android/app/.\n" +
        "3. Build the APK again.\n\n" +
        "Full steps are in the project's README.",
      style = MaterialTheme.typography.bodyLarge,
    )
  }
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
  LaunchedEffect(Unit) { onUnlock() }
  androidx.compose.foundation.layout.Box(
    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
      .pointerInput(Unit) { detectTapGestures { } },
    contentAlignment = Alignment.Center,
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      androidx.compose.material3.Icon(
        androidx.compose.material.icons.Icons.Default.Lock, null,
        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp),
      )
      Spacer(Modifier.height(16.dp))
      Text("Chat App is locked", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleLarge)
      Spacer(Modifier.height(20.dp))
      androidx.compose.material3.Button(onUnlock) { Text("Unlock") }
    }
  }
}
