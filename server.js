// Real-time chat server: Express serves the client, Socket.IO carries chat events.
// Data is kept in memory and saved to data/db.json; images go to data/uploads.

const path = require('path');
const fs = require('fs');
const crypto = require('crypto');
const http = require('http');
const express = require('express');
const { Server } = require('socket.io');

const PORT = process.env.PORT || 3000;
const DATA_DIR = path.join(__dirname, 'data');
const UPLOAD_DIR = path.join(DATA_DIR, 'uploads');
const DB_FILE = path.join(DATA_DIR, 'db.json');
const GENERAL_ID = 'general';
const MAX_TEXT = 4000;
const MAX_IMAGE_BYTES = 4 * 1024 * 1024;
const HISTORY_PER_CHAT = 300;
const AVATAR_COLORS = ['#00a884', '#53bdeb', '#ff7eb3', '#ffb74d', '#9575cd', '#4db6ac', '#e57373', '#7986cb', '#a1887f', '#f06292'];

fs.mkdirSync(UPLOAD_DIR, { recursive: true });

// ---------- storage ----------
let db = { users: {}, chats: {}, messages: [] };
if (fs.existsSync(DB_FILE)) {
  try { db = JSON.parse(fs.readFileSync(DB_FILE, 'utf8')); } catch (e) { console.error('Could not read db.json, starting fresh:', e.message); }
}
if (!db.chats[GENERAL_ID]) {
  db.chats[GENERAL_ID] = { id: GENERAL_ID, type: 'group', name: 'Everyone', members: Object.keys(db.users), createdBy: 'system', createdAt: Date.now() };
}
for (const u of Object.values(db.users)) u.online = false;

let saveTimer = null;
function save() {
  clearTimeout(saveTimer);
  saveTimer = setTimeout(() => {
    fs.writeFile(DB_FILE + '.tmp', JSON.stringify(db), (err) => {
      if (err) return console.error('Save failed:', err.message);
      fs.rename(DB_FILE + '.tmp', DB_FILE, () => {});
    });
  }, 300);
}

const id = () => crypto.randomBytes(8).toString('hex');
const clean = (s, max) => String(s ?? '').trim().slice(0, max);
const publicUser = (u) => ({ username: u.username, displayName: u.displayName, about: u.about, color: u.color, online: u.online, lastSeen: u.lastSeen });
const chatsFor = (username) => Object.values(db.chats).filter((c) => c.members.includes(username));
const directId = (a, b) => 'dm:' + [a, b].sort().join('|');

// ---------- http ----------
const app = express();
app.use(express.static(path.join(__dirname, 'public')));
app.use('/uploads', express.static(UPLOAD_DIR, { maxAge: '7d' }));
const server = http.createServer(app);
const io = new Server(server, { maxHttpBufferSize: MAX_IMAGE_BYTES * 1.4 });

const toUser = (username) => io.to('user:' + username);
const toChat = (chat, event, payload) => chat.members.forEach((m) => toUser(m).emit(event, payload));
const broadcastUser = (u) => io.emit('user:update', publicUser(u));

function saveImage(dataUrl) {
  const m = /^data:image\/(png|jpe?g|gif|webp);base64,([A-Za-z0-9+/=]+)$/.exec(dataUrl || '');
  if (!m) return null;
  const buf = Buffer.from(m[2], 'base64');
  if (buf.length > MAX_IMAGE_BYTES) return null;
  const name = id() + '.' + (m[1] === 'jpeg' ? 'jpg' : m[1]);
  fs.writeFileSync(path.join(UPLOAD_DIR, name), buf);
  return '/uploads/' + name;
}

// Mark every message in the user's chats as delivered to them; tell the senders.
function markDelivered(username) {
  const myChats = new Set(chatsFor(username).map((c) => c.id));
  for (const msg of db.messages) {
    if (myChats.has(msg.chatId) && msg.from !== username && !msg.deliveredTo.includes(username)) {
      msg.deliveredTo.push(username);
      toUser(msg.from).emit('message:update', msg);
    }
  }
  save();
}

