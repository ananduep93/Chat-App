package com.chatapp.messenger.data

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContract
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Makes videos small enough to send. Files are stored inside Firestore (see [Blobs]), which allows
 * [Blobs.MAX_BYTES] per file, so a phone camera clip (often 15–20 MB for 10 seconds) is
 * re-encoded to H.264/AAC MP4 at a lower resolution and bitrate that fits, like WhatsApp does.
 */
@OptIn(UnstableApi::class)
object VideoCompress {
  /** Size to aim for, with room under [Blobs.MAX_BYTES] because encoders don't hit a bitrate exactly. */
  private const val TARGET_BYTES = 4_300_000L
  private const val AUDIO_BPS = 128_000
  private const val MIN_VIDEO_BPS = 220_000
  private const val MAX_VIDEO_BPS = 2_000_000

  /** Longest clip the camera records for a chat. */
  const val CAMERA_SECONDS = 60

  private val lock = Mutex()
  private val _progress = MutableStateFlow<Int?>(null)
  /** 0–100 while a video is being made smaller, else null. */
  val progress: StateFlow<Int?> = _progress

  /** Length and on-screen size (rotation applied) of a video. */
  data class Probe(val durationMs: Long, val width: Int, val height: Int)

  fun probe(context: Context, uri: Uri): Probe {
    val r = MediaMetadataRetriever()
    return try {
      r.setDataSource(context, uri)
      fun num(key: Int) = r.extractMetadata(key)?.toLongOrNull() ?: 0L
      val w = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
      val h = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
      val rotated = num(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION).toInt() % 180 != 0
      Probe(num(MediaMetadataRetriever.METADATA_KEY_DURATION), if (rotated) h else w, if (rotated) w else h)
    } catch (_: Exception) {
      Probe(0, 0, 0)
    } finally {
      runCatching { r.release() }
    }
  }

  /**
   * Returns the video as MP4 bytes of at most [Blobs.MAX_BYTES]. Throws with a message the user
   * can read when the clip is too long or the phone can't convert it.
   */
  suspend fun shrink(context: Context, uri: Uri, probe: Probe): ByteArray = lock.withLock {
    val seconds = (probe.durationMs / 1000.0).coerceAtLeast(1.0)
    val videoBps = ((TARGET_BYTES * 8 / seconds) - AUDIO_BPS).toInt().coerceAtMost(MAX_VIDEO_BPS)
    require(videoBps >= MIN_VIDEO_BPS) { "Videos up to about 1½ minutes can be sent. Try a shorter clip." }
    val shortSide = when {
      videoBps >= 1_400_000 -> 720
      videoBps >= 600_000 -> 480
      else -> 360
    }
    val dir = File(context.cacheDir, "video_tmp").apply { mkdirs() }
    val out = File(dir, "v_${System.currentTimeMillis()}.mp4")
    try {
      encode(context, uri, out, probe, shortSide, videoBps)
      // Encoders can overshoot; one smaller try before giving up.
      if (out.length() > Blobs.MAX_BYTES) encode(context, uri, out, probe, 360, (videoBps * 0.55).toInt().coerceAtLeast(150_000))
      require(out.length() in 1..Blobs.MAX_BYTES.toLong()) { "This video is too big to send. Try a shorter clip." }
      withContext(Dispatchers.IO) { out.readBytes() }
    } finally {
      _progress.value = null
      runCatching { out.delete() }
    }
  }

  private suspend fun encode(context: Context, uri: Uri, out: File, probe: Probe, shortSide: Int, videoBps: Int) {
    out.delete()
    coroutineScope {
      val app = context.applicationContext
      val main = Handler(Looper.getMainLooper())
      var transformer: Transformer? = null
      val poll = launch(Dispatchers.Main) {
        val holder = ProgressHolder()
        while (true) {
          val t = transformer
          if (t != null && t.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) _progress.value = holder.progress
          delay(300)
        }
      }
      try {
        withContext(Dispatchers.Main) {
          suspendCancellableCoroutine { cont ->
            val encoders = DefaultEncoderFactory.Builder(app)
              .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(videoBps).build())
              .build()
            val t = Transformer.Builder(app)
              .setVideoMimeType(MimeTypes.VIDEO_H264)
              .setAudioMimeType(MimeTypes.AUDIO_AAC)
              .setEncoderFactory(encoders)
              .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                  if (cont.isActive) cont.resume(Unit)
                }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                  if (cont.isActive) cont.resumeWithException(IllegalStateException("Couldn't prepare this video on your phone", exportException))
                }
              })
              .build()
            transformer = t
            // Scale down so the short side is at most [shortSide]; never scale up.
            val effects = mutableListOf<Effect>()
            val small = minOf(probe.width, probe.height)
            if (small > shortSide) {
              val h = if (probe.height <= probe.width) shortSide else (shortSide.toLong() * probe.height / probe.width).toInt()
              effects += Presentation.createForHeight(h and 1.inv())
            }
            val item = EditedMediaItem.Builder(MediaItem.fromUri(uri))
              .setEffects(Effects(emptyList(), effects))
              .build()
            _progress.value = 0
            t.start(item, out.absolutePath)
            cont.invokeOnCancellation { main.post { runCatching { t.cancel() } } }
          }
        }
      } finally {
        poll.cancel()
      }
    }
  }
}

/**
 * Opens the phone's camera app in video mode and saves the clip to [Uri] (the input).
 * Returns true when a clip was recorded; some camera apps also return the clip's own address.
 */
class RecordVideo(private val maxSeconds: Int = VideoCompress.CAMERA_SECONDS) :
  ActivityResultContract<Uri, RecordVideo.Result>() {
  data class Result(val ok: Boolean, val returned: Uri?)

  override fun createIntent(context: Context, input: Uri): Intent =
    Intent(MediaStore.ACTION_VIDEO_CAPTURE)
      .putExtra(MediaStore.EXTRA_OUTPUT, input)
      .putExtra(MediaStore.EXTRA_DURATION_LIMIT, maxSeconds)
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)

  override fun parseResult(resultCode: Int, intent: Intent?): Result =
    Result(resultCode == android.app.Activity.RESULT_OK, intent?.data)
}
