// Ready-to-deploy backend for TradePulse Android App.
// Supports TWO engines in one server:
// 1) Self-Owned Multi-Account MQL5 EA Bridge (/ea/* + /bridge/*) -> FREE, NO MetaApi token required!
// 2) Optional MetaApi Proxy (/api/* + /mt5/*) -> Active when METAAPI_TOKEN env var is set.
// Security: Tokens stay in env vars only; MT5 passwords are never saved or logged.

import express from 'express';
import fs from 'node:fs';
import crypto from 'node:crypto';

const metaApiToken = process.env.METAAPI_TOKEN?.trim() || '';
const accessToken = process.env.BACKEND_ACCESS_TOKEN?.trim() || '';
let apiPromise = null;
async function getMetaApiClient() {
  if (!metaApiToken) return null;
  if (!apiPromise) {
    apiPromise = import('metaapi.cloud-sdk').then(({ default: MetaApi }) => new MetaApi(metaApiToken));
  }
  return apiPromise;
}

const app = express();
app.use(express.json({ limit: '512kb' }));

// --- Health Checks (unauthenticated for Render/Koyeb/VPS health probes) ---
app.get('/', (_req, res) => {
  res.json({
    ok: true,
    service: 'TradePulse MT5 Backend',
    eaBridgeEnabled: true,
    metaApiEnabled: Boolean(metaApiToken),
  });
});
app.get('/health', (_req, res) => res.json({ ok: true }));

// --- Auth & User Scoping ---
app.use((req, res, next) => {
  if (accessToken) {
    const auth = req.get('authorization') || '';
    if (auth !== `Bearer ${accessToken}`) {
      return res.status(401).json({ error: 'Unauthorized: invalid Bearer token' });
    }
  }
  const uid = (req.get('x-user-id') || 'default').trim();
  if (!uid || uid.length > 64) {
    return res.status(400).json({ error: 'Invalid x-user-id header' });
  }
  req.userId = uid;
  next();
});

const wrap = (fn) => (req, res) =>
  Promise.resolve(fn(req, res)).catch((e) => {
    const msg = e?.details || e?.message || 'Backend error';
    res.status(400).json({ error: msg });
  });

// ============================================================================
// 1. MULTI-ACCOUNT MQL5 EA BRIDGE (FREE, PROP-FIRM SAFE, ZERO METAAPI COST)
// ============================================================================
const eaTerminals = new Map();    // accountKey -> { accountKey, tag, account, positions, quotes, rules, lastSeenMs }
const eaQueue = new Map();        // accountKey -> Array<command>
const eaWaiters = new Map();      // cmdId -> { resolve, timer }
const eaCandles = new Map();      // `${accountKey}|${symbol}|${tf}` -> Array<candle>

const CMD_TTL_MS = 15_000;

function queueCommand(accountKey, payload) {
  const cmdId = crypto.randomBytes(6).toString('hex');
  const cmd = { id: cmdId, createdAtMs: Date.now(), ...payload };
  const existing = (eaQueue.get(accountKey) || []).filter((c) => Date.now() - c.createdAtMs < CMD_TTL_MS);
  if (existing.length >= 20) existing.shift();
  existing.push(cmd);
  eaQueue.set(accountKey, existing);
  return cmdId;
}

function queueCommandAndWait(accountKey, payload, timeoutMs = 8500) {
  const cmdId = queueCommand(accountKey, payload);
  return new Promise((resolve) => {
    const timer = setTimeout(() => {
      eaWaiters.delete(cmdId);
      resolve({
        ok: true,
        code: 'QUEUED',
        message: 'Sent to MT5 terminal (still awaiting EA confirmation).',
      });
    }, timeoutMs);
    eaWaiters.set(cmdId, { resolve, timer });
  });
}

function resolveBridgeKey(requestedKey) {
  if (requestedKey && eaTerminals.has(requestedKey)) return requestedKey;
  let newest = null;
  for (const entry of eaTerminals.values()) {
    if (!newest || entry.lastSeenMs > newest.lastSeenMs) newest = entry;
  }
  return newest ? newest.accountKey : null;
}

