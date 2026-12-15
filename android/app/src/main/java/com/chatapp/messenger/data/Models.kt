package com.chatapp.messenger.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot

/* Plain data classes plus hand-written mappers from Firestore documents (no reflection). */

data class User(
  val uid: String = "",
  val phone: String = "",
  val name: String = "",
  val about: String = "",
  val photoUrl: String = "",
  val online: Boolean = false,
  val lastSeen: Long = 0,
  val showLastSeen: Boolean = true,
  val readReceipts: Boolean = true,
  val blocked: List<String> = emptyList(),
) {
  /** Online flag is trusted only while the heartbeat is fresh (the app may have been killed). */
  fun isOnlineNow(): Boolean = online && System.currentTimeMillis() - lastSeen < 90_000
}

data class LastMessage(
  val text: String = "",
  val type: String = "text",
  val senderId: String = "",
  val ts: Long = 0,
  val messageId: String = "",
)

data class Chat(
  val id: String = "",
  val type: String = "direct", // direct | group
  val members: List<String> = emptyList(),
  val name: String = "",
  val description: String = "",
  val photoUrl: String = "",
  val admins: List<String> = emptyList(),
  val createdBy: String = "",
  val lastMessage: LastMessage? = null,
  val updatedAt: Long = 0,
  val unread: Map<String, Long> = emptyMap(),
  val delivered: Map<String, Long> = emptyMap(),
  val read: Map<String, Long> = emptyMap(),
  val typing: Map<String, Long> = emptyMap(),
  val mutedBy: List<String> = emptyList(),
  val pinnedBy: List<String> = emptyList(),
  val archivedBy: List<String> = emptyList(),
  val clearedAt: Map<String, Long> = emptyMap(),
  /** New messages vanish this many ms after sending (0 = off). */
  val disappearAfter: Long = 0,
) {
  val isGroup get() = type == "group"
  fun other(me: String) = members.firstOrNull { it != me } ?: me
}

data class ReplyRef(
  val id: String = "",
  val senderId: String = "",
  val text: String = "",
  val type: String = "text",
)

data class Message(
  val id: String = "",
  val chatId: String = "",
  val senderId: String = "",
  val type: String = "text", // text | image | video | voice | document | location | poll | sticker | system
  val text: String = "",
  val mediaUrl: String = "",
  val fileName: String = "",
  val fileSize: Long = 0,
  val mimeType: String = "",
  val durationMs: Long = 0,
  val lat: Double = 0.0,
  val lng: Double = 0.0,
  val replyTo: ReplyRef? = null,
  val createdAt: Long = 0,
  val deletedForEveryone: Boolean = false,
  val deletedFor: List<String> = emptyList(),
  val starredBy: List<String> = emptyList(),
  val reactions: Map<String, String> = emptyMap(),
  val forwarded: Boolean = false,
  val edited: Boolean = false,
  val pending: Boolean = false,
  val thumbUrl: String = "",
  val viewOnce: Boolean = false,
  val openedBy: List<String> = emptyList(),
  val expiresAt: Long = 0,
  val mentions: List<String> = emptyList(),
  val pollOptions: List<String> = emptyList(),
  /** uid -> chosen option index */
  val votes: Map<String, Int> = emptyMap(),
)

data class Status(
  val id: String = "",
  val userId: String = "",
  val type: String = "text", // text | image
  val text: String = "",
  val bgColor: Long = 0xFF1976F3,
  val mediaUrl: String = "",
  val createdAt: Long = 0,
  val expiresAt: Long = 0,
  val viewers: List<String> = emptyList(),
)

data class CallLog(
  val id: String = "",
  val callerId: String = "",
  val calleeId: String = "",
  val video: Boolean = false,
  val status: String = "ringing", // ringing | accepted | ended | declined | missed | cancelled | busy
  val createdAt: Long = 0,
  val answeredAt: Long = 0,
  val endedAt: Long = 0,
  val hiddenFor: List<String> = emptyList(),
)

// ---------- mappers ----------

private fun Any?.millis(): Long = when (this) {
  is Timestamp -> toDate().time
  is Number -> toLong()
  else -> 0L
}

@Suppress("UNCHECKED_CAST")
private fun Any?.strList(): List<String> = (this as? List<*>)?.filterIsInstance<String>() ?: emptyList()

@Suppress("UNCHECKED_CAST")
private fun Any?.millisMap(): Map<String, Long> =
  (this as? Map<String, Any?>)?.mapValues { it.value.millis() } ?: emptyMap()

private fun DocumentSnapshot.ts(field: String): Long =
  getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: (get(field).millis())

fun DocumentSnapshot.toUser() = User(
  uid = id,
  phone = getString("phone").orEmpty(),
  name = getString("name").orEmpty(),
  about = getString("about").orEmpty(),
  photoUrl = getString("photoUrl").orEmpty(),
  online = getBoolean("online") ?: false,
  lastSeen = ts("lastSeen"),
  showLastSeen = getBoolean("showLastSeen") ?: true,
  readReceipts = getBoolean("readReceipts") ?: true,
  blocked = get("blocked").strList(),
)

