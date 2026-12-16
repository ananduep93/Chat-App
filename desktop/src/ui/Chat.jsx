import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from "react";
import { uid } from "../lib/firebase.js";
import * as Repo from "../lib/repo.js";
import * as Blobs from "../lib/blobs.js";
import { session, chatTitle, chatPhoto, otherOf, user, nameOf, displayName } from "../lib/session.js";
import { prefs, drafts, setDraft } from "../lib/prefs.js";
import { useStore } from "../lib/store.js";
import { dayLabel, sameDay, lastSeenText, isOnlineNow, previewOf, disappearLabel, formatDuration, argbToCss, timeOf } from "../lib/util.js";
import { startRecording } from "../lib/media.js";
import { startOutgoing, isBusy } from "../lib/calls.js";
import { Avatar, Icon, IconButton, Dialog, Confirm, useMenu, useToast, pickFiles } from "./common.jsx";
import { Bubble, REACTIONS, Viewer, openStored } from "./Bubble.jsx";
import { ChatInfo, StarredList } from "./ChatInfo.jsx";
import { MuteDialog, unmute, useTick, typingNames } from "./Home.jsx";

const PAGE = 60;
const EDIT_WINDOW = 15 * 60000;
const DELETE_WINDOW = 48 * 3600000;

export function deliveryOf(chat, createdAt, pending) {
  if (pending) return "pending";
  const others = chat.members.filter((x) => x !== uid());
  if (!others.length) return "read";
  if (others.every((o) => (chat.read[o] || 0) >= createdAt)) return "read";
  if (others.every((o) => (chat.delivered[o] || 0) >= createdAt)) return "delivered";
  return "sent";
}

function isMuted(chat, p) {
  const until = p.mutedUntil?.[chat.id];
  return chat.mutedBy.includes(uid()) || (until !== undefined && (until === 0 || until > Date.now()));
}

const focusedNow = () => document.hasFocus() && document.visibilityState === "visible";

