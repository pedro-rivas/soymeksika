/**
 * Local testing data for the Firestore EMULATOR only (refuses to run without FIRESTORE_EMULATOR_HOST).
 *
 *   FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 GCLOUD_PROJECT=soy-meksika npx tsx scripts/seed-emulator.ts seed
 *   … npx tsx scripts/seed-emulator.ts bump <nickname> <points>   # another player scores, to watch live updates
 *
 * "seed" creates a live "Reto Navideño" (yesterday → in 3 days), an upcoming and a finished event,
 * and 12 players with round histories, in the same shape apps/web/src/lib/rounds/rounds.ts writes.
 */
import { initializeApp } from 'firebase-admin/app';
import { Timestamp, getFirestore } from 'firebase-admin/firestore';

if (!process.env.FIRESTORE_EMULATOR_HOST) {
  console.error('Refusing to run: set FIRESTORE_EMULATOR_HOST (this script is for the emulator only).');
  process.exit(1);
}
const db = getFirestore(initializeApp({ projectId: process.env.GCLOUD_PROJECT ?? 'soy-meksika' }), 'soymeksika');
const DAY = 86_400_000;
const now = Date.now();
const ts = (ms: number) => Timestamp.fromMillis(ms);
const EVENT = 'reto-navideno';

const players: Array<[string, number[]]> = [
  ['dedos_de_oro', [142, 131, 120, 128, 118]],
  ['la_guera_mx', [138, 125, 133, 119]],
  ['chilango_tap', [131, 127, 122, 126]],
  ['norteño_rapido', [127, 110, 121]],
  ['tapatia_99', [124, 118, 109]],
  ['reina_del_tap', [121, 115]],
  ['pulgar_veloz', [115, 108]],
  ['el_compa_tap', [110, 104]],
  ['yucateco_flash', [107, 99]],
  ['dedito_loco', [105]],
  ['tacos_al_tap', [96]],
  ['rayo_regio', [88]],
];

async function seed() {
  await db.doc(`events/${EVENT}`).set({
    name: 'Reto Navideño',
    rewardsSummary: 'Corona para el #1 · trofeos top 3 · insignia top 10',
    status: 'live',
    startsAt: ts(now - DAY),
    endsAt: ts(now + 3 * DAY),
  });
  await db.doc('events/copa-de-reyes').set({ name: 'Copa de Reyes', rewardsSummary: 'Trofeos para el top 3', status: 'upcoming', startsAt: ts(now + 10 * DAY), endsAt: ts(now + 17 * DAY) });
  await db.doc('events/copa-de-muertos').set({ name: 'Copa de Muertos', rewardsSummary: 'Corona para el #1', status: 'final', startsAt: ts(now - 40 * DAY), endsAt: ts(now - 33 * DAY) });
  for (const [i, [nickname, scores]] of players.entries()) {
    const uid = `seed-${i}`;
    const entry = db.doc(`events/${EVENT}/leaderboard/${uid}`);
    let t = now - DAY + i * 60_000;
    for (const [k, score] of scores.entries()) {
      t += 3_600_000;
      await entry.collection('rounds').doc(`r${k}`).set({ score, finishedAt: ts(t) });
    }
    await entry.set({ uid, nickname, total: scores.reduce((a, b) => a + b, 0), best: Math.max(...scores), rounds: scores.length, reachedAt: ts(t) });
    await db.doc(`events/copa-de-muertos/leaderboard/${uid}`).set({ uid, nickname, total: scores[0] * 3, best: scores[0], rounds: 3, reachedAt: ts(now - 35 * DAY + i) });
  }
  console.log(`Seeded ${EVENT} with ${players.length} players.`);
}

async function bump(nickname: string, points: number) {
  const snap = await db.collection(`events/${EVENT}/leaderboard`).where('nickname', '==', nickname).limit(1).get();
  if (snap.empty) throw new Error(`No player ${nickname}`);
  const doc = snap.docs[0];
  const id = `bump-${Date.now()}`;
  await doc.ref.collection('rounds').doc(id).set({ score: points, finishedAt: Timestamp.now() });
  await doc.ref.update({
    total: (doc.get('total') as number) + points,
    best: Math.max(doc.get('best') as number, points),
    rounds: (doc.get('rounds') as number) + 1,
    reachedAt: Timestamp.now(),
  });
  console.log(`${nickname} +${points} → ${(doc.get('total') as number) + points}`);
}

const [cmd, a, b] = process.argv.slice(2);
(cmd === 'bump' ? bump(a, Number(b)) : seed()).then(() => process.exit(0), (e) => { console.error(e); process.exit(1); });
