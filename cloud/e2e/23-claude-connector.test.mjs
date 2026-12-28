// Test 23: the Claude app, as a connector, asks about my training, logs a workout and undoes it.
// Speaks MCP to the real Worker's /mcp, on the real database engine, the way Claude's servers do.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { call, startWorker, TOKENS } from './harness.mjs';
import { BENCH, HEAVY_ID, loadHistory } from './data.mjs';

const PORT = Number(process.env.E2E_CLOUD_PORT_23 ?? 8793);

test('23. Claude reads and edits through the connector', { timeout: 300_000 }, async (t) => {
  const worker = await startWorker(PORT);
  t.after(() => worker.stop());
  const url = worker.url;
  const history = await loadHistory(url);
  // A zone with clock changes, as a real phone has.
  assert.equal((await call(url, '/api/sync', { token: TOKENS.sync, method: 'POST', body: { meta: { timezone: 'America/New_York' } } })).status, 200);

  let nextId = 1;
  const rpc = async (method, params = {}, token = TOKENS.mcp) => {
    const res = await fetch(`${url}/mcp`, {
      method: 'POST',
      headers: { authorization: `Bearer ${token}`, 'content-type': 'application/json', accept: 'application/json, text/event-stream' },
      body: JSON.stringify({ jsonrpc: '2.0', id: nextId++, method, params }),
    });
    return { status: res.status, body: res.status === 200 ? await res.json() : null };
  };
  const tool = async (name, args = {}) => {
    const { status, body } = await rpc('tools/call', { name, arguments: args });
    assert.equal(status, 200);
    return { text: body.result.content[0].text, failed: body.result.isError === true };
  };
  const rows = async (sql) => {
    const { text, failed } = await tool('query', { sql });
    assert.equal(failed, false, text);
    const [head, ...lines] = text.split('\n').filter((l) => l.startsWith('['));
    const cols = JSON.parse(head);
    return lines.map((l) => Object.fromEntries(JSON.parse(l).map((v, i) => [cols[i], v])));
  };
  const workouts = async () => (await call(url, '/api/export', { token: TOKENS.read })).body.tables.workouts.length;

  await t.test('only the connector token gets in', async () => {
    for (const token of ['wrong', TOKENS.read, TOKENS.edit, TOKENS.sync]) assert.equal((await rpc('tools/list', {}, token)).status, 401);
    // Not the web app's page: Claude would take it for a broken sign-in server.
    assert.equal((await fetch(`${url}/.well-known/oauth-protected-resource`)).status, 404);
    assert.equal((await fetch(`${url}/.well-known/oauth-authorization-server`)).status, 404);
  });

  await t.test('it connects and lists its tools', async () => {
    const init = await rpc('initialize', { protocolVersion: '2025-06-18', capabilities: {}, clientInfo: { name: 'e2e', version: '1' } });
    assert.equal(init.body.result.protocolVersion, '2025-06-18');
    assert.equal(init.body.result.serverInfo.name, 'stronger');
    const { body } = await rpc('tools/list');
    assert.deepEqual(body.result.tools.map((x) => x.name), ['status', 'query', 'preview_edit', 'apply_edit', 'list_edits', 'undo_edit']);
  });

  await t.test('it answers questions about my training', async () => {
    const status = await tool('status');
    assert.match(status.text, /Phone last synced: .*\(just now\)/);
    assert.match(status.text, /time zone America\/New_York/);
    assert.match(status.text, new RegExp(`- workouts: ${history.workouts},`));
    assert.match(status.text, /- Steps: 3,/);

    assert.deepEqual(await rows('SELECT COUNT(*) AS workouts, SUM(volume_kg) AS volume_kg, SUM(duration_min) AS minutes FROM v_workouts'), [
      { workouts: 35, volume_kg: 35700, minutes: 35 * 60 },
    ]);
    assert.deepEqual(await rows(`SELECT name, exercises, working_sets, pr_sets FROM v_workouts WHERE id = ${HEAVY_ID}`), [
      { name: 'Heavy Bench Day', exercises: 2, working_sets: 3, pr_sets: 1 },
    ]);
    assert.deepEqual(await rows("SELECT exercise, MAX(e1rm_kg) AS best, MAX(prs) AS prs FROM v_sets WHERE exercise LIKE '%Bench%' GROUP BY exercise"), [
      { exercise: 'Bench Press (Barbell)', best: 116.7, prs: 'weight, 1RM' },
    ]);
    assert.deepEqual(await rows('SELECT steps FROM v_health ORDER BY date'), [{ steps: 8000 }, { steps: 10000 }, { steps: 12000 }]);
    assert.deepEqual(await rows('SELECT title, duration_min FROM v_other_workouts'), [{ title: 'Evening Jog', duration_min: 45 }]);

    const sneaky = await tool('query', { sql: 'WITH x AS (SELECT 1) DELETE FROM sets' });
    assert.equal(sneaky.failed, true);
    assert.deepEqual(await rows('SELECT COUNT(*) AS n FROM sets'), [{ n: history.sets }]);
  });

  await t.test('it logs a workout, and undoes it', async () => {
    const edit = {
      note: 'log a missed session',
      upserts: {
        workouts: [{ _ref: 'w', name: 'Missed Session', started_at: '2026-12-01 18:30', ended_at: '2026-12-01 19:15' }],
        sets: [{ workout_id: '@w', exercise_id: BENCH, exercise_index: 0, set_index: 0, weight_kg: 60, reps: 8 }],
      },
    };
    const preview = await tool('preview_edit', edit);
    assert.match(preview.text, /Nothing saved yet/);
    assert.equal(await workouts(), history.workouts);

    const saved = await tool('apply_edit', edit);
    const id = Number(saved.text.match(/^Saved as edit (\d+)/)?.[1]);
    assert.ok(id > 0, saved.text);
    assert.deepEqual(await rows("SELECT date, start_local, duration_min, volume_kg FROM v_workouts WHERE name = 'Missed Session'"), [
      { date: '2026-12-01', start_local: '2026-12-01 18:30', duration_min: 45, volume_kg: 480 },
    ]);
    // The phone is offered the change on its next sync.
    const changes = await call(url, '/api/changes?since=0', { token: TOKENS.sync });
    assert.equal(changes.body.changes.workouts.length, 1);
    assert.match((await tool('list_edits')).text, /log a missed session/);

    assert.match((await tool('undo_edit', { edit_id: id })).text, new RegExp(`Edit ${id} is undone`));
    assert.equal(await workouts(), history.workouts);
  });
});
