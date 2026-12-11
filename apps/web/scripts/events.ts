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
 *   pnpm --filter my-app events delete --id prueba --confirm   (an event and everything under it)
 *   pnpm --filter my-app events seed [--player <uid>]   # production-like test data (scripts/seed-data.ts)
 *   pnpm --filter my-app events unseed                  # removes everything seed created
 *
 * Times: ISO ("2026-12-20T18:00:00-06:00"), "YYYY-MM-DD HH:mm" in Mexico City time, "now", or
 * relative to now ("+30m", "+2h", "+7d"). Add --emulator to use the local Firestore emulator.
 * Status defaults to "live": upcoming before --starts, playable inside, in review after --ends.
 */
import { execFileSync } from 'node:child_process';
import { EVENT_STATUSES, EventError, parseEventPatch, parseNewEvent, type EventInput, type EventPatch } from '../src/lib/events/events';
import { parseNotifyRequest } from '../src/lib/notifications/send';
import { SEED_EVENTS, seedBoard, seedJoined, seedPlayers } from './seed-data';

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
 * Production-like test data (scripts/seed-data.ts): 150 players with profiles and nickname
 * reservations, five events (two finished, one in review, one live, one upcoming) and every round
 * on their boards. Every document gets seed: true; `unseed` deletes exactly those.
 * --player <uid> also places that real account on the boards (its users doc is not touched).
 */
type Value =
  | { stringValue: string }
  | { integerValue: string }
  | { timestampValue: string }
  | { booleanValue: boolean }
  | { nullValue: null };
type Write = { update: { name: string; fields: Record<string, Value> } } | { delete: string };
const docName = (path: string) => `projects/${PROJECT}/databases/${DATABASE}/documents/${path}`;
const ts = (d: Date): Value => ({ timestampValue: d.toISOString() });
const int = (n: number): Value => ({ integerValue: String(n) });
const txt = (s: string): Value => ({ stringValue: s });
const bool = (b: boolean): Value => ({ booleanValue: b });
const SEED = { seed: bool(true) };

async function commit(writes: Write[]) {
  for (let i = 0; i < writes.length; i += 400) {
    const r = await call('POST', `${base}:commit`, { writes: writes.slice(i, i + 400) });
    if (r.status !== 200) throw new Error(`Firestore ${r.status}: ${JSON.stringify(r.json).slice(0, 400)}`);
  }
}

const isSeed = (d: { fields?: Record<string, { booleanValue?: boolean }> }) => d.fields?.seed?.booleanValue === true;

/** Documents that exist, by path, in one round trip. */
async function existing(paths: string[]): Promise<Map<string, Doc>> {
  const found = new Map<string, Doc>();
  for (let i = 0; i < paths.length; i += 100) {
    const r = await fetch(`${base}:batchGet`, { method: 'POST', headers: headers(), body: JSON.stringify({ documents: paths.slice(i, i + 100).map(docName) }) });
    const rows = (await r.json()) as Array<{ found?: Doc }>;
    for (const row of rows) if (row.found) found.set(row.found.name.split('/documents/')[1], row.found);
  }
  return found;
}

