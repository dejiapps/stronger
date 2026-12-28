// Test 27: I change, add and delete templates on the website.
// Playwright against the built web app served by the real Worker running locally, signed in with
// the edit token. Checks what the server stored, and that a program loses a deleted template's day.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { chromium } from 'playwright';
import { call, columnsOf, row, startWorker, TOKENS } from './harness.mjs';
import { BENCH, loadHistory, PLANK, SQUAT } from './data.mjs';

const PORT = Number(process.env.E2E_CLOUD_PORT_27 ?? 8797);
const T = 20_000;

test('27. I change, add and delete templates on the website', { timeout: 300_000 }, async (t) => {
  const worker = await startWorker(PORT);
  const browser = await chromium.launch();
  t.after(async () => {
    await browser.close().catch(() => {});
    await worker.stop();
  });
  const url = worker.url;
  await loadHistory(url);
  // A program whose two days are both Push Day (template 1).
  const cols = await columnsOf(url);
  const weeks = JSON.stringify([{ days: [{ key: 1, templateId: 1 }, { key: 2, templateId: 1 }] }]);
  const synced = await call(url, '/api/sync', { token: TOKENS.sync, method: 'POST', body: { upserts: { programs: [row(cols, 'programs', { id: 1, name: 'Strength', weeks, created_at: 1, is_current: 1 })] } } });
  assert.equal(synced.status, 200);
  const stored = async () => (await call(url, '/api/export', { token: TOKENS.read })).body.tables;
  const template = async (name) => (await stored()).templates.find((x) => x.name === name);

  const context = await browser.newContext({ locale: 'en-US', timezoneId: 'UTC', viewport: { width: 1280, height: 900 } });
  const page = await context.newPage();
  const problems = [];
  page.on('console', (m) => { if (m.type() === 'error') problems.push(`console.error: ${m.text()}`); });
  page.on('pageerror', (e) => problems.push(`pageerror: ${e.message}`));
  page.on('requestfailed', (r) => { if (!/ERR_ABORTED/.test(r.failure()?.errorText ?? '')) problems.push(`request failed: ${r.url()} ${r.failure()?.errorText}`); });
  const noProblems = (when) => assert.deepEqual(problems, [], `browser errors ${when}`);
  const main = page.locator('main.main');
  const title = (text) => main.locator('.top-bar .title', { hasText: new RegExp(`^${text}$`) }).waitFor({ timeout: T });
  const snack = (text) => page.locator('.snack', { hasText: text }).waitFor({ timeout: T });
  const undo = () => page.locator('.snack').getByRole('button', { name: 'Undo' }).click();
  const pick = async (search, name) => {
    await main.getByRole('button', { name: 'Add exercise' }).click();
    const picker = page.locator('dialog[open]');
    await picker.getByPlaceholder('Search exercises').fill(search);
    await picker.getByRole('button', { name }).click();
  };

  await page.goto(url);
  await page.getByPlaceholder('Access token').fill(TOKENS.edit);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await title('Overview');

  await t.test('changing a template: a heavier set, one more exercise, a new order', async () => {
    await page.goto(`${url}/templates`);
    await main.getByRole('link', { name: 'Edit Push Day' }).click();
    await title('Edit template');
    await main.getByLabel('Name').fill('Push Day A');
    await main.getByLabel('Bench Press (Barbell), set 1: weight').fill('62.5');
    await pick('squat', /Squat \(Barbell\)/);
    await main.getByLabel('Squat (Barbell), set 1: weight').fill('100');
    await main.getByLabel('Squat (Barbell), set 1: reps').fill('5');
    await main.getByRole('button', { name: 'Move Squat (Barbell) up' }).click();
    await main.getByRole('button', { name: 'Save' }).click();
    await snack('Template saved.');
    await title('Templates');
    const card = main.locator('.card', { hasText: 'Push Day A' });
    assert.match(await card.innerText(), /Squat \(Barbell\)\s*1 set\s*Bench Press \(Barbell\)\s*3 sets/);
    assert.deepEqual(JSON.parse((await template('Push Day A')).exercises), [
      { exerciseId: SQUAT, sets: [{ type: 'NORMAL', weightKg: 100, reps: 5 }] },
      { exerciseId: BENCH, sets: [{ weightKg: 62.5, reps: 8 }, { weightKg: 60, reps: 8 }, { weightKg: 60, reps: 8 }] },
    ]);
    // The phone asks for cloud changes before it pushes; this is what brings the edit down.
    assert.equal((await call(url, '/api/changes?since=0', { token: TOKENS.sync })).body.changes.templates[0].row.name, 'Push Day A');
    await undo();
    await snack('Undone.');
    await main.locator('.card', { hasText: 'Push Day' }).first().waitFor({ timeout: T });
    assert.equal((await template('Push Day')).id, 1);
    noProblems('after changing a template');
  });

  await t.test('a new template', async () => {
    await main.getByRole('link', { name: 'New template' }).click();
    await title('New template');
    await main.getByRole('button', { name: 'Save' }).click();
    await main.getByText('Give the template a name.').waitFor({ timeout: T });
    await main.getByLabel('Name').fill('Core');
    await pick('plank', /Plank/);
    await main.getByLabel('Plank, set 1: time').fill('1:30');
    await main.getByRole('button', { name: 'Add set to Plank' }).click();
    await main.getByRole('button', { name: 'Save' }).click();
    await snack('Template added.');
    await main.locator('.card', { hasText: 'Core' }).waitFor({ timeout: T });
    const core = await template('Core');
    assert.ok(core.id < 0, 'a template added in the cloud gets a negative id');
    assert.deepEqual(JSON.parse(core.exercises), [{ exerciseId: PLANK, sets: [{ type: 'NORMAL', seconds: 90 }, { type: 'NORMAL', seconds: 90 }] }]);
    noProblems('after adding a template');
  });

  await t.test('deleting a template takes its days out of the program, and Undo puts them back', async () => {
    await main.getByRole('link', { name: 'Edit Push Day' }).click();
    await main.getByRole('button', { name: 'Delete template' }).click();
    await snack('Deleted “Push Day”.');
    await title('Templates');
    assert.equal(await main.locator('.card', { hasText: 'Push Day' }).count(), 0);
    let now = await stored();
    assert.equal(now.templates.some((x) => x.id === 1), false);
    assert.deepEqual(JSON.parse(now.programs[0].weeks), [{ days: [] }]);
    await undo();
    await snack('Undone.');
    await main.locator('.card', { hasText: 'Push Day' }).waitFor({ timeout: T });
    now = await stored();
    assert.equal(now.templates.some((x) => x.id === 1), true);
    assert.equal(now.programs[0].weeks, weeks);
    noProblems('after deleting a template');
  });

  await context.close();
});
