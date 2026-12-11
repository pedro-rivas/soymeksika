/**
 * Round lifecycle and scoring, used by the /api/rounds/* routes. The app never reports a score:
 * it sends the raw taps, and the server replays them from a seed it chose (game-core), exactly
 * like the Kotlin client does.
 *
 * Scoring: every accepted round ADDS its points to the player's event total, and the event
 * leaderboard ranks by that total (ties go to whoever reached the total first). The best single
 * round is kept too, for "Mejor" on screen.
 *
 * Firestore layout (database "soymeksika", see /firestore.rules):
 *   events/{eventId}                    name, status ("live"...), startsAt, endsAt
 *   events/{eventId}/leaderboard/{uid}  uid, nickname, total, best, rounds, reachedAt (when total last changed)
 *   events/{eventId}/leaderboard/{uid}/rounds/{roundId}  score, finishedAt — public history of accepted rounds
 *   rounds/{roundId}                    uid, eventId, practice, seed, status, startedAt, expireAt, outcome, ...
 *   users/{uid}                         profile + server fields record, eventsPlayed, strikes, banned,
 *                                       activeRoundId, lastRoundStartAt
 *
 * Integrity: a player has at most one open round (starting a new one closes the previous), so
 * rounds can't be played in parallel; starts are spaced at least MIN_START_GAP_MS apart; a
 * finish re-checks the ban and the event inside its transaction; and finishing the same round
 * again returns the same result (the app retries when a response is lost).
 */
import { randomBytes } from 'node:crypto';
import { FieldValue, Timestamp, type Firestore } from 'firebase-admin/firestore';
import { FIELD_H, FIELD_W, ROUND_MS, replayRound, type Tap } from '@soymeksika/game-core';

export const MAX_STRIKES = 3;
/**
 * How long after the 60 s round a finish is still accepted: covers a connection that drops right
 * at the end (the app keeps retrying for this long). Operators: wait this long after an event's
 * end before setting it to "final".
 */
export const FINISH_GRACE_MS = 5 * 60_000;
/** A human tops out near 15 taps/s; anything far above this is junk input. */
export const MAX_TAPS = 2_000;
/** Minimum time between two round starts by the same player. */
export const MIN_START_GAP_MS = 3_000;
/** Round documents carry expireAt = startedAt + this, for a Firestore TTL policy. */
export const ROUND_TTL_MS = 90 * 86_400_000;

type RoundErrorCode =
  | 'unauthenticated'
  | 'invalid-argument'
  | 'failed-precondition'
  | 'permission-denied'
  | 'not-found'
  | 'resource-exhausted';

/** A domain error the API turns into an HTTP error; [reason] tells the app which message to show. */
export class RoundError extends Error {
  readonly code: RoundErrorCode;
  readonly reason: string;

  constructor(code: RoundErrorCode, reason: string, message: string) {
    super(message);
    this.code = code;
    this.reason = reason;
  }
}

export type StartRoundResult = {
  roundId: string;
  seed: string;
  eventId: string | null;
  eventName: string | null;
  practice: boolean;
  personalBest: number;
};

export type FinishRoundResult =
  | { status: 'practice'; score: number }
  | { status: 'rejected'; score: number; strike: number; maxStrikes: number }
  | {
      status: 'accepted';
      /** This round's points. */
      score: number;
      /** Best single round before this one. */
      previousBest: number;
      /** Best single round including this one. */
      best: number;
      /** Event total after adding this round (what the leaderboard ranks by). */
      total: number;
      rank: number;
      rankChange: number;
      pointsToNextRank: number | null;
    };

/** What a finish decided, saved on the round so a retried finish returns the same result. */
type Outcome =
  | { kind: 'expired' }
  | { kind: 'banned' }
  | { kind: 'event-closed' }
  | { kind: 'practice'; score: number }
  | { kind: 'rejected'; score: number; strike: number }
  | {
      kind: 'accepted';
      eventId: string;
      score: number;
      previousBest: number;
      best: number;
      total: number;
      reachedAt: Timestamp;
      previousTotal: number;
      previousReachedAt: Timestamp | null;
    };

