package com.chatapp.messenger.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.chatapp.messenger.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks the latest GitHub Release of this app and, when it is newer, downloads its APK and
 * opens Android's install screen. Android never installs an app silently outside the Play Store,
 * so the user still taps Install. The new APK must be signed with the same key as the
 * installed one, or Android refuses it.
 */
object Updater {
  private const val REPO = "ananduep93/Chat-App"
  private const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"
  /** Only APKs from this repository's own releases are ever downloaded. */
  private const val ALLOWED_PREFIX = "https://github.com/$REPO/releases/download/"

  data class Release(val tag: String, val code: Int, val notes: String, val apkUrl: String)

  sealed interface State {
    data object Idle : State
    data class Available(val release: Release) : State
    data class Downloading(val release: Release, val progress: Float) : State
    data class Failed(val release: Release, val message: String) : State
  }

  private val _state = MutableStateFlow<State>(State.Idle)
  val state: StateFlow<State> = _state
  private var checkedThisLaunch = false

  /** "v1.2.3" -> 10203. Returns null for tags that aren't versions. */
  fun codeOf(tag: String): Int? {
    val parts = tag.trim().removePrefix("v").removePrefix("V").split('.')
    if (parts.isEmpty() || parts.size > 3) return null
    val nums = parts.map { it.toIntOrNull() ?: return null }
    val (a, b, c) = (nums + listOf(0, 0, 0)).take(3)
    if (b > 99 || c > 99) return null
    return a * 10000 + b * 100 + c
  }

  private suspend fun fetchLatest(): Release? = withContext(Dispatchers.IO) {
    val conn = (URL(LATEST).openConnection() as HttpURLConnection).apply {
      connectTimeout = 10_000; readTimeout = 10_000
      setRequestProperty("Accept", "application/vnd.github+json")
    }
    try {
      if (conn.responseCode != 200) return@withContext null
      val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
      if (json.optBoolean("draft") || json.optBoolean("prerelease")) return@withContext null
      val tag = json.optString("tag_name")
      val code = codeOf(tag) ?: return@withContext null
      val assets = json.optJSONArray("assets") ?: return@withContext null
      var url: String? = null
      for (i in 0 until assets.length()) {
        val a = assets.getJSONObject(i)
        val u = a.optString("browser_download_url")
        if (a.optString("name").endsWith(".apk") && u.startsWith(ALLOWED_PREFIX)) { url = u; break }
      }
      Release(tag, code, json.optString("body").take(600), url ?: return@withContext null)
    } finally { conn.disconnect() }
  }

  /** Looks for a newer release. Returns true when one was found. */
  suspend fun check(force: Boolean = false): Boolean {
    if (!force && checkedThisLaunch) return false
    checkedThisLaunch = true
    val r = runCatching { fetchLatest() }.getOrNull() ?: return false
    if (r.code <= BuildConfig.VERSION_CODE) return false
    _state.value = State.Available(r)
    return true
  }

  fun dismiss() { _state.value = State.Idle }

  private fun canInstall(context: Context) =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

  /** Downloads the release's APK, then opens the install screen. */
  suspend fun downloadAndInstall(context: Context, r: Release) {
    if (!canInstall(context)) {
      // Android asks once per app: "Allow from this source". The user comes back and taps Update again.
      runCatching {
        context.startActivity(
          Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
      }
      return
    }
    _state.value = State.Downloading(r, 0f)
    val result = runCatching {
      withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val out = File(dir, "ChatApp-${r.tag}.apk")
        val conn = (URL(r.apkUrl).openConnection() as HttpURLConnection).apply {
          connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = true
        }
        try {
          if (conn.responseCode != 200) error("Download failed (${conn.responseCode})")
          val total = conn.contentLengthLong
          var done = 0L
          conn.inputStream.use { input ->
            out.outputStream().use { output ->
              val buf = ByteArray(64 * 1024)
              while (true) {
                val n = input.read(buf); if (n < 0) break
                output.write(buf, 0, n); done += n
                if (total > 0) _state.value = State.Downloading(r, done.toFloat() / total)
              }
            }
          }
        } finally { conn.disconnect() }
        out
      }
    }
    result.onSuccess { file ->
      _state.value = State.Idle
      val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
      context.startActivity(
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
          .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    }.onFailure {
      _state.value = State.Failed(r, "Couldn't download the update. Check your internet and try again.")
    }
  }
}

/** Checks once when the app opens and shows the update dialog when a newer version exists. */
@Composable
fun UpdatePrompt() {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val state by Updater.state.collectAsState()
  LaunchedEffect(Unit) { Updater.check() }

  when (val s = state) {
    is Updater.State.Idle -> Unit
    is Updater.State.Available -> AlertDialog(
      onDismissRequest = { Updater.dismiss() },
      title = { Text("Update available") },
      text = {
        Column {
          Text("Chat App ${s.release.tag} is ready. You have ${BuildConfig.VERSION_NAME}.")
          if (s.release.notes.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(s.release.notes) }
        }
      },
      confirmButton = { TextButton({ scope.launch { Updater.downloadAndInstall(context, s.release) } }) { Text("Update") } },
      dismissButton = { TextButton({ Updater.dismiss() }) { Text("Later") } },
    )
    is Updater.State.Downloading -> AlertDialog(
      onDismissRequest = {},
      title = { Text("Downloading update") },
      text = {
        Column {
          LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
          Spacer(Modifier.height(8.dp))
          Text("${(s.progress * 100).toInt()}%")
        }
      },
      confirmButton = {},
    )
    is Updater.State.Failed -> AlertDialog(
      onDismissRequest = { Updater.dismiss() },
      title = { Text("Update failed") },
      text = { Text(s.message) },
      confirmButton = { TextButton({ scope.launch { Updater.downloadAndInstall(context, s.release) } }) { Text("Try again") } },
      dismissButton = { TextButton({ Updater.dismiss() }) { Text("Later") } },
    )
  }
}
