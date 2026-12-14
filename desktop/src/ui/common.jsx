import { useEffect, useRef, useState, createContext, useContext, useCallback } from "react";
import { createPortal } from "react-dom";
import * as Blobs from "../lib/blobs.js";
import { initials, avatarColor } from "../lib/util.js";

// ---------- icons (Material Symbols paths) ----------
const P = {
  chat: "M4 4h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H7l-4 4V6a2 2 0 0 1 1-2Z",
  status: "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2Zm0 4a6 6 0 1 1-6 6 6 6 0 0 1 6-6Z",
  call: "M6.6 10.8a15.1 15.1 0 0 0 6.6 6.6l2.2-2.2a1 1 0 0 1 1-.25 11.4 11.4 0 0 0 3.6.57 1 1 0 0 1 1 1V20a1 1 0 0 1-1 1A17 17 0 0 1 3 4a1 1 0 0 1 1-1h3.5a1 1 0 0 1 1 1 11.4 11.4 0 0 0 .57 3.6 1 1 0 0 1-.25 1Z",
  video: "M17 10.5V7a1 1 0 0 0-1-1H4a1 1 0 0 0-1 1v10a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-3.5l4 4v-11Z",
  settings: "M19.4 13a7.8 7.8 0 0 0 0-2l2.1-1.6a.5.5 0 0 0 .1-.6l-2-3.5a.5.5 0 0 0-.6-.2l-2.5 1a7.3 7.3 0 0 0-1.7-1l-.4-2.6a.5.5 0 0 0-.5-.5h-4a.5.5 0 0 0-.5.4l-.4 2.7a7.6 7.6 0 0 0-1.7 1l-2.5-1a.5.5 0 0 0-.6.2l-2 3.5a.5.5 0 0 0 .1.6L4.6 11a7.8 7.8 0 0 0 0 2l-2.1 1.6a.5.5 0 0 0-.1.6l2 3.5a.5.5 0 0 0 .6.2l2.5-1a7.3 7.3 0 0 0 1.7 1l.4 2.6a.5.5 0 0 0 .5.5h4a.5.5 0 0 0 .5-.4l.4-2.7a7.6 7.6 0 0 0 1.7-1l2.5 1a.5.5 0 0 0 .6-.2l2-3.5a.5.5 0 0 0-.1-.6ZM12 15.5a3.5 3.5 0 1 1 3.5-3.5 3.5 3.5 0 0 1-3.5 3.5Z",
  search: "M15.5 14h-.8l-.3-.3a6.5 6.5 0 1 0-.7.7l.3.3v.8l5 5 1.5-1.5Zm-6 0A4.5 4.5 0 1 1 14 9.5 4.5 4.5 0 0 1 9.5 14Z",
  plus: "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6Z",
  newchat: "M20 2H4a2 2 0 0 0-2 2v18l4-4h14a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2Zm-3 9h-4v4h-2v-4H7V9h4V5h2v4h4Z",
  more: "M12 8a2 2 0 1 0-2-2 2 2 0 0 0 2 2Zm0 2a2 2 0 1 0 2 2 2 2 0 0 0-2-2Zm0 6a2 2 0 1 0 2 2 2 2 0 0 0-2-2Z",
  back: "M20 11H7.8l5.6-5.6L12 4l-8 8 8 8 1.4-1.4L7.8 13H20Z",
  close: "M19 6.4 17.6 5 12 10.6 6.4 5 5 6.4 10.6 12 5 17.6 6.4 19 12 13.4 17.6 19 19 17.6 13.4 12Z",
  send: "M3.4 20.4 20.8 13a1 1 0 0 0 0-2L3.4 3.6a1 1 0 0 0-1.4 1V9.2a1 1 0 0 0 .9 1l12.1 1.8-12.1 1.8a1 1 0 0 0-.9 1v4.6a1 1 0 0 0 1.4.9Z",
  mic: "M12 14a3 3 0 0 0 3-3V5a3 3 0 0 0-6 0v6a3 3 0 0 0 3 3Zm5.3-3a5.3 5.3 0 0 1-10.6 0H5a7 7 0 0 0 6 6.9V21h2v-3.1a7 7 0 0 0 6-6.9Z",
  micoff: "M19 11h-1.7a5.3 5.3 0 0 1-.4 2l1.2 1.2A7 7 0 0 0 19 11Zm-4 .2V5a3 3 0 0 0-6-.4ZM4.3 3 3 4.3l6 6V11a3 3 0 0 0 4.5 2.6l1.7 1.6a5.2 5.2 0 0 1-3.2 1.1A5.3 5.3 0 0 1 6.7 11H5a7 7 0 0 0 6 6.9V21h2v-3.1a6.9 6.9 0 0 0 3.5-1.4l3.2 3.2 1.3-1.3Z",
  attach: "M16.5 6v11.5a4 4 0 0 1-8 0V5a2.5 2.5 0 0 1 5 0v10.5a1 1 0 0 1-2 0V6H10v9.5a2.5 2.5 0 0 0 5 0V5a4 4 0 0 0-8 0v12.5a5.5 5.5 0 0 0 11 0V6Z",
  emoji: "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2Zm3.5 6A1.5 1.5 0 1 1 14 9.5 1.5 1.5 0 0 1 15.5 8Zm-7 0A1.5 1.5 0 1 1 7 9.5 1.5 1.5 0 0 1 8.5 8ZM12 17.5A5.5 5.5 0 0 1 6.9 14h10.2a5.5 5.5 0 0 1-5.1 3.5Z",
  image: "M21 19V5a2 2 0 0 0-2-2H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2ZM8.5 13.5l2.5 3 3.5-4.5 4.5 6H5Z",
  doc: "M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8Zm-1 7V3.5L18.5 9Z",
  poll: "M5 9.2h3V19H5ZM10.6 5h2.8v14h-2.8Zm5.6 8H19v6h-2.8Z",
  location: "M12 2a7 7 0 0 0-7 7c0 5.3 7 13 7 13s7-7.7 7-13a7 7 0 0 0-7-7Zm0 9.5A2.5 2.5 0 1 1 14.5 9 2.5 2.5 0 0 1 12 11.5Z",
  reply: "M10 9V5l-7 7 7 7v-4.1c5 0 8.5 1.6 11 5.1-1-5-4-10-11-11Z",
  forward: "M14 9V5l7 7-7 7v-4.1c-5 0-8.5 1.6-11 5.1 1-5 4-10 11-11Z",
  star: "M12 17.3 18.2 21l-1.6-7L22 9.2l-7.2-.6L12 2 9.2 8.6 2 9.2 7.5 14l-1.7 7Z",
  starOutline: "m22 9.2-7.2-.6L12 2 9.2 8.6 2 9.2 7.5 14l-1.7 7 6.2-3.7 6.2 3.7-1.6-7Zm-10 6.2-3.8 2.3 1-4.3-3.3-2.9 4.4-.4L12 6.1l1.7 4 4.4.4-3.3 2.9 1 4.3Z",
  copy: "M16 1H4a2 2 0 0 0-2 2v14h2V3h12Zm3 4H8a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h11a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2Zm0 16H8V7h11Z",
  edit: "M3 17.3V21h3.8L17.8 9.9l-3.7-3.7ZM20.7 7a1 1 0 0 0 0-1.4l-2.3-2.3a1 1 0 0 0-1.4 0l-1.8 1.8 3.7 3.7Z",
  delete: "M6 19a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V7H6ZM19 4h-3.5l-1-1h-5l-1 1H5v2h14Z",
  info: "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2Zm1 15h-2v-6h2Zm0-8h-2V7h2Z",
  check: "M9 16.2 4.8 12l-1.4 1.4L9 19 21 7l-1.4-1.4Z",
  checks: "M18 7l-1.4-1.4-6.3 6.3 1.4 1.4Zm4.2-1.4L11.7 16.2 7.5 12l-1.4 1.4 5.6 5.6 12-12ZM.4 13.4 6 19l1.4-1.4L1.8 12Z",
  clock: "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2Zm.5 11H11V7h1.5v4.8l4 2.4-.8 1.2Z",
  pin: "M16 12V4h1V2H7v2h1v8l-2 2v2h5.2v6h1.6v-6H18v-2Z",
  mute: "M12 22a2 2 0 0 0 2-2h-4a2 2 0 0 0 2 2Zm6-6v-5c0-3.1-1.6-5.6-4.5-6.3V4a1.5 1.5 0 0 0-3 0v.7C7.6 5.4 6 7.9 6 11v5l-2 2v1h16v-1ZM3.7 2.3 2.3 3.7l18 18 1.4-1.4Z",
  bell: "M12 22a2 2 0 0 0 2-2h-4a2 2 0 0 0 2 2Zm6-6v-5c0-3.1-1.6-5.6-4.5-6.3V4a1.5 1.5 0 0 0-3 0v.7C7.6 5.4 6 7.9 6 11v5l-2 2v1h16v-1Z",
  archive: "M20.5 5.2 19.1 3.5A1.5 1.5 0 0 0 18 3H6a1.5 1.5 0 0 0-1.2.5L3.5 5.2A2 2 0 0 0 3 6.5V19a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6.5a2 2 0 0 0-.5-1.3ZM12 17.5 6.5 12H10v-2h4v2h3.5ZM5.1 5l.8-1h12l.9 1Z",
  group: "M16 11a3 3 0 1 0-3-3 3 3 0 0 0 3 3Zm-8 0a3 3 0 1 0-3-3 3 3 0 0 0 3 3Zm0 2c-2.3 0-7 1.2-7 3.5V19h14v-2.5C15 14.2 10.3 13 8 13Zm8 0h-1a4.2 4.2 0 0 1 2 3.5V19h6v-2.5c0-2.3-4.7-3.5-7-3.5Z",
  person: "M12 12a4 4 0 1 0-4-4 4 4 0 0 0 4 4Zm0 2c-2.7 0-8 1.3-8 4v2h16v-2c0-2.7-5.3-4-8-4Z",
  broadcast: "M3 10v4h3l5 5V5L6 10Zm13.5 2A4.5 4.5 0 0 0 14 8v8a4.5 4.5 0 0 0 2.5-4ZM14 3.2v2.1a7 7 0 0 1 0 13.4v2.1a9 9 0 0 0 0-17.6Z",
  block: "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2ZM4 12a8 8 0 0 1 12.9-6.3L5.7 16.9A7.9 7.9 0 0 1 4 12Zm8 8a7.9 7.9 0 0 1-4.9-1.7L18.3 7.1A8 8 0 0 1 12 20Z",
  logout: "M10.1 15.6 11.5 17l5-5-5-5-1.4 1.4 2.6 2.6H3v2h9.7ZM19 3H5a2 2 0 0 0-2 2v4h2V5h14v14H5v-4H3v4a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2Z",
  play: "M8 5v14l11-7Z",
  pause: "M6 19h4V5H6Zm8-14v14h4V5Z",
  down: "M7.4 8.6 12 13.2l4.6-4.6L18 10l-6 6-6-6Z",
  download: "M5 20h14v-2H5Zm14-11h-4V3H9v6H5l7 7Z",
  callEnd: "M12 9c-1.6 0-3.2.3-4.6.7v3.1a1 1 0 0 1-.6.9 11.5 11.5 0 0 0-2.7 1.9 1 1 0 0 1-1.4 0L.3 13.2a1 1 0 0 1 0-1.4A16.9 16.9 0 0 1 12 7a16.9 16.9 0 0 1 11.7 4.8 1 1 0 0 1 0 1.4l-2.4 2.4a1 1 0 0 1-1.4 0 11.3 11.3 0 0 0-2.7-1.9 1 1 0 0 1-.6-.9V9.7A15.2 15.2 0 0 0 12 9Z",
  videoOff: "M21 6.5l-4 4V7a1 1 0 0 0-1-1H9.8L21 17.2ZM3.3 2 2 3.3 4.7 6H4a1 1 0 0 0-1 1v10a1 1 0 0 0 1 1h12a1 1 0 0 0 .5-.2l3.2 3.2 1.3-1.3Z",
  incoming: "M20 5.4 18.6 4 7 15.6V9H5v10h10v-2H8.4Z",
  outgoing: "M9 5v2h6.6L4 18.6 5.4 20 17 8.4V15h2V5Z",
  lock: "M18 8h-1V6a5 5 0 0 0-10 0v2H6a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V10a2 2 0 0 0-2-2Zm-6 9a2 2 0 1 1 2-2 2 2 0 0 1-2 2Zm3.1-9H8.9V6a3.1 3.1 0 0 1 6.2 0Z",
  palette: "M12 3a9 9 0 0 0 0 18 1.5 1.5 0 0 0 1.1-2.5 1.5 1.5 0 0 1 1.1-2.5H16a5 5 0 0 0 5-5c0-4.4-4-8-9-8Zm-5.5 9A1.5 1.5 0 1 1 8 10.5 1.5 1.5 0 0 1 6.5 12Zm3-4A1.5 1.5 0 1 1 11 6.5 1.5 1.5 0 0 1 9.5 8Zm5 0A1.5 1.5 0 1 1 16 6.5 1.5 1.5 0 0 1 14.5 8Zm3 4a1.5 1.5 0 1 1 1.5-1.5 1.5 1.5 0 0 1-1.5 1.5Z",
  timer: "M15 1H9v2h6Zm-4 13h2V8h-2Zm8-6.6 1.4-1.4A11 11 0 0 0 19 4.6l-1.4 1.4A9 9 0 1 0 19 7.4ZM12 20a7 7 0 1 1 7-7 7 7 0 0 1-7 7Z",
  export: "M19 12v7H5v-7H3v7a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7Zm-6 .7 2.6-2.6L17 11.5l-5 5-5-5 1.4-1.4 2.6 2.6V3h2Z",
  update: "M21 10.1h-6.8l2.7-2.8a7 7 0 1 0 0 9.9 6.6 6.6 0 0 0 2.1-4.9H21a9 9 0 1 1-2.6-6.4L21 3Z",
  camera: "M12 15.2A3.2 3.2 0 1 0 8.8 12a3.2 3.2 0 0 0 3.2 3.2ZM9 2 7.2 4H4a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V6a2 2 0 0 0-2-2h-3.2L15 2Zm3 15a5 5 0 1 1 5-5 5 5 0 0 1-5 5Z",
  text: "M5 4v3h5.5v12h3V7H19V4Z",
  eye: "M12 4.5C7 4.5 2.7 7.6 1 12c1.7 4.4 6 7.5 11 7.5s9.3-3.1 11-7.5c-1.7-4.4-6-7.5-11-7.5ZM12 17a5 5 0 1 1 5-5 5 5 0 0 1-5 5Zm0-8a3 3 0 1 0 3 3 3 3 0 0 0-3-3Z",
  once: "M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2Zm1 15h-2V9H9V7h4Z",
  unread: "M20 6.5A3.5 3.5 0 1 1 16.5 3 3.5 3.5 0 0 1 20 6.5ZM18 10.7V18H4V8h10.3a5.5 5.5 0 0 1-.3-2H4a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7.9a5.4 5.4 0 0 1-2 .6Z",
};

