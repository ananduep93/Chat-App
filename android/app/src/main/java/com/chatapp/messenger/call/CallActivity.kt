package com.chatapp.messenger.call

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import com.chatapp.messenger.ui.common.Avatar
import com.chatapp.messenger.ui.common.formatDuration
import com.chatapp.messenger.ui.theme.ChatTheme
import kotlinx.coroutines.delay
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

class CallActivity : ComponentActivity() {
  companion object {
    private const val EXTRA_MODE = "mode"
    private const val EXTRA_CALL_ID = "callId"
    private const val EXTRA_PEER = "peer"
    private const val EXTRA_VIDEO = "video"
    private const val EXTRA_ANSWER = "answer"

    fun outgoingIntent(context: Context, peerUid: String, video: Boolean) =
      Intent(context, CallActivity::class.java).putExtra(EXTRA_MODE, "out").putExtra(EXTRA_PEER, peerUid).putExtra(EXTRA_VIDEO, video)

    fun incomingIntent(context: Context, callId: String, callerUid: String, video: Boolean, autoAnswer: Boolean = false) =
      Intent(context, CallActivity::class.java).putExtra(EXTRA_MODE, "in").putExtra(EXTRA_CALL_ID, callId)
        .putExtra(EXTRA_PEER, callerUid).putExtra(EXTRA_VIDEO, video).putExtra(EXTRA_ANSWER, autoAnswer)
  }

