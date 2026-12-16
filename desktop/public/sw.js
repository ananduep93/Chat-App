// Chat App service worker (web version only).
// 1. Keeps the app's files so it opens fast and works offline (chats come from Firestore's own cache).
// 2. Shows push notifications sent by the push server (/push-server) through Firebase Cloud Messaging.
//    The server sends the same data-only messages it sends to phones; this file turns them into
//    notifications. iPhone requires every push to show a notification, so one is always shown.
const CACHE = "chatapp-web-v1";
const SHELL = ["/", "/index.html", "/manifest.webmanifest", "/icon.png", "/icons/icon-192.png", "/icons/apple-touch-icon.png"];

self.addEventListener("install", (e) => {
  e.waitUntil(caches.open(CACHE).then((c) => c.addAll(SHELL)).catch(() => {}).then(() => self.skipWaiting()));
});

self.addEventListener("activate", (e) => {
  e.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  );
});

self.addEventListener("fetch", (e) => {
  const req = e.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return; // Firebase, Google sign-in: never cached here
  if (url.pathname.startsWith("/__/")) return; // Firebase sign-in pages
  if (req.mode === "navigate") {
    // Newest app when online, the saved copy when offline.
    e.respondWith(
      fetch(req)
        .then((res) => { const copy = res.clone(); caches.open(CACHE).then((c) => c.put("/index.html", copy)); return res; })
        .catch(() => caches.match("/index.html").then((r) => r || caches.match("/"))),
    );
    return;
  }
  if (url.pathname.startsWith("/assets/") || url.pathname.startsWith("/icons/") || url.pathname === "/icon.png") {
    // Build files have a hash in their name, so a saved copy never goes stale.
    e.respondWith(
      caches.match(req).then((hit) => hit || fetch(req).then((res) => {
        if (res.ok) { const copy = res.clone(); caches.open(CACHE).then((c) => c.put(req, copy)); }
        return res;
      })),
    );
  }
});

function payloadOf(event) {
  try { return event.data ? event.data.json() : {}; } catch { return { data: { body: event.data && event.data.text() } }; }
}

async function anyVisibleClient() {
  const list = await self.clients.matchAll({ type: "window", includeUncontrolled: true });
  return list.some((c) => c.visibilityState === "visible");
}

const isApple = /iPhone|iPad|iPod|Macintosh/.test(self.navigator.userAgent) && /Safari/.test(self.navigator.userAgent) && !/Chrome|CriOS|Edg|Firefox/.test(self.navigator.userAgent);

self.addEventListener("push", (event) => {
  const p = payloadOf(event);
  const d = p.data || {};
  const n = p.notification || {};
  event.waitUntil((async () => {
    // While the app is on screen it shows new messages itself. iPhone still needs a notification
    // for every push, so there one is shown anyway (the app's own one has the same tag, so they merge).
    if (!isApple && (await anyVisibleClient())) return;
    let title = n.title || "Chat App";
    let body = n.body || d.body || "";
    let tag = d.chatId || "chatapp";
    const options = { icon: "/icons/icon-192.png", badge: "/icons/badge-72.png", data: { chatId: d.chatId || "" } };
    if (d.type === "message") {
      const isGroup = d.isGroup === "true";
      const sender = d.senderName || d.senderPhone || "Someone";
      title = isGroup ? (d.chatName || "Group") : sender;
      body = isGroup ? `${sender}: ${d.body || ""}` : (d.body || "New message");
    } else if (d.type === "call") {
      title = d.video === "true" ? "Incoming video call" : "Incoming voice call";
      body = d.callerName || d.callerPhone || "Someone is calling";
      tag = `call-${d.callId}`;
      options.requireInteraction = true;
      options.data = { callId: d.callId };
    } else if (d.type === "call_end") {
      // The caller hung up: replace the ringing notification.
      const old = await self.registration.getNotifications({ tag: `call-${d.callId}` });
      old.forEach((x) => x.close());
      // Only iPhone needs something on screen for every push; elsewhere just stop the ringing one.
      if (!isApple) return;
      title = "Call ended";
      body = "Open Chat App to see your calls";
      tag = `call-${d.callId}`;
      options.data = { callId: d.callId };
    }
    await self.registration.showNotification(title, { ...options, body, tag, renotify: true });
  })());
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const chatId = event.notification.data && event.notification.data.chatId;
  event.waitUntil((async () => {
    const list = await self.clients.matchAll({ type: "window", includeUncontrolled: true });
    const client = list[0];
    if (client) {
      if (chatId) client.postMessage({ type: "open-chat", chatId });
      return client.focus().catch(() => {});
    }
    return self.clients.openWindow(chatId ? `/#chat=${encodeURIComponent(chatId)}` : "/");
  })());
});
