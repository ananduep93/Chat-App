import { useEffect, useMemo, useState } from "react";
import { uid } from "../lib/firebase.js";
import * as Repo from "../lib/repo.js";
import { session, chatTitle, chatPhoto, otherOf, user, displayName, nameOf } from "../lib/session.js";
import { prefs, setPref, drafts, broadcasts } from "../lib/prefs.js";
import { useStore } from "../lib/store.js";
import { listTime, previewOf, isOnlineNow, uuid } from "../lib/util.js";
import { call } from "../lib/calls.js";
import { Avatar, Icon, IconButton, Dialog, useMenu, useToast } from "./common.jsx";
import { ChatView } from "./Chat.jsx";
import { UpdatesList } from "./Status.jsx";
import { CallsList, CallOverlay } from "./Calls.jsx";
import { SettingsPanel } from "./Settings.jsx";
import { isWeb } from "../lib/web.js";

export function useTick(ms) {
  const [t, setT] = useState(Date.now());
  useEffect(() => { const i = setInterval(() => setT(Date.now()), ms); return () => clearInterval(i); }, [ms]);
  return t;
}

export function typingNames(chat, now) {
  return Object.entries(chat.typing || {}).filter(([u, ts]) => u !== uid() && ts > 0 && now - ts < 10000).map(([u]) => u);
}

function isMutedLocal(chat, p) {
  const until = p.mutedUntil?.[chat.id];
  return chat.mutedBy.includes(uid()) || (until !== undefined && (until === 0 || until > Date.now()));
}

export function Home() {
  const [tab, setTab] = useState("chats");
  const [panel, setPanel] = useState(null);
  const [openId, setOpenId] = useState("");
  const chats = useStore(session, (s) => s.chats);
  const statuses = useStore(session, (s) => s.statuses);
  const me = useStore(session, (s) => s.me);
  const phase = useStore(call, (s) => s.phase);

  useEffect(() => { session.patch({ openChatId: openId }); }, [openId]);
  useEffect(() => {
    const h = (e) => { setTab("chats"); setPanel(null); showChat(e.detail); };
    window.addEventListener("open-chat", h);
    // Web: a tapped notification can open the app at /#chat=<id>.
    const m = /^#chat=(.+)$/.exec(location.hash);
    if (isWeb && m) { history.replaceState(null, "", location.pathname); showChat(decodeURIComponent(m[1])); }
    // Web on a phone: the back button / back swipe closes the open chat instead of leaving the app.
    const pop = () => { if (!history.state?.chat) setOpenId(""); };
    if (isWeb) window.addEventListener("popstate", pop);
    return () => { window.removeEventListener("open-chat", h); window.removeEventListener("popstate", pop); };
  }, []);
  useEffect(() => {
    const k = (e) => {
      if (e.ctrlKey && e.key.toLowerCase() === "n") { e.preventDefault(); setTab("chats"); setPanel("newchat"); }
      if (e.key === "Escape" && !document.querySelector(".backdrop, .menu, .viewer, .status-view")) closeChat();
    };
    window.addEventListener("keydown", k);
    return () => window.removeEventListener("keydown", k);
  }, []);

  const unreadChats = chats.filter((c) => (c.unread[uid()] || 0) > 0 && !c.archivedBy.includes(uid())).length;
  const unseen = useMemo(() => {
    const by = new Set(statuses.filter((s) => s.userId !== uid() && !s.viewers.includes(uid())).map((s) => s.userId));
    return by.size;
  }, [statuses]);
  const openChat = chats.find((c) => c.id === openId);
  const open = (id) => { showChat(id); setTab("chats"); setPanel(null); };
  function showChat(id) {
    if (isWeb && id) {
      if (history.state?.chat) history.replaceState({ chat: id }, "");
      else history.pushState({ chat: id }, "");
    }
    setOpenId(id);
  }
  function closeChat() {
    if (isWeb && history.state?.chat) history.back(); // popstate clears openId
    else setOpenId("");
  }

  return (
    <div className={`app ${openChat ? "has-chat" : ""}`}>
      <nav className="rail">
        <RailBtn icon="chat" title="Chats" on={tab === "chats"} count={unreadChats} onClick={() => { setTab("chats"); setPanel(null); }} />
        <RailBtn icon="status" title="Updates" on={tab === "updates"} count={unseen} onClick={() => setTab("updates")} />
        <RailBtn icon="call" title="Calls" on={tab === "calls"} onClick={() => setTab("calls")} />
        <div className="grow" />
        <RailBtn icon="settings" title="Settings" on={tab === "settings"} onClick={() => setTab("settings")} />
        <button className="rail-btn rail-profile" title="Profile" onClick={() => { setTab("settings"); }}>
          <Avatar name={me?.name} photo={me?.photoUrl} size={34} seed={uid()} />
        </button>
      </nav>
      <aside className="sidebar">
        {tab === "chats" && !panel && <ChatList openId={openId} onOpen={open} onPanel={setPanel} />}
        {tab === "chats" && panel === "archived" && <ChatList archived openId={openId} onOpen={open} onPanel={setPanel} />}
        {tab === "chats" && panel === "newchat" && <NewChat onBack={() => setPanel(null)} onOpen={open} onPanel={setPanel} />}
        {tab === "chats" && panel === "newgroup" && <NewGroup onBack={() => setPanel("newchat")} onOpen={open} />}
        {tab === "chats" && panel === "broadcasts" && <BroadcastLists onBack={() => setPanel(null)} onPanel={setPanel} />}
        {tab === "chats" && panel === "newbroadcast" && <NewBroadcast onBack={() => setPanel("broadcasts")} onPanel={setPanel} />}
        {tab === "chats" && panel?.startsWith("broadcast:") && <BroadcastSend id={panel.slice(10)} onBack={() => setPanel("broadcasts")} />}
        {tab === "updates" && <UpdatesList />}
        {tab === "calls" && <CallsList onOpen={open} />}
        {tab === "settings" && <SettingsPanel />}
      </aside>
      <main className="main">
        {openChat ? <ChatView key={openChat.id} chat={openChat} onClose={closeChat} onOpen={open} /> : <Welcome />}
      </main>
      {phase !== "idle" && <CallOverlay />}
    </div>
  );
}

