// Voice and video calls over WebRTC. The signalling is the same as the phone app's
// (calls/{id} with offer/answer/status, plus callerCandidates / calleeCandidates), so the
// laptop can call a phone and a phone can call the laptop.
import { doc, getDoc, setDoc, updateDoc, addDoc, collection, onSnapshot, serverTimestamp } from "firebase/firestore";
import { db, uid } from "./firebase.js";
import { calls } from "./repo.js";
import { createStore } from "./store.js";
import { push } from "./push.js";
import { TURN_URLS, TURN_USER, TURN_PASS } from "../config.js";
import { tones } from "./tones.js";

// phase: idle | calling | incoming | connecting | connected | ended
export const call = createStore({
  phase: "idle", callId: "", peerUid: "", video: false, outgoing: false, micOn: true, camOn: true,
  connectedAt: 0, endReason: "", localStream: null, remoteStream: null, remoteVideo: false, noCamera: false,
});

let pc = null;
let listeners = [];
let timeout = null;
let pendingRemote = [];
let remoteSet = false;
let localTarget = null;
let localReady = false;
let pendingLocal = [];

const iceServers = () => {
  const s = [
    { urls: ["stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302", "stun:stun2.l.google.com:19302"] },
    { urls: "stun:stun.cloudflare.com:3478" },
  ];
  if (TURN_URLS.length) s.push({ urls: TURN_URLS, username: TURN_USER, credential: TURN_PASS });
  return s;
};

export const isBusy = () => !["idle", "ended"].includes(call.get().phase);

export function markStatus(callId, status) {
  const f = { status };
  if (status !== "accepted") f.endedAt = serverTimestamp();
  return updateDoc(doc(calls(), callId), f).catch((e) => console.warn("call status", e));
}

async function getMedia(video) {
  try {
    return { stream: await navigator.mediaDevices.getUserMedia({ audio: true, video: video ? { width: { ideal: 1280 }, height: { ideal: 720 } } : false }), noCamera: false };
  } catch (e) {
    if (!video) throw new Error("Chat App can't use your microphone. Check Windows Settings > Privacy > Microphone.");
    // No camera (or it's busy): carry on with sound only and still show the other person's video.
    const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
    return { stream, noCamera: true };
  }
}

function createPeer(callId, outgoing, stream, video) {
  pendingRemote = [];
  remoteSet = false;
  const mine = collection(db, "calls", callId, outgoing ? "callerCandidates" : "calleeCandidates");
  localTarget = mine;
  localReady = !outgoing;
  pendingLocal = [];
  const peer = new RTCPeerConnection({ iceServers: iceServers(), bundlePolicy: "max-bundle", rtcpMuxPolicy: "require" });
  peer.onicecandidate = (e) => {
    if (!e.candidate || localTarget !== mine) return;
    const data = { sdpMid: e.candidate.sdpMid, sdpMLineIndex: e.candidate.sdpMLineIndex, candidate: e.candidate.candidate };
    if (localReady) addDoc(mine, data).catch(() => {}); else pendingLocal.push(data);
  };
  peer.oniceconnectionstatechange = () => {
    const st = peer.iceConnectionState;
    if (st === "connected" || st === "completed") {
      tones.stop();
      clearTimeout(timeout);
      if (call.get().phase !== "connected") call.patch({ phase: "connected", connectedAt: Date.now() });
    } else if (st === "failed") {
      markStatus(callId, "ended");
      end("Connection lost");
    }
  };
  const remote = new MediaStream();
  call.patch({ remoteStream: remote });
  peer.ontrack = (e) => {
    remote.addTrack(e.track);
    if (e.track.kind === "video") call.patch({ remoteVideo: true, remoteStream: remote });
  };
  stream.getTracks().forEach((t) => peer.addTrack(t, stream));
  // Video call without a camera here: still receive the other person's video.
  if (video && !stream.getVideoTracks().length) peer.addTransceiver("video", { direction: "recvonly" });
  pc = peer;
  return peer;
}

function flushLocal() {
  localReady = true;
  const t = localTarget;
  if (!t) return;
  pendingLocal.forEach((c) => addDoc(t, c).catch(() => {}));
  pendingLocal = [];
}

function listenCandidates(callId, which) {
  listeners.push(onSnapshot(collection(db, "calls", callId, which), (s) => {
    s.docChanges().forEach((ch) => {
      if (ch.type !== "added") return;
      const d = ch.doc.data();
      const c = { sdpMid: d.sdpMid ?? null, sdpMLineIndex: d.sdpMLineIndex ?? 0, candidate: d.candidate || "" };
      if (remoteSet) pc?.addIceCandidate(c).catch(() => {}); else pendingRemote.push(c);
    });
  }));
}

function onRemoteSet() {
  remoteSet = true;
  pendingRemote.forEach((c) => pc?.addIceCandidate(c).catch(() => {}));
  pendingRemote = [];
}

