// One place for every address the site talks to.
// Changing domains? Run: python3 tools/set-domain.py --help
self.ZEST_CFG = {
  SITE: 'https://projectzest.velytz.workers.dev',
  API: 'https://zestest.velytz.workers.dev/',
  WS: 'wss://zestest.velytz.workers.dev/ws',
  // the device model listed first in the ROM pop-up (roms.js); '' = only the models named in the releases
  DEVICE: 'A235F',
  // Cloudflare Turnstile site key for the suggestion form ('' = off). Needs the TURNSTILE_SECRET secret on the Worker and the CSP
  // additions listed in README ("Turnstile").
  TURNSTILE_SITEKEY: ''
};
