import { useEffect, useState } from "react";
import { signOut } from "firebase/auth";
import { auth, uid } from "../lib/firebase.js";
import * as Repo from "../lib/repo.js";
import * as Blobs from "../lib/blobs.js";
import { session, nameOf, user, stop as stopSession } from "../lib/session.js";
import { prefs, setPref, clearLocalData } from "../lib/prefs.js";
import { useStore } from "../lib/store.js";
import { ACCENTS, argbToCss, randomId } from "../lib/util.js";
import { compressImage, readAsDataUrl } from "../lib/media.js";
import { Avatar, Icon, IconButton, Dialog, Confirm, Switch, useToast, pickFiles } from "./common.jsx";
import * as Web from "../lib/web.js";

export const WALLPAPERS = [0, 0xFFD7E3D4, 0xFFF2E7D5, 0xFFCFE0F0, 0xFFF4D9DF, 0xFF2A3942, 0xFF102A24];
const FONT_SIZES = [[0.9, "Small"], [1, "Medium"], [1.15, "Large"], [1.3, "Extra large"]];

async function hashPin(salt, pin) {
  const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(`${salt}:${pin}`));
  return [...new Uint8Array(d)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export async function logOut() {
  try { await Repo.setOnline(false); } catch { /* offline */ }
  await Web.disablePush();
  stopSession();
  clearLocalData();
  await Blobs.clearCache().catch(() => {});
  await signOut(auth);
}

/** Web only: whether this phone or browser gets notifications when Chat App is closed. */
function WebPushRow() {
  const toast = useToast();
  const [perm, setPerm] = useState(() => (typeof Notification !== "undefined" ? Notification.permission : "unsupported"));
  const [busy, setBusy] = useState(false);
  let text = "Tap to turn on";
  if (Web.needsHomeScreen) text = "On iPhone, add Chat App to your Home Screen first (Share > Add to Home Screen)";
  else if (!Web.notificationsSupported) text = "This browser can't show notifications";
  else if (perm === "denied") text = "Blocked. Allow notifications for this site in your browser settings";
  else if (perm === "granted") text = Web.pushOn() ? "On, also when Chat App is closed" : "On while Chat App is open";
  const canTap = !Web.needsHomeScreen && Web.notificationsSupported && perm !== "denied" && !busy;
  async function tap() {
    if (!canTap) return;
    setBusy(true);
    const r = await Web.enablePush();
    setBusy(false);
    setPerm(Notification.permission);
    if (r === "error") toast("Couldn't turn on notifications. Please try again.");
  }
  return <Row icon="bell" title="Notifications on this device" sub={busy ? "Turning on…" : text} onClick={tap} />;
}

export function LockScreen({ onUnlock }) {
  const [pin, setPin] = useState("");
  const [err, setErr] = useState("");
  const [forgot, setForgot] = useState(false);
  const me = useStore(session, (s) => s.me);
  const check = async (v) => {
    const p = prefs.get();
    if ((await hashPin(p.appLockSalt, v)) === p.appLockHash) onUnlock();
    else { setErr("Wrong PIN"); setPin(""); }
  };
  return (
    <div className="lock">
      <div className="login"><div className="card">
        <img className="logo" src="/icon.png" alt="" />
        <h1>Chat App is locked</h1>
        <p>Enter your PIN to open your chats{me?.name ? `, ${me.name}` : ""}.</p>
        <input className="input" type="password" inputMode="numeric" autoFocus value={pin} maxLength={8} placeholder="PIN"
          style={{ textAlign: "center", fontSize: 22, letterSpacing: 8 }}
          onChange={(e) => { setErr(""); setPin(e.target.value.replace(/\D/g, "")); }}
          onKeyDown={(e) => { if (e.key === "Enter" && pin.length >= 4) check(pin); }} />
        <button className="btn big" style={{ width: "100%", marginTop: 14 }} disabled={pin.length < 4} onClick={() => check(pin)}>Unlock</button>
        {err && <div className="err">{err}</div>}
        <button className="btn ghost" style={{ marginTop: 14 }} onClick={() => setForgot(true)}>Forgot PIN?</button>
        {forgot && <Confirm title="Log out to reset the PIN?" text="You'll sign in again with Google. Your chats are kept online, so nothing is lost." ok="Log out" danger onOk={logOut} onClose={() => setForgot(false)} />}
      </div></div>
    </div>
  );
}

function Row({ icon, title, sub, onClick, right, danger }) {
  return (
    <div className="set-row" onClick={onClick} style={danger ? { color: "var(--danger)" } : undefined}>
      {icon && <Icon name={icon} style={{ color: danger ? "var(--danger)" : "var(--muted)" }} />}
      <div className="t"><div>{title}</div>{sub && <div>{sub}</div>}</div>
      {right}
    </div>
  );
}

export function SettingsPanel() {
  const toast = useToast();
  const me = useStore(session, (s) => s.me);
  const p = useStore(prefs, (s) => s);
  const [page, setPage] = useState(null);
  const [info, setInfo] = useState(null);
  const [dialog, setDialog] = useState(null);
  useEffect(() => { window.desktop?.appInfo().then(setInfo).catch(() => {}); }, []);


  if (page === "profile") return <ProfilePage onBack={() => setPage(null)} />;
  if (page === "blocked") return <BlockedPage onBack={() => setPage(null)} />;

  const sub = (title) => <div className="set-head">{title}</div>;
  return (
    <>
      <div className="side-head"><h1>Settings</h1></div>
      <div className="settings">
        <div className="set-row" onClick={() => setPage("profile")} style={{ padding: "16px 18px" }}>
          <Avatar name={me?.name} photo={me?.photoUrl} seed={uid()} size={60} />
          <div className="t"><div style={{ fontSize: 17, fontWeight: 600 }}>{me?.name}</div><div>{me?.about}</div></div>
          <Icon name="edit" style={{ color: "var(--muted)" }} />
        </div>

        {sub("Privacy")}
        <Row icon="eye" title="Last seen and online" sub={me?.showLastSeen !== false ? "Everyone can see it" : "Nobody can see it. You also can't see others'."}
          right={<Switch on={me?.showLastSeen !== false} onChange={(v) => Repo.updateMe({ showLastSeen: v })} />} onClick={() => Repo.updateMe({ showLastSeen: !(me?.showLastSeen !== false) })} />
        <Row icon="checks" title="Read receipts" sub="If turned off, you won't send or receive read receipts. Groups always send them."
          right={<Switch on={me?.readReceipts !== false} onChange={(v) => Repo.updateMe({ readReceipts: v })} />} onClick={() => Repo.updateMe({ readReceipts: !(me?.readReceipts !== false) })} />
        <Row icon="block" title="Blocked contacts" sub={`${me?.blocked?.length || 0}`} onClick={() => setPage("blocked")} />
        <Row icon="lock" title="App lock" sub={p.appLockHash ? "On. A PIN is needed when Chat App opens." : "Off"} onClick={() => setDialog(p.appLockHash ? "unlock" : "pin")} right={<Switch on={!!p.appLockHash} onChange={() => setDialog(p.appLockHash ? "unlock" : "pin")} />} />

        {sub("Chats")}
        <div style={{ padding: "6px 18px" }}>
          <div className="field-label" style={{ marginTop: 4 }}>Theme</div>
          <div className="chips" style={{ padding: 0 }}>
            {[["system", "System default"], ["light", "Light"], ["dark", "Dark"]].map(([k, l]) => <button key={k} className={`chip ${p.theme === k ? "on" : ""}`} onClick={() => setPref("theme", k)}>{l}</button>)}
          </div>
          <div className="field-label">Colour</div>
          <div className="swatches">
            {ACCENTS.map((a) => <button key={a.key} className={`swatch ${p.accent === a.key ? "on" : ""}`} title={a.label} style={{ background: `linear-gradient(135deg, ${a.light}, ${a.second})` }} onClick={() => setPref("accent", a.key)} />)}
          </div>
          <div className="field-label">Chat wallpaper</div>
          <div className="swatches">
            {WALLPAPERS.map((w) => (
              <button key={w} className={`swatch ${!p.wallpaperImage && p.wallpaper === w ? "on" : ""}`} title={w ? "Colour" : "Default"}
                style={{ background: w ? argbToCss(w) : "var(--chat-bg)" }} onClick={() => { setPref("wallpaperImage", ""); setPref("wallpaper", w); }}>
                {!w && <Icon name="close" size={16} style={{ color: "var(--muted)" }} />}
              </button>
            ))}
            <button className={`swatch ${p.wallpaperImage ? "on" : ""}`} title="Pick a picture" style={p.wallpaperImage ? { backgroundImage: `url(${p.wallpaperImage})`, backgroundSize: "cover" } : undefined}
              onClick={async () => {
                const [f] = await pickFiles({ accept: "image/*" });
                if (!f) return;
                try {
                  const bytes = await compressImage(f, 1600);
                  setPref("wallpaperImage", await readAsDataUrl(new Blob([bytes], { type: "image/jpeg" })));
                } catch { toast("Couldn't use that picture"); }
              }}>{!p.wallpaperImage && <Icon name="image" size={18} style={{ color: "var(--muted)" }} />}</button>
          </div>
          <div className="field-label">Message text size</div>
          <div className="chips" style={{ padding: 0 }}>
            {FONT_SIZES.map(([v, l]) => <button key={v} className={`chip ${p.fontScale === v ? "on" : ""}`} onClick={() => setPref("fontScale", v)}>{l}</button>)}
          </div>
        </div>
        <Row icon="send" title="Enter key sends" sub={p.enterToSend ? "Shift+Enter adds a new line" : "Ctrl+Enter sends, Enter adds a new line"} right={<Switch on={p.enterToSend} onChange={(v) => setPref("enterToSend", v)} />} onClick={() => setPref("enterToSend", !p.enterToSend)} />

        {sub("Notifications")}
        <Row icon="bell" title="Message notifications" sub={window.desktop ? "Shown by Windows while Chat App is running" : "Shown on this device"} right={<Switch on={p.notifications} onChange={(v) => setPref("notifications", v)} />} onClick={() => setPref("notifications", !p.notifications)} />
        <Row icon="group" title="Group notifications" right={<Switch on={p.groupNotifications} onChange={(v) => setPref("groupNotifications", v)} />} onClick={() => setPref("groupNotifications", !p.groupNotifications)} />
        <Row icon="chat" title="Show message preview" right={<Switch on={p.notifyPreview} onChange={(v) => setPref("notifyPreview", v)} />} onClick={() => setPref("notifyPreview", !p.notifyPreview)} />
        <Row icon="mic" title="Sounds" sub="A short tone for new messages" right={<Switch on={p.notifySound} onChange={(v) => setPref("notifySound", v)} />} onClick={() => setPref("notifySound", !p.notifySound)} />

        {Web.isWeb && <WebPushRow />}

        {window.desktop && <>
          {sub("Windows")}
          <Row icon="archive" title="Keep running when closed" sub="Closing the window keeps Chat App in the system tray so messages and calls still come in"
            right={<Switch on={p.keepRunning} onChange={(v) => { setPref("keepRunning", v); window.desktop.setKeepRunning(v); }} />}
            onClick={() => { const v = !p.keepRunning; setPref("keepRunning", v); window.desktop.setKeepRunning(v); }} />
          <Row icon="update" title="Start Chat App when I sign in to Windows" right={<OpenAtLogin />} />
          <Row icon="update" title="Check for updates" sub={`Version ${info?.version || ""}`} onClick={async () => {
            const r = await window.desktop.checkUpdates();
            toast({ dev: "Updates work in the installed app", latest: "You're on the latest version", downloading: `Downloading version ${r?.version}. You'll be asked to restart.`, error: "Couldn't check for updates" }[r?.state] || "Checked for updates");
          }} />
        </>}

        {sub("Account")}
        <Row icon="logout" title="Log out" danger onClick={() => setDialog("logout")} />
        <div style={{ padding: "18px", color: "var(--muted)", fontSize: 12.5, lineHeight: 1.5 }}>
          {window.desktop ? `Chat App for Windows${info?.version ? ` ${info.version}` : ""}` : "Chat App on the web"}. Same account and chats as the phone app.
        </div>
      </div>
      {dialog === "logout" && <Confirm title={window.desktop ? "Log out of Chat App on this computer?" : "Log out of Chat App on this device?"} text="Your chats stay safe online. You can sign in again with Google." ok="Log out" danger onOk={logOut} onClose={() => setDialog(null)} />}
      {dialog === "pin" && <PinDialog onClose={() => setDialog(null)} />}
      {dialog === "unlock" && <Confirm title="Turn off app lock?" text="Chat App will open without a PIN." ok="Turn off" onOk={() => { setPref("appLockHash", ""); setPref("appLockSalt", ""); }} onClose={() => setDialog(null)} />}
    </>
  );
}

function OpenAtLogin() {
  const [on, setOn] = useState(() => localStorage.getItem("chatapp.openAtLogin") === "1");
  return <Switch on={on} onChange={async (v) => {
    setOn(v);
    localStorage.setItem("chatapp.openAtLogin", v ? "1" : "0");
    await window.desktop?.openAtLogin(v);
  }} />;
}

function PinDialog({ onClose }) {
  const [a, setA] = useState("");
  const [b, setB] = useState("");
  const ok = a.length >= 4 && a === b;
  return (
    <Dialog title="Set a PIN" onClose={onClose} buttons={<>
      <button className="btn ghost" onClick={onClose}>Cancel</button>
      <button className="btn" disabled={!ok} onClick={async () => {
        const salt = randomId(16);
        setPref("appLockSalt", salt);
        setPref("appLockHash", await hashPin(salt, a));
        onClose();
      }}>Turn on</button>
    </>}>
      <p style={{ marginTop: 0, color: "var(--muted)" }}>Chat App will ask for this PIN each time it opens. Use 4 to 8 digits.</p>
      <input className="input" type="password" inputMode="numeric" autoFocus placeholder="New PIN" value={a} maxLength={8} onChange={(e) => setA(e.target.value.replace(/\D/g, ""))} />
      <input className="input" type="password" inputMode="numeric" placeholder="Type it again" value={b} maxLength={8} style={{ marginTop: 8 }} onChange={(e) => setB(e.target.value.replace(/\D/g, ""))} />
      {b && a !== b && <div style={{ color: "var(--danger)", fontSize: 13, marginTop: 6 }}>The PINs don't match</div>}
    </Dialog>
  );
}

function ProfilePage({ onBack }) {
  const toast = useToast();
  const me = useStore(session, (s) => s.me);
  const [name, setName] = useState(me?.name || "");
  const [about, setAbout] = useState(me?.about || "");
  const [busy, setBusy] = useState(false);
  const changed = name.trim() !== (me?.name || "") || about.trim() !== (me?.about || "");
  return (
    <>
      <div className="side-head"><IconButton icon="back" title="Back" onClick={onBack} /><h1 style={{ fontSize: 19 }}>Profile</h1></div>
      <div className="settings" style={{ padding: 20 }}>
        <div className="photo-pick" style={{ width: 140, height: 140 }} title="Change photo" onClick={async () => {
          const [f] = await pickFiles({ accept: "image/*" });
          if (!f) return;
          setBusy(true);
          try { await Repo.saveProfile({ name: me?.name || name, about: me?.about ?? about, photoFile: f }); toast("Photo updated"); } catch { toast("Couldn't change the photo"); } finally { setBusy(false); }
        }}>
          <Avatar name={me?.name} photo={me?.photoUrl} seed={uid()} size={140} />
          <span className="cam" style={{ width: 38, height: 38 }}>{busy ? <span className="spinner" style={{ width: 16, height: 16, borderTopColor: "#fff" }} /> : <Icon name="camera" size={18} />}</span>
        </div>
        <label className="field-label">Name</label>
        <input className="input" value={name} maxLength={40} onChange={(e) => setName(e.target.value)} />
        <label className="field-label">About</label>
        <input className="input" value={about} maxLength={140} onChange={(e) => setAbout(e.target.value)} />
        <label className="field-label">Phone</label>
        <div style={{ padding: "8px 2px" }}>{me?.phone || "Not set"}</div>
        <p style={{ color: "var(--muted)", fontSize: 12.5 }}>Friends who have this number saved will see you in their contacts. To change it, use the phone app.</p>
        <button className="btn big" style={{ width: "100%" }} disabled={!changed || !name.trim() || busy} onClick={async () => {
          setBusy(true);
          try { await Repo.saveProfile({ name: name.trim(), about: about.trim() }); toast("Profile saved"); } catch { toast("Couldn't save your profile"); } finally { setBusy(false); }
        }}>Save</button>
      </div>
    </>
  );
}

function BlockedPage({ onBack }) {
  const me = useStore(session, (s) => s.me);
  useStore(session, (s) => s.users);
  const blocked = me?.blocked || [];
  return (
    <>
      <div className="side-head"><IconButton icon="back" title="Back" onClick={onBack} /><h1 style={{ fontSize: 19 }}>Blocked contacts</h1></div>
      <div className="list">
        {!blocked.length && <div className="empty">No one is blocked. Blocked contacts can't call you or send you messages.</div>}
        {blocked.map((b) => (
          <div key={b} className="row">
            <Avatar name={nameOf(b)} photo={user(b)?.photoUrl} seed={b} />
            <div className="body"><div className="name">{nameOf(b)}</div><div className="preview">{user(b)?.phone}</div></div>
            <button className="btn ghost" onClick={() => Repo.setBlocked(b, false)}>Unblock</button>
          </div>
        ))}
      </div>
    </>
  );
}