  private var afterPermission: (() -> Unit)? = null
  private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
    if (res.values.all { it }) afterPermission?.invoke()
    else {
      Toast.makeText(this, "Microphone/camera permission is needed for calls", Toast.LENGTH_LONG).show()
      if (CallManager.state.value.phase == CallManager.Phase.Incoming) CallManager.decline() else finish()
    }
    afterPermission = null
  }

  private fun withPermissions(video: Boolean, block: () -> Unit) {
    val needed = buildList {
      add(Manifest.permission.RECORD_AUDIO)
      if (video) add(Manifest.permission.CAMERA)
    }.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
    if (needed.isEmpty()) block() else { afterPermission = block; permLauncher.launch(needed.toTypedArray()) }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    setShowWhenLocked(true)
    setTurnScreenOn(true)
    if (Repo.uid.isEmpty()) { finish(); return }
    handle(intent)
    setContent {
      ChatTheme("dark") {
        CallScreen(
          onAccept = { withPermissions(CallManager.state.value.video) { CallManager.accept() } },
          onClosed = { finish() },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    handle(intent)
  }

  private fun handle(intent: Intent) {
    val video = intent.getBooleanExtra(EXTRA_VIDEO, false)
    val peer = intent.getStringExtra(EXTRA_PEER).orEmpty()
    when (intent.getStringExtra(EXTRA_MODE)) {
      "out" -> if (!CallManager.isBusy()) withPermissions(video) { CallManager.startOutgoing(this, peer, video) }
      "in" -> {
        val callId = intent.getStringExtra(EXTRA_CALL_ID).orEmpty()
        CallManager.prepareIncoming(this, callId, peer, video)
        if (intent.getBooleanExtra(EXTRA_ANSWER, false)) withPermissions(video) { CallManager.accept() }
      }
    }
  }
}

@Composable
private fun CallScreen(onAccept: () -> Unit, onClosed: () -> Unit) {
  val s by CallManager.state.collectAsState()
  val users by Session.users.collectAsState()
  val peer by produceState(users[s.peerUid], s.peerUid, users) { value = users[s.peerUid] ?: Repo.getUser(s.peerUid) }
  val name = ContactBook.displayName(peer).let { if (it == "Unknown") "" else it }

  LaunchedEffect(s.phase) {
    if (s.phase == CallManager.Phase.Ended) { delay(1200); CallManager.reset(); onClosed() }
    if (s.phase == CallManager.Phase.Idle) onClosed()
  }
  var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(s.phase) { while (s.phase == CallManager.Phase.Connected) { now = System.currentTimeMillis(); delay(1000) } }
  var controlsVisible by remember { mutableStateOf(true) }

  val status = when (s.phase) {
    CallManager.Phase.Incoming -> if (s.video) "Incoming video call" else "Incoming voice call"
    CallManager.Phase.Calling -> "Calling…"
    CallManager.Phase.Connecting -> "Connecting…"
    CallManager.Phase.Connected -> formatDuration(now - s.connectedAt)
    CallManager.Phase.Ended -> s.endReason
    CallManager.Phase.Idle -> ""
  }
  val showRemote = s.video && s.remoteVideo && s.phase == CallManager.Phase.Connected

  Box(Modifier.fillMaxSize().background(Color(0xFF0B141A)).clickable(enabled = showRemote) { controlsVisible = !controlsVisible }) {
    if (showRemote) VideoView(local = false, modifier = Modifier.fillMaxSize())

    Column(
      Modifier.fillMaxWidth().systemBarsPadding().padding(top = 48.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text("🔒 Encrypted call", color = Color(0xFF8696A0), fontSize = 12.sp)
      Spacer(Modifier.height(16.dp))
      Text(name, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Normal)
      Spacer(Modifier.height(6.dp))
      Text(status, color = Color(0xFFD1D7DB), fontSize = 16.sp)
      if (!showRemote) {
        Spacer(Modifier.height(48.dp))
        Avatar(peer?.photoUrl, name, 140.dp)
      }
    }

    if (s.video && s.camOn && s.phase != CallManager.Phase.Incoming && s.phase != CallManager.Phase.Ended) {
      VideoView(
        local = true,
        modifier = Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(16.dp)
          .size(110.dp, 160.dp).clip(RoundedCornerShape(12.dp)),
      )
    }

    AnimatedVisibility(controlsVisible || !showRemote, modifier = Modifier.align(Alignment.BottomCenter)) {
      Box(Modifier.fillMaxWidth().systemBarsPadding().padding(bottom = 40.dp, start = 24.dp, end = 24.dp)) {
        if (s.phase == CallManager.Phase.Incoming) {
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            RoundButton(Icons.Default.CallEnd, "Decline", Color(0xFFEA0038)) { CallManager.decline() }
            RoundButton(if (s.video) Icons.Default.Videocam else Icons.Default.Call, "Accept", Color(0xFF00A884)) { onAccept() }
          }
        } else if (s.phase != CallManager.Phase.Ended) {
          Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Color(0xFF1F2C34)).padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            SmallButton(Icons.AutoMirrored.Filled.VolumeUp, "Speaker", s.speakerOn) { CallManager.toggleSpeaker() }
            if (s.video) {
              SmallButton(if (s.camOn) Icons.Default.Videocam else Icons.Default.VideocamOff, "Camera", !s.camOn) { CallManager.toggleCamera() }
              SmallButton(Icons.Default.Cameraswitch, "Switch camera", false) { CallManager.switchCamera() }
            }
            SmallButton(if (s.micOn) Icons.Default.Mic else Icons.Default.MicOff, "Mute", !s.micOn) { CallManager.toggleMic() }
            RoundButton(Icons.Default.CallEnd, "End call", Color(0xFFEA0038), size = 52) { CallManager.hangUp() }
          }
        }
      }
    }
  }
}

@Composable
private fun VideoView(local: Boolean, modifier: Modifier) {
  val holder = remember { arrayOfNulls<SurfaceViewRenderer>(1) }
  AndroidView(
    modifier = modifier,
    factory = { ctx ->
      SurfaceViewRenderer(ctx).apply {
        init(CallManager.eglContext(), null)
        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
        setEnableHardwareScaler(true)
        if (local) { setZOrderMediaOverlay(true); CallManager.attachLocal(this) } else CallManager.attachRemote(this)
        holder[0] = this
      }
    },
  )
  DisposableEffect(Unit) {
    onDispose {
      holder[0]?.let { CallManager.detach(it); it.release() }
    }
  }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, color: Color, size: Int = 68, onClick: () -> Unit) {
  Box(
    Modifier.size(size.dp).clip(CircleShape).background(color).clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size((size * 0.45f).dp)) }
}

@Composable
private fun SmallButton(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
  Box(
    Modifier.size(52.dp).clip(CircleShape).background(if (active) Color.White else Color(0xFF2A3942)).clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) { Icon(icon, label, tint = if (active) Color(0xFF111B21) else Color.White) }
}