// Called every ~500ms by TradePulseBridge.mq5
app.post('/ea/heartbeat', (req, res) => {
  const accountKey = String(req.body?.accountKey || '').trim();
  const account = req.body?.account;
  if (!accountKey || !account || typeof account !== 'object') {
    return res.status(400).json({ error: 'accountKey and account object are required' });
  }
  const existing = eaTerminals.get(accountKey);
  const quotes = existing?.quotes ? { ...existing.quotes } : {};
  const q = req.body?.quote;
  if (q && typeof q.symbol === 'string' && Number(q.bid) > 0 && Number(q.ask) > 0) {
    quotes[q.symbol.toUpperCase()] = { bid: Number(q.bid), ask: Number(q.ask) };
  }
  const bulkQuotes = req.body?.quotes;
  if (bulkQuotes && typeof bulkQuotes === 'object') {
    for (const [sym, val] of Object.entries(bulkQuotes)) {
      if (val && Number(val.bid) > 0 && Number(val.ask) > 0) {
        quotes[sym.toUpperCase()] = { bid: Number(val.bid), ask: Number(val.ask) };
      }
    }
  }
  eaTerminals.set(accountKey, {
    accountKey,
    tag: String(req.body?.tag || account.login || accountKey).slice(0, 48),
    account,
    positions: Array.isArray(req.body?.positions) ? req.body.positions : [],
    quotes,
    rules: existing?.rules || { start: Number(account.balance) || 10000, maxdd: 10 },
    lastSeenMs: Date.now(),
  });

  // Drop stale commands so delayed orders never fill unexpectedly after reconnect
  const now = Date.now();
  const pending = (eaQueue.get(accountKey) || []).filter(
    (c) => !c.createdAtMs || now - c.createdAtMs < CMD_TTL_MS
  );
  eaQueue.set(accountKey, []);
  res.json({ ok: true, commands: pending });
});

app.post('/ea/ack', (req, res) => {
  const cmdId = String(req.body?.id || '').trim();
  const waiter = eaWaiters.get(cmdId);
  if (waiter) {
    clearTimeout(waiter.timer);
    eaWaiters.delete(cmdId);
    waiter.resolve({
      ok: Boolean(req.body?.ok),
      code: String(req.body?.code || 'TRADE_RETCODE_DONE'),
      message: String(req.body?.message || 'Executed on MT5'),
    });
  }
  res.json({ ok: true });
});

app.post('/ea/candles', (req, res) => {
  const accountKey = String(req.body?.accountKey || '').trim();
  const symbol = String(req.body?.symbol || '').trim().toUpperCase();
  const timeframe = String(req.body?.timeframe || '15m').trim();
  const candles = Array.isArray(req.body?.candles) ? req.body.candles : [];
  if (!accountKey || !symbol || candles.length === 0) {
    return res.status(400).json({ error: 'Invalid candle payload' });
  }
  eaCandles.set(`${accountKey}|${symbol}|${timeframe}`, candles.slice(-150));
  res.json({ ok: true });
});

function buildBridgeList(query = '', limit = 100, alwaysIncludeKey = '') {
  const now = Date.now();
  const q = query.trim().toLowerCase();
  let totalEquity = 0;
  let totalBalance = 0;
  let onlineCount = 0;

  const all = [];
  for (const t of eaTerminals.values()) {
    const online = now - t.lastSeenMs < 8000;
    const equity = Number(t.account.equity || 0);
    const balance = Number(t.account.balance || 0);
    if (online) onlineCount++;
    totalEquity += equity;
    totalBalance += balance;

    if (
      !q ||
      t.tag.toLowerCase().includes(q) ||
      String(t.account.login || '').toLowerCase().includes(q) ||
      String(t.account.server || '').toLowerCase().includes(q)
    ) {
      all.push({
        accountKey: t.accountKey,
        tag: t.tag,
        login: String(t.account.login || ''),
        server: String(t.account.server || ''),
        currency: String(t.account.currency || 'USD'),
        balance,
        equity,
        openCount: t.positions.length,
        online,
        lastSeenMs: t.lastSeenMs,
      });
    }
  }

  all.sort((a, b) => Number(b.online) - Number(a.online) || a.tag.localeCompare(b.tag));
  const capped = all.slice(0, Math.min(1000, Math.max(1, limit)));
  if (alwaysIncludeKey && !capped.some((x) => x.accountKey === alwaysIncludeKey)) {
    const active = all.find((x) => x.accountKey === alwaysIncludeKey);
    if (active) capped.unshift(active);
  }

  return {
    accounts: capped,
    summary: {
      total: eaTerminals.size,
      onlineCount,
      totalBalance,
      totalEquity,
    },
  };
}

