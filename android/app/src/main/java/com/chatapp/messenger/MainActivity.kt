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
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import com.chatapp.messenger.data.LocalStore
import com.chatapp.messenger.ui.home.StarredScreen
import com.chatapp.messenger.ui.home.LockScreen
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

/** Something shared into the app from another app (text or an image). */
data class SharedContent(val text: String?, val image: Uri?)

class MainActivity : ComponentActivity() {
  companion object {
    const val EXTRA_CHAT_ID = "chatId"
  }

  private val pendingChat = mutableStateOf<String?>(null)
  val pendingShare = mutableStateOf<SharedContent?>(null)

  // ----- app lock -----
  private val locked = mutableStateOf(false)
  private var backgroundedAt = 0L
  private val confirmCredential = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
    if (it.resultCode == RESULT_OK) locked.value = false
  }

  private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
    if (it[Manifest.permission.READ_CONTACTS] == true) lifecycleScope.launch { ContactBook.refresh(this@MainActivity) }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    readIntent(intent)
    val configured = Repo.isConfigured(this)
    if (LocalStore.appLock.value && savedInstanceState == null) locked.value = true
    lifecycleScope.launch {
      kotlinx.coroutines.flow.combine(LocalStore.screenSecurity, LocalStore.appLock) { a, b -> a to b }.collect { (secure, lock) ->
        if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        // Hide the chat list from the recent-apps preview while the app lock is on.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!lock)
      }
    }
    setContent {
      val theme by Prefs.theme.collectAsState()
      val isLocked by locked
      ChatTheme(theme) {
        // Status / navigation bar icons follow the app's theme, not just the phone's.
        val dark = com.chatapp.messenger.ui.theme.LocalChatColors.current.dark
        androidx.compose.runtime.SideEffect {
          androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
          }
        }
        Surface(color = MaterialTheme.colorScheme.background) {
          if (!configured) SetupNeededScreen() else Box(Modifier.fillMaxSize()) {
            AppNav()
            if (isLocked) LockScreen(onUnlock = { authenticate() })
          }
        }
      }
    }
  }

  override fun onStop() {
    super.onStop()
    if (!isChangingConfigurations) backgroundedAt = System.currentTimeMillis()
  }

  override fun onStart() {
    super.onStart()
    if (!LocalStore.appLock.value || backgroundedAt == 0L) return
    // "Immediately" still allows 5 s, so taking a photo or picking a file doesn't lock the app.
    val grace = maxOf(5, LocalStore.lockAfter.value) * 1000L
    if (System.currentTimeMillis() - backgroundedAt >= grace) locked.value = true
  }

  /** Fingerprint / face / screen lock, using the system prompt. */
  @Suppress("DEPRECATION")
  fun authenticate() {
    val keyguard = getSystemService(KeyguardManager::class.java)
    if (!keyguard.isDeviceSecure) {
      // The phone has no screen lock any more, so there's nothing to check against.
      LocalStore.setAppLock(false); locked.value = false; return
    }
    val callback = object : BiometricPrompt.AuthenticationCallback() {
      override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) { locked.value = false }
    }
    when {
      Build.VERSION.SDK_INT >= 30 -> BiometricPrompt.Builder(this)
        .setTitle("Unlock Chat App")
        .setSubtitle("Use your fingerprint, face or screen lock")
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        .build().authenticate(CancellationSignal(), mainExecutor, callback)
      Build.VERSION.SDK_INT == 29 -> BiometricPrompt.Builder(this)
        .setTitle("Unlock Chat App")
        .setDeviceCredentialAllowed(true)
        .build().authenticate(CancellationSignal(), mainExecutor, callback)
      else -> keyguard.createConfirmDeviceCredentialIntent("Unlock Chat App", null)
        ?.let { confirmCredential.launch(it) } ?: run { locked.value = false }
    }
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
      if (text != null || image != null) pendingShare.value = SharedContent(text, image)
    }
  }

  /** Called once the user is signed in with a profile. */
  fun onSignedIn() {
    Session.start(lifecycleScope, this)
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
    NavHost(nav, startDestination = start) {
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
      composable(
        "chat/{id}?focus={focus}",
        arguments = listOf(navArgument("focus") { type = NavType.StringType; nullable = true; defaultValue = null }),
      ) { ChatScreen(nav, it.arguments?.getString("id").orEmpty(), it.arguments?.getString("focus")) }
      composable(
        "starred?chat={chat}",
        arguments = listOf(navArgument("chat") { type = NavType.StringType; nullable = true; defaultValue = null }),
      ) { StarredScreen(nav, it.arguments?.getString("chat")) }
      composable("info/{id}") { ChatInfoScreen(nav, it.arguments?.getString("id").orEmpty()) }
      composable("contacts/{mode}") { ContactsScreen(nav, it.arguments?.getString("mode") ?: "chat") }
      composable("newgroup") { NewGroupScreen(nav) }
      composable("settings") { SettingsScreen(nav, onSignedOut = { relaunch() }) }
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
