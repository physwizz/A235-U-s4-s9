// Focused lint: it looks for real bugs (typos in names, duplicate keys, unreachable code), not for style.
// Three kinds of code, three sets of globals.
const common = {
  Array: 'readonly', Object: 'readonly', Promise: 'readonly', JSON: 'readonly', Math: 'readonly', Date: 'readonly', Map: 'readonly', Set: 'readonly',
  WeakMap: 'readonly', Symbol: 'readonly', Number: 'readonly', String: 'readonly', Boolean: 'readonly', BigInt: 'readonly', RegExp: 'readonly', Error: 'readonly',
  Uint8Array: 'readonly', Uint32Array: 'readonly', ArrayBuffer: 'readonly', DataView: 'readonly', TextEncoder: 'readonly', TextDecoder: 'readonly',
  URL: 'readonly', URLSearchParams: 'readonly', Request: 'readonly', Response: 'readonly', Headers: 'readonly', fetch: 'readonly', crypto: 'readonly',
  console: 'readonly', setTimeout: 'readonly', clearTimeout: 'readonly', setInterval: 'readonly', clearInterval: 'readonly', atob: 'readonly', btoa: 'readonly',
  parseInt: 'readonly', parseFloat: 'readonly', isNaN: 'readonly', Intl: 'readonly', encodeURIComponent: 'readonly', decodeURIComponent: 'readonly',
  AbortSignal: 'readonly', AbortController: 'readonly', FormData: 'readonly', caches: 'readonly', WebSocketPair: 'readonly', WebSocket: 'readonly', Blob: 'readonly', structuredClone: 'readonly', queueMicrotask: 'readonly', globalThis: 'readonly',
};
const browser = {
  ...common, window: 'readonly', document: 'readonly', navigator: 'readonly', location: 'readonly', localStorage: 'readonly', sessionStorage: 'readonly',
  history: 'readonly', matchMedia: 'readonly', innerWidth: 'readonly', innerHeight: 'readonly', scrollY: 'readonly', scrollTo: 'readonly', addEventListener: 'readonly',
  requestAnimationFrame: 'readonly', cancelAnimationFrame: 'readonly', getComputedStyle: 'readonly', IntersectionObserver: 'readonly', MutationObserver: 'readonly',
  ResizeObserver: 'readonly', CustomEvent: 'readonly', Event: 'readonly', Node: 'readonly', NodeFilter: 'readonly', Notification: 'readonly', FileReader: 'readonly',
  Image: 'readonly', HTMLElement: 'readonly', confirm: 'readonly', prompt: 'readonly', alert: 'readonly', self: 'readonly', performance: 'readonly',
  screen: 'readonly', PerformanceObserver: 'readonly', requestIdleCallback: 'readonly', cancelIdleCallback: 'readonly', dispatchEvent: 'readonly', MediaRecorder: 'readonly', DecompressionStream: 'readonly', CompressionStream: 'readonly',
  ZestChatCache: 'readonly', ZestPerf: 'readonly', ZestRUM: 'readonly', ZestFlags: 'readonly', SUGGEST_URL: 'readonly', zLite: 'readonly', zt: 'readonly', zbind: 'readonly', zerr: 'readonly', zmsg: 'readonly', zloc: 'readonly',
  zsay: 'readonly', ZQ: 'readonly', zgo: 'readonly', URLSearchParams: 'readonly', Audio: 'readonly', Option: 'readonly', DOMParser: 'readonly', XMLSerializer: 'readonly',
  CSS: 'readonly', indexedDB: 'readonly', removeEventListener: 'readonly', visualViewport: 'readonly', scrollX: 'readonly', open: 'readonly', close: 'readonly', print: 'readonly', Worker: 'readonly',
};
const sw = { ...common, ZQ: 'readonly', self: 'readonly', clients: 'readonly', importScripts: 'readonly', registration: 'readonly', location: 'readonly' };
const node = { ...common, process: 'readonly', Buffer: 'readonly', setImmediate: 'readonly' };
const rules = {
  'no-undef': 'error', 'no-dupe-keys': 'error', 'no-dupe-args': 'error', 'no-dupe-else-if': 'error', 'no-duplicate-case': 'error',
  // variables:false = only reads in the SAME scope are flagged (the roms.js bug: a const read before its line throws a ReferenceError).
  // A function that runs later may use a variable declared further down; that is fine, so it is not flagged.
  'no-use-before-define': ['error', { functions: false, classes: false, variables: false }],
  'no-unreachable': 'error', 'no-unsafe-negation': 'error', 'no-self-assign': 'error', 'no-const-assign': 'error', 'no-func-assign': 'error',
  'no-redeclare': 'error', 'use-isnan': 'error', 'valid-typeof': 'error', 'no-empty-pattern': 'error', 'no-invalid-regexp': 'error',
  'no-unused-vars': ['warn', { args: 'none', caughtErrors: 'none', varsIgnorePattern: '^_' }],
};
export default [
  { ignores: ['node_modules/**', 'lang (*.js'] },
  { files: ['*.js'], languageOptions: { ecmaVersion: 2023, sourceType: 'script', globals: browser }, rules },
  // worker.js is the site's Cloudflare Worker (ES module); the admin panel modules are loaded with <script type="module">
  { files: ['worker.js', 'zest-studio*.js', 'admin-automation*.js', 'admin-backup-center*.js', 'admin-gitpush*.js', 'admin-security-audit*.js'], languageOptions: { ecmaVersion: 2023, sourceType: 'module', globals: browser }, rules },
  // config.js / suggest.js define SUGGEST_URL; the other pages read it
  { files: ['suggest.js'], languageOptions: { globals: { ...browser, SUGGEST_URL: 'writable' } }, rules: { ...rules, 'no-redeclare': 'off' } },
  { files: ['sw.js'], languageOptions: { ecmaVersion: 2023, sourceType: 'script', globals: sw }, rules },
  { files: ['zestest/**/*.js'], languageOptions: { ecmaVersion: 2023, sourceType: 'module', globals: common }, rules },
  // chat.js / rum.js are version-hashed (tools/build.py): editing them needs a version bump, so their unused-variable notes are silenced here instead
  { files: ['chat.js', 'rum.js'], rules: { 'no-unused-vars': 'off' } },
  // the visual audits run page code through Playwright's evaluate(), so browser globals are valid there
  { files: ['tools/*visual-audit.mjs'], languageOptions: { ecmaVersion: 2023, sourceType: 'module', globals: { ...node, ...browser } }, rules },
  { files: ['tests/**/*.mjs', 'tools/**/*.mjs', 'eslint.config.mjs'], languageOptions: { ecmaVersion: 2023, sourceType: 'module', globals: node }, rules },
];
