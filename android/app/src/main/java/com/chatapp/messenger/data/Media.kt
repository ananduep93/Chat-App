package com.chatapp.messenger.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.location.Location
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.max

object Media {
  data class FileInfo(val name: String, val size: Long, val mime: String)

  /** Decodes, rotates (EXIF), scales down to [maxSide] and re-encodes as JPEG. */
  suspend fun compressImage(context: Context, uri: Uri, maxSide: Int): ByteArray = withContext(Dispatchers.IO) {
    val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
      ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
        val s = info.size
        val scale = maxSide.toFloat() / max(s.width, s.height)
        if (scale < 1f) decoder.setTargetSize((s.width * scale).toInt(), (s.height * scale).toInt())
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
      }
    } else {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
      var sample = 1
      while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
      val opts = BitmapFactory.Options().apply { inSampleSize = sample }
      context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        ?: error("Could not read image")
    }
    ByteArrayOutputStream().use { out ->
      bitmap.compress(Bitmap.CompressFormat.JPEG, 75, out)
      out.toByteArray()
    }
  }

  fun fileInfo(context: Context, uri: Uri): FileInfo {
    var name = "file"
    var size = 0L
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
      if (c.moveToFirst()) {
        name = c.getString(0) ?: name
        size = if (c.isNull(1)) 0 else c.getLong(1)
      }
    }
    val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
    return FileInfo(name.replace("/", "_"), size, mime)
  }

  @SuppressLint("MissingPermission")
  suspend fun currentLocation(context: Context): Location? {
    val lm = ContextCompat.getSystemService(context, LocationManager::class.java) ?: return null
    val provider = when {
      lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
      lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
      else -> return null
    }
    val fresh = suspendCancellableCoroutine { cont ->
      val signal = CancellationSignal()
      cont.invokeOnCancellation { signal.cancel() }
      LocationManagerCompat.getCurrentLocation(lm, provider, signal, ContextCompat.getMainExecutor(context)) { loc ->
        if (cont.isActive) cont.resume(loc)
      }
    }
    return fresh ?: lm.getLastKnownLocation(provider)
  }
}

/** Records voice notes as AAC in an .m4a file. */
class VoiceRecorder(private val context: Context) {
  private var recorder: MediaRecorder? = null
  private var file: File? = null
  private var startedAt = 0L

  fun start(): Boolean = runCatching {
    val f = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
    val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
    r.setAudioSource(MediaRecorder.AudioSource.MIC)
    r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
    r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
    // Speech quality; about 240 KB per minute, so voice notes stay small in the database.
    r.setAudioEncodingBitRate(32_000)
    r.setAudioSamplingRate(22_050)
    r.setMaxDuration(15 * 60_000)
    r.setOutputFile(f.absolutePath)
    r.prepare()
    r.start()
    recorder = r; file = f; startedAt = System.currentTimeMillis()
    true
  }.getOrElse { release(); false }

  fun elapsedMs() = if (recorder != null) System.currentTimeMillis() - startedAt else 0

  /** Returns the file and its duration, or null if too short / failed. */
  fun stop(): Pair<File, Long>? {
    val r = recorder ?: return null
    val duration = elapsedMs()
    val ok = runCatching { r.stop() }.isSuccess
    release()
    val f = file
    return if (ok && f != null && duration >= 800) f to duration else { f?.delete(); null }
  }

  fun cancel() {
    runCatching { recorder?.stop() }
    release()
    file?.delete()
  }

  private fun release() {
    runCatching { recorder?.release() }
    recorder = null
  }
}

/** Plays one voice note at a time and exposes progress to the UI. */
object VoicePlayer {
  data class State(val url: String = "", val playing: Boolean = false, val positionMs: Int = 0, val durationMs: Int = 0)

  private val _state = MutableStateFlow(State())
  val state: StateFlow<State> = _state
  private var player: MediaPlayer? = null
  private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main + kotlinx.coroutines.SupervisorJob())
  private val handler = android.os.Handler(android.os.Looper.getMainLooper())
  private val ticker = object : Runnable {
    override fun run() {
      val p = player ?: return
      runCatching { _state.value = _state.value.copy(positionMs = p.currentPosition, durationMs = p.duration) }
      if (_state.value.playing) handler.postDelayed(this, 200)
    }
  }

  fun toggle(url: String) {
    val s = _state.value
    val p = player
    if (s.url == url && p != null) {
      if (s.playing) { p.pause(); _state.value = s.copy(playing = false) }
      else { p.start(); _state.value = s.copy(playing = true); handler.post(ticker) }
      return
    }
    stop()
    val mp = MediaPlayer()
    player = mp
    _state.value = State(url = url, playing = false)
    mp.setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
    mp.setOnPreparedListener { it.start(); _state.value = State(url, true, 0, it.duration); handler.post(ticker) }
    mp.setOnCompletionListener { _state.value = State(); it.release(); if (player === it) player = null }
    mp.setOnErrorListener { m, _, _ -> _state.value = State(); m.release(); if (player === m) player = null; true }
    if (Blobs.isBlob(url)) {
      // Stored in the database: fetch the file first, then play it.
      scope.launch {
        val f = runCatching { Blobs.file(url) }.getOrNull()
        if (player !== mp) return@launch
        if (f == null) { stop(); return@launch }
        runCatching { mp.setDataSource(f.absolutePath); mp.prepareAsync() }.onFailure { stop() }
      }
    } else {
      mp.setDataSource(url)
      mp.prepareAsync()
    }
  }

  fun stop() {
    handler.removeCallbacks(ticker)
    runCatching { player?.release() }
    player = null
    _state.value = State()
  }
}
