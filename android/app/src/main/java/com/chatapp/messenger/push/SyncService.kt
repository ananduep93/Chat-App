package com.chatapp.messenger.push

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.chatapp.messenger.R
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import com.chatapp.messenger.data.previewOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps a live connection to the database while the app is in the background and shows
 * notifications for new messages and incoming calls. This replaces server push (Cloud Functions),
 * which needs the paid Firebase plan.
 */
class SyncService : Service() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private var started = false

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (Repo.uid.isEmpty() || !Repo.isConfigured(this) || !com.chatapp.messenger.data.Prefs.backgroundConnection(this)) {
      stopSelf()
      return START_NOT_STICKY
    }
    val notification = NotificationCompat.Builder(this, Notifications.CH_BACKGROUND)
      .setSmallIcon(R.drawable.ic_notification)
      .setContentTitle("Chat App is active")
      .setContentText("Ready to receive messages and calls")
      .setContentIntent(Notifications.openAppIntent(this))
      .setPriority(NotificationCompat.PRIORITY_MIN)
      .setOngoing(true)
      .setShowWhen(false)
      .build()
    try {
      ServiceCompat.startForeground(
        this, NOTIFICATION_ID, notification,
        if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0,
      )
    } catch (e: Exception) {
      // Android may refuse to start it from the background; the app still works while open.
      stopSelf()
      return START_NOT_STICKY
    }
    if (!started) {
      started = true
      Session.start(scope, this)
      watchMessages()
    }
    return START_STICKY
  }

  private fun watchMessages() {
    val prefs = getSharedPreferences("notified", MODE_PRIVATE)
    scope.launch {
      Session.chats.collect { chats ->
        val me = Repo.uid
        if (me.isEmpty()) return@collect
        for (c in chats) {
          val last = c.lastMessage ?: continue
          val read = c.read[me] ?: 0L
          // Read on this or another device: remove the notification.
          if (read >= last.ts) { Notifications.cancelChat(this@SyncService, c.id); continue }
          if (last.senderId == me || last.type == "system") continue
          val notified = prefs.getLong(c.id, 0L)
          if (last.ts <= notified) continue
          prefs.edit().putLong(c.id, last.ts).apply()
          if (notified == 0L && System.currentTimeMillis() - last.ts > 24 * 3600_000L) continue // old, first run
          if (me in c.mutedBy) continue
          if (Session.me.value?.blocked?.contains(last.senderId) == true) continue
          val foreground = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
          if (foreground && Repo.openChatId == c.id) continue
          val senderUser = Session.user(last.senderId) ?: runCatching { Repo.getUser(last.senderId) }.getOrNull()
          val sender = ContactBook.displayName(senderUser)
          val title = if (c.isGroup) c.name else sender
          Notifications.showMessage(this@SyncService, c.id, title, sender, previewOf(last.type, last.text), c.isGroup)
        }
      }
    }
  }

  override fun onDestroy() {
    scope.cancel()
    // The screens start their own connection again when the app is opened.
    if (!ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) Session.pause()
    super.onDestroy()
  }

  companion object {
    private const val NOTIFICATION_ID = 7_000_100

    /** Starts the always-on connection only if the user turned it on in Settings. */
    fun start(context: Context) {
      if (Repo.uid.isEmpty()) return
      if (!com.chatapp.messenger.data.Prefs.backgroundConnection(context)) { stop(context); return }
      runCatching { ContextCompat.startForegroundService(context, Intent(context, SyncService::class.java)) }
    }

    fun stop(context: Context) {
      context.stopService(Intent(context, SyncService::class.java))
    }
  }
}

/** Starts the background connection again after a restart or update, if it is turned on in Settings. */
class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    when (intent.action) {
      Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> SyncService.start(context)
    }
  }
}
