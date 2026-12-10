import { getMessaging } from "firebase-admin/messaging";
import { requireAdmin } from "../../../lib/admin-key";
import { EventError, createEvent, listEvents, parseEventPatch, parseNewEvent, updateEvent } from "../../../lib/events/events";
import { adminApp, adminDb } from "../../../lib/firebase-admin";
import { NotifyError, parseNotifyRequest, sendNotification } from "../../../lib/notifications/send";

export const maxDuration = 10;

/**
 * Admin only (`Authorization: Bearer <ADMIN_API_KEY>`). The app sees changes right away: it
 * listens to the events collection.
 *
 *   GET                       → { events: [...] } with what players see now ("shownAs")
 *   POST  { name, startsAt, endsAt, id?, status?, rewardsSummary?, notify? }  → create
 *         status defaults to "live": upcoming before startsAt, playable inside, in review after.
 *         notify: { title, body } also pushes to players who turned on event notifications.
 *   PATCH { id, name?, startsAt?, endsAt?, status?, rewardsSummary? }        → update
 *         e.g. { id, status: "final" } once results are official.
 */
export async function GET(request: Request) {
  const denied = requireAdmin(request);
  if (denied) return denied;
  return handle(async () => ({ events: await listEvents(adminDb()) }));
}

export async function POST(request: Request) {
  const denied = requireAdmin(request);
  if (denied) return denied;
  const body = await readJson(request);
  if (body instanceof Response) return body;
  return handle(async () => {
    const event = await createEvent(adminDb(), parseNewEvent(body));
    const notify = (body as { notify?: { title?: unknown; body?: unknown } }).notify;
    if (!notify) return { event };
    const push = await sendNotification(
      adminDb(),
      getMessaging(adminApp()),
      parseNotifyRequest({ title: notify.title, body: notify.body, eventId: event.id }),
    );
    return { event, push };
  });
}

export async function PATCH(request: Request) {
  const denied = requireAdmin(request);
  if (denied) return denied;
  const body = await readJson(request);
  if (body instanceof Response) return body;
  return handle(async () => ({ event: await updateEvent(adminDb(), parseEventPatch(body)) }));
}

async function readJson(request: Request): Promise<unknown> {
  try {
    return await request.json();
  } catch {
    return Response.json({ error: "bad-json" }, { status: 400 });
  }
}

async function handle(work: () => Promise<unknown>): Promise<Response> {
  try {
    return Response.json(await work());
  } catch (e) {
    if (e instanceof EventError || e instanceof NotifyError) {
      return Response.json({ error: e.reason, message: e.message }, { status: e.status });
    }
    console.error("events api error", e);
    return Response.json({ error: "internal" }, { status: 500 });
  }
}
