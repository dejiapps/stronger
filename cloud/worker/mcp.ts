/**
 * POST /mcp: a Model Context Protocol server, so the Claude apps can read and change the data as a
 * custom connector (docs/claude-connector.md). Streamable HTTP without sessions or streams: every
 * request is one JSON-RPC message (or a batch) and gets one JSON answer.
 *
 * Reading goes through SQL over the views in views.ts. Changing goes through the same edit() and
 * undo() as /api/edit, so every change is logged, can be undone and reaches the phone on its next sync.
 */

import { edit, edits, undo } from './edit';
import { EDITABLE, TABLES, json } from './shared';
import { VIEW_COLUMNS, knownZone, localToMs, msToLocal, offsetAt, withViews } from './views';

const VERSIONS = ['2025-11-25', '2025-06-18', '2025-03-26', '2024-11-05'];

const MEANING = `What the data means:
- Units: weights are kg and distances km, whatever unit the app shows (status says which). Set durations are seconds, workout durations minutes, sleep hours. Body fat is %, tape measurements cm. Convert for the user if they use lbs, and say so.
- Dates are YYYY-MM-DD text in the user's time zone: compare them as strings (WHERE date >= '2026-11-01').
- Set types: NORMAL, WARMUP, DROP, FAILURE. Warm-ups don't count towards volume, records or working sets; every other set is a working set.
- Body parts: CHEST, BACK, SHOULDERS, ARMS, LEGS, CORE, FULL_BODY, CARDIO, OLYMPIC, OTHER. Tracking: WEIGHT_REPS, REPS (bodyweight), DURATION (seconds), DISTANCE_DURATION (cardio).
- e1rm_kg: estimated one-rep max (Epley), from straight_reps, which leave out rest-pause reps (reps includes them). Null for assisted lifts, where the weight is the help given.
- volume_kg: weight x reps of weighted sets that aren't warm-ups; null for bodyweight, assisted, timed and cardio sets, and for plates of unknown weight.
- prs: the records a set broke when it was logged (weight, 1RM, volume, reps, duration, distance, least assist).
- machine / plates: a set on a machine with unmarked plates is counted in plates. Never compare plates with kg or with another machine's plates. Its weight_kg and volume_kg are null until the user has entered what a plate weighs, so say such sets are missing from volume.
- step: the progression step (an easier or harder version of the exercise) a set was done at. Compare progress within one step.
- goal / goal_kg: what the set aimed for. rir: reps in reserve, when logged.
- Sleep belongs to the day the user woke up. sleep_start and sleep_end are local MM-DD HH:MM.
- Health days come from Health Connect; a missing value means no data that day, not zero. Today's steps, average heart rate, active kcal, distance and exercise minutes are still growing: leave today out of their averages.
- Data reaches the cloud when the phone syncs (after changes, on opening the app, every few hours). If the newest day is yesterday, say "the latest synced day is ...", not that nothing happened.
- Workout heart rate (hr_avg, hr_max) comes from a band; null when it wasn't worn.
- Measurement origin: stronger = typed into the app, health connect = from a scale or another app.

Answering: quote the numbers and dates you got, and say when a figure rests on only a few days. Work figures out in SQL, not in your head. For health advice, go by the trends, point out gaps in the data, and suggest a doctor for anything that looks medically concerning.`;

const INSTRUCTIONS = `The user's own workout and health data from the Stronger app: workouts, sets, exercises, records, templates, programs, body measurements, and daily health figures (steps, sleep, heart rate, HRV, SpO2, calories) from Health Connect.

Call status first in a conversation: it says when the phone last synced, today's date in the user's time zone and how much data each metric has. Then answer with query. To change data, show the user preview_edit's result and call apply_edit once they agree; undo_edit puts a change back.

${MEANING}`;

