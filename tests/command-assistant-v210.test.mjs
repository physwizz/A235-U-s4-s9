import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
const read=f=>readFileSync(new URL('../'+f,import.meta.url),'utf8');
test('v210 Command Center exposes local search, keyboard shortcuts and existing tools',()=>{const h=read('command-center.html'),j=read('command-center.js');for(const id of ['zccQuery','zccCommands','zccEmpty'])assert.match(h,new RegExp(`id="${id}"`));assert.match(j,/ctrlKey\|\|e\.metaKey/);assert.match(j,/item\.hidden=!show/);for(const page of ['performance.html','resilience.html','settings.html','hub.html','chat.html','download.html','assistant.html'])assert.ok(h.includes(`href="${page}"`));});
test('v211 Assistant is local-only, accessible and does not make remote requests',()=>{const h=read('assistant.html'),j=read('assistant.js');assert.match(h,/aria-live="polite"/);assert.match(h,/not a connected large language model/i);assert.match(j,/const guides=/);assert.doesNotMatch(j,/fetch\s*\(|XMLHttpRequest|WebSocket/);for(const topic of ['performance','privacy','draft','setting','offline','download'])assert.ok(j.includes(topic));});
test('Settings page links to both new experiences',()=>{const h=read('settings.html');assert.match(h,/href="command-center\.html"/);assert.match(h,/href="assistant\.html"/);});
