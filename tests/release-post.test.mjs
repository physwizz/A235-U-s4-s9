import test from 'node:test';
import assert from 'node:assert/strict';
import { buildPost, linkLines } from '../zestest/parts/bot/telegram.js';

const rel = { name: 'v1', info: 'Base', changelog: '- a\n- b' };

test('blocks that were never filled in are left out of the post', () => {
    const t = buildPost(rel, 'https://z/dl/1');
    assert.doesNotMatch(t, /Owner:|Device Support:|Notes:|Bugs:|Downloads:|Credit:|support us/);
    assert.match(t, /Changelog:\*\*\n> • a\n> • b/);
});

test('release post uses the blocks typed in the admin form', () => {
    const t = buildPost({ ...rel, notes: 'one\ntwo', bugs: 'Wi-Fi A235M', downloads: 'ROM | {link}\nRecovery | https://x.y/r.img', credit: 'Me', support: 'Site | https://a.b' }, 'https://z/dl/1');
    assert.match(t, /Notes:\*\*\n> - one\n> - two/);
    assert.match(t, /Bugs:\*\*\n> - Wi-Fi A235M/);
    assert.match(t, /> \[ROM\]\(https:\/\/z\/dl\/1\)\n> \[Recovery\]\(https:\/\/x\.y\/r\.img\)/);
    assert.match(t, /Credit:\*\*\n> Me/);
    assert.match(t, /support us:\n> \[Site\]\(https:\/\/a\.b\)$/);
});

test('an empty block is left out', () => {
    const t = buildPost({ ...rel, notes: '', bugs: '', credit: '', support: '', downloads: '' }, 'https://z/dl/1');
    assert.doesNotMatch(t, /Notes:|Bugs:|Downloads:|Credit:|support us/);
});

test('only https links are accepted in link lines', () => {
    assert.equal(linkLines('bad | http://x.y\njavascript:alert(1)\nOk | https://x.y'), '> [Ok](https://x.y)');
});

test('owner follows the admin form and is left out when empty', () => {
    assert.match(buildPost({ ...rel, owner: '[ZesT](https://t.me/velytz)' }, 'https://z/dl/1'), /Owner:-\*\* \[ZesT\]\(https:\/\/t\.me\/velytz\)/);
    assert.match(buildPost({ ...rel, owner: 'Bob @bob_x' }, 'https://z/dl/1'), /Owner:-\*\* \[Bob\]\(https:\/\/t\.me\/bob_x\)/);
    assert.match(buildPost({ ...rel, owner: 'Plain' }, 'https://z/dl/1'), /Owner:-\*\* Plain\n/);
    assert.doesNotMatch(buildPost({ ...rel, owner: '' }, 'https://z/dl/1'), /Owner:/);
});
