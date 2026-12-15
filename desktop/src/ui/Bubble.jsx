import { memo, useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { uid } from "../lib/firebase.js";
import * as Blobs from "../lib/blobs.js";
import { timeOf, formatSize, formatDuration, avatarColor } from "../lib/util.js";
import { Icon, Ticks, RichText, useBlobUrl, useToast } from "./common.jsx";

export const REACTIONS = ["👍", "❤️", "😂", "😮", "😢", "🙏"];

/** Opens or saves a stored file through Windows. */
export async function openStored(ref, name, toast, save = false) {
  try {
    const blob = await Blobs.getBlob(ref);
    const data = new Uint8Array(await blob.arrayBuffer());
    if (!window.desktop) {
      const a = document.createElement("a");
      a.href = URL.createObjectURL(blob);
      a.download = name || "file";
      a.click();
      return;
    }
    if (save) { if (await window.desktop.saveFile(name || "file", data)) toast?.("Saved"); return; }
    const r = await window.desktop.openFile(name || "file", data);
    if (r === "blocked") {
      toast?.("Programs aren't opened for safety. Saving it instead.");
      await window.desktop.saveFile(name || "file", data);
    } else if (r !== "ok") toast?.("No app on this computer can open this file");
  } catch (e) {
    toast?.(e?.message || "Couldn't load this file");
  }
}

export function Viewer({ url, kind = "image", caption, title, onClose, onSave, protect }) {
  useEffect(() => {
    const k = (e) => { if (e.key === "Escape") onClose(); };
    window.addEventListener("keydown", k);
    if (protect) window.desktop?.setContentProtection(true);
    return () => { window.removeEventListener("keydown", k); if (protect) window.desktop?.setContentProtection(false); };
  }, [onClose, protect]);
  return createPortal(
    <div className="viewer" onContextMenu={(e) => protect && e.preventDefault()}>
      <div className="vt">
        <div style={{ flex: 1, fontWeight: 600 }}>{title}</div>
        {onSave && !protect && <button className="icon-btn" title="Save" onClick={onSave}><Icon name="download" /></button>}
        <button className="icon-btn" title="Close (Esc)" onClick={onClose}><Icon name="close" /></button>
      </div>
      <div className="vc" onClick={(e) => e.target === e.currentTarget && onClose()}>
        {!url ? <span className="spinner" /> : kind === "video"
          ? <video src={url} controls autoPlay />
          : <img src={url} alt="" draggable={!protect} />}
      </div>
      {caption && <div className="cap">{caption}</div>}
      {protect && <div className="cap" style={{ opacity: .7, fontSize: 13 }}>View once. This photo can't be saved, and it's gone when you close it.</div>}
    </div>,
    document.body,
  );
}

function MediaImage({ refUrl, onOpen }) {
  const { url, error } = useBlobUrl(refUrl);
  if (error) return <div className="media" style={{ display: "grid", placeItems: "center", color: "var(--muted)", fontSize: 13 }}>Photo not available</div>;
  return url ? <img className="media" src={url} alt="Photo" onClick={() => onOpen(url)} draggable={false} /> : <div className="media" style={{ display: "grid", placeItems: "center" }}><span className="spinner" /></div>;
}

function VideoThumb({ m, onOpen }) {
  const { url } = useBlobUrl(m.thumbUrl);
  return (
    <div className="media-wrap" onClick={onOpen} style={{ cursor: "pointer" }}>
      {url ? <img className="media" src={url} alt="Video" draggable={false} /> : <div className="media" style={{ width: 260, height: 160 }} />}
      <div className="play"><div><Icon name="play" size={30} /></div></div>
      {m.durationMs > 0 && <span className="dur">{formatDuration(m.durationMs)}</span>}
    </div>
  );
}

let playing = null;
function Voice({ m, mine, senderSeed }) {
  const { url, error } = useBlobUrl(m.mediaUrl);
  const audio = useRef(null);
  const [on, setOn] = useState(false);
  const [pos, setPos] = useState(0);
  const [dur, setDur] = useState(m.durationMs / 1000 || 0);
  useEffect(() => () => { audio.current?.pause(); }, []);
  const toggle = () => {
    const a = audio.current;
    if (!a) return;
    if (a.paused) { if (playing && playing !== a) playing.pause(); playing = a; a.play(); } else a.pause();
  };
  return (
    <div className="voice">
      <button className="pbtn" onClick={toggle} disabled={!url} title={on ? "Pause" : "Play"} style={{ background: mine ? "var(--accent)" : avatarColor(senderSeed) }}>
        {error ? <Icon name="close" size={20} /> : url ? <Icon name={on ? "pause" : "play"} /> : <span className="spinner" style={{ width: 16, height: 16, borderTopColor: "#fff" }} />}
      </button>
      <div className="track" onClick={(e) => {
        const a = audio.current;
        if (!a || !dur) return;
        const r = e.currentTarget.getBoundingClientRect();
        a.currentTime = ((e.clientX - r.left) / r.width) * dur;
      }}>
        <div style={{ width: `${dur ? (pos / dur) * 100 : 0}%` }} />
        <span style={{ left: `${dur ? (pos / dur) * 100 : 0}%` }} />
      </div>
      <span className="vt">{formatDuration((on || pos ? pos : dur) * 1000)}</span>
      {url && (
        <audio ref={audio} src={url} preload="metadata"
          onPlay={() => setOn(true)} onPause={() => setOn(false)} onEnded={() => { setOn(false); setPos(0); }}
          onTimeUpdate={(e) => setPos(e.currentTarget.currentTime)}
          onLoadedMetadata={(e) => { if (Number.isFinite(e.currentTarget.duration)) setDur(e.currentTarget.duration); }} />
      )}
    </div>
  );
}

function Poll({ m, members, onVote }) {
  const me = uid();
  const counts = m.pollOptions.map((_, i) => Object.values(m.votes).filter((v) => v === i).length);
  const total = Object.keys(m.votes).length;
  return (
    <div className="poll">
      <div className="q">📊 {m.text}</div>
      {m.pollOptions.map((o, i) => (
        <div key={i} className="opt" onClick={() => onVote(i)}>
          <div className="l">
            <span className={`c ${m.votes[me] === i ? "on" : ""}`}>{m.votes[me] === i && <Icon name="check" size={13} />}</span>
            <span className="n">{o}</span>
            <span style={{ color: "var(--muted)", fontSize: 12.5 }}>{counts[i]}</span>
          </div>
          <div className="bar"><div style={{ width: `${total ? (counts[i] / total) * 100 : 0}%` }} /></div>
        </div>
      ))}
      <div style={{ color: "var(--muted)", fontSize: 12, marginTop: 4 }}>
        {total ? `${total} of ${members} voted` : "No votes yet"} · Click an option to vote
      </div>
    </div>
  );
}

/** A sticker, drawn at a fixed size. Animated WebP and GIF play by themselves in the browser. */
function StickerImage({ refUrl }) {
  const { url, error } = useBlobUrl(refUrl);
  if (error) return <div className="sticker-img sticker-missing"><Icon name="emoji" size={32} /></div>;
  return url ? <img className="sticker-img" src={url} alt="Sticker" draggable={false} /> : <div className="sticker-img" />;
}

export const Bubble = memo(function Bubble({
  m, chat, first, delivery, senderName, senderSeed, replySender, highlight, mentionNames, selected,
  onMenu, onReply, onReactMenu, onQuote, onViewImage, onViewVideo, onVote, onViewOnce, onReactionsClick,
}) {
  const toast = useToast();
  const me = uid();
  const mine = m.senderId === me;
  const deleted = m.deletedForEveryone;
  const reacts = Object.values(m.reactions);
  const grouped = [...new Set(reacts)];
  const media = !deleted && (m.type === "image" && !m.viewOnce || m.type === "video");
  const others = chat.members.filter((x) => x !== me);

  let body;
  if (deleted) {
    body = <div className="deleted"><Icon name="block" size={16} />{mine ? "You deleted this message" : "This message was deleted"}</div>;
  } else if (m.type === "image" && m.viewOnce) {
    const opened = mine ? others.length > 0 && others.every((o) => m.openedBy.includes(o)) : m.openedBy.includes(me) || !m.mediaUrl;
    body = (
      <div className={`viewonce ${opened || mine ? "opened" : ""}`} onClick={() => !mine && !opened && onViewOnce(m)}>
        <Icon name="once" size={22} />{opened ? "Opened" : mine ? "Photo" : "Photo · click to view once"}
      </div>
    );
  } else if (m.type === "sticker") {
    body = <StickerImage refUrl={m.mediaUrl} />;
  } else if (m.type === "image") {
    body = <>
      <div className="media-wrap"><MediaImage refUrl={m.mediaUrl} onOpen={(url) => onViewImage(m, url)} /></div>
      {m.text && <span className="text"><RichText text={m.text} mentionNames={mentionNames} highlight={highlight} /></span>}
    </>;
  } else if (m.type === "video") {
    body = <>
      <VideoThumb m={m} onOpen={() => onViewVideo(m)} />
      {m.text && <span className="text"><RichText text={m.text} mentionNames={mentionNames} highlight={highlight} /></span>}
    </>;
  } else if (m.type === "document") {
    const ext = (m.fileName.split(".").pop() || "file").slice(0, 4);
    body = (
      <div className="doc" onClick={() => openStored(m.mediaUrl, m.fileName, toast)} title="Open">
        <div className="ext">{ext}</div>
        <div className="info"><div className="fname">{m.fileName || "Document"}</div><div className="fsize">{formatSize(m.fileSize)}</div></div>
        <button className="icon-btn" style={{ width: 32, height: 32 }} title="Save to this computer" onClick={(e) => { e.stopPropagation(); openStored(m.mediaUrl, m.fileName, toast, true); }}><Icon name="download" size={20} /></button>
      </div>
    );
  } else if (m.type === "voice") {
    body = <Voice m={m} mine={mine} senderSeed={senderSeed} />;
  } else if (m.type === "location") {
    body = (
      <a className="loc" href={`https://maps.google.com/?q=${m.lat},${m.lng}`} target="_blank" rel="noreferrer">
        <div className="map"><Icon name="location" size={40} /></div>
        <div className="addr">{m.text || "Shared location"} · open in Maps</div>
      </a>
    );
  } else if (m.type === "poll") {
    body = <Poll m={m} members={chat.members.length} onVote={(i) => onVote(m, i)} />;
  } else {
    body = <span className="text"><RichText text={m.text} mentionNames={mentionNames} highlight={highlight} /></span>;
  }

  const sticker = m.type === "sticker" && !deleted;
  const overlayMeta = media && !m.text;
  return (
    <div className={`msg ${mine ? "out" : ""} ${first ? "first" : ""} ${selected ? "selected" : ""} ${reacts.length ? "has-react" : ""} ${sticker ? "sticker" : ""}`} id={`m-${m.id}`}
      onContextMenu={(e) => onMenu(e, m)} onDoubleClick={() => !deleted && onReactMenu.quick(m)}>
      <div className="bubble">
        {chat.isGroup && !mine && first && <div className="sender" style={{ color: avatarColor(senderSeed) }}>{senderName}</div>}
        {m.forwarded && !deleted && <div className="fwd"><Icon name="forward" size={14} />Forwarded</div>}
        {m.replyTo && !deleted && (
          <div className="reply" onClick={() => onQuote(m.replyTo.id)}>
            <b>{replySender}</b><span>{m.replyTo.text || ({ image: "📷 Photo", video: "🎬 Video", voice: "🎤 Voice message", document: "📄 Document", poll: "📊 Poll", location: "📍 Location", sticker: "🏷️ Sticker" }[m.replyTo.type] || "Message")}</span>
          </div>
        )}
        {body}
        <span className={`meta ${overlayMeta ? "overlay" : ""}`}>
          {m.starredBy.includes(me) && <Icon name="star" size={12} />}
          {m.expiresAt > 0 && <Icon name="timer" size={12} />}
          {m.edited && !deleted && <span>Edited</span>}
          {timeOf(m.createdAt || Date.now())}
          {mine && !deleted && <Ticks state={delivery} />}
        </span>
        {reacts.length > 0 && (
          <div className="reactions" onClick={() => onReactionsClick(m)} title="See reactions">
            {grouped.slice(0, 3).join("")}{reacts.length > 1 && <span style={{ color: "var(--muted)", marginLeft: 2 }}>{reacts.length}</span>}
          </div>
        )}
        {!deleted && (
          <div className="bubble-actions">
            <button title="React" onClick={(e) => onReactMenu.open(e, m)}><Icon name="emoji" size={18} /></button>
            <button title="Reply" onClick={() => onReply(m)}><Icon name="reply" size={18} /></button>
          </div>
        )}
      </div>
    </div>
  );
});