async function seed() {
  const now = new Date();
  // Never overwrite real data: events or nicknames that exist without the seed mark.
  const eventPaths = SEED_EVENTS.map((e) => `events/${e.id}`);
  const before = await existing(eventPaths);
  const real = [...before.entries()].filter(([, d]) => !isSeed(d as never)).map(([p]) => p);
  if (real.length) throw new EventError(409, 'event-exists', `${real.join(', ')} already exist and are not test data; not touching them.`);
  if (before.size) {
    console.log('Test data already there: replacing it.');
    await unseed(false);
  }

  let players = seedPlayers();
  const taken = await existing(players.map((p) => `nicknames/${p.nickname.toLowerCase()}`));
  const clashes = [...taken.values()].filter((d) => !isSeed(d as never));
  if (clashes.length) {
    const names = new Set(clashes.map((d) => d.name.split('/').pop()));
    players = players.filter((p) => !names.has(p.nickname.toLowerCase()));
    console.log(`Skipping ${clashes.length} test players whose nickname a real player already has.`);
  }

  let me: { uid: string; nickname: string } | undefined;
  const playerUid = flag('player');
  if (playerUid) {
    const u = await call('GET', `${base}/users/${playerUid}`);
    if (u.status !== 200) throw new Error(`No player profile users/${playerUid}`);
    me = { uid: playerUid, nickname: (u.json.fields as Record<string, { stringValue?: string }>).nickname?.stringValue ?? 'jugador' };
  }

  const writes: Write[] = [];
  const record = new Map<string, number>();
  const played = new Map<string, number>();
  let entries = 0;
  let rounds = 0;
  let joins = 0;
  for (const e of SEED_EVENTS) {
    writes.push({
      update: {
        name: docName(`events/${e.id}`),
        fields: { name: txt(e.name), status: txt(e.status), startsAt: ts(e.startsAt), endsAt: ts(e.endsAt), rewardsSummary: txt(e.rewardsSummary), createdAt: ts(new Date(e.startsAt.getTime() - 14 * 86_400_000)), ...SEED },
      },
    });
    for (const j of seedJoined(e, players, now)) {
      joins++;
      writes.push({ update: { name: docName(`events/${e.id}/joined/${j.uid}`), fields: { uid: txt(j.uid), joinedAt: ts(j.joinedAt), ...SEED } } });
    }
    for (const entry of seedBoard(e, players, now, me)) {
      entries++;
      record.set(entry.uid, Math.max(record.get(entry.uid) ?? 0, entry.best));
      played.set(entry.uid, (played.get(entry.uid) ?? 0) + 1);
      for (const r of entry.rounds) {
        rounds++;
        writes.push({ update: { name: docName(`events/${e.id}/leaderboard/${entry.uid}/rounds/${r.id}`), fields: { score: int(r.score), finishedAt: ts(r.finishedAt), ...SEED } } });
      }
      writes.push({
        update: {
          name: docName(`events/${e.id}/leaderboard/${entry.uid}`),
          fields: { uid: txt(entry.uid), nickname: txt(entry.nickname), total: int(entry.total), best: int(entry.best), rounds: int(entry.rounds.length), reachedAt: ts(entry.reachedAt), ...SEED },
        },
      });
    }
  }
  for (const p of players) {
    const lower = p.nickname.toLowerCase();
    writes.push({
      update: {
        name: docName(`users/${p.uid}`),
        fields: {
          nickname: txt(p.nickname),
          nicknameLower: txt(lower),
          state: p.state ? txt(p.state) : { nullValue: null },
          notifications: bool(p.notifications),
          ageConfirmed: bool(true),
          rulesAcceptedVersion: int(1),
          createdAt: ts(p.createdAt),
          updatedAt: ts(p.createdAt),
          record: int(record.get(p.uid) ?? 0),
          eventsPlayed: int(played.get(p.uid) ?? 0),
          strikes: int(p.strikes),
          ...(p.banned ? { banned: bool(true) } : {}),
          ...SEED,
        },
      },
    });
    writes.push({ update: { name: docName(`nicknames/${lower}`), fields: { uid: txt(p.uid), ...SEED } } });
  }

  await commit(writes);
  console.log(`Seeded ${SEED_EVENTS.length} events, ${players.length} players, ${entries} leaderboard entries, ${rounds} rounds, ${joins} joins (${writes.length} documents)${me ? `; ${me.nickname} placed on the boards` : ''}.`);
  await list();
}

/** Every document of [collection] (at the root) where [field] equals [value]. */
async function docsWhere(collection: string, field: string, value: Value): Promise<string[]> {
  const r = await call('POST', `${base}:runQuery`, {
    structuredQuery: { from: [{ collectionId: collection }], where: { fieldFilter: { field: { fieldPath: field }, op: 'EQUAL', value } } },
  });
  return ((r.json as unknown as Array<{ document?: Doc }>) ?? []).flatMap((row) => (row.document ? [row.document.name] : []));
}

