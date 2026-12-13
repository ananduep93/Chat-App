// Sends push notifications for Chat App without Cloud Functions (which need the paid Blaze plan).
//
// The phone calls POST /api/notify right after it saves a message or starts a call:
//   Authorization: Bearer <Firebase ID token of the signed-in user>
//   { "type": "message", "chatId": "...", "messageId": "..." }
//   { "type": "call",     "callId": "..." }
//   { "type": "call_end", "callId": "..." }
//
// The phone only names WHAT it sent. This function checks the token, reads the message or call
// itself from Firestore, checks that the caller really sent it, and decides who is notified.
// Each message or call is notified once (pushLog), so the endpoint can't be used to spam people.
//
// Environment variable (set in Vercel, never in the code):
//   FIREBASE_SERVICE_ACCOUNT  the whole JSON of a Firebase service account key

// Uses the modular firebase-admin API (the old `admin.apps` / `admin.firestore()` style is gone in v14).
// firebase-admin stays on v13: v14 pulls in an ES-module-only library (jose) that Vercel's Node
// runtime refuses to load, so the function would crash before it starts.

const { initializeApp, getApps, cert } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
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

/** Sends a data message to every phone of a user and removes tokens that no longer work. */
async function sendToUser(db, messaging, uid, data, ttlSeconds) {
  const ref = db.doc(`users/${uid}`);
  const snap = await ref.get();
  const tokens = (snap.get("fcmTokens") || []).filter((t) => typeof t === "string" && t);
  if (!tokens.length) return 0;
  const res = await messaging.sendEachForMulticast({
    tokens,
    data,
    android: { priority: "high", ttl: ttlSeconds * 1000 },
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

module.exports = async (req, res) => {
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
    } else {
      return res.status(400).json({ error: "bad request" });
    }
    return res.status(result[0]).json({ result: result[1] });
  } catch (e) {
    console.error(e);
    return res.status(500).json({ error: "server error" });
  }
};
