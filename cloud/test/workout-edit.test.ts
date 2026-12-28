import { beforeAll, describe, expect, it } from 'vitest';
import type { Exercise, Machine, Workout, WorkoutSet } from '../web/src/api';
import { inputsOf, instantOf, setZone } from '../web/src/format';
import { deleteEdit, draftOf, emptySet, newDraft, nextSet, seconds, toEdit, type Ctx, type Draft, type EditBody } from '../web/src/workoutEdit';

const HOUR = 3_600_000;
const START = Date.UTC(2026, 11, 20, 17, 30, 12); // seconds, as the phone stores them

const exercise = (id: number, name: string, equipment: string, tracking: string) => ({ id, name, equipment, tracking, is_archived: 0 }) as Exercise;
const ctx = (unit: 'KG' | 'LB' = 'KG'): Ctx => ({
  unit,
  exercises: new Map([exercise(1, 'Bench', 'BARBELL', 'WEIGHT_REPS'), exercise(2, 'Plank', 'DURATION', 'DURATION'), exercise(3, 'Leg Press', 'MACHINE', 'WEIGHT_REPS'), exercise(4, 'Run', 'CARDIO', 'DISTANCE_DURATION')].map((e) => [e.id, e])),
  machines: new Map([[7, { id: 7, name: 'Gym press', plate_kg: 20, is_archived: 0 } as Machine]]),
});

const workout: Workout = { id: 5, name: 'Push', notes: '', started_at: START, ended_at: START + HOUR, template_id: null, heart_rate_min: null, heart_rate_avg: null, heart_rate_max: null, paused_ms: 0 };
const set = (id: number, exercise_id: number, exercise_index: number, set_index: number, more: Partial<WorkoutSet> = {}) => ({
  id, workout_id: 5, exercise_id, exercise_index, set_index, type: 'NORMAL', weight_kg: null, reps: null, seconds: null, distance_km: null,
  pr_mask: 0, superset_id: null, exercise_note: '', rest_seconds: null, rir: null, pause_reps: '[]', goal: null, goal_kg: null,
  progression_id: null, machine_id: null, plates: null, goal_plates: null, ...more,
}) as WorkoutSet;
const stored = {
  workout,
  sets: [
    set(10, 1, 0, 0, { weight_kg: 102.5, reps: 5 }),
    set(11, 1, 0, 1, { weight_kg: 102.5, reps: 4, pause_reps: '[1]' }),
    set(12, 2, 1, 0, { seconds: 90 }),
    set(13, 3, 2, 0, { machine_id: 7, plates: 4, weight_kg: 80, reps: 10, exercise_note: 'feet high' }),
  ],
};

const body = (r: ReturnType<typeof toEdit>): EditBody | null => {
  if ('error' in r) throw new Error(r.error);
  return r.body;
};
const change = (f: (d: Draft) => void, unit: 'KG' | 'LB' = 'KG') => {
  const d = draftOf(stored, unit);
  f(d);
  return toEdit(stored, d, ctx(unit));
};

beforeAll(() => setZone('America/New_York'));

describe('date and time inputs', () => {
  it('are in the phone\'s zone, and turn back into the same minute', () => {
    expect(inputsOf(START)).toEqual({ date: '2026-12-20', time: '12:30' });
    expect(instantOf('2026-12-20', '12:30')).toBe(START - 12_000);
    // Summer time: four hours behind UTC.
    expect(instantOf('2026-07-01', '08:00')).toBe(Date.UTC(2026, 6, 1, 12));
    expect(instantOf('', '08:00')).toBeNull();
  });
});

describe('seconds', () => {
  it('reads seconds and minutes:seconds', () => {
    expect(seconds('90')).toBe(90);
    expect(seconds('1:30')).toBe(90);
    expect(seconds('1:02:03')).toBe(3723);
    expect(seconds('')).toBeNull();
    expect(() => seconds('soon')).toThrow();
  });
});

