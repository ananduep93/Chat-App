import { useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { uid } from "../lib/firebase.js";
import * as Repo from "../lib/repo.js";
import { nameOf, user } from "../lib/session.js";
import { call, accept, decline, hangUp, toggleMic, toggleCamera, startOutgoing, isBusy } from "../lib/calls.js";
import { useStore } from "../lib/store.js";
import { listTime, formatDuration } from "../lib/util.js";
import { Avatar, Icon, IconButton, useMenu, useToast } from "./common.jsx";

export function CallsList({ onOpen }) {
  const me = uid();
  const toast = useToast();
  const [log, setLog] = useState(null);
  const [openMenu, menu] = useMenu();
  useEffect(() => Repo.listenCallLog(setLog), []);
  const dial = (peer, video) => { if (isBusy()) toast("You're already in a call"); else startOutgoing(peer, video); };
  return (
    <>
      <div className="side-head"><h1>Calls</h1></div>
      <div className="list">
        {log === null && <div className="empty"><span className="spinner" /></div>}
        {log && !log.length && <div className="empty">Your voice and video calls show here. Start one from a chat with the call buttons at the top.</div>}
        {log?.map((c) => {
          const outgoing = c.callerId === me;
          const peer = outgoing ? c.calleeId : c.callerId;
          const missed = !outgoing && ["missed", "declined", "busy", "cancelled"].includes(c.status) && !c.answeredAt;
          const dur = c.answeredAt && c.endedAt > c.answeredAt ? formatDuration(c.endedAt - c.answeredAt) : "";
          const u = user(peer);
          return (
            <div key={c.id} className="row" onContextMenu={(e) => openMenu(e, [
              { label: "Message", icon: "chat", onClick: async () => onOpen(await Repo.openDirectChat(peer)) },
              { label: "Voice call", icon: "call", onClick: () => dial(peer, false) },
              { label: "Video call", icon: "video", onClick: () => dial(peer, true) },
              { label: "Remove from call log", icon: "delete", danger: true, onClick: () => Repo.deleteCallLog(c.id) },
            ])} onClick={async () => onOpen(await Repo.openDirectChat(peer))}>
              <Avatar name={nameOf(peer)} photo={u?.photoUrl} seed={peer} />
              <div className="body">
                <div className="name" style={missed ? { color: "var(--danger)" } : undefined}>{nameOf(peer)}</div>
                <div className="preview">
                  <Icon name={outgoing ? "outgoing" : "incoming"} size={16} style={{ color: missed ? "var(--danger)" : "var(--online)" }} />
                  {listTime(c.createdAt)}{dur && ` · ${dur}`}{c.video ? " · Video" : ""}
                </div>
              </div>
              <IconButton icon={c.video ? "video" : "call"} title={c.video ? "Video call" : "Voice call"} onClick={(e) => { e.stopPropagation(); dial(peer, c.video); }} />
            </div>
          );
        })}
      </div>
      {menu}
    </>
  );
}

function VideoEl({ stream, className, muted }) {
  const ref = useRef(null);
  useEffect(() => { if (ref.current && ref.current.srcObject !== stream) ref.current.srcObject = stream || null; }, [stream]);
  return <video ref={ref} className={className} autoPlay playsInline muted={muted} />;
}

function AudioEl({ stream }) {
  const ref = useRef(null);
  useEffect(() => { if (ref.current && ref.current.srcObject !== stream) ref.current.srcObject = stream || null; }, [stream]);
  return <audio ref={ref} autoPlay />;
}

export function CallOverlay() {
  const s = useStore(call, (x) => x);
  const [now, setNow] = useState(Date.now());
  useEffect(() => { const i = setInterval(() => setNow(Date.now()), 1000); return () => clearInterval(i); }, []);
  const u = user(s.peerUid);
  const name = nameOf(s.peerUid, "Chat App user");
  const showRemoteVideo = s.video && s.remoteVideo && s.remoteStream;
  const status = {
    calling: "Ringing…",
    incoming: s.video ? "Incoming video call" : "Incoming voice call",
    connecting: "Connecting…",
    connected: s.connectedAt ? formatDuration(now - s.connectedAt) : "Connected",
    ended: s.endReason || "Call ended",
  }[s.phase] || "";
  return createPortal(
    <div className={`call ${showRemoteVideo ? "has-video" : ""}`}>
      {showRemoteVideo ? <VideoEl stream={s.remoteStream} className="remote" /> : <AudioEl stream={s.remoteStream} />}
      {s.video && s.localStream && s.camOn && !s.noCamera && <VideoEl stream={s.localStream} className="local" muted />}
      <div className="info">
        {!showRemoteVideo && <Avatar name={name} photo={u?.photoUrl} seed={s.peerUid} size={120} />}
        <div className="n">{name}</div>
        <div className="s">{status}</div>
        {s.noCamera && s.video && s.phase !== "incoming" && <div className="s" style={{ fontSize: 13 }}>No camera found on this computer. They can still see and hear you over voice.</div>}
      </div>
      <div className="controls">
        {s.phase === "incoming" ? (
          <>
            <button className="cbtn end" title="Decline" onClick={decline}><Icon name="callEnd" size={28} /></button>
            <button className="cbtn ok" title="Answer" onClick={accept}><Icon name={s.video ? "video" : "call"} size={28} /></button>
          </>
        ) : s.phase === "ended" ? null : (
          <>
            <button className={`cbtn ${s.micOn ? "" : "off"}`} title={s.micOn ? "Mute" : "Unmute"} onClick={toggleMic}><Icon name={s.micOn ? "mic" : "micoff"} size={26} /></button>
            {s.video && !s.noCamera && <button className={`cbtn ${s.camOn ? "" : "off"}`} title={s.camOn ? "Turn camera off" : "Turn camera on"} onClick={toggleCamera}><Icon name={s.camOn ? "video" : "videoOff"} size={26} /></button>}
            <button className="cbtn end" title="End call" onClick={hangUp}><Icon name="callEnd" size={28} /></button>
          </>
        )}
      </div>
    </div>,
    document.body,
  );
}