export function ChatView({ chat, onClose, onOpen }) {
  const me = uid();
  const toast = useToast();
  const meUser = useStore(session, (s) => s.me);
  const users = useStore(session, (s) => s.users);
  const allChats = useStore(session, (s) => s.chats);
  const p = useStore(prefs, (s) => s);
  const now = useTick(5000);
  const [limit, setLimit] = useState(PAGE);
  const [raw, setRaw] = useState(null);
  const [replyTo, setReplyTo] = useState(null);
  const [editing, setEditing] = useState(null);
  const [drawer, setDrawer] = useState(null);
  const [dialog, setDialog] = useState(null);
  const [viewer, setViewer] = useState(null);
  const [searchOn, setSearchOn] = useState(false);
  const [search, setSearch] = useState("");
  const [hit, setHit] = useState(0);
  const [flash, setFlash] = useState("");
  const [dragging, setDragging] = useState(false);
  const [atBottom, setAtBottom] = useState(true);
  const [openMenu, menu] = useMenu();
  const list = useRef(null);
  const keep = useRef(null);
  const firstScroll = useRef(true);

  const other = otherOf(chat);
  const otherUser = users[other];
  const isSelf = !chat.isGroup && other === me;
  const iBlocked = !chat.isGroup && (meUser?.blocked || []).includes(other);
  const isAdmin = chat.admins.includes(me);
  const cleared = chat.clearedAt[me] || 0;
  const mentionNames = useMemo(() => chat.isGroup ? chat.members.filter((x) => x !== me).map((x) => displayName(users[x], "")).filter(Boolean) : [], [chat.isGroup, chat.members, users, me]);

  useEffect(() => Repo.listenMessages(chat.id, limit, setRaw), [chat.id, limit]);
  useEffect(() => { if (searchOn && limit < 500) setLimit(500); }, [searchOn, limit]);

  const msgs = useMemo(() => (raw || []).filter((m) =>
    !m.deletedFor.includes(me)
    && !(m.createdAt && m.createdAt <= cleared)
    && !(m.expiresAt > 0 && m.expiresAt <= now),
  ), [raw, me, cleared, now]);

  // Read receipts, and tidy-up of my expired or opened view-once messages (as on the phone).
  const readReceipts = meUser?.readReceipts !== false;
  useEffect(() => {
    const mark = () => { if (focusedNow() && (chat.unread[me] || 0) > 0) Repo.markRead(chat.id, readReceipts); };
    mark();
    window.addEventListener("focus", mark);
    document.addEventListener("visibilitychange", mark);
    return () => { window.removeEventListener("focus", mark); document.removeEventListener("visibilitychange", mark); };
  }, [chat.id, chat.unread[me], readReceipts, me]);
  useEffect(() => {
    if (!raw) return;
    const lastOther = [...raw].reverse().find((m) => m.senderId !== me && m.type !== "system");
    if (lastOther && focusedNow() && (chat.read[me] || 0) < lastOther.createdAt) Repo.markRead(chat.id, readReceipts);
    Repo.sweepExpired(chat, raw);
    Repo.sweepOpenedViewOnce(chat, raw);
  }, [raw]); // eslint-disable-line react-hooks/exhaustive-deps

  // Scrolling: stay at the bottom for new messages, keep place when older ones load.
  useLayoutEffect(() => {
    const el = list.current;
    if (!el || !raw) return;
    if (keep.current) {
      el.scrollTop = el.scrollHeight - keep.current.h + keep.current.top;
      keep.current = null;
      return;
    }
    const last = msgs[msgs.length - 1];
    if (firstScroll.current || atBottom || (last && last.senderId === me && last.pending)) {
      el.scrollTop = el.scrollHeight;
      firstScroll.current = false;
    }
  }, [msgs]); // eslint-disable-line react-hooks/exhaustive-deps
  const onScroll = () => {
    const el = list.current;
    setAtBottom(el.scrollHeight - el.scrollTop - el.clientHeight < 80);
    if (el.scrollTop < 60 && raw && raw.length >= limit && !keep.current) {
      keep.current = { h: el.scrollHeight, top: el.scrollTop };
      setLimit((l) => l + PAGE);
    }
  };
  const toBottom = () => { const el = list.current; if (el) el.scrollTo({ top: el.scrollHeight, behavior: "smooth" }); };

  const jumpTo = useCallback((id) => {
    const el = document.getElementById(`m-${id}`);
    if (!el) { toast("Original message isn't loaded. Scroll up to load older messages."); return; }
    el.scrollIntoView({ block: "center", behavior: "smooth" });
    setFlash(id);
    setTimeout(() => setFlash(""), 1600);
  }, [toast]);

  // Search inside the chat.
  const hits = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return [];
    return msgs.filter((m) => !m.deletedForEveryone && m.text.toLowerCase().includes(q)).map((m) => m.id).reverse();
  }, [msgs, search]);
  useEffect(() => { setHit(0); }, [search]);
  useEffect(() => { if (hits[hit]) jumpTo(hits[hit]); }, [hits, hit]); // eslint-disable-line react-hooks/exhaustive-deps

  // Message actions.
  const react = (m, e) => Repo.react(chat.id, m, e);
  const reactMenu = useMemo(() => ({
    open: (ev, m) => openMenu(ev, [], <div className="emojis" style={{ border: 0, margin: 0 }}>{REACTIONS.map((e) => <button key={e} className={m.reactions[me] === e ? "on" : ""} onClick={() => { react(m, e); document.dispatchEvent(new MouseEvent("mousedown")); }}>{e}</button>)}</div>),
    quick: (m) => react(m, "❤️"),
  }), [openMenu, me]); // eslint-disable-line react-hooks/exhaustive-deps

  const messageMenu = useCallback((e, m) => {
    if (m.type === "system") return;
    const mine = m.senderId === me;
    const deleted = m.deletedForEveryone;
    const age = Date.now() - (m.createdAt || Date.now());
    const hasFile = !deleted && m.mediaUrl && !m.viewOnce && ["image", "video", "document", "voice"].includes(m.type);
    const header = deleted ? null : (
      <div className="emojis">{REACTIONS.map((x) => <button key={x} className={m.reactions[me] === x ? "on" : ""} onClick={() => { react(m, x); document.dispatchEvent(new MouseEvent("mousedown")); }}>{x}</button>)}</div>
    );
    openMenu(e, [
      !deleted && !iBlocked && { label: "Reply", icon: "reply", onClick: () => { setReplyTo(m); setEditing(null); } },
      !deleted && m.text && m.type !== "poll" && { label: "Copy", icon: "copy", onClick: () => navigator.clipboard.writeText(m.text) },
      !deleted && !m.viewOnce && m.type !== "poll" && { label: "Forward", icon: "forward", onClick: () => setDialog({ kind: "forward", m }) },
      !deleted && { label: m.starredBy.includes(me) ? "Unstar" : "Star", icon: m.starredBy.includes(me) ? "starOutline" : "star", onClick: () => Repo.setStarred(chat.id, m, !m.starredBy.includes(me)) },
      hasFile && { label: "Save to this computer", icon: "download", onClick: () => openStored(m.mediaUrl, m.fileName || (m.type === "image" ? "photo.jpg" : m.type === "voice" ? "voice-message.m4a" : "file"), toast, true) },
      mine && !deleted && m.type === "text" && age < EDIT_WINDOW && { label: "Edit", icon: "edit", onClick: () => { setEditing(m); setReplyTo(null); } },
      mine && !deleted && { label: "Info", icon: "info", onClick: () => setDialog({ kind: "info", m }) },
      { label: "Delete", icon: "delete", danger: true, onClick: () => setDialog({ kind: "delete", m, everyone: mine && !deleted && age < DELETE_WINDOW }) },
    ], header);
  }, [openMenu, me, chat.id, iBlocked, toast]); // eslint-disable-line react-hooks/exhaustive-deps

  const openViewOnce = useCallback(async (m) => {
    try {
      Repo.markOpened(chat.id, m);
      const blob = await Blobs.readOnce(m.mediaUrl);
      const url = URL.createObjectURL(blob);
      setViewer({ url, kind: "image", protect: true, title: nameOf(m.senderId), revoke: url });
    } catch (e) { toast(e?.message || "This photo is no longer available"); }
  }, [chat.id, toast]);
  const viewImage = useCallback((m, url) => setViewer({ url, kind: "image", caption: m.text, title: nameOf(m.senderId), save: () => openStored(m.mediaUrl, `photo-${m.id}.jpg`, toast, true) }), [toast]);
  const viewVideo = useCallback(async (m) => {
    setViewer({ url: "", kind: "video", caption: m.text, title: nameOf(m.senderId) });
    try {
      const url = await Blobs.objectUrl(m.mediaUrl);
      setViewer({ url, kind: "video", caption: m.text, title: nameOf(m.senderId), save: () => openStored(m.mediaUrl, m.fileName || "video.mp4", toast, true) });
    } catch { setViewer(null); toast("This video is no longer available"); }
  }, [toast]);
  const vote = useCallback((m, i) => Repo.vote(chat.id, m, i), [chat.id]);
  const showReactions = useCallback((m) => setDialog({ kind: "reactions", m }), []);

  // Header text.
  const typers = typingNames(chat, now);
  let sub = "";
  if (typers.length) sub = chat.isGroup ? `${typers.map((t) => nameOf(t, "Someone")).join(", ")} ${typers.length > 1 ? "are" : "is"} typing…` : "typing…";
  else if (chat.isGroup) sub = chat.members.map((x) => nameOf(x, "")).filter(Boolean).sort((a, b) => (a === "You") - (b === "You")).join(", ");
  else if (!isSelf && !iBlocked && !(otherUser?.blocked || []).includes(me)) sub = lastSeenText(otherUser) || "";

  const muted = isMuted(chat, p);
  const call = (video) => {
    if (isBusy()) { toast("You're already in a call"); return; }
    if (iBlocked) { toast("Unblock this contact to call them"); return; }
    startOutgoing(other, video);
  };
  const exportChat = async () => {
    try {
      const all = (await Repo.fetchAllMessages(chat.id)).filter((m) => !m.deletedFor.includes(me) && m.createdAt > cleared);
      const fmt = (ms) => new Date(ms).toLocaleString([], { day: "numeric", month: "short", year: "numeric", hour: "numeric", minute: "2-digit" });
      const body = all.map((m) => `[${fmt(m.createdAt)}] ${m.senderId === me ? "You" : nameOf(m.senderId)}: ${m.deletedForEveryone ? "(deleted)" : (m.text || previewOf(m.type, m.text))}`).join("\r\n");
      const name = `Chat with ${chatTitle(chat).replace(/[\\/:*?"<>|]/g, "_")}.txt`;
      const data = new TextEncoder().encode(body);
      if (window.desktop) { if (await window.desktop.saveFile(name, data)) toast("Chat saved"); } else {
        const a = document.createElement("a"); a.href = URL.createObjectURL(new Blob([data], { type: "text/plain" })); a.download = name; a.click();
      }
    } catch { toast("Couldn't export this chat"); }
  };
  const headerMenu = (e) => openMenu(e, [
    { label: chat.isGroup ? "Group info" : "Contact info", icon: "info", onClick: () => setDrawer("info") },
    { label: "Search", icon: "search", onClick: () => setSearchOn(true) },
    { label: "Starred messages", icon: "star", onClick: () => setDrawer("starred") },
    { label: "Disappearing messages", icon: "timer", onClick: () => setDialog({ kind: "disappear" }) },
    !isSelf && { label: muted ? "Unmute notifications" : "Mute notifications", icon: muted ? "bell" : "mute", onClick: () => (muted ? unmute(chat) : setDialog({ kind: "mute" })) },
    { label: "Export chat", icon: "export", onClick: exportChat },
    { label: "Clear chat", icon: "delete", onClick: () => setDialog({ kind: "clear" }) },
    !chat.isGroup && !isSelf && { label: iBlocked ? "Unblock" : "Block", icon: "block", danger: !iBlocked, onClick: () => (iBlocked ? Repo.setBlocked(other, false) : setDialog({ kind: "block" })) },
    chat.isGroup && { label: "Exit group", icon: "logout", danger: true, onClick: () => setDialog({ kind: "leave" }) },
    { label: "Close chat", icon: "close", onClick: onClose },
  ]);

  // Rows with day separators.
  const rows = [];
  let prev = null;
  for (const m of msgs) {
    const ts = m.createdAt || Date.now();
    if (!prev || !sameDay(prev.createdAt || Date.now(), ts)) rows.push({ day: dayLabel(ts), key: `d${ts}` });
    const first = !prev || prev.senderId !== m.senderId || prev.type === "system" || ts - (prev.createdAt || 0) > 5 * 60000 || !sameDay(prev.createdAt || Date.now(), ts);
    rows.push({ m, first });
    prev = m;
  }
  const unreadCount = chat.unread[me] || 0;
  const wallpaper = p.wallpaperImage ? { backgroundImage: `url(${p.wallpaperImage})` } : p.wallpaper ? { background: argbToCss(p.wallpaper) } : undefined;

  const onDrop = (e) => {
    e.preventDefault();
    setDragging(false);
    const files = [...(e.dataTransfer?.files || [])];
    if (files.length && !iBlocked) setDialog({ kind: "attach", files });
  };

  return (
    <div style={{ display: "flex", flex: 1, minHeight: 0 }}>
      <div style={{ flex: 1, display: "flex", flexDirection: "column", minWidth: 0, position: "relative" }}
        onDragOver={(e) => { if (e.dataTransfer?.types?.includes("Files")) { e.preventDefault(); setDragging(true); } }}
        onDragLeave={(e) => { if (e.currentTarget === e.target || !e.currentTarget.contains(e.relatedTarget)) setDragging(false); }}
        onDrop={onDrop}>
        <div className="chat-head">
          <IconButton icon="back" title="Back to chats" className="mobile-only" onClick={onClose} />
          <div onClick={() => setDrawer("info")} style={{ cursor: "pointer" }}>
            <Avatar name={chatTitle(chat)} photo={chatPhoto(chat)} seed={chat.isGroup ? chat.id : other} group={chat.isGroup} size={40} />
          </div>
          <div className="who" onClick={() => setDrawer("info")}>
            <div className="title">{chatTitle(chat)}</div>
            {sub && <div className={`sub ${typers.length ? "typing" : ""}`}>{sub}</div>}
          </div>
          {!chat.isGroup && !isSelf && <>
            <IconButton icon="video" title="Video call" onClick={() => call(true)} />
            <IconButton icon="call" title="Voice call" onClick={() => call(false)} />
          </>}
          <IconButton icon="search" title="Search (Ctrl+F)" onClick={() => setSearchOn((s) => !s)} className={searchOn ? "on" : ""} />
          <IconButton icon="more" title="Menu" onClick={headerMenu} />
        </div>
        {searchOn && (
          <div className="search" style={{ margin: "8px 12px" }}>
            <Icon name="search" size={18} style={{ color: "var(--muted)" }} />
            <input autoFocus placeholder="Search in this chat" value={search} onChange={(e) => setSearch(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Enter") setHit((h) => (hits.length ? (h + 1) % hits.length : 0));
                if (e.key === "Escape") { setSearchOn(false); setSearch(""); }
              }} />
            <span style={{ color: "var(--muted)", fontSize: 12.5 }}>{search ? (hits.length ? `${hit + 1} of ${hits.length}` : "No results") : ""}</span>
            <IconButton icon="back" title="Older" size={18} disabled={!hits.length} onClick={() => setHit((h) => (h + 1) % hits.length)} style={{ transform: "rotate(90deg)", width: 30, height: 30 }} />
            <IconButton icon="back" title="Newer" size={18} disabled={!hits.length} onClick={() => setHit((h) => (h - 1 + hits.length) % hits.length)} style={{ transform: "rotate(-90deg)", width: 30, height: 30 }} />
            <IconButton icon="close" title="Close search" size={18} onClick={() => { setSearchOn(false); setSearch(""); }} style={{ width: 30, height: 30 }} />
          </div>
        )}
        <div className="messages" ref={list} onScroll={onScroll} style={wallpaper}>
          {raw === null && <div className="empty"><span className="spinner" /></div>}
          {raw && raw.length >= limit && <div className="day"><span>Scroll up for older messages</span></div>}
          {chat.disappearAfter > 0 && <div className="sys"><span><Icon name="timer" size={13} /> New messages disappear after {disappearLabel(chat.disappearAfter)}</span></div>}
          {rows.map((r) => r.day ? <div key={r.key} className="day"><span>{r.day}</span></div>
            : r.m.type === "system" ? <div key={r.m.id} className="sys" id={`m-${r.m.id}`}><span>{r.m.senderId ? `${nameOf(r.m.senderId, "Someone")} ` : ""}{r.m.text}</span></div>
              : (
                <Bubble key={r.m.id} m={r.m} chat={chat} first={r.first}
                  delivery={r.m.senderId === me ? deliveryOf(chat, r.m.createdAt, r.m.pending) : "read"}
                  senderName={nameOf(r.m.senderId)} senderSeed={r.m.senderId}
                  replySender={r.m.replyTo ? (r.m.replyTo.senderId === me ? "You" : nameOf(r.m.replyTo.senderId)) : ""}
                  highlight={searchOn ? search.trim() : ""} mentionNames={mentionNames}
                  selected={flash === r.m.id}
                  onMenu={messageMenu} onReply={(m) => { if (!iBlocked) { setReplyTo(m); setEditing(null); } }}
                  onReactMenu={reactMenu} onQuote={jumpTo} onViewImage={viewImage} onViewVideo={viewVideo}
                  onVote={vote} onViewOnce={openViewOnce} onReactionsClick={showReactions} />
              ))}
          {raw && !msgs.length && (
            <div className="sys" style={{ marginTop: 30 }}><span>{isSelf ? "Messages you send here are only for you. Use it for notes and files." : "No messages yet. Say hi!"}</span></div>
          )}
        </div>
        {!atBottom && (
          <button className="jump" title="Go to newest" onClick={toBottom}>
            <Icon name="down" />{unreadCount > 0 && <span className="badge">{unreadCount}</span>}
          </button>
        )}
        {iBlocked ? (
          <div className="blocked-bar">You blocked this contact. <button className="btn ghost" onClick={() => Repo.setBlocked(other, false)}>Unblock</button></div>
        ) : (
          <Composer chat={chat} replyTo={replyTo} editing={editing} onCancel={() => { setReplyTo(null); setEditing(null); }}
            onAttach={(files, opts) => setDialog({ kind: "attach", files, ...opts })} onPoll={() => setDialog({ kind: "poll" })} />
        )}
        {dragging && <div className="drop">Drop files to send to {chatTitle(chat)}</div>}
      </div>
      {drawer === "info" && <ChatInfo chat={chat} onClose={() => setDrawer(null)} onOpen={onOpen} onStarred={() => setDrawer("starred")} onDisappear={() => setDialog({ kind: "disappear" })} onMute={() => (muted ? unmute(chat) : setDialog({ kind: "mute" }))} muted={muted} />}
      {drawer === "starred" && <StarredList chat={chat} onClose={() => setDrawer(null)} onJump={jumpTo} />}
      {menu}
      {viewer && <Viewer {...viewer} onSave={viewer.save} onClose={() => { if (viewer.revoke) URL.revokeObjectURL(viewer.revoke); setViewer(null); }} />}
      <ChatDialogs dialog={dialog} close={() => setDialog(null)} chat={chat} chats={allChats} other={other} replyTo={replyTo} clearReply={() => setReplyTo(null)} onOpen={onOpen} isAdmin={isAdmin} />
    </div>
  );
}

