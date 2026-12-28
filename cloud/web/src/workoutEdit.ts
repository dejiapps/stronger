// Editing a past workout on the web: what the form holds, and the /api/edit request that stores it.
// No DOM in here, so the tests can run it (test/workout-edit.test.ts).
import type { Exercise, Machine, SetType, Tracking, Workout, WorkoutSet } from './api';
import { formatClock, formatWeight, groupByExercise, inputsOf, instantOf, LB_PER_KG, type Unit } from './format';

/** What a set's row holds, as typed. */
export interface SetFields {
  type: SetType;
  /** kg or lbs as in settings, or plates on a machine. */
  load: string;
  reps: string;
  /** "90" or "1:30". */
  time: string;
  /** km. */
  distance: string;
}

/** A workout's set as typed. Fields the exercise doesn't track stay as they were. */
export interface DraftSet extends SetFields {
  /** The stored set this row edits; none for a row added here. */
  src?: WorkoutSet;
}

export interface DraftGroup {
  exerciseId: number;
  /** A stored set of the group: new sets take its machine, note and superset. */
  first?: WorkoutSet;
  sets: DraftSet[];
}

export interface Draft {
  name: string;
  notes: string;
  date: string;
  start: string;
  end: string;
  groups: DraftGroup[];
}

export interface Stored {
  workout: Workout;
  sets: WorkoutSet[];
}

export interface Ctx {
  unit: Unit;
  exercises: Map<number, Exercise>;
  machines: Map<number, Machine>;
}

/** The body of POST /api/edit. */
export interface EditBody {
  note: string;
  upserts: Record<string, Record<string, unknown>[]>;
  deletes: Record<string, number[]>;
}

const DAY = 86_400_000;
const text = (v: number | null) => (v == null ? '' : String(v));

function draftSet(s: WorkoutSet, unit: Unit): DraftSet {
  return {
    src: s,
    type: s.type,
    load: s.machine_id != null ? text(s.plates) : formatWeight(s.weight_kg, unit),
    reps: text(s.reps),
    time: s.seconds == null ? '' : formatClock(s.seconds),
    distance: text(s.distance_km),
  };
}

export function draftOf({ workout, sets }: Stored, unit: Unit): Draft {
  const start = inputsOf(workout.started_at);
  return {
    name: workout.name,
    notes: workout.notes,
    date: start.date,
    start: start.time,
    end: inputsOf(workout.ended_at).time,
    groups: groupByExercise(sets).map((g) => ({ exerciseId: g.exerciseId, first: g.sets[0], sets: g.sets.map((s) => draftSet(s, unit)) })),
  };
}

/** An empty workout that ended at [now] after an hour. */
export function newDraft(now: number): Draft {
  const start = inputsOf(now - 3_600_000);
  return { name: 'Workout', notes: '', date: start.date, start: start.time, end: inputsOf(now).time, groups: [] };
}

export const emptySet = (): DraftSet => ({ type: 'NORMAL', load: '', reps: '', time: '', distance: '' });

/** The next set of a group: a copy of its last one, as in the app. */
export const nextSet = (g: DraftGroup): DraftSet => {
  const last = g.sets[g.sets.length - 1];
  return last ? { ...last, src: undefined, type: last.type === 'WARMUP' ? 'WARMUP' : 'NORMAL' } : emptySet();
};

/** What's wrong with what was typed, in words for the person. */
export class Invalid extends Error {}

/** A number typed in a field: null when empty. Takes a decimal comma. */
export function number(value: string, what: string, whole = false): number | null {
  const v = value.trim().replace(',', '.');
  if (!v) return null;
  const n = Number(v);
  if (!Number.isFinite(n) || n < 0 || (whole && !Number.isInteger(n))) throw new Invalid(`${what} must be a ${whole ? 'whole ' : ''}number, 0 or more.`);
  return n;
}

/** Seconds from "90", "1:30" or "1:02:03": null when empty. */
export function seconds(value: string, what = 'Time'): number | null {
  const v = value.trim();
  if (!v) return null;
  if (!/^\d+(:[0-5]?\d){0,2}$/.test(v)) throw new Invalid(`${what} must be seconds or minutes:seconds, like 90 or 1:30.`);
  return v.split(':').reduce((total, part) => total * 60 + Number(part), 0);
}

