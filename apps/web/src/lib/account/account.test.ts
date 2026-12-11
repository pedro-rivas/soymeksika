/**
 * Runs against the Firestore and Auth emulators: `pnpm --filter my-app test:account`
 * (needs Java 21+, e.g. JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home").
 * Covers DELETE /api/account and the profile/nickname rules in /firestore.rules (checked through
 * the emulator's REST API with unsigned test ID tokens, which the emulator accepts).
 */
import { test, before } from 'node:test';
import assert from 'node:assert/strict';
import { initializeApp } from 'firebase-admin/app';
import { getAuth, type Auth } from 'firebase-admin/auth';
import { Timestamp, getFirestore, type Firestore } from 'firebase-admin/firestore';
import { DELETED_NICKNAME, deleteAccount } from './delete';

const PROJECT = process.env.GCLOUD_PROJECT ?? 'demo-soymeksika';
let db: Firestore;
let auth: Auth;
let n = 0;

before(() => {
  assert.ok(process.env.FIRESTORE_EMULATOR_HOST && process.env.FIREBASE_AUTH_EMULATOR_HOST, 'run through `pnpm test:account`');
  const app = initializeApp({ projectId: PROJECT }, `a${Date.now()}`);
  db = getFirestore(app, 'soymeksika');
  auth = getAuth(app);
});

const unique = () => `${++n}${Date.now()}`;

/** A player with a profile, nickname, a phone, a sign-up, a leaderboard entry with history and a round record. */
async function player(uid: string, nickname: string, eventId: string) {
  await db.doc(`users/${uid}`).set({ nickname, nicknameLower: nickname.toLowerCase(), notifications: true });
  await db.doc(`nicknames/${nickname.toLowerCase()}`).set({ uid });
  await db.doc(`users/${uid}/devices/phone1`).set({ token: `tok-${uid}`, platform: 'android', updatedAt: Timestamp.now() });
  await db.doc(`events/${eventId}/joined/${uid}`).set({ uid, joinedAt: Timestamp.now() });
  await db.doc(`events/${eventId}/leaderboard/${uid}`).set({ uid, nickname, total: 120, best: 70, rounds: 2, reachedAt: Timestamp.now() });
  await db.doc(`events/${eventId}/leaderboard/${uid}/rounds/r1-${uid}`).set({ score: 70, finishedAt: Timestamp.now() });
  await db.doc(`rounds/r1-${uid}`).set({ uid, eventId, status: 'accepted', score: 70 });
}

test('deleting an account removes personal data, anonymises rankings and keeps others intact', async () => {
  const eventId = `ev${unique()}`;
  await db.doc(`events/${eventId}`).set({ name: 'Copa', status: 'live' });
  const uid = `del${unique()}`;
  const other = `keep${unique()}`;
  await auth.createUser({ uid });
  await player(uid, `borrar${n}`, eventId);
  await player(other, `quedar${n}`, eventId);

  const result = await deleteAccount(db, auth, uid);
  assert.equal(result.joins, 1);
  assert.equal(result.leaderboards, 1);
  assert.equal(result.rounds, 1);

  assert.equal((await db.doc(`users/${uid}`).get()).exists, false);
  assert.equal((await db.collection(`users/${uid}/devices`).get()).size, 0);
  assert.equal((await db.doc(`nicknames/borrar${n}`).get()).exists, false);
  assert.equal((await db.doc(`events/${eventId}/joined/${uid}`).get()).exists, false);
  assert.equal((await db.doc(`rounds/r1-${uid}`).get()).exists, false);
  const entry = await db.doc(`events/${eventId}/leaderboard/${uid}`).get();
  assert.equal(entry.get('nickname'), DELETED_NICKNAME);
  assert.equal(entry.get('total'), 120); // ranks of everyone else don't move
  assert.equal((await db.collection(`events/${eventId}/leaderboard/${uid}/rounds`).get()).size, 0);
  await assert.rejects(auth.getUser(uid), (e: { code?: string }) => e.code === 'auth/user-not-found');

  // Another player is untouched.
  assert.equal((await db.doc(`users/${other}`).get()).exists, true);
  assert.equal((await db.doc(`events/${eventId}/leaderboard/${other}`).get()).get('nickname'), `quedar${n}`);
  assert.equal((await db.doc(`events/${eventId}/joined/${other}`).get()).exists, true);

  // Running it again (e.g. after an interrupted attempt) is harmless.
  await deleteAccount(db, auth, uid);
});

test('HTTP: DELETE /api/account needs a Firebase ID token and deletes the caller', async () => {
  process.env.FIREBASE_PROJECT_ID = PROJECT;
  const { DELETE } = await import('../../app/api/account/route');
  assert.equal((await DELETE(new Request('http://x/api/account', { method: 'DELETE' }))).status, 401);

  const signUp = await fetch(`http://${process.env.FIREBASE_AUTH_EMULATOR_HOST}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=fake`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ returnSecureToken: true }),
  }).then((r) => r.json() as Promise<{ idToken: string; localId: string }>);
  const eventId = `ev${unique()}`;
  await db.doc(`events/${eventId}`).set({ name: 'Copa', status: 'live' });
  await player(signUp.localId, `http${n}`, eventId);

  const res = await DELETE(new Request('http://x/api/account', { method: 'DELETE', headers: { Authorization: `Bearer ${signUp.idToken}` } }));
  assert.equal(res.status, 200);
  assert.deepEqual(await res.json(), { deleted: true });
  assert.equal((await db.doc(`users/${signUp.localId}`).get()).exists, false);
});

