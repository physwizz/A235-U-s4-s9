import test from 'node:test';
import assert from 'node:assert/strict';
import { WN_DEF, modCommand } from '../zestest/parts/bot/moderation.js';
import { cfgSet } from '../zestest/parts/bot/stats-shared.js';

// a tiny fake KV + fake Telegram: records every API call the command makes
function setup() {
    const kv = new Map(), calls = [];
    const env = {
        TG_TOKEN: '1:fake',
        ZEST: { get: async (k, t) => (kv.has(k) ? (t === 'json' ? JSON.parse(kv.get(k)) : kv.get(k)) : null), put: async (k, v) => void kv.set(k, String(v)), delete: async (k) => void kv.delete(k), list: async () => ({ keys: [] }) },
    };
    kv.set('bot:username', 'zbot');
    kv.set('bot:lang', 'en');
    globalThis.fetch = async (url, init) => {
        const method = String(url).split('/').pop(), body = JSON.parse(init.body);
        calls.push({ method, body });
        if (method === 'getChatMember')
            return Response.json({ ok: true, result: { status: body.user_id === 1 ? 'administrator' : 'member' } });
        return Response.json({ ok: true, result: {} });
    };
    return { env, calls, kv };
}
const warn = (env, arg) => modCommand(env, {}, {
    message_id: 5, chat: { id: -100, type: 'supergroup', title: 'G' }, from: { id: 1, first_name: 'Admin' },
    reply_to_message: { from: { id: 77, first_name: 'Bob' }, message_id: 4 }, text: '/warn ' + arg, entities: [],
}, { c: 'warn', a: arg });
const sent = (calls) => calls.filter(c => c.method === 'sendMessage').map(c => c.body.text).pop() || '';

test('warning 1 mutes for 1 hour, warning 2 for 12 hours, warning 3 bans', async () => {
    const { env, calls } = setup();
    await warn(env, '2');
    let mute = calls.find(c => c.method === 'restrictChatMember');
    assert.ok(mute, 'first warning mutes');
    assert.ok(Math.abs(mute.body.until_date - (Date.now() / 1000 + 3600)) < 30);
    assert.match(sent(calls), /Warning 1\/3/);
    assert.match(sent(calls), /Muted for 1 hour/);
    assert.match(sent(calls), /Next warning: 🔇 muted for 12 hours/);

    calls.length = 0;
    await warn(env, '2 again');
    mute = calls.find(c => c.method === 'restrictChatMember');
    assert.ok(Math.abs(mute.body.until_date - (Date.now() / 1000 + 12 * 3600)) < 30);
    assert.match(sent(calls), /Warning 2\/3/);
    assert.match(sent(calls), /Muted for 12 hours/);
    assert.match(sent(calls), /Next warning: 🚫 banned/);

    calls.length = 0;
    await warn(env, '');
    assert.ok(calls.some(c => c.method === 'banChatMember' && c.body.user_id === 77), 'third warning bans');
    assert.ok(!calls.some(c => c.method === 'restrictChatMember'));
    assert.match(sent(calls), /reached 3\/3 warnings and was 🚫 banned/);
});

test('a stored limit above 3 only mutes for the steps that exist', async () => {
    const { env, calls } = setup();
    await cfgSet(env, 'bot:warn', { ...WN_DEF, limit: 5 }); // cfgSet also fills the in-memory cache that cfgGet reads
    await warn(env, ''); await warn(env, ''); calls.length = 0;
    await warn(env, '');
    assert.ok(!calls.some(c => c.method === 'restrictChatMember' || c.method === 'banChatMember'));
    assert.match(sent(calls), /Warning 3\/5/);
});
