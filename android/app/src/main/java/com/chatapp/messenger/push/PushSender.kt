package com.chatapp.messenger.push

import android.util.Log
import com.chatapp.messenger.BuildConfig
import com.chatapp.messenger.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Asks the free push server (see /push-server) to send a notification to the other people in a
 * chat or call, so their phones are alerted even when the app is closed.
 *
 * The phone only says "I sent message X in chat Y". The server checks the sign-in token, reads the
 * message itself from Firestore and decides who gets notified, so nobody can fake a notification.
 *
 * Does nothing until a server address is set (CHATAPP_PUSH_URL when building the APK).
 */
object PushSender {
  private const val TAG = "PushSender"
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  val enabled: Boolean get() = BuildConfig.PUSH_URL.isNotBlank()

  fun message(chatId: String, messageId: String) =
    post(JSONObject().put("type", "message").put("chatId", chatId).put("messageId", messageId))

  fun call(callId: String) = post(JSONObject().put("type", "call").put("callId", callId))

  fun callEnded(callId: String) = post(JSONObject().put("type", "call_end").put("callId", callId))

  /** A view-once photo was opened: the server keeps the mark and removes the photo once everyone saw it. */
  fun opened(chatId: String, messageId: String) =
    post(JSONObject().put("type", "opened").put("chatId", chatId).put("messageId", messageId))

  /** Saves a poll vote through the server (-1 takes the vote back). Used when the direct write is refused. */
  fun vote(chatId: String, messageId: String, option: Int) =
    post(JSONObject().put("type", "vote").put("chatId", chatId).put("messageId", messageId).put("option", option))

  private fun post(body: JSONObject) {
    if (!enabled) return
    val user = Repo.auth.currentUser ?: return
    scope.launch {
      try {
        val token = user.getIdToken(false).await().token ?: return@launch
        val conn = (URL(BuildConfig.PUSH_URL).openConnection() as HttpURLConnection).apply {
          requestMethod = "POST"
          connectTimeout = 10_000
          readTimeout = 15_000
          doOutput = true
          setRequestProperty("Content-Type", "application/json")
          setRequestProperty("Authorization", "Bearer $token")
        }
        try {
          conn.outputStream.use { it.write(body.toString().toByteArray()) }
          val code = conn.responseCode
          if (code !in 200..299) Log.w(TAG, "push server answered $code")
        } finally {
          conn.disconnect()
        }
      } catch (e: Exception) {
        Log.w(TAG, "push request failed", e)
      }
    }
  }
}
