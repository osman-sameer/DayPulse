# DayPulse Personal Cloud Relay Server (Node.js)

> **Primary Developer:** Osman Sameer Mohammed ([@osman-sameer](https://github.com/osman-sameer))  
> **Repository:** https://github.com/osman-sameer/DayPulse

A lightweight, **zero-dependency, zero-knowledge** Node.js relay server that runs on your Windows PC and gives DayPulse offline store-and-forward messaging, remote `@handle` friend search, and anywhere-in-the-world chat over Wi-Fi or 4G/5G — while keeping all messages, media, voice notes, group chats, and VIP wallpapers **End-to-End Encrypted (ECDH P-256 + AES-256-GCM)** on the phones.

---

## Quick Start (Home Wi-Fi)
1. Install **Node.js LTS** (v18+) from [nodejs.org](https://nodejs.org/) (no `npm install` needed — uses 100% built-in Node.js modules).
2. Double-click **`start-server.bat`** (or run `node server.js` in PowerShell).
3. If your phone cannot reach the PC over Wi-Fi, allow port `8787` in Windows Firewall (Admin PowerShell):
   ```powershell
   New-NetFirewallRule -DisplayName "DayPulse Personal Cloud Server" -Direction Inbound -Protocol TCP -LocalPort 8787 -Action Allow
   ```
4. Open the live dashboard in your PC browser at `http://localhost:8787/` to see your **Connection URLs** and **Server Passcode**.
5. On each Android phone: open **DayPulse → Chat → Settings → Personal Cloud Server**, enter the **Server URL** and **Passcode**, toggle it **ON**, and tap **Test** → **Save & Connect**.

---

## Option A — Tailscale (Primary Setup: Free, Private, Works Over 4G/5G)

Tailscale creates a private, split-tunnel encrypted link between your PC and phones so **DayPulse works from anywhere** without exposing your PC to the public internet and without slowing down your regular browsing.

### 1. Install on Your Windows PC
1. Download & install Tailscale from [tailscale.com/download/windows](https://tailscale.com/download/windows) (or run `winget install Tailscale.Tailscale`).
2. Click the Tailscale icon in the Windows system tray and sign in (Google, Microsoft, GitHub, etc.).
3. Refresh your live dashboard at `http://localhost:8787/` — your permanent **Tailscale** URL (e.g. `http://100.x.x.x:8787`) will appear automatically at the top!

### 2. Install on Your Android Phone
1. Install **Tailscale** from the Google Play Store and sign in with the **same account**.
2. Toggle Tailscale **ON**.
3. Open **DayPulse → Chat → Settings → Personal Cloud Server** and replace the LAN URL with your permanent Tailscale URL (`http://100.x.x.x:8787`).
4. Turn **off Wi-Fi** (switch to 4G/5G) and tap **Test** → **Save & Connect**. You should see **PC Cloud** turn green over mobile data!

### 3. Sharing With a Friend's Phone (Without Sharing Your Login)
Friends do **not** need your Tailscale password:
1. Have your friend install **Tailscale** on their phone with their own free Tailscale account.
2. Open [login.tailscale.com/admin/machines](https://login.tailscale.com/admin/machines) on your PC.
3. Click the **`...`** menu next to your PC → **Share...** → generate a share link and send it to your friend.
4. Once they accept, their phone can reach **only your PC** at `http://100.x.x.x:8787` — paste that URL + your server passcode into their DayPulse app.

---

## Option B — Cloudflare Tunnel + Custom Domain (Future Ready, No VPN App Needed)

Whenever you decide to buy a cheap domain (e.g. ~$10/yr on Cloudflare Registrar, Porkbun, or Namecheap) so friends can connect with a public `https://` URL and **zero extra apps**:

### 1. Install `cloudflared` on Your PC
Run in PowerShell:
```powershell
winget install --id Cloudflare.cloudflared
```

### 2A. Permanent Setup With Your Own Domain
1. Add your domain to a free [Cloudflare](https://dash.cloudflare.com/) account.
2. Go to **Zero Trust → Networks → Tunnels → Create a tunnel → Cloudflared**.
3. Name it `daypulse-server` and copy the **Tunnel Token** (the long string starting with `eyJ...`).
4. Save that token as a single line inside `data\cloudflare-token.txt`.
5. Under the tunnel's **Public Hostname** tab, add:
   - **Subdomain:** `daypulse` (or whatever you like, e.g. `daypulse.yourdomain.com`)
   - **Service Type:** `HTTP`
   - **URL:** `localhost:8787`
6. *(Optional)* Add `"customDomainUrl": "https://daypulse.yourdomain.com"` to `data\config.json` so it shows on your `http://localhost:8787/` dashboard.
7. Double-click **`start-cloudflare-tunnel.bat`** (while `start-server.bat` is running).
8. In DayPulse on any phone, enter `https://daypulse.yourdomain.com` + your passcode!

### 2B. Quick Test Without a Domain
If `data\cloudflare-token.txt` is not present, double-clicking **`start-cloudflare-tunnel.bat`** launches a free temporary `https://....trycloudflare.com` URL for instant testing (note: temporary URLs change whenever the tunnel restarts).

---

## Auto-Start Silently on Windows Login
- **Enable auto-start:** Double-click **`install-autostart.bat`** — adds a silent Startup shortcut (`start-server-silent.vbs`) so DayPulse Server launches automatically in the background (no console window) every time you log into Windows.
- **Stop background server:** Double-click **`stop-server.bat`**.
- **Disable auto-start:** Double-click **`uninstall-autostart.bat`** (or toggle it off in Windows **Task Manager → Startup apps**).
- **Logs:** Startup/shutdown events are logged in `data\server.log` and live status is always at `http://localhost:8787/`.

---

## Configuration & Storage
- Settings live in `data\config.json` (`port`, `passcode`, optional `customDomainUrl`).
- Undelivered offline envelopes stay queued in `data\queue.json` for up to 14 days and are deleted immediately upon recipient acknowledgement.
- Temporary encrypted media blobs in `data\media\` are deleted automatically once all target recipients finish downloading them.
