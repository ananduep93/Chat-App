package com.chatapp.messenger.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.chatapp.messenger.MainActivity
import com.chatapp.messenger.R
import com.chatapp.messenger.call.CallActivity

object Notifications {
  const val CH_MESSAGES = "messages"
  const val CH_CALLS = "calls"
  const val CH_BACKGROUND = "background"
  const val KEY_REPLY = "reply_text"
  private const val CALL_ID = 7_000_001

  private data class Line(val sender: String, val text: String, val time: Long)
  private val history = mutableMapOf<String, MutableList<Line>>()

  fun createChannels(context: Context) {
    val nm = context.getSystemService(NotificationManager::class.java)
    nm.createNotificationChannel(
      NotificationChannel(CH_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "New messages"
        enableVibration(true)
      }
    )
    nm.createNotificationChannel(
      NotificationChannel(CH_CALLS, "Calls", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "Incoming voice and video calls"
        setSound(
          RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
          AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        )
        enableVibration(true)
        vibrationPattern = longArrayOf(0, 800, 800, 800, 800)
      }
    )
    nm.createNotificationChannel(
      NotificationChannel(CH_BACKGROUND, "Background connection", NotificationManager.IMPORTANCE_MIN).apply {
        description = "Keeps Chat App connected so messages and calls arrive. You can hide this notification."
        setShowBadge(false)
      }
    )
  }

  fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
    context, 0,
    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
  )

  private fun canPost(context: Context) =
    android.os.Build.VERSION.SDK_INT < 33 ||
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

  private fun idFor(chatId: String) = chatId.hashCode()

  fun openChatIntent(context: Context, chatId: String): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
      putExtra(MainActivity.EXTRA_CHAT_ID, chatId)
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    return PendingIntent.getActivity(context, idFor(chatId), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
  }

  fun showMessage(context: Context, chatId: String, chatTitle: String, sender: String, text: String, isGroup: Boolean) {
    if (!canPost(context)) return
    val lines = history.getOrPut(chatId) { mutableListOf() }
    lines += Line(sender, text, System.currentTimeMillis())
    while (lines.size > 8) lines.removeAt(0)

    val me = Person.Builder().setName("You").build()
    val style = NotificationCompat.MessagingStyle(me)
      .setConversationTitle(if (isGroup) chatTitle else null)
      .setGroupConversation(isGroup)
    lines.forEach { style.addMessage(it.text, it.time, Person.Builder().setName(it.sender).build()) }

    val replyIntent = Intent(context, ReplyReceiver::class.java).apply {
      action = ReplyReceiver.ACTION_REPLY
      putExtra(ReplyReceiver.EXTRA_CHAT_ID, chatId)
    }
    val replyPi = PendingIntent.getBroadcast(context, idFor(chatId), replyIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
    val replyAction = NotificationCompat.Action.Builder(R.drawable.ic_notification, "Reply", replyPi)
      .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel("Message").build())
      .setAllowGeneratedReplies(true)
      .build()
    val readIntent = Intent(context, ReplyReceiver::class.java).apply {
      action = ReplyReceiver.ACTION_MARK_READ
      putExtra(ReplyReceiver.EXTRA_CHAT_ID, chatId)
    }
    val readPi = PendingIntent.getBroadcast(context, idFor(chatId) + 1, readIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    val n = NotificationCompat.Builder(context, CH_MESSAGES)
      .setSmallIcon(R.drawable.ic_notification)
      .setColor(0xFF00A884.toInt())
      .setStyle(style)
      .setContentIntent(openChatIntent(context, chatId))
      .setAutoCancel(true)
      .setCategory(NotificationCompat.CATEGORY_MESSAGE)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .addAction(replyAction)
      .addAction(R.drawable.ic_notification, "Mark as read", readPi)
      .setGroup("messages")
      .build()
    try {
      NotificationManagerCompat.from(context).notify(idFor(chatId), n)
    } catch (_: SecurityException) {
    }
  }

  fun cancelChat(context: Context, chatId: String) {
    history.remove(chatId)
    NotificationManagerCompat.from(context).cancel(idFor(chatId))
  }

  fun showIncomingCall(context: Context, callId: String, callerUid: String, callerName: String, video: Boolean) {
    if (!canPost(context)) return
    val full = PendingIntent.getActivity(
      context, 1, CallActivity.incomingIntent(context, callId, callerUid, video),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val answer = PendingIntent.getActivity(
      context, 2, CallActivity.incomingIntent(context, callId, callerUid, video, autoAnswer = true),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val decline = PendingIntent.getBroadcast(
      context, 3,
      Intent(context, ReplyReceiver::class.java).apply {
        action = ReplyReceiver.ACTION_DECLINE_CALL
        putExtra(ReplyReceiver.EXTRA_CALL_ID, callId)
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val caller = Person.Builder().setName(callerName).setImportant(true).build()
    val n = NotificationCompat.Builder(context, CH_CALLS)
      .setSmallIcon(R.drawable.ic_notification)
      .setContentTitle(callerName)
      .setContentText(if (video) "Incoming video call" else "Incoming voice call")
      .setStyle(NotificationCompat.CallStyle.forIncomingCall(caller, decline, answer))
      .setFullScreenIntent(full, true)
      .setContentIntent(full)
      .setCategory(NotificationCompat.CATEGORY_CALL)
      .setPriority(NotificationCompat.PRIORITY_MAX)
      .setOngoing(true)
      .setTimeoutAfter(45_000)
      .build()
    try {
      NotificationManagerCompat.from(context).notify(CALL_ID, n)
    } catch (_: SecurityException) {
    }
  }

  fun cancelCall(context: Context) = NotificationManagerCompat.from(context).cancel(CALL_ID)
}
