import { beforeEach, describe, expect, it } from 'vitest';
import worker from '../worker/index';
import { localToMs, msToLocal, spansOf } from '../worker/views';
import { testDb } from './d1';

// Workers' crypto has timingSafeEqual; Node's doesn't.
Object.defineProperty(crypto.subtle, 'timingSafeEqual', {
  value: (a: ArrayBuffer, b: ArrayBuffer) => Buffer.from(a).equals(Buffer.from(b)),
  configurable: true,
});

const TOKEN = 'mcp-token-that-is-long-enough-to-pass-0123456789';
const HOUR = 3_600_000;

let sqlite: ReturnType<typeof testDb>['sqlite'];
let env: { DB: D1Database; ASSETS: Fetcher; SYNC_TOKEN: string; READ_TOKEN: string; EDIT_TOKEN: string; MCP_TOKEN?: string };

const send = (body: unknown, token: string | null = TOKEN, method = 'POST') =>
  worker.fetch(
    new Request('https://x.test/mcp', { method, headers: token ? { authorization: `Bearer ${token}` } : {}, body: method === 'POST' ? JSON.stringify(body) : undefined }),
    env,
  );
const rpc = async (method: string, params: unknown = {}) => {
  const res = await send({ jsonrpc: '2.0', id: 1, method, params });
  expect(res.status).toBe(200);
  return (await res.json()) as { result?: any; error?: { code: number; message: string } };
};
/** A tool's text and whether it reported an error. */
const tool = async (name: string, args: unknown = {}) => {
  const { result } = await rpc('tools/call', { name, arguments: args });
  return { text: result.content[0].text as string, failed: result.isError === true };
};
/** A query's rows as objects. */
const rows = async (sql: string, limit?: number) => {
  const { text, failed } = await tool('query', { sql, limit });
  expect(failed, text).toBe(false);
  if (text === 'No rows.') return [];
  const [head, ...lines] = text.split('\n').filter((l) => l.startsWith('['));
  const cols = JSON.parse(head) as string[];
  return lines.map((l) => Object.fromEntries((JSON.parse(l) as unknown[]).map((v, i) => [cols[i], v])));
};
const count = (table: string) => (sqlite.prepare(`SELECT COUNT(*) AS n FROM ${table}`).get() as { n: number }).n;

// London: winter is UTC, summer an hour ahead.
const JAN = Date.UTC(2026, 0, 10, 23, 30); // 23:30 on the 10th
const JUL = Date.UTC(2026, 6, 10, 23, 30); // 00:30 on the 11th

beforeEach(() => {
  const t = testDb();
  sqlite = t.sqlite;
  env = { DB: t.db, ASSETS: { fetch: async () => new Response('<html>the web app</html>') } as unknown as Fetcher, SYNC_TOKEN: 'write', READ_TOKEN: 'read', EDIT_TOKEN: 'edit', MCP_TOKEN: TOKEN };
  sqlite.exec(`
    INSERT INTO meta (key, value) VALUES ('timezone', 'Europe/London'), ('unit', 'LB'), ('weekly_goal', '4'), ('last_sync_at', '${Date.now() - 2 * HOUR}');
    INSERT INTO exercises (id, name, body_part, equipment, tracking) VALUES
      (1, 'Bench Press', 'CHEST', 'BARBELL', 'WEIGHT_REPS'), (2, 'Assisted Pull Up', 'BACK', 'ASSISTED_BODYWEIGHT', 'WEIGHT_REPS'), (3, 'Leg Press', 'LEGS', 'MACHINE', 'WEIGHT_REPS');
    INSERT INTO machines (id, name) VALUES (1, 'Old leg press');
    INSERT INTO workouts (id, name, started_at, ended_at, paused_ms) VALUES (1, 'Winter', ${JAN}, ${JAN + HOUR}, ${10 * 60_000}), (2, 'Summer', ${JUL}, ${JUL + HOUR}, 0), (3, 'Empty', ${JUL + 24 * HOUR}, ${JUL + 25 * HOUR}, 0);
    INSERT INTO sets (id, workout_id, exercise_id, exercise_index, set_index, type, weight_kg, reps, pr_mask, pause_reps) VALUES
      (1, 1, 1, 0, 0, 'WARMUP', 40, 10, 0, '[]'), (2, 1, 1, 0, 1, 'NORMAL', 100, 5, 3, '[]'), (3, 1, 1, 0, 2, 'NORMAL', 100, 8, 0, '[2,1]'),
      (4, 1, 2, 1, 0, 'NORMAL', 20, 6, 64, '[]');
    INSERT INTO sets (id, workout_id, exercise_id, exercise_index, set_index, type, reps, machine_id, plates, pr_mask, pause_reps) VALUES (5, 2, 3, 0, 0, 'NORMAL', 10, 1, 6, 0, '[]');
    INSERT INTO measurements (id, kind, taken_at, value) VALUES (1, 'WEIGHT', ${JUL}, 80.5);
    INSERT INTO measurements (id, kind, taken_at, value, hc_id) VALUES (2, 'WEIGHT', ${JAN}, 81, 'scale-1');
    INSERT INTO health_days (id, date, steps, sleep_minutes, sleep_start, sleep_end) VALUES (20644, '2026-07-10', 9000, 450, ${JUL - 24 * HOUR}, ${JUL - 16.5 * HOUR}), (20645, '2026-07-11', NULL, NULL, NULL, NULL);
  `);
});

