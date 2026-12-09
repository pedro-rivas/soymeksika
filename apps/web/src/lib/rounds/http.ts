import { adminAuth } from "../firebase-admin";
import { RoundError } from "./rounds";

const STATUS: Record<RoundError["code"], number> = {
  "invalid-argument": 400,
  unauthenticated: 401,
  "permission-denied": 403,
  "not-found": 404,
  "failed-precondition": 409,
};

/**
 * Shared handler for the /api/rounds/* routes: requires a Firebase ID token
 * (`Authorization: Bearer <token>`), parses the JSON body, and maps domain errors to HTTP
 * statuses with `{ error: reason }` so the app can pick its message.
 */
export async function handleRoundRequest(
  request: Request,
  work: (uid: string, body: unknown) => Promise<unknown>,
): Promise<Response> {
  const header = request.headers.get("authorization") ?? "";
  const token = header.startsWith("Bearer ") ? header.slice("Bearer ".length).trim() : "";
  if (!token) return Response.json({ error: "unauthenticated" }, { status: 401 });

  let uid: string;
  try {
    uid = (await adminAuth().verifyIdToken(token)).uid;
  } catch {
    return Response.json({ error: "unauthenticated" }, { status: 401 });
  }

  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return Response.json({ error: "bad-json" }, { status: 400 });
  }

  try {
    return Response.json(await work(uid, body));
  } catch (e) {
    if (e instanceof RoundError) return Response.json({ error: e.reason, message: e.message }, { status: STATUS[e.code] });
    console.error("rounds api error", e);
    return Response.json({ error: "internal" }, { status: 500 });
  }
}
