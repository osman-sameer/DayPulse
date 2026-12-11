/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

/**
 * DayPulse MeshProtocol JSON Codecs (100% compatible with Android MessagingModels.kt)
 */

export const EDIT_WINDOW_MS = 5 * 60 * 1000;

export function formatLastSeen(lastSeenMs, nowMs = Date.now()) {
  const ts = Number(lastSeenMs || 0);
  if (!ts || ts <= 0) return '';
  const diffMs = Math.max(0, nowMs - ts);
  if (diffMs < 60_000) return 'Last seen just now';
  const diffMin = Math.floor(diffMs / 60_000);
  if (diffMin < 60) return `Last seen ${diffMin}m ago`;
  const seen = new Date(ts);
  const now = new Date(nowMs);
  const timeText = seen.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });
  const sameDay = seen.getFullYear() === now.getFullYear()
    && seen.getMonth() === now.getMonth()
    && seen.getDate() === now.getDate();
  if (sameDay) return `Last seen today at ${timeText}`;
  const yest = new Date(nowMs - 86400000);
  const isYest = seen.getFullYear() === yest.getFullYear()
    && seen.getMonth() === yest.getMonth()
    && seen.getDate() === yest.getDate();
  if (isYest) return `Last seen yesterday at ${timeText}`;
  const dateText = seen.toLocaleDateString([], { month: 'short', day: 'numeric' });
  return `Last seen ${dateText} at ${timeText}`;
}

export function normalizeHandle(raw) {
  const stripped = String(raw || '').trim().replace(/^@+/, '').toLowerCase().replace(/[^a-z0-9_.]/g, '').slice(0, 24);
  return stripped ? `@${stripped}` : '';
}

export function computeConnectCode(userId) {
  const clean = String(userId || '').replace(/[^a-zA-Z0-9]/g, '').toUpperCase();
  return `DP-${clean.slice(0, 6).padEnd(6, '0')}`;
}

export function encodeEnvelope(e) {
  return JSON.stringify({
    et: e.envelopeType,
    mid: e.messageId || '',
    sid: e.senderId || '',
    sh: e.senderHandle || '',
    sn: e.senderName || '',
    tid: e.targetPeerId || '',
    ct: e.chatType || 'TEXT',
    b: e.bodyText || '',
    p: e.payloadJson || '',
    sp: Number(e.senderPort || 0),
    ts: Number(e.timestampEpochMs || Date.now()),
    pk: e.senderPublicKey || '',
    enc: e.isEncrypted ? 1 : 0
  });
}

export function decodeEnvelope(raw) {
  try {
    const m = typeof raw === 'string' ? JSON.parse(raw) : raw;
    if (!m || !m.et || !m.sid) return null;
    return {
      envelopeType: String(m.et),
      messageId: String(m.mid || ''),
      senderId: String(m.sid),
      senderHandle: String(m.sh || ''),
      senderName: String(m.sn || ''),
      targetPeerId: String(m.tid || ''),
      chatType: String(m.ct || 'TEXT'),
      bodyText: String(m.b || ''),
      payloadJson: String(m.p || ''),
      senderPort: Number(m.sp || 0),
      timestampEpochMs: Number(m.ts || Date.now()),
      senderPublicKey: String(m.pk || ''),
      isEncrypted: m.enc === 1 || m.enc === '1' || m.enc === true
    };
  } catch {
    return null;
  }
}

export function encodeInnerChatPayload(bodyText, payloadJson = '') {
  return JSON.stringify({ b: String(bodyText || ''), p: String(payloadJson || '') });
}

export function decodeInnerChatPayload(raw) {
  try {
    const m = JSON.parse(raw);
    if (m && ('b' in m || 'p' in m)) {
      return { bodyText: String(m.b || ''), payloadJson: String(m.p || '') };
    }
    return null;
  } catch {
    return null;
  }
}

export function encodeChatEdit(p) {
  return JSON.stringify({
    mid: p.targetMessageId,
    b: p.newBodyText,
    ea: Number(p.editedAtEpochMs || Date.now()),
    gid: p.groupId || ''
  });
}

export function decodeChatEdit(raw) {
  try {
    const m = JSON.parse(raw);
    if (!m || !m.mid) return null;
    return {
      targetMessageId: String(m.mid),
      newBodyText: String(m.b || ''),
      editedAtEpochMs: Number(m.ea || Date.now()),
      groupId: String(m.gid || '')
    };
  } catch {
    return null;
  }
}

