# DayPulse Personal Cloud Relay Server — Production Container Image
# Primary Developer: Osman Sameer Mohammed (@osman-sameer)
# Repository: https://github.com/osman-sameer/DayPulse

FROM node:20-alpine

LABEL org.opencontainers.image.title="DayPulse Personal Cloud Server" \
      org.opencontainers.image.description="Zero-knowledge E2EE messaging, WebSocket call relay, and Mobile Web App PWA for DayPulse" \
      org.opencontainers.image.authors="Osman Sameer Mohammed (@osman-sameer)" \
      org.opencontainers.image.source="https://github.com/osman-sameer/DayPulse"

WORKDIR /app

# Copy zero-dependency Node.js server & Mobile Web App PWA
COPY package.json server.js admin-dashboard.html ./
COPY public ./public

# Persistent runtime data directory (mount a Docker volume or host folder to /app/data)
RUN mkdir -p /app/data/media && chown -R node:node /app

USER node

ENV NODE_ENV=production \
    PORT=8787

EXPOSE 8787

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8787/api/ping >/dev/null 2>&1 || exit 1

CMD ["node", "server.js"]
