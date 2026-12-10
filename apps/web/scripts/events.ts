/**
 * Create and manage SoyMeksika events from the command line. Writes straight to Firestore with your
 * gcloud login (`gcloud auth login`, an account with access to the soy-meksika project), so it works
 * without Vercel. The app shows changes right away (it listens to the events collection).
 *
 *   pnpm --filter my-app events list
 *   pnpm --filter my-app events create --name "Reto Navideño" --starts "2026-12-20 18:00" --ends "2026-12-27 23:59" \
 *        [--id reto-navideno] [--rewards "Corona para el #1 · trofeos top 3"] [--status live] \
 *        [--notify "¡Empezó el Reto Navideño!|Juega ya y sube en el ranking"]
 *   pnpm --filter my-app events update --id reto-navideno [--name …] [--starts …] [--ends …] [--status final] [--rewards …]
 *   pnpm --filter my-app events notify --id reto-navideno --title "…" --body "…"
 *   pnpm --filter my-app events seed [--player <uid>]   # test data: a finished, a live and an upcoming event
 *   pnpm --filter my-app events unseed                  # removes everything seed created
 *
 * Times: ISO ("2026-12-20T18:00:00-06:00"), "YYYY-MM-DD HH:mm" in Mexico City time, "now", or
 * relative to now ("+30m", "+2h", "+7d"). Add --emulator to use the local Firestore emulator.
 * Status defaults to "live": upcoming before --starts, playable inside, in review after --ends.
 */
import { execFileSync } from 'node:child_process';
import { EVENT_STATUSES, EventError, parseEventPatch, parseNewEvent, type EventInput, type EventPatch } from '../src/lib/events/events';
import { parseNotifyRequest } from '../src/lib/notifications/send';

const PROJECT = 'soy-meksika';
const DATABASE = 'soymeksika';
const TOPIC = 'eventos';

// ------------------------------------------------------------------ arguments

const [command, ...rest] = process.argv.slice(2);
const flags: Record<string, string | true> = {};
for (let i = 0; i < rest.length; i++) {
  const a = rest[i];
  if (!a.startsWith('--')) continue;
  const next = rest[i + 1];
  if (next === undefined || next.startsWith('--')) flags[a.slice(2)] = true;
  else flags[a.slice(2)] = rest[++i];
}
const flag = (name: string) => (typeof flags[name] === 'string' ? (flags[name] as string) : undefined);
const emulator = flags.emulator === true;

/** Mexico City has had no daylight saving time since 2022: always UTC-6. */
function when(value: string | undefined): string | undefined {
  if (value === undefined) return undefined;
  const v = value.trim();
  if (v === 'now') return new Date().toISOString();
  const rel = /^\+(\d+)([mhd])$/.exec(v);
  if (rel) return new Date(Date.now() + Number(rel[1]) * { m: 60_000, h: 3_600_000, d: 86_400_000 }[rel[2] as 'm' | 'h' | 'd']).toISOString();
  const local = /^(\d{4}-\d{2}-\d{2})(?:[ T](\d{2}:\d{2})(?::(\d{2}))?)?$/.exec(v);
  if (local) return `${local[1]}T${local[2] ?? '00:00'}:${local[3] ?? '00'}-06:00`;
  return v;
}

// ------------------------------------------------------------------ Firestore / FCM over REST

const base = emulator
  ? `http://${process.env.FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8080'}/v1/projects/${PROJECT}/databases/${DATABASE}/documents`
  : `https://firestore.googleapis.com/v1/projects/${PROJECT}/databases/${DATABASE}/documents`;

let token: string | undefined;
function headers(): Record<string, string> {
  if (emulator) return { 'content-type': 'application/json', authorization: 'Bearer owner' };
  token ??= execFileSync('gcloud', ['auth', 'print-access-token'], { encoding: 'utf8' }).trim();
  return { 'content-type': 'application/json', authorization: `Bearer ${token}`, 'x-goog-user-project': PROJECT };
}

