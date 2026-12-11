/* Chat App client: talks to the server over Socket.IO and renders everything with plain DOM. */
(() => {
  'use strict';

  const $ = (sel) => document.querySelector(sel);
  const el = (tag, cls, text) => {
    const n = document.createElement(tag);
    if (cls) n.className = cls;
    if (text != null) n.textContent = text;
    return n;
  };

  const socket = io({ autoConnect: true });

  // ---------- state ----------
  const state = {
    me: null,
    users: new Map(),      // username -> user
    chats: new Map(),      // chatId -> chat
    messages: new Map(),   // chatId -> [message]
    active: null,          // active chatId
    typing: new Map(),     // chatId -> Map(username -> timeout)
    replyTo: null,
    pendingImage: null,
    search: '',
    msgSearch: '',
  };
  const session = JSON.parse(localStorage.getItem('chat.session') || 'null');

  // ---------- icons ----------
  const ICON_GROUP = '<svg viewBox="0 0 24 24"><path d="M16 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6zm-8 0a3 3 0 1 0 0-6 3 3 0 0 0 0 6zm0 2c-2.7 0-8 1.3-8 4v2h16v-2c0-2.7-5.3-4-8-4zm8 0c-.3 0-.7 0-1.1.1 1.2.9 2.1 2.1 2.1 3.9v2h7v-2c0-2.7-5.3-4-8-4z"/></svg>';
  const TICK_ONE = '<svg class="ticks" viewBox="0 0 16 11"><path d="M11.07.65 10.2.03a.4.4 0 0 0-.56.08L4.66 6.86 1.93 4.45a.4.4 0 0 0-.56.03l-.73.83a.4.4 0 0 0 .03.56l3.85 3.4a.4.4 0 0 0 .57-.05l5.9-8.02a.4.4 0 0 0 .08-.55z"/></svg>';
  const TICK_TWO = (read) => `<svg class="ticks${read ? ' read' : ''}" viewBox="0 0 16 11"><path d="M11.07.65 10.2.03a.4.4 0 0 0-.56.08L4.66 6.86 1.93 4.45a.4.4 0 0 0-.56.03l-.73.83a.4.4 0 0 0 .03.56l3.85 3.4a.4.4 0 0 0 .57-.05l5.9-8.02a.4.4 0 0 0 .08-.55z"/><path d="M15.07.65 14.2.03a.4.4 0 0 0-.56.08L8.66 6.86l-.8-.7-.98 1.33 1.68 1.48a.4.4 0 0 0 .57-.05l5.9-8.02a.4.4 0 0 0 .08-.55z"/></svg>`;
  const CHEVRON = '<svg viewBox="0 0 24 24"><path d="M7.4 8.6 12 13.2l4.6-4.6L18 10l-6 6-6-6z"/></svg>';
  const CAMERA = '📷';

  const EMOJI = ('😀 😃 😄 😁 😆 😅 😂 🤣 🥲 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😙 😚 😋 😛 😝 😜 🤪 🤨 🧐 🤓 😎 🥸 🤩 🥳 😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🫡 🤭 🤫 🤥 😶 😐 😑 😬 🙄 😯 😦 😧 😮 😲 🥱 😴 🤤 😪 😵 🤐 🥴 🤢 🤮 🤧 😷 🤒 🤕 🤑 🤠 😈 👿 👻 💀 👽 🤖 💩 😺 😸 😹 😻 😼 😽 🙀 😿 😾 ' +
    '👋 🤚 ✋ 🖖 👌 🤌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 👐 🤲 🤝 🙏 💪 ' +
    '❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 💯 ✨ ⭐ 🌟 🔥 💥 🎉 🎊 🎁 🎂 🍰 ☕ 🍕 🍔 🍟 🌮 🍿 🍩 🍪 🍫 🍺 🥂 ⚽ 🏏 🏀 🎮 🎵 🎶 📷 📞 💻 📱 ✅ ❌ ❓ ❗ 💤 🙈 🙉 🙊 🐶 🐱 🐼 🦁 🐵 🌹 🌸 🌈 ☀️ 🌙 ⚡ ☔').split(' ');

  // ---------- helpers ----------
  const userOf = (u) => state.users.get(u) || { username: u, displayName: u, color: '#8696a0' };
  const nameOf = (u) => (u === state.me ? 'You' : userOf(u).displayName);
  const otherMember = (chat) => chat.members.find((m) => m !== state.me) || state.me;
  const chatName = (chat) => (chat.type === 'group' ? chat.name : userOf(otherMember(chat)).displayName);
  const msgsOf = (chatId) => state.messages.get(chatId) || [];
  const lastMsg = (chatId) => { const l = msgsOf(chatId); return l[l.length - 1]; };
  const unreadCount = (chatId) => msgsOf(chatId).filter((m) => !m.system && m.from !== state.me && !m.readBy.includes(state.me)).length;
  const initials = (name) => (name || '?').split(/\s+/).filter(Boolean).slice(0, 2).map((w) => [...w][0]).join('');
  const pad = (n) => String(n).padStart(2, '0');
  const fmtTime = (ts) => { const d = new Date(ts); return `${pad(d.getHours())}:${pad(d.getMinutes())}`; };
  const sameDay = (a, b) => new Date(a).toDateString() === new Date(b).toDateString();
  const dayLabel = (ts) => {
    const now = Date.now();
    if (sameDay(ts, now)) return 'Today';
    if (sameDay(ts, now - 864e5)) return 'Yesterday';
    const d = new Date(ts);
    if (now - ts < 6 * 864e5) return d.toLocaleDateString(undefined, { weekday: 'long' });
    return d.toLocaleDateString();
  };
  const listTime = (ts) => {
    if (!ts) return '';
    if (sameDay(ts, Date.now())) return fmtTime(ts);
    const l = dayLabel(ts);
    return l;
  };
  const lastSeen = (u) => {
    if (u.online) return 'online';
    if (!u.lastSeen) return 'offline';
    const l = dayLabel(u.lastSeen);
    return `last seen ${l === 'Today' || l === 'Yesterday' ? l.toLowerCase() : l} at ${fmtTime(u.lastSeen)}`;
  };
  const isEmojiOnly = (t) => t && [...t].length <= 8 && /^(?:\p{Extended_Pictographic}|\p{Emoji_Modifier}|️|‍|\s)+$/u.test(t);

  function avatar(node, { user, group, size } = {}) {
    node.innerHTML = '';
    node.className = (node.classList.contains('avatar-btn') ? 'avatar-btn' : 'avatar') + (size ? ' ' + size : '');
    if (group) {
      node.style.background = '#8696a0';
      node.innerHTML = ICON_GROUP;
    } else {
      node.style.background = user.color;
      node.textContent = initials(user.displayName);
    }
    return node;
  }

  // Text -> DOM with clickable links and optional search highlight. Never uses innerHTML for user text.
  function richText(parent, text, query) {
    const urlRe = /(https?:\/\/[^\s<]+[^\s<.,:;"')\]])/g;
    let last = 0;
    const addPlain = (s) => {
      if (!query) return parent.append(s);
      const q = query.toLowerCase();
      let i = 0, j;
      const lower = s.toLowerCase();
      while ((j = lower.indexOf(q, i)) !== -1) {
        parent.append(s.slice(i, j), el('mark', null, s.slice(j, j + q.length)));
        i = j + q.length;
      }
      parent.append(s.slice(i));
    };
    for (const m of text.matchAll(urlRe)) {
      addPlain(text.slice(last, m.index));
      const a = el('a', null, m[0]);
      a.href = m[0]; a.target = '_blank'; a.rel = 'noopener noreferrer';
      parent.append(a);
      last = m.index + m[0].length;
    }
    addPlain(text.slice(last));
  }

  function previewText(m) {
    if (!m) return '';
    if (m.deleted) return '🚫 This message was deleted';
    if (m.image) return `${CAMERA} ${m.text || 'Photo'}`;
    return m.text;
  }

  function msgStatus(m) {
    const chat = state.chats.get(m.chatId);
    const others = chat.members.filter((u) => u !== state.me);
    if (others.length && others.every((u) => m.readBy.includes(u))) return TICK_TWO(true);
    if (others.length && others.every((u) => m.deliveredTo.includes(u))) return TICK_TWO(false);
    return TICK_ONE;
  }

  let toastTimer;
  function toast(text) {
    const t = $('#toast');
    t.textContent = text;
    t.classList.remove('hidden');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => t.classList.add('hidden'), 2500);
  }

  // ---------- login ----------
  function showLogin(error) {
    $('#app').classList.add('hidden');
    $('#login').classList.remove('hidden');
    $('#login-error').textContent = error || '';
    $('#login-username').focus();
  }

  function login(creds) {
    socket.emit('login', creds, (res) => {
      if (res.error) {
        localStorage.removeItem('chat.session');
        return showLogin(res.error);
      }
      localStorage.setItem('chat.session', JSON.stringify({ username: res.user.username }));
      state.me = res.user.username;
      state.users = new Map(res.users.map((u) => [u.username, u]));
      state.chats = new Map(res.chats.map((c) => [c.id, c]));
      state.messages = new Map();
      for (const m of res.messages) addMessage(m);
      if (state.active && !state.chats.has(state.active)) state.active = null;
      $('#login').classList.add('hidden');
      $('#app').classList.remove('hidden');
      avatar($('#my-avatar'), { user: userOf(state.me) });
      renderChatList();
      if (state.active) openChat(state.active, { keepScroll: true }); else renderEmpty();
      updateTitle();
    });
  }

  $('#login-form').addEventListener('submit', (e) => {
    e.preventDefault();
    if ('Notification' in window && Notification.permission === 'default') Notification.requestPermission();
    login({ username: $('#login-username').value, displayName: $('#login-name').value });
  });

  socket.on('connect', () => {
    const s = JSON.parse(localStorage.getItem('chat.session') || 'null');
    if (s) login(s); else showLogin();
  });
  socket.on('disconnect', () => { if (state.me) toast('Connection lost. Reconnecting…'); });

  $('#btn-logout').addEventListener('click', () => {
    localStorage.removeItem('chat.session');
    location.reload();
  });

  // ---------- data updates ----------
  function addMessage(m) {
    if (!state.messages.has(m.chatId)) state.messages.set(m.chatId, []);
    const list = state.messages.get(m.chatId);
    const i = list.findIndex((x) => x.id === m.id);
    if (i >= 0) list[i] = m; else list.push(m);
  }

  socket.on('user:update', (u) => {
    state.users.set(u.username, u);
    if (u.username === state.me) avatar($('#my-avatar'), { user: u });
    renderChatList();
    if (state.active) renderHeader();
  });

  socket.on('chat:update', (chat) => {
    state.chats.set(chat.id, chat);
    renderChatList();
    if (state.active === chat.id) renderHeader();
  });

  socket.on('message:new', (m) => {
    addMessage(m);
    const mine = m.from === state.me;
    if (m.chatId === state.active) {
      renderMessages({ forceBottom: mine });
      markRead();
    }
    if (!mine && !m.system) {
      clearTyping(m.chatId, m.from);
      notify(m);
    }
    renderChatList();
    updateTitle();
  });

  socket.on('message:update', (m) => {
    addMessage(m);
    if (m.chatId === state.active) renderMessages({ keep: true });
    renderChatList();
  });

  socket.on('chat:read', ({ chatId }) => {
    for (const m of msgsOf(chatId)) if (m.from !== state.me && !m.readBy.includes(state.me)) m.readBy.push(state.me);
    renderChatList();
    updateTitle();
  });

  socket.on('typing', ({ chatId, username, isTyping }) => {
    if (!state.typing.has(chatId)) state.typing.set(chatId, new Map());
    const map = state.typing.get(chatId);
    clearTimeout(map.get(username));
    if (isTyping) map.set(username, setTimeout(() => clearTyping(chatId, username), 5000));
    else map.delete(username);
    renderChatList();
    if (chatId === state.active) renderHeader();
  });

  function clearTyping(chatId, username) {
    const map = state.typing.get(chatId);
    if (!map || !map.has(username)) return;
    clearTimeout(map.get(username));
    map.delete(username);
    renderChatList();
    if (chatId === state.active) renderHeader();
  }
  const typingIn = (chatId) => [...(state.typing.get(chatId)?.keys() || [])];

  // ---------- notifications ----------
  let audioCtx;
  function beep() {
    try {
      audioCtx = audioCtx || new AudioContext();
      const o = audioCtx.createOscillator(), g = audioCtx.createGain();
      o.connect(g); g.connect(audioCtx.destination);
      o.frequency.value = 880; g.gain.setValueAtTime(0.08, audioCtx.currentTime);
      g.gain.exponentialRampToValueAtTime(0.0001, audioCtx.currentTime + 0.25);
      o.start(); o.stop(audioCtx.currentTime + 0.25);
    } catch { /* audio not allowed yet */ }
  }
  function notify(m) {
    const visibleHere = !document.hidden && m.chatId === state.active;
    if (visibleHere) return;
    beep();
    if (document.hidden && 'Notification' in window && Notification.permission === 'granted') {
      const chat = state.chats.get(m.chatId);
      const title = chat.type === 'group' ? `${userOf(m.from).displayName} @ ${chat.name}` : userOf(m.from).displayName;
      const n = new Notification(title, { body: previewText(m), tag: m.chatId });
      n.onclick = () => { window.focus(); openChat(m.chatId); n.close(); };
    }
  }
  function updateTitle() {
    const total = [...state.chats.keys()].reduce((s, id) => s + unreadCount(id), 0);
    document.title = total ? `(${total}) Chat App` : 'Chat App';
  }

  // ---------- chat list ----------
  function renderChatList() {
    const ul = $('#chat-list');
    ul.innerHTML = '';
    const q = state.search.toLowerCase();
    const chats = [...state.chats.values()]
      .map((c) => ({ c, last: lastMsg(c.id) }))
      .filter(({ c, last }) => !q || chatName(c).toLowerCase().includes(q) || (last && previewText(last).toLowerCase().includes(q)))
      .sort((a, b) => (b.last?.ts || b.c.createdAt) - (a.last?.ts || a.c.createdAt));

    for (const { c, last } of chats) ul.append(chatItem(c, last));

    if (q) {
      const existing = new Set([...state.chats.values()].filter((c) => c.type === 'direct').map(otherMember));
      const contacts = [...state.users.values()].filter((u) => u.username !== state.me && !existing.has(u.username) &&
        (u.displayName.toLowerCase().includes(q) || u.username.includes(q)));
      if (contacts.length) {
        ul.append(el('li', 'list-label', 'Contacts'));
        for (const u of contacts) ul.append(contactItem(u, () => startDirect(u.username)));
      }
      if (!chats.length && !contacts.length) ul.append(el('li', 'list-empty', 'No chats, contacts or messages found'));
    } else if (!chats.length) {
      ul.append(el('li', 'list-empty', 'No chats yet'));
    }
  }

  function chatItem(c, last) {
    const li = el('li', 'chat-item' + (c.id === state.active ? ' active' : ''));
    const av = el('div');
    if (c.type === 'group') avatar(av, { group: true, size: 'lg' });
    else {
      const u = userOf(otherMember(c));
      avatar(av, { user: u, size: 'lg' });
      if (u.online) av.append(el('span', 'dot'));
    }
    const meta = el('div', 'meta');
    const r1 = el('div', 'row');
    const unread = unreadCount(c.id);
    r1.append(el('span', 'name', chatName(c)), el('span', 'time' + (unread ? ' unread' : ''), listTime(last?.ts)));
    const r2 = el('div', 'row');
    const prev = el('span', 'preview');
    const typers = typingIn(c.id);
    if (typers.length) {
      prev.append(el('span', 'typing', c.type === 'group' ? `${userOf(typers[0]).displayName} is typing…` : 'typing…'));
    } else if (last) {
      if (last.from === state.me && !last.deleted && !last.system) prev.insertAdjacentHTML('beforeend', msgStatus(last));
      const who = c.type === 'group' && !last.system && last.from !== state.me ? userOf(last.from).displayName + ': ' : '';
      prev.append(who + previewText(last));
    }
    r2.append(prev);
    if (unread) r2.append(el('span', 'badge', unread > 99 ? '99+' : unread));
    meta.append(r1, r2);
    li.append(av, meta);
    li.addEventListener('click', () => openChat(c.id));
    return li;
  }

  function contactItem(u, onClick, checkbox) {
    const li = el('li', 'chat-item');
    const av = el('div');
    avatar(av, { user: u, size: 'lg' });
    if (u.online) av.append(el('span', 'dot'));
    const meta = el('div', 'meta');
    const r1 = el('div', 'row');
    r1.append(el('span', 'name', u.displayName));
    const r2 = el('div', 'row');
    r2.append(el('span', 'preview', u.about || '@' + u.username));
    meta.append(r1, r2);
    if (checkbox) li.append(checkbox);
    li.append(av, meta);
    li.addEventListener('click', onClick);
    return li;
  }

  $('#search').addEventListener('input', (e) => { state.search = e.target.value.trim(); renderChatList(); });

  function startDirect(username) {
    socket.emit('chat:direct', { username }, (res) => {
      if (res.error) return toast(res.error);
      state.chats.set(res.chat.id, res.chat);
      closeDrawers();
      $('#search').value = ''; state.search = '';
      openChat(res.chat.id);
    });
  }

  // ---------- drawers ----------
  function openDrawer(id) { closeDrawers(); $(id).classList.add('open'); }
  function closeDrawers() { document.querySelectorAll('.drawer.open').forEach((d) => d.classList.remove('open')); }
  document.querySelectorAll('[data-close]').forEach((b) => b.addEventListener('click', closeDrawers));

  function renderContacts() {
    const q = $('#contact-search').value.trim().toLowerCase();
    const ul = $('#contact-list');
    ul.innerHTML = '';
    const users = [...state.users.values()]
      .filter((u) => u.username !== state.me && (!q || u.displayName.toLowerCase().includes(q) || u.username.includes(q)))
      .sort((a, b) => (b.online - a.online) || a.displayName.localeCompare(b.displayName));
    if (!users.length) ul.append(el('li', 'list-empty', q ? 'No contacts found' : 'No one else has joined yet. Open another browser window and sign in with a different username.'));
    for (const u of users) ul.append(contactItem(u, () => startDirect(u.username)));
  }
  $('#btn-new-chat').addEventListener('click', () => { openDrawer('#drawer-new-chat'); $('#contact-search').value = ''; renderContacts(); $('#contact-search').focus(); });
  $('#contact-search').addEventListener('input', renderContacts);

  const groupPick = new Set();
  $('#btn-new-group').addEventListener('click', () => {
    groupPick.clear();
    $('#group-name').value = '';
    $('#group-error').textContent = '';
    const ul = $('#group-members');
    ul.innerHTML = '';
    const users = [...state.users.values()].filter((u) => u.username !== state.me).sort((a, b) => a.displayName.localeCompare(b.displayName));
    if (!users.length) ul.append(el('li', 'list-empty', 'No other users yet.'));
    for (const u of users) {
      const cb = el('input');
      cb.type = 'checkbox';
      cb.addEventListener('click', (e) => e.stopPropagation());
      cb.addEventListener('change', () => (cb.checked ? groupPick.add(u.username) : groupPick.delete(u.username)));
      ul.append(contactItem(u, () => { cb.checked = !cb.checked; cb.dispatchEvent(new Event('change')); }, cb));
    }
    openDrawer('#drawer-new-group');
    $('#group-name').focus();
  });
  $('#btn-create-group').addEventListener('click', () => {
    socket.emit('group:create', { name: $('#group-name').value, members: [...groupPick] }, (res) => {
      if (res.error) { $('#group-error').textContent = res.error; return; }
      state.chats.set(res.chat.id, res.chat);
      closeDrawers();
      openChat(res.chat.id);
    });
  });

  $('#my-avatar').addEventListener('click', () => {
    const u = userOf(state.me);
    avatar($('#profile-avatar'), { user: u, size: 'xl' });
    $('#profile-username').textContent = '@' + u.username;
    $('#profile-name').value = u.displayName;
    $('#profile-about').value = u.about || '';
    $('#profile-saved').textContent = '';
    openDrawer('#drawer-profile');
  });
  $('#btn-save-profile').addEventListener('click', () => {
    socket.emit('profile:update', { displayName: $('#profile-name').value, about: $('#profile-about').value }, (res) => {
      if (res.error) return toast(res.error);
      avatar($('#profile-avatar'), { user: res.user, size: 'xl' });
      $('#profile-saved').textContent = 'Saved ✓';
    });
  });

  // ---------- theme ----------
  if (localStorage.getItem('chat.theme') === 'dark') document.body.classList.add('dark');
  $('#btn-theme').addEventListener('click', () => {
    document.body.classList.toggle('dark');
    localStorage.setItem('chat.theme', document.body.classList.contains('dark') ? 'dark' : 'light');
  });

  // ---------- conversation ----------
  function renderEmpty() {
    $('#chat').classList.add('hidden');
    $('#empty-state').classList.remove('hidden');
  }

  function openChat(chatId, { keepScroll } = {}) {
    if (!state.chats.has(chatId)) return;
    const switching = state.active !== chatId;
    if (switching) {
      stopTyping();
      state.active = chatId;
      cancelReply(); cancelImage();
      state.msgSearch = ''; $('#msg-search').value = ''; $('#msg-search-bar').classList.add('hidden');
      $('#emoji-panel').classList.add('hidden');
      const draft = drafts.get(chatId) || '';
      $('#input').value = draft;
      autoGrow();
    }
    $('#empty-state').classList.add('hidden');
    $('#chat').classList.remove('hidden');
    $('#app').classList.add('in-chat');
    renderHeader();
    renderMessages({ forceBottom: switching && !keepScroll, keep: keepScroll });
    renderChatList();
    markRead();
    if (matchMedia('(min-width: 761px)').matches) $('#input').focus();
  }

  $('#btn-back').addEventListener('click', () => { $('#app').classList.remove('in-chat'); stopTyping(); });

  function renderHeader() {
    const chat = state.chats.get(state.active);
    if (!chat) return;
    const sub = $('#chat-sub');
    $('#chat-title').textContent = chatName(chat);
    const typers = typingIn(chat.id);
    sub.classList.toggle('typing', typers.length > 0);
    if (chat.type === 'group') {
      avatar($('#chat-avatar'), { group: true });
      sub.textContent = typers.length
        ? `${typers.map((u) => userOf(u).displayName).join(', ')} ${typers.length > 1 ? 'are' : 'is'} typing…`
        : chat.members.map(nameOf).sort((a, b) => (a === 'You') - (b === 'You')).join(', ');
    } else {
      const u = userOf(otherMember(chat));
      avatar($('#chat-avatar'), { user: u });
      sub.textContent = typers.length ? 'typing…' : lastSeen(u);
    }
  }

  const nearBottom = () => { const m = $('#messages'); return m.scrollHeight - m.scrollTop - m.clientHeight < 120; };

  function renderMessages({ forceBottom, keep } = {}) {
    const box = $('#messages');
    const wasBottom = nearBottom();
    const prevTop = box.scrollTop;
    const chat = state.chats.get(state.active);
    const q = state.msgSearch.toLowerCase();
    const frag = document.createDocumentFragment();
    let prev = null, lastTs = null;
    const list = msgsOf(state.active).filter((m) => !q || (!m.deleted && m.text.toLowerCase().includes(q)));
    if (q && !list.length) frag.append(el('div', 'sys-msg', 'No messages found'));

    for (const m of list) {
      if (lastTs === null || !sameDay(lastTs, m.ts)) { frag.append(el('div', 'day-sep', dayLabel(m.ts))); prev = null; }
      lastTs = m.ts;
      if (m.system) { frag.append(el('div', 'sys-msg', m.text)); prev = null; continue; }
      const mine = m.from === state.me;
      const first = !prev || prev.from !== m.from || m.ts - prev.ts > 5 * 60e3;
      const row = el('div', `msg ${mine ? 'out' : 'in'}${first ? ' first' : ''}`);
      row.dataset.id = m.id;
      const b = el('div', 'bubble');

      if (first && !mine && chat.type === 'group') {
        const s = el('div', 'sender', userOf(m.from).displayName);
        s.style.color = userOf(m.from).color;
        b.append(s);
      }
      if (m.replyTo && !m.deleted) {
        const qd = el('div', 'quote');
        qd.append(el('div', 'q-name', nameOf(m.replyTo.from)), el('div', 'q-text', m.replyTo.text || (m.replyTo.image ? CAMERA + ' Photo' : 'Deleted message')));
        qd.addEventListener('click', () => jumpTo(m.replyTo.id));
        b.append(qd);
      }
      if (m.image && !m.deleted) {
        const img = el('img', 'photo');
        img.src = m.image; img.alt = 'Photo'; img.loading = 'lazy';
        img.addEventListener('load', () => { if (wasBottom || forceBottom) box.scrollTop = box.scrollHeight; });
        img.addEventListener('click', () => { $('#lightbox-img').src = m.image; $('#lightbox').classList.remove('hidden'); });
        b.append(img);
      }
      const meta = el('span', 'meta');
      meta.append(fmtTime(m.ts));
      if (mine && !m.deleted) meta.insertAdjacentHTML('beforeend', msgStatus(m));

      if (m.deleted) {
        const t = el('div', 'text deleted', mine ? '🚫 You deleted this message' : '🚫 This message was deleted');
        t.append(el('span', 'spacer'));
        b.append(t, meta);
      } else if (m.text) {
        const t = el('div', 'text' + (isEmojiOnly(m.text) && !m.image ? ' big-emoji' : ''));
        richText(t, m.text, q);
        t.append(el('span', 'spacer'));
        b.append(t, meta);
      } else {
        meta.classList.add('overlay');
        b.append(meta);
      }
      if (!m.deleted) {
        const mb = el('button', 'menu-btn');
        mb.innerHTML = CHEVRON;
        mb.title = 'Message options';
        mb.addEventListener('click', (e) => { e.stopPropagation(); openMenu(m, mb); });
        b.append(mb);
        b.addEventListener('dblclick', () => setReply(m));
      }
      row.append(b);
      frag.append(row);
      prev = m;
    }
    box.innerHTML = '';
    box.append(frag);
    if (forceBottom || (!keep && wasBottom) || (keep && wasBottom)) box.scrollTop = box.scrollHeight;
    else box.scrollTop = prevTop;
    updateScrollBtn();
  }

  function jumpTo(id) {
    const row = document.querySelector(`.msg[data-id="${CSS.escape(id)}"]`);
    if (!row) return toast('Original message is not loaded');
    row.scrollIntoView({ block: 'center', behavior: 'smooth' });
    row.classList.remove('flash'); void row.offsetWidth; row.classList.add('flash');
  }

  const updateScrollBtn = () => $('#btn-scroll-down').classList.toggle('hidden', nearBottom());
  $('#messages').addEventListener('scroll', updateScrollBtn);
  $('#btn-scroll-down').addEventListener('click', () => { const m = $('#messages'); m.scrollTo({ top: m.scrollHeight, behavior: 'smooth' }); });

  function markRead() {
    if (!state.active || document.hidden || !$('#app').classList.contains('in-chat') && matchMedia('(max-width: 760px)').matches) return;
    if (unreadCount(state.active)) socket.emit('messages:read', { chatId: state.active });
  }
  document.addEventListener('visibilitychange', markRead);
  window.addEventListener('focus', markRead);

  // message search
  $('#btn-chat-search').addEventListener('click', () => {
    const bar = $('#msg-search-bar');
    bar.classList.toggle('hidden');
    if (!bar.classList.contains('hidden')) $('#msg-search').focus(); else closeMsgSearch();
  });
  function closeMsgSearch() { $('#msg-search-bar').classList.add('hidden'); state.msgSearch = ''; $('#msg-search').value = ''; renderMessages({ forceBottom: true }); }
  $('#btn-msg-search-close').addEventListener('click', closeMsgSearch);
  $('#msg-search').addEventListener('input', (e) => { state.msgSearch = e.target.value.trim(); renderMessages({ forceBottom: true }); });

  // ---------- message menu ----------
  let menuMsg = null;
  function openMenu(m, anchor) {
    menuMsg = m;
    const menu = $('#msg-menu');
    menu.querySelector('[data-act="delete"]').classList.toggle('hidden', m.from !== state.me);
    menu.querySelector('[data-act="copy"]').classList.toggle('hidden', !m.text);
    menu.classList.remove('hidden');
    const r = anchor.getBoundingClientRect();
    const w = menu.offsetWidth, h = menu.offsetHeight;
    menu.style.left = Math.max(8, Math.min(r.right - w, innerWidth - w - 8)) + 'px';
    menu.style.top = (r.bottom + h > innerHeight - 8 ? r.top - h : r.bottom) + 'px';
  }
  const closeMenu = () => $('#msg-menu').classList.add('hidden');
  $('#msg-menu').addEventListener('click', (e) => {
    const act = e.target.dataset.act;
    const m = menuMsg;
    closeMenu();
    if (!m || !act) return;
    if (act === 'reply') setReply(m);
    if (act === 'copy') navigator.clipboard?.writeText(m.text).then(() => toast('Message copied'));
    if (act === 'delete' && confirm('Delete this message for everyone?')) socket.emit('message:delete', { messageId: m.id }, (res) => res.error && toast(res.error));
  });

  // ---------- composer ----------
  const input = $('#input');
  const drafts = new Map();

  function autoGrow() { input.style.height = 'auto'; input.style.height = Math.min(input.scrollHeight, 120) + 'px'; }

  let typingTimer = null, isTyping = false;
  function stopTyping() {
    clearTimeout(typingTimer);
    if (isTyping && state.active) socket.emit('typing', { chatId: state.active, isTyping: false });
    isTyping = false;
  }
  input.addEventListener('input', () => {
    autoGrow();
    drafts.set(state.active, input.value);
    if (!input.value) return stopTyping();
    if (!isTyping) { isTyping = true; socket.emit('typing', { chatId: state.active, isTyping: true }); }
    clearTimeout(typingTimer);
    typingTimer = setTimeout(stopTyping, 2500);
  });
  input.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) { e.preventDefault(); send(); }
  });
  $('#btn-send').addEventListener('click', send);

  function send() {
    const text = input.value.trim();
    if (!text && !state.pendingImage) return;
    const payload = { chatId: state.active, text, image: state.pendingImage, replyTo: state.replyTo?.id };
    const btn = $('#btn-send');
    btn.disabled = true;
    socket.emit('message:send', payload, (res) => {
      btn.disabled = false;
      if (res.error) return toast(res.error);
    });
    input.value = '';
    drafts.delete(state.active);
    autoGrow();
    stopTyping();
    cancelReply();
    cancelImage();
    $('#emoji-panel').classList.add('hidden');
    input.focus();
  }

  function setReply(m) {
    state.replyTo = m;
    $('#reply-name').textContent = nameOf(m.from);
    $('#reply-text').textContent = previewText(m);
    $('#reply-preview').classList.remove('hidden');
    input.focus();
  }
  function cancelReply() { state.replyTo = null; $('#reply-preview').classList.add('hidden'); }
  $('#btn-cancel-reply').addEventListener('click', cancelReply);

  // emoji
  const panel = $('#emoji-panel');
  for (const e of EMOJI) {
    if (!e) continue;
    const b = el('button', null, e);
    b.type = 'button';
    b.addEventListener('click', () => {
      const s = input.selectionStart ?? input.value.length;
      input.value = input.value.slice(0, s) + e + input.value.slice(input.selectionEnd ?? s);
      input.selectionStart = input.selectionEnd = s + e.length;
      input.dispatchEvent(new Event('input'));
      input.focus();
    });
    panel.append(b);
  }
  $('#btn-emoji').addEventListener('click', () => panel.classList.toggle('hidden'));

  // images: picker, paste, drag & drop. Resized client-side before upload.
  $('#btn-attach').addEventListener('click', () => $('#file-input').click());
  $('#file-input').addEventListener('change', (e) => { if (e.target.files[0]) loadImage(e.target.files[0]); e.target.value = ''; });
  input.addEventListener('paste', (e) => {
    const f = [...(e.clipboardData?.files || [])].find((x) => x.type.startsWith('image/'));
    if (f) { e.preventDefault(); loadImage(f); }
  });
  $('#chat').addEventListener('dragover', (e) => e.preventDefault());
  $('#chat').addEventListener('drop', (e) => {
    e.preventDefault();
    const f = [...e.dataTransfer.files].find((x) => x.type.startsWith('image/'));
    if (f) loadImage(f);
  });

  function loadImage(file) {
    if (!file.type.startsWith('image/')) return toast('Only images can be sent');
    const url = URL.createObjectURL(file);
    const img = new Image();
    img.onload = () => {
      const max = 1600;
      const scale = Math.min(1, max / Math.max(img.width, img.height));
      const c = document.createElement('canvas');
      c.width = Math.round(img.width * scale); c.height = Math.round(img.height * scale);
      c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
      URL.revokeObjectURL(url);
      state.pendingImage = c.toDataURL('image/jpeg', 0.85);
      $('#image-preview-img').src = state.pendingImage;
      $('#image-preview').classList.remove('hidden');
      input.placeholder = 'Add a caption';
      input.focus();
    };
    img.onerror = () => { URL.revokeObjectURL(url); toast('Could not read that image'); };
    img.src = url;
  }
  function cancelImage() {
    state.pendingImage = null;
    $('#image-preview').classList.add('hidden');
    input.placeholder = 'Type a message';
  }
  $('#btn-cancel-image').addEventListener('click', cancelImage);

  // ---------- global ----------
  $('#lightbox').addEventListener('click', () => $('#lightbox').classList.add('hidden'));
  document.addEventListener('click', (e) => {
    if (!e.target.closest('#msg-menu')) closeMenu();
    if (!e.target.closest('#emoji-panel') && !e.target.closest('#btn-emoji')) panel.classList.add('hidden');
  });
  document.addEventListener('keydown', (e) => {
    if (e.key !== 'Escape') return;
    if (!$('#lightbox').classList.contains('hidden')) return $('#lightbox').classList.add('hidden');
    if (!$('#msg-menu').classList.contains('hidden')) return closeMenu();
    if (!panel.classList.contains('hidden')) return panel.classList.add('hidden');
    if (document.querySelector('.drawer.open')) return closeDrawers();
    if (state.replyTo) return cancelReply();
    if (state.pendingImage) return cancelImage();
  });
  // Refresh "last seen" / day labels every minute.
  setInterval(() => { if (state.active) renderHeader(); renderChatList(); }, 60e3);

  if (!session) showLogin();
})();