describe('who gets in', () => {
  it('turns away a missing or wrong token, and the other tokens', async () => {
    for (const token of [null, 'nope', 'write', 'edit', 'read']) {
      const res = await send({ jsonrpc: '2.0', id: 1, method: 'tools/list' }, token);
      expect(res.status).toBe(401);
      expect(res.headers.get('www-authenticate')).toBe('Bearer');
    }
  });

  it('stays shut without MCP_TOKEN, or with one too short to be random', async () => {
    env.MCP_TOKEN = undefined;
    expect((await send({ jsonrpc: '2.0', id: 1, method: 'ping' }, 'undefined')).status).toBe(401);
    env.MCP_TOKEN = 'short';
    expect((await send({ jsonrpc: '2.0', id: 1, method: 'ping' }, 'short')).status).toBe(401);
  });

  it("doesn't open /api", async () => {
    const res = await worker.fetch(new Request('https://x.test/api/export', { headers: { authorization: `Bearer ${TOKEN}` } }), env);
    expect(res.status).toBe(401);
  });

  it('answers 404, not the web app, where Claude looks for a sign-in server', async () => {
    const res = await worker.fetch(new Request('https://x.test/.well-known/oauth-protected-resource'), env);
    expect(res.status).toBe(404);
  });
});

describe('protocol', () => {
  it('initializes with the version asked for, or the newest it knows', async () => {
    const a = await rpc('initialize', { protocolVersion: '2025-06-18', capabilities: {}, clientInfo: { name: 't', version: '1' } });
    expect(a.result.protocolVersion).toBe('2025-06-18');
    expect(a.result.capabilities).toEqual({ tools: {} });
    expect(a.result.instructions).toContain('status');
    expect((await rpc('initialize', { protocolVersion: '1999-01-01' })).result.protocolVersion).toBe('2025-11-25');
  });

  it('lists tools, marking the ones that only read', async () => {
    const { result } = await rpc('tools/list');
    const hints = Object.fromEntries(result.tools.map((t: any) => [t.name, t.annotations.readOnlyHint]));
    expect(hints).toEqual({ status: true, query: true, preview_edit: true, apply_edit: false, list_edits: true, undo_edit: false });
    for (const t of result.tools) expect(t.inputSchema.type).toBe('object');
  });

  it('accepts notifications without answering, and refuses GET', async () => {
    const res = await send({ jsonrpc: '2.0', method: 'notifications/initialized' });
    expect(res.status).toBe(202);
    expect(await res.text()).toBe('');
    expect((await send(null, TOKEN, 'GET')).status).toBe(405);
  });

  it('reports unknown methods and tools, and bad JSON', async () => {
    expect((await rpc('nope')).error?.code).toBe(-32601);
    expect((await rpc('tools/call', { name: 'nope' })).error?.code).toBe(-32602);
    const res = await worker.fetch(new Request('https://x.test/mcp', { method: 'POST', headers: { authorization: `Bearer ${TOKEN}` }, body: '{' }), env);
    expect(res.status).toBe(400);
  });

  it('answers a batch in order', async () => {
    const res = await send([{ jsonrpc: '2.0', id: 'a', method: 'ping' }, { jsonrpc: '2.0', method: 'notifications/initialized' }, { jsonrpc: '2.0', id: 'b', method: 'tools/list' }]);
    expect(((await res.json()) as { id: string }[]).map((a) => a.id)).toEqual(['a', 'b']);
  });
});

