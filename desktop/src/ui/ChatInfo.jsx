import { useEffect, useState } from "react";
import { uid } from "../lib/firebase.js";
import * as Repo from "../lib/repo.js";
import { session, chatTitle, chatPhoto, otherOf, user, nameOf, displayName } from "../lib/session.js";
import { useStore } from "../lib/store.js";
import { lastSeenText, disappearLabel, timeOf, dayLabel, previewOf, isOnlineNow } from "../lib/util.js";
import { Avatar, Icon, IconButton, Dialog, Confirm, Switch, useMenu, useToast, pickFiles } from "./common.jsx";
import { MemberPicker } from "./Home.jsx";

export function ChatInfo({ chat, onClose, onOpen, onStarred, onDisappear, onMute, muted }) {
  const me = uid();
  const toast = useToast();
  const meUser = useStore(session, (s) => s.me);
  useStore(session, (s) => s.users);
  const chats = useStore(session, (s) => s.chats);
  const [openMenu, menu] = useMenu();
  const [edit, setEdit] = useState(false);
  const [adding, setAdding] = useState(false);
  const [confirm, setConfirm] = useState(null);
  const other = otherOf(chat);
  const ou = user(other);
  const isSelf = !chat.isGroup && other === me;
  const isAdmin = chat.admins.includes(me);
  const iBlocked = (meUser?.blocked || []).includes(other);

  if (adding) {
    return (
      <aside className="drawer">
        <MemberPicker title="Add members" exclude={chat.members} nextLabel="Add" onBack={() => setAdding(false)} onNext={(ids) => {
          Repo.addMembers(chat, ids, ids.map((x) => nameOf(x)).join(", "));
          setAdding(false);
        }} />
      </aside>
    );
  }

  const memberMenu = (e, m) => {
    if (m === me) return;
    const admin = chat.admins.includes(m);
    openMenu(e, [
      { label: `Message ${nameOf(m)}`, icon: "chat", onClick: async () => onOpen(await Repo.openDirectChat(m)) },
      isAdmin && { label: admin ? "Dismiss as admin" : "Make group admin", icon: "person", onClick: () => Repo.setAdmin(chat, m, !admin) },
      isAdmin && { label: `Remove ${nameOf(m)}`, icon: "delete", danger: true, onClick: () => setConfirm({ title: `Remove ${nameOf(m)} from "${chat.name}"?`, ok: "Remove", run: () => Repo.removeMember(chat, m, nameOf(m)) }) },
    ]);
  };

  const common = chat.isGroup || isSelf ? [] : chats.filter((c) => c.isGroup && c.members.includes(other));
  const members = [...chat.members].sort((a, b) => (a === me) - (b === me) || chat.admins.includes(b) - chat.admins.includes(a) || nameOf(a).localeCompare(nameOf(b)));

  return (
    <aside className="drawer">
      <div className="drawer-head"><IconButton icon="close" title="Close" onClick={onClose} />{chat.isGroup ? "Group info" : "Contact info"}</div>
      <div className="drawer-body">
        <div className="profile-top">
          <div style={{ position: "relative", cursor: chat.isGroup && isAdmin ? "pointer" : "default" }} title={chat.isGroup && isAdmin ? "Change group photo" : undefined}
            onClick={async () => {
              if (!chat.isGroup || !isAdmin) return;
              const [f] = await pickFiles({ accept: "image/*" });
              if (f) Repo.setGroupPhoto(chat.id, f).catch(() => toast("Couldn't change the photo"));
            }}>
            <Avatar name={chatTitle(chat)} photo={chatPhoto(chat)} seed={chat.isGroup ? chat.id : other} group={chat.isGroup} size={120} />
            {chat.isGroup && isAdmin && <span className="cam" style={{ position: "absolute", right: 4, bottom: 4, width: 32, height: 32, borderRadius: "50%", background: "var(--accent)", color: "#fff", display: "grid", placeItems: "center" }}><Icon name="camera" size={17} /></span>}
          </div>
          <div className="big">{chatTitle(chat)}</div>
          <div className="small">
            {chat.isGroup ? `Group · ${chat.members.length} members` : isSelf ? meUser?.phone : ou?.phone}
          </div>
          {!chat.isGroup && !isSelf && <div className="small">{isOnlineNow(ou) ? "online" : lastSeenText(ou)}</div>}
          {chat.isGroup && isAdmin && <button className="btn ghost" onClick={() => setEdit(true)}><Icon name="edit" size={16} /> Edit group</button>}
        </div>
        {chat.isGroup ? (
          <div className="block">
            <div className="lbl">Description</div>
            <div style={{ whiteSpace: "pre-wrap" }}>{chat.description || <span style={{ color: "var(--muted)" }}>{isAdmin ? "Add a group description" : "No description"}</span>}</div>
            {chat.createdBy && <div className="lbl" style={{ marginTop: 10 }}>Created by {nameOf(chat.createdBy)}</div>}
          </div>
        ) : (
          (isSelf ? meUser?.about : ou?.about) && <div className="block"><div className="lbl">About</div><div>{isSelf ? meUser?.about : ou?.about}</div></div>
        )}
        <div style={{ borderBottom: "8px solid var(--panel2)" }}>
          <div className="action" onClick={onStarred}><Icon name="star" /><div style={{ flex: 1 }}>Starred messages</div></div>
          {!isSelf && <div className="action" onClick={onMute}><Icon name="mute" /><div style={{ flex: 1 }}>Mute notifications</div><Switch on={muted} onChange={onMute} /></div>}
          <div className="action" onClick={onDisappear}><Icon name="timer" /><div style={{ flex: 1 }}>Disappearing messages<div className="sub">{disappearLabel(chat.disappearAfter)}</div></div></div>
        </div>
        {chat.isGroup && (
          <div style={{ borderBottom: "8px solid var(--panel2)" }}>
            <div className="set-head">{chat.members.length} members</div>
            {isAdmin && <div className="action" onClick={() => setAdding(true)}><div className="avatar" style={{ width: 40, height: 40, background: "var(--accent)" }}><Icon name="plus" /></div>Add members</div>}
            {members.map((m) => {
              const u = user(m);
              return (
                <div key={m} className="row" onClick={(e) => memberMenu(e, m)} onContextMenu={(e) => memberMenu(e, m)}>
                  <Avatar name={displayName(u, "Member")} photo={u?.photoUrl} seed={m} size={40} />
                  <div className="body"><div className="name" style={{ fontWeight: 500 }}>{m === me ? "You" : displayName(u, "Member")}</div><div className="preview">{u?.about || u?.phone}</div></div>
                  {chat.admins.includes(m) && <span style={{ fontSize: 11.5, color: "var(--accent)", border: "1px solid var(--accent)", borderRadius: 8, padding: "1px 6px" }}>Admin</span>}
                </div>
              );
            })}
          </div>
        )}
        {common.length > 0 && (
          <div style={{ borderBottom: "8px solid var(--panel2)" }}>
            <div className="set-head">{common.length} groups in common</div>
            {common.map((c) => (
              <div key={c.id} className="row" onClick={() => onOpen(c.id)}>
                <Avatar name={c.name} photo={c.photoUrl} seed={c.id} group size={40} />
                <div className="body"><div className="name" style={{ fontWeight: 500 }}>{c.name}</div><div className="preview">{c.members.map((x) => nameOf(x, "")).filter(Boolean).join(", ")}</div></div>
              </div>
            ))}
          </div>
        )}
        {chat.isGroup ? (
          <div className="action danger" onClick={() => setConfirm({ title: `Exit "${chat.name}"?`, ok: "Exit group", run: () => Repo.leaveGroup(chat) })}><Icon name="logout" />Exit group</div>
        ) : !isSelf && (
          <div className="action danger" onClick={() => (iBlocked ? Repo.setBlocked(other, false) : setConfirm({ title: `Block ${nameOf(other)}?`, ok: "Block", run: () => Repo.setBlocked(other, true) }))}>
            <Icon name="block" />{iBlocked ? `Unblock ${nameOf(other)}` : `Block ${nameOf(other)}`}
          </div>
        )}
      </div>
      {menu}
      {edit && <EditGroup chat={chat} onClose={() => setEdit(false)} />}
      {confirm && <Confirm title={confirm.title} ok={confirm.ok} danger onOk={confirm.run} onClose={() => setConfirm(null)} />}
    </aside>
  );
}

