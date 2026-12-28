import { useLayoutEffect, useRef, useState } from 'preact/hooks';
import { send, Unauthorized, type EditResult, type Exercise, type SetType } from '../api';
import { BODY_PARTS, EQUIPMENT, unitLabel } from '../format';
import { Icon } from '../icons';
import { ErrorCard, navigate, useApp } from '../ui';
import { deleteEdit, draftOf, emptySet, newDraft, nextSet, toEdit, type Draft, type DraftGroup, type SetFields, type Stored } from '../workoutEdit';

const TYPES: [SetType, string][] = [['NORMAL', 'Normal'], ['WARMUP', 'Warm-up'], ['DROP', 'Drop set'], ['FAILURE', 'To failure']];

export const value = (e: Event) => (e.target as HTMLInputElement).value;

/** Pick an exercise to add. Archived ones are left out, as in the app. */
export function ExercisePicker({ open, onClose, onPick }: { open: boolean; onClose: () => void; onPick: (e: Exercise) => void }) {
  const { exercises } = useApp();
  const ref = useRef<HTMLDialogElement>(null);
  const [q, setQ] = useState('');
  // Before the browser draws: left open a moment longer, the dialog would keep the new exercise's fields out of reach.
  useLayoutEffect(() => { if (open) { setQ(''); ref.current?.showModal(); } else ref.current?.close(); }, [open]);
  const words = q.toLowerCase().split(/\s+/).filter(Boolean);
  const list = [...exercises.values()]
    .filter((e) => !e.is_archived && words.every((w) => e.name.toLowerCase().includes(w)))
    .sort((a, b) => a.name.localeCompare(b.name));
  return (
    <dialog ref={ref} class="picker" onClose={onClose} onClick={(e) => { if (e.target === ref.current) onClose(); }}>
      <div class="stack">
        <h2 class="headline-s" style="margin:0">Add exercise</h2>
        <label class="field">
          <Icon name="search" />
          <input type="search" placeholder="Search exercises" value={q} onInput={(e) => setQ(value(e))} />
        </label>
        <div class="seg picker-list">
          {open && list.slice(0, 60).map((e) => (
            <button key={e.id} type="button" onClick={() => onPick(e)}>
              <div class="grow">
                <div class="title-s">{e.name}</div>
                <div class="body-m muted">{BODY_PARTS[e.body_part] ?? e.body_part} · {EQUIPMENT[e.equipment] ?? e.equipment}</div>
              </div>
            </button>
          ))}
          {!list.length && <div class="body-m muted">No exercises match.</div>}
        </div>
        <div class="row" style="justify-content:flex-end"><button type="button" class="btn text" onClick={onClose}>Cancel</button></div>
      </div>
    </dialog>
  );
}

export function SetRow({ set, n, name, tracking, loadLabel, onChange, onRemove }: {
  set: SetFields; n: number; name: string; tracking: string; loadLabel: string; onChange: (patch: Partial<SetFields>) => void; onRemove: () => void;
}) {
  const label = (what: string) => `${name}, set ${n}: ${what}`;
  const field = (key: 'load' | 'reps' | 'time' | 'distance', what: string, unit: string, mode: 'decimal' | 'numeric' | 'text' = 'decimal') => (
    <label class="cell">
      <input class="in num" inputMode={mode} aria-label={label(what)} value={set[key]} onInput={(e) => onChange({ [key]: value(e) })} />
      <span class="body-s muted">{unit}</span>
    </label>
  );
  return (
    <div class="set-row">
      <select class="in type" aria-label={label('type')} value={set.type} onChange={(e) => onChange({ type: value(e) as SetType })}>
        {TYPES.map(([v, text]) => <option key={v} value={v}>{text}</option>)}
      </select>
      {tracking === 'WEIGHT_REPS' && field('load', loadLabel === 'plates' ? 'plates' : 'weight', loadLabel)}
      {(tracking === 'WEIGHT_REPS' || tracking === 'REPS') && field('reps', 'reps', 'reps', 'numeric')}
      {tracking === 'DISTANCE_DURATION' && field('distance', 'distance', 'km')}
      {(tracking === 'DURATION' || tracking === 'DISTANCE_DURATION') && field('time', 'time', 'min:sec', 'text')}
      <button type="button" class="icon-btn" aria-label={label('remove')} onClick={onRemove}><Icon name="close" size={20} /></button>
    </div>
  );
}

