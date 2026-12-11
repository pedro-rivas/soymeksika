/**
 * Creating and updating events (events/{eventId} in the "soymeksika" database). Used by
 * POST /api/events and by scripts/events.ts. Only server code writes events; the app reads them.
 *
 * Status and dates (the app and /api/rounds/start agree on this):
 *   "live"      upcoming before startsAt, playable between startsAt and endsAt, in review after.
 *               This is the default: create an event once and it opens and closes by itself.
 *   "upcoming"  announced, not playable even inside its dates.
 *   "review"    finished, results being checked.
 *   "final"     results official; listed under "Eventos pasados".
 */
import { Timestamp, type Firestore } from 'firebase-admin/firestore';

export const EVENT_STATUSES = ['upcoming', 'live', 'review', 'final'] as const;
export type EventStatus = (typeof EVENT_STATUSES)[number];

const MAX_NAME = 60;
const MAX_REWARDS = 120;
const ID_PATTERN = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;

export class EventError extends Error {
  constructor(
    readonly status: number,
    readonly reason: string,
    message: string,
  ) {
    super(message);
  }
}

export interface EventInput {
  id: string;
  name: string;
  startsAt: Date;
  endsAt: Date;
  status: EventStatus;
  rewardsSummary?: string;
}

/** For updates: any subset of fields, plus the id. */
export type EventPatch = Partial<Omit<EventInput, 'id'>> & { id: string };

/** "Reto Navideño 2026" → "reto-navideno-2026". */
export function slugify(name: string): string {
  return name
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 64)
    .replace(/-+$/g, '');
}

function str(value: unknown, field: string, max: number): string {
  if (typeof value !== 'string' || value.trim().length === 0) throw new EventError(400, `bad-${field}`, `${field} must be a non-empty string.`);
  const v = value.trim();
  if (v.length > max) throw new EventError(400, `bad-${field}`, `${field} must be at most ${max} characters.`);
  return v;
}

function date(value: unknown, field: string): Date {
  const d = typeof value === 'string' || typeof value === 'number' ? new Date(value) : null;
  if (!d || Number.isNaN(d.getTime())) {
    throw new EventError(400, `bad-${field}`, `${field} must be a date, e.g. "2026-12-20T18:00:00-06:00".`);
  }
  return d;
}

function status(value: unknown): EventStatus {
  if (typeof value !== 'string' || !(EVENT_STATUSES as readonly string[]).includes(value)) {
    throw new EventError(400, 'bad-status', `status must be one of ${EVENT_STATUSES.join(', ')}.`);
  }
  return value as EventStatus;
}

function id(value: unknown): string {
  if (typeof value !== 'string' || value.length < 3 || value.length > 64 || !ID_PATTERN.test(value)) {
    throw new EventError(400, 'bad-id', 'id must be 3-64 lowercase letters, digits and dashes, e.g. "reto-navideno".');
  }
  return value;
}

function object(body: unknown): Record<string, unknown> {
  if (typeof body !== 'object' || body === null || Array.isArray(body)) throw new EventError(400, 'bad-body', 'Send a JSON object.');
  return body as Record<string, unknown>;
}

/** A new event: name, startsAt and endsAt required; id from the name when missing; status "live". */
export function parseNewEvent(body: unknown, now = new Date()): EventInput {
  const b = object(body);
  const name = str(b.name, 'name', MAX_NAME);
  const event: EventInput = {
    id: id(b.id ?? slugify(name)),
    name,
    startsAt: date(b.startsAt, 'startsAt'),
    endsAt: date(b.endsAt, 'endsAt'),
    status: b.status === undefined ? 'live' : status(b.status),
    rewardsSummary: b.rewardsSummary === undefined || b.rewardsSummary === null ? undefined : str(b.rewardsSummary, 'rewardsSummary', MAX_REWARDS),
  };
  if (event.endsAt <= event.startsAt) throw new EventError(400, 'bad-dates', 'endsAt must be after startsAt.');
  if (event.endsAt <= now) throw new EventError(400, 'bad-dates', 'endsAt is in the past.');
  return event;
}