const EDIT_RULES = `The edit, in the same shape for preview_edit and apply_edit:
- Tables: ${EDITABLE.join(', ')} (the raw tables; status lists their columns). health_days and health_sessions can't be edited, nor can measurements that came from Health Connect (hc_id set): the user changes those in the app they came from.
- Change a row: its id and only the columns that change: {"upserts": {"sets": [{"id": 812, "weight_kg": 62.5}]}}.
- Add a row: leave id out (new rows get negative ids). To add a workout with its sets in one edit, give the workout a "_ref" and point the sets at "@<ref>": {"upserts": {"workouts": [{"_ref": "w", "name": "Legs", "started_at": "2026-12-12 18:30", "ended_at": "2026-12-12 19:25"}], "sets": [{"workout_id": "@w", "exercise_id": 14, "exercise_index": 0, "set_index": 0, "type": "NORMAL", "weight_kg": 80, "reps": 5}]}}. exercise_index is the exercise's place in the workout and set_index the set's place within it, both from 0. Look exercise ids up with query.
- Delete: {"deletes": {"sets": [812, 813]}}. Deleting a workout deletes its sets. An exercise, progression step or machine that is in use can't be deleted: archive it ("is_archived": true).
- Times: *_at columns take "YYYY-MM-DD HH:MM" (or a date) in the user's time zone, or epoch milliseconds.
- Weights are kg and distances km: convert lbs (divide by 2.2046) first, and tell the user.
- Plates: a set on a machine with unmarked plates has machine_id and plates and no weight_kg of its own; leave weight_kg out. Setting plate_kg on a machine gives all its sets a weight.
- An exercise's tracking follows its equipment: set equipment and leave tracking out. Don't set pr_mask: the phone works records out again.
- Templates: exercises is a JSON list in order (exerciseId, note, restSeconds, supersetId, sets). An exercise in a section has sectionKey (a number shared by that section) and sectionName; exercises without one come first, then each section's together. Keep a superset in one section. Pool templates (is_pool) have no sections.
- Programs: weeks is a JSON list of {"days": [{"key", "templateId"}]}; key is a whole number no other day of that program has. One program has is_current (clear it on the old one when setting another). next_day_key is the day that's up next (null: the first).
- A refused edit changes nothing and says why.
The phone picks a change up on its next sync (opening the app syncs), and whichever side changed a row last wins.`;

const object = (properties: Record<string, unknown>, required: string[] = []) => ({ type: 'object', properties, required, additionalProperties: false });

const EDIT_INPUT = object(
  {
    note: { type: 'string', description: 'A few words on what this edit is for; kept in the edit log.' },
    upserts: { type: 'object', description: 'Rows to add or change, by table.', additionalProperties: { type: 'array', items: { type: 'object' } } },
    deletes: { type: 'object', description: 'Ids of rows to delete, by table.', additionalProperties: { type: 'array', items: { type: 'integer' } } },
  },
  ['note'],
);

const TOOLS = [
  {
    name: 'status',
    title: 'Data status',
    description:
      "When the phone last synced, the user's time zone and today's date there, how many rows each table has, how many days each health metric has data for, the tables' columns and what the data means. Call it first in a conversation, and before drawing conclusions from a health metric.",
    inputSchema: object({}),
    annotations: { readOnlyHint: true, openWorldHint: false },
  },
  {
    name: 'query',
    title: 'Query workouts and health',
    description: `Runs one read-only SQLite SELECT (or WITH ... SELECT) over the user's data and returns the rows. Prefer these views, which have local dates, names and worked-out figures:
${VIEW_COLUMNS}
The raw tables are there too (${Object.keys(TABLES).join(', ')}, plus meta and edit_log); status lists their columns. Times in raw tables are epoch milliseconds.
Example: SELECT date, weight_kg, reps, e1rm_kg FROM v_sets WHERE exercise LIKE '%Squat%' AND type != 'WARMUP' ORDER BY date DESC
One statement, no semicolons. Aggregate in SQL rather than fetching many rows.`,
    inputSchema: object(
      { sql: { type: 'string', description: 'A SELECT statement.' }, limit: { type: 'integer', description: 'Rows to return at most (default 200, up to 1000).', minimum: 1, maximum: 1000 } },
      ['sql'],
    ),
    annotations: { readOnlyHint: true, openWorldHint: false },
  },
  {
    name: 'preview_edit',
    title: 'Preview a change',
    description: `Shows every row an edit would add, change or delete, without saving anything. Always run it before apply_edit and show the user the result.\n\n${EDIT_RULES}`,
    inputSchema: EDIT_INPUT,
    annotations: { readOnlyHint: true, openWorldHint: false },
  },
  {
    name: 'apply_edit',
    title: 'Save a change',
    description:
      "Saves an edit to the user's data: adds, changes or deletes workouts, sets, exercises, progressions, machines, templates, programs or measurements. Takes the same edit as preview_edit (its description has the rules). Run preview_edit first and call this only once the user has agreed to that result, unless they spelled the exact change out themselves. Returns the edit's id, which undo_edit takes. If no answer comes back, the edit may have been saved: check list_edits before trying again.",
    inputSchema: EDIT_INPUT,
    annotations: { readOnlyHint: false, destructiveHint: true, idempotentHint: false, openWorldHint: false },
  },
  {
    name: 'list_edits',
    title: 'List past changes',
    description: 'Recent edits made through this connector or the stronger-data skill, newest first, or one edit in full (every row before and after) when id is given.',
    inputSchema: object({ id: { type: 'integer', description: 'One edit to show in full.' }, limit: { type: 'integer', description: 'How many to list (default 20).', minimum: 1, maximum: 100 } }),
    annotations: { readOnlyHint: true, openWorldHint: false },
  },
  {
    name: 'undo_edit',
    title: 'Undo a change',
    description:
      'Puts back what one edit changed. With dry_run it only shows what would be put back. Refuses if a row changed again since that edit (force undoes anyway), and always if something it would delete is now in use.',
    inputSchema: object(
      {
        edit_id: { type: 'integer', description: 'The edit to undo, from apply_edit or list_edits.' },
        dry_run: { type: 'boolean', description: 'Show what would be put back without saving.' },
        force: { type: 'boolean', description: 'Undo even though a row changed again since.' },
      },
      ['edit_id'],
    ),
    annotations: { readOnlyHint: false, destructiveHint: true, idempotentHint: false, openWorldHint: false },
  },
];

