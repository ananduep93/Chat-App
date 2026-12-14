package com.chatapp.messenger.data

import android.content.Context
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Photos, voice notes and documents stored inside Firestore, so the app works on the free
 * Firebase (Spark) plan without Cloud Storage.
 *
 * A file becomes `blobs/{id}` (owner, type, size, chunk count) plus `blobs/{id}/chunks/{n}`,
 * each holding up to 700 KB of bytes (a Firestore document can hold at most 1 MB).
 * Messages refer to a file as "fs://{id}". Downloaded files are kept in the app's cache folder.
 */
object Blobs {
  const val SCHEME = "fs://"
  private const val CHUNK = 700 * 1024
  const val MAX_BYTES = 5 * 1024 * 1024

  private lateinit var app: Context
  private val locks = ConcurrentHashMap<String, Mutex>()

  fun init(context: Context) { app = context.applicationContext }

  internal fun toast(text: String) {
    if (::app.isInitialized) android.widget.Toast.makeText(app, text, android.widget.Toast.LENGTH_LONG).show()
  }

  fun isBlob(ref: String?) = ref?.startsWith(SCHEME) == true
  private fun idOf(ref: String) = ref.removePrefix(SCHEME)
  private fun col() = Repo.db.collection("blobs")
  private fun cacheFile(id: String) = File(File(app.cacheDir, "blobs").apply { mkdirs() }, id)

  /** A file ready to be saved in the same write as the message that uses it. */
  class Staged internal constructor(val ref: String, internal val addTo: (WriteBatch) -> Unit)

  /**
   * Prepares bytes for saving without waiting for the network. Add the result to the message's
   * write with [Staged.addTo], so the message shows at once (with the clock icon) and the other
   * phone gets the message and its file together.
   */
  suspend fun stage(bytes: ByteArray, mime: String, name: String = ""): Staged {
    require(bytes.size <= MAX_BYTES) { "Files up to ${MAX_BYTES / 1024 / 1024} MB can be sent" }
    val doc = col().document()
    val count = maxOf(1, (bytes.size + CHUNK - 1) / CHUNK)
    // Keep a local copy so the sender sees the file at once and never downloads it.
    withContext(Dispatchers.IO) { cacheFile(doc.id).writeBytes(bytes) }
    return Staged(SCHEME + doc.id) { batch ->
      batch.set(
        doc,
        mapOf(
          "owner" to Repo.uid, "mime" to mime, "name" to name.take(200), "size" to bytes.size,
          "chunks" to count, "createdAt" to FieldValue.serverTimestamp(),
        ),
      )
      for (i in 0 until count) {
        val part = bytes.copyOfRange(i * CHUNK, minOf(bytes.size, (i + 1) * CHUNK))
        batch.set(doc.collection("chunks").document(i.toString()), mapOf("data" to Blob.fromBytes(part)))
      }
    }
  }

  /** Saves bytes to the database, waits for the server, and returns a reference like "fs://abc123". */
  suspend fun put(bytes: ByteArray, mime: String, name: String = ""): String {
    val staged = stage(bytes, mime, name)
    val batch = Repo.db.batch()
    staged.addTo(batch)
    batch.commit().await()
    return staged.ref
  }

  /** Returns the file on this phone, downloading it from the database the first time. */
  suspend fun file(ref: String): File {
    val id = idOf(ref)
    val target = cacheFile(id)
    if (target.exists() && target.length() > 0) return target
    return locks.getOrPut(id) { Mutex() }.withLock {
      if (target.exists() && target.length() > 0) return@withLock target
      val meta = col().document(id).get().await()
      require(meta.exists()) { "This file is no longer available" }
      val count = (meta.getLong("chunks") ?: 1L).toInt()
      val parts = coroutineScope {
        (0 until count).map { i ->
          async { col().document(id).collection("chunks").document(i.toString()).get().await().getBlob("data")?.toBytes() ?: ByteArray(0) }
        }.awaitAll()
      }
      withContext(Dispatchers.IO) {
        val tmp = File(target.parentFile, "$id.part")
        tmp.outputStream().use { out -> parts.forEach { out.write(it) } }
        tmp.renameTo(target)
      }
      target
    }
  }

  /**
   * Downloads a file into memory and leaves no copy on this phone (used for view-once photos, so
   * the photo isn't kept in the app's cache after it was seen).
   */
  suspend fun readOnce(ref: String): ByteArray {
    val f = file(ref)
    return withContext(Dispatchers.IO) {
      try { f.readBytes() } finally { runCatching { f.delete() } }
    }
  }

  private val mainScope = kotlinx.coroutines.MainScope()

  /** Downloads a document if needed and opens it in another app (PDF viewer, Word, …). */
  fun open(context: Context, ref: String, fileName: String, mime: String) {
    mainScope.launch {
      try {
        val uri = if (isBlob(ref)) {
          val src = file(ref)
          val dir = File(app.cacheDir, "docs").apply { mkdirs() }
          val safe = fileName.ifBlank { "document" }.replace(Regex("[\\\\/:*?\"<>|]"), "_")
          val out = File(dir, safe)
          withContext(Dispatchers.IO) { src.copyTo(out, overwrite = true) }
          androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", out)
        } else android.net.Uri.parse(ref)
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW)
          .setDataAndType(uri, mime.ifBlank { "*/*" })
          .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(android.content.Intent.createChooser(intent, fileName).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
      } catch (e: Exception) {
        android.widget.Toast.makeText(context, e.localizedMessage ?: "Couldn't open the file", android.widget.Toast.LENGTH_LONG).show()
      }
    }
  }

  /** Deletes a file I uploaded (used when a status is deleted). */
  fun delete(ref: String) {
    if (!isBlob(ref)) return
    val id = idOf(ref)
    val doc = col().document(id)
    doc.get().addOnSuccessListener { meta ->
      if (meta.getString("owner") != Repo.uid) return@addOnSuccessListener
      val count = (meta.getLong("chunks") ?: 1L).toInt()
      val batch = Repo.db.batch()
      for (i in 0 until count) batch.delete(doc.collection("chunks").document(i.toString()))
      batch.delete(doc)
      batch.commit()
    }
    runCatching { cacheFile(id).delete() }
  }
}

/** Lets Coil's AsyncImage show "fs://…" images straight from the database. */
class BlobFetcher(private val ref: String) : Fetcher {
  override suspend fun fetch(): FetchResult {
    val f = Blobs.file(ref)
    return SourceFetchResult(ImageSource(f.toOkioPath(), FileSystem.SYSTEM), null, DataSource.DISK)
  }

  class Factory : Fetcher.Factory<coil3.Uri> {
    override fun create(data: coil3.Uri, options: Options, imageLoader: ImageLoader): Fetcher? =
      if (data.scheme == "fs") BlobFetcher(data.toString()) else null
  }
}
