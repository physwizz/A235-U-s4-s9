// Chat room features (v126): older messages, search, pinned message, rules-independent server limits (lock, mute, word/link filter),
// reports, mentions and the optional Telegram bridge. The Durable Object runs against node:sqlite and fake sockets.
import test from 'node:test';
import assert from 'node:assert/strict';
import { DatabaseSync } from 'node:sqlite';
import { chatPart } from '../zestest/parts/chat.js';
import { mintSession, revokeSession } from '../zestest/session.js';
import { fakeKV } from './fake-kv.mjs';

const PW = 'pw-for-tests';
function fakeState() {
  const db = new DatabaseSync(':memory:'), kv = new Map(), socks = [];
  return {
    socks,
    storage: {
      sql: { exec(q, ...a) { const rows = /^\s*(SELECT|WITH)/i.test(q) || /RETURNING/i.test(q) ? db.prepare(q).all(...a) : (db.prepare(q).run(...a), []); return { toArray: () => rows }; } },
      get: async (k) => kv.get(k), put: async (k, v) => { kv.set(k, v); }, delete: async (k) => { kv.delete(k); },
    },
    blockConcurrencyWhile: (f) => f(),
    getWebSockets: () => socks,
    acceptWebSocket: (w) => socks.push(w),
  };
}
function fakeSocket(ip = '1.1.1.1') {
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
    const ws = fakeSocket('9.9.9.' + (++n));
    state.socks.push(ws);
    await r.webSocketMessage(ws, JSON.stringify({ t: 'join', uid: 'uid-' + nick, nick }));
    if (admin) { ownerToken ||= await mintSession(roomEnv, PW); await r.webSocketMessage(ws, JSON.stringify({ t: 'auth', token: ownerToken })); }
    return ws;
  };
  const send = async (ws, o) => { r.ipMsgs.clear(); ws.serializeAttachment({ ...ws.deserializeAttachment(), last: 0, qs: 0 }); ws.out.length = 0; await r.webSocketMessage(ws, JSON.stringify(o)); return ws.out; };
  const say = (ws, text, extra = {}) => send(ws, { t: 'msg', text, ...extra });
  return { r, state, user, send, say };
}

test('older messages: 80 shown first, then 40 at a time, and "more" turns false at the end', async () => {
  const { r, user, send } = room();
  for (let i = 1; i <= 130; i++) r.sql.exec(`INSERT INTO msgs(ts,uid,nick,color,admin,text) VALUES(?,?,?,?,?,?)`, i, 'u'.repeat(16), 'Old', '#fff', 0, 'm' + i);
  const a = await user('Ann');
  const h = a.last('hist');
  assert.equal(h.msgs.length, 80);
  assert.equal(h.more, true);
  const o1 = (await send(a, { t: 'older', before: h.msgs[0].id })).find((m) => m.t === 'older');
  assert.equal(o1.msgs.length, 40);
  assert.equal(o1.msgs[39].id, h.msgs[0].id - 1, 'continues right before the oldest shown');
  assert.equal(o1.more, true);
  const o2 = (await send(a, { t: 'older', before: o1.msgs[0].id })).find((m) => m.t === 'older');
  assert.equal(o2.msgs.length, 10);
  assert.equal(o2.more, false);
});

test('search finds text in all stored messages and escapes % and _', async () => {
  const { user, say, send } = room();
  const a = await user('Ann');
  await say(a, 'the quick brown fox');
  await say(a, '100% sure');
  assert.equal((await send(a, { t: 'search', q: 'brown' })).find((m) => m.t === 'found').msgs.length, 1);
  assert.equal((await send(a, { t: 'search', q: '100%' })).find((m) => m.t === 'found').msgs.length, 1);
  assert.equal((await send(a, { t: 'search', q: '%%' })).find((m) => m.t === 'found').msgs.length, 0, '% is not a wildcard');
  assert.deepEqual(await send(a, { t: 'search', q: 'x' }), [], 'one letter is ignored');
});

test('chat moderation refuses the legacy raw admin password and requires an owner session token', async () => {
  const { user, send } = room();
  const a = await user('Boss');
  await send(a, { t: 'auth', pw: PW });
  assert.equal(a.last('auth').ok, false, 'raw ADMIN_PASSWORD is no longer accepted over WebSocket');
  assert.deepEqual(await send(a, { t: 'lock', mins: 1 }), [], 'a raw password cannot grant moderation rights');
});

