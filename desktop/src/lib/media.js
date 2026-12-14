// Photos are made smaller before sending, the same sizes and quality as the phone (JPEG 75%).

async function loadBitmap(file) {
  try { return await createImageBitmap(file, { imageOrientation: "from-image" }); } catch { /* fall back */ }
  const url = URL.createObjectURL(file);
  try {
    const img = new Image();
    img.src = url;
    await img.decode();
    return img;
  } finally { setTimeout(() => URL.revokeObjectURL(url), 1000); }
}

async function toJpeg(source, w, h, maxSide, quality = 0.75) {
  const scale = Math.min(1, maxSide / Math.max(w, h, 1));
  const cw = Math.max(1, Math.round(w * scale));
  const ch = Math.max(1, Math.round(h * scale));
  const canvas = document.createElement("canvas");
  canvas.width = cw;
  canvas.height = ch;
  const ctx = canvas.getContext("2d");
  ctx.fillStyle = "#fff"; // transparent PNGs get a white background, as on Android
  ctx.fillRect(0, 0, cw, ch);
  ctx.drawImage(source, 0, 0, cw, ch);
  const blob = await new Promise((r) => canvas.toBlob(r, "image/jpeg", quality));
  if (!blob) throw new Error("Could not read image");
  return new Uint8Array(await blob.arrayBuffer());
}

export async function compressImage(file, maxSide) {
  const bmp = await loadBitmap(file);
  const w = bmp.width || bmp.naturalWidth;
  const h = bmp.height || bmp.naturalHeight;
  try { return await toJpeg(bmp, w, h, maxSide); } finally { bmp.close?.(); }
}

/** First frame (as a small JPEG) and length of a video file. */
export async function videoInfo(file) {
  const url = URL.createObjectURL(file);
  const v = document.createElement("video");
  v.muted = true;
  v.preload = "metadata";
  v.src = url;
  try {
    await new Promise((res, rej) => { v.onloadeddata = res; v.onerror = () => rej(new Error("Couldn't read the video")); setTimeout(res, 8000); });
    const durationMs = Number.isFinite(v.duration) ? Math.round(v.duration * 1000) : 0;
    let thumb = null;
    if (v.videoWidth) {
      try {
        v.currentTime = 0.01;
        await new Promise((res) => { v.onseeked = res; setTimeout(res, 2000); });
        thumb = await toJpeg(v, v.videoWidth, v.videoHeight, 480, 0.7);
      } catch { thumb = null; }
    }
    return { thumb, durationMs };
  } catch {
    return { thumb: null, durationMs: 0 };
  } finally {
    URL.revokeObjectURL(url);
  }
}

/** Records a voice note. AAC in MP4 (like the phone) when this computer can, otherwise Opus. */
export function voiceMime() {
  const options = ["audio/mp4;codecs=mp4a.40.2", "audio/mp4", "audio/webm;codecs=opus", "audio/ogg;codecs=opus", "audio/webm"];
  return options.find((t) => window.MediaRecorder?.isTypeSupported?.(t)) || "";
}

export async function startRecording() {
  const stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } });
  const mimeType = voiceMime();
  const rec = new MediaRecorder(stream, mimeType ? { mimeType, audioBitsPerSecond: 64000 } : undefined);
  const parts = [];
  const started = Date.now();
  rec.ondataavailable = (e) => { if (e.data?.size) parts.push(e.data); };
  rec.start(250);
  const stopTracks = () => stream.getTracks().forEach((t) => t.stop());
  return {
    started,
    stream,
    /** Stops and returns { blob, durationMs }. */
    stop() {
      return new Promise((resolve) => {
        rec.onstop = () => {
          stopTracks();
          resolve({ blob: new Blob(parts, { type: (rec.mimeType || mimeType || "audio/webm").split(";")[0] }), durationMs: Date.now() - started });
        };
        try { rec.stop(); } catch { stopTracks(); resolve({ blob: new Blob(parts), durationMs: Date.now() - started }); }
      });
    },
    cancel() { try { rec.stop(); } catch {} stopTracks(); },
  };
}

export function readAsDataUrl(file) {
  return new Promise((res, rej) => { const r = new FileReader(); r.onload = () => res(r.result); r.onerror = rej; r.readAsDataURL(file); });
}