function RailBtn({ icon, title, on, count, onClick }) {
  return (
    <button className={`rail-btn ${on ? "on" : ""}`} title={title} aria-label={title} onClick={onClick}>
      <Icon name={icon} size={24} />
      {count > 0 && <span className="dot">{count > 99 ? "99+" : count}</span>}
    </button>
  );
}

function Welcome() {
  return (
    <div className="welcome">
      <div>
        <img className="logo" src="/icon.png" alt="" />
        <h2>{isWeb ? "Chat App on the web" : "Chat App for Windows"}</h2>
        <p>Send and receive messages, photos and calls from {isWeb ? "this browser" : "your laptop"}.<br />Your chats are the same as on your phone.</p>
        <p style={{ fontSize: 12.5, marginTop: 24 }}>Ctrl+N starts a new chat · Enter sends · Shift+Enter adds a new line</p>
      </div>
    </div>
  );
}

export function MuteDialog({ chat, onClose }) {
  const [choice, setChoice] = useState(0);
  return (
    <Dialog title="Mute notifications" onClose={onClose} buttons={<>
      <button className="btn ghost" onClick={onClose}>Cancel</button>
      <button className="btn" onClick={() => {
        const now = Date.now();
        const m = { ...prefs.get().mutedUntil };
        if (choice === 0) m[chat.id] = now + 8 * 3600000;
        else if (choice === 1) m[chat.id] = now + 7 * 24 * 3600000;
        else { m[chat.id] = 0; Repo.setMuted(chat.id, true); }
        setPref("mutedUntil", m);
        onClose();
      }}>Mute</button>
    </>}>
      <p style={{ marginTop: 0 }}>You won't get notifications from this chat. Messages still arrive.</p>
      {["8 hours", "1 week", "Always"].map((l, i) => (
        <label key={l} className="radio"><input type="radio" checked={choice === i} onChange={() => setChoice(i)} />{l}</label>
      ))}
    </Dialog>
  );
}

export function unmute(chat) {
  const m = { ...prefs.get().mutedUntil };
  delete m[chat.id];
  setPref("mutedUntil", m);
  if (chat.mutedBy.includes(uid())) Repo.setMuted(chat.id, false);
}