/** What a tool call found wrong with its own arguments, or the data refusing it: told to Claude, not thrown as a protocol error. */
class ToolError extends Error {}

type Args = Record<string, unknown>;

const zoneOf = async (db: D1Database) => knownZone((await db.prepare(`SELECT value FROM meta WHERE key = 'timezone'`).first<{ value: string }>())?.value);

const MAX_ROWS = 1000;
/** A longer answer is cut: it would crowd everything else out of the conversation. */
const MAX_CHARS = 120_000;

async function query(db: D1Database, args: Args): Promise<string> {
  if (typeof args.sql !== 'string' || !args.sql.trim()) throw new ToolError('sql must be a SELECT statement');
  const sql = args.sql.trim().replace(/;\s*$/, '');
  // With no semicolon there is one statement, and inside "SELECT * FROM (...)" it can only be a SELECT.
  if (sql.includes(';')) throw new ToolError("one statement only, without semicolons (not even inside text; use char(59) for one)");
  const limit = Math.min(Math.max(Number.isInteger(args.limit) ? (args.limit as number) : 200, 1), MAX_ROWS);
  let rows: Record<string, unknown>[];
  try {
    // The line break keeps a trailing "-- comment" from swallowing the closing bracket.
    rows = (await db.prepare(`${withViews(await zoneOf(db))}\nSELECT * FROM (\n${sql}\n) LIMIT ?1`).bind(limit + 1).all<Record<string, unknown>>()).results;
  } catch (e) {
    throw new ToolError(`the query failed: ${e instanceof Error ? e.message : String(e)}`);
  }
  const more = rows.length > limit;
  if (more) rows = rows.slice(0, limit);
  if (!rows.length) return 'No rows.';
  const columns = Object.keys(rows[0]);
  const lines = [JSON.stringify(columns)];
  let size = lines[0].length;
  let shown = 0;
  for (const row of rows) {
    const line = JSON.stringify(columns.map((c) => row[c]));
    if (size + line.length > MAX_CHARS) break;
    lines.push(line);
    size += line.length + 1;
    shown++;
  }
  const note =
    shown < rows.length ? `\n(${shown} of at least ${rows.length} rows shown: the answer got too long. Select fewer columns or aggregate.)`
    : more ? `\n(The first ${limit} rows; there are more. Aggregate in SQL, narrow the query or raise limit, up to ${MAX_ROWS}.)`
    : '';
  return `${lines.join('\n')}${note}`;
}

function ago(ms: number, now: number): string {
  const min = Math.round((now - ms) / 60_000);
  if (min < 1) return 'just now';
  if (min < 90) return `${min} minutes ago`;
  if (min < 36 * 60) return `${Math.round(min / 60)} hours ago`;
  return `${Math.round(min / 1440)} days ago`;
}

