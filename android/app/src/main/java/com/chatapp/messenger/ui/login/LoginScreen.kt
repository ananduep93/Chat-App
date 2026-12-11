package com.chatapp.messenger.ui.login

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.ui.theme.Brand
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

private val DIAL_CODES = mapOf(
  "IN" to "91", "US" to "1", "CA" to "1", "GB" to "44", "AE" to "971", "SA" to "966", "QA" to "974", "KW" to "965",
  "OM" to "968", "BH" to "973", "AU" to "61", "NZ" to "64", "SG" to "65", "MY" to "60", "DE" to "49", "FR" to "33",
  "IT" to "39", "ES" to "34", "NL" to "31", "IE" to "353", "PK" to "92", "BD" to "880", "LK" to "94", "NP" to "977",
  "PH" to "63", "ID" to "62", "ZA" to "27", "NG" to "234", "KE" to "254", "BR" to "55", "MX" to "52", "JP" to "81",
)

private enum class Step { Phone, Code, Profile }

@Composable
fun LoginScreen(onDone: () -> Unit) {
  val context = LocalContext.current
  val activity = context as Activity
  val scope = rememberCoroutineScope()
  var step by remember { mutableStateOf(if (Repo.auth.currentUser != null) Step.Profile else Step.Phone) }
  var dial by remember { mutableStateOf(DIAL_CODES[ContactBook.countryIso(context)] ?: "") }
  var number by remember { mutableStateOf("") }
  var code by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }
  var busy by remember { mutableStateOf(false) }
  var verificationId by remember { mutableStateOf("") }
  var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
  var resendIn by remember { mutableIntStateOf(0) }
  var name by remember { mutableStateOf("") }
  var photo by remember { mutableStateOf<Uri?>(null) }

  val fullNumber = "+" + dial.filter { it.isDigit() } + number.filter { it.isDigit() }.trimStart('0')

  fun signIn(credential: PhoneAuthCredential) {
    busy = true
    scope.launch {
      try {
        Repo.auth.signInWithCredential(credential).await()
        if (Repo.hasProfile()) onDone() else step = Step.Profile
      } catch (e: FirebaseAuthInvalidCredentialsException) {
        error = "That code is wrong. Check the SMS and try again."
      } catch (e: Exception) {
        error = e.localizedMessage ?: "Sign-in failed"
      } finally {
        busy = false
      }
    }
  }

  fun sendCode(resend: Boolean) {
    error = null
    busy = true
    val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
      override fun onVerificationCompleted(credential: PhoneAuthCredential) = signIn(credential) // instant / auto-read SMS
      override fun onVerificationFailed(e: FirebaseException) {
        busy = false
        error = when (e) {
          is FirebaseAuthInvalidCredentialsException -> "That phone number doesn't look right."
          is FirebaseTooManyRequestsException -> "Too many attempts. Try again later."
          else -> if (e.message.orEmpty().contains("region", ignoreCase = true))
            "SMS to this country isn't turned on yet. The app owner needs to allow it in Firebase (Authentication → Settings → SMS region policy)."
          else if (e.message.orEmpty().contains("not allowed", ignoreCase = true) || e.message.orEmpty().contains("disabled", ignoreCase = true))
            "Phone sign-in isn't turned on yet. The app owner needs to enable it in Firebase (Authentication → Sign-in method → Phone)."
          else e.localizedMessage ?: "Could not send the code"
        }
      }
      override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
        busy = false
        verificationId = id
        resendToken = token
        resendIn = 60
        step = Step.Code
      }
    }
    val builder = PhoneAuthOptions.newBuilder(Repo.auth)
      .setPhoneNumber(fullNumber)
      .setTimeout(60L, TimeUnit.SECONDS)
      .setActivity(activity)
      .setCallbacks(callbacks)
    if (resend) resendToken?.let { builder.setForceResendingToken(it) }
    PhoneAuthProvider.verifyPhoneNumber(builder.build())
  }

  LaunchedEffect(resendIn) { if (resendIn > 0) { delay(1000); resendIn-- } }

  val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { photo = it ?: photo }

  Column(
    Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Spacer(Modifier.height(24.dp))
    when (step) {
      Step.Phone -> {
        Title("Enter your phone number")
        Text(
          "Chat App will send an SMS message to verify your phone number.",
          textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = dial, onValueChange = { dial = it.filter(Char::isDigit).take(4) },
            prefix = { Text("+") }, singleLine = true, modifier = Modifier.width(96.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), label = { Text("Code") },
          )
          Spacer(Modifier.width(12.dp))
          OutlinedTextField(
            value = number, onValueChange = { number = it.filter { c -> c.isDigit() || c == ' ' }.take(18) },
            singleLine = true, modifier = Modifier.weight(1f), label = { Text("Phone number") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          )
        }
        ErrorText(error)
        Spacer(Modifier.height(32.dp))
        PrimaryButton("Next", busy, enabled = dial.isNotBlank() && number.count { it.isDigit() } >= 6) { sendCode(false) }
      }

      Step.Code -> {
        Title("Verifying $fullNumber")
        Text("Enter the 6-digit code we sent by SMS.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        TextButton(onClick = { step = Step.Phone; code = ""; error = null }) { Text("Wrong number?") }
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
          value = code,
          onValueChange = {
            code = it.filter(Char::isDigit).take(6)
            if (code.length == 6 && !busy) signIn(PhoneAuthProvider.getCredential(verificationId, code))
          },
          singleLine = true, label = { Text("6-digit code") },
          textStyle = MaterialTheme.typography.headlineSmall.copy(textAlign = TextAlign.Center, letterSpacing = 8.sp),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          modifier = Modifier.width(220.dp),
        )
        ErrorText(error)
        Spacer(Modifier.height(12.dp))
        TextButton(enabled = resendIn == 0 && !busy, onClick = { sendCode(true) }) {
          Text(if (resendIn > 0) "Resend SMS in ${resendIn}s" else "Resend SMS")
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton("Verify", busy, enabled = code.length == 6) { signIn(PhoneAuthProvider.getCredential(verificationId, code)) }
      }

      Step.Profile -> {
        Title("Profile info")
        Text("Add your name and an optional profile photo.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        Box(
          Modifier.size(120.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
          contentAlignment = Alignment.Center,
        ) {
          if (photo != null) AsyncImage(photo, "Profile photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
          else Icon(Icons.Default.AddAPhoto, "Add photo", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
          value = name, onValueChange = { name = it.take(40) }, singleLine = true,
          label = { Text("Your name") }, modifier = Modifier.fillMaxWidth(),
        )
        ErrorText(error)
        Spacer(Modifier.height(32.dp))
        PrimaryButton("Next", busy, enabled = name.isNotBlank()) {
          busy = true
          scope.launch {
            try {
              Repo.saveProfile(name, null, photo, context)
              onDone()
            } catch (e: Exception) {
              error = e.localizedMessage ?: "Could not save profile"
            } finally {
              busy = false
            }
          }
        }
      }
    }
  }
}

@Composable
private fun Title(text: String) {
  Text(text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Brand, textAlign = TextAlign.Center)
  Spacer(Modifier.height(12.dp))
}

@Composable
private fun ErrorText(error: String?) {
  if (error != null) {
    Spacer(Modifier.height(12.dp))
    Text(error, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
  }
}

@Composable
private fun PrimaryButton(text: String, busy: Boolean, enabled: Boolean, onClick: () -> Unit) {
  Button(onClick = onClick, enabled = enabled && !busy, modifier = Modifier.width(200.dp).height(48.dp)) {
    if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp) else Text(text)
  }
}