export function Icon({ name, size = 22, style, className }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" style={style} className={className} aria-hidden="true">
      <path d={P[name] || P.info} />
    </svg>
  );
}

export function IconButton({ icon, title, onClick, size = 22, className = "", disabled, style }) {
  return (
    <button className={`icon-btn ${className}`} title={title} aria-label={title} onClick={onClick} disabled={disabled} style={style}>
      <Icon name={icon} size={size} />
    </button>
  );
}

/** Object URL for a stored file ("fs://…"), loaded on demand. */
export function useBlobUrl(ref) {
  const [url, setUrl] = useState(() => (ref && !Blobs.isBlob(ref) ? ref : ""));
  const [error, setError] = useState(false);
  useEffect(() => {
    let alive = true;
    setError(false);
    if (!ref) { setUrl(""); return undefined; }
    Blobs.objectUrl(ref).then((u) => alive && setUrl(u)).catch(() => alive && setError(true));
    return () => { alive = false; };
  }, [ref]);
  return { url, error };
}

export function Avatar({ name, photo, size = 46, seed, online, group }) {
  const { url } = useBlobUrl(photo);
  return (
    <div className="avatar-wrap">
      <div className="avatar" style={{ width: size, height: size, fontSize: size * 0.38, background: url ? "transparent" : avatarColor(seed || name) }}>
        {url ? <img src={url} alt="" draggable={false} /> : group ? <Icon name="group" size={size * 0.55} /> : initials(name)}
      </div>
      {online && <span className="online-dot" />}
    </div>
  );
}

