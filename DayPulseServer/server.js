/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

'use strict';

/**
 * DayPulse Personal Cloud Relay Server (Zero-Dependency Node.js)
 * --------------------------------------------------------------
 * Acts as a private, zero-knowledge relay & store-and-forward server on your PC:
 * - Real-time push to connected Android phones via Server-Sent Events (SSE)
 * - Offline encrypted envelope queue persisted atomically to ./data/queue.json
 * - Streaming encrypted binary media/voice/video upload & download (./data/media/)
 * - Remote @handle / DP-XXXX friend directory (./data/users.json)
 * - Optional shared server passcode (./data/config.json)
 * - Live status web dashboard at http://localhost:8787/
 *
 * All messages, tasks, notes, media, voice notes, group chats, and VIP wallpapers
 * remain End-to-End Encrypted (ECDH P-256 + AES-256-GCM) on the phones.
 */

const http = require('http');
const fs = require('fs');
const path = require('path');
const os = require('os');
const crypto = require('crypto');

const DATA_DIR = path.join(__dirname, 'data');
const PUBLIC_DIR = path.join(__dirname, 'public');
const ADMIN_DASHBOARD_FILE = path.join(__dirname, 'admin-dashboard.html');
const MEDIA_DIR = path.join(DATA_DIR, 'media');
const CONFIG_FILE = path.join(DATA_DIR, 'config.json');
const USERS_FILE = path.join(DATA_DIR, 'users.json');
const QUEUE_FILE = path.join(DATA_DIR, 'queue.json');
const BANNED_FILE = path.join(DATA_DIR, 'banned.json');
const PID_FILE = path.join(DATA_DIR, 'server.pid');
const LOG_FILE = path.join(DATA_DIR, 'server.log');
const https = require('https');

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.ico': 'image/x-icon'
};

function appendLog(line) {
  try {
    const ts = new Date().toISOString();
    fs.appendFileSync(LOG_FILE, `[${ts}] ${line}\n`, 'utf8');
  } catch {}
}

const MAX_JSON_BODY_BYTES = 4 * 1024 * 1024; // 4 MB max for JSON envelopes (e.g., VIP wallpaper sync)
const MAX_MEDIA_BYTES = 160 * 1024 * 1024;   // 160 MB max for encrypted binary media
const QUEUE_TTL_MS = 14 * 24 * 60 * 60 * 1000; // Keep undelivered offline items up to 14 days
const SSE_HEARTBEAT_MS = 20_000;

fs.mkdirSync(MEDIA_DIR, { recursive: true });

// --- Persistent Config & State ---

function loadJsonSafe(filePath, fallback) {
  try {
    if (fs.existsSync(filePath)) {
      return JSON.parse(fs.readFileSync(filePath, 'utf8'));
    }
  } catch (err) {
    console.warn(`[DayPulseServer] Failed reading ${path.basename(filePath)}:`, err.message);
  }
  return fallback;
}

function saveJsonAtomic(filePath, data) {
  const tmp = `${filePath}.tmp`;
  fs.writeFileSync(tmp, JSON.stringify(data, null, 2), 'utf8');
  fs.renameSync(tmp, filePath);
}

const config = (() => {
  const existing = loadJsonSafe(CONFIG_FILE, null);
  if (existing && typeof existing.port === 'number') {
    return existing;
  }
  const generated = {
    port: Number(process.env.PORT) || 8787,
    passcode: process.env.DAYPULSE_PASSCODE !== undefined
      ? process.env.DAYPULSE_PASSCODE
      : crypto.randomBytes(3).toString('hex').toUpperCase(),
    createdAt: new Date().toISOString()
  };
  saveJsonAtomic(CONFIG_FILE, generated);
  return generated;
})();

const PORT = Number(process.env.PORT) || config.port || 8787;
let activePasscode = process.env.DAYPULSE_PASSCODE !== undefined
  ? String(process.env.DAYPULSE_PASSCODE)
  : String(config.passcode || '');
const CUSTOM_DOMAIN_URL = String(process.env.DAYPULSE_PUBLIC_URL || config.customDomainUrl || '').trim().replace(/\/+$/, '');

// users: Map<userId, { userId, handle, displayName, connectCode, publicKeyBase64, lastSeenMs }>
const users = new Map(Object.entries(loadJsonSafe(USERS_FILE, {})));

// bannedUsers: Map<userId, { userId, handle, displayName, bannedAtMs, reason }>
const bannedUsers = new Map(Object.entries(loadJsonSafe(BANNED_FILE, {})));

// offlineQueues: Map<targetUserId, Array<{ relayId, envelope, mediaId?, createdAtMs }>>
const offlineQueues = new Map(Object.entries(loadJsonSafe(QUEUE_FILE, {})));

// --- Real-Time Performance Telemetry & Audit Log ---
const serverStartedAtMs = Date.now();
const metrics = {
  totalRequests: 0,
  envelopesRelayed: 0,
  mediaUploads: 0,
  mediaDownloads: 0,
  mediaBytesTransferred: 0,
  callFramesRelayed: 0,
  callBytesRelayed: 0,
  auth401Count: 0,
  banned403Count: 0,
  error4xx: 0,
  error5xx: 0,
  eventLoopLagMs: 0,
  cpuPercent: 0
};
const latencySamples = []; // last 200 request durations (ms)
const recentReqTimestamps = []; // timestamps in last 60s
const metricsHistory = []; // 30 x 10s rolling buckets
let bucketReqCount = 0;
let bucketLatSum = 0;
let bucketLatCount = 0;
const auditLog = []; // newest first, max 60

function pushAudit(level, message) {
  const entry = { ts: Date.now(), level, message };
  auditLog.unshift(entry);
  if (auditLog.length > 60) auditLog.pop();
  appendLog(`[${level.toUpperCase()}] ${message}`);
}

let lastCpuUsage = process.cpuUsage();
let lastCpuHrMs = Date.now();
setInterval(() => {
  const now = Date.now();
  const elapsedMs = Math.max(1, now - lastCpuHrMs);
  const diff = process.cpuUsage(lastCpuUsage);
  lastCpuUsage = process.cpuUsage();
  lastCpuHrMs = now;
  const totalCpuMs = (diff.user + diff.system) / 1000;
  metrics.cpuPercent = Math.min(100, Number(((totalCpuMs / elapsedMs) * 100).toFixed(1)));
}, 2000).unref();

// Event-loop lag monitor (2s cadence)
let expectedTick = Date.now() + 2000;
setInterval(() => {
  const now = Date.now();
  metrics.eventLoopLagMs = Math.max(0, Math.round(now - expectedTick));
  expectedTick = now + 2000;
}, 2000).unref();

// Rolling 10-second sparkline bucket
setInterval(() => {
  const avg = bucketLatCount > 0 ? Number((bucketLatSum / bucketLatCount).toFixed(1)) : 0;
  metricsHistory.push({ ts: Date.now(), requests: bucketReqCount, avgLatencyMs: avg });
  if (metricsHistory.length > 30) metricsHistory.shift();
  bucketReqCount = 0;
  bucketLatSum = 0;
  bucketLatCount = 0;
}, 10_000).unref();

function recordRequestMetric(durationMs, statusCode) {
  const now = Date.now();
  metrics.totalRequests++;
  bucketReqCount++;
  bucketLatSum += durationMs;
  bucketLatCount++;
  latencySamples.push(durationMs);
  if (latencySamples.length > 200) latencySamples.shift();
  recentReqTimestamps.push(now);
  while (recentReqTimestamps.length > 0 && now - recentReqTimestamps[0] > 60_000) {
    recentReqTimestamps.shift();
  }
  if (statusCode === 401) metrics.auth401Count++;
  else if (statusCode === 403) metrics.banned403Count++;
  if (statusCode >= 400 && statusCode < 500) metrics.error4xx++;
  if (statusCode >= 500) metrics.error5xx++;
}

