// Sends push notifications for Chat App without Cloud Functions (which need the paid Blaze plan).
//
// The phone calls POST /api/notify right after it saves a message or starts a call:
//   Authorization: Bearer <Firebase ID token of the signed-in user>
//   { "type": "message", "chatId": "...", "messageId": "..." }
//   { "type": "call",     "callId": "..." }
//   { "type": "call_end", "callId": "..." }
//   { "type": "opened",   "chatId": "...", "messageId": "..." }   view-once photo was opened
//   { "type": "vote",     "chatId": "...", "messageId": "...", "option": 0 }   poll vote, -1 takes it back
//
// The phone only names WHAT it sent. This function checks the token, reads the message or call
// itself from Firestore, checks that the caller really sent it, and decides who is notified.
// Each message or call is notified once (pushLog), so the endpoint can't be used to spam people.
//
// Environment variables (set in Vercel, never in the code):
//   FIREBASE_SERVICE_ACCOUNT  the whole JSON of a Firebase service account key
//   WEB_ORIGINS               optional: extra web app addresses allowed to call this (CORS)

// Uses the modular firebase-admin API (the old `admin.apps` / `admin.firestore()` style is gone in v14).
// firebase-admin stays on v13: v14 pulls in an ES-module-only library (jose) that Vercel's Node
// runtime refuses to load, so the function would crash before it starts.

const { initializeApp, getApps, cert } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue, FieldPath } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

const ID = /^[A-Za-z0-9_-]{1,128}$/;
const MESSAGE_MAX_AGE_MS = 10 * 60 * 1000; // ignore requests for old messages
const CALL_MAX_AGE_MS = 60 * 1000;

function firebase() {
  const app = getApps()[0];
  if (app) return app;
  const raw = process.env.FIREBASE_SERVICE_ACCOUNT;
  if (!raw) throw new Error("FIREBASE_SERVICE_ACCOUNT is not set");
  return initializeApp({ credential: cert(JSON.parse(raw)) });
}

function preview(msg) {
  switch (msg.type) {
    case "image": return msg.viewOnce ? "1️⃣ Photo" : "📷 " + (msg.text || "Photo");
    case "video": return "🎬 " + (msg.text || "Video");
    case "poll": return "📊 " + (msg.text || "Poll");
    case "voice": return "🎤 Voice message";
    case "document": return "📄 " + (msg.fileName || "Document");
    case "sticker": return "🏷️ Sticker";
    case "location": return "📍 Location";
    default: return (msg.text || "").slice(0, 300);
  }
}

function millis(ts) {
  if (!ts) return 0;
  if (typeof ts.toMillis === "function") return ts.toMillis();
  return Number(ts) || 0;
}

/** Records that this item was notified. Returns false if it already was. */
async function firstTime(db, key) {
  try {
    await db.doc(`pushLog/${key}`).create({ at: FieldValue.serverTimestamp() });
    return true;
  } catch (e) {
    if (e.code === 6 || e.code === "already-exists" || /already exists/i.test(String(e.message))) return false;
    throw e;
  }
}

/** Sends a data message to every phone (and web app) of a user and removes tokens that no longer work. */
async function sendToUser(db, messaging, uid, data, ttlSeconds) {
  const ref = db.doc(`users/${uid}`);
  const snap = await ref.get();
  const tokens = (snap.get("fcmTokens") || []).filter((t) => typeof t === "string" && t);
  if (!tokens.length) return 0;
  const res = await messaging.sendEachForMulticast({
    tokens,
    data,
    android: { priority: "high", ttl: ttlSeconds * 1000 },
    // Web app tokens (iPhone Home Screen, Android Chrome, laptop browsers). Phones ignore this.
    webpush: { headers: { Urgency: "high", TTL: String(ttlSeconds) } },
  });
  const dead = [];
  res.responses.forEach((r, i) => {
    const code = r.error && r.error.code;
    if (code === "messaging/registration-token-not-registered" || code === "messaging/invalid-argument") dead.push(tokens[i]);
  });
  if (dead.length) await ref.update({ fcmTokens: FieldValue.arrayRemove(...dead) });
  return res.successCount;
}