export function encodeSharedTask(t) {
  const epochDay = Math.floor(new Date(t.scheduledDate + 'T00:00:00Z').getTime() / 86400000);
  return JSON.stringify({
    t: t.title,
    d: t.description || '',
    tt: t.taskType || 'SIMPLE',
    l: t.label || 'General',
    sd: epochDay,
    sm: Number(t.startTimeMinutes ?? 540),
    em: Number(t.endTimeMinutes ?? 600),
    rt: t.repeatType || 'NONE',
    rm: Number(t.repeatDaysMask || 0),
    ci: Number(t.accentColorIndex || 0),
    rc: t.reminderTimesCsv || ''
  });
}

export function decodeSharedTask(raw) {
  try {
    const m = JSON.parse(raw);
    if (!m || !m.t) return null;
    const epochDay = Number(m.sd || Math.floor(Date.now() / 86400000));
    const dateIso = new Date(epochDay * 86400000).toISOString().slice(0, 10);
    return {
      title: String(m.t),
      description: String(m.d || ''),
      taskType: String(m.tt || 'SIMPLE'),
      label: String(m.l || 'General'),
      scheduledDate: dateIso,
      startTimeMinutes: Number(m.sm ?? 540),
      endTimeMinutes: Number(m.em ?? 600),
      repeatType: String(m.rt || 'NONE'),
      repeatDaysMask: Number(m.rm || 0),
      accentColorIndex: Number(m.ci || 0),
      reminderTimesCsv: String(m.rc || '')
    };
  } catch {
    return null;
  }
}

export function encodeSharedNote(n) {
  return JSON.stringify({
    t: n.title || 'Untitled Note',
    c: n.contentText || '',
    s: n.spansJson || '[]',
    l: n.label || 'General',
    ci: Number(n.accentColorIndex || 0)
  });
}

export function decodeSharedNote(raw) {
  try {
    const m = JSON.parse(raw);
    if (!m || !('t' in m)) return null;
    return {
      title: String(m.t || 'Shared Note'),
      contentText: String(m.c || ''),
      spansJson: String(m.s || '[]'),
      label: String(m.l || 'General'),
      accentColorIndex: Number(m.ci || 0)
    };
  } catch {
    return null;
  }
}

export function encodeFriendReminder(r) {
  const epochDay = Math.floor(new Date((r.date || todayIso()) + 'T00:00:00Z').getTime() / 86400000);
  return JSON.stringify({
    t: r.title,
    n: r.note || '',
    d: epochDay,
    tm: Number(r.reminderTimeMinutes ?? 540),
    l: r.label || 'Personal',
    rt: r.repeatType || 'NONE'
  });
}

export function decodeFriendReminder(raw) {
  try {
    const m = JSON.parse(raw);
    if (!m || !m.t) return null;
    const epochDay = Number(m.d || Math.floor(Date.now() / 86400000));
    return {
      title: String(m.t),
      note: String(m.n || ''),
      date: new Date(epochDay * 86400000).toISOString().slice(0, 10),
      reminderTimeMinutes: Number(m.tm ?? 540),
      label: String(m.l || 'Personal'),
      repeatType: String(m.rt || 'NONE')
    };
  } catch {
    return null;
  }
}

export function encodeSharedMedia(p) {
  return JSON.stringify({
    fn: p.fileName || 'file',
    mt: p.mimeType || 'application/octet-stream',
    sz: Number(p.fileSizeBytes || 0),
    lp: p.localPath || '',
    tp: p.thumbnailPath || '',
    dur: Number(p.durationMs || 0),
    cap: p.caption || ''
  });
}

export function decodeSharedMedia(raw) {
  try {
    const m = JSON.parse(raw);
    if (!m || !m.fn) return null;
    return {
      fileName: String(m.fn),
      mimeType: String(m.mt || 'application/octet-stream'),
      fileSizeBytes: Number(m.sz || 0),
      localPath: String(m.lp || ''),
      thumbnailPath: String(m.tp || ''),
      durationMs: Number(m.dur || 0),
      caption: String(m.cap || '')
    };
  } catch {
    return null;
  }
}

export function encodeSharedLocation(p) {
  return JSON.stringify({
    lat: Number(p.latitude),
    lng: Number(p.longitude),
    lb: p.label || '',
    nt: p.note || '',
    lv: p.isLive ? 1 : 0,
    ex: Number(p.expiresAtEpochMs || 0),
    lu: Number(p.lastUpdatedEpochMs || Date.now()),
    st: p.isStopped ? 1 : 0
  });
}