const users = (db: Firestore) => db.collection('users');
const events = (db: Firestore) => db.collection('events');
const rounds = (db: Firestore) => db.collection('rounds');
const leaderboard = (db: Firestore, eventId: string) => events(db).doc(eventId).collection('leaderboard');

export async function startRound(db: Firestore, uid: string, data: unknown, now = Timestamp.now()): Promise<StartRoundResult> {
  const eventId = (data as { eventId?: unknown } | null)?.eventId ?? null;
  if (eventId !== null && (typeof eventId !== 'string' || eventId.length === 0 || eventId.length > 64)) {
    throw new RoundError('invalid-argument', 'bad-event', 'eventId must be a string or null.');
  }

  const userRef = users(db).doc(uid);
  const eventRef = eventId !== null ? events(db).doc(eventId) : null;
  const ref = rounds(db).doc();
  const seed = randomBytes(16).toString('hex');

  return db.runTransaction(async (tx) => {
    const user = await tx.get(userRef);
    if (!user.exists) throw new RoundError('failed-precondition', 'profile-missing', 'Finish your profile first.');
    if (user.get('banned') === true) throw new RoundError('permission-denied', 'banned', 'This account is out of the rankings.');
    const lastStart = user.get('lastRoundStartAt') as Timestamp | undefined;
    if (lastStart && Math.abs(now.toMillis() - lastStart.toMillis()) < MIN_START_GAP_MS) {
      throw new RoundError('resource-exhausted', 'too-fast', 'Wait a moment before starting another round.');
    }

    let eventName: string | null = null;
    let personalBest = (user.get('record') as number | undefined) ?? 0;
    if (eventRef !== null) {
      const event = await tx.get(eventRef);
      if (!event.exists) throw new RoundError('not-found', 'event-missing', 'That event does not exist.');
      const startsAt = event.get('startsAt') as Timestamp | undefined;
      const endsAt = event.get('endsAt') as Timestamp | undefined;
      const live = event.get('status') === 'live' && !!startsAt && !!endsAt && now >= startsAt && now < endsAt;
      if (!live) throw new RoundError('failed-precondition', 'event-not-live', 'That event is not live.');
      eventName = (event.get('name') as string | undefined) ?? null;
      const entry = await tx.get(leaderboard(db, eventRef.id).doc(uid));
      personalBest = (entry.get('best') as number | undefined) ?? 0;
    }

    // One open round per player: the previous one, if still open, can no longer be finished.
    const activeId = user.get('activeRoundId') as string | undefined;
    if (activeId) {
      const active = await tx.get(rounds(db).doc(activeId));
      if (active.exists && active.get('status') === 'started') {
        tx.update(active.ref, { status: 'expired', finishedAt: now, closedBy: 'new-round' });
      }
    }

    tx.set(ref, {
      uid,
      eventId,
      practice: eventId === null,
      seed,
      status: 'started',
      startedAt: now,
      expireAt: Timestamp.fromMillis(now.toMillis() + ROUND_TTL_MS),
    });
    tx.update(userRef, { activeRoundId: ref.id, lastRoundStartAt: now });
    return { roundId: ref.id, seed, eventId, eventName, practice: eventId === null, personalBest };
  });
}

export function parseTaps(value: unknown): Tap[] {
  if (!Array.isArray(value) || value.length > MAX_TAPS) {
    throw new RoundError('invalid-argument', 'bad-taps', `taps must be an array of at most ${MAX_TAPS} items.`);
  }
  return value.map((tap) => {
    const t = (tap as Record<string, unknown> | null)?.t;
    const x = (tap as Record<string, unknown> | null)?.x;
    const y = (tap as Record<string, unknown> | null)?.y;
    if (![t, x, y].every((n) => typeof n === 'number' && Number.isFinite(n))) {
      throw new RoundError('invalid-argument', 'bad-taps', 'Each tap needs numeric t, x and y.');
    }
    return { t: t as number, x: x as number, y: y as number };
  });
}