@Suppress("UNCHECKED_CAST")
fun DocumentSnapshot.toChat(): Chat {
  val lm = get("lastMessage") as? Map<String, Any?>
  val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
  return Chat(
    id = id,
    type = getString("type") ?: "direct",
    members = get("members").strList(),
    name = getString("name").orEmpty(),
    description = getString("description").orEmpty(),
    photoUrl = getString("photoUrl").orEmpty(),
    admins = get("admins").strList(),
    createdBy = getString("createdBy").orEmpty(),
    lastMessage = lm?.let {
      LastMessage(
        text = it["text"] as? String ?: "",
        type = it["type"] as? String ?: "text",
        senderId = it["senderId"] as? String ?: "",
        ts = (get("lastMessage.ts", est)).millis(),
        messageId = it["messageId"] as? String ?: "",
      )
    },
    updatedAt = ts("updatedAt"),
    unread = get("unread").millisMap(),
    delivered = (get("delivered", est)).millisMap(),
    read = (get("read", est)).millisMap(),
    typing = get("typing").millisMap(),
    mutedBy = get("mutedBy").strList(),
    pinnedBy = get("pinnedBy").strList(),
    archivedBy = get("archivedBy").strList(),
    clearedAt = (get("clearedAt", est)).millisMap(),
    disappearAfter = getLong("disappearAfter") ?: 0,
  )
}

@Suppress("UNCHECKED_CAST")
fun DocumentSnapshot.toMessage(chatId: String): Message {
  val r = get("replyTo") as? Map<String, Any?>
  return Message(
    id = id,
    chatId = chatId,
    senderId = getString("senderId").orEmpty(),
    type = getString("type") ?: "text",
    text = getString("text").orEmpty(),
    mediaUrl = getString("mediaUrl").orEmpty(),
    fileName = getString("fileName").orEmpty(),
    fileSize = getLong("fileSize") ?: 0,
    mimeType = getString("mimeType").orEmpty(),
    durationMs = getLong("durationMs") ?: 0,
    lat = getDouble("lat") ?: 0.0,
    lng = getDouble("lng") ?: 0.0,
    replyTo = r?.let {
      ReplyRef(
        id = it["id"] as? String ?: "",
        senderId = it["senderId"] as? String ?: "",
        text = it["text"] as? String ?: "",
        type = it["type"] as? String ?: "text",
      )
    },
    createdAt = ts("createdAt").takeIf { it > 0 } ?: (getLong("clientTs") ?: 0),
    deletedForEveryone = getBoolean("deletedForEveryone") ?: false,
    deletedFor = get("deletedFor").strList(),
    starredBy = get("starredBy").strList(),
    reactions = (get("reactions") as? Map<String, Any?>)?.mapValues { it.value as? String ?: "" }?.filterValues { it.isNotEmpty() } ?: emptyMap(),
    forwarded = getBoolean("forwarded") ?: false,
    edited = getBoolean("edited") ?: false,
    pending = metadata.hasPendingWrites(),
    thumbUrl = getString("thumbUrl").orEmpty(),
    viewOnce = getBoolean("viewOnce") ?: false,
    openedBy = get("openedBy").strList(),
    expiresAt = getLong("expiresAt") ?: 0,
    mentions = get("mentions").strList(),
    pollOptions = get("pollOptions").strList(),
    votes = (get("votes") as? Map<String, Any?>)?.mapNotNull { (k, v) -> (v as? Number)?.toInt()?.let { k to it } }?.toMap() ?: emptyMap(),
  )
}

fun DocumentSnapshot.toStatus() = Status(
  id = id,
  userId = getString("userId").orEmpty(),
  type = getString("type") ?: "text",
  text = getString("text").orEmpty(),
  bgColor = getLong("bgColor") ?: 0xFF1976F3,
  mediaUrl = getString("mediaUrl").orEmpty(),
  createdAt = ts("createdAt"),
  expiresAt = ts("expiresAt"),
  viewers = get("viewers").strList(),
)

fun DocumentSnapshot.toCallLog() = CallLog(
  id = id,
  callerId = getString("callerId").orEmpty(),
  calleeId = getString("calleeId").orEmpty(),
  video = getBoolean("video") ?: false,
  status = getString("status") ?: "ringing",
  createdAt = ts("createdAt"),
  answeredAt = ts("answeredAt"),
  endedAt = ts("endedAt"),
  hiddenFor = get("hiddenFor").strList(),
)

/** One-line preview used in chat lists and notifications. */
fun previewOf(type: String, text: String): String = when (type) {
  "image" -> "📷 " + text.ifBlank { "Photo" }
  "video" -> "🎬 " + text.ifBlank { "Video" }
  "poll" -> "📊 " + text.ifBlank { "Poll" }
  "sticker" -> "🏷️ Sticker"
  "viewonce" -> "1️⃣ Photo"
  "voice" -> "🎤 Voice message"
  "document" -> "📄 " + text.ifBlank { "Document" }
  "location" -> "📍 Location"
  "deleted" -> "🚫 This message was deleted"
  else -> text
}
