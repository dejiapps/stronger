import { useState } from 'preact/hooks';
import { send, Unauthorized, type EditResult, type Template } from '../api';
import { unitLabel } from '../format';
import { Icon } from '../icons';
import { addEntry, deleteTemplateEdit, moveEntry, newTemplateDraft, nextRow, templateDraftOf, toTemplateEdit, type TemplateDraft, type TemplateEntry } from '../templateEdit';
import { Async, ErrorCard, navigate, useApp, useLoad } from '../ui';
import { ExercisePicker, SetRow, value } from './WorkoutEdit';

/** The form for a template: [stored] to change one, nothing to add one. */
function Form({ stored }: { stored?: Template }) {
  const app = useApp();
  const { unit, exercises, machines } = app;
  const [draft, setDraft] = useState<TemplateDraft>(() => (stored ? templateDraftOf(stored, unit) : newTemplateDraft()));
  const [picking, setPicking] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const patch = (p: Partial<TemplateDraft>) => setDraft((d) => ({ ...d, ...p }));
  const entries = (f: (list: TemplateEntry[]) => TemplateEntry[]) => setDraft((d) => ({ ...d, entries: f(d.entries) }));
  const changeEntry = (i: number, f: (e: TemplateEntry) => TemplateEntry) => entries((list) => list.map((x, j) => (j === i ? f(x) : x)));
  const leave = () => navigate('/templates', true);

  const store = async (body: unknown, message: string) => {
    setBusy(true); setError(null);
    try {
      const r = await send<EditResult>('/edit', body);
      app.edited(message, r.edit_id);
      leave();
    } catch (e) {
      if (e instanceof Unauthorized) app.signOut();
      else setError((e as Error).message);
      setBusy(false);
    }
  };

  const save = (e: Event) => {
    e.preventDefault();
    const edit = toTemplateEdit(stored ?? null, draft, unit, exercises);
    if ('error' in edit) return setError(edit.error);
    if (!edit.body) return leave();
    store(edit.body, stored ? 'Template saved.' : 'Template added.');
  };

  return (
    <>
    <form class="editor" onSubmit={save}>
      <header class="top-bar">
        <button type="button" class="icon-btn" aria-label="Cancel" onClick={leave}><Icon name="close" /></button>
        <div class="title title-l">{stored ? (stored.is_pool ? 'Edit pool' : 'Edit template') : 'New template'}</div>
        <button class="btn filled" disabled={busy}>{busy ? 'Saving…' : 'Save'}</button>
      </header>
      {error && <div style="margin-bottom:12px"><ErrorCard message={error} /></div>}
      <div class="card stack">
        <label class="labelled"><span class="label-m muted">Name</span>
          <input class="in wide" value={draft.name} onInput={(e) => patch({ name: value(e) })} />
        </label>
        <label class="labelled"><span class="label-m muted">Notes</span>
          <textarea class="in wide" rows={2} value={draft.notes} onInput={(e) => patch({ notes: value(e) })} />
        </label>
        {!!stored?.is_pool && (
          <label class="labelled"><span class="label-m muted">Exercises per workout</span>
            <input class="in" inputMode="numeric" style="width:120px" value={draft.poolDraw} onInput={(e) => patch({ poolDraw: value(e) })} />
          </label>
        )}
      </div>
      <div class="grid two" style="margin-top:12px">
        {draft.entries.map((entry, i) => {
          const e = exercises.get(entry.exerciseId);
          const name = e?.name ?? 'Unknown exercise';
          const machine = entry.src?.machineId != null ? machines.get(entry.src.machineId) : undefined;
          const section = entry.src?.sectionKey != null && entry.src.sectionKey !== draft.entries[i - 1]?.src?.sectionKey ? (entry.src.sectionName || 'Section') : null;
          return (
            <div class="card" key={i}>
              {section && <div class="label-m muted" style="margin-bottom:4px">{section}</div>}
              <div class="row between" style="margin-bottom:8px;gap:0">
                <div class="title-m primary grow">{name}{machine && ` · ${machine.name}`}{entry.src?.supersetId != null && <span class="muted body-m"> · superset</span>}</div>
                <button type="button" class="icon-btn" aria-label={`Move ${name} up`} disabled={i === 0} onClick={() => entries((l) => moveEntry(l, i, -1))}><Icon name="up" size={20} /></button>
                <button type="button" class="icon-btn" aria-label={`Move ${name} down`} disabled={i === draft.entries.length - 1} onClick={() => entries((l) => moveEntry(l, i, 1))}><Icon name="down" size={20} /></button>
                <button type="button" class="icon-btn" aria-label={`Remove ${name}`} onClick={() => entries((l) => l.filter((_, j) => j !== i))}><Icon name="remove" size={20} /></button>
              </div>
              {entry.sets.map((s, j) => (
                <SetRow key={j} set={s} n={j + 1} name={name} tracking={e?.tracking ?? 'WEIGHT_REPS'}
                  loadLabel={entry.src?.machineId != null ? 'plates' : unitLabel(unit)}
                  onChange={(p) => changeEntry(i, (x) => ({ ...x, sets: x.sets.map((y, k) => (k === j ? { ...y, ...p } : y)) }))}
                  onRemove={() => changeEntry(i, (x) => ({ ...x, sets: x.sets.filter((_, k) => k !== j) }))} />
              ))}
              <button type="button" class="btn text" aria-label={`Add set to ${name}`} onClick={() => changeEntry(i, (x) => ({ ...x, sets: [...x.sets, nextRow(x)] }))}>
                <Icon name="add" size={18} />Add set
              </button>
            </div>
          );
        })}
      </div>
      <div class="row between wrap" style="margin-top:16px">
        <button type="button" class="btn tonal" onClick={() => setPicking(true)}><Icon name="add" size={18} />Add exercise</button>
        {stored && (
          <button type="button" class="btn text danger" disabled={busy} onClick={() => store(deleteTemplateEdit(stored), `Deleted “${stored.name}”.`)}>
            <Icon name="remove" size={18} />Delete {stored.is_pool ? 'pool' : 'template'}
          </button>
        )}
      </div>
    </form>
    <ExercisePicker open={picking} onClose={() => setPicking(false)} onPick={(e) => { setPicking(false); entries((l) => addEntry(l, e.id)); }} />
    </>
  );
}

/** /templates/new, or /templates/ID/edit with [id]. */
export function TemplateEditor({ id }: { id?: number }) {
  const l = useLoad<{ templates: Template[] }>(id == null ? null : '/templates');
  if (id == null) return <Form />;
  return (
    <Async l={l}>
      {({ templates }) => {
        const t = templates.find((x) => x.id === id);
        return t ? <Form stored={t} /> : <ErrorCard message="That template isn't here any more." retry={() => navigate('/templates', true)} />;
      }}
    </Async>
  );
}