// Called by Android App in EA Bridge mode (supports ?q=search&limit=100 for 1000+ accounts)
app.get('/bridge/accounts', (req, res) => {
  const q = String(req.query?.q || '');
  const limit = Number(req.query?.limit) || 200;
  const result = buildBridgeList(q, limit);
  res.json({ ok: true, accounts: result.accounts, summary: result.summary });
});

app.get('/bridge/state', (req, res) => {
  const key = resolveBridgeKey(String(req.query?.accountKey || '').trim());
  const q = String(req.query?.q || '');
  if (!key) return res.json({ connected: false, accounts: [], summary: { total: 0, onlineCount: 0, totalBalance: 0, totalEquity: 0 } });
  const t = eaTerminals.get(key);
  const now = Date.now();
  const listResult = buildBridgeList(q, 50, key);
  res.json({
    connected: true,
    online: now - t.lastSeenMs < 8000,
    accountKey: t.accountKey,
    tag: t.tag,
    info: t.account,
    positions: t.positions,
    quotes: t.quotes,
    accounts: listResult.accounts,
    summary: listResult.summary,
  });
});

// Atomic server-side broadcast across all online terminals (scales cleanly to 1000+ accounts)
app.post('/bridge/order-all', (req, res) => {
  const symbol = String(req.body?.symbol || '').trim().toUpperCase();
  const side = String(req.body?.side || '').toLowerCase();
  const volume = Number(req.body?.volume);
  const sl = req.body?.sl !== undefined && Number(req.body.sl) > 0 ? Number(req.body.sl) : 0;
  const tp = req.body?.tp !== undefined && Number(req.body.tp) > 0 ? Number(req.body.tp) : 0;
  const maxDdOverride = Number(req.body?.maxDrawdownPct) || 0;

  if (!symbol || (side !== 'buy' && side !== 'sell') || !Number.isFinite(volume) || volume <= 0) {
    return res.status(400).json({ error: 'Invalid symbol, side, or volume' });
  }

  const now = Date.now();
  let queuedCount = 0;
  let blockedCount = 0;
  let totalOnline = 0;

  for (const t of eaTerminals.values()) {
    if (now - t.lastSeenMs >= 10_000) continue;
    totalOnline++;
    const startBal = Number(t.rules?.start) || Number(t.account?.balance) || 0;
    const maxDd = maxDdOverride || t.rules?.maxdd || 10;
    const equity = Number(t.account?.equity || 0);
    const floor = startBal * (1 - maxDd / 100);
    if (startBal > 0 && equity <= floor + startBal * 0.01) {
      blockedCount++;
      continue;
    }
    queueCommand(t.accountKey, { action: 'ORDER', symbol, side, volume, sl, tp });
    queuedCount++;
  }

  if (totalOnline === 0) {
    return res.status(400).json({ error: 'No online MT5 terminals connected via EA Bridge.' });
  }
  res.json({
    ok: queuedCount > 0,
    queuedCount,
    blockedCount,
    totalOnline,
    stringCode: queuedCount > 0 ? 'BROADCAST_QUEUED' : 'DRAWDOWN_BLOCKED',
    message: `Broadcast queued to ${queuedCount}/${totalOnline} online terminal(s)` +
      (blockedCount > 0 ? ` (${blockedCount} skipped near drawdown)` : ''),
  });
});

