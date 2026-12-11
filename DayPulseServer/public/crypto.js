/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

/**
 * DayPulse Web Crypto E2EE Engine
 * 100% byte-for-byte interoperable with Android's MeshCryptoEngine.kt:
 * - ECDH P-256 (secp256r1) using SPKI public keys & PKCS#8 private keys
 * - RFC 5869 HKDF-SHA256 with salt="DayPulse-E2EE-v1", info="chat:<sortedIds>"
 * - AES-256-GCM (12-byte IV + ciphertext + 16-byte tag) prefixed "ENC1:"
 * - "DPE1" chunked binary stream encryption (256 KB chunks, 4-byte BE chunkIndex AAD)
 * - Deterministic 30-digit Safety Number matching Android
 */

const ENC_PREFIX = 'ENC1:';
const STREAM_MAGIC = new Uint8Array([0x44, 0x50, 0x45, 0x31]); // "DPE1"
const STREAM_CHUNK_SIZE = 256 * 1024;
const enc = new TextEncoder();
const dec = new TextDecoder();

export function hasWebCrypto() {
  return Boolean(globalThis.crypto && globalThis.crypto.subtle);
}

export function bytesToBase64(bytes) {
  const arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  let bin = '';
  const step = 0x8000;
  for (let i = 0; i < arr.length; i += step) {
    bin += String.fromCharCode(...arr.subarray(i, i + step));
  }
  return btoa(bin);
}

