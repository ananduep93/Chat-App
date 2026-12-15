// Everything that reads and writes the shared Firebase database. Each write matches what the
// Android app does (see android/.../data/Repo.kt), so phone and laptop stay in step and the
// database rules accept both.
import {
  collection, doc, getDoc, getDocs, setDoc, updateDoc, addDoc, deleteDoc, writeBatch, query, where, orderBy,
  limitToLast, limit, onSnapshot, serverTimestamp, arrayUnion, arrayRemove, increment, deleteField, documentId,
  FieldPath, Timestamp,
} from "firebase/firestore";
import { db, uid } from "./firebase.js";
import { toUser, toChat, toMessage, toStatus, toCallLog } from "./models.js";
import { previewOf, disappearLabel, uuid } from "./util.js";
import * as Blobs from "./blobs.js";
import { push } from "./push.js";
import { compressImage, videoInfo } from "./media.js";

const users = () => collection(db, "users");
const chats = () => collection(db, "chats");
export const chatRef = (id) => doc(db, "chats", id);
const messages = (chatId) => collection(db, "chats", chatId, "messages");
export const calls = () => collection(db, "calls");
const statuses = () => collection(db, "statuses");

let onError = (msg) => console.warn(msg);
export function setErrorHandler(fn) { onError = fn; }
const warn = (what) => (e) => { console.warn(what, e); };

// ---------- listeners ----------
export function listenUser(id, cb) {
  return onSnapshot(doc(db, "users", id), (s) => cb(s.exists() ? toUser(s) : null), warn("user"));
}

/** Listens to many users at once (30 per query, like the phone). */
export function listenUsers(ids, cb) {
  const list = [...new Set(ids.filter(Boolean))].sort();
  if (!list.length) { cb({}); return () => {}; }
  const parts = [];
  const unsubs = [];
  for (let i = 0; i < list.length; i += 30) {
    const idx = parts.length;
    parts.push({});
    unsubs.push(onSnapshot(query(users(), where(documentId(), "in", list.slice(i, i + 30))), (s) => {
      const m = {};
      s.docs.forEach((d) => { m[d.id] = toUser(d); });
      parts[idx] = m;
      cb(Object.assign({}, ...parts));
    }, warn("users")));
  }
  return () => unsubs.forEach((u) => u());
}

export async function getUser(id) {
  try { const s = await getDoc(doc(db, "users", id)); return s.exists() ? toUser(s) : null; } catch { return null; }
}

export async function findUsersByPhones(phones) {
  const out = [];
  const list = [...new Set(phones.filter(Boolean))];
  for (let i = 0; i < list.length; i += 30) {
    try {
      const s = await getDocs(query(users(), where("phone", "in", list.slice(i, i + 30))));
      s.docs.forEach((d) => out.push(toUser(d)));
    } catch (e) { console.warn("phone lookup", e); }
  }
  return out.filter((u) => u.uid !== uid());
}

// ---------- profile ----------
export async function hasProfile() {
  try {
    const s = await getDoc(doc(db, "users", uid()));
    return !!(s.exists() && s.get("name"));
  } catch (e) {
    return e?.code === "unavailable"; // offline: assume yes so cached chats still open
  }
}

export async function getMyProfile() {
  try { const s = await getDoc(doc(db, "users", uid())); return s.exists() ? s.data() : null; } catch { return null; }
}

/** Creates or updates my profile. phone is only set when given (Google accounts type it in). */
export async function saveProfile({ name, about, photoFile, phone }) {
  const id = uid();
  if (!id) return;
  const data = { name: String(name || "").trim().slice(0, 40), online: true, lastSeen: serverTimestamp() };
  if (phone !== undefined) data.phone = phone;
  if (about != null) data.about = String(about).trim().slice(0, 140);
  if (photoFile) {
    const bytes = await compressImage(photoFile, 640);
    data.photoUrl = await Blobs.put(bytes, "image/jpeg", `${uuid()}.jpg`);
  }
  const ref = doc(db, "users", id);
  let exists = false;
  try { exists = (await getDoc(ref)).exists(); } catch { exists = true; }
  if (!exists) {
    data.createdAt = serverTimestamp();
    if (about == null) data.about = "Hey there! I am using Chat App.";
  }
  await setDoc(ref, data, { merge: true });
}