export function Switch({ on, onChange, title }) {
  return <button className={`switch ${on ? "on" : ""}`} role="switch" aria-checked={!!on} title={title} onClick={(e) => { e.stopPropagation(); onChange(!on); }} />;
}

export function Ticks({ state }) {
  if (state === "pending") return <span className="tick"><Icon name="clock" size={14} /></span>;
  if (state === "sent") return <span className="tick"><Icon name="check" size={16} /></span>;
  if (state === "delivered") return <span className="tick"><Icon name="checks" size={16} /></span>;
  if (state === "read") return <span className="tick read"><Icon name="checks" size={16} /></span>;
  return null;
}

export function Dialog({ title, children, buttons, onClose, wide }) {
  useEffect(() => {
    const k = (e) => { if (e.key === "Escape") onClose?.(); };
    window.addEventListener("keydown", k);
    return () => window.removeEventListener("keydown", k);
  }, [onClose]);
  return createPortal(
    <div className="backdrop" onMouseDown={(e) => { if (e.target === e.currentTarget) onClose?.(); }}>
      <div className={`dialog ${wide ? "wide" : ""}`} role="dialog" aria-label={title}>
        {title && <h3>{title}</h3>}
        <div className="content">{children}</div>
        {buttons && <div className="buttons">{buttons}</div>}
      </div>
    </div>,
    document.body,
  );
}

