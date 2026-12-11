/**
 * Runs against the Firestore and Auth emulators: `pnpm --filter my-app test:rounds`
 * (needs Java 21+, e.g. JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home").
 * Each test uses its own uid and event, so tests don't interfere.
 */
import { test, before } from 'node:test';
import assert from 'node:assert/strict';
import { initializeApp } from 'firebase-admin/app';
import { Timestamp, getFirestore, type Firestore } from 'firebase-admin/firestore';
import { RoundSim, ROUND_MS, type Tap } from '@soymeksika/game-core';
import { FINISH_GRACE_MS, RoundError, finishRound, startRound } from './rounds';

let db: Firestore;
let n = 0;

before(() => {
  assert.ok(process.env.FIRESTORE_EMULATOR_HOST, 'run through `pnpm test:rounds` (Firestore emulator)');
  db = getFirestore(initializeApp({ projectId: process.env.GCLOUD_PROJECT ?? 'demo-soymeksika' }, `t${Date.now()}`), 'soymeksika');
});

const at = (ms: number) => Timestamp.fromMillis(Date.UTC(2026, 11, 15, 12) + ms);

/** Other players on the board: [total, best] pairs, reached in order (earlier first). */
async function setup(opts: { others?: Array<[number, number]> } = {}) {
  const id = `${++n}-${Date.now()}`;
  const uid = `u${id}`;
  const eventId = `e${id}`;
  await db.doc(`users/${uid}`).set({ nickname: `jugador${n}`, nicknameLower: `jugador${n}` });
  await db.doc(`events/${eventId}`).set({ name: 'Reto Navideño', status: 'live', startsAt: at(-86_400_000), endsAt: at(86_400_000) });
  for (const [i, [total, best]] of (opts.others ?? []).entries()) {
    await db.doc(`events/${eventId}/leaderboard/o${i}`).set({ uid: `o${i}`, nickname: `otro${i}`, total, best, rounds: 3, reachedAt: at(-10_000 + i) });
  }
  return { uid, eventId };
}

/** A human-ish player: taps the button's centre every 140-199 ms. */
function play(seed: string, count: number): Tap[] {
  const sim = new RoundSim(seed);
  const taps: Tap[] = [];
  let t = 200;
  for (let i = 0; i < count && t <= ROUND_MS; i++) {
    sim.advance(t);
    taps.push({ t, ...sim.position });
    sim.tap(t, sim.position.x, sim.position.y);
    t += 140 + ((i * 37) % 60);
  }
  return taps;
}

async function playRound(uid: string, eventId: string | null, hits: number, startMs: number) {
  const r = await startRound(db, uid, { eventId }, at(startMs));
  return finishRound(db, uid, { roundId: r.roundId, taps: play(r.seed, hits) }, at(startMs + ROUND_MS));
}

test('every round adds to the event total; the best single round is kept for "Mejor"', async () => {
  const { uid, eventId } = await setup();
  const first = await playRound(uid, eventId, 40, 0);
  assert.equal(first.status, 'accepted');
  if (first.status === 'accepted') {
    assert.equal(first.score, 40);
    assert.equal(first.total, 40);
    assert.equal(first.best, 40);
  }
  const second = await playRound(uid, eventId, 25, 100_000);
  assert.equal(second.status, 'accepted');
  if (second.status !== 'accepted') return;
  assert.equal(second.score, 25);
  assert.equal(second.total, 65);
  assert.equal(second.best, 40);
  assert.equal(second.previousBest, 40);

  const entry = await db.doc(`events/${eventId}/leaderboard/${uid}`).get();
  assert.equal(entry.get('total'), 65);
  assert.equal(entry.get('best'), 40);
  assert.equal(entry.get('rounds'), 2);
  const user = await db.doc(`users/${uid}`).get();
  assert.equal(user.get('record'), 40);
  assert.equal(user.get('eventsPlayed'), 1);

  const next = await startRound(db, uid, { eventId }, at(200_000));
  assert.equal(next.personalBest, 40);

  // Each accepted round is saved to the player's public history with its score and time.
  const history = await db.collection(`events/${eventId}/leaderboard/${uid}/rounds`).orderBy('finishedAt').get();
  assert.deepEqual(history.docs.map((d) => d.get('score')), [40, 25]);
  assert.deepEqual(history.docs.map((d) => (d.get('finishedAt') as Timestamp).toMillis()), [at(ROUND_MS).toMillis(), at(100_000 + ROUND_MS).toMillis()]);
  assert.deepEqual(Object.keys(history.docs[0].data()).sort(), ['finishedAt', 'score']);
});