describe('time zones', () => {
  it('finds the clock changes', () => {
    const spans = spansOf('Europe/London');
    const at = (ms: number) => spans.find((s) => ms >= s.lo && ms < s.hi)!.off;
    expect(at(JAN)).toBe(0);
    expect(at(JUL)).toBe(HOUR);
    // 01:00 UTC on 29 March 2026 is when the clocks went forward.
    expect(at(Date.UTC(2026, 2, 29, 0, 59))).toBe(0);
    expect(at(Date.UTC(2026, 2, 29, 1, 0))).toBe(HOUR);
    expect(spansOf('UTC')).toHaveLength(1);
  });

  it('turns local times into moments and back', () => {
    expect(localToMs('2026-07-11 00:30', 'Europe/London')).toBe(JUL);
    expect(localToMs('2026-01-10T23:30', 'Europe/London')).toBe(JAN);
    expect(localToMs('2026-07-11', 'America/New_York')).toBe(Date.UTC(2026, 6, 11, 4));
    expect(localToMs('next tuesday', 'UTC')).toBeNull();
    expect(msToLocal(JUL, 'Europe/London')).toBe('2026-07-11 00:30');
  });
});

describe('query', () => {
  it('gives workouts local dates and worked-out figures', async () => {
    expect(await rows('SELECT id, date, weekday, start_local, duration_min, exercises, working_sets, volume_kg, pr_sets FROM v_workouts ORDER BY id')).toEqual([
      { id: 1, date: '2026-01-10', weekday: 'Sat', start_local: '2026-01-10 23:30', duration_min: 50, exercises: 2, working_sets: 3, volume_kg: 1300, pr_sets: 2 },
      // Only plates of unknown weight: volume is unknown, not zero.
      { id: 2, date: '2026-07-11', weekday: 'Sat', start_local: '2026-07-11 00:30', duration_min: 60, exercises: 1, working_sets: 1, volume_kg: null, pr_sets: 0 },
      { id: 3, date: '2026-07-12', weekday: 'Sun', start_local: '2026-07-12 00:30', duration_min: 60, exercises: 0, working_sets: 0, volume_kg: 0, pr_sets: 0 },
    ]);
  });

  it('gives sets their one-rep max, volume and records', async () => {
    expect(await rows('SELECT set_id, exercise, straight_reps, e1rm_kg, volume_kg, prs, machine, plates, e1rm_plates FROM v_sets ORDER BY set_id')).toEqual([
      { set_id: 1, exercise: 'Bench Press', straight_reps: 10, e1rm_kg: 53.3, volume_kg: null, prs: null, machine: null, plates: null, e1rm_plates: null },
      { set_id: 2, exercise: 'Bench Press', straight_reps: 5, e1rm_kg: 116.7, volume_kg: 500, prs: 'weight, 1RM', machine: null, plates: null, e1rm_plates: null },
      { set_id: 3, exercise: 'Bench Press', straight_reps: 5, e1rm_kg: 116.7, volume_kg: 800, prs: null, machine: null, plates: null, e1rm_plates: null },
      { set_id: 4, exercise: 'Assisted Pull Up', straight_reps: 6, e1rm_kg: null, volume_kg: null, prs: 'least assist', machine: null, plates: null, e1rm_plates: null },
      { set_id: 5, exercise: 'Leg Press', straight_reps: 10, e1rm_kg: null, volume_kg: null, prs: null, machine: 'Old leg press', plates: 6, e1rm_plates: 8 },
    ]);
  });

  it('reads health days and measurements', async () => {
    expect(await rows("SELECT date, weekday, steps, sleep_h, sleep_start, sleep_end FROM v_health WHERE steps IS NOT NULL")).toEqual([
      { date: '2026-07-10', weekday: 'Fri', steps: 9000, sleep_h: 7.5, sleep_start: '07-10 00:30', sleep_end: '07-10 08:00' },
    ]);
    expect(await rows('SELECT date, time_local, value, origin FROM v_measurements ORDER BY id')).toEqual([
      { date: '2026-07-11', time_local: '00:30', value: 80.5, origin: 'stronger' },
      { date: '2026-01-10', time_local: '23:30', value: 81, origin: 'health connect' },
    ]);
  });

  it('takes WITH, a trailing semicolon or comment, and raw tables', async () => {
    expect(await rows('WITH big AS (SELECT * FROM v_sets WHERE weight_kg >= 100) SELECT COUNT(*) AS n FROM big;')).toEqual([{ n: 2 }]);
    expect(await rows('SELECT name FROM exercises WHERE id = 1 -- the bench')).toEqual([{ name: 'Bench Press' }]);
  });

  it('cuts the rows at the limit and says so', async () => {
    const { text } = await tool('query', { sql: 'SELECT set_id FROM v_sets ORDER BY set_id', limit: 2 });
    expect(text.split('\n').slice(0, 3)).toEqual(['["set_id"]', '[1]', '[2]']);
    expect(text).toContain('first 2 rows');
  });

  it('cannot change anything', async () => {
    const meta = count('meta');
    for (const sql of [
      'DELETE FROM sets',
      'SELECT 1; DELETE FROM sets',
      'SELECT 1) ; DELETE FROM sets; --',
      'WITH x AS (SELECT 1) DELETE FROM sets',
      "UPDATE sets SET reps = 1 RETURNING *",
      "INSERT INTO meta VALUES ('a', 'b') RETURNING *",
      'DROP TABLE sets',
      'PRAGMA writable_schema = 1',
    ]) {
      const { failed } = await tool('query', { sql });
      expect(failed, sql).toBe(true);
    }
    expect(count('sets')).toBe(5);
    expect(count('meta')).toBe(meta);
  });
});