export function updateMe(fields) {
  if (!uid()) return Promise.resolve();
  return setDoc(doc(db, "users", uid()), fields, { merge: true }).catch(warn("updateMe"));
}

export function setOnline(online) {
  return updateMe({ online, lastSeen: serverTimestamp() });
}

export const setBlocked = (other, on) => updateMe({ blocked: on ? arrayUnion(other) : arrayRemove(other) });

// ---------- chats ----------
export function listenChats(cb) {
  return onSnapshot(query(chats(), where("members", "array-contains", uid())), (s) => cb(s.docs.map(toChat)), warn("chats"));
}

export const directChatId = (a, b) => [a, b].sort().join("_");

export async function openDirectChat(other) {
  const me = uid();
  const id = directChatId(me, other);
  const ref = chatRef(id);
  let exists = false;
  try { exists = (await getDoc(ref)).exists(); } catch { exists = false; }
  if (!exists) {
    setDoc(ref, {
      type: "direct", members: [me, other].sort(), createdBy: me,
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }, { merge: true }).catch(warn("openDirect"));
  }
  return id;
}

export async function createGroup(name, memberUids, photoFile) {
  const me = uid();
  const ref = doc(chats());
  let photoUrl = "";
  if (photoFile) photoUrl = await Blobs.put(await compressImage(photoFile, 640), "image/jpeg", `${uuid()}.jpg`);
  const members = [...new Set([...memberUids, me])];
  await setDoc(ref, {
    type: "group", name: name.trim().slice(0, 60), description: "", photoUrl, members, admins: [me],
    createdBy: me, createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  });
  sendSystem(ref.id, `created group "${name.trim()}"`);
  return ref.id;
}

export const updateGroup = (chatId, fields) => updateDoc(chatRef(chatId), fields).catch(warn("updateGroup"));

export async function setGroupPhoto(chatId, file) {
  const url = await Blobs.put(await compressImage(file, 640), "image/jpeg", `${uuid()}.jpg`);
  await updateDoc(chatRef(chatId), { photoUrl: url });
}

export function addMembers(chat, uids, names) {
  updateDoc(chatRef(chat.id), { members: arrayUnion(...uids) }).catch(warn("addMembers"));
  sendSystem(chat.id, `added ${names}`);
}

export function removeMember(chat, member, name) {
  updateDoc(chatRef(chat.id), { members: arrayRemove(member), admins: arrayRemove(member) }).catch(warn("removeMember"));
  sendSystem(chat.id, `removed ${name}`);
}

export const setAdmin = (chat, member, on) =>
  updateDoc(chatRef(chat.id), { admins: on ? arrayUnion(member) : arrayRemove(member) }).catch(warn("setAdmin"));

export function leaveGroup(chat) {
  const me = uid();
  sendSystem(chat.id, "left");
  const fields = { members: arrayRemove(me), admins: arrayRemove(me) };
  if (chat.admins.length === 1 && chat.admins[0] === me) {
    const next = chat.members.find((m) => m !== me);
    if (next) fields.admins = [next];
  }
  return updateDoc(chatRef(chat.id), fields).catch(warn("leave"));
}

const toggleIn = (chatId, field, on) =>
  updateDoc(chatRef(chatId), { [field]: on ? arrayUnion(uid()) : arrayRemove(uid()) }).catch(warn(field));
export const setMuted = (id, on) => toggleIn(id, "mutedBy", on);
export const setPinned = (id, on) => toggleIn(id, "pinnedBy", on);
export const setArchived = (id, on) => toggleIn(id, "archivedBy", on);