function Composer({ chat, replyTo, editing, onCancel, onAttach, onPoll }) {
  const me = uid();
  const toast = useToast();
  const p = useStore(prefs, (s) => ({ enterToSend: s.enterToSend }));
  const users = useStore(session, (s) => s.users);
  const [text, setText] = useState(() => drafts.get()[chat.id] || "");
  const [rec, setRec] = useState(null);
  const [recMs, setRecMs] = useState(0);
  const [mention, setMention] = useState(null);
  const [openMenu, menu] = useMenu();
  const area = useRef(null);
  const typingAt = useRef(0);
  const typingStop = useRef(null);

  useEffect(() => { area.current?.focus(); }, [chat.id, replyTo, editing]);
  useEffect(() => { if (editing) setText(editing.text); }, [editing]);
  useEffect(() => {
    const el = area.current;
    if (!el) return;
    el.style.height = "auto";
    el.style.height = `${Math.min(el.scrollHeight, 160)}px`;
  }, [text]);
  useEffect(() => () => { clearTimeout(typingStop.current); if (typingAt.current) Repo.setTyping(chat.id, false); }, [chat.id]);
  useEffect(() => {
    if (!rec) return undefined;
    const i = setInterval(() => setRecMs(Date.now() - rec.started), 250);
    return () => clearInterval(i);
  }, [rec]);
  useEffect(() => () => rec?.cancel(), [rec]);

  const typing = () => {
    if (Date.now() - typingAt.current > 4000) { typingAt.current = Date.now(); Repo.setTyping(chat.id, true); }
    clearTimeout(typingStop.current);
    typingStop.current = setTimeout(() => { typingAt.current = 0; Repo.setTyping(chat.id, false); }, 5000);
  };

  const change = (v) => {
    setText(v);
    if (!editing) setDraft(chat.id, v);
    if (v) typing();
    if (chat.isGroup) {
      const pos = area.current?.selectionStart ?? v.length;
      const mm = /(^|\s)@([^\s@]{0,30})$/.exec(v.slice(0, pos));
      setMention(mm ? { q: mm[2].toLowerCase(), at: pos - mm[2].length - 1 } : null);
    }
  };
  const members = chat.isGroup ? chat.members.filter((x) => x !== me).map((x) => users[x]).filter((u) => u && u.name) : [];
  const mentionList = mention ? members.filter((u) => displayName(u).toLowerCase().includes(mention.q)).slice(0, 8) : [];
  const pickMention = (u) => {
    const pos = area.current?.selectionStart ?? text.length;
    const v = `${text.slice(0, mention.at)}@${displayName(u)} ${text.slice(pos)}`;
    change(v);
    setMention(null);
    setTimeout(() => area.current?.focus(), 0);
  };

  const send = () => {
    const t = text.trim();
    if (!t) return;
    if (t.length > 4096) { toast("Messages can be up to 4096 characters"); return; }
    if (editing) {
      if (t !== editing.text) Repo.editText(chat, editing, t);
      setText(drafts.get()[chat.id] || "");
      onCancel();
      return;
    }
    const mentions = chat.isGroup ? members.filter((u) => t.includes(`@${displayName(u)}`)).map((u) => u.uid) : [];
    Repo.sendText(chat, t, replyTo, { mentions });
    clearTimeout(typingStop.current);
    typingAt.current = 0;
    setText("");
    setDraft(chat.id, "");
    setMention(null);
    onCancel();
  };

  const startRec = async () => {
    try {
      const r = await startRecording();
      setRecMs(0);
      setRec(r);
    } catch { toast(window.desktop ? "Couldn't use the microphone. Check that Windows lets Chat App use it (Settings > Privacy > Microphone)." : "Couldn't use the microphone. Allow microphone access for this site in your browser settings."); }
  };
  const stopRec = async (sendIt) => {
    const r = rec;
    setRec(null);
    if (!r) return;
    if (!sendIt) { r.cancel(); return; }
    const { blob, durationMs } = await r.stop();
    if (durationMs < 800 || !blob.size) { toast("Hold on a little longer to record a voice message"); return; }
    try { await Repo.sendVoice(chat, blob, durationMs, replyTo); onCancel(); } catch (e) { toast(e?.message || "Couldn't send the voice message"); }
  };

  const attachMenu = (e) => openMenu(e, [
    { label: "Photos & videos", icon: "image", onClick: async () => { const f = await pickFiles({ accept: "image/*,video/*", multiple: true }); if (f.length) onAttach(f); } },
    { label: "Sticker", icon: "emoji", onClick: async () => { const f = await pickFiles({ accept: ".webp,.gif,.png,image/webp,image/gif,image/png", multiple: true }); if (f.length) onAttach(f, { asStickers: true }); } },
    { label: "Document", icon: "doc", onClick: async () => { const f = await pickFiles({ multiple: true }); if (f.length) onAttach(f, { asDocs: true }); } },
    !chat.isGroup || true ? { label: "Poll", icon: "poll", onClick: onPoll } : null,
    { label: "View once photo", icon: "once", onClick: async () => { const f = await pickFiles({ accept: "image/*" }); if (f.length) onAttach(f.slice(0, 1), { viewOnce: true }); } },
  ]);

  const bar = editing || replyTo;
  return (
    <div className="composer" style={{ position: "relative" }}>
      {bar && (
        <div className="reply-bar">
          <Icon name={editing ? "edit" : "reply"} size={18} style={{ color: "var(--accent)" }} />
          <div className="b">
            <b>{editing ? "Edit message" : replyTo.senderId === me ? "You" : nameOf(replyTo.senderId)}</b>
            <span>{editing ? editing.text : (replyTo.text || previewOf(replyTo.type, ""))}</span>
          </div>
          <IconButton icon="close" title="Cancel" size={18} onClick={() => { if (editing) setText(drafts.get()[chat.id] || ""); onCancel(); }} />
        </div>
      )}
      {mentionList.length > 0 && (
        <div className="mention-pop">
          {mentionList.map((u) => (
            <div key={u.uid} className="row" style={{ padding: "7px 12px" }} onMouseDown={(e) => { e.preventDefault(); pickMention(u); }}>
              <Avatar name={displayName(u)} photo={u.photoUrl} seed={u.uid} size={30} /><div className="body"><div className="name" style={{ fontSize: 14 }}>{displayName(u)}</div></div>
            </div>
          ))}
        </div>
      )}
      <div className="bar">
        {rec ? (
          <>
            <IconButton icon="delete" title="Cancel recording" onClick={() => stopRec(false)} />
            <div className="recording"><span className="pulse" />Recording {formatDuration(recMs)}</div>
            <button className="send-btn" title="Send voice message" onClick={() => stopRec(true)}><Icon name="send" /></button>
          </>
        ) : (
          <>
            {!editing && <IconButton icon="attach" title="Attach" onClick={attachMenu} />}
            <div className="field">
              <textarea ref={area} rows={1} value={text} placeholder={editing ? "Edit message" : "Type a message"}
                onChange={(e) => change(e.target.value)}
                onPaste={(e) => {
                  const files = [...(e.clipboardData?.files || [])];
                  if (files.length && !editing) { e.preventDefault(); onAttach(files); }
                }}
                onKeyDown={(e) => {
                  if (mentionList.length && (e.key === "Enter" || e.key === "Tab")) { e.preventDefault(); pickMention(mentionList[0]); return; }
                  if (e.key === "Escape" && (replyTo || editing)) { if (editing) setText(drafts.get()[chat.id] || ""); onCancel(); return; }
                  if (e.key === "Enter" && !e.shiftKey && (p.enterToSend || e.ctrlKey)) { e.preventDefault(); send(); }
                }} />
            </div>
            {text.trim() || editing
              ? <button className="send-btn" title={editing ? "Save" : "Send"} onClick={send}><Icon name={editing ? "check" : "send"} /></button>
              : <button className="send-btn" title="Record voice message" onClick={startRec}><Icon name="mic" /></button>}
          </>
        )}
      </div>
      {menu}
    </div>
  );
}

