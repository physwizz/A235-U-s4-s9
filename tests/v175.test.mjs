// v175 chat additions (batch 1): /version, auto-reply, helper badge, weekly top solvers, block, hidden last seen, no admin look-alikes.
import test from 'node:test';
import assert from 'node:assert/strict';
import { DatabaseSync } from 'node:sqlite';
import { chatPart } from '../zestest/parts/chat.js';
import { mintSession } from '../zestest/session.js';
import { fakeKV } from './fake-kv.mjs';

import { VERSION } from '../zestest/version.js';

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

test('/version answers with the build number, its date and the download link', async () => {
  const { r, user, send } = room({ SITE_URL: 'https://zest.example' });
  const a = await user('Ann');
  await send(a, { t: 'msg', text: '/version' });
  const m = lastMsg(r);
  assert.equal(m.nick, 'ZestBot');
  assert.match(m.text, new RegExp('v' + VERSION + ' \\(\\d{4}-\\d\\d-\\d\\d\\)'));
  assert.match(m.text, /\/download\.html/);
});

test('auto-reply: «where is the download» gets the link once, then the bot waits', async () => {
  const { r, user, send } = room({ SITE_URL: 'https://zest.example' });
  const a = await user('Ann');
  await send(a, { t: 'msg', text: 'فين التحميل؟' });
  assert.equal(lastMsg(r).nick, 'ZestBot');
  assert.match(lastMsg(r).text, /download\.html/);
  const n = r.sql.exec(`SELECT COUNT(*) c FROM msgs`).toArray()[0].c;
  r.botLast = 0;
  await send(a, { t: 'msg', text: 'where can I download it' });
  assert.equal(r.sql.exec(`SELECT COUNT(*) c FROM msgs`).toArray()[0].c, n + 1, 'only the user message: the bot keeps quiet inside the gap');
});

test('auto-reply: device question gets the supported-phones link, small talk gets nothing', async () => {
  const { r, user, send } = room({ SITE_URL: 'https://zest.example' });
  const a = await user('Ann');
  await send(a, { t: 'msg', text: 'صباح الخير يا جماعة' });
  assert.equal(lastMsg(r).nick, 'Ann');
  await send(a, { t: 'msg', text: 'ينفع على جهازي A23؟' });
  assert.equal(lastMsg(r).nick, 'ZestBot');
  assert.match(lastMsg(r).text, /supported\.html/);
});

test('helper badge: only the owner gives it (by name or card), it shows on messages and in the member list, and it can be taken back', async () => {
  const { r, user, send } = room();
  const a = await user('Ann'), b = await user('Bob'), boss = await user('Boss', { admin: true });
  await send(a, { t: 'msg', text: 'hi' }); await send(b, { t: 'msg', text: 'hello' });
  await send(a, { t: 'sethelper', nick: 'Bob', on: true });
  assert.equal(r.isHelper(r.sql.exec(`SELECT uid FROM profiles WHERE nick='Bob'`).toArray()[0].uid), false, 'a normal user cannot');
  await send(boss, { t: 'sethelper', nick: 'bob', on: true });
  assert.equal(a.last('helper').on, true, 'everyone is told');
  await send(b, { t: 'msg', text: 'again' });
  assert.equal(b.last('msg').m.helper, true);
  const mem = (await send(a, { t: 'members', offset: 0, q: '' })).find((m) => m.t === 'members').list.find((x) => x.nick === 'Bob');
  assert.equal(mem.helper, true);
  await send(boss, { t: 'sethelper', uid: mem.uid, on: false });
  assert.equal(r.profile(mem.uid).helper, false);
  assert.match((await send(boss, { t: 'sethelper', nick: 'Nobody', on: true })).find((m) => m.t === 'note').text, /No member/);
});

test('weekly top solvers: the person who answered gets the point, taking the mark back removes it', async () => {
  const { r, user, send } = room();
  const ann = await user('Ann'), bob = await user('Bob'), cy = await user('Cy');
  await send(ann, { t: 'msg', text: 'how do I install?' });
  const q = lastMsg(r).id;
  await send(bob, { t: 'msg', text: 'open install.html', reply: q });
  await send(cy, { t: 'msg', text: 'same here' });
  await send(ann, { t: 'solve', id: q });
  ann.serializeAttachment({ ...ann.deserializeAttachment(), tp: 0 });
  let top = (await send(ann, { t: 'top' })).find((m) => m.t === 'top');
  assert.deepEqual(top.week.map((x) => [x.nick, x.n]), [['Bob', 1]]);
  await send(ann, { t: 'solve', id: q }); // clear the mark
  ann.serializeAttachment({ ...ann.deserializeAttachment(), tp: 0 });
  top = (await send(ann, { t: 'top' })).find((m) => m.t === 'top');
  assert.deepEqual(top.week, []);
  assert.ok(Array.isArray(top.list), 'the old most-active list is still there');
});

