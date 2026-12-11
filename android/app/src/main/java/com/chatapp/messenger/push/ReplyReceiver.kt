package com.chatapp.messenger.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.chatapp.messenger.call.CallManager
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.toChat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Handles notification buttons: inline reply, mark as read, decline call. */
class ReplyReceiver : BroadcastReceiver() {
  companion object {
    const val ACTION_REPLY = "com.chatapp.messenger.REPLY"
    const val ACTION_MARK_READ = "com.chatapp.messenger.MARK_READ"
    const val ACTION_DECLINE_CALL = "com.chatapp.messenger.DECLINE_CALL"
    const val EXTRA_CHAT_ID = "chatId"
    const val EXTRA_CALL_ID = "callId"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  }

  override fun onReceive(context: Context, intent: Intent) {
    val pending = goAsync()
    val app = context.applicationContext
    scope.launch {
      try {
        when (intent.action) {
          ACTION_REPLY -> {
            val chatId = intent.getStringExtra(EXTRA_CHAT_ID) ?: return@launch
            val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(Notifications.KEY_REPLY)?.toString()?.trim()
            if (!text.isNullOrEmpty() && Repo.uid.isNotEmpty()) {
              val chat = Repo.chatRef(chatId).get().await().toChat()
              Repo.sendText(chat, text, null)
              Repo.markRead(chatId, true)
            }
            Notifications.cancelChat(app, chatId)
          }
          ACTION_MARK_READ -> {
            val chatId = intent.getStringExtra(EXTRA_CHAT_ID) ?: return@launch
            Repo.markRead(chatId, true)
            Notifications.cancelChat(app, chatId)
          }
          ACTION_DECLINE_CALL -> {
            CallManager.markStatus(intent.getStringExtra(EXTRA_CALL_ID).orEmpty(), "declined")
            Notifications.cancelCall(app)
          }
        }
      } finally {
        pending.finish()
      }
    }
  }
}
