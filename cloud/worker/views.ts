/**
 * The readable views the MCP query tool offers (v_workouts, v_sets, ...), and the time zone maths
 * behind their local dates. They match the views of .claude/skills/stronger-data, which builds them
 * in a local copy; here they are WITH clauses put in front of each query, so the database itself
 * holds nothing new.
 */

const DAY = 86_400_000;

const formats = new Map<string, Intl.DateTimeFormat>();

/** How far [zone]'s clocks are ahead of UTC at [ms], in ms. Throws RangeError for an unknown zone. */
export function offsetAt(ms: number, zone: string): number {
  let f = formats.get(zone);
  if (!f) {
    f = new Intl.DateTimeFormat('en-US', {
      timeZone: zone, hourCycle: 'h23', year: 'numeric', month: 'numeric', day: 'numeric', hour: 'numeric', minute: 'numeric', second: 'numeric',
    });
    formats.set(zone, f);
  }
  const p: Record<string, number> = {};
  for (const part of f.formatToParts(new Date(ms))) if (part.type !== 'literal') p[part.type] = Number(part.value);
  return Date.UTC(p.year, p.month - 1, p.day, p.hour, p.minute, p.second) - Math.floor(ms / 1000) * 1000;
}

/** A zone the runtime knows, or UTC. */
export function knownZone(zone: string | null | undefined): string {
  try {
    if (zone) {
      offsetAt(0, zone);
      return zone;
    }
  } catch { /* unknown zone */ }
  return 'UTC';
}

export interface Span { lo: number; hi: number; off: number }

const spans = new Map<string, { until: number; list: Span[] }>();
/** Clock changes are looked for from here on; earlier times get the offset of this moment. */
const SPANS_FROM = Date.UTC(2010, 0, 1);

/** [zone]'s UTC offsets over time: one span per stretch between clock changes, covering all of time. */
export function spansOf(zone: string, now = Date.now()): Span[] {
  const cached = spans.get(zone);
  if (cached && cached.until > now + 30 * DAY) return cached.list;
  const until = now + 400 * DAY;
  const list: Span[] = [];
  let lo = -8.64e15;
  let at = SPANS_FROM;
  let off = offsetAt(at, zone);
  // Two changes less than a fortnight apart would be missed; no zone has had that since 2010.
  for (let next = at + 14 * DAY; at < until; at = next, next += 14 * DAY) {
    const nextOff = offsetAt(next, zone);
    if (nextOff === off) continue;
    // The change is in (a, b]: halve it down to the minute.
    let a = at;
    let b = next;
    while (b - a > 60_000) {
      const mid = Math.floor((a + b) / 2 / 60_000) * 60_000;
      if (offsetAt(mid, zone) === off) a = mid;
      else b = mid;
    }
    list.push({ lo, hi: b, off });
    lo = b;
    off = nextOff;
  }
  list.push({ lo, hi: 8.64e15, off });
  spans.set(zone, { until, list });
  return list;
}

const TIME_TEXT = /^(\d{4})-(\d{2})-(\d{2})(?:[ T](\d{2}):(\d{2})(?::(\d{2}))?)?$/;

/** "YYYY-MM-DD HH:MM" (or a date, meaning midnight) on [zone]'s clocks, as epoch ms; null if [text] isn't one. */
export function localToMs(text: string, zone: string): number | null {
  const m = text.match(TIME_TEXT);
  if (!m) return null;
  const wall = Date.UTC(Number(m[1]), Number(m[2]) - 1, Number(m[3]), Number(m[4] ?? 0), Number(m[5] ?? 0), Number(m[6] ?? 0));
  if (Number.isNaN(wall)) return null;
  // Twice: the first guess may land on the other side of a clock change.
  const guess = wall - offsetAt(wall, zone);
  return wall - offsetAt(guess, zone);
}

/** Epoch ms as "YYYY-MM-DD HH:MM" on [zone]'s clocks. */
export function msToLocal(ms: number, zone: string): string {
  return new Date(ms + offsetAt(ms, zone)).toISOString().slice(0, 16).replace('T', ' ');
}

