package com.chatapp.messenger

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.chatapp.messenger.data.Prefs
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.push.Notifications
import com.google.firebase.FirebaseApp

class ChatApplication : Application(), coil3.SingletonImageLoader.Factory {
  // Images saved in the database ("fs://…") are loaded by BlobFetcher.
  override fun newImageLoader(context: coil3.PlatformContext): coil3.ImageLoader =
    coil3.ImageLoader.Builder(context).components { add(com.chatapp.messenger.data.BlobFetcher.Factory()) }.build()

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
    com.chatapp.messenger.data.Blobs.init(this)
    Notifications.createChannels(this)
    if (!Repo.isConfigured(this)) return

    // Online / last seen: online while the app is in the foreground, with a heartbeat.
    ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
      override fun onStart(owner: LifecycleOwner) {
        if (Repo.uid.isNotEmpty()) handler.post(heartbeat)
      }
      override fun onStop(owner: LifecycleOwner) {
        handler.removeCallbacks(heartbeat)
        Repo.setOnline(false)
      }
    })
  }
}
