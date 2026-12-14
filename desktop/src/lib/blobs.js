// Photos, voice notes and documents are stored inside Firestore (blobs/{id} + chunks), exactly
// like the Android app does, so both apps can open each other's files. Messages refer to a file
// as "fs://{id}". Downloaded files are kept in this computer's cache.
import { doc, collection, getDoc, Bytes, writeBatch, serverTimestamp } from "firebase/firestore";
import { db, uid } from "./firebase.js";

export const SCHEME = "fs://";
const CHUNK = 700 * 1024;
export const MAX_BYTES = 5 * 1024 * 1024;
const CACHE = "chatapp-blobs-v1";

export const isBlob = (ref) => typeof ref === "string" && ref.startsWith(SCHEME);
const idOf = (ref) => ref.slice(SCHEME.length);

const urls = new Map(); // id -> object URL
const inflight = new Map();

async function cachePut(id, blob) {
  try { const c = await caches.open(CACHE); await c.put(`/blob/${id}`, new Response(blob)); } catch { /* no cache */ }
}
async function cacheGet(id) {
  try { const c = await caches.open(CACHE); const r = await c.match(`/blob/${id}`); return r ? await r.blob() : null; } catch { return null; }
}
async function cacheDelete(id) {
  try { const c = await caches.open(CACHE); await c.delete(`/blob/${id}`); } catch {}
}

/**
 * Prepares bytes so they are saved in the same write as the message that uses them.
 * Returns { ref, addTo(batch) }.
 */
export async function stage(bytes, mime, name = "") {
  if (bytes.byteLength > MAX_BYTES) throw new Error(`Files up to ${MAX_BYTES / 1024 / 1024} MB can be sent`);
  const ref = doc(collection(db, "blobs"));
  const count = Math.max(1, Math.ceil(bytes.byteLength / CHUNK));
  const u8 = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  const blob = new Blob([u8], { type: mime || "application/octet-stream" });
  await cachePut(ref.id, blob);
  urls.set(ref.id, URL.createObjectURL(blob));
  return {
    ref: SCHEME + ref.id,
    addTo(batch) {
      batch.set(ref, { owner: uid(), mime: mime || "", name: String(name || "").slice(0, 200), size: u8.byteLength, chunks: count, createdAt: serverTimestamp() });
      for (let i = 0; i < count; i++) {
        batch.set(doc(ref, "chunks", String(i)), { data: Bytes.fromUint8Array(u8.subarray(i * CHUNK, Math.min(u8.byteLength, (i + 1) * CHUNK))) });
      }
    },
  };
}

/** Saves bytes and waits for the server. Returns "fs://id". */
export async function put(bytes, mime, name = "") {
  const s = await stage(bytes, mime, name);
  const b = writeBatch(db);
  s.addTo(b);
  await b.commit();
  return s.ref;
}

/** The file as a Blob, downloaded from the database the first time. */
export async function getBlob(ref, { keep = true } = {}) {
  if (!isBlob(ref)) {
    const r = await fetch(ref);
    return await r.blob();
  }
  const id = idOf(ref);
  const cached = await cacheGet(id);
  if (cached) return cached;
  if (inflight.has(id)) return inflight.get(id);
  const p = (async () => {
    const meta = await getDoc(doc(db, "blobs", id));
    if (!meta.exists()) throw new Error("This file is no longer available");
    const m = meta.data();
    const count = Number(m.chunks || 1);
    const parts = await Promise.all(
      Array.from({ length: count }, async (_, i) => {
        const s = await getDoc(doc(db, "blobs", id, "chunks", String(i)));
        const data = s.get("data");
        return data ? data.toUint8Array() : new Uint8Array(0);
      }),
    );
    const blob = new Blob(parts, { type: m.mime || "application/octet-stream" });
    if (keep) await cachePut(id, blob);
    return blob;
  })();
  inflight.set(id, p);
  try { return await p; } finally { inflight.delete(id); }
}

/** An object URL for showing the file in an <img>, <audio> or <video>. */
export async function objectUrl(ref) {
  if (!ref) return "";
  if (!isBlob(ref)) return ref;
  const id = idOf(ref);
  if (urls.has(id)) return urls.get(id);
  const blob = await getBlob(ref);
  const u = URL.createObjectURL(blob);
  urls.set(id, u);
  return u;
}

/** Downloads into memory and keeps no copy (view-once photos). */
export async function readOnce(ref) {
  const id = idOf(ref);
  const blob = await getBlob(ref, { keep: false });
  await cacheDelete(id);
  const u = urls.get(id);
  if (u) { URL.revokeObjectURL(u); urls.delete(id); }
  return blob;
}

/** Deletes a file I uploaded. */
export async function remove(ref) {
  if (!isBlob(ref)) return;
  const id = idOf(ref);
  cacheDelete(id);
  try {
    const meta = await getDoc(doc(db, "blobs", id));
    if (!meta.exists() || meta.get("owner") !== uid()) return;
    const count = Number(meta.get("chunks") || 1);
    const b = writeBatch(db);
    for (let i = 0; i < count; i++) b.delete(doc(db, "blobs", id, "chunks", String(i)));
    b.delete(doc(db, "blobs", id));
    await b.commit();
  } catch { /* already gone */ }
}

export async function clearCache() {
  urls.forEach((u) => URL.revokeObjectURL(u));
  urls.clear();
  try { await caches.delete(CACHE); } catch {}
}
