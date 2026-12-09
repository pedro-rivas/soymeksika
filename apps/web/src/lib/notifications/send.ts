/**
 * Push notifications through Firebase Cloud Messaging.
 *
 * - No `uid`: goes to the "eventos" topic, i.e. every player who turned on event notifications
 *   (the app subscribes on opt-in and unsubscribes on opt-out or sign-out).
 * - With `uid`: goes to every phone that player is signed in on, using the tokens the app saves
 *   at users/{uid}/devices/{installationId}. Tokens FCM reports as dead are deleted.
 */
import type { Firestore } from 'firebase-admin/firestore';
import type { Message, MulticastMessage } from 'firebase-admin/messaging';

export const EVENTS_TOPIC = 'eventos';
const ANDROID_CHANNEL = 'eventos';
const MAX_TITLE = 100;
const MAX_BODY = 500;

/** The two Messaging calls used here, so tests can pass a fake. */
export interface Sender {
  send(message: Message): Promise<string>;
  sendEachForMulticast(message: MulticastMessage): Promise<{
    successCount: number;
    failureCount: number;
    responses: Array<{ success: boolean; error?: { code: string } }>;
  }>;
}

export class NotifyError extends Error {
  constructor(
    readonly status: number,
    readonly reason: string,
    message: string,
  ) {
    super(message);
  }
}

export interface NotifyRequest {
  title: string;
  body: string;
  /** Only this player; omitted = everyone subscribed to event notifications. */
  uid?: string;
  /** Opens this event when tapped (sent as data). */
  eventId?: string;
}

export type NotifyResult =
  | { target: 'topic'; topic: string; messageId: string }
  | { target: 'player'; uid: string; devices: number; sent: number; failed: number; removed: number };

function text(value: unknown, field: string, max: number): string {
  if (typeof value !== 'string' || value.trim().length === 0) {
    throw new NotifyError(400, `bad-${field}`, `${field} must be a non-empty string.`);
  }
  const trimmed = value.trim();
  if (trimmed.length > max) throw new NotifyError(400, `bad-${field}`, `${field} must be at most ${max} characters.`);
  return trimmed;
}

function optionalId(value: unknown, field: string): string | undefined {
  if (value === undefined || value === null) return undefined;
  if (typeof value !== 'string' || !/^[A-Za-z0-9_-]{1,128}$/.test(value)) {
    throw new NotifyError(400, `bad-${field}`, `${field} must be an id (letters, digits, - or _).`);
  }
  return value;
}

export function parseNotifyRequest(body: unknown): NotifyRequest {
  if (typeof body !== 'object' || body === null || Array.isArray(body)) {
    throw new NotifyError(400, 'bad-body', 'Send a JSON object: { title, body, uid?, eventId? }.');
  }
  const b = body as Record<string, unknown>;
  return {
    title: text(b.title, 'title', MAX_TITLE),
    body: text(b.body, 'body', MAX_BODY),
    uid: optionalId(b.uid, 'uid'),
    eventId: optionalId(b.eventId, 'eventId'),
  };
}

/** FCM error codes that mean the token will never work again. */
const DEAD_TOKEN = new Set(['messaging/registration-token-not-registered', 'messaging/invalid-registration-token']);

export async function sendNotification(db: Firestore, sender: Sender, req: NotifyRequest): Promise<NotifyResult> {
  const notification = { title: req.title, body: req.body };
  const data = req.eventId ? { eventId: req.eventId } : undefined;
  const android = { priority: 'high' as const, notification: { channelId: ANDROID_CHANNEL } };

  if (!req.uid) {
    const messageId = await sender.send({ topic: EVENTS_TOPIC, notification, data, android });
    return { target: 'topic', topic: EVENTS_TOPIC, messageId };
  }

  const devices = await db.collection(`users/${req.uid}/devices`).get();
  const docs = devices.docs.filter((d) => typeof d.get('token') === 'string');
  if (docs.length === 0) {
    throw new NotifyError(404, 'no-devices', 'That player has no phone registered for notifications.');
  }
  const result = await sender.sendEachForMulticast({ tokens: docs.map((d) => d.get('token') as string), notification, data, android });

  const dead = docs.filter((_, i) => {
    const r = result.responses[i];
    return r && !r.success && r.error && DEAD_TOKEN.has(r.error.code);
  });
  await Promise.all(dead.map((d) => d.ref.delete()));

  return {
    target: 'player',
    uid: req.uid,
    devices: docs.length,
    sent: result.successCount,
    failed: result.failureCount,
    removed: dead.length,
  };
}
