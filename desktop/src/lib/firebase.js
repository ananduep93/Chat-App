import { initializeApp } from "firebase/app";
import { getAuth, connectAuthEmulator, indexedDBLocalPersistence, initializeAuth, browserLocalPersistence, browserPopupRedirectResolver } from "firebase/auth";
import { initializeFirestore, persistentLocalCache, persistentMultipleTabManager, connectFirestoreEmulator } from "firebase/firestore";
import { firebaseConfig, EMULATOR } from "../config.js";

export const configured = !!firebaseConfig;
// The web app's host forwards /__/auth to Firebase (see vercel.json), so Google sign-in runs on
// the app's own address. Safari on iPhone blocks the cross-site storage the default needs.
const sameOriginAuth = !window.desktop && import.meta.env.VITE_AUTH_SAME_ORIGIN === "1" && location.protocol === "https:";
const config = configured && sameOriginAuth ? { ...firebaseConfig, authDomain: location.host } : firebaseConfig;
export const app = configured ? initializeApp(config) : null;
// The web version signs in with a Google popup or redirect, which needs the popup/redirect
// resolver; the laptop app signs in from its own window and doesn't.
export const auth = app
  ? initializeAuth(app, {
      persistence: [indexedDBLocalPersistence, browserLocalPersistence],
      ...(window.desktop ? {} : { popupRedirectResolver: browserPopupRedirectResolver }),
    })
  : null;
// Like the phone app, Firestore keeps an offline copy: chats open instantly and messages
// written without a connection are sent later.
export const db = app
  ? initializeFirestore(app, { ignoreUndefinedProperties: true, localCache: persistentLocalCache({ tabManager: persistentMultipleTabManager() }) })
  : null;

if (app && EMULATOR) {
  const [host, fsPort, authPort] = EMULATOR.split(":");
  connectFirestoreEmulator(db, host, Number(fsPort));
  connectAuthEmulator(auth, `http://${host}:${authPort}`, { disableWarnings: true });
}

export const uid = () => auth?.currentUser?.uid || "";
export { getAuth };