type Fields = Record<string, { stringValue: string } | { timestampValue: string }>;

function fields(e: Partial<EventInput>): Fields {
  const f: Fields = {};
  if (e.name !== undefined) f.name = { stringValue: e.name };
  if (e.status !== undefined) f.status = { stringValue: e.status };
  if (e.startsAt !== undefined) f.startsAt = { timestampValue: e.startsAt.toISOString() };
  if (e.endsAt !== undefined) f.endsAt = { timestampValue: e.endsAt.toISOString() };
  if (e.rewardsSummary !== undefined) f.rewardsSummary = { stringValue: e.rewardsSummary };
  return f;
}

async function call(method: string, url: string, body?: unknown) {
  const res = await fetch(url, { method, headers: headers(), body: body === undefined ? undefined : JSON.stringify(body) });
  const text = await res.text();
  return { status: res.status, json: text ? (JSON.parse(text) as Record<string, unknown>) : {} };
}

interface Doc {
  name: string;
  fields: Record<string, { stringValue?: string; timestampValue?: string }>;
}

function row(d: Doc) {
  const f = d.fields;
  const start = new Date(f.startsAt?.timestampValue ?? 0);
  const end = new Date(f.endsAt?.timestampValue ?? 0);
  const now = new Date();
  const status = f.status?.stringValue ?? '?';
  const shownAs = status === 'live' ? (now < start ? 'upcoming' : now >= end ? 'review' : 'LIVE') : status;
  const fmt = (x: Date) => x.toLocaleString('es-MX', { timeZone: 'America/Mexico_City', dateStyle: 'medium', timeStyle: 'short' });
  return { id: d.name.split('/').pop(), name: f.name?.stringValue, status, shownAs, starts: fmt(start), ends: fmt(end), rewards: f.rewardsSummary?.stringValue ?? '' };
}

async function getEvent(id: string): Promise<Doc | null> {
  const r = await call('GET', `${base}/events/${id}`);
  if (r.status === 404) return null;
  if (r.status !== 200) throw new Error(`Firestore ${r.status}: ${JSON.stringify(r.json)}`);
  return r.json as unknown as Doc;
}

async function push(title: string, body: string, eventId: string) {
  const req = parseNotifyRequest({ title, body, eventId });
  if (emulator) {
    console.log(`(emulator) would push to topic "${TOPIC}": ${req.title} — ${req.body}`);
    return;
  }
  const r = await call('POST', `https://fcm.googleapis.com/v1/projects/${PROJECT}/messages:send`, {
    message: {
      topic: TOPIC,
      notification: { title: req.title, body: req.body },
      data: { eventId },
      android: { priority: 'high', notification: { channel_id: 'eventos' } },
    },
  });
  if (r.status !== 200) throw new Error(`FCM ${r.status}: ${JSON.stringify(r.json)}`);
  console.log(`Push sent to everyone with event notifications on: ${req.title}`);
}

// ------------------------------------------------------------------ commands

async function list() {
  const r = await call('GET', `${base}/events?pageSize=100`);
  if (r.status !== 200) throw new Error(`Firestore ${r.status}: ${JSON.stringify(r.json)}`);
  const docs = ((r.json.documents as Doc[] | undefined) ?? []).map(row);
  if (docs.length === 0) console.log('No events yet.');
  else console.table(docs);
}

async function create() {
  const event = parseNewEvent({
    id: flag('id'),
    name: flag('name'),
    startsAt: when(flag('starts')),
    endsAt: when(flag('ends')),
    status: flag('status'),
    rewardsSummary: flag('rewards'),
  });
  const r = await call('POST', `${base}/events?documentId=${encodeURIComponent(event.id)}`, {
    fields: { ...fields(event), createdAt: { timestampValue: new Date().toISOString() } },
  });
  if (r.status === 409) throw new EventError(409, 'event-exists', `An event with id "${event.id}" already exists (use update).`);
  if (r.status !== 200) throw new Error(`Firestore ${r.status}: ${JSON.stringify(r.json)}`);
  console.log(`Created "${event.name}" (${event.id}).`);
  console.table([row(r.json as unknown as Doc)]);
  const notify = flag('notify');
  if (notify) {
    const [title, body] = notify.split('|');
    await push(title, body ?? '', event.id);
  }
}

