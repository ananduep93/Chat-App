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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import coil3.compose.AsyncImage
import com.chatapp.messenger.data.ContactBook
import com.chatapp.messenger.data.Repo
import com.chatapp.messenger.ui.theme.Brand
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private val DIAL_CODES = mapOf(
  "IN" to "91", "US" to "1", "CA" to "1", "GB" to "44", "AE" to "971", "SA" to "966", "QA" to "974", "KW" to "965",
  "OM" to "968", "BH" to "973", "AU" to "61", "NZ" to "64", "SG" to "65", "MY" to "60", "DE" to "49", "FR" to "33",
  "IT" to "39", "ES" to "34", "NL" to "31", "IE" to "353", "PK" to "92", "BD" to "880", "LK" to "94", "NP" to "977",
  "PH" to "63", "ID" to "62", "ZA" to "27", "NG" to "234", "KE" to "254", "BR" to "55", "MX" to "52", "JP" to "81",
)

private enum class Step { SignIn, Profile }

/**
 * The OAuth "Web client" ID that Firebase creates when Google sign-in is turned on.
 * The google-services plugin copies it from google-services.json into a string resource
 * called default_web_client_id. We look it up by name so the app still builds before that
 * file exists (the resource is only generated once google-services.json is in android/app/).
 */
private fun webClientId(context: android.content.Context): String? {
  val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
  return if (id == 0) null else context.getString(id).ifBlank { null }
}

/** The signed-in user's profile document, users/{uid}. */
private fun myDoc() = FirebaseFirestore.getInstance().collection("users").document(Repo.auth.currentUser!!.uid)

@Composable
fun LoginScreen(onDone: () -> Unit) {
  val context = LocalContext.current
  val activity = context as Activity
  val scope = rememberCoroutineScope()
  var step by remember { mutableStateOf(if (Repo.auth.currentUser != null) Step.Profile else Step.SignIn) }
  var dial by remember { mutableStateOf(DIAL_CODES[ContactBook.countryIso(context)] ?: "") }
  var number by remember { mutableStateOf("") }
  var error by remember { mutableStateOf<String?>(null) }
  var busy by remember { mutableStateOf(false) }
  var name by remember { mutableStateOf("") }
  var photo by remember { mutableStateOf<Uri?>(null) }

  // Phone number in international format, e.g. +918075480258. Friends' phones match their
  // saved contacts against this, so it must look the same as the numbers in an address book.
  val fullNumber = "+" + dial.filter { it.isDigit() } + number.filter { it.isDigit() }.trimStart('0')

  // Fill in what we already know (an old profile, or the name on the Google account).
  LaunchedEffect(step) {
    if (step != Step.Profile) return@LaunchedEffect
    val user = Repo.auth.currentUser ?: return@LaunchedEffect
    runCatching { myDoc().get().await() }.getOrNull()?.let { doc ->
      if (name.isBlank()) name = doc.getString("name").orEmpty()
      val saved = doc.getString("phone").orEmpty()
      if (number.isBlank() && saved.startsWith("+" + dial) && dial.isNotEmpty()) number = saved.removePrefix("+" + dial)
    }
    if (name.isBlank()) name = user.displayName.orEmpty().take(40)
  }

  /** After Firebase sign-in: go straight in if the profile is complete, otherwise ask for it. */
  suspend fun afterSignIn() {
    val doc = runCatching { myDoc().get().await() }.getOrNull()
    val complete = doc != null && doc.exists() && !doc.getString("name").isNullOrBlank() && !doc.getString("phone").isNullOrBlank()
    if (complete && Repo.hasProfile()) onDone() else step = Step.Profile
  }

  fun signInWithGoogle() {
    error = null
    val clientId = webClientId(context)
    if (clientId == null) {
      error = "Google sign-in isn't set up yet. The app owner needs to turn it on in Firebase " +
        "(Authentication → Sign-in method → Google), then download a new google-services.json and build the app again."
      return
    }
    busy = true
    scope.launch {
      try {
        // 1. Android shows its own "Choose an account" sheet (Credential Manager).
        val request = GetCredentialRequest.Builder()
          .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
          .build()
        val result = CredentialManager.create(context).getCredential(activity, request)
        val credential = result.credential
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
          error = "Sign-in failed. Please try again."
          return@launch
        }
        // 2. Google gives us an ID token that proves which account was picked.
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        // 3. Firebase checks that token and signs the user in (free, no SMS needed).
        Repo.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        afterSignIn()
      } catch (e: GetCredentialCancellationException) {
        // The user closed the account picker. Nothing to show.
      } catch (e: NoCredentialException) {
        error = "No Google account found on this phone. Add one in Settings → Accounts, then try again."
      } catch (e: GetCredentialException) {
        error = e.localizedMessage ?: "Google sign-in failed"
      } catch (e: Exception) {
        error = e.localizedMessage ?: "Sign-in failed"
      } finally {
        busy = false
      }
    }
  }

  val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { photo = it ?: photo }

  Column(
    Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Spacer(Modifier.height(24.dp))
    when (step) {
      Step.SignIn -> {
        Spacer(Modifier.height(48.dp))
        Title("Welcome to Chat App")
        Text(
          "Sign in with your Google account to start chatting with your friends.",
          textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ErrorText(error)
        Spacer(Modifier.height(32.dp))
        PrimaryButton("Continue with Google", busy, enabled = true, width = 260) { signInWithGoogle() }
      }

      Step.Profile -> {
        Title("Profile info")
        Text(
          "Add your name, your phone number and an optional profile photo.",
          color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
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
        Spacer(Modifier.height(12.dp))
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
        Spacer(Modifier.height(8.dp))
        Text(
          "Friends who have this number saved will see you in their contacts.",
          color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center,
        )
        ErrorText(error)
        Spacer(Modifier.height(32.dp))
        val phoneOk = dial.isNotBlank() && number.count { it.isDigit() } >= 6
        PrimaryButton("Next", busy, enabled = name.isNotBlank() && phoneOk) {
          busy = true
          error = null
          scope.launch {
            try {
              Repo.saveProfile(name, null, photo, context)
              // Google accounts have no phone number, so we save the one the user typed.
              // merge = only this field changes; the rest of the profile stays as saved above.
              myDoc().set(mapOf("phone" to fullNumber), SetOptions.merge()).await()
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
private fun PrimaryButton(text: String, busy: Boolean, enabled: Boolean, width: Int = 200, onClick: () -> Unit) {
  Button(onClick = onClick, enabled = enabled && !busy, modifier = Modifier.width(width.dp).height(48.dp)) {
    if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp) else Text(text)
  }
}
