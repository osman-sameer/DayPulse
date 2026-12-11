# DayPulse — Habit/Task Tracker, Private E2EE Chat & Personal Cloud Suite

> **Primary Developer:** Osman Sameer Mohammed ([@osman-sameer](https://github.com/osman-sameer))  
> **Repository:** https://github.com/osman-sameer/DayPulse

**Primary Developer:** Osman Sameer Mohammed ([@osman-sameer](https://github.com/osman-sameer))  
**Repository:** https://github.com/osman-sameer/DayPulse

**DayPulse** is an offline-first Android habit & task planner paired with a private, zero-knowledge end-to-end encrypted (E2EE) messaging/calling suite, a self-hosted Node.js Personal Cloud Relay Server, and a Mobile Web App (PWA) for iPhone, iPad, and desktop browsers.

---

## Repository Structure

| Directory | Description |
| :--- | :--- |
| [`DayPulse/`](DayPulse/) | Android application (Kotlin, Jetpack Compose, Room DB v11, Jetpack Glance Widgets, Biometric + PIN Lock, E2EE Wi-Fi/Bluetooth/Cloud messaging & calling, Collaborative Trip Planner Map). |
| [`DayPulseServer/`](DayPulseServer/) | Zero-dependency Node.js Personal Cloud Relay Server (`server.js`), localhost-only Admin Monitoring Console (`admin-dashboard.html`), Windows silent auto-start scripts, and the Mobile Web App PWA (`public/`). |
| [`DayPulse/docs/`](DayPulse/docs/) | Living Product Design Document & User Manual (`DayPulse_Product_Design_and_User_Manual.docx`), annotated UI plates (`images/*.png`), and developer architecture guides. |

---

## Key Capabilities

- **Chat-First 4-Tab Navigation:** **Chat** (landing page with clean **Chats | Groups | Discover** internal tabs), **Calendar**, **Today's Tasks**, and **Settings**, plus a universal animated **`+` Speed-Dial FAB** (**New Note** / **New Task**).
- **Productivity & Widgets:** Simple & Complex task categories, Productive vs. Idle Time tracking, custom Labels, multi-reminders, Rich-Text Notes, custom 3-color Themes, and **3 Jetpack Glance Home Screen Widgets**.
- **Zero-Knowledge E2EE Messaging & Calling:** ECDH P-256 + HKDF-SHA256 + AES-256-GCM across **Direct Wi-Fi LAN**, **4G/5G Personal Cloud Relay**, and **Offline Bluetooth**, including 1-on-1 & Group chats, Voice Notes, Photos/Videos/Docs, Copy/Paste & Multi-Target Forwarding, 5-minute Tap-to-Edit, VIP Partner Auto-Add & Wallpaper Sync, Voice/Video Calling (with Bluetooth/wired headset routing), and H.264 Screen Sharing.
- **Location Sharing & Collaborative Group Trip Planner Map:** Zero-API-key Compose OpenStreetMap canvas with Place Search, Google Maps link resolution, Active Live Location sharing, and multi-author Trip Stops (notes, schedules, links, photos).
- **Privacy & Security:** Reciprocal **Last Seen / Last Active**, color-coded **Sent (`✓`) / Delivered (`✓✓`) / Read (`✓✓`)** ticks with reciprocal **Read Receipts**, and optional **Main App Lock** & **Individual Chat Lock** (Biometrics + PBKDF2-SHA256 PIN on Android; PIN-only on Web App PWA; OFF by default).
- **Mobile Web App (PWA) & Admin Console:** Cross-platform browser PWA interoperable byte-for-byte with Android E2EE, paired with a localhost-locked Admin Control & Telemetry Dashboard (`http://localhost:8787/`).

---

## Quick Start

### Android App
```powershell
cd DayPulse
.\gradlew.bat testReleaseUnitTest assembleRelease
```

### Personal Cloud Server & Web App PWA
```powershell
cd DayPulseServer
node server.js
```
Open `http://localhost:8787/` on your PC for the Admin Control & Telemetry Console. Runtime data and your auto-generated passcode are stored locally in `DayPulseServer/data/` (excluded from Git).
