/**
 * Runs against the Firestore emulator: `pnpm --filter my-app test:notifications`
 * (needs Java 21+, e.g. JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home").
 * FCM itself is faked; the device rules in /firestore.rules are checked through the emulator's
 * REST API with unsigned test ID tokens (the emulator accepts them).
 */
import { test, before } from 'node:test';
import assert from 'node:assert/strict';
import { initializeApp } from 'firebase-admin/app';
import { getFirestore, type Firestore } from 'firebase-admin/firestore';
import type { Message, MulticastMessage } from 'firebase-admin/messaging';
import { EVENTS_TOPIC, NotifyError, parseNotifyRequest, sendNotification, type Sender } from './send';

const PROJECT = process.env.GCLOUD_PROJECT ?? 'demo-soymeksika';
let db: Firestore;
let n = 0;

before(() => {
  assert.ok(process.env.FIRESTORE_EMULATOR_HOST, 'run through `pnpm test:notifications` (Firestore emulator)');
  db = getFirestore(initializeApp({ projectId: PROJECT }, `n${Date.now()}`), 'soymeksika');
});

function fakeSender(deadTokens: string[] = []) {
  const sent: Array<Message | MulticastMessage> = [];
  const sender: Sender = {
    async send(message) {
      sent.push(message);
      return 'projects/demo/messages/1';
    },
    async sendEachForMulticast(message) {
      sent.push(message);
      const responses = message.tokens.map((t) =>
        deadTokens.includes(t) ? { success: false, error: { code: 'messaging/registration-token-not-registered' } } : { success: true },
      );
      const ok = responses.filter((r) => r.success).length;
      return { successCount: ok, failureCount: responses.length - ok, responses };
    },
  };
  return { sender, sent };
}

test('parse: title and body are required and trimmed; ids are checked', () => {
  assert.deepEqual(parseNotifyRequest({ title: ' ¡Empezó! ', body: ' Juega ya ' }), { title: '¡Empezó!', body: 'Juega ya', uid: undefined, eventId: undefined });
  assert.throws(() => parseNotifyRequest({ body: 'x' }), (e) => e instanceof NotifyError && e.reason === 'bad-title');
  assert.throws(() => parseNotifyRequest({ title: 'x', body: '' }), (e) => e instanceof NotifyError && e.reason === 'bad-body');
  assert.throws(() => parseNotifyRequest({ title: 'x'.repeat(101), body: 'y' }), (e) => e instanceof NotifyError && e.status === 400);
  assert.throws(() => parseNotifyRequest({ title: 'x', body: 'y', uid: 'a/b' }), (e) => e instanceof NotifyError && e.reason === 'bad-uid');
  assert.throws(() => parseNotifyRequest([]), (e) => e instanceof NotifyError && e.reason === 'bad-body');
});

test('without uid it goes to the events topic, with the event id as data', async () => {
  const { sender, sent } = fakeSender();
  const result = await sendNotification(db, sender, { title: 'Reto Navideño', body: 'Ya empezó', eventId: 'reto-navideno' });
  assert.equal(result.target, 'topic');
  const message = sent[0] as Message & { topic: string };
  assert.equal(message.topic, EVENTS_TOPIC);
  assert.deepEqual(message.notification, { title: 'Reto Navideño', body: 'Ya empezó' });
  assert.deepEqual(message.data, { eventId: 'reto-navideno' });
});

test('with uid it goes to every phone of that player and deletes dead tokens', async () => {
  const uid = `u${++n}-${Date.now()}`;
  await db.doc(`users/${uid}/devices/phone`).set({ token: 'good-token', platform: 'android' });
  await db.doc(`users/${uid}/devices/old-phone`).set({ token: 'dead-token', platform: 'android' });
  const { sender, sent } = fakeSender(['dead-token']);

  const result = await sendNotification(db, sender, { title: 'Te rebasaron', body: 'Vuelve al top 10' , uid });

  assert.deepEqual(result, { target: 'player', uid, devices: 2, sent: 1, failed: 1, removed: 1 });
  assert.deepEqual([...(sent[0] as MulticastMessage).tokens].sort(), ['dead-token', 'good-token']);
  assert.equal((await db.doc(`users/${uid}/devices/old-phone`).get()).exists, false);
  assert.equal((await db.doc(`users/${uid}/devices/phone`).get()).exists, true);
});