test('the leaderboard ranks by total: playing more climbs the ranking', async () => {
  // Others: 100 total (best 60), 70 total (best 70), 30 total.
  const { uid, eventId } = await setup({ others: [[100, 60], [70, 70], [30, 30]] });
  const r1 = await playRound(uid, eventId, 40, 0); // total 40 → 3rd (100, 70 above)
  assert.equal(r1.status === 'accepted' && r1.rank, 3);
  assert.equal(r1.status === 'accepted' && r1.pointsToNextRank, 31); // 70 - 40 + 1

  const r2 = await playRound(uid, eventId, 35, 100_000); // total 75 → 2nd, even though best (40) < 70
  assert.equal(r2.status, 'accepted');
  if (r2.status !== 'accepted') return;
  assert.equal(r2.total, 75);
  assert.equal(r2.rank, 2);
  assert.equal(r2.rankChange, 1);
  assert.equal(r2.pointsToNextRank, 26); // 100 - 75 + 1
});

test('ties go to whoever reached the total first', async () => {
  const { uid, eventId } = await setup({ others: [[40, 40]] });
  const res = await playRound(uid, eventId, 40, 0);
  assert.equal(res.status, 'accepted');
  if (res.status !== 'accepted') return;
  assert.equal(res.total, 40);
  assert.equal(res.rank, 2);
  assert.equal(res.pointsToNextRank, 1);
});

test('the client cannot pick its score: taps for another seed score low', async () => {
  const { uid, eventId } = await setup();
  const started = await startRound(db, uid, { eventId }, at(0));
  const res = await finishRound(db, uid, { roundId: started.roundId, taps: play('some-other-seed', 300) }, at(ROUND_MS));
  if (res.status === 'accepted') assert.ok(res.score < 150, `score ${res.score} should be far below 300`);
});

test('bot-like taps are rejected, add nothing, add a strike, and three strikes ban', async () => {
  const { uid, eventId } = await setup();
  for (let i = 1; i <= 3; i++) {
    const r = await startRound(db, uid, { eventId }, at(i * 100_000));
    const taps = Array.from({ length: 40 }, (_, k) => ({ t: 500 + k * 100, x: 500, y: 700 })); // perfectly even
    const res = await finishRound(db, uid, { roundId: r.roundId, taps }, at(i * 100_000 + ROUND_MS));
    assert.equal(res.status, 'rejected');
    if (res.status === 'rejected') assert.equal(res.strike, i);
  }
  assert.equal((await db.doc(`users/${uid}`).get()).get('banned'), true);
  await assert.rejects(startRound(db, uid, { eventId }, at(500_000)), (e: RoundError) => e.reason === 'banned');
  assert.equal((await db.doc(`events/${eventId}/leaderboard/${uid}`).get()).exists, false);
  assert.equal((await db.collection(`events/${eventId}/leaderboard/${uid}/rounds`).get()).size, 0);
});

test('finishing twice returns the same result (lost responses are retried); too late is refused', async () => {
  const { uid, eventId } = await setup();
  const r = await startRound(db, uid, { eventId }, at(0));
  const first = await finishRound(db, uid, { roundId: r.roundId, taps: play(r.seed, 10) }, at(ROUND_MS));
  const again = await finishRound(db, uid, { roundId: r.roundId, taps: [] }, at(ROUND_MS + 1));
  assert.deepEqual(again, first);
  assert.equal((await db.doc(`events/${eventId}/leaderboard/${uid}`).get()).get('total'), 10); // counted once

  const late = await startRound(db, uid, { eventId }, at(100_000));
  await assert.rejects(finishRound(db, uid, { roundId: late.roundId, taps: [] }, at(100_000 + ROUND_MS + FINISH_GRACE_MS + 1_000)), (e: RoundError) => e.reason === 'round-expired');
  const entry = await db.doc(`events/${eventId}/leaderboard/${uid}`).get();
  assert.equal(entry.get('total'), 10); // the late round added nothing
});

test('one open round per player: starting another closes the previous one', async () => {
  const { uid, eventId } = await setup();
  const a = await startRound(db, uid, { eventId }, at(0));
  const b = await startRound(db, uid, { eventId }, at(5_000));
  await assert.rejects(finishRound(db, uid, { roundId: a.roundId, taps: play(a.seed, 30) }, at(ROUND_MS)), (e: RoundError) => e.reason === 'round-expired');
  const res = await finishRound(db, uid, { roundId: b.roundId, taps: play(b.seed, 20) }, at(5_000 + ROUND_MS));
  assert.equal(res.status === 'accepted' && res.total, 20);
  const user = await db.doc(`users/${uid}`).get();
  assert.equal(user.get('activeRoundId'), undefined);
  const round = await db.doc(`rounds/${b.roundId}`).get();
  assert.ok((round.get('expireAt') as Timestamp).toMillis() > at(0).toMillis());
});

test('starts too close together are refused', async () => {
  const { uid } = await setup();
  await startRound(db, uid, { eventId: null }, at(0));
  await assert.rejects(startRound(db, uid, { eventId: null }, at(1_000)), (e: RoundError) => e.reason === 'too-fast' && e.code === 'resource-exhausted');
  await startRound(db, uid, { eventId: null }, at(3_000));
});