app.post('/bridge/order', async (req, res) => {
  const key = resolveBridgeKey(String(req.body?.accountKey || '').trim());
  if (!key) return res.status(400).json({ error: 'No online MT5 terminal connected via EA Bridge' });
  const t = eaTerminals.get(key);
  if (Date.now() - t.lastSeenMs >= 10000) {
    return res.status(400).json({ error: `MT5 terminal (${t.tag}) is offline` });
  }

  const symbol = String(req.body?.symbol || '').trim().toUpperCase();
  const side = String(req.body?.side || '').toLowerCase();
  const volume = Number(req.body?.volume);
  const sl = req.body?.sl !== undefined && Number(req.body.sl) > 0 ? Number(req.body.sl) : 0;
  const tp = req.body?.tp !== undefined && Number(req.body.tp) > 0 ? Number(req.body.tp) : 0;

  if (!symbol || (side !== 'buy' && side !== 'sell') || !Number.isFinite(volume) || volume <= 0) {
    return res.status(400).json({ error: 'Invalid symbol, side, or volume' });
  }

  const startBal = Number(req.body?.initialBalance) || t.rules?.start || 0;
  const maxDd = Number(req.body?.maxDrawdownPct) || t.rules?.maxdd || 10;
  const equity = Number(t.account?.equity || 0);
  const floor = startBal * (1 - maxDd / 100);
  if (startBal > 0 && equity <= floor + startBal * 0.01) {
    return res.status(403).json({ error: 'Drawdown limit ke paas, order blocked' });
  }

  const result = await queueCommandAndWait(key, {
    action: 'ORDER',
    symbol,
    side,
    volume,
    sl,
    tp,
  });
  if (!result.ok) return res.status(400).json({ error: `${result.code}: ${result.message}` });
  res.json({ stringCode: result.code, message: result.message });
});

app.post('/bridge/modify', async (req, res) => {
  const key = resolveBridgeKey(String(req.body?.accountKey || '').trim());
  if (!key) return res.status(400).json({ error: 'No online MT5 terminal connected' });
  const positionId = String(req.body?.positionId || '').trim();
  if (!positionId) return res.status(400).json({ error: 'positionId is required' });
  const sl = req.body?.sl !== undefined && Number(req.body.sl) > 0 ? Number(req.body.sl) : 0;
  const tp = req.body?.tp !== undefined && Number(req.body.tp) > 0 ? Number(req.body.tp) : 0;
  const result = await queueCommandAndWait(key, { action: 'MODIFY', positionId, sl, tp });
  if (!result.ok) return res.status(400).json({ error: `${result.code}: ${result.message}` });
  res.json({ stringCode: result.code, message: result.message });
});

app.post('/bridge/close', async (req, res) => {
  const key = resolveBridgeKey(String(req.body?.accountKey || '').trim());
  if (!key) return res.status(400).json({ error: 'No online MT5 terminal connected' });
  const positionId = String(req.body?.positionId || '').trim();
  if (!positionId) return res.status(400).json({ error: 'positionId is required' });
  const result = await queueCommandAndWait(key, { action: 'CLOSE', positionId });
  if (!result.ok) return res.status(400).json({ error: `${result.code}: ${result.message}` });
  res.json({ stringCode: result.code, message: result.message });
});

app.get('/bridge/quote', (req, res) => {
  const key = resolveBridgeKey(String(req.query?.accountKey || '').trim());
  const symbol = String(req.query?.symbol || 'EURUSD').trim().toUpperCase();
  if (!key) return res.status(404).json({ error: 'No terminal connected' });
  const q = eaTerminals.get(key)?.quotes?.[symbol];
  if (!q) return res.status(404).json({ error: 'Quote not cached yet' });
  res.json(q);
});

app.get('/bridge/candles', (req, res) => {
  const key = resolveBridgeKey(String(req.query?.accountKey || '').trim());
  const symbol = String(req.query?.symbol || 'EURUSD').trim().toUpperCase();
  const timeframe = String(req.query?.timeframe || '15m').trim();
  if (!key) return res.status(404).json([]);
  const cached = eaCandles.get(`${key}|${symbol}|${timeframe}`);
  if (!cached) {
    // Request EA to push these candles on next heartbeat
    const list = eaQueue.get(key) || [];
    if (!list.some((c) => c.action === 'CANDLES' && c.symbol === symbol && c.timeframe === timeframe)) {
      list.push({ id: crypto.randomBytes(4).toString('hex'), action: 'CANDLES', symbol, timeframe });
      eaQueue.set(key, list);
    }
    return res.status(404).json([]);
  }
  res.json(cached);
});

// ============================================================================
// 2. OPTIONAL METAAPI PROXY ROUTES (/api/* & /mt5/*)
// ============================================================================
const STATE_FILE = '.mt5-accounts.json';
const accounts = new Map();
const conns = new Map();

