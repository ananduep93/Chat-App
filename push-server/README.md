# Push server (free notifications when the app is closed)

Firebase Cloud Functions need the paid Blaze plan, so this small server does their job for free.
It is one function, `api/notify.js`, that runs on Vercel's free Hobby plan.

How it works:

1. Every phone saves its Firebase Cloud Messaging (FCM) token in its `users/{uid}` document
   (the app already does this).
2. After the app saves a message or starts a call, it calls `POST /api/notify` with the
   user's sign-in token and the message or call id.
3. The server checks the sign-in token, reads the message or call from Firestore, checks that
   this user really sent it, and sends a push to the other people's phones through FCM.
   Each message or call is notified only once (`pushLog` collection), and the phone app can't
   read or write that collection.

## Set it up (about 10 minutes)

1. **Service account key.** Firebase console -> Project settings -> Service accounts ->
   *Generate new private key*. This downloads a JSON file. It gives full access to your
   Firebase project, so never commit it, paste it in chat, or put it in the app.
2. **Deploy on Vercel.** New Project -> import this GitHub repo -> set *Root Directory* to
   `push-server` -> add the environment variable `FIREBASE_SERVICE_ACCOUNT` with the whole
   text of that JSON file -> Deploy.
3. **Tell the app the address.** Your address is `https://<your-project>.vercel.app/api/notify`.
   - Laptop builds: add `CHATAPP_PUSH_URL=https://<your-project>.vercel.app/api/notify` to
     `android/gradle.properties`.
   - GitHub Actions builds: add it as a repository *variable* named `CHATAPP_PUSH_URL`.
4. Build and install the new APK on both phones, then close the app on one phone and send it
   a message from the other.

Until the address is set, the app doesn't call the server at all.
