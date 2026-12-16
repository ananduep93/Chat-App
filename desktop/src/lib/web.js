// Things only the web version (the installable PWA for iPhone, Android and laptop browsers) needs:
// the service worker, "Add to Home Screen" detection, notifications and web push.
// The Windows app (Electron) never runs any of this: it has window.desktop instead.
import { doc, setDoc, updateDoc, arrayUnion, arrayRemove } from "firebase/firestore";
import { app, db, uid } from "./firebase.js";
import { VAPID_KEY } from "../config.js";

export const isWeb = typeof window !== "undefined" && !window.desktop;
const ua = typeof navigator !== "undefined" ? navigator.userAgent : "";
export const isIOS = /iPhone|iPad|iPod/.test(ua) || (/Macintosh/.test(ua) && navigator.maxTouchPoints > 1);
export const isStandalone = typeof window !== "undefined"
  && (window.matchMedia?.("(display-mode: standalone)").matches || navigator.standalone === true);
/** iPhone Safari only allows notifications once the app is added to the Home Screen (iOS 16.4+). */
export const needsHomeScreen = isWeb && isIOS && !isStandalone;
export const notificationsSupported = isWeb && typeof Notification !== "undefined" && "serviceWorker" in navigator && "PushManager" in window;
export const pushConfigured = !!VAPID_KEY;

let swReg = null;
let swReady = null;

/** Registers /sw.js (offline app shell + push). Safe to call more than once. */
export function registerServiceWorker() {
  if (!isWeb || !("serviceWorker" in navigator)) return Promise.resolve(null);
  if (location.protocol !== "https:" && location.hostname !== "localhost") return Promise.resolve(null);
  if (!swReady) {
    swReady = navigator.serviceWorker.register("/sw.js", { scope: "/" })
      .then((r) => { swReg = r; return r; })
      .catch(() => null);
    // A tap on a notification asks the open app to show that chat.
    navigator.serviceWorker.addEventListener("message", (e) => {
      if (e.data?.type === "open-chat" && e.data.chatId) window.dispatchEvent(new CustomEvent("open-chat", { detail: e.data.chatId }));
    });
  }
  return swReady;
}

/**
 * Shows a notification while the app is open. Android Chrome refuses `new Notification()` and
 * iPhone has no such constructor at all, so the service worker shows it when there is one.
 */
export async function showNotification(title, options, onClick) {
  if (typeof Notification === "undefined" || Notification.permission !== "granted") return;
  const reg = swReg || (isWeb ? await registerServiceWorker() : null);
  if (reg) {
    await reg.showNotification(title, { ...options, data: { ...(options.data || {}), chatId: options.data?.chatId || "" } }).catch(() => {});
    return;
  }
  try {
    const n = new Notification(title, options);
    if (onClick) n.onclick = onClick;
  } catch { /* not allowed here */ }
}

const TOKEN_KEY = "chatapp.webPushToken";
/** True when this browser is registered for push, so the push server will show notifications. */
export const pushOn = () => isWeb && !!localStorage.getItem(TOKEN_KEY);

/**
 * Asks for permission (must be called from a tap on iPhone) and registers this browser for
 * push notifications. The token is saved next to the phone's tokens (users/{uid}.fcmTokens),
 * so the existing push server reaches it like a phone. Returns "on", "denied", "unsupported"
 * or "error".
 */
export async function enablePush() {
  if (!notificationsSupported) return "unsupported";
  let perm = Notification.permission;
  if (perm === "default") perm = await Notification.requestPermission();
  if (perm !== "granted") return "denied";
  if (!pushConfigured || !app || !uid()) return "on"; // notifications while open still work
  try {
    const reg = await registerServiceWorker();
    if (!reg) return "error";
    const { getMessaging, getToken, isSupported } = await import("firebase/messaging");
    if (!(await isSupported())) return "unsupported";
    const token = await getToken(getMessaging(app), { vapidKey: VAPID_KEY, serviceWorkerRegistration: reg });
    if (!token) return "error";
    const old = localStorage.getItem(TOKEN_KEY);
    const ref = doc(db, "users", uid());
    if (old && old !== token) await updateDoc(ref, { fcmTokens: arrayRemove(old) }).catch(() => {});
    await setDoc(ref, { fcmTokens: arrayUnion(token) }, { merge: true });
    localStorage.setItem(TOKEN_KEY, token);
    return "on";
  } catch (e) {
    console.warn("Web push setup failed", e);
    return "error";
  }
}

/** Refreshes the saved token on start when permission was already given (tokens can change). */
export async function refreshPush() {
  if (notificationsSupported && Notification.permission === "granted") await enablePush();
}

/** On log out: stop push to this browser and take its token off the account. */
export async function disablePush() {
  const token = localStorage.getItem(TOKEN_KEY);
  localStorage.removeItem(TOKEN_KEY);
  if (!token || !isWeb) return;
  try {
    if (uid()) await updateDoc(doc(db, "users", uid()), { fcmTokens: arrayRemove(token) });
  } catch { /* offline: the push server drops dead tokens by itself */ }
  try {
    const { getMessaging, deleteToken } = await import("firebase/messaging");
    await deleteToken(getMessaging(app));
  } catch { /* already gone */ }
}
