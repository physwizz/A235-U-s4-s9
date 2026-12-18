import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { spawnSync } from 'node:child_process';

const read = (name) => readFile(new URL(`../${name}`, import.meta.url), 'utf8');

test('production deployment requires an explicit manual workflow input', async () => {
  const workflow = await read('.github/workflows/ci.yml');
  assert.match(workflow, /workflow_dispatch:[\s\S]*deploy_production:[\s\S]*type: boolean/);
  assert.match(workflow, /if: github\.event_name == 'workflow_dispatch' && inputs\.deploy_production == true/);
  assert.doesNotMatch(workflow, /if: github\.event_name == 'push' && github\.ref == 'refs\/heads\/main'/);
});

test('staging smoke workflow is manual, read-only, and uses dedicated staging variables', async () => {
  const workflow = await read('.github/workflows/staging-smoke.yml');
  const script = await read('tools/staging-smoke.py');
  assert.match(workflow, /workflow_dispatch:/);
  assert.match(workflow, /vars\.STAGING_SITE_URL/);
  assert.match(workflow, /vars\.STAGING_API_URL/);
  assert.match(workflow, /tools\/staging-smoke\.py/);
  assert.match(script, /GET-only/);
  assert.match(script, /STAGING_SMOKE_BLOCKED/);
  assert.match(script, /configured_origin\('SITE'\)/);
  assert.match(script, /configured_origin\('API'\)/);
  assert.doesNotMatch(workflow, /wrangler deploy|npm run deploy/);
});

test('staging smoke fails closed when staging endpoints are missing or point to production', () => {
  const missing = spawnSync('python3', ['tools/staging-smoke.py'], {
    cwd: new URL('..', import.meta.url), encoding: 'utf8', env: { ...process.env, STAGING_SITE_URL: '', STAGING_API_URL: '' }
  });
  assert.equal(missing.status, 2);
  assert.match(missing.stdout, /set STAGING_SITE_URL and STAGING_API_URL/);

  const production = spawnSync('python3', ['tools/staging-smoke.py'], {
    cwd: new URL('..', import.meta.url), encoding: 'utf8', env: {
      ...process.env,
      STAGING_SITE_URL: 'https://projectzest.velytz.workers.dev',
      STAGING_API_URL: 'https://zestest.velytz.workers.dev'
    }
  });
  assert.equal(production.status, 2);
  assert.match(production.stdout, /points to a production origin/);
});
