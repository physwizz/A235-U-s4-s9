#!/usr/bin/env node
// Evaluate one or more Lighthouse JSON reports against explicit performance budgets.
// Usage: node tools/lighthouse-budget.mjs lighthouse-reports/*.json
import fs from 'node:fs';
import path from 'node:path';

const limits = {
  performance: Number(process.env.MIN_PERFORMANCE ?? 0.90),
  accessibility: Number(process.env.MIN_ACCESSIBILITY ?? 0.90),
  'best-practices': Number(process.env.MIN_BEST_PRACTICES ?? 0.90),
  seo: Number(process.env.MIN_SEO ?? 0.90),
  'largest-contentful-paint': Number(process.env.MAX_LCP_MS ?? 2500),
  'cumulative-layout-shift': Number(process.env.MAX_CLS ?? 0.10),
  'total-blocking-time': Number(process.env.MAX_TBT_MS ?? 200),
};
const files = process.argv.slice(2).filter(f => fs.existsSync(f) && f.endsWith('.json'));
if (!files.length) {
  console.error('No Lighthouse JSON reports found. Pass one or more report paths.');
  process.exit(2);
}
let failed = false;
for (const file of files) {
  const report = JSON.parse(fs.readFileSync(file, 'utf8'));
  const audits = report.audits ?? {};
  const categories = report.categories ?? {};
  console.log(`\n${path.basename(file)} — ${report.finalDisplayedUrl ?? report.requestedUrl ?? 'unknown URL'}`);
  for (const [key, min] of Object.entries(Object.fromEntries(Object.entries(limits).filter(([k]) => ['performance','accessibility','best-practices','seo'].includes(k))))) {
    const score = categories[key]?.score;
    const ok = Number.isFinite(score) && score >= min;
    console.log(`  ${key.padEnd(18)} ${Number.isFinite(score) ? `${Math.round(score * 100)}/100` : 'N/A'} (min ${Math.round(min * 100)}) ${ok ? 'PASS' : 'FAIL'}`);
    if (!ok) failed = true;
  }
  for (const [key, max] of Object.entries(limits).filter(([k]) => !['performance','accessibility','best-practices','seo'].includes(k))) {
    const value = audits[key]?.numericValue;
    const ok = Number.isFinite(value) && value <= max;
    const unit = key === 'cumulative-layout-shift' ? '' : ' ms';
    console.log(`  ${key.padEnd(28)} ${Number.isFinite(value) ? `${Math.round(value * 100) / 100}${unit}` : 'N/A'} (max ${max}${unit}) ${ok ? 'PASS' : 'FAIL'}`);
    if (!ok) failed = true;
  }
}
process.exit(failed ? 1 : 0);
