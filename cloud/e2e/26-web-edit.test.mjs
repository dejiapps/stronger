// Test 26: I fix, add and delete workouts on the website, and undo each.
// Playwright against the built web app served by the real Worker running locally, signed in with
// the edit token. Checks what the server stored after every step, and that the phone would be told.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { chromium } from 'playwright';
import { call, startWorker, TOKENS } from './harness.mjs';
import { HEAVY_ID, loadHistory } from './data.mjs';

const PORT = Number(process.env.E2E_CLOUD_PORT_26 ?? 8796);
const T = 20_000;
const HEAVY_FIRST_SET = 69; // fillers 1..34 own sets 1..68

test('26. I fix, add and delete workouts on the website, and undo each', { timeout: 300_000 }, async (t) => {
  const worker = await startWorker(PORT);
  const browser = await chromium.launch();
  t.after(async () => {
    await browser.close().catch(() => {});
    await worker.stop();
  });
  const url = worker.url;
  const loaded = await loadHistory(url);
  const read = async (path) => (await call(url, path, { token: TOKENS.read })).body;
  const original = await read(`/api/workouts/${HEAVY_ID}`);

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

  await t.test('the edit token signs in and says so', async () => {
    await page.goto(url);
    await page.getByPlaceholder('Access token').fill(TOKENS.edit);
    await page.getByRole('button', { name: 'Sign in' }).click();
    await title('Overview');
    await page.locator('nav.nav-rail').getByRole('button', { name: 'Settings' }).click();
    const dialog = page.locator('dialog[open]');
    await dialog.getByText('Signed in with the edit token').waitFor({ timeout: T });
    await dialog.getByRole('button', { name: 'Done' }).click();
    noProblems('after sign in');
  });

  await t.test('fixing a workout: a new name, a heavier set and one more set', async () => {
    await page.goto(`${url}/workouts/${HEAVY_ID}`);
    await title('Heavy Bench Day');
    await main.getByRole('button', { name: 'Edit' }).click();
    await title('Edit workout');
    await main.getByLabel('Name').fill('Heavy Bench Day (fixed)');
    await main.getByLabel('Bench Press (Barbell), set 1: weight').fill('105');
    await main.getByRole('button', { name: 'Add set to Squat (Barbell)' }).click();
    await main.getByLabel('Squat (Barbell), set 2: reps').fill('3');
    await main.getByRole('button', { name: 'Save' }).click();
    await snack('Workout saved.');
    await title('Heavy Bench Day \\(fixed\\)');
    assert.match(await main.locator('.card', { has: page.locator('a', { hasText: 'Bench Press (Barbell)' }) }).innerText(), /105 kg × 5/);
    assert.match(await main.locator('.card', { hasText: 'Squat (Barbell)' }).last().innerText(), /140 kg × 3/);

    const now = await read(`/api/workouts/${HEAVY_ID}`);
    assert.equal(now.workout.name, 'Heavy Bench Day (fixed)');
    assert.equal(now.workout.started_at, original.workout.started_at, 'times left alone');
    assert.equal(now.sets.length, 4);
    assert.equal(now.sets.find((s) => s.id === HEAVY_FIRST_SET).weight_kg, 105);
    const added = now.sets.find((s) => s.id < 0);
    assert.deepEqual([added.exercise_index, added.set_index, added.weight_kg, added.reps], [1, 1, 140, 3]);
    // The phone asks for cloud changes before it pushes; this is what brings the edit down.
    const changes = (await call(url, '/api/changes?since=0', { token: TOKENS.sync })).body.changes;
    assert.equal(changes.workouts[0].row.name, 'Heavy Bench Day (fixed)');
    assert.equal(changes.sets.length, 2);
    noProblems('after an edit');
  });

  await t.test('Undo puts the workout back exactly', async () => {
    await undo();
    await snack('Undone.');
    await title('Heavy Bench Day');
    assert.deepEqual(await read(`/api/workouts/${HEAVY_ID}`), original);
    noProblems('after undo');
  });

  await t.test('a mistyped number is refused before anything is sent', async () => {
    await main.getByRole('button', { name: 'Edit' }).click();
    await main.getByLabel('Bench Press (Barbell), set 1: weight').fill('heavy');
    await main.getByRole('button', { name: 'Save' }).click();
    await main.getByText('Bench Press (Barbell), set 1: weight must be a number').waitFor({ timeout: T });
    await main.getByRole('button', { name: 'Cancel' }).click();
    await title('Heavy Bench Day');
    assert.deepEqual(await read(`/api/workouts/${HEAVY_ID}`), original);
  });

  let addedId;
  await t.test('adding a workout I forgot to log', async () => {
    await page.goto(`${url}/history`);
    await main.getByRole('link', { name: 'Add workout' }).click();
    await title('Add workout');
    await main.getByLabel('Name').fill('Catch-up');
    await main.getByLabel('Date').fill('2026-01-15');
    await main.getByLabel('Started').fill('07:00');
    await main.getByLabel('Ended').fill('07:45');
    await main.getByRole('button', { name: 'Add exercise' }).click();
    const picker = page.locator('dialog[open]');
    await picker.getByPlaceholder('Search exercises').fill('zott');
    await picker.getByRole('button', { name: /Zottman Curl/ }).click();
    await main.getByLabel('Zottman Curl, set 1: weight').fill('12.5');
    await main.getByLabel('Zottman Curl, set 1: reps').fill('10');
    await main.getByRole('button', { name: 'Save' }).click();
    await snack('Workout added.');
    await title('Catch-up');
    addedId = Number(new URL(page.url()).pathname.split('/').pop());
    assert.ok(addedId < 0, `a workout added in the cloud gets a negative id, got ${addedId}`);
    const now = await read(`/api/workouts/${addedId}`);
    assert.equal(now.workout.started_at, Date.UTC(2026, 0, 15, 7, 0));
    assert.equal(now.workout.ended_at, Date.UTC(2026, 0, 15, 7, 45));
    assert.deepEqual(now.sets.map((s) => [s.weight_kg, s.reps, s.type]), [[12.5, 10, 'NORMAL']]);
    assert.equal((await read('/api/overview')).totals.workouts, loaded.workouts + 1);
    noProblems('after adding');
  });

  await t.test('deleting it, then Undo brings it back', async () => {
    await main.getByRole('button', { name: 'Edit' }).click();
    await main.getByRole('button', { name: 'Delete workout' }).click();
    await snack('Deleted “Catch-up”.');
    await title('History');
    assert.equal((await call(url, `/api/workouts/${addedId}`, { token: TOKENS.read })).status, 404);
    await undo();
    await snack('Undone.');
    await title('Catch-up');
    assert.equal((await read(`/api/workouts/${addedId}`)).sets.length, 1);
    // The 404 above was this test's own request, not the page's.
    noProblems('after deleting and undoing');
  });

  await context.close();
});
