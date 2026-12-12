plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

// The Firebase config file comes from your own Firebase project (see README).
// Without it the app still builds and shows a "Firebase setup needed" screen.
if (file("google-services.json").exists()) {
  apply(plugin = "com.google.gms.google-services")
}

// Address of the free push server that sends notifications when the app is closed (see /push-server).
// Set it in android/gradle.properties (CHATAPP_PUSH_URL=https://…) or as an environment variable.
// Left empty, the app works as before and simply sends no push requests.
val pushUrl: String = (findProperty("CHATAPP_PUSH_URL") as String?)
  ?: System.getenv("CHATAPP_PUSH_URL")
  ?: ""

android {
  namespace = "com.chatapp.messenger"
  compileSdk {
    version = release(37) { minorApiLevel = 1 }
  }

  defaultConfig {
    applicationId = "com.chatapp.messenger"
    minSdk = 26
    targetSdk = 37
    versionCode = 2
    versionName = "1.1"
    buildConfigField("String", "PUSH_URL", "\"${pushUrl.trim().replace("\"", "")}\"")
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      // Signed with the debug key so the release APK installs on any phone without extra setup.
      // Replace with your own keystore before publishing on the Play Store.
      signingConfig = signingConfigs.getByName("debug")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(21)
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.fragment)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.process)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)
  debugImplementation(libs.androidx.compose.ui.tooling)

  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.auth)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.storage)
  implementation(libs.firebase.messaging)
  implementation(libs.kotlinx.coroutines.play.services)

  // Google sign-in: Android's account picker (Credential Manager) + the Google ID token type.
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)

  implementation(libs.coil.compose)
  implementation(libs.coil.network)
  implementation(libs.stream.webrtc)
}