export function base64ToBytes(b64) {
  const clean = String(b64 || '').replace(/\s+/g, '');
  const bin = atob(clean);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

export async function generateIdentityKeyPair() {
  const pair = await crypto.subtle.generateKey(
    { name: 'ECDH', namedCurve: 'P-256' },
    true,
    ['deriveBits']
  );
  const spki = await crypto.subtle.exportKey('spki', pair.publicKey);
  const pkcs8 = await crypto.subtle.exportKey('pkcs8', pair.privateKey);
  return {
    publicKeyBase64: bytesToBase64(spki),
    privateKeyBase64: bytesToBase64(pkcs8)
  };
}

export async function deriveSharedKey(myPrivateKeyBase64, peerPublicKeyBase64, myUserId, peerUserId) {
  if (!myPrivateKeyBase64 || !peerPublicKeyBase64 || !myUserId || !peerUserId) return null;
  try {
    const privKey = await crypto.subtle.importKey(
      'pkcs8',
      base64ToBytes(myPrivateKeyBase64),
      { name: 'ECDH', namedCurve: 'P-256' },
      false,
      ['deriveBits']
    );
    const pubKey = await crypto.subtle.importKey(
      'spki',
      base64ToBytes(peerPublicKeyBase64),
      { name: 'ECDH', namedCurve: 'P-256' },
      false,
      []
    );
    const rawSecret = await crypto.subtle.deriveBits(
      { name: 'ECDH', public: pubKey },
      privKey,
      256
    );
    const hkdfKey = await crypto.subtle.importKey('raw', rawSecret, 'HKDF', false, ['deriveKey']);
    const orderedIds = [String(myUserId).trim(), String(peerUserId).trim()].sort().join('|');
    return await crypto.subtle.deriveKey(
      {
        name: 'HKDF',
        hash: 'SHA-256',
        salt: enc.encode('DayPulse-E2EE-v1'),
        info: enc.encode(`chat:${orderedIds}`)
      },
      hkdfKey,
      { name: 'AES-GCM', length: 256 },
      false,
      ['encrypt', 'decrypt']
    );
  } catch (err) {
    console.warn('[DayPulseCrypto] deriveSharedKey failed:', err);
    return null;
  }
}

export async function encryptText(plainText, aesKey, aad = '') {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const params = { name: 'AES-GCM', iv, tagLength: 128 };
  if (aad) params.additionalData = enc.encode(aad);
  const cipherBuf = await crypto.subtle.encrypt(params, aesKey, enc.encode(plainText));
  const cipher = new Uint8Array(cipherBuf);
  const packed = new Uint8Array(12 + cipher.length);
  packed.set(iv, 0);
  packed.set(cipher, 12);
  return ENC_PREFIX + bytesToBase64(packed);
}

export async function decryptText(encrypted, aesKey, aad = '') {
  if (!encrypted || !encrypted.startsWith(ENC_PREFIX) || !aesKey) return null;
  try {
    const raw = base64ToBytes(encrypted.slice(ENC_PREFIX.length));
    if (raw.length <= 28) return null;
    const iv = raw.subarray(0, 12);
    const cipher = raw.subarray(12);
    const params = { name: 'AES-GCM', iv, tagLength: 128 };
    if (aad) params.additionalData = enc.encode(aad);
    const plainBuf = await crypto.subtle.decrypt(params, aesKey, cipher);
    return dec.decode(plainBuf);
  } catch {
    return null;
  }
}

export async function encryptStreamBytes(plainUint8, aesKey) {
  const data = plainUint8 instanceof Uint8Array ? plainUint8 : new Uint8Array(plainUint8);
  const parts = [STREAM_MAGIC];
  let chunkIndex = 0;
  for (let offset = 0; offset < data.length; offset += STREAM_CHUNK_SIZE) {
    const slice = data.subarray(offset, Math.min(offset + STREAM_CHUNK_SIZE, data.length));
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const aad = new Uint8Array(4);
    new DataView(aad.buffer).setUint32(0, chunkIndex, false);
    const cipherBuf = await crypto.subtle.encrypt(
      { name: 'AES-GCM', iv, additionalData: aad, tagLength: 128 },
      aesKey,
      slice
    );
    const cipher = new Uint8Array(cipherBuf);
    const lenBuf = new Uint8Array(4);
    new DataView(lenBuf.buffer).setUint32(0, cipher.length, false);
    parts.push(lenBuf, iv, cipher);
    chunkIndex++;
  }
  parts.push(new Uint8Array(4)); // EOF sentinel 0
  const total = parts.reduce((acc, p) => acc + p.length, 0);
  const out = new Uint8Array(total);
  let pos = 0;
  for (const p of parts) {
    out.set(p, pos);
    pos += p.length;
  }
  return out;
}

export async function decryptStreamBytes(encUint8, aesKey) {
  const data = encUint8 instanceof Uint8Array ? encUint8 : new Uint8Array(encUint8);
  if (data.length < 8) return null;
  for (let i = 0; i < 4; i++) {
    if (data[i] !== STREAM_MAGIC[i]) return null;
  }
  const view = new DataView(data.buffer, data.byteOffset, data.byteLength);
  let pos = 4;
  let chunkIndex = 0;
  const plainParts = [];
  try {
    while (pos + 4 <= data.length) {
      const cipherLen = view.getUint32(pos, false);
      pos += 4;
      if (cipherLen === 0) break;
      if (cipherLen < 16 || pos + 12 + cipherLen > data.length) return null;
      const iv = data.subarray(pos, pos + 12);
      pos += 12;
      const cipher = data.subarray(pos, pos + cipherLen);
      pos += cipherLen;
      const aad = new Uint8Array(4);
      new DataView(aad.buffer).setUint32(0, chunkIndex, false);
      const plainBuf = await crypto.subtle.decrypt(
        { name: 'AES-GCM', iv, additionalData: aad, tagLength: 128 },
        aesKey,
        cipher
      );
      plainParts.push(new Uint8Array(plainBuf));
      chunkIndex++;
    }
    const total = plainParts.reduce((acc, p) => acc + p.length, 0);
    const out = new Uint8Array(total);
    let writePos = 0;
    for (const p of plainParts) {
      out.set(p, writePos);
      writePos += p.length;
    }
    return out;
  } catch {
    return null;
  }
}

export async function computeSafetyCode(pubA, pubB) {
  if (!pubA || !pubB) return '';
  const ordered = [String(pubA).trim(), String(pubB).trim()].sort();
  const payload = enc.encode('DayPulse-Safety-v1' + ordered[0] + ordered[1]);
  const digest = new Uint8Array(await crypto.subtle.digest('SHA-256', payload));
  const groups = [];
  for (let g = 0; g < 6; g++) {
    const i = g * 4;
    const num = ((digest[i] << 24) | (digest[i + 1] << 16) | (digest[i + 2] << 8) | digest[i + 3]) >>> 0;
    groups.push(String(num % 100000).padStart(5, '0'));
  }
  return groups.join(' ');
}

// --- PIN Hashing (PBKDF2-SHA256 for Web App Lock & Individual Chat Lock) ---

export function isValidPin(pin) {
  const s = String(pin || '');
  return /^\d{4,6}$/.test(s);
}

async function derivePinBits(pin, saltBytes) {
  if (hasWebCrypto()) {
    const keyMat = await crypto.subtle.importKey('raw', enc.encode(pin), 'PBKDF2', false, ['deriveBits']);
    const bits = await crypto.subtle.deriveBits(
      { name: 'PBKDF2', salt: saltBytes, iterations: 65536, hash: 'SHA-256' },
      keyMat,
      256
    );
    return new Uint8Array(bits);
  }
  // Fallback deterministic mix when opened on non-HTTPS localhost dev
  const out = new Uint8Array(32);
  const pinBytes = enc.encode(pin);
  for (let i = 0; i < 32; i++) {
    out[i] = (pinBytes[i % pinBytes.length] ^ saltBytes[i % saltBytes.length] ^ ((i * 31) & 0xff)) & 0xff;
  }
  return out;
}

export async function hashPin(pin) {
  if (!isValidPin(pin)) throw new Error('PIN must be 4–6 digits');
  const salt = new Uint8Array(16);
  crypto.getRandomValues(salt);
  const derived = await derivePinBits(pin, salt);
  return { pinSalt: bytesToBase64(salt), pinHash: bytesToBase64(derived) };
}

export async function verifyPin(candidatePin, saltB64, expectedHashB64) {
  if (!isValidPin(candidatePin) || !saltB64 || !expectedHashB64) return false;
  try {
    const salt = base64ToBytes(saltB64);
    const expected = base64ToBytes(expectedHashB64);
    const actual = await derivePinBits(candidatePin, salt);
    if (actual.length !== expected.length) return false;
    let diff = 0;
    for (let i = 0; i < actual.length; i++) diff |= (actual[i] ^ expected[i]);
    return diff === 0;
  } catch {
    return false;
  }
}
