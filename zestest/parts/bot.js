// ======================================================================
// 3) BOT (old worker3): Telegram bot, admin extras, hourly cron
// The bot is split into small modules under ./bot/ — this file only wires them together.
// ======================================================================
import { scanTick, trackUpdate } from './bot/cleanup.js';
import { core, json } from './bot/core.js';
import { X5_MENU, summaryTick, uptimeTick } from './bot/extras.js';
import { x5Update } from './bot/extras-hook.js';
import { funTick, reactUpdate } from './bot/games.js';
import { groupBot, wantsGroup } from './bot/group.js';
import { GUARD_MENU, guardJoin, guardMessage } from './bot/guard.js';
import { commandsFor } from './bot/lang.js';
import { MOD_MENU } from './bot/moderation.js';
import { modLogUpdate } from './bot/modlog.js';
import { runBot } from './bot/panel.js';
import { autoAnnounce } from './bot/releases.js';
import { countUpdate, weeklyTick } from './bot/stats.js';
import { rememberOrigin } from './bot/stats-shared.js';
import { questionsTick, supportWatch } from './bot/support.js';
import { armWebhook, getLang, hookSecret, isOwner, tgCall } from './bot/telegram.js';

export const botPart = {
    async scheduled(event, env, ctx) { ctx.waitUntil(Promise.all([scanTick(env, false).catch(() => { }), weeklyTick(env).catch(() => { }), autoAnnounce(env).catch(() => { }), funTick(env).catch(() => { }), questionsTick(env).catch(() => { }), uptimeTick(env).catch(() => { }), summaryTick(env).catch(() => { })])); },
    async fetch(request, env, ctx) {
        const url = new URL(request.url), path = url.pathname.replace(/\/+$/, '') || '/', m = request.method;
        if (path === '/tg/hook' && m === 'POST' && env.TG_TOKEN && request.headers.get('X-Telegram-Bot-Api-Secret-Token') === await hookSecret(env)) {
            const u = await request.clone().json().catch(() => ({}));
            ctx.waitUntil(rememberOrigin(env, url.origin).catch(() => { }));
            if (await x5Update(u, env, ctx).catch(() => false))
                return json({ ok: true });
            if (u.chat_member || u.my_chat_member) {
                ctx.waitUntil(trackUpdate(u, env).catch(() => { }));
                ctx.waitUntil(modLogUpdate(u, env).catch(() => { }));
                ctx.waitUntil(guardJoin(u, env).catch(() => { }));
                return json({ ok: true });
            }
            if (u.message_reaction) {
                ctx.waitUntil(reactUpdate(u, env, ctx).catch(() => { }));
                return json({ ok: true });
            }
            if (u.edited_message) {
                ctx.waitUntil(guardMessage(u.edited_message, env, true).catch(() => { }));
                return json({ ok: true });
            }
            if (u.message)
                ctx.waitUntil(trackUpdate(u, env).catch(() => { }));
            // protection runs before counting and commands: a blocked message goes no further
            if (u.message && await guardMessage(u.message, env).catch(() => false))
                return json({ ok: true });
            if (u.message)
                ctx.waitUntil(countUpdate(u, env, ctx).catch(() => { }));
            if (u.message)
                ctx.waitUntil(supportWatch(u, env).catch(() => { }));
            if (wantsGroup(u)) {
                ctx.waitUntil(groupBot(u, env).catch(() => { }));
                return json({ ok: true });
            }
            const first = u.message, start = /^\/start\b/.test(first?.text || '');
            // TG_OWNER set: nobody else can link the chat
            if (start && env.TG_OWNER && String(first.from?.id) !== String(env.TG_OWNER).trim())
                return json({ ok: true });
            if (start && String(first.chat?.id) !== await env.ZEST.get('tg:chat'))
                return env.NEXT.fetch(request);
            // anything not from the owner (including the first /start that links the chat) goes on to the older workers
            if (await isOwner(u, env)) {
                ctx.waitUntil(runBot(u, env, ctx, url.origin, core));
                return json({ ok: true });
            }
            return env.NEXT.fetch(request);
        }
        const res = await core.fetch(request, env, ctx);
        // after "connect Telegram": ask for button presses too, and send updates to this worker
        if (path === '/admin/tg/setup' && m === 'POST' && res.ok && env.TG_TOKEN) {
            const err = await armWebhook(env, url.origin);
            if (err)
                return json({ error: 'webhook failed: ' + err }, 502);
            await tgCall(env, 'setMyCommands', { commands: commandsFor(await getLang(env)).concat(X5_MENU.filter(([c]) => !['invite', 'sources'].includes(c)).map(([command, description]) => ({ command, description }))) });
            await tgCall(env, 'setMyCommands', { commands: [...MOD_MENU, ...GUARD_MENU, { command: 'me', description: 'My member card' }, { command: 'info', description: 'Member record (reply)' }, { command: 'quiz', description: 'Start a quiz: /quiz 5' }, { command: 'endquiz', description: 'Stop the quiz' }, { command: 'quiztop', description: 'Quiz leaderboard' }, { command: 'report', description: 'Report a message (reply)' }, { command: 'away', description: 'I am away: /away 2d note' }, { command: 'back', description: 'I am back' }, ...X5_MENU.map(([command, description]) => ({ command, description }))], scope: { type: 'all_chat_administrators' } });
            await tgCall(env, 'setMyCommands', { commands: [['top', 'This week\'s most active members'], ['alltop', 'All-time most active members'], ['warns', 'Show your warnings'], ['me', 'My member card'], ['quiztop', 'Quiz leaderboard'], ['report', 'Report a message (reply)'], ['rules', 'Group rules'], ['old', 'Older releases'], ['tldr', 'Summary of recent messages'], ['donate', 'Support with Telegram Stars'], ['supporters', 'Our supporters'], ['app', 'Open the Mini App']].map(([command, description]) => ({ command, description })), scope: { type: 'all_group_chats' } });
        }
        return res;
    }
};
