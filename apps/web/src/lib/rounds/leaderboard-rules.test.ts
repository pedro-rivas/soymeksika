/**
 * /firestore.rules for rankings, checked through the Firestore emulator's REST API with unsigned
 * test ID tokens (the emulator accepts them). Run with `pnpm --filter my-app test:rounds`.
 * These are exactly the reads the Android app makes: top N ordered by total, count() for ranks,
 * one player's round history.
 */
import { test, before } from 'node:test';
import assert from 'node:assert/strict';
import { initializeApp } from 'firebase-admin/app';
import { Timestamp, getFirestore, type Firestore } from 'firebase-admin/firestore';

const PROJECT = process.env.GCLOUD_PROJECT ?? 'demo-soymeksika';
const EVENT = `rules-${Date.now()}`;
let db: Firestore;

before(async () => {
  assert.ok(process.env.FIRESTORE_EMULATOR_HOST, 'run through `pnpm test:rounds` (Firestore emulator)');
  db = getFirestore(initializeApp({ projectId: PROJECT }, `lr${Date.now()}`), 'soymeksika');
  await db.doc(`events/${EVENT}`).set({ name: 'Reto', status: 'live', startsAt: Timestamp.now(), endsAt: Timestamp.now() });
  for (const [i, total] of [30, 20, 10].entries()) {
    await db.doc(`events/${EVENT}/leaderboard/p${i}`).set({ uid: `p${i}`, nickname: `p${i}`, total, best: total, rounds: 1, reachedAt: Timestamp.now() });
  }
  await db.doc(`events/${EVENT}/leaderboard/p0/rounds/r1`).set({ score: 30, finishedAt: Timestamp.now() });
});

function idToken(uid: string): string {
  const b64 = (o: object) => Buffer.from(JSON.stringify(o)).toString('base64url');
  const now = Math.floor(Date.now() / 1000);
  return `${b64({ alg: 'none', typ: 'JWT' })}.${b64({
    iss: `https://securetoken.google.com/${PROJECT}`, aud: PROJECT, sub: uid, user_id: uid,
    iat: now, exp: now + 3600, auth_time: now, firebase: { sign_in_provider: 'google.com' },
  })}.`;
}

const docs = () => `http://${process.env.FIRESTORE_EMULATOR_HOST}/v1/projects/${PROJECT}/databases/soymeksika/documents`;
const headers = (uid: string | null) => ({ 'content-type': 'application/json', ...(uid ? { authorization: `Bearer ${idToken(uid)}` } : {}) });

async function topN(uid: string | null, limit: number) {
  const res = await fetch(`${docs()}/events/${EVENT}:runQuery`, {
    method: 'POST',
    headers: headers(uid),
    body: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: 'leaderboard' }],
        orderBy: [{ field: { fieldPath: 'total' }, direction: 'DESCENDING' }, { field: { fieldPath: 'reachedAt' }, direction: 'ASCENDING' }],
        limit,
      },
    }),
  });
  return { status: res.status, rows: res.ok ? ((await res.json()) as Array<{ document?: unknown }>).filter((r) => r.document).length : 0 };
}

async function countAbove(uid: string | null, total: number) {
  const res = await fetch(`${docs()}/events/${EVENT}:runAggregationQuery`, {
    method: 'POST',
    headers: headers(uid),
    body: JSON.stringify({
      structuredAggregationQuery: {
        structuredQuery: {
          from: [{ collectionId: 'leaderboard' }],
          where: { fieldFilter: { field: { fieldPath: 'total' }, op: 'GREATER_THAN', value: { integerValue: String(total) } } },
        },
        aggregations: [{ alias: 'n', count: {} }],
      },
    }),
  });
  if (!res.ok) return { status: res.status, count: -1 };
  const body = (await res.json()) as Array<{ result?: { aggregateFields?: { n?: { integerValue?: string } } } }>;
  return { status: res.status, count: Number(body[0]?.result?.aggregateFields?.n?.integerValue ?? -1) };
}

test('rules: a signed-in player can read the top of the ranking', async () => {
  assert.deepEqual(await topN('anyone', 50), { status: 200, rows: 3 });
});

test('rules: a signed-in player can count, which is how the app gets a rank', async () => {
  assert.deepEqual(await countAbove('anyone', 15), { status: 200, count: 2 });
});

test('rules: a signed-in player can read someone\'s round history', async () => {
  const res = await fetch(`${docs()}/events/${EVENT}/leaderboard/p0/rounds?pageSize=100`, { headers: headers('anyone') });
  assert.equal(res.status, 200);
});

test('rules: signed-out visitors can\'t read rankings', async () => {
  assert.equal((await topN(null, 50)).status, 403);
  assert.equal((await countAbove(null, 0)).status, 403);
});

test('rules: players can\'t write rankings or round history', async () => {
  const write = (path: string) =>
    fetch(`${docs()}/${path}?updateMask.fieldPaths=total`, {
      method: 'PATCH',
      headers: headers('p2'),
      body: JSON.stringify({ fields: { total: { integerValue: '9999' } } }),
    }).then((r) => r.status);
  assert.equal(await write(`events/${EVENT}/leaderboard/p2`), 403);
  assert.equal(await write(`events/${EVENT}/leaderboard/p2/rounds/r9`), 403);
});