async function update() {
  const patch: EventPatch = parseEventPatch({
    id: flag('id'),
    name: flag('name'),
    startsAt: when(flag('starts')),
    endsAt: when(flag('ends')),
    status: flag('status'),
    rewardsSummary: flag('rewards'),
  });
  const current = await getEvent(patch.id);
  if (!current) throw new EventError(404, 'event-missing', `No event with id "${patch.id}".`);
  const startsAt = patch.startsAt ?? new Date(current.fields.startsAt?.timestampValue ?? 0);
  const endsAt = patch.endsAt ?? new Date(current.fields.endsAt?.timestampValue ?? 0);
  if (endsAt <= startsAt) throw new EventError(400, 'bad-dates', 'endsAt must be after startsAt.');
  const changed = { ...fields(patch), updatedAt: { timestampValue: new Date().toISOString() } };
  const mask = Object.keys(changed).map((k) => `updateMask.fieldPaths=${k}`).join('&');
  const r = await call('PATCH', `${base}/events/${patch.id}?${mask}&currentDocument.exists=true`, { fields: changed });
  if (r.status !== 200) throw new Error(`Firestore ${r.status}: ${JSON.stringify(r.json)}`);
  console.log(`Updated ${patch.id}.`);
  console.table([row(r.json as unknown as Doc)]);
}

async function notifyCommand() {
  const id = flag('id');
  if (!id || !(await getEvent(id))) throw new EventError(404, 'event-missing', `No event with id "${id}".`);
  await push(flag('title') ?? '', flag('body') ?? '', id);
}

// ------------------------------------------------------------------ test data (seed / unseed)

/**
 * Three events to try the app against real Firestore data, every document marked seed: true so
 * `unseed` removes exactly this and nothing else:
 *   copa-de-muertos  finished ("final"), 30 players with round histories  → Eventos pasados, podium, badges
 *   reto-navideno    live now (started 4 days ago, ends in 10 days), 30 players → home, ranking, player rounds
 *   copa-de-reyes    starts in about 4 weeks, no players yet                → "Próximo evento"
 * --player <uid> also puts that real account on both boards (3rd in the finished one, mid-table now),
 * so badges, trophies and "your" row have something to show.
 */
const NICKNAMES = [
  'dedos_de_oro', 'la_guera_mx', 'chilango_tap', 'norteño_rapido', 'tapatia_99', 'reina_del_tap', 'pulgar_veloz',
  'el_compa_tap', 'yucateco_flash', 'dedito_loco', 'tacos_al_tap', 'rayo_regio', 'mole_power', 'la_jefa_tap',
  'toquecito', 'chido_one', 'pinche_rapido', 'oaxaca_tap', 'jarocho_99', 'el_guero_mx', 'tlaquepaque', 'nopal_veloz',
  'cuate_tap', 'la_morena', 'sonora_flash', 'charro_rapido', 'puebla_power', 'mazatleco', 'chiapas_tap', 'baja_dedos',
];

/** Small deterministic random, so a re-seed gives the same boards. */
function rng(seed: number) {
  let x = seed || 1;
  return () => ((x = (x * 1103515245 + 12345) & 0x7fffffff) / 0x7fffffff);
}

type Value = { stringValue: string } | { integerValue: string } | { timestampValue: string } | { booleanValue: boolean };
type Write = { update: { name: string; fields: Record<string, Value> } } | { delete: string };
const docName = (path: string) => `projects/${PROJECT}/databases/${DATABASE}/documents/${path}`;
const ts = (d: Date): Value => ({ timestampValue: d.toISOString() });
const int = (n: number): Value => ({ integerValue: String(n) });
const txt = (s: string): Value => ({ stringValue: s });

