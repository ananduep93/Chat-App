// Asks the push server (see /push-server) to notify the other people in a chat or call, so their
// phones ring or show a notification even when the app is closed. Same requests as the phone app.
import { auth } from "./firebase.js";
import { PUSH_URL } from "../config.js";

export const pushEnabled = !!PUSH_URL;

async function post(body) {
  if (!PUSH_URL || !auth?.currentUser) return false;
  try {
    const token = await auth.currentUser.getIdToken(false);
    if (window.desktop) {
      const r = await window.desktop.push(PUSH_URL, token, body);
      return !!r?.ok;
    }
    const r = await fetch(PUSH_URL, { method: "POST", headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` }, body: JSON.stringify(body) });
    return r.ok;
  } catch {
    return false;
  }
}

export const push = {
  message: (chatId, messageId) => post({ type: "message", chatId, messageId }),
  call: (callId) => post({ type: "call", callId }),
  callEnded: (callId) => post({ type: "call_end", callId }),
  opened: (chatId, messageId) => post({ type: "opened", chatId, messageId }),
  vote: (chatId, messageId, option) => post({ type: "vote", chatId, messageId, option }),
};
