import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import vm from 'node:vm';

const root = new URL('../', import.meta.url);
const workerSource = await readFile(new URL('chat-search-worker.js', root), 'utf8');
const chatSource = await readFile(new URL('chat.js', root), 'utf8');

test('chat search worker indexes, updates, removes, and searches messages', () => {
  const sent = [];
  const scope = { postMessage: value => sent.push(value) };
  vm.runInNewContext(workerSource, { self: scope, Map, String, Array });
  scope.onmessage({ data: { type: 'seed', messages: [
    { id: 1, text: 'Hello Project Zest', nick: 'Mina' },
    { id: 2, text: 'Another message', nick: 'Omar' },
  ] } });
  scope.onmessage({ data: { type: 'search', query: 'PROJECT', requestId: 7 } });
  assert.deepEqual(JSON.parse(JSON.stringify(sent.pop())), {
    type: 'results', requestId: 7, query: 'PROJECT', ids: ['1'],
  });
  scope.onmessage({ data: { type: 'upsert', message: { id: 2, text: 'Updated keyword', nick: 'Omar' } } });
  scope.onmessage({ data: { type: 'remove', id: 1 } });
  scope.onmessage({ data: { type: 'search', query: 'keyword', requestId: 8 } });
  assert.deepEqual(JSON.parse(JSON.stringify(sent.pop())).ids, ['2']);
});

test('worker index is bounded and search worker is initialized lazily', () => {
  assert.match(workerSource, /MAX_INDEX\s*=\s*800/);
  assert.match(workerSource, /while\s*\(index\.size\s*>\s*MAX_INDEX\)/);
  assert.match(chatSource, /function ensureSearchWorker\(\)/);
  assert.match(chatSource, /new Worker\('chat-search-worker\.js\?v=\d+'\)/);
  assert.match(chatSource, /const imgCache=new Map\(\);const imgWant=new Set\(\)/);
  assert.match(chatSource, /while\(imgCache\.size>24\)/);
  assert.match(chatSource, /while\(profs\.size>300\)/);
  assert.match(chatSource, /while\(asked\.size>500\)/);
});

test('virtualized rendering and network image requests remain bounded', () => {
  assert.match(chatSource, /rootMargin:\(window\.ZestPerf/);
  assert.match(chatSource, /Array\.from\(imgWant\)\.slice\(0,batch\)/);
  assert.match(chatSource, /Math\.min\(15000,800\*2\*\*retry\+\+\)/);
});
