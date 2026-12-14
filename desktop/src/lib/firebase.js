import { initializeApp } from "firebase/app";
import { getAuth, connectAuthEmulator, indexedDBLocalPersistence, initializeAuth, browserLocalPersistence } from "firebase/auth";
import { initializeFirestore, persistentLocalCache, persistentMultipleTabManager, connectFirestoreEmulator } from "firebase/firestore";
import { firebaseConfig, EMULATOR } from "../config.js";

export const configured = !!firebaseConfig;
export const app = configured ? initializeApp(firebaseConfig) : null;
export const auth = app ? initializeAuth(app, { persistence: [indexedDBLocalPersistence, browserLocalPersistence] }) : null;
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