test('a player with no phones is a 404', async () => {
  const { sender } = fakeSender();
  await assert.rejects(
    sendNotification(db, sender, { title: 'x', body: 'y', uid: `nobody${Date.now()}` }),
    (e) => e instanceof NotifyError && e.status === 404 && e.reason === 'no-devices',
  );
});

// ------------------------------------------------------------------ firestore.rules: devices

/** An unsigned Firebase ID token; the emulator accepts these. */
function idToken(uid: string): string {
  const b64 = (o: object) => Buffer.from(JSON.stringify(o)).toString('base64url');
  const now = Math.floor(Date.now() / 1000);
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

const docsUrl = () => `http://${process.env.FIRESTORE_EMULATOR_HOST}/v1/projects/${PROJECT}/databases/soymeksika/documents`;

/** Writes a device doc as `asUid`, with updatedAt set to the request time like the app does. */
async function writeDevice(asUid: string, path: string, fields: Record<string, string>, serverTime = true) {
  const name = `projects/${PROJECT}/databases/soymeksika/documents/${path}`;
  const values = Object.fromEntries(Object.entries(fields).map(([k, v]) => [k, { stringValue: v }]));
  const write = {
    update: { name, fields: values },
    ...(serverTime ? { updateTransforms: [{ fieldPath: 'updatedAt', setToServerValue: 'REQUEST_TIME' }] } : {}),
  };
  const res = await fetch(`${docsUrl()}:commit`, {
    method: 'POST',
    headers: { 'content-type': 'application/json', authorization: `Bearer ${idToken(asUid)}` },
    body: JSON.stringify({ writes: [write] }),
  });
  return res.status;
}

async function deleteDevice(asUid: string, path: string) {
  const res = await fetch(`${docsUrl()}/${path}`, { method: 'DELETE', headers: { authorization: `Bearer ${idToken(asUid)}` } });
  return res.status;
}

test('rules: a player can save, update and delete their own device token', async () => {
  const uid = `r${++n}-${Date.now()}`;
  const path = `users/${uid}/devices/install1`;
  assert.equal(await writeDevice(uid, path, { token: 'tok-1', platform: 'android' }), 200);
  assert.equal(await writeDevice(uid, path, { token: 'tok-2', platform: 'android' }), 200);
  assert.equal(await deleteDevice(uid, path), 200);
});

test('rules: nobody else can write or delete a player\'s devices', async () => {
  const uid = `r${++n}-${Date.now()}`;
  const path = `users/${uid}/devices/install1`;
  assert.equal(await writeDevice('intruder', path, { token: 'tok', platform: 'android' }), 403);
  assert.equal(await writeDevice(uid, path, { token: 'tok', platform: 'android' }), 200);
  assert.equal(await deleteDevice('intruder', path), 403);
});

test('rules: bad device docs are refused', async () => {
  const uid = `r${++n}-${Date.now()}`;
  const path = `users/${uid}/devices/install1`;
  assert.equal(await writeDevice(uid, path, { token: '', platform: 'android' }), 403, 'empty token');
  assert.equal(await writeDevice(uid, path, { token: 'tok', platform: 'windows' }), 403, 'unknown platform');
  assert.equal(await writeDevice(uid, path, { token: 'tok', platform: 'android', extra: 'x' }), 403, 'extra field');
  assert.equal(await writeDevice(uid, path, { token: 'tok', platform: 'android' }, false), 403, 'no updatedAt');
});
