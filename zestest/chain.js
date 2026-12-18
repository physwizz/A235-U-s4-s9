// The four Workers that used to be separate are now layers of one Worker. They still call each other the way
// the old service bindings did, so the layers are wired here, in ONE place:
//
//   request ─► bot (parts/bot.js)  ─ env.NEXT ─►  extras (parts/extras.js)  ─ env.CORE ─►  core (parts/core.js)
//
//   core    releases, suggestions, web push, admin auth (password check + brute-force counter)
//   extras  /stats, /latest bot commands, failed-login alert, release trash
//   bot     Telegram bot, RSS, site settings, team codes, the "new" admin routes
//   chat    /ws only (Durable Object), handled before everything else
//
// Which layer answers which path (the first match wins; used by tests/routes.test.mjs):
export const ROUTES = [
    ['/ws', 'chat'],
    ['/health', 'monitor'],
    ['/admin/session', 'auth'],
    ['/admin/2fa', 'auth'],
    ['/admin/integrations', 'monitor'],
    ['/admin/verify', 'core'],
    ['/admin/trash', 'extras'],
    ['/admin/(site|announce|links|publish|log|team)', 'bot'],
    ['/admin/*', 'core'],
    ['/tg/hook', 'bot'],
    ['/rss', 'bot'],
    ['/site', 'bot'],
    ['/latest', 'bot'],
    ['/roms', 'core'],
    ['/projects', 'core'],
    ['/ota/*', 'core'],
    ['/dl/*', 'core'],
    ['/push/*', 'core'],
    ['/ (POST = suggestion)', 'core'],
];

import { corePart } from './parts/core.js';
import { extrasPart } from './parts/extras.js';

export function chain(env, ctx) {
    const extrasEnv = { ...env, CORE: { fetch: (request) => corePart.fetch(request, env, ctx) } };
    return { ...env, NEXT: { fetch: (request) => extrasPart.fetch(request, extrasEnv, ctx) } };
}
