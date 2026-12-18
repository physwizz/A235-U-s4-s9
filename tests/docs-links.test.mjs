// Documentation links must not rot: every relative Markdown link in the root and docs/ points at a file that exists.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync, existsSync, statSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join, resolve } from 'node:path';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const walk = (d) => readdirSync(d).flatMap((n) => {
  const p = join(d, n);
  return statSync(p).isDirectory() ? walk(p) : p.endsWith('.md') ? [p] : [];
});
const files = [...readdirSync(root).filter((n) => n.endsWith('.md')).map((n) => join(root, n)), ...walk(join(root, 'docs'))];

test('docs: relative Markdown links resolve to existing files', () => {
  const bad = [];
  for (const f of files) {
    const text = readFileSync(f, 'utf8').replace(/```[\s\S]*?```/g, '');
    for (const m of text.matchAll(/\]\(([^)\s]+)\)/g)) {
      const href = m[1].split('#')[0];
      if (!href || /^[a-z]+:/i.test(href)) continue;
      if (!existsSync(resolve(dirname(f), href))) bad.push(`${f.slice(root.length + 1)} -> ${m[1]}`);
    }
  }
  assert.deepEqual(bad, []);
});

test('docs: the root README keeps its index of docs/', () => {
  const t = readFileSync(join(root, 'README.md'), 'utf8');
  for (const d of ['docs/configuration.md', 'docs/worker-and-bot.md', 'docs/features-and-updates.md', 'docs/architecture/overview.md']) assert.ok(t.includes(d), 'README is missing ' + d);
});