const HEALTH_METRICS: [string, string][] = [
  ['Steps', 'steps'], ['Sleep', 'sleep_minutes'], ['Resting heart rate', 'resting_heart_rate'], ['HRV', 'hrv_ms'], ['Average heart rate', 'heart_rate_avg'],
  ['SpO2', 'spo2'], ['Active kcal', 'active_kcal'], ['Distance', 'distance_m'], ['Exercise minutes', 'exercise_minutes'],
];

async function status(db: D1Database): Promise<string> {
  const names = Object.keys(TABLES);
  // One SELECT each, with a column per figure: D1 allows a compound SELECT (UNION ALL) only five terms.
  const [metaRows, counts, ranges, coverage] = await db.batch([
    db.prepare('SELECT key, value FROM meta'),
    db.prepare(`SELECT ${names.map((t) => `(SELECT COUNT(*) FROM ${t}) AS ${t}`).join(', ')}, (SELECT COUNT(heart_rate_avg) FROM workouts) AS with_heart_rate`),
    db.prepare(
      `SELECT (SELECT MIN(started_at) FROM workouts) AS w0, (SELECT MAX(started_at) FROM workouts) AS w1,
              (SELECT MIN(taken_at) FROM measurements) AS m0, (SELECT MAX(taken_at) FROM measurements) AS m1,
              (SELECT MIN(date) FROM health_days) AS h0, (SELECT MAX(date) FROM health_days) AS h1`,
    ),
    db.prepare(
      `SELECT ${HEALTH_METRICS.map(
        ([, col]) => `COUNT(${col}) AS ${col}, MIN(CASE WHEN ${col} IS NOT NULL THEN date END) AS ${col}_first, MAX(CASE WHEN ${col} IS NOT NULL THEN date END) AS ${col}_last`,
      ).join(', ')} FROM health_days`,
    ),
  ]);
  const meta = Object.fromEntries((metaRows.results as { key: string; value: string }[]).map((r) => [r.key, r.value]));
  const zone = knownZone(meta.timezone);
  const now = Date.now();
  const day = (ms: number | null) => (ms == null ? null : msToLocal(ms, zone).slice(0, 10));
  const n = counts.results[0] as Record<string, number>;
  const c = coverage.results[0] as Record<string, number | string | null>;
  const r = ranges.results[0] as Record<string, number | string | null>;
  const span = (first: unknown, last: unknown) => (first == null ? '' : `, ${first} to ${last}`);
  const synced = Number(meta.last_sync_at);
  const out = [
    Number.isFinite(synced) && synced > 0
      ? `Phone last synced: ${msToLocal(synced, zone)} (${ago(synced, now)})${now - synced > 86_400_000 ? '. That is over a day ago, so the newest data may be missing; opening the app on the phone syncs it.' : ''}`
      : 'The phone has not synced yet.',
    `Today: ${day(now)} (${new Date(now + offsetAt(now, zone)).toLocaleDateString('en-US', { weekday: 'long', timeZone: 'UTC' })}), time zone ${zone}`,
    `Unit shown in the app: ${meta.unit ?? 'unknown'} (everything here is kg). Weekly goal: ${meta.weekly_goal ?? 'unknown'} workouts.`,
    '',
    'Rows:',
    `- workouts: ${n.workouts}${span(day(r.w0 as number | null), day(r.w1 as number | null))}`,
    `- sets: ${n.sets}, exercises: ${n.exercises}, templates: ${n.templates}, programs: ${n.programs}, machines: ${n.machines}, progression steps: ${n.progressions}`,
    `- measurements: ${n.measurements}${span(day(r.m0 as number | null), day(r.m1 as number | null))}`,
    `- health days: ${n.health_days}${span(r.h0, r.h1)}`,
    `- workouts from other apps: ${n.health_sessions}`,
    '',
    `Days with a value, of ${n.health_days} health days:`,
    ...HEALTH_METRICS.map(([label, col]) => `- ${label}: ${c[col]}${span(c[`${col}_first`], c[`${col}_last`])}`),
    `- Workout heart rate: ${n.with_heart_rate} of ${n.workouts} workouts`,
    '',
    'Views for query:',
    VIEW_COLUMNS,
    '',
    'Raw tables (for edits; times are epoch ms):',
    ...names.map((t) => `- ${t}: ${TABLES[t].join(', ')}`),
    '',
    MEANING,
  ];
  return out.join('\n');
}

