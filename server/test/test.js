'use strict';
// End-to-end test: two fake clients call each other, exchange media, hang up. Run with ALLOW_UNVERIFIED=1.
process.env.ALLOW_UNVERIFIED = '1';
process.env.PORT = process.env.PORT || '18080';
const assert = require('assert');
const WebSocket = require('ws');
const { httpServer, wss } = require('../server.js');

function client(name) {
  const ws = new WebSocket(`ws://localhost:${process.env.PORT}`);
  const inbox = [];
  const waiters = [];
  const c = { ws, inbox, name };
  ws.on('message', (d, bin) => {
    const m = bin ? { binary: d } : JSON.parse(d.toString());
    const i = waiters.findIndex((w) => w.pred(m));
    if (i >= 0) waiters.splice(i, 1)[0].res(m); else inbox.push(m);
  });
  c.next = (pred) => new Promise((res, rej) => {
    const i = inbox.findIndex(pred);
    if (i >= 0) return res(inbox.splice(i, 1)[0]);
    const t = setTimeout(() => rej(new Error(`${name}: timeout`)), 3000);
    waiters.push({ pred, res: (m) => { clearTimeout(t); res(m); } });
  });
  c.send = (o) => ws.send(JSON.stringify(o));
  c.open = new Promise((r) => ws.on('open', r));
  return c;
}
const type = (t) => (m) => m.type === t;

(async () => {
  const a = client('Alice'), b = client('Bobby');
  await Promise.all([a.open, b.open]);
  await a.next(type('challenge')); await b.next(type('challenge'));
  a.send({ type: 'login', name: 'Alice', uuid: '11111111-1111-1111-1111-111111111111' });
  b.send({ type: 'login', name: 'Bobby', uuid: '22222222-2222-2222-2222-222222222222' });
  const ra = await a.next(type('ready'));
  await b.next(type('ready'));
  assert.strictEqual(ra.uuid, '11111111111111111111111111111111');

  // call + accept
  a.send({ type: 'call', to: '22222222-2222-2222-2222-222222222222' });
  await a.next(type('ringing'));
  const inc = await b.next(type('incoming'));
  assert.strictEqual(inc.name, 'Alice');
  b.send({ type: 'accept' });
  await a.next(type('connected')); await b.next(type('connected'));

  // media relay + state
  a.ws.send(Buffer.from([1, 9, 9, 9]), { binary: true });
  const media = await b.next((m) => m.binary);
  assert.deepStrictEqual([...media.binary], [1, 9, 9, 9]);
  b.send({ type: 'state', muted: true, cameraOn: false });
  const ps = await a.next(type('peer_state'));
  assert.strictEqual(ps.muted, true); assert.strictEqual(ps.cameraOn, false);

  // busy
  const c3 = client('Carol'); await c3.open; await c3.next(type('challenge'));
  c3.send({ type: 'login', name: 'Carol', uuid: '33333333-3333-3333-3333-333333333333' });
  await c3.next(type('ready'));
  c3.send({ type: 'call', to: '22222222-2222-2222-2222-222222222222' });
  assert.strictEqual((await c3.next(type('unavailable'))).reason, 'busy');

  // hangup
  a.send({ type: 'hangup' });
  assert.strictEqual((await b.next(type('ended'))).reason, 'hangup');

  // decline
  a.send({ type: 'call', to: '22222222-2222-2222-2222-222222222222' });
  await b.next(type('incoming'));
  b.send({ type: 'decline' });
  assert.strictEqual((await a.next(type('ended'))).reason, 'declined');

  // cancel while ringing, then disconnect mid-call
  a.send({ type: 'call', to: '22222222-2222-2222-2222-222222222222' });
  await b.next(type('incoming'));
  a.send({ type: 'hangup' });
  assert.strictEqual((await b.next(type('ended'))).reason, 'cancelled');
  a.send({ type: 'call', to: '22222222-2222-2222-2222-222222222222' });
  await b.next(type('incoming')); b.send({ type: 'accept' });
  await a.next(type('connected'));
  b.ws.close();
  assert.strictEqual((await a.next(type('ended'))).reason, 'disconnected');

  // offline
  a.send({ type: 'call', to: '22222222-2222-2222-2222-222222222222' });
  assert.strictEqual((await a.next(type('unavailable'))).reason, 'offline');

  console.log('ALL SERVER TESTS PASSED');
  process.exit(0);
})().catch((e) => { console.error('TEST FAILED:', e); process.exit(1); });
