/**
 * "Eliminar cuenta": removes a player's account and personal data (Google Play requires it in
 * the app). Runs on the server because the player's own rights can't reach everything (their
 * leaderboard entries are server-written).
 *
 * - users/{uid} with its devices (push tokens), and the nickname reservation;
 * - their sign-ups (events/{id}/joined/{uid}) and server round records (rounds/*);
 * - on every leaderboard their name becomes "jugador eliminado" and their public round history
 *   is removed; the points stay so everyone else's rank doesn't jump;
 * - finally the Firebase Auth account itself.
 *
 * Safe to run again if it was interrupted.
 */
import type { Auth } from 'firebase-admin/auth';
import type { Firestore } from 'firebase-admin/firestore';

export const DELETED_NICKNAME = 'jugador eliminado';

export type DeleteAccountResult = { events: number; leaderboards: number; joins: number; rounds: number };

export async function deleteAccount(db: Firestore, auth: Auth, uid: string): Promise<DeleteAccountResult> {
  const result: DeleteAccountResult = { events: 0, leaderboards: 0, joins: 0, rounds: 0 };
  const userRef = db.collection('users').doc(uid);
  const user = await userRef.get();
  const nicknameLower = user.get('nicknameLower') as string | undefined;

  const events = await db.collection('events').select().get();
  result.events = events.size;
  for (const event of events.docs) {
    const joined = event.ref.collection('joined').doc(uid);
    if ((await joined.get()).exists) {
      await joined.delete();
      result.joins++;
    }
    const entry = event.ref.collection('leaderboard').doc(uid);
    if ((await entry.get()).exists) {
      await db.recursiveDelete(entry.collection('rounds'));
      await entry.update({ nickname: DELETED_NICKNAME });
      result.leaderboards++;
    }
  }

  const rounds = await db.collection('rounds').where('uid', '==', uid).select().get();
  const writer = db.bulkWriter();
  for (const round of rounds.docs) void writer.delete(round.ref);
  await writer.close();
  result.rounds = rounds.size;

  if (nicknameLower) {
    const nickname = db.collection('nicknames').doc(nicknameLower);
    const reservation = await nickname.get();
    if (reservation.exists && reservation.get('uid') === uid) await nickname.delete();
  }
  await db.recursiveDelete(userRef); // the profile and its devices

  try {
    await auth.deleteUser(uid);
  } catch (e) {
    if ((e as { code?: string }).code !== 'auth/user-not-found') throw e;
  }
  return result;
}
