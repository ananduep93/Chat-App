import { useEffect, useState } from "react";
import { onAuthStateChanged } from "firebase/auth";
import { auth, configured } from "../lib/firebase.js";
import * as Repo from "../lib/repo.js";
import { session, start as startSession, stop as stopSession } from "../lib/session.js";
import { prefs } from "../lib/prefs.js";
import { useStore } from "../lib/store.js";
import { accentOf } from "../lib/util.js";
import { ToastHost, useToast, Icon } from "./common.jsx";
import { SignIn, ProfileSetup } from "./Login.jsx";
import { Home } from "./Home.jsx";
import { LockScreen } from "./Settings.jsx";
import * as Web from "../lib/web.js";

const HINT_KEY = "chatapp.webHintDismissed";

/**
 * Web only: on iPhone Safari, how to add the app to the Home Screen (needed for notifications);
 * elsewhere, a button to turn on notifications. Asking needs a tap on iPhone, so it's a button.
 */
function WebBar() {
  const [hidden, setHidden] = useState(() => localStorage.getItem(HINT_KEY) === "1");
  const [perm, setPerm] = useState(() => (typeof Notification !== "undefined" ? Notification.permission : "unsupported"));
  const [busy, setBusy] = useState(false);
  const toast = useToast();
  useEffect(() => { Web.refreshPush(); }, []);
  if (!Web.isWeb || hidden) return null;
  const close = () => { localStorage.setItem(HINT_KEY, "1"); setHidden(true); };
  if (Web.needsHomeScreen) {
    return (
      <div className="web-bar"><Icon name="download" size={18} />
        <span style={{ flex: 1 }}>Add Chat App to your Home Screen to get notifications: tap <b>Share</b>, then <b>Add to Home Screen</b>.</span>
        <button className="x" aria-label="Hide" onClick={close}>✕</button></div>
    );
  }
  if (!Web.notificationsSupported || perm === "granted" || perm === "denied") return null;
  async function turnOn() {
    setBusy(true);
    const r = await Web.enablePush();
    setBusy(false);
    setPerm(Notification.permission);
    if (r === "on") toast("Notifications are on");
    else if (r === "denied") toast("Notifications are blocked. You can allow them in your browser's site settings.");
    else if (r === "error") toast("Couldn't turn on notifications. Please try again.");
  }
  return (
    <div className="web-bar"><Icon name="bell" size={18} />
      <span style={{ flex: 1 }}>Get a notification when a message or call comes in.</span>
      <button onClick={turnOn} disabled={busy}>{busy ? "…" : "Turn on"}</button>
      <button className="x" aria-label="Hide" onClick={close}>✕</button></div>
  );
}

function useTheme() {
  const p = useStore(prefs, (s) => ({ theme: s.theme, accent: s.accent, fontScale: s.fontScale }));
  const [sysDark, setSysDark] = useState(() => window.matchMedia("(prefers-color-scheme: dark)").matches);
  useEffect(() => {
    const mq = window.matchMedia("(prefers-color-scheme: dark)");
    const h = (e) => setSysDark(e.matches);
    mq.addEventListener("change", h);
    return () => mq.removeEventListener("change", h);
  }, []);
  const dark = p.theme === "dark" || (p.theme === "system" && sysDark);
  useEffect(() => {
    const root = document.documentElement;
    const a = accentOf(p.accent);
    root.classList.toggle("dark", dark);
    const accent = dark ? a.dark : a.light;
    root.style.setProperty("--accent", accent);
    root.style.setProperty("--accent2", a.second);
    root.style.setProperty("--bubble-out", dark ? `color-mix(in srgb, ${accent} 38%, #13161C)` : `color-mix(in srgb, ${accent} 16%, #ffffff)`);
    root.style.setProperty("--chat-bg", dark ? "#0E1116" : `color-mix(in srgb, ${accent} 4%, #F4F5F9)`);
    root.style.setProperty("--sel", dark ? `color-mix(in srgb, ${accent} 20%, #13161C)` : `color-mix(in srgb, ${accent} 10%, #ffffff)`);
    root.style.setProperty("--font-scale", String(p.fontScale || 1));
  }, [dark, p.accent, p.fontScale]);
  return dark;
}

function Root() {
  const toast = useToast();
  const [user, setUser] = useState(undefined); // undefined = loading
  const [profileOk, setProfileOk] = useState(null);
  const lockHash = useStore(prefs, (s) => s.appLockHash);
  const [unlocked, setUnlocked] = useState(false);
  const [online, setOnline] = useState(navigator.onLine);
  const [update, setUpdate] = useState(null);
  useTheme();

  useEffect(() => { Repo.setErrorHandler(toast); }, [toast]);
  useEffect(() => {
    if (!auth) { setUser(null); return undefined; }
    return onAuthStateChanged(auth, (u) => { setUser(u); setProfileOk(null); });
  }, []);
  useEffect(() => {
    if (!user) return;
    Repo.hasProfile().then(setProfileOk);
  }, [user]);
  useEffect(() => {
    if (user && profileOk) { startSession(); return () => stopSession(); }
    return undefined;
  }, [user, profileOk]);
  useEffect(() => {
    const on = () => setOnline(true);
    const off = () => setOnline(false);
    window.addEventListener("online", on);
    window.addEventListener("offline", off);
    const u = window.desktop?.onUpdateStatus((s) => setUpdate(s));
    window.desktop?.setKeepRunning(prefs.get().keepRunning);
    if (Web.isWeb) Web.registerServiceWorker();
    else if (Notification.permission === "default") Notification.requestPermission().catch(() => {});
    return () => { window.removeEventListener("online", on); window.removeEventListener("offline", off); u?.(); };
  }, []);

  if (!configured) {
    return (
      <div className="login"><div className="card"><img className="logo" src="/icon.png" alt="" /><h1>Chat App</h1>
        <p>{window.desktop
          ? "This copy of Chat App was built without its Firebase settings, so it can't connect. Build it with the GitHub workflow, which adds them."
          : "This web version of Chat App doesn't have its Firebase settings yet, so it can't connect. Add VITE_FIREBASE_CONFIG to the web project and build it again."}</p></div></div>
    );
  }
  if (user === undefined || (user && profileOk === null)) {
    return <div className="login"><span className="spinner" /></div>;
  }
  if (!user) return <SignIn />;
  if (!profileOk) return <ProfileSetup onDone={() => setProfileOk(true)} />;
  if (lockHash && !unlocked) return <LockScreen onUnlock={() => setUnlocked(true)} />;

  return (
    <div style={{ height: "100%", display: "flex", flexDirection: "column" }}>
      {!online && <div className="offline-bar">You're offline. Messages you send will go out when you're back online.</div>}
      {update?.state === "downloaded" && (
        <div className="update-bar"><Icon name="update" size={18} /><span style={{ flex: 1 }}>Version {update.version} is ready.</span>
          <button onClick={() => window.desktop?.installUpdate()}>Restart to update</button></div>
      )}
      <WebBar />
      <div style={{ flex: 1, minHeight: 0 }}><Home /></div>
    </div>
  );
}

export default function App() {
  return <ToastHost><Root /></ToastHost>;
}

export { session };
