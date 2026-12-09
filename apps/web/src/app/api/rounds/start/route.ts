import { adminDb } from "../../../../lib/firebase-admin";
import { handleRoundRequest } from "../../../../lib/rounds/http";
import { startRound } from "../../../../lib/rounds/rounds";

export const maxDuration = 10;

/** POST { eventId: string | null } → { roundId, seed, eventId, eventName, practice, personalBest } */
export async function POST(request: Request) {
  return handleRoundRequest(request, (uid, body) => startRound(adminDb(), uid, body));
}