/** What a row sets, by what the exercise tracks. A field left as it was loaded keeps its stored value exactly (lbs are rounded on screen). */
function values(d: DraftSet, tracking: Tracking, machine: Machine | undefined, onMachine: boolean, unit: Unit, where: string): Record<string, unknown> {
  const was = d.src ? draftSet(d.src, unit) : null;
  const out: Record<string, unknown> = { type: d.type };
  const reps = () => {
    if (was?.reps === d.reps) return;
    out.reps = number(d.reps, `${where}: reps`, true);
    // The reps of each rest-pause can't be told from a new total.
    if (d.src && d.src.pause_reps !== '[]') out.pause_reps = [];
  };
  const time = () => { if (was?.time !== d.time) out.seconds = seconds(d.time, `${where}: time`); };
  if (tracking === 'WEIGHT_REPS') {
    if (was?.load !== d.load) {
      const n = number(d.load, `${where}: ${onMachine ? 'plates' : 'weight'}`);
      if (onMachine) {
        out.plates = n;
        out.weight_kg = n != null && machine?.plate_kg != null ? n * machine.plate_kg : null;
      } else {
        out.weight_kg = n == null ? null : unit === 'LB' ? n / LB_PER_KG : n;
      }
    }
    reps();
  } else if (tracking === 'REPS') {
    reps();
  } else if (tracking === 'DURATION') {
    time();
  } else {
    if (was?.distance !== d.distance) out.distance_km = number(d.distance, `${where}: distance`);
    time();
  }
  return out;
}

/**
 * The edit that turns [stored] (null for a new workout) into [draft]: only what changed, and null
 * when nothing did. A new workout's row is named "@w" for its sets to refer to.
 */
export function toEdit(stored: Stored | null, draft: Draft, ctx: Ctx): { body: EditBody | null } | { error: string } {
  try {
    return { body: build(stored, draft, ctx) };
  } catch (e) {
    if (e instanceof Invalid) return { error: e.message };
    throw e;
  }
}

function build(stored: Stored | null, draft: Draft, ctx: Ctx): EditBody | null {
  const name = draft.name.trim();
  if (!name) throw new Invalid('Give the workout a name.');
  const groups = draft.groups.filter((g) => g.sets.length);
  if (!groups.length) throw new Invalid(stored ? 'A workout needs at least one set. To remove it, delete the workout.' : 'Add an exercise first.');

  // Times: untouched fields keep the stored instant, seconds and all.
  const was = stored ? draftOf(stored, ctx.unit) : null;
  const sameDay = was?.date === draft.date;
  const started = sameDay && was?.start === draft.start ? stored!.workout.started_at : instantOf(draft.date, draft.start);
  if (started == null) throw new Invalid('Set the date and the time it started.');
  let ended = sameDay && was?.start === draft.start && was?.end === draft.end ? stored!.workout.ended_at : instantOf(draft.date, draft.end);
  if (ended == null) throw new Invalid('Set the time it ended.');
  // An end before the start is the next morning's.
  if (ended < started) ended += DAY;

  const workout: Record<string, unknown> = {};
  const w = stored?.workout;
  if (w?.name !== name) workout.name = name;
  if ((w?.notes ?? '') !== draft.notes) workout.notes = draft.notes;
  if (w?.started_at !== started) workout.started_at = started;
  if (w?.ended_at !== ended) workout.ended_at = ended;

  const sets: Record<string, unknown>[] = [];
  const kept = new Set<number>();
  groups.forEach((g, exercise_index) => {
    const e = ctx.exercises.get(g.exerciseId);
    const machineId = g.first?.machine_id ?? null;
    g.sets.forEach((d, set_index) => {
      const where = `${e?.name ?? 'Exercise'}, set ${set_index + 1}`;
      const typed = values(d, e?.tracking ?? 'WEIGHT_REPS', machineId != null ? ctx.machines.get(machineId) : undefined, machineId != null, ctx.unit, where);
      if (d.src) {
        kept.add(d.src.id);
        const changed = Object.entries({ ...typed, exercise_index, set_index }).filter(([k, v]) => k === 'pause_reps' || (d.src as unknown as Record<string, unknown>)[k] !== v);
        if (changed.length) sets.push({ id: d.src.id, ...Object.fromEntries(changed) });
      } else {
        const f = g.first;
        sets.push({
          workout_id: w ? w.id : '@w', exercise_id: g.exerciseId, exercise_index, set_index, ...typed,
          ...(f ? { machine_id: f.machine_id, superset_id: f.superset_id, exercise_note: f.exercise_note, rest_seconds: f.rest_seconds, progression_id: f.progression_id } : {}),
        });
      }
    });
  });
  const gone = (stored?.sets ?? []).filter((s) => !kept.has(s.id)).map((s) => s.id);

  const changedWorkout = Object.keys(workout).length > 0;
  if (w && !changedWorkout && !sets.length && !gone.length) return null;
  return {
    note: `web app: ${w ? 'edited' : 'added'} workout "${name}"`,
    upserts: {
      ...(w ? (changedWorkout ? { workouts: [{ id: w.id, ...workout }] } : {}) : { workouts: [{ _ref: 'w', ...workout }] }),
      ...(sets.length ? { sets } : {}),
    },
    deletes: gone.length ? { sets: gone } : {},
  };
}

/** The edit that deletes a workout; its sets go with it. */
export const deleteEdit = (w: Workout): EditBody => ({ note: `web app: deleted workout "${w.name}"`, upserts: {}, deletes: { workouts: [w.id] } });