function EditGroup({ chat, onClose }) {
  const [name, setName] = useState(chat.name);
  const [desc, setDesc] = useState(chat.description);
  return (
    <Dialog title="Edit group" onClose={onClose} buttons={<>
      <button className="btn ghost" onClick={onClose}>Cancel</button>
      <button className="btn" disabled={!name.trim()} onClick={() => {
        Repo.updateGroup(chat.id, { name: name.trim(), description: desc.trim() });
        if (name.trim() !== chat.name) Repo.sendSystem(chat.id, `changed the group name to "${name.trim()}"`);
        onClose();
      }}>Save</button>
    </>}>
      <label className="field-label">Group name</label>
      <input className="input" value={name} maxLength={60} onChange={(e) => setName(e.target.value)} autoFocus />
      <label className="field-label">Description</label>
      <textarea className="input" rows={4} value={desc} maxLength={500} onChange={(e) => setDesc(e.target.value)} style={{ resize: "vertical" }} />
    </Dialog>
  );
}

export function StarredList({ chat, onClose, onJump }) {
  const me = uid();
  const [list, setList] = useState(null);
  useEffect(() => Repo.listenStarred(chat.id, setList), [chat.id]);
  return (
    <aside className="drawer">
      <div className="drawer-head"><IconButton icon="close" title="Close" onClick={onClose} />Starred messages</div>
      <div className="drawer-body">
        {list === null && <div className="empty"><span className="spinner" /></div>}
        {list && !list.length && <div className="empty">Right-click a message and pick Star to find it here later.</div>}
        {list?.map((m) => (
          <div key={m.id} className="row" style={{ alignItems: "flex-start" }} onClick={() => onJump(m.id)}>
            <Avatar name={nameOf(m.senderId)} photo={user(m.senderId)?.photoUrl} seed={m.senderId} size={34} />
            <div className="body">
              <div className="top"><span className="name" style={{ fontSize: 13.5 }}>{m.senderId === me ? "You" : nameOf(m.senderId)}</span><span className="time">{dayLabel(m.createdAt)} {timeOf(m.createdAt)}</span></div>
              <div style={{ color: "var(--text)", fontSize: 13.5, marginTop: 3, whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}>{m.text && m.type === "text" ? m.text : previewOf(m.type, m.text)}</div>
              <IconButton icon="starOutline" title="Unstar" size={16} onClick={(e) => { e.stopPropagation(); Repo.setStarred(chat.id, m, false); }} style={{ width: 26, height: 26, marginTop: 2 }} />
            </div>
          </div>
        ))}
      </div>
    </aside>
  );
}