export function Confirm({ title, text, ok = "OK", danger, onOk, onClose }) {
  return (
    <Dialog title={title} onClose={onClose} buttons={<>
      <button className="btn ghost" onClick={onClose}>Cancel</button>
      <button className={`btn ${danger ? "danger" : ""}`} onClick={() => { onOk(); onClose(); }}>{ok}</button>
    </>}>
      {text}
    </Dialog>
  );
}

/** Right-click / "more" menu. items: [{label, icon, onClick, danger}] or null for nothing. */
export function Menu({ x, y, items, header, onClose }) {
  const ref = useRef(null);
  const [pos, setPos] = useState({ left: x, top: y });
  useEffect(() => {
    const el = ref.current;
    if (el) {
      const r = el.getBoundingClientRect();
      setPos({ left: Math.max(6, Math.min(x, window.innerWidth - r.width - 8)), top: Math.max(6, Math.min(y, window.innerHeight - r.height - 8)) });
    }
    const close = (e) => { if (!el?.contains(e.target)) onClose(); };
    const k = (e) => { if (e.key === "Escape") onClose(); };
    setTimeout(() => window.addEventListener("mousedown", close), 0);
    window.addEventListener("keydown", k);
    window.addEventListener("blur", onClose);
    return () => { window.removeEventListener("mousedown", close); window.removeEventListener("keydown", k); window.removeEventListener("blur", onClose); };
  }, [x, y, onClose]);
  return createPortal(
    <div className="menu" ref={ref} style={pos} onContextMenu={(e) => e.preventDefault()}>
      {header}
      {items.filter(Boolean).map((it) => (
        <button key={it.label} className={it.danger ? "danger" : ""} onClick={() => { onClose(); it.onClick(); }}>
          {it.icon && <Icon name={it.icon} size={19} />}{it.label}
        </button>
      ))}
    </div>,
    document.body,
  );
}

