/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

'use strict';

/**
 * DayPulse Visual Plate Renderer
 * ------------------------------
 * Generates high-resolution, annotated UI screen illustrations and architecture
 * diagrams (PNG) for the DayPulse Product Design Document & User Manual.
 *
 * Run:
 *   node docs/render_manual_images.js
 */

const fs = require('fs');
const path = require('path');
const os = require('os');
const { execFileSync } = require('child_process');

const OUT_DIR = path.join(__dirname, 'images');
fs.mkdirSync(OUT_DIR, { recursive: true });

function findBrowser() {
  const candidates = [
    'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
    'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe',
    'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
    'C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe'
  ];
  for (const p of candidates) {
    if (fs.existsSync(p)) return p;
  }
  throw new Error('Could not find Microsoft Edge or Google Chrome to render PNG plates.');
}

const COMMON_CSS = `
  * { box-sizing: border-box; margin: 0; padding: 0; }
  body {
    width: 1200px;
    height: 700px;
    font-family: 'Segoe UI', -apple-system, BlinkMacSystemFont, Roboto, sans-serif;
    background: linear-gradient(135deg, #f8fafc 0%, #eef2ff 55%, #f0fdfa 100%);
    color: #0f172a;
    overflow: hidden;
    display: flex;
    flex-direction: column;
    padding: 24px 30px;
  }
  .plate-header {
    display: flex;
    justify-content: space-between;
    align-items: center;
    margin-bottom: 16px;
    padding-bottom: 10px;
    border-bottom: 2px solid #e2e8f0;
  }
  .plate-title { font-size: 22px; font-weight: 800; color: #1e293b; letter-spacing: -0.3px; }
  .plate-sub { font-size: 13px; color: #475569; margin-top: 2px; }
  .badge-pill {
    background: #3B5BDB;
    color: #fff;
    font-size: 11px;
    font-weight: 700;
    padding: 5px 12px;
    border-radius: 999px;
    letter-spacing: 0.4px;
    text-transform: uppercase;
  }
  .stage {
    flex: 1;
    display: flex;
    gap: 24px;
    align-items: stretch;
    min-height: 0;
  }
  .phone {
    width: 312px;
    background: #0f172a;
    border-radius: 34px;
    padding: 9px;
    box-shadow: 0 18px 40px rgba(15, 23, 42, 0.18), 0 0 0 1px rgba(148, 163, 184, 0.25);
    display: flex;
    flex-direction: column;
    flex-shrink: 0;
  }
  .screen {
    flex: 1;
    background: #F6F8FC;
    border-radius: 26px;
    overflow: hidden;
    display: flex;
    flex-direction: column;
    position: relative;
  }
  .screen.dark {
    background: #0B1120;
    color: #f1f5f9;
  }
  .status-bar {
    height: 22px;
    padding: 0 16px;
    display: flex;
    justify-content: space-between;
    align-items: center;
    font-size: 10px;
    font-weight: 700;
    color: #334155;
    background: #ffffff;
  }
  .screen.dark .status-bar { background: #131C31; color: #cbd5e1; }
  .app-body {
    flex: 1;
    padding: 10px 12px;
    display: flex;
    flex-direction: column;
    gap: 8px;
    overflow: hidden;
    position: relative;
  }
  .card {
    background: #ffffff;
    border-radius: 14px;
    padding: 10px 11px;
    box-shadow: 0 2px 8px rgba(15,23,42,0.05);
    border: 1px solid #e2e8f0;
  }
  .screen.dark .card {
    background: #131C31;
    border-color: #1e293b;
  }
  .nav-bar {
    height: 48px;
    background: #ffffff;
    border-top: 1px solid #e2e8f0;
    display: flex;
    justify-content: space-around;
    align-items: center;
    padding: 0 6px;
  }
  .screen.dark .nav-bar { background: #131C31; border-color: #1e293b; }
  .nav-item {
    display: flex;
    flex-direction: column;
    align-items: center;
    font-size: 9px;
    font-weight: 600;
    color: #64748b;
    gap: 2px;
    position: relative;
  }
  .nav-item.active { color: #3B5BDB; }
  .nav-dot {
    width: 28px;
    height: 18px;
    border-radius: 999px;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 11px;
  }
  .nav-item.active .nav-dot { background: #dbeafe; }
  .nav-badge {
    position: absolute;
    top: -3px;
    right: -4px;
    background: #E03131;
    color: #fff;
    font-size: 8px;
    font-weight: 800;
    padding: 1px 4px;
    border-radius: 999px;
  }
  .fab {
    position: absolute;
    right: 12px;
    bottom: 58px;
    width: 40px;
    height: 40px;
    border-radius: 13px;
    background: #3B5BDB;
    color: #fff;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 22px;
    font-weight: 700;
    box-shadow: 0 6px 14px rgba(59,91,219,0.4);
  }
  .callouts {
    flex: 1;
    display: flex;
    flex-direction: column;
    gap: 10px;
    justify-content: center;
  }
  .callout {
    background: #ffffff;
    border-radius: 14px;
    padding: 11px 14px;
    border: 1px solid #dbe4f0;
    box-shadow: 0 4px 12px rgba(15, 23, 42, 0.05);
    display: flex;
    gap: 12px;
    align-items: flex-start;
  }
  .num {
    width: 26px;
    height: 26px;
    border-radius: 999px;
    background: #3B5BDB;
    color: #ffffff;
    font-size: 13px;
    font-weight: 800;
    display: flex;
    align-items: center;
    justify-content: center;
    flex-shrink: 0;
  }
  .num.teal { background: #0CA678; }
  .num.amber { background: #F59F00; }
  .num.violet { background: #7950F2; }
  .num.rose { background: #E03131; }
  .pin {
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 18px;
    height: 18px;
    border-radius: 999px;
    background: #E03131;
    color: #fff;
    font-size: 10px;
    font-weight: 800;
    border: 2px solid #fff;
    box-shadow: 0 2px 6px rgba(0,0,0,0.3);
    position: absolute;
    z-index: 20;
  }
  .callout h4 { font-size: 14px; font-weight: 700; color: #1e293b; margin-bottom: 2px; }
  .callout p { font-size: 12px; color: #475569; line-height: 1.42; }
  .chip {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    padding: 2px 7px;
    border-radius: 999px;
    font-size: 9px;
    font-weight: 700;
  }
  .progress-track {
    height: 7px;
    background: #e2e8f0;
    border-radius: 999px;
    overflow: hidden;
  }
  .progress-fill { height: 100%; border-radius: 999px; }
  .row { display: flex; align-items: center; gap: 6px; }
  .between { display: flex; align-items: center; justify-content: space-between; }
  .btn {
    padding: 5px 10px;
    border-radius: 8px;
    font-size: 10px;
    font-weight: 700;
    text-align: center;
  }
  .avatar {
    width: 30px;
    height: 30px;
    border-radius: 999px;
    background: linear-gradient(135deg,#3B5BDB,#7950F2);
    color: #fff;
    font-size: 11px;
    font-weight: 800;
    display: flex;
    align-items: center;
    justify-content: center;
  }
`;

function navBar(activeIdx, badge = '2') {
  const items = [
    { icon: '💬', label: 'Chat', badge },
    { icon: '📅', label: 'Calendar' },
    { icon: '✓', label: 'Today' },
    { icon: '⚙', label: 'Settings' }
  ];
  return `<div class="nav-bar">${items.map((it, idx) => `
    <div class="nav-item ${idx === activeIdx ? 'active' : ''}">
      <div class="nav-dot">${it.icon}</div>
      <span>${it.label}</span>
      ${it.badge ? `<span class="nav-badge">${it.badge}</span>` : ''}
    </div>`).join('')}</div>`;
}

function wrapHtml(title, subtitle, badge, bodyHtml, extraCss = '') {
  return `<!doctype html><html><head><meta charset="utf-8"><style>${COMMON_CSS}${extraCss}</style></head>
  <body>
    <div class="plate-header">
      <div>
        <div class="plate-title">${title}</div>
        <div class="plate-sub">${subtitle}</div>
      </div>
      <div class="badge-pill">${badge}</div>
    </div>
    <div class="stage">${bodyHtml}</div>
  </body></html>`;
}