/** The form for a past workout: [stored] to change one, nothing to add one. [onDone] leaves the form. */
export function WorkoutEditor({ stored, onDone }: { stored?: Stored; onDone: () => void }) {
  const app = useApp();
  const { unit, exercises, machines } = app;
  const [draft, setDraft] = useState<Draft>(() => (stored ? draftOf(stored, unit) : newDraft(Date.now())));
  const [picking, setPicking] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const patch = (p: Partial<Draft>) => setDraft((d) => ({ ...d, ...p }));
  const changeGroup = (i: number, f: (g: DraftGroup) => DraftGroup) => setDraft((d) => ({ ...d, groups: d.groups.map((x, j) => (j === i ? f(x) : x)) }));
  const removeGroup = (i: number) => setDraft((d) => ({ ...d, groups: d.groups.filter((_, j) => j !== i) }));

  const store = async (body: Parameters<typeof send>[1], after: (r: EditResult) => void) => {
    setBusy(true); setError(null);
    try {
      after(await send<EditResult>('/edit', body));
    } catch (e) {
      if (e instanceof Unauthorized) app.signOut();
      else setError((e as Error).message);
      setBusy(false);
    }
  };

  const save = (e: Event) => {
    e.preventDefault();
    const edit = toEdit(stored ?? null, draft, { unit, exercises, machines });
    if ('error' in edit) return setError(edit.error);
    if (!edit.body) return onDone();
    store(edit.body, (r) => {
      const id = stored?.workout.id ?? r.changes.find((c) => c.table === 'workouts')?.id;
      app.edited(stored ? 'Workout saved.' : 'Workout added.', r.edit_id, stored ? undefined : '/history');
      if (stored) onDone();
      else navigate(id != null ? `/workouts/${id}` : '/history', true);
    });
  };

  const remove = () => store(deleteEdit(stored!.workout), (r) => {
    app.edited(`Deleted “${stored!.workout.name}”.`, r.edit_id, `/workouts/${stored!.workout.id}`);
    navigate('/history', true);
  });

  return (
    <>
    <form class="editor" onSubmit={save}>
      <header class="top-bar">
        <button type="button" class="icon-btn" aria-label="Cancel" onClick={() => (stored ? onDone() : navigate('/history', true))}><Icon name="close" /></button>
        <div class="title title-l">{stored ? 'Edit workout' : 'Add workout'}</div>
        <button class="btn filled" disabled={busy}>{busy ? 'Saving…' : 'Save'}</button>
      </header>
      {error && <div style="margin-bottom:12px"><ErrorCard message={error} /></div>}
      <div class="card stack">
        <label class="labelled"><span class="label-m muted">Name</span>
          <input class="in wide" value={draft.name} onInput={(e) => patch({ name: value(e) })} />
        </label>
        <div class="row wrap">
          <label class="labelled"><span class="label-m muted">Date</span>
            <input class="in" type="date" value={draft.date} onInput={(e) => patch({ date: value(e) })} />
          </label>
          <label class="labelled"><span class="label-m muted">Started</span>
            <input class="in" type="time" value={draft.start} onInput={(e) => patch({ start: value(e) })} />
          </label>
          <label class="labelled"><span class="label-m muted">Ended</span>
            <input class="in" type="time" value={draft.end} onInput={(e) => patch({ end: value(e) })} />
          </label>
        </div>
        <label class="labelled"><span class="label-m muted">Notes</span>
          <textarea class="in wide" rows={2} value={draft.notes} onInput={(e) => patch({ notes: value(e) })} />
        </label>
      </div>
      <div class="grid two" style="margin-top:12px">
        {draft.groups.map((g, i) => {
          const e = exercises.get(g.exerciseId);
          const name = e?.name ?? 'Unknown exercise';
          const machine = g.first?.machine_id != null ? machines.get(g.first.machine_id) : undefined;
          return (
            <div class="card" key={i}>
              <div class="row between" style="margin-bottom:8px">
                <div class="title-m primary">{name}{machine && ` · ${machine.name}`}</div>
                <button type="button" class="icon-btn" aria-label={`Remove ${name}`} onClick={() => removeGroup(i)}><Icon name="remove" size={20} /></button>
              </div>
              {g.sets.map((s, j) => (
                <SetRow key={j} set={s} n={j + 1} name={name} tracking={e?.tracking ?? 'WEIGHT_REPS'}
                  loadLabel={g.first?.machine_id != null ? 'plates' : unitLabel(unit)}
                  onChange={(p) => changeGroup(i, (x) => ({ ...x, sets: x.sets.map((y, k) => (k === j ? { ...y, ...p } : y)) }))}
                  onRemove={() => (g.sets.length === 1 ? removeGroup(i) : changeGroup(i, (x) => ({ ...x, sets: x.sets.filter((_, k) => k !== j) })))} />
              ))}
              <button type="button" class="btn text" aria-label={`Add set to ${name}`} onClick={() => changeGroup(i, (x) => ({ ...x, sets: [...x.sets, nextSet(x)] }))}>
                <Icon name="add" size={18} />Add set
              </button>
            </div>
          );
        })}
      </div>
      <div class="row between wrap" style="margin-top:16px">
        <button type="button" class="btn tonal" onClick={() => setPicking(true)}><Icon name="add" size={18} />Add exercise</button>
        {stored && <button type="button" class="btn text danger" disabled={busy} onClick={remove}><Icon name="remove" size={18} />Delete workout</button>}
      </div>
    </form>
    {/* Outside the form, so Enter in its search doesn't save. */}
    <ExercisePicker open={picking} onClose={() => setPicking(false)}
      onPick={(e) => { setPicking(false); setDraft((d) => ({ ...d, groups: [...d.groups, { exerciseId: e.id, sets: [emptySet()] }] })); }} />
    </>
  );
}