export async function finishRound(db: Firestore, uid: string, data: unknown, now = Timestamp.now()): Promise<FinishRoundResult> {
  const roundId = (data as { roundId?: unknown } | null)?.roundId;
  if (typeof roundId !== 'string' || roundId.length === 0 || roundId.length > 64) {
    throw new RoundError('invalid-argument', 'bad-round', 'roundId is required.');
  }
  const taps = parseTaps((data as { taps?: unknown }).taps);
  const roundRef = rounds(db).doc(roundId);

  const userRef = users(db).doc(uid);

  const outcome: Outcome = await db.runTransaction(async (tx) => {
    // All reads first (Firestore transactions), then the writes.
    const round = await tx.get(roundRef);
    if (!round.exists || round.get('uid') !== uid) throw new RoundError('not-found', 'round-missing', 'Round not found.');
    const status = round.get('status') as string;
    // Finished already (the app retries when the response got lost): same result again.
    if (status !== 'started') {
      const previous = round.get('outcome') as Outcome | undefined;
      if (previous && status !== 'expired') return previous;
      if (status === 'expired') throw new RoundError('failed-precondition', 'round-expired', 'The round is closed.');
      throw new RoundError('failed-precondition', 'round-closed', 'Round already finished.');
    }

    const eventId = round.get('eventId') as string | null;
    const user = await tx.get(userRef);
    const event = eventId !== null ? await tx.get(events(db).doc(eventId)) : null;
    const entryRef = eventId !== null ? leaderboard(db, eventId).doc(uid) : null;
    const entry = entryRef ? await tx.get(entryRef) : null;

    const closeActive = user.get('activeRoundId') === roundId ? { activeRoundId: FieldValue.delete() } : {};
    const close = (fields: Record<string, unknown>, result: Outcome) => {
      tx.update(roundRef, { ...fields, outcome: result });
      if (Object.keys(closeActive).length) tx.update(userRef, closeActive);
      return result;
    };

    const startedAt = round.get('startedAt') as Timestamp;
    const elapsed = now.toMillis() - startedAt.toMillis();
    if (elapsed > ROUND_MS + FINISH_GRACE_MS) {
      tx.update(roundRef, { status: 'expired', finishedAt: now });
      if (Object.keys(closeActive).length) tx.update(userRef, closeActive);
      return { kind: 'expired' };
    }
    if (eventId !== null && user.get('banned') === true) {
      tx.update(roundRef, { status: 'expired', finishedAt: now, closedBy: 'banned' });
      return { kind: 'banned' };
    }
    // Results are official once the event is final: no more points after that.
    if (event !== null && (!event.exists || event.get('status') === 'final')) {
      tx.update(roundRef, { status: 'expired', finishedAt: now, closedBy: 'event-closed' });
      if (Object.keys(closeActive).length) tx.update(userRef, closeActive);
      return { kind: 'event-closed' };
    }

    const replay = replayRound(round.get('seed') as string, taps);
    // Taps can't be stamped later than the time that has actually passed on the server.
    const lastTap = taps.length ? Math.max(...taps.map((t) => t.t)) : 0;
    const flags: string[] = [...replay.flags];
    if (lastTap > elapsed + 2_000) flags.push('tap_in_future');

    const base = { finishedAt: now, hits: replay.hits, misses: replay.misses, tapCount: taps.length, peakTapsPerSecond: replay.peakTapsPerSecond };

    if (eventId === null || entryRef === null || entry === null) {
      return close({ ...base, status: 'finished', score: replay.score }, { kind: 'practice', score: replay.score });
    }

    if (flags.length > 0) {
      const strike = Math.min(((user.get('strikes') as number | undefined) ?? 0) + 1, MAX_STRIKES);
      tx.update(userRef, { strikes: strike, ...(strike >= MAX_STRIKES ? { banned: true } : {}), ...closeActive });
      tx.update(roundRef, { ...base, status: 'rejected', score: 0, flags, outcome: { kind: 'rejected', score: replay.hits, strike } });
      return { kind: 'rejected', score: replay.hits, strike };
    }

    const previousBest = (entry.get('best') as number | undefined) ?? 0;
    const previousTotal = (entry.get('total') as number | undefined) ?? 0;
    const previousReachedAt = (entry.get('reachedAt') as Timestamp | undefined) ?? null;
    const score = replay.score;
    const total = previousTotal + score;
    const best = Math.max(previousBest, score);
    // A 0-point round doesn't move the total, so it keeps the earlier tie-break time.
    const reachedAt = score > 0 || !previousReachedAt ? now : previousReachedAt;
    const result: Outcome = {
      kind: 'accepted',
      eventId,
      score,
      previousBest,
      best,
      total,
      reachedAt,
      previousTotal,
      previousReachedAt: entry.exists ? previousReachedAt : null,
    };

    tx.update(roundRef, { ...base, status: 'accepted', score, outcome: result });
    // Public history: other players can open this player and see each round's score and time.
    tx.set(entryRef.collection('rounds').doc(roundId), { score, finishedAt: now });
    tx.set(entryRef, {
      uid,
      nickname: user.get('nickname') ?? 'jugador',
      total,
      best,
      rounds: ((entry.get('rounds') as number | undefined) ?? 0) + 1,
      reachedAt,
    });
    tx.update(userRef, {
      record: Math.max((user.get('record') as number | undefined) ?? 0, score),
      ...(entry.exists ? {} : { eventsPlayed: FieldValue.increment(1) }),
      ...closeActive,
    });
    return result;
  });

  switch (outcome.kind) {
    case 'expired':
      throw new RoundError('failed-precondition', 'round-expired', 'The round ended too long ago.');
    case 'banned':
      throw new RoundError('permission-denied', 'banned', 'This account is out of the rankings.');
    case 'event-closed':
      throw new RoundError('failed-precondition', 'event-closed', 'The event is over; its results are final.');
    case 'practice':
      return { status: 'practice', score: outcome.score };
    case 'rejected':
      return { status: 'rejected', score: outcome.score, strike: outcome.strike, maxStrikes: MAX_STRIKES };
    case 'accepted': {
      const rank = await rankOf(db, outcome.eventId, outcome.total, outcome.reachedAt);
      // Measured after the write: if the round scored, the player's own new total sits above
      // their old one and must not count against their previous rank.
      const rankBefore = outcome.previousReachedAt
        ? (await rankOf(db, outcome.eventId, outcome.previousTotal, outcome.previousReachedAt)) - (outcome.score > 0 ? 1 : 0)
        : null;
      return {
        status: 'accepted',
        score: outcome.score,
        previousBest: outcome.previousBest,
        best: outcome.best,
        total: outcome.total,
        rank,
        rankChange: rankBefore === null ? 0 : Math.max(0, rankBefore - rank),
        pointsToNextRank: await pointsToNextRank(db, outcome.eventId, outcome.total, outcome.reachedAt),
      };
    }
  }
}

