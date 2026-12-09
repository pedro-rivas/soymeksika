import { adminDb } from "../../../../lib/firebase-admin";
import { handleRoundRequest } from "../../../../lib/rounds/http";
import { finishRound } from "../../../../lib/rounds/rounds";

export const maxDuration = 10;

/**
 * POST { roundId, taps: [{ t, x, y }] } → the server replays the taps; the round's points are
 * added to the player's event total. Returns accepted | rejected | practice.
 */
export async function POST(request: Request) {
  return handleRoundRequest(request, (uid, body) => finishRound(adminDb(), uid, body));
}
