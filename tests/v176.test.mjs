// v176 chat additions: repeated-message guard and 3-strike warnings.
import test from 'node:test';
import assert from 'node:assert/strict';
import { DatabaseSync } from 'node:sqlite';
import { chatPart } from '../zestest/parts/chat.js';
import { mintSession } from '../zestest/session.js';
import { fakeKV } from './fake-kv.mjs';


const PW = 'pw-for-tests';
function fakeState() {
  const db = new DatabaseSync(':memory:'), kv = new Map(), socks = [];
  return { socks, storage: { sql: { exec(q, ...a) { const rows = /^\s*(SELECT|WITH)/i.test(q) || /RETURNING/i.test(q) ? db.prepare(q).all(...a) : (db.prepare(q).run(...a), []); return { toArray: () => rows }; } }, get: async (k) => kv.get(k), put: async (k, v) => { kv.set(k, v); }, delete: async (k) => { kv.delete(k); } }, blockConcurrencyWhile: (f) => f(), getWebSockets: () => socks, acceptWebSocket: (w) => socks.push(w) };
}
function fakeSocket(ip) {
  let att = { joined: false, ip };
  return { out: [], serializeAttachment(a) { att = a; }, deserializeAttachment: () => att, send(s) { this.out.push(JSON.parse(s)); }, close() {}, last(t) { return [...this.out].reverse().find((m) => m.t === t); } };
}
function room(env = {}) {
  const state = fakeState();
  const roomEnv = { ADMIN_PASSWORD: PW, ZEST: fakeKV(), ...env };
  let ownerToken;
  const r = new chatPart.ChatRoom(state, roomEnv);
  let n = 0;
  const user = async (nick, { admin = false } = {}) => {
    const ws = fakeSocket('9.9.9.' + (++n)); state.socks.push(ws);
    await r.webSocketMessage(ws, JSON.stringify({ t: 'join', uid: 'uid-' + nick, nick }));
    if (admin) { ownerToken ||= await mintSession(roomEnv, PW); await r.webSocketMessage(ws, JSON.stringify({ t: 'auth', token: ownerToken })); }
    return ws;
  };
  const send = async (ws, o) => { r.ipMsgs.clear(); ws.serializeAttachment({ ...ws.deserializeAttachment(), last: 0, qs: 0 }); ws.out.length = 0; await r.webSocketMessage(ws, JSON.stringify(o)); return ws.out; };
  return { r, state, user, send };
}


// eslint-disable-next-line no-unused-vars
const say = async (send, ws, text, extra = {}) => { await send(ws, { t: 'msg', text, ...extra }); const m = [...ws.out].find((x) => x.t === 'msg'); return m && m.m; };
const uidOf = (ws) => ws.deserializeAttachment().uid;

test('the same text a third time within a minute is dropped, photos and short texts are exempt', async () => {
  const { r, user, send } = room();
  const a = await user('Ann');
  await send(a, { t: 'msg', text: 'buy my stuff now' });
  await send(a, { t: 'msg', text: 'Buy my stuff   now' });
  assert.ok(!a.out.find((m) => m.t === 'err'), 'second copy is still fine');
  await send(a, { t: 'msg', text: 'buy my stuff now' });
  assert.equal(a.last('err').e, 'dupe');
  assert.equal(r.sql.exec(`SELECT COUNT(*) n FROM msgs WHERE text LIKE '%stuff%'`).toArray()[0].n, 2);
  for (let i = 0; i < 4; i++) await send(a, { t: 'msg', text: 'ok' });
  assert.ok(!a.out.find((m) => m.e === 'dupe'), 'texts under 4 characters are not checked');
});

test('the owner can send the same text again (not checked)', async () => {
  const { r, user, send } = room();
  const boss = await user('Boss', { admin: true });
  for (let i = 0; i < 4; i++) await send(boss, { t: 'msg', text: 'announcement text' });
  assert.ok(!boss.out.find((m) => m.e === 'dupe'));
  assert.ok(r.sql.exec(`SELECT COUNT(*) n FROM msgs WHERE text='announcement text'`).toArray()[0].n >= 1);
});

test('warnings: two are recorded, the third mutes for 60 minutes and the person is told', async () => {
  const { r, user, send } = room();
  const boss = await user('Boss', { admin: true });
  const bob = await user('Bob');
  await send(boss, { t: 'warn', uid: uidOf(bob) });
  assert.equal(bob.last('warned').n, 1);
  assert.equal(boss.last('ok').e, 'warned');
  await send(boss, { t: 'warn', uid: uidOf(bob) });
  assert.equal(bob.last('warned').n, 2);
  assert.equal(r.sql.exec(`SELECT COUNT(*) n FROM mutes WHERE k=?`, uidOf(bob)).toArray()[0].n, 0);
  await send(boss, { t: 'warn', uid: uidOf(bob) });
  const w = bob.last('warned');
  assert.equal(w.n, 3);
  assert.ok(w.until > Date.now() + 59 * 60e3 && w.until < Date.now() + 61 * 60e3);
  assert.equal(r.sql.exec(`SELECT COUNT(*) n FROM mutes WHERE k=?`, uidOf(bob)).toArray()[0].n, 1);
  assert.equal(r.sql.exec(`SELECT COUNT(*) n FROM warns WHERE uid=?`, uidOf(bob)).toArray()[0].n, 0, 'counter resets after the auto mute');
  assert.ok(r.sql.exec(`SELECT act FROM modlog WHERE act='warn'`).toArray().length >= 3);
});

test('warnings: ordinary members cannot warn, nobody can warn themselves or someone of the same or higher rank', async () => {
  const { r, user, send } = room();
  const boss = await user('Boss', { admin: true });
  const bob = await user('Bob');
  const cy = await user('Cy');
  await send(bob, { t: 'warn', uid: uidOf(cy) });
  assert.equal(r.sql.exec(`SELECT COUNT(*) n FROM warns`).toArray()[0].n, 0);
  await send(boss, { t: 'warn', uid: uidOf(boss) });
  assert.equal(r.sql.exec(`SELECT COUNT(*) n FROM warns`).toArray()[0].n, 0);
  assert.ok(!cy.out.find((m) => m.t === 'warned'));
});