async function commit(writes: Write[]) {
  for (let i = 0; i < writes.length; i += 400) {
    const r = await call('POST', `${base}:commit`, { writes: writes.slice(i, i + 400) });
    if (r.status !== 200) throw new Error(`Firestore ${r.status}: ${JSON.stringify(r.json)}`);
  }
}

/** A board for one event: players, each with 2-8 rounds between [from] and [to]. */
function board(eventId: string, from: Date, to: Date, random: () => number, me?: { uid: string; nickname: string; place: number }): Write[] {
  const writes: Write[] = [];
  const span = to.getTime() - from.getTime();
  const players = NICKNAMES.map((nickname, i) => ({ uid: `seed-${i + 1}`, nickname, skill: 150 - i * 3.5 }));
  const totals: Array<{ uid: string; nickname: string; total: number; best: number; rounds: number; reachedAt: Date }> = [];
  for (const p of players) {
    const count = 2 + Math.floor(random() * 7) + Math.floor((150 - p.skill) / 40);
    const times = Array.from({ length: count }, () => new Date(from.getTime() + random() * span)).sort((a, b) => +a - +b);
    let total = 0;
    let best = 0;
    times.forEach((t, k) => {
      const score = Math.max(12, Math.round(p.skill * (0.55 + random() * 0.45)));
      total += score;
      best = Math.max(best, score);
      writes.push({ update: { name: docName(`events/${eventId}/leaderboard/${p.uid}/rounds/r${k + 1}`), fields: { score: int(score), finishedAt: ts(t), seed: { booleanValue: true } } } });
    });
    totals.push({ uid: p.uid, nickname: p.nickname, total, best, rounds: count, reachedAt: times[times.length - 1] });
  }
  if (me) {
    // Enough points to land at [place] on this board.
    totals.sort((a, b) => b.total - a.total);
    const above = totals[me.place - 2]?.total ?? totals[0].total + 200;
    const below = totals[me.place - 1]?.total ?? 0;
    const target = Math.round((above + below) / 2);
    const scores = [Math.round(target * 0.3), Math.round(target * 0.25), Math.round(target * 0.25)];
    scores.push(target - scores.reduce((a, b) => a + b, 0));
    const times = scores.map((_, k) => new Date(from.getTime() + span * (0.2 + 0.2 * k)));
    scores.forEach((score, k) =>
      writes.push({ update: { name: docName(`events/${eventId}/leaderboard/${me.uid}/rounds/me${k + 1}`), fields: { score: int(score), finishedAt: ts(times[k]), seed: { booleanValue: true } } } }),
    );
    totals.push({ uid: me.uid, nickname: me.nickname, total: target, best: Math.max(...scores), rounds: scores.length, reachedAt: times[times.length - 1] });
  }
  for (const t of totals) {
    writes.push({
      update: {
        name: docName(`events/${eventId}/leaderboard/${t.uid}`),
        fields: { uid: txt(t.uid), nickname: txt(t.nickname), total: int(t.total), best: int(t.best), rounds: int(t.rounds), reachedAt: ts(t.reachedAt), seed: { booleanValue: true } },
      },
    });
  }
  return writes;
}

function eventWrite(id: string, name: string, status: string, startsAt: Date, endsAt: Date, rewards: string): Write {
  return {
    update: {
      name: docName(`events/${id}`),
      fields: { name: txt(name), status: txt(status), startsAt: ts(startsAt), endsAt: ts(endsAt), rewardsSummary: txt(rewards), createdAt: ts(new Date()), seed: { booleanValue: true } },
    },
  };
}

