// Turns Firestore documents into plain objects, the same way the Android app reads them.
const EST = { serverTimestamps: "estimate" };

export function millis(v) {
  if (!v) return 0;
  if (typeof v.toMillis === "function") return v.toMillis();
  if (typeof v === "number") return v;
  return 0;
}
const strList = (v) => (Array.isArray(v) ? v.filter((x) => typeof x === "string") : []);
const millisMap = (v) => {
  const out = {};
  if (v && typeof v === "object") for (const [k, x] of Object.entries(v)) out[k] = millis(x);
  return out;
};

export function toUser(snap) {
  const d = snap.data(EST) || {};
  return {
    uid: snap.id,
    phone: d.phone || "",
    name: d.name || "",
    about: d.about || "",
    photoUrl: d.photoUrl || "",
    online: !!d.online,
    lastSeen: millis(d.lastSeen),
    showLastSeen: d.showLastSeen !== false,
    readReceipts: d.readReceipts !== false,
    blocked: strList(d.blocked),
  };
}

export function toChat(snap) {
  const d = snap.data(EST) || {};
  const lm = d.lastMessage;
  return {
    id: snap.id,
    type: d.type || "direct",
    isGroup: d.type === "group",
    members: strList(d.members),
    name: d.name || "",
    description: d.description || "",
    photoUrl: d.photoUrl || "",
    admins: strList(d.admins),
    createdBy: d.createdBy || "",
    lastMessage: lm ? { text: lm.text || "", type: lm.type || "text", senderId: lm.senderId || "", ts: millis(lm.ts), messageId: lm.messageId || "" } : null,
    updatedAt: millis(d.updatedAt),
    unread: millisMap(d.unread),
    delivered: millisMap(d.delivered),
    read: millisMap(d.read),
    typing: millisMap(d.typing),
    mutedBy: strList(d.mutedBy),
    pinnedBy: strList(d.pinnedBy),
    archivedBy: strList(d.archivedBy),
    clearedAt: millisMap(d.clearedAt),
    disappearAfter: typeof d.disappearAfter === "number" ? d.disappearAfter : 0,
  };
}

export function toMessage(snap, chatId) {
  const d = snap.data(EST) || {};
  const r = d.replyTo;
  const votes = {};
  if (d.votes && typeof d.votes === "object") for (const [k, v] of Object.entries(d.votes)) if (typeof v === "number") votes[k] = v;
  const reactions = {};
  if (d.reactions && typeof d.reactions === "object") for (const [k, v] of Object.entries(d.reactions)) if (typeof v === "string" && v) reactions[k] = v;
  return {
    id: snap.id,
    chatId,
    senderId: d.senderId || "",
    type: d.type || "text",
    text: d.text || "",
    mediaUrl: d.mediaUrl || "",
    fileName: d.fileName || "",
    fileSize: d.fileSize || 0,
    mimeType: d.mimeType || "",
    durationMs: d.durationMs || 0,
    lat: d.lat || 0,
    lng: d.lng || 0,
    replyTo: r ? { id: r.id || "", senderId: r.senderId || "", text: r.text || "", type: r.type || "text" } : null,
    createdAt: millis(d.createdAt) || d.clientTs || 0,
    deletedForEveryone: !!d.deletedForEveryone,
    deletedFor: strList(d.deletedFor),
    starredBy: strList(d.starredBy),
    reactions,
    forwarded: !!d.forwarded,
    edited: !!d.edited,
    pending: snap.metadata.hasPendingWrites,
    thumbUrl: d.thumbUrl || "",
    viewOnce: !!d.viewOnce,
    openedBy: strList(d.openedBy),
    expiresAt: d.expiresAt || 0,
    mentions: strList(d.mentions),
    pollOptions: strList(d.pollOptions),
    votes,
  };
}

export function toStatus(snap) {
  const d = snap.data(EST) || {};
  return {
    id: snap.id,
    userId: d.userId || "",
    type: d.type || "text",
    text: d.text || "",
    bgColor: typeof d.bgColor === "number" ? d.bgColor : 0xff1976f3,
    mediaUrl: d.mediaUrl || "",
    createdAt: millis(d.createdAt),
    expiresAt: millis(d.expiresAt),
    viewers: strList(d.viewers),
  };
}

export function toCallLog(snap) {
  const d = snap.data(EST) || {};
  return {
    id: snap.id,
    callerId: d.callerId || "",
    calleeId: d.calleeId || "",
    video: !!d.video,
    status: d.status || "ringing",
    createdAt: millis(d.createdAt),
    answeredAt: millis(d.answeredAt),
    endedAt: millis(d.endedAt),
    hiddenFor: strList(d.hiddenFor),
  };
}

/** Colour stored as a signed or unsigned 32-bit ARGB number → CSS colour. */
export function argbToCss(n) {
  const v = Number(n) >>> 0;
  const a = ((v >>> 24) & 255) / 255;
  return `rgba(${(v >>> 16) & 255}, ${(v >>> 8) & 255}, ${v & 255}, ${a || 1})`;
}
