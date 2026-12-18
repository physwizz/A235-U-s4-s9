// stand-in for the RL Durable Object namespace: runs the real RateLimiter class with in-memory storage
import { RateLimiter } from '../zestest/limiter.js';
export function fakeRL() {
  const objs = new Map();
  return {
    objs,
    idFromName: (n) => n,
    get(id) {
      if (!objs.has(id)) {
        const store = new Map();
        objs.set(id, new RateLimiter({ storage: {
          get: async (k) => store.get(k), put: async (k, v) => { store.set(k, v); },
          deleteAll: async () => store.clear(), delete: async (k) => { for (const x of [].concat(k)) store.delete(x); }, setAlarm: async () => {},
        } }));
      }
      const o = objs.get(id);
      // a real Durable Object handles one request at a time; do the same here
      return { fetch: (u, init) => (o.q = (o.q || Promise.resolve()).then(() => o.fetch(new Request(u, init)))) };
    },
  };
}