const PLATES = [
  // 1. Product Ecosystem & 3-Tier E2EE Architecture
  {
    file: '01_overview_architecture.png',
    html: wrapHtml(
      'DayPulse Ecosystem & 3-Tier E2EE Hybrid Architecture',
      'Offline-first Android productivity suite paired with zero-knowledge local mesh and personal PC cloud relay',
      'ARCHITECTURE',
      `
      <div style="flex:1;display:flex;flex-direction:column;gap:16px;">
        <div style="display:grid;grid-template-columns:1.05fr 1.15fr 1.05fr;gap:16px;flex:1;">
          <!-- Left: Core Productivity -->
          <div class="card" style="padding:16px;display:flex;flex-direction:column;gap:10px;border-top:4px solid #3B5BDB;">
            <div style="font-size:14px;font-weight:800;color:#3B5BDB;">📱 Productivity & Local Engine</div>
            <div style="font-size:11.5px;color:#475569;">100% offline Room DB (v8) + DataStore + SQLCipher/Android Keystore at-rest encryption</div>
            <div style="display:flex;flex-direction:column;gap:7px;margin-top:4px;">
              <div style="background:#eef2ff;padding:8px 10px;border-radius:10px;font-size:12px;"><strong>Calendar & Today Tabs</strong><br/><span style="color:#475569;font-size:11px;">Simple Done/Not-Done + Complex Productive/Idle tracking</span></div>
              <div style="background:#f0fdfa;padding:8px 10px;border-radius:10px;font-size:12px;"><strong>Rich-Text Notes</strong><br/><span style="color:#475569;font-size:11px;">Bold, Italic, Highlight, H1/H2, Checklists, Labels & Pinning</span></div>
              <div style="background:#fffbeb;padding:8px 10px;border-radius:10px;font-size:12px;"><strong>3 Glance Home Widgets</strong><br/><span style="color:#475569;font-size:11px;">Today List (4×3), Simple (2×2), Complex (4×2) — Theme-synced</span></div>
              <div style="background:#f5f3ff;padding:8px 10px;border-radius:10px;font-size:12px;"><strong>Themes, Avatar & Summaries</strong><br/><span style="color:#475569;font-size:11px;">Up to 4 custom 3-color themes + scheduled Daily Summary</span></div>
            </div>
          </div>

          <!-- Center: 3-Tier Hybrid Transport -->
          <div class="card" style="padding:16px;display:flex;flex-direction:column;gap:10px;border-top:4px solid #0CA678;">
            <div style="font-size:14px;font-weight:800;color:#0CA678;">🔒 3-Tier E2EE Hybrid Routing</div>
            <div style="font-size:11.5px;color:#475569;">Every chat, media file, group message & call frame is encrypted with <strong>ECDH P-256 + AES-256-GCM</strong> before leaving the phone.</div>
            <div style="display:flex;flex-direction:column;gap:9px;flex:1;justify-content:center;">
              <div style="border:2px solid #0CA678;background:#ecfdf5;border-radius:12px;padding:10px 12px;">
                <div class="between"><strong style="font-size:12.5px;color:#065f46;">Tier 1 · Direct Wi-Fi LAN Mesh</strong><span class="chip" style="background:#0CA678;color:#fff;">Fastest</span></div>
                <div style="font-size:11px;color:#065f46;margin-top:3px;">NSD/mDNS + UDP discovery, raw TCP sockets, HD H.264 Video & Screen Share, direct LAN file streaming</div>
              </div>
              <div style="text-align:center;font-size:11px;font-weight:700;color:#64748b;">↓ If on different Wi-Fi, 4G/5G, or friend offline ↓</div>
              <div style="border:2px solid #3B5BDB;background:#eef2ff;border-radius:12px;padding:10px 12px;">
                <div class="between"><strong style="font-size:12.5px;color:#1e3a8a;">Tier 2 · Personal PC Cloud + Tailscale</strong><span class="chip" style="background:#3B5BDB;color:#fff;">Anywhere</span></div>
                <div style="font-size:11px;color:#1e3a8a;margin-top:3px;">Zero-knowledge Node.js relay on your PC (SSE push, 14-day offline queue, auto-deleting media, @Find &amp; live WebSocket 4G/5G voice/video/screen calls)</div>
              </div>
              <div style="text-align:center;font-size:11px;font-weight:700;color:#64748b;">↓ If Wi-Fi & internet are unavailable ↓</div>
              <div style="border:2px solid #7950F2;background:#f5f3ff;border-radius:12px;padding:10px 12px;">
                <div class="between"><strong style="font-size:12.5px;color:#4c1d95;">Tier 3 · Local Bluetooth Fallback</strong><span class="chip" style="background:#7950F2;color:#fff;">Zero Wi-Fi</span></div>
                <div style="font-size:11px;color:#4c1d95;margin-top:3px;">BLE GATT + unpaired BLE L2CAP CoC & Classic RFCOMM for offline chat, media, and automatic Bluetooth voice calling</div>
              </div>
            </div>
          </div>

          <!-- Right: Social & Communication -->
          <div class="card" style="padding:16px;display:flex;flex-direction:column;gap:10px;border-top:4px solid #7950F2;">
            <div style="font-size:14px;font-weight:800;color:#7950F2;">💬 Private Messaging & Calling</div>
            <div style="font-size:11.5px;color:#475569;">No third-party cloud, no phone number required — local accounts & cryptographic Safety Codes</div>
            <div style="display:flex;flex-direction:column;gap:7px;margin-top:4px;">
              <div style="background:#f5f3ff;padding:8px 10px;border-radius:10px;font-size:12px;"><strong>1-on-1 &amp; Group Chats (2+ Friends)</strong><br/><span style="color:#475569;font-size:11px;">Pairwise E2EE fan-out, ↗ Sent / ↙ Received badges, rich avatar notification popups &amp; photo previews</span></div>
              <div style="background:#fef3c7;padding:8px 10px;border-radius:10px;font-size:12px;"><strong>VIP Friends & Auto-Sync</strong><br/><span style="color:#475569;font-size:11px;">Shared tasks/reminders auto-add to calendar; mutual-consent VIP Wallpaper Sync</span></div>
              <div style="background:#ecfdf5;padding:8px 10px;border-radius:10px;font-size:12px;"><strong>Voice, Video & Screen Share</strong><br/><span style="color:#475569;font-size:11px;">Wi-Fi/BT voice calls, hardware H.264 video & screen share with 1×–4× pinch zoom</span></div>
              <div style="background:#fee2e2;padding:8px 10px;border-radius:10px;font-size:12px;"><strong>User Controls</strong><br/><span style="color:#475569;font-size:11px;">Clear Chat history without unfriending; custom Light/Dark wallpapers</span></div>
            </div>
          </div>
        </div>
        <div style="background:#0f172a;color:#e2e8f0;border-radius:12px;padding:10px 18px;display:flex;justify-content:space-between;align-items:center;font-size:12px;">
          <span><strong>Security Guarantee:</strong> Private keys never leave Android Keystore/device storage. PC Cloud Server only sees encrypted ciphertext blobs.</span>
          <span style="color:#38bdf8;font-weight:700;">Android 8.0+ (API 26–35) · Kotlin · Compose · Room v8 · Node.js</span>
        </div>
      </div>
      `
    )
  },

  // 2. Calendar Landing Screen & Animated + FAB
  {
    file: '02_calendar_and_fab.png',
    html: wrapHtml(
      'Tab 1: Calendar (Landing Screen) & Animated "+" Speed-Dial',
      'Monthly progress overview, interactive profile display photo, daily agenda cards, and quick-create FAB menu',
      'CORE PRODUCTIVITY',
      `
      <!-- Phone 1: Calendar -->
      <div class="phone">
        <div class="screen">
          <div class="status-bar"><span>9:41</span><span>5G  100%</span></div>
          <div class="app-body">
            <span class="pin" style="top:12px;right:8px;">1</span>
            <div class="between" style="padding:2px 2px 4px;">
              <div>
                <div style="font-size:15px;font-weight:800;color:#0f172a;">December 2026</div>
                <div style="font-size:10px;color:#64748b;">Good morning, Alex</div>
              </div>
              <div class="avatar" style="position:relative;">AC<span style="position:absolute;bottom:-2px;right:-2px;width:11px;height:11px;border-radius:99px;background:#3B5BDB;border:1.5px solid #fff;font-size:7px;display:flex;align-items:center;justify-content:center;">📷</span></div>
            </div>
            <!-- Calendar Grid -->
            <div class="card" style="padding:8px 10px;position:relative;">
              <span class="pin" style="top:-6px;right:8px;">2</span>
              <div style="display:grid;grid-template-columns:repeat(7,1fr);text-align:center;font-size:9px;font-weight:700;color:#64748b;margin-bottom:5px;">
                <span>S</span><span>M</span><span>T</span><span>W</span><span>T</span><span>F</span><span>S</span>
              </div>
              <div style="display:grid;grid-template-columns:repeat(7,1fr);gap:3px;text-align:center;font-size:10px;font-weight:600;">
                ${[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21].map(d => {
                  const sel = d === 10;
                  const dot = d === 10 ? '#F59F00' : (d < 10 && d % 2 === 0 ? '#2B8A3E' : (d > 10 && d % 3 === 0 ? '#3B5BDB' : ''));
                  return `<div style="padding:4px 0;border-radius:8px;${sel ? 'background:#3B5BDB;color:#fff;' : 'color:#1e293b;'}">
                    <div>${d}</div>
                    <div style="height:4px;margin-top:2px;display:flex;justify-content:center;">${dot ? `<span style="width:4px;height:4px;border-radius:99px;background:${sel ? '#FFD43B' : dot};"></span>` : ''}</div>
                  </div>`;
                }).join('')}
              </div>
              <div class="row" style="justify-content:center;gap:10px;margin-top:6px;font-size:8.5px;color:#64748b;">
                <span><b style="color:#3B5BDB;">●</b> Scheduled</span>
                <span><b style="color:#F59F00;">●</b> Active</span>
                <span><b style="color:#2B8A3E;">●</b> Completed</span>
              </div>
            </div>
            <!-- Agenda -->
            <div class="between" style="font-size:11px;font-weight:700;color:#334155;padding:0 2px;">
              <span>Thu, Dec 10 Agenda (3)</span>
              <span style="color:#3B5BDB;font-size:10px;">Track Live →</span>
            </div>
            <div class="card" style="padding:8px 10px;border-left:4px solid #2B8A3E;position:relative;">
              <span class="pin" style="top:-6px;right:8px;">3</span>
              <div class="between">
                <div>
                  <span class="chip" style="background:#dcfce7;color:#166534;">Health</span>
                  <div style="font-size:11.5px;font-weight:700;margin-top:2px;">Take Morning Vitamins</div>
                  <div style="font-size:9.5px;color:#64748b;">08:00 AM · 🔔 2 reminders</div>
                </div>
                <div style="width:24px;height:24px;border-radius:99px;background:#2B8A3E;color:#fff;display:flex;align-items:center;justify-content:center;font-size:12px;">✓</div>
              </div>
            </div>
            <div class="card" style="padding:8px 10px;border-left:4px solid #0CA678;">
              <div class="between">
                <div>
                  <span class="chip" style="background:#dbeafe;color:#1e40af;">Work · Complex</span>
                  <div style="font-size:11.5px;font-weight:700;margin-top:2px;">Design Sprint Review</div>
                  <div style="font-size:9.5px;color:#0CA678;">45m / 60m · 75%</div>
                </div>
                <span class="btn" style="background:#0CA678;color:#fff;">Active</span>
              </div>
              <div class="progress-track" style="margin-top:5px;"><div class="progress-fill" style="width:75%;background:#0CA678;"></div></div>
            </div>
          </div>
          <div class="fab">+</div>
          ${navBar(1)}
        </div>
      </div>

      <!-- Phone 2: Expanded FAB Menu -->
      <div class="phone">
        <div class="screen">
          <div class="status-bar"><span>9:41</span><span>5G  100%</span></div>
          <div class="app-body" style="background:rgba(15,23,42,0.52);">
            <div style="opacity:0.25;pointer-events:none;">
              <div class="card" style="height:170px;margin-bottom:10px;"></div>
              <div class="card" style="height:70px;margin-bottom:10px;"></div>
              <div class="card" style="height:70px;"></div>
            </div>
            <!-- Speed Dial Menu -->
            <div style="position:absolute;right:14px;bottom:60px;display:flex;flex-direction:column;align-items:flex-end;gap:11px;">
              <div class="row" style="position:relative;">
                <span class="pin" style="top:-8px;left:-14px;">4</span>
                <div style="background:#fff;padding:6px 12px;border-radius:10px;font-size:11.5px;font-weight:700;box-shadow:0 4px 12px rgba(0,0,0,0.2);">New Note</div>
                <div style="width:38px;height:38px;border-radius:12px;background:#0CA678;color:#fff;display:flex;align-items:center;justify-content:center;font-size:16px;box-shadow:0 6px 14px rgba(12,166,120,0.4);">✎</div>
              </div>
              <div class="row" style="position:relative;">
                <span class="pin" style="top:-8px;left:-14px;">5</span>
                <div style="background:#fff;padding:6px 12px;border-radius:10px;font-size:11.5px;font-weight:700;box-shadow:0 4px 12px rgba(0,0,0,0.2);">New Task</div>
                <div style="width:38px;height:38px;border-radius:12px;background:#7950F2;color:#fff;display:flex;align-items:center;justify-content:center;font-size:16px;box-shadow:0 6px 14px rgba(121,80,242,0.4);">☑</div>
              </div>
              <div style="width:44px;height:44px;border-radius:14px;background:#3B5BDB;color:#fff;display:flex;align-items:center;justify-content:center;font-size:22px;font-weight:700;transform:rotate(45deg);box-shadow:0 8px 18px rgba(59,91,219,0.5);">+</div>
            </div>
            <div style="position:absolute;left:14px;top:16px;background:rgba(255,255,255,0.94);padding:8px 12px;border-radius:12px;font-size:10.5px;color:#1e293b;max-width:210px;box-shadow:0 6px 18px rgba(0,0,0,0.2);">
              <strong>Speed-Dial "+" Button</strong><br/>Available on every main tab. Tap once to spring-expand; tap backdrop to dismiss.
            </div>
          </div>
          ${navBar(1)}
        </div>
      </div>

      <!-- Callouts -->
      <div class="callouts">
        <div class="callout"><div class="num">1</div><div><h4>Interactive Profile Display Photo</h4><p>Displays your uploaded gallery photo or captured camera avatar on the landing header. Tap it anytime to change, capture, or remove your photo.</p></div></div>
        <div class="callout"><div class="num teal">2</div><div><h4>Monthly Grid & 3-State Status Dots</h4><p>Tap any date to inspect its agenda. Color-coded dots summarize each day at a glance: <strong>Blue</strong> (Scheduled), <strong>Amber</strong> (In Progress), and <strong>Green</strong> (All Done).</p></div></div>
        <div class="callout"><div class="num amber">3</div><div><h4>Category-Aware Daily Agenda</h4><p>Simple tasks display a one-tap checkmark and reminder count; Complex tasks show live progress bars and jump straight to <strong>Today</strong> via <em>Track Live</em>.</p></div></div>
        <div class="callout"><div class="num teal">4</div><div><h4>Quick "New Note" Action (Pencil)</h4><p>Launches the Rich-Text Note Editor directly from any tab, or opens your saved Notes library for pinned checklists and formatted docs.</p></div></div>
        <div class="callout"><div class="num violet">5</div><div><h4>Quick "New Task" Action</h4><p>Opens <strong>Add New Task</strong> pre-filled with the currently selected calendar date, keeping the bottom bar clean with 4 focused tabs.</p></div></div>
      </div>
      `
    )
  },

  // 3. Today's Tasks Screen
  {
    file: '03_today_tasks.png',
    html: wrapHtml(
      'Tab 3: Today — Split Between Today\'s Tasks & All Saved Notes',
      'Segmented switcher uniting daily Simple/Complex task tracking with searchable, pinnable All Saved Notes',
      'TODAY & NOTES',
      `
      <div class="phone" style="width:340px;">
        <div class="screen">
          <div class="status-bar"><span>11:20</span><span>5G  94%</span></div>
          <div class="app-body">
            <!-- Segmented Today's Tasks | All Notes Split -->
            <div style="background:#e2e8f0;border-radius:12px;padding:3px;display:grid;grid-template-columns:1fr 1fr;gap:3px;position:relative;">
              <span class="pin" style="top:-8px;right:-4px;">1</span>
              <div style="background:#fff;border-radius:9px;padding:5px;text-align:center;font-size:10px;font-weight:800;color:#3B5BDB;box-shadow:0 1px 2px rgba(0,0,0,0.06);">Today's Tasks <span style="background:#eef2ff;color:#3B5BDB;border-radius:99px;padding:0 5px;font-size:8.5px;">6</span></div>
              <div style="padding:5px;text-align:center;font-size:10px;font-weight:700;color:#475569;">All Notes <span style="background:rgba(71,85,105,0.14);color:#475569;border-radius:99px;padding:0 5px;font-size:8.5px;">8</span></div>
            </div>
            <!-- Hero Summary -->
            <div style="background:linear-gradient(135deg,#3B5BDB,#4c6ef5);color:#fff;border-radius:16px;padding:10px 12px;position:relative;">
              <div class="between">
                <div>
                  <div style="font-size:10px;opacity:0.85;font-weight:600;">TODAY'S PROGRESS</div>
                  <div style="font-size:20px;font-weight:800;">67% Complete</div>
                </div>
                <div style="text-align:right;font-size:10px;line-height:1.45;">
                  <div><strong>4 / 6</strong> Done</div>
                  <div><strong>1</strong> Running</div>
                </div>
              </div>
              <div class="progress-track" style="background:rgba(255,255,255,0.25);margin:7px 0;"><div class="progress-fill" style="width:67%;background:#38D9A9;"></div></div>
              <div class="between" style="font-size:9.5px;opacity:0.95;">
                <span>⚡ Productive: <b>1h 42m</b></span>
                <span>⏸ Idle: <b>18m</b></span>
                <span>🎯 Focus: <b>85%</b></span>
              </div>
            </div>

            <!-- Label Filters -->
            <div class="between" style="position:relative;padding:2px 0;">
              <span class="pin" style="top:-12px;right:-5px;">2</span>
              <div class="row" style="gap:4px;">
                <span class="chip" style="background:#3B5BDB;color:#fff;">All</span>
                <span class="chip" style="background:#dcfce7;color:#166534;">Health</span>
                <span class="chip" style="background:#dbeafe;color:#1e40af;">Work</span>
                <span class="chip" style="background:#fef3c7;color:#92400e;">Errands</span>
              </div>
              <span class="chip" style="background:#e2e8f0;color:#334155;">⊞ Grouped</span>
            </div>

            <!-- Simple Task Card -->
            <div style="font-size:10px;font-weight:800;color:#166534;letter-spacing:0.3px;">HEALTH (1)</div>
            <div class="card" style="padding:9px 10px;position:relative;">
              <span class="pin" style="top:-6px;right:8px;">3</span>
              <div class="between" style="margin-bottom:4px;">
                <div class="row"><span class="chip" style="background:#dcfce7;color:#166534;">Health</span><span class="chip" style="background:#f1f5f9;color:#475569;">Simple</span></div>
                <span style="font-size:9.5px;color:#64748b;">🔔 8:00 AM, 8:00 PM</span>
              </div>
              <div style="font-size:12px;font-weight:700;">Take Daily Medication</div>
              <div class="btn" style="margin-top:6px;background:#2B8A3E;color:#fff;width:100%;">✓ Completed (Tap to undo)</div>
            </div>

            <!-- Complex Task Card -->
            <div style="font-size:10px;font-weight:800;color:#1e40af;letter-spacing:0.3px;">WORK (1)</div>
            <div class="card" style="padding:9px 10px;border:1.5px solid #0CA678;position:relative;">
              <span class="pin" style="top:-6px;right:8px;">4</span>
              <div class="between">
                <div class="row"><span class="chip" style="background:#dbeafe;color:#1e40af;">Work</span><span class="chip" style="background:#ecfdf5;color:#065f46;">Complex</span></div>
                <span style="font-size:9.5px;font-weight:700;color:#0CA678;">⏱ Log Time</span>
              </div>
              <div style="font-size:12px;font-weight:700;margin-top:3px;">API Refactor & Unit Tests</div>
              <div style="font-size:9.5px;color:#64748b;">10:00 AM – 12:00 PM · 72%</div>
              <div class="progress-track" style="margin:5px 0;"><div class="progress-fill" style="width:72%;background:#0CA678;"></div></div>
              <div class="row" style="gap:4px;margin-bottom:6px;flex-wrap:wrap;">
                <span class="chip" style="background:#ecfdf5;color:#065f46;">Prod 1h 26m</span>
                <span class="chip" style="background:#fffbeb;color:#b45309;">Idle 14m</span>
                <span class="chip" style="background:#eef2ff;color:#3730a3;">Focus 86%</span>
              </div>
              <div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:5px;position:relative;">
                <span class="pin" style="bottom:-8px;right:-6px;">5</span>
                <div class="btn" style="background:#F59F00;color:#fff;">⏸ Idle</div>
                <div class="btn" style="background:#e2e8f0;color:#64748b;">▶ Resume</div>
                <div class="btn" style="background:#2B8A3E;color:#fff;">■ End</div>
              </div>
            </div>
          </div>
          ${navBar(2)}
        </div>
      </div>

      <div class="callouts">
        <div class="callout"><div class="num">1</div><div><h4>Today's Tasks | All Notes Split Switcher</h4><p>Instantly toggle between <strong>Today's Tasks</strong> (hero summary, completion %, Productive vs. Idle stats) and <strong>All Notes</strong> (every saved rich-text note with search, label filters, pin/unpin, delete, and 1-tap editing — without opening New Note first).</p></div></div>
        <div class="callout"><div class="num violet">2</div><div><h4>Label Filter Bar & Grouped / List Toggle</h4><p>Filter tasks by Health, Work, Groceries/Errands, Personal, Fitness, Study, or custom labels. Switch instantly between <strong>Grouped by Label</strong> sections and a flat chronological list.</p></div></div>
        <div class="callout"><div class="num teal">3</div><div><h4>Simple Task Card (One-Tap Toggle)</h4><p>Built for lightweight habits (meds, calls, errands). No timer clutter — shows scheduled reminder times and a full-width <strong>Mark as Done / Completed</strong> button.</p></div></div>
        <div class="callout"><div class="num amber">4</div><div><h4>Complex Task Telemetry & Manual Log</h4><p>Automatically tracks <strong>Productive Time</strong> while running, <strong>Idle Time</strong> while paused, and calculates <strong>Focus %</strong>. Tap <em>Log Time</em> anytime to manually adjust logged minutes.</p></div></div>
        <div class="callout"><div class="num rose">5</div><div><h4>Start / Idle / Resume / End Controls</h4><p>Synchronizes instantly with Room DB and all 3 Android Home Screen Widgets so you can start on your phone and pause/finish from your home screen.</p></div></div>
      </div>
      `
    )
  },

  // 4. Add Task & Rich Text Notes
  {
    file: '04_add_task_and_notes.png',
    html: wrapHtml(
      'Adaptive Task Creation & Rich-Text Note Editor',
      'Right-sized forms for Simple vs. Complex tasks with multi-reminders, paired with a full rich-text notes editor',
      'CREATE & CAPTURE',
      `
      <!-- Phone 1: Add Task -->
      <div class="phone">
        <div class="screen">
          <div class="status-bar"><span>11:25</span><span>5G  94%</span></div>
          <div class="app-body">
            <div class="between" style="padding:2px 0;">
              <span style="font-size:13px;font-weight:800;">← Add New Task</span>
              <span class="chip" style="background:#eef2ff;color:#3B5BDB;">Dec 10</span>
            </div>
            <!-- Category toggle -->
            <div class="card" style="padding:7px;position:relative;">
              <span class="pin" style="top:-6px;right:6px;">1</span>
              <div style="display:grid;grid-template-columns:1fr 1fr;gap:4px;background:#f1f5f9;padding:3px;border-radius:10px;">
                <div class="btn" style="background:#3B5BDB;color:#fff;">Simple Task</div>
                <div class="btn" style="color:#475569;">Complex Task</div>
              </div>
              <div style="font-size:9px;color:#64748b;margin-top:4px;">Done/Not-Done toggle + customizable multi-reminders</div>
            </div>
            <!-- Labels & Details -->
            <div class="card" style="padding:8px;">
              <div style="font-size:9.5px;font-weight:700;color:#475569;margin-bottom:4px;">Label</div>
              <div class="row" style="flex-wrap:wrap;gap:4px;">
                <span class="chip" style="background:#3B5BDB;color:#fff;">Health</span>
                <span class="chip" style="background:#f1f5f9;color:#475569;">Work</span>
                <span class="chip" style="background:#f1f5f9;color:#475569;">Errands</span>
                <span class="chip" style="background:#eef2ff;color:#3B5BDB;">+ New Label</span>
              </div>
              <div style="margin-top:7px;border:1px solid #cbd5e1;border-radius:8px;padding:6px 8px;font-size:10.5px;color:#0f172a;">Take evening blood pressure meds</div>
            </div>
            <!-- Reminders -->
            <div class="card" style="padding:8px;position:relative;">
              <span class="pin" style="top:-6px;right:6px;">2</span>
              <div class="between">
                <span style="font-size:10.5px;font-weight:700;">Reminders (Multiple)</span>
                <span class="chip" style="background:#0CA678;color:#fff;">ON</span>
              </div>
              <div class="row" style="gap:4px;margin-top:5px;flex-wrap:wrap;">
                <span class="chip" style="background:#eef2ff;color:#3B5BDB;">🔔 8:00 AM ×</span>
                <span class="chip" style="background:#eef2ff;color:#3B5BDB;">🔔 1:00 PM ×</span>
                <span class="chip" style="background:#eef2ff;color:#3B5BDB;">🔔 8:00 PM ×</span>
                <span class="chip" style="background:#f1f5f9;color:#334155;">+ Add Time</span>
              </div>
            </div>
            <!-- Recurrence -->
            <div class="card" style="padding:8px;position:relative;">
              <span class="pin" style="top:-6px;right:6px;">3</span>
              <div style="font-size:10px;font-weight:700;margin-bottom:5px;">Repeat: Weekly</div>
              <div class="row" style="justify-content:space-between;">
                ${['M','T','W','T','F','S','S'].map((d,i)=>`<span style="width:24px;height:24px;border-radius:99px;font-size:9px;font-weight:700;display:flex;align-items:center;justify-content:center;${i<5?'background:#3B5BDB;color:#fff;':'background:#f1f5f9;color:#64748b;'}">${d}</span>`).join('')}
              </div>
            </div>
            <div class="btn" style="background:#3B5BDB;color:#fff;padding:8px;font-size:11px;margin-top:auto;">Save Task & Schedule Alarms</div>
          </div>
        </div>
      </div>

      <!-- Phone 2: Rich Text Notes -->
      <div class="phone">
        <div class="screen">
          <div class="status-bar"><span>11:28</span><span>5G  93%</span></div>
          <div class="app-body">
            <div class="between" style="padding:2px 0;">
              <span style="font-size:13px;font-weight:800;">← Edit Note</span>
              <div class="row" style="gap:6px;">
                <span style="font-size:13px;">📌</span>
                <span class="btn" style="background:#0CA678;color:#fff;padding:4px 9px;">Save</span>
              </div>
            </div>
            <div class="card" style="flex:1;padding:10px;display:flex;flex-direction:column;gap:6px;position:relative;">
              <span class="pin" style="top:-6px;right:6px;">4</span>
              <div class="row" style="gap:4px;">
                <span class="chip" style="background:#dbeafe;color:#1e40af;">Work</span>
                <span class="chip" style="background:#fef3c7;color:#92400e;">Pinned</span>
              </div>
              <div style="font-size:15px;font-weight:800;color:#0f172a;">Q4 Architecture Notes</div>
              <div style="font-size:11px;line-height:1.5;color:#334155;">
                <div style="font-weight:700;color:#3B5BDB;font-size:12px;">Key Milestones</div>
                <div>• Finalize <strong style="background:#fef08a;padding:0 3px;border-radius:3px;">ECDH P-256 E2EE</strong> audit</div>
                <div>• Ship <em>Tailscale Personal Cloud</em> guide</div>
                <div style="margin-top:4px;">☑ Update Glance widget dark palette</div>
                <div>☐ Record release demo walkthrough</div>
                <div style="margin-top:5px;border-left:3px solid #7950F2;padding-left:6px;color:#475569;font-style:italic;">"Keep offline sync fast and zero-knowledge."</div>
              </div>
            </div>
            <!-- Sticky Formatting Toolbar -->
            <div class="card" style="padding:6px 8px;background:#1e293b;color:#f8fafc;position:relative;">
              <span class="pin" style="top:-8px;right:6px;">5</span>
              <div class="between" style="font-size:11px;font-weight:700;">
                <span>↩</span><span>↪</span><span><b>B</b></span><span><i>I</i></span><span><u>U</u></span><span><s>S</s></span>
                <span style="background:#facc15;color:#0f172a;padding:0 4px;border-radius:3px;">H</span>
                <span>H1</span><span>H2</span><span>☑</span><span>❝</span>
              </div>
              <div class="row" style="justify-content:space-between;margin-top:6px;">
                <span style="font-size:9px;color:#94a3b8;">Text Color:</span>
                ${['#0f172a','#3B5BDB','#0CA678','#E03131','#7950F2','#F76707'].map(c=>`<span style="width:14px;height:14px;border-radius:99px;background:${c};border:1.5px solid #fff;"></span>`).join('')}
              </div>
            </div>
          </div>
        </div>
      </div>

      <div class="callouts">
        <div class="callout"><div class="num">1</div><div><h4>Adaptive Form (Simple vs. Complex)</h4><p>Selecting <strong>Simple</strong> shows a single Scheduled Time; switching to <strong>Complex</strong> reveals Start Time, End Time, and live Target Duration for progress calculation.</p></div></div>
        <div class="callout"><div class="num teal">2</div><div><h4>Single or Multiple Reminders</h4><p>Toggle reminders ON to pick quick presets (1×, 2×, 3×/day) or add unlimited custom reminder times. Notifications include a one-tap <strong>Mark Done</strong> action.</p></div></div>
        <div class="callout"><div class="num amber">3</div><div><h4>Flexible Recurrence Engine</h4><p>Choose No Repeat, Daily, Weekdays, Weekends, custom Weekly Mon–Sun days, or Monthly. Each day gets its own tracked occurrence session.</p></div></div>
        <div class="callout"><div class="num violet">4</div><div><h4>Rich-Text Notes & Checklists</h4><p>Create formatted notes with titles, labels, pinned status, interactive checklists, and block quotes. Share any note directly inside E2EE Chat!</p></div></div>
        <div class="callout"><div class="num rose">5</div><div><h4>Keyboard-Aware Formatting Toolbar</h4><p>Supports Undo/Redo, Bold, Italic, Underline, Strikethrough, Yellow Highlight, H1/H2 headings, 6 inline text colors, Bullet/Numbered/Checklist/Quote blocks, and Clear Formatting.</p></div></div>
      </div>
      `
    )
  },

  // 5. Home Screen Widgets Suite
  {
    file: '05_home_screen_widgets.png',
    html: wrapHtml(
      'Android Home Screen Widgets Suite (Jetpack Glance)',
      'Three resizable, bidirectional widgets with live 60-second active progress updates and automatic Day/Night theme sync',
      'HOME WIDGETS',
      `
      <div style="flex:1;display:grid;grid-template-columns:1.15fr 1fr;gap:20px;align-items:stretch;">
        <!-- Left: Wallpaper mockup with 3 widgets -->
        <div style="background:linear-gradient(160deg,#1e293b 0%,#0f172a 55%,#1e1b4b 100%);border-radius:24px;padding:18px;display:flex;flex-direction:column;gap:14px;box-shadow:0 16px 36px rgba(15,23,42,0.22);">
          <div class="between" style="color:#cbd5e1;font-size:11px;font-weight:700;">
            <span>Android Home Screen (Theme-Synced Widgets)</span>
            <span style="color:#38D9A9;">Live Room DB Sync</span>
          </div>

          <!-- Widget 1: Today's Tasks 4x3 -->
          <div style="background:#ffffff;border-radius:18px;padding:12px;color:#0f172a;position:relative;">
            <span class="pin" style="top:-8px;right:10px;">1</span>
            <div class="between" style="margin-bottom:8px;">
              <div><strong style="font-size:12.5px;">DayPulse · Today's Tasks</strong> <span style="font-size:10px;color:#64748b;">(4 × 3)</span></div>
              <span class="btn" style="background:#3B5BDB;color:#fff;padding:3px 8px;">+ Add</span>
            </div>
            <div style="display:flex;flex-direction:column;gap:6px;">
              <div class="between" style="background:#f8fafc;padding:7px 9px;border-radius:10px;border:1px solid #e2e8f0;">
                <div><div style="font-size:11px;font-weight:700;">Take Vitamins</div><div style="font-size:9px;color:#64748b;">Health · Simple</div></div>
                <span class="btn" style="background:#2B8A3E;color:#fff;padding:3px 9px;">✓ Done</span>
              </div>
              <div style="background:#f8fafc;padding:7px 9px;border-radius:10px;border:1.5px solid #0CA678;">
                <div class="between">
                  <div style="flex:1;margin-right:8px;">
                    <div style="font-size:11px;font-weight:700;">API Refactor Sprint</div>
                    <div class="progress-track" style="margin:4px 0;"><div class="progress-fill" style="width:72%;background:#0CA678;"></div></div>
                    <div style="font-size:9px;color:#065f46;">Prod 1h 26m · Idle 14m</div>
                  </div>
                  <div class="row" style="gap:3px;">
                    <span class="btn" style="background:#F59F00;color:#fff;padding:4px 6px;">⏸</span>
                    <span class="btn" style="background:#0CA678;color:#fff;padding:4px 6px;">▶</span>
                    <span class="btn" style="background:#2B8A3E;color:#fff;padding:4px 6px;">■</span>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- Row with Simple 2x2 + Complex 4x2 (Dark Mode Preview) -->
          <div style="display:grid;grid-template-columns:0.85fr 1.35fr;gap:12px;flex:1;">
            <!-- Widget 2: Simple 2x2 -->
            <div style="background:#ECFDF5;border:1.5px solid #34D399;border-radius:18px;padding:12px;display:flex;flex-direction:column;justify-content:space-between;position:relative;">
              <span class="pin" style="top:-8px;right:8px;">2</span>
              <div>
                <div class="between">
                  <span class="chip" style="background:#d1fae5;color:#065f46;">Health</span>
                  <span style="font-size:11px;color:#475569;" title="Switch Task">⇄</span>
                </div>
                <div style="font-size:12px;font-weight:800;color:#064e3b;margin-top:6px;">Take Morning Meds</div>
                <div style="font-size:9.5px;color:#047857;margin-top:2px;">🔔 2 reminders</div>
              </div>
              <div class="btn" style="background:#2B8A3E;color:#fff;padding:7px;font-size:10.5px;">✓ Completed</div>
            </div>

            <!-- Widget 3: Complex 4x2 (Night Mode) -->
            <div style="background:#131C31;border:1.5px solid #38D9A9;border-radius:18px;padding:12px;color:#f8fafc;display:flex;flex-direction:column;justify-content:space-between;position:relative;">
              <span class="pin" style="top:-8px;right:8px;">3</span>
              <div>
                <div class="between">
                  <span class="chip" style="background:#1e3a8a;color:#93c5fd;">Work · Night Sync</span>
                  <span style="font-size:11px;color:#94a3b8;">↻  ⇄</span>
                </div>
                <div class="between" style="margin-top:5px;">
                  <strong style="font-size:12px;">Deep Study Session</strong>
                  <span style="font-size:11px;font-weight:800;color:#38D9A9;">68%</span>
                </div>
                <div class="progress-track" style="background:#1e293b;margin:5px 0;"><div class="progress-fill" style="width:68%;background:#38D9A9;"></div></div>
                <div style="font-size:9.5px;color:#cbd5e1;">Prod 41m · Idle 6m · Focus 87%</div>
              </div>
              <div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:4px;">
                <div class="btn" style="background:#F59F00;color:#0f172a;">⏸ Idle</div>
                <div class="btn" style="background:#38D9A9;color:#0f172a;">▶ Resume</div>
                <div class="btn" style="background:#2B8A3E;color:#fff;">■ End</div>
              </div>
            </div>
          </div>
        </div>

        <!-- Right: Callouts -->
        <div class="callouts">
          <div class="callout"><div class="num">1</div><div><h4>Today's Tasks List Widget (4 × 3)</h4><p>Shows every task scheduled for today in one scrollable card. Simple tasks offer a 1-tap <strong>Mark / Done</strong> pill; Complex tasks display live progress bars plus side <strong>Start/Pause, Resume, End</strong> toggles.</p></div></div>
          <div class="callout"><div class="num teal">2</div><div><h4>Individual Simple Task Widget (2 × 2)</h4><p>Pin a single daily habit (meds, water, calls) directly to your home screen. Shifts to a mint tint when completed. Tap <strong>⇄</strong> in the top-right corner anytime to bind a different task.</p></div></div>
          <div class="callout"><div class="num amber">3</div><div><h4>Individual Complex Task Widget (4 × 2)</h4><p>Dedicated focus dashboard for one deep-work task with live <strong>Productive</strong>, <strong>Idle</strong>, and <strong>Focus %</strong> readouts, manual refresh <strong>↻</strong>, and task switcher <strong>⇄</strong>.</p></div></div>
          <div class="callout"><div class="num violet">4</div><div><h4>Live Theme Sync & Battery-Smart Refresh</h4><p>All 3 widgets automatically mirror your custom 3-color theme and Day/Night/System mode. While a Complex task is running, a lightweight 60s tick keeps progress current; when idle, alarms cancel completely for zero battery drain.</p></div></div>
        </div>
      </div>
      `
    )
  },

  // 6. Chat Landing Hub & Internal Tabs (Chats, Groups, Discover)
  {
    file: '06_chat_hub_and_groups.png',
    html: wrapHtml(
      'Tab 1 (Landing Page): Clean Chat Hub with Chats, Groups & Discover Tabs',
      'Chat is now the leftmost landing tab with a compact profile header, 3 internal tabs (Chats | Groups | Discover), and decluttered contact tiles',
      'CHAT LANDING HUB',
      `
      <!-- Phone 1: Chats Internal Tab -->
      <div class="phone">
        <div class="screen">
          <div class="status-bar"><span>2:15</span><span>5G  88%</span></div>
          <div class="app-body">
            <!-- Compact Header -->
            <div class="between" style="position:relative;">
              <span class="pin" style="top:-6px;right:-4px;">1</span>
              <div class="row" style="gap:8px;">
                <div class="avatar" style="width:32px;height:32px;background:linear-gradient(135deg,#3B5BDB,#7950F2);">OA</div>
                <div>
                  <div style="font-size:15px;font-weight:800;">DayPulse</div>
                  <div style="font-size:9px;color:#0CA678;font-weight:700;">@osman · ● PC Cloud</div>
                </div>
              </div>
              <span class="chip" style="background:#eef2ff;color:#3B5BDB;padding:5px 8px;">⚙</span>
            </div>
            <!-- Internal 3-Tab Switcher -->
            <div style="background:#e2e8f0;border-radius:12px;padding:3px;display:grid;grid-template-columns:1fr 1fr 1fr;gap:3px;position:relative;">
              <span class="pin" style="top:-8px;right:-4px;">2</span>
              <div style="background:#fff;border-radius:9px;padding:5px;text-align:center;font-size:10px;font-weight:800;color:#3B5BDB;box-shadow:0 1px 2px rgba(0,0,0,0.06);">Chats <span style="background:#3B5BDB;color:#fff;border-radius:99px;padding:0 4px;font-size:8.5px;">2</span></div>
              <div style="padding:5px;text-align:center;font-size:10px;font-weight:600;color:#475569;">Groups</div>
              <div style="padding:5px;text-align:center;font-size:10px;font-weight:600;color:#475569;">Discover <span style="display:inline-block;width:6px;height:6px;border-radius:99px;background:#0CA678;"></span></div>
            </div>
            <!-- Clean Direct Chat Contact Tiles with Live Foreground Tile Popup -->
            <div class="card" style="padding:8px 10px;position:relative;border:1.5px solid #3B5BDB;background:#f5f7ff;">
              <span class="pin" style="top:-6px;right:8px;">3</span>
              <div class="between">
                <div class="row" style="gap:8px;">
                  <div class="avatar" style="background:linear-gradient(135deg,#F59F00,#E64980);">MP</div>
                  <div>
                    <div class="row" style="gap:4px;"><strong style="font-size:11.5px;">Maya Patel</strong><span style="font-size:9px;color:#0CA678;">🔒</span></div>
                    <div style="font-size:9.5px;color:#0CA678;">@maya · Online (PC Cloud)</div>
                  </div>
                </div>
                <div class="row" style="gap:4px;">
                  <span class="chip" style="background:#3B5BDB;color:#fff;font-size:8px;padding:1px 5px;">NEW</span>
                  <span class="chip" style="background:#3B5BDB;color:#fff;">2</span>
                  <span style="color:#64748b;font-size:12px;">⋮</span>
                </div>
              </div>
              <div style="margin-top:6px;background:rgba(59,91,219,0.10);border:1px solid rgba(59,91,219,0.32);border-radius:8px;padding:4px 7px;display:flex;align-items:center;gap:6px;font-size:9px;color:#0f172a;font-weight:600;">
                <span style="width:6px;height:6px;border-radius:99px;background:#3B5BDB;flex-shrink:0;"></span>
                <span>💬 Text: Sent the itinerary PDF!</span>
              </div>
            </div>
            <div class="card" style="padding:8px 10px;">
              <div class="between">
                <div class="row" style="gap:8px;">
                  <div class="avatar" style="background:linear-gradient(135deg,#3B5BDB,#1098AD);">SR</div>
                  <div>
                    <div class="row" style="gap:4px;"><strong style="font-size:11.5px;">Sam Rivera</strong><span style="font-size:9px;color:#0CA678;">🔒</span></div>
                    <div style="font-size:9.5px;color:#0CA678;">@sam · Online (Wi-Fi)</div>
                  </div>
                </div>
                <span style="color:#64748b;font-size:12px;">⋮</span>
              </div>
            </div>
            <div class="card" style="padding:8px 10px;">
              <div class="between">
                <div class="row" style="gap:8px;">
                  <div class="avatar" style="background:linear-gradient(135deg,#0CA678,#3B5BDB);">AL</div>
                  <div>
                    <div class="row" style="gap:4px;"><strong style="font-size:11.5px;">Alex Lee</strong><span style="font-size:9px;color:#0CA678;">🔒</span></div>
                    <div style="font-size:9.5px;color:#64748b;">@alex · Offline</div>
                  </div>
                </div>
                <span style="color:#64748b;font-size:12px;">⋮</span>
              </div>
            </div>
          </div>
          ${navBar(0, '2')}
        </div>
      </div>

      <!-- Phone 2: Discover Internal Tab -->
      <div class="phone">
        <div class="screen">
          <div class="status-bar"><span>2:16</span><span>5G  88%</span></div>
          <div class="app-body">
            <div class="between">
              <div class="row" style="gap:8px;">
                <div class="avatar" style="width:32px;height:32px;background:linear-gradient(135deg,#3B5BDB,#7950F2);">OA</div>
                <div>
                  <div style="font-size:15px;font-weight:800;">DayPulse</div>
                  <div style="font-size:9px;color:#0CA678;font-weight:700;">@osman · ● PC Cloud</div>
                </div>
              </div>
              <span class="chip" style="background:#eef2ff;color:#3B5BDB;padding:5px 8px;">⚙</span>
            </div>
            <div style="background:#e2e8f0;border-radius:12px;padding:3px;display:grid;grid-template-columns:1fr 1fr 1fr;gap:3px;">
              <div style="padding:5px;text-align:center;font-size:10px;font-weight:600;color:#475569;">Chats</div>
              <div style="padding:5px;text-align:center;font-size:10px;font-weight:600;color:#475569;">Groups</div>
              <div style="background:#fff;border-radius:9px;padding:5px;text-align:center;font-size:10px;font-weight:800;color:#3B5BDB;box-shadow:0 1px 2px rgba(0,0,0,0.06);">Discover</div>
            </div>
            <!-- 3 Discovery Action Buttons -->
            <div style="display:grid;grid-template-columns:1fr 1fr 0.9fr;gap:5px;position:relative;">
              <span class="pin" style="top:-8px;right:-4px;">4</span>
              <div class="btn" style="background:#eef2ff;color:#3B5BDB;padding:6px 4px;font-size:9.5px;text-align:center;">📡 Scan</div>
              <div class="btn" style="background:#fff;border:1px solid #cbd5e1;color:#334155;padding:6px 4px;font-size:9.5px;text-align:center;">🌐 Connect IP</div>
              <div class="btn" style="background:#eef2ff;color:#3B5BDB;padding:6px 4px;font-size:9.5px;text-align:center;">🔍 @Find</div>
            </div>
            <!-- Reachability Status Card -->
            <div class="card" style="padding:8px 10px;">
              <div class="between">
                <div>
                  <div style="font-size:10.5px;font-weight:800;">Nearby Discovery</div>
                  <div style="font-size:8.5px;color:#64748b;">Code DP-4821 · Osman</div>
                </div>
                <span class="chip" style="background:#dcfce7;color:#166534;">ON</span>
              </div>
              <div class="row" style="gap:4px;margin-top:6px;flex-wrap:wrap;">
                <span class="chip" style="background:#dbeafe;color:#1e40af;font-size:8.5px;">Wi-Fi :45123</span>
                <span class="chip" style="background:#f5f3ff;color:#6d28d9;font-size:8.5px;">BT Ready</span>
                <span class="chip" style="background:#dcfce7;color:#166534;font-size:8.5px;">Cloud</span>
              </div>
            </div>
            <!-- Nearby DayPulse Users -->
            <div style="font-size:10px;font-weight:800;color:#475569;position:relative;">
              NEARBY DAYPULSE USERS (1)
              <span class="pin" style="top:-4px;right:0;">5</span>
            </div>
            <div class="card" style="padding:8px 10px;">
              <div class="between">
                <div class="row" style="gap:8px;">
                  <div class="avatar" style="background:linear-gradient(135deg,#0CA678,#1098AD);">JR</div>
                  <div>
                    <strong style="font-size:11px;">Jordan Reyes</strong>
                    <div style="font-size:9px;color:#0CA678;">@jordan · Wi-Fi / BT</div>
                  </div>
                </div>
                <span class="chip" style="background:#3B5BDB;color:#fff;padding:4px 8px;">+ Connect</span>
              </div>
            </div>
          </div>
          ${navBar(0, '2')}
        </div>
      </div>

      <div class="callouts">
        <div class="callout"><div class="num">1</div><div><h4>Chat Landing Page & Compact Profile Header</h4><p><strong>Chat</strong> is now Tab 1 (far left) and the default landing screen when opening DayPulse. Tap your profile avatar to update your photo, tap the status line to jump to <strong>Discover</strong>, or tap <strong>⚙</strong> for Chat Settings.</p></div></div>
        <div class="callout"><div class="num teal">2</div><div><h4>3 Clean Internal Tabs: Chats | Groups | Discover</h4><p>Switch cleanly between <strong>Chats</strong> (1-on-1 conversations), <strong>Groups</strong> (E2EE group chats &amp; + New Group button for 2+ friends), and <strong>Discover</strong> (connection tools &amp; nearby peers) with live unread &amp; request badges.</p></div></div>
        <div class="callout"><div class="num violet">3</div><div><h4>Live Chat Tile Popups &amp; Auto-Clear Tray</h4><p>Contact tiles stay clean — and when new messages arrive while DayPulse is open in the foreground, a live <strong>NEW</strong> badge &amp; preview popup appears right on the chat tile instead of cluttering Android's notification tray. System tray alerts also auto-dismiss the moment you open the app or view the chat.</p></div></div>
        <div class="callout"><div class="num amber">4</div><div><h4>Dedicated Discover Controls (Scan, Connect IP, @Find)</h4><p>All peer-discovery buttons — <strong>Scan</strong> (Wi-Fi &amp; Bluetooth), <strong>Connect IP</strong> (manual LAN), and <strong>@Find</strong> (PC Cloud remote directory) — are organized cleanly inside the <strong>Discover</strong> tab.</p></div></div>
        <div class="callout"><div class="num rose">5</div><div><h4>Nearby DayPulse Users & Requests</h4><p>Nearby Wi-Fi/Bluetooth DayPulse devices, incoming friend requests, and pending outgoing requests stay neatly separated in <strong>Discover</strong> without cluttering your active chats.</p></div></div>
      </div>
      `
    )
  },

  // 7. 1-on-1 Chat Thread, Unified Attachments & Voice Notes
  {
    file: '07_chat_thread_and_media.png',
    html: wrapHtml(
      '1-on-1 E2EE Chat Thread, Unified Attachments & Voice Notes',
      'Custom wallpapers, unified "+" attachment menu, built-in photo/video viewer, press-and-hold voice notes, and VIP instant reminders',
      'RICH MESSAGING',
      `
      <div class="phone" style="width:340px;">
        <div class="screen">
          <div class="status-bar"><span>3:04</span><span>5G  85%</span></div>
          <!-- Chat Top Bar -->
          <div style="background:#fff;padding:8px 10px;border-bottom:1px solid #e2e8f0;display:flex;justify-content:space-between;align-items:center;position:relative;">
            <span class="pin" style="top:2px;right:2px;">1</span>
            <div class="row" style="gap:7px;">
              <span style="font-weight:800;">←</span>
              <div>
                <div style="font-size:11.5px;font-weight:800;">Maya Patel</div>
                <div style="font-size:8.5px;color:#0CA678;">🔒 Online · PC Cloud</div>
              </div>
            </div>
            <div class="row" style="gap:7px;font-size:13px;color:#3B5BDB;">
              <span>📹</span><span style="color:#0CA678;">📞</span><span>🔔</span><span style="color:#F59F00;">★</span><span style="color:#475569;">⋮</span>
            </div>
          </div>
          <!-- Wallpapered Messages -->
          <div class="app-body" style="background:linear-gradient(155deg,#e0e7ff 0%,#fce7f3 50%,#ccfbf1 100%);gap:7px;">
            <!-- VIP Auto-added reminder -->
            <div style="align-self:flex-start;max-width:86%;background:rgba(255,255,255,0.95);padding:8px 10px;border-radius:12px;border-left:4px solid #F59F00;box-shadow:0 2px 8px rgba(0,0,0,0.08);position:relative;">
              <span class="pin" style="top:-7px;right:-7px;">2</span>
              <div style="font-size:9px;font-weight:800;color:#b45309;">↙ RECEIVED REMINDER · ★ VIP AUTO-ADDED</div>
              <div style="font-size:11.5px;font-weight:700;margin-top:2px;">Dentist Checkup Tomorrow</div>
              <div style="font-size:9.5px;color:#475569;">Fri Dec 11 · 10:30 AM · 🔔 2 reminders</div>
            </div>
            <!-- Image attachment with built-in viewer -->
            <div style="align-self:flex-end;width:72%;background:#3B5BDB;color:#fff;padding:5px;border-radius:14px;position:relative;">
              <span class="pin" style="top:-7px;left:-7px;">3</span>
              <div style="font-size:8.5px;font-weight:800;opacity:0.92;padding:1px 4px 3px;">↗ Sent Photo</div>
              <div style="height:68px;border-radius:10px;background:linear-gradient(135deg,#0ea5e9,#6366f1,#ec4899);display:flex;align-items:center;justify-content:center;font-size:11px;font-weight:700;">🖼 Photo / HD Video Preview (Tap to Zoom)</div>
              <div class="between" style="padding:3px 4px 1px;font-size:8.5px;opacity:0.9;"><span>IMG_4029.jpg · 1.2 MB</span><span>🔒 ✓✓</span></div>
            </div>
            <!-- Voice note bubble -->
            <div style="align-self:flex-start;width:78%;background:rgba(255,255,255,0.96);padding:8px 10px;border-radius:14px;box-shadow:0 2px 6px rgba(0,0,0,0.08);position:relative;">
              <span class="pin" style="top:-7px;right:-7px;">4</span>
              <div style="font-size:8.5px;font-weight:800;color:#0CA678;margin-bottom:3px;">↙ Received Voice Note</div>
              <div class="row" style="gap:8px;">
                <div style="width:26px;height:26px;border-radius:99px;background:#3B5BDB;color:#fff;display:flex;align-items:center;justify-content:center;font-size:11px;">▶</div>
                <div style="flex:1;">
                  <div style="display:flex;align-items:flex-end;gap:2px;height:18px;">
                    ${[6,12,16,9,14,18,10,15,8,13,17,11,7,14,10,6].map(h=>`<span style="width:3px;height:${h}px;background:#3B5BDB;border-radius:2px;"></span>`).join('')}
                  </div>
                  <div class="between" style="font-size:8.5px;color:#64748b;margin-top:2px;"><span>Voice Note</span><span>0:14</span></div>
                </div>
              </div>
            </div>

            <!-- Unified Attachment Sheet Preview -->
            <div class="card" style="padding:7px 9px;background:rgba(255,255,255,0.97);margin-top:auto;position:relative;">
              <span class="pin" style="top:-8px;right:8px;">5</span>
              <div style="font-size:9px;font-weight:800;color:#475569;margin-bottom:5px;">ATTACHMENTS MENU (TAP +)</div>
              <div style="display:grid;grid-template-columns:repeat(5,1fr);gap:4px;text-align:center;font-size:8.5px;font-weight:700;color:#334155;">
                <div><div style="background:#dbeafe;border-radius:8px;padding:5px;font-size:12px;">🖼</div>Photo/Vid</div>
                <div><div style="background:#fef3c7;border-radius:8px;padding:5px;font-size:12px;">📄</div>File/PDF</div>
                <div><div style="background:#dcfce7;border-radius:8px;padding:5px;font-size:12px;">☑</div>Task</div>
                <div><div style="background:#f5f3ff;border-radius:8px;padding:5px;font-size:12px;">📝</div>Note</div>
                <div><div style="background:#fee2e2;border-radius:8px;padding:5px;font-size:12px;">🔔</div>Remind</div>
              </div>
            </div>

            <!-- Composer with + Attachments, 😊 Stickers, & Native Keyboard GIF Support -->
            <div style="background:#fff;border-radius:999px;padding:6px 10px;display:flex;align-items:center;justify-content:space-between;border:1px solid #cbd5e1;gap:6px;">
              <span style="width:22px;height:22px;border-radius:99px;background:#3B5BDB;color:#fff;display:flex;align-items:center;justify-content:center;font-size:14px;font-weight:800;">+</span>
              <span style="width:22px;height:22px;border-radius:99px;background:#eef2ff;display:flex;align-items:center;justify-content:center;font-size:12px;">😊</span>
              <span style="font-size:10px;color:#94a3b8;flex:1;">Message, GIF, or sticker...</span>
              <span style="font-size:12px;background:#eef2ff;padding:3px 7px;border-radius:99px;">🎤 Hold</span>
            </div>
          </div>
        </div>
      </div>

      <div class="callouts">
        <div class="callout"><div class="num">1</div><div><h4>In-Chat Header: Calls, Reminder Bell, VIP Star &amp; Menu (⋮)</h4><p>Launch <strong>Video</strong> or <strong>Voice</strong> calls, tap the <strong>🔔 Reminder Bell</strong> to schedule a friend reminder, or tap the <strong>★ VIP Star</strong> to manage VIP Partner auto-sync right inside the thread. The <strong>⋮</strong> menu holds <strong>Encryption &amp; Safety Code</strong>, <strong>VIP Chat Wallpaper</strong>, and <strong>Clear Chat</strong>.</p></div></div>
        <div class="callout"><div class="num amber">2</div><div><h4>VIP Auto-Add Tasks & Reminders</h4><p>Regular friends get an <em>Accept to Calendar</em> button on shared tasks/reminders. Mutual <strong>VIP Friends</strong> bypass acceptance so shared reminders schedule automatically!</p></div></div>
        <div class="callout"><div class="num teal">3</div><div><h4>Animated GIFs, Stickers &amp; Rich Media</h4><p>Native keyboard <strong>GIFs &amp; Stickers</strong> (Gboard, Samsung Keyboard, SwiftKey) plus pasted Tenor/Giphy links and the built-in <strong>😊 24-Sticker Tray</strong> play animated inline on both Android &amp; Web App with clear <strong>↗ Sent / ↙ Received</strong> tags.</p></div></div>
        <div class="callout"><div class="num violet">4</div><div><h4>Press-and-Hold Voice Notes</h4><p>Hold the <strong>🎤</strong> button to record AAC voice messages (slide left to cancel), release to send encrypted, and play inline with progress scrubbing.</p></div></div>
        <div class="callout"><div class="num rose">5</div><div><h4>Simplified "+" Menu, Copy/Paste, Forward &amp; 5-Min Edit</h4><p>One clean <strong>+</strong> button opens all attachment types. Tap or long-press any text message (1-on-1 or Group) to <strong>Copy</strong> to clipboard, <strong>Forward</strong> to one or more contacts/groups, or <strong>Edit</strong> your own messages within 5 minutes.</p></div></div>
      </div>
      `
    )
  },

  // 8. Voice Calling, Video Calling & Live Screen Sharing
  {
    file: '08_voice_video_screenshare.png',
    html: wrapHtml(
      'Voice Calling, Video Calling & Live Screen Sharing',
      '3-tier E2EE calling across Direct Wi-Fi LAN, 4G/5G Personal Cloud Relay, and automatic Bluetooth fallback',
      'REAL-TIME CALLING',
      `
      <!-- Phone 1: Bluetooth / Wi-Fi Voice Call -->
      <div class="phone">
        <div class="screen dark">
          <div class="status-bar"><span>4:12</span><span>5G · 82%</span></div>
          <div class="app-body" style="align-items:center;justify-content:space-between;padding:22px 16px;background:radial-gradient(circle at top,#1e3a8a,#0b1120 70%);position:relative;">
            <span class="pin" style="top:12px;right:12px;">1</span>
            <div style="text-align:center;">
              <span class="chip" style="background:#064e3b;color:#34d399;padding:4px 10px;">☁ PC Cloud Audio · E2EE</span>
              <div style="font-size:18px;font-weight:800;margin-top:14px;">Sam Rivera</div>
              <div style="font-size:12px;color:#38D9A9;font-weight:700;margin-top:3px;">04:28 · Connected</div>
            </div>
            <div style="width:94px;height:94px;border-radius:999px;background:linear-gradient(135deg,#3B5BDB,#7950F2);display:flex;align-items:center;justify-content:center;font-size:32px;font-weight:800;box-shadow:0 0 0 14px rgba(121,80,242,0.18), 0 0 0 28px rgba(59,91,219,0.09);">SR</div>
            <div style="width:100%;">
              <div style="font-size:9.5px;color:#94a3b8;text-align:center;margin-bottom:12px;">Routes Wi-Fi LAN → 4G/5G PC Cloud → Bluetooth automatically</div>
              <div class="row" style="justify-content:space-around;">
                <div style="width:42px;height:42px;border-radius:99px;background:#1e293b;display:flex;align-items:center;justify-content:center;font-size:16px;">🎙</div>
                <div style="width:42px;height:42px;border-radius:99px;background:#3B5BDB;display:flex;align-items:center;justify-content:center;font-size:16px;">🔊</div>
                <div style="width:46px;height:46px;border-radius:99px;background:#E03131;display:flex;align-items:center;justify-content:center;font-size:18px;">📵</div>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- Phone 2: Live Screen Sharing -->
      <div class="phone">
        <div class="screen dark">
          <div class="status-bar"><span>4:18</span><span>Wi-Fi · 81%</span></div>
          <div class="app-body" style="padding:0;background:#020617;position:relative;">
            <!-- Top Safe Bar -->
            <div style="height:44px;padding:0 12px;display:flex;align-items:center;justify-content:space-between;background:rgba(15,23,42,0.92);border-bottom:1px solid #1e293b;position:relative;">
              <span class="pin" style="top:12px;right:88px;">2</span>
              <div>
                <div style="font-size:11px;font-weight:800;">Maya's Screen</div>
                <div style="font-size:8.5px;color:#38D9A9;">🔒 H.264 Low-Latency · 2.2× Zoom</div>
              </div>
              <span class="chip" style="background:#1e293b;color:#38bdf8;">⛶ Full</span>
            </div>
            <!-- Shared Screen Viewport (Non-overlapping!) -->
            <div style="flex:1;margin:8px;border-radius:14px;background:#f8fafc;color:#0f172a;padding:10px;position:relative;overflow:hidden;border:1.5px solid #334155;">
              <span class="pin" style="top:6px;right:6px;">3</span>
              <div style="font-size:11px;font-weight:800;color:#3B5BDB;margin-bottom:6px;">Shared Screen Feed (Zoomable 1×–4×)</div>
              <div style="background:#eef2ff;border-radius:8px;padding:7px;font-size:9.5px;margin-bottom:6px;"><strong>Trip Budget Spreadsheet</strong><br/>Flights: \$420 · Cabin: \$310 · Gear: \$95</div>
              <div style="background:#ecfdf5;border-radius:8px;padding:7px;font-size:9.5px;">Pinch to zoom up to 4×, pan smoothly, double-tap to toggle 2.2×, or single-tap for distraction-free fullscreen.</div>
              <!-- PiP Self View -->
              <div style="position:absolute;right:8px;bottom:8px;width:62px;height:86px;border-radius:10px;background:linear-gradient(135deg,#334155,#1e293b);border:2px solid #38bdf8;color:#fff;display:flex;flex-direction:column;align-items:center;justify-content:center;font-size:9px;font-weight:700;">
                <span class="pin" style="top:-8px;right:-8px;">4</span>
                <span>You</span>
                <span style="font-size:8px;color:#94a3b8;">PiP</span>
              </div>
            </div>
            <!-- Bottom Safe Control Dock -->
            <div style="height:66px;background:rgba(15,23,42,0.95);border-top:1px solid #1e293b;display:flex;align-items:center;justify-content:space-around;padding:0 10px;position:relative;">
              <span class="pin" style="top:-9px;left:14px;">5</span>
              <div style="width:36px;height:36px;border-radius:99px;background:#1e293b;display:flex;align-items:center;justify-content:center;font-size:14px;">🎙</div>
              <div style="width:36px;height:36px;border-radius:99px;background:#1e293b;display:flex;align-items:center;justify-content:center;font-size:14px;">📹</div>
              <div style="width:36px;height:36px;border-radius:99px;background:#0CA678;display:flex;align-items:center;justify-content:center;font-size:14px;">🖥</div>
              <div style="width:36px;height:36px;border-radius:99px;background:#1e293b;display:flex;align-items:center;justify-content:center;font-size:14px;">🔄</div>
              <div style="width:40px;height:40px;border-radius:99px;background:#E03131;display:flex;align-items:center;justify-content:center;font-size:16px;">📵</div>
            </div>
          </div>
        </div>
      </div>

      <div class="callouts">
        <div class="callout"><div class="num violet">1</div><div><h4>3-Tier Auto-Routing (Wi-Fi → 4G/5G Cloud → BT)</h4><p>Uses direct Wi-Fi LAN when on the same network, switches seamlessly to your <strong>PC Personal Cloud WebSocket Relay</strong> over 4G/5G (even with Wi-Fi &amp; BT off), and falls back to unpaired <strong>BLE L2CAP / RFCOMM</strong> when offline.</p></div></div>
        <div class="callout"><div class="num teal">2</div><div><h4>Hardware H.264 Low-Latency Pipeline</h4><p>Zero-copy <code>MediaProjection</code> → hardware H.264 encoder (960px @ 24 fps) with Android low-latency decoding and GOP-safe congestion control for crisp, lag-free sharing.</p></div></div>
        <div class="callout"><div class="num">3</div><div><h4>Pinch-to-Zoom (1×–4×) & Fullscreen</h4><p>Inspect small text easily: pinch to zoom 1×–4×, drag to pan, double-tap for instant 1× ↔ 2.2× zoom, or single-tap to hide bars in immersive fullscreen.</p></div></div>
        <div class="callout"><div class="num amber">4</div><div><h4>Non-Overlapping Layout & PiP View</h4><p>Dedicated top and bottom margins keep the shared screen 100% unobstructed by call controls, while a crisp PiP thumbnail keeps your camera visible.</p></div></div>
        <div class="callout"><div class="num rose">5</div><div><h4>One-Tap Call &amp; Headset Audio Controls</h4><p>Toggle Mute, Camera, Screen Share, Flip Camera, or Audio Route — automatically routing to connected <strong>Bluetooth / LE Audio / Wired Headphones</strong> (shown as <code>BT Audio</code> / <code>Headset</code>) with 1-tap Speaker switching and hot-plug detection.</p></div></div>
      </div>
      `
    )
  },

  // 9. Chat Settings, Wallpapers, VIP Sync & Cloud Server
  {
    file: '09_chat_settings_cloud.png',
    html: wrapHtml(
      'Chat Settings: Account, Personal Cloud, Wallpapers & VIP Sync',
      'Unified Chat Settings hub consolidating local profile, PC Personal Cloud setup, Light/Dark wallpapers, and mutual VIP sync',
      'CHAT SETTINGS',
      `
      <div class="phone" style="width:340px;">
        <div class="screen">
          <div class="status-bar"><span>5:02</span><span>5G  80%</span></div>
          <div class="app-body" style="gap:7px;">
            <div style="font-size:14px;font-weight:800;">← Chat Settings</div>
            <!-- Local Account -->
            <div class="card" style="padding:8px 10px;position:relative;">
              <span class="pin" style="top:-6px;right:8px;">1</span>
              <div class="between">
                <div class="row" style="gap:8px;">
                  <div class="avatar">AC</div>
                  <div>
                    <div style="font-size:11.5px;font-weight:800;">Alex Chen <span style="font-weight:600;color:#64748b;">@alex</span></div>
                    <div style="font-size:9px;color:#3B5BDB;">Code: DP-4821 · Nearby Mesh ON</div>
                  </div>
                </div>
                <span class="btn" style="background:#eef2ff;color:#3B5BDB;padding:3px 7px;">Edit</span>
              </div>
            </div>
            <!-- Personal Cloud Server -->
            <div class="card" style="padding:8px 10px;border:1.5px solid #0CA678;position:relative;">
              <span class="pin" style="top:-6px;right:8px;">2</span>
              <div class="between" style="margin-bottom:5px;">
                <strong style="font-size:11px;color:#065f46;">☁ Personal Cloud Server</strong>
                <span class="chip" style="background:#0CA678;color:#fff;">Connected</span>
              </div>
              <div style="background:#f8fafc;border:1px solid #cbd5e1;border-radius:7px;padding:4px 7px;font-size:9.5px;color:#0f172a;margin-bottom:3px;">Primary: https://your-pc.tailnet.ts.net</div>
              <div style="background:#f8fafc;border:1px dashed #94a3b8;border-radius:7px;padding:3px 7px;font-size:8.5px;color:#475569;margin-bottom:4px;">Backup (AWS / 2nd PC): https://backup.example.com</div>
              <div class="between" style="gap:4px;">
                <div style="background:#f8fafc;border:1px solid #cbd5e1;border-radius:7px;padding:4px 6px;font-size:9px;flex:1;">Passcode: ••••••</div>
                <span class="btn" style="background:#e2e8f0;color:#1e293b;padding:3px 6px;font-size:8.5px;">Test 1/2</span>
                <span class="btn" style="background:#3B5BDB;color:#fff;padding:3px 7px;font-size:8.5px;">Save</span>
              </div>
            </div>
            <!-- Wallpapers -->
            <div class="card" style="padding:8px 10px;position:relative;">
              <span class="pin" style="top:-6px;right:8px;">3</span>
              <div class="between" style="margin-bottom:5px;">
                <strong style="font-size:11px;">Chat Wallpaper (4 Light · 4 Dark)</strong>
                <span style="font-size:9px;color:#3B5BDB;font-weight:700;">+ Photo</span>
              </div>
              <div style="display:grid;grid-template-columns:repeat(4,1fr);gap:5px;">
                <div style="height:30px;border-radius:8px;background:linear-gradient(135deg,#e0e7ff,#fce7f3);border:2px solid #3B5BDB;"></div>
                <div style="height:30px;border-radius:8px;background:linear-gradient(135deg,#dcfce7,#e0f2fe);"></div>
                <div style="height:30px;border-radius:8px;background:linear-gradient(135deg,#1e1b4b,#0f172a);"></div>
                <div style="height:30px;border-radius:8px;background:linear-gradient(135deg,#064e3b,#0b1120);"></div>
              </div>
            </div>
            <!-- VIP Wallpaper Sync -->
            <div class="card" style="padding:8px 10px;background:#fffbeb;border-color:#fde68a;position:relative;">
              <span class="pin" style="top:-6px;right:8px;">4</span>
              <div class="between">
                <div>
                  <strong style="font-size:11px;color:#92400e;">★ VIP Wallpaper Sync</strong>
                  <div style="font-size:9px;color:#b45309;">Syncs only when BOTH VIPs enable ON</div>
                </div>
                <span class="chip" style="background:#F59F00;color:#fff;">ON</span>
              </div>
              <div class="between" style="margin-top:5px;padding-top:5px;border-top:1px solid #fde68a;font-size:9.5px;">
                <span>Maya Patel (Both ON ✓)</span>
                <span style="color:#3B5BDB;font-weight:700;">Change VIP BG →</span>
              </div>
            </div>
            <!-- Sign out -->
            <div class="btn" style="background:#fee2e2;color:#b91c1c;border:1px solid #fecaca;padding:7px;position:relative;">
              <span class="pin" style="top:-7px;right:8px;">5</span>
              Sign Out of Local Chat Account
            </div>
          </div>
        </div>
      </div>

      <div class="callouts">
        <div class="callout"><div class="num">1</div><div><h4>Local Account & Nearby Mesh Toggle</h4><p>Edit your display name and <code>@handle</code>, view your unique <code>DP-XXXX</code> connect code, and enable/disable local Wi-Fi & Bluetooth mesh discovery.</p></div></div>
        <div class="callout"><div class="num teal">2</div><div><h4>Personal Cloud &amp; Automatic Backup Failover</h4><p>Enter your <strong>Primary URL</strong> (PC Tailscale/LAN) plus an optional <strong>Backup / Failover URL</strong> (AWS Docker or 2nd PC) and passcode. Tap <strong>Test Primary</strong> or <strong>Test Backup</strong>; if Primary goes offline, Android automatically fails over to Backup (<code>Cloud (Backup)</code>) and probes Primary every 60s to fail back seamlessly.</p></div></div>
        <div class="callout"><div class="num violet">3</div><div><h4>Default & Custom Chat Wallpapers</h4><p>Choose from <strong>4 Light</strong> and <strong>4 Dark</strong> built-in vector/gradient wallpapers, or pick any photo from your device gallery (auto-oriented & readability-scrimmed).</p></div></div>
        <div class="callout"><div class="num amber">4</div><div><h4>Mutual-Consent VIP Wallpaper Sync</h4><p>Strict privacy guard: changing a VIP chat's wallpaper syncs E2EE to your VIP partner <strong>only if both users have this toggle ON</strong>, and affects <strong>only that VIP thread</strong> — never other chats.</p></div></div>
        <div class="callout"><div class="num rose">5</div><div><h4>Last Seen, Read Receipts, Chat Lock &amp; Sounds</h4><p>Reciprocal toggles for <strong>Last Seen / Last Active</strong> and <strong>Message Read Receipts</strong> (with colored tick legend: <strong>✓ Sent</strong>, <strong>✓✓ Delivered</strong> amber, <strong>✓✓ Read</strong> cyan), per-contact <strong>Chat Lock</strong> (OFF by default), Chat/Call sounds, and Sign Out.</p></div></div>
      </div>
      `
    )
  },

  // 10. App Settings, Display Photo, Daily Summary & Custom Themes
  {
    file: '10_app_settings_themes.png',
    html: wrapHtml(
      'Tab 4: App Settings — Profile, Daily Summary & Custom Theme Builder',
      'Personalized display photo, scheduled morning task summary notification, Day/Night mode, and up to 4 custom 3-color themes',
      'PERSONALIZATION',
      `
      <div class="phone" style="width:340px;">
        <div class="screen">
          <div class="status-bar"><span>6:00</span><span>5G  78%</span></div>
          <div class="app-body" style="gap:7px;">
            <!-- Profile Hero -->
            <div style="background:linear-gradient(135deg,#3B5BDB,#7950F2);color:#fff;border-radius:16px;padding:11px 12px;display:flex;align-items:center;gap:11px;position:relative;">
              <span class="pin" style="top:-6px;right:8px;">1</span>
              <div class="avatar" style="width:46px;height:46px;font-size:16px;border:2px solid #fff;">AC</div>
              <div>
                <div style="font-size:14px;font-weight:800;">Alex Chen</div>
                <div style="font-size:9.5px;opacity:0.9;">Age 29 · Born May 14 · Goal: 4h Focus</div>
                <div style="font-size:9px;margin-top:3px;background:rgba(255,255,255,0.2);display:inline-block;padding:2px 8px;border-radius:99px;">📷 Upload or Take Photo</div>
              </div>
            </div>
            <!-- Daily Summary Notification -->
            <div class="card" style="padding:8px 10px;position:relative;">
              <span class="pin" style="top:-6px;right:8px;">2</span>
              <div class="between">
                <div>
                  <strong style="font-size:11px;">🔊 Sounds &amp; Daily Summary</strong>
                  <div style="font-size:9px;color:#64748b;">Separate Chat / Call / Activity tones · 07:30 AM digest</div>
                </div>
                <span class="chip" style="background:#0CA678;color:#fff;">Android ♪</span>
              </div>
            </div>
            <!-- Day / Night Mode -->
            <div class="card" style="padding:8px 10px;position:relative;">
              <span class="pin" style="top:-6px;right:8px;">3</span>
              <div style="font-size:10.5px;font-weight:700;margin-bottom:5px;">Appearance Mode (Syncs App + Widgets)</div>
              <div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:4px;background:#f1f5f9;padding:3px;border-radius:10px;">
                <div class="btn" style="color:#475569;">System</div>
                <div class="btn" style="background:#3B5BDB;color:#fff;">☀ Day</div>
                <div class="btn" style="color:#475569;">🌙 Night</div>
              </div>
            </div>
            <!-- Custom Themes -->
            <div class="card" style="padding:8px 10px;position:relative;">
              <span class="pin" style="top:-6px;right:8px;">4</span>
              <div class="between" style="margin-bottom:6px;">
                <strong style="font-size:11px;">App Color Themes (2 / 4 User Created)</strong>
                <span class="chip" style="background:#3B5BDB;color:#fff;">+ Create</span>
              </div>
              <div style="display:flex;flex-direction:column;gap:5px;">
                <div class="between" style="background:#eef2ff;padding:6px 8px;border-radius:9px;border:1.5px solid #3B5BDB;">
                  <div class="row" style="gap:5px;">
                    <span style="width:12px;height:12px;border-radius:99px;background:#3B5BDB;"></span>
                    <span style="width:12px;height:12px;border-radius:99px;background:#0CA678;"></span>
                    <span style="width:12px;height:12px;border-radius:99px;background:#7950F2;"></span>
                    <strong style="font-size:10.5px;">Ocean Pulse</strong>
                    <span class="chip" style="background:#dbeafe;color:#1e40af;font-size:8px;">User Created · Default</span>
                  </div>
                  <span style="font-size:9.5px;font-weight:800;color:#3B5BDB;">Active</span>
                </div>
                <div class="between" style="background:#f8fafc;padding:6px 8px;border-radius:9px;border:1px solid #e2e8f0;">
                  <div class="row" style="gap:5px;">
                    <span style="width:12px;height:12px;border-radius:99px;background:#E64980;"></span>
                    <span style="width:12px;height:12px;border-radius:99px;background:#F76707;"></span>
                    <span style="width:12px;height:12px;border-radius:99px;background:#7950F2;"></span>
                    <strong style="font-size:10.5px;">Sunset Coral</strong>
                    <span class="chip" style="background:#f1f5f9;color:#475569;font-size:8px;">User Created</span>
                  </div>
                  <span style="font-size:9.5px;color:#3B5BDB;font-weight:700;">Apply</span>
                </div>
              </div>
            </div>
            <!-- Profile Details -->
            <div class="card" style="padding:7px 10px;font-size:9.5px;color:#475569;position:relative;">
              <span class="pin" style="top:-6px;right:8px;">5</span>
              <strong>Profile Details:</strong> Name · Birthday (auto-calculates age) · Daily Focus Goal · Save Profile
            </div>
          </div>
          ${navBar(3)}
        </div>
      </div>

      <div class="callouts">
        <div class="callout"><div class="num">1</div><div><h4>Personalized Display Photo</h4><p>Upload from Android Photo Picker or snap a fresh picture via Camera (with EXIF auto-rotation & square crop). Mirrors live on the Calendar landing header and Chat Settings.</p></div></div>
        <div class="callout"><div class="num teal">2</div><div><h4>Separate Notification Sounds &amp; Daily Summary</h4><p>Distinct built-in chimes for <strong>Chats</strong> (crisp pop) vs. <strong>Reminders/Tasks/Notes</strong> (calm bell), plus toggles &amp; native Android sound/ringtone pickers for Chats, Calls, and Activities — alongside your scheduled morning summary.</p></div></div>
        <div class="callout"><div class="num amber">3</div><div><h4>System / Day / Night Mode Sync</h4><p>Switch seamlessly between System, Day, and Night mode. Immediately updates the entire app, system status bar contrast, and all 3 Home Screen Widgets.</p></div></div>
        <div class="callout"><div class="num violet">4</div><div><h4>3-Color Custom Theme Builder (Up to 4)</h4><p>Pick <strong>Primary</strong>, <strong>Secondary</strong>, and <strong>Tertiary</strong> colors using an interactive HSV + swatch picker. Themes are tagged <em>User Created</em>, saved across restarts, and can be set as your permanent Default.</p></div></div>
        <div class="callout"><div class="num rose">5</div><div><h4>Local Profile &amp; Optional App Lock (Biometrics + PIN)</h4><p>Store your name, birthday (auto-age), and focus goal on-device, plus enable optional <strong>App Lock</strong> (OFF by default) using Android Fingerprint/Face + PBKDF2-SHA256 backup PIN (or PIN-only on Web App) with configurable auto-lock timer.</p></div></div>
      </div>
      `
    )
  },

  // 11. PC Personal Cloud Server & Tailscale / Cloudflare
  {
    file: '11_personal_cloud_tailscale.png',
    html: wrapHtml(
      'PC Personal Cloud Server, Tailscale Remote Access & Silent Auto-Start',
      'Self-hosted zero-dependency Node.js server running silently on your Windows PC for 4G/5G anywhere messaging',
      'PERSONAL CLOUD',
      `
      <div style="flex:1;display:flex;flex-direction:column;gap:14px;">
        <!-- Top: PC Dashboard Browser Mockup -->
        <div style="background:#0b1120;border-radius:18px;padding:16px 20px;color:#e2e8f0;box-shadow:0 16px 36px rgba(15,23,42,0.22);border:1px solid #1e293b;position:relative;">
          <span class="pin" style="top:-8px;right:-6px;">1</span>
          <div class="between" style="margin-bottom:12px;padding-bottom:8px;border-bottom:1px solid #1e293b;">
            <div class="row" style="gap:8px;">
              <span style="width:10px;height:10px;border-radius:99px;background:#ef4444;"></span>
              <span style="width:10px;height:10px;border-radius:99px;background:#f59e0b;"></span>
              <span style="width:10px;height:10px;border-radius:99px;background:#22c55e;"></span>
              <span style="background:#1e293b;padding:3px 12px;border-radius:6px;font-size:11px;color:#93c5fd;margin-left:8px;">http://localhost:8787/</span>
            </div>
            <span class="chip" style="background:#064e3b;color:#34d399;">Zero-Knowledge Node.js Relay · Docker/AWS Ready · Silent Auto-Start</span>
          </div>
          <div style="display:grid;grid-template-columns:1.3fr 1fr;gap:16px;">
            <div>
              <div style="font-size:16px;font-weight:800;color:#fff;margin-bottom:8px;">DayPulse Personal Cloud Server</div>
              <div style="display:grid;grid-template-columns:repeat(4,1fr);gap:8px;margin-bottom:10px;">
                <div style="background:#1e293b;border-radius:10px;padding:8px;"><div style="font-size:18px;font-weight:800;color:#34d399;">2</div><div style="font-size:9.5px;color:#94a3b8;">Online Phones</div></div>
                <div style="background:#1e293b;border-radius:10px;padding:8px;"><div style="font-size:18px;font-weight:800;color:#fff;">3</div><div style="font-size:9.5px;color:#94a3b8;">Registered</div></div>
                <div style="background:#1e293b;border-radius:10px;padding:8px;"><div style="font-size:18px;font-weight:800;color:#38bdf8;">1</div><div style="font-size:9.5px;color:#94a3b8;">Live E2EE Calls</div></div>
                <div style="background:#1e293b;border-radius:10px;padding:8px;"><div style="font-size:18px;font-weight:800;color:#fbbf24;">0</div><div style="font-size:9.5px;color:#94a3b8;">Queued Offline</div></div>
              </div>
              <div style="background:#111827;border:1px solid #1f2937;border-radius:10px;padding:9px 12px;font-size:11px;line-height:1.7;">
                <div><strong style="color:#34d399;">Tailscale Funnel HTTPS (Primary PC):</strong> <code style="color:#38bdf8;">https://your-pc.tailnet.ts.net</code></div>
                <div><strong style="color:#a78bfa;">Docker / AWS / 2nd PC Failover:</strong> <code style="color:#c4b5fd;">docker compose --profile https up -d</code> · <code style="color:#34d399;">/api/ping</code></div>
                <div><strong style="color:#cbd5e1;">Passcode (Localhost Admin / Env):</strong> <code style="color:#fbbf24;">DAYPULSE_PASSCODE</code></div>
              </div>
            </div>
            <div style="background:#111827;border:1px solid #1f2937;border-radius:12px;padding:10px 12px;">
              <div style="font-size:11px;font-weight:700;color:#93c5fd;margin-bottom:8px;">Registered Accounts</div>
              <div style="display:flex;flex-direction:column;gap:6px;font-size:11px;">
                <div class="between" style="padding-bottom:5px;border-bottom:1px solid #1f2937;"><span><strong>Alex Chen</strong> <span style="color:#94a3b8;">@alex</span></span><span class="row" style="gap:4px;"><span class="chip" style="background:#064e3b;color:#34d399;">Online</span><span class="chip" style="background:#451a03;color:#fbbf24;">Kick</span><span class="chip" style="background:#450a0a;color:#f87171;">Ban</span></span></div>
                <div class="between" style="padding-bottom:5px;border-bottom:1px solid #1f2937;"><span><strong>Maya Patel</strong> <span style="color:#94a3b8;">@maya</span></span><span class="row" style="gap:4px;"><span class="chip" style="background:#064e3b;color:#34d399;">Online</span><span class="chip" style="background:#451a03;color:#fbbf24;">Kick</span><span class="chip" style="background:#450a0a;color:#f87171;">Ban</span></span></div>
                <div class="between"><span><strong>Metrics:</strong> <span style="color:#38bdf8;">54 MB RAM · 6 ms lag · p95 12 ms</span></span><span class="chip" style="background:#1e3a8a;color:#93c5fd;">Rotate Key</span></div>
              </div>
            </div>
          </div>
        </div>

        <!-- Bottom: 3 Feature Cards -->
        <div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:14px;flex:1;">
          <div class="callout" style="height:100%;"><div class="num teal">2</div><div><h4>Tailscale Funnel HTTPS (No VPN Needed)</h4><p>Free Let's Encrypt HTTPS (<code>https://your-pc.tailnet.ts.net</code>) serves the full <strong>DayPulse Mobile Web App (PWA)</strong> directly to iPhone/Safari &amp; desktop browsers with zero VPN app required.</p></div></div>
          <div class="callout" style="height:100%;"><div class="num">3</div><div><h4>Admin Kick/Ban, Passcode &amp; Telemetry</h4><p>Localhost-only <code>http://localhost:8787/</code> console lets you <strong>Kick</strong> or <strong>Ban/Unban</strong> users, <strong>Rotate Passcode</strong> in 1 click, and watch live RAM, CPU, Event Loop lag, p95 API latency, 401/403 security blocks &amp; audit logs.</p></div></div>
          <div class="callout" style="height:100%;"><div class="num violet">4</div><div><h4>Docker/AWS Kit &amp; Auto Failover</h4><p>Ship-ready <code>Dockerfile</code>, <code>docker-compose.yml</code>, <code>Caddyfile</code> (auto-HTTPS) &amp; <code>/api/ping</code> run on AWS Lightsail (~\$5/mo) or a 2nd PC. Android fails over to Backup automatically and probes Primary every 60s, while Web ↔ Android E2EE stays 100% compatible.</p></div></div>
        </div>
      </div>
      `
    )
  },

  // 12. Location Markers, Active Live Location & Group Trip Planner Map
  {
    file: '12_location_and_trip_planner.png',
    html: wrapHtml(
      'Location Markers, Active Live Location & Collaborative Group Trip Map',
      'Drop map pins, broadcast live GPS updates (15m / 30m / 1h), and co-plan multi-stop routes in Group Chats with OpenStreetMap',
      'MAPS & TRIP PLANNING',
      `
      <!-- Phone 1: Location Marker & Live Location in Chat -->
      <div class="phone">
        <div class="screen">
          <div class="status-bar"><span>4:12</span><span>5G  84%</span></div>
          <div style="background:#fff;padding:7px 10px;border-bottom:1px solid #e2e8f0;display:flex;justify-content:space-between;align-items:center;">
            <div class="row" style="gap:6px;">
              <span style="font-weight:800;">←</span>
              <div>
                <div style="font-size:12px;font-weight:800;">Maya Patel</div>
                <div style="font-size:9px;color:#0CA678;">● Online via PC Cloud · 🔒 E2EE</div>
              </div>
            </div>
            <span style="font-size:12px;">📹  📞  ⋮</span>
          </div>
          <!-- Live Banner -->
          <div style="background:#fff1f2;border-bottom:1px solid #fecdd3;padding:5px 10px;display:flex;justify-content:space-between;align-items:center;position:relative;">
            <span class="pin" style="top:-6px;left:4px;">2</span>
            <div class="row" style="gap:6px;">
              <span style="width:8px;height:8px;border-radius:99px;background:#E03131;"></span>
              <div>
                <div style="font-size:9.5px;font-weight:800;color:#E03131;">LIVE · Sharing location (26m left)</div>
                <div style="font-size:8px;color:#64748b;">On my way · 37.7810, -122.4110</div>
              </div>
            </div>
            <span style="font-size:9.5px;font-weight:800;color:#E03131;">Stop</span>
          </div>
          <div class="app-body" style="background:linear-gradient(180deg,#eef2ff,#f8fafc);gap:7px;">
            <!-- Location Marker Card -->
            <div style="align-self:flex-start;width:88%;background:#fff;border-radius:14px;padding:8px;border:1px solid #e2e8f0;position:relative;">
              <span class="pin" style="top:-7px;right:-6px;">1</span>
              <div style="font-size:8.5px;font-weight:800;color:#3B5BDB;margin-bottom:4px;">↙ Received Location Marker</div>
              <!-- Mini Map Preview -->
              <div style="height:72px;border-radius:10px;background:linear-gradient(135deg,#dbeafe,#dcfce7);border:1px solid #cbd5e1;position:relative;overflow:hidden;">
                <div style="position:absolute;inset:0;background-image:linear-gradient(to right,rgba(148,163,184,0.22) 1px,transparent 1px),linear-gradient(to bottom,rgba(148,163,184,0.22) 1px,transparent 1px);background-size:18px 18px;"></div>
                <div style="position:absolute;top:24px;left:45%;background:#3B5BDB;color:#fff;width:22px;height:22px;border-radius:99px;display:flex;align-items:center;justify-content:center;font-size:11px;border:2px solid #fff;box-shadow:0 2px 6px rgba(0,0,0,0.25);">📍</div>
              </div>
              <div style="font-size:11px;font-weight:800;margin-top:5px;">Ferry Building Coffee</div>
              <div style="font-size:8.5px;color:#64748b;">37.79550, -122.39370</div>
              <div class="row" style="gap:6px;margin-top:5px;">
                <span class="chip" style="background:#eef2ff;color:#3B5BDB;">🗺 View Map</span>
                <span class="chip" style="background:#dcfce7;color:#166534;">➤ Navigate</span>
              </div>
            </div>
            <!-- Live Location Card -->
            <div style="align-self:flex-end;width:84%;background:#3B5BDB;color:#fff;border-radius:14px;padding:8px;">
              <div style="font-size:8.5px;font-weight:800;opacity:0.95;margin-bottom:4px;">🔴 LIVE · Sharing Location</div>
              <div style="height:56px;border-radius:9px;background:linear-gradient(135deg,#1e3a8a,#0f766e);position:relative;overflow:hidden;">
                <div style="position:absolute;top:16px;left:52%;width:22px;height:22px;border-radius:99px;background:rgba(239,68,68,0.35);display:flex;align-items:center;justify-content:center;">
                  <div style="width:11px;height:11px;border-radius:99px;background:#ef4444;border:2px solid #fff;"></div>
                </div>
              </div>
              <div style="font-size:10.5px;font-weight:800;margin-top:4px;">On my way (30m)</div>
              <div style="font-size:8px;opacity:0.85;">Live GPS updating every 12s · Encrypted ✓✓</div>
            </div>
            <!-- Attachment Tray Preview -->
            <div style="margin-top:auto;background:#fff;border-radius:12px;padding:6px;border:1px solid #e2e8f0;display:grid;grid-template-columns:repeat(3,1fr);gap:4px;text-align:center;font-size:8.5px;font-weight:700;">
              <div style="background:#eff6ff;color:#2563eb;padding:4px;border-radius:8px;">🖼 Photo</div>
              <div style="background:#ecfeff;color:#0891b2;padding:4px;border-radius:8px;">📎 File</div>
              <div style="background:#fff1f2;color:#e11d48;padding:4px;border-radius:8px;">📍 Location</div>
            </div>
          </div>
        </div>
      </div>

      <!-- Phone 2: Collaborative Group Trip Planner Map -->
      <div class="phone">
        <div class="screen">
          <div class="status-bar"><span>4:14</span><span>5G  84%</span></div>
          <div style="background:#fff;padding:7px 10px;border-bottom:1px solid #e2e8f0;display:flex;justify-content:space-between;align-items:center;position:relative;">
            <span class="pin" style="top:2px;right:4px;">3</span>
            <div class="row" style="gap:6px;">
              <span style="font-weight:800;">←</span>
              <div>
                <div style="font-size:11.5px;font-weight:800;">SF Weekend Roadtrip</div>
                <div style="font-size:8.5px;color:#0CA678;">Sat, Dec 12 · 3 stops · 11.4 km</div>
              </div>
            </div>
            <span class="chip" style="background:#0CA678;color:#fff;">Share</span>
          </div>
          <!-- Place / Address Search Bar -->
          <div style="background:#fff;padding:5px 8px;border-bottom:1px solid #e2e8f0;display:flex;gap:5px;align-items:center;">
            <div style="flex:1;background:#f1f5f9;border:1px solid #cbd5e1;border-radius:10px;padding:4px 8px;font-size:9px;color:#334155;display:flex;align-items:center;gap:4px;">
              <span>🔍</span><span style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">Ferry Building, San Francisco...</span>
            </div>
            <span class="chip" style="background:#eef2ff;color:#3B5BDB;padding:4px 6px;">Maps ↗</span>
          </div>
          <!-- Interactive Map Canvas -->
          <div style="height:185px;background:linear-gradient(150deg,#e0f2fe 0%,#dcfce7 55%,#fef9c3 100%);position:relative;border-bottom:1px solid #cbd5e1;overflow:hidden;">
            <span class="pin" style="top:8px;left:8px;">4</span>
            <div style="position:absolute;inset:0;background-image:linear-gradient(to right,rgba(100,116,139,0.18) 1px,transparent 1px),linear-gradient(to bottom,rgba(100,116,139,0.18) 1px,transparent 1px);background-size:26px 26px;"></div>
            <!-- SVG Route Polyline -->
            <svg viewBox="0 0 260 215" style="position:absolute;inset:0;width:100%;height:100%;">
              <polyline points="55,155 130,85 210,118" fill="none" stroke="#3B5BDB" stroke-width="4" stroke-dasharray="7 4" stroke-linecap="round"/>
            </svg>
            <!-- Numbered Stop Pins -->
            <div style="position:absolute;left:42px;top:142px;display:flex;flex-direction:column;align-items:center;">
              <div style="width:24px;height:24px;border-radius:99px;background:#3B5BDB;color:#fff;font-size:11px;font-weight:800;display:flex;align-items:center;justify-content:center;border:2px solid #fff;box-shadow:0 2px 6px rgba(0,0,0,0.25);">1</div>
              <span style="background:#fff;padding:1px 5px;border-radius:5px;font-size:8px;font-weight:700;margin-top:2px;box-shadow:0 1px 3px rgba(0,0,0,0.15);">Ferry Bldg</span>
            </div>
            <div style="position:absolute;left:118px;top:72px;display:flex;flex-direction:column;align-items:center;">
              <div style="width:24px;height:24px;border-radius:99px;background:#F59F00;color:#fff;font-size:11px;font-weight:800;display:flex;align-items:center;justify-content:center;border:2px solid #fff;box-shadow:0 2px 6px rgba(0,0,0,0.25);">2</div>
              <span style="background:#fff;padding:1px 5px;border-radius:5px;font-size:8px;font-weight:700;margin-top:2px;box-shadow:0 1px 3px rgba(0,0,0,0.15);">Lunch Stop</span>
            </div>
            <div style="position:absolute;left:195px;top:105px;display:flex;flex-direction:column;align-items:center;">
              <div style="width:24px;height:24px;border-radius:99px;background:#0CA678;color:#fff;font-size:11px;font-weight:800;display:flex;align-items:center;justify-content:center;border:2px solid #fff;box-shadow:0 2px 6px rgba(0,0,0,0.25);">3</div>
              <span style="background:#fff;padding:1px 5px;border-radius:5px;font-size:8px;font-weight:700;margin-top:2px;box-shadow:0 1px 3px rgba(0,0,0,0.15);">GG Park</span>
            </div>
            <!-- Live Member Pin -->
            <div style="position:absolute;left:88px;top:125px;display:flex;flex-direction:column;align-items:center;">
              <div style="width:20px;height:20px;border-radius:99px;background:rgba(224,49,49,0.28);display:flex;align-items:center;justify-content:center;">
                <div style="width:11px;height:11px;border-radius:99px;background:#E03131;border:2px solid #fff;"></div>
              </div>
              <span style="background:#E03131;color:#fff;padding:1px 4px;border-radius:4px;font-size:7.5px;font-weight:800;">Maya (Live)</span>
            </div>
            <div style="position:absolute;bottom:6px;left:8px;background:rgba(15,23,42,0.75);color:#fff;padding:2px 7px;border-radius:99px;font-size:8px;">Tap map to add stop · Pinch zoom</div>
          </div>
          <!-- Stops List -->
          <div class="app-body" style="gap:5px;padding:7px 9px;position:relative;">
            <span class="pin" style="bottom:6px;right:8px;">5</span>
            <div class="between">
              <strong style="font-size:10px;color:#475569;">TRIP STOPS (3)</strong>
              <span class="chip" style="background:#fff1f2;color:#E03131;">● Live GPS On</span>
            </div>
            <div class="card" style="padding:6px 8px;">
              <div class="between"><strong style="font-size:10.5px;">1. Ferry Building</strong><span class="chip" style="background:#eef2ff;color:#3B5BDB;">Day 1 · 9:00 AM</span></div>
              <div style="font-size:8.5px;color:#64748b;">📍 1 Ferry Building, San Francisco, CA</div>
              <div style="font-size:8.2px;color:#334155;margin-top:2px;">💬 Maya: Meet by clock tower! · 🔗 Menu · 📷 2 · ↑↓</div>
            </div>
            <div class="card" style="padding:6px 8px;">
              <div class="between"><strong style="font-size:10.5px;">2. Pier Bistro Lunch</strong><span class="chip" style="background:#fef3c7;color:#b45309;">Day 1 · 11:30 AM</span></div>
              <div style="font-size:8.5px;color:#64748b;">📍 Pier 23 Embarcadero · 🔗 Reserve · 💬 1 · 📷 1</div>
            </div>
            <div class="card" style="padding:6px 8px;">
              <div class="between"><strong style="font-size:10.5px;">3. Golden Gate Park</strong><span class="chip" style="background:#dcfce7;color:#166534;">Day 1 · 2:00 PM</span></div>
              <div style="font-size:8.5px;color:#64748b;">📍 501 Stanyan St · 💬 Sam: Free parking on MLK Dr</div>
            </div>
          </div>
        </div>
      </div>

      <!-- Callouts -->
      <div class="callouts">
        <div class="callout"><div class="num">1</div><div><h4>Search &amp; Share Location Markers</h4><p>Tap <strong>+ → Location</strong> in any chat to search any street address or place name, paste a Google Maps link, or tap the map (auto reverse-geocoded to street address). Recipients get an inline map preview with <strong>View Map</strong> and <strong>Navigate</strong>.</p></div></div>
        <div class="callout"><div class="num rose">2</div><div><h4>Active Live Location (15m / 30m / 1h)</h4><p>Switch to the <strong>Live Location</strong> tab to broadcast encrypted real-time GPS updates (every 12s or 15m moved) updating the chat map card in place. A persistent red <strong>LIVE</strong> banner shows remaining time and a 1-tap <strong>Stop</strong> button.</p></div></div>
        <div class="callout"><div class="num teal">3</div><div><h4>Place Search &amp; Google Maps Link Paste</h4><p>Search restaurants, landmarks, hotels, or street addresses directly above the Trip Map (powered by Android Google Geocoder + Photon + OSM), or paste any <code>maps.app.goo.gl</code> / Google Maps link to fly straight to the pin with pre-filled name, address &amp; category.</p></div></div>
        <div class="callout"><div class="num">4</div><div><h4>Tap-to-View/Edit Markers: Notes, Schedule, Links &amp; Media</h4><p>Anyone in the group can tap any map pin or stop card to edit the <strong>Day &amp; Time Schedule</strong>, reorder stops (<strong>↑ / ↓</strong>), post multi-author <strong>Spot Notes</strong>, attach clickable <strong>Links</strong> (menus, bookings, tickets), and attach up to 4 <strong>Photos/Media</strong> synced E2EE for instant quick view.</p></div></div>
        <div class="callout"><div class="num amber">5</div><div><h4>Route Polyline, Live Member Pins &amp; Offline Map</h4><p>Stops connect in order with automatic Haversine distance (<code>km</code> &amp; <code>mi</code>), live member GPS dots overlay the route, and OpenStreetMap tiles cache locally with an offline grid fallback.</p></div></div>
      </div>
      `
    )
  }
];

function main() {
  const browser = findBrowser();
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'daypulse-docs-'));
  console.log(`Using browser: ${browser}`);
  try {
    for (const plate of PLATES) {
      const htmlPath = path.join(tmpDir, plate.file.replace(/\.png$/, '.html'));
      const pngPath = path.join(OUT_DIR, plate.file);
      fs.writeFileSync(htmlPath, plate.html, 'utf8');
      const fileUrl = 'file:///' + htmlPath.replace(/\\/g, '/');
      execFileSync(browser, [
        '--headless=new',
        '--disable-gpu',
        '--no-sandbox',
        '--hide-scrollbars',
        '--force-device-scale-factor=1.5',
        '--window-size=1200,700',
        `--screenshot=${pngPath}`,
        fileUrl
      ], { stdio: 'pipe', timeout: 30000 });
      const sizeKb = Math.round(fs.statSync(pngPath).size / 1024);
      console.log(`  [OK] ${plate.file} (${sizeKb} KB)`);
    }
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
  console.log(`Rendered ${PLATES.length} visual plates to ${OUT_DIR}`);
}

main();
