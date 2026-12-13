# Chat App

A WhatsApp-style messenger for Android, built with Kotlin, Jetpack Compose and Firebase.

## Features

- Google sign-in, then add a phone number so friends can find you; contacts who use the app show up automatically
- One-to-one and group chats, broadcast lists
- Photos, videos, voice notes, documents, location and polls
- Reply, react, forward, edit, delete, star, @mentions, view-once and disappearing messages
- Read receipts, typing and online / last seen (can be hidden)
- Status updates that disappear after 24 hours
- Voice and video calls (1-to-1, WebRTC)
- Notifications with inline reply, even when the app is closed
- App lock, light and dark theme, chat wallpaper
- In-app updates from GitHub Releases

## Install

Download `ChatApp.apk` from the [latest release](https://github.com/ananduep93/Chat-App/releases/latest) and open it on your phone (allow "Install unknown apps").

After that, the app checks for new versions itself when it opens, and you can also tap **Check for updates** in Settings. Android still asks you to tap Install.

## Project structure

| Folder | What it is |
| --- | --- |
| `android/` | The Android app (main project) |
| `firebase/` | Firestore and Storage security rules, indexes, optional Cloud Functions |
| `push-server/` | Small Vercel function that sends push notifications for free ([setup](push-server/README.md)) |
| `.github/workflows/` | Builds the APK on every push and publishes releases |
| `server.js`, `public/` | Older web version (Node.js + Socket.IO), kept as a demo |

## Set up your own copy

1. **Firebase project.** In the [Firebase console](https://console.firebase.google.com), add an Android app with package name `com.chatapp.messenger`, and add your SHA-1 and SHA-256 fingerprints (`cd android && ./gradlew signingReport`).
2. **Turn on services.** Enable **Authentication → Google** and create a **Firestore** database. Then download `google-services.json` into `android/app/` (it is git-ignored).
3. **Deploy the rules.**
   ```bash
   npm install -g firebase-tools
   cd firebase
   firebase login
   firebase use --add
   firebase deploy --only firestore
   ```
4. **Push server (optional, for notifications when the app is closed).** Deploy `push-server/` on Vercel with the environment variable `FIREBASE_SERVICE_ACCOUNT` (your Firebase service account JSON), then set `CHATAPP_PUSH_URL` to `https://<your-project>.vercel.app/api/notify`. Details in [push-server/README.md](push-server/README.md).
5. **Build.**
   ```bash
   cd android
   ./gradlew assembleDebug
   ```
   Or open `android/` in Android Studio and press Run.

### Build settings

Set these in `android/gradle.properties` for laptop builds, or in the repo's GitHub Actions settings for CI builds:

| Name | Type | Needed |
| --- | --- | --- |
| `GOOGLE_SERVICES_JSON` | Actions secret (text of `google-services.json`) | Yes, for CI builds |
| `DEBUG_KEYSTORE_BASE64` | Actions secret | Optional, signs CI builds with your own key |
| `CHATAPP_PUSH_URL` | Variable | Optional, push server address |
| `CHATAPP_TURN_URLS` | Variable | Optional, TURN relay for calls on strict networks |
| `CHATAPP_TURN_USER`, `CHATAPP_TURN_PASS` | Secrets | Optional, TURN relay login |

Never commit the Firebase service account key or any passwords.

## Releasing a new version

Actions tab → **Publish release** → Run workflow → enter a version higher than the last one (like `1.4.0`). The workflow builds `ChatApp.apk` and attaches it to a new release, and installed apps then offer the update.

## Known limits

- Messages are protected by Firebase rules and HTTPS, but they are not end-to-end encrypted.
- Phone numbers are not verified, so share the app only with people you trust.
- On some phones (Xiaomi, Oppo, Vivo, Samsung) battery saving can delay notifications. Turn on **Run in background** in Settings.
