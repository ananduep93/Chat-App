package com.chatapp.messenger.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Notification settings kept on this phone: which notifications to show, message preview,
 * tones and vibration, and "mute for 8 hours / 1 week" per chat.
 *
 * Android fixes a channel's sound and vibration once it is created, so a change here makes a
 * new channel (with the new settings) and deletes the old one.
 */
object NotifyPrefs {
  private const val FILE = "notify"
  private const val MUTE_PREFIX = "mute_"
  const val ALWAYS = Long.MAX_VALUE

  data class Settings(
    val messages: Boolean = true,
    val groups: Boolean = true,
    val preview: Boolean = true,
    val msgSound: Boolean = true,
    val msgTone: String = "", // empty = phone's default notification sound
    val msgVibrate: Boolean = true,
    val popup: Boolean = true, // show at the top of the screen (heads-up)
    val callTone: String = "", // empty = phone's default ringtone
    val callVibrate: Boolean = true,
  )

  private val _settings = MutableStateFlow(Settings())
  val settings: StateFlow<Settings> = _settings

  /** Chats muted on this phone only, with the time the mute ends. */
  private val _mutes = MutableStateFlow<Map<String, Long>>(emptyMap())
  val mutes: StateFlow<Map<String, Long>> = _mutes

  private lateinit var app: Context
  private fun sp() = app.getSharedPreferences(FILE, Context.MODE_PRIVATE)

  fun init(context: Context) {
    app = context.applicationContext
    val p = sp()
    _settings.value = Settings(
      messages = p.getBoolean("messages", true),
      groups = p.getBoolean("groups", true),
      preview = p.getBoolean("preview", true),
      msgSound = p.getBoolean("msgSound", true),
      msgTone = p.getString("msgTone", "").orEmpty(),
      msgVibrate = p.getBoolean("msgVibrate", true),
      popup = p.getBoolean("popup", true),
      callTone = p.getString("callTone", "").orEmpty(),
      callVibrate = p.getBoolean("callVibrate", true),
    )
    _mutes.value = p.all.filterKeys { it.startsWith(MUTE_PREFIX) }
      .mapNotNull { (k, v) -> (v as? Long)?.let { k.removePrefix(MUTE_PREFIX) to it } }.toMap()
  }

  fun update(change: (Settings) -> Settings) {
    val s = change(_settings.value)
    _settings.value = s
    sp().edit()
      .putBoolean("messages", s.messages).putBoolean("groups", s.groups).putBoolean("preview", s.preview)
      .putBoolean("msgSound", s.msgSound).putString("msgTone", s.msgTone).putBoolean("msgVibrate", s.msgVibrate)
      .putBoolean("popup", s.popup).putString("callTone", s.callTone).putBoolean("callVibrate", s.callVibrate)
      .apply()
    ensureChannels(app)
  }

  fun reset() = update { Settings() }

  // ---------- per-chat mute on this phone ----------

  /** Mutes [chatId] until [until] (milliseconds), or unmutes it when [until] is 0. */
  fun setMutedUntil(chatId: String, until: Long) {
    val m = _mutes.value.toMutableMap()
    if (until <= 0) { m.remove(chatId); sp().edit().remove(MUTE_PREFIX + chatId).apply() }
    else { m[chatId] = until; sp().edit().putLong(MUTE_PREFIX + chatId, until).apply() }
    _mutes.value = m
  }

  fun mutedUntil(chatId: String): Long = _mutes.value[chatId]?.takeIf { it > System.currentTimeMillis() } ?: 0L

  /** Should a new message in this chat show a notification on this phone? */
  fun shouldNotify(chatId: String, isGroup: Boolean): Boolean {
    if (!::app.isInitialized) return true
    val s = _settings.value
    if (!s.messages) return false
    if (isGroup && !s.groups) return false
    return mutedUntil(chatId) == 0L
  }

  // ---------- channels ----------

  private fun toneUri(tone: String, type: Int): Uri? =
    if (tone.isBlank()) RingtoneManager.getDefaultUri(type) else runCatching { Uri.parse(tone) }.getOrNull()

  private fun msgChannelId(s: Settings) =
    "msg_" + listOf(s.msgSound, s.msgTone, s.msgVibrate, s.popup).hashCode().toUInt().toString(16)

  private fun callChannelId(s: Settings) =
    "call_" + listOf(s.callTone, s.callVibrate).hashCode().toUInt().toString(16)

  fun messageChannel(context: Context): String { ensureChannels(context); return msgChannelId(_settings.value) }
  fun callChannel(context: Context): String { ensureChannels(context); return callChannelId(_settings.value) }

  /** Creates the channels for the current settings and removes the ones they replace. */
  fun ensureChannels(context: Context) {
    val nm = context.getSystemService(NotificationManager::class.java) ?: return
    val s = _settings.value
    val msgId = msgChannelId(s)
    val callId = callChannelId(s)
    if (nm.getNotificationChannel(msgId) == null) {
      nm.createNotificationChannel(
        NotificationChannel(msgId, "Messages", if (s.popup) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT).apply {
          description = "New messages"
          if (s.msgSound) {
            setSound(
              toneUri(s.msgTone, RingtoneManager.TYPE_NOTIFICATION),
              AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
          } else setSound(null, null)
          enableVibration(s.msgVibrate)
          if (s.msgVibrate) vibrationPattern = longArrayOf(0, 250, 150, 250)
        }
      )
    }
    if (nm.getNotificationChannel(callId) == null) {
      nm.createNotificationChannel(
        NotificationChannel(callId, "Calls", NotificationManager.IMPORTANCE_HIGH).apply {
          description = "Incoming voice and video calls"
          setSound(
            toneUri(s.callTone, RingtoneManager.TYPE_RINGTONE),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
          )
          enableVibration(s.callVibrate)
          if (s.callVibrate) vibrationPattern = longArrayOf(0, 800, 800, 800, 800)
        }
      )
    }
    // Remove older message/call channels, including the first version's "messages" and "calls".
    nm.notificationChannels.forEach { ch ->
      val id = ch.id
      val old = (id == "messages" || id == "calls" || id.startsWith("msg_") || id.startsWith("call_")) && id != msgId && id != callId
      if (old) runCatching { nm.deleteNotificationChannel(id) }
    }
  }

  /** The ringtone to play inside the app while a call rings. */
  fun callRingtoneUri(): Uri? = toneUri(_settings.value.callTone, RingtoneManager.TYPE_RINGTONE)
}
