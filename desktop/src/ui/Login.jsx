import { useEffect, useState } from "react";
import { GoogleAuthProvider, signInWithCredential, signInWithPopup, signInWithRedirect, getRedirectResult } from "firebase/auth";
import { auth } from "../lib/firebase.js";
import * as Repo from "../lib/repo.js";
import { Icon } from "./common.jsx";
import { readAsDataUrl } from "../lib/media.js";
import { isWeb, isIOS, isStandalone } from "../lib/web.js";

const G = (
  <svg width="20" height="20" viewBox="0 0 48 48" aria-hidden="true">
    <path fill="#FFC107" d="M43.6 20.5H42V20H24v8h11.3C33.7 32.7 29.2 36 24 36c-6.6 0-12-5.4-12-12s5.4-12 12-12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 12.9 4 4 12.9 4 24s8.9 20 20 20 20-8.9 20-20c0-1.3-.1-2.4-.4-3.5z" />
    <path fill="#FF3D00" d="m6.3 14.7 6.6 4.8C14.7 15.1 19 12 24 12c3.1 0 5.8 1.2 7.9 3.1l5.7-5.7C34 6.1 29.3 4 24 4 16.3 4 9.7 8.3 6.3 14.7z" />
    <path fill="#4CAF50" d="M24 44c5.2 0 9.9-2 13.4-5.2l-6.2-5.2C29.2 35.1 26.7 36 24 36c-5.2 0-9.6-3.3-11.3-8l-6.5 5C9.5 39.6 16.2 44 24 44z" />
    <path fill="#1976D2" d="M43.6 20.5H42V20H24v8h11.3c-.8 2.2-2.2 4.2-4.1 5.6l6.2 5.2C37 39.2 44 34 44 24c0-1.3-.1-2.4-.4-3.5z" />
  </svg>
);

export function SignIn() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  // Web: finish a sign-in that went through a full-page redirect (used on iPhone Home Screen apps).
  useEffect(() => {
    if (!isWeb || !auth) return;
    getRedirectResult(auth).catch((e) => setError(explain(e)));
  }, []);

  useEffect(() => {
    if (!window.desktop) return undefined;
    return window.desktop.onGoogleCredential(async (c) => {
      try {
        setError("");
        await signInWithCredential(auth, GoogleAuthProvider.credential(c.idToken || null, c.accessToken || null));
      } catch (e) {
        setError(explain(e));
      } finally { setBusy(false); }
    });
  }, []);

  async function start() {
    setError("");
    setBusy(true);
    try {
      if (window.desktop) {
        const r = await window.desktop.googleSignIn();
        if (!r) { setBusy(false); setError("Couldn't open your web browser for the Google sign-in."); }
        // The browser sends the sign-in back; see the listener above.
      } else {
        const provider = new GoogleAuthProvider();
        provider.setCustomParameters({ prompt: "select_account" });
        // An app opened from the iPhone Home Screen can't show pop-ups, so it signs in on the page itself.
        if (isIOS && isStandalone) { await signInWithRedirect(auth, provider); return; }
        try {
          await signInWithPopup(auth, provider);
        } catch (e) {
          if (e?.code === "auth/popup-blocked" || e?.code === "auth/operation-not-supported-in-this-environment") {
            await signInWithRedirect(auth, provider);
            return;
          }
          throw e;
        }
        setBusy(false);
      }
    } catch (e) {
      setBusy(false);
      setError(explain(e));
    }
  }

  return (
    <div className="login">
      <div className="card">
        <img className="logo" src="/icon.png" alt="" />
        <h1>Chat App</h1>
        <p>Sign in with the same Google account you use on your phone. Your chats, groups and calls come with you.</p>
        <button className="gbtn" onClick={start} disabled={busy}>{busy ? <span className="spinner" /> : G}{busy ? (isWeb ? "Signing in…" : "Waiting for your browser…") : "Continue with Google"}</button>
        {busy && !isWeb && <p style={{ fontSize: 13, marginTop: 14 }}>Finish signing in in the browser window that opened, then come back here.</p>}
        {busy && <button className="btn ghost" onClick={() => setBusy(false)}>Cancel</button>}
        {error && <div className="err">{error}</div>}
      </div>
    </div>
  );
}