function watchCall(callId) {
  listeners.push(onSnapshot(doc(calls(), callId), async (snap) => {
    if (!snap.exists()) return;
    const s = call.get();
    if (s.callId !== callId) return;
    switch (snap.get("status")) {
      case "accepted":
        if (s.outgoing && s.phase === "calling") {
          call.patch({ phase: "connecting" });
          tones.stop();
          const answer = snap.get("answer");
          if (answer && !remoteSet) {
            try { await pc?.setRemoteDescription({ type: "answer", sdp: answer.sdp }); onRemoteSet(); } catch (e) { console.error("answer failed", e); hangUp(); }
          }
        }
        break;
      case "declined": if (s.outgoing) end("Call declined"); break;
      case "busy": if (s.outgoing) end("Busy on another call"); break;
      case "missed": end(s.outgoing ? "No answer" : "Missed call"); break;
      case "cancelled": end("Call cancelled"); break;
      case "ended": end("Call ended"); break;
      default: break;
    }
  }));
}

export async function startOutgoing(peerUid, video) {
  if (isBusy()) return;
  const ref = doc(calls());
  call.set({ ...call.get(), phase: "calling", callId: ref.id, peerUid, video, outgoing: true, micOn: true, camOn: video, connectedAt: 0, endReason: "", remoteVideo: false, localStream: null, remoteStream: null, noCamera: false });
  window.desktop?.focusWindow();
  try {
    const { stream, noCamera } = await getMedia(video);
    call.patch({ localStream: stream, noCamera, camOn: video && !noCamera });
    const peer = createPeer(ref.id, true, stream, video);
    const offer = await peer.createOffer({ offerToReceiveAudio: true, offerToReceiveVideo: video });
    await peer.setLocalDescription(offer);
    const written = setDoc(ref, {
      callerId: uid(), calleeId: peerUid, video, status: "ringing", createdAt: serverTimestamp(),
      offer: { type: offer.type, sdp: offer.sdp },
    });
    flushLocal();
    listenCandidates(ref.id, "calleeCandidates");
    await written;
    push.call(ref.id);
    watchCall(ref.id);
    tones.ringback();
    timeout = setTimeout(() => {
      if (call.get().phase === "calling") {
        markStatus(ref.id, "missed");
        push.callEnded(ref.id);
        end("No answer");
      }
    }, 45000);
  } catch (e) {
    console.error("outgoing failed", e);
    markStatus(ref.id, "ended");
    end(e?.message?.startsWith("Chat App") ? e.message : "Call failed");
  }
}

export function prepareIncoming(callId, callerUid, video) {
  if (call.get().callId === callId && isBusy()) return;
  if (isBusy()) { markStatus(callId, "busy"); return; }
  call.set({ ...call.get(), phase: "incoming", callId, peerUid: callerUid, video, outgoing: false, micOn: true, camOn: video, connectedAt: 0, endReason: "", remoteVideo: false, localStream: null, remoteStream: null, noCamera: false });
  watchCall(callId);
  tones.ringtone();
  window.desktop?.focusWindow();
  window.desktop?.flash(true);
}

export async function accept() {
  const s = call.get();
  if (s.phase !== "incoming") return;
  tones.stop();
  window.desktop?.flash(false);
  call.patch({ phase: "connecting" });
  const ref = doc(calls(), s.callId);
  try {
    const { stream, noCamera } = await getMedia(s.video);
    call.patch({ localStream: stream, noCamera, camOn: s.video && !noCamera });
    const peer = createPeer(s.callId, false, stream, s.video);
    let offer = null;
    for (let i = 0; i < 20 && !offer; i++) {
      offer = (await getDoc(ref)).get("offer") || null;
      if (!offer) await new Promise((r) => setTimeout(r, 500));
    }
    if (!offer) throw new Error("No offer");
    await peer.setRemoteDescription({ type: "offer", sdp: offer.sdp });
    onRemoteSet();
    const answer = await peer.createAnswer();
    await peer.setLocalDescription(answer);
    await updateDoc(ref, { answer: { type: answer.type, sdp: answer.sdp }, status: "accepted", answeredAt: serverTimestamp() });
    listenCandidates(s.callId, "callerCandidates");
  } catch (e) {
    console.error("accept failed", e);
    markStatus(s.callId, "ended");
    end(e?.message?.startsWith("Chat App") ? e.message : "Call failed");
  }
}

export function decline() {
  const s = call.get();
  markStatus(s.callId, "declined");
  end("Call declined");
}

export function hangUp() {
  const s = call.get();
  if (s.phase === "calling") { markStatus(s.callId, "cancelled"); push.callEnded(s.callId); }
  else if (s.phase === "incoming") markStatus(s.callId, "declined");
  else if (s.phase === "connecting" || s.phase === "connected") markStatus(s.callId, "ended");
  end("Call ended");
}

export function toggleMic() {
  const on = !call.get().micOn;
  call.get().localStream?.getAudioTracks().forEach((t) => { t.enabled = on; });
  call.patch({ micOn: on });
}

export function toggleCamera() {
  const on = !call.get().camOn;
  call.get().localStream?.getVideoTracks().forEach((t) => { t.enabled = on; });
  call.patch({ camOn: on });
}

export function end(reason) {
  const s = call.get();
  if (s.phase === "ended" || s.phase === "idle") return;
  clearTimeout(timeout);
  tones.stop();
  window.desktop?.flash(false);
  listeners.forEach((u) => u());
  listeners = [];
  localTarget = null;
  pendingLocal = [];
  try { pc?.close(); } catch {}
  pc = null;
  s.localStream?.getTracks().forEach((t) => t.stop());
  call.patch({ phase: "ended", endReason: reason, localStream: null });
  setTimeout(() => { if (call.get().phase === "ended") call.patch({ phase: "idle", remoteStream: null, remoteVideo: false }); }, 1800);
}