if (metaApiToken && fs.existsSync(STATE_FILE)) {
  try {
    const saved = JSON.parse(fs.readFileSync(STATE_FILE, 'utf8'));
    for (const [uid, entry] of Object.entries(saved)) {
      if (entry && typeof entry.accountId === 'string') accounts.set(uid, entry);
    }
  } catch {
    // Ignore corrupted cache
  }
}

function persistAccounts() {
  const out = {};
  for (const [uid, entry] of accounts.entries()) {
    out[uid] = { accountId: entry.accountId, rules: entry.rules };
  }
  fs.writeFileSync(STATE_FILE, JSON.stringify(out, null, 2));
}

async function requireMetaApi() {
  const api = await getMetaApiClient();
  if (!api) throw new Error('METAAPI_TOKEN is not set on server. Use EA Bridge (/bridge) mode for free MT5 connection.');
  return api;
}

async function getConnection(userId) {
  const api = await requireMetaApi();
  if (conns.has(userId)) return conns.get(userId);
  const entry = accounts.get(userId);
  if (!entry) throw new Error('MT5 account is not connected yet');
  const acc = await api.metatraderAccountApi.getAccount(entry.accountId);
  await acc.deploy();
  await acc.waitConnected();
  const c = acc.getRPCConnection();
  await c.connect();
  await c.waitSynchronized();
  conns.set(userId, c);
  return c;
}

async function maybeUploadServersDat(api) {
  if (!api || !fs.existsSync('servers.dat')) return undefined;
  const p = await api.provisioningProfileApi.createProvisioningProfile({
    name: `servers-${Date.now()}`,
    version: 5,
    brokerTimezone: 'EET',
    brokerDSTSwitchTimezone: 'EET',
  });
  await p.uploadFile('servers.dat', 'servers.dat');
  return p.id;
}

async function handleMetaConnect(req, res) {
  const api = await requireMetaApi();
  const login = String(req.body?.login || '').trim();
  const server = String(req.body?.server || '').trim();
  const password = String(req.body?.password || '');
  if (!login || !server || !password) {
    return res.status(400).json({ error: 'E_AUTH: login, server, and password are required' });
  }
  const rules = {
    start: Number(req.body?.start) > 0 ? Number(req.body.start) : 10000,
    maxdd: Number(req.body?.maxdd) > 0 ? Number(req.body.maxdd) : 10,
  };
  conns.delete(req.userId);
  const data = {
    name: `tp-${req.userId}-${login}`.slice(0, 48),
    type: 'cloud-g2',
    platform: 'mt5',
    login,
    server,
    password,
    magic: 1001,
    application: 'MetaApi',
  };
  const profileId = await maybeUploadServersDat(api);
  if (profileId) data.provisioningProfileId = profileId;
  const acc = await api.metatraderAccountApi.createAccount(data);
  try {
    await acc.deploy();
    await acc.waitConnected();
    const c = acc.getRPCConnection();
    await c.connect();
    await c.waitSynchronized();
    conns.set(req.userId, c);
    accounts.set(req.userId, { accountId: acc.id, rules });
    persistAccounts();
    res.json({ ok: true });
  } catch (e) {
    await acc.remove().catch(() => {});
    throw e;
  }
}

async function handleMetaOrder(req, res) {
  const symbol = String(req.body?.symbol || '').trim().toUpperCase();
  const side = String(req.body?.side || '').toLowerCase();
  const volume = Number(req.body?.volume);
  const sl = req.body?.sl !== undefined && Number(req.body.sl) > 0 ? Number(req.body.sl) : undefined;
  const tp = req.body?.tp !== undefined && Number(req.body.tp) > 0 ? Number(req.body.tp) : undefined;
  if (!symbol || (side !== 'buy' && side !== 'sell') || !Number.isFinite(volume) || volume <= 0) {
    return res.status(400).json({ error: 'Invalid symbol, side, or volume' });
  }
  const c = await getConnection(req.userId);
  const info = await c.getAccountInformation();
  const rules = accounts.get(req.userId)?.rules || { start: 0, maxdd: 10 };
  const floor = rules.start * (1 - rules.maxdd / 100);
  if (rules.start > 0 && info.equity <= floor + rules.start * 0.01) {
    return res.status(403).json({ error: 'Drawdown limit ke paas, order blocked' });
  }
  const opts = { comment: 'tradepulse' };
  const r = side === 'buy'
    ? await c.createMarketBuyOrder(symbol, volume, sl, tp, opts)
    : await c.createMarketSellOrder(symbol, volume, sl, tp, opts);
  res.json(r);
}

