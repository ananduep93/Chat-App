// Gives the page a small, fixed set of desktop functions. Nothing else from Node is exposed.
const { contextBridge, ipcRenderer } = require("electron");

function on(channel, fn) {
  const h = (_e, v) => fn(v);
  ipcRenderer.on(channel, h);
  return () => ipcRenderer.removeListener(channel, h);
}

contextBridge.exposeInMainWorld("desktop", {
  isDesktop: true,
  appInfo: () => ipcRenderer.invoke("app-info"),
  googleSignIn: () => ipcRenderer.invoke("google-sign-in"),
  onGoogleCredential: (fn) => on("google-credential", fn),
  push: (url, token, body) => ipcRenderer.invoke("push", { url, token, body }),
  saveFile: (name, data) => ipcRenderer.invoke("save-file", { name, data }),
  openFile: (name, data) => ipcRenderer.invoke("open-file", { name, data }),
  setContentProtection: (on) => ipcRenderer.send("content-protection", !!on),
  setKeepRunning: (on) => ipcRenderer.send("keep-running", !!on),
  focusWindow: () => ipcRenderer.send("focus-window"),
  flash: (on = true) => ipcRenderer.send("flash", !!on),
  setUnread: (n) => ipcRenderer.send("unread", n),
  openAtLogin: (on) => ipcRenderer.invoke("open-at-login", on),
  checkUpdates: () => ipcRenderer.invoke("check-updates"),
  installUpdate: () => ipcRenderer.send("install-update"),
  onUpdateStatus: (fn) => on("update-status", fn),
  onWindowFocus: (fn) => on("window-focus", fn),
  onResumed: (fn) => on("resumed", fn),
});
