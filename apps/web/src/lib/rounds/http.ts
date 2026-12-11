import type { Auth } from "firebase-admin/auth";
import { adminAuth } from "../firebase-admin";
import { RoundError } from "./rounds";

const STATUS: Record<RoundError["code"], number> = {
  "invalid-argument": 400,
  unauthenticated: 401,
  "permission-denied": 403,
  "not-found": 404,
  "failed-precondition": 409,
  "resource-exhausted": 429,
};

/**
 * Checks the Firebase ID token (`Authorization: Bearer <token>`). Returns the uid, or the error
 * response to send: 401 for a missing or bad token, 500 when the server itself is misconfigured
 * (so a config problem never looks like a sign-in problem).
 */
export async function authenticate(request: Request): Promise<{ uid: string } | Response> {
  const header = request.headers.get("authorization") ?? "";
  const token = header.startsWith("Bearer ") ? header.slice("Bearer ".length).trim() : "";
  if (!token) return Response.json({ error: "unauthenticated" }, { status: 401 });

  let auth: Auth;
  try {
    auth = adminAuth();
  } catch (e) {
    console.error("firebase admin init failed:", (e as Error).message);
    return Response.json({ error: "internal" }, { status: 500 });
  }
  try {
    return { uid: (await auth.verifyIdToken(token)).uid };
  } catch {
    return Response.json({ error: "unauthenticated" }, { status: 401 });
  }
}

/** Maps domain errors to HTTP statuses with `{ error: reason }` so the app can pick its message. */
export function errorResponse(e: unknown, label: string): Response {
  if (e instanceof RoundError) return Response.json({ error: e.reason, message: e.message }, { status: STATUS[e.code] });
  console.error(`${label} error:`, e instanceof Error ? e.message : e);
  return Response.json({ error: "internal" }, { status: 500 });
}

/**
 * Shared handler for the /api/rounds/* routes: requires a Firebase ID token, parses the JSON
 * body, and maps domain errors to HTTP statuses.
 */
export async function handleRoundRequest(
  request: Request,
  work: (uid: string, body: unknown) => Promise<unknown>,
): Promise<Response> {
  const who = await authenticate(request);
  if (who instanceof Response) return who;

  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return Response.json({ error: "bad-json" }, { status: 400 });
  }

  try {
    return Response.json(await work(who.uid, body));
  } catch (e) {
    return errorResponse(e, "rounds api");
  }
}