function ChatDialogs({ dialog, close, chat, chats, other, replyTo, clearReply, onOpen }) {
  if (!dialog) return null;
  const k = dialog.kind;
  if (k === "attach") return <AttachDialog chat={chat} {...dialog} replyTo={replyTo} onDone={() => { clearReply(); close(); }} onClose={close} />;
  if (k === "poll") return <PollDialog chat={chat} onClose={close} />;
  if (k === "forward") return <ForwardDialog m={dialog.m} chats={chats} onClose={close} onOpen={onOpen} />;
  if (k === "delete") return <DeleteDialog chat={chat} m={dialog.m} everyone={dialog.everyone} onClose={close} />;
  if (k === "info") return <InfoDialog chat={chat} m={dialog.m} onClose={close} />;
  if (k === "reactions") return <ReactionsDialog chat={chat} m={dialog.m} onClose={close} />;
  if (k === "disappear") return <DisappearDialog chat={chat} onClose={close} />;
  if (k === "mute") return <MuteDialog chat={chat} onClose={close} />;
  if (k === "clear") return <Confirm title="Clear this chat?" text="Messages are removed from this chat for you. Others still see them." ok="Clear chat" danger onOk={() => Repo.clearChat(chat.id)} onClose={close} />;
  if (k === "block") return <Confirm title={`Block ${nameOf(other)}?`} text="Blocked contacts can't call you or send you messages." ok="Block" danger onOk={() => Repo.setBlocked(other, true)} onClose={close} />;
  if (k === "leave") return <Confirm title={`Exit "${chat.name}"?`} text="You won't get messages from this group any more." ok="Exit group" danger onOk={() => Repo.leaveGroup(chat)} onClose={close} />;
  return null;
}