export function clearChat(chatId) {
  return updateDoc(chatRef(chatId), { [`clearedAt.${uid()}`]: serverTimestamp(), [`unread.${uid()}`]: 0 }).catch(warn("clear"));
}

export function markRead(chatId, sendReceipts) {
  if (!uid()) return;
  const f = { [`unread.${uid()}`]: 0, [`delivered.${uid()}`]: serverTimestamp() };
  if (sendReceipts) f[`read.${uid()}`] = serverTimestamp();
  updateDoc(chatRef(chatId), f).catch(warn("markRead"));
}

export function markDelivered(chatId) {
  if (!uid()) return;
  updateDoc(chatRef(chatId), { [`delivered.${uid()}`]: serverTimestamp() }).catch(warn("delivered"));
}

export function setTyping(chatId, typing) {
  if (!uid()) return;
  updateDoc(chatRef(chatId), { [`typing.${uid()}`]: typing ? Date.now() : 0 }).catch(() => {});
}

// ---------- messages ----------
export function listenMessages(chatId, max, cb) {
  return onSnapshot(
    query(messages(chatId), orderBy("createdAt"), limitToLast(max)),
    { includeMetadataChanges: true },
    (s) => cb(s.docs.map((d) => toMessage(d, chatId))),
    warn("messages"),
  );
}

export async function fetchAllMessages(chatId) {
  const s = await getDocs(query(messages(chatId), orderBy("createdAt"), limitToLast(5000)));
  return s.docs.map((d) => toMessage(d, chatId));
}

export function listenStarred(chatId, cb) {
  return onSnapshot(query(messages(chatId), where("starredBy", "array-contains", uid())), (s) => {
    cb(s.docs.map((d) => toMessage(d, chatId)).filter((m) => !m.deletedForEveryone).sort((a, b) => b.createdAt - a.createdAt));
  }, warn("starred"));
}

const replyMap = (m) => m ? ({
  id: m.id, senderId: m.senderId, type: m.type,
  text: ["text", "image", "document"].includes(m.type) ? m.text.slice(0, 200) : "",
}) : null;

/**
 * Saves a message and updates the chat's last message and unread counters in one batch. Not
 * awaited by callers: offline, Firestore queues the write and sends it later.
 */
export function sendMessage(chat, fields, previewText, files = []) {
  const me = uid();
  const ref = doc(messages(chat.id));
  const type = fields.type || "text";
  const data = { ...fields, senderId: me, createdAt: serverTimestamp(), clientTs: Date.now() };
  if (chat.disappearAfter > 0) data.expiresAt = Date.now() + chat.disappearAfter;
  const others = chat.members.filter((m) => m !== me);
  const chatUpdate = {
    lastMessage: { text: String(previewText || "").slice(0, 200), type, senderId: me, ts: serverTimestamp(), messageId: ref.id },
    updatedAt: serverTimestamp(),
    [`typing.${me}`]: 0,
    archivedBy: arrayRemove(...(others.length ? others : ["-"])),
  };
  others.forEach((o) => { chatUpdate[`unread.${o}`] = increment(1); });
  const batch = writeBatch(db);
  files.filter(Boolean).forEach((f) => f.addTo(batch));
  batch.set(ref, data);
  batch.update(chatRef(chat.id), chatUpdate);
  batch.commit()
    .then(() => push.message(chat.id, ref.id))
    .catch((e) => {
      console.error("send failed", e);
      onError(files.length ? "Couldn't send the file. Please try again." : "Couldn't send the message. Please try again.");
    });
  return ref.id;
}

export function sendText(chat, text, reply, { forwarded = false, mentions = [] } = {}) {
  return sendMessage(chat, { type: "text", text, replyTo: replyMap(reply), forwarded, mentions }, text);
}

export async function sendImage(chat, file, caption, reply, viewOnce = false) {
  const bytes = await compressImage(file, 1280);
  const staged = await Blobs.stage(bytes, "image/jpeg", `${uuid()}.jpg`);
  return sendMessage(
    chat,
    { type: "image", text: viewOnce ? "" : caption, mediaUrl: staged.ref, replyTo: replyMap(reply), viewOnce },
    viewOnce ? previewOf("viewonce", "") : previewOf("image", caption),
    [staged],
  );
}

