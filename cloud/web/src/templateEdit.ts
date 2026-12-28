// Editing a template on the web: what the form holds, and the /api/edit request that stores it.
// No DOM in here, so the tests can run it (test/template-edit.test.ts).
import type { Exercise, SetType, Template, TemplateExercise, TemplateSet } from './api';
import { formatClock, formatWeight, LB_PER_KG, type Unit } from './format';
import { Invalid, number, seconds, type EditBody, type SetFields } from './workoutEdit';

/** A template's set as typed. */
export interface TemplateRow extends SetFields {
  /** The stored set this row edits, with whatever else the phone keeps on it. */
  src?: TemplateSet;
}

export interface TemplateEntry {
  /** The stored entry, whose note, rest, superset, section and machine are kept as they are. */
  src?: TemplateExercise;
  exerciseId: number;
  sets: TemplateRow[];
}

export interface TemplateDraft {
  name: string;
  notes: string;
  /** How many exercises a pool draws for a workout; unused for a plain template. */
  poolDraw: string;
  entries: TemplateEntry[];
}

const text = (v: number | null | undefined) => (v == null ? '' : String(v));

export function parseTemplate(t: Template): TemplateExercise[] {
  try {
    const list = JSON.parse(t.exercises);
    return Array.isArray(list) ? list : [];
  } catch {
    return [];
  }
}

const rowOf = (s: TemplateSet, onMachine: boolean, unit: Unit): TemplateRow => ({
  src: s,
  type: s.type ?? 'NORMAL',
  load: onMachine ? text(s.plates) : formatWeight(s.weightKg ?? null, unit),
  reps: text(s.reps),
  time: s.seconds == null ? '' : formatClock(s.seconds),
  distance: text(s.distanceKm),
});

export function templateDraftOf(t: Template, unit: Unit): TemplateDraft {
  return {
    name: t.name,
    notes: t.notes,
    poolDraw: text(t.pool_draw),
    entries: parseTemplate(t).map((x) => ({ src: x, exerciseId: x.exerciseId, sets: (x.sets ?? []).map((s) => rowOf(s, x.machineId != null, unit)) })),
  };
}

export const newTemplateDraft = (): TemplateDraft => ({ name: '', notes: '', poolDraw: '', entries: [] });

export const emptyRow = (): TemplateRow => ({ type: 'NORMAL', load: '', reps: '', time: '', distance: '' });

/** The next set of an entry: a copy of its last one. */
export const nextRow = (e: TemplateEntry): TemplateRow => {
  const last = e.sets[e.sets.length - 1];
  return last ? { ...last, src: undefined, type: last.type === 'WARMUP' ? 'WARMUP' : 'NORMAL' } : emptyRow();
};

/** A new entry at the end, in the section the last one is in. */
export function addEntry(entries: TemplateEntry[], exerciseId: number): TemplateEntry[] {
  const last = entries[entries.length - 1]?.src;
  const src = last?.sectionKey != null ? ({ exerciseId, sectionKey: last.sectionKey, sectionName: last.sectionName } as TemplateExercise) : undefined;
  return [...entries, { src, exerciseId, sets: [emptyRow()] }];
}

/** Entry [i] one place up or down. Sections stay where they are: the two swap theirs. */
export function moveEntry(entries: TemplateEntry[], i: number, by: -1 | 1): TemplateEntry[] {
  const j = i + by;
  if (j < 0 || j >= entries.length) return entries;
  const section = (e: TemplateEntry) => ({ sectionKey: e.src?.sectionKey, sectionName: e.src?.sectionName });
  const into = (e: TemplateEntry, s: ReturnType<typeof section>): TemplateEntry => ({ ...e, src: { ...(e.src ?? { exerciseId: e.exerciseId }), ...s } });
  const out = [...entries];
  out[i] = into(entries[j], section(entries[i]));
  out[j] = into(entries[i], section(entries[j]));
  return out;
}

