/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

import * as Crypto from './crypto.js';
import * as Proto from './protocol.js';
import * as Store from './store.js';
import { createInteractiveMap } from './map.js';

const APP_ROOT = document.getElementById('app');
const MODAL_ROOT = document.getElementById('modal-root');
const TOAST_EL = document.getElementById('toast');

const CAT_COLORS = {
  Meetup: '#3B5BDB',
  Stay: '#7950F2',
  Food: '#F59F00',
  Attraction: '#0CA678',
  Parking: '#0EA5E9'
};
const WALLPAPERS = [
  { id: 'default', name: 'Default' },
  { id: 'ocean', name: 'Ocean Light' },
  { id: 'mint', name: 'Mint Light' },
  { id: 'sunset', name: 'Sunset Light' },
  { id: 'midnight', name: 'Midnight Dark' },
  { id: 'forest', name: 'Forest Dark' }
];

const state = {
  tab: 'chat', // chat | calendar | today | settings
  chatSubTab: 'chats', // chats | groups | discover
  todaySubTab: 'tasks', // tasks | notes
  noteSearchQuery: '',
  noteLabelFilter: 'ALL',
  stickerTrayOpen: false,
  discoverUsers: [],
  discoverLoaded: false,
  discoverLoading: false,
  calYear: new Date().getFullYear(),
  calMonth: new Date().getMonth(),
  selectedDate: Proto.todayIso(),
  labelFilter: 'ALL',
  groupByLabel: true,
  fabOpen: false,

  settings: structuredClone(Store.DEFAULT_SETTINGS),
  tasks: [],
  logs: {}, // key: `${taskId}_${dateIso}` -> { id, taskId, dateIso, status, productiveSec, idleSec, lastTickMs }
  notes: [],
  friends: [],
  messages: [],
  groups: [],
  groupMessages: [],

  // App Lock & Individual Chat Lock runtime (PIN-only on Web App)
  appLocked: false,
  pendingUnlockPeerId: null,
  lockPinInput: '',
  lockError: '',
  hiddenAtMs: 0,
  presenceByPeer: {}, // peerId -> { online, shareLastSeen, lastSeenMs }

  // Cloud SSE & Live Sharing runtime
  sse: null,
  sseConnected: false,
  sseNote: 'Disconnected',
  activeOverlay: null, // null | { type:'chat', peerId } | { type:'group', groupId } | { type:'trip', groupId } | { type:'note', noteId } | { type:'notesList' } | { type:'addTask', dateIso }
  attachTrayOpen: false,
  editingMsg: null, // { id, bodyText, isGroup, targetId }
  liveShares: {}, // targetId -> { messageId, targetId, isGroup, label, expiresAt, watchId, timerId, lat, lng }
  blobUrls: {}, // messageId -> objectURL
  activeMaps: []
};

let toastTimer = null;
function toast(msg, ms = 2200) {
  TOAST_EL.textContent = msg;
  TOAST_EL.classList.remove('hidden');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => TOAST_EL.classList.add('hidden'), ms);
}

function esc(s) {
  return String(s ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function initialsOf(name) {
  const parts = String(name || 'DP').trim().split(/\s+/).filter(Boolean);
  return ((parts[0]?.[0] || 'D') + (parts[1]?.[0] || parts[0]?.[1] || 'P')).toUpperCase();
}

function formatClock(ms) {
  return new Date(ms).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
}

function formatDurSec(sec) {
  const s = Math.max(0, Math.floor(sec));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  if (h > 0) return `${h}h ${m}m`;
  if (m > 0) return `${m}m`;
  return `${s}s`;
}

// --- Theme Application ---

function applyTheme() {
  const mode = state.settings.themeMode || 'SYSTEM';
  const prefersDark = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
  const dark = mode === 'NIGHT' || (mode === 'SYSTEM' && prefersDark);
  document.documentElement.dataset.theme = dark ? 'dark' : 'light';

  const activeTheme = (state.settings.customThemes || []).find((t) => t.id === state.settings.activeThemeId);
  const root = document.documentElement.style;
  root.setProperty('--primary', activeTheme?.primary || '#3B5BDB');
  root.setProperty('--secondary', activeTheme?.secondary || '#0CA678');
  root.setProperty('--tertiary', activeTheme?.tertiary || '#7950F2');
  const metaTheme = document.querySelector('meta[name="theme-color"]');
  if (metaTheme) metaTheme.setAttribute('content', activeTheme?.primary || '#3B5BDB');
}

// --- Boot & Persistence ---

async function init() {
  if ('serviceWorker' in navigator && location.protocol === 'https:') {
    navigator.serviceWorker.register('/sw.js').catch(() => {});
  }

  const savedSettings = await Store.getKv('settings');
  if (savedSettings) {
    state.settings = {
      ...structuredClone(Store.DEFAULT_SETTINGS),
      ...savedSettings,
      profile: { ...Store.DEFAULT_SETTINGS.profile, ...(savedSettings.profile || {}) },
      account: { ...Store.DEFAULT_SETTINGS.account, ...(savedSettings.account || {}) },
      appLock: {
        ...Store.DEFAULT_SETTINGS.appLock,
        ...(savedSettings.appLock || {}),
        lockedPeerIds: Array.isArray(savedSettings.appLock?.lockedPeerIds) ? savedSettings.appLock.lockedPeerIds : []
      },
      chatPrivacy: {
        ...Store.DEFAULT_SETTINGS.chatPrivacy,
        ...(savedSettings.chatPrivacy || {})
      }
    };
  }
  if (isAppLockActive()) {
    state.appLocked = true;
  }
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) {
      state.hiddenAtMs = Date.now();
    } else if (state.hiddenAtMs > 0) {
      const awaySec = (Date.now() - state.hiddenAtMs) / 1000;
      state.hiddenAtMs = 0;
      const timeoutSec = Number(state.settings.appLock?.autoLockSeconds || 0);
      if (awaySec >= timeoutSec) {
        let changed = false;
        if (isAppLockActive() && !state.appLocked) {
          state.appLocked = true;
          state.lockPinInput = '';
          state.lockError = '';
          changed = true;
        }
        if (state.activeOverlay?.type === 'chat' && isChatLocked(state.activeOverlay.peerId)) {
          state.activeOverlay = null;
          changed = true;
        }
        if (changed) render();
      }
    }
  });
  state.tasks = await Store.getAll('tasks');
  const logRows = await Store.getAll('logs');
  state.logs = Object.fromEntries(logRows.map((l) => [l.id, l]));
  state.notes = (await Store.getAll('notes')).sort((a, b) => (b.isPinned - a.isPinned) || (b.updatedAt - a.updatedAt));
  state.friends = await Store.getAll('friends');
  state.messages = (await Store.getAll('messages')).sort((a, b) => a.createdAtEpochMs - b.createdAtEpochMs);
  state.groups = (await Store.getAll('groups')).sort((a, b) => (b.updatedAtEpochMs || 0) - (a.updatedAtEpochMs || 0));
  state.groupMessages = (await Store.getAll('groupMessages')).sort((a, b) => a.createdAtEpochMs - b.createdAtEpochMs);

  applyTheme();
  if (window.matchMedia) {
    window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', applyTheme);
  }

  // Live timer tick for running/paused Complex tasks
  setInterval(tickRunningTasks, 1000);
  setInterval(() => {
    if (!document.hidden && state.settings.account.signedIn && (state.tab === 'chat' || state.activeOverlay?.type === 'chat')) {
      refreshFriendsPresence();
    }
  }, 25000);

  if (state.settings.account.signedIn) {
    connectCloudSse();
  }
  render();
}

function hasLockPin() {
  const l = state.settings.appLock;
  return Boolean(l && l.pinSalt && l.pinHash);
}

function isAppLockActive() {
  return Boolean(state.settings.appLock?.enabled && hasLockPin());
}

function isChatLocked(peerId) {
  return Boolean(hasLockPin() && peerId && (state.settings.appLock?.lockedPeerIds || []).includes(peerId));
}

function shareLastSeenEnabled() {
  return state.settings.chatPrivacy?.shareLastSeen !== false;
}

function readReceiptsEnabled() {
  return state.settings.chatPrivacy?.readReceiptsEnabled !== false;
}

async function refreshFriendsPresence() {
  const acc = state.settings.account;
  if (!acc.signedIn) return;
  const accepted = state.friends.filter((f) => f.status === 'ACCEPTED');
  if (!accepted.length) return;
  try {
    const ids = accepted.map((f) => f.id).join(',');
    const resp = await apiFetch(`/api/presence?requesterUserId=${encodeURIComponent(acc.userId)}&ids=${encodeURIComponent(ids)}`);
    if (!resp.ok) return;
    const data = await resp.json();
    if (!data?.presence) return;
    state.presenceByPeer = { ...state.presenceByPeer, ...data.presence };
    for (const f of accepted) {
      const p = data.presence[f.id];
      if (!p) continue;
      f.peerShareLastSeen = p.shareLastSeen !== false;
      if (p.lastSeenMs > 0 && p.shareLastSeen !== false && shareLastSeenEnabled()) {
        f.lastSeenEpochMs = Math.max(f.lastSeenEpochMs || 0, p.lastSeenMs);
      }
      await Store.putOne('friends', f);
    }
    if (!state.appLocked && !state.pendingUnlockPeerId && (state.tab === 'chat' || state.activeOverlay?.type === 'chat')) {
      render();
    }
  } catch {}
}

function formatPeerPresenceSubtitle(friend) {
  const p = state.presenceByPeer[friend.id];
  const online = Boolean(p?.online);
  if (online) return { text: 'Online • PC Cloud', online: true };
  const myOn = shareLastSeenEnabled();
  const peerOn = friend.peerShareLastSeen !== false && (p ? p.shareLastSeen !== false : true);
  const seenMs = (p && p.lastSeenMs > 0) ? p.lastSeenMs : (friend.lastSeenEpochMs || 0);
  if (myOn && peerOn && seenMs > 0) {
    return { text: Proto.formatLastSeen(seenMs), online: false };
  }
  return { text: 'Offline', online: false };
}

async function saveSettings() {
  await Store.setKv('settings', state.settings);
  applyTheme();
}

function getLogFor(taskId, dateIso) {
  const id = `${taskId}_${dateIso}`;
  return state.logs[id] || { id, taskId, dateIso, status: 'NOT_STARTED', productiveSec: 0, idleSec: 0, lastTickMs: 0 };
}

async function saveLog(log) {
  state.logs[log.id] = log;
  await Store.putOne('logs', log);
}

function tickRunningTasks() {
  const today = Proto.todayIso();
  const now = Date.now();
  let changed = false;
  for (const t of state.tasks) {
    if (t.taskType !== 'COMPLEX') continue;
    const log = state.logs[`${t.id}_${today}`];
    if (!log) continue;
    if (log.status === 'IN_PROGRESS' && log.lastTickMs > 0) {
      const delta = Math.max(0, Math.floor((now - log.lastTickMs) / 1000));
      if (delta >= 1) {
        log.productiveSec += delta;
        log.lastTickMs = now;
        changed = true;
      }
    } else if (log.status === 'PAUSED' && log.lastTickMs > 0) {
      const delta = Math.max(0, Math.floor((now - log.lastTickMs) / 1000));
      if (delta >= 1) {
        log.idleSec += delta;
        log.lastTickMs = now;
        changed = true;
      }
    }
  }
  if (changed && !state.activeOverlay && state.tab === 'today') {
    render();
  }
}

// --- Personal Cloud Server API + E2EE Engine ---

function apiHeaders(extra = {}) {
  const h = { ...extra };
  if (state.settings.account.passcode) {
    h['X-DayPulse-Passcode'] = state.settings.account.passcode;
  }
  return h;
}

async function apiFetch(path, opts = {}) {
  const resp = await fetch(path, {
    ...opts,
    headers: apiHeaders(opts.headers || {})
  });
  return resp;
}

async function signInCloudAccount(displayName, rawHandle, passcode) {
  if (!Crypto.hasWebCrypto()) {
    toast('Web Crypto requires HTTPS (open via your https://*.ts.net URL)');
    return false;
  }
  const acc = state.settings.account;
  acc.passcode = String(passcode || '').trim();
  const healthResp = await apiFetch('/api/health');
  if (!healthResp.ok) {
    toast('Invalid server passcode — check your PC Dashboard');
    return false;
  }
  if (!acc.userId) acc.userId = crypto.randomUUID();
  if (!acc.publicKeyBase64 || !acc.privateKeyBase64) {
    const keys = await Crypto.generateIdentityKeyPair();
    acc.publicKeyBase64 = keys.publicKeyBase64;
    acc.privateKeyBase64 = keys.privateKeyBase64;
  }
  acc.displayName = displayName.trim() || 'DayPulse Web';
  acc.handle = Proto.normalizeHandle(rawHandle || displayName) || `@user_${acc.userId.slice(0, 5)}`;
  acc.connectCode = Proto.computeConnectCode(acc.userId);
  acc.signedIn = true;
  if (!state.settings.profile.name) state.settings.profile.name = acc.displayName;
  await saveSettings();
  await registerWithCloud();
  connectCloudSse();
  toast('Signed in & connected E2EE!');
  render();
  return true;
}

async function registerWithCloud() {
  const acc = state.settings.account;
  if (!acc.signedIn) return;
  await apiFetch('/api/register', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      userId: acc.userId,
      handle: acc.handle,
      displayName: acc.displayName,
      connectCode: acc.connectCode,
      publicKeyBase64: acc.publicKeyBase64,
      shareLastSeen: shareLastSeenEnabled()
    })
  });
}

function connectCloudSse() {
  const acc = state.settings.account;
  if (!acc.signedIn) return;
  if (state.sse) { try { state.sse.close(); } catch {} state.sse = null; }
  registerWithCloud().catch(() => {});
  const qs = new URLSearchParams({ userId: acc.userId });
  if (acc.passcode) qs.set('passcode', acc.passcode);
  const es = new EventSource(`/api/events?${qs.toString()}`);
  state.sse = es;
  es.onopen = () => {
    state.sseConnected = true;
    state.sseNote = 'Connected (HTTPS E2EE)';
    refreshFriendsPresence();
    render();
  };
  es.onerror = () => {
    state.sseConnected = false;
    state.sseNote = 'Reconnecting...';
    render();
  };
  es.addEventListener('kicked', async (ev) => {
    let reason = 'Disconnected by server administrator';
    try { reason = JSON.parse(ev.data)?.reason || reason; } catch {}
    try { es.close(); } catch {}
    state.sse = null;
    state.sseConnected = false;
    state.sseNote = reason;
    state.settings.account.signedIn = false;
    await saveSettings();
    toast(reason, 4500);
    render();
  });
  es.addEventListener('envelope', async (ev) => {
    try {
      const item = JSON.parse(ev.data);
      if (item && item.envelopeRaw) {
        await handleIncomingRelayItem(item);
      }
      if (item && item.relayId) {
        await apiFetch('/api/ack', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ userId: acc.userId, relayId: item.relayId })
        });
      }
    } catch (err) {
      console.warn('[SSE] envelope error:', err);
    }
  });
}

function buildEnvelope(type, opts = {}) {
  const acc = state.settings.account;
  return {
    envelopeType: type,
    messageId: opts.messageId || crypto.randomUUID(),
    senderId: acc.userId,
    senderHandle: acc.handle,
    senderName: acc.displayName,
    targetPeerId: opts.targetPeerId || '',
    chatType: opts.chatType || 'TEXT',
    bodyText: opts.bodyText || '',
    payloadJson: opts.payloadJson || '',
    senderPort: 0,
    timestampEpochMs: Date.now(),
    senderPublicKey: acc.publicKeyBase64,
    isEncrypted: Boolean(opts.isEncrypted)
  };
}

async function sendRelayEnvelope(targetUserId, env, mediaId = '') {
  const resp = await apiFetch('/api/send', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      targetUserId,
      envelopeRaw: Proto.encodeEnvelope(env),
      mediaId: mediaId || undefined
    })
  });
  if (!resp.ok) return { ok: false, deliveredLive: false };
  try {
    const data = await resp.json();
    return { ok: Boolean(data?.ok), deliveredLive: Boolean(data?.deliveredLive) };
  } catch {
    return { ok: true, deliveredLive: false };
  }
}

async function sharedKeyFor(peerId, fallbackPubKey = '') {
  const acc = state.settings.account;
  const f = state.friends.find((x) => x.id === peerId);
  const pub = f?.publicKeyBase64 || fallbackPubKey || '';
  if (!pub) return null;
  return Crypto.deriveSharedKey(acc.privateKeyBase64, pub, acc.userId, peerId);
}

// --- Incoming Envelope Handler (Interoperable with Android!) ---

async function handleIncomingRelayItem(item) {
  const acc = state.settings.account;
  const env = Proto.decodeEnvelope(item.envelopeRaw);
  if (!env || env.senderId === acc.userId) return;

  let friend = state.friends.find((f) => f.id === env.senderId);
  if (friend && env.senderPublicKey && friend.publicKeyBase64 !== env.senderPublicKey) {
    friend.publicKeyBase64 = env.senderPublicKey;
    await Store.putOne('friends', friend);
  }

  switch (env.envelopeType) {
    case 'FRIEND_REQUEST': {
      if (!friend) {
        friend = {
          id: env.senderId,
          handle: env.senderHandle || '@friend',
          displayName: env.senderName || 'DayPulse User',
          status: 'PENDING_INCOMING',
          vipStatus: 'NONE',
          publicKeyBase64: env.senderPublicKey || ''
        };
        state.friends.push(friend);
        await Store.putOne('friends', friend);
        toast(`Friend request from ${friend.displayName}`);
      } else if (friend.status === 'PENDING_OUTGOING') {
        friend.status = 'ACCEPTED';
        await Store.putOne('friends', friend);
        await sendRelayEnvelope(friend.id, buildEnvelope('FRIEND_ACCEPT', { targetPeerId: friend.id }));
      }
      render();
      break;
    }
    case 'FRIEND_ACCEPT': {
      if (!friend) {
        friend = {
          id: env.senderId,
          handle: env.senderHandle || '@friend',
          displayName: env.senderName || 'DayPulse User',
          status: 'ACCEPTED',
          vipStatus: 'NONE',
          publicKeyBase64: env.senderPublicKey || ''
        };
        state.friends.push(friend);
      } else {
        friend.status = 'ACCEPTED';
        if (env.senderPublicKey) friend.publicKeyBase64 = env.senderPublicKey;
      }
      await Store.putOne('friends', friend);
      toast(`${friend.displayName} accepted your friend request!`);
      render();
      break;
    }
    case 'VIP_REQUEST': {
      if (friend && friend.status === 'ACCEPTED') {
        friend.vipStatus = friend.vipStatus === 'PENDING_OUTGOING' ? 'VIP' : 'PENDING_INCOMING';
        await Store.putOne('friends', friend);
        if (friend.vipStatus === 'VIP') {
          await sendRelayEnvelope(friend.id, buildEnvelope('VIP_ACCEPT', { targetPeerId: friend.id }));
        }
        toast(`★ VIP request from ${friend.displayName}`);
        render();
      }
      break;
    }
    case 'VIP_ACCEPT': {
      if (friend) {
        friend.vipStatus = 'VIP';
        await Store.putOne('friends', friend);
        toast(`★ ${friend.displayName} is now your VIP Partner!`);
        render();
      }
      break;
    }
    case 'VIP_REVOKE':
    case 'VIP_DECLINE': {
      if (friend) {
        friend.vipStatus = 'NONE';
        await Store.putOne('friends', friend);
        render();
      }
      break;
    }
    case 'CHAT_MESSAGE': {
      if (!friend) {
        friend = {
          id: env.senderId,
          handle: env.senderHandle || '@friend',
          displayName: env.senderName || 'Friend',
          status: 'ACCEPTED',
          vipStatus: 'NONE',
          publicKeyBase64: env.senderPublicKey || ''
        };
        state.friends.push(friend);
        await Store.putOne('friends', friend);
      }
      if (state.messages.some((m) => m.id === env.messageId)) return;

      let bodyText = env.bodyText;
      let payloadJson = env.payloadJson;
      if (env.isEncrypted) {
        const key = await sharedKeyFor(env.senderId, env.senderPublicKey);
        const plain = key ? await Crypto.decryptText(env.bodyText, key, `${env.messageId}|${env.senderId}`) : null;
        const inner = plain ? Proto.decodeInnerChatPayload(plain) : null;
        if (!inner) return;
        bodyText = inner.bodyText;
        payloadJson = inner.payloadJson;
      }

      let actionState = 'NONE';
      if (friend.vipStatus === 'VIP') {
        if (env.chatType === 'SHARED_TASK') {
          await importSharedTaskJson(payloadJson);
          actionState = 'AUTO_ADDED';
        } else if (env.chatType === 'FRIEND_REMINDER') {
          await importFriendReminderJson(payloadJson, friend.displayName);
          actionState = 'AUTO_ADDED';
        }
      }

      const isOpen = state.activeOverlay?.type === 'chat' && state.activeOverlay.peerId === env.senderId;
      const msg = {
        id: env.messageId || crypto.randomUUID(),
        peerId: env.senderId,
        senderId: env.senderId,
        direction: 'INCOMING',
        messageType: env.chatType,
        bodyText,
        payloadJson,
        deliveryStatus: 'DELIVERED',
        actionState,
        isRead: isOpen,
        editedAtEpochMs: 0,
        createdAtEpochMs: env.timestampEpochMs
      };
      state.messages.push(msg);
      await Store.putOne('messages', msg);
      if (isOpen && readReceiptsEnabled()) {
        sendRelayEnvelope(env.senderId, buildEnvelope('READ_RECEIPT', {
          messageId: msg.id,
          targetPeerId: env.senderId,
          bodyText: String(Date.now()),
          payloadJson: ''
        })).catch(() => {});
      } else if (!isOpen) {
        sendRelayEnvelope(env.senderId, buildEnvelope('DELIVERY_RECEIPT', {
          messageId: msg.id,
          targetPeerId: env.senderId
        })).catch(() => {});
        if (isAppLockActive() || isChatLocked(friend.id)) {
          toast('🔒 Locked chat • New encrypted message');
        } else {
          toast(`${friend.displayName}: ${bodyText.slice(0, 60)}`);
        }
      }
      render();
      break;
    }
    case 'CHAT_EDIT': {
      let raw = env.payloadJson;
      if (env.isEncrypted) {
        const key = await sharedKeyFor(env.senderId, env.senderPublicKey);
        const targetIdHint = env.messageId.replace(/^edit_/, '').split('_').slice(0, -1).join('_');
        raw = key ? await Crypto.decryptText(env.bodyText, key, `edit|${targetIdHint}|${env.senderId}`) : null;
      }
      const edit = raw ? Proto.decodeChatEdit(raw) : null;
      if (!edit) return;
      const msg = state.messages.find((m) => m.id === edit.targetMessageId && m.senderId === env.senderId);
      if (msg) {
        msg.bodyText = edit.newBodyText;
        msg.editedAtEpochMs = edit.editedAtEpochMs;
        await Store.putOne('messages', msg);
        render();
      }
      break;
    }
    case 'MEDIA_TRANSFER':
    case 'GROUP_MEDIA_TRANSFER': {
      if (!item.mediaId) return;
      const key = await sharedKeyFor(env.senderId, env.senderPublicKey);
      let metaJson = env.payloadJson;
      let bodyLabel = env.bodyText;
      if (env.isEncrypted) {
        if (!key) return;
        const aad = `${env.messageId}|${env.senderId}`;
        // Primary canonical format (Android & updated Web App): encrypted SharedMediaPayload in outerMeta.caption
        const outerMeta = Proto.decodeSharedMedia(env.payloadJson);
        let decryptedMeta = null;
        if (outerMeta && outerMeta.caption) {
          decryptedMeta = await Crypto.decryptText(outerMeta.caption, key, aad);
        }
        if (decryptedMeta) {
          metaJson = decryptedMeta;
        } else if (env.bodyText) {
          // Backward-compatible fallback for older cached Web App tabs using encrypted InnerChatPayload in bodyText
          const plain = await Crypto.decryptText(env.bodyText, key, aad);
          const inner = plain ? Proto.decodeInnerChatPayload(plain) : null;
          if (!inner) return;
          bodyLabel = inner.bodyText;
          metaJson = inner.payloadJson;
        } else {
          return;
        }
      }
      const mediaResp = await apiFetch(`/api/media/${encodeURIComponent(item.mediaId)}`);
      if (!mediaResp.ok) return;
      const encBytes = new Uint8Array(await mediaResp.arrayBuffer());
      const plainBytes = (env.isEncrypted && key) ? await Crypto.decryptStreamBytes(encBytes, key) : encBytes;
      if (!plainBytes) return;

      const meta = Proto.decodeSharedMedia(metaJson) || { fileName: 'attachment', mimeType: 'application/octet-stream', fileSizeBytes: plainBytes.length };
      meta.mimeType = inferMimeType(meta.fileName, meta.mimeType);
      if (!bodyLabel) {
        bodyLabel = env.chatType === 'SHARED_IMAGE' ? `Photo: ${meta.fileName}`
          : env.chatType === 'SHARED_VIDEO' ? `Video: ${meta.fileName}`
            : env.chatType === 'SHARED_VOICE_NOTE' ? `Voice Note (${Math.round((meta.durationMs || 0) / 1000)}s)`
              : `File: ${meta.fileName}`;
      }
      const blob = new Blob([plainBytes], { type: meta.mimeType });
      await Store.saveMediaBlob(env.messageId, blob, meta.mimeType);
      state.blobUrls[env.messageId] = URL.createObjectURL(blob);

      if (env.envelopeType === 'GROUP_MEDIA_TRANSFER') {
        const groupId = env.targetPeerId;
        if (state.groupMessages.some((m) => m.id === env.messageId)) return;
        const gm = {
          id: env.messageId,
          groupId,
          senderId: env.senderId,
          senderName: env.senderName || friend?.displayName || 'Member',
          direction: 'INCOMING',
          messageType: env.chatType,
          bodyText: bodyLabel || meta.fileName,
          payloadJson: Proto.encodeSharedMedia(meta),
          isRead: state.activeOverlay?.type === 'group' && state.activeOverlay.groupId === groupId,
          editedAtEpochMs: 0,
          createdAtEpochMs: env.timestampEpochMs
        };
        state.groupMessages.push(gm);
        await Store.putOne('groupMessages', gm);
      } else {
        if (state.messages.some((m) => m.id === env.messageId)) return;
        const msg = {
          id: env.messageId,
          peerId: env.senderId,
          senderId: env.senderId,
          direction: 'INCOMING',
          messageType: env.chatType,
          bodyText: bodyLabel || meta.fileName,
          payloadJson: Proto.encodeSharedMedia(meta),
          actionState: 'NONE',
          isRead: state.activeOverlay?.type === 'chat' && state.activeOverlay.peerId === env.senderId,
          editedAtEpochMs: 0,
          createdAtEpochMs: env.timestampEpochMs
        };
        state.messages.push(msg);
        await Store.putOne('messages', msg);
      }
      toast(`Received ${meta.fileName}`);
      render();
      break;
    }
    case 'GROUP_META': {
      let raw = env.bodyText;
      if (env.isEncrypted) {
        const key = await sharedKeyFor(env.senderId, env.senderPublicKey);
        raw = key ? await Crypto.decryptText(env.bodyText, key, `${env.messageId}|${env.senderId}`) : null;
      }
      const meta = raw ? Proto.decodeGroupMeta(raw) : null;
      if (!meta) return;
      let grp = state.groups.find((g) => g.id === meta.groupId);
      if (!grp) {
        grp = {
          id: meta.groupId,
          name: meta.name,
          creatorId: meta.creatorId,
          members: meta.members,
          tripPlanJson: '',
          updatedAtEpochMs: env.timestampEpochMs
        };
        state.groups.unshift(grp);
        toast(`Added to group "${meta.name}"`);
      } else {
        grp.name = meta.name;
        grp.members = meta.members;
        grp.updatedAtEpochMs = env.timestampEpochMs;
      }
      await Store.putOne('groups', grp);
      render();
      break;
    }
    case 'GROUP_MESSAGE': {
      let raw = env.bodyText;
      if (env.isEncrypted) {
        const grpHint = state.groups.find((g) => g.id === env.targetPeerId);
        const memberPk = grpHint?.members?.find((m) => m.peerId === env.senderId)?.publicKeyBase64 || '';
        const key = await sharedKeyFor(env.senderId, env.senderPublicKey || memberPk);
        raw = key ? await Crypto.decryptText(env.bodyText, key, `${env.messageId}|${env.senderId}`) : null;
      }
      const inner = raw ? Proto.decodeGroupMessageInner(raw) : null;
      if (!inner) return;
      let grp = state.groups.find((g) => g.id === inner.groupId);
      if (!grp) {
        grp = {
          id: inner.groupId,
          name: inner.groupName,
          creatorId: env.senderId,
          members: Proto.decodeGroupMembers(inner.membersJson),
          tripPlanJson: '',
          updatedAtEpochMs: env.timestampEpochMs
        };
        state.groups.unshift(grp);
      } else {
        const parsedMembers = Proto.decodeGroupMembers(inner.membersJson);
        if (parsedMembers.length) grp.members = parsedMembers;
        grp.updatedAtEpochMs = env.timestampEpochMs;
      }
      if (env.chatType === 'SHARED_TRIP' && inner.payloadJson) {
        grp.tripPlanJson = inner.payloadJson;
      }
      await Store.putOne('groups', grp);

      if (!state.groupMessages.some((m) => m.id === env.messageId)) {
        const isOpen = state.activeOverlay?.type === 'group' && state.activeOverlay.groupId === inner.groupId;
        const gm = {
          id: env.messageId || crypto.randomUUID(),
          groupId: inner.groupId,
          senderId: env.senderId,
          senderName: env.senderName || friend?.displayName || 'Member',
          direction: 'INCOMING',
          messageType: env.chatType,
          bodyText: inner.bodyText,
          payloadJson: inner.payloadJson,
          actionState: 'NONE',
          isRead: isOpen,
          editedAtEpochMs: 0,
          createdAtEpochMs: env.timestampEpochMs
        };
        state.groupMessages.push(gm);
        await Store.putOne('groupMessages', gm);
        if (!isOpen) toast(`${grp.name} • ${gm.senderName}: ${gm.bodyText.slice(0, 50)}`);
      }
      render();
      break;
    }
    case 'GROUP_MESSAGE_EDIT': {
      let raw = env.payloadJson;
      if (env.isEncrypted) {
        const key = await sharedKeyFor(env.senderId, env.senderPublicKey);
        const hint = env.messageId.replace(/^gedit_/, '').split('_').slice(0, -1).join('_');
        raw = key ? await Crypto.decryptText(env.bodyText, key, `gedit|${hint}|${env.senderId}`) : null;
      }
      const edit = raw ? Proto.decodeChatEdit(raw) : null;
      if (!edit) return;
      const gm = state.groupMessages.find((m) => m.id === edit.targetMessageId && m.senderId === env.senderId);
      if (gm) {
        gm.bodyText = edit.newBodyText;
        gm.editedAtEpochMs = edit.editedAtEpochMs;
        await Store.putOne('groupMessages', gm);
        render();
      }
      break;
    }
    case 'GROUP_TRIP_UPDATE': {
      let raw = env.payloadJson;
      if (env.isEncrypted) {
        const key = await sharedKeyFor(env.senderId, env.senderPublicKey);
        if (key) {
          for (const g of state.groups) {
            const dec = await Crypto.decryptText(env.bodyText, key, `trip|${g.id}|${env.senderId}`);
            if (dec) { raw = dec; break; }
          }
        }
      }
      const trip = raw ? Proto.decodeTripPlan(raw) : null;
      if (!trip) return;
      const grp = state.groups.find((g) => g.id === trip.groupId);
      if (grp) {
        grp.tripPlanJson = Proto.encodeTripPlan(trip);
        grp.updatedAtEpochMs = trip.updatedAtEpochMs;
        await Store.putOne('groups', grp);
        toast(`🗺️ ${env.senderName || 'Member'} updated "${trip.tripTitle}"`);
        render();
      }
      break;
    }
    case 'LIVE_LOCATION_UPDATE': {
      let raw = env.payloadJson;
      if (env.isEncrypted) {
        const key = await sharedKeyFor(env.senderId, env.senderPublicKey);
        const hint = env.messageId.replace(/^locupd_/, '').split('_').slice(0, -1).join('_');
        raw = key ? await Crypto.decryptText(env.bodyText, key, `locupd|${hint}|${env.senderId}`) : null;
      }
      const upd = raw ? Proto.decodeLiveLocationUpdate(raw) : null;
      if (!upd) return;
      const list = upd.groupId ? state.groupMessages : state.messages;
      const storeName = upd.groupId ? 'groupMessages' : 'messages';
      const msg = list.find((m) => m.id === upd.targetMessageId && m.senderId === env.senderId);
      if (msg) {
        const oldLoc = Proto.decodeSharedLocation(msg.payloadJson) || { label: 'Live Location', isLive: true };
        const nextLoc = {
          ...oldLoc,
          latitude: upd.latitude,
          longitude: upd.longitude,
          lastUpdatedEpochMs: upd.updatedAtEpochMs,
          isStopped: upd.isStopped,
          expiresAtEpochMs: upd.isStopped ? upd.updatedAtEpochMs : oldLoc.expiresAtEpochMs
        };
        msg.payloadJson = Proto.encodeSharedLocation(nextLoc);
        msg.bodyText = upd.isStopped
          ? `📍 ${nextLoc.label || 'Live Location'} (Live sharing ended)`
          : `🔴 Live Location: ${nextLoc.label || 'Live Location'} (${Proto.formatCoordinates(upd.latitude, upd.longitude)})`;
        await Store.putOne(storeName, msg);
        render();
      }
      break;
    }
    case 'DELIVERY_RECEIPT': {
      const targetMid = env.messageId || '';
      const targetGid = (env.payloadJson || '').trim();
      const list = targetGid ? state.groupMessages : state.messages;
      const storeName = targetGid ? 'groupMessages' : 'messages';
      const msg = list.find((m) => m.id === targetMid && m.direction === 'OUTGOING');
      if (msg && msg.deliveryStatus !== 'READ') {
        msg.deliveryStatus = 'DELIVERED';
        await Store.putOne(storeName, msg);
        render();
      }
      break;
    }
    case 'READ_RECEIPT': {
      // Reciprocal privacy: only record Read ticks if I also have Read Receipts enabled
      if (!readReceiptsEnabled()) break;
      const upToMs = Number(env.bodyText || env.timestampEpochMs || Date.now());
      const targetGid = (env.payloadJson || '').trim();
      let changed = false;
      if (targetGid) {
        for (const m of state.groupMessages) {
          if (m.groupId === targetGid && m.direction === 'OUTGOING' && m.createdAtEpochMs <= upToMs && m.deliveryStatus !== 'READ') {
            m.deliveryStatus = 'READ';
            await Store.putOne('groupMessages', m);
            changed = true;
          }
        }
      } else {
        for (const m of state.messages) {
          if (m.peerId === env.senderId && m.direction === 'OUTGOING' && (m.createdAtEpochMs <= upToMs || (env.messageId && m.id === env.messageId)) && m.deliveryStatus !== 'READ') {
            m.deliveryStatus = 'READ';
            await Store.putOne('messages', m);
            changed = true;
          }
        }
      }
      if (changed) render();
      break;
    }
    case 'PRIVACY_PREF': {
      const friend = state.friends.find((f) => f.id === env.senderId);
      if (friend) {
        friend.peerShareLastSeen = String(env.bodyText || '1').trim() !== '0';
        await Store.putOne('friends', friend);
        if (state.presenceByPeer[friend.id]) {
          state.presenceByPeer[friend.id].shareLastSeen = friend.peerShareLastSeen;
          if (!friend.peerShareLastSeen) state.presenceByPeer[friend.id].lastSeenMs = 0;
        }
        render();
      }
      break;
    }
  }
}

