package com.chatapp.messenger.ui.chat

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.chatapp.messenger.data.Stickers
import com.chatapp.messenger.ui.theme.Brand
import com.chatapp.messenger.ui.theme.LocalChatColors
import kotlinx.coroutines.launch
import java.io.File

/** The panel under the message box: emoji in one tab, stickers in the other. */
@Composable
fun EmojiStickerPanel(onEmoji: (String) -> Unit, onSticker: (Uri) -> Unit) {
  var tab by rememberSaveable { mutableIntStateOf(0) }
  Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
    TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface, contentColor = Brand) {
      Tab(tab == 0, { tab = 0 }, text = { Text("Emoji") })
      Tab(tab == 1, { tab = 1 }, text = { Text("Stickers") })
    }
    if (tab == 0) EmojiPanel(onEmoji) else StickerTray(onSticker)
  }
}

private sealed interface TrayItem {
  data class Header(val title: String) : TrayItem
  data class Saved(val file: File) : TrayItem
  data class Folder(val sticker: Stickers.FolderSticker) : TrayItem
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickerTray(onSticker: (Uri) -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val muted = LocalChatColors.current.muted
  val saved by Stickers.saved.collectAsState()
  var linked by remember { mutableStateOf(Stickers.linkedFolder(context)) }
  var folder by remember { mutableStateOf<List<Stickers.FolderSticker>>(emptyList()) }
  var loading by remember { mutableStateOf(false) }
  var reload by remember { mutableIntStateOf(0) }
  var removeFile by remember { mutableStateOf<File?>(null) }
  var askUnlink by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) { Stickers.refresh(context) }
  LaunchedEffect(linked, reload) {
    if (linked == null) { folder = emptyList(); return@LaunchedEffect }
    loading = true
    folder = Stickers.listFolder(context)
    loading = false
  }

  val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
    if (tree != null) {
      Stickers.linkFolder(context, tree)
      linked = Stickers.linkedFolder(context)
      if (linked == null) Toast.makeText(context, "Couldn't open that folder", Toast.LENGTH_LONG).show()
    }
  }
  val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
    if (uris.isEmpty()) return@rememberLauncherForActivityResult
    scope.launch {
      var added = 0
      for (u in uris) runCatching {
        val prepared = Stickers.prepare(Stickers.read(context, u))
        Stickers.save(context, prepared.bytes, prepared.mime)
        added++
      }
      Toast.makeText(context, if (added == 0) "Those files can't be used as stickers" else "Added $added sticker${if (added == 1) "" else "s"}", Toast.LENGTH_SHORT).show()
    }
  }

  val items = buildList {
    if (saved.isNotEmpty()) { add(TrayItem.Header("Saved and recent")); saved.forEach { add(TrayItem.Saved(it)) } }
    if (folder.isNotEmpty()) { add(TrayItem.Header("From WhatsApp")); folder.forEach { add(TrayItem.Folder(it)) } }
  }

  Column(Modifier.fillMaxWidth().height(300.dp)) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      if (linked == null) {
        TextButton({ pickFolder.launch(Stickers.whatsAppFolderHint) }) { Text("Show my WhatsApp stickers") }
      } else {
        TextButton({ askUnlink = true }) { Text("WhatsApp folder linked", color = muted, fontSize = 13.sp) }
        IconButton({ reload++ }) { Icon(Icons.Default.Refresh, "Reload WhatsApp stickers", tint = muted) }
      }
      Spacer(Modifier.weight(1f))
      IconButton({ pickFiles.launch(arrayOf("image/webp", "image/png", "image/gif")) }) {
        Icon(Icons.Default.Add, "Add stickers from files", tint = muted)
      }
    }
    if (items.isEmpty()) {
      Box(Modifier.fillMaxWidth().weight(1f).padding(20.dp), contentAlignment = Alignment.Center) {
        Text(
          if (loading) "Loading stickers…"
          else if (linked != null) "No stickers found in that folder. Pick the \"WhatsApp Stickers\" folder, or tap + to add sticker files."
          else "Tap \"Show my WhatsApp stickers\" and choose the \"WhatsApp Stickers\" folder, then tap Use this folder. " +
            "You can also share a sticker to Chat App, or tap + to add sticker files.",
          color = muted, fontSize = 13.5.sp,
        )
      }
    } else LazyVerticalGrid(
      columns = GridCells.Adaptive(76.dp),
      modifier = Modifier.fillMaxWidth().weight(1f),
      contentPadding = PaddingValues(6.dp),
    ) {
      items(items, span = { if (it is TrayItem.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1) }) { item ->
        when (item) {
          is TrayItem.Header -> Text(
            item.title, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = muted,
            modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 4.dp),
          )
          is TrayItem.Saved -> StickerCell(item.file, onClick = { onSticker(Uri.fromFile(item.file)) }, onLongClick = { removeFile = item.file })
          is TrayItem.Folder -> StickerCell(item.sticker.uri, onClick = { onSticker(item.sticker.uri) }, onLongClick = null)
        }
      }
    }
  }

  removeFile?.let { f ->
    AlertDialog(
      onDismissRequest = { removeFile = null },
      title = { Text("Remove this sticker from your tray?") },
      confirmButton = { TextButton({ Stickers.remove(context, f); removeFile = null }) { Text("Remove") } },
      dismissButton = { TextButton({ removeFile = null }) { Text("Cancel") } },
    )
  }
  if (askUnlink) AlertDialog(
    onDismissRequest = { askUnlink = false },
    title = { Text("Stop showing WhatsApp stickers?") },
    text = { Text("Chat App will stop reading the WhatsApp Stickers folder. Your saved stickers stay.") },
    confirmButton = { TextButton({ Stickers.unlinkFolder(context); linked = null; askUnlink = false }) { Text("Stop") } },
    dismissButton = { TextButton({ askUnlink = false }) { Text("Cancel") } },
  )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StickerCell(model: Any, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
  Box(
    Modifier.padding(4.dp).size(72.dp).clip(RoundedCornerShape(10.dp))
      .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    contentAlignment = Alignment.Center,
  ) {
    AsyncImage(model, "Sticker", contentScale = ContentScale.Fit, modifier = Modifier.size(68.dp))
  }
}
