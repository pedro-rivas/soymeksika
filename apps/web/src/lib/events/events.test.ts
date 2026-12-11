/**
 * Runs against the Firestore emulator: `pnpm --filter my-app test:events`
 * (needs Java 21+, e.g. JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home").
 */
import { test, before } from 'node:test';
import assert from 'node:assert/strict';
import { initializeApp } from 'firebase-admin/app';
import { getFirestore, type Firestore } from 'firebase-admin/firestore';
import { EventError, createEvent, listEvents, parseEventPatch, parseNewEvent, slugify, updateEvent } from './events';

let db: Firestore;
let n = 0;
const HOUR = 3_600_000;
const iso = (ms: number) => new Date(Date.now() + ms).toISOString();
const uniqueName = (base: string) => `${base} ${++n}${Date.now() % 100000}`;

before(() => {
  assert.ok(process.env.FIRESTORE_EMULATOR_HOST, 'run through `pnpm test:events` (Firestore emulator)');
  db = getFirestore(initializeApp({ projectId: process.env.GCLOUD_PROJECT ?? 'demo-soymeksika' }, `ev${Date.now()}`), 'soymeksika');
});

const isError = (reason: string) => (e: unknown) => e instanceof EventError && e.reason === reason;

test('slugify turns a Spanish name into an id', () => {
  assert.equal(slugify('Reto Navideño 2026'), 'reto-navideno-2026');
  assert.equal(slugify('  ¡Copa de Reyes!  '), 'copa-de-reyes');
});

test('parse: a new event needs a name and valid dates; id and status have defaults', () => {
  const e = parseNewEvent({ name: 'Reto Navideño', startsAt: iso(HOUR), endsAt: iso(48 * HOUR) });
  assert.equal(e.id, 'reto-navideno');
  assert.equal(e.status, 'live');
  assert.equal(e.rewardsSummary, undefined);
  assert.throws(() => parseNewEvent({ startsAt: iso(0), endsAt: iso(HOUR) }), isError('bad-name'));
  assert.throws(() => parseNewEvent({ name: 'X Y Z', startsAt: 'mañana', endsAt: iso(HOUR) }), isError('bad-startsAt'));
  assert.throws(() => parseNewEvent({ name: 'X Y Z', startsAt: iso(2 * HOUR), endsAt: iso(HOUR) }), isError('bad-dates'));
  assert.throws(() => parseNewEvent({ name: 'X Y Z', startsAt: iso(-48 * HOUR), endsAt: iso(-HOUR) }), isError('bad-dates'));
  assert.throws(() => parseNewEvent({ name: 'X Y Z', id: 'Bad Id', startsAt: iso(0), endsAt: iso(HOUR) }), isError('bad-id'));
  assert.throws(() => parseNewEvent({ name: 'X Y Z', status: 'open', startsAt: iso(0), endsAt: iso(HOUR) }), isError('bad-status'));
});

test('parse: a patch needs an id and at least one change', () => {
  assert.deepEqual(parseEventPatch({ id: 'reto', status: 'final' }), { id: 'reto', status: 'final' });
  assert.throws(() => parseEventPatch({ id: 'reto' }), isError('nothing-to-change'));
  assert.throws(() => parseEventPatch({ status: 'final' }), isError('bad-id'));
});

test('create stores the event, and the same id cannot be created twice', async () => {
  const input = parseNewEvent({ name: uniqueName('Reto Navideño'), startsAt: iso(-HOUR), endsAt: iso(24 * HOUR), rewardsSummary: 'Corona para el #1' });
  const stored = await createEvent(db, input);
  assert.equal(stored.shownAs, 'live');
  const doc = await db.doc(`events/${input.id}`).get();
  assert.equal(doc.get('name'), input.name);
  assert.equal(doc.get('status'), 'live');
  assert.equal(doc.get('rewardsSummary'), 'Corona para el #1');
  assert.equal(doc.get('startsAt').toMillis(), input.startsAt.getTime());
  await assert.rejects(createEvent(db, input), (e) => e instanceof EventError && e.status === 409);
});

test('a "live" event shows as upcoming before it starts and in review after it ends', async () => {
  const later = await createEvent(db, parseNewEvent({ name: uniqueName('Copa'), startsAt: iso(2 * HOUR), endsAt: iso(5 * HOUR) }));
  assert.equal(later.shownAs, 'upcoming');
  const all = await listEvents(db);
  assert.ok(all.some((e) => e.id === later.id && e.shownAs === 'upcoming'));
});

test('update changes only the given fields and checks the dates', async () => {
  const input = parseNewEvent({ name: uniqueName('Copa Patria'), startsAt: iso(-HOUR), endsAt: iso(HOUR) });
  await createEvent(db, input);
  const done = await updateEvent(db, { id: input.id, status: 'final' });
  assert.equal(done.status, 'final');
  assert.equal(done.shownAs, 'final');
  assert.equal(done.name, input.name);
  await assert.rejects(updateEvent(db, { id: input.id, endsAt: new Date(Date.now() - 2 * HOUR) }), isError('bad-dates'));
  await assert.rejects(updateEvent(db, { id: 'no-such-event', name: 'x' }), (e) => e instanceof EventError && e.status === 404);
});
