import { render } from 'preact';
import { useEffect, useMemo, useRef, useState } from 'preact/hooks';
import { api, clearCache, getToken, send, setToken, Unauthorized, type EditResult, type Exercise, type Machine, type Meta } from './api';
import { formatDate, formatTime, relativeDay, setZone, type Unit } from './format';
import { Icon, type IconName } from './icons';
import { applyTheme, DEFAULT_SEED } from './theme';
import { App, ButtonGroup, ErrorCard, Link, Loader, navigate, usePath, type AppState } from './ui';
import { Overview } from './pages/Overview';
import { History } from './pages/History';
import { WorkoutPage } from './pages/Workout';
import { WorkoutEditor } from './pages/WorkoutEdit';
import { Exercises } from './pages/Exercises';
import { ExercisePage } from './pages/Exercise';
import { Body } from './pages/Body';
import { Health } from './pages/Health';
import { Templates } from './pages/Templates';
import { TemplateEditor } from './pages/TemplateEdit';
import './style.css';

applyTheme(localStorage.getItem('seed') ?? DEFAULT_SEED);

const TABS: { href: string; label: string; icon: IconName; match: (p: string) => boolean }[] = [
  { href: '/', label: 'Overview', icon: 'home', match: (p) => p === '/' },
  { href: '/history', label: 'History', icon: 'calendar', match: (p) => p.startsWith('/history') || p.startsWith('/workouts') },
  { href: '/exercises', label: 'Exercises', icon: 'fitness', match: (p) => p.startsWith('/exercises') },
  { href: '/body', label: 'Body', icon: 'body', match: (p) => p.startsWith('/body') },
  { href: '/health', label: 'Health', icon: 'health', match: (p) => p.startsWith('/health') },
  { href: '/templates', label: 'Templates', icon: 'templates', match: (p) => p.startsWith('/templates') },
];

/** Why a token the server accepted is still no good here: the phone's can replace the whole cloud copy, so it stays on the phone. */
function refusal(scope?: string): string | null {
  if (scope === 'read' || scope === 'edit') return null;
  return `${scope === 'write' ? "That is the phone's write token" : "That isn't a token for the web app"}. Use the read-only token here, or the edit token to make changes too.`;
}

function Login({ onToken, notice }: { onToken: (t: string) => void; notice: string | null }) {
  const [value, setValue] = useState('');
  const [error, setError] = useState<string | null>(notice);
  const [busy, setBusy] = useState(false);
  const submit = async (e: Event) => {
    e.preventDefault();
    const t = value.trim();
    if (!t) return;
    setBusy(true); setError(null);
    try {
      const ping = await api<{ scope?: string }>('/ping', t);
      const no = refusal(ping.scope);
      if (no) { setError(no); return; }
      onToken(t);
    } catch (err) {
      setError(err instanceof Unauthorized ? 'That token was not accepted.' : (err as Error).message);
    } finally { setBusy(false); }
  };
  return (
    <div class="login">
      <form class="card stack" onSubmit={submit}>
        <div class="primary"><Icon name="fitness" size={40} filled /></div>
        <h1 class="headline-m" style="margin:0">Stronger</h1>
        <p class="body-l muted" style="margin:0">Your workouts and body measurements, synced from your phone. Enter your read-only token to look, or your edit token to make changes too.</p>
        <label class="field">
          <Icon name="settings" />
          <input type="password" placeholder="Access token" autocomplete="current-password" value={value} onInput={(e) => setValue((e.target as HTMLInputElement).value)} autofocus />
        </label>
        {error && <ErrorCard message={error} />}
        <div class="row" style="justify-content:flex-end">
          <button class="btn filled large" disabled={busy || !value.trim()}>{busy ? 'Checking…' : 'Sign in'}</button>
        </div>
      </form>
    </div>
  );
}

