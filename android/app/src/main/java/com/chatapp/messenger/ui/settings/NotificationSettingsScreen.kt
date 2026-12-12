package com.chatapp.messenger.ui.settings

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.chatapp.messenger.push.NotifyPrefs
import com.chatapp.messenger.ui.home.SectionLabel

/** Settings -> Notifications: what to show, preview, tones, vibration and pop-ups. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(nav: NavController) {
  val context = LocalContext.current
  val s by NotifyPrefs.settings.collectAsState()
  var resetDialog by remember { mutableStateOf(false) }
  var permissionTick by remember { mutableStateOf(0) }

  val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permissionTick++ }
  val pickMessageTone = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
    if (r.resultCode == Activity.RESULT_OK) {
      val uri = pickedUri(r.data)
      val tone = if (uri == null || uri == RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)) "" else uri.toString()
      NotifyPrefs.update { it.copy(msgTone = tone, msgSound = uri != null) }
    }
  }
  val pickCallTone = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
    if (r.resultCode == Activity.RESULT_OK) {
      val uri = pickedUri(r.data)
      val tone = if (uri == null || uri == RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)) "" else uri.toString()
      NotifyPrefs.update { it.copy(callTone = tone) }
    }
  }

  Scaffold(topBar = {
    TopAppBar(
      navigationIcon = { IconButton({ nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
      title = { Text("Notifications") },
    )
  }) { padding ->
    LazyColumn(contentPadding = padding) {
      // Android 13+ needs permission before any notification can show.
      val allowed = permissionTick >= 0 && notificationsAllowed(context)
      if (!allowed) item {
        ListItem(
          headlineContent = { Text("Notifications are turned off for Chat App") },
          supportingContent = { Text("Tap to allow them, or you won't hear about new messages and calls.") },
          leadingContent = { Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error) },
          colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.errorContainer),
          modifier = Modifier.clickable {
            if (Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else openAppNotificationSettings(context)
          },
        )
      }

      item { SectionLabel("Messages") }
      item {
        SwitchRow(Icons.Default.Chat, "Message notifications", "Show notifications for new messages", s.messages) { on ->
          NotifyPrefs.update { it.copy(messages = on) }
        }
        SwitchRow(Icons.Default.Groups, "Group notifications", "Show notifications for group messages", s.groups, enabled = s.messages) { on ->
          NotifyPrefs.update { it.copy(groups = on) }
        }
        SwitchRow(Icons.Default.Visibility, "Show message preview", "Off: notifications say \"New message\" instead of the text", s.preview) { on ->
          NotifyPrefs.update { it.copy(preview = on) }
        }
        SwitchRow(Icons.Default.NotificationsActive, "Pop-up notifications", "Show new messages at the top of the screen", s.popup) { on ->
          NotifyPrefs.update { it.copy(popup = on) }
        }
        SwitchRow(Icons.Default.VolumeUp, "Sound", "Play a sound for new messages", s.msgSound) { on ->
          NotifyPrefs.update { it.copy(msgSound = on) }
        }
        ListItem(
          headlineContent = { Text("Notification tone") },
          supportingContent = { Text(if (!s.msgSound) "Silent" else toneName(context, s.msgTone, RingtoneManager.TYPE_NOTIFICATION)) },
          leadingContent = { Icon(Icons.Default.MusicNote, null) },
          modifier = Modifier.clickable {
            pickMessageTone.launch(pickerIntent(RingtoneManager.TYPE_NOTIFICATION, "Notification tone", s.msgTone, s.msgSound))
          },
        )
        SwitchRow(Icons.Default.Vibration, "Vibrate", "Vibrate for new messages", s.msgVibrate) { on ->
          NotifyPrefs.update { it.copy(msgVibrate = on) }
        }
      }

      item { HorizontalDivider() }
      item { SectionLabel("Calls") }
      item {
        ListItem(
          headlineContent = { Text("Ringtone") },
          supportingContent = { Text(toneName(context, s.callTone, RingtoneManager.TYPE_RINGTONE)) },
          leadingContent = { Icon(Icons.Default.Call, null) },
          modifier = Modifier.clickable {
            pickCallTone.launch(pickerIntent(RingtoneManager.TYPE_RINGTONE, "Ringtone", s.callTone, true))
          },
        )
        SwitchRow(Icons.Default.Vibration, "Vibrate", "Vibrate for incoming calls", s.callVibrate) { on ->
          NotifyPrefs.update { it.copy(callVibrate = on) }
        }
      }

      item { HorizontalDivider() }
      item { SectionLabel("More") }
      item {
        ListItem(
          headlineContent = { Text("Phone notification settings") },
          supportingContent = { Text("Lock screen, badges and Do Not Disturb") },
          leadingContent = { Icon(Icons.Default.Settings, null) },
          modifier = Modifier.clickable { openAppNotificationSettings(context) },
        )
        ListItem(
          headlineContent = { Text("Reset notification settings") },
          leadingContent = { Icon(Icons.Default.RestartAlt, null) },
          modifier = Modifier.clickable { resetDialog = true },
        )
      }
    }
  }

  if (resetDialog) AlertDialog(
    onDismissRequest = { resetDialog = false },
    title = { Text("Reset notification settings?") },
    text = { Text("Tones, vibration and pop-ups go back to the default. Muted chats stay muted.") },
    confirmButton = { TextButton({ resetDialog = false; NotifyPrefs.reset() }) { Text("Reset") } },
    dismissButton = { TextButton({ resetDialog = false }) { Text("Cancel") } },
  )
}

@Composable
private fun SwitchRow(
  icon: ImageVector, title: String, subtitle: String, checked: Boolean,
  enabled: Boolean = true, onChange: (Boolean) -> Unit,
) {
  ListItem(
    headlineContent = { Text(title) },
    supportingContent = { Text(subtitle) },
    leadingContent = { Icon(if (enabled) icon else Icons.Default.NotificationsOff, null) },
    trailingContent = { Switch(checked && enabled, { onChange(it) }, enabled = enabled) },
    modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) },
  )
}

private fun notificationsAllowed(context: Context): Boolean =
  (Build.VERSION.SDK_INT < 33 ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
    androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()

private fun openAppNotificationSettings(context: Context) {
  runCatching {
    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
  }
}

private fun pickerIntent(type: Int, title: String, current: String, soundOn: Boolean): Intent =
  Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
    putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, type)
    putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, title)
    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
    putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, type == RingtoneManager.TYPE_NOTIFICATION)
    putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, RingtoneManager.getDefaultUri(type))
    val existing: Uri? = when {
      !soundOn -> null
      current.isBlank() -> RingtoneManager.getDefaultUri(type)
      else -> Uri.parse(current)
    }
    putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existing)
  }

@Suppress("DEPRECATION")
private fun pickedUri(data: Intent?): Uri? {
  data ?: return null
  return if (Build.VERSION.SDK_INT >= 33) data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
  else data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
}

private fun toneName(context: Context, tone: String, type: Int): String {
  if (tone.isBlank()) return "Default"
  return runCatching { RingtoneManager.getRingtone(context, Uri.parse(tone))?.getTitle(context) }.getOrNull() ?: "Custom"
}