describe('status', () => {
  it('says how fresh and how complete the data is', async () => {
    const { text } = await tool('status');
    expect(text).toContain('(2 hours ago)');
    expect(text).toContain('time zone Europe/London');
    expect(text).toContain('Unit shown in the app: LB');
    expect(text).toContain('- workouts: 3, 2026-01-10 to 2026-07-12');
    expect(text).toContain('- Steps: 1, 2026-07-10 to 2026-07-10');
    expect(text).toContain('- HRV: 0');
    expect(text).toContain('- sets: id, workout_id');
  });
});

describe('edits', () => {
  const legs = {
    note: 'log legs',
    upserts: {
      workouts: [{ _ref: 'w', name: 'Legs', started_at: '2026-07-14 18:30', ended_at: '2026-07-14 19:25' }],
      sets: [{ workout_id: '@w', exercise_id: 1, exercise_index: 0, set_index: 0, weight_kg: 80, reps: 5 }],
    },
  };

  it('previews without saving, then saves with local times, logs it and undoes it', async () => {
    const preview = await tool('preview_edit', legs);
    expect(preview.failed).toBe(false);
    expect(preview.text).toContain('Nothing saved yet');
    expect(preview.text).toContain('"started_at": "2026-07-14 18:30"');
    expect(count('workouts')).toBe(3);

    const saved = await tool('apply_edit', legs);
    expect(saved.text).toMatch(/^Saved as edit 1 \(2 change/);
    expect(sqlite.prepare('SELECT name, started_at FROM workouts WHERE id < 0').all()).toEqual([{ name: 'Legs', started_at: Date.UTC(2026, 6, 14, 17, 30) }]);
    expect(count('sets')).toBe(6);

    expect((await tool('list_edits')).text).toMatch(/^edit 1, .*2 row\(s\): log legs$/);
    expect((await tool('list_edits', { id: 1 })).text).toContain('"note": "log legs"');

    expect((await tool('undo_edit', { edit_id: 1, dry_run: true })).text).toContain('Nothing saved yet');
    expect(count('workouts')).toBe(4);
    expect((await tool('undo_edit', { edit_id: 1 })).text).toContain('Edit 1 is undone');
    expect(count('workouts')).toBe(3);
    expect(count('sets')).toBe(5);
    expect((await tool('list_edits')).text).toContain('[undone by edit 2]');
  });

  it('shows only what changes in a changed row', async () => {
    const { text } = await tool('preview_edit', { note: 'fix', upserts: { sets: [{ id: 2, weight_kg: 102.5 }] } });
    expect(JSON.parse(text.slice(text.indexOf('[')))).toEqual([{ action: 'change', table: 'sets', id: 2, from: { weight_kg: 100 }, to: { weight_kg: 102.5 } }]);
  });

  it('passes the reason on when an edit is refused', async () => {
    const health = await tool('apply_edit', { note: 'x', upserts: { health_days: [{ id: 20644, steps: 1 }] } });
    expect(health).toEqual({ failed: true, text: "health_days comes from Health Connect and can't be edited" });
    expect((await tool('apply_edit', { note: 'x', deletes: { measurements: [2] } })).text).toContain('Health Connect');
    expect((await tool('apply_edit', { note: 'x', upserts: { workouts: [{ id: 1, started_at: 'yesterday' }] } })).text).toContain("isn't a time");
    expect((await tool('undo_edit', { edit_id: 99 })).failed).toBe(true);
    expect(count('edit_log')).toBe(0);
  });
});