function explain(e) {
  const code = e?.code || "";
  if (code === "auth/network-request-failed") return "No internet connection. Check your connection and try again.";
  if (code === "auth/invalid-credential") return "That sign-in expired. Please try again.";
  if (code === "auth/operation-not-allowed") return "Google sign-in is turned off in the Firebase project (Authentication > Sign-in method > Google).";
  if (code === "auth/unauthorized-domain") {
    return isWeb
      ? `The Firebase project doesn't allow sign-in from ${location.hostname} yet. Add it under Authentication > Settings > Authorized domains.`
      : "The Firebase project doesn't allow sign-in from this app yet. Add \"localhost\" under Authentication > Settings > Authorized domains.";
  }
  if (code === "auth/popup-closed-by-user" || code === "auth/cancelled-popup-request") return "Sign-in was closed before it finished. Tap Continue with Google to try again.";
  return e?.message || "Sign-in failed. Please try again.";
}

/** Name, phone number and photo, like the phone app asks after a Google sign-in. */
export function ProfileSetup({ onDone }) {
  const [name, setName] = useState("");
  const [dial, setDial] = useState("91");
  const [number, setNumber] = useState("");
  const [photo, setPhoto] = useState(null);
  const [preview, setPreview] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    (async () => {
      const d = await Repo.getMyProfile();
      if (d?.name) setName(d.name);
      else setName((auth.currentUser?.displayName || "").slice(0, 40));
      const saved = d?.phone || "";
      const m = saved.match(/^\+(\d{1,3})(\d+)$/);
      if (m) {
        // Guess the split: try common country codes first.
        const codes = ["91", "1", "44", "971", "966", "974", "965", "968", "973", "61", "65", "60"];
        const code = codes.find((c) => saved.startsWith("+" + c)) || m[1];
        setDial(code);
        setNumber(saved.slice(code.length + 1));
      }
    })();
  }, []);

  const digits = number.replace(/\D/g, "").replace(/^0+/, "");
  const full = "+" + dial.replace(/\D/g, "") + digits;
  const phoneOk = dial.replace(/\D/g, "") && number.replace(/\D/g, "").length >= 6 && /^\+[1-9]\d{6,14}$/.test(full);

  async function save() {
    setBusy(true);
    setError("");
    try {
      await Repo.saveProfile({ name, about: null, photoFile: photo, phone: full });
      onDone();
    } catch (e) {
      setError(e?.message || "Could not save profile");
    } finally { setBusy(false); }
  }

  return (
    <div className="login">
      <div className="card">
        <h1 style={{ marginTop: 0 }}>Your profile</h1>
        <p>Add your name, your phone number and an optional profile photo.</p>
        <div className="photo-pick" onClick={async () => {
          const input = document.createElement("input");
          input.type = "file"; input.accept = "image/*";
          input.onchange = async () => { const f = input.files?.[0]; if (f) { setPhoto(f); setPreview(await readAsDataUrl(f)); } };
          input.click();
        }}>
          <div className="avatar" style={{ width: 96, height: 96, background: "var(--panel2)", color: "var(--muted)" }}>
            {preview ? <img src={preview} alt="" /> : <Icon name="person" size={48} />}
          </div>
          <span className="cam"><Icon name="camera" size={16} /></span>
        </div>
        <div className="left">
          <label className="field-label">Your name</label>
          <input className="input" value={name} maxLength={40} onChange={(e) => setName(e.target.value)} autoFocus />
          <label className="field-label">Phone number</label>
          <div style={{ display: "flex", gap: 8 }}>
            <div className="input" style={{ width: 92, display: "flex", alignItems: "center", gap: 2, padding: "0 10px" }}>
              +<input style={{ border: 0, outline: 0, background: "transparent", width: "100%", padding: "10px 0" }} value={dial} maxLength={4} onChange={(e) => setDial(e.target.value.replace(/\D/g, ""))} aria-label="Country code" />
            </div>
            <input className="input" value={number} onChange={(e) => setNumber(e.target.value)} placeholder="Phone number" inputMode="tel" />
          </div>
          <p style={{ fontSize: 13, margin: "8px 0 0", textAlign: "center" }}>Friends who have this number saved will see you in their contacts.</p>
        </div>
        {error && <div className="err">{error}</div>}
        <button className="btn big" style={{ width: "100%", marginTop: 22 }} disabled={busy || !name.trim() || !phoneOk} onClick={save}>{busy ? "Saving…" : "Next"}</button>
      </div>
    </div>
  );
}
