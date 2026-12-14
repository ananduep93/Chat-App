import { useEffect, useMemo, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { uid } from "../lib/firebase.js";
import * as Repo from "../lib/repo.js";
import { session, nameOf, user } from "../lib/session.js";
import { useStore } from "../lib/store.js";
import { listTime, argbToCss, timeOf, dayLabel } from "../lib/util.js";
import { Avatar, Icon, IconButton, Dialog, Confirm, useMenu, useToast, useBlobUrl, pickFiles } from "./common.jsx";

export const STATUS_COLORS = [0xFF1976F3, 0xFF00A3FF, 0xFFD81B60, 0xFF1E88E5, 0xFFF4511E, 0xFF6D4C41, 0xFF37474F, 0xFFC0CA33];

function useGroups() {
  const statuses = useStore(session, (s) => s.statuses);
  return useMemo(() => {
    const me = uid();
    const by = new Map();
    for (const s of statuses) { if (!by.has(s.userId)) by.set(s.userId, []); by.get(s.userId).push(s); }
    const mine = by.get(me) || [];
    by.delete(me);
    const others = [...by.entries()].map(([userId, list]) => ({ userId, list, last: list[list.length - 1].createdAt, unseen: list.some((x) => !x.viewers.includes(me)) }))
      .sort((a, b) => b.last - a.last);
    return { mine, unseen: others.filter((g) => g.unseen), seen: others.filter((g) => !g.unseen) };
  }, [statuses]);
}

export function UpdatesList() {
  const me = useStore(session, (s) => s.me);
  useStore(session, (s) => s.users);
  const { mine, unseen, seen } = useGroups();
  const [viewing, setViewing] = useState(null);
  const [composing, setComposing] = useState(false);
  const [photo, setPhoto] = useState(null);
  const [openMenu, menu] = useMenu();
  const addMenu = (e) => openMenu(e, [
    { label: "Text", icon: "text", onClick: () => setComposing(true) },
    { label: "Photo", icon: "image", onClick: async () => { const [f] = await pickFiles({ accept: "image/*" }); if (f) setPhoto(f); } },
  ]);
  const order = [...unseen, ...seen];
  return (
    <>
      <div className="side-head"><h1>Updates</h1><IconButton icon="plus" title="New status" onClick={addMenu} /></div>
      <div className="list">
        <div className="section-label">Status</div>
        <div className="row" onClick={(e) => (mine.length ? setViewing({ userId: uid(), queue: [uid()] }) : addMenu(e))}>
          <div className={mine.length ? "ring seen" : ""}><Avatar name={me?.name} photo={me?.photoUrl} seed={uid()} size={mine.length ? 42 : 46} /></div>
          <div className="body">
            <div className="name">My status</div>
            <div className="preview">{mine.length ? `${mine.length} update${mine.length > 1 ? "s" : ""} · ${listTime(mine[mine.length - 1].createdAt)}` : "Click to add a status update"}</div>
          </div>
          <IconButton icon="plus" title="Add" onClick={(e) => { e.stopPropagation(); addMenu(e); }} />
        </div>
        {unseen.length > 0 && <div className="section-label">Recent updates</div>}
        {unseen.map((g) => <StatusRow key={g.userId} g={g} onOpen={() => setViewing({ userId: g.userId, queue: order.map((x) => x.userId) })} />)}
        {seen.length > 0 && <div className="section-label">Viewed updates</div>}
        {seen.map((g) => <StatusRow key={g.userId} g={g} seen onOpen={() => setViewing({ userId: g.userId, queue: order.map((x) => x.userId) })} />)}
        {!unseen.length && !seen.length && <div className="empty">Status updates from people you chat with show here. They disappear after 24 hours.</div>}
      </div>
      {menu}
      {viewing && <StatusViewer start={viewing.userId} queue={viewing.queue} onClose={() => setViewing(null)} />}
      {composing && <TextStatus onClose={() => setComposing(false)} />}
      {photo && <PhotoStatus file={photo} onClose={() => setPhoto(null)} />}
    </>
  );
}

function StatusRow({ g, seen, onOpen }) {
  const u = user(g.userId);
  return (
    <div className="row" onClick={onOpen}>
      <div className={`ring ${seen ? "seen" : ""}`}><Avatar name={nameOf(g.userId)} photo={u?.photoUrl} seed={g.userId} size={42} /></div>
      <div className="body"><div className="name">{nameOf(g.userId)}</div><div className="preview">{listTime(g.last)}</div></div>
    </div>
  );
}

function StatusImage({ s }) {
  const { url, error } = useBlobUrl(s.mediaUrl);
  if (error) return <div className="txt" style={{ fontSize: 18 }}>This photo isn't available</div>;
  return url ? <img src={url} alt="" draggable={false} /> : <span className="spinner" />;
}

function StatusViewer({ start, queue, onClose }) {
  const me = uid();
  const statuses = useStore(session, (s) => s.statuses);
  const [who, setWho] = useState(start);
  const [idx, setIdx] = useState(() => {
    const list = statuses.filter((s) => s.userId === start);
    const firstUnseen = list.findIndex((s) => !s.viewers.includes(me));
    return start === me || firstUnseen < 0 ? 0 : firstUnseen;
  });
  const [prog, setProg] = useState(0);
  const [paused, setPaused] = useState(false);
  const [viewersOpen, setViewersOpen] = useState(false);
  const [del, setDel] = useState(null);
  const list = statuses.filter((s) => s.userId === who);
  const s = list[idx];
  const startAt = useRef(Date.now());
  const elapsed = useRef(0);
  const DURATION = s?.type === "image" ? 6000 : 5000;

  const next = () => {
    if (idx < list.length - 1) { setIdx(idx + 1); return; }
    const qi = queue.indexOf(who);
    const nextWho = queue.slice(qi + 1).find((q) => statuses.some((x) => x.userId === q));
    if (nextWho && who !== me) { setWho(nextWho); setIdx(0); } else onClose();
  };
  const prev = () => {
    if (idx > 0) { setIdx(idx - 1); return; }
    const qi = queue.indexOf(who);
    const prevWho = queue.slice(0, qi).reverse().find((q) => statuses.some((x) => x.userId === q));
    if (prevWho && who !== me) { setWho(prevWho); setIdx(0); }
  };

  useEffect(() => {
    if (!s) { if (!list.length) onClose(); else setIdx(Math.min(idx, list.length - 1)); return undefined; }
    Repo.markStatusViewed(s);
    startAt.current = Date.now();
    elapsed.current = 0;
    setProg(0);
    return undefined;
  }, [s?.id]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => {
    if (!s || paused || viewersOpen || del) { elapsed.current += 0; return undefined; }
    startAt.current = Date.now() - elapsed.current;
    const i = setInterval(() => {
      const e = Date.now() - startAt.current;
      elapsed.current = e;
      setProg(Math.min(1, e / DURATION));
      if (e >= DURATION) { clearInterval(i); next(); }
    }, 50);
    return () => clearInterval(i);
  }, [s?.id, paused, viewersOpen, del]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => {
    const k = (e) => {
      if (e.key === "Escape") onClose();
      if (e.key === "ArrowRight") next();
      if (e.key === "ArrowLeft") prev();
      if (e.key === " ") setPaused((p) => !p);
    };
    window.addEventListener("keydown", k);
    return () => window.removeEventListener("keydown", k);
  });

  if (!s) return null;
  const u = user(who);
  return createPortal(
    <div className="status-view" style={s.type === "text" ? { background: argbToCss(s.bgColor) } : undefined}>
      <div className="bars">{list.map((x, i) => <div key={x.id}><span style={{ width: `${i < idx ? 100 : i === idx ? prog * 100 : 0}%` }} /></div>)}</div>
      <div style={{ display: "flex", alignItems: "center", gap: 12, padding: "10px 16px" }}>
        <Avatar name={nameOf(who)} photo={u?.photoUrl} seed={who} size={38} />
        <div style={{ flex: 1 }}><div style={{ fontWeight: 600 }}>{who === me ? "My status" : nameOf(who)}</div><div style={{ fontSize: 12.5, opacity: .8 }}>{dayLabel(s.createdAt)}, {timeOf(s.createdAt)}</div></div>
        <button className="icon-btn" style={{ color: "#fff" }} title={paused ? "Play" : "Pause"} onClick={() => setPaused(!paused)}><Icon name={paused ? "play" : "pause"} /></button>
        {who === me && <button className="icon-btn" style={{ color: "#fff" }} title="Delete" onClick={() => setDel(s)}><Icon name="delete" /></button>}
        <button className="icon-btn" style={{ color: "#fff" }} title="Close (Esc)" onClick={onClose}><Icon name="close" /></button>
      </div>
      <div className="content" onMouseDown={() => setPaused(true)} onMouseUp={() => setPaused(false)}>
        {s.type === "image" ? <StatusImage s={s} /> : <div className="txt">{s.text}</div>}
        <div className="nav" style={{ left: 0 }} onClick={prev} />
        <div className="nav" style={{ right: 0 }} onClick={next} />
      </div>
      <div className="foot">
        {s.type === "image" && s.text && <div style={{ marginBottom: 8, fontSize: 16 }}>{s.text}</div>}
        {who === me && <button className="btn ghost" style={{ color: "#fff" }} onClick={() => setViewersOpen(true)}><Icon name="eye" size={18} /> {s.viewers.length}</button>}
      </div>
      {viewersOpen && (
        <Dialog title={`Viewed by ${s.viewers.length}`} onClose={() => setViewersOpen(false)} buttons={<button className="btn" onClick={() => setViewersOpen(false)}>Close</button>}>
          {s.viewers.length ? s.viewers.map((v) => <div key={v} className="check-row"><Avatar name={nameOf(v)} photo={user(v)?.photoUrl} seed={v} size={32} />{nameOf(v)}</div>) : <span style={{ color: "var(--muted)" }}>No views yet</span>}
        </Dialog>
      )}
      {del && <Confirm title="Delete this status update?" text="It will be deleted for everyone who got it." ok="Delete" danger onOk={() => { Repo.deleteStatus(del); }} onClose={() => setDel(null)} />}
    </div>,
    document.body,
  );
}

function TextStatus({ onClose }) {
  const [text, setText] = useState("");
  const [color, setColor] = useState(STATUS_COLORS[0]);
  useEffect(() => {
    const k = (e) => { if (e.key === "Escape") onClose(); };
    window.addEventListener("keydown", k);
    return () => window.removeEventListener("keydown", k);
  }, [onClose]);
  return createPortal(
    <div className="status-compose" style={{ background: argbToCss(color) }}>
      <div style={{ display: "flex", padding: 12 }}><button className="icon-btn" style={{ color: "#fff" }} title="Close" onClick={onClose}><Icon name="close" /></button></div>
      <textarea autoFocus placeholder="Type a status" value={text} maxLength={700} onChange={(e) => setText(e.target.value)} />
      <div className="bottom">
        {STATUS_COLORS.map((c) => <button key={c} className={`swatch ${c === color ? "on" : ""}`} style={{ background: argbToCss(c), borderColor: "#fff" }} title="Background colour" onClick={() => setColor(c)} />)}
        <div style={{ flex: 1 }} />
        <button className="send-btn" disabled={!text.trim()} title="Post" onClick={() => { Repo.postTextStatus(text.trim(), color); onClose(); }}><Icon name="send" /></button>
      </div>
    </div>,
    document.body,
  );
}

function PhotoStatus({ file, onClose }) {
  const toast = useToast();
  const [caption, setCaption] = useState("");
  const [busy, setBusy] = useState(false);
  const url = useMemo(() => URL.createObjectURL(file), [file]);
  useEffect(() => () => URL.revokeObjectURL(url), [url]);
  return (
    <Dialog wide title="New status" onClose={onClose} buttons={<>
      <button className="btn ghost" onClick={onClose}>Cancel</button>
      <button className="btn" disabled={busy} onClick={async () => {
        setBusy(true);
        try { await Repo.postImageStatus(file, caption.trim()); onClose(); } catch (e) { toast(e?.message || "Couldn't post the status"); setBusy(false); }
      }}>{busy ? "Posting…" : "Post"}</button>
    </>}>
      <img className="preview-media" src={url} alt="" />
      <input className="input" placeholder="Add a caption" value={caption} maxLength={700} onChange={(e) => setCaption(e.target.value)} />
      <p style={{ color: "var(--muted)", fontSize: 12.5 }}>People you chat with can see it for 24 hours.</p>
    </Dialog>
  );
}