export async function sendVideo(chat, file, caption, reply) {
  if (file.size > Blobs.MAX_BYTES) throw new Error(`Videos up to ${Blobs.MAX_BYTES / 1024 / 1024} MB can be sent. Try a shorter clip.`);
  const bytes = new Uint8Array(await file.arrayBuffer());
  const { thumb, durationMs } = await videoInfo(file);
  const mime = file.type || "video/mp4";
  const staged = await Blobs.stage(bytes, mime, file.name || `${uuid()}.mp4`);
  const t = thumb ? await Blobs.stage(thumb, "image/jpeg", `${uuid()}.jpg`) : null;
  return sendMessage(chat, {
    type: "video", text: caption, mediaUrl: staged.ref, thumbUrl: t ? t.ref : "", fileName: file.name, fileSize: file.size,
    mimeType: mime, durationMs, replyTo: replyMap(reply),
  }, previewOf("video", caption), [staged, t]);
}

/** Largest sticker we send, so stickers stay quick to load on phones. */
export const STICKER_MAX_BYTES = 1024 * 1024;

function stickerMime(bytes, fallback) {
  const s = (a, b) => String.fromCharCode(...bytes.slice(a, b));
  if (bytes.length > 12 && s(0, 4) === "RIFF" && s(8, 12) === "WEBP") return "image/webp";
  if (bytes.length > 6 && s(0, 3) === "GIF") return "image/gif";
  if (bytes.length > 8 && bytes[0] === 0x89 && s(1, 4) === "PNG") return "image/png";
  return /webp|gif|png/.test(fallback || "") ? fallback : "";
}

function isAnimatedWebp(bytes) {
  if (bytes.length < 21) return false;
  const s = (a, b) => String.fromCharCode(...bytes.slice(a, b));
  if (s(12, 16) === "VP8X" && (bytes[20] & 0x02)) return true;
  return s(0, Math.min(bytes.length, 256)).includes("ANIM");
}

/** Sends a sticker: a WebP (normal or animated), GIF or PNG shown without a bubble, like WhatsApp. */
export async function sendSticker(chat, file, reply) {
  if (file.size > STICKER_MAX_BYTES) throw new Error("Stickers up to 1 MB can be sent");
  const bytes = new Uint8Array(await file.arrayBuffer());
  const mime = stickerMime(bytes, file.type);
  if (!mime) throw new Error("That file isn't a sticker. Pick a .webp, .gif or .png file.");
  const animated = mime === "image/gif" || (mime === "image/webp" && isAnimatedWebp(bytes));
  const staged = await Blobs.stage(bytes, mime, `${uuid()}.${mime.split("/")[1]}`);
  return sendMessage(chat, {
    type: "sticker", text: "", mediaUrl: staged.ref, mimeType: mime, fileSize: bytes.length, animated,
    replyTo: replyMap(reply),
  }, previewOf("sticker", ""), [staged]);
}

export async function sendDocument(chat, file, reply) {
  if (file.size > Blobs.MAX_BYTES) throw new Error(`Files up to ${Blobs.MAX_BYTES / 1024 / 1024} MB can be sent`);
  const bytes = new Uint8Array(await file.arrayBuffer());
  const mime = file.type || "application/octet-stream";
  const staged = await Blobs.stage(bytes, mime, file.name);
  return sendMessage(chat, {
    type: "document", text: file.name, fileName: file.name, fileSize: file.size, mimeType: mime,
    mediaUrl: staged.ref, replyTo: replyMap(reply),
  }, previewOf("document", file.name), [staged]);
}