test('pinned message: only the owner can pin, everyone who joins sees it, unpin clears it', async () => {
  const { user, say, send } = room();
  const owner = await user('Boss', { admin: true }), a = await user('Ann');
  const out = await say(a, 'hello all');
  const id = out.find((m) => m.t === 'msg').m.id;
  assert.deepEqual(await send(a, { t: 'pin', id }), [], 'a normal user cannot pin');
  await send(owner, { t: 'pin', id });
  assert.equal(a.last('pin').p.text, 'hello all');
  const late = await user('Cy');
  assert.equal(late.last('hist').pin.text, 'hello all');
  await send(owner, { t: 'unpin' });
  assert.equal(a.last('pin').p, null);
});

test('lock: normal users are stopped, the owner can still write, and it ends on time', async () => {
  const { r, user, say, send } = room();
  const owner = await user('Boss', { admin: true }), a = await user('Ann');
  await send(owner, { t: 'lock', mins: 30 });
  assert.ok(a.last('lock').until > Date.now());
  assert.equal((await say(a, 'hi')).find((m) => m.t === 'err').e, 'locked');
  assert.ok((await say(owner, 'still here')).some((m) => m.t === 'msg'));
  await r.state.storage.put('lockUntil', Date.now() - 1);
  assert.ok((await say(a, 'back')).some((m) => m.t === 'msg'));
  assert.deepEqual(await send(a, { t: 'lock', mins: 5 }), [], 'only the owner can lock');
});

test('mute: temporary, per person, and the owner can undo it', async () => {
  const { user, say, send } = room();
  const owner = await user('Boss', { admin: true }), a = await user('Ann'), b = await user('Bob');
  const aid = a.last('hist').me.uid;
  await send(owner, { t: 'mute', uid: aid, mins: 10 });
  assert.ok(a.last('muted').until > Date.now());
  assert.equal((await say(a, 'hi')).find((m) => m.t === 'err').e, 'muted');
  assert.ok((await say(b, 'hi')).some((m) => m.t === 'msg'), 'others are not affected');
  await send(owner, { t: 'mute', uid: aid, mins: 0 });
  assert.ok((await say(a, 'hi again')).some((m) => m.t === 'msg'));
  assert.deepEqual(await send(b, { t: 'mute', uid: aid, mins: 10 }), [], 'only the owner can mute');
});

test('filter: blocked words (also disguised) and links, set by the owner; the owner is never filtered', async () => {
  const { user, say, send } = room();
  const owner = await user('Boss', { admin: true }), a = await user('Ann');
  await send(owner, { t: 'filter', op: 'add', v: 'Free Money' });
  assert.equal((await say(a, 'get fRee   moneY now')).find((m) => m.t === 'err').e, 'filtered');
  assert.equal((await say(a, 'ｆｒｅｅ ｍｏｎｅｙ')).find((m) => m.t === 'err').e, 'filtered', 'full-width letters');
  assert.ok((await say(a, 'free ideas, money talks')).some((m) => m.t === 'msg'), 'the words must appear together');
  assert.equal((await say(a, 'see example.com')).find((m) => m.t === 'err').e, 'nolinks', 'links are blocked by default');
  await send(owner, { t: 'filter', op: 'links', on: true });
  assert.ok((await say(a, 'see example.com')).some((m) => m.t === 'msg'), 'links allowed when the owner turns them on');
  await send(owner, { t: 'filter', op: 'links', on: false });
  assert.equal((await say(a, 'see example.com')).find((m) => m.t === 'err').e, 'nolinks');
  assert.equal((await say(a, 'https://x.test/a')).find((m) => m.t === 'err').e, 'nolinks');
  assert.ok((await say(owner, 'free money https://ok.test')).some((m) => m.t === 'msg'));
  const f = (await send(owner, { t: 'filter', op: 'list' })).find((m) => m.t === 'filter');
  assert.deepEqual(f.words, ['free money']);
  assert.equal(f.links, false);
  await send(owner, { t: 'filter', op: 'rm', v: 'free money' });
  assert.ok((await say(a, 'free money')).some((m) => m.t === 'msg'));
});