function AttachDialog({ chat, files, asDocs, asStickers, viewOnce, replyTo, onDone, onClose }) {
  const toast = useToast();
  const [caption, setCaption] = useState("");
  const [busy, setBusy] = useState(false);
  const isWebp = (f) => f.type === "image/webp" || /\.webp$/i.test(f.name);
  const kinds = files.map((f) => (asDocs ? "doc" : asStickers || (!viewOnce && isWebp(f)) ? "sticker" : f.type.startsWith("image/") && !/svg|gif/.test(f.type) ? "image" : f.type.startsWith("video/") ? "video" : "doc"));
  const previews = useMemo(() => files.map((f, i) => (kinds[i] !== "doc" ? URL.createObjectURL(f) : "")), [files]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => () => previews.forEach((u) => u && URL.revokeObjectURL(u)), [previews]);
  const tooBig = files.filter((f, i) => (kinds[i] === "sticker" ? f.size > Repo.STICKER_MAX_BYTES : kinds[i] !== "image" && f.size > Blobs.MAX_BYTES));
  const send = async () => {
    setBusy(true);
    let failed = 0;
    for (let i = 0; i < files.length; i++) {
      const f = files[i];
      const cap = i === 0 ? caption.trim() : "";
      const reply = i === 0 ? replyTo : null;
      if (tooBig.includes(f)) { failed++; continue; }
      try {
        if (kinds[i] === "sticker") await Repo.sendSticker(chat, f, reply);
        else if (kinds[i] === "image") await Repo.sendImage(chat, f, cap, reply, !!viewOnce);
        else if (kinds[i] === "video") await Repo.sendVideo(chat, f, cap, reply);
        else await Repo.sendDocument(chat, f, reply);
      } catch (e) { failed++; toast(e?.message || `Couldn't send ${f.name}`); }
    }
    if (!failed || failed < files.length) onDone(); else setBusy(false);
  };
  return (
    <Dialog wide title={viewOnce ? "Send a view once photo" : kinds.every((k) => k === "sticker") ? (files.length > 1 ? `Send ${files.length} stickers` : "Send sticker") : files.length > 1 ? `Send ${files.length} files` : "Send"} onClose={onClose} buttons={<>
      <button className="btn ghost" onClick={onClose}>Cancel</button>
      <button className="btn" disabled={busy || tooBig.length === files.length} onClick={send}>{busy ? "Sending…" : "Send"}</button>
    </>}>
      <div style={{ display: "grid", gap: 10, gridTemplateColumns: files.length > 1 ? "repeat(auto-fill, minmax(140px, 1fr))" : "1fr" }}>
        {files.map((f, i) => (
          <div key={i}>
            {kinds[i] === "sticker" ? <img className="sticker-img" src={previews[i]} alt="" />
              : kinds[i] === "image" ? <img className="preview-media" src={previews[i]} alt="" style={files.length > 1 ? { height: 120, width: "100%", objectFit: "cover" } : undefined} />
              : kinds[i] === "video" ? <video className="preview-media" src={previews[i]} controls={files.length === 1} muted style={files.length > 1 ? { height: 120, width: "100%", objectFit: "cover" } : undefined} />
                : <div className="doc" style={{ cursor: "default" }}><div className="ext">{(f.name.split(".").pop() || "file").slice(0, 4)}</div><div className="info"><div className="fname">{f.name}</div><div className="fsize">{(f.size / 1024 / 1024).toFixed(2)} MB</div></div></div>}
            {tooBig.includes(f) && <div style={{ color: "var(--danger)", fontSize: 12.5, marginTop: 4 }}>{kinds[i] === "sticker" ? "Too big: stickers up to 1 MB can be sent" : "Too big: files up to 5 MB can be sent"}</div>}
          </div>
        ))}
      </div>
      {!viewOnce && kinds.some((x) => x === "image" || x === "video") && (
        <input className="input" style={{ marginTop: 12 }} placeholder="Add a caption" value={caption} maxLength={1000} autoFocus
          onChange={(e) => setCaption(e.target.value)} onKeyDown={(e) => { if (e.key === "Enter" && !busy) send(); }} />
      )}
      {viewOnce && <p style={{ color: "var(--muted)", fontSize: 13 }}>They can open it once. It can't be saved or forwarded.</p>}
    </Dialog>
  );
}

function PollDialog({ chat, onClose }) {
  const [q, setQ] = useState("");
  const [opts, setOpts] = useState(["", ""]);
  const valid = q.trim() && opts.filter((o) => o.trim()).length >= 2;
  return (
    <Dialog title="Create poll" onClose={onClose} buttons={<>
      <button className="btn ghost" onClick={onClose}>Cancel</button>
      <button className="btn" disabled={!valid} onClick={() => { Repo.sendPoll(chat, q.trim(), opts.map((o) => o.trim()).filter(Boolean)); onClose(); }}>Send</button>
    </>}>
      <label className="field-label">Question</label>
      <input className="input" autoFocus value={q} maxLength={300} onChange={(e) => setQ(e.target.value)} placeholder="Ask a question" />
      <label className="field-label">Options</label>
      {opts.map((o, i) => (
        <div key={i} style={{ display: "flex", gap: 6, marginBottom: 6 }}>
          <input className="input" value={o} maxLength={100} placeholder={`Option ${i + 1}`} onChange={(e) => {
            const n = [...opts]; n[i] = e.target.value;
            if (i === n.length - 1 && e.target.value && n.length < 10) n.push("");
            setOpts(n);
          }} />
          {opts.length > 2 && <IconButton icon="close" title="Remove" size={18} onClick={() => setOpts(opts.filter((_, j) => j !== i))} />}
        </div>
      ))}
    </Dialog>
  );
}

function ForwardDialog({ m, chats, onClose, onOpen }) {
  const [picked, setPicked] = useState([]);
  const [q, setQ] = useState("");
  const list = chats.filter((c) => (c.isGroup || c.lastMessage || c.members.length) && chatTitle(c).toLowerCase().includes(q.toLowerCase()))
    .sort((a, b) => (b.lastMessage?.ts || b.updatedAt) - (a.lastMessage?.ts || a.updatedAt));
  const blocked = session.get().me?.blocked || [];
  return (
    <Dialog title="Forward message to" onClose={onClose} buttons={<>
      <button className="btn ghost" onClick={onClose}>Cancel</button>
      <button className="btn" disabled={!picked.length} onClick={() => {
        const targets = chats.filter((c) => picked.includes(c.id));
        Repo.forward(m, targets);
        onClose();
        if (targets.length === 1) onOpen(targets[0].id);
      }}>Send{picked.length ? ` (${picked.length})` : ""}</button>
    </>}>
      <input className="input" placeholder="Search chats" value={q} onChange={(e) => setQ(e.target.value)} style={{ marginBottom: 8 }} autoFocus />
      <div style={{ maxHeight: 360, overflowY: "auto" }}>
        {list.map((c) => {
          const isBlocked = !c.isGroup && blocked.includes(otherOf(c));
          return (
            <label key={c.id} className="check-row" style={isBlocked ? { opacity: .5 } : undefined}>
              <input type="checkbox" disabled={isBlocked} checked={picked.includes(c.id)} onChange={() => setPicked((p) => (p.includes(c.id) ? p.filter((x) => x !== c.id) : picked.length >= 5 ? p : [...p, c.id]))} />
              <Avatar name={chatTitle(c)} photo={chatPhoto(c)} seed={c.isGroup ? c.id : otherOf(c)} group={c.isGroup} size={36} />
              <span>{chatTitle(c)}</span>
            </label>
          );
        })}
      </div>
      <p style={{ color: "var(--muted)", fontSize: 12.5, marginBottom: 0 }}>You can forward to up to 5 chats at once.</p>
    </Dialog>
  );
}

function DeleteDialog({ chat, m, everyone, onClose }) {
  return (
    <Dialog title="Delete message?" onClose={onClose} buttons={<>
      <button className="btn ghost" onClick={onClose}>Cancel</button>
      <button className="btn ghost" onClick={() => { Repo.deleteForMe(chat.id, m); onClose(); }}>Delete for me</button>
      {everyone && <button className="btn danger" onClick={() => {
        Repo.deleteForEveryone(chat, m);
        if (m.mediaUrl) Blobs.remove(m.mediaUrl);
        if (m.thumbUrl) Blobs.remove(m.thumbUrl);
        onClose();
      }}>Delete for everyone</button>}
    </>}>
      {everyone ? "Delete for everyone removes it for all people in this chat." : "This removes the message from this chat for you."}
    </Dialog>
  );
}

function InfoDialog({ chat, m, onClose }) {
  const me = uid();
  const others = chat.members.filter((x) => x !== me);
  const read = others.filter((o) => (chat.read[o] || 0) >= m.createdAt);
  const delivered = others.filter((o) => !read.includes(o) && (chat.delivered[o] || 0) >= m.createdAt);
  const when = (ms) => `${dayLabel(ms)}, ${timeOf(ms)}`;
  return (
    <Dialog title="Message info" onClose={onClose} buttons={<button className="btn" onClick={onClose}>Close</button>}>
      <p style={{ marginTop: 0, color: "var(--muted)" }}>Sent {m.createdAt ? when(m.createdAt) : "(waiting for connection)"}</p>
      {chat.isGroup ? <>
        <div className="field-label">Read by</div>
        {read.length ? read.map((o) => <div key={o} style={{ padding: "3px 0" }}>{nameOf(o)}</div>) : <div style={{ color: "var(--muted)" }}>No one yet</div>}
        <div className="field-label">Delivered to</div>
        {delivered.length ? delivered.map((o) => <div key={o} style={{ padding: "3px 0" }}>{nameOf(o)}</div>) : <div style={{ color: "var(--muted)" }}>{read.length === others.length ? "Everyone has read it" : "No one else yet"}</div>}
      </> : others.length ? (
        <div>{read.length ? "Read" : delivered.length ? "Delivered" : "Sent, not delivered yet"}</div>
      ) : <div>Saved for you</div>}
      <p style={{ color: "var(--muted)", fontSize: 12.5 }}>People who turned off read receipts show as delivered.</p>
    </Dialog>
  );
}

function ReactionsDialog({ chat, m, onClose }) {
  const me = uid();
  const entries = Object.entries(m.reactions);
  return (
    <Dialog title={`Reactions (${entries.length})`} onClose={onClose} buttons={<button className="btn" onClick={onClose}>Close</button>}>
      {entries.map(([who, e]) => (
        <div key={who} className="check-row" onClick={() => { if (who === me) { Repo.react(chat.id, m, ""); onClose(); } }} style={{ cursor: who === me ? "pointer" : "default" }}>
          <Avatar name={nameOf(who)} photo={user(who)?.photoUrl} seed={who} size={34} />
          <div style={{ flex: 1 }}>{who === me ? "You" : nameOf(who)}{who === me && <div style={{ color: "var(--muted)", fontSize: 12 }}>Click to remove</div>}</div>
          <span style={{ fontSize: 22 }}>{e}</span>
        </div>
      ))}
    </Dialog>
  );
}

const DISAPPEAR = [[0, "Off"], [24 * 3600000, "24 hours"], [7 * 24 * 3600000, "7 days"], [90 * 24 * 3600000, "90 days"]];
function DisappearDialog({ chat, onClose }) {
  const [v, setV] = useState(chat.disappearAfter);
  return (
    <Dialog title="Disappearing messages" onClose={onClose} buttons={<>
      <button className="btn ghost" onClick={onClose}>Cancel</button>
      <button className="btn" onClick={() => { if (v !== chat.disappearAfter) Repo.setDisappearing(chat, v); onClose(); }}>OK</button>
    </>}>
      <p style={{ marginTop: 0, color: "var(--muted)" }}>New messages in this chat vanish after the time you pick. Messages sent before are not affected.</p>
      {DISAPPEAR.map(([ms, l]) => <label key={ms} className="radio"><input type="radio" checked={v === ms} onChange={() => setV(ms)} />{l}</label>)}
    </Dialog>
  );
}