/** [o] without the keys that hold nothing: the phone leaves those out too. */
const compact = <T extends object>(o: T): T => Object.fromEntries(Object.entries(o).filter(([, v]) => v != null)) as T;

function setOf(r: TemplateRow, e: Exercise | undefined, onMachine: boolean, unit: Unit, where: string): TemplateSet {
  const was = r.src ? rowOf(r.src, onMachine, unit) : null;
  const out: Record<string, unknown> = { ...r.src };
  // The phone leaves a normal set's type out.
  if (!r.src || r.type !== (r.src.type ?? 'NORMAL')) out.type = r.type;
  const tracking = e?.tracking ?? 'WEIGHT_REPS';
  const reps = () => { if (was?.reps !== r.reps) out.reps = number(r.reps, `${where}: reps`, true); };
  const time = () => { if (was?.time !== r.time) out.seconds = seconds(r.time, `${where}: time`); };
  if (tracking === 'WEIGHT_REPS') {
    // A field left as it was loaded keeps its stored value exactly (lbs are rounded on screen).
    if (was?.load !== r.load) {
      const n = number(r.load, `${where}: ${onMachine ? 'plates' : 'weight'}`);
      if (onMachine) out.plates = n;
      else out.weightKg = n == null ? null : unit === 'LB' ? n / LB_PER_KG : n;
    }
    reps();
  } else if (tracking === 'REPS') {
    reps();
  } else if (tracking === 'DURATION') {
    time();
  } else {
    if (was?.distance !== r.distance) out.distanceKm = number(r.distance, `${where}: distance`);
    time();
  }
  return compact(out) as TemplateSet;
}

/** The edit that turns [stored] (null for a new template) into [draft]: only what changed, and null when nothing did. */
export function toTemplateEdit(stored: Template | null, draft: TemplateDraft, unit: Unit, exercises: Map<number, Exercise>): { body: EditBody | null } | { error: string } {
  try {
    const name = draft.name.trim();
    if (!name) throw new Invalid('Give the template a name.');
    if (!draft.entries.length) throw new Invalid('Add an exercise first.');
    const list = draft.entries.map((entry) => {
      const e = exercises.get(entry.exerciseId);
      const onMachine = entry.src?.machineId != null;
      const sets = entry.sets.map((r, i) => setOf(r, e, onMachine, unit, `${e?.name ?? 'Exercise'}, set ${i + 1}`));
      // An entry the phone stored without sets stays that way until it gets one.
      return compact({ ...(entry.src ?? {}), exerciseId: entry.exerciseId, sets: sets.length || entry.src?.sets ? sets : undefined }) as TemplateExercise;
    });

    const row: Record<string, unknown> = {};
    if (stored?.name !== name) row.name = name;
    if ((stored?.notes ?? '') !== draft.notes) row.notes = draft.notes;
    const was = stored && parseTemplate(stored).map((x) => compact({ ...x, sets: x.sets?.map(compact) }));
    if (JSON.stringify(list) !== JSON.stringify(was)) row.exercises = list;
    if (stored?.is_pool && text(stored.pool_draw) !== draft.poolDraw) {
      const draw = number(draft.poolDraw, 'Exercises per workout', true);
      if (draw != null && draw < 1) throw new Invalid('Exercises per workout must be 1 or more.');
      row.pool_draw = draw;
    }
    if (stored && !Object.keys(row).length) return { body: null };
    return {
      body: {
        note: `web app: ${stored ? 'edited' : 'added'} template "${name}"`,
        upserts: { templates: [stored ? { id: stored.id, ...row } : row] },
        deletes: {},
      },
    };
  } catch (e) {
    if (e instanceof Invalid) return { error: e.message };
    throw e;
  }
}

/** The edit that deletes a template. The server takes it out of the programs that have it as a day. */
export const deleteTemplateEdit = (t: Template): EditBody => ({ note: `web app: deleted template "${t.name}"`, upserts: {}, deletes: { templates: [t.id] } });

export type { SetType };