async function onMessage(db, messaging, uid, chatId, messageId) {
  const [chatSnap, msgSnap] = await Promise.all([
    db.doc(`chats/${chatId}`).get(),
    db.doc(`chats/${chatId}/messages/${messageId}`).get(),
  ]);
  const chat = chatSnap.data();
  const msg = msgSnap.data();
  if (!chat || !msg) return [404, "not found"];
  const members = chat.members || [];
  if (!members.includes(uid) || msg.senderId !== uid) return [403, "not your message"];
  if (msg.type === "system") return [200, "skipped"];
  const sentAt = millis(msg.createdAt) || Number(msg.clientTs) || 0;
  if (Date.now() - sentAt > MESSAGE_MAX_AGE_MS) return [200, "too old"];
  if (!(await firstTime(db, `m_${chatId}_${messageId}`))) return [200, "already sent"];

  const sender = (await db.doc(`users/${uid}`).get()).data() || {};
  const isGroup = chat.type === "group";
  const muted = chat.mutedBy || [];
  const recipients = members.filter((m) => m !== uid && !muted.includes(m));
  let sent = 0;
  await Promise.all(recipients.map(async (to) => {
    const user = (await db.doc(`users/${to}`).get()).data() || {};
    if ((user.blocked || []).includes(uid)) return;
    sent += await sendToUser(db, messaging, to, {
      type: "message",
      chatId,
      senderId: uid,
      senderName: sender.name || "",
      senderPhone: sender.phone || "",
      isGroup: String(isGroup),
      chatName: isGroup ? chat.name || "" : "",
      body: preview(msg),
    }, 24 * 3600);
  }));
  return [200, `sent ${sent}`];
}

async function onCall(db, messaging, uid, callId) {
  const ref = db.doc(`calls/${callId}`);
  const call = (await ref.get()).data();
  if (!call) return [404, "not found"];
  if (call.callerId !== uid) return [403, "not your call"];
  if (call.status !== "ringing") return [200, "not ringing"];
  if (Date.now() - millis(call.createdAt) > CALL_MAX_AGE_MS) return [200, "too old"];
  if (!(await firstTime(db, `c_${callId}`))) return [200, "already sent"];

  const [caller, callee] = await Promise.all([
    db.doc(`users/${uid}`).get().then((s) => s.data() || {}),
    db.doc(`users/${call.calleeId}`).get().then((s) => s.data() || {}),
  ]);
  if ((callee.blocked || []).includes(uid)) {
    await ref.update({ status: "declined" });
    return [200, "blocked"];
  }
  const sent = await sendToUser(db, messaging, call.calleeId, {
    type: "call",
    callId,
    callerId: uid,
    callerName: caller.name || "",
    callerPhone: caller.phone || "",
    video: String(!!call.video),
  }, 30);
  return [200, `sent ${sent}`];
}

async function onCallEnd(db, messaging, uid, callId) {
  const call = (await db.doc(`calls/${callId}`).get()).data();
  if (!call) return [404, "not found"];
  if (call.callerId !== uid) return [403, "not your call"];
  if (!(await firstTime(db, `e_${callId}`))) return [200, "already sent"];
  const sent = await sendToUser(db, messaging, call.calleeId, { type: "call_end", callId }, 30);
  return [200, `sent ${sent}`];
}

/** Deletes a file saved in the database ("fs://<id>"): its chunks, then the file itself. */
async function deleteBlob(db, ref) {
  if (typeof ref !== "string" || !ref.startsWith("fs://")) return;
  const id = ref.slice(5);
  if (!ID.test(id)) return;
  const doc = db.doc(`blobs/${id}`);
  const chunks = await doc.collection("chunks").listDocuments();
  const batch = db.batch();
  chunks.forEach((c) => batch.delete(c));
  batch.delete(doc);
  await batch.commit();
}

// View once: the opened mark is kept by the server, so it holds even if the app is changed or
// the phone's write is refused. When everyone it was sent to has opened it, the photo itself is
// deleted, so nobody can open it again.
async function onOpened(db, uid, chatId, messageId) {
  const chatRef = db.doc(`chats/${chatId}`);
  const msgRef = db.doc(`chats/${chatId}/messages/${messageId}`);
  const [chatSnap, msgSnap] = await Promise.all([chatRef.get(), msgRef.get()]);
  const chat = chatSnap.data();
  const msg = msgSnap.data();
  if (!chat || !msg) return [404, "not found"];
  const members = chat.members || [];
  if (!members.includes(uid)) return [403, "not a member"];
  if (!msg.viewOnce) return [400, "not view once"];
  if (msg.senderId === uid) return [403, "own message"];

  if ((msg.openedBy || []).includes(uid) && !msg.mediaUrl) return [200, "already opened"];
  const openedBy = Array.from(new Set([...(msg.openedBy || []), uid]));
  const everyone = members.filter((m) => m !== msg.senderId).every((m) => openedBy.includes(m));
  const update = { openedBy: FieldValue.arrayUnion(uid) };
  if (everyone && msg.mediaUrl) Object.assign(update, { mediaUrl: "", text: "" });
  await msgRef.update(update);
  if (everyone && msg.mediaUrl) await deleteBlob(db, msg.mediaUrl);
  return [200, everyone ? "opened, photo removed" : "opened"];
}

