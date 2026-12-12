package com.chatapp.messenger.call

import android.content.Context
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.util.Log
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.push.Notifications
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * One-to-one voice/video calls with WebRTC. Firestore is the signalling channel:
 * calls/{id} holds offer/answer/status, and the callerCandidates / calleeCandidates
 * sub-collections carry ICE candidates.
 */
object CallManager {
  private const val TAG = "CallManager"

  /**
   * STUN finds each phone's public address, which is enough on most Wi-Fi. Calls between some
   * mobile networks also need a TURN relay that passes the audio and video through: set
   * CHATAPP_TURN_URLS / CHATAPP_TURN_USER / CHATAPP_TURN_PASS when building (see README).
   */
  private val ICE_SERVERS: List<PeerConnection.IceServer> = buildList {
    add(
      PeerConnection.IceServer.builder(
        listOf(
          "stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302",
          "stun:stun2.l.google.com:19302", "stun:stun.cloudflare.com:3478",
        )
      ).createIceServer()
    )
    val turn = com.chatapp.messenger.BuildConfig.TURN_URLS.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    if (turn.isNotEmpty()) {
      add(
        PeerConnection.IceServer.builder(turn)
          .setUsername(com.chatapp.messenger.BuildConfig.TURN_USER)
          .setPassword(com.chatapp.messenger.BuildConfig.TURN_PASS)
          .createIceServer()
      )
    }
  }

  // 640x480 is plenty on a phone screen, and older phones can encode it without stuttering.
  private const val CAPTURE_W = 640
  private const val CAPTURE_H = 480
  private const val CAPTURE_FPS = 30

  enum class Phase { Idle, Incoming, Calling, Connecting, Connected, Ended }

  data class UiState(
    val callId: String = "",
    val peerUid: String = "",
    val video: Boolean = false,
    val outgoing: Boolean = false,
    val phase: Phase = Phase.Idle,
    val connectedAt: Long = 0,
    val micOn: Boolean = true,
    val camOn: Boolean = true,
    val speakerOn: Boolean = false,
    val remoteVideo: Boolean = false,
    val endReason: String = "",
  )

  private val _state = MutableStateFlow(UiState())
  val state: StateFlow<UiState> = _state

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
  private lateinit var app: Context
  private var egl: EglBase? = null
  private var factory: PeerConnectionFactory? = null
  private var pc: PeerConnection? = null
  private var capturer: CameraVideoCapturer? = null
  private var textureHelper: SurfaceTextureHelper? = null
  private var videoSource: VideoSource? = null
  private var audioSource: AudioSource? = null
  private var localVideo: VideoTrack? = null
  private var localAudio: AudioTrack? = null
  private var remoteVideo: VideoTrack? = null
  private var localRenderer: SurfaceViewRenderer? = null
  private var remoteRenderer: SurfaceViewRenderer? = null
  private val listeners = mutableListOf<ListenerRegistration>()
  private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
  private var remoteDescriptionSet = false
  // The caller's own ICE candidates wait here until the call document has been written,
  // because the database only accepts candidates for a call that already exists.
  private val candidateLock = Any()
  private val pendingLocalCandidates = mutableListOf<Map<String, Any?>>()
  private var localCandidatesTarget: com.google.firebase.firestore.CollectionReference? = null
  private var localCandidatesReady = false
  private var timeoutJob: Job? = null
  private var ringtone: Ringtone? = null
  private var ringback: ToneGenerator? = null

  fun isBusy() = _state.value.phase != Phase.Idle && _state.value.phase != Phase.Ended

  fun markStatus(callId: String, status: String) {
    if (callId.isBlank()) return
    val f = mutableMapOf<String, Any>("status" to status)
    if (status != "accepted") f["endedAt"] = FieldValue.serverTimestamp()
    Repo.calls().document(callId).update(f)
  }

  fun eglContext(): EglBase.Context = ensureEgl().eglBaseContext

  private fun ensureEgl(): EglBase = egl ?: EglBase.create().also { egl = it }

