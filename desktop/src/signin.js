// The page opened in the normal browser for "Sign in with Google". It signs in with a Google
// pop-up, hands the Google sign-in back to the Chat App window, and keeps nothing in this browser.
import { initializeApp } from "firebase/app";
import { getAuth, GoogleAuthProvider, signInWithPopup, inMemoryPersistence, setPersistence, signOut } from "firebase/auth";
import { firebaseConfig } from "./config.js";

const state = new URLSearchParams(location.hash.slice(1)).get("state") || "";
const go = document.getElementById("go");
const err = document.getElementById("err");
const title = document.getElementById("title");
const text = document.getElementById("text");
history.replaceState(null, "", location.pathname);

if (!firebaseConfig) {
  err.textContent = "This copy of Chat App was built without its Firebase settings.";
  go.disabled = true;
}

go.addEventListener("click", async () => {
  err.textContent = "";
  go.disabled = true;
  try {
    const app = initializeApp(firebaseConfig);
    const auth = getAuth(app);
    await setPersistence(auth, inMemoryPersistence);
    const provider = new GoogleAuthProvider();
    provider.setCustomParameters({ prompt: "select_account" });
    const result = await signInWithPopup(auth, provider);
    const cred = GoogleAuthProvider.credentialFromResult(result);
    await signOut(auth).catch(() => {});
    const r = await fetch("/auth/google", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ state, idToken: cred?.idToken || "", accessToken: cred?.accessToken || "" }),
    });
    const j = await r.json().catch(() => ({}));
    if (!r.ok || !j.ok) throw new Error(j.error || "Chat App didn't accept the sign-in. Start again from the app.");
    title.textContent = "You're signed in";
    text.innerHTML = '<span class="ok">Go back to the Chat App window.</span> You can close this tab.';
    go.style.display = "none";
  } catch (e) {
    go.disabled = false;
    const code = e && e.code ? String(e.code) : "";
    if (code === "auth/popup-closed-by-user" || code === "auth/cancelled-popup-request") return;
    if (code === "auth/unauthorized-domain") err.textContent = "Sign-in from this computer isn't allowed yet: add \"localhost\" to Authorized domains in the Firebase console (Authentication → Settings).";
    else if (code === "auth/popup-blocked") err.textContent = "The browser blocked the Google window. Allow pop-ups for this page and try again.";
    else if (/api[-_ ]?key|android|referer|blocked/i.test(`${code} ${e && e.message}`)) err.textContent = "The Firebase key in this build only works in the Android app. In the Firebase console, add a Web app to the project, save its config as the FIREBASE_WEB_CONFIG variable in the GitHub repository, and rebuild the Windows app.";
    else err.textContent = (e && e.message) || "Sign-in failed. Try again.";
  }
});