function ChatList({ archived = false, openId, onOpen, onPanel }) {
  const chats = useStore(session, (s) => s.chats);
  const users = useStore(session, (s) => s.users);
  const loaded = useStore(session, (s) => s.chatsLoaded);
  const p = useStore(prefs, (s) => s);
  const draftMap = useStore(drafts, (s) => s);
  const [q, setQ] = useState("");
  const [filter, setFilter] = useState("all");
  const [muteFor, setMuteFor] = useState(null);
  const [openMenu, menu] = useMenu();
  const now = useTick(4000);
  const me = uid();

  const visible = chats.filter((c) => c.isGroup || c.lastMessage);
  const archivedCount = visible.filter((c) => c.archivedBy.includes(me)).length;
  const query = q.trim().toLowerCase();
  const list = visible
    .filter((c) => c.archivedBy.includes(me) === archived)
    .filter((c) => filter === "all" || (filter === "unread" ? (c.unread[me] || 0) > 0 : c.isGroup))
    .filter((c) => !query || chatTitle(c).toLowerCase().includes(query) || (c.lastMessage?.text || "").toLowerCase().includes(query))
    .sort((a, b) => (Number(b.pinnedBy.includes(me)) - Number(a.pinnedBy.includes(me))) || ((b.lastMessage?.ts || b.updatedAt) - (a.lastMessage?.ts || a.updatedAt)));

  const directWith = new Set(chats.filter((c) => !c.isGroup).map(otherOf));
  const people = query ? Object.values(users).filter((u) => u.uid !== me && !directWith.has(u.uid) && (displayName(u).toLowerCase().includes(query) || u.phone.includes(query))) : [];

  const chatMenu = (e, c) => {
    const pinned = c.pinnedBy.includes(me);
    const muted = isMutedLocal(c, p);
    const isArch = c.archivedBy.includes(me);
    openMenu(e, [
      { label: isArch ? "Unarchive chat" : "Archive chat", icon: "archive", onClick: () => Repo.setArchived(c.id, !isArch) },
      { label: pinned ? "Unpin chat" : "Pin chat", icon: "pin", onClick: () => Repo.setPinned(c.id, !pinned) },
      { label: muted ? "Unmute notifications" : "Mute notifications", icon: muted ? "bell" : "mute", onClick: () => (muted ? unmute(c) : setMuteFor(c)) },
      (c.unread[me] || 0) > 0 && { label: "Mark as read", icon: "checks", onClick: () => Repo.markRead(c.id, session.get().me?.readReceipts !== false) },
    ]);
  };

  return (
    <>
      <div className="side-head">
        {archived ? <IconButton icon="back" title="Back" onClick={() => onPanel(null)} /> : null}
        <h1>{archived ? "Archived" : <span className="brand">Chat App</span>}</h1>
        {!archived && <IconButton icon="newchat" title="New chat (Ctrl+N)" onClick={() => onPanel("newchat")} />}
        {!archived && <IconButton icon="more" title="More" onClick={(e) => openMenu(e, [
          { label: "New group", icon: "group", onClick: () => onPanel("newgroup") },
          { label: "Broadcast lists", icon: "broadcast", onClick: () => onPanel("broadcasts") },
          { label: "Archived chats", icon: "archive", onClick: () => onPanel("archived") },
        ])} />}
      </div>
      <div className="search">
        <Icon name="search" size={19} style={{ color: "var(--muted)" }} />
        <input placeholder="Search" value={q} onChange={(e) => setQ(e.target.value)} />
        {q && <IconButton icon="close" title="Clear" size={18} onClick={() => setQ("")} style={{ width: 28, height: 28 }} />}
      </div>
      {!archived && (
        <div className="chips">
          {[["all", "All"], ["unread", "Unread"], ["groups", "Groups"]].map(([k, l]) => (
            <button key={k} className={`chip ${filter === k ? "on" : ""}`} onClick={() => setFilter(k)}>{l}</button>
          ))}
        </div>
      )}
      <div className="list">
        {!archived && archivedCount > 0 && !query && (
          <div className="row" onClick={() => onPanel("archived")}>
            <div style={{ width: 46, display: "grid", placeItems: "center", color: "var(--accent)" }}><Icon name="archive" /></div>
            <div className="body"><div className="name" style={{ fontWeight: 500 }}>Archived</div></div>
            <span className="time">{archivedCount}</span>
          </div>
        )}
        {list.map((c) => <ChatRow key={c.id} chat={c} sel={c.id === openId} now={now} draft={draftMap[c.id]} muted={isMutedLocal(c, p)} onOpen={() => onOpen(c.id)} onMenu={(e) => chatMenu(e, c)} />)}
        {people.length > 0 && <div className="section-label">Contacts</div>}
        {people.map((u) => (
          <div key={u.uid} className="row" onClick={async () => onOpen(await Repo.openDirectChat(u.uid))}>
            <Avatar name={displayName(u)} photo={u.photoUrl} seed={u.uid} />
            <div className="body"><div className="name">{displayName(u)}</div><div className="preview">{u.about}</div></div>
          </div>
        ))}
        {loaded && !list.length && !people.length && (
          <div className="empty">{query ? `No results for "${q}"` : archived ? "No archived chats" : filter !== "all" ? "Nothing here" : "No chats yet. Start one with the new chat button."}</div>
        )}
        {!loaded && <div className="empty"><span className="spinner" /></div>}
      </div>
      {menu}
      {muteFor && <MuteDialog chat={muteFor} onClose={() => setMuteFor(null)} />}
    </>
  );
}

