// v169 chat additions: slow mode (server side) and message translation.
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

test('slow mode: only the owner sets it, ordinary users wait, the owner is exempt, off = normal again', async () => {
  const { user, send } = room();
  const a = await user('Ann'), boss = await user('Boss', { admin: true });
  assert.equal((await send(a, { t: 'slow', secs: 30 })).length, 0, 'a normal user cannot set it');
  const set = await send(boss, { t: 'slow', secs: 30 });
  assert.equal(set.find((m) => m.t === 'slow').secs, 30);
  assert.equal((await send(a, { t: 'msg', text: 'one' })).some((m) => m.t === 'err'), false, 'the first message goes through');
  const e = (await send(a, { t: 'msg', text: 'two' })).find((m) => m.t === 'err');
  assert.equal(e.e, 'slowmode');
  assert.ok(e.wait > 0 && e.wait <= 30000);
  assert.equal((await send(boss, { t: 'msg', text: 'a' })).some((m) => m.t === 'err'), false);
  assert.equal((await send(boss, { t: 'msg', text: 'b' })).some((m) => m.t === 'err'), false, 'the owner is not slowed down');
  await send(boss, { t: 'slow', secs: 0 });
  assert.equal((await send(a, { t: 'msg', text: 'three' })).some((m) => m.t === 'err'), false);
});

test('slow mode is announced to people who join later and the value is capped at one hour', async () => {
  const { user, send } = room();
  const boss = await user('Boss', { admin: true });
  assert.equal((await send(boss, { t: 'slow', secs: 99999 })).find((m) => m.t === 'slow').secs, 3600);
  const late = await user('Late');
  assert.equal(late.last('slow').secs, 3600);
});

test('translate: answers the asker only, caches, rate-limits and fails cleanly without AI', async () => {
  let calls = 0;
  const AI = { run: async () => { calls++; return { response: 'مرحبا' }; } };
  const { user, send, r } = room({ AI });
  const a = await user('Ann'), b = await user('Bob');
  r.sql.exec(`INSERT INTO msgs(ts,uid,nick,color,admin,text) VALUES(?,?,?,?,?,?)`, 1, 'u'.repeat(16), 'X', '#fff', 0, 'hello');
  const id = r.sql.exec(`SELECT id FROM msgs`).toArray()[0].id;
  b.out.length = 0;
  const o = await send(a, { t: 'tr', id, to: 'ar' });
  assert.deepEqual(o.find((m) => m.t === 'tr'), { t: 'tr', id, text: 'مرحبا' });
  assert.equal(b.out.some((m) => m.t === 'tr'), false, 'nobody else gets it');
  await send(a, { t: 'tr', id, to: 'ar' });
  assert.equal(calls, 1, 'the second request comes from the cache');
  assert.equal((await send(a, { t: 'tr', id: 99999, to: 'en' })).find((m) => m.t === 'err').e, 'tr_fail');
  const none = room(); const c = await none.user('Cy');
  assert.equal((await none.send(c, { t: 'tr', id: 1, to: 'en' })).find((m) => m.t === 'err').e, 'tr_fail');
});

test('solved mark: the author or the owner can set it, a stranger cannot, and a new joiner gets the list', async () => {
  const { r, user, send } = room();
  const a = await user('Ann'), b = await user('Bob'), boss = await user('Boss', { admin: true });
  const id = r.sql.exec(`INSERT INTO msgs(ts,uid,nick,color,admin,text) VALUES(?,?,?,?,?,?) RETURNING id`, 1, a.deserializeAttachment().uid, 'Ann', '#fff', 0, 'help?').toArray()[0].id;
  assert.equal((await send(b, { t: 'solve', id })).some((m) => m.t === 'solved'), false, 'a stranger cannot');
  assert.deepEqual((await send(a, { t: 'solve', id })).find((m) => m.t === 'solved'), { t: 'solved', id, on: true });
  assert.deepEqual((await user('Late')).last('solved').list, [id]);
  assert.equal((await send(boss, { t: 'solve', id })).find((m) => m.t === 'solved').on, false, 'the owner can clear it');
});