test('weekly top solvers: nothing counts for a question nobody answered, or older than 7 days', async () => {
  const { r, user, send } = room();
  const ann = await user('Ann'), bob = await user('Bob');
  await send(ann, { t: 'msg', text: 'anyone?' });
  const q = lastMsg(r).id;
  await send(ann, { t: 'solve', id: q });
  assert.equal(r.sql.exec(`SELECT COUNT(*) c FROM solves`).toArray()[0].c, 0, 'no replier, no point');
  await send(bob, { t: 'msg', text: 'yes', reply: q });
  await send(ann, { t: 'solve', id: q }); await send(ann, { t: 'solve', id: q }); await send(ann, { t: 'solve', id: q });
  r.sql.exec(`UPDATE solves SET ts=ts-?`, 8 * 24 * 3600e3);
  ann.serializeAttachment({ ...ann.deserializeAttachment(), tp: 0 });
  assert.deepEqual((await send(ann, { t: 'top' })).find((m) => m.t === 'top').week, []);
});

test('block: the blocked person gets «not available» for the page, the card and the photo list; unblock brings it back', async () => {
  const { r, user, send } = room();
  const ann = await user('Ann'), bob = await user('Bob');
  await send(ann, { t: 'msg', text: 'hi' }); await send(bob, { t: 'msg', text: 'hi' });
  const annId = r.sql.exec(`SELECT uid FROM profiles WHERE nick='Ann'`).toArray()[0].uid;
  await send(ann, { t: 'profile', nick: 'Ann', bio: 'my secret bio' });
  assert.equal((await send(bob, { t: 'ppage', uid: annId })).find((m) => m.t === 'ppage').p.bio, 'my secret bio');
  const bl = (await send(ann, { t: 'block', uid: r.sql.exec(`SELECT uid FROM profiles WHERE nick='Bob'`).toArray()[0].uid, on: true })).find((m) => m.t === 'blocks');
  assert.equal(bl.list.length, 1);
  bob.serializeAttachment({ ...bob.deserializeAttachment(), pp: 0 });
  const pg = (await send(bob, { t: 'ppage', uid: annId })).find((m) => m.t === 'ppage');
  assert.equal(pg.na, true); assert.equal(pg.p.bio, ''); assert.deepEqual(pg.posts, []);
  assert.equal((await send(bob, { t: 'who', uid: annId })).find((m) => m.t === 'prof').p.na, true);
  assert.equal((await send(bob, { t: 'whos', uids: [annId] })).find((m) => m.t === 'profs').list[0].na, true);
  await send(ann, { t: 'profile', nick: 'Ann', bio: 'new bio' });
  assert.equal(bob.last('prof').p.bio, '', 'a profile change is not pushed to the blocked person');
  await send(ann, { t: 'block', uid: pg.p.uid === annId ? r.sql.exec(`SELECT uid FROM profiles WHERE nick='Bob'`).toArray()[0].uid : '', on: false });
  bob.serializeAttachment({ ...bob.deserializeAttachment(), pp: 0 });
  assert.equal((await send(bob, { t: 'ppage', uid: annId })).find((m) => m.t === 'ppage').p.bio, 'new bio');
});

test('block: you cannot block yourself or the bot, and the list is capped', async () => {
  const { r, user, send } = room();
  const ann = await user('Ann'); await send(ann, { t: 'msg', text: 'hi' });
  const me = r.sql.exec(`SELECT uid FROM profiles WHERE nick='Ann'`).toArray()[0].uid;
  await send(ann, { t: 'block', uid: me, on: true }); await send(ann, { t: 'block', uid: 'zestbot000000000', on: true });
  assert.equal(r.sql.exec(`SELECT COUNT(*) c FROM blocks`).toArray()[0].c, 0);
  for (let i = 0; i < 100; i++) { r.bucket = new WeakMap(); await send(ann, { t: 'block', uid: 'x'.repeat(8) + String(i).padStart(8, '0'), on: true }); }
  r.bucket = new WeakMap();
  const e = (await send(ann, { t: 'block', uid: 'y'.repeat(16), on: true })).find((m) => m.t === 'err');
  assert.equal(e.e, 'block_full');
});