/** The body of a Worker answer, or a ToolError with its reason when it refused. */
async function answer(response: Response): Promise<Record<string, unknown>> {
  const body = (await response.json()) as Record<string, unknown>;
  if (!response.ok) throw new ToolError(typeof body.error === 'string' ? body.error : `refused (${response.status})`);
  return body;
}

type Summary = { table: string; id: number; action: 'add' | 'change' | 'delete'; before: Record<string, unknown> | null; after: Record<string, unknown> | null };

/** Changes as Claude should read them back: times as local text, and for a changed row only what changed. */
function readable(changes: Summary[], zone: string) {
  const show = (col: string, v: unknown) => (col.endsWith('_at') && typeof v === 'number' ? msToLocal(v, zone) : v);
  const filled = (row: Record<string, unknown>) => Object.fromEntries(Object.entries(row).filter(([c, v]) => c !== 'id' && v != null && v !== '').map(([c, v]) => [c, show(c, v)]));
  return changes.map(({ table, id, action, before, after }) => {
    if (action === 'add') return { action, table, id, row: filled(after!) };
    if (action === 'delete') return { action, table, id, row: filled(before!) };
    const changed = Object.keys(after!).filter((c) => JSON.stringify(before![c]) !== JSON.stringify(after![c]));
    return { action, table, id, from: Object.fromEntries(changed.map((c) => [c, show(c, before![c])])), to: Object.fromEntries(changed.map((c) => [c, show(c, after![c])])) };
  });
}

async function runEdit(db: D1Database, args: Args, dryRun: boolean): Promise<string> {
  const zone = await zoneOf(db);
  const upserts = args.upserts;
  if (upserts != null && (typeof upserts !== 'object' || Array.isArray(upserts))) throw new ToolError('upserts must be an object of table: rows');
  // Local times to epoch ms, on a copy.
  const converted: Record<string, unknown> = {};
  for (const [table, rows] of Object.entries((upserts ?? {}) as Record<string, unknown>)) {
    converted[table] = !Array.isArray(rows) ? rows : rows.map((row) => {
      if (!row || typeof row !== 'object' || Array.isArray(row)) return row;
      const out: Record<string, unknown> = { ...row };
      for (const [col, v] of Object.entries(out)) {
        if (!col.endsWith('_at') || typeof v !== 'string') continue;
        const ms = localToMs(v, zone);
        if (ms == null) throw new ToolError(`${table}.${col}: "${v}" isn't a time; use "YYYY-MM-DD HH:MM" or epoch milliseconds`);
        out[col] = ms;
      }
      return out;
    });
  }
  const body = await answer(await edit(db, { note: typeof args.note === 'string' ? args.note : '', dry_run: dryRun, upserts: converted as never, deletes: args.deletes as never }));
  const changes = readable(body.changes as Summary[], zone);
  if (!changes.length) return 'Nothing would change: the data already matches this edit.';
  if (dryRun) return `Nothing saved yet. This edit would make ${changes.length} change(s):\n${JSON.stringify(changes, null, 1)}`;
  return `Saved as edit ${body.edit_id} (${changes.length} change(s)). The phone shows it after its next sync; opening the app syncs. undo_edit with edit_id ${body.edit_id} puts it back.\n${JSON.stringify(changes, null, 1)}`;
}

async function runUndo(db: D1Database, args: Args): Promise<string> {
  const body = await answer(await undo(db, { edit_id: args.edit_id as number, force: args.force === true, dry_run: args.dry_run === true }));
  const changes = readable(body.changes as Summary[], await zoneOf(db));
  if (args.dry_run === true) return `Nothing saved yet. Undoing edit ${args.edit_id} would make ${changes.length} change(s):\n${JSON.stringify(changes, null, 1)}`;
  return `Edit ${args.edit_id} is undone (as edit ${body.edit_id}, ${changes.length} change(s)). The phone shows it after its next sync.\n${JSON.stringify(changes, null, 1)}`;
}

