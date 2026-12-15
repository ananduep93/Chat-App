package com.chatapp.messenger.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

/**
 * Stickers: small images (usually WebP, still or animated) sent without a bubble.
 *
 * WhatsApp doesn't let other apps read its sticker library, but it keeps every sticker you have
 * sent, received or saved as a .webp file in
 * "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers". The user can give Chat App
 * access to that folder once (Android's folder picker), and the sticker tray then lists them.
 * Stickers shared into the app (share sheet) and stickers sent from the tray are also kept in a
 * "saved" folder inside the app, so they can be sent again.
 */
object Stickers {
  /** Largest sticker file we send. WhatsApp's own limit is 500 KB for animated stickers. */
  const val MAX_BYTES = 1024 * 1024
  private const val MAX_SAVED = 300
  private const val PREFS = "stickers"
  private const val KEY_TREE = "whatsappTree"

  /** Folder WhatsApp keeps its stickers in, as a starting point for the folder picker. */
  val whatsAppFolderHint: Uri = DocumentsContract.buildDocumentUri(
    "com.android.externalstorage.documents",
    "primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Stickers",
  )

  data class Prepared(val bytes: ByteArray, val mime: String, val animated: Boolean)

  // ---------- file type checks ----------

  private fun ByteArray.ascii(at: Int, len: Int) =
    if (size >= at + len) String(this, at, len, Charsets.US_ASCII) else ""

  fun isWebp(b: ByteArray) = b.ascii(0, 4) == "RIFF" && b.ascii(8, 4) == "WEBP"
  fun isGif(b: ByteArray) = b.ascii(0, 4) == "GIF8"
  fun isPng(b: ByteArray) = b.size > 8 && b[0] == 0x89.toByte() && b.ascii(1, 3) == "PNG"

  /** An animated WebP has a VP8X header with the animation flag, followed by ANIM/ANMF chunks. */
  fun isAnimatedWebp(b: ByteArray): Boolean {
    if (!isWebp(b)) return false
    if (b.ascii(12, 4) == "VP8X" && b.size > 20 && (b[20].toInt() and 0x02) != 0) return true
    // Fallback: look for an ANIM chunk near the start.
    val head = b.ascii(12, minOf(b.size - 12, 200).coerceAtLeast(0))
    return head.contains("ANIM")
  }

  fun mimeOf(b: ByteArray): String? = when {
    isWebp(b) -> "image/webp"
    isGif(b) -> "image/gif"
    isPng(b) -> "image/png"
    b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() -> "image/jpeg"
    else -> null
  }

  /** True if a file shared into the app looks like a sticker (WebP, as WhatsApp uses). */
  fun looksLikeSticker(context: Context, uri: Uri): Boolean {
    val type = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty().lowercase()
    if (type.contains("webp")) return true
    val name = runCatching { Media.fileInfo(context, uri).name }.getOrDefault("").lowercase()
    return name.endsWith(".webp")
  }

  // ---------- preparing a sticker to send ----------

  suspend fun read(context: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
    context.contentResolver.openInputStream(uri)?.use { input ->
      // Read at most a little over the limit, so a huge file doesn't fill the memory.
      val out = ByteArrayOutputStream()
      val buf = ByteArray(64 * 1024)
      var total = 0
      while (true) {
        val n = input.read(buf)
        if (n < 0) break
        total += n
        require(total <= 8 * MAX_BYTES) { "This file is too big to be a sticker" }
        out.write(buf, 0, n)
      }
      out.toByteArray()
    } ?: error("Couldn't read the sticker")
  }

  /**
   * Checks the bytes and makes them ready to send. Still images that are too big are shrunk to
   * 512 px WebP (keeping transparency). Animated stickers are sent as they are, up to 1 MB.
   */
  suspend fun prepare(bytes: ByteArray): Prepared = withContext(Dispatchers.Default) {
    val mime = mimeOf(bytes) ?: error("This file isn't a picture, so it can't be sent as a sticker")
    val animated = isAnimatedWebp(bytes) || (isGif(bytes) && gifFrames(bytes) > 1)
    if (bytes.size <= MAX_BYTES) return@withContext Prepared(bytes, mime, animated)
    require(!animated) { "This animated sticker is over 1 MB, which is too big to send" }
    Prepared(shrink(bytes), "image/webp", false)
  }