test('reports: one per person per message, counted for the owner, not stored as suggestions', async () => {
  const { user, say, send } = room();
  const owner = await user('Boss', { admin: true }), a = await user('Ann'), b = await user('Bob'), c = await user('Cy');
  const id = (await say(a, 'rude words')).find((m) => m.t === 'msg').m.id;
  assert.deepEqual(await send(a, { t: 'report', id }), [], 'you cannot report yourself');
  assert.ok((await send(b, { t: 'report', id })).some((m) => m.t === 'reported'));
  await send(b, { t: 'report', id });
  await send(c, { t: 'report', id });
  assert.equal(owner.last('reports').n, 1, 'counts reported messages');
  const list = (await send(owner, { t: 'reports' })).find((m) => m.t === 'reports').list;
  assert.equal(list[0].c, 2, 'Bob twice counts once');
  assert.deepEqual(await send(b, { t: 'reports' }), [], 'normal users cannot read the list');
  await send(owner, { t: 'rdel', mid: id });
  assert.equal(owner.last('reports').n, 0);
});

test('mentions: the person named, or replied to, gets a ping; nobody else', async () => {
  const { user, say } = room();
  const a = await user('Ann'), b = await user('Bob Ray'), c = await user('Cy');
  const m1 = (await say(a, 'hello @Bob Ray, how are you?')).find((m) => m.t === 'msg').m;
  assert.equal(b.last('mention').id, m1.id);
  assert.equal(c.last('mention'), undefined);
  assert.equal(a.last('mention'), undefined, 'the sender is not pinged');
  c.out.length = 0;
  await say(c, 'thanks', { reply: m1.id });
  assert.ok(a.last('mention'), 'a reply pings the author of the message');
  b.out.length = 0;
  await say(a, 'hi @Bobby');
  assert.equal(b.last('mention'), undefined, '@Bobby is not @Bob Ray');
});

test('telegram bridge: off by default, then both ways without an echo', async () => {
  const sent = [], realFetch = globalThis.fetch;
  globalThis.fetch = async (u, o) => { sent.push({ u: String(u), body: JSON.parse(o.body) }); return new Response('{}'); };
  try {
    const { r, user, say, send } = room({ TG_TOKEN: 't', CHAT_BRIDGE: '-100123' });
    const owner = await user('Boss', { admin: true }), a = await user('Ann');
    await say(a, 'not bridged yet');
    assert.equal(sent.length, 0);
    assert.equal(await r.fromTelegram('Tom', 'hi from tg'), false, 'off: ignored');
    await send(owner, { t: 'bridge', on: true });
    assert.equal(a.last('bridge').on, true);
    await say(a, 'bridged now');
    assert.equal(sent.length, 1);
    assert.match(sent[0].body.text, /Ann: bridged now/);
    assert.equal(sent[0].body.chat_id, '-100123');
    a.out.length = 0;
    assert.equal(await r.fromTelegram('Tom', 'hi from tg'), true);
    assert.equal(a.last('msg').m.nick, 'Tom ✈');
    assert.equal(sent.length, 1, 'a message that came from Telegram is not sent back');
    await send(owner, { t: 'lock', mins: 5 });
    assert.equal(await r.fromTelegram('Tom', 'during lock'), false, 'the lock also stops the bridge');
  } finally { globalThis.fetch = realFetch; }
});

test('bridge needs TG_TOKEN and CHAT_BRIDGE', async () => {
  const { user, send } = room();
  const owner = await user('Boss', { admin: true });
  assert.equal((await send(owner, { t: 'bridge', on: true })).find((m) => m.t === 'err').e, 'no_bridge');
});

