package com.chatapp.messenger.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

/**
 * Everything that talks to Firebase. Every message, chat, status and call is stored in Firestore;
 * photos, voice notes and documents are stored in Firestore too (see Blobs), so the free plan is enough. Firestore keeps an offline cache, so
 * messages sent without a connection are queued and delivered later.
 */
object Repo {
  private const val TAG = "Repo"

  fun isConfigured(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()

  val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
  val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
  val uid: String get() = auth.currentUser?.uid.orEmpty()

  /** The chat currently on screen; notifications for it are skipped. */
  @Volatile var openChatId: String? = null

  private fun users() = db.collection("users")
  private fun chats() = db.collection("chats")
  fun chatRef(id: String) = chats().document(id)
  private fun messages(chatId: String) = chatRef(chatId).collection("messages")
  fun calls() = db.collection("calls")
  private fun statuses() = db.collection("statuses")

  // ---------- listeners as flows ----------

  // Listeners only fire when the data changes. Metadata-only events (from cache -> from server)
  // doubled the number of updates and made every screen redraw twice. Only the message list asks
  // for them, so the clock icon turns into a tick as soon as the server has the message.
  private fun <T> Query.asFlow(includeMetadata: Boolean = false, map: (QuerySnapshot) -> T): Flow<T> = callbackFlow {
    val reg = addSnapshotListener(if (includeMetadata) MetadataChanges.INCLUDE else MetadataChanges.EXCLUDE) { snap, err ->
      if (err != null) Log.w(TAG, "query failed", err)
      if (snap != null) trySend(map(snap))
    }
    awaitClose { reg.remove() }
  }

  private fun <T> DocumentReference.asFlow(map: (DocumentSnapshot) -> T?): Flow<T?> = callbackFlow {
    val reg = addSnapshotListener(MetadataChanges.EXCLUDE) { snap, err ->
      if (err != null) Log.w(TAG, "doc failed", err)
      if (snap != null) trySend(if (snap.exists()) map(snap) else null)
    }
    awaitClose { reg.remove() }
  }

  // ---------- users ----------

  fun userFlow(uid: String): Flow<User?> = users().document(uid).asFlow { it.toUser() }

  fun usersFlow(uids: Collection<String>): Flow<Map<String, User>> {
    val ids = uids.filter { it.isNotBlank() }.distinct().sorted()
    if (ids.isEmpty()) return flowOf(emptyMap())
    val flows = ids.chunked(30).map { chunk ->
      users().whereIn(FieldPath.documentId(), chunk).asFlow { s -> s.documents.associate { it.id to it.toUser() } }
    }
    return combine(flows) { parts -> parts.fold(emptyMap<String, User>()) { acc, m -> acc + m } }
  }

  suspend fun getUser(uid: String): User? =
    runCatching { users().document(uid).get().await().takeIf { it.exists() }?.toUser() }.getOrNull()

  suspend fun findUsersByPhones(phones: Collection<String>): List<User> {
    val out = mutableListOf<User>()
    for (chunk in phones.distinct().chunked(30)) {
      val snap = runCatching { users().whereIn("phone", chunk).get().await() }.getOrNull() ?: continue
      out += snap.documents.map { it.toUser() }
    }
    return out.filter { it.uid != uid }
  }

  suspend fun saveProfile(name: String, about: String?, photo: Uri?, context: Context) {
    val me = auth.currentUser ?: return
    val data = mutableMapOf<String, Any>(
      "name" to name.trim().take(40),
      "online" to true,
      "lastSeen" to FieldValue.serverTimestamp(),
    )
    // Only SMS sign-ins have a verified number. Google accounts have none, and their
    // typed-in number is already stored, so leave the phone field alone for them.
    val verifiedPhone = me.phoneNumber
    if (!verifiedPhone.isNullOrBlank()) data["phone"] = verifiedPhone
    if (about != null) data["about"] = about.trim().take(140)
    if (photo != null) {
      val bytes = Media.compressImage(context, photo, 640)
      data["photoUrl"] = uploadBytes("profiles/${me.uid}/${UUID.randomUUID()}.jpg", bytes, "image/jpeg")
    }
    val ref = users().document(me.uid)
    val existing = runCatching { ref.get().await() }.getOrNull()
    if (existing == null || !existing.exists()) {
      data["createdAt"] = FieldValue.serverTimestamp()
      if (about == null) data["about"] = "Hey there! I am using Chat App."
    }
    ref.set(data, SetOptions.merge()).await()
  }

  suspend fun hasProfile(): Boolean {
    // The copy saved on the phone answers at once, so opening the app doesn't wait for the
    // network. Only a first sign-in (nothing saved yet) asks the server.
    val cached = runCatching { users().document(uid).get(com.google.firebase.firestore.Source.CACHE).await() }.getOrNull()
    if (!cached?.getString("name").isNullOrBlank()) return true
    return try {
      users().document(uid).get().await().getString("name").isNullOrBlank().not()
    } catch (e: com.google.firebase.firestore.FirebaseFirestoreException) {
      // Offline: assume the profile exists so the user can still read cached chats.
      e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE
    }
  }

  fun updateMe(fields: Map<String, Any>) {
    if (uid.isEmpty()) return
    users().document(uid).set(fields, SetOptions.merge())
  }

  fun setOnline(online: Boolean) {
    if (uid.isEmpty()) return
    users().document(uid).set(
      mapOf("online" to online, "lastSeen" to FieldValue.serverTimestamp()), SetOptions.merge()
    )
  }

  fun refreshPushToken() {
    if (uid.isEmpty()) return
    FirebaseMessaging.getInstance().token.addOnSuccessListener { saveToken(it) }
  }

  fun saveToken(token: String) {
    if (uid.isEmpty()) return
    users().document(uid).set(mapOf("fcmTokens" to FieldValue.arrayUnion(token)), SetOptions.merge())
  }

  suspend fun signOut() {
    runCatching {
      val token = FirebaseMessaging.getInstance().token.await()
      users().document(uid).update(mapOf("fcmTokens" to FieldValue.arrayRemove(token), "online" to false)).await()
    }
    auth.signOut()
    LocalStore.clearAll()
  }

  fun setBlocked(otherUid: String, blocked: Boolean) =
    updateMe(mapOf("blocked" to if (blocked) FieldValue.arrayUnion(otherUid) else FieldValue.arrayRemove(otherUid)))

  // ---------- chats ----------

  fun chatsFlow(): Flow<List<Chat>> =
    chats().whereArrayContains("members", uid).asFlow { s -> s.documents.map { it.toChat() } }

  fun chatFlow(chatId: String): Flow<Chat?> = chatRef(chatId).asFlow { it.toChat() }

  fun directChatId(a: String, b: String) = listOf(a, b).sorted().joinToString("_")

  suspend fun openDirectChat(otherUid: String): String {
    val id = directChatId(uid, otherUid)
    val ref = chatRef(id)
    val snap = runCatching { ref.get().await() }.getOrNull()
    if (snap == null || !snap.exists()) {
      ref.set(
        mapOf(
          "type" to "direct",
          "members" to listOf(uid, otherUid).sorted(),
          "createdBy" to uid,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ),
        SetOptions.merge(),
      )
    }
    return id
  }

  suspend fun createGroup(context: Context, name: String, memberUids: List<String>, photo: Uri?): String {
    val ref = chats().document()
    val photoUrl = photo?.let { uploadBytes("groups/${ref.id}/${UUID.randomUUID()}.jpg", Media.compressImage(context, it, 640), "image/jpeg") }
    val members = (memberUids + uid).distinct()
    ref.set(
      mapOf(
        "type" to "group",
        "name" to name.trim().take(60),
        "description" to "",
        "photoUrl" to (photoUrl ?: ""),
        "members" to members,
        "admins" to listOf(uid),
        "createdBy" to uid,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
    ).await()
    sendSystem(ref.id, "created group \"${name.trim()}\"")
    return ref.id
  }

  fun updateGroup(chatId: String, fields: Map<String, Any>) { chatRef(chatId).update(fields) }

  suspend fun setGroupPhoto(context: Context, chatId: String, photo: Uri) {
    val url = uploadBytes("groups/$chatId/${UUID.randomUUID()}.jpg", Media.compressImage(context, photo, 640), "image/jpeg")
    chatRef(chatId).update("photoUrl", url)
  }

  fun addMembers(chat: Chat, uids: List<String>, names: String) {
    chatRef(chat.id).update("members", FieldValue.arrayUnion(*uids.toTypedArray()))
    sendSystem(chat.id, "added $names")
  }

  fun removeMember(chat: Chat, memberUid: String, name: String) {
    chatRef(chat.id).update(
      mapOf("members" to FieldValue.arrayRemove(memberUid), "admins" to FieldValue.arrayRemove(memberUid))
    )
    sendSystem(chat.id, "removed $name")
  }

  fun setAdmin(chat: Chat, memberUid: String, admin: Boolean) {
    chatRef(chat.id).update("admins", if (admin) FieldValue.arrayUnion(memberUid) else FieldValue.arrayRemove(memberUid))
  }

  fun leaveGroup(chat: Chat) {
    sendSystem(chat.id, "left")
    val fields = mutableMapOf<String, Any>(
      "members" to FieldValue.arrayRemove(uid),
      "admins" to FieldValue.arrayRemove(uid),
    )
    // Keep the group manageable: if the last admin leaves, the next member becomes admin.
    if (chat.admins == listOf(uid)) chat.members.firstOrNull { it != uid }?.let { fields["admins"] = listOf(it) }
    chatRef(chat.id).update(fields)
  }

  private fun toggleIn(chatId: String, field: String, on: Boolean) =
    chatRef(chatId).update(field, if (on) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid))

  fun setMuted(chatId: String, on: Boolean) = toggleIn(chatId, "mutedBy", on)
  fun setPinned(chatId: String, on: Boolean) = toggleIn(chatId, "pinnedBy", on)
  fun setArchived(chatId: String, on: Boolean) = toggleIn(chatId, "archivedBy", on)

  fun clearChat(chatId: String) {
    chatRef(chatId).update(mapOf("clearedAt.$uid" to FieldValue.serverTimestamp(), "unread.$uid" to 0))
  }

  fun markRead(chatId: String, sendReceipts: Boolean) {
    if (uid.isEmpty()) return
    val f = mutableMapOf<String, Any>("unread.$uid" to 0, "delivered.$uid" to FieldValue.serverTimestamp())
    if (sendReceipts) f["read.$uid"] = FieldValue.serverTimestamp()
    chatRef(chatId).update(f).addOnFailureListener { Log.w(TAG, "markRead", it) }
  }

  fun markDelivered(chatId: String) {
    if (uid.isEmpty()) return
    chatRef(chatId).update("delivered.$uid", FieldValue.serverTimestamp())
  }

  fun setTyping(chatId: String, typing: Boolean) {
    if (uid.isEmpty()) return
    chatRef(chatId).update("typing.$uid", if (typing) System.currentTimeMillis() else 0L)
  }

  // ---------- messages ----------

  /** Every message of a chat (up to 5000), oldest first. Used by "Export chat". */
  suspend fun fetchAllMessages(chatId: String): List<Message> =
    messages(chatId).orderBy("createdAt").limitToLast(5000).get().await().documents.map { it.toMessage(chatId) }

  fun messagesFlow(chatId: String, limit: Long): Flow<List<Message>> =
    messages(chatId).orderBy("createdAt").limitToLast(limit).asFlow(includeMetadata = true) { s -> s.documents.map { it.toMessage(chatId) } }

  /**
   * Saves a message and updates the chat's last message and unread counters in one batch.
   * Not awaited: with no connection Firestore queues the write and sends it later.
   */
  fun sendMessage(chat: Chat, fields: Map<String, Any?>, previewText: String, file: Blobs.Staged? = null, thumb: Blobs.Staged? = null) {
    val ref = messages(chat.id).document()
    val type = fields["type"] as? String ?: "text"
    val data = HashMap<String, Any?>(fields).apply {
      put("senderId", uid)
      put("createdAt", FieldValue.serverTimestamp())
      put("clientTs", System.currentTimeMillis())
      if (chat.disappearAfter > 0) put("expiresAt", System.currentTimeMillis() + chat.disappearAfter)
    }
    val chatUpdate = hashMapOf<String, Any>(
      "lastMessage" to mapOf(
        "text" to previewText.take(200), "type" to type, "senderId" to uid,
        "ts" to FieldValue.serverTimestamp(), "messageId" to ref.id,
      ),
      "updatedAt" to FieldValue.serverTimestamp(),
      "typing.$uid" to 0L,
      // Un-archive the chat for everyone when a new message arrives.
      "archivedBy" to FieldValue.arrayRemove(*chat.members.filter { it != uid }.toTypedArray().ifEmpty { arrayOf("-") }),
    )
    chat.members.filter { it != uid }.forEach { chatUpdate["unread.$it"] = FieldValue.increment(1) }
    val batch = db.batch()
    // A photo, voice note or document goes in the same write, so the message shows straight away.
    file?.addTo(batch)
    thumb?.addTo(batch)
    batch.set(ref, data).update(chatRef(chat.id), chatUpdate).commit()
      // Once the server has the message, ask the push server to notify the other members.
      .addOnSuccessListener { com.chatapp.messenger.push.PushSender.message(chat.id, ref.id) }
      .addOnFailureListener {
        Log.e(TAG, "send failed", it)
        if (file != null) Blobs.toast("Couldn't send the file. Please try again.")
      }
  }

  fun sendText(chat: Chat, text: String, reply: Message?, forwarded: Boolean = false, mentions: List<String> = emptyList()) {
    sendMessage(
      chat,
      mapOf("type" to "text", "text" to text, "replyTo" to reply?.toReplyMap(), "forwarded" to forwarded, "mentions" to mentions),
      text,
    )
  }

  /**
   * Sends a video from the camera or the gallery. A clip that is already small enough is sent as
   * it is; a bigger one is first made smaller on the phone (see [VideoCompress]).
   */
  suspend fun sendVideo(context: Context, chat: Chat, uri: Uri, caption: String, reply: Message?) {
    val info = Media.fileInfo(context, uri)
    val probe = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { VideoCompress.probe(context, uri) }
    val asIs = info.size in 1..Blobs.MAX_BYTES.toLong()
    val bytes = if (asIs) {
      kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Couldn't read the video")
      }
    } else VideoCompress.shrink(context, uri, probe)
    val mime = if (asIs) info.mime.takeIf { it.startsWith("video/") } ?: "video/mp4" else "video/mp4"
    val name = if (asIs && info.name != "file") info.name else "VID_${System.currentTimeMillis()}.mp4"
    val thumbBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
      val r = android.media.MediaMetadataRetriever()
      try {
        r.setDataSource(context, uri)
        r.getFrameAtTime(0)?.let { bmp ->
          val scale = 480f / maxOf(bmp.width, bmp.height).coerceAtLeast(1)
          val small = if (scale < 1f) android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
          java.io.ByteArrayOutputStream().also { small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, it) }.toByteArray()
        }
      } catch (_: Exception) {
        null
      } finally { runCatching { r.release() } }
    }
    val file = Blobs.stage(bytes, mime, name)
    val thumb = thumbBytes?.let { Blobs.stage(it, "image/jpeg", "${UUID.randomUUID()}.jpg") }
    sendMessage(
      chat,
      mapOf(
        "type" to "video", "text" to caption, "mediaUrl" to file.ref, "thumbUrl" to (thumb?.ref ?: ""),
        "fileName" to name, "fileSize" to bytes.size.toLong(), "mimeType" to mime,
        "durationMs" to probe.durationMs, "replyTo" to reply?.toReplyMap(),
      ),
      previewOf("video", caption), file, thumb,
    )
  }

  fun sendPoll(chat: Chat, question: String, options: List<String>) {
    sendMessage(
      chat,
      mapOf("type" to "poll", "text" to question.take(300), "pollOptions" to options.map { it.take(100) }.take(10), "votes" to emptyMap<String, Long>()),
      previewOf("poll", question),
    )
  }

  /**
   * Vote for an option; voting for another option moves the vote, and voting for the same option
   * again takes it back. If the database refuses the write (for example older security rules that
   * don't know about polls yet), the vote is saved through the server instead, which checks it.
   */
  fun vote(chatId: String, m: Message, option: Int) {
    val takeBack = m.votes[uid] == option
    messages(chatId).document(m.id)
      .update(FieldPath.of("votes", uid), if (takeBack) FieldValue.delete() else option)
      .addOnFailureListener { e ->
        Log.w(TAG, "vote refused, asking the server", e)
        com.chatapp.messenger.push.PushSender.vote(chatId, m.id, if (takeBack) -1 else option)
      }
  }

  fun setStarred(chatId: String, m: Message, on: Boolean) =
    messages(chatId).document(m.id).update("starredBy", if (on) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid))

  /**
   * Marks a view-once photo as opened by me. The phone writes it straight away (so the bubble turns
   * to "Opened" at once, even offline) and also tells the server, which keeps the mark even if
   * the phone's write is refused, and deletes the photo once everyone it was sent to has seen it.
   */
  fun markOpened(chatId: String, m: Message) {
    messages(chatId).document(m.id).update("openedBy", FieldValue.arrayUnion(uid))
      .addOnFailureListener { e -> Log.w(TAG, "opened mark refused; the server keeps it", e) }
    com.chatapp.messenger.push.PushSender.opened(chatId, m.id)
  }

  /**
   * My view-once photos that everyone has opened: the photo is deleted for good, so it can't be
   * opened again from any phone. (The server does this too; this covers phones that marked it
   * before the server knew how, or when no server is set up.)
   */
  fun sweepOpenedViewOnce(chat: Chat, list: List<Message>) {
    val others = chat.members.filter { it != uid }
    if (others.isEmpty()) return
    list.filter { it.senderId == uid && it.viewOnce && it.mediaUrl.isNotBlank() && !it.pending && others.all { o -> o in it.openedBy } }
      .take(20).forEach { m ->
        messages(chat.id).document(m.id).update(mapOf("mediaUrl" to "", "text" to ""))
          .addOnSuccessListener { Blobs.delete(m.mediaUrl) }
      }
  }

  /** Messages I starred in one chat (newest first). */
  fun starredFlow(chatId: String): Flow<List<Message>> =
    messages(chatId).whereArrayContains("starredBy", uid).asFlow { s ->
      s.documents.map { it.toMessage(chatId) }.filter { !it.deletedForEveryone }.sortedByDescending { it.createdAt }
    }

  fun setDisappearing(chat: Chat, afterMs: Long) {
    chatRef(chat.id).update("disappearAfter", afterMs)
    sendSystem(
      chat.id,
      if (afterMs <= 0) "turned off disappearing messages"
      else "turned on disappearing messages. New messages will vanish after ${disappearLabel(afterMs)}",
    )
  }

  /** My own messages whose time is up are wiped, so their text and files are gone for everyone. */
  fun sweepExpired(chat: Chat, list: List<Message>) {
    val now = System.currentTimeMillis()
    list.filter { it.senderId == uid && it.expiresAt in 1..now && !it.deletedForEveryone && !it.pending }
      .take(20).forEach { m ->
        messages(chat.id).document(m.id).update(mapOf("deletedForEveryone" to true, "text" to "", "mediaUrl" to "", "fileName" to ""))
      }
  }

  fun sendSystem(chatId: String, text: String) {
    val ref = messages(chatId).document()
    ref.set(
      mapOf(
        "type" to "system", "text" to text, "senderId" to uid,
        "createdAt" to FieldValue.serverTimestamp(), "clientTs" to System.currentTimeMillis(),
      )
    )
  }

  suspend fun sendImage(context: Context, chat: Chat, uri: Uri, caption: String, reply: Message?, viewOnce: Boolean = false) {
    val bytes = Media.compressImage(context, uri, 1280)
    val file = Blobs.stage(bytes, "image/jpeg", "${UUID.randomUUID()}.jpg")
    sendMessage(
      chat,
      mapOf("type" to "image", "text" to (if (viewOnce) "" else caption), "mediaUrl" to file.ref, "replyTo" to reply?.toReplyMap(), "viewOnce" to viewOnce),
      if (viewOnce) previewOf("viewonce", "") else previewOf("image", caption), file,
    )
  }

  /**
   * Sends a sticker (WebP, still or animated). The file is sent as it is, so transparency and
   * animation are kept, and a copy goes to the sticker tray so it can be sent again.
   */
  suspend fun sendSticker(context: Context, chat: Chat, bytes: ByteArray, reply: Message?) {
    val sticker = Stickers.prepare(bytes)
    val file = Blobs.stage(sticker.bytes, sticker.mime, "${UUID.randomUUID()}.${if (sticker.mime == "image/gif") "gif" else "webp"}")
    sendMessage(
      chat,
      mapOf(
        "type" to "sticker", "mediaUrl" to file.ref, "mimeType" to sticker.mime,
        "fileSize" to sticker.bytes.size.toLong(), "animated" to sticker.animated, "replyTo" to reply?.toReplyMap(),
      ),
      previewOf("sticker", ""), file,
    )
    runCatching { Stickers.save(context, sticker.bytes, sticker.mime) }
  }

  suspend fun sendSticker(context: Context, chat: Chat, uri: Uri, reply: Message?) =
    sendSticker(context, chat, Stickers.read(context, uri), reply)

  suspend fun sendDocument(context: Context, chat: Chat, uri: Uri, reply: Message?) {
    val info = Media.fileInfo(context, uri)
    require(info.size <= Blobs.MAX_BYTES) { "Files up to ${Blobs.MAX_BYTES / 1024 / 1024} MB can be sent" }
    val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
      context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Couldn't read the file")
    }
    val file = Blobs.stage(bytes, info.mime, info.name)
    sendMessage(
      chat,
      mapOf(
        "type" to "document", "text" to info.name, "fileName" to info.name, "fileSize" to info.size,
        "mimeType" to info.mime, "mediaUrl" to file.ref, "replyTo" to reply?.toReplyMap(),
      ),
      previewOf("document", info.name),
      file,
    )
  }

  suspend fun sendVoice(chat: Chat, file: java.io.File, durationMs: Long, reply: Message?) {
    val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { file.readBytes().also { file.delete() } }
    val staged = Blobs.stage(bytes, "audio/mp4", "${UUID.randomUUID()}.m4a")
    sendMessage(chat, mapOf("type" to "voice", "mediaUrl" to staged.ref, "durationMs" to durationMs, "replyTo" to reply?.toReplyMap()), previewOf("voice", ""), staged)
  }

  fun sendLocation(chat: Chat, lat: Double, lng: Double, reply: Message?) {
    sendMessage(chat, mapOf("type" to "location", "lat" to lat, "lng" to lng, "replyTo" to reply?.toReplyMap()), previewOf("location", ""))
  }

  fun forward(message: Message, targets: List<Chat>) {
    for (chat in targets) {
      val fields = mapOf(
        "type" to message.type, "text" to message.text, "mediaUrl" to message.mediaUrl,
        "fileName" to message.fileName, "fileSize" to message.fileSize, "mimeType" to message.mimeType,
        "durationMs" to message.durationMs, "lat" to message.lat, "lng" to message.lng, "forwarded" to true,
      )
      sendMessage(chat, fields, previewOf(message.type, message.text))
    }
  }

  fun deleteForEveryone(chat: Chat, m: Message) {
    val update = mapOf(
      "deletedForEveryone" to true, "text" to "", "mediaUrl" to "", "fileName" to "",
      "reactions" to emptyMap<String, String>(),
    )
    messages(chat.id).document(m.id).update(update)
    if (chat.lastMessage?.messageId == m.id) chatRef(chat.id).update(mapOf("lastMessage.text" to "", "lastMessage.type" to "deleted"))
  }

  fun deleteForMe(chatId: String, m: Message) = messages(chatId).document(m.id).update("deletedFor", FieldValue.arrayUnion(uid))

  fun editText(chat: Chat, m: Message, text: String) {
    messages(chat.id).document(m.id).update(mapOf("text" to text, "edited" to true))
    if (chat.lastMessage?.messageId == m.id) chatRef(chat.id).update("lastMessage.text", text.take(200))
  }

  fun react(chatId: String, m: Message, emoji: String?) =
    messages(chatId).document(m.id).update("reactions.$uid", if (emoji == null || m.reactions[uid] == emoji) FieldValue.delete() else emoji)

  private fun Message.toReplyMap() = mapOf(
    "id" to id, "senderId" to senderId, "type" to type,
    "text" to (if (type == "text" || type == "image" || type == "document") text.take(200) else ""),
  )

  // ---------- status / stories ----------

  fun statusesFlow(userIds: Collection<String>): Flow<List<Status>> {
    val ids = (userIds + uid).filter { it.isNotBlank() }.distinct()
    val flows = ids.chunked(30).map { chunk ->
      statuses().whereIn("userId", chunk).asFlow { s -> s.documents.map { it.toStatus() } }
    }
    return combine(flows) { parts ->
      val now = System.currentTimeMillis()
      parts.flatMap { it }.filter { it.expiresAt > now }.sortedBy { it.createdAt }
    }
  }

  fun postTextStatus(text: String, color: Long) {
    statuses().add(
      mapOf(
        "userId" to uid, "type" to "text", "text" to text.take(700), "bgColor" to color,
        "createdAt" to FieldValue.serverTimestamp(),
        "expiresAt" to Timestamp(Date(System.currentTimeMillis() + 24 * 3600_000L)),
        "viewers" to emptyList<String>(),
      )
    )
  }

  suspend fun postImageStatus(context: Context, uri: Uri, caption: String) {
    val url = uploadBytes("statuses/$uid/${UUID.randomUUID()}.jpg", Media.compressImage(context, uri, 1280), "image/jpeg")
    statuses().add(
      mapOf(
        "userId" to uid, "type" to "image", "text" to caption.take(700), "mediaUrl" to url,
        "createdAt" to FieldValue.serverTimestamp(),
        "expiresAt" to Timestamp(Date(System.currentTimeMillis() + 24 * 3600_000L)),
        "viewers" to emptyList<String>(),
      )
    ).await()
  }

  fun markStatusViewed(s: Status) {
    if (s.userId == uid || uid in s.viewers) return
    statuses().document(s.id).update("viewers", FieldValue.arrayUnion(uid))
  }

  /** Deletes my statuses older than 24 h (and their photos). Replaces the server clean-up job. */
  private var lastStatusCleanup = 0L

  suspend fun cleanupMyExpiredStatuses() {
    if (uid.isEmpty()) return
    val now = System.currentTimeMillis()
    // Runs each time the app opens; once an hour is enough (statuses last 24 hours).
    if (now - lastStatusCleanup < 60 * 60_000) return
    lastStatusCleanup = now
    runCatching {
      statuses().whereEqualTo("userId", uid).get().await().documents
        .map { it.toStatus() }
        .filter { it.expiresAt in 1 until now }
        .forEach { deleteStatus(it) }
    }
  }

  fun deleteStatus(s: Status) {
    statuses().document(s.id).delete()
    Blobs.delete(s.mediaUrl)
  }

  // ---------- calls ----------

  fun callLogFlow(): Flow<List<CallLog>> {
    val out = calls().whereEqualTo("callerId", uid).limit(100).asFlow { s -> s.documents.map { it.toCallLog() } }
    val inc = calls().whereEqualTo("calleeId", uid).limit(100).asFlow { s -> s.documents.map { it.toCallLog() } }
    return combine(out, inc) { a, b -> (a + b).filter { uid !in it.hiddenFor }.sortedByDescending { it.createdAt } }
  }

  fun incomingCallsFlow(): Flow<List<CallLog>> =
    calls().whereEqualTo("calleeId", uid).whereEqualTo("status", "ringing").asFlow { s -> s.documents.map { it.toCallLog() } }

  /** Hides a call from my call log only (the other person keeps theirs). */
  fun deleteCallLog(id: String) { calls().document(id).update("hiddenFor", FieldValue.arrayUnion(uid)) }

  // ---------- files (stored in Firestore, see Blobs) ----------

  @Suppress("UNUSED_PARAMETER")
  suspend fun uploadBytes(path: String, bytes: ByteArray, contentType: String): String =
    Blobs.put(bytes, contentType, path.substringAfterLast('/'))
}

fun disappearLabel(ms: Long): String = when {
  ms <= 0 -> "Off"
  ms < 3600_000L -> "${ms / 60_000} minutes"
  ms < 86_400_000L -> "${ms / 3600_000} hours"
  ms == 86_400_000L -> "24 hours"
  else -> "${ms / 86_400_000L} days"
}
