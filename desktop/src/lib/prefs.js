import { createStore } from "./store.js";

const KEY = "chatapp.prefs";
const defaults = {
  theme: "system", // system | light | dark
  accent: "ocean",
  fontScale: 1,
  enterToSend: true,
  wallpaper: 0, // colour as number, 0 = default
  wallpaperImage: "", // data URL
  notifications: true,
  notifyPreview: true,
  notifySound: true,
  groupNotifications: true,
  keepRunning: true,
  appLockHash: "", // SHA-256 of salt + PIN
  appLockSalt: "",
  mutedUntil: {}, // chatId -> ms (0 = always) for "mute for 8 hours" etc.
};

function load() {
  try { return { ...defaults, ...JSON.parse(localStorage.getItem(KEY) || "{}") }; } catch { return { ...defaults }; }
}

export const prefs = createStore(load());
prefs.subscribe(() => {
  try { localStorage.setItem(KEY, JSON.stringify(prefs.get())); } catch { /* storage full */ }
});
export const setPref = (k, v) => prefs.patch({ [k]: v });

// ---------- drafts (per chat, kept on this computer) ----------
const DKEY = "chatapp.drafts";
function loadDrafts() { try { return JSON.parse(localStorage.getItem(DKEY) || "{}"); } catch { return {}; } }
export const drafts = createStore(loadDrafts());
let dt = null;
drafts.subscribe(() => {
  clearTimeout(dt);
  dt = setTimeout(() => { try { localStorage.setItem(DKEY, JSON.stringify(drafts.get())); } catch {} }, 400);
});
export function setDraft(chatId, text) {
  drafts.set((d) => {
    if ((d[chatId] || "") === text) return d;
    const n = { ...d };
    if (text.trim()) n[chatId] = text; else delete n[chatId];
    return n;
  });
}

// ---------- broadcast lists (kept on this computer, like on the phone) ----------
const BKEY = "chatapp.broadcasts";
function loadB() { try { return JSON.parse(localStorage.getItem(BKEY) || "[]"); } catch { return []; } }
export const broadcasts = createStore(loadB());
broadcasts.subscribe(() => { try { localStorage.setItem(BKEY, JSON.stringify(broadcasts.get())); } catch {} });

// Called on log out: drafts, broadcast lists, per-chat mute timers and the app lock belong to the account.
export function clearLocalData() {
  drafts.set({});
  broadcasts.set([]);
  prefs.patch({ appLockHash: "", appLockSalt: "", mutedUntil: {} });
  try { localStorage.removeItem(DKEY); localStorage.removeItem(BKEY); } catch {}
}
