package com.chatapp.messenger.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Reads the phone's address book, normalises numbers to +E.164 and finds which contacts use the app.
 * Names saved in the phone take priority over the name a user typed in their profile, like WhatsApp.
 */
object ContactBook {
  data class PhoneContact(val name: String, val phone: String)

  private val _names = MutableStateFlow<Map<String, String>>(emptyMap())
  val names: StateFlow<Map<String, String>> = _names

  private val _onApp = MutableStateFlow<List<User>>(emptyList())
  val onApp: StateFlow<List<User>> = _onApp

  private val _notOnApp = MutableStateFlow<List<PhoneContact>>(emptyList())
  val notOnApp: StateFlow<List<PhoneContact>> = _notOnApp

  private val _loading = MutableStateFlow(false)
  val loading: StateFlow<Boolean> = _loading

  fun hasPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

  fun countryIso(context: Context): String {
    val tm = ContextCompat.getSystemService(context, TelephonyManager::class.java)
    val iso = tm?.simCountryIso?.takeIf { it.isNotBlank() } ?: tm?.networkCountryIso?.takeIf { it.isNotBlank() }
    return (iso ?: Locale.getDefault().country).uppercase(Locale.ROOT)
  }

  fun normalize(raw: String, iso: String): String? {
    val cleaned = raw.filter { it.isDigit() || it == '+' }
    if (cleaned.length < 6) return null
    if (cleaned.startsWith("+")) return cleaned
    if (cleaned.startsWith("00")) return "+" + cleaned.drop(2)
    return PhoneNumberUtils.formatNumberToE164(cleaned, iso)
  }

  /** Loads names only (cheap); used by the notification service. */
  suspend fun loadNames(context: Context) {
    if (!hasPermission(context) || _names.value.isNotEmpty()) return
    _names.value = readPhoneContacts(context).associate { it.phone to it.name }
  }

  private var lastRefresh = 0L

  /**
   * Like [refresh], but skips it when the list was read in the last 15 minutes. Used each time
   * the app opens, so coming back to the app doesn't re-read the whole address book and look up
   * every number on the server again.
   */
  suspend fun refreshIfStale(context: Context) {
    if (System.currentTimeMillis() - lastRefresh < 15 * 60_000) return
    refresh(context)
  }

  suspend fun refresh(context: Context) {
    if (!hasPermission(context) || _loading.value) return
    _loading.value = true
    try {
      lastRefresh = System.currentTimeMillis()
      val contacts = readPhoneContacts(context)
      _names.value = contacts.associate { it.phone to it.name }
      val users = Repo.findUsersByPhones(contacts.map { it.phone })
      val registered = users.map { it.phone }.toSet()
      _onApp.value = users.sortedBy { displayName(it).lowercase() }
      _notOnApp.value = contacts.filter { it.phone !in registered }.sortedBy { it.name.lowercase() }
    } finally {
      _loading.value = false
    }
  }

  private suspend fun readPhoneContacts(context: Context): List<PhoneContact> = withContext(Dispatchers.IO) {
    val iso = countryIso(context)
    val out = LinkedHashMap<String, PhoneContact>()
    val projection = arrayOf(
      ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
      ContactsContract.CommonDataKinds.Phone.NUMBER,
    )
    context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, projection, null, null, null)?.use { c ->
      while (c.moveToNext()) {
        val name = c.getString(0) ?: continue
        val phone = normalize(c.getString(1) ?: continue, iso) ?: continue
        out.putIfAbsent(phone, PhoneContact(name, phone))
      }
    }
    out.values.toList()
  }

  /** Name to show for a user: saved contact name, else their profile name, else the number. */
  fun displayName(user: User?): String {
    if (user == null) return "Unknown"
    if (user.uid == Repo.uid) return "You"
    return _names.value[user.phone] ?: user.name.ifBlank { user.phone }
  }

  fun isSaved(user: User?) = user != null && _names.value.containsKey(user.phone)
}