function ChatRow({ chat, sel, now, draft, muted, onOpen, onMenu }) {
  useStore(session, (s) => s.users); // re-render on name/photo changes
  const me = uid();
  const lm = chat.lastMessage;
  const unread = chat.unread[me] || 0;
  const typing = typingNames(chat, now);
  const other = otherOf(chat);
  const ou = user(other);
  const cleared = chat.clearedAt[me] || 0;
  let preview = lm && lm.ts > cleared ? (lm.type === "deleted" ? previewOf("deleted", "") : previewOf(lm.type, lm.text)) : "";
  if (lm && chat.isGroup && lm.senderId && lm.type !== "deleted" && lm.ts > cleared) preview = `${lm.senderId === me ? "You" : nameOf(lm.senderId, "")}: ${preview}`;
  const mine = lm && lm.senderId === me && lm.type !== "deleted" && lm.ts > cleared;
  let tick = null;
  if (mine && !chat.isGroup) {
    const r = chat.read[other] || 0;
    const d = chat.delivered[other] || 0;
    tick = r >= lm.ts ? "read" : d >= lm.ts ? "delivered" : "sent";
  }
  return (
    <div className={`row ${sel ? "sel" : ""}`} onClick={onOpen} onContextMenu={onMenu}>
      <Avatar name={chatTitle(chat)} photo={chatPhoto(chat)} seed={chat.isGroup ? chat.id : other} group={chat.isGroup} online={!chat.isGroup && isOnlineNow(ou)} />
      <div className="body">
        <div className="top">
          <span className="name">{chatTitle(chat)}</span>
          <span className={`time ${unread ? "unread" : ""}`}>{listTime(lm?.ts || chat.updatedAt)}</span>
        </div>
        <div className="bottom">
          {typing.length ? (
            <span className="preview typing">{chat.isGroup ? `${nameOf(typing[0], "Someone")} is typing…` : "typing…"}</span>
          ) : draft && !sel ? (
            <span className="preview"><b style={{ color: "var(--accent)" }}>Draft:</b> {draft}</span>
          ) : (
            <span className="preview">
              {tick && <Icon name={tick === "sent" ? "check" : "checks"} size={16} style={{ color: tick === "read" ? "var(--read)" : "var(--muted)", flex: "none" }} />}
              {chat.disappearAfter > 0 && <Icon name="timer" size={14} style={{ flex: "none" }} />}
              <span style={{ overflow: "hidden", textOverflow: "ellipsis" }}>{preview}</span>
            </span>
          )}
          {muted && <Icon name="mute" size={16} style={{ color: "var(--muted)" }} />}
          {chat.pinnedBy.includes(me) && <Icon name="pin" size={16} style={{ color: "var(--muted)" }} />}
          {unread > 0 && <span className={`badge ${muted ? "muted" : ""}`}>{unread}</span>}
        </div>
      </div>
      <button className="icon-btn" style={{ width: 26, height: 26, marginRight: -6 }} title="Chat options" onClick={(e) => { e.stopPropagation(); onMenu(e); }}><Icon name="down" size={20} /></button>
    </div>
  );
}