export async function sendVoice(chat, blob, durationMs, reply) {
  const bytes = new Uint8Array(await blob.arrayBuffer());
  const mime = (blob.type || "audio/webm").split(";")[0];
  const ext = mime.includes("mp4") ? "m4a" : mime.includes("ogg") ? "ogg" : "webm";
  const staged = await Blobs.stage(bytes, mime, `${uuid()}.${ext}`);
  return sendMessage(chat, { type: "voice", mediaUrl: staged.ref, durationMs, replyTo: replyMap(reply) }, previewOf("voice", ""), [staged]);
}

export function sendPoll(chat, question, options) {
  return sendMessage(chat, {
    type: "poll", text: question.slice(0, 300), pollOptions: options.map((o) => o.slice(0, 100)).slice(0, 10), votes: {},
  }, previewOf("poll", question));
}

export function forward(message, targets) {
  for (const chat of targets) {
    sendMessage(chat, {
      type: message.type, text: message.text, mediaUrl: message.mediaUrl, fileName: message.fileName,
      fileSize: message.fileSize, mimeType: message.mimeType, durationMs: message.durationMs,
      lat: message.lat, lng: message.lng, forwarded: true,
    }, previewOf(message.type, message.text));
  }
}

export function vote(chatId, m, option) {
  const takeBack = m.votes[uid()] === option;
  updateDoc(doc(messages(chatId), m.id), new FieldPath("votes", uid()), takeBack ? deleteField() : option)
    .catch((e) => { console.warn("vote refused, asking the server", e); push.vote(chatId, m.id, takeBack ? -1 : option); });
}

export const setStarred = (chatId, m, on) =>
  updateDoc(doc(messages(chatId), m.id), { starredBy: on ? arrayUnion(uid()) : arrayRemove(uid()) }).catch(warn("star"));

export function markOpened(chatId, m) {
  updateDoc(doc(messages(chatId), m.id), { openedBy: arrayUnion(uid()) }).catch(warn("opened"));
  push.opened(chatId, m.id);
}

export function sweepOpenedViewOnce(chat, list) {
  const me = uid();
  const others = chat.members.filter((x) => x !== me);
  if (!others.length) return;
  list.filter((m) => m.senderId === me && m.viewOnce && m.mediaUrl && !m.pending && others.every((o) => m.openedBy.includes(o)))
    .slice(0, 20)
    .forEach((m) => {
      updateDoc(doc(messages(chat.id), m.id), { mediaUrl: "", text: "" }).then(() => Blobs.remove(m.mediaUrl)).catch(() => {});
    });
}

export function setDisappearing(chat, afterMs) {
  updateDoc(chatRef(chat.id), { disappearAfter: afterMs }).catch(warn("disappear"));
  sendSystem(chat.id, afterMs <= 0
    ? "turned off disappearing messages"
    : `turned on disappearing messages. New messages will vanish after ${disappearLabel(afterMs)}`);
}

const swept = new Set();
export function sweepExpired(chat, list) {
  const now = Date.now();
  list.filter((m) => m.senderId === uid() && m.expiresAt > 0 && m.expiresAt <= now && !m.deletedForEveryone && !m.pending && !swept.has(m.id))
    .slice(0, 20)
    .forEach((m) => {
      swept.add(m.id);
      updateDoc(doc(messages(chat.id), m.id), { deletedForEveryone: true, text: "", mediaUrl: "", fileName: "" }).catch(() => {});
    });
}

export function sendSystem(chatId, text) {
  setDoc(doc(messages(chatId)), { type: "system", text, senderId: uid(), createdAt: serverTimestamp(), clientTs: Date.now() }).catch(warn("system"));
}

export function deleteForEveryone(chat, m) {
  updateDoc(doc(messages(chat.id), m.id), { deletedForEveryone: true, text: "", mediaUrl: "", fileName: "", reactions: {} }).catch(warn("delete"));
  if (chat.lastMessage?.messageId === m.id) updateDoc(chatRef(chat.id), { "lastMessage.text": "", "lastMessage.type": "deleted" }).catch(() => {});
}

export const deleteForMe = (chatId, m) =>
  updateDoc(doc(messages(chatId), m.id), { deletedFor: arrayUnion(uid()) }).catch(warn("deleteForMe"));