function getLatencyStats() {
  if (latencySamples.length === 0) return { avgLatencyMs: 0, p95LatencyMs: 0 };
  const sum = latencySamples.reduce((a, b) => a + b, 0);
  const sorted = [...latencySamples].sort((a, b) => a - b);
  const p95 = sorted[Math.min(sorted.length - 1, Math.floor(sorted.length * 0.95))];
  return {
    avgLatencyMs: Number((sum / latencySamples.length).toFixed(1)),
    p95LatencyMs: Number(p95.toFixed(1))
  };
}

function getDiskStats() {
  let mediaBytes = 0;
  let mediaFiles = 0;
  try {
    for (const f of fs.readdirSync(MEDIA_DIR)) {
      const fp = path.join(MEDIA_DIR, f);
      const st = fs.statSync(fp);
      if (st.isFile()) { mediaFiles++; mediaBytes += st.size; }
    }
  } catch {}
  let metaBytes = 0;
  for (const fp of [USERS_FILE, QUEUE_FILE, BANNED_FILE, CONFIG_FILE]) {
    try { if (fs.existsSync(fp)) metaBytes += fs.statSync(fp).size; } catch {}
  }
  return { mediaBytes, mediaFiles, totalDataBytes: mediaBytes + metaBytes };
}

function saveBannedNow() {
  try { saveJsonAtomic(BANNED_FILE, Object.fromEntries(bannedUsers)); } catch {}
}

function isUserBanned(userId) {
  return Boolean(userId && bannedUsers.has(String(userId).trim()));
}

function disconnectUserSockets(userId, reason = 'Disconnected by administrator') {
  let dropped = 0;
  const set = sseClients.get(userId);
  if (set) {
    for (const res of Array.from(set)) {
      try {
        res.write(`event: kicked\ndata: ${JSON.stringify({ reason })}\n\n`);
        res.end();
      } catch {}
      set.delete(res);
      dropped++;
    }
    if (set.size === 0) sseClients.delete(userId);
  }
  for (const [roomKey, room] of callRooms.entries()) {
    for (const entry of Array.from(room)) {
      if (entry.userId === userId) {
        room.delete(entry);
        try { entry.socket.destroy(); } catch {}
        dropped++;
      }
    }
    if (room.size === 0) callRooms.delete(roomKey);
  }
  return dropped;
}

function clearQueueForUser(userId) {
  const list = offlineQueues.get(userId) || [];
  const count = list.length;
  for (const item of list) {
    if (item.mediaId && mediaRefs.has(item.mediaId)) {
      const ref = mediaRefs.get(item.mediaId);
      ref.pendingUsers.delete(userId);
      if (ref.pendingUsers.size === 0) {
        try { fs.unlinkSync(ref.filePath); } catch {}
        mediaRefs.delete(item.mediaId);
      }
    }
  }
  offlineQueues.delete(userId);
  schedulePersist();
  return count;
}

// mediaRefs: Map<mediaId, { filePath, sizeBytes, pendingUsers: Set<string>, createdAtMs }>
const mediaRefs = new Map();

// Active SSE connections: Map<userId, Set<http.ServerResponse>>
const sseClients = new Map();

// Active zero-knowledge real-time call relay rooms: Map<"${callId}:${channel}", Set<{ socket, userId }>>
const callRooms = new Map();
const WS_MAGIC_GUID = '258EAFA5-E914-47DA-95CA-C5AB0DC85B11';
const MAX_WS_FRAME_BYTES = 2 * 1024 * 1024; // 2 MB max single H.264/audio frame

function getActiveCallCount() {
  const uniqueCalls = new Set();
  for (const [roomKey, peers] of callRooms.entries()) {
    if (peers.size > 0) {
      uniqueCalls.add(roomKey.split(':')[0]);
    }
  }
  return uniqueCalls.size;
}

function buildWsFrame(opcode, payloadBuf) {
  const len = payloadBuf.length;
  let header;
  if (len < 126) {
    header = Buffer.alloc(2);
    header[0] = 0x80 | (opcode & 0x0f);
    header[1] = len;
  } else if (len < 65536) {
    header = Buffer.alloc(4);
    header[0] = 0x80 | (opcode & 0x0f);
    header[1] = 126;
    header.writeUInt16BE(len, 2);
  } else {
    header = Buffer.alloc(10);
    header[0] = 0x80 | (opcode & 0x0f);
    header[1] = 127;
    header.writeUInt32BE(Math.floor(len / 0x100000000), 2);
    header.writeUInt32BE(len >>> 0, 6);
  }
  return Buffer.concat([header, payloadBuf]);
}

function sendWsFrameSafe(socket, opcode, payloadBuf, maxBufferedBytes = 512 * 1024) {
  if (!socket || socket.destroyed || !socket.writable) return false;
  if (opcode === 0x02 && socket.writableLength > maxBufferedBytes) {
    // Drop stale real-time media frame under temporary 4G/5G congestion instead of building latency
    return false;
  }
  try {
    socket.write(buildWsFrame(opcode, payloadBuf));
    return true;
  } catch {
    return false;
  }
}

let persistTimer = null;
function schedulePersist() {
  if (persistTimer) return;
  persistTimer = setTimeout(() => {
    persistTimer = null;
    try {
      saveJsonAtomic(USERS_FILE, Object.fromEntries(users));
      saveJsonAtomic(QUEUE_FILE, Object.fromEntries(offlineQueues));
    } catch (err) {
      console.error('[DayPulseServer] Persist error:', err.message);
    }
  }, 400);
}

// Rebuild media reference tracking from persisted queue on startup
for (const [uid, items] of offlineQueues.entries()) {
  if (!Array.isArray(items)) continue;
  for (const item of items) {
    if (item.mediaId) {
      const fp = path.join(MEDIA_DIR, `${sanitizeId(item.mediaId)}.dpe`);
      if (fs.existsSync(fp)) {
        if (!mediaRefs.has(item.mediaId)) {
          mediaRefs.set(item.mediaId, {
            filePath: fp,
            sizeBytes: fs.statSync(fp).size,
            pendingUsers: new Set(),
            createdAtMs: item.createdAtMs || Date.now()
          });
        }
        mediaRefs.get(item.mediaId).pendingUsers.add(uid);
      }
    }
  }
}

// --- Helpers ---

function sanitizeId(raw) {
  return String(raw || '').replace(/[^a-zA-Z0-9_-]/g, '').slice(0, 80);
}

function sendJson(res, statusCode, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': Buffer.byteLength(body),
    'Cache-Control': 'no-store'
  });
  res.end(body);
}

function readJsonBody(req, maxBytes = MAX_JSON_BODY_BYTES) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    req.on('data', (chunk) => {
      total += chunk.length;
      if (total > maxBytes) {
        reject(new Error('Payload too large'));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => {
      try {
        const raw = Buffer.concat(chunks).toString('utf8').trim();
        resolve(raw ? JSON.parse(raw) : {});
      } catch (err) {
        reject(new Error('Invalid JSON body'));
      }
    });
    req.on('error', reject);
  });
}

function isAuthorized(req, parsedUrl) {
  if (!activePasscode) return true;
  const headerCode = req.headers['x-daypulse-passcode'] || '';
  const queryCode = parsedUrl.searchParams.get('passcode') || '';
  return String(headerCode) === activePasscode || String(queryCode) === activePasscode;
}

function isLocalAdminRequest(req) {
  const remote = String(req.socket?.remoteAddress || '');
  const isLoopback = remote === '127.0.0.1' || remote === '::1' || remote === '::ffff:127.0.0.1';
  const hasProxyHeaders = Boolean(
    req.headers['x-forwarded-for'] ||
    req.headers['x-forwarded-host'] ||
    req.headers['tailscale-user-login'] ||
    req.headers['cf-connecting-ip']
  );
  const host = String(req.headers.host || '').toLowerCase();
  const isLocalHost = host.startsWith('localhost') || host.startsWith('127.0.0.1');
  return isLoopback && !hasProxyHeaders && isLocalHost;
}