describe('editing a stored workout', () => {
  it('is no edit when nothing was changed, in kg or lbs', () => {
    expect(body(change(() => {}))).toBeNull();
    expect(body(change(() => {}, 'LB'))).toBeNull();
  });

  it('sends only the fields that changed', () => {
    const b = body(change((d) => { d.name = 'Push day'; d.groups[0].sets[0].load = '105'; }))!;
    expect(b.upserts).toEqual({ workouts: [{ id: 5, name: 'Push day' }], sets: [{ id: 10, weight_kg: 105 }] });
    expect(b.deletes).toEqual({});
    expect(b.note).toContain('Push day');
  });

  it('turns lbs into kg, and leaves untouched lbs alone', () => {
    const b = body(change((d) => { d.groups[0].sets[1].load = '220'; }, 'LB'))!;
    expect(b.upserts.sets).toHaveLength(1);
    expect(b.upserts.sets[0].id).toBe(11);
    expect(b.upserts.sets[0].weight_kg).toBeCloseTo(99.79, 2);
  });

  it('counts plates on a machine and works the kg out', () => {
    const b = body(change((d) => { d.groups[2].sets[0].load = '5'; }))!;
    expect(b.upserts.sets).toEqual([{ id: 13, plates: 5, weight_kg: 100 }]);
  });

  it('clears rest-pause reps when the total changes', () => {
    const b = body(change((d) => { d.groups[0].sets[1].reps = '6'; }))!;
    expect(b.upserts.sets).toEqual([{ id: 11, reps: 6, pause_reps: [] }]);
  });

  it('adds a set like the last one, removes sets and renumbers the rest', () => {
    const b = body(change((d) => {
      d.groups[0].sets.shift();
      d.groups[2].sets.push(nextSet(d.groups[2]));
    }))!;
    expect(b.deletes).toEqual({ sets: [10] });
    expect(b.upserts.sets).toEqual([
      { id: 11, set_index: 0 },
      { workout_id: 5, exercise_id: 3, exercise_index: 2, set_index: 1, type: 'NORMAL', plates: 4, weight_kg: 80, reps: 10, machine_id: 7, superset_id: null, exercise_note: 'feet high', rest_seconds: null, progression_id: null },
    ]);
  });

  it('moves an exercise up when the one before it is removed', () => {
    const b = body(change((d) => { d.groups.splice(1, 1); }))!;
    expect(b.deletes).toEqual({ sets: [12] });
    expect(b.upserts.sets).toEqual([{ id: 13, exercise_index: 1 }]);
  });

  it('keeps the stored seconds unless a time is changed, and ends the next day when it has to', () => {
    const b = body(change((d) => { d.end = '14:00'; }))!;
    expect(b.upserts.workouts).toEqual([{ id: 5, ended_at: Date.UTC(2026, 11, 20, 19, 0) }]);
    const late = body(change((d) => { d.start = '23:30'; d.end = '00:15'; }))!;
    expect(late.upserts.workouts).toEqual([{ id: 5, started_at: Date.UTC(2026, 11, 21, 4, 30), ended_at: Date.UTC(2026, 11, 21, 5, 15) }]);
    const moved = body(change((d) => { d.date = '2026-12-19'; }))!;
    expect(moved.upserts.workouts).toEqual([{ id: 5, started_at: Date.UTC(2026, 11, 19, 17, 30), ended_at: Date.UTC(2026, 11, 19, 18, 30) }]);
  });

  it('says what is wrong instead of sending it', () => {
    expect(change((d) => { d.groups[0].sets[0].load = 'heavy'; })).toEqual({ error: 'Bench, set 1: weight must be a number, 0 or more.' });
    expect(change((d) => { d.groups[0].sets[0].reps = '2.5'; })).toEqual({ error: 'Bench, set 1: reps must be a whole number, 0 or more.' });
    expect(change((d) => { d.name = ' '; })).toEqual({ error: 'Give the workout a name.' });
    expect(change((d) => { d.groups = []; })).toHaveProperty('error');
  });

  it('deletes the workout by its id', () => {
    expect(deleteEdit(workout).deletes).toEqual({ workouts: [5] });
  });
});

describe('adding a workout', () => {
  it('names the new workout for its sets to point at', () => {
    const d = newDraft(START + HOUR);
    expect(toEdit(null, d, ctx())).toEqual({ error: 'Add an exercise first.' });
    d.name = 'Catch-up';
    d.groups = [{ exerciseId: 1, sets: [{ ...emptySet(), load: '60', reps: '8' }] }, { exerciseId: 4, sets: [{ ...emptySet(), distance: '5', time: '25:00' }] }];
    const b = body(toEdit(null, d, ctx()))!;
    expect(b.upserts.workouts).toEqual([{ _ref: 'w', name: 'Catch-up', started_at: START - 12_000, ended_at: START - 12_000 + HOUR }]);
    expect(b.upserts.sets).toEqual([
      { workout_id: '@w', exercise_id: 1, exercise_index: 0, set_index: 0, type: 'NORMAL', weight_kg: 60, reps: 8 },
      { workout_id: '@w', exercise_id: 4, exercise_index: 1, set_index: 0, type: 'NORMAL', distance_km: 5, seconds: 1500 },
    ]);
  });
});
