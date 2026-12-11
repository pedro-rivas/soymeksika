import { timingSafeEqual } from "node:crypto";

/**
 * Admin-only API routes (events, notifications) take `Authorization: Bearer <ADMIN_API_KEY>`.
 * Set ADMIN_API_KEY as a secret in Vercel (NOTIFY_API_KEY is accepted as an older name).
 * Returns an error response to send back, or null when the caller is allowed.
 */
export function requireAdmin(request: Request): Response | null {
  const key = (process.env.ADMIN_API_KEY ?? process.env.NOTIFY_API_KEY)?.trim();
  if (!key) return Response.json({ error: "not-configured" }, { status: 503 });
  const header = request.headers.get("authorization") ?? "";
  const given = header.startsWith("Bearer ") ? header.slice("Bearer ".length).trim() : "";
  const a = Buffer.from(given);
  const b = Buffer.from(key);
  if (a.length !== b.length || !timingSafeEqual(a, b)) return Response.json({ error: "unauthenticated" }, { status: 401 });
  return null;
}