test('own messages: the author can edit and delete for 2 minutes; others and late edits are refused', async () => {
  const { r, user, say, send } = room();
  const a = await user('Ann'), b = await user('Bob');
  const id = (await say(a, 'helo world')).find((m) => m.t === 'msg').m.id;
  const ed = (await send(a, { t: 'edit', id, text: 'hello world' })).find((m) => m.t === 'edit');
  assert.deepEqual([ed.id, ed.text], [id, 'hello world']);
  assert.equal(b.last('edit').text, 'hello world', 'everyone sees the edit');
  assert.equal((await user('Cy')).last('hist').msgs.at(-1).edited, 1, 'new joiners see the edited mark');
  assert.equal((await send(b, { t: 'edit', id, text: 'hacked' })).find((m) => m.t === 'edit'), undefined, 'not your message');
  assert.equal((await send(b, { t: 'delown', id })).find((m) => m.t === 'del'), undefined);
  r.sql.exec(`UPDATE msgs SET ts=? WHERE id=?`, Date.now() - 130e3, id);
  assert.equal((await send(a, { t: 'edit', id, text: 'late' })).find((m) => m.t === 'err').e, 'too_late');
  const id2 = (await say(a, 'oops')).find((m) => m.t === 'msg').m.id;
  assert.ok((await send(a, { t: 'delown', id: id2 })).some((m) => m.t === 'del' && m.id === id2));
  const id3 = (await say(a, 'fine')).find((m) => m.t === 'msg').m.id;
  assert.equal((await send(a, { t: 'edit', id: id3, text: 'see example.com' })).find((m) => m.t === 'err').e, 'nolinks', 'the filter applies to edits too');
});

test('users: the online list has one row per person', async () => {
  const { user, send } = room();
  const a = await user('Ann'); await user('Bob');
  const u = (await send(a, { t: 'users' })).find((m) => m.t === 'users');
  assert.deepEqual(u.list.map((x) => x.nick).sort(), ['Ann', 'Bob']);
  assert.ok(u.list.every((x) => x.uid.length === 16));
});

test('members: admins first, then online, then by last activity; searchable and paged; no photos in the list', async () => {
  const { r, user, say, send } = room();
  const boss = await user('Boss', { admin: true }), a = await user('Ann');
  await say(a, 'hi'); await say(boss, 'hello');
  r.sql.exec(`INSERT INTO profiles VALUES(?,?,?,?,?,?,?,?,?)`, 'off'.padEnd(16, '0'), 'Zed', '#fff', 'data:image/png;base64,AAAA', '', 1, 1000, 7, 0);
  const rs = () => a.serializeAttachment({ ...a.deserializeAttachment(), ml: 0 });
  rs(); const l = (await send(a, { t: 'members' })).find((m) => m.t === 'members');
  assert.deepEqual(l.list.map((x) => x.nick), ['Boss', 'ZestBot', 'Ann', 'Zed']);
  assert.deepEqual([l.list[0].admin, l.list[2].online, l.list[3].online, l.list[3].hasav], [true, true, false, true]);
  assert.ok(l.list.every((x) => x.av === undefined), 'photos come from "whos", not the list');
  assert.equal(l.total, 4); assert.equal(l.online, 3);
  rs(); assert.deepEqual((await send(a, { t: 'members', q: 'ze' })).find((m) => m.t === 'members').list.map((x) => x.nick), ['ZestBot', 'Zed']);
  const w = (await send(a, { t: 'whos', uids: ['off'.padEnd(16, '0')] })).find((m) => m.t === 'profs');
  assert.equal(w.list[0].av, 'data:image/png;base64,AAAA');
});

test('group settings: only the owner changes name / description / photo; everybody gets it, and new joiners see it', async () => {
  const { user, send } = room();
  const boss = await user('Boss', { admin: true }), a = await user('Ann');
  assert.equal((await send(a, { t: 'group', name: 'Hacked' })).find((m) => m.t === 'group'), undefined, 'not the owner');
  await send(boss, { t: 'group', name: '  My   Group ', desc: 'About us', av: 'data:image/png;base64,AAAA' });
  const g = a.last('group').g;
  assert.deepEqual([g.name, g.desc, g.av], ['My Group', 'About us', 'data:image/png;base64,AAAA']);
  assert.equal((await send(boss, { t: 'group', av: 'http://evil/x.png' })).find((m) => m.t === 'err').e, 'bad_photo');
  assert.equal((await send(boss, { t: 'group', name: '   ' })).find((m) => m.t === 'err').e, 'bad_name');
  assert.equal((await user('Cy')).last('hist').group.name, 'My Group');
  await send(boss, { t: 'group', av: '' });
  assert.equal(a.last('group').g.av, '');
});

