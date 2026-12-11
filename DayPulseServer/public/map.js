/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

/**
 * Zero-API-Key Interactive OpenStreetMap Canvas Component for DayPulse Mobile Web App
 * Supports touch drag pan, pinch & wheel zoom, numbered route polylines, pulsing live pins,
 * clickable marker hit-testing, tile caching, and offline coordinate-grid fallback.
 */

const tileCache = new Map();

function lngToWorldX(lng, worldSize) {
  return ((lng + 180) / 360) * worldSize;
}
function latToWorldY(lat, worldSize) {
  const clamped = Math.max(-85.0511, Math.min(85.0511, lat));
  const rad = (clamped * Math.PI) / 180;
  return ((1 - Math.log(Math.tan(rad) + 1 / Math.cos(rad)) / Math.PI) / 2) * worldSize;
}
function worldXToLng(wx, worldSize) {
  return (((wx / worldSize) * 360 - 180 + 540) % 360) - 180;
}
function worldYToLat(wy, worldSize) {
  const n = Math.PI - (2 * Math.PI * wy) / worldSize;
  return (180 / Math.PI) * Math.atan(Math.sinh(n));
}

export function createInteractiveMap(container, opts = {}) {
  const canvas = document.createElement('canvas');
  canvas.style.width = '100%';
  canvas.style.height = '100%';
  canvas.style.display = 'block';
  canvas.style.touchAction = 'none';
  container.innerHTML = '';
  container.style.position = 'relative';
  container.appendChild(canvas);

  const state = {
    lat: opts.centerLat ?? 37.7749,
    lng: opts.centerLng ?? -122.4194,
    zoom: opts.initialZoom ?? 14,
    markers: opts.markers || [],
    route: opts.route || [],
    interactive: opts.interactive !== false,
    onTapCoordinate: opts.onTapCoordinate || null,
    onTapMarker: opts.onTapMarker || null,
    onRequestMyLocation: opts.onRequestMyLocation || null
  };

  if (opts.showControls !== false) {
    const controls = document.createElement('div');
    controls.className = 'map-controls';
    controls.innerHTML = `
      <button type="button" class="map-ctrl-btn" data-act="in" aria-label="Zoom in">+</button>
      <button type="button" class="map-ctrl-btn" data-act="out" aria-label="Zoom out">−</button>
      ${state.onRequestMyLocation ? '<button type="button" class="map-ctrl-btn" data-act="gps" aria-label="My location">◎</button>' : ''}
    `;
    controls.addEventListener('click', (e) => {
      const btn = e.target.closest('button');
      if (!btn) return;
      e.stopPropagation();
      const act = btn.dataset.act;
      if (act === 'in') { state.zoom = Math.min(18, state.zoom + 1); draw(); }
      if (act === 'out') { state.zoom = Math.max(3, state.zoom - 1); draw(); }
      if (act === 'gps' && state.onRequestMyLocation) state.onRequestMyLocation();
    });
    container.appendChild(controls);
  }

  let dpr = window.devicePixelRatio || 1;
  let width = 300;
  let height = 220;

  function resize() {
    const rect = container.getBoundingClientRect();
    width = Math.max(100, rect.width || 300);
    height = Math.max(100, rect.height || 220);
    dpr = window.devicePixelRatio || 1;
    canvas.width = Math.round(width * dpr);
    canvas.height = Math.round(height * dpr);
    draw();
  }

  function loadTile(z, x, y) {
    const key = `${z}/${x}/${y}`;
    if (tileCache.has(key)) return tileCache.get(key);
    const img = new Image();
    img.crossOrigin = 'anonymous';
    img.referrerPolicy = 'no-referrer-when-downgrade';
    const entry = { img, loaded: false };
    tileCache.set(key, entry);
    if (tileCache.size > 120) {
      const firstKey = tileCache.keys().next().value;
      tileCache.delete(firstKey);
    }
    img.onload = () => { entry.loaded = true; draw(); };
    img.src = `https://tile.openstreetmap.org/${z}/${x}/${y}.png`;
    return entry;
  }

  function draw() {
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.save();
    ctx.scale(dpr, dpr);
    ctx.fillStyle = '#e6eff8';
    ctx.fillRect(0, 0, width, height);

    const intZoom = Math.max(3, Math.min(18, Math.floor(state.zoom)));
    const scale = Math.pow(2, state.zoom - intZoom);
    const tilePx = 256 * scale;
    const worldSize = 256 * Math.pow(2, state.zoom);
    const cx = lngToWorldX(state.lng, worldSize);
    const cy = latToWorldY(state.lat, worldSize);
    const maxTile = 1 << intZoom;

    // Offline grid backdrop
    ctx.strokeStyle = '#d2e1f0';
    ctx.lineWidth = 1;
    const step = 48;
    for (let gx = -(cx % step); gx < width; gx += step) {
      ctx.beginPath(); ctx.moveTo(gx, 0); ctx.lineTo(gx, height); ctx.stroke();
    }
    for (let gy = -(cy % step); gy < height; gy += step) {
      ctx.beginPath(); ctx.moveTo(0, gy); ctx.lineTo(width, gy); ctx.stroke();
    }

    // OSM tiles
    const minTx = Math.floor((cx - width / 2) / tilePx);
    const maxTx = Math.floor((cx + width / 2) / tilePx);
    const minTy = Math.floor((cy - height / 2) / tilePx);
    const maxTy = Math.floor((cy + height / 2) / tilePx);
    for (let tx = minTx; tx <= maxTx; tx++) {
      for (let ty = minTy; ty <= maxTy; ty++) {
        if (ty < 0 || ty >= maxTile) continue;
        const wrappedX = ((tx % maxTile) + maxTile) % maxTile;
        const entry = loadTile(intZoom, wrappedX, ty);
        const dx = tx * tilePx - cx + width / 2;
        const dy = ty * tilePx - cy + height / 2;
        if (entry.loaded) {
          ctx.drawImage(entry.img, dx, dy, tilePx + 0.5, tilePx + 0.5);
        }
      }
    }

    // Route polyline
    if (state.route.length >= 2) {
      ctx.save();
      ctx.strokeStyle = '#3B5BDB';
      ctx.lineWidth = 4;
      ctx.setLineDash([8, 5]);
      ctx.lineCap = 'round';
      ctx.lineJoin = 'round';
      ctx.beginPath();
      state.route.forEach(([la, lo], i) => {
        const px = lngToWorldX(lo, worldSize) - cx + width / 2;
        const py = latToWorldY(la, worldSize) - cy + height / 2;
        if (i === 0) ctx.moveTo(px, py); else ctx.lineTo(px, py);
      });
      ctx.stroke();
      ctx.restore();
    }

    // Markers
    for (const m of state.markers) {
      const px = lngToWorldX(m.longitude, worldSize) - cx + width / 2;
      const py = latToWorldY(m.latitude, worldSize) - cy + height / 2;
      if (px < -60 || px > width + 60 || py < -60 || py > height + 60) continue;

      if (m.isLive) {
        ctx.fillStyle = 'rgba(239,68,68,0.24)';
        ctx.beginPath(); ctx.arc(px, py, 20, 0, Math.PI * 2); ctx.fill();
      }
      ctx.fillStyle = m.color || '#3B5BDB';
      ctx.beginPath(); ctx.arc(px, py, 13, 0, Math.PI * 2); ctx.fill();
      ctx.strokeStyle = '#FFFFFF';
      ctx.lineWidth = 2.5;
      ctx.stroke();

      ctx.fillStyle = '#FFFFFF';
      ctx.font = 'bold 11px system-ui, -apple-system, sans-serif';
      ctx.textAlign = 'center';
      ctx.textBaseline = 'middle';
      ctx.fillText(String(m.badgeText || '•'), px, py + 0.5);

      if (m.label) {
        const lbl = String(m.label).slice(0, 22);
        ctx.font = '600 10.5px system-ui, -apple-system, sans-serif';
        const tw = ctx.measureText(lbl).width + 10;
        const bx = px - tw / 2;
        const by = py - 32;
        ctx.fillStyle = 'rgba(255,255,255,0.93)';
        ctx.beginPath();
        ctx.roundRect(bx, by, tw, 17, 6);
        ctx.fill();
        ctx.fillStyle = '#0F172A';
        ctx.fillText(lbl, px, by + 9);
      }
    }

    // Attribution badge
    ctx.fillStyle = 'rgba(15,23,42,0.6)';
    ctx.font = '9px system-ui, sans-serif';
    ctx.textAlign = 'right';
    ctx.textBaseline = 'bottom';
    ctx.fillText('© OpenStreetMap', width - 6, height - 4);
    ctx.restore();
  }

  // Pointer & touch gestures
  if (state.interactive) {
    const pointers = new Map();
    let dragStart = null;
    let moved = false;
    let lastPinchDist = null;

    canvas.addEventListener('pointerdown', (e) => {
      canvas.setPointerCapture(e.pointerId);
      pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
      if (pointers.size === 1) {
        dragStart = { x: e.clientX, y: e.clientY, lat: state.lat, lng: state.lng };
        moved = false;
      } else {
        lastPinchDist = null;
      }
    });

    canvas.addEventListener('pointermove', (e) => {
      if (!pointers.has(e.pointerId)) return;
      const prev = pointers.get(e.pointerId);
      pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });

      if (pointers.size === 1 && dragStart) {
        const dx = e.clientX - prev.x;
        const dy = e.clientY - prev.y;
        if (Math.hypot(e.clientX - dragStart.x, e.clientY - dragStart.y) > 7) moved = true;
        const worldSize = 256 * Math.pow(2, state.zoom);
        const cx = lngToWorldX(state.lng, worldSize) - dx;
        const cy = latToWorldY(state.lat, worldSize) - dy;
        state.lng = worldXToLng(cx, worldSize);
        state.lat = worldYToLat(cy, worldSize);
        draw();
      } else if (pointers.size === 2) {
        moved = true;
        const [p1, p2] = Array.from(pointers.values());
        const dist = Math.hypot(p1.x - p2.x, p1.y - p2.y);
        if (lastPinchDist && dist > 10) {
          state.zoom = Math.max(3, Math.min(18, state.zoom + Math.log2(dist / lastPinchDist)));
          draw();
        }
        lastPinchDist = dist;
      }
    });

    canvas.addEventListener('pointerup', (e) => {
      pointers.delete(e.pointerId);
      if (pointers.size === 0 && !moved) {
        const rect = canvas.getBoundingClientRect();
        const tapX = e.clientX - rect.left;
        const tapY = e.clientY - rect.top;
        const worldSize = 256 * Math.pow(2, state.zoom);
        const cx = lngToWorldX(state.lng, worldSize);
        const cy = latToWorldY(state.lat, worldSize);

        if (state.onTapMarker && state.markers.length > 0) {
          let best = null;
          let bestDist = 26;
          for (const m of state.markers) {
            const mx = lngToWorldX(m.longitude, worldSize) - cx + width / 2;
            const my = latToWorldY(m.latitude, worldSize) - cy + height / 2;
            const d = Math.hypot(tapX - mx, tapY - my);
            if (d <= bestDist) { bestDist = d; best = m; }
          }
          if (best) { state.onTapMarker(best); return; }
        }
        if (state.onTapCoordinate) {
          const tapLat = worldYToLat(cy + (tapY - height / 2), worldSize);
          const tapLng = worldXToLng(cx + (tapX - width / 2), worldSize);
          state.onTapCoordinate(tapLat, tapLng);
        }
      }
      if (pointers.size < 2) lastPinchDist = null;
    });

    canvas.addEventListener('wheel', (e) => {
      e.preventDefault();
      state.zoom = Math.max(3, Math.min(18, state.zoom + (e.deltaY < 0 ? 0.6 : -0.6)));
      draw();
    }, { passive: false });
  }

  const ro = new ResizeObserver(() => resize());
  ro.observe(container);
  setTimeout(resize, 0);

  return {
    setView(lat, lng, zoom) {
      state.lat = lat;
      state.lng = lng;
      if (typeof zoom === 'number') state.zoom = zoom;
      draw();
    },
    setData({ markers, route }) {
      if (markers) state.markers = markers;
      if (route) state.route = route;
      draw();
    },
    getCenter() { return { lat: state.lat, lng: state.lng, zoom: state.zoom }; },
    destroy() { ro.disconnect(); }
  };
}