// --- Outgoing E2EE Messaging Actions ---

async function send1to1Message(peerId, chatType, bodyText, payloadJson = '') {
  const acc = state.settings.account;
  const msgId = crypto.randomUUID();
  const msg = {
    id: msgId,
    peerId,
    senderId: acc.userId,
    direction: 'OUTGOING',
    messageType: chatType,
    bodyText,
    payloadJson,
    deliveryStatus: 'PENDING',
    actionState: 'NONE',
    isRead: true,
    editedAtEpochMs: 0,
    createdAtEpochMs: Date.now()
  };
  state.messages.push(msg);
  await Store.putOne('messages', msg);
  render();

  const key = await sharedKeyFor(peerId);
  let wireBody = bodyText;
  let wirePayload = payloadJson;
  let isEncrypted = false;
  if (key) {
    const inner = Proto.encodeInnerChatPayload(bodyText, payloadJson);
    wireBody = await Crypto.encryptText(inner, key, `${msgId}|${acc.userId}`);
    wirePayload = '';
    isEncrypted = true;
  }
  const env = buildEnvelope('CHAT_MESSAGE', {
    messageId: msgId,
    targetPeerId: peerId,
    chatType,
    bodyText: wireBody,
    payloadJson: wirePayload,
    isEncrypted
  });
  const res = await sendRelayEnvelope(peerId, env);
  if (res.ok && msg.deliveryStatus !== 'READ') {
    msg.deliveryStatus = res.deliveredLive ? 'DELIVERED' : 'SENT';
    await Store.putOne('messages', msg);
    render();
  }
  return msgId;
}

async function sendGroupMessage(groupId, chatType, bodyText, payloadJson = '') {
  const acc = state.settings.account;
  const grp = state.groups.find((g) => g.id === groupId);
  if (!grp) return '';
  const msgId = crypto.randomUUID();
  const gm = {
    id: msgId,
    groupId,
    senderId: acc.userId,
    senderName: acc.displayName,
    direction: 'OUTGOING',
    messageType: chatType,
    bodyText,
    payloadJson,
    deliveryStatus: 'PENDING',
    actionState: 'NONE',
    isRead: true,
    editedAtEpochMs: 0,
    createdAtEpochMs: Date.now()
  };
  state.groupMessages.push(gm);
  await Store.putOne('groupMessages', gm);
  grp.updatedAtEpochMs = Date.now();
  await Store.putOne('groups', grp);
  render();

  const innerJson = Proto.encodeGroupMessageInner({
    groupId: grp.id,
    groupName: grp.name,
    bodyText,
    payloadJson,
    membersJson: Proto.encodeGroupMembers(grp.members)
  });

  const others = (grp.members || []).filter((m) => m.peerId !== acc.userId);
  let deliveredCount = 0;
  let okCount = 0;
  await Promise.all(others.map(async (m) => {
    const key = await sharedKeyFor(m.peerId, m.publicKeyBase64);
    let wireBody = innerJson;
    let isEncrypted = false;
    if (key) {
      wireBody = await Crypto.encryptText(innerJson, key, `${msgId}|${acc.userId}`);
      isEncrypted = true;
    }
    const env = buildEnvelope('GROUP_MESSAGE', {
      messageId: msgId,
      targetPeerId: grp.id,
      chatType,
      bodyText: wireBody,
      payloadJson: '',
      isEncrypted
    });
    const r = await sendRelayEnvelope(m.peerId, env);
    if (r.ok) okCount++;
    if (r.deliveredLive) deliveredCount++;
  }));
  if (okCount > 0 && gm.deliveryStatus !== 'READ') {
    gm.deliveryStatus = (deliveredCount === others.length && others.length > 0) ? 'DELIVERED' : 'SENT';
    await Store.putOne('groupMessages', gm);
    render();
  }
  return msgId;
}

async function editSentMessage(targetId, isGroup, messageId, newText) {
  const acc = state.settings.account;
  const clean = newText.trim();
  if (!clean) return;
  const list = isGroup ? state.groupMessages : state.messages;
  const storeName = isGroup ? 'groupMessages' : 'messages';
  const msg = list.find((m) => m.id === messageId);
  if (!msg || Date.now() - msg.createdAtEpochMs > Proto.EDIT_WINDOW_MS) {
    toast('5-minute edit window expired');
    return;
  }
  const now = Date.now();
  msg.bodyText = clean;
  msg.editedAtEpochMs = now;
  await Store.putOne(storeName, msg);
  render();

  const editJson = Proto.encodeChatEdit({ targetMessageId: messageId, newBodyText: clean, editedAtEpochMs: now, groupId: isGroup ? targetId : '' });
  if (isGroup) {
    const grp = state.groups.find((g) => g.id === targetId);
    const others = (grp?.members || []).filter((m) => m.peerId !== acc.userId);
    for (const m of others) {
      const key = await sharedKeyFor(m.peerId, m.publicKeyBase64);
      const env = buildEnvelope('GROUP_MESSAGE_EDIT', {
        messageId: `gedit_${messageId}_${now}`,
        targetPeerId: m.peerId,
        bodyText: key ? await Crypto.encryptText(editJson, key, `gedit|${messageId}|${acc.userId}`) : '',
        payloadJson: key ? '' : editJson,
        isEncrypted: Boolean(key)
      });
      await sendRelayEnvelope(m.peerId, env);
    }
  } else {
    const key = await sharedKeyFor(targetId);
    const env = buildEnvelope('CHAT_EDIT', {
      messageId: `edit_${messageId}_${now}`,
      targetPeerId: targetId,
      bodyText: key ? await Crypto.encryptText(editJson, key, `edit|${messageId}|${acc.userId}`) : '',
      payloadJson: key ? '' : editJson,
      isEncrypted: Boolean(key)
    });
    await sendRelayEnvelope(targetId, env);
  }
  toast('Message edited & synced');
}

function inferMimeType(fileName, rawMime) {
  const clean = String(rawMime || '').trim();
  if (clean && clean !== 'application/octet-stream') return clean;
  const ext = String(fileName || '').toLowerCase().split('.').pop();
  const map = {
    pdf: 'application/pdf',
    png: 'image/png',
    jpg: 'image/jpeg',
    jpeg: 'image/jpeg',
    gif: 'image/gif',
    webp: 'image/webp',
    heic: 'image/heic',
    mp4: 'video/mp4',
    mov: 'video/quicktime',
    webm: 'video/webm',
    mp3: 'audio/mpeg',
    m4a: 'audio/mp4',
    wav: 'audio/wav',
    ogg: 'audio/ogg',
    doc: 'application/msword',
    docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
    xls: 'application/vnd.ms-excel',
    xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    ppt: 'application/vnd.ms-powerpoint',
    pptx: 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
    txt: 'text/plain',
    csv: 'text/csv',
    json: 'application/json',
    zip: 'application/zip'
  };
  return map[ext] || clean || 'application/octet-stream';
}

const BUILT_IN_STICKERS = [
  { id: 'haha', emoji: '😂', label: 'HAHA!', a: '#FFD43B', b: '#FF922B' },
  { id: 'love', emoji: '❤️', label: 'LOVE', a: '#FF6B6B', b: '#E64980' },
  { id: 'fire', emoji: '🔥', label: 'FIRE', a: '#FF922B', b: '#FA5252' },
  { id: 'party', emoji: '🎉', label: 'PARTY', a: '#7950F2', b: '#EC4899' },
  { id: 'nice', emoji: '👍', label: 'NICE!', a: '#3B5BDB', b: '#228BE6' },
  { id: 'yay', emoji: '🙌', label: 'YAY!', a: '#12B886', b: '#0CA678' },
  { id: 'adore', emoji: '😍', label: 'ADORE', a: '#F06595', b: '#FF6B6B' },
  { id: 'celebrate', emoji: '🥳', label: 'WOO!', a: '#9C36B5', b: '#F783AC' },
  { id: 'mindblown', emoji: '🤯', label: 'WHOA!', a: '#FA5252', b: '#F59F00' },
  { id: 'cool', emoji: '😎', label: 'COOL', a: '#1C7ED6', b: '#15AABF' },
  { id: 'please', emoji: '🥺', label: 'PLS?', a: '#748FFC', b: '#9775FA' },
  { id: 'thanks', emoji: '🙏', label: 'THANKS', a: '#20C997', b: '#38D9A9' },
  { id: 'hundred', emoji: '💯', label: '100%', a: '#E03131', b: '#FF6B6B' },
  { id: 'rocket', emoji: '🚀', label: "LET'S GO", a: '#4C6EF5', b: '#7950F2' },
  { id: 'coffee', emoji: '☕', label: 'COFFEE', a: '#B08968', b: '#7F5539' },
  { id: 'hearthands', emoji: '🫶', label: 'THANK U', a: '#F783AC', b: '#FF8787' },
  { id: 'sparkle', emoji: '✨', label: 'MAGIC', a: '#FAB005', b: '#9775FA' },
  { id: 'sleepy', emoji: '😴', label: 'ZZZ', a: '#5C7CFA', b: '#364FC7' },
  { id: 'hmm', emoji: '🤔', label: 'HMM...', a: '#F59F00', b: '#E67700' },
  { id: 'strong', emoji: '💪', label: 'GOT THIS', a: '#0CA678', b: '#2B8A3E' },
  { id: 'bravo', emoji: '👏', label: 'BRAVO', a: '#228BE6', b: '#12B886' },
  { id: 'star', emoji: '🌟', label: 'STAR', a: '#FFD43B', b: '#F59F00' },
  { id: 'pizza', emoji: '🍕', label: 'PIZZA?', a: '#FF922B', b: '#E8590C' },
  { id: 'winner', emoji: '🏆', label: 'WINNER', a: '#FAB005', b: '#D9480F' }
];

