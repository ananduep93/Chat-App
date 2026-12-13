package com.chatapp.messenger.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chatapp.messenger.data.Chat
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.push.NotifyPrefs
import java.text.DateFormat
import java.util.Date

/** True when this chat is muted, for everyone's push ("Always") or on this phone for a while. */
@Composable
fun isMuted(chat: Chat): Boolean {
  val mutes by NotifyPrefs.mutes.collectAsState()
  val until = mutes[chat.id] ?: 0L
  return Repo.uid in chat.mutedBy || until > System.currentTimeMillis()
}

/** "Muted until Mon 9:00 PM", "Muted", or "" when not muted. */
fun muteLabel(chat: Chat): String {
  val until = NotifyPrefs.mutedUntil(chat.id)
  return when {
    Repo.uid in chat.mutedBy || until == NotifyPrefs.ALWAYS -> "Muted"
    until > 0 -> "Muted until " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(until))
    else -> ""
  }
}

fun unmute(chat: Chat) {
  NotifyPrefs.setMutedUntil(chat.id, 0)
  if (Repo.uid in chat.mutedBy) Repo.setMuted(chat.id, false)
}

/** Lets the person mute a chat for 8 hours, 1 week or always. */
@Composable
fun MuteDialog(chat: Chat, onDismiss: () -> Unit) {
  val options = listOf("8 hours", "1 week", "Always")
  var choice by remember { mutableIntStateOf(0) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Mute notifications for…") },
    text = {
      Column {
        Text("You won't get notifications from this chat. Messages still arrive.")
        options.forEachIndexed { i, label ->
          Row(
            Modifier.fillMaxWidth().clickable { choice = i }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(choice == i, { choice = i })
            Text(label)
          }
        }
      }
    },
    confirmButton = {
      TextButton({
        val now = System.currentTimeMillis()
        when (choice) {
          0 -> NotifyPrefs.setMutedUntil(chat.id, now + 8 * 3600_000L)
          1 -> NotifyPrefs.setMutedUntil(chat.id, now + 7 * 24 * 3600_000L)
          else -> {
            NotifyPrefs.setMutedUntil(chat.id, NotifyPrefs.ALWAYS)
            // "Always" is also saved in the chat, so the push server stops sending to you.
            Repo.setMuted(chat.id, true)
          }
        }
        onDismiss()
      }) { Text("Mute") }
    },
    dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
  )
}
