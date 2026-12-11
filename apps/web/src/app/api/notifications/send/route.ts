import { getMessaging } from "firebase-admin/messaging";
import { requireAdmin } from "../../../../lib/admin-key";
import { adminApp, adminDb } from "../../../../lib/firebase-admin";
import { NotifyError, parseNotifyRequest, sendNotification } from "../../../../lib/notifications/send";

export const maxDuration = 10;

/**
 * POST { title, body, uid?, eventId? } with `Authorization: Bearer <ADMIN_API_KEY>`.
 * Without `uid` it goes to every player who turned on event notifications; with `uid`, to that
 * player's phones.
 */
export async function POST(request: Request) {
  const denied = requireAdmin(request);
  if (denied) return denied;

  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return Response.json({ error: "bad-json" }, { status: 400 });
  }

  try {
    const req = parseNotifyRequest(body);
    return Response.json(await sendNotification(adminDb(), getMessaging(adminApp()), req));
  } catch (e) {
    if (e instanceof NotifyError) return Response.json({ error: e.reason, message: e.message }, { status: e.status });
    console.error("notifications api error", e);
    return Response.json({ error: "internal" }, { status: 500 });
  }
}
