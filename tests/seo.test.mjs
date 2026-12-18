// SEO + metadata checks: every public page has its own title/description, the sitemap matches the files,
// and the JSON-LD blocks are valid JSON.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync, existsSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const pages = readdirSync(root).filter(f => f.endsWith('.html')).map(f => [f, readFileSync(join(root, f), 'utf8')]);
const isPublic = t => !/name="robots" content="[^"]*noindex/i.test(t);
const publicPages = pages.filter(([, t]) => isPublic(t));
const grab = (t, re) => (re.exec(t) || [])[1];

test('seo: every public page has a unique title (60 chars max) and a unique description', () => {
  const titles = new Map(), descs = new Map();
  for (const [f, t] of publicPages) {
    const title = grab(t, /<title>([^<]*)<\/title>/), desc = grab(t, /<meta name="description" content="([^"]*)"/);
    assert.ok(title, f + ' has no <title>');
    assert.ok(title.length <= 60, `${f}: title is ${title.length} chars (max 60)`);
    assert.ok(desc && desc.length >= 20, f + ' needs a meta description of 20+ chars');
    assert.ok(!titles.has(title), `${f} and ${titles.get(title)} share the same title`);
    assert.ok(!descs.has(desc), `${f} and ${descs.get(desc)} share the same description`);
    titles.set(title, f); descs.set(desc, f);
  }
});

test('seo: sitemap lists every public page, and only files that exist', () => {
  const xml = readFileSync(join(root, 'sitemap.xml'), 'utf8');
  const listed = [...xml.matchAll(/<loc>https?:\/\/[^/]+\/?([^<]*)<\/loc>/g)].map(m => m[1] || 'index.html');
  for (const p of listed) assert.ok(existsSync(join(root, p)), `sitemap lists ${p} but the file is missing`);
  for (const [f] of publicPages) assert.ok(listed.includes(f), `${f} is public but not in sitemap.xml`);
});

test('seo: public pages have a canonical link and valid JSON-LD', () => {
  for (const [f, t] of publicPages) {
    assert.ok(/rel="canonical"/.test(t), f + ' has no canonical link');
    for (const m of t.matchAll(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/g))
      assert.doesNotThrow(() => JSON.parse(m[1]), f + ' has invalid JSON-LD');
  }
});

test('seo: the install page exposes its FAQ as FAQPage JSON-LD', () => {
  const t = readFileSync(join(root, 'install.html'), 'utf8');
  const blocks = [...t.matchAll(/<script type="application\/ld\+json">([\s\S]*?)<\/script>/g)].map(m => JSON.parse(m[1]));
  const faq = blocks.find(b => b['@type'] === 'FAQPage');
  assert.ok(faq && faq.mainEntity.length >= 3, 'FAQPage with 3+ questions expected');
  const asked = (t.replace(/<!--[\s\S]*?-->/g, '').match(/<summary>/g) || []).length;
  assert.equal(faq.mainEntity.length, asked, 'FAQPage must list every <details> question (re-run the generator after editing the FAQ)');
});

test('a11y: the current page is marked with aria-current in the nav', () => {
  for (const [f, t] of pages) for (const m of t.matchAll(/<a [^>]*class="on"[^>]*>/g))
    assert.ok(/aria-current="page"/.test(m[0]), `${f}: link with class="on" needs aria-current="page"`);
});
