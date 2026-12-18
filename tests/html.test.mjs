// Static checks on the HTML pages and the i18n dictionaries (no browser, no extra packages).
// What it guards: the basic accessibility rules a page can break by accident when someone edits it.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync, readFileSync, existsSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { join, dirname } from 'node:path';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const pages = readdirSync(root).filter((f) => f.endsWith('.html')).sort();
const read = (f) => readFileSync(join(root, f), 'utf8');
const text = (s) => s.replace(/<svg[\s\S]*?<\/svg>|<[^>]+>/g, '').replace(/&[a-z#0-9]+;/gi, 'x').trim();
const attr = (tag, name) => new RegExp('\\s' + name + '(?:=|\\s|>|$)').test(tag);

// is the field at position `at` inside an open <label>?
const insideLabel = (html, at) => {
    const open = html.lastIndexOf('<label', at);
    return open !== -1 && html.lastIndexOf('</label>', at) < open;
};

for (const page of pages) {
    test(`${page}: basic structure`, () => {
        const h = read(page);
        assert.match(h, /<html[^>]*\slang=/, 'missing lang on <html>');
        assert.match(h, /<title>[^<]+<\/title>/, 'missing <title>');
        assert.match(h, /name="viewport"/, 'missing viewport meta');
        assert.equal((h.match(/<h1[\s>]/g) || []).length, 1, 'there must be exactly one <h1>');
        const ids = [...h.matchAll(/\sid="([^"]+)"/g)].map((m) => m[1]);
        const dup = ids.filter((x, i) => ids.indexOf(x) !== i);
        assert.deepEqual([...new Set(dup)], [], 'duplicate ids');
    });

    test(`${page}: images, links, buttons and fields have names`, () => {
        const h = read(page);
        const bad = [];
        for (const m of h.matchAll(/<img\b[^>]*>/g)) {
            if (!attr(m[0], 'alt')) bad.push('img without alt: ' + m[0].slice(0, 80));
            if (!attr(m[0], 'width') || !attr(m[0], 'height')) bad.push('img without width/height: ' + m[0].slice(0, 80));
        }
        for (const m of h.matchAll(/<a\b[^>]*target="_blank"[^>]*>/g))
            if (!/rel="[^"]*noopener/.test(m[0])) bad.push('target=_blank without rel=noopener: ' + m[0].slice(0, 80));
        for (const m of h.matchAll(/<(button|a)\b([^>]*)>([\s\S]*?)<\/\1>/g)) {
            const named = text(m[3]) || /aria-label=|aria-labelledby=|title=/.test(m[2]) || /<img\b[^>]*\salt="[^"]+"/.test(m[3]);
            if (!named && !(m[1] === 'a' && !/href=/.test(m[2]))) bad.push(`<${m[1]}> without a name: ` + m[0].slice(0, 80).replace(/\s+/g, ' '));
        }
        for (const m of h.matchAll(/<(input|textarea|select)\b([^>]*)>/g)) {
            const a = m[2];
            if (/type="hidden"/.test(a) || attr(a, 'hidden')) continue;
            const id = /\sid="([^"]+)"/.exec(' ' + a);
            const named = /aria-label=|aria-labelledby=/.test(a) || insideLabel(h, m.index) || (id && new RegExp('for="' + id[1] + '"').test(h));
            if (!named) bad.push(`<${m[1]}> without a label: ` + m[0].slice(0, 80));
        }
        assert.deepEqual(bad, []);
    });

    test(`${page}: local files it points to exist`, () => {
        const h = read(page);
        const missing = [];
        for (const m of h.matchAll(/(?:src|href|data-full)="([^":#?]+)(?:\?[^"]*)?"/g)) {
            const p = m[1].replace(/^\//, '');
            if (p && !existsSync(join(root, p))) missing.push(p);
        }
        assert.deepEqual([...new Set(missing)], []);
    });
}

test('i18n: every dictionary is valid JSON with non-empty text', () => {
    const files = readdirSync(join(root, 'i18n')).filter((f) => f.endsWith('.json'));
    assert.ok(files.length > 0);
    for (const f of files) {
        const d = JSON.parse(readFileSync(join(root, 'i18n', f), 'utf8'));
        const empty = Object.entries(d).filter(([, v]) => typeof v !== 'string' || !v.trim()).map(([k]) => k);
        assert.deepEqual(empty, [], f + ': empty translations');
    }
});

test('i18n: the chat labels exist in every language', () => {
    const keys = ['Message', 'Your name', 'Jump to latest', 'Cancel reply'];
    for (const f of readdirSync(join(root, 'i18n')).filter((x) => x.endsWith('.json'))) {
        const d = JSON.parse(readFileSync(join(root, 'i18n', f), 'utf8'));
        for (const k of keys) assert.ok(d[k], `${f}: missing "${k}"`);
    }
});

test('manifest: shortcuts and icons point to files that exist', () => {
    const m = JSON.parse(read('manifest.webmanifest'));
    assert.ok(m.shortcuts && m.shortcuts.length > 0 && m.shortcuts.length <= 4, 'browsers show at most 4 shortcuts');
    const urls = [...m.shortcuts.map((s) => s.url), ...m.icons.map((i) => i.src), ...m.shortcuts.flatMap((s) => (s.icons || []).map((i) => i.src))];
    for (const u of urls) assert.ok(existsSync(join(root, u.replace(/^\.\//, '').split('#')[0])), 'missing: ' + u);
    assert.ok(m.lang, 'manifest needs lang');
});

test('i18n/admin: every admin language file has the same keys and {placeholders} as admin-lang.js', () => {
    const src = read('admin-lang.js');
    const rows = src.slice(src.indexOf('const D={') + 9, src.indexOf('\n};\nconst X='));
    const D = new Function('return {' + rows + '\n}')();
    const langs = (/const LANGS=\[([^\]]+)\]/.exec(src)[1].match(/[a-z]{2}/g) || []).filter((l) => l !== 'ar' && l !== 'en');
    assert.ok(langs.length > 0);
    const ph = (s) => [...s.matchAll(/\{(\w+)\}/g)].map((m) => m[1]).sort().join(',');
    for (const lg of langs) {
        const f = join('i18n', 'admin', lg + '.json');
        assert.ok(existsSync(join(root, f)), f + ' is missing (the admin panel would show English)');
        const d = JSON.parse(read(f));
        assert.deepEqual(Object.keys(D).filter((k) => !(k in d)), [], f + ': keys missing');
        assert.deepEqual(Object.keys(d).filter((k) => !(k in D)), [], f + ': unknown keys');
        for (const k of Object.keys(D)) {
            assert.ok(typeof d[k] === 'string' && d[k].trim(), `${f}: empty "${k}"`);
            assert.equal(ph(d[k]), ph(D[k][1]), `${f}: "${k}" placeholders differ`);
        }
    }
});
