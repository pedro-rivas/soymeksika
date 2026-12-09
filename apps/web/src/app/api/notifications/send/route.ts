import { timingSafeEqual } from "node:crypto";
import { getMessaging } from "firebase-admin/messaging";
import { adminApp, adminDb } from "../../../../lib/firebase-admin";
import { NotifyError, parseNotifyRequest, sendNotification } from "../../../../lib/notifications/send";

export const maxDuration = 10;

/**
 * POST { title, body, uid?, eventId? } with `Authorization: Bearer <NOTIFY_API_KEY>`.
 * Without `uid` it goes to every player who turned on event notifications; with `uid`, to that
 * player's phones. For admins and scripts only: set NOTIFY_API_KEY as a secret in Vercel.
 */
export async function POST(request: Request) {
  const key = process.env.NOTIFY_API_KEY?.trim();
  if (!key) return Response.json({ error: "not-configured" }, { status: 503 });

  const header = request.headers.get("authorization") ?? "";
  const given = header.startsWith("Bearer ") ? header.slice("Bearer ".length).trim() : "";
  if (!sameSecret(given, key)) return Response.json({ error: "unauthenticated" }, { status: 401 });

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

function sameSecret(given: string, expected: string): boolean {
  const a = Buffer.from(given);
  const b = Buffer.from(expected);
  return a.length === b.length && timingSafeEqual(a, b);
}