async function listEdits(db: D1Database, args: Args): Promise<string> {
  const zone = await zoneOf(db);
  const params = new URLSearchParams();
  if (args.id != null) params.set('id', String(args.id));
  if (args.limit != null) params.set('limit', String(args.limit));
  const body = await answer(await edits(db, params));
  if (body.edit) {
    const e = body.edit as Record<string, unknown> & { at: number; changes: Summary[] };
    return JSON.stringify({ ...e, at: msToLocal(e.at, zone), changes: readable(e.changes, zone) }, null, 1);
  }
  const list = body.edits as { id: number; at: number; note: string; rows: number; undo_of: number | null; undone_by: number | null }[];
  if (!list.length) return 'No edits have been made.';
  return list
    .map((e) => `edit ${e.id}, ${msToLocal(e.at, zone)}, ${e.rows} row(s): ${e.note || '(no note)'}${e.undone_by != null ? ` [undone by edit ${e.undone_by}]` : ''}`)
    .join('\n');
}

async function callTool(db: D1Database, name: string, args: Args): Promise<string> {
  switch (name) {
    case 'status': return status(db);
    case 'query': return query(db, args);
    case 'preview_edit': return runEdit(db, args, true);
    case 'apply_edit': return runEdit(db, args, false);
    case 'list_edits': return listEdits(db, args);
    case 'undo_edit': return runUndo(db, args);
    default: throw new ToolError(`unknown tool ${name}`);
  }
}

interface Message { jsonrpc?: unknown; id?: unknown; method?: unknown; params?: unknown }

const failure = (id: unknown, code: number, message: string) => ({ jsonrpc: '2.0', id: id ?? null, error: { code, message } });

/** The answer to one JSON-RPC message, or null for a notification. */
async function handle(db: D1Database, message: Message): Promise<unknown> {
  if (!message || typeof message !== 'object' || message.jsonrpc !== '2.0' || typeof message.method !== 'string') {
    // A client's answer to a request needs no reply; this server never asks one anything.
    if (message && typeof message === 'object' && message.method === undefined && message.id !== undefined) return null;
    return failure((message as Message | null)?.id, -32600, 'not a JSON-RPC 2.0 request');
  }
  const { id, method } = message;
  if (id === undefined) return null;
  const params = (message.params && typeof message.params === 'object' ? message.params : {}) as Record<string, unknown>;
  const result = (value: unknown) => ({ jsonrpc: '2.0', id, result: value });
  switch (method) {
    case 'initialize':
      return result({
        protocolVersion: VERSIONS.includes(params.protocolVersion as string) ? params.protocolVersion : VERSIONS[0],
        capabilities: { tools: {} },
        serverInfo: { name: 'stronger', title: 'Stronger', version: '1.0.0' },
        instructions: INSTRUCTIONS,
      });
    case 'ping':
      return result({});
    case 'tools/list':
      return result({ tools: TOOLS });
    case 'resources/list':
      return result({ resources: [] });
    case 'resources/templates/list':
      return result({ resourceTemplates: [] });
    case 'prompts/list':
      return result({ prompts: [] });
    case 'tools/call': {
      if (typeof params.name !== 'string' || !TOOLS.some((t) => t.name === params.name)) return failure(id, -32602, `unknown tool ${String(params.name)}`);
      const args = (params.arguments && typeof params.arguments === 'object' && !Array.isArray(params.arguments) ? params.arguments : {}) as Args;
      try {
        return result({ content: [{ type: 'text', text: await callTool(db, params.name, args) }] });
      } catch (e) {
        const text = e instanceof Error ? e.message : String(e);
        // D1's daily free-plan limits surface as errors; say so plainly.
        const why = e instanceof ToolError ? text : /limit/i.test(text) ? `the database's daily limit is used up; try again tomorrow (${text})` : `the server failed: ${text}`;
        return result({ content: [{ type: 'text', text: why }], isError: true });
      }
    }
    default:
      return failure(id, -32601, `no method ${method}`);
  }
}

export async function mcp(request: Request, db: D1Database): Promise<Response> {
  // No streams to open (GET) and no sessions to end (DELETE).
  if (request.method !== 'POST') return new Response(null, { status: 405, headers: { allow: 'POST' } });
  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return json(failure(null, -32700, 'body is not valid JSON'), 400);
  }
  if (Array.isArray(body)) {
    if (!body.length) return json(failure(null, -32600, 'empty batch'), 400);
    const answers: unknown[] = [];
    // In turn: an edit after a preview in one batch must see it finished.
    for (const message of body) {
      const a = await handle(db, message as Message);
      if (a) answers.push(a);
    }
    return answers.length ? json(answers) : new Response(null, { status: 202 });
  }
  const a = await handle(db, body as Message);
  return a ? json(a) : new Response(null, { status: 202 });
}
