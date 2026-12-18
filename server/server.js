'use strict';
/**
 * Phone Mod server: matches callers, then relays audio/video frames between the two clients.
 *
 * Auth: every client proves who it is with Minecraft's own session server
 * (the same mechanism servers use to verify players). Set ALLOW_UNVERIFIED=1 only for local testing.
 *
 * Protocol: JSON text messages for control, binary messages for media.
 *   binary = [1 byte type][payload]   type 1 = audio (16 kHz mono PCM16), type 2 = video (small JPEG)
 */
const http = require('http');
const crypto = require('crypto');
const { WebSocketServer } = require('ws');

const PORT = parseInt(process.env.PORT || '8080', 10);
const ALLOW_UNVERIFIED = process.env.ALLOW_UNVERIFIED === '1';
const RING_TIMEOUT_MS = 40_000;
const LOGIN_TIMEOUT_MS = 15_000;
const MAX_MEDIA_BYTES = 32 * 1024;
const MAX_TEXT_PER_SEC = 40;

const clients = new Map(); // uuid (32 hex chars, lowercase) -> client

const normUuid = (s) => String(s || '').replace(/-/g, '').toLowerCase();
const isUuid = (s) => /^[0-9a-f]{32}$/.test(s);
const isName = (s) => /^[A-Za-z0-9_]{3,16}$/.test(s);

function send(c, obj) {
  if (c.ws.readyState === 1) c.ws.send(JSON.stringify(obj));
}

async function verifyWithMojang(name, serverId) {
  const url =
    'https://sessionserver.mojang.com/session/minecraft/hasJoined' +
    `?username=${encodeURIComponent(name)}&serverId=${encodeURIComponent(serverId)}`;
  const res = await fetch(url);
  if (res.status !== 200) return null;
  const j = await res.json();
  return { uuid: normUuid(j.id), name: j.name };
}

function clearRing(c) {
  if (c.timer) { clearTimeout(c.timer); c.timer = null; }
}

/** Ends whatever call `c` is in. The other side is told why. */
function endCall(c, reason, notifySelf = false) {
  const p = c.peer;
  clearRing(c);
  c.state = 'idle';
  c.peer = null;
  if (p) {
    clearRing(p);
    p.state = 'idle';
    p.peer = null;
    send(p, { type: 'ended', reason });
  }
  if (notifySelf) send(c, { type: 'ended', reason });
}

function handleControl(c, msg) {
  switch (msg.type) {
    case 'call': {
      const target = clients.get(normUuid(msg.to));
      if (!target || target === c) return send(c, { type: 'unavailable', reason: 'offline' });
      if (c.state !== 'idle' || target.state !== 'idle') return send(c, { type: 'unavailable', reason: 'busy' });
      c.state = 'ringing_out';
      target.state = 'ringing_in';
      c.peer = target;
      target.peer = c;
      send(target, { type: 'incoming', uuid: c.uuid, name: c.name });
      send(c, { type: 'ringing' });
      c.timer = setTimeout(() => {
        if (c.state === 'ringing_out' && c.peer === target) endCall(c, 'no_answer', true);
      }, RING_TIMEOUT_MS);
      return;
    }
    case 'accept': {
      if (c.state !== 'ringing_in' || !c.peer) return;
      const p = c.peer;
      clearRing(p);
      c.state = 'in_call';
      p.state = 'in_call';
      send(c, { type: 'connected', uuid: p.uuid, name: p.name });
      send(p, { type: 'connected', uuid: c.uuid, name: c.name });
      return;
    }
    case 'decline':
      if (c.state === 'ringing_in') endCall(c, 'declined');
      return;
    case 'hangup':
      if (c.state === 'ringing_out') endCall(c, 'cancelled');
      else if (c.state !== 'idle') endCall(c, 'hangup');
      return;
    case 'state':
      if (c.state === 'in_call' && c.peer) {
        send(c.peer, { type: 'peer_state', muted: !!msg.muted, cameraOn: msg.cameraOn !== false });
      }
      return;
    default:
  }
}

const httpServer = http.createServer((req, res) => {
  res.writeHead(200, { 'Content-Type': 'text/plain' });
  res.end('phonemod server ok\n');
});

const wss = new WebSocketServer({ server: httpServer, maxPayload: MAX_MEDIA_BYTES + 16 });

wss.on('connection', (ws) => {
  const c = {
    ws, uuid: null, name: null, state: 'idle', peer: null, timer: null,
    serverId: crypto.randomBytes(20).toString('hex'),
    alive: true, loggingIn: false, textCount: 0,
  };
  send(c, { type: 'challenge', serverId: c.serverId });

  const loginTimer = setTimeout(() => { if (!c.uuid) ws.close(); }, LOGIN_TIMEOUT_MS);
  const rateTimer = setInterval(() => { c.textCount = 0; }, 1000);
  ws.on('pong', () => { c.alive = true; });

  ws.on('message', async (data, isBinary) => {
    if (isBinary) {
      if (c.state === 'in_call' && c.peer && data.length <= MAX_MEDIA_BYTES && c.peer.ws.readyState === 1) {
        c.peer.ws.send(data, { binary: true });
      }
      return;
    }
    if (++c.textCount > MAX_TEXT_PER_SEC) { ws.close(); return; }

    let msg;
    try { msg = JSON.parse(data.toString()); } catch { return; }
    if (!msg || typeof msg.type !== 'string') return;

    if (msg.type === 'login') {
      if (c.uuid || c.loggingIn) return;
      c.loggingIn = true;
      const name = String(msg.name || '');
      let id = null;
      if (isName(name)) {
        try { id = await verifyWithMojang(name, c.serverId); } catch { id = null; }
        if (!id && ALLOW_UNVERIFIED) {
          let u = normUuid(msg.uuid);
          if (!isUuid(u)) u = crypto.createHash('md5').update('OfflinePlayer:' + name).digest('hex');
          id = { uuid: u, name };
        }
      }
      if (!id) {
        send(c, { type: 'error', message: 'Authentication failed' });
        ws.close();
        return;
      }
      const old = clients.get(id.uuid);
      if (old && old !== c) {
        send(old, { type: 'error', message: 'Logged in from another place' });
        old.ws.close();
      }
      c.uuid = id.uuid;
      c.name = id.name;
      clients.set(c.uuid, c);
      clearTimeout(loginTimer);
      send(c, { type: 'ready', uuid: c.uuid, name: c.name });
      console.log(`+ ${c.name} (${clients.size} online)`);
      return;
    }

    if (!c.uuid) return; // everything else needs a login
    handleControl(c, msg);
  });

  ws.on('close', () => {
    clearTimeout(loginTimer);
    clearInterval(rateTimer);
    if (c.uuid) {
      endCall(c, 'disconnected');
      if (clients.get(c.uuid) === c) clients.delete(c.uuid);
      console.log(`- ${c.name} (${clients.size} online)`);
    }
  });
  ws.on('error', () => {});
});

// Drop dead connections.
setInterval(() => {
  for (const ws of wss.clients) {
    if (ws.isAlive === false) { ws.terminate(); continue; }
  }
  for (const c of clients.values()) {
    if (!c.alive) { c.ws.terminate(); continue; }
    c.alive = false;
    c.ws.ping();
  }
}, 30_000).unref();

httpServer.listen(PORT, () => {
  console.log(`phonemod server listening on :${PORT}${ALLOW_UNVERIFIED ? ' (UNVERIFIED MODE - testing only)' : ''}`);
});

module.exports = { httpServer, wss };
