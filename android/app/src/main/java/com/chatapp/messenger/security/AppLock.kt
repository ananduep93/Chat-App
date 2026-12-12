package com.chatapp.messenger.security

import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * App lock: asks for the fingerprint, face or phone screen lock when the app is opened,
 * and again after it has been in the background for [AFTER_MS].
 */
object AppLock {
  private const val FILE = "settings"
  private const val KEY = "appLock"
  const val AFTER_MS = 30_000L

  private val _enabled = MutableStateFlow(false)
  val enabled: StateFlow<Boolean> = _enabled
  private val _locked = MutableStateFlow(false)
  val locked: StateFlow<Boolean> = _locked
  private var backgroundAt = 0L

  fun init(context: Context) {
    _enabled.value = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY, false)
    _locked.value = _enabled.value
  }

  /** True when the phone has a fingerprint, face or screen lock we can use. */
  fun available(context: Context): Boolean =
    BiometricManager.from(context).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

  fun onBackground() { backgroundAt = SystemClock.elapsedRealtime() }

  fun onForeground() {
    if (_enabled.value && backgroundAt > 0 && SystemClock.elapsedRealtime() - backgroundAt > AFTER_MS) _locked.value = true
  }

  /** Turning it on or off both need the user to unlock first. */
  fun setEnabled(activity: FragmentActivity, on: Boolean) {
    if (on && !available(activity)) {
      Toast.makeText(activity, "Set a screen lock or fingerprint on your phone first", Toast.LENGTH_LONG).show()
      return
    }
    authenticate(activity, if (on) "Turn on app lock" else "Turn off app lock") {
      _enabled.value = on
      activity.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
    }
  }

  fun unlock(activity: FragmentActivity) = authenticate(activity, "Unlock Chat App") { _locked.value = false }

  private fun authenticate(activity: FragmentActivity, title: String, onOk: () -> Unit) {
    if (!available(activity)) { _locked.value = false; onOk(); return }
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
      override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onOk()
    })
    prompt.authenticate(
      BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle("Use your fingerprint, face or screen lock")
        .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
        .build()
    )
  }
}
