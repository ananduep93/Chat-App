package com.chatapp.messenger.push

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.chatapp.messenger.call.CallManager
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.Repo
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Receives the data messages sent by the Cloud Functions in /firebase/functions:
 * new chat messages and incoming calls. Works when the app is closed.
 */
class PushService : FirebaseMessagingService() {

  override fun onNewToken(token: String) {
    Repo.saveToken(token)
  }

  override fun onMessageReceived(message: RemoteMessage) {
    val d = message.data
    when (d["type"]) {
      "message" -> onChatMessage(d)
      "call" -> onCall(d)
      "call_end" -> {
        Notifications.cancelCall(this)
        CallManager.remoteEnded(d["callId"].orEmpty())
      }
    }
  }

  private fun onChatMessage(d: Map<String, String>) {
    val chatId = d["chatId"] ?: return
    if (Repo.uid.isEmpty() || d["senderId"] == Repo.uid) return
    Repo.markDelivered(chatId)
    val foreground = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    if (foreground && Repo.openChatId == chatId) return
    runBlocking { withTimeoutOrNull(1500) { ContactBook.loadNames(applicationContext) } }
    val sender = ContactBook.names.value[d["senderPhone"].orEmpty()] ?: d["senderName"].orEmpty().ifBlank { d["senderPhone"].orEmpty() }
    val isGroup = d["isGroup"] == "true"
    val title = if (isGroup) d["chatName"].orEmpty() else sender
    Notifications.showMessage(this, chatId, title, sender, d["body"].orEmpty(), isGroup)
  }

  private fun onCall(d: Map<String, String>) {
    val callId = d["callId"] ?: return
    val callerUid = d["callerId"].orEmpty()
    val foreground = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    if (foreground) return // the in-app listener (Session) already opened the call screen
    if (CallManager.isBusy()) { CallManager.markStatus(callId, "busy"); return }
    runBlocking { withTimeoutOrNull(1500) { ContactBook.loadNames(applicationContext) } }
    val name = ContactBook.names.value[d["callerPhone"].orEmpty()] ?: d["callerName"].orEmpty().ifBlank { "Unknown" }
    Notifications.showIncomingCall(this, callId, callerUid, name, d["video"] == "true")
  }
}