function SettingsDialog({ open, onClose, state }: { open: boolean; onClose: () => void; state: AppState }) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => { if (open) ref.current?.showModal(); else ref.current?.close(); }, [open]);
  const synced = state.meta.last_sync_at ? Number(state.meta.last_sync_at) : null;
  return (
    <dialog ref={ref} onClose={onClose} onClick={(e) => { if (e.target === ref.current) onClose(); }}>
      <div class="stack">
        <h2 class="headline-s" style="margin:0 0 8px">Settings</h2>
        <div class="row between">
          <span class="body-l">Weight unit</span>
          <ButtonGroup options={[['KG', 'kg'], ['LB', 'lbs']]} value={state.unit} onChange={state.setUnit} />
        </div>
        <div class="body-m muted">
          {synced ? `Last synced from your phone ${relativeDay(synced).toLowerCase()}, ${formatDate(synced)} at ${formatTime(synced)}.` : 'Nothing has synced from your phone yet.'}
        </div>
        <div class="body-m muted">
          {state.canEdit ? 'Signed in with the edit token: you can change workouts and templates here, and your phone picks the changes up when it next syncs.' : 'Signed in with the read-only token. Sign in with the edit token to change workouts and templates.'}
        </div>
        <div class="row between" style="margin-top:8px">
          <button class="btn text" onClick={state.signOut}><Icon name="logout" size={18} />Sign out</button>
          <button class="btn tonal" onClick={onClose}>Done</button>
        </div>
      </div>
    </dialog>
  );
}