test('kick: removes the person now, keeps them out until the time is up, and the owner / bot cannot be kicked', async () => {
  const { r, user, send } = room();
  const boss = await user('Boss', { admin: true }), a = await user('Ann');
  const annId = a.last('hist').me.uid;
  let n = 0;
  assert.equal((await send(a, { t: 'kick', uid: boss.last('hist').me.uid })).find((m) => m.t === 'ok'), undefined, 'normal users cannot kick');
  const res = await send(boss, { t: 'kick', uid: annId, mins: 5 });
  assert.ok(res.some((m) => m.t === 'ok' && m.e === 'kicked'));
  assert.ok(a.out.some((m) => m.t === 'kicked'), 'the kicked person is told');
  const a2 = fakeSocketFor(r, 'Ann');
  await r.webSocketMessage(a2, JSON.stringify({ t: 'join', uid: 'uid-Ann', nick: 'Ann' }));
  assert.ok(a2.out.some((m) => m.t === 'kicked'), 'cannot come back while kicked');
  r.sql.exec(`UPDATE kicks SET until=?`, Date.now() - 1);
  const a3 = fakeSocketFor(r, 'Ann');
  await r.webSocketMessage(a3, JSON.stringify({ t: 'join', uid: 'uid-Ann', nick: 'Ann' }));
  assert.ok(a3.out.some((m) => m.t === 'hist'), 'back in when the time is over');
  assert.equal((await send(boss, { t: 'kick', uid: 'zestbot000000000' })).find((m) => m.t === 'ok'), undefined, 'the bot cannot be kicked');
  assert.equal((await send(boss, { t: 'ban', uid: 'zestbot000000000' })).length, 0);
  function fakeSocketFor(rr, nick) { const w = fakeSocket('7.7.7.' + (++n)); rr.state.acceptWebSocket(w); return w; }
});

test('bot: built-in commands answer in the chat; the owner writes custom commands (and they replace built-ins)', async () => {
  const { r, user, say, send } = room();
  const boss = await user('Boss', { admin: true }), a = await user('Ann');
  const bot = (arr) => arr.filter((m) => m.t === 'msg' && m.m.uid === 'zestbot000000000').map((m) => m.m);
  r.botLast = 0;
  let b = bot(await say(a, '/ping'));
  assert.equal(b.length, 1); assert.equal(b[0].nick, 'ZestBot'); assert.match(b[0].text, /pong/);
  assert.equal(b[0].reply.nick, 'Ann', 'answers as a reply to the command');
  r.botLast = 0; b = bot(await say(a, '/download'));
  assert.match(b[0].text, /https:\/\/projectzest\.velytz\.workers\.dev\/download\.html/);
  r.botLast = 0; assert.equal(bot(await say(a, 'hello /ping')).length, 0, 'only messages that start with /');
  r.botLast = 0; assert.equal(bot(await say(a, '/nothing')).length, 0, 'unknown commands are ignored');
  // custom commands: only the owner writes them
  assert.equal((await send(a, { t: 'botcmd', op: 'add', name: 'hi', text: 'x' })).find((m) => m.t === 'note'), undefined);
  assert.match((await send(boss, { t: 'botcmd', op: 'add', name: 'Hi', text: 'Welcome to Zest!' })).find((m) => m.t === 'note').text, /Saved \/hi/);
  r.botLast = 0; assert.equal(bot(await say(a, '/hi'))[0].text, 'Welcome to Zest!');
  await send(boss, { t: 'botcmd', op: 'add', name: 'ping', text: 'custom pong' });
  r.botLast = 0; assert.equal(bot(await say(a, '/ping'))[0].text, 'custom pong');
  assert.match((await send(boss, { t: 'botcmd', op: 'list' })).find((m) => m.t === 'note').text, /\/hi/);
  await send(boss, { t: 'botcmd', op: 'rm', name: 'hi' });
  r.botLast = 0; assert.equal(bot(await say(a, '/hi')).length, 0);
  r.botLast = 0; assert.equal(bot(await say(a, '/ping@ZestBot extra'))[0].text, 'custom pong', '@botname suffix is accepted');
  // a normal person cannot take the bot's name
  const x = fakeSocket('5.5.5.5'); r.state.acceptWebSocket(x);
  await r.webSocketMessage(x, JSON.stringify({ t: 'join', uid: 'uid-fake', nick: 'ZestBot' }));
  assert.equal(x.last('err').e, 'reserved');
});

