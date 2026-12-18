import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
const read = name => readFile(new URL('../' + name, import.meta.url), 'utf8');
const [chat, worker, server, css, html] = await Promise.all([
  read('chat.js'), read('chat-search-worker.js'), read('zestest/parts/chat.js'), read('chat.css'), read('chat.html')
]);

test('chat uses measured DOM row placeholders and restores original rows', () => {
  assert.match(chat, /const virtualRows=new WeakMap\(\)/);
  assert.match(chat, /function virtualizeRow\(real\)/);
  assert.match(chat, /function restoreRow\(placeholder\)/);
  assert.match(chat, /placeholder\.replaceWith\(real\)/);
  assert.match(chat, /rootMargin:/);
  assert.match(css, /\.ch-m\.z-vplaceholder/);
});

test('search worker is lazy and receives bounded idle chunks', () => {
  assert.match(chat, /new Worker\('chat-search-worker\.js\?v=\d+'\)/);
  assert.match(chat, /seed\.slice\(at,at\+100\)/);
  assert.match(chat, /requestIdleCallback/);
  assert.match(worker, /if \(!data\.append\) index\.clear\(\)/);
  assert.match(worker, /while \(index\.size > MAX_INDEX\)/);
});

test('history and older-message APIs batch reaction reads', () => {
  assert.match(server, /withReactions\(rows\)/);
  assert.match(server, /SELECT mid,uid,e FROM reacts WHERE mid IN/);
  assert.match(server, /this\.withReactions\(this\.sql\.exec/);
  assert.doesNotMatch(server, /ORDER BY id DESC LIMIT \$\{OLDER\}[^\n]*\.map\(r => \(\{ \.\.\.this\.pub\(r\), r: this\.reactions\(r\.id\) \}\)\)/);
});

test('image batches use one indexed SQL lookup and low-priority lazy image loading', () => {
  assert.match(server, /SELECT i\.mid id,i\.img FROM imgs i JOIN msgs s ON s\.id=i\.mid WHERE i\.mid IN/);
  assert.match(chat, /fetchPriority='low'/);
  assert.match(chat, /i\.loading='lazy';i\.decoding='async'/);
});

test('chat assets remain versioned and the worker is only loaded on demand', () => {
  assert.match(html, /chat\.js\?v=\d+/);
  assert.match(chat, /if\(searchWorker\|\|!\('Worker' in window\)\)return searchWorker/);
});