/**
 * 1 + players with a higher total + players with the same total who reached it earlier (ties go
 * to the first). Uses count queries, so it stays cheap on a big leaderboard.
 */
export async function rankOf(db: Firestore, eventId: string, total: number, reachedAt: Timestamp): Promise<number> {
  const board = leaderboard(db, eventId);
  const [higher, earlierTies] = await Promise.all([
    board.where('total', '>', total).count().get(),
    board.where('total', '==', total).where('reachedAt', '<', reachedAt).count().get(),
  ]);
  return 1 + higher.data().count + earlierTies.data().count;
}

/**
 * Points needed to pass the player right above on the total, or null when already first. Someone
 * who reached the same total earlier is right above (ties go to the first), so that takes 1 point.
 */
export async function pointsToNextRank(db: Firestore, eventId: string, total: number, reachedAt: Timestamp): Promise<number | null> {
  const board = leaderboard(db, eventId);
  const earlierTie = await board.where('total', '==', total).where('reachedAt', '<', reachedAt).limit(1).get();
  if (!earlierTie.empty) return 1;
  const above = await board.where('total', '>', total).orderBy('total', 'asc').limit(1).get();
  if (above.empty) return null;
  return (above.docs[0].get('total') as number) - total + 1;
}

// Re-exported for tests and tools that build taps in field coordinates.
export { FIELD_H, FIELD_W, ROUND_MS };
