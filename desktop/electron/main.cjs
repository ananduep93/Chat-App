// Chat App for Windows: the Electron "main" process.
//
// The app itself is the web build in ../dist. It is served from http://localhost:47312 by a tiny
// server inside this process (a fixed address, so the sign-in and the offline cache are kept
// between launches). Google doesn't allow signing in inside an app window, so "Sign in with
// Google" opens the normal web browser on a page of this same server; that page sends the Google
// sign-in back here and the app signs in to Firebase with it.

const { app, BrowserWindow, ipcMain, shell, Tray, Menu, nativeImage, dialog, Notification, session, powerMonitor } = require("electron");
const http = require("node:http");
const fs = require("node:fs");
const path = require("node:path");
const crypto = require("node:crypto");
const os = require("node:os");

const APP_ID = "com.chatapp.desktop";
const PORTS = [47312, 47313, 47314, 47315, 47316];
const DIST = path.join(__dirname, "..", "dist");
const ICON = path.join(DIST, "icon.png");

let win = null;
let tray = null;
let port = 0;
let quitting = false;
let keepRunning = true; // the renderer updates this from Settings
let pendingSignIn = null; // { state, timer }
let unreadCount = 0;

// ---------- single instance ----------
if (!app.requestSingleInstanceLock()) {
  app.quit();
} else {
  app.on("second-instance", () => showWindow());
}
app.setAppUserModelId(APP_ID);

// ---------- local server ----------
const MIME = {
  ".html": "text/html; charset=utf-8", ".js": "text/javascript; charset=utf-8", ".css": "text/css; charset=utf-8",
  ".svg": "image/svg+xml", ".png": "image/png", ".json": "application/json", ".ico": "image/x-icon",
  ".woff2": "font/woff2", ".mp3": "audio/mpeg", ".wav": "audio/wav",
};

function readBody(req, limit = 64 * 1024) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const parts = [];
    req.on("data", (c) => {
      size += c.length;
      if (size > limit) { reject(new Error("too large")); req.destroy(); return; }
      parts.push(c);
    });
    req.on("end", () => resolve(Buffer.concat(parts).toString("utf8")));
    req.on("error", reject);
  });
}

async function handle(req, res) {
  const url = new URL(req.url, "http://localhost");
  // Only answer requests made to this computer by its own name (blocks DNS-rebinding pages).
  const host = String(req.headers.host || "");
  if (!/^(localhost|127\.0\.0\.1|\[::1\]):\d+$/.test(host)) { res.writeHead(403); res.end(); return; }

  if (req.method === "POST" && url.pathname === "/auth/google") {
    try {
      const body = JSON.parse(await readBody(req));
      if (!pendingSignIn || typeof body.state !== "string" || body.state.length !== pendingSignIn.state.length
        || !crypto.timingSafeEqual(Buffer.from(body.state), Buffer.from(pendingSignIn.state))) {
        res.writeHead(400, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ ok: false, error: "This sign-in link has expired. Start again from Chat App." }));
        return;
      }
      clearTimeout(pendingSignIn.timer);
      pendingSignIn = null;
      const cred = { idToken: String(body.idToken || ""), accessToken: String(body.accessToken || "") };
      if (win) { win.webContents.send("google-credential", cred); showWindow(); }
      res.writeHead(200, { "Content-Type": "application/json" });
      res.end(JSON.stringify({ ok: true }));
    } catch {
      res.writeHead(400); res.end();
    }
    return;
  }

  if (req.method !== "GET" && req.method !== "HEAD") { res.writeHead(405); res.end(); return; }
  let rel = decodeURIComponent(url.pathname);
  if (rel === "/" || rel === "") rel = "/index.html";
  const file = path.normalize(path.join(DIST, rel));
  if (!file.startsWith(DIST + path.sep)) { res.writeHead(403); res.end(); return; }
  fs.readFile(file, (err, data) => {
    if (err) { res.writeHead(404); res.end("Not found"); return; }
    res.writeHead(200, {
      "Content-Type": MIME[path.extname(file).toLowerCase()] || "application/octet-stream",
      "Cache-Control": "no-cache",
      "X-Content-Type-Options": "nosniff",
    });
    res.end(req.method === "HEAD" ? undefined : data);
  });
}