/** [column] (epoch ms) moved to local clock time, still in ms. NULL stays NULL. */
const local = (column: string) => `(${column} + (SELECT off FROM tz WHERE ${column} >= lo AND ${column} < hi))`;
const text = (column: string, format: string) => `strftime('${format}', ${local(column)} / 1000, 'unixepoch')`;
const weekday = (dayOfWeek: string) => `substr('SunMonTueWedThuFriSat', 1 + 3 * ${dayOfWeek}, 3)`;
const minutes = (ms: string) => `CAST(ROUND(MAX(${ms}, 0) / 60000.0) AS INTEGER)`;

/** Estimated one-rep max (Epley) from straight reps; none for assisted lifts, where the load is the help given. */
const e1rm = (load: string) =>
  `CASE WHEN e.equipment = 'ASSISTED_BODYWEIGHT' THEN NULL
        WHEN ${load} > 0 AND s.straight_reps > 0 THEN ROUND(CASE WHEN s.straight_reps = 1 THEN ${load} ELSE ${load} * (1 + s.straight_reps / 30.0) END, 1) END`;

/** Volume lifted: the same rule as countsVolume() in SessionOps.kt. Unknown, not zero, while a plate's weight isn't known. */
const VOLUME = `CASE WHEN e.tracking = 'WEIGHT_REPS' AND e.equipment != 'ASSISTED_BODYWEIGHT' AND s.type != 'WARMUP'
                      AND NOT (s.plates IS NOT NULL AND s.weight_kg IS NULL)
                 THEN ROUND(COALESCE(s.weight_kg, 0) * COALESCE(s.reps, 0), 1) END`;

const PR_BITS: [number, string][] = [[1, 'weight'], [2, '1RM'], [4, 'volume'], [8, 'reps'], [16, 'duration'], [32, 'distance'], [64, 'least assist']];
const PRS = `NULLIF(RTRIM(${PR_BITS.map(([bit, label]) => `CASE WHEN s.pr_mask & ${bit} THEN '${label}, ' ELSE '' END`).join(' || ')}, ', '), '')`;