  private fun gifFrames(b: ByteArray): Int {
    // Counts image descriptors roughly; enough to tell one frame from many.
    var count = 0
    for (i in 0 until b.size - 1) if (b[i] == 0x21.toByte() && b[i + 1] == 0xF9.toByte()) { count++; if (count > 1) break }
    return count
  }

  private fun shrink(bytes: ByteArray): ByteArray {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 512) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
      ?: error("Couldn't read this picture")
    val scale = 512f / maxOf(decoded.width, decoded.height)
    val bmp = if (scale < 1f) Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1), true) else decoded
    return ByteArrayOutputStream().use { out ->
      val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
      bmp.compress(format, 80, out)
      out.toByteArray()
    }.also { require(it.size <= MAX_BYTES) { "This sticker is too big to send" } }
  }

  // ---------- saved stickers (inside the app) ----------

  private val _saved = MutableStateFlow<List<File>>(emptyList())
  /** Saved stickers, most recently used first. */
  val saved: StateFlow<List<File>> = _saved

  private fun dir(context: Context) = File(context.filesDir, "stickers").apply { mkdirs() }

  fun refresh(context: Context) {
    _saved.value = (dir(context).listFiles()?.filter { it.isFile && it.length() > 0 } ?: emptyList())
      .sortedByDescending { it.lastModified() }
  }

  private fun extOf(mime: String) = when (mime) {
    "image/gif" -> "gif"; "image/png" -> "png"; "image/jpeg" -> "jpg"; else -> "webp"
  }

  /** Keeps a copy of a sticker so it shows first in the tray. Same sticker twice is kept once. */
  suspend fun save(context: Context, bytes: ByteArray, mime: String) = withContext(Dispatchers.IO) {
    val hash = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }
    val f = File(dir(context), "$hash.${extOf(mime)}")
    if (f.exists()) f.setLastModified(System.currentTimeMillis()) else f.writeBytes(bytes)
    // Keep the tray to a sensible size.
    dir(context).listFiles()?.sortedByDescending { it.lastModified() }?.drop(MAX_SAVED)?.forEach { it.delete() }
    refresh(context)
  }

  fun remove(context: Context, file: File) {
    if (file.parentFile?.canonicalPath == dir(context).canonicalPath) file.delete()
    refresh(context)
  }

  // ---------- WhatsApp's sticker folder ----------

  data class FolderSticker(val uri: Uri, val name: String, val modified: Long)

  private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  /** The folder the user picked, if the app still has permission to read it. */
  fun linkedFolder(context: Context): Uri? {
    val tree = prefs(context).getString(KEY_TREE, null)?.let(Uri::parse) ?: return null
    val ok = context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isReadPermission }
    return if (ok) tree else null
  }

  fun linkFolder(context: Context, tree: Uri) {
    runCatching {
      context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    prefs(context).edit().putString(KEY_TREE, tree.toString()).apply()
  }

  fun unlinkFolder(context: Context) {
    val tree = prefs(context).getString(KEY_TREE, null)?.let(Uri::parse)
    if (tree != null) runCatching { context.contentResolver.releasePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    prefs(context).edit().remove(KEY_TREE).apply()
  }

  /** Lists the sticker files in the linked folder, newest first. */
  suspend fun listFolder(context: Context, limit: Int = 400): List<FolderSticker> = withContext(Dispatchers.IO) {
    val tree = linkedFolder(context) ?: return@withContext emptyList()
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    val out = mutableListOf<FolderSticker>()
    runCatching {
      context.contentResolver.query(
        children,
        arrayOf(
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
          DocumentsContract.Document.COLUMN_MIME_TYPE,
          DocumentsContract.Document.COLUMN_LAST_MODIFIED,
          DocumentsContract.Document.COLUMN_SIZE,
        ),
        null, null, null,
      )?.use { c ->
        while (c.moveToNext()) {
          val name = c.getString(1).orEmpty()
          val mime = c.getString(2).orEmpty()
          val size = if (c.isNull(4)) 0L else c.getLong(4)
          val isImage = name.lowercase().endsWith(".webp") || mime == "image/webp"
          if (!isImage || size <= 0 || size > MAX_BYTES) continue
          out += FolderSticker(DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)), name, if (c.isNull(3)) 0 else c.getLong(3))
        }
      }
    }
    out.sortedByDescending { it.modified }.take(limit)
  }
}