export function useMenu() {
  const [menu, setMenu] = useState(null);
  const open = useCallback((e, items, header) => {
    e.preventDefault();
    e.stopPropagation();
    const r = e.currentTarget?.getBoundingClientRect?.();
    const x = e.type === "contextmenu" || !r ? e.clientX : r.left;
    const y = e.type === "contextmenu" || !r ? e.clientY : r.bottom + 4;
    setMenu({ x, y, items, header });
  }, []);
  const node = menu ? <Menu {...menu} onClose={() => setMenu(null)} /> : null;
  return [open, node, () => setMenu(null)];
}

// ---------- toasts ----------
const ToastCtx = createContext(() => {});
export const useToast = () => useContext(ToastCtx);
export function ToastHost({ children }) {
  const [msg, setMsg] = useState("");
  const t = useRef(null);
  const show = useCallback((m) => {
    setMsg(m);
    clearTimeout(t.current);
    t.current = setTimeout(() => setMsg(""), 3500);
  }, []);
  return (
    <ToastCtx.Provider value={show}>
      {children}
      {msg && <div className="toast" role="status">{msg}</div>}
    </ToastCtx.Provider>
  );
}

/** Highlights @mentions and search words in message text, and turns links into links. */
export function RichText({ text, mentionNames = [], highlight = "" }) {
  if (!text) return null;
  const parts = [];
  const re = /(https?:\/\/[^\s]+)/g;
  let last = 0;
  let m;
  const pushText = (s) => {
    if (!s) return;
    let pieces = [s];
    for (const n of mentionNames) {
      const tag = `@${n}`;
      pieces = pieces.flatMap((p) => (typeof p === "string" ? p.split(tag).flatMap((x, i) => (i ? [{ mention: tag }, x] : [x])) : [p]));
    }
    pieces.forEach((p) => {
      if (typeof p !== "string") { parts.push(<span key={parts.length} className="mention">{p.mention}</span>); return; }
      if (highlight) {
        const low = p.toLowerCase();
        const h = highlight.toLowerCase();
        let i = 0;
        let j = low.indexOf(h);
        while (j >= 0) {
          if (j > i) parts.push(p.slice(i, j));
          parts.push(<mark key={parts.length} className="hl">{p.slice(j, j + h.length)}</mark>);
          i = j + h.length;
          j = low.indexOf(h, i);
        }
        if (i < p.length) parts.push(p.slice(i));
      } else parts.push(p);
    });
  };
  while ((m = re.exec(text))) {
    pushText(text.slice(last, m.index));
    const url = m[0];
    parts.push(<a key={parts.length} href={url} target="_blank" rel="noreferrer">{url}</a>);
    last = m.index + url.length;
  }
  pushText(text.slice(last));
  return <>{parts}</>;
}

export function pickFiles({ accept = "", multiple = false } = {}) {
  return new Promise((resolve) => {
    const input = document.createElement("input");
    input.type = "file";
    input.accept = accept;
    input.multiple = multiple;
    input.onchange = () => resolve([...(input.files || [])]);
    input.click();
  });
}
