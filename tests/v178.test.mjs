// v178 chat additions: @admins pings the staff.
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
const lastMsg = (r) => r.sql.exec(`SELECT * FROM msgs ORDER BY id DESC LIMIT 1`).toArray()[0];



const mentioned = (ws) => ws.out.some((m) => m.t === 'mention');

test('@admins pings the online owner, not ordinary members, and the sender gets no ping', async () => {
  const { r, user, send } = room();
  const boss = await user('Boss', { admin: true });
  const a = await user('Ann'), b = await user('Ben');
  boss.out.length = 0; b.out.length = 0;
  await send(a, { t: 'msg', text: 'help @admins my phone is stuck' });
  assert.ok(mentioned(boss));
  assert.ok(!mentioned(b));
  assert.ok(!mentioned(a));
  assert.equal(boss.out.find((m) => m.t === 'mention').id, lastMsg(r).id);
});

test('@المشرفين works too, and the same person can ping only once every 5 minutes', async () => {
  const { user, send } = room();
  const boss = await user('Boss', { admin: true });
  const a = await user('Ann');
  boss.out.length = 0;
  await send(a, { t: 'msg', text: 'مشكلة عاجلة @المشرفين' });
  assert.ok(mentioned(boss));
  boss.out.length = 0;
  await send(a, { t: 'msg', text: 'تاني @admins لو سمحتوا' });
  assert.ok(boss.out.some((m) => m.t === 'msg'), 'the message itself is still posted');
  assert.ok(!mentioned(boss), 'but no second ping within 5 minutes');
});

test('a word that only starts with the tag does not ping', async () => {
  const { user, send } = room();
  const boss = await user('Boss', { admin: true });
  const a = await user('Ann');
  boss.out.length = 0;
  await send(a, { t: 'msg', text: 'email me at x@adminsite.com or @adminsfoo' });
  assert.ok(!mentioned(boss));
});