/** Everyone you can reach: people you chat with or share a group with. */
export function useContacts() {
  const users = useStore(session, (s) => s.users);
  return useMemo(() => Object.values(users).filter((u) => u.uid !== uid() && u.name).sort((a, b) => displayName(a).localeCompare(displayName(b))), [users]);
}

/** Finds someone by phone number, like the phone app finds contacts. */
export function PhoneLookup({ onFound }) {
  const [num, setNum] = useState("");
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState("");
  const toast = useToast();
  async function go() {
    const digits = num.replace(/[^\d+]/g, "");
    if (digits.replace(/\D/g, "").length < 6) { setMsg("Type the full number with its country code, like +91 98765 43210."); return; }
    setBusy(true);
    setMsg("");
    const meUser = session.get().me;
    const myCode = (meUser?.phone || "").match(/^\+(91|1|44|971|966|974|965|968|973|61|65|60|\d{2})/)?.[1] || "91";
    const candidates = digits.startsWith("+") ? [digits] : [`+${myCode}${digits.replace(/^0+/, "")}`, `+${digits}`];
    try {
      const found = await Repo.findUsersByPhones(candidates);
      if (found.length) { onFound(found[0]); setNum(""); } else setMsg("No one with this number uses Chat App yet.");
    } catch { toast("Couldn't search. Check your connection."); } finally { setBusy(false); }
  }
  return (
    <div style={{ padding: "4px 14px 10px" }}>
      <div className="search" style={{ margin: 0 }}>
        <Icon name="call" size={18} style={{ color: "var(--muted)" }} />
        <input placeholder="Phone number, e.g. +91 98765 43210" value={num} onChange={(e) => setNum(e.target.value)} onKeyDown={(e) => e.key === "Enter" && go()} />
        <button className="btn" style={{ padding: "5px 12px" }} disabled={busy} onClick={go}>{busy ? "…" : "Find"}</button>
      </div>
      {msg && <div style={{ color: "var(--muted)", fontSize: 13, padding: "8px 4px 0" }}>{msg}</div>}
    </div>
  );
}

function NewChat({ onBack, onOpen, onPanel }) {
  const contacts = useContacts();
  const [q, setQ] = useState("");
  const query = q.toLowerCase();
  const list = contacts.filter((u) => !query || displayName(u).toLowerCase().includes(query) || u.phone.includes(query));
  return (
    <>
      <div className="side-head"><IconButton icon="back" title="Back" onClick={onBack} /><h1 style={{ fontSize: 19 }}>New chat</h1></div>
      <div className="search"><Icon name="search" size={19} style={{ color: "var(--muted)" }} /><input autoFocus placeholder="Search name or number" value={q} onChange={(e) => setQ(e.target.value)} /></div>
      <div className="list">
        <div className="row" onClick={() => onPanel("newgroup")}>
          <div className="avatar" style={{ width: 46, height: 46, background: "var(--accent)" }}><Icon name="group" /></div>
          <div className="body"><div className="name">New group</div></div>
        </div>
        <div className="row" onClick={async () => onOpen(await Repo.openDirectChat(uid()))}>
          <Avatar name={session.get().me?.name} photo={session.get().me?.photoUrl} seed={uid()} />
          <div className="body"><div className="name">Message yourself</div></div>
        </div>
        <div className="section-label">Find by phone number</div>
        <PhoneLookup onFound={async (u) => onOpen(await Repo.openDirectChat(u.uid))} />
        {list.length > 0 && <div className="section-label">People on Chat App</div>}
        {list.map((u) => (
          <div key={u.uid} className="row" onClick={async () => onOpen(await Repo.openDirectChat(u.uid))}>
            <Avatar name={displayName(u)} photo={u.photoUrl} seed={u.uid} online={isOnlineNow(u)} />
            <div className="body"><div className="name">{displayName(u)}</div><div className="preview">{u.about || u.phone}</div></div>
          </div>
        ))}
      </div>
    </>
  );
}