test('members: the bot is listed (online, first after the owner)', async () => {
  const { user, send } = room();
  const a = await user('Ann');
  const l = (await send(a, { t: 'members' })).find((m) => m.t === 'members');
  assert.equal(l.list[0].nick, 'ZestBot'); assert.equal(l.list[0].bot, true); assert.equal(l.total, 2);
});

test('profile page: phone and birthday stay private unless switched on; posts can be archived and deleted by their owner only', async () => {
  const { r, user, send } = room();
  const a = await user('Ann'), b = await user('Ben');
  const A = a.deserializeAttachment().uid;
  await send(a, { t: 'pinfo', uname: '@ann_1', phone: '+20 100 0000000', bday: '2000-02-03' });
  let seen = (await send(b, { t: 'ppage', uid: A })).find((m) => m.t === 'ppage');
  assert.deepEqual([seen.info.uname, seen.info.phone, seen.info.bday], ['ann_1', '', '']);
  assert.equal((await send(b, { t: 'pinfo', uname: 'ANN_1' })).at(-1).e, 'uname_taken');
  const img = 'data:image/jpeg;base64,' + 'A'.repeat(40000);
  const mine = (await send(a, { t: 'post', img, cap: 'hi' })).find((m) => m.t === 'ppage');
  assert.equal(mine.posts.length, 1);
  const id = mine.posts[0].id;
  await send(b, { t: 'postdel', id });
  await send(a, { t: 'postarch', id, on: true });
  b.serializeAttachment({ ...b.deserializeAttachment(), pp: 0 });
  await r.webSocketMessage(b, JSON.stringify({ t: 'ppage', uid: A }));
  assert.equal(b.last('ppage').posts.length, 0, 'archived posts are hidden from others');
  assert.equal((await send(a, { t: 'postdel', id })).find((m) => m.t === 'ppage').posts.length, 0);
});

test('photos, polls and likes', async () => {
  const { user, send } = room();
  const boss = await user('Boss', { admin: true }), a = await user('Ann');
  const img = 'data:image/jpeg;base64,' + 'A'.repeat(30000);
  const sent = (await send(a, { t: 'msg', img, text: '' })).find((m) => m.t === 'msg').m;
  assert.equal(sent.img, 1);
  assert.equal((await send(a, { t: 'imgs', ids: [sent.id] })).find((m) => m.t === 'img').img, img);
  assert.equal((await send(a, { t: 'pollnew', q: 'x', opts: ['1', '2'] })).length, 0, 'owner only');
  const p = (await send(boss, { t: 'pollnew', q: 'Best?', opts: ['A', 'B'] })).find((m) => m.t === 'msg').m;
  await send(a, { t: 'vote', id: p.id, i: 1 });
  assert.equal(a.last('poll').v[1].length, 1);
  const id = (await send(boss, { t: 'post', img })).find((m) => m.t === 'ppage').posts[0].id;
  assert.equal((await send(a, { t: 'like', id })).find((m) => m.t === 'ppage').posts[0].likes, 1);
});

test('moderators, approval, voice, pins, solutions and scheduled posts', async () => {
  const { r, user, say, send } = room();
  const boss = await user('Boss', { admin: true }), a = await user('Ann'), b = await user('Ben');
  const bid = b.deserializeAttachment().uid;
  const m1 = (await say(a, 'one')).find((m) => m.t === 'msg').m;
  await send(b, { t: 'del', id: m1.id }); assert.ok(r.sql.exec(`SELECT 1 FROM msgs WHERE id=?`, m1.id).toArray().length);
  await send(boss, { t: 'setmod', uid: bid, on: true });
  await send(b, { t: 'pin', id: m1.id }); await send(boss, { t: 'pin', text: 'two' });
  assert.equal(a.last('pin').p.more.length, 1);
  await send(boss, { t: 'unpin' }); assert.equal(a.last('pin').p.text, 'one');
  await send(b, { t: 'soladd', id: m1.id });
  assert.equal((await send(a, { t: 'sols' })).find((m) => m.t === 'sols').list[0].a, 'one');
  await send(boss, { t: 'approve' });
  const aud = 'data:audio/webm;codecs=opus;base64,' + 'A'.repeat(5000);
  assert.ok((await send(a, { t: 'msg', aud })).some((m) => m.t === 'held'));
  const item = (await send(b, { t: 'pend' })).find((m) => m.t === 'penditem');
  a.out.length = 0; await send(b, { t: 'pendok', id: item.id, ok: true });
  assert.equal(a.last('msg').m.img, 2);
  await send(boss, { t: 'schedule', text: 'later', mins: 5 });
  r.sql.exec(`UPDATE sched SET at=1`); await r.alarm();
  assert.equal(a.last('msg').m.text, 'later');
  await send(b, { t: 'del', id: m1.id }); assert.equal(r.sql.exec(`SELECT 1 FROM msgs WHERE id=?`, m1.id).toArray().length, 0);
});