test('no points once the event is final, nor for a player banned mid-round', async () => {
  const { uid, eventId } = await setup();
  const r = await startRound(db, uid, { eventId }, at(0));
  await db.doc(`events/${eventId}`).update({ status: 'final' });
  await assert.rejects(finishRound(db, uid, { roundId: r.roundId, taps: play(r.seed, 30) }, at(ROUND_MS)), (e: RoundError) => e.reason === 'event-closed');
  assert.equal((await db.doc(`events/${eventId}/leaderboard/${uid}`).get()).exists, false);

  const other = await setup();
  const r2 = await startRound(db, other.uid, { eventId: other.eventId }, at(0));
  await db.doc(`users/${other.uid}`).update({ banned: true });
  await assert.rejects(finishRound(db, other.uid, { roundId: r2.roundId, taps: play(r2.seed, 30) }, at(ROUND_MS)), (e: RoundError) => e.reason === 'banned');
  assert.equal((await db.doc(`events/${other.eventId}/leaderboard/${other.uid}`).get()).exists, false);
});

test("a player cannot finish someone else's round", async () => {
  const a = await setup();
  const b = await setup();
  const r = await startRound(db, a.uid, { eventId: a.eventId }, at(0));
  await assert.rejects(finishRound(db, b.uid, { roundId: r.roundId, taps: [] }, at(ROUND_MS)), (e: RoundError) => e.reason === 'round-missing');
});

test('events must be live, profiles must exist, input is validated', async () => {
  const { uid, eventId } = await setup();
  await db.doc(`events/${eventId}`).update({ status: 'final' });
  await assert.rejects(startRound(db, uid, { eventId }, at(0)), (e: RoundError) => e.reason === 'event-not-live');
  await assert.rejects(startRound(db, 'nobody', { eventId: null }, at(0)), (e: RoundError) => e.reason === 'profile-missing');
  await assert.rejects(startRound(db, uid, { eventId: 42 }, at(0)), (e: RoundError) => e.reason === 'bad-event');
  const r = await startRound(db, uid, { eventId: null }, at(0));
  await assert.rejects(finishRound(db, uid, { roundId: r.roundId, taps: [{ t: 'x', x: 1, y: 1 }] }, at(ROUND_MS)), (e: RoundError) => e.reason === 'bad-taps');
  await assert.rejects(finishRound(db, uid, { roundId: r.roundId, taps: new Array(2001).fill({ t: 1, x: 1, y: 1 }) }, at(ROUND_MS)), (e: RoundError) => e.reason === 'bad-taps');
});

test('practice rounds score but never touch the leaderboard', async () => {
  const { uid } = await setup();
  const res = await playRound(uid, null, 25, 0);
  assert.deepEqual(res, { status: 'practice', score: 25 });
  assert.equal((await db.doc(`users/${uid}`).get()).get('record'), undefined);
});

test('HTTP routes: need a Firebase ID token, then start and finish a round', async () => {
  assert.ok(process.env.FIREBASE_AUTH_EMULATOR_HOST, 'needs the Auth emulator');
  process.env.FIREBASE_PROJECT_ID = process.env.GCLOUD_PROJECT ?? 'demo-soymeksika';
  const { POST: start } = await import('../../app/api/rounds/start/route');
  const { POST: finish } = await import('../../app/api/rounds/finish/route');

  const anonymous = await start(new Request('http://x/api/rounds/start', { method: 'POST', body: '{}' }));
  assert.equal(anonymous.status, 401);

  // A real ID token from the Auth emulator.
  const signUp = await fetch(`http://${process.env.FIREBASE_AUTH_EMULATOR_HOST}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=fake`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ returnSecureToken: true }),
  }).then((r) => r.json() as Promise<{ idToken: string; localId: string }>);
  const headers = { Authorization: `Bearer ${signUp.idToken}`, 'Content-Type': 'application/json' };

  const noProfile = await start(new Request('http://x', { method: 'POST', headers, body: JSON.stringify({ eventId: null }) }));
  assert.equal(noProfile.status, 409);
  assert.deepEqual((await noProfile.json()).error, 'profile-missing');

  await db.doc(`users/${signUp.localId}`).set({ nickname: 'http_player', nicknameLower: 'http_player' });
  const started = await start(new Request('http://x', { method: 'POST', headers, body: JSON.stringify({ eventId: null }) }));
  assert.equal(started.status, 200);
  const ticket = (await started.json()) as { roundId: string; seed: string; practice: boolean };
  assert.equal(ticket.practice, true);

  const finished = await finish(new Request('http://x', { method: 'POST', headers, body: JSON.stringify({ roundId: ticket.roundId, taps: play(ticket.seed, 12) }) }));
  assert.equal(finished.status, 200);
  assert.deepEqual(await finished.json(), { status: 'practice', score: 12 });
});
