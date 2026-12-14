// Filled in when the app is built (see .github/workflows/desktop.yml). The Firebase settings come
// from the same Firebase project as the Android app, so accounts and chats are shared.
function parse(raw) {
  try { return raw ? JSON.parse(raw) : null; } catch { return null; }
}
export const firebaseConfig = parse(import.meta.env.VITE_FIREBASE_CONFIG);
export const PUSH_URL = import.meta.env.VITE_PUSH_URL || "";
export const TURN_URLS = (import.meta.env.VITE_TURN_URLS || "").split(",").map((s) => s.trim()).filter(Boolean);
export const TURN_USER = import.meta.env.VITE_TURN_USER || "";
export const TURN_PASS = import.meta.env.VITE_TURN_PASS || "";
export const EMULATOR = import.meta.env.VITE_EMULATOR || "";
