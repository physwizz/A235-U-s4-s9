// v130: every language the visitor can pick has a translation file, and the two pickers (nav chip, settings page) agree.
// Regression: 中文 was offered in both places but i18n/zh.json never existed, so picking it showed the whole site in English.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, existsSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { join, dirname } from 'node:path';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const read = (f) => readFileSync(join(root, f), 'utf8');

const chip = [...read('ui.js').match(/const L=\[(.*?)\];/s)[1].matchAll(/\['([a-z]{2})'/g)].map((m) => m[1]);
const settings = [...read('settings.html').matchAll(/data-lang="([a-z]{2})"/g)].map((m) => m[1]);

test('language pickers: the nav chip and the settings page offer the same languages', () => {
    assert.ok(chip.length >= 2 && settings.length >= 2, 'could not read the language lists');
    assert.deepEqual([...chip].sort(), [...settings].sort());
});

test('language pickers: every offered language is English or has i18n/<code>.json', () => {
    for (const c of new Set([...chip, ...settings])) {
        if (c === 'en') continue;
        assert.ok(existsSync(join(root, 'i18n', c + '.json')), `"${c}" is offered to visitors but i18n/${c}.json does not exist`);
    }
});