function isStandaloneGifOrStickerUrl(rawText) {
  const t = String(rawText || '').trim();
  if (!t || /\s/.test(t) || !/^https?:\/\//i.test(t)) return false;
  try {
    const u = new URL(t);
    const host = u.hostname.toLowerCase();
    const path = u.pathname.toLowerCase();
    if (path.endsWith('.gif') || path.endsWith('.webp')) return true;
    if (host === 'tenor.com' || host.endsWith('.tenor.com')
      || host === 'giphy.com' || host.endsWith('.giphy.com')
      || host === 'gph.is') return true;
    return false;
  } catch {
    return false;
  }
}

async function renderBuiltInStickerPngFile(sticker) {
  const size = 384;
  const canvas = document.createElement('canvas');
  canvas.width = size;
  canvas.height = size;
  const ctx = canvas.getContext('2d');
  const cx = size / 2;
  const cy = size * 0.44;
  const r = size * 0.36;

  // White die-cut backing
  ctx.save();
  ctx.shadowColor = 'rgba(15,23,42,0.32)';
  ctx.shadowBlur = 16;
  ctx.shadowOffsetY = 6;
  ctx.fillStyle = '#ffffff';
  ctx.beginPath();
  ctx.arc(cx, cy, r + 12, 0, Math.PI * 2);
  ctx.fill();
  ctx.restore();

  // Gradient circle
  const grad = ctx.createLinearGradient(cx - r, cy - r, cx + r, cy + r);
  grad.addColorStop(0, sticker.a);
  grad.addColorStop(1, sticker.b);
  ctx.fillStyle = grad;
  ctx.beginPath();
  ctx.arc(cx, cy, r, 0, Math.PI * 2);
  ctx.fill();

  // Emoji
  ctx.font = '156px "Apple Color Emoji","Segoe UI Emoji","Noto Color Emoji",sans-serif';
  ctx.textAlign = 'center';
  ctx.textBaseline = 'middle';
  ctx.fillText(sticker.emoji, cx, cy + 6);

  // Label pill ribbon
  const pw = size * 0.66;
  const ph = 64;
  const px = cx - pw / 2;
  const py = size - ph - 18;
  const drawRoundRect = (x, y, w, h, rad) => {
    ctx.beginPath();
    ctx.moveTo(x + rad, y);
    ctx.arcTo(x + w, y, x + w, y + h, rad);
    ctx.arcTo(x + w, y + h, x, y + h, rad);
    ctx.arcTo(x, y + h, x, y, rad);
    ctx.arcTo(x, y, x + w, y, rad);
    ctx.closePath();
  };
  ctx.save();
  ctx.shadowColor = 'rgba(15,23,42,0.28)';
  ctx.shadowBlur = 10;
  ctx.shadowOffsetY = 4;
  ctx.fillStyle = '#ffffff';
  drawRoundRect(px - 6, py - 6, pw + 12, ph + 12, 38);
  ctx.fill();
  ctx.restore();

  ctx.fillStyle = '#0f172a';
  drawRoundRect(px, py, pw, ph, 32);
  ctx.fill();

  ctx.fillStyle = '#ffffff';
  ctx.font = '800 34px system-ui,-apple-system,Segoe UI,sans-serif';
  ctx.textAlign = 'center';
  ctx.textBaseline = 'middle';
  ctx.fillText(sticker.label, cx, py + ph / 2 + 1);

  const blob = await new Promise((resolve) => canvas.toBlob(resolve, 'image/png'));
  if (!blob) return null;
  return new File([blob], `sticker_${sticker.id}.png`, { type: 'image/png' });
}

async function fetchGifUrlAsFile(rawUrl) {
  try {
    const resp = await apiFetch(`/api/gif-fetch?url=${encodeURIComponent(rawUrl)}`);
    if (!resp.ok) return null;
    const blob = await resp.blob();
    if (!blob || blob.size <= 0) return null;
    const mime = blob.type || resp.headers.get('Content-Type') || 'image/gif';
    const fname = resp.headers.get('X-DayPulse-Filename') || `gif_${Date.now()}.${mime.includes('webp') ? 'webp' : 'gif'}`;
    return new File([blob], fname, { type: mime });
  } catch {
    return null;
  }
}

async function sendEncryptedMediaFile(targetId, isGroup, file, chatTypeOverride = null, durationMs = 0, isSticker = false) {
  const acc = state.settings.account;
  const msgId = crypto.randomUUID();
  const mime = inferMimeType(file.name, file.type);
  const chatType = chatTypeOverride || (
    mime.startsWith('image/') ? 'SHARED_IMAGE'
      : mime.startsWith('video/') ? 'SHARED_VIDEO'
        : mime.startsWith('audio/') ? 'SHARED_VOICE_NOTE'
          : 'SHARED_FILE'
  );
  const effectiveSticker = Boolean(isSticker)
    || mime === 'image/webp'
    || String(file.name || '').toLowerCase().startsWith('sticker_');
  const meta = {
    fileName: file.name || `media_${Date.now()}`,
    mimeType: mime,
    fileSizeBytes: file.size,
    localPath: '',
    thumbnailPath: '',
    durationMs,
    caption: effectiveSticker ? 'STICKER' : ''
  };
  const bodyLabel = chatType === 'SHARED_IMAGE'
    ? (effectiveSticker ? 'Sticker' : (mime === 'image/gif' || meta.fileName.toLowerCase().endsWith('.gif') ? `GIF: ${meta.fileName}` : `Photo: ${meta.fileName}`))
    : chatType === 'SHARED_VIDEO' ? `Video: ${meta.fileName}`
      : chatType === 'SHARED_VOICE_NOTE' ? `Voice Note (${Math.round(durationMs / 1000)}s)`
        : `File: ${meta.fileName}`;

  const plainBytes = new Uint8Array(await file.arrayBuffer());
  await Store.saveMediaBlob(msgId, new Blob([plainBytes], { type: mime }), mime);
  state.blobUrls[msgId] = URL.createObjectURL(new Blob([plainBytes], { type: mime }));

  const metaJson = Proto.encodeSharedMedia(meta);
  if (isGroup) {
    const gm = {
      id: msgId, groupId: targetId, senderId: acc.userId, senderName: acc.displayName,
      direction: 'OUTGOING', messageType: chatType, bodyText: bodyLabel, payloadJson: metaJson,
      isRead: true, editedAtEpochMs: 0, createdAtEpochMs: Date.now()
    };
    state.groupMessages.push(gm);
    await Store.putOne('groupMessages', gm);
  } else {
    const msg = {
      id: msgId, peerId: targetId, senderId: acc.userId,
      direction: 'OUTGOING', messageType: chatType, bodyText: bodyLabel, payloadJson: metaJson,
      actionState: 'NONE', isRead: true, editedAtEpochMs: 0, createdAtEpochMs: Date.now()
    };
    state.messages.push(msg);
    await Store.putOne('messages', msg);
  }
  render();
  toast('Encrypting & uploading...');

  const recipients = isGroup
    ? (state.groups.find((g) => g.id === targetId)?.members || []).filter((m) => m.peerId !== acc.userId)
    : [{ peerId: targetId, publicKeyBase64: '' }];

  for (const r of recipients) {
    const key = await sharedKeyFor(r.peerId, r.publicKeyBase64);
    const wireBytes = key ? await Crypto.encryptStreamBytes(plainBytes, key) : plainBytes;
    const mediaId = `${msgId.replace(/[^a-zA-Z0-9]/g, '').slice(0, 16)}_${r.peerId.replace(/[^a-zA-Z0-9]/g, '').slice(0, 8)}`;
    const up = await apiFetch(`/api/media/upload?mediaId=${encodeURIComponent(mediaId)}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/octet-stream' },
      body: wireBytes
    });
    if (!up.ok) continue;

    let wireBody = bodyLabel;
    let wirePayload = metaJson;
    if (key) {
      // Match Android's exact canonical MEDIA_TRANSFER format:
      // outer SharedMediaPayload in payloadJson with encrypted real SharedMediaPayload JSON inside caption.
      const encMetaStr = await Crypto.encryptText(metaJson, key, `${msgId}|${acc.userId}`);
      wireBody = '';
      wirePayload = Proto.encodeSharedMedia({
        fileName: 'encrypted.dpe',
        mimeType: 'application/octet-stream',
        fileSizeBytes: wireBytes.length,
        localPath: '',
        thumbnailPath: '',
        durationMs: 0,
        caption: encMetaStr
      });
    }
    const env = buildEnvelope(isGroup ? 'GROUP_MEDIA_TRANSFER' : 'MEDIA_TRANSFER', {
      messageId: msgId,
      targetPeerId: isGroup ? targetId : r.peerId,
      chatType,
      bodyText: wireBody,
      payloadJson: wirePayload,
      isEncrypted: Boolean(key)
    });
    await sendRelayEnvelope(r.peerId, env, mediaId);
  }
  toast(`${meta.fileName} sent E2EE!`);
}

async function saveAndSyncTripPlan(groupId, updatedPlan, shareCardToChat = false) {
  const acc = state.settings.account;
  const grp = state.groups.find((g) => g.id === groupId);
  if (!grp) return;
  const now = Date.now();
  const stamped = { ...updatedPlan, groupId, updatedAtEpochMs: now, updatedByName: acc.displayName };
  const planJson = Proto.encodeTripPlan(stamped);
  grp.tripPlanJson = planJson;
  grp.updatedAtEpochMs = now;
  await Store.putOne('groups', grp);
  render();

  const others = (grp.members || []).filter((m) => m.peerId !== acc.userId);
  for (const m of others) {
    const key = await sharedKeyFor(m.peerId, m.publicKeyBase64);
    const env = buildEnvelope('GROUP_TRIP_UPDATE', {
      messageId: `trip_${groupId.slice(0, 8)}_${now}`,
      targetPeerId: m.peerId,
      bodyText: key ? await Crypto.encryptText(planJson, key, `trip|${groupId}|${acc.userId}`) : '',
      payloadJson: key ? '' : planJson,
      isEncrypted: Boolean(key)
    });
    await sendRelayEnvelope(m.peerId, env);
  }
  if (shareCardToChat) {
    const stopCount = stamped.stops.length;
    const dist = stopCount >= 2 ? ` • ${Proto.formatDistance(Proto.totalTripDistanceKm(stamped.stops))}` : '';
    await sendGroupMessage(groupId, 'SHARED_TRIP', `🗺️ ${stamped.tripTitle} (${stopCount} stops${dist})`, planJson);
    toast('Trip Map shared to group chat!');
  } else {
    toast('Trip Map synced E2EE');
  }
}

// --- Active Live Location Sharing (Web Geolocation API) ---

async function startLiveLocation(targetId, isGroup, label, durationMin, initLat, initLng) {
  stopLiveLocation(targetId, false);
  const now = Date.now();
  const expiresAt = now + durationMin * 60_000;
  const cleanLabel = label.trim() || `Live Location (${durationMin}m)`;
  const loc = {
    latitude: initLat,
    longitude: initLng,
    label: cleanLabel,
    note: `Live for ${durationMin} min`,
    isLive: true,
    expiresAtEpochMs: expiresAt,
    lastUpdatedEpochMs: now,
    isStopped: false
  };
  const body = `🔴 Live Location: ${cleanLabel} (${Proto.formatCoordinates(initLat, initLng)})`;
  const locJson = Proto.encodeSharedLocation(loc);
  const messageId = isGroup
    ? await sendGroupMessage(targetId, 'SHARED_LOCATION', body, locJson)
    : await send1to1Message(targetId, 'SHARED_LOCATION', body, locJson);

  let watchId = null;
  let lastPush = now;
  if ('geolocation' in navigator) {
    watchId = navigator.geolocation.watchPosition(
      (pos) => {
        if (Date.now() - lastPush >= 12_000) {
          lastPush = Date.now();
          broadcastLiveTick(targetId, pos.coords.latitude, pos.coords.longitude, false);
        }
      },
      () => {},
      { enableHighAccuracy: true, maximumAge: 10_000 }
    );
  }
  const timerId = setInterval(() => {
    const cur = state.liveShares[targetId];
    if (!cur) return;
    if (Date.now() >= cur.expiresAt) {
      stopLiveLocation(targetId, true);
    }
  }, 15_000);

  state.liveShares[targetId] = { messageId, targetId, isGroup, label: cleanLabel, expiresAt, watchId, timerId, lat: initLat, lng: initLng };
  toast(`Sharing live location for ${durationMin}m`);
  render();
}

async function stopLiveLocation(targetId, sendStop = true) {
  const cur = state.liveShares[targetId];
  if (!cur) return;
  if (cur.watchId !== null && 'geolocation' in navigator) navigator.geolocation.clearWatch(cur.watchId);
  clearInterval(cur.timerId);
  delete state.liveShares[targetId];
  if (sendStop) {
    await broadcastLiveTick(targetId, cur.lat, cur.lng, true, cur);
    toast('Live location stopped');
  }
  render();
}

async function broadcastLiveTick(targetId, lat, lng, isStopped, shareOverride = null) {
  const acc = state.settings.account;
  const share = shareOverride || state.liveShares[targetId];
  if (!share) return;
  share.lat = lat;
  share.lng = lng;
  const now = Date.now();
  const updLoc = {
    latitude: lat,
    longitude: lng,
    label: share.label,
    note: isStopped ? 'Live sharing ended' : 'Updated live',
    isLive: true,
    expiresAtEpochMs: isStopped ? now : share.expiresAt,
    lastUpdatedEpochMs: now,
    isStopped
  };
  const list = share.isGroup ? state.groupMessages : state.messages;
  const storeName = share.isGroup ? 'groupMessages' : 'messages';
  const msg = list.find((m) => m.id === share.messageId);
  if (msg) {
    msg.payloadJson = Proto.encodeSharedLocation(updLoc);
    msg.bodyText = isStopped ? `📍 ${share.label} (Live sharing ended)` : `🔴 Live Location: ${share.label} (${Proto.formatCoordinates(lat, lng)})`;
    await Store.putOne(storeName, msg);
  }
  const updJson = Proto.encodeLiveLocationUpdate({
    targetMessageId: share.messageId,
    latitude: lat,
    longitude: lng,
    updatedAtEpochMs: now,
    isStopped,
    groupId: share.isGroup ? targetId : ''
  });
  const recipients = share.isGroup
    ? (state.groups.find((g) => g.id === targetId)?.members || []).filter((m) => m.peerId !== acc.userId)
    : [{ peerId: targetId, publicKeyBase64: '' }];

  for (const r of recipients) {
    const key = await sharedKeyFor(r.peerId, r.publicKeyBase64);
    const env = buildEnvelope('LIVE_LOCATION_UPDATE', {
      messageId: `locupd_${share.messageId}_${now}`,
      targetPeerId: r.peerId,
      bodyText: key ? await Crypto.encryptText(updJson, key, `locupd|${share.messageId}|${acc.userId}`) : '',
      payloadJson: key ? '' : updJson,
      isEncrypted: Boolean(key)
    });
    await sendRelayEnvelope(r.peerId, env);
  }
  render();
}

// --- Shared Task / Note / Reminder Importers ---

async function importSharedTaskJson(payloadJson) {
  const t = Proto.decodeSharedTask(payloadJson);
  if (!t) return false;
  const item = { id: crypto.randomUUID(), ...t, createdAt: Date.now() };
  state.tasks.push(item);
  await Store.putOne('tasks', item);
  return true;
}

async function importFriendReminderJson(payloadJson, fromName) {
  const r = Proto.decodeFriendReminder(payloadJson);
  if (!r) return false;
  const item = {
    id: crypto.randomUUID(),
    title: r.title,
    description: r.note ? `${r.note} (from ${fromName})` : `Reminder from ${fromName}`,
    taskType: 'SIMPLE',
    label: r.label || 'Personal',
    scheduledDate: r.date,
    startTimeMinutes: r.reminderTimeMinutes,
    endTimeMinutes: r.reminderTimeMinutes + 15,
    repeatType: r.repeatType || 'NONE',
    createdAt: Date.now()
  };
  state.tasks.push(item);
  await Store.putOne('tasks', item);
  return true;
}

async function importSharedNoteJson(payloadJson) {
  const n = Proto.decodeSharedNote(payloadJson);
  if (!n) return false;
  const item = {
    id: crypto.randomUUID(),
    title: n.title,
    html: esc(n.contentText).replace(/\n/g, '<br/>'),
    contentText: n.contentText,
    label: n.label || 'General',
    isPinned: false,
    updatedAt: Date.now()
  };
  state.notes.unshift(item);
  await Store.putOne('notes', item);
  return true;
}

// --- Place Search Helper (Server Proxy + Local Google Maps Link Parser) ---

async function searchPlacesWeb(query, biasLat, biasLng) {
  const clean = String(query || '').trim();
  if (clean.length < 2) return [];
  const direct = Proto.parseGoogleMapsUrlOrCoords(clean);
  if (direct) {
    const rev = await reverseGeocodeWeb(direct.latitude, direct.longitude);
    if (rev) {
      return [{
        ...direct,
        name: direct.name.includes('Pin') || direct.name.includes('Coordinates') ? rev.name : direct.name,
        address: rev.address || direct.address
      }];
    }
    return [direct];
  }
  const qs = new URLSearchParams({ q: clean });
  if (biasLat != null && biasLng != null) { qs.set('lat', String(biasLat)); qs.set('lon', String(biasLng)); }
  const resp = await apiFetch(`/api/places/search?${qs.toString()}`);
  if (!resp.ok) return [];
  const data = await resp.json();
  if (data.expandedUrl) {
    const parsed = Proto.parseGoogleMapsUrlOrCoords(data.expandedUrl);
    if (parsed) {
      const rev = await reverseGeocodeWeb(parsed.latitude, parsed.longitude);
      return [{
        ...parsed,
        name: parsed.name.includes('Google Maps') && rev ? rev.name : parsed.name,
        address: rev?.address || parsed.address
      }];
    }
  }
  return (data.results || []).map((r) => ({
    name: r.name,
    address: r.address,
    latitude: r.latitude,
    longitude: r.longitude,
    suggestedCategory: Proto.suggestTripCategory(r.hint || `${r.name} ${r.address}`)
  }));
}

async function reverseGeocodeWeb(lat, lng) {
  try {
    const resp = await apiFetch(`/api/places/reverse?lat=${lat}&lon=${lng}`);
    if (!resp.ok) return null;
    const data = await resp.json();
    if (!data.result) return null;
    return {
      ...data.result,
      suggestedCategory: Proto.suggestTripCategory(data.result.hint || data.result.name)
    };
  } catch {
    return null;
  }
}

// --- Image Downscaler for Spot Media & Profile Avatar ---

function compressImageFileToDataUrl(file, maxEdge = 520, quality = 0.78) {
  return new Promise((resolve) => {
    const reader = new FileReader();
    reader.onload = () => {
      const img = new Image();
      img.onload = () => {
        const scale = Math.min(1, maxEdge / Math.max(img.width, img.height));
        const w = Math.max(1, Math.round(img.width * scale));
        const h = Math.max(1, Math.round(img.height * scale));
        const c = document.createElement('canvas');
        c.width = w; c.height = h;
        c.getContext('2d').drawImage(img, 0, 0, w, h);
        resolve(c.toDataURL('image/jpeg', quality));
      };
      img.onerror = () => resolve(null);
      img.src = reader.result;
    };
    reader.onerror = () => resolve(null);
    reader.readAsDataURL(file);
  });
}

// --- Rendering Engine ---

function cleanupMaps() {
  for (const m of state.activeMaps) { try { m.destroy(); } catch {} }
  state.activeMaps = [];
}

function render() {
  cleanupMaps();
  const unreadCount = state.messages.filter((m) => m.direction === 'INCOMING' && !m.isRead).length
    + state.groupMessages.filter((m) => m.direction === 'INCOMING' && !m.isRead).length
    + state.friends.filter((f) => f.status === 'PENDING_INCOMING').length;

  APP_ROOT.innerHTML = `
    <div id="main-screen" style="display:flex;flex-direction:column;height:100%;">
      ${renderTopBar()}
      <div class="content" id="tab-content">${renderActiveTab()}</div>
      ${renderFab()}
      <nav class="bottom-nav">
        <button class="nav-item ${state.tab === 'chat' ? 'active' : ''}" data-tab="chat">
          <span class="nav-icon">💬</span>Chat
          ${unreadCount > 0 ? `<span class="badge-dot">${Math.min(99, unreadCount)}</span>` : ''}
        </button>
        <button class="nav-item ${state.tab === 'calendar' ? 'active' : ''}" data-tab="calendar"><span class="nav-icon">📅</span>Calendar</button>
        <button class="nav-item ${state.tab === 'today' ? 'active' : ''}" data-tab="today"><span class="nav-icon">✅</span>Today</button>
        <button class="nav-item ${state.tab === 'settings' ? 'active' : ''}" data-tab="settings"><span class="nav-icon">⚙️</span>Settings</button>
      </nav>
    </div>
    ${state.activeOverlay ? `<div class="overlay" id="overlay-root"></div>` : ''}
    ${state.appLocked || state.pendingUnlockPeerId ? renderPinLockOverlay() : ''}
  `;

  wireMainEvents();
  if (state.activeOverlay) {
    renderOverlay(document.getElementById('overlay-root'));
  }
  if (state.appLocked || state.pendingUnlockPeerId) {
    wirePinLockEvents();
  }
}

function renderPinLockOverlay() {
  const isMainLock = state.appLocked;
  const targetFriend = !isMainLock && state.pendingUnlockPeerId
    ? state.friends.find((f) => f.id === state.pendingUnlockPeerId)
    : null;
  const title = isMainLock ? 'DayPulse Locked' : `Unlock ${targetFriend?.displayName || 'Chat'}`;
  const subtitle = isMainLock
    ? 'Enter your PIN to unlock DayPulse'
    : 'This conversation is protected with your PIN';
  const dotCount = Math.max(4, Math.min(6, state.lockPinInput.length || 4));
  let dots = '';
  for (let i = 0; i < dotCount; i++) {
    dots += `<span class="lock-dot ${i < state.lockPinInput.length ? 'filled' : ''}"></span>`;
  }
  return `<div class="lock-overlay" id="lock-overlay">
    <div style="text-align:center;">
      <div style="width:62px;height:62px;border-radius:999px;background:color-mix(in srgb,var(--primary) 16%,transparent);color:var(--primary);display:flex;align-items:center;justify-content:center;font-size:28px;margin:0 auto 12px;">🔒</div>
      <div style="font-size:21px;font-weight:800;">${esc(title)}</div>
      <div style="font-size:13px;color:var(--muted);margin-top:4px;">${esc(subtitle)}</div>
      <div class="lock-dots">${dots}</div>
      <div style="font-size:12.5px;min-height:18px;color:${state.lockError ? 'var(--rose)' : 'var(--muted)'};">
        ${esc(state.lockError || '4–6 digit PIN')}
      </div>
    </div>
    <div style="width:100%;max-width:280px;">
      <div class="pin-pad">
        ${['1','2','3','4','5','6','7','8','9'].map((d) => `<button class="pin-key" data-pin-digit="${d}">${d}</button>`).join('')}
        <div></div>
        <button class="pin-key" data-pin-digit="0">0</button>
        <button class="pin-key muted" id="pin-backspace">⌫</button>
      </div>
      <div class="row" style="margin-top:16px;">
        ${!isMainLock ? `<button class="btn btn-ghost grow" id="pin-cancel">Cancel</button>` : ''}
        <button class="btn btn-primary grow" id="pin-submit" ${state.lockPinInput.length < 4 ? 'disabled' : ''}>Unlock</button>
      </div>
    </div>
  </div>`;
}

function wirePinLockEvents() {
  const overlay = APP_ROOT.querySelector('#lock-overlay');
  if (!overlay) return;
  async function tryUnlock(autoCheck = false) {
    const l = state.settings.appLock;
    if (state.lockPinInput.length < 4) {
      if (!autoCheck) { state.lockError = 'Enter your 4–6 digit PIN'; render(); }
      return;
    }
    const ok = await Crypto.verifyPin(state.lockPinInput, l.pinSalt, l.pinHash);
    if (ok) {
      state.lockPinInput = '';
      state.lockError = '';
      if (state.appLocked) {
        state.appLocked = false;
      } else if (state.pendingUnlockPeerId) {
        const pid = state.pendingUnlockPeerId;
        state.pendingUnlockPeerId = null;
        state.activeOverlay = { type: 'chat', peerId: pid };
      }
      render();
    } else if (!autoCheck) {
      state.lockPinInput = '';
      state.lockError = 'Incorrect PIN. Try again.';
      render();
    }
  }
  overlay.querySelectorAll('[data-pin-digit]').forEach((b) => {
    b.onclick = async () => {
      if (state.lockPinInput.length >= 6) return;
      state.lockPinInput += b.dataset.pinDigit;
      state.lockError = '';
      if (state.lockPinInput.length >= 4) {
        const l = state.settings.appLock;
        const ok = await Crypto.verifyPin(state.lockPinInput, l.pinSalt, l.pinHash);
        if (ok) { await tryUnlock(true); return; }
      }
      render();
    };
  });
  overlay.querySelector('#pin-backspace').onclick = () => {
    state.lockPinInput = state.lockPinInput.slice(0, -1);
    state.lockError = '';
    render();
  };
  overlay.querySelector('#pin-submit').onclick = () => tryUnlock(false);
  const cancelBtn = overlay.querySelector('#pin-cancel');
  if (cancelBtn) cancelBtn.onclick = () => {
    state.pendingUnlockPeerId = null;
    state.lockPinInput = '';
    state.lockError = '';
    render();
  };
}

function renderTopBar() {
  const prof = state.settings.profile;
  const avatarHtml = prof.photoDataUrl
    ? `<img src="${prof.photoDataUrl}" alt="avatar" />`
    : esc(initialsOf(prof.name || state.settings.account.displayName || 'DP'));

  if (state.tab === 'calendar') {
    return `<header class="topbar">
      <div><h1>DayPulse</h1><div class="sub">${prof.name ? `Hi, ${esc(prof.name.split(' ')[0])}` : 'Personal Planner & E2EE Hub'}</div></div>
      <div class="row">
        <button class="btn btn-ghost btn-sm" id="btn-notes-lib">📝 Notes (${state.notes.length})</button>
        <div class="avatar" id="btn-edit-avatar" title="Change display photo">${avatarHtml}</div>
      </div>
    </header>`;
  }
  if (state.tab === 'today') {
    return `<header class="topbar">
      <div><h1>Today's Tasks</h1><div class="sub">${new Date().toLocaleDateString([], { weekday: 'long', month: 'short', day: 'numeric' })}</div></div>
      <button class="btn btn-ghost btn-sm" id="btn-toggle-group">${state.groupByLabel ? 'Grouped' : 'List'}</button>
    </header>`;
  }
  if (state.tab === 'chat') {
    const acc = state.settings.account;
    const statusColor = state.sseConnected ? 'var(--emerald)' : 'var(--muted)';
    return `<header class="topbar">
      <div class="row grow">
        <div class="avatar" id="btn-edit-avatar" title="Change display photo">${avatarHtml}</div>
        <div class="grow">
          <h1>DayPulse</h1>
          <div class="sub" id="btn-jump-discover" style="cursor:pointer;">
            ${acc.signedIn
              ? `${esc(acc.handle)} · <span class="status-dot" style="background:${statusColor};"></span> ${state.sseConnected ? 'PC Cloud E2EE' : esc(state.sseNote)}`
              : 'Sign in to chat E2EE with Android &amp; Web'}
          </div>
        </div>
      </div>
      ${acc.signedIn ? `<button class="btn btn-ghost btn-icon" id="btn-open-chat-settings" title="Settings">⚙️</button>` : ''}
    </header>`;
  }
  return `<header class="topbar"><div><h1>Settings</h1><div class="sub">Profile, Themes, Wallpapers &amp; PWA</div></div></header>`;
}

function renderFab() {
  if (state.tab === 'settings') return '';
  return `<div class="fab-wrap">
    ${state.fabOpen ? `
      <button class="fab-action" id="fab-new-note">✏️ New Note</button>
      <button class="fab-action" id="fab-new-task">➕ New Task</button>
    ` : ''}
    <button class="fab-main ${state.fabOpen ? 'open' : ''}" id="fab-toggle">+</button>
  </div>`;
}

// --- TAB 1: CALENDAR ---

function renderActiveTab() {
  if (state.tab === 'calendar') return renderCalendarTab();
  if (state.tab === 'today') return renderTodayTab();
  if (state.tab === 'chat') return renderChatTab();
  return renderSettingsTab();
}

function renderCalendarTab() {
  const first = new Date(state.calYear, state.calMonth, 1);
  const startDow = first.getDay();
  const daysInMonth = new Date(state.calYear, state.calMonth + 1, 0).getDate();
  const monthLabel = first.toLocaleDateString([], { month: 'long', year: 'numeric' });
  const today = Proto.todayIso();

  let cells = '';
  for (let i = 0; i < startDow; i++) cells += `<div class="cal-cell other"></div>`;
  for (let d = 1; d <= daysInMonth; d++) {
    const iso = `${state.calYear}-${String(state.calMonth + 1).padStart(2, '0')}-${String(d).padStart(2, '0')}`;
    const dayTasks = state.tasks.filter((t) => Proto.taskOccursOnDate(t, iso));
    const doneCount = dayTasks.filter((t) => getLogFor(t.id, iso).status === 'COMPLETED').length;
    const activeCount = dayTasks.filter((t) => ['IN_PROGRESS', 'PAUSED'].includes(getLogFor(t.id, iso).status)).length;
    let dotColor = '';
    if (dayTasks.length > 0) {
      if (doneCount === dayTasks.length) dotColor = '#2B8A3E';
      else if (activeCount > 0) dotColor = '#F59F00';
      else dotColor = 'var(--primary)';
    }
    const cls = ['cal-cell', iso === today ? 'today' : '', iso === state.selectedDate ? 'selected' : ''].join(' ');
    cells += `<button class="${cls}" data-cal-date="${iso}">
      <span>${d}</span>
      <span class="cal-dots">${dotColor ? `<span class="cal-dot" style="background:${iso === state.selectedDate ? '#fff' : dotColor}"></span>` : ''}</span>
    </button>`;
  }

  const agenda = state.tasks.filter((t) => Proto.taskOccursOnDate(t, state.selectedDate));
  return `
    <div class="card">
      <div class="between" style="margin-bottom:10px;">
        <button class="btn btn-ghost btn-sm" id="cal-prev">◀</button>
        <strong>${esc(monthLabel)}</strong>
        <div class="row">
          <button class="btn btn-ghost btn-sm" id="cal-today">Today</button>
          <button class="btn btn-ghost btn-sm" id="cal-next">▶</button>
        </div>
      </div>
      <div class="cal-grid">
        ${['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'].map((d) => `<div class="cal-dow">${d}</div>`).join('')}
        ${cells}
      </div>
    </div>

    <div class="between" style="margin:6px 2px 8px;">
      <strong style="font-size:14px;">Schedule for ${esc(state.selectedDate)} (${agenda.length})</strong>
      <button class="btn btn-primary btn-sm" id="cal-add-for-date">+ Add</button>
    </div>
    ${agenda.length === 0 ? `<div class="card" style="text-align:center;color:var(--muted);">No tasks scheduled for this date. Tap <strong>+</strong> to add one.</div>`
      : agenda.map((t) => renderTaskCard(t, state.selectedDate, true)).join('')}
  `;
}

// --- TAB 2: TODAY ---

function renderTodayTab() {
  const today = Proto.todayIso();
  const todayTasks = state.tasks.filter((t) => Proto.taskOccursOnDate(t, today));
  const doneCount = todayTasks.filter((t) => getLogFor(t.id, today).status === 'COMPLETED').length;
  const pct = todayTasks.length ? Math.round((doneCount / todayTasks.length) * 100) : 0;

  const splitTabsHtml = `
    <div class="seg-tabs" style="margin-bottom:12px;">
      <button class="seg-tab ${state.todaySubTab === 'tasks' ? 'active' : ''}" data-today-sub="tasks">
        Today's Tasks ${todayTasks.length > 0 ? `<span class="seg-badge">${todayTasks.length}</span>` : ''}
      </button>
      <button class="seg-tab ${state.todaySubTab === 'notes' ? 'active' : ''}" data-today-sub="notes">
        All Notes ${state.notes.length > 0 ? `<span class="seg-badge">${state.notes.length}</span>` : ''}
      </button>
    </div>
  `;

  if (state.todaySubTab === 'notes') {
    const q = String(state.noteSearchQuery || '').trim().toLowerCase();
    const sortedNotes = [...state.notes].sort((a, b) => {
      if (Boolean(b.isPinned) !== Boolean(a.isPinned)) return b.isPinned ? 1 : -1;
      return (b.updatedAt || b.createdAt || 0) - (a.updatedAt || a.createdAt || 0);
    });
    const noteLabels = Array.from(new Set(sortedNotes.map((n) => n.label || 'General'))).sort();
    const activeNoteLabel = state.noteLabelFilter !== 'ALL' && noteLabels.includes(state.noteLabelFilter)
      ? state.noteLabelFilter : 'ALL';
    const visibleNotes = sortedNotes.filter((n) => {
      const labelOk = activeNoteLabel === 'ALL' || (n.label || 'General') === activeNoteLabel;
      const textOk = !q
        || String(n.title || '').toLowerCase().includes(q)
        || String(n.contentText || '').toLowerCase().includes(q)
        || String(n.label || '').toLowerCase().includes(q);
      return labelOk && textOk;
    });

    return `
      ${splitTabsHtml}
      <div class="between" style="margin:2px 4px 10px;">
        <div>
          <div style="font-size:17px;font-weight:800;">All Saved Notes</div>
          <div style="font-size:12px;color:var(--muted);">${state.notes.length} note${state.notes.length === 1 ? '' : 's'} • Tap any note to view or edit</div>
        </div>
        <button class="btn btn-primary btn-sm" id="btn-today-new-note">+ New Note</button>
      </div>
      ${state.notes.length ? `
        <input class="input" id="today-note-search" placeholder="Search notes by title, text, or label..." value="${esc(state.noteSearchQuery)}" style="margin-bottom:8px;" />
        ${noteLabels.length ? `<div class="h-scroll" style="margin-bottom:10px;">
          <button class="chip ${activeNoteLabel === 'ALL' ? 'active' : ''}" data-note-filter="ALL">All (${state.notes.length})</button>
          ${noteLabels.map((l) => `<button class="chip ${activeNoteLabel === l ? 'active' : ''}" data-note-filter="${esc(l)}">${esc(l)}</button>`).join('')}
        </div>` : ''}
      ` : ''}
      ${visibleNotes.length === 0 ? `
        <div class="card" style="text-align:center;color:var(--muted);padding:24px;">
          ${state.notes.length === 0 ? 'No notes saved yet. Tap <strong>+ New Note</strong> to create a rich-text note.' : 'No matching notes found.'}
        </div>
      ` : visibleNotes.map((n) => `
        <div class="card" style="cursor:pointer;${n.isPinned ? 'border-color:var(--primary);' : ''}" data-today-open-note="${esc(n.id)}">
          <div class="between" style="gap:8px;">
            <strong style="font-size:15px;">${n.isPinned ? '📌 ' : ''}${esc(n.title || 'Untitled Note')}</strong>
            <div class="row" style="gap:4px;">
              <button class="btn btn-ghost btn-sm" style="padding:4px 7px;" data-today-pin-note="${esc(n.id)}" title="${n.isPinned ? 'Unpin' : 'Pin'}">${n.isPinned ? '📌' : '📍'}</button>
              <button class="btn btn-ghost btn-sm" style="padding:4px 7px;color:var(--rose);" data-today-del-note="${esc(n.id)}" title="Delete">🗑</button>
            </div>
          </div>
          ${n.contentText ? `<div style="font-size:13px;color:var(--muted);margin-top:4px;display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;overflow:hidden;">${esc(n.contentText)}</div>` : ''}
          <div class="between" style="margin-top:8px;">
            <span class="chip">${esc(n.label || 'General')}</span>
            <span style="font-size:11px;color:var(--muted);">${new Date(n.updatedAt || n.createdAt || Date.now()).toLocaleDateString([], { month: 'short', day: 'numeric' })}</span>
          </div>
        </div>
      `).join('')}
    `;
  }

  const filtered = state.labelFilter === 'ALL' ? todayTasks : todayTasks.filter((t) => t.label === state.labelFilter);
  const usedLabels = Array.from(new Set(todayTasks.map((t) => t.label || 'General')));

  let listHtml = '';
  if (filtered.length === 0) {
    listHtml = `<div class="card" style="text-align:center;color:var(--muted);">No tasks for today yet.<br/><br/><button class="btn btn-primary btn-sm" id="btn-seed-demo">Add Sample Tasks</button></div>`;
  } else if (state.groupByLabel && state.labelFilter === 'ALL') {
    const byLabel = {};
    for (const t of filtered) {
      const lbl = t.label || 'General';
      (byLabel[lbl] ||= []).push(t);
    }
    listHtml = Object.entries(byLabel).map(([lbl, items]) => `
      <div style="font-size:12px;font-weight:800;color:var(--muted);margin:10px 4px 6px;">${esc(lbl.toUpperCase())} (${items.length})</div>
      ${items.map((t) => renderTaskCard(t, today, false)).join('')}
    `).join('');
  } else {
    listHtml = filtered.map((t) => renderTaskCard(t, today, false)).join('');
  }

  return `
    ${splitTabsHtml}
    <div class="card" style="background:linear-gradient(135deg,var(--primary),var(--tertiary));color:#fff;border:none;">
      <div class="between">
        <div>
          <div style="font-size:12px;opacity:0.88;">Daily Progress</div>
          <div style="font-size:24px;font-weight:800;">${doneCount} / ${todayTasks.length} Done</div>
        </div>
        <div style="font-size:26px;font-weight:900;">${pct}%</div>
      </div>
      <div class="progress-track" style="background:rgba(255,255,255,0.22);margin-top:10px;">
        <div class="progress-fill" style="width:${pct}%;background:#fff;"></div>
      </div>
    </div>

    <div class="h-scroll" style="margin-bottom:8px;">
      <button class="chip ${state.labelFilter === 'ALL' ? 'active' : ''}" data-filter="ALL">All (${todayTasks.length})</button>
      ${usedLabels.map((l) => `<button class="chip ${state.labelFilter === l ? 'active' : ''}" data-filter="${esc(l)}">${esc(l)}</button>`).join('')}
    </div>
    ${listHtml}
  `;
}

function renderTaskCard(task, dateIso, compact) {
  const log = getLogFor(task.id, dateIso);
  const isDone = log.status === 'COMPLETED';
  const timeRange = task.taskType === 'COMPLEX'
    ? `${Proto.formatMinutesToTime(task.startTimeMinutes)} – ${Proto.formatMinutesToTime(task.endTimeMinutes)}`
    : Proto.formatMinutesToTime(task.startTimeMinutes);

  if (task.taskType === 'SIMPLE') {
    return `<div class="card" style="${isDone ? 'border-color:var(--emerald);' : ''}">
      <div class="between">
        <div class="grow">
          <div class="row" style="margin-bottom:4px;">
            <span class="chip">${esc(task.label || 'General')}</span>
            <span style="font-size:11.5px;color:var(--muted);">${esc(timeRange)}</span>
          </div>
          <div style="font-weight:800;font-size:15px;${isDone ? 'text-decoration:line-through;opacity:0.7;' : ''}">${esc(task.title)}</div>
          ${task.description ? `<div style="font-size:12.5px;color:var(--muted);margin-top:2px;">${esc(task.description)}</div>` : ''}
        </div>
        <button class="btn btn-sm ${isDone ? 'btn-secondary' : 'btn-outline'}" data-toggle-simple="${task.id}" data-date="${dateIso}">
          ${isDone ? '✓ Done' : 'Mark Done'}
        </button>
      </div>
      ${!compact ? `<div class="between" style="margin-top:8px;">
        <span style="font-size:11px;color:var(--muted);">${task.repeatType !== 'NONE' ? `🔁 ${task.repeatType}` : 'One-time'}</span>
        <button class="btn btn-ghost btn-sm" style="color:var(--rose);" data-del-task="${task.id}">Delete</button>
      </div>` : ''}
    </div>`;
  }

  const targetSec = Math.max(60, ((task.endTimeMinutes - task.startTimeMinutes) || 60) * 60);
  const pct = isDone ? 100 : Math.min(99, Math.round((log.productiveSec / targetSec) * 100));
  const totalSec = log.productiveSec + log.idleSec;
  const focusPct = totalSec > 0 ? Math.round((log.productiveSec / totalSec) * 100) : 100;

  return `<div class="card">
    <div class="between">
      <div class="grow">
        <div class="row" style="margin-bottom:4px;">
          <span class="chip">${esc(task.label || 'Work')}</span>
          <span class="chip ${log.status === 'IN_PROGRESS' ? 'chip-ok' : log.status === 'PAUSED' ? 'chip-warn' : ''}">${esc(log.status.replace('_', ' '))}</span>
        </div>
        <div style="font-weight:800;font-size:15px;">${esc(task.title)}</div>
        <div style="font-size:11.5px;color:var(--muted);margin-top:2px;">${esc(timeRange)} • Prod ${formatDurSec(log.productiveSec)} • Idle ${formatDurSec(log.idleSec)} • Focus ${focusPct}%</div>
      </div>
      <strong style="color:var(--primary);">${pct}%</strong>
    </div>
    <div class="progress-track" style="margin:8px 0;"><div class="progress-fill" style="width:${pct}%;"></div></div>
    <div class="row wrap">
      ${log.status === 'NOT_STARTED' || isDone ? `<button class="btn btn-primary btn-sm" data-complex-act="start" data-tid="${task.id}" data-date="${dateIso}">▶ ${isDone ? 'Restart' : 'Start'}</button>` : ''}
      ${log.status === 'IN_PROGRESS' ? `<button class="btn btn-amber btn-sm" data-complex-act="pause" data-tid="${task.id}" data-date="${dateIso}">⏸ Pause / Idle</button>` : ''}
      ${log.status === 'PAUSED' ? `<button class="btn btn-secondary btn-sm" data-complex-act="resume" data-tid="${task.id}" data-date="${dateIso}">▶ Resume</button>` : ''}
      ${log.status === 'IN_PROGRESS' || log.status === 'PAUSED' ? `<button class="btn btn-primary btn-sm" data-complex-act="end" data-tid="${task.id}" data-date="${dateIso}">■ End</button>` : ''}
      ${!compact ? `<button class="btn btn-ghost btn-sm" style="margin-left:auto;color:var(--rose);" data-del-task="${task.id}">Delete</button>` : ''}
    </div>
  </div>`;
}

// --- TAB 1: CHAT & GROUPS (LANDING PAGE) ---

async function refreshDiscoverDirectory(showFeedback = false) {
  if (!state.settings.account.signedIn || state.discoverLoading) return;
  state.discoverLoading = true;
  render();
  try {
    const resp = await apiFetch(`/api/directory?q=&excludeUserId=${encodeURIComponent(state.settings.account.userId)}`);
    if (resp.ok) {
      const data = await resp.json();
      state.discoverUsers = Array.isArray(data.users) ? data.users : [];
      state.discoverLoaded = true;
      if (showFeedback) toast(`Found ${state.discoverUsers.length} DayPulse user${state.discoverUsers.length === 1 ? '' : 's'}`);
    } else if (showFeedback) {
      toast('Could not refresh directory');
    }
  } catch {
    if (showFeedback) toast('Server unreachable');
  } finally {
    state.discoverLoading = false;
    render();
  }
}

function renderChatTab() {
  const acc = state.settings.account;
  if (!acc.signedIn) {
    return `<div class="card">
      <h2 style="margin:0 0 6px;">Connect to DayPulse Personal Cloud</h2>
      <p style="font-size:13px;color:var(--muted);margin:0 0 12px;">
        Create your private E2EE identity right in this browser. Your keys stay on this device and interoperate end-to-end encrypted with Android DayPulse users.
      </p>
      ${!Crypto.hasWebCrypto() ? `<div class="card" style="background:color-mix(in srgb,var(--rose) 12%,transparent);border-color:var(--rose);font-size:12.5px;">
        ⚠️ <strong>HTTPS Required:</strong> Open this app via your <code>https://...ts.net</code> Tailscale Funnel URL so Safari/Chrome enables Web Crypto E2EE.
      </div>` : ''}
      <label class="field-label">Display Name</label>
      <input class="input" id="si-name" placeholder="e.g. Maya Patel" value="${esc(state.settings.profile.name)}" />
      <label class="field-label">Handle</label>
      <input class="input" id="si-handle" placeholder="@maya" />
      <label class="field-label">Server Passcode</label>
      <input class="input" id="si-passcode" placeholder="Enter passcode from server owner" autocomplete="off" />
      <button class="btn btn-primary" id="btn-cloud-signin" style="width:100%;margin-top:12px;">🔒 Create E2EE Account &amp; Connect</button>
    </div>`;
  }

  const incomingReqs = state.friends.filter((f) => f.status === 'PENDING_INCOMING');
  const accepted = state.friends.filter((f) => f.status === 'ACCEPTED');
  const outgoing = state.friends.filter((f) => f.status === 'PENDING_OUTGOING');
  const knownIds = new Set(state.friends.map((f) => f.id));
  const discoverableUsers = state.discoverUsers.filter((u) => !knownIds.has(u.userId));

  const directUnread = accepted.reduce((sum, f) =>
    sum + state.messages.filter((m) => m.peerId === f.id && m.direction === 'INCOMING' && !m.isRead).length, 0);
  const groupUnread = state.groups.reduce((sum, g) =>
    sum + state.groupMessages.filter((m) => m.groupId === g.id && m.direction === 'INCOMING' && !m.isRead).length, 0);

  const subTabsHtml = `
    <div class="seg-tabs">
      <button class="seg-tab ${state.chatSubTab === 'chats' ? 'active' : ''}" data-chat-sub="chats">
        Chats ${directUnread > 0 ? `<span class="seg-badge">${Math.min(99, directUnread)}</span>` : ''}
      </button>
      <button class="seg-tab ${state.chatSubTab === 'groups' ? 'active' : ''}" data-chat-sub="groups">
        Groups ${groupUnread > 0 ? `<span class="seg-badge">${Math.min(99, groupUnread)}</span>` : ''}
      </button>
      <button class="seg-tab ${state.chatSubTab === 'discover' ? 'active' : ''}" data-chat-sub="discover">
        Discover ${incomingReqs.length > 0 ? `<span class="seg-badge">${incomingReqs.length}</span>` : (discoverableUsers.length > 0 ? `<span class="status-dot" style="background:var(--emerald);"></span>` : '')}
      </button>
    </div>
  `;

  if (state.chatSubTab === 'chats') {
    return `${subTabsHtml}
      ${incomingReqs.length ? `<div class="card between" id="btn-review-reqs" style="cursor:pointer;padding:10px 14px;background:color-mix(in srgb,var(--primary) 10%,var(--surface));border-color:color-mix(in srgb,var(--primary) 35%,var(--border));">
        <span style="font-size:13px;font-weight:700;">👤 ${incomingReqs.length} new friend request${incomingReqs.length > 1 ? 's' : ''}</span>
        <strong style="font-size:12px;color:var(--primary);">Review →</strong>
      </div>` : ''}

      ${accepted.length === 0 ? `<div class="card" style="text-align:center;padding:24px 16px;">
        <div style="font-size:32px;margin-bottom:6px;">💬</div>
        <strong>No conversations yet</strong>
        <div style="font-size:12.5px;color:var(--muted);margin:6px 0 14px;">Connect with Android or Web DayPulse friends via Discover or @Find.</div>
        <button class="btn btn-primary btn-sm" id="btn-go-discover">Find People</button>
      </div>` : accepted.map((f) => {
        const unread = state.messages.filter((m) => m.peerId === f.id && m.direction === 'INCOMING' && !m.isRead).length;
        const last = state.messages.filter((m) => m.peerId === f.id).slice(-1)[0];
        const vipInvite = f.vipStatus === 'PENDING_INCOMING';
        const lockedChat = isChatLocked(f.id);
        const pres = formatPeerPresenceSubtitle(f);
        return `<div class="card between" style="cursor:pointer;padding:12px 14px;" data-open-chat="${f.id}">
          <div class="row grow">
            <div class="avatar">${esc(initialsOf(f.displayName))}</div>
            <div class="grow">
              <div class="row" style="gap:5px;">
                <strong style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(f.displayName)}</strong>
                <span style="font-size:11px;color:var(--emerald);" title="End-to-End Encrypted">🔒</span>
                ${pres.online ? `<span class="status-dot" style="background:var(--emerald);" title="Online"></span>` : ''}
              </div>
              <div style="font-size:12px;color:${lockedChat ? 'var(--primary)' : (vipInvite ? 'var(--amber)' : (pres.online ? 'var(--emerald)' : 'var(--muted)'))};white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">
                ${lockedChat ? `${esc(f.handle)} • 🔒 Locked chat` : (vipInvite ? `${esc(f.handle)} • VIP invite pending` : `${esc(f.handle)} • ${esc(pres.text)}`)}
              </div>
            </div>
          </div>
          ${unread > 0 ? `<span class="chip active">${unread}</span>` : `<span style="color:var(--muted);font-size:16px;">›</span>`}
        </div>`;
      }).join('')}
    `;
  }

  if (state.chatSubTab === 'groups') {
    return `${subTabsHtml}
      ${accepted.length >= 2 ? `<div class="between" style="margin:2px 4px 10px;">
        <span style="font-size:12px;font-weight:700;color:var(--muted);">${state.groups.length} group${state.groups.length === 1 ? '' : 's'}</span>
        <button class="btn btn-primary btn-sm" id="btn-create-group">+ New Group</button>
      </div>` : ''}

      ${state.groups.length === 0 ? `<div class="card" style="text-align:center;padding:24px 16px;">
        <div style="font-size:32px;margin-bottom:6px;">👥</div>
        <strong>No group chats yet</strong>
        <div style="font-size:12.5px;color:var(--muted);margin:6px 0 14px;">
          ${accepted.length >= 2
            ? 'Start an encrypted group chat to message, share media, and collaborate on a Trip Planner Map.'
            : 'Connect with at least 2 friends to start an encrypted group chat and shared Trip Planner.'}
        </div>
        ${accepted.length >= 2
          ? `<button class="btn btn-primary btn-sm" id="btn-create-group-empty">+ Create Group</button>`
          : `<button class="btn btn-primary btn-sm" id="btn-go-discover">Find Friends</button>`}
      </div>` : state.groups.map((g) => {
        const unread = state.groupMessages.filter((m) => m.groupId === g.id && m.direction === 'INCOMING' && !m.isRead).length;
        const last = state.groupMessages.filter((m) => m.groupId === g.id).slice(-1)[0];
        return `<div class="card between" style="cursor:pointer;padding:12px 14px;" data-open-group="${g.id}">
          <div class="row grow">
            <div class="avatar" style="background:linear-gradient(135deg,var(--secondary),var(--primary));">👥</div>
            <div class="grow">
              <div class="row" style="gap:5px;">
                <strong style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(g.name)}</strong>
                <span style="font-size:11px;color:var(--emerald);">🔒</span>
              </div>
              <div style="font-size:12px;color:var(--muted);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">
                ${last ? `${esc(last.senderName)}: ${esc(last.bodyText)}` : `${(g.members || []).length} members • Tap to open Trip Map & Chat`}
              </div>
            </div>
          </div>
          ${unread > 0 ? `<span class="chip active">${unread}</span>` : `<span style="color:var(--muted);font-size:16px;">›</span>`}
        </div>`;
      }).join('')}
    `;
  }

  // Discover internal tab
  return `${subTabsHtml}
    <div class="row" style="margin-bottom:10px;">
      <button class="btn btn-ghost grow" id="btn-refresh-discover">${state.discoverLoading ? 'Scanning...' : '📡 Scan Server'}</button>
      <button class="btn btn-primary grow" id="btn-find-users">🔍 @Find</button>
    </div>

    <div class="card" style="padding:12px 14px;">
      <div class="between" style="margin-bottom:8px;">
        <div>
          <strong style="font-size:13.5px;">Cloud Reachability</strong>
          <div style="font-size:12px;color:var(--muted);">Code ${esc(acc.connectCode)} · ${esc(acc.displayName)}</div>
        </div>
        <span class="chip ${state.sseConnected ? 'chip-ok' : 'chip-warn'}">${state.sseConnected ? '● Cloud E2EE' : '○ ' + esc(state.sseNote)}</span>
      </div>
      <div style="font-size:11.5px;color:var(--muted);">Share your <code>${esc(acc.handle)}</code> handle or <code>${esc(acc.connectCode)}</code> code with Android or Web friends to connect end-to-end encrypted.</div>
    </div>

    ${incomingReqs.length ? `
      <div style="font-size:12px;font-weight:800;color:var(--primary);margin:6px 4px;">FRIEND REQUESTS (${incomingReqs.length})</div>
      ${incomingReqs.map((f) => `<div class="card between" style="padding:12px 14px;">
        <div><strong>${esc(f.displayName)}</strong><div style="font-size:12px;color:var(--muted);">${esc(f.handle)}</div></div>
        <div class="row">
          <button class="btn btn-secondary btn-sm" data-accept-friend="${f.id}">Accept</button>
          <button class="btn btn-ghost btn-sm" data-decline-friend="${f.id}">Decline</button>
        </div>
      </div>`).join('')}
    ` : ''}

    <div class="between" style="margin:8px 4px 6px;">
      <span style="font-size:12px;font-weight:800;color:var(--muted);">DAYPULSE USERS (${discoverableUsers.length})</span>
      ${state.discoverLoading ? `<span style="font-size:11px;color:var(--secondary);">Refreshing...</span>` : ''}
    </div>
    ${discoverableUsers.length === 0 ? `<div class="card" style="font-size:12.5px;color:var(--muted);">
      ${state.discoverLoaded ? 'All registered DayPulse users on this server are already in your contacts, or tap <strong>@Find</strong> to search.' : 'Tap <strong>Scan Server</strong> or <strong>@Find</strong> to discover DayPulse Android &amp; Web users.'}
    </div>` : discoverableUsers.map((u) => `<div class="card between" style="padding:12px 14px;">
      <div class="row grow">
        <div class="avatar">${esc(initialsOf(u.displayName))}</div>
        <div class="grow">
          <strong>${esc(u.displayName)}</strong>
          <div style="font-size:12px;color:${u.online ? 'var(--emerald)' : 'var(--muted)'};">${esc(u.handle)} · ${u.online ? '● Online' : 'Offline'}</div>
        </div>
      </div>
      <button class="btn btn-primary btn-sm" data-connect-dir-user="${u.userId}">Connect</button>
    </div>`).join('')}

    ${outgoing.length ? `<div style="font-size:12px;font-weight:800;color:var(--muted);margin:10px 4px 6px;">PENDING REQUESTS SENT (${outgoing.length})</div>
      ${outgoing.map((f) => `<div class="card between" style="padding:10px 14px;"><span><strong>${esc(f.displayName)}</strong> <small style="color:var(--muted);">${esc(f.handle)}</small></span><span class="chip">Pending</span></div>`).join('')}` : ''}
  `;
}

// --- TAB 4: SETTINGS ---

function renderSettingsTab() {
  const s = state.settings;
  const age = s.profile.birthday ? Math.max(0, Math.floor((Date.now() - new Date(s.profile.birthday).getTime()) / (365.25 * 86400000))) : '';
  return `
    <div class="card">
      <div class="row">
        <div class="avatar" style="width:54px;height:54px;font-size:18px;" id="settings-avatar">
          ${s.profile.photoDataUrl ? `<img src="${s.profile.photoDataUrl}" />` : esc(initialsOf(s.profile.name || 'DP'))}
        </div>
        <div class="grow">
          <strong>${esc(s.profile.name || 'Your Profile')}</strong>
          <div style="font-size:12px;color:var(--muted);">${age !== '' ? `Age ${age} • ` : ''}Tap photo to change</div>
        </div>
      </div>
      <label class="field-label">Name</label>
      <input class="input" id="set-name" value="${esc(s.profile.name)}" placeholder="Your name" />
      <label class="field-label">Birthday</label>
      <input class="input" type="date" id="set-bday" value="${esc(s.profile.birthday)}" />
      <button class="btn btn-primary btn-sm" id="btn-save-profile" style="margin-top:10px;">Save Profile</button>
    </div>

    <div class="card">
      <strong style="display:block;margin-bottom:8px;">Appearance Mode</strong>
      <div class="row">
        ${['SYSTEM', 'DAY', 'NIGHT'].map((m) => `<button class="btn btn-sm grow ${s.themeMode === m ? 'btn-primary' : 'btn-ghost'}" data-theme-mode="${m}">${m === 'DAY' ? '☀ Day' : m === 'NIGHT' ? '🌙 Night' : 'System'}</button>`).join('')}
      </div>
    </div>

    <div class="card">
      <div class="between" style="margin-bottom:8px;">
        <strong>Custom 3-Color Themes (${(s.customThemes || []).length}/4)</strong>
        ${(s.customThemes || []).length < 4 ? `<button class="btn btn-primary btn-sm" id="btn-new-theme">+ Create</button>` : ''}
      </div>
      <div class="col">
        <div class="between" style="padding:8px;background:var(--surface-2);border-radius:10px;">
          <span>DayPulse Default</span>
          <button class="btn btn-sm ${s.activeThemeId === 'default' ? 'btn-primary' : 'btn-ghost'}" data-apply-theme="default">${s.activeThemeId === 'default' ? 'Active' : 'Apply'}</button>
        </div>
        ${(s.customThemes || []).map((t) => `<div class="between" style="padding:8px;background:var(--surface-2);border-radius:10px;">
          <div class="row">
            <span style="width:12px;height:12px;border-radius:99px;background:${t.primary};"></span>
            <span style="width:12px;height:12px;border-radius:99px;background:${t.secondary};"></span>
            <span style="width:12px;height:12px;border-radius:99px;background:${t.tertiary};"></span>
            <strong style="font-size:13px;">${esc(t.name)}</strong>
          </div>
          <div class="row">
            <button class="btn btn-sm ${s.activeThemeId === t.id ? 'btn-primary' : 'btn-ghost'}" data-apply-theme="${t.id}">${s.activeThemeId === t.id ? 'Active' : 'Apply'}</button>
            <button class="btn btn-sm btn-ghost" style="color:var(--rose);" data-del-theme="${t.id}">✕</button>
          </div>
        </div>`).join('')}
      </div>
    </div>

    <div class="card">
      <strong style="display:block;margin-bottom:8px;">Chat Wallpaper</strong>
      <div class="row wrap">
        ${WALLPAPERS.map((w) => `<button class="chip ${s.chatWallpaper === w.id ? 'active' : ''}" data-wp="${w.id}">${w.name}</button>`).join('')}
      </div>
    </div>

    <div class="card">
      <strong style="display:block;margin-bottom:8px;">👁️ Last Seen &amp; Read Receipts</strong>
      <div class="between" style="margin-bottom:10px;">
        <div class="grow">
          <strong style="font-size:13px;">Last Seen / Last Active</strong>
          <div style="font-size:11.5px;color:var(--muted);">If turned off, others cannot see your last seen, and you cannot see theirs.</div>
        </div>
        <button class="btn btn-sm ${shareLastSeenEnabled() ? 'btn-primary' : 'btn-ghost'}" id="btn-toggle-lastseen">${shareLastSeenEnabled() ? 'ON' : 'OFF'}</button>
      </div>
      <div class="between" style="margin-bottom:10px;">
        <div class="grow">
          <strong style="font-size:13px;">Message Read Receipts</strong>
          <div style="font-size:11.5px;color:var(--muted);">If turned off, only Sent &amp; Delivered ticks show, and you cannot see if others read your messages.</div>
        </div>
        <button class="btn btn-sm ${readReceiptsEnabled() ? 'btn-primary' : 'btn-ghost'}" id="btn-toggle-readreceipts">${readReceiptsEnabled() ? 'ON' : 'OFF'}</button>
      </div>
      <div class="between" style="background:var(--surface-2);border-radius:10px;padding:7px 10px;font-size:11.5px;color:var(--muted);">
        <span><strong style="color:#64748b;">✓</strong> Sent</span>
        <span><strong style="color:#d97706;">✓✓</strong> Delivered</span>
        <span><strong style="color:${readReceiptsEnabled() ? '#0ea5e9' : '#94a3b8'};">✓✓</strong> ${readReceiptsEnabled() ? 'Read' : 'Read (Off)'}</span>
      </div>
    </div>

    <div class="card">
      <div class="between" style="margin-bottom:6px;">
        <div>
          <strong>🔒 App Lock (PIN)</strong>
          <div style="font-size:12px;color:var(--muted);">${isAppLockActive() ? 'Protected with your 4–6 digit PIN' : 'Off by default • Protect DayPulse Web with a PIN'}</div>
        </div>
        <button class="btn btn-sm ${isAppLockActive() ? 'btn-primary' : 'btn-ghost'}" id="btn-toggle-applock">${isAppLockActive() ? 'ON' : 'OFF'}</button>
      </div>
      ${isAppLockActive() ? `
        <div style="font-size:12px;font-weight:700;color:var(--muted);margin:8px 0 6px;">Auto-Lock When Leaving Tab</div>
        <div class="row" style="margin-bottom:8px;">
          ${[[0, 'Immediate'], [60, '1 min'], [300, '5 min']].map(([sec, lbl]) =>
            `<button class="btn btn-sm grow ${(s.appLock?.autoLockSeconds || 0) === sec ? 'btn-primary' : 'btn-ghost'}" data-lock-timeout="${sec}">${lbl}</button>`
          ).join('')}
        </div>
      ` : ''}
      ${hasLockPin() ? `<button class="btn btn-outline btn-sm" id="btn-change-pin" style="width:100%;margin-top:4px;">🔑 Change PIN</button>` : ''}
    </div>

    <div class="card">
      <strong style="display:block;margin-bottom:4px;">🔒 Individual Chat Lock (PIN)</strong>
      <div style="font-size:12px;color:var(--muted);margin-bottom:10px;">Off by default. Lock individual contacts with your PIN and hide their message previews.</div>
      ${state.friends.filter((f) => f.status === 'ACCEPTED').length === 0
        ? `<div style="font-size:12px;color:var(--muted);">Connect with friends first to lock individual chats.</div>`
        : `<div class="col">${state.friends.filter((f) => f.status === 'ACCEPTED').map((f) => {
            const locked = isChatLocked(f.id);
            return `<div class="between" style="padding:8px 10px;background:var(--surface-2);border-radius:10px;">
              <div><strong style="font-size:13px;">${esc(f.displayName)}</strong><div style="font-size:11.5px;color:${locked ? 'var(--primary)' : 'var(--muted)'};">${esc(f.handle)}${locked ? ' • Locked' : ''}</div></div>
              <button class="btn btn-sm ${locked ? 'btn-primary' : 'btn-ghost'}" data-toggle-chat-lock="${f.id}">${locked ? 'Locked' : 'Off'}</button>
            </div>`;
          }).join('')}</div>`}
    </div>

    <div class="card">
      <strong style="display:block;margin-bottom:6px;">Install as App on iPhone / Mobile</strong>
      <div style="font-size:12.5px;color:var(--muted);line-height:1.5;">
        <strong>iPhone (Safari):</strong> Tap the <strong>Share (↑)</strong> icon → <strong>Add to Home Screen</strong>.<br/>
        <strong>Android / Desktop:</strong> Tap browser menu (⋮) → <strong>Install App</strong>.
      </div>
      ${s.account.signedIn ? `<button class="btn btn-danger btn-sm" id="btn-signout" style="margin-top:10px;">Sign Out of Cloud Account</button>` : ''}
    </div>
  `;
}

// --- FULLSCREEN OVERLAYS (Chat, Group Chat, Collaborative Trip Planner Map, Notes, Add Task) ---

function renderOverlay(root) {
  const ov = state.activeOverlay;
  if (!ov) return;
  if (ov.type === 'addTask') return renderAddTaskOverlay(root, ov.dateIso);
  if (ov.type === 'notesList') return renderNotesListOverlay(root);
  if (ov.type === 'note') return renderNoteEditorOverlay(root, ov.noteId);
  if (ov.type === 'chat') return renderChatThreadOverlay(root, ov.peerId, false);
  if (ov.type === 'group') return renderChatThreadOverlay(root, ov.groupId, true);
  if (ov.type === 'trip') return renderTripPlannerOverlay(root, ov.groupId);
}

function renderAddTaskOverlay(root, prefillDate) {
  let taskType = 'SIMPLE';
  root.innerHTML = `
    <header class="topbar">
      <button class="btn btn-ghost btn-sm" id="ov-back">← Back</button>
      <h1 style="font-size:17px;">New Task</h1>
      <button class="btn btn-primary btn-sm" id="btn-save-task">Save</button>
    </header>
    <div class="content">
      <div class="card">
        <div class="row" style="margin-bottom:10px;">
          <button class="btn grow btn-primary" id="tt-simple">Simple Task</button>
          <button class="btn grow btn-ghost" id="tt-complex">Complex Task</button>
        </div>
        <label class="field-label">Task Title</label>
        <input class="input" id="nt-title" placeholder="e.g., Take meds / Deep Work Sprint" />
        <label class="field-label">Description</label>
        <textarea class="textarea" id="nt-desc" placeholder="Optional details..."></textarea>
        <label class="field-label">Label</label>
        <select class="select" id="nt-label">${state.settings.labels.map((l) => `<option value="${esc(l)}">${esc(l)}</option>`).join('')}</select>
        <label class="field-label">Date</label>
        <input class="input" type="date" id="nt-date" value="${esc(prefillDate || Proto.todayIso())}" />
        <div class="row" style="margin-top:8px;">
          <div class="grow"><label class="field-label">Start Time</label><input class="input" type="time" id="nt-start" value="09:00" /></div>
          <div class="grow" id="nt-end-wrap" style="display:none;"><label class="field-label">End Time</label><input class="input" type="time" id="nt-end" value="10:30" /></div>
        </div>
        <label class="field-label">Repeat</label>
        <select class="select" id="nt-repeat">
          <option value="NONE">No Repeat</option>
          <option value="DAILY">Daily</option>
          <option value="WEEKDAYS">Weekdays</option>
          <option value="WEEKENDS">Weekends</option>
          <option value="WEEKLY">Weekly</option>
          <option value="MONTHLY">Monthly</option>
        </select>
      </div>
    </div>
  `;
  root.querySelector('#ov-back').onclick = () => { state.activeOverlay = null; render(); };
  const btnS = root.querySelector('#tt-simple');
  const btnC = root.querySelector('#tt-complex');
  const endWrap = root.querySelector('#nt-end-wrap');
  btnS.onclick = () => { taskType = 'SIMPLE'; btnS.className = 'btn grow btn-primary'; btnC.className = 'btn grow btn-ghost'; endWrap.style.display = 'none'; };
  btnC.onclick = () => { taskType = 'COMPLEX'; btnC.className = 'btn grow btn-primary'; btnS.className = 'btn grow btn-ghost'; endWrap.style.display = 'block'; };
  root.querySelector('#btn-save-task').onclick = async () => {
    const title = root.querySelector('#nt-title').value.trim();
    if (!title) { toast('Enter a task title'); return; }
    const [sh, sm] = (root.querySelector('#nt-start').value || '09:00').split(':').map(Number);
    const [eh, em] = (root.querySelector('#nt-end').value || '10:30').split(':').map(Number);
    const task = {
      id: crypto.randomUUID(),
      title,
      description: root.querySelector('#nt-desc').value.trim(),
      taskType,
      label: root.querySelector('#nt-label').value,
      scheduledDate: root.querySelector('#nt-date').value || Proto.todayIso(),
      startTimeMinutes: sh * 60 + sm,
      endTimeMinutes: taskType === 'COMPLEX' ? Math.max(sh * 60 + sm + 15, eh * 60 + em) : sh * 60 + sm + 15,
      repeatType: root.querySelector('#nt-repeat').value,
      createdAt: Date.now()
    };
    state.tasks.push(task);
    await Store.putOne('tasks', task);
    state.activeOverlay = null;
    toast('Task saved!');
    render();
  };
}

function renderNotesListOverlay(root) {
  root.innerHTML = `
    <header class="topbar">
      <button class="btn btn-ghost btn-sm" id="ov-back">← Back</button>
      <h1 style="font-size:17px;">Rich Notes (${state.notes.length})</h1>
      <button class="btn btn-primary btn-sm" id="btn-new-note">+ New</button>
    </header>
    <div class="content">
      ${state.notes.length === 0 ? `<div class="card" style="text-align:center;color:var(--muted);">No notes yet. Tap <strong>+ New</strong> to write a rich-text note.</div>`
        : state.notes.map((n) => `<div class="card" style="cursor:pointer;" data-open-note="${n.id}">
          <div class="between"><strong>${n.isPinned ? '📌 ' : ''}${esc(n.title)}</strong><span class="chip">${esc(n.label || 'General')}</span></div>
          <div style="font-size:12.5px;color:var(--muted);margin-top:4px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(n.contentText || '')}</div>
        </div>`).join('')}
    </div>
  `;
  root.querySelector('#ov-back').onclick = () => { state.activeOverlay = null; render(); };
  root.querySelector('#btn-new-note').onclick = () => { state.activeOverlay = { type: 'note', noteId: null }; render(); };
  root.querySelectorAll('[data-open-note]').forEach((el) => {
    el.onclick = () => { state.activeOverlay = { type: 'note', noteId: el.dataset.openNote }; render(); };
  });
}

function renderNoteEditorOverlay(root, noteId) {
  const existing = state.notes.find((n) => n.id === noteId);
  let isPinned = Boolean(existing?.isPinned);
  root.innerHTML = `
    <header class="topbar">
      <button class="btn btn-ghost btn-sm" id="ov-back">← Back</button>
      <h1 style="font-size:17px;">${existing ? 'Edit Note' : 'New Rich Note'}</h1>
      <div class="row">
        <button class="btn btn-ghost btn-sm" id="btn-pin">${isPinned ? '📌' : '📍'}</button>
        <button class="btn btn-primary btn-sm" id="btn-save-note">Save</button>
      </div>
    </header>
    <div class="content">
      <div class="card">
        <input class="input" id="ne-title" placeholder="Note title..." value="${esc(existing?.title || '')}" style="font-weight:800;margin-bottom:8px;" />
        <div class="rte-toolbar">
          <button class="btn btn-ghost btn-sm" data-cmd="bold"><strong>B</strong></button>
          <button class="btn btn-ghost btn-sm" data-cmd="italic"><em>I</em></button>
          <button class="btn btn-ghost btn-sm" data-cmd="underline"><u>U</u></button>
          <button class="btn btn-ghost btn-sm" data-cmd="strikeThrough"><s>S</s></button>
          <button class="btn btn-ghost btn-sm" data-cmd="hiliteColor" data-val="#FEF08A">🖍</button>
          <button class="btn btn-ghost btn-sm" data-cmd="insertUnorderedList">• List</button>
          <button class="btn btn-ghost btn-sm" data-cmd="insertOrderedList">1. List</button>
          <button class="btn btn-ghost btn-sm" id="btn-chk">☑</button>
        </div>
        <div class="rte-editor" id="ne-body" contenteditable="true">${existing?.html || ''}</div>
        ${existing ? `<button class="btn btn-ghost btn-sm" id="btn-del-note" style="color:var(--rose);margin-top:10px;">Delete Note</button>` : ''}
      </div>
    </div>
  `;
  root.querySelector('#ov-back').onclick = () => { state.activeOverlay = { type: 'notesList' }; render(); };
  root.querySelector('#btn-pin').onclick = (e) => { isPinned = !isPinned; e.target.textContent = isPinned ? '📌' : '📍'; };
  root.querySelectorAll('[data-cmd]').forEach((b) => {
    b.onclick = () => { document.execCommand(b.dataset.cmd, false, b.dataset.val || null); root.querySelector('#ne-body').focus(); };
  });
  root.querySelector('#btn-chk').onclick = () => { document.execCommand('insertText', false, '\n☐ '); };
  root.querySelector('#btn-save-note').onclick = async () => {
    const bodyEl = root.querySelector('#ne-body');
    const title = root.querySelector('#ne-title').value.trim() || 'Untitled Note';
    const note = {
      id: existing?.id || crypto.randomUUID(),
      title,
      html: bodyEl.innerHTML,
      contentText: bodyEl.innerText.trim(),
      label: existing?.label || 'General',
      isPinned,
      updatedAt: Date.now()
    };
    state.notes = [note, ...state.notes.filter((x) => x.id !== note.id)].sort((a, b) => (b.isPinned - a.isPinned) || (b.updatedAt - a.updatedAt));
    await Store.putOne('notes', note);
    state.activeOverlay = { type: 'notesList' };
    toast('Note saved');
    render();
  };
  const delBtn = root.querySelector('#btn-del-note');
  if (delBtn) delBtn.onclick = async () => {
    state.notes = state.notes.filter((x) => x.id !== existing.id);
    await Store.deleteOne('notes', existing.id);
    state.activeOverlay = { type: 'notesList' };
    toast('Note deleted');
    render();
  };
}

// --- 1-ON-1 & GROUP CHAT THREAD OVERLAY ---

function renderChatThreadOverlay(root, targetId, isGroup) {
  const friend = !isGroup ? state.friends.find((f) => f.id === targetId) : null;
  const group = isGroup ? state.groups.find((g) => g.id === targetId) : null;
  if (!friend && !group) { state.activeOverlay = null; render(); return; }

  const list = isGroup
    ? state.groupMessages.filter((m) => m.groupId === targetId)
    : state.messages.filter((m) => m.peerId === targetId);

  // Mark read + send reciprocal READ_RECEIPT if enabled
  let markedAnyRead = false;
  list.forEach((m) => {
    if (m.direction === 'INCOMING' && !m.isRead) {
      m.isRead = true;
      markedAnyRead = true;
      Store.putOne(isGroup ? 'groupMessages' : 'messages', m);
    }
  });
  if (markedAnyRead && readReceiptsEnabled()) {
    const nowTs = String(Date.now());
    if (isGroup) {
      const myId = state.settings.account.userId;
      (group.members || []).filter((mem) => mem.peerId !== myId).forEach((mem) => {
        sendRelayEnvelope(mem.peerId, buildEnvelope('READ_RECEIPT', {
          targetPeerId: mem.peerId,
          bodyText: nowTs,
          payloadJson: group.id
        })).catch(() => {});
      });
    } else {
      sendRelayEnvelope(friend.id, buildEnvelope('READ_RECEIPT', {
        targetPeerId: friend.id,
        bodyText: nowTs,
        payloadJson: ''
      })).catch(() => {});
    }
  }

  const peerPres = !isGroup ? formatPeerPresenceSubtitle(friend) : null;
  const liveShare = state.liveShares[targetId];
  const savedTrip = isGroup && group.tripPlanJson ? Proto.decodeTripPlan(group.tripPlanJson) : null;
  const wpClass = `wp-${state.settings.chatWallpaper || 'default'}`;

  root.innerHTML = `
    <header class="topbar">
      <div class="row grow">
        <button class="btn btn-ghost btn-sm" id="ov-back">←</button>
        <div class="grow">
          <div style="font-weight:800;font-size:15.5px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">
            ${esc(isGroup ? group.name : friend.displayName)}
          </div>
          <div class="sub" style="color:${!isGroup && peerPres?.online ? 'var(--emerald)' : 'var(--muted)'};">${isGroup ? `🔒 ${(group.members || []).length} members • E2EE` : `🔒 ${esc(peerPres?.text || 'Offline')}`}</div>
        </div>
      </div>
      <div class="row" style="gap:5px;">
        ${isGroup
          ? `<button class="btn btn-secondary btn-sm" id="btn-open-trip-map">🗺 Map</button>`
          : `<button class="btn btn-ghost btn-sm" id="btn-header-rem" title="Send reminder">🔔</button>
             <button class="btn btn-ghost btn-sm ${friend.vipStatus === 'VIP' || friend.vipStatus === 'PENDING_INCOMING' ? 'btn-vip-active' : ''}" id="btn-vip-action" title="VIP Partner">${friend.vipStatus === 'VIP' ? '★' : '☆'}</button>`}
        <button class="btn btn-ghost btn-sm" id="btn-clear-chat" title="Clear chat">🗑</button>
      </div>
    </header>

    ${!isGroup && friend.vipStatus === 'PENDING_INCOMING' ? `<div style="background:color-mix(in srgb,var(--amber) 14%,var(--surface));padding:9px 14px;border-bottom:1px solid var(--border);display:flex;justify-content:space-between;align-items:center;gap:8px;">
      <span style="font-size:12px;font-weight:700;">★ ${esc(friend.displayName)} sent a VIP Partner invite</span>
      <div class="row" style="gap:6px;">
        <button class="btn btn-amber btn-sm" id="btn-accept-vip-banner">Accept</button>
        <button class="btn btn-ghost btn-sm" id="btn-decline-vip-banner">Decline</button>
      </div>
    </div>` : ''}

    ${liveShare ? `<div class="live-banner">
      <span>🔴 LIVE • Sharing location (${Math.max(1, Math.ceil((liveShare.expiresAt - Date.now()) / 60000))}m left)</span>
      <button class="btn btn-danger btn-sm" id="btn-stop-live">Stop</button>
    </div>` : ''}

    ${isGroup && savedTrip && savedTrip.stops.length > 0 ? `<div style="background:color-mix(in srgb,var(--emerald) 14%,var(--surface));padding:7px 12px;border-bottom:1px solid var(--border);display:flex;justify-content:space-between;align-items:center;cursor:pointer;" id="strip-open-trip">
      <span style="font-size:12px;font-weight:700;">🗺️ ${esc(savedTrip.tripTitle)} (${savedTrip.stops.length} stops)</span>
      <strong style="font-size:12px;color:var(--emerald);">Open →</strong>
    </div>` : ''}

    <div class="chat-messages ${wpClass}" id="msg-scroll">
      ${list.length === 0 ? `<div class="card" style="text-align:center;color:var(--muted);margin:auto;">Start an end-to-end encrypted conversation. Tap <strong>+</strong> to share photos, files, tasks, notes, locations, or Trip Maps.</div>`
        : list.map((m) => renderChatBubbleHtml(m, isGroup)).join('')}
    </div>

    <div class="composer">
      ${state.attachTrayOpen ? `<div class="attach-grid">
        <button class="attach-tile" id="att-photo"><span>🖼️</span>Photo/Video</button>
        <button class="attach-tile" id="att-file"><span>📎</span>File/Doc</button>
        <button class="attach-tile" id="att-loc"><span>📍</span>Location</button>
        ${isGroup ? `<button class="attach-tile" id="att-trip"><span>🗺️</span>Trip Map</button>` : `<button class="attach-tile" id="att-rem"><span>⏰</span>Reminder</button>`}
        <button class="attach-tile" id="att-task"><span>✅</span>Task</button>
        <button class="attach-tile" id="att-note"><span>📝</span>Note</button>
        ${isGroup ? `<button class="attach-tile" id="att-rem"><span>⏰</span>Reminder</button>` : ''}
      </div>` : ''}

      ${state.stickerTrayOpen ? `<div class="card" style="padding:10px;margin-bottom:8px;">
        <div class="between" style="margin-bottom:8px;">
          <strong style="font-size:12.5px;">DayPulse Stickers</strong>
          <span style="font-size:11px;color:var(--primary);">Paste GIFs/Stickers or Tenor/Giphy links!</span>
        </div>
        <div style="display:grid;grid-template-columns:repeat(4,1fr);gap:6px;max-height:190px;overflow-y:auto;">
          ${BUILT_IN_STICKERS.map((s) => `<button type="button" class="btn btn-ghost" data-send-sticker="${s.id}" style="flex-direction:column;gap:3px;padding:7px 4px;border:1px solid var(--border);border-radius:12px;">
            <span style="width:36px;height:36px;border-radius:99px;background:linear-gradient(135deg,${s.a},${s.b});display:flex;align-items:center;justify-content:center;font-size:20px;">${s.emoji}</span>
            <span style="font-size:10px;font-weight:800;">${esc(s.label)}</span>
          </button>`).join('')}
        </div>
      </div>` : ''}

      ${state.editingMsg ? `<div class="between" style="background:color-mix(in srgb,var(--primary) 12%,transparent);padding:6px 10px;border-radius:10px;margin-bottom:6px;font-size:12px;">
        <span>✎ Editing message (5m window)</span>
        <button class="btn btn-ghost btn-sm" id="btn-cancel-edit">✕</button>
      </div>` : ''}

      <div class="row" style="gap:6px;">
        <button class="btn btn-ghost btn-icon" id="btn-toggle-attach">${state.attachTrayOpen ? '✕' : '+'}</button>
        <button class="btn btn-ghost btn-icon" id="btn-toggle-stickers" title="Stickers & GIFs">${state.stickerTrayOpen ? '✕' : '😊'}</button>
        <input class="input grow" id="chat-input" placeholder="${state.editingMsg ? 'Edit your message...' : 'Message, GIF, or sticker...'}" value="${esc(state.editingMsg ? state.editingMsg.bodyText : '')}" />
        <button class="btn btn-primary btn-icon" id="btn-send-msg">${state.editingMsg ? '✓' : '➤'}</button>
      </div>
      <input type="file" id="hidden-media-input" accept="image/*,video/*" class="hidden" />
      <input type="file" id="hidden-file-input" class="hidden" />
    </div>
  `;

  const scroller = root.querySelector('#msg-scroll');
  scroller.scrollTop = scroller.scrollHeight;

  // Hydrate mini maps & blobs inside bubbles
  list.forEach((m) => {
    if (m.messageType === 'SHARED_LOCATION') {
      const box = root.querySelector(`[data-mini-loc="${m.id}"]`);
      const loc = Proto.decodeSharedLocation(m.payloadJson);
      if (box && loc) {
        const isLive = Proto.isLocationCurrentlyLive(loc);
        const map = createInteractiveMap(box, {
          centerLat: loc.latitude, centerLng: loc.longitude, initialZoom: 15,
          interactive: false, showControls: false,
          markers: [{ id: m.id, latitude: loc.latitude, longitude: loc.longitude, label: loc.label || 'Pin', badgeText: isLive ? '●' : '📍', color: isLive ? '#E03131' : '#3B5BDB', isLive }]
        });
        state.activeMaps.push(map);
      }
    } else if (m.messageType === 'SHARED_TRIP') {
      const box = root.querySelector(`[data-mini-trip="${m.id}"]`);
      const trip = Proto.decodeTripPlan(m.payloadJson);
      if (box && trip && trip.stops.length > 0) {
        const avgLat = trip.stops.reduce((a, s) => a + s.latitude, 0) / trip.stops.length;
        const avgLng = trip.stops.reduce((a, s) => a + s.longitude, 0) / trip.stops.length;
        const map = createInteractiveMap(box, {
          centerLat: avgLat, centerLng: avgLng, initialZoom: trip.stops.length > 1 ? 12 : 14,
          interactive: false, showControls: false,
          route: trip.stops.map((s) => [s.latitude, s.longitude]),
          markers: trip.stops.map((s, idx) => ({ id: s.id, latitude: s.latitude, longitude: s.longitude, label: s.name, badgeText: String(idx + 1), color: CAT_COLORS[s.category] || '#0CA678' }))
        });
        state.activeMaps.push(map);
      }
    } else if (['SHARED_IMAGE', 'SHARED_VIDEO', 'SHARED_VOICE_NOTE', 'SHARED_FILE'].includes(m.messageType)) {
      hydrateBubbleMedia(root, m);
    }
  });

  // Event listeners
  root.querySelector('#ov-back').onclick = () => { state.attachTrayOpen = false; state.stickerTrayOpen = false; state.editingMsg = null; state.activeOverlay = null; render(); };
  root.querySelector('#btn-toggle-attach').onclick = () => { state.stickerTrayOpen = false; state.attachTrayOpen = !state.attachTrayOpen; render(); };
  root.querySelector('#btn-toggle-stickers').onclick = () => { state.attachTrayOpen = false; state.stickerTrayOpen = !state.stickerTrayOpen; render(); };
  root.querySelectorAll('[data-send-sticker]').forEach((btn) => {
    btn.onclick = async () => {
      const st = BUILT_IN_STICKERS.find((x) => x.id === btn.dataset.sendSticker);
      if (!st) return;
      state.stickerTrayOpen = false;
      render();
      const file = await renderBuiltInStickerPngFile(st);
      if (file) await sendEncryptedMediaFile(targetId, isGroup, file, 'SHARED_IMAGE', 0, true);
    };
  });
  const cancelEdit = root.querySelector('#btn-cancel-edit');
  if (cancelEdit) cancelEdit.onclick = () => { state.editingMsg = null; render(); };
  const stopLiveBtn = root.querySelector('#btn-stop-live');
  if (stopLiveBtn) stopLiveBtn.onclick = () => stopLiveLocation(targetId, true);

  const openTripBtn = root.querySelector('#btn-open-trip-map');
  if (openTripBtn) openTripBtn.onclick = () => { state.attachTrayOpen = false; state.activeOverlay = { type: 'trip', groupId: targetId }; render(); };
  const stripTrip = root.querySelector('#strip-open-trip');
  if (stripTrip) stripTrip.onclick = () => { state.activeOverlay = { type: 'trip', groupId: targetId }; render(); };

  const headerRemBtn = root.querySelector('#btn-header-rem');
  if (headerRemBtn) headerRemBtn.onclick = () => { state.attachTrayOpen = false; openSendReminderModal(targetId, false); };

  const acceptVipBanner = root.querySelector('#btn-accept-vip-banner');
  if (acceptVipBanner) acceptVipBanner.onclick = async () => {
    friend.vipStatus = 'VIP';
    await Store.putOne('friends', friend);
    await sendRelayEnvelope(friend.id, buildEnvelope('VIP_ACCEPT', { targetPeerId: friend.id }));
    toast(`★ VIP active with ${friend.displayName}!`);
    render();
  };
  const declineVipBanner = root.querySelector('#btn-decline-vip-banner');
  if (declineVipBanner) declineVipBanner.onclick = async () => {
    friend.vipStatus = 'NONE';
    await Store.putOne('friends', friend);
    await sendRelayEnvelope(friend.id, buildEnvelope('VIP_DECLINE', { targetPeerId: friend.id }));
    toast('VIP request declined');
    render();
  };

  const vipBtn = root.querySelector('#btn-vip-action');
  if (vipBtn) vipBtn.onclick = async () => {
    if (friend.vipStatus === 'PENDING_INCOMING') {
      friend.vipStatus = 'VIP';
      await Store.putOne('friends', friend);
      await sendRelayEnvelope(friend.id, buildEnvelope('VIP_ACCEPT', { targetPeerId: friend.id }));
      toast(`★ VIP active with ${friend.displayName}!`);
    } else if (friend.vipStatus === 'VIP') {
      if (confirm(`Remove VIP status with ${friend.displayName}?`)) {
        friend.vipStatus = 'NONE';
        await Store.putOne('friends', friend);
        await sendRelayEnvelope(friend.id, buildEnvelope('VIP_REVOKE', { targetPeerId: friend.id }));
      }
    } else {
      friend.vipStatus = 'PENDING_OUTGOING';
      await Store.putOne('friends', friend);
      await sendRelayEnvelope(friend.id, buildEnvelope('VIP_REQUEST', { targetPeerId: friend.id }));
      toast(`★ VIP request sent to ${friend.displayName}`);
    }
    render();
  };

  root.querySelector('#btn-clear-chat').onclick = async () => {
    if (!confirm('Clear all local messages in this chat?')) return;
    for (const m of list) await Store.deleteOne(isGroup ? 'groupMessages' : 'messages', m.id);
    if (isGroup) state.groupMessages = state.groupMessages.filter((m) => m.groupId !== targetId);
    else state.messages = state.messages.filter((m) => m.peerId !== targetId);
    toast('Chat cleared');
    render();
  };

  const inputEl = root.querySelector('#chat-input');
  async function handleSend() {
    const txt = inputEl.value.trim();
    if (!txt) return;
    state.attachTrayOpen = false;
    state.stickerTrayOpen = false;
    if (state.editingMsg) {
      const targetEdit = state.editingMsg;
      state.editingMsg = null;
      await editSentMessage(targetId, isGroup, targetEdit.id, txt);
      return;
    }
    inputEl.value = '';
    if (isStandaloneGifOrStickerUrl(txt)) {
      toast('Fetching animated GIF...');
      const gifFile = await fetchGifUrlAsFile(txt);
      if (gifFile) {
        const isWebpSticker = gifFile.type === 'image/webp' && txt.toLowerCase().includes('sticker');
        await sendEncryptedMediaFile(targetId, isGroup, gifFile, 'SHARED_IMAGE', 0, isWebpSticker);
        return;
      }
    }
    if (isGroup) await sendGroupMessage(targetId, 'TEXT', txt);
    else await send1to1Message(targetId, 'TEXT', txt);
  }
  root.querySelector('#btn-send-msg').onclick = handleSend;
  inputEl.onkeydown = (e) => { if (e.key === 'Enter') handleSend(); };
  inputEl.addEventListener('paste', async (e) => {
    const cd = e.clipboardData;
    if (!cd) return;
    let imgFile = null;
    if (cd.files && cd.files.length > 0) {
      imgFile = Array.from(cd.files).find((f) => String(f.type || '').startsWith('image/'));
    }
    if (!imgFile && cd.items) {
      for (const it of Array.from(cd.items)) {
        if (it.kind === 'file' && String(it.type || '').startsWith('image/')) {
          imgFile = it.getAsFile();
          if (imgFile) break;
        }
      }
    }
    if (imgFile) {
      e.preventDefault();
      state.attachTrayOpen = false;
      state.stickerTrayOpen = false;
      const ext = imgFile.type === 'image/gif' ? 'gif' : imgFile.type === 'image/webp' ? 'webp' : imgFile.type === 'image/png' ? 'png' : 'jpg';
      const namedFile = imgFile.name && imgFile.name !== 'image.png'
        ? imgFile
        : new File([imgFile], `${ext === 'gif' ? 'gif' : ext === 'webp' ? 'sticker' : 'image'}_${Date.now()}.${ext}`, { type: imgFile.type });
      const isSticker = namedFile.type === 'image/webp' || namedFile.name.toLowerCase().startsWith('sticker_');
      await sendEncryptedMediaFile(targetId, isGroup, namedFile, 'SHARED_IMAGE', 0, isSticker);
    }
  });

  // Tap any text message (incoming or outgoing) for Copy, Forward, and Edit (5m window)
  root.querySelectorAll('[data-text-msg]').forEach((el) => {
    el.onclick = () => {
      const sel = window.getSelection ? String(window.getSelection()) : '';
      if (sel.length > 0) return;
      const m = list.find((x) => x.id === el.dataset.textMsg);
      if (m && m.messageType === 'TEXT') {
        openTextMessageActionsModal(m, isGroup, targetId);
      }
    };
  });

  // Attachment tray handlers
  const mediaInput = root.querySelector('#hidden-media-input');
  const fileInput = root.querySelector('#hidden-file-input');
  mediaInput.onchange = async () => {
    if (mediaInput.files?.[0]) {
      state.attachTrayOpen = false;
      await sendEncryptedMediaFile(targetId, isGroup, mediaInput.files[0]);
    }
  };
  fileInput.onchange = async () => {
    if (fileInput.files?.[0]) {
      state.attachTrayOpen = false;
      await sendEncryptedMediaFile(targetId, isGroup, fileInput.files[0], 'SHARED_FILE');
    }
  };
  root.querySelector('#att-photo')?.addEventListener('click', () => mediaInput.click());
  root.querySelector('#att-file')?.addEventListener('click', () => fileInput.click());
  root.querySelector('#att-loc')?.addEventListener('click', () => { state.attachTrayOpen = false; openLocationShareModal(targetId, isGroup); });
  root.querySelector('#att-trip')?.addEventListener('click', () => { state.attachTrayOpen = false; state.activeOverlay = { type: 'trip', groupId: targetId }; render(); });
  root.querySelector('#att-task')?.addEventListener('click', () => { state.attachTrayOpen = false; openShareTaskModal(targetId, isGroup); });
  root.querySelector('#att-note')?.addEventListener('click', () => { state.attachTrayOpen = false; openShareNoteModal(targetId, isGroup); });
  root.querySelector('#att-rem')?.addEventListener('click', () => { state.attachTrayOpen = false; openSendReminderModal(targetId, isGroup); });

  // Bubble action handlers (Import task/note/reminder, Open Trip Map)
  root.querySelectorAll('[data-import-task]').forEach((b) => {
    b.onclick = async () => {
      const m = list.find((x) => x.id === b.dataset.importTask);
      if (m && await importSharedTaskJson(m.payloadJson)) {
        m.actionState = 'ACCEPTED';
        await Store.putOne(isGroup ? 'groupMessages' : 'messages', m);
        toast('Task added to your Calendar!');
        render();
      }
    };
  });
  root.querySelectorAll('[data-import-note]').forEach((b) => {
    b.onclick = async () => {
      const m = list.find((x) => x.id === b.dataset.importNote);
      if (m && await importSharedNoteJson(m.payloadJson)) {
        m.actionState = 'ACCEPTED';
        await Store.putOne(isGroup ? 'groupMessages' : 'messages', m);
        toast('Note saved to your Notes!');
        render();
      }
    };
  });
  root.querySelectorAll('[data-import-rem]').forEach((b) => {
    b.onclick = async () => {
      const m = list.find((x) => x.id === b.dataset.importRem);
      if (m && await importFriendReminderJson(m.payloadJson, isGroup ? m.senderName : friend.displayName)) {
        m.actionState = 'ACCEPTED';
        await Store.putOne(isGroup ? 'groupMessages' : 'messages', m);
        toast('Reminder scheduled!');
        render();
      }
    };
  });
  root.querySelectorAll('[data-open-trip-card]').forEach((b) => {
    b.onclick = () => { state.activeOverlay = { type: 'trip', groupId: targetId }; render(); };
  });
}

async function hydrateBubbleMedia(root, msg) {
  const slot = root.querySelector(`[data-media-slot="${msg.id}"]`);
  if (!slot) return;
  let url = state.blobUrls[msg.id];
  if (!url) {
    url = await Store.getMediaBlobUrl(msg.id);
    if (url) state.blobUrls[msg.id] = url;
  }
  if (!url) return;
  const meta = Proto.decodeSharedMedia(msg.payloadJson) || {};
  const lowerName = String(meta.fileName || '').toLowerCase();
  const lowerMime = String(meta.mimeType || '').toLowerCase();
  const isSticker = String(meta.caption || '').toUpperCase() === 'STICKER'
    || lowerName.startsWith('sticker_')
    || lowerMime === 'image/webp'
    || lowerName.endsWith('.webp');
  const isGif = lowerMime === 'image/gif' || lowerName.endsWith('.gif');
  if (msg.messageType === 'SHARED_IMAGE') {
    if (isSticker) {
      slot.innerHTML = `<img src="${url}" alt="Sticker" style="width:156px;height:156px;object-fit:contain;background:transparent;cursor:pointer;display:block;" onclick="window.open('${url}','_blank')" />`;
    } else if (isGif) {
      slot.innerHTML = `<div style="position:relative;display:inline-block;width:100%;">
        <img src="${url}" alt="GIF" style="width:100%;max-height:230px;object-fit:cover;border-radius:10px;cursor:pointer;display:block;" onclick="window.open('${url}','_blank')" />
        <span style="position:absolute;top:6px;left:6px;background:rgba(0,0,0,0.68);color:#fff;font-size:10px;font-weight:800;padding:2px 6px;border-radius:6px;">GIF</span>
      </div>`;
    } else {
      slot.innerHTML = `<img src="${url}" style="width:100%;max-height:220px;object-fit:cover;border-radius:10px;cursor:pointer;" onclick="window.open('${url}','_blank')" />`;
    }
  } else if (msg.messageType === 'SHARED_VIDEO') {
    slot.innerHTML = `<video src="${url}" controls playsinline style="width:100%;max-height:220px;border-radius:10px;"></video>`;
  } else if (msg.messageType === 'SHARED_VOICE_NOTE') {
    slot.innerHTML = `<audio src="${url}" controls style="width:100%;height:36px;"></audio>`;
  } else {
    slot.innerHTML = `<a href="${url}" download="${esc(meta.fileName || 'file')}" class="btn btn-ghost btn-sm">⬇ Download ${esc(meta.fileName || 'File')}</a>`;
  }
}

function renderChatBubbleHtml(m, isGroup) {
  const out = m.direction === 'OUTGOING';
  const editable = out && m.messageType === 'TEXT' && (Date.now() - m.createdAtEpochMs <= Proto.EDIT_WINDOW_MS);
  const dirLabel = out ? '↗ Sent' : '↙ Received';
  let content = '';

  if (m.messageType === 'TEXT') {
    const rawTxt = String(m.bodyText || '').trim();
    if (/^https?:\/\/\S+\.(gif|webp)(\?\S*)?$/i.test(rawTxt)) {
      content = `<div style="position:relative;">
        <img src="${esc(rawTxt)}" alt="GIF" style="width:100%;max-width:240px;max-height:220px;object-fit:cover;border-radius:10px;display:block;" />
        <span style="position:absolute;top:6px;left:6px;background:rgba(0,0,0,0.68);color:#fff;font-size:10px;font-weight:800;padding:2px 6px;border-radius:6px;">GIF</span>
      </div>`;
    } else {
      content = `<div class="bubble-text">${esc(m.bodyText)}</div>`;
    }
  } else if (m.messageType === 'SHARED_TASK') {
    const p = Proto.decodeSharedTask(m.payloadJson);
    content = `<div class="bubble-tag">${dirLabel} Task</div>
      <strong>${esc(p?.title || m.bodyText)}</strong>
      <div style="font-size:12px;opacity:0.85;margin-top:2px;">${p ? `${esc(p.label)} • ${esc(p.scheduledDate)}` : ''}</div>
      ${!out ? (m.actionState === 'NONE' ? `<button class="btn btn-secondary btn-sm" style="margin-top:6px;" data-import-task="${m.id}">+ Import Task</button>`
        : `<div style="font-size:11.5px;font-weight:800;margin-top:4px;">${m.actionState === 'AUTO_ADDED' ? '★ VIP Auto-Added' : '✓ Imported'}</div>`) : ''}`;
  } else if (m.messageType === 'SHARED_NOTE') {
    const p = Proto.decodeSharedNote(m.payloadJson);
    content = `<div class="bubble-tag">${dirLabel} Note</div>
      <strong>${esc(p?.title || m.bodyText)}</strong>
      <div style="font-size:12.5px;opacity:0.9;margin-top:3px;">${esc((p?.contentText || '').slice(0, 180))}</div>
      ${!out && m.actionState === 'NONE' ? `<button class="btn btn-secondary btn-sm" style="margin-top:6px;" data-import-note="${m.id}">Save Note</button>` : ''}`;
  } else if (m.messageType === 'FRIEND_REMINDER') {
    const p = Proto.decodeFriendReminder(m.payloadJson);
    content = `<div class="bubble-tag">${dirLabel} Reminder</div>
      <strong>⏰ ${esc(p?.title || m.bodyText)}</strong>
      <div style="font-size:12px;opacity:0.85;">${p ? `${esc(p.date)} • ${Proto.formatMinutesToTime(p.reminderTimeMinutes)}` : ''}</div>
      ${!out ? (m.actionState === 'NONE' ? `<button class="btn btn-amber btn-sm" style="margin-top:6px;" data-import-rem="${m.id}">Accept Reminder</button>`
        : `<div style="font-size:11.5px;font-weight:800;margin-top:4px;">${m.actionState === 'AUTO_ADDED' ? '★ VIP Auto-Scheduled' : '✓ Scheduled'}</div>`) : ''}`;
  } else if (m.messageType === 'SHARED_LOCATION') {
    const loc = Proto.decodeSharedLocation(m.payloadJson);
    const live = Proto.isLocationCurrentlyLive(loc);
    const mapsHref = loc ? `https://www.google.com/maps/search/?api=1&query=${loc.latitude},${loc.longitude}` : '#';
    content = `<div class="bubble-tag">${live ? '🔴 LIVE Location' : `${dirLabel} Location Marker`}</div>
      <div class="map-box" style="height:125px;margin:4px 0 6px;" data-mini-loc="${m.id}"></div>
      <strong>${esc(loc?.label || 'Pinned Location')}</strong>
      ${loc?.note ? `<div style="font-size:12px;opacity:0.88;">${esc(loc.note)}</div>` : ''}
      <div style="margin-top:6px;"><a href="${mapsHref}" target="_blank" rel="noopener" class="btn btn-secondary btn-sm" style="text-decoration:none;">➤ Navigate in Maps</a></div>`;
  } else if (m.messageType === 'SHARED_TRIP') {
    const trip = Proto.decodeTripPlan(m.payloadJson);
    const count = trip?.stops?.length || 0;
    const photos = (trip?.stops || []).reduce((a, s) => a + (s.media?.length || 0), 0);
    const notes = (trip?.stops || []).reduce((a, s) => a + (s.notes?.length || 0) + (s.note ? 1 : 0), 0);
    content = `<div class="bubble-tag">🗺️ ${dirLabel} Trip Map Plan</div>
      ${count > 0 ? `<div class="map-box" style="height:130px;margin:4px 0 6px;" data-mini-trip="${m.id}"></div>` : ''}
      <strong>${esc(trip?.tripTitle || 'Group Trip Plan')}</strong>
      <div style="font-size:12px;opacity:0.88;">${count} stops${count >= 2 ? ` • ${Proto.formatDistance(Proto.totalTripDistanceKm(trip.stops))}` : ''}${photos ? ` • 📷 ${photos}` : ''}${notes ? ` • 💬 ${notes}` : ''}</div>
      <button class="btn btn-secondary btn-sm" style="margin-top:6px;" data-open-trip-card="1">Open Collaborative Trip Map</button>`;
  } else {
    content = `<div class="bubble-tag">${dirLabel} Media</div><div data-media-slot="${m.id}" style="margin:4px 0;">${esc(m.bodyText)}</div>`;
  }

  let tickHtml = '';
  if (out) {
    const rawStatus = m.deliveryStatus || 'SENT';
    const effStatus = (rawStatus === 'READ' && !readReceiptsEnabled()) ? 'DELIVERED' : rawStatus;
    if (effStatus === 'READ') tickHtml = `<span class="tick-read" title="Read">✓✓</span>`;
    else if (effStatus === 'DELIVERED') tickHtml = `<span class="tick-delivered" title="Delivered">✓✓</span>`;
    else if (effStatus === 'SENT') tickHtml = `<span class="tick-sent" title="Sent">✓</span>`;
    else tickHtml = `<span class="tick-sent" title="Pending">🕒</span>`;
  }

  return `<div class="bubble-row ${out ? 'out' : 'in'}">
    <div class="bubble ${out ? 'out' : 'in'}" ${m.messageType === 'TEXT' ? `data-text-msg="${m.id}" style="cursor:pointer;"` : ''}>
      ${!out && isGroup ? `<div style="font-size:11px;font-weight:800;color:var(--primary);margin-bottom:2px;">${esc(m.senderName)}</div>` : ''}
      ${content}
      <div class="bubble-meta"><span>${editable ? '✎ ' : ''}${m.editedAtEpochMs ? 'Edited • ' : ''}${formatClock(m.createdAtEpochMs)}</span>${tickHtml}</div>
    </div>
  </div>`;
}

async function copyTextToClipboard(text) {
  try {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      await navigator.clipboard.writeText(text);
      return true;
    }
  } catch {}
  try {
    const ta = document.createElement('textarea');
    ta.value = text;
    ta.setAttribute('readonly', '');
    ta.style.position = 'fixed';
    ta.style.opacity = '0';
    document.body.appendChild(ta);
    ta.select();
    const ok = document.execCommand('copy');
    document.body.removeChild(ta);
    return ok;
  } catch {
    return false;
  }
}

function formatForwardedText(rawText) {
  const clean = String(rawText || '').trim();
  return clean.startsWith('↪ Forwarded:\n') ? clean : `↪ Forwarded:\n${clean}`;
}

function openTextMessageActionsModal(msg, isGroup, targetId) {
  const canEdit = msg.direction === 'OUTGOING'
    && msg.messageType === 'TEXT'
    && (Date.now() - msg.createdAtEpochMs <= Proto.EDIT_WINDOW_MS);
  const sheet = showModal(`
    <h2>Message Options</h2>
    <div style="background:var(--surface-2);border-radius:12px;padding:10px 12px;font-size:13.5px;white-space:pre-wrap;word-break:break-word;max-height:140px;overflow-y:auto;margin-bottom:12px;user-select:text;-webkit-user-select:text;">${esc(msg.bodyText)}</div>
    <div class="col" style="gap:8px;">
      <button class="btn btn-primary" id="msg-act-copy" style="width:100%;">📋 Copy Text</button>
      <button class="btn btn-secondary" id="msg-act-forward" style="width:100%;">↪ Forward to Contact or Group</button>
      ${canEdit ? `<button class="btn btn-ghost" id="msg-act-edit" style="width:100%;">✎ Edit Message</button>` : ''}
      <button class="btn btn-outline" id="msg-act-close" style="width:100%;">Close</button>
    </div>
  `);
  sheet.querySelector('#msg-act-copy').onclick = async () => {
    const ok = await copyTextToClipboard(msg.bodyText);
    closeModal();
    toast(ok ? 'Copied to clipboard' : 'Select text to copy');
  };
  sheet.querySelector('#msg-act-forward').onclick = () => {
    closeModal();
    openForwardMessageModal(msg.bodyText);
  };
  const editBtn = sheet.querySelector('#msg-act-edit');
  if (editBtn) editBtn.onclick = () => {
    closeModal();
    state.editingMsg = { id: msg.id, bodyText: msg.bodyText, isGroup, targetId };
    render();
  };
  sheet.querySelector('#msg-act-close').onclick = closeModal;
}

function openForwardMessageModal(rawText) {
  const acceptedFriends = state.friends.filter((f) => f.status === 'ACCEPTED');
  const allGroups = state.groups || [];
  const selectedPeers = new Set();
  const selectedGroups = new Set();

  const sheet = showModal(`
    <h2>Forward Message</h2>
    <div style="background:var(--surface-2);border-radius:10px;padding:8px 10px;font-size:12.5px;color:var(--muted);white-space:pre-wrap;word-break:break-word;max-height:80px;overflow-y:auto;margin-bottom:10px;">${esc(rawText)}</div>
    ${acceptedFriends.length + allGroups.length > 4 ? `<input class="input" id="fwd-search" placeholder="Search contacts or groups..." style="margin-bottom:10px;" />` : ''}
    <div id="fwd-targets" class="col" style="max-height:260px;overflow-y:auto;margin-bottom:12px;"></div>
    <div class="row">
      <button class="btn btn-ghost grow" id="fwd-cancel">Cancel</button>
      <button class="btn btn-primary grow" id="fwd-send" disabled>Forward</button>
    </div>
  `);

  const targetsEl = sheet.querySelector('#fwd-targets');
  const sendBtn = sheet.querySelector('#fwd-send');
  const searchInput = sheet.querySelector('#fwd-search');

  function updateSendBtn() {
    const n = selectedPeers.size + selectedGroups.size;
    sendBtn.disabled = n === 0;
    sendBtn.textContent = n > 1 ? `Forward (${n})` : 'Forward';
  }

  function renderTargets() {
    const q = (searchInput?.value || '').trim().toLowerCase();
    const fList = acceptedFriends.filter((f) => !q || f.displayName.toLowerCase().includes(q) || f.handle.toLowerCase().includes(q));
    const gList = allGroups.filter((g) => !q || g.name.toLowerCase().includes(q));

    if (!fList.length && !gList.length) {
      targetsEl.innerHTML = `<div style="font-size:12.5px;color:var(--muted);padding:8px;">No contacts or groups available.</div>`;
      return;
    }

    let html = '';
    if (fList.length) {
      html += `<div style="font-size:11px;font-weight:800;color:var(--primary);margin:2px 2px;">CONTACTS</div>`;
      html += fList.map((f) => `<label class="between" style="padding:8px 10px;background:var(--surface-2);border-radius:10px;cursor:pointer;">
        <span><strong>${esc(f.displayName)}</strong> <small style="color:var(--muted);">${esc(f.handle)}</small></span>
        <input type="checkbox" data-fwd-peer="${f.id}" ${selectedPeers.has(f.id) ? 'checked' : ''} />
      </label>`).join('');
    }
    if (gList.length) {
      html += `<div style="font-size:11px;font-weight:800;color:var(--secondary);margin:6px 2px 2px;">GROUP CHATS</div>`;
      html += gList.map((g) => `<label class="between" style="padding:8px 10px;background:var(--surface-2);border-radius:10px;cursor:pointer;">
        <span>👥 <strong>${esc(g.name)}</strong> <small style="color:var(--muted);">${(g.members || []).length} members</small></span>
        <input type="checkbox" data-fwd-group="${g.id}" ${selectedGroups.has(g.id) ? 'checked' : ''} />
      </label>`).join('');
    }
    targetsEl.innerHTML = html;

    targetsEl.querySelectorAll('[data-fwd-peer]').forEach((cb) => {
      cb.onchange = () => {
        if (cb.checked) selectedPeers.add(cb.dataset.fwdPeer);
        else selectedPeers.delete(cb.dataset.fwdPeer);
        updateSendBtn();
      };
    });
    targetsEl.querySelectorAll('[data-fwd-group]').forEach((cb) => {
      cb.onchange = () => {
        if (cb.checked) selectedGroups.add(cb.dataset.fwdGroup);
        else selectedGroups.delete(cb.dataset.fwdGroup);
        updateSendBtn();
      };
    });
  }

  if (searchInput) searchInput.oninput = renderTargets;
  renderTargets();
  sheet.querySelector('#fwd-cancel').onclick = closeModal;
  sendBtn.onclick = async () => {
    const peerIds = [...selectedPeers];
    const groupIds = [...selectedGroups];
    const total = peerIds.length + groupIds.length;
    if (!total) return;
    const payloadText = formatForwardedText(rawText);
    closeModal();
    for (const pid of peerIds) await send1to1Message(pid, 'TEXT', payloadText);
    for (const gid of groupIds) await sendGroupMessage(gid, 'TEXT', payloadText);
    const label = total === 1
      ? (peerIds[0] ? (acceptedFriends.find((f) => f.id === peerIds[0])?.displayName || 'contact')
        : (allGroups.find((g) => g.id === groupIds[0])?.name || 'group'))
      : `${total} chats`;
    toast(`Forwarded to ${label}`);
  };
}

// --- COLLABORATIVE GROUP TRIP PLANNER MAP OVERLAY (Full Parity with Android!) ---

function renderTripPlannerOverlay(root, groupId) {
  const grp = state.groups.find((g) => g.id === groupId);
  if (!grp) { state.activeOverlay = null; render(); return; }
  const plan = Proto.decodeTripPlan(grp.tripPlanJson) || {
    groupId: grp.id,
    tripTitle: `${grp.name} Trip`,
    tripDateText: '',
    tripNotes: '',
    stops: []
  };
  const totalKm = Proto.totalTripDistanceKm(plan.stops);
  const liveShare = state.liveShares[groupId];

  // Collect active live locations from group messages
  const livePins = [];
  const seenSenders = new Set();
  const groupMsgs = state.groupMessages.filter((m) => m.groupId === groupId && m.messageType === 'SHARED_LOCATION').slice().reverse();
  for (const m of groupMsgs) {
    if (seenSenders.has(m.senderId)) continue;
    const loc = Proto.decodeSharedLocation(m.payloadJson);
    if (Proto.isLocationCurrentlyLive(loc)) {
      seenSenders.add(m.senderId);
      livePins.push({ id: `live_${m.senderId}`, latitude: loc.latitude, longitude: loc.longitude, label: `🔴 ${m.senderName}`, badgeText: '●', color: '#E03131', isLive: true });
    }
  }

  root.innerHTML = `
    <header class="topbar">
      <div class="row grow">
        <button class="btn btn-ghost btn-sm" id="trip-back">←</button>
        <div class="grow" id="trip-edit-header" style="cursor:pointer;">
          <div style="font-weight:800;font-size:16px;">${esc(plan.tripTitle)} ✎</div>
          <div class="sub">${plan.stops.length} stops${plan.stops.length >= 2 ? ` • ${Proto.formatDistance(totalKm)}` : ''}${plan.tripDateText ? ` • ${esc(plan.tripDateText)}` : ''}</div>
        </div>
      </div>
      <button class="btn btn-primary btn-sm" id="trip-share-chat">Share</button>
    </header>

    <div style="padding:8px 12px 4px;display:flex;gap:6px;background:var(--surface);border-bottom:1px solid var(--border);">
      <input class="input grow" id="trip-search" placeholder="Search place, address, or Google Maps link..." />
      <button class="btn btn-primary btn-sm" id="trip-search-go">🔍</button>
      <a class="btn btn-ghost btn-sm" id="trip-gmaps-link" href="https://maps.google.com" target="_blank" rel="noopener" style="text-decoration:none;">Maps ↗</a>
    </div>
    <div id="trip-search-results"></div>

    <div style="padding:6px 12px 4px;">
      <div class="map-box" style="height:230px;" id="trip-map-canvas"></div>
    </div>
    <div id="trip-found-banner"></div>

    <div class="row" style="padding:4px 12px 6px;">
      <button class="btn btn-outline btn-sm grow" id="trip-add-center">+ Add Stop</button>
      <button class="btn btn-outline btn-sm" id="trip-info-btn">📝 Trip Info</button>
      <button class="btn btn-sm grow ${liveShare ? 'btn-danger' : 'btn-secondary'}" id="trip-live-btn">${liveShare ? 'Stop Live' : '◎ Live GPS'}</button>
    </div>

    ${plan.tripNotes ? `<div style="margin:0 12px 6px;padding:7px 10px;border-radius:10px;background:color-mix(in srgb,var(--tertiary) 12%,var(--surface));font-size:12.5px;cursor:pointer;" id="trip-notes-strip">📝 ${esc(plan.tripNotes)}</div>` : ''}

    <div class="content" style="padding-top:4px;">
      ${plan.stops.length === 0 ? `<div class="card" style="text-align:center;color:var(--muted);">Search any place, address, or paste a Google Maps link above — or tap the map to drop stops. Anyone in <strong>${esc(grp.name)}</strong> can edit notes, schedules, links &amp; photos.</div>`
        : plan.stops.map((s, idx) => {
          const noteCount = (s.notes?.length || 0) + (s.note ? 1 : 0);
          const latestNote = s.notes?.slice(-1)[0] ? `${s.notes.slice(-1)[0].authorName}: ${s.notes.slice(-1)[0].text}` : s.note;
          return `<div class="card" data-stop-card="${s.id}" style="cursor:pointer;">
            <div class="between" style="align-items:flex-start;">
              <div class="row grow" style="align-items:flex-start;">
                <div style="width:28px;height:28px;border-radius:99px;background:${CAT_COLORS[s.category] || '#3B5BDB'};color:#fff;font-weight:800;font-size:12px;display:flex;align-items:center;justify-content:center;flex-shrink:0;">${idx + 1}</div>
                <div class="grow">
                  <strong>${esc(s.name)}</strong>
                  <div style="font-size:11.5px;font-weight:700;color:${CAT_COLORS[s.category] || '#3B5BDB'};">
                    ${esc(s.category)}${s.timeText ? ` • 🕒 ${esc(s.timeText)}` : ''}${s.lastEditedByName || s.addedByName ? ` • ${esc(s.lastEditedByName || s.addedByName)}` : ''}
                  </div>
                  ${s.address ? `<div style="font-size:12px;color:var(--muted);">📍 ${esc(s.address)}</div>` : ''}
                </div>
              </div>
              <div class="row">
                ${plan.stops.length > 1 ? `<button class="btn btn-ghost btn-sm" data-move-up="${idx}" ${idx === 0 ? 'disabled' : ''}>↑</button>
                  <button class="btn btn-ghost btn-sm" data-move-dn="${idx}" ${idx === plan.stops.length - 1 ? 'disabled' : ''}>↓</button>` : ''}
                <a class="btn btn-ghost btn-sm" href="https://www.google.com/maps/search/?api=1&query=${s.latitude},${s.longitude}" target="_blank" rel="noopener" style="text-decoration:none;color:var(--emerald);" onclick="event.stopPropagation()">➤</a>
              </div>
            </div>
            ${s.media?.length ? `<div class="thumb-strip">${s.media.map((md) => `<img class="thumb-img" src="data:${esc(md.mimeType)};base64,${md.previewBase64}" onclick="event.stopPropagation();window.open(this.src,'_blank')" />`).join('')}</div>` : ''}
            ${s.links?.length ? `<div class="h-scroll" style="margin-top:4px;">${s.links.map((lk) => `<a class="chip" href="${esc(Proto.normalizeExternalUrl(lk.url))}" target="_blank" rel="noopener" style="text-decoration:none;color:var(--primary);" onclick="event.stopPropagation()">🔗 ${esc(lk.title)}</a>`).join('')}</div>` : ''}
            ${latestNote ? `<div style="font-size:12.5px;margin-top:4px;">💬 ${esc(latestNote)}</div>` : ''}
            <div class="between" style="margin-top:6px;font-size:11px;color:var(--muted);">
              <span>${noteCount ? `💬 ${noteCount} ` : ''}${s.media?.length ? `📷 ${s.media.length} ` : ''}${s.links?.length ? `🔗 ${s.links.length}` : 'Tap to edit notes, schedule, links & photos'}</span>
              <strong style="color:var(--primary);">Edit / View →</strong>
            </div>
          </div>`;
        }).join('')}
    </div>
  `;

  const initLat = plan.stops[0]?.latitude ?? 37.7749;
  const initLng = plan.stops[0]?.longitude ?? -122.4194;
  let searchPin = null;

  function buildMarkers() {
    const stopPins = plan.stops.map((s, idx) => ({
      id: s.id, latitude: s.latitude, longitude: s.longitude,
      label: `${idx + 1}. ${s.name}`, badgeText: String(idx + 1), color: CAT_COLORS[s.category] || '#3B5BDB'
    }));
    const extra = searchPin ? [{ id: 'search_preview', latitude: searchPin.latitude, longitude: searchPin.longitude, label: searchPin.name, badgeText: '★', color: '#E64980' }] : [];
    return [...stopPins, ...livePins, ...extra];
  }

  const map = createInteractiveMap(root.querySelector('#trip-map-canvas'), {
    centerLat: initLat,
    centerLng: initLng,
    initialZoom: plan.stops.length >= 2 ? 12 : 14,
    route: plan.stops.map((s) => [s.latitude, s.longitude]),
    markers: buildMarkers(),
    onRequestMyLocation: () => {
      if (!('geolocation' in navigator)) return toast('Geolocation unavailable');
      navigator.geolocation.getCurrentPosition((pos) => {
        map.setView(pos.coords.latitude, pos.coords.longitude, 15);
      }, () => toast('Location permission denied'));
    },
    onTapMarker: (m) => {
      if (m.id === 'search_preview' && searchPin) {
        openTripStopModal(groupId, plan, null, searchPin.latitude, searchPin.longitude, searchPin);
      } else {
        const stop = plan.stops.find((s) => s.id === m.id);
        if (stop) openTripStopModal(groupId, plan, stop, stop.latitude, stop.longitude);
      }
    },
    onTapCoordinate: (lat, lng) => {
      openTripStopModal(groupId, plan, null, lat, lng, null, true);
    }
  });
  state.activeMaps.push(map);

  // Search wiring
  const searchInput = root.querySelector('#trip-search');
  const resultsEl = root.querySelector('#trip-search-results');
  const foundBanner = root.querySelector('#trip-found-banner');
  let searchDebounce = null;

  async function runTripSearch() {
    const q = searchInput.value.trim();
    if (q.length < 2) { resultsEl.innerHTML = ''; return; }
    resultsEl.innerHTML = `<div class="search-dropdown" style="padding:10px;font-size:12.5px;color:var(--muted);">Searching "${esc(q)}"...</div>`;
    const c = map.getCenter();
    const res = await searchPlacesWeb(q, c.lat, c.lng);
    if (!res.length) {
      resultsEl.innerHTML = `<div class="search-dropdown" style="padding:10px;font-size:12.5px;color:var(--muted);">No matches found. Try an address, landmark, or paste a Google Maps link.</div>`;
      return;
    }
    resultsEl.innerHTML = `<div class="search-dropdown">${res.map((r, i) => `
      <div class="search-item" data-res-idx="${i}">
        <strong style="font-size:13.5px;">📍 ${esc(r.name)}</strong>
        <div style="font-size:11.5px;color:var(--muted);">${esc(r.address)}</div>
      </div>`).join('')}</div>`;
    resultsEl.querySelectorAll('[data-res-idx]').forEach((el) => {
      el.onclick = () => {
        searchPin = res[Number(el.dataset.resIdx)];
        resultsEl.innerHTML = '';
        map.setView(searchPin.latitude, searchPin.longitude, 15.8);
        map.setData({ markers: buildMarkers() });
        foundBanner.innerHTML = `<div class="card between" style="margin:4px 12px;padding:10px;background:color-mix(in srgb,var(--primary) 12%,var(--surface));">
          <div class="grow"><strong>${esc(searchPin.name)}</strong><div style="font-size:11.5px;color:var(--muted);">${esc(searchPin.address)}</div></div>
          <button class="btn btn-primary btn-sm" id="btn-add-found">+ Add Stop</button>
        </div>`;
        foundBanner.querySelector('#btn-add-found').onclick = () => {
          openTripStopModal(groupId, plan, null, searchPin.latitude, searchPin.longitude, searchPin);
        };
      };
    });
  }

  searchInput.oninput = () => {
    clearTimeout(searchDebounce);
    if (searchInput.value.trim().length >= 3) searchDebounce = setTimeout(runTripSearch, 450);
    else resultsEl.innerHTML = '';
  };
  searchInput.onkeydown = (e) => { if (e.key === 'Enter') runTripSearch(); };
  root.querySelector('#trip-search-go').onclick = runTripSearch;

  root.querySelector('#trip-back').onclick = () => { state.activeOverlay = { type: 'group', groupId }; render(); };
  root.querySelector('#trip-share-chat').onclick = () => saveAndSyncTripPlan(groupId, plan, true);
  root.querySelector('#trip-edit-header').onclick = () => openTripDetailsModal(groupId, plan);
  root.querySelector('#trip-info-btn').onclick = () => openTripDetailsModal(groupId, plan);
  root.querySelector('#trip-notes-strip')?.addEventListener('click', () => openTripDetailsModal(groupId, plan));
  root.querySelector('#trip-add-center').onclick = () => {
    if (searchPin) openTripStopModal(groupId, plan, null, searchPin.latitude, searchPin.longitude, searchPin);
    else { const c = map.getCenter(); openTripStopModal(groupId, plan, null, c.lat, c.lng, null, true); }
  };
  root.querySelector('#trip-live-btn').onclick = () => {
    if (liveShare) return stopLiveLocation(groupId, true);
    if (!('geolocation' in navigator)) return toast('Geolocation unavailable');
    navigator.geolocation.getCurrentPosition(
      (pos) => startLiveLocation(groupId, true, `${plan.tripTitle} Live`, 60, pos.coords.latitude, pos.coords.longitude),
      () => toast('Allow location permission to share Live GPS')
    );
  };

  root.querySelectorAll('[data-stop-card]').forEach((card) => {
    card.onclick = () => {
      const stop = plan.stops.find((s) => s.id === card.dataset.stopCard);
      if (stop) {
        map.setView(stop.latitude, stop.longitude, 15.5);
        openTripStopModal(groupId, plan, stop, stop.latitude, stop.longitude);
      }
    };
  });
  root.querySelectorAll('[data-move-up]').forEach((b) => {
    b.onclick = (e) => {
      e.stopPropagation();
      const idx = Number(b.dataset.moveUp);
      if (idx <= 0) return;
      const arr = [...plan.stops];
      [arr[idx - 1], arr[idx]] = [arr[idx], arr[idx - 1]];
      saveAndSyncTripPlan(groupId, { ...plan, stops: arr }, false);
    };
  });
  root.querySelectorAll('[data-move-dn]').forEach((b) => {
    b.onclick = (e) => {
      e.stopPropagation();
      const idx = Number(b.dataset.moveDn);
      if (idx >= plan.stops.length - 1) return;
      const arr = [...plan.stops];
      [arr[idx + 1], arr[idx]] = [arr[idx], arr[idx + 1]];
      saveAndSyncTripPlan(groupId, { ...plan, stops: arr }, false);
    };
  });
}

// --- MODALS (Collaborative Trip Stop Editor, Location Picker, @Find, Create Group, Theme Builder) ---

function closeModal() { MODAL_ROOT.innerHTML = ''; }

function showModal(html) {
  MODAL_ROOT.innerHTML = `<div class="modal-backdrop" id="modal-bg"><div class="modal-sheet" onclick="event.stopPropagation()">${html}</div></div>`;
  MODAL_ROOT.querySelector('#modal-bg').onclick = closeModal;
  return MODAL_ROOT.querySelector('.modal-sheet');
}

function openTripStopModal(groupId, plan, existingStop, lat, lng, prefill = null, doReverse = false) {
  const me = state.settings.account.displayName || 'Member';
  let notes = structuredClone(existingStop?.notes || []);
  let links = structuredClone(existingStop?.links || []);
  let media = structuredClone(existingStop?.media || []);
  let cat = existingStop?.category || prefill?.suggestedCategory || 'Meetup';

  const sheet = showModal(`
    <div class="between">
      <h2>${existingStop ? 'Edit Spot (Collaborative)' : 'Add Trip Stop'}</h2>
      <a class="btn btn-secondary btn-sm" href="https://www.google.com/maps/search/?api=1&query=${lat},${lng}" target="_blank" rel="noopener" style="text-decoration:none;">➤ Maps</a>
    </div>
    <div id="ts-addr-status" style="font-size:12px;color:var(--primary);margin-bottom:6px;">
      ${doReverse ? 'Looking up street address...' : `📍 ${esc(existingStop?.address || prefill?.address || Proto.formatCoordinates(lat, lng))}`}
    </div>

    <div class="between" style="margin-top:6px;">
      <strong style="font-size:13px;">Spot Photos (${media.length}/4)</strong>
      <button class="btn btn-ghost btn-sm" id="ts-add-photo">📷 Attach Photo</button>
      <input type="file" id="ts-photo-input" accept="image/*" class="hidden" />
    </div>
    <div class="thumb-strip" id="ts-media-strip"></div>

    <label class="field-label">Stop Name</label>
    <input class="input" id="ts-name" value="${esc(existingStop?.name || prefill?.name || '')}" placeholder="e.g., Ferry Building" />
    <label class="field-label">Street Address</label>
    <input class="input" id="ts-addr" value="${esc(existingStop?.address || prefill?.address || '')}" placeholder="Street address" />

    <label class="field-label">Category</label>
    <div class="h-scroll" id="ts-cats">
      ${Object.keys(CAT_COLORS).map((c) => `<button type="button" class="chip ${cat === c ? 'active' : ''}" data-cat="${c}">${c}</button>`).join('')}
    </div>

    <label class="field-label">Time Schedule</label>
    <div class="h-scroll" style="margin-bottom:6px;">
      ${['Day 1', 'Day 2', 'Day 3', 'Day 4'].map((d) => `<button type="button" class="chip" data-day="${d}">${d}</button>`).join('')}
    </div>
    <input class="input" id="ts-time" value="${esc(existingStop?.timeText || '')}" placeholder="e.g., Day 1 • 10:30 AM – 12:00 PM" />

    <label class="field-label">Links &amp; Bookings</label>
    <div id="ts-links-list" class="col" style="margin-bottom:6px;"></div>
    <div class="row">
      <input class="input" id="ts-link-title" placeholder="Label (Menu)" style="max-width:36%;" />
      <input class="input grow" id="ts-link-url" placeholder="https://..." />
      <button class="btn btn-ghost btn-sm" id="ts-add-link">+</button>
    </div>

    <label class="field-label">Collaborative Spot Notes</label>
    <div id="ts-notes-list" class="col" style="margin-bottom:6px;"></div>
    <div class="row">
      <input class="input grow" id="ts-new-note" placeholder="Add a note, tip, parking info..." />
      <button class="btn btn-primary btn-sm" id="ts-add-note">Post</button>
    </div>

    <div class="between" style="margin-top:14px;">
      ${existingStop ? `<button class="btn btn-danger btn-sm" id="ts-delete">Remove</button>` : '<span></span>'}
      <div class="row">
        <button class="btn btn-ghost btn-sm" id="ts-cancel">Cancel</button>
        <button class="btn btn-primary btn-sm" id="ts-save">Save &amp; Sync</button>
      </div>
    </div>
  `);

  function renderSubLists() {
    sheet.querySelector('#ts-media-strip').innerHTML = media.length === 0
      ? `<span style="font-size:12px;color:var(--muted);">No photos yet — attach photos of this spot for quick view.</span>`
      : media.map((m) => `<div style="position:relative;flex-shrink:0;">
          <img class="thumb-img" src="data:${esc(m.mimeType)};base64,${m.previewBase64}" onclick="window.open(this.src,'_blank')" />
          <button type="button" data-rm-media="${m.id}" style="position:absolute;top:2px;right:2px;background:rgba(0,0,0,0.7);color:#fff;border:none;border-radius:99px;width:20px;height:20px;font-size:11px;cursor:pointer;">✕</button>
        </div>`).join('');
    sheet.querySelectorAll('[data-rm-media]').forEach((b) => {
      b.onclick = () => { media = media.filter((x) => x.id !== b.dataset.rmMedia); renderSubLists(); };
    });

    sheet.querySelector('#ts-links-list').innerHTML = links.map((l) => `<div class="between" style="padding:6px 10px;background:var(--surface-2);border-radius:10px;font-size:12.5px;">
      <a href="${esc(Proto.normalizeExternalUrl(l.url))}" target="_blank" rel="noopener" style="color:var(--primary);font-weight:700;text-decoration:none;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">🔗 ${esc(l.title)}</a>
      <button type="button" class="btn btn-ghost btn-sm" data-rm-link="${l.id}">✕</button>
    </div>`).join('');
    sheet.querySelectorAll('[data-rm-link]').forEach((b) => {
      b.onclick = () => { links = links.filter((x) => x.id !== b.dataset.rmLink); renderSubLists(); };
    });

    sheet.querySelector('#ts-notes-list').innerHTML = notes.map((n) => `<div class="between" style="padding:7px 10px;background:var(--surface-2);border-radius:10px;font-size:12.5px;">
      <div class="grow"><strong style="color:var(--secondary);font-size:11px;">${esc(n.authorName)}</strong><div>${esc(n.text)}</div></div>
      <button type="button" class="btn btn-ghost btn-sm" data-rm-note="${n.id}">✕</button>
    </div>`).join('');
    sheet.querySelectorAll('[data-rm-note]').forEach((b) => {
      b.onclick = () => { notes = notes.filter((x) => x.id !== b.dataset.rmNote); renderSubLists(); };
    });
  }
  renderSubLists();

  if (doReverse) {
    reverseGeocodeWeb(lat, lng).then((rev) => {
      if (!rev) return;
      const st = sheet.querySelector('#ts-addr-status');
      if (st) st.textContent = `📍 ${rev.address}`;
      const nm = sheet.querySelector('#ts-name');
      const ad = sheet.querySelector('#ts-addr');
      if (nm && !nm.value) nm.value = rev.name;
      if (ad && !ad.value) ad.value = rev.address;
    });
  }

  sheet.querySelectorAll('[data-cat]').forEach((b) => {
    b.onclick = () => {
      cat = b.dataset.cat;
      sheet.querySelectorAll('[data-cat]').forEach((x) => x.classList.toggle('active', x.dataset.cat === cat));
    };
  });
  sheet.querySelectorAll('[data-day]').forEach((b) => {
    b.onclick = () => {
      const inp = sheet.querySelector('#ts-time');
      const rest = inp.value.includes('•') ? inp.value.split('•').slice(1).join('•').trim() : inp.value.replace(/^Day\s*\d+/i, '').trim();
      inp.value = rest ? `${b.dataset.day} • ${rest}` : b.dataset.day;
    };
  });
  sheet.querySelector('#ts-add-photo').onclick = () => sheet.querySelector('#ts-photo-input').click();
  sheet.querySelector('#ts-photo-input').onchange = async (e) => {
    const f = e.target.files?.[0];
    if (!f || media.length >= 4) return;
    const dataUrl = await compressImageFileToDataUrl(f, 520, 0.72);
    if (dataUrl) {
      media.push({
        id: crypto.randomUUID().slice(0, 10),
        caption: sheet.querySelector('#ts-name').value.trim(),
        mimeType: 'image/jpeg',
        localPath: '',
        previewBase64: dataUrl.split(',')[1] || '',
        addedByName: me,
        createdAtEpochMs: Date.now()
      });
      renderSubLists();
    }
  };
  sheet.querySelector('#ts-add-link').onclick = () => {
    const rawUrl = sheet.querySelector('#ts-link-url').value.trim();
    if (!rawUrl) return;
    const url = Proto.normalizeExternalUrl(rawUrl);
    const title = sheet.querySelector('#ts-link-title').value.trim() || url.replace(/^https?:\/\//i, '').split('/')[0];
    links.push({ id: crypto.randomUUID().slice(0, 10), title, url, addedByName: me });
    sheet.querySelector('#ts-link-title').value = '';
    sheet.querySelector('#ts-link-url').value = '';
    renderSubLists();
  };
  sheet.querySelector('#ts-add-note').onclick = () => {
    const txt = sheet.querySelector('#ts-new-note').value.trim();
    if (!txt) return;
    notes.push({ id: crypto.randomUUID().slice(0, 10), authorName: me, text: txt, createdAtEpochMs: Date.now() });
    sheet.querySelector('#ts-new-note').value = '';
    renderSubLists();
  };
  sheet.querySelector('#ts-cancel').onclick = closeModal;
  sheet.querySelector('#ts-delete')?.addEventListener('click', () => {
    const next = plan.stops.filter((s) => s.id !== existingStop.id);
    closeModal();
    saveAndSyncTripPlan(groupId, { ...plan, stops: next }, false);
  });
  sheet.querySelector('#ts-save').onclick = () => {
    const pendingNote = sheet.querySelector('#ts-new-note').value.trim();
    if (pendingNote) notes.push({ id: crypto.randomUUID().slice(0, 10), authorName: me, text: pendingNote, createdAtEpochMs: Date.now() });
    const saved = {
      id: existingStop?.id || crypto.randomUUID(),
      name: sheet.querySelector('#ts-name').value.trim() || `${cat} Stop`,
      category: cat,
      latitude: existingStop?.latitude ?? lat,
      longitude: existingStop?.longitude ?? lng,
      address: sheet.querySelector('#ts-addr').value.trim(),
      note: existingStop?.note || '',
      timeText: sheet.querySelector('#ts-time').value.trim(),
      addedByName: existingStop?.addedByName || me,
      lastEditedByName: me,
      updatedAtEpochMs: Date.now(),
      notes,
      links,
      media
    };
    const nextStops = existingStop
      ? plan.stops.map((s) => (s.id === saved.id ? saved : s))
      : [...plan.stops, saved];
    closeModal();
    saveAndSyncTripPlan(groupId, { ...plan, stops: nextStops }, false);
  };
}

function openTripDetailsModal(groupId, plan) {
  const sheet = showModal(`
    <h2>Collaborative Trip Details</h2>
    <label class="field-label">Trip Name</label>
    <input class="input" id="td-title" value="${esc(plan.tripTitle)}" />
    <label class="field-label">Trip Dates</label>
    <input class="input" id="td-date" value="${esc(plan.tripDateText)}" placeholder="e.g., Dec 19–21" />
    <label class="field-label">Shared Trip Notes (packing, carpool, budget)</label>
    <textarea class="textarea" id="td-notes">${esc(plan.tripNotes || '')}</textarea>
    <div class="row" style="justify-content:flex-end;margin-top:12px;">
      <button class="btn btn-ghost btn-sm" id="td-cancel">Cancel</button>
      <button class="btn btn-primary btn-sm" id="td-save">Save &amp; Sync</button>
    </div>
  `);
  sheet.querySelector('#td-cancel').onclick = closeModal;
  sheet.querySelector('#td-save').onclick = () => {
    const next = {
      ...plan,
      tripTitle: sheet.querySelector('#td-title').value.trim() || plan.tripTitle,
      tripDateText: sheet.querySelector('#td-date').value.trim(),
      tripNotes: sheet.querySelector('#td-notes').value.trim()
    };
    closeModal();
    saveAndSyncTripPlan(groupId, next, false);
  };
}

function openLocationShareModal(targetId, isGroup) {
  let mode = 'marker';
  let lat = 37.7749;
  let lng = -122.4194;
  let dur = 30;
  const sheet = showModal(`
    <h2>Share Location</h2>
    <div class="row" style="margin-bottom:8px;">
      <button class="btn grow btn-primary" id="lm-marker">📍 Drop Pin Marker</button>
      <button class="btn grow btn-ghost" id="lm-live">🔴 Live Location</button>
    </div>
    <div id="lm-search-wrap" class="row" style="margin-bottom:6px;">
      <input class="input grow" id="lm-search" placeholder="Search address or Google Maps link..." />
      <button class="btn btn-primary btn-sm" id="lm-search-btn">🔍</button>
    </div>
    <div id="lm-res"></div>
    <div class="map-box" style="height:180px;margin-bottom:8px;" id="lm-map"></div>
    <label class="field-label">Place Label</label>
    <input class="input" id="lm-label" placeholder="e.g., Coffee Shop / On my way" />
    <div id="lm-note-wrap">
      <label class="field-label">Address / Details</label>
      <input class="input" id="lm-note" placeholder="Street address or parking info" />
    </div>
    <div id="lm-dur-wrap" class="hidden" style="margin-top:8px;">
      <label class="field-label">Live Duration</label>
      <div class="row">
        <button class="chip" data-dur="15">15m</button>
        <button class="chip active" data-dur="30">30m</button>
        <button class="chip" data-dur="60">1 hr</button>
      </div>
    </div>
    <div class="row" style="justify-content:flex-end;margin-top:12px;">
      <button class="btn btn-ghost btn-sm" id="lm-cancel">Cancel</button>
      <button class="btn btn-primary btn-sm" id="lm-send">Share Marker</button>
    </div>
  `);

  const map = createInteractiveMap(sheet.querySelector('#lm-map'), {
    centerLat: lat, centerLng: lng, initialZoom: 14,
    markers: [{ id: 'p', latitude: lat, longitude: lng, label: 'Pin', badgeText: '📍', color: '#3B5BDB' }],
    onRequestMyLocation: () => {
      navigator.geolocation?.getCurrentPosition(async (pos) => {
        lat = pos.coords.latitude; lng = pos.coords.longitude;
        map.setView(lat, lng, 15.5);
        map.setData({ markers: [{ id: 'p', latitude: lat, longitude: lng, label: 'My GPS', badgeText: '📍', color: '#3B5BDB' }] });
        const rev = await reverseGeocodeWeb(lat, lng);
        if (rev) {
          if (!sheet.querySelector('#lm-label').value) sheet.querySelector('#lm-label').value = rev.name;
          sheet.querySelector('#lm-note').value = rev.address;
        }
      });
    },
    onTapCoordinate: async (tLat, tLng) => {
      if (mode !== 'marker') return;
      lat = tLat; lng = tLng;
      map.setData({ markers: [{ id: 'p', latitude: lat, longitude: lng, label: 'Pin', badgeText: '📍', color: '#3B5BDB' }] });
      const rev = await reverseGeocodeWeb(lat, lng);
      if (rev) {
        sheet.querySelector('#lm-label').value = rev.name;
        sheet.querySelector('#lm-note').value = rev.address;
      }
    }
  });
  state.activeMaps.push(map);

  sheet.querySelector('#lm-search-btn').onclick = async () => {
    const q = sheet.querySelector('#lm-search').value.trim();
    const res = await searchPlacesWeb(q, lat, lng);
    const box = sheet.querySelector('#lm-res');
    box.innerHTML = res.length ? `<div class="search-dropdown" style="margin:0 0 6px;">${res.map((r, i) => `<div class="search-item" data-li="${i}"><strong>${esc(r.name)}</strong><div style="font-size:11px;color:var(--muted);">${esc(r.address)}</div></div>`).join('')}</div>` : '';
    box.querySelectorAll('[data-li]').forEach((el) => {
      el.onclick = () => {
        const picked = res[Number(el.dataset.li)];
        lat = picked.latitude; lng = picked.longitude;
        sheet.querySelector('#lm-label').value = picked.name;
        sheet.querySelector('#lm-note').value = picked.address;
        map.setView(lat, lng, 15.8);
        map.setData({ markers: [{ id: 'p', latitude: lat, longitude: lng, label: picked.name, badgeText: '📍', color: '#3B5BDB' }] });
        box.innerHTML = '';
      };
    });
  };
  sheet.querySelector('#lm-marker').onclick = () => {
    mode = 'marker';
    sheet.querySelector('#lm-marker').className = 'btn grow btn-primary';
    sheet.querySelector('#lm-live').className = 'btn grow btn-ghost';
    sheet.querySelector('#lm-search-wrap').classList.remove('hidden');
    sheet.querySelector('#lm-note-wrap').classList.remove('hidden');
    sheet.querySelector('#lm-dur-wrap').classList.add('hidden');
    sheet.querySelector('#lm-send').textContent = 'Share Marker';
  };
  sheet.querySelector('#lm-live').onclick = () => {
    mode = 'live';
    sheet.querySelector('#lm-live').className = 'btn grow btn-danger';
    sheet.querySelector('#lm-marker').className = 'btn grow btn-ghost';
    sheet.querySelector('#lm-search-wrap').classList.add('hidden');
    sheet.querySelector('#lm-note-wrap').classList.add('hidden');
    sheet.querySelector('#lm-dur-wrap').classList.remove('hidden');
    sheet.querySelector('#lm-send').textContent = `Start Live (${dur}m)`;
    navigator.geolocation?.getCurrentPosition((pos) => {
      lat = pos.coords.latitude; lng = pos.coords.longitude;
      map.setView(lat, lng, 15.5);
      map.setData({ markers: [{ id: 'p', latitude: lat, longitude: lng, label: 'My Live GPS', badgeText: '●', color: '#E03131', isLive: true }] });
    });
  };
  sheet.querySelectorAll('[data-dur]').forEach((b) => {
    b.onclick = () => {
      dur = Number(b.dataset.dur);
      sheet.querySelectorAll('[data-dur]').forEach((x) => x.classList.toggle('active', Number(x.dataset.dur) === dur));
      sheet.querySelector('#lm-send').textContent = `Start Live (${dur}m)`;
    };
  });
  sheet.querySelector('#lm-cancel').onclick = closeModal;
  sheet.querySelector('#lm-send').onclick = async () => {
    const label = sheet.querySelector('#lm-label').value.trim();
    const note = sheet.querySelector('#lm-note').value.trim();
    closeModal();
    if (mode === 'live') {
      await startLiveLocation(targetId, isGroup, label || 'Live Location', dur, lat, lng);
    } else {
      const payload = { latitude: lat, longitude: lng, label: label || 'Pinned Location', note, isLive: false };
      const body = `📍 ${payload.label} (${Proto.formatCoordinates(lat, lng)})`;
      if (isGroup) await sendGroupMessage(targetId, 'SHARED_LOCATION', body, Proto.encodeSharedLocation(payload));
      else await send1to1Message(targetId, 'SHARED_LOCATION', body, Proto.encodeSharedLocation(payload));
      toast('Location marker sent!');
    }
  };
}

function openFindFriendsModal() {
  const sheet = showModal(`
    <h2>@Find Friends on DayPulse</h2>
    <div class="row" style="margin-bottom:10px;">
      <input class="input grow" id="ff-q" placeholder="Search @handle, name, or DP-XXXX" />
      <button class="btn btn-primary btn-sm" id="ff-go">Search</button>
    </div>
    <div id="ff-list" class="col"></div>
    <div style="text-align:right;margin-top:10px;"><button class="btn btn-ghost btn-sm" id="ff-close">Close</button></div>
  `);
  sheet.querySelector('#ff-close').onclick = closeModal;
  async function searchDir() {
    const q = sheet.querySelector('#ff-q').value.trim();
    const resp = await apiFetch(`/api/directory?q=${encodeURIComponent(q)}&excludeUserId=${encodeURIComponent(state.settings.account.userId)}`);
    if (!resp.ok) { toast('Directory search failed'); return; }
    const data = await resp.json();
    const listEl = sheet.querySelector('#ff-list');
    if (!data.users?.length) {
      listEl.innerHTML = `<div style="font-size:13px;color:var(--muted);padding:10px;">No users found.</div>`;
      return;
    }
    listEl.innerHTML = data.users.map((u) => {
      const exists = state.friends.find((f) => f.id === u.userId);
      return `<div class="between" style="padding:8px 10px;background:var(--surface-2);border-radius:12px;">
        <div><strong>${esc(u.displayName)}</strong><div style="font-size:11.5px;color:var(--muted);">${esc(u.handle)} • ${esc(u.connectCode)} ${u.online ? '• ● Online' : ''}</div></div>
        ${exists ? `<span class="chip">${exists.status === 'ACCEPTED' ? 'Connected' : 'Pending'}</span>`
          : `<button class="btn btn-primary btn-sm" data-add-user="${u.userId}">Connect</button>`}
      </div>`;
    }).join('');
    listEl.querySelectorAll('[data-add-user]').forEach((b) => {
      b.onclick = async () => {
        const u = data.users.find((x) => x.userId === b.dataset.addUser);
        if (!u) return;
        const f = {
          id: u.userId, handle: u.handle, displayName: u.displayName,
          status: 'PENDING_OUTGOING', vipStatus: 'NONE', publicKeyBase64: u.publicKeyBase64 || ''
        };
        state.friends.push(f);
        await Store.putOne('friends', f);
        await sendRelayEnvelope(u.userId, buildEnvelope('FRIEND_REQUEST', { targetPeerId: u.userId }));
        b.textContent = 'Sent';
        b.disabled = true;
        toast(`Friend request sent to ${u.displayName}`);
        render();
      };
    });
  }
  sheet.querySelector('#ff-go').onclick = searchDir;
  sheet.querySelector('#ff-q').onkeydown = (e) => { if (e.key === 'Enter') searchDir(); };
  searchDir();
}

function openCreateGroupModal() {
  const accepted = state.friends.filter((f) => f.status === 'ACCEPTED');
  const selected = new Set();
  const sheet = showModal(`
    <h2>Create E2EE Group Chat</h2>
    <label class="field-label">Group Name</label>
    <input class="input" id="cg-name" placeholder="e.g., Weekend Roadtrip" />
    <label class="field-label">Select Friends (2+)</label>
    <div class="col" style="margin-bottom:10px;">
      ${accepted.map((f) => `<label class="between" style="padding:8px 10px;background:var(--surface-2);border-radius:10px;cursor:pointer;">
        <span><strong>${esc(f.displayName)}</strong> <small style="color:var(--muted);">${esc(f.handle)}</small></span>
        <input type="checkbox" data-pick-f="${f.id}" />
      </label>`).join('')}
    </div>
    <div class="row" style="justify-content:flex-end;">
      <button class="btn btn-ghost btn-sm" id="cg-cancel">Cancel</button>
      <button class="btn btn-primary btn-sm" id="cg-create">Create Group</button>
    </div>
  `);
  sheet.querySelector('#cg-cancel').onclick = closeModal;
  sheet.querySelectorAll('[data-pick-f]').forEach((cb) => {
    cb.onchange = () => { if (cb.checked) selected.add(cb.dataset.pickF); else selected.delete(cb.dataset.pickF); };
  });
  sheet.querySelector('#cg-create').onclick = async () => {
    const name = sheet.querySelector('#cg-name').value.trim();
    if (!name || selected.size < 2) { toast('Enter a group name and pick at least 2 friends'); return; }
    const acc = state.settings.account;
    const members = [
      { peerId: acc.userId, handle: acc.handle, displayName: acc.displayName, publicKeyBase64: acc.publicKeyBase64 },
      ...accepted.filter((f) => selected.has(f.id)).map((f) => ({ peerId: f.id, handle: f.handle, displayName: f.displayName, publicKeyBase64: f.publicKeyBase64 }))
    ];
    const groupId = `grp_${crypto.randomUUID().replace(/-/g, '').slice(0, 14)}`;
    const grp = { id: groupId, name, creatorId: acc.userId, members, tripPlanJson: '', updatedAtEpochMs: Date.now() };
    state.groups.unshift(grp);
    await Store.putOne('groups', grp);
    const metaJson = Proto.encodeGroupMeta({ groupId, name, creatorId: acc.userId, members, action: 'CREATE' });
    for (const m of members.filter((x) => x.peerId !== acc.userId)) {
      const key = await sharedKeyFor(m.peerId, m.publicKeyBase64);
      const msgId = crypto.randomUUID();
      const env = buildEnvelope('GROUP_META', {
        messageId: msgId,
        targetPeerId: m.peerId,
        bodyText: key ? await Crypto.encryptText(metaJson, key, `${msgId}|${acc.userId}`) : metaJson,
        isEncrypted: Boolean(key)
      });
      await sendRelayEnvelope(m.peerId, env);
    }
    closeModal();
    state.activeOverlay = { type: 'group', groupId };
    toast(`Group "${name}" created!`);
    render();
  };
}

function openShareTaskModal(targetId, isGroup) {
  const sheet = showModal(`
    <h2>Share a Task</h2>
    <div class="col">${state.tasks.length === 0 ? '<span style="color:var(--muted);">No tasks yet.</span>'
      : state.tasks.map((t) => `<button class="btn btn-ghost" style="justify-content:space-between;" data-st="${t.id}"><span>${esc(t.title)}</span><small>${esc(t.scheduledDate)}</small></button>`).join('')}</div>
  `);
  sheet.querySelectorAll('[data-st]').forEach((b) => {
    b.onclick = async () => {
      const t = state.tasks.find((x) => x.id === b.dataset.st);
      closeModal();
      if (!t) return;
      if (isGroup) await sendGroupMessage(targetId, 'SHARED_TASK', `Shared Task: ${t.title}`, Proto.encodeSharedTask(t));
      else await send1to1Message(targetId, 'SHARED_TASK', `Shared Task: ${t.title}`, Proto.encodeSharedTask(t));
      toast('Task shared!');
    };
  });
}

function openShareNoteModal(targetId, isGroup) {
  const sheet = showModal(`
    <h2>Share a Note</h2>
    <div class="col">${state.notes.length === 0 ? '<span style="color:var(--muted);">No notes yet.</span>'
      : state.notes.map((n) => `<button class="btn btn-ghost" style="justify-content:flex-start;" data-sn="${n.id}">📝 ${esc(n.title)}</button>`).join('')}</div>
  `);
  sheet.querySelectorAll('[data-sn]').forEach((b) => {
    b.onclick = async () => {
      const n = state.notes.find((x) => x.id === b.dataset.sn);
      closeModal();
      if (!n) return;
      if (isGroup) await sendGroupMessage(targetId, 'SHARED_NOTE', `Shared Note: ${n.title}`, Proto.encodeSharedNote(n));
      else await send1to1Message(targetId, 'SHARED_NOTE', `Shared Note: ${n.title}`, Proto.encodeSharedNote(n));
      toast('Note shared!');
    };
  });
}

function openSendReminderModal(targetId, isGroup) {
  const sheet = showModal(`
    <h2>Send Reminder</h2>
    <label class="field-label">Reminder Title</label>
    <input class="input" id="sr-title" placeholder="e.g., Take evening meds" />
    <label class="field-label">Date</label>
    <input class="input" type="date" id="sr-date" value="${Proto.todayIso()}" />
    <label class="field-label">Time</label>
    <input class="input" type="time" id="sr-time" value="18:00" />
    <label class="field-label">Note</label>
    <input class="input" id="sr-note" placeholder="Optional note" />
    <div class="row" style="justify-content:flex-end;margin-top:12px;">
      <button class="btn btn-ghost btn-sm" id="sr-cancel">Cancel</button>
      <button class="btn btn-primary btn-sm" id="sr-send">Send Reminder</button>
    </div>
  `);
  sheet.querySelector('#sr-cancel').onclick = closeModal;
  sheet.querySelector('#sr-send').onclick = async () => {
    const title = sheet.querySelector('#sr-title').value.trim();
    if (!title) return;
    const [h, m] = (sheet.querySelector('#sr-time').value || '18:00').split(':').map(Number);
    const payload = { title, note: sheet.querySelector('#sr-note').value.trim(), date: sheet.querySelector('#sr-date').value, reminderTimeMinutes: h * 60 + m, label: 'Personal', repeatType: 'NONE' };
    closeModal();
    if (isGroup) await sendGroupMessage(targetId, 'FRIEND_REMINDER', `Reminder: ${title}`, Proto.encodeFriendReminder(payload));
    else await send1to1Message(targetId, 'FRIEND_REMINDER', `Reminder: ${title}`, Proto.encodeFriendReminder(payload));
    toast('Reminder sent!');
  };
}

function openThemeBuilderModal() {
  const sheet = showModal(`
    <h2>Create Custom 3-Color Theme</h2>
    <label class="field-label">Theme Name</label>
    <input class="input" id="tb-name" placeholder="e.g., Sunset Coral" />
    <div class="row" style="margin-top:10px;">
      <div class="grow"><label class="field-label">Primary</label><input type="color" id="tb-p" value="#3B5BDB" style="width:100%;height:42px;border:none;border-radius:10px;" /></div>
      <div class="grow"><label class="field-label">Secondary</label><input type="color" id="tb-s" value="#0CA678" style="width:100%;height:42px;border:none;border-radius:10px;" /></div>
      <div class="grow"><label class="field-label">Tertiary</label><input type="color" id="tb-t" value="#7950F2" style="width:100%;height:42px;border:none;border-radius:10px;" /></div>
    </div>
    <div class="row" style="justify-content:flex-end;margin-top:14px;">
      <button class="btn btn-ghost btn-sm" id="tb-cancel">Cancel</button>
      <button class="btn btn-primary btn-sm" id="tb-save">Save &amp; Apply</button>
    </div>
  `);
  sheet.querySelector('#tb-cancel').onclick = closeModal;
  sheet.querySelector('#tb-save').onclick = async () => {
    const theme = {
      id: `thm_${Date.now()}`,
      name: sheet.querySelector('#tb-name').value.trim() || 'Custom Theme',
      primary: sheet.querySelector('#tb-p').value,
      secondary: sheet.querySelector('#tb-s').value,
      tertiary: sheet.querySelector('#tb-t').value
    };
    state.settings.customThemes = [...(state.settings.customThemes || []), theme].slice(0, 4);
    state.settings.activeThemeId = theme.id;
    await saveSettings();
    closeModal();
    toast(`Applied "${theme.name}"`);
    render();
  };
}

function triggerAvatarUpload() {
  const input = document.createElement('input');
  input.type = 'file';
  input.accept = 'image/*';
  input.onchange = async () => {
    const f = input.files?.[0];
    if (!f) return;
    const url = await compressImageFileToDataUrl(f, 320, 0.85);
    if (url) {
      state.settings.profile.photoDataUrl = url;
      await saveSettings();
      toast('Display photo updated');
      render();
    }
  };
  input.click();
}

// --- Main Screen Event Wiring ---

function wireMainEvents() {
  APP_ROOT.querySelectorAll('[data-tab]').forEach((b) => {
    b.onclick = () => { state.tab = b.dataset.tab; state.fabOpen = false; render(); };
  });

  APP_ROOT.querySelector('#fab-toggle')?.addEventListener('click', () => { state.fabOpen = !state.fabOpen; render(); });
  APP_ROOT.querySelector('#fab-new-note')?.addEventListener('click', () => { state.fabOpen = false; state.activeOverlay = { type: 'note', noteId: null }; render(); });
  APP_ROOT.querySelector('#fab-new-task')?.addEventListener('click', () => { state.fabOpen = false; state.activeOverlay = { type: 'addTask', dateIso: state.selectedDate }; render(); });
  APP_ROOT.querySelector('#btn-notes-lib')?.addEventListener('click', () => { state.activeOverlay = { type: 'notesList' }; render(); });
  APP_ROOT.querySelector('#btn-edit-avatar')?.addEventListener('click', triggerAvatarUpload);
  APP_ROOT.querySelector('#settings-avatar')?.addEventListener('click', triggerAvatarUpload);

  // Calendar events
  APP_ROOT.querySelector('#cal-prev')?.addEventListener('click', () => {
    if (state.calMonth === 0) { state.calMonth = 11; state.calYear--; } else state.calMonth--;
    render();
  });
  APP_ROOT.querySelector('#cal-next')?.addEventListener('click', () => {
    if (state.calMonth === 11) { state.calMonth = 0; state.calYear++; } else state.calMonth++;
    render();
  });
  APP_ROOT.querySelector('#cal-today')?.addEventListener('click', () => {
    const now = new Date();
    state.calYear = now.getFullYear(); state.calMonth = now.getMonth(); state.selectedDate = Proto.todayIso();
    render();
  });
  APP_ROOT.querySelector('#cal-add-for-date')?.addEventListener('click', () => {
    state.activeOverlay = { type: 'addTask', dateIso: state.selectedDate }; render();
  });
  APP_ROOT.querySelectorAll('[data-cal-date]').forEach((c) => {
    c.onclick = () => { state.selectedDate = c.dataset.calDate; render(); };
  });

  // Today events
  APP_ROOT.querySelectorAll('[data-today-sub]').forEach((b) => {
    b.onclick = () => { state.todaySubTab = b.dataset.todaySub; render(); };
  });
  APP_ROOT.querySelector('#btn-today-new-note')?.addEventListener('click', () => {
    state.activeOverlay = { type: 'note', noteId: null };
    render();
  });
  const noteSearchEl = APP_ROOT.querySelector('#today-note-search');
  if (noteSearchEl) {
    noteSearchEl.oninput = () => {
      state.noteSearchQuery = noteSearchEl.value;
      const pos = noteSearchEl.selectionStart;
      render();
      const restored = APP_ROOT.querySelector('#today-note-search');
      if (restored) {
        restored.focus();
        try { restored.setSelectionRange(pos, pos); } catch {}
      }
    };
  }
  APP_ROOT.querySelectorAll('[data-note-filter]').forEach((c) => {
    c.onclick = () => { state.noteLabelFilter = c.dataset.noteFilter; render(); };
  });
  APP_ROOT.querySelectorAll('[data-today-open-note]').forEach((card) => {
    card.onclick = (e) => {
      if (e.target.closest('[data-today-pin-note],[data-today-del-note]')) return;
      state.activeOverlay = { type: 'note', noteId: card.dataset.todayOpenNote };
      render();
    };
  });
  APP_ROOT.querySelectorAll('[data-today-pin-note]').forEach((btn) => {
    btn.onclick = async (e) => {
      e.stopPropagation();
      const n = state.notes.find((x) => x.id === btn.dataset.todayPinNote);
      if (!n) return;
      n.isPinned = !n.isPinned;
      n.updatedAt = Date.now();
      await Store.putOne('notes', n);
      render();
    };
  });
  APP_ROOT.querySelectorAll('[data-today-del-note]').forEach((btn) => {
    btn.onclick = async (e) => {
      e.stopPropagation();
      const id = btn.dataset.todayDelNote;
      const n = state.notes.find((x) => x.id === id);
      if (!n || !confirm(`Delete note "${n.title || 'Untitled Note'}"?`)) return;
      state.notes = state.notes.filter((x) => x.id !== id);
      await Store.deleteOne('notes', id);
      toast('Note deleted');
      render();
    };
  });
  APP_ROOT.querySelector('#btn-toggle-group')?.addEventListener('click', () => { state.groupByLabel = !state.groupByLabel; render(); });
  APP_ROOT.querySelectorAll('[data-filter]').forEach((c) => {
    c.onclick = () => { state.labelFilter = c.dataset.filter; render(); };
  });
  APP_ROOT.querySelector('#btn-seed-demo')?.addEventListener('click', async () => {
    const today = Proto.todayIso();
    const samples = [
      { id: crypto.randomUUID(), title: 'Take Morning Vitamins', description: 'With breakfast', taskType: 'SIMPLE', label: 'Health', scheduledDate: today, startTimeMinutes: 480, endTimeMinutes: 495, repeatType: 'DAILY', createdAt: Date.now() },
      { id: crypto.randomUUID(), title: 'Deep Focus Session', description: 'Track productive vs idle time', taskType: 'COMPLEX', label: 'Work', scheduledDate: today, startTimeMinutes: 600, endTimeMinutes: 690, repeatType: 'WEEKDAYS', createdAt: Date.now() }
    ];
    for (const t of samples) { state.tasks.push(t); await Store.putOne('tasks', t); }
    render();
  });

  // Task actions (Simple & Complex)
  APP_ROOT.querySelectorAll('[data-toggle-simple]').forEach((b) => {
    b.onclick = async () => {
      const log = getLogFor(b.dataset.toggleSimple, b.dataset.date);
      log.status = log.status === 'COMPLETED' ? 'NOT_STARTED' : 'COMPLETED';
      await saveLog(log);
      render();
    };
  });
  APP_ROOT.querySelectorAll('[data-complex-act]').forEach((b) => {
    b.onclick = async () => {
      const act = b.dataset.complexAct;
      const log = getLogFor(b.dataset.tid, b.dataset.date);
      const now = Date.now();
      if (act === 'start') { log.status = 'IN_PROGRESS'; log.productiveSec = 0; log.idleSec = 0; log.lastTickMs = now; }
      else if (act === 'pause') { log.status = 'PAUSED'; log.lastTickMs = now; }
      else if (act === 'resume') { log.status = 'IN_PROGRESS'; log.lastTickMs = now; }
      else if (act === 'end') { log.status = 'COMPLETED'; log.lastTickMs = 0; }
      await saveLog(log);
      render();
    };
  });
  APP_ROOT.querySelectorAll('[data-del-task]').forEach((b) => {
    b.onclick = async () => {
      state.tasks = state.tasks.filter((t) => t.id !== b.dataset.delTask);
      await Store.deleteOne('tasks', b.dataset.delTask);
      toast('Task deleted');
      render();
    };
  });

  // Chat Hub events
  APP_ROOT.querySelector('#btn-cloud-signin')?.addEventListener('click', () => {
    signInCloudAccount(
      APP_ROOT.querySelector('#si-name').value,
      APP_ROOT.querySelector('#si-handle').value,
      APP_ROOT.querySelector('#si-passcode').value
    );
  });
  APP_ROOT.querySelector('#btn-find-users')?.addEventListener('click', openFindFriendsModal);
  APP_ROOT.querySelector('#btn-create-group')?.addEventListener('click', openCreateGroupModal);
  APP_ROOT.querySelector('#btn-create-group-empty')?.addEventListener('click', openCreateGroupModal);
  APP_ROOT.querySelector('#btn-open-chat-settings')?.addEventListener('click', () => { state.tab = 'settings'; render(); });
  APP_ROOT.querySelector('#btn-jump-discover')?.addEventListener('click', () => {
    state.chatSubTab = 'discover';
    if (!state.discoverLoaded) refreshDiscoverDirectory(false);
    else render();
  });
  APP_ROOT.querySelector('#btn-review-reqs')?.addEventListener('click', () => { state.chatSubTab = 'discover'; render(); });
  APP_ROOT.querySelector('#btn-go-discover')?.addEventListener('click', () => {
    state.chatSubTab = 'discover';
    if (!state.discoverLoaded) refreshDiscoverDirectory(false);
    else render();
  });
  APP_ROOT.querySelector('#btn-refresh-discover')?.addEventListener('click', () => refreshDiscoverDirectory(true));
  APP_ROOT.querySelectorAll('[data-chat-sub]').forEach((b) => {
    b.onclick = () => {
      state.chatSubTab = b.dataset.chatSub;
      if (state.chatSubTab === 'discover' && !state.discoverLoaded) {
        refreshDiscoverDirectory(false);
      } else {
        render();
      }
    };
  });
  APP_ROOT.querySelectorAll('[data-connect-dir-user]').forEach((b) => {
    b.onclick = async () => {
      const u = state.discoverUsers.find((x) => x.userId === b.dataset.connectDirUser);
      if (!u) return;
      const f = {
        id: u.userId, handle: u.handle, displayName: u.displayName,
        status: 'PENDING_OUTGOING', vipStatus: 'NONE', publicKeyBase64: u.publicKeyBase64 || ''
      };
      state.friends.push(f);
      await Store.putOne('friends', f);
      await sendRelayEnvelope(u.userId, buildEnvelope('FRIEND_REQUEST', { targetPeerId: u.userId }));
      toast(`Friend request sent to ${u.displayName}`);
      render();
    };
  });
  APP_ROOT.querySelectorAll('[data-open-chat]').forEach((el) => {
    el.onclick = () => {
      const pid = el.dataset.openChat;
      if (isChatLocked(pid)) {
        state.pendingUnlockPeerId = pid;
        state.lockPinInput = '';
        state.lockError = '';
      } else {
        state.activeOverlay = { type: 'chat', peerId: pid };
      }
      render();
    };
  });
  APP_ROOT.querySelectorAll('[data-open-group]').forEach((el) => {
    el.onclick = () => { state.activeOverlay = { type: 'group', groupId: el.dataset.openGroup }; render(); };
  });
  APP_ROOT.querySelectorAll('[data-accept-friend]').forEach((b) => {
    b.onclick = async () => {
      const f = state.friends.find((x) => x.id === b.dataset.acceptFriend);
      if (!f) return;
      f.status = 'ACCEPTED';
      await Store.putOne('friends', f);
      await sendRelayEnvelope(f.id, buildEnvelope('FRIEND_ACCEPT', { targetPeerId: f.id }));
      toast(`Connected with ${f.displayName}!`);
      render();
    };
  });
  APP_ROOT.querySelectorAll('[data-decline-friend]').forEach((b) => {
    b.onclick = async () => {
      const id = b.dataset.declineFriend;
      state.friends = state.friends.filter((x) => x.id !== id);
      await Store.deleteOne('friends', id);
      await sendRelayEnvelope(id, buildEnvelope('FRIEND_DECLINE', { targetPeerId: id }));
      render();
    };
  });

  // Settings events
  APP_ROOT.querySelector('#btn-save-profile')?.addEventListener('click', async () => {
    state.settings.profile.name = APP_ROOT.querySelector('#set-name').value.trim();
    state.settings.profile.birthday = APP_ROOT.querySelector('#set-bday').value;
    await saveSettings();
    toast('Profile saved');
    render();
  });
  APP_ROOT.querySelectorAll('[data-theme-mode]').forEach((b) => {
    b.onclick = async () => { state.settings.themeMode = b.dataset.themeMode; await saveSettings(); render(); };
  });
  APP_ROOT.querySelector('#btn-new-theme')?.addEventListener('click', openThemeBuilderModal);
  APP_ROOT.querySelectorAll('[data-apply-theme]').forEach((b) => {
    b.onclick = async () => { state.settings.activeThemeId = b.dataset.applyTheme; await saveSettings(); render(); };
  });
  APP_ROOT.querySelectorAll('[data-del-theme]').forEach((b) => {
    b.onclick = async () => {
      state.settings.customThemes = (state.settings.customThemes || []).filter((t) => t.id !== b.dataset.delTheme);
      if (state.settings.activeThemeId === b.dataset.delTheme) state.settings.activeThemeId = 'default';
      await saveSettings();
      render();
    };
  });
  APP_ROOT.querySelectorAll('[data-wp]').forEach((b) => {
    b.onclick = async () => { state.settings.chatWallpaper = b.dataset.wp; await saveSettings(); toast('Chat wallpaper updated'); render(); };
  });
  APP_ROOT.querySelector('#btn-toggle-lastseen')?.addEventListener('click', async () => {
    const next = !shareLastSeenEnabled();
    state.settings.chatPrivacy.shareLastSeen = next;
    await saveSettings();
    await registerWithCloud().catch(() => {});
    const accepted = state.friends.filter((f) => f.status === 'ACCEPTED');
    accepted.forEach((f) => {
      sendRelayEnvelope(f.id, buildEnvelope('PRIVACY_PREF', {
        targetPeerId: f.id,
        bodyText: next ? '1' : '0'
      })).catch(() => {});
    });
    if (next) refreshFriendsPresence();
    toast(next ? 'Last Seen sharing ON' : 'Last Seen hidden (reciprocal)');
    render();
  });
  APP_ROOT.querySelector('#btn-toggle-readreceipts')?.addEventListener('click', async () => {
    const next = !readReceiptsEnabled();
    state.settings.chatPrivacy.readReceiptsEnabled = next;
    await saveSettings();
    toast(next ? 'Read receipts ON' : 'Read receipts OFF (Sent & Delivered only)');
    render();
  });
  APP_ROOT.querySelector('#btn-toggle-applock')?.addEventListener('click', () => {
    if (isAppLockActive()) {
      openVerifyPinModal('Turn Off App Lock?', async () => {
        state.settings.appLock.enabled = false;
        await saveSettings();
        toast('App Lock turned off');
        render();
      });
    } else if (hasLockPin()) {
      state.settings.appLock.enabled = true;
      saveSettings().then(() => { toast('App Lock enabled'); render(); });
    } else {
      openSetPinModal('Set App Lock PIN', async (pin) => {
        const { pinSalt, pinHash } = await Crypto.hashPin(pin);
        state.settings.appLock.pinSalt = pinSalt;
        state.settings.appLock.pinHash = pinHash;
        state.settings.appLock.enabled = true;
        await saveSettings();
        toast('App Lock enabled');
        render();
      });
    }
  });
  APP_ROOT.querySelectorAll('[data-lock-timeout]').forEach((b) => {
    b.onclick = async () => {
      state.settings.appLock.autoLockSeconds = Number(b.dataset.lockTimeout) || 0;
      await saveSettings();
      render();
    };
  });
  APP_ROOT.querySelector('#btn-change-pin')?.addEventListener('click', () => {
    openVerifyPinModal('Verify Current PIN', () => {
      openSetPinModal('Change PIN', async (pin) => {
        const { pinSalt, pinHash } = await Crypto.hashPin(pin);
        state.settings.appLock.pinSalt = pinSalt;
        state.settings.appLock.pinHash = pinHash;
        await saveSettings();
        toast('PIN updated');
        render();
      });
    });
  });
  APP_ROOT.querySelectorAll('[data-toggle-chat-lock]').forEach((b) => {
    b.onclick = () => {
      const pid = b.dataset.toggleChatLock;
      const friend = state.friends.find((f) => f.id === pid);
      const locked = isChatLocked(pid);
      if (locked) {
        openVerifyPinModal(`Unlock ${friend?.displayName || 'Chat'}?`, async () => {
          state.settings.appLock.lockedPeerIds = (state.settings.appLock.lockedPeerIds || []).filter((id) => id !== pid);
          await saveSettings();
          toast(`${friend?.displayName || 'Chat'} unlocked`);
          render();
        });
      } else if (hasLockPin()) {
        const cur = new Set(state.settings.appLock.lockedPeerIds || []);
        cur.add(pid);
        state.settings.appLock.lockedPeerIds = [...cur];
        saveSettings().then(() => { toast(`${friend?.displayName || 'Chat'} locked`); render(); });
      } else {
        openSetPinModal(`Set PIN to Lock ${friend?.displayName || 'Chat'}`, async (pin) => {
          const { pinSalt, pinHash } = await Crypto.hashPin(pin);
          state.settings.appLock.pinSalt = pinSalt;
          state.settings.appLock.pinHash = pinHash;
          const cur = new Set(state.settings.appLock.lockedPeerIds || []);
          cur.add(pid);
          state.settings.appLock.lockedPeerIds = [...cur];
          await saveSettings();
          toast(`${friend?.displayName || 'Chat'} locked`);
          render();
        });
      }
    };
  });
  APP_ROOT.querySelector('#btn-signout')?.addEventListener('click', async () => {
    if (!confirm('Sign out of DayPulse Cloud on this browser?')) return;
    if (state.sse) { try { state.sse.close(); } catch {} state.sse = null; }
    state.sseConnected = false;
    state.settings.account.signedIn = false;
    await saveSettings();
    toast('Signed out');
    render();
  });
}

function openSetPinModal(title, onSaved) {
  const sheet = showModal(`
    <h2>🔒 ${esc(title)}</h2>
    <p style="font-size:12.5px;color:var(--muted);margin:0 0 10px;">Choose a 4–6 digit PIN. Your PIN is hashed locally with PBKDF2-SHA256 and never sent to any server.</p>
    <label class="field-label">Enter PIN (4–6 digits)</label>
    <input class="input" id="set-pin-1" type="password" inputmode="numeric" maxlength="6" placeholder="••••" />
    <label class="field-label">Confirm PIN</label>
    <input class="input" id="set-pin-2" type="password" inputmode="numeric" maxlength="6" placeholder="••••" />
    <div id="set-pin-err" style="font-size:12px;color:var(--rose);margin-top:6px;min-height:16px;"></div>
    <div class="row" style="margin-top:10px;">
      <button class="btn btn-ghost grow" id="set-pin-cancel">Cancel</button>
      <button class="btn btn-primary grow" id="set-pin-save">Save PIN</button>
    </div>
  `);
  sheet.querySelector('#set-pin-cancel').onclick = closeModal;
  sheet.querySelector('#set-pin-save').onclick = async () => {
    const p1 = sheet.querySelector('#set-pin-1').value.trim();
    const p2 = sheet.querySelector('#set-pin-2').value.trim();
    const err = sheet.querySelector('#set-pin-err');
    if (!Crypto.isValidPin(p1)) { err.textContent = 'PIN must be 4 to 6 digits'; return; }
    if (p1 !== p2) { err.textContent = 'PINs do not match'; return; }
    closeModal();
    await onSaved(p1);
  };
}

function openVerifyPinModal(title, onVerified) {
  const sheet = showModal(`
    <h2>🔒 ${esc(title)}</h2>
    <p style="font-size:12.5px;color:var(--muted);margin:0 0 10px;">Enter your current PIN to confirm.</p>
    <input class="input" id="ver-pin" type="password" inputmode="numeric" maxlength="6" placeholder="Enter current PIN" />
    <div id="ver-pin-err" style="font-size:12px;color:var(--rose);margin-top:6px;min-height:16px;"></div>
    <div class="row" style="margin-top:10px;">
      <button class="btn btn-ghost grow" id="ver-pin-cancel">Cancel</button>
      <button class="btn btn-primary grow" id="ver-pin-ok">Confirm</button>
    </div>
  `);
  sheet.querySelector('#ver-pin-cancel').onclick = closeModal;
  sheet.querySelector('#ver-pin-ok').onclick = async () => {
    const pin = sheet.querySelector('#ver-pin').value.trim();
    const l = state.settings.appLock;
    const ok = await Crypto.verifyPin(pin, l.pinSalt, l.pinHash);
    if (!ok) { sheet.querySelector('#ver-pin-err').textContent = 'Incorrect PIN'; return; }
    closeModal();
    await onVerified();
  };
}

init();
