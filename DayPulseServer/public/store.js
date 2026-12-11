/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

/**
 * DayPulse Web App Offline Persistence (IndexedDB)
 * Stores tasks, daily logs, rich notes, friends, E2EE messages, groups, group messages,
 * trip plans, themes, wallpapers, and user account/keys entirely locally in the browser.
 */

const DB_NAME = 'daypulse_web_db';
const DB_VERSION = 1;
const STORES = ['kv', 'tasks', 'logs', 'notes', 'friends', 'messages', 'groups', 'groupMessages', 'blobs'];

let dbPromise = null;

function openDb() {
  if (dbPromise) return dbPromise;
  dbPromise = new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      for (const name of STORES) {
        if (!db.objectStoreNames.contains(name)) {
          db.createObjectStore(name, { keyPath: 'id' });
        }
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
  return dbPromise;
}

async function runTx(storeName, mode, fn) {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(storeName, mode);
    const store = tx.objectStore(storeName);
    const result = fn(store);
    tx.oncomplete = () => resolve(result?.result ?? result);
    tx.onerror = () => reject(tx.error);
  });
}

export async function getAll(storeName) {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(storeName, 'readonly');
    const req = tx.objectStore(storeName).getAll();
    req.onsuccess = () => resolve(req.result || []);
    req.onerror = () => reject(req.error);
  });
}

export async function getOne(storeName, id) {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(storeName, 'readonly');
    const req = tx.objectStore(storeName).get(id);
    req.onsuccess = () => resolve(req.result || null);
    req.onerror = () => reject(req.error);
  });
}

export async function putOne(storeName, obj) {
  return runTx(storeName, 'readwrite', (s) => s.put(obj));
}

export async function deleteOne(storeName, id) {
  return runTx(storeName, 'readwrite', (s) => s.delete(id));
}

export async function clearStore(storeName) {
  return runTx(storeName, 'readwrite', (s) => s.clear());
}

export async function getKv(key, fallback = null) {
  const row = await getOne('kv', key);
  return row ? row.value : fallback;
}

export async function setKv(key, value) {
  return putOne('kv', { id: key, value });
}

export async function saveMediaBlob(id, blob, mimeType) {
  return putOne('blobs', { id, blob, mimeType });
}

export async function getMediaBlobUrl(id) {
  const row = await getOne('blobs', id);
  if (!row || !row.blob) return null;
  return URL.createObjectURL(row.blob);
}

export const DEFAULT_SETTINGS = {
  profile: { name: '', birthday: '', photoDataUrl: '', dailyGoalMin: 180 },
  themeMode: 'SYSTEM', // SYSTEM | DAY | NIGHT
  activeThemeId: 'default',
  customThemes: [], // up to 4: { id, name, primary, secondary, tertiary, isDefault }
  chatWallpaper: 'default',
  labels: ['Health', 'Work', 'Groceries / Errands', 'Personal', 'Fitness', 'Study'],
  account: {
    userId: '',
    displayName: '',
    handle: '',
    connectCode: '',
    publicKeyBase64: '',
    privateKeyBase64: '',
    passcode: '',
    signedIn: false
  },
  appLock: {
    enabled: false,
    pinSalt: '',
    pinHash: '',
    autoLockSeconds: 0,
    lockedPeerIds: []
  },
  chatPrivacy: {
    shareLastSeen: true,
    readReceiptsEnabled: true
  }
};