io.on('connection', (socket) => {
  let me = null; // username once logged in

  const ack = (cb, payload) => typeof cb === 'function' && cb(payload);
  const requireLogin = (cb) => { if (!me) { ack(cb, { error: 'Not logged in' }); return false; } return true; };

  socket.on('login', ({ username, displayName } = {}, cb) => {
    username = clean(username, 24).toLowerCase();
    if (!/^[a-z0-9_.]{3,24}$/.test(username)) return ack(cb, { error: 'Username must be 3-24 letters, numbers, _ or .' });
    let user = db.users[username];
    if (!user) {
      user = db.users[username] = {
        username,
        displayName: clean(displayName, 40) || username,
        about: 'Hey there! I am using Chat App.',
        color: AVATAR_COLORS[Object.keys(db.users).length % AVATAR_COLORS.length],
        createdAt: Date.now(),
      };
      db.chats[GENERAL_ID].members.push(username);
      toChat(db.chats[GENERAL_ID], 'chat:update', db.chats[GENERAL_ID]);
    }
    me = username;
    socket.join('user:' + me);
    user.online = true;
    broadcastUser(user);
    markDelivered(me);

    const myChats = chatsFor(me);
    const ids = new Set(myChats.map((c) => c.id));
    const perChat = {};
    const messages = [];
    for (let i = db.messages.length - 1; i >= 0; i--) {
      const m = db.messages[i];
      if (!ids.has(m.chatId)) continue;
      perChat[m.chatId] = (perChat[m.chatId] || 0) + 1;
      if (perChat[m.chatId] <= HISTORY_PER_CHAT) messages.push(m);
    }
    ack(cb, { user: publicUser(user), users: Object.values(db.users).map(publicUser), chats: myChats, messages: messages.reverse() });
  });

  socket.on('chat:direct', ({ username } = {}, cb) => {
    if (!requireLogin(cb)) return;
    if (!db.users[username] || username === me) return ack(cb, { error: 'Unknown user' });
    const cid = directId(me, username);
    let chat = db.chats[cid];
    if (!chat) {
      chat = db.chats[cid] = { id: cid, type: 'direct', members: [me, username], createdBy: me, createdAt: Date.now() };
      save();
      toChat(chat, 'chat:update', chat);
    }
    ack(cb, { chat });
  });

  socket.on('group:create', ({ name, members } = {}, cb) => {
    if (!requireLogin(cb)) return;
    name = clean(name, 40);
    if (!name) return ack(cb, { error: 'Group name required' });
    const list = [...new Set([me, ...(Array.isArray(members) ? members : [])])].filter((u) => db.users[u]);
    if (list.length < 2) return ack(cb, { error: 'Pick at least one other member' });
    const gid = 'g:' + id();
    const chat = db.chats[gid] = { id: gid, type: 'group', name, members: list, createdBy: me, createdAt: Date.now() };
    save();
    toChat(chat, 'chat:update', chat);
    sendSystem(chat, `${db.users[me].displayName} created group "${name}"`);
    ack(cb, { chat });
  });

  socket.on('message:send', ({ chatId, text, image, replyTo } = {}, cb) => {
    if (!requireLogin(cb)) return;
    const chat = db.chats[chatId];
    if (!chat || !chat.members.includes(me)) return ack(cb, { error: 'Chat not found' });
    text = clean(text, MAX_TEXT);
    let imageUrl = null;
    if (image) {
      imageUrl = saveImage(image);
      if (!imageUrl) return ack(cb, { error: 'Image is invalid or larger than 4 MB' });
    }
    if (!text && !imageUrl) return ack(cb, { error: 'Empty message' });
    const reply = replyTo && db.messages.find((m) => m.id === replyTo && m.chatId === chatId);
    const msg = {
      id: id(), chatId, from: me, text, image: imageUrl, ts: Date.now(),
      replyTo: reply ? { id: reply.id, from: reply.from, text: reply.deleted ? '' : reply.text.slice(0, 200), image: !!reply.image } : null,
      deliveredTo: [], readBy: [], deleted: false,
    };
    for (const m of chat.members) {
      if (m !== me && db.users[m]?.online) msg.deliveredTo.push(m);
    }
    db.messages.push(msg);
    save();
    toChat(chat, 'message:new', msg);
    ack(cb, { message: msg });
  });

  socket.on('message:delete', ({ messageId } = {}, cb) => {
    if (!requireLogin(cb)) return;
    const msg = db.messages.find((m) => m.id === messageId);
    if (!msg || msg.from !== me) return ack(cb, { error: 'Cannot delete' });
    msg.deleted = true; msg.text = ''; msg.image = null;
    save();
    toChat(db.chats[msg.chatId], 'message:update', msg);
    ack(cb, { ok: true });
  });

  socket.on('messages:read', ({ chatId } = {}) => {
    if (!me) return;
    const chat = db.chats[chatId];
    if (!chat || !chat.members.includes(me)) return;
    let changed = false;
    for (const msg of db.messages) {
      if (msg.chatId === chatId && msg.from !== me && !msg.readBy.includes(me)) {
        msg.readBy.push(me);
        if (!msg.deliveredTo.includes(me)) msg.deliveredTo.push(me);
        changed = true;
        toUser(msg.from).emit('message:update', msg);
      }
    }
    if (changed) save();
    toUser(me).emit('chat:read', { chatId }); // sync other tabs
  });

  socket.on('typing', ({ chatId, isTyping } = {}) => {
    const chat = me && db.chats[chatId];
    if (!chat || !chat.members.includes(me)) return;
    chat.members.filter((m) => m !== me).forEach((m) => toUser(m).emit('typing', { chatId, username: me, isTyping: !!isTyping }));
  });

  socket.on('profile:update', ({ displayName, about } = {}, cb) => {
    if (!requireLogin(cb)) return;
    const u = db.users[me];
    if (displayName !== undefined) u.displayName = clean(displayName, 40) || u.displayName;
    if (about !== undefined) u.about = clean(about, 140);
    save();
    broadcastUser(u);
    ack(cb, { user: publicUser(u) });
  });

  socket.on('disconnect', async () => {
    if (!me) return;
    const still = await io.in('user:' + me).fetchSockets();
    if (still.length) return; // another tab is still open
    const u = db.users[me];
    u.online = false;
    u.lastSeen = Date.now();
    save();
    broadcastUser(u);
  });
});

function sendSystem(chat, text) {
  const msg = { id: id(), chatId: chat.id, from: 'system', system: true, text, ts: Date.now(), deliveredTo: [], readBy: [], deleted: false };
  db.messages.push(msg);
  save();
  toChat(chat, 'message:new', msg);
}

server.listen(PORT, () => console.log(`Chat app running at http://localhost:${PORT}`));