  private fun ensureFactory(context: Context): PeerConnectionFactory {
    factory?.let { return it }
    app = context.applicationContext
    PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(app).createInitializationOptions())
    val ctx = ensureEgl().eglBaseContext
    return PeerConnectionFactory.builder()
      .setVideoEncoderFactory(DefaultVideoEncoderFactory(ctx, true, true))
      .setVideoDecoderFactory(DefaultVideoDecoderFactory(ctx))
      .createPeerConnectionFactory()
      .also { factory = it }
  }

  // ---------- public API ----------

  /** Starts a call to [peerUid]. Caller must already hold RECORD_AUDIO (+ CAMERA for video). */
  fun startOutgoing(context: Context, peerUid: String, video: Boolean) {
    if (isBusy()) return
    app = context.applicationContext
    val ref = Repo.calls().document()
    _state.value = UiState(callId = ref.id, peerUid = peerUid, video = video, outgoing = true, phase = Phase.Calling, speakerOn = video)
    scope.launch {
      try {
        setupMedia(video)
        val peer = createPeerConnection(ref.id, outgoing = true)
        val offer = peer.createOfferAwait(constraints(video))
        peer.setLocalAwait(offer)
        // One write with the offer in it, so the other phone can answer straight away
        // instead of waiting for a second write.
        val written = ref.set(
          mapOf(
            "callerId" to Repo.uid, "calleeId" to peerUid, "video" to video, "status" to "ringing",
            "createdAt" to FieldValue.serverTimestamp(),
            "offer" to mapOf("type" to offer.type.canonicalForm(), "sdp" to offer.description),
          )
        )
        // Writes leave this phone in order, so the candidates now follow the call document.
        flushLocalCandidates()
        listenCandidates(ref.id, "calleeCandidates")
        written.await()
        // Ring the other phone even if their app is closed (needs the push server).
        com.chatapp.messenger.push.PushSender.call(ref.id)
        watchCallDoc(ref.id)
        startRingback()
        timeoutJob = scope.launch {
          delay(45_000)
          if (_state.value.phase == Phase.Calling) {
            markStatus(ref.id, "missed")
            com.chatapp.messenger.push.PushSender.callEnded(ref.id)
            end("No answer")
          }
        }
      } catch (e: Exception) {
        Log.e(TAG, "outgoing failed", e)
        markStatus(ref.id, "ended")
        end("Call failed")
      }
    }
  }

  /** Shows the incoming call (ringing) without touching the camera or mic yet. */
  fun prepareIncoming(context: Context, callId: String, callerUid: String, video: Boolean) {
    app = context.applicationContext
    if (_state.value.callId == callId && isBusy()) return
    if (isBusy()) { markStatus(callId, "busy"); return }
    _state.value = UiState(callId = callId, peerUid = callerUid, video = video, outgoing = false, phase = Phase.Incoming, speakerOn = video)
    watchCallDoc(callId)
    startRingtone()
  }

  fun accept() {
    val s = _state.value
    if (s.phase != Phase.Incoming) return
    stopTones()
    Notifications.cancelCall(app)
    _state.value = s.copy(phase = Phase.Connecting)
    val ref = Repo.calls().document(s.callId)
    scope.launch {
      try {
        setupMedia(s.video)
        val peer = createPeerConnection(s.callId, outgoing = false)
        // The offer may still be on its way if the caller's phone is slow.
        var offer: Map<*, *>? = null
        for (attempt in 0 until 20) {
          offer = ref.get().await().get("offer") as? Map<*, *>
          if (offer != null) break
          delay(500)
        }
        val o = offer ?: error("No offer")
        peer.setRemoteAwait(SessionDescription(SessionDescription.Type.OFFER, o["sdp"] as String))
        onRemoteDescriptionSet()
        val answer = peer.createAnswerAwait(constraints(s.video))
        peer.setLocalAwait(answer)
        ref.update(
          mapOf(
            "answer" to mapOf("type" to answer.type.canonicalForm(), "sdp" to answer.description),
            "status" to "accepted", "answeredAt" to FieldValue.serverTimestamp(),
          )
        ).await()
        listenCandidates(s.callId, "callerCandidates")
      } catch (e: Exception) {
        Log.e(TAG, "accept failed", e)
        markStatus(s.callId, "ended")
        end("Call failed")
      }
    }
  }

  fun decline() {
    val s = _state.value
    markStatus(s.callId, "declined")
    Notifications.cancelCall(app)
    end("Call declined")
  }

  fun hangUp() {
    val s = _state.value
    when (s.phase) {
      Phase.Calling -> {
        markStatus(s.callId, "cancelled")
        com.chatapp.messenger.push.PushSender.callEnded(s.callId)
      }
      Phase.Incoming -> markStatus(s.callId, "declined")
      Phase.Connecting, Phase.Connected -> markStatus(s.callId, "ended")
      else -> {}
    }
    end("Call ended")
  }

  fun remoteEnded(callId: String) {
    if (_state.value.callId == callId && isBusy()) end("Call ended")
  }

  fun toggleMic() {
    val on = !_state.value.micOn
    localAudio?.setEnabled(on)
    _state.value = _state.value.copy(micOn = on)
  }

  fun toggleCamera() {
    val on = !_state.value.camOn
    localVideo?.setEnabled(on)
    if (on) runCatching { capturer?.startCapture(CAPTURE_W, CAPTURE_H, CAPTURE_FPS) } else runCatching { capturer?.stopCapture() }
    _state.value = _state.value.copy(camOn = on)
  }

  fun switchCamera() {
    capturer?.switchCamera(null)
  }

  @Suppress("DEPRECATION")
  fun toggleSpeaker() {
    val on = !_state.value.speakerOn
    audioManager().isSpeakerphoneOn = on
    _state.value = _state.value.copy(speakerOn = on)
  }

  fun attachLocal(renderer: SurfaceViewRenderer) {
    localRenderer = renderer
    renderer.setMirror(true)
    localVideo?.addSink(renderer)
  }

  fun attachRemote(renderer: SurfaceViewRenderer) {
    remoteRenderer = renderer
    remoteVideo?.addSink(renderer)
  }

  fun detach(renderer: SurfaceViewRenderer) {
    localVideo?.removeSink(renderer)
    remoteVideo?.removeSink(renderer)
    if (localRenderer === renderer) localRenderer = null
    if (remoteRenderer === renderer) remoteRenderer = null
  }

  /** Called by the call screen after showing "Call ended" for a moment. */
  fun reset() {
    if (_state.value.phase == Phase.Ended) _state.value = UiState()
  }

  // ---------- internals ----------

  private fun audioManager() = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

  private fun constraints(video: Boolean) = MediaConstraints().apply {
    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", video.toString()))
  }

  @Suppress("DEPRECATION")
  private fun setupMedia(video: Boolean) {
    val f = ensureFactory(app)
    val am = audioManager()
    am.mode = AudioManager.MODE_IN_COMMUNICATION
    am.isSpeakerphoneOn = video
    audioSource = f.createAudioSource(MediaConstraints())
    localAudio = f.createAudioTrack("audio0", audioSource).apply { setEnabled(true) }
    if (video) {
      val enumerator = if (Camera2Enumerator.isSupported(app)) Camera2Enumerator(app) else Camera1Enumerator(true)
      val name = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) } ?: enumerator.deviceNames.firstOrNull()
      if (name != null) {
        val cap = enumerator.createCapturer(name, null)
        val helper = SurfaceTextureHelper.create("CaptureThread", ensureEgl().eglBaseContext)
        val src = f.createVideoSource(cap.isScreencast)
        cap.initialize(helper, app, src.capturerObserver)
        cap.startCapture(CAPTURE_W, CAPTURE_H, CAPTURE_FPS)
        capturer = cap; textureHelper = helper; videoSource = src
        localVideo = f.createVideoTrack("video0", src).apply {
          setEnabled(true)
          localRenderer?.let { addSink(it) }
        }
      }
    }
  }

  private fun createPeerConnection(callId: String, outgoing: Boolean): PeerConnection {
    val f = ensureFactory(app)
    val config = PeerConnection.RTCConfiguration(ICE_SERVERS).apply {
      sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
      continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
      // Audio and video share one connection, and DTLS uses the faster ECDSA keys.
      bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
      rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
      keyType = PeerConnection.KeyType.ECDSA
      tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
    }
    val myCandidates = Repo.calls().document(callId).collection(if (outgoing) "callerCandidates" else "calleeCandidates")
    remoteDescriptionSet = false
    pendingRemoteCandidates.clear()
    synchronized(candidateLock) {
      pendingLocalCandidates.clear()
      localCandidatesTarget = myCandidates
      // The person answering already has the call document, so their candidates can go now.
      localCandidatesReady = !outgoing
    }
    val observer = object : PeerConnection.Observer {
      override fun onIceCandidate(c: IceCandidate) {
        val data = mapOf("sdpMid" to c.sdpMid, "sdpMLineIndex" to c.sdpMLineIndex, "candidate" to c.sdp)
        synchronized(candidateLock) {
          if (localCandidatesTarget !== myCandidates) return
          if (localCandidatesReady) myCandidates.add(data) else pendingLocalCandidates += data
        }
      }
      override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState) {
        scope.launch {
          when (newState) {
            PeerConnection.IceConnectionState.CONNECTED, PeerConnection.IceConnectionState.COMPLETED -> {
              stopTones()
              timeoutJob?.cancel()
              if (_state.value.phase != Phase.Connected) {
                _state.value = _state.value.copy(phase = Phase.Connected, connectedAt = System.currentTimeMillis())
              }
            }
            PeerConnection.IceConnectionState.FAILED -> { markStatus(callId, "ended"); end("Connection lost") }
            else -> {}
          }
        }
      }
      override fun onTrack(transceiver: RtpTransceiver) {
        val track = transceiver.receiver.track()
        if (track is VideoTrack) scope.launch {
          remoteVideo = track
          remoteRenderer?.let { track.addSink(it) }
          _state.value = _state.value.copy(remoteVideo = true)
        }
      }
      override fun onSignalingChange(s: PeerConnection.SignalingState) {}
      override fun onIceConnectionReceivingChange(b: Boolean) {}
      override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) {}
      override fun onIceCandidatesRemoved(c: Array<out IceCandidate>) {}
      override fun onAddStream(s: MediaStream) {}
      override fun onRemoveStream(s: MediaStream) {}
      override fun onDataChannel(d: DataChannel) {}
      override fun onRenegotiationNeeded() {}
      override fun onAddTrack(r: RtpReceiver, s: Array<out MediaStream>) {}
    }
    val peer = f.createPeerConnection(config, observer) ?: error("Could not create PeerConnection")
    localAudio?.let { peer.addTrack(it, listOf("stream0")) }
    localVideo?.let { peer.addTrack(it, listOf("stream0")) }
    pc = peer
    return peer
  }

  private fun flushLocalCandidates() {
    synchronized(candidateLock) {
      localCandidatesReady = true
      val target = localCandidatesTarget ?: return
      pendingLocalCandidates.forEach { target.add(it) }
      pendingLocalCandidates.clear()
    }
  }

  private fun listenCandidates(callId: String, collection: String) {
    listeners += Repo.calls().document(callId).collection(collection).addSnapshotListener { snap, _ ->
      snap?.documentChanges?.filter { it.type == DocumentChange.Type.ADDED }?.forEach { ch ->
        val d = ch.document
        val c = IceCandidate(d.getString("sdpMid"), (d.getLong("sdpMLineIndex") ?: 0).toInt(), d.getString("candidate").orEmpty())
        if (remoteDescriptionSet) pc?.addIceCandidate(c) else pendingRemoteCandidates += c
      }
    }
  }

  private fun onRemoteDescriptionSet() {
    remoteDescriptionSet = true
    pendingRemoteCandidates.forEach { pc?.addIceCandidate(it) }
    pendingRemoteCandidates.clear()
  }

  private fun watchCallDoc(callId: String) {
    listeners += Repo.calls().document(callId).addSnapshotListener { snap, _ ->
      if (snap == null || !snap.exists()) return@addSnapshotListener
      val s = _state.value
      if (s.callId != callId) return@addSnapshotListener
      when (snap.getString("status")) {
        "accepted" -> if (s.outgoing && s.phase == Phase.Calling) {
          _state.value = s.copy(phase = Phase.Connecting)
          stopTones()
          val answer = snap.get("answer") as? Map<*, *>
          if (answer != null && !remoteDescriptionSet) scope.launch {
            runCatching {
              pc?.setRemoteAwait(SessionDescription(SessionDescription.Type.ANSWER, answer["sdp"] as String))
              onRemoteDescriptionSet()
            }.onFailure { Log.e(TAG, "answer failed", it); hangUp() }
          }
        }
        "declined" -> if (s.outgoing) end("Call declined")
        "busy" -> if (s.outgoing) end("Busy on another call")
        "missed" -> end(if (s.outgoing) "No answer" else "Missed call")
        "cancelled" -> end("Call cancelled")
        "ended" -> end("Call ended")
      }
    }
  }

  private fun startRingtone() {
    runCatching {
      ringtone = RingtoneManager.getRingtone(app, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.apply {
        if (android.os.Build.VERSION.SDK_INT >= 28) isLooping = true
        play()
      }
    }
  }

  private fun startRingback() {
    runCatching { ringback = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 70).apply { startTone(ToneGenerator.TONE_SUP_RINGTONE) } }
  }

  private fun stopTones() {
    runCatching { ringtone?.stop() }
    ringtone = null
    runCatching { ringback?.stopTone(); ringback?.release() }
    ringback = null
  }

  @Suppress("DEPRECATION")
  private fun end(reason: String) {
    if (_state.value.phase == Phase.Ended || _state.value.phase == Phase.Idle) return
    timeoutJob?.cancel()
    stopTones()
    if (::app.isInitialized) Notifications.cancelCall(app)
    listeners.forEach { it.remove() }
    listeners.clear()
    runCatching { capturer?.stopCapture() }
    runCatching { capturer?.dispose() }
    capturer = null
    runCatching { textureHelper?.dispose() }
    textureHelper = null
    synchronized(candidateLock) {
      localCandidatesTarget = null
      pendingLocalCandidates.clear()
    }
    runCatching { pc?.close() }
    runCatching { pc?.dispose() }
    pc = null
    runCatching { videoSource?.dispose() }
    runCatching { audioSource?.dispose() }
    videoSource = null; audioSource = null; localVideo = null; localAudio = null; remoteVideo = null
    if (::app.isInitialized) runCatching {
      val am = audioManager()
      am.isSpeakerphoneOn = false
      am.mode = AudioManager.MODE_NORMAL
    }
    _state.value = _state.value.copy(phase = Phase.Ended, endReason = reason)
  }

  // ---------- SDP helpers ----------

  private abstract class Sdp : SdpObserver {
    override fun onCreateSuccess(p0: SessionDescription?) {}
    override fun onSetSuccess() {}
    override fun onCreateFailure(p0: String?) {}
    override fun onSetFailure(p0: String?) {}
  }

  private suspend fun PeerConnection.createOfferAwait(c: MediaConstraints): SessionDescription =
    suspendCancellableCoroutine { cont ->
      createOffer(object : Sdp() {
        override fun onCreateSuccess(p0: SessionDescription?) { cont.resume(p0!!) }
        override fun onCreateFailure(p0: String?) { cont.resumeWithException(IllegalStateException(p0)) }
      }, c)
    }

  private suspend fun PeerConnection.createAnswerAwait(c: MediaConstraints): SessionDescription =
    suspendCancellableCoroutine { cont ->
      createAnswer(object : Sdp() {
        override fun onCreateSuccess(p0: SessionDescription?) { cont.resume(p0!!) }
        override fun onCreateFailure(p0: String?) { cont.resumeWithException(IllegalStateException(p0)) }
      }, c)
    }

  private suspend fun PeerConnection.setLocalAwait(d: SessionDescription): Unit =
    suspendCancellableCoroutine { cont ->
      setLocalDescription(object : Sdp() {
        override fun onSetSuccess() { cont.resume(Unit) }
        override fun onSetFailure(p0: String?) { cont.resumeWithException(IllegalStateException(p0)) }
      }, d)
    }

  private suspend fun PeerConnection.setRemoteAwait(d: SessionDescription): Unit =
    suspendCancellableCoroutine { cont ->
      setRemoteDescription(object : Sdp() {
        override fun onSetSuccess() { cont.resume(Unit) }
        override fun onSetFailure(p0: String?) { cont.resumeWithException(IllegalStateException(p0)) }
      }, d)
    }
}