async function seed() {
  const ids = ['copa-de-muertos', 'reto-navideno', 'copa-de-reyes'];
  for (const id of ids) {
    const existing = await getEvent(id);
    if (existing && !(existing.fields as Record<string, { booleanValue?: boolean }>).seed?.booleanValue) {
      throw new EventError(409, 'event-exists', `"${id}" already exists and is not test data; not touching it.`);
    }
  }
  if (await getEvent('reto-navideno')) {
    console.log('Test data already there: replacing it.');
    await unseed(false);
  }
  const day = 86_400_000;
  const now = Date.now();
  let me: { uid: string; nickname: string } | undefined;
  const playerUid = flag('player');
  if (playerUid) {
    const u = await call('GET', `${base}/users/${playerUid}`);
    if (u.status !== 200) throw new Error(`No player profile users/${playerUid}`);
    me = { uid: playerUid, nickname: ((u.json.fields as Record<string, { stringValue?: string }>).nickname?.stringValue) ?? 'jugador' };
  }
  const pastStart = new Date(now - 40 * day);
  const pastEnd = new Date(now - 33 * day);
  const liveStart = new Date(now - 4 * day);
  const liveEnd = new Date(now + 10 * day);
  const writes: Write[] = [
    eventWrite('copa-de-muertos', 'Copa de Muertos', 'final', pastStart, pastEnd, 'Corona para el #1 · trofeos top 3 · insignia top 10'),
    eventWrite('reto-navideno', 'Reto Navideño', 'live', liveStart, liveEnd, 'Corona para el #1 · trofeos top 3 · insignia top 10'),
    eventWrite('copa-de-reyes', 'Copa de Reyes', 'live', new Date(now + 27 * day), new Date(now + 34 * day), 'Trofeos para el top 3 · insignia top 10'),
    ...board('copa-de-muertos', pastStart, pastEnd, rng(11), me && { ...me, place: 3 }),
    ...board('reto-navideno', liveStart, new Date(now - 3_600_000), rng(22), me && { ...me, place: 14 }),
  ];
  await commit(writes);
  console.log(`Seeded ${writes.length} documents${me ? ` (with ${me.nickname} on both boards)` : ''}.`);
  await list();
}

/** Deletes every event marked seed: true, with its leaderboard and round history. */
async function unseed(print = true) {
  const r = await call('GET', `${base}/events?pageSize=100`);
  const seeded = ((r.json.documents as Doc[] | undefined) ?? []).filter((d) => (d.fields as Record<string, { booleanValue?: boolean }>).seed?.booleanValue);
  let deleted = 0;
  for (const event of seeded) {
    const id = event.name.split('/').pop()!;
    const writes: Write[] = [];
    let page = '';
    do {
      const lb = await call('GET', `${base}/events/${id}/leaderboard?pageSize=300${page ? `&pageToken=${page}` : ''}`);
      for (const entry of (lb.json.documents as Doc[] | undefined) ?? []) {
        const rounds = await call('GET', `${entry.name.replace(/^.*\/documents/, base)}/rounds?pageSize=300`);
        for (const round of (rounds.json.documents as Doc[] | undefined) ?? []) writes.push({ delete: round.name });
        writes.push({ delete: entry.name });
      }
      page = (lb.json.nextPageToken as string | undefined) ?? '';
    } while (page);
    writes.push({ delete: event.name });
    await commit(writes);
    deleted += writes.length;
  }
  if (print) console.log(`Removed ${seeded.length} test events (${deleted} documents).`);
}

const commands: Record<string, () => Promise<void>> = { list, create, update, notify: notifyCommand, seed, unseed: () => unseed() };
const run = commands[command ?? ''];
if (!run) {
  console.log(`Usage: events <list|create|update|notify|seed|unseed> [--emulator] …  (statuses: ${EVENT_STATUSES.join(', ')})`);
  process.exit(command ? 1 : 0);
}
run().then(
  () => process.exit(0),
  (e) => {
    console.error(e instanceof EventError ? `Error (${e.reason}): ${e.message}` : e);
    process.exit(1);
  },
);