/** Changes to an existing event: id plus any of the other fields. */
export function parseEventPatch(body: unknown): EventPatch {
  const b = object(body);
  const patch: EventPatch = { id: id(b.id) };
  if (b.name !== undefined) patch.name = str(b.name, 'name', MAX_NAME);
  if (b.startsAt !== undefined) patch.startsAt = date(b.startsAt, 'startsAt');
  if (b.endsAt !== undefined) patch.endsAt = date(b.endsAt, 'endsAt');
  if (b.status !== undefined) patch.status = status(b.status);
  if (b.rewardsSummary !== undefined) patch.rewardsSummary = str(b.rewardsSummary, 'rewardsSummary', MAX_REWARDS);
  if (Object.keys(patch).length === 1) throw new EventError(400, 'nothing-to-change', 'Send at least one field to change.');
  return patch;
}

export interface StoredEvent {
  id: string;
  name: string;
  status: EventStatus;
  startsAt: string;
  endsAt: string;
  rewardsSummary: string | null;
  /** What players see right now, from status and dates. */
  shownAs: 'upcoming' | 'live' | 'review' | 'final';
}

function toStored(eventId: string, data: FirebaseFirestore.DocumentData, now = new Date()): StoredEvent {
  const startsAt = (data.startsAt as Timestamp).toDate();
  const endsAt = (data.endsAt as Timestamp).toDate();
  const s = data.status as EventStatus;
  const shownAs = s === 'live' ? (now < startsAt ? 'upcoming' : now >= endsAt ? 'review' : 'live') : s;
  return {
    id: eventId,
    name: data.name as string,
    status: s,
    startsAt: startsAt.toISOString(),
    endsAt: endsAt.toISOString(),
    rewardsSummary: (data.rewardsSummary as string | undefined) ?? null,
    shownAs,
  };
}

/** Creates the event; fails with 409 if the id is taken. */
export async function createEvent(db: Firestore, event: EventInput): Promise<StoredEvent> {
  const ref = db.collection('events').doc(event.id);
  const data = {
    name: event.name,
    status: event.status,
    startsAt: Timestamp.fromDate(event.startsAt),
    endsAt: Timestamp.fromDate(event.endsAt),
    ...(event.rewardsSummary ? { rewardsSummary: event.rewardsSummary } : {}),
    createdAt: Timestamp.now(),
  };
  try {
    await ref.create(data);
  } catch (e) {
    if ((e as { code?: number }).code === 6) throw new EventError(409, 'event-exists', `An event with id "${event.id}" already exists.`);
    throw e;
  }
  return toStored(event.id, data);
}

/** Updates fields of an existing event; fails with 404 if it doesn't exist. */
export async function updateEvent(db: Firestore, patch: EventPatch): Promise<StoredEvent> {
  const ref = db.collection('events').doc(patch.id);
  return db.runTransaction(async (tx) => {
    const doc = await tx.get(ref);
    if (!doc.exists) throw new EventError(404, 'event-missing', `No event with id "${patch.id}".`);
    const current = doc.data()!;
    const startsAt = patch.startsAt ?? (current.startsAt as Timestamp).toDate();
    const endsAt = patch.endsAt ?? (current.endsAt as Timestamp).toDate();
    if (endsAt <= startsAt) throw new EventError(400, 'bad-dates', 'endsAt must be after startsAt.');
    const changes: Record<string, unknown> = { updatedAt: Timestamp.now() };
    if (patch.name !== undefined) changes.name = patch.name;
    if (patch.status !== undefined) changes.status = patch.status;
    if (patch.startsAt !== undefined) changes.startsAt = Timestamp.fromDate(patch.startsAt);
    if (patch.endsAt !== undefined) changes.endsAt = Timestamp.fromDate(patch.endsAt);
    if (patch.rewardsSummary !== undefined) changes.rewardsSummary = patch.rewardsSummary;
    tx.update(ref, changes);
    return toStored(patch.id, { ...current, ...changes });
  });
}

export async function listEvents(db: Firestore): Promise<StoredEvent[]> {
  const snap = await db.collection('events').get();
  return snap.docs
    .filter((d) => d.get('startsAt') instanceof Timestamp && d.get('endsAt') instanceof Timestamp)
    .map((d) => toStored(d.id, d.data()))
    .sort((a, b) => b.startsAt.localeCompare(a.startsAt));
}