export function decodeSharedLocation(raw) {
  try {
    const m = JSON.parse(raw);
    if (!m || m.lat === undefined || m.lng === undefined) return null;
    return {
      latitude: Number(m.lat),
      longitude: Number(m.lng),
      label: String(m.lb || ''),
      note: String(m.nt || ''),
      isLive: m.lv === 1 || m.lv === '1' || m.lv === true,
      expiresAtEpochMs: Number(m.ex || 0),
      lastUpdatedEpochMs: Number(m.lu || Date.now()),
      isStopped: m.st === 1 || m.st === '1' || m.st === true
    };
  } catch {
    return null;
  }
}

export function isLocationCurrentlyLive(loc, now = Date.now()) {
  return Boolean(loc && loc.isLive && !loc.isStopped && loc.expiresAtEpochMs > now);
}

export function encodeLiveLocationUpdate(p) {
  return JSON.stringify({
    mid: p.targetMessageId,
    lat: Number(p.latitude),
    lng: Number(p.longitude),
    ua: Number(p.updatedAtEpochMs || Date.now()),
    st: p.isStopped ? 1 : 0,
    gid: p.groupId || ''
  });
}

export function decodeLiveLocationUpdate(raw) {
  try {
    const m = JSON.parse(raw);
    if (!m || !m.mid || m.lat === undefined || m.lng === undefined) return null;
    return {
      targetMessageId: String(m.mid),
      latitude: Number(m.lat),
      longitude: Number(m.lng),
      updatedAtEpochMs: Number(m.ua || Date.now()),
      isStopped: m.st === 1 || m.st === '1' || m.st === true,
      groupId: String(m.gid || '')
    };
  } catch {
    return null;
  }
}

export function encodeGroupMembers(members) {
  return JSON.stringify(
    (members || []).map((m) => ({
      id: m.peerId,
      h: m.handle || '',
      n: m.displayName || '',
      pk: m.publicKeyBase64 || ''
    }))
  );
}

export function decodeGroupMembers(raw) {
  try {
    const arr = typeof raw === 'string' ? JSON.parse(raw) : raw;
    if (!Array.isArray(arr)) return [];
    return arr.filter((x) => x && x.id).map((x) => ({
      peerId: String(x.id),
      handle: String(x.h || ''),
      displayName: String(x.n || x.h || 'Member'),
      publicKeyBase64: String(x.pk || '')
    }));
  } catch {
    return [];
  }
}

export function encodeGroupMeta(p) {
  return JSON.stringify({
    gid: p.groupId,
    gn: p.name,
    cid: p.creatorId || '',
    m: encodeGroupMembers(p.members),
    act: p.action || 'CREATE'
  });
}

export function decodeGroupMeta(raw) {
  try {
    const m = JSON.parse(raw);
    if (!m || !m.gid) return null;
    return {
      groupId: String(m.gid),
      name: String(m.gn || 'Group Chat'),
      creatorId: String(m.cid || ''),
      members: decodeGroupMembers(m.m || '[]'),
      action: String(m.act || 'CREATE')
    };
  } catch {
    return null;
  }
}

export function encodeGroupMessageInner(p) {
  return JSON.stringify({
    gid: p.groupId,
    gn: p.groupName || 'Group Chat',
    b: p.bodyText || '',
    p: p.payloadJson || '',
    m: p.membersJson || '[]'
  });
}

export function decodeGroupMessageInner(raw) {
  try {
    const m = JSON.parse(raw);
    if (!m || !m.gid) return null;
    return {
      groupId: String(m.gid),
      groupName: String(m.gn || 'Group Chat'),
      bodyText: String(m.b || ''),
      payloadJson: String(m.p || ''),
      membersJson: String(m.m || '[]')
    };
  } catch {
    return null;
  }
}