test('hidden last seen: the server never sends the time (page or member list), the owner still sees their own setting', async () => {
  const { r, state, user, send } = room();
  const ann = await user('Ann'), bob = await user('Bob');
  await send(ann, { t: 'msg', text: 'hi' }); await send(bob, { t: 'msg', text: 'hi' });
  const annId = r.sql.exec(`SELECT uid FROM profiles WHERE nick='Ann'`).toArray()[0].uid;
  await send(ann, { t: 'pinfo', uname: '', phone: '', bday: '', sp: false, sb: false, hs: true });
  state.socks.splice(state.socks.indexOf(ann), 1); // Ann goes offline
  const pg = (await send(bob, { t: 'ppage', uid: annId })).find((m) => m.t === 'ppage');
  assert.equal(pg.seen, 0); assert.equal(pg.hs, true);
  const row = (await send(bob, { t: 'members', offset: 0, q: '' })).find((m) => m.t === 'members').list.find((x) => x.nick === 'Ann');
  assert.equal(row.seen, 0); assert.equal(row.hs, true);
  state.socks.push(ann); ann.serializeAttachment({ ...ann.deserializeAttachment(), pp: 0 });
  const mine = (await send(ann, { t: 'ppage', uid: annId })).find((m) => m.t === 'ppage');
  assert.equal(mine.info.hs, true); assert.ok(mine.seen > 0, 'the owner sees their own');
  ann.serializeAttachment({ ...ann.deserializeAttachment(), pi: 0 });
  await send(ann, { t: 'pinfo', uname: '', phone: '', bday: '', sp: false, sb: false, hs: false });
  bob.serializeAttachment({ ...bob.deserializeAttachment(), pp: 0 });
  assert.ok((await send(bob, { t: 'ppage', uid: annId })).find((m) => m.t === 'ppage').seen > 0, 'switched off: the time is back');
});

test('no admin look-alikes: same name, a typo, or a Cyrillic letter is refused; unrelated names and the staff member themselves are fine', async () => {
  const { user, send } = room();
  const boss = await user('Boss', { admin: true });
  await send(boss, { t: 'msg', text: 'welcome' }); // the owner now has a profile row
  for (const fake of ['BOSS', 'B0ss', 'bоss', 'b o s s', 'Bo55', 'BOSS_']) { // Cyrillic о in the third one
    const w = await user(fake);
    assert.equal((w.out.find((m) => m.t === 'err') || {}).e, 'impersonate', fake + ' must be refused');
  }
  const ok = await user('Bobby'); assert.equal(ok.out.some((m) => m.t === 'err'), false);
  const again = await user('Boss', { admin: true }); // the owner reconnecting is not "someone else"
  assert.equal(again.out.some((m) => m.t === 'err'), false);
});

test('no admin look-alikes: the same check covers moderators, profile renames and usernames', async () => {
  const { r, user, send } = room();
  const boss = await user('Boss', { admin: true }), mod = await user('Maestro'), x = await user('Xavier');
  await send(mod, { t: 'msg', text: 'hi' }); await send(x, { t: 'msg', text: 'hi' });
  const modId = r.sql.exec(`SELECT uid FROM profiles WHERE nick='Maestro'`).toArray()[0].uid;
  await send(boss, { t: 'setmod', uid: modId, on: true });
  assert.equal((await send(x, { t: 'profile', nick: 'Maestr0', bio: '' })).find((m) => m.t === 'err').e, 'impersonate');
  assert.equal((await send(x, { t: 'profile', nick: 'Xavier2', bio: '' })).some((m) => m.t === 'err'), false);
  await send(mod, { t: 'pinfo', uname: 'maestro_official', phone: '', bday: '', sp: false, sb: false, hs: false });
  assert.equal((await send(x, { t: 'pinfo', uname: 'maestro_officia1', phone: '', bday: '', sp: false, sb: false, hs: false })).find((m) => m.t === 'err').e, 'impersonate');
  assert.equal((await send(mod, { t: 'profile', nick: 'Maestro', bio: 'still me' })).some((m) => m.t === 'err'), false, 'a moderator keeps their own name');
});