/** Every document of [collection] (at the root) marked seed: true. */
const seededDocs = (collection: string) => docsWhere(collection, 'seed', bool(true));

/** Every document in a collection (a REST path under /documents), following page tokens. */
async function allDocs(collectionPath: string): Promise<Doc[]> {
  const docs: Doc[] = [];
  let page = '';
  do {
    const r = await call('GET', `${base}/${collectionPath}?pageSize=300${page ? `&pageToken=${encodeURIComponent(page)}` : ''}`);
    docs.push(...((r.json.documents as Doc[] | undefined) ?? []));
    page = (r.json.nextPageToken as string | undefined) ?? '';
  } while (page);
  return docs;
}

const pathOf = (name: string) => name.split('/documents/')[1];

/**
 * Deletes an event with everything under it (leaderboard, each player's round history, sign-ups)
 * and the server round records that point at it. Returns how many documents went.
 */
async function wipeEvent(id: string): Promise<number> {
  const writes: Write[] = [];
  const entries = await allDocs(`events/${id}/leaderboard`);
  // Round histories, 10 players at a time.
  for (let i = 0; i < entries.length; i += 10) {
    const lists = await Promise.all(entries.slice(i, i + 10).map((entry) => allDocs(`${pathOf(entry.name)}/rounds`)));
    for (const list of lists) for (const round of list) writes.push({ delete: round.name });
  }
  for (const entry of entries) writes.push({ delete: entry.name });
  // Everyone who joined, real players included: the event itself is going away.
  for (const doc of await allDocs(`events/${id}/joined`)) writes.push({ delete: doc.name });
  for (const name of await docsWhere('rounds', 'eventId', txt(id))) writes.push({ delete: name });
  writes.push({ delete: docName(`events/${id}`) });
  await commit(writes);
  return writes.length;
}

/** Deletes every document marked seed: true: events with their boards, rounds and joins, users, nicknames. */
async function unseed(print = true) {
  const seeded = (await allDocs('events')).filter((d) => isSeed(d as never));
  let deleted = 0;
  for (const event of seeded) deleted += await wipeEvent(event.name.split('/').pop()!);
  const others = [...(await seededDocs('users')), ...(await seededDocs('nicknames'))];
  await commit(others.map((name) => ({ delete: name })));
  deleted += others.length;
  if (print) console.log(`Removed ${seeded.length} test events and ${others.length} test player docs (${deleted} documents).`);
}

/** `events delete --id X --confirm`: removes one event (e.g. made while testing) and everything under it. */
async function deleteCommand() {
  const id = flag('id');
  if (!id) throw new EventError(400, 'bad-id', '--id is required.');
  const event = await call('GET', `${base}/events/${id}`);
  if (event.status !== 200) throw new EventError(404, 'not-found', `No event "${id}".`);
  if (!process.argv.includes('--confirm')) {
    throw new EventError(400, 'confirm', `This deletes "${id}" with its ranking, round history and sign-ups. Add --confirm to go ahead.`);
  }
  console.log(`Deleted "${id}" (${await wipeEvent(id)} documents).`);
}

const commands: Record<string, () => Promise<void>> = { list, create, update, notify: notifyCommand, seed, unseed: () => unseed(), delete: deleteCommand };
const run = commands[command ?? ''];
if (!run) {
  console.log(`Usage: events <list|create|update|notify|delete|seed|unseed> [--emulator] …  (statuses: ${EVENT_STATUSES.join(', ')})`);
  process.exit(command ? 1 : 0);
}
run().then(
  () => process.exit(0),
  (e) => {
    console.error(e instanceof EventError ? `Error (${e.reason}): ${e.message}` : e);
    process.exit(1);
  },
);