export function encodeTripPlan(plan) {
  const stopsJson = JSON.stringify(
    (plan.stops || []).map((s) => ({
      id: s.id,
      n: s.name || 'Trip Stop',
      c: s.category || 'Meetup',
      lat: Number(s.latitude),
      lng: Number(s.longitude),
      addr: s.address || '',
      nt: s.note || '',
      tm: s.timeText || '',
      by: s.addedByName || '',
      eb: s.lastEditedByName || '',
      ua: Number(s.updatedAtEpochMs || 0),
      ns: JSON.stringify((s.notes || []).map((x) => ({ id: x.id, au: x.authorName, tx: x.text, ts: Number(x.createdAtEpochMs || 0) }))),
      lk: JSON.stringify((s.links || []).map((x) => ({ id: x.id, ti: x.title, u: x.url, by: x.addedByName || '' }))),
      md: JSON.stringify((s.media || []).map((x) => ({
        id: x.id,
        cp: x.caption || '',
        mt: x.mimeType || 'image/jpeg',
        lp: '',
        pb: x.previewBase64 || '',
        by: x.addedByName || '',
        ts: Number(x.createdAtEpochMs || 0)
      })))
    }))
  );
  return JSON.stringify({
    gid: plan.groupId,
    tt: plan.tripTitle || 'Group Trip',
    dt: plan.tripDateText || '',
    tn: plan.tripNotes || '',
    st: stopsJson,
    ua: Number(plan.updatedAtEpochMs || Date.now()),
    by: plan.updatedByName || ''
  });
}

export function decodeTripPlan(raw) {
  if (!raw) return null;
  try {
    const m = typeof raw === 'string' ? JSON.parse(raw) : raw;
    if (!m || !m.gid) return null;
    const rawStops = typeof m.st === 'string' ? JSON.parse(m.st || '[]') : (m.st || []);
    const stops = (Array.isArray(rawStops) ? rawStops : []).map((s) => {
      const notes = safeArr(s.ns).map((x) => ({
        id: String(x.id || crypto.randomUUID()),
        authorName: String(x.au || 'Member'),
        text: String(x.tx || ''),
        createdAtEpochMs: Number(x.ts || 0)
      })).filter((x) => x.text);
      const links = safeArr(s.lk).map((x) => ({
        id: String(x.id || crypto.randomUUID()),
        title: String(x.ti || x.u || 'Link'),
        url: String(x.u || ''),
        addedByName: String(x.by || '')
      })).filter((x) => x.url);
      const media = safeArr(s.md).map((x) => ({
        id: String(x.id || crypto.randomUUID()),
        caption: String(x.cp || ''),
        mimeType: String(x.mt || 'image/jpeg'),
        localPath: '',
        previewBase64: String(x.pb || ''),
        addedByName: String(x.by || ''),
        createdAtEpochMs: Number(x.ts || 0)
      }));
      return {
        id: String(s.id || crypto.randomUUID()),
        name: String(s.n || 'Trip Stop'),
        category: String(s.c || 'Meetup'),
        latitude: Number(s.lat),
        longitude: Number(s.lng),
        address: String(s.addr || ''),
        note: String(s.nt || ''),
        timeText: String(s.tm || ''),
        addedByName: String(s.by || ''),
        lastEditedByName: String(s.eb || ''),
        updatedAtEpochMs: Number(s.ua || 0),
        notes,
        links,
        media
      };
    }).filter((s) => !Number.isNaN(s.latitude) && !Number.isNaN(s.longitude));
    return {
      groupId: String(m.gid),
      tripTitle: String(m.tt || 'Group Trip'),
      tripDateText: String(m.dt || ''),
      tripNotes: String(m.tn || ''),
      stops,
      updatedAtEpochMs: Number(m.ua || Date.now()),
      updatedByName: String(m.by || '')
    };
  } catch {
    return null;
  }
}

