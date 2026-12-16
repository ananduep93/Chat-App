package com.chatapp.messenger.ui.chat

import android.net.Uri
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.chatapp.messenger.data.Blobs
import com.chatapp.messenger.data.Message
import com.chatapp.messenger.data.VoicePlayer
import com.chatapp.messenger.ui.common.formatDuration
import com.chatapp.messenger.ui.theme.Brand
import kotlinx.coroutines.delay

/**
 * Plays a video inside the app, with play/pause and a seek bar. Uses Android's own player
 * (VideoView), so no extra player library is needed.
 */
@Composable
fun VideoPlayerSurface(source: Uri, modifier: Modifier = Modifier, autoPlay: Boolean = true) {
  var view by remember { mutableStateOf<VideoView?>(null) }
  var playing by remember { mutableStateOf(false) }
  var prepared by remember { mutableStateOf(false) }
  var failed by remember { mutableStateOf(false) }
  var duration by remember { mutableIntStateOf(0) }
  var position by remember { mutableIntStateOf(0) }

  fun toggle() {
    val v = view ?: return
    if (!prepared) return
    if (v.isPlaying) { v.pause(); playing = false } else { VoicePlayer.stop(); v.start(); playing = true }
  }

  LaunchedEffect(playing, view) {
    while (playing) {
      view?.let { position = it.currentPosition }
      delay(200)
    }
  }
  DisposableEffect(source) { onDispose { view?.stopPlayback() } }

  Box(modifier.background(Color.Black)) {
    AndroidView(
      factory = { ctx ->
        FrameLayout(ctx).apply {
          val v = VideoView(ctx)
          v.setOnPreparedListener { mp ->
            duration = mp.duration.coerceAtLeast(0)
            prepared = true
            if (autoPlay) { VoicePlayer.stop(); v.start(); playing = true }
          }
          v.setOnCompletionListener { playing = false; position = duration }
          v.setOnErrorListener { _, _, _ -> failed = true; playing = false; true }
          v.setVideoURI(source)
          addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
          view = v
        }
      },
      modifier = Modifier.fillMaxSize().clickable { toggle() },
    )

    when {
      failed -> Text(
        "This video can't be played here. Try \"Open in another app\".", color = Color.White,
        modifier = Modifier.align(Alignment.Center).padding(24.dp),
      )
      !prepared -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Brand)
      !playing -> Box(
        Modifier.align(Alignment.Center).size(64.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).clickable { toggle() },
        contentAlignment = Alignment.Center,
      ) { Icon(Icons.Default.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(42.dp)) }
    }

    if (prepared && !failed) Row(
      Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton({ toggle() }) {
        Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White)
      }
      Text(formatDuration(position.toLong()), color = Color.White, fontSize = 12.sp)
      Slider(
        value = if (duration > 0) position.toFloat() / duration else 0f,
        onValueChange = { f ->
          val to = (f * duration).toInt()
          position = to
          view?.seekTo(to)
        },
        colors = SliderDefaults.colors(thumbColor = Brand, activeTrackColor = Brand),
        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
      )
      Text(formatDuration(duration.toLong()), color = Color.White, fontSize = 12.sp)
    }
  }
}

/** Full-screen player for a video message: downloads it once, then plays it in the app. */
@Composable
fun VideoViewerDialog(m: Message, onClose: () -> Unit) {
  val context = LocalContext.current
  var source by remember { mutableStateOf<Uri?>(null) }
  var error by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(m.mediaUrl) {
    try {
      source = if (Blobs.isBlob(m.mediaUrl)) Uri.fromFile(Blobs.file(m.mediaUrl)) else Uri.parse(m.mediaUrl)
    } catch (e: Exception) {
      error = e.localizedMessage ?: "This video is no longer available"
    }
  }
  Dialog(onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
      val s = source
      when {
        error != null -> Text(error.orEmpty(), color = Color.White, modifier = Modifier.align(Alignment.Center).padding(24.dp))
        s == null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
          CircularProgressIndicator(color = Brand)
          Text("Loading video…", color = Color.White, modifier = Modifier.padding(top = 12.dp))
        }
        else -> VideoPlayerSurface(s, Modifier.fillMaxSize().navigationBarsPadding())
      }
      Row(Modifier.align(Alignment.TopStart).fillMaxWidth().statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
        Text(
          m.text, color = Color.White, maxLines = 2, fontSize = 14.sp,
          modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
        )
        IconButton({ Blobs.open(context, m.mediaUrl, m.fileName.ifBlank { "video.mp4" }, m.mimeType.ifBlank { "video/mp4" }) }) {
          Icon(Icons.AutoMirrored.Filled.OpenInNew, "Open in another app", tint = Color.White)
        }
      }
    }
  }
}