/** Pick people: from the ones you know, or by phone number. */
export function MemberPicker({ title, exclude = [], onBack, onNext, nextLabel = "Next" }) {
  const contacts = useContacts();
  const [picked, setPicked] = useState([]);
  const [extra, setExtra] = useState([]);
  const [q, setQ] = useState("");
  const all = [...contacts, ...extra.filter((e) => !contacts.some((c) => c.uid === e.uid))].filter((u) => !exclude.includes(u.uid));
  const list = all.filter((u) => !q || displayName(u).toLowerCase().includes(q.toLowerCase()) || u.phone.includes(q));
  const toggle = (id) => setPicked((p) => (p.includes(id) ? p.filter((x) => x !== id) : [...p, id]));
  return (
    <>
      <div className="side-head">
        <IconButton icon="back" title="Back" onClick={onBack} />
        <h1 style={{ fontSize: 19 }}>{title}</h1>
        <button className="btn" disabled={!picked.length} onClick={() => onNext(picked)}>{nextLabel}</button>
      </div>
      <div className="search"><Icon name="search" size={19} style={{ color: "var(--muted)" }} /><input placeholder="Search" value={q} onChange={(e) => setQ(e.target.value)} /></div>
      {picked.length > 0 && <div style={{ padding: "0 16px 8px", color: "var(--muted)", fontSize: 13 }}>{picked.length} selected: {picked.map((id) => displayName(all.find((u) => u.uid === id))).join(", ")}</div>}
      <div className="list">
        <PhoneLookup onFound={(u) => { setExtra((x) => [...x, u]); setPicked((p) => (p.includes(u.uid) ? p : [...p, u.uid])); }} />
        {list.map((u) => (
          <label key={u.uid} className="row">
            <Avatar name={displayName(u)} photo={u.photoUrl} seed={u.uid} />
            <div className="body"><div className="name">{displayName(u)}</div><div className="preview">{u.about || u.phone}</div></div>
            <input type="checkbox" style={{ width: 18, height: 18, accentColor: "var(--accent)" }} checked={picked.includes(u.uid)} onChange={() => toggle(u.uid)} />
          </label>
        ))}
        {!list.length && <div className="empty">People you chat with show up here. You can also find someone by phone number above.</div>}
      </div>
    </>
  );
}