// Polls: one vote per person, stored under their own id. Used when the phone's own write is refused.
async function onVote(db, uid, chatId, messageId, option) {
  const [chatSnap, msgSnap] = await Promise.all([
    db.doc(`chats/${chatId}`).get(),
    db.doc(`chats/${chatId}/messages/${messageId}`).get(),
  ]);
  const chat = chatSnap.data();
  const msg = msgSnap.data();
  if (!chat || !msg) return [404, "not found"];
  if (!(chat.members || []).includes(uid)) return [403, "not a member"];
  if (msg.type !== "poll" || msg.deletedForEveryone) return [400, "not a poll"];
  const count = (msg.pollOptions || []).length;
  if (!Number.isInteger(option) || option < -1 || option >= count) return [400, "bad option"];
  await msgSnap.ref.update(new FieldPath("votes", uid), option === -1 ? FieldValue.delete() : option);
  return [200, "voted"];
}

// The web app (a browser) may call this from another address than the phone apps, so browsers
// need CORS headers. Allowed: the Chat App web app on Vercel (its live and preview addresses) and
// any address listed in the WEB_ORIGINS environment variable (comma-separated, e.g. a custom domain).
// Every request still needs a valid Firebase sign-in token, so this only lets the web app reach it.
const WEB_APP = /^https:\/\/chat-app-web(-[a-z0-9-]+)?\.vercel\.app$/;
function allowOrigin(req, res) {
  const origin = req.headers.origin;
  if (!origin) return;
  const extra = (process.env.WEB_ORIGINS || "").split(",").map((s) => s.trim()).filter(Boolean);
  if (!WEB_APP.test(origin) && !extra.includes(origin)) return;
  res.setHeader("Access-Control-Allow-Origin", origin);
  res.setHeader("Vary", "Origin");
  res.setHeader("Access-Control-Allow-Methods", "POST, OPTIONS");
  res.setHeader("Access-Control-Allow-Headers", "Authorization, Content-Type");
  res.setHeader("Access-Control-Max-Age", "86400");
}

module.exports = async (req, res) => {
  allowOrigin(req, res);
  if (req.method === "OPTIONS") return res.status(204).end();
  if (req.method !== "POST") return res.status(405).json({ error: "POST only" });
  try {
    const app = firebase();
    const m = /^Bearer (.+)$/.exec(req.headers.authorization || "");
    if (!m) return res.status(401).json({ error: "sign-in token missing" });
    let uid;
    try {
      uid = (await getAuth(app).verifyIdToken(m[1])).uid;
    } catch {
      return res.status(401).json({ error: "bad sign-in token" });
    }

    const body = typeof req.body === "string" ? JSON.parse(req.body || "{}") : req.body || {};
    const db = getFirestore(app);
    const messaging = getMessaging(app);
    let result;
    if (body.type === "message" && ID.test(body.chatId || "") && ID.test(body.messageId || "")) {
      result = await onMessage(db, messaging, uid, body.chatId, body.messageId);
    } else if (body.type === "call" && ID.test(body.callId || "")) {
      result = await onCall(db, messaging, uid, body.callId);
    } else if (body.type === "call_end" && ID.test(body.callId || "")) {
      result = await onCallEnd(db, messaging, uid, body.callId);
    } else if (body.type === "opened" && ID.test(body.chatId || "") && ID.test(body.messageId || "")) {
      result = await onOpened(db, uid, body.chatId, body.messageId);
    } else if (body.type === "vote" && ID.test(body.chatId || "") && ID.test(body.messageId || "")) {
      result = await onVote(db, uid, body.chatId, body.messageId, body.option);
    } else {
      return res.status(400).json({ error: "bad request" });
    }
    return res.status(result[0]).json({ result: result[1] });
  } catch (e) {
    console.error(e);
    return res.status(500).json({ error: "server error" });
  }
};