function serveStaticFile(res, relPath, cacheControl = 'no-cache') {
  const cleanRel = String(relPath || '').replace(/^\/+/, '').replace(/\.\./g, '');
  const fullPath = path.resolve(PUBLIC_DIR, cleanRel);
  if (!fullPath.startsWith(path.resolve(PUBLIC_DIR))) {
    sendJson(res, 403, { ok: false, error: 'Forbidden' });
    return false;
  }
  if (!fs.existsSync(fullPath) || !fs.statSync(fullPath).isFile()) {
    return false;
  }
  const ext = path.extname(fullPath).toLowerCase();
  const mime = MIME_TYPES[ext] || 'application/octet-stream';
  const data = fs.readFileSync(fullPath);
  res.writeHead(200, {
    'Content-Type': mime,
    'Content-Length': data.length,
    'Cache-Control': cacheControl,
    'X-Content-Type-Options': 'nosniff'
  });
  res.end(data);
  return true;
}

function fetchUrlText(targetUrl, maxRedirects = 4) {
  return new Promise((resolve, reject) => {
    const parsed = new URL(targetUrl);
    const mod = parsed.protocol === 'http:' ? http : https;
    const req = mod.request(
      parsed,
      {
        method: 'GET',
        timeout: 5500,
        headers: {
          'User-Agent': 'DayPulseWebApp/2.8 (personal-cloud)',
          'Accept': 'application/json, text/html'
        }
      },
      (resp) => {
        if (resp.statusCode >= 300 && resp.statusCode < 400 && resp.headers.location && maxRedirects > 0) {
          const next = new URL(resp.headers.location, targetUrl).toString();
          resp.resume();
          fetchUrlText(next, maxRedirects - 1).then(resolve).catch(reject);
          return;
        }
        const chunks = [];
        resp.on('data', (c) => chunks.push(c));
        resp.on('end', () => resolve({ status: resp.statusCode, finalUrl: targetUrl, body: Buffer.concat(chunks).toString('utf8') }));
      }
    );
    req.on('timeout', () => { req.destroy(new Error('Timeout')); });
    req.on('error', reject);
    req.end();
  });
}

const MAX_GIF_PROXY_BYTES = 12 * 1024 * 1024;

function isSafeExternalGifUrl(urlStr) {
  try {
    const u = new URL(urlStr);
    if (u.protocol !== 'https:' && u.protocol !== 'http:') return false;
    const h = u.hostname.toLowerCase();
    if (!h || h === 'localhost' || h.endsWith('.local') || h.endsWith('.internal') || h.endsWith('.ts.net')) return false;
    if (h === '::1' || h.startsWith('fc') || h.startsWith('fd') || h.startsWith('fe80:')) return false;
    if (/^127\./.test(h) || /^10\./.test(h) || /^192\.168\./.test(h) || /^169\.254\./.test(h) || /^0\./.test(h)) return false;
    const m172 = h.match(/^172\.(\d+)\./);
    if (m172 && Number(m172[1]) >= 16 && Number(m172[1]) <= 31) return false;
    const m100 = h.match(/^100\.(\d+)\./);
    if (m100 && Number(m100[1]) >= 64 && Number(m100[1]) <= 127) return false;
    return true;
  } catch {
    return false;
  }
}

function sniffImageMagic(buf) {
  if (!buf || buf.length < 4) return null;
  if (buf.length >= 6 && buf[0] === 0x47 && buf[1] === 0x49 && buf[2] === 0x46 && buf[3] === 0x38) return 'image/gif';
  if (buf.length >= 12 && buf[0] === 0x52 && buf[1] === 0x49 && buf[2] === 0x46 && buf[3] === 0x46
    && buf[8] === 0x57 && buf[9] === 0x45 && buf[10] === 0x42 && buf[11] === 0x50) return 'image/webp';
  if (buf[0] === 0x89 && buf[1] === 0x50 && buf[2] === 0x4e && buf[3] === 0x47) return 'image/png';
  if (buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff) return 'image/jpeg';
  return null;
}

