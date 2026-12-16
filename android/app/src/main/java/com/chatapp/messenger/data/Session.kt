package com.chatapp.messenger.data

import android.content.Context
import android.content.Intent
import com.chatapp.messenger.call.CallActivity
import com.chatapp.messenger.call.CallManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

/** Live data for the signed-in user, shared by all screens. */
@OptIn(ExperimentalCoroutinesApi::class)
object Session {
  private var job: Job? = null

  private val _me = MutableStateFlow<User?>(null)
  val me: StateFlow<User?> = _me

  private val _chats = MutableStateFlow<List<Chat>>(emptyList())
  val chats: StateFlow<List<Chat>> = _chats

  private val _chatsLoaded = MutableStateFlow(false)
  /** True once the chat list has been read (from the phone's copy or the server). */
  val chatsLoaded: StateFlow<Boolean> = _chatsLoaded

  private val _users = MutableStateFlow<Map<String, User>>(emptyMap())
  val users: StateFlow<Map<String, User>> = _users

  private val handledCalls = mutableSetOf<String>()
  private val ringing = mutableSetOf<String>()
  // Lives as long as the app process, so the background service and the screens share one connection.
  private val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)

  fun start(scope: CoroutineScope, context: Context) {
    if (job?.isActive == true) return
    paused = false
    val app = context.applicationContext
    job = appScope.launch {
      launch { Repo.userFlow(Repo.uid).collect { _me.value = it } }
      launch {
        Repo.chatsFlow().collect { list ->
          _chats.value = list
          _chatsLoaded.value = true
          // Tell senders their messages reached this phone (double grey tick).
          for (c in list) {
            val last = c.lastMessage ?: continue
            if (last.senderId != Repo.uid && last.ts > (c.delivered[Repo.uid] ?: 0)) Repo.markDelivered(c.id)
          }
        }
      }
      launch {
        combine(_chats, ContactBook.onApp) { chats, contacts ->
          (chats.flatMap { it.members } + contacts.map { it.uid } + Repo.uid).toSortedSet()
        }.distinctUntilChanged()
          .flatMapLatest { Repo.usersFlow(it) }
          .collect { _users.value = it }
      }
      launch {
        Repo.incomingCallsFlow().collect { calls ->
          val now = System.currentTimeMillis()
          // A call that stopped ringing (cancelled, answered elsewhere): remove its notification.
          val ids = calls.map { it.id }.toSet()
          if (ringing.removeAll { it !in ids }) com.chatapp.messenger.push.Notifications.cancelCall(app)
          for (call in calls) {
            if (call.id in handledCalls) continue
            handledCalls += call.id
            if (now - call.createdAt > 60_000) { CallManager.markStatus(call.id, "missed"); continue }
            if (CallManager.isBusy()) { CallManager.markStatus(call.id, "busy"); continue }
            ringing += call.id
            val foreground = androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState
              .isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
            if (foreground) {
              app.startActivity(CallActivity.incomingIntent(app, call.id, call.callerId, call.video).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else {
              // In the background Android only allows a full-screen call notification.
              val caller = _users.value[call.callerId] ?: Repo.getUser(call.callerId)
              com.chatapp.messenger.push.Notifications.showIncomingCall(app, call.id, call.callerId, ContactBook.displayName(caller), call.video)
            }
          }
        }
      }
      launch { ContactBook.refreshIfStale(app) }
      launch { Repo.cleanupMyExpiredStatuses() }
    }
  }

  /**
   * Stops listening to the database but keeps the last data, so the screens show it instantly
   * when the app comes back. Used when the app goes to the background, so it no longer keeps a
   * live connection (and the battery and data use that comes with it) after you leave it.
   */
  fun pause() {
    if (job == null) return
    job?.cancel()
    job = null
    paused = true
  }

  /** True after [pause]: the app was signed in and should reconnect when it comes back. */
  var paused = false
    private set

  fun stop() {
    job?.cancel()
    job = null
    paused = false
    _me.value = null
    _chats.value = emptyList()
    _chatsLoaded.value = false
    _users.value = emptyMap()
  }

  fun user(uid: String): User? = _users.value[uid]
}

/** Small persistent settings. */
object Prefs {
  private const val FILE = "settings"
  private val _theme = MutableStateFlow("system")
  val theme: StateFlow<String> = _theme
  private val _accent = MutableStateFlow("ocean")
  val accent: StateFlow<String> = _accent

  fun init(context: Context) {
    _theme.value = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("theme", "system") ?: "system"
    _accent.value = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("accent", "ocean") ?: "ocean"
  }

  fun setTheme(context: Context, mode: String) {
    _theme.value = mode
    context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("theme", mode).apply()
  }

  fun setAccent(context: Context, key: String) {
    _accent.value = key
    context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("accent", key).apply()
  }

  /** A photo picked as the chat wallpaper, or null. */
  fun wallpaperImage(context: Context): java.io.File? {
    val f = java.io.File(context.filesDir, "wallpaper.jpg")
    val on = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("wallpaperImage", false)
    return if (on && f.exists()) f else null
  }

  suspend fun setWallpaperImage(context: Context, uri: android.net.Uri) {
    val bytes = Media.compressImage(context, uri, 1600)
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { java.io.File(context.filesDir, "wallpaper.jpg").writeBytes(bytes) }
    context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("wallpaperImage", true).apply()
  }

  fun wallpaper(context: Context): Long = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getLong("wallpaper", 0L)
  fun setWallpaper(context: Context, color: Long) =
    context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putLong("wallpaper", color).putBoolean("wallpaperImage", false).apply()

  /**
   * "Stay connected in background": keeps a foreground service (with its permanent
   * "Chat App is active" notification) so messages arrive without the push server.
   * Off by default, because it keeps the app running all the time.
   */
  fun backgroundConnection(context: Context): Boolean =
    context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean("backgroundConnection", false)

  fun setBackgroundConnection(context: Context, on: Boolean) =
    context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("backgroundConnection", on).apply()
}
