package com.chatapp.messenger.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** A broadcast list: one message goes to each person as a normal one-to-one chat. Kept on this phone. */
data class BroadcastList(val id: String, val name: String, val members: List<String>)

object Broadcasts {
  private const val FILE = "broadcasts"
  private lateinit var app: Context
  private val _lists = MutableStateFlow<List<BroadcastList>>(emptyList())
  val lists: StateFlow<List<BroadcastList>> = _lists

  fun init(context: Context) {
    app = context.applicationContext
    val raw = app.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("lists", "[]") ?: "[]"
    _lists.value = runCatching {
      val arr = JSONArray(raw)
      (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val m = o.getJSONArray("members")
        BroadcastList(o.getString("id"), o.getString("name"), (0 until m.length()).map { m.getString(it) })
      }
    }.getOrDefault(emptyList())
  }

  fun get(id: String) = _lists.value.firstOrNull { it.id == id }

  fun create(name: String, members: List<String>): String {
    val id = UUID.randomUUID().toString()
    save(_lists.value + BroadcastList(id, name.ifBlank { "Broadcast list" }, members.distinct().take(256)))
    return id
  }

  fun delete(id: String) = save(_lists.value.filter { it.id != id })

  private fun save(list: List<BroadcastList>) {
    _lists.value = list
    val arr = JSONArray()
    list.forEach { b ->
      arr.put(JSONObject().put("id", b.id).put("name", b.name).put("members", JSONArray(b.members)))
    }
    app.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("lists", arr.toString()).apply()
  }

  /** Sends the text to every member as a private message. Returns how many were sent. */
  suspend fun send(list: BroadcastList, text: String): Int {
    var sent = 0
    for (uid in list.members) {
      runCatching {
        val chatId = Repo.openDirectChat(uid)
        val chat = Session.chats.value.firstOrNull { it.id == chatId }
          ?: Chat(id = chatId, type = "direct", members = listOf(Repo.uid, uid).sorted())
        Repo.sendText(chat, text, null)
        sent++
      }
    }
    return sent
  }
}
