# Chat App

A WhatsApp-style messenger for Android and Windows, built with Kotlin, Jetpack Compose and Firebase (Android) and Electron + React (Windows). Both apps share the same accounts and chats.

## Features

- Google sign-in, then add a phone number so friends can find you; contacts who use the app show up automatically
- One-to-one and group chats, broadcast lists
- Photos, videos, voice notes, documents, location and polls
- Stickers, normal and animated: share them from WhatsApp, link your WhatsApp stickers folder, or save any sticker you receive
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

### Windows

Download `ChatApp-Setup-<version>.exe` from the same [latest release](https://github.com/ananduep93/Chat-App/releases/latest) and run it. Windows SmartScreen may say it doesn't recognise the app, because the installer isn't code-signed: click **More info** → **Run anyway**. Sign in with the same Google account as on your phone and all your chats are there.

The Windows app has the same chats, groups, broadcast lists, statuses, calls, polls, files, voice notes, reactions, view-once and disappearing messages as the phone. What's different on a computer:

- There is no phone address book, so you start a chat by typing your friend's phone number. Names come from people's profiles.
- You can open locations people send you, but not send your own location.
- Notifications and calls only come in while the app is running. Closing the window keeps it running in the system tray (you can turn this off in Settings).
- App lock uses a PIN instead of a fingerprint.
- It updates itself from GitHub Releases (Settings → **Check for updates**).

Firebase settings it needs: `localhost` must be in **Authentication → Settings → Authorized domains** (it is by default). If Google sign-in says the Firebase key only works in the Android app, add a Web app in the Firebase console and save its config as the `FIREBASE_WEB_CONFIG` Actions variable, then rebuild.

### iPhone (web app)

There is no iPhone app, so iPhone users use the web version and add it to the Home Screen:

1. Open the Chat App web address in **Safari**.
2. Tap **Share** → **Add to Home Screen** → **Add**.
3. Open Chat App from the Home Screen, sign in with Google, and tap **Turn on** to get notifications (iOS 16.4 or newer).

It works the same way in Chrome on Android and on laptops (Chrome's menu → **Install app**). It is the Windows app's code (`desktop/`) built for the web with `npm run build:web`. The same limits as on Windows apply (no address book, no sending your location). Calls work in the browser while Chat App is open.

Web settings (Vercel project for `desktop/`, see `desktop/vercel.json`):

| Setting | What it is |
| --- | --- |
| `VITE_FIREBASE_CONFIG` | Firebase web app config (JSON, or the snippet the Firebase console shows) |
| `VITE_FIREBASE_VAPID_KEY` | Firebase console → Project settings → Cloud Messaging → Web Push certificates → key pair |
| `VITE_PUSH_URL` | The push server's `/api/notify` address |
| `VITE_AUTH_SAME_ORIGIN` | `1` to run Google sign-in on the web app's own address (needed for iPhone). Then add `https://<web address>/__/auth/handler` to the Google OAuth client's redirect URIs |

Also add the web address under Firebase **Authentication → Settings → Authorized domains**. A custom domain must be added to the push server's `WEB_ORIGINS` setting.

## Project structure

| Folder | What it is |
| --- | --- |
| `android/` | The Android app (main project) |
| `desktop/` | The Windows app (Electron + React, same Firebase project), also built as the web app for iPhone |
| `firebase/` | Firestore and Storage security rules, indexes, optional Cloud Functions |
| `push-server/` | Small Vercel function that sends push notifications for free ([setup](push-server/README.md)) |
| `.github/workflows/` | Builds the APK and the Windows installer, and publishes releases |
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
| `FIREBASE_WEB_CONFIG` | Variable | Optional, Firebase web app config for the Windows app (otherwise worked out from `GOOGLE_SERVICES_JSON`) |
| `CHATAPP_TURN_URLS` | Variable | Optional, TURN relay for calls on strict networks |
| `CHATAPP_TURN_USER`, `CHATAPP_TURN_PASS` | Secrets | Optional, TURN relay login |

Never commit the Firebase service account key or any passwords.

## Releasing a new version

Actions tab → **Publish release** → Run workflow → enter a version higher than the last one (like `1.4.0`). The workflow builds `ChatApp.apk` and the Windows installer and attaches them to a new release, and installed apps then offer the update. Changes to `desktop/` on `main` also rebuild the Windows installer and add it to the newest release (**Build Windows app** workflow).

To try the Windows app from source: `cd desktop && npm install && npm start` (needs a `desktop/.env.production` made by `node scripts/web-config.cjs` with `GOOGLE_SERVICES_JSON` set).

## Known limits

- Messages are protected by Firebase rules and HTTPS, but they are not end-to-end encrypted.
- Phone numbers are not verified, so share the app only with people you trust.
- On some phones (Xiaomi, Oppo, Vivo, Samsung) battery saving can delay notifications. Turn on **Run in background** in Settings.