test('revoked owner session loses WebSocket moderation rights on the next frame', async () => {
  const { r, user, send } = room();
  const admin = await user('Mira', { admin: true });
  assert.equal(admin.deserializeAttachment().admin, true);
  const token = r.adminTokens.get(admin);
  assert.ok(token);
  await revokeSession(r.env, token);
  await send(admin, { t: 'lock', mins: 5 });
  assert.equal(admin.deserializeAttachment().admin, false, 'stale admin attachment is downgraded');
  assert.equal(await r.state.storage.get('lockUntil'), undefined, 'revoked session cannot perform moderation');
});

test('accounts, owner claim, ranks, permissions and kick with purge', async () => {
  const { r, user, send, say } = room({ CHAT_OWNER_CODE: 'owner-code-123' });
  const o = await user('Chief'), a = await user('Ann'), b = await user('Ben');
  const oid = o.deserializeAttachment().uid, aid = a.deserializeAttachment().uid, bid = b.deserializeAttachment().uid;
  // claiming needs a password first, then the right code
  assert.equal((await send(o, { t: 'claim', code: 'owner-code-123' })).find((m) => m.t === 'claim').e, 'need_pass');
  assert.equal((await send(o, { t: 'reg', pass: 'secret1' })).find((m) => m.t === 'reg').ok, true);
  assert.equal((await send(o, { t: 'claim', code: 'wrong' })).find((m) => m.t === 'claim').e, 'bad_code');
  assert.equal((await send(o, { t: 'claim', code: 'owner-code-123' })).find((m) => m.t === 'claim').ok, true);
  assert.equal(o.deserializeAttachment().admin, true);
  // owner needs no panel session: rights survive the next frame
  assert.equal((await send(o, { t: 'ranks' })).find((m) => m.t === 'ranks').cfg.member.send, true);
  // a stranger cannot promote
  assert.equal((await send(a, { t: 'setrank', uid: bid, rank: 'admin' })).length, 0);
  // login from a new install restores the old identity
  const n = fakeSocket('7.7.7.7'); r.state.socks.push(n);
  await r.webSocketMessage(n, JSON.stringify({ t: 'login', uid: 'fresh-install', nick: 'Chief', pass: 'secret1' }));
  assert.equal(n.last('login').ok, true);
  await r.webSocketMessage(n, JSON.stringify({ t: 'join', uid: 'fresh-install', nick: 'Chief' }));
  assert.equal(n.last('hist').rank, 'owner');
  // promote Ann to admin: she may kick Ben (and wipe his messages) but not the owner
  await send(o, { t: 'setrank', uid: aid, rank: 'admin' });
  assert.equal(a.last('role').rank, 'admin');
  await say(b, 'hello');
  assert.ok(r.sql.exec(`SELECT 1 FROM msgs WHERE uid=?`, bid).toArray().length);
  await send(a, { t: 'kick', uid: oid, mins: 5 });
  assert.equal(r.sql.exec(`SELECT 1 FROM kicks WHERE uid=?`, oid).toArray().length, 0);
  await send(a, { t: 'kick', uid: bid, mins: 5, purge: true });
  assert.equal(r.sql.exec(`SELECT 1 FROM msgs WHERE uid=?`, bid).toArray().length, 0);
  assert.equal(r.sql.exec(`SELECT 1 FROM kicks WHERE uid=?`, bid).toArray().length, 1);
  // the owner takes kick away from admins
  await send(o, { t: 'setperms', rank: 'admin', perms: { kick: false } });
  assert.equal(a.last('role').perms.kick, false);
  await send(a, { t: 'kick', uid: aid === bid ? oid : bid, mins: 1 });
  // and can stop plain members from posting
  await send(o, { t: 'setperms', rank: 'member', perms: { send: false } });
  const c = await user('Cat');
  assert.equal((await say(c, 'hi')).find((m) => m.t === 'err').e, 'noperm');
});

