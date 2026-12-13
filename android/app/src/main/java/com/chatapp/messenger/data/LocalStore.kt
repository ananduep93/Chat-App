package com.chatapp.messenger.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** A message the user starred. Kept on this phone only, so it needs no server changes. */
data class StarredMessage(
  val chatId: String,
  val messageId: String,
  val senderId: String,
  val type: String,
  val text: String,
  val createdAt: Long,
  val starredAt: Long,
)

/**
 * Per-device features: drafts, starred messages, app lock, screen security and chat text size.
 * Everything lives in SharedPreferences and is exposed as StateFlows for Compose.
 */
object LocalStore {
  private const val FILE = "local_store"
  private var sp: SharedPreferences? = null

  private val _drafts = MutableStateFlow<Map<String, String>>(emptyMap())
  val drafts: StateFlow<Map<String, String>> = _drafts

  private val _starred = MutableStateFlow<List<StarredMessage>>(emptyList())
  val starred: StateFlow<List<StarredMessage>> = _starred

  private val _appLock = MutableStateFlow(false)
  val appLock: StateFlow<Boolean> = _appLock

  /** Seconds in the background before the app locks again: 0, 60 or 1800. */
  private val _lockAfter = MutableStateFlow(0)
  val lockAfter: StateFlow<Int> = _lockAfter

  private val _screenSecurity = MutableStateFlow(false)
  val screenSecurity: StateFlow<Boolean> = _screenSecurity

  /** Message text scale: 0.88 small, 1.0 default, 1.15 large. */
  private val _fontScale = MutableStateFlow(1f)
  val fontScale: StateFlow<Float> = _fontScale

  /** Press Enter to send instead of a new line. */
  private val _enterToSend = MutableStateFlow(false)
  val enterToSend: StateFlow<Boolean> = _enterToSend

  fun init(context: Context) {
    val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    sp = p
    _drafts.value = runCatching {
      val o = JSONObject(p.getString("drafts", "{}") ?: "{}")
      o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap())
    _starred.value = runCatching {
      val a = JSONArray(p.getString("starred", "[]") ?: "[]")
      (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        StarredMessage(
          chatId = o.optString("c"), messageId = o.optString("m"), senderId = o.optString("s"),
          type = o.optString("t", "text"), text = o.optString("x"),
          createdAt = o.optLong("ts"), starredAt = o.optLong("at"),
        )
      }
    }.getOrDefault(emptyList())
    _appLock.value = p.getBoolean("appLock", false)
    _lockAfter.value = p.getInt("lockAfter", 0)
    _screenSecurity.value = p.getBoolean("screenSecurity", false)
    _fontScale.value = p.getFloat("fontScale", 1f)
    _enterToSend.value = p.getBoolean("enterToSend", false)
  }

  // ---------- drafts ----------

  fun draft(chatId: String): String = _drafts.value[chatId].orEmpty()

  fun setDraft(chatId: String, text: String) {
    val cur = _drafts.value
    val next = if (text.isBlank()) cur - chatId else cur + (chatId to text)
    if (next == cur) return
    _drafts.value = next
    sp?.edit()?.putString("drafts", JSONObject(next).toString())?.apply()
  }

  // ---------- starred ----------

  fun isStarred(messageId: String) = _starred.value.any { it.messageId == messageId }

  fun setStarred(m: Message, on: Boolean) {
    val cur = _starred.value.filter { it.messageId != m.id }
    _starred.value = if (on) {
      cur + StarredMessage(m.chatId, m.id, m.senderId, m.type, m.text, m.createdAt, System.currentTimeMillis())
    } else cur
    saveStarred()
  }

  fun unstar(messageId: String) {
    _starred.value = _starred.value.filter { it.messageId != messageId }
    saveStarred()
  }

  private fun saveStarred() {
    val a = JSONArray()
    _starred.value.forEach {
      a.put(
        JSONObject().put("c", it.chatId).put("m", it.messageId).put("s", it.senderId).put("t", it.type)
          .put("x", it.text).put("ts", it.createdAt).put("at", it.starredAt)
      )
    }
    sp?.edit()?.putString("starred", a.toString())?.apply()
  }

  // ---------- security & display ----------

  fun setAppLock(on: Boolean) { _appLock.value = on; sp?.edit()?.putBoolean("appLock", on)?.apply() }
  fun setLockAfter(seconds: Int) { _lockAfter.value = seconds; sp?.edit()?.putInt("lockAfter", seconds)?.apply() }
  fun setScreenSecurity(on: Boolean) { _screenSecurity.value = on; sp?.edit()?.putBoolean("screenSecurity", on)?.apply() }
  fun setFontScale(scale: Float) { _fontScale.value = scale; sp?.edit()?.putFloat("fontScale", scale)?.apply() }
  fun setEnterToSend(on: Boolean) { _enterToSend.value = on; sp?.edit()?.putBoolean("enterToSend", on)?.apply() }

  fun clearAll() {
    _drafts.value = emptyMap(); _starred.value = emptyList()
    sp?.edit()?.remove("drafts")?.remove("starred")?.apply()
  }
}