function listenOn(p, hostName) {
  return new Promise((resolve, reject) => {
    const srv = http.createServer((req, res) => { handle(req, res).catch(() => { try { res.writeHead(500); res.end(); } catch {} }); });
    srv.once("error", reject);
    srv.listen(p, hostName, () => resolve(srv));
  });
}

async function startServer() {
  for (const p of PORTS) {
    try {
      await listenOn(p, "127.0.0.1");
      // Browsers may try ::1 for "localhost" first; answer there too when IPv6 is available.
      listenOn(p, "::1").catch(() => {});
      return p;
    } catch { /* port in use, try the next one */ }
  }
  throw new Error("No free local port for Chat App");
}

// ---------- window ----------
function showWindow() {
  if (!win) return;
  if (win.isMinimized()) win.restore();
  win.show();
  win.focus();
}

function createWindow() {
  win = new BrowserWindow({
    width: 1180, height: 780, minWidth: 760, minHeight: 520,
    title: "Chat App",
    icon: ICON,
    backgroundColor: "#f4f5f9",
    autoHideMenuBar: true,
    show: false,
    webPreferences: {
      preload: path.join(__dirname, "preload.cjs"),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      spellcheck: true,
      backgroundThrottling: false,
    },
  });
  win.removeMenu();
  win.loadURL(`http://localhost:${port}/index.html`);
  win.once("ready-to-show", () => {
    if (!process.argv.includes("--hidden")) win.show();
  });

  // Links open in the normal browser; the app never opens other sites in its own window.
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https?:\/\//i.test(url)) shell.openExternal(url);
    return { action: "deny" };
  });
  win.webContents.on("will-navigate", (e, url) => {
    if (!url.startsWith(`http://localhost:${port}/`)) { e.preventDefault(); if (/^https?:\/\//i.test(url)) shell.openExternal(url); }
  });

  win.on("close", (e) => {
    if (!quitting && keepRunning) {
      e.preventDefault();
      win.hide();
    }
  });
  win.on("closed", () => { win = null; });
  win.on("focus", () => win && win.webContents.send("window-focus", true));
  win.on("blur", () => win && win.webContents.send("window-focus", false));
}

function createTray() {
  const img = nativeImage.createFromPath(ICON).resize({ width: 16, height: 16 });
  tray = new Tray(img);
  tray.setToolTip("Chat App");
  tray.setContextMenu(Menu.buildFromTemplate([
    { label: "Open Chat App", click: () => showWindow() },
    { type: "separator" },
    { label: "Quit", click: () => { quitting = true; app.quit(); } },
  ]));
  tray.on("click", () => showWindow());
}

// ---------- permissions ----------
function setupPermissions() {
  const ours = (url) => typeof url === "string" && url.startsWith(`http://localhost:${port}/`);
  const allowed = new Set(["media", "notifications", "clipboard-sanitized-write", "fullscreen", "speaker-selection"]);
  session.defaultSession.setPermissionRequestHandler((wc, permission, cb, details) => {
    cb(allowed.has(permission) && ours(details.requestingUrl || wc.getURL()));
  });
  session.defaultSession.setPermissionCheckHandler((wc, permission, origin) => {
    return allowed.has(permission) && typeof origin === "string" && origin.startsWith(`http://localhost:${port}`);
  });
}

// ---------- updates ----------
let updater = null;
function getUpdater() {
  if (updater) return updater;
  try {
    updater = require("electron-updater").autoUpdater;
    updater.autoDownload = true;
    updater.autoInstallOnAppQuit = true;
    updater.on("update-downloaded", (info) => {
      if (win) win.webContents.send("update-status", { state: "downloaded", version: info.version });
    });
    updater.on("error", () => {});
  } catch { updater = null; }
  return updater;
}

// ---------- IPC ----------
function setupIpc() {
  ipcMain.handle("app-info", () => ({ version: app.getVersion(), platform: process.platform, packaged: app.isPackaged }));

  ipcMain.handle("google-sign-in", async () => {
    const state = crypto.randomBytes(24).toString("hex");
    if (pendingSignIn) clearTimeout(pendingSignIn.timer);
    pendingSignIn = { state, timer: setTimeout(() => { pendingSignIn = null; }, 10 * 60 * 1000) };
    await shell.openExternal(`http://localhost:${port}/signin.html#state=${state}`);
    return true;
  });

  // Calls to the push server go from here, not from the page, so the server needs no CORS setup.
  ipcMain.handle("push", async (_e, { url, token, body }) => {
    if (typeof url !== "string" || !/^https:\/\//.test(url)) return { ok: false };
    try {
      const r = await fetch(url, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
        body: JSON.stringify(body),
        signal: AbortSignal.timeout(15000),
      });
      return { ok: r.ok, status: r.status };
    } catch {
      return { ok: false };
    }
  });

  ipcMain.handle("save-file", async (_e, { name, data }) => {
    const safe = String(name || "file").replace(/[\\/:*?"<>|]/g, "_").slice(0, 150);
    const r = await dialog.showSaveDialog(win, { defaultPath: path.join(app.getPath("downloads"), safe) });
    if (r.canceled || !r.filePath) return false;
    await fs.promises.writeFile(r.filePath, Buffer.from(data));
    return true;
  });

  ipcMain.handle("open-file", async (_e, { name, data }) => {
    const dir = path.join(app.getPath("temp"), "ChatApp");
    await fs.promises.mkdir(dir, { recursive: true });
    const safe = String(name || "file").replace(/[\\/:*?"<>|]/g, "_").slice(0, 150);
    // Never run programs that someone sent: those are saved, not opened.
    if (/\.(exe|msi|bat|cmd|com|scr|ps1|vbs|js|jse|wsf|hta|lnk|reg|cpl|jar|appx|msix)$/i.test(safe)) return "blocked";
    const file = path.join(dir, `${crypto.randomBytes(4).toString("hex")}-${safe}`);
    await fs.promises.writeFile(file, Buffer.from(data));
    const err = await shell.openPath(file);
    return err ? "failed" : "ok";
  });

  ipcMain.on("content-protection", (_e, on) => { if (win) win.setContentProtection(!!on); });
  ipcMain.on("keep-running", (_e, on) => { keepRunning = !!on; });
  ipcMain.on("focus-window", () => showWindow());
  ipcMain.on("flash", (_e, on) => { if (win) win.flashFrame(!!on && !win.isFocused()); });
  ipcMain.on("unread", (_e, n) => {
    unreadCount = Math.max(0, Number(n) || 0);
    if (tray) tray.setToolTip(unreadCount ? `Chat App (${unreadCount} unread)` : "Chat App");
    if (win) win.setTitle(unreadCount ? `(${unreadCount}) Chat App` : "Chat App");
  });
  ipcMain.handle("open-at-login", (_e, on) => {
    if (typeof on === "boolean") app.setLoginItemSettings({ openAtLogin: on, args: ["--hidden"] });
    return app.getLoginItemSettings().openAtLogin;
  });
  ipcMain.handle("check-updates", async () => {
    if (!app.isPackaged) return { state: "dev" };
    const u = getUpdater();
    if (!u) return { state: "error" };
    try {
      const r = await u.checkForUpdates();
      const latest = r && r.updateInfo && r.updateInfo.version;
      if (latest && latest !== app.getVersion()) return { state: "downloading", version: latest };
      return { state: "latest" };
    } catch {
      return { state: "error" };
    }
  });
  ipcMain.on("install-update", () => { const u = getUpdater(); if (u) { quitting = true; u.quitAndInstall(); } });
}

app.whenReady().then(async () => {
  port = await startServer();
  setupPermissions();
  setupIpc();
  createWindow();
  createTray();
  powerMonitor.on("resume", () => win && win.webContents.send("resumed"));
  if (app.isPackaged) setTimeout(() => { const u = getUpdater(); if (u) u.checkForUpdates().catch(() => {}); }, 15000);
});

app.on("before-quit", () => { quitting = true; });
app.on("window-all-closed", () => { if (!keepRunning) app.quit(); });
app.on("activate", () => showWindow());
