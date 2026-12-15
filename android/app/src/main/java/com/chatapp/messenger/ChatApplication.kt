package com.chatapp.messenger

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.chatapp.messenger.data.Prefs
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.data.Session
import androidx.lifecycle.lifecycleScope
import com.chatapp.messenger.push.Notifications
import com.google.firebase.FirebaseApp

class ChatApplication : Application(), coil3.SingletonImageLoader.Factory {
  // Images saved in the database ("fs://…") are loaded by BlobFetcher.
  override fun newImageLoader(context: coil3.PlatformContext): coil3.ImageLoader =
    coil3.ImageLoader.Builder(context).components {
      add(com.chatapp.messenger.data.BlobFetcher.Factory())
      // Animated stickers: Android's own decoder plays animated WebP and GIF on Android 9+;
      // older phones get GIF animation and the first frame of animated WebP.
      if (android.os.Build.VERSION.SDK_INT >= 28) add(coil3.gif.AnimatedImageDecoder.Factory())
      else add(coil3.gif.GifDecoder.Factory())
    }.build()

  private val handler = android.os.Handler(android.os.Looper.getMainLooper())
  private val heartbeat = object : Runnable {
    override fun run() {
      Repo.setOnline(true)
      handler.postDelayed(this, 60_000)
    }
  }

  override fun onCreate() {
    super.onCreate()
    // Returns null (instead of crashing) when google-services.json was not added at build time.
    FirebaseApp.initializeApp(this)
    Prefs.init(this)
    com.chatapp.messenger.data.LocalStore.init(this)
    com.chatapp.messenger.data.Broadcasts.init(this)
    com.chatapp.messenger.security.AppLock.init(this)
    com.chatapp.messenger.data.Blobs.init(this)
    com.chatapp.messenger.push.NotifyPrefs.init(this)
    Notifications.createChannels(this)
    if (!Repo.isConfigured(this)) return

    // Online / last seen: online while the app is in the foreground, with a heartbeat.
    ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
      override fun onStart(owner: LifecycleOwner) {
        if (Repo.uid.isEmpty()) return
        handler.post(heartbeat)
        // Back from the background: listen to the database again.
        if (Session.paused) Session.start(owner.lifecycleScope, this@ChatApplication)
      }
      override fun onStop(owner: LifecycleOwner) {
        handler.removeCallbacks(heartbeat)
        Repo.setOnline(false)
        // Leaving the app: stop the live connection so the app doesn't keep running in the
        // background. New messages then arrive as push notifications. Only the optional
        // "Stay connected in background" setting keeps the connection open.
        if (!Prefs.backgroundConnection(this@ChatApplication)) Session.pause()
      }
    })
  }
}