export function editText(chat, m, text) {
  updateDoc(doc(messages(chat.id), m.id), { text, edited: true }).catch(warn("edit"));
  if (chat.lastMessage?.messageId === m.id) updateDoc(chatRef(chat.id), { "lastMessage.text": text.slice(0, 200) }).catch(() => {});
}

export function react(chatId, m, emoji) {
  const remove = !emoji || m.reactions[uid()] === emoji;
  return updateDoc(doc(messages(chatId), m.id), { [`reactions.${uid()}`]: remove ? deleteField() : emoji }).catch(warn("react"));
}

// ---------- status ----------
export function listenStatuses(userIds, cb) {
  const ids = [...new Set([...userIds, uid()].filter(Boolean))];
  const parts = [];
  const unsubs = [];
  for (let i = 0; i < ids.length; i += 30) {
    const idx = parts.length;
    parts.push([]);
    unsubs.push(onSnapshot(query(statuses(), where("userId", "in", ids.slice(i, i + 30))), (s) => {
      parts[idx] = s.docs.map(toStatus);
      const now = Date.now();
      cb(parts.flat().filter((x) => x.expiresAt > now).sort((a, b) => a.createdAt - b.createdAt));
    }, warn("statuses")));
  }
  return () => unsubs.forEach((u) => u());
}

const in24h = () => Timestamp.fromMillis(Date.now() + 24 * 3600000);

export function postTextStatus(text, color) {
  return addDoc(statuses(), {
    userId: uid(), type: "text", text: text.slice(0, 700), bgColor: color,
    createdAt: serverTimestamp(), expiresAt: in24h(), viewers: [],
  }).catch(warn("status"));
}

export async function postImageStatus(file, caption) {
  const url = await Blobs.put(await compressImage(file, 1280), "image/jpeg", `${uuid()}.jpg`);
  await addDoc(statuses(), {
    userId: uid(), type: "image", text: caption.slice(0, 700), mediaUrl: url,
    createdAt: serverTimestamp(), expiresAt: in24h(), viewers: [],
  });
}

export function markStatusViewed(s) {
  if (s.userId === uid() || s.viewers.includes(uid())) return;
  updateDoc(doc(statuses(), s.id), { viewers: arrayUnion(uid()) }).catch(() => {});
}

export function deleteStatus(s) {
  deleteDoc(doc(statuses(), s.id)).catch(warn("deleteStatus"));
  if (s.mediaUrl) Blobs.remove(s.mediaUrl);
}

export async function cleanupMyExpiredStatuses() {
  if (!uid()) return;
  try {
    const s = await getDocs(query(statuses(), where("userId", "==", uid())));
    const now = Date.now();
    s.docs.map(toStatus).filter((x) => x.expiresAt > 0 && x.expiresAt < now).forEach(deleteStatus);
  } catch { /* offline */ }
}

// ---------- calls ----------
export function listenCallLog(cb) {
  let a = [], b = [];
  const emit = () => cb([...a, ...b].filter((c) => !c.hiddenFor.includes(uid())).sort((x, y) => y.createdAt - x.createdAt));
  const u1 = onSnapshot(query(calls(), where("callerId", "==", uid()), limit(100)), (s) => { a = s.docs.map(toCallLog); emit(); }, warn("calls out"));
  const u2 = onSnapshot(query(calls(), where("calleeId", "==", uid()), limit(100)), (s) => { b = s.docs.map(toCallLog); emit(); }, warn("calls in"));
  return () => { u1(); u2(); };
}

export function listenIncomingCalls(cb) {
  return onSnapshot(query(calls(), where("calleeId", "==", uid()), where("status", "==", "ringing")), (s) => cb(s.docs.map(toCallLog)), warn("incoming"));
}

export const deleteCallLog = (id) => updateDoc(doc(calls(), id), { hiddenFor: arrayUnion(uid()) }).catch(warn("hide call"));
