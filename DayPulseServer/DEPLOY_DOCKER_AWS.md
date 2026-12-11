# DayPulse Server — Docker, AWS & Backup PC Deployment Guide

> **Primary Developer:** Osman Sameer Mohammed ([@osman-sameer](https://github.com/osman-sameer))  
> **Repository:** https://github.com/osman-sameer/DayPulse

This guide explains how to deploy `DayPulseServer` as a lightweight Docker container (~50 MB image, ~35–60 MB RAM) on **AWS Lightsail**, **AWS EC2**, or a **second backup PC** so your DayPulse messaging, calling, and Mobile Web App (PWA) stay online even when your primary PC reboots or goes down for maintenance.

---

## Option 1: AWS Lightsail Linux VPS + Docker (Recommended AWS Setup · ~$3.50–$5/mo)

1. In the **AWS Lightsail** console, create a **Linux/Unix → Ubuntu 24.04 LTS** instance (**512 MB** `$3.50/mo` or **1 GB** `$5/mo`).
2. Attach a **Static IP** (free while attached) and open firewall ports **80** and **443** (or keep only SSH open if using Tailscale Funnel).
3. SSH into the instance and install Docker:
   ```bash
   curl -fsSL https://get.docker.com | sh
   sudo usermod -aG docker $USER
   newgrp docker
   ```
4. Clone your repo and start the container:
   ```bash
   git clone https://github.com/osman-sameer/DayPulse.git
   cd DayPulse/DayPulseServer
   cp .env.example .env
   nano .env   # set DAYPULSE_PASSCODE (same as your primary PC!) and DAYPULSE_DOMAIN
   ```
   - **With a Custom Domain (Automatic Let's Encrypt HTTPS via Caddy):**
     ```bash
     docker compose --profile https up -d --build
     ```
     Point your domain's DNS `A` record to your Lightsail Static IP. Your PWA & Android endpoint is now `https://daypulse.yourdomain.com`.
   - **With Tailscale Funnel ($0 domain cost):**
     ```bash
     docker compose up -d --build
     curl -fsSL https://tailscale.com/install.sh | sh
     sudo tailscale up
     sudo tailscale funnel --bg http://127.0.0.1:8787
     ```

### Accessing the Private Admin Dashboard on AWS
Because `admin-dashboard.html` is strictly locked to `localhost` (`127.0.0.1`) for security, open a private SSH tunnel from your laptop/PC whenever you want to inspect metrics or kick/ban users:
```powershell
ssh -L 8787:127.0.0.1:8787 ubuntu@YOUR_AWS_STATIC_IP
```
Then open `http://localhost:8787/` in your browser!

---

## Option 2: AWS Lightsail Container Service (Managed Container · ~$7/mo)

1. Build locally:
   ```powershell
   cd DayPulseServer
   docker build -t daypulse-server:latest .
   ```
2. Create a **Nano** Lightsail Container Service (`0.25 vCPU`, `512 MB RAM`), push the image via AWS CLI (`aws lightsail push-container-image`), set container port `8787`, health check path `/api/ping`, and environment variable `DAYPULSE_PASSCODE=<your-passcode>`.
3. AWS automatically provisions a public `https://*.cs.amazonlightsail.com` URL.
   *(Note: Lightsail Container Service disk is ephemeral across redeployments; for persistent offline queues across redeploys, prefer Option 1 Lightsail VPS.)*

---

## Option 3: Second PC as Independent Backup / Failover Server ($0/mo)

1. Clone `https://github.com/osman-sameer/DayPulse.git` onto PC #2.
2. Start `DayPulseServer` with the **same passcode** as PC #1:
   - Either via Docker (`docker compose up -d --build` with `DAYPULSE_PASSCODE` in `.env`), **or** directly with Node.js (`set DAYPULSE_PASSCODE=<same-passcode>` then `node server.js`).
3. Expose PC #2 via Tailscale Funnel (`tailscale funnel --bg http://127.0.0.1:8787`) or LAN IP.
4. In the **DayPulse Android App → Chat → Settings (⚙) → Personal Cloud Server**:
   - Keep PC #1 in **Primary Server URL**
   - Enter PC #2 (or your AWS URL) in **Backup / Failover Server URL**
   - Tap **Test Backup** → **Save & Connect**

### How Automatic Failover Works in DayPulse Android
- DayPulse connects to your **Primary Server** first.
- If your Primary PC reboots, loses power, or enters maintenance, DayPulse **immediately fails over** to your **Backup Server** (routing chat SSE, E2EE messages, media, presence, and 4G/5G calls over Backup, displaying `Cloud (Backup)`).
- Every 60 seconds while on Backup, DayPulse silently checks `/api/health` on your Primary Server and **automatically switches back** once Primary recovers.