function Shell({ token, onSignOut }: { token: string; onSignOut: (why?: string) => void }) {
  const path = usePath();
  const [meta, setMeta] = useState<Meta | null>(null);
  const [exercises, setExercises] = useState<Map<number, Exercise> | null>(null);
  const [machines, setMachines] = useState<Map<number, Machine>>(new Map());
  const [error, setError] = useState<string | null>(null);
  const [unit, setUnitState] = useState<Unit | null>(() => localStorage.getItem('unit') as Unit | null);
  const [settings, setSettings] = useState(false);
  /** Null until the server has said which token this is. */
  const [canEdit, setCanEdit] = useState<boolean | null>(null);
  /** Goes up with each edit, so the page on screen loads afresh. */
  const [version, setVersion] = useState(0);
  const [snack, setSnack] = useState<{ message: string; editId?: number | null; undoTo?: string } | null>(null);

  useEffect(() => {
    if (!snack) return;
    const timer = setTimeout(() => setSnack(null), snack.editId != null ? 10_000 : 4_000);
    return () => clearTimeout(timer);
  }, [snack]);

  const changed = (next: typeof snack) => { clearCache(); setVersion((v) => v + 1); setSnack(next); };
  const undoEdit = async () => {
    const { editId, undoTo } = snack!;
    setSnack(null);
    try {
      await send<EditResult>('/undo', { edit_id: editId });
      changed({ message: 'Undone.' });
      if (undoTo) navigate(undoTo, true);
    } catch (e) {
      if (e instanceof Unauthorized) onSignOut();
      else setSnack({ message: (e as Error).message });
    }
  };

  useEffect(() => {
    let loaded = false;
    const refresh = () => Promise.all([api<{ meta: Meta }>('/meta', token), api<{ exercises: Exercise[]; machines: Machine[] }>('/exercises', token)]).then(
      ([m, e]) => {
        loaded = true;
        setZone(m.meta.timezone);
        setMeta(m.meta);
        if (m.meta.seed_color) applyTheme(m.meta.seed_color);
        setExercises(new Map(e.exercises.map((x) => [x.id, x])));
        setMachines(new Map(e.machines.map((x) => [x.id, x])));
      },
      // With the app on screen, a failed refresh stays quiet.
      (e) => (e instanceof Unauthorized ? onSignOut() : loaded || setError(e.message)),
    );
    api<{ scope?: string }>('/ping', token).then((p) => { const no = refusal(p.scope); if (no) onSignOut(no); else setCanEdit(p.scope === 'edit'); }, () => {});
    refresh();
    // Coming back to the tab picks up what the phone synced meanwhile.
    addEventListener('focus', refresh);
    return () => removeEventListener('focus', refresh);
  }, [token]);

  const state = useMemo<AppState | null>(() => meta && exercises && {
    unit: unit ?? ((meta.unit as Unit) || 'KG'),
    setUnit: (u) => { localStorage.setItem('unit', u); setUnitState(u); },
    meta,
    exercises,
    machines,
    signOut: () => onSignOut(),
    openSettings: () => setSettings(true),
    canEdit: canEdit === true,
    edited: (message, editId, undoTo) => changed({ message, editId, undoTo }),
  }, [meta, exercises, machines, unit, canEdit]);

  let page;
  let m: RegExpMatchArray | null;
  if (!state) page = error ? <div style="padding-top:24px"><ErrorCard message={error} retry={() => location.reload()} /></div> : <Loader />;
  else if (path === '/') page = <Overview />;
  else if (path === '/history') page = <History />;
  else if (path === '/workouts/new') page = canEdit ? <WorkoutEditor onDone={() => navigate('/history', true)} /> : canEdit == null ? <Loader /> : <div class="empty"><p class="title-l">Sign in with the edit token to add workouts.</p><Link class="btn tonal" href="/history">Go to history</Link></div>;
  else if ((m = path.match(/^\/workouts\/(-?\d+)$/))) page = <WorkoutPage id={Number(m[1])} />;
  else if (path === '/exercises') page = <Exercises />;
  else if ((m = path.match(/^\/exercises\/(-?\d+)$/))) page = <ExercisePage id={Number(m[1])} />;
  else if (path === '/body') page = <Body />;
  else if (path === '/health') page = <Health />;
  else if (path === '/templates') page = <Templates />;
  else if (canEdit && path === '/templates/new') page = <TemplateEditor />;
  else if (canEdit && (m = path.match(/^\/templates\/(-?\d+)\/edit$/))) page = <TemplateEditor id={Number(m[1])} />;
  else if (canEdit == null && path.startsWith('/templates/')) page = <Loader />;
  else page = <div class="empty"><p class="title-l">Nothing here.</p><Link class="btn tonal" href="/">Go to overview</Link></div>;

  const nav = (cls: string) => TABS.map((t) => {
    const active = t.match(path);
    return (
      <Link key={t.href} href={t.href} class={`nav-item ${active ? 'active' : ''} ${cls}`} aria-current={active ? 'page' : undefined}>
        <span class="pill"><Icon name={t.icon} filled={active} /></span>
        <span class="label-m">{t.label}</span>
      </Link>
    );
  });

  return (
    <App.Provider value={state as AppState}>
      <div class="app">
        <nav class="nav-rail" aria-label="Main">
          <div class="logo"><Icon name="fitness" size={32} filled /></div>
          {nav('')}
          <div class="spacer" />
          {state && <button class="icon-btn" aria-label="Settings" onClick={() => setSettings(true)}><Icon name="settings" /></button>}
        </nav>
        <main class="main" key={`${path} ${version}`}>
          <div class="fade-in">{page}</div>
        </main>
        <nav class="nav-bar" aria-label="Main">{nav('')}</nav>
        {snack && (
          <div class="snack body-m" role="status">
            <span class="grow">{snack.message}</span>
            {snack.editId != null && <button class="btn text" onClick={undoEdit}><Icon name="undo" size={18} />Undo</button>}
          </div>
        )}
        {state && <SettingsDialog open={settings} onClose={() => setSettings(false)} state={state} />}
      </div>
    </App.Provider>
  );
}

function Root() {
  const [token, setTok] = useState(getToken());
  const [notice, setNotice] = useState<string | null>(null);
  if (!token) return <Login notice={notice} onToken={(t) => { setToken(t); setTok(t); navigate(location.pathname, true); }} />;
  return <Shell token={token} onSignOut={(why) => { setToken(null); clearCache(); setNotice(why ?? null); setTok(null); }} />;
}

render(<Root />, document.getElementById('app')!);