function extractGifFromHtml(html, baseUrl) {
  const patterns = [
    /<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']/i,
    /<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:image["']/i,
    /<meta[^>]+name=["']twitter:image["'][^>]+content=["']([^"']+)["']/i,
    /https?:\/\/media\d*\.tenor\.com\/[^"'\s<>]+\.gif/i,
    /https?:\/\/media\d*\.giphy\.com\/media\/[^"'\s<>]+\.gif/i,
    /https?:\/\/i\.giphy\.com\/[^"'\s<>]+\.gif/i
  ];
  for (const re of patterns) {
    const m = html.match(re);
    const raw = m ? (m[1] || m[0]) : null;
    if (raw) {
      try {
        return new URL(raw.replace(/&amp;/g, '&').trim(), baseUrl).toString();
      } catch {}
    }
  }
  return null;
}

function fetchExternalGifSafe(urlStr, depth = 0, redirects = 0) {
  return new Promise((resolve) => {
    if (depth > 2 || redirects > 5 || !isSafeExternalGifUrl(urlStr)) return resolve(null);
    let parsed;
    try { parsed = new URL(urlStr); } catch { return resolve(null); }
    const mod = parsed.protocol === 'https:' ? https : http;
    const req = mod.get(parsed, {
      timeout: 12000,
      headers: {
        'User-Agent': 'Mozilla/5.0 (compatible; DayPulse/2.20)',
        'Accept': 'image/gif,image/webp,image/*,text/html;q=0.8'
      }
    }, (res) => {
      if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location) {
        res.resume();
        let nextUrl;
        try { nextUrl = new URL(res.headers.location, urlStr).toString(); } catch { return resolve(null); }
        return resolve(fetchExternalGifSafe(nextUrl, depth, redirects + 1));
      }
      if (res.statusCode < 200 || res.statusCode >= 300) {
        res.resume();
        return resolve(null);
      }
      const ctype = String(res.headers['content-type'] || '').toLowerCase();
      const isHtml = ctype.includes('text/html') || ctype.includes('application/xhtml');
      const maxCap = isHtml ? 256 * 1024 : MAX_GIF_PROXY_BYTES;
      const chunks = [];
      let total = 0;
      let aborted = false;
      res.on('data', (c) => {
        total += c.length;
        if (total > maxCap) {
          aborted = true;
          res.destroy();
          return;
        }
        chunks.push(c);
      });
      res.on('end', () => {
        if (aborted) return resolve(null);
        const buf = Buffer.concat(chunks);
        if (isHtml) {
          const nextGif = extractGifFromHtml(buf.toString('utf8'), urlStr);
          if (!nextGif) return resolve(null);
          return resolve(fetchExternalGifSafe(nextGif, depth + 1, 0));
        }
        const mime = sniffImageMagic(buf);
        if (!mime) return resolve(null);
        const ext = mime === 'image/gif' ? 'gif' : mime === 'image/webp' ? 'webp' : mime === 'image/png' ? 'png' : 'jpg';
        resolve({ buffer: buf, mimeType: mime, fileName: `gif_${Date.now()}.${ext}` });
      });
      res.on('error', () => resolve(null));
    });
    req.on('error', () => resolve(null));
    req.on('timeout', () => { req.destroy(); resolve(null); });
  });
}

function expandShortMapsUrl(shortUrl) {
  return new Promise((resolve) => {
    let current = shortUrl;
    let hops = 0;
    function step() {
      if (hops++ >= 5) return resolve(current);
      try {
        const parsed = new URL(current);
        const mod = parsed.protocol === 'http:' ? http : https;
        const req = mod.request(
          parsed,
          { method: 'GET', timeout: 4500, headers: { 'User-Agent': 'DayPulseWebApp/2.8' } },
          (resp) => {
            resp.resume();
            if (resp.statusCode >= 300 && resp.statusCode < 400 && resp.headers.location) {
              current = new URL(resp.headers.location, current).toString();
              if (/!3d-?\d+\.\d+!4d-?\d+\.\d+|@-?\d+\.\d+,-?\d+\.\d+/.test(current)) return resolve(current);
              step();
            } else {
              resolve(current);
            }
          }
        );
        req.on('timeout', () => { req.destroy(); resolve(current); });
        req.on('error', () => resolve(current));
        req.end();
      } catch {
        resolve(current);
      }
    }
    step();
  });
}

function isUserOnline(userId) {
  const set = sseClients.get(userId);
  return Boolean(set && set.size > 0);
}

function pushSseEvent(userId, eventName, dataObj) {
  const clients = sseClients.get(userId);
  if (!clients || clients.size === 0) return false;
  const payload = `event: ${eventName}\ndata: ${JSON.stringify(dataObj)}\n\n`;
  let delivered = false;
  for (const res of clients) {
    try {
      res.write(payload);
      delivered = true;
    } catch {
      clients.delete(res);
    }
  }
  return delivered;
}

function enqueueForUser(targetUserId, item) {
  const list = offlineQueues.get(targetUserId) || [];
  // Deduplicate by relayId
  if (!list.some((x) => x.relayId === item.relayId)) {
    list.push(item);
    offlineQueues.set(targetUserId, list);
    schedulePersist();
  }
  if (item.mediaId && mediaRefs.has(item.mediaId)) {
    mediaRefs.get(item.mediaId).pendingUsers.add(targetUserId);
  }
}

function ackRelayItem(userId, relayId) {
  const list = offlineQueues.get(userId);
  if (!list || list.length === 0) return false;
  const idx = list.findIndex((x) => x.relayId === relayId);
  if (idx === -1) return false;
  const [removed] = list.splice(idx, 1);
  if (list.length === 0) {
    offlineQueues.delete(userId);
  } else {
    offlineQueues.set(userId, list);
  }
  schedulePersist();

  // Delete temporary encrypted media blob once all target recipients have acknowledged download
  if (removed && removed.mediaId) {
    const ref = mediaRefs.get(removed.mediaId);
    if (ref) {
      ref.pendingUsers.delete(userId);
      if (ref.pendingUsers.size === 0) {
        try { fs.unlinkSync(ref.filePath); } catch {}
        mediaRefs.delete(removed.mediaId);
      }
    }
  }
  return true;
}

function flushQueueOverSse(userId) {
  const list = offlineQueues.get(userId);
  if (!list || list.length === 0) return;
  for (const item of list) {
    pushSseEvent(userId, 'envelope', item);
  }
}

function cleanupExpiredItems() {
  const cutoff = Date.now() - QUEUE_TTL_MS;
  let changed = false;
  for (const [uid, list] of offlineQueues.entries()) {
    const kept = list.filter((item) => (item.createdAtMs || 0) >= cutoff);
    if (kept.length !== list.length) {
      changed = true;
      if (kept.length === 0) offlineQueues.delete(uid);
      else offlineQueues.set(uid, kept);
    }
  }
  for (const [mediaId, ref] of mediaRefs.entries()) {
    if ((ref.createdAtMs || 0) < cutoff || ref.pendingUsers.size === 0) {
      try { fs.unlinkSync(ref.filePath); } catch {}
      mediaRefs.delete(mediaId);
    }
  }
  if (changed) schedulePersist();
}

function isTailscaleIpv4(ip) {
  const parts = String(ip || '').split('.').map(Number);
  return parts.length === 4 && parts[0] === 100 && parts[1] >= 64 && parts[1] <= 127;
}

function getLocalNetworkUrls() {
  const urls = [];
  if (CUSTOM_DOMAIN_URL) {
    urls.push({
      label: 'Custom Domain (Cloudflare Tunnel)',
      url: CUSTOM_DOMAIN_URL,
      priority: 0
    });
  }
  const ifaces = os.networkInterfaces();
  for (const [name, addrs] of Object.entries(ifaces)) {
    if (!addrs) continue;
    for (const addr of addrs) {
      if (addr.family === 'IPv4' && !addr.internal) {
        const isTailscale = isTailscaleIpv4(addr.address) || /tailscale/i.test(name);
        urls.push({
          label: isTailscale ? `Tailscale — Works Anywhere / 4G & 5G (${name})` : `Home Wi-Fi / LAN (${name})`,
          url: `http://${addr.address}:${PORT}`,
          priority: isTailscale ? 1 : 2
        });
      }
    }
  }
  urls.sort((a, b) => a.priority - b.priority);
  return urls;
}

function renderDashboardHtml() {
  if (fs.existsSync(ADMIN_DASHBOARD_FILE)) {
    return fs.readFileSync(ADMIN_DASHBOARD_FILE, 'utf8');
  }
  return '<html><body><h1>DayPulse Server Admin Console</h1><p>Missing admin-dashboard.html</p></body></html>';
}

function buildAdminMetricsPayload() {
  const now = Date.now();
  while (recentReqTimestamps.length > 0 && now - recentReqTimestamps[0] > 60_000) {
    recentReqTimestamps.shift();
  }
  let totalQueued = 0;
  for (const list of offlineQueues.values()) totalQueued += list.length;
  let sseSockets = 0;
  let onlineUsers = 0;
  for (const set of sseClients.values()) {
    if (set.size > 0) {
      onlineUsers++;
      sseSockets += set.size;
    }
  }
  const mem = process.memoryUsage();
  const latStats = getLatencyStats();
  const userList = Array.from(users.values())
    .sort((a, b) => (b.lastSeenMs || 0) - (a.lastSeenMs || 0))
    .map((u) => ({
      userId: u.userId,
      handle: u.handle,
      displayName: u.displayName,
      connectCode: u.connectCode,
      lastSeenMs: u.lastSeenMs || 0,
      online: isUserOnline(u.userId),
      connections: (sseClients.get(u.userId) || new Set()).size,
      queuedCount: (offlineQueues.get(u.userId) || []).length,
      banned: isUserBanned(u.userId)
    }));

  const netUrls = [
    { label: 'Local PC Admin Dashboard', url: `http://localhost:${PORT}/` },
    { label: 'Local Web App Preview', url: `http://localhost:${PORT}/app` },
    ...getLocalNetworkUrls()
  ];

  return {
    ok: true,
    version: '1.3.0',
    passcode: activePasscode,
    summary: {
      onlineUsers,
      sseSockets,
      registeredUsers: users.size,
      bannedUsers: bannedUsers.size,
      activeCalls: getActiveCallCount(),
      totalQueued
    },
    system: {
      uptimeSec: Math.floor((now - serverStartedAtMs) / 1000),
      rssMb: Number((mem.rss / (1024 * 1024)).toFixed(1)),
      heapUsedMb: Number((mem.heapUsed / (1024 * 1024)).toFixed(1)),
      eventLoopLagMs: metrics.eventLoopLagMs,
      cpuPercent: metrics.cpuPercent
    },
    metrics: {
      ...metrics,
      ...latStats,
      requestsLastMin: recentReqTimestamps.length
    },
    disk: getDiskStats(),
    history: metricsHistory,
    networkUrls: netUrls,
    users: userList,
    banned: Array.from(bannedUsers.values()).sort((a, b) => (b.bannedAtMs || 0) - (a.bannedAtMs || 0)),
    auditLog
  };
}

function escapeHtml(s) {
  return String(s || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

// --- HTTP Request Router ---

const server = http.createServer(async (req, res) => {
  const reqStartHr = process.hrtime.bigint();
  const parsedUrl = new URL(req.url, `http://${req.headers.host || 'localhost'}`);
  const pathname = parsedUrl.pathname;

  res.on('finish', () => {
    if (pathname !== '/api/events' && !pathname.startsWith('/api/admin/')) {
      const durMs = Number(process.hrtime.bigint() - reqStartHr) / 1e6;
      recordRequestMetric(durMs, res.statusCode);
    }
  });

  // Root route: Local PC browser -> Admin & Metrics Console; External / Tailscale Funnel -> Mobile Web App (PWA)!
  if (req.method === 'GET' && pathname === '/') {
    if (isLocalAdminRequest(req)) {
      const html = renderDashboardHtml();
      res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store' });
      res.end(html);
      return;
    }
    if (serveStaticFile(res, 'index.html', 'no-cache')) return;
  }

  // Explicit Admin Dashboard & Admin Control APIs (STRICTLY PC localhost only — never accessible remotely!)
  if (pathname === '/admin' || pathname.startsWith('/api/admin/')) {
    if (!isLocalAdminRequest(req)) {
      pushAudit('security', `Blocked remote access to ${pathname} from ${req.headers['x-forwarded-for'] || req.socket.remoteAddress}`);
      sendJson(res, 401, { ok: false, error: 'Admin console is restricted to localhost on the host PC' });
      return;
    }
    if (req.method === 'GET' && pathname === '/admin') {
      const html = renderDashboardHtml();
      res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store' });
      res.end(html);
      return;
    }
    if (req.method === 'GET' && pathname === '/api/admin/metrics') {
      sendJson(res, 200, buildAdminMetricsPayload());
      return;
    }
    try {
      const body = req.method === 'POST' ? await readJsonBody(req) : {};
      if (req.method === 'POST' && pathname === '/api/admin/kick') {
        const uid = String(body.userId || '').trim();
        if (!uid) return sendJson(res, 400, { ok: false, error: 'Missing userId' });
        const dropped = disconnectUserSockets(uid, 'Disconnected by server administrator');
        const u = users.get(uid);
        pushAudit('admin', `Kicked ${u?.displayName || uid} (${dropped} live connection(s) dropped)`);
        return sendJson(res, 200, { ok: true, dropped, message: `Disconnected ${u?.displayName || uid}` });
      }
      if (req.method === 'POST' && pathname === '/api/admin/ban') {
        const uid = String(body.userId || '').trim();
        if (!uid) return sendJson(res, 400, { ok: false, error: 'Missing userId' });
        const u = users.get(uid);
        const reason = String(body.reason || 'Banned by server administrator').trim();
        bannedUsers.set(uid, {
          userId: uid,
          handle: u?.handle || '',
          displayName: u?.displayName || 'Unknown User',
          bannedAtMs: Date.now(),
          reason
        });
        saveBannedNow();
        disconnectUserSockets(uid, `Banned: ${reason}`);
        clearQueueForUser(uid);
        pushAudit('admin', `Banned ${u?.displayName || uid} (${reason})`);
        return sendJson(res, 200, { ok: true, message: `Banned ${u?.displayName || uid} & blocked reconnects` });
      }
      if (req.method === 'POST' && pathname === '/api/admin/unban') {
        const uid = String(body.userId || '').trim();
        const rec = bannedUsers.get(uid);
        bannedUsers.delete(uid);
        saveBannedNow();
        pushAudit('admin', `Unbanned ${rec?.displayName || uid}`);
        return sendJson(res, 200, { ok: true, message: `Unbanned ${rec?.displayName || uid}` });
      }
      if (req.method === 'POST' && pathname === '/api/admin/remove-user') {
        const uid = String(body.userId || '').trim();
        const u = users.get(uid);
        disconnectUserSockets(uid, 'Account removed from server directory');
        clearQueueForUser(uid);
        users.delete(uid);
        schedulePersist();
        pushAudit('admin', `Removed ${u?.displayName || uid} from directory`);
        return sendJson(res, 200, { ok: true, message: `Removed ${u?.displayName || uid}` });
      }
      if (req.method === 'POST' && pathname === '/api/admin/clear-queue') {
        const uid = String(body.userId || '').trim();
        const cleared = clearQueueForUser(uid);
        pushAudit('admin', `Cleared ${cleared} queued item(s) for ${users.get(uid)?.displayName || uid}`);
        return sendJson(res, 200, { ok: true, cleared, message: `Cleared ${cleared} queued item(s)` });
      }
      if (req.method === 'POST' && pathname === '/api/admin/passcode') {
        const requested = String(body.passcode || '').trim();
        const nextCode = requested || crypto.randomBytes(3).toString('hex').toUpperCase();
        activePasscode = nextCode;
        config.passcode = nextCode;
        saveJsonAtomic(CONFIG_FILE, config);
        let droppedAll = 0;
        if (body.disconnectAll !== false) {
          for (const uid of Array.from(sseClients.keys())) {
            droppedAll += disconnectUserSockets(uid, 'Server passcode was rotated — please sign in with new passcode');
          }
        }
        pushAudit('admin', `Rotated server passcode (${droppedAll} active session(s) disconnected)`);
        return sendJson(res, 200, { ok: true, passcode: nextCode, message: `New passcode active: ${nextCode}` });
      }
      if (req.method === 'POST' && pathname === '/api/admin/purge-media') {
        let removed = 0;
        const referenced = new Set();
        for (const list of offlineQueues.values()) {
          for (const item of list) if (item.mediaId) referenced.add(sanitizeId(item.mediaId));
        }
        try {
          for (const f of fs.readdirSync(MEDIA_DIR)) {
            const id = f.replace(/\.dpe$/, '');
            if (!referenced.has(id)) {
              fs.unlinkSync(path.join(MEDIA_DIR, f));
              mediaRefs.delete(id);
              removed++;
            }
          }
        } catch {}
        pushAudit('admin', `Purged ${removed} orphan media file(s)`);
        return sendJson(res, 200, { ok: true, removed, message: `Cleaned ${removed} orphan media file(s)` });
      }
    } catch (err) {
      return sendJson(res, 400, { ok: false, error: err.message });
    }
    return sendJson(res, 404, { ok: false, error: 'Unknown admin endpoint' });
  }

  // DayPulse Mobile Web App (PWA) routes
  if (req.method === 'GET' && (pathname === '/app' || pathname === '/app/')) {
    if (serveStaticFile(res, 'index.html', 'no-cache')) return;
  }
  if (req.method === 'GET' && (pathname === '/manifest.webmanifest' || pathname === '/sw.js' || pathname === '/icon.svg')) {
    if (serveStaticFile(res, pathname.slice(1), pathname === '/sw.js' ? 'no-cache' : 'public, max-age=3600')) return;
  }
  if (req.method === 'GET' && pathname.startsWith('/app/')) {
    const sub = pathname.slice('/app/'.length);
    if (serveStaticFile(res, sub, 'no-cache')) return;
  }

  // Unauthenticated liveness probe for Docker HEALTHCHECK / AWS Lightsail / Caddy (returns no sensitive info)
  if (req.method === 'GET' && pathname === '/api/ping') {
    sendJson(res, 200, { ok: true, status: 'alive' });
    return;
  }

  // Health & Ping (checks passcode if provided so Android/Web "Test Connection" verifies auth!)
  if (req.method === 'GET' && pathname === '/api/health') {
    if (!isAuthorized(req, parsedUrl)) {
      pushAudit('security', `Failed passcode on /api/health from ${req.headers['x-forwarded-for'] || req.socket.remoteAddress}`);
      sendJson(res, 401, { ok: false, error: 'Invalid server passcode' });
      return;
    }
    sendJson(res, 200, {
      ok: true,
      server: 'DayPulse Personal Cloud',
      version: '1.3.0',
      webAppSupported: true,
      callRelaySupported: true,
      onlineUsers: Array.from(sseClients.values()).filter((s) => s.size > 0).length,
      registeredUsers: users.size,
      activeCalls: getActiveCallCount()
    });
    return;
  }

  // All other /api/* routes require valid passcode (when configured)
  if (!isAuthorized(req, parsedUrl)) {
    pushAudit('security', `Invalid passcode on ${pathname} from ${req.headers['x-forwarded-for'] || req.socket.remoteAddress}`);
    sendJson(res, 401, { ok: false, error: 'Invalid server passcode' });
    return;
  }

  try {
    // 1. Register / Update Account Presence & Public Key
    if (req.method === 'POST' && pathname === '/api/register') {
      const body = await readJsonBody(req);
      const userId = String(body.userId || '').trim();
      if (!userId) {
        sendJson(res, 400, { ok: false, error: 'Missing userId' });
        return;
      }
      if (isUserBanned(userId)) {
        pushAudit('security', `Blocked banned user registration: ${userId.slice(0, 10)}`);
        sendJson(res, 403, { ok: false, error: 'Account has been banned by server administrator' });
        return;
      }
      const isNew = !users.has(userId);
      const prev = users.get(userId);
      const shareLastSeen = typeof body.shareLastSeen === 'boolean'
        ? body.shareLastSeen
        : (prev ? prev.shareLastSeen !== false : true);
      const record = {
        userId,
        handle: String(body.handle || '').trim(),
        displayName: String(body.displayName || '').trim(),
        connectCode: String(body.connectCode || '').trim(),
        publicKeyBase64: String(body.publicKeyBase64 || '').trim(),
        shareLastSeen,
        lastSeenMs: Date.now()
      };
      users.set(userId, record);
      schedulePersist();
      if (isNew) pushAudit('info', `New user registered: ${record.displayName || userId} (${record.handle})`);
      sendJson(res, 200, {
        ok: true,
        queuedCount: (offlineQueues.get(userId) || []).length
      });
      return;
    }

    // 2. Directory Lookup (Search friends remotely by @handle, displayName, or DP-XXXX code)
    if (req.method === 'GET' && pathname === '/api/directory') {
      const q = String(parsedUrl.searchParams.get('q') || '').trim().toLowerCase();
      const excludeUserId = String(parsedUrl.searchParams.get('excludeUserId') || '').trim();
      const requester = excludeUserId ? users.get(excludeUserId) : null;
      const requesterSharesLastSeen = !requester || requester.shareLastSeen !== false;
      const matches = [];
      for (const u of users.values()) {
        if (isUserBanned(u.userId)) continue;
        if (excludeUserId && u.userId === excludeUserId) continue;
        const hay = `${u.handle} ${u.displayName} ${u.connectCode}`.toLowerCase();
        if (!q || hay.includes(q)) {
          const targetShares = u.shareLastSeen !== false;
          const canRevealLastSeen = requesterSharesLastSeen && targetShares;
          matches.push({
            userId: u.userId,
            handle: u.handle,
            displayName: u.displayName,
            connectCode: u.connectCode,
            publicKeyBase64: u.publicKeyBase64,
            online: isUserOnline(u.userId),
            shareLastSeen: targetShares,
            lastSeenMs: canRevealLastSeen ? (u.lastSeenMs || 0) : 0
          });
        }
      }
      sendJson(res, 200, { ok: true, users: matches.slice(0, 50) });
      return;
    }

    // 2.5 Reciprocal Presence / Last Seen Lookup
    if (req.method === 'GET' && pathname === '/api/presence') {
      const requesterUserId = String(parsedUrl.searchParams.get('requesterUserId') || '').trim();
      const idsRaw = String(parsedUrl.searchParams.get('ids') || '').trim();
      const ids = idsRaw ? idsRaw.split(',').map((s) => s.trim()).filter(Boolean).slice(0, 100) : [];
      const requester = requesterUserId ? users.get(requesterUserId) : null;
      const requesterSharesLastSeen = !requester || requester.shareLastSeen !== false;
      const presence = {};
      for (const uid of ids) {
        const u = users.get(uid);
        if (!u || isUserBanned(uid)) continue;
        const targetShares = u.shareLastSeen !== false;
        const canReveal = requesterSharesLastSeen && targetShares;
        presence[uid] = {
          online: isUserOnline(uid),
          shareLastSeen: targetShares,
          lastSeenMs: canReveal ? (u.lastSeenMs || 0) : 0
        };
      }
      sendJson(res, 200, { ok: true, presence });
      return;
    }

    // 3. Real-Time SSE Event Stream (pushes queued + live encrypted envelopes to phone)
    if (req.method === 'GET' && pathname === '/api/events') {
      const userId = String(parsedUrl.searchParams.get('userId') || '').trim();
      if (!userId) {
        sendJson(res, 400, { ok: false, error: 'Missing userId' });
        return;
      }
      if (isUserBanned(userId)) {
        pushAudit('security', `Blocked banned SSE connect: ${userId.slice(0, 10)}`);
        sendJson(res, 403, { ok: false, error: 'Account has been banned by server administrator' });
        return;
      }

      res.writeHead(200, {
        'Content-Type': 'text/event-stream; charset=utf-8',
        'Cache-Control': 'no-cache, no-transform',
        'Connection': 'keep-alive',
        'X-Accel-Buffering': 'no'
      });
      res.write(': connected\n\n');

      if (!sseClients.has(userId)) {
        sseClients.set(userId, new Set());
      }
      sseClients.get(userId).add(res);

      const existingUser = users.get(userId);
      if (existingUser) {
        existingUser.lastSeenMs = Date.now();
      }

      // Immediately deliver any queued offline envelopes!
      flushQueueOverSse(userId);

      const heartbeat = setInterval(() => {
        try {
          res.write(': ping\n\n');
        } catch {
          clearInterval(heartbeat);
        }
      }, SSE_HEARTBEAT_MS);

      req.on('close', () => {
        clearInterval(heartbeat);
        const set = sseClients.get(userId);
        if (set) {
          set.delete(res);
          if (set.size === 0) {
            sseClients.delete(userId);
            const u = users.get(userId);
            if (u) {
              u.lastSeenMs = Date.now();
              schedulePersist();
            }
          }
        }
      });
      return;
    }

    // 4. Send Encrypted Envelope (Live push if online, persisted offline queue if offline)
    if (req.method === 'POST' && pathname === '/api/send') {
      const body = await readJsonBody(req);
      const targetUserId = String(body.targetUserId || '').trim();
      const envelopeRaw = String(body.envelopeRaw || '').trim();
      const mediaId = body.mediaId ? sanitizeId(body.mediaId) : '';
      const relayId = sanitizeId(body.relayId) || crypto.randomUUID();
      const ephemeral = Boolean(body.ephemeral);

      if (!targetUserId || !envelopeRaw) {
        sendJson(res, 400, { ok: false, error: 'Missing targetUserId or envelopeRaw' });
        return;
      }
      // Reject envelopes sent by a banned sender
      try {
        const parsedEnv = JSON.parse(envelopeRaw);
        if (parsedEnv && parsedEnv.sid && isUserBanned(parsedEnv.sid)) {
          pushAudit('security', `Blocked banned sender relay: ${String(parsedEnv.sid).slice(0, 10)}`);
          sendJson(res, 403, { ok: false, error: 'Account has been banned by server administrator' });
          return;
        }
      } catch {}

      metrics.envelopesRelayed++;
      const item = {
        relayId: ephemeral ? '' : relayId,
        envelopeRaw,
        mediaId,
        createdAtMs: Date.now()
      };

      // Live call signaling uses ephemeral=true so missed calls never linger in the 14-day offline queue
      if (!ephemeral) {
        enqueueForUser(targetUserId, item);
      }
      const pushedLive = pushSseEvent(targetUserId, 'envelope', item);

      sendJson(res, 200, {
        ok: true,
        relayId,
        deliveredLive: pushedLive,
        recipientOnline: isUserOnline(targetUserId)
      });
      return;
    }

    // 5. Acknowledge Delivered Envelope (removes from offline queue & auto-cleans encrypted media blob)
    if (req.method === 'POST' && pathname === '/api/ack') {
      const body = await readJsonBody(req);
      const userId = String(body.userId || '').trim();
      const relayId = sanitizeId(body.relayId);
      if (!userId || !relayId) {
        sendJson(res, 400, { ok: false, error: 'Missing userId or relayId' });
        return;
      }
      ackRelayItem(userId, relayId);
      sendJson(res, 200, { ok: true });
      return;
    }

    // 6. Streaming Encrypted Binary Media Upload (raw bytes -> ./data/media/<mediaId>.dpe)
    if (req.method === 'POST' && pathname === '/api/media/upload') {
      const mediaId = sanitizeId(parsedUrl.searchParams.get('mediaId')) || crypto.randomUUID();
      const filePath = path.join(MEDIA_DIR, `${mediaId}.dpe`);
      const ws = fs.createWriteStream(filePath);
      let written = 0;
      let aborted = false;

      req.on('data', (chunk) => {
        written += chunk.length;
        if (written > MAX_MEDIA_BYTES && !aborted) {
          aborted = true;
          ws.destroy();
          try { fs.unlinkSync(filePath); } catch {}
          sendJson(res, 413, { ok: false, error: 'Encrypted media exceeds 160 MB limit' });
          req.destroy();
        }
      });

      req.pipe(ws);
      ws.on('finish', () => {
        if (aborted) return;
        metrics.mediaUploads++;
        metrics.mediaBytesTransferred += written;
        mediaRefs.set(mediaId, {
          filePath,
          sizeBytes: written,
          pendingUsers: new Set(),
          createdAtMs: Date.now()
        });
        sendJson(res, 200, { ok: true, mediaId, sizeBytes: written });
      });
      ws.on('error', (err) => {
        if (aborted) return;
        try { fs.unlinkSync(filePath); } catch {}
        sendJson(res, 500, { ok: false, error: err.message });
      });
      return;
    }

    // 7. Streaming Encrypted Binary Media Download
    if (req.method === 'GET' && pathname.startsWith('/api/media/')) {
      const mediaId = sanitizeId(pathname.slice('/api/media/'.length));
      const filePath = path.join(MEDIA_DIR, `${mediaId}.dpe`);
      if (!mediaId || !fs.existsSync(filePath)) {
        sendJson(res, 404, { ok: false, error: 'Media not found or already cleaned up' });
        return;
      }
      const stat = fs.statSync(filePath);
      metrics.mediaDownloads++;
      metrics.mediaBytesTransferred += stat.size;
      res.writeHead(200, {
        'Content-Type': 'application/octet-stream',
        'Content-Length': stat.size,
        'Cache-Control': 'no-store'
      });
      fs.createReadStream(filePath).pipe(res);
      return;
    }

    // 8. GIF & Sticker URL Resolver Proxy (downloads Tenor / Giphy / direct .gif/.webp for Mobile Web App)
    if (req.method === 'GET' && pathname === '/api/gif-fetch') {
      const targetUrl = String(parsedUrl.searchParams.get('url') || '').trim();
      if (!targetUrl || !/^https?:\/\//i.test(targetUrl)) {
        sendJson(res, 400, { ok: false, error: 'Invalid GIF URL' });
        return;
      }
      const fetched = await fetchExternalGifSafe(targetUrl, 0);
      if (!fetched) {
        sendJson(res, 422, { ok: false, error: 'Could not resolve animated GIF from URL' });
        return;
      }
      res.writeHead(200, {
        'Content-Type': fetched.mimeType,
        'Content-Length': fetched.buffer.length,
        'X-DayPulse-Filename': fetched.fileName,
        'Cache-Control': 'no-store'
      });
      res.end(fetched.buffer);
      return;
    }

    // 9. Place & Address Search Proxy (Photon + Nominatim + Google Maps shortlink expansion for Mobile Web App)
    if (req.method === 'GET' && pathname === '/api/places/search') {
      const q = String(parsedUrl.searchParams.get('q') || '').trim();
      const lat = parsedUrl.searchParams.get('lat');
      const lon = parsedUrl.searchParams.get('lon');
      if (q.length < 2) {
        sendJson(res, 200, { ok: true, results: [] });
        return;
      }
      // Expand short Google Maps URLs server-side (avoids browser CORS block)
      const urlMatch = q.match(/https?:\/\/\S+/i);
      if (urlMatch && /maps\.app\.goo\.gl|goo\.gl\/maps|g\.co\/kgs/i.test(urlMatch[0])) {
        const expanded = await expandShortMapsUrl(urlMatch[0]);
        sendJson(res, 200, { ok: true, expandedUrl: expanded, results: [] });
        return;
      }
      const results = [];
      try {
        const bias = lat && lon ? `&lat=${encodeURIComponent(lat)}&lon=${encodeURIComponent(lon)}` : '';
        const pResp = await fetchUrlText(`https://photon.komoot.io/api/?q=${encodeURIComponent(q)}&limit=6${bias}`);
        if (pResp.status === 200) {
          const json = JSON.parse(pResp.body);
          for (const f of (json.features || [])) {
            const coords = f.geometry?.coordinates;
            if (!Array.isArray(coords) || coords.length < 2) continue;
            const props = f.properties || {};
            const street = [props.housenumber, props.street].filter(Boolean).join(' ').trim();
            const city = props.city || props.locality || '';
            const addr = [street, city, props.state, props.country].filter(Boolean).join(', ');
            results.push({
              name: props.name || street || city || 'Location',
              address: addr || `${Number(coords[1]).toFixed(5)}, ${Number(coords[0]).toFixed(5)}`,
              latitude: Number(coords[1]),
              longitude: Number(coords[0]),
              hint: `${props.name || ''} ${props.osm_value || ''} ${addr}`
            });
          }
        }
      } catch {}

      if (results.length === 0) {
        try {
          const nResp = await fetchUrlText(`https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&limit=6&q=${encodeURIComponent(q)}`);
          if (nResp.status === 200) {
            const arr = JSON.parse(nResp.body);
            for (const o of (Array.isArray(arr) ? arr : [])) {
              const la = Number(o.lat);
              const lo = Number(o.lon);
              if (Number.isNaN(la) || Number.isNaN(lo)) continue;
              const disp = String(o.display_name || '');
              results.push({
                name: String(o.name || disp.split(',')[0] || 'Location').trim(),
                address: disp,
                latitude: la,
                longitude: lo,
                hint: `${o.name || ''} ${o.category || ''} ${o.type || ''}`
              });
            }
          }
        } catch {}
      }
      sendJson(res, 200, { ok: true, results: results.slice(0, 8) });
      return;
    }

    // 9. Reverse Geocoding Proxy (Resolves street address when user taps map in Web App)
    if (req.method === 'GET' && pathname === '/api/places/reverse') {
      const lat = Number(parsedUrl.searchParams.get('lat'));
      const lon = Number(parsedUrl.searchParams.get('lon'));
      if (Number.isNaN(lat) || Number.isNaN(lon)) {
        sendJson(res, 400, { ok: false, error: 'Invalid coordinates' });
        return;
      }
      try {
        const resp = await fetchUrlText(`https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=${lat}&lon=${lon}`);
        if (resp.status === 200) {
          const obj = JSON.parse(resp.body);
          const disp = String(obj.display_name || '').trim();
          const name = String(obj.name || disp.split(',')[0] || 'Pinned Location').trim();
          sendJson(res, 200, {
            ok: true,
            result: disp ? { name, address: disp, latitude: lat, longitude: lon, hint: `${name} ${obj.type || ''}` } : null
          });
          return;
        }
      } catch {}
      sendJson(res, 200, { ok: true, result: null });
      return;
    }

    sendJson(res, 404, { ok: false, error: 'Not found' });
  } catch (err) {
    sendJson(res, 400, { ok: false, error: err.message || 'Bad request' });
  }
});

// Hourly cleanup of expired undelivered offline queue items
setInterval(cleanupExpiredItems, 60 * 60 * 1000).unref();

// --- Real-Time E2EE Call Relay (Standard RFC 6455 Binary WebSocket on /api/call-stream) ---

server.on('upgrade', (req, socket, head) => {
  try {
    const parsedUrl = new URL(req.url, `http://${req.headers.host || 'localhost'}`);
    if (parsedUrl.pathname !== '/api/call-stream') {
      socket.write('HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n');
      socket.destroy();
      return;
    }
    if (!isAuthorized(req, parsedUrl)) {
      socket.write('HTTP/1.1 401 Unauthorized\r\nConnection: close\r\n\r\n');
      socket.destroy();
      return;
    }

    const wsKey = String(req.headers['sec-websocket-key'] || '').trim();
    const callId = sanitizeId(parsedUrl.searchParams.get('callId'));
    const channel = parsedUrl.searchParams.get('channel') === 'video' ? 'video' : 'audio';
    const userId = sanitizeId(parsedUrl.searchParams.get('userId')) || crypto.randomUUID();
    if (isUserBanned(userId)) {
      pushAudit('security', `Blocked banned call WebSocket: ${userId.slice(0, 10)}`);
      socket.write('HTTP/1.1 403 Forbidden\r\nConnection: close\r\n\r\n');
      socket.destroy();
      return;
    }

    if (!wsKey || !callId) {
      socket.write('HTTP/1.1 400 Bad Request\r\nConnection: close\r\n\r\n');
      socket.destroy();
      return;
    }

    const acceptKey = crypto
      .createHash('sha1')
      .update(wsKey + WS_MAGIC_GUID)
      .digest('base64');

    socket.setNoDelay(true);
    socket.setKeepAlive(true, 15_000);
    socket.write(
      'HTTP/1.1 101 Switching Protocols\r\n' +
      'Upgrade: websocket\r\n' +
      'Connection: Upgrade\r\n' +
      `Sec-WebSocket-Accept: ${acceptKey}\r\n\r\n`
    );

    const roomKey = `${callId}:${channel}`;
    if (!callRooms.has(roomKey)) {
      callRooms.set(roomKey, new Set());
    }
    const room = callRooms.get(roomKey);

    // Replace any stale socket from the same userId in this room
    for (const existing of room) {
      if (existing.userId === userId) {
        room.delete(existing);
        try { existing.socket.destroy(); } catch {}
      }
    }

    const peerEntry = { socket, userId };
    room.add(peerEntry);

    if (room.size >= 2) {
      const readyBuf = Buffer.from('PEER_READY', 'utf8');
      for (const member of room) {
        sendWsFrameSafe(member.socket, 0x01, readyBuf);
      }
    }

    let rxBuf = head && head.length > 0 ? Buffer.from(head) : Buffer.alloc(0);
    let cleanedUp = false;

    const pingTimer = setInterval(() => {
      if (!sendWsFrameSafe(socket, 0x09, Buffer.alloc(0))) {
        cleanup();
      }
    }, 15_000);

    function cleanup() {
      if (cleanedUp) return;
      cleanedUp = true;
      clearInterval(pingTimer);
      room.delete(peerEntry);
      if (room.size === 0) {
        callRooms.delete(roomKey);
      }
      try { socket.destroy(); } catch {}
    }

    function processFrames() {
      while (rxBuf.length >= 2) {
        const b0 = rxBuf[0];
        const b1 = rxBuf[1];
        const opcode = b0 & 0x0f;
        const masked = (b1 & 0x80) !== 0;
        let payloadLen = b1 & 0x7f;
        let offset = 2;

        if (payloadLen === 126) {
          if (rxBuf.length < 4) return;
          payloadLen = rxBuf.readUInt16BE(2);
          offset = 4;
        } else if (payloadLen === 127) {
          if (rxBuf.length < 10) return;
          const high = rxBuf.readUInt32BE(2);
          const low = rxBuf.readUInt32BE(6);
          payloadLen = high * 0x100000000 + low;
          offset = 10;
        }

        if (payloadLen > MAX_WS_FRAME_BYTES) {
          cleanup();
          return;
        }

        const maskLen = masked ? 4 : 0;
        const totalLen = offset + maskLen + payloadLen;
        if (rxBuf.length < totalLen) return;

        let payload = rxBuf.subarray(offset + maskLen, totalLen);
        if (masked) {
          const maskKey = rxBuf.subarray(offset, offset + 4);
          const unmasked = Buffer.allocUnsafe(payloadLen);
          for (let i = 0; i < payloadLen; i++) {
            unmasked[i] = payload[i] ^ maskKey[i & 3];
          }
          payload = unmasked;
        } else {
          payload = Buffer.from(payload);
        }

        rxBuf = rxBuf.subarray(totalLen);

        if (opcode === 0x08) {
          // Close frame
          sendWsFrameSafe(socket, 0x08, Buffer.alloc(0));
          cleanup();
          return;
        } else if (opcode === 0x09) {
          // Ping -> Pong
          sendWsFrameSafe(socket, 0x0a, payload);
        } else if (opcode === 0x02 || opcode === 0x01) {
          // Forward encrypted binary audio/video frame directly to the other peer in this call room
          metrics.callFramesRelayed++;
          metrics.callBytesRelayed += payload.length;
          const maxBacklog = channel === 'video' ? 1024 * 1024 : 64 * 1024;
          for (const other of room) {
            if (other !== peerEntry) {
              sendWsFrameSafe(other.socket, opcode, payload, maxBacklog);
            }
          }
        }
      }
    }

    if (rxBuf.length > 0) processFrames();

    socket.on('data', (chunk) => {
      rxBuf = rxBuf.length === 0 ? chunk : Buffer.concat([rxBuf, chunk]);
      processFrames();
    });
    socket.on('error', cleanup);
    socket.on('close', cleanup);
    socket.on('end', cleanup);
  } catch {
    try { socket.destroy(); } catch {}
  }
});

server.on('error', (err) => {
  if (err && err.code === 'EADDRINUSE') {
    const msg = `Port ${PORT} is already in use (DayPulseServer may already be running). Exiting.`;
    console.warn(`[DayPulseServer] ${msg}`);
    appendLog(msg);
    process.exit(0);
  }
  console.error('[DayPulseServer] Server error:', err.message);
  appendLog(`Server error: ${err.message}`);
  process.exit(1);
});

server.listen(PORT, '0.0.0.0', () => {
  try { fs.writeFileSync(PID_FILE, String(process.pid), 'utf8'); } catch {}
  appendLog(`Started on 0.0.0.0:${PORT} (PID ${process.pid})`);
  console.log('\n======================================================');
  console.log('   DayPulse Personal Cloud Relay Server (Zero-Knowledge)');
  console.log('======================================================');
  console.log(`Status Dashboard : http://localhost:${PORT}/`);
  console.log(`Server Passcode  : ${activePasscode || '(none)'}`);
  pushAudit('info', `DayPulseServer v1.3.0 started on port ${PORT}`);
  console.log('Connect URLs for DayPulse -> Chat -> Settings:');
  for (const net of getLocalNetworkUrls()) {
    console.log(`  - ${net.label}: ${net.url}`);
  }
  console.log('\nPress Ctrl+C to stop.\n');
});

function gracefulShutdown() {
  try {
    saveJsonAtomic(USERS_FILE, Object.fromEntries(users));
    saveJsonAtomic(QUEUE_FILE, Object.fromEntries(offlineQueues));
    if (fs.existsSync(PID_FILE)) {
      const savedPid = fs.readFileSync(PID_FILE, 'utf8').trim();
      if (savedPid === String(process.pid)) fs.unlinkSync(PID_FILE);
    }
  } catch {}
  appendLog(`Stopped (PID ${process.pid})`);
  process.exit(0);
}

process.on('SIGINT', gracefulShutdown);
process.on('SIGTERM', gracefulShutdown);