// ---- v246: read markers ("seen"), GIF in chat, link preview cards
const tick = (ms = 30) => new Promise((r) => setTimeout(r, ms));

test('seen: the newest message a member has on screen is shared, never goes backwards, and is sent with the history', async () => {
  const { user, say, send } = room();
  const ann = await user('Ann'), bob = await user('Bob');
  const m1 = (await say(ann, 'one')).find((m) => m.t === 'msg').m;
  const m2 = (await say(ann, 'two')).find((m) => m.t === 'msg').m;
  ann.out.length = 0;
  await send(bob, { t: 'seen', mid: m1.id });
  const f = ann.last('seen');
  assert.equal(f.mid, m1.id);
  assert.ok(f.uid && f.uid !== 'uid-Bob', 'only the public id is sent');
  bob.serializeAttachment({ ...bob.deserializeAttachment(), sn: 0 });
  ann.out.length = 0;
  await send(bob, { t: 'seen', mid: m1.id });
  assert.equal(ann.last('seen'), undefined, 'the same or an older marker is ignored');
  bob.serializeAttachment({ ...bob.deserializeAttachment(), sn: 0 });
  await send(bob, { t: 'seen', mid: m2.id + 50 });
  assert.equal(ann.last('seen'), undefined, 'a message that does not exist yet is ignored');
  bob.serializeAttachment({ ...bob.deserializeAttachment(), sn: 0 });
  await send(bob, { t: 'seen', mid: m2.id });
  assert.equal(ann.last('seen').mid, m2.id);
  const carl = await user('Carl');
  assert.deepEqual(carl.last('hist').reads.map((x) => x.mid), [m2.id]);
});

test('seen: a member who hides their last seen leaves no read marker', async () => {
  const { user, say, send } = room();
  const ann = await user('Ann'), bob = await user('Bob');
  const m1 = (await say(ann, 'hello')).find((m) => m.t === 'msg').m;
  await send(bob, { t: 'pinfo', hs: true });
  bob.serializeAttachment({ ...bob.deserializeAttachment(), sn: 0, pi: 0 });
  ann.out.length = 0;
  await send(bob, { t: 'seen', mid: m1.id });
  assert.equal(ann.last('seen'), undefined);
  const carl = await user('Carl');
  assert.deepEqual(carl.last('hist').reads, []);
});

test('GIF: chat photos may be GIF, but profile photos stay jpeg, png or webp', async () => {
  const { user, say, send } = room();
  const ann = await user('Ann');
  const gif = 'data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7';
  const out = await say(ann, 'look', { img: gif });
  assert.equal(out.find((m) => m.t === 'msg').m.img, 1);
  const bad = await send(ann, { t: 'profile', nick: 'Ann', color: '#ffffff', bio: '', av: gif });
  assert.equal(bad.find((m) => m.t === 'err').e, 'bad_photo');
});

test('link preview: a card is made on the server for a public https link, and it comes back with the history', async () => {
  const { user, say } = room();
  const owner = await user('Boss', { admin: true }), ann = await user('Ann');
  const real = globalThis.fetch; let calls = 0;
  globalThis.fetch = async (u) => { calls++; return new Response('<html><head><meta property="og:title" content="Zest &amp; co"><meta property="og:description" content="A custom ROM"><title>x</title></head></html>', { headers: { 'content-type': 'text/html' } }); };
  try {
    await say(owner, 'see https://news.example.com/zest');
    await tick();
    const lp = ann.last('lp');
    assert.equal(lp.lp.title, 'Zest & co');
    assert.equal(lp.lp.desc, 'A custom ROM');
    assert.equal(lp.lp.site, 'news.example.com');
    const carl = await user('Carl');
    assert.equal(carl.last('hist').msgs.at(-1).lp.title, 'Zest & co');
    calls = 0;
    await say(owner, 'http://news.example.com/plain');
    await say(owner, 'https://127.0.0.1/admin');
    await say(owner, 'https://localhost/x');
    await tick();
    assert.equal(calls, 0, 'http, IP addresses and local names are never fetched');
  } finally { globalThis.fetch = real; }
});
