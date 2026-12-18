// v177 chat additions: the asker rates a solved answer.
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


const ask = async (r, a, send) => { await send(a, { t: 'msg', text: 'how do I flash it?' }); const id = lastMsg(r).id; await send(a, { t: 'solve', id }); return id; };

test('the asker can confirm a solved answer, everyone sees it, and a new joiner gets the rating', async () => {
  const { r, user, send } = room();
  const a = await user('Ann'), b = await user('Ben');
  const id = await ask(r, a, send);
  await send(a, { t: 'srate', id, ok: true });
  assert.deepEqual(b.last('srated'), { t: 'srated', id, ok: true });
  assert.equal(r.sql.exec(`SELECT ok FROM srates WHERE mid=?`, id).toArray()[0].ok, 1);
  const c = await user('Cy');
  const f = c.last('solved');
  assert.ok(f.list.includes(id));
  assert.equal(f.rated[id], 1);
});

test('only the asker can rate, and only a solved question', async () => {
  const { r, user, send } = room();
  const a = await user('Ann'), b = await user('Ben');
  await send(a, { t: 'msg', text: 'unsolved question here' });
  const id = lastMsg(r).id;
  await send(a, { t: 'srate', id, ok: true });
  assert.equal(r.sql.exec(`SELECT COUNT(*) n FROM srates`).toArray()[0].n, 0, 'not solved yet');
  await send(a, { t: 'solve', id });
  await send(b, { t: 'srate', id, ok: true });
  assert.equal(r.sql.exec(`SELECT COUNT(*) n FROM srates`).toArray()[0].n, 0, 'someone else');
});

test('«not solved» re-opens the question and a new mark starts without the old rating', async () => {
  const { r, user, send } = room();
  const a = await user('Ann'), b = await user('Ben');
  const id = await ask(r, a, send);
  await send(a, { t: 'srate', id, ok: false });
  assert.deepEqual(b.out.filter((m) => m.t === 'solved').pop(), { t: 'solved', id, on: false });
  assert.equal(r.sql.exec(`SELECT ok FROM srates WHERE mid=?`, id).toArray()[0].ok, 0);
  await send(a, { t: 'solve', id });
  assert.equal(r.sql.exec(`SELECT COUNT(*) n FROM srates WHERE mid=?`, id).toArray()[0].n, 0);
});
