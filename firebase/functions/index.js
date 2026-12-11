// Cloud Functions for Chat App.
// They send push notifications (new messages, incoming calls) so phones are alerted
// even when the app is closed, and delete status updates after 24 hours.

const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { setGlobalOptions, logger } = require("firebase-functions/v2");
const admin = require("firebase-admin");

admin.initializeApp();
setGlobalOptions({ maxInstances: 10 });
const db = admin.firestore();

function preview(msg) {
  switch (msg.type) {
    case "image": return "📷 " + (msg.text || "Photo");
    case "voice": return "🎤 Voice message";
    case "document": return "📄 " + (msg.fileName || "Document");
    case "location": return "📍 Location";
    default: return (msg.text || "").slice(0, 300);
  }
}

/** Sends a data message to every token of a user and removes tokens that no longer work. */
async function sendToUser(uid, data, ttlSeconds) {
  const ref = db.doc(`users/${uid}`);
  const snap = await ref.get();
  const tokens = (snap.get("fcmTokens") || []).filter(Boolean);
  if (!tokens.length) return;
  const res = await admin.messaging().sendEachForMulticast({
    tokens,
    data,
    android: { priority: "high", ttl: ttlSeconds * 1000 },
  });
  const dead = [];
  res.responses.forEach((r, i) => {
    const code = r.error && r.error.code;
    if (code === "messaging/registration-token-not-registered" || code === "messaging/invalid-argument") dead.push(tokens[i]);
  });
  if (dead.length) await ref.update({ fcmTokens: admin.firestore.FieldValue.arrayRemove(...dead) });
}

exports.notifyNewMessage = onDocumentCreated("chats/{chatId}/messages/{msgId}", async (event) => {
  const msg = event.data && event.data.data();
  if (!msg || msg.type === "system") return;
  const chatId = event.params.chatId;
  const [chatSnap, senderSnap] = await Promise.all([db.doc(`chats/${chatId}`).get(), db.doc(`users/${msg.senderId}`).get()]);
  const chat = chatSnap.data();
  if (!chat) return;
  const sender = senderSnap.data() || {};
  const isGroup = chat.type === "group";
  const recipients = (chat.members || []).filter((u) => u !== msg.senderId && !(chat.mutedBy || []).includes(u));

  await Promise.all(recipients.map(async (uid) => {
    const user = (await db.doc(`users/${uid}`).get()).data() || {};
    if ((user.blocked || []).includes(msg.senderId)) return;
    await sendToUser(uid, {
      type: "message",
      chatId,
      senderId: msg.senderId,
      senderName: sender.name || "",
      senderPhone: sender.phone || "",
      isGroup: String(isGroup),
      chatName: isGroup ? chat.name || "" : "",
      body: preview(msg),
    }, 24 * 3600);
  }));
});

exports.notifyIncomingCall = onDocumentCreated("calls/{callId}", async (event) => {
  const call = event.data && event.data.data();
  if (!call || call.status !== "ringing") return;
  const caller = (await db.doc(`users/${call.callerId}`).get()).data() || {};
  const callee = (await db.doc(`users/${call.calleeId}`).get()).data() || {};
  if ((callee.blocked || []).includes(call.callerId)) {
    await event.data.ref.update({ status: "declined" });
    return;
  }
  await sendToUser(call.calleeId, {
    type: "call",
    callId: event.params.callId,
    callerId: call.callerId,
    callerName: caller.name || "",
    callerPhone: caller.phone || "",
    video: String(!!call.video),
  }, 30);
});

exports.notifyCallEnded = onDocumentUpdated("calls/{callId}", async (event) => {
  const before = event.data.before.data();
  const after = event.data.after.data();
  if (before.status === "ringing" && ["cancelled", "missed", "ended"].includes(after.status)) {
    await sendToUser(after.calleeId, { type: "call_end", callId: event.params.callId }, 30);
  }
});

exports.cleanupStatuses = onSchedule("every 60 minutes", async () => {
  const expired = await db.collection("statuses").where("expiresAt", "<", admin.firestore.Timestamp.now()).limit(400).get();
  const bucket = admin.storage().bucket();
  await Promise.all(expired.docs.map(async (d) => {
    const url = d.get("mediaUrl");
    if (url) {
      const m = /\/o\/([^?]+)/.exec(url);
      if (m) await bucket.file(decodeURIComponent(m[1])).delete().catch(() => {});
    }
    await d.ref.delete();
  }));
  logger.info(`Deleted ${expired.size} expired statuses`);
});