// ------------------------------------------------------------------ rules

function idToken(uid: string) {
  const now = Math.floor(Date.now() / 1000);
  const b64 = (o: object) => Buffer.from(JSON.stringify(o)).toString('base64url');
  return `${b64({ alg: 'none', typ: 'JWT' })}.${b64({
    iss: `https://securetoken.google.com/${PROJECT}`,
    aud: PROJECT,
    sub: uid,
    user_id: uid,
    iat: now,
    exp: now + 3600,
    auth_time: now,
    firebase: { sign_in_provider: 'google.com' },
  })}.`;
}

const root = `projects/${PROJECT}/databases/soymeksika/documents`;
const docsUrl = () => `http://${process.env.FIRESTORE_EMULATOR_HOST}/v1/${root}`;

/** Creates a profile + nickname in one commit, as the app does. */
async function signUpAs(uid: string, nickname: string) {
  const str = (v: string) => ({ stringValue: v });
  const writes = [
    { update: { name: `${root}/nicknames/${nickname.toLowerCase()}`, fields: { uid: str(uid) } } },
    {
      update: {
        name: `${root}/users/${uid}`,
        fields: {
          nickname: str(nickname),
          nicknameLower: str(nickname.toLowerCase()),
          state: { nullValue: null },
          notifications: { booleanValue: true },
          ageConfirmed: { booleanValue: true },
          rulesAcceptedVersion: { integerValue: '1' },
        },
      },
      updateTransforms: [
        { fieldPath: 'createdAt', setToServerValue: 'REQUEST_TIME' },
        { fieldPath: 'updatedAt', setToServerValue: 'REQUEST_TIME' },
      ],
    },
  ];
  const res = await fetch(`${docsUrl()}:commit`, {
    method: 'POST',
    headers: { 'content-type': 'application/json', authorization: `Bearer ${idToken(uid)}` },
    body: JSON.stringify({ writes }),
  });
  return res.status;
}

async function clientDelete(uid: string, path: string) {
  return (await fetch(`${docsUrl()}/${path}`, { method: 'DELETE', headers: { authorization: `Bearer ${idToken(uid)}` } })).status;
}

/** The notifications switch: changes notifications + updatedAt only. */
async function toggleNotifications(uid: string, on: boolean) {
  const res = await fetch(`${docsUrl()}:commit`, {
    method: 'POST',
    headers: { 'content-type': 'application/json', authorization: `Bearer ${idToken(uid)}` },
    body: JSON.stringify({
      writes: [
        {
          update: { name: `${root}/users/${uid}`, fields: { notifications: { booleanValue: on } } },
          updateMask: { fieldPaths: ['notifications'] },
          updateTransforms: [{ fieldPath: 'updatedAt', setToServerValue: 'REQUEST_TIME' }],
        },
      ],
    }),
  });
  return res.status;
}

test('rules: players sign up with a valid nickname; reserved and lookalike names are refused', async () => {
  assert.equal(await signUpAs(`s${unique()}`, `plain_${n}`), 200, 'ascii');
  assert.equal(await signUpAs(`s${unique()}`, `ñandú_${n}`), 200, 'accents lower');
  assert.equal(await signUpAs(`s${unique()}`, `Ñandu_${n}`), 403, 'capital Ñ'); // rules can't lower-case it
  assert.equal(await signUpAs(`s${unique()}`, 'Admin'), 403);
  assert.equal(await signUpAs(`s${unique()}`, 'soymeksika'), 403);
  assert.equal(await signUpAs(`s${unique()}`, `аdmin${n}`), 403); // Cyrillic "а"
});

test('rules: the app cannot delete a profile or a nickname (deletion goes through the server)', async () => {
  const uid = `s${unique()}`;
  const nick = `quedo${n}`;
  assert.equal(await signUpAs(uid, nick), 200);
  assert.equal(await clientDelete(uid, `users/${uid}`), 403);
  assert.equal(await clientDelete(uid, `nicknames/${nick}`), 403);
});

test('rules: server fields on the profile (active round, strikes) never block the notifications switch', async () => {
  const uid = `s${unique()}`;
  assert.equal(await signUpAs(uid, `switch${n}`), 200);
  await db.doc(`users/${uid}`).update({ activeRoundId: 'r1', lastRoundStartAt: Timestamp.now(), strikes: 1, record: 50 });
  assert.equal(await toggleNotifications(uid, false), 200);
  assert.equal((await db.doc(`users/${uid}`).get()).get('notifications'), false);
});
