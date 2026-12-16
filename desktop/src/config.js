// Filled in when the app is built (see .github/workflows/desktop.yml). The Firebase settings come
// from the same Firebase project as the Android app, so accounts and chats are shared.
function parse(raw) {
  if (!raw) return null;
  try { return JSON.parse(raw); } catch { /* maybe the console snippet */ }
  // Also accept the "const firebaseConfig = { apiKey: "..." };" snippet Firebase console shows.
  const body = raw.slice(raw.indexOf("{"), raw.lastIndexOf("}") + 1)
    .replace(/([{,]\s*)([A-Za-z_][A-Za-z0-9_]*)\s*:/g, '$1"$2":')
    .replace(/,\s*}/g, "}");
  try { return JSON.parse(body); } catch { return null; }
}
export const firebaseConfig = parse(import.meta.env.VITE_FIREBASE_CONFIG);
export const PUSH_URL = import.meta.env.VITE_PUSH_URL || "";
export const TURN_URLS = (import.meta.env.VITE_TURN_URLS || "").split(",").map((s) => s.trim()).filter(Boolean);
export const TURN_USER = import.meta.env.VITE_TURN_USER || "";
export const TURN_PASS = import.meta.env.VITE_TURN_PASS || "";
// Web push key pair from Firebase console > Project settings > Cloud Messaging > Web Push certificates.
export const VAPID_KEY = import.meta.env.VITE_FIREBASE_VAPID_KEY || "";
export const EMULATOR = import.meta.env.VITE_EMULATOR || "";