function NewGroup({ onBack, onOpen }) {
  const [members, setMembers] = useState(null);
  const [name, setName] = useState("");
  const [photo, setPhoto] = useState(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();
  if (!members) return <MemberPicker title="Add group members" onBack={onBack} onNext={setMembers} exclude={[uid()]} />;
  return (
    <>
      <div className="side-head"><IconButton icon="back" title="Back" onClick={() => setMembers(null)} /><h1 style={{ fontSize: 19 }}>New group</h1></div>
      <div style={{ padding: 20 }}>
        <div className="photo-pick" onClick={() => { const i = document.createElement("input"); i.type = "file"; i.accept = "image/*"; i.onchange = () => setPhoto(i.files?.[0] || null); i.click(); }}>
          <div className="avatar" style={{ width: 96, height: 96, background: "var(--panel2)", color: "var(--muted)" }}>
            {photo ? <img src={URL.createObjectURL(photo)} alt="" /> : <Icon name="group" size={46} />}
          </div>
          <span className="cam"><Icon name="camera" size={16} /></span>
        </div>
        <label className="field-label">Group name</label>
        <input className="input" autoFocus value={name} maxLength={60} onChange={(e) => setName(e.target.value)} />
        <p style={{ color: "var(--muted)", fontSize: 13 }}>{members.length} members: {members.map((m) => nameOf(m)).join(", ")}</p>
        <button className="btn big" style={{ width: "100%" }} disabled={!name.trim() || busy} onClick={async () => {
          setBusy(true);
          try { onOpen(await Repo.createGroup(name, members, photo)); } catch (e) { toast(e?.message || "Couldn't create the group"); setBusy(false); }
        }}>{busy ? "Creating…" : "Create group"}</button>
      </div>
    </>
  );
}

function BroadcastLists({ onBack, onPanel }) {
  const lists = useStore(broadcasts, (s) => s);
  return (
    <>
      <div className="side-head"><IconButton icon="back" title="Back" onClick={onBack} /><h1 style={{ fontSize: 19 }}>Broadcast lists</h1><IconButton icon="plus" title="New list" onClick={() => onPanel("newbroadcast")} /></div>
      <div className="list">
        {lists.map((b) => (
          <div key={b.id} className="row" onClick={() => onPanel(`broadcast:${b.id}`)}>
            <div className="avatar" style={{ width: 46, height: 46, background: "var(--accent)" }}><Icon name="broadcast" /></div>
            <div className="body"><div className="name">{b.name}</div><div className="preview">{b.members.length} recipients</div></div>
          </div>
        ))}
        {!lists.length && <div className="empty">Send one message to many people at once. Each person gets it as a normal one-to-one chat. Lists are kept on this computer.</div>}
      </div>
    </>
  );
}

function NewBroadcast({ onBack, onPanel }) {
  const [picked, setPicked] = useState(null);
  const [name, setName] = useState("");
  if (!picked) return <MemberPicker title="New broadcast" exclude={[uid()]} onBack={onBack} onNext={setPicked} />;
  return (
    <Dialog title="Name this list" onClose={() => setPicked(null)} buttons={<>
      <button className="btn ghost" onClick={() => setPicked(null)}>Back</button>
      <button className="btn" onClick={() => {
        const id = uuid();
        broadcasts.set((l) => [...l, { id, name: name.trim() || "Broadcast list", members: [...new Set(picked)].slice(0, 256) }]);
        onPanel(`broadcast:${id}`);
      }}>Create</button>
    </>}>
      <input className="input" autoFocus placeholder="e.g. Class friends" value={name} maxLength={50} onChange={(e) => setName(e.target.value)} />
    </Dialog>
  );
}

function BroadcastSend({ id, onBack }) {
  const list = useStore(broadcasts, (s) => s.find((b) => b.id === id));
  const [text, setText] = useState("");
  const [sent, setSent] = useState([]);
  const [confirm, setConfirm] = useState(false);
  const toast = useToast();
  if (!list) return null;
  async function send() {
    const t = text.trim();
    if (!t) return;
    setText("");
    let n = 0;
    for (const m of list.members) {
      try {
        const chatId = await Repo.openDirectChat(m);
        const chat = session.get().chats.find((c) => c.id === chatId) || { id: chatId, type: "direct", isGroup: false, members: [uid(), m].sort(), disappearAfter: 0 };
        Repo.sendText(chat, t, null);
        n++;
      } catch { /* skip */ }
    }
    setSent((s) => [...s, { t, at: Date.now() }]);
    toast(`Sent to ${n} of ${list.members.length}`);
  }
  return (
    <>
      <div className="side-head">
        <IconButton icon="back" title="Back" onClick={onBack} />
        <div style={{ flex: 1 }}><div style={{ fontWeight: 600, fontSize: 16 }}>{list.name}</div><div style={{ color: "var(--muted)", fontSize: 12.5 }}>{list.members.map((m) => nameOf(m)).join(", ")}</div></div>
        <IconButton icon="delete" title="Delete list" onClick={() => setConfirm(true)} />
      </div>
      <div className="list" style={{ padding: 14 }}>
        {sent.map((s) => <div key={s.at} className="msg out"><div className="bubble"><span className="text">{s.t}</span></div></div>)}
        {!sent.length && <div className="empty">Messages go to each person separately. Only people who have your number saved will get them, as on the phone.</div>}
      </div>
      <div className="composer"><div className="bar">
        <div className="field"><textarea rows={1} placeholder="Message" value={text} onChange={(e) => setText(e.target.value)} onKeyDown={(e) => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); send(); } }} /></div>
        <button className="send-btn" disabled={!text.trim()} onClick={send}><Icon name="send" /></button>
      </div></div>
      {confirm && <Dialog title="Delete this broadcast list?" onClose={() => setConfirm(false)} buttons={<>
        <button className="btn ghost" onClick={() => setConfirm(false)}>Cancel</button>
        <button className="btn danger" onClick={() => { broadcasts.set((l) => l.filter((b) => b.id !== id)); onBack(); }}>Delete</button>
      </>}>Messages already sent stay in each chat.</Dialog>}
    </>
  );
}
