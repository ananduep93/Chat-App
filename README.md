# Chat App

A WhatsApp-style messenger.

- **`android/`** – the Android app (Kotlin + Jetpack Compose). This is the main app.
- **`firebase/`** – the backend: database security rules (plus optional storage rules and Cloud Functions for the paid plan).
- `server.js` + `public/` – the earlier web version (Node.js + Socket.IO), kept as a demo.

## Features (Android app)

- Sign in with your **Google account** (free; SMS login needs the paid Blaze plan), then add your phone number so friends find you
- Your **phone contacts** who use the app appear automatically (names come from your address book); invite the rest by SMS
- **1-to-1 and group chats** (group admins, add/remove members, group photo, name and description, exit group)
- **Ticks**: 🕓 sending, ✓ sent, ✓✓ delivered, blue ✓✓ read (read receipts can be turned off)
- **Typing…**, **online / last seen** (can be hidden)
- **Photos** (gallery or camera, with captions), **voice notes** (hold the mic, slide to cancel), **documents** (up to 5 MB), **location**
- **Reply**, **react** (long-press or double-tap ❤️), **forward**, **copy**, **edit** (15 min), **delete for me / for everyone**
- **Status / stories**: text or photo, disappear after 24 h, see who viewed
- **Voice and video calls** (WebRTC) with call log, mute, speaker, camera switch
- **Notifications** with inline reply and "Mark as read", and an incoming-call screen while the app is in the background
- Pin, mute, archive and clear chats; search chats, contacts and messages; block contacts
- Light/dark theme, chat wallpaper, share text/photos into the app from other apps
- Works offline: messages are queued and sent when you're back online
- **Everything is saved in the Firestore database**, including photos, voice notes and documents, so the **free Firebase plan is enough**

## Why Firebase

| Need | How it's done (free Spark plan) |
| --- | --- |
| Google sign-in | Firebase Authentication |
| Save every message, chat, status, call | Cloud Firestore (database) |
| Photos, voice notes, documents | Also Firestore: each file is split into pieces of up to 700 KB (`blobs` collection) |
| Notifications | A free push server on Vercel (`push-server/`) sends Firebase Cloud Messaging pushes, so the app doesn't need to keep running. Optional: "Stay connected in background" in Settings keeps a live connection instead (with a permanent "Chat App is active" notification) |

There is no server for you to run or keep online, and nothing to pay for a small group of users.
Free-plan limits: 1 GB stored, 50,000 reads and 20,000 writes per day. Photos are compressed to about 200–400 KB;
voice notes use about 240 KB per minute.

## Setup (one time, about 15 minutes)

### 1. Create the Firebase project

1. Go to <https://console.firebase.google.com> → **Add project** (Google Analytics is optional).
3. Click the **Android** icon to add an app:
   - Package name: `com.chatapp.messenger`
   - Debug signing certificate SHA-1: run `cd android; ./gradlew signingReport` (or use the value shown below for this PC)
4. Download **`google-services.json`** and put it in **`android/app/`**.
5. In Project settings → Your apps → the Android app, also add the **SHA-256** fingerprint.

Fingerprints of the debug key on the PC this was built on:

```
SHA1:   8F:C2:FE:0D:4B:87:F4:03:CE:91:D6:C5:00:50:A5:9A:EE:01:3C:D5
SHA256: 78:1F:A9:DD:44:77:38:03:3C:CF:B9:4F:7C:98:21:03:F6:F9:6C:2C:9D:D1:07:26:7D:B5:55:67:B9:30:95:9B
```

### 2. Turn on the services

In the Firebase console:

- **Authentication** → Get started → Sign-in method → enable **Google** (pick a support email and save).
  Then download `google-services.json` again (Project settings → Your apps) and replace the one in `android/app/`.
  Google sign-in only works if the app's **SHA-1 and SHA-256** fingerprints are added in Project settings.
- Phone (SMS) sign-in is no longer used: Firebase only sends real SMS on the paid Blaze plan.
  The phone number users type in their profile is not verified; it is only used so friends find each other.
- **Firestore Database** → Create database (production mode, pick a region near your users).

### 3. Deploy the rules and functions

Install the Firebase CLI once: `npm install -g firebase-tools`, then:

```powershell
cd firebase
firebase login
firebase use --add            # choose your project
firebase deploy --only firestore
```

### 4. Build the APK

```powershell
cd android
./gradlew assembleRelease
```

The APK is at `android/app/build/outputs/apk/release/app-release.apk`. Copy it to your phone and install it (allow "Install unknown apps").
It is signed with the debug key so it installs anywhere; use your own keystore before publishing on the Play Store.

You can also open the `android` folder in Android Studio and press Run.

## Notes and limits

- **Background notifications**: on some phones (Xiaomi, Oppo, Vivo, Realme, Samsung) battery saving may stop the app in the background. In the app, open Settings → **Run in background** and allow it; on Xiaomi also enable *Autostart*.
- **Optional paid upgrade**: on the Blaze plan you can also deploy `storage.rules` and the Cloud Functions in `firebase/functions` (server push that wakes the phone even when the app was swiped away): `cd functions; npm install; cd ..; firebase deploy --only storage,functions`.

- **Calls across different networks**: calls connect directly between phones using free STUN servers. Some mobile networks block direct connections; for those, add a TURN relay without changing code: set `CHATAPP_TURN_URLS` (comma separated, e.g. `turn:relay.example.com:3478`), `CHATAPP_TURN_USER` and `CHATAPP_TURN_PASS` in `android/gradle.properties`, or as a GitHub Actions variable (URLs) and secrets (user, password). The user name and password end up inside the APK, so use a relay account meant for this app only.
- Group calls are not supported (1-to-1 only).
- Because phone numbers are typed in and not verified, someone could enter a number that isn't theirs. Only share the app with people you trust.
- Messages are protected by Firebase security rules and HTTPS, but they are **not end-to-end encrypted** like WhatsApp: whoever owns the Firebase project can read the database.
- The app only shows you status updates from your contacts, but the database rules allow any signed-in user to read status updates.

## Web demo

```bash
npm install
npm start
```

Open <http://localhost:3000>.
