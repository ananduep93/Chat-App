// Live data for the signed-in user, shared by every screen (like Session.kt on the phone).
import { createStore } from "./store.js";
import { uid } from "./firebase.js";
import * as Repo from "./repo.js";
import { prefs } from "./prefs.js";
import { previewOf } from "./util.js";
import * as Web from "./web.js";
import { prepareIncoming, markStatus, isBusy, call } from "./calls.js";
import { tones } from "./tones.js";

export const session = createStore({ me: null, chats: [], users: {}, chatsLoaded: false, statuses: [], openChatId: "" });

let unsubs = [];
let usersUnsub = null;
let statusUnsub = null;
let userKey = "";
let statusKey = "";
const handledCalls = new Set();
const notified = new Set();
let startedAt = 0;
let heartbeat = null;

export const user = (id) => session.get().users[id];
/** The name to show for someone: their profile name, else their number. */
export function displayName(u, fallback = "Unknown") {
  if (!u) return fallback;
  if (u.uid && u.uid === uid()) return "You";
  return u.name || u.phone || fallback;
}
export const nameOf = (id, fallback) => displayName(user(id), fallback);

export function chatTitle(chat) {
  if (!chat) return "";
  if (chat.isGroup) return chat.name || "Group";
  const other = chat.members.find((m) => m !== uid()) || uid();
  if (other === uid()) return "You (message yourself)";
  return nameOf(other);
}
export function chatPhoto(chat) {
  if (!chat) return "";
  if (chat.isGroup) return chat.photoUrl;
  const other = chat.members.find((m) => m !== uid()) || uid();
  return user(other)?.photoUrl || "";
}
export const otherOf = (chat) => chat?.isGroup ? "" : (chat?.members.find((m) => m !== uid()) || uid());

function refreshUsers() {
  const { chats } = session.get();
  const ids = [...new Set([...chats.flatMap((c) => c.members), uid()])].sort();
  const key = ids.join(",");
  if (key !== userKey) {
    userKey = key;
    usersUnsub?.();
    usersUnsub = Repo.listenUsers(ids, (users) => session.patch({ users }));
  }
  // Updates (status): from people I chat with directly, plus mine.
  const people = [...new Set(chats.filter((c) => !c.isGroup).flatMap((c) => c.members))].sort();
  const sk = people.join(",");
  if (sk !== statusKey) {
    statusKey = sk;
    statusUnsub?.();
    statusUnsub = Repo.listenStatuses(people, (statuses) => session.patch({ statuses }));
  }
}

function isMuted(chat) {
  if (chat.mutedBy.includes(uid())) return true;
  const until = prefs.get().mutedUntil?.[chat.id];
  return until !== undefined && (until === 0 || until > Date.now());
}

function maybeNotify(chats) {
  const p = prefs.get();
  const me = session.get().me;
  for (const c of chats) {
    const lm = c.lastMessage;
    if (!lm || lm.senderId === uid() || !lm.messageId || notified.has(lm.messageId)) continue;
    if (lm.ts && lm.ts < startedAt) { notified.add(lm.messageId); continue; }
    if (!(c.unread[uid()] > 0)) continue;
    notified.add(lm.messageId);
    if (!p.notifications || isMuted(c)) continue;
    if (c.isGroup && !p.groupNotifications) continue;
    if ((me?.blocked || []).includes(lm.senderId)) continue;
    const focused = document.hasFocus() && document.visibilityState === "visible";
    if (focused && session.get().openChatId === c.id) continue;
    const sender = nameOf(lm.senderId, "Someone");
    const title = c.isGroup ? (c.name || "Group") : sender;
    const body = p.notifyPreview
      ? (c.isGroup ? `${sender}: ` : "") + (lm.type === "deleted" ? "This message was deleted" : previewOf(lm.type, lm.text))
      : "New message";
    if (p.notifySound) tones.message();
    if (!focused) window.desktop?.flash(true);
    try {
      // In the web app, a push to this browser shows it when the page is hidden (and always on iPhone).
      if (Web.isWeb && Web.pushOn() && (Web.isIOS || document.visibilityState !== "visible")) continue;
      Web.showNotification(title, { body, tag: c.id, silent: true, icon: "/icons/icon-192.png", data: { chatId: c.id } },
        () => { window.desktop?.focusWindow(); window.dispatchEvent(new CustomEvent("open-chat", { detail: c.id })); });
    } catch { /* notifications off */ }
  }
}

export function start() {
  stop();
  startedAt = Date.now() - 5000;
  unsubs.push(Repo.listenUser(uid(), (me) => session.patch({ me })));
  unsubs.push(Repo.listenChats((chats) => {
    session.patch({ chats, chatsLoaded: true });
    // Tell senders their messages reached this computer (double grey tick).
    for (const c of chats) {
      const last = c.lastMessage;
      if (last && last.senderId !== uid() && last.ts > (c.delivered[uid()] || 0)) Repo.markDelivered(c.id);
    }
    refreshUsers();
    maybeNotify(chats);
    const unread = chats.filter((c) => (c.unread[uid()] || 0) > 0 && !c.archivedBy.includes(uid())).length;
    window.desktop?.setUnread(unread);
  }));
  unsubs.push(Repo.listenIncomingCalls((list) => {
    const now = Date.now();
    const ids = new Set(list.map((c) => c.id));
    const cur = call.get();
    if (cur.phase === "incoming" && !ids.has(cur.callId)) { /* ended elsewhere: the call doc watcher handles it */ }
    for (const c of list) {
      if (handledCalls.has(c.id)) continue;
      handledCalls.add(c.id);
      if (c.createdAt && now - c.createdAt > 60000) { markStatus(c.id, "missed"); continue; }
      if (isBusy()) { markStatus(c.id, "busy"); continue; }
      prepareIncoming(c.id, c.callerId, c.video);
      if (!(Web.isWeb && Web.pushOn() && (Web.isIOS || document.visibilityState !== "visible"))) {
        Web.showNotification(`Incoming ${c.video ? "video" : "voice"} call`, { body: nameOf(c.callerId, "Someone"), tag: `call-${c.id}`, silent: true, requireInteraction: true, icon: "/icons/icon-192.png" },
          () => window.desktop?.focusWindow());
      }
    }
  }));
  Repo.cleanupMyExpiredStatuses();
  // Online / last seen: online while this window is open and in use, with a heartbeat.
  const beat = () => {
    const active = document.visibilityState === "visible";
    Repo.setOnline(active);
  };
  beat();
  heartbeat = setInterval(() => { if (document.visibilityState === "visible") Repo.setOnline(true); }, 60000);
  const vis = () => beat();
  document.addEventListener("visibilitychange", vis);
  window.addEventListener("beforeunload", offline);
  unsubs.push(() => { document.removeEventListener("visibilitychange", vis); window.removeEventListener("beforeunload", offline); });
}

function offline() { Repo.setOnline(false); }

export function stop() {
  unsubs.forEach((u) => u());
  unsubs = [];
  usersUnsub?.(); usersUnsub = null; userKey = "";
  statusUnsub?.(); statusUnsub = null; statusKey = "";
  clearInterval(heartbeat);
  session.set({ me: null, chats: [], users: {}, chatsLoaded: false, statuses: [], openChatId: "" });
}