async function handleMetaModify(req, res) {
  const positionId = String(req.body?.positionId || '').trim();
  if (!positionId) return res.status(400).json({ error: 'positionId is required' });
  const sl = req.body?.sl !== undefined && Number(req.body.sl) > 0 ? Number(req.body.sl) : undefined;
  const tp = req.body?.tp !== undefined && Number(req.body.tp) > 0 ? Number(req.body.tp) : undefined;
  res.json(await (await getConnection(req.userId)).modifyPosition(positionId, sl, tp));
}

async function handleMetaClose(req, res) {
  const positionId = String(req.body?.positionId || '').trim();
  if (!positionId) return res.status(400).json({ error: 'positionId is required' });
  res.json(await (await getConnection(req.userId)).closePosition(positionId, {}));
}

async function handleMetaDisconnect(req, res) {
  const entry = accounts.get(req.userId);
  conns.delete(req.userId);
  accounts.delete(req.userId);
  persistAccounts();
  const api = await getMetaApiClient();
  if (api && entry) {
    const acc = await api.metatraderAccountApi.getAccount(entry.accountId).catch(() => null);
    if (acc) await acc.remove().catch(() => {});
  }
  res.json({ ok: true });
}

async function handleMetaQuote(req, res) {
  const symbol = String(req.query?.symbol || 'EURUSD').trim().toUpperCase();
  res.json(await (await getConnection(req.userId)).getSymbolPrice(symbol));
}

async function handleMetaCandles(req, res) {
  const api = await requireMetaApi();
  const symbol = String(req.query?.symbol || 'EURUSD').trim().toUpperCase();
  const timeframe = String(req.query?.timeframe || '15m').trim();
  const limit = Math.min(200, Math.max(20, Number(req.query?.limit) || 100));
  const entry = accounts.get(req.userId);
  if (!entry) throw new Error('MT5 account is not connected');
  const acc = await api.metatraderAccountApi.getAccount(entry.accountId);
  res.json((await acc.getHistoricalCandles(symbol, timeframe, undefined, limit)) || []);
}

app.post('/api/connect', wrap(handleMetaConnect));
app.get('/api/state', wrap(async (req, res) => {
  await requireMetaApi();
  if (!accounts.has(req.userId)) return res.json({ connected: false });
  const c = await getConnection(req.userId);
  const [info, positions] = await Promise.all([c.getAccountInformation(), c.getPositions()]);
  res.json({ connected: true, info, positions, rules: accounts.get(req.userId)?.rules });
}));
app.post('/api/order', wrap(handleMetaOrder));
app.post('/api/modify', wrap(handleMetaModify));
app.post('/api/close', wrap(handleMetaClose));
app.post('/api/disconnect', wrap(handleMetaDisconnect));
app.get('/api/quote', wrap(handleMetaQuote));
app.get('/api/candles', wrap(handleMetaCandles));

app.post('/mt5/connect', wrap(handleMetaConnect));
app.get('/mt5/account', wrap(async (req, res) => {
  res.json(await (await getConnection(req.userId)).getAccountInformation());
}));
app.get('/mt5/positions', wrap(async (req, res) => {
  res.json(await (await getConnection(req.userId)).getPositions());
}));
app.post('/mt5/order', wrap(handleMetaOrder));
app.post('/mt5/modify', wrap(handleMetaModify));
app.post('/mt5/close', wrap(handleMetaClose));
app.post('/mt5/disconnect', wrap(handleMetaDisconnect));
app.get('/mt5/quote', wrap(handleMetaQuote));
app.get('/mt5/candles', wrap(handleMetaCandles));

const PORT = Number(process.env.PORT) || 3000;
app.listen(PORT, '0.0.0.0', () => {
  console.log(`TradePulse backend listening on port ${PORT} (EA Bridge: ON, MetaApi: ${Boolean(metaApiToken)})`);
});
