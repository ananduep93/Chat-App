export const ACCENTS = [
  { key: "ocean", label: "Ocean", light: "#1E6FD9", dark: "#4C8FEA", second: "#00B4D8" },
  { key: "teal", label: "Teal", light: "#00897B", dark: "#14A394", second: "#43C59E" },
  { key: "rose", label: "Rose", light: "#D6336C", dark: "#E5578A", second: "#F77F5E" },
  { key: "amber", label: "Amber", light: "#B45F06", dark: "#D9822B", second: "#E9B949" },
];
export const accentOf = (k) => ACCENTS.find((a) => a.key === k) || ACCENTS[0];

export function previewOf(type, text) {
  switch (type) {
    case "image": return "📷 " + (text || "Photo");
    case "video": return "🎬 " + (text || "Video");
    case "poll": return "📊 " + (text || "Poll");
    case "viewonce": return "1️⃣ Photo";
    case "voice": return "🎤 Voice message";
    case "document": return "📄 " + (text || "Document");
    case "location": return "📍 Location";
    case "sticker": return "🏷️ Sticker";
    case "deleted": return "🚫 This message was deleted";
    default: return text || "";
  }
}

export function disappearLabel(ms) {
  if (ms <= 0) return "Off";
  if (ms < 3600000) return `${Math.round(ms / 60000)} minutes`;
  if (ms < 86400000) return `${Math.round(ms / 3600000)} hours`;
  if (ms === 86400000) return "24 hours";
  return `${Math.round(ms / 86400000)} days`;
}

const pad = (n) => String(n).padStart(2, "0");
export function timeOf(ms) {
  if (!ms) return "";
  return new Date(ms).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
}
function dayStart(ms) { const d = new Date(ms); d.setHours(0, 0, 0, 0); return d.getTime(); }
export const sameDay = (a, b) => dayStart(a) === dayStart(b);
export function dayLabel(ms) {
  const today = dayStart(Date.now());
  const d = dayStart(ms);
  if (d === today) return "Today";
  if (today - d <= 86400000 + 3600000 && today > d) return "Yesterday";
  if (today - d < 6 * 86400000) return new Date(ms).toLocaleDateString([], { weekday: "long" });
  return new Date(ms).toLocaleDateString([], { day: "numeric", month: "short", year: "numeric" });
}
export function listTime(ms) {
  if (!ms) return "";
  const today = dayStart(Date.now());
  const d = dayStart(ms);
  if (d === today) return timeOf(ms);
  if (today - d <= 86400000 + 3600000 && today > d) return "Yesterday";
  if (today - d < 6 * 86400000) return new Date(ms).toLocaleDateString([], { weekday: "short" });
  return new Date(ms).toLocaleDateString([], { day: "numeric", month: "numeric", year: "2-digit" });
}
export function lastSeenText(u) {
  if (!u) return "";
  if (isOnlineNow(u)) return "online";
  if (!u.showLastSeen || !u.lastSeen) return "";
  return `last seen ${dayLabel(u.lastSeen).toLowerCase() === "today" ? "today" : dayLabel(u.lastSeen)} at ${timeOf(u.lastSeen)}`;
}
export const isOnlineNow = (u) => !!u && u.online && Date.now() - (u.lastSeen || 0) < 90000;

export function formatSize(n) {
  if (!n) return "";
  if (n < 1024) return `${n} B`;
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(0)} KB`;
  return `${(n / 1024 / 1024).toFixed(1)} MB`;
}
export function formatDuration(ms) {
  const s = Math.max(0, Math.round((ms || 0) / 1000));
  return `${Math.floor(s / 60)}:${pad(s % 60)}`;
}
export function initials(name) {
  const p = String(name || "?").trim().split(/\s+/).filter(Boolean);
  return ((p[0]?.[0] || "?") + (p[1]?.[0] || "")).toUpperCase();
}
export function avatarColor(seed) {
  const colors = ["#1E6FD9", "#00897B", "#D6336C", "#B45F06", "#7C4DFF", "#0097A7", "#C2185B", "#388E3C"];
  let h = 0;
  for (const c of String(seed || "")) h = (h * 31 + c.charCodeAt(0)) | 0;
  return colors[Math.abs(h) % colors.length];
}
export function randomId(len = 20) {
  const chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
  const a = crypto.getRandomValues(new Uint8Array(len));
  return Array.from(a, (x) => chars[x % chars.length]).join("");
}
export function uuid() { return crypto.randomUUID(); }

// Android colour ints are 0xAARRGGBB (possibly negative when read back from Firestore as signed 32-bit).
export function argbToCss(n) {
  if (!n) return "transparent";
  const v = Number(n) >>> 0;
  const a = ((v >>> 24) & 255) / 255;
  const r = (v >>> 16) & 255, g = (v >>> 8) & 255, b = v & 255;
  return a >= 1 || a === 0 ? `rgb(${r}, ${g}, ${b})` : `rgba(${r}, ${g}, ${b}, ${a.toFixed(3)})`;
}