const VIEWS = `
v_sets AS NOT MATERIALIZED (
  SELECT s.id AS set_id, s.workout_id, ${text('w.started_at', '%Y-%m-%d')} AS date, w.name AS workout, s.exercise_id, e.name AS exercise,
         p.name AS step, e.body_part, e.equipment, e.tracking, s.exercise_index, s.set_index, s.type, s.weight_kg, s.reps, s.straight_reps,
         s.seconds, s.distance_km, s.rir, ${e1rm('s.weight_kg')} AS e1rm_kg, ${VOLUME} AS volume_kg, ${PRS} AS prs, s.goal, s.goal_kg,
         s.rest_seconds, s.exercise_note, m.name AS machine, s.plates, ${e1rm('s.plates')} AS e1rm_plates
  FROM (SELECT *, CASE WHEN reps IS NOT NULL THEN MAX(reps - COALESCE(
                    (SELECT SUM(value) FROM json_each(CASE WHEN json_valid(pause_reps) THEN pause_reps ELSE '[]' END)), 0), 0) END AS straight_reps
        FROM sets) s
  JOIN workouts w ON w.id = s.workout_id LEFT JOIN exercises e ON e.id = s.exercise_id
  LEFT JOIN progressions p ON p.id = s.progression_id LEFT JOIN machines m ON m.id = s.machine_id
),
v_workouts AS NOT MATERIALIZED (
  SELECT w.id, ${text('w.started_at', '%Y-%m-%d')} AS date, ${weekday(text('w.started_at', '%w'))} AS weekday,
         ${text('w.started_at', '%Y-%m-%d %H:%M')} AS start_local, ${text('w.ended_at', '%Y-%m-%d %H:%M')} AS end_local, w.name,
         ${minutes('w.ended_at - w.started_at - COALESCE(w.paused_ms, 0)')} AS duration_min,
         COALESCE(a.exercises, 0) AS exercises, COALESCE(a.working_sets, 0) AS working_sets,
         CASE WHEN a.workout_id IS NULL THEN 0 ELSE a.volume_kg END AS volume_kg, COALESCE(a.pr_sets, 0) AS pr_sets,
         w.heart_rate_avg AS hr_avg, w.heart_rate_max AS hr_max, w.notes
  FROM workouts w LEFT JOIN (
    SELECT s.workout_id, COUNT(DISTINCT s.exercise_id) AS exercises, SUM(s.type != 'WARMUP') AS working_sets, SUM(s.pr_mask != 0) AS pr_sets,
           CASE WHEN COUNT(${VOLUME}) = 0 AND SUM(s.plates IS NOT NULL AND s.weight_kg IS NULL) > 0 THEN NULL
                ELSE ROUND(COALESCE(SUM(${VOLUME}), 0)) END AS volume_kg
    FROM sets s LEFT JOIN exercises e ON e.id = s.exercise_id GROUP BY s.workout_id
  ) a ON a.workout_id = w.id
),
v_health AS NOT MATERIALIZED (
  SELECT date, ${weekday(`strftime('%w', date)`)} AS weekday, steps, ROUND(sleep_minutes / 60.0, 2) AS sleep_h,
         ${text('sleep_start', '%m-%d %H:%M')} AS sleep_start, ${text('sleep_end', '%m-%d %H:%M')} AS sleep_end,
         sleep_deep_minutes AS deep_min, sleep_light_minutes AS light_min, sleep_rem_minutes AS rem_min, sleep_awake_minutes AS awake_min,
         resting_heart_rate AS resting_hr, heart_rate_min AS hr_min, heart_rate_avg AS hr_avg, heart_rate_max AS hr_max,
         ROUND(hrv_ms, 1) AS hrv_ms, ROUND(spo2, 1) AS spo2, ROUND(active_kcal) AS active_kcal, ROUND(distance_m / 1000.0, 2) AS distance_km,
         exercise_minutes, source
  FROM health_days
),
v_measurements AS NOT MATERIALIZED (
  SELECT id, ${text('taken_at', '%Y-%m-%d')} AS date, ${text('taken_at', '%H:%M')} AS time_local, kind, value,
         CASE WHEN hc_id IS NULL THEN 'stronger' ELSE 'health connect' END AS origin
  FROM measurements
),
v_other_workouts AS NOT MATERIALIZED (
  SELECT id, ${text('started_at', '%Y-%m-%d')} AS date, ${text('started_at', '%Y-%m-%d %H:%M')} AS start_local,
         ${minutes('ended_at - started_at')} AS duration_min, COALESCE(title, type_label) AS title, type_label, source
  FROM health_sessions
),
v_progressions AS NOT MATERIALIZED (
  SELECT e.name AS exercise, p.position + 1 AS step_number, p.name AS step, p.id = e.current_progression_id AS is_current,
         p.start_goal, p.advance_goal, p.is_archived, p.notes, p.exercise_id, p.id AS progression_id
  FROM progressions p JOIN exercises e ON e.id = p.exercise_id
)`;

/** The WITH clause to put in front of a SELECT so it can read the views, with dates on [zone]'s clocks. */
export function withViews(zone: string): string {
  // As JSON, not VALUES: D1 allows a compound SELECT five terms, and a zone has two clock changes a year.
  const tz = JSON.stringify(spansOf(zone).map((s) => [s.lo, s.hi, s.off]));
  return `WITH tz(lo, hi, off) AS MATERIALIZED (SELECT value ->> 0, value ->> 1, value ->> 2 FROM json_each('${tz}')),${VIEWS}`;
}

/** The views' columns, for the tool descriptions. */
export const VIEW_COLUMNS = `- v_workouts: one row per workout: id, date, weekday, start_local, end_local, name, duration_min (without time paused), exercises, working_sets, volume_kg, pr_sets, hr_avg, hr_max, notes
- v_sets: one row per set: set_id, workout_id, date, workout, exercise_id, exercise, step, body_part, equipment, tracking, exercise_index, set_index, type, weight_kg, reps, straight_reps, seconds, distance_km, rir, e1rm_kg, volume_kg, prs, goal, goal_kg, rest_seconds, exercise_note, machine, plates, e1rm_plates
- v_health: one row per day: date, weekday, steps, sleep_h, sleep_start, sleep_end, deep_min, light_min, rem_min, awake_min, resting_hr, hr_min, hr_avg, hr_max, hrv_ms, spo2, active_kcal, distance_km, exercise_minutes, source
- v_measurements: id, date, time_local, kind, value, origin
- v_other_workouts: workouts recorded by other apps: id, date, start_local, duration_min, title, type_label, source
- v_progressions: each exercise's progression steps, easiest first: exercise, step_number, step, is_current, start_goal, advance_goal, is_archived, notes, exercise_id, progression_id`;
