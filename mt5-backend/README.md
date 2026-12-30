# TradePulse MT5 Free Bridge Backend

Self-owned, **₹0 API fee** backend for **TradePulse Android App** (1 to 1000+ MT5 prop firm accounts).

## Option 1 — Free 1-Click Cloud Deploy (Render / Koyeb — Recommended)
1. Push this repo to GitHub.
2. On **Render.com**: **New -> Blueprint** (auto-detects root `render.yaml`) — ya **New Web Service** with:
   - Root Directory: `mt5-backend`
   - Build Command: `npm install --omit=optional`
   - Start Command: `npm start`
   - Health Check Path: `/health`
   - Optional Env Var: `BACKEND_ACCESS_TOKEN` (any secret phrase)
3. Deploy hone par jo `https://xxxx.onrender.com` URL mile, usko:
   - **`mt5-ea/TradePulseBridge.mq5`** ke `InpServerUrl` me paste karo (aur MT5 -> `Tools -> Options -> Expert Advisors -> Allow WebRequest` me add karo).
   - **TradePulse App** -> **MT5 Bridge (Free)** (ya AI Studio **Secrets** me `MT5_BACKEND_URL` + optional `MT5_BRIDGE_TOKEN`) me daalo!

## Option 2 — Local PC / Free VPS / Docker
```bash
docker build -t tradepulse-bridge ./mt5-backend
docker run -d -p 3000:3000 -e BACKEND_ACCESS_TOKEN=your-secret tradepulse-bridge
```
Ya bina Docker:
```bash
cd mt5-backend && npm install --omit=optional && npm start
```

## Optional: Paid MetaApi Proxy (`/mt5/*`, `/api/*`)
Agar VPS/PC bilkul use nahi karna aur MetaApi Cloud use karna hai:
`npm install` (full) chalakar `METAAPI_TOKEN` environment variable set karo.
