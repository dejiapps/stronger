import { describe, expect, it } from 'vitest';
import type { Exercise, Template } from '../web/src/api';
import { addEntry, deleteTemplateEdit, emptyRow, moveEntry, newTemplateDraft, nextRow, templateDraftOf, toTemplateEdit, type TemplateDraft } from '../web/src/templateEdit';
import type { EditBody } from '../web/src/workoutEdit';

const exercise = (id: number, name: string, tracking: string) => ({ id, name, tracking, is_archived: 0 }) as Exercise;
const exercises = new Map([exercise(1, 'Bench', 'WEIGHT_REPS'), exercise(2, 'Plank', 'DURATION'), exercise(3, 'Leg Press', 'WEIGHT_REPS'), exercise(4, 'Pull-up', 'REPS')].map((e) => [e.id, e]));

// As the phone writes one: keys, a section, a machine, and a set with a key of its own.
const stored: Template = {
  id: 9, name: 'Push', notes: '', created_at: 1, last_used_at: null, position: 0, is_pool: 0, pool_draw: null,
  exercises: JSON.stringify([
    { key: 11, exerciseId: 1, note: 'pause at the chest', restSeconds: 120, sectionKey: 5, sectionName: 'Main', sets: [{ key: 21, type: 'WARMUP', weightKg: 40, reps: 10 }, { key: 22, weightKg: 102.5, reps: 5 }] },
    { key: 12, exerciseId: 3, machineId: 7, sectionKey: 5, sectionName: 'Main', sets: [{ key: 23, plates: 4, reps: 10 }] },
    { key: 13, exerciseId: 2, sectionKey: 6, sectionName: 'Core', sets: [{ key: 24, seconds: 90 }] },
  ]),
};

const body = (r: ReturnType<typeof toTemplateEdit>): EditBody | null => {
  if ('error' in r) throw new Error(r.error);
  return r.body;
};
const change = (f: (d: TemplateDraft) => void, unit: 'KG' | 'LB' = 'KG', t = stored) => {
  const d = templateDraftOf(t, unit);
  f(d);
  return toTemplateEdit(t, d, unit, exercises);
};
const list = (b: EditBody | null) => b!.upserts.templates[0].exercises as any[];

describe('editing a template', () => {
  it('is no edit when nothing was changed, in kg or lbs', () => {
    expect(body(change(() => {}))).toBeNull();
    expect(body(change(() => {}, 'LB'))).toBeNull();
  });

  it('changes a set and keeps everything else the phone stored', () => {
    const b = body(change((d) => { d.entries[0].sets[1].load = '105'; d.entries[2].sets[0].time = '2:00'; }));
    const was = JSON.parse(stored.exercises);
    was[0].sets[1].weightKg = 105;
    was[2].sets[0].seconds = 120;
    expect(b!.upserts.templates).toEqual([{ id: 9, exercises: was }]);
  });

  it('counts plates on a machine and turns lbs into kg', () => {
    expect(list(body(change((d) => { d.entries[1].sets[0].load = '5'; })))[1].sets).toEqual([{ key: 23, plates: 5, reps: 10 }]);
    expect(list(body(change((d) => { d.entries[0].sets[1].load = '220'; }, 'LB')))[0].sets[1].weightKg).toBeCloseTo(99.79, 2);
  });

  it('leaves out what a set no longer holds', () => {
    expect(list(body(change((d) => { d.entries[0].sets[1].load = ''; })))[0].sets[1]).toEqual({ key: 22, reps: 5 });
  });

  it('renames, and sets a pool\'s draw', () => {
    expect(body(change((d) => { d.name = ' Push A '; d.notes = 'heavy'; }))!.upserts.templates).toEqual([{ id: 9, name: 'Push A', notes: 'heavy' }]);
    const pool = { ...stored, is_pool: 1, pool_draw: 5 };
    expect(body(change((d) => { d.poolDraw = '6'; }, 'KG', pool))!.upserts.templates).toEqual([{ id: 9, pool_draw: 6 }]);
    expect(change((d) => { d.poolDraw = '0'; }, 'KG', pool)).toEqual({ error: 'Exercises per workout must be 1 or more.' });
  });

  it('adds an exercise to the last section, and a set like the one before', () => {
    const b = body(change((d) => {
      d.entries = addEntry(d.entries, 4);
      d.entries[3].sets[0].reps = '8';
      d.entries[3].sets.push(nextRow(d.entries[3]));
    }));
    expect(list(b)[3]).toEqual({ exerciseId: 4, sectionKey: 6, sectionName: 'Core', sets: [{ type: 'NORMAL', reps: 8 }, { type: 'NORMAL', reps: 8 }] });
  });

  it('moves an exercise, the sections staying where they are', () => {
    const moved = list(body(change((d) => { d.entries = moveEntry(d.entries, 2, -1); })));
    expect(moved.map((x) => [x.exerciseId, x.sectionName])).toEqual([[1, 'Main'], [2, 'Main'], [3, 'Core']]);
    expect(moved[2].machineId).toBe(7);
    const d = templateDraftOf(stored, 'KG');
    expect(moveEntry(d.entries, 0, -1)).toBe(d.entries);
  });

  it('says what is wrong instead of sending it', () => {
    expect(change((d) => { d.entries[0].sets[0].reps = 'ten'; })).toEqual({ error: 'Bench, set 1: reps must be a whole number, 0 or more.' });
    expect(change((d) => { d.name = ''; })).toEqual({ error: 'Give the template a name.' });
    expect(change((d) => { d.entries = []; })).toEqual({ error: 'Add an exercise first.' });
  });
});

describe('a new template', () => {
  it('is one new row with its exercises', () => {
    const d = newTemplateDraft();
    d.name = 'Pull';
    d.entries = addEntry(d.entries, 4);
    d.entries[0].sets = [{ ...emptyRow(), reps: '8' }];
    expect(body(toTemplateEdit(null, d, 'KG', exercises))).toEqual({
      note: 'web app: added template "Pull"',
      upserts: { templates: [{ name: 'Pull', exercises: [{ exerciseId: 4, sets: [{ type: 'NORMAL', reps: 8 }] }] }] },
      deletes: {},
    });
  });

  it('is deleted by its id', () => {
    expect(deleteTemplateEdit(stored).deletes).toEqual({ templates: [9] });
  });
});
