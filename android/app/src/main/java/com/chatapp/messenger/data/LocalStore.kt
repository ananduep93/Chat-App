package com.chatapp.messenger.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Per-device features: drafts, chat text size and Enter-to-send.
 * Everything lives in SharedPreferences and is exposed as StateFlows for Compose.
 */
object LocalStore {
  private const val FILE = "local_store"
  private var sp: SharedPreferences? = null

  private val _drafts = MutableStateFlow<Map<String, String>>(emptyMap())
  val drafts: StateFlow<Map<String, String>> = _drafts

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

  // ---------- display ----------

  fun setFontScale(scale: Float) { _fontScale.value = scale; sp?.edit()?.putFloat("fontScale", scale)?.apply() }
  fun setEnterToSend(on: Boolean) { _enterToSend.value = on; sp?.edit()?.putBoolean("enterToSend", on)?.apply() }

  fun clearAll() {
    _drafts.value = emptyMap()
    sp?.edit()?.remove("drafts")?.apply()
  }
}