function safeArr(val) {
  if (!val) return [];
  if (Array.isArray(val)) return val;
  try {
    const parsed = JSON.parse(val);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function haversineKm(lat1, lng1, lat2, lng2) {
  const R = 6371;
  const dLat = (lat2 - lat1) * Math.PI / 180;
  const dLng = (lng2 - lng1) * Math.PI / 180;
  const a = Math.sin(dLat / 2) ** 2 +
    Math.cos(lat1 * Math.PI / 180) * Math.cos(lat2 * Math.PI / 180) * Math.sin(dLng / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(Math.min(1, Math.max(0, a))));
}

export function totalTripDistanceKm(stops) {
  if (!stops || stops.length < 2) return 0;
  let sum = 0;
  for (let i = 0; i < stops.length - 1; i++) {
    sum += haversineKm(stops[i].latitude, stops[i].longitude, stops[i + 1].latitude, stops[i + 1].longitude);
  }
  return sum;
}

export function formatDistance(km) {
  if (km < 1) return `${Math.round(km * 1000)} m`;
  return `${km.toFixed(1)} km (${(km * 0.621371).toFixed(1)} mi)`;
}

export function formatCoordinates(lat, lng) {
  return `${Math.abs(lat).toFixed(5)}° ${lat >= 0 ? 'N' : 'S'}, ${Math.abs(lng).toFixed(5)}° ${lng >= 0 ? 'E' : 'W'}`;
}

export function normalizeExternalUrl(raw) {
  const t = String(raw || '').trim();
  if (!t) return '';
  return /^(https?:|geo:)/i.test(t) ? t : `https://${t}`;
}

export function suggestTripCategory(hint) {
  const s = String(hint || '').toLowerCase();
  if (/(hotel|motel|inn|resort|hostel|airbnb|cabin|camp|lodge|stay)/.test(s)) return 'Stay';
  if (/(restaurant|cafe|coffee|bistro|bakery|pizza|burger|sushi|bar|pub|diner|grill|kitchen|food|starbucks)/.test(s)) return 'Food';
  if (/(parking|garage|valet|park & ride)/.test(s)) return 'Parking';
  if (/(park|beach|museum|trail|zoo|garden|monument|pier|bridge|tower|lake|falls|canyon|vista|lookout|gallery)/.test(s)) return 'Attraction';
  return 'Meetup';
}

export function parseGoogleMapsUrlOrCoords(raw) {
  const t = String(raw || '').trim();
  if (!t) return null;
  const rawPair = t.match(/^\s*(-?\d{1,2}\.\d{3,})\s*,\s*(-?\d{1,3}\.\d{3,})\s*$/);
  if (rawPair) {
    return { name: 'Pinned Coordinates', address: formatCoordinates(+rawPair[1], +rawPair[2]), latitude: +rawPair[1], longitude: +rawPair[2], suggestedCategory: 'Meetup' };
  }
  const slugMatch = t.match(/\/maps\/place\/([^/?@]+)/);
  const slugName = slugMatch ? decodeURIComponent(slugMatch[1].replace(/\+/g, ' ')).trim() : '';
  const bang = t.match(/!3d(-?\d{1,2}\.\d+)!4d(-?\d{1,3}\.\d+)/);
  if (bang) {
    const name = slugName || 'Google Maps Pin';
    return { name, address: formatCoordinates(+bang[1], +bang[2]), latitude: +bang[1], longitude: +bang[2], suggestedCategory: suggestTripCategory(name) };
  }
  const qCoords = t.match(/[?&](?:q|ll|destination)=(-?\d{1,2}\.\d+)(?:,|%2C)(-?\d{1,3}\.\d+)(?:\(([^)]+)\))?/);
  if (qCoords) {
    const lbl = qCoords[3] ? decodeURIComponent(qCoords[3].replace(/\+/g, ' ')).trim() : slugName || 'Google Maps Pin';
    return { name: lbl, address: formatCoordinates(+qCoords[1], +qCoords[2]), latitude: +qCoords[1], longitude: +qCoords[2], suggestedCategory: suggestTripCategory(lbl) };
  }
  const atCoords = t.match(/@(-?\d{1,2}\.\d+),(-?\d{1,3}\.\d+)/);
  if (atCoords) {
    const name = slugName || 'Google Maps Location';
    return { name, address: formatCoordinates(+atCoords[1], +atCoords[2]), latitude: +atCoords[1], longitude: +atCoords[2], suggestedCategory: suggestTripCategory(name) };
  }
  return null;
}

export function todayIso() {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

export function formatMinutesToTime(totalMin) {
  const m = ((totalMin % 1440) + 1440) % 1440;
  const h24 = Math.floor(m / 60);
  const mins = m % 60;
  const ampm = h24 >= 12 ? 'PM' : 'AM';
  const h12 = h24 % 12 === 0 ? 12 : h24 % 12;
  return `${h12}:${String(mins).padStart(2, '0')} ${ampm}`;
}

export function taskOccursOnDate(task, dateIso) {
  if (!task || !task.scheduledDate) return false;
  if (dateIso < task.scheduledDate) return false;
  const rt = task.repeatType || 'NONE';
  if (rt === 'NONE') return dateIso === task.scheduledDate;
  const d = new Date(dateIso + 'T12:00:00');
  const dow = d.getDay(); // 0=Sun..6=Sat
  if (rt === 'DAILY') return true;
  if (rt === 'WEEKDAYS') return dow >= 1 && dow <= 5;
  if (rt === 'WEEKENDS') return dow === 0 || dow === 6;
  if (rt === 'WEEKLY') {
    const startDow = new Date(task.scheduledDate + 'T12:00:00').getDay();
    return dow === startDow;
  }
  if (rt === 'MONTHLY') {
    const startDom = Number(task.scheduledDate.slice(8, 10));
    return d.getDate() === startDom;
  }
  return dateIso === task.scheduledDate;
}
